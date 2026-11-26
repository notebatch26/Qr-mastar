package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.MainViewModel
import com.example.ui.components.InteractiveMapCanvas
import com.example.ui.components.MapPin
import com.example.ui.components.MapTileStyle
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.BarcodeFormatOption
import com.example.util.HapticFeedbackManager
import com.example.util.LocalAppStrings
import com.example.util.QRType
import com.example.util.QRUtils
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenerateTab(
    viewModel: MainViewModel,
    onOpenMapPicker: (MapLaunchTarget?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current

    val createCategoryMode by viewModel.createCategoryMode.collectAsState()
    val selectedBarcodeFormat by viewModel.selectedBarcodeFormat.collectAsState()
    val barcodeInput by viewModel.barcodeInput.collectAsState()
    val showBarcodeText by viewModel.showBarcodeText.collectAsState()
    val barcodeValidationError by viewModel.barcodeValidationError.collectAsState()

    val generateType by viewModel.generateType.collectAsState()
    val generatedBitmap by viewModel.generatedBitmap.collectAsState()
    val isGenerating by viewModel.isGenerating.collectAsState()
    val qrGenerationError by viewModel.qrGenerationError.collectAsState()

    // Form states
    val textInput by viewModel.textInput.collectAsState()
    val urlInput by viewModel.urlInput.collectAsState()
    val wifiSsid by viewModel.wifiSsid.collectAsState()
    val wifiPassword by viewModel.wifiPassword.collectAsState()
    val wifiAuth by viewModel.wifiAuth.collectAsState()

    val contactName by viewModel.contactName.collectAsState()
    val contactPhone by viewModel.contactPhone.collectAsState()
    val contactEmail by viewModel.contactEmail.collectAsState()
    val contactOrg by viewModel.contactOrg.collectAsState()

    val emailAddress by viewModel.emailAddress.collectAsState()
    val emailSubject by viewModel.emailSubject.collectAsState()
    val emailBody by viewModel.emailBody.collectAsState()

    val smsPhone by viewModel.smsPhone.collectAsState()
    val smsBody by viewModel.smsBody.collectAsState()

    val locationLat by viewModel.locationLat.collectAsState()
    val locationLng by viewModel.locationLng.collectAsState()
    val locationLabel by viewModel.locationLabel.collectAsState()

    // Customize Style States
    val fgColorState by viewModel.fgColor.collectAsState()
    val bgColorState by viewModel.bgColor.collectAsState()
    val eyeStyleState by viewModel.eyeStyle.collectAsState()
    val dotStyleState by viewModel.dotStyle.collectAsState()
    val centerLogoState by viewModel.centerLogo.collectAsState()
    val customLogoBitmap by viewModel.customLogoBitmap.collectAsState()
    val logoShapeState by viewModel.logoShape.collectAsState()
    val logoSizeFractionState by viewModel.logoSizeFraction.collectAsState()

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.setCustomLogoFromUri(uri) {
                Toast.makeText(context, strings.logoLoadErrorToast, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Expanded by default so colors, patterns, and center logo are immediately accessible
    var showStyleCustomizer by remember { mutableStateOf(true) }
    var passwordVisible by remember { mutableStateOf(false) }
    var activeCustomColorTarget by remember { mutableStateOf<String?>(null) } // "FG" or "BG"

    // Tactile feedback when a new QR / Barcode is generated (avoids buzzing on initial mount or fast keystrokes)
    var hasObservedInitialBitmap by remember { mutableStateOf(false) }
    var previousBitmapWasNull by remember { mutableStateOf(generatedBitmap == null) }
    var lastGenerationHapticAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(generatedBitmap, createCategoryMode) {
        if (createCategoryMode == "BULK_CSV") {
            previousBitmapWasNull = generatedBitmap == null
            return@LaunchedEffect
        }
        val current = generatedBitmap
        if (!hasObservedInitialBitmap) {
            hasObservedInitialBitmap = true
            previousBitmapWasNull = (current == null)
            return@LaunchedEffect
        }
        if (current == null) {
            previousBitmapWasNull = true
            return@LaunchedEffect
        }
        if (previousBitmapWasNull) {
            previousBitmapWasNull = false
            HapticFeedbackManager.triggerGenerationSuccess(context)
            lastGenerationHapticAt = System.currentTimeMillis()
        } else {
            delay(500L)
            val now = System.currentTimeMillis()
            if (now - lastGenerationHapticAt >= 650L) {
                HapticFeedbackManager.triggerGenerationSuccess(context)
                lastGenerationHapticAt = now
            }
        }
    }

    activeCustomColorTarget?.let { target ->
        val initialArgb = if (target == "FG") fgColorState else bgColorState
        val title = if (target == "FG") {
            "${strings.customColorTitle} • ${strings.fgColorLabel.trimEnd(':')}"
        } else {
            "${strings.customColorTitle} • ${strings.bgColorLabel.trimEnd(':')}"
        }
        CustomColorPickerDialog(
            title = title,
            initialColorArgb = initialArgb,
            hexLabel = strings.hexColorLabel,
            applyLabel = strings.applyColorBtn,
            cancelLabel = strings.cancel,
            onDismiss = { activeCustomColorTarget = null },
            onApply = { chosenArgb ->
                if (target == "FG") {
                    viewModel.fgColor.value = chosenArgb
                } else {
                    viewModel.bgColor.value = chosenArgb
                }
                activeCustomColorTarget = null
            }
        )
    }

    val controlsContent: @Composable () -> Unit = {
        // --- 0. MODE SWITCHER: QR CODE vs BULK CSV vs BARCODES ---
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp)
        ) {
            SegmentedButton(
                selected = createCategoryMode == "QR",
                onClick = { viewModel.createCategoryMode.value = "QR" },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                icon = { Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("create_mode_qr")
            ) {
                Text(strings.createModeQr, maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
            SegmentedButton(
                selected = createCategoryMode == "BULK_CSV",
                onClick = { viewModel.createCategoryMode.value = "BULK_CSV" },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                icon = { Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("create_mode_bulk_csv")
            ) {
                Text(strings.createModeBulkCsv, maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
            SegmentedButton(
                selected = createCategoryMode == "BARCODE",
                onClick = { viewModel.createCategoryMode.value = "BARCODE" },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                icon = { Icon(Icons.Default.ViewWeek, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("create_mode_barcode")
            ) {
                Text(strings.createModeBarcode, maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
        }

        if (createCategoryMode == "QR") {
            // --- 1. QR CATEGORY SELECTION CAROUSEL ---
            Text(
                text = strings.selectQrType,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            val categories = listOf(
                QRCategoryItem(QRType.TEXT, strings.typeText, Icons.AutoMirrored.Filled.Notes),
                QRCategoryItem(QRType.URL, strings.typeUrl, Icons.Default.Link),
                QRCategoryItem(QRType.LOCATION, strings.typeLocation, Icons.Default.LocationOn),
                QRCategoryItem(QRType.WIFI, strings.typeWifi, Icons.Default.Wifi),
                QRCategoryItem(QRType.CONTACT, strings.typeContact, Icons.Default.Person),
                QRCategoryItem(QRType.PHONE, strings.typePhone, Icons.Default.Phone),
                QRCategoryItem(QRType.EMAIL, strings.typeEmail, Icons.Default.Email),
                QRCategoryItem(QRType.SMS, strings.typeSms, Icons.Default.Sms)
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                items(categories) { cat ->
                    val isSelected = cat.type == generateType
                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.setGenerateType(cat.type) },
                        label = { Text(cat.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = cat.icon,
                                contentDescription = cat.label,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("cat_chip_${cat.type.name.lowercase()}")
                    )
                }
            }
        } else if (createCategoryMode == "BARCODE") {
            // --- 1B. BARCODE FORMAT CAROUSEL ---
            Text(
                text = strings.selectBarcodeFormat,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                items(BarcodeFormatOption.entries) { opt ->
                    val isSelected = opt == selectedBarcodeFormat
                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.selectedBarcodeFormat.value = opt },
                        label = { Text(opt.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (opt.is2D) Icons.Default.GridView else Icons.Default.ViewWeek,
                                contentDescription = opt.label,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("barcode_format_${opt.name.lowercase()}")
                    )
                }
            }
        }

        // --- 2. INPUT FORMS ---
        if (createCategoryMode == "BULK_CSV") {
            BulkCsvInputSection(viewModel = viewModel)
        } else {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (createCategoryMode == "BARCODE") {
                            "${strings.enterDetails} (${selectedBarcodeFormat.label})"
                        } else {
                            strings.enterDetails
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (createCategoryMode == "BARCODE") {
                        TextButton(
                            onClick = { viewModel.barcodeInput.value = selectedBarcodeFormat.sampleValue },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("fill_barcode_sample_button")
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.fillSampleBtn, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (createCategoryMode == "BARCODE") {
                    OutlinedTextField(
                        value = barcodeInput,
                        onValueChange = { viewModel.barcodeInput.value = it },
                        label = { Text(strings.barcodeValueLabel) },
                        placeholder = { Text(selectedBarcodeFormat.sampleValue) },
                        supportingText = {
                            Text(
                                text = barcodeValidationError ?: selectedBarcodeFormat.ruleHint,
                                color = if (barcodeValidationError != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        },
                        isError = barcodeValidationError != null,
                        trailingIcon = {
                            if (barcodeInput.isNotEmpty()) {
                                IconButton(onClick = { viewModel.barcodeInput.value = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = strings.close)
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_barcode_value")
                    )

                    if (!selectedBarcodeFormat.is2D) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.showBarcodeTextLabel,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = showBarcodeText,
                                onCheckedChange = { viewModel.showBarcodeText.value = it },
                                modifier = Modifier.testTag("toggle_barcode_text")
                            )
                        }
                    }
                } else {
                when (generateType) {
                    QRType.TEXT -> {
                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { viewModel.textInput.value = it },
                            label = { Text(strings.enterTextLabel) },
                            placeholder = { Text(strings.enterTextHint) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_text"),
                            minLines = 3,
                            maxLines = 5
                        )
                    }
                    QRType.URL -> {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { viewModel.urlInput.value = it },
                            label = { Text(strings.websiteUrlLabel) },
                            placeholder = { Text("https://example.com") },
                            leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_url")
                        )
                    }
                    QRType.WIFI -> {
                        OutlinedTextField(
                            value = wifiSsid,
                            onValueChange = { viewModel.wifiSsid.value = it },
                            label = { Text(strings.wifiSsidLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_wifi_ssid")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = wifiPassword,
                            onValueChange = { viewModel.wifiPassword.value = it },
                            label = { Text(strings.passwordLabel) },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = strings.passwordLabel
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_wifi_password")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        
                        // Wi-Fi security selection
                        Text(
                            text = strings.securityTypeLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("WPA", "WEP", "nopass").forEach { auth ->
                                FilterChip(
                                    selected = wifiAuth == auth,
                                    onClick = { viewModel.wifiAuth.value = auth },
                                    label = {
                                        Text(when(auth) {
                                            "WPA" -> "WPA/WPA2"
                                            "WEP" -> "WEP"
                                            else -> strings.openNoPass
                                        })
                                    }
                                )
                            }
                        }
                    }
                    QRType.CONTACT -> {
                        OutlinedTextField(
                            value = contactName,
                            onValueChange = { viewModel.contactName.value = it },
                            label = { Text(strings.fullNameLabel) },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_contact_name")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = contactPhone,
                            onValueChange = { viewModel.contactPhone.value = it },
                            label = { Text(strings.phoneNumberLabel) },
                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_contact_phone")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = contactEmail,
                            onValueChange = { viewModel.contactEmail.value = it },
                            label = { Text(strings.emailLabel) },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = contactOrg,
                            onValueChange = { viewModel.contactOrg.value = it },
                            label = { Text(strings.orgLabel) },
                            leadingIcon = { Icon(Icons.Default.Business, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    QRType.PHONE -> {
                        OutlinedTextField(
                            value = contactPhone,
                            onValueChange = { viewModel.contactPhone.value = it },
                            label = { Text(strings.phoneNumberLabel) },
                            placeholder = { Text("+1 555 010 9999") },
                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_phone")
                        )
                    }
                    QRType.EMAIL -> {
                        OutlinedTextField(
                            value = emailAddress,
                            onValueChange = { viewModel.emailAddress.value = it },
                            label = { Text(strings.emailAddressLabel) },
                            placeholder = { Text("someone@example.com") },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_email_address")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = emailSubject,
                            onValueChange = { viewModel.emailSubject.value = it },
                            label = { Text(strings.subjectLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = emailBody,
                            onValueChange = { viewModel.emailBody.value = it },
                            label = { Text(strings.bodyLabel) },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    QRType.SMS -> {
                        OutlinedTextField(
                            value = smsPhone,
                            onValueChange = { viewModel.smsPhone.value = it },
                            label = { Text(strings.smsPhoneLabel) },
                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_sms_phone")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = smsBody,
                            onValueChange = { viewModel.smsBody.value = it },
                            label = { Text(strings.smsMessageLabel) },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    QRType.LOCATION -> {
                        val parsedLat = locationLat.trim().toDoubleOrNull()
                        val parsedLng = locationLng.trim().toDoubleOrNull()
                        var miniStyle by remember(isDark) {
                            mutableStateOf(if (isDark) MapTileStyle.DARK else MapTileStyle.STREETS)
                        }
                        var miniZoom by remember { mutableFloatStateOf(13.5f) }

                        @SuppressLint("MissingPermission")
                        fun fillCurrentGps() {
                            scope.launch {
                                val client = LocationServices.getFusedLocationProviderClient(context)
                                val loc = runCatching { client.lastLocation.await() }.getOrNull()
                                    ?: runCatching {
                                        client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
                                    }.getOrNull()
                                if (loc != null) {
                                    viewModel.locationLat.value = "%.5f".format(Locale.US, loc.latitude)
                                    viewModel.locationLng.value = "%.5f".format(Locale.US, loc.longitude)
                                    if (viewModel.locationLabel.value.isBlank()) {
                                        viewModel.locationLabel.value = strings.mapCurrentLocation
                                    }
                                } else {
                                    Toast.makeText(context, strings.fetchingLocation, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }

                        val gpsPermissionLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.RequestMultiplePermissions()
                        ) { perms ->
                            val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                                perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                            if (granted) fillCurrentGps()
                        }

                        val previewLat = parsedLat ?: 28.6139
                        val previewLng = parsedLng ?: 77.2090
                        val previewPin = remember(parsedLat, parsedLng, locationLabel, strings.mapDroppedPin) {
                            if (parsedLat != null && parsedLng != null) {
                                listOf(
                                    MapPin(
                                        id = "qr_loc_pin",
                                        title = locationLabel.ifBlank { strings.mapDroppedPin },
                                        lat = parsedLat,
                                        lng = parsedLng,
                                        isDroppedPin = true
                                    )
                                )
                            } else {
                                emptyList()
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        ) {
                            InteractiveMapCanvas(
                                centerLat = previewLat,
                                centerLon = previewLng,
                                zoom = miniZoom,
                                onCameraChange = { _, _, newZoom -> miniZoom = newZoom },
                                userLocation = if (parsedLat != null && parsedLng != null) parsedLat to parsedLng else null,
                                pins = previewPin,
                                selectedPinId = "qr_loc_pin",
                                onPinSelected = {},
                                onMapTap = { tapLat, tapLng ->
                                    viewModel.locationLat.value = "%.5f".format(Locale.US, tapLat)
                                    viewModel.locationLng.value = "%.5f".format(Locale.US, tapLng)
                                },
                                tileStyle = miniStyle,
                                onCycleStyle = { miniStyle = miniStyle.next() },
                                onMyLocationClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    ) == PackageManager.PERMISSION_GRANTED ||
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        fillCurrentGps()
                                    } else {
                                        gpsPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                },
                                showControls = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    ) == PackageManager.PERMISSION_GRANTED ||
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        fillCurrentGps()
                                    } else {
                                        gpsPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("gen_location_use_gps")
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.useCurrentGpsBtn, maxLines = 1)
                            }

                            Button(
                                onClick = {
                                    onOpenMapPicker(
                                        if (parsedLat != null && parsedLng != null) {
                                            MapLaunchTarget(parsedLat, parsedLng, locationLabel)
                                        } else {
                                            null
                                        }
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("gen_location_pick_map")
                            ) {
                                Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.pickOnMapBtn, maxLines = 1)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = locationLat,
                                onValueChange = { viewModel.locationLat.value = it },
                                label = { Text(strings.latitudeLabel) },
                                placeholder = { Text("28.6139") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("input_location_lat")
                            )
                            OutlinedTextField(
                                value = locationLng,
                                onValueChange = { viewModel.locationLng.value = it },
                                label = { Text(strings.longitudeLabel) },
                                placeholder = { Text("77.2090") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("input_location_lng")
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = locationLabel,
                            onValueChange = { viewModel.locationLabel.value = it },
                            label = { Text(strings.locationNameLabel) },
                            leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_location_label")
                        )
                    }
                    QRType.BARCODE -> Unit
                }
                }
            }
        }
        }

        // --- 2.5 LOGO INSIDE QR CARD (QR & Bulk CSV Modes) ---
        if (createCategoryMode == "QR" || createCategoryMode == "BULK_CSV") {
            QrLogoCustomizationCard(
                centerLogoState = centerLogoState,
                customLogoBitmap = customLogoBitmap,
                logoShapeState = logoShapeState,
                logoSizeFractionState = logoSizeFractionState,
                onUploadClick = {
                    logoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemoveCustomLogo = { viewModel.clearCustomLogo() },
                onSelectCenterLogo = { viewModel.selectCenterLogo(it) },
                onSelectLogoShape = { viewModel.logoShape.value = it },
                onLogoSizeChange = { viewModel.logoSizeFraction.value = it }
            )
        }

        // --- 3. CUSTOMIZE STYLE PANEL (COLORS & PATTERNS) ---
        QrStyleCustomizationCard(
            showStyleCustomizer = showStyleCustomizer,
            onToggleExpanded = { showStyleCustomizer = !showStyleCustomizer },
            createCategoryMode = createCategoryMode,
            fgColorState = fgColorState,
            bgColorState = bgColorState,
            eyeStyleState = eyeStyleState,
            dotStyleState = dotStyleState,
            onSelectFgColor = { viewModel.fgColor.value = it },
            onSelectBgColor = { viewModel.bgColor.value = it },
            onOpenCustomFgPicker = { activeCustomColorTarget = "FG" },
            onOpenCustomBgPicker = { activeCustomColorTarget = "BG" },
            onSwapColors = { viewModel.swapQrColors() },
            onResetStyle = { viewModel.resetQrStyle() },
            onSelectEyeStyle = { viewModel.eyeStyle.value = it },
            onSelectDotStyle = { viewModel.dotStyle.value = it }
        )
    }

    val previewContent: @Composable () -> Unit = {
        // --- 4. PREVIEW AND ACTIONS ---
        if (createCategoryMode == "BULK_CSV") {
            BulkCsvResultsSection(viewModel = viewModel)
        } else if (generatedBitmap != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (createCategoryMode == "BARCODE") {
                            "${selectedBarcodeFormat.label} • ${strings.barcodeReadyTitle}"
                        } else {
                            strings.qrReadyTitle
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    // QR / Barcode Bitmap Preview
                    generatedBitmap?.let { bitmap ->
                        val isWideBarcode = createCategoryMode == "BARCODE" &&
                            (!selectedBarcodeFormat.is2D || selectedBarcodeFormat == BarcodeFormatOption.PDF_417)
                        Box(
                            modifier = Modifier
                                .then(
                                    if (isWideBarcode) {
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 160.dp, max = 230.dp)
                                    } else {
                                        Modifier.size(240.dp)
                                    }
                                )
                                .background(Color(bgColorState), RoundedCornerShape(16.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .padding(12.dp)
                                .align(Alignment.CenterHorizontally)
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = if (createCategoryMode == "BARCODE") {
                                    "Generated ${selectedBarcodeFormat.label} Barcode"
                                } else {
                                    "Generated QR Code"
                                },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("generated_qr_image")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Save to history button
                    Button(
                        onClick = {
                            viewModel.saveGeneratedToHistory()
                            Toast.makeText(context, strings.savedToHistoryToast, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("save_to_history_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.saveToHistoryBtn)
                    }

                    // Buttons Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Save button
                        Button(
                            onClick = {
                                generatedBitmap?.let { bitmap ->
                                    val filePrefix = if (createCategoryMode == "BARCODE") {
                                        selectedBarcodeFormat.name
                                    } else {
                                        generateType.name
                                    }
                                    scope.launch {
                                        val uri = withContext(Dispatchers.IO) {
                                            saveBitmapToGallery(context, bitmap, filePrefix)
                                        }
                                        if (uri != null) {
                                            viewModel.saveGeneratedToHistory()
                                            Toast.makeText(context, strings.savedToGalleryToast, Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, strings.saveErrorToast, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("save_to_gallery_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.saveToGalleryBtn)
                        }

                        // Share button
                        FilledTonalButton(
                            onClick = {
                                generatedBitmap?.let { bitmap ->
                                    scope.launch {
                                        shareBitmap(context, bitmap, strings.shareQrTitle)
                                        viewModel.saveGeneratedToHistory()
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 6.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("share_qr_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.shareBtn)
                        }
                    }
                }
            }
        } else {
            // Visual Empty / Error / Instructions State
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (qrGenerationError != null && createCategoryMode == "QR") {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = qrGenerationError ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Icon(
                        imageVector = if (createCategoryMode == "BARCODE") Icons.Default.ViewWeek else Icons.Default.QrCode2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(80.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (createCategoryMode == "BARCODE") strings.enterBarcodePrompt else strings.enterDetailsPrompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTwoPane = maxWidth >= 840.dp
        if (isTwoPane) {
            val leftScroll = rememberScrollState()
            val rightScroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight()
                        .verticalScroll(leftScroll)
                ) {
                    controlsContent()
                    Spacer(modifier = Modifier.height(80.dp))
                }
                Column(
                    modifier = Modifier
                        .weight(0.85f)
                        .fillMaxHeight()
                        .verticalScroll(rightScroll)
                ) {
                    previewContent()
                    Spacer(modifier = Modifier.height(80.dp))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    controlsContent()
                    previewContent()
                    Spacer(modifier = Modifier.height(100.dp)) // Avoid content hiding under bottom navigation
                }
            }
        }
    }
}

@Composable
private fun QrLogoCustomizationCard(
    centerLogoState: String,
    customLogoBitmap: Bitmap?,
    logoShapeState: String,
    logoSizeFractionState: Float,
    onUploadClick: () -> Unit,
    onRemoveCustomLogo: () -> Unit,
    onSelectCenterLogo: (String) -> Unit,
    onSelectLogoShape: (String) -> Unit,
    onLogoSizeChange: (Float) -> Unit
) {
    val strings = LocalAppStrings.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.qrLogoCardTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                FilledTonalButton(
                    onClick = onUploadClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pick_qr_logo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (customLogoBitmap != null) strings.changeLogoBtn else strings.uploadLogoBtn,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            // Uploaded custom logo preview strip
            AnimatedVisibility(visible = customLogoBitmap != null) {
                customLogoBitmap?.let { logoBmp ->
                    val previewShape = when (logoShapeState) {
                        "CIRCLE" -> CircleShape
                        "SQUARE" -> RoundedCornerShape(4.dp)
                        else -> RoundedCornerShape(12.dp)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                bitmap = logoBmp.asImageBitmap(),
                                contentDescription = strings.customLogoLabel,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(previewShape)
                                    .border(1.5.dp, MaterialTheme.colorScheme.primary, previewShape)
                                    .testTag("custom_logo_preview")
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = strings.customLogoLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = strings.logoScannableHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onRemoveCustomLogo,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("remove_qr_logo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.removeLogoDesc,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Preset + Custom Logo chips
            val logoOptions = remember(customLogoBitmap != null) {
                buildList {
                    add("NONE")
                    if (customLogoBitmap != null) add("CUSTOM")
                    addAll(listOf("LOCATION", "WIFI", "LINK", "PHONE", "EMAIL", "SMS", "CONTACT", "STAR"))
                }
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(logoOptions) { logo ->
                    FilterChip(
                        selected = centerLogoState == logo,
                        onClick = { onSelectCenterLogo(logo) },
                        label = {
                            Text(
                                when (logo) {
                                    "NONE" -> strings.none
                                    "CUSTOM" -> strings.customLogoLabel
                                    "LOCATION" -> strings.typeLocation
                                    "WIFI" -> strings.typeWifi
                                    "LINK" -> "Link"
                                    "PHONE" -> strings.typePhone
                                    "EMAIL" -> strings.typeEmail
                                    "SMS" -> strings.typeSms
                                    "CONTACT" -> strings.typeContact
                                    else -> "Star"
                                }
                            )
                        },
                        modifier = Modifier.testTag("logo_chip_${logo.lowercase()}")
                    )
                }
            }

            // Shape & Size controls when a logo is active
            val isLogoActive = centerLogoState != "NONE" && (centerLogoState != "CUSTOM" || customLogoBitmap != null)
            AnimatedVisibility(visible = isLogoActive) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Text(
                        text = strings.logoShapeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("ROUNDED", "CIRCLE", "SQUARE")) { shape ->
                            FilterChip(
                                selected = logoShapeState == shape,
                                onClick = { onSelectLogoShape(shape) },
                                label = {
                                    Text(
                                        when (shape) {
                                            "CIRCLE" -> strings.circle
                                            "SQUARE" -> strings.square
                                            else -> strings.rounded
                                        }
                                    )
                                },
                                modifier = Modifier.testTag("logo_shape_${shape.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.logoSizeLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${(logoSizeFractionState * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = logoSizeFractionState,
                        onValueChange = onLogoSizeChange,
                        valueRange = 0.16f..0.25f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("logo_size_slider")
                    )
                }
            }
        }
    }
}

@Composable
private fun QrStyleCustomizationCard(
    showStyleCustomizer: Boolean,
    onToggleExpanded: () -> Unit,
    createCategoryMode: String,
    fgColorState: Int,
    bgColorState: Int,
    eyeStyleState: String,
    dotStyleState: String,
    onSelectFgColor: (Int) -> Unit,
    onSelectBgColor: (Int) -> Unit,
    onOpenCustomFgPicker: () -> Unit,
    onOpenCustomBgPicker: () -> Unit,
    onSwapColors: () -> Unit,
    onResetStyle: () -> Unit,
    onSelectEyeStyle: (String) -> Unit,
    onSelectDotStyle: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val fgPresets = remember {
        listOf(
            Color.Black,
            Color(0xFF0F172A), // Slate Dark
            Color(0xFF1E3A8A), // Indigo
            Color(0xFF064E3B), // Forest Green
            Color(0xFF7F1D1D), // Crimson Red
            Color(0xFF581C87), // Deep Purple
            Color(0xFF7C2D12), // Rust Brown
            Color(0xFF0E7490)  // Deep Cyan
        )
    }
    val bgPresets = remember {
        listOf(
            Color.White,
            Color(0xFFF1F5F9), // Slate Light
            Color(0xFFFEF3C7), // Cream Yellow
            Color(0xFFECFDF5), // Mint Green
            Color(0xFFEFF6FF), // Soft Blue
            Color(0xFFFDF2F8), // Soft Pink
            Color(0xFFF5F3FF), // Soft Lavender
            Color(0xFF111827)  // Dark Night
        )
    }

    val fgIsCustom = remember(fgColorState) { fgPresets.none { it.toArgb() == fgColorState } }
    val bgIsCustom = remember(bgColorState) { bgPresets.none { it.toArgb() == bgColorState } }
    val contrastRatio = remember(fgColorState, bgColorState) {
        QRUtils.calculateContrastRatio(fgColorState, bgColorState)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = strings.styleOptionsTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onSwapColors,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("swap_qr_colors_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapVert,
                            contentDescription = strings.swapColorsBtn,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onResetStyle,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reset_qr_style_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = strings.resetStyleBtn,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleExpanded,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("toggle_style_customizer_button")
                    ) {
                        Icon(
                            imageVector = if (showStyleCustomizer) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = strings.styleOptionsTitle
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showStyleCustomizer,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(12.dp))

                    // Low contrast scannability warning
                    AnimatedVisibility(visible = contrastRatio < 3.0) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .testTag("low_contrast_warning")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.lowContrastWarning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    // --- FG Color Picker ---
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.fgColorLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = String.format(Locale.US, "#%06X", 0xFFFFFF and fgColorState),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        items(fgPresets) { color ->
                            val argb = color.toArgb()
                            ColorSwatchButton(
                                color = color,
                                isSelected = fgColorState == argb,
                                contentDesc = "Foreground #${Integer.toHexString(0xFFFFFF and argb)}",
                                testTag = "fg_color_${Integer.toHexString(0xFFFFFF and argb)}",
                                onClick = { onSelectFgColor(argb) }
                            )
                        }
                        item {
                            CustomColorSwatchButton(
                                activeCustomColor = if (fgIsCustom) Color(fgColorState) else null,
                                contentDesc = "${strings.customColorBtn} ${strings.fgColorLabel}",
                                testTag = "custom_fg_color_button",
                                onClick = onOpenCustomFgPicker
                            )
                        }
                    }

                    // --- BG Color Picker ---
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.bgColorLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = String.format(Locale.US, "#%06X", 0xFFFFFF and bgColorState),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        items(bgPresets) { color ->
                            val argb = color.toArgb()
                            ColorSwatchButton(
                                color = color,
                                isSelected = bgColorState == argb,
                                contentDesc = "Background #${Integer.toHexString(0xFFFFFF and argb)}",
                                testTag = "bg_color_${Integer.toHexString(0xFFFFFF and argb)}",
                                onClick = { onSelectBgColor(argb) }
                            )
                        }
                        item {
                            CustomColorSwatchButton(
                                activeCustomColor = if (bgIsCustom) Color(bgColorState) else null,
                                contentDesc = "${strings.customColorBtn} ${strings.bgColorLabel}",
                                testTag = "custom_bg_color_button",
                                onClick = onOpenCustomBgPicker
                            )
                        }
                    }

                    if (createCategoryMode == "QR" || createCategoryMode == "BULK_CSV") {
                        // --- Eye Style Choice ---
                        Text(
                            text = strings.eyeShapeLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp)
                        ) {
                            items(listOf("SQUARE", "ROUNDED", "CIRCLE", "LEAF")) { style ->
                                val label = when (style) {
                                    "SQUARE" -> strings.square
                                    "ROUNDED" -> strings.rounded
                                    "CIRCLE" -> strings.circle
                                    else -> strings.leaf
                                }
                                FilterChip(
                                    selected = eyeStyleState == style,
                                    onClick = { onSelectEyeStyle(style) },
                                    leadingIcon = {
                                        EyeShapePreviewIcon(
                                            eyeStyle = style,
                                            tint = if (eyeStyleState == style) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("eye_style_${style.lowercase()}")
                                )
                            }
                        }

                        // --- Dot Style Choice ---
                        Text(
                            text = strings.dotStyleLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(listOf("SQUARE", "ROUNDED_DOTS", "CIRCLE_DOTS", "DIAMOND")) { style ->
                                val label = when (style) {
                                    "SQUARE" -> strings.squarePixels
                                    "ROUNDED_DOTS" -> strings.roundedDots
                                    "CIRCLE_DOTS" -> strings.circleDots
                                    else -> strings.diamondDots
                                }
                                FilterChip(
                                    selected = dotStyleState == style,
                                    onClick = { onSelectDotStyle(style) },
                                    leadingIcon = {
                                        DotPatternPreviewIcon(
                                            dotStyle = style,
                                            tint = if (dotStyleState == style) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("dot_style_${style.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchButton(
    color: Color,
    isSelected: Boolean,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit
) {
    val checkTint = if (color.luminance() > 0.5f) Color.Black else Color.White
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = contentDesc, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(color)
                .border(
                    width = if (isSelected) 3.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    shape = CircleShape
                )
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = contentDesc,
                    tint = checkTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CustomColorSwatchButton(
    activeCustomColor: Color?,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = contentDesc, onClick = onClick)
            .testTag(testTag)
    ) {
        val bgColor = activeCustomColor ?: MaterialTheme.colorScheme.surface
        val iconTint = if (activeCustomColor != null) {
            if (activeCustomColor.luminance() > 0.5f) Color.Black else Color.White
        } else {
            MaterialTheme.colorScheme.primary
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(
                    width = if (activeCustomColor != null) 3.dp else 1.5.dp,
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape
                )
        ) {
            Icon(
                imageVector = if (activeCustomColor != null) Icons.Default.Edit else Icons.Default.Colorize,
                contentDescription = contentDesc,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun EyeShapePreviewIcon(eyeStyle: String, tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val stroke = w * 0.16f
        when (eyeStyle) {
            "CIRCLE" -> {
                drawCircle(color = tint, radius = w * 0.42f, style = Stroke(width = stroke))
                drawCircle(color = tint, radius = w * 0.18f)
            }
            "ROUNDED" -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(w - stroke, w - stroke),
                    cornerRadius = CornerRadius(w * 0.25f, w * 0.25f),
                    style = Stroke(width = stroke)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.3f, w * 0.3f),
                    size = Size(w * 0.4f, w * 0.4f),
                    cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
                )
            }
            "LEAF" -> {
                val outerPath = Path().apply {
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            left = stroke / 2f,
                            top = stroke / 2f,
                            right = w - stroke / 2f,
                            bottom = w - stroke / 2f,
                            topLeftCornerRadius = CornerRadius(w * 0.42f, w * 0.42f),
                            topRightCornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                            bottomRightCornerRadius = CornerRadius(w * 0.42f, w * 0.42f),
                            bottomLeftCornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
                        )
                    )
                }
                drawPath(outerPath, color = tint, style = Stroke(width = stroke))
                drawCircle(color = tint, radius = w * 0.18f)
            }
            else -> {
                drawRect(
                    color = tint,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(w - stroke, w - stroke),
                    style = Stroke(width = stroke)
                )
                drawRect(
                    color = tint,
                    topLeft = Offset(w * 0.3f, w * 0.3f),
                    size = Size(w * 0.4f, w * 0.4f)
                )
            }
        }
    }
}

@Composable
private fun DotPatternPreviewIcon(dotStyle: String, tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val centers = listOf(
            Offset(w * 0.26f, w * 0.26f),
            Offset(w * 0.74f, w * 0.26f),
            Offset(w * 0.26f, w * 0.74f),
            Offset(w * 0.74f, w * 0.74f)
        )
        val dotSize = w * 0.34f
        centers.forEach { c ->
            when (dotStyle) {
                "CIRCLE_DOTS" -> {
                    drawCircle(color = tint, radius = dotSize * 0.5f, center = c)
                }
                "ROUNDED_DOTS" -> {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(c.x - dotSize / 2f, c.y - dotSize / 2f),
                        size = Size(dotSize, dotSize),
                        cornerRadius = CornerRadius(dotSize * 0.35f, dotSize * 0.35f)
                    )
                }
                "DIAMOND" -> {
                    val r = dotSize * 0.54f
                    val path = Path().apply {
                        moveTo(c.x, c.y - r)
                        lineTo(c.x + r, c.y)
                        lineTo(c.x, c.y + r)
                        lineTo(c.x - r, c.y)
                        close()
                    }
                    drawPath(path, color = tint)
                }
                else -> {
                    drawRect(
                        color = tint,
                        topLeft = Offset(c.x - dotSize / 2f, c.y - dotSize / 2f),
                        size = Size(dotSize, dotSize)
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomColorPickerDialog(
    title: String,
    initialColorArgb: Int,
    hexLabel: String,
    applyLabel: String,
    cancelLabel: String,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit
) {
    var red by remember(initialColorArgb) { mutableIntStateOf((initialColorArgb shr 16) and 0xFF) }
    var green by remember(initialColorArgb) { mutableIntStateOf((initialColorArgb shr 8) and 0xFF) }
    var blue by remember(initialColorArgb) { mutableIntStateOf(initialColorArgb and 0xFF) }
    var hexText by remember(initialColorArgb) {
        mutableStateOf(String.format(Locale.US, "#%06X", 0xFFFFFF and initialColorArgb))
    }
    val currentArgb = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
    val isHexValid = QRUtils.parseHexColorOrNull(hexText) != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color(currentArgb))
                            .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .testTag("custom_color_dialog_preview")
                    )
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { input ->
                            hexText = input.uppercase(Locale.US).take(7)
                            QRUtils.parseHexColorOrNull(input)?.let { parsed ->
                                red = (parsed shr 16) and 0xFF
                                green = (parsed shr 8) and 0xFF
                                blue = parsed and 0xFF
                            }
                        },
                        label = { Text(hexLabel) },
                        isError = !isHexValid,
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_color_hex_input")
                    )
                }

                // RGB Sliders
                RgbChannelSlider(
                    channelLabel = "R",
                    value = red,
                    trackColor = Color(0xFFEF4444),
                    onValueChange = { r ->
                        red = r
                        hexText = String.format(Locale.US, "#%02X%02X%02X", red, green, blue)
                    }
                )
                RgbChannelSlider(
                    channelLabel = "G",
                    value = green,
                    trackColor = Color(0xFF22C55E),
                    onValueChange = { g ->
                        green = g
                        hexText = String.format(Locale.US, "#%02X%02X%02X", red, green, blue)
                    }
                )
                RgbChannelSlider(
                    channelLabel = "B",
                    value = blue,
                    trackColor = Color(0xFF3B82F6),
                    onValueChange = { b ->
                        blue = b
                        hexText = String.format(Locale.US, "#%02X%02X%02X", red, green, blue)
                    }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(currentArgb) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("custom_color_apply_button")
            ) {
                Text(applyLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(cancelLabel)
            }
        }
    )
}

@Composable
private fun RgbChannelSlider(
    channelLabel: String,
    value: Int,
    trackColor: Color,
    onValueChange: (Int) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = channelLabel,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = trackColor,
            modifier = Modifier.width(20.dp)
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(
                thumbColor = trackColor,
                activeTrackColor = trackColor
            ),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp)
        )
        Text(
            text = value.toString().padStart(3, ' '),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.width(34.dp),
            textAlign = TextAlign.End
        )
    }
}

data class QRCategoryItem(
    val type: QRType,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

// Save Bitmap to Pictures Gallery Helper
private fun saveBitmapToGallery(context: Context, bitmap: Bitmap, title: String): Uri? {
    val filename = "QR_${title}_${System.currentTimeMillis()}.png"
    val contentResolver = context.contentResolver
    val contentValues = android.content.ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
        put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/QR_Code_Hub")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
    }

    val imageUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues) ?: return null
    try {
        contentResolver.openOutputStream(imageUri).use { out ->
            if (out != null) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            contentValues.clear()
            contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
            contentResolver.update(imageUri, contentValues, null, null)
        }
        return imageUri
    } catch (e: Exception) {
        contentResolver.delete(imageUri, null, null)
        return null
    }
}

// Share Bitmap via Intent Helper using FileProvider
private suspend fun shareBitmap(context: Context, bitmap: Bitmap, chooserTitle: String) {
    try {
        val contentUri = withContext(Dispatchers.IO) {
            val cachePath = File(context.cacheDir, "images")
            cachePath.mkdirs()
            val file = File(cachePath, "shared_qr_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "com.aistudio.qrscanner.qrhub.fileprovider",
                file
            )
        }

        if (contentUri != null) {
            val shareIntent = Intent().apply {
                action = Intent.ACTION_SEND
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                setDataAndType(contentUri, context.contentResolver.getType(contentUri))
                putExtra(Intent.EXTRA_STREAM, contentUri)
            }
            context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Share failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}
