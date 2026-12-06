package com.example.ui.spreadsheet

import android.content.Context
import com.example.model.CellCoord
import com.example.model.CellRange
import com.example.model.ConditionalFormatRule
import com.example.model.ConditionalRuleType
import com.example.model.CsvDelimiter
import com.example.model.SheetBorderEdge
import com.example.model.SheetBorderStyle
import com.example.model.SheetCellBorders
import com.example.model.SheetCellKey
import com.example.model.SheetCellStyle
import com.example.model.SheetHAlign
import com.example.model.SheetPageSetup
import com.example.model.SheetVAlign
import com.example.model.SpreadsheetSheet
import com.example.model.SpreadsheetWorkbook
import com.example.service.SpreadsheetFormulaEngine
import com.example.service.SpreadsheetFormatter
import com.example.service.SpreadsheetService
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import kotlin.math.abs

data class SpreadsheetHistoryEntry(
    val workbook: SpreadsheetWorkbook,
    val activeCell: CellCoord,
    val selection: CellRange
)

class SpreadsheetUndoManager(private val maxSteps: Int = 120) {
    private val undoStack = ArrayDeque<SpreadsheetHistoryEntry>()
    private val redoStack = ArrayDeque<SpreadsheetHistoryEntry>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoCount: Int get() = undoStack.size
    val redoCount: Int get() = redoStack.size

    fun recordBeforeMutation(snapshot: SpreadsheetHistoryEntry) {
        if (undoStack.lastOrNull() == snapshot) return
        undoStack.addLast(snapshot)
        while (undoStack.size > maxSteps) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(current: SpreadsheetHistoryEntry): SpreadsheetHistoryEntry? {
        if (undoStack.isEmpty()) return null
        redoStack.addLast(current)
        return undoStack.removeLast()
    }

    fun redo(current: SpreadsheetHistoryEntry): SpreadsheetHistoryEntry? {
        if (redoStack.isEmpty()) return null
        undoStack.addLast(current)
        return redoStack.removeLast()
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}

data class CellClipboardData(
    val values: List<List<String>>,
    val styles: List<List<SheetCellStyle?>>,
    val isCut: Boolean = false,
    val sourceSheetIdx: Int = 0,
    val sourceRange: CellRange? = null
) {
    fun toPlainTsv(): String = values.joinToString("\n") { row ->
        row.joinToString("\t") { cell -> cell }
    }
}

data class SpreadsheetSearchMatch(
    val sheetIndex: Int,
    val row: Int,
    val col: Int,
    val cellRef: String
)

object SpreadsheetOperations {

    fun ensureGridBounds(sheet: SpreadsheetSheet, minRows: Int, minCols: Int): SpreadsheetSheet {
        val currentCols = maxOf(sheet.rows.maxOfOrNull { it.size } ?: 0, minCols).coerceAtLeast(3)
        val rowsNeeded = maxOf(sheet.rows.size, minRows).coerceAtLeast(2)
        val resized = (0 until rowsNeeded).map { r ->
            val existing = sheet.rows.getOrNull(r) ?: emptyList()
            if (existing.size >= currentCols) existing else existing + List(currentCols - existing.size) { "" }
        }
        return sheet.copy(rows = resized)
    }

    fun applyCellInput(
        sheet: SpreadsheetSheet,
        row: Int,
        col: Int,
        rawText: String,
        date1904: Boolean = false
    ): SpreadsheetSheet {
        val bounded = ensureGridBounds(sheet, row + 1, col + 1)
        val key = SheetCellKey.of(row, col)
        val existingStyle = bounded.cellStyles[key]
        val isExplicitText = existingStyle?.numberFormat == "@"

        val newRows = bounded.rows.mapIndexed { rIdx, rList ->
            if (rIdx != row) rList else rList.mapIndexed { cIdx, oldVal ->
                if (cIdx != col) oldVal else {
                    if (isExplicitText || rawText.startsWith("=")) rawText
                    else SpreadsheetFormatter.parseSmartInput(rawText, date1904).storedValue
                }
            }
        }

        val newStyles = bounded.cellStyles.toMutableMap()
        if (!isExplicitText && !rawText.startsWith("=")) {
            val smart = SpreadsheetFormatter.parseSmartInput(rawText, date1904)
            if (smart.suggestedFormat != null) {
                val base = existingStyle ?: SheetCellStyle()
                // Only auto-apply suggested format if cell didn't already have an explicit non-General format
                if (base.numberFormat.isNullOrBlank() || base.numberFormat.equals("General", true)) {
                    newStyles[key] = base.copy(numberFormat = smart.suggestedFormat)
                }
            }
        }

        return bounded.copy(rows = newRows, cellStyles = newStyles)
    }

    fun applyStyleToRanges(
        sheet: SpreadsheetSheet,
        ranges: List<CellRange>,
        transform: (SheetCellStyle) -> SheetCellStyle
    ): SpreadsheetSheet {
        val styles = sheet.cellStyles.toMutableMap()
        var maxR = sheet.rows.size
        var maxC = sheet.rows.maxOfOrNull { it.size } ?: 3
        ranges.forEach { rawRange ->
            val r = rawRange.normalized()
            val endR = minOf(r.maxRow, maxOf(sheet.rows.size + 20, 200))
            val endC = minOf(r.maxCol, maxOf((sheet.rows.firstOrNull()?.size ?: 10) + 10, 52))
            maxR = maxOf(maxR, endR + 1)
            maxC = maxOf(maxC, endC + 1)
            for (row in r.minRow..endR) {
                for (col in r.minCol..endC) {
                    val key = SheetCellKey.of(row, col)
                    val updated = transform(styles[key] ?: SheetCellStyle())
                    styles[key] = updated
                }
            }
        }
        return ensureGridBounds(sheet, maxR, maxC).copy(cellStyles = styles)
    }

    fun applyBordersToRange(
        sheet: SpreadsheetSheet,
        range: CellRange,
        mode: String, // ALL, OUTER, NONE, TOP, BOTTOM, LEFT, RIGHT
        borderStyle: SheetBorderStyle = SheetBorderStyle.THIN,
        colorArgb: Int = 0xFF1F2937.toInt()
    ): SpreadsheetSheet {
        val r = range.normalized()
        val styles = sheet.cellStyles.toMutableMap()
        val edge = SheetBorderEdge(borderStyle, colorArgb)
        val none = SheetBorderEdge(SheetBorderStyle.NONE, 0xFF000000.toInt())
        val endR = minOf(r.maxRow, sheet.rows.size + 50)
        val endC = minOf(r.maxCol, (sheet.rows.firstOrNull()?.size ?: 20) + 20)
        for (row in r.minRow..endR) {
            for (col in r.minCol..endC) {
                val key = SheetCellKey.of(row, col)
                val cur = styles[key] ?: SheetCellStyle()
                val nextBorders = when (mode) {
                    "NONE" -> SheetCellBorders()
                    "ALL" -> SheetCellBorders(edge, edge, edge, edge)
                    "OUTER" -> SheetCellBorders(
                        top = if (row == r.minRow) edge else cur.borders.top,
                        bottom = if (row == endR) edge else cur.borders.bottom,
                        left = if (col == r.minCol) edge else cur.borders.left,
                        right = if (col == endC) edge else cur.borders.right
                    )
                    "TOP" -> cur.borders.copy(top = if (row == r.minRow) edge else cur.borders.top)
                    "BOTTOM" -> cur.borders.copy(bottom = if (row == endR) edge else cur.borders.bottom)
                    "LEFT" -> cur.borders.copy(left = if (col == r.minCol) edge else cur.borders.left)
                    "RIGHT" -> cur.borders.copy(right = if (col == endC) edge else cur.borders.right)
                    else -> cur.borders
                }
                styles[key] = cur.copy(borders = nextBorders)
            }
        }
        return sheet.copy(cellStyles = styles)
    }

    fun clearRange(
        sheet: SpreadsheetSheet,
        ranges: List<CellRange>,
        clearContents: Boolean,
        clearFormats: Boolean
    ): SpreadsheetSheet {
        val newRows = sheet.rows.map { it.toMutableList() }.toMutableList()
        val newStyles = sheet.cellStyles.toMutableMap()
        val newComments = sheet.comments.toMutableMap()
        val newHyperlinks = sheet.hyperlinks.toMutableMap()
        ranges.forEach { rawRange ->
            val r = rawRange.normalized()
            for (row in r.minRow..minOf(r.maxRow, newRows.lastIndex)) {
                for (col in r.minCol..minOf(r.maxCol, newRows[row].lastIndex)) {
                    val key = SheetCellKey.of(row, col)
                    if (clearContents) {
                        newRows[row][col] = ""
                        if (clearFormats) {
                            newComments.remove(key)
                            newHyperlinks.remove(key)
                        }
                    }
                    if (clearFormats) {
                        newStyles.remove(key)
                    }
                }
            }
        }
        return sheet.copy(
            rows = newRows.map { it.toList() },
            cellStyles = newStyles,
            comments = newComments,
            hyperlinks = newHyperlinks
        )
    }

    fun copyRange(sheet: SpreadsheetSheet, sheetIdx: Int, range: CellRange, isCut: Boolean): CellClipboardData {
        val r = range.normalized()
        val vals = mutableListOf<List<String>>()
        val sty = mutableListOf<List<SheetCellStyle?>>()
        for (row in r.minRow..minOf(r.maxRow, sheet.rows.lastIndex)) {
            val rowVals = mutableListOf<String>()
            val rowStyles = mutableListOf<SheetCellStyle?>()
            for (col in r.minCol..minOf(r.maxCol, (sheet.rows.getOrNull(row)?.lastIndex ?: 0))) {
                rowVals.add(sheet.rows.getOrNull(row)?.getOrNull(col).orEmpty())
                rowStyles.add(sheet.cellStyles[SheetCellKey.of(row, col)])
            }
            vals.add(rowVals)
            sty.add(rowStyles)
        }
        return CellClipboardData(vals, sty, isCut = isCut, sourceSheetIdx = sheetIdx, sourceRange = r)
    }

    fun pasteAt(
        sheet: SpreadsheetSheet,
        targetRow: Int,
        targetCol: Int,
        clipboard: CellClipboardData,
        valuesOnly: Boolean = false,
        workbook: SpreadsheetWorkbook? = null
    ): SpreadsheetSheet {
        val pasteRows = clipboard.values.size.coerceAtLeast(1)
        val pasteCols = (clipboard.values.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1)
        val bounded = ensureGridBounds(sheet, targetRow + pasteRows, targetCol + pasteCols)
        val newRows = bounded.rows.map { it.toMutableList() }.toMutableList()
        val newStyles = bounded.cellStyles.toMutableMap()

        for (rOff in 0 until pasteRows) {
            for (cOff in 0 until pasteCols) {
                val r = targetRow + rOff
                val c = targetCol + cOff
                var v = clipboard.values.getOrNull(rOff)?.getOrNull(cOff).orEmpty()
                if (valuesOnly && v.startsWith("=") && workbook != null) {
                    v = SpreadsheetFormulaEngine.evaluateDisplay(
                        workbook,
                        clipboard.sourceSheetIdx.coerceIn(0, workbook.sheets.lastIndex),
                        (clipboard.sourceRange?.minRow ?: 0) + rOff,
                        (clipboard.sourceRange?.minCol ?: 0) + cOff
                    )
                }
                newRows[r][c] = v
                if (!valuesOnly) {
                    val s = clipboard.styles.getOrNull(rOff)?.getOrNull(cOff)
                    val key = SheetCellKey.of(r, c)
                    if (s != null) newStyles[key] = s
                }
            }
        }
        return bounded.copy(rows = newRows.map { it.toList() }, cellStyles = newStyles)
    }

    fun toggleMerge(sheet: SpreadsheetSheet, range: CellRange): Pair<SpreadsheetSheet, Boolean> {
        val r = range.normalized()
        if (r.minRow == r.maxRow && r.minCol == r.maxCol) {
            val hit = sheet.merges.firstOrNull { it.contains(r.minRow, r.minCol) } ?: return sheet to false
            return sheet.copy(merges = sheet.merges.filterNot { it == hit }) to false
        }
        val overlapping = sheet.merges.filter { m ->
            m.minRow <= r.maxRow && m.maxRow >= r.minRow && m.minCol <= r.maxCol && m.maxCol >= r.minCol
        }
        return if (overlapping.any { it == r }) {
            sheet.copy(merges = sheet.merges.filterNot { it == r }) to false
        } else {
            val cleaned = sheet.merges.filterNot { it in overlapping } + r
            sheet.copy(merges = cleaned) to true
        }
    }

    fun fillDown(sheet: SpreadsheetSheet, range: CellRange): SpreadsheetSheet {
        val r = range.normalized()
        if (r.maxRow <= r.minRow) return sheet
        val bounded = ensureGridBounds(sheet, r.maxRow + 1, r.maxCol + 1)
        val newRows = bounded.rows.map { it.toMutableList() }.toMutableList()
        val newStyles = bounded.cellStyles.toMutableMap()

        for (col in r.minCol..r.maxCol) {
            val topVal = newRows[r.minRow][col]
            val topStyle = newStyles[SheetCellKey.of(r.minRow, col)]
            val secondVal = if (r.maxRow - r.minRow >= 2) newRows.getOrNull(r.minRow + 1)?.getOrNull(col) else null
            val n1 = topVal.toDoubleOrNull()
            val n2 = secondVal?.toDoubleOrNull()
            val hasStep = n1 != null && n2 != null && r.minRow + 1 < r.maxRow && abs(n2 - n1) > 1e-12

            for (row in (r.minRow + 1)..r.maxRow) {
                val offset = row - r.minRow
                newRows[row][col] = when {
                    topVal.startsWith("=") -> "=" + shiftFormulaCoordinates(topVal.drop(1), offset, 0)
                    hasStep -> SpreadsheetFormatter.formatGeneralNumber(n1!! + (n2!! - n1) * offset)
                    else -> topVal
                }
                if (topStyle != null) {
                    newStyles[SheetCellKey.of(row, col)] = topStyle
                }
            }
        }
        return bounded.copy(rows = newRows.map { it.toList() }, cellStyles = newStyles)
    }

    fun fillRight(sheet: SpreadsheetSheet, range: CellRange): SpreadsheetSheet {
        val r = range.normalized()
        if (r.maxCol <= r.minCol) return sheet
        val bounded = ensureGridBounds(sheet, r.maxRow + 1, r.maxCol + 1)
        val newRows = bounded.rows.map { it.toMutableList() }.toMutableList()
        val newStyles = bounded.cellStyles.toMutableMap()

        for (row in r.minRow..r.maxRow) {
            val leftVal = newRows[row][r.minCol]
            val leftStyle = newStyles[SheetCellKey.of(row, r.minCol)]
            for (col in (r.minCol + 1)..r.maxCol) {
                val offset = col - r.minCol
                newRows[row][col] = if (leftVal.startsWith("=")) {
                    "=" + shiftFormulaCoordinates(leftVal.drop(1), 0, offset)
                } else {
                    leftVal
                }
                if (leftStyle != null) {
                    newStyles[SheetCellKey.of(row, col)] = leftStyle
                }
            }
        }
        return bounded.copy(rows = newRows.map { it.toList() }, cellStyles = newStyles)
    }

    private fun shiftFormulaCoordinates(expr: String, dRow: Int, dCol: Int): String {
        val refRegex = Regex("(\\$?)([A-Z]{1,3})(\\$?)(\\d{1,7})")
        val sb = StringBuilder()
        var i = 0
        var inQuotes = false
        while (i < expr.length) {
            val ch = expr[i]
            if (ch == '"') {
                inQuotes = !inQuotes
                sb.append(ch)
                i++
                continue
            }
            if (!inQuotes && (ch == '$' || ch in 'A'..'Z')) {
                val m = refRegex.matchAt(expr, i)
                val prevOk = i == 0 || (!expr[i - 1].isLetterOrDigit() && expr[i - 1] != '_')
                val nextIdx = m?.range?.last?.plus(1) ?: i
                val nextOk = nextIdx >= expr.length || (expr[nextIdx] != '(' && !expr[nextIdx].isLetterOrDigit())
                if (m != null && prevOk && nextOk) {
                    val absCol = m.groupValues[1] == "$"
                    val cIdx = SpreadsheetFormulaEngine.colLettersToIndex(m.groupValues[2])
                    val absRow = m.groupValues[3] == "$"
                    val rNum = m.groupValues[4].toIntOrNull()
                    if (cIdx != null && rNum != null) {
                        val nc = if (absCol) cIdx else (cIdx + dCol).coerceAtLeast(0)
                        val nr = if (absRow) rNum else (rNum + dRow).coerceAtLeast(1)
                        sb.append(if (absCol) "$" else "")
                        sb.append(colIndexToLetter(nc))
                        sb.append(if (absRow) "$" else "")
                        sb.append(nr)
                        i = nextIdx
                        continue
                    }
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    private fun colIndexToLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }

    fun insertRow(sheet: SpreadsheetSheet, atRow: Int): SpreadsheetSheet {
        val cols = sheet.rows.maxOfOrNull { it.size } ?: 3
        val target = atRow.coerceIn(0, sheet.rows.size)
        val newRows = sheet.rows.toMutableList().apply { add(target, List(cols) { "" }) }
        val newStyles = mutableMapOf<Long, SheetCellStyle>()
        sheet.cellStyles.forEach { (k, v) ->
            val r = SheetCellKey.rowOf(k)
            val c = SheetCellKey.colOf(k)
            newStyles[SheetCellKey.of(if (r >= target) r + 1 else r, c)] = v
        }
        val newHeights = sheet.rowHeightsPt.mapKeys { (r, _) -> if (r >= target) r + 1 else r }
        val newHidden = sheet.hiddenRows.map { r -> if (r >= target) r + 1 else r }.toSet()
        val newComments = sheet.comments.mapKeys { (k, _) ->
            val r = SheetCellKey.rowOf(k); val c = SheetCellKey.colOf(k)
            SheetCellKey.of(if (r >= target) r + 1 else r, c)
        }
        val newLinks = sheet.hyperlinks.mapKeys { (k, _) ->
            val r = SheetCellKey.rowOf(k); val c = SheetCellKey.colOf(k)
            SheetCellKey.of(if (r >= target) r + 1 else r, c)
        }
        val newMerges = sheet.merges.map { m ->
            val s = if (m.minRow >= target) m.minRow + 1 else m.minRow
            val e = if (m.maxRow >= target) m.maxRow + 1 else m.maxRow
            CellRange(s, m.minCol, e, m.maxCol)
        }
        return sheet.copy(
            rows = newRows,
            cellStyles = newStyles,
            rowHeightsPt = newHeights,
            hiddenRows = newHidden,
            comments = newComments,
            hyperlinks = newLinks,
            merges = newMerges
        )
    }

    fun deleteRow(sheet: SpreadsheetSheet, rowIdx: Int): SpreadsheetSheet {
        if (sheet.rows.size <= 1 || rowIdx !in sheet.rows.indices) return sheet
        val newRows = sheet.rows.toMutableList().apply { removeAt(rowIdx) }
        val newStyles = mutableMapOf<Long, SheetCellStyle>()
        sheet.cellStyles.forEach { (k, v) ->
            val r = SheetCellKey.rowOf(k); val c = SheetCellKey.colOf(k)
            if (r < rowIdx) newStyles[k] = v
            else if (r > rowIdx) newStyles[SheetCellKey.of(r - 1, c)] = v
        }
        val newHeights = sheet.rowHeightsPt.filterKeys { it != rowIdx }.mapKeys { (r, _) -> if (r > rowIdx) r - 1 else r }
        val newHidden = sheet.hiddenRows.filter { it != rowIdx }.map { r -> if (r > rowIdx) r - 1 else r }.toSet()
        val newComments = sheet.comments.filterKeys { SheetCellKey.rowOf(it) != rowIdx }.mapKeys { (k, _) ->
            val r = SheetCellKey.rowOf(k); val c = SheetCellKey.colOf(k)
            SheetCellKey.of(if (r > rowIdx) r - 1 else r, c)
        }
        val newLinks = sheet.hyperlinks.filterKeys { SheetCellKey.rowOf(it) != rowIdx }.mapKeys { (k, _) ->
            val r = SheetCellKey.rowOf(k); val c = SheetCellKey.colOf(k)
            SheetCellKey.of(if (r > rowIdx) r - 1 else r, c)
        }
        val newMerges = sheet.merges.mapNotNull { m ->
            when {
                m.maxRow < rowIdx -> m
                m.minRow > rowIdx -> CellRange(m.minRow - 1, m.minCol, m.maxRow - 1, m.maxCol)
                m.minRow == m.maxRow -> null
                else -> CellRange(m.minRow, m.minCol, m.maxRow - 1, m.maxCol)
            }
        }
        return sheet.copy(
            rows = newRows,
            cellStyles = newStyles,
            rowHeightsPt = newHeights,
            hiddenRows = newHidden,
            comments = newComments,
            hyperlinks = newLinks,
            merges = newMerges
        )
    }

    fun insertColumn(sheet: SpreadsheetSheet, atCol: Int): SpreadsheetSheet {
        val maxC = sheet.rows.maxOfOrNull { it.size } ?: 3
        val target = atCol.coerceIn(0, maxC)
        val newRows = sheet.rows.map { r ->
            r.toMutableList().apply { add(target.coerceIn(0, size), "") }.toList()
        }
        val newStyles = mutableMapOf<Long, SheetCellStyle>()
        sheet.cellStyles.forEach { (k, v) ->
            val r = SheetCellKey.rowOf(k); val c = SheetCellKey.colOf(k)
            newStyles[SheetCellKey.of(r, if (c >= target) c + 1 else c)] = v
        }
        val newWidths = sheet.colWidthsPt.mapKeys { (c, _) -> if (c >= target) c + 1 else c }
        val newHidden = sheet.hiddenCols.map { c -> if (c >= target) c + 1 else c }.toSet()
        val newComments = sheet.comments.mapKeys { (k, _) ->
            val r = SheetCellKey.rowOf(k); val c = SheetCellKey.colOf(k)
            SheetCellKey.of(r, if (c >= target) c + 1 else c)
        }
        val newLinks = sheet.hyperlinks.mapKeys { (k, _) ->
            val r = SheetCellKey.rowOf(k); val c = SheetCellKey.colOf(k)
            SheetCellKey.of(r, if (c >= target) c + 1 else c)
        }
        val newMerges = sheet.merges.map { m ->
            val s = if (m.minCol >= target) m.minCol + 1 else m.minCol
            val e = if (m.maxCol >= target) m.maxCol + 1 else m.maxCol
            CellRange(m.minRow, s, m.maxRow, e)
        }
        return sheet.copy(
            rows = newRows,
            cellStyles = newStyles,
            colWidthsPt = newWidths,
            hiddenCols = newHidden,
            comments = newComments,
            hyperlinks = newLinks,
            merges = newMerges
        )
    }

    fun deleteColumn(sheet: SpreadsheetSheet, colIdx: Int): SpreadsheetSheet {
        val maxC = sheet.rows.maxOfOrNull { it.size } ?: 0
        if (maxC <= 1 || colIdx !in 0 until maxC) return sheet
        val newRows = sheet.rows.map { r ->
            if (colIdx < r.size) r.toMutableList().apply { removeAt(colIdx) }.toList() else r
        }
        val newStyles = mutableMapOf<Long, SheetCellStyle>()
        sheet.cellStyles.forEach { (k, v) ->
            val r = SheetCellKey.rowOf(k); val c = SheetCellKey.colOf(k)
            if (c < colIdx) newStyles[k] = v
            else if (c > colIdx) newStyles[SheetCellKey.of(r, c - 1)] = v
        }
        val newWidths = sheet.colWidthsPt.filterKeys { it != colIdx }.mapKeys { (c, _) -> if (c > colIdx) c - 1 else c }
        val newHidden = sheet.hiddenCols.filter { it != colIdx }.map { c -> if (c > colIdx) c - 1 else c }.toSet()
        val newComments = sheet.comments.filterKeys { SheetCellKey.colOf(it) != colIdx }.mapKeys { (k, _) ->
            val r = SheetCellKey.rowOf(k); val c = SheetCellKey.colOf(k)
            SheetCellKey.of(r, if (c > colIdx) c - 1 else c)
        }
        val newLinks = sheet.hyperlinks.filterKeys { SheetCellKey.colOf(it) != colIdx }.mapKeys { (k, _) ->
            val r = SheetCellKey.rowOf(k); val c = SheetCellKey.colOf(k)
            SheetCellKey.of(r, if (c > colIdx) c - 1 else c)
        }
        val newMerges = sheet.merges.mapNotNull { m ->
            when {
                m.maxCol < colIdx -> m
                m.minCol > colIdx -> CellRange(m.minRow, m.minCol - 1, m.maxRow, m.maxCol - 1)
                m.minCol == m.maxCol -> null
                else -> CellRange(m.minRow, m.minCol, m.maxRow, m.maxCol - 1)
            }
        }
        return sheet.copy(
            rows = newRows,
            cellStyles = newStyles,
            colWidthsPt = newWidths,
            hiddenCols = newHidden,
            comments = newComments,
            hyperlinks = newLinks,
            merges = newMerges
        )
    }

    fun sortColumn(
        sheet: SpreadsheetSheet,
        colIdx: Int,
        ascending: Boolean,
        keepHeaderRow: Boolean = true
    ): SpreadsheetSheet {
        val headerCount = if (keepHeaderRow && sheet.rows.size > 1) 1 else 0
        if (sheet.rows.size <= headerCount + 1) return sheet
        val indices = (headerCount until sheet.rows.size).toList()
        val sortedIndices = indices.sortedWith { rA, rB ->
            val aStr = SpreadsheetFormulaEngine.evaluateDisplay(sheet, rA, colIdx)
            val bStr = SpreadsheetFormulaEngine.evaluateDisplay(sheet, rB, colIdx)
            val aNum = aStr.replace(",", "").replace("%", "").toDoubleOrNull()
            val bNum = bStr.replace(",", "").replace("%", "").toDoubleOrNull()
            val cmp = when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                else -> aStr.compareTo(bStr, ignoreCase = true)
            }
            if (ascending) cmp else -cmp
        }
        val newRows = MutableList(sheet.rows.size) { r -> sheet.rows[r] }
        val newStyles = sheet.cellStyles.filterKeys { SheetCellKey.rowOf(it) < headerCount }.toMutableMap()
        val oldColsCount = sheet.rows.maxOfOrNull { it.size } ?: 0
        sortedIndices.forEachIndexed { idx, srcRow ->
            val destRow = headerCount + idx
            newRows[destRow] = sheet.rows[srcRow]
            for (c in 0 until oldColsCount) {
                sheet.cellStyles[SheetCellKey.of(srcRow, c)]?.let { s ->
                    newStyles[SheetCellKey.of(destRow, c)] = s
                }
            }
        }
        return sheet.copy(rows = newRows, cellStyles = newStyles)
    }

    fun findMatches(
        workbook: SpreadsheetWorkbook,
        activeSheetIndex: Int,
        query: String,
        matchCase: Boolean,
        wholeCell: Boolean,
        searchInFormulas: Boolean,
        allSheets: Boolean
    ): List<SpreadsheetSearchMatch> {
        if (query.isEmpty()) return emptyList()
        val results = mutableListOf<SpreadsheetSearchMatch>()
        val targetSheets = if (allSheets) workbook.sheets.indices.toList() else listOf(activeSheetIndex)
        targetSheets.forEach { sIdx ->
            val sheet = workbook.sheets.getOrNull(sIdx) ?: return@forEach
            sheet.rows.forEachIndexed { r, row ->
                row.forEachIndexed { c, raw ->
                    val haystack = if (searchInFormulas) raw else SpreadsheetFormulaEngine.evaluateDisplay(workbook, sIdx, r, c)
                    val matched = if (wholeCell) {
                        haystack.equals(query, ignoreCase = !matchCase)
                    } else {
                        haystack.contains(query, ignoreCase = !matchCase)
                    }
                    if (matched) {
                        results.add(
                            SpreadsheetSearchMatch(
                                sheetIndex = sIdx,
                                row = r,
                                col = c,
                                cellRef = "${colIndexToLetter(c)}${r + 1}"
                            )
                        )
                    }
                }
            }
        }
        return results
    }

    fun evaluateConditionalHighlight(
        sheet: SpreadsheetSheet,
        row: Int,
        col: Int,
        displayVal: String
    ): Pair<Int?, Int?> {
        for (rule in sheet.conditionalRules) {
            if (!rule.range.contains(row, col)) continue
            val matched = when (rule.type) {
                ConditionalRuleType.GREATER_THAN -> {
                    val cellNum = displayVal.replace(",", "").replace("%", "").toDoubleOrNull()
                    val cmp = rule.value1.toDoubleOrNull()
                    cellNum != null && cmp != null && cellNum > cmp
                }
                ConditionalRuleType.LESS_THAN -> {
                    val cellNum = displayVal.replace(",", "").replace("%", "").toDoubleOrNull()
                    val cmp = rule.value1.toDoubleOrNull()
                    cellNum != null && cmp != null && cellNum < cmp
                }
                ConditionalRuleType.EQUAL_TO -> {
                    displayVal.equals(rule.value1, ignoreCase = true)
                }
                ConditionalRuleType.TEXT_CONTAINS -> {
                    rule.value1.isNotEmpty() && displayVal.contains(rule.value1, ignoreCase = true)
                }
                ConditionalRuleType.DUPLICATES -> {
                    if (displayVal.isBlank()) false else {
                        var count = 0
                        val nr = rule.range.normalized()
                        outer@ for (rr in nr.minRow..minOf(nr.maxRow, sheet.rows.lastIndex)) {
                            for (cc in nr.minCol..minOf(nr.maxCol, sheet.rows[rr].lastIndex)) {
                                val v = SpreadsheetFormulaEngine.evaluateDisplay(sheet, rr, cc)
                                if (v == displayVal) {
                                    count++
                                    if (count >= 2) break@outer
                                }
                            }
                        }
                        count >= 2
                    }
                }
            }
            if (matched) return rule.fillColorArgb to rule.textColorArgb
        }
        return null to null
    }
}

// --- Autosave Draft Persistence ---

@Serializable
private data class DraftStyleDto(
    val fontFamily: String = "Sans",
    val fontSizeSp: Float = 11f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val textColorArgb: Int? = null,
    val fillColorArgb: Int? = null,
    val topStyle: String = "NONE",
    val topColor: Int = 0xFF000000.toInt(),
    val rightStyle: String = "NONE",
    val rightColor: Int = 0xFF000000.toInt(),
    val bottomStyle: String = "NONE",
    val bottomColor: Int = 0xFF000000.toInt(),
    val leftStyle: String = "NONE",
    val leftColor: Int = 0xFF000000.toInt(),
    val hAlign: String = "GENERAL",
    val vAlign: String = "BOTTOM",
    val wrapText: Boolean = false,
    val numberFormat: String? = null,
    val numFmtId: Int = 0
)

@Serializable
private data class DraftRangeDto(val sr: Int, val sc: Int, val er: Int, val ec: Int)

@Serializable
private data class DraftSheetDto(
    val name: String,
    val rows: List<List<String>>,
    val styles: Map<String, DraftStyleDto> = emptyMap(),
    val merges: List<DraftRangeDto> = emptyList(),
    val colWidthsPt: Map<Int, Float> = emptyMap(),
    val rowHeightsPt: Map<Int, Float> = emptyMap(),
    val hiddenRows: List<Int> = emptyList(),
    val hiddenCols: List<Int> = emptyList(),
    val frozenRows: Int = 0,
    val frozenCols: Int = 0,
    val tabColorArgb: Int? = null,
    val isHidden: Boolean = false,
    val comments: Map<String, String> = emptyMap(),
    val hyperlinks: Map<String, String> = emptyMap()
)

@Serializable
private data class DraftWorkbookDto(
    val activeSheetIndex: Int = 0,
    val delimiter: String = "COMMA",
    val date1904: Boolean = false,
    val savedAtMs: Long = System.currentTimeMillis(),
    val sheets: List<DraftSheetDto>
)

object SpreadsheetDraftStore {
    private val json = Json { ignoreUnknownKeys = true }

    private fun draftFileFor(context: Context, docKey: String): File {
        val dir = File(context.filesDir, "sheet_drafts").apply { if (!exists()) mkdirs() }
        val safeKey = docKey.hashCode().toUInt().toString(16)
        return File(dir, "draft_$safeKey.json")
    }

    fun hasDraft(context: Context, docKey: String): Boolean =
        draftFileFor(context, docKey).exists()

    fun saveDraft(context: Context, docKey: String, workbook: SpreadsheetWorkbook) {
        runCatching {
            val dto = DraftWorkbookDto(
                activeSheetIndex = workbook.activeSheetIndex,
                delimiter = workbook.delimiter.name,
                date1904 = workbook.date1904,
                sheets = workbook.sheets.map { s ->
                    DraftSheetDto(
                        name = s.name,
                        rows = s.rows,
                        styles = s.cellStyles.mapKeys { it.key.toString() }.mapValues { (_, st) ->
                            DraftStyleDto(
                                fontFamily = st.fontFamily,
                                fontSizeSp = st.fontSizeSp,
                                bold = st.bold,
                                italic = st.italic,
                                underline = st.underline,
                                strikethrough = st.strikethrough,
                                textColorArgb = st.textColorArgb,
                                fillColorArgb = st.fillColorArgb,
                                topStyle = st.borders.top.style.name,
                                topColor = st.borders.top.colorArgb,
                                rightStyle = st.borders.right.style.name,
                                rightColor = st.borders.right.colorArgb,
                                bottomStyle = st.borders.bottom.style.name,
                                bottomColor = st.borders.bottom.colorArgb,
                                leftStyle = st.borders.left.style.name,
                                leftColor = st.borders.left.colorArgb,
                                hAlign = st.hAlign.name,
                                vAlign = st.vAlign.name,
                                wrapText = st.wrapText,
                                numberFormat = st.numberFormat,
                                numFmtId = st.numFmtId
                            )
                        },
                        merges = s.merges.map { DraftRangeDto(it.minRow, it.minCol, it.maxRow, it.maxCol) },
                        colWidthsPt = s.colWidthsPt,
                        rowHeightsPt = s.rowHeightsPt,
                        hiddenRows = s.hiddenRows.toList(),
                        hiddenCols = s.hiddenCols.toList(),
                        frozenRows = s.frozenRows,
                        frozenCols = s.frozenCols,
                        tabColorArgb = s.tabColorArgb,
                        isHidden = s.isHidden,
                        comments = s.comments.mapKeys { it.key.toString() },
                        hyperlinks = s.hyperlinks.mapKeys { it.key.toString() }
                    )
                }
            )
            draftFileFor(context, docKey).writeText(json.encodeToString(DraftWorkbookDto.serializer(), dto))
        }
    }

    fun loadDraft(context: Context, docKey: String, baseWorkbook: SpreadsheetWorkbook?): SpreadsheetWorkbook? {
        val f = draftFileFor(context, docKey)
        if (!f.exists()) return null
        return runCatching {
            val dto = json.decodeFromString(DraftWorkbookDto.serializer(), f.readText())
            val sheets = dto.sheets.mapIndexed { idx, s ->
                val baseSheet = baseWorkbook?.sheets?.getOrNull(idx)
                SpreadsheetSheet(
                    name = s.name,
                    rows = s.rows,
                    cellStyles = s.styles.mapKeys { it.key.toLong() }.mapValues { (_, st) ->
                        SheetCellStyle(
                            fontFamily = st.fontFamily,
                            fontSizeSp = st.fontSizeSp,
                            bold = st.bold,
                            italic = st.italic,
                            underline = st.underline,
                            strikethrough = st.strikethrough,
                            textColorArgb = st.textColorArgb,
                            fillColorArgb = st.fillColorArgb,
                            borders = SheetCellBorders(
                                top = SheetBorderEdge(SheetBorderStyle.valueOf(st.topStyle), st.topColor),
                                right = SheetBorderEdge(SheetBorderStyle.valueOf(st.rightStyle), st.rightColor),
                                bottom = SheetBorderEdge(SheetBorderStyle.valueOf(st.bottomStyle), st.bottomColor),
                                left = SheetBorderEdge(SheetBorderStyle.valueOf(st.leftStyle), st.leftColor)
                            ),
                            hAlign = SheetHAlign.valueOf(st.hAlign),
                            vAlign = SheetVAlign.valueOf(st.vAlign),
                            wrapText = st.wrapText,
                            numberFormat = st.numberFormat,
                            numFmtId = st.numFmtId
                        )
                    },
                    merges = s.merges.map { CellRange(it.sr, it.sc, it.er, it.ec) },
                    colWidthsPt = s.colWidthsPt,
                    rowHeightsPt = s.rowHeightsPt,
                    hiddenRows = s.hiddenRows.toSet(),
                    hiddenCols = s.hiddenCols.toSet(),
                    frozenRows = s.frozenRows,
                    frozenCols = s.frozenCols,
                    tabColorArgb = s.tabColorArgb,
                    isHidden = s.isHidden,
                    comments = s.comments.mapKeys { it.key.toLong() },
                    hyperlinks = s.hyperlinks.mapKeys { it.key.toLong() },
                    conditionalRules = baseSheet?.conditionalRules.orEmpty(),
                    images = baseSheet?.images.orEmpty(),
                    pageSetup = baseSheet?.pageSetup ?: SheetPageSetup(),
                    sourceSheetPath = baseSheet?.sourceSheetPath
                )
            }
            SpreadsheetWorkbook(
                sheets = sheets,
                activeSheetIndex = dto.activeSheetIndex.coerceIn(0, (sheets.size - 1).coerceAtLeast(0)),
                freezeHeaderRow = sheets.firstOrNull()?.frozenRows?.let { it > 0 } ?: true,
                delimiter = runCatching { CsvDelimiter.valueOf(dto.delimiter) }.getOrDefault(CsvDelimiter.COMMA),
                date1904 = dto.date1904,
                originalEntries = baseWorkbook?.originalEntries.orEmpty(),
                sourceFormat = baseWorkbook?.sourceFormat ?: "xlsx"
            )
        }.getOrNull()
    }

    fun clearDraft(context: Context, docKey: String) {
        runCatching { draftFileFor(context, docKey).delete() }
    }
}
