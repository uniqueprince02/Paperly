package com.example.ui.screens

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WrapText
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.DocType
import com.example.model.RichBlock
import com.example.model.RichBlockType
import com.example.service.FileHelperService
import com.example.service.TvCastManager
import com.example.ui.components.DocumentPageIndicator
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.GlassFloatingPill
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MessageType
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.components.ShareUnsavedChoiceSheet
import com.example.ui.components.TvCastSheet
import com.example.ui.components.UnsavedChangesDialog
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.components.documentPageKeyShortcuts
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.liquidGlassSurface
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun TextCodeWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit,
    onOpenPaperlyHome: (() -> Unit)? = null
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()
    val scope = rememberCoroutineScope()

    var content by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var isDirty by remember { mutableStateOf(false) }
    var isEditMode by remember { mutableStateOf(true) }
    var startedAsBlankDoc by remember { mutableStateOf(false) }

    // TXT Document Page Viewer states
    var horizontalMode by remember { mutableStateOf(false) }
    var fitLandscape by remember { mutableStateOf(false) }
    var showViewerSearch by remember { mutableStateOf(false) }
    var viewerSearchQuery by remember { mutableStateOf("") }
    var currentSearchHitIdx by remember { mutableIntStateOf(0) }

    // Editor states
    var wordWrap by remember { mutableStateOf(true) }
    var showPreview by remember { mutableStateOf(false) }
    var showFindReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var jsonStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showShareChoiceSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var openGoToDialog by remember { mutableStateOf(false) }
    var showCastSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val castScope = rememberCoroutineScope()
    val tvCastStatus by TvCastManager.status.collectAsStateWithLifecycle()

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var htmlBaseScale by remember { mutableFloatStateOf(0f) }
    var htmlWebView by remember { mutableStateOf<WebView?>(null) }
    val currentZoom by rememberUpdatedState(zoomScale)
    val isZoomed = zoomScale > 1.05f

    val undoStack = remember { ArrayDeque<String>() }
    val redoStack = remember { ArrayDeque<String>() }

    val docType = session?.docType ?: DocType.TXT

    LaunchedEffect(session?.id) {
        val file = session?.workingFile ?: return@LaunchedEffect
        isLoading = true
        isDirty = false
        zoomScale = 1f
        htmlBaseScale = 0f
        showViewerSearch = false
        viewerSearchQuery = ""
        currentSearchHitIdx = 0
        horizontalMode = false
        fitLandscape = false
        val loadedText = runCatching { file.readText() }.getOrDefault("")
        content = loadedText
        val name = session?.fileName.orEmpty()
        val isBlankTxt = docType == DocType.TXT && loadedText.isBlank() &&
            (name.startsWith("Untitled", ignoreCase = true) || name.startsWith("New_", ignoreCase = true))
        startedAsBlankDoc = isBlankTxt
        isEditMode = (docType != DocType.TXT) || isBlankTxt
        isLoading = false
        if (docType == DocType.JSON) {
            val res = mainVm.textCodeService.validateAndFormatJson(content, minify = false)
            jsonStatus = res.isValid to res.message
        }
    }

    fun updateContent(newVal: String) {
        if (newVal != content) {
            undoStack.addLast(content)
            if (undoStack.size > 50) undoStack.removeFirst()
            redoStack.clear()
            content = newVal
            isDirty = true
        }
    }

    val handleBack: () -> Unit = {
        when {
            docType == DocType.TXT && isEditMode && !startedAsBlankDoc -> {
                zoomScale = 1f
                isEditMode = false
            }
            isDirty -> showUnsavedDialog = true
            else -> onNavigateBack()
        }
    }
    BackHandler(onBack = handleBack)

    val ext = when (docType) {
        DocType.MD -> "md"
        DocType.JSON -> "json"
        DocType.HTML -> "html"
        else -> "txt"
    }
    val baseName = session?.fileName ?: "note.$ext"

    val exportAsPdf: () -> Unit = {
        mainVm.runTask("Converting to PDF", "Formatting text...") {
            val out = mainVm.fileHelper.createTempFile("text_pdf", "pdf")
            val blocks = content.lines().map { line ->
                when {
                    line.startsWith("# ") -> RichBlock(type = RichBlockType.HEADING_1, text = line.drop(2), isBold = true, fontSizeSp = 22)
                    line.startsWith("## ") -> RichBlock(type = RichBlockType.HEADING_2, text = line.drop(3), isBold = true, fontSizeSp = 18)
                    else -> RichBlock(text = line, fontSizeSp = 14)
                }
            }
            mainVm.docxService.exportToPdf(blocks, out)
            mainVm.requestSaveAs(out, mainVm.reservePaperlyName("pdf").fullFileName, "application/pdf")
        }
    }

    val shareOriginalText: () -> Unit = {
        val orig = session?.originalFile ?: session?.workingFile
        if (orig != null) {
            mainVm.shareFile(orig, ext, exactFileName = baseName)
        }
    }

    val shareEditedText: () -> Unit = {
        val out = mainVm.fileHelper.createTempFile("share", ext)
        out.writeText(content)
        mainVm.shareFile(out, ext, exactFileName = baseName)
    }

    val shareTextFile: () -> Unit = {
        val working = session?.workingFile
        when {
            !isDirty && working != null -> mainVm.shareFile(working, ext, exactFileName = baseName)
            isDirty && session?.sourceUri != null -> showShareChoiceSheet = true
            else -> shareEditedText()
        }
    }

    if (showShareChoiceSheet) {
        ShareUnsavedChoiceSheet(
            fileName = baseName,
            onDismiss = { showShareChoiceSheet = false },
            onShareOriginal = shareOriginalText,
            onShareEdited = shareEditedText
        )
    }

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            onDiscard = { showUnsavedDialog = false; onNavigateBack() },
            onKeepEditing = { showUnsavedDialog = false }
        )
    }

    if (showRenameDialog) {
        RenameDocumentDialog(
            currentFullName = baseName,
            onConfirm = { newName ->
                showRenameDialog = false
                mainVm.renameActiveSession(newName)
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showExportSheet) {
        ExportBottomSheet(
            fileName = baseName,
            onDismiss = { showExportSheet = false },
            onSaveCopyAs = {
                val out = mainVm.fileHelper.createTempFile("text", ext)
                out.writeText(content)
                mainVm.requestSaveAs(out, mainVm.reservePaperlyName(ext).fullFileName, FileHelperService.mimeForExtension(ext))
            },
            onShare = shareTextFile,
            extraActions = listOf(
                "Convert to PDF" to exportAsPdf,
                "Convert to DOCX" to {
                    mainVm.runTask("Converting to DOCX", "Packaging Word file...") {
                        val out = mainVm.fileHelper.createTempFile("text_docx", "docx")
                        val blocks = content.lines().map { line ->
                            when {
                                line.startsWith("# ") -> RichBlock(type = RichBlockType.HEADING_1, text = line.drop(2), isBold = true, fontSizeSp = 22)
                                line.startsWith("## ") -> RichBlock(type = RichBlockType.HEADING_2, text = line.drop(3), isBold = true, fontSizeSp = 18)
                                else -> RichBlock(text = line, fontSizeSp = 14)
                            }
                        }
                        mainVm.docxService.writeDocx(blocks, out)
                        mainVm.requestSaveAs(out, mainVm.reservePaperlyName("docx").fullFileName, FileHelperService.mimeForExtension("docx"))
                    }
                }
            ),
            onOpenPaperlyHome = onOpenPaperlyHome
        )
    }

    // Paginate TXT content cleanly into A4 document pages
    val txtPages = remember(content, fitLandscape) {
        if (docType == DocType.TXT) {
            paginateTextForDocumentView(
                content = content,
                maxCharsPerLine = if (fitLandscape) 98 else 74,
                maxLinesPerPage = if (fitLandscape) 38 else 46
            )
        } else {
            emptyList()
        }
    }

    val searchMatchingPages = remember(txtPages, viewerSearchQuery) {
        if (viewerSearchQuery.isBlank()) {
            emptyList()
        } else {
            txtPages.mapIndexedNotNull { idx, pageText ->
                if (pageText.contains(viewerSearchQuery, ignoreCase = true)) idx else null
            }
        }
    }

    val openOrStartTvCast: () -> Unit = {
        castScope.launch {
            if (!tvCastStatus.isRunning) {
                val castPdf = java.io.File(context.cacheDir, "text_cast_${session?.id ?: "active"}.pdf")
                val blocks = content.lines().map { line ->
                    when {
                        line.startsWith("# ") -> RichBlock(type = RichBlockType.HEADING_1, text = line.drop(2), isBold = true, fontSizeSp = 22)
                        line.startsWith("## ") -> RichBlock(type = RichBlockType.HEADING_2, text = line.drop(3), isBold = true, fontSizeSp = 18)
                        else -> RichBlock(text = line, fontSizeSp = 14)
                    }
                }
                val count = runCatching {
                    mainVm.docxService.exportToPdf(blocks, castPdf)
                    mainVm.pdfService.getPageCount(castPdf).coerceAtLeast(1)
                }.getOrElse { err ->
                    mainVm.showToast(err.message ?: "Unable to prepare document for TV Cast.", MessageType.ERROR)
                    return@launch
                }
                TvCastManager.startCasting(
                    context = context,
                    title = baseName,
                    totalPages = count,
                    initialPage = 0
                ) { idx ->
                    val bmp = mainVm.pdfService.renderPageBitmap(castPdf, idx, targetWidthPx = 1440)
                    try {
                        TvCastManager.bitmapToPngBytes(bmp)
                    } finally {
                        bmp.recycle()
                    }
                }
            } else {
                TvCastManager.refreshEndpoints()
            }
            showCastSheet = true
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
            itemNoun = "Page",
            onRefreshEndpoints = { TvCastManager.refreshEndpoints() },
            onPrevPage = { TvCastManager.stepPage(-1) },
            onNextPage = { TvCastManager.stepPage(1) },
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
                    if (!isEditMode && docType == DocType.TXT) {
                        TxtViewerTopBar(
                            fileName = session?.fileName ?: "Document.txt",
                            sizeBytes = content.toByteArray().size.toLong(),
                            isDirty = isDirty,
                            isCasting = tvCastStatus.isRunning,
                            isDark = isDark,
                            reduceTransparency = a11y.reduceTransparency,
                            onBack = handleBack,
                            onRenameClick = { showRenameDialog = true },
                            onCastClick = openOrStartTvCast,
                            onPdfExport = exportAsPdf,
                            onMoreExport = { showExportSheet = true }
                        )
                    } else {
                        WorkspaceTopBar(
                            fileName = session?.fileName ?: "Text File",
                            sizeBytes = content.toByteArray().size.toLong(),
                            isDirty = isDirty,
                            onBack = handleBack,
                            canUndo = undoStack.isNotEmpty(),
                            canRedo = redoStack.isNotEmpty(),
                            onUndo = {
                                undoStack.removeLastOrNull()?.let { prev ->
                                    redoStack.addLast(content)
                                    content = prev
                                }
                            },
                            onRedo = {
                                redoStack.removeLastOrNull()?.let { next ->
                                    undoStack.addLast(content)
                                    content = next
                                }
                            },
                            onRenameClick = { showRenameDialog = true },
                            isCasting = tvCastStatus.isRunning,
                            onCastClick = openOrStartTvCast,
                            onExportClick = { showExportSheet = true }
                        )
                    }
                }
            },
            bottomBar = {
                AnimatedVisibility(
                    visible = !isEditMode && docType == DocType.TXT && !isLoading && !isZoomed,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    TxtViewerBottomBar(
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        horizontalMode = horizontalMode,
                        fitLandscape = fitLandscape,
                        searchOpen = showViewerSearch,
                        onToggleOrientationLayout = { horizontalMode = !horizontalMode },
                        onToggleLandscape = { fitLandscape = !fitLandscape },
                        onToggleSearch = {
                            showViewerSearch = !showViewerSearch
                            if (!showViewerSearch) {
                                viewerSearchQuery = ""
                                currentSearchHitIdx = 0
                            }
                        },
                        onEdit = {
                            zoomScale = 1f
                            isEditMode = true
                        },
                        onShare = shareTextFile
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isLoading) {
                    LoadingStateView("Loading file...")
                } else if (!isEditMode && docType == DocType.TXT) {
                    // --- Clean Paginated Document Viewer for .txt files ---
                    val listState = rememberLazyListState()
                    val pagerState = rememberPagerState(
                        initialPage = 0,
                        pageCount = { txtPages.size.coerceAtLeast(1) }
                    )

                    val activePageIndex by remember(horizontalMode) {
                        derivedStateOf {
                            if (horizontalMode) {
                                pagerState.currentPage.coerceIn(0, (txtPages.size - 1).coerceAtLeast(0))
                            } else {
                                listState.firstVisibleItemIndex.coerceIn(0, (txtPages.size - 1).coerceAtLeast(0))
                            }
                        }
                    }

                    LaunchedEffect(viewerSearchQuery, searchMatchingPages) {
                        currentSearchHitIdx = 0
                        val target = searchMatchingPages.firstOrNull() ?: return@LaunchedEffect
                        if (horizontalMode) {
                            pagerState.animateScrollToPage(target)
                        } else {
                            listState.animateScrollToItem(target)
                        }
                    }

                    fun jumpToTxtPageZeroBased(idx: Int) {
                        val safeIdx = idx.coerceIn(0, (txtPages.size - 1).coerceAtLeast(0))
                        scope.launch {
                            if (horizontalMode) {
                                pagerState.animateScrollToPage(safeIdx)
                            } else {
                                listState.animateScrollToItem(safeIdx)
                            }
                        }
                    }

                    fun jumpToMatch(delta: Int) {
                        if (searchMatchingPages.isEmpty()) return
                        val nextIdx = (currentSearchHitIdx + delta + searchMatchingPages.size) % searchMatchingPages.size
                        currentSearchHitIdx = nextIdx
                        jumpToTxtPageZeroBased(searchMatchingPages[nextIdx])
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .documentPageKeyShortcuts(
                                currentZeroBased = activePageIndex,
                                totalPages = txtPages.size,
                                onSelectPageZeroBased = ::jumpToTxtPageZeroBased,
                                onOpenGoToDialog = { openGoToDialog = true }
                            )
                    ) {
                        AnimatedVisibility(
                            visible = showViewerSearch && !isZoomed,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Surface(
                                color = glassBarContainerColor(isDark, a11y.reduceTransparency),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = viewerSearchQuery,
                                            onValueChange = { viewerSearchQuery = it },
                                            placeholder = { Text("Search in document...") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (viewerSearchQuery.isNotBlank()) {
                                            val hitStatus = if (searchMatchingPages.isEmpty()) {
                                                "0 hits"
                                            } else {
                                                "${currentSearchHitIdx + 1}/${searchMatchingPages.size}"
                                            }
                                            Text(hitStatus, style = MaterialTheme.typography.labelMedium)
                                        }
                                        IconButton(
                                            onClick = { jumpToMatch(-1) },
                                            enabled = searchMatchingPages.isNotEmpty()
                                        ) {
                                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match")
                                        }
                                        IconButton(
                                            onClick = { jumpToMatch(1) },
                                            enabled = searchMatchingPages.isNotEmpty()
                                        ) {
                                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match")
                                        }
                                        IconButton(onClick = {
                                            showViewerSearch = false
                                            viewerSearchQuery = ""
                                            currentSearchHitIdx = 0
                                        }) {
                                            Icon(Icons.Default.Close, contentDescription = "Close search")
                                        }
                                    }
                                    HorizontalDivider(color = glassBarHairlineColor(isDark))
                                }
                            }
                        }

                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(
                                    if (isDark) Color(0xFF141416) else Color(0xFFF2F3F5)
                                )
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            zoomScale = if (currentZoom > 1.05f) 1f else 2f
                                        }
                                    )
                                }
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        do {
                                            val event = awaitPointerEvent()
                                            if (event.changes.count { it.pressed } >= 2) {
                                                val z = event.calculateZoom()
                                                if (z != 1f) {
                                                    val next = (currentZoom * z).coerceIn(1f, 3f)
                                                    zoomScale = if (next < 1.03f) 1f else next
                                                    event.changes.forEach { it.consume() }
                                                }
                                            }
                                        } while (event.changes.any { it.pressed })
                                    }
                                }
                        ) {
                            val viewportWidth = maxWidth
                            val pageWidth = ((viewportWidth - if (fitLandscape) 8.dp else 16.dp) * zoomScale)
                                .coerceAtLeast(viewportWidth - 16.dp)

                            if (horizontalMode) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(if (isZoomed) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                                ) {
                                    HorizontalPager(
                                        state = pagerState,
                                        userScrollEnabled = !isZoomed,
                                        contentPadding = PaddingValues(horizontal = if (fitLandscape) 4.dp else 8.dp, vertical = 10.dp),
                                        pageSpacing = 12.dp,
                                        modifier = Modifier
                                            .width(if (isZoomed) pageWidth + 16.dp else viewportWidth)
                                            .fillMaxHeight()
                                    ) { pageIdx ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .verticalScroll(rememberScrollState()),
                                            contentAlignment = Alignment.TopCenter
                                        ) {
                                            TxtDocumentPageCard(
                                                pageText = txtPages[pageIdx],
                                                searchQuery = viewerSearchQuery,
                                                pageWidth = pageWidth,
                                                fitLandscape = fitLandscape
                                            )
                                        }
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(if (isZoomed) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        contentPadding = PaddingValues(
                                            horizontal = if (fitLandscape) 4.dp else 8.dp,
                                            vertical = 12.dp
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(if (isZoomed) pageWidth + 16.dp else viewportWidth)
                                            .fillMaxHeight()
                                    ) {
                                        itemsIndexed(txtPages, key = { idx, _ -> idx }) { _, pageText ->
                                            TxtDocumentPageCard(
                                                pageText = pageText,
                                                searchQuery = viewerSearchQuery,
                                                pageWidth = pageWidth,
                                                fitLandscape = fitLandscape
                                            )
                                        }
                                    }
                                }
                            }

                            // Floating top-left dark pill page counter (e.g., 1/6)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF2B2B30).copy(alpha = 0.88f),
                                contentColor = Color.White,
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 14.dp, top = 16.dp)
                                    .testTag("txt_page_counter_pill")
                            ) {
                                Text(
                                    text = "${activePageIndex + 1}/${txtPages.size.coerceAtLeast(1)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }

                            DocumentPageIndicator(
                                currentPageOneBased = activePageIndex + 1,
                                totalPages = txtPages.size,
                                isDark = isDark,
                                reduceMotion = a11y.reduceMotion,
                                reduceTransparency = a11y.reduceTransparency,
                                onSelectPageZeroBased = ::jumpToTxtPageZeroBased,
                                externalGoToDialogOpen = openGoToDialog,
                                onDismissExternalGoToDialog = { openGoToDialog = false }
                            )

                            if (isZoomed) {
                                GlassFloatingPill(
                                    text = "${(zoomScale * 100).roundToInt()}% • Reset",
                                    isDark = isDark,
                                    reduceTransparency = a11y.reduceTransparency,
                                    onClick = { zoomScale = 1f },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .statusBarsPadding()
                                        .padding(14.dp)
                                )
                            }
                        }
                    }
                } else {
                    // --- Full Editor / Code / Preview Mode ---
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                    ) {
                        AnimatedVisibility(
                            visible = !isZoomed,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(glassBarContainerColor(isDark, a11y.reduceTransparency))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (docType == DocType.TXT && !startedAsBlankDoc) {
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                zoomScale = 1f
                                                isEditMode = false
                                            },
                                            label = { Text("View Pages") },
                                            leadingIcon = {
                                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                            },
                                            modifier = Modifier.testTag("txt_switch_to_page_view_button")
                                        )
                                    }
                                    FilterChip(
                                        selected = wordWrap,
                                        onClick = { wordWrap = !wordWrap },
                                        label = { Text("Wrap") },
                                        leadingIcon = { Icon(Icons.Default.WrapText, contentDescription = null) }
                                    )
                                    FilterChip(
                                        selected = showFindReplace,
                                        onClick = { showFindReplace = !showFindReplace },
                                        label = { Text("Find & Replace") },
                                        leadingIcon = { Icon(Icons.Default.FindReplace, contentDescription = null) }
                                    )
                                    if (docType == DocType.MD || docType == DocType.HTML) {
                                        FilterChip(
                                            selected = showPreview,
                                            onClick = {
                                                showPreview = !showPreview
                                                zoomScale = 1f
                                                htmlBaseScale = 0f
                                            },
                                            label = { Text(if (showPreview) "Edit Code" else "Live Preview") },
                                            leadingIcon = { Icon(Icons.Default.Preview, contentDescription = null) }
                                        )
                                    }
                                    if (docType == DocType.JSON) {
                                        OutlinedButton(onClick = {
                                            val res = mainVm.textCodeService.validateAndFormatJson(content, minify = false)
                                            jsonStatus = res.isValid to res.message
                                            res.formatted?.let { updateContent(it) }
                                        }) {
                                            Icon(Icons.Default.Code, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Prettify")
                                        }
                                        OutlinedButton(onClick = {
                                            val res = mainVm.textCodeService.validateAndFormatJson(content, minify = true)
                                            jsonStatus = res.isValid to res.message
                                            res.formatted?.let { updateContent(it) }
                                        }) {
                                            Text("Minify")
                                        }
                                    }
                                }

                                if (showFindReplace) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = findQuery,
                                            onValueChange = { findQuery = it },
                                            placeholder = { Text("Find (${mainVm.textCodeService.countOccurrences(content, findQuery, caseSensitive)})") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = replaceQuery,
                                            onValueChange = { replaceQuery = it },
                                            placeholder = { Text("Replace") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        FilterChip(selected = caseSensitive, onClick = { caseSensitive = !caseSensitive }, label = { Text("Aa") })
                                        Button(onClick = {
                                            val (replaced, hits) = mainVm.textCodeService.findAndReplace(content, findQuery, replaceQuery, caseSensitive)
                                            updateContent(replaced)
                                            mainVm.showToast("Replaced $hits match(es)")
                                        }) { Text("All") }
                                    }
                                }

                                jsonStatus?.let { (valid, msg) ->
                                    Surface(
                                        color = if (valid) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            msg,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }

                                HorizontalDivider(color = glassBarHairlineColor(isDark))
                            }
                        }

                        if (showPreview && docType == DocType.HTML) {
                            AndroidView(
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        this.settings.javaScriptEnabled = false
                                        this.settings.builtInZoomControls = true
                                        this.settings.displayZoomControls = false
                                        this.settings.useWideViewPort = true
                                        this.settings.loadWithOverviewMode = true
                                        webViewClient = object : WebViewClient() {
                                            override fun onScaleChanged(view: WebView?, oldScale: Float, newScale: Float) {
                                                if (htmlBaseScale <= 0f) {
                                                    htmlBaseScale = oldScale.coerceAtLeast(0.1f)
                                                }
                                                val ratio = (newScale / htmlBaseScale).coerceIn(1f, 4f)
                                                zoomScale = if (ratio < 1.04f) 1f else ratio
                                            }
                                        }
                                        htmlWebView = this
                                    }
                                },
                                update = { webView ->
                                    htmlWebView = webView
                                    webView.loadDataWithBaseURL(null, content, "text/html", "UTF-8", null)
                                },
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )
                        } else {
                            val pinchModifier = Modifier.pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        if (event.changes.count { it.pressed } >= 2) {
                                            val z = event.calculateZoom()
                                            val next = (currentZoom * z).coerceIn(1f, 2.8f)
                                            zoomScale = if (next < 1.03f) 1f else next
                                            event.changes.forEach { it.consume() }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }

                            if (showPreview && docType == DocType.MD) {
                                MarkdownPreviewPane(
                                    content = content,
                                    zoomScale = zoomScale,
                                    isDark = isDark,
                                    reduceTransparency = a11y.reduceTransparency,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .then(pinchModifier)
                                )
                            } else {
                                val lines = content.lines().ifEmpty { listOf("") }
                                val syntaxVisual = remember(docType, isDark) {
                                    VisualTransformation { text ->
                                        TransformedText(
                                            mainVm.textCodeService.highlightSyntax(text.text, docType, isDark),
                                            OffsetMapping.Identity
                                        )
                                    }
                                }
                                val fontSp = (13f * zoomScale).sp
                                val lineHeightSp = (20f * zoomScale).sp
                                val editScrollState = rememberScrollState()
                                val editTotalPages = ((lines.size - 1) / 46 + 1).coerceAtLeast(1)
                                val editCurrentPage = if (editScrollState.maxValue > 0 && editTotalPages > 1) {
                                    ((editScrollState.value.toFloat() / editScrollState.maxValue.toFloat()) * (editTotalPages - 1)).roundToInt() + 1
                                } else 1

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .documentPageKeyShortcuts(
                                            currentZeroBased = editCurrentPage - 1,
                                            totalPages = editTotalPages,
                                            onSelectPageZeroBased = { pageIdx ->
                                                if (editTotalPages > 1 && editScrollState.maxValue > 0) {
                                                    val frac = pageIdx.toFloat() / (editTotalPages - 1).toFloat()
                                                    val targetY = (frac * editScrollState.maxValue).roundToInt()
                                                    scope.launch { editScrollState.animateScrollTo(targetY) }
                                                }
                                            },
                                            onOpenGoToDialog = { openGoToDialog = true }
                                        )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(pinchModifier)
                                            .verticalScroll(editScrollState)
                                            .padding(10.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .liquidGlassSurface(
                                                    isDark = isDark,
                                                    reduceTransparency = a11y.reduceTransparency,
                                                    cornerRadius = 12.dp,
                                                    elevation = 2.dp
                                                )
                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            lines.indices.forEach { i ->
                                                Text(
                                                    text = "${i + 1}",
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = fontSp,
                                                    lineHeight = lineHeightSp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        val editorModifier = if (wordWrap) {
                                            Modifier.weight(1f).padding(vertical = 8.dp)
                                        } else {
                                            Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(vertical = 8.dp)
                                        }
                                        BasicTextField(
                                            value = content,
                                            onValueChange = {
                                                updateContent(it)
                                                if (docType == DocType.JSON) {
                                                    val res = mainVm.textCodeService.validateAndFormatJson(it, minify = false)
                                                    jsonStatus = res.isValid to res.message
                                                }
                                            },
                                            textStyle = TextStyle(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = fontSp,
                                                lineHeight = lineHeightSp,
                                                color = MaterialTheme.colorScheme.onBackground
                                            ),
                                            visualTransformation = syntaxVisual,
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = editorModifier
                                        )
                                    }

                                    if (editTotalPages > 1) {
                                        DocumentPageIndicator(
                                            currentPageOneBased = editCurrentPage,
                                            totalPages = editTotalPages,
                                            isDark = isDark,
                                            reduceMotion = a11y.reduceMotion,
                                            reduceTransparency = a11y.reduceTransparency,
                                            onSelectPageZeroBased = { pageIdx ->
                                                if (editScrollState.maxValue > 0) {
                                                    val frac = pageIdx.toFloat() / (editTotalPages - 1).toFloat()
                                                    val targetY = (frac * editScrollState.maxValue).roundToInt()
                                                    scope.launch { editScrollState.animateScrollTo(targetY) }
                                                }
                                            },
                                            externalGoToDialogOpen = openGoToDialog,
                                            onDismissExternalGoToDialog = { openGoToDialog = false }
                                        )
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
                                    if (showPreview && docType == DocType.HTML) {
                                        htmlWebView?.let { wv ->
                                            while (wv.zoomOut()) { /* reset */ }
                                        }
                                    }
                                    zoomScale = 1f
                                },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .padding(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TxtDocumentPageCard(
    pageText: String,
    searchQuery: String,
    pageWidth: androidx.compose.ui.unit.Dp,
    fitLandscape: Boolean
) {
    val pageRatio = if (fitLandscape) 1.08f else 1.414f
    val fontSizeSp = ((pageWidth.value * if (fitLandscape) 0.024f else 0.0255f)).coerceIn(8.5f, 16f).sp
    val lineHeightSp = ((pageWidth.value * if (fitLandscape) 0.032f else 0.034f)).coerceIn(12f, 22f).sp
    val padH = (pageWidth.value * 0.072f).coerceIn(18f, 38f).dp
    val padV = (pageWidth.value * 0.078f).coerceIn(20f, 40f).dp

    val highlighted = remember(pageText, searchQuery) {
        highlightSearchMatches(pageText, searchQuery)
    }

    Card(
        shape = RoundedCornerShape(4.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White,
            contentColor = Color(0xFF1A1B1E)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .width(pageWidth)
            .heightIn(min = pageWidth * pageRatio)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = pageWidth * pageRatio)
        ) {
            // Subtle L-shaped print-margin corner crop marks (matching document page aesthetic)
            Canvas(modifier = Modifier.matchParentSize()) {
                val insetX = padH.toPx() * 0.62f
                val insetY = padV.toPx() * 0.56f
                val arm = 12.dp.toPx()
                val stroke = 1.dp.toPx()
                val markColor = Color(0xFFD5D9DF)

                // Top-left
                drawLine(markColor, Offset(insetX, insetY), Offset(insetX + arm, insetY), stroke)
                drawLine(markColor, Offset(insetX, insetY), Offset(insetX, insetY + arm), stroke)
                // Top-right
                drawLine(markColor, Offset(size.width - insetX, insetY), Offset(size.width - insetX - arm, insetY), stroke)
                drawLine(markColor, Offset(size.width - insetX, insetY), Offset(size.width - insetX, insetY + arm), stroke)
                // Bottom-left
                drawLine(markColor, Offset(insetX, size.height - insetY), Offset(insetX + arm, size.height - insetY), stroke)
                drawLine(markColor, Offset(insetX, size.height - insetY), Offset(insetX, size.height - insetY - arm), stroke)
                // Bottom-right
                drawLine(markColor, Offset(size.width - insetX, size.height - insetY), Offset(size.width - insetX - arm, size.height - insetY), stroke)
                drawLine(markColor, Offset(size.width - insetX, size.height - insetY), Offset(size.width - insetX, size.height - insetY - arm), stroke)
            }

            SelectionContainer {
                Text(
                    text = highlighted,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = fontSizeSp,
                    lineHeight = lineHeightSp,
                    color = Color(0xFF1A1B1E),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = padH, vertical = padV)
                )
            }
        }
    }
}

private fun highlightSearchMatches(text: String, query: String): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        var startIndex = 0
        while (startIndex < text.length) {
            val found = text.indexOf(query, startIndex = startIndex, ignoreCase = true)
            if (found < 0) break
            addStyle(
                style = SpanStyle(
                    background = Color(0xFFFFD54F),
                    color = Color(0xFF1A1A1A),
                    fontWeight = FontWeight.SemiBold
                ),
                start = found,
                end = found + query.length
            )
            startIndex = found + query.length.coerceAtLeast(1)
        }
    }
}

internal fun paginateTextForDocumentView(
    content: String,
    maxCharsPerLine: Int = 74,
    maxLinesPerPage: Int = 46
): List<String> {
    if (content.isEmpty()) return listOf("")
    val normalized = content.replace("\r\n", "\n").replace("\r", "\n").replace("\t", "    ")
    val wrappedLines = mutableListOf<String>()

    for (rawLine in normalized.split('\n')) {
        if (rawLine.isEmpty()) {
            wrappedLines.add("")
            continue
        }
        var remaining = rawLine
        while (remaining.length > maxCharsPerLine) {
            val cutArea = remaining.substring(0, maxCharsPerLine + 1)
            val spaceIdx = cutArea.lastIndexOf(' ')
            val breakAt = if (spaceIdx > maxCharsPerLine / 2) spaceIdx else maxCharsPerLine
            wrappedLines.add(remaining.substring(0, breakAt).trimEnd())
            remaining = remaining.substring(breakAt).trimStart(' ')
        }
        wrappedLines.add(remaining)
    }

    if (wrappedLines.isEmpty()) return listOf("")
    return wrappedLines
        .chunked(maxLinesPerPage)
        .map { it.joinToString("\n") }
}

@Composable
private fun TxtViewerTopBar(
    fileName: String,
    sizeBytes: Long,
    isDirty: Boolean,
    isCasting: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onBack: () -> Unit,
    onRenameClick: () -> Unit,
    onCastClick: () -> Unit,
    onPdfExport: () -> Unit,
    onMoreExport: () -> Unit
) {
    val bg = glassBarContainerColor(isDark = isDark, reduceTransparency = reduceTransparency)
    val hairline = glassBarHairlineColor(isDark = isDark)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("txt_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = FileHelperService.formatBytes(sizeBytes) + if (isDirty) " • Edited" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            IconButton(
                onClick = onRenameClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("txt_rename_button")
            ) {
                Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename file")
            }
            IconButton(
                onClick = onCastClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("txt_cast_button")
            ) {
                Icon(
                    imageVector = if (isCasting) Icons.Default.CastConnected else Icons.Default.Cast,
                    contentDescription = "Cast document to TV",
                    tint = if (isCasting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onPdfExport,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("txt_quick_pdf_button")
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = "Export as PDF")
            }
            IconButton(
                onClick = onMoreExport,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("txt_more_export_button")
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = "Save or Export options")
            }
        }
        HorizontalDivider(color = hairline)
    }
}

@Composable
private fun TxtViewerBottomBar(
    isDark: Boolean,
    reduceTransparency: Boolean,
    horizontalMode: Boolean,
    fitLandscape: Boolean,
    searchOpen: Boolean,
    onToggleOrientationLayout: () -> Unit,
    onToggleLandscape: () -> Unit,
    onToggleSearch: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit
) {
    val bg = glassBarContainerColor(isDark = isDark, reduceTransparency = reduceTransparency)
    val hairline = glassBarHairlineColor(isDark = isDark)
    Surface(
        color = bg,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = hairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TxtBottomActionItem(
                    icon = if (horizontalMode) Icons.Default.ViewStream else Icons.Default.ViewCarousel,
                    label = if (horizontalMode) "Vertical" else "Horizontal",
                    selected = horizontalMode,
                    onClick = onToggleOrientationLayout,
                    modifier = Modifier.weight(1f).testTag("txt_horizontal_action")
                )
                TxtBottomActionItem(
                    icon = if (fitLandscape) Icons.Default.FitScreen else Icons.Default.ScreenRotation,
                    label = if (fitLandscape) "Page Fit" else "Landscape",
                    selected = fitLandscape,
                    onClick = onToggleLandscape,
                    modifier = Modifier.weight(1f).testTag("txt_landscape_action")
                )
                TxtBottomActionItem(
                    icon = Icons.Default.Search,
                    label = "Search",
                    selected = searchOpen,
                    onClick = onToggleSearch,
                    modifier = Modifier.weight(1f).testTag("txt_search_action")
                )
                TxtBottomActionItem(
                    icon = Icons.Default.Edit,
                    label = "Edit",
                    selected = false,
                    onClick = onEdit,
                    modifier = Modifier.weight(1f).testTag("txt_edit_action")
                )
                TxtBottomActionItem(
                    icon = Icons.Default.Share,
                    label = "Share",
                    selected = false,
                    onClick = onShare,
                    modifier = Modifier.weight(1f).testTag("txt_share_action")
                )
            }
        }
    }
}

@Composable
private fun TxtBottomActionItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
private fun MarkdownPreviewPane(
    content: String,
    zoomScale: Float,
    isDark: Boolean,
    reduceTransparency: Boolean,
    modifier: Modifier = Modifier
) {
    SelectionContainer {
        Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content.lines().forEach { line ->
                when {
                    line.startsWith("# ") -> Text(
                        line.drop(2),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = (26f * zoomScale).sp),
                        fontWeight = FontWeight.Bold
                    )
                    line.startsWith("## ") -> Text(
                        line.drop(3),
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = (21f * zoomScale).sp),
                        fontWeight = FontWeight.SemiBold
                    )
                    line.startsWith("### ") -> Text(
                        line.drop(4),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = (18f * zoomScale).sp),
                        fontWeight = FontWeight.SemiBold
                    )
                    line.startsWith("> ") -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                cornerRadius = 14.dp,
                                tintColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                            )
                    ) {
                        Text(
                            line.drop(2),
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = (14f * zoomScale).sp)
                        )
                    }
                    line.startsWith("- ") || line.startsWith("* ") -> Text(
                        "•  ${line.drop(2)}",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = (16f * zoomScale).sp)
                    )
                    else -> Text(
                        line,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = (16f * zoomScale).sp)
                    )
                }
            }
        }
    }
}
