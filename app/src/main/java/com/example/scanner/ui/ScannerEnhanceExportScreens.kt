package com.example.scanner.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.OcrLanguage
import com.example.model.PdfPageSize
import com.example.scanner.model.ExportedScanResult
import com.example.scanner.model.ScanExportFormat
import com.example.scanner.model.ScanFilterType
import com.example.scanner.model.ScannedPage
import com.example.scanner.model.ScannerStep
import com.example.scanner.viewmodel.ScannerUiState
import com.example.scanner.viewmodel.ScannerViewModel
import com.example.service.FileHelperService
import com.example.ui.responsive.ResponsiveLayoutRules
import com.example.ui.theme.BurntOrange
import com.example.watermark.PaperlyWatermarkPreviewOverlay
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerEnhanceStepScreen(
    uiState: ScannerUiState,
    scannerVm: ScannerViewModel,
    onAddMorePages: () -> Unit,
    onBack: () -> Unit
) {
    val activePage = uiState.pages.getOrNull(uiState.selectedPageIndex)
    var showAdjustments by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val typeSuffix = activePage?.detectedObjectType
                        ?.takeIf { it != com.example.scanner.model.ScanObjectType.UNKNOWN }
                        ?.let { " • ${it.label}" }
                        .orEmpty()
                    Text(
                        text = if (uiState.pages.isEmpty()) "Enhance"
                        else "Page ${uiState.selectedPageIndex + 1} of ${uiState.pages.size}$typeSuffix",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = { scannerVm.navigateToStep(ScannerStep.EXPORT) },
                        enabled = uiState.pages.isNotEmpty(),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("enhance_export_button")
                    ) {
                        Text("Export", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            if (uiState.isApplyingFilter) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Before / After Interactive Comparison Preview
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                BeforeAfterComparisonView(
                    before = uiState.enhanceBeforeBitmap,
                    after = uiState.enhanceAfterBitmap,
                    showWatermarkPreview = uiState.exportOptions.applyWatermark
                )
            }

            // Quick Page Actions Row (Re-crop, Rotate, Move Left/Right, Delete)
            if (activePage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = { scannerVm.openCropReviewForExistingPage(uiState.selectedPageIndex) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Crop, contentDescription = "Re-crop page")
                        }
                        IconButton(
                            onClick = { scannerVm.rotateSelectedPage90Cw() },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 90°")
                        }
                        IconButton(
                            onClick = { showAdjustments = !showAdjustments },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.Tune,
                                contentDescription = "Manual adjustments",
                                tint = if (showAdjustments) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (uiState.pages.size > 1) {
                            IconButton(
                                onClick = { scannerVm.movePage(uiState.selectedPageIndex, uiState.selectedPageIndex - 1) },
                                enabled = uiState.selectedPageIndex > 0,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.ArrowBackIosNew, contentDescription = "Move page earlier", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { scannerVm.movePage(uiState.selectedPageIndex, uiState.selectedPageIndex + 1) },
                                enabled = uiState.selectedPageIndex < uiState.pages.lastIndex,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move page later", modifier = Modifier.size(16.dp))
                            }
                        }
                        IconButton(
                            onClick = { scannerVm.deletePage(uiState.selectedPageIndex) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete page", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Filter Preset Strip
            if (activePage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScanFilterType.entries.forEach { preset ->
                        FilterChip(
                            selected = activePage.filterParams.filterType == preset,
                            onClick = {
                                scannerVm.updateFilterParams { it.copy(filterType = preset) }
                            },
                            label = { Text(preset.label) }
                        )
                    }
                }
            }

            // Optional Manual Sliders Panel
            AnimatedVisibility(visible = showAdjustments && activePage != null) {
                val p = activePage!!.filterParams
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SliderRow("Brightness", p.brightness, -0.4f..0.4f) { v ->
                            scannerVm.updateFilterParams { it.copy(brightness = v) }
                        }
                        SliderRow("Contrast", p.contrast, 0.6f..1.8f) { v ->
                            scannerVm.updateFilterParams { it.copy(contrast = v) }
                        }
                        SliderRow("Sharpness", p.sharpness, 0f..1f) { v ->
                            scannerVm.updateFilterParams { it.copy(sharpness = v) }
                        }
                        SliderRow("Shadow Removal", p.shadowRemoval, 0f..1f) { v ->
                            scannerVm.updateFilterParams { it.copy(shadowRemoval = v) }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Denoise", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.width(8.dp))
                                Switch(
                                    checked = p.denoise,
                                    onCheckedChange = { v -> scannerVm.updateFilterParams { it.copy(denoise = v) } }
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Auto De-skew", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.width(8.dp))
                                Switch(
                                    checked = p.deskew,
                                    onCheckedChange = { v -> scannerVm.updateFilterParams { it.copy(deskew = v) } }
                                )
                            }
                        }
                        if (uiState.pages.size > 1) {
                            OutlinedButton(
                                onClick = { scannerVm.applyCurrentFilterToAllPages() },
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Apply Filter to All ${uiState.pages.size} Pages")
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Multi-page Bottom Thumbnail Strip + Add Page + Done/Export
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onAddMorePages,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("enhance_add_page_button")
                ) {
                    Icon(Icons.Default.AddAPhoto, contentDescription = "Add page", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", maxLines = 1, softWrap = false)
                }

                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(uiState.pages, key = { _, p -> p.id }) { idx, page ->
                        PageStripThumb(
                            index = idx,
                            page = page,
                            selected = idx == uiState.selectedPageIndex,
                            onClick = { scannerVm.selectPage(idx) }
                        )
                    }
                }

                Button(
                    onClick = { scannerVm.navigateToStep(ScannerStep.EXPORT) },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Done", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun BeforeAfterComparisonView(
    before: Bitmap?,
    after: Bitmap?,
    showWatermarkPreview: Boolean
) {
    var splitFraction by remember { mutableFloatStateOf(0.28f) }

    if (after == null || after.isRecycled) {
        Text("Rendering preview...", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    splitFraction = (splitFraction + dragAmount / w).coerceIn(0.02f, 0.98f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // After image (Enhanced) full view
        Image(
            bitmap = after.asImageBitmap(),
            contentDescription = "Enhanced scan preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        // Before image (Original flattened) clipped to [0 .. splitFraction]
        if (before != null && !before.isRecycled) {
            Image(
                bitmap = before.asImageBitmap(),
                contentDescription = "Original scan preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        clipRect(right = size.width * splitFraction) {
                            this@drawWithContent.drawContent()
                        }
                    }
            )
        }

        // Comparison Divider & Handle
        val widthPx = constraints.maxWidth.toFloat()
        val lineX = (widthPx * splitFraction).roundToInt()

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset(lineX - 2, 0) }
                .width(2.5.dp)
                .fillMaxHeight()
                .background(BurntOrange)
        )

        Surface(
            color = BurntOrange,
            shape = CircleShape,
            shadowElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset(lineX - 36, 0) }
                .size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("↔", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }

        PaperlyWatermarkPreviewOverlay(
            visible = showWatermarkPreview,
            modifier = Modifier.fillMaxSize()
        )

        // Before / After corner labels
        Surface(
            color = Color.Black.copy(alpha = 0.58f),
            shape = RoundedCornerShape(99.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text("Before", color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
        }
        Surface(
            color = BurntOrange.copy(alpha = 0.9f),
            shape = RoundedCornerShape(99.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
        ) {
            Text("After", color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(102.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PageStripThumb(
    index: Int,
    page: ScannedPage,
    selected: Boolean,
    onClick: () -> Unit
) {
    val thumbFile = page.enhancedPreviewFile ?: page.croppedPreviewFile ?: page.rawFile
    Box(
        modifier = Modifier
            .size(width = 48.dp, height = 62.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) BurntOrange else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = thumbFile,
            contentDescription = "Page ${index + 1}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Surface(
            color = if (selected) BurntOrange else Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(bottomEnd = 6.dp),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Text(
                text = "${index + 1}",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerExportStepScreen(
    uiState: ScannerUiState,
    scannerVm: ScannerViewModel,
    returnToImagesToPdf: Boolean,
    watermarkEnabled: Boolean,
    onToggleWatermark: (Boolean) -> Unit,
    onSaveToDevice: (File, String, String) -> Unit,
    onShareFile: (File, String, String) -> Unit,
    onSendToPdfTool: (File, String, String) -> Unit,
    onSendToMergePdf: (File, String) -> Unit,
    onSendToImagesToPdf: (List<Pair<String, File>>) -> Unit,
    onBackToEnhance: () -> Unit
) {
    val opts = uiState.exportOptions
    var targetSizeInput by remember(opts.targetSizeKb) {
        mutableStateOf(if (opts.targetSizeKb > 0) opts.targetSizeKb.toString() else "")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Export Scan (${uiState.pages.size} page${if (uiState.pages.size == 1) "" else "s"})",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackToEnhance, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to enhance")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // File Name
            OutlinedTextField(
                value = opts.fileName,
                onValueChange = { name -> scannerVm.updateExportOptions { it.copy(fileName = name) } },
                label = { Text("File name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Format Selector
            Text("Format", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScanExportFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = opts.format == fmt,
                        onClick = { scannerVm.updateExportOptions { it.copy(format = fmt) } },
                        label = { Text(fmt.label) }
                    )
                }
            }

            // PDF Specific Options
            if (opts.format == ScanExportFormat.PDF) {
                Text("PDF Page Size & Margins", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PdfPageSize.entries.forEach { sz ->
                        FilterChip(
                            selected = opts.pageSize == sz,
                            onClick = { scannerVm.updateExportOptions { it.copy(pageSize = sz) } },
                            label = { Text(sz.label) }
                        )
                    }
                    FilterChip(
                        selected = opts.marginPt == 0f,
                        onClick = {
                            scannerVm.updateExportOptions {
                                it.copy(marginPt = if (it.marginPt == 0f) 18f else 0f)
                            }
                        },
                        label = { Text(if (opts.marginPt == 0f) "No Margins" else "18pt Margin") }
                    )
                }

                // Target Size / Quality
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Image Quality: ${opts.quality}%", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = opts.quality.toFloat(),
                            onValueChange = { q -> scannerVm.updateExportOptions { it.copy(quality = q.roundToInt()) } },
                            valueRange = 40f..100f
                        )
                    }
                    OutlinedTextField(
                        value = targetSizeInput,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() }
                            targetSizeInput = clean
                            scannerVm.updateExportOptions { it.copy(targetSizeKb = clean.toIntOrNull() ?: 0) }
                        },
                        label = { Text("Max KB") },
                        placeholder = { Text("Auto") },
                        singleLine = true,
                        modifier = Modifier.width(104.dp)
                    )
                }
            }

            // OCR Searchable Text Layer
            if (opts.format == ScanExportFormat.PDF || opts.format == ScanExportFormat.TXT) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Make text searchable (OCR)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Embeds invisible selectable text layer offline",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (opts.format == ScanExportFormat.PDF) {
                                Switch(
                                    checked = opts.searchablePdf,
                                    onCheckedChange = { v -> scannerVm.updateExportOptions { it.copy(searchablePdf = v) } }
                                )
                            }
                        }

                        if (opts.format == ScanExportFormat.TXT || opts.searchablePdf) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OcrLanguage.entries.forEach { lang ->
                                    FilterChip(
                                        selected = opts.ocrLanguage == lang,
                                        onClick = { scannerVm.updateExportOptions { it.copy(ocrLanguage = lang) } },
                                        label = { Text(lang.label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (opts.format != ScanExportFormat.TXT) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Made in Paperly Watermark", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Adds subtle bottom-right badge on exported scans",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = watermarkEnabled,
                            onCheckedChange = onToggleWatermark,
                            modifier = Modifier.testTag("scanner_export_watermark_switch")
                        )
                    }
                }
            }

            // Generate & Save / Share Primary Actions
            Button(
                onClick = { scannerVm.runExport() },
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("export_generate_button")
            ) {
                Text("Generate ${opts.format.label}", fontWeight = FontWeight.Bold)
            }

            if (returnToImagesToPdf) {
                OutlinedButton(
                    onClick = {
                        scannerVm.exportAllPagesAsFiles { files ->
                            onSendToImagesToPdf(files)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Send Pages Back to Images to PDF")
                }
            }

            // Exported Result Card (Save, Share, Open in Paperly Tools)
            val result: ExportedScanResult? = uiState.exportedResult
            if (result != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(result.fileName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Ready • ${FileHelperService.formatBytes(result.file.length())}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        val densityFontScale = LocalDensity.current.fontScale
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val stackActions = ResponsiveLayoutRules.shouldStackSideBySideButtons(
                                availableWidthDp = maxWidth.value,
                                fontScale = densityFontScale,
                                minLabelWidthAt1xDp = 84f,
                                extraChromePerButtonDp = 44f
                            )
                            if (stackActions) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { onSaveToDevice(result.file, result.fileName, result.mimeType) },
                                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Save", maxLines = 1, softWrap = false)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onShareFile(
                                                result.file,
                                                result.file.extension.ifBlank { opts.format.ext },
                                                result.fileName
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Share", maxLines = 1, softWrap = false)
                                    }
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { onSaveToDevice(result.file, result.fileName, result.mimeType) },
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Save", maxLines = 1, softWrap = false)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onShareFile(
                                                result.file,
                                                result.file.extension.ifBlank { opts.format.ext },
                                                result.fileName
                                            )
                                        },
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Share", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Send Straight Into Paperly Tools
            Text("Send to Paperly Tool", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        scannerVm.updateExportOptions { it.copy(format = ScanExportFormat.PDF) }
                        scannerVm.runExport { res -> onSendToPdfTool(res.file, res.fileName, "EDIT") }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit PDF")
                }
                OutlinedButton(
                    onClick = {
                        scannerVm.updateExportOptions { it.copy(format = ScanExportFormat.PDF) }
                        scannerVm.runExport { res -> onSendToPdfTool(res.file, res.fileName, "SIGN") }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sign PDF")
                }
                OutlinedButton(
                    onClick = {
                        scannerVm.updateExportOptions { it.copy(format = ScanExportFormat.PDF) }
                        scannerVm.runExport { res -> onSendToPdfTool(res.file, res.fileName, "COMPRESS") }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Compress")
                }
                OutlinedButton(
                    onClick = {
                        scannerVm.updateExportOptions { it.copy(format = ScanExportFormat.PDF) }
                        scannerVm.runExport { res -> onSendToMergePdf(res.file, res.fileName) }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.CallMerge, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Merge")
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
