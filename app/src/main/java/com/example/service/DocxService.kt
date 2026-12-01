package com.example.service

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Xml
import com.example.model.BlockAlignment
import com.example.model.RichBlock
import com.example.model.RichBlockType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

data class DocxRenderedHtml(
    val html: String,
    val baseUrl: String?,
    val pageWidthPt: Float = 595f
)

class DocxService {

    suspend fun readDocx(file: File): List<RichBlock> = withContext(Dispatchers.IO) {
        var documentXml: ByteArray? = null
        ZipInputStream(FileInputStream(file)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    documentXml = zis.readBytes()
                    break
                }
                entry = zis.nextEntry
            }
        }
        val xmlBytes = documentXml ?: throw IllegalStateException("Invalid DOCX: missing word/document.xml")
        parseDocumentXml(xmlBytes)
    }

    private fun parseDocumentXml(xmlBytes: ByteArray): List<RichBlock> {
        val blocks = mutableListOf<RichBlock>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(xmlBytes.inputStream(), "UTF-8")
        }

        var inParagraph = false
        var inRun = false
        var inTable = false
        var inTableRow = false
        var inTableCell = false

        var pStyle = ""
        var pAlign = BlockAlignment.START
        var hasNumPr = false
        val pText = StringBuilder()
        var pBold = false
        var pItalic = false
        var pUnderline = false
        var pStrike = false
        var pColorHex = "#1F1A17"

        val currentTableRows = mutableListOf<MutableList<String>>()
        var currentRow = mutableListOf<String>()
        val currentCellText = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name ?: ""
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (tag) {
                        "w:tbl" -> {
                            inTable = true
                            currentTableRows.clear()
                        }
                        "w:tr" -> if (inTable) {
                            inTableRow = true
                            currentRow = mutableListOf()
                        }
                        "w:tc" -> if (inTableRow) {
                            inTableCell = true
                            currentCellText.clear()
                        }
                        "w:p" -> {
                            inParagraph = true
                            pStyle = ""
                            pAlign = BlockAlignment.START
                            hasNumPr = false
                            pText.clear()
                            pBold = false
                            pItalic = false
                            pUnderline = false
                            pStrike = false
                            pColorHex = "#1F1A17"
                        }
                        "w:pStyle" -> if (inParagraph) {
                            pStyle = parser.getAttributeValue(null, "w:val").orEmpty()
                        }
                        "w:jc" -> if (inParagraph) {
                            val v = parser.getAttributeValue(null, "w:val").orEmpty()
                            pAlign = when (v) {
                                "center" -> BlockAlignment.CENTER
                                "right", "end" -> BlockAlignment.END
                                else -> BlockAlignment.START
                            }
                        }
                        "w:numPr" -> if (inParagraph) hasNumPr = true
                        "w:r" -> if (inParagraph) inRun = true
                        "w:b" -> if (inRun) pBold = true
                        "w:i" -> if (inRun) pItalic = true
                        "w:u" -> if (inRun) pUnderline = true
                        "w:strike" -> if (inRun) pStrike = true
                        "w:color" -> if (inRun) {
                            val hex = parser.getAttributeValue(null, "w:val").orEmpty()
                            if (hex.length == 6 && hex != "auto") pColorHex = "#$hex"
                        }
                        "w:t" -> if (inRun) {
                            val textVal = parser.nextText()
                            if (inTableCell) {
                                currentCellText.append(textVal)
                            } else {
                                pText.append(textVal)
                            }
                        }
                        "w:br" -> if (inRun) {
                            if (inTableCell) currentCellText.append("\n") else pText.append("\n")
                        }
                        "w:tab" -> if (inRun) {
                            if (inTableCell) currentCellText.append(" ") else pText.append("    ")
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (tag) {
                        "w:r" -> inRun = false
                        "w:p" -> {
                            if (inTableCell) {
                                if (currentCellText.isNotEmpty()) currentCellText.append(" ")
                            } else if (inParagraph) {
                                val type = when {
                                    pStyle.contains("Heading1", true) || pStyle == "Title" -> RichBlockType.HEADING_1
                                    pStyle.contains("Heading2", true) -> RichBlockType.HEADING_2
                                    pStyle.contains("Heading3", true) -> RichBlockType.HEADING_3
                                    pStyle.contains("Quote", true) -> RichBlockType.BLOCKQUOTE
                                    hasNumPr -> RichBlockType.BULLET_ITEM
                                    else -> RichBlockType.PARAGRAPH
                                }
                                val fontSp = when (type) {
                                    RichBlockType.HEADING_1 -> 24
                                    RichBlockType.HEADING_2 -> 20
                                    RichBlockType.HEADING_3 -> 18
                                    else -> 16
                                }
                                blocks.add(
                                    RichBlock(
                                        type = type,
                                        text = pText.toString(),
                                        isBold = pBold || type == RichBlockType.HEADING_1 || type == RichBlockType.HEADING_2,
                                        isItalic = pItalic || type == RichBlockType.BLOCKQUOTE,
                                        isUnderline = pUnderline,
                                        isStrikethrough = pStrike,
                                        fontSizeSp = fontSp,
                                        textColorHex = pColorHex,
                                        alignment = pAlign
                                    )
                                )
                            }
                            inParagraph = false
                        }
                        "w:tc" -> {
                            if (inTableCell) {
                                currentRow.add(currentCellText.toString().trim())
                            }
                            inTableCell = false
                        }
                        "w:tr" -> {
                            if (inTableRow && currentRow.isNotEmpty()) {
                                currentTableRows.add(currentRow)
                            }
                            inTableRow = false
                        }
                        "w:tbl" -> {
                            if (inTable && currentTableRows.isNotEmpty()) {
                                blocks.add(
                                    RichBlock(
                                        type = RichBlockType.TABLE,
                                        tableRows = currentTableRows.map { it.toList() }
                                    )
                                )
                            }
                            inTable = false
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return if (blocks.isEmpty()) listOf(RichBlock(text = "")) else blocks
    }

    suspend fun writeDocx(blocks: List<RichBlock>, outputFile: File): File = withContext(Dispatchers.IO) {
        ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
            fun putXml(path: String, content: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            putXml(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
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

            val bodyXml = buildString {
                for (block in blocks) {
                    if (block.type == RichBlockType.TABLE) {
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
                        val alignXml = when (block.alignment) {
                            BlockAlignment.CENTER -> "<w:jc w:val=\"center\"/>"
                            BlockAlignment.END -> "<w:jc w:val=\"right\"/>"
                            BlockAlignment.START -> ""
                        }
                        val styleXml = when (block.type) {
                            RichBlockType.HEADING_1 -> "<w:pStyle w:val=\"Heading1\"/>"
                            RichBlockType.HEADING_2 -> "<w:pStyle w:val=\"Heading2\"/>"
                            RichBlockType.HEADING_3 -> "<w:pStyle w:val=\"Heading3\"/>"
                            RichBlockType.BLOCKQUOTE -> "<w:ind w:left=\"720\"/>"
                            else -> ""
                        }
                        val prefix = when (block.type) {
                            RichBlockType.BULLET_ITEM -> "• "
                            RichBlockType.NUMBERED_ITEM -> "1. "
                            else -> ""
                        }
                        val cleanColor = block.textColorHex.removePrefix("#").takeIf { it.length == 6 } ?: "1F1A17"
                        val szHalfPt = (block.fontSizeSp * 2).coerceIn(16, 96)
                        val rPr = buildString {
                            if (block.isBold || block.type == RichBlockType.HEADING_1 || block.type == RichBlockType.HEADING_2) append("<w:b/>")
                            if (block.isItalic || block.type == RichBlockType.BLOCKQUOTE) append("<w:i/>")
                            if (block.isUnderline) append("<w:u w:val=\"single\"/>")
                            if (block.isStrikethrough) append("<w:strike/>")
                            append("<w:color w:val=\"$cleanColor\"/>")
                            append("<w:sz w:val=\"$szHalfPt\"/>")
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
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $bodyXml
    <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/></w:sectPr>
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
                        textSize = block.fontSizeSp.toFloat().coerceIn(11f, 28f)
                        color = runCatching { Color.parseColor(block.textColorHex) }.getOrDefault(Color.parseColor("#1F1A17"))
                        typeface = Typeface.create(Typeface.SERIF, styleFlags)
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
            when (b.type) {
                RichBlockType.HEADING_1 -> append("<h1>${escapeHtml(b.text)}</h1>\n")
                RichBlockType.HEADING_2 -> append("<h2>${escapeHtml(b.text)}</h2>\n")
                RichBlockType.HEADING_3 -> append("<h3>${escapeHtml(b.text)}</h3>\n")
                RichBlockType.BLOCKQUOTE -> append("<blockquote>${escapeHtml(b.text)}</blockquote>\n")
                RichBlockType.HORIZONTAL_RULE -> append("<hr/>\n")
                RichBlockType.BULLET_ITEM -> append("<ul><li>${escapeHtml(b.text)}</li></ul>\n")
                RichBlockType.NUMBERED_ITEM -> append("<ol start=\"${idx + 1}\"><li>${escapeHtml(b.text)}</li></ol>\n")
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
                    append("<p>$content</p>\n")
                }
            }
        }
        append("</body></html>")
    }

    fun exportToMarkdown(blocks: List<RichBlock>): String = buildString {
        blocks.forEachIndexed { idx, b ->
            when (b.type) {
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
            RichBlockType.HORIZONTAL_RULE -> "--------"
            RichBlockType.TABLE -> b.tableRows.joinToString("\n") { it.joinToString("\t") }
            RichBlockType.BULLET_ITEM -> "• ${b.text}"
            else -> b.text
        }
    }

    suspend fun renderDocxToHtmlDocument(
        file: File,
        mediaDir: File,
        fitLandscape: Boolean = false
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

        // Extract media files cleanly for WebView file:// access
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
            ?: return@withContext renderBlocksToHtmlDocument(readDocx(file))

        val sectPr = findLastChild(body, "w:sectPr")
        val pgSzEl = sectPr?.let { findFirstChild(it, "w:pgSz") }
        val pgMarEl = sectPr?.let { findFirstChild(it, "w:pgMar") }

        val pageWidthPt = (pgSzEl?.getAttribute("w:w")?.toFloatOrNull()?.div(20f) ?: 595f).coerceIn(360f, 1100f)
        val marginTopPt = (pgMarEl?.getAttribute("w:top")?.toFloatOrNull()?.div(20f) ?: 28f).coerceIn(0f, 96f)
        val marginRightPt = (pgMarEl?.getAttribute("w:right")?.toFloatOrNull()?.div(20f) ?: 28f).coerceIn(0f, 96f)
        val marginBottomPt = (pgMarEl?.getAttribute("w:bottom")?.toFloatOrNull()?.div(20f) ?: 28f).coerceIn(0f, 96f)
        val marginLeftPt = (pgMarEl?.getAttribute("w:left")?.toFloatOrNull()?.div(20f) ?: 28f).coerceIn(0f, 96f)

        val ctx = DocxHtmlRenderContext(
            relsMap = relsMap,
            stylesMap = stylesMap,
            numberingMap = numberingMap
        )

        val renderedBody = renderContainerChildren(body, ctx)
        val pageMaxWidthPx = if (fitLandscape) "100%" else "${(pageWidthPt * 1.333f).toInt()}px"

        val html = buildString {
            append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\">")
            append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, minimum-scale=0.5, maximum-scale=5.0, user-scalable=yes\"/>")
            append("<style>")
            append("*{box-sizing:border-box;}")
            append("html,body{margin:0;padding:0;background:transparent;font-family:-apple-system,'Plus Jakarta Sans','Segoe UI',Roboto,sans-serif;-webkit-text-size-adjust:100%;}")
            append(".page-wrap{padding:12px 6px 24px 6px;display:flex;justify-content:center;}")
            append(".docx-page{width:100%;max-width:$pageMaxWidthPx;background:#FFFFFF;color:#1F1A17;")
            append("padding:${marginTopPt}pt ${marginRightPt}pt ${marginBottomPt}pt ${marginLeftPt}pt;")
            append("border-radius:4px;box-shadow:0 6px 24px rgba(0,0,0,0.22);overflow-wrap:anywhere;}")
            append("p{margin:0 0 4pt 0;line-height:1.35;font-size:${ctx.defaultFontPt}pt;color:${ctx.defaultColorHex};}")
            append("table{border-collapse:collapse;width:100%;table-layout:fixed;margin:0;}")
            append("td{vertical-align:top;overflow-wrap:anywhere;word-break:break-word;}")
            append(".li-row{display:flex;align-items:flex-start;margin:0 0 2.5pt 0;line-height:1.35;}")
            append(".li-marker{flex:0 0 auto;min-width:13pt;display:inline-block;}")
            append(".li-body{flex:1 1 auto;min-width:0;}")
            append("a{color:#1B5E9E;text-decoration:underline;}")
            append("img{max-width:100%;height:auto;vertical-align:middle;}")
            append("</style></head><body>")
            append("<div class=\"page-wrap\"><div class=\"docx-page\">")
            append(renderedBody)
            append("</div></div></body></html>")
        }

        DocxRenderedHtml(
            html = html,
            baseUrl = "file://${mediaDir.absolutePath}/",
            pageWidthPt = pageWidthPt
        )
    }

    fun renderBlocksToHtmlDocument(
        blocks: List<RichBlock>,
        fitLandscape: Boolean = false
    ): DocxRenderedHtml {
        val maxW = if (fitLandscape) "100%" else "794px"
        val bodyHtml = buildString {
            for ((idx, b) in blocks.withIndex()) {
                val align = when (b.alignment) {
                    BlockAlignment.CENTER -> "center"
                    BlockAlignment.END -> "right"
                    BlockAlignment.START -> "left"
                }
                val color = b.textColorHex.takeIf { it.startsWith("#") && it.length == 7 } ?: "#1F1A17"
                val dec = buildList {
                    if (b.isUnderline) add("underline")
                    if (b.isStrikethrough) add("line-through")
                }.joinToString(" ").ifEmpty { "none" }
                val style = "text-align:$align;color:$color;font-size:${b.fontSizeSp}px;" +
                    (if (b.isBold) "font-weight:700;" else "") +
                    (if (b.isItalic) "font-style:italic;" else "") +
                    "text-decoration:$dec;"

                when (b.type) {
                    RichBlockType.HEADING_1 -> append("<h1 style=\"margin:8pt 0 6pt 0;font-size:22pt;border-bottom:1.2px solid #222;padding-bottom:3pt;text-align:$align;\">${escapeHtml(b.text)}</h1>")
                    RichBlockType.HEADING_2 -> append("<h2 style=\"margin:7pt 0 5pt 0;font-size:17pt;border-bottom:1px solid #444;padding-bottom:2pt;text-align:$align;\">${escapeHtml(b.text)}</h2>")
                    RichBlockType.HEADING_3 -> append("<h3 style=\"margin:6pt 0 4pt 0;font-size:14pt;text-align:$align;\">${escapeHtml(b.text)}</h3>")
                    RichBlockType.BLOCKQUOTE -> append("<blockquote style=\"margin:6pt 0;padding-left:10pt;border-left:3px solid #C4501B;color:#444;\">${escapeHtml(b.text)}</blockquote>")
                    RichBlockType.HORIZONTAL_RULE -> append("<hr style=\"border:none;border-top:1.5px solid #C4501B;margin:8pt 0;\"/>")
                    RichBlockType.BULLET_ITEM -> append("<div class=\"li-row\"><span class=\"li-marker\">•</span><div class=\"li-body\" style=\"$style\">${escapeHtml(b.text)}</div></div>")
                    RichBlockType.NUMBERED_ITEM -> append("<div class=\"li-row\"><span class=\"li-marker\">${idx + 1}.</span><div class=\"li-body\" style=\"$style\">${escapeHtml(b.text)}</div></div>")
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
        val html = """
            <!DOCTYPE html><html><head><meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0, minimum-scale=0.5, maximum-scale=5.0, user-scalable=yes"/>
            <style>
            *{box-sizing:border-box;}
            html,body{margin:0;padding:0;background:transparent;font-family:-apple-system,'Plus Jakarta Sans','Segoe UI',Roboto,sans-serif;}
            .page-wrap{padding:12px 6px 24px 6px;display:flex;justify-content:center;}
            .docx-page{width:100%;max-width:$maxW;background:#FFFFFF;color:#1F1A17;padding:28pt;border-radius:4px;box-shadow:0 6px 24px rgba(0,0,0,0.22);overflow-wrap:anywhere;}
            .li-row{display:flex;align-items:flex-start;margin:0 0 4pt 0;line-height:1.4;}
            .li-marker{flex:0 0 auto;min-width:14pt;}
            .li-body{flex:1 1 auto;min-width:0;}
            </style></head><body><div class="page-wrap"><div class="docx-page">$bodyHtml</div></div></body></html>
        """.trimIndent()
        return DocxRenderedHtml(html = html, baseUrl = null, pageWidthPt = 595f)
    }

    private data class DocxRel(val target: String, val isExternal: Boolean)

    private data class DocxStyleDef(
        val basedOn: String? = null,
        val fontSizePt: Float? = null,
        val colorHex: String? = null,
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
        val listCounters: MutableMap<String, Int> = mutableMapOf()
    ) {
        val defaultFontPt: Float = stylesMap["__docDefault__"]?.fontSizePt ?: 10.5f
        val defaultColorHex: String = stylesMap["__docDefault__"]?.colorHex ?: "#1F1A17"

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

        if (!numId.isNullOrBlank() && numId != "0" && runsHtml.isNotBlank()) {
            val isBullet = ctx.numberingMap.isBullet(numId, ilvl)
            val marker = if (isBullet) {
                "•"
            } else {
                val key = "${numId}_$ilvl"
                val next = (ctx.listCounters[key] ?: 0) + 1
                ctx.listCounters[key] = next
                "$next."
            }
            val listMarginLeft = (leftInd + ilvl * 10f).coerceAtLeast(2f)
            return "<div class=\"li-row\" style=\"margin:${spaceBefore}pt 0 ${spaceAfter}pt ${listMarginLeft}pt;text-align:$align;" +
                (if (bottomB != null) "border-bottom:$bottomB;padding-bottom:2pt;" else "") +
                "\"><span class=\"li-marker\">$marker</span><div class=\"li-body\">$runsHtml</div></div>"
        }

        val bodyContent = if (runsHtml.isEmpty()) {
            if (bottomB != null || topB != null) "" else "&nbsp;"
        } else {
            runsHtml
        }
        return "<p style=\"$pStyleCss\">$bodyContent</p>"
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
        val bgHex = rPr?.let { findFirstChild(it, "w:shd") }?.getAttribute("w:fill")?.let(::normalizeHexColor)
            ?: rPr?.let { findFirstChild(it, "w:highlight") }?.getAttribute("w:val")?.let(::highlightNameToHex)

        val css = buildString {
            append("font-size:${szPt}pt;color:$colorHex;")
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

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun escapeHtml(s: String): String = escapeXml(s)
}
