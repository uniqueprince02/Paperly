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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.paperlyDataStore: DataStore<Preferences> by preferencesDataStore(name = "paperly_prefs")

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
    }

    val settingsFlow: Flow<AppSettings> = context.paperlyDataStore.data.map { prefs ->
        val raw = prefs[Keys.SETTINGS]
        if (raw.isNullOrBlank()) {
            AppSettings()
        } else {
            runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
        }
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
            val current = prefs[Keys.SETTINGS]?.let {
                runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull()
            } ?: AppSettings()
            prefs[Keys.SETTINGS] = json.encodeToString(transform(current))
        }
    }

    suspend fun resetSettings() {
        context.paperlyDataStore.edit { prefs ->
            prefs[Keys.SETTINGS] = json.encodeToString(AppSettings())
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
