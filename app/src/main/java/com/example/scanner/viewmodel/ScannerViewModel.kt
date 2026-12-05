package com.example.scanner.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.OcrLanguage
import com.example.model.PdfPageSize
import com.example.scanner.detection.DocumentEdgeDetector
import com.example.scanner.export.ScanExportEngine
import com.example.scanner.filters.DocumentFilterEngine
import com.example.scanner.model.AspectPreset
import com.example.scanner.model.CameraAccessState
import com.example.scanner.model.CameraGuidance
import com.example.scanner.model.CropState
import com.example.scanner.model.ExportedScanResult
import com.example.scanner.model.PreviewCropDraft
import com.example.scanner.model.ScanCategoryMode
import com.example.scanner.model.ScanExportFormat
import com.example.scanner.model.ScanExportOptions
import com.example.scanner.model.ScanFilterParams
import com.example.scanner.model.ScanFilterType
import com.example.scanner.model.ScanObjectType
import com.example.scanner.model.ScanQuad
import com.example.scanner.model.ScannedPage
import com.example.scanner.model.ScannerStep
import com.example.scanner.perspective.PerspectiveTransformEngine
import com.example.service.FileHelperService
import com.example.service.OcrService
import com.example.ui.components.MessageType
import com.example.watermark.PaperlyWatermarkRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class ScannerUiState(
    val step: ScannerStep = ScannerStep.PRE_PERMISSION,
    val cameraAccessState: CameraAccessState = CameraAccessState.CHECKING,
    val cameraErrorDetail: String? = null,
    val isDetectorReady: Boolean = false,
    val showFirstTimeTip: Boolean = true,

    // Live Camera Controls
    val flashEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val isFrontCamera: Boolean = false,
    val hasFrontCamera: Boolean = false,
    val showGrid: Boolean = true,
    val smartScanEnabled: Boolean = true,
    val scanCategoryMode: ScanCategoryMode = ScanCategoryMode.AUTO,
    val autoCaptureEnabled: Boolean = false,
    val batchModeEnabled: Boolean = false,
    val zoomRatio: Float = 1f,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 4f,

    // Live Detection Overlay
    val liveQuad: ScanQuad? = null,
    val detectedObjectType: ScanObjectType = ScanObjectType.UNKNOWN,
    val analysisAspectRatio: Float? = null,
    val autoCaptureProgress: Float = 0f,
    val guidance: CameraGuidance = CameraGuidance.PLACE_DOC,

    // Multi-page Stack
    val pages: List<ScannedPage> = emptyList(),
    val selectedPageIndex: Int = 0,

    // Crop Review
    val cropDraft: PreviewCropDraft? = null,
    val showWarpedPreviewInCrop: Boolean = false,
    val cropLiveWarpedBitmap: Bitmap? = null,

    // Enhance Screen
    val enhanceBeforeBitmap: Bitmap? = null,
    val enhanceAfterBitmap: Bitmap? = null,
    val isApplyingFilter: Boolean = false,

    // Export Screen
    val exportOptions: ScanExportOptions = ScanExportOptions(fileName = "Scan"),
    val exportedResult: ExportedScanResult? = null,

    // Shared Busy / Progress Overlay
    val isBusy: Boolean = false,
    val busyTitle: String = "",
    val busyDetail: String = "",
    val busyProgress: Float? = null,
    val showUnsavedDiscardDialog: Boolean = false
) {
    val hasUnsavedScans: Boolean
        get() = pages.isNotEmpty() || cropDraft != null
}

data class ScannerToastEvent(
    val message: String,
    val type: MessageType = MessageType.INFO
)

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val fileHelper = FileHelperService(application)
    val edgeDetector = DocumentEdgeDetector()
    private val perspectiveEngine = PerspectiveTransformEngine()
    private val filterEngine = DocumentFilterEngine()
    private val ocrService = OcrService()
    private val exportEngine = ScanExportEngine(perspectiveEngine, filterEngine, ocrService)

    private val sessionDir: File by lazy {
        File(application.cacheDir, "scanner_session").apply {
            if (!exists()) mkdirs()
        }
    }

    private val _state = MutableStateFlow(
        ScannerUiState(
            exportOptions = ScanExportOptions(fileName = exportEngine.defaultScanTitle())
        )
    )
    val state: StateFlow<ScannerUiState> = _state.asStateFlow()

    // Dedicated high-frequency crop state flow in image pixel coordinates so pointer moves
    // redraw only the Canvas without recomposing the rest of ScannerCropStepScreen.
    private val _cropState = MutableStateFlow<CropState?>(null)
    val cropState: StateFlow<CropState?> = _cropState.asStateFlow()

    private val _autoCaptureTrigger = Channel<Unit>(Channel.CONFLATED)
    val autoCaptureTrigger = _autoCaptureTrigger.receiveAsFlow()

    private val _toast = Channel<ScannerToastEvent>(Channel.BUFFERED)
    val toast = _toast.receiveAsFlow()

    private val isAnalyzingFrame = AtomicBoolean(false)
    private var lastAnalysisMs = 0L
    private var lastAutoCaptureMs = 0L
    private var activeTaskJob: Job? = null
    private var filterPreviewJob: Job? = null
    private var cropPreviewJob: Job? = null
    private val recentDetectedTypes = ArrayDeque<ScanObjectType>(5)

    init {
        viewModelScope.launch(Dispatchers.Default) {
            // Brief warm-up marker for detector readiness indicator
            _state.value = _state.value.copy(isDetectorReady = true)
        }
    }

    fun dismissFirstTimeTip() {
        _state.value = _state.value.copy(showFirstTimeTip = false)
    }

    fun setCameraAccessState(accessState: CameraAccessState, detail: String? = null) {
        val nextStep = if (accessState == CameraAccessState.READY && _state.value.step == ScannerStep.PRE_PERMISSION) {
            ScannerStep.CAMERA
        } else if (accessState == CameraAccessState.PRE_PERMISSION) {
            ScannerStep.PRE_PERMISSION
        } else {
            _state.value.step
        }
        _state.value = _state.value.copy(
            cameraAccessState = accessState,
            cameraErrorDetail = detail,
            step = nextStep
        )
    }

    fun updateHardwareCapabilities(
        hasFlash: Boolean,
        hasFront: Boolean,
        minZoom: Float,
        maxZoom: Float
    ) {
        val safeMin = minZoom.coerceAtLeast(0.5f)
        val safeMax = maxZoom.coerceAtLeast(safeMin)
        _state.value = _state.value.copy(
            hasFlashUnit = hasFlash,
            hasFrontCamera = hasFront,
            minZoomRatio = safeMin,
            maxZoomRatio = safeMax,
            zoomRatio = _state.value.zoomRatio.coerceIn(safeMin, safeMax)
        )
    }

    fun toggleFlash() {
        if (!_state.value.hasFlashUnit) return
        _state.value = _state.value.copy(flashEnabled = !_state.value.flashEnabled)
    }

    fun toggleFrontBackCamera() {
        if (!_state.value.hasFrontCamera) return
        edgeDetector.resetTracking()
        _state.value = _state.value.copy(
            isFrontCamera = !_state.value.isFrontCamera,
            flashEnabled = false,
            liveQuad = null,
            autoCaptureProgress = 0f
        )
    }

    fun toggleGrid() {
        _state.value = _state.value.copy(showGrid = !_state.value.showGrid)
    }

    fun toggleSmartScan() {
        setSmartScanEnabled(!_state.value.smartScanEnabled)
    }

    fun setSmartScanEnabled(enabled: Boolean) {
        edgeDetector.resetTracking()
        recentDetectedTypes.clear()
        val curMode = _state.value.scanCategoryMode
        _state.value = _state.value.copy(
            smartScanEnabled = enabled,
            liveQuad = null,
            autoCaptureProgress = 0f,
            detectedObjectType = if (enabled) (curMode.forcedType ?: ScanObjectType.UNKNOWN) else ScanObjectType.UNKNOWN,
            guidance = if (enabled) CameraGuidance.PLACE_DOC else CameraGuidance.PRO_SCAN_OFF
        )
    }

    fun setScanCategoryMode(mode: ScanCategoryMode) {
        edgeDetector.resetTracking()
        recentDetectedTypes.clear()
        _state.value = _state.value.copy(
            scanCategoryMode = mode,
            detectedObjectType = mode.forcedType ?: ScanObjectType.UNKNOWN,
            autoCaptureProgress = 0f
        )
    }

    fun toggleAutoCapture() {
        val next = !_state.value.autoCaptureEnabled
        if (next && !_state.value.smartScanEnabled) {
            setSmartScanEnabled(true)
        }
        edgeDetector.resetTracking()
        _state.value = _state.value.copy(autoCaptureEnabled = next, autoCaptureProgress = 0f)
    }

    fun toggleBatchMode() {
        val next = !_state.value.batchModeEnabled
        _state.value = _state.value.copy(batchModeEnabled = next)
    }

    fun setZoomRatio(zoom: Float) {
        val clamped = zoom.coerceIn(_state.value.minZoomRatio, _state.value.maxZoomRatio)
        _state.value = _state.value.copy(zoomRatio = clamped)
    }

    /**
     * Throttled live CameraX frame analysis (~8-10 fps) on background executor/coroutine.
     * Always closes imageProxy.
     */
    fun analyzeCameraFrame(imageProxy: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        if (_state.value.step != ScannerStep.CAMERA ||
            !_state.value.smartScanEnabled ||
            now - lastAnalysisMs < 110L ||
            !isAnalyzingFrame.compareAndSet(false, true)
        ) {
            if (_state.value.step == ScannerStep.CAMERA && !_state.value.smartScanEnabled && _state.value.liveQuad != null) {
                _state.value = _state.value.copy(
                    liveQuad = null,
                    autoCaptureProgress = 0f,
                    guidance = CameraGuidance.PRO_SCAN_OFF
                )
            }
            imageProxy.close()
            return
        }
        lastAnalysisMs = now

        val isFront = _state.value.isFrontCamera
        val autoCap = _state.value.autoCaptureEnabled
        val forcedType = _state.value.scanCategoryMode.forcedType

        viewModelScope.launch(Dispatchers.Default) {
            try {
                val res = edgeDetector.detectFromImageProxy(
                    imageProxy = imageProxy,
                    isFrontCamera = isFront,
                    forcedType = forcedType
                )
                val (smoothed, stableFrames) = edgeDetector.updateSmoothedQuad(res.quad)
                val stableType = if (forcedType != null) {
                    forcedType
                } else if (res.quad != null && res.objectType != ScanObjectType.UNKNOWN) {
                    recentDetectedTypes.addLast(res.objectType)
                    while (recentDetectedTypes.size > 4) recentDetectedTypes.removeFirst()
                    recentDetectedTypes.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: res.objectType
                } else if (smoothed == null) {
                    recentDetectedTypes.clear()
                    ScanObjectType.UNKNOWN
                } else {
                    _state.value.detectedObjectType
                }

                val neededFrames = 9 // ~1 second at 9 fps
                val autoProgress = if (autoCap && smoothed != null) {
                    (stableFrames.toFloat() / neededFrames).coerceIn(0f, 1f)
                } else 0f

                val minFilledFrac = if (stableType == ScanObjectType.ID_CARD || stableType == ScanObjectType.BUSINESS_CARD) {
                    0.075f
                } else {
                    0.16f
                }

                val guidance = when {
                    !_state.value.smartScanEnabled -> CameraGuidance.PRO_SCAN_OFF
                    res.isLowLight && !_state.value.flashEnabled -> CameraGuidance.LOW_LIGHT
                    smoothed == null -> CameraGuidance.PLACE_DOC
                    res.areaFraction in 0.01f..minFilledFrac -> CameraGuidance.MOVE_CLOSER
                    autoCap && stableFrames in 2 until neededFrames -> CameraGuidance.HOLD_STEADY
                    else -> CameraGuidance.DOC_DETECTED
                }

                _state.value = _state.value.copy(
                    liveQuad = smoothed,
                    detectedObjectType = stableType,
                    analysisAspectRatio = res.analysisAspectRatio ?: _state.value.analysisAspectRatio,
                    autoCaptureProgress = autoProgress,
                    guidance = guidance
                )

                if (autoCap &&
                    _state.value.smartScanEnabled &&
                    smoothed != null &&
                    stableFrames >= neededFrames &&
                    now - lastAutoCaptureMs > 2400L &&
                    !_state.value.isBusy
                ) {
                    lastAutoCaptureMs = now
                    edgeDetector.resetTracking()
                    _autoCaptureTrigger.trySend(Unit)
                }
            } finally {
                imageProxy.close()
                isAnalyzingFrame.set(false)
            }
        }
    }

    fun playShutterFeedback() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
            viewModelScope.launch {
                kotlinx.coroutines.delay(180)
                tg.release()
            }
        }
    }

    fun createCaptureTempFile(): File {
        return File(sessionDir, "raw_${UUID.randomUUID().toString().take(8)}.jpg")
    }

    /**
     * Called when camera finishes capturing a full-resolution JPEG file.
     */
    fun onPhotoCaptured(rawFile: File) {
        playShutterFeedback()
        viewModelScope.launch {
            if (_state.value.batchModeEnabled) {
                addBatchCapturedPage(rawFile)
            } else {
                openCropReviewForNewFile(rawFile)
            }
        }
    }

    fun onGalleryImagesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Importing images",
                busyDetail = "Preparing ${uris.size} photo(s)...",
                busyProgress = null
            )
            try {
                if (uris.size == 1 && _state.value.pages.isEmpty() && !_state.value.batchModeEnabled) {
                    val info = fileHelper.inspectUri(uris.first())
                    val raw = fileHelper.copyUriToTempFile(uris.first(), info.name)
                    _state.value = _state.value.copy(isBusy = false)
                    openCropReviewForNewFile(raw)
                } else {
                    val newPages = mutableListOf<ScannedPage>()
                    uris.forEachIndexed { idx, uri ->
                        _state.value = _state.value.copy(
                            busyDetail = "Detecting edges ${idx + 1}/${uris.size}...",
                            busyProgress = (idx + 1).toFloat() / uris.size
                        )
                        val info = fileHelper.inspectUri(uri)
                        val raw = fileHelper.copyUriToTempFile(uri, info.name)
                        val oriented = perspectiveEngine.loadOrientedBitmap(raw, 0, 1200)
                        val smartEnabled = _state.value.smartScanEnabled
                        val forcedType = _state.value.scanCategoryMode.forcedType
                        val det = try {
                            if (smartEnabled) edgeDetector.detectFromBitmap(oriented, forcedType = forcedType) else null
                        } finally {
                            oriented.recycle()
                        }
                        val quad = det?.quad ?: ScanQuad.FULL
                        val objType = det?.objectType ?: forcedType ?: ScanObjectType.UNKNOWN
                        val preset = if (objType == ScanObjectType.ID_CARD) AspectPreset.ID_CARD else AspectPreset.AUTO
                        val page = buildProcessedPage(
                            rawFile = raw,
                            quad = quad,
                            aspectPreset = preset,
                            detectedObjectType = objType,
                            rotationDegrees = 0,
                            filterParams = ScanFilterParams()
                        )
                        newPages.add(page)
                    }
                    val updated = _state.value.pages + newPages
                    val targetIdx = (updated.size - 1).coerceAtLeast(0)
                    _state.value = _state.value.copy(
                        isBusy = false,
                        pages = updated,
                        selectedPageIndex = targetIdx,
                        step = ScannerStep.ENHANCE
                    )
                    loadEnhancePreviewsForSelectedPage()
                }
            } catch (_: CancellationException) {
                // Cancelled
            } catch (e: Exception) {
                _toast.trySend(ScannerToastEvent(e.message ?: "Failed to import gallery images.", MessageType.ERROR))
            } finally {
                _state.value = _state.value.copy(isBusy = false)
            }
        }
    }

    private suspend fun addBatchCapturedPage(rawFile: File) {
        _state.value = _state.value.copy(
            isBusy = true,
            busyTitle = "Processing page",
            busyDetail = "Detecting edges & flattening...",
            busyProgress = null
        )
        try {
            val smartEnabled = _state.value.smartScanEnabled
            val forcedType = _state.value.scanCategoryMode.forcedType
            val oriented = perspectiveEngine.loadOrientedBitmap(rawFile, 0, 1200)
            val det = try {
                if (smartEnabled) edgeDetector.detectFromBitmap(oriented, forcedType = forcedType) else null
            } finally {
                oriented.recycle()
            }
            val quad = if (smartEnabled) (det?.quad ?: ScanQuad.DEFAULT_INSET) else ScanQuad.FULL
            val objType = det?.objectType ?: forcedType ?: ScanObjectType.UNKNOWN
            val preset = if (objType == ScanObjectType.ID_CARD) AspectPreset.ID_CARD else AspectPreset.AUTO
            val page = buildProcessedPage(
                rawFile = rawFile,
                quad = quad,
                lastAutoOrFullQuad = quad,
                aspectPreset = preset,
                detectedObjectType = objType,
                rotationDegrees = 0,
                filterParams = ScanFilterParams()
            )
            val nextPages = _state.value.pages + page
            _state.value = _state.value.copy(
                pages = nextPages,
                selectedPageIndex = nextPages.lastIndex,
                isBusy = false
            )
        } catch (e: Exception) {
            _state.value = _state.value.copy(isBusy = false)
            _toast.trySend(ScannerToastEvent(e.message ?: "Could not process captured page.", MessageType.ERROR))
        }
    }

    private suspend fun openCropReviewForNewFile(rawFile: File) {
        val smartEnabled = _state.value.smartScanEnabled
        val forcedType = _state.value.scanCategoryMode.forcedType
        _state.value = _state.value.copy(
            isBusy = true,
            busyTitle = if (smartEnabled) "Analyzing scan" else "Loading photo",
            busyDetail = if (smartEnabled) "Detecting edges & identifying object..." else "Preparing manual crop...",
            busyProgress = null
        )
        try {
            val previewBmp = perspectiveEngine.loadOrientedBitmap(rawFile, 0, 1440)
            val det = if (smartEnabled) {
                edgeDetector.detectFromBitmap(previewBmp, forcedType = forcedType)
            } else {
                null
            }
            val detectedQuad = if (smartEnabled) {
                det?.quad ?: ScanQuad.DEFAULT_INSET
            } else {
                ScanQuad.FULL
            }
            val initialType = if (smartEnabled) {
                det?.objectType ?: forcedType ?: _state.value.detectedObjectType
            } else {
                forcedType ?: ScanObjectType.UNKNOWN
            }
            val initialConf = det?.objectConfidence ?: 0f
            val initialPreset = if (smartEnabled && initialType == ScanObjectType.ID_CARD && initialConf >= 0.7f) {
                AspectPreset.ID_CARD
            } else {
                AspectPreset.AUTO
            }

            val initialCropState = CropState.fromNormalizedQuad(
                quad = detectedQuad,
                imageWidthPx = previewBmp.width.toFloat(),
                imageHeightPx = previewBmp.height.toFloat(),
                userEdited = false,
                aspectLocked = false,
                fixedRatioWidthOverHeight = initialPreset.ratioWidthOverHeight
            )
            _cropState.value = initialCropState

            _state.value = _state.value.copy(
                isBusy = false,
                step = ScannerStep.CROP_REVIEW,
                showWarpedPreviewInCrop = false,
                cropLiveWarpedBitmap = null,
                cropDraft = PreviewCropDraft(
                    rawFile = rawFile,
                    previewBitmap = previewBmp,
                    quad = detectedQuad,
                    cropState = initialCropState,
                    lastAutoOrFullQuad = detectedQuad,
                    rotationDegrees = 0,
                    aspectPreset = initialPreset,
                    aspectLocked = false,
                    userEdited = false,
                    cropResetRevision = 0,
                    detectedObjectType = initialType,
                    objectConfidence = initialConf,
                    editingPageId = null
                )
            )

            // Asynchronous fast OCR cue check (refines label only when user hasn't dragged/edited; never moves corners)
            if (smartEnabled && forcedType == null && detectedQuad != ScanQuad.FULL) {
                viewModelScope.launch(Dispatchers.Default) {
                    val croppedForOcr = runCatching {
                        perspectiveEngine.warpPerspective(previewBmp, detectedQuad, initialPreset, 900)
                    }.getOrNull() ?: return@launch
                    val ocr = runCatching {
                        ocrService.recognizeBitmap(croppedForOcr, _state.value.exportOptions.ocrLanguage)
                    }.getOrNull()
                    if (!croppedForOcr.isRecycled) croppedForOcr.recycle()
                    val txt = ocr?.fullText.orEmpty()
                    if (txt.isNotBlank()) {
                        val refined = DocumentEdgeDetector.refineTypeWithOcrText(initialType, txt)
                        val curDraft = _state.value.cropDraft
                        val activeCrop = _cropState.value
                        val hasUserEdited = curDraft?.userEdited == true || activeCrop?.userEdited == true
                        if (curDraft != null &&
                            curDraft.rawFile == rawFile &&
                            !hasUserEdited &&
                            refined != curDraft.detectedObjectType
                        ) {
                            val refinedPreset = if (refined == ScanObjectType.ID_CARD && curDraft.aspectPreset == AspectPreset.AUTO) {
                                AspectPreset.ID_CARD
                            } else curDraft.aspectPreset
                            _state.value = _state.value.copy(
                                cropDraft = curDraft.copy(
                                    detectedObjectType = refined,
                                    aspectPreset = refinedPreset,
                                    objectConfidence = maxOf(curDraft.objectConfidence, 0.90f)
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            _state.value = _state.value.copy(isBusy = false)
            _toast.trySend(ScannerToastEvent(e.message ?: "Failed to inspect captured image.", MessageType.ERROR))
        }
    }

    fun openCropReviewForExistingPage(index: Int) {
        val page = _state.value.pages.getOrNull(index) ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(
                selectedPageIndex = index,
                isBusy = true,
                busyTitle = "Loading crop",
                busyDetail = "Preparing original frame..."
            )
            try {
                val previewBmp = perspectiveEngine.loadOrientedBitmap(
                    page.rawFile,
                    page.rotationDegrees,
                    1440
                )
                val lastRefQuad = page.lastAutoOrFullQuad ?: page.quad
                val restoredCropState = CropState.fromNormalizedQuad(
                    quad = page.quad,
                    imageWidthPx = previewBmp.width.toFloat(),
                    imageHeightPx = previewBmp.height.toFloat(),
                    userEdited = true,
                    aspectLocked = false,
                    fixedRatioWidthOverHeight = page.aspectPreset.ratioWidthOverHeight
                )
                _cropState.value = restoredCropState
                _state.value = _state.value.copy(
                    isBusy = false,
                    step = ScannerStep.CROP_REVIEW,
                    showWarpedPreviewInCrop = false,
                    cropLiveWarpedBitmap = null,
                    cropDraft = PreviewCropDraft(
                        rawFile = page.rawFile,
                        previewBitmap = previewBmp,
                        quad = page.quad,
                        cropState = restoredCropState,
                        lastAutoOrFullQuad = lastRefQuad,
                        rotationDegrees = page.rotationDegrees,
                        aspectPreset = page.aspectPreset,
                        aspectLocked = false,
                        userEdited = true,
                        cropResetRevision = 0,
                        detectedObjectType = page.detectedObjectType,
                        editingPageId = page.id
                    )
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Unable to re-open page crop.", MessageType.ERROR))
            }
        }
    }

    /**
     * Called on every drag delta (60fps) — updates single-source CropState in image coordinates
     * without triggering whole-screen recomposition.
     */
    fun updateCropStateDuringDrag(updated: CropState) {
        _cropState.value = updated
    }

    /**
     * Commits current image-coordinate CropState into CropDraft when gesture ends or before export/preview.
     * Never snaps or overrides manual placement.
     */
    fun commitCropState(finalState: CropState? = _cropState.value) {
        val draft = _state.value.cropDraft ?: return
        val resolved = finalState ?: return
        _cropState.value = resolved
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                cropState = resolved,
                quad = resolved.toNormalizedQuad(),
                userEdited = resolved.userEdited,
                aspectLocked = resolved.aspectLocked
            )
        )
        if (_state.value.showWarpedPreviewInCrop) {
            refreshLiveWarpedCropPreview()
        }
    }

    fun setCropAspectPreset(preset: AspectPreset) {
        val draft = _state.value.cropDraft ?: return
        val currentCrop = _cropState.value ?: draft.cropState
        val shouldUnlock = preset == AspectPreset.AUTO
        val nextLocked = if (shouldUnlock) false else draft.aspectLocked
        val nextCrop = currentCrop?.let {
            if (shouldUnlock) {
                it.withAspectLock(locked = false, ratioWidthOverHeight = null)
            } else if (nextLocked) {
                it.withAspectLock(locked = true, ratioWidthOverHeight = preset.ratioWidthOverHeight)
            } else {
                // Output aspect preset only constrains output sizing unless user explicitly locked handles
                it.copy(aspectLocked = false, fixedRatioWidthOverHeight = preset.ratioWidthOverHeight)
            }
        }
        if (nextCrop != null) _cropState.value = nextCrop
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                aspectPreset = preset,
                aspectLocked = nextLocked,
                cropState = nextCrop,
                quad = nextCrop?.toNormalizedQuad() ?: draft.quad,
                userEdited = nextCrop?.userEdited ?: draft.userEdited,
                cropResetRevision = if (nextLocked && !shouldUnlock) draft.cropResetRevision + 1 else draft.cropResetRevision
            )
        )
        if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
    }

    fun toggleAspectLock() {
        val draft = _state.value.cropDraft ?: return
        val currentCrop = _cropState.value ?: draft.cropState ?: return
        val targetLocked = !draft.aspectLocked
        val ratio = if (targetLocked) {
            draft.aspectPreset.ratioWidthOverHeight ?: run {
                val pts = currentCrop.corners()
                val w = (pts.maxOf { it.x } - pts.minOf { it.x }).coerceAtLeast(1f)
                val h = (pts.maxOf { it.y } - pts.minOf { it.y }).coerceAtLeast(1f)
                w / h
            }
        } else {
            draft.aspectPreset.ratioWidthOverHeight
        }
        val nextCrop = currentCrop.withAspectLock(locked = targetLocked, ratioWidthOverHeight = ratio)
        _cropState.value = nextCrop
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                aspectLocked = targetLocked,
                cropState = nextCrop,
                quad = nextCrop.toNormalizedQuad(),
                userEdited = nextCrop.userEdited,
                cropResetRevision = draft.cropResetRevision + 1
            )
        )
        if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
    }

    fun setCropObjectType(objectType: ScanObjectType) {
        val draft = _state.value.cropDraft ?: return
        val currentCrop = _cropState.value ?: draft.cropState
        val nextPreset = when (objectType) {
            ScanObjectType.ID_CARD -> AspectPreset.ID_CARD
            ScanObjectType.BUSINESS_CARD -> AspectPreset.BUSINESS_CARD
            ScanObjectType.RECEIPT -> AspectPreset.RECEIPT
            else -> draft.aspectPreset
        }
        val nextCrop = currentCrop?.copy(fixedRatioWidthOverHeight = nextPreset.ratioWidthOverHeight)
        if (nextCrop != null) _cropState.value = nextCrop
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                detectedObjectType = objectType,
                aspectPreset = nextPreset,
                cropState = nextCrop,
                quad = nextCrop?.toNormalizedQuad() ?: draft.quad,
                userEdited = nextCrop?.userEdited ?: draft.userEdited,
                objectConfidence = 1f
            )
        )
        if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
    }

    fun reAutoDetectCropCorners() {
        val draft = _state.value.cropDraft ?: return
        val bmp = draft.previewBitmap ?: return
        viewModelScope.launch {
            val forcedType = _state.value.scanCategoryMode.forcedType
            val res = edgeDetector.detectFromBitmap(bmp, forcedType = forcedType)
            val newQuad = res.quad ?: ScanQuad.DEFAULT_INSET
            val nextCrop = CropState.fromNormalizedQuad(
                quad = newQuad,
                imageWidthPx = bmp.width.toFloat(),
                imageHeightPx = bmp.height.toFloat(),
                userEdited = false,
                aspectLocked = false,
                fixedRatioWidthOverHeight = draft.aspectPreset.ratioWidthOverHeight
            )
            _cropState.value = nextCrop
            _state.value = _state.value.copy(
                cropDraft = draft.copy(
                    quad = newQuad,
                    cropState = nextCrop,
                    lastAutoOrFullQuad = newQuad,
                    aspectLocked = false,
                    userEdited = false,
                    cropResetRevision = draft.cropResetRevision + 1,
                    detectedObjectType = if (res.quad != null) res.objectType else draft.detectedObjectType,
                    objectConfidence = res.objectConfidence
                )
            )
            if (res.quad == null) {
                _toast.trySend(ScannerToastEvent("No sharp edge found — drag corners manually", MessageType.INFO))
            }
            if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
        }
    }

    fun setCropFullImage() {
        val draft = _state.value.cropDraft ?: return
        val bmp = draft.previewBitmap
        val nextCrop = if (bmp != null) {
            CropState.fromNormalizedQuad(
                quad = ScanQuad.FULL,
                imageWidthPx = bmp.width.toFloat(),
                imageHeightPx = bmp.height.toFloat(),
                userEdited = false,
                aspectLocked = false,
                fixedRatioWidthOverHeight = draft.aspectPreset.ratioWidthOverHeight
            )
        } else null
        if (nextCrop != null) _cropState.value = nextCrop
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                quad = ScanQuad.FULL,
                cropState = nextCrop,
                lastAutoOrFullQuad = ScanQuad.FULL,
                aspectLocked = false,
                userEdited = false,
                cropResetRevision = draft.cropResetRevision + 1
            )
        )
        if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
    }

    fun resetCropToLastAutoOrFull() {
        val draft = _state.value.cropDraft ?: return
        val bmp = draft.previewBitmap
        val targetQuad = draft.lastAutoOrFullQuad
        val nextCrop = if (bmp != null) {
            CropState.fromNormalizedQuad(
                quad = targetQuad,
                imageWidthPx = bmp.width.toFloat(),
                imageHeightPx = bmp.height.toFloat(),
                userEdited = false,
                aspectLocked = false,
                fixedRatioWidthOverHeight = draft.aspectPreset.ratioWidthOverHeight
            )
        } else null
        if (nextCrop != null) _cropState.value = nextCrop
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                quad = targetQuad,
                cropState = nextCrop,
                aspectLocked = false,
                userEdited = false,
                cropResetRevision = draft.cropResetRevision + 1
            )
        )
        if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
    }

    fun rotateCropDraft90Cw() {
        val draft = _state.value.cropDraft ?: return
        val activeCrop = _cropState.value ?: draft.cropState
        viewModelScope.launch {
            val nextRot = (draft.rotationDegrees + 90) % 360
            val nextBmp = perspectiveEngine.loadOrientedBitmap(draft.rawFile, nextRot, 1440)
            val rotatedRefQuad = perspectiveEngine.rotateQuad90Cw(draft.lastAutoOrFullQuad)
            val rotatedQuad = activeCrop?.toNormalizedQuad()?.let { perspectiveEngine.rotateQuad90Cw(it) }
                ?: perspectiveEngine.rotateQuad90Cw(draft.quad)
            val nextCrop = CropState.fromNormalizedQuad(
                quad = rotatedQuad,
                imageWidthPx = nextBmp.width.toFloat(),
                imageHeightPx = nextBmp.height.toFloat(),
                userEdited = activeCrop?.userEdited ?: draft.userEdited,
                aspectLocked = activeCrop?.aspectLocked ?: draft.aspectLocked,
                fixedRatioWidthOverHeight = draft.aspectPreset.ratioWidthOverHeight
            )
            _cropState.value = nextCrop
            _state.value = _state.value.copy(
                cropDraft = draft.copy(
                    previewBitmap = nextBmp,
                    rotationDegrees = nextRot,
                    quad = rotatedQuad,
                    cropState = nextCrop,
                    lastAutoOrFullQuad = rotatedRefQuad,
                    cropResetRevision = draft.cropResetRevision + 1
                )
            )
            if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
        }
    }

    fun toggleCropWarpedPreview() {
        commitCropState()
        val next = !_state.value.showWarpedPreviewInCrop
        _state.value = _state.value.copy(showWarpedPreviewInCrop = next)
        if (next) refreshLiveWarpedCropPreview()
    }

    private fun refreshLiveWarpedCropPreview() {
        val draft = _state.value.cropDraft ?: return
        val src = draft.previewBitmap ?: return
        val liveQuad = _cropState.value?.toNormalizedQuad() ?: draft.quad
        cropPreviewJob?.cancel()
        cropPreviewJob = viewModelScope.launch {
            val warped = perspectiveEngine.warpPerspective(
                sourceBitmap = src,
                quad = liveQuad,
                aspectPreset = draft.aspectPreset,
                maxOutputLongSide = 960
            )
            _state.value = _state.value.copy(cropLiveWarpedBitmap = warped)
        }
    }

    fun retakeFromCropReview() {
        val draft = _state.value.cropDraft
        if (draft?.editingPageId == null) {
            draft?.rawFile?.delete()
        }
        _cropState.value = null
        _state.value = _state.value.copy(
            cropDraft = null,
            cropLiveWarpedBitmap = null,
            showWarpedPreviewInCrop = false,
            step = ScannerStep.CAMERA
        )
    }

    fun confirmCropAndProceedToEnhance() {
        commitCropState()
        val draft = _state.value.cropDraft ?: return
        val finalQuad = _cropState.value?.toNormalizedQuad() ?: draft.quad
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Straightening page",
                busyDetail = "Applying perspective correction & auto enhance...",
                busyProgress = 0.45f
            )
            try {
                val existingIdx = draft.editingPageId?.let { id ->
                    _state.value.pages.indexOfFirst { it.id == id }
                } ?: -1
                val existingPage = if (existingIdx >= 0) _state.value.pages[existingIdx] else null

                val built = buildProcessedPage(
                    rawFile = draft.rawFile,
                    quad = finalQuad,
                    lastAutoOrFullQuad = draft.lastAutoOrFullQuad,
                    aspectPreset = draft.aspectPreset,
                    detectedObjectType = draft.detectedObjectType,
                    rotationDegrees = draft.rotationDegrees,
                    filterParams = existingPage?.filterParams ?: ScanFilterParams(),
                    existingId = existingPage?.id
                )

                val newPages = if (existingIdx >= 0) {
                    _state.value.pages.toMutableList().apply { set(existingIdx, built) }
                } else {
                    _state.value.pages + built
                }
                val newSelectedIdx = if (existingIdx >= 0) existingIdx else newPages.lastIndex

                _cropState.value = null
                _state.value = _state.value.copy(
                    isBusy = false,
                    pages = newPages,
                    selectedPageIndex = newSelectedIdx,
                    cropDraft = null,
                    cropLiveWarpedBitmap = null,
                    showWarpedPreviewInCrop = false,
                    step = ScannerStep.ENHANCE
                )
                loadEnhancePreviewsForSelectedPage()
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isBusy = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Perspective correction failed.", MessageType.ERROR))
            }
        }
    }

    private suspend fun buildProcessedPage(
        rawFile: File,
        quad: ScanQuad,
        lastAutoOrFullQuad: ScanQuad? = quad,
        aspectPreset: AspectPreset,
        detectedObjectType: ScanObjectType = ScanObjectType.UNKNOWN,
        rotationDegrees: Int,
        filterParams: ScanFilterParams,
        existingId: String? = null
    ): ScannedPage = withContext(Dispatchers.Default) {
        val oriented = perspectiveEngine.loadOrientedBitmap(rawFile, rotationDegrees, 2400)
        val warped = perspectiveEngine.warpPerspective(
            sourceBitmap = oriented,
            quad = quad,
            aspectPreset = aspectPreset,
            maxOutputLongSide = 1200
        )
        oriented.recycle()

        val afterDeskew = if (filterParams.deskew) {
            perspectiveEngine.deskewSmallAngle(warped).also {
                if (it !== warped) warped.recycle()
            }
        } else warped

        val croppedFile = File(sessionDir, "crop_${UUID.randomUUID().toString().take(8)}.jpg")
        FileOutputStream(croppedFile).use { fos ->
            afterDeskew.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }

        val enhanced = filterEngine.applyFilters(afterDeskew, filterParams)
        val enhancedFile = File(sessionDir, "enh_${UUID.randomUUID().toString().take(8)}.jpg")
        FileOutputStream(enhancedFile).use { fos ->
            enhanced.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }

        val w = enhanced.width
        val h = enhanced.height
        if (enhanced !== afterDeskew) enhanced.recycle()
        afterDeskew.recycle()

        ScannedPage(
            id = existingId ?: UUID.randomUUID().toString(),
            rawFile = rawFile,
            quad = quad,
            lastAutoOrFullQuad = lastAutoOrFullQuad ?: quad,
            aspectPreset = aspectPreset,
            detectedObjectType = detectedObjectType,
            rotationDegrees = rotationDegrees,
            filterParams = filterParams,
            croppedPreviewFile = croppedFile,
            enhancedPreviewFile = enhancedFile,
            widthPx = w,
            heightPx = h
        )
    }

    fun selectPage(index: Int) {
        if (index !in _state.value.pages.indices) return
        _state.value = _state.value.copy(selectedPageIndex = index)
        if (_state.value.step == ScannerStep.ENHANCE) {
            loadEnhancePreviewsForSelectedPage()
        }
    }

    fun rotateSelectedPage90Cw() {
        val idx = _state.value.selectedPageIndex
        val page = _state.value.pages.getOrNull(idx) ?: return
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Rotating page",
                busyDetail = "Updating orientation..."
            )
            try {
                val nextRot = (page.rotationDegrees + 90) % 360
                val nextQuad = perspectiveEngine.rotateQuad90Cw(page.quad)
                val nextRef = page.lastAutoOrFullQuad?.let { perspectiveEngine.rotateQuad90Cw(it) }
                val updated = buildProcessedPage(
                    rawFile = page.rawFile,
                    quad = nextQuad,
                    lastAutoOrFullQuad = nextRef,
                    aspectPreset = page.aspectPreset,
                    detectedObjectType = page.detectedObjectType,
                    rotationDegrees = nextRot,
                    filterParams = page.filterParams,
                    existingId = page.id
                )
                val list = _state.value.pages.toMutableList().apply { set(idx, updated) }
                _state.value = _state.value.copy(isBusy = false, pages = list)
                loadEnhancePreviewsForSelectedPage()
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Rotation failed.", MessageType.ERROR))
            }
        }
    }

    fun deletePage(index: Int) {
        val list = _state.value.pages.toMutableList()
        if (index !in list.indices) return
        val removed = list.removeAt(index)
        removed.croppedPreviewFile?.delete()
        removed.enhancedPreviewFile?.delete()
        val nextIdx = if (list.isEmpty()) 0 else index.coerceAtMost(list.lastIndex)
        _state.value = _state.value.copy(
            pages = list,
            selectedPageIndex = nextIdx,
            step = if (list.isEmpty()) ScannerStep.CAMERA else _state.value.step
        )
        if (list.isNotEmpty() && _state.value.step == ScannerStep.ENHANCE) {
            loadEnhancePreviewsForSelectedPage()
        }
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val list = _state.value.pages.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        _state.value = _state.value.copy(pages = list, selectedPageIndex = toIndex)
    }

    fun loadEnhancePreviewsForSelectedPage() {
        val page = _state.value.pages.getOrNull(_state.value.selectedPageIndex) ?: return
        filterPreviewJob?.cancel()
        filterPreviewJob = viewModelScope.launch {
            _state.value = _state.value.copy(isApplyingFilter = true)
            try {
                val cropFile = page.croppedPreviewFile ?: return@launch
                val enhFile = page.enhancedPreviewFile
                val beforeBmp = perspectiveEngine.loadOrientedBitmap(cropFile, 0, 1080)
                val afterBmp = if (enhFile != null && enhFile.exists()) {
                    perspectiveEngine.loadOrientedBitmap(enhFile, 0, 1080)
                } else {
                    filterEngine.applyFilters(beforeBmp, page.filterParams)
                }
                _state.value = _state.value.copy(
                    enhanceBeforeBitmap = beforeBmp,
                    enhanceAfterBitmap = afterBmp,
                    isApplyingFilter = false
                )
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isApplyingFilter = false)
            } catch (_: Exception) {
                _state.value = _state.value.copy(isApplyingFilter = false)
            }
        }
    }

    fun updateFilterParams(transform: (ScanFilterParams) -> ScanFilterParams) {
        val idx = _state.value.selectedPageIndex
        val page = _state.value.pages.getOrNull(idx) ?: return
        val newParams = transform(page.filterParams)
        val updatedPage = page.copy(filterParams = newParams)
        val updatedList = _state.value.pages.toMutableList().apply { set(idx, updatedPage) }
        _state.value = _state.value.copy(pages = updatedList)

        filterPreviewJob?.cancel()
        filterPreviewJob = viewModelScope.launch {
            _state.value = _state.value.copy(isApplyingFilter = true)
            try {
                val baseFile = updatedPage.croppedPreviewFile ?: return@launch
                var base = perspectiveEngine.loadOrientedBitmap(baseFile, 0, 1080)
                if (newParams.deskew && newParams.deskew != page.filterParams.deskew) {
                    val deskewed = perspectiveEngine.deskewSmallAngle(base)
                    if (deskewed !== base) base.recycle()
                    base = deskewed
                }
                val filtered = filterEngine.applyFilters(base, newParams)
                val outEnh = File(sessionDir, "enh_${UUID.randomUUID().toString().take(8)}.jpg")
                FileOutputStream(outEnh).use { fos ->
                    filtered.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                }
                updatedPage.enhancedPreviewFile?.delete()
                val latestList = _state.value.pages.toMutableList()
                if (idx in latestList.indices) {
                    latestList[idx] = latestList[idx].copy(enhancedPreviewFile = outEnh)
                }
                _state.value = _state.value.copy(
                    pages = latestList,
                    enhanceBeforeBitmap = base,
                    enhanceAfterBitmap = filtered,
                    isApplyingFilter = false
                )
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isApplyingFilter = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isApplyingFilter = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Filter failed.", MessageType.ERROR))
            }
        }
    }

    fun applyCurrentFilterToAllPages() {
        val current = _state.value.pages.getOrNull(_state.value.selectedPageIndex) ?: return
        val targetParams = current.filterParams
        val allPages = _state.value.pages
        if (allPages.size <= 1) {
            return
        }
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Applying to all pages",
                busyDetail = "Updating ${allPages.size} pages...",
                busyProgress = 0f
            )
            try {
                val updated = allPages.mapIndexed { idx, p ->
                    _state.value = _state.value.copy(
                        busyDetail = "Filtering page ${idx + 1} of ${allPages.size}...",
                        busyProgress = (idx + 1).toFloat() / allPages.size
                    )
                    buildProcessedPage(
                        rawFile = p.rawFile,
                        quad = p.quad,
                        lastAutoOrFullQuad = p.lastAutoOrFullQuad,
                        aspectPreset = p.aspectPreset,
                        detectedObjectType = p.detectedObjectType,
                        rotationDegrees = p.rotationDegrees,
                        filterParams = targetParams,
                        existingId = p.id
                    )
                }
                _state.value = _state.value.copy(isBusy = false, pages = updated)
                loadEnhancePreviewsForSelectedPage()
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isBusy = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Failed applying filter to all pages.", MessageType.ERROR))
            }
        }
    }

    fun syncWatermarkSetting(enabled: Boolean) {
        if (_state.value.exportOptions.applyWatermark != enabled) {
            _state.value = _state.value.copy(
                exportOptions = _state.value.exportOptions.copy(applyWatermark = enabled),
                exportedResult = null
            )
        }
    }

    fun seedDefaultExportBaseName(baseName: String) {
        val current = _state.value.exportOptions.fileName
        if (current.isBlank() || current.startsWith("Scan", ignoreCase = true) || Regex("^Paperly\\d+$").matches(current)) {
            _state.value = _state.value.copy(
                exportOptions = _state.value.exportOptions.copy(fileName = baseName)
            )
        }
    }

    fun navigateToStep(step: ScannerStep) {
        if (step == ScannerStep.CAMERA) {
            edgeDetector.resetTracking()
        }
        if (step == ScannerStep.EXPORT) {
            _state.value = _state.value.copy(
                step = step,
                exportedResult = null
            )
        } else {
            _state.value = _state.value.copy(step = step)
            if (step == ScannerStep.ENHANCE) {
                loadEnhancePreviewsForSelectedPage()
            }
        }
    }

    fun updateExportOptions(transform: (ScanExportOptions) -> ScanExportOptions) {
        _state.value = _state.value.copy(
            exportOptions = transform(_state.value.exportOptions),
            exportedResult = null
        )
    }

    fun runExport(onReady: ((ExportedScanResult) -> Unit)? = null) {
        val pages = _state.value.pages
        if (pages.isEmpty()) {
            _toast.trySend(ScannerToastEvent("Scan at least one page first.", MessageType.ERROR))
            return
        }
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Exporting Scan",
                busyDetail = "Preparing ${pages.size} page(s)...",
                busyProgress = 0.1f
            )
            try {
                val res = exportEngine.exportPages(
                    pages = pages,
                    options = _state.value.exportOptions,
                    exportDir = fileHelper.exportsDir()
                ) { detail, frac ->
                    _state.value = _state.value.copy(
                        busyDetail = detail,
                        busyProgress = frac
                    )
                }
                _state.value = _state.value.copy(
                    isBusy = false,
                    exportedResult = res
                )
                onReady?.invoke(res)
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isBusy = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Export failed.", MessageType.ERROR))
            }
        }
    }

    /**
     * Renders full-resolution enhanced JPG files for every scanned page (used when sending to Images to PDF).
     */
    fun exportAllPagesAsFiles(onFilesReady: (List<Pair<String, File>>) -> Unit) {
        val pages = _state.value.pages
        if (pages.isEmpty()) return
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Preparing Scanned Images",
                busyDetail = "Rendering full resolution...",
                busyProgress = 0f
            )
            try {
                val out = mutableListOf<Pair<String, File>>()
                pages.forEachIndexed { idx, p ->
                    _state.value = _state.value.copy(
                        busyDetail = "Rendering page ${idx + 1} of ${pages.size}...",
                        busyProgress = (idx + 1).toFloat() / pages.size
                    )
                    val bmp = exportEngine.renderFullProcessedBitmap(p, 2600)
                    val outBmp = if (_state.value.exportOptions.applyWatermark) {
                        val mutable = if (bmp.isMutable) bmp else bmp.copy(Bitmap.Config.ARGB_8888, true)
                        if (mutable !== bmp && !bmp.isRecycled) bmp.recycle()
                        PaperlyWatermarkRenderer.drawOnAndroidCanvas(
                            canvas = android.graphics.Canvas(mutable),
                            canvasWidth = mutable.width.toFloat(),
                            canvasHeight = mutable.height.toFloat()
                        )
                        mutable
                    } else {
                        bmp
                    }
                    try {
                        val file = fileHelper.createTempFile("scan_page_${idx + 1}", "jpg")
                        withContext(Dispatchers.IO) {
                            FileOutputStream(file).use { fos ->
                                outBmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                            }
                        }
                        out.add("Scan_Page_${idx + 1}.jpg" to file)
                    } finally {
                        if (!outBmp.isRecycled) outBmp.recycle()
                    }
                }
                _state.value = _state.value.copy(isBusy = false)
                onFilesReady(out)
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isBusy = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Failed preparing images.", MessageType.ERROR))
            }
        }
    }

    fun cancelActiveTask() {
        activeTaskJob?.cancel()
        activeTaskJob = null
        _state.value = _state.value.copy(isBusy = false)
    }

    fun requestDiscardOrBack(onConfirmExit: () -> Unit) {
        if (_state.value.hasUnsavedScans && _state.value.exportedResult == null) {
            _state.value = _state.value.copy(showUnsavedDiscardDialog = true)
        } else {
            clearSession()
            onConfirmExit()
        }
    }

    fun dismissDiscardDialog() {
        _state.value = _state.value.copy(showUnsavedDiscardDialog = false)
    }

    fun clearSession() {
        activeTaskJob?.cancel()
        filterPreviewJob?.cancel()
        cropPreviewJob?.cancel()
        edgeDetector.resetTracking()
        sessionDir.listFiles()?.forEach { it.delete() }
        val currentWm = _state.value.exportOptions.applyWatermark
        _cropState.value = null
        _state.value = ScannerUiState(
            exportOptions = ScanExportOptions(
                fileName = exportEngine.defaultScanTitle(),
                applyWatermark = currentWm
            )
        )
    }

    override fun onCleared() {
        super.onCleared()
        clearSession()
    }
}
