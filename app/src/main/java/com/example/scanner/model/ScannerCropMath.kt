package com.example.scanner.model

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Coordinates in image pixel space: x in [0, imageWidthPx], y in [0, imageHeightPx].
 */
data class ImagePoint(
    val x: Float,
    val y: Float
)

sealed interface CropDragTarget {
    data class Corner(val index: Int) : CropDragTarget
    data class Edge(val index: Int) : CropDragTarget
    data object Polygon : CropDragTarget
}

/**
 * Single source of truth for crop corners held directly in image pixel coordinates.
 * Defaults to free quadrilateral editing (corners move independently).
 */
data class CropState(
    val topLeft: ImagePoint,
    val topRight: ImagePoint,
    val bottomRight: ImagePoint,
    val bottomLeft: ImagePoint,
    val imageWidthPx: Float,
    val imageHeightPx: Float,
    val userEdited: Boolean = false,
    val aspectLocked: Boolean = false,
    val fixedRatioWidthOverHeight: Float? = null
) {
    private val safeW: Float get() = imageWidthPx.coerceAtLeast(1f)
    private val safeH: Float get() = imageHeightPx.coerceAtLeast(1f)

    fun corners(): List<ImagePoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun edgeMidpoints(): List<ImagePoint> = listOf(
        midpoint(topLeft, topRight),       // 0: Top
        midpoint(topRight, bottomRight),   // 1: Right
        midpoint(bottomRight, bottomLeft), // 2: Bottom
        midpoint(bottomLeft, topLeft)      // 3: Left
    )

    fun clampPoint(pt: ImagePoint): ImagePoint = ImagePoint(
        x = pt.x.coerceIn(0f, safeW),
        y = pt.y.coerceIn(0f, safeH)
    )

    fun toNormalizedQuad(): ScanQuad = ScanQuad(
        topLeft = ScanCorner((topLeft.x / safeW).coerceIn(0f, 1f), (topLeft.y / safeH).coerceIn(0f, 1f)),
        topRight = ScanCorner((topRight.x / safeW).coerceIn(0f, 1f), (topRight.y / safeH).coerceIn(0f, 1f)),
        bottomRight = ScanCorner((bottomRight.x / safeW).coerceIn(0f, 1f), (bottomRight.y / safeH).coerceIn(0f, 1f)),
        bottomLeft = ScanCorner((bottomLeft.x / safeW).coerceIn(0f, 1f), (bottomLeft.y / safeH).coerceIn(0f, 1f))
    )

    fun dragCorner(cornerIndex: Int, targetImagePos: ImagePoint): CropState {
        val clamped = clampPoint(targetImagePos)
        val ratio = fixedRatioWidthOverHeight?.takeIf { aspectLocked && it > 0.05f }
        if (ratio == null) {
            return when (cornerIndex) {
                0 -> copy(topLeft = clamped, userEdited = true)
                1 -> copy(topRight = clamped, userEdited = true)
                2 -> copy(bottomRight = clamped, userEdited = true)
                else -> copy(bottomLeft = clamped, userEdited = true)
            }
        }

        // Fixed aspect ratio lock mode: adjust rectangle relative to opposite anchor corner
        val pts = corners()
        val anchor = pts[(cornerIndex + 2) % 4]
        val dx = clamped.x - anchor.x
        val dy = clamped.y - anchor.y
        val signX = if (dx >= 0f) 1f else -1f
        val signY = if (dy >= 0f) 1f else -1f

        val maxAvailW = if (signX > 0f) safeW - anchor.x else anchor.x
        val maxAvailH = if (signY > 0f) safeH - anchor.y else anchor.y

        var desiredW = max(abs(dx), abs(dy) * ratio).coerceAtLeast(24f)
        var desiredH = desiredW / ratio

        if (desiredW > maxAvailW) {
            desiredW = maxAvailW.coerceAtLeast(16f)
            desiredH = desiredW / ratio
        }
        if (desiredH > maxAvailH) {
            desiredH = maxAvailH.coerceAtLeast(16f)
            desiredW = desiredH * ratio
        }

        val moved = clampPoint(ImagePoint(anchor.x + signX * desiredW, anchor.y + signY * desiredH))
        val minX = min(anchor.x, moved.x)
        val maxX = max(anchor.x, moved.x)
        val minY = min(anchor.y, moved.y)
        val maxY = max(anchor.y, moved.y)

        return copy(
            topLeft = ImagePoint(minX, minY),
            topRight = ImagePoint(maxX, minY),
            bottomRight = ImagePoint(maxX, maxY),
            bottomLeft = ImagePoint(minX, maxY),
            userEdited = true
        )
    }

    fun dragEdgeMidpoint(edgeIndex: Int, deltaImgX: Float, deltaImgY: Float): CropState {
        if (aspectLocked && fixedRatioWidthOverHeight != null) {
            val mid = edgeMidpoints()[edgeIndex.coerceIn(0, 3)]
            val targetCorner = when (edgeIndex) {
                0 -> 0 // top edge -> drag TL vertically
                1 -> 1 // right edge -> drag TR horizontally
                2 -> 2 // bottom edge -> drag BR vertically
                else -> 3 // left edge -> drag BL horizontally
            }
            val currentCorner = corners()[targetCorner]
            val targetPt = when (edgeIndex) {
                0, 2 -> ImagePoint(currentCorner.x, mid.y + deltaImgY)
                else -> ImagePoint(mid.x + deltaImgX, currentCorner.y)
            }
            return dragCorner(targetCorner, targetPt)
        }

        val (idxA, idxB) = when (edgeIndex) {
            0 -> 0 to 1
            1 -> 1 to 2
            2 -> 2 to 3
            else -> 3 to 0
        }
        val pts = corners().toMutableList()
        val pA = pts[idxA]
        val pB = pts[idxB]

        val minDx = max(-pA.x, -pB.x)
        val maxDx = min(safeW - pA.x, safeW - pB.x)
        val minDy = max(-pA.y, -pB.y)
        val maxDy = min(safeH - pA.y, safeH - pB.y)

        val safeDx = deltaImgX.coerceIn(min(minDx, maxDx), max(minDx, maxDx))
        val safeDy = deltaImgY.coerceIn(min(minDy, maxDy), max(minDy, maxDy))

        pts[idxA] = clampPoint(ImagePoint(pA.x + safeDx, pA.y + safeDy))
        pts[idxB] = clampPoint(ImagePoint(pB.x + safeDx, pB.y + safeDy))

        return copy(
            topLeft = pts[0],
            topRight = pts[1],
            bottomRight = pts[2],
            bottomLeft = pts[3],
            userEdited = true
        )
    }

    fun movePolygon(deltaImgX: Float, deltaImgY: Float): CropState {
        val pts = corners()
        val minX = pts.minOf { it.x }
        val maxX = pts.maxOf { it.x }
        val minY = pts.minOf { it.y }
        val maxY = pts.maxOf { it.y }

        val safeDx = deltaImgX.coerceIn(-minX, safeW - maxX)
        val safeDy = deltaImgY.coerceIn(-minY, safeH - maxY)

        return copy(
            topLeft = clampPoint(ImagePoint(topLeft.x + safeDx, topLeft.y + safeDy)),
            topRight = clampPoint(ImagePoint(topRight.x + safeDx, topRight.y + safeDy)),
            bottomRight = clampPoint(ImagePoint(bottomRight.x + safeDx, bottomRight.y + safeDy)),
            bottomLeft = clampPoint(ImagePoint(bottomLeft.x + safeDx, bottomLeft.y + safeDy)),
            userEdited = true
        )
    }

    fun rotate90Cw(): CropState {
        val newW = safeH
        val newH = safeW
        fun rot(p: ImagePoint): ImagePoint = ImagePoint(
            x = (safeH - p.y).coerceIn(0f, newW),
            y = p.x.coerceIn(0f, newH)
        )
        return copy(
            topLeft = rot(bottomLeft),
            topRight = rot(topLeft),
            bottomRight = rot(topRight),
            bottomLeft = rot(bottomRight),
            imageWidthPx = newW,
            imageHeightPx = newH
        )
    }

    fun withAspectLock(locked: Boolean, ratioWidthOverHeight: Float?): CropState {
        val validRatio = ratioWidthOverHeight?.takeIf { locked && it > 0.05f }
        if (!locked || validRatio == null) {
            return copy(aspectLocked = false, fixedRatioWidthOverHeight = ratioWidthOverHeight)
        }
        // Only normalize shape when the user explicitly toggles ratio lock ON
        val pts = corners()
        val cx = pts.map { it.x }.average().toFloat()
        val cy = pts.map { it.y }.average().toFloat()
        val curW = (pts.maxOf { it.x } - pts.minOf { it.x }).coerceAtLeast(40f)
        val curH = (pts.maxOf { it.y } - pts.minOf { it.y }).coerceAtLeast(40f)
        val effectiveRatio = if (curW > curH && validRatio < 1f) {
            1f / validRatio
        } else if (curH > curW && validRatio > 1f) {
            1f / validRatio
        } else {
            validRatio
        }
        val area = curW * curH
        var w = kotlin.math.sqrt(area * effectiveRatio).coerceAtMost(safeW)
        var h = (w / effectiveRatio)
        if (h > safeH) {
            h = safeH
            w = (h * effectiveRatio).coerceAtMost(safeW)
        }
        val halfW = w / 2f
        val halfH = h / 2f
        val left = (cx - halfW).coerceIn(0f, (safeW - w).coerceAtLeast(0f))
        val top = (cy - halfH).coerceIn(0f, (safeH - h).coerceAtLeast(0f))
        val right = (left + w).coerceIn(0f, safeW)
        val bottom = (top + h).coerceIn(0f, safeH)
        return copy(
            topLeft = ImagePoint(left, top),
            topRight = ImagePoint(right, top),
            bottomRight = ImagePoint(right, bottom),
            bottomLeft = ImagePoint(left, bottom),
            aspectLocked = true,
            fixedRatioWidthOverHeight = effectiveRatio,
            userEdited = true
        )
    }

    fun pointInQuad(pt: ImagePoint): Boolean {
        val poly = corners()
        var inside = false
        var j = poly.lastIndex
        for (i in poly.indices) {
            val xi = poly[i].x
            val yi = poly[i].y
            val xj = poly[j].x
            val yj = poly[j].y
            val intersects = ((yi > pt.y) != (yj > pt.y)) &&
                (pt.x < (xj - xi) * (pt.y - yi) / ((yj - yi).takeIf { abs(it) > 1e-6f } ?: 1e-6f) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    companion object {
        private fun midpoint(a: ImagePoint, b: ImagePoint): ImagePoint =
            ImagePoint((a.x + b.x) / 2f, (a.y + b.y) / 2f)

        fun fromNormalizedQuad(
            quad: ScanQuad,
            imageWidthPx: Float,
            imageHeightPx: Float,
            userEdited: Boolean = false,
            aspectLocked: Boolean = false,
            fixedRatioWidthOverHeight: Float? = null
        ): CropState {
            val w = imageWidthPx.coerceAtLeast(1f)
            val h = imageHeightPx.coerceAtLeast(1f)
            return CropState(
                topLeft = ImagePoint((quad.topLeft.x * w).coerceIn(0f, w), (quad.topLeft.y * h).coerceIn(0f, h)),
                topRight = ImagePoint((quad.topRight.x * w).coerceIn(0f, w), (quad.topRight.y * h).coerceIn(0f, h)),
                bottomRight = ImagePoint((quad.bottomRight.x * w).coerceIn(0f, w), (quad.bottomRight.y * h).coerceIn(0f, h)),
                bottomLeft = ImagePoint((quad.bottomLeft.x * w).coerceIn(0f, w), (quad.bottomLeft.y * h).coerceIn(0f, h)),
                imageWidthPx = w,
                imageHeightPx = h,
                userEdited = userEdited,
                aspectLocked = aspectLocked,
                fixedRatioWidthOverHeight = fixedRatioWidthOverHeight
            )
        }
    }
}

data class ImageDisplayTransform(
    val imageWidthPx: Float,
    val imageHeightPx: Float,
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float
) {
    val displayedWidthPx: Float get() = imageWidthPx * scale
    val displayedHeightPx: Float get() = imageHeightPx * scale

    fun imageToScreenX(imgX: Float): Float = offsetX + imgX * scale
    fun imageToScreenY(imgY: Float): Float = offsetY + imgY * scale

    fun screenToImage(screenX: Float, screenY: Float, clamp: Boolean = true): ImagePoint {
        val invScale = if (scale > 1e-5f) 1f / scale else 1f
        val rawX = (screenX - offsetX) * invScale
        val rawY = (screenY - offsetY) * invScale
        return if (clamp) {
            ImagePoint(
                x = rawX.coerceIn(0f, imageWidthPx.coerceAtLeast(1f)),
                y = rawY.coerceIn(0f, imageHeightPx.coerceAtLeast(1f))
            )
        } else {
            ImagePoint(rawX, rawY)
        }
    }

    fun hitTestHandle(
        screenX: Float,
        screenY: Float,
        cropState: CropState,
        cornerHitRadiusPx: Float,
        edgeHitRadiusPx: Float
    ): CropDragTarget? {
        val corners = cropState.corners()
        var bestCorner = -1
        var bestCornerDist = Float.MAX_VALUE
        corners.forEachIndexed { idx, pt ->
            val sx = imageToScreenX(pt.x)
            val sy = imageToScreenY(pt.y)
            val d = hypot(sx - screenX, sy - screenY)
            if (d < bestCornerDist) {
                bestCornerDist = d
                bestCorner = idx
            }
        }
        if (bestCorner >= 0 && bestCornerDist <= cornerHitRadiusPx) {
            return CropDragTarget.Corner(bestCorner)
        }

        val mids = cropState.edgeMidpoints()
        var bestEdge = -1
        var bestEdgeDist = Float.MAX_VALUE
        mids.forEachIndexed { idx, pt ->
            val sx = imageToScreenX(pt.x)
            val sy = imageToScreenY(pt.y)
            val d = hypot(sx - screenX, sy - screenY)
            if (d < bestEdgeDist) {
                bestEdgeDist = d
                bestEdge = idx
            }
        }
        if (bestEdge >= 0 && bestEdgeDist <= edgeHitRadiusPx) {
            return CropDragTarget.Edge(bestEdge)
        }

        val imgPt = screenToImage(screenX, screenY, clamp = false)
        if (cropState.pointInQuad(imgPt)) {
            return CropDragTarget.Polygon
        }
        return null
    }

    companion object {
        fun fit(
            imageWidthPx: Float,
            imageHeightPx: Float,
            viewportWidthPx: Float,
            viewportHeightPx: Float
        ): ImageDisplayTransform {
            val safeImgW = imageWidthPx.coerceAtLeast(1f)
            val safeImgH = imageHeightPx.coerceAtLeast(1f)
            val safeVpW = viewportWidthPx.coerceAtLeast(1f)
            val safeVpH = viewportHeightPx.coerceAtLeast(1f)
            val scale = min(safeVpW / safeImgW, safeVpH / safeImgH)
            val dispW = safeImgW * scale
            val dispH = safeImgH * scale
            return ImageDisplayTransform(
                imageWidthPx = safeImgW,
                imageHeightPx = safeImgH,
                scale = scale,
                offsetX = (safeVpW - dispW) / 2f,
                offsetY = (safeVpH - dispH) / 2f
            )
        }
    }
}
