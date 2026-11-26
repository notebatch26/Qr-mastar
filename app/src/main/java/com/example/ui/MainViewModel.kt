package com.example.ui

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AppDatabase
import com.example.data.CloudQRHistory
import com.example.data.CloudRepository
import com.example.data.QRHistory
import com.example.data.QRHistoryRepository
import com.example.data.UiState
import com.example.util.BarcodeFormatOption
import com.example.util.BatchCollectionCodec
import com.example.util.BatchScannedItem
import com.example.util.CsvQrEntry
import com.example.util.CsvQrParser
import com.example.util.CsvTable
import com.example.util.ParsedQR
import com.example.util.QRType
import com.example.util.QRUtils
import com.google.zxing.BarcodeFormat
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

sealed interface CloudSyncStatus {
    data object Idle : CloudSyncStatus
    data class Syncing(val pendingCount: Int) : CloudSyncStatus
    data class Synced(val uploadedCount: Int) : CloudSyncStatus
    data class Error(val message: String) : CloudSyncStatus
}

sealed interface BatchFeedback {
    data class Added(val label: String, val totalCount: Int, val timestamp: Long = System.currentTimeMillis()) : BatchFeedback
    data class Duplicate(val label: String, val timestamp: Long = System.currentTimeMillis()) : BatchFeedback
}

enum class HistoryDateFilter {
    ALL, TODAY, LAST_7_DAYS, LAST_30_DAYS, CUSTOM_DATE
}

data class BulkQrItem(
    val id: String,
    val index: Int,
    val label: String,
    val content: String,
    val bitmap: Bitmap? = null,
    val error: String? = null
)

data class BulkCsvUiState(
    val rawCsvText: String = "",
    val fileName: String? = null,
    val table: CsvTable = CsvTable(emptyList(), emptyList(), hasHeader = true, columnCount = 0),
    val hasHeader: Boolean = true,
    val contentColumnIndex: Int = 0,
    val labelColumnIndex: Int? = null,
    val collectionTitle: String = "",
    val parsedEntries: List<CsvQrEntry> = emptyList(),
    val generatedItems: List<BulkQrItem> = emptyList(),
    val isGenerating: Boolean = false,
    val progressDone: Int = 0,
    val progressTotal: Int = 0
)

class MainViewModel(
    private val repository: QRHistoryRepository,
    private val cloudRepository: CloudRepository,
    private val currentUserId: String?,
    private val contentResolver: ContentResolver
) : ViewModel() {

    val isSignedIn: Boolean get() = currentUserId != null
    private val syncMutex = Mutex()
    private var lastCameraScanContent: String? = null
    private var lastCameraScanTimestamp: Long = 0L

    // --- NAVIGATION ---
    enum class AppTab { SCAN, GENERATE, HISTORY, AI_STUDIO, PLAY_HUB }

    private val _currentTab = MutableStateFlow(AppTab.SCAN)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun openGeneratorWithContent(
        content: String,
        isUrl: Boolean = false,
        barcodeFormatName: String? = null
    ) {
        val matchedBarcode = barcodeFormatName?.let { fmtName ->
            BarcodeFormatOption.entries.firstOrNull {
                it.format.name.equals(fmtName, ignoreCase = true) || it.name.equals(fmtName, ignoreCase = true)
            }
        }
        if (matchedBarcode != null) {
            createCategoryMode.value = "BARCODE"
            selectedBarcodeFormat.value = matchedBarcode
            barcodeInput.value = content
        } else {
            createCategoryMode.value = "QR"
            if (isUrl || content.startsWith("http://", true) || content.startsWith("https://", true)) {
                setGenerateType(QRType.URL)
                urlInput.value = content
            } else {
                setGenerateType(QRType.TEXT)
                textInput.value = content
            }
        }
        triggerGeneration()
        selectTab(AppTab.GENERATE)
    }

    fun openGeneratorWithLocation(lat: Double, lng: Double, label: String = "") {
        createCategoryMode.value = "QR"
        locationLat.value = "%.5f".format(java.util.Locale.US, lat)
        locationLng.value = "%.5f".format(java.util.Locale.US, lng)
        locationLabel.value = label
        setGenerateType(QRType.LOCATION)
        selectTab(AppTab.GENERATE)
    }

    // --- SCAN STATE ---
    private val _scannedResult = MutableStateFlow<ParsedQR?>(null)
    val scannedResult: StateFlow<ParsedQR?> = _scannedResult.asStateFlow()

    private val _isFlashEnabled = MutableStateFlow(false)
    val isFlashEnabled: StateFlow<Boolean> = _isFlashEnabled.asStateFlow()

    private val _cameraPermissionGranted = MutableStateFlow(false)
    val cameraPermissionGranted: StateFlow<Boolean> = _cameraPermissionGranted.asStateFlow()

    fun setCameraPermissionGranted(granted: Boolean) {
        _cameraPermissionGranted.value = granted
    }

    fun toggleFlash() {
        _isFlashEnabled.value = !_isFlashEnabled.value
    }

    // --- BATCH SCANNING STATE ---
    private val _isBatchMode = MutableStateFlow(false)
    val isBatchMode: StateFlow<Boolean> = _isBatchMode.asStateFlow()

    private val _batchItems = MutableStateFlow<List<BatchScannedItem>>(emptyList())
    val batchItems: StateFlow<List<BatchScannedItem>> = _batchItems.asStateFlow()

    private val _batchFeedback = MutableStateFlow<BatchFeedback?>(null)
    val batchFeedback: StateFlow<BatchFeedback?> = _batchFeedback.asStateFlow()

    private var lastBatchDuplicateContent: String? = null
    private var lastBatchDuplicateAt: Long = 0L

    fun setBatchMode(enabled: Boolean) {
        _isBatchMode.value = enabled
        if (enabled) {
            _scannedResult.value = null
        } else {
            _batchFeedback.value = null
        }
    }

    fun removeBatchItem(itemId: String) {
        _batchItems.value = _batchItems.value.filterNot { it.id == itemId }
    }

    fun clearBatch() {
        _batchItems.value = emptyList()
        _batchFeedback.value = null
        lastBatchDuplicateContent = null
    }

    fun clearBatchFeedback() {
        _batchFeedback.value = null
    }

    fun saveBatchCollection(customTitle: String) {
        val items = _batchItems.value
        if (items.isEmpty()) return

        val encodedContent = BatchCollectionCodec.encode(items)
        val safeTitle = customTitle.trim()
            .ifBlank { "Batch Scan (${items.size} items)" }
            .take(200)

        viewModelScope.launch {
            val historyEntry = QRHistory(
                content = encodedContent,
                type = "BATCH",
                isGenerated = false,
                title = safeTitle
            )
            val localId = repository.insert(historyEntry)
            currentUserId?.let { uid ->
                val result = cloudRepository.addQrHistory(
                    userId = uid,
                    content = encodedContent,
                    type = "BATCH",
                    generated = false,
                    title = safeTitle,
                    foregroundColor = historyEntry.foregroundColor,
                    backgroundColor = historyEntry.backgroundColor
                )
                result.onSuccess { docId ->
                    repository.markSynced(localId, docId)
                }
            }
            _batchItems.value = emptyList()
            _batchFeedback.value = null
            lastBatchDuplicateContent = null
        }
    }

    fun onQRScanned(
        rawText: String,
        barcodeFormat: BarcodeFormat = BarcodeFormat.QR_CODE,
        fromGallery: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val dedupKey = "${barcodeFormat.name}|$rawText"
        if (_isBatchMode.value) {
            val existing = _batchItems.value.any { it.rawContent == rawText }
            if (existing) {
                if (fromGallery || lastBatchDuplicateContent != dedupKey || (now - lastBatchDuplicateAt) > 2000L) {
                    lastBatchDuplicateContent = dedupKey
                    lastBatchDuplicateAt = now
                    val parsed = QRUtils.parseScannedCode(rawText, barcodeFormat)
                    _batchFeedback.value = BatchFeedback.Duplicate(parsed.displayTitle, now)
                }
                return
            }
            val parsed = QRUtils.parseScannedCode(rawText, barcodeFormat)
            val newItem = BatchScannedItem(
                id = "${now}_${rawText.hashCode()}_${_batchItems.value.size}",
                rawContent = rawText,
                parsed = parsed,
                scannedAtMillis = now
            )
            val updated = listOf(newItem) + _batchItems.value
            _batchItems.value = updated
            lastBatchDuplicateContent = dedupKey
            lastBatchDuplicateAt = now
            _batchFeedback.value = BatchFeedback.Added(parsed.displayTitle, updated.size, now)
            return
        }

        if (!fromGallery) {
            // Prevent CameraX frame analyzer from flooding Room & Firestore with duplicate frames
            if (_scannedResult.value?.rawContent == rawText &&
                _scannedResult.value?.extraData?.get("format") == barcodeFormat.name
            ) return
            if (lastCameraScanContent == dedupKey && (now - lastCameraScanTimestamp) < 3000L) return
            lastCameraScanContent = dedupKey
            lastCameraScanTimestamp = now
        }
        viewModelScope.launch {
            val parsed = QRUtils.parseScannedCode(rawText, barcodeFormat)
            _scannedResult.value = parsed
            saveScannedToHistory(parsed)
        }
    }

    fun clearScannedResult() {
        _scannedResult.value = null
    }

    private suspend fun saveScannedToHistory(parsed: ParsedQR) {
        val title = when (parsed.type) {
            QRType.WIFI -> parsed.extraData["ssid"]?.let { "Wi-Fi: $it" } ?: "Wi-Fi Connection"
            QRType.CONTACT -> parsed.extraData["name"]?.let { "Contact: $it" } ?: "Contact Info"
            QRType.URL -> parsed.extraData["url"] ?: "Website"
            QRType.PHONE -> "Call: ${parsed.extraData["phone"]}"
            QRType.SMS -> "SMS to: ${parsed.extraData["phone"]}"
            QRType.EMAIL -> "Email to: ${parsed.extraData["email"]}"
            QRType.LOCATION -> parsed.extraData["label"]?.takeIf { it.isNotBlank() }?.let { "Location: $it" }
                ?: parsed.extraData["lat"]?.takeIf { it.isNotBlank() }?.let { lat ->
                    "Map: $lat, ${parsed.extraData["lng"].orEmpty()}"
                }
                ?: "Map Location"
            QRType.BARCODE -> {
                val fmtLabel = parsed.extraData["formatLabel"] ?: "Barcode"
                val preview = parsed.rawContent.trim()
                "$fmtLabel: ${if (preview.length > 24) preview.take(24) + "..." else preview}"
            }
            QRType.TEXT -> {
                if (parsed.displayBody.length > 20) parsed.displayBody.take(20) + "..." else parsed.displayBody
            }
        }

        val item = QRHistory(
            content = parsed.rawContent,
            type = parsed.type.name,
            isGenerated = false,
            title = title
        )
        val localId = repository.insert(item)
        currentUserId?.let { uid ->
            val result = cloudRepository.addQrHistory(
                userId = uid,
                content = parsed.rawContent,
                type = parsed.type.name,
                generated = false,
                title = title,
                foregroundColor = item.foregroundColor,
                backgroundColor = item.backgroundColor
            )
            result.onSuccess { docId ->
                repository.markSynced(localId, docId)
            }
        }
    }

    // --- GALLERY DECODE ---
    private val _galleryDecodeError = MutableStateFlow<String?>(null)
    val galleryDecodeError: StateFlow<String?> = _galleryDecodeError.asStateFlow()

    @Suppress("DEPRECATION")
    fun decodeFromGallery(uri: Uri) {
        viewModelScope.launch {
            _galleryDecodeError.value = null
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val source = ImageDecoder.createSource(contentResolver, uri)
                        ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            decoder.isMutableRequired = true
                        }
                    } else {
                        MediaStore.Images.Media.getBitmap(contentResolver, uri)
                    }
                }
                val decoded = QRUtils.decodeBarcodeFromBitmap(bitmap)
                if (decoded != null) {
                    onQRScanned(decoded.text, decoded.format, fromGallery = true)
                } else {
                    _galleryDecodeError.value = "No QR code or barcode was found in this image."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _galleryDecodeError.value = "Error: ${e.localizedMessage ?: "Failed to decode image."}"
            }
        }
    }

    fun clearGalleryError() {
        _galleryDecodeError.value = null
    }

    // --- GENERATE TAB STATE ---
    val createCategoryMode = MutableStateFlow("QR") // QR or BARCODE
    val selectedBarcodeFormat = MutableStateFlow(BarcodeFormatOption.CODE_128)
    val barcodeInput = MutableStateFlow("")
    val showBarcodeText = MutableStateFlow(true)
    private val _barcodeValidationError = MutableStateFlow<String?>(null)
    val barcodeValidationError: StateFlow<String?> = _barcodeValidationError.asStateFlow()

    private val _generateType = MutableStateFlow(QRType.TEXT)
    val generateType: StateFlow<QRType> = _generateType.asStateFlow()

    val textInput = MutableStateFlow("")
    val urlInput = MutableStateFlow("https://")
    val wifiSsid = MutableStateFlow("")
    val wifiPassword = MutableStateFlow("")
    val wifiAuth = MutableStateFlow("WPA")

    val contactName = MutableStateFlow("")
    val contactPhone = MutableStateFlow("")
    val contactEmail = MutableStateFlow("")
    val contactOrg = MutableStateFlow("")

    val emailAddress = MutableStateFlow("")
    val emailSubject = MutableStateFlow("")
    val emailBody = MutableStateFlow("")

    val smsPhone = MutableStateFlow("")
    val smsBody = MutableStateFlow("")

    val locationLat = MutableStateFlow("")
    val locationLng = MutableStateFlow("")
    val locationLabel = MutableStateFlow("")

    val fgColor = MutableStateFlow(Color.BLACK)
    val bgColor = MutableStateFlow(Color.WHITE)
    val eyeStyle = MutableStateFlow("SQUARE")
    val dotStyle = MutableStateFlow("SQUARE")
    val centerLogo = MutableStateFlow("NONE")
    val logoShape = MutableStateFlow("ROUNDED")
    val logoSizeFraction = MutableStateFlow(0.22f)

    private val _customLogoBitmap = MutableStateFlow<Bitmap?>(null)
    val customLogoBitmap: StateFlow<Bitmap?> = _customLogoBitmap.asStateFlow()

    private val _generatedBitmap = MutableStateFlow<Bitmap?>(null)
    val generatedBitmap: StateFlow<Bitmap?> = _generatedBitmap.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _qrGenerationError = MutableStateFlow<String?>(null)
    val qrGenerationError: StateFlow<String?> = _qrGenerationError.asStateFlow()

    fun setGenerateType(type: QRType) {
        createCategoryMode.value = "QR"
        _generateType.value = type
        if (_customLogoBitmap.value == null || centerLogo.value != "CUSTOM") {
            centerLogo.value = when (type) {
                QRType.WIFI -> "WIFI"
                QRType.URL -> "LINK"
                QRType.PHONE -> "PHONE"
                QRType.EMAIL -> "EMAIL"
                QRType.SMS -> "SMS"
                QRType.CONTACT -> "CONTACT"
                QRType.LOCATION -> "LOCATION"
                QRType.TEXT, QRType.BARCODE -> "NONE"
            }
        }
        triggerGeneration()
    }

    fun selectCenterLogo(logo: String) {
        centerLogo.value = logo
    }

    fun setCustomLogoFromUri(uri: Uri, onError: () -> Unit = {}) {
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                try {
                    QRUtils.decodeCenterLogoBitmap(contentResolver, uri, targetSize = 256)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            if (decoded != null) {
                _customLogoBitmap.value = decoded
                centerLogo.value = "CUSTOM"
            } else {
                onError()
            }
        }
    }

    fun clearCustomLogo() {
        _customLogoBitmap.value = null
        if (centerLogo.value == "CUSTOM") {
            centerLogo.value = "NONE"
        }
    }

    fun swapQrColors() {
        val currentFg = fgColor.value
        val currentBg = bgColor.value
        fgColor.value = currentBg
        bgColor.value = currentFg
    }

    fun resetQrStyle() {
        fgColor.value = Color.BLACK
        bgColor.value = Color.WHITE
        eyeStyle.value = "SQUARE"
        dotStyle.value = "SQUARE"
        _customLogoBitmap.value = null
        centerLogo.value = "NONE"
        logoShape.value = "ROUNDED"
        logoSizeFraction.value = 0.22f
    }

    init {
        viewModelScope.launch {
            combine<Any?, Unit>(
                createCategoryMode, selectedBarcodeFormat, barcodeInput, showBarcodeText,
                _generateType,
                textInput, urlInput, wifiSsid, wifiPassword, wifiAuth,
                contactName, contactPhone, contactEmail, contactOrg,
                emailAddress, emailSubject, emailBody,
                smsPhone, smsBody,
                locationLat, locationLng, locationLabel,
                fgColor, bgColor, eyeStyle, dotStyle,
                centerLogo, _customLogoBitmap, logoShape, logoSizeFraction
            ) { _ ->
            }.collect {
                triggerGeneration()
            }
        }
        if (currentUserId != null) {
            syncLocalHistoryToCloud(silent = true)
        }
    }

    fun triggerGeneration() {
        if (createCategoryMode.value == "BULK_CSV") {
            return
        }
        val fg = fgColor.value
        val bg = bgColor.value

        if (createCategoryMode.value == "BARCODE") {
            val raw = barcodeInput.value.trim()
            val fmt = selectedBarcodeFormat.value
            val showText = showBarcodeText.value
            if (raw.isEmpty()) {
                _barcodeValidationError.value = null
                _generatedBitmap.value = null
                return
            }
            val validationError = QRUtils.validateBarcodeInput(raw, fmt.format)
            if (validationError != null) {
                _barcodeValidationError.value = validationError
                _generatedBitmap.value = null
                return
            }
            _barcodeValidationError.value = null
            _isGenerating.value = true
            viewModelScope.launch {
                val bitmap = withContext(Dispatchers.Default) {
                    try {
                        QRUtils.generateBarcodeBitmap(
                            content = raw,
                            format = fmt.format,
                            fgColor = fg,
                            bgColor = bg,
                            showTextBelow = showText
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                if (bitmap == null) {
                    _barcodeValidationError.value = fmt.ruleHint
                }
                _generatedBitmap.value = bitmap
                _isGenerating.value = false
            }
            return
        }

        _barcodeValidationError.value = null
        val type = _generateType.value
        val rawContent = when (type) {
            QRType.TEXT -> textInput.value
            QRType.URL -> urlInput.value
            QRType.WIFI -> QRUtils.formatWifiQR(wifiSsid.value, wifiPassword.value, wifiAuth.value)
            QRType.CONTACT -> QRUtils.formatVCardQR(contactName.value, contactPhone.value, contactEmail.value, contactOrg.value)
            QRType.PHONE -> "tel:${contactPhone.value}"
            QRType.EMAIL -> QRUtils.formatEmailQR(emailAddress.value, emailSubject.value, emailBody.value)
            QRType.SMS -> QRUtils.formatSmsQR(smsPhone.value, smsBody.value)
            QRType.LOCATION -> QRUtils.formatLocationQR(locationLat.value, locationLng.value, locationLabel.value)
            QRType.BARCODE -> barcodeInput.value
        }

        if (rawContent.isBlank() || rawContent == "https://" || rawContent == "tel:") {
            _qrGenerationError.value = null
            _generatedBitmap.value = null
            return
        }

        _qrGenerationError.value = null
        _isGenerating.value = true
        viewModelScope.launch {
            val eye = eyeStyle.value
            val dot = dotStyle.value
            val logo = centerLogo.value
            val customLogo = if (logo == "CUSTOM") _customLogoBitmap.value else null
            val shape = logoShape.value
            val sizeFraction = logoSizeFraction.value

            var genError: String? = null
            val bitmap = withContext(Dispatchers.Default) {
                try {
                    QRUtils.generateQRCode(
                        content = rawContent,
                        size = 768,
                        fgColor = fg,
                        bgColor = bg,
                        eyeStyle = eye,
                        dotStyle = dot,
                        centerLogoType = if (logo == "NONE" || logo == "CUSTOM") null else logo,
                        customLogoBitmap = customLogo,
                        logoShape = shape,
                        logoSizeFraction = sizeFraction
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    genError = e.localizedMessage ?: "Failed to generate QR code."
                    null
                }
            }
            _qrGenerationError.value = genError
            _generatedBitmap.value = bitmap
            _isGenerating.value = false
        }
    }

    fun saveGeneratedToHistory() {
        val rawContent: String
        val typeName: String
        val title: String

        if (createCategoryMode.value == "BARCODE") {
            val fmt = selectedBarcodeFormat.value
            val raw = barcodeInput.value.trim()
            if (raw.isEmpty() || QRUtils.validateBarcodeInput(raw, fmt.format) != null) return
            rawContent = raw
            typeName = "BARCODE"
            title = "${fmt.label}: ${if (raw.length > 24) raw.take(24) + "..." else raw}"
        } else {
            val type = _generateType.value
            rawContent = when (type) {
                QRType.TEXT -> textInput.value
                QRType.URL -> urlInput.value
                QRType.WIFI -> QRUtils.formatWifiQR(wifiSsid.value, wifiPassword.value, wifiAuth.value)
                QRType.CONTACT -> QRUtils.formatVCardQR(contactName.value, contactPhone.value, contactEmail.value, contactOrg.value)
                QRType.PHONE -> "tel:${contactPhone.value}"
                QRType.EMAIL -> QRUtils.formatEmailQR(emailAddress.value, emailSubject.value, emailBody.value)
                QRType.SMS -> QRUtils.formatSmsQR(smsPhone.value, smsBody.value)
                QRType.LOCATION -> QRUtils.formatLocationQR(locationLat.value, locationLng.value, locationLabel.value)
                QRType.BARCODE -> barcodeInput.value
            }

            if (rawContent.isBlank() || rawContent == "https://" || rawContent == "tel:") return

            typeName = type.name
            title = when (type) {
                QRType.WIFI -> "Wi-Fi: ${wifiSsid.value}"
                QRType.CONTACT -> "Contact: ${contactName.value}"
                QRType.URL -> urlInput.value
                QRType.PHONE -> "Call: ${contactPhone.value}"
                QRType.SMS -> "SMS to: ${smsPhone.value}"
                QRType.EMAIL -> "Email: ${emailAddress.value}"
                QRType.LOCATION -> locationLabel.value.trim().ifEmpty { "Map: ${locationLat.value}, ${locationLng.value}" }
                QRType.BARCODE -> "Barcode: ${barcodeInput.value.take(24)}"
                QRType.TEXT -> {
                    if (textInput.value.length > 20) textInput.value.take(20) + "..." else textInput.value
                }
            }
        }

        viewModelScope.launch {
            val fg = fgColor.value
            val bg = bgColor.value
            val item = QRHistory(
                content = rawContent,
                type = typeName,
                isGenerated = true,
                title = title,
                foregroundColor = fg,
                backgroundColor = bg
            )
            val localId = repository.insert(item)
            currentUserId?.let { uid ->
                val result = cloudRepository.addQrHistory(
                    userId = uid,
                    content = rawContent,
                    type = typeName,
                    generated = true,
                    title = title,
                    foregroundColor = fg,
                    backgroundColor = bg
                )
                result.onSuccess { docId ->
                    repository.markSynced(localId, docId)
                }
            }
        }
    }

    // --- BULK CSV QR GENERATION ---
    private val _bulkCsvState = MutableStateFlow(BulkCsvUiState())
    val bulkCsvState: StateFlow<BulkCsvUiState> = _bulkCsvState.asStateFlow()
    private var bulkGenerationJob: Job? = null

    fun loadCsvFromUri(
        uri: Uri,
        onLoaded: (String, Int) -> Unit = { _, _ -> },
        onError: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val displayName = resolveDisplayName(uri) ?: "imported.csv"
                val contentResult = CsvQrParser.readCsvFromContentResolver(contentResolver, uri)
                contentResult.map { text -> displayName to text }
            }
            loaded.onSuccess { (displayName, text) ->
                updateBulkCsvInternal(
                    rawText = text,
                    fileName = displayName,
                    autoDetect = true,
                    suggestTitle = displayName.substringBeforeLast('.').ifBlank { "CSV Batch" }
                )
                onLoaded(displayName, _bulkCsvState.value.parsedEntries.size)
            }.onFailure {
                onError()
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    fun updateBulkCsvText(rawText: String) {
        updateBulkCsvInternal(
            rawText = rawText,
            fileName = _bulkCsvState.value.fileName,
            autoDetect = _bulkCsvState.value.rawCsvText.isBlank(),
            suggestTitle = null
        )
    }

    fun loadSampleCsv() {
        updateBulkCsvInternal(
            rawText = CsvQrParser.SAMPLE_CSV,
            fileName = "sample_qr_bulk.csv",
            autoDetect = true,
            suggestTitle = "Sample QR Batch"
        )
    }

    fun setBulkHeaderEnabled(enabled: Boolean) {
        val current = _bulkCsvState.value
        val table = CsvQrParser.buildTable(current.rawCsvText, hasHeaderOverride = enabled)
        val contentCol = current.contentColumnIndex.coerceIn(0, (table.columnCount - 1).coerceAtLeast(0))
        val labelCol = current.labelColumnIndex?.takeIf { it < table.columnCount }
        val entries = CsvQrParser.extractEntries(table, contentCol, labelCol)
        _bulkCsvState.value = current.copy(
            table = table,
            hasHeader = enabled,
            contentColumnIndex = contentCol,
            labelColumnIndex = labelCol,
            parsedEntries = entries,
            generatedItems = emptyList(),
            progressDone = 0,
            progressTotal = 0
        )
    }

    fun setBulkContentColumn(index: Int) {
        val current = _bulkCsvState.value
        if (current.table.columnCount == 0) return
        val safeContent = index.coerceIn(0, current.table.columnCount - 1)
        val safeLabel = if (current.labelColumnIndex == safeContent) null else current.labelColumnIndex
        val entries = CsvQrParser.extractEntries(current.table, safeContent, safeLabel)
        _bulkCsvState.value = current.copy(
            contentColumnIndex = safeContent,
            labelColumnIndex = safeLabel,
            parsedEntries = entries,
            generatedItems = emptyList(),
            progressDone = 0,
            progressTotal = 0
        )
    }

    fun setBulkLabelColumn(index: Int?) {
        val current = _bulkCsvState.value
        val safeLabel = index?.takeIf { it in 0 until current.table.columnCount }
        val entries = CsvQrParser.extractEntries(current.table, current.contentColumnIndex, safeLabel)
        _bulkCsvState.value = current.copy(
            labelColumnIndex = safeLabel,
            parsedEntries = entries,
            generatedItems = emptyList(),
            progressDone = 0,
            progressTotal = 0
        )
    }

    fun updateBulkCollectionTitle(title: String) {
        _bulkCsvState.value = _bulkCsvState.value.copy(collectionTitle = title)
    }

    private fun updateBulkCsvInternal(
        rawText: String,
        fileName: String?,
        autoDetect: Boolean,
        suggestTitle: String?
    ) {
        val current = _bulkCsvState.value
        val table = CsvQrParser.buildTable(
            rawText = rawText,
            hasHeaderOverride = if (autoDetect) null else current.hasHeader
        )
        val contentCol = if (autoDetect || current.contentColumnIndex >= table.columnCount) {
            CsvQrParser.suggestContentColumn(table)
        } else {
            current.contentColumnIndex.coerceIn(0, (table.columnCount - 1).coerceAtLeast(0))
        }
        val labelCol = if (autoDetect) {
            CsvQrParser.suggestLabelColumn(table, contentCol)
        } else {
            current.labelColumnIndex?.takeIf { it in 0 until table.columnCount && it != contentCol }
        }
        val entries = CsvQrParser.extractEntries(table, contentCol, labelCol)
        val nextTitle = if (suggestTitle != null && current.collectionTitle.isBlank()) {
            suggestTitle
        } else {
            current.collectionTitle
        }
        _bulkCsvState.value = current.copy(
            rawCsvText = rawText,
            fileName = fileName,
            table = table,
            hasHeader = table.hasHeader,
            contentColumnIndex = contentCol,
            labelColumnIndex = labelCol,
            collectionTitle = nextTitle,
            parsedEntries = entries,
            generatedItems = emptyList(),
            isGenerating = false,
            progressDone = 0,
            progressTotal = 0
        )
    }

    fun generateBulkQrCodes() {
        val entries = _bulkCsvState.value.parsedEntries
        if (entries.isEmpty()) return

        bulkGenerationJob?.cancel()
        val fg = fgColor.value
        val bg = bgColor.value
        val eye = eyeStyle.value
        val dot = dotStyle.value
        val logo = centerLogo.value
        val customLogo = if (logo == "CUSTOM") _customLogoBitmap.value else null
        val shape = logoShape.value
        val sizeFraction = logoSizeFraction.value
        val centerLogoArg = if (logo == "NONE" || logo == "CUSTOM") null else logo

        _bulkCsvState.value = _bulkCsvState.value.copy(
            isGenerating = true,
            generatedItems = emptyList(),
            progressDone = 0,
            progressTotal = entries.size
        )

        bulkGenerationJob = viewModelScope.launch {
            val results = mutableListOf<BulkQrItem>()
            withContext(Dispatchers.Default) {
                entries.forEachIndexed { idx, entry ->
                    val bitmap = try {
                        QRUtils.generateQRCode(
                            content = entry.content,
                            size = 512,
                            fgColor = fg,
                            bgColor = bg,
                            eyeStyle = eye,
                            dotStyle = dot,
                            centerLogoType = centerLogoArg,
                            customLogoBitmap = customLogo,
                            logoShape = shape,
                            logoSizeFraction = sizeFraction
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    results.add(
                        BulkQrItem(
                            id = "bulk_${idx}_${entry.content.hashCode()}",
                            index = idx + 1,
                            label = entry.label,
                            content = entry.content,
                            bitmap = bitmap,
                            error = if (bitmap == null) "Failed to encode" else null
                        )
                    )
                    if ((idx + 1) % 3 == 0 || idx == entries.lastIndex) {
                        val snapshot = results.toList()
                        val done = idx + 1
                        withContext(Dispatchers.Main) {
                            _bulkCsvState.value = _bulkCsvState.value.copy(
                                generatedItems = snapshot,
                                progressDone = done
                            )
                        }
                    }
                }
            }
            _bulkCsvState.value = _bulkCsvState.value.copy(
                generatedItems = results.toList(),
                isGenerating = false,
                progressDone = entries.size,
                progressTotal = entries.size
            )
        }
    }

    fun saveBulkGeneratedToHistory() {
        val state = _bulkCsvState.value
        val entriesToSave = if (state.generatedItems.isNotEmpty()) {
            state.generatedItems.map { item ->
                BatchScannedItem(
                    id = item.id,
                    rawContent = item.content,
                    parsed = QRUtils.parseQRContent(item.content),
                    scannedAtMillis = System.currentTimeMillis()
                )
            }
        } else {
            state.parsedEntries.mapIndexed { idx, entry ->
                BatchScannedItem(
                    id = "csv_${idx}_${entry.content.hashCode()}",
                    rawContent = entry.content,
                    parsed = QRUtils.parseQRContent(entry.content),
                    scannedAtMillis = System.currentTimeMillis()
                )
            }
        }
        if (entriesToSave.isEmpty()) return

        val encodedContent = BatchCollectionCodec.encode(entriesToSave)
        val safeTitle = state.collectionTitle.trim()
            .ifBlank { state.fileName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "Bulk CSV (${entriesToSave.size} QR)" }
            .take(200)
        val fg = fgColor.value
        val bg = bgColor.value

        viewModelScope.launch {
            val item = QRHistory(
                content = encodedContent,
                type = "BATCH",
                isGenerated = true,
                title = safeTitle,
                foregroundColor = fg,
                backgroundColor = bg
            )
            val localId = repository.insert(item)
            currentUserId?.let { uid ->
                val result = cloudRepository.addQrHistory(
                    userId = uid,
                    content = encodedContent,
                    type = "BATCH",
                    generated = true,
                    title = safeTitle,
                    foregroundColor = fg,
                    backgroundColor = bg
                )
                result.onSuccess { docId ->
                    repository.markSynced(localId, docId)
                }
            }
        }
    }

    fun clearBulkCsv() {
        bulkGenerationJob?.cancel()
        bulkGenerationJob = null
        _bulkCsvState.value = BulkCsvUiState()
    }

    // --- LOCAL & CLOUD HISTORY MANAGEMENT ---
    val searchQuery = MutableStateFlow("")
    val filterType = MutableStateFlow("ALL") // ALL, SCANNED, GENERATED
    val codeTypeFilter = MutableStateFlow("ALL") // ALL, TEXT, URL, WIFI, CONTACT, PHONE, EMAIL, SMS, BATCH
    val dateFilter = MutableStateFlow(HistoryDateFilter.ALL)
    val customDateMillis = MutableStateFlow<Long?>(null)

    private data class HistoryFilterCriteria(
        val query: String,
        val originFilter: String,
        val codeTypeFilter: String,
        val dateFilter: HistoryDateFilter,
        val customDateMillis: Long?
    )

    private val historyFilterCriteria: Flow<HistoryFilterCriteria> = combine(
        searchQuery,
        filterType,
        codeTypeFilter,
        dateFilter,
        customDateMillis
    ) { query, origin, codeType, dateMode, customDate ->
        HistoryFilterCriteria(
            query = query,
            originFilter = origin,
            codeTypeFilter = codeType,
            dateFilter = dateMode,
            customDateMillis = customDate
        )
    }

    fun setDateFilterPreset(preset: HistoryDateFilter) {
        dateFilter.value = preset
        if (preset != HistoryDateFilter.CUSTOM_DATE) {
            customDateMillis.value = null
        }
    }

    fun setCustomDateFilter(utcDateMillis: Long) {
        customDateMillis.value = utcDateMillis
        dateFilter.value = HistoryDateFilter.CUSTOM_DATE
    }

    fun clearAllHistoryFilters() {
        searchQuery.value = ""
        filterType.value = "ALL"
        codeTypeFilter.value = "ALL"
        dateFilter.value = HistoryDateFilter.ALL
        customDateMillis.value = null
    }

    val historyItems: StateFlow<List<QRHistory>> = combine(
        historyFilterCriteria,
        repository.allHistory
    ) { criteria, list ->
        list.filter { item ->
            matchesHistoryFilters(
                title = item.title,
                content = item.content,
                type = item.type,
                isGenerated = item.isGenerated,
                timestampMillis = item.timestamp,
                criteria = criteria
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val cloudHistoryState: StateFlow<UiState<List<CloudQRHistory>>> =
        if (currentUserId == null) {
            MutableStateFlow<UiState<List<CloudQRHistory>>>(
                UiState.Error("SIGN_IN_REQUIRED")
            ).asStateFlow()
        } else {
            combine(
                historyFilterCriteria,
                cloudRepository.observeQrHistory(currentUserId)
            ) { criteria, list ->
                val filtered = list.filter { item ->
                    val ts = item.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                    matchesHistoryFilters(
                        title = item.title,
                        content = item.content,
                        type = item.type,
                        isGenerated = item.generated,
                        timestampMillis = ts,
                        criteria = criteria
                    )
                }
                UiState.Success(filtered) as UiState<List<CloudQRHistory>>
            }.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud QR history", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load cloud history."))
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )
        }

    private fun matchesHistoryFilters(
        title: String,
        content: String,
        type: String,
        isGenerated: Boolean,
        timestampMillis: Long,
        criteria: HistoryFilterCriteria
    ): Boolean {
        // 1. Origin filter (All / Scanned / Created)
        when (criteria.originFilter) {
            "SCANNED" -> if (isGenerated) return false
            "GENERATED" -> if (!isGenerated) return false
        }

        // 2. Code Type filter
        if (criteria.codeTypeFilter != "ALL" && !type.equals(criteria.codeTypeFilter, ignoreCase = true)) {
            return false
        }

        // 3. Date filter
        val dateMatched = when (criteria.dateFilter) {
            HistoryDateFilter.ALL -> true
            HistoryDateFilter.TODAY -> timestampMillis >= startOfDaysAgoMillis(0)
            HistoryDateFilter.LAST_7_DAYS -> timestampMillis >= startOfDaysAgoMillis(6)
            HistoryDateFilter.LAST_30_DAYS -> timestampMillis >= startOfDaysAgoMillis(29)
            HistoryDateFilter.CUSTOM_DATE -> {
                val targetUtcMillis = criteria.customDateMillis
                targetUtcMillis == null || isSameCalendarDay(timestampMillis, targetUtcMillis)
            }
        }
        if (!dateMatched) return false

        // 4. Smart search across content, title, code type, and formatted date
        val query = criteria.query.trim()
        if (query.isBlank()) return true

        val typeAliases = when (type.uppercase(Locale.ROOT)) {
            "URL" -> "url website link web"
            "WIFI" -> "wifi wi-fi wireless network"
            "CONTACT" -> "contact vcard mecard person"
            "PHONE" -> "phone call tel number"
            "EMAIL" -> "email mail mailto"
            "SMS" -> "sms text message"
            "BATCH" -> "batch collection group"
            "BARCODE" -> "barcode ean upc code128 code39 code93 itf codabar pdf417 aztec datamatrix"
            else -> "text note"
        }

        val dateFormatted = SimpleDateFormat("dd MMM yyyy dd/MM/yyyy yyyy-MM-dd MMMM", Locale.getDefault())
            .format(Date(timestampMillis))

        return title.contains(query, ignoreCase = true) ||
            content.contains(query, ignoreCase = true) ||
            type.contains(query, ignoreCase = true) ||
            typeAliases.contains(query, ignoreCase = true) ||
            dateFormatted.contains(query, ignoreCase = true)
    }

    private fun startOfDaysAgoMillis(daysAgo: Int): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (daysAgo > 0) {
            cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        }
        return cal.timeInMillis
    }

    private fun isSameCalendarDay(localTimestampMillis: Long, utcPickerMillis: Long): Boolean {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcPickerMillis
        }
        val localCal = Calendar.getInstance().apply {
            timeInMillis = localTimestampMillis
        }
        return localCal.get(Calendar.YEAR) == utcCal.get(Calendar.YEAR) &&
            localCal.get(Calendar.MONTH) == utcCal.get(Calendar.MONTH) &&
            localCal.get(Calendar.DAY_OF_MONTH) == utcCal.get(Calendar.DAY_OF_MONTH)
    }

    val unsyncedLocalCount: StateFlow<Int> = repository.unsyncedCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = 0
        )

    private val _cloudSyncStatus = MutableStateFlow<CloudSyncStatus>(CloudSyncStatus.Idle)
    val cloudSyncStatus: StateFlow<CloudSyncStatus> = _cloudSyncStatus.asStateFlow()

    fun syncLocalHistoryToCloud(silent: Boolean = false) {
        val uid = currentUserId ?: return
        viewModelScope.launch {
            syncMutex.withLock {
                val pending = repository.getUnsyncedHistory()
                if (pending.isEmpty()) {
                    if (!silent) {
                        _cloudSyncStatus.value = CloudSyncStatus.Synced(0)
                    }
                    return@withLock
                }
                _cloudSyncStatus.value = CloudSyncStatus.Syncing(pending.size)
                var uploaded = 0
                var firstError: String? = null
                for (item in pending) {
                    val syncDocId = buildDeterministicSyncId(item)
                    val result = cloudRepository.addQrHistory(
                        userId = uid,
                        content = item.content,
                        type = item.type,
                        generated = item.isGenerated,
                        title = item.title,
                        foregroundColor = item.foregroundColor,
                        backgroundColor = item.backgroundColor,
                        entryId = syncDocId
                    )
                    result.onSuccess { docId ->
                        repository.markSynced(item.id, docId)
                        uploaded++
                    }.onFailure { err ->
                        if (firstError == null) {
                            firstError = err.localizedMessage ?: "Failed to sync to cloud."
                        }
                    }
                }
                _cloudSyncStatus.value = if (firstError != null) {
                    CloudSyncStatus.Error(firstError!!)
                } else {
                    CloudSyncStatus.Synced(uploaded)
                }
            }
        }
    }

    fun resetCloudSyncStatus() {
        _cloudSyncStatus.value = CloudSyncStatus.Idle
    }

    fun saveCloudItemToLocal(cloudItem: CloudQRHistory) {
        viewModelScope.launch {
            val timestamp = cloudItem.createdAt?.toDate()?.time ?: System.currentTimeMillis()
            val item = QRHistory(
                content = cloudItem.content,
                type = cloudItem.type,
                timestamp = timestamp,
                isGenerated = cloudItem.generated,
                title = cloudItem.title,
                foregroundColor = cloudItem.foregroundColor.toInt(),
                backgroundColor = cloudItem.backgroundColor.toInt(),
                syncedToCloud = true,
                cloudId = cloudItem.id
            )
            repository.insert(item)
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    fun deleteCloudHistoryItem(entryId: String) {
        val uid = currentUserId ?: return
        viewModelScope.launch {
            cloudRepository.deleteQrHistory(uid, entryId).onSuccess {
                repository.clearCloudLink(entryId)
            }
        }
    }

    fun clearCloudHistory() {
        val uid = currentUserId ?: return
        viewModelScope.launch {
            cloudRepository.clearQrHistory(uid).onSuccess {
                repository.clearAllCloudLinks()
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAll()
        }
    }

    private fun buildDeterministicSyncId(item: QRHistory): String {
        val seed = "${item.timestamp}|${item.isGenerated}|${item.type}|${item.content}"
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(24)
        return "local_$hex"
    }

    companion object {
        private const val TAG = "MainViewModel"

        fun provideFactory(currentUserId: String?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val localDb = AppDatabase.getDatabase(app)
                val localRepo = QRHistoryRepository(localDb.qrHistoryDao())
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(databaseId)
                val cloudRepo = CloudRepository(firestore)
                MainViewModel(
                    repository = localRepo,
                    cloudRepository = cloudRepo,
                    currentUserId = currentUserId,
                    contentResolver = app.contentResolver
                )
            }
        }
    }
}
