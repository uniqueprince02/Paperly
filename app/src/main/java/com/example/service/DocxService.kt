package com.example.service

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.model.BlockAlignment
import com.example.model.RichBlock
import com.example.model.RichBlockType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

data class DocxRenderedHtml(
    val html: String,
    val baseUrl: String?,
    val pageWidthPt: Float = 595f,
    val pageHeightPt: Float = 842f,
    val pageCount: Int = 1,
    val viewportCssWidthPx: Int = 817
)

class DocxService {

    suspend fun readDocx(file: File, mediaDir: File? = null): List<RichBlock> = withContext(Dispatchers.IO) {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(FileInputStream(file)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }
        val xmlBytes = entries["word/document.xml"]
            ?: throw IllegalStateException("Invalid DOCX: missing word/document.xml")

        val hasMedia = entries.keys.any { it.startsWith("word/media/", ignoreCase = true) }
        val resolvedMediaDir = if (hasMedia) {
            (mediaDir ?: File(
                System.getProperty("java.io.tmpdir") ?: ".",
                "paperly_docx_media_${file.nameWithoutExtension}_${file.length()}"
            )).also { dir ->
                dir.mkdirs()
                for ((name, bytes) in entries) {
                    if (name.startsWith("word/media/", ignoreCase = true)) {
                        val relPath = name.removePrefix("word/")
                        val outFile = File(dir, relPath)
                        outFile.parentFile?.mkdirs()
                        outFile.writeBytes(bytes)
                    }
                }
            }
        } else {
            null
        }

        val relsMap = parseRelationships(entries["word/_rels/document.xml.rels"])
        val stylesMap = parseStyles(entries["word/styles.xml"])
        val numberingMap = parseNumbering(entries["word/numbering.xml"])
        parseDocumentXmlDom(xmlBytes, relsMap, stylesMap, numberingMap, resolvedMediaDir)
    }

    private fun parseDocumentXmlDom(
        xmlBytes: ByteArray,
        relsMap: Map<String, DocxRel>,
        stylesMap: Map<String, DocxStyleDef>,
        numberingMap: DocxNumberingDef,
        mediaDir: File?
    ): List<RichBlock> {
        val doc = parseDom(xmlBytes)
        val body = findFirstChild(doc.documentElement, "w:body")
            ?: return listOf(RichBlock(text = ""))

        val sectPr = findLastChild(body, "w:sectPr")
        val pgSzEl = sectPr?.let { findFirstChild(it, "w:pgSz") }
        val pgMarEl = sectPr?.let { findFirstChild(it, "w:pgMar") }
        val pageWidthPt = (pgSzEl?.getAttribute("w:w")?.toFloatOrNull()?.div(20f) ?: 595f).coerceIn(360f, 1100f)
        val marginLeftPt = (pgMarEl?.getAttribute("w:left")?.toFloatOrNull()?.div(20f) ?: 54f).coerceIn(0f, 120f)
        val marginRightPt = (pgMarEl?.getAttribute("w:right")?.toFloatOrNull()?.div(20f) ?: 54f).coerceIn(0f, 120f)
        val printableWidthPt = (pageWidthPt - marginLeftPt - marginRightPt).coerceAtLeast(240f)

        val ctx = DocxHtmlRenderContext(relsMap = relsMap, stylesMap = stylesMap, numberingMap = numberingMap)
        val blocks = mutableListOf<RichBlock>()

        fun extractTableRows(tbl: Element): List<List<String>> {
            val rows = mutableListOf<List<String>>()
            for (tr in findDirectChildren(tbl, "w:tr")) {
                val row = mutableListOf<String>()
                for (tc in findDirectChildren(tr, "w:tc")) {
                    val cellText = findDirectChildren(tc, "w:p").joinToString(" ") { pEl ->
                        collectParagraphText(pEl).trim()
                    }.trim()
                    row.add(cellText)
                }
                if (row.isNotEmpty()) rows.add(row)
            }
            return rows
        }

        fun visitBodyNode(container: Element) {
            val children = container.childNodes
            for (i in 0 until children.length) {
                val el = children.item(i) as? Element ?: continue
                when (el.tagName) {
                    "w:tbl" -> {
                        val rows = extractTableRows(el)
                        if (rows.isNotEmpty()) {
                            blocks.add(RichBlock(type = RichBlockType.TABLE, tableRows = rows))
                        }
                    }
                    "w:sdt" -> {
                        findFirstChild(el, "w:sdtContent")?.let { visitBodyNode(it) }
                    }
                    "mc:AlternateContent" -> {
                        val choice = findFirstChild(el, "mc:Choice") ?: findFirstChild(el, "mc:Fallback")
                        if (choice != null) visitBodyNode(choice)
                    }
                    "w:p" -> {
                        val pPr = findFirstChild(el, "w:pPr")
                        val pStyle = pPr?.let { findFirstChild(it, "w:pStyle") }?.getAttribute("w:val").orEmpty()
                        val baseStyle = ctx.resolveStyle(pStyle.ifBlank { null })
                        val align = when (pPr?.let { findFirstChild(it, "w:jc") }?.getAttribute("w:val")?.lowercase()) {
                            "center" -> BlockAlignment.CENTER
                            "right", "end" -> BlockAlignment.END
                            else -> when (baseStyle.align) {
                                "center" -> BlockAlignment.CENTER
                                "right" -> BlockAlignment.END
                                else -> BlockAlignment.START
                            }
                        }
                        val numPr = pPr?.let { findFirstChild(it, "w:numPr") }
                        val numId = numPr?.let { findFirstChild(it, "w:numId") }?.getAttribute("w:val")
                        val ilvl = numPr?.let { findFirstChild(it, "w:ilvl") }?.getAttribute("w:val")?.toIntOrNull() ?: 0
                        val hasNumPr = !numId.isNullOrBlank() && numId != "0"
                        val isBulletList = hasNumPr && numberingMap.isBullet(numId!!, ilvl)
                        val hasBottomBorder = pPr?.let { findFirstChild(it, "w:pBdr") }?.let { findFirstChild(it, "w:bottom") } != null

                        val textSb = StringBuilder()
                        var pBold = baseStyle.bold ?: false
                        var pItalic = baseStyle.italic ?: false
                        var pUnderline = baseStyle.underline ?: false
                        var pStrike = false
                        var pColorHex = baseStyle.colorHex ?: "#1F1A17"
                        var pFontFamily = mapCssFontToFamilyName(baseStyle.fontFamilyCss)
                        var pFontSizeSp = baseStyle.fontSizePt?.roundToInt() ?: 16
                        var pHighlightHex: String? = null
                        var pLinkUrl: String? = null
                        val extractedImages = mutableListOf<RichBlock>()

                        fun processRunElement(r: Element) {
                            val rPr = findFirstChild(r, "w:rPr")
                            rPr?.let { rp ->
                                findFirstChild(rp, "w:b")?.let { b ->
                                    val v = b.getAttribute("w:val")
                                    if (v != "0" && !v.equals("false", true)) pBold = true
                                }
                                findFirstChild(rp, "w:i")?.let { itEl ->
                                    val v = itEl.getAttribute("w:val")
                                    if (v != "0" && !v.equals("false", true)) pItalic = true
                                }
                                findFirstChild(rp, "w:u")?.let { u ->
                                    val v = u.getAttribute("w:val")
                                    if (v.isNotBlank() && v != "none") pUnderline = true
                                }
                                findFirstChild(rp, "w:strike")?.let { st ->
                                    val v = st.getAttribute("w:val")
                                    if (v != "0" && !v.equals("false", true)) pStrike = true
                                }
                                findFirstChild(rp, "w:color")?.getAttribute("w:val")?.let(::normalizeHexColor)?.let {
                                    pColorHex = it
                                }
                                findFirstChild(rp, "w:sz")?.getAttribute("w:val")?.toFloatOrNull()?.div(2f)?.roundToInt()?.let {
                                    pFontSizeSp = it.coerceIn(10, 36)
                                }
                                findFirstChild(rp, "w:rFonts")?.let { rf ->
                                    val ascii = rf.getAttribute("w:ascii").ifBlank { rf.getAttribute("w:hAnsi") }
                                    if (ascii.isNotBlank()) pFontFamily = mapWordFontToFamilyName(ascii)
                                }
                                val hl = findFirstChild(rp, "w:highlight")?.getAttribute("w:val")?.let(::highlightNameToHex)
                                    ?: findFirstChild(rp, "w:shd")?.getAttribute("w:fill")?.let(::normalizeHexColor)
                                if (hl != null) pHighlightHex = hl
                            }

                            val rChildren = r.childNodes
                            for (j in 0 until rChildren.length) {
                                val rc = rChildren.item(j) as? Element ?: continue
                                when (rc.tagName) {
                                    "w:t", "w:delText" -> textSb.append(rc.textContent.orEmpty())
                                    "w:br" -> if (rc.getAttribute("w:type") != "page") textSb.append("\n")
                                    "w:tab" -> textSb.append("    ")
                                    "w:drawing", "mc:AlternateContent" -> {
                                        val drawing = if (rc.tagName == "w:drawing") rc else {
                                            (findFirstChild(rc, "mc:Choice") ?: findFirstChild(rc, "mc:Fallback"))
                                                ?.let { findFirstDescendant(it, "w:drawing") }
                                        }
                                        val blip = drawing?.let { findFirstDescendant(it, "a:blip") }
                                        val rId = blip?.getAttribute("r:embed")?.ifBlank { blip.getAttribute("r:link") }
                                        val rel = rId?.let { relsMap[it] }
                                        if (rel != null && !rel.isExternal && mediaDir != null) {
                                            val imgFile = File(mediaDir, rel.target)
                                            if (imgFile.exists()) {
                                                val cxPt = findFirstDescendant(drawing, "wp:extent")
                                                    ?.getAttribute("cx")?.toDoubleOrNull()?.div(12700.0)?.toFloat()
                                                val widthPct = if (cxPt != null && cxPt > 0f) {
                                                    ((cxPt / printableWidthPt) * 100f).roundToInt().coerceIn(20, 100)
                                                } else 85
                                                val descr = findFirstDescendant(drawing, "wp:docPr")?.getAttribute("descr").orEmpty()
                                                val isSig = descr.equals("Signature", ignoreCase = true)
                                                extractedImages.add(
                                                    RichBlock(
                                                        type = RichBlockType.IMAGE,
                                                        text = descr,
                                                        alignment = align,
                                                        imagePath = imgFile.absolutePath,
                                                        imageWidthPercent = widthPct,
                                                        isSignature = isSig
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    "w:pict" -> {
                                        val imageData = findFirstDescendant(rc, "v:imagedata")
                                        val rId = imageData?.getAttribute("r:id")?.ifBlank { imageData.getAttribute("o:relid") }
                                        val rel = rId?.let { relsMap[it] }
                                        if (rel != null && !rel.isExternal && mediaDir != null) {
                                            val imgFile = File(mediaDir, rel.target)
                                            if (imgFile.exists()) {
                                                extractedImages.add(
                                                    RichBlock(
                                                        type = RichBlockType.IMAGE,
                                                        alignment = align,
                                                        imagePath = imgFile.absolutePath,
                                                        imageWidthPercent = 85
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val pChildren = el.childNodes
                        for (j in 0 until pChildren.length) {
                            val pc = pChildren.item(j) as? Element ?: continue
                            when (pc.tagName) {
                                "w:r" -> processRunElement(pc)
                                "w:hyperlink" -> {
                                    val rId = pc.getAttribute("r:id")
                                    val rel = relsMap[rId]
                                    if (rel != null && rel.isExternal) pLinkUrl = rel.target
                                    for (k in 0 until pc.childNodes.length) {
                                        val hr = pc.childNodes.item(k) as? Element ?: continue
                                        if (hr.tagName == "w:r") processRunElement(hr)
                                    }
                                }
                                "w:sdt" -> {
                                    findFirstChild(pc, "w:sdtContent")?.let { sdt ->
                                        for (k in 0 until sdt.childNodes.length) {
                                            val sr = sdt.childNodes.item(k) as? Element ?: continue
                                            if (sr.tagName == "w:r") processRunElement(sr)
                                        }
                                    }
                                }
                            }
                        }

                        blocks.addAll(extractedImages)

                        val rawText = textSb.toString()
                        if (rawText.isEmpty() && extractedImages.isNotEmpty()) {
                            continue
                        }
                        if (rawText.isBlank() && hasBottomBorder) {
                            blocks.add(RichBlock(type = RichBlockType.HORIZONTAL_RULE))
                            continue
                        }

                        val type = when {
                            pStyle.contains("Heading1", true) || pStyle == "Title" -> RichBlockType.HEADING_1
                            pStyle.contains("Heading2", true) -> RichBlockType.HEADING_2
                            pStyle.contains("Heading3", true) -> RichBlockType.HEADING_3
                            pStyle.contains("Quote", true) -> RichBlockType.BLOCKQUOTE
                            hasNumPr && isBulletList -> RichBlockType.BULLET_ITEM
                            hasNumPr && !isBulletList -> RichBlockType.NUMBERED_ITEM
                            else -> RichBlockType.PARAGRAPH
                        }
                        val defaultFontSp = when (type) {
                            RichBlockType.HEADING_1 -> 24
                            RichBlockType.HEADING_2 -> 20
                            RichBlockType.HEADING_3 -> 18
                            else -> pFontSizeSp
                        }
                        blocks.add(
                            RichBlock(
                                type = type,
                                text = rawText,
                                isBold = pBold || type == RichBlockType.HEADING_1 || type == RichBlockType.HEADING_2,
                                isItalic = pItalic || type == RichBlockType.BLOCKQUOTE,
                                isUnderline = pUnderline,
                                isStrikethrough = pStrike,
                                fontSizeSp = defaultFontSp,
                                fontFamilyName = pFontFamily,
                                textColorHex = pColorHex,
                                highlightColorHex = pHighlightHex,
                                alignment = align,
                                linkUrl = pLinkUrl
                            )
                        )
                    }
                }
            }
        }

        visitBodyNode(body)
        return if (blocks.isEmpty()) listOf(RichBlock(text = "")) else blocks
    }

    private fun collectParagraphText(p: Element): String {
        val sb = StringBuilder()
        val nodes = p.getElementsByTagName("w:t")
        for (i in 0 until nodes.length) {
            sb.append(nodes.item(i)?.textContent.orEmpty())
        }
        return sb.toString()
    }

    suspend fun writeDocx(blocks: List<RichBlock>, outputFile: File): File = withContext(Dispatchers.IO) {
        data class EmbeddedMedia(
            val rId: String,
            val entryName: String,
            val targetRel: String,
            val bytes: ByteArray,
            val cxEmu: Long,
            val cyEmu: Long,
            val docPrId: Int,
            val descr: String
        )

        val mediaItems = mutableListOf<EmbeddedMedia>()
        val blockToMedia = mutableMapOf<Int, EmbeddedMedia>()
        var imgCounter = 1
        // A4 printable width = (595 - 144) = 451pt = 5,727,700 EMU
        val maxPrintableEmu = 5_727_700L

        for ((idx, block) in blocks.withIndex()) {
            if (block.type == RichBlockType.IMAGE && !block.imagePath.isNullOrBlank()) {
                val imgFile = File(block.imagePath)
                if (imgFile.exists() && imgFile.length() > 0L) {
                    val prepared = prepareImageBytesAndSize(imgFile, block.imageRotationDeg)
                    val ext = prepared.ext
                    val rId = "rIdImg$imgCounter"
                    val entryName = "word/media/image_$imgCounter.$ext"
                    val targetRel = "media/image_$imgCounter.$ext"
                    val cx = (maxPrintableEmu * block.imageWidthPercent.coerceIn(15, 100)) / 100L
                    val aspect = (prepared.heightPx.toDouble() / prepared.widthPx.coerceAtLeast(1)).coerceIn(0.18, 2.5)
                    val cy = (cx * aspect).toLong().coerceAtLeast(300_000L)
                    val media = EmbeddedMedia(
                        rId = rId,
                        entryName = entryName,
                        targetRel = targetRel,
                        bytes = prepared.bytes,
                        cxEmu = cx,
                        cyEmu = cy,
                        docPrId = imgCounter,
                        descr = if (block.isSignature) "Signature" else "Image"
                    )
                    mediaItems.add(media)
                    blockToMedia[idx] = media
                    imgCounter++
                }
            }
        }

        ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
            fun putEntry(path: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(bytes)
                zos.closeEntry()
            }

            fun putXml(path: String, content: String) = putEntry(path, content.toByteArray(Charsets.UTF_8))

            putXml(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="png" ContentType="image/png"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Default Extension="jpeg" ContentType="image/jpeg"/>
  <Default Extension="webp" ContentType="image/webp"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""
            )

            putXml(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
            )

            if (mediaItems.isNotEmpty()) {
                val relsXml = buildString {
                    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                    append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                    for (m in mediaItems) {
                        append("""<Relationship Id="${m.rId}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="${m.targetRel}"/>""")
                    }
                    append("</Relationships>")
                }
                putXml("word/_rels/document.xml.rels", relsXml)
                for (m in mediaItems) {
                    putEntry(m.entryName, m.bytes)
                }
            }

            val bodyXml = buildString {
                for ((idx, block) in blocks.withIndex()) {
                    val alignXml = when (block.alignment) {
                        BlockAlignment.CENTER -> "<w:jc w:val=\"center\"/>"
                        BlockAlignment.END -> "<w:jc w:val=\"right\"/>"
                        BlockAlignment.START -> ""
                    }
                    if (block.type == RichBlockType.IMAGE) {
                        val media = blockToMedia[idx]
                        if (media != null) {
                            append("<w:p><w:pPr>$alignXml</w:pPr><w:r><w:drawing>")
                            append("<wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">")
                            append("<wp:extent cx=\"${media.cxEmu}\" cy=\"${media.cyEmu}\"/>")
                            append("<wp:docPr id=\"${media.docPrId}\" name=\"Picture ${media.docPrId}\" descr=\"${escapeXml(media.descr)}\"/>")
                            append("<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">")
                            append("<pic:pic>")
                            append("<pic:nvPicPr><pic:cNvPr id=\"${media.docPrId}\" name=\"${escapeXml(media.targetRel)}\"/><pic:cNvPicPr/></pic:nvPicPr>")
                            append("<pic:blipFill><a:blip r:embed=\"${media.rId}\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>")
                            append("<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"${media.cxEmu}\" cy=\"${media.cyEmu}\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr>")
                            append("</pic:pic></a:graphicData></a:graphic>")
                            append("</wp:inline></w:drawing></w:r></w:p>")
                        }
                    } else if (block.type == RichBlockType.TABLE) {
                        append("<w:tbl><w:tblPr><w:tblBorders>")
                        append("<w:top w:val=\"single\" w:sz=\"4\" w:color=\"CCCCCC\"/>")
                        append("<w:bottom w:val=\"single\" w:sz=\"4\" w:color=\"CCCCCC\"/>")
                        append("<w:left w:val=\"single\" w:sz=\"4\" w:color=\"CCCCCC\"/>")
                        append("<w:right w:val=\"single\" w:sz=\"4\" w:color=\"CCCCCC\"/>")
                        append("<w:insideH w:val=\"single\" w:sz=\"4\" w:color=\"DDDDDD\"/>")
                        append("<w:insideV w:val=\"single\" w:sz=\"4\" w:color=\"DDDDDD\"/>")
                        append("</w:tblBorders></w:tblPr>")
                        for (row in block.tableRows) {
                            append("<w:tr>")
                            for (cell in row) {
                                append("<w:tc><w:p><w:r><w:t xml:space=\"preserve\">${escapeXml(cell)}</w:t></w:r></w:p></w:tc>")
                            }
                            append("</w:tr>")
                        }
                        append("</w:tbl>")
                    } else if (block.type == RichBlockType.HORIZONTAL_RULE) {
                        append("<w:p><w:pPr><w:pBdr><w:bottom w:val=\"single\" w:sz=\"6\" w:color=\"C4501B\"/></w:pBdr></w:pPr></w:p>")
                    } else {
                        val styleXml = when (block.type) {
                            RichBlockType.HEADING_1 -> "<w:pStyle w:val=\"Heading1\"/>"
                            RichBlockType.HEADING_2 -> "<w:pStyle w:val=\"Heading2\"/>"
                            RichBlockType.HEADING_3 -> "<w:pStyle w:val=\"Heading3\"/>"
                            RichBlockType.BLOCKQUOTE -> "<w:ind w:left=\"720\"/>"
                            else -> ""
                        }
                        val prefix = when (block.type) {
                            RichBlockType.BULLET_ITEM -> "• "
                            RichBlockType.NUMBERED_ITEM -> "${idx + 1}. "
                            else -> ""
                        }
                        val cleanColor = block.textColorHex.removePrefix("#").takeIf { it.length == 6 } ?: "1F1A17"
                        val cleanHighlight = block.highlightColorHex?.removePrefix("#")?.takeIf { it.length == 6 }
                        val wordFont = familyNameToWordFont(block.fontFamilyName)
                        val szHalfPt = (block.fontSizeSp * 2).coerceIn(16, 96)
                        val rPr = buildString {
                            append("<w:rFonts w:ascii=\"$wordFont\" w:hAnsi=\"$wordFont\" w:cs=\"$wordFont\"/>")
                            if (block.isBold || block.type == RichBlockType.HEADING_1 || block.type == RichBlockType.HEADING_2) append("<w:b/>")
                            if (block.isItalic || block.type == RichBlockType.BLOCKQUOTE) append("<w:i/>")
                            if (block.isUnderline) append("<w:u w:val=\"single\"/>")
                            if (block.isStrikethrough) append("<w:strike/>")
                            append("<w:color w:val=\"$cleanColor\"/>")
                            append("<w:sz w:val=\"$szHalfPt\"/>")
                            if (cleanHighlight != null) {
                                append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$cleanHighlight\"/>")
                            }
                        }
                        append("<w:p><w:pPr>$styleXml$alignXml</w:pPr>")
                        append("<w:r><w:rPr>$rPr</w:rPr><w:t xml:space=\"preserve\">${escapeXml(prefix + block.text)}</w:t></w:r>")
                        if (!block.linkUrl.isNullOrBlank()) {
                            append("<w:r><w:rPr><w:color w:val=\"C4501B\"/><w:u w:val=\"single\"/></w:rPr><w:t xml:space=\"preserve\"> (${escapeXml(block.linkUrl)})</w:t></w:r>")
                        }
                        append("</w:p>")
                    }
                }
            }

            putXml(
                "word/document.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
  <w:body>
    $bodyXml
    <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080"/></w:sectPr>
  </w:body>
</w:document>"""
            )
        }
        outputFile
    }

    suspend fun exportToPdf(blocks: List<RichBlock>, outputFile: File): File = withContext(Dispatchers.IO) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 48
        val contentWidth = pageWidth - margin * 2

        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var y = margin.toFloat()

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - margin) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                y = margin.toFloat()
            }
        }

        for ((index, block) in blocks.withIndex()) {
            when (block.type) {
                RichBlockType.IMAGE -> {
                    val imgFile = block.imagePath?.let { File(it) }?.takeIf { it.exists() }
                    if (imgFile != null) {
                        val rawBmp = BitmapFactory.decodeFile(imgFile.absolutePath)
                        if (rawBmp != null) {
                            val bmp = rotateBitmapIfNeeded(rawBmp, block.imageRotationDeg)
                            val targetW = (contentWidth * (block.imageWidthPercent.coerceIn(20, 100) / 100f))
                            val targetH = (targetW * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1))).coerceIn(24f, 480f)
                            ensureSpace(targetH + 12f)
                            val startX = when (block.alignment) {
                                BlockAlignment.CENTER -> margin + (contentWidth - targetW) / 2f
                                BlockAlignment.END -> margin + (contentWidth - targetW)
                                BlockAlignment.START -> margin.toFloat()
                            }
                            val dest = android.graphics.RectF(startX, y, startX + targetW, y + targetH)
                            page.canvas.drawBitmap(bmp, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
                            if (bmp !== rawBmp) bmp.recycle()
                            rawBmp.recycle()
                            y += targetH + 12f
                        }
                    }
                }
                RichBlockType.HORIZONTAL_RULE -> {
                    ensureSpace(20f)
                    val linePaint = Paint().apply {
                        color = Color.parseColor("#C4501B")
                        strokeWidth = 1.5f
                    }
                    page.canvas.drawLine(margin.toFloat(), y + 8f, (pageWidth - margin).toFloat(), y + 8f, linePaint)
                    y += 20f
                }
                RichBlockType.TABLE -> {
                    val cellPaint = TextPaint().apply {
                        color = Color.parseColor("#1F1A17")
                        textSize = 11f
                        isAntiAlias = true
                    }
                    val borderPaint = Paint().apply {
                        color = Color.parseColor("#CCCCCC")
                        style = Paint.Style.STROKE
                        strokeWidth = 1f
                    }
                    for (row in block.tableRows) {
                        ensureSpace(26f)
                        val cols = row.size.coerceAtLeast(1)
                        val colW = contentWidth.toFloat() / cols
                        row.forEachIndexed { cIdx, cellText ->
                            val x0 = margin + cIdx * colW
                            page.canvas.drawRect(x0, y, x0 + colW, y + 24f, borderPaint)
                            page.canvas.drawText(cellText.take(24), x0 + 6f, y + 16f, cellPaint)
                        }
                        y += 24f
                    }
                    y += 10f
                }
                else -> {
                    val prefix = when (block.type) {
                        RichBlockType.BULLET_ITEM -> "•  "
                        RichBlockType.NUMBERED_ITEM -> "${index + 1}.  "
                        else -> ""
                    }
                    val textToDraw = prefix + block.text + if (!block.linkUrl.isNullOrBlank()) " (${block.linkUrl})" else ""
                    val styleFlags = when {
                        (block.isBold || block.type == RichBlockType.HEADING_1 || block.type == RichBlockType.HEADING_2) && block.isItalic -> Typeface.BOLD_ITALIC
                        block.isBold || block.type == RichBlockType.HEADING_1 || block.type == RichBlockType.HEADING_2 -> Typeface.BOLD
                        block.isItalic || block.type == RichBlockType.BLOCKQUOTE -> Typeface.ITALIC
                        else -> Typeface.NORMAL
                    }
                    val tp = TextPaint().apply {
                        isAntiAlias = true
                        textSize = block.fontSizeSp.toFloat().coerceIn(10f, 34f)
                        color = runCatching { Color.parseColor(block.textColorHex) }.getOrDefault(Color.parseColor("#1F1A17"))
                        typeface = Typeface.create(familyNameToTypeface(block.fontFamilyName), styleFlags)
                        isUnderlineText = block.isUnderline
                        isStrikeThruText = block.isStrikethrough
                    }
                    val layoutAlign = when (block.alignment) {
                        BlockAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
                        BlockAlignment.END -> Layout.Alignment.ALIGN_OPPOSITE
                        BlockAlignment.START -> Layout.Alignment.ALIGN_NORMAL
                    }
                    val indent = if (block.type == RichBlockType.BLOCKQUOTE) 20 else 0
                    val staticLayout = StaticLayout.Builder.obtain(
                        textToDraw.ifEmpty { " " },
                        0,
                        textToDraw.ifEmpty { " " }.length,
                        tp,
                        (contentWidth - indent).coerceAtLeast(50)
                    ).setAlignment(layoutAlign).setLineSpacing(4f, 1.15f).build()

                    ensureSpace(staticLayout.height.toFloat() + 8f)
                    page.canvas.save()
                    page.canvas.translate((margin + indent).toFloat(), y)
                    block.highlightColorHex?.let { hlHex ->
                        runCatching { Color.parseColor(hlHex) }.getOrNull()?.let { hlColor ->
                            val hlPaint = Paint().apply { color = hlColor }
                            page.canvas.drawRect(-2f, 0f, (contentWidth - indent + 2).toFloat(), staticLayout.height.toFloat(), hlPaint)
                        }
                    }
                    if (block.type == RichBlockType.BLOCKQUOTE) {
                        val bar = Paint().apply { color = Color.parseColor("#C4501B"); strokeWidth = 3f }
                        page.canvas.drawLine(-12f, 2f, -12f, staticLayout.height.toFloat(), bar)
                    }
                    staticLayout.draw(page.canvas)
                    page.canvas.restore()
                    y += staticLayout.height + 10f
                }
            }
        }

        pdf.finishPage(page)
        FileOutputStream(outputFile).use { pdf.writeTo(it) }
        pdf.close()
        outputFile
    }

    fun exportToHtml(blocks: List<RichBlock>): String = buildString {
        append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><style>")
        append("body{font-family:sans-serif;max-width:740px;margin:40px auto;line-height:1.6;color:#1F1A17;padding:0 16px;}")
        append("blockquote{border-left:4px solid #C4501B;padding-left:14px;color:#555;}")
        append("table{border-collapse:collapse;width:100%;margin:16px 0;}td{border:1px solid #ddd;padding:8px;}")
        append("</style></head><body>\n")
        for ((idx, b) in blocks.withIndex()) {
            val fontCss = familyNameToCssFont(b.fontFamilyName)
            val colorCss = b.textColorHex.takeIf { it.startsWith("#") && it.length == 7 } ?: "#1F1A17"
            val hlCss = b.highlightColorHex?.let { "background-color:$it;padding:2px 4px;" }.orEmpty()
            val pStyle = "font-family:$fontCss;color:$colorCss;font-size:${b.fontSizeSp}px;$hlCss"
            when (b.type) {
                RichBlockType.IMAGE -> if (!b.imagePath.isNullOrBlank()) {
                    val rot = if (b.imageRotationDeg % 360 != 0) "transform:rotate(${b.imageRotationDeg}deg);" else ""
                    append("<div style=\"margin:12px 0;\"><img src=\"file://${escapeHtml(b.imagePath)}\" style=\"width:${b.imageWidthPercent}%;height:auto;$rot\" alt=\"Document image\"/></div>\n")
                }
                RichBlockType.HEADING_1 -> append("<h1 style=\"$pStyle\">${escapeHtml(b.text)}</h1>\n")
                RichBlockType.HEADING_2 -> append("<h2 style=\"$pStyle\">${escapeHtml(b.text)}</h2>\n")
                RichBlockType.HEADING_3 -> append("<h3 style=\"$pStyle\">${escapeHtml(b.text)}</h3>\n")
                RichBlockType.BLOCKQUOTE -> append("<blockquote style=\"$pStyle\">${escapeHtml(b.text)}</blockquote>\n")
                RichBlockType.HORIZONTAL_RULE -> append("<hr/>\n")
                RichBlockType.BULLET_ITEM -> append("<ul style=\"$pStyle\"><li>${escapeHtml(b.text)}</li></ul>\n")
                RichBlockType.NUMBERED_ITEM -> append("<ol style=\"$pStyle\" start=\"${idx + 1}\"><li>${escapeHtml(b.text)}</li></ol>\n")
                RichBlockType.TABLE -> {
                    append("<table>")
                    for (row in b.tableRows) {
                        append("<tr>")
                        for (cell in row) append("<td>${escapeHtml(cell)}</td>")
                        append("</tr>")
                    }
                    append("</table>\n")
                }
                RichBlockType.PARAGRAPH -> {
                    var content = escapeHtml(b.text)
                    if (b.isBold) content = "<strong>$content</strong>"
                    if (b.isItalic) content = "<em>$content</em>"
                    if (b.isUnderline) content = "<u>$content</u>"
                    if (b.isStrikethrough) content = "<s>$content</s>"
                    if (!b.linkUrl.isNullOrBlank()) content += " <a href=\"${escapeHtml(b.linkUrl)}\">${escapeHtml(b.linkUrl)}</a>"
                    append("<p style=\"$pStyle\">$content</p>\n")
                }
            }
        }
        append("</body></html>")
    }

    fun exportToMarkdown(blocks: List<RichBlock>): String = buildString {
        blocks.forEachIndexed { idx, b ->
            when (b.type) {
                RichBlockType.IMAGE -> append(if (b.isSignature) "[Signature]\n\n" else "[Image]\n\n")
                RichBlockType.HEADING_1 -> append("# ${b.text}\n\n")
                RichBlockType.HEADING_2 -> append("## ${b.text}\n\n")
                RichBlockType.HEADING_3 -> append("### ${b.text}\n\n")
                RichBlockType.BLOCKQUOTE -> append("> ${b.text}\n\n")
                RichBlockType.HORIZONTAL_RULE -> append("---\n\n")
                RichBlockType.BULLET_ITEM -> append("- ${b.text}\n")
                RichBlockType.NUMBERED_ITEM -> append("${idx + 1}. ${b.text}\n")
                RichBlockType.TABLE -> {
                    b.tableRows.forEachIndexed { rIdx, row ->
                        append("| ${row.joinToString(" | ")} |\n")
                        if (rIdx == 0) append("| ${row.joinToString(" | ") { "---" }} |\n")
                    }
                    append("\n")
                }
                RichBlockType.PARAGRAPH -> {
                    var t = b.text
                    if (b.isBold) t = "**$t**"
                    if (b.isItalic) t = "*$t*"
                    if (b.isStrikethrough) t = "~~$t~~"
                    if (!b.linkUrl.isNullOrBlank()) t += " [${b.linkUrl}](${b.linkUrl})"
                    append("$t\n\n")
                }
            }
        }
    }

    fun exportToPlainText(blocks: List<RichBlock>): String = blocks.joinToString("\n\n") { b ->
        when (b.type) {
            RichBlockType.IMAGE -> if (b.isSignature) "[Signature]" else "[Image]"
            RichBlockType.HORIZONTAL_RULE -> "--------"
            RichBlockType.TABLE -> b.tableRows.joinToString("\n") { it.joinToString("\t") }
            RichBlockType.BULLET_ITEM -> "• ${b.text}"
            else -> b.text
        }
    }

    suspend fun renderDocxToHtmlDocument(
        file: File,
        mediaDir: File,
        fitLandscape: Boolean = false,
        editable: Boolean = false
    ): DocxRenderedHtml = withContext(Dispatchers.IO) {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(FileInputStream(file)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }

        val docXml = entries["word/document.xml"]
            ?: throw IllegalStateException("Invalid DOCX: missing word/document.xml")

        if (mediaDir.exists()) mediaDir.deleteRecursively()
        mediaDir.mkdirs()
        for ((name, bytes) in entries) {
            if (name.startsWith("word/media/", ignoreCase = true)) {
                val relPath = name.removePrefix("word/")
                val outFile = File(mediaDir, relPath)
                outFile.parentFile?.mkdirs()
                outFile.writeBytes(bytes)
            }
        }

        val relsMap = parseRelationships(entries["word/_rels/document.xml.rels"])
        val stylesMap = parseStyles(entries["word/styles.xml"])
        val numberingMap = parseNumbering(entries["word/numbering.xml"])

        val doc = parseDom(docXml)
        val body = findFirstChild(doc.documentElement, "w:body")
            ?: return@withContext renderBlocksToHtmlDocument(readDocx(file, mediaDir), fitLandscape, editable)

        val sectPr = findLastChild(body, "w:sectPr")
        val pgSzEl = sectPr?.let { findFirstChild(it, "w:pgSz") }
        val pgMarEl = sectPr?.let { findFirstChild(it, "w:pgMar") }

        val pageWidthPt = (pgSzEl?.getAttribute("w:w")?.toFloatOrNull()?.div(20f) ?: 595f).coerceIn(360f, 1200f)
        val pageHeightPt = (pgSzEl?.getAttribute("w:h")?.toFloatOrNull()?.div(20f) ?: 842f).coerceIn(400f, 1600f)
        val marginTopPt = (pgMarEl?.getAttribute("w:top")?.toFloatOrNull()?.div(20f) ?: 54f).coerceIn(0f, 120f)
        val marginRightPt = (pgMarEl?.getAttribute("w:right")?.toFloatOrNull()?.div(20f) ?: 54f).coerceIn(0f, 120f)
        val marginBottomPt = (pgMarEl?.getAttribute("w:bottom")?.toFloatOrNull()?.div(20f) ?: 54f).coerceIn(0f, 120f)
        val marginLeftPt = (pgMarEl?.getAttribute("w:left")?.toFloatOrNull()?.div(20f) ?: 54f).coerceIn(0f, 120f)

        val ctx = DocxHtmlRenderContext(
            relsMap = relsMap,
            stylesMap = stylesMap,
            numberingMap = numberingMap,
            nodeIndex = DocxOoxmlEditor.indexBodyElements(body),
            editable = editable
        )

        val pageBodies = renderBodyPages(body, ctx)
        val html = buildPagedDocumentHtml(
            pageBodies = pageBodies,
            pageWidthPt = pageWidthPt,
            pageHeightPt = pageHeightPt,
            marginTopPt = marginTopPt,
            marginRightPt = marginRightPt,
            marginBottomPt = marginBottomPt,
            marginLeftPt = marginLeftPt,
            defaultFontPt = ctx.defaultFontPt,
            defaultColorHex = ctx.defaultColorHex,
            defaultFontFamilyCss = ctx.defaultFontCss,
            fitLandscape = fitLandscape,
            editable = editable
        )

        val pageWidthPx = (pageWidthPt * 96f / 72f).roundToInt().coerceAtLeast(480)
        DocxRenderedHtml(
            html = html,
            baseUrl = "file://${mediaDir.absolutePath}/",
            pageWidthPt = pageWidthPt,
            pageHeightPt = pageHeightPt,
            pageCount = pageBodies.size.coerceAtLeast(1),
            viewportCssWidthPx = if (fitLandscape) 0 else pageWidthPx + 24
        )
    }

    fun renderBlocksToHtmlDocument(
        blocks: List<RichBlock>,
        fitLandscape: Boolean = false,
        editable: Boolean = false
    ): DocxRenderedHtml {
        var hasLocalImages = false
        val bodyHtml = buildString {
            for ((idx, b) in blocks.withIndex()) {
                val align = when (b.alignment) {
                    BlockAlignment.CENTER -> "center"
                    BlockAlignment.END -> "right"
                    BlockAlignment.START -> "left"
                }
                val color = b.textColorHex.takeIf { it.startsWith("#") && it.length == 7 } ?: "#1F1A17"
                val fontCss = familyNameToCssFont(b.fontFamilyName)
                val dec = buildList {
                    if (b.isUnderline) add("underline")
                    if (b.isStrikethrough) add("line-through")
                }.joinToString(" ").ifEmpty { "none" }
                val hlStyle = b.highlightColorHex?.takeIf { it.startsWith("#") && it.length == 7 }
                    ?.let { "background-color:$it;padding:1pt 4pt;border-radius:3pt;" }.orEmpty()
                val style = "text-align:$align;color:$color;font-family:$fontCss;font-size:${b.fontSizeSp}px;" +
                    (if (b.isBold) "font-weight:700;" else "") +
                    (if (b.isItalic) "font-style:italic;" else "") +
                    "text-decoration:$dec;$hlStyle"

                when (b.type) {
                    RichBlockType.IMAGE -> {
                        val path = b.imagePath
                        if (!path.isNullOrBlank()) {
                            hasLocalImages = true
                            val src = if (path.startsWith("file://") || path.startsWith("http")) path else "file://$path"
                            val rot = if (b.imageRotationDeg % 360 != 0) "transform:rotate(${b.imageRotationDeg}deg);" else ""
                            append("<div style=\"text-align:$align;margin:8pt 0;\">")
                            append("<img src=\"${escapeHtml(src)}\" style=\"width:${b.imageWidthPercent.coerceIn(15, 100)}%;max-width:100%;height:auto;display:inline-block;$rot\" alt=\"${if (b.isSignature) "Signature" else "Document image"}\"/>")
                            append("</div>")
                        }
                    }
                    RichBlockType.HEADING_1 -> append("<h1 style=\"margin:8pt 0 6pt 0;font-family:$fontCss;font-size:22pt;color:$color;border-bottom:1.2px solid #222;padding-bottom:3pt;text-align:$align;$hlStyle\">${escapeHtml(b.text)}</h1>")
                    RichBlockType.HEADING_2 -> append("<h2 style=\"margin:7pt 0 5pt 0;font-family:$fontCss;font-size:17pt;color:$color;border-bottom:1px solid #444;padding-bottom:2pt;text-align:$align;$hlStyle\">${escapeHtml(b.text)}</h2>")
                    RichBlockType.HEADING_3 -> append("<h3 style=\"margin:6pt 0 4pt 0;font-family:$fontCss;font-size:14pt;color:$color;text-align:$align;$hlStyle\">${escapeHtml(b.text)}</h3>")
                    RichBlockType.BLOCKQUOTE -> append("<blockquote style=\"margin:6pt 0;padding-left:10pt;border-left:3px solid #C4501B;font-family:$fontCss;color:$color;$hlStyle\">${escapeHtml(b.text)}</blockquote>")
                    RichBlockType.HORIZONTAL_RULE -> append("<hr style=\"border:none;border-top:1.5px solid #C4501B;margin:8pt 0;\"/>")
                    RichBlockType.BULLET_ITEM -> append("<div class=\"li-row\"><span class=\"li-marker\" style=\"color:$color;\">•</span><div class=\"li-body\" style=\"$style\">${escapeHtml(b.text)}</div></div>")
                    RichBlockType.NUMBERED_ITEM -> append("<div class=\"li-row\"><span class=\"li-marker\" style=\"color:$color;\">${idx + 1}.</span><div class=\"li-body\" style=\"$style\">${escapeHtml(b.text)}</div></div>")
                    RichBlockType.TABLE -> {
                        append("<table style=\"border-collapse:collapse;width:100%;margin:8pt 0;\">")
                        for (row in b.tableRows) {
                            append("<tr>")
                            for (cell in row) {
                                append("<td style=\"border:1px solid #D5CEC6;padding:6pt 8pt;font-size:11pt;\">${escapeHtml(cell)}</td>")
                            }
                            append("</tr>")
                        }
                        append("</table>")
                    }
                    RichBlockType.PARAGRAPH -> {
                        val content = escapeHtml(b.text).ifEmpty { "&nbsp;" }
                        val linkSuffix = if (!b.linkUrl.isNullOrBlank()) {
                            " <a href=\"${escapeHtml(b.linkUrl)}\">${escapeHtml(b.linkUrl)}</a>"
                        } else ""
                        append("<p style=\"margin:0 0 6pt 0;line-height:1.45;$style\">$content$linkSuffix</p>")
                    }
                }
            }
        }
        val html = buildPagedDocumentHtml(
            pageBodies = listOf(bodyHtml),
            pageWidthPt = 595f,
            pageHeightPt = 842f,
            marginTopPt = 54f,
            marginRightPt = 54f,
            marginBottomPt = 54f,
            marginLeftPt = 54f,
            defaultFontPt = 11f,
            defaultColorHex = "#1F1A17",
            defaultFontFamilyCss = "-apple-system,'Plus Jakarta Sans','Segoe UI',Roboto,sans-serif",
            fitLandscape = fitLandscape,
            editable = editable
        )
        val pageWidthPx = (595f * 96f / 72f).roundToInt().coerceAtLeast(480)
        return DocxRenderedHtml(
            html = html,
            baseUrl = if (hasLocalImages) "file:///" else null,
            pageWidthPt = 595f,
            pageHeightPt = 842f,
            pageCount = 1,
            viewportCssWidthPx = if (fitLandscape) 0 else pageWidthPx + 24
        )
    }

    private fun buildPagedDocumentHtml(
        pageBodies: List<String>,
        pageWidthPt: Float,
        pageHeightPt: Float,
        marginTopPt: Float,
        marginRightPt: Float,
        marginBottomPt: Float,
        marginLeftPt: Float,
        defaultFontPt: Float,
        defaultColorHex: String,
        defaultFontFamilyCss: String,
        fitLandscape: Boolean,
        editable: Boolean = false
    ): String {
        val pageWidthPx = (pageWidthPt * 96f / 72f).roundToInt().coerceAtLeast(480)
        val pageHeightPx = (pageHeightPt * 96f / 72f).roundToInt().coerceAtLeast(640)
        val viewportWidthPx = pageWidthPx + 24
        val viewportMeta = if (fitLandscape) {
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, minimum-scale=0.5, maximum-scale=5.0, user-scalable=yes\"/>"
        } else {
            "<meta name=\"viewport\" content=\"width=$viewportWidthPx, minimum-scale=0.2, maximum-scale=5.0, user-scalable=yes\"/>"
        }
        val pageSizeCss = if (fitLandscape) {
            "width:100%;max-width:100%;min-height:auto;"
        } else {
            "width:${pageWidthPx}px;min-height:${pageHeightPx}px;"
        }
        val resolvedPagePaddingCss = if (fitLandscape) {
            "16pt 14pt"
        } else {
            "${marginTopPt}pt ${marginRightPt}pt ${marginBottomPt}pt ${marginLeftPt}pt"
        }
        val showCornerMarks = !fitLandscape &&
            marginTopPt >= 14f && marginRightPt >= 14f && marginBottomPt >= 14f && marginLeftPt >= 14f
        val armPt = 18f
        val tlTop = (marginTopPt - armPt).coerceAtLeast(4f)
        val tlLeft = (marginLeftPt - armPt).coerceAtLeast(4f)
        val trRight = (marginRightPt - armPt).coerceAtLeast(4f)
        val blBottom = (marginBottomPt - armPt).coerceAtLeast(4f)

        return buildString {
            append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\">")
            append(viewportMeta)
            append("<style>")
            append("*{box-sizing:border-box;}")
            append("html,body{margin:0;padding:0;background:transparent;font-family:$defaultFontFamilyCss;-webkit-text-size-adjust:100%;}")
            append(".page-wrap{padding:14px 12px 24px 12px;display:flex;flex-direction:column;align-items:center;gap:16px;}")
            append(".docx-page{position:relative;$pageSizeCss;background:#FFFFFF;color:#1F1A17;")
            append("padding:$resolvedPagePaddingCss;")
            append("border:1px solid #BDBDBD;border-radius:2px;box-shadow:0 6px 24px rgba(0,0,0,0.24);overflow-wrap:anywhere;}")
            if (showCornerMarks) {
                append(".crop-mark{position:absolute;width:${armPt}pt;height:${armPt}pt;pointer-events:none;}")
                append(".crop-tl{top:${tlTop}pt;left:${tlLeft}pt;border-right:1.2px solid #C8C8C8;border-bottom:1.2px solid #C8C8C8;}")
                append(".crop-tr{top:${tlTop}pt;right:${trRight}pt;border-left:1.2px solid #C8C8C8;border-bottom:1.2px solid #C8C8C8;}")
                append(".crop-bl{bottom:${blBottom}pt;left:${tlLeft}pt;border-right:1.2px solid #C8C8C8;border-top:1.2px solid #C8C8C8;}")
                append(".crop-br{bottom:${blBottom}pt;right:${trRight}pt;border-left:1.2px solid #C8C8C8;border-top:1.2px solid #C8C8C8;}")
            }
            append("p{margin:0 0 4pt 0;line-height:1.35;font-size:${defaultFontPt}pt;color:$defaultColorHex;}")
            append("table{border-collapse:collapse;width:100%;table-layout:fixed;margin:0;}")
            append("td{vertical-align:top;overflow-wrap:anywhere;word-break:break-word;}")
            append(".li-row{display:flex;align-items:flex-start;margin:0 0 2.5pt 0;line-height:1.35;}")
            append(".li-marker{flex:0 0 auto;min-width:14pt;display:inline-block;user-select:none;}")
            append(".li-body{flex:1 1 auto;min-width:0;}")
            append("a{color:#1B5E9E;text-decoration:underline;}")
            append("img{max-width:100%;height:auto;vertical-align:middle;}")
            if (editable) {
                append("[data-p-id]{cursor:text;min-height:1.2em;outline:none;transition:background-color 120ms ease;}")
                append("[data-p-id]:focus{box-shadow:inset 2.5px 0 0 #C4501B;background-color:rgba(196,80,27,0.03);border-radius:2px;}")
            }
            append("</style></head><body><div class=\"page-wrap\">")
            for (pageContent in pageBodies.ifEmpty { listOf("") }) {
                append("<div class=\"docx-page\">")
                if (showCornerMarks) {
                    append("<div class=\"crop-mark crop-tl\"></div>")
                    append("<div class=\"crop-mark crop-tr\"></div>")
                    append("<div class=\"crop-mark crop-bl\"></div>")
                    append("<div class=\"crop-mark crop-br\"></div>")
                }
                append(pageContent)
                append("</div>")
            }
            append("</div>")
            if (editable) {
                append(buildWysiwygEditorScript(defaultFontPt, defaultColorHex))
            }
            append("</body></html>")
        }
    }

    private data class DocxRel(val target: String, val isExternal: Boolean)

    private data class DocxStyleDef(
        val basedOn: String? = null,
        val fontSizePt: Float? = null,
        val colorHex: String? = null,
        val fontFamilyCss: String? = null,
        val bold: Boolean? = null,
        val italic: Boolean? = null,
        val underline: Boolean? = null,
        val align: String? = null,
        val spaceBeforePt: Float? = null,
        val spaceAfterPt: Float? = null,
        val bottomBorderCss: String? = null,
        val bgHex: String? = null
    )

    private data class DocxNumberingDef(
        val abstractNums: Map<String, Map<Int, String>> = emptyMap(), // abstractId -> (ilvl -> numFmt)
        val numToAbstract: Map<String, String> = emptyMap()
    ) {
        fun isBullet(numId: String, ilvl: Int): Boolean {
            val absId = numToAbstract[numId] ?: return true
            val fmt = abstractNums[absId]?.get(ilvl) ?: abstractNums[absId]?.get(0) ?: "bullet"
            return fmt == "bullet"
        }
    }

    private data class DocxHtmlRenderContext(
        val relsMap: Map<String, DocxRel>,
        val stylesMap: Map<String, DocxStyleDef>,
        val numberingMap: DocxNumberingDef,
        val listCounters: MutableMap<String, Int> = mutableMapOf(),
        val nodeIndex: OoxmlBodyIndex? = null,
        val editable: Boolean = false
    ) {
        val defaultFontPt: Float = stylesMap["__docDefault__"]?.fontSizePt ?: 11f
        val defaultColorHex: String = stylesMap["__docDefault__"]?.colorHex ?: "#1F1A17"
        val defaultFontCss: String = stylesMap["__docDefault__"]?.fontFamilyCss
            ?: "-apple-system,'Plus Jakarta Sans','Segoe UI',Roboto,Calibri,sans-serif"

        fun resolveStyle(styleId: String?): DocxStyleDef {
            if (styleId.isNullOrBlank()) return stylesMap["__docDefault__"] ?: DocxStyleDef()
            val chain = mutableListOf<DocxStyleDef>()
            var curId: String? = styleId
            val seen = mutableSetOf<String>()
            while (curId != null && curId.isNotBlank() && seen.add(curId)) {
                val st = stylesMap[curId] ?: break
                chain.add(st)
                curId = st.basedOn
            }
            stylesMap["__docDefault__"]?.let { chain.add(it) }
            var merged = DocxStyleDef()
            for (s in chain.asReversed()) {
                merged = DocxStyleDef(
                    fontSizePt = s.fontSizePt ?: merged.fontSizePt,
                    colorHex = s.colorHex ?: merged.colorHex,
                    fontFamilyCss = s.fontFamilyCss ?: merged.fontFamilyCss,
                    bold = s.bold ?: merged.bold,
                    italic = s.italic ?: merged.italic,
                    underline = s.underline ?: merged.underline,
                    align = s.align ?: merged.align,
                    spaceBeforePt = s.spaceBeforePt ?: merged.spaceBeforePt,
                    spaceAfterPt = s.spaceAfterPt ?: merged.spaceAfterPt,
                    bottomBorderCss = s.bottomBorderCss ?: merged.bottomBorderCss,
                    bgHex = s.bgHex ?: merged.bgHex
                )
            }
            return merged
        }
    }

    private fun parseDom(xmlBytes: ByteArray): org.w3c.dom.Document {
        val dbf = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        return dbf.newDocumentBuilder().parse(xmlBytes.inputStream())
    }

    private fun parseRelationships(xmlBytes: ByteArray?): Map<String, DocxRel> {
        if (xmlBytes == null) return emptyMap()
        val map = mutableMapOf<String, DocxRel>()
        runCatching {
            val doc = parseDom(xmlBytes)
            val nodes = doc.getElementsByTagName("Relationship")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val id = el.getAttribute("Id")
                val target = el.getAttribute("Target")
                val external = el.getAttribute("TargetMode").equals("External", ignoreCase = true)
                if (id.isNotBlank() && target.isNotBlank()) {
                    val normalized = if (external) target else target.removePrefix("/").removePrefix("word/")
                    map[id] = DocxRel(target = normalized, isExternal = external)
                }
            }
        }
        return map
    }

    private fun parseStyles(xmlBytes: ByteArray?): Map<String, DocxStyleDef> {
        if (xmlBytes == null) return emptyMap()
        val map = mutableMapOf<String, DocxStyleDef>()
        runCatching {
            val doc = parseDom(xmlBytes)
            val root = doc.documentElement ?: return@runCatching
            findFirstChild(root, "w:docDefaults")?.let { defs ->
                val rPr = findFirstChild(defs, "w:rPrDefault")?.let { findFirstChild(it, "w:rPr") }
                val pPr = findFirstChild(defs, "w:pPrDefault")?.let { findFirstChild(it, "w:pPr") }
                map["__docDefault__"] = extractStyleDef(basedOn = null, pPr = pPr, rPr = rPr)
            }
            val styleNodes = root.childNodes
            for (i in 0 until styleNodes.length) {
                val el = styleNodes.item(i) as? Element ?: continue
                if (el.tagName != "w:style") continue
                val id = el.getAttribute("w:styleId")
                if (id.isBlank()) continue
                val basedOn = findFirstChild(el, "w:basedOn")?.getAttribute("w:val")
                val pPr = findFirstChild(el, "w:pPr")
                val rPr = findFirstChild(el, "w:rPr")
                map[id] = extractStyleDef(basedOn, pPr, rPr)
            }
        }
        return map
    }

    private fun extractStyleDef(basedOn: String?, pPr: Element?, rPr: Element?): DocxStyleDef {
        val sz = rPr?.let { findFirstChild(it, "w:sz") }?.getAttribute("w:val")?.toFloatOrNull()?.div(2f)
        val col = rPr?.let { findFirstChild(it, "w:color") }?.getAttribute("w:val")?.let(::normalizeHexColor)
        val fontFamilyCss = rPr?.let { findFirstChild(it, "w:rFonts") }?.let { rf ->
            val ascii = rf.getAttribute("w:ascii").ifBlank { rf.getAttribute("w:hAnsi") }
            wordFontToCssFallback(ascii)
        }
        val bold = rPr?.let { findFirstChild(it, "w:b") }?.let { b ->
            val v = b.getAttribute("w:val")
            v != "0" && !v.equals("false", ignoreCase = true)
        }
        val italic = rPr?.let { findFirstChild(it, "w:i") }?.let { itEl ->
            val v = itEl.getAttribute("w:val")
            v != "0" && !v.equals("false", ignoreCase = true)
        }
        val underline = rPr?.let { findFirstChild(it, "w:u") }?.let { u ->
            val v = u.getAttribute("w:val")
            v.isNotBlank() && v != "none"
        }
        val align = pPr?.let { findFirstChild(it, "w:jc") }?.getAttribute("w:val")?.let(::mapAlignment)
        val spacing = pPr?.let { findFirstChild(it, "w:spacing") }
        val before = spacing?.getAttribute("w:before")?.toFloatOrNull()?.div(20f)
        val after = spacing?.getAttribute("w:after")?.toFloatOrNull()?.div(20f)
        val bottomBorder = pPr?.let { findFirstChild(it, "w:pBdr") }?.let { findFirstChild(it, "w:bottom") }
            ?.let(::borderToCss)
        val bgHex = pPr?.let { findFirstChild(it, "w:shd") }?.getAttribute("w:fill")?.let(::normalizeHexColor)

        return DocxStyleDef(
            basedOn = basedOn,
            fontSizePt = sz,
            colorHex = col,
            fontFamilyCss = fontFamilyCss,
            bold = bold,
            italic = italic,
            underline = underline,
            align = align,
            spaceBeforePt = before,
            spaceAfterPt = after,
            bottomBorderCss = bottomBorder,
            bgHex = bgHex
        )
    }

    private fun parseNumbering(xmlBytes: ByteArray?): DocxNumberingDef {
        if (xmlBytes == null) return DocxNumberingDef()
        val absMap = mutableMapOf<String, MutableMap<Int, String>>()
        val numToAbs = mutableMapOf<String, String>()
        runCatching {
            val doc = parseDom(xmlBytes)
            val root = doc.documentElement ?: return@runCatching
            for (i in 0 until root.childNodes.length) {
                val el = root.childNodes.item(i) as? Element ?: continue
                when (el.tagName) {
                    "w:abstractNum" -> {
                        val absId = el.getAttribute("w:abstractNumId")
                        val lvls = mutableMapOf<Int, String>()
                        for (j in 0 until el.childNodes.length) {
                            val lvl = el.childNodes.item(j) as? Element ?: continue
                            if (lvl.tagName == "w:lvl") {
                                val ilvl = lvl.getAttribute("w:ilvl").toIntOrNull() ?: 0
                                val fmt = findFirstChild(lvl, "w:numFmt")?.getAttribute("w:val") ?: "bullet"
                                lvls[ilvl] = fmt
                            }
                        }
                        if (absId.isNotBlank()) absMap[absId] = lvls
                    }
                    "w:num" -> {
                        val numId = el.getAttribute("w:numId")
                        val absId = findFirstChild(el, "w:abstractNumId")?.getAttribute("w:val")
                        if (numId.isNotBlank() && !absId.isNullOrBlank()) {
                            numToAbs[numId] = absId
                        }
                    }
                }
            }
        }
        return DocxNumberingDef(abstractNums = absMap, numToAbstract = numToAbs)
    }

    private fun renderBodyPages(body: Element, ctx: DocxHtmlRenderContext): List<String> {
        val pages = mutableListOf<String>()
        var currentPage = StringBuilder()

        fun flushPageIfNonEmpty() {
            if (currentPage.isNotBlank()) {
                pages.add(currentPage.toString())
                currentPage = StringBuilder()
            }
        }

        fun paragraphHasBreakBefore(p: Element): Boolean {
            val pPr = findFirstChild(p, "w:pPr")
            if (pPr != null && findFirstChild(pPr, "w:pageBreakBefore") != null) return true
            val firstRun = findFirstChild(p, "w:r") ?: return false
            val rc = findFirstChild(firstRun, "w:lastRenderedPageBreak")
            if (rc != null) return true
            return false
        }

        fun paragraphContainsExplicitPageBreak(p: Element): Boolean {
            val brs = p.getElementsByTagName("w:br")
            for (i in 0 until brs.length) {
                val br = brs.item(i) as? Element ?: continue
                if (br.getAttribute("w:type").equals("page", ignoreCase = true)) return true
            }
            return false
        }

        fun visitTopLevel(parent: Element) {
            val children = parent.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i) as? Element ?: continue
                when (child.tagName) {
                    "w:p" -> {
                        val hasBreakBefore = paragraphHasBreakBefore(child)
                        val hasExplicitBreak = paragraphContainsExplicitPageBreak(child)
                        if (hasBreakBefore) {
                            flushPageIfNonEmpty()
                        }
                        val rendered = renderParagraph(child, ctx)
                        val isPureBreakPara = hasExplicitBreak &&
                            collectParagraphText(child).isBlank() &&
                            findFirstDescendant(child, "w:drawing") == null &&
                            findFirstDescendant(child, "w:pict") == null
                        if (!isPureBreakPara) {
                            currentPage.append(rendered)
                        }
                        if (hasExplicitBreak) {
                            flushPageIfNonEmpty()
                        }
                    }
                    "w:tbl" -> currentPage.append(renderTable(child, ctx))
                    "w:sdt" -> findFirstChild(child, "w:sdtContent")?.let { visitTopLevel(it) }
                    "mc:AlternateContent" -> {
                        val choice = findFirstChild(child, "mc:Choice") ?: findFirstChild(child, "mc:Fallback")
                        if (choice != null) visitTopLevel(choice)
                    }
                }
            }
        }

        visitTopLevel(body)
        if (currentPage.isNotBlank() || pages.isEmpty()) {
            pages.add(currentPage.toString())
        }
        return pages
    }

    private fun renderContainerChildren(parent: Element, ctx: DocxHtmlRenderContext): String {
        val sb = StringBuilder()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            when (child.tagName) {
                "w:p" -> sb.append(renderParagraph(child, ctx))
                "w:tbl" -> sb.append(renderTable(child, ctx))
                "w:sdt" -> {
                    findFirstChild(child, "w:sdtContent")?.let { sdtContent ->
                        sb.append(renderContainerChildren(sdtContent, ctx))
                    }
                }
                "mc:AlternateContent" -> {
                    val choice = findFirstChild(child, "mc:Choice")
                        ?: findFirstChild(child, "mc:Fallback")
                    if (choice != null) sb.append(renderContainerChildren(choice, ctx))
                }
            }
        }
        return sb.toString()
    }

    private fun renderTable(tbl: Element, ctx: DocxHtmlRenderContext): String {
        val tblPr = findFirstChild(tbl, "w:tblPr")
        val tblBorders = tblPr?.let { findFirstChild(it, "w:tblBorders") }
        val tblDefaultMargin = tblPr?.let { findFirstChild(it, "w:tblCellMar") }

        val defaultTopB = tblBorders?.let { findFirstChild(it, "w:top") }?.let(::borderToCss)
        val defaultBottomB = tblBorders?.let { findFirstChild(it, "w:bottom") }?.let(::borderToCss)
        val defaultLeftB = tblBorders?.let { findFirstChild(it, "w:left") }?.let(::borderToCss)
        val defaultRightB = tblBorders?.let { findFirstChild(it, "w:right") }?.let(::borderToCss)
        val insideHB = tblBorders?.let { findFirstChild(it, "w:insideH") }?.let(::borderToCss)
        val insideVB = tblBorders?.let { findFirstChild(it, "w:insideV") }?.let(::borderToCss)

        val gridCols = findFirstChild(tbl, "w:tblGrid")
            ?.let { findDirectChildren(it, "w:gridCol") }
            ?.mapNotNull { it.getAttribute("w:w").toFloatOrNull() }
            .orEmpty()
        val gridSum = gridCols.sum()

        val tblShd = tblPr?.let { findFirstChild(it, "w:shd") }?.getAttribute("w:fill")?.let(::normalizeHexColor)
        val rows = findDirectChildren(tbl, "w:tr")
        if (rows.isEmpty()) return ""

        val sb = StringBuilder()
        sb.append("<table style=\"border-collapse:collapse;width:100%;table-layout:fixed;")
        if (tblShd != null) sb.append("background-color:$tblShd;")
        sb.append("\">")

        if (gridCols.isNotEmpty() && gridSum > 0f) {
            sb.append("<colgroup>")
            for (gw in gridCols) {
                val pct = (gw / gridSum * 100f)
                sb.append("<col style=\"width:${"%.2f".format(java.util.Locale.US, pct)}%;\"/>")
            }
            sb.append("</colgroup>")
        }

        // Pre-pass vertical merges so rowspan is accurate
        val trElements = rows
        val rowCount = trElements.size
        val cellsPerRow = trElements.map { findDirectChildren(it, "w:tc") }
        val skipCell = Array(rowCount) { BooleanArray(32) }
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
                                if (colCursor < 32) skipCell[lookR][colCursor] = true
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

        for (rIdx in trElements.indices) {
            val tr = trElements[rIdx]
            sb.append("<tr>")
            var colCursor = 0
            val tcs = cellsPerRow[rIdx]
            for (cIdx in tcs.indices) {
                val tc = tcs[cIdx]
                val tcPr = findFirstChild(tc, "w:tcPr")
                val colSpan = tcPr?.let { findFirstChild(it, "w:gridSpan") }?.getAttribute("w:val")?.toIntOrNull() ?: 1
                if (colCursor < 32 && skipCell[rIdx][colCursor]) {
                    colCursor += colSpan
                    continue
                }
                val rowSpan = rowSpanMap[rIdx to colCursor] ?: 1

                val fill = tcPr?.let { findFirstChild(it, "w:shd") }?.getAttribute("w:fill")?.let(::normalizeHexColor)
                val vAlign = tcPr?.let { findFirstChild(it, "w:vAlign") }?.getAttribute("w:val")?.let {
                    when (it) {
                        "center" -> "middle"
                        "bottom" -> "bottom"
                        else -> "top"
                    }
                } ?: "top"

                val tcBorders = tcPr?.let { findFirstChild(it, "w:tcBorders") }
                val bTop = tcBorders?.let { findFirstChild(it, "w:top") }?.let(::borderToCss)
                    ?: if (rIdx == 0) defaultTopB else insideHB
                val bBottom = tcBorders?.let { findFirstChild(it, "w:bottom") }?.let(::borderToCss)
                    ?: if (rIdx == rowCount - 1) defaultBottomB else insideHB
                val bLeft = tcBorders?.let { findFirstChild(it, "w:left") }?.let(::borderToCss)
                    ?: if (cIdx == 0) defaultLeftB else insideVB
                val bRight = tcBorders?.let { findFirstChild(it, "w:right") }?.let(::borderToCss)
                    ?: if (cIdx == tcs.lastIndex) defaultRightB else insideVB

                val tcMar = tcPr?.let { findFirstChild(it, "w:tcMar") } ?: tblDefaultMargin
                val padTop = marPt(tcMar, "w:top", 6f)
                val padRight = marPt(tcMar, "w:right", 8f)
                val padBottom = marPt(tcMar, "w:bottom", 6f)
                val padLeft = marPt(tcMar, "w:left", 8f)

                val tdStyle = buildString {
                    append("vertical-align:$vAlign;")
                    append("padding:${padTop}pt ${padRight}pt ${padBottom}pt ${padLeft}pt;")
                    if (fill != null) append("background-color:$fill;")
                    if (bTop != null) append("border-top:$bTop;")
                    if (bBottom != null) append("border-bottom:$bBottom;")
                    if (bLeft != null) append("border-left:$bLeft;")
                    if (bRight != null) append("border-right:$bRight;")
                    if (gridCols.isEmpty()) {
                        val tcW = tcPr?.let { findFirstChild(it, "w:tcW") }
                        val wVal = tcW?.getAttribute("w:w")?.toFloatOrNull()
                        val wType = tcW?.getAttribute("w:type")
                        if (wVal != null && wVal > 0f) {
                            if (wType == "pct") {
                                append("width:${(wVal / 50f).coerceIn(5f, 100f)}%;")
                            }
                        }
                    }
                }
                sb.append("<td")
                if (colSpan > 1) sb.append(" colspan=\"$colSpan\"")
                if (rowSpan > 1) sb.append(" rowspan=\"$rowSpan\"")
                sb.append(" style=\"$tdStyle\">")
                sb.append(renderContainerChildren(tc, ctx))
                sb.append("</td>")
                colCursor += colSpan
            }
            sb.append("</tr>")
        }
        sb.append("</table>")
        return sb.toString()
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

    private fun renderParagraph(p: Element, ctx: DocxHtmlRenderContext): String {
        val pPr = findFirstChild(p, "w:pPr")
        val pStyleId = pPr?.let { findFirstChild(it, "w:pStyle") }?.getAttribute("w:val")
        val baseStyle = ctx.resolveStyle(pStyleId)

        val align = pPr?.let { findFirstChild(it, "w:jc") }?.getAttribute("w:val")?.let(::mapAlignment)
            ?: baseStyle.align ?: "left"

        val spacing = pPr?.let { findFirstChild(it, "w:spacing") }
        val spaceBefore = spacing?.getAttribute("w:before")?.toFloatOrNull()?.div(20f) ?: baseStyle.spaceBeforePt ?: 0f
        val spaceAfter = spacing?.getAttribute("w:after")?.toFloatOrNull()?.div(20f) ?: baseStyle.spaceAfterPt ?: 3.5f

        val ind = pPr?.let { findFirstChild(it, "w:ind") }
        val leftInd = ind?.getAttribute("w:left")?.toFloatOrNull()?.div(20f) ?: 0f

        val pShd = pPr?.let { findFirstChild(it, "w:shd") }?.getAttribute("w:fill")?.let(::normalizeHexColor)
            ?: baseStyle.bgHex
        val pBdr = pPr?.let { findFirstChild(it, "w:pBdr") }
        val bottomB = pBdr?.let { findFirstChild(it, "w:bottom") }?.let(::borderToCss) ?: baseStyle.bottomBorderCss
        val topB = pBdr?.let { findFirstChild(it, "w:top") }?.let(::borderToCss)
        val leftB = pBdr?.let { findFirstChild(it, "w:left") }?.let(::borderToCss)

        val numPr = pPr?.let { findFirstChild(it, "w:numPr") }
        val numId = numPr?.let { findFirstChild(it, "w:numId") }?.getAttribute("w:val")
        val ilvl = numPr?.let { findFirstChild(it, "w:ilvl") }?.getAttribute("w:val")?.toIntOrNull() ?: 0

        val runsHtml = buildString {
            val children = p.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i) as? Element ?: continue
                when (child.tagName) {
                    "w:r" -> append(renderRun(child, baseStyle, ctx))
                    "w:hyperlink" -> {
                        val rId = child.getAttribute("r:id")
                        val rel = ctx.relsMap[rId]
                        val inner = buildString {
                            for (j in 0 until child.childNodes.length) {
                                val r = child.childNodes.item(j) as? Element ?: continue
                                if (r.tagName == "w:r") append(renderRun(r, baseStyle, ctx))
                            }
                        }
                        if (rel != null && rel.isExternal && inner.isNotEmpty()) {
                            append("<a href=\"${escapeHtml(rel.target)}\">$inner</a>")
                        } else {
                            append(inner)
                        }
                    }
                    "w:sdt" -> {
                        findFirstChild(child, "w:sdtContent")?.let { sdt ->
                            for (j in 0 until sdt.childNodes.length) {
                                val r = sdt.childNodes.item(j) as? Element ?: continue
                                if (r.tagName == "w:r") append(renderRun(r, baseStyle, ctx))
                            }
                        }
                    }
                    "mc:AlternateContent" -> {
                        val choice = findFirstChild(child, "mc:Choice") ?: findFirstChild(child, "mc:Fallback")
                        if (choice != null) {
                            for (j in 0 until choice.childNodes.length) {
                                val r = choice.childNodes.item(j) as? Element ?: continue
                                if (r.tagName == "w:r") append(renderRun(r, baseStyle, ctx))
                            }
                        }
                    }
                }
            }
        }

        val pStyleCss = buildString {
            append("text-align:$align;")
            append("margin:${spaceBefore}pt 0 ${spaceAfter}pt ${leftInd}pt;")
            if (pShd != null) append("background-color:$pShd;padding:2pt 4pt;")
            if (bottomB != null) append("border-bottom:$bottomB;padding-bottom:2pt;")
            if (topB != null) append("border-top:$topB;padding-top:2pt;")
            if (leftB != null) append("border-left:$leftB;padding-left:6pt;")
        }

        val pId = ctx.nodeIndex?.paragraphIds?.get(p)
        val idAttr = pId?.let { " data-p-id=\"$it\"" }.orEmpty()
        val editAttr = if (ctx.editable && pId != null) " contenteditable=\"true\" spellcheck=\"true\"" else ""

        if (!numId.isNullOrBlank() && numId != "0" && (runsHtml.isNotBlank() || ctx.editable)) {
            val isBullet = ctx.numberingMap.isBullet(numId, ilvl)
            val marker = if (isBullet) {
                "•"
            } else {
                val key = "${numId}_$ilvl"
                val next = (ctx.listCounters[key] ?: 0) + 1
                ctx.listCounters[key] = next
                "$next."
            }
            val listKind = if (isBullet) "bullet" else "number"
            val listMarginLeft = (leftInd + ilvl * 10f).coerceAtLeast(2f)
            val listContent = if (runsHtml.isEmpty() && ctx.editable) "<br/>" else runsHtml
            return "<div class=\"li-row\" style=\"margin:${spaceBefore}pt 0 ${spaceAfter}pt ${listMarginLeft}pt;text-align:$align;" +
                (if (bottomB != null) "border-bottom:$bottomB;padding-bottom:2pt;" else "") +
                "\"><span class=\"li-marker\" contenteditable=\"false\">$marker</span>" +
                "<div class=\"li-body\"$idAttr$editAttr data-align=\"$align\" data-list-kind=\"$listKind\" data-indent-pt=\"$leftInd\">$listContent</div></div>"
        }

        val bodyContent = if (runsHtml.isEmpty()) {
            when {
                ctx.editable -> "<br/>"
                bottomB != null || topB != null -> ""
                else -> "&nbsp;"
            }
        } else {
            runsHtml
        }
        return "<p$idAttr$editAttr data-align=\"$align\" data-list-kind=\"none\" data-indent-pt=\"$leftInd\" style=\"$pStyleCss\">$bodyContent</p>"
    }

    private fun renderRun(r: Element, pBase: DocxStyleDef, ctx: DocxHtmlRenderContext): String {
        val rPr = findFirstChild(r, "w:rPr")
        val bold = rPr?.let { findFirstChild(it, "w:b") }?.let {
            val v = it.getAttribute("w:val"); v != "0" && !v.equals("false", ignoreCase = true)
        } ?: pBase.bold ?: false
        val italic = rPr?.let { findFirstChild(it, "w:i") }?.let {
            val v = it.getAttribute("w:val"); v != "0" && !v.equals("false", ignoreCase = true)
        } ?: pBase.italic ?: false
        val underline = rPr?.let { findFirstChild(it, "w:u") }?.let {
            val v = it.getAttribute("w:val"); v.isNotBlank() && v != "none"
        } ?: pBase.underline ?: false
        val strike = rPr?.let { findFirstChild(it, "w:strike") ?: findFirstChild(it, "w:dstrike") }?.let {
            val v = it.getAttribute("w:val"); v != "0" && !v.equals("false", ignoreCase = true)
        } ?: false
        val caps = rPr?.let { findFirstChild(it, "w:caps") }?.let {
            val v = it.getAttribute("w:val"); v != "0" && !v.equals("false", ignoreCase = true)
        } ?: false
        val szPt = rPr?.let { findFirstChild(it, "w:sz") }?.getAttribute("w:val")?.toFloatOrNull()?.div(2f)
            ?: pBase.fontSizePt ?: ctx.defaultFontPt
        val colorHex = rPr?.let { findFirstChild(it, "w:color") }?.getAttribute("w:val")?.let(::normalizeHexColor)
            ?: pBase.colorHex ?: ctx.defaultColorHex
        val fontFamilyCss = rPr?.let { findFirstChild(it, "w:rFonts") }?.let { rf ->
            val ascii = rf.getAttribute("w:ascii").ifBlank { rf.getAttribute("w:hAnsi") }
            wordFontToCssFallback(ascii)
        } ?: pBase.fontFamilyCss
        val bgHex = rPr?.let { findFirstChild(it, "w:shd") }?.getAttribute("w:fill")?.let(::normalizeHexColor)
            ?: rPr?.let { findFirstChild(it, "w:highlight") }?.getAttribute("w:val")?.let(::highlightNameToHex)

        val css = buildString {
            append("font-size:${szPt}pt;color:$colorHex;")
            if (fontFamilyCss != null) append("font-family:$fontFamilyCss;")
            if (bold) append("font-weight:700;")
            if (italic) append("font-style:italic;")
            val decs = buildList {
                if (underline) add("underline")
                if (strike) add("line-through")
            }
            if (decs.isNotEmpty()) append("text-decoration:${decs.joinToString(" ")};")
            if (caps) append("text-transform:uppercase;")
            if (bgHex != null) append("background-color:$bgHex;padding:1pt 4pt;border-radius:3pt;")
        }

        val innerSb = StringBuilder()
        val children = r.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            when (child.tagName) {
                "w:t", "w:delText" -> innerSb.append(escapeHtml(child.textContent.orEmpty()))
                "w:br" -> innerSb.append("<br/>")
                "w:tab" -> innerSb.append("<span style=\"display:inline-block;min-width:16pt;\">&emsp;</span>")
                "w:sym" -> innerSb.append("•")
                "w:drawing" -> innerSb.append(renderDrawing(child, ctx))
                "w:pict" -> innerSb.append(renderVmlPict(child, ctx))
                "mc:AlternateContent" -> {
                    val choice = findFirstChild(child, "mc:Choice") ?: findFirstChild(child, "mc:Fallback")
                    choice?.let {
                        findFirstDescendant(it, "w:drawing")?.let { d -> innerSb.append(renderDrawing(d, ctx)) }
                    }
                }
            }
        }
        val inner = innerSb.toString()
        if (inner.isEmpty()) return ""
        return if (inner.startsWith("<img ")) inner else "<span style=\"$css\">$inner</span>"
    }

    private fun renderDrawing(drawing: Element, ctx: DocxHtmlRenderContext): String {
        val blip = findFirstDescendant(drawing, "a:blip") ?: return ""
        val rId = blip.getAttribute("r:embed").ifBlank { blip.getAttribute("r:link") }
        val rel = ctx.relsMap[rId] ?: return ""
        val extent = findFirstDescendant(drawing, "wp:extent")
        val widthPt = extent?.getAttribute("cx")?.toDoubleOrNull()?.div(12700.0)
        val heightPt = extent?.getAttribute("cy")?.toDoubleOrNull()?.div(12700.0)
        val prstGeom = findFirstDescendant(drawing, "a:prstGeom")?.getAttribute("prst")
        val isEllipse = prstGeom.equals("ellipse", ignoreCase = true)
        val isRoundRect = prstGeom.equals("roundRect", ignoreCase = true)

        val imgStyle = buildString {
            append("max-width:100%;display:inline-block;")
            if (widthPt != null && widthPt > 0.0) append("width:${"%.1f".format(java.util.Locale.US, widthPt)}pt;")
            if (isEllipse && heightPt != null && heightPt > 0.0) {
                append("height:${"%.1f".format(java.util.Locale.US, heightPt)}pt;border-radius:50%;object-fit:cover;")
            } else {
                append("height:auto;")
                if (isRoundRect) append("border-radius:8px;")
            }
        }
        return "<img src=\"${escapeHtml(rel.target)}\" style=\"$imgStyle\" alt=\"Embedded image\"/>"
    }

    private fun renderVmlPict(pict: Element, ctx: DocxHtmlRenderContext): String {
        val imageData = findFirstDescendant(pict, "v:imagedata") ?: return ""
        val rId = imageData.getAttribute("r:id").ifBlank { imageData.getAttribute("o:relid") }
        val rel = ctx.relsMap[rId] ?: return ""
        return "<img src=\"${escapeHtml(rel.target)}\" style=\"max-width:100%;height:auto;\" alt=\"Embedded image\"/>"
    }

    private fun findFirstChild(parent: Element, tagName: String): Element? {
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == tagName) return n
        }
        return null
    }

    private fun findLastChild(parent: Element, tagName: String): Element? {
        var found: Element? = null
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == tagName) found = n
        }
        return found
    }

    private fun findDirectChildren(parent: Element, tagName: String): List<Element> {
        val out = mutableListOf<Element>()
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == tagName) out.add(n)
        }
        return out
    }

    private fun findFirstDescendant(parent: Element, tagName: String): Element? {
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.tagName == tagName) return el
                val deeper = findFirstDescendant(el, tagName)
                if (deeper != null) return deeper
            }
        }
        return null
    }

    private fun normalizeHexColor(raw: String?): String? {
        val v = raw?.trim().orEmpty()
        if (v.isBlank() || v.equals("auto", true) || v.equals("none", true) || v.equals("transparent", true)) return null
        val clean = v.removePrefix("#")
        return if (clean.length == 6 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) "#$clean" else null
    }

    private fun highlightNameToHex(name: String?): String? = when (name?.lowercase()) {
        "yellow" -> "#FFF59D"
        "green" -> "#B9F6CA"
        "cyan" -> "#B2EBF2"
        "magenta" -> "#F8BBD0"
        "blue" -> "#BBDEFB"
        "red" -> "#FFCDD2"
        "lightgray", "lightGray" -> "#E0E0E0"
        "darkgray", "darkGray" -> "#BDBDBD"
        else -> null
    }

    private fun borderToCss(borderEl: Element): String? {
        val valAttr = borderEl.getAttribute("w:val")
        if (valAttr.equals("none", true) || valAttr.equals("nil", true) || valAttr.isBlank()) return "none"
        val szEighthPt = borderEl.getAttribute("w:sz").toFloatOrNull() ?: 4f
        val px = (szEighthPt / 8f * 1.33f).coerceIn(1f, 6f)
        val col = normalizeHexColor(borderEl.getAttribute("w:color")) ?: "#333333"
        val lineStyle = when (valAttr.lowercase()) {
            "dashed" -> "dashed"
            "dotted" -> "dotted"
            "double" -> "double"
            else -> "solid"
        }
        return "${"%.1f".format(java.util.Locale.US, px)}px $lineStyle $col"
    }

    private fun marPt(marEl: Element?, attr: String, fallbackPt: Float): Float {
        val child = marEl?.let { findFirstChild(it, attr) } ?: return fallbackPt
        return (child.getAttribute("w:w").toFloatOrNull()?.div(20f) ?: fallbackPt).coerceIn(0f, 72f)
    }

    private fun mapAlignment(jc: String?): String = when (jc?.lowercase()) {
        "center" -> "center"
        "right", "end" -> "right"
        "both", "distribute" -> "justify"
        else -> "left"
    }

    private data class PreparedImage(
        val bytes: ByteArray,
        val ext: String,
        val widthPx: Int,
        val heightPx: Int
    )

    private fun prepareImageBytesAndSize(file: File, rotationDeg: Int): PreparedImage {
        val rawBytes = file.readBytes()
        val extLower = file.extension.lowercase(Locale.US).ifBlank { "png" }
        val normalizedRot = ((rotationDeg % 360) + 360) % 360

        val decoded = runCatching { BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) }.getOrNull()
        if (decoded != null) {
            val rotated = if (normalizedRot != 0) rotateBitmapIfNeeded(decoded, normalizedRot) else decoded
            val outBytes = if (normalizedRot != 0 || extLower !in setOf("png", "jpg", "jpeg")) {
                val bos = ByteArrayOutputStream()
                rotated.compress(Bitmap.CompressFormat.PNG, 95, bos)
                bos.toByteArray()
            } else {
                rawBytes
            }
            val w = rotated.width.coerceAtLeast(1)
            val h = rotated.height.coerceAtLeast(1)
            if (rotated !== decoded) rotated.recycle()
            decoded.recycle()
            val outExt = if (normalizedRot != 0 || extLower !in setOf("png", "jpg", "jpeg")) "png" else extLower
            return PreparedImage(outBytes, outExt, w, h)
        }

        // Pure JVM fallback (unit tests where BitmapFactory returns null)
        val dims = readPngOrJpegDimensions(rawBytes)
        val outExt = if (extLower in setOf("png", "jpg", "jpeg")) extLower else "png"
        return PreparedImage(rawBytes, outExt, dims.first, dims.second)
    }

    private fun rotateBitmapIfNeeded(bmp: Bitmap, rotationDeg: Int): Bitmap {
        val norm = ((rotationDeg % 360) + 360) % 360
        if (norm == 0) return bmp
        val m = Matrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun readPngOrJpegDimensions(bytes: ByteArray): Pair<Int, Int> {
        if (bytes.size >= 24 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) {
            val w = ((bytes[16].toInt() and 0xFF) shl 24) or
                ((bytes[17].toInt() and 0xFF) shl 16) or
                ((bytes[18].toInt() and 0xFF) shl 8) or
                (bytes[19].toInt() and 0xFF)
            val h = ((bytes[20].toInt() and 0xFF) shl 24) or
                ((bytes[21].toInt() and 0xFF) shl 16) or
                ((bytes[22].toInt() and 0xFF) shl 8) or
                (bytes[23].toInt() and 0xFF)
            if (w > 0 && h > 0) return w to h
        }
        return 800 to 520
    }

    private fun mapWordFontToFamilyName(rawFont: String?): String {
        val f = rawFont?.lowercase(Locale.US).orEmpty()
        return when {
            f.isBlank() -> "Sans"
            "mono" in f || "courier" in f || "consolas" in f || "fira" in f -> "Mono"
            "fraunces" in f || "georgia" in f || "cambria" in f || "garamond" in f || "palatino" in f -> "Serif"
            "times" in f || "noto serif" in f -> "Classic"
            "comic" in f || "script" in f || "cursive" in f || "brush" in f -> "Script"
            "arial" in f || "helvetica" in f || "verdana" in f -> "Clean"
            else -> "Sans"
        }
    }

    private fun mapCssFontToFamilyName(css: String?): String = mapWordFontToFamilyName(css)

    private fun wordFontToCssFallback(rawFont: String?): String? {
        val f = rawFont?.trim().orEmpty()
        if (f.isBlank()) return null
        val fam = mapWordFontToFamilyName(f)
        val baseCss = familyNameToCssFont(fam)
        val safeName = f.replace("'", "")
        return "'$safeName',$baseCss"
    }

    private fun familyNameToWordFont(family: String): String = when (family) {
        "Serif" -> "Georgia"
        "Classic" -> "Times New Roman"
        "Mono" -> "Courier New"
        "Clean" -> "Arial"
        "Script" -> "Comic Sans MS"
        else -> "Calibri"
    }

    private fun familyNameToCssFont(family: String): String = when (family) {
        "Serif" -> "Georgia,'Times New Roman',serif"
        "Classic" -> "'Times New Roman',Times,serif"
        "Mono" -> "'JetBrains Mono','Courier New',Consolas,monospace"
        "Clean" -> "Arial,Helvetica,sans-serif"
        "Script" -> "cursive,serif"
        else -> "-apple-system,'Plus Jakarta Sans','Segoe UI',Roboto,Calibri,sans-serif"
    }

    private fun familyNameToTypeface(family: String): Typeface = when (family) {
        "Serif", "Classic" -> Typeface.SERIF
        "Mono" -> Typeface.MONOSPACE
        else -> Typeface.SANS_SERIF
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun escapeHtml(s: String): String = escapeXml(s)

    private fun buildWysiwygEditorScript(defaultFontPt: Float, defaultColorHex: String): String = """
<script>
(function() {
  var dirtyIds = new Set();
  var dirtyMeta = new Set();
  var insertOrder = [];
  var insertedMap = new Map();
  var deletedIds = new Set();
  var activeId = '';
  var nextSeq = 1;
  var flushTimer = null;

  function rgbToHex(rgb) {
    if (!rgb || rgb === 'transparent' || rgb === 'rgba(0, 0, 0, 0)') return null;
    if (rgb.charAt(0) === '#') {
      if (rgb.length === 4) {
        return ('#' + rgb[1]+rgb[1]+rgb[2]+rgb[2]+rgb[3]+rgb[3]).toUpperCase();
      }
      return rgb.toUpperCase();
    }
    var m = rgb.match(/\d+/g);
    if (!m || m.length < 3) return null;
    if (m.length >= 4 && parseFloat(m[3]) === 0) return null;
    var r = parseInt(m[0], 10).toString(16).padStart(2, '0');
    var g = parseInt(m[1], 10).toString(16).padStart(2, '0');
    var b = parseInt(m[2], 10).toString(16).padStart(2, '0');
    return ('#' + r + g + b).toUpperCase();
  }

  function mapCssFont(ff) {
    var f = (ff || '').toLowerCase();
    if (!f) return 'Sans';
    if (f.indexOf('mono') >= 0 || f.indexOf('courier') >= 0 || f.indexOf('jetbrains') >= 0) return 'Mono';
    if (f.indexOf('times') >= 0) return 'Classic';
    if (f.indexOf('georgia') >= 0 || f.indexOf('serif') >= 0 && f.indexOf('sans') < 0) return 'Serif';
    if (f.indexOf('arial') >= 0 || f.indexOf('helvetica') >= 0) return 'Clean';
    if (f.indexOf('cursive') >= 0 || f.indexOf('comic') >= 0 || f.indexOf('script') >= 0) return 'Script';
    return 'Sans';
  }

  function fontToCss(name) {
    if (name === 'Serif') return "Georgia,'Times New Roman',serif";
    if (name === 'Classic') return "'Times New Roman',Times,serif";
    if (name === 'Mono') return "'JetBrains Mono','Courier New',Consolas,monospace";
    if (name === 'Clean') return "Arial,Helvetica,sans-serif";
    if (name === 'Script') return "cursive,serif";
    return "-apple-system,'Plus Jakarta Sans','Segoe UI',Roboto,Calibri,sans-serif";
  }

  function getActiveParaEl() {
    var sel = window.getSelection();
    if (sel && sel.rangeCount > 0) {
      var node = sel.anchorNode;
      while (node && node !== document.body) {
        if (node.nodeType === 1 && node.hasAttribute('data-p-id')) return node;
        node = node.parentNode;
      }
    }
    var act = document.activeElement;
    if (act && act.hasAttribute && act.hasAttribute('data-p-id')) return act;
    if (activeId) {
      return document.querySelector('[data-p-id="' + activeId + '"]');
    }
    return document.querySelector('[data-p-id]');
  }

  function placeCaretAtStart(el) {
    el.focus();
    var sel = window.getSelection();
    var range = document.createRange();
    range.selectNodeContents(el);
    range.collapse(true);
    sel.removeAllRanges();
    sel.addRange(range);
  }

  function placeCaretAtEnd(el) {
    el.focus();
    var sel = window.getSelection();
    var range = document.createRange();
    range.selectNodeContents(el);
    range.collapse(false);
    sel.removeAllRanges();
    sel.addRange(range);
  }

  function extractRunsFromElement(root) {
    var runs = [];
    function mergeStyle(parentStyle, el) {
      var cs = window.getComputedStyle(el);
      var tag = el.tagName ? el.tagName.toLowerCase() : '';
      var td = (cs.textDecorationLine || cs.textDecoration || '').toLowerCase();
      var fw = cs.fontWeight;
      var isBold = parentStyle.bold || tag === 'b' || tag === 'strong' || fw === 'bold' || parseInt(fw, 10) >= 600;
      var isItalic = parentStyle.italic || tag === 'i' || tag === 'em' || cs.fontStyle === 'italic';
      var isUnderline = parentStyle.underline || tag === 'u' || td.indexOf('underline') >= 0;
      var isStrike = parentStyle.strike || tag === 's' || tag === 'strike' || tag === 'del' || td.indexOf('line-through') >= 0;
      var colorHex = rgbToHex(cs.color) || parentStyle.colorHex;
      var inlineBg = el.style && el.style.backgroundColor ? rgbToHex(el.style.backgroundColor) : null;
      var bgHex = inlineBg || parentStyle.bgHex;
      var fsPx = parseFloat(cs.fontSize || '0');
      var fsPt = fsPx > 0 ? Math.round(fsPx * 72 / 96 * 2) / 2 : parentStyle.fontSizePt;
      var ff = mapCssFont(cs.fontFamily) || parentStyle.fontFamily;
      var linkUrl = (tag === 'a' && el.getAttribute('href')) ? el.getAttribute('href') : parentStyle.linkUrl;
      return {
        bold: isBold, italic: isItalic, underline: isUnderline, strike: isStrike,
        colorHex: colorHex, bgHex: bgHex, fontSizePt: fsPt, fontFamily: ff, linkUrl: linkUrl
      };
    }

    function walk(node, st) {
      if (node.nodeType === 3) {
        var txt = (node.nodeValue || '').replace(/\u00a0/g, ' ');
        if (txt.length > 0) {
          runs.push({
            text: txt, bold: !!st.bold, italic: !!st.italic,
            underline: !!st.underline, strike: !!st.strike,
            colorHex: st.colorHex || null, bgHex: st.bgHex || null,
            fontFamily: st.fontFamily || null, fontSizePt: st.fontSizePt || null,
            linkUrl: st.linkUrl || null
          });
        }
        return;
      }
      if (node.nodeType !== 1) return;
      var tag = node.tagName.toLowerCase();
      if (tag === 'img' || node.classList.contains('li-marker')) return;
      if (tag === 'br') {
        var isTrailingPlaceholder = !node.nextSibling && node.parentNode === root && runs.length === 0;
        if (!isTrailingPlaceholder && runs.length > 0) {
          runs[runs.length - 1].text += '\n';
        }
        return;
      }
      var nextSt = (node === root) ? st : mergeStyle(st, node);
      for (var i = 0; i < node.childNodes.length; i++) {
        walk(node.childNodes[i], nextSt);
      }
    }

    var baseCs = window.getComputedStyle(root);
    var basePt = parseFloat(baseCs.fontSize || '0');
    var baseStyle = {
      bold: baseCs.fontWeight === 'bold' || parseInt(baseCs.fontWeight, 10) >= 600,
      italic: baseCs.fontStyle === 'italic',
      underline: false,
      strike: false,
      colorHex: rgbToHex(baseCs.color) || '$defaultColorHex',
      bgHex: null,
      fontSizePt: basePt > 0 ? Math.round(basePt * 72 / 96 * 2) / 2 : $defaultFontPt,
      fontFamily: mapCssFont(baseCs.fontFamily),
      linkUrl: null
    };
    walk(root, baseStyle);
    return runs;
  }

  function buildParagraphSpec(el) {
    var id = el.getAttribute('data-p-id');
    var hasMeta = dirtyMeta.has(id);
    return {
      pId: id,
      runs: extractRunsFromElement(el),
      align: hasMeta ? (el.getAttribute('data-align') || 'left') : null,
      listKind: hasMeta ? (el.getAttribute('data-list-kind') || 'none') : null,
      indentPt: hasMeta ? (parseFloat(el.getAttribute('data-indent-pt') || '0') || 0) : null
    };
  }

  function emitSelectionState() {
    if (!window.PaperlyBridge) return;
    var el = getActiveParaEl();
    var pid = el ? (el.getAttribute('data-p-id') || '') : '';
    activeId = pid;
    var cs = el ? window.getComputedStyle(el) : null;
    var focusNode = (window.getSelection() && window.getSelection().anchorNode) || el;
    if (focusNode && focusNode.nodeType === 3) focusNode = focusNode.parentNode;
    var fcs = (focusNode && focusNode.nodeType === 1) ? window.getComputedStyle(focusNode) : cs;

    var bold = document.queryCommandState ? !!document.queryCommandState('bold') : false;
    var italic = document.queryCommandState ? !!document.queryCommandState('italic') : false;
    var underline = document.queryCommandState ? !!document.queryCommandState('underline') : false;
    var strike = document.queryCommandState ? !!document.queryCommandState('strikeThrough') : false;
    if (!bold && fcs) bold = fcs.fontWeight === 'bold' || parseInt(fcs.fontWeight, 10) >= 600;
    if (!italic && fcs) italic = fcs.fontStyle === 'italic';

    var fsPx = fcs ? parseFloat(fcs.fontSize || '0') : 0;
    var fsPt = fsPx > 0 ? Math.round(fsPx * 72 / 96) : Math.round($defaultFontPt);
    var col = fcs ? (rgbToHex(fcs.color) || '$defaultColorHex') : '$defaultColorHex';
    var hl = (focusNode && focusNode.style && focusNode.style.backgroundColor) ? rgbToHex(focusNode.style.backgroundColor) : null;
    var align = el ? (el.getAttribute('data-align') || 'left') : 'left';
    var listKind = el ? (el.getAttribute('data-list-kind') || 'none') : 'none';
    var fontName = fcs ? mapCssFont(fcs.fontFamily) : 'Sans';
    var inTable = !!(el && el.closest && el.closest('td'));

    var allText = (document.body.innerText || '').trim();
    var words = allText.length === 0 ? 0 : allText.split(/\s+/).filter(Boolean).length;

    window.PaperlyBridge.onSelectionState(JSON.stringify({
      activePId: pid,
      bold: bold,
      italic: italic,
      underline: underline,
      strike: strike,
      align: align,
      listKind: listKind,
      fontName: fontName,
      fontSizePt: fsPt,
      colorHex: col,
      highlightHex: hl,
      inTable: inTable,
      wordCount: words,
      charCount: allText.length
    }));
  }

  function scheduleFlush(delayMs) {
    if (flushTimer) clearTimeout(flushTimer);
    flushTimer = setTimeout(function() {
      flushTimer = null;
      window.paperlyFlushEdits(true);
    }, delayMs || 450);
  }

  window.paperlyFlushEdits = function(pushUndo) {
    if (flushTimer) { clearTimeout(flushTimer); flushTimer = null; }
    if (!window.PaperlyBridge) return false;
    if (dirtyIds.size === 0 && insertOrder.length === 0 && deletedIds.size === 0) return false;

    var updates = [];
    var inserts = [];
    var insertedSet = new Set(insertOrder);

    dirtyIds.forEach(function(id) {
      if (deletedIds.has(id) || insertedSet.has(id)) return;
      var el = document.querySelector('[data-p-id="' + id + '"]');
      if (el) updates.push(buildParagraphSpec(el));
    });

    insertOrder.forEach(function(newId) {
      if (deletedIds.has(newId)) return;
      var el = document.querySelector('[data-p-id="' + newId + '"]');
      if (el) {
        var spec = buildParagraphSpec(el);
        inserts.push({
          newId: newId,
          afterId: insertedMap.get(newId) || '',
          runs: spec.runs,
          align: el.getAttribute('data-align') || 'left',
          listKind: el.getAttribute('data-list-kind') || 'none',
          indentPt: parseFloat(el.getAttribute('data-indent-pt') || '0') || 0
        });
      }
    });

    var deletions = Array.from(deletedIds);
    dirtyIds.clear();
    dirtyMeta.clear();
    insertOrder = [];
    insertedMap.clear();
    deletedIds.clear();

    var payload = JSON.stringify({ updates: updates, inserts: inserts, deletions: deletions });
    window.PaperlyBridge.onBatchPatch(payload, !!pushUndo);
    return true;
  };

  window.paperlyFocusParagraph = function(pId) {
    var el = pId ? document.querySelector('[data-p-id="' + pId + '"]') : null;
    if (el) placeCaretAtEnd(el);
  };

  window.paperlyRemapIds = function(remap) {
    if (!remap) return;
    var resolved = [];
    Object.keys(remap).forEach(function(oldId) {
      var el = document.querySelector('[data-p-id="' + oldId + '"]');
      if (el) resolved.push({ el: el, oldId: oldId, newId: remap[oldId] });
    });
    resolved.forEach(function(item) {
      item.el.setAttribute('data-p-id', item.newId);
      if (activeId === item.oldId) activeId = item.newId;
    });
    if (dirtyIds.size > 0) {
      var nextDirty = new Set();
      dirtyIds.forEach(function(id) { nextDirty.add(remap[id] || id); });
      dirtyIds = nextDirty;
    }
    if (dirtyMeta.size > 0) {
      var nextMeta = new Set();
      dirtyMeta.forEach(function(id) { nextMeta.add(remap[id] || id); });
      dirtyMeta = nextMeta;
    }
    if (insertOrder.length > 0) {
      insertOrder = insertOrder.map(function(id) { return remap[id] || id; });
      var nextInsMap = new Map();
      insertedMap.forEach(function(afterId, k) {
        nextInsMap.set(remap[k] || k, remap[afterId] || afterId);
      });
      insertedMap = nextInsMap;
    }
  };

  window.paperlyGetActivePId = function() {
    var el = getActiveParaEl();
    return el ? (el.getAttribute('data-p-id') || '') : activeId;
  };

  window.paperlyFormat = function(cmd, value) {
    var el = getActiveParaEl();
    if (!el) return;
    var pid = el.getAttribute('data-p-id');
    el.focus();

    if (cmd === 'justifyLeft' || cmd === 'justifyCenter' || cmd === 'justifyRight') {
      var align = cmd === 'justifyCenter' ? 'center' : (cmd === 'justifyRight' ? 'right' : 'left');
      el.style.textAlign = align;
      el.setAttribute('data-align', align);
      if (el.parentElement && el.parentElement.classList.contains('li-row')) {
        el.parentElement.style.textAlign = align;
      }
      dirtyIds.add(pid);
      dirtyMeta.add(pid);
      window.paperlyFlushEdits(true);
      emitSelectionState();
      return;
    }

    if (cmd === 'indent' || cmd === 'outdent') {
      var curInd = parseFloat(el.getAttribute('data-indent-pt') || '0') || 0;
      var nextInd = cmd === 'indent' ? Math.min(144, curInd + 18) : Math.max(0, curInd - 18);
      el.setAttribute('data-indent-pt', String(nextInd));
      var host = (el.parentElement && el.parentElement.classList.contains('li-row')) ? el.parentElement : el;
      host.style.marginLeft = nextInd + 'pt';
      dirtyIds.add(pid);
      dirtyMeta.add(pid);
      window.paperlyFlushEdits(true);
      emitSelectionState();
      return;
    }

    if (cmd === 'bulletList' || cmd === 'orderedList') {
      var wantKind = cmd === 'orderedList' ? 'number' : 'bullet';
      var curKind = el.getAttribute('data-list-kind') || 'none';
      var nextKind = (curKind === wantKind) ? 'none' : wantKind;
      el.setAttribute('data-list-kind', nextKind);
      if (nextKind === 'none') {
        if (el.parentElement && el.parentElement.classList.contains('li-row')) {
          var row = el.parentElement;
          var p = document.createElement('p');
          p.setAttribute('data-p-id', pid);
          p.setAttribute('contenteditable', 'true');
          p.setAttribute('spellcheck', 'true');
          p.setAttribute('data-align', el.getAttribute('data-align') || 'left');
          p.setAttribute('data-list-kind', 'none');
          p.setAttribute('data-indent-pt', el.getAttribute('data-indent-pt') || '0');
          p.innerHTML = el.innerHTML || '<br/>';
          row.parentNode.replaceChild(p, row);
          el = p;
        }
      } else {
        var markerText = wantKind === 'number' ? '1.' : '•';
        if (el.parentElement && el.parentElement.classList.contains('li-row')) {
          var mk = el.parentElement.querySelector('.li-marker');
          if (mk) mk.textContent = markerText;
        } else {
          var liRow = document.createElement('div');
          liRow.className = 'li-row';
          var mkSpan = document.createElement('span');
          mkSpan.className = 'li-marker';
          mkSpan.setAttribute('contenteditable', 'false');
          mkSpan.textContent = markerText;
          var bodyDiv = document.createElement('div');
          bodyDiv.className = 'li-body';
          bodyDiv.setAttribute('data-p-id', pid);
          bodyDiv.setAttribute('contenteditable', 'true');
          bodyDiv.setAttribute('spellcheck', 'true');
          bodyDiv.setAttribute('data-align', el.getAttribute('data-align') || 'left');
          bodyDiv.setAttribute('data-list-kind', nextKind);
          bodyDiv.setAttribute('data-indent-pt', el.getAttribute('data-indent-pt') || '0');
          bodyDiv.innerHTML = el.innerHTML || '<br/>';
          liRow.appendChild(mkSpan);
          liRow.appendChild(bodyDiv);
          el.parentNode.replaceChild(liRow, el);
          el = bodyDiv;
        }
      }
      placeCaretAtEnd(el);
      dirtyIds.add(pid);
      dirtyMeta.add(pid);
      window.paperlyFlushEdits(true);
      emitSelectionState();
      return;
    }

    var sel = window.getSelection();
    var hasRangeSelection = sel && sel.rangeCount > 0 && !sel.isCollapsed;

    if (cmd === 'fontFamily' && value) {
      var css = fontToCss(value);
      if (hasRangeSelection) {
        document.execCommand('styleWithCSS', false, true);
        document.execCommand('fontName', false, css);
      } else {
        el.style.fontFamily = css;
        el.querySelectorAll('span').forEach(function(s) { s.style.fontFamily = css; });
      }
    } else if (cmd === 'fontSizePt' && value) {
      var pt = parseFloat(value) || 11;
      if (hasRangeSelection) {
        var r = sel.getRangeAt(0);
        var span = document.createElement('span');
        span.style.fontSize = pt + 'pt';
        span.appendChild(r.extractContents());
        r.insertNode(span);
        sel.removeAllRanges();
        var nr = document.createRange();
        nr.selectNodeContents(span);
        sel.addRange(nr);
      } else {
        el.style.fontSize = pt + 'pt';
        el.querySelectorAll('span').forEach(function(s) { s.style.fontSize = pt + 'pt'; });
      }
    } else if (cmd === 'foreColor' && value) {
      if (hasRangeSelection) {
        document.execCommand('styleWithCSS', false, true);
        document.execCommand('foreColor', false, value);
      } else {
        el.style.color = value;
        el.querySelectorAll('span').forEach(function(s) { s.style.color = value; });
      }
    } else if (cmd === 'hiliteColor') {
      if (hasRangeSelection) {
        document.execCommand('styleWithCSS', false, true);
        document.execCommand('hiliteColor', false, value || 'transparent');
      } else {
        el.style.backgroundColor = value || '';
        el.querySelectorAll('span').forEach(function(s) { s.style.backgroundColor = value || ''; });
      }
    } else {
      document.execCommand('styleWithCSS', false, true);
      document.execCommand(cmd, false, value || null);
    }

    dirtyIds.add(pid);
    window.paperlyFlushEdits(true);
    emitSelectionState();
  };

  document.addEventListener('focusin', function(e) {
    var t = e.target;
    if (t && t.hasAttribute && t.hasAttribute('data-p-id')) {
      activeId = t.getAttribute('data-p-id');
      emitSelectionState();
    }
  });

  document.addEventListener('selectionchange', function() {
    emitSelectionState();
  });

  document.addEventListener('input', function(e) {
    var t = e.target;
    while (t && t !== document.body) {
      if (t.nodeType === 1 && t.hasAttribute('data-p-id')) {
        dirtyIds.add(t.getAttribute('data-p-id'));
        scheduleFlush(450);
        emitSelectionState();
        break;
      }
      t = t.parentNode;
    }
  });

  document.addEventListener('keydown', function(e) {
    var el = getActiveParaEl();
    if (!el) return;
    var pid = el.getAttribute('data-p-id');

    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      var sel = window.getSelection();
      var range = (sel && sel.rangeCount > 0) ? sel.getRangeAt(0) : null;
      var tailFrag = document.createDocumentFragment();
      if (range && el.contains(range.endContainer)) {
        var tailRange = document.createRange();
        tailRange.setStart(range.endContainer, range.endOffset);
        tailRange.setEnd(el, el.childNodes.length);
        tailFrag = tailRange.extractContents();
      }
      if (!el.textContent.trim() && !el.querySelector('img')) {
        el.innerHTML = '<br/>';
      }
      var newId = 'new_' + Date.now() + '_' + (nextSeq++);
      var newP = document.createElement('p');
      newP.setAttribute('data-p-id', newId);
      newP.setAttribute('contenteditable', 'true');
      newP.setAttribute('spellcheck', 'true');
      newP.setAttribute('data-align', el.getAttribute('data-align') || 'left');
      newP.setAttribute('data-list-kind', el.getAttribute('data-list-kind') || 'none');
      newP.setAttribute('data-indent-pt', el.getAttribute('data-indent-pt') || '0');
      newP.style.textAlign = el.style.textAlign || 'left';
      if (tailFrag.textContent.trim().length > 0) {
        newP.appendChild(tailFrag);
      } else {
        newP.innerHTML = '<br/>';
      }
      var insertHost = (el.parentElement && el.parentElement.classList.contains('li-row')) ? el.parentElement : el;
      insertHost.parentNode.insertBefore(newP, insertHost.nextSibling);

      dirtyIds.add(pid);
      insertOrder.push(newId);
      insertedMap.set(newId, pid);
      activeId = newId;
      placeCaretAtStart(newP);
      window.paperlyFlushEdits(true);
      emitSelectionState();
      return;
    }

    if (e.key === 'Backspace') {
      var isEmpty = (el.textContent || '').replace(/\u00a0/g, '').trim().length === 0 && !el.querySelector('img');
      if (isEmpty) {
        var host = (el.parentElement && el.parentElement.classList.contains('li-row')) ? el.parentElement : el;
        var prevHost = host.previousElementSibling;
        var prevP = prevHost ? (prevHost.hasAttribute('data-p-id') ? prevHost : prevHost.querySelector('[data-p-id]')) : null;
        if (prevP) {
          e.preventDefault();
          host.parentNode.removeChild(host);
          if (insertedMap.has(pid)) {
            insertedMap.delete(pid);
            insertOrder = insertOrder.filter(function(x) { return x !== pid; });
          } else {
            deletedIds.add(pid);
          }
          dirtyIds.delete(pid);
          dirtyMeta.delete(pid);
          placeCaretAtEnd(prevP);
          window.paperlyFlushEdits(true);
          emitSelectionState();
        }
      }
    }
  });

  setTimeout(emitSelectionState, 120);
})();
</script>
""".trimIndent()
}

