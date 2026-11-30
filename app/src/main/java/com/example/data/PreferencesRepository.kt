package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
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

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.paperlyDataStore.edit { prefs ->
            val current = prefs[Keys.SETTINGS]?.let {
                runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull()
            } ?: AppSettings()
            prefs[Keys.SETTINGS] = json.encodeToString(transform(current))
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
