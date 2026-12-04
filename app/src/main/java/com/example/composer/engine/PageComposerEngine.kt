package com.example.composer.engine

import com.example.composer.model.AutoStackLayout
import com.example.composer.model.ComposerCropPreset
import com.example.composer.model.ComposerCropRect
import com.example.composer.model.ComposerImageObject
import com.example.composer.model.ComposerLayerType
import com.example.composer.model.ComposerPage
import com.example.composer.model.ComposerTextBorderStyle
import com.example.composer.model.ComposerTextData
import com.example.composer.model.EdgeHitFlags
import com.example.composer.model.GroupAlignType
import com.example.composer.model.ObjectVisualBoundsMm
import com.example.composer.model.PageComposerConstants
import com.example.composer.model.RelativeAlignMode
import com.example.composer.model.RelativeExtraAction
import com.example.composer.model.ResizeHandle
import com.example.composer.model.SnapGuideKind
import com.example.composer.model.SnapGuideLine
import com.example.composer.model.SnapGuideOrientation
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class SnapMoveResult(
    val xMm: Float,
    val yMm: Float,
    val guides: List<SnapGuideLine>
)

data class NudgePxResult(
    val updatedObjects: List<ComposerImageObject>,
    val edgeHits: EdgeHitFlags,
    val movedAny: Boolean
)

data class AxisSnapCandidate(
    val deltaMm: Float,
    val guidePosMm: Float,
    val kind: SnapGuideKind
)

object PageComposerEngine {

    fun pageDimensionsMm(landscape: Boolean): Pair<Float, Float> {
        return if (landscape) {
            PageComposerConstants.A4_HEIGHT_MM to PageComposerConstants.A4_WIDTH_MM
        } else {
            PageComposerConstants.A4_WIDTH_MM to PageComposerConstants.A4_HEIGHT_MM
        }
    }

    fun mmToPx(mm: Float, dpi: Float = PageComposerConstants.EXPORT_DPI): Int {
        return ((mm / PageComposerConstants.MM_PER_INCH) * dpi).roundToInt().coerceAtLeast(1)
    }

    fun canvasPxToMm(px: Float, dpi: Float = PageComposerConstants.EXPORT_DPI): Float {
        return (px * PageComposerConstants.MM_PER_INCH) / dpi
    }

    fun mmToCanvasPx(mm: Float, dpi: Float = PageComposerConstants.EXPORT_DPI): Float {
        return (mm * dpi) / PageComposerConstants.MM_PER_INCH
    }

    /**
     * Computes axis-aligned visual bounding box in mm including rotation and optional stroke width.
     */
    fun computeRotatedStrokeBoundsMm(obj: ComposerImageObject): ObjectVisualBoundsMm {
        val hw = obj.widthMm / 2f
        val hh = obj.heightMm / 2f
        val rad = Math.toRadians(obj.rotationDegrees.toDouble())
        val cosA = abs(cos(rad)).toFloat()
        val sinA = abs(sin(rad)).toFloat()
        val imageStrokePadMm = if (obj.stroke.enabled && obj.stroke.widthPt > 0.05f && obj.stroke.opacity > 0.01f) {
            ((obj.stroke.widthPt * PageComposerConstants.MM_PER_INCH) / 72f) * 0.5f
        } else {
            0f
        }
        val textBorderPadMm = if (obj.layerType == ComposerLayerType.TEXT &&
            obj.textData != null &&
            obj.textData.borderStyle != ComposerTextBorderStyle.NONE &&
            obj.textData.borderWidthPt > 0.05f
        ) {
            ((obj.textData.borderWidthPt * PageComposerConstants.MM_PER_INCH) / 72f) * 0.5f
        } else {
            0f
        }
        val strokePadMm = max(imageStrokePadMm, textBorderPadMm)
        val halfBoxW = hw * cosA + hh * sinA + strokePadMm
        val halfBoxH = hw * sinA + hh * cosA + strokePadMm
        val cx = obj.centerXMm
        val cy = obj.centerYMm
        return ObjectVisualBoundsMm(
            left = cx - halfBoxW,
            top = cy - halfBoxH,
            right = cx + halfBoxW,
            bottom = cy + halfBoxH
        )
    }

    fun computeGroupVisualBoundsMm(objects: List<ComposerImageObject>): ObjectVisualBoundsMm {
        if (objects.isEmpty()) return ObjectVisualBoundsMm(0f, 0f, 0f, 0f)
        var minL = Float.POSITIVE_INFINITY
        var minT = Float.POSITIVE_INFINITY
        var maxR = Float.NEGATIVE_INFINITY
        var maxB = Float.NEGATIVE_INFINITY
        for (obj in objects) {
            val b = computeRotatedStrokeBoundsMm(obj)
            if (b.left < minL) minL = b.left
            if (b.top < minT) minT = b.top
            if (b.right > maxR) maxR = b.right
            if (b.bottom > maxB) maxB = b.bottom
        }
        return ObjectVisualBoundsMm(minL, minT, maxR, maxB)
    }

    fun computeEffectiveDpi(obj: ComposerImageObject): Int {
        if (obj.layerType == ComposerLayerType.TEXT) return 300
        val effW = obj.sourceWidthPx * obj.crop.widthFraction
        val effH = obj.sourceHeightPx * obj.crop.heightFraction
        val inchesW = (obj.widthMm / PageComposerConstants.MM_PER_INCH).coerceAtLeast(0.05f)
        val inchesH = (obj.heightMm / PageComposerConstants.MM_PER_INCH).coerceAtLeast(0.05f)
        val dpiX = effW / inchesW
        val dpiY = effH / inchesH
        return min(dpiX, dpiY).roundToInt().coerceAtLeast(1)
    }

    fun isLowResolution(obj: ComposerImageObject): Boolean {
        return computeEffectiveDpi(obj) < PageComposerConstants.LOW_RES_DPI_THRESHOLD
    }

    fun normalizeAngleDegrees(rawDegrees: Float): Float {
        var deg = rawDegrees % 360f
        if (deg > 180f) deg -= 360f
        if (deg <= -180f) deg += 360f
        return deg
    }

    /**
     * Snaps angle cleanly to 0, ±45, ±90, ±135, 180 (-180) and returns (finalDegrees, snappedTargetOrNull).
     */
    fun snapRotationDegrees(
        rawDegrees: Float,
        thresholdDeg: Float = PageComposerConstants.ROTATE_SNAP_THRESHOLD_DEG
    ): Pair<Float, Float?> {
        val normalized = normalizeAngleDegrees(rawDegrees)
        val targets = listOf(-180f, -135f, -90f, -45f, 0f, 45f, 90f, 135f, 180f)
        var bestTarget: Float? = null
        var bestDist = thresholdDeg + 0.001f
        for (target in targets) {
            val d = abs(normalized - target)
            if (d <= bestDist) {
                bestDist = d
                bestTarget = target
            }
        }
        if (bestTarget == null) return normalized to null
        val finalAngle = if (bestTarget == -180f) 180f else bestTarget
        return finalAngle to finalAngle
    }

    fun clampPositionToPage(
        xMm: Float,
        yMm: Float,
        widthMm: Float,
        heightMm: Float,
        pageWidthMm: Float,
        pageHeightMm: Float,
        allowOverflow: Boolean
    ): Pair<Float, Float> {
        return if (!allowOverflow) {
            val maxX = (pageWidthMm - widthMm).coerceAtLeast(0f)
            val maxY = (pageHeightMm - heightMm).coerceAtLeast(0f)
            xMm.coerceIn(0f, maxX) to yMm.coerceIn(0f, maxY)
        } else {
            val keepInside = PageComposerConstants.MIN_SIZE_MM
            val minX = -widthMm + keepInside
            val maxX = pageWidthMm - keepInside
            val minY = -heightMm + keepInside
            val maxY = pageHeightMm - keepInside
            xMm.coerceIn(minX, maxX) to yMm.coerceIn(minY, maxY)
        }
    }

    fun computeSnapMove(
        movingBoundsXMm: Float,
        movingBoundsYMm: Float,
        movingWidthMm: Float,
        movingHeightMm: Float,
        otherObjects: List<ComposerImageObject>,
        pageWidthMm: Float,
        pageHeightMm: Float,
        marginMm: Float,
        snapEnabled: Boolean,
        allowOverflow: Boolean,
        thresholdMm: Float = PageComposerConstants.SNAP_THRESHOLD_MM
    ): SnapMoveResult {
        val (clampedX, clampedY) = clampPositionToPage(
            xMm = movingBoundsXMm,
            yMm = movingBoundsYMm,
            widthMm = movingWidthMm,
            heightMm = movingHeightMm,
            pageWidthMm = pageWidthMm,
            pageHeightMm = pageHeightMm,
            allowOverflow = allowOverflow
        )
        if (!snapEnabled) {
            return SnapMoveResult(clampedX, clampedY, emptyList())
        }

        val xTargets = mutableListOf<Pair<Float, SnapGuideKind>>(
            0f to SnapGuideKind.MARGIN,
            marginMm to SnapGuideKind.MARGIN,
            (pageWidthMm / 2f) to SnapGuideKind.CENTER,
            (pageWidthMm - marginMm) to SnapGuideKind.MARGIN,
            pageWidthMm to SnapGuideKind.MARGIN
        )
        val yTargets = mutableListOf<Pair<Float, SnapGuideKind>>(
            0f to SnapGuideKind.MARGIN,
            marginMm to SnapGuideKind.MARGIN,
            (pageHeightMm / 2f) to SnapGuideKind.CENTER,
            (pageHeightMm - marginMm) to SnapGuideKind.MARGIN,
            pageHeightMm to SnapGuideKind.MARGIN
        )

        otherObjects.filter { it.isVisible }.forEach { other ->
            xTargets.add(other.xMm to SnapGuideKind.OBJECT)
            xTargets.add(other.centerXMm to SnapGuideKind.OBJECT)
            xTargets.add(other.rightMm to SnapGuideKind.OBJECT)
            yTargets.add(other.yMm to SnapGuideKind.OBJECT)
            yTargets.add(other.centerYMm to SnapGuideKind.OBJECT)
            yTargets.add(other.bottomMm to SnapGuideKind.OBJECT)
        }

        val movingXPoints = listOf(clampedX, clampedX + movingWidthMm / 2f, clampedX + movingWidthMm)
        val movingYPoints = listOf(clampedY, movingYPointsOrMid(clampedY, movingHeightMm), clampedY + movingHeightMm)

        var bestXSnap: AxisSnapCandidate? = null
        var bestXDist = thresholdMm + 0.001f
        for (mx in movingXPoints) {
            for ((target, kind) in xTargets) {
                val delta = target - mx
                val dist = abs(delta)
                if (dist <= bestXDist) {
                    val candidateX = clampedX + delta
                    if (allowOverflow || (candidateX >= -0.01f && candidateX + movingWidthMm <= pageWidthMm + 0.01f)) {
                        bestXDist = dist
                        bestXSnap = AxisSnapCandidate(delta, target, kind)
                    }
                }
            }
        }

        var bestYSnap: AxisSnapCandidate? = null
        var bestYDist = thresholdMm + 0.001f
        for (my in movingYPoints) {
            for ((target, kind) in yTargets) {
                val delta = target - my
                val dist = abs(delta)
                if (dist <= bestYDist) {
                    val candidateY = clampedY + delta
                    if (allowOverflow || (candidateY >= -0.01f && candidateY + movingHeightMm <= pageHeightMm + 0.01f)) {
                        bestYDist = dist
                        bestYSnap = AxisSnapCandidate(delta, target, kind)
                    }
                }
            }
        }

        val finalX = (clampedX + (bestXSnap?.deltaMm ?: 0f))
        val finalY = (clampedY + (bestYSnap?.deltaMm ?: 0f))
        val (boundedX, boundedY) = clampPositionToPage(
            xMm = finalX,
            yMm = finalY,
            widthMm = movingWidthMm,
            heightMm = movingHeightMm,
            pageWidthMm = pageWidthMm,
            pageHeightMm = pageHeightMm,
            allowOverflow = allowOverflow
        )

        val guides = mutableListOf<SnapGuideLine>()
        bestXSnap?.let { guides.add(SnapGuideLine(SnapGuideOrientation.VERTICAL, it.guidePosMm, it.kind)) }
        bestYSnap?.let { guides.add(SnapGuideLine(SnapGuideOrientation.HORIZONTAL, it.guidePosMm, it.kind)) }
        return SnapMoveResult(boundedX, boundedY, guides)
    }

    private fun movingYPointsOrMid(y: Float, h: Float): Float = y + h / 2f

    /**
     * Resizes [obj] from one of the 8 handles using opposite-edge/corner anchoring.
     * Corner handles lock aspect ratio when [lockAspectRatio] is true.
     * Side handles resize freely when [lockAspectRatio] is false (and scale proportionally around opposite edge when locked).
     */
    fun resizeImageWithHandle(
        obj: ComposerImageObject,
        handle: ResizeHandle,
        deltaXMm: Float,
        deltaYMm: Float,
        lockAspectRatio: Boolean,
        pageWidthMm: Float,
        pageHeightMm: Float,
        allowOverflow: Boolean
    ): ComposerImageObject {
        val minSize = PageComposerConstants.MIN_SIZE_MM
        val aspect = (obj.widthMm / obj.heightMm.coerceAtLeast(1f)).coerceIn(0.1f, 10f)

        val leftFixed = obj.xMm
        val topFixed = obj.yMm
        val rightFixed = obj.rightMm
        val bottomFixed = obj.bottomMm

        var newLeft = leftFixed
        var newTop = topFixed
        var newRight = rightFixed
        var newBottom = bottomFixed

        val isCorner = handle in listOf(
            ResizeHandle.TOP_LEFT,
            ResizeHandle.TOP_RIGHT,
            ResizeHandle.BOTTOM_RIGHT,
            ResizeHandle.BOTTOM_LEFT
        )

        when (handle) {
            ResizeHandle.LEFT -> newLeft += deltaXMm
            ResizeHandle.RIGHT -> newRight += deltaXMm
            ResizeHandle.TOP -> newTop += deltaYMm
            ResizeHandle.BOTTOM -> newBottom += deltaYMm
            ResizeHandle.TOP_LEFT -> {
                newLeft += deltaXMm
                newTop += deltaYMm
            }
            ResizeHandle.TOP_RIGHT -> {
                newRight += deltaXMm
                newTop += deltaYMm
            }
            ResizeHandle.BOTTOM_RIGHT -> {
                newRight += deltaXMm
                newBottom += deltaYMm
            }
            ResizeHandle.BOTTOM_LEFT -> {
                newLeft += deltaXMm
                newBottom += deltaYMm
            }
        }

        // Enforce min width/height preserving the anchor edge
        if (handle == ResizeHandle.LEFT || handle == ResizeHandle.TOP_LEFT || handle == ResizeHandle.BOTTOM_LEFT) {
            newLeft = min(newLeft, rightFixed - minSize)
            if (!allowOverflow) newLeft = max(0f, newLeft)
        }
        if (handle == ResizeHandle.RIGHT || handle == ResizeHandle.TOP_RIGHT || handle == ResizeHandle.BOTTOM_RIGHT) {
            newRight = max(newRight, leftFixed + minSize)
            if (!allowOverflow) newRight = min(pageWidthMm, newRight)
        }
        if (handle == ResizeHandle.TOP || handle == ResizeHandle.TOP_LEFT || handle == ResizeHandle.TOP_RIGHT) {
            newTop = min(newTop, bottomFixed - minSize)
            if (!allowOverflow) newTop = max(0f, newTop)
        }
        if (handle == ResizeHandle.BOTTOM || handle == ResizeHandle.BOTTOM_LEFT || handle == ResizeHandle.BOTTOM_RIGHT) {
            newBottom = max(newBottom, topFixed + minSize)
            if (!allowOverflow) newBottom = min(pageHeightMm, newBottom)
        }

        var w = (newRight - newLeft).coerceAtLeast(minSize)
        var h = (newBottom - newTop).coerceAtLeast(minSize)

        if (lockAspectRatio) {
            when {
                isCorner -> {
                    val useWidthDriver = abs(deltaXMm) >= abs(deltaYMm)
                    if (useWidthDriver) {
                        h = w / aspect
                        if (h < minSize) {
                            h = minSize
                            w = h * aspect
                        }
                    } else {
                        w = h * aspect
                        if (w < minSize) {
                            w = minSize
                            h = w / aspect
                        }
                    }
                    // Keep locked inside page if overflow disabled
                    if (!allowOverflow) {
                        val maxAvailW = when (handle) {
                            ResizeHandle.TOP_LEFT, ResizeHandle.BOTTOM_LEFT -> rightFixed
                            else -> pageWidthMm - leftFixed
                        }.coerceAtLeast(minSize)
                        val maxAvailH = when (handle) {
                            ResizeHandle.TOP_LEFT, ResizeHandle.TOP_RIGHT -> bottomFixed
                            else -> pageHeightMm - topFixed
                        }.coerceAtLeast(minSize)
                        if (w > maxAvailW) {
                            w = maxAvailW
                            h = w / aspect
                        }
                        if (h > maxAvailH) {
                            h = maxAvailH
                            w = h * aspect
                        }
                    }
                }
                handle == ResizeHandle.LEFT || handle == ResizeHandle.RIGHT -> {
                    h = (w / aspect).coerceAtLeast(minSize)
                    w = h * aspect
                }
                handle == ResizeHandle.TOP || handle == ResizeHandle.BOTTOM -> {
                    w = (h * aspect).coerceAtLeast(minSize)
                    h = w / aspect
                }
            }

            when (handle) {
                ResizeHandle.TOP_LEFT -> {
                    newLeft = rightFixed - w
                    newTop = bottomFixed - h
                }
                ResizeHandle.TOP_RIGHT -> {
                    newLeft = leftFixed
                    newTop = bottomFixed - h
                }
                ResizeHandle.BOTTOM_LEFT -> {
                    newLeft = rightFixed - w
                    newTop = topFixed
                }
                ResizeHandle.BOTTOM_RIGHT -> {
                    newLeft = leftFixed
                    newTop = topFixed
                }
                ResizeHandle.LEFT -> {
                    newLeft = rightFixed - w
                    newTop = obj.centerYMm - h / 2f
                }
                ResizeHandle.RIGHT -> {
                    newLeft = leftFixed
                    newTop = obj.centerYMm - h / 2f
                }
                ResizeHandle.TOP -> {
                    newLeft = obj.centerXMm - w / 2f
                    newTop = bottomFixed - h
                }
                ResizeHandle.BOTTOM -> {
                    newLeft = obj.centerXMm - w / 2f
                    newTop = topFixed
                }
            }
        }

        val (finalX, finalY) = clampPositionToPage(
            xMm = newLeft,
            yMm = newTop,
            widthMm = w,
            heightMm = h,
            pageWidthMm = pageWidthMm,
            pageHeightMm = pageHeightMm,
            allowOverflow = allowOverflow
        )

        return obj.copy(
            xMm = finalX,
            yMm = finalY,
            widthMm = w,
            heightMm = h
        )
    }

    fun scaleImageFromCenter(
        obj: ComposerImageObject,
        scaleFactor: Float,
        pageWidthMm: Float,
        pageHeightMm: Float,
        allowOverflow: Boolean
    ): ComposerImageObject {
        val aspect = (obj.widthMm / obj.heightMm.coerceAtLeast(1f)).coerceIn(0.1f, 10f)
        val minW = max(PageComposerConstants.MIN_SIZE_MM, PageComposerConstants.MIN_SIZE_MM * aspect)
        val maxW = if (allowOverflow) pageWidthMm * 2.5f else pageWidthMm
        val maxH = if (allowOverflow) pageHeightMm * 2.5f else pageHeightMm

        var targetW = (obj.widthMm * scaleFactor).coerceIn(minW, maxW)
        var targetH = targetW / aspect
        if (targetH < PageComposerConstants.MIN_SIZE_MM) {
            targetH = PageComposerConstants.MIN_SIZE_MM
            targetW = targetH * aspect
        }
        if (targetH > maxH) {
            targetH = maxH
            targetW = targetH * aspect
        }

        val cx = obj.centerXMm
        val cy = obj.centerYMm
        val (x, y) = clampPositionToPage(
            xMm = cx - targetW / 2f,
            yMm = cy - targetH / 2f,
            widthMm = targetW,
            heightMm = targetH,
            pageWidthMm = pageWidthMm,
            pageHeightMm = pageHeightMm,
            allowOverflow = allowOverflow
        )
        return obj.copy(xMm = x, yMm = y, widthMm = targetW, heightMm = targetH)
    }

    fun scaleGroupFromCenter(
        objects: List<ComposerImageObject>,
        scaleFactor: Float,
        pageWidthMm: Float,
        pageHeightMm: Float,
        allowOverflow: Boolean
    ): List<ComposerImageObject> {
        if (objects.isEmpty()) return emptyList()
        if (objects.size == 1) {
            return listOf(scaleImageFromCenter(objects.first(), scaleFactor, pageWidthMm, pageHeightMm, allowOverflow))
        }
        val groupLeft = objects.minOf { it.xMm }
        val groupTop = objects.minOf { it.yMm }
        val groupRight = objects.maxOf { it.rightMm }
        val groupBottom = objects.maxOf { it.bottomMm }
        val cx = (groupLeft + groupRight) / 2f
        val cy = (groupTop + groupBottom) / 2f

        val clampedFactor = scaleFactor.coerceIn(0.6f, 1.5f)
        val candidate = objects.map { o ->
            val newW = (o.widthMm * clampedFactor).coerceAtLeast(PageComposerConstants.MIN_SIZE_MM)
            val newH = (o.heightMm * clampedFactor).coerceAtLeast(PageComposerConstants.MIN_SIZE_MM)
            val dx = (o.centerXMm - cx) * clampedFactor
            val dy = (o.centerYMm - cy) * clampedFactor
            val (nx, ny) = clampPositionToPage(
                xMm = cx + dx - newW / 2f,
                yMm = cy + dy - newH / 2f,
                widthMm = newW,
                heightMm = newH,
                pageWidthMm = pageWidthMm,
                pageHeightMm = pageHeightMm,
                allowOverflow = allowOverflow
            )
            o.copy(xMm = nx, yMm = ny, widthMm = newW, heightMm = newH)
        }
        return candidate
    }

    fun applyCropPreset(
        current: ComposerCropRect,
        preset: ComposerCropPreset,
        sourceWidthPx: Int,
        sourceHeightPx: Int,
        pageWidthMm: Float,
        pageHeightMm: Float
    ): ComposerCropRect {
        if (preset == ComposerCropPreset.FREE) {
            return current.copy(preset = preset)
        }
        val srcAspect = (sourceWidthPx.toFloat() / sourceHeightPx.coerceAtLeast(1)).coerceIn(0.1f, 10f)
        val targetDisplayRatio = when (preset) {
            ComposerCropPreset.ORIGINAL -> srcAspect
            ComposerCropPreset.A4 -> pageWidthMm / pageHeightMm
            else -> preset.ratioWidthOverHeight ?: srcAspect
        }
        // In normalized coordinates: (wNorm * srcW) / (hNorm * srcH) = targetDisplayRatio
        // Therefore wNorm / hNorm = targetDisplayRatio / srcAspect
        val normRatio = (targetDisplayRatio / srcAspect).coerceIn(0.1f, 10f)
        val centerX = (current.left + current.right) / 2f
        val centerY = (current.top + current.bottom) / 2f

        var wNorm = 1f
        var hNorm = wNorm / normRatio
        if (hNorm > 1f) {
            hNorm = 1f
            wNorm = (hNorm * normRatio).coerceAtMost(1f)
        }
        val left = (centerX - wNorm / 2f).coerceIn(0f, 1f - wNorm)
        val top = (centerY - hNorm / 2f).coerceIn(0f, 1f - hNorm)
        return current.copy(
            left = left,
            top = top,
            right = (left + wNorm).coerceAtMost(1f),
            bottom = (top + hNorm).coerceAtMost(1f),
            preset = preset
        )
    }

    fun adjustCropHandle(
        current: ComposerCropRect,
        handle: ResizeHandle,
        deltaNormX: Float,
        deltaNormY: Float,
        sourceWidthPx: Int,
        sourceHeightPx: Int,
        pageWidthMm: Float,
        pageHeightMm: Float
    ): ComposerCropRect {
        val minFrac = 0.08f
        var l = current.left
        var t = current.top
        var r = current.right
        var b = current.bottom

        when (handle) {
            ResizeHandle.LEFT -> l += deltaNormX
            ResizeHandle.RIGHT -> r += deltaNormX
            ResizeHandle.TOP -> t += deltaNormY
            ResizeHandle.BOTTOM -> b += deltaNormY
            ResizeHandle.TOP_LEFT -> { l += deltaNormX; t += deltaNormY }
            ResizeHandle.TOP_RIGHT -> { r += deltaNormX; t += deltaNormY }
            ResizeHandle.BOTTOM_RIGHT -> { r += deltaNormX; b += deltaNormY }
            ResizeHandle.BOTTOM_LEFT -> { l += deltaNormX; b += deltaNormY }
        }

        l = l.coerceIn(0f, current.right - minFrac)
        r = r.coerceIn(l + minFrac, 1f)
        t = t.coerceIn(0f, current.bottom - minFrac)
        b = b.coerceIn(t + minFrac, 1f)

        if (current.preset != ComposerCropPreset.FREE) {
            val srcAspect = (sourceWidthPx.toFloat() / sourceHeightPx.coerceAtLeast(1)).coerceIn(0.1f, 10f)
            val targetRatio = when (current.preset) {
                ComposerCropPreset.ORIGINAL -> srcAspect
                ComposerCropPreset.A4 -> pageWidthMm / pageHeightMm
                else -> current.preset.ratioWidthOverHeight ?: srcAspect
            }
            val normRatio = (targetRatio / srcAspect).coerceIn(0.1f, 10f)
            var w = (r - l).coerceAtLeast(minFrac)
            var h = (w / normRatio).coerceAtLeast(minFrac)
            if (h > 1f) {
                h = 1f
                w = (h * normRatio).coerceAtMost(1f)
            }
            when (handle) {
                ResizeHandle.TOP_LEFT, ResizeHandle.LEFT -> {
                    l = (current.right - w).coerceAtLeast(0f)
                    r = current.right
                    t = (current.bottom - h).coerceAtLeast(0f)
                    b = t + h
                }
                ResizeHandle.TOP_RIGHT, ResizeHandle.TOP -> {
                    r = (l + w).coerceAtMost(1f)
                    l = r - w
                    t = (current.bottom - h).coerceAtLeast(0f)
                    b = current.bottom
                }
                ResizeHandle.BOTTOM_LEFT, ResizeHandle.BOTTOM -> {
                    l = (current.right - w).coerceAtLeast(0f)
                    r = current.right
                    b = (t + h).coerceAtMost(1f)
                    t = b - h
                }
                ResizeHandle.BOTTOM_RIGHT, ResizeHandle.RIGHT -> {
                    r = (l + w).coerceAtMost(1f)
                    l = r - w
                    b = (t + h).coerceAtMost(1f)
                    t = b - h
                }
            }
        }

        return current.copy(
            left = l.coerceIn(0f, 1f - minFrac),
            top = t.coerceIn(0f, 1f - minFrac),
            right = r.coerceIn(minFrac, 1f),
            bottom = b.coerceIn(minFrac, 1f)
        )
    }

    fun fitImageToTarget(
        obj: ComposerImageObject,
        target: String,
        pageWidthMm: Float,
        pageHeightMm: Float,
        marginMm: Float
    ): ComposerImageObject {
        val availW = (pageWidthMm - marginMm * 2f).coerceAtLeast(PageComposerConstants.MIN_SIZE_MM)
        val availH = (pageHeightMm - marginMm * 2f).coerceAtLeast(PageComposerConstants.MIN_SIZE_MM)
        if (obj.layerType == ComposerLayerType.TEXT) {
            return when (target) {
                "FIT_WIDTH" -> {
                    val w = availW
                    val h = obj.heightMm.coerceIn(PageComposerConstants.MIN_SIZE_MM, availH)
                    obj.copy(
                        xMm = (pageWidthMm - w) / 2f,
                        yMm = (pageHeightMm - h) / 2f,
                        widthMm = w,
                        heightMm = h
                    )
                }
                "FIT_PAGE" -> {
                    obj.copy(
                        xMm = marginMm,
                        yMm = marginMm,
                        widthMm = availW,
                        heightMm = availH
                    )
                }
                else -> {
                    val w = obj.widthMm.coerceIn(PageComposerConstants.MIN_SIZE_MM, availW)
                    val h = obj.heightMm.coerceIn(PageComposerConstants.MIN_SIZE_MM, availH)
                    obj.copy(
                        xMm = (pageWidthMm - w) / 2f,
                        yMm = (pageHeightMm - h) / 2f,
                        widthMm = w,
                        heightMm = h
                    )
                }
            }
        }
        val effW = obj.sourceWidthPx * obj.crop.widthFraction
        val effH = obj.sourceHeightPx * obj.crop.heightFraction
        val aspect = (effW / effH.coerceAtLeast(1f)).coerceIn(0.1f, 10f)

        return when (target) {
            "FIT_WIDTH" -> {
                val w = availW
                val h = (w / aspect).coerceAtMost(availH)
                val finalW = h * aspect
                obj.copy(
                    xMm = (pageWidthMm - finalW) / 2f,
                    yMm = (pageHeightMm - h) / 2f,
                    widthMm = finalW,
                    heightMm = h
                )
            }
            "FIT_PAGE" -> {
                val scale = min(availW / aspect, availH)
                val w = (aspect * scale).coerceAtLeast(PageComposerConstants.MIN_SIZE_MM)
                val h = scale.coerceAtLeast(PageComposerConstants.MIN_SIZE_MM)
                obj.copy(
                    xMm = (pageWidthMm - w) / 2f,
                    yMm = (pageHeightMm - h) / 2f,
                    widthMm = w,
                    heightMm = h
                )
            }
            else -> {
                // ORIGINAL_SIZE at 150 DPI default print density if huge, or 300 DPI if fits
                val physW = ((effW / PageComposerConstants.EXPORT_DPI) * PageComposerConstants.MM_PER_INCH)
                    .coerceIn(PageComposerConstants.MIN_SIZE_MM, availW)
                val physH = (physW / aspect).coerceAtMost(availH)
                val finalW = physH * aspect
                obj.copy(
                    xMm = (pageWidthMm - finalW) / 2f,
                    yMm = (pageHeightMm - physH) / 2f,
                    widthMm = finalW,
                    heightMm = physH
                )
            }
        }
    }

    fun alignObjects(
        selected: List<ComposerImageObject>,
        alignType: GroupAlignType,
        pageWidthMm: Float,
        pageHeightMm: Float,
        marginMm: Float
    ): List<ComposerImageObject> {
        return alignObjectsRelative(
            selected = selected,
            alignType = alignType,
            mode = if (selected.size == 1) RelativeAlignMode.TO_PAGE else RelativeAlignMode.TO_SELECTION,
            toMargins = selected.size == 1,
            pageWidthMm = pageWidthMm,
            pageHeightMm = pageHeightMm,
            marginMm = marginMm
        )
    }

    fun nudgeObjectsExactPx(
        selected: List<ComposerImageObject>,
        dxPx: Int,
        dyPx: Int,
        pageWidthMm: Float,
        pageHeightMm: Float,
        allowOverflow: Boolean
    ): NudgePxResult {
        val movable = selected.filter { it.isVisible && !it.isLocked }
        if (movable.isEmpty() || (dxPx == 0 && dyPx == 0)) {
            return NudgePxResult(selected, EdgeHitFlags(), movedAny = false)
        }
        val reqDxMm = canvasPxToMm(dxPx.toFloat())
        val reqDyMm = canvasPxToMm(dyPx.toFloat())

        val groupBounds = computeGroupVisualBoundsMm(movable)
        val newGroupLeft = groupBounds.left + reqDxMm
        val newGroupRight = groupBounds.right + reqDxMm
        val newGroupTop = groupBounds.top + reqDyMm
        val newGroupBottom = groupBounds.bottom + reqDyMm

        val minAllowedLeft: Float
        val maxAllowedRight: Float
        val minAllowedTop: Float
        val maxAllowedBottom: Float
        if (!allowOverflow) {
            minAllowedLeft = 0f
            maxAllowedRight = pageWidthMm
            minAllowedTop = 0f
            maxAllowedBottom = pageHeightMm
        } else {
            val keep = PageComposerConstants.MIN_SIZE_MM
            minAllowedLeft = -groupBounds.width + keep
            maxAllowedRight = pageWidthMm + groupBounds.width - keep
            minAllowedTop = -groupBounds.height + keep
            maxAllowedBottom = pageHeightMm + groupBounds.height - keep
        }

        var actualDxMm = reqDxMm
        var actualDyMm = reqDyMm
        var hitLeft = false
        var hitRight = false
        var hitTop = false
        var hitBottom = false

        if (reqDxMm < 0f && newGroupLeft <= minAllowedLeft + 0.0001f) {
            actualDxMm = min(0f, minAllowedLeft - groupBounds.left)
            if (!allowOverflow) hitLeft = true
        } else if (reqDxMm > 0f && newGroupRight >= maxAllowedRight - 0.0001f) {
            actualDxMm = max(0f, maxAllowedRight - groupBounds.right)
            if (!allowOverflow) hitRight = true
        }

        if (reqDyMm < 0f && newGroupTop <= minAllowedTop + 0.0001f) {
            actualDyMm = min(0f, minAllowedTop - groupBounds.top)
            if (!allowOverflow) hitTop = true
        } else if (reqDyMm > 0f && newGroupBottom >= maxAllowedBottom - 0.0001f) {
            actualDyMm = max(0f, maxAllowedBottom - groupBounds.bottom)
            if (!allowOverflow) hitBottom = true
        }

        val movedIds = movable.map { it.id }.toSet()
        val updated = selected.map { obj ->
            if (obj.id in movedIds) {
                obj.copy(xMm = obj.xMm + actualDxMm, yMm = obj.yMm + actualDyMm)
            } else {
                obj
            }
        }
        val moved = abs(actualDxMm) > 0.0001f || abs(actualDyMm) > 0.0001f
        return NudgePxResult(
            updatedObjects = updated,
            edgeHits = EdgeHitFlags(left = hitLeft, top = hitTop, right = hitRight, bottom = hitBottom),
            movedAny = moved
        )
    }

    fun alignObjectsRelative(
        selected: List<ComposerImageObject>,
        alignType: GroupAlignType,
        mode: RelativeAlignMode,
        toMargins: Boolean,
        pageWidthMm: Float,
        pageHeightMm: Float,
        marginMm: Float
    ): List<ComposerImageObject> {
        val eligible = selected.filter { it.isVisible && !it.isLocked }
        if (eligible.isEmpty()) return selected

        val useSelectionBounds = mode == RelativeAlignMode.TO_SELECTION && eligible.size >= 2
        val refBounds = if (useSelectionBounds) {
            computeGroupVisualBoundsMm(eligible)
        } else {
            val inset = if (toMargins) marginMm else 0f
            ObjectVisualBoundsMm(
                left = inset,
                top = inset,
                right = (pageWidthMm - inset).coerceAtLeast(inset + 1f),
                bottom = (pageHeightMm - inset).coerceAtLeast(inset + 1f)
            )
        }

        val eligibleById = eligible.associate { obj ->
            val vb = computeRotatedStrokeBoundsMm(obj)
            val dx = when (alignType) {
                GroupAlignType.LEFT -> refBounds.left - vb.left
                GroupAlignType.CENTER_H -> refBounds.centerX - vb.centerX
                GroupAlignType.RIGHT -> refBounds.right - vb.right
                GroupAlignType.TOP, GroupAlignType.CENTER_V, GroupAlignType.BOTTOM -> 0f
            }
            val dy = when (alignType) {
                GroupAlignType.TOP -> refBounds.top - vb.top
                GroupAlignType.CENTER_V -> refBounds.centerY - vb.centerY
                GroupAlignType.BOTTOM -> refBounds.bottom - vb.bottom
                GroupAlignType.LEFT, GroupAlignType.CENTER_H, GroupAlignType.RIGHT -> 0f
            }
            obj.id to obj.copy(xMm = obj.xMm + dx, yMm = obj.yMm + dy)
        }
        return selected.map { eligibleById[it.id] ?: it }
    }

    fun applyRelativeExtraAction(
        selected: List<ComposerImageObject>,
        primaryId: String?,
        action: RelativeExtraAction,
        mode: RelativeAlignMode,
        toMargins: Boolean,
        pageWidthMm: Float,
        pageHeightMm: Float,
        marginMm: Float,
        allowOverflow: Boolean
    ): List<ComposerImageObject> {
        val eligible = selected.filter { it.isVisible && !it.isLocked }
        if (eligible.isEmpty()) return selected

        val byId: Map<String, ComposerImageObject> = when (action) {
            RelativeExtraAction.CENTER_BOTH -> {
                val inset = if (toMargins) marginMm else 0f
                val targetCx = pageWidthMm / 2f
                val targetCy = pageHeightMm / 2f
                if (mode == RelativeAlignMode.TO_SELECTION && eligible.size >= 2) {
                    val group = computeGroupVisualBoundsMm(eligible)
                    val dx = targetCx - group.centerX
                    val dy = targetCy - group.centerY
                    eligible.associate { obj -> obj.id to obj.copy(xMm = obj.xMm + dx, yMm = obj.yMm + dy) }
                } else {
                    eligible.associate { obj ->
                        val vb = computeRotatedStrokeBoundsMm(obj)
                        val dx = targetCx - vb.centerX
                        val dy = targetCy - vb.centerY
                        val candidate = obj.copy(xMm = obj.xMm + dx, yMm = obj.yMm + dy)
                        if (!toMargins || allowOverflow) {
                            obj.id to candidate
                        } else {
                            // Ensure inside margins only if smaller than inner box
                            val maxW = pageWidthMm - inset * 2f
                            val maxH = pageHeightMm - inset * 2f
                            if (vb.width <= maxW && vb.height <= maxH) {
                                obj.id to candidate
                            } else {
                                obj.id to candidate
                            }
                        }
                    }
                }
            }

            RelativeExtraAction.DISTRIBUTE_H -> {
                if (eligible.size < 3) return selected
                val sorted = eligible.sortedBy { computeRotatedStrokeBoundsMm(it).centerX }
                val boundsList = sorted.map { computeRotatedStrokeBoundsMm(it) }
                val firstLeft = boundsList.first().left
                val lastRight = boundsList.last().right
                val totalSpan = lastRight - firstLeft
                val totalWidths = boundsList.sumOf { it.width.toDouble() }.toFloat()
                val gap = (totalSpan - totalWidths) / (sorted.size - 1)
                var cursorLeft = firstLeft
                sorted.mapIndexed { idx, obj ->
                    val vb = boundsList[idx]
                    val targetLeft = if (idx == 0) {
                        firstLeft
                    } else if (idx == sorted.lastIndex) {
                        lastRight - vb.width
                    } else {
                        cursorLeft
                    }
                    val dx = targetLeft - vb.left
                    cursorLeft = targetLeft + vb.width + gap
                    obj.id to obj.copy(xMm = obj.xMm + dx)
                }.toMap()
            }

            RelativeExtraAction.DISTRIBUTE_V -> {
                if (eligible.size < 3) return selected
                val sorted = eligible.sortedBy { computeRotatedStrokeBoundsMm(it).centerY }
                val boundsList = sorted.map { computeRotatedStrokeBoundsMm(it) }
                val firstTop = boundsList.first().top
                val lastBottom = boundsList.last().bottom
                val totalSpan = lastBottom - firstTop
                val totalHeights = boundsList.sumOf { it.height.toDouble() }.toFloat()
                val gap = (totalSpan - totalHeights) / (sorted.size - 1)
                var cursorTop = firstTop
                sorted.mapIndexed { idx, obj ->
                    val vb = boundsList[idx]
                    val targetTop = if (idx == 0) {
                        firstTop
                    } else if (idx == sorted.lastIndex) {
                        lastBottom - vb.height
                    } else {
                        cursorTop
                    }
                    val dy = targetTop - vb.top
                    cursorTop = targetTop + vb.height + gap
                    obj.id to obj.copy(yMm = obj.yMm + dy)
                }.toMap()
            }

            RelativeExtraAction.SAME_SIZE -> {
                if (eligible.size < 2) return selected
                val ref = eligible.find { it.id == primaryId } ?: eligible.last()
                val targetW = ref.widthMm
                val targetH = ref.heightMm
                eligible.associate { obj ->
                    val (nx, ny) = clampPositionToPage(
                        xMm = obj.centerXMm - targetW / 2f,
                        yMm = obj.centerYMm - targetH / 2f,
                        widthMm = targetW,
                        heightMm = targetH,
                        pageWidthMm = pageWidthMm,
                        pageHeightMm = pageHeightMm,
                        allowOverflow = allowOverflow
                    )
                    obj.id to obj.copy(xMm = nx, yMm = ny, widthMm = targetW, heightMm = targetH)
                }
            }
        }
        return selected.map { byId[it.id] ?: it }
    }

    fun createDefaultPlacedObject(
        sourcePath: String,
        displayName: String,
        widthPx: Int,
        heightPx: Int,
        indexOffset: Int,
        zIndex: Int,
        pageWidthMm: Float,
        pageHeightMm: Float,
        marginMm: Float
    ): ComposerImageObject {
        val safeW = widthPx.coerceAtLeast(100)
        val safeH = heightPx.coerceAtLeast(100)
        val aspect = (safeW.toFloat() / safeH).coerceIn(0.2f, 5f)
        val maxBoxW = (pageWidthMm - marginMm * 2f) * 0.65f
        val maxBoxH = (pageHeightMm - marginMm * 2f) * 0.55f
        val scale = min(maxBoxW / aspect, maxBoxH)
        val wMm = (aspect * scale).coerceAtLeast(PageComposerConstants.MIN_SIZE_MM)
        val hMm = scale.coerceAtLeast(PageComposerConstants.MIN_SIZE_MM)
        val step = (indexOffset % 5) * 6f
        val (x, y) = clampPositionToPage(
            xMm = ((pageWidthMm - wMm) / 2f) + step - 12f,
            yMm = ((pageHeightMm - hMm) / 2f) + step - 12f,
            widthMm = wMm,
            heightMm = hMm,
            pageWidthMm = pageWidthMm,
            pageHeightMm = pageHeightMm,
            allowOverflow = false
        )
        return ComposerImageObject(
            sourcePath = sourcePath,
            displayName = displayName,
            sourceWidthPx = safeW,
            sourceHeightPx = safeH,
            xMm = x,
            yMm = y,
            widthMm = wMm,
            heightMm = hMm,
            zIndex = zIndex
        )
    }

    fun createDefaultTextObject(
        textData: ComposerTextData,
        indexOffset: Int,
        zIndex: Int,
        pageWidthMm: Float,
        pageHeightMm: Float,
        marginMm: Float
    ): ComposerImageObject {
        val usableW = (pageWidthMm - marginMm * 2f).coerceAtLeast(48f)
        val usableH = (pageHeightMm - marginMm * 2f).coerceAtLeast(48f)
        val wMm = (usableW * 0.72f).coerceIn(55f, usableW)
        val lineCount = textData.text.trim().lines().size.coerceAtLeast(1)
        val fontMm = (textData.fontSizePt * PageComposerConstants.MM_PER_INCH) / 72f
        val estimatedWrappedLines = max(
            lineCount,
            ceil(textData.text.trim().length.coerceAtLeast(1) * fontMm * 0.55f / (wMm - textData.paddingMm * 2f).coerceAtLeast(16f)).toInt()
        )
        val hMm = (estimatedWrappedLines * fontMm * 1.45f + textData.paddingMm * 2f + 10f)
            .coerceIn(22f, usableH * 0.65f)
        val step = (indexOffset % 5) * 6f
        val (x, y) = clampPositionToPage(
            xMm = ((pageWidthMm - wMm) / 2f) + step - 12f,
            yMm = ((pageHeightMm - hMm) / 2f) + step - 12f,
            widthMm = wMm,
            heightMm = hMm,
            pageWidthMm = pageWidthMm,
            pageHeightMm = pageHeightMm,
            allowOverflow = false
        )
        val displayTitle = textData.text.trim().lineSequence().firstOrNull()?.take(26).orEmpty().ifBlank { "Text" }
        return ComposerImageObject(
            sourcePath = "",
            displayName = displayTitle,
            sourceWidthPx = 1200,
            sourceHeightPx = 600,
            xMm = x,
            yMm = y,
            widthMm = wMm,
            heightMm = hMm,
            lockAspectRatio = false,
            zIndex = zIndex,
            layerType = ComposerLayerType.TEXT,
            textData = textData
        )
    }

    fun buildAutoStackPages(
        allObjects: List<ComposerImageObject>,
        layout: AutoStackLayout,
        landscape: Boolean,
        marginMm: Float = PageComposerConstants.DEFAULT_MARGIN_MM,
        gapMm: Float = 6f
    ): List<ComposerPage> {
        if (allObjects.isEmpty()) return listOf(ComposerPage())
        val (pageW, pageH) = pageDimensionsMm(landscape)
        val usableW = (pageW - marginMm * 2f).coerceAtLeast(40f)
        val usableH = (pageH - marginMm * 2f).coerceAtLeast(40f)

        val slotsPerPage: Int
        val computeSlotRects: (Int) -> List<List<Float>> = { _ ->
            when (layout) {
                AutoStackLayout.SINGLE_CENTER -> listOf(listOf(marginMm, marginMm, usableW, usableH))
                AutoStackLayout.TWO_VERTICAL -> {
                    val slotH = (usableH - gapMm) / 2f
                    listOf(
                        listOf(marginMm, marginMm, usableW, slotH),
                        listOf(marginMm, marginMm + slotH + gapMm, usableW, slotH)
                    )
                }
                AutoStackLayout.TWO_HORIZONTAL -> {
                    val slotW = (usableW - gapMm) / 2f
                    listOf(
                        listOf(marginMm, marginMm, slotW, usableH),
                        listOf(marginMm + slotW + gapMm, marginMm, slotW, usableH)
                    )
                }
                AutoStackLayout.GRID_4 -> {
                    val slotW = (usableW - gapMm) / 2f
                    val slotH = (usableH - gapMm) / 2f
                    listOf(
                        listOf(marginMm, marginMm, slotW, slotH),
                        listOf(marginMm + slotW + gapMm, marginMm, slotW, slotH),
                        listOf(marginMm, marginMm + slotH + gapMm, slotW, slotH),
                        listOf(marginMm + slotW + gapMm, marginMm + slotH + gapMm, slotW, slotH)
                    )
                }
                AutoStackLayout.GRID_6 -> {
                    val slotW = (usableW - gapMm) / 2f
                    val slotH = (usableH - gapMm * 2f) / 3f
                    val list = mutableListOf<List<Float>>()
                    for (r in 0..2) {
                        for (c in 0..1) {
                            list.add(
                                listOf(
                                    marginMm + c * (slotW + gapMm),
                                    marginMm + r * (slotH + gapMm),
                                    slotW,
                                    slotH
                                )
                            )
                        }
                    }
                    list
                }
                AutoStackLayout.COLLAGE_FEATURED -> {
                    val topH = usableH * 0.56f
                    val botH = usableH - topH - gapMm
                    val botW = (usableW - gapMm) / 2f
                    listOf(
                        listOf(marginMm, marginMm, usableW, topH),
                        listOf(marginMm, marginMm + topH + gapMm, botW, botH),
                        listOf(marginMm + botW + gapMm, marginMm + topH + gapMm, botW, botH)
                    )
                }
            }
        }
        slotsPerPage = when (layout) {
            AutoStackLayout.SINGLE_CENTER -> 1
            AutoStackLayout.TWO_VERTICAL, AutoStackLayout.TWO_HORIZONTAL -> 2
            AutoStackLayout.COLLAGE_FEATURED -> 3
            AutoStackLayout.GRID_4 -> 4
            AutoStackLayout.GRID_6 -> 6
        }

        val pageCount = ceil(allObjects.size.toFloat() / slotsPerPage).toInt().coerceAtLeast(1)
        val resultPages = mutableListOf<ComposerPage>()
        for (p in 0 until pageCount) {
            val chunk = allObjects.drop(p * slotsPerPage).take(slotsPerPage)
            val rects = computeSlotRects(chunk.size)
            val placed = chunk.mapIndexed { idx, obj ->
                val rect = rects[idx]
                val sx = rect[0]
                val sy = rect[1]
                val sw = rect[2]
                val sh = rect[3]
                val aspect = if (obj.layerType == ComposerLayerType.TEXT) {
                    (obj.widthMm / obj.heightMm.coerceAtLeast(1f)).coerceIn(0.2f, 8f)
                } else {
                    val effW = obj.sourceWidthPx * obj.crop.widthFraction
                    val effH = obj.sourceHeightPx * obj.crop.heightFraction
                    (effW / effH.coerceAtLeast(1f)).coerceIn(0.1f, 10f)
                }
                val scale = min(sw / aspect, sh)
                val w = (aspect * scale).coerceAtLeast(PageComposerConstants.MIN_SIZE_MM)
                val h = scale.coerceAtLeast(PageComposerConstants.MIN_SIZE_MM)
                obj.copy(
                    xMm = sx + (sw - w) / 2f,
                    yMm = sy + (sh - h) / 2f,
                    widthMm = w,
                    heightMm = h,
                    rotationDegrees = 0f,
                    zIndex = idx
                )
            }
            resultPages.add(ComposerPage(images = placed))
        }
        return resultPages
    }
}
