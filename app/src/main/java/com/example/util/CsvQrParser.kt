package com.example.util

import android.content.ContentResolver
import android.net.Uri
import java.io.ByteArrayOutputStream

data class CsvTable(
    val headers: List<String>,
    val rows: List<List<String>>,
    val hasHeader: Boolean,
    val columnCount: Int
)

data class CsvQrEntry(
    val rowIndex: Int,
    val label: String,
    val content: String
)

object CsvQrParser {
    const val MAX_CSV_BYTES = 2 * 1024 * 1024 // 2 MB guard
    const val MAX_BULK_ROWS = 200

    val SAMPLE_CSV = """
        label,content
        Company Website,https://qrmaster.app
        Guest Wi-Fi,WIFI:S:OfficeGuest;T:WPA;P:Welcome2026;;
        Support Email,mailto:support@qrmaster.app?subject=QR%20Support
        Headquarters Map,"geo:28.6139,77.2090?q=28.6139,77.2090(New%20Delhi)"
        Product Tag,"SKU-1042, Matte Black Stand"
    """.trimIndent()

    private val KNOWN_HEADER_KEYWORDS = setOf(
        "label", "title", "name", "id", "sku", "tag", "item", "product",
        "content", "data", "value", "qr", "url", "link", "website", "text",
        "payload", "code", "message", "note", "description", "email", "phone"
    )

    private val PREFERRED_CONTENT_HEADERS = listOf(
        "content", "qr", "qrcode", "qr_code", "url", "link", "website",
        "data", "value", "payload", "text", "message", "code"
    )

    private val PREFERRED_LABEL_HEADERS = listOf(
        "label", "title", "name", "item", "product", "tag", "id", "sku", "description"
    )

    /**
     * Parses RFC-4180 CSV text (UTF-8 BOM, quoted fields, escaped quotes "", CRLF/LF, newlines inside quotes).
     */
    fun parseRawRows(rawText: String): List<List<String>> {
        val cleaned = rawText.removePrefix("\uFEFF")
        if (cleaned.isBlank()) return emptyList()

        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        val length = cleaned.length

        while (i < length) {
            val ch = cleaned[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < length && cleaned[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> {
                        if (currentField.isEmpty()) {
                            inQuotes = true
                        } else {
                            currentField.append(ch)
                        }
                    }
                    ',' -> {
                        currentRow.add(currentField.toString().trim())
                        currentField.setLength(0)
                    }
                    '\r', '\n' -> {
                        if (ch == '\r' && i + 1 < length && cleaned[i + 1] == '\n') {
                            i++
                        }
                        currentRow.add(currentField.toString().trim())
                        currentField.setLength(0)
                        if (currentRow.any { it.isNotBlank() }) {
                            rows.add(currentRow)
                        }
                        currentRow = mutableListOf()
                    }
                    else -> currentField.append(ch)
                }
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString().trim())
            if (currentRow.any { it.isNotBlank() }) {
                rows.add(currentRow)
            }
        }

        return rows
    }

    fun buildTable(rawText: String, hasHeaderOverride: Boolean? = null): CsvTable {
        val rawRows = parseRawRows(rawText)
        if (rawRows.isEmpty()) {
            return CsvTable(
                headers = emptyList(),
                rows = emptyList(),
                hasHeader = hasHeaderOverride ?: true,
                columnCount = 0
            )
        }

        val colCount = rawRows.maxOf { it.size }.coerceAtLeast(1)
        val normalized = rawRows.map { row ->
            if (row.size == colCount) row else row + List(colCount - row.size) { "" }
        }

        val hasHeader = hasHeaderOverride ?: detectHasHeader(normalized)
        val headers = if (hasHeader) {
            normalized.first().mapIndexed { idx, cell ->
                cell.trim().ifEmpty { "Column ${idx + 1}" }
            }
        } else {
            List(colCount) { idx -> "Column ${idx + 1}" }
        }

        val dataRows = if (hasHeader) normalized.drop(1) else normalized
        return CsvTable(
            headers = headers,
            rows = dataRows,
            hasHeader = hasHeader,
            columnCount = colCount
        )
    }

    private fun detectHasHeader(rows: List<List<String>>): Boolean {
        if (rows.size < 2) return false
        val firstRow = rows.first()
        val hasPayloadPattern = firstRow.any { cell ->
            val lower = cell.lowercase()
            lower.contains("://") ||
                lower.startsWith("wifi:") ||
                lower.startsWith("mailto:") ||
                lower.startsWith("tel:") ||
                lower.startsWith("geo:") ||
                lower.startsWith("smsto:") ||
                lower.startsWith("begin:vcard")
        }
        if (hasPayloadPattern) return false

        val keywordMatches = firstRow.count { cell ->
            val norm = cell.trim().lowercase().replace(" ", "_")
            norm in KNOWN_HEADER_KEYWORDS
        }
        if (keywordMatches > 0) return true

        val secondRow = rows[1]
        val secondHasPayloadOrDigits = secondRow.any { cell ->
            val lower = cell.lowercase()
            lower.contains("://") ||
                lower.contains("@") ||
                cell.any { it.isDigit() }
        }
        val firstIsAllLabelLike = firstRow.all { cell ->
            cell.isNotBlank() && cell.length <= 28 && cell.none { it.isDigit() }
        }
        return firstIsAllLabelLike && secondHasPayloadOrDigits
    }

    fun suggestContentColumn(table: CsvTable): Int {
        if (table.columnCount <= 1) return 0
        if (table.hasHeader) {
            for (keyword in PREFERRED_CONTENT_HEADERS) {
                val match = table.headers.indexOfFirst {
                    it.trim().lowercase().replace(" ", "_") == keyword
                }
                if (match >= 0) return match
            }
            for (keyword in PREFERRED_CONTENT_HEADERS) {
                val partial = table.headers.indexOfFirst {
                    it.trim().lowercase().contains(keyword)
                }
                if (partial >= 0) return partial
            }
        }

        var bestIndex = 0
        var bestScore = -1
        for (col in 0 until table.columnCount) {
            var score = 0
            table.rows.take(15).forEach { row ->
                val v = row.getOrNull(col).orEmpty().trim()
                if (v.isNotEmpty()) {
                    score += 1
                    val lower = v.lowercase()
                    if (lower.startsWith("http://") || lower.startsWith("https://") ||
                        lower.startsWith("wifi:") || lower.startsWith("mailto:") ||
                        lower.startsWith("geo:") || lower.startsWith("tel:") ||
                        lower.startsWith("smsto:")
                    ) {
                        score += 5
                    }
                    if (v.length >= 12) score += 1
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestIndex = col
            }
        }
        return bestIndex
    }

    fun suggestLabelColumn(table: CsvTable, contentColumnIndex: Int): Int? {
        if (table.columnCount <= 1) return null
        if (table.hasHeader) {
            for (keyword in PREFERRED_LABEL_HEADERS) {
                val match = table.headers.indexOfFirst {
                    it.trim().lowercase().replace(" ", "_") == keyword
                }
                if (match >= 0 && match != contentColumnIndex) return match
            }
        }
        return (0 until table.columnCount).firstOrNull { it != contentColumnIndex }
    }

    fun extractEntries(
        table: CsvTable,
        contentColumnIndex: Int,
        labelColumnIndex: Int?,
        maxRows: Int = MAX_BULK_ROWS
    ): List<CsvQrEntry> {
        if (table.columnCount == 0 || table.rows.isEmpty()) return emptyList()
        val safeContentCol = contentColumnIndex.coerceIn(0, table.columnCount - 1)
        val safeLabelCol = labelColumnIndex?.takeIf { it in 0 until table.columnCount }

        val entries = mutableListOf<CsvQrEntry>()
        for ((idx, row) in table.rows.withIndex()) {
            val content = row.getOrNull(safeContentCol)?.trim().orEmpty()
            if (content.isEmpty()) continue
            val rawLabel = safeLabelCol?.let { row.getOrNull(it)?.trim() }.orEmpty()
            val label = rawLabel.ifEmpty {
                val preview = content.replace("\n", " ")
                if (preview.length > 26) preview.take(26) + "..." else preview
            }
            entries.add(
                CsvQrEntry(
                    rowIndex = idx + 1,
                    label = label,
                    content = content
                )
            )
            if (entries.size >= maxRows) break
        }
        return entries
    }

    fun readCsvFromContentResolver(contentResolver: ContentResolver, uri: Uri): Result<String> {
        return runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(8192)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_CSV_BYTES) {
                        throw IllegalArgumentException("CSV file exceeds 2 MB limit")
                    }
                    out.write(buffer, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            } ?: throw IllegalStateException("Unable to open CSV file stream")
        }
    }
}
