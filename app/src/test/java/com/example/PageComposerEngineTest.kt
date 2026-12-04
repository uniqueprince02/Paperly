package com.example

import com.example.composer.engine.PageComposerEngine
import com.example.composer.model.AutoStackLayout
import com.example.composer.model.ComposerCropPreset
import com.example.composer.model.ComposerCropRect
import com.example.composer.model.ComposerImageObject
import com.example.composer.model.ComposerStroke
import com.example.composer.model.GroupAlignType
import com.example.composer.model.PageComposerConstants
import com.example.composer.model.RelativeAlignMode
import com.example.composer.model.RelativeExtraAction
import com.example.composer.model.ResizeHandle
import com.example.composer.model.SnapGuideKind
import com.example.composer.model.SnapGuideOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageComposerEngineTest {

    private fun sampleObj(
        id: String = "obj1",
        xMm: Float = 20f,
        yMm: Float = 30f,
        wMm: Float = 80f,
        hMm: Float = 60f,
        srcW: Int = 1600,
        srcH: Int = 1200
    ) = ComposerImageObject(
        id = id,
        sourcePath = "/tmp/$id.jpg",
        displayName = "$id.jpg",
        sourceWidthPx = srcW,
        sourceHeightPx = srcH,
        xMm = xMm,
        yMm = yMm,
        widthMm = wMm,
        heightMm = hMm
    )

    @Test
    fun resizeCorner_lockedAspect_preservesAnchorAndEnforcesMinSize() {
        val obj = sampleObj(xMm = 20f, yMm = 30f, wMm = 80f, hMm = 60f)
        val resized = PageComposerEngine.resizeImageWithHandle(
            obj = obj,
            handle = ResizeHandle.BOTTOM_RIGHT,
            deltaXMm = 20f,
            deltaYMm = 5f,
            lockAspectRatio = true,
            pageWidthMm = PageComposerConstants.A4_WIDTH_MM,
            pageHeightMm = PageComposerConstants.A4_HEIGHT_MM,
            allowOverflow = false
        )
        assertEquals(20f, resized.xMm, 0.01f)
        assertEquals(30f, resized.yMm, 0.01f)
        assertEquals(100f, resized.widthMm, 0.01f)
        assertEquals(75f, resized.heightMm, 0.01f)

        val tiny = PageComposerEngine.resizeImageWithHandle(
            obj = obj,
            handle = ResizeHandle.BOTTOM_RIGHT,
            deltaXMm = -200f,
            deltaYMm = -200f,
            lockAspectRatio = true,
            pageWidthMm = PageComposerConstants.A4_WIDTH_MM,
            pageHeightMm = PageComposerConstants.A4_HEIGHT_MM,
            allowOverflow = false
        )
        assertTrue(tiny.widthMm >= PageComposerConstants.MIN_SIZE_MM - 0.01f)
        assertTrue(tiny.heightMm >= PageComposerConstants.MIN_SIZE_MM - 0.01f)
    }

    @Test
    fun resizeSideHandle_unlocked_movesSingleAxisOnly() {
        val obj = sampleObj(xMm = 20f, yMm = 30f, wMm = 80f, hMm = 60f)
        val resized = PageComposerEngine.resizeImageWithHandle(
            obj = obj,
            handle = ResizeHandle.RIGHT,
            deltaXMm = 15f,
            deltaYMm = 0f,
            lockAspectRatio = false,
            pageWidthMm = PageComposerConstants.A4_WIDTH_MM,
            pageHeightMm = PageComposerConstants.A4_HEIGHT_MM,
            allowOverflow = false
        )
        assertEquals(95f, resized.widthMm, 0.01f)
        assertEquals(60f, resized.heightMm, 0.01f)
        assertEquals(20f, resized.xMm, 0.01f)
        assertEquals(30f, resized.yMm, 0.01f)
    }

    @Test
    fun snapRotationDegrees_snapsCommonAngles_andLeavesFreeAngles() {
        val (snapped45, target45) = PageComposerEngine.snapRotationDegrees(43.2f)
        assertEquals(45f, snapped45, 0.01f)
        assertEquals(45f, target45!!, 0.01f)

        val (snapped180, target180) = PageComposerEngine.snapRotationDegrees(-177.5f)
        assertEquals(180f, snapped180, 0.01f)
        assertEquals(180f, target180!!, 0.01f)

        val (freeAngle, targetNull) = PageComposerEngine.snapRotationDegrees(23.5f)
        assertEquals(23.5f, freeAngle, 0.01f)
        assertNull(targetNull)
    }

    @Test
    fun snapMove_snapsToPageCenterAndSiblingEdge() {
        val pageW = PageComposerConstants.A4_WIDTH_MM
        val pageH = PageComposerConstants.A4_HEIGHT_MM
        val sibling = sampleObj(id = "sib", xMm = 120f, yMm = 40f, wMm = 60f, hMm = 50f)

        // Centered X would be (210 - 60) / 2 = 75 mm; test near 76.5 mm within 3.5 mm threshold
        val centerRes = PageComposerEngine.computeSnapMove(
            movingBoundsXMm = 76.5f,
            movingBoundsYMm = 41.0f,
            movingWidthMm = 60f,
            movingHeightMm = 50f,
            otherObjects = listOf(sibling),
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            marginMm = 10f,
            snapEnabled = true,
            allowOverflow = false
        )
        assertEquals(75f, centerRes.xMm, 0.01f)
        assertEquals(40f, centerRes.yMm, 0.01f)
        assertTrue(centerRes.guides.any { it.orientation == SnapGuideOrientation.VERTICAL && it.kind == SnapGuideKind.CENTER })
        assertTrue(centerRes.guides.any { it.orientation == SnapGuideOrientation.HORIZONTAL && it.kind == SnapGuideKind.OBJECT })
    }

    @Test
    fun cropPresetsAndHandleAdjustments_respectBounds() {
        val square = PageComposerEngine.applyCropPreset(
            current = ComposerCropRect(),
            preset = ComposerCropPreset.SQUARE_1_1,
            sourceWidthPx = 2000,
            sourceHeightPx = 1000,
            pageWidthMm = 210f,
            pageHeightMm = 297f
        )
        // Effective cropped pixel ratio should match 1:1 -> (wNorm * 2000) / (hNorm * 1000) = 1.0
        val effectiveRatio = (square.widthFraction * 2000f) / (square.heightFraction * 1000f)
        assertEquals(1f, effectiveRatio, 0.02f)

        val dragged = PageComposerEngine.adjustCropHandle(
            current = ComposerCropRect(),
            handle = ResizeHandle.TOP_LEFT,
            deltaNormX = -0.5f,
            deltaNormY = 0.2f,
            sourceWidthPx = 2000,
            sourceHeightPx = 1000,
            pageWidthMm = 210f,
            pageHeightMm = 297f
        )
        assertEquals(0f, dragged.left, 0.001f)
        assertEquals(0.2f, dragged.top, 0.001f)
        assertFalse(dragged.isDefault)
    }

    @Test
    fun effectiveDpi_flagsBelow150AsLowRes() {
        // 300px wide at 100mm (~3.937 inches) -> ~76 DPI (< 150)
        val lowResObj = sampleObj(wMm = 100f, hMm = 100f, srcW = 300, srcH = 300)
        assertTrue(PageComposerEngine.isLowResolution(lowResObj))
        assertTrue(PageComposerEngine.computeEffectiveDpi(lowResObj) < 150)

        // 2400px wide at 100mm -> ~610 DPI (>= 150)
        val hiResObj = sampleObj(wMm = 100f, hMm = 100f, srcW = 2400, srcH = 2400)
        assertFalse(PageComposerEngine.isLowResolution(hiResObj))
    }

    @Test
    fun autoStack_paginatesAndPlacesGrid4Cleanly() {
        val objects = (1..6).map { idx -> sampleObj(id = "img_$idx") }
        val pages = PageComposerEngine.buildAutoStackPages(
            allObjects = objects,
            layout = AutoStackLayout.GRID_4,
            landscape = false,
            marginMm = 10f
        )
        assertEquals(2, pages.size)
        assertEquals(4, pages[0].images.size)
        assertEquals(2, pages[1].images.size)
        pages.flattenImagesCheck()
    }

    private fun List<com.example.composer.model.ComposerPage>.flattenImagesCheck() {
        forEach { page ->
            page.images.forEach { img ->
                assertTrue(img.xMm >= 9.9f)
                assertTrue(img.yMm >= 9.9f)
                assertTrue(img.rightMm <= PageComposerConstants.A4_WIDTH_MM - 9.9f)
                assertTrue(img.bottomMm <= PageComposerConstants.A4_HEIGHT_MM - 9.9f)
            }
        }
    }

    @Test
    fun positionNudgeExactPx_converts9PxTo076Mm_andStopsAtPageEdges() {
        val mmFor9Px = PageComposerEngine.canvasPxToMm(9f)
        assertEquals(0.762f, mmFor9Px, 0.005f)

        val obj = sampleObj(xMm = 10f, yMm = 20f, wMm = 80f, hMm = 60f)
        val moved = PageComposerEngine.nudgeObjectsExactPx(
            selected = listOf(obj),
            dxPx = 9,
            dyPx = -9,
            pageWidthMm = 210f,
            pageHeightMm = 297f,
            allowOverflow = false
        )
        assertTrue(moved.movedAny)
        assertFalse(moved.edgeHits.any)
        assertEquals(10f + mmFor9Px, moved.updatedObjects.first().xMm, 0.002f)
        assertEquals(20f - mmFor9Px, moved.updatedObjects.first().yMm, 0.002f)

        val atLeftEdge = sampleObj(xMm = 0.2f, yMm = 20f, wMm = 80f, hMm = 60f)
        val hitLeft = PageComposerEngine.nudgeObjectsExactPx(
            selected = listOf(atLeftEdge),
            dxPx = -9,
            dyPx = 0,
            pageWidthMm = 210f,
            pageHeightMm = 297f,
            allowOverflow = false
        )
        assertTrue(hitLeft.edgeHits.left)
        assertEquals(0f, hitLeft.updatedObjects.first().xMm, 0.002f)
    }

    @Test
    fun relativeAlign_accountsForRotationAndStroke_andIgnoresLockedOrHidden() {
        val rotatedStroked = sampleObj(id = "rot", xMm = 50f, yMm = 50f, wMm = 40f, hMm = 20f)
            .copy(
                rotationDegrees = 90f,
                stroke = ComposerStroke(enabled = true, widthPt = 6f)
            )
        val locked = sampleObj(id = "lock", xMm = 70f, yMm = 70f, wMm = 30f, hMm = 30f)
            .copy(isLocked = true)
        val hidden = sampleObj(id = "hid", xMm = 80f, yMm = 80f, wMm = 30f, hMm = 30f)
            .copy(isVisible = false)

        val aligned = PageComposerEngine.alignObjectsRelative(
            selected = listOf(rotatedStroked, locked, hidden),
            alignType = GroupAlignType.LEFT,
            mode = RelativeAlignMode.TO_PAGE,
            toMargins = false,
            pageWidthMm = 210f,
            pageHeightMm = 297f,
            marginMm = 10f
        )

        val newRotBounds = PageComposerEngine.computeRotatedStrokeBoundsMm(aligned[0])
        assertEquals(0f, newRotBounds.left, 0.01f)
        // Locked & hidden items remain untouched
        assertEquals(70f, aligned[1].xMm, 0.001f)
        assertEquals(80f, aligned[2].xMm, 0.001f)
    }

    @Test
    fun relativeExtra_distributesHorizontallyWithEqualGaps_andMatchesSameSize() {
        val a = sampleObj(id = "a", xMm = 10f, yMm = 40f, wMm = 20f, hMm = 20f)
        val b = sampleObj(id = "b", xMm = 50f, yMm = 40f, wMm = 30f, hMm = 25f)
        val c = sampleObj(id = "c", xMm = 170f, yMm = 40f, wMm = 20f, hMm = 40f)

        val dist = PageComposerEngine.applyRelativeExtraAction(
            selected = listOf(a, b, c),
            primaryId = "c",
            action = RelativeExtraAction.DISTRIBUTE_H,
            mode = RelativeAlignMode.TO_SELECTION,
            toMargins = false,
            pageWidthMm = 210f,
            pageHeightMm = 297f,
            marginMm = 10f,
            allowOverflow = false
        )
        val gap1 = dist[1].xMm - dist[0].rightMm
        val gap2 = dist[2].xMm - dist[1].rightMm
        assertEquals(gap1, gap2, 0.02f)

        val sized = PageComposerEngine.applyRelativeExtraAction(
            selected = listOf(a, b, c),
            primaryId = "c",
            action = RelativeExtraAction.SAME_SIZE,
            mode = RelativeAlignMode.TO_SELECTION,
            toMargins = false,
            pageWidthMm = 210f,
            pageHeightMm = 297f,
            marginMm = 10f,
            allowOverflow = false
        )
        sized.forEach { obj ->
            assertEquals(20f, obj.widthMm, 0.01f)
            assertEquals(40f, obj.heightMm, 0.01f)
        }
    }

    @Test
    fun dragFrameBudget_twelveImagesSnapMove_staysWellBelow16MsPerFrame() {
        val images = (1..12).map { i ->
            sampleObj(
                id = "img_$i",
                xMm = ((i - 1) % 3) * 62f + 10f,
                yMm = ((i - 1) / 3) * 68f + 10f,
                wMm = 54f,
                hMm = 60f
            )
        }
        val moving = images.first()
        val others = images.drop(1)

        // Warmup
        repeat(20) { step ->
            PageComposerEngine.computeSnapMove(
                movingBoundsXMm = 10f + step,
                movingBoundsYMm = 10f + step,
                movingWidthMm = moving.widthMm,
                movingHeightMm = moving.heightMm,
                otherObjects = others,
                pageWidthMm = 210f,
                pageHeightMm = 297f,
                marginMm = 10f,
                snapEnabled = true,
                allowOverflow = false
            )
        }

        val frames = 120
        val startNs = System.nanoTime()
        for (i in 0 until frames) {
            PageComposerEngine.computeSnapMove(
                movingBoundsXMm = 15f + (i % 80),
                movingBoundsYMm = 18f + (i % 120),
                movingWidthMm = moving.widthMm,
                movingHeightMm = moving.heightMm,
                otherObjects = others,
                pageWidthMm = 210f,
                pageHeightMm = 297f,
                marginMm = 10f,
                snapEnabled = true,
                allowOverflow = false
            )
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        val avgFrameMs = elapsedMs / frames
        assertTrue("Expected < 2ms per drag snap calculation across 12 images, got $avgFrameMs ms", avgFrameMs < 2.0)
    }

    @Test
    fun textLayer_creationSupportsFontsColorsBorders_andAlwaysReports300Dpi() {
        val textObj = PageComposerEngine.createDefaultTextObject(
            textData = com.example.composer.model.ComposerTextData(
                text = "Certified Copy",
                font = com.example.composer.model.ComposerTextFont.FRAUNCES,
                textColorArgb = 0xFFC4501BL,
                backgroundColorArgb = 0xFFFFF8F3L,
                borderStyle = com.example.composer.model.ComposerTextBorderStyle.DASHED,
                borderColorArgb = 0xFFC4501BL,
                borderWidthPt = 2.5f,
                cornerRadiusMm = 4f
            ),
            indexOffset = 0,
            zIndex = 0,
            pageWidthMm = PageComposerConstants.A4_WIDTH_MM,
            pageHeightMm = PageComposerConstants.A4_HEIGHT_MM,
            marginMm = 10f
        )

        assertEquals(com.example.composer.model.ComposerLayerType.TEXT, textObj.layerType)
        assertFalse(textObj.lockAspectRatio)
        assertEquals(300, PageComposerEngine.computeEffectiveDpi(textObj))
        assertFalse(PageComposerEngine.isLowResolution(textObj))

        val strokeBounds = PageComposerEngine.computeRotatedStrokeBoundsMm(textObj)
        assertTrue(strokeBounds.left < textObj.xMm)
        assertTrue(strokeBounds.right > textObj.rightMm)
        assertEquals(com.example.composer.model.ComposerTextFont.FRAUNCES, textObj.textData?.font)
        assertEquals(com.example.composer.model.ComposerTextBorderStyle.DASHED, textObj.textData?.borderStyle)
    }
}
