package com.example.watermark

import org.junit.Assert.assertTrue
import org.junit.Test

class WatermarkGeometryTest {

    @Test
    fun computeTopLeftCanvasBox_placesPillBottomRightWithinBoundsAcrossPaperSizes() {
        for (paper in WatermarkPaperSize.entries) {
            for (landscape in listOf(false, true)) {
                val (wMm, hMm) = paper.dimensionsMm(landscape)
                val dpi = 300f
                val canvasW = (wMm / 25.4f) * dpi
                val canvasH = (hMm / 25.4f) * dpi

                val box = WatermarkGeometry.computeTopLeftCanvasBox(
                    canvasWidth = canvasW,
                    canvasHeight = canvasH,
                    physicalWidthMm = wMm,
                    dpi = dpi
                )

                assertTrue("Inset left check failed for $paper landscape=$landscape", box.left > 0f)
                assertTrue("Inset top check failed for $paper landscape=$landscape", box.top > 0f)
                assertTrue("Right margin check failed for $paper landscape=$landscape", box.right < canvasW)
                assertTrue("Bottom margin check failed for $paper landscape=$landscape", box.bottom < canvasH)
                assertTrue(
                    "Max 30% page width check failed for $paper landscape=$landscape",
                    box.width <= canvasW * WatermarkGeometry.MAX_PAGE_WIDTH_FRACTION + 0.01f
                )
                assertTrue(
                    "Min 90px at 300 DPI check failed for $paper landscape=$landscape: ${box.width}",
                    box.width >= WatermarkGeometry.MIN_PILL_WIDTH_AT_300DPI_PX
                )
            }
        }
    }

    @Test
    fun computePdfBottomLeftBox_respectsPdfBoundsAndBottomRightPlacement() {
        val sizesPt = listOf(
            595.28f to 841.89f, // A4 portrait
            841.89f to 595.28f, // A4 landscape
            612f to 792f        // US Letter portrait
        )
        for ((wPt, hPt) in sizesPt) {
            val box = WatermarkGeometry.computePdfBottomLeftBox(wPt, hPt)
            assertTrue(box.left > wPt * 0.5f)
            assertTrue(box.right < wPt)
            assertTrue(box.insetY > 0f)
            assertTrue(box.height > 8f && box.height < hPt * 0.1f)
            assertTrue(box.width <= wPt * WatermarkGeometry.MAX_PAGE_WIDTH_FRACTION + 0.01f)
        }
    }
}
