package com.example.data

import com.example.model.CompressionMode
import com.example.model.DocType
import com.example.model.RecentFileItem
import com.example.model.ThemeMode
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

    @Test
    fun backupService_roundTripsPrefsStarsRecentsAndCounter() {
        val settingsObj = kotlinx.serialization.json.Json.parseToJsonElement(
            SettingsMigrationEngine.migrateRawSettings(null).migratedRawJson
        ).jsonObject

        val backup = PaperlySettingsBackup(
            backupFormatVersion = 1,
            appName = "Paperly",
            appPackage = "com.aistudio.paperly.k7m2xq",
            exportedAtMs = 1764800000000L,
            exportedFromVersionName = "1.16.0",
            exportedFromVersionCode = 17,
            settingsJson = settingsObj,
            pinnedQuickTools = listOf("MERGE", "SCAN"),
            favoriteDocIds = setOf("/storage/emulated/0/Download/Paperly12.pdf"),
            recentFiles = listOf(
                RecentFileItem(
                    name = "Paperly12.pdf",
                    sizeBytes = 42000L,
                    docType = DocType.PDF,
                    uriString = "file:///storage/emulated/0/Download/Paperly12.pdf"
                )
            ),
            fileSaveCounter = 12,
            githubRepo = "uniqueprince02/Paperly",
            hasSeenOnboardingTour = true
        )

        val encoded = SettingsBackupService.encodeBackup(backup)
        val decoded = SettingsBackupService.decodeAndValidateBackup(encoded).getOrThrow()

        assertEquals(12, decoded.fileSaveCounter)
        assertEquals(listOf("MERGE", "SCAN"), decoded.pinnedQuickTools)
        assertEquals(setOf("/storage/emulated/0/Download/Paperly12.pdf"), decoded.favoriteDocIds)
        assertEquals("Paperly12.pdf", decoded.recentFiles.first().name)
        assertEquals("1.16.0", decoded.exportedFromVersionName)
        assertEquals("2", decoded.settingsJson["schemaVersion"]?.jsonPrimitive?.content)

        assertTrue(SettingsBackupService.decodeAndValidateBackup("not json").isFailure)
    }
}
