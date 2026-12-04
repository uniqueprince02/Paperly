package com.example

import com.example.service.UpdateCheckerService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateCheckerServiceTest {

    @Test
    fun parseGithubOwnerRepo_handlesSlugAndUrls() {
        assertEquals("the-prathap" to "Paperly", UpdateCheckerService.parseGithubOwnerRepo("the-prathap/Paperly"))
        assertEquals(
            "the-prathap" to "Paperly",
            UpdateCheckerService.parseGithubOwnerRepo("https://github.com/the-prathap/Paperly/releases")
        )
        assertEquals(
            "the-prathap" to "Paperly",
            UpdateCheckerService.parseGithubOwnerRepo("https://github.com/the-prathap/Paperly.git")
        )
        assertEquals(
            "uniqueprince02" to "Paperly",
            UpdateCheckerService.parseGithubOwnerRepo("https://github.com/uniqueprince02/Paperly")
        )
        assertEquals(
            "uniqueprince02/Paperly",
            UpdateCheckerService.normalizeGithubRepoInput("https://github.com/uniqueprince02/Paperly")
        )
        assertNull(UpdateCheckerService.parseGithubOwnerRepo("invalid"))
    }

    @Test
    fun isRemoteNewer_comparesSemverAndBuildTags() {
        assertTrue(UpdateCheckerService.isRemoteNewer("v1.3", "Paperly 1.3", "1.2", 3))
        assertTrue(UpdateCheckerService.isRemoteNewer("1.2.1", "", "1.2", 3))
        assertFalse(UpdateCheckerService.isRemoteNewer("v1.2", "", "1.2", 3))
        assertFalse(UpdateCheckerService.isRemoteNewer("v1.1", "", "1.2", 3))

        assertTrue(UpdateCheckerService.isRemoteNewer("debug-apk-build-4-1", "Debug APK Build #4", "1.2", 3))
        assertFalse(UpdateCheckerService.isRemoteNewer("debug-apk-build-3-1", "Debug APK Build #3", "1.2", 3))
    }

    @Test
    fun isRemoteVersionHigher_enforcesStrictVersionCodeIncrease() {
        assertTrue(UpdateCheckerService.isRemoteVersionHigher(18, "v1.17.0", "", "1.16.0", 17))
        assertFalse(UpdateCheckerService.isRemoteVersionHigher(17, "v1.17.0", "", "1.16.0", 17))
        assertFalse(UpdateCheckerService.isRemoteVersionHigher(16, "v1.15", "", "1.16.0", 17))
    }

    @Test
    fun parseUpdateManifestAndSha256_extractsAndVerifiesChecksum() {
        val manifestJson = """
            {
              "versionName": "1.17.0",
              "versionCode": 18,
              "apkUrl": "https://github.com/uniqueprince02/Paperly/releases/download/v1.17.0/paperly-1.17.0-18.apk",
              "sha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
              "sizeBytes": 1234567,
              "minAndroid": 24,
              "notes": "Bug fixes",
              "mandatory": false
            }
        """.trimIndent()
        val manifest = UpdateCheckerService.parseUpdateManifestJson(manifestJson)
        assertNotNull(manifest)
        assertEquals("1.17.0", manifest?.versionName)
        assertEquals(18, manifest?.versionCode)
        assertEquals(1234567L, manifest?.sizeBytes)
        assertFalse(manifest?.mandatory ?: true)

        val shaFileContent = """
            0000000000000000000000000000000000000000000000000000000000000000  other.apk
            b94d27b9934d3e08a52e52d7da7dabfac484efe37a5380ee9088f7ace2efcde9  paperly-1.17.0-18.apk
        """.trimIndent()
        assertEquals(
            "b94d27b9934d3e08a52e52d7da7dabfac484efe37a5380ee9088f7ace2efcde9",
            UpdateCheckerService.parseSha256Text(shaFileContent, "paperly-1.17.0-18.apk")
        )

        val temp = File.createTempFile("paperly_sha_test", ".apk")
        try {
            temp.writeText("hello world", Charsets.UTF_8)
            assertTrue(
                UpdateCheckerService.verifyFileSha256(
                    temp,
                    "b94d27b9934d3e08a52e52d7da7dabfac484efe37a5380ee9088f7ace2efcde9"
                )
            )
            assertFalse(
                UpdateCheckerService.verifyFileSha256(
                    temp,
                    "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
                )
            )
        } finally {
            temp.delete()
        }
    }

    @Test
    fun extractApkAsset_selectsValidAssetsIncludingUpdateJsonAndSha256() {
        val rawJson = """
            {
              "tag_name": "v1.16.0",
              "assets": [
                {
                  "name": "update.json",
                  "size": 312,
                  "browser_download_url": "https://github.com/uniqueprince02/Paperly/releases/download/v1.16.0/update.json"
                },
                {
                  "name": "paperly-1.16.0-17.apk.sha256",
                  "size": 90,
                  "browser_download_url": "https://github.com/uniqueprince02/Paperly/releases/download/v1.16.0/paperly-1.16.0-17.apk.sha256"
                },
                {
                  "name": "paperly-1.16.0-17.apk",
                  "size": 24576000,
                  "browser_download_url": "https://github.com/uniqueprince02/Paperly/releases/download/v1.16.0/paperly-1.16.0-17.apk"
                }
              ]
            }
        """.trimIndent()
        val asset = UpdateCheckerService.extractApkAssetFromRawJson(rawJson)
        assertEquals("paperly-1.16.0-17.apk", asset?.fileName)
        assertEquals(24576000L, asset?.sizeBytes)
        assertNotNull(UpdateCheckerService.extractNamedAssetFromRawJson(rawJson, "update.json"))
        assertNotNull(UpdateCheckerService.extractSha256AssetFromRawJson(rawJson))

        val noApkJson = """{"tag_name":"v1.14","assets":[{"name":"notes.txt","size":10,"browser_download_url":"https://example.com/notes.txt"}]}"""
        assertNull(UpdateCheckerService.extractApkAssetFromRawJson(noApkJson))
    }
}
