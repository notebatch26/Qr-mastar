package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class CloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user write." }
        }
        return uid
    }

    // --- USER PROFILE ---
    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        email: String?
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val safeName = displayName.trim().ifBlank { "QR Hub User" }.take(100)
            val safeEmail = email?.trim()?.takeIf { it.isNotEmpty() }?.take(150)
            val docRef = db.collection("users").document(uid)
            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", safeName)
                    if (safeEmail != null) put("email", safeEmail)
                    put("highScore", 0L)
                    put("totalGamesPlayed", 0L)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val updateMap = buildMap<String, Any> {
                    put("displayName", safeName)
                    if (safeEmail != null) put("email", safeEmail)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- QR HISTORY ---
    fun observeQrHistory(userId: String): Flow<List<CloudQRHistory>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/qr_history"
        emitAll(
            db.collection("users").document(uid).collection("qr_history")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudQRHistory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addQrHistory(
        userId: String,
        content: String,
        type: String,
        generated: Boolean,
        title: String,
        foregroundColor: Int,
        backgroundColor: Int,
        entryId: String? = null
    ): Result<String> {
        var docPath = "users/$userId/qr_history"
        return try {
            val uid = requireUserId(userId)
            val safeContent = content.trim().take(16000)
            require(safeContent.isNotEmpty()) { "QR content cannot be blank." }
            val allowedTypes = setOf("TEXT", "URL", "WIFI", "PHONE", "EMAIL", "SMS", "CONTACT", "BATCH", "BARCODE")
            val safeType = if (type in allowedTypes) type else "TEXT"
            val safeTitle = title.trim().ifBlank { safeType }.take(200)

            val collection = db.collection("users").document(uid).collection("qr_history")
            val docRef = if (!entryId.isNullOrBlank()) {
                require(entryId.length in 1..128 && entryId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                    "Invalid Firestore document ID."
                }
                collection.document(entryId)
            } else {
                collection.document()
            }
            docPath = docRef.path

            if (!entryId.isNullOrBlank()) {
                val existingSnap = docRef.get().await()
                if (existingSnap.exists()) {
                    return Result.success(docRef.id)
                }
            }

            val payload = mapOf<String, Any>(
                "userId" to uid,
                "content" to safeContent,
                "type" to safeType,
                "generated" to generated,
                "title" to safeTitle,
                "foregroundColor" to foregroundColor.toLong(),
                "backgroundColor" to backgroundColor.toLong(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteQrHistory(userId: String, entryId: String): Result<Unit> {
        val docPath = "users/$userId/qr_history/$entryId"
        return try {
            val uid = requireUserId(userId)
            require(entryId.isNotBlank()) { "Entry ID must not be blank." }
            db.collection("users").document(uid)
                .collection("qr_history").document(entryId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearQrHistory(userId: String): Result<Unit> {
        val colPath = "users/$userId/qr_history"
        return try {
            val uid = requireUserId(userId)
            val snapshot = db.collection("users").document(uid)
                .collection("qr_history")
                .get()
                .await()
            val docs = snapshot.documents
            for (chunk in docs.chunked(450)) {
                val batch = db.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, colPath)
            Result.failure(e)
        }
    }

    // --- AI NOTES / TRANSCRIPTS / GROUNDED DISCOVERIES ---
    fun observeAiArtifacts(userId: String): Flow<List<CloudAiArtifact>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/ai_notes"
        emitAll(
            db.collection("users").document(uid).collection("ai_notes")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudAiArtifact::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addAiArtifact(
        userId: String,
        category: String,
        prompt: String,
        response: String,
        modelName: String
    ): Result<Unit> {
        var docPath = "users/$userId/ai_notes"
        return try {
            val uid = requireUserId(userId)
            val allowedCategories = setOf("CHAT", "SEARCH", "MAPS", "TRANSCRIPT")
            val safeCategory = if (category in allowedCategories) category else "CHAT"
            val safePrompt = prompt.trim().ifBlank { "AI Note" }.take(1500)
            val safeResponse = response.trim().take(12000)
            require(safeResponse.isNotEmpty()) { "AI response cannot be empty." }
            val safeModel = modelName.trim().ifBlank { "gemini-3.8-flash" }.take(80)

            val docRef = db.collection("users").document(uid).collection("ai_notes").document()
            docPath = docRef.path
            val payload = mapOf<String, Any>(
                "userId" to uid,
                "category" to safeCategory,
                "prompt" to safePrompt,
                "response" to safeResponse,
                "modelName" to safeModel,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAiArtifact(userId: String, noteId: String): Result<Unit> {
        val docPath = "users/$userId/ai_notes/$noteId"
        return try {
            val uid = requireUserId(userId)
            require(noteId.isNotBlank()) { "Note ID must not be blank." }
            db.collection("users").document(uid)
                .collection("ai_notes").document(noteId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- GAME SCORES ---
    fun observeGameScores(userId: String): Flow<List<GameScore>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/game_scores"
        emitAll(
            db.collection("users").document(uid).collection("game_scores")
                .orderBy("score", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GameScore::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordGameScore(
        userId: String,
        score: Long,
        level: Long,
        blocksCollected: Long
    ): Result<Unit> {
        var docPath = "users/$userId/game_scores"
        return try {
            val uid = requireUserId(userId)
            val safeScore = score.coerceAtLeast(0L)
            val safeLevel = level.coerceAtLeast(1L)
            val safeBlocks = blocksCollected.coerceAtLeast(0L)

            val scoreRef = db.collection("users").document(uid).collection("game_scores").document()
            docPath = scoreRef.path
            val scorePayload = mapOf<String, Any>(
                "userId" to uid,
                "score" to safeScore,
                "level" to safeLevel,
                "blocksCollected" to safeBlocks,
                "createdAt" to FieldValue.serverTimestamp()
            )
            scoreRef.set(scorePayload).await()

            // Also update aggregate profile stats
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (userSnap.exists()) {
                val prevHigh = userSnap.getLong("highScore") ?: 0L
                val newHigh = maxOf(prevHigh, safeScore)
                userRef.update(
                    mapOf(
                        "highScore" to newHigh,
                        "totalGamesPlayed" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
