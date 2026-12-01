package com.example.viewmodel

import android.graphics.Bitmap
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.service.PdfPasswordRequiredException
import com.example.service.PdfService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class PdfUiState(
    val currentFile: File? = null,
    val fileName: String = "",
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    val activeTab: PdfWorkspaceTab = PdfWorkspaceTab.VIEW,
    val continuousScroll: Boolean = true,
    val fitWidth: Boolean = true,
    val darkReadingMode: Boolean = false,
    val zoomScale: Float = 1f,
    val isPasswordProtected: Boolean = false,
    val passwordError: String? = null,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val searchQuery: String = "",
    val searchMatches: List<PdfSearchMatch> = emptyList(),
    val pageOrder: List<Int> = emptyList(),
    val selectedPages: Set<Int> = emptySet(),
    val pageRotations: Map<Int, Int> = emptyMap(),
    val activeEditTool: PdfEditTool = PdfEditTool.NONE,
    val activeColorArgb: Int = 0xFFC4501B.toInt(),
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
)

class PdfWorkspaceViewModel(
    private val pdfService: PdfService,
    private val fileHelper: FileHelperService
) : ViewModel() {

    private val _state = MutableStateFlow(PdfUiState())
    val state: StateFlow<PdfUiState> = _state.asStateFlow()

    private val bitmapCache = object : LruCache<String, Bitmap>(24) {
        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
            if (evicted && !oldValue.isRecycled) {
                oldValue.recycle()
            }
        }
    }

    private val undoStack = ArrayDeque<List<PdfAnnotation>>()
    private val redoStack = ArrayDeque<List<PdfAnnotation>>()
    private var bgJob: Job? = null

    fun loadPdf(file: File, name: String) {
        bitmapCache.evictAll()
        undoStack.clear()
        redoStack.clear()
        _state.value = PdfUiState(
            currentFile = file,
            fileName = name,
            isLoading = true
        )
        viewModelScope.launch {
            try {
                val count = pdfService.getPageCount(file)
                val forms = runCatching { pdfService.getAcroFormFields(file) }.getOrDefault(emptyList())
                val meta = runCatching { pdfService.getMetadata(file) }.getOrDefault(PdfMetadataInfo())
                val text = runCatching { pdfService.extractTextPerPage(file) }.getOrDefault(List(count) { "" })
                val hasText = text.any { it.isNotBlank() }
                _state.value = _state.value.copy(
                    pageCount = count,
                    pageOrder = (0 until count).toList(),
                    isPasswordProtected = false,
                    isLoading = false,
                    acroFormFields = forms,
                    metadata = meta,
                    extractedPagesText = text,
                    hasTextLayer = hasText
                )
            } catch (_: PdfPasswordRequiredException) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    isPasswordProtected = true
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    loadError = e.message ?: "Unable to open PDF. The file may be corrupted."
                )
            }
        }
    }

    fun unlockWithPassword(password: String, onUnlockedFile: (File) -> Unit) {
        val src = _state.value.currentFile ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, passwordError = null)
            try {
                val unlocked = fileHelper.createTempFile("unlocked", "pdf")
                pdfService.unlockPdf(src, password, unlocked)
                onUnlockedFile(unlocked)
                loadPdf(unlocked, _state.value.fileName)
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    passwordError = e.message ?: "Incorrect password."
                )
            }
        }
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

    fun toggleFitWidth() {
        _state.value = _state.value.copy(fitWidth = !_state.value.fitWidth)
    }

    fun toggleDarkReadingMode() {
        _state.value = _state.value.copy(darkReadingMode = !_state.value.darkReadingMode)
    }

    fun setZoom(scale: Float) {
        _state.value = _state.value.copy(zoomScale = scale.coerceIn(0.6f, 4f))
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

    // --- Annotations & Editing ---
    fun setEditTool(tool: PdfEditTool) {
        _state.value = _state.value.copy(activeEditTool = tool)
    }

    fun setEditColor(argb: Int) {
        _state.value = _state.value.copy(activeColorArgb = argb)
    }

    fun addAnnotation(annotation: PdfAnnotation) {
        undoStack.addLast(_state.value.annotations)
        redoStack.clear()
        _state.value = _state.value.copy(
            annotations = _state.value.annotations + annotation,
            canUndo = undoStack.isNotEmpty(),
            canRedo = false
        )
    }

    fun undoAnnotation() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_state.value.annotations)
        _state.value = _state.value.copy(
            annotations = prev,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
    }

    fun redoAnnotation() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_state.value.annotations)
        _state.value = _state.value.copy(
            annotations = next,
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
        mainVm.showToast("Applied compressed PDF to workspace.")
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
            mainVm.showToast(if (clearAll) "All PDF metadata stripped." else "PDF metadata updated.")
        }
    }

    fun protectWithPassword(password: String, mainVm: MainViewModel, onEncryptedReady: (File) -> Unit) {
        val src = _state.value.currentFile ?: return
        if (password.isBlank()) {
            mainVm.showToast("Enter a password first.")
            return
        }
        mainVm.runTask("Encrypting PDF", "Applying 128-bit password protection...") {
            val out = fileHelper.createTempFile("protected", "pdf")
            pdfService.setPassword(src, out, password)
            onEncryptedReady(out)
            mainVm.showToast("PDF password protection applied. Ready to save or share.")
        }
    }

    override fun onCleared() {
        bgJob?.cancel()
        bitmapCache.evictAll()
        super.onCleared()
    }
}
