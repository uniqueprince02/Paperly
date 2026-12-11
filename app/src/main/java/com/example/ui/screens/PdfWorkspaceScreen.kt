package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pageview
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.DocType
import com.example.model.OcrLanguage
import com.example.model.PdfAnnotation
import com.example.model.PdfEditTool
import com.example.model.PdfWorkspaceTab
import com.example.service.TvCastManager
import com.example.ui.components.DocumentPageIndicator
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.FileOptionsTarget
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MessageType
import com.example.ui.components.PdfPasswordDialog
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.components.ShareUnsavedChoiceSheet
import com.example.ui.components.TvCastSheet
import com.example.ui.components.UnsavedChangesDialog
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.components.documentPageKeyShortcuts
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.ui.theme.BurntOrange
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.PdfFitCalculator
import com.example.viewmodel.PdfFitMode
import com.example.viewmodel.PdfUiState
import com.example.viewmodel.PdfWorkspaceViewModel
import com.example.viewmodel.PdfWorkspaceViewModelFactory
import com.example.viewmodel.RenameTargetInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun PdfWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit,
    onOpenFileOptions: ((FileOptionsTarget, (PdfWorkspaceTab) -> Unit) -> Unit)? = null,
    onOpenPaperlyHome: (() -> Unit)? = null
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val pdfVm: PdfWorkspaceViewModel = viewModel(
        factory = PdfWorkspaceViewModelFactory(mainVm.pdfService, mainVm.fileHelper, mainVm.prefsRepo)
    )
    val state by pdfVm.state.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()

    LaunchedEffect(session?.id) {
        session?.let { s ->
            pdfVm.loadPdf(s.workingFile, s.fileName)
            when (mainVm.consumePendingPdfInitialTab()) {
                "EDIT" -> pdfVm.selectTab(PdfWorkspaceTab.EDIT)
                "ANNOTATE" -> pdfVm.selectTab(PdfWorkspaceTab.ANNOTATE)
                "PAGES" -> pdfVm.selectTab(PdfWorkspaceTab.PAGES)
                "TEXT" -> pdfVm.selectTab(PdfWorkspaceTab.TEXT)
                "SIGN" -> {
                    pdfVm.selectTab(PdfWorkspaceTab.EDIT)
                    pdfVm.setEditTool(PdfEditTool.SIGNATURE)
                }
                "COMPRESS" -> pdfVm.selectTab(PdfWorkspaceTab.COMPRESS)
                "PROTECT" -> pdfVm.selectTab(PdfWorkspaceTab.PROTECT)
                else -> Unit
            }
        }
    }

    val isProtectedDoc = session?.isProtectedPdf == true ||
        state.isPasswordProtected ||
        state.securityInspection.isEncrypted
    LaunchedEffect(isProtectedDoc) {
        mainVm.setViewingProtectedPdf(isProtectedDoc)
    }

    var showExportSheet by remember { mutableStateOf(false) }
    var showShareChoiceSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    var viewerSearchVisible by remember { mutableStateOf(false) }
    var viewerThumbsVisible by remember { mutableStateOf(false) }
    var viewerToolbarVisible by remember { mutableStateOf(true) }
    var showCastSheet by remember { mutableStateOf(false) }
    val castContext = LocalContext.current
    val tvCastStatus by TvCastManager.status.collectAsStateWithLifecycle()

    val displayFileName = session?.fileName?.ifBlank { null } ?: state.fileName.ifBlank { "PDF Document" }
    val hasPendingPdfEdits = session?.isDirty == true ||
        state.annotations.isNotEmpty() ||
        state.watermark.text.isNotBlank() ||
        state.headerFooter.headerText.isNotBlank() ||
        state.headerFooter.footerText.isNotBlank() ||
        state.cropConfig.leftPercent > 0f ||
        state.cropConfig.rightPercent > 0f ||
        state.cropConfig.topPercent > 0f ||
        state.cropConfig.bottomPercent > 0f

    val performSharePdf: () -> Unit = {
        val currentFile = state.currentFile ?: session?.workingFile
        if (currentFile != null) {
            if (hasPendingPdfEdits && session?.sourceUri != null) {
                showShareChoiceSheet = true
            } else if (hasPendingPdfEdits) {
                pdfVm.bakeEditsToTempCopy(
                    onReady = { bakedFile ->
                        mainVm.shareFile(bakedFile, "pdf", exactFileName = displayFileName)
                    },
                    onError = { msg -> mainVm.showToast(msg, com.example.ui.components.MessageType.ERROR) }
                )
            } else {
                mainVm.shareFile(currentFile, "pdf", exactFileName = displayFileName)
            }
        }
    }

    val openPdfFileOptions: () -> Unit = {
        val s = session
        val f = state.currentFile ?: s?.workingFile
        val origF = s?.originalFile ?: f
        if (onOpenFileOptions != null && (f != null || s != null)) {
            val target = FileOptionsTarget(
                displayName = displayFileName,
                docType = DocType.PDF,
                filePath = f?.absolutePath,
                inspectionFilePath = origF?.absolutePath,
                uriString = s?.sourceUri?.toString(),
                sizeBytes = f?.length() ?: s?.sizeBytes ?: 0L,
                lastModifiedMs = f?.lastModified() ?: System.currentTimeMillis(),
                isActiveSession = true,
                isPasswordProtected = isProtectedDoc,
                hasRestrictions = state.securityInspection.hasRestrictions,
                supportsPrint = state.canPrint
            )
            onOpenFileOptions(target) { requestedTab ->
                pdfVm.selectTab(requestedTab)
            }
        } else {
            showExportSheet = true
        }
    }

    val openOrStartTvCast: () -> Unit = {
        val pdfFile = state.currentFile ?: session?.workingFile
        val pages = state.pageCount
        if (pdfFile != null && pages > 0) {
            if (!tvCastStatus.isRunning) {
                TvCastManager.startCasting(
                    context = castContext,
                    title = displayFileName,
                    totalPages = pages,
                    initialPage = state.currentPage,
                    onRemotePageStep = { targetIdx ->
                        pdfVm.setCurrentPage(targetIdx.coerceIn(0, (pages - 1).coerceAtLeast(0)))
                    }
                ) { idx ->
                    val bmp = mainVm.pdfService.renderPageBitmap(
                        file = pdfFile,
                        pageIndex = idx,
                        targetWidthPx = 1440,
                        darkReadingMode = false
                    )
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

    LaunchedEffect(tvCastStatus.isRunning, state.currentPage, state.pageCount, displayFileName) {
        if (tvCastStatus.isRunning && state.pageCount > 0) {
            TvCastManager.updateDocumentOrPage(
                title = displayFileName,
                currentPage = state.currentPage,
                totalPages = state.pageCount
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            TvCastManager.stopCasting()
            mainVm.setViewingProtectedPdf(false)
        }
    }

    if (showCastSheet) {
        TvCastSheet(
            status = tvCastStatus,
            itemNoun = "Page",
            onRefreshEndpoints = { TvCastManager.refreshEndpoints() },
            onPrevPage = {
                val prev = (state.currentPage - 1).coerceAtLeast(0)
                pdfVm.setCurrentPage(prev)
                TvCastManager.updateDocumentOrPage(currentPage = prev)
            },
            onNextPage = {
                val next = (state.currentPage + 1).coerceAtMost((state.pageCount - 1).coerceAtLeast(0))
                pdfVm.setCurrentPage(next)
                TvCastManager.updateDocumentOrPage(currentPage = next)
            },
            onToggleBlankScreen = { TvCastManager.toggleBlankScreen() },
            onToggleExternalDisplay = {
                if (!TvCastManager.toggleExternalDisplayMirror(castContext) &&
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

    val handleBack = {
        when {
            state.activeTab == PdfWorkspaceTab.EDIT || state.activeTab == PdfWorkspaceTab.ANNOTATE -> {
                pdfVm.selectTab(PdfWorkspaceTab.VIEW)
            }
            session?.isDirty == true || state.annotations.isNotEmpty() -> {
                showUnsavedDialog = true
            }
            else -> {
                onNavigateBack()
            }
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
        val renameInfo = RenameTargetInfo(
            currentName = displayFileName,
            filePath = (state.currentFile ?: session?.workingFile)?.absolutePath,
            uriString = session?.sourceUri?.toString(),
            recentSizeBytes = session?.sizeBytes ?: 0L,
            isActiveSession = true
        )
        RenameDocumentDialog(
            currentFullName = displayFileName,
            existingNames = mainVm.existingNamesForRename(renameInfo),
            onConfirm = { newName ->
                showRenameDialog = false
                mainVm.renameActiveSession(newName)
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (state.isPasswordProtected) {
        PdfPasswordDialog(
            fileName = displayFileName,
            errorText = state.passwordError,
            cooldownActive = state.passwordCooldownActive,
            isDark = isDark,
            reduceTransparency = a11y.reduceTransparency,
            hideInRecentsAndScreenshots = settings.hideProtectedPdfsInRecentsAndScreenshots,
            onUnlock = { pwd ->
                pdfVm.unlockWithPassword(pwd) { unlocked ->
                    mainVm.updateActiveSessionUnlockedTemp(unlocked, stillProtected = true)
                }
            },
            onCancel = onNavigateBack
        )
    }

    if (state.showOwnerUnlockDialog) {
        PdfPasswordDialog(
            fileName = displayFileName,
            errorText = state.ownerUnlockError,
            title = "Remove PDF restrictions",
            confirmLabel = "Unlock",
            isDark = isDark,
            reduceTransparency = a11y.reduceTransparency,
            hideInRecentsAndScreenshots = settings.hideProtectedPdfsInRecentsAndScreenshots,
            onUnlock = { pwd ->
                pdfVm.unlockOwnerRestrictions(pwd) { unlocked ->
                    mainVm.updateActiveSessionUnlockedTemp(unlocked, stillProtected = false)
                    mainVm.showToast("PDF restrictions removed")
                }
            },
            onCancel = { pdfVm.dismissOwnerUnlockDialog() }
        )
    }

    if (showShareChoiceSheet) {
        val currentFile = state.currentFile ?: session?.workingFile
        if (currentFile != null) {
            ShareUnsavedChoiceSheet(
                fileName = displayFileName,
                onDismiss = { showShareChoiceSheet = false },
                onShareOriginal = {
                    val original = session?.originalFile ?: currentFile
                    mainVm.shareFile(original, "pdf", exactFileName = displayFileName)
                },
                onShareEdited = {
                    pdfVm.bakeEditsToTempCopy(
                        onReady = { bakedFile ->
                            mainVm.shareFile(bakedFile, "pdf", exactFileName = displayFileName)
                        },
                        onError = { msg -> mainVm.showToast(msg, com.example.ui.components.MessageType.ERROR) }
                    )
                }
            )
        }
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
                onShare = { performSharePdf() },
                onOpenPaperlyHome = onOpenPaperlyHome
            )
        }
    }

    val isImmersiveZoomed = state.activeTab == PdfWorkspaceTab.VIEW &&
        state.fitMode == PdfFitMode.CUSTOM &&
        state.zoomScale > 1.05f
    val showViewerBar = state.activeTab == PdfWorkspaceTab.VIEW
    val usesOwnBottomBar = state.activeTab == PdfWorkspaceTab.EDIT || state.activeTab == PdfWorkspaceTab.ANNOTATE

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
                    if (showViewerBar) {
                        PdfViewerTopBar(
                            fileName = displayFileName,
                            isDirty = hasPendingPdfEdits,
                            searchActive = viewerSearchVisible,
                            thumbsActive = viewerThumbsVisible,
                            isCasting = tvCastStatus.isRunning,
                            isDark = isDark,
                            reduceTransparency = a11y.reduceTransparency,
                            onBack = handleBack,
                            onToggleSearch = { viewerSearchVisible = !viewerSearchVisible },
                            onToggleThumbs = { viewerThumbsVisible = !viewerThumbsVisible },
                            onCastClick = openOrStartTvCast,
                            onOpenMore = openPdfFileOptions
                        )
                    } else {
                        val canUndoRedoTab = state.activeTab == PdfWorkspaceTab.EDIT || state.activeTab == PdfWorkspaceTab.ANNOTATE
                        WorkspaceTopBar(
                            fileName = displayFileName,
                            sizeBytes = state.currentFile?.length() ?: session?.sizeBytes ?: 0L,
                            isDirty = session?.isDirty == true || state.annotations.isNotEmpty(),
                            onBack = handleBack,
                            canUndo = state.canUndo,
                            canRedo = state.canRedo,
                            onUndo = if (canUndoRedoTab) ({ pdfVm.undoAnnotation() }) else null,
                            onRedo = if (canUndoRedoTab) ({ pdfVm.redoAnnotation() }) else null,
                            onRenameClick = { showRenameDialog = true },
                            isCasting = tvCastStatus.isRunning,
                            onCastClick = openOrStartTvCast,
                            onExportClick = { showExportSheet = true }
                        )
                    }
                }
            },
            bottomBar = {
                if (!usesOwnBottomBar) {
                    BoxWithConstraints {
                        if (maxWidth < 720.dp) {
                            if (showViewerBar) {
                                AnimatedVisibility(
                                    visible = !isImmersiveZoomed && viewerToolbarVisible,
                                    enter = if (a11y.reduceMotion) fadeIn() else slideInVertically(tween(200)) { it } + fadeIn(tween(150)),
                                    exit = if (a11y.reduceMotion) fadeOut() else slideOutVertically(tween(200)) { it } + fadeOut(tween(150))
                                ) {
                                    PdfViewerBottomToolbar(
                                        horizontalPaging = state.horizontalPaging,
                                        canEdit = state.canEdit,
                                        canAnnotate = state.canAnnotate,
                                        isDark = isDark,
                                        reduceTransparency = a11y.reduceTransparency,
                                        onToggleHorizontal = {
                                            pdfVm.toggleHorizontalPaging()
                                        },
                                        onEditClick = {
                                            if (state.canEdit) {
                                                pdfVm.selectTab(PdfWorkspaceTab.EDIT)
                                            } else {
                                                mainVm.showToast("Editing is restricted by PDF permissions.")
                                                pdfVm.openOwnerUnlockDialog()
                                            }
                                        },
                                        onAnnotateClick = {
                                            if (state.canAnnotate) {
                                                pdfVm.selectTab(PdfWorkspaceTab.ANNOTATE)
                                            } else {
                                                mainVm.showToast("Annotating is restricted by PDF permissions.")
                                                pdfVm.openOwnerUnlockDialog()
                                            }
                                        },
                                        onManageClick = {
                                            if (state.canEdit) {
                                                pdfVm.selectTab(PdfWorkspaceTab.PAGES)
                                            } else {
                                                mainVm.showToast("Page management is restricted by PDF permissions.")
                                                pdfVm.openOwnerUnlockDialog()
                                            }
                                        },
                                        onShareClick = performSharePdf
                                    )
                                }
                            } else {
                                AnimatedVisibility(
                                    visible = !isImmersiveZoomed,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    Surface(
                                        color = glassBarContainerColor(isDark, a11y.reduceTransparency),
                                        tonalElevation = 0.dp,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                                            HorizontalDivider(color = glassBarHairlineColor(isDark))
                                            ScrollableTabRow(
                                                selectedTabIndex = PdfWorkspaceTab.entries.indexOf(state.activeTab).coerceAtLeast(0),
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

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        if (!state.isLoading && !state.isPasswordProtected && state.securityInspection.hasRestrictions) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pdf_restrictions_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    val blockedSummary = buildList {
                                        if (!state.canPrint) add("Print")
                                        if (!state.canCopy) add("Copy")
                                        if (!state.canEdit) add("Edit")
                                        if (!state.canAnnotate) add("Annotate")
                                    }.joinToString(", ")
                                    Text(
                                        text = if (blockedSummary.isNotBlank()) "Restricted: $blockedSummary" else "Permissions protected",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { pdfVm.openOwnerUnlockDialog() },
                                        modifier = Modifier.testTag("pdf_banner_remove_restrictions")
                                    ) {
                                        Text("Remove restrictions")
                                    }
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                    PdfWorkspaceTab.VIEW -> PdfViewTab(
                                        state = state,
                                        pdfVm = pdfVm,
                                        mainVm = mainVm,
                                        defaultOcrLanguage = settings.defaultOcrLanguage,
                                        isDark = isDark,
                                        reduceTransparency = a11y.reduceTransparency,
                                        showSearch = viewerSearchVisible,
                                        showThumbs = viewerThumbsVisible,
                                        onToggleToolbar = { viewerToolbarVisible = !viewerToolbarVisible },
                                        onToolbarVisibleChange = { visible -> viewerToolbarVisible = visible }
                                    )
                                    PdfWorkspaceTab.PAGES -> PdfPagesTab(state, pdfVm, mainVm)
                                    PdfWorkspaceTab.EDIT -> if (!state.canEdit) {
                                        PdfPermissionRestrictedView(
                                            actionName = "Editing PDF",
                                            reason = "Modifying content is restricted by this PDF's owner permissions.",
                                            onUnlockRestrictions = { pdfVm.openOwnerUnlockDialog() }
                                        )
                                    } else {
                                        PdfEditModeView(
                                            state = state,
                                            pdfVm = pdfVm,
                                            mainVm = mainVm,
                                            hasSeenCoachMark = settings.hasSeenPdfEditCoachMark,
                                            isDark = isDark,
                                            reduceTransparency = a11y.reduceTransparency,
                                            reduceMotion = a11y.reduceMotion,
                                            onDoneToViewer = { pdfVm.selectTab(PdfWorkspaceTab.VIEW) }
                                        )
                                    }
                                    PdfWorkspaceTab.ANNOTATE -> if (!state.canAnnotate) {
                                        PdfPermissionRestrictedView(
                                            actionName = "Annotating PDF",
                                            reason = "Adding annotations is restricted by this PDF's owner permissions.",
                                            onUnlockRestrictions = { pdfVm.openOwnerUnlockDialog() }
                                        )
                                    } else {
                                        PdfAnnotateModeView(
                                            state = state,
                                            pdfVm = pdfVm,
                                            mainVm = mainVm,
                                            isDark = isDark,
                                            reduceTransparency = a11y.reduceTransparency,
                                            onDoneToViewer = { pdfVm.selectTab(PdfWorkspaceTab.VIEW) }
                                        )
                                    }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfViewerTopBar(
    fileName: String,
    isDirty: Boolean,
    searchActive: Boolean,
    thumbsActive: Boolean,
    isCasting: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onBack: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleThumbs: () -> Unit,
    onCastClick: () -> Unit,
    onOpenMore: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(glassBarContainerColor(isDark, reduceTransparency))
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            ),
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("workspace_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Home")
                }
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isDirty) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(BurntOrange)
                        )
                    }
                }
            },
            actions = {
                IconButton(
                    onClick = onCastClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pdf_viewer_cast_button")
                ) {
                    Icon(
                        imageVector = if (isCasting) Icons.Default.CastConnected else Icons.Default.Cast,
                        contentDescription = "Cast PDF to TV",
                        tint = if (isCasting) BurntOrange else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onToggleSearch,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pdf_viewer_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search text in PDF",
                        tint = if (searchActive) BurntOrange else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onToggleThumbs,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pdf_viewer_thumbs_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.GridView,
                        contentDescription = "Page thumbnails",
                        tint = if (thumbsActive) BurntOrange else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onOpenMore,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pdf_viewer_more_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More file options"
                    )
                }
            }
        )
        HorizontalDivider(color = glassBarHairlineColor(isDark))
    }
}

@Composable
private fun PdfViewerBottomToolbar(
    horizontalPaging: Boolean,
    canEdit: Boolean,
    canAnnotate: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onToggleHorizontal: () -> Unit,
    onEditClick: () -> Unit,
    onAnnotateClick: () -> Unit,
    onManageClick: () -> Unit,
    onShareClick: () -> Unit
) {
    Surface(
        color = glassBarContainerColor(isDark, reduceTransparency),
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pdf_viewer_bottom_toolbar")
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = glassBarHairlineColor(isDark))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ViewerToolbarButton(
                    icon = if (horizontalPaging) Icons.Default.ViewStream else Icons.Default.SwapHoriz,
                    label = if (horizontalPaging) "Vertical" else "Horizontal",
                    active = horizontalPaging,
                    testTag = "pdf_toolbar_horizontal",
                    onClick = onToggleHorizontal
                )
                ViewerToolbarButton(
                    icon = Icons.Default.Edit,
                    label = "Edit",
                    active = false,
                    dimmed = !canEdit,
                    testTag = "pdf_toolbar_edit",
                    onClick = onEditClick
                )
                ViewerToolbarButton(
                    icon = Icons.Default.Draw,
                    label = "Annotate",
                    active = false,
                    dimmed = !canAnnotate,
                    testTag = "pdf_toolbar_annotate",
                    onClick = onAnnotateClick
                )
                ViewerToolbarButton(
                    icon = Icons.Default.GridView,
                    label = "Manage",
                    active = false,
                    dimmed = !canEdit,
                    testTag = "pdf_toolbar_manage",
                    onClick = onManageClick
                )
                ViewerToolbarButton(
                    icon = Icons.Default.Share,
                    label = "Share",
                    active = false,
                    testTag = "pdf_toolbar_share",
                    onClick = onShareClick
                )
            }
        }
    }
}

@Composable
private fun ViewerToolbarButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    dimmed: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    val tint = if (active) BurntOrange else MaterialTheme.colorScheme.onSurface
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .alpha(if (dimmed) 0.45f else 1f)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1
        )
    }
}

private fun iconForPdfTab(tab: PdfWorkspaceTab): ImageVector = when (tab) {
    PdfWorkspaceTab.VIEW -> Icons.Default.ViewDay
    PdfWorkspaceTab.PAGES -> Icons.Default.GridView
    PdfWorkspaceTab.EDIT -> Icons.Default.Edit
    PdfWorkspaceTab.ANNOTATE -> Icons.Default.Draw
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
    defaultOcrLanguage: OcrLanguage,
    isDark: Boolean,
    reduceTransparency: Boolean,
    showSearch: Boolean,
    showThumbs: Boolean,
    onToggleToolbar: () -> Unit,
    onToolbarVisibleChange: (Boolean) -> Unit
) {
    val a11y = rememberGlassAccessibilityPrefs()
    val context = LocalContext.current
    val density = LocalDensity.current
    var showJumpDialog by remember { mutableStateOf(false) }
    var showMoreToolsMenu by remember { mutableStateOf(false) }
    var isProgrammaticJump by remember { mutableStateOf(false) }
    var selectTextPageIdx by remember { mutableStateOf<Int?>(null) }
    var ocrBusy by remember { mutableStateOf(false) }
    var viewportWidthDp by remember { mutableStateOf(360f) }
    var viewportHeightDp by remember { mutableStateOf(640f) }
    val listState = rememberLazyListState()
    val pagerState = rememberPagerState(
        initialPage = state.currentPage.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0)),
        pageCount = { state.pageCount.coerceAtLeast(1) }
    )
    val horizScroll = rememberScrollState()
    val singleVertScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val isZoomed = state.fitMode == PdfFitMode.CUSTOM && state.zoomScale > 1.05f
    val currentGeom = state.pageGeometries.getOrNull(state.currentPage)
    val currentDisplayDp = PdfFitCalculator.computeDisplaySizeDp(
        geometry = currentGeom,
        fitMode = state.fitMode,
        viewportWidthDp = viewportWidthDp,
        viewportHeightDp = viewportHeightDp,
        customZoomScale = state.zoomScale
    )
    val currentRelativeZoom by rememberUpdatedState(currentDisplayDp.relativeToFitWidth)
    val currentFitMode by rememberUpdatedState(state.fitMode)

    // Auto-hide bottom toolbar on downward scroll; reveal on upward scroll
    val autoHideScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y < -12f) {
                    onToolbarVisibleChange(false)
                } else if (consumed.y > 12f) {
                    onToolbarVisibleChange(true)
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(listState, state.continuousScroll, state.horizontalPaging, isProgrammaticJump) {
        if (!state.continuousScroll || state.horizontalPaging) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { visibleIdx ->
                if (!isProgrammaticJump && visibleIdx in 0 until state.pageCount && visibleIdx != state.currentPage) {
                    pdfVm.setCurrentPage(visibleIdx)
                }
            }
    }

    LaunchedEffect(pagerState, state.horizontalPaging, isProgrammaticJump) {
        if (!state.horizontalPaging) return@LaunchedEffect
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (!isProgrammaticJump && settled in 0 until state.pageCount && settled != state.currentPage) {
                    pdfVm.setCurrentPage(settled)
                }
            }
    }

    LaunchedEffect(state.currentPage, state.horizontalPaging) {
        if (state.horizontalPaging && pagerState.currentPage != state.currentPage && state.currentPage in 0 until state.pageCount) {
            isProgrammaticJump = true
            try {
                pagerState.scrollToPage(state.currentPage)
            } finally {
                isProgrammaticJump = false
            }
        }
    }

    val jumpToPageZeroBased: (Int) -> Unit = { idx ->
        val safeIdx = idx.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
        pdfVm.setCurrentPage(safeIdx)
        if (state.horizontalPaging) {
            scope.launch {
                isProgrammaticJump = true
                try {
                    pagerState.animateScrollToPage(safeIdx)
                } finally {
                    isProgrammaticJump = false
                }
            }
        } else if (state.continuousScroll) {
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
                    if (!state.canCopy) {
                        Text(
                            "Copying text is restricted by this PDF's owner permissions. Enter the permissions password to remove restrictions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (ocrBusy) {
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
                if (!state.canCopy) {
                    Button(onClick = {
                        selectTextPageIdx = null
                        pdfVm.openOwnerUnlockDialog()
                    }) {
                        Text("Remove restrictions")
                    }
                } else if (pageText.isNotBlank()) {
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
                                    mainVm.showToast(it.message ?: "OCR failed", com.example.ui.components.MessageType.ERROR)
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
        // Quick reading options bar + Search + Thumbnails — hides smoothly when zoomed in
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
                            if (!state.horizontalPaging) {
                                FilterChip(
                                    selected = state.continuousScroll,
                                    onClick = { pdfVm.toggleContinuousScroll() },
                                    label = { Text(if (state.continuousScroll) "Scroll" else "Single") },
                                    leadingIcon = { Icon(Icons.Default.ViewStream, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                            }
                            FilterChip(
                                selected = state.fitMode == PdfFitMode.FIT_WIDTH,
                                onClick = { pdfVm.selectFitMode(PdfFitMode.FIT_WIDTH) },
                                label = { Text("Fit Width", maxLines = 1) },
                                leadingIcon = { Icon(Icons.Default.FitScreen, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("pdf_fit_width_chip")
                            )
                            FilterChip(
                                selected = state.fitMode == PdfFitMode.FIT_PAGE,
                                onClick = { pdfVm.selectFitMode(PdfFitMode.FIT_PAGE) },
                                label = { Text("Fit Page", maxLines = 1) },
                                leadingIcon = { Icon(Icons.Default.Pageview, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("pdf_fit_page_chip")
                            )
                            FilterChip(
                                selected = state.darkReadingMode,
                                onClick = { pdfVm.toggleDarkReadingMode() },
                                label = { Text("Dark Read", maxLines = 1) },
                                leadingIcon = { Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            FilterChip(
                                selected = selectTextPageIdx != null,
                                onClick = { selectTextPageIdx = state.currentPage },
                                label = { Text("Select Text", maxLines = 1) },
                                leadingIcon = { Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            Box {
                                FilterChip(
                                    selected = showMoreToolsMenu,
                                    onClick = { showMoreToolsMenu = true },
                                    label = { Text("Tools", maxLines = 1) },
                                    leadingIcon = { Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp)) }
                                )
                                DropdownMenu(
                                    expanded = showMoreToolsMenu,
                                    onDismissRequest = { showMoreToolsMenu = false }
                                ) {
                                    val session = mainVm.activeSession.value
                                    val isProtected = session?.isProtectedPdf == true || state.securityInspection.isEncrypted
                                    if (isProtected) {
                                        DropdownMenuItem(
                                            text = { Text("Unlock PDF") },
                                            leadingIcon = { Icon(Icons.Default.LockOpen, contentDescription = null) },
                                            onClick = {
                                                showMoreToolsMenu = false
                                                if (state.securityInspection.hasRestrictions && session?.isProtectedPdf != true) {
                                                    pdfVm.openOwnerUnlockDialog()
                                                } else {
                                                    val orig = session?.originalFile ?: state.currentFile
                                                    mainVm.openUnlockToolForTarget(
                                                        displayName = session?.fileName ?: state.fileName.ifBlank { "document.pdf" },
                                                        filePath = orig?.absolutePath,
                                                        uriString = session?.sourceUri?.toString(),
                                                        isActiveSession = true
                                                    )
                                                }
                                            }
                                        )
                                    }
                                    listOf(
                                        PdfWorkspaceTab.FORMS,
                                        PdfWorkspaceTab.TEXT,
                                        PdfWorkspaceTab.COMPRESS,
                                        PdfWorkspaceTab.PROTECT,
                                        PdfWorkspaceTab.CONVERT
                                    ).forEach { tab ->
                                        DropdownMenuItem(
                                            text = { Text(tab.label) },
                                            leadingIcon = { Icon(iconForPdfTab(tab), contentDescription = null) },
                                            onClick = {
                                                showMoreToolsMenu = false
                                                pdfVm.selectTab(tab)
                                            }
                                        )
                                    }
                                }
                            }
                            TextButton(onClick = {
                                val next = currentDisplayDp.relativeToFitWidth - 0.25f
                                pdfVm.setZoom(next)
                            }) { Text("-") }
                            val zoomPct = (currentDisplayDp.relativeToFitWidth * 100f).roundToInt()
                            Text(
                                text = "${zoomPct}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.fitMode == PdfFitMode.CUSTOM) BurntOrange else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.testTag("pdf_zoom_label")
                            )
                            TextButton(onClick = {
                                val next = currentDisplayDp.relativeToFitWidth + 0.25f
                                pdfVm.setZoom(next)
                            }) { Text("+") }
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
                                            onClick = { jumpToPageZeroBased(m.pageIndex) },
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
                                onClick = { jumpToPageZeroBased(idx) }
                            )
                        }
                    }
                }
            }
        }

        // Keep scroll anchored on current page when fit mode switches
        LaunchedEffect(state.fitMode) {
            if (state.continuousScroll && !state.horizontalPaging && state.currentPage in 0 until state.pageCount) {
                isProgrammaticJump = true
                try {
                    listState.scrollToItem(state.currentPage)
                } finally {
                    isProgrammaticJump = false
                }
            }
        }

        // Main PDF Viewport with real Fit Width / Fit Page sizing, 2-finger pinch-to-zoom, and double-tap Fit Width <-> 200%
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { sz ->
                    val wDp = with(density) { sz.width.toDp().value }
                    val hDp = with(density) { sz.height.toDp().value }
                    if (wDp > 16f && hDp > 16f) {
                        viewportWidthDp = wDp
                        viewportHeightDp = hDp
                    }
                }
                .nestedScroll(autoHideScrollConnection)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onToggleToolbar() },
                        onDoubleTap = { pdfVm.toggleDoubleTapZoom() }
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
                                    val next = (currentRelativeZoom * zoomChange).coerceIn(0.35f, 4f)
                                    pdfVm.setZoom(next)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            val vpW = maxWidth.value.coerceAtLeast(48f)
            val vpH = maxHeight.value.coerceAtLeast(48f)

            when {
                state.horizontalPaging && !isZoomed -> {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { pageIdx ->
                        val geom = state.pageGeometries.getOrNull(pageIdx)
                        val display = PdfFitCalculator.computeDisplaySizeDp(
                            geometry = geom,
                            fitMode = state.fitMode,
                            viewportWidthDp = vpW,
                            viewportHeightDp = vpH,
                            customZoomScale = state.zoomScale
                        )
                        val renderW = PdfFitCalculator.targetBitmapWidthPx(display.widthDp, density.density)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (display.heightDp > vpH - 16f) {
                                        Modifier.verticalScroll(rememberScrollState())
                                    } else Modifier
                                )
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PdfRenderedPageCard(
                                pageIndex = pageIdx,
                                pdfVm = pdfVm,
                                darkReadingMode = state.darkReadingMode,
                                pageWidthDp = display.widthDp.dp,
                                pageHeightDp = display.heightDp.dp,
                                targetRenderWidthPx = renderW,
                                annotations = state.annotations.filter { it.pageIndex == pageIdx },
                                onLongPress = { selectTextPageIdx = pageIdx }
                            )
                        }
                    }
                }

                state.continuousScroll -> {
                    val maxPageWidthDp = (0 until state.pageCount).maxOfOrNull { pageIdx ->
                        PdfFitCalculator.computeDisplaySizeDp(
                            geometry = state.pageGeometries.getOrNull(pageIdx),
                            fitMode = state.fitMode,
                            viewportWidthDp = vpW,
                            viewportHeightDp = vpH,
                            customZoomScale = state.zoomScale
                        ).widthDp
                    } ?: (vpW - 16f)
                    val containerWidthDp = max(vpW, maxPageWidthDp + 16f)
                    val needsHorizScroll = containerWidthDp > vpW + 1f

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (needsHorizScroll) Modifier.horizontalScroll(horizScroll) else Modifier)
                    ) {
                        LazyColumn(
                            state = listState,
                            horizontalAlignment = Alignment.CenterHorizontally,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .width(containerWidthDp.dp)
                                .fillMaxHeight()
                        ) {
                            items((0 until state.pageCount).toList(), key = { it }) { pageIdx ->
                                val geom = state.pageGeometries.getOrNull(pageIdx)
                                val display = PdfFitCalculator.computeDisplaySizeDp(
                                    geometry = geom,
                                    fitMode = state.fitMode,
                                    viewportWidthDp = vpW,
                                    viewportHeightDp = vpH,
                                    customZoomScale = state.zoomScale
                                )
                                val renderW = PdfFitCalculator.targetBitmapWidthPx(display.widthDp, density.density)
                                PdfRenderedPageCard(
                                    pageIndex = pageIdx,
                                    pdfVm = pdfVm,
                                    darkReadingMode = state.darkReadingMode,
                                    pageWidthDp = display.widthDp.dp,
                                    pageHeightDp = display.heightDp.dp,
                                    targetRenderWidthPx = renderW,
                                    annotations = state.annotations.filter { it.pageIndex == pageIdx },
                                    onLongPress = { selectTextPageIdx = pageIdx }
                                )
                            }
                        }
                    }
                }

                else -> {
                    val curGeom = state.pageGeometries.getOrNull(state.currentPage)
                    val footerReserved = if (!isZoomed) 58f else 0f
                    val display = PdfFitCalculator.computeDisplaySizeDp(
                        geometry = curGeom,
                        fitMode = state.fitMode,
                        viewportWidthDp = vpW,
                        viewportHeightDp = (vpH - footerReserved).coerceAtLeast(120f),
                        customZoomScale = state.zoomScale
                    )
                    val renderW = PdfFitCalculator.targetBitmapWidthPx(display.widthDp, density.density)
                    val needsHorizScroll = display.widthDp > vpW - 16f
                    val needsVertScroll = display.heightDp > (vpH - footerReserved - 16f)

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .then(if (needsHorizScroll) Modifier.horizontalScroll(horizScroll) else Modifier)
                                .then(if (needsVertScroll) Modifier.verticalScroll(singleVertScroll) else Modifier)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            contentAlignment = if (needsHorizScroll || needsVertScroll) Alignment.TopStart else Alignment.Center
                        ) {
                            PdfRenderedPageCard(
                                pageIndex = state.currentPage,
                                pdfVm = pdfVm,
                                darkReadingMode = state.darkReadingMode,
                                pageWidthDp = display.widthDp.dp,
                                pageHeightDp = display.heightDp.dp,
                                targetRenderWidthPx = renderW,
                                annotations = state.annotations.filter { it.pageIndex == state.currentPage },
                                onLongPress = { selectTextPageIdx = state.currentPage }
                            )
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
    pageWidthDp: Dp,
    pageHeightDp: Dp,
    targetRenderWidthPx: Int = 1080,
    annotations: List<PdfAnnotation> = emptyList(),
    onLongPress: (() -> Unit)? = null
) {
    val docKey = pdfVm.currentDocumentKey()
    var displayedBmp by remember(docKey, pageIndex) {
        mutableStateOf(pdfVm.getBestCachedBitmap(pageIndex, targetRenderWidthPx, darkReadingMode))
    }
    var displayedDarkMode by remember(docKey, pageIndex) {
        mutableStateOf(darkReadingMode)
    }

    LaunchedEffect(docKey, pageIndex, darkReadingMode, targetRenderWidthPx) {
        val cached = pdfVm.getBestCachedBitmap(pageIndex, targetRenderWidthPx, darkReadingMode)
        if (cached != null && !cached.isRecycled) {
            val current = displayedBmp
            if (current == null || current.isRecycled ||
                displayedDarkMode != darkReadingMode ||
                abs(cached.width - targetRenderWidthPx) <= abs(current.width - targetRenderWidthPx)
            ) {
                displayedBmp = cached
                displayedDarkMode = darkReadingMode
            }
            if (abs(cached.width - targetRenderWidthPx) <= 16) {
                return@LaunchedEffect
            }
        }

        val current = displayedBmp
        val hasVisibleSameMode = current != null && !current.isRecycled && displayedDarkMode == darkReadingMode
        if (hasVisibleSameMode) {
            // Brief settle window so continuous pinch-zoom doesn't churn PdfRenderer mid-gesture
            delay(110L)
        }

        val rendered = pdfVm.getOrRenderPage(pageIndex, targetRenderWidthPx, darkReadingMode)
        if (rendered != null && !rendered.isRecycled) {
            displayedBmp = rendered
            displayedDarkMode = darkReadingMode
        }
    }

    val paperBg = if (darkReadingMode) Color(0xFF1A1E28) else Color(0xFFFDFCFB)
    val bmp = displayedBmp?.takeIf { !it.isRecycled }

    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = paperBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .size(width = pageWidthDp, height = pageHeightDp)
            .then(
                if (onLongPress != null) {
                    Modifier.pointerInput(pageIndex) {
                        detectTapGestures(onLongPress = { onLongPress() })
                    }
                } else Modifier
            )
    ) {
        if (bmp != null) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    bitmap = bmp.asImageBitmap(),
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
                    .fillMaxSize()
                    .background(paperBg),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp,
                    color = BurntOrange
                )
            }
        }
    }
}
