package com.example.util

import org.json.JSONArray
import org.json.JSONObject

data class BatchScannedItem(
    val id: String,
    val rawContent: String,
    val parsed: ParsedQR,
    val scannedAtMillis: Long = System.currentTimeMillis()
)

object BatchCollectionCodec {
    private const val KEY_VERSION = "batchVersion"
    private const val KEY_ITEMS = "items"
    private const val KEY_CONTENT = "content"
    private const val KEY_TYPE = "type"
    private const val KEY_TITLE = "title"
    private const val KEY_SCANNED_AT = "scannedAt"
    private const val KEY_FORMAT = "format"
    private const val MAX_FIRESTORE_CHARS = 15500

    fun isBatch(type: String, content: String): Boolean {
        if (type.equals("BATCH", ignoreCase = true)) return true
        val trimmed = content.trim()
        return trimmed.startsWith("{") && trimmed.contains("\"$KEY_ITEMS\"")
    }

    fun encode(items: List<BatchScannedItem>): String {
        val root = JSONObject()
        root.put(KEY_VERSION, 1)
        val array = JSONArray()
        for (item in items) {
            val obj = JSONObject().apply {
                put(KEY_CONTENT, item.rawContent)
                put(KEY_TYPE, item.parsed.type.name)
                put(KEY_TITLE, item.parsed.displayTitle)
                put(KEY_SCANNED_AT, item.scannedAtMillis)
                item.parsed.extraData["format"]?.let { put(KEY_FORMAT, it) }
            }
            array.put(obj)
            // Keep serialized JSON safely inside Firestore rules content limit
            if (root.apply { put(KEY_ITEMS, array) }.toString().length > MAX_FIRESTORE_CHARS && array.length() > 1) {
                array.remove(array.length() - 1)
                break
            }
        }
        root.put(KEY_ITEMS, array)
        return root.toString()
    }

    fun decode(rawBatchJson: String): List<BatchScannedItem> {
        val trimmed = rawBatchJson.trim()
        if (!trimmed.startsWith("{")) return emptyList()
        return try {
            val root = JSONObject(trimmed)
            val array = root.optJSONArray(KEY_ITEMS) ?: return emptyList()
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val raw = obj.optString(KEY_CONTENT, "")
                    if (raw.isBlank()) continue
                    val scannedAt = obj.optLong(KEY_SCANNED_AT, System.currentTimeMillis())
                    val formatStr = obj.optString(KEY_FORMAT, "")
                    val parsed = if (formatStr.isNotBlank()) {
                        val fmt = runCatching { com.google.zxing.BarcodeFormat.valueOf(formatStr) }
                            .getOrDefault(com.google.zxing.BarcodeFormat.QR_CODE)
                        QRUtils.parseScannedCode(raw, fmt)
                    } else {
                        QRUtils.parseQRContent(raw)
                    }
                    add(
                        BatchScannedItem(
                            id = "${i}_${raw.hashCode()}_$scannedAt",
                            rawContent = raw,
                            parsed = parsed,
                            scannedAtMillis = scannedAt
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun summarizePreview(rawBatchJson: String): String {
        val items = decode(rawBatchJson)
        if (items.isEmpty()) return rawBatchJson
        val firstTwo = items.take(2).joinToString(" • ") {
            it.parsed.displayBody.replace("\n", " ").take(32)
        }
        return if (items.size > 2) {
            "$firstTwo (+${items.size - 2} more)"
        } else {
            firstTwo
        }
    }

    fun formatShareText(title: String, items: List<BatchScannedItem>): String {
        return buildString {
            appendLine(title)
            appendLine("(${items.size} items)")
            appendLine()
            items.forEachIndexed { idx, item ->
                appendLine("${idx + 1}. [${item.parsed.type.name}] ${item.rawContent}")
            }
        }.trim()
    }
}
