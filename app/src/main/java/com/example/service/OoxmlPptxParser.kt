package com.example.service

import com.example.model.PptxSlide
import com.example.model.SlideFill
import com.example.model.SlideParagraph
import com.example.model.SlidePathCmd
import com.example.model.SlideShapeKind
import com.example.model.SlideStroke
import com.example.model.SlideTableCell
import com.example.model.SlideTextAlign
import com.example.model.SlideTextBody
import com.example.model.SlideTextRun
import com.example.model.SlideVerticalAlign
import com.example.model.SlideVisualElement
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Parses OOXML (.pptx) zip entries into rich [PptxSlide] models including exact slide dimensions,
 * theme colors, master/layout backgrounds and graphics, groups, vector shapes, images, tables,
 * and styled text runs.
 */
object OoxmlPptxParser {

    private const val EMU_PER_PT = 12700f

    private data class RelTarget(
        val id: String,
        val type: String,
        val target: String
    )

    private data class RectEmu(
        val x: Float,
        val y: Float,
        val w: Float,
        val h: Float,
        val rotationDeg: Float = 0f,
        val flipH: Boolean = false,
        val flipV: Boolean = false
    )

    private data class PlaceholderTemplate(
        val xfrm: RectEmu?,
        val defaultFontSizePt: Float?,
        val defaultColorArgb: Int?,
        val defaultBold: Boolean?,
        val defaultAlign: SlideTextAlign?,
        val defaultBullet: String?,
        val defaultVertAlign: SlideVerticalAlign?
    )

    fun parse(entries: Map<String, ByteArray>): List<PptxSlide> {
        val docFactory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }

        fun parseXml(path: String): Document? {
            val bytes = entries[path] ?: return null
            return runCatching {
                docFactory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
            }.getOrNull()
        }

        val presDoc = parseXml("ppt/presentation.xml")
        val presRels = parseRels(entries, "ppt/presentation.xml")

        var slideW = 720f * EMU_PER_PT
        var slideH = 540f * EMU_PER_PT
        val orderedSlidePaths = mutableListOf<String>()

        presDoc?.documentElement?.let { root ->
            firstChildByLocal(root, "sldSz")?.let { sz ->
                val cx = sz.getAttribute("cx").toFloatOrNull()
                val cy = sz.getAttribute("cy").toFloatOrNull()
                if (cx != null && cx > 0f) slideW = cx
                if (cy != null && cy > 0f) slideH = cy
            }
            firstChildByLocal(root, "sldIdLst")?.let { listEl ->
                for (child in childElements(listEl, "sldId")) {
                    val rId = attrAny(child, "r:id", "id")
                    val rel = presRels[rId]
                    if (rel != null) {
                        val resolved = resolvePath("ppt/presentation.xml", rel.target)
                        if (entries.containsKey(resolved)) orderedSlidePaths.add(resolved)
                    }
                }
            }
        }

        if (orderedSlidePaths.isEmpty()) {
            orderedSlidePaths += entries.keys
                .filter { it.matches(Regex("^ppt/slides/slide\\d+\\.xml$")) }
                .sortedBy { it.removePrefix("ppt/slides/slide").removeSuffix(".xml").toIntOrNull() ?: 9999 }
        }
        if (orderedSlidePaths.isEmpty()) {
            throw IllegalStateException("Invalid PPTX: no slides found.")
        }

        val defaultThemePath = presRels.values.firstOrNull {
            it.type.endsWith("/theme", ignoreCase = true)
        }?.let { resolvePath("ppt/presentation.xml", it.target) } ?: "ppt/theme/theme1.xml"
        val defaultThemeColors = parseThemeColors(parseXml(defaultThemePath))

        return orderedSlidePaths.mapIndexed { idx, slidePath ->
            val slideDoc = parseXml(slidePath)
            val slideRels = parseRels(entries, slidePath)

            val layoutPath = slideRels.values.firstOrNull {
                it.type.endsWith("/slideLayout", ignoreCase = true)
            }?.let { resolvePath(slidePath, it.target) }
            val layoutDoc = layoutPath?.let { parseXml(it) }
            val layoutRels = layoutPath?.let { parseRels(entries, it) }.orEmpty()

            val masterPath = layoutPath?.let { lp ->
                layoutRels.values.firstOrNull {
                    it.type.endsWith("/slideMaster", ignoreCase = true)
                }?.let { resolvePath(lp, it.target) }
            }
            val masterDoc = masterPath?.let { parseXml(it) }
            val masterRels = masterPath?.let { parseRels(entries, it) }.orEmpty()

            val themePath = masterPath?.let { mp ->
                masterRels.values.firstOrNull {
                    it.type.endsWith("/theme", ignoreCase = true)
                }?.let { resolvePath(mp, it.target) }
            } ?: defaultThemePath
            val themeColors = parseThemeColors(parseXml(themePath)).ifEmpty { defaultThemeColors }
            val colorMap = parseColorMap(masterDoc?.documentElement, slideDoc?.documentElement, themeColors)

            val masterPlaceholders = collectPlaceholders(masterDoc?.documentElement, colorMap)
            val layoutPlaceholders = collectPlaceholders(layoutDoc?.documentElement, colorMap, masterPlaceholders)

            val showMasterOnLayout = layoutDoc?.documentElement?.getAttribute("showMasterSp") != "0"
            val showMasterOnSlide = slideDoc?.documentElement?.getAttribute("showMasterSp") != "0"

            val background = extractBackground(slideDoc?.documentElement, slidePath, slideRels, entries, colorMap)
                ?: extractBackground(layoutDoc?.documentElement, layoutPath, layoutRels, entries, colorMap)
                ?: extractBackground(masterDoc?.documentElement, masterPath, masterRels, entries, colorMap)
                ?: SlideFill.Solid(COLOR_WHITE)

            val elements = mutableListOf<SlideVisualElement>()
            if (showMasterOnLayout && showMasterOnSlide && masterDoc?.documentElement != null && masterPath != null) {
                extractTreeElements(
                    root = masterDoc.documentElement,
                    docPath = masterPath,
                    rels = masterRels,
                    entries = entries,
                    colorMap = colorMap,
                    slideW = slideW,
                    slideH = slideH,
                    placeholders = emptyMap(),
                    skipPlaceholders = true,
                    out = elements
                )
            }
            if (showMasterOnSlide && layoutDoc?.documentElement != null && layoutPath != null) {
                extractTreeElements(
                    root = layoutDoc.documentElement,
                    docPath = layoutPath,
                    rels = layoutRels,
                    entries = entries,
                    colorMap = colorMap,
                    slideW = slideW,
                    slideH = slideH,
                    placeholders = masterPlaceholders,
                    skipPlaceholders = true,
                    out = elements
                )
            }
            if (slideDoc?.documentElement != null) {
                extractTreeElements(
                    root = slideDoc.documentElement,
                    docPath = slidePath,
                    rels = slideRels,
                    entries = entries,
                    colorMap = colorMap,
                    slideW = slideW,
                    slideH = slideH,
                    placeholders = layoutPlaceholders,
                    skipPlaceholders = false,
                    out = elements
                )
            }

            // Speaker notes
            val notesPath = slideRels.values.firstOrNull {
                it.type.endsWith("/notesSlide", ignoreCase = true)
            }?.let { resolvePath(slidePath, it.target) }
                ?: run {
                    val slideNum = slidePath.removePrefix("ppt/slides/slide").removeSuffix(".xml").toIntOrNull() ?: (idx + 1)
                    "ppt/notesSlides/notesSlide${slideNum}.xml"
                }
            val notes = parseXml(notesPath)?.let { extractPlainLines(it.documentElement).joinToString("\n") }.orEmpty()

            val allTextLines = extractPlainLinesFromElements(elements).ifEmpty {
                slideDoc?.documentElement?.let { extractPlainLines(it) }.orEmpty()
            }

            PptxSlide(
                index = idx + 1,
                title = allTextLines.firstOrNull().orEmpty().ifBlank { "Slide ${idx + 1}" },
                bodyLines = allTextLines.drop(1).filter { it.isNotBlank() },
                notes = notes,
                slideWidthPt = (slideW / EMU_PER_PT).coerceAtLeast(100f),
                slideHeightPt = (slideH / EMU_PER_PT).coerceAtLeast(100f),
                background = background,
                elements = elements
            )
        }
    }

    private fun extractTreeElements(
        root: Element,
        docPath: String,
        rels: Map<String, RelTarget>,
        entries: Map<String, ByteArray>,
        colorMap: Map<String, Int>,
        slideW: Float,
        slideH: Float,
        placeholders: Map<String, PlaceholderTemplate>,
        skipPlaceholders: Boolean,
        out: MutableList<SlideVisualElement>
    ) {
        val cSld = firstChildByLocal(root, "cSld") ?: return
        val spTree = firstChildByLocal(cSld, "spTree") ?: return
        walkSpTree(
            container = spTree,
            docPath = docPath,
            rels = rels,
            entries = entries,
            colorMap = colorMap,
            slideW = slideW,
            slideH = slideH,
            placeholders = placeholders,
            skipPlaceholders = skipPlaceholders,
            groupMap = null,
            out = out
        )
    }

    private data class GroupTransform(
        val parentBox: RectEmu,
        val chOffX: Float,
        val chOffY: Float,
        val chExtW: Float,
        val chExtH: Float
    ) {
        fun map(child: RectEmu): RectEmu {
            val scaleX = if (chExtW > 0f) parentBox.w / chExtW else 1f
            val scaleY = if (chExtH > 0f) parentBox.h / chExtH else 1f
            return RectEmu(
                x = parentBox.x + (child.x - chOffX) * scaleX,
                y = parentBox.y + (child.y - chOffY) * scaleY,
                w = child.w * scaleX,
                h = child.h * scaleY,
                rotationDeg = (child.rotationDeg + parentBox.rotationDeg) % 360f,
                flipH = child.flipH xor parentBox.flipH,
                flipV = child.flipV xor parentBox.flipV
            )
        }
    }

    private fun walkSpTree(
        container: Element,
        docPath: String,
        rels: Map<String, RelTarget>,
        entries: Map<String, ByteArray>,
        colorMap: Map<String, Int>,
        slideW: Float,
        slideH: Float,
        placeholders: Map<String, PlaceholderTemplate>,
        skipPlaceholders: Boolean,
        groupMap: GroupTransform?,
        out: MutableList<SlideVisualElement>
    ) {
        val children = container.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            when (localName(el)) {
                "grpSp" -> {
                    val grpSpPr = firstChildByLocal(el, "grpSpPr")
                    val grpXfrm = grpSpPr?.let { firstChildByLocal(it, "xfrm") }
                    val localBox = grpXfrm?.let { parseXfrm(it) }
                    if (localBox != null && grpXfrm != null) {
                        val mappedParent = groupMap?.map(localBox) ?: localBox
                        val chOff = firstChildByLocal(grpXfrm, "chOff")
                        val chExt = firstChildByLocal(grpXfrm, "chExt")
                        val nextGroup = GroupTransform(
                            parentBox = mappedParent,
                            chOffX = chOff?.getAttribute("x")?.toFloatOrNull() ?: 0f,
                            chOffY = chOff?.getAttribute("y")?.toFloatOrNull() ?: 0f,
                            chExtW = chExt?.getAttribute("cx")?.toFloatOrNull()?.takeIf { it > 0f } ?: mappedParent.w,
                            chExtH = chExt?.getAttribute("cy")?.toFloatOrNull()?.takeIf { it > 0f } ?: mappedParent.h
                        )
                        walkSpTree(el, docPath, rels, entries, colorMap, slideW, slideH, placeholders, skipPlaceholders, nextGroup, out)
                    } else {
                        walkSpTree(el, docPath, rels, entries, colorMap, slideW, slideH, placeholders, skipPlaceholders, groupMap, out)
                    }
                }
                "sp" -> {
                    val isPh = isPlaceholderElement(el)
                    if (skipPlaceholders && isPh) continue
                    parseShapeElement(el, docPath, rels, entries, colorMap, slideW, slideH, placeholders, groupMap)
                        ?.let { out.add(it) }
                }
                "cxnSp" -> {
                    parseConnectorElement(el, colorMap, slideW, slideH, groupMap)?.let { out.add(it) }
                }
                "pic" -> {
                    val isPh = isPlaceholderElement(el)
                    if (skipPlaceholders && isPh) continue
                    parsePictureElement(el, docPath, rels, entries, colorMap, slideW, slideH, placeholders, groupMap)
                        ?.let { out.add(it) }
                }
                "graphicFrame" -> {
                    parseGraphicFrame(el, colorMap, slideW, slideH, groupMap)?.let { out.add(it) }
                }
            }
        }
    }

    private fun parseShapeElement(
        sp: Element,
        docPath: String,
        rels: Map<String, RelTarget>,
        entries: Map<String, ByteArray>,
        colorMap: Map<String, Int>,
        slideW: Float,
        slideH: Float,
        placeholders: Map<String, PlaceholderTemplate>,
        groupMap: GroupTransform?
    ): SlideVisualElement.ShapeElement? {
        val phKey = placeholderKeys(sp)
        val template = phKey.firstNotNullOfOrNull { placeholders[it] }
        val spPr = firstChildByLocal(sp, "spPr")
        val rawXfrm = spPr?.let { firstChildByLocal(it, "xfrm") }?.let { parseXfrm(it) }
            ?: template?.xfrm
            ?: return null
        val box = groupMap?.map(rawXfrm) ?: rawXfrm
        if (box.w <= 0f && box.h <= 0f) return null

        val styleEl = firstChildByLocal(sp, "style")
        val fill = spPr?.let { parseFill(it, docPath, rels, entries, colorMap) }
            ?: styleEl?.let { parseStyleFill(it, colorMap) }
        val stroke = spPr?.let { firstChildByLocal(it, "ln") }?.let { parseLineStroke(it, colorMap) }
            ?: styleEl?.let { parseStyleStroke(it, colorMap) }

        val prstGeom = spPr?.let { firstChildByLocal(it, "prstGeom") }
        val custGeom = spPr?.let { firstChildByLocal(it, "custGeom") }
        val prstName = prstGeom?.getAttribute("prst").orEmpty()
        val (kind, roundRad, customPaths) = if (custGeom != null) {
            Triple(SlideShapeKind.CUSTOM_PATH, 0f, parseCustGeomPaths(custGeom))
        } else {
            mapPresetGeom(prstName, prstGeom)
        }

        val txBody = firstChildByLocal(sp, "txBody")?.let {
            parseTextBody(it, colorMap, template, phKey.firstOrNull())
        }

        // Skip empty invisible boxes
        if (fill == null && stroke == null && (txBody == null || txBody.paragraphs.all { p -> p.runs.all { it.text.isBlank() } })) {
            return null
        }

        return SlideVisualElement.ShapeElement(
            xFrac = box.x / slideW,
            yFrac = box.y / slideH,
            wFrac = box.w / slideW,
            hFrac = box.h / slideH,
            rotationDeg = box.rotationDeg,
            flipH = box.flipH,
            flipV = box.flipV,
            kind = kind,
            roundRadiusFrac = roundRad,
            customPaths = customPaths,
            fill = fill,
            stroke = stroke,
            textBody = txBody
        )
    }

    private fun parseConnectorElement(
        cxnSp: Element,
        colorMap: Map<String, Int>,
        slideW: Float,
        slideH: Float,
        groupMap: GroupTransform?
    ): SlideVisualElement.ShapeElement? {
        val spPr = firstChildByLocal(cxnSp, "spPr") ?: return null
        val rawXfrm = firstChildByLocal(spPr, "xfrm")?.let { parseXfrm(it) } ?: return null
        val box = groupMap?.map(rawXfrm) ?: rawXfrm
        val stroke = firstChildByLocal(spPr, "ln")?.let { parseLineStroke(it, colorMap) }
            ?: firstChildByLocal(cxnSp, "style")?.let { parseStyleStroke(it, colorMap) }
            ?: SlideStroke(colorMap["tx1"] ?: COLOR_BLACK, 1f)
        return SlideVisualElement.ShapeElement(
            xFrac = box.x / slideW,
            yFrac = box.y / slideH,
            wFrac = box.w / slideW,
            hFrac = box.h / slideH,
            rotationDeg = box.rotationDeg,
            flipH = box.flipH,
            flipV = box.flipV,
            kind = SlideShapeKind.LINE,
            stroke = stroke
        )
    }

    private fun parsePictureElement(
        pic: Element,
        docPath: String,
        rels: Map<String, RelTarget>,
        entries: Map<String, ByteArray>,
        colorMap: Map<String, Int>,
        slideW: Float,
        slideH: Float,
        placeholders: Map<String, PlaceholderTemplate>,
        groupMap: GroupTransform?
    ): SlideVisualElement.PictureElement? {
        val phKey = placeholderKeys(pic)
        val template = phKey.firstNotNullOfOrNull { placeholders[it] }
        val spPr = firstChildByLocal(pic, "spPr")
        val rawXfrm = spPr?.let { firstChildByLocal(it, "xfrm") }?.let { parseXfrm(it) }
            ?: template?.xfrm
            ?: return null
        val box = groupMap?.map(rawXfrm) ?: rawXfrm
        if (box.w <= 0f || box.h <= 0f) return null

        val blipFill = firstChildByLocal(pic, "blipFill") ?: return null
        val blip = firstChildByLocal(blipFill, "blip") ?: return null
        val rId = attrAny(blip, "r:embed", "embed", "r:link", "link")
        val rel = rels[rId] ?: return null
        val mediaPath = resolvePath(docPath, rel.target)
        val imgBytes = entries[mediaPath] ?: return null

        val srcRect = firstChildByLocal(blipFill, "srcRect")
        val cL = (srcRect?.getAttribute("l")?.toFloatOrNull() ?: 0f) / 100000f
        val cT = (srcRect?.getAttribute("t")?.toFloatOrNull() ?: 0f) / 100000f
        val cR = (srcRect?.getAttribute("r")?.toFloatOrNull() ?: 0f) / 100000f
        val cB = (srcRect?.getAttribute("b")?.toFloatOrNull() ?: 0f) / 100000f
        val transparentColorArgb = parseBlipTransparentColor(blip, colorMap)
        val stroke = spPr?.let { firstChildByLocal(it, "ln") }?.let { parseLineStroke(it, colorMap) }

        return SlideVisualElement.PictureElement(
            xFrac = box.x / slideW,
            yFrac = box.y / slideH,
            wFrac = box.w / slideW,
            hFrac = box.h / slideH,
            rotationDeg = box.rotationDeg,
            flipH = box.flipH,
            flipV = box.flipV,
            imageBytes = imgBytes,
            cropLeftFrac = cL,
            cropTopFrac = cT,
            cropRightFrac = cR,
            cropBottomFrac = cB,
            stroke = stroke,
            transparentColorArgb = transparentColorArgb
        )
    }

    private fun parseBlipTransparentColor(blip: Element, colorMap: Map<String, Int>): Int? {
        for (clrChange in childElements(blip, "clrChange")) {
            val clrFrom = firstChildByLocal(clrChange, "clrFrom")?.let { extractColorChild(it, colorMap) } ?: continue
            val clrTo = firstChildByLocal(clrChange, "clrTo")?.let { extractColorChild(it, colorMap) }
            if (clrTo != null && ((clrTo ushr 24) and 0xFF) <= 16) {
                return (0xFF shl 24) or (clrFrom and 0x00FFFFFF)
            }
        }
        return null
    }

    private fun parseGraphicFrame(
        frame: Element,
        colorMap: Map<String, Int>,
        slideW: Float,
        slideH: Float,
        groupMap: GroupTransform?
    ): SlideVisualElement.TableElement? {
        val xfrmEl = firstChildByLocal(frame, "xfrm") ?: return null
        val rawXfrm = parseXfrm(xfrmEl) ?: return null
        val box = groupMap?.map(rawXfrm) ?: rawXfrm
        val tbl = findFirstDescendant(frame, "tbl") ?: return null

        val gridCols = firstChildByLocal(tbl, "tblGrid")?.let { grid ->
            childElements(grid, "gridCol").mapNotNull { it.getAttribute("w").toFloatOrNull() }
        }.orEmpty()

        val rowEls = childElements(tbl, "tr")
        val rowHeights = rowEls.map { it.getAttribute("h").toFloatOrNull() ?: 1f }
        val rows = rowEls.map { tr ->
            childElements(tr, "tc").map { tc ->
                val tcPr = firstChildByLocal(tc, "tcPr")
                val cellFill = tcPr?.let { firstChildByLocal(it, "solidFill") }?.let { parseColorNode(it, colorMap) }
                val borderCol = tcPr?.let { firstChildByLocal(it, "lnB") }?.let { parseLineStroke(it, colorMap)?.colorArgb }
                    ?: 0xFFC8CDD4.toInt()
                val txBody = firstChildByLocal(tc, "txBody")
                val paras = txBody?.let { parseTextBody(it, colorMap, null, null)?.paragraphs }.orEmpty()
                SlideTableCell(paragraphs = paras, fillColorArgb = cellFill, borderColorArgb = borderCol)
            }
        }
        if (rows.isEmpty()) return null
        return SlideVisualElement.TableElement(
            xFrac = box.x / slideW,
            yFrac = box.y / slideH,
            wFrac = box.w / slideW,
            hFrac = box.h / slideH,
            rotationDeg = box.rotationDeg,
            flipH = box.flipH,
            flipV = box.flipV,
            rows = rows,
            colWidthsFrac = gridCols,
            rowHeightsFrac = rowHeights
        )
    }

    private fun parseTextBody(
        txBody: Element,
        colorMap: Map<String, Int>,
        template: PlaceholderTemplate?,
        phTypeKey: String?
    ): SlideTextBody? {
        val bodyPr = firstChildByLocal(txBody, "bodyPr")
        val vAlign = when (bodyPr?.getAttribute("anchor")) {
            "ctr" -> SlideVerticalAlign.MIDDLE
            "b" -> SlideVerticalAlign.BOTTOM
            "t" -> SlideVerticalAlign.TOP
            else -> template?.defaultVertAlign ?: SlideVerticalAlign.TOP
        }
        val mL = (bodyPr?.getAttribute("lIns")?.toFloatOrNull() ?: (91440f)) / EMU_PER_PT
        val mT = (bodyPr?.getAttribute("tIns")?.toFloatOrNull() ?: (45720f)) / EMU_PER_PT
        val mR = (bodyPr?.getAttribute("rIns")?.toFloatOrNull() ?: (91440f)) / EMU_PER_PT
        val mB = (bodyPr?.getAttribute("bIns")?.toFloatOrNull() ?: (45720f)) / EMU_PER_PT

        val lstStyle = firstChildByLocal(txBody, "lstStyle")
        val defaultLevelColor = template?.defaultColorArgb ?: colorMap["tx1"] ?: COLOR_BLACK
        val defaultFontSize = template?.defaultFontSizePt ?: when {
            phTypeKey?.contains("ctrTitle", true) == true || phTypeKey?.contains("title", true) == true -> 36f
            phTypeKey?.contains("subTitle", true) == true -> 22f
            else -> 18f
        }
        val defaultBold = template?.defaultBold ?: (phTypeKey?.contains("title", true) == true)

        val pEls = childElements(txBody, "p")
        if (pEls.isEmpty()) return null
        val paragraphs = pEls.map { pEl ->
            val pPr = firstChildByLocal(pEl, "pPr")
            val lvl = pPr?.getAttribute("lvl")?.toIntOrNull()?.coerceIn(0, 8) ?: 0
            val lvlPr = lstStyle?.let { firstChildByLocal(it, "lvl${lvl + 1}pPr") }
            val align = when (pPr?.getAttribute("algn") ?: lvlPr?.getAttribute("algn")) {
                "ctr" -> SlideTextAlign.CENTER
                "r" -> SlideTextAlign.RIGHT
                "just" -> SlideTextAlign.JUSTIFY
                "l" -> SlideTextAlign.LEFT
                else -> template?.defaultAlign ?: SlideTextAlign.LEFT
            }

            val buNone = (pPr?.let { firstChildByLocal(it, "buNone") } != null) ||
                (lvlPr?.let { firstChildByLocal(it, "buNone") } != null)
            val buChar = pPr?.let { firstChildByLocal(it, "buChar") }?.getAttribute("char")
                ?: lvlPr?.let { firstChildByLocal(it, "buChar") }?.getAttribute("char")
            val buAuto = (pPr?.let { firstChildByLocal(it, "buAutoNum") } != null)
            val bullet = when {
                buNone -> null
                !buChar.isNullOrBlank() -> buChar
                buAuto -> "•"
                phTypeKey?.contains("body", true) == true && template?.defaultBullet != null -> template.defaultBullet
                else -> null
            }
            val buColor = pPr?.let { firstChildByLocal(it, "buClr") }?.let { extractColorChild(it, colorMap) }

            val marL = ((pPr?.getAttribute("marL")?.toFloatOrNull() ?: (lvl * 228600f)) / EMU_PER_PT).coerceAtLeast(0f)
            val spBefore = parseSpacingPt(pPr?.let { firstChildByLocal(it, "spcBef") }, defaultFontSize)
            val spAfter = parseSpacingPt(pPr?.let { firstChildByLocal(it, "spcAft") }, defaultFontSize) ?: 3f

            val defRPr = pPr?.let { firstChildByLocal(it, "defRPr") }
                ?: lvlPr?.let { firstChildByLocal(it, "defRPr") }
            val runs = mutableListOf<SlideTextRun>()
            val children = pEl.childNodes
            for (c in 0 until children.length) {
                val child = children.item(c)
                if (child.nodeType != Node.ELEMENT_NODE) continue
                val cEl = child as Element
                when (localName(cEl)) {
                    "r" -> {
                        val rPr = firstChildByLocal(cEl, "rPr") ?: defRPr
                        val text = firstChildByLocal(cEl, "t")?.textContent.orEmpty()
                        if (text.isNotEmpty()) {
                            runs.add(buildTextRun(text, rPr, defRPr, defaultFontSize, defaultLevelColor, defaultBold, colorMap))
                        }
                    }
                    "fld" -> {
                        val rPr = firstChildByLocal(cEl, "rPr") ?: defRPr
                        val text = firstChildByLocal(cEl, "t")?.textContent.orEmpty()
                        if (text.isNotEmpty()) {
                            runs.add(buildTextRun(text, rPr, defRPr, defaultFontSize, defaultLevelColor, defaultBold, colorMap))
                        }
                    }
                    "br" -> {
                        runs.add(SlideTextRun("\n", fontSizePt = defaultFontSize, colorArgb = defaultLevelColor))
                    }
                }
            }
            SlideParagraph(
                runs = runs,
                align = align,
                bullet = bullet,
                bulletColorArgb = buColor,
                indentLevel = lvl,
                marginLeftPt = marL,
                spaceBeforePt = spBefore ?: 0f,
                spaceAfterPt = spAfter
            )
        }
        return SlideTextBody(
            paragraphs = paragraphs,
            verticalAlign = vAlign,
            marginLeftPt = mL,
            marginTopPt = mT,
            marginRightPt = mR,
            marginBottomPt = mB
        )
    }

    private fun buildTextRun(
        text: String,
        rPr: Element?,
        defRPr: Element?,
        defaultSizePt: Float,
        defaultColor: Int,
        defaultBold: Boolean,
        colorMap: Map<String, Int>
    ): SlideTextRun {
        val szAttr = rPr?.getAttribute("sz")?.toFloatOrNull()
            ?: defRPr?.getAttribute("sz")?.toFloatOrNull()
        val fontSizePt = if (szAttr != null && szAttr > 0f) szAttr / 100f else defaultSizePt
        val bAttr = rPr?.getAttribute("b")?.takeIf { it.isNotEmpty() } ?: defRPr?.getAttribute("b")
        val bold = when (bAttr) {
            "1", "true" -> true
            "0", "false" -> false
            else -> defaultBold
        }
        val iAttr = rPr?.getAttribute("i")?.takeIf { it.isNotEmpty() } ?: defRPr?.getAttribute("i")
        val italic = iAttr == "1" || iAttr == "true"
        val uAttr = rPr?.getAttribute("u")?.takeIf { it.isNotEmpty() } ?: defRPr?.getAttribute("u")
        val underline = !uAttr.isNullOrEmpty() && uAttr != "none"

        val colorArgb = rPr?.let { firstChildByLocal(it, "solidFill") }?.let { parseColorNode(it, colorMap) }
            ?: defRPr?.let { firstChildByLocal(it, "solidFill") }?.let { parseColorNode(it, colorMap) }
            ?: defaultColor

        val typeface = rPr?.let { firstChildByLocal(it, "latin") }?.getAttribute("typeface")
            ?: defRPr?.let { firstChildByLocal(it, "latin") }?.getAttribute("typeface")
            ?: "Sans"

        val outerShdw = rPr?.let { firstChildByLocal(it, "effectLst") }?.let { firstChildByLocal(it, "outerShdw") }
            ?: defRPr?.let { firstChildByLocal(it, "effectLst") }?.let { firstChildByLocal(it, "outerShdw") }
        val hasShadow = outerShdw != null
        val shadowColorArgb = outerShdw?.let { extractColorChild(it, colorMap) }

        return SlideTextRun(
            text = text,
            fontSizePt = fontSizePt,
            colorArgb = colorArgb,
            bold = bold,
            italic = italic,
            underline = underline,
            fontFamily = typeface,
            shadow = hasShadow,
            shadowColorArgb = shadowColorArgb
        )
    }

    private fun parseSpacingPt(spcEl: Element?, refSizePt: Float): Float? {
        if (spcEl == null) return null
        firstChildByLocal(spcEl, "spcPts")?.getAttribute("val")?.toFloatOrNull()?.let { return it / 100f }
        firstChildByLocal(spcEl, "spcPct")?.getAttribute("val")?.toFloatOrNull()?.let {
            return (it / 100000f) * refSizePt
        }
        return null
    }

    private fun extractBackground(
        root: Element?,
        docPath: String?,
        rels: Map<String, RelTarget>,
        entries: Map<String, ByteArray>,
        colorMap: Map<String, Int>
    ): SlideFill? {
        if (root == null || docPath == null) return null
        val cSld = firstChildByLocal(root, "cSld") ?: return null
        val bg = firstChildByLocal(cSld, "bg") ?: return null
        firstChildByLocal(bg, "bgPr")?.let { bgPr ->
            return parseFill(bgPr, docPath, rels, entries, colorMap)
        }
        firstChildByLocal(bg, "bgRef")?.let { bgRef ->
            return extractColorChild(bgRef, colorMap)?.let { SlideFill.Solid(it) }
        }
        return null
    }

    private fun parseFill(
        container: Element,
        docPath: String,
        rels: Map<String, RelTarget>,
        entries: Map<String, ByteArray>,
        colorMap: Map<String, Int>
    ): SlideFill? {
        if (firstChildByLocal(container, "noFill") != null) return null
        firstChildByLocal(container, "solidFill")?.let { solid ->
            return parseColorNode(solid, colorMap)?.let { SlideFill.Solid(it) }
        }
        firstChildByLocal(container, "gradFill")?.let { grad ->
            val gsLst = firstChildByLocal(grad, "gsLst") ?: return@let
            val colors = mutableListOf<Int>()
            val stops = mutableListOf<Float>()
            for (gs in childElements(gsLst, "gs")) {
                val pos = (gs.getAttribute("pos").toFloatOrNull() ?: 0f) / 100000f
                val col = extractColorChild(gs, colorMap)
                if (col != null) {
                    colors.add(col)
                    stops.add(pos.coerceIn(0f, 1f))
                }
            }
            if (colors.isNotEmpty()) {
                val lin = firstChildByLocal(grad, "lin")
                val ang = (lin?.getAttribute("ang")?.toFloatOrNull() ?: 5400000f) / 60000f
                return SlideFill.LinearGradient(colors, stops, ang)
            }
        }
        firstChildByLocal(container, "blipFill")?.let { blipFill ->
            val blip = firstChildByLocal(blipFill, "blip") ?: return@let
            val rId = attrAny(blip, "r:embed", "embed")
            val rel = rels[rId] ?: return@let
            val mediaPath = resolvePath(docPath, rel.target)
            entries[mediaPath]?.let { return SlideFill.ImageFill(it) }
        }
        return null
    }

    private fun parseStyleFill(style: Element, colorMap: Map<String, Int>): SlideFill? {
        val fillRef = firstChildByLocal(style, "fillRef") ?: return null
        val idx = fillRef.getAttribute("idx").toIntOrNull() ?: 0
        if (idx == 0) return null
        return extractColorChild(fillRef, colorMap)?.let { SlideFill.Solid(it) }
    }

    private fun parseStyleStroke(style: Element, colorMap: Map<String, Int>): SlideStroke? {
        val lnRef = firstChildByLocal(style, "lnRef") ?: return null
        val idx = lnRef.getAttribute("idx").toIntOrNull() ?: 0
        if (idx == 0) return null
        val col = extractColorChild(lnRef, colorMap) ?: return null
        return SlideStroke(colorArgb = col, widthPt = 1f)
    }

    private fun parseLineStroke(ln: Element, colorMap: Map<String, Int>): SlideStroke? {
        if (firstChildByLocal(ln, "noFill") != null) return null
        val widthPt = ((ln.getAttribute("w").toFloatOrNull() ?: 9525f) / EMU_PER_PT).coerceAtLeast(0.5f)
        val col = firstChildByLocal(ln, "solidFill")?.let { parseColorNode(it, colorMap) }
            ?: firstChildByLocal(ln, "gradFill")?.let { gf ->
                firstChildByLocal(gf, "gsLst")?.let { gsLst ->
                    childElements(gsLst, "gs").firstOrNull()?.let { extractColorChild(it, colorMap) }
                }
            }
            ?: return null
        val prstDash = firstChildByLocal(ln, "prstDash")?.getAttribute("val")
        val dashed = !prstDash.isNullOrBlank() && prstDash != "solid"
        return SlideStroke(colorArgb = col, widthPt = widthPt, dashed = dashed)
    }

    private fun parseXfrm(xfrm: Element): RectEmu? {
        val off = firstChildByLocal(xfrm, "off")
        val ext = firstChildByLocal(xfrm, "ext")
        val x = off?.getAttribute("x")?.toFloatOrNull() ?: return null
        val y = off.getAttribute("y").toFloatOrNull() ?: return null
        val w = ext?.getAttribute("cx")?.toFloatOrNull() ?: return null
        val h = ext.getAttribute("cy").toFloatOrNull() ?: return null
        val rot = (xfrm.getAttribute("rot").toFloatOrNull() ?: 0f) / 60000f
        val flipH = xfrm.getAttribute("flipH") == "1" || xfrm.getAttribute("flipH") == "true"
        val flipV = xfrm.getAttribute("flipV") == "1" || xfrm.getAttribute("flipV") == "true"
        return RectEmu(x, y, w, h, rot, flipH, flipV)
    }

    private fun parseCustGeomPaths(custGeom: Element): List<List<SlidePathCmd>> {
        val pathLst = firstChildByLocal(custGeom, "pathLst") ?: return emptyList()
        val out = mutableListOf<List<SlidePathCmd>>()
        for (p in childElements(pathLst, "path")) {
            val pw = p.getAttribute("w").toFloatOrNull()?.takeIf { it > 0f } ?: 21600f
            val ph = p.getAttribute("h").toFloatOrNull()?.takeIf { it > 0f } ?: 21600f
            val cmds = mutableListOf<SlidePathCmd>()
            val nodes = p.childNodes
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node.nodeType != Node.ELEMENT_NODE) continue
                val el = node as Element
                when (localName(el)) {
                    "moveTo" -> {
                        firstChildByLocal(el, "pt")?.let { pt ->
                            val x = (pt.getAttribute("x").toFloatOrNull() ?: 0f) / pw
                            val y = (pt.getAttribute("y").toFloatOrNull() ?: 0f) / ph
                            cmds.add(SlidePathCmd.MoveTo(x, y))
                        }
                    }
                    "lnTo" -> {
                        firstChildByLocal(el, "pt")?.let { pt ->
                            val x = (pt.getAttribute("x").toFloatOrNull() ?: 0f) / pw
                            val y = (pt.getAttribute("y").toFloatOrNull() ?: 0f) / ph
                            cmds.add(SlidePathCmd.LineTo(x, y))
                        }
                    }
                    "quadBezTo" -> {
                        val pts = childElements(el, "pt")
                        if (pts.size >= 2) {
                            cmds.add(
                                SlidePathCmd.QuadTo(
                                    (pts[0].getAttribute("x").toFloatOrNull() ?: 0f) / pw,
                                    (pts[0].getAttribute("y").toFloatOrNull() ?: 0f) / ph,
                                    (pts[1].getAttribute("x").toFloatOrNull() ?: 0f) / pw,
                                    (pts[1].getAttribute("y").toFloatOrNull() ?: 0f) / ph
                                )
                            )
                        }
                    }
                    "cubicBezTo" -> {
                        val pts = childElements(el, "pt")
                        if (pts.size >= 3) {
                            cmds.add(
                                SlidePathCmd.CubicTo(
                                    (pts[0].getAttribute("x").toFloatOrNull() ?: 0f) / pw,
                                    (pts[0].getAttribute("y").toFloatOrNull() ?: 0f) / ph,
                                    (pts[1].getAttribute("x").toFloatOrNull() ?: 0f) / pw,
                                    (pts[1].getAttribute("y").toFloatOrNull() ?: 0f) / ph,
                                    (pts[2].getAttribute("x").toFloatOrNull() ?: 0f) / pw,
                                    (pts[2].getAttribute("y").toFloatOrNull() ?: 0f) / ph
                                )
                            )
                        }
                    }
                    "close" -> cmds.add(SlidePathCmd.Close)
                }
            }
            if (cmds.isNotEmpty()) out.add(cmds)
        }
        return out
    }

    private fun mapPresetGeom(prst: String, prstGeom: Element?): Triple<SlideShapeKind, Float, List<List<SlidePathCmd>>> {
        val adjVal = prstGeom?.let { firstChildByLocal(it, "avLst") }
            ?.let { childElements(it, "gd").firstOrNull()?.getAttribute("fmla") }
            ?.removePrefix("val ")?.toFloatOrNull()?.let { (it / 100000f).coerceIn(0f, 0.5f) }
        return when (prst) {
            "roundRect", "snip1Rect", "round1Rect", "round2SameRect" ->
                Triple(SlideShapeKind.ROUND_RECT, adjVal ?: 0.14f, emptyList())
            "ellipse" -> Triple(SlideShapeKind.ELLIPSE, 0f, emptyList())
            "line", "straightConnector1", "bentConnector3" -> Triple(SlideShapeKind.LINE, 0f, emptyList())
            "triangle" -> Triple(SlideShapeKind.TRIANGLE, 0f, emptyList())
            "rtTriangle" -> Triple(SlideShapeKind.RIGHT_TRIANGLE, 0f, emptyList())
            "diamond" -> Triple(SlideShapeKind.DIAMOND, 0f, emptyList())
            "rightArrow", "notchedRightArrow" -> Triple(SlideShapeKind.ARROW_RIGHT, 0f, emptyList())
            "leftArrow" -> Triple(SlideShapeKind.ARROW_LEFT, 0f, emptyList())
            "pentagon", "homePlate" -> Triple(SlideShapeKind.PENTAGON, 0f, emptyList())
            "hexagon" -> Triple(SlideShapeKind.HEXAGON, 0f, emptyList())
            "star5", "star4", "star6", "star8" -> Triple(SlideShapeKind.STAR, 0f, emptyList())
            else -> Triple(SlideShapeKind.RECTANGLE, 0f, emptyList())
        }
    }

    private fun parseThemeColors(themeDoc: Document?): Map<String, Int> {
        val root = themeDoc?.documentElement ?: return defaultColorPalette()
        val clrScheme = findFirstDescendant(root, "clrScheme") ?: return defaultColorPalette()
        val map = defaultColorPalette().toMutableMap()
        val children = clrScheme.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            val key = localName(el)
            val color = firstChildByLocal(el, "srgbClr")?.getAttribute("val")?.let { parseHexColor(it) }
                ?: firstChildByLocal(el, "sysClr")?.getAttribute("lastClr")?.let { parseHexColor(it) }
            if (color != null) map[key] = color
        }
        map["bg1"] = map["lt1"] ?: COLOR_WHITE
        map["tx1"] = map["dk1"] ?: COLOR_BLACK
        map["bg2"] = map["lt2"] ?: 0xFFEEECE1.toInt()
        map["tx2"] = map["dk2"] ?: 0xFF1F497D.toInt()
        return map
    }

    private fun parseColorMap(
        masterRoot: Element?,
        slideRoot: Element?,
        themeColors: Map<String, Int>
    ): Map<String, Int> {
        val map = themeColors.toMutableMap()
        val clrMap = masterRoot?.let { firstChildByLocal(it, "clrMap") }
        val ovrMap = slideRoot?.let { firstChildByLocal(it, "clrMapOvr") }
            ?.let { firstChildByLocal(it, "overrideClrMapping") }
        listOfNotNull(clrMap, ovrMap).forEach { el ->
            listOf("bg1", "tx1", "bg2", "tx2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink")
                .forEach { alias ->
                    val target = el.getAttribute(alias)
                    if (target.isNotBlank() && themeColors.containsKey(target)) {
                        map[alias] = themeColors[target]!!
                    }
                }
        }
        return map
    }

    private fun defaultColorPalette(): Map<String, Int> = mapOf(
        "dk1" to COLOR_BLACK,
        "lt1" to COLOR_WHITE,
        "tx1" to COLOR_BLACK,
        "bg1" to COLOR_WHITE,
        "dk2" to 0xFF1F497D.toInt(),
        "lt2" to 0xFFEEECE1.toInt(),
        "tx2" to 0xFF1F497D.toInt(),
        "bg2" to 0xFFEEECE1.toInt(),
        "accent1" to 0xFF4F81BD.toInt(),
        "accent2" to 0xFFC0504D.toInt(),
        "accent3" to 0xFF9BBB59.toInt(),
        "accent4" to 0xFF8064A2.toInt(),
        "accent5" to 0xFF4BACC6.toInt(),
        "accent6" to 0xFFF79646.toInt(),
        "hlink" to 0xFF0000FF.toInt(),
        "folHlink" to 0xFF800080.toInt()
    )

    private fun extractColorChild(parent: Element, colorMap: Map<String, Int>): Int? {
        val nodes = parent.childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n.nodeType != Node.ELEMENT_NODE) continue
            val el = n as Element
            when (localName(el)) {
                "solidFill" -> return parseColorNode(el, colorMap)
                "srgbClr", "schemeClr", "sysClr", "prstClr" -> return evalColorElement(el, colorMap)
            }
        }
        return null
    }

    private fun parseColorNode(solidFill: Element, colorMap: Map<String, Int>): Int? {
        val children = solidFill.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                evalColorElement(n as Element, colorMap)?.let { return it }
            }
        }
        return null
    }

    private fun evalColorElement(el: Element, colorMap: Map<String, Int>): Int? {
        val baseColor = when (localName(el)) {
            "srgbClr" -> parseHexColor(el.getAttribute("val"))
            "schemeClr" -> colorMap[el.getAttribute("val")]
            "sysClr" -> parseHexColor(el.getAttribute("lastClr")) ?: COLOR_BLACK
            "prstClr" -> when (el.getAttribute("val").lowercase()) {
                "black" -> COLOR_BLACK
                "white" -> COLOR_WHITE
                "red" -> 0xFFFF0000.toInt()
                "blue" -> 0xFF0000FF.toInt()
                "green" -> 0xFF008000.toInt()
                "yellow" -> 0xFFFFFF00.toInt()
                else -> 0xFF444444.toInt()
            }
            else -> null
        } ?: return null

        var r = ((baseColor ushr 16) and 0xFF) / 255f
        var g = ((baseColor ushr 8) and 0xFF) / 255f
        var b = (baseColor and 0xFF) / 255f
        var a = ((baseColor ushr 24) and 0xFF) / 255f

        val mods = el.childNodes
        for (i in 0 until mods.length) {
            val n = mods.item(i)
            if (n.nodeType != Node.ELEMENT_NODE) continue
            val mod = n as Element
            val v = (mod.getAttribute("val").toFloatOrNull() ?: continue) / 100000f
            when (localName(mod)) {
                "alpha" -> a = v.coerceIn(0f, 1f)
                "lumMod" -> { r *= v; g *= v; b *= v }
                "lumOff" -> { r += v; g += v; b += v }
                "tint" -> {
                    r = r * v + (1f - v)
                    g = g * v + (1f - v)
                    b = b * v + (1f - v)
                }
                "shade" -> {
                    r *= v; g *= v; b *= v
                }
            }
        }
        val ai = (a.coerceIn(0f, 1f) * 255f).roundToInt() and 0xFF
        val ri = (r.coerceIn(0f, 1f) * 255f).roundToInt() and 0xFF
        val gi = (g.coerceIn(0f, 1f) * 255f).roundToInt() and 0xFF
        val bi = (b.coerceIn(0f, 1f) * 255f).roundToInt() and 0xFF
        return (ai shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    private fun parseHexColor(hex: String?): Int? {
        if (hex.isNullOrBlank()) return null
        val clean = hex.trim().removePrefix("#")
        return runCatching {
            when (clean.length) {
                6 -> (0xFF000000L or clean.toLong(16)).toInt()
                8 -> clean.toLong(16).toInt()
                else -> null
            }
        }.getOrNull()
    }

    private const val COLOR_BLACK = 0xFF000000.toInt()
    private const val COLOR_WHITE = 0xFFFFFFFF.toInt()

    private fun collectPlaceholders(
        root: Element?,
        colorMap: Map<String, Int>,
        fallback: Map<String, PlaceholderTemplate> = emptyMap()
    ): Map<String, PlaceholderTemplate> {
        val map = fallback.toMutableMap()
        if (root == null) return map
        val cSld = firstChildByLocal(root, "cSld") ?: return map
        val spTree = firstChildByLocal(cSld, "spTree") ?: return map
        for (sp in childElements(spTree, "sp") + childElements(spTree, "pic")) {
            val keys = placeholderKeys(sp)
            if (keys.isEmpty()) continue
            val parentFallback = keys.firstNotNullOfOrNull { fallback[it] }
            val xfrm = firstChildByLocal(sp, "spPr")?.let { firstChildByLocal(it, "xfrm") }?.let { parseXfrm(it) }
                ?: parentFallback?.xfrm
            val txBody = firstChildByLocal(sp, "txBody")
            val lstStyle = txBody?.let { firstChildByLocal(it, "lstStyle") }
            val lvl1 = lstStyle?.let { firstChildByLocal(it, "lvl1pPr") }
            val defRPr = lvl1?.let { firstChildByLocal(it, "defRPr") }
            val fontSize = defRPr?.getAttribute("sz")?.toFloatOrNull()?.let { it / 100f } ?: parentFallback?.defaultFontSizePt
            val color = defRPr?.let { firstChildByLocal(it, "solidFill") }?.let { parseColorNode(it, colorMap) }
                ?: parentFallback?.defaultColorArgb
            val bold = when (defRPr?.getAttribute("b")) {
                "1", "true" -> true
                "0", "false" -> false
                else -> parentFallback?.defaultBold
            }
            val align = when (lvl1?.getAttribute("algn")) {
                "ctr" -> SlideTextAlign.CENTER
                "r" -> SlideTextAlign.RIGHT
                "just" -> SlideTextAlign.JUSTIFY
                "l" -> SlideTextAlign.LEFT
                else -> parentFallback?.defaultAlign
            }
            val bullet = when {
                lvl1?.let { firstChildByLocal(it, "buNone") } != null -> null
                lvl1?.let { firstChildByLocal(it, "buChar") } != null ->
                    firstChildByLocal(lvl1, "buChar")?.getAttribute("char")
                else -> parentFallback?.defaultBullet
            }
            val vAlign = when (txBody?.let { firstChildByLocal(it, "bodyPr") }?.getAttribute("anchor")) {
                "ctr" -> SlideVerticalAlign.MIDDLE
                "b" -> SlideVerticalAlign.BOTTOM
                "t" -> SlideVerticalAlign.TOP
                else -> parentFallback?.defaultVertAlign
            }
            val tpl = PlaceholderTemplate(xfrm, fontSize, color, bold, align, bullet, vAlign)
            keys.forEach { map[it] = tpl }
        }
        return map
    }

    private fun isPlaceholderElement(el: Element): Boolean = placeholderKeys(el).isNotEmpty()

    private fun placeholderKeys(el: Element): List<String> {
        val nvPr = firstChildByLocal(el, "nvSpPr")?.let { firstChildByLocal(it, "nvPr") }
            ?: firstChildByLocal(el, "nvPicPr")?.let { firstChildByLocal(it, "nvPr") }
            ?: return emptyList()
        val ph = firstChildByLocal(nvPr, "ph") ?: return emptyList()
        val type = ph.getAttribute("type").ifBlank { "body" }
        val idx = ph.getAttribute("idx")
        return buildList {
            if (idx.isNotBlank()) add("$type:$idx")
            add(type)
            if (idx.isNotBlank()) add("idx:$idx")
        }
    }

    private fun parseRels(entries: Map<String, ByteArray>, partPath: String): Map<String, RelTarget> {
        val dir = partPath.substringBeforeLast('/', "")
        val file = partPath.substringAfterLast('/')
        val relsPath = if (dir.isEmpty()) "_rels/$file.rels" else "$dir/_rels/$file.rels"
        val bytes = entries[relsPath] ?: return emptyMap()
        val doc = runCatching {
            DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
                .newDocumentBuilder()
                .parse(ByteArrayInputStream(bytes))
        }.getOrNull() ?: return emptyMap()

        val map = LinkedHashMap<String, RelTarget>()
        for (rel in childElements(doc.documentElement, "Relationship")) {
            val id = rel.getAttribute("Id")
            val type = rel.getAttribute("Type")
            val target = rel.getAttribute("Target")
            if (id.isNotBlank() && target.isNotBlank()) {
                map[id] = RelTarget(id, type, target)
            }
        }
        return map
    }

    private fun resolvePath(basePart: String, relativeTarget: String): String {
        if (relativeTarget.startsWith("/")) return relativeTarget.removePrefix("/")
        val baseSegments = basePart.substringBeforeLast('/', "").split('/').filter { it.isNotEmpty() }.toMutableList()
        for (seg in relativeTarget.split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (baseSegments.isNotEmpty()) baseSegments.removeAt(baseSegments.lastIndex)
                else -> baseSegments.add(seg)
            }
        }
        return baseSegments.joinToString("/")
    }

    private fun extractPlainLinesFromElements(elements: List<SlideVisualElement>): List<String> {
        val out = mutableListOf<String>()
        for (el in elements) {
            when (el) {
                is SlideVisualElement.ShapeElement -> {
                    el.textBody?.paragraphs?.forEach { p ->
                        val text = p.runs.joinToString("") { it.text }.trim()
                        if (text.isNotEmpty()) out.add(text)
                    }
                }
                is SlideVisualElement.TableElement -> {
                    el.rows.forEach { row ->
                        val line = row.map { cell ->
                            cell.paragraphs.joinToString(" ") { p -> p.runs.joinToString("") { it.text }.trim() }.trim()
                        }.filter { it.isNotEmpty() }.joinToString("  |  ")
                        if (line.isNotEmpty()) out.add(line)
                    }
                }
                is SlideVisualElement.PictureElement -> Unit
            }
        }
        return out
    }

    private fun extractPlainLines(root: Element): List<String> {
        val lines = mutableListOf<String>()
        val nodeList = root.getElementsByTagName("*")
        for (i in 0 until nodeList.length) {
            val el = nodeList.item(i) as? Element ?: continue
            if (localName(el) == "p") {
                val sb = StringBuilder()
                val inner = el.childNodes
                for (j in 0 until inner.length) {
                    val child = inner.item(j) as? Element ?: continue
                    when (localName(child)) {
                        "r", "fld" -> firstChildByLocal(child, "t")?.textContent?.let { sb.append(it) }
                        "br" -> sb.append('\n')
                    }
                }
                val s = sb.toString().trim()
                if (s.isNotEmpty()) lines.add(s)
            }
        }
        return lines
    }

    private fun localName(el: Element): String {
        val n = el.tagName ?: el.nodeName
        return n.substringAfter(':')
    }

    private fun firstChildByLocal(parent: Element, name: String): Element? {
        val nodes = parent.childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && localName(n as Element) == name) return n
        }
        return null
    }

    private fun childElements(parent: Element, name: String): List<Element> {
        val list = mutableListOf<Element>()
        val nodes = parent.childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && localName(n as Element) == name) {
                list.add(n)
            }
        }
        return list
    }

    private fun findFirstDescendant(root: Element, name: String): Element? {
        val nodes = root.getElementsByTagName("*")
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            if (localName(el) == name) return el
        }
        return null
    }

    private fun attrAny(el: Element, vararg keys: String): String {
        for (k in keys) {
            val v = el.getAttribute(k)
            if (!v.isNullOrBlank()) return v
        }
        return ""
    }
}
