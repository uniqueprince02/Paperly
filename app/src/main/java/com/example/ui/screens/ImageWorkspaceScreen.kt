package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CropPreset
import com.example.model.ImageEditConfig
import com.example.model.ImageFormatOption
import com.example.service.FileHelperService
import com.example.service.ProcessedImageResult
import com.example.service.TvCastManager
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.GlassFloatingPill
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MessageType
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.components.ShareUnsavedChoiceSheet
import com.example.ui.components.TvCastSheet
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.liquidGlassSurface
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.viewmodel.MainViewModel
import kotlin.math.roundToInt

@Composable
fun ImageWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit,
    onOpenPaperlyHome: (() -> Unit)? = null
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
    var showShareChoiceSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    val hasImageEdits = config != ImageEditConfig() || session?.isDirty == true

    BackHandler(onBack = onNavigateBack)

    suspend fun reprocess(cfg: ImageEditConfig) {
        val src = session?.workingFile ?: return
        runCatching {
            val out = mainVm.fileHelper.createTempFile("img_out", cfg.format.ext)
            mainVm.imageService.processImage(src, cfg, out)
        }.onSuccess { res ->
            processedResult = res
        }.onFailure {
            mainVm.showToast(it.message ?: "Image processing failed.", com.example.ui.components.MessageType.ERROR)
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
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Hold any text below to select & copy",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SelectionContainer {
                        Text(ocrExtractedText!!.ifBlank { "No text recognized in this image." })
                    }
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

    if (showRenameDialog) {
        RenameDocumentDialog(
            currentFullName = session?.fileName ?: "Image.jpg",
            onConfirm = { newName ->
                showRenameDialog = false
                mainVm.renameActiveSession(newName)
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showShareChoiceSheet && processedResult != null) {
        val baseName = session?.fileName ?: "image.jpg"
        val res = processedResult!!
        ShareUnsavedChoiceSheet(
            fileName = baseName,
            onDismiss = { showShareChoiceSheet = false },
            onShareOriginal = {
                val orig = session?.originalFile ?: session?.workingFile
                if (orig != null) {
                    mainVm.shareFile(
                        file = orig,
                        ext = baseName.substringAfterLast('.', config.format.ext),
                        exactFileName = baseName
                    )
                }
            },
            onShareEdited = {
                val editedName = FileHelperService.replaceExtensionPreservingBase(baseName, config.format.ext)
                mainVm.shareFile(res.outputFile, config.format.ext, exactFileName = editedName)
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
                    mainVm.reservePaperlyName(config.format.ext).fullFileName,
                    config.format.mimeType
                )
            },
            onShare = {
                val orig = session?.workingFile
                when {
                    !hasImageEdits && orig != null -> {
                        mainVm.shareFile(
                            file = orig,
                            ext = baseName.substringAfterLast('.', config.format.ext),
                            exactFileName = baseName
                        )
                    }
                    hasImageEdits && session?.sourceUri != null -> showShareChoiceSheet = true
                    else -> {
                        val editedName = FileHelperService.replaceExtensionPreservingBase(baseName, config.format.ext)
                        mainVm.shareFile(res.outputFile, config.format.ext, exactFileName = editedName)
                    }
                }
            },
            extraActions = listOf(
                "Convert Image to PDF" to {
                    mainVm.runTask("Creating PDF", "Converting image...") {
                        val outPdf = mainVm.fileHelper.createTempFile("img_pdf", "pdf")
                        mainVm.pdfService.imagesToPdf(listOf(res.outputFile), outPdf, settings.defaultPageSize)
                        mainVm.requestSaveAs(
                            outPdf,
                            mainVm.reservePaperlyName("pdf").fullFileName,
                            "application/pdf"
                        )
                    }
                }
            ),
            onOpenPaperlyHome = onOpenPaperlyHome
        )
    }

    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()
    var showCastSheet by remember { mutableStateOf(false) }
    val tvCastStatus by TvCastManager.status.collectAsStateWithLifecycle()

    val openOrStartTvCast: () -> Unit = {
        val currentBmp = processedResult?.previewBitmap ?: originalBitmap
        if (currentBmp != null) {
            if (!tvCastStatus.isRunning) {
                TvCastManager.startCasting(
                    context = context,
                    title = session?.fileName ?: "Image",
                    totalPages = 1,
                    initialPage = 0
                ) { _ ->
                    val bmp = processedResult?.previewBitmap ?: originalBitmap ?: return@startCasting null
                    TvCastManager.bitmapToPngBytes(bmp)
                }
            } else {
                TvCastManager.refreshEndpoints()
            }
            showCastSheet = true
        }
    }

    LaunchedEffect(tvCastStatus.isRunning, processedResult, session?.fileName) {
        if (tvCastStatus.isRunning) {
            TvCastManager.updateDocumentOrPage(
                title = session?.fileName ?: "Image",
                currentPage = 0,
                totalPages = 1,
                invalidateCache = true
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            TvCastManager.stopCasting()
        }
    }

    if (showCastSheet) {
        TvCastSheet(
            status = tvCastStatus,
            itemNoun = "Image",
            onRefreshEndpoints = { TvCastManager.refreshEndpoints() },
            onPrevPage = {},
            onNextPage = {},
            onToggleBlankScreen = { TvCastManager.toggleBlankScreen() },
            onToggleExternalDisplay = {
                if (!TvCastManager.toggleExternalDisplayMirror(context) &&
                    tvCastStatus.activeExternalDisplayName == null
                ) {
                    mainVm.showToast("No external TV display attached; use Wireless Cast or TV URL.", MessageType.INFO)
                }
            },
            onStopCasting = { TvCastManager.stopCasting() },
            onCopiedUrl = { url -> mainVm.showToast("Copied $url", MessageType.INFO) },
            onDismiss = { showCastSheet = false }
        )
    }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val isZoomed = zoomScale > 1.05f
    val currentZoom by rememberUpdatedState(zoomScale)

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion,
        subtle = true
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                AnimatedVisibility(
                    visible = !isZoomed,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    WorkspaceTopBar(
                        fileName = session?.fileName ?: "Image",
                        sizeBytes = processedResult?.outputBytes ?: session?.sizeBytes ?: 0L,
                        isDirty = false,
                        onBack = onNavigateBack,
                        onRenameClick = { showRenameDialog = true },
                        isCasting = tvCastStatus.isRunning,
                        onCastClick = openOrStartTvCast,
                        onExportClick = { showExportSheet = true }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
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
                            // Before / After Comparison Slider Viewport (Pinch or double-tap to zoom)
                            var boxWidthPx by remember { mutableStateOf(1) }
                            var boxHeightPx by remember { mutableStateOf(1) }
                            val afterBmp = processedResult?.previewBitmap ?: originalBitmap!!

                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isZoomed) 420.dp else 280.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .onSizeChanged {
                                            boxWidthPx = it.width.coerceAtLeast(1)
                                            boxHeightPx = it.height.coerceAtLeast(1)
                                        }
                                        .pointerInput(Unit) {
                                            detectTapGestures(
                                                onDoubleTap = {
                                                    if (currentZoom > 1.05f) {
                                                        zoomScale = 1f
                                                        panOffset = Offset.Zero
                                                    } else {
                                                        zoomScale = 2.2f
                                                    }
                                                }
                                            )
                                        }
                                        .pointerInput(Unit) {
                                            awaitEachGesture {
                                                awaitFirstDown(requireUnconsumed = false)
                                                do {
                                                    val event = awaitPointerEvent()
                                                    val pressed = event.changes.count { it.pressed }
                                                    if (pressed >= 2) {
                                                        val z = event.calculateZoom()
                                                        val pan = event.calculatePan()
                                                        val next = (currentZoom * z).coerceIn(1f, 4f)
                                                        zoomScale = if (next < 1.03f) 1f else next
                                                        if (zoomScale <= 1.05f) {
                                                            panOffset = Offset.Zero
                                                        } else {
                                                            val maxX = boxWidthPx * (zoomScale - 1f) / 2f
                                                            val maxY = boxHeightPx * (zoomScale - 1f) / 2f
                                                            panOffset = Offset(
                                                                (panOffset.x + pan.x).coerceIn(-maxX, maxX),
                                                                (panOffset.y + pan.y).coerceIn(-maxY, maxY)
                                                            )
                                                        }
                                                        event.changes.forEach { it.consume() }
                                                    } else if (currentZoom > 1.05f) {
                                                        val pan = event.calculatePan()
                                                        if (pan != Offset.Zero) {
                                                            val maxX = boxWidthPx * (currentZoom - 1f) / 2f
                                                            val maxY = boxHeightPx * (currentZoom - 1f) / 2f
                                                            panOffset = Offset(
                                                                (panOffset.x + pan.x).coerceIn(-maxX, maxX),
                                                                (panOffset.y + pan.y).coerceIn(-maxY, maxY)
                                                            )
                                                            event.changes.forEach { it.consume() }
                                                        }
                                                    }
                                                } while (event.changes.any { it.pressed })
                                            }
                                        }
                                        .pointerInput(isZoomed) {
                                            if (!isZoomed) {
                                                detectHorizontalDragGestures { change, _ ->
                                                    change.consume()
                                                    sliderFraction = (change.position.x / boxWidthPx.toFloat()).coerceIn(0.05f, 0.95f)
                                                }
                                            }
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                scaleX = zoomScale
                                                scaleY = zoomScale
                                                translationX = panOffset.x
                                                translationY = panOffset.y
                                            }
                                    ) {
                                        Image(
                                            bitmap = afterBmp.asImageBitmap(),
                                            contentDescription = "Compressed preview",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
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
                                    }

                                    if (!isZoomed) {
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
                            }

                            AnimatedVisibility(visible = !isZoomed) {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                                                    mainVm.reservePaperlyName("pdf").fullFileName,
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

                                    // Compression & Format Settings (Liquid Glass Card)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .liquidGlassSurface(
                                                isDark = isDark,
                                                reduceTransparency = a11y.reduceTransparency,
                                                cornerRadius = 20.dp
                                            )
                                            .padding(14.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

                if (isZoomed) {
                    GlassFloatingPill(
                        text = "${(zoomScale * 100).roundToInt()}% • Reset",
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        onClick = {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(14.dp)
                    )
                }
            }
        }
    }
}
