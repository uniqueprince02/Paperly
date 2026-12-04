package com.example.composer.model

import java.util.UUID

object PageComposerConstants {
    const val A4_WIDTH_MM = 210f
    const val A4_HEIGHT_MM = 297f
    const val DEFAULT_MARGIN_MM = 10f
    const val MIN_SIZE_MM = 12f
    const val DUPLICATE_OFFSET_MM = 5f
    const val SNAP_THRESHOLD_MM = 2.2f
    const val ROTATE_SNAP_THRESHOLD_DEG = 4.5f
    const val LOW_RES_DPI_THRESHOLD = 150
    const val EXPORT_DPI = 300f
    const val MM_PER_INCH = 25.4f
    const val POSITION_MIN_PX = 1
    const val POSITION_MAX_PX = 30
    const val POSITION_DEFAULT_PX = 5
}

enum class ComposerFitMode(val label: String) {
    FILL("Fill"),
    FIT("Fit")
}

enum class ComposerStrokeStyle(val label: String) {
    SOLID("Solid"),
    DASHED("Dashed"),
    DOTTED("Dotted")
}

enum class ComposerCropPreset(val label: String, val ratioWidthOverHeight: Float?) {
    FREE("Free", null),
    SQUARE_1_1("1:1", 1f),
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_3_2("3:2", 3f / 2f),
    RATIO_16_9("16:9", 16f / 9f),
    A4("A4", 210f / 297f),
    ORIGINAL("Original", -1f)
}

enum class AutoStackLayout(val label: String, val subtitle: String) {
    SINGLE_CENTER("1 / Page", "Centered fit on A4"),
    TWO_VERTICAL("2 Vertical", "Top & bottom slots"),
    TWO_HORIZONTAL("2 Side-by-Side", "Left & right slots"),
    GRID_4("4 Grid (2×2)", "Four photos per A4 page"),
    GRID_6("6 Grid (2×3)", "Six photos per A4 page"),
    COLLAGE_FEATURED("Magazine Collage", "1 hero + 2 side slots")
}

enum class ResizeHandle {
    TOP_LEFT,
    TOP,
    TOP_RIGHT,
    RIGHT,
    BOTTOM_RIGHT,
    BOTTOM,
    BOTTOM_LEFT,
    LEFT
}

enum class GroupAlignType(val label: String) {
    LEFT("Left"),
    CENTER_H("Center H"),
    RIGHT("Right"),
    TOP("Top"),
    CENTER_V("Middle"),
    BOTTOM("Bottom")
}

enum class RelativeAlignMode(val label: String) {
    TO_PAGE("To page"),
    TO_SELECTION("To selection")
}

enum class RelativeExtraAction(val label: String) {
    DISTRIBUTE_H("Distribute horizontally"),
    DISTRIBUTE_V("Distribute vertically"),
    SAME_SIZE("Same size"),
    CENTER_BOTH("Centre on page")
}

data class ObjectVisualBoundsMm(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

data class EdgeHitFlags(
    val left: Boolean = false,
    val top: Boolean = false,
    val right: Boolean = false,
    val bottom: Boolean = false
) {
    val any: Boolean get() = left || top || right || bottom
}

enum class SnapGuideOrientation {
    VERTICAL,
    HORIZONTAL
}

enum class SnapGuideKind {
    MARGIN,
    CENTER,
    OBJECT
}

data class SnapGuideLine(
    val orientation: SnapGuideOrientation,
    val positionMm: Float,
    val kind: SnapGuideKind
)

data class ComposerCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
    val cornerRadiusMm: Float = 0f,
    val circleCrop: Boolean = false,
    val preset: ComposerCropPreset = ComposerCropPreset.FREE
) {
    val widthFraction: Float get() = (right - left).coerceIn(0.01f, 1f)
    val heightFraction: Float get() = (bottom - top).coerceIn(0.01f, 1f)
    val isDefault: Boolean
        get() = left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f &&
            cornerRadiusMm <= 0.01f && !circleCrop
}

data class ComposerStroke(
    val enabled: Boolean = false,
    val colorArgb: Long = 0xFFC4501BL,
    val widthPt: Float = 2f,
    val style: ComposerStrokeStyle = ComposerStrokeStyle.SOLID,
    val cornerRadiusMm: Float = 0f,
    val opacity: Float = 1f,
    val shadowEnabled: Boolean = false,
    val shadowBlurPt: Float = 8f,
    val shadowOffsetXPt: Float = 2f,
    val shadowOffsetYPt: Float = 4f,
    val shadowColorArgb: Long = 0x55000000L
)

enum class ComposerLayerType {
    IMAGE,
    TEXT
}

enum class ComposerTextFont(val label: String) {
    PLUS_JAKARTA("Sans"),
    FRAUNCES("Serif"),
    JETBRAINS_MONO("Mono"),
    SYSTEM_SANS("Clean"),
    SYSTEM_SERIF("Classic"),
    CURSIVE("Script")
}

enum class ComposerTextAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

enum class ComposerTextBorderStyle(val label: String) {
    NONE("None"),
    SOLID("Solid"),
    DASHED("Dashed"),
    DOTTED("Dotted"),
    DOUBLE("Double")
}

data class ComposerTextData(
    val text: String = "Tap Edit to customize",
    val font: ComposerTextFont = ComposerTextFont.PLUS_JAKARTA,
    val fontSizePt: Float = 22f,
    val textColorArgb: Long = 0xFF1F1A17L,
    val backgroundColorArgb: Long? = null,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val align: ComposerTextAlign = ComposerTextAlign.CENTER,
    val borderStyle: ComposerTextBorderStyle = ComposerTextBorderStyle.SOLID,
    val borderColorArgb: Long = 0xFFC4501BL,
    val borderWidthPt: Float = 2f,
    val cornerRadiusMm: Float = 4f,
    val paddingMm: Float = 4f
)

data class ComposerImageObject(
    val id: String = UUID.randomUUID().toString(),
    val sourcePath: String = "",
    val displayName: String = "",
    val sourceWidthPx: Int = 1000,
    val sourceHeightPx: Int = 1000,
    val xMm: Float,
    val yMm: Float,
    val widthMm: Float,
    val heightMm: Float,
    val rotationDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val lockAspectRatio: Boolean = true,
    val isLocked: Boolean = false,
    val isVisible: Boolean = true,
    val zIndex: Int = 0,
    val fitMode: ComposerFitMode = ComposerFitMode.FILL,
    val crop: ComposerCropRect = ComposerCropRect(),
    val stroke: ComposerStroke = ComposerStroke(),
    val layerType: ComposerLayerType = ComposerLayerType.IMAGE,
    val textData: ComposerTextData? = null
) {
    val centerXMm: Float get() = xMm + widthMm / 2f
    val centerYMm: Float get() = yMm + heightMm / 2f
    val rightMm: Float get() = xMm + widthMm
    val bottomMm: Float get() = yMm + heightMm
}

data class ComposerPage(
    val id: String = UUID.randomUUID().toString(),
    val images: List<ComposerImageObject> = emptyList()
)

data class ComposerHistorySnapshot(
    val pages: List<ComposerPage>,
    val activePageIndex: Int,
    val selectedIds: Set<String>
)
