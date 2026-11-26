package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CloudQRHistory
import com.example.data.QRHistory
import com.example.data.UiState
import com.example.ui.CloudSyncStatus
import com.example.ui.HistoryDateFilter
import com.example.ui.MainViewModel
import com.example.ui.components.SignInRequiredGate
import com.example.util.BatchCollectionCodec
import com.example.util.BatchScannedItem
import com.example.util.LocalAppStrings
import com.example.util.QRType
import com.example.util.QRUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HistoryTab(
    viewModel: MainViewModel,
    onOpenMap: (MapLaunchTarget?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val historyItems by viewModel.historyItems.collectAsStateWithLifecycle()
    val cloudHistoryState by viewModel.cloudHistoryState.collectAsStateWithLifecycle()
    val unsyncedCount by viewModel.unsyncedLocalCount.collectAsStateWithLifecycle()
    val cloudSyncStatus by viewModel.cloudSyncStatus.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filterType by viewModel.filterType.collectAsStateWithLifecycle()
    val codeTypeFilter by viewModel.codeTypeFilter.collectAsStateWithLifecycle()
    val dateFilter by viewModel.dateFilter.collectAsStateWithLifecycle()
    val customDateMillis by viewModel.customDateMillis.collectAsStateWithLifecycle()

    var showCloudSource by remember(viewModel.isSignedIn) { mutableStateOf(viewModel.isSignedIn) }
    var showAdvancedFilters by remember { mutableStateOf(true) }
    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showClearCloudConfirm by remember { mutableStateOf(false) }
    var selectedItemForDetail by remember { mutableStateOf<HistoryEntryDisplay?>(null) }

    val hasAdvancedFilter = codeTypeFilter != "ALL" || dateFilter != HistoryDateFilter.ALL
    val hasAnyFilter = searchQuery.isNotBlank() || filterType != "ALL" || hasAdvancedFilter

    LaunchedEffect(cloudSyncStatus) {
        when (val status = cloudSyncStatus) {
            is CloudSyncStatus.Synced -> {
                if (status.uploadedCount > 0) {
                    Toast.makeText(
                        context,
                        "${strings.syncedSuccessToast} (${status.uploadedCount})",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                viewModel.resetCloudSyncStatus()
            }
            is CloudSyncStatus.Error -> {
                Toast.makeText(context, status.message, Toast.LENGTH_SHORT).show()
                viewModel.resetCloudSyncStatus()
            }
            else -> {}
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // --- 0. LOCAL vs CLOUD SWITCHER ---
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            SegmentedButton(
                selected = showCloudSource,
                onClick = { showCloudSource = true },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp)) }
            ) {
                Text(strings.cloudSyncTab)
            }
            SegmentedButton(
                selected = !showCloudSource,
                onClick = { showCloudSource = false },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(18.dp)) }
            ) {
                Text(strings.localStorageTab)
            }
        }

        // --- 1. SEARCH BAR (CONTENT, DATE, OR CODE TYPE) ---
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { viewModel.searchQuery.value = it },
            placeholder = { Text(strings.searchHistoryHint) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.searchQuery.value = "" },
                            modifier = Modifier.testTag("clear_search_button")
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = strings.close)
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { showAdvancedFilters = !showAdvancedFilters },
                            modifier = Modifier.testTag("toggle_history_filters_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = strings.filterPanelLabel,
                                tint = if (showAdvancedFilters || hasAdvancedFilter) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        if (hasAdvancedFilter) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-8).dp, y = 8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .testTag("history_search_input")
        )

        // --- 2. ORIGIN FILTER ROW & ACTIONS ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    FilterChipData("ALL", strings.filterAll),
                    FilterChipData("SCANNED", strings.filterScanned),
                    FilterChipData("GENERATED", strings.filterGenerated)
                ).forEach { filter ->
                    FilterChip(
                        selected = filterType == filter.code,
                        onClick = { viewModel.filterType.value = filter.code },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("filter_chip_${filter.code.lowercase()}")
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasAnyFilter) {
                    TextButton(
                        onClick = { viewModel.clearAllHistoryFilters() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("reset_history_filters_inline_button")
                    ) {
                        Text(strings.resetFiltersBtn, style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (!showCloudSource && historyItems.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.testTag("clear_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = strings.clearLocalTitle,
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                } else if (showCloudSource && viewModel.isSignedIn) {
                    val cloudList = (cloudHistoryState as? UiState.Success)?.data.orEmpty()
                    if (cloudList.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearCloudConfirm = true },
                            modifier = Modifier.testTag("clear_cloud_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = strings.clearCloudTitle,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // --- 2.5 COLLAPSIBLE DATE & CODE TYPE FILTER PANEL ---
        AnimatedVisibility(
            visible = showAdvancedFilters,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    // Date Filter Row
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            Text(
                                text = strings.dateFilterLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                        }
                        item {
                            FilterChip(
                                selected = dateFilter == HistoryDateFilter.ALL,
                                onClick = { viewModel.setDateFilterPreset(HistoryDateFilter.ALL) },
                                label = { Text(strings.dateAny) },
                                modifier = Modifier.testTag("date_filter_chip_all")
                            )
                        }
                        item {
                            FilterChip(
                                selected = dateFilter == HistoryDateFilter.TODAY,
                                onClick = { viewModel.setDateFilterPreset(HistoryDateFilter.TODAY) },
                                label = { Text(strings.dateToday) },
                                modifier = Modifier.testTag("date_filter_chip_today")
                            )
                        }
                        item {
                            FilterChip(
                                selected = dateFilter == HistoryDateFilter.LAST_7_DAYS,
                                onClick = { viewModel.setDateFilterPreset(HistoryDateFilter.LAST_7_DAYS) },
                                label = { Text(strings.dateLast7Days) },
                                modifier = Modifier.testTag("date_filter_chip_7d")
                            )
                        }
                        item {
                            FilterChip(
                                selected = dateFilter == HistoryDateFilter.LAST_30_DAYS,
                                onClick = { viewModel.setDateFilterPreset(HistoryDateFilter.LAST_30_DAYS) },
                                label = { Text(strings.dateLast30Days) },
                                modifier = Modifier.testTag("date_filter_chip_30d")
                            )
                        }
                        item {
                            val customLabel = if (dateFilter == HistoryDateFilter.CUSTOM_DATE && customDateMillis != null) {
                                formatUtcPickerDate(customDateMillis!!)
                            } else {
                                strings.datePickCustom
                            }
                            FilterChip(
                                selected = dateFilter == HistoryDateFilter.CUSTOM_DATE,
                                onClick = { showDatePickerDialog = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(customLabel) },
                                modifier = Modifier.testTag("date_filter_chip_custom")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Code Type Filter Row
                    val codeTypeFilters = listOf(
                        CodeTypeFilterOption("ALL", strings.allTypes, Icons.Default.Apps),
                        CodeTypeFilterOption("BARCODE", strings.typeBarcode, Icons.Default.ViewWeek),
                        CodeTypeFilterOption("URL", strings.typeUrl, Icons.Default.Link),
                        CodeTypeFilterOption("TEXT", strings.typeText, Icons.AutoMirrored.Filled.Notes),
                        CodeTypeFilterOption("WIFI", strings.typeWifi, Icons.Default.Wifi),
                        CodeTypeFilterOption("CONTACT", strings.typeContact, Icons.Default.Person),
                        CodeTypeFilterOption("PHONE", strings.typePhone, Icons.Default.Phone),
                        CodeTypeFilterOption("EMAIL", strings.typeEmail, Icons.Default.Email),
                        CodeTypeFilterOption("SMS", strings.typeSms, Icons.Default.Sms),
                        CodeTypeFilterOption("BATCH", strings.badgeBatch, Icons.Default.CollectionsBookmark)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            Text(
                                text = strings.codeTypeFilterLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                        }
                        items(codeTypeFilters) { opt ->
                            FilterChip(
                                selected = codeTypeFilter == opt.code,
                                onClick = { viewModel.codeTypeFilter.value = opt.code },
                                leadingIcon = {
                                    Icon(
                                        imageVector = opt.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(opt.label) },
                                modifier = Modifier.testTag("type_filter_chip_${opt.code.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // --- 3. HISTORY LIST ---
        if (showCloudSource) {
            if (!viewModel.isSignedIn) {
                SignInRequiredGate(
                    icon = Icons.Default.CloudSync,
                    title = strings.unlockCloudHistoryTitle,
                    description = strings.unlockCloudHistoryDesc,
                    modifier = Modifier.weight(1f)
                )
            } else {
                val cloudCount = (cloudHistoryState as? UiState.Success)?.data?.size ?: 0
                val isSyncing = cloudSyncStatus is CloudSyncStatus.Syncing

                // Multi-Device Cloud Sync Status Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isSyncing) Icons.Default.CloudSync else Icons.Default.CloudDone,
                            contentDescription = strings.syncStatusActive,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSyncing) strings.syncingText else strings.syncStatusActive,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            val subtitleText = buildString {
                                append("$cloudCount ${strings.syncedAcrossDevicesSuffix}")
                                if (unsyncedCount > 0) {
                                    append(" • $unsyncedCount ${strings.localPendingSuffix}")
                                }
                            }
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                if (unsyncedCount == 0) {
                                    Toast.makeText(context, strings.allSyncedText, Toast.LENGTH_SHORT).show()
                                }
                                viewModel.syncLocalHistoryToCloud(silent = false)
                            },
                            enabled = !isSyncing,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("sync_now_button")
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(strings.syncNowBtn, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                when (val state = cloudHistoryState) {
                    is UiState.Loading -> {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    is UiState.Error -> {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                text = state.message,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }
                    is UiState.Success -> {
                        val cloudItems = state.data
                        if (cloudItems.isEmpty()) {
                            EmptyHistoryState(
                                hasActiveFilters = hasAnyFilter,
                                onClearFilters = { viewModel.clearAllHistoryFilters() },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            ) {
                                items(items = cloudItems, key = { it.id }) { item ->
                                    val display = item.toDisplay()
                                    HistoryItemCard(
                                        display = display,
                                        isCloud = true,
                                        isSyncedToCloud = true,
                                        onClick = { selectedItemForDetail = display },
                                        onDelete = { viewModel.deleteCloudHistoryItem(item.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (historyItems.isEmpty()) {
                EmptyHistoryState(
                    hasActiveFilters = hasAnyFilter,
                    onClearFilters = { viewModel.clearAllHistoryFilters() },
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(
                        items = historyItems,
                        key = { it.id }
                    ) { item ->
                        val display = item.toDisplay()
                        HistoryItemCard(
                            display = display,
                            isCloud = false,
                            isSyncedToCloud = item.syncedToCloud,
                            onClick = { selectedItemForDetail = display },
                            onDelete = { viewModel.deleteHistoryItem(item.id) }
                        )
                    }
                }
            }
        }
    }

    // --- CUSTOM DATE PICKER DIALOG ---
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = customDateMillis ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selected ->
                            viewModel.setCustomDateFilter(selected)
                        }
                        showDatePickerDialog = false
                    },
                    modifier = Modifier.testTag("confirm_date_picker_button")
                ) {
                    Text(strings.ok)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text(strings.cancel)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // --- CLEAR ALL LOCAL CONFIRMATION DIALOG ---
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        viewModel.clearAllHistory()
                        showClearConfirm = false
                        Toast.makeText(context, strings.localClearedToast, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("confirm_clear_button")
                ) {
                    Text(strings.yesClear)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(strings.cancel)
                }
            },
            title = { Text(strings.clearLocalTitle) },
            text = { Text(strings.clearLocalDesc) }
        )
    }

    // --- CLEAR ALL CLOUD CONFIRMATION DIALOG ---
    if (showClearCloudConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCloudConfirm = false },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        viewModel.clearCloudHistory()
                        showClearCloudConfirm = false
                        Toast.makeText(context, strings.cloudClearedToast, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("confirm_clear_cloud_button")
                ) {
                    Text(strings.yesClear)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCloudConfirm = false }) {
                    Text(strings.cancel)
                }
            },
            title = { Text(strings.clearCloudTitle) },
            text = { Text(strings.clearCloudDesc) }
        )
    }

    // --- ITEM DETAILS QUICK VIEW DIALOG ---
    val detailItem = selectedItemForDetail
    if (detailItem != null) {
        val isBatch = BatchCollectionCodec.isBatch(detailItem.type, detailItem.content)
        if (isBatch) {
            val batchItems = remember(detailItem.content) { BatchCollectionCodec.decode(detailItem.content) }
            BatchCollectionDetailDialog(
                detailItem = detailItem,
                batchItems = batchItems,
                onDismiss = { selectedItemForDetail = null },
                onSaveToLocal = if (detailItem.rawCloud != null) {
                    {
                        viewModel.saveCloudItemToLocal(detailItem.rawCloud)
                        Toast.makeText(context, strings.savedLocallyToast, Toast.LENGTH_SHORT).show()
                    }
                } else null,
                onCopyAll = {
                    val text = BatchCollectionCodec.formatShareText(detailItem.title, batchItems)
                    copyHistoryText(context, text, strings.copiedToast)
                },
                onShareAll = {
                    val text = BatchCollectionCodec.formatShareText(detailItem.title, batchItems)
                    shareHistoryText(context, text, strings.shareQrTitle)
                },
                onDeleteCollection = {
                    if (detailItem.cloudId != null) {
                        viewModel.deleteCloudHistoryItem(detailItem.cloudId)
                    } else if (detailItem.localId != null) {
                        viewModel.deleteHistoryItem(detailItem.localId)
                    }
                    selectedItemForDetail = null
                },
                onCopyItem = { raw -> copyHistoryText(context, raw, strings.copiedToast) },
                onOpenItem = { parsed ->
                    if (parsed.type == QRType.LOCATION) {
                        val lat = parsed.extraData["lat"]?.toDoubleOrNull()
                        val lng = parsed.extraData["lng"]?.toDoubleOrNull()
                        val label = parsed.extraData["label"].orEmpty()
                        if (lat != null && lng != null) {
                            selectedItemForDetail = null
                            onOpenMap(MapLaunchTarget(lat, lng, label))
                        } else {
                            handleIntentAction(context, parsed)
                        }
                    } else {
                        handleIntentAction(context, parsed)
                    }
                },
                onCreateQr = { raw ->
                    viewModel.openGeneratorWithContent(raw)
                    selectedItemForDetail = null
                }
            )
        } else {
            val isBarcodeEntry = detailItem.type.equals("BARCODE", ignoreCase = true)
            val parsed = if (isBarcodeEntry) {
                val matchedFormat = com.example.util.BarcodeFormatOption.entries.firstOrNull { opt ->
                    detailItem.title.startsWith(opt.label, ignoreCase = true)
                }?.format ?: com.google.zxing.BarcodeFormat.CODE_128
                QRUtils.parseScannedCode(detailItem.content, matchedFormat)
            } else {
                QRUtils.parseQRContent(detailItem.content)
            }
            AlertDialog(
                onDismissRequest = { selectedItemForDetail = null },
                confirmButton = {
                    Button(
                        onClick = {
                            if (parsed.type == QRType.LOCATION) {
                                val lat = parsed.extraData["lat"]?.toDoubleOrNull()
                                val lng = parsed.extraData["lng"]?.toDoubleOrNull()
                                val label = parsed.extraData["label"].orEmpty()
                                selectedItemForDetail = null
                                if (lat != null && lng != null) {
                                    onOpenMap(MapLaunchTarget(lat, lng, label))
                                } else {
                                    handleIntentAction(context, parsed)
                                }
                            } else {
                                handleIntentAction(context, parsed)
                                selectedItemForDetail = null
                            }
                        }
                    ) {
                        val actionLabel = when (parsed.type) {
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
                        Text(actionLabel)
                    }
                },
                dismissButton = {
                    Row {
                        if (detailItem.rawCloud != null) {
                            IconButton(onClick = {
                                viewModel.saveCloudItemToLocal(detailItem.rawCloud)
                                Toast.makeText(context, strings.savedLocallyToast, Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.Download, contentDescription = strings.saveToLocalDesc)
                            }
                        }
                        IconButton(onClick = {
                            viewModel.openGeneratorWithContent(
                                content = detailItem.content,
                                barcodeFormatName = if (isBarcodeEntry) parsed.extraData["format"] else null
                            )
                            selectedItemForDetail = null
                        }) {
                            Icon(
                                imageVector = if (isBarcodeEntry) Icons.Default.ViewWeek else Icons.Default.QrCode,
                                contentDescription = strings.makeQrBtn
                            )
                        }
                        IconButton(onClick = { shareHistoryText(context, detailItem.content, strings.shareQrTitle) }) {
                            Icon(Icons.Default.Share, contentDescription = strings.share)
                        }
                        IconButton(onClick = { copyHistoryText(context, detailItem.content, strings.copiedToast) }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = strings.copy)
                        }
                        IconButton(onClick = {
                            if (detailItem.cloudId != null) {
                                viewModel.deleteCloudHistoryItem(detailItem.cloudId)
                            } else if (detailItem.localId != null) {
                                viewModel.deleteHistoryItem(detailItem.localId)
                            }
                            selectedItemForDetail = null
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = strings.deleteDesc, tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val typeIcon = when (parsed.type) {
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
                        Icon(typeIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(detailItem.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                text = {
                    Column {
                        Text(
                            text = "${strings.typePrefix} ${if (detailItem.isGenerated) strings.badgeGenerated else strings.badgeScanned}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${strings.datePrefix} ${formatDate(detailItem.timestampMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = parsed.displayBody,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun BatchCollectionDetailDialog(
    detailItem: HistoryEntryDisplay,
    batchItems: List<BatchScannedItem>,
    onDismiss: () -> Unit,
    onSaveToLocal: (() -> Unit)?,
    onCopyAll: () -> Unit,
    onShareAll: () -> Unit,
    onDeleteCollection: () -> Unit,
    onCopyItem: (String) -> Unit,
    onOpenItem: (com.example.util.ParsedQR) -> Unit,
    onCreateQr: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CollectionsBookmark,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(detailItem.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${batchItems.size} ${strings.batchItemsSuffix} • ${formatDate(detailItem.timestampMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
            ) {
                items(items = batchItems, key = { it.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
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
                                        QRType.TEXT -> Icons.AutoMirrored.Filled.Notes
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = item.parsed.displayTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.parsed.displayBody,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { onCopyItem(item.rawContent) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(strings.copy, style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(
                                    onClick = { onCreateQr(item.rawContent) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(strings.makeQrBtn, style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(
                                    onClick = { onOpenItem(item.parsed) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = when (item.parsed.type) {
                                            QRType.URL -> strings.actionOpenSite
                                            QRType.PHONE -> strings.actionCall
                                            QRType.WIFI -> strings.actionAddWifi
                                            QRType.CONTACT -> strings.actionSaveContact
                                            QRType.SMS -> strings.actionSendSms
                                            QRType.EMAIL -> strings.actionSendEmail
                                            QRType.LOCATION -> strings.actionOpenMap
                                            QRType.BARCODE -> strings.actionLookupProduct
                                            QRType.TEXT -> strings.actionWebSearch
                                        },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onCopyAll) {
                    Text(strings.copyAllBtn)
                }
                Button(onClick = onShareAll) {
                    Text(strings.shareAllBtn)
                }
            }
        },
        dismissButton = {
            Row {
                if (onSaveToLocal != null) {
                    IconButton(onClick = onSaveToLocal) {
                        Icon(Icons.Default.Download, contentDescription = strings.saveToLocalDesc)
                    }
                }
                IconButton(onClick = onDeleteCollection) {
                    Icon(Icons.Default.Delete, contentDescription = strings.deleteDesc, tint = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) {
                    Text(strings.close)
                }
            }
        }
    )
}

@Composable
private fun EmptyHistoryState(
    hasActiveFilters: Boolean,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = if (!hasActiveFilters) Icons.Default.History else Icons.Default.SearchOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(72.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (!hasActiveFilters) strings.noHistoryFound else strings.noMatchingResults,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (!hasActiveFilters) strings.emptyHistoryHint else strings.tryAnotherQuery,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
        if (hasActiveFilters) {
            Spacer(modifier = Modifier.height(14.dp))
            FilledTonalButton(
                onClick = onClearFilters,
                modifier = Modifier.testTag("reset_history_filters_button")
            ) {
                Icon(Icons.Default.FilterAltOff, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.resetFiltersBtn)
            }
        }
    }
}

private data class HistoryEntryDisplay(
    val key: String,
    val localId: Long? = null,
    val cloudId: String? = null,
    val title: String,
    val content: String,
    val type: String,
    val isGenerated: Boolean,
    val timestampMillis: Long,
    val rawCloud: CloudQRHistory? = null
)

private fun QRHistory.toDisplay() = HistoryEntryDisplay(
    key = "local_$id",
    localId = id,
    title = title,
    content = content,
    type = type,
    isGenerated = isGenerated,
    timestampMillis = timestamp
)

private fun CloudQRHistory.toDisplay() = HistoryEntryDisplay(
    key = "cloud_$id",
    cloudId = id,
    title = title,
    content = content,
    type = type,
    isGenerated = generated,
    timestampMillis = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
    rawCloud = this
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryItemCard(
    display: HistoryEntryDisplay,
    isCloud: Boolean,
    isSyncedToCloud: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    val dateString = formatDate(display.timestampMillis)
    val isBatch = BatchCollectionCodec.isBatch(display.type, display.content)
    val isBarcode = display.type.equals("BARCODE", ignoreCase = true)
    val batchItems = remember(display.content, isBatch) {
        if (isBatch) BatchCollectionCodec.decode(display.content) else emptyList()
    }
    val parsed = remember(display.content, isBatch, isBarcode) {
        if (isBatch || isBarcode) null else QRUtils.parseQRContent(display.content)
    }

    val icon = when {
        isBatch -> Icons.Default.CollectionsBookmark
        isBarcode -> Icons.Default.ViewWeek
        else -> when (parsed?.type ?: QRType.TEXT) {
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
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onDelete
            )
            .testTag("history_item_${display.key}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        color = when {
                            isBatch -> MaterialTheme.colorScheme.tertiaryContainer
                            display.isGenerated -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.secondaryContainer
                        },
                        shape = RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = when {
                        isBatch -> MaterialTheme.colorScheme.tertiary
                        display.isGenerated -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.secondary
                    },
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = display.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (isCloud || isSyncedToCloud) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = strings.syncedBadgeDesc,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(15.dp)
                                .padding(end = 4.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = strings.pendingSyncBadgeDesc,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .size(15.dp)
                                .padding(end = 4.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .background(
                                color = when {
                                    isBatch -> MaterialTheme.colorScheme.tertiaryContainer
                                    display.isGenerated -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.secondaryContainer
                                },
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = when {
                                isBatch -> "${strings.badgeBatch} • ${batchItems.size}"
                                display.isGenerated -> strings.badgeGenerated
                                else -> strings.badgeScanned
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isBatch -> MaterialTheme.colorScheme.onTertiaryContainer
                                display.isGenerated -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isBatch) BatchCollectionCodec.summarizePreview(display.content) else display.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = dateString,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_item_button_${display.key}")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = strings.deleteDesc,
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

data class FilterChipData(val code: String, val label: String)

private data class CodeTypeFilterOption(
    val code: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private fun formatDate(timestamp: Long): String {
    val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

private fun formatUtcPickerDate(utcMillis: Long): String {
    val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(Date(utcMillis))
}

private fun copyHistoryText(context: Context, text: String, toastMessage: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("QR History Content", text)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
}

private fun shareHistoryText(context: Context, text: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, title))
}

private fun handleIntentAction(context: Context, parsed: com.example.util.ParsedQR) {
    try {
        when (parsed.type) {
            QRType.URL -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(parsed.rawContent)))
            QRType.PHONE -> {
                val phone = parsed.extraData["phone"] ?: parsed.rawContent
                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
            }
            QRType.SMS -> {
                val phone = parsed.extraData["phone"] ?: ""
                val msg = parsed.extraData["message"] ?: ""
                context.startActivity(
                    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                        putExtra("sms_body", msg)
                    }
                )
            }
            QRType.EMAIL -> {
                val email = parsed.extraData["email"] ?: ""
                val subject = parsed.extraData["subject"] ?: ""
                val body = parsed.extraData["body"] ?: ""
                context.startActivity(
                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")).apply {
                        putExtra(Intent.EXTRA_SUBJECT, subject)
                        putExtra(Intent.EXTRA_TEXT, body)
                    }
                )
            }
            QRType.CONTACT -> {
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    this.type = android.provider.ContactsContract.RawContacts.CONTENT_TYPE
                    putExtra(android.provider.ContactsContract.Intents.Insert.NAME, parsed.extraData["name"] ?: "")
                    putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, parsed.extraData["phone"] ?: "")
                    putExtra(android.provider.ContactsContract.Intents.Insert.EMAIL, parsed.extraData["email"] ?: "")
                    putExtra(android.provider.ContactsContract.Intents.Insert.COMPANY, parsed.extraData["org"] ?: "")
                }
                context.startActivity(intent)
            }
            QRType.WIFI -> {
                val ssid = parsed.extraData["ssid"] ?: ""
                val pass = parsed.extraData["password"] ?: ""
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Wifi Password", pass))
                Toast.makeText(context, "Password copied: $ssid", Toast.LENGTH_LONG).show()
                context.startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS))
            }
            QRType.LOCATION -> {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(parsed.rawContent)))
            }
            QRType.TEXT, QRType.BARCODE -> {
                val url = "https://www.google.com/search?q=${java.net.URLEncoder.encode(parsed.rawContent, "UTF-8")}"
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Unable to open: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}
