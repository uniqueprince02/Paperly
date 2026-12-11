package com.example.service

import com.example.model.AnimationCategory
import com.example.model.AnimationEffect
import com.example.model.AnimationTrigger
import com.example.model.PptxSlide
import com.example.model.PresentationDocument
import com.example.model.PresentationThemeSpec
import com.example.model.PresentationThemes
import com.example.model.SlideBulletKind
import com.example.model.SlideComment
import com.example.model.SlideFill
import com.example.model.SlideLayoutType
import com.example.model.SlideObjectAnimation
import com.example.model.SlideParagraph
import com.example.model.SlidePathCmd
import com.example.model.SlideShapeKind
import com.example.model.SlideStroke
import com.example.model.SlideTableCell
import com.example.model.SlideTextAlign
import com.example.model.SlideTextBody
import com.example.model.SlideTextRun
import com.example.model.SlideTransitionSpec
import com.example.model.SlideTransitionType
import com.example.model.SlideVerticalAlign
import com.example.model.SlideVisualElement
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.StringWriter
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlin.math.roundToInt

/**
 * Parses OOXML (.pptx) zip entries into rich editable [PresentationDocument] & [PptxSlide] models
 * including exact slide dimensions, theme colors/fonts, master/layout backgrounds & chrome,
 * groups, vector/freeform/ink shapes, images, tables, styled text runs, hyperlinks, transitions,
 * animations, comments, speaker notes, and preserved unsupported OOXML nodes.
 */
object OoxmlPptxParser {

    private const val EMU_PER_PT = 12700f

    private data class RelTarget(
        val id: String,
        val type: String,
        val target: String,
        val targetMode: String = ""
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

    private data class ParsedElementWithSpid(
        val spid: String?,
        val element: SlideVisualElement
    )

    fun parse(entries: Map<String, ByteArray>): List<PptxSlide> {
        return parsePresentation(entries).slides
    }

    fun parsePresentation(entries: Map<String, ByteArray>): PresentationDocument {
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
        val defaultThemeDoc = parseXml(defaultThemePath)
        val defaultThemeColors = parseThemeColors(defaultThemeDoc)
        val parsedThemeSpec = parseThemeSpec(defaultThemeDoc, defaultThemeColors)

        val commentAuthors = parseCommentAuthors(parseXml("ppt/commentAuthors.xml"))

        val widthPt = (slideW / EMU_PER_PT).coerceAtLeast(100f)
        val heightPt = (slideH / EMU_PER_PT).coerceAtLeast(100f)

        val parsedSlides = orderedSlidePaths.mapIndexed { idx, slidePath ->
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
            val isHidden = slideDoc?.documentElement?.getAttribute("show") == "0"

            val background = extractBackground(slideDoc?.documentElement, slidePath, slideRels, entries, colorMap)
                ?: extractBackground(layoutDoc?.documentElement, layoutPath, layoutRels, entries, colorMap)
                ?: extractBackground(masterDoc?.documentElement, masterPath, masterRels, entries, colorMap)
                ?: SlideFill.Solid(COLOR_WHITE)

            val masterAndLayoutElements = mutableListOf<SlideVisualElement>()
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
                    out = masterAndLayoutElements,
                    outSpidPairs = null,
                    preservedUnsupported = null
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
                    out = masterAndLayoutElements,
                    outSpidPairs = null,
                    preservedUnsupported = null
                )
            }

            val slideElementsRaw = mutableListOf<ParsedElementWithSpid>()
            val preservedUnsupported = mutableListOf<String>()
            if (slideDoc?.documentElement != null) {
                val directOut = mutableListOf<SlideVisualElement>()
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
                    out = directOut,
                    outSpidPairs = slideElementsRaw,
                    preservedUnsupported = preservedUnsupported
                )
            }

            // Transitions & Animations
            val transition = slideDoc?.documentElement?.let { parseTransition(it) } ?: SlideTransitionSpec()
            val timingEl = slideDoc?.documentElement?.let { firstChildByLocal(it, "timing") }
            val rawTimingXml = timingEl?.let { serializeNodeToXml(it) }
            val animsBySpid = timingEl?.let { parseTimingAnimations(it) }.orEmpty()

            val slideElements = slideElementsRaw.map { pair ->
                val objAnims = pair.spid?.let { animsBySpid[it] }.orEmpty()
                if (objAnims.isEmpty()) pair.element
                else when (val el = pair.element) {
                    is SlideVisualElement.ShapeElement -> el.copy(animations = objAnims)
                    is SlideVisualElement.PictureElement -> el.copy(animations = objAnims)
                    is SlideVisualElement.TableElement -> el.copy(animations = objAnims)
                }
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

            // Comments
            val commentsPath = slideRels.values.firstOrNull {
                it.type.endsWith("/comments", ignoreCase = true)
            }?.let { resolvePath(slidePath, it.target) }
            val comments = commentsPath?.let { cp ->
                parseComments(parseXml(cp), commentAuthors, slideW, slideH)
            }.orEmpty()

            val allTextLines = extractPlainLinesFromElements(slideElements).ifEmpty {
                extractPlainLinesFromElements(masterAndLayoutElements)
            }.ifEmpty {
                slideDoc?.documentElement?.let { extractPlainLines(it) }.orEmpty()
            }

            val inferredLayout = inferLayoutType(layoutDoc?.documentElement, slideElements)

            PptxSlide(
                index = idx + 1,
                title = allTextLines.firstOrNull().orEmpty().ifBlank { "Slide ${idx + 1}" },
                bodyLines = allTextLines.drop(1).filter { it.isNotBlank() },
                notes = notes,
                slideWidthPt = widthPt,
                slideHeightPt = heightPt,
                background = background,
                elements = slideElements,
                masterElements = masterAndLayoutElements,
                layoutType = inferredLayout,
                isHidden = isHidden,
                transition = transition,
                comments = comments,
                sourceSlidePath = slidePath,
                preservedUnsupportedNodes = preservedUnsupported,
                rawTimingXml = rawTimingXml,
                showMasterShapes = showMasterOnSlide
            )
        }

        return PresentationDocument(
            slides = parsedSlides,
            slideWidthPt = widthPt,
            slideHeightPt = heightPt,
            theme = parsedThemeSpec,
            originalEntries = LinkedHashMap(entries),
            sourceFormat = "pptx"
        )
    }

    private fun inferLayoutType(layoutRoot: Element?, elements: List<SlideVisualElement>): SlideLayoutType {
        val cSldName = layoutRoot?.let { firstChildByLocal(it, "cSld")?.getAttribute("name") }.orEmpty().lowercase()
        return when {
            "title slide" in cSldName -> SlideLayoutType.TITLE_SLIDE
            "two content" in cSldName -> SlideLayoutType.TWO_CONTENT
            "comparison" in cSldName -> SlideLayoutType.COMPARISON
            "section header" in cSldName -> SlideLayoutType.SECTION_HEADER
            "title only" in cSldName -> SlideLayoutType.TITLE_ONLY
            "content with caption" in cSldName -> SlideLayoutType.CONTENT_WITH_CAPTION
            "picture with caption" in cSldName -> SlideLayoutType.PICTURE_WITH_CAPTION
            "title and content" in cSldName -> SlideLayoutType.TITLE_AND_CONTENT
            "blank" in cSldName -> SlideLayoutType.BLANK
            elements.any { it.placeholderType == "ctrTitle" } -> SlideLayoutType.TITLE_SLIDE
            elements.any { it.placeholderType == "title" } -> SlideLayoutType.TITLE_AND_CONTENT
            else -> SlideLayoutType.BLANK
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
        out: MutableList<SlideVisualElement>,
        outSpidPairs: MutableList<ParsedElementWithSpid>?,
        preservedUnsupported: MutableList<String>?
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
            out = out,
            outSpidPairs = outSpidPairs,
            preservedUnsupported = preservedUnsupported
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
        out: MutableList<SlideVisualElement>,
        outSpidPairs: MutableList<ParsedElementWithSpid>?,
        preservedUnsupported: MutableList<String>?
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
                        walkSpTree(
                            el, docPath, rels, entries, colorMap, slideW, slideH,
                            placeholders, skipPlaceholders, nextGroup, out, outSpidPairs, preservedUnsupported
                        )
                    } else {
                        walkSpTree(
                            el, docPath, rels, entries, colorMap, slideW, slideH,
                            placeholders, skipPlaceholders, groupMap, out, outSpidPairs, preservedUnsupported
                        )
                    }
                }
                "sp" -> {
                    val isPh = isPlaceholderElement(el)
                    if (skipPlaceholders && isPh) continue
                    val spid = extractShapeId(el)
                    parseShapeElement(el, docPath, rels, entries, colorMap, slideW, slideH, placeholders, groupMap)
                        ?.let {
                            out.add(it)
                            outSpidPairs?.add(ParsedElementWithSpid(spid, it))
                        }
                }
                "cxnSp" -> {
                    val spid = extractShapeId(el)
                    parseConnectorElement(el, rels, colorMap, slideW, slideH, groupMap)?.let {
                        out.add(it)
                        outSpidPairs?.add(ParsedElementWithSpid(spid, it))
                    }
                }
                "pic" -> {
                    val isPh = isPlaceholderElement(el)
                    if (skipPlaceholders && isPh) continue
                    val spid = extractShapeId(el)
                    parsePictureElement(el, docPath, rels, entries, colorMap, slideW, slideH, placeholders, groupMap)
                        ?.let {
                            out.add(it)
                            outSpidPairs?.add(ParsedElementWithSpid(spid, it))
                        }
                }
                "graphicFrame" -> {
                    val spid = extractShapeId(el)
                    val parsedTable = parseGraphicFrame(el, rels, colorMap, slideW, slideH, groupMap)
                    if (parsedTable != null) {
                        out.add(parsedTable)
                        outSpidPairs?.add(ParsedElementWithSpid(spid, parsedTable))
                    } else if (preservedUnsupported != null) {
                        // Preserve charts / SmartArt / diagrams on save
                        serializeNodeToXml(el)?.let { preservedUnsupported.add(it) }
                    }
                }
                "contentPart", "oleObj", "AlternateContent" -> {
                    if (preservedUnsupported != null) {
                        serializeNodeToXml(el)?.let { preservedUnsupported.add(it) }
                    }
                }
            }
        }
    }

    private fun extractShapeId(el: Element): String? {
        val nv = firstChildByLocal(el, "nvSpPr")
            ?: firstChildByLocal(el, "nvPicPr")
            ?: firstChildByLocal(el, "nvCxnSpPr")
            ?: firstChildByLocal(el, "nvGraphicFramePr")
            ?: return null
        val cNvPr = firstChildByLocal(nv, "cNvPr") ?: return null
        return cNvPr.getAttribute("id").takeIf { it.isNotBlank() }
    }

    private fun extractCommonMeta(el: Element, rels: Map<String, RelTarget>): Triple<String, String?, String> {
        val nv = firstChildByLocal(el, "nvSpPr")
            ?: firstChildByLocal(el, "nvPicPr")
            ?: firstChildByLocal(el, "nvCxnSpPr")
            ?: firstChildByLocal(el, "nvGraphicFramePr")
        val cNvPr = nv?.let { firstChildByLocal(it, "cNvPr") }
        val name = cNvPr?.getAttribute("name").orEmpty()
        val descr = cNvPr?.getAttribute("descr").orEmpty()
        val hlink = cNvPr?.let { firstChildByLocal(it, "hlinkClick") }
        val hlinkRelId = hlink?.let { attrAny(it, "r:id", "id") }
        val url = hlinkRelId?.takeIf { it.isNotBlank() }?.let { rels[it]?.target }
        return Triple(name, url, descr)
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
            parseTextBody(it, rels, colorMap, template, phKey.firstOrNull())
        }

        // Skip empty invisible boxes
        if (fill == null && stroke == null && (txBody == null || txBody.paragraphs.all { p -> p.runs.all { it.text.isBlank() } })) {
            return null
        }

        val (shapeName, hlinkUrl, descr) = extractCommonMeta(sp, rels)
        val isInk = shapeName.startsWith("PaperlyInk", ignoreCase = true) ||
            descr == "paperly-ink" ||
            (kind == SlideShapeKind.CUSTOM_PATH && fill == null && stroke != null && txBody == null)

        val opacity = parseAlphaFromContainer(spPr)

        return SlideVisualElement.ShapeElement(
            id = "el_${UUID.randomUUID()}",
            xFrac = box.x / slideW,
            yFrac = box.y / slideH,
            wFrac = box.w / slideW,
            hFrac = box.h / slideH,
            rotationDeg = box.rotationDeg,
            flipH = box.flipH,
            flipV = box.flipV,
            opacity = opacity,
            hyperlinkUrl = hlinkUrl,
            altText = descr,
            placeholderType = phKey.firstOrNull(),
            kind = kind,
            roundRadiusFrac = roundRad,
            customPaths = customPaths,
            fill = fill,
            stroke = stroke,
            textBody = txBody,
            isInkStroke = isInk
        )
    }

    private fun parseConnectorElement(
        cxnSp: Element,
        rels: Map<String, RelTarget>,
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
        val (_, hlinkUrl, descr) = extractCommonMeta(cxnSp, rels)
        return SlideVisualElement.ShapeElement(
            id = "el_${UUID.randomUUID()}",
            xFrac = box.x / slideW,
            yFrac = box.y / slideH,
            wFrac = box.w / slideW,
            hFrac = box.h / slideH,
            rotationDeg = box.rotationDeg,
            flipH = box.flipH,
            flipV = box.flipV,
            hyperlinkUrl = hlinkUrl,
            altText = descr,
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
        val (_, hlinkUrl, descr) = extractCommonMeta(pic, rels)
        val alphaMod = firstChildByLocal(blip, "alphaModFix")?.getAttribute("amt")?.toFloatOrNull()?.let {
            (it / 100000f).coerceIn(0.05f, 1f)
        } ?: 1f

        return SlideVisualElement.PictureElement(
            id = "el_${UUID.randomUUID()}",
            xFrac = box.x / slideW,
            yFrac = box.y / slideH,
            wFrac = box.w / slideW,
            hFrac = box.h / slideH,
            rotationDeg = box.rotationDeg,
            flipH = box.flipH,
            flipV = box.flipV,
            opacity = alphaMod,
            hyperlinkUrl = hlinkUrl,
            altText = descr,
            placeholderType = phKey.firstOrNull(),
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
        rels: Map<String, RelTarget>,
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
                val borderStroke = tcPr?.let { firstChildByLocal(it, "lnB") }?.let { parseLineStroke(it, colorMap) }
                val borderCol = borderStroke?.colorArgb ?: 0xFFC8CDD4.toInt()
                val borderW = borderStroke?.widthPt ?: 0.75f
                val vAlign = when (tcPr?.getAttribute("anchor")) {
                    "t" -> SlideVerticalAlign.TOP
                    "b" -> SlideVerticalAlign.BOTTOM
                    else -> SlideVerticalAlign.MIDDLE
                }
                val txBody = firstChildByLocal(tc, "txBody")
                val paras = txBody?.let { parseTextBody(it, rels, colorMap, null, null)?.paragraphs }.orEmpty()
                SlideTableCell(
                    paragraphs = paras,
                    fillColorArgb = cellFill,
                    borderColorArgb = borderCol,
                    borderWidthPt = borderW,
                    verticalAlign = vAlign
                )
            }
        }
        if (rows.isEmpty()) return null
        val (_, hlinkUrl, descr) = extractCommonMeta(frame, rels)
        return SlideVisualElement.TableElement(
            id = "el_${UUID.randomUUID()}",
            xFrac = box.x / slideW,
            yFrac = box.y / slideH,
            wFrac = box.w / slideW,
            hFrac = box.h / slideH,
            rotationDeg = box.rotationDeg,
            flipH = box.flipH,
            flipV = box.flipV,
            hyperlinkUrl = hlinkUrl,
            altText = descr,
            rows = rows,
            colWidthsFrac = gridCols,
            rowHeightsFrac = rowHeights
        )
    }

    private fun parseTextBody(
        txBody: Element,
        rels: Map<String, RelTarget>,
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
        val wrapAttr = bodyPr?.getAttribute("wrap")
        val wordWrap = wrapAttr != "none"
        val mL = (bodyPr?.getAttribute("lIns")?.toFloatOrNull() ?: 91440f) / EMU_PER_PT
        val mT = (bodyPr?.getAttribute("tIns")?.toFloatOrNull() ?: 45720f) / EMU_PER_PT
        val mR = (bodyPr?.getAttribute("rIns")?.toFloatOrNull() ?: 91440f) / EMU_PER_PT
        val mB = (bodyPr?.getAttribute("bIns")?.toFloatOrNull() ?: 45720f) / EMU_PER_PT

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
        val paragraphs = pEls.mapIndexed { _, pEl ->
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
            val buAutoEl = pPr?.let { firstChildByLocal(it, "buAutoNum") }
                ?: lvlPr?.let { firstChildByLocal(it, "buAutoNum") }
            val buStartAt = buAutoEl?.getAttribute("startAt")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val bulletKind = when {
                buNone -> SlideBulletKind.NONE
                buAutoEl != null -> SlideBulletKind.NUMBERED
                !buChar.isNullOrBlank() -> SlideBulletKind.BULLET
                phTypeKey?.contains("body", true) == true && template?.defaultBullet != null -> SlideBulletKind.BULLET
                else -> SlideBulletKind.NONE
            }
            val bullet = when (bulletKind) {
                SlideBulletKind.NONE -> null
                SlideBulletKind.BULLET -> buChar?.ifBlank { "•" } ?: template?.defaultBullet ?: "•"
                SlideBulletKind.NUMBERED -> "$buStartAt."
            }
            val buColor = pPr?.let { firstChildByLocal(it, "buClr") }?.let { extractColorChild(it, colorMap) }

            val marL = ((pPr?.getAttribute("marL")?.toFloatOrNull() ?: (lvl * 228600f)) / EMU_PER_PT).coerceAtLeast(0f)
            val indentPt = (pPr?.getAttribute("indent")?.toFloatOrNull() ?: 0f) / EMU_PER_PT
            val spBefore = parseSpacingPt(pPr?.let { firstChildByLocal(it, "spcBef") }, defaultFontSize)
            val spAfter = parseSpacingPt(pPr?.let { firstChildByLocal(it, "spcAft") }, defaultFontSize) ?: 3f
            val lineSpc = parseLineSpacingMult(pPr?.let { firstChildByLocal(it, "lnSpc") }) ?: 1.15f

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
                bulletKind = bulletKind,
                bulletNumberStart = buStartAt,
                bulletColorArgb = buColor,
                indentLevel = lvl,
                marginLeftPt = marL,
                indentPt = indentPt,
                spaceBeforePt = spBefore ?: 0f,
                spaceAfterPt = spAfter,
                lineSpacingMult = lineSpc
            )
        }
        return SlideTextBody(
            paragraphs = paragraphs,
            verticalAlign = vAlign,
            marginLeftPt = mL,
            marginTopPt = mT,
            marginRightPt = mR,
            marginBottomPt = mB,
            wordWrap = wordWrap
        )
    }

    private fun parseLineSpacingMult(lnSpcEl: Element?): Float? {
        if (lnSpcEl == null) return null
        val pct = firstChildByLocal(lnSpcEl, "spcPct")?.getAttribute("val")?.toFloatOrNull()
        if (pct != null && pct > 0f) return (pct / 100000f).coerceIn(0.8f, 3.0f)
        return null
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
        val strikeAttr = rPr?.getAttribute("strike")?.takeIf { it.isNotEmpty() } ?: defRPr?.getAttribute("strike")
        val strikethrough = !strikeAttr.isNullOrEmpty() && strikeAttr != "noStrike" && strikeAttr != "none"
        val baselineOffset = (rPr?.getAttribute("baseline")?.takeIf { it.isNotEmpty() } ?: defRPr?.getAttribute("baseline"))
            ?.toIntOrNull() ?: 0

        val colorArgb = rPr?.let { firstChildByLocal(it, "solidFill") }?.let { parseColorNode(it, colorMap) }
            ?: defRPr?.let { firstChildByLocal(it, "solidFill") }?.let { parseColorNode(it, colorMap) }
            ?: defaultColor

        val highlightArgb = rPr?.let { firstChildByLocal(it, "highlight") }?.let { extractColorChild(it, colorMap) }
            ?: defRPr?.let { firstChildByLocal(it, "highlight") }?.let { extractColorChild(it, colorMap) }

        val typeface = rPr?.let { firstChildByLocal(it, "latin") }?.getAttribute("typeface")
            ?: defRPr?.let { firstChildByLocal(it, "latin") }?.getAttribute("typeface")
            ?: "Sans"

        val outerShdw = rPr?.let { firstChildByLocal(it, "effectLst") }?.let { firstChildByLocal(it, "outerShdw") }
            ?: defRPr?.let { firstChildByLocal(it, "effectLst") }?.let { firstChildByLocal(it, "outerShdw") }
        val hasShadow = outerShdw != null
        val shadowColorArgb = outerShdw?.let { extractColorChild(it, colorMap) }
        val shadowRadiusPt = outerShdw?.getAttribute("blurRad")?.toFloatOrNull()
            ?.let { (it / 12700f).coerceIn(0.6f, 10f) } ?: 2.5f

        val lnEl = rPr?.let { firstChildByLocal(it, "ln") } ?: defRPr?.let { firstChildByLocal(it, "ln") }
        val textOutlineColorArgb = if (lnEl != null && firstChildByLocal(lnEl, "noFill") == null) {
            firstChildByLocal(lnEl, "solidFill")?.let { parseColorNode(it, colorMap) }
        } else null
        val textOutlineWidthPt = if (textOutlineColorArgb != null && lnEl != null) {
            (lnEl.getAttribute("w").toFloatOrNull()?.let { it / 12700f } ?: 1.25f).coerceIn(0.4f, 8f)
        } else 0f

        return SlideTextRun(
            text = text,
            fontSizePt = fontSizePt,
            colorArgb = colorArgb,
            bold = bold,
            italic = italic,
            underline = underline,
            strikethrough = strikethrough,
            highlightColorArgb = highlightArgb,
            baselineOffset = baselineOffset,
            fontFamily = typeface,
            shadow = hasShadow,
            shadowColorArgb = shadowColorArgb,
            shadowRadiusPt = shadowRadiusPt,
            textOutlineColorArgb = textOutlineColorArgb,
            textOutlineWidthPt = textOutlineWidthPt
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

    private fun parseAlphaFromContainer(spPr: Element?): Float {
        if (spPr == null) return 1f
        val solidFill = firstChildByLocal(spPr, "solidFill") ?: return 1f
        val nodes = solidFill.childNodes
        for (i in 0 until nodes.length) {
            val child = nodes.item(i) as? Element ?: continue
            val alpha = firstChildByLocal(child, "alpha")?.getAttribute("val")?.toFloatOrNull()
            if (alpha != null) return (alpha / 100000f).coerceIn(0.05f, 1f)
        }
        return 1f
    }

    private fun parseTransition(slideRoot: Element): SlideTransitionSpec {
        val tr = firstChildByLocal(slideRoot, "transition") ?: return SlideTransitionSpec()
        val durMs = tr.getAttribute("advTm").toFloatOrNull() ?: when (tr.getAttribute("spd")) {
            "slow" -> 1200f
            "fast" -> 400f
            else -> 700f
        }
        val childTags = tr.childNodes
        var detectedType = SlideTransitionType.NONE
        var dir = "r"
        for (i in 0 until childTags.length) {
            val child = childTags.item(i) as? Element ?: continue
            val ln = localName(child)
            val matched = SlideTransitionType.entries.firstOrNull { it.ooxmlTag.equals(ln, ignoreCase = true) }
            if (matched != null) {
                detectedType = matched
                child.getAttribute("dir").takeIf { it.isNotBlank() }?.let { dir = it }
                break
            }
        }
        return SlideTransitionSpec(
            type = detectedType,
            durationSec = (durMs / 1000f).coerceIn(0.2f, 5f),
            direction = dir
        )
    }

    private fun parseTimingAnimations(timingEl: Element): Map<String, List<SlideObjectAnimation>> {
        val result = linkedMapOf<String, MutableList<SlideObjectAnimation>>()
        var orderCounter = 1
        val allNodes = timingEl.getElementsByTagName("*")
        for (i in 0 until allNodes.length) {
            val el = allNodes.item(i) as? Element ?: continue
            if (localName(el) != "cTn") continue
            val presetClass = el.getAttribute("presetClass")
            val presetId = el.getAttribute("presetID").toIntOrNull()
            val nodeType = el.getAttribute("nodeType")
            if (presetClass.isBlank() || presetId == null) continue

            // Locate spTgt inside this cTn subtree
            val spTgt = findFirstDescendant(el, "spTgt") ?: continue
            val spid = spTgt.getAttribute("spid").takeIf { it.isNotBlank() } ?: continue

            val category = when (presetClass.lowercase()) {
                "entr" -> AnimationCategory.ENTRANCE
                "emph" -> AnimationCategory.EMPHASIS
                "exit" -> AnimationCategory.EXIT
                else -> AnimationCategory.ENTRANCE
            }
            val effect = AnimationEffect.entries.firstOrNull {
                it.category == category && it.presetId == presetId
            } ?: when (category) {
                AnimationCategory.ENTRANCE -> AnimationEffect.FADE_IN
                AnimationCategory.EMPHASIS -> AnimationEffect.PULSE
                AnimationCategory.EXIT -> AnimationEffect.FADE_OUT
            }
            val trigger = when (nodeType) {
                "withEffect" -> AnimationTrigger.WITH_PREVIOUS
                "afterEffect" -> AnimationTrigger.AFTER_PREVIOUS
                else -> AnimationTrigger.ON_CLICK
            }
            val durMs = el.getAttribute("dur").toFloatOrNull() ?: 500f
            val list = result.getOrPut(spid) { mutableListOf() }
            list.add(
                SlideObjectAnimation(
                    category = category,
                    effect = effect,
                    trigger = trigger,
                    durationSec = (durMs / 1000f).coerceIn(0.15f, 5f),
                    orderIndex = orderCounter++
                )
            )
        }
        return result
    }

    private fun parseCommentAuthors(doc: Document?): Map<String, Pair<String, String>> {
        val root = doc?.documentElement ?: return emptyMap()
        val map = linkedMapOf<String, Pair<String, String>>()
        for (author in childElements(root, "cmAuthor")) {
            val id = author.getAttribute("id")
            val name = author.getAttribute("name").ifBlank { "Reviewer" }
            val initials = author.getAttribute("initials").ifBlank {
                name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "R" }
            }
            if (id.isNotBlank()) map[id] = name to initials
        }
        return map
    }

    private fun parseComments(
        doc: Document?,
        authors: Map<String, Pair<String, String>>,
        slideW: Float,
        slideH: Float
    ): List<SlideComment> {
        val root = doc?.documentElement ?: return emptyList()
        val widthPt = (slideW / EMU_PER_PT).coerceAtLeast(100f)
        val heightPt = (slideH / EMU_PER_PT).coerceAtLeast(100f)
        return childElements(root, "cm").mapNotNull { cm ->
            val text = firstChildByLocal(cm, "text")?.textContent?.trim().orEmpty()
            if (text.isBlank()) return@mapNotNull null
            val authorId = cm.getAttribute("authorId")
            val (name, initials) = authors[authorId] ?: ("Reviewer" to "R")
            val pos = firstChildByLocal(cm, "pos")
            val px = pos?.getAttribute("x")?.toFloatOrNull()
            val py = pos?.getAttribute("y")?.toFloatOrNull()
            SlideComment(
                author = name,
                initials = initials,
                text = text,
                createdAtIso = cm.getAttribute("dt"),
                xFrac = if (px != null) (px / widthPt).coerceIn(0.05f, 0.95f) else 0.88f,
                yFrac = if (py != null) (py / heightPt).coerceIn(0.05f, 0.95f) else 0.12f
            )
        }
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
            "upArrow" -> Triple(SlideShapeKind.ARROW_UP, 0f, emptyList())
            "downArrow" -> Triple(SlideShapeKind.ARROW_DOWN, 0f, emptyList())
            "leftRightArrow" -> Triple(SlideShapeKind.DOUBLE_ARROW_H, 0f, emptyList())
            "parallelogram" -> Triple(SlideShapeKind.PARALLELOGRAM, 0f, emptyList())
            "trapezoid" -> Triple(SlideShapeKind.TRAPEZOID, 0f, emptyList())
            "pentagon", "homePlate" -> Triple(SlideShapeKind.PENTAGON, 0f, emptyList())
            "hexagon" -> Triple(SlideShapeKind.HEXAGON, 0f, emptyList())
            "star5", "star4", "star6" -> Triple(SlideShapeKind.STAR, 0f, emptyList())
            "star8", "star12" -> Triple(SlideShapeKind.STAR_8, 0f, emptyList())
            "cloud" -> Triple(SlideShapeKind.CLOUD, 0f, emptyList())
            "wedgeRectCallout", "wedgeRoundRectCallout" -> Triple(SlideShapeKind.CALLOUT_RECT, 0f, emptyList())
            "wedgeEllipseCallout", "cloudCallout" -> Triple(SlideShapeKind.CALLOUT_OVAL, 0f, emptyList())
            "flowChartProcess" -> Triple(SlideShapeKind.FLOWCHART_PROCESS, 0f, emptyList())
            "flowChartDecision" -> Triple(SlideShapeKind.FLOWCHART_DECISION, 0f, emptyList())
            "flowChartTerminator" -> Triple(SlideShapeKind.FLOWCHART_TERMINATOR, 0f, emptyList())
            "leftBrace" -> Triple(SlideShapeKind.BRACE_LEFT, 0f, emptyList())
            "rightBrace" -> Triple(SlideShapeKind.BRACE_RIGHT, 0f, emptyList())
            else -> Triple(SlideShapeKind.RECTANGLE, 0f, emptyList())
        }
    }

    private fun parseThemeSpec(themeDoc: Document?, themeColors: Map<String, Int>): PresentationThemeSpec {
        val root = themeDoc?.documentElement
        val name = root?.getAttribute("name")?.takeIf { it.isNotBlank() } ?: "Presentation Theme"
        val fontScheme = root?.let { findFirstDescendant(it, "fontScheme") }
        val titleFont = fontScheme?.let { firstChildByLocal(it, "majorFont") }
            ?.let { firstChildByLocal(it, "latin") }?.getAttribute("typeface")
            ?.takeIf { it.isNotBlank() } ?: "Calibri"
        val bodyFont = fontScheme?.let { firstChildByLocal(it, "minorFont") }
            ?.let { firstChildByLocal(it, "latin") }?.getAttribute("typeface")
            ?.takeIf { it.isNotBlank() } ?: "Calibri"

        return PresentationThemeSpec(
            id = "imported_theme",
            name = name,
            primaryColorArgb = themeColors["accent1"] ?: PresentationThemes.DEFAULT.primaryColorArgb,
            accentColorArgb = themeColors["accent2"] ?: PresentationThemes.DEFAULT.accentColorArgb,
            backgroundColorArgb = themeColors["bg1"] ?: COLOR_WHITE,
            titleColorArgb = themeColors["tx1"] ?: COLOR_BLACK,
            bodyColorArgb = themeColors["tx2"] ?: themeColors["dk1"] ?: 0xFF374151.toInt(),
            titleFontFamily = titleFont,
            bodyFontFamily = bodyFont
        )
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
            val mode = rel.getAttribute("TargetMode")
            if (id.isNotBlank() && target.isNotBlank()) {
                map[id] = RelTarget(id, type, target, mode)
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

    private fun serializeNodeToXml(node: Node): String? = runCatching {
        val sw = StringWriter()
        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes")
            setOutputProperty(OutputKeys.INDENT, "no")
        }
        transformer.transform(DOMSource(node), StreamResult(sw))
        sw.toString()
    }.getOrNull()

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
