package com.example.service.docx

import com.example.service.docx.DocxDomUtils.attrBool
import com.example.service.docx.DocxDomUtils.findDirectChildren
import com.example.service.docx.DocxDomUtils.findEntry
import com.example.service.docx.DocxDomUtils.findFirstChild
import com.example.service.docx.DocxDomUtils.mapAlignment
import com.example.service.docx.DocxDomUtils.normalizeHexColor
import com.example.service.docx.DocxDomUtils.parseDom
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

internal data class DocxTheme(
    val colors: Map<String, String> = DEFAULT_THEME_COLORS,
    val majorFont: String = "Calibri Light",
    val minorFont: String = "Calibri"
) {
    fun resolveThemeColor(
        directVal: String?,
        themeColorName: String?,
        themeTint: String? = null,
        themeShade: String? = null
    ): String? {
        normalizeHexColor(directVal)?.let { return it }
        val key = themeColorName?.trim()?.lowercase(Locale.US).orEmpty()
        if (key.isBlank()) return null
        val canonicalKey = when (key) {
            "dark1", "text1", "tx1" -> "dk1"
            "light1", "background1", "bg1" -> "lt1"
            "dark2", "text2", "tx2" -> "dk2"
            "light2", "background2", "bg2" -> "lt2"
            "hyperlink" -> "hlink"
            "followedhyperlink" -> "folHlink"
            else -> key
        }
        val baseHex = colors[canonicalKey] ?: DEFAULT_THEME_COLORS[canonicalKey] ?: return null
        return applyTintShade(baseHex, themeTint, themeShade)
    }

    fun resolveThemeFont(themeAttr: String?): String? {
        val attr = themeAttr?.trim()?.lowercase(Locale.US).orEmpty()
        if (attr.isBlank()) return null
        return when {
            attr.startsWith("major") -> majorFont
            attr.startsWith("minor") -> minorFont
            else -> null
        }
    }

    companion object {
        val DEFAULT_THEME_COLORS = mapOf(
            "dk1" to "#000000",
            "lt1" to "#FFFFFF",
            "dk2" to "#44546A",
            "lt2" to "#E7E6E6",
            "accent1" to "#4472C4",
            "accent2" to "#ED7D31",
            "accent3" to "#A5A5A5",
            "accent4" to "#FFC000",
            "accent5" to "#5B9BD5",
            "accent6" to "#70AD47",
            "hlink" to "#0563C1",
            "folhlink" to "#954F72"
        )

        fun applyTintShade(hex: String, tintHex: String?, shadeHex: String?): String {
            val clean = hex.removePrefix("#")
            if (clean.length != 6) return hex
            var r = clean.substring(0, 2).toInt(16).toFloat()
            var g = clean.substring(2, 4).toInt(16).toFloat()
            var b = clean.substring(4, 6).toInt(16).toFloat()

            val tintVal = tintHex?.trim()?.toIntOrNull(16)?.coerceIn(0, 255)
            if (tintVal != null && tintVal < 255) {
                val f = tintVal / 255f
                r = r * f + 255f * (1f - f)
                g = g * f + 255f * (1f - f)
                b = b * f + 255f * (1f - f)
            }
            val shadeVal = shadeHex?.trim()?.toIntOrNull(16)?.coerceIn(0, 255)
            if (shadeVal != null && shadeVal < 255) {
                val f = shadeVal / 255f
                r *= f
                g *= f
                b *= f
            }
            val ri = r.roundToInt().coerceIn(0, 255)
            val gi = g.roundToInt().coerceIn(0, 255)
            val bi = b.roundToInt().coerceIn(0, 255)
            return "#%02X%02X%02X".format(Locale.US, ri, gi, bi)
        }
    }
}

internal data class DocxStyleDef(
    val basedOn: String? = null,
    val styleType: String = "paragraph",
    val fontSizePt: Float? = null,
    val colorHex: String? = null,
    val fontFamilyCss: String? = null,
    val rawFontName: String? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underline: Boolean? = null,
    val underlineStyle: String? = null,
    val underlineColor: String? = null,
    val strike: Boolean? = null,
    val dstrike: Boolean? = null,
    val caps: Boolean? = null,
    val smallCaps: Boolean? = null,
    val charSpacingPt: Float? = null,
    val align: String? = null,
    val spaceBeforePt: Float? = null,
    val spaceAfterPt: Float? = null,
    val lineSpacingPt: Float? = null,
    val lineSpacingMult: Float? = null,
    val contextualSpacing: Boolean? = null,
    val indLeftPt: Float? = null,
    val indRightPt: Float? = null,
    val indFirstLinePt: Float? = null,
    val indHangingPt: Float? = null,
    val keepNext: Boolean? = null,
    val keepLines: Boolean? = null,
    val bottomBorderCss: String? = null,
    val topBorderCss: String? = null,
    val leftBorderCss: String? = null,
    val rightBorderCss: String? = null,
    val bgHex: String? = null,
    val numId: String? = null,
    val ilvl: Int? = null
)

internal data class DocxTableBorderSet(
    val top: String? = null,
    val bottom: String? = null,
    val left: String? = null,
    val right: String? = null,
    val insideH: String? = null,
    val insideV: String? = null
) {
    fun mergeOver(base: DocxTableBorderSet): DocxTableBorderSet = DocxTableBorderSet(
        top = top ?: base.top,
        bottom = bottom ?: base.bottom,
        left = left ?: base.left,
        right = right ?: base.right,
        insideH = insideH ?: base.insideH,
        insideV = insideV ?: base.insideV
    )

    fun hasAnyVisibleBorder(): Boolean = listOf(top, bottom, left, right, insideH, insideV)
        .any { it != null && it != "none" }
}

internal data class DocxTableCondFormat(
    val bgHex: String? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val colorHex: String? = null,
    val fontSizePt: Float? = null,
    val align: String? = null,
    val borders: DocxTableBorderSet = DocxTableBorderSet()
) {
    fun mergeOver(base: DocxTableCondFormat): DocxTableCondFormat = DocxTableCondFormat(
        bgHex = bgHex ?: base.bgHex,
        bold = bold ?: base.bold,
        italic = italic ?: base.italic,
        colorHex = colorHex ?: base.colorHex,
        fontSizePt = fontSizePt ?: base.fontSizePt,
        align = align ?: base.align,
        borders = borders.mergeOver(base.borders)
    )
}

internal data class DocxTableStyleDef(
    val basedOn: String? = null,
    val borders: DocxTableBorderSet = DocxTableBorderSet(),
    val cellMarTopPt: Float? = null,
    val cellMarRightPt: Float? = null,
    val cellMarBottomPt: Float? = null,
    val cellMarLeftPt: Float? = null,
    val tblBgHex: String? = null,
    val tcBgHex: String? = null,
    val condFormats: Map<String, DocxTableCondFormat> = emptyMap()
) {
    val firstRowBgHex: String? get() = condFormats["firstRow"]?.bgHex
    val firstRowBold: Boolean? get() = condFormats["firstRow"]?.bold
    val firstRowColorHex: String? get() = condFormats["firstRow"]?.colorHex
    val firstRowBorders: DocxTableBorderSet get() = condFormats["firstRow"]?.borders ?: DocxTableBorderSet()
}

internal data class ParsedStylesResult(
    val textStyles: Map<String, DocxStyleDef>,
    val tableStyles: Map<String, DocxTableStyleDef>,
    val defaultParagraphStyleId: String? = null,
    val defaultTableStyleId: String? = null
)

internal data class DocxLvlDef(
    val ilvl: Int = 0,
    val numFmt: String = "bullet",
    val lvlText: String = "•",
    val start: Int = 1,
    val suff: String = "tab",
    val indLeftPt: Float? = null,
    val indHangingPt: Float? = null,
    val fontFamily: String? = null,
    val colorHex: String? = null,
    val bold: Boolean? = null
)

internal data class DocxNumberingDef(
    val abstractNums: Map<String, Map<Int, DocxLvlDef>> = emptyMap(),
    val numToAbstract: Map<String, String> = emptyMap(),
    val levelOverrides: Map<String, Map<Int, Int>> = emptyMap() // numId -> (ilvl -> startOverride)
) {
    fun getLvlDef(numId: String, ilvl: Int): DocxLvlDef {
        val absId = numToAbstract[numId] ?: return DocxLvlDef(ilvl = ilvl)
        val levels = abstractNums[absId] ?: return DocxLvlDef(ilvl = ilvl)
        return levels[ilvl] ?: levels[0] ?: DocxLvlDef(ilvl = ilvl)
    }

    fun isBullet(numId: String, ilvl: Int): Boolean {
        val fmt = getLvlDef(numId, ilvl).numFmt
        return fmt.equals("bullet", ignoreCase = true)
    }
}

internal data class EmbeddedFontFace(
    val fontName: String,
    val relativePath: String,
    val weight: String = "normal",
    val style: String = "normal"
)

internal object DocxThemeAndStyleResolver {

    fun parseTheme(entries: Map<String, ByteArray>): DocxTheme {
        val themeBytes = findEntry(entries, "word/theme/theme1.xml")
            ?: entries.entries.firstOrNull {
                val p = it.key.removePrefix("/").lowercase(Locale.US)
                p.startsWith("word/theme/theme") && p.endsWith(".xml")
            }?.value
            ?: return DocxTheme()

        val colorMap = HashMap(DocxTheme.DEFAULT_THEME_COLORS)
        var majorFont = "Calibri Light"
        var minorFont = "Calibri"

        runCatching {
            val root = parseDom(themeBytes).documentElement ?: return@runCatching
            val themeElements = findFirstChild(root, "a:themeElements") ?: root
            findFirstChild(themeElements, "a:clrScheme")?.let { clrScheme ->
                val kids = clrScheme.childNodes
                for (i in 0 until kids.length) {
                    val slot = kids.item(i) as? Element ?: continue
                    val name = slot.tagName.substringAfter(':').lowercase(Locale.US)
                    val srgb = findFirstChild(slot, "a:srgbClr")?.getAttribute("val")
                    val sys = findFirstChild(slot, "a:sysClr")?.getAttribute("lastClr")
                    val hex = normalizeHexColor(srgb ?: sys)
                    if (hex != null) colorMap[name] = hex
                }
            }
            findFirstChild(themeElements, "a:fontScheme")?.let { fs ->
                findFirstChild(fs, "a:majorFont")?.let { mj ->
                    findFirstChild(mj, "a:latin")?.getAttribute("typeface")?.takeIf { it.isNotBlank() }?.let {
                        majorFont = it
                    }
                }
                findFirstChild(fs, "a:minorFont")?.let { mn ->
                    findFirstChild(mn, "a:latin")?.getAttribute("typeface")?.takeIf { it.isNotBlank() }?.let {
                        minorFont = it
                    }
                }
            }
        }
        return DocxTheme(colors = colorMap, majorFont = majorFont, minorFont = minorFont)
    }

    fun resolveColorElement(colorEl: Element?, theme: DocxTheme, valAttr: String = "w:val"): String? {
        if (colorEl == null) return null
        return theme.resolveThemeColor(
            directVal = colorEl.getAttribute(valAttr),
            themeColorName = colorEl.getAttribute("w:themeColor"),
            themeTint = colorEl.getAttribute("w:themeTint"),
            themeShade = colorEl.getAttribute("w:themeShade")
        )
    }

    fun resolveShadingFill(shdEl: Element?, theme: DocxTheme): String? {
        if (shdEl == null) return null
        return theme.resolveThemeColor(
            directVal = shdEl.getAttribute("w:fill"),
            themeColorName = shdEl.getAttribute("w:themeFill"),
            themeTint = shdEl.getAttribute("w:themeFillTint"),
            themeShade = shdEl.getAttribute("w:themeFillShade")
        )
    }

    fun borderToCss(borderEl: Element, theme: DocxTheme): String? {
        val valAttr = borderEl.getAttribute("w:val").trim()
        if (valAttr.equals("none", true) || valAttr.equals("nil", true) || valAttr.isBlank()) return "none"
        val szEighthPt = borderEl.getAttribute("w:sz").toFloatOrNull() ?: 4f
        val px = if (valAttr.equals("double", true)) {
            (szEighthPt / 8f * 2.2f).coerceIn(2.5f, 7f)
        } else {
            (szEighthPt / 8f * 1.33f).coerceIn(1f, 6f)
        }
        val col = theme.resolveThemeColor(
            directVal = borderEl.getAttribute("w:color"),
            themeColorName = borderEl.getAttribute("w:themeColor"),
            themeTint = borderEl.getAttribute("w:themeTint"),
            themeShade = borderEl.getAttribute("w:themeShade")
        ) ?: "#333333"
        val lineStyle = when (valAttr.lowercase(Locale.US)) {
            "dashed", "dashsmallgap", "dotdash", "dotdotdash" -> "dashed"
            "dotted" -> "dotted"
            "double", "triple" -> "double"
            "inset", "outset", "ridge", "groove" -> "solid"
            else -> "solid"
        }
        return "${"%.1f".format(Locale.US, px)}px $lineStyle $col"
    }

    fun parseBordersElement(bordersEl: Element?, theme: DocxTheme): DocxTableBorderSet {
        if (bordersEl == null) return DocxTableBorderSet()
        return DocxTableBorderSet(
            top = findFirstChild(bordersEl, "w:top")?.let { borderToCss(it, theme) },
            bottom = findFirstChild(bordersEl, "w:bottom")?.let { borderToCss(it, theme) },
            left = (findFirstChild(bordersEl, "w:left") ?: findFirstChild(bordersEl, "w:start"))?.let { borderToCss(it, theme) },
            right = (findFirstChild(bordersEl, "w:right") ?: findFirstChild(bordersEl, "w:end"))?.let { borderToCss(it, theme) },
            insideH = findFirstChild(bordersEl, "w:insideH")?.let { borderToCss(it, theme) },
            insideV = findFirstChild(bordersEl, "w:insideV")?.let { borderToCss(it, theme) }
        )
    }

    fun parseStylesAndTables(xmlBytes: ByteArray?, theme: DocxTheme): ParsedStylesResult {
        if (xmlBytes == null) return ParsedStylesResult(emptyMap(), emptyMap())
        val map = mutableMapOf<String, DocxStyleDef>()
        val tableMap = mutableMapOf<String, DocxTableStyleDef>()
        var defaultParaId: String? = null
        var defaultTblId: String? = null

        runCatching {
            val root = parseDom(xmlBytes).documentElement ?: return@runCatching
            findFirstChild(root, "w:docDefaults")?.let { defs ->
                val rPr = findFirstChild(defs, "w:rPrDefault")?.let { findFirstChild(it, "w:rPr") }
                val pPr = findFirstChild(defs, "w:pPrDefault")?.let { findFirstChild(it, "w:pPr") }
                map["__docDefault__"] = extractStyleDef(null, "paragraph", pPr, rPr, theme)
            }
            val kids = root.childNodes
            for (i in 0 until kids.length) {
                val el = kids.item(i) as? Element ?: continue
                if (el.tagName != "w:style") continue
                val id = el.getAttribute("w:styleId")
                if (id.isBlank()) continue
                val styleType = el.getAttribute("w:type").ifBlank { "paragraph" }
                val isDefault = el.getAttribute("w:default") == "1"
                if (isDefault && styleType == "paragraph" && defaultParaId == null) defaultParaId = id
                if (isDefault && styleType == "table" && defaultTblId == null) defaultTblId = id

                val basedOn = findFirstChild(el, "w:basedOn")?.getAttribute("w:val")?.takeIf { it.isNotBlank() }
                val pPr = findFirstChild(el, "w:pPr")
                val rPr = findFirstChild(el, "w:rPr")
                map[id] = extractStyleDef(basedOn, styleType, pPr, rPr, theme)
                if (styleType.equals("table", ignoreCase = true) || findFirstChild(el, "w:tblPr") != null) {
                    tableMap[id] = extractTableStyleDef(el, basedOn, theme)
                }
            }
        }
        return ParsedStylesResult(map, tableMap, defaultParaId, defaultTblId)
    }

    fun extractStyleDef(
        basedOn: String?,
        styleType: String,
        pPr: Element?,
        rPr: Element?,
        theme: DocxTheme
    ): DocxStyleDef {
        val sz = (rPr?.let { findFirstChild(it, "w:sz") } ?: rPr?.let { findFirstChild(it, "w:szCs") })
            ?.getAttribute("w:val")?.toFloatOrNull()?.div(2f)
        val col = resolveColorElement(rPr?.let { findFirstChild(it, "w:color") }, theme)
        val rawFontName = rPr?.let { findFirstChild(it, "w:rFonts") }?.let { resolveFontName(it, theme) }
        val fontFamilyCss = rawFontName?.let(::wordFontToCssStack)
        val bold = attrBool(rPr?.let { findFirstChild(it, "w:b") })
        val italic = attrBool(rPr?.let { findFirstChild(it, "w:i") })
        val uEl = rPr?.let { findFirstChild(it, "w:u") }
        val uVal = uEl?.getAttribute("w:val")?.trim()
        val underline = uVal?.let { it.isNotBlank() && !it.equals("none", ignoreCase = true) }
        val underlineColor = uEl?.let { resolveColorElement(it, theme) }
        val strike = attrBool(rPr?.let { findFirstChild(it, "w:strike") })
        val dstrike = attrBool(rPr?.let { findFirstChild(it, "w:dstrike") })
        val caps = attrBool(rPr?.let { findFirstChild(it, "w:caps") })
        val smallCaps = attrBool(rPr?.let { findFirstChild(it, "w:smallCaps") })
        val charSpacingPt = rPr?.let { findFirstChild(it, "w:spacing") }?.getAttribute("w:val")?.toFloatOrNull()?.div(20f)

        val align = pPr?.let { findFirstChild(it, "w:jc") }?.getAttribute("w:val")?.let(::mapAlignment)
        val spacing = pPr?.let { findFirstChild(it, "w:spacing") }
        val before = spacing?.getAttribute("w:before")?.toFloatOrNull()?.div(20f)
        val after = spacing?.getAttribute("w:after")?.toFloatOrNull()?.div(20f)
        val lineVal = spacing?.getAttribute("w:line")?.toFloatOrNull()
        val lineRule = spacing?.getAttribute("w:lineRule")?.lowercase(Locale.US).orEmpty()
        val lineSpacingPt = if (lineVal != null && (lineRule == "exact" || lineRule == "atleast")) {
            (lineVal / 20f).coerceIn(8f, 96f)
        } else null
        val lineSpacingMult = if (lineVal != null && (lineRule.isBlank() || lineRule == "auto")) {
            (lineVal / 240f).coerceIn(0.85f, 3.0f)
        } else null
        val contextualSpacing = pPr?.let { findFirstChild(it, "w:contextualSpacing") }?.let {
            attrBool(it) ?: true
        }

        val ind = pPr?.let { findFirstChild(it, "w:ind") }
        val indLeft = (ind?.getAttribute("w:left") ?: ind?.getAttribute("w:start"))?.toFloatOrNull()?.div(20f)
        val indRight = (ind?.getAttribute("w:right") ?: ind?.getAttribute("w:end"))?.toFloatOrNull()?.div(20f)
        val indFirst = ind?.getAttribute("w:firstLine")?.toFloatOrNull()?.div(20f)
        val indHanging = ind?.getAttribute("w:hanging")?.toFloatOrNull()?.div(20f)

        val keepNext = pPr?.let { findFirstChild(it, "w:keepNext") }?.let { attrBool(it) ?: true }
        val keepLines = pPr?.let { findFirstChild(it, "w:keepLines") }?.let { attrBool(it) ?: true }

        val pBdr = pPr?.let { findFirstChild(it, "w:pBdr") }
        val bottomBorder = pBdr?.let { findFirstChild(it, "w:bottom") }?.let { borderToCss(it, theme) }
        val topBorder = pBdr?.let { findFirstChild(it, "w:top") }?.let { borderToCss(it, theme) }
        val leftBorder = (pBdr?.let { findFirstChild(it, "w:left") ?: findFirstChild(it, "w:start") })?.let { borderToCss(it, theme) }
        val rightBorder = (pBdr?.let { findFirstChild(it, "w:right") ?: findFirstChild(it, "w:end") })?.let { borderToCss(it, theme) }
        val bgHex = resolveShadingFill(pPr?.let { findFirstChild(it, "w:shd") }, theme)

        val numPr = pPr?.let { findFirstChild(it, "w:numPr") }
        val numId = numPr?.let { findFirstChild(it, "w:numId") }?.getAttribute("w:val")?.takeIf { it.isNotBlank() }
        val ilvl = numPr?.let { findFirstChild(it, "w:ilvl") }?.getAttribute("w:val")?.toIntOrNull()

        return DocxStyleDef(
            basedOn = basedOn,
            styleType = styleType,
            fontSizePt = sz,
            colorHex = col,
            fontFamilyCss = fontFamilyCss,
            rawFontName = rawFontName,
            bold = bold,
            italic = italic,
            underline = underline,
            underlineStyle = uVal,
            underlineColor = underlineColor,
            strike = strike,
            dstrike = dstrike,
            caps = caps,
            smallCaps = smallCaps,
            charSpacingPt = charSpacingPt,
            align = align,
            spaceBeforePt = before,
            spaceAfterPt = after,
            lineSpacingPt = lineSpacingPt,
            lineSpacingMult = lineSpacingMult,
            contextualSpacing = contextualSpacing,
            indLeftPt = indLeft,
            indRightPt = indRight,
            indFirstLinePt = indFirst,
            indHangingPt = indHanging,
            keepNext = keepNext,
            keepLines = keepLines,
            bottomBorderCss = bottomBorder,
            topBorderCss = topBorder,
            leftBorderCss = leftBorder,
            rightBorderCss = rightBorder,
            bgHex = bgHex,
            numId = numId,
            ilvl = ilvl
        )
    }

    private fun extractTableStyleDef(styleEl: Element, basedOn: String?, theme: DocxTheme): DocxTableStyleDef {
        val tblPr = findFirstChild(styleEl, "w:tblPr")
        val tcPr = findFirstChild(styleEl, "w:tcPr")
        val tblBorders = parseBordersElement(tblPr?.let { findFirstChild(it, "w:tblBorders") }, theme)
        val tcBorders = parseBordersElement(tcPr?.let { findFirstChild(it, "w:tcBorders") }, theme)

        val marEl = tblPr?.let { findFirstChild(it, "w:tblCellMar") }
            ?: tcPr?.let { findFirstChild(it, "w:tcMar") }
        val marTop = marEl?.let { findFirstChild(it, "w:top") }?.getAttribute("w:w")?.toFloatOrNull()?.div(20f)
        val marRight = marEl?.let { findFirstChild(it, "w:right") ?: findFirstChild(it, "w:end") }?.getAttribute("w:w")?.toFloatOrNull()?.div(20f)
        val marBottom = marEl?.let { findFirstChild(it, "w:bottom") }?.getAttribute("w:w")?.toFloatOrNull()?.div(20f)
        val marLeft = marEl?.let { findFirstChild(it, "w:left") ?: findFirstChild(it, "w:start") }?.getAttribute("w:w")?.toFloatOrNull()?.div(20f)

        val tblBg = resolveShadingFill(tblPr?.let { findFirstChild(it, "w:shd") }, theme)
        val tcBg = resolveShadingFill(tcPr?.let { findFirstChild(it, "w:shd") }, theme)

        val condFormats = LinkedHashMap<String, DocxTableCondFormat>()
        for (tblStylePr in findDirectChildren(styleEl, "w:tblStylePr")) {
            val type = tblStylePr.getAttribute("w:type").trim()
            if (type.isBlank()) continue
            val cTcPr = findFirstChild(tblStylePr, "w:tcPr")
            val cTblPr = findFirstChild(tblStylePr, "w:tblPr")
            val cRPr = findFirstChild(tblStylePr, "w:rPr")
            val cPPr = findFirstChild(tblStylePr, "w:pPr")
            val bg = resolveShadingFill(cTcPr?.let { findFirstChild(it, "w:shd") }, theme)
                ?: resolveShadingFill(cTblPr?.let { findFirstChild(it, "w:shd") }, theme)
            val cBorders = parseBordersElement(
                cTcPr?.let { findFirstChild(it, "w:tcBorders") }
                    ?: cTblPr?.let { findFirstChild(it, "w:tblBorders") },
                theme
            )
            condFormats[type] = DocxTableCondFormat(
                bgHex = bg,
                bold = attrBool(cRPr?.let { findFirstChild(it, "w:b") }),
                italic = attrBool(cRPr?.let { findFirstChild(it, "w:i") }),
                colorHex = resolveColorElement(cRPr?.let { findFirstChild(it, "w:color") }, theme),
                fontSizePt = cRPr?.let { findFirstChild(it, "w:sz") }?.getAttribute("w:val")?.toFloatOrNull()?.div(2f),
                align = cPPr?.let { findFirstChild(it, "w:jc") }?.getAttribute("w:val")?.let(::mapAlignment),
                borders = cBorders
            )
        }

        val wholeTableBorders = condFormats["wholeTable"]?.borders ?: DocxTableBorderSet()
        return DocxTableStyleDef(
            basedOn = basedOn,
            borders = tcBorders.mergeOver(wholeTableBorders).mergeOver(tblBorders),
            cellMarTopPt = marTop,
            cellMarRightPt = marRight,
            cellMarBottomPt = marBottom,
            cellMarLeftPt = marLeft,
            tblBgHex = tblBg ?: condFormats["wholeTable"]?.bgHex,
            tcBgHex = tcBg,
            condFormats = condFormats
        )
    }

    fun parseNumbering(xmlBytes: ByteArray?, theme: DocxTheme): DocxNumberingDef {
        if (xmlBytes == null) return DocxNumberingDef()
        val absMap = mutableMapOf<String, MutableMap<Int, DocxLvlDef>>()
        val numToAbs = mutableMapOf<String, String>()
        val levelOverrides = mutableMapOf<String, MutableMap<Int, Int>>()
        runCatching {
            val root = parseDom(xmlBytes).documentElement ?: return@runCatching
            for (i in 0 until root.childNodes.length) {
                val el = root.childNodes.item(i) as? Element ?: continue
                when (el.tagName) {
                    "w:abstractNum" -> {
                        val absId = el.getAttribute("w:abstractNumId")
                        val lvls = mutableMapOf<Int, DocxLvlDef>()
                        for (lvl in findDirectChildren(el, "w:lvl")) {
                            val ilvl = lvl.getAttribute("w:ilvl").toIntOrNull() ?: 0
                            val fmt = findFirstChild(lvl, "w:numFmt")?.getAttribute("w:val") ?: "bullet"
                            val rawTxt = findFirstChild(lvl, "w:lvlText")?.getAttribute("w:val") ?: "•"
                            val start = findFirstChild(lvl, "w:start")?.getAttribute("w:val")?.toIntOrNull() ?: 1
                            val suff = findFirstChild(lvl, "w:suff")?.getAttribute("w:val") ?: "tab"
                            val pPr = findFirstChild(lvl, "w:pPr")
                            val ind = pPr?.let { findFirstChild(it, "w:ind") }
                            val indLeft = (ind?.getAttribute("w:left") ?: ind?.getAttribute("w:start"))?.toFloatOrNull()?.div(20f)
                            val indHang = ind?.getAttribute("w:hanging")?.toFloatOrNull()?.div(20f)
                            val rPr = findFirstChild(lvl, "w:rPr")
                            val rFonts = rPr?.let { findFirstChild(it, "w:rFonts") }
                            val fontName = rFonts?.getAttribute("w:ascii")?.ifBlank { rFonts.getAttribute("w:hAnsi") }
                            val mappedTxt = if (fmt == "bullet") mapBulletChar(rawTxt, fontName) else rawTxt
                            lvls[ilvl] = DocxLvlDef(
                                ilvl = ilvl,
                                numFmt = fmt,
                                lvlText = mappedTxt,
                                start = start,
                                suff = suff,
                                indLeftPt = indLeft,
                                indHangingPt = indHang,
                                fontFamily = fontName,
                                colorHex = resolveColorElement(rPr?.let { findFirstChild(it, "w:color") }, theme),
                                bold = attrBool(rPr?.let { findFirstChild(it, "w:b") })
                            )
                        }
                        if (absId.isNotBlank()) absMap[absId] = lvls
                    }
                    "w:num" -> {
                        val numId = el.getAttribute("w:numId")
                        val absId = findFirstChild(el, "w:abstractNumId")?.getAttribute("w:val")
                        if (numId.isNotBlank() && !absId.isNullOrBlank()) {
                            numToAbs[numId] = absId
                            for (ov in findDirectChildren(el, "w:lvlOverride")) {
                                val ilvl = ov.getAttribute("w:ilvl").toIntOrNull() ?: continue
                                val startOv = findFirstChild(ov, "w:startOverride")?.getAttribute("w:val")?.toIntOrNull()
                                if (startOv != null) {
                                    levelOverrides.getOrPut(numId) { mutableMapOf() }[ilvl] = startOv
                                }
                            }
                        }
                    }
                }
            }
        }
        return DocxNumberingDef(absMap, numToAbs, levelOverrides)
    }

    private fun mapBulletChar(raw: String, fontName: String?): String {
        if (raw.isEmpty()) return "•"
        val ch = raw[0].code
        val f = fontName?.lowercase(Locale.US).orEmpty()
        return when {
            ch == 0xF0B7 || ch == 0x2022 || ch == 0xB7 -> "•"
            ch == 0xF0A7 || ch == 0x6E -> if ("wingdings" in f) "▪" else raw
            ch == 0xF076 || ch == 0x76 -> if ("wingdings" in f) "❖" else raw
            ch == 0xF0D8 || ch == 0xD8 -> if ("wingdings" in f) "➢" else raw
            ch == 0xF0FC || ch == 0xFC -> if ("wingdings" in f) "✔" else raw
            ch == 0xF06F || (ch == 0x6F && "courier" in f) -> "◦"
            ch in 0xF020..0xF0FF -> when (ch and 0xFF) {
                0xB7 -> "•"
                0xA7 -> "▪"
                0x76 -> "❖"
                0xD8 -> "➢"
                0xFC -> "✔"
                0x6F -> "◦"
                0x2D -> "–"
                else -> "•"
            }
            else -> raw
        }
    }

    fun formatListOrdinal(value: Int, numFmt: String): String = when (numFmt.lowercase(Locale.US)) {
        "lowerletter" -> toAlpha(value, upper = false)
        "upperletter" -> toAlpha(value, upper = true)
        "lowerroman" -> toRoman(value).lowercase(Locale.US)
        "upperroman" -> toRoman(value)
        "decimalzero" -> if (value in 1..9) "0$value" else value.toString()
        else -> value.toString()
    }

    private fun toAlpha(n: Int, upper: Boolean): String {
        if (n <= 0) return n.toString()
        var v = n
        val sb = StringBuilder()
        while (v > 0) {
            v--
            sb.append(((if (upper) 'A' else 'a').code + (v % 26)).toChar())
            v /= 26
        }
        return sb.reverse().toString()
    }

    private fun toRoman(n: Int): String {
        if (n <= 0 || n >= 4000) return n.toString()
        val vals = intArrayOf(1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1)
        val syms = arrayOf("M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I")
        var rem = n
        val sb = StringBuilder()
        for (i in vals.indices) {
            while (rem >= vals[i]) {
                rem -= vals[i]
                sb.append(syms[i])
            }
        }
        return sb.toString()
    }

    fun resolveFontName(rf: Element, theme: DocxTheme): String? {
        val ascii = rf.getAttribute("w:ascii").takeIf { it.isNotBlank() }
            ?: rf.getAttribute("w:hAnsi").takeIf { it.isNotBlank() }
            ?: rf.getAttribute("w:cs").takeIf { it.isNotBlank() }
            ?: rf.getAttribute("w:eastAsia").takeIf { it.isNotBlank() }
        if (ascii != null) return ascii
        val themeAttr = rf.getAttribute("w:asciiTheme").takeIf { it.isNotBlank() }
            ?: rf.getAttribute("w:hAnsiTheme").takeIf { it.isNotBlank() }
            ?: rf.getAttribute("w:cstheme").takeIf { it.isNotBlank() }
        return theme.resolveThemeFont(themeAttr)
    }

    fun wordFontToCssStack(rawFont: String?): String? {
        val f = rawFont?.trim()?.replace("'", "")?.replace("\"", "")?.takeIf { it.isNotBlank() } ?: return null
        val lower = f.lowercase(Locale.US)
        val metricStack = when {
            "times" in lower -> "'$f','Tinos','Times New Roman',Times,'Caladea',Georgia,serif"
            "cambria" in lower || "georgia" in lower || "garamond" in lower || "palatino" in lower ||
                ("serif" in lower && "sans" !in lower) ->
                "'$f','Caladea','STIX Two Text',Georgia,'Tinos',serif"
            "calibri" in lower -> "'$f','Carlito',Calibri,'Arimo',sans-serif"
            "arial" in lower || "helvetica" in lower || "tahoma" in lower || "verdana" in lower ||
                "segoe" in lower -> "'$f','Arimo',Arial,'Carlito',sans-serif"
            "courier" in lower || "consolas" in lower || "mono" in lower ->
                "'$f','Cousine','JetBrains Mono','Courier New',monospace"
            "kannada" in lower || "tunga" in lower -> "'$f','Noto Sans Kannada',sans-serif"
            "mangal" in lower || "devanagari" in lower || "kokila" in lower -> "'$f','Noto Sans Devanagari',sans-serif"
            else -> "'$f','Carlito','Arimo',sans-serif"
        }
        return metricStack
    }

    /**
     * Extracts and de-obfuscates embedded `.odttf` fonts listed in `word/fontTable.xml` into `mediaDir/fonts/`.
     */
    fun extractEmbeddedFonts(entries: Map<String, ByteArray>, mediaDir: File): List<EmbeddedFontFace> {
        val fontTableBytes = findEntry(entries, "word/fontTable.xml") ?: return emptyList()
        val fontRels = parseFontRels(findEntry(entries, "word/_rels/fontTable.xml.rels"))
        if (fontRels.isEmpty()) return emptyList()

        val out = mutableListOf<EmbeddedFontFace>()
        val fontsDir = File(mediaDir, "fonts").apply { mkdirs() }
        var counter = 0
        runCatching {
            val root = parseDom(fontTableBytes).documentElement ?: return@runCatching
            for (fontEl in findDirectChildren(root, "w:font")) {
                val fontName = fontEl.getAttribute("w:name").trim().takeIf { it.isNotBlank() } ?: continue
                val slots = listOf(
                    Triple("w:embedRegular", "normal", "normal"),
                    Triple("w:embedBold", "bold", "normal"),
                    Triple("w:embedItalic", "normal", "italic"),
                    Triple("w:embedBoldItalic", "bold", "italic")
                )
                for ((tag, weight, style) in slots) {
                    val embEl = findFirstChild(fontEl, tag) ?: continue
                    val rId = embEl.getAttribute("r:id").trim()
                    val fontKey = embEl.getAttribute("w:fontKey").trim()
                    val target = fontRels[rId]?.removePrefix("/") ?: continue
                    val partPath = if (target.startsWith("word/", true)) target else "word/$target"
                    val raw = findEntry(entries, partPath) ?: continue
                    val decoded = if (partPath.endsWith(".odttf", ignoreCase = true) && fontKey.isNotBlank()) {
                        deobfuscateOdttf(raw, fontKey)
                    } else raw
                    if (decoded.size > 32) {
                        val safeName = "emb_${counter++}.ttf"
                        File(fontsDir, safeName).writeBytes(decoded)
                        out.add(EmbeddedFontFace(fontName, "fonts/$safeName", weight, style))
                    }
                }
            }
        }
        return out
    }

    fun deobfuscateOdttf(raw: ByteArray, guidKey: String): ByteArray {
        val hex = guidKey.replace(Regex("[{}\\-\\s]"), "")
        if (hex.length != 32 || raw.size < 32) return raw
        val keyBytes = ByteArray(16) { idx ->
            hex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
        // Try standard OOXML reversed-GUID XOR order; verify SFNT magic
        val candA = raw.copyOf()
        for (i in 0 until 32) {
            candA[i] = (candA[i].toInt() xor keyBytes[15 - (i % 16)].toInt()).toByte()
        }
        if (hasSfntMagic(candA)) return candA

        val candB = raw.copyOf()
        for (i in 0 until 32) {
            candB[i] = (candB[i].toInt() xor keyBytes[i % 16].toInt()).toByte()
        }
        return if (hasSfntMagic(candB)) candB else candA
    }

    private fun hasSfntMagic(b: ByteArray): Boolean {
        if (b.size < 4) return false
        val b0 = b[0].toInt() and 0xFF
        val b1 = b[1].toInt() and 0xFF
        val b2 = b[2].toInt() and 0xFF
        val b3 = b[3].toInt() and 0xFF
        val isTtf = b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00
        val isOtf = b0 == 'O'.code && b1 == 'T'.code && b2 == 'T'.code && b3 == 'O'.code
        val isTtc = b0 == 't'.code && b1 == 't'.code && b2 == 'c'.code && b3 == 'f'.code
        return isTtf || isOtf || isTtc
    }

    private fun parseFontRels(xmlBytes: ByteArray?): Map<String, String> {
        if (xmlBytes == null) return emptyMap()
        val map = mutableMapOf<String, String>()
        runCatching {
            val nodes = parseDom(xmlBytes).getElementsByTagName("Relationship")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val id = el.getAttribute("Id")
                val target = el.getAttribute("Target")
                if (id.isNotBlank() && target.isNotBlank()) map[id] = target
            }
        }
        return map
    }

    fun buildBundledAndEmbeddedFontCss(embeddedFonts: List<EmbeddedFontFace>): String = buildString {
        val bundled = listOf(
            "Carlito" to "carlito.ttf",
            "Tinos" to "tinos.ttf",
            "Arimo" to "arimo.ttf",
            "Caladea" to "caladea.ttf",
            "Cousine" to "cousine.ttf",
            "Noto Sans Math" to "noto_sans_math.ttf",
            "STIX Two Text" to "stix_two_text.ttf",
            "Noto Sans Symbols" to "noto_sans_symbols.ttf",
            "Noto Sans Symbols 2" to "noto_sans_symbols_2.ttf",
            "Noto Sans Devanagari" to "noto_sans_devanagari.ttf",
            "Noto Sans Kannada" to "noto_sans_kannada.ttf"
        )
        for ((family, fileName) in bundled) {
            append("@font-face{font-family:'$family';src:url('https://paperly.assets/fonts/$fileName') format('truetype');font-display:swap;}")
        }
        for (emb in embeddedFonts) {
            val safe = emb.fontName.replace("'", "")
            append("@font-face{font-family:'$safe';font-weight:${emb.weight};font-style:${emb.style};src:url('https://paperly.assets/media/${emb.relativePath}') format('truetype');font-display:swap;}")
        }
    }
}
