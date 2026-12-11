package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.DocType
import com.example.model.PresentationDocument
import com.example.model.PptxSlide
import com.example.model.SlideFill
import com.example.model.SlideLayoutType
import com.example.model.SlideVisualElement
import com.example.service.FileActionsService
import com.example.service.FileHelperService
import com.example.service.PptxPresentationTemplates
import com.example.service.PptxRecoveryDraftInfo
import com.example.service.PptxRecoveryManager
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
import com.example.ui.components.UnsavedChangesDialog
import com.example.ui.components.documentPageKeyShortcuts
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.ui.screens.pptx.PptxBottomStripAndQuickBar
import com.example.ui.screens.pptx.PptxCommentsSheet
import com.example.ui.screens.pptx.PptxDrawTool
import com.example.ui.screens.pptx.PptxEditorTab
import com.example.ui.screens.pptx.PptxElementMutator
import com.example.ui.screens.pptx.PptxInteractiveCanvas
import com.example.ui.screens.pptx.PptxLayoutPickerSheet
import com.example.ui.screens.pptx.PptxLinkAndAltTextDialog
import com.example.ui.screens.pptx.PptxNotesSheet
import com.example.ui.screens.pptx.PptxPictureCropDialog
import com.example.ui.screens.pptx.PptxPresentationModeDialog
import com.example.ui.screens.pptx.PptxRibbonDrawer
import com.example.ui.screens.pptx.PptxSaveStatus
import com.example.ui.screens.pptx.PptxShapeGallerySheet
import com.example.ui.screens.pptx.PptxSlideSorterScreen
import com.example.ui.screens.pptx.PptxTableSizeDialog
import com.example.ui.screens.pptx.PptxTextStyleSheet
import com.example.ui.screens.pptx.PptxThemePickerSheet
import com.example.ui.screens.pptx.PptxUndoController
import com.example.ui.theme.BurntOrange
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

private val PptReaderCanvasColor = Color(0xFF151618)
private val PptReaderHeaderColor = Color(0xFF1E2023)
private val PptReaderDividerColor = Color(0xFF2B2E33)

@Composable
fun PptxWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit,
    onOpenFileOptions: ((FileOptionsTarget) -> Unit)? = null,
    onOpenPaperlyHome: (() -> Unit)? = null
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val a11y = rememberGlassAccessibilityPrefs()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var document by remember { mutableStateOf<PresentationDocument?>(null) }
    val slides = document?.slides.orEmpty()
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var isEditMode by rememberSaveable { mutableStateOf(false) }
    var isSlideSorterOpen by rememberSaveable { mutableStateOf(false) }
    var activeSlideIdx by rememberSaveable { mutableIntStateOf(0) }
    var selectedElementId by remember { mutableStateOf<String?>(null) }
    var selectedTableCell by remember { mutableStateOf(0 to 0) }
    var clipboardElement by remember { mutableStateOf<SlideVisualElement?>(null) }
    var copiedSlideBuffer by remember { mutableStateOf<List<PptxSlide>>(emptyList()) }

    val undoController = remember { PptxUndoController() }
    var saveStatus by remember { mutableStateOf(PptxSaveStatus.SAVED) }
    var hasUnsavedChanges by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf(PptxEditorTab.HOME) }
    var isRibbonOpen by remember { mutableStateOf(false) }
    var drawTool by remember { mutableStateOf(PptxDrawTool.NONE) }
    var inkColorArgb by remember { mutableIntStateOf(0xFFFF3B30.toInt()) }
    var inkWidthPt by remember { mutableFloatStateOf(4f) }

    // Dialog & Sheet states
    var showExportSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeSearchResultPos by remember { mutableIntStateOf(0) }
    var showNotesSheet by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showCastSheet by remember { mutableStateOf(false) }
    var showAddSlideLayoutSheet by remember { mutableStateOf(false) }
    var showChangeLayoutSheet by remember { mutableStateOf(false) }
    var showShapeGallery by remember { mutableStateOf(false) }
    var showTableSizeDialog by remember { mutableStateOf(false) }
    var showTextStyleSheet by remember { mutableStateOf(false) }
    var showThemePickerSheet by remember { mutableStateOf(false) }
    var linkDialogElement by remember { mutableStateOf<SlideVisualElement?>(null) }
    var cropPictureTarget by remember { mutableStateOf<SlideVisualElement.PictureElement?>(null) }
    var isReplacingPicture by remember { mutableStateOf(false) }
    var showUnsavedExitDialog by remember { mutableStateOf(false) }
    var pendingRecoveryDraft by remember { mutableStateOf<PptxRecoveryDraftInfo?>(null) }
    var isPresentationMode by rememberSaveable { mutableStateOf(false) }
    var presentationStartIdx by rememberSaveable { mutableIntStateOf(0) }

    val tvCastStatus by TvCastManager.status.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val recoveryKey = remember(session?.fileName, session?.sourceUri) {
        "${session?.fileName.orEmpty()}_${session?.sourceUri?.toString().orEmpty()}"
    }

    val viewerSlideIndex by remember(slides.size) {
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

    val effectiveSlideIndex = if (isEditMode) {
        activeSlideIdx.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    } else {
        viewerSlideIndex
    }

    val currentSlide = slides.getOrNull(effectiveSlideIndex)
    val selectedElement = currentSlide?.elements?.firstOrNull { it.id == selectedElementId }

    fun applyMutation(
        recordUndo: Boolean = true,
        nextSelectedId: String? = selectedElementId,
        transform: (PresentationDocument) -> PresentationDocument
    ) {
        val current = document ?: return
        if (recordUndo) undoController.recordBeforeMutation(current)
        val updated = transform(current)
        document = updated
        selectedElementId = nextSelectedId
        hasUnsavedChanges = true
        saveStatus = PptxSaveStatus.UNSAVED
    }

    fun selectElementWithContextualTab(id: String?) {
        selectedElementId = id
        val el = currentSlide?.elements?.firstOrNull { it.id == id }
        if (el != null && isRibbonOpen) {
            activeTab = when (el) {
                is SlideVisualElement.ShapeElement -> if (activeTab.isContextual) PptxEditorTab.SHAPE else activeTab
                is SlideVisualElement.PictureElement -> PptxEditorTab.PICTURE
                is SlideVisualElement.TableElement -> PptxEditorTab.TABLE
            }
        }
    }

    // Zero-permission Android Photo Picker for Insert / Replace Picture
    val pickPictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null || bytes.isEmpty()) {
                mainVm.showToast("Could not read selected image.", MessageType.ERROR)
                return@launch
            }
            val replaceTargetId = if (isReplacingPicture) selectedElementId else null
            isReplacingPicture = false
            if (replaceTargetId != null) {
                applyMutation { doc ->
                    PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, replaceTargetId) { el ->
                        if (el is SlideVisualElement.PictureElement) el.copy(imageBytes = bytes) else el
                    }
                }
            } else {
                val newPic = SlideVisualElement.PictureElement(
                    id = UUID.randomUUID().toString(),
                    xFrac = 0.22f,
                    yFrac = 0.22f,
                    wFrac = 0.45f,
                    hFrac = 0.48f,
                    imageBytes = bytes
                )
                applyMutation(nextSelectedId = newPic.id) { doc ->
                    PptxElementMutator.addElementToSlide(doc, effectiveSlideIndex, newPic)
                }
            }
        }
    }

    // Load document on session change
    LaunchedEffect(session?.id) {
        val active = session ?: return@LaunchedEffect
        isLoading = true
        loadError = null
        undoController.clear()
        selectedElementId = null
        drawTool = PptxDrawTool.NONE
        isSlideSorterOpen = false
        isPresentationMode = false
        showSearchBar = false
        searchQuery = ""
        val openInEdit = mainVm.consumePendingPptxInitialEditMode() || active.isDirty
        isEditMode = openInEdit
        activeSlideIdx = 0

        runCatching {
            mainVm.pptxService.readPresentation(active.workingFile)
        }.onSuccess { parsed ->
            document = parsed
            hasUnsavedChanges = active.isDirty
            saveStatus = if (active.isDirty) PptxSaveStatus.UNSAVED else PptxSaveStatus.SAVED
            isLoading = false
            val recovery = withContext(Dispatchers.IO) {
                PptxRecoveryManager.checkRecoveryDraft(context, recoveryKey)
            }
            if (recovery != null && !active.isDirty) {
                pendingRecoveryDraft = recovery
            }
        }.onFailure {
            loadError = it.message ?: "Unable to read PPT/PPTX presentation."
            isLoading = false
        }
    }

    // Auto-save recovery draft 1.5s after unsaved edits
    LaunchedEffect(document, hasUnsavedChanges) {
        val doc = document ?: return@LaunchedEffect
        if (!hasUnsavedChanges) return@LaunchedEffect
        delay(1500L)
        withContext(Dispatchers.IO) {
            runCatching {
                PptxRecoveryManager.saveRecoveryDraft(
                    context = context,
                    sessionKey = recoveryKey,
                    displayName = session?.fileName ?: "Presentation.pptx",
                    document = doc
                )
            }
        }
    }

    fun performSave(saveAsCopy: Boolean = false, onFinished: (Boolean) -> Unit = {}) {
        val doc = document ?: return
        val s = session ?: return
        val isLegacyPpt = doc.sourceFormat.equals("ppt", ignoreCase = true) ||
            s.fileName.lowercase().endsWith(".ppt")

        if (saveAsCopy || isLegacyPpt) {
            scope.launch {
                saveStatus = PptxSaveStatus.SAVING
                val suggestedName = if (s.fileName.lowercase().endsWith(".pptx")) {
                    s.fileName
                } else {
                    FileHelperService.replaceExtensionPreservingBase(s.fileName, "pptx")
                }
                val tempOut = mainVm.fileHelper.createTempFile("presentation_save", "pptx")
                runCatching {
                    mainVm.pptxService.savePresentation(doc, tempOut)
                }.onSuccess { written ->
                    mainVm.updateActiveSessionFile(written, newName = suggestedName, markDirty = false)
                    document = doc.copy(dirtySlideIds = emptySet(), structureModified = false, sourceFormat = "pptx")
                    hasUnsavedChanges = false
                    saveStatus = PptxSaveStatus.SAVED
                    withContext(Dispatchers.IO) { PptxRecoveryManager.clearRecoveryDraft(context, recoveryKey) }
                    if (isLegacyPpt && !saveAsCopy) {
                        mainVm.showToast("Legacy .ppt converted — pick save location as .pptx", MessageType.INFO)
                    }
                    mainVm.requestSaveCopyKeepingName(
                        written,
                        suggestedName,
                        FileHelperService.mimeForExtension("pptx")
                    )
                    onFinished(true)
                }.onFailure { err ->
                    saveStatus = PptxSaveStatus.ERROR
                    mainVm.showToast(err.message ?: "Failed to save presentation.", MessageType.ERROR)
                    onFinished(false)
                }
            }
            return
        }

        scope.launch {
            saveStatus = PptxSaveStatus.SAVING
            val outFile = mainVm.fileHelper.createTempFile("pptx_save", "pptx")
            runCatching {
                mainVm.pptxService.savePresentation(doc, outFile)
            }.onSuccess { written ->
                val srcUriStr = s.sourceUri?.toString()
                val localPath = if (s.sourceUri?.scheme == "file") s.sourceUri?.path else null
                mainVm.overwriteLocalOrUriFile(
                    updatedFile = written,
                    filePath = localPath,
                    uriString = srcUriStr
                ) { overwritten ->
                    scope.launch {
                        withContext(Dispatchers.IO) { PptxRecoveryManager.clearRecoveryDraft(context, recoveryKey) }
                        document = doc.copy(dirtySlideIds = emptySet(), structureModified = false)
                        hasUnsavedChanges = false
                        saveStatus = PptxSaveStatus.SAVED
                        if (overwritten) {
                            mainVm.showToast("Saved ${s.fileName}")
                        } else {
                            // Read-only source URI or newly created file: prompt user to save copy via SAF
                            mainVm.updateActiveSessionFile(written, markDirty = false)
                            mainVm.requestSaveCopyKeepingName(
                                written,
                                s.fileName,
                                FileHelperService.mimeForExtension("pptx")
                            )
                        }
                        onFinished(true)
                    }
                }
            }.onFailure { err ->
                saveStatus = PptxSaveStatus.ERROR
                mainVm.showToast(err.message ?: "Failed to save presentation.", MessageType.ERROR)
                onFinished(false)
            }
        }
    }

    val handleBackNavigation: () -> Unit = {
        when {
            isSlideSorterOpen -> isSlideSorterOpen = false
            isRibbonOpen -> isRibbonOpen = false
            drawTool != PptxDrawTool.NONE -> drawTool = PptxDrawTool.NONE
            selectedElementId != null -> selectedElementId = null
            showSearchBar -> {
                showSearchBar = false
                searchQuery = ""
            }
            hasUnsavedChanges -> showUnsavedExitDialog = true
            else -> onNavigateBack()
        }
    }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val isZoomed = zoomScale > 1.05f

    BackHandler(enabled = !isPresentationMode) {
        if (isZoomed && !isEditMode) {
            zoomScale = 1f
            panOffset = Offset.Zero
        } else {
            handleBackNavigation()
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

    val openOrStartTvCast: () -> Unit = {
        if (slides.isNotEmpty()) {
            if (!tvCastStatus.isRunning) {
                val slidesSnapshot = slides
                val docTitle = session?.fileName ?: "Presentation.pptx"
                TvCastManager.startCasting(
                    context = context,
                    title = docTitle,
                    totalPages = slidesSnapshot.size,
                    initialPage = effectiveSlideIndex,
                    onRemotePageStep = { targetIdx ->
                        val clamped = targetIdx.coerceIn(slidesSnapshot.indices)
                        if (isEditMode) activeSlideIdx = clamped
                        else scope.launch { listState.animateScrollToItem(clamped) }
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

    LaunchedEffect(tvCastStatus.isRunning, effectiveSlideIndex, slides.size, session?.fileName) {
        if (tvCastStatus.isRunning && slides.isNotEmpty()) {
            TvCastManager.updateDocumentOrPage(
                title = session?.fileName ?: "Presentation.pptx",
                currentPage = effectiveSlideIndex,
                totalPages = slides.size
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose { TvCastManager.stopCasting() }
    }

    val handleRibbonOrQuickAction: (String) -> Unit = { action ->
        val sIdx = effectiveSlideIndex
        when (action) {
            "ADD_SLIDE" -> showAddSlideLayoutSheet = true
            "LAYOUT_PICKER" -> showChangeLayoutSheet = true
            "INSERT_TEXTBOX" -> {
                document?.let { doc ->
                    val tb = PptxElementMutator.createNewTextBox(doc)
                    applyMutation(nextSelectedId = tb.id) { d -> PptxElementMutator.addElementToSlide(d, sIdx, tb) }
                }
            }
            "INSERT_PICTURE" -> {
                isReplacingPicture = false
                pickPictureLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            "REPLACE_PICTURE" -> {
                isReplacingPicture = true
                pickPictureLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            "CROP_PICTURE" -> {
                cropPictureTarget = selectedElement as? SlideVisualElement.PictureElement
            }
            "INSERT_SHAPE" -> showShapeGallery = true
            "INSERT_TABLE" -> showTableSizeDialog = true
            "CUT_ELEMENT" -> selectedElement?.let { el ->
                clipboardElement = el
                applyMutation(nextSelectedId = null) { doc -> PptxElementMutator.deleteElementFromSlide(doc, sIdx, el.id) }
            }
            "COPY_ELEMENT" -> selectedElement?.let { el ->
                clipboardElement = el
                mainVm.showToast("Object copied")
            }
            "PASTE_ELEMENT" -> clipboardElement?.let { clip ->
                val cloned = PptxElementMutator.cloneElementWithOffset(clip)
                applyMutation(nextSelectedId = cloned.id) { doc -> PptxElementMutator.addElementToSlide(doc, sIdx, cloned) }
            }
            "DELETE_ELEMENT" -> selectedElementId?.let { id ->
                applyMutation(nextSelectedId = null) { doc -> PptxElementMutator.deleteElementFromSlide(doc, sIdx, id) }
            }
            "BRING_FRONT" -> selectedElementId?.let { id ->
                applyMutation { doc -> PptxElementMutator.moveElementZOrder(doc, sIdx, id, toFront = true) }
            }
            "SEND_BACK" -> selectedElementId?.let { id ->
                applyMutation { doc -> PptxElementMutator.moveElementZOrder(doc, sIdx, id, toFront = false) }
            }
            "EDIT_LINK" -> linkDialogElement = selectedElement
            "CLEAR_SLIDE_INK" -> applyMutation(nextSelectedId = null) { doc ->
                PptxElementMutator.updateSlideAt(doc, sIdx) { slide ->
                    slide.copy(elements = slide.elements.filterNot { it is SlideVisualElement.ShapeElement && it.isInkStroke })
                }
            }
            "PRESENT_FROM_START" -> {
                presentationStartIdx = 0
                isPresentationMode = true
            }
            "PRESENT_FROM_CURRENT" -> {
                presentationStartIdx = sIdx
                isPresentationMode = true
            }
            "TOGGLE_HIDE_SLIDE" -> applyMutation { doc ->
                PptxElementMutator.toggleSlideHidden(doc, setOf(sIdx))
            }
            "OPEN_COMMENTS" -> showCommentsSheet = true
            "OPEN_NOTES" -> showNotesSheet = true
            "OPEN_SEARCH" -> showSearchBar = !showSearchBar
            "OPEN_SORTER" -> isSlideSorterOpen = true
            "OPEN_THEME_PICKER" -> showThemePickerSheet = true
            "OPEN_TEXT_STYLE" -> {
                val targetShape = (selectedElement as? SlideVisualElement.ShapeElement)
                    ?: currentSlide?.elements?.firstOrNull {
                        it is SlideVisualElement.ShapeElement && !it.isInkStroke && it.textBody != null
                    } as? SlideVisualElement.ShapeElement
                if (targetShape != null) {
                    selectedElementId = targetShape.id
                    showTextStyleSheet = true
                } else {
                    mainVm.showToast("Tap or insert a text box first to customize its style.", MessageType.INFO)
                }
            }
            "RESET_ZOOM" -> {
                zoomScale = 1f
                panOffset = Offset.Zero
            }
            "EXIT_EDIT_MODE" -> {
                isEditMode = false
                isRibbonOpen = false
                drawTool = PptxDrawTool.NONE
                selectedElementId = null
            }
        }
    }

    // Modal overlays & sheets
    if (isSlideSorterOpen && document != null) {
        val docSnapshot = document!!
        PptxSlideSorterScreen(
            slides = docSnapshot.slides,
            currentSlideIndex = effectiveSlideIndex,
            canPasteSlides = copiedSlideBuffer.isNotEmpty(),
            onOpenSlide = { idx ->
                activeSlideIdx = idx
                isSlideSorterOpen = false
                if (!isEditMode) scope.launch { listState.scrollToItem(idx) }
            },
            onAddSlide = { showAddSlideLayoutSheet = true },
            onDuplicateSlides = { indices ->
                applyMutation { d -> PptxElementMutator.duplicateSlides(d, indices).first }
            },
            onCopySlides = { indices ->
                copiedSlideBuffer = indices.sorted().mapNotNull { docSnapshot.slides.getOrNull(it) }
                mainVm.showToast("Copied ${copiedSlideBuffer.size} slide(s)")
            },
            onPasteSlides = {
                if (copiedSlideBuffer.isNotEmpty()) {
                    applyMutation { d ->
                        val insertAt = (effectiveSlideIndex + 1).coerceIn(0, d.slides.size)
                        val clones = copiedSlideBuffer.map { src ->
                            src.copy(
                                id = UUID.randomUUID().toString(),
                                elements = src.elements.map { el ->
                                    when (el) {
                                        is SlideVisualElement.ShapeElement -> el.copy(id = UUID.randomUUID().toString())
                                        is SlideVisualElement.PictureElement -> el.copy(id = UUID.randomUUID().toString())
                                        is SlideVisualElement.TableElement -> el.copy(id = UUID.randomUUID().toString())
                                    }
                                },
                                sourceSlidePath = null
                            )
                        }
                        val nextList = d.slides.toMutableList().apply { addAll(insertAt, clones) }
                            .mapIndexed { i, s -> s.copy(index = i + 1) }
                        d.copy(slides = nextList, dirtySlideIds = d.dirtySlideIds + clones.map { it.id }, structureModified = true)
                    }
                }
            },
            onDeleteSlides = { indices ->
                applyMutation { d ->
                    val (next, nextIdx) = PptxElementMutator.deleteSlides(d, indices)
                    activeSlideIdx = nextIdx
                    next
                }
            },
            onToggleHideSlides = { indices ->
                applyMutation { d -> PptxElementMutator.toggleSlideHidden(d, indices) }
            },
            onMoveSlide = { from, to ->
                applyMutation { d -> PptxElementMutator.moveSlide(d, from, to) }
                activeSlideIdx = to
            },
            onClose = { isSlideSorterOpen = false }
        )
        return
    }

    if (showCastSheet) {
        TvCastSheet(
            status = tvCastStatus,
            itemNoun = "Slide",
            onRefreshEndpoints = { TvCastManager.refreshEndpoints() },
            onPrevPage = {
                val prev = (effectiveSlideIndex - 1).coerceAtLeast(0)
                if (isEditMode) activeSlideIdx = prev else scope.launch { listState.animateScrollToItem(prev) }
                TvCastManager.updateDocumentOrPage(currentPage = prev)
            },
            onNextPage = {
                val next = (effectiveSlideIndex + 1).coerceAtMost((slides.size - 1).coerceAtLeast(0))
                if (isEditMode) activeSlideIdx = next else scope.launch { listState.animateScrollToItem(next) }
                TvCastManager.updateDocumentOrPage(currentPage = next)
            },
            onToggleBlankScreen = { TvCastManager.toggleBlankScreen() },
            onToggleExternalDisplay = {
                if (!TvCastManager.toggleExternalDisplayMirror(context) && tvCastStatus.activeExternalDisplayName == null) {
                    mainVm.showToast("No external TV display attached; use Wireless Cast or TV URL.", MessageType.INFO)
                }
            },
            onStopCasting = { TvCastManager.stopCasting() },
            onCopiedUrl = { url -> mainVm.showToast("Copied $url") },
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

    if (showNotesSheet && currentSlide != null) {
        PptxNotesSheet(
            slide = currentSlide,
            isEditMode = isEditMode,
            onSaveNotes = { newNotes ->
                applyMutation { d ->
                    PptxElementMutator.updateSlideAt(d, effectiveSlideIndex) { it.copy(notes = newNotes) }
                }
            },
            onDismiss = { showNotesSheet = false }
        )
    }

    if (showCommentsSheet && currentSlide != null) {
        PptxCommentsSheet(
            slide = currentSlide,
            isEditMode = isEditMode,
            onAddComment = { commentText ->
                applyMutation { d -> PptxElementMutator.addComment(d, effectiveSlideIndex, commentText) }
            },
            onDeleteComment = { cid ->
                applyMutation { d -> PptxElementMutator.deleteComment(d, effectiveSlideIndex, cid) }
            },
            onDismiss = { showCommentsSheet = false }
        )
    }

    if (showAddSlideLayoutSheet) {
        PptxLayoutPickerSheet(
            title = "New Slide Layout",
            selectedLayout = null,
            onSelectLayout = { layout ->
                showAddSlideLayoutSheet = false
                applyMutation(nextSelectedId = null) { d ->
                    val (updated, newIdx) = PptxElementMutator.addSlide(d, effectiveSlideIndex, layout)
                    activeSlideIdx = newIdx
                    updated
                }
            },
            onDismiss = { showAddSlideLayoutSheet = false }
        )
    }

    if (showChangeLayoutSheet && currentSlide != null) {
        PptxLayoutPickerSheet(
            title = "Change Slide Layout",
            selectedLayout = currentSlide.layoutType,
            onSelectLayout = { layout ->
                showChangeLayoutSheet = false
                applyMutation(nextSelectedId = null) { d ->
                    val oldSlide = d.slides.getOrNull(effectiveSlideIndex)
                    val rebuilt = PptxPresentationTemplates.createSlideFromLayout(
                        index = effectiveSlideIndex + 1,
                        layoutType = layout,
                        theme = d.theme,
                        slideWidthPt = d.slideWidthPt,
                        slideHeightPt = d.slideHeightPt,
                        seedTitle = oldSlide?.title
                    ).copy(id = oldSlide?.id ?: UUID.randomUUID().toString(), notes = oldSlide?.notes.orEmpty())
                    val list = d.slides.toMutableList().apply { set(effectiveSlideIndex, rebuilt) }
                    d.copy(slides = list, dirtySlideIds = d.dirtySlideIds + rebuilt.id, structureModified = true)
                }
            },
            onDismiss = { showChangeLayoutSheet = false }
        )
    }

    if (showShapeGallery) {
        PptxShapeGallerySheet(
            onSelectShape = { kind ->
                showShapeGallery = false
                document?.let { doc ->
                    val shp = PptxElementMutator.createNewShape(kind, doc)
                    applyMutation(nextSelectedId = shp.id) { d ->
                        PptxElementMutator.addElementToSlide(d, effectiveSlideIndex, shp)
                    }
                }
            },
            onDismiss = { showShapeGallery = false }
        )
    }

    if (showTableSizeDialog) {
        PptxTableSizeDialog(
            onConfirm = { rows, cols ->
                showTableSizeDialog = false
                document?.let { doc ->
                    val tbl = PptxPresentationTemplates.createDefaultTable(rows, cols, doc.theme)
                    applyMutation(nextSelectedId = tbl.id) { d ->
                        PptxElementMutator.addElementToSlide(d, effectiveSlideIndex, tbl)
                    }
                }
            },
            onDismiss = { showTableSizeDialog = false }
        )
    }

    linkDialogElement?.let { targetEl ->
        PptxLinkAndAltTextDialog(
            initialUrl = targetEl.hyperlinkUrl.orEmpty(),
            initialAltText = targetEl.altText,
            onSave = { url, alt ->
                linkDialogElement = null
                applyMutation { d ->
                    PptxElementMutator.replaceElementOnSlide(d, effectiveSlideIndex, targetEl.id) { el ->
                        when (el) {
                            is SlideVisualElement.ShapeElement -> el.copy(hyperlinkUrl = url, altText = alt)
                            is SlideVisualElement.PictureElement -> el.copy(hyperlinkUrl = url, altText = alt)
                            is SlideVisualElement.TableElement -> el.copy(hyperlinkUrl = url, altText = alt)
                        }
                    }
                }
            },
            onDismiss = { linkDialogElement = null }
        )
    }

    cropPictureTarget?.let { pic ->
        PptxPictureCropDialog(
            picture = pic,
            onApplyCrop = { l, t, r, b ->
                cropPictureTarget = null
                applyMutation { d ->
                    PptxElementMutator.replaceElementOnSlide(d, effectiveSlideIndex, pic.id) { el ->
                        if (el is SlideVisualElement.PictureElement) {
                            el.copy(cropLeftFrac = l, cropTopFrac = t, cropRightFrac = r, cropBottomFrac = b)
                        } else el
                    }
                }
            },
            onDismiss = { cropPictureTarget = null }
        )
    }

    val styleShapeTarget = selectedElement as? SlideVisualElement.ShapeElement
    if (showTextStyleSheet && styleShapeTarget != null) {
        val slideBgArgb = when (val bg = currentSlide?.background) {
            is SlideFill.Solid -> bg.colorArgb
            is SlideFill.LinearGradient -> bg.colors.firstOrNull() ?: 0xFFFFFFFF.toInt()
            else -> 0xFFFFFFFF.toInt()
        }
        PptxTextStyleSheet(
            shape = styleShapeTarget,
            slideBackgroundColorArgb = slideBgArgb,
            onUpdateTextStyle = { sizeDelta, togB, togI, togU, togS, fam, col, hi, align, bulletK ->
                applyMutation { doc ->
                    PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, styleShapeTarget.id) { el ->
                        if (el !is SlideVisualElement.ShapeElement) el
                        else PptxElementMutator.mutateShapeTextStyle(
                            shape = el,
                            runTransform = { r ->
                                r.copy(
                                    fontSizePt = if (sizeDelta != null) (r.fontSizePt + sizeDelta).coerceIn(8f, 96f) else r.fontSizePt,
                                    bold = if (togB) !r.bold else r.bold,
                                    italic = if (togI) !r.italic else r.italic,
                                    underline = if (togU) !r.underline else r.underline,
                                    strikethrough = if (togS) !r.strikethrough else r.strikethrough,
                                    fontFamily = fam ?: r.fontFamily,
                                    colorArgb = col ?: r.colorArgb,
                                    highlightColorArgb = when (hi) {
                                        null -> r.highlightColorArgb
                                        -1 -> null
                                        else -> hi
                                    }
                                )
                            },
                            paraTransform = { p ->
                                p.copy(
                                    align = align ?: p.align,
                                    bulletKind = bulletK ?: p.bulletKind,
                                    bullet = when (bulletK) {
                                        com.example.model.SlideBulletKind.NONE -> null
                                        com.example.model.SlideBulletKind.BULLET -> "•"
                                        com.example.model.SlideBulletKind.NUMBERED -> null
                                        null -> p.bullet
                                    }
                                )
                            }
                        )
                    }
                }
            },
            onUpdateTextEffects = { sh, shCol, shRad, outCol, clearOut, outW ->
                applyMutation { doc ->
                    PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, styleShapeTarget.id) { el ->
                        if (el !is SlideVisualElement.ShapeElement) el
                        else PptxElementMutator.mutateShapeTextStyle(
                            shape = el,
                            runTransform = { r ->
                                r.copy(
                                    shadow = sh ?: r.shadow,
                                    shadowColorArgb = shCol ?: r.shadowColorArgb,
                                    shadowRadiusPt = shRad ?: r.shadowRadiusPt,
                                    textOutlineColorArgb = if (clearOut) null else (outCol ?: r.textOutlineColorArgb),
                                    textOutlineWidthPt = if (clearOut) 0f else (outW ?: r.textOutlineWidthPt)
                                )
                            }
                        )
                    }
                }
            },
            onUpdateBoxAppearance = { fill, clearFill, stroke, clearStroke, kind, roundFrac ->
                applyMutation { doc ->
                    PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, styleShapeTarget.id) { el ->
                        if (el !is SlideVisualElement.ShapeElement) el
                        else el.copy(
                            fill = if (clearFill) null else (fill ?: el.fill),
                            stroke = if (clearStroke) null else (stroke ?: el.stroke),
                            kind = kind ?: el.kind,
                            roundRadiusFrac = roundFrac ?: el.roundRadiusFrac
                        )
                    }
                }
            },
            onDismiss = { showTextStyleSheet = false }
        )
    }

    if (showThemePickerSheet && document != null) {
        PptxThemePickerSheet(
            currentTheme = document!!.theme,
            onApplyTheme = { theme, applyFonts ->
                applyMutation { doc ->
                    PptxPresentationTemplates.applyThemeToDocument(doc, theme, applyFonts = applyFonts)
                }
                showThemePickerSheet = false
            },
            onDismiss = { showThemePickerSheet = false }
        )
    }

    pendingRecoveryDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = { pendingRecoveryDraft = null },
            title = { Text("Recover Unsaved Presentation?") },
            text = { Text("Found an auto-saved recovery draft for \"${draft.displayName}\". Restore those edits?") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRecoveryDraft = null
                        scope.launch {
                            runCatching { mainVm.pptxService.readPresentation(draft.draftFile) }
                                .onSuccess { recovered ->
                                    document = recovered.copy(dirtySlideIds = recovered.slides.map { it.id }.toSet(), structureModified = true)
                                    hasUnsavedChanges = true
                                    saveStatus = PptxSaveStatus.DRAFT_RECOVERED
                                    isEditMode = true
                                }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange)
                ) { Text("Restore Draft") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingRecoveryDraft = null
                        scope.launch(Dispatchers.IO) { PptxRecoveryManager.clearRecoveryDraft(context, recoveryKey) }
                    }
                ) { Text("Discard") }
            }
        )
    }

    if (showUnsavedExitDialog) {
        val exitFileName = session?.fileName ?: "Presentation.pptx"
        AlertDialog(
            onDismissRequest = { showUnsavedExitDialog = false },
            title = { Text("Unsaved presentation changes") },
            text = {
                Text("Save edits to \"$exitFileName\" before leaving?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnsavedExitDialog = false
                        performSave(saveAsCopy = false) { ok -> if (ok) onNavigateBack() }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange)
                ) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = { showUnsavedExitDialog = false }
                    ) { Text("Keep Editing") }
                    TextButton(
                        onClick = {
                            showUnsavedExitDialog = false
                            scope.launch(Dispatchers.IO) { PptxRecoveryManager.clearRecoveryDraft(context, recoveryKey) }
                            hasUnsavedChanges = false
                            onNavigateBack()
                        }
                    ) { Text("Discard", color = MaterialTheme.colorScheme.error) }
                }
            }
        )
    }

    if (showExportSheet && slides.isNotEmpty()) {
        val baseName = session?.fileName ?: "presentation.pptx"
        ExportBottomSheet(
            fileName = baseName,
            onDismiss = { showExportSheet = false },
            onSaveCopyAs = { performSave(saveAsCopy = true) },
            onShare = {
                val docNow = document
                if (hasUnsavedChanges && docNow != null) {
                    mainVm.runTask("Preparing Share", "Saving presentation changes...") {
                        val ext = "pptx"
                        val out = mainVm.fileHelper.createTempFile("share_pptx", ext)
                        mainVm.pptxService.savePresentation(docNow, out)
                        val shareName = FileHelperService.replaceExtensionPreservingBase(baseName, ext)
                        mainVm.shareFile(out, ext, exactFileName = shareName)
                    }
                } else {
                    val orig = session?.originalFile ?: session?.workingFile
                    if (orig != null) {
                        mainVm.shareFile(orig, baseName.substringAfterLast('.', "pptx"), exactFileName = baseName)
                    }
                }
            },
            extraActions = listOf(
                "Export Slides as PDF" to {
                    mainVm.runTask("Exporting PDF", "Rendering ${slides.size} vector slide(s)...") {
                        val pdf = mainVm.fileHelper.createTempFile("slides_pdf", "pdf")
                        mainVm.pptxService.exportToPdf(slides, pdf)
                        mainVm.requestSaveAs(pdf, mainVm.reservePaperlyName("pdf").fullFileName, "application/pdf")
                    }
                },
                "Share Slides as PDF" to {
                    mainVm.runTask("Preparing Share", "Rendering vector slides PDF...") {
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
                }
            ),
            onOpenPaperlyHome = onOpenPaperlyHome
        )
    }

    if (isPresentationMode && slides.isNotEmpty()) {
        PptxPresentationModeDialog(
            slides = slides,
            initialIndex = presentationStartIdx.coerceIn(slides.indices),
            onCloseWithInk = { endedSlideId, inkBySlide ->
                isPresentationMode = false
                applyMutation { doc ->
                    val mergedSlides = doc.slides.map { s ->
                        val strokes = inkBySlide[s.id].orEmpty()
                        if (strokes.isEmpty()) s else s.copy(elements = s.elements + strokes)
                    }
                    doc.copy(slides = mergedSlides, dirtySlideIds = doc.dirtySlideIds + inkBySlide.keys)
                }
                val targetIdx = slides.indexOfFirst { it.id == endedSlideId }.coerceAtLeast(0)
                activeSlideIdx = targetIdx
                if (!isEditMode) scope.launch { listState.scrollToItem(targetIdx) }
            },
            onCloseWithoutSavingInk = { endedSlideId ->
                isPresentationMode = false
                val targetIdx = slides.indexOfFirst { it.id == endedSlideId }.coerceAtLeast(0)
                activeSlideIdx = targetIdx
                if (!isEditMode) scope.launch { listState.scrollToItem(targetIdx) }
            }
        )
    }

    Scaffold(
        containerColor = PptReaderCanvasColor,
        contentColor = Color.White,
        topBar = {
            AnimatedVisibility(
                visible = !isZoomed || isEditMode,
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
                        val narrow = maxWidth < 360.dp
                        var showOverflowMenu by remember { mutableStateOf(false) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (isEditMode) {
                                        isEditMode = false
                                        isRibbonOpen = false
                                        drawTool = PptxDrawTool.NONE
                                        selectedElementId = null
                                    } else {
                                        handleBackNavigation()
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag(if (isEditMode) "pptx_done_editing_button" else "workspace_back_button")
                            ) {
                                Icon(
                                    imageVector = if (isEditMode) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (isEditMode) "Done editing" else "Back",
                                    tint = if (isEditMode) BurntOrange else Color.White
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 4.dp)
                            ) {
                                Text(
                                    text = session?.fileName ?: "Presentation.pptx",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isEditMode || hasUnsavedChanges) {
                                    Surface(
                                        onClick = { if (hasUnsavedChanges) performSave(saveAsCopy = false) },
                                        color = Color.Transparent
                                    ) {
                                        Text(
                                            text = if (hasUnsavedChanges) "${saveStatus.label} • Tap to Save" else saveStatus.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (hasUnsavedChanges) BurntOrange else Color.White.copy(alpha = 0.6f),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            if (isEditMode) {
                                IconButton(
                                    onClick = {
                                        val current = document ?: return@IconButton
                                        undoController.undo(current)?.let { prev ->
                                            document = prev
                                            selectedElementId = null
                                            hasUnsavedChanges = true
                                            saveStatus = PptxSaveStatus.UNSAVED
                                        }
                                    },
                                    enabled = undoController.canUndo,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("pptx_undo_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = "Undo",
                                        tint = if (undoController.canUndo) Color.White else Color.White.copy(alpha = 0.3f)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val current = document ?: return@IconButton
                                        undoController.redo(current)?.let { next ->
                                            document = next
                                            selectedElementId = null
                                            hasUnsavedChanges = true
                                            saveStatus = PptxSaveStatus.UNSAVED
                                        }
                                    },
                                    enabled = undoController.canRedo,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("pptx_redo_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Redo,
                                        contentDescription = "Redo",
                                        tint = if (undoController.canRedo) Color.White else Color.White.copy(alpha = 0.3f)
                                    )
                                }
                            } else {
                                // View mode: Edit & Theme buttons right in header
                                IconButton(
                                    onClick = { showThemePickerSheet = true },
                                    enabled = slides.isNotEmpty(),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("pptx_header_theme_button")
                                ) {
                                    Icon(Icons.Default.Palette, contentDescription = "Change Presentation Theme", tint = Color.White)
                                }
                                IconButton(
                                    onClick = {
                                        activeSlideIdx = effectiveSlideIndex
                                        isEditMode = true
                                    },
                                    enabled = slides.isNotEmpty(),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("pptx_enter_edit_button")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Presentation", tint = BurntOrange)
                                }
                                if (!narrow) {
                                    IconButton(
                                        onClick = { showSearchBar = !showSearchBar },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("pptx_search_button")
                                    ) {
                                        Icon(
                                            Icons.Default.Search,
                                            contentDescription = "Search slides",
                                            tint = if (showSearchBar) BurntOrange else Color.White.copy(alpha = 0.9f)
                                        )
                                    }
                                    IconButton(
                                        onClick = openOrStartTvCast,
                                        enabled = slides.isNotEmpty(),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("pptx_cast_button")
                                    ) {
                                        Icon(
                                            imageVector = if (tvCastStatus.isRunning) Icons.Default.CastConnected else Icons.Default.Cast,
                                            contentDescription = "Cast slides",
                                            tint = if (tvCastStatus.isRunning) BurntOrange else Color.White.copy(alpha = 0.9f)
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = {
                                    presentationStartIdx = effectiveSlideIndex
                                    isPresentationMode = true
                                },
                                enabled = slides.isNotEmpty(),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("pptx_header_present_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Present Slideshow", tint = Color.White)
                            }

                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("pptx_more_options_button")
                                ) {
                                    Icon(Icons.Default.MoreHoriz, contentDescription = "More options", tint = Color.White)
                                }

                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Save") },
                                        leadingIcon = { Icon(Icons.Default.Save, contentDescription = null) },
                                        enabled = document != null,
                                        onClick = {
                                            showOverflowMenu = false
                                            performSave(saveAsCopy = false)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Save a Copy (.pptx)") },
                                        leadingIcon = { Icon(Icons.Default.SaveAs, contentDescription = null) },
                                        enabled = document != null,
                                        onClick = {
                                            showOverflowMenu = false
                                            performSave(saveAsCopy = true)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Change Theme") },
                                        leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null) },
                                        enabled = slides.isNotEmpty(),
                                        onClick = {
                                            showOverflowMenu = false
                                            showThemePickerSheet = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Slide Sorter") },
                                        leadingIcon = { Icon(Icons.Default.GridView, contentDescription = null) },
                                        enabled = slides.isNotEmpty(),
                                        onClick = {
                                            showOverflowMenu = false
                                            isSlideSorterOpen = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share & Export") },
                                        leadingIcon = { Icon(Icons.Default.IosShare, contentDescription = null) },
                                        enabled = slides.isNotEmpty(),
                                        onClick = {
                                            showOverflowMenu = false
                                            showExportSheet = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export Vector PDF") },
                                        leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                        enabled = slides.isNotEmpty(),
                                        onClick = {
                                            showOverflowMenu = false
                                            mainVm.runTask("Exporting PDF", "Rendering ${slides.size} slide(s)...") {
                                                val pdf = mainVm.fileHelper.createTempFile("slides_pdf", "pdf")
                                                mainVm.pptxService.exportToPdf(slides, pdf)
                                                mainVm.requestSaveAs(pdf, mainVm.reservePaperlyName("pdf").fullFileName, "application/pdf")
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Print Presentation") },
                                        leadingIcon = { Icon(Icons.Default.Print, contentDescription = null) },
                                        enabled = slides.isNotEmpty(),
                                        onClick = {
                                            showOverflowMenu = false
                                            val docNow = document ?: return@DropdownMenuItem
                                            mainVm.runTask("Preparing Print", "Rendering slides for print...") {
                                                val tmpPptx = mainVm.fileHelper.createTempFile("print_deck", "pptx")
                                                mainVm.pptxService.savePresentation(docNow, tmpPptx)
                                                FileActionsService.printDocument(
                                                    context = context,
                                                    sourceFile = tmpPptx,
                                                    displayName = session?.fileName ?: "Presentation.pptx",
                                                    docType = DocType.PPTX,
                                                    pdfService = mainVm.pdfService,
                                                    docxService = mainVm.docxService,
                                                    spreadsheetService = mainVm.spreadsheetService,
                                                    pptxService = mainVm.pptxService
                                                )
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Search Text") },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            showSearchBar = !showSearchBar
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Cast to TV") },
                                        leadingIcon = { Icon(Icons.Default.Cast, contentDescription = null) },
                                        enabled = slides.isNotEmpty(),
                                        onClick = {
                                            showOverflowMenu = false
                                            openOrStartTvCast()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("New Presentation") },
                                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            mainVm.createNewPresentation()
                                        }
                                    )
                                    val s = session
                                    if (onOpenFileOptions != null && s != null) {
                                        DropdownMenuItem(
                                            text = { Text("File Details & Options") },
                                            leadingIcon = { Icon(Icons.Default.MoreHoriz, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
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
                                            }
                                        )
                                    }
                                    if (onOpenPaperlyHome != null) {
                                        DropdownMenuItem(
                                            text = { Text("Open Paperly Home") },
                                            leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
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
                                        val targetSlide = matchingSlideIndices[nextPos]
                                        if (isEditMode) activeSlideIdx = targetSlide
                                        else scope.launch { listState.animateScrollToItem(targetSlide) }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match", tint = Color.White)
                                }
                                IconButton(
                                    onClick = {
                                        val nextPos = (safePos + 1) % matchingSlideIndices.size
                                        activeSearchResultPos = nextPos
                                        val targetSlide = matchingSlideIndices[nextPos]
                                        if (isEditMode) activeSlideIdx = targetSlide
                                        else scope.launch { listState.animateScrollToItem(targetSlide) }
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
        },
        bottomBar = {
            if (!isLoading && loadError == null && slides.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (isEditMode && document != null) {
                        PptxRibbonDrawer(
                            visible = isRibbonOpen,
                            activeTab = activeTab,
                            document = document!!,
                            currentSlideIndex = effectiveSlideIndex,
                            selectedElement = selectedElement,
                            clipboardElement = clipboardElement,
                            selectedTableCell = selectedTableCell,
                            drawTool = drawTool,
                            inkColorArgb = inkColorArgb,
                            inkStrokeWidthPt = inkWidthPt,
                            onSelectTab = { activeTab = it },
                            onCloseRibbon = { isRibbonOpen = false },
                            onAction = handleRibbonOrQuickAction,
                            onUpdateShapeTextStyle = { sizeDelta, togB, togI, togU, togS, fam, col, hi, align, vAlign, bulletK, lineSp ->
                                val targetId = (selectedElement as? SlideVisualElement.ShapeElement)?.id ?: return@PptxRibbonDrawer
                                applyMutation { doc ->
                                    PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, targetId) { el ->
                                        if (el !is SlideVisualElement.ShapeElement) el
                                        else PptxElementMutator.mutateShapeTextStyle(
                                            shape = el,
                                            runTransform = { r ->
                                                r.copy(
                                                    fontSizePt = if (sizeDelta != null) (r.fontSizePt + sizeDelta).coerceIn(8f, 96f) else r.fontSizePt,
                                                    bold = if (togB) !r.bold else r.bold,
                                                    italic = if (togI) !r.italic else r.italic,
                                                    underline = if (togU) !r.underline else r.underline,
                                                    strikethrough = if (togS) !r.strikethrough else r.strikethrough,
                                                    fontFamily = fam ?: r.fontFamily,
                                                    colorArgb = col ?: r.colorArgb,
                                                    highlightColorArgb = when (hi) {
                                                        null -> r.highlightColorArgb
                                                        -1 -> null
                                                        else -> hi
                                                    }
                                                )
                                            },
                                            paraTransform = { p ->
                                                p.copy(
                                                    align = align ?: p.align,
                                                    bulletKind = bulletK ?: p.bulletKind,
                                                    bullet = when (bulletK) {
                                                        com.example.model.SlideBulletKind.NONE -> null
                                                        com.example.model.SlideBulletKind.BULLET -> "•"
                                                        com.example.model.SlideBulletKind.NUMBERED -> null
                                                        null -> p.bullet
                                                    },
                                                    lineSpacingMult = lineSp ?: p.lineSpacingMult
                                                )
                                            },
                                            bodyTransform = { b ->
                                                b.copy(verticalAlign = vAlign ?: b.verticalAlign)
                                            }
                                        )
                                    }
                                }
                            },
                            onUpdateShapeVisual = { fill, clearFill, stroke, clearStroke, opacity ->
                                val targetId = (selectedElement as? SlideVisualElement.ShapeElement)?.id ?: return@PptxRibbonDrawer
                                applyMutation { doc ->
                                    PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, targetId) { el ->
                                        if (el !is SlideVisualElement.ShapeElement) el
                                        else el.copy(
                                            fill = if (clearFill) null else (fill ?: el.fill),
                                            stroke = if (clearStroke) null else (stroke ?: el.stroke),
                                            opacity = opacity ?: el.opacity
                                        )
                                    }
                                }
                            },
                            onUpdateTextEffects = { sh, shCol, shRad, outCol, clearOut, outW ->
                                val targetId = (selectedElement as? SlideVisualElement.ShapeElement)?.id ?: return@PptxRibbonDrawer
                                applyMutation { doc ->
                                    PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, targetId) { el ->
                                        if (el !is SlideVisualElement.ShapeElement) el
                                        else PptxElementMutator.mutateShapeTextStyle(
                                            shape = el,
                                            runTransform = { r ->
                                                r.copy(
                                                    shadow = sh ?: r.shadow,
                                                    shadowColorArgb = shCol ?: r.shadowColorArgb,
                                                    shadowRadiusPt = shRad ?: r.shadowRadiusPt,
                                                    textOutlineColorArgb = if (clearOut) null else (outCol ?: r.textOutlineColorArgb),
                                                    textOutlineWidthPt = if (clearOut) 0f else (outW ?: r.textOutlineWidthPt)
                                                )
                                            }
                                        )
                                    }
                                }
                            },
                            onUpdatePictureOpacity = { op ->
                                val targetId = (selectedElement as? SlideVisualElement.PictureElement)?.id ?: return@PptxRibbonDrawer
                                applyMutation { doc ->
                                    PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, targetId) { el ->
                                        if (el is SlideVisualElement.PictureElement) el.copy(opacity = op) else el
                                    }
                                }
                            },
                            onUpdatePictureStroke = { stroke, clear ->
                                val targetId = (selectedElement as? SlideVisualElement.PictureElement)?.id ?: return@PptxRibbonDrawer
                                applyMutation { doc ->
                                    PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, targetId) { el ->
                                        if (el is SlideVisualElement.PictureElement) {
                                            el.copy(stroke = if (clear) null else stroke)
                                        } else el
                                    }
                                }
                            },
                            onUpdateTableAction = { tblAct, fillColor ->
                                val targetId = (selectedElement as? SlideVisualElement.TableElement)?.id ?: return@PptxRibbonDrawer
                                applyMutation { doc ->
                                    PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, targetId) { el ->
                                        if (el !is SlideVisualElement.TableElement) el
                                        else when (tblAct) {
                                            "ADD_ROW" -> PptxElementMutator.addTableRow(el)
                                            "DEL_ROW" -> PptxElementMutator.removeLastTableRow(el)
                                            "ADD_COL" -> PptxElementMutator.addTableColumn(el)
                                            "DEL_COL" -> PptxElementMutator.removeLastTableColumn(el)
                                            "CELL_FILL" -> PptxElementMutator.updateTableCellFill(
                                                el, selectedTableCell.first, selectedTableCell.second, fillColor
                                            )
                                            else -> el
                                        }
                                    }
                                }
                            },
                            onSetDrawTool = { tool ->
                                drawTool = tool
                                if (tool != PptxDrawTool.NONE) selectedElementId = null
                            },
                            onSetInkColor = { inkColorArgb = it },
                            onSetInkWidth = { inkWidthPt = it },
                            onApplyTheme = { theme ->
                                applyMutation { doc -> PptxPresentationTemplates.applyThemeToDocument(doc, theme) }
                            },
                            onSetSlideBackground = { argb ->
                                applyMutation { doc ->
                                    PptxElementMutator.updateSlideAt(doc, effectiveSlideIndex) {
                                        it.copy(background = SlideFill.Solid(argb))
                                    }
                                }
                            },
                            onSetSlideSize = { wide16x9 ->
                                applyMutation { doc ->
                                    PptxPresentationTemplates.updateSlideSize(
                                        doc,
                                        if (wide16x9) 960f else 720f,
                                        540f
                                    )
                                }
                            },
                            onApplyTransition = { spec, toAll ->
                                applyMutation { doc ->
                                    PptxElementMutator.applyTransition(doc, effectiveSlideIndex, spec, toAll)
                                }
                            },
                            onSetAnimation = { eff, trig ->
                                val targetId = selectedElementId ?: return@PptxRibbonDrawer
                                applyMutation { doc ->
                                    PptxElementMutator.setElementAnimation(doc, effectiveSlideIndex, targetId, eff, trig)
                                }
                            }
                        )
                    }

                    PptxBottomStripAndQuickBar(
                        slides = slides,
                        currentIndex = effectiveSlideIndex,
                        isEditMode = isEditMode,
                        activeTab = activeTab,
                        isRibbonOpen = isRibbonOpen,
                        drawTool = drawTool,
                        onSelectSlide = { idx ->
                            val safe = idx.coerceIn(slides.indices)
                            activeSlideIdx = safe
                            selectedElementId = null
                            if (!isEditMode) scope.launch { listState.animateScrollToItem(safe) }
                        },
                        onAddSlideClick = { showAddSlideLayoutSheet = true },
                        onDuplicateSlideClick = {
                            applyMutation(nextSelectedId = null) { d ->
                                val (next, nextIdx) = PptxElementMutator.duplicateSlides(d, setOf(effectiveSlideIndex))
                                activeSlideIdx = nextIdx
                                next
                            }
                        },
                        onDeleteSlideClick = {
                            applyMutation(nextSelectedId = null) { d ->
                                val (next, nextIdx) = PptxElementMutator.deleteSlides(d, setOf(effectiveSlideIndex))
                                activeSlideIdx = nextIdx
                                next
                            }
                        },
                        onOpenSlideSorter = { isSlideSorterOpen = true },
                        onOpenNotes = { showNotesSheet = true },
                        onOpenComments = { showCommentsSheet = true },
                        onToggleRibbon = { isRibbonOpen = !isRibbonOpen },
                        onQuickInsertTextBox = { handleRibbonOrQuickAction("INSERT_TEXTBOX") },
                        onQuickInsertPicture = { handleRibbonOrQuickAction("INSERT_PICTURE") },
                        onQuickInsertShape = { handleRibbonOrQuickAction("INSERT_SHAPE") },
                        onQuickInsertTable = { handleRibbonOrQuickAction("INSERT_TABLE") },
                        onQuickToggleDraw = {
                            if (drawTool == PptxDrawTool.NONE) {
                                drawTool = PptxDrawTool.PEN
                                selectedElementId = null
                                activeTab = PptxEditorTab.DRAW
                                isRibbonOpen = true
                            } else {
                                drawTool = PptxDrawTool.NONE
                            }
                        },
                        onOpenLayoutPicker = { handleRibbonOrQuickAction("LAYOUT_PICKER") },
                        onOpenStylePicker = { handleRibbonOrQuickAction("OPEN_TEXT_STYLE") },
                        onOpenThemePicker = { handleRibbonOrQuickAction("OPEN_THEME_PICKER") }
                    )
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
                isEditMode && currentSlide != null -> {
                    PptxInteractiveCanvas(
                        slide = currentSlide,
                        isEditMode = true,
                        selectedElementId = selectedElementId,
                        drawTool = drawTool,
                        inkColorArgb = inkColorArgb,
                        inkStrokeWidthPt = inkWidthPt,
                        inkOpacity = 1f,
                        zoomScale = zoomScale,
                        panOffset = panOffset,
                        onZoomPanChange = { z, p -> zoomScale = z; panOffset = p },
                        onSelectElement = { id -> selectElementWithContextualTab(id) },
                        onBeginDragEdit = {
                            document?.let { undoController.recordBeforeMutation(it) }
                        },
                        onUpdateElementGeometry = { id, x, y, w, h, rotDeg ->
                            applyMutation(recordUndo = false) { doc ->
                                PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, id) { el ->
                                    when (el) {
                                        is SlideVisualElement.ShapeElement -> el.copy(xFrac = x, yFrac = y, wFrac = w, hFrac = h, rotationDeg = rotDeg)
                                        is SlideVisualElement.PictureElement -> el.copy(xFrac = x, yFrac = y, wFrac = w, hFrac = h, rotationDeg = rotDeg)
                                        is SlideVisualElement.TableElement -> el.copy(xFrac = x, yFrac = y, wFrac = w, hFrac = h, rotationDeg = rotDeg)
                                    }
                                }
                            }
                        },
                        onCommitShapeText = { id, newText ->
                            applyMutation { doc ->
                                PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, id) { el ->
                                    if (el is SlideVisualElement.ShapeElement) {
                                        PptxElementMutator.updateShapeText(el, newText)
                                    } else el
                                }
                            }
                        },
                        onCommitTableCellText = { id, row, col, newText ->
                            applyMutation { doc ->
                                PptxElementMutator.replaceElementOnSlide(doc, effectiveSlideIndex, id) { el ->
                                    if (el is SlideVisualElement.TableElement) {
                                        PptxElementMutator.updateTableCellText(el, row, col, newText)
                                    } else el
                                }
                            }
                        },
                        onSelectTableCell = { _, r, c -> selectedTableCell = r to c },
                        onAddInkStroke = { stroke ->
                            applyMutation(nextSelectedId = null) { doc ->
                                PptxElementMutator.addElementToSlide(doc, effectiveSlideIndex, stroke)
                            }
                        },
                        onEraseInkAt = { nx, ny ->
                            val hasMatch = currentSlide.elements.any { el ->
                                el is SlideVisualElement.ShapeElement && el.isInkStroke &&
                                    nx in (el.xFrac - 0.03f)..(el.xFrac + el.wFrac + 0.03f) &&
                                    ny in (el.yFrac - 0.03f)..(el.yFrac + el.hFrac + 0.03f)
                            }
                            if (hasMatch) {
                                applyMutation(nextSelectedId = null) { doc ->
                                    PptxElementMutator.updateSlideAt(doc, effectiveSlideIndex) { sl ->
                                        sl.copy(
                                            elements = sl.elements.filterNot { el ->
                                                el is SlideVisualElement.ShapeElement && el.isInkStroke &&
                                                    nx in (el.xFrac - 0.03f)..(el.xFrac + el.wFrac + 0.03f) &&
                                                    ny in (el.yFrac - 0.03f)..(el.yFrac + el.hFrac + 0.03f)
                                            }
                                        )
                                    }
                                }
                            }
                        },
                        onQuickAction = { qAct, id ->
                            selectedElementId = id
                            when (qAct) {
                                "CUT" -> handleRibbonOrQuickAction("CUT_ELEMENT")
                                "COPY" -> handleRibbonOrQuickAction("COPY_ELEMENT")
                                "DUPLICATE" -> selectedElement?.let { orig ->
                                    val copyEl = PptxElementMutator.cloneElementWithOffset(orig)
                                    applyMutation(nextSelectedId = copyEl.id) { doc ->
                                        PptxElementMutator.addElementToSlide(doc, effectiveSlideIndex, copyEl)
                                    }
                                }
                                "DELETE" -> handleRibbonOrQuickAction("DELETE_ELEMENT")
                                "FRONT" -> handleRibbonOrQuickAction("BRING_FRONT")
                                "BACK" -> handleRibbonOrQuickAction("SEND_BACK")
                                "ANIMATE" -> {
                                    activeTab = PptxEditorTab.ANIMATIONS
                                    isRibbonOpen = true
                                }
                                "STYLE" -> {
                                    selectedElementId = id
                                    showTextStyleSheet = true
                                }
                            }
                        }
                    )
                }
                else -> {
                    // Reader mode: Smooth scrollable slide cards + Present pill + GoTo Page Indicator
                    var openGoToDialog by remember { mutableStateOf(false) }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .documentPageKeyShortcuts(
                                currentZeroBased = effectiveSlideIndex,
                                totalPages = slides.size,
                                onSelectPageZeroBased = { idx ->
                                    val safeIdx = idx.coerceIn(slides.indices)
                                    scope.launch { listState.animateScrollToItem(safeIdx) }
                                },
                                onOpenGoToDialog = { openGoToDialog = true }
                            )
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 76.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(slides, key = { idx, s -> "${s.id}_$idx" }) { idx, slide ->
                                val ratio = (slide.slideWidthPt / slide.slideHeightPt.coerceAtLeast(1f)).coerceIn(0.4f, 3.0f)
                                val renderedBitmap by produceState<Bitmap?>(initialValue = null, slide) {
                                    value = withContext(Dispatchers.Default) {
                                        mainVm.pptxService.renderSlideToBitmap(slide, width = 1280)
                                    }
                                }
                                val isSearchHighlight = idx in matchingSlideIndices

                                Surface(
                                    onClick = {
                                        activeSlideIdx = idx
                                        isEditMode = true
                                    },
                                    color = Color.White,
                                    shape = RoundedCornerShape(2.dp),
                                    shadowElevation = 2.dp,
                                    border = if (isSearchHighlight) BorderStroke(2.dp, BurntOrange) else null,
                                    modifier = Modifier
                                        .widthIn(max = 760.dp)
                                        .fillMaxWidth()
                                        .aspectRatio(ratio)
                                        .testTag("pptx_slide_card_${slide.index}")
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
                        Surface(
                            onClick = {
                                presentationStartIdx = effectiveSlideIndex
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
                                .align(Alignment.BottomEnd)
                                .padding(end = 14.dp, bottom = 14.dp)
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

                        DocumentPageIndicator(
                            currentPageOneBased = effectiveSlideIndex + 1,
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
                        .padding(14.dp)
                )
            }
        }
    }
}
