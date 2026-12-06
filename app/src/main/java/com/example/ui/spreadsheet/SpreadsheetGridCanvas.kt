package com.example.ui.spreadsheet

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CellCoord
import com.example.model.CellRange
import com.example.model.SheetBorderEdge
import com.example.model.SheetBorderStyle
import com.example.model.SheetCellKey
import com.example.model.SheetCellStyle
import com.example.model.SheetHAlign
import com.example.model.SheetVAlign
import com.example.model.SheetViewMode
import com.example.model.SpreadsheetSheet
import com.example.model.SpreadsheetWorkbook
import com.example.service.FormulaRefHighlight
import com.example.service.SpreadsheetFormulaEngine
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class GridDragMode {
    NONE,
    PAN_OR_PINCH,
    HANDLE_TOP_LEFT,
    HANDLE_BOTTOM_RIGHT,
    LONG_PRESS_SELECT,
    RESIZE_COL,
    RESIZE_ROW
}

@Composable
fun SpreadsheetGridCanvas(
    workbook: SpreadsheetWorkbook,
    sheetIndex: Int,
    viewMode: SheetViewMode,
    zoomScale: Float,
    darkGrid: Boolean,
    activeCell: CellCoord,
    selectionRanges: List<CellRange>,
    formulaHighlights: List<FormulaRefHighlight>,
    searchMatches: List<SpreadsheetSearchMatch>,
    currentMatchIndex: Int,
    filteredRowIndices: Set<Int>?,
    showFloatingMiniMenu: Boolean,
    canPaste: Boolean,
    isDarkTheme: Boolean,
    accentColor: Color,
    onZoomChange: (Float) -> Unit,
    onCellTap: (row: Int, col: Int) -> Unit,
    onCellDoubleTap: (row: Int, col: Int) -> Unit,
    onSelectionChange: (CellRange, Boolean) -> Unit,
    onDismissMiniMenu: () -> Unit,
    onHeaderTap: (isColumn: Boolean, index: Int) -> Unit,
    onResizeColumn: (colIdx: Int, newWidthPt: Float) -> Unit,
    onResizeRow: (rowIdx: Int, newHeightPt: Float) -> Unit,
    onMiniMenuAction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sheet = workbook.sheets.getOrNull(sheetIndex) ?: workbook.sheets.first()
    val density = LocalDensity.current

    var scrollX by remember(sheetIndex) { mutableFloatStateOf(0f) }
    var scrollY by remember(sheetIndex) { mutableFloatStateOf(0f) }
    var lastZoomToastMs by remember { mutableLongStateOf(0L) }
    var showZoomPill by remember { mutableStateOf(false) }

    LaunchedEffect(lastZoomToastMs) {
        if (lastZoomToastMs > 0L) {
            showZoomPill = true
            delay(1100L)
            showZoomPill = false
        }
    }

    val primaryRange = selectionRanges.lastOrNull() ?: CellRange(activeCell.row, activeCell.col, activeCell.row, activeCell.col)

    // Bounded caches for smooth 60fps rendering even on 100k+ cells
    val layoutCache = remember {
        object : LruCache<String, StaticLayout>(340) {}
    }
    val bitmapCache = remember {
        object : LruCache<String, Bitmap>(24) {
            override fun entryRemoved(evicted: Boolean, key: String?, oldValue: Bitmap?, newValue: Bitmap?) {
                if (evicted && oldValue != null && !oldValue.isRecycled) {
                    oldValue.recycle()
                }
            }
        }
    }

    // Invalidate text cache on workbook/font/grid mutations
    LaunchedEffect(workbook, sheetIndex, darkGrid) {
        layoutCache.evictAll()
    }

    // Ensure logical grid bounds allow comfortable scrolling past used cells
    val usedCols = remember(sheet) {
        val dataMax = sheet.rows.maxOfOrNull { row ->
            val lastNonEmpty = row.indexOfLast { it.isNotEmpty() }
            if (lastNonEmpty >= 0) lastNonEmpty + 1 else 0
        } ?: 3
        val styleMax = (sheet.cellStyles.keys.maxOfOrNull { SheetCellKey.colOf(it) } ?: -1) + 1
        val mergeMax = (sheet.merges.maxOfOrNull { it.maxCol } ?: -1) + 1
        maxOf(dataMax, styleMax, mergeMax, 3)
    }
    val totalCols = remember(sheet, usedCols) {
        maxOf(sheet.rows.maxOfOrNull { it.size } ?: 0, usedCols + 4, 18)
    }
    val visibleRowList = remember(sheet, filteredRowIndices) {
        val rawRows = sheet.rows.size
        val baseTotal = maxOf(rawRows + 16, 60)
        if (filteredRowIndices == null) {
            null
        } else {
            (0 until rawRows).filter { it == 0 || it in filteredRowIndices }
        }
    }
    val totalRows = remember(sheet, visibleRowList) {
        visibleRowList?.size ?: maxOf(sheet.rows.size + 24, 80)
    }

    val colWidthsPt = remember(sheet, totalCols) {
        FloatArray(totalCols) { c ->
            if (c in sheet.hiddenCols) 0f else (sheet.colWidthsPt[c] ?: sheet.defaultColWidthPt)
        }
    }
    val usedWidthPt = remember(colWidthsPt, usedCols) {
        var sum = 0f
        for (c in 0 until minOf(usedCols, colWidthsPt.size)) sum += colWidthsPt[c]
        sum.coerceAtLeast(180f)
    }

    // Merge quick lookup
    val mergeMap = remember(sheet.merges) {
        val masterForCell = HashMap<Long, CellRange>()
        val slaveCells = HashSet<Long>()
        sheet.merges.forEach { m ->
            val norm = m.normalized()
            masterForCell[SheetCellKey.of(norm.minRow, norm.minCol)] = norm
            for (r in norm.minRow..norm.maxRow) {
                for (c in norm.minCol..norm.maxCol) {
                    if (r != norm.minRow || c != norm.minCol) {
                        slaveCells.add(SheetCellKey.of(r, c))
                    }
                }
            }
        }
        masterForCell to slaveCells
    }

    // Match lookup for quick O(1) cell lookup while drawing visible cells
    val matchLookup = remember(searchMatches, sheetIndex, currentMatchIndex) {
        val map = HashMap<Long, Boolean>() // true = active current match, false = other match
        searchMatches.forEachIndexed { idx, m ->
            if (m.sheetIndex == sheetIndex) {
                val key = SheetCellKey.of(m.row, m.col)
                val isCurrent = idx == currentMatchIndex
                map[key] = (map[key] == true) || isCurrent
            }
        }
        map
    }

    val refColors = remember {
        intArrayOf(
            0xFF2563EB.toInt(),
            0xFF16A34A.toInt(),
            0xFF9333EA.toInt(),
            0xFFEA580C.toInt(),
            0xFF0891B2.toInt()
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (darkGrid || isDarkTheme) Color(0xFF171A1F) else Color(0xFFDDE2E8))
            .clipToBounds()
    ) {
        val viewWidthPx = with(density) { maxWidth.toPx() }
        val viewHeightPx = with(density) { maxHeight.toPx() }
        val rowHeaderPx = with(density) { 40.dp.toPx() }
        val colHeaderPx = with(density) { 28.dp.toPx() }
        val handleHitRadiusPx = with(density) { 24.dp.toPx() } // 48dp diameter hit target
        val handleDotRadiusPx = with(density) { 6.5.dp.toPx() }

        val fitBaseMultiplier = remember(viewMode, viewWidthPx, rowHeaderPx, usedWidthPt, density.density) {
            if (viewMode == SheetViewMode.FIT_SHEET || viewMode == SheetViewMode.PAGE) {
                val avail = (viewWidthPx - rowHeaderPx - 8f).coerceAtLeast(120f)
                val usedAt1x = usedWidthPt * density.density
                (avail / usedAt1x).coerceIn(0.32f, 2.0f)
            } else {
                1f
            }
        }

        val effScale = (density.density * fitBaseMultiplier * zoomScale).coerceIn(0.35f, 12f)

        val colOffsets = remember(colWidthsPt, effScale) {
            FloatArray(totalCols + 1).also { arr ->
                var acc = 0f
                for (c in 0 until totalCols) {
                    arr[c] = acc
                    acc += colWidthsPt[c] * effScale
                }
                arr[totalCols] = acc
            }
        }
        val rowOffsets = remember(sheet, totalRows, effScale, visibleRowList) {
            FloatArray(totalRows + 1).also { arr ->
                var acc = 0f
                for (i in 0 until totalRows) {
                    arr[i] = acc
                    val actualRow = visibleRowList?.getOrNull(i) ?: i
                    val h = if (actualRow in sheet.hiddenRows) 0f else (sheet.rowHeightsPt[actualRow] ?: sheet.defaultRowHeightPt)
                    acc += h * effScale
                }
                arr[totalRows] = acc
            }
        }

        val maxScrollX = max(0f, colOffsets[totalCols] - (viewWidthPx - rowHeaderPx))
        val maxScrollY = max(0f, rowOffsets[totalRows] - (viewHeightPx - colHeaderPx))

        fun clampScroll() {
            scrollX = scrollX.coerceIn(0f, maxScrollX)
            scrollY = scrollY.coerceIn(0f, maxScrollY)
        }
        LaunchedEffect(maxScrollX, maxScrollY, viewMode) {
            clampScroll()
        }

        // Scroll active cell into view when changed externally (e.g., Find Next, Enter, Tab)
        LaunchedEffect(activeCell, sheetIndex) {
            val r = visibleRowList?.indexOf(activeCell.row)?.takeIf { it >= 0 } ?: activeCell.row
            val c = activeCell.col.coerceIn(0, totalCols - 1)
            val safeR = r.coerceIn(0, totalRows - 1)
            val cx1 = colOffsets[c]
            val cx2 = colOffsets[c + 1]
            val ry1 = rowOffsets[safeR]
            val ry2 = rowOffsets[safeR + 1]
            val visibleW = viewWidthPx - rowHeaderPx
            val visibleH = viewHeightPx - colHeaderPx
            val frozenW = colOffsets[sheet.frozenCols.coerceIn(0, totalCols)]
            val frozenH = rowOffsets[sheet.frozenRows.coerceIn(0, totalRows)]

            if (c >= sheet.frozenCols) {
                if (cx1 - scrollX < frozenW) scrollX = (cx1 - frozenW - 16f).coerceIn(0f, maxScrollX)
                else if (cx2 - scrollX > visibleW) scrollX = (cx2 - visibleW + 24f).coerceIn(0f, maxScrollX)
            }
            if (safeR >= sheet.frozenRows) {
                if (ry1 - scrollY < frozenH) scrollY = (ry1 - frozenH - 12f).coerceIn(0f, maxScrollY)
                else if (ry2 - scrollY > visibleH) scrollY = (ry2 - visibleH + 20f).coerceIn(0f, maxScrollY)
            }
        }

        val frozenCols = sheet.frozenCols.coerceIn(0, minOf(10, totalCols - 1))
        val frozenRows = sheet.frozenRows.coerceIn(0, minOf(12, totalRows - 1))
        val frozenW = colOffsets[frozenCols]
        val frozenH = rowOffsets[frozenRows]

        fun screenXToCol(sx: Float): Int {
            val contentX = sx - rowHeaderPx
            val docX = if (contentX < frozenW) contentX else contentX + scrollX
            return upperBoundIndex(colOffsets, docX).coerceIn(0, totalCols - 1)
        }

        fun screenYToRow(sy: Float): Int {
            val contentY = sy - colHeaderPx
            val docY = if (contentY < frozenH) contentY else contentY + scrollY
            val visualIdx = upperBoundIndex(rowOffsets, docY).coerceIn(0, totalRows - 1)
            return visibleRowList?.getOrNull(visualIdx) ?: visualIdx
        }

        fun colScreenRect(c1: Int, c2: Int): Pair<Float, Float> {
            val sc1 = c1.coerceIn(0, totalCols - 1)
            val sc2 = c2.coerceIn(sc1, totalCols - 1)
            val x1 = rowHeaderPx + if (sc1 < frozenCols) colOffsets[sc1] else (colOffsets[sc1] - scrollX)
            val x2 = rowHeaderPx + if (sc2 < frozenCols) colOffsets[sc2 + 1] else (colOffsets[sc2 + 1] - scrollX)
            return x1 to x2
        }

        fun rowScreenRect(r1: Int, r2: Int): Pair<Float, Float> {
            val vr1 = visibleRowList?.indexOf(r1)?.takeIf { it >= 0 } ?: r1.coerceIn(0, totalRows - 1)
            val vr2 = visibleRowList?.indexOf(r2)?.takeIf { it >= 0 } ?: r2.coerceIn(vr1, totalRows - 1)
            val y1 = colHeaderPx + if (vr1 < frozenRows) rowOffsets[vr1] else (rowOffsets[vr1] - scrollY)
            val y2 = colHeaderPx + if (vr2 < frozenRows) rowOffsets[vr2 + 1] else (rowOffsets[vr2 + 1] - scrollY)
            return y1 to y2
        }

        val selNorm = primaryRange.normalized()
        val (selX1, selX2) = colScreenRect(selNorm.minCol, selNorm.maxCol)
        val (selY1, selY2) = rowScreenRect(selNorm.minRow, selNorm.maxRow)

        val accentArgb = accentColor.toArgb()
        val handleBlueArgb = 0xFF1A73E8.toInt()
        val matchFillArgb = 0x55FACC15
        val currentMatchFillArgb = 0x99FB923C.toInt()

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("spreadsheet_grid_canvas")
                .pointerInput(
                    workbook, sheetIndex, viewMode, effScale, primaryRange, frozenCols, frozenRows, visibleRowList
                ) {
                    detectTapGestures(
                        onTap = { pos ->
                            onDismissMiniMenu()
                            when {
                                pos.x <= rowHeaderPx && pos.y <= colHeaderPx -> {
                                    onSelectionChange(
                                        CellRange(0, 0, maxOf(0, sheet.rows.lastIndex), maxOf(0, (sheet.rows.maxOfOrNull { it.size } ?: 1) - 1)),
                                        false
                                    )
                                }
                                pos.y <= colHeaderPx && pos.x > rowHeaderPx -> {
                                    val c = screenXToCol(pos.x)
                                    onHeaderTap(true, c)
                                }
                                pos.x <= rowHeaderPx && pos.y > colHeaderPx -> {
                                    val r = screenYToRow(pos.y)
                                    onHeaderTap(false, r)
                                }
                                else -> {
                                    val r = screenYToRow(pos.y)
                                    val c = screenXToCol(pos.x)
                                    onCellTap(r, c)
                                }
                            }
                        },
                        onDoubleTap = { pos ->
                            if (pos.x > rowHeaderPx && pos.y > colHeaderPx) {
                                val r = screenYToRow(pos.y)
                                val c = screenXToCol(pos.x)
                                val maxUsedR = maxOf(sheet.rows.size, 2)
                                if (r < maxUsedR && c < usedCols + 1) {
                                    onCellDoubleTap(r, c)
                                } else {
                                    val nextZoom = if (abs(zoomScale - 1f) < 0.08f) 1.5f else 1f
                                    onZoomChange(nextZoom)
                                    lastZoomToastMs = System.currentTimeMillis()
                                }
                            } else {
                                onZoomChange(1f)
                                lastZoomToastMs = System.currentTimeMillis()
                            }
                        },
                        onLongPress = { pos ->
                            if (pos.x > rowHeaderPx && pos.y > colHeaderPx) {
                                val r = screenYToRow(pos.y)
                                val c = screenXToCol(pos.x)
                                onCellTap(r, c)
                                onSelectionChange(CellRange(r, c, r, c), true)
                            }
                        }
                    )
                }
                .pointerInput(
                    workbook, sheetIndex, viewMode, effScale, primaryRange, frozenCols, frozenRows, visibleRowList
                ) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val startPos = firstDown.position
                        var mode = GridDragMode.NONE
                        var resizeIdx = -1
                        var resizeStartSizePt = 0f
                        var anchorRange = selNorm

                        // Hit-test selection corner handles first (48dp hit target)
                        if (hypotDist(startPos, Offset(selX2, selY2)) <= handleHitRadiusPx) {
                            mode = GridDragMode.HANDLE_BOTTOM_RIGHT
                        } else if (hypotDist(startPos, Offset(selX1, selY1)) <= handleHitRadiusPx) {
                            mode = GridDragMode.HANDLE_TOP_LEFT
                        } else if (startPos.y <= colHeaderPx && startPos.x > rowHeaderPx) {
                            // Check right border of column headers for drag resize
                            val docX = if (startPos.x - rowHeaderPx < frozenW) startPos.x - rowHeaderPx else startPos.x - rowHeaderPx + scrollX
                            val candCol = upperBoundIndex(colOffsets, docX).coerceIn(0, totalCols - 1)
                            val nearRight = abs(docX - colOffsets[candCol + 1]) <= 18f
                            val nearLeft = candCol > 0 && abs(docX - colOffsets[candCol]) <= 18f
                            if (nearRight || nearLeft) {
                                resizeIdx = if (nearRight) candCol else candCol - 1
                                resizeStartSizePt = colWidthsPt[resizeIdx]
                                mode = GridDragMode.RESIZE_COL
                            } else {
                                mode = GridDragMode.PAN_OR_PINCH
                            }
                        } else if (startPos.x <= rowHeaderPx && startPos.y > colHeaderPx) {
                            val docY = if (startPos.y - colHeaderPx < frozenH) startPos.y - colHeaderPx else startPos.y - colHeaderPx + scrollY
                            val candVisRow = upperBoundIndex(rowOffsets, docY).coerceIn(0, totalRows - 1)
                            val nearBottom = abs(docY - rowOffsets[candVisRow + 1]) <= 16f
                            val nearTop = candVisRow > 0 && abs(docY - rowOffsets[candVisRow]) <= 16f
                            if (nearBottom || nearTop) {
                                val vis = if (nearBottom) candVisRow else candVisRow - 1
                                resizeIdx = visibleRowList?.getOrNull(vis) ?: vis
                                resizeStartSizePt = sheet.rowHeightsPt[resizeIdx] ?: sheet.defaultRowHeightPt
                                mode = GridDragMode.RESIZE_ROW
                            } else {
                                mode = GridDragMode.PAN_OR_PINCH
                            }
                        } else {
                            mode = GridDragMode.PAN_OR_PINCH
                        }

                        var pastTouchSlop = mode != GridDragMode.PAN_OR_PINCH
                        var cumulativePan = Offset.Zero
                        val touchSlop = viewConfiguration.touchSlop

                        while (true) {
                            val event = awaitPointerEvent()
                            val anyPressed = event.changes.any { it.pressed }
                            if (!anyPressed) break

                            when (mode) {
                                GridDragMode.HANDLE_BOTTOM_RIGHT -> {
                                    val change = event.changes.firstOrNull { it.id == firstDown.id } ?: event.changes.first()
                                    if (change.positionChanged()) {
                                        val r = screenYToRow(change.position.y.coerceAtLeast(colHeaderPx + 2f))
                                        val c = screenXToCol(change.position.x.coerceAtLeast(rowHeaderPx + 2f))
                                        onSelectionChange(
                                            CellRange(anchorRange.minRow, anchorRange.minCol, maxOf(anchorRange.minRow, r), maxOf(anchorRange.minCol, c)),
                                            true
                                        )
                                        change.consume()
                                    }
                                }
                                GridDragMode.HANDLE_TOP_LEFT -> {
                                    val change = event.changes.firstOrNull { it.id == firstDown.id } ?: event.changes.first()
                                    if (change.positionChanged()) {
                                        val r = screenYToRow(change.position.y.coerceAtLeast(colHeaderPx + 2f))
                                        val c = screenXToCol(change.position.x.coerceAtLeast(rowHeaderPx + 2f))
                                        onSelectionChange(
                                            CellRange(minOf(r, anchorRange.maxRow), minOf(c, anchorRange.maxCol), anchorRange.maxRow, anchorRange.maxCol),
                                            true
                                        )
                                        change.consume()
                                    }
                                }
                                GridDragMode.RESIZE_COL -> {
                                    val change = event.changes.firstOrNull() ?: break
                                    val deltaPx = change.position.x - startPos.x
                                    val newPt = (resizeStartSizePt + deltaPx / effScale).coerceIn(22f, 360f)
                                    onResizeColumn(resizeIdx, newPt)
                                    change.consume()
                                }
                                GridDragMode.RESIZE_ROW -> {
                                    val change = event.changes.firstOrNull() ?: break
                                    val deltaPx = change.position.y - startPos.y
                                    val newPt = (resizeStartSizePt + deltaPx / effScale).coerceIn(14f, 220f)
                                    onResizeRow(resizeIdx, newPt)
                                    change.consume()
                                }
                                else -> {
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val pointerCount = event.changes.count { it.pressed }
                                    if (!pastTouchSlop) {
                                        cumulativePan += panChange
                                        if (pointerCount > 1 || cumulativePan.getDistance() > touchSlop || abs(zoomChange - 1f) > 0.02f) {
                                            pastTouchSlop = true
                                        }
                                    }
                                    if (pastTouchSlop) {
                                        if (pointerCount >= 2 && abs(zoomChange - 1f) > 0.002f) {
                                            val oldZoom = zoomScale
                                            val newZoom = (oldZoom * zoomChange).coerceIn(0.25f, 4.0f)
                                            if (abs(newZoom - oldZoom) > 0.001f) {
                                                val centroid = event.calculateCentroid(useCurrent = false)
                                                val ratio = newZoom / oldZoom
                                                val localX = (centroid.x - rowHeaderPx + scrollX).coerceAtLeast(0f)
                                                val localY = (centroid.y - colHeaderPx + scrollY).coerceAtLeast(0f)
                                                scrollX = (localX * ratio - (centroid.x - rowHeaderPx)).coerceAtLeast(0f)
                                                scrollY = (localY * ratio - (centroid.y - colHeaderPx)).coerceAtLeast(0f)
                                                onZoomChange(newZoom)
                                                lastZoomToastMs = System.currentTimeMillis()
                                            }
                                        }
                                        scrollX = (scrollX - panChange.x).coerceIn(0f, maxScrollX)
                                        scrollY = (scrollY - panChange.y).coerceIn(0f, maxScrollY)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas

                val paperBgColor = if (darkGrid) 0xFF181B20.toInt() else 0xFFFFFFFF.toInt()
                val surroundBgColor = if (darkGrid || isDarkTheme) 0xFF111318.toInt() else 0xFFD9DEE5.toInt()
                val gridLineColor = if (darkGrid) 0xFF2D333D.toInt() else 0xFFE3E7EE.toInt()
                val headerBgColor = if (darkGrid) 0xFF20252E.toInt() else 0xFFF3F5F8.toInt()
                val headerSelBgColor = if (darkGrid) 0xFF42281B.toInt() else 0xFFFFEBDD.toInt()
                val headerTextColor = if (darkGrid) 0xFFD1D5DB.toInt() else 0xFF4B5563.toInt()
                val defaultTextColor = if (darkGrid) 0xFFF3F4F6.toInt() else 0xFF111827.toInt()

                val fillPaint = Paint()
                val linePaint = Paint().apply { style = Paint.Style.STROKE }
                val headerPaint = TextPaint().apply {
                    isAntiAlias = true
                    textSize = (11.5f * density.density)
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                }

                // Surround background
                fillPaint.color = surroundBgColor
                nc.drawRect(0f, 0f, size.width, size.height, fillPaint)

                // Visible non-frozen col & row ranges via binary search (O(log N))
                val visStartCol = maxOf(frozenCols, upperBoundIndex(colOffsets, scrollX + frozenW))
                val visEndCol = minOf(totalCols - 1, upperBoundIndex(colOffsets, scrollX + size.width - rowHeaderPx) + 1)
                val visStartVisRow = maxOf(frozenRows, upperBoundIndex(rowOffsets, scrollY + frozenH))
                val visEndVisRow = minOf(totalRows - 1, upperBoundIndex(rowOffsets, scrollY + size.height - colHeaderPx) + 1)

                val sheetRightScreenX = minOf(size.width, rowHeaderPx + colOffsets[totalCols] - scrollX)
                val sheetBottomScreenY = minOf(size.height, colHeaderPx + rowOffsets[totalRows] - scrollY)

                // White "paper" canvas over sheet content area
                fillPaint.color = paperBgColor
                nc.drawRect(rowHeaderPx, colHeaderPx, sheetRightScreenX, sheetBottomScreenY, fillPaint)

                // Page frames in PAGE view mode
                if (viewMode == SheetViewMode.PAGE) {
                    val pageWidthScreen = (595f - 56f) * effScale
                    val pageHeightScreen = (842f - 56f) * effScale
                    linePaint.color = 0xFF9CA3AF.toInt()
                    linePaint.strokeWidth = 1.4f
                    linePaint.pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
                    if (pageWidthScreen > 40f) {
                        var px = pageWidthScreen
                        while (px < colOffsets[totalCols]) {
                            val sx = rowHeaderPx + px - scrollX
                            if (sx in rowHeaderPx..size.width) {
                                nc.drawLine(sx, colHeaderPx, sx, sheetBottomScreenY, linePaint)
                            }
                            px += pageWidthScreen
                        }
                    }
                    if (pageHeightScreen > 40f) {
                        var py = pageHeightScreen
                        while (py < rowOffsets[totalRows]) {
                            val sy = colHeaderPx + py - scrollY
                            if (sy in colHeaderPx..size.height) {
                                nc.drawLine(rowHeaderPx, sy, sheetRightScreenX, sy, linePaint)
                            }
                            py += pageHeightScreen
                        }
                    }
                    linePaint.pathEffect = null
                }

                fun drawRegionCells(
                    cRange: IntRange,
                    vrRange: IntRange,
                    xScrolled: Boolean,
                    yScrolled: Boolean,
                    clipL: Float,
                    clipT: Float,
                    clipR: Float,
                    clipB: Float
                ) {
                    if (clipR <= clipL || clipB <= clipT || cRange.isEmpty() || vrRange.isEmpty()) return
                    nc.save()
                    nc.clipRect(clipL, clipT, clipR, clipB)

                    val (mergeMaster, mergeSlaves) = mergeMap
                    val dx = if (xScrolled) -scrollX else 0f
                    val dy = if (yScrolled) -scrollY else 0f

                    // Pass 1: Background fills, conditional highlights, match highlights, faint gridlines & explicit borders
                    for (vr in vrRange) {
                        val r = visibleRowList?.getOrNull(vr) ?: vr
                        val ry1 = colHeaderPx + rowOffsets[vr] + dy
                        val ry2 = colHeaderPx + rowOffsets[vr + 1] + dy
                        if (ry2 <= ry1) continue

                        for (c in cRange) {
                            val cx1 = rowHeaderPx + colOffsets[c] + dx
                            val cx2 = rowHeaderPx + colOffsets[c + 1] + dx
                            if (cx2 <= cx1) continue

                            val key = SheetCellKey.of(r, c)
                            if (key in mergeSlaves) continue

                            val merge = mergeMaster[key]
                            val cellRight = if (merge != null) {
                                val ec = merge.maxCol.coerceIn(c, totalCols - 1)
                                rowHeaderPx + colOffsets[ec + 1] + dx
                            } else cx2
                            val cellBottom = if (merge != null) {
                                val evr = (visibleRowList?.indexOf(merge.maxRow)?.takeIf { it >= 0 } ?: merge.maxRow)
                                    .coerceIn(vr, totalRows - 1)
                                colHeaderPx + rowOffsets[evr + 1] + dy
                            } else ry2

                            val style = sheet.cellStyles[key]
                            val displayVal = if (r < sheet.rows.size) {
                                SpreadsheetFormulaEngine.evaluateDisplay(workbook, sheetIndex, r, c)
                            } else ""

                            val (condFill, condText) = if (sheet.conditionalRules.isNotEmpty() && displayVal.isNotEmpty()) {
                                SpreadsheetOperations.evaluateConditionalHighlight(sheet, r, c, displayVal)
                            } else null to null

                            val fillColor = condFill ?: style?.fillColorArgb
                            if (fillColor != null) {
                                fillPaint.color = fillColor
                                nc.drawRect(cx1, ry1, cellRight, cellBottom, fillPaint)
                            } else if (merge != null) {
                                fillPaint.color = paperBgColor
                                nc.drawRect(cx1, ry1, cellRight, cellBottom, fillPaint)
                            }

                            // Search match highlight
                            matchLookup[key]?.let { isCurrent ->
                                fillPaint.color = if (isCurrent) currentMatchFillArgb else matchFillArgb
                                nc.drawRect(cx1, ry1, cellRight, cellBottom, fillPaint)
                            }

                            // Faint gridline
                            linePaint.color = gridLineColor
                            linePaint.strokeWidth = 1f
                            linePaint.pathEffect = null
                            nc.drawRect(cx1, ry1, cellRight, cellBottom, linePaint)

                            // Explicit cell borders
                            val borders = style?.borders
                            if (borders != null && borders.hasAny) {
                                drawCanvasBorderEdge(nc, linePaint, borders.top, cx1, ry1, cellRight, ry1, effScale)
                                drawCanvasBorderEdge(nc, linePaint, borders.bottom, cx1, cellBottom, cellRight, cellBottom, effScale)
                                drawCanvasBorderEdge(nc, linePaint, borders.left, cx1, ry1, cx1, cellBottom, effScale)
                                drawCanvasBorderEdge(nc, linePaint, borders.right, cellRight, ry1, cellRight, cellBottom, effScale)
                            }

                            // Red comment triangle indicator in top-right corner
                            if (key in sheet.comments) {
                                fillPaint.color = 0xFFDC2626.toInt()
                                val tri = android.graphics.Path().apply {
                                    val sz = 5.5f * effScale
                                    moveTo(cellRight, ry1)
                                    lineTo(cellRight - sz, ry1)
                                    lineTo(cellRight, ry1 + sz)
                                    close()
                                }
                                nc.drawPath(tri, fillPaint)
                            }

                            // Pass 2 (inline per un-merged / merged cell): Text & Hyperlink
                            if (displayVal.isNotEmpty()) {
                                val cellW = (cellRight - cx1 - 6f * effScale).toInt().coerceAtLeast(8)
                                val cellH = cellBottom - ry1
                                val isLink = key in sheet.hyperlinks
                                val resolvedColor = condText ?: when {
                                    displayVal.startsWith("#") -> 0xFFDC2626.toInt()
                                    isLink -> 0xFF1D4ED8.toInt()
                                    style?.textColorArgb != null -> {
                                        if (darkGrid && style.fillColorArgb == null && isVeryDark(style.textColorArgb)) {
                                            defaultTextColor
                                        } else style.textColorArgb
                                    }
                                    else -> defaultTextColor
                                }
                                val isNumeric = displayVal.replace(",", "").replace("%", "").replace("$", "").toDoubleOrNull() != null
                                val align = when (style?.hAlign ?: SheetHAlign.GENERAL) {
                                    SheetHAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                                    SheetHAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                                    SheetHAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
                                    SheetHAlign.GENERAL -> if (isNumeric) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
                                }
                                val cacheKey = "${r}_${c}_${cellW}_${(effScale * 10).roundToInt()}_${displayVal.hashCode()}_${resolvedColor}_${style?.hashCode() ?: 0}_${isLink}"
                                val layout = layoutCache.get(cacheKey) ?: run {
                                    val tp = buildCellTextPaint(style, resolvedColor, isLink, effScale)
                                    StaticLayout.Builder.obtain(displayVal, 0, displayVal.length, tp, cellW)
                                        .setAlignment(align)
                                        .setMaxLines(if (style?.wrapText == true) 16 else 1)
                                        .build().also { layoutCache.put(cacheKey, it) }
                                }
                                val textY = when (style?.vAlign ?: SheetVAlign.BOTTOM) {
                                    SheetVAlign.TOP -> 2.5f * effScale
                                    SheetVAlign.MIDDLE -> ((cellH - layout.height) / 2f).coerceAtLeast(1.5f * effScale)
                                    SheetVAlign.BOTTOM -> (cellH - layout.height - 2.5f * effScale).coerceAtLeast(1.5f * effScale)
                                }
                                val indentPx = (style?.indent ?: 0) * 6f * effScale
                                nc.save()
                                nc.clipRect(cx1, ry1, cellRight, cellBottom)
                                if (style?.textRotationDeg != null && style.textRotationDeg != 0) {
                                    nc.translate((cx1 + cellRight) / 2f, (ry1 + cellBottom) / 2f)
                                    nc.rotate(-style.textRotationDeg.toFloat())
                                    nc.translate(-layout.width / 2f, -layout.height / 2f)
                                } else {
                                    nc.translate(cx1 + 3f * effScale + indentPx, ry1 + textY)
                                }
                                layout.draw(nc)
                                nc.restore()
                            }
                        }
                    }

                    // Embedded images inside region
                    sheet.images.forEach { img ->
                        if (img.fromRow in vrRange && img.fromCol in cRange) {
                            val ix1 = rowHeaderPx + colOffsets[img.fromCol.coerceIn(0, totalCols - 1)] + dx
                            val ix2 = rowHeaderPx + colOffsets[img.toCol.coerceIn(img.fromCol + 1, totalCols)] + dx
                            val iy1 = colHeaderPx + rowOffsets[img.fromRow.coerceIn(0, totalRows - 1)] + dy
                            val iy2 = colHeaderPx + rowOffsets[img.toRow.coerceIn(img.fromRow + 1, totalRows)] + dy
                            if (ix2 > ix1 && iy2 > iy1) {
                                val bmp = bitmapCache.get(img.id) ?: BitmapFactory.decodeByteArray(img.imageBytes, 0, img.imageBytes.size)?.also {
                                    bitmapCache.put(img.id, it)
                                }
                                if (bmp != null && !bmp.isRecycled) {
                                    nc.drawBitmap(bmp, null, RectF(ix1, iy1, ix2, iy2), null)
                                }
                            }
                        }
                    }

                    // Color-coded formula reference highlights
                    formulaHighlights.forEach { fh ->
                        val fr = fh.range.normalized()
                        val fx1 = rowHeaderPx + colOffsets[fr.minCol.coerceIn(0, totalCols - 1)] + dx
                        val fx2 = rowHeaderPx + colOffsets[(fr.maxCol + 1).coerceIn(1, totalCols)] + dx
                        val fvr1 = (visibleRowList?.indexOf(fr.minRow)?.takeIf { it >= 0 } ?: fr.minRow).coerceIn(0, totalRows - 1)
                        val fvr2 = (visibleRowList?.indexOf(fr.maxRow)?.takeIf { it >= 0 } ?: fr.maxRow).coerceIn(fvr1, totalRows - 1)
                        val fy1 = colHeaderPx + rowOffsets[fvr1] + dy
                        val fy2 = colHeaderPx + rowOffsets[fvr2 + 1] + dy
                        val col = refColors[fh.colorIndex % refColors.size]
                        fillPaint.color = (0x22 shl 24) or (col and 0x00FFFFFF)
                        nc.drawRect(fx1, fy1, fx2, fy2, fillPaint)
                        linePaint.color = col
                        linePaint.strokeWidth = 2.2f * density.density
                        linePaint.pathEffect = DashPathEffect(floatArrayOf(8f, 4f), 0f)
                        nc.drawRect(fx1, fy1, fx2, fy2, linePaint)
                        linePaint.pathEffect = null
                    }

                    nc.restore()
                }

                // Draw the 4 panes cleanly:
                // 1) Scrollable body
                drawRegionCells(
                    cRange = visStartCol..visEndCol,
                    vrRange = visStartVisRow..visEndVisRow,
                    xScrolled = true,
                    yScrolled = true,
                    clipL = rowHeaderPx + frozenW,
                    clipT = colHeaderPx + frozenH,
                    clipR = size.width,
                    clipB = size.height
                )
                // 2) Frozen top rows (scrolled X)
                if (frozenRows > 0) {
                    drawRegionCells(
                        cRange = visStartCol..visEndCol,
                        vrRange = 0 until frozenRows,
                        xScrolled = true,
                        yScrolled = false,
                        clipL = rowHeaderPx + frozenW,
                        clipT = colHeaderPx,
                        clipR = size.width,
                        clipB = colHeaderPx + frozenH
                    )
                }
                // 3) Frozen left columns (scrolled Y)
                if (frozenCols > 0) {
                    drawRegionCells(
                        cRange = 0 until frozenCols,
                        vrRange = visStartVisRow..visEndVisRow,
                        xScrolled = false,
                        yScrolled = true,
                        clipL = rowHeaderPx,
                        clipT = colHeaderPx + frozenH,
                        clipR = rowHeaderPx + frozenW,
                        clipB = size.height
                    )
                }
                // 4) Frozen top-left corner
                if (frozenRows > 0 && frozenCols > 0) {
                    drawRegionCells(
                        cRange = 0 until frozenCols,
                        vrRange = 0 until frozenRows,
                        xScrolled = false,
                        yScrolled = false,
                        clipL = rowHeaderPx,
                        clipT = colHeaderPx,
                        clipR = rowHeaderPx + frozenW,
                        clipB = colHeaderPx + frozenH
                    )
                }

                // Frozen divider lines
                if (frozenRows > 0) {
                    linePaint.color = 0xFF6B7280.toInt()
                    linePaint.strokeWidth = 1.8f * density.density
                    nc.drawLine(rowHeaderPx, colHeaderPx + frozenH, size.width, colHeaderPx + frozenH, linePaint)
                }
                if (frozenCols > 0) {
                    linePaint.color = 0xFF6B7280.toInt()
                    linePaint.strokeWidth = 1.8f * density.density
                    nc.drawLine(rowHeaderPx + frozenW, colHeaderPx, rowHeaderPx + frozenW, size.height, linePaint)
                }

                // Draw Selection Ranges & Draggable Blue Handles (clipped to content area)
                nc.save()
                nc.clipRect(rowHeaderPx, colHeaderPx, size.width, size.height)
                selectionRanges.forEach { range ->
                    val nr = range.normalized()
                    val (rx1, rx2) = colScreenRect(nr.minCol, nr.maxCol)
                    val (ry1, ry2) = rowScreenRect(nr.minRow, nr.maxRow)
                    fillPaint.color = if (nr.cellCount > 1L) (0x26 shl 24) or (handleBlueArgb and 0x00FFFFFF) else 0x16C4501B
                    nc.drawRect(rx1, ry1, rx2, ry2, fillPaint)
                    linePaint.color = handleBlueArgb
                    linePaint.strokeWidth = 2.2f * density.density
                    nc.drawRect(rx1, ry1, rx2, ry2, linePaint)
                }

                // Active cell white inner box if multi-cell selection
                if (selNorm.cellCount > 1L) {
                    val (ax1, ax2) = colScreenRect(activeCell.col, activeCell.col)
                    val (ay1, ay2) = rowScreenRect(activeCell.row, activeCell.row)
                    linePaint.color = accentArgb
                    linePaint.strokeWidth = 2f * density.density
                    nc.drawRect(ax1, ay1, ax2, ay2, linePaint)
                }

                // Blue circular selection drag handles on primary range
                fillPaint.color = handleBlueArgb
                nc.drawCircle(selX1, selY1, handleDotRadiusPx, fillPaint)
                nc.drawCircle(selX2, selY2, handleDotRadiusPx, fillPaint)
                fillPaint.color = 0xFFFFFFFF.toInt()
                nc.drawCircle(selX1, selY1, handleDotRadiusPx * 0.45f, fillPaint)
                nc.drawCircle(selX2, selY2, handleDotRadiusPx * 0.45f, fillPaint)
                nc.restore()

                // Sticky Column Headers (A, B, C...)
                nc.save()
                nc.clipRect(rowHeaderPx, 0f, size.width, colHeaderPx)
                fillPaint.color = headerBgColor
                nc.drawRect(rowHeaderPx, 0f, size.width, colHeaderPx, fillPaint)

                fun drawColHeaders(range: IntRange, scrolled: Boolean) {
                    val dx = if (scrolled) -scrollX else 0f
                    for (c in range) {
                        val cx1 = rowHeaderPx + colOffsets[c] + dx
                        val cx2 = rowHeaderPx + colOffsets[c + 1] + dx
                        if (cx2 <= cx1) continue
                        val isSel = c in selNorm.minCol..selNorm.maxCol
                        fillPaint.color = if (isSel) headerSelBgColor else headerBgColor
                        nc.drawRect(cx1, 0f, cx2, colHeaderPx, fillPaint)
                        linePaint.color = gridLineColor
                        linePaint.strokeWidth = 1f
                        nc.drawRect(cx1, 0f, cx2, colHeaderPx, linePaint)
                        if (cx2 - cx1 > 14f) {
                            headerPaint.color = if (isSel) accentArgb else headerTextColor
                            nc.drawText(colLetter(c), (cx1 + cx2) / 2f, colHeaderPx * 0.68f, headerPaint)
                        }
                    }
                }
                drawColHeaders(visStartCol..visEndCol, scrolled = true)
                if (frozenCols > 0) drawColHeaders(0 until frozenCols, scrolled = false)
                nc.restore()

                // Sticky Row Headers (1, 2, 3...)
                nc.save()
                nc.clipRect(0f, colHeaderPx, rowHeaderPx, size.height)
                fillPaint.color = headerBgColor
                nc.drawRect(0f, colHeaderPx, rowHeaderPx, size.height, fillPaint)

                fun drawRowHeaders(range: IntRange, scrolled: Boolean) {
                    val dy = if (scrolled) -scrollY else 0f
                    for (vr in range) {
                        val actualR = visibleRowList?.getOrNull(vr) ?: vr
                        val ry1 = colHeaderPx + rowOffsets[vr] + dy
                        val ry2 = colHeaderPx + rowOffsets[vr + 1] + dy
                        if (ry2 <= ry1) continue
                        val isSel = actualR in selNorm.minRow..selNorm.maxRow
                        fillPaint.color = if (isSel) headerSelBgColor else headerBgColor
                        nc.drawRect(0f, ry1, rowHeaderPx, ry2, fillPaint)
                        linePaint.color = gridLineColor
                        linePaint.strokeWidth = 1f
                        nc.drawRect(0f, ry1, rowHeaderPx, ry2, linePaint)
                        if (ry2 - ry1 > 12f) {
                            headerPaint.color = if (isSel) accentArgb else headerTextColor
                            nc.drawText((actualR + 1).toString(), rowHeaderPx / 2f, (ry1 + ry2) / 2f + headerPaint.textSize * 0.35f, headerPaint)
                        }
                    }
                }
                drawRowHeaders(visStartVisRow..visEndVisRow, scrolled = true)
                if (frozenRows > 0) drawRowHeaders(0 until frozenRows, scrolled = false)
                nc.restore()

                // Top-left select-all corner button
                fillPaint.color = headerBgColor
                nc.drawRect(0f, 0f, rowHeaderPx, colHeaderPx, fillPaint)
                linePaint.color = gridLineColor
                linePaint.strokeWidth = 1f
                nc.drawRect(0f, 0f, rowHeaderPx, colHeaderPx, linePaint)
                fillPaint.color = accentArgb
                val cornerTri = android.graphics.Path().apply {
                    moveTo(rowHeaderPx - 4f, colHeaderPx - 4f)
                    lineTo(rowHeaderPx - 14f, colHeaderPx - 4f)
                    lineTo(rowHeaderPx - 4f, colHeaderPx - 14f)
                    close()
                }
                nc.drawPath(cornerTri, fillPaint)
            }
        }

        // Brief zoom percentage badge
        AnimatedVisibility(
            visible = showZoomPill,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 36.dp, end = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.88f),
                shadowElevation = 4.dp
            ) {
                Text(
                    text = "${(zoomScale * 100f).roundToInt()}%",
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Floating Mini Menu above or below active selection (long press / handle release)
        if (showFloatingMiniMenu) {
            val menuY = remember(selY1, selY2, viewHeightPx) {
                val above = selY1 - 56f * density.density
                if (above > colHeaderPx + 8f) above else (selY2 + 12f).coerceAtMost(viewHeightPx - 64f * density.density)
            }.roundToInt()
            val menuX = selX1.coerceIn(rowHeaderPx, (viewWidthPx - 280f * density.density).coerceAtLeast(rowHeaderPx)).roundToInt()

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset { IntOffset(menuX, menuY) }
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    .shadow(4.dp, RoundedCornerShape(14.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    MiniMenuButton(Icons.Rounded.ContentCut, "Cut") { onMiniMenuAction("CUT") }
                    MiniMenuButton(Icons.Rounded.ContentCopy, "Copy") { onMiniMenuAction("COPY") }
                    if (canPaste) {
                        MiniMenuButton(Icons.Rounded.ContentPaste, "Paste") { onMiniMenuAction("PASTE") }
                    }
                    VerticalDivider(modifier = Modifier.heightIn(max = 22.dp))
                    MiniMenuButton(Icons.Rounded.CleaningServices, "Clear") { onMiniMenuAction("CLEAR") }
                    MiniMenuButton(Icons.Rounded.AutoAwesomeMosaic, if (selNorm.cellCount > 1L) "Merge" else "Fill") {
                        onMiniMenuAction(if (selNorm.cellCount > 1L) "MERGE" else "FILL_DOWN")
                    }
                    MiniMenuButton(Icons.Rounded.FormatColorText, "Format") { onMiniMenuAction("FORMAT") }
                }
            }
        }
    }
}

@Composable
private fun MiniMenuButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(end = 2.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

private fun buildCellTextPaint(
    style: SheetCellStyle?,
    colorArgb: Int,
    underlineLink: Boolean,
    effScale: Float
): TextPaint {
    val family = when (style?.fontFamily) {
        "Serif" -> Typeface.SERIF
        "Monospace" -> Typeface.MONOSPACE
        else -> Typeface.SANS_SERIF
    }
    val tfStyle = when {
        style?.bold == true && style.italic -> Typeface.BOLD_ITALIC
        style?.bold == true -> Typeface.BOLD
        style?.italic == true -> Typeface.ITALIC
        else -> Typeface.NORMAL
    }
    return TextPaint().apply {
        color = colorArgb
        textSize = ((style?.fontSizeSp ?: 11f) * effScale * 0.92f).coerceIn(6f, 96f)
        typeface = Typeface.create(family, tfStyle)
        isUnderlineText = (style?.underline == true) || underlineLink
        isStrikeThruText = style?.strikethrough == true
        isAntiAlias = true
    }
}

private fun drawCanvasBorderEdge(
    nc: android.graphics.Canvas,
    paint: Paint,
    edge: SheetBorderEdge,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    effScale: Float
) {
    if (edge.style == SheetBorderStyle.NONE) return
    paint.color = edge.colorArgb
    paint.strokeWidth = when (edge.style) {
        SheetBorderStyle.MEDIUM -> (1.7f * effScale).coerceAtLeast(2f)
        SheetBorderStyle.THICK -> (2.7f * effScale).coerceAtLeast(3f)
        else -> (1f * effScale).coerceAtLeast(1.1f)
    }
    paint.pathEffect = when (edge.style) {
        SheetBorderStyle.DASHED -> DashPathEffect(floatArrayOf(6f, 4f), 0f)
        SheetBorderStyle.DOTTED -> DashPathEffect(floatArrayOf(2f, 3f), 0f)
        else -> null
    }
    nc.drawLine(x1, y1, x2, y2, paint)
    paint.pathEffect = null
}

private fun upperBoundIndex(prefix: FloatArray, target: Float): Int {
    if (prefix.size <= 1) return 0
    var lo = 0
    var hi = prefix.size - 2
    var ans = 0
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (prefix[mid] <= target) {
            ans = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return ans
}

private fun hypotDist(a: Offset, b: Offset): Float =
    kotlin.math.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()

private fun isVeryDark(argb: Int): Boolean {
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    return (0.299 * r + 0.587 * g + 0.114 * b) < 70.0
}

private fun colLetter(index: Int): String {
    var n = index
    val sb = StringBuilder()
    while (n >= 0) {
        sb.append(('A' + (n % 26)))
        n = n / 26 - 1
    }
    return sb.reverse().toString()
}
