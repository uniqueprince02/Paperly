package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.DocType
import com.example.model.PptxSlide
import com.example.service.FileHelperService
import com.example.service.TvCastManager
import com.example.ui.components.DocumentPageIndicator
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.FileOptionsTarget
import com.example.ui.components.GlassFloatingPill
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MessageType
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.components.TvCastSheet
import com.example.ui.components.documentPageKeyShortcuts
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.ui.theme.BurntOrange
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val PptReaderCanvasColor = Color(0xFF151618)
private val PptReaderHeaderColor = Color(0xFF1E2023)
private val PptReaderDividerColor = Color(0xFF2B2E33)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PptxWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit,
    onOpenFileOptions: ((FileOptionsTarget) -> Unit)? = null,
    onOpenPaperlyHome: (() -> Unit)? = null
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var slides by remember { mutableStateOf<List<PptxSlide>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeSearchResultPos by remember { mutableIntStateOf(0) }
    var showNotesSheet by remember { mutableStateOf(false) }
    var showCastSheet by remember { mutableStateOf(false) }
    var isPresentationMode by remember { mutableStateOf(false) }
    var presentationStartIdx by remember { mutableIntStateOf(0) }
    val tvCastStatus by TvCastManager.status.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    val currentSlideIndex by remember(slides.size) {
        derivedStateOf {
            if (slides.isEmpty()) 0
            else {
                val layoutInfo = listState.layoutInfo
                val visible = layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) listState.firstVisibleItemIndex.coerceIn(slides.indices)
                else {
                    val mid = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                    visible.minByOrNull { kotlin.math.abs((it.offset + it.size / 2) - mid) }
                        ?.index?.coerceIn(slides.indices)
                        ?: listState.firstVisibleItemIndex.coerceIn(slides.indices)
                }
            }
        }
    }

    val matchingSlideIndices = remember(slides, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) emptyList()
        else slides.mapIndexedNotNull { idx, slide ->
            val hit = slide.title.contains(q, ignoreCase = true) ||
                slide.bodyLines.any { it.contains(q, ignoreCase = true) } ||
                slide.notes.contains(q, ignoreCase = true)
            if (hit) idx else null
        }
    }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val isZoomed = zoomScale > 1.05f
    val currentZoom by rememberUpdatedState(zoomScale)

    BackHandler(enabled = !isPresentationMode) {
        when {
            isZoomed -> {
                zoomScale = 1f
                panOffset = Offset.Zero
            }
            showSearchBar -> {
                showSearchBar = false
                searchQuery = ""
            }
            else -> onNavigateBack()
        }
    }

    LaunchedEffect(session?.id) {
        val file = session?.workingFile ?: return@LaunchedEffect
        isLoading = true
        loadError = null
        zoomScale = 1f
        panOffset = Offset.Zero
        isPresentationMode = false
        showSearchBar = false
        searchQuery = ""
        runCatching {
            mainVm.pptxService.readPptx(file)
        }.onSuccess {
            slides = it
            isLoading = false
        }.onFailure {
            loadError = it.message ?: "Unable to read PPT/PPTX presentation."
            isLoading = false
        }
    }

    val openOrStartTvCast: () -> Unit = {
        if (slides.isNotEmpty()) {
            val activeSlide = if (isPresentationMode) presentationStartIdx else currentSlideIndex
            if (!tvCastStatus.isRunning) {
                val slidesSnapshot = slides
                val docTitle = session?.fileName ?: "Presentation.pptx"
                TvCastManager.startCasting(
                    context = context,
                    title = docTitle,
                    totalPages = slidesSnapshot.size,
                    initialPage = activeSlide,
                    onRemotePageStep = { targetIdx ->
                        val clamped = targetIdx.coerceIn(slidesSnapshot.indices)
                        scope.launch { listState.animateScrollToItem(clamped) }
                    }
                ) { idx ->
                    val target = slidesSnapshot.getOrNull(idx) ?: return@startCasting null
                    val bmp = withContext(Dispatchers.Default) {
                        mainVm.pptxService.renderSlideToBitmap(target, width = 1280)
                    }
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

    LaunchedEffect(tvCastStatus.isRunning, currentSlideIndex, slides.size, session?.fileName) {
        if (tvCastStatus.isRunning && slides.isNotEmpty()) {
            TvCastManager.updateDocumentOrPage(
                title = session?.fileName ?: "Presentation.pptx",
                currentPage = currentSlideIndex,
                totalPages = slides.size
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
            itemNoun = "Slide",
            onRefreshEndpoints = { TvCastManager.refreshEndpoints() },
            onPrevPage = {
                val prev = (currentSlideIndex - 1).coerceAtLeast(0)
                scope.launch { listState.animateScrollToItem(prev) }
                TvCastManager.updateDocumentOrPage(currentPage = prev)
            },
            onNextPage = {
                val next = (currentSlideIndex + 1).coerceAtMost((slides.size - 1).coerceAtLeast(0))
                scope.launch { listState.animateScrollToItem(next) }
                TvCastManager.updateDocumentOrPage(currentPage = next)
            },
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

    if (showRenameDialog) {
        RenameDocumentDialog(
            currentFullName = session?.fileName ?: "Presentation.pptx",
            onConfirm = { newName ->
                showRenameDialog = false
                mainVm.renameActiveSession(newName)
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showNotesSheet && slides.isNotEmpty()) {
        val curSlide = slides.getOrElse(currentSlideIndex) { slides.first() }
        ModalBottomSheet(
            onDismissRequest = { showNotesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = if (isDark) Color(0xFF1F1D1B) else Color(0xFFFAF6F2)
        ) {
            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Slide ${curSlide.index} • Text & Speaker Notes (Hold to select)",
                        style = MaterialTheme.typography.labelLarge,
                        color = BurntOrange,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = curSlide.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (curSlide.bodyLines.isNotEmpty()) {
                        curSlide.bodyLines.forEach { line ->
                            Text("• $line", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (curSlide.notes.isNotBlank()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                        Text(
                            text = "Speaker Notes",
                            style = MaterialTheme.typography.labelLarge,
                            color = BurntOrange,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = curSlide.notes,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }

    if (showExportSheet && slides.isNotEmpty()) {
        val baseName = session?.fileName ?: "presentation.pptx"
        ExportBottomSheet(
            fileName = baseName,
            onDismiss = { showExportSheet = false },
            onSaveCopyAs = {
                mainVm.runTask("Exporting PDF", "Rendering ${slides.size} slide(s)...") {
                    val pdf = mainVm.fileHelper.createTempFile("slides_pdf", "pdf")
                    mainVm.pptxService.exportToPdf(slides, pdf)
                    mainVm.requestSaveAs(
                        pdf,
                        mainVm.reservePaperlyName("pdf").fullFileName,
                        "application/pdf"
                    )
                }
            },
            onShare = {
                val orig = session?.originalFile ?: session?.workingFile
                if (orig != null) {
                    mainVm.shareFile(
                        file = orig,
                        ext = baseName.substringAfterLast('.', "pptx"),
                        exactFileName = baseName
                    )
                }
            },
            extraActions = listOf(
                "Share Slides as PDF" to {
                    mainVm.runTask("Preparing Share", "Rendering slides PDF...") {
                        val pdf = mainVm.fileHelper.createTempFile("slides_share", "pdf")
                        mainVm.pptxService.exportToPdf(slides, pdf)
                        val pdfShareName = FileHelperService.replaceExtensionPreservingBase(baseName, "pdf")
                        mainVm.shareFile(pdf, "pdf", exactFileName = pdfShareName)
                    }
                },
                "Export Slide Images (.zip)" to {
                    mainVm.runTask("Rendering Slides", "Exporting PNG slides to ZIP...") {
                        val reserved = mainVm.reservePaperlyName("zip")
                        val zip = mainVm.fileHelper.createTempFile("slides_png", "zip")
                        mainVm.pptxService.exportSlidesAsZip(slides, zip, entryBaseName = reserved.baseName)
                        mainVm.requestSaveAs(zip, reserved.fullFileName, "application/zip")
                    }
                },
                "Export Text as Markdown (.md)" to {
                    val md = mainVm.fileHelper.createTempFile("slides_text", "md")
                    md.writeText(mainVm.pptxService.exportText(slides, asMarkdown = true))
                    mainVm.requestSaveAs(md, mainVm.reservePaperlyName("md").fullFileName, "text/markdown")
                },
                "Export Notes as Plain Text (.txt)" to {
                    val txt = mainVm.fileHelper.createTempFile("slides_text", "txt")
                    txt.writeText(mainVm.pptxService.exportText(slides, asMarkdown = false))
                    mainVm.requestSaveAs(txt, mainVm.reservePaperlyName("txt").fullFileName, "text/plain")
                }
            ),
            onOpenPaperlyHome = onOpenPaperlyHome
        )
    }

    if (isPresentationMode && slides.isNotEmpty()) {
        FullscreenPresentationDialog(
            slides = slides,
            initialIndex = presentationStartIdx.coerceIn(slides.indices),
            renderBitmap = { slide -> mainVm.pptxService.renderSlideToBitmap(slide) },
            onClose = { endedIndex ->
                val targetIdx = endedIndex.coerceIn(slides.indices)
                isPresentationMode = false
                scope.launch { listState.scrollToItem(targetIdx) }
            }
        )
    }

    Scaffold(
        containerColor = PptReaderCanvasColor,
        contentColor = Color.White,
        topBar = {
            AnimatedVisibility(
                visible = !isZoomed,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PptReaderHeaderColor)
                        .statusBarsPadding()
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val ultraNarrow = maxWidth < 320.dp
                        var showCompactOverflow by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("workspace_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White
                                )
                            }

                            Text(
                                text = session?.fileName ?: "Presentation.pptx",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 4.dp)
                            )

                            if (!ultraNarrow) {
                                IconButton(
                                    onClick = { showSearchBar = !showSearchBar },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("pptx_search_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Search slides",
                                        tint = if (showSearchBar) BurntOrange else Color.White.copy(alpha = 0.9f)
                                    )
                                }

                                IconButton(
                                    onClick = { showNotesSheet = true },
                                    enabled = slides.isNotEmpty(),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("pptx_notes_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Notes,
                                        contentDescription = "Text and speaker notes",
                                        tint = Color.White.copy(alpha = 0.9f)
                                    )
                                }

                                IconButton(
                                    onClick = openOrStartTvCast,
                                    enabled = slides.isNotEmpty(),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("pptx_cast_button")
                                ) {
                                    Icon(
                                        imageVector = if (tvCastStatus.isRunning) Icons.Default.CastConnected else Icons.Default.Cast,
                                        contentDescription = "Cast slides to TV",
                                        tint = if (tvCastStatus.isRunning) BurntOrange else Color.White.copy(alpha = 0.9f)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { showExportSheet = true },
                                enabled = slides.isNotEmpty(),
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("pptx_share_export_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.IosShare,
                                    contentDescription = "Share or export",
                                    tint = Color.White.copy(alpha = 0.9f)
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = {
                                        if (ultraNarrow) {
                                            showCompactOverflow = true
                                        } else {
                                            val s = session
                                            if (onOpenFileOptions != null && s != null) {
                                                onOpenFileOptions(
                                                    FileOptionsTarget(
                                                        displayName = s.fileName,
                                                        docType = DocType.PPTX,
                                                        filePath = s.workingFile.absolutePath,
                                                        uriString = s.sourceUri?.toString(),
                                                        sizeBytes = s.sizeBytes,
                                                        isActiveSession = true
                                                    )
                                                )
                                            } else {
                                                showExportSheet = true
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("pptx_more_options_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreHoriz,
                                        contentDescription = "More options",
                                        tint = Color.White.copy(alpha = 0.9f)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showCompactOverflow,
                                    onDismissRequest = { showCompactOverflow = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Search slides") },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                        onClick = {
                                            showCompactOverflow = false
                                            showSearchBar = !showSearchBar
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Speaker notes") },
                                        enabled = slides.isNotEmpty(),
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null) },
                                        onClick = {
                                            showCompactOverflow = false
                                            showNotesSheet = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (tvCastStatus.isRunning) "TV Cast Controls" else "Cast to TV") },
                                        enabled = slides.isNotEmpty(),
                                        leadingIcon = {
                                            Icon(
                                                if (tvCastStatus.isRunning) Icons.Default.CastConnected else Icons.Default.Cast,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showCompactOverflow = false
                                            openOrStartTvCast()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("File options") },
                                        leadingIcon = { Icon(Icons.Default.MoreHoriz, contentDescription = null) },
                                        onClick = {
                                            showCompactOverflow = false
                                            val s = session
                                            if (onOpenFileOptions != null && s != null) {
                                                onOpenFileOptions(
                                                    FileOptionsTarget(
                                                        displayName = s.fileName,
                                                        docType = DocType.PPTX,
                                                        filePath = s.workingFile.absolutePath,
                                                        uriString = s.sourceUri?.toString(),
                                                        sizeBytes = s.sizeBytes,
                                                        isActiveSession = true
                                                    )
                                                )
                                            } else {
                                                showExportSheet = true
                                            }
                                        }
                                    )
                                    if (onOpenPaperlyHome != null) {
                                        DropdownMenuItem(
                                            text = { Text("Open Paperly Home") },
                                            leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) },
                                            onClick = {
                                                showCompactOverflow = false
                                                onOpenPaperlyHome()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = showSearchBar) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF23262A))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = {
                                    searchQuery = it
                                    activeSearchResultPos = 0
                                },
                                placeholder = { Text("Search text in slides...") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = BurntOrange,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            if (matchingSlideIndices.isNotEmpty()) {
                                val safePos = activeSearchResultPos.coerceIn(matchingSlideIndices.indices)
                                Text(
                                    text = "${safePos + 1}/${matchingSlideIndices.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                IconButton(
                                    onClick = {
                                        val nextPos = (safePos - 1 + matchingSlideIndices.size) % matchingSlideIndices.size
                                        activeSearchResultPos = nextPos
                                        scope.launch { listState.animateScrollToItem(matchingSlideIndices[nextPos]) }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match", tint = Color.White)
                                }
                                IconButton(
                                    onClick = {
                                        val nextPos = (safePos + 1) % matchingSlideIndices.size
                                        activeSearchResultPos = nextPos
                                        scope.launch { listState.animateScrollToItem(matchingSlideIndices[nextPos]) }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match", tint = Color.White)
                                }
                            }
                            IconButton(
                                onClick = {
                                    showSearchBar = false
                                    searchQuery = ""
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close search", tint = Color.White)
                            }
                        }
                    }
                    HorizontalDivider(color = PptReaderDividerColor, thickness = 0.75.dp)
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PptReaderCanvasColor)
                .padding(innerPadding)
        ) {
            when {
                isLoading -> LoadingStateView("Reading presentation slides...")
                loadError != null -> ErrorStateView(loadError!!, onBack = onNavigateBack)
                slides.isEmpty() -> EmptyStateView(
                    Icons.Default.Slideshow,
                    "No slides found",
                    "This presentation has no readable slides."
                )
                else -> {
                    var openGoToDialog by remember { mutableStateOf(false) }
                    var containerW by remember { mutableFloatStateOf(1f) }
                    var containerH by remember { mutableFloatStateOf(1f) }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .documentPageKeyShortcuts(
                                currentZeroBased = currentSlideIndex,
                                totalPages = slides.size,
                                onSelectPageZeroBased = { idx ->
                                    val safeIdx = idx.coerceIn(slides.indices)
                                    scope.launch { listState.animateScrollToItem(safeIdx) }
                                },
                                onOpenGoToDialog = { openGoToDialog = true }
                            )
                            .onSizeChanged {
                                containerW = it.width.toFloat().coerceAtLeast(1f)
                                containerH = it.height.toFloat().coerceAtLeast(1f)
                            }
                            .pointerInput(slides.size) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (currentZoom > 1.05f) {
                                            zoomScale = 1f
                                            panOffset = Offset.Zero
                                        } else {
                                            zoomScale = 2.15f
                                        }
                                    }
                                )
                            }
                            .pointerInput(slides.size) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.count { it.pressed }
                                        val z = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        if (pressed >= 2 || currentZoom > 1.05f) {
                                            val next = (currentZoom * z).coerceIn(1f, 4f)
                                            zoomScale = if (next < 1.03f) 1f else next
                                            if (zoomScale <= 1.05f) {
                                                panOffset = Offset.Zero
                                            } else {
                                                val maxX = containerW * (zoomScale - 1f) / 2f
                                                val maxY = containerH * (zoomScale - 1f) / 2f
                                                panOffset = Offset(
                                                    (panOffset.x + pan.x).coerceIn(-maxX, maxX),
                                                    (panOffset.y + pan.y).coerceIn(-maxY, maxY)
                                                )
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }
                    ) {
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = !isZoomed,
                            contentPadding = PaddingValues(
                                start = 6.dp,
                                end = 6.dp,
                                top = 8.dp,
                                bottom = 76.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                }
                        ) {
                            itemsIndexed(slides, key = { idx, s -> "${s.index}_$idx" }) { idx, slide ->
                                val ratio = (slide.slideWidthPt / slide.slideHeightPt.coerceAtLeast(1f))
                                    .coerceIn(0.4f, 3.0f)
                                val renderedBitmap by produceState<Bitmap?>(initialValue = null, slide) {
                                    value = withContext(Dispatchers.Default) {
                                        mainVm.pptxService.renderSlideToBitmap(slide, width = 1280)
                                    }
                                }
                                val isSearchHighlight = idx in matchingSlideIndices

                                Surface(
                                    color = Color.White,
                                    shape = RoundedCornerShape(2.dp),
                                    shadowElevation = 2.dp,
                                    border = if (isSearchHighlight) {
                                        BorderStroke(2.dp, BurntOrange)
                                    } else null,
                                    modifier = Modifier
                                        .widthIn(max = 760.dp)
                                        .fillMaxWidth()
                                        .aspectRatio(ratio)
                                        .testTag("pptx_slide_card_${slide.index}")
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val bmp = renderedBitmap
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Slide ${slide.index}: ${slide.title}",
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            CircularProgressIndicator(
                                                color = BurntOrange,
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.dp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Compact floating "Present" pill for full-screen slideshow mode
                        AnimatedVisibility(
                            visible = !isZoomed,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 14.dp, bottom = 14.dp)
                        ) {
                            Surface(
                                onClick = {
                                    presentationStartIdx = currentSlideIndex
                                    zoomScale = 1f
                                    panOffset = Offset.Zero
                                    isPresentationMode = true
                                },
                                shape = RoundedCornerShape(99.dp),
                                color = Color(0xCC24262A),
                                contentColor = Color.White,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("pptx_start_presentation_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Start presentation",
                                        tint = BurntOrange,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Present",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        DocumentPageIndicator(
                            currentPageOneBased = currentSlideIndex + 1,
                            totalPages = slides.size,
                            isDark = true,
                            reduceTransparency = a11y.reduceTransparency,
                            reduceMotion = a11y.reduceMotion,
                            externalGoToDialogOpen = openGoToDialog,
                            onDismissExternalGoToDialog = { openGoToDialog = false },
                            onSelectPageZeroBased = { idx ->
                                val safeIdx = idx.coerceIn(slides.indices)
                                scope.launch { listState.animateScrollToItem(safeIdx) }
                            },
                            thumbnailLoader = { zeroIdx ->
                                slides.getOrNull(zeroIdx)?.let {
                                    mainVm.pptxService.renderSlideToBitmap(it, width = 360)
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 6.dp, top = 16.dp, bottom = 16.dp)
                        )
                    }
                }
            }

            if (isZoomed) {
                GlassFloatingPill(
                    text = "${(zoomScale * 100).roundToInt()}% • Reset",
                    isDark = true,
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

@Composable
private fun FullscreenPresentationDialog(
    slides: List<PptxSlide>,
    initialIndex: Int,
    renderBitmap: (PptxSlide) -> Bitmap,
    onClose: (endedIndex: Int) -> Unit
) {
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(slides.indices),
        pageCount = { slides.size }
    )
    val scope = rememberCoroutineScope()
    var showHud by remember { mutableStateOf(true) }
    var showNotesOverlay by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val currentZoom by rememberUpdatedState(zoomScale)
    val isZoomed = zoomScale > 1.05f

    LaunchedEffect(pagerState.currentPage) {
        zoomScale = 1f
        panOffset = Offset.Zero
    }

    Dialog(
        onDismissRequest = { onClose(pagerState.currentPage) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                val controller = WindowInsetsControllerCompat(window, view)
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            onDispose {
                val win = (view.parent as? DialogWindowProvider)?.window
                if (win != null) {
                    WindowInsetsControllerCompat(win, view)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }

        BackHandler {
            if (showNotesOverlay) {
                showNotesOverlay = false
            } else {
                onClose(pagerState.currentPage)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0A09))
                .testTag("pptx_fullscreen_stage")
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isZoomed,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val slide = slides[page]
                val bmp = remember(slide) { renderBitmap(slide) }
                var boxW by remember { mutableFloatStateOf(1f) }
                var boxH by remember { mutableFloatStateOf(1f) }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged {
                            boxW = it.width.toFloat().coerceAtLeast(1f)
                            boxH = it.height.toFloat().coerceAtLeast(1f)
                        }
                        .pointerInput(page) {
                            detectTapGestures(
                                onTap = { showHud = !showHud },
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
                        .pointerInput(page) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.count { it.pressed }
                                    val z = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (pressed >= 2 || currentZoom > 1.05f) {
                                        val next = (currentZoom * z).coerceIn(1f, 4f)
                                        zoomScale = if (next < 1.03f) 1f else next
                                        if (zoomScale <= 1.05f) {
                                            panOffset = Offset.Zero
                                        } else {
                                            val maxX = boxW * (zoomScale - 1f) / 2f
                                            val maxY = boxH * (zoomScale - 1f) / 2f
                                            panOffset = Offset(
                                                (panOffset.x + pan.x).coerceIn(-maxX, maxX),
                                                (panOffset.y + pan.y).coerceIn(-maxY, maxY)
                                            )
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Fullscreen Slide ${slide.index}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (page == pagerState.currentPage) {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                }
                            }
                    )
                }
            }

            // Top HUD
            AnimatedVisibility(
                visible = showHud,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    contentColor = Color.White,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { onClose(pagerState.currentPage) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pptx_exit_fullscreen_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Exit presentation", tint = Color.White)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Slide ${pagerState.currentPage + 1} of ${slides.size}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = slides.getOrNull(pagerState.currentPage)?.title.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { showNotesOverlay = !showNotesOverlay },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Notes,
                                contentDescription = "Speaker notes",
                                tint = if (showNotesOverlay) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                    }
                }
            }

            // Speaker Notes Overlay Card in Fullscreen
            AnimatedVisibility(
                visible = showNotesOverlay,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 88.dp)
            ) {
                val curSlide = slides.getOrNull(pagerState.currentPage)
                Surface(
                    color = Color(0xFF1A1816).copy(alpha = 0.92f),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SelectionContainer {
                        Column(
                            modifier = Modifier
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Speaker Notes",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            val notesText = curSlide?.notes?.takeIf { it.isNotBlank() }
                                ?: curSlide?.bodyLines?.joinToString("\n• ", prefix = "• ")?.takeIf { it.length > 2 }
                                ?: "No speaker notes for this slide."
                            Text(
                                text = notesText,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            // Bottom HUD
            AnimatedVisibility(
                visible = showHud,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    contentColor = Color.White,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (pagerState.currentPage > 0) {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                }
                            },
                            enabled = pagerState.currentPage > 0,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Previous slide",
                                tint = if (pagerState.currentPage > 0) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                        }

                        LinearProgressIndicator(
                            progress = { (pagerState.currentPage + 1).toFloat() / slides.size.coerceAtLeast(1) },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )

                        IconButton(
                            onClick = {
                                if (pagerState.currentPage < slides.lastIndex) {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                }
                            },
                            enabled = pagerState.currentPage < slides.lastIndex,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Next slide",
                                tint = if (pagerState.currentPage < slides.lastIndex) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }
        }
    }
}
