package com.example.model

enum class SheetBorderStyle {
    NONE,
    THIN,
    MEDIUM,
    THICK,
    DASHED,
    DOTTED,
    DOUBLE
}

data class SheetBorderEdge(
    val style: SheetBorderStyle = SheetBorderStyle.NONE,
    val colorArgb: Int = 0xFF000000.toInt()
)

data class SheetCellBorders(
    val top: SheetBorderEdge = SheetBorderEdge(),
    val right: SheetBorderEdge = SheetBorderEdge(),
    val bottom: SheetBorderEdge = SheetBorderEdge(),
    val left: SheetBorderEdge = SheetBorderEdge()
) {
    val hasAny: Boolean
        get() = top.style != SheetBorderStyle.NONE ||
            right.style != SheetBorderStyle.NONE ||
            bottom.style != SheetBorderStyle.NONE ||
            left.style != SheetBorderStyle.NONE
}

enum class SheetHAlign {
    GENERAL,
    LEFT,
    CENTER,
    RIGHT
}

enum class SheetVAlign {
    TOP,
    MIDDLE,
    BOTTOM
}

data class SheetCellStyle(
    val fontFamily: String = "Sans",
    val fontSizeSp: Float = 11f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val textColorArgb: Int? = null,
    val fillColorArgb: Int? = null,
    val borders: SheetCellBorders = SheetCellBorders(),
    val hAlign: SheetHAlign = SheetHAlign.GENERAL,
    val vAlign: SheetVAlign = SheetVAlign.BOTTOM,
    val wrapText: Boolean = false,
    val textRotationDeg: Int = 0,
    val indent: Int = 0,
    val numberFormat: String? = null,
    val numFmtId: Int = 0,
    val xfIndex: Int = -1
)

data class CellCoord(
    val row: Int,
    val col: Int
)

data class CellRange(
    val startRow: Int,
    val startCol: Int,
    val endRow: Int,
    val endCol: Int
) {
    val minRow: Int get() = minOf(startRow, endRow)
    val maxRow: Int get() = maxOf(startRow, endRow)
    val minCol: Int get() = minOf(startCol, endCol)
    val maxCol: Int get() = maxOf(startCol, endCol)

    fun contains(row: Int, col: Int): Boolean =
        row in minRow..maxRow && col in minCol..maxCol

    fun normalized(): CellRange = CellRange(minRow, minCol, maxRow, maxCol)

    val cellCount: Long
        get() = (maxRow - minRow + 1).toLong() * (maxCol - minCol + 1).toLong()
}

enum class ConditionalRuleType {
    GREATER_THAN,
    LESS_THAN,
    EQUAL_TO,
    TEXT_CONTAINS,
    DUPLICATES
}

data class ConditionalFormatRule(
    val id: String = java.util.UUID.randomUUID().toString(),
    val range: CellRange,
    val type: ConditionalRuleType,
    val value1: String = "",
    val fillColorArgb: Int = 0xFFFEE2E2.toInt(),
    val textColorArgb: Int = 0xFF991B1B.toInt()
)

data class SheetEmbeddedImage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val fromRow: Int,
    val fromCol: Int,
    val toRow: Int,
    val toCol: Int,
    val imageBytes: ByteArray,
    val mimeType: String = "image/png"
)

data class SheetPageSetup(
    val landscape: Boolean = false,
    val paperSize: Int = 9, // 9 = A4, 1 = Letter
    val fitToWidth: Int = 1,
    val fitToHeight: Int = 0,
    val marginLeftIn: Float = 0.5f,
    val marginRightIn: Float = 0.5f,
    val marginTopIn: Float = 0.6f,
    val marginBottomIn: Float = 0.6f
)

enum class SheetViewMode(val label: String) {
    FIT_SHEET("Fit sheet"),
    GRID("Grid"),
    PAGE("Page")
}

object SheetCellKey {
    fun of(row: Int, col: Int): Long = (row.toLong() shl 20) or (col.toLong() and 0xFFFFFL)
    fun rowOf(key: Long): Int = (key shr 20).toInt()
    fun colOf(key: Long): Int = (key and 0xFFFFFL).toInt()
}
