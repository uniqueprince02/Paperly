package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.model.DeviceDocumentItem
import com.example.model.DocType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class DeviceDocumentScanner(private val context: Context) {

    fun hasStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun scanAllDocuments(): List<DeviceDocumentItem> = withContext(Dispatchers.IO) {
        if (!hasStoragePermission()) return@withContext emptyList()

        val foundByPath = LinkedHashMap<String, DeviceDocumentItem>()

        // 1. Direct filesystem walk across external storage (finds WhatsApp Docs, Downloads, Documents, etc.)
        val rootDir = Environment.getExternalStorageDirectory()
        if (rootDir != null && rootDir.exists() && rootDir.canRead()) {
            walkDirectory(rootDir, depth = 0, out = foundByPath)
        }

        // 2. Also query MediaStore.Files for any indexed documents
        runCatching {
            val collection = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED
            )
            context.contentResolver.query(collection, projection, null, null, null)?.use { cursor ->
                val nameCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                val sizeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)
                while (cursor.moveToNext()) {
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (path.isNullOrBlank()) continue
                    val file = File(path)
                    if (!file.exists() || !file.isFile) continue
                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: file.name
                    val docType = classifyDocExtension(name) ?: continue
                    val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    if (!foundByPath.containsKey(canonical)) {
                        val size = if (sizeCol >= 0) cursor.getLong(sizeCol).takeIf { it > 0 } ?: file.length() else file.length()
                        val modSec = if (modCol >= 0) cursor.getLong(modCol) else 0L
                        val modMs = if (modSec > 0) modSec * 1000L else file.lastModified()
                        foundByPath[canonical] = DeviceDocumentItem(
                            id = canonical,
                            name = name,
                            path = canonical,
                            folderName = file.parentFile?.name ?: "Storage",
                            sizeBytes = size,
                            lastModifiedMs = modMs,
                            docType = docType
                        )
                    }
                }
            }
        }

        foundByPath.values.sortedByDescending { it.lastModifiedMs }
    }

    private fun walkDirectory(
        dir: File,
        depth: Int,
        out: MutableMap<String, DeviceDocumentItem>
    ) {
        if (depth > 6) return
        val dirName = dir.name
        if (depth > 0 && dirName.startsWith(".")) return
        if (depth <= 2 && dirName.equals("Android", ignoreCase = true)) return

        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.isDirectory) {
                walkDirectory(child, depth + 1, out)
            } else if (child.isFile && child.length() > 0L) {
                val docType = classifyDocExtension(child.name) ?: continue
                val canonical = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                if (!out.containsKey(canonical)) {
                    out[canonical] = DeviceDocumentItem(
                        id = canonical,
                        name = child.name,
                        path = canonical,
                        folderName = dir.name.ifBlank { "Storage" },
                        sizeBytes = child.length(),
                        lastModifiedMs = child.lastModified(),
                        docType = docType
                    )
                }
            }
        }
    }

    private fun classifyDocExtension(fileName: String): DocType? {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "pdf" -> DocType.PDF
            "docx" -> DocType.DOCX
            "xlsx", "xls" -> DocType.XLSX
            "csv" -> DocType.CSV
            "pptx", "ppt" -> DocType.PPTX
            "txt", "log" -> DocType.TXT
            "md", "markdown" -> DocType.MD
            "json" -> DocType.JSON
            "html", "htm" -> DocType.HTML
            else -> null
        }
    }
}
