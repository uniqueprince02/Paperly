package com.example.service

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class DirectSaveResult(
    val uriString: String,
    val displayName: String,
    val savedFilePath: String? = null
)

/**
 * Handles saving directly into Downloads/Paperly (API 29+ MediaStore, or public Downloads/app exports on <29)
 * as well as renaming local files and writable MediaStore/SAF document URIs without changing export counters.
 */
object MediaStoreSaveHelper {

    suspend fun saveFileDirectlyToDownloads(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String
    ): DirectSaveResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Paperly")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { inp -> inp.copyTo(out) }
                    } ?: error("Unable to open Downloads output stream")
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    resolver.update(uri, doneValues, null, null)
                    val resolvedName = queryDisplayName(context, uri) ?: fileName
                    return@withContext DirectSaveResult(
                        uriString = uri.toString(),
                        displayName = resolvedName
                    )
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
            }
        }

        // Pre-API 29 or MediaStore insert fallback: save in external/app PaperlyExports folder
        val targetDir = File(context.filesDir, "PaperlyExports").apply {
            if (!exists()) mkdirs()
        }
        val destFile = File(targetDir, fileName)
        sourceFile.copyTo(destFile, overwrite = true)
        DirectSaveResult(
            uriString = Uri.fromFile(destFile).toString(),
            displayName = destFile.name,
            savedFilePath = destFile.absolutePath
        )
    }

    suspend fun renameBackedDocument(
        context: Context,
        filePath: String?,
        uriString: String?,
        newFullFileName: String
    ): Result<Pair<String?, String?>> = withContext(Dispatchers.IO) {
        runCatching {
            var updatedPath: String? = filePath
            var updatedUriString: String? = uriString

            if (!filePath.isNullOrBlank()) {
                val src = File(filePath)
                if (src.exists()) {
                    val target = File(src.parentFile, newFullFileName)
                    if (src.absolutePath != target.absolutePath) {
                        if (target.exists()) {
                            error("A file named $newFullFileName already exists in this folder.")
                        }
                        if (!src.renameTo(target)) {
                            error("Cannot rename file on storage.")
                        }
                        updatedPath = target.absolutePath
                        if (uriString.isNullOrBlank() || uriString.startsWith("file://")) {
                            updatedUriString = Uri.fromFile(target).toString()
                        }
                    }
                }
            }

            if (!uriString.isNullOrBlank() && uriString.startsWith("content://")) {
                val uri = Uri.parse(uriString)
                val renamedDocUri = runCatching {
                    android.provider.DocumentsContract.renameDocument(
                        context.contentResolver,
                        uri,
                        newFullFileName
                    )
                }.getOrNull()

                if (renamedDocUri != null) {
                    updatedUriString = renamedDocUri.toString()
                } else {
                    val cv = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, newFullFileName)
                    }
                    runCatching {
                        context.contentResolver.update(uri, cv, null, null)
                    }
                }
            }

            updatedPath to updatedUriString
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            }
        }.getOrNull()
    }
}
