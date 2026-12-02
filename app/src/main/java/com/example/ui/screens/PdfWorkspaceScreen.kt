package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pageview
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.MarkupKind
import com.example.model.PdfAnnotation
import com.example.model.PdfEditTool
import com.example.model.PdfWorkspaceTab
import com.example.model.ShapeKind
import com.example.service.FileHelperService
import com.example.ui.components.DocumentPageIndicator
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.GlassFloatingPill
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LoadingStateView
import com.example.ui.components.PdfPasswordDialog
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.components.SignaturePadDialog
import com.example.ui.components.UnsavedChangesDialog
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.components.documentPageKeyShortcuts
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.PdfUiState
import com.example.viewmodel.PdfWorkspaceViewModel
import com.example.viewmodel.PdfWorkspaceViewModelFactory
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PdfWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val pdfVm: PdfWorkspaceViewModel = viewModel(
        factory = PdfWorkspaceViewModelFactory(mainVm.pdfService, mainVm.fileHelper)
    )
    val state by pdfVm.state.collectAsStateWithLifecycle()

    LaunchedEffect(session?.id) {
        session?.let { s ->
            pdfVm.loadPdf(s.workingFile, s.fileName)
            when (mainVm.consumePendingPdfInitialTab()) {
                "EDIT" -> pdfVm.selectTab(PdfWorkspaceTab.EDIT)
                "SIGN" -> {
                    pdfVm.selectTab(PdfWorkspaceTab.EDIT)
                    pdfVm.setEditTool(PdfEditTool.SIGNATURE)
                }
                "COMPRESS" -> pdfVm.selectTab(PdfWorkspaceTab.COMPRESS)
                else -> Unit
            }
        }
    }

    var showExportSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    val displayFileName = session?.fileName?.ifBlank { null } ?: state.fileName.ifBlank { "PDF Document" }

    val handleBack = {
        if (session?.isDirty == true || state.annotations.isNotEmpty()) {
            showUnsavedDialog = true
        } else {
            onNavigateBack()
        }
    }

    BackHandler(onBack = handleBack)

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            onDiscard = {
                showUnsavedDialog = false
                onNavigateBack()
            },
            onKeepEditing = { showUnsavedDialog = false }
        )
    }

    if (showRenameDialog) {
        RenameDocumentDialog(
            currentFullName = displayFileName,
            onConfirm = { newName ->
                showRenameDialog = false
                mainVm.renameActiveSession(newName)
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (state.isPasswordProtected) {
        PdfPasswordDialog(
            errorText = state.passwordError,
            onUnlock = { pwd ->
                pdfVm.unlockWithPassword(pwd) { unlocked ->
                    mainVm.updateActiveSessionFile(unlocked, markDirty = false)
                }
            },
            onCancel = onNavigateBack
        )
    }

    if (showExportSheet) {
        val currentFile = state.currentFile ?: session?.workingFile
        if (currentFile != null) {
            ExportBottomSheet(
                fileName = displayFileName,
                onDismiss = { showExportSheet = false },
                onSaveCopyAs = {
                    val outName = mainVm.reservePaperlyName("pdf").fullFileName
                    mainVm.requestSaveAs(
                        file = currentFile,
                        suggestedName = outName,
                        mimeType = "application/pdf"
                    )
                },
                onShare = { mainVm.shareFile(currentFile, "pdf") }
            )
        }
    }

    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()
    val isImmersiveZoomed = state.activeTab == PdfWorkspaceTab.VIEW && state.zoomScale > 1.05f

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
                    visible = !isImmersiveZoomed,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    WorkspaceTopBar(
                        fileName = displayFileName,
                        sizeBytes = state.currentFile?.length() ?: session?.sizeBytes ?: 0L,
                        isDirty = session?.isDirty == true || state.annotations.isNotEmpty(),
                        onBack = handleBack,
                        canUndo = state.canUndo,
                        canRedo = state.canRedo,
                        onUndo = if (state.activeTab == PdfWorkspaceTab.EDIT) ({ pdfVm.undoAnnotation() }) else null,
                        onRedo = if (state.activeTab == PdfWorkspaceTab.EDIT) ({ pdfVm.redoAnnotation() }) else null,
                        onRenameClick = { showRenameDialog = true },
                        onExportClick = { showExportSheet = true }
                    )
                }
            },
            bottomBar = {
                AnimatedVisibility(
                    visible = !isImmersiveZoomed,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    BoxWithConstraints {
                        if (maxWidth < 720.dp) {
                            Surface(
                                color = glassBarContainerColor(isDark, a11y.reduceTransparency),
                                tonalElevation = 0.dp,
                                shadowElevation = 6.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                                    HorizontalDivider(color = glassBarHairlineColor(isDark))
                                    ScrollableTabRow(
                                        selectedTabIndex = PdfWorkspaceTab.entries.indexOf(state.activeTab),
                                        containerColor = Color.Transparent,
                                        edgePadding = 8.dp
                                    ) {
                                        PdfWorkspaceTab.entries.forEach { tab ->
                                            Tab(
                                                selected = state.activeTab == tab,
                                                onClick = { pdfVm.selectTab(tab) },
                                                text = { Text(tab.label, maxLines = 1) },
                                                icon = { Icon(iconForPdfTab(tab), contentDescription = null, modifier = Modifier.size(18.dp)) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val isWide = maxWidth >= 720.dp
                Row(modifier = Modifier.fillMaxSize()) {
                    if (isWide && !isImmersiveZoomed) {
                        NavigationRail(containerColor = glassBarContainerColor(isDark, a11y.reduceTransparency)) {
                            PdfWorkspaceTab.entries.forEach { tab ->
                                NavigationRailItem(
                                    selected = state.activeTab == tab,
                                    onClick = { pdfVm.selectTab(tab) },
                                    icon = { Icon(iconForPdfTab(tab), contentDescription = tab.label) },
                                    label = { Text(tab.label, maxLines = 1) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when {
                            state.isLoading -> LoadingStateView("Processing PDF...")
                            state.loadError != null -> ErrorStateView(
                                message = state.loadError!!,
                                onRetry = { session?.let { pdfVm.loadPdf(it.workingFile, it.fileName) } },
                                onBack = onNavigateBack
                            )
                            state.pageCount == 0 -> EmptyStateView(
                                icon = Icons.Default.Pageview,
                                title = "No pages loaded",
                                subtitle = "Open a PDF document to view, annotate, or compress it."
                            )
                            else -> when (state.activeTab) {
                                PdfWorkspaceTab.VIEW -> PdfViewTab(state, pdfVm, mainVm, settings.defaultOcrLanguage, isDark, a11y.reduceTransparency)
                                PdfWorkspaceTab.PAGES -> PdfPagesTab(state, pdfVm, mainVm)
                                PdfWorkspaceTab.EDIT -> PdfEditTab(state, pdfVm, mainVm)
                                PdfWorkspaceTab.FORMS -> PdfFormsTab(state, pdfVm, mainVm)
                                PdfWorkspaceTab.TEXT -> PdfTextOcrTab(state, pdfVm, mainVm, settings.defaultOcrLanguage)
                                PdfWorkspaceTab.COMPRESS -> PdfCompressTab(state, pdfVm, mainVm, settings.defaultCompression)
                                PdfWorkspaceTab.PROTECT -> PdfProtectTab(state, pdfVm, mainVm)
                                PdfWorkspaceTab.CONVERT -> PdfConvertTab(state, mainVm)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun iconForPdfTab(tab: PdfWorkspaceTab) = when (tab) {
    PdfWorkspaceTab.VIEW -> Icons.Default.ViewDay
    PdfWorkspaceTab.PAGES -> Icons.Default.GridView
    PdfWorkspaceTab.EDIT -> Icons.Default.Edit
    PdfWorkspaceTab.FORMS -> Icons.Default.CheckBox
    PdfWorkspaceTab.TEXT -> Icons.Default.TextFields
    PdfWorkspaceTab.COMPRESS -> Icons.Default.Compress
    PdfWorkspaceTab.PROTECT -> Icons.Default.Lock
    PdfWorkspaceTab.CONVERT -> Icons.Default.SwapHoriz
}

@Composable
private fun PdfViewTab(
    state: PdfUiState,
    pdfVm: PdfWorkspaceViewModel,
    mainVm: MainViewModel,
    defaultOcrLanguage: com.example.model.OcrLanguage,
    isDark: Boolean,
    reduceTransparency: Boolean
) {
    val a11y = rememberGlassAccessibilityPrefs()
    val context = LocalContext.current
    var showSearch by remember { mutableStateOf(false) }
    var showThumbs by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var isProgrammaticJump by remember { mutableStateOf(false) }
    var selectTextPageIdx by remember { mutableStateOf<Int?>(null) }
    var ocrBusy by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val horizScroll = rememberScrollState()
    val singleVertScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val isZoomed = state.zoomScale > 1.05f
    val currentZoom by rememberUpdatedState(state.zoomScale)

    LaunchedEffect(listState, state.continuousScroll, isProgrammaticJump) {
        if (!state.continuousScroll) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { visibleIdx ->
                if (!isProgrammaticJump && visibleIdx in 0 until state.pageCount && visibleIdx != state.currentPage) {
                    pdfVm.setCurrentPage(visibleIdx)
                }
            }
    }

    val jumpToPageZeroBased: (Int) -> Unit = { idx ->
        val safeIdx = idx.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
        pdfVm.setCurrentPage(safeIdx)
        if (state.continuousScroll) {
            scope.launch {
                isProgrammaticJump = true
                try {
                    listState.animateScrollToItem(safeIdx)
                } finally {
                    isProgrammaticJump = false
                }
            }
        }
    }

    if (selectTextPageIdx != null) {
        val pageIdx = selectTextPageIdx!!.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
        val pageText = state.extractedPagesText.getOrNull(pageIdx).orEmpty()
        AlertDialog(
            onDismissRequest = { if (!ocrBusy) selectTextPageIdx = null },
            title = { Text("Page ${pageIdx + 1} • Select & Copy") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (ocrBusy) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Running on-device OCR on Page ${pageIdx + 1}...", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else if (pageText.isNotBlank()) {
                        Text(
                            "Hold any word below to select & copy:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SelectionContainer {
                            Text(
                                text = pageText,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    } else {
                        Text(
                            "No embedded text found on this page. Run quick OCR to recognize selectable text.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                if (pageText.isNotBlank()) {
                    Button(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Page ${pageIdx + 1}", pageText))
                        mainVm.showToast("Copied page ${pageIdx + 1} text")
                        selectTextPageIdx = null
                    }) {
                        Text("Copy All")
                    }
                } else {
                    Button(
                        enabled = !ocrBusy,
                        onClick = {
                            scope.launch {
                                ocrBusy = true
                                runCatching {
                                    pdfVm.extractSinglePageOcr(pageIdx, defaultOcrLanguage, mainVm.ocrService)
                                }.onSuccess { txt ->
                                    if (txt.isBlank()) mainVm.showToast("No text recognized on page ${pageIdx + 1}.")
                                }.onFailure {
                                    mainVm.showToast(it.message ?: "OCR failed")
                                }
                                ocrBusy = false
                            }
                        }
                    ) {
                        Text("Run OCR")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !ocrBusy,
                    onClick = { selectTextPageIdx = null }
                ) {
                    Text("Close")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .documentPageKeyShortcuts(
                currentZeroBased = state.currentPage,
                totalPages = state.pageCount,
                onSelectPageZeroBased = jumpToPageZeroBased,
                onOpenGoToDialog = { showJumpDialog = true }
            )
    ) {
        // Controls toolbar — hides smoothly when zoomed in
        AnimatedVisibility(
            visible = !isZoomed,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column {
                Surface(
                    color = glassBarContainerColor(isDark, reduceTransparency),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = { showJumpDialog = true },
                                label = { Text("Page ${state.currentPage + 1}/${state.pageCount}") }
                            )
                            FilterChip(
                                selected = state.continuousScroll,
                                onClick = { pdfVm.toggleContinuousScroll() },
                                label = { Text(if (state.continuousScroll) "Scroll" else "Single") },
                                leadingIcon = { Icon(Icons.Default.ViewStream, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            FilterChip(
                                selected = state.fitWidth,
                                onClick = { pdfVm.toggleFitWidth(); pdfVm.setZoom(1f) },
                                label = { Text(if (state.fitWidth) "Fit Width" else "Fit Page") },
                                leadingIcon = { Icon(Icons.Default.FitScreen, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            FilterChip(
                                selected = state.darkReadingMode,
                                onClick = { pdfVm.toggleDarkReadingMode() },
                                label = { Text("Dark Read") },
                                leadingIcon = { Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            FilterChip(
                                selected = showThumbs,
                                onClick = { showThumbs = !showThumbs },
                                label = { Text("Thumbs") }
                            )
                            FilterChip(
                                selected = showSearch,
                                onClick = { showSearch = !showSearch },
                                label = { Text("Find") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            FilterChip(
                                selected = selectTextPageIdx != null,
                                onClick = { selectTextPageIdx = state.currentPage },
                                label = { Text("Select Text") },
                                leadingIcon = { Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            TextButton(onClick = {
                                val next = (state.zoomScale - 0.25f)
                                pdfVm.setZoom(if (next < 1.03f) 1f else next)
                            }) { Text("-") }
                            Text("${(state.zoomScale * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                            TextButton(onClick = { pdfVm.setZoom(state.zoomScale + 0.25f) }) { Text("+") }
                        }
                        HorizontalDivider(color = glassBarHairlineColor(isDark))
                    }
                }

                if (showSearch) {
                    Surface(color = glassBarContainerColor(isDark, reduceTransparency), tonalElevation = 2.dp) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = state.searchQuery,
                                    onValueChange = { pdfVm.searchText(it) },
                                    placeholder = { Text("Search text in PDF...") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                val totalMatches = state.searchMatches.sumOf { it.matchCountOnPage }
                                Text("$totalMatches hits", style = MaterialTheme.typography.labelMedium)
                            }
                            if (state.searchMatches.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(state.searchMatches) { m ->
                                        FilterChip(
                                            selected = state.currentPage == m.pageIndex,
                                            onClick = {
                                                pdfVm.setCurrentPage(m.pageIndex)
                                                if (state.continuousScroll) {
                                                    scope.launch { listState.animateScrollToItem(m.pageIndex) }
                                                }
                                            },
                                            label = { Text("p.${m.pageIndex + 1} (${m.matchCountOnPage})") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showThumbs) {
                    LazyRow(
                        contentPadding = PaddingValues(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.background(glassBarContainerColor(isDark, reduceTransparency))
                    ) {
                        items((0 until state.pageCount).toList()) { idx ->
                            PdfThumbnailCard(
                                pageIndex = idx,
                                pdfVm = pdfVm,
                                isSelected = idx == state.currentPage,
                                onClick = {
                                    pdfVm.setCurrentPage(idx)
                                    if (state.continuousScroll) {
                                        scope.launch { listState.animateScrollToItem(idx) }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Main PDF Viewport with smooth 2-finger pinch-to-zoom, double-tap toggle & non-overlapping scroll/pan
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (currentZoom > 1.05f) {
                                pdfVm.setZoom(1f)
                            } else {
                                pdfVm.setZoom(2.2f)
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoomChange = event.calculateZoom()
                                if (zoomChange != 1f) {
                                    val next = (currentZoom * zoomChange).coerceIn(1f, 4f)
                                    pdfVm.setZoom(if (next < 1.03f) 1f else next)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            val viewportWidth = maxWidth
            val scaledWidth = (viewportWidth * state.zoomScale).coerceAtLeast(viewportWidth)

            if (state.continuousScroll) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (isZoomed) Modifier.horizontalScroll(horizScroll) else Modifier)
                ) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(if (isZoomed) 10.dp else 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .width(scaledWidth)
                            .fillMaxHeight()
                    ) {
                        items((0 until state.pageCount).toList(), key = { it }) { pageIdx ->
                            PdfRenderedPageCard(
                                pageIndex = pageIdx,
                                pdfVm = pdfVm,
                                darkReadingMode = state.darkReadingMode,
                                zoomScale = state.zoomScale,
                                annotations = state.annotations.filter { it.pageIndex == pageIdx },
                                onLongPress = { selectTextPageIdx = pageIdx }
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .then(if (isZoomed) Modifier.horizontalScroll(horizScroll).verticalScroll(singleVertScroll) else Modifier)
                            .padding(14.dp),
                        contentAlignment = if (isZoomed) Alignment.TopStart else Alignment.Center
                    ) {
                        Box(modifier = Modifier.width(if (isZoomed) scaledWidth - 28.dp else viewportWidth - 28.dp)) {
                            PdfRenderedPageCard(
                                pageIndex = state.currentPage,
                                pdfVm = pdfVm,
                                darkReadingMode = state.darkReadingMode,
                                zoomScale = state.zoomScale,
                                annotations = state.annotations.filter { it.pageIndex == state.currentPage },
                                onLongPress = { selectTextPageIdx = state.currentPage }
                            )
                        }
                    }
                    AnimatedVisibility(visible = !isZoomed) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { pdfVm.setCurrentPage(state.currentPage - 1) },
                                enabled = state.currentPage > 0
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous page")
                            }
                            Spacer(Modifier.width(16.dp))
                            Text("Page ${state.currentPage + 1} of ${state.pageCount}", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.width(16.dp))
                            OutlinedButton(
                                onClick = { pdfVm.setCurrentPage(state.currentPage + 1) },
                                enabled = state.currentPage < state.pageCount - 1
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next page")
                            }
                        }
                    }
                }
            }

            DocumentPageIndicator(
                currentPageOneBased = state.currentPage + 1,
                totalPages = state.pageCount,
                isDark = isDark,
                reduceMotion = a11y.reduceMotion,
                reduceTransparency = reduceTransparency,
                onSelectPageZeroBased = jumpToPageZeroBased,
                thumbnailLoader = { idx -> pdfVm.getOrRenderPage(idx, 180, state.darkReadingMode) },
                externalGoToDialogOpen = showJumpDialog,
                onDismissExternalGoToDialog = { showJumpDialog = false }
            )

            if (isZoomed) {
                GlassFloatingPill(
                    text = "${(state.zoomScale * 100).roundToInt()}% • Reset",
                    isDark = isDark,
                    reduceTransparency = reduceTransparency,
                    onClick = { pdfVm.setZoom(1f) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(14.dp)
                        .testTag("pdf_reset_zoom_pill")
                )
            }
        }
    }
}

@Composable
fun PdfThumbnailCard(
    pageIndex: Int,
    pdfVm: PdfWorkspaceViewModel,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val bmp by produceState<Bitmap?>(initialValue = null, pageIndex) {
        value = pdfVm.getOrRenderPage(pageIndex, 220, false)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .clip(MaterialTheme.shapes.small)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = MaterialTheme.shapes.small
            )
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        if (bmp != null && !bmp!!.isRecycled) {
            Image(
                bitmap = bmp!!.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1} thumbnail",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp),
                contentScale = ContentScale.Fit
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Text("${pageIndex + 1}", style = MaterialTheme.typography.labelSmall)
            }
        }
        Text("${pageIndex + 1}", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun PdfRenderedPageCard(
    pageIndex: Int,
    pdfVm: PdfWorkspaceViewModel,
    darkReadingMode: Boolean,
    zoomScale: Float,
    annotations: List<PdfAnnotation> = emptyList(),
    onLongPress: (() -> Unit)? = null
) {
    val targetWidth = if (zoomScale > 1.4f) 1600 else 1080
    val bmp by produceState<Bitmap?>(initialValue = null, pageIndex, darkReadingMode, targetWidth) {
        value = pdfVm.getOrRenderPage(pageIndex, targetWidth, darkReadingMode)
    }

    Card(
        shape = RoundedCornerShape(8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onLongPress != null) {
                    Modifier.pointerInput(pageIndex) {
                        detectTapGestures(onLongPress = { onLongPress() })
                    }
                } else Modifier
            )
    ) {
        if (bmp != null && !bmp!!.isRecycled) {
            val ratio = bmp!!.width.toFloat() / bmp!!.height.toFloat().coerceAtLeast(1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
            ) {
                Image(
                    bitmap = bmp!!.asImageBitmap(),
                    contentDescription = "PDF Page ${pageIndex + 1}",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )
                if (annotations.isNotEmpty()) {
                    PdfAnnotationOverlayCanvas(annotations = annotations)
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Text("Rendering page ${pageIndex + 1}...", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun PdfAnnotationOverlayCanvas(annotations: List<PdfAnnotation>) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        for (ann in annotations) {
            when (ann) {
                is PdfAnnotation.MarkupRect -> {
                    val left = ann.normLeft * w
                    val top = ann.normTop * h
                    val rectW = (ann.normRight - ann.normLeft) * w
                    val rectH = (ann.normBottom - ann.normTop) * h
                    val col = Color(ann.colorArgb)
                    when (ann.kind) {
                        MarkupKind.HIGHLIGHT -> drawRect(col.copy(alpha = 0.35f), Offset(left, top), Size(rectW, rectH))
                        MarkupKind.WHITEOUT -> drawRect(Color.White, Offset(left, top), Size(rectW, rectH))
                        MarkupKind.UNDERLINE -> drawLine(col, Offset(left, top + rectH), Offset(left + rectW, top + rectH), strokeWidth = 4f)
                        MarkupKind.STRIKE -> drawLine(col, Offset(left, top + rectH / 2f), Offset(left + rectW, top + rectH / 2f), strokeWidth = 4f)
                    }
                }
                is PdfAnnotation.FreehandPath -> {
                    if (ann.points.size >= 2) {
                        val path = Path().apply {
                            moveTo(ann.points.first().first * w, ann.points.first().second * h)
                            ann.points.drop(1).forEach { lineTo(it.first * w, it.second * h) }
                        }
                        drawPath(path, Color(ann.colorArgb), style = Stroke(width = ann.strokeWidthPt * 2f, cap = StrokeCap.Round))
                    }
                }
                is PdfAnnotation.Shape -> {
                    val x1 = ann.normStartX * w
                    val y1 = ann.normStartY * h
                    val x2 = ann.normEndX * w
                    val y2 = ann.normEndY * h
                    val col = Color(ann.colorArgb)
                    when (ann.kind) {
                        ShapeKind.RECTANGLE -> drawRect(col, Offset(minOf(x1, x2), minOf(y1, y2)), Size(kotlin.math.abs(x2 - x1), kotlin.math.abs(y2 - y1)), style = Stroke(4f))
                        ShapeKind.ELLIPSE -> drawOval(col, Offset(minOf(x1, x2), minOf(y1, y2)), Size(kotlin.math.abs(x2 - x1), kotlin.math.abs(y2 - y1)), style = Stroke(4f))
                        ShapeKind.LINE, ShapeKind.ARROW -> drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = 4f)
                    }
                }
                is PdfAnnotation.TextBox -> {
                    drawCircle(Color(ann.colorArgb), radius = 8f, center = Offset(ann.normX * w, ann.normY * h))
                }
                is PdfAnnotation.BitmapStamp -> {
                    drawRect(
                        Color(0xFFC4501B),
                        topLeft = Offset(ann.normX * w, ann.normY * h),
                        size = Size(ann.normWidth * w, ann.normHeight * h),
                        style = Stroke(3f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfEditTab(
    state: PdfUiState,
    pdfVm: PdfWorkspaceViewModel,
    mainVm: MainViewModel
) {
    val context = LocalContext.current
    var showTextPrompt by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var textDraft by remember { mutableStateOf("") }
    var textBold by remember { mutableStateOf(false) }
    var textItalic by remember { mutableStateOf(false) }
    var showSignatureDialog by remember { mutableStateOf(false) }
    var showWatermarkSheet by remember { mutableStateOf(false) }
    var pendingImageTap by remember { mutableStateOf(false) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragPoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                val f = mainVm.fileHelper.workspaceDir().resolve("stamp_${System.currentTimeMillis()}.png")
                context.contentResolver.openInputStream(uri)?.use { inp -> f.outputStream().use { inp.copyTo(it) } }
                android.graphics.BitmapFactory.decodeFile(f.absolutePath)
            }.getOrNull()?.let { bmp ->
                pdfVm.addAnnotation(
                    PdfAnnotation.BitmapStamp(
                        pageIndex = state.currentPage,
                        normX = 0.25f,
                        normY = 0.25f,
                        normWidth = 0.35f,
                        normHeight = 0.2f,
                        bitmap = bmp
                    )
                )
                mainVm.showToast("Image stamped onto page ${state.currentPage + 1}")
            }
        }
    }

    if (showSignatureDialog) {
        SignaturePadDialog(
            onDismiss = { showSignatureDialog = false },
            onConfirmBitmap = { bmp ->
                showSignatureDialog = false
                pdfVm.addAnnotation(
                    PdfAnnotation.BitmapStamp(
                        pageIndex = state.currentPage,
                        normX = 0.25f,
                        normY = 0.65f,
                        normWidth = 0.36f,
                        normHeight = 0.14f,
                        bitmap = bmp,
                        isSignature = true
                    )
                )
                mainVm.showToast("Signature added to page ${state.currentPage + 1}")
            }
        )
    }

    if (showTextPrompt != null) {
        AlertDialog(
            onDismissRequest = { showTextPrompt = null },
            title = { Text("Add Text Box") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = textDraft,
                        onValueChange = { textDraft = it },
                        label = { Text("Text") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = textBold, onClick = { textBold = !textBold }, label = { Text("Bold") })
                        FilterChip(selected = textItalic, onClick = { textItalic = !textItalic }, label = { Text("Italic") })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val (nx, ny) = showTextPrompt!!
                    if (textDraft.isNotBlank()) {
                        pdfVm.addAnnotation(
                            PdfAnnotation.TextBox(
                                pageIndex = state.currentPage,
                                normX = nx,
                                normY = ny,
                                text = textDraft,
                                isBold = textBold,
                                isItalic = textItalic,
                                colorArgb = state.activeColorArgb
                            )
                        )
                    }
                    textDraft = ""
                    showTextPrompt = null
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showTextPrompt = null }) { Text("Cancel") }
            }
        )
    }

    if (showWatermarkSheet) {
        var wmText by remember { mutableStateOf(state.watermark.text) }
        var hfHeader by remember { mutableStateOf(state.headerFooter.headerText) }
        var hfFooter by remember { mutableStateOf(state.headerFooter.footerText) }
        var includePageNums by remember { mutableStateOf(state.headerFooter.includePageNumbers) }
        var cropPct by remember { mutableStateOf(state.cropConfig.leftPercent.toString()) }

        AlertDialog(
            onDismissRequest = { showWatermarkSheet = false },
            title = { Text("Watermark, Header/Footer & Crop") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = wmText, onValueChange = { wmText = it }, label = { Text("Watermark text (optional)") })
                    OutlinedTextField(value = hfHeader, onValueChange = { hfHeader = it }, label = { Text("Header text") })
                    OutlinedTextField(value = hfFooter, onValueChange = { hfFooter = it }, label = { Text("Footer text") })
                    FilterChip(
                        selected = includePageNums,
                        onClick = { includePageNums = !includePageNums },
                        label = { Text("Add Page Numbers") }
                    )
                    OutlinedTextField(
                        value = cropPct,
                        onValueChange = { cropPct = it.filter { c -> c.isDigit() } },
                        label = { Text("Crop all margins % (0-25)") }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    pdfVm.updateWatermark(state.watermark.copy(text = wmText))
                    pdfVm.updateHeaderFooter(state.headerFooter.copy(headerText = hfHeader, footerText = hfFooter, includePageNumbers = includePageNums))
                    val c = (cropPct.toFloatOrNull() ?: 0f).coerceIn(0f, 25f)
                    pdfVm.updateCrop(state.cropConfig.copy(leftPercent = c, topPercent = c, rightPercent = c, bottomPercent = c))
                    showWatermarkSheet = false
                }) { Text("Save Settings") }
            },
            dismissButton = {
                TextButton(onClick = { showWatermarkSheet = false }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Edit tools strip
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PdfEditTool.entries.forEach { tool ->
                        FilterChip(
                            selected = state.activeEditTool == tool,
                            onClick = {
                                when (tool) {
                                    PdfEditTool.SIGNATURE -> showSignatureDialog = true
                                    PdfEditTool.IMAGE -> imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    else -> pdfVm.setEditTool(tool)
                                }
                            },
                            label = { Text(tool.label) }
                        )
                    }
                    OutlinedButton(onClick = { showWatermarkSheet = true }) {
                        Text("Watermark / Crop")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val swatches = listOf(0xFFC4501B.toInt(), 0xFF1F1A17.toInt(), 0xFFF5D033.toInt(), 0xFF2E7D52.toInt(), 0xFF2B5B84.toInt())
                        swatches.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (state.activeColorArgb == argb) 3.dp else 1.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        shape = CircleShape
                                    )
                                    .clickable { pdfVm.setEditColor(argb) }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            pdfVm.bakeAnnotationsToPdf(
                                onSaved = { newFile ->
                                    mainVm.updateActiveSessionFile(newFile)
                                    mainVm.showToast("All edits baked into PDF!")
                                },
                                onError = { mainVm.showToast(it) }
                            )
                        }
                    ) {
                        Text("Apply Edits")
                    }
                }
            }
        }

        // Interactive page canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp by produceState<Bitmap?>(initialValue = null, state.currentPage, state.currentFile) {
                value = pdfVm.getOrRenderPage(state.currentPage, 1080, false)
            }
            if (bmp != null && !bmp!!.isRecycled) {
                val ratio = bmp!!.width.toFloat() / bmp!!.height.toFloat().coerceAtLeast(1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .clip(RoundedCornerShape(6.dp))
                        .pointerInput(state.activeEditTool, state.currentPage) {
                            detectTapGestures { offset ->
                                if (state.activeEditTool == PdfEditTool.TEXT) {
                                    val nx = (offset.x / size.width).coerceIn(0.05f, 0.9f)
                                    val ny = (offset.y / size.height).coerceIn(0.05f, 0.95f)
                                    showTextPrompt = nx to ny
                                }
                            }
                        }
                        .pointerInput(state.activeEditTool, state.currentPage, state.activeColorArgb) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    dragStart = pos
                                    dragPoints = listOf((pos.x / size.width) to (pos.y / size.height))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                    val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                                    dragPoints = dragPoints + (nx to ny)
                                },
                                onDragEnd = {
                                    val start = dragStart ?: return@detectDragGestures
                                    val last = dragPoints.lastOrNull() ?: return@detectDragGestures
                                    val sx = (start.x / size.width).coerceIn(0f, 1f)
                                    val sy = (start.y / size.height).coerceIn(0f, 1f)
                                    val ex = last.first
                                    val ey = last.second
                                    when (state.activeEditTool) {
                                        PdfEditTool.DRAW -> pdfVm.addAnnotation(
                                            PdfAnnotation.FreehandPath(
                                                pageIndex = state.currentPage,
                                                points = dragPoints,
                                                colorArgb = state.activeColorArgb
                                            )
                                        )
                                        PdfEditTool.HIGHLIGHT -> pdfVm.addAnnotation(
                                            PdfAnnotation.MarkupRect(
                                                pageIndex = state.currentPage,
                                                normLeft = minOf(sx, ex),
                                                normTop = minOf(sy, ey),
                                                normRight = maxOf(sx, ex),
                                                normBottom = maxOf(sy, ey),
                                                kind = MarkupKind.HIGHLIGHT,
                                                colorArgb = 0xFFF5D033.toInt()
                                            )
                                        )
                                        PdfEditTool.UNDERLINE -> pdfVm.addAnnotation(
                                            PdfAnnotation.MarkupRect(
                                                pageIndex = state.currentPage,
                                                normLeft = minOf(sx, ex),
                                                normTop = minOf(sy, ey),
                                                normRight = maxOf(sx, ex),
                                                normBottom = maxOf(sy, ey),
                                                kind = MarkupKind.UNDERLINE,
                                                colorArgb = state.activeColorArgb
                                            )
                                        )
                                        PdfEditTool.STRIKE -> pdfVm.addAnnotation(
                                            PdfAnnotation.MarkupRect(
                                                pageIndex = state.currentPage,
                                                normLeft = minOf(sx, ex),
                                                normTop = minOf(sy, ey),
                                                normRight = maxOf(sx, ex),
                                                normBottom = maxOf(sy, ey),
                                                kind = MarkupKind.STRIKE,
                                                colorArgb = state.activeColorArgb
                                            )
                                        )
                                        PdfEditTool.WHITEOUT -> pdfVm.addAnnotation(
                                            PdfAnnotation.MarkupRect(
                                                pageIndex = state.currentPage,
                                                normLeft = minOf(sx, ex),
                                                normTop = minOf(sy, ey),
                                                normRight = maxOf(sx, ex),
                                                normBottom = maxOf(sy, ey),
                                                kind = MarkupKind.WHITEOUT,
                                                colorArgb = 0xFFFFFFFF.toInt()
                                            )
                                        )
                                        PdfEditTool.RECT -> pdfVm.addAnnotation(
                                            PdfAnnotation.Shape(pageIndex = state.currentPage, kind = ShapeKind.RECTANGLE, normStartX = sx, normStartY = sy, normEndX = ex, normEndY = ey, colorArgb = state.activeColorArgb)
                                        )
                                        PdfEditTool.ELLIPSE -> pdfVm.addAnnotation(
                                            PdfAnnotation.Shape(pageIndex = state.currentPage, kind = ShapeKind.ELLIPSE, normStartX = sx, normStartY = sy, normEndX = ex, normEndY = ey, colorArgb = state.activeColorArgb)
                                        )
                                        PdfEditTool.LINE -> pdfVm.addAnnotation(
                                            PdfAnnotation.Shape(pageIndex = state.currentPage, kind = ShapeKind.LINE, normStartX = sx, normStartY = sy, normEndX = ex, normEndY = ey, colorArgb = state.activeColorArgb)
                                        )
                                        PdfEditTool.ARROW -> pdfVm.addAnnotation(
                                            PdfAnnotation.Shape(pageIndex = state.currentPage, kind = ShapeKind.ARROW, normStartX = sx, normStartY = sy, normEndX = ex, normEndY = ey, colorArgb = state.activeColorArgb)
                                        )
                                        else -> Unit
                                    }
                                    dragStart = null
                                    dragPoints = emptyList()
                                }
                            )
                        }
                ) {
                    Image(
                        bitmap = bmp!!.asImageBitmap(),
                        contentDescription = "Editable PDF Page",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )
                    PdfAnnotationOverlayCanvas(
                        annotations = state.annotations.filter { it.pageIndex == state.currentPage }
                    )
                }
            }
        }

        // Page switcher footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Tap page for Text • Drag for Draw/Highlight/Shapes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { pdfVm.setCurrentPage(state.currentPage - 1) }, enabled = state.currentPage > 0) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous")
                }
                Text("${state.currentPage + 1}/${state.pageCount}", style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = { pdfVm.setCurrentPage(state.currentPage + 1) }, enabled = state.currentPage < state.pageCount - 1) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next")
                }
            }
        }
    }
}
