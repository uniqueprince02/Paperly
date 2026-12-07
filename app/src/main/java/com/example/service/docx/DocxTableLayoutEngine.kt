package com.example.service.docx

import com.example.service.docx.DocxDomUtils.attrBool
import com.example.service.docx.DocxDomUtils.findDirectChildren
import com.example.service.docx.DocxDomUtils.findFirstChild
import com.example.service.docx.DocxDomUtils.findFirstDescendant
import com.example.service.docx.DocxDomUtils.mapAlignment
import com.example.service.docx.DocxThemeAndStyleResolver.borderToCss
import com.example.service.docx.DocxThemeAndStyleResolver.resolveShadingFill
import org.w3c.dom.Element
import java.util.Locale

internal data class DocxTblLookFlags(
    val firstRow: Boolean = true,
    val lastRow: Boolean = false,
    val firstCol: Boolean = true,
    val lastCol: Boolean = false,
    val hBand: Boolean = true,
    val vBand: Boolean = false
)

internal object DocxTableLayoutEngine {

    private data class PreparedTableLayout(
        val tblShd: String?,
        val mergedBorders: DocxTableBorderSet,
        val tblStyle: DocxTableStyleDef,
        val tblLook: DocxTblLookFlags,
        val tblDefaultMargin: Element?,
        val colWidthPcts: List<Float>,
        val colWidthsPt: List<Float>,
        val tableWidthCss: String,
        val tableMarginLeftCss: String,
        val isFixedLayout: Boolean,
        val isFloating: Boolean,
        val floatStyleCss: String,
        val rows: List<Element>,
        val cellsPerRow: List<List<Element>>,
        val skipCell: Array<BooleanArray>,
        val rowSpanMap: Map<Pair<Int, Int>, Int>,
        val headerRowIndices: List<Int>
    )

    fun renderTable(
        tbl: Element,
        ctx: DocxRenderContext,
        nestedBlockRenderer: (Element, DocxRenderContext, DocxStyleOverride?) -> String
    ): String {
        val layout = prepareTableLayout(tbl, ctx) ?: return ""
        return emitTableSliceHtml(layout, layout.rows.indices.toList(), ctx, repeatedHeaderCount = 0, nestedBlockRenderer)
    }

    fun renderTablePaged(
        tbl: Element,
        ctx: DocxRenderContext,
        maxPageHeightPt: Float,
        currentHeightPt: () -> Float,
        addHeightPt: (Float) -> Unit,
        appendHtml: (String) -> Unit,
        flushPage: () -> Unit,
        isCurrentPageEmpty: () -> Boolean,
        nestedBlockRenderer: (Element, DocxRenderContext, DocxStyleOverride?) -> String
    ) {
        val layout = prepareTableLayout(tbl, ctx) ?: return
        var currentSlice = mutableListOf<Int>()
        var repeatedHeaderCount = 0

        for (rIdx in layout.rows.indices) {
            val (breakBeforeRow, breakAfterRow) = analyzeTableRowBreaks(layout.rows[rIdx])
            val rowH = estimateRowHeightPt(layout, rIdx, ctx)

            if (breakBeforeRow) {
                if (currentSlice.isNotEmpty()) {
                    appendHtml(emitTableSliceHtml(layout, currentSlice, ctx, repeatedHeaderCount, nestedBlockRenderer))
                    currentSlice = mutableListOf()
                    repeatedHeaderCount = 0
                }
                if (!isCurrentPageEmpty()) {
                    flushPage()
                }
                if (layout.headerRowIndices.isNotEmpty() && rIdx !in layout.headerRowIndices) {
                    currentSlice.addAll(layout.headerRowIndices)
                    repeatedHeaderCount = layout.headerRowIndices.size
                }
            } else {
                val wouldOverflow = currentHeightPt() + rowH > maxPageHeightPt
                if (wouldOverflow && (!isCurrentPageEmpty() || currentSlice.isNotEmpty())) {
                    if (currentSlice.isNotEmpty()) {
                        appendHtml(emitTableSliceHtml(layout, currentSlice, ctx, repeatedHeaderCount, nestedBlockRenderer))
                        currentSlice = mutableListOf()
                        repeatedHeaderCount = 0
                    }
                    flushPage()
                    if (layout.headerRowIndices.isNotEmpty() && rIdx !in layout.headerRowIndices) {
                        currentSlice.addAll(layout.headerRowIndices)
                        repeatedHeaderCount = layout.headerRowIndices.size
                    }
                }
            }

            currentSlice.add(rIdx)
            addHeightPt(rowH)

            if (breakAfterRow) {
                appendHtml(emitTableSliceHtml(layout, currentSlice, ctx, repeatedHeaderCount, nestedBlockRenderer))
                currentSlice = mutableListOf()
                repeatedHeaderCount = 0
                flushPage()
            }
        }

        if (currentSlice.isNotEmpty()) {
            appendHtml(emitTableSliceHtml(layout, currentSlice, ctx, repeatedHeaderCount, nestedBlockRenderer))
        }
    }

    private fun prepareTableLayout(tbl: Element, ctx: DocxRenderContext): PreparedTableLayout? {
        val rows = findDirectChildren(tbl, "w:tr")
        if (rows.isEmpty()) return null

        val tblPr = findFirstChild(tbl, "w:tblPr")
        val tblStyleId = tblPr?.let { findFirstChild(it, "w:tblStyle") }?.getAttribute("w:val")
        val tblStyle = ctx.resolveTableStyle(tblStyleId)
        val tblLook = parseTblLook(tblPr?.let { findFirstChild(it, "w:tblLook") })

        val inlineBorders = DocxThemeAndStyleResolver.parseBordersElement(
            tblPr?.let { findFirstChild(it, "w:tblBorders") },
            ctx.theme
        )
        val mergedBorders = inlineBorders.mergeOver(tblStyle.borders)
        val tblDefaultMargin = tblPr?.let { findFirstChild(it, "w:tblCellMar") }
        val tblShd = resolveShadingFill(tblPr?.let { findFirstChild(it, "w:shd") }, ctx.theme)
            ?: tblStyle.tblBgHex

        val gridCols = findFirstChild(tbl, "w:tblGrid")
            ?.let { findDirectChildren(it, "w:gridCol") }
            ?.mapNotNull { it.getAttribute("w:w").toFloatOrNull() }
            .orEmpty()

        val cellsPerRow = rows.map { findDirectChildren(it, "w:tc") }
        val colWidthPcts: List<Float> = if (gridCols.isNotEmpty() && gridCols.sum() > 0f) {
            val sum = gridCols.sum()
            gridCols.map { it / sum * 100f }
        } else {
            val row0 = cellsPerRow.firstOrNull().orEmpty()
            val row0Vals = row0.mapNotNull { tc ->
                val tcW = findFirstChild(tc, "w:tcPr")?.let { findFirstChild(it, "w:tcW") } ?: return@mapNotNull null
                val tp = tcW.getAttribute("w:type").trim().lowercase(Locale.US)
                // In OOXML, omitted w:type defaults to "dxa" (twips)
                if (tp.isEmpty() || tp == "dxa" || tp == "pct") tcW.getAttribute("w:w").toFloatOrNull() else null
            }
            if (row0Vals.size == row0.size && row0Vals.sum() > 0f) {
                val sum = row0Vals.sum()
                row0Vals.map { it / sum * 100f }
            } else emptyList()
        }

        // Resolve exact table total width (`w:tblW`), negative/positive table indentation (`w:tblInd`), and alignment (`w:jc`)
        val tblWEl = tblPr?.let { findFirstChild(it, "w:tblW") }
        val tblWVal = tblWEl?.getAttribute("w:w")?.toFloatOrNull()
        val tblWType = tblWEl?.getAttribute("w:type")?.trim()?.lowercase(Locale.US).orEmpty()
        val explicitTblWidthPt: Float? = when {
            tblWVal != null && tblWVal > 0f && tblWType == "pct" -> (ctx.printableWidthPt * (tblWVal / 5000f)).coerceIn(80f, ctx.pageWidthPt - 12f)
            tblWVal != null && tblWVal > 0f && (tblWType == "dxa" || tblWType.isEmpty()) -> (tblWVal / 20f).coerceIn(80f, ctx.pageWidthPt - 12f)
            gridCols.isNotEmpty() && gridCols.sum() > 0f -> {
                val gridSumPt = gridCols.sum() / 20f
                if (gridSumPt > ctx.printableWidthPt + 2f && gridSumPt <= ctx.pageWidthPt - 12f) gridSumPt else null
            }
            else -> null
        }

        val tblIndEl = tblPr?.let { findFirstChild(it, "w:tblInd") }
        val tblIndType = tblIndEl?.getAttribute("w:type")?.trim()?.lowercase(Locale.US).orEmpty()
        val rawIndPt = tblIndEl?.getAttribute("w:w")?.toFloatOrNull()?.let {
            if (tblIndType.isEmpty() || tblIndType == "dxa") it / 20f else 0f
        } ?: 0f

        val tblJc = tblPr?.let { findFirstChild(it, "w:jc") }?.getAttribute("w:val")?.lowercase(Locale.US)
        val tableWidthCss = when {
            explicitTblWidthPt != null -> "width:${"%.2f".format(Locale.US, explicitTblWidthPt)}pt;"
            else -> "width:100%;"
        }
        val effectiveTableWidthPt = explicitTblWidthPt ?: ctx.printableWidthPt
        val tableMarginLeftCss = when {
            tblJc == "center" -> "margin-left:auto;margin-right:auto;"
            tblJc == "right" || tblJc == "end" -> "margin-left:auto;margin-right:0;"
            rawIndPt != 0f -> {
                val clamped = rawIndPt.coerceIn(-ctx.marginLeftPt + 6f, (ctx.printableWidthPt - 120f).coerceAtLeast(0f))
                "margin-left:${"%.2f".format(Locale.US, clamped)}pt;"
            }
            explicitTblWidthPt != null && explicitTblWidthPt > ctx.printableWidthPt -> {
                val shift = -((explicitTblWidthPt - ctx.printableWidthPt) / 2f).coerceAtMost(ctx.marginLeftPt - 6f)
                "margin-left:${"%.2f".format(Locale.US, shift)}pt;"
            }
            else -> ""
        }

        val colWidthsPt = if (colWidthPcts.isNotEmpty()) {
            colWidthPcts.map { effectiveTableWidthPt * (it / 100f) }
        } else {
            val maxCols = cellsPerRow.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
            List(maxCols) { effectiveTableWidthPt / maxCols }
        }

        val tblLayoutType = tblPr?.let { findFirstChild(it, "w:tblLayout") }?.getAttribute("w:type")?.lowercase(Locale.US)
        val isFixedLayout = tblLayoutType != "autofit" || colWidthPcts.isNotEmpty()

        val tblpPr = tblPr?.let { findFirstChild(it, "w:tblpPr") }
        val isFloating = tblpPr != null
        val floatStyleCss = if (tblpPr != null) {
            val hAlign = tblpPr.getAttribute("w:tblpXSpec").lowercase(Locale.US)
            if (hAlign == "right") "float:right;margin:0 0 6pt 10pt;"
            else if (hAlign == "left") "float:left;margin:0 10pt 6pt 0;"
            else ""
        } else ""

        val rowCount = rows.size
        val skipCell = Array(rowCount) { BooleanArray(48) }
        val rowSpanMap = mutableMapOf<Pair<Int, Int>, Int>()

        for (rIdx in cellsPerRow.indices) {
            var colCursor = 0
            for (tc in cellsPerRow[rIdx]) {
                val tcPr = findFirstChild(tc, "w:tcPr")
                val span = tcPr?.let { findFirstChild(it, "w:gridSpan") }?.getAttribute("w:val")?.toIntOrNull() ?: 1
                val vMerge = tcPr?.let { findFirstChild(it, "w:vMerge") }
                if (vMerge != null) {
                    val vVal = vMerge.getAttribute("w:val")
                    if (vVal == "restart") {
                        var spanRows = 1
                        var lookR = rIdx + 1
                        while (lookR < rowCount) {
                            val nextTc = findCellAtGridCol(cellsPerRow[lookR], colCursor)
                            val nextVMerge = nextTc?.let { findFirstChild(it, "w:tcPr") }?.let { findFirstChild(it, "w:vMerge") }
                            if (nextVMerge != null && nextVMerge.getAttribute("w:val") != "restart") {
                                if (colCursor < 48) skipCell[lookR][colCursor] = true
                                spanRows++
                                lookR++
                            } else {
                                break
                            }
                        }
                        if (spanRows > 1) rowSpanMap[rIdx to colCursor] = spanRows
                    }
                }
                colCursor += span
            }
        }

        val headerRowIndices = mutableListOf<Int>()
        for (rIdx in rows.indices) {
            val isHdr = findFirstChild(rows[rIdx], "w:trPr")?.let { findFirstChild(it, "w:tblHeader") } != null
            if (isHdr) headerRowIndices.add(rIdx) else break
        }

        return PreparedTableLayout(
            tblShd = tblShd,
            mergedBorders = mergedBorders,
            tblStyle = tblStyle,
            tblLook = tblLook,
            tblDefaultMargin = tblDefaultMargin,
            colWidthPcts = colWidthPcts,
            colWidthsPt = colWidthsPt,
            tableWidthCss = tableWidthCss,
            tableMarginLeftCss = tableMarginLeftCss,
            isFixedLayout = isFixedLayout,
            isFloating = isFloating,
            floatStyleCss = floatStyleCss,
            rows = rows,
            cellsPerRow = cellsPerRow,
            skipCell = skipCell,
            rowSpanMap = rowSpanMap,
            headerRowIndices = headerRowIndices
        )
    }

    private fun parseTblLook(el: Element?): DocxTblLookFlags {
        if (el == null) return DocxTblLookFlags()
        val hexVal = el.getAttribute("w:val").trim().toIntOrNull(16)
        fun attrFlag(name: String, mask: Int, defaultVal: Boolean): Boolean {
            val raw = el.getAttribute(name)
            if (raw.isNotBlank()) return raw == "1" || raw.equals("true", true)
            if (hexVal != null) return (hexVal and mask) != 0
            return defaultVal
        }
        val noHBand = attrFlag("w:noHBand", 0x0200, false)
        val noVBand = attrFlag("w:noVBand", 0x0400, true)
        return DocxTblLookFlags(
            firstRow = attrFlag("w:firstRow", 0x0020, true),
            lastRow = attrFlag("w:lastRow", 0x0040, false),
            firstCol = attrFlag("w:firstColumn", 0x0080, false),
            lastCol = attrFlag("w:lastColumn", 0x0100, false),
            hBand = !noHBand,
            vBand = !noVBand
        )
    }

    private fun analyzeTableRowBreaks(tr: Element): Pair<Boolean, Boolean> {
        var breakBeforeRow = false
        var breakAfterRow = false
        val cells = findDirectChildren(tr, "w:tc")
        for (tc in cells) {
            val paras = findDirectChildren(tc, "w:p")
            for ((pIdx, p) in paras.withIndex()) {
                val info = DocxPageLayoutEngine.analyzeParagraphBreaks(p)
                if (info.breakBefore && pIdx == 0) breakBeforeRow = true
                if (info.breakBefore && pIdx > 0) breakBeforeRow = true
                if (info.hasExplicitAfterBreak) breakAfterRow = true
            }
        }
        return breakBeforeRow to breakAfterRow
    }

    private fun estimateRowHeightPt(layout: PreparedTableLayout, rIdx: Int, ctx: DocxRenderContext): Float {
        val tr = layout.rows[rIdx]
        val trPr = findFirstChild(tr, "w:trPr")
        val trHeightEl = trPr?.let { findFirstChild(it, "w:trHeight") }
        val trHeightRule = trHeightEl?.getAttribute("w:hRule")?.lowercase(Locale.US).orEmpty()
        val trHeightPt = trHeightEl?.getAttribute("w:val")?.toFloatOrNull()?.div(20f)
        if (trHeightPt != null && trHeightRule == "exact") return trHeightPt.coerceAtLeast(8f)

        val tcs = layout.cellsPerRow[rIdx]
        var maxCellH = 20f
        var colCursor = 0
        for (tc in tcs) {
            val tcPr = findFirstChild(tc, "w:tcPr")
            val span = tcPr?.let { findFirstChild(it, "w:gridSpan") }?.getAttribute("w:val")?.toIntOrNull() ?: 1
            var availW = 0f
            for (c in colCursor until (colCursor + span)) {
                availW += layout.colWidthsPt.getOrElse(c) { 80f }
            }
            availW = (availW - 6f).coerceAtLeast(20f)
            var cellH = 5f
            for (p in findDirectChildren(tc, "w:p")) {
                cellH += DocxFieldAndTextRenderer.estimateParagraphHeightPt(p, availW, ctx)
            }
            for (subTbl in findDirectChildren(tc, "w:tbl")) {
                cellH += findDirectChildren(subTbl, "w:tr").size * 22f
            }
            if (cellH > maxCellH) maxCellH = cellH
            colCursor += span
        }
        return if (trHeightPt != null) maxOf(maxCellH, trHeightPt) else maxCellH
    }

    private fun emitTableSliceHtml(
        layout: PreparedTableLayout,
        rowIndices: List<Int>,
        ctx: DocxRenderContext,
        repeatedHeaderCount: Int = 0,
        nestedBlockRenderer: (Element, DocxRenderContext, DocxStyleOverride?) -> String
    ): String {
        if (rowIndices.isEmpty()) return ""
        val sb = StringBuilder()
        val clearCss = if (layout.isFloating) layout.floatStyleCss else "clear:both;"
        val tblLayoutCss = if (layout.isFixedLayout) "table-layout:fixed;" else "table-layout:auto;"

        sb.append("<table style=\"border-collapse:collapse;${layout.tableWidthCss}${layout.tableMarginLeftCss}$tblLayoutCss$clearCss margin-top:0;margin-bottom:0;")
        if (layout.tblShd != null) sb.append("background-color:${layout.tblShd};")
        sb.append("\">")

        if (layout.colWidthPcts.isNotEmpty()) {
            sb.append("<colgroup>")
            for (pct in layout.colWidthPcts) {
                sb.append("<col style=\"width:${"%.2f".format(Locale.US, pct)}%;\"/>")
            }
            sb.append("</colgroup>")
        }

        val lastRealRow = rowIndices.last()
        val lastDocRowIdx = layout.rows.lastIndex
        val lastPos = rowIndices.lastIndex
        val defMarTop = layout.tblStyle.cellMarTopPt ?: 2.0f
        val defMarRight = layout.tblStyle.cellMarRightPt ?: 3.5f
        val defMarBottom = layout.tblStyle.cellMarBottomPt ?: 2.0f
        val defMarLeft = layout.tblStyle.cellMarLeftPt ?: 3.5f

        for ((pos, rIdx) in rowIndices.withIndex()) {
            val isRepeatedHeader = pos < repeatedHeaderCount
            val rowCtx = if (isRepeatedHeader) ctx.copy(suppressEditIds = true) else ctx
            val isFirstVisibleRow = pos == 0
            val isLastVisibleRow = pos == lastPos

            val tr = layout.rows[rIdx]
            val trPr = findFirstChild(tr, "w:trPr")
            val trHeightEl = trPr?.let { findFirstChild(it, "w:trHeight") }
            val trHeightPt = trHeightEl?.getAttribute("w:val")?.toFloatOrNull()?.div(20f)
            val trHeightRule = trHeightEl?.getAttribute("w:hRule")?.lowercase(Locale.US).orEmpty()
            val trExBorders = findFirstChild(tr, "w:tblPrEx")?.let { findFirstChild(it, "w:tblBorders") }?.let {
                DocxThemeAndStyleResolver.parseBordersElement(it, ctx.theme)
            } ?: DocxTableBorderSet()

            val effectiveRowBorders = trExBorders.mergeOver(layout.mergedBorders)

            val trStyle = buildString {
                if (trHeightPt != null && trHeightPt > 0f) {
                    if (trHeightRule == "exact") append("height:${"%.1f".format(Locale.US, trHeightPt)}pt;")
                    else append("min-height:${"%.1f".format(Locale.US, trHeightPt)}pt;")
                }
            }
            sb.append(if (trStyle.isNotEmpty()) "<tr style=\"$trStyle\">" else "<tr>")

            val tcs = layout.cellsPerRow[rIdx]
            val isHeaderRowFlag = layout.tblLook.firstRow && (rIdx == 0 || rIdx in layout.headerRowIndices)
            val isLastRowFlag = layout.tblLook.lastRow && rIdx == lastDocRowIdx

            var colCursor = 0
            for (cIdx in tcs.indices) {
                val tc = tcs[cIdx]
                val tcPr = findFirstChild(tc, "w:tcPr")
                val colSpan = tcPr?.let { findFirstChild(it, "w:gridSpan") }?.getAttribute("w:val")?.toIntOrNull() ?: 1
                if (colCursor < 48 && layout.skipCell[rIdx][colCursor]) {
                    if (isFirstVisibleRow) {
                        sb.append("<td")
                        if (colSpan > 1) sb.append(" colspan=\"$colSpan\"")
                        val bL = if (cIdx == 0) effectiveRowBorders.left else effectiveRowBorders.insideV
                        val bR = if (cIdx == tcs.lastIndex) effectiveRowBorders.right else effectiveRowBorders.insideV
                        val phStyle = buildString {
                            if (effectiveRowBorders.top != null && effectiveRowBorders.top != "none") append("border-top:${effectiveRowBorders.top};")
                            if (bL != null && bL != "none") append("border-left:$bL;")
                            if (bR != null && bR != "none") append("border-right:$bR;")
                        }
                        sb.append(" style=\"$phStyle\"></td>")
                    }
                    colCursor += colSpan
                    continue
                }

                val rawRowSpan = layout.rowSpanMap[rIdx to colCursor] ?: 1
                val rowSpan = if (rawRowSpan > 1) {
                    val maxRemain = (lastRealRow - rIdx + 1).coerceAtLeast(1)
                    rawRowSpan.coerceAtMost(maxRemain)
                } else 1

                val isFirstColFlag = layout.tblLook.firstCol && cIdx == 0
                val isLastColFlag = layout.tblLook.lastCol && cIdx == tcs.lastIndex
                val cellCond = resolveCellConditionalFormat(
                    style = layout.tblStyle,
                    tblLook = layout.tblLook,
                    rIdx = rIdx,
                    cIdx = cIdx,
                    isFirstRow = isHeaderRowFlag,
                    isLastRow = isLastRowFlag,
                    isFirstCol = isFirstColFlag,
                    isLastCol = isLastColFlag
                )

                val fill = resolveShadingFill(tcPr?.let { findFirstChild(it, "w:shd") }, ctx.theme)
                    ?: cellCond.bgHex
                    ?: layout.tblStyle.tcBgHex

                val vAlign = tcPr?.let { findFirstChild(it, "w:vAlign") }?.getAttribute("w:val")?.let {
                    when (it.lowercase(Locale.US)) {
                        "center" -> "middle"
                        "bottom" -> "bottom"
                        else -> "top"
                    }
                } ?: "top"

                val tcBorders = DocxThemeAndStyleResolver.parseBordersElement(
                    tcPr?.let { findFirstChild(it, "w:tcBorders") },
                    ctx.theme
                )
                val bTop = tcBorders.top
                    ?: cellCond.borders.top
                    ?: if (isFirstVisibleRow) (effectiveRowBorders.top ?: effectiveRowBorders.insideH) else effectiveRowBorders.insideH
                val bBottom = tcBorders.bottom
                    ?: cellCond.borders.bottom
                    ?: if (isLastVisibleRow) (effectiveRowBorders.bottom ?: effectiveRowBorders.insideH) else effectiveRowBorders.insideH
                val bLeft = tcBorders.left
                    ?: cellCond.borders.left
                    ?: if (cIdx == 0) effectiveRowBorders.left else effectiveRowBorders.insideV
                val bRight = tcBorders.right
                    ?: cellCond.borders.right
                    ?: if (cIdx == tcs.lastIndex) effectiveRowBorders.right else effectiveRowBorders.insideV

                // Compute column width for padding and wrap guard
                var cellWidthPt = 0f
                for (c in colCursor until (colCursor + colSpan)) {
                    cellWidthPt += layout.colWidthsPt.getOrElse(c) { 64f }
                }

                val tcMar = tcPr?.let { findFirstChild(it, "w:tcMar") } ?: layout.tblDefaultMargin
                val rawPadTop = marPt(tcMar, "w:top", defMarTop)
                val rawPadRight = marPt(tcMar, "w:right", "w:end", defMarRight)
                val rawPadBottom = marPt(tcMar, "w:bottom", defMarBottom)
                val rawPadLeft = marPt(tcMar, "w:left", "w:start", defMarLeft)
                // Prevent generous default cell margins from starving narrow academic columns ("Q. No.", "Marks", "CO", "RBT Level")
                val padRight = if (cellWidthPt < 56f) minOf(rawPadRight, 2.0f) else rawPadRight
                val padLeft = if (cellWidthPt < 56f) minOf(rawPadLeft, 2.0f) else rawPadLeft

                val hasNoWrap = tcPr?.let { findFirstChild(it, "w:noWrap") } != null
                val fitText = tcPr?.let { findFirstChild(it, "w:tcFitText") } != null

                val tdStyle = buildString {
                    append("vertical-align:$vAlign;")
                    append("padding:${"%.1f".format(Locale.US, rawPadTop)}pt ${"%.1f".format(Locale.US, padRight)}pt ${"%.1f".format(Locale.US, rawPadBottom)}pt ${"%.1f".format(Locale.US, padLeft)}pt;")
                    if (fill != null) append("background-color:$fill;")
                    if (bTop != null && bTop != "none") append("border-top:$bTop;")
                    if (bBottom != null && bBottom != "none") append("border-bottom:$bBottom;")
                    if (bLeft != null && bLeft != "none") append("border-left:$bLeft;")
                    if (bRight != null && bRight != "none") append("border-right:$bRight;")
                    if (cellCond.bold == true) append("font-weight:700;")
                    if (cellCond.italic == true) append("font-style:italic;")
                    cellCond.colorHex?.let { append("color:$it;") }
                    if (hasNoWrap) append("white-space:nowrap;")
                    else if (cellWidthPt < 70f) append("overflow-wrap:normal;word-break:normal;")
                    if (fitText) append("letter-spacing:-0.2pt;")
                    if (layout.colWidthPcts.isEmpty()) {
                        val tcW = tcPr?.let { findFirstChild(it, "w:tcW") }
                        val wVal = tcW?.getAttribute("w:w")?.toFloatOrNull()
                        val wType = tcW?.getAttribute("w:type")
                        if (wVal != null && wVal > 0f && wType == "pct") {
                            append("width:${(wVal / 50f).coerceIn(5f, 100f)}%;")
                        }
                    }
                }

                val override = if (
                    cellCond.bold != null || cellCond.italic != null || cellCond.colorHex != null ||
                    cellCond.fontSizePt != null || cellCond.align != null
                ) {
                    DocxStyleOverride(
                        bold = cellCond.bold,
                        italic = cellCond.italic,
                        colorHex = cellCond.colorHex,
                        fontSizePt = cellCond.fontSizePt,
                        align = cellCond.align
                    )
                } else null

                sb.append("<td")
                if (colSpan > 1) sb.append(" colspan=\"$colSpan\"")
                if (rowSpan > 1) sb.append(" rowspan=\"$rowSpan\"")
                sb.append(" style=\"$tdStyle\">")
                sb.append(nestedBlockRenderer(tc, rowCtx, override))
                sb.append("</td>")
                colCursor += colSpan
            }
            sb.append("</tr>")
        }
        sb.append("</table>")
        return sb.toString()
    }

    private fun resolveCellConditionalFormat(
        style: DocxTableStyleDef,
        tblLook: DocxTblLookFlags,
        rIdx: Int,
        cIdx: Int,
        isFirstRow: Boolean,
        isLastRow: Boolean,
        isFirstCol: Boolean,
        isLastCol: Boolean
    ): DocxTableCondFormat {
        var acc = style.condFormats["wholeTable"] ?: DocxTableCondFormat()
        if (tblLook.vBand) {
            val vbKey = if (cIdx % 2 == 0) "band1Vert" else "band2Vert"
            style.condFormats[vbKey]?.let { acc = it.mergeOver(acc) }
        }
        if (tblLook.hBand && !isFirstRow && !isLastRow) {
            val hbKey = if (rIdx % 2 == 1) "band1Horz" else "band2Horz"
            style.condFormats[hbKey]?.let { acc = it.mergeOver(acc) }
        }
        if (isFirstCol) style.condFormats["firstCol"]?.let { acc = it.mergeOver(acc) }
        if (isLastCol) style.condFormats["lastCol"]?.let { acc = it.mergeOver(acc) }
        if (isFirstRow) style.condFormats["firstRow"]?.let { acc = it.mergeOver(acc) }
        if (isLastRow) style.condFormats["lastRow"]?.let { acc = it.mergeOver(acc) }
        if (isFirstRow && isFirstCol) style.condFormats["nwCell"]?.let { acc = it.mergeOver(acc) }
        if (isFirstRow && isLastCol) style.condFormats["neCell"]?.let { acc = it.mergeOver(acc) }
        if (isLastRow && isFirstCol) style.condFormats["swCell"]?.let { acc = it.mergeOver(acc) }
        if (isLastRow && isLastCol) style.condFormats["seCell"]?.let { acc = it.mergeOver(acc) }
        return acc
    }

    private fun marPt(marEl: Element?, attr1: String, fallbackPt: Float): Float {
        val child = marEl?.let { findFirstChild(it, attr1) } ?: return fallbackPt
        return (child.getAttribute("w:w").toFloatOrNull()?.div(20f) ?: fallbackPt).coerceIn(0f, 72f)
    }

    private fun marPt(marEl: Element?, attr1: String, attr2: String, fallbackPt: Float): Float {
        val child = marEl?.let { findFirstChild(it, attr1) ?: findFirstChild(it, attr2) } ?: return fallbackPt
        return (child.getAttribute("w:w").toFloatOrNull()?.div(20f) ?: fallbackPt).coerceIn(0f, 72f)
    }

    private fun findCellAtGridCol(cells: List<Element>, targetCol: Int): Element? {
        var cursor = 0
        for (tc in cells) {
            if (cursor == targetCol) return tc
            val span = findFirstChild(tc, "w:tcPr")
                ?.let { findFirstChild(it, "w:gridSpan") }
                ?.getAttribute("w:val")?.toIntOrNull() ?: 1
            cursor += span
        }
        return null
    }
}
