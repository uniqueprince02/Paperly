package com.example.service

import android.graphics.BitmapFactory
import com.example.model.AnimationCategory
import com.example.model.AnimationTrigger
import com.example.model.PptxSlide
import com.example.model.PresentationDocument
import com.example.model.PresentationThemeSpec
import com.example.model.PresentationThemes
import com.example.model.SlideBulletKind
import com.example.model.SlideFill
import com.example.model.SlideLayoutType
import com.example.model.SlideObjectAnimation
import com.example.model.SlideParagraph
import com.example.model.SlidePathCmd
import com.example.model.SlideShapeKind
import com.example.model.SlideStroke
import com.example.model.SlideTextAlign
import com.example.model.SlideTextBody
import com.example.model.SlideTextRun
import com.example.model.SlideTransitionSpec
import com.example.model.SlideTransitionType
import com.example.model.SlideVerticalAlign
import com.example.model.SlideVisualElement
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

/**
 * Loss-aware OOXML (.pptx) reader/writer & package builder.
 *
 * - Creates compliant PowerPoint packages for new presentations.
 * - Preserves untouched slides, charts, diagrams, embeddings, media, themes, masters & layouts
 *   from [PresentationDocument.originalEntries] when saving edits.
 * - Serializes modified/added slides cleanly with vector paths, ink strokes, images + crops, tables,
 *   rich text formatting (font, size, B/I/U/S, color, highlight, sub/sup, align, bullets, numbered lists),
 *   hyperlinks, transitions, animation timing, speaker notes, and comments.
 * - Performs atomic temp-file writes + ZIP integrity validation before replacing the target file.
 */
object PptxOoxmlWriter {

    private const val EMU_PER_PT = 12700f

    fun createBlankPresentation(
        initialLayout: SlideLayoutType = SlideLayoutType.TITLE_SLIDE,
        theme: PresentationThemeSpec = PresentationThemes.DEFAULT,
        wide16x9: Boolean = true
    ): PresentationDocument {
        val widthPt = if (wide16x9) 960f else 720f
        val heightPt = 540f
        val firstSlide = PptxPresentationTemplates.createSlideFromLayout(
            index = 1,
            layoutType = initialLayout,
            theme = theme,
            slideWidthPt = widthPt,
            slideHeightPt = heightPt
        )
        return PresentationDocument(
            slides = listOf(firstSlide),
            slideWidthPt = widthPt,
            slideHeightPt = heightPt,
            theme = theme,
            originalEntries = emptyMap(),
            sourceFormat = "pptx",
            dirtySlideIds = setOf(firstSlide.id),
            structureModified = true
        )
    }

    fun writePresentation(document: PresentationDocument, outputFile: File): File {
        val outParent = outputFile.parentFile ?: File(".")
        if (!outParent.exists()) outParent.mkdirs()
        val tempFile = File(outParent, "${outputFile.name}.${System.nanoTime()}.tmp")

        val entries = buildPackageEntries(document)
        ZipOutputStream(FileOutputStream(tempFile)).use { zos ->
            for ((path, bytes) in entries) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(bytes)
                zos.closeEntry()
            }
        }

        // Validate generated ZIP has presentation & slides before committing
        validateZipPackage(tempFile, expectedSlides = document.slides.size.coerceAtLeast(1))

        if (outputFile.exists() && !outputFile.delete()) {
            // Copy over directly if delete blocked by scoped filesystem
            tempFile.inputStream().use { input ->
                FileOutputStream(outputFile, false).use { output ->
                    input.copyTo(output)
                }
            }
            tempFile.delete()
        } else if (!tempFile.renameTo(outputFile)) {
            tempFile.copyTo(outputFile, overwrite = true)
            tempFile.delete()
        }
        return outputFile
    }

    private fun validateZipPackage(file: File, expectedSlides: Int) {
        var hasContentTypes = false
        var hasPresentation = false
        var slideCount = 0
        ZipInputStream(FileInputStream(file)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                when {
                    entry.name == "[Content_Types].xml" -> hasContentTypes = true
                    entry.name == "ppt/presentation.xml" -> hasPresentation = true
                    entry.name.matches(Regex("^ppt/slides/slide\\d+\\.xml$")) -> slideCount++
                }
                entry = zis.nextEntry
            }
        }
        check(hasContentTypes && hasPresentation && slideCount >= expectedSlides) {
            "Generated PPTX validation failed (ct=$hasContentTypes, pres=$hasPresentation, slides=$slideCount/$expectedSlides)"
        }
    }

    internal fun buildPackageEntries(document: PresentationDocument): LinkedHashMap<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        val baseEntries = document.originalEntries

        // Seed preserved package infrastructure (theme, masters, layouts, media, embeddings, charts, etc.)
        // We'll regenerate slide XMLs & presentation.xml & [Content_Types].xml & commentAuthors.xml cleanly,
        // while keeping untouched slide files intact if structure wasn't changed and slide is not dirty.
        for ((path, bytes) in baseEntries) {
            val isSlideOrNoteOrComment = path.matches(Regex("^ppt/slides/slide\\d+\\.xml$")) ||
                path.matches(Regex("^ppt/slides/_rels/slide\\d+\\.xml\\.rels$")) ||
                path.matches(Regex("^ppt/notesSlides/notesSlide\\d+\\.xml$")) ||
                path.matches(Regex("^ppt/notesSlides/_rels/notesSlide\\d+\\.xml\\.rels$")) ||
                path.matches(Regex("^ppt/comments/comment\\d+\\.xml$")) ||
                path == "[Content_Types].xml" ||
                path == "ppt/presentation.xml" ||
                path == "ppt/_rels/presentation.xml.rels" ||
                path == "ppt/commentAuthors.xml" ||
                path == "_rels/.rels"
            if (!isSlideOrNoteOrComment) {
                out[path] = bytes
            }
        }

        // Ensure essential base package structure exists
        out["_rels/.rels"] = baseEntries["_rels/.rels"] ?: buildRootRelsXml().toByteArray(Charsets.UTF_8)
        if (document.structureModified || !out.containsKey("ppt/theme/theme1.xml")) {
            out["ppt/theme/theme1.xml"] = buildThemeXml(document.theme).toByteArray(Charsets.UTF_8)
        }
        out.putIfAbsent("ppt/slideMasters/slideMaster1.xml", buildSlideMasterXml().toByteArray(Charsets.UTF_8))
        out.putIfAbsent(
            "ppt/slideMasters/_rels/slideMaster1.xml.rels",
            buildSlideMasterRelsXml().toByteArray(Charsets.UTF_8)
        )
        out.putIfAbsent("ppt/slideLayouts/slideLayout1.xml", buildSlideLayoutXml().toByteArray(Charsets.UTF_8))
        out.putIfAbsent(
            "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
            buildSlideLayoutRelsXml().toByteArray(Charsets.UTF_8)
        )
        out.putIfAbsent("ppt/presProps.xml", buildPresPropsXml().toByteArray(Charsets.UTF_8))
        out.putIfAbsent("ppt/viewProps.xml", buildViewPropsXml().toByteArray(Charsets.UTF_8))
        out.putIfAbsent("ppt/tableStyles.xml", buildTableStylesXml().toByteArray(Charsets.UTF_8))

        // Media deduplication table seeded from existing ppt/media/* entries
        val mediaByHash = HashMap<String, String>()
        var nextMediaNum = 1
        for ((path, bytes) in out) {
            if (path.startsWith("ppt/media/")) {
                mediaByHash[sha1Hex(bytes)] = path
                val num = path.substringAfter("ppt/media/image").substringBefore('.').toIntOrNull()
                if (num != null && num >= nextMediaNum) nextMediaNum = num + 1
            }
        }

        fun ensureMediaEntry(bytes: ByteArray): String {
            val hash = sha1Hex(bytes)
            mediaByHash[hash]?.let { return it }
            val ext = detectImageExt(bytes)
            var candidate = "ppt/media/image$nextMediaNum.$ext"
            while (out.containsKey(candidate)) {
                nextMediaNum++
                candidate = "ppt/media/image$nextMediaNum.$ext"
            }
            nextMediaNum++
            out[candidate] = bytes
            mediaByHash[hash] = candidate
            return candidate
        }

        val slides = document.slides.ifEmpty {
            listOf(
                PptxPresentationTemplates.createSlideFromLayout(
                    index = 1,
                    layoutType = SlideLayoutType.BLANK,
                    theme = document.theme,
                    slideWidthPt = document.slideWidthPt,
                    slideHeightPt = document.slideHeightPt
                )
            )
        }

        val slideW = (document.slideWidthPt.coerceAtLeast(100f) * EMU_PER_PT).roundToInt()
        val slideH = (document.slideHeightPt.coerceAtLeast(100f) * EMU_PER_PT).roundToInt()

        val allCommentAuthors = LinkedHashMap<String, Pair<Int, String>>() // author -> (id, initials)
        val slideRelEntriesForPres = mutableListOf<Triple<String, String, String>>() // (rId, type, targetRelativeToPpt)
        val noteSlidePaths = mutableListOf<String>()
        val commentPaths = mutableListOf<String>()
        val slidePaths = mutableListOf<String>()

        slides.forEachIndexed { idx, slide ->
            val slideNum = idx + 1
            val targetSlidePath = "ppt/slides/slide$slideNum.xml"
            val targetRelsPath = "ppt/slides/_rels/slide$slideNum.xml.rels"
            slidePaths.add(targetSlidePath)

            val srcPath = slide.sourceSlidePath
            val canCopyUntouched = !document.structureModified &&
                slide.id !in document.dirtySlideIds &&
                srcPath == targetSlidePath &&
                baseEntries.containsKey(srcPath)

            if (canCopyUntouched) {
                out[targetSlidePath] = baseEntries[srcPath]!!
                val srcRelsPath = relsPathForPart(srcPath)
                baseEntries[srcRelsPath]?.let { out[targetRelsPath] = it }

                // Also carry over notes & comments linked to this slide
                val notesCandidate = "ppt/notesSlides/notesSlide$slideNum.xml"
                baseEntries[notesCandidate]?.let {
                    out[notesCandidate] = it
                    noteSlidePaths.add(notesCandidate)
                }
                baseEntries[relsPathForPart(notesCandidate)]?.let {
                    out[relsPathForPart(notesCandidate)] = it
                }
                val commentCandidate = "ppt/comments/comment$slideNum.xml"
                baseEntries[commentCandidate]?.let {
                    out[commentCandidate] = it
                    commentPaths.add(commentCandidate)
                }
            } else {
                val relsBuilder = mutableListOf<RelRecord>()
                var relCounter = 1
                fun nextRelId(): String = "rId${relCounter++}"

                // Preserve slideLayout relationship from source slide if available, else slideLayout1.xml
                val sourceRels = srcPath?.let { parseExistingRels(baseEntries[relsPathForPart(it)]) }.orEmpty()
                val preservedLayoutTarget = sourceRels.firstOrNull {
                    it.type.endsWith("/slideLayout", ignoreCase = true)
                }?.target?.takeIf { tgt ->
                    val resolved = resolveRelative(targetSlidePath, tgt)
                    out.containsKey(resolved)
                } ?: "../slideLayouts/slideLayout1.xml"

                relsBuilder += RelRecord(
                    id = nextRelId(),
                    type = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout",
                    target = preservedLayoutTarget
                )

                // Preserve non-image/non-hyperlink/non-notes/non-comment relationships (charts, diagrams, media, embeddings)
                sourceRels.filter { rel ->
                    val t = rel.type.lowercase()
                    !t.endsWith("/slidelayout") &&
                        !t.endsWith("/image") &&
                        !t.endsWith("/hyperlink") &&
                        !t.endsWith("/notesslide") &&
                        !t.endsWith("/comments")
                }.forEach { preserved ->
                    val id = if (relsBuilder.none { it.id == preserved.id }) preserved.id else nextRelId()
                    relsBuilder += preserved.copy(id = id)
                }

                // Collect hyperlink, image, notes, comments relationships for this slide
                val mediaRelByElementKey = HashMap<String, String>()
                val hlinkRelByElementKey = HashMap<String, String>()

                if (slide.background is SlideFill.ImageFill) {
                    val mediaPath = ensureMediaEntry(slide.background.imageBytes)
                    val relId = nextRelId()
                    relsBuilder += RelRecord(
                        id = relId,
                        type = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image",
                        target = "../" + mediaPath.removePrefix("ppt/")
                    )
                    mediaRelByElementKey["__bg__"] = relId
                }

                slide.elements.forEachIndexed { elIdx, el ->
                    when (el) {
                        is SlideVisualElement.PictureElement -> {
                            val mediaPath = ensureMediaEntry(el.imageBytes)
                            val relId = nextRelId()
                            relsBuilder += RelRecord(
                                id = relId,
                                type = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image",
                                target = "../" + mediaPath.removePrefix("ppt/")
                            )
                            mediaRelByElementKey["el_$elIdx"] = relId
                        }
                        is SlideVisualElement.ShapeElement -> {
                            if (el.fill is SlideFill.ImageFill) {
                                val mediaPath = ensureMediaEntry(el.fill.imageBytes)
                                val relId = nextRelId()
                                relsBuilder += RelRecord(
                                    id = relId,
                                    type = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image",
                                    target = "../" + mediaPath.removePrefix("ppt/")
                                )
                                mediaRelByElementKey["el_$elIdx"] = relId
                            }
                        }
                        is SlideVisualElement.TableElement -> Unit
                    }
                    val url = el.hyperlinkUrl?.takeIf { it.isNotBlank() }
                    if (url != null) {
                        val relId = nextRelId()
                        relsBuilder += RelRecord(
                            id = relId,
                            type = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink",
                            target = url,
                            targetMode = "External"
                        )
                        hlinkRelByElementKey["el_$elIdx"] = relId
                    }
                }

                // Notes slide
                if (slide.notes.isNotBlank()) {
                    val notesPath = "ppt/notesSlides/notesSlide$slideNum.xml"
                    val notesRelId = nextRelId()
                    relsBuilder += RelRecord(
                        id = notesRelId,
                        type = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/notesSlide",
                        target = "../notesSlides/notesSlide$slideNum.xml"
                    )
                    out[notesPath] = buildNotesSlideXml(slide.notes).toByteArray(Charsets.UTF_8)
                    out[relsPathForPart(notesPath)] = buildNotesSlideRelsXml(slideNum).toByteArray(Charsets.UTF_8)
                    noteSlidePaths.add(notesPath)
                }

                // Comments
                if (slide.comments.isNotEmpty()) {
                    val commentPath = "ppt/comments/comment$slideNum.xml"
                    val commentRelId = nextRelId()
                    relsBuilder += RelRecord(
                        id = commentRelId,
                        type = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/comments",
                        target = "../comments/comment$slideNum.xml"
                    )
                    slide.comments.forEach { c ->
                        val authorName = c.author.ifBlank { "Paperly User" }
                        if (!allCommentAuthors.containsKey(authorName)) {
                            allCommentAuthors[authorName] = allCommentAuthors.size to c.initials.ifBlank { "PU" }
                        }
                    }
                    out[commentPath] = buildCommentsXml(slide, allCommentAuthors, slideW, slideH).toByteArray(Charsets.UTF_8)
                    commentPaths.add(commentPath)
                }

                val slideXml = buildSlideXml(
                    slide = slide,
                    slideW = slideW,
                    slideH = slideH,
                    mediaRelByElementKey = mediaRelByElementKey,
                    hlinkRelByElementKey = hlinkRelByElementKey
                )
                out[targetSlidePath] = slideXml.toByteArray(Charsets.UTF_8)
                out[targetRelsPath] = buildRelsXml(relsBuilder).toByteArray(Charsets.UTF_8)
            }

            slideRelEntriesForPres += Triple(
                "rId$slideNum",
                "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide",
                "slides/slide$slideNum.xml"
            )
        }

        val hasComments = commentPaths.isNotEmpty()
        if (hasComments) {
            out["ppt/commentAuthors.xml"] = buildCommentAuthorsXml(allCommentAuthors).toByteArray(Charsets.UTF_8)
        }

        // Rebuild presentation.xml & presentation.xml.rels preserving extra rels (theme/masters/notesMaster/presProps/viewProps/tableStyles)
        val presRels = buildPresentationRels(
            basePresRelsBytes = baseEntries["ppt/_rels/presentation.xml.rels"],
            slideRelEntries = slideRelEntriesForPres,
            hasCommentAuthors = hasComments
        )
        out["ppt/_rels/presentation.xml.rels"] = buildRelsXml(presRels).toByteArray(Charsets.UTF_8)
        out["ppt/presentation.xml"] = buildPresentationXml(
            basePresXmlBytes = baseEntries["ppt/presentation.xml"],
            slideW = slideW,
            slideH = slideH,
            slideCount = slides.size
        ).toByteArray(Charsets.UTF_8)

        out["[Content_Types].xml"] = buildContentTypesXml(
            allEntries = out.keys,
            slidePaths = slidePaths,
            notePaths = noteSlidePaths,
            commentPaths = commentPaths,
            hasCommentAuthors = hasComments
        ).toByteArray(Charsets.UTF_8)

        return out
    }

    private fun buildSlideXml(
        slide: PptxSlide,
        slideW: Int,
        slideH: Int,
        mediaRelByElementKey: Map<String, String>,
        hlinkRelByElementKey: Map<String, String>
    ): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        append("<p:sld xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" ")
        append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" ")
        append("xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\"")
        if (slide.isHidden) append(" show=\"0\"")
        if (!slide.showMasterShapes) append(" showMasterSp=\"0\"")
        append(">\n")

        append("  <p:cSld>\n")
        // Background
        slide.background?.let { bg ->
            append("    <p:bg><p:bgPr>")
            appendFillXml(bg, mediaRelByElementKey["__bg__"])
            append("<a:effectLst/></p:bgPr></p:bg>\n")
        }

        append("    <p:spTree>\n")
        append("      <p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>\n")
        append("      <p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>\n")

        var nextSpid = 2
        val elementSpidPairs = mutableListOf<Pair<Int, SlideVisualElement>>()

        slide.elements.forEachIndexed { idx, el ->
            val spid = nextSpid++
            elementSpidPairs += spid to el
            val key = "el_$idx"
            val x = (el.xFrac * slideW).roundToInt()
            val y = (el.yFrac * slideH).roundToInt()
            val w = (el.wFrac * slideW).roundToInt().coerceAtLeast(1)
            val h = (el.hFrac * slideH).roundToInt().coerceAtLeast(1)

            when (el) {
                is SlideVisualElement.ShapeElement -> {
                    appendShapeXml(
                        out = this,
                        spid = spid,
                        name = if (el.isInkStroke) "Ink $spid" else "Shape $spid",
                        el = el,
                        x = x, y = y, w = w, h = h,
                        mediaRelId = mediaRelByElementKey[key],
                        hlinkRelId = hlinkRelByElementKey[key]
                    )
                }
                is SlideVisualElement.PictureElement -> {
                    appendPictureXml(
                        out = this,
                        spid = spid,
                        name = "Picture $spid",
                        el = el,
                        x = x, y = y, w = w, h = h,
                        mediaRelId = mediaRelByElementKey[key].orEmpty(),
                        hlinkRelId = hlinkRelByElementKey[key]
                    )
                }
                is SlideVisualElement.TableElement -> {
                    appendTableXml(
                        out = this,
                        spid = spid,
                        name = "Table $spid",
                        el = el,
                        x = x, y = y, w = w, h = h
                    )
                }
            }
        }

        // Re-emit preserved unsupported nodes (charts, SmartArt, OLE, etc.)
        for (rawNode in slide.preservedUnsupportedNodes) {
            append("      ").append(rawNode).append("\n")
        }

        append("    </p:spTree>\n")
        append("  </p:cSld>\n")
        append("  <p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>\n")

        // Transition
        if (slide.transition.type != SlideTransitionType.NONE) {
            appendTransitionXml(this, slide.transition)
        }

        // Animations / Timing
        val animatedPairs = elementSpidPairs.filter { it.second.animations.isNotEmpty() }
        if (animatedPairs.isNotEmpty()) {
            appendTimingXml(this, animatedPairs)
        } else if (!slide.rawTimingXml.isNullOrBlank()) {
            append("  ").append(slide.rawTimingXml).append("\n")
        }

        append("</p:sld>\n")
    }

    private fun appendShapeXml(
        out: StringBuilder,
        spid: Int,
        name: String,
        el: SlideVisualElement.ShapeElement,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        mediaRelId: String?,
        hlinkRelId: String?
    ) {
        val rotAttr = if (el.rotationDeg != 0f) " rot=\"${(el.rotationDeg * 60000f).roundToInt()}\"" else ""
        val flipHAttr = if (el.flipH) " flipH=\"1\"" else ""
        val flipVAttr = if (el.flipV) " flipV=\"1\"" else ""
        val descrText = if (el.isInkStroke && el.altText.isBlank()) "PaperlyInk" else el.altText

        out.append("      <p:sp>\n")
        out.append("        <p:nvSpPr>\n")
        out.append("          <p:cNvPr id=\"$spid\" name=\"${escXml(name)}\"")
        if (descrText.isNotBlank()) out.append(" descr=\"${escXml(descrText)}\"")
        out.append(">")
        if (!hlinkRelId.isNullOrBlank()) {
            out.append("<a:hlinkClick r:id=\"$hlinkRelId\"/>")
        }
        out.append("</p:cNvPr>\n")
        out.append("          <p:cNvSpPr")
        if (el.textBody != null && el.fill == null && el.stroke == null) out.append(" txBox=\"1\"")
        out.append("/>\n")
        out.append("          <p:nvPr>")
        if (!el.placeholderType.isNullOrBlank()) {
            out.append("<p:ph type=\"${escXml(el.placeholderType)}\"/>")
        }
        out.append("</p:nvPr>\n")
        out.append("        </p:nvSpPr>\n")

        out.append("        <p:spPr>\n")
        out.append("          <a:xfrm$rotAttr$flipHAttr$flipVAttr><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm>\n")

        if (el.kind == SlideShapeKind.CUSTOM_PATH && el.customPaths.isNotEmpty()) {
            val coordW = 100000
            val coordH = 100000
            out.append("          <a:custGeom><a:avLst/><a:gdLst/><a:ahLst/><a:cxnLst/><a:rect l=\"0\" t=\"0\" r=\"$coordW\" b=\"$coordH\"/><a:pathLst>\n")
            for (sub in el.customPaths) {
                out.append("            <a:path w=\"$coordW\" h=\"$coordH\">\n")
                for (cmd in sub) {
                    when (cmd) {
                        is SlidePathCmd.MoveTo -> out.append("              <a:moveTo><a:pt x=\"${(cmd.xNorm * coordW).roundToInt()}\" y=\"${(cmd.yNorm * coordH).roundToInt()}\"/></a:moveTo>\n")
                        is SlidePathCmd.LineTo -> out.append("              <a:lnTo><a:pt x=\"${(cmd.xNorm * coordW).roundToInt()}\" y=\"${(cmd.yNorm * coordH).roundToInt()}\"/></a:lnTo>\n")
                        is SlidePathCmd.QuadTo -> out.append("              <a:quadBezTo><a:pt x=\"${(cmd.cxNorm * coordW).roundToInt()}\" y=\"${(cmd.cyNorm * coordH).roundToInt()}\"/><a:pt x=\"${(cmd.xNorm * coordW).roundToInt()}\" y=\"${(cmd.yNorm * coordH).roundToInt()}\"/></a:quadBezTo>\n")
                        is SlidePathCmd.CubicTo -> out.append("              <a:cubicBezTo><a:pt x=\"${(cmd.c1xNorm * coordW).roundToInt()}\" y=\"${(cmd.c1yNorm * coordH).roundToInt()}\"/><a:pt x=\"${(cmd.c2xNorm * coordW).roundToInt()}\" y=\"${(cmd.c2yNorm * coordH).roundToInt()}\"/><a:pt x=\"${(cmd.xNorm * coordW).roundToInt()}\" y=\"${(cmd.yNorm * coordH).roundToInt()}\"/></a:cubicBezTo>\n")
                        SlidePathCmd.Close -> out.append("              <a:close/>\n")
                    }
                }
                out.append("            </a:path>\n")
            }
            out.append("          </a:pathLst></a:custGeom>\n")
        } else {
            val prst = shapeKindToPrst(el.kind)
            out.append("          <a:prstGeom prst=\"$prst\">")
            if (el.kind == SlideShapeKind.ROUND_RECT) {
                val adj = (el.roundRadiusFrac.coerceIn(0f, 0.5f) * 100000f).roundToInt()
                out.append("<a:avLst><a:gd name=\"adj\" fmla=\"val $adj\"/></a:avLst>")
            } else {
                out.append("<a:avLst/>")
            }
            out.append("</a:prstGeom>\n")
        }

        if (el.fill != null) {
            out.append("          ")
            out.appendFillXml(el.fill, mediaRelId, el.opacity)
            out.append("\n")
        } else {
            out.append("          <a:noFill/>\n")
        }

        if (el.stroke != null) {
            out.append("          ")
            out.appendStrokeXml(el.stroke, el.opacity)
            out.append("\n")
        } else {
            out.append("          <a:ln><a:noFill/></a:ln>\n")
        }
        out.append("        </p:spPr>\n")

        el.textBody?.let { tb ->
            out.appendTextBodyXml("p:txBody", tb)
        }

        out.append("      </p:sp>\n")
    }

    private fun appendPictureXml(
        out: StringBuilder,
        spid: Int,
        name: String,
        el: SlideVisualElement.PictureElement,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        mediaRelId: String,
        hlinkRelId: String?
    ) {
        val rotAttr = if (el.rotationDeg != 0f) " rot=\"${(el.rotationDeg * 60000f).roundToInt()}\"" else ""
        val flipHAttr = if (el.flipH) " flipH=\"1\"" else ""
        val flipVAttr = if (el.flipV) " flipV=\"1\"" else ""

        out.append("      <p:pic>\n")
        out.append("        <p:nvPicPr>\n")
        out.append("          <p:cNvPr id=\"$spid\" name=\"${escXml(name)}\"")
        if (el.altText.isNotBlank()) out.append(" descr=\"${escXml(el.altText)}\"")
        out.append(">")
        if (!hlinkRelId.isNullOrBlank()) out.append("<a:hlinkClick r:id=\"$hlinkRelId\"/>")
        out.append("</p:cNvPr>\n")
        out.append("          <p:cNvPicPr><a:picLocks noChangeAspect=\"1\"/></p:cNvPicPr>\n")
        out.append("          <p:nvPr/>\n")
        out.append("        </p:nvPicPr>\n")
        out.append("        <p:blipFill>\n")
        out.append("          <a:blip r:embed=\"$mediaRelId\">")
        if (el.opacity < 0.999f) {
            val mod = (el.opacity.coerceIn(0f, 1f) * 100000f).roundToInt()
            out.append("<a:alphaModFix amt=\"$mod\"/>")
        }
        out.append("</a:blip>\n")
        val l = (el.cropLeftFrac * 100000f).roundToInt()
        val t = (el.cropTopFrac * 100000f).roundToInt()
        val r = (el.cropRightFrac * 100000f).roundToInt()
        val b = (el.cropBottomFrac * 100000f).roundToInt()
        if (l != 0 || t != 0 || r != 0 || b != 0) {
            out.append("          <a:srcRect l=\"$l\" t=\"$t\" r=\"$r\" b=\"$b\"/>\n")
        }
        out.append("          <a:stretch><a:fillRect/></a:stretch>\n")
        out.append("        </p:blipFill>\n")
        out.append("        <p:spPr>\n")
        out.append("          <a:xfrm$rotAttr$flipHAttr$flipVAttr><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm>\n")
        out.append("          <a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>\n")
        if (el.stroke != null) {
            out.append("          ")
            out.appendStrokeXml(el.stroke, el.opacity)
            out.append("\n")
        }
        out.append("        </p:spPr>\n")
        out.append("      </p:pic>\n")
    }

    private fun appendTableXml(
        out: StringBuilder,
        spid: Int,
        name: String,
        el: SlideVisualElement.TableElement,
        x: Int,
        y: Int,
        w: Int,
        h: Int
    ) {
        if (el.rows.isEmpty()) return
        val rowCount = el.rows.size
        val colCount = el.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: return
        val colFracs = if (el.colWidthsFrac.size == colCount) {
            val s = el.colWidthsFrac.sum().coerceAtLeast(0.01f)
            el.colWidthsFrac.map { it / s }
        } else List(colCount) { 1f / colCount }
        val rowFracs = if (el.rowHeightsFrac.size == rowCount) {
            val s = el.rowHeightsFrac.sum().coerceAtLeast(0.01f)
            el.rowHeightsFrac.map { it / s }
        } else List(rowCount) { 1f / rowCount }

        out.append("      <p:graphicFrame>\n")
        out.append("        <p:nvGraphicFramePr>\n")
        out.append("          <p:cNvPr id=\"$spid\" name=\"${escXml(name)}\"")
        if (el.altText.isNotBlank()) out.append(" descr=\"${escXml(el.altText)}\"")
        out.append("/>\n")
        out.append("          <p:cNvGraphicFramePr><a:graphicFrameLocks noGrp=\"1\"/></p:cNvGraphicFramePr>\n")
        out.append("          <p:nvPr/>\n")
        out.append("        </p:nvGraphicFramePr>\n")
        out.append("        <p:xfrm><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></p:xfrm>\n")
        out.append("        <a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/table\">\n")
        out.append("          <a:tbl>\n")
        out.append("            <a:tblPr firstRow=\"1\" bandRow=\"1\"/>\n")
        out.append("            <a:tblGrid>\n")
        colFracs.forEach { cf ->
            out.append("              <a:gridCol w=\"${(cf * w).roundToInt().coerceAtLeast(1)}\"/>\n")
        }
        out.append("            </a:tblGrid>\n")
        el.rows.forEachIndexed { rIdx, row ->
            val rh = (rowFracs.getOrElse(rIdx) { 1f / rowCount } * h).roundToInt().coerceAtLeast(1)
            out.append("            <a:tr h=\"$rh\">\n")
            for (cIdx in 0 until colCount) {
                val cell = row.getOrNull(cIdx)
                val vAnchor = when (cell?.verticalAlign) {
                    SlideVerticalAlign.TOP -> "t"
                    SlideVerticalAlign.BOTTOM -> "b"
                    else -> "ctr"
                }
                out.append("              <a:tc>\n")
                out.appendTextBodyXml(
                    "a:txBody",
                    SlideTextBody(
                        paragraphs = cell?.paragraphs ?: emptyList(),
                        verticalAlign = cell?.verticalAlign ?: SlideVerticalAlign.MIDDLE,
                        marginLeftPt = 4f,
                        marginTopPt = 3f,
                        marginRightPt = 4f,
                        marginBottomPt = 3f
                    )
                )
                out.append("                <a:tcPr anchor=\"$vAnchor\">\n")
                val bColor = cell?.borderColorArgb
                val bW = ((cell?.borderWidthPt ?: 0.75f) * EMU_PER_PT).roundToInt()
                if (bColor != null) {
                    val hex = rgbHex(bColor)
                    listOf("lnL", "lnR", "lnT", "lnB").forEach { tag ->
                        out.append("                  <a:$tag w=\"$bW\"><a:solidFill><a:srgbClr val=\"$hex\"/></a:solidFill></a:$tag>\n")
                    }
                }
                cell?.fillColorArgb?.let { fillColor ->
                    out.append("                  ")
                    out.appendSrgbFill(fillColor)
                    out.append("\n")
                }
                out.append("                </a:tcPr>\n")
                out.append("              </a:tc>\n")
            }
            out.append("            </a:tr>\n")
        }
        out.append("          </a:tbl>\n")
        out.append("        </a:graphicData></a:graphic>\n")
        out.append("      </p:graphicFrame>\n")
    }

    private fun StringBuilder.appendTextBodyXml(rootTag: String, tb: SlideTextBody) {
        val anchor = when (tb.verticalAlign) {
            SlideVerticalAlign.TOP -> "t"
            SlideVerticalAlign.MIDDLE -> "ctr"
            SlideVerticalAlign.BOTTOM -> "b"
        }
        val lIns = (tb.marginLeftPt * EMU_PER_PT).roundToInt()
        val tIns = (tb.marginTopPt * EMU_PER_PT).roundToInt()
        val rIns = (tb.marginRightPt * EMU_PER_PT).roundToInt()
        val bIns = (tb.marginBottomPt * EMU_PER_PT).roundToInt()
        val wrapAttr = if (tb.wordWrap) "square" else "none"

        append("        <$rootTag>\n")
        append("          <a:bodyPr wrap=\"$wrapAttr\" lIns=\"$lIns\" tIns=\"$tIns\" rIns=\"$rIns\" bIns=\"$bIns\" anchor=\"$anchor\"/>\n")
        append("          <a:lstStyle/>\n")
        val paragraphs = tb.paragraphs.ifEmpty {
            listOf(SlideParagraph(runs = listOf(SlideTextRun(text = ""))))
        }
        for (p in paragraphs) {
            val algn = when (p.align) {
                SlideTextAlign.LEFT -> "l"
                SlideTextAlign.CENTER -> "ctr"
                SlideTextAlign.RIGHT -> "r"
                SlideTextAlign.JUSTIFY -> "just"
            }
            val marL = (p.marginLeftPt * EMU_PER_PT).roundToInt()
            val indent = (p.indentPt * EMU_PER_PT).roundToInt()
            append("          <a:p>\n")
            append("            <a:pPr algn=\"$algn\" lvl=\"${p.indentLevel.coerceIn(0, 8)}\"")
            if (marL > 0) append(" marL=\"$marL\"")
            if (indent != 0) append(" indent=\"$indent\"")
            append(">\n")
            if (p.spaceBeforePt > 0f) {
                append("              <a:spcBef><a:spcPts val=\"${(p.spaceBeforePt * 100f).roundToInt()}\"/></a:spcBef>\n")
            }
            if (p.spaceAfterPt >= 0f) {
                append("              <a:spcAft><a:spcPts val=\"${(p.spaceAfterPt * 100f).roundToInt()}\"/></a:spcAft>\n")
            }
            if (p.lineSpacingMult > 0f) {
                append("              <a:lnSpc><a:spcPct val=\"${(p.lineSpacingMult * 100000f).roundToInt()}\"/></a:lnSpc>\n")
            }
            when (p.bulletKind) {
                SlideBulletKind.NONE -> append("              <a:buNone/>\n")
                SlideBulletKind.NUMBERED -> {
                    p.bulletColorArgb?.let { bc ->
                        append("              <a:buClr>")
                        appendSrgbClr(bc)
                        append("</a:buClr>\n")
                    }
                    append("              <a:buAutoNum type=\"arabicPeriod\" startAt=\"${p.bulletNumberStart.coerceAtLeast(1)}\"/>\n")
                }
                SlideBulletKind.BULLET -> {
                    p.bulletColorArgb?.let { bc ->
                        append("              <a:buClr>")
                        appendSrgbClr(bc)
                        append("</a:buClr>\n")
                    }
                    append("              <a:buChar char=\"${escXml(p.bullet ?: "•")}\"/>\n")
                }
            }
            append("            </a:pPr>\n")

            for (r in p.runs) {
                val sz = (r.fontSizePt.coerceIn(6f, 144f) * 100f).roundToInt()
                val bAttr = if (r.bold) "1" else "0"
                val iAttr = if (r.italic) "1" else "0"
                val uAttr = if (r.underline) " sng" else ""
                append("            <a:r>\n")
                append("              <a:rPr lang=\"en-US\" sz=\"$sz\" b=\"$bAttr\" i=\"$iAttr\"")
                if (r.underline) append(" u=\"sng\"")
                if (r.strikethrough) append(" strike=\"sngStrike\"")
                if (r.baselineOffset != 0) append(" baseline=\"${r.baselineOffset}\"")
                append(" dirty=\"0\">\n")
                if (r.textOutlineColorArgb != null && r.textOutlineWidthPt > 0f) {
                    val outW = (r.textOutlineWidthPt.coerceIn(0.4f, 8f) * EMU_PER_PT).roundToInt()
                    append("                <a:ln w=\"$outW\">")
                    appendSrgbFill(r.textOutlineColorArgb)
                    append("</a:ln>\n")
                }
                append("                ")
                appendSrgbFill(r.colorArgb)
                append("\n")
                if (r.shadow) {
                    val shCol = r.shadowColorArgb ?: 0x96000000.toInt()
                    val blurEmu = (r.shadowRadiusPt.coerceIn(0.6f, 10f) * EMU_PER_PT).roundToInt()
                    val distEmu = (r.shadowRadiusPt.coerceIn(0.6f, 10f) * 0.8f * EMU_PER_PT).roundToInt()
                    append("                <a:effectLst><a:outerShdw blurRad=\"$blurEmu\" dist=\"$distEmu\" dir=\"2700000\">")
                    appendSrgbClr(shCol)
                    append("</a:outerShdw></a:effectLst>\n")
                }
                r.highlightColorArgb?.let { hi ->
                    append("                <a:highlight>")
                    appendSrgbClr(hi)
                    append("</a:highlight>\n")
                }
                if (r.fontFamily.isNotBlank()) {
                    val fam = escXml(r.fontFamily)
                    append("                <a:latin typeface=\"$fam\"/><a:ea typeface=\"$fam\"/><a:cs typeface=\"$fam\"/>\n")
                }
                append("              </a:rPr>\n")
                append("              <a:t xml:space=\"preserve\">${escXml(r.text)}</a:t>\n")
                append("            </a:r>\n")
            }
            append("            <a:endParaRPr lang=\"en-US\"/>\n")
            append("          </a:p>\n")
        }
        append("        </$rootTag>\n")
    }

    private fun StringBuilder.appendFillXml(fill: SlideFill, mediaRelId: String?, opacityScale: Float = 1f) {
        when (fill) {
            is SlideFill.Solid -> appendSrgbFill(fill.colorArgb, opacityScale)
            is SlideFill.LinearGradient -> {
                val ang = ((fill.angleDeg % 360f + 360f) % 360f * 60000f).roundToInt()
                append("<a:gradFill><a:gsLst>")
                fill.colors.forEachIndexed { idx, col ->
                    val stop = fill.stops.getOrNull(idx)
                        ?: if (fill.colors.size <= 1) 0f else idx.toFloat() / (fill.colors.size - 1)
                    val pos = (stop.coerceIn(0f, 1f) * 100000f).roundToInt()
                    append("<a:gs pos=\"$pos\">")
                    appendSrgbClr(col, opacityScale)
                    append("</a:gs>")
                }
                append("</a:gsLst><a:lin ang=\"$ang\" scaled=\"1\"/></a:gradFill>")
            }
            is SlideFill.ImageFill -> {
                if (!mediaRelId.isNullOrBlank()) {
                    append("<a:blipFill><a:blip r:embed=\"$mediaRelId\"/><a:stretch><a:fillRect/></a:stretch></a:blipFill>")
                } else {
                    append("<a:solidFill><a:srgbClr val=\"FFFFFF\"/></a:solidFill>")
                }
            }
        }
    }

    private fun StringBuilder.appendStrokeXml(stroke: SlideStroke, opacityScale: Float = 1f) {
        val w = (stroke.widthPt.coerceAtLeast(0.25f) * EMU_PER_PT).roundToInt()
        append("<a:ln w=\"$w\">")
        appendSrgbFill(stroke.colorArgb, opacityScale)
        if (stroke.dashed) append("<a:prstDash val=\"dash\"/>")
        append("</a:ln>")
    }

    private fun StringBuilder.appendSrgbFill(colorArgb: Int, opacityScale: Float = 1f) {
        append("<a:solidFill>")
        appendSrgbClr(colorArgb, opacityScale)
        append("</a:solidFill>")
    }

    private fun StringBuilder.appendSrgbClr(colorArgb: Int, opacityScale: Float = 1f) {
        val hex = rgbHex(colorArgb)
        val alphaChannel = (colorArgb ushr 24) and 0xFF
        val alpha = (alphaChannel / 255f * opacityScale).coerceIn(0f, 1f)
        append("<a:srgbClr val=\"$hex\">")
        if (alpha < 0.999f) {
            append("<a:alpha val=\"${(alpha * 100000f).roundToInt()}\"/>")
        }
        append("</a:srgbClr>")
    }

    private fun appendTransitionXml(out: StringBuilder, transition: SlideTransitionSpec) {
        if (transition.type == SlideTransitionType.NONE) return
        val durMs = (transition.durationSec.coerceIn(0.15f, 5f) * 1000f).roundToInt()
        val spd = when {
            durMs <= 450 -> "fast"
            durMs <= 850 -> "med"
            else -> "slow"
        }
        out.append("  <p:transition spd=\"$spd\">\n")
        when (transition.type) {
            SlideTransitionType.CUT -> out.append("    <p:cut/>\n")
            SlideTransitionType.FADE -> out.append("    <p:fade/>\n")
            SlideTransitionType.PUSH -> out.append("    <p:push dir=\"${transition.direction}\"/>\n")
            SlideTransitionType.WIPE -> out.append("    <p:wipe dir=\"${transition.direction}\"/>\n")
            SlideTransitionType.SPLIT -> out.append("    <p:split/>\n")
            SlideTransitionType.REVEAL -> out.append("    <p:strips/>\n")
            SlideTransitionType.COVER -> out.append("    <p:cover dir=\"${transition.direction}\"/>\n")
            SlideTransitionType.ZOOM -> out.append("    <p:zoom/>\n")
            SlideTransitionType.NONE -> Unit
        }
        out.append("  </p:transition>\n")
    }

    private fun appendTimingXml(
        out: StringBuilder,
        animatedPairs: List<Pair<Int, SlideVisualElement>>
    ) {
        val flatAnims = mutableListOf<Pair<Int, SlideObjectAnimation>>()
        for ((spid, el) in animatedPairs) {
            for (anim in el.animations) {
                flatAnims += spid to anim
            }
        }
        if (flatAnims.isEmpty()) return

        out.append("  <p:timing><p:tnLst><p:par><p:cTn id=\"1\" dur=\"indefinite\" restart=\"never\" nodeType=\"tmRoot\"><p:childTnLst><p:seq concurrent=\"1\" nextAc=\"seek\"><p:cTn id=\"2\" dur=\"indefinite\" nodeType=\"mainSeq\"><p:childTnLst>\n")
        var nodeId = 3
        flatAnims.sortedBy { it.second.orderIndex }.forEach { (spid, anim) ->
            val presetClass = when (anim.category) {
                AnimationCategory.ENTRANCE -> "entr"
                AnimationCategory.EMPHASIS -> "emph"
                AnimationCategory.EXIT -> "exit"
            }
            val durMs = (anim.durationSec.coerceIn(0.15f, 5f) * 1000f).roundToInt()
            val cTn1 = nodeId++
            val cTn2 = nodeId++
            val cTn3 = nodeId++
            val cTn4 = nodeId++
            val nodeType = when (anim.trigger) {
                AnimationTrigger.WITH_PREVIOUS -> "withEffect"
                AnimationTrigger.AFTER_PREVIOUS -> "afterEffect"
                AnimationTrigger.ON_CLICK -> "clickEffect"
            }
            out.append("    <p:par><p:cTn id=\"$cTn1\" fill=\"hold\"><p:stCondLst><p:cond delay=\"indefinite\"/></p:stCondLst><p:childTnLst>")
            out.append("<p:par><p:cTn id=\"$cTn2\" fill=\"hold\"><p:stCondLst><p:cond delay=\"0\"/></p:stCondLst><p:childTnLst>")
            out.append("<p:par><p:cTn id=\"$cTn3\" presetID=\"${anim.effect.presetId}\" presetClass=\"$presetClass\" presetSubtype=\"0\" fill=\"hold\" nodeType=\"$nodeType\"><p:stCondLst><p:cond delay=\"0\"/></p:stCondLst><p:childTnLst>")
            out.append("<p:animEffect transition=\"in\" filter=\"fade\"><p:cBhvr><p:cTn id=\"$cTn4\" dur=\"$durMs\"/><p:tgtEl><p:spTgt spid=\"$spid\"/></p:tgtEl></p:cBhvr></p:animEffect>")
            out.append("</p:childTnLst></p:cTn></p:par></p:childTnLst></p:cTn></p:par></p:childTnLst></p:cTn></p:par>\n")
        }
        out.append("  </p:childTnLst></p:cTn></p:seq></p:childTnLst></p:cTn></p:par></p:tnLst></p:timing>\n")
    }

    private fun buildNotesSlideXml(notesText: String): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        append("<p:notes xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\">\n")
        append("  <p:cSld><p:spTree>\n")
        append("    <p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>\n")
        append("    <p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>\n")
        append("    <p:sp><p:nvSpPr><p:cNvPr id=\"2\" name=\"Notes Placeholder\"/><p:cNvSpPr><a:spLocks noGrp=\"1\"/></p:cNvSpPr><p:nvPr><p:ph type=\"body\" idx=\"1\"/></p:nvPr></p:nvSpPr><p:spPr/>\n")
        append("      <p:txBody><a:bodyPr/><a:lstStyle/>\n")
        notesText.split('\n').forEach { line ->
            append("        <a:p><a:r><a:rPr lang=\"en-US\" sz=\"1200\"/><a:t xml:space=\"preserve\">${escXml(line)}</a:t></a:r></a:p>\n")
        }
        append("      </p:txBody></p:sp></p:spTree></p:cSld>\n")
        append("</p:notes>\n")
    }

    private fun buildNotesSlideRelsXml(slideNum: Int): String = buildRelsXml(
        listOf(
            RelRecord(
                id = "rId1",
                type = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide",
                target = "../slides/slide$slideNum.xml"
            )
        )
    )

    private fun buildCommentAuthorsXml(authors: Map<String, Pair<Int, String>>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        append("<p:cmAuthorLst xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\">\n")
        for ((name, pair) in authors) {
            append("  <p:cmAuthor id=\"${pair.first}\" name=\"${escXml(name)}\" initials=\"${escXml(pair.second)}\" lastIdx=\"1\" clrIdx=\"${pair.first % 6}\"/>\n")
        }
        append("</p:cmAuthorLst>\n")
    }

    private fun buildCommentsXml(
        slide: PptxSlide,
        authors: Map<String, Pair<Int, String>>,
        slideW: Int,
        slideH: Int
    ): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        append("<p:cmLst xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\">\n")
        slide.comments.forEachIndexed { idx, cm ->
            val authorId = authors[cm.author.ifBlank { "Paperly User" }]?.first ?: 0
            val px = (cm.xFrac * (slideW / EMU_PER_PT) * 8f).roundToInt()
            val py = (cm.yFrac * (slideH / EMU_PER_PT) * 8f).roundToInt()
            val dt = cm.createdAtIso.ifBlank { "2026-01-01T00:00:00.000" }
            append("  <p:cm authorId=\"$authorId\" dt=\"${escXml(dt)}\" idx=\"${idx + 1}\">\n")
            append("    <p:pos x=\"$px\" y=\"$py\"/>\n")
            append("    <p:text>${escXml(cm.text)}</p:text>\n")
            append("  </p:cm>\n")
        }
        append("</p:cmLst>\n")
    }

    private data class RelRecord(
        val id: String,
        val type: String,
        val target: String,
        val targetMode: String = ""
    )

    private fun parseExistingRels(bytes: ByteArray?): List<RelRecord> {
        if (bytes == null) return emptyList()
        val list = mutableListOf<RelRecord>()
        runCatching {
            val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
                .newDocumentBuilder()
                .parse(bytes.inputStream())
            val nodes = doc.documentElement.getElementsByTagName("Relationship")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? org.w3c.dom.Element ?: continue
                val id = el.getAttribute("Id")
                val type = el.getAttribute("Type")
                val target = el.getAttribute("Target")
                val mode = el.getAttribute("TargetMode")
                if (id.isNotBlank() && type.isNotBlank() && target.isNotBlank()) {
                    list.add(RelRecord(id, type, target, mode))
                }
            }
        }
        return list
    }

    private fun buildRelsXml(rels: List<RelRecord>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">\n")
        for (r in rels) {
            append("  <Relationship Id=\"${escXml(r.id)}\" Type=\"${escXml(r.type)}\" Target=\"${escXml(r.target)}\"")
            if (r.targetMode.isNotBlank()) append(" TargetMode=\"${escXml(r.targetMode)}\"")
            append("/>\n")
        }
        append("</Relationships>\n")
    }

    private fun buildPresentationRels(
        basePresRelsBytes: ByteArray?,
        slideRelEntries: List<Triple<String, String, String>>,
        hasCommentAuthors: Boolean
    ): List<RelRecord> {
        val existing = parseExistingRels(basePresRelsBytes)
        val nonSlide = existing.filterNot {
            it.type.endsWith("/slide", ignoreCase = true) ||
                it.type.endsWith("/commentAuthors", ignoreCase = true)
        }.toMutableList()
        if (nonSlide.none { it.type.endsWith("/slideMaster", ignoreCase = true) }) {
            nonSlide += RelRecord("rIdMaster1", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster", "slideMasters/slideMaster1.xml")
        }
        if (nonSlide.none { it.type.endsWith("/theme", ignoreCase = true) }) {
            nonSlide += RelRecord("rIdTheme1", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme", "theme/theme1.xml")
        }
        if (nonSlide.none { it.type.endsWith("/presProps", ignoreCase = true) }) {
            nonSlide += RelRecord("rIdPresProps", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/presProps", "presProps.xml")
        }
        if (nonSlide.none { it.type.endsWith("/viewProps", ignoreCase = true) }) {
            nonSlide += RelRecord("rIdViewProps", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/viewProps", "viewProps.xml")
        }
        if (nonSlide.none { it.type.endsWith("/tableStyles", ignoreCase = true) }) {
            nonSlide += RelRecord("rIdTableStyles", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/tableStyles", "tableStyles.xml")
        }

        val usedIds = nonSlide.map { it.id }.toMutableSet()
        var seq = 100
        fun uniqueId(preferred: String): String {
            if (!usedIds.contains(preferred)) {
                usedIds.add(preferred)
                return preferred
            }
            while (usedIds.contains("rId$seq")) seq++
            val picked = "rId$seq"
            usedIds.add(picked)
            return picked
        }

        val combined = mutableListOf<RelRecord>()
        combined += nonSlide
        slideRelEntries.forEach { (_, type, target) ->
            val idxNum = target.removePrefix("slides/slide").removeSuffix(".xml").toIntOrNull() ?: seq
            val rId = uniqueId("rIdSld$idxNum")
            combined += RelRecord(rId, type, target)
        }
        if (hasCommentAuthors) {
            combined += RelRecord(
                id = uniqueId("rIdCommentAuthors"),
                type = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/commentAuthors",
                target = "commentAuthors.xml"
            )
        }
        return combined
    }

    private fun buildPresentationXml(
        basePresXmlBytes: ByteArray?,
        slideW: Int,
        slideH: Int,
        slideCount: Int
    ): String {
        val masterRId = parseExistingRels(null).let { "rIdMaster1" }
        // Inspect existing sldMasterIdLst if any from basePresXmlBytes
        var preservedMasterSection = "<p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"$masterRId\"/></p:sldMasterIdLst>"
        if (basePresXmlBytes != null) {
            runCatching {
                val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
                    .newDocumentBuilder().parse(basePresXmlBytes.inputStream())
                val root = doc.documentElement
                val mLst = root.getElementsByTagName("p:sldMasterIdLst").item(0)
                    ?: root.getElementsByTagName("sldMasterIdLst").item(0)
                if (mLst != null) {
                    val sw = java.io.StringWriter()
                    javax.xml.transform.TransformerFactory.newInstance().newTransformer().apply {
                        setOutputProperty(javax.xml.transform.OutputKeys.OMIT_XML_DECLARATION, "yes")
                    }.transform(javax.xml.transform.dom.DOMSource(mLst), javax.xml.transform.stream.StreamResult(sw))
                    val s = sw.toString()
                    if (s.isNotBlank()) preservedMasterSection = s
                }
            }
        }
        // Check actual rel id for slideMaster in ppt/_rels/presentation.xml.rels was handled cleanly by matching either existing rId or rIdMaster1
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
            append("<p:presentation xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\">\n")
            append("  $preservedMasterSection\n")
            append("  <p:sldIdLst>\n")
            for (i in 1..slideCount) {
                val slideIdNum = 255 + i
                append("    <p:sldId id=\"$slideIdNum\" r:id=\"rIdSld$i\"/>\n")
            }
            append("  </p:sldIdLst>\n")
            val szType = if (slideW > slideH * 1.5f) "screen16x9" else "screen4x3"
            append("  <p:sldSz cx=\"$slideW\" cy=\"$slideH\" type=\"$szType\"/>\n")
            append("  <p:notesSz cx=\"6858000\" cy=\"9144000\"/>\n")
            append("</p:presentation>\n")
        }
    }

    private fun buildContentTypesXml(
        allEntries: Set<String>,
        slidePaths: List<String>,
        notePaths: List<String>,
        commentPaths: List<String>,
        hasCommentAuthors: Boolean
    ): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">\n")
        append("  <Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>\n")
        append("  <Default Extension=\"xml\" ContentType=\"application/xml\"/>\n")
        if (allEntries.any { it.endsWith(".png", true) }) append("  <Default Extension=\"png\" ContentType=\"image/png\"/>\n")
        if (allEntries.any { it.endsWith(".jpg", true) }) append("  <Default Extension=\"jpg\" ContentType=\"image/jpeg\"/>\n")
        if (allEntries.any { it.endsWith(".jpeg", true) }) append("  <Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/>\n")
        if (allEntries.any { it.endsWith(".webp", true) }) append("  <Default Extension=\"webp\" ContentType=\"image/webp\"/>\n")
        if (allEntries.any { it.endsWith(".gif", true) }) append("  <Default Extension=\"gif\" ContentType=\"image/gif\"/>\n")
        if (allEntries.any { it.endsWith(".emf", true) }) append("  <Default Extension=\"emf\" ContentType=\"image/x-emf\"/>\n")
        if (allEntries.any { it.endsWith(".wmf", true) }) append("  <Default Extension=\"wmf\" ContentType=\"image/x-wmf\"/>\n")
        if (allEntries.any { it.endsWith(".mp3", true) }) append("  <Default Extension=\"mp3\" ContentType=\"audio/mpeg\"/>\n")
        if (allEntries.any { it.endsWith(".wav", true) }) append("  <Default Extension=\"wav\" ContentType=\"audio/wav\"/>\n")
        if (allEntries.any { it.endsWith(".mp4", true) }) append("  <Default Extension=\"mp4\" ContentType=\"video/mp4\"/>\n")

        append("  <Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/>\n")
        append("  <Override PartName=\"/ppt/presProps.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presProps+xml\"/>\n")
        append("  <Override PartName=\"/ppt/viewProps.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.viewProps+xml\"/>\n")
        append("  <Override PartName=\"/ppt/tableStyles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.tableStyles+xml\"/>\n")

        allEntries.filter { it.startsWith("ppt/theme/theme") && it.endsWith(".xml") }.forEach {
            append("  <Override PartName=\"/$it\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>\n")
        }
        allEntries.filter { it.startsWith("ppt/slideMasters/slideMaster") && it.endsWith(".xml") }.forEach {
            append("  <Override PartName=\"/$it\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml\"/>\n")
        }
        allEntries.filter { it.startsWith("ppt/slideLayouts/slideLayout") && it.endsWith(".xml") }.forEach {
            append("  <Override PartName=\"/$it\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml\"/>\n")
        }
        slidePaths.forEach {
            append("  <Override PartName=\"/$it\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>\n")
        }
        notePaths.forEach {
            append("  <Override PartName=\"/$it\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.notesSlide+xml\"/>\n")
        }
        commentPaths.forEach {
            append("  <Override PartName=\"/$it\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.comments+xml\"/>\n")
        }
        if (hasCommentAuthors) {
            append("  <Override PartName=\"/ppt/commentAuthors.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.commentAuthors+xml\"/>\n")
        }
        append("</Types>\n")
    }

    private fun buildRootRelsXml(): String = buildRelsXml(
        listOf(
            RelRecord(
                id = "rId1",
                type = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument",
                target = "ppt/presentation.xml"
            )
        )
    )

    private fun buildThemeXml(theme: PresentationThemeSpec): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="${escXml(theme.name)}">
          <a:themeElements>
            <a:clrScheme name="${escXml(theme.name)}">
              <a:dk1><a:srgbClr val="${rgbHex(theme.titleColorArgb)}"/></a:dk1>
              <a:lt1><a:srgbClr val="${rgbHex(theme.backgroundColorArgb)}"/></a:lt1>
              <a:dk2><a:srgbClr val="${rgbHex(theme.bodyColorArgb)}"/></a:dk2>
              <a:lt2><a:srgbClr val="F3F4F6"/></a:lt2>
              <a:accent1><a:srgbClr val="${rgbHex(theme.primaryColorArgb)}"/></a:accent1>
              <a:accent2><a:srgbClr val="${rgbHex(theme.accentColorArgb)}"/></a:accent2>
              <a:accent3><a:srgbClr val="10B981"/></a:accent3>
              <a:accent4><a:srgbClr val="8B5CF6"/></a:accent4>
              <a:accent5><a:srgbClr val="0EA5E9"/></a:accent5>
              <a:accent6><a:srgbClr val="F59E0B"/></a:accent6>
              <a:hlink><a:srgbClr val="0284C7"/></a:hlink>
              <a:folHlink><a:srgbClr val="7C3AED"/></a:folHlink>
            </a:clrScheme>
            <a:fontScheme name="${escXml(theme.name)}">
              <a:majorFont><a:latin typeface="${escXml(theme.titleFontFamily)}"/><a:ea typeface=""/><a:cs typeface=""/></a:majorFont>
              <a:minorFont><a:latin typeface="${escXml(theme.bodyFontFamily)}"/><a:ea typeface=""/><a:cs typeface=""/></a:minorFont>
            </a:fontScheme>
            <a:fmtScheme name="Office">
              <a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst>
              <a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w="25400"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w="38100"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst>
              <a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>
              <a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst>
            </a:fmtScheme>
          </a:themeElements>
        </a:theme>
    """.trimIndent()

    private fun buildSlideMasterXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
          <p:cSld><p:bg><p:bgRef idx="1001"><a:schemeClr val="bg1"/></p:bgRef></p:bg><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr></p:spTree></p:cSld>
          <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
          <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
        </p:sldMaster>
    """.trimIndent()

    private fun buildSlideMasterRelsXml(): String = buildRelsXml(
        listOf(
            RelRecord("rId1", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout", "../slideLayouts/slideLayout1.xml"),
            RelRecord("rId2", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme", "../theme/theme1.xml")
        )
    )

    private fun buildSlideLayoutXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank" preserve="1">
          <p:cSld name="Blank"><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr></p:spTree></p:cSld>
          <p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>
        </p:sldLayout>
    """.trimIndent()

    private fun buildSlideLayoutRelsXml(): String = buildRelsXml(
        listOf(
            RelRecord("rId1", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster", "../slideMasters/slideMaster1.xml")
        )
    )

    private fun buildPresPropsXml(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><p:presentationPr xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\"/>"

    private fun buildViewPropsXml(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><p:viewPr xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\"/>"

    private fun buildTableStylesXml(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><a:tblStyleLst xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" def=\"{5C22544A-7EE6-4342-B048-85BDC9FD1C3A}\"/>"

    private fun shapeKindToPrst(kind: SlideShapeKind): String = when (kind) {
        SlideShapeKind.RECTANGLE -> "rect"
        SlideShapeKind.ROUND_RECT -> "roundRect"
        SlideShapeKind.ELLIPSE -> "ellipse"
        SlideShapeKind.LINE -> "line"
        SlideShapeKind.TRIANGLE -> "triangle"
        SlideShapeKind.RIGHT_TRIANGLE -> "rtTriangle"
        SlideShapeKind.DIAMOND -> "diamond"
        SlideShapeKind.ARROW_RIGHT -> "rightArrow"
        SlideShapeKind.ARROW_LEFT -> "leftArrow"
        SlideShapeKind.ARROW_UP -> "upArrow"
        SlideShapeKind.ARROW_DOWN -> "downArrow"
        SlideShapeKind.DOUBLE_ARROW_H -> "leftRightArrow"
        SlideShapeKind.PARALLELOGRAM -> "parallelogram"
        SlideShapeKind.TRAPEZOID -> "trapezoid"
        SlideShapeKind.PENTAGON -> "pentagon"
        SlideShapeKind.HEXAGON -> "hexagon"
        SlideShapeKind.STAR -> "star5"
        SlideShapeKind.STAR_8 -> "star8"
        SlideShapeKind.CLOUD -> "cloud"
        SlideShapeKind.CALLOUT_RECT -> "wedgeRectCallout"
        SlideShapeKind.CALLOUT_OVAL -> "wedgeEllipseCallout"
        SlideShapeKind.FLOWCHART_PROCESS -> "flowChartProcess"
        SlideShapeKind.FLOWCHART_DECISION -> "flowChartDecision"
        SlideShapeKind.FLOWCHART_TERMINATOR -> "flowChartTerminator"
        SlideShapeKind.BRACE_LEFT -> "leftBrace"
        SlideShapeKind.BRACE_RIGHT -> "rightBrace"
        SlideShapeKind.CUSTOM_PATH -> "rect"
    }

    private fun relsPathForPart(partPath: String): String {
        val dir = partPath.substringBeforeLast('/', "")
        val file = partPath.substringAfterLast('/')
        return if (dir.isEmpty()) "_rels/$file.rels" else "$dir/_rels/$file.rels"
    }

    private fun resolveRelative(basePart: String, relativeTarget: String): String {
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

    private fun detectImageExt(bytes: ByteArray): String {
        if (bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte()) return "png"
        if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) return "jpg"
        if (bytes.size >= 12 && bytes[0] == 'R'.code.toByte() && bytes[8] == 'W'.code.toByte()) return "webp"
        if (bytes.size >= 4 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte()) return "gif"
        val mime = runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            opts.outMimeType?.lowercase()
        }.getOrNull()
        return when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
    }

    private fun sha1Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun rgbHex(argb: Int): String = "%06X".format(argb and 0xFFFFFF)

    private fun escXml(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\t', '\n', '\r' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }
}
