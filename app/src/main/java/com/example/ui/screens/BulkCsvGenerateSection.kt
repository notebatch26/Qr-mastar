package com.example.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.ui.BulkQrItem
import com.example.ui.MainViewModel
import com.example.util.HapticFeedbackManager
import com.example.util.LocalAppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@Composable
fun BulkCsvInputSection(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val bulkState by viewModel.bulkCsvState.collectAsState()

    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.loadCsvFromUri(
                uri = uri,
                onLoaded = { fileName, count ->
                    Toast.makeText(
                        context,
                        "${strings.bulkFileLoadedToast} $fileName ($count)",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onError = {
                    Toast.makeText(context, strings.bulkCsvLoadErrorToast, Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.TableChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.bulkCsvHeaderTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.bulkCsvSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (bulkState.rawCsvText.isNotBlank()) {
                    IconButton(
                        onClick = { viewModel.clearBulkCsv() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("bulk_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = strings.bulkClearBtn,
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Upload CSV + Sample CSV buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        csvPickerLauncher.launch(
                            arrayOf("*/*")
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("bulk_upload_csv_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.bulkUploadCsvBtn, maxLines = 1)
                }

                FilledTonalButton(
                    onClick = { viewModel.loadSampleCsv() },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("bulk_sample_csv_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.bulkLoadSampleBtn, maxLines = 1)
                }
            }

            bulkState.fileName?.let { fileName ->
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${bulkState.parsedEntries.size}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = bulkState.rawCsvText,
                onValueChange = { viewModel.updateBulkCsvText(it) },
                label = { Text(strings.bulkPasteCsvLabel) },
                placeholder = { Text(strings.bulkPasteCsvHint) },
                minLines = 4,
                maxLines = 7,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bulk_csv_text_input")
            )

            // Column Mapping & Header Controls
            AnimatedVisibility(visible = bulkState.table.columnCount > 0) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.bulkHasHeaderLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Switch(
                            checked = bulkState.hasHeader,
                            onCheckedChange = { viewModel.setBulkHeaderEnabled(it) },
                            modifier = Modifier.testTag("bulk_has_header_switch")
                        )
                    }

                    if (bulkState.table.columnCount > 1) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.bulkContentColLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(bulkState.table.headers) { index, header ->
                                FilterChip(
                                    selected = bulkState.contentColumnIndex == index,
                                    onClick = { viewModel.setBulkContentColumn(index) },
                                    label = { Text(header, maxLines = 1) },
                                    modifier = Modifier.testTag("bulk_content_col_$index")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.bulkLabelColLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                FilterChip(
                                    selected = bulkState.labelColumnIndex == null,
                                    onClick = { viewModel.setBulkLabelColumn(null) },
                                    label = { Text(strings.bulkNoLabelCol) },
                                    modifier = Modifier.testTag("bulk_label_col_none")
                                )
                            }
                            itemsIndexed(bulkState.table.headers) { index, header ->
                                if (index != bulkState.contentColumnIndex) {
                                    FilterChip(
                                        selected = bulkState.labelColumnIndex == index,
                                        onClick = { viewModel.setBulkLabelColumn(index) },
                                        label = { Text(header, maxLines = 1) },
                                        modifier = Modifier.testTag("bulk_label_col_$index")
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = bulkState.collectionTitle,
                        onValueChange = { viewModel.updateBulkCollectionTitle(it) },
                        label = { Text(strings.bulkCollectionTitleLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bulk_collection_title_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Checklist,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${strings.bulkRowsDetectedPrefix} ${bulkState.parsedEntries.size} ${strings.bulkRowsDetectedSuffix}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BulkCsvResultsSection(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val bulkState by viewModel.bulkCsvState.collectAsState()

    var isSavingGallery by remember { mutableStateOf(false) }
    var isSharingZip by remember { mutableStateOf(false) }
    var previewItem by remember { mutableStateOf<BulkQrItem?>(null) }
    var wasGeneratingBulk by remember { mutableStateOf(false) }

    LaunchedEffect(bulkState.isGenerating, bulkState.generatedItems.size) {
        if (wasGeneratingBulk && !bulkState.isGenerating && bulkState.generatedItems.any { it.bitmap != null }) {
            HapticFeedbackManager.triggerBulkGenerationComplete(context)
        }
        wasGeneratingBulk = bulkState.isGenerating
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Primary Generate Bulk QR Button
        Button(
            onClick = {
                if (bulkState.parsedEntries.isEmpty()) {
                    Toast.makeText(context, strings.bulkEmptyCsvToast, Toast.LENGTH_SHORT).show()
                } else {
                    viewModel.generateBulkQrCodes()
                }
            },
            enabled = !bulkState.isGenerating,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("bulk_generate_all_button")
        ) {
            if (bulkState.isGenerating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("${strings.bulkGeneratingProgress} (${bulkState.progressDone}/${bulkState.progressTotal})")
            } else {
                Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                val label = if (bulkState.parsedEntries.isNotEmpty()) {
                    "${strings.bulkGenerateAllBtn} (${bulkState.parsedEntries.size})"
                } else {
                    strings.bulkGenerateAllBtn
                }
                Text(label, fontWeight = FontWeight.Bold)
            }
        }

        if (bulkState.isGenerating && bulkState.progressTotal > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (bulkState.progressDone.toFloat() / bulkState.progressTotal).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
        }

        if (bulkState.generatedItems.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))

            // Batch Results Header + Bulk Actions Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "${bulkState.generatedItems.count { it.bitmap != null }} ${strings.bulkGeneratedCountSuffix}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = strings.bulkTapToPreviewHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
                    )

                    // Action Buttons Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!isSavingGallery) {
                                    isSavingGallery = true
                                    scope.launch {
                                        val savedCount = saveAllBulkBitmapsToGallery(context, bulkState.generatedItems)
                                        isSavingGallery = false
                                        if (savedCount > 0) {
                                            Toast.makeText(
                                                context,
                                                "${strings.bulkSavedGalleryPrefix} $savedCount",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            Toast.makeText(context, strings.saveErrorToast, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            enabled = !isSavingGallery && !bulkState.isGenerating,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("bulk_save_all_gallery_button")
                        ) {
                            if (isSavingGallery) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.bulkSaveAllGalleryBtn, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                viewModel.saveBulkGeneratedToHistory()
                                Toast.makeText(context, strings.bulkSavedHistoryToast, Toast.LENGTH_SHORT).show()
                            },
                            enabled = !bulkState.isGenerating,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("bulk_save_history_button")
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.bulkSaveAllHistoryBtn, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }

                        OutlinedButton(
                            onClick = {
                                if (!isSharingZip) {
                                    isSharingZip = true
                                    scope.launch {
                                        val ok = shareBulkAsZip(
                                            context = context,
                                            items = bulkState.generatedItems,
                                            collectionTitle = bulkState.collectionTitle,
                                            chooserTitle = strings.shareQrTitle
                                        )
                                        isSharingZip = false
                                        if (!ok) {
                                            Toast.makeText(context, strings.saveErrorToast, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            enabled = !isSharingZip && !bulkState.isGenerating,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("bulk_share_zip_button")
                        ) {
                            if (isSharingZip) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.bulkShareZipBtn, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Adaptive Multi-Column Grid inside parent scroll
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val columns = if (maxWidth >= 600.dp) 3 else 2
                        val rows = bulkState.generatedItems.chunked(columns)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            rows.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        BulkQrGridCard(
                                            item = item,
                                            onClick = { previewItem = item },
                                            onSaveOne = {
                                                item.bitmap?.let { bmp ->
                                                    val uri = saveBulkSingleBitmap(context, bmp, "${item.index}_${item.label}")
                                                    Toast.makeText(
                                                        context,
                                                        if (uri != null) strings.savedToGalleryToast else strings.saveErrorToast,
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            onShareOne = {
                                                item.bitmap?.let { bmp ->
                                                    shareBulkSingleBitmap(context, bmp, strings.shareQrTitle)
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(columns - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (!bulkState.isGenerating) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.QrCode2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(72.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = strings.bulkCsvSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    // Tap-to-Enlarge Preview Dialog
    val activePreview = previewItem
    if (activePreview != null) {
        BulkQrPreviewDialog(
            item = activePreview,
            onDismiss = { previewItem = null },
            onSave = {
                activePreview.bitmap?.let { bmp ->
                    val uri = saveBulkSingleBitmap(context, bmp, "${activePreview.index}_${activePreview.label}")
                    Toast.makeText(
                        context,
                        if (uri != null) strings.savedToGalleryToast else strings.saveErrorToast,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onShare = {
                activePreview.bitmap?.let { bmp ->
                    shareBulkSingleBitmap(context, bmp, strings.shareQrTitle)
                }
            }
        )
    }
}

@Composable
private fun BulkQrGridCard(
    item: BulkQrItem,
    onClick: () -> Unit,
    onSaveOne: () -> Unit,
    onShareOne: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("bulk_qr_card_${item.index}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(Color.White, RoundedCornerShape(12.dp))
                    .border(1.dp, Color.Gray.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (item.bitmap != null) {
                    Image(
                        bitmap = item.bitmap.asImageBitmap(),
                        contentDescription = "QR ${item.index}: ${item.label}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.BrokenImage,
                        contentDescription = item.error ?: "Error",
                        tint = MaterialTheme.colorScheme.error
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = "#${item.index}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = item.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = item.content,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(
                    onClick = onSaveOne,
                    enabled = item.bitmap != null,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = strings.bulkDownloadOneDesc,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onShareOne,
                    enabled = item.bitmap != null,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = strings.bulkShareOneDesc,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}

@Composable
private fun BulkQrPreviewDialog(
    item: BulkQrItem,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "#${item.index} • ${item.label}",
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                item.bitmap?.let { bmp ->
                    Box(
                        modifier = Modifier
                            .size(230.dp)
                            .background(Color.White, RoundedCornerShape(16.dp))
                            .border(1.dp, Color.Gray.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "QR ${item.label}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = item.content,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.shareBtn)
                }
                Button(onClick = onSave) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.saveToGalleryBtn)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.close)
            }
        }
    )
}

private fun sanitizeFileNamePart(raw: String): String {
    val sanitized = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        .replace(Regex("_+"), "_")
        .trim('_')
    return sanitized.ifEmpty { "qr" }.take(36)
}

private fun saveBulkSingleBitmap(context: Context, bitmap: Bitmap, title: String): Uri? {
    val filename = "QR_${sanitizeFileNamePart(title)}_${System.currentTimeMillis()}.png"
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
        put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/QR_Code_Hub")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
    }
    val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    return try {
        resolver.openOutputStream(imageUri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(imageUri, values, null, null)
        }
        imageUri
    } catch (_: Exception) {
        resolver.delete(imageUri, null, null)
        null
    }
}

private suspend fun saveAllBulkBitmapsToGallery(context: Context, items: List<BulkQrItem>): Int {
    return withContext(Dispatchers.IO) {
        var saved = 0
        val stamp = System.currentTimeMillis()
        items.forEach { item ->
            val bmp = item.bitmap ?: return@forEach
            val idxStr = item.index.toString().padStart(3, '0')
            val labelPart = sanitizeFileNamePart(item.label)
            val filename = "QR_Bulk_${idxStr}_${labelPart}_$stamp.png"
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/QR_Code_Hub")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        values.clear()
                        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    }
                    saved++
                } catch (_: Exception) {
                    resolver.delete(uri, null, null)
                }
            }
        }
        saved
    }
}

private fun shareBulkSingleBitmap(context: Context, bitmap: Bitmap, chooserTitle: String) {
    try {
        val cachePath = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File(cachePath, "shared_bulk_qr_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        val uri = FileProvider.getUriForFile(context, "com.aistudio.qrscanner.qrhub.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setDataAndType(uri, "image/png")
            putExtra(Intent.EXTRA_STREAM, uri)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    } catch (e: Exception) {
        Toast.makeText(context, "Share failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}

private suspend fun shareBulkAsZip(
    context: Context,
    items: List<BulkQrItem>,
    collectionTitle: String,
    chooserTitle: String
): Boolean {
    val validItems = items.filter { it.bitmap != null }
    if (validItems.isEmpty()) return false

    val zipUri = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val baseName = sanitizeFileNamePart(collectionTitle.ifBlank { "qr_bulk" })
            val zipFile = File(exportDir, "${baseName}_${System.currentTimeMillis()}.zip")
            val buffer = ByteArrayOutputStream()
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                validItems.forEach { item ->
                    val bmp = item.bitmap ?: return@forEach
                    val idxStr = item.index.toString().padStart(3, '0')
                    val entryName = "${idxStr}_${sanitizeFileNamePart(item.label)}.png"
                    buffer.reset()
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, buffer)
                    zos.putNextEntry(ZipEntry(entryName))
                    zos.write(buffer.toByteArray())
                    zos.closeEntry()
                }
            }
            FileProvider.getUriForFile(context, "com.aistudio.qrscanner.qrhub.fileprovider", zipFile)
        }.getOrNull()
    } ?: return false

    return try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, zipUri)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
        true
    } catch (_: Exception) {
        false
    }
}
