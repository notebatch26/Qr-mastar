package com.example.util

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.MultiFormatWriter
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.EnumMap

enum class QRType {
    TEXT, URL, WIFI, PHONE, EMAIL, SMS, CONTACT, LOCATION, BARCODE
}

data class ScannedBarcodeResult(
    val text: String,
    val format: BarcodeFormat
)

enum class BarcodeFormatOption(
    val format: BarcodeFormat,
    val label: String,
    val is2D: Boolean,
    val ruleHint: String,
    val sampleValue: String
) {
    CODE_128(BarcodeFormat.CODE_128, "Code 128", false, "Any ASCII text or numbers", "QRMASTER-128"),
    EAN_13(BarcodeFormat.EAN_13, "EAN-13", false, "12 or 13 digits (0-9)", "5901234123457"),
    EAN_8(BarcodeFormat.EAN_8, "EAN-8", false, "7 or 8 digits (0-9)", "96385074"),
    UPC_A(BarcodeFormat.UPC_A, "UPC-A", false, "11 or 12 digits (0-9)", "036000291452"),
    UPC_E(BarcodeFormat.UPC_E, "UPC-E", false, "7 or 8 digits starting with 0 or 1", "01234565"),
    CODE_39(BarcodeFormat.CODE_39, "Code 39", false, "A-Z, 0-9, space, - . $ / + %", "ITEM-39A"),
    CODE_93(BarcodeFormat.CODE_93, "Code 93", false, "A-Z, 0-9, space, - . $ / + %", "PACK-93B"),
    ITF(BarcodeFormat.ITF, "ITF (2 of 5)", false, "Even count of digits (e.g. 14)", "12345678901234"),
    CODABAR(BarcodeFormat.CODABAR, "Codabar", false, "Digits 0-9 and - $ : / . +", "A123456B"),
    PDF_417(BarcodeFormat.PDF_417, "PDF417", true, "Text, IDs, or shipping data", "ID:QRMASTER|CODE:001"),
    AZTEC(BarcodeFormat.AZTEC, "Aztec", true, "Tickets, passes, or text", "TICKET:QRMASTER-AZTEC"),
    DATA_MATRIX(BarcodeFormat.DATA_MATRIX, "Data Matrix", true, "Compact serial or text", "SN-DM-2026-0091")
}

data class ParsedQR(
    val type: QRType,
    val displayTitle: String,
    val displayBody: String,
    val rawContent: String,
    val extraData: Map<String, String> = emptyMap()
)

object QRUtils {

    val ALL_SUPPORTED_BARCODE_FORMATS: List<BarcodeFormat> = listOf(
        BarcodeFormat.QR_CODE,
        BarcodeFormat.AZTEC,
        BarcodeFormat.DATA_MATRIX,
        BarcodeFormat.PDF_417,
        BarcodeFormat.EAN_13,
        BarcodeFormat.EAN_8,
        BarcodeFormat.UPC_A,
        BarcodeFormat.UPC_E,
        BarcodeFormat.CODE_128,
        BarcodeFormat.CODE_39,
        BarcodeFormat.CODE_93,
        BarcodeFormat.ITF,
        BarcodeFormat.CODABAR
    )

    fun formatDisplayName(format: BarcodeFormat): String = when (format) {
        BarcodeFormat.QR_CODE -> "QR Code"
        BarcodeFormat.CODE_128 -> "Code 128"
        BarcodeFormat.EAN_13 -> "EAN-13"
        BarcodeFormat.EAN_8 -> "EAN-8"
        BarcodeFormat.UPC_A -> "UPC-A"
        BarcodeFormat.UPC_E -> "UPC-E"
        BarcodeFormat.CODE_39 -> "Code 39"
        BarcodeFormat.CODE_93 -> "Code 93"
        BarcodeFormat.ITF -> "ITF"
        BarcodeFormat.CODABAR -> "Codabar"
        BarcodeFormat.PDF_417 -> "PDF417"
        BarcodeFormat.AZTEC -> "Aztec"
        BarcodeFormat.DATA_MATRIX -> "Data Matrix"
        else -> format.name.replace('_', ' ')
    }

    fun parseScannedCode(content: String, format: BarcodeFormat = BarcodeFormat.QR_CODE): ParsedQR {
        if (format == BarcodeFormat.QR_CODE) {
            return parseQRContent(content)
        }
        val label = formatDisplayName(format)
        return ParsedQR(
            type = QRType.BARCODE,
            displayTitle = "$label Barcode",
            displayBody = "Format: $label\nValue: ${content.trim()}",
            rawContent = content,
            extraData = mapOf(
                "format" to format.name,
                "formatLabel" to label
            )
        )
    }

    /**
     * Parse raw string into structured information
     */
    fun parseQRContent(content: String): ParsedQR {
        val trimmed = content.trim()
        return when {
            trimmed.startsWith("WIFI:", ignoreCase = true) -> {
                // WIFI:S:MyNetwork;T:WPA;P:MyPassword;;
                val ssid = extractWifiParam(trimmed, "S:")
                val password = extractWifiParam(trimmed, "P:")
                val authType = extractWifiParam(trimmed, "T:")
                val body = buildString {
                    append("Network: ").append(ssid)
                    if (authType.isNotEmpty()) append(" ($authType)")
                    if (password.isNotEmpty()) append("\nPassword: ").append(password)
                }
                ParsedQR(
                    type = QRType.WIFI,
                    displayTitle = "Wi-Fi Network",
                    displayBody = body,
                    rawContent = content,
                    extraData = mapOf("ssid" to ssid, "password" to password, "auth" to authType)
                )
            }
            trimmed.startsWith("BEGIN:VCARD", ignoreCase = true) -> {
                // vCard contact
                val name = extractVCardParam(trimmed, "FN:") ?: extractVCardParam(trimmed, "N:") ?: "Unknown Contact"
                val phone = extractVCardParam(trimmed, "TEL:") ?: extractVCardParam(trimmed, "TEL;CELL:") ?: ""
                val email = extractVCardParam(trimmed, "EMAIL:") ?: extractVCardParam(trimmed, "EMAIL;PREF;INTERNET:") ?: ""
                val org = extractVCardParam(trimmed, "ORG:") ?: ""
                val body = buildString {
                    append("Name: ").append(name)
                    if (phone.isNotEmpty()) append("\nPhone: ").append(phone)
                    if (email.isNotEmpty()) append("\nEmail: ").append(email)
                    if (org.isNotEmpty()) append("\nOrganization: ").append(org)
                }
                ParsedQR(
                    type = QRType.CONTACT,
                    displayTitle = "Contact Card (vCard)",
                    displayBody = body,
                    rawContent = content,
                    extraData = mapOf("name" to name, "phone" to phone, "email" to email, "org" to org)
                )
            }
            trimmed.startsWith("MECARD:", ignoreCase = true) -> {
                // MECARD:N:Name;TEL:1234;EMAIL:a@b.com;;
                val name = extractMeCardParam(trimmed, "N:") ?: "Unknown Contact"
                val phone = extractMeCardParam(trimmed, "TEL:") ?: ""
                val email = extractMeCardParam(trimmed, "EMAIL:") ?: ""
                val body = buildString {
                    append("Name: ").append(name)
                    if (phone.isNotEmpty()) append("\nPhone: ").append(phone)
                    if (email.isNotEmpty()) append("\nEmail: ").append(email)
                }
                ParsedQR(
                    type = QRType.CONTACT,
                    displayTitle = "Contact Card (MeCard)",
                    displayBody = body,
                    rawContent = content,
                    extraData = mapOf("name" to name, "phone" to phone, "email" to email)
                )
            }
            trimmed.startsWith("tel:", ignoreCase = true) -> {
                val phone = trimmed.substring(4)
                ParsedQR(
                    type = QRType.PHONE,
                    displayTitle = "Phone Number",
                    displayBody = "Phone: $phone",
                    rawContent = content,
                    extraData = mapOf("phone" to phone)
                )
            }
            trimmed.startsWith("smsto:", ignoreCase = true) -> {
                // smsto:phone:message
                val parts = trimmed.substring(6).split(":", limit = 2)
                val phone = parts.getOrNull(0) ?: ""
                val msg = parts.getOrNull(1) ?: ""
                val body = buildString {
                    append("To: ").append(phone)
                    if (msg.isNotEmpty()) append("\nMessage: ").append(msg)
                }
                ParsedQR(
                    type = QRType.SMS,
                    displayTitle = "SMS Message",
                    displayBody = body,
                    rawContent = content,
                    extraData = mapOf("phone" to phone, "message" to msg)
                )
            }
            trimmed.startsWith("sms:", ignoreCase = true) -> {
                val parts = trimmed.substring(4).split("?", limit = 2)
                val phone = parts.getOrNull(0) ?: ""
                val queryParams = parts.getOrNull(1) ?: ""
                val msg = if (queryParams.startsWith("body=", ignoreCase = true)) queryParams.substring(5) else ""
                val body = buildString {
                    append("To: ").append(phone)
                    if (msg.isNotEmpty()) append("\nMessage: ").append(msg)
                }
                ParsedQR(
                    type = QRType.SMS,
                    displayTitle = "SMS Message",
                    displayBody = body,
                    rawContent = content,
                    extraData = mapOf("phone" to phone, "message" to msg)
                )
            }
            trimmed.startsWith("mailto:", ignoreCase = true) -> {
                // mailto:abc@xyz.com?subject=Hi&body=Hello
                val emailUri = trimmed.substring(7)
                val emailParts = emailUri.split("?", limit = 2)
                val email = emailParts.getOrNull(0) ?: ""
                val queryParams = emailParts.getOrNull(1) ?: ""
                var subject = ""
                var mailBody = ""
                queryParams.split("&").forEach { param ->
                    val kv = param.split("=", limit = 2)
                    if (kv.size == 2) {
                        when (kv[0].lowercase()) {
                            "subject" -> subject = java.net.URLDecoder.decode(kv[1], "UTF-8")
                            "body" -> mailBody = java.net.URLDecoder.decode(kv[1], "UTF-8")
                        }
                    }
                }
                val body = buildString {
                    append("Email: ").append(email)
                    if (subject.isNotEmpty()) append("\nSubject: ").append(subject)
                    if (mailBody.isNotEmpty()) append("\nBody: ").append(mailBody)
                }
                ParsedQR(
                    type = QRType.EMAIL,
                    displayTitle = "Email Message",
                    displayBody = body,
                    rawContent = content,
                    extraData = mapOf("email" to email, "subject" to subject, "body" to mailBody)
                )
            }
            trimmed.startsWith("geo:", ignoreCase = true) -> {
                val (lat, lng, label) = parseGeoUri(trimmed)
                val body = buildString {
                    if (label.isNotEmpty()) append("Place: ").append(label).append("\n")
                    if (lat.isNotEmpty() && lng.isNotEmpty()) append("Coordinates: $lat, $lng")
                    else append(trimmed)
                }
                ParsedQR(
                    type = QRType.LOCATION,
                    displayTitle = if (label.isNotEmpty()) "Location: $label" else "Map Location",
                    displayBody = body,
                    rawContent = content,
                    extraData = mapOf("lat" to lat, "lng" to lng, "label" to label)
                )
            }
            (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) &&
                isMapUrl(trimmed) -> {
                val (lat, lng, label) = parseMapUrl(trimmed)
                val body = buildString {
                    if (label.isNotEmpty()) append("Place: ").append(label).append("\n")
                    if (lat.isNotEmpty() && lng.isNotEmpty()) append("Coordinates: $lat, $lng\n")
                    append(trimmed)
                }
                ParsedQR(
                    type = QRType.LOCATION,
                    displayTitle = if (label.isNotEmpty()) "Map: $label" else "Map Location",
                    displayBody = body,
                    rawContent = content,
                    extraData = mapOf("lat" to lat, "lng" to lng, "label" to label, "url" to trimmed)
                )
            }
            trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> {
                ParsedQR(
                    type = QRType.URL,
                    displayTitle = "Website Link",
                    displayBody = trimmed,
                    rawContent = content,
                    extraData = mapOf("url" to trimmed)
                )
            }
            trimmed.matches(Regex("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$")) -> {
                // URL without protocol
                val url = "https://$trimmed"
                ParsedQR(
                    type = QRType.URL,
                    displayTitle = "Website Link",
                    displayBody = url,
                    rawContent = content,
                    extraData = mapOf("url" to url)
                )
            }
            else -> {
                ParsedQR(
                    type = QRType.TEXT,
                    displayTitle = "Text Note",
                    displayBody = trimmed,
                    rawContent = content
                )
            }
        }
    }

    private fun extractWifiParam(content: String, param: String): String {
        val index = content.indexOf(param, ignoreCase = true)
        if (index == -1) return ""
        val start = index + param.length
        val end = content.indexOf(";", start)
        return if (end == -1) content.substring(start) else content.substring(start, end)
    }

    private fun extractVCardParam(content: String, param: String): String? {
        val index = content.indexOf(param, ignoreCase = true)
        if (index == -1) return null
        val start = index + param.length
        val end = content.indexOf("\n", start)
        return (if (end == -1) content.substring(start) else content.substring(start, end)).trim()
    }

    private fun extractMeCardParam(content: String, param: String): String? {
        val index = content.indexOf(param, ignoreCase = true)
        if (index == -1) return null
        val start = index + param.length
        val end = content.indexOf(";", start)
        return (if (end == -1) content.substring(start) else content.substring(start, end)).trim()
    }

    /**
     * Generate structured strings for QR encoding based on input type
     */
    fun formatWifiQR(ssid: String, pass: String, type: String): String {
        return "WIFI:S:$ssid;T:$type;P:$pass;;"
    }

    fun formatVCardQR(name: String, phone: String, email: String, org: String): String {
        return "BEGIN:VCARD\nVERSION:3.0\nFN:$name\nTEL:$phone\nEMAIL:$email\nORG:$org\nEND:VCARD"
    }

    fun formatEmailQR(email: String, subject: String, body: String): String {
        val encodedSubject = java.net.URLEncoder.encode(subject, "UTF-8").replace("+", "%20")
        val encodedBody = java.net.URLEncoder.encode(body, "UTF-8").replace("+", "%20")
        return "mailto:$email?subject=$encodedSubject&body=$encodedBody"
    }

    fun formatSmsQR(phone: String, body: String): String {
        return "smsto:$phone:$body"
    }

    fun formatLocationQR(lat: String, lng: String, label: String = ""): String {
        val cleanLat = lat.trim()
        val cleanLng = lng.trim()
        val cleanLabel = label.trim()
        if (cleanLat.isEmpty() || cleanLng.isEmpty()) return ""
        return if (cleanLabel.isNotEmpty()) {
            val encodedLabel = java.net.URLEncoder.encode(cleanLabel, "UTF-8").replace("+", "%20")
            "geo:$cleanLat,$cleanLng?q=$cleanLat,$cleanLng($encodedLabel)"
        } else {
            "geo:$cleanLat,$cleanLng"
        }
    }

    private fun isMapUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("maps.google.") ||
            lower.contains("google.com/maps") ||
            lower.contains("maps.app.goo.gl") ||
            lower.contains("openstreetmap.org")
    }

    private fun parseGeoUri(uri: String): Triple<String, String, String> {
        val afterPrefix = uri.substring(4)
        val mainAndQuery = afterPrefix.split("?", limit = 2)
        val coordsPart = mainAndQuery.getOrNull(0).orEmpty()
        val queryPart = mainAndQuery.getOrNull(1).orEmpty()
        val coordParts = coordsPart.split(",")
        var lat = coordParts.getOrNull(0)?.trim().orEmpty()
        var lng = coordParts.getOrNull(1)?.trim().orEmpty()
        var label = ""
        if (queryPart.isNotEmpty()) {
            queryPart.split("&").forEach { param ->
                val kv = param.split("=", limit = 2)
                if (kv.size == 2 && kv[0].equals("q", ignoreCase = true)) {
                    val decoded = runCatching { java.net.URLDecoder.decode(kv[1], "UTF-8") }.getOrDefault(kv[1])
                    val labelMatch = Regex("""\(([^)]+)\)""").find(decoded)
                    if (labelMatch != null) {
                        label = labelMatch.groupValues[1]
                    }
                    if (lat.isEmpty() || lng.isEmpty() || (lat == "0" && lng == "0")) {
                        val coordMatch = Regex("""(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)""").find(decoded)
                        if (coordMatch != null) {
                            lat = coordMatch.groupValues[1]
                            lng = coordMatch.groupValues[2]
                        } else if (label.isEmpty()) {
                            label = decoded
                        }
                    }
                }
            }
        }
        return Triple(lat, lng, label)
    }

    private fun parseMapUrl(url: String): Triple<String, String, String> {
        val decoded = runCatching { java.net.URLDecoder.decode(url, "UTF-8") }.getOrDefault(url)
        val atMatch = Regex("""@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""").find(decoded)
        val queryCoordMatch = Regex("""[?&](?:q|query|ll)=(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""").find(decoded)
        val osmMatch = Regex("""#map=\d+/(-?\d+(?:\.\d+)?)/(-?\d+(?:\.\d+)?)""").find(decoded)
        val match = atMatch ?: queryCoordMatch ?: osmMatch
        val lat = match?.groupValues?.getOrNull(1).orEmpty()
        val lng = match?.groupValues?.getOrNull(2).orEmpty()
        val labelMatch = Regex("""[?&]q=([^&(]+)""").find(decoded)
        val rawQ = labelMatch?.groupValues?.getOrNull(1).orEmpty()
        val label = if (rawQ.isNotEmpty() && !rawQ.matches(Regex("""^-?\d+(?:\.\d+)?,-?\d+(?:\.\d+)?$"""))) {
            rawQ.replace('+', ' ')
        } else {
            ""
        }
        return Triple(lat, lng, label)
    }

    /**
     * Decode and center-crop an uploaded logo image into a crisp square ARGB_8888 Bitmap.
     */
    @Suppress("DEPRECATION")
    fun decodeCenterLogoBitmap(
        contentResolver: ContentResolver,
        uri: Uri,
        targetSize: Int = 256
    ): Bitmap? {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val minSide = minOf(info.size.width, info.size.height).coerceAtLeast(1)
                if (minSide > targetSize * 2) {
                    val scale = (targetSize * 2f) / minSide.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            MediaStore.Images.Media.getBitmap(contentResolver, uri)
        } ?: return null

        val side = minOf(raw.width, raw.height).coerceAtLeast(1)
        val cropLeft = (raw.width - side) / 2
        val cropTop = (raw.height - side) / 2
        val squareBitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(squareBitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val srcRect = Rect(cropLeft, cropTop, cropLeft + side, cropTop + side)
        val dstRect = Rect(0, 0, targetSize, targetSize)
        canvas.drawBitmap(raw, srcRect, dstRect, paint)
        if (raw !== squareBitmap && !raw.isRecycled) {
            raw.recycle()
        }
        return squareBitmap
    }

    /**
     * Pure Kotlin WCAG 2.1 contrast ratio between two ARGB colors (1.0 to 21.0).
     */
    fun calculateContrastRatio(fgColor: Int, bgColor: Int): Double {
        fun channelLinear(c8: Int): Double {
            val srgb = (c8 and 0xFF) / 255.0
            return if (srgb <= 0.03928) srgb / 12.92 else Math.pow((srgb + 0.055) / 1.055, 2.4)
        }
        fun relativeLuminance(argb: Int): Double {
            val r = channelLinear(argb shr 16)
            val g = channelLinear(argb shr 8)
            val b = channelLinear(argb)
            return 0.2126 * r + 0.7152 * g + 0.0722 * b
        }
        val l1 = relativeLuminance(fgColor)
        val l2 = relativeLuminance(bgColor)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * Parse a 6-digit hex color string (with or without leading '#') into an opaque ARGB Int.
     */
    fun parseHexColorOrNull(hexInput: String): Int? {
        val cleaned = hexInput.trim().removePrefix("#")
        if (!cleaned.matches(Regex("^[0-9A-Fa-f]{6}$"))) return null
        val rgb = cleaned.toInt(16)
        return (0xFF shl 24) or rgb
    }

    /**
     * Generate styled QR Code bitmap with customization and optional preset or custom image logo.
     */
    fun generateQRCode(
        content: String,
        size: Int = 768,
        fgColor: Int = -16777216, // Default Black
        bgColor: Int = -1,        // Default White
        eyeStyle: String = "SQUARE", // SQUARE, ROUNDED, CIRCLE, LEAF
        dotStyle: String = "SQUARE", // SQUARE, ROUNDED_DOTS, CIRCLE_DOTS, DIAMOND
        centerLogoType: String? = null, // WIFI, LINK, PHONE, EMAIL, SMS, CONTACT, STAR, CUSTOM
        customLogoBitmap: Bitmap? = null,
        logoShape: String = "ROUNDED", // ROUNDED, CIRCLE, SQUARE
        logoSizeFraction: Float = 0.22f
    ): Bitmap {
        val hints: EnumMap<EncodeHintType, Any> = EnumMap(EncodeHintType::class.java)
        hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
        hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.H // High error correction (30%) for center logo
        hints[EncodeHintType.MARGIN] = 1 // Minimal default margin

        val multiFormatWriter = MultiFormatWriter()
        val bitMatrix = multiFormatWriter.encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        val matrixWidth = bitMatrix.width
        val matrixHeight = bitMatrix.height

        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Draw background
        val bgPaint = Paint().apply {
            color = bgColor
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        val fgPaint = Paint().apply {
            color = fgColor
            style = Paint.Style.FILL
            isAntiAlias = true
        }

        val cellSize = size.toFloat() / matrixWidth

        // Finder patterns definition (top-left, top-right, bottom-left) - 7x7 modules
        fun isFinderPattern(x: Int, y: Int): Boolean {
            return (x < 7 && y < 7) ||
                   (x >= matrixWidth - 7 && y < 7) ||
                   (x < 7 && y >= matrixHeight - 7)
        }

        val hasCustomLogo = customLogoBitmap != null
        val hasPresetLogo = !centerLogoType.isNullOrBlank() && centerLogoType != "NONE" && centerLogoType != "CUSTOM"
        val enableLogoSpace = hasCustomLogo || hasPresetLogo

        val clampedFraction = logoSizeFraction.coerceIn(0.14f, 0.25f)
        val halfModules = ((matrixWidth * clampedFraction) / 2f).toInt().coerceAtLeast(2)
        val centerModule = matrixWidth / 2
        val centerStartModule = (centerModule - halfModules).coerceAtLeast(8)
        val centerEndModule = (centerModule + halfModules).coerceAtMost(matrixWidth - 9)

        for (x in 0 until matrixWidth) {
            for (y in 0 until matrixHeight) {
                if (bitMatrix.get(x, y)) {
                    if (enableLogoSpace && x in centerStartModule..centerEndModule && y in centerStartModule..centerEndModule) {
                        continue
                    }

                    val left = x * cellSize
                    val top = y * cellSize
                    val right = (x + 1) * cellSize
                    val bottom = (y + 1) * cellSize

                    if (isFinderPattern(x, y)) {
                        val eyeType = when (eyeStyle) {
                            "ROUNDED" -> "ROUNDED"
                            "CIRCLE" -> "CIRCLE"
                            "LEAF" -> "LEAF"
                            else -> "SQUARE"
                        }

                        if (eyeType == "ROUNDED") {
                            val isTopLeftEye = (x == 0 && y == 0)
                            val isTopRightEye = (x == matrixWidth - 7 && y == 0)
                            val isBottomLeftEye = (x == 0 && y == matrixHeight - 7)

                            if (isTopLeftEye || isTopRightEye || isBottomLeftEye) {
                                val eyeLeft = x * cellSize
                                val eyeTop = y * cellSize
                                val eyeSize = 7 * cellSize

                                fgPaint.style = Paint.Style.STROKE
                                fgPaint.strokeWidth = cellSize
                                val outerRect = RectF(
                                    eyeLeft + cellSize / 2f,
                                    eyeTop + cellSize / 2f,
                                    eyeLeft + eyeSize - cellSize / 2f,
                                    eyeTop + eyeSize - cellSize / 2f
                                )
                                canvas.drawRoundRect(outerRect, cellSize * 1.5f, cellSize * 1.5f, fgPaint)

                                fgPaint.style = Paint.Style.FILL
                                val innerRect = RectF(
                                    eyeLeft + 2 * cellSize,
                                    eyeTop + 2 * cellSize,
                                    eyeLeft + 5 * cellSize,
                                    eyeTop + 5 * cellSize
                                )
                                canvas.drawRoundRect(innerRect, cellSize, cellSize, fgPaint)
                            }
                        } else if (eyeType == "CIRCLE") {
                            val isTopLeftEye = (x == 0 && y == 0)
                            val isTopRightEye = (x == matrixWidth - 7 && y == 0)
                            val isBottomLeftEye = (x == 0 && y == matrixHeight - 7)

                            if (isTopLeftEye || isTopRightEye || isBottomLeftEye) {
                                val eyeLeft = x * cellSize
                                val eyeTop = y * cellSize
                                val eyeSize = 7 * cellSize

                                fgPaint.style = Paint.Style.STROKE
                                fgPaint.strokeWidth = cellSize
                                val outerRadius = (eyeSize - cellSize) / 2f
                                canvas.drawCircle(
                                    eyeLeft + eyeSize / 2f,
                                    eyeTop + eyeSize / 2f,
                                    outerRadius,
                                    fgPaint
                                )

                                fgPaint.style = Paint.Style.FILL
                                val innerRadius = 1.5f * cellSize
                                canvas.drawCircle(
                                    eyeLeft + eyeSize / 2f,
                                    eyeTop + eyeSize / 2f,
                                    innerRadius,
                                    fgPaint
                                )
                            }
                        } else if (eyeType == "LEAF") {
                            val isTopLeftEye = (x == 0 && y == 0)
                            val isTopRightEye = (x == matrixWidth - 7 && y == 0)
                            val isBottomLeftEye = (x == 0 && y == matrixHeight - 7)

                            if (isTopLeftEye || isTopRightEye || isBottomLeftEye) {
                                val eyeLeft = x * cellSize
                                val eyeTop = y * cellSize
                                val eyeSize = 7 * cellSize

                                fgPaint.style = Paint.Style.STROKE
                                fgPaint.strokeWidth = cellSize
                                val outerRect = RectF(
                                    eyeLeft + cellSize / 2f,
                                    eyeTop + cellSize / 2f,
                                    eyeLeft + eyeSize - cellSize / 2f,
                                    eyeTop + eyeSize - cellSize / 2f
                                )
                                val outerRound = cellSize * 2.2f
                                val outerSharp = cellSize * 0.25f
                                val outerRadii = floatArrayOf(
                                    outerRound, outerRound,
                                    outerSharp, outerSharp,
                                    outerRound, outerRound,
                                    outerSharp, outerSharp
                                )
                                val outerPath = Path().apply {
                                    addRoundRect(outerRect, outerRadii, Path.Direction.CW)
                                }
                                canvas.drawPath(outerPath, fgPaint)

                                fgPaint.style = Paint.Style.FILL
                                val innerRect = RectF(
                                    eyeLeft + 2 * cellSize,
                                    eyeTop + 2 * cellSize,
                                    eyeLeft + 5 * cellSize,
                                    eyeTop + 5 * cellSize
                                )
                                val innerRound = cellSize * 1.15f
                                val innerSharp = cellSize * 0.2f
                                val innerRadii = floatArrayOf(
                                    innerRound, innerRound,
                                    innerSharp, innerSharp,
                                    innerRound, innerRound,
                                    innerSharp, innerSharp
                                )
                                val innerPath = Path().apply {
                                    addRoundRect(innerRect, innerRadii, Path.Direction.CW)
                                }
                                canvas.drawPath(innerPath, fgPaint)
                            }
                        } else {
                            fgPaint.style = Paint.Style.FILL
                            canvas.drawRect(left, top, right, bottom, fgPaint)
                        }
                    } else {
                        fgPaint.style = Paint.Style.FILL
                        when (dotStyle) {
                            "ROUNDED_DOTS" -> {
                                val padding = cellSize * 0.1f
                                val rect = RectF(left + padding, top + padding, right - padding, bottom - padding)
                                canvas.drawRoundRect(rect, cellSize * 0.4f, cellSize * 0.4f, fgPaint)
                            }
                            "CIRCLE_DOTS" -> {
                                val cx = (left + right) / 2f
                                val cy = (top + bottom) / 2f
                                canvas.drawCircle(cx, cy, cellSize * 0.42f, fgPaint)
                            }
                            "DIAMOND" -> {
                                val cx = (left + right) / 2f
                                val cy = (top + bottom) / 2f
                                val r = cellSize * 0.48f
                                val path = Path().apply {
                                    moveTo(cx, cy - r)
                                    lineTo(cx + r, cy)
                                    lineTo(cx, cy + r)
                                    lineTo(cx - r, cy)
                                    close()
                                }
                                canvas.drawPath(path, fgPaint)
                            }
                            else -> {
                                canvas.drawRect(left, top, right, bottom, fgPaint)
                            }
                        }
                    }
                }
            }
        }

        // Draw central logo (custom image or preset icon)
        if (enableLogoSpace) {
            val logoLeft = centerStartModule * cellSize
            val logoTop = centerStartModule * cellSize
            val logoWidth = (centerEndModule - centerStartModule + 1) * cellSize
            val logoRect = RectF(logoLeft, logoTop, logoLeft + logoWidth, logoTop + logoWidth)
            val cornerRadius = when (logoShape) {
                "CIRCLE" -> logoWidth / 2f
                "SQUARE" -> logoWidth * 0.08f
                else -> logoWidth * 0.24f
            }

            // Crisp background frame separating logo from QR pixels
            val backPaint = Paint().apply {
                color = bgColor
                style = Paint.Style.FILL
                isAntiAlias = true
            }
            if (logoShape == "CIRCLE") {
                canvas.drawCircle(logoRect.centerX(), logoRect.centerY(), logoWidth / 2f, backPaint)
            } else {
                canvas.drawRoundRect(logoRect, cornerRadius, cornerRadius, backPaint)
            }

            if (customLogoBitmap != null) {
                val innerInset = logoWidth * 0.1f
                val innerRect = RectF(
                    logoRect.left + innerInset,
                    logoRect.top + innerInset,
                    logoRect.right - innerInset,
                    logoRect.bottom - innerInset
                )
                val innerRadius = when (logoShape) {
                    "CIRCLE" -> innerRect.width() / 2f
                    "SQUARE" -> innerRect.width() * 0.06f
                    else -> innerRect.width() * 0.2f
                }

                val clipPath = Path().apply {
                    if (logoShape == "CIRCLE") {
                        addOval(innerRect, Path.Direction.CW)
                    } else {
                        addRoundRect(innerRect, innerRadius, innerRadius, Path.Direction.CW)
                    }
                }
                canvas.save()
                canvas.clipPath(clipPath)
                val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                val srcRect = Rect(0, 0, customLogoBitmap.width, customLogoBitmap.height)
                canvas.drawBitmap(customLogoBitmap, srcRect, innerRect, imgPaint)
                canvas.restore()

                val outlinePaint = Paint().apply {
                    color = fgColor
                    alpha = 180
                    style = Paint.Style.STROKE
                    strokeWidth = (cellSize * 0.35f).coerceAtLeast(2f)
                    isAntiAlias = true
                }
                if (logoShape == "CIRCLE") {
                    canvas.drawCircle(logoRect.centerX(), logoRect.centerY(), logoWidth / 2f - outlinePaint.strokeWidth / 2f, outlinePaint)
                } else {
                    canvas.drawRoundRect(logoRect, cornerRadius, cornerRadius, outlinePaint)
                }
            } else if (centerLogoType != null) {
                val outlinePaint = Paint().apply {
                    color = fgColor
                    style = Paint.Style.STROKE
                    strokeWidth = cellSize * 0.4f
                    isAntiAlias = true
                }
                if (logoShape == "CIRCLE") {
                    canvas.drawCircle(logoRect.centerX(), logoRect.centerY(), logoWidth / 2f, outlinePaint)
                } else {
                    canvas.drawRoundRect(logoRect, cornerRadius, cornerRadius, outlinePaint)
                }

                val iconPaint = Paint().apply {
                    color = fgColor
                    style = Paint.Style.STROKE
                    strokeWidth = logoWidth * 0.08f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    isAntiAlias = true
                }

                val padding = logoWidth * 0.25f
                val iconLeft = logoLeft + padding
                val iconTop = logoTop + padding
                val iconSize = logoWidth - 2 * padding

                when (centerLogoType) {
                    "WIFI" -> {
                        val center = logoLeft + logoWidth / 2f
                        val base = logoTop + logoWidth * 0.75f
                        canvas.drawCircle(center, base - 2f, logoWidth * 0.05f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = fgColor
                            style = Paint.Style.FILL
                        })
                        val rect1 = RectF(center - iconSize * 0.4f, base - iconSize * 0.8f, center + iconSize * 0.4f, base)
                        canvas.drawArc(rect1, 220f, 100f, false, iconPaint)
                        val rect2 = RectF(center - iconSize * 0.8f, base - iconSize * 1.2f, center + iconSize * 0.8f, base)
                        canvas.drawArc(rect2, 220f, 100f, false, iconPaint)
                    }
                    "LINK" -> {
                        canvas.drawLine(iconLeft, iconTop + iconSize, iconLeft + iconSize, iconTop, iconPaint)
                        val topRing = RectF(iconLeft + iconSize * 0.4f, iconTop, iconLeft + iconSize, iconTop + iconSize * 0.6f)
                        canvas.drawArc(topRing, 315f, 270f, false, iconPaint)
                        val bottomRing = RectF(iconLeft, iconTop + iconSize * 0.4f, iconLeft + iconSize * 0.6f, iconTop + iconSize)
                        canvas.drawArc(bottomRing, 135f, 270f, false, iconPaint)
                    }
                    "PHONE" -> {
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = fgColor
                            style = Paint.Style.FILL
                        }
                        val path = Path().apply {
                            moveTo(iconLeft + iconSize * 0.2f, iconTop + iconSize * 0.1f)
                            quadTo(iconLeft + iconSize * 0.1f, iconTop + iconSize * 0.4f, iconLeft + iconSize * 0.4f, iconTop + iconSize * 0.7f)
                            quadTo(iconLeft + iconSize * 0.7f, iconTop + iconSize * 0.9f, iconLeft + iconSize * 0.9f, iconTop + iconSize * 0.8f)
                            lineTo(iconLeft + iconSize * 0.8f, iconTop + iconSize * 0.65f)
                            quadTo(iconLeft + iconSize * 0.65f, iconTop + iconSize * 0.75f, iconLeft + iconSize * 0.5f, iconTop + iconSize * 0.5f)
                            quadTo(iconLeft + iconSize * 0.25f, iconTop + iconSize * 0.35f, iconLeft + iconSize * 0.35f, iconTop + iconSize * 0.2f)
                            close()
                        }
                        canvas.drawPath(path, p)
                    }
                    "EMAIL" -> {
                        canvas.drawRect(iconLeft, iconTop + iconSize * 0.15f, iconLeft + iconSize, iconTop + iconSize * 0.85f, iconPaint)
                        canvas.drawLine(iconLeft, iconTop + iconSize * 0.15f, iconLeft + iconSize / 2f, iconTop + iconSize * 0.55f, iconPaint)
                        canvas.drawLine(iconLeft + iconSize, iconTop + iconSize * 0.15f, iconLeft + iconSize / 2f, iconTop + iconSize * 0.55f, iconPaint)
                    }
                    "CONTACT" -> {
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = fgColor
                            style = Paint.Style.FILL
                        }
                        val cx = logoLeft + logoWidth / 2f
                        canvas.drawCircle(cx, logoTop + logoWidth * 0.38f, logoWidth * 0.15f, p)
                        val shoulders = RectF(logoLeft + logoWidth * 0.2f, logoTop + logoWidth * 0.6f, logoLeft + logoWidth * 0.8f, logoTop + logoWidth * 0.95f)
                        canvas.drawArc(shoulders, 180f, 180f, true, p)
                    }
                    "SMS" -> {
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = fgColor
                            style = Paint.Style.FILL
                        }
                        val bubble = RectF(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize * 0.8f)
                        canvas.drawRoundRect(bubble, iconSize * 0.2f, iconSize * 0.2f, p)
                        val tail = Path().apply {
                            moveTo(iconLeft + iconSize * 0.2f, iconTop + iconSize * 0.8f)
                            lineTo(iconLeft + iconSize * 0.1f, iconTop + iconSize)
                            lineTo(iconLeft + iconSize * 0.4f, iconTop + iconSize * 0.8f)
                            close()
                        }
                        canvas.drawPath(tail, p)
                    }
                    "LOCATION" -> {
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = fgColor
                            style = Paint.Style.FILL
                        }
                        val cx = logoLeft + logoWidth / 2f
                        val pinHeadCy = iconTop + iconSize * 0.36f
                        val pinRadius = iconSize * 0.32f
                        val pinPath = Path().apply {
                            addCircle(cx, pinHeadCy, pinRadius, Path.Direction.CW)
                            moveTo(cx - pinRadius * 0.85f, pinHeadCy + pinRadius * 0.45f)
                            lineTo(cx, iconTop + iconSize * 0.96f)
                            lineTo(cx + pinRadius * 0.85f, pinHeadCy + pinRadius * 0.45f)
                            close()
                        }
                        canvas.drawPath(pinPath, p)
                        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = bgColor
                            style = Paint.Style.FILL
                        }
                        canvas.drawCircle(cx, pinHeadCy, pinRadius * 0.4f, holePaint)
                    }
                    else -> {
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = fgColor
                            style = Paint.Style.FILL
                        }
                        val cx = logoLeft + logoWidth / 2f
                        val cy = logoTop + logoWidth / 2f
                        val path = Path()
                        val rOuter = logoWidth * 0.28f
                        val rInner = logoWidth * 0.12f
                        for (i in 0 until 10) {
                            val angle = i * Math.PI / 5 - Math.PI / 2
                            val r = if (i % 2 == 0) rOuter else rInner
                            val xPos = cx + r * Math.cos(angle)
                            val yPos = cy + r * Math.sin(angle)
                            if (i == 0) path.moveTo(xPos.toFloat(), yPos.toFloat()) else path.lineTo(xPos.toFloat(), yPos.toFloat())
                        }
                        path.close()
                        canvas.drawPath(path, p)
                    }
                }
            }
        }

        return bitmap
    }

    /**
     * Validate and normalize user input before encoding a barcode. Returns null if valid, or an error string.
     */
    fun validateBarcodeInput(content: String, format: BarcodeFormat): String? {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return "Please enter barcode data."
        return when (format) {
            BarcodeFormat.EAN_13 -> if (trimmed.matches(Regex("^\\d{12,13}$"))) null else "EAN-13 requires 12 or 13 digits (0-9)."
            BarcodeFormat.EAN_8 -> if (trimmed.matches(Regex("^\\d{7,8}$"))) null else "EAN-8 requires 7 or 8 digits (0-9)."
            BarcodeFormat.UPC_A -> if (trimmed.matches(Regex("^\\d{11,12}$"))) null else "UPC-A requires 11 or 12 digits (0-9)."
            BarcodeFormat.UPC_E -> if (trimmed.matches(Regex("^[01]\\d{6,7}$"))) null else "UPC-E requires 7 or 8 digits starting with 0 or 1."
            BarcodeFormat.ITF -> if (trimmed.matches(Regex("^\\d{2,80}$")) && trimmed.length % 2 == 0) null else "ITF requires an even number of digits (e.g. 2, 4, 14)."
            BarcodeFormat.CODE_39 -> {
                val upper = trimmed.uppercase()
                if (upper.matches(Regex("^[0-9A-Z\\-. $/+%]{1,80}$"))) null else "Code 39 allows A-Z, 0-9, space, and - . $ / + %"
            }
            BarcodeFormat.CODE_93 -> {
                val upper = trimmed.uppercase()
                if (upper.matches(Regex("^[0-9A-Z\\-. $/+%]{1,80}$"))) null else "Code 93 allows A-Z, 0-9, space, and - . $ / + %"
            }
            BarcodeFormat.CODABAR -> {
                val upper = trimmed.uppercase()
                if (upper.matches(Regex("^[A-D]?[0-9\\-$:/.+]+[A-D]?$"))) null else "Codabar allows digits 0-9 and - $ : / . + (optional A-D start/stop)."
            }
            else -> null
        }
    }

    /**
     * Generate any 1D or 2D Barcode bitmap cleanly with optional bottom human-readable value text.
     */
    fun generateBarcodeBitmap(
        content: String,
        format: BarcodeFormat,
        fgColor: Int = -16777216,
        bgColor: Int = -1,
        showTextBelow: Boolean = true
    ): Bitmap {
        val prepared = when (format) {
            BarcodeFormat.CODE_39, BarcodeFormat.CODE_93, BarcodeFormat.CODABAR -> content.trim().uppercase()
            else -> content.trim()
        }

        val isSquare2D = format == BarcodeFormat.AZTEC || format == BarcodeFormat.DATA_MATRIX
        val isWide2D = format == BarcodeFormat.PDF_417
        val width = if (isSquare2D) 768 else 960
        val height = when {
            isSquare2D -> 768
            isWide2D -> 420
            else -> 440
        }

        val hints: EnumMap<EncodeHintType, Any> = EnumMap(EncodeHintType::class.java)
        hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
        hints[EncodeHintType.MARGIN] = if (isSquare2D) 2 else 1

        val paddingPx = 36
        val showLabel = !isSquare2D && !isWide2D && showTextBelow
        val textAreaHeight = if (showLabel) 72 else 0
        val encodeW = (width - paddingPx * 2).coerceAtLeast(100)
        val encodeH = (height - paddingPx * 2 - textAreaHeight).coerceAtLeast(100)

        val bitMatrix = MultiFormatWriter().encode(prepared, format, encodeW, encodeH, hints)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint().apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val fgPaint = Paint().apply {
            color = fgColor
            style = Paint.Style.FILL
            isAntiAlias = isSquare2D
        }

        val mw = bitMatrix.width
        val mh = bitMatrix.height
        val scaleX = encodeW.toFloat() / mw.toFloat()
        val scaleY = encodeH.toFloat() / mh.toFloat()
        // For square 2D formats keep 1:1 module aspect ratio centered nicely
        if (isSquare2D) {
            val cell = minOf(scaleX, scaleY)
            val drawnW = mw * cell
            val drawnH = mh * cell
            val offsetX = (width - drawnW) / 2f
            val offsetY = (height - drawnH) / 2f
            for (x in 0 until mw) {
                for (y in 0 until mh) {
                    if (bitMatrix.get(x, y)) {
                        canvas.drawRect(
                            offsetX + x * cell,
                            offsetY + y * cell,
                            offsetX + (x + 1) * cell,
                            offsetY + (y + 1) * cell,
                            fgPaint
                        )
                    }
                }
            }
        } else {
            val offsetX = (width - mw * scaleX) / 2f
            val offsetY = paddingPx.toFloat()
            for (x in 0 until mw) {
                for (y in 0 until mh) {
                    if (bitMatrix.get(x, y)) {
                        canvas.drawRect(
                            offsetX + x * scaleX,
                            offsetY + y * scaleY,
                            offsetX + (x + 1) * scaleX,
                            offsetY + (y + 1) * scaleY,
                            fgPaint
                        )
                    }
                }
            }
        }

        if (showLabel) {
            val labelText = if (prepared.length > 34) prepared.take(34) + "…" else prepared
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fgColor
                textSize = 34f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                letterSpacing = 0.08f
            }
            val textY = height - 26f
            canvas.drawText(labelText, width / 2f, textY, textPaint)
        }

        return bitmap
    }

    /**
     * Decode QR code or any supported 1D/2D barcode from Bitmap.
     */
    fun decodeBarcodeFromBitmap(bitmap: Bitmap): ScannedBarcodeResult? {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val source: LuminanceSource = RGBLuminanceSource(width, height, pixels)
        val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
        val hints: EnumMap<DecodeHintType, Any> = EnumMap(DecodeHintType::class.java)
        hints[DecodeHintType.POSSIBLE_FORMATS] = ALL_SUPPORTED_BARCODE_FORMATS
        hints[DecodeHintType.TRY_HARDER] = true
        val reader = MultiFormatReader().apply { setHints(hints) }

        return try {
            val result = reader.decodeWithState(binaryBitmap)
            ScannedBarcodeResult(result.text, result.barcodeFormat)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Decode standard QR Code or barcode bitmap text
     */
    fun decodeQRCodeFromBitmap(bitmap: Bitmap): String? = decodeBarcodeFromBitmap(bitmap)?.text
}
