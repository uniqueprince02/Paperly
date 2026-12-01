package com.example.scanner

import com.example.scanner.detection.DocumentEdgeDetector
import com.example.scanner.model.AspectPreset
import com.example.scanner.model.ScanCorner
import com.example.scanner.model.ScanObjectType
import com.example.scanner.model.ScanQuad
import com.example.scanner.perspective.PerspectiveTransformEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class ScannerEngineTest {

    @Test
    fun `fromUnordered orders corners clockwise from top-left`() {
        val shuffled = listOf(
            ScanCorner(0.85f, 0.90f), // BR
            ScanCorner(0.10f, 0.15f), // TL
            ScanCorner(0.12f, 0.88f), // BL
            ScanCorner(0.88f, 0.12f)  // TR
        )
        val quad = ScanQuad.fromUnordered(shuffled)
        assertEquals(0.10f, quad.topLeft.x, 0.001f)
        assertEquals(0.15f, quad.topLeft.y, 0.001f)
        assertEquals(0.88f, quad.topRight.x, 0.001f)
        assertEquals(0.12f, quad.topRight.y, 0.001f)
        assertEquals(0.85f, quad.bottomRight.x, 0.001f)
        assertEquals(0.90f, quad.bottomRight.y, 0.001f)
        assertEquals(0.12f, quad.bottomLeft.x, 0.001f)
        assertEquals(0.88f, quad.bottomLeft.y, 0.001f)
    }

    @Test
    fun `rotateQuad90Cw preserves normalized corner alignment`() {
        val engine = PerspectiveTransformEngine()
        val quad = ScanQuad(
            topLeft = ScanCorner(0.1f, 0.2f),
            topRight = ScanCorner(0.9f, 0.2f),
            bottomRight = ScanCorner(0.9f, 0.8f),
            bottomLeft = ScanCorner(0.1f, 0.8f)
        )
        val rotated = engine.rotateQuad90Cw(quad)
        assertEquals(0.2f, rotated.topLeft.x, 0.001f)
        assertEquals(0.1f, rotated.topLeft.y, 0.001f)
        assertEquals(0.8f, rotated.bottomRight.x, 0.001f)
        assertEquals(0.9f, rotated.bottomRight.y, 0.001f)
    }

    @Test
    fun `aspect presets define expected paper and book ratios`() {
        assertEquals(null, AspectPreset.AUTO.ratioWidthOverHeight)
        assertEquals(210f / 297f, AspectPreset.A4.ratioWidthOverHeight!!, 0.001f)
        assertEquals(155f / 235f, AspectPreset.BOOK.ratioWidthOverHeight!!, 0.001f)
        assertEquals(8.5f / 11f, AspectPreset.LETTER.ratioWidthOverHeight!!, 0.001f)
        assertEquals(85.6f / 53.98f, AspectPreset.ID_CARD.ratioWidthOverHeight!!, 0.001f)
    }

    @Test
    fun `detects white A4 document on dark desk and classifies as DOCUMENT`() {
        val w = 180
        val h = 240
        val gray = IntArray(w * h) { 34 }

        // A4 sheet roughly 112 x 158 centered slightly offset
        val x0 = 34; val x1 = 146
        val y0 = 38; val y1 = 196
        for (y in y0..y1) {
            for (x in x0..x1) {
                gray[y * w + x] = 228
            }
        }
        // Subtle text rows inside document
        for (ty in (y0 + 18)..(y1 - 24) step 12) {
            for (x in (x0 + 12)..(x1 - 14)) {
                if ((x % 7) < 5) gray[ty * w + x] = 72
            }
        }

        val detector = DocumentEdgeDetector()
        val res = detector.detectFromGrayBuffer(gray, w, h)
        assertNotNull("Expected quad for A4 document", res.quad)
        val q = res.quad!!
        assertEquals(ScanObjectType.DOCUMENT, res.objectType)
        assertTrue("Top edge near y0=${y0.toFloat() / h}, got ${q.topLeft.y}", abs(q.topLeft.y - y0.toFloat() / (h - 1)) < 0.06f)
        assertTrue("Bottom edge near y1=${y1.toFloat() / h}, got ${q.bottomLeft.y}", abs(q.bottomLeft.y - y1.toFloat() / (h - 1)) < 0.06f)
        assertTrue("Left edge near x0=${x0.toFloat() / w}, got ${q.topLeft.x}", abs(q.topLeft.x - x0.toFloat() / (w - 1)) < 0.06f)
        assertTrue("Right edge near x1=${x1.toFloat() / w}, got ${q.topRight.x}", abs(q.topRight.x - x1.toFloat() / (w - 1)) < 0.06f)
    }

    @Test
    fun `book cover with internal horizon graphic and flash glare locks onto full outer cover as BOOK`() {
        val w = 180
        val h = 240
        val gray = IntArray(w * h) { 30 }

        // Notebook/book cover filling [22..154, 28..208] -> ~132x180 (ratio 0.733)
        val x0 = 22; val x1 = 154
        val y0 = 28; val y1 = 208
        for (y in y0..y1) {
            for (x in x0..x1) {
                gray[y * w + x] = when {
                    y < 102 -> 205 // Cream header region
                    y in 102..156 -> 68 // Dark building photo horizon band in middle (the screenshot distractor!)
                    else -> 125 // Lower printed band
                }
            }
        }
        // Strong internal horizontal box border around the building photo & bold title block
        for (x in x0 + 10..x1 - 10) {
            gray[102 * w + x] = 28
            gray[156 * w + x] = 28
        }
        // Bright flash glare circle inside the photo band
        val glareCx = 90f; val glareCy = 128f
        for (y in 114..142) {
            for (x in 76..104) {
                if (hypot(x - glareCx, y - glareCy) <= 10f) {
                    gray[y * w + x] = 252
                }
            }
        }

        val detector = DocumentEdgeDetector()
        val res = detector.detectFromGrayBuffer(gray, w, h)
        assertNotNull("Expected quad for full book cover", res.quad)
        val q = res.quad!!
        // Must frame the OUTER book height (~0.75 of image height), NOT collapse to the inner 0.23 horizon slice!
        val detectedHeight = ((q.bottomLeft.y - q.topLeft.y) + (q.bottomRight.y - q.topRight.y)) * 0.5f
        val expectedHeight = (y1 - y0).toFloat() / (h - 1)
        assertTrue(
            "Expected full outer book cover height ~${expectedHeight}, got $detectedHeight ($q)",
            detectedHeight > 0.62f
        )
        assertTrue("Expected left edge near x0, got ${q.topLeft.x}", abs(q.topLeft.x - x0.toFloat() / (w - 1)) < 0.08f)
        assertEquals(ScanObjectType.BOOK, res.objectType)
    }

    @Test
    fun `detects compact horizontal ID card and classifies as ID_CARD`() {
        val w = 180
        val h = 240
        val gray = IntArray(w * h) { 36 }

        // Card: width=108, height=68 -> short/long = 0.630, areaFrac = (108*68)/(180*240) = 0.17 (failed old 0.20 cutoff!)
        val x0 = 36; val x1 = 144
        val y0 = 86; val y1 = 154
        for (y in y0..y1) {
            for (x in x0..x1) {
                gray[y * w + x] = when {
                    y < y0 + 14 -> 92 // Header stripe
                    x in (x0 + 8)..(x0 + 34) && y in (y0 + 18)..(y1 - 12) -> 108 // ID photo box
                    else -> 218
                }
            }
        }

        val detector = DocumentEdgeDetector()
        val res = detector.detectFromGrayBuffer(gray, w, h)
        assertNotNull("Expected compact ID Card quad", res.quad)
        val q = res.quad!!
        assertTrue("Expected ID card top edge near y0=${y0.toFloat() / (h - 1)}, got ${q.topLeft.y}", abs(q.topLeft.y - y0.toFloat() / (h - 1)) < 0.06f)
        assertEquals(ScanObjectType.ID_CARD, res.objectType)
    }

    @Test
    fun `detects open two-page book spread in landscape and classifies as BOOK`() {
        val w = 240
        val h = 180
        val gray = IntArray(w * h) { 34 }

        // Open landscape book spread [24..216, 22..156] -> 192x134 with darker central spine gutter
        val x0 = 24; val x1 = 216
        val y0 = 22; val y1 = 156
        val midX = (x0 + x1) / 2
        for (y in y0..y1) {
            for (x in x0..x1) {
                val distSpine = abs(x - midX)
                gray[y * w + x] = when {
                    distSpine <= 3 -> 115
                    distSpine <= 8 -> 168
                    else -> 226
                }
            }
        }
        // Printed paragraphs on both left & right book pages
        for (ty in (y0 + 14)..(y1 - 14) step 9) {
            for (x in (x0 + 10)..(midX - 12)) gray[ty * w + x] = 80
            for (x in (midX + 12)..(x1 - 10)) gray[ty * w + x] = 80
        }

        val detector = DocumentEdgeDetector()
        val res = detector.detectFromGrayBuffer(gray, w, h)
        assertNotNull("Expected open book spread quad", res.quad)
        assertEquals(ScanObjectType.BOOK, res.objectType)
    }

    @Test
    fun `detects elongated receipt and classifies as RECEIPT`() {
        val w = 180
        val h = 240
        val gray = IntArray(w * h) { 32 }

        // Receipt: width=68, height=176 -> ratio ~0.386
        val x0 = 56; val x1 = 124
        val y0 = 30; val y1 = 206
        for (y in y0..y1) {
            for (x in x0..x1) {
                gray[y * w + x] = 232
            }
        }
        for (ty in (y0 + 12)..(y1 - 12) step 10) {
            for (x in (x0 + 6)..(x1 - 6)) {
                gray[ty * w + x] = 85
            }
        }

        val detector = DocumentEdgeDetector()
        val res = detector.detectFromGrayBuffer(gray, w, h)
        assertNotNull("Expected receipt quad", res.quad)
        assertEquals(ScanObjectType.RECEIPT, res.objectType)
    }

    @Test
    fun `ocr keyword refinement upgrades ID cards, books, and receipts accurately`() {
        assertEquals(
            ScanObjectType.ID_CARD,
            DocumentEdgeDetector.refineTypeWithOcrText(
                ScanObjectType.DOCUMENT,
                "GOVERNMENT OF INDIA UNIQUE IDENTIFICATION AUTHORITY DOB 12/04/2001"
            )
        )
        assertEquals(
            ScanObjectType.BOOK,
            DocumentEdgeDetector.refineTypeWithOcrText(
                ScanObjectType.DOCUMENT,
                "GLOBAL ACADEMY OF TECHNOLOGY Affiliated to VTU USN Faculty Incharge Section"
            )
        )
        assertEquals(
            ScanObjectType.RECEIPT,
            DocumentEdgeDetector.refineTypeWithOcrText(
                ScanObjectType.DOCUMENT,
                "TAX INVOICE GSTIN 29ABCDE1234 SUBTOTAL 450.00 GRAND TOTAL 531.00"
            )
        )
    }
}
