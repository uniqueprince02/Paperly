package com.example.ui.components

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.ThemeMode
import kotlin.math.cos
import kotlin.math.sin

object GlassHeaderMetrics {
    const val PHONE_TOP_GAP_DP = 4f
    const val TABLET_TOP_GAP_DP = 8f
    const val LANDSCAPE_COMPACT_TOP_GAP_DP = 2f
    const val HEADER_VERTICAL_PADDING_DP = 6f
    const val HEADER_HORIZONTAL_PADDING_DP = 20f
    const val FADE_EDGE_HEIGHT_DP = 22f
    const val BACKDROP_BLUR_RADIUS_DP = 28f
    const val SCROLL_HAIRLINE_THRESHOLD_DP = 4f
    const val HAIRLINE_MAX_ALPHA = 0.12f

    fun compactTopGapDpValue(isTablet: Boolean, isLandscapeCompact: Boolean): Float = when {
        isTablet -> TABLET_TOP_GAP_DP
        isLandscapeCompact -> LANDSCAPE_COMPACT_TOP_GAP_DP
        else -> PHONE_TOP_GAP_DP
    }

    fun compactTopGapDp(isTablet: Boolean, isLandscapeCompact: Boolean): Dp =
        compactTopGapDpValue(isTablet, isLandscapeCompact).dp

    fun shouldEnableBackdropBlur(
        apiLevel: Int,
        reduceTransparency: Boolean,
        isPowerSaveMode: Boolean
    ): Boolean = apiLevel >= Build.VERSION_CODES.S && !reduceTransparency && !isPowerSaveMode

    fun hairlineTargetAlpha(scrollOffsetPx: Float, thresholdPx: Float): Float =
        if (scrollOffsetPx > thresholdPx) HAIRLINE_MAX_ALPHA else 0f
}

enum class GlassFadeEdgeDirection {
    BOTTOM,
    TOP
}

@Immutable
data class GlassAccessibilityPrefs(
    val reduceMotion: Boolean,
    val reduceTransparency: Boolean,
    val isPowerSaveMode: Boolean = false
) {
    val disableBackdropBlur: Boolean
        get() = !GlassHeaderMetrics.shouldEnableBackdropBlur(
            apiLevel = Build.VERSION.SDK_INT,
            reduceTransparency = reduceTransparency,
            isPowerSaveMode = isPowerSaveMode
        )
}

private fun readAccessibilityFlags(context: Context): GlassAccessibilityPrefs {
    val animScale = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    }.getOrDefault(1f)
    val animatorsEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        ValueAnimator.areAnimatorsEnabled()
    } else {
        true
    }
    val reduceMotion = !animatorsEnabled || animScale == 0f

    val a11yManager = context.getSystemService(AccessibilityManager::class.java)
    val highTextContrast = runCatching {
        Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1
    }.getOrDefault(false)
    val reduceTransparency = highTextContrast ||
        (a11yManager?.isTouchExplorationEnabled == true && highTextContrast)

    val powerManager = context.getSystemService(PowerManager::class.java)
    val isPowerSaveMode = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)

    return GlassAccessibilityPrefs(
        reduceMotion = reduceMotion,
        reduceTransparency = reduceTransparency,
        isPowerSaveMode = isPowerSaveMode
    )
}

@Composable
fun rememberGlassAccessibilityPrefs(): GlassAccessibilityPrefs {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var prefs by remember(context) { mutableStateOf(readAccessibilityFlags(context)) }

    DisposableEffect(context, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                prefs = readAccessibilityFlags(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val powerReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                    prefs = readAccessibilityFlags(context)
                }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                powerReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { context.unregisterReceiver(powerReceiver) }
        }
    }

    return prefs
}

@RequiresApi(Build.VERSION_CODES.S)
private fun createPlatformBlurEffect(radiusPx: Float): RenderEffect {
    return AndroidRenderEffect
        .createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
        .asComposeRenderEffect()
}

/**
 * Renders the translucent gradient glass surface behind a pinned header or bottom bar.
 * On Android 12+ (when Reduce Transparency & Power Saving are off), blurs the sibling
 * [backdropLayer] behind the bar (~28dp radius) and fades both blur and glass tint to 0%
 * alpha over [fadeHeight] with zero hard divider cut.
 */
@Composable
fun GradientGlassOverlayBackdrop(
    isDark: Boolean,
    a11y: GlassAccessibilityPrefs,
    backdropLayer: GraphicsLayer?,
    fadeDirection: GlassFadeEdgeDirection,
    modifier: Modifier = Modifier,
    fadeHeight: Dp = GlassHeaderMetrics.FADE_EDGE_HEIGHT_DP.dp,
    blurRadius: Dp = GlassHeaderMetrics.BACKDROP_BLUR_RADIUS_DP.dp,
    backdropOffsetYPx: Float = 0f,
    showHairline: Boolean = false
) {
    val density = LocalDensity.current
    val blurRadiusPx = with(density) { blurRadius.toPx() }
    val fadeHeightPx = with(density) { fadeHeight.toPx() }
    val hairlineStrokePx = with(density) { 1.dp.toPx() }

    val canUseBackdropBlur = !a11y.disableBackdropBlur &&
        backdropLayer != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        blurRadiusPx > 0.5f

    val glassTint = when {
        canUseBackdropBlur && isDark -> {
            lerp(MaterialTheme.colorScheme.surfaceContainerLowest, Color(0xFF0D1422), 0.45f)
                .copy(alpha = 0.60f)
        }
        canUseBackdropBlur && !isDark -> {
            lerp(MaterialTheme.colorScheme.surface, Color(0xFFFDFCF9), 0.55f)
                .copy(alpha = 0.66f)
        }
        a11y.reduceTransparency -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
        isDark -> {
            lerp(MaterialTheme.colorScheme.surfaceContainerLowest, Color(0xFF0D1422), 0.45f)
                .copy(alpha = 0.88f)
        }
        else -> {
            lerp(MaterialTheme.colorScheme.surface, Color(0xFFFDFCF9), 0.55f)
                .copy(alpha = 0.88f)
        }
    }

    val hairlineAlpha by animateFloatAsState(
        targetValue = if (showHairline) GlassHeaderMetrics.HAIRLINE_MAX_ALPHA else 0f,
        animationSpec = if (a11y.reduceMotion) tween(0) else tween(180),
        label = "glassEdgeHairlineAlpha"
    )
    val hairlineBaseColor = if (isDark) Color.White else Color(0xFF14181F)

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val h = size.height.coerceAtLeast(1f)
                    val fadePx = fadeHeightPx.coerceIn(1f, h * 0.65f)
                    val maskBrush = when (fadeDirection) {
                        GlassFadeEdgeDirection.BOTTOM -> {
                            val solidStop = ((h - fadePx) / h).coerceIn(0f, 1f)
                            val midStop = (solidStop + (1f - solidStop) * 0.48f).coerceIn(0f, 1f)
                            Brush.verticalGradient(
                                0f to Color.Black,
                                solidStop to Color.Black,
                                midStop to Color.Black.copy(alpha = 0.42f),
                                1f to Color.Transparent
                            )
                        }
                        GlassFadeEdgeDirection.TOP -> {
                            val fadeEndStop = (fadePx / h).coerceIn(0f, 1f)
                            val midStop = (fadeEndStop * 0.52f).coerceIn(0f, 1f)
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                midStop to Color.Black.copy(alpha = 0.42f),
                                fadeEndStop to Color.Black,
                                1f to Color.Black
                            )
                        }
                    }
                    drawRect(brush = maskBrush, blendMode = BlendMode.DstIn)
                }
        ) {
            if (canUseBackdropBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .graphicsLayer {
                            renderEffect = createPlatformBlurEffect(blurRadiusPx)
                        }
                ) {
                    clipRect {
                        translate(left = 0f, top = -backdropOffsetYPx) {
                            drawLayer(backdropLayer)
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(glassTint)
            )
        }

        if (hairlineAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val h = size.height
                        val fadePx = fadeHeightPx.coerceIn(0f, h * 0.65f)
                        val lineY = when (fadeDirection) {
                            GlassFadeEdgeDirection.BOTTOM -> (h - fadePx).coerceIn(0f, h)
                            GlassFadeEdgeDirection.TOP -> fadePx.coerceIn(0f, h)
                        }
                        drawLine(
                            color = hairlineBaseColor.copy(alpha = hairlineAlpha),
                            start = Offset(0f, lineY),
                            end = Offset(size.width, lineY),
                            strokeWidth = hairlineStrokePx
                        )
                    }
            )
        }
    }
}

@Composable
fun isPaperlyDarkTheme(themeMode: ThemeMode): Boolean {
    return when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
}

/**
 * Soft layered liquid glass backdrop with slowly drifting warm gradient blobs.
 * Limits large blurs to 3 smooth radial gradient orbs for 60fps performance on mid-range phones.
 */
@Composable
fun LiquidGlassBackground(
    isDark: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    subtle: Boolean = false,
    content: @Composable () -> Unit
) {
    val phase = if (reduceMotion) {
        0.25f
    } else {
        val transition = rememberInfiniteTransition(label = "liquidGlassBlobs")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 22000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "blobPhase"
        )
        animated
    }

    val intensity = if (subtle) 0.55f else 1f
    val baseColor = MaterialTheme.colorScheme.background
    val blob1Color = MaterialTheme.colorScheme.primary.copy(alpha = (if (isDark) 0.28f else 0.20f) * intensity)
    val blob2Color = MaterialTheme.colorScheme.tertiary.copy(alpha = (if (isDark) 0.26f else 0.22f) * intensity)
    val blob3Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = (if (isDark) 0.26f else 0.62f) * intensity)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDim = minOf(w, h)

            // Blob 1: Burnt Orange (top-right drifting)
            val c1 = Offset(
                x = w * 0.78f + cos(phase) * w * 0.08f,
                y = h * 0.16f + sin(phase) * h * 0.05f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(blob1Color, blob1Color.copy(alpha = 0.06f), Color.Transparent),
                    center = c1,
                    radius = minDim * 0.72f
                ),
                center = c1,
                radius = minDim * 0.72f
            )

            // Blob 2: Peach / Plum (mid-left drifting)
            val c2 = Offset(
                x = w * 0.18f + sin(phase * 0.8f) * w * 0.07f,
                y = h * 0.52f + cos(phase * 0.8f) * h * 0.06f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(blob2Color, blob2Color.copy(alpha = 0.08f), Color.Transparent),
                    center = c2,
                    radius = minDim * 0.82f
                ),
                center = c2,
                radius = minDim * 0.82f
            )

            // Blob 3: Soft Cream / Warm Ember (bottom-right drifting)
            val c3 = Offset(
                x = w * 0.70f - cos(phase * 0.6f) * w * 0.07f,
                y = h * 0.84f - sin(phase * 0.6f) * h * 0.05f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(blob3Color, blob3Color.copy(alpha = 0.06f), Color.Transparent),
                    center = c3,
                    radius = minDim * 0.78f
                ),
                center = c3,
                radius = minDim * 0.78f
            )
        }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}

@Composable
fun GlassCard(
    isDark: Boolean,
    reduceTransparency: Boolean,
    modifier: Modifier = Modifier,
    tintColor: Color? = null,
    cornerRadius: Dp = 24.dp,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseFill = when {
        reduceTransparency && isDark -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)
        reduceTransparency && !isDark -> MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
        isDark -> Color.White.copy(alpha = 0.08f)
        else -> Color.White.copy(alpha = 0.52f)
    }
    val borderBrush = if (isDark) {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.88f), Color.White.copy(alpha = 0.26f))
        )
    }
    val topGloss = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.78f)
    val shadowColor = if (isDark) Color.Black.copy(alpha = 0.40f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 8.dp else 10.dp,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor
            )
            .clip(shape)
            .background(baseFill)
            .then(if (tintColor != null) Modifier.background(tintColor) else Modifier)
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .drawWithContent {
                drawContent()
                // Subtle inner top glossy highlight edge
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0f to topGloss,
                        0.08f to Color.Transparent
                    ),
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
            .padding(contentPadding)
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable
fun Modifier.liquidGlassSurface(
    isDark: Boolean,
    reduceTransparency: Boolean,
    cornerRadius: Dp = 20.dp,
    tintColor: Color? = null,
    elevation: Dp = 6.dp
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    val baseFill = when {
        reduceTransparency && isDark -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f)
        reduceTransparency && !isDark -> MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
        isDark -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f)
        else -> Color.White.copy(alpha = 0.62f)
    }
    val borderBrush = if (isDark) {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.88f), Color.White.copy(alpha = 0.28f))
        )
    }
    val shadowColor = if (isDark) Color.Black.copy(alpha = 0.34f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = shadowColor,
            spotColor = shadowColor
        )
        .clip(shape)
        .background(baseFill)
        .then(if (tintColor != null) Modifier.background(tintColor) else Modifier)
        .border(width = 1.dp, brush = borderBrush, shape = shape)
}

@Composable
fun glassBarContainerColor(isDark: Boolean, reduceTransparency: Boolean): Color {
    return when {
        reduceTransparency -> MaterialTheme.colorScheme.surfaceContainer
        isDark -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.86f)
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
    }
}

@Composable
fun glassBarHairlineColor(isDark: Boolean): Color {
    return if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.82f)
}

@Composable
fun GlassFloatingPill(
    text: String,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(99.dp)
    val bg = when {
        reduceTransparency -> MaterialTheme.colorScheme.surfaceContainerHigh
        isDark -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f)
        else -> Color.White.copy(alpha = 0.84f)
    }
    val border = if (isDark) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    Surface(
        color = bg,
        shape = pillShape,
        border = BorderStroke(1.dp, border),
        shadowElevation = 6.dp,
        modifier = modifier
            .clip(pillShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun GlassChip(
    label: String,
    selected: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (!reduceMotion && pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "chipScale"
    )
    val accent = MaterialTheme.colorScheme.primary
    val targetBg = when {
        selected && reduceTransparency -> MaterialTheme.colorScheme.primaryContainer
        selected -> accent.copy(alpha = if (isDark) 0.26f else 0.16f)
        reduceTransparency -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.42f)
    }
    val bgColor by animateColorAsState(
        targetValue = targetBg,
        animationSpec = if (reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "chipBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> accent.copy(alpha = if (isDark) 0.75f else 0.65f)
            isDark -> Color.White.copy(alpha = 0.14f)
            else -> Color.White.copy(alpha = 0.72f)
        },
        animationSpec = if (reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "chipBorder"
    )
    val textColor = when {
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val pillShape = RoundedCornerShape(99.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (selected) 4.dp else 0.dp,
                shape = pillShape,
                ambientColor = accent.copy(alpha = 0.25f),
                spotColor = accent.copy(alpha = 0.25f)
            )
            .clip(pillShape)
            .background(bgColor)
            .border(
                BorderStroke(width = if (selected) 1.3.dp else 1.dp, color = borderColor),
                shape = pillShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
fun GlassRow(
    title: String,
    subtitle: String,
    accessibilityLabel: String,
    isDark: Boolean,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit,
    leadingContent: @Composable () -> Unit,
    trailingAction: (@Composable RowScope.() -> Unit)? = null,
    trailingChevron: @Composable () -> Unit,
    highlightTint: Color? = null,
    highlightBorder: Color? = null,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (!reduceMotion && pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "rowScale"
    )
    val rowShape = RoundedCornerShape(18.dp)
    val baseBg = when {
        highlightTint != null -> highlightTint
        reduceTransparency && isDark -> Color(0xFF2B2420)
        reduceTransparency && !isDark -> Color(0xFFFAF3EC)
        isDark -> Color.White.copy(alpha = 0.06f)
        else -> Color.White.copy(alpha = 0.44f)
    }
    val border = highlightBorder ?: if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.74f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(rowShape)
            .background(baseBg)
            .border(1.dp, border, rowShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = accessibilityLabel }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        leadingContent()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingAction != null) {
            Row(verticalAlignment = Alignment.CenterVertically, content = trailingAction)
        }
        trailingChevron()
    }
}

/** Clean inline vector icons (no external image requests) for Support section */
@Composable
fun SupportMailIcon(tint: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.1f, h * 0.2f),
            size = androidx.compose.ui.geometry.Size(w * 0.8f, h * 0.6f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = stroke
        )
        val flap = Path().apply {
            moveTo(w * 0.14f, h * 0.26f)
            lineTo(w * 0.50f, h * 0.54f)
            lineTo(w * 0.86f, h * 0.26f)
        }
        drawPath(flap, color = tint, style = stroke)
    }
}

@Composable
fun SupportInstagramIcon(tint: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.14f, h * 0.14f),
            size = androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.72f),
            cornerRadius = CornerRadius(w * 0.22f, w * 0.22f),
            style = stroke
        )
        drawCircle(
            color = tint,
            radius = w * 0.17f,
            center = Offset(w * 0.5f, h * 0.5f),
            style = stroke
        )
        drawCircle(
            color = tint,
            radius = w * 0.055f,
            center = Offset(w * 0.70f, h * 0.30f)
        )
    }
}

@Composable
fun SupportCoffeeIcon(tint: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Cup body
        val cup = Path().apply {
            moveTo(w * 0.18f, h * 0.38f)
            lineTo(w * 0.70f, h * 0.38f)
            lineTo(w * 0.64f, h * 0.76f)
            quadraticTo(w * 0.62f, h * 0.84f, w * 0.54f, h * 0.84f)
            lineTo(w * 0.34f, h * 0.84f)
            quadraticTo(w * 0.26f, h * 0.84f, w * 0.24f, h * 0.76f)
            close()
        }
        drawPath(cup, color = tint, style = stroke)
        // Cup handle
        val handle = Path().apply {
            moveTo(w * 0.70f, h * 0.44f)
            cubicTo(w * 0.86f, h * 0.44f, w * 0.86f, h * 0.66f, w * 0.67f, h * 0.66f)
        }
        drawPath(handle, color = tint, style = stroke)
        // Steam wisps
        drawLine(tint, Offset(w * 0.34f, h * 0.27f), Offset(w * 0.37f, h * 0.16f), strokeWidth = w * 0.075f, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.52f, h * 0.27f), Offset(w * 0.55f, h * 0.16f), strokeWidth = w * 0.075f, cap = StrokeCap.Round)
    }
}
