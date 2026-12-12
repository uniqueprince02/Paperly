package com.example.service.docx

import com.example.service.docx.DocxDomUtils.findDirectChildren
import com.example.service.docx.DocxDomUtils.findFirstChild
import com.example.service.docx.DocxDomUtils.findFirstDescendant
import com.example.service.docx.DocxDomUtils.findLastChild
import org.w3c.dom.Element
import java.util.Locale
import kotlin.math.roundToInt

internal data class ParagraphBreakInfo(
    val breakBefore: Boolean = false,
    val hasExplicitAfterBreak: Boolean = false,
    val splitIndexInChildNodes: Int = -1
)

internal data class DocxSectionGeometry(
    val pageWidthPt: Float = 595.3f,
    val pageHeightPt: Float = 841.9f,
    val marginTopPt: Float = 54f,
    val marginRightPt: Float = 54f,
    val marginBottomPt: Float = 54f,
    val marginLeftPt: Float = 54f,
    val headerDistPt: Float = 24f,
    val footerDistPt: Float = 24f,
    val gutterPt: Float = 0f,
    val colsNum: Int = 1,
    val colsSpacePt: Float = 36f,
    val colsSep: Boolean = false,
    val titlePg: Boolean = false,
    val pgNumStart: Int? = null,
    val sectType: String = "nextPage",
    val sectPr: Element? = null
)

internal data class DocxRenderedPage(
    val htmlBody: String,
    val geometry: DocxSectionGeometry,
    val headerHtml: String = "",
    val footerHtml: String = "",
    val footnoteHtml: String = "",
    val pageNumForField: Int = 1,
    val sectionPagesCount: Int = 1
)

internal object DocxPageLayoutEngine {

    fun parseSectionGeometry(sectPr: Element?): DocxSectionGeometry {
        if (sectPr == null) return DocxSectionGeometry()
        val pgSzEl = findFirstChild(sectPr, "w:pgSz")
        val rawW = (pgSzEl?.getAttribute("w:w")?.toFloatOrNull()?.div(20f) ?: 595.3f).coerceIn(260f, 1600f)
        val rawH = (pgSzEl?.getAttribute("w:h")?.toFloatOrNull()?.div(20f) ?: 841.9f).coerceIn(300f, 2000f)
        val isLand = pgSzEl?.getAttribute("w:orient").equals("landscape", ignoreCase = true)
        val pageWidthPt = if (isLand && rawW < rawH) rawH else rawW
        val pageHeightPt = if (isLand && rawW < rawH) rawW else rawH

        val pgMarEl = findFirstChild(sectPr, "w:pgMar")
        val mTop = (pgMarEl?.getAttribute("w:top")?.toFloatOrNull()?.div(20f) ?: 54f).coerceIn(0f, 144f)
        val mRight = (pgMarEl?.getAttribute("w:right")?.toFloatOrNull()?.div(20f) ?: 54f).coerceIn(0f, 144f)
        val mBottom = (pgMarEl?.getAttribute("w:bottom")?.toFloatOrNull()?.div(20f) ?: 54f).coerceIn(0f, 144f)
        val mLeft = (pgMarEl?.getAttribute("w:left")?.toFloatOrNull()?.div(20f) ?: 54f).coerceIn(0f, 144f)
        val hdrDist = (pgMarEl?.getAttribute("w:header")?.toFloatOrNull()?.div(20f) ?: (mTop * 0.35f)).coerceIn(4f, 96f)
        val ftrDist = (pgMarEl?.getAttribute("w:footer")?.toFloatOrNull()?.div(20f) ?: (mBottom * 0.35f)).coerceIn(4f, 96f)
        val gutter = (pgMarEl?.getAttribute("w:gutter")?.toFloatOrNull()?.div(20f) ?: 0f).coerceIn(0f, 72f)

        val colsEl = findFirstChild(sectPr, "w:cols")
        val colsNum = colsEl?.getAttribute("w:num")?.toIntOrNull()?.coerceIn(1, 4) ?: 1
        val colsSpace = colsEl?.getAttribute("w:space")?.toFloatOrNull()?.div(20f)?.coerceIn(6f, 72f) ?: 36f
        val colsSep = colsEl?.getAttribute("w:sep") == "1"

        val titlePg = findFirstChild(sectPr, "w:titlePg") != null
        val pgNumStart = findFirstChild(sectPr, "w:pgNumType")?.getAttribute("w:start")?.toIntOrNull()
        val sectType = findFirstChild(sectPr, "w:type")?.getAttribute("w:val")?.lowercase(Locale.US) ?: "nextPage"

        return DocxSectionGeometry(
            pageWidthPt = pageWidthPt,
            pageHeightPt = pageHeightPt,
            marginTopPt = mTop,
            marginRightPt = mRight,
            marginBottomPt = mBottom,
            marginLeftPt = mLeft,
            headerDistPt = hdrDist,
            footerDistPt = ftrDist,
            gutterPt = gutter,
            colsNum = colsNum,
            colsSpacePt = colsSpace,
            colsSep = colsSep,
            titlePg = titlePg,
            pgNumStart = pgNumStart,
            sectType = sectType,
            sectPr = sectPr
        )
    }

    fun renderBodyPagedWithSections(
        body: Element,
        baseCtx: DocxRenderContext,
        fitLandscape: Boolean,
        headerFooterResolver: (DocxSectionGeometry, Int, Int, Int, DocxRenderContext) -> Pair<String, String>
    ): List<DocxRenderedPage> {
        val defaultSectPr = findLastChild(body, "w:sectPr")
        val hasWordBreaks = bodyHasBreakMarkers(body)

        // Segment top-level body nodes into logical section runs
        data class SectionRun(
            val elements: MutableList<Element> = mutableListOf(),
            var geom: DocxSectionGeometry = parseSectionGeometry(defaultSectPr)
        )

        val runs = mutableListOf<SectionRun>()
        var currentRun = SectionRun()

        fun collectTopLevelIntoRuns(parent: Element) {
            val list = parent.childNodes
            for (i in 0 until list.length) {
                val el = list.item(i) as? Element ?: continue
                val local = DocxDomUtils.localName(el)
                when {
                    el.tagName == "w:p" -> {
                        currentRun.elements.add(el)
                        val pSect = findFirstChild(el, "w:pPr")?.let { findFirstChild(it, "w:sectPr") }
                        if (pSect != null) {
                            currentRun.geom = parseSectionGeometry(pSect)
                            runs.add(currentRun)
                            currentRun = SectionRun()
                        }
                    }
                    el.tagName == "w:tbl" || local == "oMathPara" || local == "oMath" -> currentRun.elements.add(el)
                    el.tagName == "w:sdt" -> findFirstChild(el, "w:sdtContent")?.let { collectTopLevelIntoRuns(it) }
                    el.tagName == "mc:AlternateContent" -> {
                        val choice = findFirstChild(el, "mc:Choice")
                        val fallback = findFirstChild(el, "mc:Fallback")
                        val beforeSize = currentRun.elements.size
                        val beforeRuns = runs.size
                        if (choice != null) collectTopLevelIntoRuns(choice)
                        if (currentRun.elements.size == beforeSize && runs.size == beforeRuns && fallback != null) {
                            collectTopLevelIntoRuns(fallback)
                        }
                    }
                }
            }
        }
        collectTopLevelIntoRuns(body)
        if (currentRun.elements.isNotEmpty() || runs.isEmpty()) {
            currentRun.geom = parseSectionGeometry(defaultSectPr)
            runs.add(currentRun)
        }

        val renderedPages = mutableListOf<DocxRenderedPage>()
        val listCounters = baseCtx.listCounters

        // Helper for rendering child nodes inside tc or txbxContent
        fun renderContainerChildren(
            parent: Element,
            ctx: DocxRenderContext,
            cellOverride: DocxStyleOverride? = null
        ): String {
            val sb = StringBuilder()
            val children = parent.childNodes
            val parasList = findDirectChildren(parent, "w:p")
            for (i in 0 until children.length) {
                val child = children.item(i) as? Element ?: continue
                val childLocal = DocxDomUtils.localName(child)
                when {
                    child.tagName == "w:p" -> {
                        val curPStyle = findFirstChild(child, "w:pPr")?.let { findFirstChild(it, "w:pStyle") }?.getAttribute("w:val")
                        val pIdxInList = parasList.indexOf(child)
                        val nextP = if (pIdxInList >= 0 && pIdxInList + 1 < parasList.size) parasList[pIdxInList + 1] else null
                        val nextPStyle = nextP?.let { findFirstChild(it, "w:pPr") }?.let { findFirstChild(it, "w:pStyle") }?.getAttribute("w:val")
                        val sameStyleNext = curPStyle != null && curPStyle == nextPStyle
                        sb.append(DocxFieldAndTextRenderer.renderParagraph(child, ctx, cellOverride = cellOverride, collapseContextualAfter = sameStyleNext))
                    }
                    childLocal == "oMathPara" || childLocal == "oMath" -> {
                        val mathHtml = DocxOmmlRenderer.renderOmmlElementHtml(child, ctx.editable) { innerRun ->
                            DocxFieldAndTextRenderer.renderStandaloneRun(innerRun, ctx)
                        }
                        if (mathHtml.isNotEmpty()) sb.append("<p style=\"margin:2pt 0 4pt 0;text-align:center;\">$mathHtml</p>")
                    }
                    child.tagName == "w:tbl" -> sb.append(
                        DocxTableLayoutEngine.renderTable(child, ctx) { cellEl, cellCtx, ov ->
                            renderContainerChildren(cellEl, cellCtx, ov)
                        }
                    )
                    child.tagName == "w:sdt" -> findFirstChild(child, "w:sdtContent")?.let { sb.append(renderContainerChildren(it, ctx, cellOverride)) }
                    child.tagName == "mc:AlternateContent" -> {
                        val ch = findFirstChild(child, "mc:Choice")
                        val fb = findFirstChild(child, "mc:Fallback")
                        val chHtml = ch?.let { renderContainerChildren(it, ctx, cellOverride) }.orEmpty()
                        sb.append(chHtml.ifBlank { fb?.let { renderContainerChildren(it, ctx, cellOverride) }.orEmpty() })
                    }
                }
            }
            return sb.toString()
        }

        val txbxRendererFn: (Element, DocxRenderContext) -> String = { txbxEl, tCtx ->
            renderContainerChildren(txbxEl, tCtx)
        }

        var continuousPageBuf = StringBuilder()
        var continuousHeightPt = 0f
        var continuousGeom: DocxSectionGeometry? = null
        var continuousFootnotes = mutableListOf<String>()

        for ((runIdx, run) in runs.withIndex()) {
            val g = run.geom
            val isContinuousWithPrev = runIdx > 0 && g.sectType == "continuous" && continuousGeom != null
            val sectCtx = baseCtx.copy(
                pageWidthPt = g.pageWidthPt,
                pageHeightPt = g.pageHeightPt,
                marginTopPt = g.marginTopPt,
                marginRightPt = g.marginRightPt,
                marginBottomPt = g.marginBottomPt,
                marginLeftPt = g.marginLeftPt,
                headerDistPt = g.headerDistPt,
                footerDistPt = g.footerDistPt,
                gutterPt = g.gutterPt,
                listCounters = listCounters,
                txbxRenderer = txbxRendererFn
            )
            val maxPageHeightPt = if (hasWordBreaks) sectCtx.printableHeightPt * 1.42f else sectCtx.printableHeightPt * 1.01f

            val sectionPages = mutableListOf<Pair<String, List<String>>>()
            var currentPage = if (isContinuousWithPrev) continuousPageBuf else StringBuilder()
            var currentHeightPt = if (isContinuousWithPrev) continuousHeightPt else 0f
            val pageFootnotes = if (isContinuousWithPrev) continuousFootnotes else mutableListOf()

            if (g.colsNum > 1) {
                val gap = "${"%.1f".format(Locale.US, g.colsSpacePt)}pt"
                val rule = if (g.colsSep) "column-rule:1px solid #BDBDBD;" else ""
                currentPage.append("<div style=\"column-count:${g.colsNum};column-gap:$gap;$rule\">")
            }

            fun flushSectionPageIfNonEmpty() {
                if (currentPage.isNotBlank()) {
                    if (g.colsNum > 1) currentPage.append("</div>")
                    sectionPages.add(currentPage.toString() to pageFootnotes.toList())
                    currentPage = StringBuilder()
                    if (g.colsNum > 1) {
                        val gap = "${"%.1f".format(Locale.US, g.colsSpacePt)}pt"
                        val rule = if (g.colsSep) "column-rule:1px solid #BDBDBD;" else ""
                        currentPage.append("<div style=\"column-count:${g.colsNum};column-gap:$gap;$rule\">")
                    }
                    currentHeightPt = 0f
                    pageFootnotes.clear()
                }
            }

            val sectEls = run.elements
            for (idx in sectEls.indices) {
                val child = sectEls[idx]
                when (child.tagName) {
                    "w:p" -> {
                        val pCtx = sectCtx.copy(pageUsedFootnotes = pageFootnotes)
                        val breakInfo = analyzeParagraphBreaks(child)
                        var estH = DocxFieldAndTextRenderer.estimateParagraphHeightPt(child, sectCtx.printableWidthPt / g.colsNum, pCtx)
                        if (g.colsNum > 1) estH /= g.colsNum.toFloat()

                        // keepNext: peek next element height to avoid orphaned heading at bottom of page
                        val pPr = findFirstChild(child, "w:pPr")
                        val keepNext = pPr?.let { findFirstChild(it, "w:keepNext") } != null
                        val nextPeekH = if (keepNext && idx + 1 < sectEls.size && sectEls[idx + 1].tagName == "w:p") {
                            DocxFieldAndTextRenderer.estimateParagraphHeightPt(sectEls[idx + 1], sectCtx.printableWidthPt, pCtx).coerceAtMost(44f)
                        } else 0f

                        if (breakInfo.breakBefore) {
                            flushSectionPageIfNonEmpty()
                        } else if (currentPage.isNotBlank() && currentHeightPt + estH + nextPeekH > maxPageHeightPt) {
                            flushSectionPageIfNonEmpty()
                        }

                        val curPStyle = pPr?.let { findFirstChild(it, "w:pStyle") }?.getAttribute("w:val")
                        val nextPStyle = sectEls.getOrNull(idx + 1)?.takeIf { it.tagName == "w:p" }?.let {
                            findFirstChild(it, "w:pPr")?.let { np -> findFirstChild(np, "w:pStyle") }?.getAttribute("w:val")
                        }
                        val sameStyleNext = curPStyle != null && curPStyle == nextPStyle

                        if (breakInfo.splitIndexInChildNodes >= 0) {
                            val preHtml = DocxFieldAndTextRenderer.renderParagraph(
                                child, pCtx, childEndExclusive = breakInfo.splitIndexInChildNodes, collapseContextualAfter = false
                            )
                            if (preHtml.isNotEmpty()) currentPage.append(preHtml)
                            flushSectionPageIfNonEmpty()
                            val postHtml = DocxFieldAndTextRenderer.renderParagraph(
                                child, pCtx.copy(suppressEditIds = true), childStartInclusive = breakInfo.splitIndexInChildNodes, collapseContextualAfter = sameStyleNext
                            )
                            if (postHtml.isNotEmpty()) {
                                currentPage.append(postHtml)
                                currentHeightPt += estH * 0.5f
                            }
                        } else {
                            val isPureBreakPara = (breakInfo.breakBefore || breakInfo.hasExplicitAfterBreak) &&
                                DocxFieldAndTextRenderer.collectParagraphText(child).isBlank() &&
                                findFirstDescendant(child, "w:drawing") == null &&
                                findFirstDescendant(child, "w:pict") == null &&
                                findFirstDescendant(child, "w:object") == null &&
                                findFirstDescendant(child, "m:oMath") == null &&
                                findFirstDescendant(child, "m:oMathPara") == null
                            if (!isPureBreakPara) {
                                currentPage.append(
                                    DocxFieldAndTextRenderer.renderParagraph(child, pCtx, collapseContextualAfter = sameStyleNext)
                                )
                                currentHeightPt += estH
                            }
                        }
                        if (breakInfo.hasExplicitAfterBreak) {
                            flushSectionPageIfNonEmpty()
                        }
                    }
                    "w:tbl" -> {
                        val tCtx = sectCtx.copy(pageUsedFootnotes = pageFootnotes)
                        DocxTableLayoutEngine.renderTablePaged(
                            tbl = child,
                            ctx = tCtx,
                            maxPageHeightPt = maxPageHeightPt,
                            currentHeightPt = { currentHeightPt },
                            addHeightPt = { h -> currentHeightPt += h },
                            appendHtml = { html -> currentPage.append(html) },
                            flushPage = { flushSectionPageIfNonEmpty() },
                            isCurrentPageEmpty = { currentPage.isBlank() },
                            nestedBlockRenderer = { cellEl, cellCtx, ov -> renderContainerChildren(cellEl, cellCtx, ov) }
                        )
                    }
                    else -> {
                        val local = DocxDomUtils.localName(child)
                        if (local == "oMathPara" || local == "oMath") {
                            val estH = 26f
                            if (currentPage.isNotBlank() && currentHeightPt + estH > maxPageHeightPt) {
                                flushSectionPageIfNonEmpty()
                            }
                            val mathHtml = DocxOmmlRenderer.renderOmmlElementHtml(child, sectCtx.editable) { innerRun ->
                                DocxFieldAndTextRenderer.renderStandaloneRun(innerRun, sectCtx)
                            }
                            if (mathHtml.isNotEmpty()) {
                                currentPage.append("<p style=\"margin:4pt 0 6pt 0;text-align:center;\">$mathHtml</p>")
                                currentHeightPt += estH
                            }
                        }
                    }
                }
            }

            if (g.colsNum > 1) currentPage.append("</div>")

            val nextRun = runs.getOrNull(runIdx + 1)
            val nextIsContinuous = nextRun != null && nextRun.geom.sectType == "continuous"
            if (nextIsContinuous) {
                continuousPageBuf = currentPage
                continuousHeightPt = currentHeightPt
                continuousGeom = g
                continuousFootnotes = pageFootnotes
                if (sectionPages.isNotEmpty()) {
                    // Emit already completed pages of this section before continuing on the partial page
                    val sectPageCnt = sectionPages.size
                    sectionPages.forEachIndexed { localIdx, (bodyHtml, fnIds) ->
                        renderedPages.add(
                            DocxRenderedPage(
                                htmlBody = bodyHtml,
                                geometry = g,
                                footnoteHtml = renderFootnoteBlock(fnIds, sectCtx, ::renderContainerChildren),
                                pageNumForField = (g.pgNumStart ?: 1) + localIdx,
                                sectionPagesCount = sectPageCnt
                            )
                        )
                    }
                }
            } else {
                if (currentPage.isNotBlank() || sectionPages.isEmpty()) {
                    sectionPages.add(currentPage.toString() to pageFootnotes.toList())
                }
                val sectPageCnt = sectionPages.size
                val startOffset = g.pgNumStart
                sectionPages.forEachIndexed { localIdx, (bodyHtml, fnIds) ->
                    val globalPg = renderedPages.size + 1
                    val fieldNum = if (startOffset != null) startOffset + localIdx else globalPg
                    renderedPages.add(
                        DocxRenderedPage(
                            htmlBody = bodyHtml,
                            geometry = g,
                            footnoteHtml = renderFootnoteBlock(fnIds, sectCtx, ::renderContainerChildren),
                            pageNumForField = fieldNum,
                            sectionPagesCount = sectPageCnt
                        )
                    )
                }
                continuousGeom = null
            }
        }

        // Append Endnotes onto last page if any endnote references appeared
        if (baseCtx.allUsedEndnotes.isNotEmpty() && renderedPages.isNotEmpty()) {
            val endnoteHtml = renderEndnotesBlock(baseCtx.allUsedEndnotes, baseCtx, ::renderContainerChildren)
            val lastIdx = renderedPages.lastIndex
            renderedPages[lastIdx] = renderedPages[lastIdx].copy(
                htmlBody = renderedPages[lastIdx].htmlBody + endnoteHtml
            )
        }

        val totalPages = renderedPages.size.coerceAtLeast(1)
        return renderedPages.mapIndexed { idx, p ->
            val hdrFtrCtx = baseCtx.copy(
                pageWidthPt = p.geometry.pageWidthPt,
                pageHeightPt = p.geometry.pageHeightPt,
                marginTopPt = p.geometry.marginTopPt,
                marginRightPt = p.geometry.marginRightPt,
                marginBottomPt = p.geometry.marginBottomPt,
                marginLeftPt = p.geometry.marginLeftPt,
                headerDistPt = p.geometry.headerDistPt,
                footerDistPt = p.geometry.footerDistPt,
                gutterPt = p.geometry.gutterPt,
                suppressEditIds = true,
                editable = false,
                inHeaderOrFooter = true,
                pageNumberOneBased = p.pageNumForField,
                totalPagesForField = totalPages,
                sectionPagesForField = p.sectionPagesCount,
                txbxRenderer = txbxRendererFn
            )
            val (hdr, ftr) = if (!fitLandscape) {
                headerFooterResolver(p.geometry, idx + 1, p.pageNumForField, totalPages, hdrFtrCtx)
            } else "" to ""
            p.copy(headerHtml = hdr, footerHtml = ftr)
        }
    }

    private fun renderFootnoteBlock(
        ids: List<String>,
        ctx: DocxRenderContext,
        containerRenderer: (Element, DocxRenderContext, DocxStyleOverride?) -> String
    ): String {
        if (ids.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("<div class=\"docx-footnotes\"><hr style=\"border:none;border-top:0.8px solid #888;width:32%;margin:0 0 4pt 0;\"/>")
        val fnCtx = ctx.copy(suppressEditIds = true, editable = false)
        ids.forEachIndexed { idx, fnId ->
            val fnEl = ctx.footnotesMap[fnId] ?: return@forEachIndexed
            val inner = containerRenderer(fnEl, fnCtx, DocxStyleOverride(fontSizePt = 9f))
            sb.append("<div style=\"font-size:9pt;display:flex;gap:4pt;\"><span style=\"font-weight:600;\">${idx + 1}.</span><div>$inner</div></div>")
        }
        sb.append("</div>")
        return sb.toString()
    }

    private fun renderEndnotesBlock(
        ids: List<String>,
        ctx: DocxRenderContext,
        containerRenderer: (Element, DocxRenderContext, DocxStyleOverride?) -> String
    ): String {
        if (ids.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("<div style=\"margin-top:14pt;border-top:1px solid #999;padding-top:6pt;\">")
        val enCtx = ctx.copy(suppressEditIds = true, editable = false)
        ids.forEachIndexed { idx, enId ->
            val enEl = ctx.endnotesMap[enId] ?: return@forEachIndexed
            val inner = containerRenderer(enEl, enCtx, DocxStyleOverride(fontSizePt = 9.5f))
            sb.append("<div style=\"font-size:9.5pt;display:flex;gap:4pt;\"><span>[${idx + 1}]</span><div>$inner</div></div>")
        }
        sb.append("</div>")
        return sb.toString()
    }

    fun analyzeParagraphBreaks(p: Element): ParagraphBreakInfo {
        val pPr = findFirstChild(p, "w:pPr")
        val hasBreakBeforeProp = pPr != null && findFirstChild(pPr, "w:pageBreakBefore") != null
        val sectPrAfter = pPr?.let { findFirstChild(it, "w:sectPr") }
        val isNonContinuousSectAfter = sectPrAfter != null &&
            !findFirstChild(sectPrAfter, "w:type")?.getAttribute("w:val").equals("continuous", ignoreCase = true)

        var seenVisibleBefore = false
        var seenBreak = false
        var breakBefore = hasBreakBeforeProp
        var breakAtChildIdx = -1
        var seenVisibleAfterBreak = false

        val children = p.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            if (child.tagName == "w:pPr") continue
            val hasBrk = elementContainsPageBreak(child)
            val hasVis = elementHasVisibleContent(child)
            if (hasBrk) {
                if (!seenVisibleBefore && !seenBreak) {
                    if (child.tagName == "w:r") {
                        var visBeforeInRun = false
                        var brkSeenInRun = false
                        var visAfterInRun = false
                        val rKids = child.childNodes
                        for (k in 0 until rKids.length) {
                            val rk = rKids.item(k) as? Element ?: continue
                            if (rk.tagName == "w:rPr") continue
                            val rkBrk = elementContainsPageBreak(rk)
                            val rkVis = rk.tagName in setOf("w:t", "w:delText", "w:drawing", "w:pict", "w:object", "w:sym") &&
                                (rk.tagName !in setOf("w:t", "w:delText") || !rk.textContent.isNullOrEmpty())
                            if (rkBrk) {
                                brkSeenInRun = true
                            } else if (rkVis) {
                                if (!brkSeenInRun) visBeforeInRun = true else visAfterInRun = true
                            }
                        }
                        if (!visBeforeInRun) {
                            breakBefore = true
                        } else {
                            seenBreak = true
                            breakAtChildIdx = i
                            if (visAfterInRun) seenVisibleAfterBreak = true
                        }
                    } else {
                        breakBefore = true
                    }
                } else if (!seenBreak) {
                    seenBreak = true
                    breakAtChildIdx = i
                }
            } else if (hasVis) {
                if (seenBreak) seenVisibleAfterBreak = true else seenVisibleBefore = true
            }
        }

        val splitMid = if (seenBreak && seenVisibleBefore && seenVisibleAfterBreak && breakAtChildIdx >= 0) {
            breakAtChildIdx
        } else -1
        val afterBreak = isNonContinuousSectAfter || (seenBreak && !breakBefore && splitMid < 0)
        return ParagraphBreakInfo(
            breakBefore = breakBefore,
            hasExplicitAfterBreak = afterBreak,
            splitIndexInChildNodes = splitMid
        )
    }

    private fun elementContainsPageBreak(el: Element): Boolean {
        if (el.tagName == "w:lastRenderedPageBreak") return true
        if (el.tagName == "w:br" && el.getAttribute("w:type").equals("page", ignoreCase = true)) return true
        val children = el.childNodes
        for (i in 0 until children.length) {
            val c = children.item(i) as? Element ?: continue
            if (elementContainsPageBreak(c)) return true
        }
        return false
    }

    private fun elementHasVisibleContent(el: Element): Boolean {
        val children = el.childNodes
        for (i in 0 until children.length) {
            val c = children.item(i) as? Element ?: continue
            when (c.tagName) {
                "w:t", "w:delText" -> if (!c.textContent.isNullOrEmpty()) return true
                "w:drawing", "w:pict", "w:object", "m:oMath", "m:oMathPara", "w:sym" -> return true
                else -> if (c.tagName != "w:pPr" && c.tagName != "w:rPr" && elementHasVisibleContent(c)) return true
            }
        }
        return false
    }

    private fun bodyHasBreakMarkers(body: Element): Boolean {
        if (body.getElementsByTagName("w:lastRenderedPageBreak").length > 0) return true
        if (body.getElementsByTagName("w:pageBreakBefore").length > 0) return true
        val brs = body.getElementsByTagName("w:br")
        for (i in 0 until brs.length) {
            val br = brs.item(i) as? Element ?: continue
            if (br.getAttribute("w:type").equals("page", ignoreCase = true)) return true
        }
        val sects = body.getElementsByTagName("w:sectPr")
        for (i in 0 until sects.length) {
            val sp = sects.item(i) as? Element ?: continue
            if (sp.parentNode?.nodeName == "w:pPr") {
                val t = findFirstChild(sp, "w:type")?.getAttribute("w:val")
                if (!t.equals("continuous", ignoreCase = true)) return true
            }
        }
        return false
    }

    fun buildPagedHtmlDocument(
        pages: List<DocxRenderedPage>,
        defaultFontPt: Float,
        defaultColorHex: String,
        defaultFontFamilyCss: String,
        bundledAndEmbeddedFontCss: String,
        fitLandscape: Boolean,
        editable: Boolean,
        editorScriptProvider: (Float, String) -> String
    ): String {
        val firstGeom = pages.firstOrNull()?.geometry ?: DocxSectionGeometry()
        val pageWidthPx = (firstGeom.pageWidthPt * 96f / 72f).roundToInt().coerceAtLeast(480)
        val viewportWidthPx = pageWidthPx + 24
        val viewportMeta = if (fitLandscape) {
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, minimum-scale=0.5, maximum-scale=5.0, user-scalable=yes\"/>"
        } else {
            "<meta name=\"viewport\" content=\"width=$viewportWidthPx, minimum-scale=0.2, maximum-scale=5.0, user-scalable=yes\"/>"
        }

        return buildString {
            append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\">")
            append(viewportMeta)
            append("<style>")
            append(bundledAndEmbeddedFontCss)
            append("*{box-sizing:border-box;}")
            append("html,body{margin:0;padding:0;background:transparent;font-family:$defaultFontFamilyCss;-webkit-text-size-adjust:100%;}")
            append(".page-wrap{padding:14px 12px 24px 12px;display:flex;flex-direction:column;align-items:center;gap:16px;}")
            append(".docx-page{position:relative;background:#FFFFFF;color:#1F1A17;border:1px solid #BDBDBD;border-radius:2px;box-shadow:0 6px 24px rgba(0,0,0,0.24);overflow-wrap:break-word;}")
            append(".crop-mark{position:absolute;width:18.0pt;height:18.0pt;pointer-events:none;}")
            append(".docx-header{position:absolute;pointer-events:none;font-size:9.5pt;color:#444;}")
            append(".docx-footer{position:absolute;pointer-events:none;font-size:9.5pt;color:#444;}")
            append(".docx-footnotes{margin-top:10pt;padding-top:4pt;font-size:9pt;color:#333;}")
            append("p{margin:0 0 4pt 0;line-height:1.25;font-size:${defaultFontPt}pt;color:$defaultColorHex;}")
            append("table{border-collapse:collapse;width:100%;table-layout:fixed;margin:0;clear:both;}")
            append("td{vertical-align:top;overflow-wrap:break-word;word-break:normal;}")
            append("td p:last-child{margin-bottom:0;}")
            append(".li-row{display:flex;align-items:flex-start;margin:0 0 2.5pt 0;line-height:1.25;}")
            append(".li-marker{flex:0 0 auto;min-width:14pt;display:inline-block;user-select:none;}")
            append(".li-body{flex:1 1 auto;min-width:0;}")
            append("a{color:#1B5E9E;text-decoration:underline;}")
            append("img{max-width:100%;height:auto;vertical-align:middle;}")
            append(DocxOmmlRenderer.buildCss())
            append("sup,sub{font-size:0.74em;line-height:0;}")
            if (editable) {
                append("[data-p-id]{cursor:text;min-height:1.2em;outline:none;transition:background-color 120ms ease;}")
                append("[data-p-id]:focus{box-shadow:inset 2.5px 0 0 #C4501B;background-color:rgba(196,80,27,0.03);border-radius:2px;}")
            }
            append("</style></head><body><div class=\"page-wrap\">")

            val effectivePages = pages.ifEmpty { listOf(DocxRenderedPage("", firstGeom)) }
            for ((idx, pg) in effectivePages.withIndex()) {
                val g = pg.geometry
                val pwPx = (g.pageWidthPt * 96f / 72f).roundToInt().coerceAtLeast(480)
                val phPx = (g.pageHeightPt * 96f / 72f).roundToInt().coerceAtLeast(640)
                val sizeCss = if (fitLandscape) {
                    "width:100%;max-width:100%;min-height:auto;padding:16pt 14pt;"
                } else {
                    "width:${pwPx}px;min-height:${phPx}px;padding:${g.marginTopPt}pt ${g.marginRightPt}pt ${g.marginBottomPt}pt ${(g.marginLeftPt + g.gutterPt)}pt;"
                }
                append("<div class=\"docx-page\" data-page-index=\"$idx\" style=\"$sizeCss\">")

                val showCrop = !fitLandscape &&
                    g.marginTopPt >= 14f && g.marginRightPt >= 14f && g.marginBottomPt >= 14f && g.marginLeftPt >= 14f
                if (showCrop) {
                    val armPt = 18f
                    val tlTop = (g.marginTopPt - armPt).coerceAtLeast(4f)
                    val tlLeft = (g.marginLeftPt + g.gutterPt - armPt).coerceAtLeast(4f)
                    val trRight = (g.marginRightPt - armPt).coerceAtLeast(4f)
                    val blBottom = (g.marginBottomPt - armPt).coerceAtLeast(4f)
                    append("<div class=\"crop-mark crop-tl\" style=\"top:${tlTop}pt;left:${tlLeft}pt;border-right:1.2px solid #C8C8C8;border-bottom:1.2px solid #C8C8C8;\"></div>")
                    append("<div class=\"crop-mark crop-tr\" style=\"top:${tlTop}pt;right:${trRight}pt;border-left:1.2px solid #C8C8C8;border-bottom:1.2px solid #C8C8C8;\"></div>")
                    append("<div class=\"crop-mark crop-bl\" style=\"bottom:${blBottom}pt;left:${tlLeft}pt;border-right:1.2px solid #C8C8C8;border-top:1.2px solid #C8C8C8;\"></div>")
                    append("<div class=\"crop-mark crop-br\" style=\"bottom:${blBottom}pt;right:${trRight}pt;border-left:1.2px solid #C8C8C8;border-top:1.2px solid #C8C8C8;\"></div>")
                }

                if (!fitLandscape && pg.headerHtml.isNotBlank()) {
                    val hTop = g.headerDistPt.coerceIn(6f, (g.marginTopPt - 8f).coerceAtLeast(6f))
                    append("<div class=\"docx-header\" style=\"top:${hTop}pt;left:${g.marginLeftPt + g.gutterPt}pt;right:${g.marginRightPt}pt;\">${pg.headerHtml}</div>")
                }
                append(pg.htmlBody)
                if (pg.footnoteHtml.isNotBlank()) {
                    append(pg.footnoteHtml)
                }
                if (!fitLandscape && pg.footerHtml.isNotBlank()) {
                    val fBot = g.footerDistPt.coerceIn(6f, (g.marginBottomPt - 8f).coerceAtLeast(6f))
                    append("<div class=\"docx-footer\" style=\"bottom:${fBot}pt;left:${g.marginLeftPt + g.gutterPt}pt;right:${g.marginRightPt}pt;\">${pg.footerHtml}</div>")
                }
                append("</div>")
            }

            append("</div>")
            if (editable) {
                append(editorScriptProvider(defaultFontPt, defaultColorHex))
            }
            append("</body></html>")
        }
    }
}
