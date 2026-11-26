const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("qr_history").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("qr_1").set({
      userId: ALICE_UID,
      content: "https://example.com",
      type: "URL",
      generated: true,
      title: "Example",
      foregroundColor: -16777216,
      backgroundColor: -1,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("UserProfile: owner create, partial update, cross-user denial, and ghost field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      highScore: 0,
      totalGamesPlayed: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update succeeds while preserving createdAt/userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      highScore: 150,
      totalGamesPlayed: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost privilege field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user read and write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      highScore: 9999,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("CloudQRHistory: Kotlin-aligned payload, list, update, delete, and security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Valid create matching Kotlin CloudQRHistory (no "id" field because of @DocumentId)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("entry_1").set({
      userId: ALICE_UID,
      content: "https://developer.android.com",
      type: "URL",
      generated: true,
      title: "Android Docs",
      foregroundColor: -16777216,
      backgroundColor: -1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid deterministic local-to-cloud sync ID create & owner get check
  const deterministicSyncRef = aliceDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("local_0123456789abcdef01234567");
  await assertSucceeds(deterministicSyncRef.get());
  await assertSucceeds(
    deterministicSyncRef.set({
      userId: ALICE_UID,
      content: "WIFI:S:HomeNet;T:WPA;P:secret123;;",
      type: "WIFI",
      generated: false,
      title: "Wi-Fi: HomeNet",
      foregroundColor: -16777216,
      backgroundColor: -1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid BATCH collection create matching BatchCollectionCodec
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("batch_1").set({
      userId: ALICE_UID,
      content: "{\"batchVersion\":1,\"items\":[{\"content\":\"https://example.com\",\"type\":\"URL\",\"title\":\"Website Link\",\"scannedAt\":1700000000000}]}",
      type: "BATCH",
      generated: false,
      title: "Batch Scan (1 items)",
      foregroundColor: -16777216,
      backgroundColor: -1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid BARCODE create (1D/2D barcode)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("barcode_1").set({
      userId: ALICE_UID,
      content: "5901234123457",
      type: "BARCODE",
      generated: true,
      title: "EAN-13: 5901234123457",
      foregroundColor: -16777216,
      backgroundColor: -1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner list succeeds even with empty or populated subcollection
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("qr_history").get()
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("entry_1").update({
      title: "Android Developer Portal",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject "@DocumentId" id field leak in payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("entry_2").set({
      id: "entry_2",
      userId: ALICE_UID,
      content: "Hello",
      type: "TEXT",
      generated: false,
      title: "Hello",
      foregroundColor: -16777216,
      backgroundColor: -1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject invalid QR enum type
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("entry_3").set({
      userId: ALICE_UID,
      content: "Hello",
      type: "INVALID_TYPE",
      generated: false,
      title: "Hello",
      foregroundColor: -16777216,
      backgroundColor: -1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("entry_4").set({
      userId: ALICE_UID,
      content: "Future",
      type: "TEXT",
      generated: false,
      title: "Future",
      foregroundColor: -16777216,
      backgroundColor: -1,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user list, get, delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("qr_history").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("entry_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("entry_1").delete());

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("qr_history").doc("entry_1").delete()
  );
});

test("CloudAiArtifact & GameScore: owner create/list/delete and score immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_notes").doc("note_1").set({
      userId: ALICE_UID,
      category: "MAPS",
      prompt: "Coffee near me",
      response: "Blue Bottle Coffee",
      modelName: "gemini-3.8-flash",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_notes").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("game_scores").doc("score_1").set({
      userId: ALICE_UID,
      score: 420,
      level: 3,
      blocksCollected: 18,
      createdAt: now,
    })
  );

  // GameScore updates must fail (immutable history)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("game_scores").doc("score_1").update({
      score: 999999,
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("ai_notes").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("game_scores").get());
});
