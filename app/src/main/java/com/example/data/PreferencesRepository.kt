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
import com.example.service.CachedRemoteUpdate
import com.example.service.PendingUpdateDownload
import com.example.service.ReleaseChangelogEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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
        val PDF_FIT_MODES = stringPreferencesKey("pdf_fit_modes")
        val RELEASE_CHANGELOGS_CACHE = stringPreferencesKey("release_changelogs_cache")
        val CACHED_AVAILABLE_UPDATE = stringPreferencesKey("cached_available_update")
        val LAST_SEEN_BUBBLE_VERSION_CODE = intPreferencesKey("last_seen_bubble_version_code")
    }

    companion object {
        const val RECENT_FILES_RETENTION_MS: Long = 24L * 60L * 60L * 1000L

        internal fun filterActiveRecentFiles(
            items: List<RecentFileItem>,
            nowMs: Long = System.currentTimeMillis(),
            retentionMs: Long = RECENT_FILES_RETENTION_MS
        ): List<RecentFileItem> = items.filter { item ->
            item.lastOpenedMs > 0L && (nowMs - item.lastOpenedMs) < retentionMs
        }
    }

    val settingsFlow: Flow<AppSettings> = context.paperlyDataStore.data.map { prefs ->
        SettingsMigrationEngine.migrateRawSettings(prefs[Keys.SETTINGS]).settings
    }

    val recentFilesFlow: Flow<List<RecentFileItem>> = context.paperlyDataStore.data.map { prefs ->
        val raw = prefs[Keys.RECENT_FILES]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            val decoded = runCatching { json.decodeFromString<List<RecentFileItem>>(raw) }
                .getOrDefault(emptyList())
            filterActiveRecentFiles(decoded)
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

    val lastInstalledVersionCodeFlow: Flow<Int> = context.paperlyDataStore.data.map { prefs ->
        prefs[Keys.LAST_INSTALLED_VERSION_CODE] ?: 0
    }

    val cachedReleaseChangelogsFlow: Flow<List<ReleaseChangelogEntry>> = context.paperlyDataStore.data.map { prefs ->
        val raw = prefs[Keys.RELEASE_CHANGELOGS_CACHE]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<ReleaseChangelogEntry>>(raw) }.getOrDefault(emptyList())
        }
    }

    suspend fun getCachedUpdateHttpMeta(): Pair<String?, String?> {
        val prefs = context.paperlyDataStore.data.first()
        return prefs[Keys.UPDATE_ETAG] to prefs[Keys.UPDATE_CACHED_JSON]
    }

    suspend fun saveCachedUpdateHttpMeta(etag: String?, rawReleaseJson: String?) {
        context.paperlyDataStore.edit { prefs ->
            if (!etag.isNullOrBlank()) {
                prefs[Keys.UPDATE_ETAG] = etag
            } else {
                prefs.remove(Keys.UPDATE_ETAG)
            }
            if (!rawReleaseJson.isNullOrBlank()) {
                prefs[Keys.UPDATE_CACHED_JSON] = rawReleaseJson
            } else {
                prefs.remove(Keys.UPDATE_CACHED_JSON)
            }
        }
    }

    val cachedAvailableUpdateFlow: Flow<CachedRemoteUpdate?> = context.paperlyDataStore.data.map { prefs ->
        val raw = prefs[Keys.CACHED_AVAILABLE_UPDATE]
        if (raw.isNullOrBlank()) {
            null
        } else {
            runCatching { json.decodeFromString<CachedRemoteUpdate>(raw) }.getOrNull()
        }
    }

    suspend fun getCachedAvailableUpdate(): CachedRemoteUpdate? {
        val raw = context.paperlyDataStore.data.first()[Keys.CACHED_AVAILABLE_UPDATE]
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<CachedRemoteUpdate>(raw) }.getOrNull()
    }

    suspend fun saveCachedAvailableUpdate(update: CachedRemoteUpdate?) {
        context.paperlyDataStore.edit { prefs ->
            if (update == null) {
                prefs.remove(Keys.CACHED_AVAILABLE_UPDATE)
            } else {
                prefs[Keys.CACHED_AVAILABLE_UPDATE] = json.encodeToString(update)
            }
        }
    }

    suspend fun saveCachedReleaseChangelogs(entries: List<ReleaseChangelogEntry>) {
        context.paperlyDataStore.edit { prefs ->
            prefs[Keys.RELEASE_CHANGELOGS_CACHE] = json.encodeToString(entries.take(25))
        }
    }

    suspend fun clearUpdateCacheAndPending() {
        context.paperlyDataStore.edit { prefs ->
            prefs.remove(Keys.UPDATE_ETAG)
            prefs.remove(Keys.UPDATE_CACHED_JSON)
            prefs.remove(Keys.PENDING_UPDATE_DOWNLOAD)
            prefs.remove(Keys.LAST_SEEN_UPDATE_VERSION)
            prefs.remove(Keys.CACHED_AVAILABLE_UPDATE)
            prefs.remove(Keys.LAST_SEEN_BUBBLE_VERSION_CODE)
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

            val rawRecents = prefs[Keys.RECENT_FILES]
            if (!rawRecents.isNullOrBlank()) {
                val decodedRecents = runCatching { json.decodeFromString<List<RecentFileItem>>(rawRecents) }
                    .getOrNull() ?: emptyList()
                val activeRecents = filterActiveRecentFiles(decodedRecents)
                if (activeRecents.size != decodedRecents.size) {
                    if (activeRecents.isEmpty()) {
                        prefs.remove(Keys.RECENT_FILES)
                    } else {
                        prefs[Keys.RECENT_FILES] = json.encodeToString(activeRecents)
                    }
                }
            }

            prevVersion = prefs[Keys.LAST_INSTALLED_VERSION_CODE] ?: 0
            if (prevVersion != currentVersionCode) {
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
            val current = filterActiveRecentFiles(
                prefs[Keys.RECENT_FILES]?.let {
                    runCatching { json.decodeFromString<List<RecentFileItem>>(it) }.getOrNull()
                } ?: emptyList()
            )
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
            if (updated.isEmpty()) {
                prefs.remove(Keys.RECENT_FILES)
            } else {
                prefs[Keys.RECENT_FILES] = json.encodeToString(updated)
            }
        }
    }

    suspend fun addRecentFile(item: RecentFileItem) {
        context.paperlyDataStore.edit { prefs ->
            val current = filterActiveRecentFiles(
                prefs[Keys.RECENT_FILES]?.let {
                    runCatching { json.decodeFromString<List<RecentFileItem>>(it) }.getOrNull()
                } ?: emptyList()
            )
            val updated = (listOf(item) + current.filterNot {
                it.name == item.name && it.sizeBytes == item.sizeBytes
            }).take(15)
            prefs[Keys.RECENT_FILES] = json.encodeToString(updated)
        }
    }

    suspend fun pruneExpiredRecentFiles(nowMs: Long = System.currentTimeMillis()): Boolean {
        var prunedAny = false
        context.paperlyDataStore.edit { prefs ->
            val raw = prefs[Keys.RECENT_FILES] ?: return@edit
            val current = runCatching { json.decodeFromString<List<RecentFileItem>>(raw) }.getOrNull() ?: emptyList()
            val active = filterActiveRecentFiles(current, nowMs = nowMs)
            if (active.size != current.size) {
                prunedAny = true
                if (active.isEmpty()) {
                    prefs.remove(Keys.RECENT_FILES)
                } else {
                    prefs[Keys.RECENT_FILES] = json.encodeToString(active)
                }
            }
        }
        return prunedAny
    }

    suspend fun getPdfFitMode(fileKey: String): com.example.viewmodel.PdfFitMode? {
        if (fileKey.isBlank()) return null
        val raw = context.paperlyDataStore.data.first()[Keys.PDF_FIT_MODES] ?: return null
        val map = runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() ?: return null
        return when (map[fileKey]) {
            com.example.viewmodel.PdfFitMode.FIT_PAGE.name -> com.example.viewmodel.PdfFitMode.FIT_PAGE
            com.example.viewmodel.PdfFitMode.FIT_WIDTH.name -> com.example.viewmodel.PdfFitMode.FIT_WIDTH
            else -> null
        }
    }

    suspend fun savePdfFitMode(fileKey: String, mode: com.example.viewmodel.PdfFitMode) {
        if (fileKey.isBlank()) return
        if (mode != com.example.viewmodel.PdfFitMode.FIT_WIDTH &&
            mode != com.example.viewmodel.PdfFitMode.FIT_PAGE
        ) return
        context.paperlyDataStore.edit { prefs ->
            val current = prefs[Keys.PDF_FIT_MODES]?.let {
                runCatching { json.decodeFromString<Map<String, String>>(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            current.remove(fileKey)
            current[fileKey] = mode.name
            // Keep bounded to most recent 50 files
            while (current.size > 50) {
                val oldestKey = current.keys.firstOrNull() ?: break
                current.remove(oldestKey)
            }
            prefs[Keys.PDF_FIT_MODES] = json.encodeToString(current)
        }
    }

    suspend fun clearRecentFiles() {
        context.paperlyDataStore.edit { prefs ->
            prefs.remove(Keys.RECENT_FILES)
        }
    }
}
