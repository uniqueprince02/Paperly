package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.util.BrandConstants
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Rounded Karnataka flag icon (top yellow, bottom red) with a GPU-friendly gentle wave motion.
 */
@Composable
fun KarnatakaFlagBadge(
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    width: Dp = 22.dp
) {
    val height = width * 0.68f
    val wavePhase = if (reduceMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "karnatakaFlagWave")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "karnatakaPhase"
        )
        phase
    }

    val shape = RoundedCornerShape(3.dp)
    Canvas(
        modifier = modifier
            .size(width = width, height = height)
            .graphicsLayer {
                if (!reduceMotion) {
                    transformOrigin = TransformOrigin(0.1f, 0.5f)
                    rotationZ = sin(wavePhase) * 3.5f
                    rotationY = cos(wavePhase) * 10f
                    translationY = sin(wavePhase * 2f) * 1.1f
                }
            }
            .shadow(elevation = 3.dp, shape = shape, clip = false)
            .clip(shape)
            .border(0.6.dp, Color.Black.copy(alpha = 0.16f), shape)
            .semantics { contentDescription = "Karnataka flag" }
    ) {
        val w = size.width
        val h = size.height
        val halfH = h / 2f

        // Top yellow band
        drawRect(
            color = BrandConstants.KarnatakaYellow,
            topLeft = Offset.Zero,
            size = Size(w, halfH)
        )
        // Bottom red band
        drawRect(
            color = BrandConstants.KarnatakaRed,
            topLeft = Offset(0f, halfH),
            size = Size(w, h - halfH)
        )

        if (!reduceMotion) {
            val shimmerX = ((sin(wavePhase) + 1f) / 2f) * w
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    startX = shimmerX - w * 0.35f,
                    endX = shimmerX + w * 0.35f
                ),
                size = size
            )
        }
    }
}

/**
 * Rounded Indian tricolour flag with the 24-spoke Ashoka Chakra and a subtle waving animation.
 */
@Composable
fun IndiaFlagBadge(
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    width: Dp = 36.dp
) {
    val height = width * 0.67f
    val wavePhase = if (reduceMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "indiaFlagWave")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "indiaPhase"
        )
        phase
    }

    val shape = RoundedCornerShape(4.dp)
    Canvas(
        modifier = modifier
            .size(width = width, height = height)
            .graphicsLayer {
                if (!reduceMotion) {
                    transformOrigin = TransformOrigin(0.1f, 0.5f)
                    rotationZ = sin(wavePhase) * 2.8f
                    rotationY = cos(wavePhase) * 8f
                    translationY = sin(wavePhase * 1.5f) * 1.2f
                }
            }
            .shadow(elevation = 4.dp, shape = shape, clip = false)
            .clip(shape)
            .border(0.75.dp, Color.Black.copy(alpha = 0.14f), shape)
            .semantics { contentDescription = "Flag of India" }
    ) {
        val w = size.width
        val h = size.height
        val bandH = h / 3f

        // Saffron top band
        drawRect(
            color = BrandConstants.IndiaSaffron,
            topLeft = Offset.Zero,
            size = Size(w, bandH)
        )
        // White middle band
        drawRect(
            color = BrandConstants.IndiaWhite,
            topLeft = Offset(0f, bandH),
            size = Size(w, bandH)
        )
        // Green bottom band
        drawRect(
            color = BrandConstants.IndiaGreen,
            topLeft = Offset(0f, bandH * 2f),
            size = Size(w, h - bandH * 2f)
        )

        // Centered Ashoka Chakra
        val cx = w / 2f
        val cy = h / 2f
        val chakraRadius = bandH * 0.40f
        drawCircle(
            color = BrandConstants.AshokaNavy,
            radius = chakraRadius,
            center = Offset(cx, cy),
            style = Stroke(width = (chakraRadius * 0.14f).coerceAtLeast(1.1f))
        )
        drawCircle(
            color = BrandConstants.AshokaNavy,
            radius = (chakraRadius * 0.17f).coerceAtLeast(1.2f),
            center = Offset(cx, cy)
        )
        val spokeStroke = (chakraRadius * 0.08f).coerceAtLeast(0.7f)
        for (i in 0 until 24) {
            val angle = (i * (2.0 * PI / 24.0)).toFloat()
            val ex = cx + cos(angle) * chakraRadius * 0.92f
            val ey = cy + sin(angle) * chakraRadius * 0.92f
            drawLine(
                color = BrandConstants.AshokaNavy,
                start = Offset(cx, cy),
                end = Offset(ex, ey),
                strokeWidth = spokeStroke
            )
        }

        if (!reduceMotion) {
            val shimmerX = ((sin(wavePhase) + 1f) / 2f) * w
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.24f),
                        Color.Transparent
                    ),
                    startX = shimmerX - w * 0.35f,
                    endX = shimmerX + w * 0.35f
                ),
                size = size
            )
        }
    }
}
