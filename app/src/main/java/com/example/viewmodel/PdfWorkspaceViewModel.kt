package com.example.viewmodel

import android.graphics.Bitmap
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PreferencesRepository
import com.example.model.AcroFormFieldItem
import com.example.model.CompressionMode
import com.example.model.CropConfig
import com.example.model.HeaderFooterConfig
import com.example.model.OcrLanguage
import com.example.model.PdfAnnotation
import com.example.model.PdfCompressionReport
import com.example.model.PdfEditTool
import com.example.model.PdfMetadataInfo
import com.example.model.PdfSearchMatch
import com.example.model.PdfWorkspaceTab
import com.example.model.WatermarkConfig
import com.example.service.FileHelperService
import com.example.service.OcrService
import com.example.service.PdfEncryptionCipher
import com.example.service.PdfPasswordRequiredException
import com.example.service.PdfPermissionConfig
import com.example.service.PdfSecurityEngine
import com.example.service.PdfSecurityInspection
import com.example.service.PdfService
import com.example.service.PdfUnlockStatus
import com.example.ui.components.MessageType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class PdfAnnotAlign {
    LEFT, CENTER_H, RIGHT, TOP, CENTER_V, BOTTOM
}

data class PdfUiState(
    val currentFile: File? = null,
    val fileName: String = "",
    val pageCount: Int = 0,
    val pageGeometries: List<PdfPageGeometry> = emptyList(),
    val currentPage: Int = 0,
    val activeTab: PdfWorkspaceTab = PdfWorkspaceTab.VIEW,
    val continuousScroll: Boolean = true,
    val horizontalPaging: Boolean = false,
    val fitMode: PdfFitMode = PdfFitMode.FIT_WIDTH,
    val darkReadingMode: Boolean = false,
    val zoomScale: Float = 1f,
    val isPasswordProtected: Boolean = false,
    val passwordError: String? = null,
    val securityInspection: PdfSecurityInspection = PdfSecurityInspection(),
    val wrongPasswordAttempts: Int = 0,
    val passwordCooldownActive: Boolean = false,
    val showOwnerUnlockDialog: Boolean = false,
    val ownerUnlockError: String? = null,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val searchQuery: String = "",
    val searchMatches: List<PdfSearchMatch> = emptyList(),
    val pageOrder: List<Int> = emptyList(),
    val selectedPages: Set<Int> = emptySet(),
    val pageRotations: Map<Int, Int> = emptyMap(),
    val activeEditTool: PdfEditTool = PdfEditTool.NONE,
    val activeAnnotateTool: PdfEditTool = PdfEditTool.HIGHLIGHT,
    val eraserActive: Boolean = false,
    val activeColorArgb: Int = 0xFFC4501B.toInt(),
    val activeStrokeWidthPt: Float = 2.5f,
    val activeOpacity: Float = 1f,
    val selectedAnnotationId: String? = null,
    val annotations: List<PdfAnnotation> = emptyList(),
    val watermark: WatermarkConfig = WatermarkConfig(),
    val headerFooter: HeaderFooterConfig = HeaderFooterConfig(),
    val cropConfig: CropConfig = CropConfig(),
    val acroFormFields: List<AcroFormFieldItem> = emptyList(),
    val extractedPagesText: List<String> = emptyList(),
    val hasTextLayer: Boolean = true,
    val compressionReport: PdfCompressionReport? = null,
    val metadata: PdfMetadataInfo = PdfMetadataInfo(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false
) {
    val fitWidth: Boolean
        get() = fitMode == PdfFitMode.FIT_WIDTH
    val canPrint: Boolean
        get() = !isPasswordProtected && (!securityInspection.hasRestrictions || securityInspection.canPrint)
    val canCopy: Boolean
        get() = !isPasswordProtected && (!securityInspection.hasRestrictions || securityInspection.canCopy)
    val canEdit: Boolean
        get() = !isPasswordProtected && (!securityInspection.hasRestrictions || securityInspection.canEdit)
    val canAnnotate: Boolean
        get() = !isPasswordProtected && (!securityInspection.hasRestrictions || securityInspection.canAnnotate)
}

class PdfWorkspaceViewModel(
    private val pdfService: PdfService,
    private val fileHelper: FileHelperService,
    private val prefsRepo: PreferencesRepository? = null
) : ViewModel() {

    private val _state = MutableStateFlow(PdfUiState())
    val state: StateFlow<PdfUiState> = _state.asStateFlow()

    private val bitmapCache = LruCache<String, Bitmap>(36)

    private val undoStack = ArrayDeque<List<PdfAnnotation>>()
    private val redoStack = ArrayDeque<List<PdfAnnotation>>()
    private var bgJob: Job? = null

    fun loadPdf(file: File, name: String) {
        bitmapCache.evictAll()
        undoStack.clear()
        redoStack.clear()
        val preservedFit = if (_state.value.fileName == name && _state.value.fitMode != PdfFitMode.CUSTOM) {
            _state.value.fitMode
        } else {
            PdfFitMode.FIT_WIDTH
        }
        _state.value = PdfUiState(
            currentFile = file,
            fileName = name,
            fitMode = preservedFit,
            isLoading = true
        )
        viewModelScope.launch {
            try {
                val inspection = pdfService.inspectSecurity(file)
                if (inspection.isUnsupportedEncryption || inspection.isCorrupt) {
                    _state.value = _state.value.copy(
                        securityInspection = inspection,
                        isLoading = false,
                        loadError = inspection.errorMessage ?: "Unable to open PDF. Unsupported encryption or damaged file."
                    )
                    return@launch
                }
                if (inspection.requiresOpenPassword) {
                    _state.value = _state.value.copy(
                        securityInspection = inspection,
                        isLoading = false,
                        isPasswordProtected = true
                    )
                    return@launch
                }

                val count = pdfService.getPageCount(file)
                val geometries = runCatching { pdfService.getPageGeometries(file) }.getOrDefault(emptyList())
                val savedFit = prefsRepo?.getPdfFitMode(name.trim()) ?: preservedFit
                val forms = runCatching { pdfService.getAcroFormFields(file) }.getOrDefault(emptyList())
                val meta = runCatching { pdfService.getMetadata(file) }.getOrDefault(PdfMetadataInfo())
                val text = if (inspection.canCopy) {
                    runCatching { pdfService.extractTextPerPage(file) }.getOrDefault(List(count) { "" })
                } else {
                    List(count) { "" }
                }
                val hasText = text.any { it.isNotBlank() }
                _state.value = _state.value.copy(
                    pageCount = count,
                    pageGeometries = geometries,
                    fitMode = savedFit,
                    pageOrder = (0 until count).toList(),
                    isPasswordProtected = false,
                    securityInspection = inspection,
                    isLoading = false,
                    acroFormFields = forms,
                    metadata = meta,
                    extractedPagesText = text,
                    hasTextLayer = hasText
                )
            } catch (_: PdfPasswordRequiredException) {
                val fallbackInspection = pdfService.inspectSecurity(file)
                _state.value = _state.value.copy(
                    securityInspection = fallbackInspection.copy(requiresOpenPassword = true, isEncrypted = true),
                    isLoading = false,
                    isPasswordProtected = true
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    loadError = e.message ?: "Unable to open PDF. The file may be corrupted or use unsupported encryption."
                )
            }
        }
    }

    fun unlockWithPassword(password: CharArray, onUnlockedFile: (File) -> Unit) {
        val src = _state.value.currentFile
        if (src == null) {
            PdfSecurityEngine.wipeChars(password)
            return
        }
        viewModelScope.launch {
            val attempts = _state.value.wrongPasswordAttempts
            if (attempts >= 5) {
                _state.value = _state.value.copy(passwordCooldownActive = true, passwordError = "Incorrect password")
                delay(1000L)
                _state.value = _state.value.copy(passwordCooldownActive = false)
            }
            _state.value = _state.value.copy(isLoading = true, passwordError = null)
            val unlocked = fileHelper.createDecryptedTempFile("session_unlocked", "pdf")
            val result = pdfService.unlockPdf(
                encryptedFile = src,
                password = password,
                outputFile = unlocked,
                requireOwnerPermission = false,
                wipePassword = true
            )
            when (result.status) {
                PdfUnlockStatus.SUCCESS -> {
                    _state.value = _state.value.copy(wrongPasswordAttempts = 0, passwordError = null)
                    onUnlockedFile(unlocked)
                    loadPdf(unlocked, _state.value.fileName)
                }
                PdfUnlockStatus.WRONG_PASSWORD, PdfUnlockStatus.NOT_OWNER_PASSWORD -> {
                    fileHelper.cleanupDecryptedTempFile(unlocked)
                    _state.value = _state.value.copy(
                        isLoading = false,
                        wrongPasswordAttempts = attempts + 1,
                        passwordError = "Incorrect password"
                    )
                }
                PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED -> {
                    fileHelper.cleanupDecryptedTempFile(unlocked)
                    _state.value = _state.value.copy(
                        isLoading = false,
                        passwordError = result.errorMessage ?: "Unsupported encryption or damaged file."
                    )
                }
            }
        }
    }

    fun openOwnerUnlockDialog() {
        _state.value = _state.value.copy(showOwnerUnlockDialog = true, ownerUnlockError = null)
    }

    fun dismissOwnerUnlockDialog() {
        _state.value = _state.value.copy(showOwnerUnlockDialog = false, ownerUnlockError = null)
    }

    fun unlockOwnerRestrictions(ownerPassword: CharArray, onUnlockedFile: (File) -> Unit) {
        val src = _state.value.currentFile
        if (src == null) {
            PdfSecurityEngine.wipeChars(ownerPassword)
            return
        }
        viewModelScope.launch {
            val attempts = _state.value.wrongPasswordAttempts
            if (attempts >= 5) {
                _state.value = _state.value.copy(passwordCooldownActive = true, ownerUnlockError = "Incorrect password")
                delay(1000L)
                _state.value = _state.value.copy(passwordCooldownActive = false)
            }
            _state.value = _state.value.copy(isLoading = true, ownerUnlockError = null)
            val unlocked = fileHelper.createDecryptedTempFile("owner_unlocked", "pdf")
            val result = pdfService.unlockPdf(
                encryptedFile = src,
                password = ownerPassword,
                outputFile = unlocked,
                requireOwnerPermission = true,
                wipePassword = true
            )
            when (result.status) {
                PdfUnlockStatus.SUCCESS -> {
                    _state.value = _state.value.copy(
                        showOwnerUnlockDialog = false,
                        ownerUnlockError = null,
                        wrongPasswordAttempts = 0
                    )
                    onUnlockedFile(unlocked)
                    loadPdf(unlocked, _state.value.fileName)
                }
                PdfUnlockStatus.WRONG_PASSWORD -> {
                    fileHelper.cleanupDecryptedTempFile(unlocked)
                    _state.value = _state.value.copy(
                        isLoading = false,
                        wrongPasswordAttempts = attempts + 1,
                        ownerUnlockError = "Incorrect password"
                    )
                }
                PdfUnlockStatus.NOT_OWNER_PASSWORD -> {
                    fileHelper.cleanupDecryptedTempFile(unlocked)
                    _state.value = _state.value.copy(
                        isLoading = false,
                        wrongPasswordAttempts = attempts + 1,
                        ownerUnlockError = "Enter the owner (permissions) password to remove restrictions."
                    )
                }
                PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED -> {
                    fileHelper.cleanupDecryptedTempFile(unlocked)
                    _state.value = _state.value.copy(
                        isLoading = false,
                        ownerUnlockError = result.errorMessage ?: "Unable to remove restrictions."
                    )
                }
            }
        }
    }

    fun currentDocumentKey(): String? = _state.value.currentFile?.absolutePath

    fun getBestCachedBitmap(pageIndex: Int, preferredWidthPx: Int, darkMode: Boolean): Bitmap? {
        val filePath = _state.value.currentFile?.absolutePath ?: return null
        val exactKey = "${filePath}_${pageIndex}_${preferredWidthPx}_$darkMode"
        bitmapCache.get(exactKey)?.takeIf { !it.isRecycled }?.let { return it }

        val prefix = "${filePath}_${pageIndex}_"
        val suffix = "_$darkMode"
        var bestBmp: Bitmap? = null
        var bestScore = Int.MAX_VALUE
        for ((k, bmp) in bitmapCache.snapshot()) {
            if (k.startsWith(prefix) && k.endsWith(suffix) && !bmp.isRecycled) {
                val diff = kotlin.math.abs(bmp.width - preferredWidthPx)
                val penalty = if (bmp.width < preferredWidthPx / 2) diff + 10_000 else diff
                if (penalty < bestScore) {
                    bestScore = penalty
                    bestBmp = bmp
                }
            }
        }
        return bestBmp
    }

    suspend fun getOrRenderPage(pageIndex: Int, widthPx: Int, darkMode: Boolean): Bitmap? {
        val file = _state.value.currentFile ?: return null
        val key = "${file.absolutePath}_${pageIndex}_${widthPx}_$darkMode"
        bitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return it }
        return runCatching {
            pdfService.renderPageBitmap(file, pageIndex, widthPx, darkMode).also { bmp ->
                bitmapCache.put(key, bmp)
            }
        }.getOrNull()
    }

    fun selectTab(tab: PdfWorkspaceTab) {
        _state.value = _state.value.copy(activeTab = tab)
    }

    fun setCurrentPage(pageIndex: Int) {
        val max = (_state.value.pageCount - 1).coerceAtLeast(0)
        _state.value = _state.value.copy(currentPage = pageIndex.coerceIn(0, max))
    }

    fun toggleContinuousScroll() {
        _state.value = _state.value.copy(continuousScroll = !_state.value.continuousScroll)
    }

    fun toggleHorizontalPaging() {
        val nextHoriz = !_state.value.horizontalPaging
        _state.value = _state.value.copy(
            horizontalPaging = nextHoriz,
            continuousScroll = if (nextHoriz) true else _state.value.continuousScroll
        )
    }

    fun selectFitMode(mode: PdfFitMode) {
        val targetMode = if (mode == PdfFitMode.CUSTOM) PdfFitMode.FIT_WIDTH else mode
        _state.value = _state.value.copy(
            fitMode = targetMode,
            zoomScale = 1f
        )
        val fileKey = _state.value.fileName.trim()
        if (fileKey.isNotBlank()) {
            viewModelScope.launch {
                runCatching { prefsRepo?.savePdfFitMode(fileKey, targetMode) }
            }
        }
    }

    fun toggleFitWidth() {
        val next = if (_state.value.fitMode == PdfFitMode.FIT_WIDTH) PdfFitMode.FIT_PAGE else PdfFitMode.FIT_WIDTH
        selectFitMode(next)
    }

    fun toggleDarkReadingMode() {
        _state.value = _state.value.copy(darkReadingMode = !_state.value.darkReadingMode)
    }

    fun setZoom(scale: Float) {
        val clamped = scale.coerceIn(0.35f, 4f)
        _state.value = _state.value.copy(
            fitMode = PdfFitMode.CUSTOM,
            zoomScale = clamped
        )
    }

    fun toggleDoubleTapZoom() {
        if (_state.value.fitMode == PdfFitMode.FIT_WIDTH) {
            setZoom(2f)
        } else {
            selectFitMode(PdfFitMode.FIT_WIDTH)
        }
    }

    fun searchText(query: String) {
        val matches = pdfService.searchPages(_state.value.extractedPagesText, query)
        _state.value = _state.value.copy(searchQuery = query, searchMatches = matches)
    }

    // --- Page Operations ---
    fun toggleSelectPage(pageIndex: Int) {
        val current = _state.value.selectedPages.toMutableSet()
        if (!current.add(pageIndex)) current.remove(pageIndex)
        _state.value = _state.value.copy(selectedPages = current)
    }

    fun movePage(fromPos: Int, toPos: Int) {
        val list = _state.value.pageOrder.toMutableList()
        if (fromPos in list.indices && toPos in list.indices) {
            val item = list.removeAt(fromPos)
            list.add(toPos, item)
            _state.value = _state.value.copy(pageOrder = list)
        }
    }

    fun rotateSelectedOrCurrent(deltaDeg: Int = 90) {
        val targets = _state.value.selectedPages.ifEmpty { setOf(_state.value.currentPage) }
        val rots = _state.value.pageRotations.toMutableMap()
        targets.forEach { idx -> rots[idx] = ((rots[idx] ?: 0) + deltaDeg) % 360 }
        _state.value = _state.value.copy(pageRotations = rots)
    }

    fun deleteSelectedPages() {
        val selected = _state.value.selectedPages
        if (selected.isEmpty()) return
        val remaining = _state.value.pageOrder.filterNot { it in selected }
        if (remaining.isEmpty()) return
        _state.value = _state.value.copy(pageOrder = remaining, selectedPages = emptySet())
    }

    fun duplicatePage(pageIndex: Int) {
        val list = _state.value.pageOrder.toMutableList()
        val pos = list.indexOf(pageIndex)
        if (pos >= 0) {
            list.add(pos + 1, pageIndex)
            _state.value = _state.value.copy(pageOrder = list)
        }
    }

    fun commitPageChanges(insertBlankAfter: Int? = null, onCommitted: (File) -> Unit, onError: (String) -> Unit) {
        val src = _state.value.currentFile ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            try {
                val out = fileHelper.createTempFile("pages_updated", "pdf")
                pdfService.applyPageOperations(
                    sourceFile = src,
                    outputFile = out,
                    pageOrderIndices = _state.value.pageOrder,
                    rotations = _state.value.pageRotations,
                    insertBlankAfterIndex = insertBlankAfter
                )
                onCommitted(out)
                loadPdf(out, _state.value.fileName)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isLoading = false)
                onError(e.message ?: "Failed to update PDF pages.")
            }
        }
    }

    fun mergeAnotherPdf(otherFile: File, onMerged: (File) -> Unit, onError: (String) -> Unit) {
        val src = _state.value.currentFile ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            try {
                val out = fileHelper.createTempFile("merged_pages", "pdf")
                pdfService.mergePdfs(listOf(src, otherFile), out)
                onMerged(out)
                loadPdf(out, _state.value.fileName)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isLoading = false)
                onError(e.message ?: "Failed to merge PDF.")
            }
        }
    }

    // --- Annotations & Editing ---
    fun setEditTool(tool: PdfEditTool) {
        _state.value = _state.value.copy(activeEditTool = tool, eraserActive = false)
    }

    fun setAnnotateTool(tool: PdfEditTool, eraser: Boolean = false) {
        _state.value = _state.value.copy(activeAnnotateTool = tool, eraserActive = eraser)
    }

    fun setEditColor(argb: Int) {
        _state.value = _state.value.copy(activeColorArgb = argb)
    }

    fun setStrokeWidthPt(widthPt: Float) {
        _state.value = _state.value.copy(activeStrokeWidthPt = widthPt.coerceIn(1f, 18f))
    }

    fun setAnnotationOpacity(opacity: Float) {
        _state.value = _state.value.copy(activeOpacity = opacity.coerceIn(0.15f, 1f))
    }

    fun selectAnnotation(id: String?) {
        _state.value = _state.value.copy(selectedAnnotationId = id)
    }

    fun addAnnotation(annotation: PdfAnnotation, selectAfter: Boolean = false) {
        undoStack.addLast(_state.value.annotations)
        redoStack.clear()
        _state.value = _state.value.copy(
            annotations = _state.value.annotations + annotation,
            selectedAnnotationId = if (selectAfter) annotation.id else _state.value.selectedAnnotationId,
            canUndo = undoStack.isNotEmpty(),
            canRedo = false
        )
    }

    fun commitAnnotationSnapshot() {
        undoStack.addLast(_state.value.annotations)
        redoStack.clear()
        _state.value = _state.value.copy(
            canUndo = undoStack.isNotEmpty(),
            canRedo = false
        )
    }

    fun updateAnnotationLive(id: String, transform: (PdfAnnotation) -> PdfAnnotation) {
        _state.value = _state.value.copy(
            annotations = _state.value.annotations.map { if (it.id == id) transform(it) else it }
        )
    }

    fun updateAnnotationCommitted(id: String, transform: (PdfAnnotation) -> PdfAnnotation) {
        undoStack.addLast(_state.value.annotations)
        redoStack.clear()
        _state.value = _state.value.copy(
            annotations = _state.value.annotations.map { if (it.id == id) transform(it) else it },
            canUndo = undoStack.isNotEmpty(),
            canRedo = false
        )
    }

    fun nudgeSelectedAnnotation(dxNorm: Float, dyNorm: Float) {
        val selId = _state.value.selectedAnnotationId ?: return
        updateAnnotationCommitted(selId) { ann ->
            when (ann) {
                is PdfAnnotation.TextBox -> ann.copy(
                    normX = (ann.normX + dxNorm).coerceIn(0.02f, 0.94f),
                    normY = (ann.normY + dyNorm).coerceIn(0.03f, 0.97f)
                )
                is PdfAnnotation.BitmapStamp -> ann.copy(
                    normX = (ann.normX + dxNorm).coerceIn(0f, (1f - ann.normWidth).coerceAtLeast(0f)),
                    normY = (ann.normY + dyNorm).coerceIn(0f, (1f - ann.normHeight).coerceAtLeast(0f))
                )
                else -> ann
            }
        }
    }

    fun alignSelectedAnnotation(align: PdfAnnotAlign) {
        val selId = _state.value.selectedAnnotationId ?: return
        updateAnnotationCommitted(selId) { ann ->
            when (ann) {
                is PdfAnnotation.TextBox -> {
                    val nx = when (align) {
                        PdfAnnotAlign.LEFT -> 0.06f
                        PdfAnnotAlign.CENTER_H -> 0.42f
                        PdfAnnotAlign.RIGHT -> 0.78f
                        else -> ann.normX
                    }
                    val ny = when (align) {
                        PdfAnnotAlign.TOP -> 0.07f
                        PdfAnnotAlign.CENTER_V -> 0.50f
                        PdfAnnotAlign.BOTTOM -> 0.93f
                        else -> ann.normY
                    }
                    ann.copy(normX = nx, normY = ny)
                }
                is PdfAnnotation.BitmapStamp -> {
                    val nx = when (align) {
                        PdfAnnotAlign.LEFT -> 0.04f
                        PdfAnnotAlign.CENTER_H -> ((1f - ann.normWidth) / 2f).coerceIn(0f, 1f)
                        PdfAnnotAlign.RIGHT -> (0.96f - ann.normWidth).coerceIn(0f, 1f)
                        else -> ann.normX
                    }
                    val ny = when (align) {
                        PdfAnnotAlign.TOP -> 0.04f
                        PdfAnnotAlign.CENTER_V -> ((1f - ann.normHeight) / 2f).coerceIn(0f, 1f)
                        PdfAnnotAlign.BOTTOM -> (0.96f - ann.normHeight).coerceIn(0f, 1f)
                        else -> ann.normY
                    }
                    ann.copy(normX = nx, normY = ny)
                }
                else -> ann
            }
        }
    }

    fun deleteAnnotationById(id: String) {
        val exists = _state.value.annotations.any { it.id == id }
        if (!exists) return
        undoStack.addLast(_state.value.annotations)
        redoStack.clear()
        _state.value = _state.value.copy(
            annotations = _state.value.annotations.filterNot { it.id == id },
            selectedAnnotationId = if (_state.value.selectedAnnotationId == id) null else _state.value.selectedAnnotationId,
            canUndo = undoStack.isNotEmpty(),
            canRedo = false
        )
    }

    fun eraseAnnotationAt(pageIndex: Int, normX: Float, normY: Float): Boolean {
        val tol = 0.045f
        val hit = _state.value.annotations.asReversed().firstOrNull { ann ->
            if (ann.pageIndex != pageIndex) return@firstOrNull false
            when (ann) {
                is PdfAnnotation.MarkupRect -> {
                    normX in (ann.normLeft - tol)..(ann.normRight + tol) &&
                        normY in (ann.normTop - tol)..(ann.normBottom + tol)
                }
                is PdfAnnotation.Shape -> {
                    val minX = minOf(ann.normStartX, ann.normEndX) - tol
                    val maxX = maxOf(ann.normStartX, ann.normEndX) + tol
                    val minY = minOf(ann.normStartY, ann.normEndY) - tol
                    val maxY = maxOf(ann.normStartY, ann.normEndY) + tol
                    normX in minX..maxX && normY in minY..maxY
                }
                is PdfAnnotation.FreehandPath -> {
                    ann.points.any { (px, py) ->
                        kotlin.math.abs(px - normX) <= tol && kotlin.math.abs(py - normY) <= tol
                    }
                }
                is PdfAnnotation.TextBox -> {
                    normX in (ann.normX - tol)..(ann.normX + 0.24f) &&
                        normY in (ann.normY - tol)..(ann.normY + tol)
                }
                is PdfAnnotation.BitmapStamp -> {
                    normX in (ann.normX - tol)..(ann.normX + ann.normWidth + tol) &&
                        normY in (ann.normY - tol)..(ann.normY + ann.normHeight + tol)
                }
            }
        } ?: return false
        deleteAnnotationById(hit.id)
        return true
    }

    fun clearAnnotationsForSave(keepEditableAnnotations: List<PdfAnnotation>) {
        _state.value = _state.value.copy(
            annotations = keepEditableAnnotations,
            selectedAnnotationId = null
        )
    }

    fun undoAnnotation() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_state.value.annotations)
        _state.value = _state.value.copy(
            annotations = prev,
            selectedAnnotationId = prev.find { it.id == _state.value.selectedAnnotationId }?.id,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
    }

    fun redoAnnotation() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_state.value.annotations)
        _state.value = _state.value.copy(
            annotations = next,
            selectedAnnotationId = next.find { it.id == _state.value.selectedAnnotationId }?.id,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
    }

    fun updateWatermark(watermark: WatermarkConfig) {
        _state.value = _state.value.copy(watermark = watermark)
    }

    fun updateHeaderFooter(hf: HeaderFooterConfig) {
        _state.value = _state.value.copy(headerFooter = hf)
    }

    fun updateCrop(crop: CropConfig) {
        _state.value = _state.value.copy(cropConfig = crop)
    }

    fun bakeAnnotationsToPdf(onSaved: (File) -> Unit, onError: (String) -> Unit) {
        val src = _state.value.currentFile ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            try {
                val out = fileHelper.createTempFile("annotated", "pdf")
                pdfService.bakeEditsAndSave(
                    sourceFile = src,
                    outputFile = out,
                    annotations = _state.value.annotations,
                    watermark = _state.value.watermark,
                    headerFooter = _state.value.headerFooter,
                    cropConfig = _state.value.cropConfig
                )
                onSaved(out)
                loadPdf(out, _state.value.fileName)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isLoading = false)
                onError(e.message ?: "Failed to apply edits.")
            }
        }
    }

    fun bakeEditsToTempCopy(onReady: (File) -> Unit, onError: (String) -> Unit) {
        val src = _state.value.currentFile ?: return
        val s = _state.value
        val needsBake = s.annotations.isNotEmpty() ||
            s.watermark.text.isNotBlank() ||
            s.headerFooter.headerText.isNotBlank() ||
            s.headerFooter.footerText.isNotBlank() ||
            s.cropConfig.leftPercent > 0f ||
            s.cropConfig.rightPercent > 0f ||
            s.cropConfig.topPercent > 0f ||
            s.cropConfig.bottomPercent > 0f
        if (!needsBake) {
            onReady(src)
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            try {
                val out = fileHelper.createTempFile("share_edited", "pdf")
                pdfService.bakeEditsAndSave(
                    sourceFile = src,
                    outputFile = out,
                    annotations = s.annotations,
                    watermark = s.watermark,
                    headerFooter = s.headerFooter,
                    cropConfig = s.cropConfig
                )
                _state.value = _state.value.copy(isLoading = false)
                onReady(out)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isLoading = false)
                onError(e.message ?: "Failed to prepare edited PDF for sharing.")
            }
        }
    }

    // --- Forms ---
    fun updateFormField(name: String, newValue: String, isChecked: Boolean) {
        _state.value = _state.value.copy(
            acroFormFields = _state.value.acroFormFields.map {
                if (it.fullyQualifiedName == name) it.copy(value = newValue, isChecked = isChecked) else it
            }
        )
    }

    fun saveFormFields(flatten: Boolean, onSaved: (File) -> Unit, onError: (String) -> Unit) {
        val src = _state.value.currentFile ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            try {
                val out = fileHelper.createTempFile("form_filled", "pdf")
                pdfService.saveAcroFormFields(src, out, _state.value.acroFormFields, flatten)
                onSaved(out)
                loadPdf(out, _state.value.fileName)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isLoading = false)
                onError(e.message ?: "Failed to save form fields.")
            }
        }
    }

    // --- OCR & Searchable PDF ---
    fun runOcrOnPdf(
        language: OcrLanguage,
        makeSearchablePdf: Boolean,
        mainVm: MainViewModel
    ) {
        val src = _state.value.currentFile ?: return
        mainVm.runTask("Running On-Device OCR", "Scanning pages (${language.label})...") { update ->
            if (makeSearchablePdf) {
                val out = fileHelper.createTempFile("searchable", "pdf")
                val (savedFile, pages) = pdfService.makeSearchablePdfWithOcr(src, out, language) { page, total ->
                    update("OCR page $page of $total...", page.toFloat() / total.coerceAtLeast(1))
                }
                mainVm.updateActiveSessionFile(savedFile)
                _state.value = _state.value.copy(
                    currentFile = savedFile,
                    extractedPagesText = pages,
                    hasTextLayer = pages.any { it.isNotBlank() }
                )
                mainVm.showToast("Searchable PDF created with OCR text layer.")
            } else {
                val total = _state.value.pageCount
                val pages = mutableListOf<String>()
                for (i in 0 until total) {
                    update("Scanning page ${i + 1} of $total...", (i + 1).toFloat() / total.coerceAtLeast(1))
                    val bmp = pdfService.renderPageBitmap(src, i, targetWidthPx = 1440)
                    try {
                        val res = mainVm.ocrService.recognizeBitmap(bmp, language)
                        pages.add(res.fullText)
                    } finally {
                        bmp.recycle()
                    }
                }
                _state.value = _state.value.copy(
                    extractedPagesText = pages,
                    hasTextLayer = pages.any { it.isNotBlank() }
                )
                mainVm.showToast("OCR extracted text from $total pages.")
            }
        }
    }

    suspend fun extractSinglePageOcr(
        pageIndex: Int,
        language: OcrLanguage,
        ocrService: OcrService
    ): String {
        val src = _state.value.currentFile ?: return ""
        val bmp = pdfService.renderPageBitmap(src, pageIndex, targetWidthPx = 1440)
        return try {
            val res = ocrService.recognizeBitmap(bmp, language)
            val existing = _state.value.extractedPagesText.toMutableList()
            while (existing.size <= pageIndex) existing.add("")
            existing[pageIndex] = res.fullText
            _state.value = _state.value.copy(
                extractedPagesText = existing,
                hasTextLayer = existing.any { it.isNotBlank() }
            )
            res.fullText
        } finally {
            bmp.recycle()
        }
    }

    // --- Compress ---
    fun runCompression(
        mode: CompressionMode,
        dpi: Int,
        jpegQuality: Int,
        targetSizeMb: Float?,
        mainVm: MainViewModel
    ) {
        val src = _state.value.currentFile ?: return
        mainVm.runTask("Compressing PDF", "Mode: ${mode.label}") { update ->
            val out = fileHelper.createTempFile("compressed", "pdf")
            val targetBytes = targetSizeMb?.let { (it * 1024f * 1024f).toLong() }
            val report = pdfService.compressPdf(src, out, mode, dpi, jpegQuality, targetBytes) { page, total, status ->
                update(status, if (total > 0) page.toFloat() / total else null)
            }
            _state.value = _state.value.copy(compressionReport = report)
            mainVm.showToast("Compressed: ${report.savedPercent}% saved")
        }
    }

    fun applyCompressedPdf(mainVm: MainViewModel) {
        val report = _state.value.compressionReport ?: return
        mainVm.updateActiveSessionFile(report.outputFile)
        loadPdf(report.outputFile, _state.value.fileName)
    }

    // --- Protect & Metadata ---
    fun updateMetadataFields(meta: PdfMetadataInfo) {
        _state.value = _state.value.copy(metadata = meta)
    }

    fun saveMetadata(clearAll: Boolean, mainVm: MainViewModel) {
        val src = _state.value.currentFile ?: return
        mainVm.runTask("Updating Metadata", if (clearAll) "Removing metadata..." else "Saving properties...") {
            val out = fileHelper.createTempFile("meta_updated", "pdf")
            pdfService.updateMetadata(src, out, _state.value.metadata, clearAll)
            mainVm.updateActiveSessionFile(out)
            loadPdf(out, _state.value.fileName)
        }
    }

    fun protectWithPassword(
        openPassword: CharArray,
        ownerPassword: CharArray?,
        permissions: PdfPermissionConfig,
        mainVm: MainViewModel,
        onEncryptedReady: (File) -> Unit
    ) {
        val src = _state.value.currentFile
        if (src == null) {
            PdfSecurityEngine.wipeChars(openPassword)
            PdfSecurityEngine.wipeChars(ownerPassword)
            return
        }
        if (openPassword.isEmpty() && (ownerPassword == null || ownerPassword.isEmpty())) {
            PdfSecurityEngine.wipeChars(openPassword)
            PdfSecurityEngine.wipeChars(ownerPassword)
            mainVm.showToast("Enter a password first.", MessageType.ERROR)
            return
        }
        mainVm.runTask("Encrypting PDF", "Applying AES-256 protection...") {
            val out = fileHelper.createTempFile("protected", "pdf")
            pdfService.protectPdf(
                sourceFile = src,
                outputFile = out,
                openPassword = openPassword,
                ownerPassword = ownerPassword,
                permissions = permissions,
                wipePasswords = true
            )
            onEncryptedReady(out)
        }
    }

    fun protectWithPassword(password: String, mainVm: MainViewModel, onEncryptedReady: (File) -> Unit) {
        val chars = password.toCharArray()
        protectWithPassword(
            openPassword = chars,
            ownerPassword = null,
            permissions = PdfPermissionConfig(),
            mainVm = mainVm,
            onEncryptedReady = onEncryptedReady
        )
    }

    override fun onCleared() {
        bgJob?.cancel()
        bitmapCache.evictAll()
        super.onCleared()
    }
}
