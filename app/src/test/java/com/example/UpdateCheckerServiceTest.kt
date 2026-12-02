package com.example

import com.example.service.UpdateCheckerService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun extractApkAsset_selectsFirstValidApkAsset() {
        val rawJson = """
            {
              "tag_name": "v1.14",
              "assets": [
                {
                  "name": "checksums.txt",
                  "size": 128,
                  "browser_download_url": "https://github.com/uniqueprince02/Paperly/releases/download/v1.14/checksums.txt"
                },
                {
                  "name": "paperly-debug-build-15.apk",
                  "size": 24576000,
                  "browser_download_url": "https://github.com/uniqueprince02/Paperly/releases/download/v1.14/paperly-debug-build-15.apk"
                }
              ]
            }
        """.trimIndent()
        val asset = UpdateCheckerService.extractApkAssetFromRawJson(rawJson)
        assertEquals("paperly-debug-build-15.apk", asset?.fileName)
        assertEquals(24576000L, asset?.sizeBytes)
        assertEquals(
            "https://github.com/uniqueprince02/Paperly/releases/download/v1.14/paperly-debug-build-15.apk",
            asset?.downloadUrl
        )

        val noApkJson = """{"tag_name":"v1.14","assets":[{"name":"notes.txt","size":10,"browser_download_url":"https://example.com/notes.txt"}]}"""
        assertNull(UpdateCheckerService.extractApkAssetFromRawJson(noApkJson))
    }
}
