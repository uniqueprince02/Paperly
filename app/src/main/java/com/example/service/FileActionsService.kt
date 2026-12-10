package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.model.DocType
import com.example.model.PdfPageSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class FileOptionAction {
    EDIT,
    ANNOTATE,
    MANAGE_PAGES,
    UNLOCK_PDF,
    PROTECT_PDF,
    PDF_TO_WORD,
    CONVERT_TO_PDF,
    OPEN_SLIDES,
    COMPRESS,
    ADD_TO_PAGE_COMPOSER,
    TOGGLE_STAR,
    CAST,
    OPEN_WITH_OTHER_APP,
    SHARE,
    RENAME,
    PRINT,
    ADD_TO_HOME_SCREEN,
    INFO,
    DELETE,
    OPEN_PAPERLY_HOME
}

data class FileOptionRowSpec(
    val action: FileOptionAction,
    val label: String,
    val enabled: Boolean = true,
    val disabledReason: String? = null,
    val isDestructive: Boolean = false
)

data class FileOptionsMenuSpec(
    val group1: List<FileOptionRowSpec>,
    val group2: List<FileOptionRowSpec>
)

/**
 * Pure-Kotlin config builder mapping each DocType to its exact two-group File Options menu.
 * Shared across Home file rows/cards, Recents, and workspace overflow menus.
 */
object FileOptionsConfig {

    fun buildMenuSpec(
        docType: DocType,
        isStarred: Boolean,
        canStar: Boolean,
        canDelete: Boolean,
        canRename: Boolean = true,
        supportsPrint: Boolean = true,
        supportsPinShortcut: Boolean = true,
        showOpenPaperlyHome: Boolean = false,
        isPasswordProtected: Boolean = false,
        hasRestrictions: Boolean = false,
        includeSecurityActions: Boolean = false
    ): FileOptionsMenuSpec {
        val group1 = mutableListOf<FileOptionRowSpec>()

        if (showOpenPaperlyHome) {
            group1 += FileOptionRowSpec(
                action = FileOptionAction.OPEN_PAPERLY_HOME,
                label = "Open Paperly Home"
            )
        }

        when (docType) {
            DocType.PDF -> {
                if (isPasswordProtected || hasRestrictions) {
                    group1 += FileOptionRowSpec(
                        action = FileOptionAction.UNLOCK_PDF,
                        label = if (isPasswordProtected) "Unlock PDF" else "Remove restrictions"
                    )
                }
                group1 += FileOptionRowSpec(FileOptionAction.EDIT, "Edit")
                group1 += FileOptionRowSpec(FileOptionAction.ANNOTATE, "Annotate")
                group1 += FileOptionRowSpec(FileOptionAction.MANAGE_PAGES, "Manage pages")
                group1 += FileOptionRowSpec(FileOptionAction.PDF_TO_WORD, "PDF to Word")
                group1 += FileOptionRowSpec(FileOptionAction.COMPRESS, "Compress")
                group1 += FileOptionRowSpec(FileOptionAction.ADD_TO_PAGE_COMPOSER, "Add to Page Composer")
                if (includeSecurityActions && !isPasswordProtected && !hasRestrictions) {
                    group1 += FileOptionRowSpec(FileOptionAction.PROTECT_PDF, "Protect PDF")
                }
            }
            DocType.DOCX -> {
                group1 += FileOptionRowSpec(FileOptionAction.EDIT, "Edit")
                group1 += FileOptionRowSpec(FileOptionAction.CONVERT_TO_PDF, "Word to PDF")
            }
            DocType.XLSX, DocType.CSV -> {
                group1 += FileOptionRowSpec(FileOptionAction.EDIT, "Edit")
                group1 += FileOptionRowSpec(FileOptionAction.CONVERT_TO_PDF, "Convert to PDF")
            }
            DocType.IMAGE -> {
                group1 += FileOptionRowSpec(FileOptionAction.EDIT, "Edit")
                group1 += FileOptionRowSpec(FileOptionAction.COMPRESS, "Compress")
                group1 += FileOptionRowSpec(FileOptionAction.CONVERT_TO_PDF, "Image to PDF")
                group1 += FileOptionRowSpec(FileOptionAction.ADD_TO_PAGE_COMPOSER, "Add to Page Composer")
            }
            DocType.TXT, DocType.MD, DocType.JSON, DocType.HTML -> {
                group1 += FileOptionRowSpec(FileOptionAction.EDIT, "Edit")
                group1 += FileOptionRowSpec(FileOptionAction.CONVERT_TO_PDF, "Convert to PDF")
            }
            DocType.PPTX -> {
                group1 += FileOptionRowSpec(FileOptionAction.EDIT, "Edit Slides")
                group1 += FileOptionRowSpec(FileOptionAction.OPEN_SLIDES, "Open Slides")
                group1 += FileOptionRowSpec(FileOptionAction.CONVERT_TO_PDF, "Convert to PDF")
            }
            DocType.UNSUPPORTED -> Unit
        }

        if (canStar) {
            group1 += FileOptionRowSpec(
                action = FileOptionAction.TOGGLE_STAR,
                label = if (isStarred) "Unstar" else "Star"
            )
        }

        val group2 = listOf(
            FileOptionRowSpec(
                action = FileOptionAction.CAST,
                label = "Cast to screen",
                enabled = docType != DocType.UNSUPPORTED,
                disabledReason = if (docType == DocType.UNSUPPORTED) "Unsupported file format" else null
            ),
            FileOptionRowSpec(
                action = FileOptionAction.OPEN_WITH_OTHER_APP,
                label = "Open with other app",
                enabled = docType != DocType.UNSUPPORTED,
                disabledReason = if (docType == DocType.UNSUPPORTED) "Unsupported file format" else null
            ),
            FileOptionRowSpec(FileOptionAction.SHARE, "Share"),
            FileOptionRowSpec(
                action = FileOptionAction.RENAME,
                label = "Rename",
                enabled = canRename,
                disabledReason = if (!canRename) "Open this file from storage to rename it" else null
            ),
            FileOptionRowSpec(
                action = FileOptionAction.PRINT,
                label = "Print",
                enabled = supportsPrint && docType != DocType.UNSUPPORTED,
                disabledReason = if (!supportsPrint) "Printing is not supported on this device" else null
            ),
            FileOptionRowSpec(
                action = FileOptionAction.ADD_TO_HOME_SCREEN,
                label = "Add to home screen",
                enabled = supportsPinShortcut,
                disabledReason = if (!supportsPinShortcut) "Not supported on this device" else null
            ),
            FileOptionRowSpec(FileOptionAction.INFO, "Info"),
            FileOptionRowSpec(
                action = FileOptionAction.DELETE,
                label = "Delete",
                enabled = canDelete,
                disabledReason = if (!canDelete) "Only local device files can be deleted here" else null,
                isDestructive = true
            )
        )

        return FileOptionsMenuSpec(group1 = group1, group2 = group2)
    }

    fun deleteConfirmationCopy(fileNames: List<String>): Pair<String, String> {
        val title = if (fileNames.size == 1) {
            "Delete ${fileNames.first()}?"
        } else {
            "Delete ${fileNames.size} files?"
        }
        val body = if (fileNames.size == 1) {
            "Delete ${fileNames.first()}? This cannot be undone."
        } else {
            val preview = fileNames.take(3).joinToString(", ")
            val more = if (fileNames.size > 3) " and ${fileNames.size - 3} more" else ""
            "Delete $preview$more? This cannot be undone."
        }
        return title to body
    }
}

data class FileDetailsInfo(
    val name: String,
    val docType: DocType,
    val fullPath: String,
    val sizeHuman: String,
    val exactBytes: Long,
    val createdFormatted: String,
    val modifiedFormatted: String,
    val pageCount: Int? = null,
    val isPasswordProtected: Boolean = false,
    val encryptionSummary: String = "No",
    val openPasswordRequired: Boolean = false,
    val canPrint: Boolean = true,
    val canCopy: Boolean = true,
    val canEdit: Boolean = true,
    val canAnnotate: Boolean = true,
    val imageWidthPx: Int? = null,
    val imageHeightPx: Int? = null,
    val imageDpi: String? = null
)

sealed interface PinShortcutResult {
    data object Requested : PinShortcutResult
    data class UnsupportedOrFailed(val message: String) : PinShortcutResult
}

object FileActionsService {

    const val EXTRA_PINNED_DOC_PATH = "com.example.paperly.PINNED_DOC_PATH"
    const val EXTRA_PINNED_DOC_URI = "com.example.paperly.PINNED_DOC_URI"
    const val EXTRA_PINNED_DOC_NAME = "com.example.paperly.PINNED_DOC_NAME"

    suspend fun inspectFileDetails(
        context: Context,
        displayName: String,
        docType: DocType,
        filePath: String?,
        uriString: String?,
        sizeBytesHint: Long,
        modifiedMsHint: Long
    ): FileDetailsInfo = withContext(Dispatchers.IO) {
        val localFile = filePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.isFile }
        val exactBytes = when {
            localFile != null -> localFile.length()
            sizeBytesHint > 0L -> sizeBytesHint
            else -> 0L
        }
        val modifiedMs = when {
            localFile != null && localFile.lastModified() > 0L -> localFile.lastModified()
            modifiedMsHint > 0L -> modifiedMsHint
            else -> System.currentTimeMillis()
        }
        val createdMs = runCatching {
            if (localFile != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = Files.readAttributes(localFile.toPath(), BasicFileAttributes::class.java)
                attrs.creationTime().toMillis().takeIf { it > 0L }
            } else null
        }.getOrNull() ?: modifiedMs

        val df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
        val createdStr = df.format(Date(createdMs))
        val modifiedStr = df.format(Date(modifiedMs))

        val pageState = DocumentPageCountService.resolvePageCount(
            context = context,
            docType = docType,
            filePath = localFile?.absolutePath ?: filePath,
            uriString = uriString
        )

        var imgW: Int? = null
        var imgH: Int? = null
        var imgDpi: String? = null

        if (docType == DocType.IMAGE) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (localFile != null) {
                BitmapFactory.decodeFile(localFile.absolutePath, opts)
                runCatching {
                    val exif = ExifInterface(localFile.absolutePath)
                    val xRes = exif.getAttribute("XResolution")
                    val yRes = exif.getAttribute("YResolution")
                    val unit = exif.getAttributeInt(ExifInterface.TAG_RESOLUTION_UNIT, 2)
                    val dpiVal = parseRational(xRes) ?: parseRational(yRes)
                    if (dpiVal != null && dpiVal > 0f) {
                        val unitLabel = if (unit == 3) "dpcm" else "DPI"
                        imgDpi = "${dpiVal.roundToInt()} $unitLabel"
                    }
                }
            } else if (!uriString.isNullOrBlank()) {
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(uriString))?.use { inp ->
                        BitmapFactory.decodeStream(inp, null, opts)
                    }
                }
            }
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                imgW = opts.outWidth
                imgH = opts.outHeight
            }
        }

        val pdfSecurity: PdfSecurityInspection? = if (docType == DocType.PDF) {
            val targetForInspect = localFile ?: if (!uriString.isNullOrBlank()) {
                runCatching {
                    val temp = File.createTempFile("paperly_info_", ".pdf", context.cacheDir)
                    context.contentResolver.openInputStream(Uri.parse(uriString))?.use { inp ->
                        FileOutputStream(temp).use { out -> inp.copyTo(out) }
                    }
                    temp
                }.getOrNull()
            } else null
            if (targetForInspect != null && targetForInspect.exists()) {
                val res = PdfSecurityEngine.inspectPdf(targetForInspect)
                if (localFile == null) runCatching { targetForInspect.delete() }
                res
            } else null
        } else null

        val resolvedPath = localFile?.absolutePath
            ?: filePath?.takeIf { it.isNotBlank() }
            ?: uriString?.takeIf { it.isNotBlank() }
            ?: displayName

        FileDetailsInfo(
            name = displayName,
            docType = docType,
            fullPath = resolvedPath,
            sizeHuman = FileHelperService.formatBytes(exactBytes),
            exactBytes = exactBytes,
            createdFormatted = createdStr,
            modifiedFormatted = modifiedStr,
            pageCount = pageState.pageCount,
            isPasswordProtected = (pdfSecurity?.isEncrypted ?: pageState.isLocked) || pageState.isLocked,
            encryptionSummary = pdfSecurity?.encryptedSummaryLabel ?: if (pageState.isLocked) "Yes" else "No",
            openPasswordRequired = pdfSecurity?.requiresOpenPassword ?: pageState.isLocked,
            canPrint = pdfSecurity?.canPrint ?: !pageState.isLocked,
            canCopy = pdfSecurity?.canCopy ?: !pageState.isLocked,
            canEdit = pdfSecurity?.canEdit ?: !pageState.isLocked,
            canAnnotate = pdfSecurity?.canAnnotate ?: !pageState.isLocked,
            imageWidthPx = imgW,
            imageHeightPx = imgH,
            imageDpi = imgDpi
        )
    }

    private fun parseRational(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split("/")
        return if (parts.size == 2) {
            val num = parts[0].trim().toFloatOrNull() ?: return null
            val den = parts[1].trim().toFloatOrNull() ?: return null
            if (den == 0f) null else num / den
        } else {
            raw.trim().toFloatOrNull()
        }
    }

    fun isPrintSupported(context: Context): Boolean {
        return context.getSystemService(Context.PRINT_SERVICE) is PrintManager
    }

    suspend fun printDocument(
        context: Context,
        sourceFile: File,
        displayName: String,
        docType: DocType,
        pdfService: PdfService,
        docxService: DocxService,
        spreadsheetService: SpreadsheetService,
        pptxService: PptxService,
        mediaDir: File? = null
    ): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("Printing is not supported on this device.")

        val printablePdf: File = withContext(Dispatchers.IO) {
            when (docType) {
                DocType.PDF -> sourceFile
                DocType.DOCX -> {
                    val out = File.createTempFile("paperly_print_docx_", ".pdf", context.cacheDir)
                    val blocks = docxService.readDocx(sourceFile, mediaDir = mediaDir)
                    docxService.exportToPdf(blocks, out)
                    out
                }
                DocType.XLSX -> {
                    val out = File.createTempFile("paperly_print_xlsx_", ".pdf", context.cacheDir)
                    val wb = spreadsheetService.readXlsx(sourceFile)
                    spreadsheetService.exportToPdf(wb, out)
                    out
                }
                DocType.CSV -> {
                    val out = File.createTempFile("paperly_print_csv_", ".pdf", context.cacheDir)
                    val wb = spreadsheetService.readCsv(sourceFile)
                    spreadsheetService.exportToPdf(wb, out)
                    out
                }
                DocType.PPTX -> {
                    val out = File.createTempFile("paperly_print_pptx_", ".pdf", context.cacheDir)
                    val slides = pptxService.readPptx(sourceFile)
                    pptxService.exportToPdf(slides, out)
                    out
                }
                DocType.IMAGE -> {
                    val out = File.createTempFile("paperly_print_img_", ".pdf", context.cacheDir)
                    pdfService.imagesToPdf(listOf(sourceFile), out, PdfPageSize.A4)
                    out
                }
                DocType.TXT, DocType.MD, DocType.JSON, DocType.HTML -> {
                    val out = File.createTempFile("paperly_print_txt_", ".pdf", context.cacheDir)
                    val txt = sourceFile.readText()
                    pdfService.textToPdf(txt, displayName, out)
                    out
                }
                DocType.UNSUPPORTED -> error("Cannot print unsupported file type.")
            }
        }

        val deleteTempAfter = printablePdf.absolutePath != sourceFile.absolutePath
        val adapter = PaperlyPdfPrintAdapter(
            pdfFile = printablePdf,
            jobName = displayName,
            deleteFileOnFinish = deleteTempAfter
        )
        printManager.print(displayName, adapter, PrintAttributes.Builder().build())
    }

    fun isPinShortcutSupported(context: Context): Boolean {
        return ShortcutManagerCompat.isRequestPinShortcutSupported(context)
    }

    fun pinToHomeScreen(
        context: Context,
        displayName: String,
        docType: DocType,
        filePath: String?,
        uriString: String?
    ): PinShortcutResult {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return PinShortcutResult.UnsupportedOrFailed("Not supported on this device")
        }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (!filePath.isNullOrBlank()) {
                data = Uri.fromFile(File(filePath))
                putExtra(EXTRA_PINNED_DOC_PATH, filePath)
            } else if (!uriString.isNullOrBlank()) {
                data = Uri.parse(uriString)
                putExtra(EXTRA_PINNED_DOC_URI, uriString)
            }
            putExtra(EXTRA_PINNED_DOC_NAME, displayName)
        }
        val shortcutId = "paperly_doc_${(filePath ?: uriString ?: displayName).hashCode()}"
        val shortLabel = displayName.substringBeforeLast('.').ifBlank { displayName }.take(24)
        val longLabel = displayName.take(48)

        val shortcut = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(shortLabel)
            .setLongLabel(longLabel)
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(launchIntent)
            .build()

        val requested = runCatching {
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        }.getOrDefault(false)

        return if (requested) {
            PinShortcutResult.Requested
        } else {
            PinShortcutResult.UnsupportedOrFailed("Not supported on this device")
        }
    }
}

private class PaperlyPdfPrintAdapter(
    private val pdfFile: File,
    private val jobName: String,
    private val deleteFileOnFinish: Boolean
) : PrintDocumentAdapter() {

    private var scope: CoroutineScope? = null
    private var totalPages: Int = 0

    override fun onStart() {
        super.onStart()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        scope?.launch {
            runCatching {
                ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        renderer.pageCount
                    }
                }
            }.onSuccess { count ->
                totalPages = count
                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(count)
                    .build()
                withContext(Dispatchers.Main) {
                    callback.onLayoutFinished(info, newAttributes != oldAttributes)
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    callback.onLayoutFailed(err.message ?: "Unable to read PDF for printing")
                }
            }
        }
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        if (destination == null) {
            callback.onWriteFailed("Missing print destination")
            return
        }
        if (cancellationSignal?.isCanceled == true) {
            callback.onWriteCancelled()
            return
        }
        scope?.launch {
            runCatching {
                val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                pfd.use {
                    PdfRenderer(it).use { renderer ->
                        val doc = PdfDocument()
                        val selectedIndices = resolveSelectedIndices(pages, renderer.pageCount)
                        val writtenRanges = mutableListOf<PageRange>()
                        selectedIndices.forEachIndexed { outIdx, pageIdx ->
                            if (cancellationSignal?.isCanceled == true) return@forEachIndexed
                            renderer.openPage(pageIdx).use { page ->
                                val wPt = page.width.coerceAtLeast(72)
                                val hPt = page.height.coerceAtLeast(72)
                                val scale = 2.0f // 144+ DPI crisp raster for print output
                                val bmp = Bitmap.createBitmap(
                                    (wPt * scale).roundToInt(),
                                    (hPt * scale).roundToInt(),
                                    Bitmap.Config.ARGB_8888
                                )
                                try {
                                    bmp.eraseColor(android.graphics.Color.WHITE)
                                    val m = Matrix().apply { setScale(scale, scale) }
                                    page.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                    val pageInfo = PdfDocument.PageInfo.Builder(wPt, hPt, outIdx + 1).create()
                                    val pdfPage = doc.startPage(pageInfo)
                                    val canvas: Canvas = pdfPage.canvas
                                    canvas.drawBitmap(bmp, null, Rect(0, 0, wPt, hPt), Paint(Paint.FILTER_BITMAP_FLAG))
                                    doc.finishPage(pdfPage)
                                } finally {
                                    bmp.recycle()
                                }
                            }
                        }
                        if (cancellationSignal?.isCanceled == true) {
                            doc.close()
                            withContext(Dispatchers.Main) { callback.onWriteCancelled() }
                            return@launch
                        }
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            doc.writeTo(out)
                        }
                        doc.close()
                        if (selectedIndices.isNotEmpty()) {
                            writtenRanges.add(PageRange(0, selectedIndices.size - 1))
                        }
                        withContext(Dispatchers.Main) {
                            callback.onWriteFinished(writtenRanges.toTypedArray().ifEmpty { arrayOf(PageRange.ALL_PAGES) })
                        }
                    }
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    callback.onWriteFailed(err.message ?: "Print write error")
                }
            }
        }
    }

    private fun resolveSelectedIndices(ranges: Array<out PageRange>?, count: Int): List<Int> {
        if (ranges.isNullOrEmpty()) return (0 until count).toList()
        val result = linkedSetOf<Int>()
        for (r in ranges) {
            if (r == PageRange.ALL_PAGES) return (0 until count).toList()
            val start = r.start.coerceIn(0, (count - 1).coerceAtLeast(0))
            val end = r.end.coerceIn(start, (count - 1).coerceAtLeast(0))
            for (i in start..end) result.add(i)
        }
        return result.toList()
    }

    override fun onFinish() {
        super.onFinish()
        scope?.cancel()
        scope = null
        if (deleteFileOnFinish) {
            runCatching { pdfFile.delete() }
        }
    }
}
