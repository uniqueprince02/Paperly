package com.example.viewmodel

import kotlin.math.min
import kotlin.math.roundToInt

enum class PdfFitMode {
    FIT_WIDTH,
    FIT_PAGE,
    CUSTOM
}

data class PdfPageGeometry(
    val widthPt: Float,
    val heightPt: Float,
    val baseRotationDeg: Int = 0
)

data class PdfPageDisplaySizeDp(
    val widthDp: Float,
    val heightDp: Float,
    val scaleFactor: Float,
    val relativeToFitWidth: Float
)

object PdfFitCalculator {

    const val DEFAULT_GUTTER_DP = 8f

    fun effectiveDimensionsPt(
        geometry: PdfPageGeometry?,
        extraRotationDeg: Int = 0
    ): Pair<Float, Float> {
        val w = (geometry?.widthPt ?: 595f).coerceAtLeast(1f)
        val h = (geometry?.heightPt ?: 842f).coerceAtLeast(1f)
        val totalRot = (((geometry?.baseRotationDeg ?: 0) + extraRotationDeg) % 360 + 360) % 360
        return if (totalRot == 90 || totalRot == 270) {
            h to w
        } else {
            w to h
        }
    }

    fun computeDisplaySizeDp(
        geometry: PdfPageGeometry?,
        fitMode: PdfFitMode,
        viewportWidthDp: Float,
        viewportHeightDp: Float,
        gutterDp: Float = DEFAULT_GUTTER_DP,
        customZoomScale: Float = 1f,
        extraRotationDeg: Int = 0
    ): PdfPageDisplaySizeDp {
        val (effW, effH) = effectiveDimensionsPt(geometry, extraRotationDeg)
        val availW = (viewportWidthDp - 2f * gutterDp).coerceAtLeast(48f)
        val availH = (viewportHeightDp - 2f * gutterDp).coerceAtLeast(48f)

        val fitWidthScale = availW / effW
        val fitPageScale = min(availW / effW, availH / effH)

        val scale = when (fitMode) {
            PdfFitMode.FIT_WIDTH -> fitWidthScale
            PdfFitMode.FIT_PAGE -> fitPageScale
            PdfFitMode.CUSTOM -> (fitWidthScale * customZoomScale.coerceIn(0.35f, 4f))
        }

        val rel = (scale / fitWidthScale.coerceAtLeast(1e-5f)).coerceAtLeast(0.1f)
        return PdfPageDisplaySizeDp(
            widthDp = (effW * scale).coerceAtLeast(32f),
            heightDp = (effH * scale).coerceAtLeast(32f),
            scaleFactor = scale,
            relativeToFitWidth = rel
        )
    }

    fun targetBitmapWidthPx(pageWidthDp: Float, density: Float): Int {
        val rawPx = (pageWidthDp * density.coerceAtLeast(1f)).roundToInt()
        // Quantize to 256px resolution tiers so continuous pinch-to-zoom smoothly scales the
        // existing bitmap without constant cache churn or re-render stalls.
        val bucketed = ((rawPx + 128) / 256) * 256
        return bucketed.coerceIn(512, 2400)
    }
}
