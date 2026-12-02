package com.example.watermark

enum class WatermarkPaperSize(val shortMm: Float, val longMm: Float) {
    A5(148f, 210f),
    A4(210f, 297f),
    LETTER(215.9f, 279.4f),
    A3(297f, 420f);

    fun dimensionsMm(landscape: Boolean): Pair<Float, Float> =
        if (landscape) longMm to shortMm else shortMm to longMm
}

data class WatermarkBox(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val cornerRadius: Float,
    val insetX: Float,
    val insetY: Float,
    val paddingX: Float,
    val paddingY: Float,
    val logoSize: Float,
    val gap: Float,
    val textSize: Float
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

/**
 * Pure-Kotlin proportional geometry calculator for the bottom-right "Made in Paperly" pill.
 * Scales smoothly across A5 / A4 / Letter / A3 (portrait & landscape) as well as pixel bitmaps
 * and PDF points, enforcing minimum 90 px at 300 DPI (or equivalent physical size) and max 30% width.
 */
object WatermarkGeometry {

    const val A4_WIDTH_MM = 210f
    const val BASE_PILL_WIDTH_FRACTION_OF_A4 = 0.22f // ~22% of A4 width (46.2 mm)
    const val BASE_INSET_MM = 4.0f
    const val MAX_PAGE_WIDTH_FRACTION = 0.30f
    const val MIN_PILL_WIDTH_AT_300DPI_PX = 90f
    private const val A4_WIDTH_AT_300DPI_PX = 2480f
    private const val PILL_ASPECT_HEIGHT_TO_WIDTH = 0.225f

    /**
     * Computes pill bounds in top-left origin coordinate space of [canvasWidth] x [canvasHeight]
     * (used by Android Bitmap Canvas exports & Compose live preview stages).
     *
     * @param physicalWidthMm Known physical width in mm if available; defaults to proportional mapping.
     * @param dpi Optional DPI override; if null, infers pixel scale relative to 2480 px 300-DPI width.
     */
    fun computeTopLeftCanvasBox(
        canvasWidth: Float,
        canvasHeight: Float,
        physicalWidthMm: Float? = null,
        dpi: Float? = null
    ): WatermarkBox {
        val safeW = canvasWidth.coerceAtLeast(1f)
        val safeH = canvasHeight.coerceAtLeast(1f)

        val effectiveMmWidth = physicalWidthMm?.takeIf { it > 10f } ?: A4_WIDTH_MM
        val rawWidthFromPhysical = if (physicalWidthMm != null && physicalWidthMm > 10f) {
            // Scale proportionally with paper width (~22% at 210mm A4), using sqrt damping so A3/A5 feel balanced
            val targetA4Mm = A4_WIDTH_MM * BASE_PILL_WIDTH_FRACTION_OF_A4
            val scaleFactor = (effectiveMmWidth / A4_WIDTH_MM).coerceIn(0.75f, 1.45f)
            val pillMm = targetA4Mm * (0.65f + 0.35f * scaleFactor)
            safeW * (pillMm / effectiveMmWidth)
        } else {
            // Bitmap without physical mm size (e.g. cropped camera photo): use 22% of shorter side's A4-like proportion
            val refShort = minOf(safeW, safeH)
            refShort * BASE_PILL_WIDTH_FRACTION_OF_A4 * (safeW / refShort).coerceAtMost(1.2f)
        }

        // Scale the 90px minimum floor cleanly for screen preview canvases vs 300-DPI export canvases
        val minWidthPx = when {
            dpi != null && dpi >= 250f -> MIN_PILL_WIDTH_AT_300DPI_PX
            safeW >= 1800f -> MIN_PILL_WIDTH_AT_300DPI_PX
            else -> maxOf(16f, safeW * (MIN_PILL_WIDTH_AT_300DPI_PX / A4_WIDTH_AT_300DPI_PX))
        }
        val maxWidthPx = safeW * MAX_PAGE_WIDTH_FRACTION
        val pillWidth = rawWidthFromPhysical.coerceIn(minWidthPx, maxOf(minWidthPx, maxWidthPx))
        val pillHeight = (pillWidth * PILL_ASPECT_HEIGHT_TO_WIDTH).coerceAtLeast(10f)

        val insetFromEdge = if (physicalWidthMm != null && physicalWidthMm > 10f) {
            (safeW * (BASE_INSET_MM / physicalWidthMm)).coerceIn(4f, safeW * 0.05f)
        } else {
            (safeW * (BASE_INSET_MM / A4_WIDTH_MM)).coerceIn(4f, safeW * 0.05f)
        }

        val left = (safeW - insetFromEdge - pillWidth).coerceAtLeast(2f)
        val top = (safeH - insetFromEdge - pillHeight).coerceAtLeast(2f)

        val padY = pillHeight * 0.19f
        val logoSz = (pillHeight - padY * 2f).coerceAtLeast(6f)
        val padX = pillHeight * 0.28f
        val gap = pillHeight * 0.22f
        val textSize = logoSz * 0.66f

        return WatermarkBox(
            left = left,
            top = top,
            width = pillWidth,
            height = pillHeight,
            cornerRadius = pillHeight * 0.5f,
            insetX = insetFromEdge,
            insetY = insetFromEdge,
            paddingX = padX,
            paddingY = padY,
            logoSize = logoSz,
            gap = gap,
            textSize = textSize
        )
    }

    /**
     * Computes pill bounds in PDF bottom-left origin point space (1 pt = 1/72 inch, 1 mm = 2.8346457 pt).
     */
    fun computePdfBottomLeftBox(
        pageWidthPt: Float,
        pageHeightPt: Float
    ): WatermarkBox {
        val mmWidth = (pageWidthPt / 72f) * 25.4f
        val topLeftEquiv = computeTopLeftCanvasBox(
            canvasWidth = pageWidthPt,
            canvasHeight = pageHeightPt,
            physicalWidthMm = mmWidth,
            dpi = 72f
        )
        // PDF Y=0 is at the bottom edge, so bottom = insetY, top = insetY + height
        return topLeftEquiv.copy(
            top = topLeftEquiv.insetY
        )
    }
}
