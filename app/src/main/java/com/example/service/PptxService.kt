package com.example.service

import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import com.example.model.PptxSlide
import com.example.model.PresentationDocument
import com.example.model.PresentationThemeSpec
import com.example.model.PresentationThemes
import com.example.model.SlideLayoutType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class PptxService {

    suspend fun readPptx(file: File): List<PptxSlide> = readPresentation(file).slides

    suspend fun readPresentation(file: File): PresentationDocument = withContext(Dispatchers.IO) {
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
                val parsedLegacy = LegacyPptParser.parse(allBytes)
                val first = parsedLegacy.firstOrNull()
                return@withContext PresentationDocument(
                    slides = parsedLegacy,
                    slideWidthPt = first?.slideWidthPt ?: 720f,
                    slideHeightPt = first?.slideHeightPt ?: 540f,
                    theme = PresentationThemes.DEFAULT,
                    originalEntries = emptyMap(),
                    sourceFormat = "ppt",
                    dirtySlideIds = parsedLegacy.map { it.id }.toSet(),
                    structureModified = true
                )
            }
            throw IllegalStateException("Invalid PowerPoint file: unrecognized .ppt/.pptx container.")
        }

        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(FileInputStream(file)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }

        OoxmlPptxParser.parsePresentation(entries)
    }

    fun createBlankPresentation(
        initialLayout: SlideLayoutType = SlideLayoutType.TITLE_SLIDE,
        theme: PresentationThemeSpec = PresentationThemes.DEFAULT,
        wide16x9: Boolean = true
    ): PresentationDocument = PptxOoxmlWriter.createBlankPresentation(initialLayout, theme, wide16x9)

    suspend fun savePresentation(document: PresentationDocument, outputFile: File): File = withContext(Dispatchers.IO) {
        PptxOoxmlWriter.writePresentation(document, outputFile)
    }

    fun renderSlideToBitmap(slide: PptxSlide, width: Int = 1280, height: Int = 0): Bitmap {
        return SlideBitmapRenderer.render(slide, width = width, height = height)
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

    /**
     * Exports slides directly as vector Canvas graphics & text into Android [PdfDocument].
     */
    suspend fun exportToPdf(slides: List<PptxSlide>, outputFile: File): File = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        val pageWidth = 960
        slides.forEachIndexed { idx, slide ->
            val pageHeight = SlideBitmapRenderer.targetHeightForWidth(slide, pageWidth)
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create())
            SlideBitmapRenderer.drawSlideToCanvas(
                slide = slide,
                canvas = page.canvas,
                outW = pageWidth.toFloat(),
                outH = pageHeight.toFloat()
            )
            pdf.finishPage(page)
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
