package com.example.ui.responsive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResponsiveLayoutLogicTest {

    @Test
    fun `homeHeaderMode keeps single row on standard width and splits cleanly on zoomed Device B`() {
        assertEquals(
            HomeHeaderLayoutMode.SINGLE_ROW,
            ResponsiveLayoutRules.homeHeaderMode(availableWidthDp = 412f, fontScale = 1.0f)
        )
        assertEquals(
            HomeHeaderLayoutMode.TWO_ROW_ALL_ICONS,
            ResponsiveLayoutRules.homeHeaderMode(availableWidthDp = 360f, fontScale = 1.5f)
        )
        assertEquals(
            HomeHeaderLayoutMode.TWO_ROW_ALL_ICONS,
            ResponsiveLayoutRules.homeHeaderMode(availableWidthDp = 320f, fontScale = 2.0f)
        )
        assertEquals(
            HomeHeaderLayoutMode.TWO_ROW_OVERFLOW_MORE,
            ResponsiveLayoutRules.homeHeaderMode(availableWidthDp = 240f, fontScale = 2.0f)
        )
    }

    @Test
    fun `side-by-side buttons stay horizontal on wide screens and stack before wrapping on narrow or zoomed screens`() {
        assertFalse(
            ResponsiveLayoutRules.shouldStackSideBySideButtons(
                availableWidthDp = 412f,
                fontScale = 1.0f,
                minLabelWidthAt1xDp = 108f,
                extraChromePerButtonDp = 32f
            )
        )
        assertTrue(
            ResponsiveLayoutRules.shouldStackSideBySideButtons(
                availableWidthDp = 320f,
                fontScale = 1.5f,
                minLabelWidthAt1xDp = 108f,
                extraChromePerButtonDp = 32f
            )
        )
        assertTrue(
            ResponsiveLayoutRules.shouldStackSideBySideButtons(
                availableWidthDp = 360f,
                fontScale = 2.0f,
                minLabelWidthAt1xDp = 108f,
                extraChromePerButtonDp = 32f
            )
        )
    }

    @Test
    fun `scannerTopBarMode switches to compact icon controls before Retake or Flat Preview crushes`() {
        assertEquals(
            ScannerTopBarMode.WIDE_FULL_LABELS,
            ResponsiveLayoutRules.scannerTopBarMode(availableWidthDp = 412f, fontScale = 1.0f)
        )
        assertEquals(
            ScannerTopBarMode.COMPACT_ICONS,
            ResponsiveLayoutRules.scannerTopBarMode(availableWidthDp = 320f, fontScale = 1.5f)
        )
        assertEquals(
            ScannerTopBarMode.COMPACT_ICONS,
            ResponsiveLayoutRules.scannerTopBarMode(availableWidthDp = 300f, fontScale = 1.0f)
        )
    }

    @Test
    fun `scannerBottomActionMode degrades gracefully without clipping Rotate or Next`() {
        assertEquals(
            ScannerBottomActionMode.WIDE_LABELS,
            ResponsiveLayoutRules.scannerBottomActionMode(availableWidthDp = 412f, fontScale = 1.0f)
        )
        assertEquals(
            ScannerBottomActionMode.COMPACT_SCROLLABLE,
            ResponsiveLayoutRules.scannerBottomActionMode(availableWidthDp = 320f, fontScale = 1.15f)
        )
        assertEquals(
            ScannerBottomActionMode.ICON_ONLY_WITH_OVERFLOW,
            ResponsiveLayoutRules.scannerBottomActionMode(availableWidthDp = 320f, fontScale = 1.75f)
        )
    }

    @Test
    fun `save sheet stacks action row when Cancel Rename Save would collide`() {
        assertFalse(ResponsiveLayoutRules.shouldStackSaveSheetActions(availableWidthDp = 412f, fontScale = 1.0f))
        assertTrue(ResponsiveLayoutRules.shouldStackSaveSheetActions(availableWidthDp = 320f, fontScale = 1.5f))
        assertTrue(ResponsiveLayoutRules.shouldStackSaveSheetActions(availableWidthDp = 360f, fontScale = 2.0f))
    }

    @Test
    fun `filter chip count stays visible at normal scales and hides only on extreme constraints`() {
        assertFalse(ResponsiveLayoutRules.shouldHideFilterChipCount(availableWidthDp = 360f, fontScale = 1.5f))
        assertTrue(ResponsiveLayoutRules.shouldHideFilterChipCount(availableWidthDp = 240f, fontScale = 1.0f))
        assertTrue(ResponsiveLayoutRules.shouldHideFilterChipCount(availableWidthDp = 280f, fontScale = 2.0f))
    }
}
