package com.example.service

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import java.util.Locale

sealed interface ParsedExternalIntent {
    data object Ignore : ParsedExternalIntent
    data class PinnedShortcut(
        val filePath: String?,
        val uriString: String?,
        val displayName: String?
    ) : ParsedExternalIntent
    data class OpenUris(
        val action: String,
        val uris: List<Uri>,
        val intentFlags: Int
    ) : ParsedExternalIntent
    data class Invalid(val reason: String) : ParsedExternalIntent
}

enum class ExternalBackAction {
    POP_BACK_STACK,
    FINISH_EXTERNAL_TASK,
    NAVIGATE_HOME
}

object IncomingIntentParser {

    val SUPPORTED_EXTERNAL_ACTIONS: Set<String> = setOf(
        Intent.ACTION_VIEW,
        Intent.ACTION_EDIT,
        Intent.ACTION_SEND,
        Intent.ACTION_SEND_MULTIPLE
    )

    private val ALLOWED_SCHEMES: Set<String> = setOf(
        ContentResolver.SCHEME_CONTENT,
        ContentResolver.SCHEME_FILE
    )

    private val DANGEROUS_EXTENSIONS: Set<String> = setOf(
        "apk", "apks", "xapk", "aab", "dex", "odex", "jar", "so",
        "exe", "msi", "bat", "cmd", "sh", "com", "vbs", "vbe",
        "js", "jse", "ps1", "psm1", "scr", "pif", "dll", "sys", "drv", "elf"
    )

    private val DANGEROUS_MIME_TYPES: Set<String> = setOf(
        "application/vnd.android.package-archive",
        "application/x-msdownload",
        "application/x-msdos-program",
        "application/x-executable",
        "application/x-sharedlib",
        "application/java-archive",
        "application/x-sh",
        "application/x-shellscript"
    )

    fun isExternalDocumentIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        if (shouldIgnoreHistoryLaunch(intent.flags)) return false
        if (intent.action == "com.example.paperly.action.WIDGET_LAUNCH") return false
        val hasPinned = !intent.getStringExtra(FileActionsService.EXTRA_PINNED_DOC_PATH).isNullOrBlank() ||
            !intent.getStringExtra(FileActionsService.EXTRA_PINNED_DOC_URI).isNullOrBlank()
        if (hasPinned) return true
        return intent.action in SUPPORTED_EXTERNAL_ACTIONS
    }

    fun shouldIgnoreHistoryLaunch(flags: Int): Boolean {
        return (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
    }

    fun parse(intent: Intent?): ParsedExternalIntent {
        if (intent == null) return ParsedExternalIntent.Ignore
        if (shouldIgnoreHistoryLaunch(intent.flags)) return ParsedExternalIntent.Ignore
        if (intent.action == "com.example.paperly.action.WIDGET_LAUNCH") return ParsedExternalIntent.Ignore

        val pinnedPath = intent.getStringExtra(FileActionsService.EXTRA_PINNED_DOC_PATH)
        val pinnedUri = intent.getStringExtra(FileActionsService.EXTRA_PINNED_DOC_URI)
        val pinnedName = intent.getStringExtra(FileActionsService.EXTRA_PINNED_DOC_NAME)
        if (!pinnedPath.isNullOrBlank() || !pinnedUri.isNullOrBlank()) {
            return ParsedExternalIntent.PinnedShortcut(
                filePath = pinnedPath,
                uriString = pinnedUri,
                displayName = pinnedName
            )
        }

        val action = intent.action ?: return ParsedExternalIntent.Ignore
        if (action !in SUPPORTED_EXTERNAL_ACTIONS) return ParsedExternalIntent.Ignore

        val uris = extractUris(intent)
        if (uris.isEmpty()) {
            return ParsedExternalIntent.Invalid("No readable document or media link was provided.")
        }
        return ParsedExternalIntent.OpenUris(
            action = action,
            uris = uris,
            intentFlags = intent.flags
        )
    }

    fun extractUris(intent: Intent): List<Uri> {
        val action = intent.action ?: return emptyList()
        val clipUris = buildList {
            val clip = intent.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i)?.uri?.let { add(it) }
                }
            }
        }
        val candidates: List<Uri> = when (action) {
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> {
                buildList {
                    intent.data?.let { add(it) }
                    if (isEmpty()) {
                        clipUris.firstOrNull()?.let { add(it) }
                    }
                }
            }
            Intent.ACTION_SEND -> {
                buildList {
                    val extra = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    if (extra != null) add(extra)
                    else clipUris.firstOrNull()?.let { add(it) }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val streamList = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    .orEmpty()
                streamList + clipUris
            }
            else -> emptyList()
        }
        return deduplicateUris(candidates)
    }

    fun deduplicateUris(uris: List<Uri>): List<Uri> {
        val seen = LinkedHashSet<String>()
        val result = ArrayList<Uri>(uris.size)
        for (uri in uris) {
            val key = uri.toString()
            if (seen.add(key)) {
                result.add(uri)
            }
        }
        return result
    }

    fun deduplicateUriStrings(uriStrings: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        val result = ArrayList<String>(uriStrings.size)
        for (raw in uriStrings) {
            val trimmed = raw.trim()
            if (trimmed.isNotEmpty() && seen.add(trimmed)) {
                result.add(trimmed)
            }
        }
        return result
    }

    fun isAllowedScheme(scheme: String?): Boolean {
        val normalized = scheme?.trim()?.lowercase(Locale.US) ?: return false
        return normalized in ALLOWED_SCHEMES
    }

    fun isDangerousFile(extension: String?, mimeType: String?): Boolean {
        val cleanExt = extension?.trim()?.trimStart('.')?.lowercase(Locale.US).orEmpty()
        val cleanMime = mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(';')?.trim().orEmpty()
        return cleanExt in DANGEROUS_EXTENSIONS || cleanMime in DANGEROUS_MIME_TYPES
    }

    fun sanitizeIncomingFileName(
        rawName: String?,
        fallbackSegment: String? = null,
        mimeType: String? = null
    ): String {
        val primary = rawName?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallbackSegment?.trim()?.takeIf { it.isNotEmpty() }
            ?: "document"

        var base = primary
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
            .replace("..", "_")
            .replace(Regex("[^A-Za-z0-9._ ()-]"), "_")
            .trim()
            .trimStart('.')

        if (base.isBlank() || base == "." || base == "..") {
            base = "document"
        }

        val currentExt = base.substringAfterLast('.', "").lowercase(Locale.US)
        if (!base.contains('.') || currentExt.isBlank()) {
            val inferred = extensionForMime(mimeType)
            base = base.trimEnd('.')
            if (!inferred.isNullOrBlank()) {
                base = "$base.$inferred"
            }
        }
        return base
    }

    fun extensionForMime(mimeType: String?): String? {
        val clean = mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(';')?.trim() ?: return null
        return when {
            clean == "application/pdf" || clean == "application/x-pdf" -> "pdf"
            clean.contains("wordprocessingml") -> "docx"
            clean == "application/msword" -> "doc"
            clean.contains("spreadsheetml") -> "xlsx"
            clean == "application/vnd.ms-excel" -> "xls"
            clean == "text/csv" || clean == "text/comma-separated-values" -> "csv"
            clean == "application/vnd.ms-powerpoint" -> "ppt"
            clean.contains("presentationml") -> "pptx"
            clean == "text/markdown" -> "md"
            clean == "application/json" -> "json"
            clean == "text/html" -> "html"
            clean.startsWith("text/") -> "txt"
            clean == "image/jpeg" || clean == "image/jpg" -> "jpg"
            clean == "image/png" -> "png"
            clean == "image/webp" -> "webp"
            clean == "image/bmp" -> "bmp"
            clean.startsWith("image/") -> "png"
            else -> null
        }
    }

    fun tryTakePersistableReadPermission(context: Context, uri: Uri, intentFlags: Int) {
        if ((intentFlags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) == 0) return
        if (uri.scheme?.lowercase(Locale.US) != ContentResolver.SCHEME_CONTENT) return
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun computeColdIntentSignature(
        action: String?,
        uriStrings: List<String>,
        pinnedPath: String?,
        pinnedUri: String?
    ): String {
        return buildString {
            append(action.orEmpty())
            append('|')
            append(pinnedPath.orEmpty())
            append('|')
            append(pinnedUri.orEmpty())
            append('|')
            append(uriStrings.joinToString(","))
        }
    }

    fun resolveExternalBackAction(
        hasPreviousBackStackEntry: Boolean,
        openedExternally: Boolean
    ): ExternalBackAction {
        return when {
            hasPreviousBackStackEntry -> ExternalBackAction.POP_BACK_STACK
            openedExternally -> ExternalBackAction.FINISH_EXTERNAL_TASK
            else -> ExternalBackAction.NAVIGATE_HOME
        }
    }
}
