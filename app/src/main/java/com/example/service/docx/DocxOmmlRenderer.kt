package com.example.service.docx

import com.example.service.docx.DocxDomUtils.escapeHtml
import com.example.service.docx.DocxDomUtils.findFirstChild
import org.w3c.dom.Element
import java.util.Locale

internal object DocxOmmlRenderer {

    private val UPRIGHT_MATH_FUNCS = setOf(
        "sin", "cos", "tan", "csc", "sec", "cot",
        "sinh", "cosh", "tanh", "csch", "sech", "coth",
        "arcsin", "arccos", "arctan",
        "log", "ln", "lg", "exp", "lim", "limsup", "liminf",
        "max", "min", "sup", "inf", "arg", "det", "dim", "gcd", "deg", "mod"
    )

    fun buildCss(): String = """
        .omml-math{display:inline-flex;align-items:center;vertical-align:middle;flex-wrap:wrap;gap:0.8pt;font-family:'Noto Sans Math','STIX Two Text','Tinos','Times New Roman',serif;line-height:1.15;margin:0 1.5pt;}
        .omml-para{display:inline-flex;align-items:center;vertical-align:middle;justify-content:center;}
        .omml-frac{display:inline-flex;flex-direction:column;align-items:center;vertical-align:middle;margin:0 2pt;font-size:0.90em;line-height:1.08;}
        .omml-num{padding:0 3pt 1.2pt 3pt;border-bottom:1.05px solid currentColor;text-align:center;min-width:10pt;}
        .omml-den{padding:1.2pt 3pt 0 3pt;text-align:center;min-width:10pt;}
        .omml-frac-nobar .omml-num{border-bottom:none;}
        .omml-rad{display:inline-flex;align-items:stretch;vertical-align:middle;margin:0 1.5pt;}
        .omml-rad-deg{font-size:0.62em;align-self:flex-start;margin-right:-2pt;margin-top:-1pt;}
        .omml-rad-sign{display:inline-flex;align-items:stretch;align-self:stretch;width:8pt;min-width:8pt;min-height:1.15em;margin-right:-0.5pt;}
        .omml-rad-body{border-top:1.05px solid currentColor;padding:1.2pt 2.5pt 0 1.5pt;display:inline-flex;align-items:center;}
        .omml-delim{display:inline-flex;align-items:stretch;vertical-align:middle;gap:1pt;}
        .omml-delim-chr{display:inline-flex;align-items:stretch;align-self:stretch;width:7pt;min-width:6pt;min-height:1.15em;}
        .omml-delim-mid{display:inline-flex;align-items:center;}
        .omml-matrix{display:inline-table;border-collapse:collapse;vertical-align:middle;width:auto !important;margin:0 1.5pt;}
        .omml-matrix td{padding:1pt 4pt;text-align:center;vertical-align:middle;border:none !important;}
        .omml-eqarr{display:inline-flex;flex-direction:column;align-items:flex-start;vertical-align:middle;gap:1.5pt;padding:1pt 2pt;}
        .omml-subsup{display:inline-flex;flex-direction:column;justify-content:space-between;vertical-align:middle;font-size:0.70em;line-height:0.98;margin-left:0.8pt;gap:1pt;}
        .omml-nary{display:inline-flex;align-items:center;vertical-align:middle;gap:1.5pt;margin:0 1.5pt;}
        .omml-nary-op{font-size:1.38em;line-height:1;}
        .omml-lim{display:inline-flex;flex-direction:column;align-items:center;vertical-align:middle;line-height:1.04;margin:0 1.5pt;}
        .omml-bar-top{border-top:1px solid currentColor;padding-top:1pt;display:inline-block;}
        .omml-bar-bot{border-bottom:1px solid currentColor;padding-bottom:1pt;display:inline-block;}
        .omml-acc{position:relative;display:inline-flex;flex-direction:column;align-items:center;vertical-align:baseline;line-height:1;}
        .omml-acc-chr{font-size:0.78em;line-height:0.5;margin-bottom:0.5pt;}
        .omml-box{border:1px solid currentColor;padding:1pt 3pt;margin:0 1pt;}
        .omml-phant{visibility:hidden;}
        .omml-math sup,.omml-math sub{font-size:0.72em;line-height:0;}
    """.trimIndent()

    fun renderOmmlElementHtml(
        node: Element,
        editable: Boolean,
        runRenderer: (Element) -> String
    ): String {
        val ce = if (editable) " contenteditable=\"false\"" else ""
        return when (DocxDomUtils.localName(node)) {
            "oMathPara" -> {
                val jcVal = DocxDomUtils.findFirstChildByLocal(node, "oMathParaPr")
                    ?.let { DocxDomUtils.findFirstChildByLocal(it, "jc") }
                    ?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }
                val inner = buildString {
                    for (i in 0 until node.childNodes.length) {
                        val c = node.childNodes.item(i) as? Element ?: continue
                        if (DocxDomUtils.localName(c) == "oMathParaPr") continue
                        append(renderOmmlInnerHtml(c, editable, runRenderer))
                    }
                }
                if (inner.isBlank()) "" else {
                    val blockAlign = when (jcVal?.lowercase(Locale.US)) {
                        "left" -> "justify-content:flex-start;"
                        "right" -> "justify-content:flex-end;"
                        else -> ""
                    }
                    "<span class=\"omml-math omml-para\" style=\"$blockAlign\"$ce>$inner</span>"
                }
            }
            "oMath" -> {
                val inner = renderOmmlChildrenHtml(node, editable, runRenderer)
                if (inner.isBlank()) "" else "<span class=\"omml-math\"$ce>$inner</span>"
            }
            else -> renderOmmlInnerHtml(node, editable, runRenderer)
        }
    }

    private fun renderOmmlChildrenHtml(
        parent: Element,
        editable: Boolean,
        runRenderer: (Element) -> String
    ): String = buildString {
        for (i in 0 until parent.childNodes.length) {
            val c = parent.childNodes.item(i) as? Element ?: continue
            append(renderOmmlInnerHtml(c, editable, runRenderer))
        }
    }

    private fun renderOmmlInnerHtml(
        el: Element,
        editable: Boolean,
        runRenderer: (Element) -> String
    ): String {
        val local = DocxDomUtils.localName(el)
        if (el.tagName == "w:r") return runRenderer(el)
        return when (local) {
            "oMath", "oMathPara" -> renderOmmlChildrenHtml(el, editable, runRenderer)
            "r" -> renderMathRun(el)
            "f" -> {
                val num = DocxDomUtils.findFirstChildByLocal(el, "num")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val den = DocxDomUtils.findFirstChildByLocal(el, "den")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val fType = DocxDomUtils.findFirstChildByLocal(el, "fPr")?.let { DocxDomUtils.findFirstChildByLocal(it, "type") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }
                when (fType) {
                    "lin" -> "$num / $den"
                    "skw" -> "<sup>$num</sup>&#8260;<sub>$den</sub>"
                    "noBar" -> "<span class=\"omml-frac omml-frac-nobar\"><span class=\"omml-num\">$num</span><span class=\"omml-den\">$den</span></span>"
                    else -> "<span class=\"omml-frac\"><span class=\"omml-num\">$num</span><span class=\"omml-den\">$den</span></span>"
                }
            }
            "sSup" -> {
                val base = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val sup = DocxDomUtils.findFirstChildByLocal(el, "sup")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                "$base<sup>$sup</sup>"
            }
            "sSub" -> {
                val base = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val sub = DocxDomUtils.findFirstChildByLocal(el, "sub")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                "$base<sub>$sub</sub>"
            }
            "sSubSup" -> {
                val base = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val sub = DocxDomUtils.findFirstChildByLocal(el, "sub")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val sup = DocxDomUtils.findFirstChildByLocal(el, "sup")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                "$base<span class=\"omml-subsup\"><span>$sup</span><span>$sub</span></span>"
            }
            "sPre" -> {
                val sub = DocxDomUtils.findFirstChildByLocal(el, "sub")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val sup = DocxDomUtils.findFirstChildByLocal(el, "sup")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val base = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                "<span class=\"omml-subsup\"><span>$sup</span><span>$sub</span></span>$base"
            }
            "rad" -> {
                val deg = DocxDomUtils.findFirstChildByLocal(el, "deg")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val degHide = DocxDomUtils.findFirstChildByLocal(el, "radPr")?.let { DocxDomUtils.findFirstChildByLocal(it, "degHide") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") } == "1"
                val body = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val degHtml = if (!degHide && deg.isNotBlank()) "<span class=\"omml-rad-deg\">$deg</span>" else ""
                val radSvg = """<span class="omml-rad-sign"><svg viewBox="0 0 12 24" preserveAspectRatio="none" style="width:100%;height:100%;display:block;overflow:visible;"><polyline points="0.5,14 2.8,13 5.2,22.5 11.2,0.8 12,0.8" fill="none" stroke="currentColor" stroke-width="1.35" vector-effect="non-scaling-stroke" stroke-linejoin="round"/></svg></span>"""
                "<span class=\"omml-rad\">$degHtml$radSvg<span class=\"omml-rad-body\">$body</span></span>"
            }
            "d" -> {
                val dPr = DocxDomUtils.findFirstChildByLocal(el, "dPr")
                val begChrEl = dPr?.let { DocxDomUtils.findFirstChildByLocal(it, "begChr") }
                val endChrEl = dPr?.let { DocxDomUtils.findFirstChildByLocal(it, "endChr") }
                val sepChrEl = dPr?.let { DocxDomUtils.findFirstChildByLocal(it, "sepChr") }
                val begChr = if (begChrEl != null) DocxDomUtils.attrLocal(begChrEl, "m:val", "val") else "("
                val endChr = if (endChrEl != null) DocxDomUtils.attrLocal(endChrEl, "m:val", "val") else ")"
                val sepChr = if (sepChrEl != null) DocxDomUtils.attrLocal(sepChrEl, "m:val", "val") else "|"
                val items = DocxDomUtils.findDirectChildrenByLocal(el, "e").map { renderOmmlChildrenHtml(it, editable, runRenderer) }
                val sepHtml = if (sepChr.isNotEmpty()) " ${escapeHtml(sepChr)} " else " "
                val inner = items.joinToString(sepHtml)
                val isTall = inner.contains("omml-eqarr") || inner.contains("omml-matrix") || inner.contains("omml-frac") || items.size > 1
                val begHtml = if (begChr.isNotEmpty()) renderDelimiter(begChr, isTall) else ""
                val endHtml = if (endChr.isNotEmpty()) renderDelimiter(endChr, isTall) else ""
                "<span class=\"omml-delim\">$begHtml<span class=\"omml-delim-mid\">$inner</span>$endHtml</span>"
            }
            "m" -> {
                val rows = DocxDomUtils.findDirectChildrenByLocal(el, "mr")
                buildString {
                    append("<table class=\"omml-matrix\">")
                    for (mr in rows) {
                        append("<tr>")
                        for (cell in DocxDomUtils.findDirectChildrenByLocal(mr, "e")) {
                            append("<td>${renderOmmlChildrenHtml(cell, editable, runRenderer)}</td>")
                        }
                        append("</tr>")
                    }
                    append("</table>")
                }
            }
            "eqArr" -> {
                val rows = DocxDomUtils.findDirectChildrenByLocal(el, "e")
                buildString {
                    append("<span class=\"omml-eqarr\">")
                    for (row in rows) {
                        append("<span>${renderOmmlChildrenHtml(row, editable, runRenderer)}</span>")
                    }
                    append("</span>")
                }
            }
            "nary" -> {
                val nPr = DocxDomUtils.findFirstChildByLocal(el, "naryPr")
                val op = nPr?.let { DocxDomUtils.findFirstChildByLocal(it, "chr") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }?.ifEmpty { null } ?: "∫"
                val limLoc = nPr?.let { DocxDomUtils.findFirstChildByLocal(it, "limLoc") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }?.ifEmpty { null } ?: "subSup"
                val subHide = nPr?.let { DocxDomUtils.findFirstChildByLocal(it, "subHide") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") } == "1"
                val supHide = nPr?.let { DocxDomUtils.findFirstChildByLocal(it, "supHide") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") } == "1"
                val sub = if (subHide) "" else DocxDomUtils.findFirstChildByLocal(el, "sub")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val sup = if (supHide) "" else DocxDomUtils.findFirstChildByLocal(el, "sup")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val body = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                if (limLoc == "undOvr" && (sub.isNotBlank() || sup.isNotBlank())) {
                    val supHtml = if (sup.isNotBlank()) "<span style=\"font-size:0.68em;\">$sup</span>" else ""
                    val subHtml = if (sub.isNotBlank()) "<span style=\"font-size:0.68em;\">$sub</span>" else ""
                    "<span class=\"omml-nary\"><span class=\"omml-lim\">$supHtml<span class=\"omml-nary-op\">${escapeHtml(op)}</span>$subHtml</span><span>$body</span></span>"
                } else {
                    val lim = if (sub.isNotBlank() || sup.isNotBlank()) {
                        "<span class=\"omml-subsup\"><span>$sup</span><span>$sub</span></span>"
                    } else ""
                    "<span class=\"omml-nary\"><span class=\"omml-nary-op\">${escapeHtml(op)}</span>$lim<span>$body</span></span>"
                }
            }
            "func" -> {
                val fName = DocxDomUtils.findFirstChildByLocal(el, "fName")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val body = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                "$fName&thinsp;$body"
            }
            "limLow" -> {
                val base = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val lim = DocxDomUtils.findFirstChildByLocal(el, "lim")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                "<span class=\"omml-lim\"><span>$base</span><span style=\"font-size:0.70em;\">$lim</span></span>"
            }
            "limUpp" -> {
                val base = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val lim = DocxDomUtils.findFirstChildByLocal(el, "lim")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                "<span class=\"omml-lim\"><span style=\"font-size:0.70em;\">$lim</span><span>$base</span></span>"
            }
            "bar" -> {
                val pos = DocxDomUtils.findFirstChildByLocal(el, "barPr")?.let { DocxDomUtils.findFirstChildByLocal(it, "pos") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }
                val body = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val cls = if (pos == "bot") "omml-bar-bot" else "omml-bar-top"
                "<span class=\"$cls\">$body</span>"
            }
            "acc" -> {
                val body = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val rawChr = DocxDomUtils.findFirstChildByLocal(el, "accPr")?.let { DocxDomUtils.findFirstChildByLocal(it, "chr") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }.orEmpty()
                val displayChr = when (rawChr) {
                    "\u0302", "^" -> "ˆ"
                    "\u0303", "~" -> "˜"
                    "\u20D7", "→" -> "→"
                    "\u0304", "¯" -> "¯"
                    "\u0307" -> "˙"
                    "\u0308" -> "¨"
                    "" -> "ˆ"
                    else -> rawChr
                }
                "<span class=\"omml-acc\"><span class=\"omml-acc-chr\">${escapeHtml(displayChr)}</span><span>$body</span></span>"
            }
            "borderBox" -> {
                val body = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                "<span class=\"omml-box\">$body</span>"
            }
            "phant" -> {
                val body = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                "<span class=\"omml-phant\">$body</span>"
            }
            "groupChr" -> {
                val chr = DocxDomUtils.findFirstChildByLocal(el, "groupChrPr")?.let { DocxDomUtils.findFirstChildByLocal(it, "chr") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }.orEmpty()
                val pos = DocxDomUtils.findFirstChildByLocal(el, "groupChrPr")?.let { DocxDomUtils.findFirstChildByLocal(it, "pos") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }?.ifEmpty { null } ?: "bot"
                val body = DocxDomUtils.findFirstChildByLocal(el, "e")?.let { renderOmmlChildrenHtml(it, editable, runRenderer) }.orEmpty()
                val brace = chr.ifBlank { if (pos == "top") "⏞" else "⏟" }
                if (pos == "top") "<span class=\"omml-lim\"><span style=\"font-size:0.8em;\">${escapeHtml(brace)}</span><span>$body</span></span>"
                else "<span class=\"omml-lim\"><span>$body</span><span style=\"font-size:0.8em;\">${escapeHtml(brace)}</span></span>"
            }
            "e", "box" -> renderOmmlChildrenHtml(el, editable, runRenderer)
            else -> {
                if (local.endsWith("Pr")) "" else renderOmmlChildrenHtml(el, editable, runRenderer)
            }
        }
    }

    private fun renderMathRun(el: Element): String {
        val rPr = DocxDomUtils.findFirstChildByLocal(el, "rPr")?.takeIf { it.tagName != "w:rPr" }
        val sty = rPr?.let { DocxDomUtils.findFirstChildByLocal(it, "sty") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }.orEmpty()
        val scr = rPr?.let { DocxDomUtils.findFirstChildByLocal(it, "scr") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }.orEmpty()
        val isNormal = sty == "p" || (rPr != null && DocxDomUtils.findFirstChildByLocal(rPr, "nor") != null)
        val wrPr = findFirstChild(el, "w:rPr")
        val isBold = sty == "b" || sty == "bi" || wrPr?.let { findFirstChild(it, "w:b") } != null
        val color = wrPr?.let { findFirstChild(it, "w:color") }?.getAttribute("w:val")?.let(DocxDomUtils::normalizeHexColor)
        val szPt = wrPr?.let { findFirstChild(it, "w:sz") }?.getAttribute("w:val")?.toFloatOrNull()?.div(2f)

        val rawText = buildString {
            for (i in 0 until el.childNodes.length) {
                val c = el.childNodes.item(i) as? Element ?: continue
                when (c.tagName) {
                    "m:t", "w:t", "t" -> append(c.textContent.orEmpty())
                    "w:sym" -> {
                        val font = c.getAttribute("w:font")
                        val code = c.getAttribute("w:char").toIntOrNull(16)
                        if (code != null) {
                            val rawChar = (code and 0xFF).toChar().toString()
                            val mapped = if (font.isNotBlank()) com.example.service.MetafileRenderer.decodeSymbolString(rawChar, font, 2) else ""
                            append(
                                if (mapped != rawChar && mapped.isNotEmpty()) mapped
                                else if (code in 32..0xFFFD && code !in 0xF000..0xF0FF) code.toChar().toString()
                                else com.example.service.MetafileRenderer.decodeSymbolString(rawChar, "Symbol", 2)
                            )
                        }
                    }
                }
            }
        }
        if (rawText.isEmpty()) return ""

        val transformed = applyMathScriptAndMinus(rawText, scr)
        val isFuncName = rawText.trim().lowercase(Locale.US) in UPRIGHT_MATH_FUNCS
        val isItalic = sty == "i" || sty == "bi" || (!isNormal && sty != "b" && !isFuncName)

        val styleStr = buildString {
            if (isBold) append("font-weight:700;")
            if (isItalic && transformed.any { it.isLetter() }) append("font-style:italic;")
            else if (isNormal || isFuncName) append("font-style:normal;")
            if (color != null) append("color:$color;")
            if (szPt != null) append("font-size:${szPt}pt;")
        }
        val escaped = escapeHtml(transformed)
        return if (styleStr.isEmpty()) escaped else "<span style=\"$styleStr\">$escaped</span>"
    }

    private fun applyMathScriptAndMinus(text: String, scr: String): String {
        val normMinus = text
        if (scr.isBlank() || scr == "roman" || scr == "sans-serif") return normMinus
        if (scr != "double-struck") return normMinus
        return buildString(normMinus.length) {
            for (ch in normMinus) {
                append(
                    when (ch) {
                        'C' -> 'ℂ'
                        'H' -> 'ℍ'
                        'N' -> 'ℕ'
                        'P' -> 'ℙ'
                        'Q' -> 'ℚ'
                        'R' -> 'ℝ'
                        'Z' -> 'ℤ'
                        else -> ch
                    }
                )
            }
        }
    }

    private fun renderDelimiter(chr: String, stretch: Boolean): String {
        if (!stretch) {
            return "<span style=\"padding:0 0.5pt;align-self:center;font-size:1.12em;\">${escapeHtml(chr)}</span>"
        }
        val path = when (chr) {
            "{" -> """<path d="M11,1 C6,1 6,8 6,16 L6,41 C6,47 3,50 1,50 C3,50 6,53 6,59 L6,84 C6,92 6,99 11,99" fill="none" stroke="currentColor" stroke-width="1.4" vector-effect="non-scaling-stroke"/>"""
            "}" -> """<path d="M2,1 C7,1 7,8 7,16 L7,41 C7,47 10,50 12,50 C10,50 7,53 7,59 L7,84 C7,92 7,99 2,99" fill="none" stroke="currentColor" stroke-width="1.4" vector-effect="non-scaling-stroke"/>"""
            "(" -> """<path d="M10,2 Q2,50 10,98" fill="none" stroke="currentColor" stroke-width="1.4" vector-effect="non-scaling-stroke"/>"""
            ")" -> """<path d="M3,2 Q11,50 3,98" fill="none" stroke="currentColor" stroke-width="1.4" vector-effect="non-scaling-stroke"/>"""
            "[" -> """<path d="M10,2 L4,2 L4,98 L10,98" fill="none" stroke="currentColor" stroke-width="1.4" vector-effect="non-scaling-stroke"/>"""
            "]" -> """<path d="M3,2 L9,2 L9,98 L3,98" fill="none" stroke="currentColor" stroke-width="1.4" vector-effect="non-scaling-stroke"/>"""
            "|" -> """<line x1="6" y1="2" x2="6" y2="98" stroke="currentColor" stroke-width="1.4" vector-effect="non-scaling-stroke"/>"""
            "‖", "∥" -> """<line x1="4" y1="2" x2="4" y2="98" stroke="currentColor" stroke-width="1.2" vector-effect="non-scaling-stroke"/><line x1="9" y1="2" x2="9" y2="98" stroke="currentColor" stroke-width="1.2" vector-effect="non-scaling-stroke"/>"""
            else -> return "<span style=\"padding:0 1pt;align-self:center;font-size:1.35em;\">${escapeHtml(chr)}</span>"
        }
        return """<span class="omml-delim-chr"><svg viewBox="0 0 13 100" preserveAspectRatio="none" style="width:100%;height:100%;display:block;">$path</svg></span>"""
    }

    fun extractOmmlPlainText(el: Element): String {
        val local = DocxDomUtils.localName(el)
        return when (local) {
            "t" -> el.textContent.orEmpty()
            "f" -> {
                val num = DocxDomUtils.findFirstChildByLocal(el, "num")?.let(::extractOmmlPlainText).orEmpty().trim()
                val den = DocxDomUtils.findFirstChildByLocal(el, "den")?.let(::extractOmmlPlainText).orEmpty().trim()
                "($num)/($den)"
            }
            "sSup" -> {
                val e = DocxDomUtils.findFirstChildByLocal(el, "e")?.let(::extractOmmlPlainText).orEmpty()
                val s = DocxDomUtils.findFirstChildByLocal(el, "sup")?.let(::extractOmmlPlainText).orEmpty()
                "$e^($s)"
            }
            "sSub" -> {
                val e = DocxDomUtils.findFirstChildByLocal(el, "e")?.let(::extractOmmlPlainText).orEmpty()
                val s = DocxDomUtils.findFirstChildByLocal(el, "sub")?.let(::extractOmmlPlainText).orEmpty()
                "${e}_($s)"
            }
            "sSubSup" -> {
                val e = DocxDomUtils.findFirstChildByLocal(el, "e")?.let(::extractOmmlPlainText).orEmpty()
                val sub = DocxDomUtils.findFirstChildByLocal(el, "sub")?.let(::extractOmmlPlainText).orEmpty()
                val sup = DocxDomUtils.findFirstChildByLocal(el, "sup")?.let(::extractOmmlPlainText).orEmpty()
                "${e}_($sub)^($sup)"
            }
            "rad" -> {
                val e = DocxDomUtils.findFirstChildByLocal(el, "e")?.let(::extractOmmlPlainText).orEmpty()
                "√($e)"
            }
            "d" -> {
                val dPr = DocxDomUtils.findFirstChildByLocal(el, "dPr")
                val beg = dPr?.let { DocxDomUtils.findFirstChildByLocal(it, "begChr") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }?.ifEmpty { null } ?: "("
                val end = dPr?.let { DocxDomUtils.findFirstChildByLocal(it, "endChr") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }?.ifEmpty { null } ?: ")"
                val items = DocxDomUtils.findDirectChildrenByLocal(el, "e").joinToString(" | ") { extractOmmlPlainText(it) }
                "$beg$items$end"
            }
            "m" -> DocxDomUtils.findDirectChildrenByLocal(el, "mr").joinToString("; ") { mr ->
                DocxDomUtils.findDirectChildrenByLocal(mr, "e").joinToString(", ") { extractOmmlPlainText(it) }
            }
            "eqArr" -> DocxDomUtils.findDirectChildrenByLocal(el, "e").joinToString("; ") { extractOmmlPlainText(it) }
            "nary" -> {
                val op = DocxDomUtils.findFirstChildByLocal(el, "naryPr")?.let { DocxDomUtils.findFirstChildByLocal(it, "chr") }?.let { DocxDomUtils.attrLocal(it, "m:val", "val") }?.ifEmpty { null } ?: "∫"
                val sub = DocxDomUtils.findFirstChildByLocal(el, "sub")?.let(::extractOmmlPlainText).orEmpty()
                val sup = DocxDomUtils.findFirstChildByLocal(el, "sup")?.let(::extractOmmlPlainText).orEmpty()
                val e = DocxDomUtils.findFirstChildByLocal(el, "e")?.let(::extractOmmlPlainText).orEmpty()
                "$op${if (sub.isNotBlank()) "_$sub" else ""}${if (sup.isNotBlank()) "^$sup" else ""} $e"
            }
            else -> {
                if (local.endsWith("Pr")) return ""
                buildString {
                    for (i in 0 until el.childNodes.length) {
                        val c = el.childNodes.item(i) as? Element ?: continue
                        append(extractOmmlPlainText(c))
                    }
                }
            }
        }
    }
}
