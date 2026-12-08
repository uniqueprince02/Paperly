package com.example

import com.example.ui.components.GlassHeaderMetrics
import com.example.ui.components.UpdateBubbleLayoutCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassHeaderAndBubbleLayoutTest {

    @Test
    fun compactTopGap_matchesPhoneTabletAndCompactLandscapeRules() {
        assertEquals(4f, GlassHeaderMetrics.compactTopGapDpValue(isTablet = false, isLandscapeCompact = false), 0.01f)
        assertEquals(8f, GlassHeaderMetrics.compactTopGapDpValue(isTablet = true, isLandscapeCompact = false), 0.01f)
        assertEquals(8f, GlassHeaderMetrics.compactTopGapDpValue(isTablet = true, isLandscapeCompact = true), 0.01f)
        assertEquals(2f, GlassHeaderMetrics.compactTopGapDpValue(isTablet = false, isLandscapeCompact = true), 0.01f)
    }

    @Test
    fun backdropBlur_autoDisablesOnPreAndroid12PowerSaverAndReduceTransparency() {
        // Pre-Android 12 (API 29/30) always falls back cleanly to non-blurred gradient surface
        assertFalse(
            GlassHeaderMetrics.shouldEnableBackdropBlur(
                apiLevel = 29,
                reduceTransparency = false,
                isPowerSaveMode = false
            )
        )
        assertFalse(
            GlassHeaderMetrics.shouldEnableBackdropBlur(
                apiLevel = 30,
                reduceTransparency = false,
                isPowerSaveMode = false
            )
        )

        // Android 12+ (API 31+) disables blur when Power Saver or Reduce Transparency is enabled
        assertFalse(
            GlassHeaderMetrics.shouldEnableBackdropBlur(
                apiLevel = 31,
                reduceTransparency = true,
                isPowerSaveMode = false
            )
        )
        assertFalse(
            GlassHeaderMetrics.shouldEnableBackdropBlur(
                apiLevel = 34,
                reduceTransparency = false,
                isPowerSaveMode = true
            )
        )

        // Normal Android 12+ enables real RenderEffect backdrop blur
        assertTrue(
            GlassHeaderMetrics.shouldEnableBackdropBlur(
                apiLevel = 31,
                reduceTransparency = false,
                isPowerSaveMode = false
            )
        )
        assertTrue(
            GlassHeaderMetrics.shouldEnableBackdropBlur(
                apiLevel = 35,
                reduceTransparency = false,
                isPowerSaveMode = false
            )
        )
    }

    @Test
    fun hairlineAlpha_staysZeroAtRestAndFadesInAfterThresholdScroll() {
        val thresholdPx = 12f
        assertEquals(0f, GlassHeaderMetrics.hairlineTargetAlpha(scrollOffsetPx = 0f, thresholdPx = thresholdPx), 0.001f)
        assertEquals(0f, GlassHeaderMetrics.hairlineTargetAlpha(scrollOffsetPx = 12f, thresholdPx = thresholdPx), 0.001f)
        assertEquals(0.12f, GlassHeaderMetrics.hairlineTargetAlpha(scrollOffsetPx = 13f, thresholdPx = thresholdPx), 0.001f)
        assertEquals(0.12f, GlassHeaderMetrics.hairlineTargetAlpha(scrollOffsetPx = 300f, thresholdPx = thresholdPx), 0.001f)
    }

    @Test
    fun compactHeaderBubble_flipsBelowGearWhenTopHeadroomIsSmallerThanBubbleHeight() {
        // Compact phone header: statusBar = 96px, topGap + pad leaves only ~60px above gear icon visual top,
        // while bubble height is 108px -> flips cleanly below gearIconVisualBottomPx with upward tail
        val compactPlacement = UpdateBubbleLayoutCalculator.computePlacement(
            containerWidthPx = 1080f,
            gearCenterXPx = 948f,
            gearIconVisualTopPx = 162f,
            bubbleWidthPx = 320f,
            bubbleHeightPx = 108f,
            edgeMarginPx = 36f,
            safeTopMarginPx = 108f,
            gapAboveIconPx = 12f,
            cornerRadiusPx = 48f,
            tailWidthPx = 36f,
            gearIconVisualBottomPx = 234f,
            allowBelowFallback = true
        )
        assertTrue(compactPlacement.pointsUp)
        assertEquals(234f + 12f, compactPlacement.bubbleTopPx, 0.5f)
        assertEquals(948f - compactPlacement.bubbleLeftPx, compactPlacement.tailCenterXInBubblePx, 0.5f)

        // When sufficient headroom exists above gear, stays above gear with downward tail
        val spaciousPlacement = UpdateBubbleLayoutCalculator.computePlacement(
            containerWidthPx = 1080f,
            gearCenterXPx = 948f,
            gearIconVisualTopPx = 260f,
            bubbleWidthPx = 320f,
            bubbleHeightPx = 108f,
            edgeMarginPx = 36f,
            safeTopMarginPx = 108f,
            gapAboveIconPx = 12f,
            cornerRadiusPx = 48f,
            tailWidthPx = 36f,
            gearIconVisualBottomPx = 332f,
            allowBelowFallback = true
        )
        assertFalse(spaciousPlacement.pointsUp)
        assertEquals(260f - 12f - 108f, spaciousPlacement.bubbleTopPx, 0.5f)
    }
}
