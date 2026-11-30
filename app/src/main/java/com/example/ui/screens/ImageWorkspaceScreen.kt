package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FilterBAndW
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CropPreset
import com.example.model.ImageEditConfig
import com.example.model.ImageFormatOption
import com.example.service.FileHelperService
import com.example.service.ProcessedImageResult
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.LoadingStateView
import com.example.ui.components.WorkspaceTopBar
import com.example.viewmodel.MainViewModel
import kotlin.math.roundToInt

@Composable
fun ImageWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedResult by remember { mutableStateOf<ProcessedImageResult?>(null) }
    var config by remember { mutableStateOf(ImageEditConfig()) }
    var maxWidthInput by remember { mutableStateOf("") }
    var targetKbInput by remember { mutableStateOf("") }
    var sliderFraction by remember { mutableFloatStateOf(0.5f) }
    var isLoading by remember { mutableStateOf(true) }
    var ocrExtractedText by remember { mutableStateOf<String?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }

    BackHandler(onBack = onNavigateBack)

    suspend fun reprocess(cfg: ImageEditConfig) {
        val src = session?.workingFile ?: return
        runCatching {
            val out = mainVm.fileHelper.createTempFile("img_out", cfg.format.ext)
            mainVm.imageService.processImage(src, cfg, out)
        }.onSuccess { res ->
            processedResult = res
        }.onFailure {
            mainVm.showToast(it.message ?: "Image processing failed.")
        }
    }

    LaunchedEffect(session?.id) {
        val src = session?.workingFile ?: return@LaunchedEffect
        isLoading = true
        runCatching {
            originalBitmap = mainVm.imageService.loadBitmapSafely(src, 1800)
            reprocess(config)
        }
        isLoading = false
    }

    LaunchedEffect(config) {
        if (originalBitmap != null) {
            reprocess(config)
        }
    }

    if (ocrExtractedText != null) {
        AlertDialog(
            onDismissRequest = { ocrExtractedText = null },
            title = { Text("Extracted OCR Text") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(ocrExtractedText!!.ifBlank { "No text recognized in this image." })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("OCR Text", ocrExtractedText))
                    mainVm.showToast("Copied OCR text")
                    ocrExtractedText = null
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = { ocrExtractedText = null }) { Text("Close") }
            }
        )
    }

    if (showExportSheet && processedResult != null) {
        val baseName = session?.fileName ?: "image.jpg"
        val res = processedResult!!
        ExportBottomSheet(
            fileName = baseName,
            onDismiss = { showExportSheet = false },
            onSaveCopyAs = {
                mainVm.requestSaveAs(
                    res.outputFile,
                    FileHelperService.suggestOutputName(baseName, "edited", config.format.ext),
                    config.format.mimeType
                )
            },
            onShare = { mainVm.shareFile(res.outputFile, config.format.ext) },
            extraActions = listOf(
                "Convert Image to PDF" to {
                    mainVm.runTask("Creating PDF", "Converting image...") {
                        val outPdf = mainVm.fileHelper.createTempFile("img_pdf", "pdf")
                        mainVm.pdfService.imagesToPdf(listOf(res.outputFile), outPdf, settings.defaultPageSize)
                        mainVm.requestSaveAs(
                            outPdf,
                            FileHelperService.suggestOutputName(baseName, "pdf", "pdf"),
                            "application/pdf"
                        )
                    }
                }
            )
        )
    }

    Scaffold(
        topBar = {
            WorkspaceTopBar(
                fileName = session?.fileName ?: "Image",
                sizeBytes = processedResult?.outputBytes ?: session?.sizeBytes ?: 0L,
                isDirty = false,
                onBack = onNavigateBack,
                onExportClick = { showExportSheet = true }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            if (isLoading || originalBitmap == null) {
                LoadingStateView("Loading image...")
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Before / After Comparison Slider Viewport
                    var boxWidthPx by remember { mutableStateOf(1) }
                    val afterBmp = processedResult?.previewBitmap ?: originalBitmap!!

                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { boxWidthPx = it.width.coerceAtLeast(1) }
                                .pointerInput(Unit) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        sliderFraction = (change.position.x / boxWidthPx.toFloat()).coerceIn(0.05f, 0.95f)
                                    }
                                }
                        ) {
                            // After image (full background)
                            Image(
                                bitmap = afterBmp.asImageBitmap(),
                                contentDescription = "Compressed preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                            // Before image (clipped left side)
                            val clipShape = remember(sliderFraction) {
                                GenericShape { size, _ ->
                                    addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width * sliderFraction, size.height))
                                }
                            }
                            Image(
                                bitmap = originalBitmap!!.asImageBitmap(),
                                contentDescription = "Original image",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(clipShape)
                            )

                            // Divider line + handle
                            val xPx = (boxWidthPx * sliderFraction).roundToInt()
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(xPx - 1, 0) }
                                    .width(2.dp)
                                    .fillMaxHeight()
                                    .background(Color.White)
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .offset { IntOffset(xPx - 16, 120) }
                                    .size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Compare, contentDescription = "Drag to compare", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }

                            // Badges
                            Surface(
                                color = Color.Black.copy(alpha = 0.6f),
                                shape = MaterialTheme.shapes.extraSmall,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    "Before: ${FileHelperService.formatBytes(session?.sizeBytes ?: 0L)}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                shape = MaterialTheme.shapes.extraSmall,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                            ) {
                                val res = processedResult
                                val label = if (res != null) {
                                    "After: ${FileHelperService.formatBytes(res.outputBytes)} (${res.savedPercent}%)"
                                } else "Processing..."
                                Text(
                                    label,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Transform quick actions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { config = config.copy(rotationDegrees = (config.rotationDegrees + 90) % 360) }) {
                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rotate")
                        }
                        FilterChip(
                            selected = config.flipHorizontal,
                            onClick = { config = config.copy(flipHorizontal = !config.flipHorizontal) },
                            label = { Text("Flip H") },
                            leadingIcon = { Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                        FilterChip(
                            selected = config.grayscale,
                            onClick = { config = config.copy(grayscale = !config.grayscale) },
                            label = { Text("Grayscale") },
                            leadingIcon = { Icon(Icons.Default.FilterBAndW, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                        OutlinedButton(onClick = {
                            mainVm.runTask("Running OCR", "Recognizing text in image...") {
                                val res = mainVm.ocrService.recognizeBitmap(afterBmp, settings.defaultOcrLanguage)
                                ocrExtractedText = res.fullText
                            }
                        }) {
                            Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("OCR Text")
                        }
                        OutlinedButton(onClick = {
                            val res = processedResult ?: return@OutlinedButton
                            mainVm.runTask("Creating PDF", "Converting image...") {
                                val outPdf = mainVm.fileHelper.createTempFile("img_pdf", "pdf")
                                mainVm.pdfService.imagesToPdf(listOf(res.outputFile), outPdf, settings.defaultPageSize)
                                mainVm.requestSaveAs(
                                    outPdf,
                                    FileHelperService.suggestOutputName(session?.fileName ?: "image", "pdf", "pdf"),
                                    "application/pdf"
                                )
                            }
                        }) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("To PDF")
                        }
                    }

                    // Crop Aspect Presets
                    Text("Crop Ratio", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CropPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = config.cropPreset == preset,
                                onClick = { config = config.copy(cropPreset = preset) },
                                label = { Text(preset.label) }
                            )
                        }
                    }

                    // Compression & Format Settings
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Format & Compression", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ImageFormatOption.entries.forEach { fmt ->
                                    FilterChip(
                                        selected = config.format == fmt,
                                        onClick = { config = config.copy(format = fmt) },
                                        label = { Text(fmt.label) }
                                    )
                                }
                            }
                            if (config.format != ImageFormatOption.PNG) {
                                Text("Quality: ${config.quality}%", style = MaterialTheme.typography.labelLarge)
                                Slider(
                                    value = config.quality.toFloat(),
                                    onValueChange = { config = config.copy(quality = it.roundToInt()) },
                                    valueRange = 10f..100f
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = maxWidthInput,
                                    onValueChange = {
                                        maxWidthInput = it.filter { c -> c.isDigit() }
                                        config = config.copy(maxWidth = maxWidthInput.toIntOrNull() ?: 0)
                                    },
                                    label = { Text("Max width px") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = targetKbInput,
                                    onValueChange = {
                                        targetKbInput = it.filter { c -> c.isDigit() }
                                        config = config.copy(targetSizeKb = targetKbInput.toIntOrNull() ?: 0)
                                    },
                                    label = { Text("Target KB (auto)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Switch(
                                    checked = config.stripExif,
                                    onCheckedChange = { config = config.copy(stripExif = it) }
                                )
                                Text("Strip EXIF metadata (location, camera info)", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
