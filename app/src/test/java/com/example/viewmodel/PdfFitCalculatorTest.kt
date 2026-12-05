package com.example.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfFitCalculatorTest {

    @Test
    fun fitWidthFillsViewportWidthWithGuttersOnTallViewport() {
        val portraitA4 = PdfPageGeometry(widthPt = 595f, heightPt = 842f, baseRotationDeg = 0)
        val vpW = 400f
        val vpH = 800f

        val size = PdfFitCalculator.computeDisplaySizeDp(
            geometry = portraitA4,
            fitMode = PdfFitMode.FIT_WIDTH,
            viewportWidthDp = vpW,
            viewportHeightDp = vpH
        )

        val expectedWidth = vpW - 2f * PdfFitCalculator.DEFAULT_GUTTER_DP // 384dp
        assertEquals(expectedWidth, size.widthDp, 0.05f)
        assertEquals(expectedWidth * (842f / 595f), size.heightDp, 0.2f)
        assertEquals(1f, size.relativeToFitWidth, 0.01f)
    }

    @Test
    fun fitPageShrinksTallPageToFitEntireHeightInShortViewport() {
        val portraitA4 = PdfPageGeometry(widthPt = 595f, heightPt = 842f, baseRotationDeg = 0)
        val vpW = 400f
        val vpH = 420f

        val fitPage = PdfFitCalculator.computeDisplaySizeDp(
            geometry = portraitA4,
            fitMode = PdfFitMode.FIT_PAGE,
            viewportWidthDp = vpW,
            viewportHeightDp = vpH
        )
        val fitWidth = PdfFitCalculator.computeDisplaySizeDp(
            geometry = portraitA4,
            fitMode = PdfFitMode.FIT_WIDTH,
            viewportWidthDp = vpW,
            viewportHeightDp = vpH
        )

        val availH = vpH - 2f * PdfFitCalculator.DEFAULT_GUTTER_DP // 404dp
        assertEquals(availH, fitPage.heightDp, 0.05f)
        assertTrue(fitPage.widthDp < fitWidth.widthDp)
        assertTrue(fitPage.relativeToFitWidth < 1f)
    }

    @Test
    fun rotationSwapsEffectiveDimensionsForFitCalculation() {
        val a4 = PdfPageGeometry(widthPt = 595f, heightPt = 842f, baseRotationDeg = 90)
        val (effW, effH) = PdfFitCalculator.effectiveDimensionsPt(a4, extraRotationDeg = 0)

        assertEquals(842f, effW, 0.01f)
        assertEquals(595f, effH, 0.01f)

        val landscapeFit = PdfFitCalculator.computeDisplaySizeDp(
            geometry = a4,
            fitMode = PdfFitMode.FIT_PAGE,
            viewportWidthDp = 400f,
            viewportHeightDp = 700f
        )
        assertEquals(384f, landscapeFit.widthDp, 0.05f)
        assertTrue(landscapeFit.heightDp < landscapeFit.widthDp)
    }

    @Test
    fun customZoomScalesRelativeToFitWidth() {
        val letter = PdfPageGeometry(widthPt = 612f, heightPt = 792f)
        val custom = PdfFitCalculator.computeDisplaySizeDp(
            geometry = letter,
            fitMode = PdfFitMode.CUSTOM,
            viewportWidthDp = 400f,
            viewportHeightDp = 800f,
            customZoomScale = 2f
        )
        assertEquals(384f * 2f, custom.widthDp, 0.1f)
        assertEquals(2f, custom.relativeToFitWidth, 0.01f)
    }
}
