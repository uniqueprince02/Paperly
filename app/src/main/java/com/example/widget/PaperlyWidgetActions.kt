package com.example.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.MainActivity
import com.example.model.DocType
import com.example.model.RecentFileItem

enum class PaperlyWidgetActionType(
    val wireValue: String,
    val requestCode: Int,
    val shortLabel: String,
    val fullTitle: String,
    val subtitle: String,
    val isSelectableShortcut: Boolean = true
) {
    OPEN_HOME("OPEN_HOME", 4101, "Paperly", "Paperly Home", "Open library", isSelectableShortcut = false),
    OPEN_FILE("OPEN_FILE", 4102, "Open", "Open Document", "Browse & open any file"),
    SCAN("SCAN", 4103, "Scan", "Document Scan", "Camera & OCR scan"),
    PAGE_COMPOSER("PAGE_COMPOSER", 4106, "Composer", "Page Composer", "Arrange & build pages"),
    NEW_SLIDES("NEW_SLIDES", 4104, "Slides", "New Slides", "PPT templates & decks"),
    NEW_DOC("NEW_DOC", 4107, "New Doc", "New Document", "Create a Word file"),
    MERGE("MERGE", 4108, "Merge", "Merge PDF", "Combine multiple PDFs"),
    IMAGES_TO_PDF("IMAGES_TO_PDF", 4109, "Img->PDF", "Images to PDF", "Convert photos to PDF"),
    UNLOCK_PDF("UNLOCK_PDF", 4111, "Unlock", "Unlock PDF", "Remove PDF password"),
    TOOLS("TOOLS", 4105, "Tools", "Paperly Tools", "All PDF & Office tools"),
    OPEN_RECENT("OPEN_RECENT", 4120, "Recent", "Recent File", "Open recent document", isSelectableShortcut = false);

    companion object {
        val SELECTABLE_SHORTCUTS: List<PaperlyWidgetActionType>
            get() = entries.filter { it.isSelectableShortcut }

        fun fromWireValue(raw: String?): PaperlyWidgetActionType? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.wireValue == raw.trim() }
        }
    }
}

sealed interface ParsedWidgetIntent {
    data object OpenHome : ParsedWidgetIntent
    data object OpenFile : ParsedWidgetIntent
    data object Scan : ParsedWidgetIntent
    data object PageComposer : ParsedWidgetIntent
    data object NewSlides : ParsedWidgetIntent
    data object NewDoc : ParsedWidgetIntent
    data object MergePdf : ParsedWidgetIntent
    data object ImagesToPdf : ParsedWidgetIntent
    data object UnlockPdf : ParsedWidgetIntent
    data object OpenTools : ParsedWidgetIntent
    data class OpenRecent(val uriString: String, val displayName: String?) : ParsedWidgetIntent
}

enum class WidgetLayoutTier {
    COMPACT_GRID,
    STANDARD_BAR,
    EXPANDED_WITH_RECENTS
}

enum class WidgetLayoutStyle(val wireValue: String, val label: String) {
    AUTO("AUTO", "Auto"),
    SINGLE_ROW("SINGLE_ROW", "Single Row"),
    TWO_ROW_GRID("TWO_ROW_GRID", "Grid");

    companion object {
        fun fromWireValue(raw: String?): WidgetLayoutStyle {
            return entries.firstOrNull { it.wireValue == raw } ?: AUTO
        }
    }
}

enum class SingleWidgetDisplayMode {
    TILE_1X1,
    WIDE_PILL,
    HERO_CARD
}

data class WidgetCustomConfig(
    val shortcuts: List<PaperlyWidgetActionType> = DEFAULT_SHORTCUTS,
    val showHeader: Boolean = true,
    val showRecents: Boolean = true,
    val layoutStyle: WidgetLayoutStyle = WidgetLayoutStyle.AUTO
) {
    companion object {
        val DEFAULT_SHORTCUTS = listOf(
            PaperlyWidgetActionType.OPEN_FILE,
            PaperlyWidgetActionType.SCAN,
            PaperlyWidgetActionType.PAGE_COMPOSER,
            PaperlyWidgetActionType.NEW_SLIDES
        )
        const val MIN_SHORTCUTS = 2
        const val MAX_SHORTCUTS = 6
    }

    fun sanitized(): WidgetCustomConfig {
        val valid = shortcuts
            .filter { it.isSelectableShortcut }
            .distinct()
            .take(MAX_SHORTCUTS)
        val padded = if (valid.size >= MIN_SHORTCUTS) {
            valid
        } else {
            (valid + DEFAULT_SHORTCUTS).distinct().take(MIN_SHORTCUTS)
        }
        return copy(shortcuts = padded)
    }
}

data class WidgetLayoutPlan(
    val effectiveShortcuts: List<PaperlyWidgetActionType>,
    val row1Count: Int,
    val row2Count: Int,
    val showHeader: Boolean,
    val showRecents: Boolean
)

data class WidgetRecentDisplayItem(
    val displayName: String,
    val typeBadge: String,
    val uriString: String,
    val isProtectedHidden: Boolean
)

object PaperlyWidgetActions {

    const val ACTION_WIDGET_LAUNCH = "com.example.paperly.action.WIDGET_LAUNCH"
    const val EXTRA_WIDGET_ACTION = "com.example.paperly.extra.WIDGET_ACTION"
    const val EXTRA_RECENT_URI = "com.example.paperly.extra.RECENT_URI"
    const val EXTRA_RECENT_NAME = "com.example.paperly.extra.RECENT_NAME"

    fun isWidgetIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return false
        if (intent.action == ACTION_WIDGET_LAUNCH) return true
        return PaperlyWidgetActionType.fromWireValue(intent.getStringExtra(EXTRA_WIDGET_ACTION)) != null
    }

    fun parse(intent: Intent?): ParsedWidgetIntent? {
        if (intent == null) return null
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return null
        return parseRaw(
            action = intent.action,
            widgetActionExtra = intent.getStringExtra(EXTRA_WIDGET_ACTION),
            recentUri = intent.getStringExtra(EXTRA_RECENT_URI),
            recentName = intent.getStringExtra(EXTRA_RECENT_NAME)
        )
    }

    fun parseRaw(
        action: String?,
        widgetActionExtra: String?,
        recentUri: String?,
        recentName: String?
    ): ParsedWidgetIntent? {
        val type = PaperlyWidgetActionType.fromWireValue(widgetActionExtra)
            ?: if (action == ACTION_WIDGET_LAUNCH) PaperlyWidgetActionType.OPEN_HOME else return null
        return when (type) {
            PaperlyWidgetActionType.OPEN_HOME -> ParsedWidgetIntent.OpenHome
            PaperlyWidgetActionType.OPEN_FILE -> ParsedWidgetIntent.OpenFile
            PaperlyWidgetActionType.SCAN -> ParsedWidgetIntent.Scan
            PaperlyWidgetActionType.PAGE_COMPOSER -> ParsedWidgetIntent.PageComposer
            PaperlyWidgetActionType.NEW_SLIDES -> ParsedWidgetIntent.NewSlides
            PaperlyWidgetActionType.NEW_DOC -> ParsedWidgetIntent.NewDoc
            PaperlyWidgetActionType.MERGE -> ParsedWidgetIntent.MergePdf
            PaperlyWidgetActionType.IMAGES_TO_PDF -> ParsedWidgetIntent.ImagesToPdf
            PaperlyWidgetActionType.UNLOCK_PDF -> ParsedWidgetIntent.UnlockPdf
            PaperlyWidgetActionType.TOOLS -> ParsedWidgetIntent.OpenTools
            PaperlyWidgetActionType.OPEN_RECENT -> {
                val uri = recentUri?.trim().orEmpty()
                if (uri.isEmpty()) {
                    ParsedWidgetIntent.OpenHome
                } else {
                    ParsedWidgetIntent.OpenRecent(
                        uriString = uri,
                        displayName = recentName?.trim()?.takeIf { it.isNotEmpty() }
                    )
                }
            }
        }
    }

    fun computeSignature(intent: Intent?): String {
        if (intent == null) return ""
        return buildString {
            append(intent.action.orEmpty())
            append('|')
            append(intent.dataString.orEmpty())
            append('|')
            append(intent.getStringExtra(EXTRA_WIDGET_ACTION).orEmpty())
            append('|')
            append(intent.getStringExtra(EXTRA_RECENT_URI).orEmpty())
        }
    }

    fun resolveLayoutTier(minWidthDp: Int, minHeightDp: Int): WidgetLayoutTier {
        if (minWidthDp in 1 until 210) {
            return WidgetLayoutTier.COMPACT_GRID
        }
        return if (minHeightDp >= 175) {
            WidgetLayoutTier.EXPANDED_WITH_RECENTS
        } else {
            WidgetLayoutTier.STANDARD_BAR
        }
    }

    fun computeLayoutPlan(
        minWidthDp: Int,
        minHeightDp: Int,
        rawConfig: WidgetCustomConfig
    ): WidgetLayoutPlan {
        val config = rawConfig.sanitized()
        val shortcuts = config.shortcuts
        val count = shortcuts.size

        // Strip heights (< 96dp) hide header so buttons remain tall and tappable
        val showHeader = config.showHeader && minHeightDp >= 96 && minWidthDp >= 135
        val showRecents = config.showRecents && minHeightDp >= 180 && minWidthDp >= 200

        val useTwoRows = when (config.layoutStyle) {
            WidgetLayoutStyle.SINGLE_ROW -> count > 4 || (minWidthDp < 185 && minHeightDp >= 105)
            WidgetLayoutStyle.TWO_ROW_GRID -> count >= 3 && minHeightDp >= 96
            WidgetLayoutStyle.AUTO -> {
                when {
                    minHeightDp < 96 -> false
                    count >= 5 -> true
                    minWidthDp < 215 && count >= 3 -> true
                    minHeightDp >= 150 && !showRecents && count >= 4 -> true
                    else -> false
                }
            }
        }

        val (row1, row2) = if (useTwoRows) {
            val top = (count + 1) / 2
            val bottom = count - top
            top.coerceAtMost(4) to bottom.coerceAtMost(4)
        } else {
            val capped = count.coerceAtMost(4)
            capped to 0
        }

        val effective = shortcuts.take(row1 + row2)
        return WidgetLayoutPlan(
            effectiveShortcuts = effective,
            row1Count = row1,
            row2Count = row2,
            showHeader = showHeader,
            showRecents = showRecents
        )
    }

    fun resolveSingleWidgetMode(minWidthDp: Int, minHeightDp: Int): SingleWidgetDisplayMode {
        return when {
            minHeightDp >= 115 && minWidthDp >= 130 -> SingleWidgetDisplayMode.HERO_CARD
            minWidthDp >= 130 && minHeightDp < 115 -> SingleWidgetDisplayMode.WIDE_PILL
            else -> SingleWidgetDisplayMode.TILE_1X1
        }
    }

    fun projectRecentItems(
        items: List<RecentFileItem>,
        hideProtectedPdfs: Boolean,
        lockedUriSet: Set<String> = emptySet(),
        maxItems: Int = 2
    ): List<WidgetRecentDisplayItem> {
        if (maxItems <= 0) return emptyList()
        return items
            .asSequence()
            .filter { it.uriString.isNotBlank() && it.name.isNotBlank() }
            .mapNotNull { item ->
                val isProtectedPdf = item.docType == DocType.PDF && item.uriString in lockedUriSet
                if (hideProtectedPdfs && isProtectedPdf) {
                    null
                } else {
                    WidgetRecentDisplayItem(
                        displayName = item.name,
                        typeBadge = badgeForDocType(item.docType),
                        uriString = item.uriString,
                        isProtectedHidden = isProtectedPdf
                    )
                }
            }
            .take(maxItems)
            .toList()
    }

    fun badgeForDocType(docType: DocType): String = when (docType) {
        DocType.PDF -> "PDF"
        DocType.DOCX -> "DOCX"
        DocType.XLSX -> "XLSX"
        DocType.CSV -> "CSV"
        DocType.PPTX -> "PPTX"
        DocType.TXT -> "TXT"
        DocType.MD -> "MD"
        DocType.JSON -> "JSON"
        DocType.HTML -> "HTML"
        DocType.IMAGE -> "IMG"
        DocType.UNSUPPORTED -> "FILE"
    }

    fun createLaunchIntent(
        context: Context,
        actionType: PaperlyWidgetActionType,
        recentUri: String? = null,
        recentName: String? = null,
        slotIndex: Int = 0
    ): Intent {
        val uniqueSuffix = if (actionType == PaperlyWidgetActionType.OPEN_RECENT) {
            "recent/$slotIndex"
        } else {
            actionType.wireValue.lowercase()
        }
        return Intent(context, MainActivity::class.java).apply {
            action = ACTION_WIDGET_LAUNCH
            data = Uri.parse("paperly://widget/$uniqueSuffix")
            putExtra(EXTRA_WIDGET_ACTION, actionType.wireValue)
            if (!recentUri.isNullOrBlank()) {
                putExtra(EXTRA_RECENT_URI, recentUri)
            }
            if (!recentName.isNullOrBlank()) {
                putExtra(EXTRA_RECENT_NAME, recentName)
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
    }

    fun createPendingIntent(
        context: Context,
        actionType: PaperlyWidgetActionType,
        recentUri: String? = null,
        recentName: String? = null,
        slotIndex: Int = 0
    ): PendingIntent {
        val reqCode = actionType.requestCode + slotIndex
        val intent = createLaunchIntent(
            context = context,
            actionType = actionType,
            recentUri = recentUri,
            recentName = recentName,
            slotIndex = slotIndex
        )
        return PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
