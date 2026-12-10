package com.example.ui.screens.pptx

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.model.PptxSlide
import com.example.model.SlideTransitionType
import com.example.model.SlideVisualElement
import com.example.service.PptxPresentationTemplates
import com.example.service.SlideBitmapRenderer
import com.example.ui.theme.BurntOrange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class SlideshowOverlayTool {
    NONE, LASER, PEN, HIGHLIGHTER, ERASER
}

@Composable
fun PptxPresentationModeDialog(
    slides: List<PptxSlide>,
    initialIndex: Int,
    onCloseWithInk: (endedSlideId: String, inkBySlideId: Map<String, List<SlideVisualElement.ShapeElement>>) -> Unit,
    onCloseWithoutSavingInk: (endedSlideId: String) -> Unit
) {
    // Filter out hidden slides unless specifically started on that hidden slide
    val visibleSlides = remember(slides, initialIndex) {
        val visible = slides.filterIndexed { idx, s -> !s.isHidden || idx == initialIndex }
        visible.ifEmpty { slides }
    }
    val initialVisibleIdx = remember(visibleSlides, slides, initialIndex) {
        val targetId = slides.getOrNull(initialIndex)?.id
        visibleSlides.indexOfFirst { it.id == targetId }.coerceAtLeast(0)
    }

    var currentIdx by remember { mutableIntStateOf(initialVisibleIdx) }
    var forwardDirection by remember { mutableStateOf(true) }
    var showHud by remember { mutableStateOf(true) }
    var showPresenterView by remember { mutableStateOf(false) }
    var presenterNotesSizeSp by remember { mutableFloatStateOf(14f) }
    var activeTool by remember { mutableStateOf(SlideshowOverlayTool.NONE) }
    var laserPointNorm by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var showKeepInkDialog by remember { mutableStateOf(false) }

    // Live animation reveal index per slide
    val activeSlide = visibleSlides.getOrNull(currentIdx) ?: return
    val animatedElements = remember(activeSlide) {
        activeSlide.elements.filter { it.animations.isNotEmpty() }
            .sortedBy { it.animations.firstOrNull()?.orderIndex ?: 0 }
    }
    var revealStep by remember(activeSlide.id) { mutableIntStateOf(0) }
    val hiddenAnimatedIds = remember(activeSlide.id, revealStep) {
        if (animatedElements.isEmpty()) emptySet()
        else animatedElements.drop(revealStep).map { it.id }.toSet()
    }

    // Ink strokes created live during this presentation, keyed by slide.id
    val liveInkBySlide = remember { mutableStateMapOf<String, List<SlideVisualElement.ShapeElement>>() }
    val activeStrokePts = remember { mutableStateListOf<Pair<Float, Float>>() }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            elapsedSec++
        }
    }

    val totalLiveInkCount = liveInkBySlide.values.sumOf { it.size }
    val requestExit: () -> Unit = {
        if (totalLiveInkCount > 0) {
            showKeepInkDialog = true
        } else {
            onCloseWithoutSavingInk(activeSlide.id)
        }
    }

    val stepNext: () -> Unit = {
        if (revealStep < animatedElements.size) {
            revealStep++
        } else if (currentIdx < visibleSlides.lastIndex) {
            forwardDirection = true
            currentIdx++
        }
    }

    val stepPrev: () -> Unit = {
        if (revealStep > 0) {
            revealStep--
        } else if (currentIdx > 0) {
            forwardDirection = false
            currentIdx--
        }
    }

    Dialog(
        onDismissRequest = requestExit,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                val controller = WindowInsetsControllerCompat(window, view)
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            onDispose {
                val win = (view.parent as? DialogWindowProvider)?.window
                if (win != null) {
                    WindowInsetsControllerCompat(win, view).show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }

        BackHandler {
            when {
                showKeepInkDialog -> showKeepInkDialog = false
                showPresenterView -> showPresenterView = false
                activeTool != SlideshowOverlayTool.NONE -> activeTool = SlideshowOverlayTool.NONE
                else -> requestExit()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0B0D))
                .focusable()
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.DirectionRight, Key.Spacebar, Key.PageDown -> { stepNext(); true }
                        Key.DirectionLeft, Key.PageUp -> { stepPrev(); true }
                        Key.Escape -> { requestExit(); true }
                        else -> false
                    }
                }
                .testTag("pptx_fullscreen_stage")
        ) {
            val slideTransition = activeSlide.transition
            val durMs = (slideTransition.durationSec * 1000f).roundToInt().coerceIn(220, 1200)

            AnimatedContent(
                targetState = activeSlide,
                transitionSpec = {
                    val dirSign = if (forwardDirection) 1 else -1
                    when (targetState.transition.type) {
                        SlideTransitionType.NONE, SlideTransitionType.CUT -> fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        SlideTransitionType.PUSH, SlideTransitionType.COVER -> {
                            slideInHorizontally(tween(durMs)) { dirSign * it } togetherWith
                                slideOutHorizontally(tween(durMs)) { -dirSign * it }
                        }
                        SlideTransitionType.WIPE, SlideTransitionType.REVEAL -> {
                            slideInVertically(tween(durMs)) { dirSign * it / 2 } + fadeIn(tween(durMs)) togetherWith
                                slideOutVertically(tween(durMs)) { -dirSign * it / 2 } + fadeOut(tween(durMs))
                        }
                        SlideTransitionType.ZOOM, SlideTransitionType.SPLIT -> {
                            scaleIn(initialScale = 0.86f, animationSpec = tween(durMs)) + fadeIn(tween(durMs)) togetherWith
                                scaleOut(targetScale = 1.08f, animationSpec = tween(durMs)) + fadeOut(tween(durMs))
                        }
                        SlideTransitionType.FADE -> fadeIn(tween(durMs)) togetherWith fadeOut(tween(durMs))
                    }
                },
                label = "slideTransition",
                modifier = Modifier.fillMaxSize()
            ) { slideToRender ->
                val ratio = (slideToRender.slideWidthPt / slideToRender.slideHeightPt.coerceAtLeast(1f))
                    .coerceIn(0.4f, 3.0f)
                val extraInk = liveInkBySlide[slideToRender.id].orEmpty()
                val effectiveSlide = remember(slideToRender, extraInk) {
                    if (extraInk.isEmpty()) slideToRender
                    else slideToRender.copy(elements = slideToRender.elements + extraInk)
                }

                val renderedBmp by produceState<Bitmap?>(initialValue = null, effectiveSlide, hiddenAnimatedIds) {
                    value = withContext(Dispatchers.Default) {
                        val outW = 1440
                        val outH = SlideBitmapRenderer.targetHeightForWidth(effectiveSlide, outW)
                        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                        val c = android.graphics.Canvas(bmp)
                        SlideBitmapRenderer.drawSlideToCanvas(
                            slide = effectiveSlide,
                            canvas = c,
                            outW = outW.toFloat(),
                            outH = outH.toFloat(),
                            hiddenElementIds = if (slideToRender.id == activeSlide.id) hiddenAnimatedIds else emptySet()
                        )
                        bmp
                    }
                }

                var slideW by remember { mutableFloatStateOf(1f) }
                var slideH by remember { mutableFloatStateOf(1f) }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(ratio)
                            .onSizeChanged {
                                slideW = it.width.toFloat().coerceAtLeast(1f)
                                slideH = it.height.toFloat().coerceAtLeast(1f)
                            }
                            .then(
                                when (activeTool) {
                                    SlideshowOverlayTool.LASER -> Modifier.pointerInput(slideToRender.id) {
                                        detectDragGestures(
                                            onDragStart = { p ->
                                                laserPointNorm = (p.x / slideW).coerceIn(0f, 1f) to (p.y / slideH).coerceIn(0f, 1f)
                                            },
                                            onDrag = { ch, _ ->
                                                ch.consume()
                                                laserPointNorm = (ch.position.x / slideW).coerceIn(0f, 1f) to (ch.position.y / slideH).coerceIn(0f, 1f)
                                            },
                                            onDragEnd = { laserPointNorm = null },
                                            onDragCancel = { laserPointNorm = null }
                                        )
                                    }

                                    SlideshowOverlayTool.PEN, SlideshowOverlayTool.HIGHLIGHTER, SlideshowOverlayTool.ERASER ->
                                        Modifier.pointerInput(slideToRender.id, activeTool) {
                                            detectDragGestures(
                                                onDragStart = { start ->
                                                    val nx = (start.x / slideW).coerceIn(0f, 1f)
                                                    val ny = (start.y / slideH).coerceIn(0f, 1f)
                                                    if (activeTool == SlideshowOverlayTool.ERASER) {
                                                        val cur = liveInkBySlide[slideToRender.id].orEmpty()
                                                        val filtered = cur.filterNot { ink ->
                                                            nx in (ink.xFrac - 0.03f)..(ink.xFrac + ink.wFrac + 0.03f) &&
                                                                ny in (ink.yFrac - 0.03f)..(ink.yFrac + ink.hFrac + 0.03f)
                                                        }
                                                        liveInkBySlide[slideToRender.id] = filtered
                                                    } else {
                                                        activeStrokePts.clear()
                                                        activeStrokePts.add(nx to ny)
                                                    }
                                                },
                                                onDrag = { ch, _ ->
                                                    ch.consume()
                                                    val nx = (ch.position.x / slideW).coerceIn(0f, 1f)
                                                    val ny = (ch.position.y / slideH).coerceIn(0f, 1f)
                                                    if (activeTool == SlideshowOverlayTool.ERASER) {
                                                        val cur = liveInkBySlide[slideToRender.id].orEmpty()
                                                        val filtered = cur.filterNot { ink ->
                                                            nx in (ink.xFrac - 0.03f)..(ink.xFrac + ink.wFrac + 0.03f) &&
                                                                ny in (ink.yFrac - 0.03f)..(ink.yFrac + ink.hFrac + 0.03f)
                                                        }
                                                        liveInkBySlide[slideToRender.id] = filtered
                                                    } else {
                                                        activeStrokePts.add(nx to ny)
                                                    }
                                                },
                                                onDragEnd = {
                                                    if (activeTool != SlideshowOverlayTool.ERASER && activeStrokePts.isNotEmpty()) {
                                                        val isHighlighter = activeTool == SlideshowOverlayTool.HIGHLIGHTER
                                                        PptxPresentationTemplates.pointsToInkShapeElement(
                                                            pointsNorm = activeStrokePts.toList(),
                                                            colorArgb = if (isHighlighter) 0xFFFFFF00.toInt() else 0xFFFF3B30.toInt(),
                                                            strokeWidthPt = if (isHighlighter) 14f else 4f,
                                                            opacity = if (isHighlighter) 0.42f else 1f
                                                        )?.let { stroke ->
                                                            val cur = liveInkBySlide[slideToRender.id].orEmpty()
                                                            liveInkBySlide[slideToRender.id] = cur + stroke
                                                        }
                                                    }
                                                    activeStrokePts.clear()
                                                },
                                                onDragCancel = { activeStrokePts.clear() }
                                            )
                                        }

                                    SlideshowOverlayTool.NONE -> Modifier
                                        .pointerInput(slideToRender.id, currentIdx, revealStep) {
                                            var dragTotal = 0f
                                            detectHorizontalDragGestures(
                                                onDragStart = { dragTotal = 0f },
                                                onHorizontalDrag = { _, dragAmount -> dragTotal += dragAmount },
                                                onDragEnd = {
                                                    if (dragTotal < -90f) stepNext()
                                                    else if (dragTotal > 90f) stepPrev()
                                                }
                                            )
                                        }
                                        .pointerInput(slideToRender.id, currentIdx, revealStep) {
                                            detectTapGestures(
                                                onTap = { pos ->
                                                    when {
                                                        pos.x < slideW * 0.25f -> stepPrev()
                                                        pos.x > slideW * 0.75f -> stepNext()
                                                        else -> showHud = !showHud
                                                    }
                                                }
                                            )
                                        }
                                }
                            )
                    ) {
                        val bmp = renderedBmp
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Slide ${currentIdx + 1}",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Live Ink & Laser Pointer Canvas
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            if (activeStrokePts.size >= 2) {
                                val path = Path()
                                activeStrokePts.forEachIndexed { idx, (nx, ny) ->
                                    val px = nx * size.width
                                    val py = ny * size.height
                                    if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                }
                                val isHighlighter = activeTool == SlideshowOverlayTool.HIGHLIGHTER
                                drawPath(
                                    path = path,
                                    color = if (isHighlighter) Color.Yellow.copy(alpha = 0.45f) else Color(0xFFFF3B30),
                                    style = Stroke(
                                        width = if (isHighlighter) 26f else 8f,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                            laserPointNorm?.let { (lx, ly) ->
                                val pt = Offset(lx * size.width, ly * size.height)
                                drawCircle(color = Color.Red.copy(alpha = 0.28f), radius = 30f, center = pt)
                                drawCircle(color = Color.Red, radius = 12f, center = pt)
                                drawCircle(color = Color.White, radius = 4f, center = pt)
                            }
                        }
                    }
                }
            }

            // Top HUD
            AnimatedVisibility(
                visible = showHud,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Surface(color = Color.Black.copy(alpha = 0.72f), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = requestExit,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pptx_exit_fullscreen_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "End Slide Show", tint = Color.White)
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            val min = elapsedSec / 60
                            val sec = elapsedSec % 60
                            Text(
                                text = "Slide ${currentIdx + 1}/${visibleSlides.size} • ${"%02d:%02d".format(min, sec)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = activeSlide.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Laser, Pen, Highlighter, Eraser, Presenter View toggles
                        IconButton(
                            onClick = {
                                activeTool = if (activeTool == SlideshowOverlayTool.LASER) SlideshowOverlayTool.NONE else SlideshowOverlayTool.LASER
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.FiberManualRecord,
                                contentDescription = "Laser pointer",
                                tint = if (activeTool == SlideshowOverlayTool.LASER) Color.Red else Color.White
                            )
                        }
                        IconButton(
                            onClick = {
                                activeTool = if (activeTool == SlideshowOverlayTool.PEN) SlideshowOverlayTool.NONE else SlideshowOverlayTool.PEN
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.Brush,
                                contentDescription = "Live Pen",
                                tint = if (activeTool == SlideshowOverlayTool.PEN) BurntOrange else Color.White
                            )
                        }
                        IconButton(
                            onClick = {
                                activeTool = if (activeTool == SlideshowOverlayTool.HIGHLIGHTER) SlideshowOverlayTool.NONE else SlideshowOverlayTool.HIGHLIGHTER
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.Highlight,
                                contentDescription = "Highlighter",
                                tint = if (activeTool == SlideshowOverlayTool.HIGHLIGHTER) Color.Yellow else Color.White
                            )
                        }
                        IconButton(
                            onClick = { showPresenterView = !showPresenterView },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Notes,
                                contentDescription = "Presenter Notes & Next Slide",
                                tint = if (showPresenterView) BurntOrange else Color.White
                            )
                        }
                    }
                }
            }

            // Presenter View Panel (Timer + Notes with +/- size + Next Slide Preview)
            AnimatedVisibility(
                visible = showPresenterView,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 12.dp, bottom = 78.dp)
            ) {
                val nextSlide = visibleSlides.getOrNull(currentIdx + 1)
                val nextBmp by produceState<Bitmap?>(initialValue = null, nextSlide) {
                    value = nextSlide?.let {
                        withContext(Dispatchers.Default) { SlideBitmapRenderer.render(it, width = 320) }
                    }
                }
                Surface(
                    color = Color(0xEE181A1E),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Presenter Notes", style = MaterialTheme.typography.labelLarge, color = BurntOrange, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { presenterNotesSizeSp = (presenterNotesSizeSp - 2f).coerceAtLeast(11f) }) {
                                        Text("A-", color = Color.White)
                                    }
                                    TextButton(onClick = { presenterNotesSizeSp = (presenterNotesSizeSp + 2f).coerceAtMost(24f) }) {
                                        Text("A+", color = Color.White)
                                    }
                                }
                            }
                            SelectionContainer {
                                Text(
                                    text = activeSlide.notes.ifBlank {
                                        activeSlide.bodyLines.joinToString("\n• ", prefix = "• ")
                                            .takeIf { it.length > 2 }
                                            ?: "No speaker notes for this slide."
                                    },
                                    fontSize = presenterNotesSizeSp.sp,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }

                        if (nextSlide != null) {
                            Column(
                                modifier = Modifier.width(120.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("Next Slide", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                nextBmp?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Next slide",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Navigation HUD
            AnimatedVisibility(
                visible = showHud,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Surface(color = Color.Black.copy(alpha = 0.72f), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = stepPrev,
                            enabled = currentIdx > 0 || revealStep > 0,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous slide", tint = Color.White)
                        }

                        LinearProgressIndicator(
                            progress = { (currentIdx + 1).toFloat() / visibleSlides.size.coerceAtLeast(1) },
                            color = BurntOrange,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )

                        IconButton(
                            onClick = stepNext,
                            enabled = currentIdx < visibleSlides.lastIndex || revealStep < animatedElements.size,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next slide", tint = Color.White)
                        }
                    }
                }
            }
        }

        if (showKeepInkDialog) {
            AlertDialog(
                onDismissRequest = { showKeepInkDialog = false },
                title = { Text("Keep Ink Annotations?") },
                text = { Text("You drew $totalLiveInkCount live ink stroke(s) during your presentation. Save them onto the slides?") },
                confirmButton = {
                    Button(
                        onClick = {
                            showKeepInkDialog = false
                            onCloseWithInk(activeSlide.id, liveInkBySlide.toMap())
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BurntOrange)
                    ) { Text("Keep Ink") }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showKeepInkDialog = false
                            onCloseWithoutSavingInk(activeSlide.id)
                        }
                    ) { Text("Discard") }
                }
            )
        }
    }
}
