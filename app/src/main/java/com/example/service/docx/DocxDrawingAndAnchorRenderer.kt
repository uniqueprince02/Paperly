package com.example.service.docx

import com.example.service.docx.DocxDomUtils.escapeHtml
import com.example.service.docx.DocxDomUtils.findDirectChildren
import com.example.service.docx.DocxDomUtils.findFirstChild
import com.example.service.docx.DocxDomUtils.findFirstDescendant
import com.example.service.docx.DocxDomUtils.normalizeHexColor
import org.w3c.dom.Element
import java.util.Locale

internal data class DocxAnchorContext(
    val relsMap: Map<String, DocxRelInfo>,
    val mediaPipeline: DocxMetafileAndMediaPipeline?,
    val entries: Map<String, ByteArray>,
    val theme: DocxTheme,
    val pageWidthPt: Float,
    val pageHeightPt: Float,
    val printableWidthPt: Float,
    val marginLeftPt: Float,
    val marginRightPt: Float,
    val marginTopPt: Float,
    val inHeaderOrFooter: Boolean = false
)

internal data class DocxRelInfo(
    val target: String,
    val isExternal: Boolean
)

internal object DocxDrawingAndAnchorRenderer {

    fun renderDrawing(
        drawing: Element,
        ctx: DocxAnchorContext,
        txbxRenderer: (Element) -> String
    ): String {
        val anchor = findFirstChild(drawing, "wp:anchor")
        val inline = findFirstChild(drawing, "wp:inline")
        val container = anchor ?: inline ?: drawing

        // Handle Text Box (`wps:wsp` / `w:txbxContent`) or Vector Shape (`wps:wsp` without `a:blip`)
        val blip = findFirstDescendant(container, "a:blip")
        val txbx = findFirstDescendant(container, "w:txbxContent")
        val wsp = findFirstDescendant(container, "wps:wsp")
        val wgp = findFirstDescendant(container, "wpg:wgp")

        if (wgp != null && blip == null) {
            return renderGroupedDrawing(container, anchor, wgp, ctx, txbxRenderer)
        }
        if (blip == null && (txbx != null || wsp != null)) {
            return renderDrawingShapeOrTextBox(container, anchor, wsp, txbx, ctx, txbxRenderer)
        }

        val rId = blip?.getAttribute("r:embed")?.ifBlank { blip.getAttribute("r:link") }
        val rel = rId?.let { ctx.relsMap[it] } ?: return ""
        val media = ctx.mediaPipeline?.resolveTarget(rel.target)
        val extent = findFirstChild(container, "wp:extent") ?: findFirstDescendant(container, "wp:extent")
        val widthPt = extent?.getAttribute("cx")?.toDoubleOrNull()?.div(12700.0)?.toFloat() ?: media?.widthPt
        val heightPt = extent?.getAttribute("cy")?.toDoubleOrNull()?.div(12700.0)?.toFloat() ?: media?.heightPt

        val prstGeom = findFirstDescendant(container, "a:prstGeom")?.getAttribute("prst")
        val isEllipse = prstGeom.equals("ellipse", ignoreCase = true)
        val isRoundRect = prstGeom.equals("roundRect", ignoreCase = true)

        val xfrm = findFirstDescendant(container, "a:xfrm")
        val rotDeg = xfrm?.getAttribute("rot")?.toDoubleOrNull()?.div(60000.0) ?: 0.0
        val flipH = xfrm?.getAttribute("flipH") == "1"
        val flipV = xfrm?.getAttribute("flipV") == "1"

        val placementCss = if (anchor != null) computeAnchorPlacementCss(anchor, widthPt, heightPt, ctx) else ""

        if (media != null && !media.isDecodedImage) {
            val ph = DocxMetafileAndMediaPipeline.neutralImagePlaceholderHtml(widthPt, heightPt)
            return if (placementCss.isNotEmpty()) "<div style=\"$placementCss\">$ph</div>" else ph
        }

        val srcTarget = media?.relativeUrl ?: rel.target
        val imgStyle = buildString {
            append("max-width:100%;display:inline-block;")
            if (placementCss.isNotEmpty()) append(placementCss)
            if (widthPt != null && widthPt > 0f) append("width:${"%.1f".format(Locale.US, widthPt)}pt;")
            if (isEllipse && heightPt != null && heightPt > 0f) {
                append("height:${"%.1f".format(Locale.US, heightPt)}pt;border-radius:50%;object-fit:cover;")
            } else if (heightPt != null && heightPt > 0f && placementCss.contains("position:absolute")) {
                append("height:${"%.1f".format(Locale.US, heightPt)}pt;object-fit:contain;")
            } else {
                append("height:auto;")
                if (isRoundRect) append("border-radius:8px;")
            }
            val transforms = buildList {
                if (rotDeg != 0.0) add("rotate(${"%.1f".format(Locale.US, rotDeg)}deg)")
                if (flipH) add("scaleX(-1)")
                if (flipV) add("scaleY(-1)")
            }
            if (transforms.isNotEmpty()) append("transform:${transforms.joinToString(" ")};")
        }
        return "<img src=\"${escapeHtml(srcTarget)}\" style=\"$imgStyle\" alt=\"\"/>"
    }

    private fun renderGroupedDrawing(
        container: Element,
        anchor: Element?,
        wgp: Element,
        ctx: DocxAnchorContext,
        txbxRenderer: (Element) -> String
    ): String {
        val extent = findFirstChild(container, "wp:extent")
        val widthPt = extent?.getAttribute("cx")?.toDoubleOrNull()?.div(12700.0)?.toFloat() ?: 120f
        val heightPt = extent?.getAttribute("cy")?.toDoubleOrNull()?.div(12700.0)?.toFloat() ?: 60f
        val placement = if (anchor != null) computeAnchorPlacementCss(anchor, widthPt, heightPt, ctx) else "display:inline-block;"
        val sb = StringBuilder()
        sb.append("<div style=\"$placement width:${"%.1f".format(Locale.US, widthPt)}pt;\">")
        for (i in 0 until wgp.childNodes.length) {
            val child = wgp.childNodes.item(i) as? Element ?: continue
            if (child.tagName == "wps:wsp") {
                sb.append(renderDrawingShapeOrTextBox(child, null, child, findFirstDescendant(child, "w:txbxContent"), ctx, txbxRenderer))
            }
        }
        sb.append("</div>")
        return sb.toString()
    }

    private fun renderDrawingShapeOrTextBox(
        container: Element,
        anchor: Element?,
        wsp: Element?,
        txbx: Element?,
        ctx: DocxAnchorContext,
        txbxRenderer: (Element) -> String
    ): String {
        val extent = findFirstChild(container, "wp:extent")
        val spPr = wsp?.let { findFirstChild(it, "wps:spPr") }
        val spExt = spPr?.let { findFirstChild(it, "a:xfrm") }?.let { findFirstChild(it, "a:ext") }
        val widthPt = (extent?.getAttribute("cx") ?: spExt?.getAttribute("cx"))?.toDoubleOrNull()?.div(12700.0)?.toFloat() ?: 140f
        val heightPt = (extent?.getAttribute("cy") ?: spExt?.getAttribute("cy"))?.toDoubleOrNull()?.div(12700.0)?.toFloat() ?: 36f
        val prst = spPr?.let { findFirstChild(it, "a:prstGeom") }?.getAttribute("prst").orEmpty()

        val fillHex = spPr?.let { findFirstChild(it, "a:solidFill") }?.let { resolveDrawingColor(it, ctx.theme) }
        val lnEl = spPr?.let { findFirstChild(it, "a:ln") }
        val lnNoFill = lnEl != null && findFirstChild(lnEl, "a:noFill") != null
        val lnWidthPt = lnEl?.getAttribute("w")?.toDoubleOrNull()?.div(12700.0)?.toFloat()?.coerceIn(0.6f, 6f) ?: 0.8f
        val lnHex = if (!lnNoFill && lnEl != null) {
            findFirstChild(lnEl, "a:solidFill")?.let { resolveDrawingColor(it, ctx.theme) } ?: "#222222"
        } else null

        val placement = if (anchor != null) computeAnchorPlacementCss(anchor, widthPt, heightPt, ctx) else "display:inline-block;vertical-align:middle;"
        val radius = when {
            prst.equals("ellipse", true) -> "border-radius:50%;"
            prst.equals("roundRect", true) -> "border-radius:6pt;"
            else -> ""
        }
        val boxCss = buildString {
            append(placement)
            append("width:${"%.1f".format(Locale.US, widthPt)}pt;min-height:${"%.1f".format(Locale.US, heightPt)}pt;")
            if (fillHex != null) append("background-color:$fillHex;")
            if (lnHex != null) append("border:${"%.1f".format(Locale.US, lnWidthPt)}pt solid $lnHex;")
            append(radius)
            append("padding:2pt 4pt;box-sizing:border-box;")
        }
        val inner = if (txbx != null) txbxRenderer(txbx) else ""
        return "<div style=\"$boxCss\">$inner</div>"
    }

    private fun computeAnchorPlacementCss(
        anchor: Element,
        widthPt: Float?,
        heightPt: Float?,
        ctx: DocxAnchorContext
    ): String {
        val behindDoc = anchor.getAttribute("behindDoc") == "1"
        val hasWrapNone = findFirstChild(anchor, "wp:wrapNone") != null
        val hasWrapSquareOrTight = findFirstChild(anchor, "wp:wrapSquare") != null ||
            findFirstChild(anchor, "wp:wrapTight") != null ||
            findFirstChild(anchor, "wp:wrapThrough") != null
        val hasWrapTopAndBottom = findFirstChild(anchor, "wp:wrapTopAndBottom") != null

        val posH = findFirstChild(anchor, "wp:positionH")
        val relFromH = posH?.getAttribute("relativeFrom")?.lowercase(Locale.US) ?: "margin"
        val alignH = posH?.let { findFirstChild(it, "wp:align") }?.textContent?.trim()?.lowercase(Locale.US)
        val offsetHPt = posH?.let { findFirstChild(it, "wp:posOffset") }?.textContent?.trim()?.toDoubleOrNull()?.div(12700.0)?.toFloat()

        val posV = findFirstChild(anchor, "wp:positionV")
        val alignV = posV?.let { findFirstChild(it, "wp:align") }?.textContent?.trim()?.lowercase(Locale.US)
        val offsetVPt = posV?.let { findFirstChild(it, "wp:posOffset") }?.textContent?.trim()?.toDoubleOrNull()?.div(12700.0)?.toFloat()
        val relFromV = posV?.getAttribute("relativeFrom")?.lowercase(Locale.US) ?: "paragraph"

        // Use absolute overlay positioning when Word specifies wrapNone, behindDoc, or explicit header offsets so centered titles don't wrap around logos
        val shouldAbsolute = hasWrapNone || behindDoc || (ctx.inHeaderOrFooter && offsetHPt != null)
        if (shouldAbsolute) {
            return buildString {
                append("position:absolute;")
                append(if (behindDoc) "z-index:0;" else "z-index:2;")
                when {
                    alignH == "left" -> {
                        val leftVal = if (relFromH == "page") -ctx.marginLeftPt else 0f
                        append("left:${"%.1f".format(Locale.US, leftVal)}pt;")
                    }
                    alignH == "right" -> {
                        val rightVal = if (relFromH == "page") -ctx.marginRightPt else 0f
                        append("right:${"%.1f".format(Locale.US, rightVal)}pt;")
                    }
                    alignH == "center" -> {
                        val leftVal = ((ctx.printableWidthPt - (widthPt ?: 60f)) / 2f).coerceAtLeast(0f)
                        append("left:${"%.1f".format(Locale.US, leftVal)}pt;")
                    }
                    offsetHPt != null -> {
                        val leftVal = if (relFromH == "page") offsetHPt - ctx.marginLeftPt else offsetHPt
                        append("left:${"%.1f".format(Locale.US, leftVal)}pt;")
                    }
                    else -> append("left:0pt;")
                }
                when {
                    alignV == "top" -> append("top:0pt;")
                    alignV == "bottom" && heightPt != null -> append("bottom:0pt;")
                    offsetVPt != null -> {
                        val topVal = when (relFromV) {
                            "page" -> (offsetVPt - (if (ctx.inHeaderOrFooter) ctx.marginTopPt * 0.25f else ctx.marginTopPt)).coerceAtLeast(-20f)
                            else -> offsetVPt.coerceIn(-36f, 260f)
                        }
                        append("top:${"%.1f".format(Locale.US, topVal)}pt;")
                    }
                    else -> append("top:0pt;")
                }
            }
        }

        if (hasWrapTopAndBottom) {
            return when (alignH) {
                "center" -> "display:block;margin:4pt auto;"
                "right" -> "display:block;margin:4pt 0 4pt auto;"
                else -> "display:block;margin:4pt 0;"
            }
        }

        // Standard square/tight text-wrap float
        val side = when {
            alignH == "left" -> "left"
            alignH == "right" -> "right"
            offsetHPt != null -> {
                val thresholdMidPt = if (relFromH == "page") ctx.pageWidthPt * 0.42f else ctx.printableWidthPt * 0.42f
                if (offsetHPt > thresholdMidPt) "right"
                else if (offsetHPt < thresholdMidPt * 0.65f) "left"
                else if (hasWrapSquareOrTight) "left" else null
            }
            else -> null
        }
        return when (side) {
            "left" -> "float:left;margin:0 8pt 4pt 0;"
            "right" -> "float:right;margin:0 0 4pt 8pt;"
            else -> ""
        }
    }

    fun renderVmlPictOrObject(
        node: Element,
        ctx: DocxAnchorContext,
        runPositionHalfPt: Float? = null,
        txbxRenderer: (Element) -> String
    ): String {
        val shapeEl = findFirstChild(node, "v:shape")
            ?: findFirstChild(node, "v:rect")
            ?: findFirstChild(node, "v:oval")
            ?: findFirstChild(node, "v:roundrect")
            ?: findFirstChild(node, "v:line")
        val styleMap = parseCssStyleMap(shapeEl?.getAttribute("style").orEmpty())
        val vWidthPt = parseCssLengthPt(styleMap["width"])
        val vHeightPt = parseCssLengthPt(styleMap["height"])
        val isAbsolute = styleMap["position"].equals("absolute", ignoreCase = true)
        val marginLeftPt = parseCssLengthPt(styleMap["margin-left"]) ?: parseCssLengthPt(styleMap["left"])
        val marginTopPt = parseCssLengthPt(styleMap["margin-top"]) ?: parseCssLengthPt(styleMap["top"])
        val msoPosH = styleMap["mso-position-horizontal"]?.lowercase(Locale.US)

        // Check for VML textbox without image
        val vTextbox = shapeEl?.let { findFirstDescendant(it, "w:txbxContent") }
        val imageData = findFirstDescendant(node, "v:imagedata")

        if (imageData == null && vTextbox != null) {
            val posCss = buildString {
                if (isAbsolute) {
                    append("position:absolute;z-index:2;")
                    if (marginLeftPt != null) append("left:${"%.1f".format(Locale.US, marginLeftPt)}pt;")
                    if (marginTopPt != null) append("top:${"%.1f".format(Locale.US, marginTopPt)}pt;")
                } else append("display:inline-block;")
                if (vWidthPt != null) append("width:${"%.1f".format(Locale.US, vWidthPt)}pt;")
                if (vHeightPt != null) append("min-height:${"%.1f".format(Locale.US, vHeightPt)}pt;")
                val stroked = !shapeEl.getAttribute("stroked").equals("f", true) && !shapeEl.getAttribute("stroked").equals("false", true)
                val strokeCol = normalizeHexColor(shapeEl.getAttribute("strokecolor"))
                if (stroked && strokeCol != null) append("border:1px solid $strokeCol;")
                val fillCol = normalizeHexColor(shapeEl.getAttribute("fillcolor"))
                if (fillCol != null) append("background-color:$fillCol;")
                append("padding:2pt 4pt;")
            }
            return "<div style=\"$posCss\">${txbxRenderer(vTextbox)}</div>"
        }

        if (imageData == null && node.tagName == "w:object") {
            val oleObj = findFirstChild(node, "o:OLEObject")
            val oleRelId = oleObj?.getAttribute("r:id").orEmpty()
            val oleTarget = ctx.relsMap[oleRelId]?.target
            val oleBytes = oleTarget?.let { DocxDomUtils.findEntry(ctx.entries, "word/${it.removePrefix("/")}") }
            val mtefHtml = oleBytes?.let { DocxMetafileAndMediaPipeline.tryRenderOleEquationFallbackHtml(it) }
            if (mtefHtml != null) return mtefHtml
            return ""
        }

        val rId = imageData?.getAttribute("r:id")?.ifBlank { imageData.getAttribute("o:relid") } ?: return ""
        val rel = ctx.relsMap[rId] ?: return ""
        val media = ctx.mediaPipeline?.resolveTarget(rel.target)
        val wPt = vWidthPt ?: media?.widthPt
        val hPt = vHeightPt ?: media?.heightPt

        if (media != null && !media.isDecodedImage) {
            // Try OLE fallback if this was an Equation 3.0 object whose WMF failed on host
            if (node.tagName == "w:object") {
                val oleRelId = findFirstChild(node, "o:OLEObject")?.getAttribute("r:id").orEmpty()
                val oleTarget = ctx.relsMap[oleRelId]?.target
                val oleBytes = oleTarget?.let { DocxDomUtils.findEntry(ctx.entries, "word/${it.removePrefix("/")}") }
                val mtefHtml = oleBytes?.let { DocxMetafileAndMediaPipeline.tryRenderOleEquationFallbackHtml(it) }
                if (mtefHtml != null) return mtefHtml
            }
            return DocxMetafileAndMediaPipeline.neutralImagePlaceholderHtml(wPt, hPt)
        }

        val vAlignCss = when {
            isAbsolute -> {
                val hAlignCss = when (msoPosH) {
                    "right" -> "right:0pt;"
                    "left" -> "left:0pt;"
                    "center" -> "left:${"%.1f".format(Locale.US, ((ctx.printableWidthPt - (wPt ?: 50f)) / 2f).coerceAtLeast(0f))}pt;"
                    else -> if (marginLeftPt != null) "left:${"%.1f".format(Locale.US, marginLeftPt)}pt;" else "left:0pt;"
                }
                val topVal = (marginTopPt ?: 0f).coerceIn(-24f, 300f)
                "position:absolute;z-index:2;$hAlignCss top:${"%.1f".format(Locale.US, topVal)}pt;"
            }
            runPositionHalfPt != null && runPositionHalfPt != 0f -> {
                "vertical-align:${"%.2f".format(Locale.US, runPositionHalfPt / 2f)}pt;"
            }
            else -> "vertical-align:middle;"
        }

        val srcTarget = media?.relativeUrl ?: rel.target
        val styleStr = buildString {
            append("max-width:100%;display:inline-block;")
            append(vAlignCss)
            if (wPt != null && wPt > 0f) append("width:${"%.1f".format(Locale.US, wPt)}pt;")
            if (hPt != null && hPt > 0f) append("height:${"%.1f".format(Locale.US, hPt)}pt;")
            else append("height:auto;")
            val stroke = shapeEl?.getAttribute("stroked")
            val strokeCol = shapeEl?.getAttribute("strokecolor")?.let(::normalizeHexColor)
            if (stroke.equals("t", true) && strokeCol != null) {
                append("border:0.75pt solid $strokeCol;")
            }
        }
        return "<img src=\"${escapeHtml(srcTarget)}\" style=\"$styleStr\" alt=\"\"/>"
    }

    private fun resolveDrawingColor(solidFill: Element, theme: DocxTheme): String? {
        val srgb = findFirstChild(solidFill, "a:srgbClr")
        if (srgb != null) return normalizeHexColor(srgb.getAttribute("val"))
        val scheme = findFirstChild(solidFill, "a:schemeClr") ?: return null
        val key = scheme.getAttribute("val")
        val tint = findFirstChild(scheme, "a:lumMod")?.getAttribute("val")?.toIntOrNull()?.let {
            ((it / 100000.0) * 255).toInt().toString(16)
        }
        return theme.resolveThemeColor(null, key, tint, null)
    }

    private fun parseCssStyleMap(styleAttr: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        for (part in styleAttr.split(';')) {
            val idx = part.indexOf(':')
            if (idx <= 0) continue
            val k = part.substring(0, idx).trim().lowercase(Locale.US)
            val v = part.substring(idx + 1).trim()
            if (k.isNotEmpty() && v.isNotEmpty()) map[k] = v
        }
        return map
    }

    private fun parseCssLengthPt(raw: String?): Float? {
        val s = raw?.trim()?.lowercase(Locale.US) ?: return null
        return when {
            s.endsWith("pt") -> s.removeSuffix("pt").toFloatOrNull()
            s.endsWith("in") -> s.removeSuffix("in").toFloatOrNull()?.times(72f)
            s.endsWith("px") -> s.removeSuffix("px").toFloatOrNull()?.times(0.75f)
            s.endsWith("cm") -> s.removeSuffix("cm").toFloatOrNull()?.times(28.3465f)
            s.endsWith("mm") -> s.removeSuffix("mm").toFloatOrNull()?.times(2.83465f)
            else -> s.toFloatOrNull()
        }
    }
}
