package com.example.scanner.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ContactPage
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scanner.model.AspectPreset
import com.example.scanner.model.CropDragTarget
import com.example.scanner.model.CropState
import com.example.scanner.model.ImageDisplayTransform
import com.example.scanner.model.ImagePoint
import com.example.scanner.model.ScanObjectType
import com.example.scanner.viewmodel.ScannerUiState
import com.example.scanner.viewmodel.ScannerViewModel
import com.example.ui.responsive.ResponsiveLayoutRules
import com.example.ui.responsive.ScannerBottomActionMode
import com.example.ui.responsive.ScannerTopBarMode
import com.example.ui.theme.BurntOrange
import kotlin.math.atan2
import kotlin.math.roundToInt

@Composable
fun ScannerCropStepScreen(
    uiState: ScannerUiState,
    scannerVm: ScannerViewModel
) {
    val draft = uiState.cropDraft ?: return
    val bmp = draft.previewBitmap

    Scaffold(
        containerColor = Color(0xFF14110F),
        topBar = {
            ScannerCropTopBar(
                showWarpedPreview = uiState.showWarpedPreviewInCrop,
                onRetake = { scannerVm.retakeFromCropReview() },
                onTogglePreview = { scannerVm.toggleCropWarpedPreview() }
            )
        },
        bottomBar = {
            Surface(
                color = Color(0xFF1E1916),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Identified Type selector row (pinned "Type:" label + horizontal scrollable chips with edge fade)
                    val typeScroll = rememberScrollState()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Type:",
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalEdgeFade(typeScroll)
                                .horizontalScroll(typeScroll),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                ScanObjectType.DOCUMENT,
                                ScanObjectType.BOOK,
                                ScanObjectType.ID_CARD,
                                ScanObjectType.RECEIPT,
                                ScanObjectType.BUSINESS_CARD
                            ).forEach { objType ->
                                val isSel = draft.detectedObjectType == objType
                                FilterChip(
                                    selected = isSel,
                                    onClick = { scannerVm.setCropObjectType(objType) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = Color.White.copy(alpha = 0.08f),
                                        labelColor = Color.White.copy(alpha = 0.85f),
                                        selectedContainerColor = BurntOrange,
                                        selectedLabelColor = Color.White
                                    ),
                                    label = {
                                        Text(
                                            text = objType.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // Aspect Ratio Presets + optional fixed-ratio handle lock button
                    val aspectScroll = rememberScrollState()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Aspect:",
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalEdgeFade(aspectScroll)
                                .horizontalScroll(aspectScroll),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AspectPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = draft.aspectPreset == preset,
                                    onClick = { scannerVm.setCropAspectPreset(preset) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                    label = {
                                        Text(
                                            text = preset.label,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }
                        if (draft.aspectPreset != AspectPreset.AUTO || draft.aspectLocked) {
                            Surface(
                                color = if (draft.aspectLocked) BurntOrange.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (draft.aspectLocked) BurntOrange else Color.White.copy(alpha = 0.24f)
                                ),
                                modifier = Modifier
                                    .size(40.dp)
                                    .minimumInteractiveComponentSize()
                                    .clickable { scannerVm.toggleAspectLock() }
                                    .testTag("crop_aspect_lock_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (draft.aspectLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = if (draft.aspectLocked) "Unlock crop aspect ratio" else "Lock crop aspect ratio",
                                        tint = if (draft.aspectLocked) BurntOrange else Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    ScannerCropBottomActionRow(
                        onAutoCrop = { scannerVm.reAutoDetectCropCorners() },
                        onResetCrop = { scannerVm.resetCropToLastAutoOrFull() },
                        onFullCrop = { scannerVm.setCropFullImage() },
                        onRotate90 = { scannerVm.rotateCropDraft90Cw() },
                        onNext = { scannerVm.confirmCropAndProceedToEnhance() }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (draft.detectedObjectType != ScanObjectType.UNKNOWN || uiState.smartScanEnabled) {
                val typeIcon = when (draft.detectedObjectType) {
                    ScanObjectType.BOOK -> Icons.AutoMirrored.Filled.MenuBook
                    ScanObjectType.ID_CARD -> Icons.Default.Badge
                    ScanObjectType.RECEIPT -> Icons.AutoMirrored.Filled.ReceiptLong
                    ScanObjectType.BUSINESS_CARD -> Icons.Default.ContactPage
                    else -> Icons.Default.Description
                }
                Surface(
                    color = BurntOrange.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, BurntOrange.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(typeIcon, contentDescription = null, tint = BurntOrange, modifier = Modifier.size(14.dp))
                        Text(
                            text = draft.detectedObjectType.label,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.showWarpedPreviewInCrop) {
                    val warped = uiState.cropLiveWarpedBitmap
                    if (warped != null && !warped.isRecycled) {
                        Image(
                            bitmap = warped.asImageBitmap(),
                            contentDescription = "Live flattened preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text("Generating flat preview...", color = Color.White)
                    }
                } else if (bmp != null && !bmp.isRecycled) {
                    InteractiveQuadCropEditorHost(
                        bitmap = bmp,
                        cropResetRevision = draft.cropResetRevision,
                        scannerVm = scannerVm
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractiveQuadCropEditorHost(
    bitmap: Bitmap,
    cropResetRevision: Int,
    scannerVm: ScannerViewModel
) {
    // Collect inside this minimal host and read .value only inside Canvas draw & pointerInput
    // so pointer drags redraw only the Canvas at 60fps with zero outer recomposition.
    val cropStateHolder = scannerVm.cropState.collectAsStateWithLifecycle()
    InteractiveQuadCropEditor(
        bitmap = bitmap,
        cropStateHolder = cropStateHolder,
        cropResetRevision = cropResetRevision,
        onUpdateCropState = scannerVm::updateCropStateDuringDrag,
        onCommitCropState = scannerVm::commitCropState
    )
}

@Composable
internal fun ScannerCropTopBar(
    showWarpedPreview: Boolean,
    onRetake: () -> Unit,
    onTogglePreview: () -> Unit,
    applyStatusBarPadding: Boolean = true
) {
    val fontScale = LocalDensity.current.fontScale
    Surface(
        color = Color(0xFF1E1916),
        contentColor = Color.White,
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
                .heightIn(min = 56.dp)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val mode = ResponsiveLayoutRules.scannerTopBarMode(maxWidth.value, fontScale)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (mode == ScannerTopBarMode.WIDE_FULL_LABELS) {
                    TextButton(
                        onClick = onRetake,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("crop_retake_button")
                    ) {
                        Text("Retake", color = Color.White, maxLines = 1, softWrap = false)
                    }
                } else {
                    IconButton(
                        onClick = onRetake,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("crop_retake_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Retake photo",
                            tint = Color.White
                        )
                    }
                }

                Text(
                    text = "Adjust Crop",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                val previewLabel = if (showWarpedPreview) "Corners" else "Flat Preview"
                if (mode == ScannerTopBarMode.WIDE_FULL_LABELS) {
                    Surface(
                        color = if (showWarpedPreview) BurntOrange else Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .clickable(onClick = onTogglePreview)
                            .minimumInteractiveComponentSize()
                            .testTag("crop_preview_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Preview, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(
                                text = previewLabel,
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    Surface(
                        color = if (showWarpedPreview) BurntOrange else Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(onClick = onTogglePreview)
                            .minimumInteractiveComponentSize()
                            .semantics { contentDescription = previewLabel }
                            .testTag("crop_preview_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Preview,
                                contentDescription = previewLabel,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ScannerCropBottomActionRow(
    onAutoCrop: () -> Unit,
    onResetCrop: () -> Unit,
    onFullCrop: () -> Unit,
    onRotate90: () -> Unit,
    onNext: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    var showMoreToolsMenu by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val actionMode = ResponsiveLayoutRules.scannerBottomActionMode(maxWidth.value, fontScale)
        val canFitThreeIconButtonsWithNext = maxWidth >= 260.dp

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (actionMode) {
                ScannerBottomActionMode.WIDE_LABELS,
                ScannerBottomActionMode.COMPACT_SCROLLABLE -> {
                    val actionScroll = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalEdgeFade(actionScroll)
                            .horizontalScroll(actionScroll),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Auto crop (tap) / Reset to last auto or full (long-press)
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .combinedClickable(
                                    onClick = onAutoCrop,
                                    onLongClick = onResetCrop,
                                    onLongClickLabel = "Reset crop to last auto or full position"
                                )
                                .testTag("crop_auto_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Auto", color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                            }
                        }
                        OutlinedButton(
                            onClick = onFullCrop,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("crop_full_button")
                        ) {
                            Icon(Icons.Default.CropFree, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Full", color = Color.White, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onRotate90,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("crop_rotate_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.RotateRight,
                                contentDescription = "Rotate 90°",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = onResetCrop,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("crop_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Reset crop",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                ScannerBottomActionMode.ICON_ONLY_WITH_OVERFLOW -> {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (canFitThreeIconButtonsWithNext) {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .size(48.dp)
                                    .combinedClickable(
                                        onClick = onAutoCrop,
                                        onLongClick = onResetCrop,
                                        onLongClickLabel = "Reset crop"
                                    )
                                    .minimumInteractiveComponentSize()
                                    .testTag("crop_auto_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.AutoFixHigh, contentDescription = "Auto crop (long press to reset)", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable(onClick = onFullCrop)
                                    .minimumInteractiveComponentSize()
                                    .testTag("crop_full_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.CropFree, contentDescription = "Full image", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable(onClick = onRotate90)
                                    .minimumInteractiveComponentSize()
                                    .testTag("crop_rotate_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 90°", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable(onClick = onRotate90)
                                    .minimumInteractiveComponentSize()
                                    .testTag("crop_rotate_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 90°", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = Color.White.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clickable { showMoreToolsMenu = true }
                                        .minimumInteractiveComponentSize()
                                        .testTag("crop_more_tools_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "More crop tools", tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                }
                                DropdownMenu(
                                    expanded = showMoreToolsMenu,
                                    onDismissRequest = { showMoreToolsMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Auto Crop") },
                                        leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null) },
                                        onClick = {
                                            showMoreToolsMenu = false
                                            onAutoCrop()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Reset Crop") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null) },
                                        onClick = {
                                            showMoreToolsMenu = false
                                            onResetCrop()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Full Image") },
                                        leadingIcon = { Icon(Icons.Default.CropFree, contentDescription = null) },
                                        onClick = {
                                            showMoreToolsMenu = false
                                            onFullCrop()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Pinned Next button on the right
            Button(
                onClick = onNext,
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier
                    .widthIn(min = 96.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("crop_next_button")
            ) {
                Text("Next", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun Modifier.horizontalEdgeFade(scrollState: ScrollState): Modifier =
    this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val showLeftFade = scrollState.value > 4
            val showRightFade = scrollState.maxValue > 0 && scrollState.value < scrollState.maxValue - 4
            if (showLeftFade || showRightFade) {
                val leftStop = if (showLeftFade) 0.06f else 0f
                val rightStop = if (showRightFade) 0.90f else 1f
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to if (showLeftFade) Color.Transparent else Color.Black,
                        leftStop to Color.Black,
                        rightStop to Color.Black,
                        1f to if (showRightFade) Color.Transparent else Color.Black
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
        }

private data class ActiveDragFeedback(
    val target: CropDragTarget,
    val pointerScreenPos: Offset
)

@Composable
private fun InteractiveQuadCropEditor(
    bitmap: Bitmap,
    cropStateHolder: State<CropState?>,
    cropResetRevision: Int,
    onUpdateCropState: (CropState) -> Unit,
    onCommitCropState: (CropState) -> Unit
) {
    val imgBmp = remember(bitmap) { bitmap.asImageBitmap() }
    val dragFeedbackState = remember { mutableStateOf<ActiveDragFeedback?>(null) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val transform = remember(bitmap, constraints.maxWidth, constraints.maxHeight) {
            ImageDisplayTransform.fit(
                imageWidthPx = bitmap.width.toFloat(),
                imageHeightPx = bitmap.height.toFloat(),
                viewportWidthPx = constraints.maxWidth.toFloat(),
                viewportHeightPx = constraints.maxHeight.toFloat()
            )
        }
        val latestTransform by rememberUpdatedState(transform)
        val latestOnUpdate by rememberUpdatedState(onUpdateCropState)
        val latestOnCommit by rememberUpdatedState(onCommitCropState)

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("crop_interactive_canvas")
                .pointerInput(bitmap, cropResetRevision) {
                    val cornerHitRadiusPx = 34.dp.toPx() // 68dp effective touch target (>= 48dp)
                    val edgeHitRadiusPx = 28.dp.toPx()   // 56dp effective touch target (>= 48dp)

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tStart = latestTransform
                        val startCrop = cropStateHolder.value ?: return@awaitEachGesture
                        val target = tStart.hitTestHandle(
                            screenX = down.position.x,
                            screenY = down.position.y,
                            cropState = startCrop,
                            cornerHitRadiusPx = cornerHitRadiusPx,
                            edgeHitRadiusPx = edgeHitRadiusPx
                        ) ?: return@awaitEachGesture

                        down.consume()
                        var workingCrop = startCrop
                        var prevScreen = down.position
                        dragFeedbackState.value = ActiveDragFeedback(target, down.position)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                change.consume()
                                dragFeedbackState.value = null
                                latestOnCommit(workingCrop)
                                break
                            }

                            val tNow = latestTransform
                            val deltaScreen = change.position - prevScreen
                            prevScreen = change.position
                            val invScale = if (tNow.scale > 1e-5f) 1f / tNow.scale else 1f
                            val deltaImgX = deltaScreen.x * invScale
                            val deltaImgY = deltaScreen.y * invScale

                            if (deltaImgX != 0f || deltaImgY != 0f) {
                                workingCrop = when (target) {
                                    is CropDragTarget.Corner -> {
                                        val curCorner = workingCrop.corners()[target.index]
                                        val nextTarget = ImagePoint(
                                            x = curCorner.x + deltaImgX,
                                            y = curCorner.y + deltaImgY
                                        )
                                        workingCrop.dragCorner(target.index, nextTarget)
                                    }
                                    is CropDragTarget.Edge -> {
                                        workingCrop.dragEdgeMidpoint(target.index, deltaImgX, deltaImgY)
                                    }
                                    is CropDragTarget.Polygon -> {
                                        workingCrop.movePolygon(deltaImgX, deltaImgY)
                                    }
                                }
                                latestOnUpdate(workingCrop)
                            }
                            dragFeedbackState.value = ActiveDragFeedback(target, change.position)
                            change.consume()
                        }
                    }
                }
        ) {
            val t = transform
            drawImage(
                image = imgBmp,
                dstOffset = IntOffset(t.offsetX.roundToInt(), t.offsetY.roundToInt()),
                dstSize = IntSize(t.displayedWidthPx.roundToInt().coerceAtLeast(1), t.displayedHeightPx.roundToInt().coerceAtLeast(1))
            )

            val crop = cropStateHolder.value ?: return@Canvas
            val screenPts = crop.corners().map { Offset(t.imageToScreenX(it.x), t.imageToScreenY(it.y)) }
            val quadPath = Path().apply {
                moveTo(screenPts[0].x, screenPts[0].y)
                lineTo(screenPts[1].x, screenPts[1].y)
                lineTo(screenPts[2].x, screenPts[2].y)
                lineTo(screenPts[3].x, screenPts[3].y)
                close()
            }

            // Soft dimmed scrim strictly outside the crop quadrilateral
            val imageBoundsPath = Path().apply {
                addRect(
                    Rect(
                        left = t.offsetX,
                        top = t.offsetY,
                        right = t.offsetX + t.displayedWidthPx,
                        bottom = t.offsetY + t.displayedHeightPx
                    )
                )
            }
            val outsidePath = Path().apply {
                op(imageBoundsPath, quadPath, PathOperation.Difference)
            }
            drawPath(path = outsidePath, color = Color.Black.copy(alpha = 0.52f))

            // Subtle alignment 3x3 guide lines inside the crop quad
            val tl = screenPts[0]
            val tr = screenPts[1]
            val br = screenPts[2]
            val bl = screenPts[3]
            for (step in 1..2) {
                val f = step / 3f
                val topPt = lerpOffset(tl, tr, f)
                val botPt = lerpOffset(bl, br, f)
                drawLine(
                    color = Color.White.copy(alpha = 0.24f),
                    start = topPt,
                    end = botPt,
                    strokeWidth = 1.dp.toPx()
                )
                val leftPt = lerpOffset(tl, bl, f)
                val rightPt = lerpOffset(tr, br, f)
                drawLine(
                    color = Color.White.copy(alpha = 0.24f),
                    start = leftPt,
                    end = rightPt,
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Orange live crop outline
            drawPath(
                path = quadPath,
                color = BurntOrange,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            val dragFeedback = dragFeedbackState.value
            val activeCornerIdx = (dragFeedback?.target as? CropDragTarget.Corner)?.index ?: -1
            val activeEdgeIdx = (dragFeedback?.target as? CropDragTarget.Edge)?.index ?: -1

            // Four edge-midpoint pill handles aligned along each side
            val edgePairs = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0)
            edgePairs.forEachIndexed { idx, (aIdx, bIdx) ->
                val pA = screenPts[aIdx]
                val pB = screenPts[bIdx]
                val mid = Offset((pA.x + pB.x) / 2f, (pA.y + pB.y) / 2f)
                val angleDeg = Math.toDegrees(atan2((pB.y - pA.y).toDouble(), (pB.x - pA.x).toDouble())).toFloat()
                val isDraggingEdge = idx == activeEdgeIdx
                val pillLen = if (isDraggingEdge) 26.dp.toPx() else 20.dp.toPx()
                val pillThick = if (isDraggingEdge) 8.dp.toPx() else 6.dp.toPx()
                rotate(degrees = angleDeg, pivot = mid) {
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(mid.x - pillLen / 2f - 1.5.dp.toPx(), mid.y - pillThick / 2f - 1.5.dp.toPx()),
                        size = Size(pillLen + 3.dp.toPx(), pillThick + 3.dp.toPx()),
                        cornerRadius = CornerRadius(pillThick, pillThick)
                    )
                    drawRoundRect(
                        color = BurntOrange,
                        topLeft = Offset(mid.x - pillLen / 2f, mid.y - pillThick / 2f),
                        size = Size(pillLen, pillThick),
                        cornerRadius = CornerRadius(pillThick, pillThick)
                    )
                }
            }

            // Four corner handles
            screenPts.forEachIndexed { idx, p ->
                val isDraggingCorner = idx == activeCornerIdx
                val radius = if (isDraggingCorner) 13.dp.toPx() else 10.dp.toPx()
                if (isDraggingCorner) {
                    drawCircle(color = BurntOrange.copy(alpha = 0.28f), radius = radius + 8.dp.toPx(), center = p)
                }
                drawCircle(color = Color.White, radius = radius + 2.dp.toPx(), center = p)
                drawCircle(color = BurntOrange, radius = radius, center = p)
                drawCircle(color = Color.White, radius = 3.2.dp.toPx(), center = p)
            }

            // Circular Magnifier Loupe positioned away from finger when dragging a corner or edge handle
            val loupeImgPoint = when (val tgt = dragFeedback?.target) {
                is CropDragTarget.Corner -> crop.corners()[tgt.index]
                is CropDragTarget.Edge -> crop.edgeMidpoints()[tgt.index]
                else -> null
            }
            if (loupeImgPoint != null && dragFeedback != null) {
                val finger = dragFeedback.pointerScreenPos
                val loupeRadius = 56.dp.toPx()
                val margin = 12.dp.toPx()
                val loupeCenterX = if (finger.x > size.width * 0.65f) {
                    (finger.x - loupeRadius * 1.4f).coerceIn(loupeRadius + margin, size.width - loupeRadius - margin)
                } else if (finger.x < size.width * 0.35f) {
                    (finger.x + loupeRadius * 1.4f).coerceIn(loupeRadius + margin, size.width - loupeRadius - margin)
                } else {
                    finger.x.coerceIn(loupeRadius + margin, size.width - loupeRadius - margin)
                }
                val loupeCenterY = if (finger.y > loupeRadius * 2.7f) {
                    finger.y - loupeRadius * 2.15f
                } else {
                    (finger.y + loupeRadius * 2.15f).coerceAtMost(size.height - loupeRadius - margin)
                }
                val loupeCenter = Offset(loupeCenterX, loupeCenterY)
                val loupePath = Path().apply {
                    addOval(
                        Rect(
                            left = loupeCenter.x - loupeRadius,
                            top = loupeCenter.y - loupeRadius,
                            right = loupeCenter.x + loupeRadius,
                            bottom = loupeCenter.y + loupeRadius
                        )
                    )
                }

                val zoomFactor = 2.5f
                val srcHalfW = (bitmap.width / (2f * zoomFactor * 2.2f)).roundToInt().coerceAtLeast(24)
                val srcHalfH = (bitmap.height / (2f * zoomFactor * 2.2f)).roundToInt().coerceAtLeast(24)
                val srcCx = loupeImgPoint.x.roundToInt()
                val srcCy = loupeImgPoint.y.roundToInt()
                val srcLeft = (srcCx - srcHalfW).coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
                val srcTop = (srcCy - srcHalfH).coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
                val srcRight = (srcCx + srcHalfW).coerceIn(srcLeft + 1, bitmap.width)
                val srcBottom = (srcCy + srcHalfH).coerceIn(srcTop + 1, bitmap.height)

                clipPath(loupePath) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(loupeCenter.x - loupeRadius, loupeCenter.y - loupeRadius),
                        size = Size(loupeRadius * 2, loupeRadius * 2)
                    )
                    drawImage(
                        image = imgBmp,
                        srcOffset = IntOffset(srcLeft, srcTop),
                        srcSize = IntSize((srcRight - srcLeft).coerceAtLeast(1), (srcBottom - srcTop).coerceAtLeast(1)),
                        dstOffset = IntOffset((loupeCenter.x - loupeRadius).roundToInt(), (loupeCenter.y - loupeRadius).roundToInt()),
                        dstSize = IntSize((loupeRadius * 2).roundToInt(), (loupeRadius * 2).roundToInt())
                    )
                    drawLine(
                        color = BurntOrange,
                        start = Offset(loupeCenter.x - 14.dp.toPx(), loupeCenter.y),
                        end = Offset(loupeCenter.x + 14.dp.toPx(), loupeCenter.y),
                        strokeWidth = 2.dp.toPx()
                    )
                    drawLine(
                        color = BurntOrange,
                        start = Offset(loupeCenter.x, loupeCenter.y - 14.dp.toPx()),
                        end = Offset(loupeCenter.x, loupeCenter.y + 14.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }
                drawCircle(
                    color = Color.White,
                    radius = loupeRadius,
                    center = loupeCenter,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }
    }
}

private fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
    Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
