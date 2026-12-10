package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.model.DocType
import com.example.model.DocumentPageCountState
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

/**
 * Lightweight background helper to compute page/slide counts for Home document cards
 * (handling encrypted PDFs as Locked) and generate page-1 thumbnails for Save File previews.
 */
object DocumentPageCountService {

    suspend fun resolvePageCount(
        context: Context,
        docType: DocType,
        filePath: String?,
        uriString: String?
    ): DocumentPageCountState = withContext(Dispatchers.IO) {
        when (docType) {
            DocType.PDF -> countPdfPages(context, filePath, uriString)
            DocType.PPTX -> countPptxSlides(filePath)
            DocType.IMAGE -> DocumentPageCountState(pageCount = 1, isLocked = false)
            DocType.TXT, DocType.MD, DocType.JSON, DocType.HTML -> countTextPages(filePath)
            else -> DocumentPageCountState()
        }
    }

    private fun countPdfPages(
        context: Context,
        filePath: String?,
        uriString: String?
    ): DocumentPageCountState {
        // 1. Try fast native PdfRenderer on local File first
        if (!filePath.isNullOrBlank()) {
            val f = File(filePath)
            if (f.exists() && f.length() > 0L) {
                var pfd: ParcelFileDescriptor? = null
                var renderer: PdfRenderer? = null
                try {
                    pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                    renderer = PdfRenderer(pfd)
                    val isEnc = PdfSecurityEngine.inferCipherFromRawPdf(f) != PdfEncryptionCipher.NONE
                    return DocumentPageCountState(pageCount = renderer.pageCount, isLocked = false, isEncrypted = isEnc)
                } catch (_: SecurityException) {
                    return DocumentPageCountState(pageCount = null, isLocked = true, isEncrypted = true)
                } catch (_: Exception) {
                    // Fallback to PDFBox below for non-standard PDFs / encryption check
                    return runCatching {
                        PDDocument.load(f).use { doc ->
                            DocumentPageCountState(pageCount = doc.numberOfPages, isLocked = false, isEncrypted = doc.isEncrypted)
                        }
                    }.getOrElse { err ->
                        if (err is InvalidPasswordException || err.message?.contains("password", ignoreCase = true) == true) {
                            DocumentPageCountState(pageCount = null, isLocked = true, isEncrypted = true)
                        } else {
                            DocumentPageCountState()
                        }
                    }
                } finally {
                    runCatching { renderer?.close() }
                    runCatching { pfd?.close() }
                }
            }
        }

        // 2. Try Content URI
        if (!uriString.isNullOrBlank()) {
            val uri = Uri.parse(uriString)
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return DocumentPageCountState()
                renderer = PdfRenderer(pfd)
                return DocumentPageCountState(pageCount = renderer.pageCount, isLocked = false, isEncrypted = false)
            } catch (_: SecurityException) {
                return DocumentPageCountState(pageCount = null, isLocked = true, isEncrypted = true)
            } catch (_: Exception) {
                return runCatching {
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        PDDocument.load(inp).use { doc ->
                            DocumentPageCountState(pageCount = doc.numberOfPages, isLocked = false, isEncrypted = doc.isEncrypted)
                        }
                    } ?: DocumentPageCountState()
                }.getOrElse { err ->
                    if (err is InvalidPasswordException || err.message?.contains("password", ignoreCase = true) == true) {
                        DocumentPageCountState(pageCount = null, isLocked = true, isEncrypted = true)
                    } else {
                        DocumentPageCountState()
                    }
                }
            } finally {
                runCatching { renderer?.close() }
                runCatching { pfd?.close() }
            }
        }
        return DocumentPageCountState()
    }

    private fun countPptxSlides(filePath: String?): DocumentPageCountState {
        if (filePath.isNullOrBlank()) return DocumentPageCountState()
        val f = File(filePath)
        if (!f.exists() || !f.extension.equals("pptx", ignoreCase = true)) return DocumentPageCountState()
        return runCatching {
            ZipFile(f).use { zip ->
                val count = zip.entries().asSequence().count { entry ->
                    entry.name.startsWith("ppt/slides/slide") && entry.name.endsWith(".xml")
                }
                if (count > 0) DocumentPageCountState(pageCount = count) else DocumentPageCountState()
            }
        }.getOrDefault(DocumentPageCountState())
    }

    private fun countTextPages(filePath: String?): DocumentPageCountState {
        if (filePath.isNullOrBlank()) return DocumentPageCountState()
        val f = File(filePath)
        if (!f.exists() || f.length() > 1_000_000L) return DocumentPageCountState()
        return runCatching {
            val lines = f.readLines().size
            val pages = ((lines.coerceAtLeast(1) - 1) / 42) + 1
            DocumentPageCountState(pageCount = pages)
        }.getOrDefault(DocumentPageCountState())
    }

    suspend fun renderFirstPageThumbnail(file: File, maxWidthPx: Int = 260): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        val ext = file.extension.lowercase()
        when (ext) {
            "pdf" -> {
                var pfd: ParcelFileDescriptor? = null
                var renderer: PdfRenderer? = null
                var page: PdfRenderer.Page? = null
                runCatching {
                    pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    renderer = PdfRenderer(pfd!!)
                    if (renderer!!.pageCount <= 0) return@runCatching null
                    page = renderer!!.openPage(0)
                    val ratio = page!!.height.toFloat() / page!!.width.coerceAtLeast(1).toFloat()
                    val targetW = maxWidthPx.coerceAtLeast(80)
                    val targetH = (targetW * ratio).toInt().coerceAtLeast(80)
                    Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).apply {
                        eraseColor(android.graphics.Color.WHITE)
                        page!!.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }.also {
                    runCatching { page?.close() }
                    runCatching { renderer?.close() }
                    runCatching { pfd?.close() }
                }.getOrNull()
            }
            "jpg", "jpeg", "png", "webp", "bmp" -> {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    val sample = maxOf(1, maxOf(opts.outWidth, opts.outHeight) / maxWidthPx)
                    val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeFile(file.absolutePath, decOpts)
                }.getOrNull()
            }
            else -> null
        }
    }
}
