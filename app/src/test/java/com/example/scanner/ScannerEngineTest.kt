package com.example.scanner

import com.example.scanner.model.AspectPreset
import com.example.scanner.model.ScanCorner
import com.example.scanner.model.ScanQuad
import com.example.scanner.perspective.PerspectiveTransformEngine
import org.junit.Assert.assertEquals
import org.junit.Test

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
        // Old (0.1, 0.8) -> (1 - 0.8, 0.1) = (0.2, 0.1) which becomes topLeft
        assertEquals(0.2f, rotated.topLeft.x, 0.001f)
        assertEquals(0.1f, rotated.topLeft.y, 0.001f)
        assertEquals(0.8f, rotated.bottomRight.x, 0.001f)
        assertEquals(0.9f, rotated.bottomRight.y, 0.001f)
    }

    @Test
    fun `aspect presets define expected paper ratios`() {
        assertEquals(null, AspectPreset.AUTO.ratioWidthOverHeight)
        assertEquals(210f / 297f, AspectPreset.A4.ratioWidthOverHeight!!, 0.001f)
        assertEquals(8.5f / 11f, AspectPreset.LETTER.ratioWidthOverHeight!!, 0.001f)
    }
}
