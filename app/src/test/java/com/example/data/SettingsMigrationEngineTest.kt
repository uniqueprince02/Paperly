package com.example.data

import com.example.model.CompressionMode
import com.example.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsMigrationEngineTest {

    @Test
    fun migrateRawSettings_upgradesV1PreservingUserPrefsAndUnknownKeys() {
        val legacyJson = """
            {
              "themeMode": "DARK",
              "defaultCompression": "STRONG",
              "askFileNameBeforeSaving": false,
              "watermarkScansAndCollages": false,
              "customFuturePluginFlag": "keep_me_safe"
            }
        """.trimIndent()

        val result = SettingsMigrationEngine.migrateRawSettings(legacyJson)
        assertTrue(result.didMigrate)
        assertEquals(1, result.migratedFromVersion)
        assertEquals(SettingsMigrationEngine.CURRENT_SCHEMA_VERSION, result.settings.schemaVersion)
        assertEquals(ThemeMode.DARK, result.settings.themeMode)
        assertEquals(CompressionMode.STRONG, result.settings.defaultCompression)
        assertFalse(result.settings.askFileNameBeforeSaving)
        assertFalse(result.settings.watermarkScansAndCollages)
        assertFalse(result.settings.autoCheckUpdatesOnLaunch)
        assertTrue(result.settings.downloadUpdatesOnWifiOnly)

        val reEncoded = SettingsMigrationEngine.encodePreservingUnknownKeys(
            settings = result.settings.copy(autoCheckUpdatesOnLaunch = true),
            existingRawJson = result.migratedRawJson
        )
        assertTrue(reEncoded.contains("\"customFuturePluginFlag\":\"keep_me_safe\""))
        assertTrue(reEncoded.contains("\"autoCheckUpdatesOnLaunch\":true"))
    }
}
