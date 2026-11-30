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
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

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

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun escapeHtml(s: String): String = escapeXml(s)
}
