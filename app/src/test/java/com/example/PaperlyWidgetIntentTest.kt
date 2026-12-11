package com.example

import com.example.model.DocType
import com.example.model.RecentFileItem
import com.example.widget.PaperlyWidgetActionType
import com.example.widget.PaperlyWidgetActions
import com.example.widget.ParsedWidgetIntent
import com.example.widget.SingleWidgetDisplayMode
import com.example.widget.WidgetCustomConfig
import com.example.widget.WidgetLayoutStyle
import com.example.widget.WidgetLayoutTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperlyWidgetIntentTest {

    @Test
    fun parseRaw_recognizesAllPrimaryAndExtendedWidgetActions() {
        val cases = listOf(
            PaperlyWidgetActionType.OPEN_HOME to ParsedWidgetIntent.OpenHome,
            PaperlyWidgetActionType.OPEN_FILE to ParsedWidgetIntent.OpenFile,
            PaperlyWidgetActionType.SCAN to ParsedWidgetIntent.Scan,
            PaperlyWidgetActionType.PAGE_COMPOSER to ParsedWidgetIntent.PageComposer,
            PaperlyWidgetActionType.NEW_SLIDES to ParsedWidgetIntent.NewSlides,
            PaperlyWidgetActionType.NEW_DOC to ParsedWidgetIntent.NewDoc,
            PaperlyWidgetActionType.MERGE to ParsedWidgetIntent.MergePdf,
            PaperlyWidgetActionType.IMAGES_TO_PDF to ParsedWidgetIntent.ImagesToPdf,
            PaperlyWidgetActionType.UNLOCK_PDF to ParsedWidgetIntent.UnlockPdf,
            PaperlyWidgetActionType.TOOLS to ParsedWidgetIntent.OpenTools
        )
        for ((wireType, expected) in cases) {
            assertEquals(
                expected,
                PaperlyWidgetActions.parseRaw(
                    action = PaperlyWidgetActions.ACTION_WIDGET_LAUNCH,
                    widgetActionExtra = wireType.wireValue,
                    recentUri = null,
                    recentName = null
                )
            )
        }
    }

    @Test
    fun parseRaw_openRecentRequiresValidUriOrFallsBackHome() {
        val valid = PaperlyWidgetActions.parseRaw(
            action = PaperlyWidgetActions.ACTION_WIDGET_LAUNCH,
            widgetActionExtra = PaperlyWidgetActionType.OPEN_RECENT.wireValue,
            recentUri = "content://com.android.providers.downloads/document/42",
            recentName = "Quarterly_Report.pdf"
        )
        assertEquals(
            ParsedWidgetIntent.OpenRecent(
                uriString = "content://com.android.providers.downloads/document/42",
                displayName = "Quarterly_Report.pdf"
            ),
            valid
        )

        val missingUri = PaperlyWidgetActions.parseRaw(
            action = PaperlyWidgetActions.ACTION_WIDGET_LAUNCH,
            widgetActionExtra = PaperlyWidgetActionType.OPEN_RECENT.wireValue,
            recentUri = "   ",
            recentName = "Broken.pdf"
        )
        assertEquals(ParsedWidgetIntent.OpenHome, missingUri)

        assertNull(
            PaperlyWidgetActions.parseRaw(
                action = "android.intent.action.MAIN",
                widgetActionExtra = null,
                recentUri = null,
                recentName = null
            )
        )
    }

    @Test
    fun computeLayoutPlan_adaptsStripGridAndExpandedRecentsCleanly() {
        val fourItemConfig = WidgetCustomConfig(
            shortcuts = listOf(
                PaperlyWidgetActionType.OPEN_FILE,
                PaperlyWidgetActionType.SCAN,
                PaperlyWidgetActionType.PAGE_COMPOSER,
                PaperlyWidgetActionType.NEW_SLIDES
            ),
            showHeader = true,
            showRecents = true,
            layoutStyle = WidgetLayoutStyle.AUTO
        )

        // 4x1 strip: hides header so tiles fill full height in 1 row
        val stripPlan = PaperlyWidgetActions.computeLayoutPlan(280, 72, fourItemConfig)
        assertFalse(stripPlan.showHeader)
        assertFalse(stripPlan.showRecents)
        assertEquals(4, stripPlan.row1Count)
        assertEquals(0, stripPlan.row2Count)

        // 4x2 standard: header + 4 tiles across 1 row
        val standardPlan = PaperlyWidgetActions.computeLayoutPlan(280, 120, fourItemConfig)
        assertTrue(standardPlan.showHeader)
        assertFalse(standardPlan.showRecents)
        assertEquals(4, standardPlan.row1Count)
        assertEquals(0, standardPlan.row2Count)

        // 2x2 narrow: automatically wraps 4 tiles into 2x2 grid
        val narrowGrid = PaperlyWidgetActions.computeLayoutPlan(150, 130, fourItemConfig)
        assertTrue(narrowGrid.showHeader)
        assertEquals(2, narrowGrid.row1Count)
        assertEquals(2, narrowGrid.row2Count)

        // 4x3 tall: shows recents + header + tiles
        val expandedPlan = PaperlyWidgetActions.computeLayoutPlan(280, 200, fourItemConfig)
        assertTrue(expandedPlan.showHeader)
        assertTrue(expandedPlan.showRecents)

        // 6 user-chosen shortcuts always split cleanly 3 + 3 across two rows
        val sixConfig = fourItemConfig.copy(
            shortcuts = listOf(
                PaperlyWidgetActionType.OPEN_FILE,
                PaperlyWidgetActionType.SCAN,
                PaperlyWidgetActionType.PAGE_COMPOSER,
                PaperlyWidgetActionType.NEW_SLIDES,
                PaperlyWidgetActionType.MERGE,
                PaperlyWidgetActionType.UNLOCK_PDF
            )
        )
        val sixPlan = PaperlyWidgetActions.computeLayoutPlan(280, 140, sixConfig)
        assertEquals(3, sixPlan.row1Count)
        assertEquals(3, sixPlan.row2Count)
    }

    @Test
    fun customConfigSanitized_clampsMinMaxAndDropsNonSelectable() {
        val tooFew = WidgetCustomConfig(
            shortcuts = listOf(PaperlyWidgetActionType.OPEN_HOME, PaperlyWidgetActionType.SCAN)
        ).sanitized()
        assertEquals(2, tooFew.shortcuts.size)
        assertTrue(tooFew.shortcuts.all { it.isSelectableShortcut })

        val tooMany = WidgetCustomConfig(
            shortcuts = PaperlyWidgetActionType.SELECTABLE_SHORTCUTS
        ).sanitized()
        assertEquals(WidgetCustomConfig.MAX_SHORTCUTS, tooMany.shortcuts.size)
    }

    @Test
    fun resolveSingleWidgetMode_adaptsToTilePillAndHero() {
        assertEquals(
            SingleWidgetDisplayMode.TILE_1X1,
            PaperlyWidgetActions.resolveSingleWidgetMode(minWidthDp = 70, minHeightDp = 70)
        )
        assertEquals(
            SingleWidgetDisplayMode.WIDE_PILL,
            PaperlyWidgetActions.resolveSingleWidgetMode(minWidthDp = 160, minHeightDp = 70)
        )
        assertEquals(
            SingleWidgetDisplayMode.HERO_CARD,
            PaperlyWidgetActions.resolveSingleWidgetMode(minWidthDp = 160, minHeightDp = 140)
        )
    }

    @Test
    fun resolveLayoutTier_selectsCompactStandardAndExpandedByDimensions() {
        assertEquals(
            WidgetLayoutTier.COMPACT_GRID,
            PaperlyWidgetActions.resolveLayoutTier(minWidthDp = 160, minHeightDp = 120)
        )
        assertEquals(
            WidgetLayoutTier.STANDARD_BAR,
            PaperlyWidgetActions.resolveLayoutTier(minWidthDp = 250, minHeightDp = 120)
        )
        assertEquals(
            WidgetLayoutTier.EXPANDED_WITH_RECENTS,
            PaperlyWidgetActions.resolveLayoutTier(minWidthDp = 260, minHeightDp = 190)
        )
    }

    @Test
    fun projectRecentItems_respectsProtectedPdfPrivacyAndLimit() {
        val recents = listOf(
            RecentFileItem(
                name = "Confidential_Salary.pdf",
                sizeBytes = 1024L,
                docType = DocType.PDF,
                uriString = "file:///storage/emulated/0/Download/Confidential_Salary.pdf"
            ),
            RecentFileItem(
                name = "Pitch_Deck.pptx",
                sizeBytes = 2048L,
                docType = DocType.PPTX,
                uriString = "file:///storage/emulated/0/Documents/Pitch_Deck.pptx"
            ),
            RecentFileItem(
                name = "Notes.docx",
                sizeBytes = 512L,
                docType = DocType.DOCX,
                uriString = "file:///storage/emulated/0/Documents/Notes.docx"
            ),
            RecentFileItem(
                name = "Budget.xlsx",
                sizeBytes = 512L,
                docType = DocType.XLSX,
                uriString = "file:///storage/emulated/0/Documents/Budget.xlsx"
            )
        )
        val locked = setOf("file:///storage/emulated/0/Download/Confidential_Salary.pdf")

        val hiddenProtected = PaperlyWidgetActions.projectRecentItems(
            items = recents,
            hideProtectedPdfs = true,
            lockedUriSet = locked,
            maxItems = 2
        )
        assertEquals(2, hiddenProtected.size)
        assertEquals("Pitch_Deck.pptx", hiddenProtected[0].displayName)
        assertEquals("PPTX", hiddenProtected[0].typeBadge)
        assertEquals("Notes.docx", hiddenProtected[1].displayName)
        assertEquals("DOCX", hiddenProtected[1].typeBadge)

        val visibleProtected = PaperlyWidgetActions.projectRecentItems(
            items = recents,
            hideProtectedPdfs = false,
            lockedUriSet = locked,
            maxItems = 2
        )
        assertEquals(2, visibleProtected.size)
        assertEquals("Confidential_Salary.pdf", visibleProtected[0].displayName)
        assertTrue(visibleProtected[0].isProtectedHidden)
        assertEquals("PDF", visibleProtected[0].typeBadge)
    }
}
