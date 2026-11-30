package com.example.service

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.model.DocType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

data class InspectedFile(
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val docType: DocType,
    val unsupportedReason: String? = null
)

class FileHelperService(private val context: Context) {

    fun workspaceDir(): File {
        val dir = File(context.cacheDir, "workspace")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun exportsDir(): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createTempFile(prefix: String, ext: String): File {
        val cleanExt = ext.trimStart('.')
        return File(exportsDir(), "${prefix}_${UUID.randomUUID().toString().take(8)}.$cleanExt")
    }

    fun inspectUri(uri: Uri): InspectedFile {
        var displayName = "document"
        var sizeBytes = 0L
        val mimeType = context.contentResolver.getType(uri).orEmpty()

        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        displayName = cursor.getString(nameIdx) ?: displayName
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        val (docType, reason) = classifyFile(ext, mimeType)
        return InspectedFile(
            name = displayName,
            sizeBytes = sizeBytes,
            mimeType = mimeType,
            docType = docType,
            unsupportedReason = reason
        )
    }

    fun classifyFile(ext: String, mimeType: String): Pair<DocType, String?> {
        return when {
            ext == "doc" || mimeType == "application/msword" -> DocType.UNSUPPORTED to
                "Legacy binary .doc files are not supported on-device. Please convert or save the file as .docx or .pdf first."
            ext == "xls" || mimeType == "application/vnd.ms-excel" -> DocType.UNSUPPORTED to
                "Legacy binary .xls files are not supported. Please save as .xlsx or .csv first."
            ext == "ppt" || mimeType == "application/vnd.ms-powerpoint" -> DocType.UNSUPPORTED to
                "Legacy binary .ppt files are not supported. Please save as .pptx or .pdf first."
            ext == "pdf" || mimeType == "application/pdf" -> DocType.PDF to null
            ext == "docx" || mimeType.contains("wordprocessingml") -> DocType.DOCX to null
            ext == "xlsx" || mimeType.contains("spreadsheetml") -> DocType.XLSX to null
            ext == "csv" || mimeType == "text/csv" || mimeType == "text/comma-separated-values" -> DocType.CSV to null
            ext == "pptx" || mimeType.contains("presentationml") -> DocType.PPTX to null
            ext == "md" || ext == "markdown" || mimeType == "text/markdown" -> DocType.MD to null
            ext == "json" || mimeType == "application/json" -> DocType.JSON to null
            ext == "html" || ext == "htm" || mimeType == "text/html" -> DocType.HTML to null
            ext == "txt" || ext == "log" || ext == "xml" || ext == "kt" || mimeType.startsWith("text/") -> DocType.TXT to null
            ext in listOf("jpg", "jpeg", "png", "webp", "bmp") || mimeType.startsWith("image/") -> DocType.IMAGE to null
            else -> DocType.UNSUPPORTED to "Unsupported format (${if (ext.isNotBlank()) ".$ext" else mimeType.ifBlank { "unknown" }}). Supported: PDF, DOCX, XLSX, CSV, PPTX, TXT, MD, JSON, HTML, JPG, PNG, WebP."
        }
    }

    suspend fun copyUriToTempFile(uri: Uri, preferredName: String): File = withContext(Dispatchers.IO) {
        val safeName = preferredName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dest = File(workspaceDir(), "${UUID.randomUUID().toString().take(8)}_$safeName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output, bufferSize = 32 * 1024)
            }
        } ?: throw IllegalStateException("Unable to read selected file.")
        if (dest.length() == 0L) {
            throw IllegalStateException("The selected file appears to be empty.")
        }
        dest
    }

    suspend fun copyLocalFileToTempFile(source: File, preferredName: String): File = withContext(Dispatchers.IO) {
        val safeName = preferredName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dest = File(workspaceDir(), "${UUID.randomUUID().toString().take(8)}_$safeName")
        source.copyTo(dest, overwrite = true)
        if (dest.length() == 0L) {
            throw IllegalStateException("The selected file appears to be empty.")
        }
        dest
    }

    suspend fun writeFileToUri(source: File, targetUri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(targetUri)?.use { output ->
            source.inputStream().use { input ->
                input.copyTo(output, bufferSize = 32 * 1024)
            }
        } ?: throw IllegalStateException("Unable to write to chosen destination.")
    }

    fun shareFile(file: File, mimeType: String, title: String = "Share via Paperly") {
        val exportCopy = if (file.parentFile == exportsDir()) {
            file
        } else {
            File(exportsDir(), file.name).also { file.copyTo(it, overwrite = true) }
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            exportCopy
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    suspend fun shareFiles(files: List<File>, title: String = "Share via Paperly") {
        val validFiles = files.filter { it.exists() && it.isFile }
        if (validFiles.isEmpty()) throw IllegalStateException("No readable files selected.")
        if (validFiles.size == 1) {
            val single = validFiles.first()
            val mime = mimeForExtension(single.extension)
            withContext(Dispatchers.IO) {
                if (single.parentFile != exportsDir()) {
                    single.copyTo(File(exportsDir(), single.name), overwrite = true)
                }
            }
            shareFile(single, mime, title)
            return
        }

        val uris = withContext(Dispatchers.IO) {
            validFiles.mapIndexed { idx, file ->
                val target = if (file.parentFile == exportsDir()) {
                    file
                } else {
                    val safeName = file.name.ifBlank { "document_$idx" }
                    File(exportsDir(), safeName).also { file.copyTo(it, overwrite = true) }
                }
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    target
                )
            }
        }

        val distinctMimes = validFiles.map { mimeForExtension(it.extension) }.distinct()
        val commonMime = if (distinctMimes.size == 1) distinctMimes.first() else "*/*"

        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = commonMime
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            val clip = ClipData.newUri(context.contentResolver, title, uris.first())
            uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    suspend fun deleteDeviceFile(file: File): Boolean = withContext(Dispatchers.IO) {
        val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        val deletedFromDisk = !file.exists() || runCatching { file.delete() }.getOrDefault(false)
        runCatching {
            val collection = MediaStore.Files.getContentUri("external")
            context.contentResolver.delete(
                collection,
                "${MediaStore.Files.FileColumns.DATA} = ?",
                arrayOf(canonical)
            )
            if (canonical != file.absolutePath) {
                context.contentResolver.delete(
                    collection,
                    "${MediaStore.Files.FileColumns.DATA} = ?",
                    arrayOf(file.absolutePath)
                )
            }
        }
        deletedFromDisk && !file.exists()
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
            val gb = mb / 1024.0
            return String.format(Locale.US, "%.2f GB", gb)
        }

        fun suggestOutputName(originalName: String, suffix: String, newExt: String? = null): String {
            val dotIdx = originalName.lastIndexOf('.')
            val base = if (dotIdx > 0) originalName.substring(0, dotIdx) else originalName
            val ext = newExt?.trimStart('.') ?: if (dotIdx > 0) originalName.substring(dotIdx + 1) else "bin"
            return "${base}_${suffix}.$ext"
        }

        fun mimeForExtension(ext: String): String = when (ext.lowercase(Locale.US).trimStart('.')) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "csv" -> "text/csv"
            "txt" -> "text/plain"
            "md" -> "text/markdown"
            "json" -> "application/json"
            "html" -> "text/html"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "zip" -> "application/zip"
            else -> "application/octet-stream"
        }
    }
}
