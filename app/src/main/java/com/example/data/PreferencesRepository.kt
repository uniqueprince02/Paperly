package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettings
import com.example.model.RecentFileItem
import com.example.service.PendingUpdateDownload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

private val Context.paperlyDataStore: DataStore<Preferences> by preferencesDataStore(name = "paperly_prefs")

data class StartupMigrationSummary(
    val previousInstalledVersionCode: Int,
    val currentVersionCode: Int,
    val upgradedFromOlderVersion: Boolean,
    val hasExistingData: Boolean
)

class PreferencesRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val SETTINGS = stringPreferencesKey("app_settings")
        val RECENT_FILES = stringPreferencesKey("recent_files")
        val FAVORITE_DOC_IDS = stringPreferencesKey("favorite_doc_ids")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val LAST_SEEN_UPDATE_VERSION = stringPreferencesKey("last_seen_update_version")
        val PINNED_QUICK_TOOLS = stringPreferencesKey("pinned_quick_tools")
        val HAS_SEEN_ONBOARDING_TOUR = booleanPreferencesKey("has_seen_onboarding_tour")
        val FILE_SAVE_COUNTER = intPreferencesKey("file_save_counter")
        val LAST_INSTALLED_VERSION_CODE = intPreferencesKey("last_installed_version_code")
        val UPDATE_ETAG = stringPreferencesKey("update_etag")
        val UPDATE_CACHED_JSON = stringPreferencesKey("update_cached_json")
        val PENDING_UPDATE_DOWNLOAD = stringPreferencesKey("pending_update_download")
        val DISMISSED_FRESH_RESTORE_PROMPT = booleanPreferencesKey("dismissed_fresh_restore_prompt")
    }

    val settingsFlow: Flow<AppSettings> = context.paperlyDataStore.data.map { prefs ->
        SettingsMigrationEngine.migrateRawSettings(prefs[Keys.SETTINGS]).settings
    }

    val recentFilesFlow: Flow<List<RecentFileItem>> = context.paperlyDataStore.data.map { prefs ->
        val raw = prefs[Keys.RECENT_FILES]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<RecentFileItem>>(raw) }.getOrDefault(emptyList())
        }
    }

    val favoriteDocIdsFlow: Flow<Set<String>> = context.paperlyDataStore.data.map { prefs ->
        val raw = prefs[Keys.FAVORITE_DOC_IDS]
        if (raw.isNullOrBlank()) {
            emptySet()
        } else {
            runCatching { json.decodeFromString<Set<String>>(raw) }.getOrDefault(emptySet())
        }
    }

    val githubRepoFlow: Flow<String> = context.paperlyDataStore.data.map { prefs ->
        prefs[Keys.GITHUB_REPO].orEmpty()
    }

    val lastSeenUpdateVersionFlow: Flow<String> = context.paperlyDataStore.data.map { prefs ->
        prefs[Keys.LAST_SEEN_UPDATE_VERSION].orEmpty()
    }

    val pinnedQuickToolIdsFlow: Flow<List<String>> = context.paperlyDataStore.data.map { prefs ->
        val raw = prefs[Keys.PINNED_QUICK_TOOLS]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
        }
    }

    val hasSeenOnboardingTourFlow: Flow<Boolean> = context.paperlyDataStore.data.map { prefs ->
        prefs[Keys.HAS_SEEN_ONBOARDING_TOUR] ?: false
    }

    val fileSaveCounterFlow: Flow<Int> = context.paperlyDataStore.data.map { prefs ->
        (prefs[Keys.FILE_SAVE_COUNTER] ?: 0).coerceAtLeast(0)
    }

    val hasExistingSettingsFlow: Flow<Boolean> = context.paperlyDataStore.data.map { prefs ->
        !prefs[Keys.SETTINGS].isNullOrBlank() ||
            !prefs[Keys.RECENT_FILES].isNullOrBlank() ||
            !prefs[Keys.FAVORITE_DOC_IDS].isNullOrBlank() ||
            (prefs[Keys.FILE_SAVE_COUNTER] ?: 0) > 0
    }

    val dismissedFreshRestorePromptFlow: Flow<Boolean> = context.paperlyDataStore.data.map { prefs ->
        prefs[Keys.DISMISSED_FRESH_RESTORE_PROMPT] ?: false
    }

    val lastInstalledVersionCodeFlow: Flow<Int> = context.paperlyDataStore.data.map { prefs ->
        prefs[Keys.LAST_INSTALLED_VERSION_CODE] ?: 0
    }

    suspend fun setDismissedFreshRestorePrompt(dismissed: Boolean) {
        context.paperlyDataStore.edit { prefs ->
            prefs[Keys.DISMISSED_FRESH_RESTORE_PROMPT] = dismissed
        }
    }

    suspend fun getCachedUpdateHttpMeta(): Pair<String?, String?> {
        val prefs = context.paperlyDataStore.data.first()
        return prefs[Keys.UPDATE_ETAG] to prefs[Keys.UPDATE_CACHED_JSON]
    }

    suspend fun saveCachedUpdateHttpMeta(etag: String?, rawReleaseJson: String?) {
        context.paperlyDataStore.edit { prefs ->
            if (!etag.isNullOrBlank()) prefs[Keys.UPDATE_ETAG] = etag
            if (!rawReleaseJson.isNullOrBlank()) prefs[Keys.UPDATE_CACHED_JSON] = rawReleaseJson
        }
    }

    suspend fun getPendingUpdateDownload(): PendingUpdateDownload? {
        val raw = context.paperlyDataStore.data.first()[Keys.PENDING_UPDATE_DOWNLOAD]
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<PendingUpdateDownload>(raw) }.getOrNull()
    }

    suspend fun savePendingUpdateDownload(pending: PendingUpdateDownload?) {
        context.paperlyDataStore.edit { prefs ->
            if (pending == null) {
                prefs.remove(Keys.PENDING_UPDATE_DOWNLOAD)
            } else {
                prefs[Keys.PENDING_UPDATE_DOWNLOAD] = json.encodeToString(pending)
            }
        }
    }

    /**
     * Runs step-by-step schema migration on app startup without overwriting existing user data
     * or resetting file_save_counter, recent files, pinned tools, or starred documents.
     */
    suspend fun runStartupMigrations(currentVersionCode: Int): StartupMigrationSummary {
        var prevVersion = 0
        var hasExistingData = false
        context.paperlyDataStore.edit { prefs ->
            val rawSettings = prefs[Keys.SETTINGS]
            hasExistingData = !rawSettings.isNullOrBlank() ||
                !prefs[Keys.RECENT_FILES].isNullOrBlank() ||
                !prefs[Keys.FAVORITE_DOC_IDS].isNullOrBlank() ||
                (prefs[Keys.FILE_SAVE_COUNTER] ?: 0) > 0

            if (!rawSettings.isNullOrBlank()) {
                val migrated = SettingsMigrationEngine.migrateRawSettings(rawSettings)
                if (migrated.didMigrate) {
                    prefs[Keys.SETTINGS] = migrated.migratedRawJson
                }
            }

            prevVersion = prefs[Keys.LAST_INSTALLED_VERSION_CODE] ?: 0
            if (prevVersion < currentVersionCode) {
                prefs[Keys.LAST_INSTALLED_VERSION_CODE] = currentVersionCode
            }
        }
        return StartupMigrationSummary(
            previousInstalledVersionCode = prevVersion,
            currentVersionCode = currentVersionCode,
            upgradedFromOlderVersion = prevVersion in 1 until currentVersionCode,
            hasExistingData = hasExistingData
        )
    }

    suspend fun exportBackupJson(
        versionName: String,
        versionCode: Int,
        packageName: String
    ): String {
        val prefs = context.paperlyDataStore.data.first()
        val migrated = SettingsMigrationEngine.migrateRawSettings(prefs[Keys.SETTINGS])
        val settingsObj = runCatching {
            json.parseToJsonElement(migrated.migratedRawJson).jsonObject
        }.getOrElse {
            json.parseToJsonElement(json.encodeToString(migrated.settings)).jsonObject
        }
        val recents = prefs[Keys.RECENT_FILES]?.let {
            runCatching { json.decodeFromString<List<RecentFileItem>>(it) }.getOrNull()
        } ?: emptyList()
        val favorites = prefs[Keys.FAVORITE_DOC_IDS]?.let {
            runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull()
        } ?: emptySet()
        val pinned = prefs[Keys.PINNED_QUICK_TOOLS]?.let {
            runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
        } ?: emptyList()
        val counter = (prefs[Keys.FILE_SAVE_COUNTER] ?: 0).coerceAtLeast(0)

        val backup = PaperlySettingsBackup(
            backupFormatVersion = 1,
            appName = "Paperly",
            appPackage = packageName,
            exportedAtMs = System.currentTimeMillis(),
            exportedFromVersionName = versionName,
            exportedFromVersionCode = versionCode,
            settingsJson = settingsObj,
            pinnedQuickTools = pinned,
            favoriteDocIds = favorites,
            recentFiles = recents,
            fileSaveCounter = counter,
            githubRepo = prefs[Keys.GITHUB_REPO].orEmpty(),
            hasSeenOnboardingTour = prefs[Keys.HAS_SEEN_ONBOARDING_TOUR] ?: false
        )
        return SettingsBackupService.encodeBackup(backup)
    }

    suspend fun restoreBackupJson(rawJson: String): Result<PaperlySettingsBackup> {
        val decoded = SettingsBackupService.decodeAndValidateBackup(rawJson)
        if (decoded.isFailure) {
            return Result.failure(decoded.exceptionOrNull() ?: IllegalArgumentException("Invalid backup file"))
        }
        val backup = decoded.getOrThrow()
        context.paperlyDataStore.edit { prefs ->
            if (backup.settingsJson.isNotEmpty()) {
                val migrated = SettingsMigrationEngine.migrateRawSettings(backup.settingsJson.toString())
                prefs[Keys.SETTINGS] = migrated.migratedRawJson
            }
            if (backup.pinnedQuickTools.isNotEmpty()) {
                val existingPinned = prefs[Keys.PINNED_QUICK_TOOLS]?.let {
                    runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
                } ?: emptyList()
                val mergedPinned = (existingPinned + backup.pinnedQuickTools).distinct()
                prefs[Keys.PINNED_QUICK_TOOLS] = json.encodeToString(mergedPinned)
            }
            if (backup.favoriteDocIds.isNotEmpty()) {
                val existingFavs = prefs[Keys.FAVORITE_DOC_IDS]?.let {
                    runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull()
                } ?: emptySet()
                prefs[Keys.FAVORITE_DOC_IDS] = json.encodeToString(existingFavs + backup.favoriteDocIds)
            }
            if (backup.recentFiles.isNotEmpty()) {
                val existingRecents = prefs[Keys.RECENT_FILES]?.let {
                    runCatching { json.decodeFromString<List<RecentFileItem>>(it) }.getOrNull()
                } ?: emptyList()
                val mergedRecents = (backup.recentFiles + existingRecents)
                    .distinctBy { "${it.name}|${it.sizeBytes}|${it.uriString}" }
                    .sortedByDescending { it.lastOpenedMs }
                    .take(15)
                prefs[Keys.RECENT_FILES] = json.encodeToString(mergedRecents)
            }
            val currentCounter = (prefs[Keys.FILE_SAVE_COUNTER] ?: 0).coerceAtLeast(0)
            val safeCounter = maxOf(currentCounter, backup.fileSaveCounter.coerceAtLeast(0))
            if (safeCounter > 0) {
                prefs[Keys.FILE_SAVE_COUNTER] = safeCounter
            }
            if (backup.githubRepo.isNotBlank()) {
                prefs[Keys.GITHUB_REPO] = backup.githubRepo.trim()
            }
            if (backup.hasSeenOnboardingTour) {
                prefs[Keys.HAS_SEEN_ONBOARDING_TOUR] = true
            }
            prefs[Keys.DISMISSED_FRESH_RESTORE_PROMPT] = true
        }
        return Result.success(backup)
    }

    suspend fun setGithubRepo(repo: String) {
        context.paperlyDataStore.edit { prefs ->
            prefs[Keys.GITHUB_REPO] = repo.trim()
        }
    }

    suspend fun setLastSeenUpdateVersion(version: String) {
        context.paperlyDataStore.edit { prefs ->
            prefs[Keys.LAST_SEEN_UPDATE_VERSION] = version.trim()
        }
    }

    suspend fun togglePinnedQuickTool(toolId: String): Boolean {
        var nowPinned = false
        context.paperlyDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_QUICK_TOOLS]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            val updated = if (toolId in current) {
                nowPinned = false
                current.filterNot { it == toolId }
            } else {
                nowPinned = true
                (current + toolId).distinct()
            }
            prefs[Keys.PINNED_QUICK_TOOLS] = json.encodeToString(updated)
        }
        return nowPinned
    }

    suspend fun setHasSeenOnboardingTour(seen: Boolean) {
        context.paperlyDataStore.edit { prefs ->
            prefs[Keys.HAS_SEEN_ONBOARDING_TOUR] = seen
        }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.paperlyDataStore.edit { prefs ->
            val existingRaw = prefs[Keys.SETTINGS]
            val current = SettingsMigrationEngine.migrateRawSettings(existingRaw).settings
            val updated = transform(current)
            prefs[Keys.SETTINGS] = SettingsMigrationEngine.encodePreservingUnknownKeys(updated, existingRaw)
        }
    }

    suspend fun resetSettings() {
        context.paperlyDataStore.edit { prefs ->
            val existingRaw = prefs[Keys.SETTINGS]
            val current = SettingsMigrationEngine.migrateRawSettings(existingRaw).settings
            // Preserve changelog seen code so user isn't re-prompted unnecessarily
            val reset = AppSettings(
                schemaVersion = SettingsMigrationEngine.CURRENT_SCHEMA_VERSION,
                lastSeenChangelogVersionCode = current.lastSeenChangelogVersionCode
            )
            prefs[Keys.SETTINGS] = json.encodeToString(reset)
        }
    }

    suspend fun toggleFavoriteDoc(docId: String) {
        context.paperlyDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_DOC_IDS]?.let {
                runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull()
            } ?: emptySet()
            val updated = if (docId in current) current - docId else current + docId
            prefs[Keys.FAVORITE_DOC_IDS] = json.encodeToString(updated)
        }
    }

    suspend fun removeFavoriteDocs(docIds: Set<String>) {
        if (docIds.isEmpty()) return
        context.paperlyDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_DOC_IDS]?.let {
                runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull()
            } ?: emptySet()
            prefs[Keys.FAVORITE_DOC_IDS] = json.encodeToString(current - docIds)
        }
    }

    suspend fun setFavoriteDocs(docIds: Set<String>, starred: Boolean) {
        if (docIds.isEmpty()) return
        context.paperlyDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_DOC_IDS]?.let {
                runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull()
            } ?: emptySet()
            val updated = if (starred) current + docIds else current - docIds
            prefs[Keys.FAVORITE_DOC_IDS] = json.encodeToString(updated)
        }
    }

    suspend fun commitSavedFileNumber(usedNumber: Int): Int {
        var updatedValue = usedNumber
        context.paperlyDataStore.edit { prefs ->
            val current = (prefs[Keys.FILE_SAVE_COUNTER] ?: 0).coerceAtLeast(0)
            updatedValue = maxOf(current, usedNumber.coerceAtLeast(0))
            prefs[Keys.FILE_SAVE_COUNTER] = updatedValue
        }
        return updatedValue
    }

    suspend fun renameRecentFile(oldName: String, oldSizeBytes: Long, newName: String, newUriString: String? = null) {
        context.paperlyDataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_FILES]?.let {
                runCatching { json.decodeFromString<List<RecentFileItem>>(it) }.getOrNull()
            } ?: emptyList()
            val updated = current.map { item ->
                if (item.name == oldName && (oldSizeBytes <= 0L || item.sizeBytes == oldSizeBytes)) {
                    item.copy(
                        name = newName,
                        uriString = newUriString ?: item.uriString
                    )
                } else {
                    item
                }
            }
            prefs[Keys.RECENT_FILES] = json.encodeToString(updated)
        }
    }

    suspend fun addRecentFile(item: RecentFileItem) {
        context.paperlyDataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_FILES]?.let {
                runCatching { json.decodeFromString<List<RecentFileItem>>(it) }.getOrNull()
            } ?: emptyList()
            val updated = (listOf(item) + current.filterNot {
                it.name == item.name && it.sizeBytes == item.sizeBytes
            }).take(15)
            prefs[Keys.RECENT_FILES] = json.encodeToString(updated)
        }
    }

    suspend fun clearRecentFiles() {
        context.paperlyDataStore.edit { prefs ->
            prefs.remove(Keys.RECENT_FILES)
        }
    }
}
