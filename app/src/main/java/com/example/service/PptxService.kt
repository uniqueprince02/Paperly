package com.example.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Xml
import com.example.model.PptxSlide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class PptxService {

    suspend fun readPptx(file: File): List<PptxSlide> = withContext(Dispatchers.IO) {
        val header = ByteArray(8)
        val headerLen = FileInputStream(file).use { it.read(header) }
        val isZip = headerLen >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()

        if (!isZip) {
            val allBytes = file.readBytes()
            if (LegacyPptParser.isOle2File(allBytes)) {
                return@withContext LegacyPptParser.parse(allBytes)
            }
            throw IllegalStateException("Invalid PowerPoint file: unrecognized .ppt/.pptx container.")
        }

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

        val slideKeys = entries.keys
            .filter { it.matches(Regex("^ppt/slides/slide\\d+\\.xml$")) }
            .sortedBy { it.removePrefix("ppt/slides/slide").removeSuffix(".xml").toIntOrNull() ?: 9999 }

        if (slideKeys.isEmpty()) {
            throw IllegalStateException("Invalid PPTX: no slides found.")
        }

        slideKeys.mapIndexed { idx, slidePath ->
            val slideNum = slidePath.removePrefix("ppt/slides/slide").removeSuffix(".xml").toIntOrNull() ?: (idx + 1)
            val paragraphs = extractParagraphs(entries[slidePath]!!)
            val notesBytes = entries["ppt/notesSlides/notesSlide${slideNum}.xml"]
            val notes = notesBytes?.let { extractParagraphs(it).joinToString("\n") }.orEmpty()
            PptxSlide(
                index = idx + 1,
                title = paragraphs.firstOrNull().orEmpty().ifBlank { "Slide ${idx + 1}" },
                bodyLines = paragraphs.drop(1).filter { it.isNotBlank() },
                notes = notes
            )
        }
    }

    private fun extractParagraphs(xmlBytes: ByteArray): List<String> {
        val paragraphs = mutableListOf<String>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(xmlBytes.inputStream(), "UTF-8")
        }
        var inParagraph = false
        var inTableRow = false
        var inTableCell = false
        val pText = StringBuilder()
        val cellText = StringBuilder()
        val rowCells = mutableListOf<String>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "a:tr" -> { inTableRow = true; rowCells.clear() }
                    "a:tc" -> if (inTableRow) { inTableCell = true; cellText.clear() }
                    "a:p" -> { inParagraph = true; pText.clear() }
                    "a:t" -> if (inParagraph) {
                        val t = parser.nextText()
                        if (inTableCell) cellText.append(t) else pText.append(t)
                    }
                    "a:br" -> if (inParagraph) {
                        if (inTableCell) cellText.append(" ") else pText.append("\n")
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "a:p" -> {
                        if (inTableCell) {
                            if (cellText.isNotEmpty()) cellText.append(" ")
                        } else {
                            val str = pText.toString().trim()
                            if (str.isNotEmpty()) paragraphs.add(str)
                        }
                        inParagraph = false
                    }
                    "a:tc" -> {
                        if (inTableCell) {
                            rowCells.add(cellText.toString().trim())
                            inTableCell = false
                        }
                    }
                    "a:tr" -> {
                        if (inTableRow) {
                            val rowLine = rowCells.filter { it.isNotBlank() }.joinToString("  |  ")
                            if (rowLine.isNotBlank()) paragraphs.add(rowLine)
                            inTableRow = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return paragraphs
    }

    fun renderSlideToBitmap(slide: PptxSlide, width: Int = 1280, height: Int = 720): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#FAF7F2"))

        // Top accent bar
        val accentPaint = Paint().apply { color = Color.parseColor("#C4501B") }
        canvas.drawRect(0f, 0f, width.toFloat(), 14f, accentPaint)

        // Slide number badge
        val badgePaint = TextPaint().apply {
            color = Color.parseColor("#6B6058")
            textSize = 24f
            isAntiAlias = true
        }
        canvas.drawText("Slide ${slide.index}", width - 160f, height - 36f, badgePaint)

        // Title
        val titlePaint = TextPaint().apply {
            color = Color.parseColor("#1F1A17")
            textSize = 44f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val titleLayout = StaticLayout.Builder.obtain(slide.title, 0, slide.title.length, titlePaint, width - 140)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(70f, 64f)
        titleLayout.draw(canvas)
        canvas.restore()

        // Divider
        val divPaint = Paint().apply { color = Color.parseColor("#E0D5C8"); strokeWidth = 3f }
        val bodyStartY = 64f + titleLayout.height + 24f
        canvas.drawLine(70f, bodyStartY, (width - 70).toFloat(), bodyStartY, divPaint)

        // Body bullets
        val bodyPaint = TextPaint().apply {
            color = Color.parseColor("#2E2722")
            textSize = 28f
            isAntiAlias = true
        }
        val bodyText = slide.bodyLines.joinToString("\n\n") { "•  $it" }.ifBlank { "(No body text on slide)" }
        val bodyLayout = StaticLayout.Builder.obtain(bodyText, 0, bodyText.length, bodyPaint, width - 140)
            .setLineSpacing(6f, 1.15f)
            .build()
        canvas.save()
        canvas.translate(70f, bodyStartY + 28f)
        bodyLayout.draw(canvas)
        canvas.restore()

        return bmp
    }

    suspend fun exportSlidesAsZip(
        slides: List<PptxSlide>,
        outputZip: File,
        entryBaseName: String? = null
    ): File = withContext(Dispatchers.IO) {
        ZipOutputStream(FileOutputStream(outputZip)).use { zos ->
            for (slide in slides) {
                val bmp = renderSlideToBitmap(slide)
                try {
                    val entryName = if (!entryBaseName.isNullOrBlank()) {
                        FileNamingEngine.childEntryName(entryBaseName, slide.index, "png")
                    } else {
                        "slide_${slide.index.toString().padStart(2, '0')}.png"
                    }
                    zos.putNextEntry(ZipEntry(entryName))
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, zos)
                    zos.closeEntry()
                } finally {
                    bmp.recycle()
                }
            }
        }
        outputZip
    }

    suspend fun exportToPdf(slides: List<PptxSlide>, outputFile: File): File = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        val pageWidth = 960
        val pageHeight = 540
        slides.forEachIndexed { idx, slide ->
            val bmp = renderSlideToBitmap(slide, width = pageWidth, height = pageHeight)
            try {
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create())
                page.canvas.drawBitmap(bmp, 0f, 0f, null)
                pdf.finishPage(page)
            } finally {
                bmp.recycle()
            }
        }
        FileOutputStream(outputFile).use { pdf.writeTo(it) }
        pdf.close()
        outputFile
    }

    fun exportText(slides: List<PptxSlide>, asMarkdown: Boolean): String = buildString {
        for (s in slides) {
            if (asMarkdown) {
                append("## Slide ${s.index}: ${s.title}\n\n")
                s.bodyLines.forEach { append("- $it\n") }
                if (s.notes.isNotBlank()) append("\n> Notes: ${s.notes}\n")
                append("\n---\n\n")
            } else {
                append("=== Slide ${s.index}: ${s.title} ===\n")
                s.bodyLines.forEach { append("• $it\n") }
                if (s.notes.isNotBlank()) append("Notes: ${s.notes}\n")
                append("\n")
            }
        }
    }
}
