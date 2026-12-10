package com.example.service

import android.content.ActivityNotFoundException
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

    fun externalWorkspaceDir(): File {
        val dir = File(workspaceDir(), EXTERNAL_WORKSPACE_SUBDIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun exportsDir(): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun shareStagingRootDir(): File {
        val dir = File(exportsDir(), SHARE_STAGING_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun cleanupShareStaging(maxAgeMs: Long = DEFAULT_STAGING_MAX_AGE_MS) {
        val root = File(exportsDir(), SHARE_STAGING_DIR)
        if (!root.exists()) return
        val cutoff = System.currentTimeMillis() - maxAgeMs
        root.listFiles()?.forEach { child ->
            if (maxAgeMs <= 0L || child.lastModified() < cutoff) {
                child.deleteRecursively()
            }
        }
    }

    fun decryptedTempDir(): File {
        val dir = File(context.cacheDir, DECRYPTED_TEMP_SUBDIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createDecryptedTempFile(prefix: String = "unlocked", ext: String = "pdf"): File {
        val cleanExt = ext.trimStart('.').ifBlank { "pdf" }
        return File(decryptedTempDir(), "${prefix}_${UUID.randomUUID().toString().take(8)}.$cleanExt")
    }

    fun cleanupDecryptedTempFile(file: File?) {
        if (file == null) return
        runCatching {
            val root = decryptedTempDir().canonicalFile
            val target = file.canonicalFile
            if (target.path.startsWith(root.path + File.separator)) {
                target.delete()
            }
        }
    }

    fun cleanupDecryptedTempFiles(maxAgeMs: Long = DEFAULT_WORKSPACE_CACHE_MAX_AGE_MS) {
        val root = File(context.cacheDir, DECRYPTED_TEMP_SUBDIR)
        if (!root.exists()) return
        val cutoff = System.currentTimeMillis() - maxAgeMs
        root.listFiles()?.forEach { child ->
            if (maxAgeMs <= 0L || child.lastModified() < cutoff) {
                child.deleteRecursively()
            }
        }
    }

    fun cleanupWorkspaceCache(maxAgeMs: Long = DEFAULT_WORKSPACE_CACHE_MAX_AGE_MS) {
        val root = File(context.cacheDir, "workspace")
        if (root.exists()) {
            val cutoff = System.currentTimeMillis() - maxAgeMs
            root.listFiles()?.forEach { child ->
                if (child.name == EXTERNAL_WORKSPACE_SUBDIR && child.isDirectory) {
                    child.listFiles()?.forEach { extChild ->
                        if (maxAgeMs <= 0L || extChild.lastModified() < cutoff) {
                            extChild.deleteRecursively()
                        }
                    }
                } else if (maxAgeMs <= 0L || child.lastModified() < cutoff) {
                    child.deleteRecursively()
                }
            }
        }
        cleanupDecryptedTempFiles(maxAgeMs)
    }

    fun cleanupExternalWorkspaceFile(file: File?) {
        if (file == null) return
        runCatching {
            val extRoot = externalWorkspaceDir().canonicalFile
            val targetCanonical = file.canonicalFile
            if (!targetCanonical.path.startsWith(extRoot.path + File.separator)) return
            val parent = targetCanonical.parentFile
            if (parent != null && parent.canonicalFile != extRoot) {
                parent.deleteRecursively()
            } else {
                targetCanonical.delete()
            }
        }
    }

    fun createTempFile(prefix: String, ext: String): File {
        val cleanExt = ext.trimStart('.')
        return File(exportsDir(), "${prefix}_${UUID.randomUUID().toString().take(8)}.$cleanExt")
    }

    fun inspectUri(uri: Uri): InspectedFile {
        if (!IncomingIntentParser.isAllowedScheme(uri.scheme)) {
            return InspectedFile(
                name = "document",
                sizeBytes = 0L,
                mimeType = "",
                docType = DocType.UNSUPPORTED,
                unsupportedReason = "Unsupported URI scheme (${uri.scheme ?: "unknown"}). Only local files and content providers are supported."
            )
        }

        var rawDisplayName: String? = null
        var sizeBytes = 0L
        val mimeType = runCatching { context.contentResolver.getType(uri).orEmpty() }.getOrDefault("")

        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        rawDisplayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        if (sizeBytes <= 0L && uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            sizeBytes = runCatching { File(uri.path!!).length() }.getOrDefault(0L)
        }

        val sanitizedName = IncomingIntentParser.sanitizeIncomingFileName(
            rawName = rawDisplayName,
            fallbackSegment = uri.lastPathSegment,
            mimeType = mimeType
        )
        val ext = sanitizedName.substringAfterLast('.', "").lowercase(Locale.US)
        if (IncomingIntentParser.isDangerousFile(ext, mimeType)) {
            return InspectedFile(
                name = sanitizedName,
                sizeBytes = sizeBytes,
                mimeType = mimeType,
                docType = DocType.UNSUPPORTED,
                unsupportedReason = "Executable or installer files cannot be opened in Paperly for security reasons."
            )
        }

        val (docType, reason) = classifyFile(ext, mimeType)
        return InspectedFile(
            name = sanitizedName,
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
            ext == "xls" || mimeType == "application/vnd.ms-excel" -> DocType.XLSX to null
            ext == "pdf" || mimeType == "application/pdf" || mimeType == "application/x-pdf" -> DocType.PDF to null
            ext == "docx" || mimeType.contains("wordprocessingml") -> DocType.DOCX to null
            ext == "xlsx" || mimeType.contains("spreadsheetml") -> DocType.XLSX to null
            ext == "csv" || mimeType == "text/csv" || mimeType == "text/comma-separated-values" -> DocType.CSV to null
            ext == "ppt" || ext == "pptx" || mimeType == "application/vnd.ms-powerpoint" || mimeType.contains("presentationml") -> DocType.PPTX to null
            ext == "md" || ext == "markdown" || mimeType == "text/markdown" -> DocType.MD to null
            ext == "json" || mimeType == "application/json" -> DocType.JSON to null
            ext == "html" || ext == "htm" || mimeType == "text/html" -> DocType.HTML to null
            ext == "txt" || ext == "log" || ext == "xml" || ext == "kt" || mimeType.startsWith("text/") -> DocType.TXT to null
            ext in listOf("jpg", "jpeg", "png", "webp", "bmp") || mimeType.startsWith("image/") -> DocType.IMAGE to null
            else -> DocType.UNSUPPORTED to "Unsupported format (${if (ext.isNotBlank()) ".$ext" else mimeType.ifBlank { "unknown" }}). Supported: PDF, DOCX, XLSX, XLS, CSV, PPT, PPTX, TXT, MD, JSON, HTML, JPG, PNG, WebP."
        }
    }

    suspend fun copyUriToExternalCacheFile(uri: Uri, preferredName: String): File = withContext(Dispatchers.IO) {
        val safeName = IncomingIntentParser.sanitizeIncomingFileName(preferredName)
        val batchDir = File(externalWorkspaceDir(), UUID.randomUUID().toString().take(8)).apply { mkdirs() }
        val dest = File(batchDir, safeName)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: throw IllegalStateException("Unable to read selected file.")
            if (dest.length() == 0L) {
                throw IllegalStateException("The selected file appears to be empty.")
            }
            dest
        } catch (t: Throwable) {
            runCatching { batchDir.deleteRecursively() }
            throw t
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

    private fun stageForShare(
        source: File,
        exactDisplayName: String,
        batchFolder: File
    ): File {
        if (!source.exists() || !source.isFile) {
            throw IllegalStateException("File does not exist or cannot be read.")
        }
        val cleanName = resolveShareDisplayName(exactDisplayName, source)
        val candidate = File(batchFolder, cleanName)
        val target = if (!candidate.exists()) {
            candidate
        } else {
            val uniqueSubdir = File(batchFolder, UUID.randomUUID().toString().take(6)).apply { mkdirs() }
            File(uniqueSubdir, cleanName)
        }
        if (source.absolutePath != target.absolutePath) {
            source.copyTo(target, overwrite = true)
        }
        return target
    }

    suspend fun shareFile(
        file: File,
        mimeType: String,
        displayName: String = file.name,
        title: String = "Share via Paperly",
        onFallbackSaveCopy: (() -> Unit)? = null
    ) {
        val resolvedName = resolveShareDisplayName(displayName, file)
        val stagedFile = withContext(Dispatchers.IO) {
            cleanupShareStaging()
            val batchDir = File(shareStagingRootDir(), UUID.randomUUID().toString().take(8)).apply { mkdirs() }
            stageForShare(file, resolvedName, batchDir)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            stagedFile
        )
        val effectiveMime = mimeType.ifBlank { mimeForExtension(resolvedName.substringAfterLast('.', "")) }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = effectiveMime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, resolvedName)
            putExtra(Intent.EXTRA_TITLE, resolvedName)
            clipData = ClipData.newUri(context.contentResolver, resolvedName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            if (onFallbackSaveCopy != null) {
                onFallbackSaveCopy()
            } else {
                throw IllegalStateException("No compatible sharing app found on this device.")
            }
        }
    }

    suspend fun openWithOtherApp(
        file: File,
        mimeType: String,
        displayName: String = file.name,
        title: String = "Open with"
    ) {
        val resolvedName = resolveShareDisplayName(displayName, file)
        val stagedFile = withContext(Dispatchers.IO) {
            cleanupShareStaging()
            val batchDir = File(shareStagingRootDir(), UUID.randomUUID().toString().take(8)).apply { mkdirs() }
            stageForShare(file, resolvedName, batchDir)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            stagedFile
        )
        val effectiveMime = mimeType.ifBlank { mimeForExtension(resolvedName.substringAfterLast('.', "")) }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, effectiveMime)
            clipData = ClipData.newUri(context.contentResolver, resolvedName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            throw IllegalStateException("No external app installed on this device can open $resolvedName.")
        }
    }

    suspend fun shareFiles(
        files: List<File>,
        displayNames: List<String>? = null,
        title: String = "Share via Paperly",
        onFallbackSaveCopy: (() -> Unit)? = null
    ) {
        val validPairs = files.mapIndexedNotNull { idx, file ->
            if (file.exists() && file.isFile) {
                val explicit = displayNames?.getOrNull(idx)
                file to resolveShareDisplayName(explicit, file)
            } else null
        }
        if (validPairs.isEmpty()) throw IllegalStateException("No readable files selected.")
        if (validPairs.size == 1) {
            val (single, name) = validPairs.first()
            val mime = mimeForExtension(name.substringAfterLast('.', single.extension))
            shareFile(
                file = single,
                mimeType = mime,
                displayName = name,
                title = title,
                onFallbackSaveCopy = onFallbackSaveCopy
            )
            return
        }

        val stagedFiles = withContext(Dispatchers.IO) {
            cleanupShareStaging()
            val batchDir = File(shareStagingRootDir(), UUID.randomUUID().toString().take(8)).apply { mkdirs() }
            validPairs.map { (file, name) ->
                stageForShare(file, name, batchDir)
            }
        }
        val uris = stagedFiles.map { staged ->
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                staged
            )
        }

        val distinctMimes = validPairs.map { (file, name) ->
            mimeForExtension(name.substringAfterLast('.', file.extension))
        }.distinct()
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
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            if (onFallbackSaveCopy != null) {
                onFallbackSaveCopy()
            } else {
                throw IllegalStateException("No compatible sharing app found on this device.")
            }
        }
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
        private const val SHARE_STAGING_DIR = "share_staging"
        private const val EXTERNAL_WORKSPACE_SUBDIR = "external"
        private const val DECRYPTED_TEMP_SUBDIR = "decrypted_temp"
        private const val DEFAULT_STAGING_MAX_AGE_MS = 15L * 60L * 1000L
        const val DEFAULT_WORKSPACE_CACHE_MAX_AGE_MS = 24L * 60L * 60L * 1000L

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

        fun replaceExtensionPreservingBase(originalName: String, newExt: String): String {
            val cleanExt = newExt.trim().trimStart('.').ifBlank { "bin" }
            val trimmed = originalName.trim().ifBlank { "document" }
            val dotIdx = trimmed.lastIndexOf('.')
            val base = if (dotIdx > 0) trimmed.substring(0, dotIdx) else trimmed
            return "$base.$cleanExt"
        }

        fun resolveShareDisplayName(explicitName: String?, file: File): String {
            val candidate = explicitName?.trim()?.takeIf { it.isNotEmpty() } ?: file.name.trim()
            val singleSegment = candidate
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[\\u0000-\\u001F]"), "")
                .trim()
            if (singleSegment.isNotBlank() && singleSegment != "." && singleSegment != "..") {
                return singleSegment
            }
            val fallbackExt = file.extension.trim().trimStart('.')
            return if (fallbackExt.isNotBlank()) "document.$fallbackExt" else "document"
        }

        fun mimeForExtension(ext: String): String = when (ext.lowercase(Locale.US).trimStart('.')) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "xls" -> "application/vnd.ms-excel"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "ppt" -> "application/vnd.ms-powerpoint"
            "csv" -> "text/csv"
            "txt" -> "text/plain"
            "md" -> "text/markdown"
            "json" -> "application/json"
            "html", "htm" -> "text/html"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "zip" -> "application/zip"
            else -> "application/octet-stream"
        }
    }
}
