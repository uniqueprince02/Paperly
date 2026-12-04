package com.example.ui.responsive

enum class HomeHeaderLayoutMode {
    SINGLE_ROW,
    TWO_ROW_ALL_ICONS,
    TWO_ROW_OVERFLOW_MORE
}

enum class ScannerTopBarMode {
    WIDE_FULL_LABELS,
    COMPACT_ICONS
}

enum class ScannerBottomActionMode {
    WIDE_LABELS,
    COMPACT_SCROLLABLE,
    ICON_ONLY_WITH_OVERFLOW
}

/**
 * Pure layout-decision rules accounting for BOTH viewport width (dp) AND system fontScale (0.85..2.0+).
 * Prevents squeezed headers, vertical letter-stacking badges, broken two-line action buttons,
 * and hidden toggles on small or zoomed screens ("Device B").
 */
object ResponsiveLayoutRules {

    /**
     * Effective width shrinks proportionally as fontScale grows above 1.0, because text occupies
     * more horizontal dp while fixed chrome (icons, padding) keeps constant dp.
     */
    fun effectiveTextBudgetDp(availableWidthDp: Float, fontScale: Float): Float {
        val safeScale = fontScale.coerceIn(0.85f, 2.5f)
        return availableWidthDp / safeScale
    }

    fun homeHeaderMode(availableWidthDp: Float, fontScale: Float): HomeHeaderLayoutMode {
        val safeScale = fontScale.coerceIn(0.85f, 2.5f)
        // Single row requires room for Storage icon (24dp) + "All Documents (190)" (~175dp * scale) + 3 x 48dp icon buttons (~150dp)
        val requiredSingleRowDp = 175f * safeScale + 178f
        if (availableWidthDp >= requiredSingleRowDp) {
            return HomeHeaderLayoutMode.SINGLE_ROW
        }
        // On a dedicated 2nd action row, 3 x 48dp icon buttons need ~168dp. Keep Grid/List always directly visible.
        return if (availableWidthDp < 250f) {
            HomeHeaderLayoutMode.TWO_ROW_OVERFLOW_MORE
        } else {
            HomeHeaderLayoutMode.TWO_ROW_ALL_ICONS
        }
    }

    fun shouldStackSideBySideButtons(
        availableWidthDp: Float,
        fontScale: Float,
        minLabelWidthAt1xDp: Float = 112f,
        extraChromePerButtonDp: Float = 32f,
        gapDp: Float = 10f
    ): Boolean {
        val safeScale = fontScale.coerceIn(0.85f, 2.5f)
        val slotWidth = (availableWidthDp - gapDp) / 2f
        val neededPerButton = minLabelWidthAt1xDp * safeScale + extraChromePerButtonDp
        return slotWidth < neededPerButton
    }

    fun shouldHideFilterChipCount(availableWidthDp: Float, fontScale: Float): Boolean {
        val safeScale = fontScale.coerceIn(0.85f, 2.5f)
        return availableWidthDp < 250f || (availableWidthDp < 300f && safeScale >= 1.75f)
    }

    fun scannerTopBarMode(availableWidthDp: Float, fontScale: Float): ScannerTopBarMode {
        val safeScale = fontScale.coerceIn(0.85f, 2.5f)
        // Wide bar holds "Retake" + "Adjust Crop" + "Flat Preview" comfortably on one line
        val neededDp = 215f * safeScale + 128f
        return if (availableWidthDp >= neededDp) {
            ScannerTopBarMode.WIDE_FULL_LABELS
        } else {
            ScannerTopBarMode.COMPACT_ICONS
        }
    }

    fun scannerBottomActionMode(availableWidthDp: Float, fontScale: Float): ScannerBottomActionMode {
        val safeScale = fontScale.coerceIn(0.85f, 2.5f)
        val wideThreshold = 250f * safeScale + 132f
        return when {
            availableWidthDp >= wideThreshold -> ScannerBottomActionMode.WIDE_LABELS
            availableWidthDp >= 280f && safeScale <= 1.45f -> ScannerBottomActionMode.COMPACT_SCROLLABLE
            else -> ScannerBottomActionMode.ICON_ONLY_WITH_OVERFLOW
        }
    }

    fun shouldStackSaveSheetActions(availableWidthDp: Float, fontScale: Float): Boolean {
        val safeScale = fontScale.coerceIn(0.85f, 2.5f)
        // Cancel (~76dp) + Rename (~108dp) + Save (~92dp) at 1.0x = ~276dp + gaps
        return availableWidthDp < (210f * safeScale + 84f)
    }

    fun isCompactTopActions(availableWidthDp: Float, fontScale: Float): Boolean {
        val safeScale = fontScale.coerceIn(0.85f, 2.5f)
        return availableWidthDp < (150f * safeScale + 190f)
    }
}
