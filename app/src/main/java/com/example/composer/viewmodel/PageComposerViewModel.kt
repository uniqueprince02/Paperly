package com.example.composer.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.composer.engine.PageComposerEngine
import com.example.composer.export.ComposerExportResult
import com.example.composer.export.PageComposerExportEngine
import com.example.composer.model.AutoStackLayout
import com.example.composer.model.ComposerCropPreset
import com.example.composer.model.ComposerCropRect
import com.example.composer.model.ComposerFitMode
import com.example.composer.model.ComposerHistorySnapshot
import com.example.composer.model.ComposerImageObject
import com.example.composer.model.ComposerLayerType
import com.example.composer.model.ComposerPage
import com.example.composer.model.ComposerStroke
import com.example.composer.model.ComposerTextData
import com.example.composer.model.EdgeHitFlags
import com.example.composer.model.GroupAlignType
import com.example.composer.model.PageComposerConstants
import com.example.composer.model.RelativeAlignMode
import com.example.composer.model.RelativeExtraAction
import com.example.composer.model.ResizeHandle
import com.example.composer.model.SnapGuideLine
import com.example.service.FileHelperService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

data class ComposerSnackbarEvent(
    val message: String,
    val withUndoAction: Boolean = false
)

data class ComposerUiState(
    val pages: List<ComposerPage> = listOf(ComposerPage()),
    val activePageIndex: Int = 0,
    val selectedIds: Set<String> = emptySet(),
    val landscape: Boolean = false,
    val marginMm: Float = PageComposerConstants.DEFAULT_MARGIN_MM,
    val snapEnabled: Boolean = true,
    val allowOverflow: Boolean = false,
    val multiSelectMode: Boolean = false,
    val cropTargetId: String? = null,
    val draftCrop: ComposerCropRect? = null,
    val clipboard: List<ComposerImageObject> = emptyList(),
    val snapGuides: List<SnapGuideLine> = emptyList(),
    val activeTooltip: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showBulkDeleteConfirm: Boolean = false,
    val recentColors: List<Long> = listOf(
        0xFFC4501BL,
        0xFF1F1A17L,
        0xFFFFFFFFL,
        0xFF2E7D52L,
        0xFF1D4ED8L,
        0xFFD97706L
    ),
    val isExporting: Boolean = false,
    val exportProgressText: String = "",
    val lastExportResult: ComposerExportResult? = null,
    val edgeHitHighlight: EdgeHitFlags = EdgeHitFlags()
) {
    val activePage: ComposerPage
        get() = pages.getOrElse(activePageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))) {
            ComposerPage()
        }

    val selectedObjects: List<ComposerImageObject>
        get() = activePage.images.filter { it.id in selectedIds }.sortedBy { it.zIndex }

    val primarySelected: ComposerImageObject?
        get() = selectedObjects.lastOrNull()
}

class PageComposerViewModel(application: Application) : AndroidViewModel(application) {

    val fileHelper = FileHelperService(application)

    private val _uiState = MutableStateFlow(ComposerUiState())
    val uiState: StateFlow<ComposerUiState> = _uiState.asStateFlow()

    private val _previewBitmaps = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val previewBitmaps: StateFlow<Map<String, Bitmap>> = _previewBitmaps.asStateFlow()

    private val _dragThumbBitmaps = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val dragThumbBitmaps: StateFlow<Map<String, Bitmap>> = _dragThumbBitmaps.asStateFlow()

    private val _hapticTicks = Channel<Unit>(Channel.BUFFERED)
    val hapticTicks = _hapticTicks.receiveAsFlow()

    private val _snackbarEvents = Channel<ComposerSnackbarEvent>(Channel.BUFFERED)
    val snackbarEvents = _snackbarEvents.receiveAsFlow()

    private val undoStack = ArrayDeque<ComposerHistorySnapshot>()
    private val redoStack = ArrayDeque<ComposerHistorySnapshot>()
    private var pendingGestureSnapshot: ComposerHistorySnapshot? = null
    private var pendingPanelSnapshot: ComposerHistorySnapshot? = null
    private var edgeHighlightJob: Job? = null
    private var lastSnappedAngle: Float? = null
    private var lastSnapGuideSignature: String = ""
    private var hasSeededInitialImages = false

    private fun currentSnapshot(): ComposerHistorySnapshot {
        val s = _uiState.value
        return ComposerHistorySnapshot(
            pages = s.pages,
            activePageIndex = s.activePageIndex,
            selectedIds = s.selectedIds
        )
    }

    private fun pushUndoSnapshot(snapshot: ComposerHistorySnapshot) {
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(snapshot)
        redoStack.clear()
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false) }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(currentSnapshot())
        _uiState.update {
            it.copy(
                pages = prev.pages,
                activePageIndex = prev.activePageIndex.coerceIn(0, (prev.pages.size - 1).coerceAtLeast(0)),
                selectedIds = prev.selectedIds,
                cropTargetId = null,
                draftCrop = null,
                snapGuides = emptyList(),
                activeTooltip = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        ensureBitmapsLoaded(prev.pages)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(currentSnapshot())
        _uiState.update {
            it.copy(
                pages = next.pages,
                activePageIndex = next.activePageIndex.coerceIn(0, (next.pages.size - 1).coerceAtLeast(0)),
                selectedIds = next.selectedIds,
                cropTargetId = null,
                draftCrop = null,
                snapGuides = emptyList(),
                activeTooltip = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        ensureBitmapsLoaded(next.pages)
    }

    fun seedInitialImagesIfNeeded(initialFiles: List<Pair<String, File>>) {
        if (hasSeededInitialImages || initialFiles.isEmpty()) return
        val hasAnyExisting = _uiState.value.pages.any { it.images.isNotEmpty() }
        if (hasAnyExisting) {
            hasSeededInitialImages = true
            return
        }
        hasSeededInitialImages = true
        viewModelScope.launch {
            val state = _uiState.value
            val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(state.landscape)
            val created = withContext(Dispatchers.IO) {
                initialFiles.filter { (_, f) -> f.exists() && f.length() > 0L }
                    .mapIndexed { idx, (name, file) ->
                        val (wPx, hPx) = PageComposerExportEngine.readImageDimensions(file)
                        PageComposerEngine.createDefaultPlacedObject(
                            sourcePath = file.absolutePath,
                            displayName = name,
                            widthPx = wPx,
                            heightPx = hPx,
                            indexOffset = idx,
                            zIndex = idx,
                            pageWidthMm = pageW,
                            pageHeightMm = pageH,
                            marginMm = state.marginMm
                        )
                    }
            }
            if (created.isEmpty()) return@launch
            val layout = when {
                created.size >= 4 -> AutoStackLayout.GRID_4
                created.size == 2 -> AutoStackLayout.TWO_VERTICAL
                else -> AutoStackLayout.SINGLE_CENTER
            }
            val pages = PageComposerEngine.buildAutoStackPages(
                allObjects = created,
                layout = layout,
                landscape = state.landscape,
                marginMm = state.marginMm
            )
            _uiState.update {
                it.copy(
                    pages = pages,
                    activePageIndex = 0,
                    selectedIds = setOfNotNull(pages.firstOrNull()?.images?.firstOrNull()?.id)
                )
            }
            ensureBitmapsLoaded(pages)
        }
    }

    fun addImagesFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val copied = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching {
                        val meta = fileHelper.inspectUri(uri)
                        val file = fileHelper.copyUriToTempFile(uri, meta.name)
                        meta.name to file
                    }.getOrNull()
                }
            }
            if (copied.isNotEmpty()) {
                appendImageFiles(copied)
            }
        }
    }

    fun addImageFile(file: File, displayName: String) {
        if (!file.exists()) return
        viewModelScope.launch {
            appendImageFiles(listOf(displayName to file))
        }
    }

    private suspend fun appendImageFiles(files: List<Pair<String, File>>) {
        val snapshot = currentSnapshot()
        val state = _uiState.value
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(state.landscape)
        val activePage = state.activePage
        val maxZ = (activePage.images.maxOfOrNull { it.zIndex } ?: -1) + 1

        val newObjects = withContext(Dispatchers.IO) {
            files.mapIndexed { idx, (name, file) ->
                val (wPx, hPx) = PageComposerExportEngine.readImageDimensions(file)
                PageComposerEngine.createDefaultPlacedObject(
                    sourcePath = file.absolutePath,
                    displayName = name,
                    widthPx = wPx,
                    heightPx = hPx,
                    indexOffset = activePage.images.size + idx,
                    zIndex = maxZ + idx,
                    pageWidthMm = pageW,
                    pageHeightMm = pageH,
                    marginMm = state.marginMm
                )
            }
        }
        if (newObjects.isEmpty()) return
        pushUndoSnapshot(snapshot)
        updateActivePageImages { existing -> existing + newObjects }
        _uiState.update { it.copy(selectedIds = setOf(newObjects.last().id)) }
        ensureBitmapsLoaded(_uiState.value.pages)
    }

    fun addTextObject(textData: ComposerTextData) {
        val snapshot = currentSnapshot()
        val state = _uiState.value
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(state.landscape)
        val activePage = state.activePage
        val maxZ = (activePage.images.maxOfOrNull { it.zIndex } ?: -1) + 1
        val textObj = PageComposerEngine.createDefaultTextObject(
            textData = textData,
            indexOffset = activePage.images.size,
            zIndex = maxZ,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            marginMm = state.marginMm
        )
        pushUndoSnapshot(snapshot)
        updateActivePageImages { existing -> existing + textObj }
        _uiState.update { it.copy(selectedIds = setOf(textObj.id), multiSelectMode = false) }
        rememberRecentColor(textData.textColorArgb)
        rememberRecentColor(textData.borderColorArgb)
    }

    fun updateTextObject(id: String, textData: ComposerTextData) {
        val target = _uiState.value.activePage.images.find { it.id == id && it.layerType == ComposerLayerType.TEXT }
            ?: return
        pushUndoSnapshot(currentSnapshot())
        val displayTitle = textData.text.trim().lineSequence().firstOrNull()?.take(26).orEmpty().ifBlank { "Text" }
        updateActivePageImages { list ->
            list.map { obj ->
                if (obj.id == target.id) {
                    obj.copy(
                        displayName = displayTitle,
                        textData = textData
                    )
                } else {
                    obj
                }
            }
        }
        rememberRecentColor(textData.textColorArgb)
        rememberRecentColor(textData.borderColorArgb)
    }

    private fun ensureBitmapsLoaded(pages: List<ComposerPage>) {
        val paths = pages.flatMap { p ->
            p.images
                .filter { it.layerType == ComposerLayerType.IMAGE && it.sourcePath.isNotBlank() }
                .map { it.sourcePath }
        }.distinct()
        val currentCache = _previewBitmaps.value
        val missing = paths.filter { it !in currentCache }
        if (missing.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            val loaded = mutableMapOf<String, Bitmap>()
            val thumbs = mutableMapOf<String, Bitmap>()
            for (path in missing) {
                val f = File(path)
                if (f.exists()) {
                    runCatching {
                        PageComposerExportEngine.decodeBitmapWithExif(f, maxDimension = 1400)
                    }.onSuccess { bmp ->
                        loaded[path] = bmp
                        val maxSide = maxOf(bmp.width, bmp.height)
                        if (maxSide > 360) {
                            val scale = 360f / maxSide
                            val tw = (bmp.width * scale).roundToInt().coerceAtLeast(1)
                            val th = (bmp.height * scale).roundToInt().coerceAtLeast(1)
                            thumbs[path] = Bitmap.createScaledBitmap(bmp, tw, th, true)
                        }
                    }
                }
            }
            if (loaded.isNotEmpty()) {
                _previewBitmaps.update { it + loaded }
            }
            if (thumbs.isNotEmpty()) {
                _dragThumbBitmaps.update { it + thumbs }
            }
        }
    }

    private fun updateActivePageImages(transform: (List<ComposerImageObject>) -> List<ComposerImageObject>) {
        _uiState.update { s ->
            val idx = s.activePageIndex.coerceIn(0, (s.pages.size - 1).coerceAtLeast(0))
            val updatedPages = s.pages.mapIndexed { i, page ->
                if (i == idx) page.copy(images = transform(page.images)) else page
            }
            s.copy(pages = updatedPages)
        }
    }

    fun selectObject(id: String, toggleInMultiSelect: Boolean = false) {
        _uiState.update { s ->
            val next = if (s.multiSelectMode || toggleInMultiSelect) {
                if (id in s.selectedIds) s.selectedIds - id else s.selectedIds + id
            } else {
                setOf(id)
            }
            s.copy(selectedIds = next)
        }
    }

    fun longPressSelectObject(id: String) {
        _uiState.update { s ->
            val next = if (id in s.selectedIds) s.selectedIds else s.selectedIds + id
            s.copy(
                multiSelectMode = true,
                selectedIds = next
            )
        }
    }

    fun clearSelection() {
        _uiState.update {
            it.copy(
                selectedIds = emptySet(),
                multiSelectMode = false,
                snapGuides = emptyList(),
                activeTooltip = null
            )
        }
    }

    fun toggleMultiSelectMode() {
        _uiState.update { s ->
            val nextMode = !s.multiSelectMode
            s.copy(
                multiSelectMode = nextMode,
                selectedIds = if (!nextMode && s.selectedIds.size > 1) {
                    setOfNotNull(s.selectedIds.lastOrNull())
                } else {
                    s.selectedIds
                }
            )
        }
    }

    fun toggleSnapEnabled() {
        _uiState.update { it.copy(snapEnabled = !it.snapEnabled, snapGuides = emptyList()) }
    }

    fun toggleAllowOverflow() {
        val before = currentSnapshot()
        pushUndoSnapshot(before)
        _uiState.update { s ->
            val nextOverflow = !s.allowOverflow
            if (nextOverflow) {
                s.copy(allowOverflow = true)
            } else {
                val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
                val clampedPages = s.pages.map { page ->
                    page.copy(
                        images = page.images.map { obj ->
                            val w = obj.widthMm.coerceAtMost(pageW)
                            val h = obj.heightMm.coerceAtMost(pageH)
                            val (x, y) = PageComposerEngine.clampPositionToPage(
                                xMm = obj.xMm,
                                yMm = obj.yMm,
                                widthMm = w,
                                heightMm = h,
                                pageWidthMm = pageW,
                                pageHeightMm = pageH,
                                allowOverflow = false
                            )
                            obj.copy(xMm = x, yMm = y, widthMm = w, heightMm = h)
                        }
                    )
                }
                s.copy(allowOverflow = false, pages = clampedPages)
            }
        }
    }

    fun toggleLandscape() {
        pushUndoSnapshot(currentSnapshot())
        _uiState.update { s ->
            val nextLandscape = !s.landscape
            val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(nextLandscape)
            val reclamped = s.pages.map { page ->
                page.copy(
                    images = page.images.map { obj ->
                        val w = obj.widthMm.coerceAtMost(if (s.allowOverflow) obj.widthMm else pageW)
                        val h = obj.heightMm.coerceAtMost(if (s.allowOverflow) obj.heightMm else pageH)
                        val (x, y) = PageComposerEngine.clampPositionToPage(
                            xMm = obj.xMm,
                            yMm = obj.yMm,
                            widthMm = w,
                            heightMm = h,
                            pageWidthMm = pageW,
                            pageHeightMm = pageH,
                            allowOverflow = s.allowOverflow
                        )
                        obj.copy(xMm = x, yMm = y, widthMm = w, heightMm = h)
                    }
                )
            }
            s.copy(landscape = nextLandscape, pages = reclamped)
        }
    }

    fun setMarginMm(margin: Float) {
        _uiState.update { it.copy(marginMm = margin.coerceIn(0f, 30f)) }
    }

    // --- Gesture lifecycle & Panel Sessions (smooth 60fps Drag / Nudge / Align) ---

    fun triggerHapticTick() {
        _hapticTicks.trySend(Unit)
    }

    fun flashEdgeHighlight(flags: EdgeHitFlags) {
        if (!flags.any) return
        edgeHighlightJob?.cancel()
        _uiState.update { it.copy(edgeHitHighlight = flags) }
        edgeHighlightJob = viewModelScope.launch {
            delay(280L)
            _uiState.update { it.copy(edgeHitHighlight = EdgeHitFlags()) }
        }
    }

    fun beginPanelSession() {
        if (pendingPanelSnapshot == null) {
            pendingPanelSnapshot = currentSnapshot()
        }
        _uiState.update { it.copy(snapGuides = emptyList(), activeTooltip = null) }
    }

    fun commitPanelSession() {
        val snap = pendingPanelSnapshot
        pendingPanelSnapshot = null
        if (snap != null && snap.pages != _uiState.value.pages) {
            pushUndoSnapshot(snap)
        }
        _uiState.update { it.copy(snapGuides = emptyList(), activeTooltip = null) }
    }

    fun cancelPanelSession() {
        val snap = pendingPanelSnapshot
        pendingPanelSnapshot = null
        if (snap != null) {
            _uiState.update {
                it.copy(
                    pages = snap.pages,
                    activePageIndex = snap.activePageIndex.coerceIn(0, (snap.pages.size - 1).coerceAtLeast(0)),
                    selectedIds = snap.selectedIds,
                    snapGuides = emptyList(),
                    activeTooltip = null,
                    edgeHitHighlight = EdgeHitFlags()
                )
            }
        }
    }

    fun beginGesture() {
        if (pendingGestureSnapshot == null) {
            pendingGestureSnapshot = currentSnapshot()
            lastSnappedAngle = null
            lastSnapGuideSignature = ""
        }
    }

    fun commitGesture() {
        val snap = pendingGestureSnapshot
        pendingGestureSnapshot = null
        lastSnappedAngle = null
        lastSnapGuideSignature = ""
        if (snap != null && snap.pages != _uiState.value.pages) {
            pushUndoSnapshot(snap)
        }
        _uiState.update { it.copy(snapGuides = emptyList(), activeTooltip = null) }
    }

    fun commitDragOffsetMm(dxMm: Float, dyMm: Float) {
        val s = _uiState.value
        val activePage = s.activePage
        val moving = activePage.images.filter { it.id in s.selectedIds && it.isVisible && !it.isLocked }
        if (moving.isEmpty() || (abs(dxMm) < 0.0001f && abs(dyMm) < 0.0001f)) {
            pendingGestureSnapshot = null
            _uiState.update { it.copy(snapGuides = emptyList(), activeTooltip = null) }
            return
        }
        val beforeSnap = pendingGestureSnapshot ?: currentSnapshot()
        pendingGestureSnapshot = null
        lastSnappedAngle = null
        lastSnapGuideSignature = ""
        val movingIds = moving.map { it.id }.toSet()
        updateActivePageImages { list ->
            list.map { obj ->
                if (obj.id in movingIds) {
                    obj.copy(xMm = obj.xMm + dxMm, yMm = obj.yMm + dyMm)
                } else {
                    obj
                }
            }
        }
        if (beforeSnap.pages != _uiState.value.pages) {
            pushUndoSnapshot(beforeSnap)
        }
        _uiState.update { it.copy(snapGuides = emptyList(), activeTooltip = null) }
    }

    fun dragSelectedBy(deltaXMm: Float, deltaYMm: Float) {
        val s = _uiState.value
        val activePage = s.activePage
        val moving = activePage.images.filter { it.id in s.selectedIds && !it.isLocked }
        if (moving.isEmpty()) return

        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val groupLeft = moving.minOf { it.xMm }
        val groupTop = moving.minOf { it.yMm }
        val groupRight = moving.maxOf { it.rightMm }
        val groupBottom = moving.maxOf { it.bottomMm }
        val groupW = groupRight - groupLeft
        val groupH = groupBottom - groupTop

        val others = activePage.images.filter { it.id !in s.selectedIds }
        val snapRes = PageComposerEngine.computeSnapMove(
            movingBoundsXMm = groupLeft + deltaXMm,
            movingBoundsYMm = groupTop + deltaYMm,
            movingWidthMm = groupW,
            movingHeightMm = groupH,
            otherObjects = others,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            marginMm = s.marginMm,
            snapEnabled = s.snapEnabled,
            allowOverflow = s.allowOverflow
        )

        val actualDx = snapRes.xMm - groupLeft
        val actualDy = snapRes.yMm - groupTop

        val guideSig = snapRes.guides.joinToString { "${it.orientation}:${it.positionMm.roundToInt()}" }
        if (guideSig.isNotEmpty() && guideSig != lastSnapGuideSignature) {
            _hapticTicks.trySend(Unit)
        }
        lastSnapGuideSignature = guideSig

        val tooltip = "X ${String.format("%.1f", snapRes.xMm)} mm · Y ${String.format("%.1f", snapRes.yMm)} mm"
        updateActivePageImages { list ->
            list.map { obj ->
                if (obj.id in s.selectedIds && !obj.isLocked) {
                    obj.copy(xMm = obj.xMm + actualDx, yMm = obj.yMm + actualDy)
                } else {
                    obj
                }
            }
        }
        _uiState.update { it.copy(snapGuides = snapRes.guides, activeTooltip = tooltip) }
    }

    fun nudgeSelected(dxMm: Float, dyMm: Float) {
        val s = _uiState.value
        val activePage = s.activePage
        val moving = activePage.images.filter { it.id in s.selectedIds && !it.isLocked }
        if (moving.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        updateActivePageImages { list ->
            list.map { obj ->
                if (obj.id in s.selectedIds && !obj.isLocked) {
                    val (nx, ny) = PageComposerEngine.clampPositionToPage(
                        xMm = obj.xMm + dxMm,
                        yMm = obj.yMm + dyMm,
                        widthMm = obj.widthMm,
                        heightMm = obj.heightMm,
                        pageWidthMm = pageW,
                        pageHeightMm = pageH,
                        allowOverflow = s.allowOverflow
                    )
                    obj.copy(xMm = nx, yMm = ny)
                } else {
                    obj
                }
            }
        }
    }

    fun nudgeSelectedExactPx(dxPx: Int, dyPx: Int, commitUndo: Boolean = false) {
        val s = _uiState.value
        val selected = s.selectedObjects
        if (selected.isEmpty()) return
        val eligible = selected.filter { it.isVisible && !it.isLocked }
        if (eligible.isEmpty()) {
            _snackbarEvents.trySend(ComposerSnackbarEvent("Selection is locked"))
            _hapticTicks.trySend(Unit)
            return
        }
        val beforeSnap = if (commitUndo) currentSnapshot() else null
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val res = PageComposerEngine.nudgeObjectsExactPx(
            selected = selected,
            dxPx = dxPx,
            dyPx = dyPx,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            allowOverflow = s.allowOverflow
        )
        if (res.edgeHits.any) {
            _hapticTicks.trySend(Unit)
            flashEdgeHighlight(res.edgeHits)
        }
        val updatedById = res.updatedObjects.associateBy { it.id }
        updateActivePageImages { list -> list.map { updatedById[it.id] ?: it } }
        _uiState.update { it.copy(snapGuides = emptyList()) }
        if (commitUndo && beforeSnap != null && res.movedAny) {
            pushUndoSnapshot(beforeSnap)
        }
    }

    fun applyRelativeAlign(alignType: GroupAlignType, mode: RelativeAlignMode, toMargins: Boolean) {
        val s = _uiState.value
        val selected = s.selectedObjects
        if (selected.isEmpty()) return
        val eligible = selected.filter { it.isVisible && !it.isLocked }
        if (eligible.isEmpty()) {
            _snackbarEvents.trySend(ComposerSnackbarEvent("Selection is locked"))
            _hapticTicks.trySend(Unit)
            return
        }
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val updated = PageComposerEngine.alignObjectsRelative(
            selected = selected,
            alignType = alignType,
            mode = mode,
            toMargins = toMargins,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            marginMm = s.marginMm
        ).associateBy { it.id }
        updateActivePageImages { list -> list.map { updated[it.id] ?: it } }
        _uiState.update { it.copy(snapGuides = emptyList()) }
    }

    fun applyRelativeExtra(action: RelativeExtraAction, mode: RelativeAlignMode, toMargins: Boolean) {
        val s = _uiState.value
        val selected = s.selectedObjects
        if (selected.isEmpty()) return
        val eligible = selected.filter { it.isVisible && !it.isLocked }
        if (eligible.isEmpty()) {
            _snackbarEvents.trySend(ComposerSnackbarEvent("Selection is locked"))
            _hapticTicks.trySend(Unit)
            return
        }
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val updated = PageComposerEngine.applyRelativeExtraAction(
            selected = selected,
            primaryId = s.primarySelected?.id,
            action = action,
            mode = mode,
            toMargins = toMargins,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            marginMm = s.marginMm,
            allowOverflow = s.allowOverflow
        ).associateBy { it.id }
        updateActivePageImages { list -> list.map { updated[it.id] ?: it } }
        _uiState.update { it.copy(snapGuides = emptyList()) }
    }

    fun resizeSelectedWithHandle(handle: ResizeHandle, deltaXMm: Float, deltaYMm: Float) {
        val s = _uiState.value
        val target = s.primarySelected ?: return
        if (target.isLocked) return

        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val isCorner = handle in listOf(
            ResizeHandle.TOP_LEFT,
            ResizeHandle.TOP_RIGHT,
            ResizeHandle.BOTTOM_RIGHT,
            ResizeHandle.BOTTOM_LEFT
        )
        // Corner handles keep aspect ratio locked when target.lockAspectRatio is true;
        // side handles resize freely when lockAspectRatio is false, and proportionally when true.
        val respectLock = if (isCorner) true else target.lockAspectRatio
        val updated = PageComposerEngine.resizeImageWithHandle(
            obj = target,
            handle = handle,
            deltaXMm = deltaXMm,
            deltaYMm = deltaYMm,
            lockAspectRatio = respectLock,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            allowOverflow = s.allowOverflow
        )

        val wPx = PageComposerEngine.mmToPx(updated.widthMm)
        val hPx = PageComposerEngine.mmToPx(updated.heightMm)
        val tooltip = "${String.format("%.1f", updated.widthMm)} × ${String.format("%.1f", updated.heightMm)} mm · ${wPx}×${hPx} px"

        updateActivePageImages { list ->
            list.map { if (it.id == target.id) updated else it }
        }
        _uiState.update { it.copy(activeTooltip = tooltip, snapGuides = emptyList()) }
    }

    fun pinchSelectedBy(scaleFactor: Float) {
        val s = _uiState.value
        val selected = s.selectedObjects.filter { !it.isLocked }
        if (selected.isEmpty()) return

        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val scaled = PageComposerEngine.scaleGroupFromCenter(
            objects = selected,
            scaleFactor = scaleFactor,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            allowOverflow = s.allowOverflow
        )
        val byId = scaled.associateBy { it.id }
        val primary = byId[s.primarySelected?.id] ?: scaled.lastOrNull()
        val tooltip = primary?.let {
            val wPx = PageComposerEngine.mmToPx(it.widthMm)
            val hPx = PageComposerEngine.mmToPx(it.heightMm)
            "${String.format("%.1f", it.widthMm)} × ${String.format("%.1f", it.heightMm)} mm · ${wPx}×${hPx} px"
        }

        updateActivePageImages { list ->
            list.map { byId[it.id] ?: it }
        }
        _uiState.update { it.copy(activeTooltip = tooltip) }
    }

    fun rotateSelectedToAngle(rawDegrees: Float) {
        val s = _uiState.value
        val target = s.primarySelected ?: return
        if (target.isLocked) return

        val (finalDeg, snappedTarget) = if (s.snapEnabled) {
            PageComposerEngine.snapRotationDegrees(rawDegrees)
        } else {
            PageComposerEngine.normalizeAngleDegrees(rawDegrees) to null
        }

        if (snappedTarget != null && snappedTarget != lastSnappedAngle) {
            _hapticTicks.trySend(Unit)
        }
        lastSnappedAngle = snappedTarget

        updateActivePageImages { list ->
            list.map { if (it.id == target.id) it.copy(rotationDegrees = finalDeg) else it }
        }
        _uiState.update {
            it.copy(
                activeTooltip = "${finalDeg.roundToInt()}°" + if (snappedTarget != null) " (Snapped)" else ""
            )
        }
    }

    fun setRotationDegreesDiscrete(degrees: Float) {
        val target = _uiState.value.primarySelected ?: return
        if (target.isLocked) return
        pushUndoSnapshot(currentSnapshot())
        val finalDeg = PageComposerEngine.normalizeAngleDegrees(degrees)
        updateActivePageImages { list ->
            list.map { if (it.id == target.id) it.copy(rotationDegrees = finalDeg) else it }
        }
    }

    fun rotateSelected90(deltaDeg: Float) {
        val selected = _uiState.value.selectedObjects.filter { !it.isLocked }
        if (selected.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        val ids = selected.map { it.id }.toSet()
        updateActivePageImages { list ->
            list.map {
                if (it.id in ids) {
                    it.copy(rotationDegrees = PageComposerEngine.normalizeAngleDegrees(it.rotationDegrees + deltaDeg))
                } else {
                    it
                }
            }
        }
    }

    fun flipSelectedHorizontal() {
        val selected = _uiState.value.selectedObjects.filter { !it.isLocked }
        if (selected.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        val ids = selected.map { it.id }.toSet()
        updateActivePageImages { list ->
            list.map { if (it.id in ids) it.copy(flipHorizontal = !it.flipHorizontal) else it }
        }
    }

    fun flipSelectedVertical() {
        val selected = _uiState.value.selectedObjects.filter { !it.isLocked }
        if (selected.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        val ids = selected.map { it.id }.toSet()
        updateActivePageImages { list ->
            list.map { if (it.id in ids) it.copy(flipVertical = !it.flipVertical) else it }
        }
    }

    fun toggleAspectLockSelected() {
        val selected = _uiState.value.selectedObjects
        if (selected.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        val next = !(selected.last().lockAspectRatio)
        val ids = selected.map { it.id }.toSet()
        updateActivePageImages { list ->
            list.map { if (it.id in ids) it.copy(lockAspectRatio = next) else it }
        }
    }

    fun updateNumericFrame(xMm: Float, yMm: Float, widthMm: Float, heightMm: Float) {
        val s = _uiState.value
        val target = s.primarySelected ?: return
        if (target.isLocked) return
        pushUndoSnapshot(currentSnapshot())
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val clampedW = widthMm.coerceIn(PageComposerConstants.MIN_SIZE_MM, if (s.allowOverflow) pageW * 2.5f else pageW)
        val clampedH = heightMm.coerceIn(PageComposerConstants.MIN_SIZE_MM, if (s.allowOverflow) pageH * 2.5f else pageH)
        val (nx, ny) = PageComposerEngine.clampPositionToPage(
            xMm = xMm,
            yMm = yMm,
            widthMm = clampedW,
            heightMm = clampedH,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            allowOverflow = s.allowOverflow
        )
        updateActivePageImages { list ->
            list.map { if (it.id == target.id) it.copy(xMm = nx, yMm = ny, widthMm = clampedW, heightMm = clampedH) else it }
        }
    }

    fun applyQuickFit(targetKey: String) {
        val s = _uiState.value
        val target = s.primarySelected ?: return
        if (target.isLocked) return
        pushUndoSnapshot(currentSnapshot())
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val fitted = PageComposerEngine.fitImageToTarget(
            obj = target,
            target = targetKey,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            marginMm = s.marginMm
        )
        updateActivePageImages { list ->
            list.map { if (it.id == target.id) fitted else it }
        }
    }

    // --- Non-destructive Crop Mode ---

    fun enterCropMode() {
        val target = _uiState.value.primarySelected ?: return
        if (target.isLocked) return
        _uiState.update {
            it.copy(
                cropTargetId = target.id,
                draftCrop = target.crop
            )
        }
    }

    fun updateDraftCropHandle(handle: ResizeHandle, deltaNormX: Float, deltaNormY: Float) {
        val s = _uiState.value
        val targetId = s.cropTargetId ?: return
        val obj = s.activePage.images.find { it.id == targetId } ?: return
        val draft = s.draftCrop ?: obj.crop
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val updated = PageComposerEngine.adjustCropHandle(
            current = draft,
            handle = handle,
            deltaNormX = deltaNormX,
            deltaNormY = deltaNormY,
            sourceWidthPx = obj.sourceWidthPx,
            sourceHeightPx = obj.sourceHeightPx,
            pageWidthMm = pageW,
            pageHeightMm = pageH
        )
        _uiState.update { it.copy(draftCrop = updated) }
    }

    fun setDraftCropPreset(preset: ComposerCropPreset) {
        val s = _uiState.value
        val targetId = s.cropTargetId ?: return
        val obj = s.activePage.images.find { it.id == targetId } ?: return
        val draft = s.draftCrop ?: obj.crop
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val updated = PageComposerEngine.applyCropPreset(
            current = draft,
            preset = preset,
            sourceWidthPx = obj.sourceWidthPx,
            sourceHeightPx = obj.sourceHeightPx,
            pageWidthMm = pageW,
            pageHeightMm = pageH
        )
        _uiState.update { it.copy(draftCrop = updated) }
    }

    fun setDraftCropCornerRadius(radiusMm: Float) {
        _uiState.update { s ->
            val draft = s.draftCrop ?: return@update s
            s.copy(draftCrop = draft.copy(cornerRadiusMm = radiusMm.coerceIn(0f, 40f)))
        }
    }

    fun setDraftCropCircle(circle: Boolean) {
        _uiState.update { s ->
            val draft = s.draftCrop ?: return@update s
            s.copy(draftCrop = draft.copy(circleCrop = circle))
        }
    }

    fun resetDraftCrop() {
        _uiState.update { s ->
            if (s.cropTargetId == null) return@update s
            s.copy(draftCrop = ComposerCropRect())
        }
    }

    fun applyDraftCrop() {
        val s = _uiState.value
        val targetId = s.cropTargetId ?: return
        val draft = s.draftCrop ?: return
        val obj = s.activePage.images.find { it.id == targetId } ?: return
        pushUndoSnapshot(currentSnapshot())
        // Adjust frame height proportionally to match cropped aspect if height fits cleanly
        val croppedAspect = ((obj.sourceWidthPx * draft.widthFraction) /
            (obj.sourceHeightPx * draft.heightFraction).coerceAtLeast(1f)).coerceIn(0.15f, 8f)
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val newH = if (draft.circleCrop) {
            minOf(obj.widthMm, obj.heightMm)
        } else {
            (obj.widthMm / croppedAspect).coerceIn(
                PageComposerConstants.MIN_SIZE_MM,
                if (s.allowOverflow) pageH * 2f else pageH
            )
        }
        val newW = if (draft.circleCrop) newH else obj.widthMm
        val (nx, ny) = PageComposerEngine.clampPositionToPage(
            xMm = obj.centerXMm - newW / 2f,
            yMm = obj.centerYMm - newH / 2f,
            widthMm = newW,
            heightMm = newH,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            allowOverflow = s.allowOverflow
        )
        updateActivePageImages { list ->
            list.map {
                if (it.id == targetId) {
                    it.copy(
                        crop = draft,
                        xMm = nx,
                        yMm = ny,
                        widthMm = newW,
                        heightMm = newH
                    )
                } else {
                    it
                }
            }
        }
        _uiState.update { it.copy(cropTargetId = null, draftCrop = null) }
    }

    fun cancelCropMode() {
        _uiState.update { it.copy(cropTargetId = null, draftCrop = null) }
    }

    // --- Replace Image ---

    fun replaceSelectedFromUri(uri: Uri, fitMode: ComposerFitMode) {
        val targetId = _uiState.value.primarySelected?.id ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val meta = fileHelper.inspectUri(uri)
                    val file = fileHelper.copyUriToTempFile(uri, meta.name)
                    val (wPx, hPx) = PageComposerExportEngine.readImageDimensions(file)
                    Triple(file, meta.name, wPx to hPx)
                }.getOrNull()
            } ?: return@launch

            val (file, name, dims) = result
            applyReplacement(targetId, file, name, dims.first, dims.second, fitMode)
        }
    }

    fun replaceSelectedFromFile(file: File, displayName: String, fitMode: ComposerFitMode) {
        val targetId = _uiState.value.primarySelected?.id ?: return
        if (!file.exists()) return
        viewModelScope.launch {
            val (wPx, hPx) = withContext(Dispatchers.IO) {
                PageComposerExportEngine.readImageDimensions(file)
            }
            applyReplacement(targetId, file, displayName, wPx, hPx, fitMode)
        }
    }

    private fun applyReplacement(
        targetId: String,
        file: File,
        displayName: String,
        wPx: Int,
        hPx: Int,
        fitMode: ComposerFitMode
    ) {
        pushUndoSnapshot(currentSnapshot())
        updateActivePageImages { list ->
            list.map { obj ->
                if (obj.id == targetId) {
                    obj.copy(
                        sourcePath = file.absolutePath,
                        displayName = displayName,
                        sourceWidthPx = wPx,
                        sourceHeightPx = hPx,
                        fitMode = fitMode
                    )
                } else {
                    obj
                }
            }
        }
        ensureBitmapsLoaded(_uiState.value.pages)
        _snackbarEvents.trySend(ComposerSnackbarEvent("Image replaced", withUndoAction = false))
    }

    // --- Copy / Cut / Paste / Duplicate / Duplicate to All Pages ---

    fun duplicateSelected() {
        val s = _uiState.value
        val selected = s.selectedObjects
        if (selected.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        var nextZ = (s.activePage.images.maxOfOrNull { it.zIndex } ?: 0) + 1
        val copies = selected.map { obj ->
            val (nx, ny) = PageComposerEngine.clampPositionToPage(
                xMm = obj.xMm + PageComposerConstants.DUPLICATE_OFFSET_MM,
                yMm = obj.yMm + PageComposerConstants.DUPLICATE_OFFSET_MM,
                widthMm = obj.widthMm,
                heightMm = obj.heightMm,
                pageWidthMm = pageW,
                pageHeightMm = pageH,
                allowOverflow = s.allowOverflow
            )
            obj.copy(
                id = UUID.randomUUID().toString(),
                xMm = nx,
                yMm = ny,
                isLocked = false,
                zIndex = nextZ++
            )
        }
        updateActivePageImages { it + copies }
        _uiState.update { it.copy(selectedIds = copies.map { c -> c.id }.toSet()) }
        _snackbarEvents.trySend(ComposerSnackbarEvent("Copied ${copies.size} image(s)"))
    }

    fun copyToClipboard() {
        val selected = _uiState.value.selectedObjects
        if (selected.isEmpty()) return
        _uiState.update { it.copy(clipboard = selected) }
        _snackbarEvents.trySend(ComposerSnackbarEvent("Copied to composer clipboard"))
    }

    fun cutToClipboard() {
        val s = _uiState.value
        val selected = s.selectedObjects
        if (selected.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        val removeIds = selected.map { it.id }.toSet()
        updateActivePageImages { list -> list.filterNot { it.id in removeIds } }
        _uiState.update {
            it.copy(
                clipboard = selected,
                selectedIds = emptySet()
            )
        }
        _snackbarEvents.trySend(ComposerSnackbarEvent("Cut to clipboard", withUndoAction = true))
    }

    fun pasteClipboard() {
        val s = _uiState.value
        if (s.clipboard.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        var nextZ = (s.activePage.images.maxOfOrNull { it.zIndex } ?: 0) + 1
        val pasted = s.clipboard.map { obj ->
            val (nx, ny) = PageComposerEngine.clampPositionToPage(
                xMm = obj.xMm + PageComposerConstants.DUPLICATE_OFFSET_MM,
                yMm = obj.yMm + PageComposerConstants.DUPLICATE_OFFSET_MM,
                widthMm = obj.widthMm,
                heightMm = obj.heightMm,
                pageWidthMm = pageW,
                pageHeightMm = pageH,
                allowOverflow = s.allowOverflow
            )
            obj.copy(
                id = UUID.randomUUID().toString(),
                xMm = nx,
                yMm = ny,
                isLocked = false,
                zIndex = nextZ++
            )
        }
        updateActivePageImages { it + pasted }
        _uiState.update { it.copy(selectedIds = pasted.map { p -> p.id }.toSet()) }
    }

    fun duplicateSelectedToAllPages() {
        val s = _uiState.value
        val selected = s.selectedObjects
        if (selected.isEmpty() || s.pages.size <= 1) return
        pushUndoSnapshot(currentSnapshot())
        val activeIdx = s.activePageIndex
        val updatedPages = s.pages.mapIndexed { idx, page ->
            if (idx == activeIdx) {
                page
            } else {
                var nextZ = (page.images.maxOfOrNull { it.zIndex } ?: 0) + 1
                val clones = selected.map { obj ->
                    obj.copy(id = UUID.randomUUID().toString(), zIndex = nextZ++)
                }
                page.copy(images = page.images + clones)
            }
        }
        _uiState.update { it.copy(pages = updatedPages) }
        _snackbarEvents.trySend(ComposerSnackbarEvent("Duplicated to all ${s.pages.size} pages"))
    }

    // --- Stroke & Shadow ---

    fun applyStrokeToSelected(stroke: ComposerStroke) {
        val s = _uiState.value
        val ids = s.selectedIds
        if (ids.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        updateActivePageImages { list ->
            list.map { obj ->
                if (obj.id in ids) obj.copy(stroke = stroke) else obj
            }
        }
        rememberRecentColor(stroke.colorArgb)
    }

    fun applyStrokeToAllImages(stroke: ComposerStroke) {
        pushUndoSnapshot(currentSnapshot())
        _uiState.update { s ->
            s.copy(
                pages = s.pages.map { page ->
                    page.copy(images = page.images.map { it.copy(stroke = stroke) })
                }
            )
        }
        rememberRecentColor(stroke.colorArgb)
        _snackbarEvents.trySend(ComposerSnackbarEvent("Applied border & shadow to all images"))
    }

    fun rememberRecentColor(argb: Long) {
        _uiState.update { s ->
            val updated = (listOf(argb) + s.recentColors.filterNot { it == argb }).take(8)
            s.copy(recentColors = updated)
        }
    }

    // --- Delete ---

    fun requestDeleteSelected() {
        val count = _uiState.value.selectedIds.size
        if (count == 0) return
        if (count >= 3) {
            _uiState.update { it.copy(showBulkDeleteConfirm = true) }
        } else {
            confirmDeleteSelected()
        }
    }

    fun dismissBulkDeleteConfirm() {
        _uiState.update { it.copy(showBulkDeleteConfirm = false) }
    }

    fun confirmDeleteSelected() {
        val s = _uiState.value
        val toRemove = s.selectedIds
        if (toRemove.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        updateActivePageImages { list -> list.filterNot { it.id in toRemove } }
        _uiState.update {
            it.copy(
                selectedIds = emptySet(),
                multiSelectMode = false,
                showBulkDeleteConfirm = false
            )
        }
        _snackbarEvents.trySend(
            ComposerSnackbarEvent(
                message = if (toRemove.size == 1) "Image deleted" else "${toRemove.size} images deleted",
                withUndoAction = true
            )
        )
    }

    // --- Z-order, Lock, Visibility, Alignment ---

    fun bringSelectedToFront() {
        val s = _uiState.value
        if (s.selectedIds.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        updateActivePageImages { list ->
            val unselected = list.filterNot { it.id in s.selectedIds }.sortedBy { it.zIndex }
            val selected = list.filter { it.id in s.selectedIds }.sortedBy { it.zIndex }
            (unselected + selected).mapIndexed { idx, obj -> obj.copy(zIndex = idx) }
        }
    }

    fun sendSelectedToBack() {
        val s = _uiState.value
        if (s.selectedIds.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        updateActivePageImages { list ->
            val unselected = list.filterNot { it.id in s.selectedIds }.sortedBy { it.zIndex }
            val selected = list.filter { it.id in s.selectedIds }.sortedBy { it.zIndex }
            (selected + unselected).mapIndexed { idx, obj -> obj.copy(zIndex = idx) }
        }
    }

    fun toggleLockSelected() {
        val s = _uiState.value
        val selected = s.selectedObjects
        if (selected.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        val targetLocked = !selected.all { it.isLocked }
        val ids = s.selectedIds
        updateActivePageImages { list ->
            list.map { if (it.id in ids) it.copy(isLocked = targetLocked) else it }
        }
    }

    fun toggleLayerLock(id: String) {
        pushUndoSnapshot(currentSnapshot())
        updateActivePageImages { list ->
            list.map { if (it.id == id) it.copy(isLocked = !it.isLocked) else it }
        }
    }

    fun toggleLayerVisibility(id: String) {
        pushUndoSnapshot(currentSnapshot())
        updateActivePageImages { list ->
            list.map { if (it.id == id) it.copy(isVisible = !it.isVisible) else it }
        }
    }

    fun moveLayerUpDown(id: String, moveForward: Boolean) {
        pushUndoSnapshot(currentSnapshot())
        updateActivePageImages { list ->
            val sorted = list.sortedBy { it.zIndex }.toMutableList()
            val idx = sorted.indexOfFirst { it.id == id }
            if (idx < 0) return@updateActivePageImages list
            val targetIdx = if (moveForward) idx + 1 else idx - 1
            if (targetIdx !in sorted.indices) return@updateActivePageImages list
            val item = sorted.removeAt(idx)
            sorted.add(targetIdx, item)
            sorted.mapIndexed { z, obj -> obj.copy(zIndex = z) }
        }
    }

    fun alignSelected(alignType: GroupAlignType) {
        val s = _uiState.value
        val selected = s.selectedObjects.filter { !it.isLocked }
        if (selected.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        val (pageW, pageH) = PageComposerEngine.pageDimensionsMm(s.landscape)
        val aligned = PageComposerEngine.alignObjects(
            selected = selected,
            alignType = alignType,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            marginMm = s.marginMm
        ).associateBy { it.id }
        updateActivePageImages { list -> list.map { aligned[it.id] ?: it } }
    }

    // --- Page management & Auto-Stack Layouts ---

    fun selectPage(index: Int) {
        _uiState.update { s ->
            val clamped = index.coerceIn(0, (s.pages.size - 1).coerceAtLeast(0))
            s.copy(activePageIndex = clamped, selectedIds = emptySet(), snapGuides = emptyList())
        }
    }

    fun addBlankPage() {
        pushUndoSnapshot(currentSnapshot())
        _uiState.update { s ->
            val next = s.pages + ComposerPage()
            s.copy(pages = next, activePageIndex = next.lastIndex, selectedIds = emptySet())
        }
    }

    fun deleteActivePage() {
        val s = _uiState.value
        if (s.pages.size <= 1) return
        pushUndoSnapshot(currentSnapshot())
        _uiState.update { state ->
            val next = state.pages.filterIndexed { idx, _ -> idx != state.activePageIndex }
            val nextIdx = state.activePageIndex.coerceIn(0, (next.size - 1).coerceAtLeast(0))
            state.copy(pages = next, activePageIndex = nextIdx, selectedIds = emptySet())
        }
    }

    fun applyAutoStackLayout(layout: AutoStackLayout) {
        val s = _uiState.value
        val allObjects = s.pages.flatMap { it.images.sortedBy { img -> img.zIndex } }
        if (allObjects.isEmpty()) return
        pushUndoSnapshot(currentSnapshot())
        val rebuilt = PageComposerEngine.buildAutoStackPages(
            allObjects = allObjects,
            layout = layout,
            landscape = s.landscape,
            marginMm = s.marginMm
        )
        _uiState.update {
            it.copy(
                pages = rebuilt,
                activePageIndex = 0,
                selectedIds = emptySet(),
                snapGuides = emptyList()
            )
        }
        _snackbarEvents.trySend(ComposerSnackbarEvent("Applied ${layout.label}"))
    }

    // --- High-res 300 DPI Export ---

    fun exportPdf(baseName: String, applyWatermark: Boolean) {
        val s = _uiState.value
        val safeBase = baseName.ifBlank { "Paperly1" }
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, exportProgressText = "Preparing 300 DPI A4 pages...") }
            runCatching {
                val outFile = File(fileHelper.exportsDir(), "$safeBase.pdf")
                PageComposerExportEngine.exportPagesToPdf(
                    pages = s.pages,
                    landscape = s.landscape,
                    outputFile = outFile,
                    applyWatermark = applyWatermark,
                    context = getApplication()
                ) { cur, total ->
                    _uiState.update { it.copy(exportProgressText = "Rendering page $cur of $total at 300 DPI...") }
                }
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(isExporting = false, exportProgressText = "", lastExportResult = result)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isExporting = false, exportProgressText = "") }
                _snackbarEvents.trySend(ComposerSnackbarEvent(err.message ?: "Export failed"))
            }
        }
    }

    fun exportImages(asPng: Boolean, baseName: String, applyWatermark: Boolean) {
        val s = _uiState.value
        val safeBase = baseName.ifBlank { "Paperly1" }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExporting = true,
                    exportProgressText = "Rendering 300 DPI ${if (asPng) "PNG" else "JPEG"}..."
                )
            }
            runCatching {
                PageComposerExportEngine.exportPagesAsImages(
                    pages = s.pages,
                    landscape = s.landscape,
                    asPng = asPng,
                    outputDir = fileHelper.exportsDir(),
                    baseName = safeBase,
                    applyWatermark = applyWatermark,
                    context = getApplication()
                ) { cur, total ->
                    _uiState.update { it.copy(exportProgressText = "Rendering page $cur of $total at 300 DPI...") }
                }
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(isExporting = false, exportProgressText = "", lastExportResult = result)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isExporting = false, exportProgressText = "") }
                _snackbarEvents.trySend(ComposerSnackbarEvent(err.message ?: "Image export failed"))
            }
        }
    }

    fun clearLastExportResult() {
        _uiState.update { it.copy(lastExportResult = null) }
    }

    override fun onCleared() {
        super.onCleared()
        _previewBitmaps.value.values.forEach { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        _previewBitmaps.value = emptyMap()
        _dragThumbBitmaps.value.values.forEach { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        _dragThumbBitmaps.value = emptyMap()
    }
}
