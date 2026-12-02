package com.example.scanner.export

import android.graphics.Bitmap
import com.example.model.PdfPageSize
import com.example.scanner.filters.DocumentFilterEngine
import com.example.scanner.model.ExportedScanResult
import com.example.scanner.model.ScanExportFormat
import com.example.scanner.model.ScanExportOptions
import com.example.scanner.model.ScannedPage
import com.example.scanner.perspective.PerspectiveTransformEngine
import com.example.service.FileNamingEngine
import com.example.service.OcrService
import com.example.watermark.PaperlyWatermarkRenderer
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.roundToInt

class ScanExportEngine(
    private val perspectiveEngine: PerspectiveTransformEngine,
    private val filterEngine: DocumentFilterEngine,
    private val ocrService: OcrService
) {

    fun defaultScanTitle(now: Date = Date()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.US)
        return "Scan ${fmt.format(now)}"
    }

    /**
     * Renders a full-resolution processed bitmap for a single ScannedPage (warped + deskewed + filtered).
     */
    suspend fun renderFullProcessedBitmap(
        page: ScannedPage,
        maxLongSide: Int = 3600
    ): Bitmap {
        val oriented = perspectiveEngine.loadOrientedBitmap(
            file = page.rawFile,
            userRotationDegrees = page.rotationDegrees,
            maxDimension = 4000
        )
        var warped: Bitmap? = null
        var deskewed: Bitmap? = null
        try {
            warped = perspectiveEngine.warpPerspective(
                sourceBitmap = oriented,
                quad = page.quad,
                aspectPreset = page.aspectPreset,
                maxOutputLongSide = maxLongSide
            )
            oriented.recycle()

            val postDeskew = if (page.filterParams.deskew) {
                perspectiveEngine.deskewSmallAngle(warped).also { res ->
                    if (res !== warped) warped?.recycle()
                }
            } else {
                warped
            }
            deskewed = postDeskew

            val filtered = filterEngine.applyFilters(postDeskew, page.filterParams)
            if (filtered !== postDeskew) {
                postDeskew.recycle()
            }
            return filtered
        } catch (t: Throwable) {
            if (!oriented.isRecycled) oriented.recycle()
            warped?.let { if (!it.isRecycled) it.recycle() }
            deskewed?.let { if (!it.isRecycled) it.recycle() }
            throw t
        }
    }

    suspend fun exportPages(
        pages: List<ScannedPage>,
        options: ScanExportOptions,
        exportDir: File,
        onProgress: (stepText: String, fraction: Float) -> Unit
    ): ExportedScanResult = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) throw IllegalStateException("No scanned pages to export.")
        if (!exportDir.exists()) exportDir.mkdirs()

        val safeBase = options.fileName.trim()
            .ifBlank { defaultScanTitle() }
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .removeSuffix(".pdf")
            .removeSuffix(".jpg")
            .removeSuffix(".png")
            .removeSuffix(".txt")
            .removeSuffix(".zip")

        // 1. Render full-res processed bitmaps to temporary JPEGs/PNGs first so PDF target size / OCR passes don't re-warp repeatedly
        val renderedPageFiles = mutableListOf<File>()
        val ocrTexts = mutableListOf<String>()

        try {
            pages.forEachIndexed { idx, page ->
                coroutineContext.ensureActive()
                onProgress("Enhancing page ${idx + 1} of ${pages.size}...", (idx + 0.3f) / (pages.size * 1.4f))
                val fullBmp = renderFullProcessedBitmap(page, maxLongSide = 3200)
                try {
                    if (options.format == ScanExportFormat.TXT || (options.format == ScanExportFormat.PDF && options.searchablePdf)) {
                        onProgress("Running OCR on page ${idx + 1} of ${pages.size}...", (idx + 0.65f) / (pages.size * 1.4f))
                        val ocr = ocrService.recognizeBitmap(fullBmp, options.ocrLanguage)
                        ocrTexts.add(ocr.fullText)
                    }
                    val tmpImg = File(exportDir, "tmp_scan_full_${idx}.png")
                    FileOutputStream(tmpImg).use { fos ->
                        fullBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    }
                    renderedPageFiles.add(tmpImg)
                } finally {
                    if (!fullBmp.isRecycled) fullBmp.recycle()
                }
            }

            when (options.format) {
                ScanExportFormat.TXT -> {
                    val outTxt = File(exportDir, "$safeBase.txt")
                    val combined = buildString {
                        ocrTexts.forEachIndexed { idx, txt ->
                            if (pages.size > 1) appendLine("=== Page ${idx + 1} ===")
                            appendLine(txt.trim())
                            appendLine()
                        }
                    }.trim()
                    outTxt.writeText(combined.ifBlank { "(No text recognized in scanned pages)" })
                    onProgress("Done", 1f)
                    ExportedScanResult(
                        file = outTxt,
                        fileName = "$safeBase.txt",
                        mimeType = "text/plain",
                        format = ScanExportFormat.TXT,
                        ocrTextCombined = combined
                    )
                }

                ScanExportFormat.JPG, ScanExportFormat.PNG -> {
                    val isPng = options.format == ScanExportFormat.PNG
                    val ext = if (isPng) "png" else "jpg"
                    val compressFmt = if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    val mime = if (isPng) "image/png" else "image/jpeg"

                    if (renderedPageFiles.size == 1) {
                        val outImg = File(exportDir, "$safeBase.$ext")
                        val rawBmp = perspectiveEngine.loadOrientedBitmap(renderedPageFiles.first(), 0, 3200)
                        val mutableBmp = if (rawBmp.isMutable) rawBmp else rawBmp.copy(Bitmap.Config.ARGB_8888, true)
                        try {
                            if (mutableBmp !== rawBmp && !rawBmp.isRecycled) rawBmp.recycle()
                            if (options.applyWatermark) {
                                PaperlyWatermarkRenderer.drawOnAndroidCanvas(
                                    canvas = android.graphics.Canvas(mutableBmp),
                                    canvasWidth = mutableBmp.width.toFloat(),
                                    canvasHeight = mutableBmp.height.toFloat()
                                )
                            }
                            FileOutputStream(outImg).use { fos ->
                                mutableBmp.compress(compressFmt, options.quality.coerceIn(30, 100), fos)
                            }
                        } finally {
                            if (!rawBmp.isRecycled) rawBmp.recycle()
                            if (!mutableBmp.isRecycled) mutableBmp.recycle()
                        }
                        onProgress("Done", 1f)
                        ExportedScanResult(
                            file = outImg,
                            fileName = "$safeBase.$ext",
                            mimeType = mime,
                            format = options.format,
                            ocrTextCombined = ocrTexts.joinToString("\n\n")
                        )
                    } else {
                        val outZip = File(exportDir, "$safeBase.zip")
                        ZipOutputStream(FileOutputStream(outZip)).use { zos ->
                            renderedPageFiles.forEachIndexed { idx, imgFile ->
                                coroutineContext.ensureActive()
                                onProgress("Packaging page ${idx + 1}...", 0.85f)
                                val rawBmp = perspectiveEngine.loadOrientedBitmap(imgFile, 0, 3200)
                                val mutableBmp = if (rawBmp.isMutable) rawBmp else rawBmp.copy(Bitmap.Config.ARGB_8888, true)
                                try {
                                    if (mutableBmp !== rawBmp && !rawBmp.isRecycled) rawBmp.recycle()
                                    if (options.applyWatermark) {
                                        PaperlyWatermarkRenderer.drawOnAndroidCanvas(
                                            canvas = android.graphics.Canvas(mutableBmp),
                                            canvasWidth = mutableBmp.width.toFloat(),
                                            canvasHeight = mutableBmp.height.toFloat()
                                        )
                                    }
                                    zos.putNextEntry(ZipEntry(FileNamingEngine.childEntryName(safeBase, idx + 1, ext)))
                                    mutableBmp.compress(compressFmt, options.quality.coerceIn(30, 100), zos)
                                    zos.closeEntry()
                                } finally {
                                    if (!rawBmp.isRecycled) rawBmp.recycle()
                                    if (!mutableBmp.isRecycled) mutableBmp.recycle()
                                }
                            }
                        }
                        onProgress("Done", 1f)
                        ExportedScanResult(
                            file = outZip,
                            fileName = "$safeBase.zip",
                            mimeType = "application/zip",
                            format = options.format,
                            ocrTextCombined = ocrTexts.joinToString("\n\n")
                        )
                    }
                }

                ScanExportFormat.PDF -> {
                    val outPdf = File(exportDir, "$safeBase.pdf")
                    if (options.targetSizeKb > 0) {
                        val targetBytes = options.targetSizeKb.toLong() * 1024L
                        var quality = options.quality.coerceIn(35, 92)
                        var maxSide = 2800
                        for (pass in 0 until 4) {
                            coroutineContext.ensureActive()
                            onProgress("Building PDF (size pass ${pass + 1})...", 0.82f + pass * 0.04f)
                            buildPdfFromPageFiles(
                                renderedPageFiles = renderedPageFiles,
                                outPdf = outPdf,
                                options = options.copy(quality = quality),
                                maxEmbedLongSide = maxSide
                            )
                            if (outPdf.length() <= targetBytes) break
                            quality = (quality - 18).coerceAtLeast(28)
                            maxSide = (maxSide * 0.78f).roundToInt().coerceAtLeast(1100)
                        }
                    } else {
                        onProgress("Building PDF...", 0.9f)
                        buildPdfFromPageFiles(
                            renderedPageFiles = renderedPageFiles,
                            outPdf = outPdf,
                            options = options,
                            maxEmbedLongSide = 2800
                        )
                    }
                    onProgress("Done", 1f)
                    ExportedScanResult(
                        file = outPdf,
                        fileName = "$safeBase.pdf",
                        mimeType = "application/pdf",
                        format = ScanExportFormat.PDF,
                        ocrTextCombined = ocrTexts.joinToString("\n\n")
                    )
                }
            }
        } finally {
            renderedPageFiles.forEach { it.delete() }
        }
    }

    private suspend fun buildPdfFromPageFiles(
        renderedPageFiles: List<File>,
        outPdf: File,
        options: ScanExportOptions,
        maxEmbedLongSide: Int
    ) = withContext(Dispatchers.IO) {
        PDDocument().use { doc ->
            renderedPageFiles.forEachIndexed { idx, imgFile ->
                coroutineContext.ensureActive()
                val bmp = perspectiveEngine.loadOrientedBitmap(imgFile, 0, maxEmbedLongSide)
                try {
                    val rect = when (options.pageSize) {
                        PdfPageSize.FIT_IMAGE -> PDRectangle(bmp.width.toFloat(), bmp.height.toFloat())
                        else -> {
                            // Auto-orient A4/Letter to match page landscape/portrait naturally
                            if (bmp.width > bmp.height) {
                                PDRectangle(options.pageSize.heightPt, options.pageSize.widthPt)
                            } else {
                                PDRectangle(options.pageSize.widthPt, options.pageSize.heightPt)
                            }
                        }
                    }
                    val page = PDPage(rect)
                    doc.addPage(page)

                    val margin = if (options.pageSize == PdfPageSize.FIT_IMAGE) 0f else options.marginPt
                    val availW = (rect.width - margin * 2).coerceAtLeast(20f)
                    val availH = (rect.height - margin * 2).coerceAtLeast(20f)
                    val scale = min(availW / bmp.width, availH / bmp.height)
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val drawX = (rect.width - drawW) / 2f
                    val drawY = (rect.height - drawH) / 2f

                    val pdImage = if (options.quality >= 98) {
                        LosslessFactory.createFromImage(doc, bmp)
                    } else {
                        val jpegBytes = ByteArrayOutputStream().use { bos ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, options.quality.coerceIn(25, 98), bos)
                            bos.toByteArray()
                        }
                        JPEGFactory.createFromByteArray(doc, jpegBytes)
                    }

                    val ocr = if (options.searchablePdf) {
                        runCatching { ocrService.recognizeBitmap(bmp, options.ocrLanguage) }.getOrNull()
                    } else null

                    PDPageContentStream(doc, page).use { cs ->
                        cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                        if (ocr != null && ocr.lineBoxes.isNotEmpty()) {
                            cs.setRenderingMode(RenderingMode.NEITHER)
                            for (line in ocr.lineBoxes) {
                                val normX = line.left.toFloat() / bmp.width.coerceAtLeast(1)
                                val normBottom = line.bottom.toFloat() / bmp.height.coerceAtLeast(1)
                                val boxH = ((line.bottom - line.top).toFloat() / bmp.height.coerceAtLeast(1)) * drawH
                                val fontPt = boxH.coerceIn(6f, 36f)
                                val pdfX = drawX + normX * drawW
                                val pdfY = drawY + drawH - normBottom * drawH
                                val cleanText = sanitizePdfText(line.text)
                                if (cleanText.isNotBlank()) {
                                    cs.beginText()
                                    cs.setFont(PDType1Font.HELVETICA, fontPt)
                                    cs.newLineAtOffset(pdfX, pdfY)
                                    cs.showText(cleanText)
                                    cs.endText()
                                }
                            }
                        }
                    }
                    if (options.applyWatermark) {
                        PaperlyWatermarkRenderer.drawOnPdfPage(doc, page)
                    }
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
            doc.save(outPdf)
        }
    }

    private fun sanitizePdfText(text: String): String {
        return text.map { ch ->
            if (ch.code in 32..126) ch else ' '
        }.joinToString("")
    }
}
