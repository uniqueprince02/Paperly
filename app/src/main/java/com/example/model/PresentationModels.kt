package com.example.model

import java.util.UUID

enum class SlideTextAlign { LEFT, CENTER, RIGHT, JUSTIFY }

enum class SlideVerticalAlign { TOP, MIDDLE, BOTTOM }

enum class SlideBulletKind { NONE, BULLET, NUMBERED }

enum class SlideShapeKind {
    RECTANGLE,
    ROUND_RECT,
    ELLIPSE,
    LINE,
    TRIANGLE,
    RIGHT_TRIANGLE,
    DIAMOND,
    ARROW_RIGHT,
    ARROW_LEFT,
    ARROW_UP,
    ARROW_DOWN,
    DOUBLE_ARROW_H,
    PARALLELOGRAM,
    TRAPEZOID,
    PENTAGON,
    HEXAGON,
    STAR,
    STAR_8,
    CLOUD,
    CALLOUT_RECT,
    CALLOUT_OVAL,
    FLOWCHART_PROCESS,
    FLOWCHART_DECISION,
    FLOWCHART_TERMINATOR,
    BRACE_LEFT,
    BRACE_RIGHT,
    CUSTOM_PATH
}

enum class SlideLayoutType(val label: String, val subtitle: String) {
    TITLE_SLIDE("Title Slide", "Main title and subtitle"),
    TITLE_AND_CONTENT("Title & Content", "Heading with bulleted body"),
    SECTION_HEADER("Section Header", "Chapter or topic divider"),
    TWO_CONTENT("Two Content", "Heading with two side-by-side boxes"),
    COMPARISON("Comparison", "Two titled comparison columns"),
    TITLE_ONLY("Title Only", "Top heading with open canvas"),
    BLANK("Blank", "Clean empty slide"),
    CONTENT_WITH_CAPTION("Content w/ Caption", "Side caption beside large box"),
    PICTURE_WITH_CAPTION("Picture w/ Caption", "Image placeholder with caption"),
    VERTICAL_TITLE_AND_TEXT("Vertical Title & Text", "Accent rail title and body"),
    VERTICAL_TITLE_AND_CONTENT("Title & Summary Split", "Wide summary header and content")
}

enum class SlideTransitionType(val label: String, val ooxmlTag: String) {
    NONE("None", ""),
    CUT("Cut", "cut"),
    FADE("Fade", "fade"),
    PUSH("Push", "push"),
    WIPE("Wipe", "wipe"),
    SPLIT("Split", "split"),
    REVEAL("Reveal", "strips"),
    COVER("Cover", "cover"),
    ZOOM("Zoom", "zoom")
}

data class SlideTransitionSpec(
    val type: SlideTransitionType = SlideTransitionType.NONE,
    val durationSec: Float = 0.7f,
    val direction: String = "r"
)

enum class AnimationCategory(val label: String) {
    ENTRANCE("Entrance"),
    EMPHASIS("Emphasis"),
    EXIT("Exit")
}

enum class AnimationEffect(val label: String, val category: AnimationCategory, val presetId: Int) {
    APPEAR("Appear", AnimationCategory.ENTRANCE, 1),
    FADE_IN("Fade In", AnimationCategory.ENTRANCE, 10),
    FLY_IN("Fly In", AnimationCategory.ENTRANCE, 2),
    FLOAT_IN("Float In", AnimationCategory.ENTRANCE, 42),
    ZOOM_IN("Zoom", AnimationCategory.ENTRANCE, 23),
    PULSE("Pulse", AnimationCategory.EMPHASIS, 26),
    SPIN("Spin", AnimationCategory.EMPHASIS, 8),
    FADE_OUT("Fade Out", AnimationCategory.EXIT, 10)
}

enum class AnimationTrigger(val label: String) {
    ON_CLICK("On Click"),
    WITH_PREVIOUS("With Previous"),
    AFTER_PREVIOUS("After Previous")
}

data class SlideObjectAnimation(
    val id: String = UUID.randomUUID().toString(),
    val category: AnimationCategory = AnimationCategory.ENTRANCE,
    val effect: AnimationEffect = AnimationEffect.FADE_IN,
    val trigger: AnimationTrigger = AnimationTrigger.ON_CLICK,
    val durationSec: Float = 0.5f,
    val orderIndex: Int = 1
)

data class SlideComment(
    val id: String = UUID.randomUUID().toString(),
    val author: String = "Paperly User",
    val initials: String = "PU",
    val text: String,
    val createdAtIso: String = "",
    val xFrac: Float = 0.88f,
    val yFrac: Float = 0.12f
)

data class PresentationThemeSpec(
    val id: String,
    val name: String,
    val primaryColorArgb: Int,
    val accentColorArgb: Int,
    val backgroundColorArgb: Int,
    val titleColorArgb: Int,
    val bodyColorArgb: Int,
    val titleFontFamily: String = "Calibri",
    val bodyFontFamily: String = "Calibri"
)

sealed interface SlidePathCmd {
    data class MoveTo(val xNorm: Float, val yNorm: Float) : SlidePathCmd
    data class LineTo(val xNorm: Float, val yNorm: Float) : SlidePathCmd
    data class QuadTo(val cxNorm: Float, val cyNorm: Float, val xNorm: Float, val yNorm: Float) : SlidePathCmd
    data class CubicTo(
        val c1xNorm: Float,
        val c1yNorm: Float,
        val c2xNorm: Float,
        val c2yNorm: Float,
        val xNorm: Float,
        val yNorm: Float
    ) : SlidePathCmd
    data object Close : SlidePathCmd
}

sealed interface SlideFill {
    data class Solid(val colorArgb: Int) : SlideFill
    data class LinearGradient(
        val colors: List<Int>,
        val stops: List<Float>,
        val angleDeg: Float = 0f
    ) : SlideFill
    data class ImageFill(val imageBytes: ByteArray) : SlideFill
}

data class SlideStroke(
    val colorArgb: Int,
    val widthPt: Float = 1f,
    val dashed: Boolean = false
)

data class SlideTextRun(
    val text: String,
    val fontSizePt: Float = 18f,
    val colorArgb: Int = 0xFF000000.toInt(),
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val highlightColorArgb: Int? = null,
    val baselineOffset: Int = 0,
    val fontFamily: String = "Sans",
    val shadow: Boolean = false,
    val shadowColorArgb: Int? = null,
    val shadowRadiusPt: Float = 2.5f,
    val textOutlineColorArgb: Int? = null,
    val textOutlineWidthPt: Float = 0f
)

data class SlideParagraph(
    val runs: List<SlideTextRun>,
    val align: SlideTextAlign = SlideTextAlign.LEFT,
    val bullet: String? = null,
    val bulletKind: SlideBulletKind = if (bullet != null) SlideBulletKind.BULLET else SlideBulletKind.NONE,
    val bulletNumberStart: Int = 1,
    val bulletColorArgb: Int? = null,
    val indentLevel: Int = 0,
    val marginLeftPt: Float = 0f,
    val indentPt: Float = 0f,
    val spaceBeforePt: Float = 0f,
    val spaceAfterPt: Float = 4f,
    val lineSpacingMult: Float = 1.15f
)

data class SlideTextBody(
    val paragraphs: List<SlideParagraph>,
    val verticalAlign: SlideVerticalAlign = SlideVerticalAlign.TOP,
    val marginLeftPt: Float = 7.2f,
    val marginTopPt: Float = 3.6f,
    val marginRightPt: Float = 7.2f,
    val marginBottomPt: Float = 3.6f,
    val wordWrap: Boolean = true
)

data class SlideTableCell(
    val paragraphs: List<SlideParagraph>,
    val fillColorArgb: Int? = null,
    val borderColorArgb: Int? = 0xFFD0D5DD.toInt(),
    val borderWidthPt: Float = 0.75f,
    val verticalAlign: SlideVerticalAlign = SlideVerticalAlign.MIDDLE
)

sealed interface SlideVisualElement {
    val id: String
    val xFrac: Float
    val yFrac: Float
    val wFrac: Float
    val hFrac: Float
    val rotationDeg: Float
    val flipH: Boolean
    val flipV: Boolean
    val opacity: Float
    val hyperlinkUrl: String?
    val altText: String
    val placeholderType: String?
    val animations: List<SlideObjectAnimation>

    data class ShapeElement(
        override val id: String = UUID.randomUUID().toString(),
        override val xFrac: Float,
        override val yFrac: Float,
        override val wFrac: Float,
        override val hFrac: Float,
        override val rotationDeg: Float = 0f,
        override val flipH: Boolean = false,
        override val flipV: Boolean = false,
        override val opacity: Float = 1f,
        override val hyperlinkUrl: String? = null,
        override val altText: String = "",
        override val placeholderType: String? = null,
        override val animations: List<SlideObjectAnimation> = emptyList(),
        val kind: SlideShapeKind = SlideShapeKind.RECTANGLE,
        val roundRadiusFrac: Float = 0.08f,
        val customPaths: List<List<SlidePathCmd>> = emptyList(),
        val fill: SlideFill? = null,
        val stroke: SlideStroke? = null,
        val textBody: SlideTextBody? = null,
        val isInkStroke: Boolean = false
    ) : SlideVisualElement

    data class PictureElement(
        override val id: String = UUID.randomUUID().toString(),
        override val xFrac: Float,
        override val yFrac: Float,
        override val wFrac: Float,
        override val hFrac: Float,
        override val rotationDeg: Float = 0f,
        override val flipH: Boolean = false,
        override val flipV: Boolean = false,
        override val opacity: Float = 1f,
        override val hyperlinkUrl: String? = null,
        override val altText: String = "",
        override val placeholderType: String? = null,
        override val animations: List<SlideObjectAnimation> = emptyList(),
        val imageBytes: ByteArray,
        val cropLeftFrac: Float = 0f,
        val cropTopFrac: Float = 0f,
        val cropRightFrac: Float = 0f,
        val cropBottomFrac: Float = 0f,
        val stroke: SlideStroke? = null,
        val transparentColorArgb: Int? = null
    ) : SlideVisualElement

    data class TableElement(
        override val id: String = UUID.randomUUID().toString(),
        override val xFrac: Float,
        override val yFrac: Float,
        override val wFrac: Float,
        override val hFrac: Float,
        override val rotationDeg: Float = 0f,
        override val flipH: Boolean = false,
        override val flipV: Boolean = false,
        override val opacity: Float = 1f,
        override val hyperlinkUrl: String? = null,
        override val altText: String = "",
        override val placeholderType: String? = null,
        override val animations: List<SlideObjectAnimation> = emptyList(),
        val rows: List<List<SlideTableCell>>,
        val colWidthsFrac: List<Float> = emptyList(),
        val rowHeightsFrac: List<Float> = emptyList()
    ) : SlideVisualElement
}

data class PresentationDocument(
    val slides: List<PptxSlide>,
    val slideWidthPt: Float = 960f,
    val slideHeightPt: Float = 540f,
    val theme: PresentationThemeSpec = PresentationThemes.DEFAULT,
    val originalEntries: Map<String, ByteArray> = emptyMap(),
    val sourceFormat: String = "pptx",
    val dirtySlideIds: Set<String> = emptySet(),
    val structureModified: Boolean = false
)

object PresentationThemes {
    val DEFAULT = PresentationThemeSpec(
        id = "office_classic",
        name = "Classic Crisp",
        primaryColorArgb = 0xFF1E3A8A.toInt(),
        accentColorArgb = 0xFFC4501B.toInt(),
        backgroundColorArgb = 0xFFFFFFFF.toInt(),
        titleColorArgb = 0xFF111827.toInt(),
        bodyColorArgb = 0xFF374151.toInt(),
        titleFontFamily = "Calibri",
        bodyFontFamily = "Calibri"
    )

    val ALL: List<PresentationThemeSpec> = listOf(
        DEFAULT,
        PresentationThemeSpec(
            id = "paperly_warm",
            name = "Warm Ember",
            primaryColorArgb = 0xFFC4501B.toInt(),
            accentColorArgb = 0xFF8C330B.toInt(),
            backgroundColorArgb = 0xFFFAF6F2.toInt(),
            titleColorArgb = 0xFF1F1A17.toInt(),
            bodyColorArgb = 0xFF4A3F38.toInt(),
            titleFontFamily = "Playfair Display",
            bodyFontFamily = "Plus Jakarta Sans"
        ),
        PresentationThemeSpec(
            id = "midnight_slate",
            name = "Midnight",
            primaryColorArgb = 0xFF60A5FA.toInt(),
            accentColorArgb = 0xFF38BDF8.toInt(),
            backgroundColorArgb = 0xFF0F172A.toInt(),
            titleColorArgb = 0xFFF8FAFC.toInt(),
            bodyColorArgb = 0xFFCBD5E1.toInt(),
            titleFontFamily = "Montserrat",
            bodyFontFamily = "Inter"
        ),
        PresentationThemeSpec(
            id = "charcoal_pro",
            name = "Charcoal Pro",
            primaryColorArgb = 0xFFF97316.toInt(),
            accentColorArgb = 0xFFFB923C.toInt(),
            backgroundColorArgb = 0xFF18181B.toInt(),
            titleColorArgb = 0xFFFAFAFA.toInt(),
            bodyColorArgb = 0xFFD4D4D8.toInt(),
            titleFontFamily = "Poppins",
            bodyFontFamily = "Inter"
        ),
        PresentationThemeSpec(
            id = "sunset_canvas",
            name = "Sunset",
            primaryColorArgb = 0xFFFFB703.toInt(),
            accentColorArgb = 0xFFFB8500.toInt(),
            backgroundColorArgb = 0xFF9A3412.toInt(),
            titleColorArgb = 0xFFFFFFFF.toInt(),
            bodyColorArgb = 0xFFFFEDD5.toInt(),
            titleFontFamily = "Fraunces",
            bodyFontFamily = "Plus Jakarta Sans"
        ),
        PresentationThemeSpec(
            id = "emerald_horizon",
            name = "Emerald",
            primaryColorArgb = 0xFF065F46.toInt(),
            accentColorArgb = 0xFF10B981.toInt(),
            backgroundColorArgb = 0xFFF2FBF7.toInt(),
            titleColorArgb = 0xFF064E3B.toInt(),
            bodyColorArgb = 0xFF1F3A32.toInt(),
            titleFontFamily = "Poppins",
            bodyFontFamily = "Inter"
        ),
        PresentationThemeSpec(
            id = "emerald_dark",
            name = "Forest Pine",
            primaryColorArgb = 0xFF34D399.toInt(),
            accentColorArgb = 0xFF10B981.toInt(),
            backgroundColorArgb = 0xFF0A2E23.toInt(),
            titleColorArgb = 0xFFECFDF5.toInt(),
            bodyColorArgb = 0xFFA7F3D0.toInt(),
            titleFontFamily = "Montserrat",
            bodyFontFamily = "Inter"
        ),
        PresentationThemeSpec(
            id = "ocean_blueprint",
            name = "Blueprint",
            primaryColorArgb = 0xFF0284C7.toInt(),
            accentColorArgb = 0xFF0EA5E9.toInt(),
            backgroundColorArgb = 0xFFF0F9FF.toInt(),
            titleColorArgb = 0xFF0C4A6E.toInt(),
            bodyColorArgb = 0xFF1E3A5F.toInt(),
            titleFontFamily = "Inter",
            bodyFontFamily = "Inter"
        ),
        PresentationThemeSpec(
            id = "cobalt_blueprint",
            name = "Cobalt Grid",
            primaryColorArgb = 0xFF38BDF8.toInt(),
            accentColorArgb = 0xFF7DD3FC.toInt(),
            backgroundColorArgb = 0xFF0B2545.toInt(),
            titleColorArgb = 0xFFFFFFFF.toInt(),
            bodyColorArgb = 0xFFBAE6FD.toInt(),
            titleFontFamily = "Oswald",
            bodyFontFamily = "Inter"
        ),
        PresentationThemeSpec(
            id = "royal_plum",
            name = "Royal Plum",
            primaryColorArgb = 0xFFC084FC.toInt(),
            accentColorArgb = 0xFFE879F9.toInt(),
            backgroundColorArgb = 0xFF1E1035.toInt(),
            titleColorArgb = 0xFFFAF5FF.toInt(),
            bodyColorArgb = 0xFFE9D5FF.toInt(),
            titleFontFamily = "Playfair Display",
            bodyFontFamily = "Inter"
        ),
        PresentationThemeSpec(
            id = "crimson_exec",
            name = "Crimson",
            primaryColorArgb = 0xFF991B1B.toInt(),
            accentColorArgb = 0xFFDC2626.toInt(),
            backgroundColorArgb = 0xFFFFFBFB.toInt(),
            titleColorArgb = 0xFF450A0A.toInt(),
            bodyColorArgb = 0xFF3F2E2E.toInt(),
            titleFontFamily = "Lora",
            bodyFontFamily = "Inter"
        ),
        PresentationThemeSpec(
            id = "amber_studio",
            name = "Amber Studio",
            primaryColorArgb = 0xFFB45309.toInt(),
            accentColorArgb = 0xFFF59E0B.toInt(),
            backgroundColorArgb = 0xFFFFFBEB.toInt(),
            titleColorArgb = 0xFF451A03.toInt(),
            bodyColorArgb = 0xFF573B1A.toInt(),
            titleFontFamily = "Fraunces",
            bodyFontFamily = "Plus Jakarta Sans"
        ),
        PresentationThemeSpec(
            id = "sage_minimal",
            name = "Sage Editorial",
            primaryColorArgb = 0xFF3F6212.toInt(),
            accentColorArgb = 0xFF65A30D.toInt(),
            backgroundColorArgb = 0xFFF7F8F3.toInt(),
            titleColorArgb = 0xFF1A2E05.toInt(),
            bodyColorArgb = 0xFF365314.toInt(),
            titleFontFamily = "Lora",
            bodyFontFamily = "Plus Jakarta Sans"
        ),
        PresentationThemeSpec(
            id = "nordic_mono",
            name = "Nordic Noir",
            primaryColorArgb = 0xFFE4E4E7.toInt(),
            accentColorArgb = 0xFFA1A1AA.toInt(),
            backgroundColorArgb = 0xFF09090B.toInt(),
            titleColorArgb = 0xFFFFFFFF.toInt(),
            bodyColorArgb = 0xFFD4D4D8.toInt(),
            titleFontFamily = "JetBrains Mono",
            bodyFontFamily = "Inter"
        )
    )
}
