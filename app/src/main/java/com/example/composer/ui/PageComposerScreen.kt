package com.example.composer.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BorderStyle
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.composer.engine.PageComposerEngine
import com.example.composer.export.ComposerExportResult
import com.example.composer.export.PageComposerExportEngine
import com.example.composer.model.ComposerCropPreset
import com.example.composer.model.ComposerCropRect
import com.example.composer.model.ComposerFitMode
import com.example.composer.model.ComposerImageObject
import com.example.composer.model.GroupAlignType
import com.example.composer.model.PageComposerConstants
import com.example.composer.model.ResizeHandle
import com.example.composer.model.SnapGuideKind
import com.example.composer.model.SnapGuideOrientation
import com.example.composer.viewmodel.PageComposerViewModel
import com.example.model.OperationProgress
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.ProgressOverlayDialog
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.liquidGlassSurface
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.ui.theme.BurntOrange
import com.example.viewmodel.MainViewModel
import com.example.watermark.PaperlyWatermarkPreviewOverlay
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class ComposerSheetType {
    NONE,
    SIZE_POSITION,
    ROTATE_FLIP,
    STROKE,
    REPLACE,
    LAYERS,
    AUTO_STACK,
    EXPORT
}

private enum class ActiveDragMode {
    NONE,
    BODY_DRAG,
    RESIZE_HANDLE,
    ROTATE_HANDLE,
    PINCH
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageComposerScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit,
    composerVm: PageComposerViewModel = viewModel()
) {
    val state by composerVm.uiState.collectAsStateWithLifecycle()
    val bitmaps by composerVm.previewBitmaps.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val initialImages by mainVm.imagesForPdf.collectAsStateWithLifecycle()

    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()
    val haptics = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }

    var activeSheet by remember { mutableStateOf(ComposerSheetType.NONE) }
    var pendingReplaceFitMode by remember { mutableStateOf(ComposerFitMode.FILL) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(initialImages) {
        composerVm.seedInitialImagesIfNeeded(initialImages)
    }

    LaunchedEffect(Unit) {
        composerVm.hapticTicks.collect {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    LaunchedEffect(Unit) {
        composerVm.snackbarEvents.collect { evt ->
            val res = snackbarHostState.showSnackbar(
                message = evt.message,
                actionLabel = if (evt.withUndoAction) "Undo" else null,
                duration = if (evt.withUndoAction) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (res == SnackbarResult.ActionPerformed && evt.withUndoAction) {
                composerVm.undo()
            }
        }
    }

    val addPhotosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            composerVm.addImagesFromUris(uris)
        }
    }

    val replaceGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            composerVm.replaceSelectedFromUri(uri, pendingReplaceFitMode)
        }
    }

    val captureForReplaceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            composerVm.replaceSelectedFromFile(file, "Captured_${System.currentTimeMillis()}.jpg", pendingReplaceFitMode)
        }
    }

    BackHandler {
        when {
            state.cropTargetId != null -> composerVm.cancelCropMode()
            activeSheet != ComposerSheetType.NONE -> activeSheet = ComposerSheetType.NONE
            state.selectedIds.isNotEmpty() -> composerVm.clearSelection()
            else -> onNavigateBack()
        }
    }

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion,
        subtle = true
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding()
                )
            },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassBarContainerColor(isDark, a11y.reduceTransparency))
                ) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                        navigationIcon = {
                            IconButton(
                                onClick = {
                                    if (state.cropTargetId != null) {
                                        composerVm.cancelCropMode()
                                    } else {
                                        onNavigateBack()
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("composer_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = if (state.cropTargetId != null) "Crop Image" else "Page Composer",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (state.landscape) "A4 Landscape · 300 DPI" else "A4 Portrait · 300 DPI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        actions = {
                            if (state.cropTargetId == null) {
                                IconButton(
                                    onClick = { composerVm.undo() },
                                    enabled = state.canUndo,
                                    modifier = Modifier.testTag("composer_undo_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                                }
                                IconButton(
                                    onClick = { composerVm.redo() },
                                    enabled = state.canRedo,
                                    modifier = Modifier.testTag("composer_redo_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                                }
                                IconButton(
                                    onClick = { activeSheet = ComposerSheetType.LAYERS },
                                    modifier = Modifier.testTag("composer_layers_button")
                                ) {
                                    Icon(Icons.Default.Layers, contentDescription = "Layers")
                                }
                                IconButton(
                                    onClick = { activeSheet = ComposerSheetType.EXPORT },
                                    modifier = Modifier.testTag("composer_export_button")
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = "Export", tint = BurntOrange)
                                }
                            }
                        }
                    )
                    HorizontalDivider(color = glassBarHairlineColor(isDark))
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown || state.cropTargetId != null) return@onPreviewKeyEvent false
                        val stepMm = if (event.isShiftPressed) 5f else 1f
                        when (event.key) {
                            Key.DirectionLeft -> { composerVm.nudgeSelected(-stepMm, 0f); true }
                            Key.DirectionRight -> { composerVm.nudgeSelected(stepMm, 0f); true }
                            Key.DirectionUp -> { composerVm.nudgeSelected(0f, -stepMm); true }
                            Key.DirectionDown -> { composerVm.nudgeSelected(0f, stepMm); true }
                            Key.Delete, Key.Backspace -> { composerVm.requestDeleteSelected(); true }
                            Key.Z if event.isCtrlPressed && event.isShiftPressed -> { composerVm.redo(); true }
                            Key.Z if event.isCtrlPressed -> { composerVm.undo(); true }
                            Key.Y if event.isCtrlPressed -> { composerVm.redo(); true }
                            Key.C if event.isCtrlPressed -> { composerVm.copyToClipboard(); true }
                            Key.X if event.isCtrlPressed -> { composerVm.cutToClipboard(); true }
                            Key.V if event.isCtrlPressed -> { composerVm.pasteClipboard(); true }
                            else -> false
                        }
                    }
            ) {
                val cropTargetObj = remember(state.cropTargetId, state.activePage) {
                    state.activePage.images.find { it.id == state.cropTargetId }
                }

                if (cropTargetObj != null && state.draftCrop != null) {
                    InteractiveCropWorkspace(
                        obj = cropTargetObj,
                        crop = state.draftCrop!!,
                        bitmap = bitmaps[cropTargetObj.sourcePath],
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        onAdjustCrop = composerVm::updateDraftCropHandle,
                        onSelectPreset = composerVm::setDraftCropPreset,
                        onCornerRadiusChange = composerVm::setDraftCropCornerRadius,
                        onToggleCircleCrop = composerVm::setDraftCropCircle,
                        onResetCrop = composerVm::resetDraftCrop,
                        onCancel = composerVm::cancelCropMode,
                        onApply = composerVm::applyDraftCrop
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                    ) {
                        // Top page switcher + quick toggles strip
                        PageComposerStatusStrip(
                            pageCount = state.pages.size,
                            activePageIndex = state.activePageIndex,
                            snapEnabled = state.snapEnabled,
                            multiSelectMode = state.multiSelectMode,
                            selectedCount = state.selectedIds.size,
                            isDark = isDark,
                            reduceTransparency = a11y.reduceTransparency,
                            onSelectPage = composerVm::selectPage,
                            onAddPage = composerVm::addBlankPage,
                            onDeletePage = composerVm::deleteActivePage,
                            onToggleSnap = composerVm::toggleSnapEnabled,
                            onToggleMultiSelect = composerVm::toggleMultiSelectMode,
                            onOpenLayouts = { activeSheet = ComposerSheetType.AUTO_STACK }
                        )

                        // Interactive A4 Canvas Stage
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (state.pages.all { it.images.isEmpty() }) {
                                EmptyStateView(
                                    icon = Icons.Default.GridView,
                                    title = "A4 Page Composer",
                                    subtitle = "Add photos to arrange crisp collages, drag & snap with mm precision, resize, rotate, crop, and style borders.",
                                    actionLabel = "Add Images",
                                    onAction = {
                                        addPhotosLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                )
                            } else {
                                InteractiveA4CanvasStage(
                                    objects = state.activePage.images,
                                    selectedIds = state.selectedIds,
                                    primarySelectedId = state.primarySelected?.id,
                                    landscape = state.landscape,
                                    marginMm = state.marginMm,
                                    snapGuides = state.snapGuides,
                                    bitmaps = bitmaps,
                                    showWatermarkPreview = settings.watermarkScansAndCollages,
                                    onBeginGesture = composerVm::beginGesture,
                                    onCommitGesture = composerVm::commitGesture,
                                    onTapObject = composerVm::selectObject,
                                    onLongPressObject = { id ->
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        composerVm.longPressSelectObject(id)
                                    },
                                    onTapEmpty = composerVm::clearSelection,
                                    onDragByMm = composerVm::dragSelectedBy,
                                    onResizeHandle = composerVm::resizeSelectedWithHandle,
                                    onRotateAngle = composerVm::rotateSelectedToAngle,
                                    onPinchScale = composerVm::pinchSelectedBy
                                )
                            }

                            // Live X/Y or W/H/Rotate Tooltip Pill
                            androidx.compose.animation.AnimatedVisibility(
                                visible = state.activeTooltip != null,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = BurntOrange,
                                    shadowElevation = 6.dp
                                ) {
                                    Text(
                                        text = state.activeTooltip.orEmpty(),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        // Multi-select alignment bar when >= 2 objects are selected
                        if (state.selectedObjects.size >= 2) {
                            MultiSelectActionStrip(
                                selectedCount = state.selectedObjects.size,
                                isDark = isDark,
                                reduceTransparency = a11y.reduceTransparency,
                                onAlign = composerVm::alignSelected,
                                onCut = composerVm::cutToClipboard,
                                onCopyClipboard = composerVm::copyToClipboard
                            )
                        }

                        // Bottom Contextual Glass Toolbar (strictly ordered when selected)
                        if (state.selectedIds.isNotEmpty()) {
                            val primary = state.primarySelected
                            val isLocked = state.selectedObjects.all { it.isLocked }
                            val ratioLocked = primary?.lockAspectRatio ?: true

                            ContextualSelectionToolbar(
                                isDark = isDark,
                                reduceTransparency = a11y.reduceTransparency,
                                isLocked = isLocked,
                                ratioLocked = ratioLocked,
                                hasClipboard = state.clipboard.isNotEmpty(),
                                onReplace = { activeSheet = ComposerSheetType.REPLACE },
                                onCrop = { composerVm.enterCropMode() },
                                onRotate = { activeSheet = ComposerSheetType.ROTATE_FLIP },
                                onResize = { activeSheet = ComposerSheetType.SIZE_POSITION },
                                onStroke = { activeSheet = ComposerSheetType.STROKE },
                                onCopy = { composerVm.duplicateSelected() },
                                onDelete = { composerVm.requestDeleteSelected() },
                                onToFront = { composerVm.bringSelectedToFront() },
                                onToBack = { composerVm.sendSelectedToBack() },
                                onToggleLock = { composerVm.toggleLockSelected() },
                                onToggleRatioLock = { composerVm.toggleAspectLockSelected() },
                                onPaste = { composerVm.pasteClipboard() }
                            )
                        } else {
                            EmptySelectionToolbar(
                                isDark = isDark,
                                reduceTransparency = a11y.reduceTransparency,
                                hasClipboard = state.clipboard.isNotEmpty(),
                                onAddImages = {
                                    addPhotosLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onAutoStack = { activeSheet = ComposerSheetType.AUTO_STACK },
                                onLayers = { activeSheet = ComposerSheetType.LAYERS },
                                onPaste = { composerVm.pasteClipboard() },
                                onExport = { activeSheet = ComposerSheetType.EXPORT }
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = composerVm::dismissBulkDeleteConfirm,
            title = { Text("Delete ${state.selectedIds.size} images?") },
            text = { Text("Remove the selected ${state.selectedIds.size} images from this page? You can still undo afterward.") },
            confirmButton = {
                Button(
                    onClick = composerVm::confirmDeleteSelected,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = composerVm::dismissBulkDeleteConfirm) {
                    Text("Cancel")
                }
            }
        )
    }

    if (state.isExporting) {
        ProgressOverlayDialog(
            progress = OperationProgress(
                title = "Exporting 300 DPI",
                detail = state.exportProgressText.ifBlank { "Rendering pages..." },
                progress = null,
                isCancellable = false
            ),
            onCancel = {}
        )
    }

    val primarySelected = state.primarySelected
    when (activeSheet) {
        ComposerSheetType.SIZE_POSITION -> if (primarySelected != null) {
            SizePositionSheet(
                obj = primarySelected,
                lockAspectRatio = primarySelected.lockAspectRatio,
                allowOverflow = state.allowOverflow,
                onToggleLockAspect = composerVm::toggleAspectLockSelected,
                onToggleAllowOverflow = composerVm::toggleAllowOverflow,
                onApplyNumeric = composerVm::updateNumericFrame,
                onFitTarget = composerVm::applyQuickFit,
                onDismiss = { activeSheet = ComposerSheetType.NONE }
            )
        }
        ComposerSheetType.ROTATE_FLIP -> if (primarySelected != null) {
            RotateFlipSheet(
                currentDegrees = primarySelected.rotationDegrees,
                flipH = primarySelected.flipHorizontal,
                flipV = primarySelected.flipVertical,
                onRotateDelta90 = composerVm::rotateSelected90,
                onFlipHorizontal = composerVm::flipSelectedHorizontal,
                onFlipVertical = composerVm::flipSelectedVertical,
                onSetExactDegrees = composerVm::setRotationDegreesDiscrete,
                onDismiss = { activeSheet = ComposerSheetType.NONE }
            )
        }
        ComposerSheetType.STROKE -> if (primarySelected != null) {
            StrokeStyleSheet(
                initialStroke = primarySelected.stroke,
                previewBitmap = bitmaps[primarySelected.sourcePath],
                recentColors = state.recentColors,
                onApplySelected = composerVm::applyStrokeToSelected,
                onApplyAll = composerVm::applyStrokeToAllImages,
                onDismiss = { activeSheet = ComposerSheetType.NONE }
            )
        }
        ComposerSheetType.REPLACE -> if (primarySelected != null) {
            ReplaceSourceSheet(
                currentFitMode = primarySelected.fitMode,
                onPickGallery = { mode ->
                    pendingReplaceFitMode = mode
                    replaceGalleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onOpenCameraScanner = { mode ->
                    pendingReplaceFitMode = mode
                    val photoFile = composerVm.fileHelper.createTempFile("composer_cam", "jpg")
                    pendingCameraFile = photoFile
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        composerVm.getApplication(),
                        "${composerVm.getApplication<android.app.Application>().packageName}.fileprovider",
                        photoFile
                    )
                    captureForReplaceLauncher.launch(uri)
                },
                onDismiss = { activeSheet = ComposerSheetType.NONE }
            )
        }
        ComposerSheetType.LAYERS -> {
            LayersPanelSheet(
                objects = state.activePage.images,
                selectedIds = state.selectedIds,
                bitmaps = bitmaps,
                isDark = isDark,
                reduceTransparency = a11y.reduceTransparency,
                onSelect = { id -> composerVm.selectObject(id) },
                onToggleVisibility = composerVm::toggleLayerVisibility,
                onToggleLock = composerVm::toggleLayerLock,
                onMoveOrder = composerVm::moveLayerUpDown,
                onDismiss = { activeSheet = ComposerSheetType.NONE }
            )
        }
        ComposerSheetType.AUTO_STACK -> {
            AutoStackSheet(
                landscape = state.landscape,
                marginMm = state.marginMm,
                hasMultiplePagesOrClipboard = state.pages.size > 1 || state.clipboard.isNotEmpty(),
                onToggleLandscape = composerVm::toggleLandscape,
                onSelectMargin = composerVm::setMarginMm,
                onApplyLayout = composerVm::applyAutoStackLayout,
                onPasteClipboard = composerVm::pasteClipboard,
                onDuplicateToAllPages = composerVm::duplicateSelectedToAllPages,
                canDuplicateToAll = state.selectedIds.isNotEmpty() && state.pages.size > 1,
                canPaste = state.clipboard.isNotEmpty(),
                onDismiss = { activeSheet = ComposerSheetType.NONE }
            )
        }
        ComposerSheetType.EXPORT -> {
            ComposerExportSheet(
                pageCount = state.pages.size,
                watermarkEnabled = settings.watermarkScansAndCollages,
                onToggleWatermark = mainVm::setWatermarkScansAndCollages,
                lastExportResult = state.lastExportResult,
                onExportPdf = {
                    composerVm.exportPdf(
                        baseName = mainVm.nextPaperlyBaseName("pdf"),
                        applyWatermark = settings.watermarkScansAndCollages
                    )
                },
                onExportImages = { asPng ->
                    val ext = if (state.pages.size > 1) "zip" else if (asPng) "png" else "jpg"
                    composerVm.exportImages(
                        asPng = asPng,
                        baseName = mainVm.nextPaperlyBaseName(ext),
                        applyWatermark = settings.watermarkScansAndCollages
                    )
                },
                onSaveAs = { res: ComposerExportResult ->
                    mainVm.requestSaveAs(res.file, res.fileName, res.mimeType)
                },
                onShare = { res: ComposerExportResult ->
                    mainVm.shareFile(res.file, res.file.extension.ifBlank { "pdf" })
                },
                onOpenPdfInPaperly = { res: ComposerExportResult ->
                    mainVm.openGeneratedPdfInWorkspace(res.file, res.fileName)
                },
                onDismiss = { activeSheet = ComposerSheetType.NONE }
            )
        }
        ComposerSheetType.NONE -> Unit
    }
}

@Composable
private fun PageComposerStatusStrip(
    pageCount: Int,
    activePageIndex: Int,
    snapEnabled: Boolean,
    multiSelectMode: Boolean,
    selectedCount: Int,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onSelectPage: (Int) -> Unit,
    onAddPage: () -> Unit,
    onDeletePage: () -> Unit,
    onToggleSnap: () -> Unit,
    onToggleMultiSelect: () -> Unit,
    onOpenLayouts: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(glassBarContainerColor(isDark, reduceTransparency))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = snapEnabled,
            onClick = onToggleSnap,
            leadingIcon = { Icon(Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (snapEnabled) "Snap On" else "Snap Off") },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = BurntOrange.copy(alpha = 0.16f),
                selectedLabelColor = BurntOrange,
                selectedLeadingIconColor = BurntOrange
            ),
            modifier = Modifier.testTag("composer_snap_toggle")
        )

        FilterChip(
            selected = multiSelectMode,
            onClick = onToggleMultiSelect,
            leadingIcon = {
                Icon(
                    if (multiSelectMode) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            label = { Text(if (selectedCount > 1) "Select ($selectedCount)" else "Select") },
            modifier = Modifier.testTag("composer_multiselect_toggle")
        )

        FilterChip(
            selected = false,
            onClick = onOpenLayouts,
            leadingIcon = { Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text("Layouts") },
            modifier = Modifier.testTag("composer_layouts_chip")
        )

        repeat(pageCount) { idx ->
            FilterChip(
                selected = idx == activePageIndex,
                onClick = { onSelectPage(idx) },
                label = { Text("P${idx + 1}") }
            )
        }

        FilterChip(
            selected = false,
            onClick = onAddPage,
            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text("Page") }
        )

        if (pageCount > 1) {
            FilterChip(
                selected = false,
                onClick = onDeletePage,
                leadingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Remove P${activePageIndex + 1}") }
            )
        }
    }
}

@Composable
private fun InteractiveA4CanvasStage(
    objects: List<ComposerImageObject>,
    selectedIds: Set<String>,
    primarySelectedId: String?,
    landscape: Boolean,
    marginMm: Float,
    snapGuides: List<com.example.composer.model.SnapGuideLine>,
    bitmaps: Map<String, android.graphics.Bitmap>,
    showWatermarkPreview: Boolean,
    onBeginGesture: () -> Unit,
    onCommitGesture: () -> Unit,
    onTapObject: (String, Boolean) -> Unit,
    onLongPressObject: (String) -> Unit,
    onTapEmpty: () -> Unit,
    onDragByMm: (Float, Float) -> Unit,
    onResizeHandle: (ResizeHandle, Float, Float) -> Unit,
    onRotateAngle: (Float) -> Unit,
    onPinchScale: (Float) -> Unit
) {
    val (pageWMm, pageHMm) = PageComposerEngine.pageDimensionsMm(landscape)
    val pageRatio = pageWMm / pageHMm
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val (sheetWPx, sheetHPx) = if (maxW / maxH.coerceAtLeast(1f) > pageRatio) {
            (maxH * pageRatio) to maxH
        } else {
            maxW to (maxW / pageRatio)
        }
        val sheetWdp = with(density) { sheetWPx.toDp() }
        val sheetHdp = with(density) { sheetHPx.toDp() }
        val pxPerMm = sheetWPx / pageWMm
        val touchHitRadiusPx = with(density) { 24.dp.toPx() } // 48dp diameter interactive zone
        val rotateKnobOffsetPx = with(density) { 30.dp.toPx() }

        Box(
            modifier = Modifier
                .width(sheetWdp)
                .height(sheetHdp)
                .shadow(elevation = 14.dp, shape = RoundedCornerShape(4.dp))
                .background(Color.White)
                .border(1.dp, Color(0xFFDCD5CC))
                .pointerInput(objects, selectedIds, primarySelectedId, pxPerMm) {
                    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                    val touchSlop = viewConfiguration.touchSlop

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downTime = System.currentTimeMillis()
                        val startPos = down.position
                        var mode = ActiveDragMode.NONE
                        var activeHandle: ResizeHandle? = null
                        var hitBodyId: String? = null
                        var gestureStarted = false
                        var movedPastSlop = false
                        var longPressFired = false
                        var prevPos = startPos

                        val primaryObj = objects.find { it.id == primarySelectedId }
                        if (primaryObj != null && !primaryObj.isLocked) {
                            // 1. Check Rotate Handle first
                            val rotPos = computeRotateHandlePx(primaryObj, pxPerMm, rotateKnobOffsetPx)
                            if (hypot(startPos.x - rotPos.x, startPos.y - rotPos.y) <= touchHitRadiusPx) {
                                mode = ActiveDragMode.ROTATE_HANDLE
                            } else {
                                // 2. Check 8 Resize Handles
                                val handles = computeAllHandlePositionsPx(primaryObj, pxPerMm)
                                val matched = handles.minByOrNull { (_, pos) ->
                                    hypot(startPos.x - pos.x, startPos.y - pos.y)
                                }
                                if (matched != null && hypot(startPos.x - matched.second.x, startPos.y - matched.second.y) <= touchHitRadiusPx) {
                                    mode = ActiveDragMode.RESIZE_HANDLE
                                    activeHandle = matched.first
                                }
                            }
                        }

                        if (mode == ActiveDragMode.NONE) {
                            hitBodyId = hitTestTopObject(objects, startPos, pxPerMm)?.id
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val activePointers = event.changes.filter { it.pressed }

                            if (activePointers.isEmpty()) {
                                if (!movedPastSlop && !longPressFired && mode == ActiveDragMode.NONE) {
                                    if (hitBodyId != null) {
                                        onTapObject(hitBodyId, false)
                                    } else {
                                        onTapEmpty()
                                    }
                                }
                                if (gestureStarted) {
                                    onCommitGesture()
                                }
                                break
                            }

                            if (activePointers.size >= 2 && selectedIds.isNotEmpty()) {
                                mode = ActiveDragMode.PINCH
                                if (!gestureStarted) {
                                    onBeginGesture()
                                    gestureStarted = true
                                }
                                val zoom = event.calculateZoom()
                                if (kotlin.math.abs(zoom - 1f) > 0.002f) {
                                    onPinchScale(zoom)
                                    event.changes.forEach { it.consume() }
                                }
                                movedPastSlop = true
                                continue
                            }

                            val change = activePointers.first()
                            val curPos = change.position
                            val totalDist = hypot(curPos.x - startPos.x, curPos.y - startPos.y)
                            val deltaPx = curPos - prevPos
                            prevPos = curPos

                            if (!movedPastSlop && mode == ActiveDragMode.NONE && hitBodyId != null && !longPressFired) {
                                if (System.currentTimeMillis() - downTime >= longPressTimeout && totalDist < touchSlop) {
                                    longPressFired = true
                                    onLongPressObject(hitBodyId)
                                }
                            }

                            if (totalDist >= touchSlop) {
                                movedPastSlop = true
                                if (mode == ActiveDragMode.NONE && hitBodyId != null) {
                                    mode = ActiveDragMode.BODY_DRAG
                                    if (hitBodyId !in selectedIds) {
                                        onTapObject(hitBodyId, false)
                                    }
                                }
                            }

                            if (movedPastSlop && mode != ActiveDragMode.NONE && mode != ActiveDragMode.PINCH) {
                                if (!gestureStarted) {
                                    onBeginGesture()
                                    gestureStarted = true
                                }
                                when (mode) {
                                    ActiveDragMode.BODY_DRAG -> {
                                        onDragByMm(deltaPx.x / pxPerMm, deltaPx.y / pxPerMm)
                                    }
                                    ActiveDragMode.RESIZE_HANDLE -> {
                                        val handle = activeHandle
                                        val target = objects.find { it.id == primarySelectedId }
                                        if (handle != null && target != null) {
                                            val rad = Math.toRadians(-target.rotationDegrees.toDouble())
                                            val localDxPx = (deltaPx.x * cos(rad) - deltaPx.y * sin(rad)).toFloat()
                                            val localDyPx = (deltaPx.x * sin(rad) + deltaPx.y * cos(rad)).toFloat()
                                            onResizeHandle(handle, localDxPx / pxPerMm, localDyPx / pxPerMm)
                                        }
                                    }
                                    ActiveDragMode.ROTATE_HANDLE -> {
                                        val target = objects.find { it.id == primarySelectedId }
                                        if (target != null) {
                                            val cx = target.centerXMm * pxPerMm
                                            val cy = target.centerYMm * pxPerMm
                                            val angleDeg = Math.toDegrees(atan2((curPos.y - cy).toDouble(), (curPos.x - cx).toDouble())).toFloat() + 90f
                                            onRotateAngle(angleDeg)
                                        }
                                    }
                                    else -> Unit
                                }
                                change.consume()
                            }
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val canvasPxPerMm = size.width / pageWMm
                val previewDpi = canvasPxPerMm * PageComposerConstants.MM_PER_INCH

                // Subtle A4 Print Margin Guides
                if (marginMm > 0f) {
                    val mPx = marginMm * canvasPxPerMm
                    drawRect(
                        color = Color(0xFFB8ACA3).copy(alpha = 0.45f),
                        topLeft = Offset(mPx, mPx),
                        size = Size(size.width - mPx * 2f, size.height - mPx * 2f),
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                        )
                    )
                }

                // Placed objects rendered using exact shared 300 DPI renderer
                val ordered = objects.sortedBy { it.zIndex }
                drawIntoCanvas { canvas ->
                    for (obj in ordered) {
                        if (!obj.isVisible) continue
                        val bmp = bitmaps[obj.sourcePath]
                        if (bmp != null && !bmp.isRecycled) {
                            PageComposerExportEngine.drawObjectToCanvas(
                                canvas = canvas.nativeCanvas,
                                obj = obj,
                                bitmap = bmp,
                                pxPerMm = canvasPxPerMm,
                                dpi = previewDpi
                            )
                        } else {
                            // Loading tile placeholder until decode completes
                            val l = obj.xMm * canvasPxPerMm
                            val t = obj.yMm * canvasPxPerMm
                            val w = obj.widthMm * canvasPxPerMm
                            val h = obj.heightMm * canvasPxPerMm
                            canvas.nativeCanvas.drawRect(
                                l, t, l + w, t + h,
                                android.graphics.Paint().apply { color = android.graphics.Color.LTGRAY }
                            )
                        }
                    }
                }

                // Active Smart Snap Guide Lines
                snapGuides.forEach { guide ->
                    val guideColor = when (guide.kind) {
                        SnapGuideKind.CENTER -> Color(0xFFC4501B)
                        SnapGuideKind.OBJECT -> Color(0xFF2563EB)
                        SnapGuideKind.MARGIN -> Color(0xFF059669)
                    }
                    val posPx = guide.positionMm * canvasPxPerMm
                    if (guide.orientation == SnapGuideOrientation.VERTICAL) {
                        drawLine(
                            color = guideColor,
                            start = Offset(posPx, 0f),
                            end = Offset(posPx, size.height),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                        )
                    } else {
                        drawLine(
                            color = guideColor,
                            start = Offset(0f, posPx),
                            end = Offset(size.width, posPx),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                        )
                    }
                }

                // Selection Frames + 8 Resize Handles + Top Rotate Handle
                for (obj in ordered) {
                    if (obj.id !in selectedIds) continue
                    val isPrimary = obj.id == primarySelectedId
                    val cx = obj.centerXMm * canvasPxPerMm
                    val cy = obj.centerYMm * canvasPxPerMm
                    val wPx = obj.widthMm * canvasPxPerMm
                    val hPx = obj.heightMm * canvasPxPerMm

                    drawContext.canvas.save()
                    drawContext.canvas.translate(cx, cy)
                    drawContext.canvas.rotate(obj.rotationDegrees)

                    drawRect(
                        color = BurntOrange,
                        topLeft = Offset(-wPx / 2f, -hPx / 2f),
                        size = Size(wPx, hPx),
                        style = Stroke(width = if (isPrimary) 2.dp.toPx() else 1.5.dp.toPx())
                    )

                    if (isPrimary && !obj.isLocked) {
                        // Stem + Top Rotate Handle
                        val stemTop = -hPx / 2f - rotateKnobOffsetPx
                        drawLine(
                            color = BurntOrange,
                            start = Offset(0f, -hPx / 2f),
                            end = Offset(0f, stemTop),
                            strokeWidth = 1.5.dp.toPx()
                        )
                        drawCircle(color = Color.White, radius = 8.dp.toPx(), center = Offset(0f, stemTop))
                        drawCircle(color = BurntOrange, radius = 8.dp.toPx(), center = Offset(0f, stemTop), style = Stroke(2.dp.toPx()))

                        // 8 Resize Handles
                        val handleOffsets = listOf(
                            Offset(-wPx / 2f, -hPx / 2f),
                            Offset(0f, -hPx / 2f),
                            Offset(wPx / 2f, -hPx / 2f),
                            Offset(wPx / 2f, 0f),
                            Offset(wPx / 2f, hPx / 2f),
                            Offset(0f, hPx / 2f),
                            Offset(-wPx / 2f, hPx / 2f),
                            Offset(-wPx / 2f, 0f)
                        )
                        handleOffsets.forEachIndexed { idx, pt ->
                            val isCorner = idx % 2 == 0
                            if (isCorner) {
                                drawCircle(color = Color.White, radius = 6.dp.toPx(), center = pt)
                                drawCircle(color = BurntOrange, radius = 6.dp.toPx(), center = pt, style = Stroke(2.dp.toPx()))
                            } else {
                                val r = 5.dp.toPx()
                                drawRoundRect(
                                    color = Color.White,
                                    topLeft = Offset(pt.x - r, pt.y - r),
                                    size = Size(r * 2f, r * 2f),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                )
                                drawRoundRect(
                                    color = BurntOrange,
                                    topLeft = Offset(pt.x - r, pt.y - r),
                                    size = Size(r * 2f, r * 2f),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                    style = Stroke(2.dp.toPx())
                                )
                            }
                        }
                    }

                    drawContext.canvas.restore()
                }
            }

            // Low-resolution (<150 DPI) and Locked badges overlaid cleanly
            objects.forEach { obj ->
                val isLowRes = PageComposerEngine.isLowResolution(obj)
                if (obj.isVisible && (isLowRes || obj.isLocked)) {
                    val leftPx = (obj.xMm * pxPerMm).roundToInt() + 6
                    val topPx = (obj.yMm * pxPerMm).roundToInt() + 6
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset { IntOffset(leftPx.coerceAtLeast(4), topPx.coerceAtLeast(4)) },
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isLowRes) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFD97706).copy(alpha = 0.92f)
                            ) {
                                Text(
                                    text = "Low Res",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (obj.isLocked) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF1F1A17).copy(alpha = 0.85f)
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = "Locked",
                                    tint = Color.White,
                                    modifier = Modifier.padding(3.dp).size(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            PaperlyWatermarkPreviewOverlay(
                visible = showWatermarkPreview,
                physicalWidthMm = pageWMm,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun rotateLocalPoint(localX: Float, localY: Float, cx: Float, cy: Float, angleDeg: Float): Offset {
    val rad = Math.toRadians(angleDeg.toDouble())
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    return Offset(
        x = cx + localX * cosA - localY * sinA,
        y = cy + localX * sinA + localY * cosA
    )
}

private fun computeRotateHandlePx(obj: ComposerImageObject, pxPerMm: Float, offsetPx: Float): Offset {
    val cx = obj.centerXMm * pxPerMm
    val cy = obj.centerYMm * pxPerMm
    val hHalf = (obj.heightMm * pxPerMm) / 2f
    return rotateLocalPoint(0f, -hHalf - offsetPx, cx, cy, obj.rotationDegrees)
}

private fun computeAllHandlePositionsPx(obj: ComposerImageObject, pxPerMm: Float): List<Pair<ResizeHandle, Offset>> {
    val cx = obj.centerXMm * pxPerMm
    val cy = obj.centerYMm * pxPerMm
    val hw = (obj.widthMm * pxPerMm) / 2f
    val hh = (obj.heightMm * pxPerMm) / 2f
    val deg = obj.rotationDegrees
    return listOf(
        ResizeHandle.TOP_LEFT to rotateLocalPoint(-hw, -hh, cx, cy, deg),
        ResizeHandle.TOP to rotateLocalPoint(0f, -hh, cx, cy, deg),
        ResizeHandle.TOP_RIGHT to rotateLocalPoint(hw, -hh, cx, cy, deg),
        ResizeHandle.RIGHT to rotateLocalPoint(hw, 0f, cx, cy, deg),
        ResizeHandle.BOTTOM_RIGHT to rotateLocalPoint(hw, hh, cx, cy, deg),
        ResizeHandle.BOTTOM to rotateLocalPoint(0f, hh, cx, cy, deg),
        ResizeHandle.BOTTOM_LEFT to rotateLocalPoint(-hw, hh, cx, cy, deg),
        ResizeHandle.LEFT to rotateLocalPoint(-hw, 0f, cx, cy, deg)
    )
}

private fun hitTestTopObject(
    objects: List<ComposerImageObject>,
    pointPx: Offset,
    pxPerMm: Float
): ComposerImageObject? {
    return objects.filter { it.isVisible }.sortedByDescending { it.zIndex }.firstOrNull { obj ->
        val cx = obj.centerXMm * pxPerMm
        val cy = obj.centerYMm * pxPerMm
        val hw = (obj.widthMm * pxPerMm) / 2f
        val hh = (obj.heightMm * pxPerMm) / 2f
        val rad = Math.toRadians(-obj.rotationDegrees.toDouble())
        val dx = pointPx.x - cx
        val dy = pointPx.y - cy
        val localX = (dx * cos(rad) - dy * sin(rad)).toFloat()
        val localY = (dx * sin(rad) + dy * cos(rad)).toFloat()
        localX in -hw..hw && localY in -hh..hh
    }
}

@Composable
private fun MultiSelectActionStrip(
    selectedCount: Int,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onAlign: (GroupAlignType) -> Unit,
    onCut: () -> Unit,
    onCopyClipboard: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(glassBarContainerColor(isDark, reduceTransparency))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "$selectedCount selected:",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = BurntOrange
        )
        GroupAlignType.entries.forEach { align ->
            FilterChip(
                selected = false,
                onClick = { onAlign(align) },
                label = { Text(align.label) }
            )
        }
        FilterChip(
            selected = false,
            onClick = onCut,
            leadingIcon = { Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text("Cut") }
        )
        FilterChip(
            selected = false,
            onClick = onCopyClipboard,
            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text("Clipboard") }
        )
    }
}

@Composable
private fun ContextualSelectionToolbar(
    isDark: Boolean,
    reduceTransparency: Boolean,
    isLocked: Boolean,
    ratioLocked: Boolean,
    hasClipboard: Boolean,
    onReplace: () -> Unit,
    onCrop: () -> Unit,
    onRotate: () -> Unit,
    onResize: () -> Unit,
    onStroke: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onToFront: () -> Unit,
    onToBack: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleRatioLock: () -> Unit,
    onPaste: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .liquidGlassSurface(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                cornerRadius = 22.dp,
                elevation = 8.dp
            )
    ) {
        // Quick secondary toggles row (Lock Ratio & Paste)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = ratioLocked,
                onClick = onToggleRatioLock,
                leadingIcon = { Icon(Icons.Default.AspectRatio, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(if (ratioLocked) "Lock ratio: On" else "Lock ratio: Free") }
            )
            if (hasClipboard) {
                FilterChip(
                    selected = false,
                    onClick = onPaste,
                    leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Paste") }
                )
            }
        }
        HorizontalDivider(color = glassBarHairlineColor(isDark))

        // Main contextual actions strictly ordered:
        // Replace, Crop, Rotate, Resize, Stroke, Copy, Delete, To Front, To Back, Lock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ComposerToolbarButton("Replace", Icons.Default.FindReplace, false, "toolbar_replace", onReplace)
            ComposerToolbarButton("Crop", Icons.Default.Crop, false, "toolbar_crop", onCrop)
            ComposerToolbarButton("Rotate", Icons.AutoMirrored.Filled.RotateRight, false, "toolbar_rotate", onRotate)
            ComposerToolbarButton("Resize", Icons.Default.PhotoSizeSelectLarge, false, "toolbar_resize", onResize)
            ComposerToolbarButton("Stroke", Icons.Default.BorderStyle, false, "toolbar_stroke", onStroke)
            ComposerToolbarButton("Copy", Icons.Default.ContentCopy, false, "toolbar_copy", onCopy)
            ComposerToolbarButton("Delete", Icons.Default.Delete, false, "toolbar_delete", onDelete)
            ComposerToolbarButton("To Front", Icons.Default.FlipToFront, false, "toolbar_to_front", onToFront)
            ComposerToolbarButton("To Back", Icons.Default.FlipToBack, false, "toolbar_to_back", onToBack)
            ComposerToolbarButton(
                label = if (isLocked) "Unlock" else "Lock",
                icon = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                active = isLocked,
                tag = "toolbar_lock",
                onClick = onToggleLock
            )
        }
    }
}

@Composable
private fun EmptySelectionToolbar(
    isDark: Boolean,
    reduceTransparency: Boolean,
    hasClipboard: Boolean,
    onAddImages: () -> Unit,
    onAutoStack: () -> Unit,
    onLayers: () -> Unit,
    onPaste: () -> Unit,
    onExport: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .liquidGlassSurface(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                cornerRadius = 22.dp,
                elevation = 8.dp
            )
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ComposerToolbarButton("Add Photos", Icons.Default.Add, true, "toolbar_add_photos", onAddImages)
        ComposerToolbarButton("Auto Layout", Icons.Default.GridView, false, "toolbar_autostack", onAutoStack)
        ComposerToolbarButton("Layers", Icons.Default.Layers, false, "toolbar_layers", onLayers)
        if (hasClipboard) {
            ComposerToolbarButton("Paste", Icons.Default.ContentPaste, false, "toolbar_paste", onPaste)
        }
        ComposerToolbarButton("Export PDF", Icons.Default.Save, true, "toolbar_export_pdf", onExport)
    }
}

@Composable
private fun ComposerToolbarButton(
    label: String,
    icon: ImageVector,
    active: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val tint = if (active) BurntOrange else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun InteractiveCropWorkspace(
    obj: ComposerImageObject,
    crop: ComposerCropRect,
    bitmap: android.graphics.Bitmap?,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onAdjustCrop: (ResizeHandle, Float, Float) -> Unit,
    onSelectPreset: (ComposerCropPreset) -> Unit,
    onCornerRadiusChange: (Float) -> Unit,
    onToggleCircleCrop: (Boolean) -> Unit,
    onResetCrop: () -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit
) {
    val srcRatio = (obj.sourceWidthPx.toFloat() / obj.sourceHeightPx.coerceAtLeast(1)).coerceIn(0.2f, 5f)
    val density = LocalDensity.current
    var canvasSizePx by remember { mutableStateOf(IntSize(1, 1)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val maxW = constraints.maxWidth.toFloat()
            val maxH = constraints.maxHeight.toFloat()
            val (boxWPx, boxHPx) = if (maxW / maxH.coerceAtLeast(1f) > srcRatio) {
                (maxH * srcRatio) to maxH
            } else {
                maxW to (maxW / srcRatio)
            }
            val boxWdp = with(density) { boxWPx.toDp() }
            val boxHdp = with(density) { boxHPx.toDp() }
            val hitRadiusPx = with(density) { 24.dp.toPx() }

            Box(
                modifier = Modifier
                    .width(boxWdp)
                    .height(boxHdp)
                    .onSizeChanged { canvasSizePx = it }
                    .pointerInput(crop) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val p = down.position
                            val w = canvasSizePx.width.toFloat().coerceAtLeast(1f)
                            val h = canvasSizePx.height.toFloat().coerceAtLeast(1f)
                            val l = crop.left * w
                            val t = crop.top * h
                            val r = crop.right * w
                            val b = crop.bottom * h
                            val mx = (l + r) / 2f
                            val my = (t + b) / 2f
                            val candidates = listOf(
                                ResizeHandle.TOP_LEFT to Offset(l, t),
                                ResizeHandle.TOP to Offset(mx, t),
                                ResizeHandle.TOP_RIGHT to Offset(r, t),
                                ResizeHandle.RIGHT to Offset(r, my),
                                ResizeHandle.BOTTOM_RIGHT to Offset(r, b),
                                ResizeHandle.BOTTOM to Offset(mx, b),
                                ResizeHandle.BOTTOM_LEFT to Offset(l, b),
                                ResizeHandle.LEFT to Offset(l, my)
                            )
                            val nearest = candidates.minByOrNull { (_, pt) -> hypot(p.x - pt.x, p.y - pt.y) }
                            val activeHandle = if (nearest != null && hypot(p.x - nearest.second.x, p.y - nearest.second.y) <= hitRadiusPx) {
                                nearest.first
                            } else {
                                null
                            } ?: return@awaitEachGesture

                            var prev = p
                            while (true) {
                                val evt = awaitPointerEvent()
                                val pt = evt.changes.firstOrNull() ?: break
                                if (!pt.pressed) break
                                val dxNorm = (pt.position.x - prev.x) / w
                                val dyNorm = (pt.position.y - prev.y) / h
                                prev = pt.position
                                onAdjustCrop(activeHandle, dxNorm, dyNorm)
                                pt.consume()
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (bitmap != null && !bitmap.isRecycled) {
                        drawIntoCanvas { c ->
                            c.nativeCanvas.drawBitmap(
                                bitmap,
                                null,
                                android.graphics.RectF(0f, 0f, size.width, size.height),
                                null
                            )
                        }
                    }

                    val l = crop.left * size.width
                    val t = crop.top * size.height
                    val r = crop.right * size.width
                    val b = crop.bottom * size.height
                    val cw = r - l
                    val ch = b - t

                    // Darken outside crop box
                    val dim = Color.Black.copy(alpha = 0.56f)
                    drawRect(dim, topLeft = Offset(0f, 0f), size = Size(size.width, t))
                    drawRect(dim, topLeft = Offset(0f, b), size = Size(size.width, size.height - b))
                    drawRect(dim, topLeft = Offset(0f, t), size = Size(l, ch))
                    drawRect(dim, topLeft = Offset(r, t), size = Size(size.width - r, ch))

                    // Crop frame
                    if (crop.circleCrop) {
                        val radius = min(cw, ch) / 2f
                        drawCircle(
                            color = BurntOrange,
                            radius = radius,
                            center = Offset(l + cw / 2f, t + ch / 2f),
                            style = Stroke(2.dp.toPx())
                        )
                    } else {
                        drawRect(
                            color = BurntOrange,
                            topLeft = Offset(l, t),
                            size = Size(cw, ch),
                            style = Stroke(2.dp.toPx())
                        )
                    }

                    // Rule-of-thirds grid inside crop area
                    val gridColor = Color.White.copy(alpha = 0.65f)
                    for (i in 1..2) {
                        val gx = l + cw * (i / 3f)
                        val gy = t + ch * (i / 3f)
                        drawLine(gridColor, Offset(gx, t), Offset(gx, b), strokeWidth = 1.dp.toPx())
                        drawLine(gridColor, Offset(l, gy), Offset(r, gy), strokeWidth = 1.dp.toPx())
                    }

                    // 8 crop handles
                    val pts = listOf(
                        Offset(l, t), Offset((l + r) / 2f, t), Offset(r, t),
                        Offset(r, (t + b) / 2f), Offset(r, b), Offset((l + r) / 2f, b),
                        Offset(l, b), Offset(l, (t + b) / 2f)
                    )
                    pts.forEach { pt ->
                        drawCircle(Color.White, radius = 6.dp.toPx(), center = pt)
                        drawCircle(BurntOrange, radius = 6.dp.toPx(), center = pt, style = Stroke(2.dp.toPx()))
                    }
                }
            }
        }

        // Crop controls sheet bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    isDark = isDark,
                    reduceTransparency = reduceTransparency,
                    cornerRadius = 20.dp
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ComposerCropPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = crop.preset == preset && !crop.circleCrop,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.label) }
                    )
                }
                FilterChip(
                    selected = crop.circleCrop,
                    onClick = { onToggleCircleCrop(!crop.circleCrop) },
                    label = { Text("Circle") }
                )
            }

            if (!crop.circleCrop) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Corners", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = crop.cornerRadiusMm,
                        onValueChange = onCornerRadiusChange,
                        valueRange = 0f..30f,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${crop.cornerRadiusMm.roundToInt()} mm", style = MaterialTheme.typography.labelSmall)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onResetCrop) {
                    Text("Reset crop")
                }
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = onApply,
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                    modifier = Modifier.weight(1f).testTag("crop_apply_button")
                ) {
                    Text("Apply")
                }
            }
        }
    }
}
