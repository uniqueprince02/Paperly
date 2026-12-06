package com.example.model

enum class SlideTextAlign { LEFT, CENTER, RIGHT, JUSTIFY }

enum class SlideVerticalAlign { TOP, MIDDLE, BOTTOM }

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
    PENTAGON,
    HEXAGON,
    STAR,
    CUSTOM_PATH
}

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
    val fontFamily: String = "Sans",
    val shadow: Boolean = false,
    val shadowColorArgb: Int? = null
)

data class SlideParagraph(
    val runs: List<SlideTextRun>,
    val align: SlideTextAlign = SlideTextAlign.LEFT,
    val bullet: String? = null,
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
    val borderColorArgb: Int? = 0xFFD0D5DD.toInt()
)

sealed interface SlideVisualElement {
    val xFrac: Float
    val yFrac: Float
    val wFrac: Float
    val hFrac: Float
    val rotationDeg: Float
    val flipH: Boolean
    val flipV: Boolean

    data class ShapeElement(
        override val xFrac: Float,
        override val yFrac: Float,
        override val wFrac: Float,
        override val hFrac: Float,
        override val rotationDeg: Float = 0f,
        override val flipH: Boolean = false,
        override val flipV: Boolean = false,
        val kind: SlideShapeKind = SlideShapeKind.RECTANGLE,
        val roundRadiusFrac: Float = 0.08f,
        val customPaths: List<List<SlidePathCmd>> = emptyList(),
        val fill: SlideFill? = null,
        val stroke: SlideStroke? = null,
        val textBody: SlideTextBody? = null
    ) : SlideVisualElement

    data class PictureElement(
        override val xFrac: Float,
        override val yFrac: Float,
        override val wFrac: Float,
        override val hFrac: Float,
        override val rotationDeg: Float = 0f,
        override val flipH: Boolean = false,
        override val flipV: Boolean = false,
        val imageBytes: ByteArray,
        val cropLeftFrac: Float = 0f,
        val cropTopFrac: Float = 0f,
        val cropRightFrac: Float = 0f,
        val cropBottomFrac: Float = 0f,
        val stroke: SlideStroke? = null,
        val transparentColorArgb: Int? = null
    ) : SlideVisualElement

    data class TableElement(
        override val xFrac: Float,
        override val yFrac: Float,
        override val wFrac: Float,
        override val hFrac: Float,
        override val rotationDeg: Float = 0f,
        override val flipH: Boolean = false,
        override val flipV: Boolean = false,
        val rows: List<List<SlideTableCell>>,
        val colWidthsFrac: List<Float> = emptyList(),
        val rowHeightsFrac: List<Float> = emptyList()
    ) : SlideVisualElement
}
