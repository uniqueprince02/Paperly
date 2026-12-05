package com.example.scanner

import com.example.scanner.model.CropDragTarget
import com.example.scanner.model.CropState
import com.example.scanner.model.ImageDisplayTransform
import com.example.scanner.model.ImagePoint
import com.example.scanner.model.ScanCorner
import com.example.scanner.model.ScanQuad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScannerCropMathTest {

    private fun fullFrameState(w: Float = 1000f, h: Float = 2000f): CropState =
        CropState.fromNormalizedQuad(
            quad = ScanQuad(
                topLeft = ScanCorner(0f, 0f),
                topRight = ScanCorner(1f, 0f),
                bottomRight = ScanCorner(1f, 1f),
                bottomLeft = ScanCorner(0f, 1f)
            ),
            imageWidthPx = w,
            imageHeightPx = h,
            userEdited = false
        )

    @Test
    fun draggingAllFourCornersOnFullFrameMovesIndependentlyAndClampsBounds() {
        var state = fullFrameState(1000f, 2000f)

        state = state.dragCorner(0, ImagePoint(120f, 240f))
        assertEquals(120f, state.topLeft.x, 0.01f)
        assertEquals(240f, state.topLeft.y, 0.01f)
        assertTrue(state.userEdited)
        // Other corners must remain untouched (free quadrilateral)
        assertEquals(1000f, state.topRight.x, 0.01f)
        assertEquals(0f, state.topRight.y, 0.01f)

        state = state.dragCorner(1, ImagePoint(880f, 310f))
        state = state.dragCorner(2, ImagePoint(910f, 1850f))
        // Drag past negative boundary -> must clamp inside image bounds
        state = state.dragCorner(3, ImagePoint(-80f, 2200f))

        assertEquals(880f, state.topRight.x, 0.01f)
        assertEquals(310f, state.topRight.y, 0.01f)
        assertEquals(910f, state.bottomRight.x, 0.01f)
        assertEquals(1850f, state.bottomRight.y, 0.01f)
        assertEquals(0f, state.bottomLeft.x, 0.01f)
        assertEquals(2000f, state.bottomLeft.y, 0.01f)
    }

    @Test
    fun draggingEdgeMidpointMovesAdjacentEdgeAndPolygonMoveShiftsWholeQuad() {
        var state = fullFrameState(1000f, 1000f)
        // Drag top edge down by 150px
        state = state.dragEdgeMidpoint(edgeIndex = 0, deltaImgX = 0f, deltaImgY = 150f)
        assertEquals(150f, state.topLeft.y, 0.01f)
        assertEquals(150f, state.topRight.y, 0.01f)
        assertEquals(1000f, state.bottomRight.y, 0.01f)

        // Drag bottom edge up by 100px
        state = state.dragEdgeMidpoint(edgeIndex = 2, deltaImgX = 0f, deltaImgY = -100f)
        assertEquals(900f, state.bottomLeft.y, 0.01f)
        assertEquals(900f, state.bottomRight.y, 0.01f)

        // Drag right edge left by 80px
        state = state.dragEdgeMidpoint(edgeIndex = 1, deltaImgX = -80f, deltaImgY = 0f)
        assertEquals(920f, state.topRight.x, 0.01f)
        assertEquals(920f, state.bottomRight.x, 0.01f)

        // Move whole polygon right by 40px and up by 50px
        state = state.movePolygon(deltaImgX = 40f, deltaImgY = -50f)
        assertEquals(40f, state.topLeft.x, 0.01f)
        assertEquals(100f, state.topLeft.y, 0.01f)
        assertEquals(960f, state.bottomRight.x, 0.01f)
        assertEquals(850f, state.bottomRight.y, 0.01f)
    }

    @Test
    fun rotate90CwMapsCropPointsAccuratelyAndAspectLockIsExplicitOnly() {
        val state = CropState(
            topLeft = ImagePoint(100f, 200f),
            topRight = ImagePoint(900f, 200f),
            bottomRight = ImagePoint(900f, 1800f),
            bottomLeft = ImagePoint(100f, 1800f),
            imageWidthPx = 1000f,
            imageHeightPx = 2000f,
            aspectLocked = false
        )
        assertFalse(state.aspectLocked)

        val rotated = state.rotate90Cw()
        assertEquals(2000f, rotated.imageWidthPx, 0.01f)
        assertEquals(1000f, rotated.imageHeightPx, 0.01f)
        // bottomLeft (100, 1800) -> rotated topLeft (2000 - 1800, 100) = (200, 100)
        assertEquals(200f, rotated.topLeft.x, 0.01f)
        assertEquals(100f, rotated.topLeft.y, 0.01f)

        // Unlocking returns free quad editing
        val locked = rotated.withAspectLock(true, 0.707f)
        assertTrue(locked.aspectLocked)
        val unlocked = locked.withAspectLock(false, null)
        assertFalse(unlocked.aspectLocked)
    }

    @Test
    fun hitTestDetectsCornerEdgeAndInteriorPolygonAccurately() {
        val state = CropState(
            topLeft = ImagePoint(200f, 200f),
            topRight = ImagePoint(800f, 200f),
            bottomRight = ImagePoint(800f, 800f),
            bottomLeft = ImagePoint(200f, 800f),
            imageWidthPx = 1000f,
            imageHeightPx = 1000f
        )
        val transform = ImageDisplayTransform.fit(1000f, 1000f, 500f, 500f)

        val hitCorner = transform.hitTestHandle(102f, 102f, state, cornerHitRadiusPx = 30f, edgeHitRadiusPx = 28f)
        assertEquals(CropDragTarget.Corner(0), hitCorner)

        val hitEdge = transform.hitTestHandle(250f, 100f, state, cornerHitRadiusPx = 30f, edgeHitRadiusPx = 28f)
        assertEquals(CropDragTarget.Edge(0), hitEdge)

        val hitInside = transform.hitTestHandle(250f, 250f, state, cornerHitRadiusPx = 30f, edgeHitRadiusPx = 28f)
        assertEquals(CropDragTarget.Polygon, hitInside)
    }
}
