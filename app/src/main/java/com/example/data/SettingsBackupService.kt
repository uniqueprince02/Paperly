package com.example.data

import com.example.model.RecentFileItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Backup payload serialized to Paperly-settings-backup.json.
 * Contains ONLY app preferences, updater settings, pinned tools, starred document IDs/paths,
 * recent file references, and the Paperly auto-naming counter — NEVER any document contents.
 */
@Serializable
data class PaperlySettingsBackup(
    val backupFormatVersion: Int = 1,
    val appName: String = "Paperly",
    val appPackage: String = "",
    val exportedAtMs: Long = 0L,
    val exportedFromVersionName: String = "",
    val exportedFromVersionCode: Int = 0,
    val settingsJson: JsonObject = JsonObject(emptyMap()),
    val pinnedQuickTools: List<String> = emptyList(),
    val favoriteDocIds: Set<String> = emptySet(),
    val recentFiles: List<RecentFileItem> = emptyList(),
    val fileSaveCounter: Int = 0,
    val githubRepo: String = "",
    val hasSeenOnboardingTour: Boolean = false
)

object SettingsBackupService {

    const val BACKUP_FILE_NAME = "Paperly-settings-backup.json"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encodeBackup(backup: PaperlySettingsBackup): String = json.encodeToString(backup)

    fun decodeAndValidateBackup(rawJson: String): Result<PaperlySettingsBackup> {
        if (rawJson.isBlank()) {
            return Result.failure(IllegalArgumentException("Backup file is empty."))
        }
        return runCatching {
            val trimmed = rawJson.trim()
            if (!trimmed.startsWith("{")) {
                throw IllegalArgumentException("Invalid JSON backup format.")
            }
            val parsed = json.decodeFromString<PaperlySettingsBackup>(trimmed)
            if (!parsed.appName.equals("Paperly", ignoreCase = true) &&
                parsed.settingsJson.isEmpty() &&
                parsed.recentFiles.isEmpty() &&
                parsed.favoriteDocIds.isEmpty()
            ) {
                throw IllegalArgumentException("This JSON file does not look like a Paperly settings backup.")
            }
            parsed
        }
    }
}
