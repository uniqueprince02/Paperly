package com.example.ui.screens.pptx

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.PptxSlide
import com.example.model.SlideVisualElement
import com.example.service.PptxPresentationTemplates
import com.example.service.SlideBitmapRenderer
import com.example.ui.theme.BurntOrange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class DragHandleKind {
    MOVE, NW, N, NE, W, E, SW, S, SE, ROTATE
}

@Composable
fun PptxInteractiveCanvas(
    slide: PptxSlide,
    isEditMode: Boolean,
    selectedElementId: String?,
    drawTool: PptxDrawTool,
    inkColorArgb: Int,
    inkStrokeWidthPt: Float,
    inkOpacity: Float,
    zoomScale: Float,
    panOffset: Offset,
    onZoomPanChange: (Float, Offset) -> Unit,
    onSelectElement: (String?) -> Unit,
    onBeginDragEdit: () -> Unit,
    onUpdateElementGeometry: (id: String, x: Float, y: Float, w: Float, h: Float, rotDeg: Float) -> Unit,
    onCommitShapeText: (elementId: String, text: String) -> Unit,
    onCommitTableCellText: (elementId: String, row: Int, col: Int, text: String) -> Unit,
    onSelectTableCell: (elementId: String, row: Int, col: Int) -> Unit,
    onAddInkStroke: (SlideVisualElement.ShapeElement) -> Unit,
    onEraseInkAt: (normX: Float, normY: Float) -> Unit,
    onQuickAction: (action: String, elementId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ratio = (slide.slideWidthPt / slide.slideHeightPt.coerceAtLeast(1f)).coerceIn(0.4f, 3.0f)
    val density = LocalDensity.current

    // Track live gesture delta locally so dragging/resizing/rotating feels 60fps before committing
    var activeDragElementId by remember(slide.id, isEditMode) { mutableStateOf<String?>(null) }
    var draftBox by remember { mutableStateOf<FloatArray?>(null) } // [x, y, w, h, rotDeg]
    var snapCenterX by remember { mutableStateOf(false) }
    var snapCenterY by remember { mutableStateOf(false) }

    // Inline text editor dialog state (double-tap a shape or table cell)
    var editingTextElement by remember { mutableStateOf<SlideVisualElement.ShapeElement?>(null) }
    var editingTextDraft by remember { mutableStateOf("") }
    var editingTableCell by remember { mutableStateOf<Triple<SlideVisualElement.TableElement, Int, Int>?>(null) }
    var editingTableCellDraft by remember { mutableStateOf("") }

    val renderedBitmap by produceState<Bitmap?>(initialValue = null, slide) {
        value = withContext(Dispatchers.Default) {
            SlideBitmapRenderer.render(slide, width = 1440)
        }
    }

    val liveInkPoints = remember { mutableStateListOf<Pair<Float, Float>>() }
    var slidePxW by remember { mutableFloatStateOf(1f) }
    var slidePxH by remember { mutableFloatStateOf(1f) }
    var containerW by remember { mutableFloatStateOf(1f) }
    var containerH by remember { mutableFloatStateOf(1f) }

    val latestZoom by rememberUpdatedState(zoomScale)
    val latestPan by rememberUpdatedState(panOffset)
    val latestSlide by rememberUpdatedState(slide)
    val latestSelectedId by rememberUpdatedState(selectedElementId)
    val latestDrawTool by rememberUpdatedState(drawTool)

    val selectedElement = slide.elements.firstOrNull { it.id == selectedElementId }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                containerW = it.width.toFloat().coerceAtLeast(1f)
                containerH = it.height.toFloat().coerceAtLeast(1f)
            }
            .pointerInput(isEditMode, drawTool) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        val z = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (pressed >= 2 || (!isEditMode && latestZoom > 1.05f && latestDrawTool == PptxDrawTool.NONE)) {
                            val next = (latestZoom * z).coerceIn(1f, 4f)
                            val clampedZoom = if (next < 1.03f) 1f else next
                            val nextPan = if (clampedZoom <= 1.05f) {
                                Offset.Zero
                            } else {
                                val maxX = containerW * (clampedZoom - 1f) / 2f
                                val maxY = containerH * (clampedZoom - 1f) / 2f
                                Offset(
                                    (latestPan.x + pan.x).coerceIn(-maxX, maxX),
                                    (latestPan.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            }
                            onZoomPanChange(clampedZoom, nextPan)
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp)
                .aspectRatio(ratio)
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
                .onSizeChanged {
                    slidePxW = it.width.toFloat().coerceAtLeast(1f)
                    slidePxH = it.height.toFloat().coerceAtLeast(1f)
                }
        ) {
            // Slide Card Surface
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(3.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("pptx_active_slide_surface")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val bmp = renderedBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Slide ${slide.index}: ${slide.title}",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = BurntOrange, modifier = Modifier.size(28.dp))
                        }
                    }

                    // Tap / Double-tap / Draw Overlay
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (isEditMode && drawTool != PptxDrawTool.NONE) {
                                    Modifier.pointerInput(slide.id, drawTool, inkColorArgb, inkStrokeWidthPt, inkOpacity) {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val nx = (start.x / slidePxW).coerceIn(0f, 1f)
                                                val ny = (start.y / slidePxH).coerceIn(0f, 1f)
                                                if (latestDrawTool == PptxDrawTool.ERASER) {
                                                    onEraseInkAt(nx, ny)
                                                } else {
                                                    liveInkPoints.clear()
                                                    liveInkPoints.add(nx to ny)
                                                }
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val nx = (change.position.x / slidePxW).coerceIn(0f, 1f)
                                                val ny = (change.position.y / slidePxH).coerceIn(0f, 1f)
                                                if (latestDrawTool == PptxDrawTool.ERASER) {
                                                    onEraseInkAt(nx, ny)
                                                } else {
                                                    liveInkPoints.add(nx to ny)
                                                }
                                            },
                                            onDragEnd = {
                                                if (latestDrawTool != PptxDrawTool.ERASER && liveInkPoints.isNotEmpty()) {
                                                    val effectiveAlpha = when (latestDrawTool) {
                                                        PptxDrawTool.HIGHLIGHTER -> 0.40f
                                                        PptxDrawTool.PENCIL -> 0.78f
                                                        else -> inkOpacity
                                                    }
                                                    val widthPt = if (latestDrawTool == PptxDrawTool.HIGHLIGHTER) {
                                                        (inkStrokeWidthPt * 2.4f).coerceAtLeast(10f)
                                                    } else inkStrokeWidthPt
                                                    PptxPresentationTemplates.pointsToInkShapeElement(
                                                        pointsNorm = liveInkPoints.toList(),
                                                        colorArgb = inkColorArgb,
                                                        strokeWidthPt = widthPt,
                                                        opacity = effectiveAlpha
                                                    )?.let { strokeEl ->
                                                        onAddInkStroke(strokeEl)
                                                    }
                                                }
                                                liveInkPoints.clear()
                                            },
                                            onDragCancel = { liveInkPoints.clear() }
                                        )
                                    }
                                } else {
                                    Modifier.pointerInput(slide.id, isEditMode) {
                                        detectTapGestures(
                                            onTap = { pos ->
                                                if (!isEditMode) return@detectTapGestures
                                                val nx = pos.x / slidePxW
                                                val ny = pos.y / slidePxH
                                                val hit = hitTestTopElement(latestSlide.elements, nx, ny)
                                                onSelectElement(hit?.id)
                                                if (hit is SlideVisualElement.TableElement) {
                                                    val (r, c) = hitTableCell(hit, nx, ny)
                                                    onSelectTableCell(hit.id, r, c)
                                                }
                                            },
                                            onDoubleTap = { pos ->
                                                if (!isEditMode) {
                                                    if (latestZoom > 1.05f) {
                                                        onZoomPanChange(1f, Offset.Zero)
                                                    } else {
                                                        onZoomPanChange(2.1f, Offset.Zero)
                                                    }
                                                    return@detectTapGestures
                                                }
                                                val nx = pos.x / slidePxW
                                                val ny = pos.y / slidePxH
                                                val hit = hitTestTopElement(latestSlide.elements, nx, ny)
                                                when (hit) {
                                                    is SlideVisualElement.ShapeElement -> {
                                                        onSelectElement(hit.id)
                                                        editingTextElement = hit
                                                        editingTextDraft = PptxElementMutator.extractEditableText(hit)
                                                    }
                                                    is SlideVisualElement.TableElement -> {
                                                        onSelectElement(hit.id)
                                                        val (r, c) = hitTableCell(hit, nx, ny)
                                                        onSelectTableCell(hit.id, r, c)
                                                        editingTableCell = Triple(hit, r, c)
                                                        editingTableCellDraft = hit.rows.getOrNull(r)?.getOrNull(c)
                                                            ?.paragraphs?.joinToString("\n") { p ->
                                                                p.runs.joinToString("") { it.text }
                                                            }.orEmpty()
                                                    }
                                                    else -> Unit
                                                }
                                            }
                                        )
                                    }
                                }
                            )
                    ) {
                        // Snap guidelines + selection handles + live ink preview drawn cleanly via Canvas
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // Live ink preview while finger/stylus drags
                            if (liveInkPoints.size >= 2) {
                                val path = Path()
                                liveInkPoints.forEachIndexed { i, (nx, ny) ->
                                    val px = nx * size.width
                                    val py = ny * size.height
                                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                }
                                val previewAlpha = when (drawTool) {
                                    PptxDrawTool.HIGHLIGHTER -> 0.40f
                                    PptxDrawTool.PENCIL -> 0.78f
                                    else -> inkOpacity
                                }
                                drawPath(
                                    path = path,
                                    color = Color(inkColorArgb).copy(alpha = previewAlpha),
                                    style = Stroke(
                                        width = (inkStrokeWidthPt * (size.width / 720f) * if (drawTool == PptxDrawTool.HIGHLIGHTER) 2.4f else 1f)
                                            .coerceAtLeast(3f),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }

                            if (snapCenterX) {
                                drawLine(
                                    color = BurntOrange.copy(alpha = 0.75f),
                                    start = Offset(size.width / 2f, 0f),
                                    end = Offset(size.width / 2f, size.height),
                                    strokeWidth = 2f
                                )
                            }
                            if (snapCenterY) {
                                drawLine(
                                    color = BurntOrange.copy(alpha = 0.75f),
                                    start = Offset(0f, size.height / 2f),
                                    end = Offset(size.width, size.height / 2f),
                                    strokeWidth = 2f
                                )
                            }

                            val sel = selectedElement
                            if (isEditMode && sel != null && drawTool == PptxDrawTool.NONE) {
                                val box = if (activeDragElementId == sel.id && draftBox != null) {
                                    draftBox!!
                                } else {
                                    floatArrayOf(sel.xFrac, sel.yFrac, sel.wFrac, sel.hFrac, sel.rotationDeg)
                                }
                                val left = box[0] * size.width
                                val top = box[1] * size.height
                                val w = (box[2] * size.width).coerceAtLeast(12f)
                                val h = (box[3] * size.height).coerceAtLeast(12f)
                                val rect = Rect(left, top, left + w, top + h)

                                // Border box
                                drawRect(
                                    color = BurntOrange,
                                    topLeft = Offset(rect.left, rect.top),
                                    size = androidx.compose.ui.geometry.Size(rect.width, rect.height),
                                    style = Stroke(width = 3f)
                                )

                                // 8 Resize handles
                                val handleRadius = with(density) { 5.dp.toPx() }
                                val handles = listOf(
                                    Offset(rect.left, rect.top),
                                    Offset(rect.center.x, rect.top),
                                    Offset(rect.right, rect.top),
                                    Offset(rect.left, rect.center.y),
                                    Offset(rect.right, rect.center.y),
                                    Offset(rect.left, rect.bottom),
                                    Offset(rect.center.x, rect.bottom),
                                    Offset(rect.right, rect.bottom)
                                )
                                handles.forEach { pt ->
                                    drawCircle(color = Color.White, radius = handleRadius, center = pt)
                                    drawCircle(color = BurntOrange, radius = handleRadius, center = pt, style = Stroke(2.5f))
                                }

                                // Rotation handle stalk above top center
                                val rotY = (rect.top - with(density) { 24.dp.toPx() }).coerceAtLeast(8f)
                                val rotPt = Offset(rect.center.x, rotY)
                                drawLine(
                                    color = BurntOrange,
                                    start = Offset(rect.center.x, rect.top),
                                    end = rotPt,
                                    strokeWidth = 2.5f
                                )
                                drawCircle(color = BurntOrange, radius = handleRadius * 1.15f, center = rotPt)
                                drawCircle(color = Color.White, radius = handleRadius * 0.6f, center = rotPt)
                            }
                        }

                        // Gesture handler for moving / resizing / rotating the selected element directly
                        if (isEditMode && selectedElement != null && drawTool == PptxDrawTool.NONE) {
                            val sel = selectedElement
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(sel.id) {
                                        var activeHandle: DragHandleKind? = null
                                        var localBox = floatArrayOf(sel.xFrac, sel.yFrac, sel.wFrac, sel.hFrac, sel.rotationDeg)
                                        var startTouch = Offset.Zero

                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val sEl = latestSlide.elements.firstOrNull { it.id == latestSelectedId } ?: return@detectDragGestures
                                                val l = sEl.xFrac * slidePxW
                                                val t = sEl.yFrac * slidePxH
                                                val r = (sEl.xFrac + sEl.wFrac) * slidePxW
                                                val b = (sEl.yFrac + sEl.hFrac) * slidePxH
                                                val cx = (l + r) / 2f
                                                val rotY = (t - with(density) { 24.dp.toPx() }).coerceAtLeast(8f)
                                                val hitTol = with(density) { 22.dp.toPx() }

                                                activeHandle = when {
                                                    dist(start, Offset(cx, rotY)) <= hitTol -> DragHandleKind.ROTATE
                                                    dist(start, Offset(l, t)) <= hitTol -> DragHandleKind.NW
                                                    dist(start, Offset(cx, t)) <= hitTol -> DragHandleKind.N
                                                    dist(start, Offset(r, t)) <= hitTol -> DragHandleKind.NE
                                                    dist(start, Offset(l, (t + b) / 2f)) <= hitTol -> DragHandleKind.W
                                                    dist(start, Offset(r, (t + b) / 2f)) <= hitTol -> DragHandleKind.E
                                                    dist(start, Offset(l, b)) <= hitTol -> DragHandleKind.SW
                                                    dist(start, Offset(cx, b)) <= hitTol -> DragHandleKind.S
                                                    dist(start, Offset(r, b)) <= hitTol -> DragHandleKind.SE
                                                    start.x in (l - hitTol)..(r + hitTol) && start.y in (t - hitTol)..(b + hitTol) ->
                                                        DragHandleKind.MOVE
                                                    else -> null
                                                }
                                                if (activeHandle != null) {
                                                    onBeginDragEdit()
                                                    activeDragElementId = sEl.id
                                                    localBox = floatArrayOf(sEl.xFrac, sEl.yFrac, sEl.wFrac, sEl.hFrac, sEl.rotationDeg)
                                                    draftBox = localBox.copyOf()
                                                    startTouch = start
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                val handle = activeHandle ?: return@detectDragGestures
                                                change.consume()
                                                val dx = dragAmount.x / slidePxW
                                                val dy = dragAmount.y / slidePxH
                                                var x = localBox[0]
                                                var y = localBox[1]
                                                var w = localBox[2]
                                                var h = localBox[3]
                                                var rot = localBox[4]
                                                val minSize = 0.03f

                                                when (handle) {
                                                    DragHandleKind.MOVE -> {
                                                        x = (x + dx).coerceIn(-0.4f, 0.95f)
                                                        y = (y + dy).coerceIn(-0.4f, 0.95f)
                                                        val centerX = x + w / 2f
                                                        val centerY = y + h / 2f
                                                        snapCenterX = abs(centerX - 0.5f) < 0.012f
                                                        snapCenterY = abs(centerY - 0.5f) < 0.012f
                                                        if (snapCenterX) x = 0.5f - w / 2f
                                                        if (snapCenterY) y = 0.5f - h / 2f
                                                    }
                                                    DragHandleKind.E -> w = (w + dx).coerceIn(minSize, 1.4f)
                                                    DragHandleKind.W -> {
                                                        val nextW = (w - dx).coerceIn(minSize, 1.4f)
                                                        x += (w - nextW)
                                                        w = nextW
                                                    }
                                                    DragHandleKind.S -> h = (h + dy).coerceIn(minSize, 1.4f)
                                                    DragHandleKind.N -> {
                                                        val nextH = (h - dy).coerceIn(minSize, 1.4f)
                                                        y += (h - nextH)
                                                        h = nextH
                                                    }
                                                    DragHandleKind.SE -> {
                                                        w = (w + dx).coerceIn(minSize, 1.4f)
                                                        h = (h + dy).coerceIn(minSize, 1.4f)
                                                    }
                                                    DragHandleKind.NW -> {
                                                        val nextW = (w - dx).coerceIn(minSize, 1.4f)
                                                        val nextH = (h - dy).coerceIn(minSize, 1.4f)
                                                        x += (w - nextW)
                                                        y += (h - nextH)
                                                        w = nextW
                                                        h = nextH
                                                    }
                                                    DragHandleKind.NE -> {
                                                        w = (w + dx).coerceIn(minSize, 1.4f)
                                                        val nextH = (h - dy).coerceIn(minSize, 1.4f)
                                                        y += (h - nextH)
                                                        h = nextH
                                                    }
                                                    DragHandleKind.SW -> {
                                                        val nextW = (w - dx).coerceIn(minSize, 1.4f)
                                                        x += (w - nextW)
                                                        w = nextW
                                                        h = (h + dy).coerceIn(minSize, 1.4f)
                                                    }
                                                    DragHandleKind.ROTATE -> {
                                                        val cx = (x + w / 2f) * slidePxW
                                                        val cy = (y + h / 2f) * slidePxH
                                                        val pt = change.position
                                                        val angleRad = atan2((pt.y - cy).toDouble(), (pt.x - cx).toDouble())
                                                        rot = ((angleRad * 180.0 / PI).toFloat() + 90f) % 360f
                                                        if (rot < 0f) rot += 360f
                                                    }
                                                }
                                                localBox = floatArrayOf(x, y, w, h, rot)
                                                draftBox = localBox.copyOf()
                                            },
                                            onDragEnd = {
                                                val draggedId = activeDragElementId
                                                val box = draftBox
                                                if (draggedId != null && box != null) {
                                                    onUpdateElementGeometry(draggedId, box[0], box[1], box[2], box[3], box[4])
                                                }
                                                activeHandle = null
                                                activeDragElementId = null
                                                draftBox = null
                                                snapCenterX = false
                                                snapCenterY = false
                                            },
                                            onDragCancel = {
                                                activeHandle = null
                                                activeDragElementId = null
                                                draftBox = null
                                                snapCenterX = false
                                                snapCenterY = false
                                            }
                                        )
                                    }
                            )
                        }
                    }
                }
            }

            // Contextual Quick-Action Floating Pill above or below selected element
            if (isEditMode && selectedElement != null && drawTool == PptxDrawTool.NONE && activeDragElementId == null) {
                val pillOffsetY = if (selectedElement.yFrac > 0.20f) {
                    ((selectedElement.yFrac * slidePxH) - with(density) { 46.dp.toPx() }).roundToInt().coerceAtLeast(4)
                } else {
                    (((selectedElement.yFrac + selectedElement.hFrac) * slidePxH) + with(density) { 8.dp.toPx() })
                        .roundToInt()
                        .coerceAtMost((slidePxH - with(density) { 44.dp.toPx() }).roundToInt())
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, pillOffsetY) },
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = Color(0xEE1F2227),
                        contentColor = Color.White,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        shadowElevation = 8.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (selectedElement is SlideVisualElement.ShapeElement) {
                                PillMiniButton(Icons.Default.Edit, "Edit") {
                                    editingTextElement = selectedElement
                                    editingTextDraft = PptxElementMutator.extractEditableText(selectedElement)
                                }
                                PillMiniButton(Icons.Default.FormatColorText, "Style") {
                                    onQuickAction("STYLE", selectedElement.id)
                                }
                            }
                            PillMiniButton(Icons.Default.ContentCut, "Cut") { onQuickAction("CUT", selectedElement.id) }
                            PillMiniButton(Icons.Default.ContentCopy, "Copy") { onQuickAction("COPY", selectedElement.id) }
                            PillMiniButton(Icons.Default.LibraryAdd, "Dup") { onQuickAction("DUPLICATE", selectedElement.id) }
                            PillMiniButton(Icons.Default.FlipToFront, "Front") { onQuickAction("FRONT", selectedElement.id) }
                            PillMiniButton(Icons.Default.FlipToBack, "Back") { onQuickAction("BACK", selectedElement.id) }
                            PillMiniButton(Icons.Default.Animation, "Anim") { onQuickAction("ANIMATE", selectedElement.id) }
                            PillMiniButton(Icons.Default.Delete, "Del", tint = Color(0xFFFF8A80)) {
                                onQuickAction("DELETE", selectedElement.id)
                            }
                        }
                    }
                }
            }
        }
    }

    // Inline rich text dialog for Shape / TextBox
    editingTextElement?.let { targetShape ->
        AlertDialog(
            onDismissRequest = { editingTextElement = null },
            title = { Text("Edit Text") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editingTextDraft,
                        onValueChange = { editingTextDraft = it },
                        placeholder = { Text("Enter text (new lines create paragraphs)") },
                        minLines = 3,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pptx_inline_text_input")
                    )
                    TextButton(
                        onClick = {
                            onCommitShapeText(targetShape.id, editingTextDraft)
                            editingTextElement = null
                            onQuickAction("STYLE", targetShape.id)
                        },
                        modifier = Modifier.testTag("pptx_edit_text_open_style")
                    ) {
                        Icon(
                            Icons.Default.FormatColorText,
                            contentDescription = null,
                            tint = BurntOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text("Font, Color, Shadow, Stroke & Border", color = BurntOrange)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCommitShapeText(targetShape.id, editingTextDraft)
                        editingTextElement = null
                    },
                    modifier = Modifier.testTag("pptx_inline_text_save")
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTextElement = null }) { Text("Cancel") }
            }
        )
    }

    // Inline Table Cell Editor Dialog
    editingTableCell?.let { (tbl, rowIdx, colIdx) ->
        AlertDialog(
            onDismissRequest = { editingTableCell = null },
            title = { Text("Edit Cell (R${rowIdx + 1}, C${colIdx + 1})") },
            text = {
                OutlinedTextField(
                    value = editingTableCellDraft,
                    onValueChange = { editingTableCellDraft = it },
                    placeholder = { Text("Cell value") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCommitTableCellText(tbl.id, rowIdx, colIdx, editingTableCellDraft)
                        editingTableCell = null
                    }
                ) { Text("Update") }
            },
            dismissButton = {
                TextButton(onClick = { editingTableCell = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PillMiniButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = RoundedCornerShape(99.dp),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

private fun hitTestTopElement(
    elements: List<SlideVisualElement>,
    nx: Float,
    ny: Float
): SlideVisualElement? {
    for (i in elements.lastIndex downTo 0) {
        val el = elements[i]
        val cx = el.xFrac + el.wFrac / 2f
        val cy = el.yFrac + el.hFrac / 2f
        val rad = Math.toRadians((-el.rotationDeg).toDouble())
        val dx = nx - cx
        val dy = ny - cy
        val rx = (dx * cos(rad) - dy * sin(rad)).toFloat() + cx
        val ry = (dx * sin(rad) + dy * cos(rad)).toFloat() + cy
        val pad = 0.018f
        if (rx in (el.xFrac - pad)..(el.xFrac + el.wFrac + pad) &&
            ry in (el.yFrac - pad)..(el.yFrac + el.hFrac + pad)
        ) {
            return el
        }
    }
    return null
}

private fun hitTableCell(
    table: SlideVisualElement.TableElement,
    nx: Float,
    ny: Float
): Pair<Int, Int> {
    val rowCount = table.rows.size.coerceAtLeast(1)
    val colCount = table.rows.firstOrNull()?.size?.coerceAtLeast(1) ?: 1
    val relX = ((nx - table.xFrac) / table.wFrac.coerceAtLeast(0.01f)).coerceIn(0f, 0.999f)
    val relY = ((ny - table.yFrac) / table.hFrac.coerceAtLeast(0.01f)).coerceIn(0f, 0.999f)
    val c = (relX * colCount).toInt().coerceIn(0, colCount - 1)
    val r = (relY * rowCount).toInt().coerceIn(0, rowCount - 1)
    return r to c
}

private fun dist(a: Offset, b: Offset): Float {
    val dx = a.x - b.x
    val dy = a.y - b.y
    return kotlin.math.sqrt(dx * dx + dy * dy)
}
