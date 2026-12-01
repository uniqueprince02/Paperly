package com.example.scanner.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ContactPage
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.scanner.model.AspectPreset
import com.example.scanner.model.ScanCorner
import com.example.scanner.model.ScanObjectType
import com.example.scanner.viewmodel.ScannerUiState
import com.example.scanner.viewmodel.ScannerViewModel
import com.example.ui.theme.BurntOrange
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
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
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1E1916),
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                title = {
                    val typeIcon = when (draft.detectedObjectType) {
                        ScanObjectType.BOOK -> Icons.AutoMirrored.Filled.MenuBook
                        ScanObjectType.ID_CARD -> Icons.Default.Badge
                        ScanObjectType.RECEIPT -> Icons.AutoMirrored.Filled.ReceiptLong
                        ScanObjectType.BUSINESS_CARD -> Icons.Default.ContactPage
                        else -> Icons.Default.Description
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Adjust Crop")
                        if (draft.detectedObjectType != ScanObjectType.UNKNOWN || uiState.smartScanEnabled) {
                            Surface(
                                color = BurntOrange.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, BurntOrange.copy(alpha = 0.65f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(typeIcon, contentDescription = null, tint = BurntOrange, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = draft.detectedObjectType.label,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                },
                navigationIcon = {
                    TextButton(
                        onClick = { scannerVm.retakeFromCropReview() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("crop_retake_button")
                    ) {
                        Text("Retake", color = Color.White)
                    }
                },
                actions = {
                    Surface(
                        color = if (uiState.showWarpedPreviewInCrop) BurntOrange else Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clickable { scannerVm.toggleCropWarpedPreview() }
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
                                text = if (uiState.showWarpedPreviewInCrop) "Corners" else "Flat Preview",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                },
                modifier = Modifier.statusBarsPadding()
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
                    // Identified Type selector row (Document / Book / ID Card / Receipt / Card)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Type:",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelMedium
                        )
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
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color.White.copy(alpha = 0.08f),
                                    labelColor = Color.White.copy(alpha = 0.85f),
                                    selectedContainerColor = BurntOrange,
                                    selectedLabelColor = Color.White
                                ),
                                label = { Text(objType.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    // Aspect Ratio Presets
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Aspect:",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelMedium
                        )
                        AspectPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = draft.aspectPreset == preset,
                                onClick = { scannerVm.setCropAspectPreset(preset) },
                                label = { Text(preset.label) }
                            )
                        }
                    }

                    // Tools row + Next
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { scannerVm.reAutoDetectCropCorners() },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Auto", color = Color.White)
                        }
                        OutlinedButton(
                            onClick = { scannerVm.setCropFullImage() },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.CropFree, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Full", color = Color.White)
                        }
                        OutlinedButton(
                            onClick = { scannerVm.rotateCropDraft90Cw() },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 90°", tint = Color.White, modifier = Modifier.size(18.dp))
                        }

                        Button(
                            onClick = { scannerVm.confirmCropAndProceedToEnhance() },
                            colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("crop_next_button")
                        ) {
                            Text("Next", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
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
                InteractiveQuadCropEditor(
                    bitmap = bmp,
                    corners = draft.quad.asList(),
                    onUpdateCorner = { idx, corner, snap ->
                        scannerVm.updateCropCorner(idx, corner, snap)
                    }
                )
            }
        }
    }
}

@Composable
private fun InteractiveQuadCropEditor(
    bitmap: Bitmap,
    corners: List<ScanCorner>,
    onUpdateCorner: (index: Int, corner: ScanCorner, snapToEdge: Boolean) -> Unit
) {
    val imgBmp = remember(bitmap) { bitmap.asImageBitmap() }
    var activeCornerIdx by remember { mutableIntStateOf(-1) }
    var latestDragScreenOffset by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val boxW = constraints.maxWidth.toFloat()
        val boxH = constraints.maxHeight.toFloat()
        val scale = min(boxW / bitmap.width.coerceAtLeast(1), boxH / bitmap.height.coerceAtLeast(1))
        val dispW = bitmap.width * scale
        val dispH = bitmap.height * scale
        val leftOffset = (boxW - dispW) / 2f
        val topOffset = (boxH - dispH) / 2f

        fun toScreen(c: ScanCorner): Offset = Offset(
            x = leftOffset + c.x * dispW,
            y = topOffset + c.y * dispH
        )

        fun toNorm(o: Offset): ScanCorner = ScanCorner(
            x = ((o.x - leftOffset) / dispW.coerceAtLeast(1f)).coerceIn(0f, 1f),
            y = ((o.y - topOffset) / dispH.coerceAtLeast(1f)).coerceIn(0f, 1f)
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(bitmap, dispW, dispH) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val pts = corners.map(::toScreen)
                            val hitIdx = pts.indices.minByOrNull { i ->
                                hypot(pts[i].x - start.x, pts[i].y - start.y)
                            } ?: -1
                            if (hitIdx >= 0 && hypot(pts[hitIdx].x - start.x, pts[hitIdx].y - start.y) <= 72.dp.toPx()) {
                                activeCornerIdx = hitIdx
                                latestDragScreenOffset = pts[hitIdx]
                            } else {
                                activeCornerIdx = -1
                            }
                        },
                        onDragEnd = {
                            if (activeCornerIdx in 0..3) {
                                val finalCorner = corners[activeCornerIdx]
                                onUpdateCorner(activeCornerIdx, finalCorner, true)
                            }
                            activeCornerIdx = -1
                        },
                        onDragCancel = {
                            activeCornerIdx = -1
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (activeCornerIdx in 0..3) {
                                val cur = toScreen(corners[activeCornerIdx])
                                val nextScreen = Offset(
                                    x = (cur.x + dragAmount.x).coerceIn(leftOffset, leftOffset + dispW),
                                    y = (cur.y + dragAmount.y).coerceIn(topOffset, topOffset + dispH)
                                )
                                latestDragScreenOffset = nextScreen
                                onUpdateCorner(activeCornerIdx, toNorm(nextScreen), false)
                            }
                        }
                    )
                }
        ) {
            // Draw base captured photo centered
            drawImage(
                image = imgBmp,
                dstOffset = IntOffset(leftOffset.roundToInt(), topOffset.roundToInt()),
                dstSize = IntSize(dispW.roundToInt(), dispH.roundToInt())
            )

            val pts = corners.map(::toScreen)
            if (pts.size == 4) {
                val quadPath = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                // Subtle translucent highlight inside selected crop quad
                drawPath(path = quadPath, color = BurntOrange.copy(alpha = 0.14f))
                drawPath(
                    path = quadPath,
                    color = BurntOrange,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )

                // Mid-edge handles indicator + Corner Handles
                pts.forEachIndexed { idx, p ->
                    val isDragging = idx == activeCornerIdx
                    val radius = if (isDragging) 14.dp.toPx() else 11.dp.toPx()
                    drawCircle(color = Color.White, radius = radius + 2.dp.toPx(), center = p)
                    drawCircle(color = BurntOrange, radius = radius, center = p)
                    drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = p)
                }
            }

            // Circular Magnifier Loupe when dragging a corner
            if (activeCornerIdx in 0..3) {
                val cornerNorm = corners[activeCornerIdx]
                val loupeRadius = 56.dp.toPx()
                val loupeCenterX = (latestDragScreenOffset.x).coerceIn(loupeRadius + 8f, size.width - loupeRadius - 8f)
                val loupeCenterY = if (latestDragScreenOffset.y > loupeRadius * 2.6f) {
                    latestDragScreenOffset.y - loupeRadius * 2.0f
                } else {
                    latestDragScreenOffset.y + loupeRadius * 2.0f
                }
                val loupeCenter = Offset(loupeCenterX, loupeCenterY)

                val loupePath = Path().apply {
                    addOval(
                        androidx.compose.ui.geometry.Rect(
                            left = loupeCenter.x - loupeRadius,
                            top = loupeCenter.y - loupeRadius,
                            right = loupeCenter.x + loupeRadius,
                            bottom = loupeCenter.y + loupeRadius
                        )
                    )
                }

                // Draw magnified bitmap crop inside circular clip
                val zoomFactor = 2.4f
                val srcHalfW = (bitmap.width / (2f * zoomFactor * 2.2f)).roundToInt().coerceAtLeast(24)
                val srcHalfH = (bitmap.height / (2f * zoomFactor * 2.2f)).roundToInt().coerceAtLeast(24)
                val srcCx = (cornerNorm.x * bitmap.width).roundToInt()
                val srcCy = (cornerNorm.y * bitmap.height).roundToInt()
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
                    // Precision crosshair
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
