package com.example.service.docx

import com.example.service.MetafileRenderer
import com.example.service.OoxmlBodyIndex
import com.example.service.docx.DocxDomUtils.attrBool
import com.example.service.docx.DocxDomUtils.escapeHtml
import com.example.service.docx.DocxDomUtils.findDirectChildren
import com.example.service.docx.DocxDomUtils.findFirstChild
import com.example.service.docx.DocxDomUtils.findFirstDescendant
import com.example.service.docx.DocxDomUtils.highlightNameToHex
import com.example.service.docx.DocxDomUtils.mapAlignment
import com.example.service.docx.DocxThemeAndStyleResolver.borderToCss
import com.example.service.docx.DocxThemeAndStyleResolver.formatListOrdinal
import com.example.service.docx.DocxThemeAndStyleResolver.resolveColorElement
import com.example.service.docx.DocxThemeAndStyleResolver.resolveFontName
import com.example.service.docx.DocxThemeAndStyleResolver.resolveShadingFill
import com.example.service.docx.DocxThemeAndStyleResolver.wordFontToCssStack
import org.w3c.dom.Element
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class DocxStyleOverride(
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val colorHex: String? = null,
    val fontSizePt: Float? = null,
    val align: String? = null
)

internal data class DocxRenderContext(
    val entries: Map<String, ByteArray> = emptyMap(),
    val relsMap: Map<String, DocxRelInfo> = emptyMap(),
    val theme: DocxTheme = DocxTheme(),
    val stylesMap: Map<String, DocxStyleDef> = emptyMap(),
    val tableStylesMap: Map<String, DocxTableStyleDef> = emptyMap(),
    val defaultParagraphStyleId: String? = null,
    val defaultTableStyleId: String? = null,
    val numberingMap: DocxNumberingDef = DocxNumberingDef(),
    val mediaPipeline: DocxMetafileAndMediaPipeline? = null,
    val listCounters: MutableMap<String, Int> = mutableMapOf(),
    val nodeIndex: OoxmlBodyIndex? = null,
    val editable: Boolean = false,
    val showTrackedChanges: Boolean = false,
    val pageWidthPt: Float = 595.3f,
    val pageHeightPt: Float = 841.9f,
    val marginTopPt: Float = 54f,
    val marginRightPt: Float = 54f,
    val marginBottomPt: Float = 54f,
    val marginLeftPt: Float = 54f,
    val headerDistPt: Float = 24f,
    val footerDistPt: Float = 24f,
    val gutterPt: Float = 0f,
    val suppressEditIds: Boolean = false,
    val pageNumberOneBased: Int = 1,
    val totalPagesForField: Int = 1,
    val sectionPagesForField: Int = 1,
    val inHeaderOrFooter: Boolean = false,
    val docTitle: String = "",
    val docAuthor: String = "",
    val docFileName: String = "",
    val footnotesMap: Map<String, Element> = emptyMap(),
    val endnotesMap: Map<String, Element> = emptyMap(),
    val pageUsedFootnotes: MutableList<String> = mutableListOf(),
    val allUsedEndnotes: MutableList<String> = mutableListOf(),
    val txbxRenderer: ((Element, DocxRenderContext) -> String)? = null
) {
    private val docDef = stylesMap["__docDefault__"]
    val defaultFontPt: Float = docDef?.fontSizePt ?: 11f
    val defaultColorHex: String = docDef?.colorHex ?: "#1F1A17"
    val defaultFontCss: String = docDef?.fontFamilyCss
        ?: "'Carlito',Calibri,'Arimo','Plus Jakarta Sans','Segoe UI',Roboto,sans-serif"
    val printableWidthPt: Float = (pageWidthPt - marginLeftPt - marginRightPt - gutterPt).coerceAtLeast(180f)
    val printableHeightPt: Float = (pageHeightPt - marginTopPt - marginBottomPt).coerceAtLeast(220f)

    fun toAnchorContext(): DocxAnchorContext = DocxAnchorContext(
        relsMap = relsMap,
        mediaPipeline = mediaPipeline,
        entries = entries,
        theme = theme,
        pageWidthPt = pageWidthPt,
        pageHeightPt = pageHeightPt,
        printableWidthPt = printableWidthPt,
        marginLeftPt = marginLeftPt,
        marginRightPt = marginRightPt,
        marginTopPt = marginTopPt,
        inHeaderOrFooter = inHeaderOrFooter
    )

    fun resolveStyle(styleId: String?): DocxStyleDef {
        val effId = styleId?.takeIf { it.isNotBlank() } ?: defaultParagraphStyleId
        val docDefault = stylesMap["__docDefault__"] ?: DocxStyleDef()
        if (effId.isNullOrBlank()) return docDefault

        val chain = mutableListOf<DocxStyleDef>()
        var curId: String? = effId
        val seen = mutableSetOf<String>()
        while (curId != null && curId.isNotBlank() && seen.add(curId)) {
            val st = stylesMap[curId] ?: break
            chain.add(st)
            curId = st.basedOn
        }
        chain.add(docDefault)

        var merged = DocxStyleDef()
        for (s in chain.asReversed()) {
            merged = DocxStyleDef(
                fontSizePt = s.fontSizePt ?: merged.fontSizePt,
                colorHex = s.colorHex ?: merged.colorHex,
                fontFamilyCss = s.fontFamilyCss ?: merged.fontFamilyCss,
                rawFontName = s.rawFontName ?: merged.rawFontName,
                bold = s.bold ?: merged.bold,
                italic = s.italic ?: merged.italic,
                underline = s.underline ?: merged.underline,
                underlineStyle = s.underlineStyle ?: merged.underlineStyle,
                underlineColor = s.underlineColor ?: merged.underlineColor,
                strike = s.strike ?: merged.strike,
                dstrike = s.dstrike ?: merged.dstrike,
                caps = s.caps ?: merged.caps,
                smallCaps = s.smallCaps ?: merged.smallCaps,
                charSpacingPt = s.charSpacingPt ?: merged.charSpacingPt,
                align = s.align ?: merged.align,
                spaceBeforePt = s.spaceBeforePt ?: merged.spaceBeforePt,
                spaceAfterPt = s.spaceAfterPt ?: merged.spaceAfterPt,
                lineSpacingPt = s.lineSpacingPt ?: merged.lineSpacingPt,
                lineSpacingMult = s.lineSpacingMult ?: merged.lineSpacingMult,
                contextualSpacing = s.contextualSpacing ?: merged.contextualSpacing,
                indLeftPt = s.indLeftPt ?: merged.indLeftPt,
                indRightPt = s.indRightPt ?: merged.indRightPt,
                indFirstLinePt = s.indFirstLinePt ?: merged.indFirstLinePt,
                indHangingPt = s.indHangingPt ?: merged.indHangingPt,
                keepNext = s.keepNext ?: merged.keepNext,
                keepLines = s.keepLines ?: merged.keepLines,
                bottomBorderCss = s.bottomBorderCss ?: merged.bottomBorderCss,
                topBorderCss = s.topBorderCss ?: merged.topBorderCss,
                leftBorderCss = s.leftBorderCss ?: merged.leftBorderCss,
                rightBorderCss = s.rightBorderCss ?: merged.rightBorderCss,
                bgHex = s.bgHex ?: merged.bgHex,
                numId = s.numId ?: merged.numId,
                ilvl = s.ilvl ?: merged.ilvl
            )
        }
        return merged
    }

    fun resolveTableStyle(styleId: String?): DocxTableStyleDef {
        val effId = styleId?.takeIf { it.isNotBlank() } ?: defaultTableStyleId
        if (effId.isNullOrBlank()) return DocxTableStyleDef()
        val chain = mutableListOf<DocxTableStyleDef>()
        var curId: String? = effId
        val seen = mutableSetOf<String>()
        while (curId != null && curId.isNotBlank() && seen.add(curId)) {
            val st = tableStylesMap[curId] ?: break
            chain.add(st)
            curId = st.basedOn
        }
        var merged = DocxTableStyleDef()
        for (s in chain.asReversed()) {
            val combinedCond = LinkedHashMap(merged.condFormats)
            for ((k, v) in s.condFormats) {
                val prev = combinedCond[k]
                combinedCond[k] = if (prev != null) v.mergeOver(prev) else v
            }
            merged = DocxTableStyleDef(
                borders = s.borders.mergeOver(merged.borders),
                cellMarTopPt = s.cellMarTopPt ?: merged.cellMarTopPt,
                cellMarRightPt = s.cellMarRightPt ?: merged.cellMarRightPt,
                cellMarBottomPt = s.cellMarBottomPt ?: merged.cellMarBottomPt,
                cellMarLeftPt = s.cellMarLeftPt ?: merged.cellMarLeftPt,
                tblBgHex = s.tblBgHex ?: merged.tblBgHex,
                tcBgHex = s.tcBgHex ?: merged.tcBgHex,
                condFormats = combinedCond
            )
        }
        val lowerId = effId.lowercase(Locale.US)
        if (!merged.borders.hasAnyVisibleBorder() && ("grid" in lowerId || "table" in lowerId)) {
            val defGrid = "1.0px solid #333333"
            merged = merged.copy(
                borders = DocxTableBorderSet(
                    top = merged.borders.top ?: defGrid,
                    bottom = merged.borders.bottom ?: defGrid,
                    left = merged.borders.left ?: defGrid,
                    right = merged.borders.right ?: defGrid,
                    insideH = merged.borders.insideH ?: defGrid,
                    insideV = merged.borders.insideV ?: defGrid
                )
            )
        }
        return merged
    }
}

internal object DocxFieldAndTextRenderer {

    private data class FieldFrame(
        val instr: StringBuilder = StringBuilder(),
        var inResultPhase: Boolean = false,
        var suppressCachedResult: Boolean = false,
        var hyperlinkUrl: String? = null,
        var hyperlinkOpened: Boolean = false,
        var firstRunStyleCss: String = ""
    )

    private data class TabStopSpec(
        val valType: String,
        val posPt: Float,
        val leader: String?
    )

    fun renderParagraph(
        p: Element,
        ctx: DocxRenderContext,
        childStartInclusive: Int = 0,
        childEndExclusive: Int = Int.MAX_VALUE,
        cellOverride: DocxStyleOverride? = null,
        collapseContextualAfter: Boolean = false
    ): String {
        val pPr = findFirstChild(p, "w:pPr")
        val pStyleId = pPr?.let { findFirstChild(it, "w:pStyle") }?.getAttribute("w:val")
        val styleDef = ctx.resolveStyle(pStyleId)

        // Paragraph-level run defaults (`w:pPr/w:rPr`) layered onto paragraph style
        val pRPr = pPr?.let { findFirstChild(it, "w:rPr") }
        val baseStyle = mergeRunPrOverStyle(pRPr, styleDef, cellOverride, ctx)

        val align = pPr?.let { findFirstChild(it, "w:jc") }?.getAttribute("w:val")?.let(::mapAlignment)
            ?: cellOverride?.align
            ?: baseStyle.align
            ?: "left"

        val spacing = pPr?.let { findFirstChild(it, "w:spacing") }
        val spaceBefore = spacing?.getAttribute("w:before")?.toFloatOrNull()?.div(20f) ?: baseStyle.spaceBeforePt ?: 0f
        var spaceAfter = spacing?.getAttribute("w:after")?.toFloatOrNull()?.div(20f) ?: baseStyle.spaceAfterPt ?: 3.5f
        val isContextual = pPr?.let { findFirstChild(it, "w:contextualSpacing") }?.let { attrBool(it) ?: true }
            ?: (baseStyle.contextualSpacing == true)
        if (collapseContextualAfter && isContextual) {
            spaceAfter = 0f
        }

        val lineSpacingCss = computeLineSpacingCss(spacing, baseStyle)

        val ind = pPr?.let { findFirstChild(it, "w:ind") }
        val leftInd = (ind?.getAttribute("w:left") ?: ind?.getAttribute("w:start"))?.toFloatOrNull()?.div(20f)
            ?: baseStyle.indLeftPt ?: 0f
        val rightInd = (ind?.getAttribute("w:right") ?: ind?.getAttribute("w:end"))?.toFloatOrNull()?.div(20f)
            ?: baseStyle.indRightPt ?: 0f
        val firstLineInd = ind?.getAttribute("w:firstLine")?.toFloatOrNull()?.div(20f) ?: baseStyle.indFirstLinePt
        val hangingInd = ind?.getAttribute("w:hanging")?.toFloatOrNull()?.div(20f) ?: baseStyle.indHangingPt

        val pShd = resolveShadingFill(pPr?.let { findFirstChild(it, "w:shd") }, ctx.theme) ?: baseStyle.bgHex
        val pBdr = pPr?.let { findFirstChild(it, "w:pBdr") }
        val bottomB = pBdr?.let { findFirstChild(it, "w:bottom") }?.let { borderToCss(it, ctx.theme) } ?: baseStyle.bottomBorderCss
        val topB = pBdr?.let { findFirstChild(it, "w:top") }?.let { borderToCss(it, ctx.theme) } ?: baseStyle.topBorderCss
        val leftB = (pBdr?.let { findFirstChild(it, "w:left") ?: findFirstChild(it, "w:start") })
            ?.let { borderToCss(it, ctx.theme) } ?: baseStyle.leftBorderCss
        val rightB = (pBdr?.let { findFirstChild(it, "w:right") ?: findFirstChild(it, "w:end") })
            ?.let { borderToCss(it, ctx.theme) } ?: baseStyle.rightBorderCss

        val numPr = pPr?.let { findFirstChild(it, "w:numPr") }
        val numId = numPr?.let { findFirstChild(it, "w:numId") }?.getAttribute("w:val")?.takeIf { it.isNotBlank() }
            ?: baseStyle.numId
        val ilvl = numPr?.let { findFirstChild(it, "w:ilvl") }?.getAttribute("w:val")?.toIntOrNull()
            ?: baseStyle.ilvl ?: 0

        val tabStops = parseTabStops(pPr?.let { findFirstChild(it, "w:tabs") })
        val runsHtml = renderParagraphContentWithFields(p, baseStyle, ctx, childStartInclusive, childEndExclusive, tabStops)

        val textIndentPt = when {
            hangingInd != null && hangingInd > 0f && (numId.isNullOrBlank() || numId == "0") -> -hangingInd
            firstLineInd != null && firstLineInd > 0f && (numId.isNullOrBlank() || numId == "0") -> firstLineInd
            else -> null
        }

        val effectiveLeftInd = if (hangingInd != null && hangingInd > 0f && (numId.isNullOrBlank() || numId == "0")) {
            leftInd + hangingInd
        } else {
            leftInd
        }

        val pStyleCss = buildString {
            append("position:relative;")
            append("text-align:$align;")
            append("margin:${"%.2f".format(Locale.US, spaceBefore)}pt ${"%.2f".format(Locale.US, rightInd)}pt ${"%.2f".format(Locale.US, spaceAfter)}pt ${"%.2f".format(Locale.US, effectiveLeftInd)}pt;")
            append("line-height:$lineSpacingCss;")
            if (textIndentPt != null) append("text-indent:${"%.2f".format(Locale.US, textIndentPt)}pt;")
            if (pShd != null) append("background-color:$pShd;padding:2pt 4pt;")
            if (bottomB != null && bottomB != "none") append("border-bottom:$bottomB;padding-bottom:2pt;")
            if (topB != null && topB != "none") append("border-top:$topB;padding-top:2pt;")
            if (leftB != null && leftB != "none") append("border-left:$leftB;padding-left:6pt;")
            if (rightB != null && rightB != "none") append("border-right:$rightB;padding-right:6pt;")
        }

        val pId = if (ctx.suppressEditIds) null else ctx.nodeIndex?.paragraphIds?.get(p)
        val idAttr = pId?.let { " data-p-id=\"$it\"" }.orEmpty()
        val editAttr = if (ctx.editable && pId != null) " contenteditable=\"true\" spellcheck=\"true\"" else ""

        if (!numId.isNullOrBlank() && numId != "0" && (runsHtml.isNotBlank() || (ctx.editable && pId != null))) {
            val isBullet = ctx.numberingMap.isBullet(numId, ilvl)
            val lvlDef = ctx.numberingMap.getLvlDef(numId, ilvl)
            val marker = if (isBullet) {
                lvlDef.lvlText.ifBlank { "•" }
            } else {
                advanceAndFormatListMarker(numId, ilvl, lvlDef, ctx)
            }
            val markerCss = buildString {
                if (lvlDef.bold == true) append("font-weight:700;")
                lvlDef.colorHex?.let { append("color:$it;") }
                lvlDef.fontFamily?.let { wordFontToCssStack(it)?.let { stack -> append("font-family:$stack;") } }
            }
            val listKind = if (isBullet) "bullet" else "number"
            val listMarginLeft = (leftInd.takeIf { it > 0f } ?: lvlDef.indLeftPt ?: (14f + ilvl * 14f)).coerceAtLeast(2f)
            val listContent = if (runsHtml.isEmpty() && ctx.editable && pId != null) "<br/>" else runsHtml
            return "<div class=\"li-row\" style=\"position:relative;margin:${"%.2f".format(Locale.US, spaceBefore)}pt 0 ${"%.2f".format(Locale.US, spaceAfter)}pt ${"%.2f".format(Locale.US, listMarginLeft)}pt;text-align:$align;line-height:$lineSpacingCss;" +
                (if (bottomB != null && bottomB != "none") "border-bottom:$bottomB;padding-bottom:2pt;" else "") +
                "\"><span class=\"li-marker\" contenteditable=\"false\" style=\"$markerCss\">${escapeHtml(marker)}</span>" +
                "<div class=\"li-body\"$idAttr$editAttr data-align=\"$align\" data-list-kind=\"$listKind\" data-indent-pt=\"$leftInd\">$listContent</div></div>"
        }

        val bodyContent = if (runsHtml.isEmpty()) {
            when {
                ctx.editable && pId != null -> "<br/>"
                (bottomB != null && bottomB != "none") || (topB != null && topB != "none") -> ""
                else -> "&nbsp;"
            }
        } else {
            runsHtml
        }
        return "<p$idAttr$editAttr data-align=\"$align\" data-list-kind=\"none\" data-indent-pt=\"$leftInd\" style=\"$pStyleCss\">$bodyContent</p>"
    }

    private fun advanceAndFormatListMarker(
        numId: String,
        ilvl: Int,
        lvlDef: DocxLvlDef,
        ctx: DocxRenderContext
    ): String {
        val key = "${numId}_$ilvl"
        val overrideStart = ctx.numberingMap.levelOverrides[numId]?.get(ilvl)
        val initial = overrideStart ?: lvlDef.start
        val current = ctx.listCounters[key]
        val next = if (current == null) initial else current + 1
        ctx.listCounters[key] = next
        // Reset deeper sub-levels when advancing an outer level
        for (sub in (ilvl + 1)..8) {
            ctx.listCounters.remove("${numId}_$sub")
        }

        var tmpl = lvlDef.lvlText.ifBlank { "%${ilvl + 1}." }
        for (lvlIdx in 0..8) {
            val placeholder = "%${lvlIdx + 1}"
            if (tmpl.contains(placeholder)) {
                val defForLvl = ctx.numberingMap.getLvlDef(numId, lvlIdx)
                val valForLvl = ctx.listCounters["${numId}_$lvlIdx"]
                    ?: ctx.numberingMap.levelOverrides[numId]?.get(lvlIdx)
                    ?: defForLvl.start
                tmpl = tmpl.replace(placeholder, formatListOrdinal(valForLvl, defForLvl.numFmt))
            }
        }
        return tmpl
    }

    private fun renderParagraphContentWithFields(
        p: Element,
        baseStyle: DocxStyleDef,
        ctx: DocxRenderContext,
        childStartInclusive: Int,
        childEndExclusive: Int,
        tabStops: List<TabStopSpec>
    ): String {
        val fieldStack = ArrayList<FieldFrame>()
        val sb = StringBuilder()

        fun processChild(child: Element) {
            val childLocal = DocxDomUtils.localName(child)
            when {
                child.tagName == "w:r" -> sb.append(renderRunWithFields(child, baseStyle, ctx, fieldStack, tabStops))
                childLocal == "oMath" || childLocal == "oMathPara" -> {
                    val top = fieldStack.lastOrNull()
                    if (top == null || !top.suppressCachedResult) {
                        sb.append(
                            DocxOmmlRenderer.renderOmmlElementHtml(child, ctx.editable) { innerRun ->
                                renderRunWithFields(innerRun, baseStyle, ctx, fieldStack, tabStops)
                            }
                        )
                    }
                }
                child.tagName == "w:fldSimple" -> {
                    val instr = child.getAttribute("w:instr")
                    val resolved = evaluateFieldExpression(instr, ctx)
                    val eqHtml = if (resolved == null) DocxEqFieldParser.parseEqFieldToHtml(instr) else null
                    val firstRun = findFirstChild(child, "w:r")
                    val rCss = firstRun?.let { computeRunCss(it, baseStyle, ctx) } ?: ""
                    when {
                        resolved != null -> {
                            if (rCss.isNotEmpty()) sb.append("<span style=\"$rCss\">${escapeHtml(resolved)}</span>")
                            else sb.append(escapeHtml(resolved))
                        }
                        eqHtml != null -> {
                            if (rCss.isNotEmpty()) sb.append("<span style=\"$rCss\">$eqHtml</span>")
                            else sb.append(eqHtml)
                        }
                        else -> {
                            for (j in 0 until child.childNodes.length) {
                                val sub = child.childNodes.item(j) as? Element ?: continue
                                processChild(sub)
                            }
                        }
                    }
                }
                child.tagName == "w:hyperlink" -> {
                    val rId = child.getAttribute("r:id")
                    val anchorName = child.getAttribute("w:anchor").takeIf { it.isNotBlank() }
                    val rel = ctx.relsMap[rId]
                    val inner = buildString {
                        val kids = child.childNodes
                        for (j in 0 until kids.length) {
                            val sub = kids.item(j) as? Element ?: continue
                            val subLocal = DocxDomUtils.localName(sub)
                            if (sub.tagName == "w:r") {
                                append(renderRunWithFields(sub, baseStyle, ctx, fieldStack, tabStops))
                            } else if (subLocal == "oMath" || subLocal == "oMathPara") {
                                append(
                                    DocxOmmlRenderer.renderOmmlElementHtml(sub, ctx.editable) { r ->
                                        renderRunWithFields(r, baseStyle, ctx, fieldStack, tabStops)
                                    }
                                )
                            }
                        }
                    }
                    when {
                        rel != null && rel.isExternal && inner.isNotEmpty() ->
                            sb.append("<a href=\"${escapeHtml(rel.target)}\">$inner</a>")
                        anchorName != null && inner.isNotEmpty() ->
                            sb.append("<a href=\"#${escapeHtml(anchorName)}\">$inner</a>")
                        else -> sb.append(inner)
                    }
                }
                child.tagName == "w:ins" -> {
                    for (j in 0 until child.childNodes.length) {
                        val sub = child.childNodes.item(j) as? Element ?: continue
                        if (ctx.showTrackedChanges) {
                            val beforeLen = sb.length
                            processChild(sub)
                            if (sb.length > beforeLen) {
                                val added = sb.substring(beforeLen)
                                sb.setLength(beforeLen)
                                sb.append("<ins style=\"color:#15803D;text-decoration:underline;\">$added</ins>")
                            }
                        } else {
                            processChild(sub)
                        }
                    }
                }
                child.tagName == "w:del" -> {
                    if (ctx.showTrackedChanges) {
                        for (j in 0 until child.childNodes.length) {
                            val sub = child.childNodes.item(j) as? Element ?: continue
                            val beforeLen = sb.length
                            processChild(sub)
                            if (sb.length > beforeLen) {
                                val removed = sb.substring(beforeLen)
                                sb.setLength(beforeLen)
                                sb.append("<del style=\"color:#B91C1C;text-decoration:line-through;\">$removed</del>")
                            }
                        }
                    }
                }
                child.tagName == "w:smartTag" || child.tagName == "w:customXml" -> {
                    for (j in 0 until child.childNodes.length) {
                        val sub = child.childNodes.item(j) as? Element ?: continue
                        processChild(sub)
                    }
                }
                child.tagName == "w:sdt" -> {
                    findFirstChild(child, "w:sdtContent")?.let { sdt ->
                        for (j in 0 until sdt.childNodes.length) {
                            val sub = sdt.childNodes.item(j) as? Element ?: continue
                            processChild(sub)
                        }
                    }
                }
                child.tagName == "mc:AlternateContent" -> {
                    val choice = findFirstChild(child, "mc:Choice")
                    val fallback = findFirstChild(child, "mc:Fallback")
                    val beforeLen = sb.length
                    if (choice != null) {
                        for (j in 0 until choice.childNodes.length) {
                            val sub = choice.childNodes.item(j) as? Element ?: continue
                            processChild(sub)
                        }
                    }
                    if (sb.length == beforeLen && fallback != null) {
                        for (j in 0 until fallback.childNodes.length) {
                            val sub = fallback.childNodes.item(j) as? Element ?: continue
                            processChild(sub)
                        }
                    }
                }
            }
        }

        val children = p.childNodes
        val start = childStartInclusive.coerceIn(0, children.length)
        val end = childEndExclusive.coerceIn(start, children.length)
        for (i in start until end) {
            val child = children.item(i) as? Element ?: continue
            processChild(child)
        }
        // Safety close if malformed XML omitted an end fldChar
        while (fieldStack.isNotEmpty()) {
            val f = fieldStack.removeAt(fieldStack.lastIndex)
            if (f.hyperlinkOpened) sb.append("</a>")
        }
        return sb.toString()
    }

    fun renderStandaloneRun(r: Element, ctx: DocxRenderContext): String {
        return renderRunWithFields(
            r = r,
            pBase = ctx.resolveStyle(null),
            ctx = ctx,
            fieldStack = mutableListOf(),
            tabStops = emptyList()
        )
    }

    private fun renderRunWithFields(
        r: Element,
        pBase: DocxStyleDef,
        ctx: DocxRenderContext,
        fieldStack: MutableList<FieldFrame>,
        tabStops: List<TabStopSpec>
    ): String {
        val rPr = findFirstChild(r, "w:rPr")
        // Hide vanished text unless tracked changes visible
        val vanish = attrBool(rPr?.let { findFirstChild(it, "w:vanish") })
        if (vanish == true && !ctx.showTrackedChanges) return ""

        val runCss = computeRunCss(r, pBase, ctx)
        val vertAlign = rPr?.let { findFirstChild(it, "w:vertAlign") }?.getAttribute("w:val")
        val posHalfPt = rPr?.let { findFirstChild(it, "w:position") }?.getAttribute("w:val")?.toFloatOrNull()

        val directChildren = r.childNodes
        var handledByFieldMachine = false
        val out = StringBuilder()
        val normalInner = StringBuilder()

        fun flushNormalInner() {
            val s = normalInner.toString()
            if (s.isEmpty()) return
            val isRawMediaOnly = s.startsWith("<img ") || s.startsWith("<div ")
            val styled = if (isRawMediaOnly) s else "<span style=\"$runCss\">$s</span>"
            out.append(
                when (vertAlign?.lowercase(Locale.US)) {
                    "superscript" -> "<sup>$styled</sup>"
                    "subscript" -> "<sub>$styled</sub>"
                    else -> styled
                }
            )
            normalInner.setLength(0)
        }

        for (i in 0 until directChildren.length) {
            val child = directChildren.item(i) as? Element ?: continue
            when (child.tagName) {
                "w:fldChar" -> {
                    handledByFieldMachine = true
                    val fType = child.getAttribute("w:fldCharType").lowercase(Locale.US)
                    when (fType) {
                        "begin" -> {
                            fieldStack.add(FieldFrame(firstRunStyleCss = runCss))
                        }
                        "separate" -> {
                            val top = fieldStack.lastOrNull()
                            if (top != null) {
                                top.inResultPhase = true
                                val instr = top.instr.toString().trim()
                                val computed = evaluateFieldExpression(instr, ctx)
                                val hlTarget = extractHyperlinkFieldTarget(instr)
                                val eqHtml = if (computed == null && hlTarget == null) {
                                    DocxEqFieldParser.parseEqFieldToHtml(instr)
                                } else null
                                when {
                                    computed != null -> {
                                        val cssToUse = top.firstRunStyleCss.ifBlank { runCss }
                                        val renderedVal = if (cssToUse.isNotEmpty()) {
                                            "<span style=\"$cssToUse\">${escapeHtml(computed)}</span>"
                                        } else escapeHtml(computed)
                                        out.append(renderedVal)
                                        top.suppressCachedResult = true
                                    }
                                    eqHtml != null -> {
                                        val cssToUse = top.firstRunStyleCss.ifBlank { runCss }
                                        val renderedVal = if (cssToUse.isNotEmpty()) {
                                            "<span style=\"$cssToUse\">$eqHtml</span>"
                                        } else eqHtml
                                        out.append(renderedVal)
                                        top.suppressCachedResult = true
                                    }
                                    hlTarget != null -> {
                                        top.hyperlinkUrl = hlTarget
                                        top.hyperlinkOpened = true
                                        out.append("<a href=\"${escapeHtml(hlTarget)}\">")
                                    }
                                }
                            }
                        }
                        "end" -> {
                            val top = fieldStack.removeLastOrNull()
                            if (top != null) {
                                if (!top.inResultPhase) {
                                    // Field with no `separate` node (e.g. `{ PAGE }` or `{ EQ \f(1,2) }` terminated by `end`)
                                    val instr = top.instr.toString().trim()
                                    val computed = evaluateFieldExpression(instr, ctx)
                                    val eqHtml = if (computed == null) DocxEqFieldParser.parseEqFieldToHtml(instr) else null
                                    val cssToUse = top.firstRunStyleCss.ifBlank { runCss }
                                    if (computed != null) {
                                        out.append(
                                            if (cssToUse.isNotEmpty()) "<span style=\"$cssToUse\">${escapeHtml(computed)}</span>"
                                            else escapeHtml(computed)
                                        )
                                    } else if (eqHtml != null) {
                                        out.append(
                                            if (cssToUse.isNotEmpty()) "<span style=\"$cssToUse\">$eqHtml</span>"
                                            else eqHtml
                                        )
                                    }
                                }
                                if (top.hyperlinkOpened) {
                                    out.append("</a>")
                                }
                            }
                        }
                    }
                }
                "w:instrText" -> {
                    handledByFieldMachine = true
                    val txt = child.textContent.orEmpty()
                    val top = fieldStack.lastOrNull()
                    if (top != null && !top.inResultPhase) {
                        if (top.firstRunStyleCss.isBlank()) top.firstRunStyleCss = runCss
                        top.instr.append(txt)
                    } else if (fieldStack.isEmpty()) {
                        // Standalone orphan <w:instrText> (no begin/end fldChar wrapper)
                        val computed = evaluateFieldExpression(txt, ctx)
                        if (computed != null) {
                            normalInner.append(escapeHtml(computed))
                        } else {
                            DocxEqFieldParser.parseEqFieldToHtml(txt)?.let { eqHtml ->
                                flushNormalInner()
                                out.append(if (runCss.isNotEmpty()) "<span style=\"$runCss\">$eqHtml</span>" else eqHtml)
                            }
                        }
                    }
                }
                "w:t", "w:delText" -> {
                    val top = fieldStack.lastOrNull()
                    if (top != null && !top.inResultPhase) {
                        // Ignore stray instruction text inside field code section
                    } else if (top != null && top.suppressCachedResult) {
                        // Suppress stale cached field result (e.g. cached "12" on page 1)
                    } else {
                        normalInner.append(escapeHtml(child.textContent.orEmpty()))
                    }
                }
                "w:br" -> {
                    val top = fieldStack.lastOrNull()
                    if (top == null || (top.inResultPhase && !top.suppressCachedResult)) {
                        if (!child.getAttribute("w:type").equals("page", ignoreCase = true)) {
                            normalInner.append("<br/>")
                        }
                    }
                }
                "w:noBreakHyphen" -> normalInner.append("&#8209;")
                "w:softHyphen" -> normalInner.append("&shy;")
                "w:tab" -> {
                    val top = fieldStack.lastOrNull()
                    if (top == null || (top.inResultPhase && !top.suppressCachedResult)) {
                        val hasDotLeader = tabStops.any { it.leader.equals("dot", true) }
                        if (hasDotLeader) {
                            normalInner.append("<span style=\"display:inline-block;min-width:24pt;border-bottom:1pt dotted #666;margin:0 4pt;\">&nbsp;</span>")
                        } else {
                            normalInner.append("<span style=\"display:inline-block;min-width:18pt;\">&emsp;</span>")
                        }
                    }
                }
                "w:sym" -> {
                    val font = child.getAttribute("w:font")
                    val hex = child.getAttribute("w:char")
                    val code = hex.toIntOrNull(16)
                    val symText = if (code != null) {
                        val rawChar = (code and 0xFF).toChar().toString()
                        val mapped = if (font.isNotBlank()) MetafileRenderer.decodeSymbolString(rawChar, font, 2) else ""
                        if (mapped != rawChar && mapped.isNotEmpty()) mapped
                        else if (code in 32..0xFFFD && code !in 0xF000..0xF0FF) code.toChar().toString()
                        else MetafileRenderer.decodeSymbolString((code and 0xFF).toChar().toString(), "Symbol", 2)
                    } else "•"
                    normalInner.append(escapeHtml(symText))
                }
                "w:footnoteReference" -> {
                    val fId = child.getAttribute("w:id")
                    if (fId.isNotBlank() && ctx.footnotesMap.containsKey(fId)) {
                        if (fId !in ctx.pageUsedFootnotes) ctx.pageUsedFootnotes.add(fId)
                        val ordinal = ctx.pageUsedFootnotes.indexOf(fId) + 1
                        normalInner.append("<sup style=\"color:#1B5E9E;font-weight:600;\">$ordinal</sup>")
                    }
                }
                "w:endnoteReference" -> {
                    val eId = child.getAttribute("w:id")
                    if (eId.isNotBlank() && ctx.endnotesMap.containsKey(eId)) {
                        if (eId !in ctx.allUsedEndnotes) ctx.allUsedEndnotes.add(eId)
                        val ordinal = ctx.allUsedEndnotes.indexOf(eId) + 1
                        normalInner.append("<sup style=\"color:#1B5E9E;font-weight:600;\">[$ordinal]</sup>")
                    }
                }
                "w:drawing" -> {
                    flushNormalInner()
                    out.append(
                        DocxDrawingAndAnchorRenderer.renderDrawing(child, ctx.toAnchorContext()) { txbx ->
                            ctx.txbxRenderer?.invoke(txbx, ctx.copy(suppressEditIds = true, editable = false)) ?: ""
                        }
                    )
                }
                "w:pict", "w:object" -> {
                    flushNormalInner()
                    out.append(
                        DocxDrawingAndAnchorRenderer.renderVmlPictOrObject(
                            node = child,
                            ctx = ctx.toAnchorContext(),
                            runPositionHalfPt = posHalfPt
                        ) { txbx ->
                            ctx.txbxRenderer?.invoke(txbx, ctx.copy(suppressEditIds = true, editable = false)) ?: ""
                        }
                    )
                }
                "m:oMath", "m:oMathPara", "oMath", "oMathPara" -> {
                    flushNormalInner()
                    out.append(
                        DocxOmmlRenderer.renderOmmlElementHtml(child, ctx.editable) { innerRun ->
                            renderRunWithFields(innerRun, pBase, ctx, fieldStack, tabStops)
                        }
                    )
                }
                "mc:AlternateContent" -> {
                    fun renderAcBranch(branch: Element): String {
                        val d = findFirstDescendant(branch, "w:drawing")
                        if (d != null) {
                            val rendered = DocxDrawingAndAnchorRenderer.renderDrawing(d, ctx.toAnchorContext()) { txbx ->
                                ctx.txbxRenderer?.invoke(txbx, ctx.copy(suppressEditIds = true, editable = false)) ?: ""
                            }
                            if (rendered.isNotBlank()) return rendered
                        }
                        val pict = findFirstDescendant(branch, "w:pict") ?: findFirstDescendant(branch, "w:object")
                        if (pict != null) {
                            val rendered = DocxDrawingAndAnchorRenderer.renderVmlPictOrObject(pict, ctx.toAnchorContext(), posHalfPt) { txbx ->
                                ctx.txbxRenderer?.invoke(txbx, ctx.copy(suppressEditIds = true, editable = false)) ?: ""
                            }
                            if (rendered.isNotBlank()) return rendered
                        }
                        val omath = findFirstDescendant(branch, "m:oMath")
                            ?: DocxDomUtils.findFirstChildByLocal(branch, "oMath")
                        if (omath != null) {
                            return DocxOmmlRenderer.renderOmmlElementHtml(omath, ctx.editable) { innerRun ->
                                renderRunWithFields(innerRun, pBase, ctx, fieldStack, tabStops)
                            }
                        }
                        return ""
                    }
                    val choice = findFirstChild(child, "mc:Choice")
                    val fallback = findFirstChild(child, "mc:Fallback")
                    val renderedChoice = choice?.let(::renderAcBranch).orEmpty()
                    val rendered = renderedChoice.ifBlank { fallback?.let(::renderAcBranch).orEmpty() }
                    if (rendered.isNotBlank()) {
                        flushNormalInner()
                        out.append(rendered)
                    }
                }
            }
        }

        flushNormalInner()
        val result = out.toString()
        if (result.isEmpty() && handledByFieldMachine) return ""
        return result
    }

    private fun computeRunCss(r: Element, pBase: DocxStyleDef, ctx: DocxRenderContext): String {
        val rawRPr = findFirstChild(r, "w:rPr")
        val rStyleId = rawRPr?.let { findFirstChild(it, "w:rStyle") }?.getAttribute("w:val")
        val rStyleDef = rStyleId?.let { ctx.resolveStyle(it) }

        val effBase = if (rStyleDef != null) {
            pBase.copy(
                fontSizePt = rStyleDef.fontSizePt ?: pBase.fontSizePt,
                colorHex = rStyleDef.colorHex ?: pBase.colorHex,
                fontFamilyCss = rStyleDef.fontFamilyCss ?: pBase.fontFamilyCss,
                bold = rStyleDef.bold ?: pBase.bold,
                italic = rStyleDef.italic ?: pBase.italic,
                underline = rStyleDef.underline ?: pBase.underline,
                underlineStyle = rStyleDef.underlineStyle ?: pBase.underlineStyle,
                underlineColor = rStyleDef.underlineColor ?: pBase.underlineColor,
                strike = rStyleDef.strike ?: pBase.strike,
                dstrike = rStyleDef.dstrike ?: pBase.dstrike,
                caps = rStyleDef.caps ?: pBase.caps,
                smallCaps = rStyleDef.smallCaps ?: pBase.smallCaps,
                charSpacingPt = rStyleDef.charSpacingPt ?: pBase.charSpacingPt,
                bgHex = rStyleDef.bgHex ?: pBase.bgHex
            )
        } else pBase

        val bold = attrBool(rawRPr?.let { findFirstChild(it, "w:b") })
            ?: attrBool(rawRPr?.let { findFirstChild(it, "w:bCs") })
            ?: effBase.bold ?: false
        val italic = attrBool(rawRPr?.let { findFirstChild(it, "w:i") })
            ?: attrBool(rawRPr?.let { findFirstChild(it, "w:iCs") })
            ?: effBase.italic ?: false

        val uEl = rawRPr?.let { findFirstChild(it, "w:u") }
        val uVal = uEl?.getAttribute("w:val")?.trim()
        val underline = uVal?.let { it.isNotBlank() && !it.equals("none", ignoreCase = true) } ?: effBase.underline ?: false
        val uStyle = uVal ?: effBase.underlineStyle
        val uColor = uEl?.let { resolveColorElement(it, ctx.theme) } ?: effBase.underlineColor

        val strike = attrBool(rawRPr?.let { findFirstChild(it, "w:strike") })
            ?: attrBool(rawRPr?.let { findFirstChild(it, "w:dstrike") })
            ?: effBase.strike ?: effBase.dstrike ?: false
        val caps = attrBool(rawRPr?.let { findFirstChild(it, "w:caps") }) ?: effBase.caps ?: false
        val smallCaps = attrBool(rawRPr?.let { findFirstChild(it, "w:smallCaps") }) ?: effBase.smallCaps ?: false

        val szPt = (rawRPr?.let { findFirstChild(it, "w:sz") } ?: rawRPr?.let { findFirstChild(it, "w:szCs") })
            ?.getAttribute("w:val")?.toFloatOrNull()?.div(2f)
            ?: effBase.fontSizePt ?: ctx.defaultFontPt

        val colorHex = resolveColorElement(rawRPr?.let { findFirstChild(it, "w:color") }, ctx.theme)
            ?: effBase.colorHex ?: ctx.defaultColorHex

        val fontFamilyCss = rawRPr?.let { findFirstChild(it, "w:rFonts") }?.let { rf ->
            resolveFontName(rf, ctx.theme)?.let(::wordFontToCssStack)
        } ?: effBase.fontFamilyCss

        val charSpacingPt = rawRPr?.let { findFirstChild(it, "w:spacing") }
            ?.getAttribute("w:val")?.toFloatOrNull()?.div(20f)
            ?: effBase.charSpacingPt

        val bgHex = resolveShadingFill(rawRPr?.let { findFirstChild(it, "w:shd") }, ctx.theme)
            ?: rawRPr?.let { findFirstChild(it, "w:highlight") }?.getAttribute("w:val")?.let(::highlightNameToHex)
            ?: effBase.bgHex

        val posHalfPt = rawRPr?.let { findFirstChild(it, "w:position") }?.getAttribute("w:val")?.toFloatOrNull()

        return buildString {
            append("font-size:${szPt}pt;color:$colorHex;")
            if (fontFamilyCss != null) append("font-family:$fontFamilyCss;")
            if (bold) append("font-weight:700;")
            if (italic) append("font-style:italic;")
            val decs = buildList {
                if (underline) add("underline")
                if (strike) add("line-through")
            }
            if (decs.isNotEmpty()) {
                append("text-decoration:${decs.joinToString(" ")};")
                if (uStyle.equals("double", true)) append("text-decoration-style:double;")
                else if (uStyle.equals("dotted", true)) append("text-decoration-style:dotted;")
                else if (uStyle.equals("dashed", true)) append("text-decoration-style:dashed;")
                else if (uStyle.equals("wave", true)) append("text-decoration-style:wavy;")
                if (uColor != null) append("text-decoration-color:$uColor;")
            }
            if (caps) append("text-transform:uppercase;")
            else if (smallCaps) append("font-variant:small-caps;")
            if (charSpacingPt != null && charSpacingPt != 0f) {
                append("letter-spacing:${"%.2f".format(Locale.US, charSpacingPt)}pt;")
            }
            if (posHalfPt != null && posHalfPt != 0f) {
                append("position:relative;top:${"%.2f".format(Locale.US, -posHalfPt / 2f)}pt;")
            }
            if (bgHex != null) append("background-color:$bgHex;padding:1pt 3pt;border-radius:2pt;")
        }
    }

    private fun mergeRunPrOverStyle(
        rPr: Element?,
        base: DocxStyleDef,
        cellOverride: DocxStyleOverride?,
        ctx: DocxRenderContext
    ): DocxStyleDef {
        val sz = rPr?.let { findFirstChild(it, "w:sz") }?.getAttribute("w:val")?.toFloatOrNull()?.div(2f)
        val col = resolveColorElement(rPr?.let { findFirstChild(it, "w:color") }, ctx.theme)
        val rf = rPr?.let { findFirstChild(it, "w:rFonts") }?.let { resolveFontName(it, ctx.theme) }?.let(::wordFontToCssStack)
        val b = attrBool(rPr?.let { findFirstChild(it, "w:b") })
        val itl = attrBool(rPr?.let { findFirstChild(it, "w:i") })
        return base.copy(
            fontSizePt = sz ?: cellOverride?.fontSizePt ?: base.fontSizePt,
            colorHex = col ?: cellOverride?.colorHex ?: base.colorHex,
            fontFamilyCss = rf ?: base.fontFamilyCss,
            bold = b ?: cellOverride?.bold ?: base.bold,
            italic = itl ?: cellOverride?.italic ?: base.italic
        )
    }

    private fun evaluateFieldExpression(rawInstr: String, ctx: DocxRenderContext): String? {
        val tokens = rawInstr.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        val cmd = tokens[0].uppercase(Locale.US)
        return when (cmd) {
            "PAGE" -> formatFieldNumeric(ctx.pageNumberOneBased, rawInstr)
            "NUMPAGES" -> formatFieldNumeric(ctx.totalPagesForField, rawInstr)
            "SECTIONPAGES" -> formatFieldNumeric(ctx.sectionPagesForField, rawInstr)
            "DATE" -> SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date())
            "TIME" -> SimpleDateFormat("HH:mm", Locale.US).format(Date())
            "FILENAME" -> ctx.docFileName.ifBlank { null }
            "TITLE" -> ctx.docTitle.ifBlank { null }
            "AUTHOR" -> ctx.docAuthor.ifBlank { null }
            else -> null
        }
    }

    private fun formatFieldNumeric(value: Int, instr: String): String {
        val upper = instr.uppercase(Locale.US)
        return when {
            "ALPHABETIC" in upper && "LOWER" !in upper -> formatListOrdinal(value, "upperLetter")
            "ALPHABETIC" in upper -> formatListOrdinal(value, "lowerLetter")
            "ROMAN" in upper && "\\* ROMAN" in upper -> formatListOrdinal(value, "upperRoman")
            else -> value.toString()
        }
    }

    private fun extractHyperlinkFieldTarget(rawInstr: String): String? {
        val trimmed = rawInstr.trim()
        if (!trimmed.startsWith("HYPERLINK", ignoreCase = true)) return null
        val match = Regex("\"([^\"]+)\"").find(trimmed)
        if (match != null) return match.groupValues[1]
        val parts = trimmed.split(Regex("\\s+")).filter { !it.startsWith("\\") }
        return parts.getOrNull(1)?.takeIf { it.contains("://") || it.startsWith("mailto:") }
    }

    private fun parseTabStops(tabsEl: Element?): List<TabStopSpec> {
        if (tabsEl == null) return emptyList()
        return findDirectChildren(tabsEl, "w:tab").mapNotNull { t ->
            val v = t.getAttribute("w:val").ifBlank { "left" }
            if (v.equals("clear", true)) return@mapNotNull null
            val posPt = t.getAttribute("w:pos").toFloatOrNull()?.div(20f) ?: return@mapNotNull null
            val leader = t.getAttribute("w:leader").takeIf { it.isNotBlank() && !it.equals("none", true) }
            TabStopSpec(v, posPt, leader)
        }
    }

    private fun computeLineSpacingCss(spacing: Element?, base: DocxStyleDef): String {
        val lineVal = spacing?.getAttribute("w:line")?.toFloatOrNull()
        val lineRule = spacing?.getAttribute("w:lineRule")?.lowercase(Locale.US).orEmpty()
        if (lineVal != null) {
            if (lineRule == "exact" || lineRule == "atleast") {
                return "${"%.2f".format(Locale.US, (lineVal / 20f).coerceIn(8f, 96f))}pt"
            }
            return "%.2f".format(Locale.US, (lineVal / 240f * 1.15f).coerceIn(0.95f, 3.0f))
        }
        base.lineSpacingPt?.let { return "${"%.2f".format(Locale.US, it)}pt" }
        base.lineSpacingMult?.let { return "%.2f".format(Locale.US, (it * 1.15f).coerceIn(0.95f, 3.0f)) }
        return "1.25"
    }

    fun collectParagraphText(p: Element): String {
        val sb = StringBuilder()
        fun walk(node: Element) {
            val children = node.childNodes
            for (i in 0 until children.length) {
                val c = children.item(i) as? Element ?: continue
                val local = DocxDomUtils.localName(c)
                when {
                    c.tagName == "w:del" -> Unit // ignore deleted revisions in plain text
                    c.tagName == "w:t" || c.tagName == "w:delText" -> sb.append(c.textContent.orEmpty())
                    c.tagName == "w:fldSimple" -> {
                        val eqPlain = DocxEqFieldParser.parseEqFieldToPlainText(c.getAttribute("w:instr"))
                        if (eqPlain != null) {
                            if (sb.isNotEmpty() && !sb.last().isWhitespace()) sb.append(' ')
                            sb.append(eqPlain)
                        } else {
                            walk(c)
                        }
                    }
                    c.tagName == "w:instrText" -> {
                        val eqPlain = DocxEqFieldParser.parseEqFieldToPlainText(c.textContent.orEmpty())
                        if (eqPlain != null) {
                            if (sb.isNotEmpty() && !sb.last().isWhitespace()) sb.append(' ')
                            sb.append(eqPlain)
                        }
                    }
                    c.tagName == "w:sym" -> {
                        val hex = c.getAttribute("w:char")
                        val font = c.getAttribute("w:font")
                        val code = hex.toIntOrNull(16)
                        if (code != null) {
                            val mapped = if (font.isNotBlank()) MetafileRenderer.decodeSymbolString((code and 0xFF).toChar().toString(), font, 2) else code.toChar().toString()
                            sb.append(mapped)
                        }
                    }
                    local == "oMath" || local == "oMathPara" -> {
                        val eq = DocxOmmlRenderer.extractOmmlPlainText(c).trim()
                        if (eq.isNotEmpty()) {
                            if (sb.isNotEmpty() && !sb.last().isWhitespace()) sb.append(' ')
                            sb.append(eq)
                        }
                    }
                    else -> walk(c)
                }
            }
        }
        walk(p)
        return sb.toString()
    }

    fun estimateParagraphHeightPt(p: Element, availWidthPt: Float, ctx: DocxRenderContext): Float {
        val pPr = findFirstChild(p, "w:pPr")
        val pStyleId = pPr?.let { findFirstChild(it, "w:pStyle") }?.getAttribute("w:val")
        val baseStyle = ctx.resolveStyle(pStyleId)
        val spacing = pPr?.let { findFirstChild(it, "w:spacing") }
        val spaceBefore = spacing?.getAttribute("w:before")?.toFloatOrNull()?.div(20f) ?: baseStyle.spaceBeforePt ?: 0f
        val spaceAfter = spacing?.getAttribute("w:after")?.toFloatOrNull()?.div(20f) ?: baseStyle.spaceAfterPt ?: 3.5f
        val fontPt = (p.getElementsByTagName("w:sz").let { list ->
            (0 until list.length).mapNotNull { (list.item(it) as? Element)?.getAttribute("w:val")?.toFloatOrNull()?.div(2f) }.maxOrNull()
        } ?: baseStyle.fontSizePt ?: ctx.defaultFontPt).coerceIn(7f, 40f)

        var imageMaxHPt = 0f
        val extents = p.getElementsByTagName("wp:extent")
        for (i in 0 until extents.length) {
            val cy = (extents.item(i) as? Element)?.getAttribute("cy")?.toDoubleOrNull()?.div(12700.0)?.toFloat() ?: 0f
            val isAnchor = (extents.item(i) as? Element)?.parentNode?.nodeName == "wp:anchor"
            if (!isAnchor && cy > imageMaxHPt) imageMaxHPt = cy
        }

        // Measure Equation 3.0 / VML shapes (`<v:shape style="width:..;height:..">`) so equations paginate accurately
        var vmlInlineTotalHPt = 0f
        val shapes = p.getElementsByTagName("v:shape")
        for (i in 0 until shapes.length) {
            val styleAttr = (shapes.item(i) as? Element)?.getAttribute("style").orEmpty()
            if (styleAttr.contains("position:absolute", ignoreCase = true)) continue
            val hMatch = Regex("(?:^|;)\\s*height\\s*:\\s*([0-9.]+)(pt|in|px|cm|mm)?", RegexOption.IGNORE_CASE).find(styleAttr)
            if (hMatch != null) {
                val rawVal = hMatch.groupValues[1].toFloatOrNull() ?: 0f
                val hPt = when (hMatch.groupValues[2].lowercase(Locale.US)) {
                    "in" -> rawVal * 72f
                    "px" -> rawVal * 0.75f
                    "cm" -> rawVal * 28.3465f
                    "mm" -> rawVal * 2.83465f
                    else -> rawVal
                }
                if (hPt > 0f) {
                    if (hPt > imageMaxHPt) imageMaxHPt = hPt
                    vmlInlineTotalHPt += hPt * 0.25f
                }
            }
        }

        val eqArrRows = p.getElementsByTagName("m:eqArr").let { arr ->
            var rows = 0
            for (i in 0 until arr.length) rows += findDirectChildren(arr.item(i) as Element, "m:e").size
            rows
        }
        val fracCount = p.getElementsByTagName("m:f").length + p.getElementsByTagName("m:m").length + eqArrRows
        val mathExtraPt = fracCount * 14f

        val textLen = collectParagraphText(p).length
        val brCount = p.getElementsByTagName("w:br").length
        val avgCharWidthPt = (fontPt * 0.50f).coerceAtLeast(3.5f)
        val charsPerLine = (availWidthPt / avgCharWidthPt).coerceAtLeast(10f)
        val lines = kotlin.math.ceil(textLen.coerceAtLeast(1) / charsPerLine.toDouble()).toFloat().coerceAtLeast(1f) + brCount
        val lineHeightPt = fontPt * 1.32f
        val contentH = maxOf(lines * lineHeightPt + mathExtraPt + vmlInlineTotalHPt, imageMaxHPt)
        return spaceBefore + contentH + spaceAfter
    }
}
