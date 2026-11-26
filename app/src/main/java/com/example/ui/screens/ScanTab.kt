package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import com.example.util.HapticFeedbackManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.BatchFeedback
import com.example.ui.MainViewModel
import com.example.ui.components.CameraScannerView
import com.example.util.BatchScannedItem
import com.example.util.LocalAppStrings
import com.example.util.QRType
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanTab(
    viewModel: MainViewModel,
    onOpenSettings: () -> Unit = {},
    onOpenMap: (MapLaunchTarget?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scannedResult by viewModel.scannedResult.collectAsState()
    val isFlashEnabled by viewModel.isFlashEnabled.collectAsState()
    val cameraPermissionGranted by viewModel.cameraPermissionGranted.collectAsState()
    val galleryError by viewModel.galleryDecodeError.collectAsState()
    val isBatchMode by viewModel.isBatchMode.collectAsState()
    val batchItems by viewModel.batchItems.collectAsState()
    val batchFeedback by viewModel.batchFeedback.collectAsState()

    var showBatchSaveDialog by remember { mutableStateOf(false) }
    var batchTitleInput by remember { mutableStateOf("") }
    var isBatchExpanded by remember { mutableStateOf(true) }

    val toneGen = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose { toneGen?.release() }
    }

    var lastHapticedScanResult by remember { mutableStateOf(scannedResult) }
    LaunchedEffect(scannedResult) {
        val current = scannedResult
        if (current != null && current !== lastHapticedScanResult) {
            HapticFeedbackManager.triggerScanSuccess(context)
        }
        lastHapticedScanResult = current
    }

    LaunchedEffect(batchFeedback) {
        val fb = batchFeedback ?: return@LaunchedEffect
        when (fb) {
            is BatchFeedback.Added -> {
                runCatching { toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 75) }
                HapticFeedbackManager.triggerBatchAdded(context)
            }
            is BatchFeedback.Duplicate -> {
                HapticFeedbackManager.triggerBatchDuplicate(context)
            }
        }
        delay(2200L)
        viewModel.clearBatchFeedback()
    }

    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.setCameraPermissionGranted(isGranted)
    }

    // Check permission initially
    LaunchedEffect(Unit) {
        val hasPermission = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        viewModel.setCameraPermissionGranted(hasPermission)
        if (!hasPermission) {
            permissionLauncher.launch(android.Manifest.permission.CAMERA)
        }
    }

    // Gallery Picker using Google Play Policy-compliant Android Photo Picker
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.decodeFromGallery(uri)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (cameraPermissionGranted) {
            CameraScannerView(
                isFlashEnabled = isFlashEnabled,
                onQRScanned = { result, format ->
                    viewModel.onQRScanned(result, format)
                }
            )

            // Top action buttons row + Single/Batch mode switcher
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Flashlight button
                        FilledIconButton(
                            onClick = { viewModel.toggleFlash() },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("flash_toggle")
                        ) {
                            Icon(
                                imageVector = if (isFlashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = strings.toggleFlashDesc
                            )
                        }

                        // Map quick-open button
                        FilledIconButton(
                            onClick = { onOpenMap(null) },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("scan_open_map_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Map,
                                contentDescription = strings.openMapDesc
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Black.copy(alpha = 0.88f),
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .testTag("scan_brand_header")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.qr_master_logo),
                                contentDescription = strings.scanHeader,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Text(
                                text = strings.scanHeader,
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Gallery Import Button
                        FilledIconButton(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("gallery_picker")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = strings.galleryPickDesc
                            )
                        }

                        // Settings Button
                        FilledIconButton(
                            onClick = onOpenSettings,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("scan_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = strings.settingsTitle
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Single vs Batch Mode Segmented Pill
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.widthIn(max = 260.dp)
                ) {
                    SegmentedButton(
                        selected = !isBatchMode,
                        onClick = { viewModel.setBatchMode(false) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("scan_mode_single")
                    ) {
                        Text(strings.scanModeSingle, maxLines = 1)
                    }
                    SegmentedButton(
                        selected = isBatchMode,
                        onClick = { viewModel.setBatchMode(true) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = { Icon(Icons.Default.CollectionsBookmark, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("scan_mode_batch")
                    ) {
                        Text(
                            text = if (batchItems.isNotEmpty()) "${strings.scanModeBatch} (${batchItems.size})" else strings.scanModeBatch,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Live Batch Capture Toast Pill
                AnimatedVisibility(
                    visible = isBatchMode && batchFeedback != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    val fb = batchFeedback
                    if (fb != null) {
                        val isDup = fb is BatchFeedback.Duplicate
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isDup) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                            tonalElevation = 4.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isDup) Icons.Default.Info else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isDup) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = when (fb) {
                                        is BatchFeedback.Added -> "${strings.batchAddedPrefix} ${fb.label} (#${fb.totalCount})"
                                        is BatchFeedback.Duplicate -> "${strings.batchAlreadyScanned}: ${fb.label}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Educational Permission Denied state
            Box(modifier = Modifier.fillMaxSize()) {
                FilledIconButton(
                    onClick = onOpenSettings,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .testTag("scan_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = strings.settingsTitle
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Camera",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(72.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = strings.cameraPermTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.cameraPermDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { permissionLauncher.launch(android.Manifest.permission.CAMERA) },
                        modifier = Modifier.testTag("grant_permission_button")
                    ) {
                        Text(strings.grantPermission)
                    }
                }
            }
        }

        // Gallery import error indicator
        if (galleryError != null) {
            AlertDialog(
                onDismissRequest = { viewModel.clearGalleryError() },
                confirmButton = {
                    TextButton(onClick = { viewModel.clearGalleryError() }) {
                        Text(strings.ok)
                    }
                },
                title = { Text(strings.galleryDecodeTitle) },
                text = { Text(galleryError ?: "") }
            )
        }

        // Batch Scanning Queue Dock
        AnimatedVisibility(
            visible = isBatchMode,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            BatchScanDock(
                items = batchItems,
                isExpanded = isBatchExpanded,
                onToggleExpand = { isBatchExpanded = !isBatchExpanded },
                onCopyItem = { raw -> copyToClipboard(context, raw, strings.copiedToast) },
                onRemoveItem = { viewModel.removeBatchItem(it) },
                onClearBatch = { viewModel.clearBatch() },
                onSaveClick = {
                    val timestampLabel = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date())
                    batchTitleInput = "${strings.batchDefaultTitlePrefix} (${batchItems.size}) • $timestampLabel"
                    showBatchSaveDialog = true
                }
            )
        }

        // Scanned Result Bottom Display Modal/Card (Single Mode)
        AnimatedVisibility(
            visible = !isBatchMode && scannedResult != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val result = scannedResult
            if (result != null) {
                var copiedRecently by remember(result.rawContent) { mutableStateOf(false) }
                LaunchedEffect(copiedRecently, result.rawContent) {
                    if (copiedRecently) {
                        delay(2000L)
                        copiedRecently = false
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp)
                        .testTag("scanned_result_card"),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp)
                    ) {
                        // Title row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val icon = when (result.type) {
                                QRType.WIFI -> Icons.Default.Wifi
                                QRType.CONTACT -> Icons.Default.Person
                                QRType.URL -> Icons.Default.Link
                                QRType.PHONE -> Icons.Default.Phone
                                QRType.SMS -> Icons.Default.Sms
                                QRType.EMAIL -> Icons.Default.Email
                                QRType.LOCATION -> Icons.Default.LocationOn
                                QRType.BARCODE -> Icons.Default.ViewWeek
                                QRType.TEXT -> Icons.AutoMirrored.Filled.Notes
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = result.displayTitle,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = result.displayTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { viewModel.clearScannedResult() },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = strings.close)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Selectable Body/Content Section
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionContainer {
                                Text(
                                    text = result.displayBody,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 6,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Prominent Dedicated "Copy to Clipboard" Button
                        Button(
                            onClick = {
                                copyToClipboard(context, result.rawContent, strings.copiedToast)
                                copiedRecently = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (copiedRecently) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                contentColor = if (copiedRecently) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("copy_button")
                        ) {
                            Icon(
                                imageVector = if (copiedRecently) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = strings.copyToClipboard,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (copiedRecently) strings.copiedToClipboard else strings.copyToClipboard,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Secondary Actions Row: Share + Context-Specific Dynamic Action
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    shareText(context, result.rawContent, strings.shareQrTitle)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("share_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = strings.share, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.share, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            Button(
                                onClick = {
                                    if (result.type == QRType.LOCATION) {
                                        val lat = result.extraData["lat"]?.toDoubleOrNull()
                                        val lng = result.extraData["lng"]?.toDoubleOrNull()
                                        val label = result.extraData["label"].orEmpty()
                                        if (lat != null && lng != null) {
                                            onOpenMap(MapLaunchTarget(lat, lng, label))
                                        } else {
                                            handleDynamicAction(context, result.type, result.rawContent, result.extraData)
                                        }
                                    } else {
                                        handleDynamicAction(context, result.type, result.rawContent, result.extraData)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1.25f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("dynamic_action_button")
                            ) {
                                val label = when (result.type) {
                                    QRType.WIFI -> strings.actionAddWifi
                                    QRType.CONTACT -> strings.actionSaveContact
                                    QRType.URL -> strings.actionOpenSite
                                    QRType.PHONE -> strings.actionCall
                                    QRType.SMS -> strings.actionSendSms
                                    QRType.EMAIL -> strings.actionSendEmail
                                    QRType.LOCATION -> strings.actionOpenMap
                                    QRType.BARCODE -> strings.actionLookupProduct
                                    QRType.TEXT -> strings.actionWebSearch
                                }
                                val icon = when (result.type) {
                                    QRType.WIFI -> Icons.Default.Wifi
                                    QRType.CONTACT -> Icons.Default.PersonAdd
                                    QRType.URL -> Icons.Default.OpenInBrowser
                                    QRType.PHONE -> Icons.Default.Call
                                    QRType.SMS -> Icons.AutoMirrored.Filled.Send
                                    QRType.EMAIL -> Icons.Default.Mail
                                    QRType.LOCATION -> Icons.Default.Map
                                    QRType.BARCODE -> Icons.Default.Search
                                    QRType.TEXT -> Icons.Default.Search
                                }
                                Icon(icon, contentDescription = label, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBatchSaveDialog) {
        AlertDialog(
            onDismissRequest = { showBatchSaveDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.CollectionsBookmark,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(strings.saveCollectionBtn, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${batchItems.size} ${strings.batchItemsSuffix}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = batchTitleInput,
                        onValueChange = { batchTitleInput = it },
                        label = { Text(strings.batchCollectionNameLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("batch_collection_title_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveBatchCollection(batchTitleInput)
                        showBatchSaveDialog = false
                        Toast.makeText(context, strings.batchSavedToast, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("confirm_save_batch_button")
                ) {
                    Text(strings.saveCollectionBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchSaveDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun BatchScanDock(
    items: List<BatchScannedItem>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCopyItem: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearBatch: () -> Unit,
    onSaveClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(12.dp)
            .testTag("batch_scan_dock"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CollectionsBookmark,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${strings.batchQueueTitle} • ${items.size} ${strings.batchCapturedSuffix}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (items.isEmpty()) {
                        Text(
                            text = strings.batchHintScanMore,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (items.isNotEmpty()) {
                    IconButton(onClick = onToggleExpand) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                            contentDescription = strings.batchQueueTitle
                        )
                    }
                }
            }

            if (items.isNotEmpty()) {
                AnimatedVisibility(visible = isExpanded) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 156.dp)
                            .padding(vertical = 8.dp)
                    ) {
                        items(items = items, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when (item.parsed.type) {
                                            QRType.WIFI -> Icons.Default.Wifi
                                            QRType.CONTACT -> Icons.Default.Person
                                            QRType.URL -> Icons.Default.Link
                                            QRType.PHONE -> Icons.Default.Phone
                                            QRType.SMS -> Icons.Default.Sms
                                            QRType.EMAIL -> Icons.Default.Email
                                            QRType.LOCATION -> Icons.Default.LocationOn
                                            QRType.BARCODE -> Icons.Default.ViewWeek
                                            QRType.TEXT -> Icons.Default.QrCode
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.parsed.displayTitle,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.rawContent,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onCopyItem(item.rawContent) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("batch_copy_item_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = strings.copyToClipboard,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveItem(item.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = strings.deleteDesc,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onClearBatch,
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("clear_batch_button")
                    ) {
                        Text(strings.clearBatchBtn)
                    }
                    Button(
                        onClick = onSaveClick,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("save_batch_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("${strings.saveCollectionBtn} (${items.size})")
                    }
                }
            }
        }
    }
}

// Helpers
private fun copyToClipboard(context: Context, text: String, toastMessage: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Scanned QR Result", text)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
}

private fun shareText(context: Context, text: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, title))
}

private fun handleDynamicAction(context: Context, type: QRType, rawContent: String, extraData: Map<String, String>) {
    try {
        when (type) {
            QRType.URL -> {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawContent))
                context.startActivity(intent)
            }
            QRType.PHONE -> {
                val phone = extraData["phone"] ?: rawContent
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                context.startActivity(intent)
            }
            QRType.SMS -> {
                val phone = extraData["phone"] ?: ""
                val msg = extraData["message"] ?: ""
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                    putExtra("sms_body", msg)
                }
                context.startActivity(intent)
            }
            QRType.EMAIL -> {
                val email = extraData["email"] ?: ""
                val subject = extraData["subject"] ?: ""
                val body = extraData["body"] ?: ""
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")).apply {
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, body)
                }
                context.startActivity(intent)
            }
            QRType.CONTACT -> {
                val name = extraData["name"] ?: ""
                val phone = extraData["phone"] ?: ""
                val email = extraData["email"] ?: ""
                val org = extraData["org"] ?: ""
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    this.type = ContactsContract.RawContacts.CONTENT_TYPE
                    putExtra(ContactsContract.Intents.Insert.NAME, name)
                    putExtra(ContactsContract.Intents.Insert.PHONE, phone)
                    putExtra(ContactsContract.Intents.Insert.EMAIL, email)
                    putExtra(ContactsContract.Intents.Insert.COMPANY, org)
                }
                context.startActivity(intent)
            }
            QRType.WIFI -> {
                // Since modern Android prevents Direct Wifi config from normal apps easily without complex system API,
                // we copy ssid and password, and guide the user, or show the prompt.
                // Let's guide the user nicely by opening standard Wifi settings and copying credentials!
                val ssid = extraData["ssid"] ?: ""
                val pass = extraData["password"] ?: ""
                
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("Wifi Password", pass)
                clipboard.setPrimaryClip(clip)
                
                Toast.makeText(context, "Wi-Fi password copied! Network: $ssid", Toast.LENGTH_LONG).show()
                
                val intent = Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
                context.startActivity(intent)
            }
            QRType.LOCATION -> {
                val uri = Uri.parse(rawContent)
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            }
            QRType.TEXT, QRType.BARCODE -> {
                // Perform a google search of the scanned text or barcode value!
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${java.net.URLEncoder.encode(rawContent, "UTF-8")}"))
                context.startActivity(intent)
            }
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Unable to open action: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}
