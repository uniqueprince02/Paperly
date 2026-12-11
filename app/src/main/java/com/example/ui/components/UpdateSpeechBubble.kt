package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class UpdateBubblePlacement(
    val bubbleLeftPx: Float,
    val bubbleTopPx: Float,
    val tailCenterXInBubblePx: Float,
    val pointsUp: Boolean = false
)

/**
 * Pure-Kotlin placement calculator for the "New update" speech bubble.
 * Anchors the tail over the Settings gear center while clamping
 * the pill horizontally inside screen edges and vertically below the safe top inset.
 * When [allowBelowFallback] is true and top headroom above [gearIconVisualTopPx] is smaller than
 * [bubbleHeightPx], flips below [gearIconVisualBottomPx] with an upward tail so it never overlaps
 * the status bar or the Settings gear.
 */
object UpdateBubbleLayoutCalculator {

    fun computePlacement(
        containerWidthPx: Float,
        gearCenterXPx: Float,
        gearIconVisualTopPx: Float,
        bubbleWidthPx: Float,
        bubbleHeightPx: Float,
        edgeMarginPx: Float,
        safeTopMarginPx: Float,
        gapAboveIconPx: Float,
        cornerRadiusPx: Float,
        tailWidthPx: Float,
        gearIconVisualBottomPx: Float? = null,
        allowBelowFallback: Boolean = false
    ): UpdateBubblePlacement {
        val safeBubbleW = bubbleWidthPx.coerceAtLeast(1f)
        val idealLeft = gearCenterXPx - (safeBubbleW / 2f)
        val maxLeft = (containerWidthPx - safeBubbleW - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val bubbleLeft = idealLeft.coerceIn(edgeMarginPx, maxLeft)

        val desiredBottomY = gearIconVisualTopPx - gapAboveIconPx
        val availableAbove = desiredBottomY - safeTopMarginPx
        val shouldFlipBelow = allowBelowFallback &&
            gearIconVisualBottomPx != null &&
            availableAbove < bubbleHeightPx

        val bubbleTop = if (shouldFlipBelow) {
            gearIconVisualBottomPx + gapAboveIconPx
        } else {
            (desiredBottomY - bubbleHeightPx).coerceAtLeast(safeTopMarginPx)
        }

        val tailHalf = tailWidthPx / 2f
        val minTailX = (cornerRadiusPx + tailHalf).coerceAtMost(safeBubbleW / 2f)
        val maxTailX = (safeBubbleW - cornerRadiusPx - tailHalf).coerceAtLeast(minTailX)
        val tailCenterX = (gearCenterXPx - bubbleLeft).coerceIn(minTailX, maxTailX)

        return UpdateBubblePlacement(
            bubbleLeftPx = bubbleLeft,
            bubbleTopPx = bubbleTop,
            tailCenterXInBubblePx = tailCenterX,
            pointsUp = shouldFlipBelow
        )
    }

    fun buildBubblePath(
        widthPx: Float,
        heightPx: Float,
        cornerRadiusPx: Float,
        tailWidthPx: Float,
        tailHeightPx: Float,
        tailCenterXPx: Float,
        pointUp: Boolean = false
    ): Path {
        val path = Path()
        if (widthPx <= 0f || heightPx <= 0f) return path

        val effectiveTailH = tailHeightPx.coerceIn(0f, (heightPx * 0.4f))
        val bodyH = (heightPx - effectiveTailH).coerceAtLeast(1f)
        val r = cornerRadiusPx.coerceIn(0f, minOf(widthPx / 2f, bodyH / 2f))
        val halfTail = (tailWidthPx / 2f).coerceIn(2f, (widthPx / 2f - r).coerceAtLeast(2f))
        val minCx = (r + halfTail).coerceAtMost(widthPx / 2f)
        val maxCx = (widthPx - r - halfTail).coerceAtLeast(minCx)
        val cx = tailCenterXPx.coerceIn(minCx, maxCx)

        if (pointUp) {
            val topY = effectiveTailH
            path.moveTo(r, topY)
            if (effectiveTailH > 0.5f) {
                path.lineTo(cx - halfTail, topY)
                path.lineTo(cx - 1.4f, 1.2f)
                path.quadraticTo(cx, 0f, cx + 1.4f, 1.2f)
                path.lineTo(cx + halfTail, topY)
            }
            path.lineTo(widthPx - r, topY)
            path.quadraticTo(widthPx, topY, widthPx, topY + r)
            path.lineTo(widthPx, heightPx - r)
            path.quadraticTo(widthPx, heightPx, widthPx - r, heightPx)
            path.lineTo(r, heightPx)
            path.quadraticTo(0f, heightPx, 0f, heightPx - r)
            path.lineTo(0f, topY + r)
            path.quadraticTo(0f, topY, r, topY)
            path.close()
        } else {
            path.moveTo(r, 0f)
            path.lineTo(widthPx - r, 0f)
            path.quadraticTo(widthPx, 0f, widthPx, r)
            path.lineTo(widthPx, bodyH - r)
            path.quadraticTo(widthPx, bodyH, widthPx - r, bodyH)

            if (effectiveTailH > 0.5f) {
                path.lineTo(cx + halfTail, bodyH)
                path.lineTo(cx + 1.4f, heightPx - 1.2f)
                path.quadraticTo(cx, heightPx, cx - 1.4f, heightPx - 1.2f)
                path.lineTo(cx - halfTail, bodyH)
            }

            path.lineTo(r, bodyH)
            path.quadraticTo(0f, bodyH, 0f, bodyH - r)
            path.lineTo(0f, r)
            path.quadraticTo(0f, 0f, r, 0f)
            path.close()
        }
        return path
    }
}

private class SpeechBubbleOutlineShape(
    private val cornerRadiusPx: Float,
    private val tailWidthPx: Float,
    private val tailHeightPx: Float,
    private val tailCenterXPx: Float,
    private val pointUp: Boolean
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = UpdateBubbleLayoutCalculator.buildBubblePath(
            widthPx = size.width,
            heightPx = size.height,
            cornerRadiusPx = cornerRadiusPx,
            tailWidthPx = tailWidthPx,
            tailHeightPx = tailHeightPx,
            tailCenterXPx = tailCenterXPx,
            pointUp = pointUp
        )
        return Outline.Generic(path)
    }
}

@Composable
fun NewUpdateSpeechBubble(
    tailCenterXPx: Float,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pointUp: Boolean = false,
    palette: UpdatePalette = rememberUpdatePalette(
        isDark = isDark,
        reduceTransparency = reduceTransparency,
        matchWallpaperColors = true
    )
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val cornerRadiusDp = 16.dp
    val tailWidthDp = 12.dp
    val tailHeightDp = 6.dp

    val cornerRadiusPx = with(density) { cornerRadiusDp.toPx() }
    val tailWidthPx = with(density) { tailWidthDp.toPx() }
    val tailHeightPx = with(density) { tailHeightDp.toPx() }
    val borderWidthPx = with(density) { 1.dp.toPx() }
    val glowStrokePx = with(density) { 4.dp.toPx() }
    val shadowOffsetYPx = with(density) { 2.dp.toPx() }

    val bubbleShape = remember(cornerRadiusPx, tailWidthPx, tailHeightPx, tailCenterXPx, pointUp) {
        SpeechBubbleOutlineShape(
            cornerRadiusPx = cornerRadiusPx,
            tailWidthPx = tailWidthPx,
            tailHeightPx = tailHeightPx,
            tailCenterXPx = tailCenterXPx,
            pointUp = pointUp
        )
    }

    val textColor = palette.bubbleContentColor
    val cornerDotColor = palette.bubbleSmallDotColor
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .widthIn(min = 84.dp, max = 216.dp)
            .drawBehind {
                val mainPath = UpdateBubbleLayoutCalculator.buildBubblePath(
                    widthPx = size.width,
                    heightPx = size.height,
                    cornerRadiusPx = cornerRadiusPx,
                    tailWidthPx = tailWidthPx,
                    tailHeightPx = tailHeightPx,
                    tailCenterXPx = tailCenterXPx,
                    pointUp = pointUp
                )

                val shadowPath = Path().apply {
                    addPath(mainPath)
                    transform(Matrix().apply { translate(0f, shadowOffsetYPx) })
                }
                drawPath(
                    path = shadowPath,
                    color = palette.bubbleShadowColor
                )
                drawPath(
                    path = mainPath,
                    color = palette.bubbleGlowColor,
                    style = Stroke(width = glowStrokePx)
                )

                if (reduceTransparency) {
                    drawPath(
                        path = mainPath,
                        color = palette.bubbleSolidContainer
                    )
                } else {
                    drawPath(
                        path = mainPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                palette.bubbleContainerTop,
                                palette.bubbleContainerBottom
                            )
                        )
                    )
                }

                drawPath(
                    path = mainPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            palette.bubbleBorderTop,
                            palette.bubbleBorderBottom
                        )
                    ),
                    style = Stroke(width = borderWidthPx)
                )
            }
            .clip(bubbleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .semantics {
                role = Role.Button
                liveRegion = LiveRegionMode.Polite
                contentDescription = "New update available"
            }
            .testTag("home_new_update_bubble")
    ) {
        Row(
            modifier = Modifier.padding(
                start = 13.dp,
                end = 9.dp,
                top = if (pointUp) 6.dp + tailHeightDp else 6.dp,
                bottom = if (pointUp) 6.dp else 6.dp + tailHeightDp
            ),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "New update",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = textColor,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(vertical = 1.dp)
            )
            Box(
                modifier = Modifier
                    .padding(top = 0.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        drawCircle(color = cornerDotColor)
                    }
                    .clearAndSetSemantics {}
            )
        }
    }
}
