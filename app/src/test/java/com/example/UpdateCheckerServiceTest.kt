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
    fun isRemoteVersionHigher_enforcesStrictNumericVersionCodeOnly() {
        assertTrue(UpdateCheckerService.isRemoteVersionHigher(18, 17))
        assertTrue(UpdateCheckerService.isRemoteVersionHigher(11800, 18))
        assertFalse(UpdateCheckerService.isRemoteVersionHigher(18, 18))
        assertFalse(UpdateCheckerService.isRemoteVersionHigher(17, 18))
        assertFalse(UpdateCheckerService.isRemoteVersionHigher(null, 18))
        assertFalse(UpdateCheckerService.isRemoteVersionHigher(0, 18))

        // Tag/release names are ignored when numeric versionCode matches installed
        assertFalse(UpdateCheckerService.isRemoteVersionHigher(18, "v99.0.0", "Paperly v99", "1.17.0", 18))
    }

    @Test
    fun evaluateStableReleaseWithManifest_handlesUpgradesSameVersionMissingManifestAndPrerelease() {
        val stableRawJson =
            """{"tag_name":"v1.18.0","html_url":"https://github.com/uniqueprince02/Paperly/releases/tag/v1.18.0","published_at":"2026-12-04T10:00:00Z","prerelease":false,"draft":false}"""
        val upgradeManifest = com.example.service.UpdateManifest(
            versionName = "1.18.0",
            versionCode = 11800,
            apkUrl = "https://github.com/uniqueprince02/Paperly/releases/download/v1.18.0/paperly-1.18.0-11800.apk",
            sha256 = "b94d27b9934d3e08a52e52d7da7dabfac484efe37a5380ee9088f7ace2efcde9",
            sizeBytes = 24000000L,
            minAndroid = 24,
            notes = "- Fixed in-place updates"
        )
        val avail = UpdateCheckerService.evaluateStableReleaseFromRawJson(
            rawReleaseJson = stableRawJson,
            manifest = upgradeManifest,
            fallbackHtmlUrl = "https://github.com/uniqueprince02/Paperly/releases",
            apkAsset = null,
            resolvedSha256 = upgradeManifest.sha256,
            currentVersionName = "1.17.0",
            currentVersionCode = 18,
            androidApiLevel = 34
        )
        assertTrue(avail is com.example.service.UpdateCheckResult.Available)
        val availableResult = avail as com.example.service.UpdateCheckResult.Available
        assertEquals("1.18.0", availableResult.latestVersion)
        assertEquals(11800, availableResult.versionCode)

        // Installed app already matches remote versionCode (same update must NOT show after install)
        val sameCodeResult = UpdateCheckerService.evaluateStableReleaseFromRawJson(
            rawReleaseJson = stableRawJson,
            manifest = upgradeManifest,
            fallbackHtmlUrl = "https://github.com/uniqueprince02/Paperly/releases",
            apkAsset = null,
            resolvedSha256 = upgradeManifest.sha256,
            currentVersionName = "1.18.0",
            currentVersionCode = 11800,
            androidApiLevel = 34
        )
        assertTrue(sameCodeResult is com.example.service.UpdateCheckResult.NotAvailable)

        // Missing update.json (e.g. old debug-apk-build-20-1 release) must NOT prompt an update
        val debugTagRawJson =
            """{"tag_name":"debug-apk-build-20-1","name":"debug-apk-build-20-1","prerelease":false,"draft":false}"""
        val noManifestResult = UpdateCheckerService.evaluateStableReleaseFromRawJson(
            rawReleaseJson = debugTagRawJson,
            manifest = null,
            fallbackHtmlUrl = "https://github.com/uniqueprince02/Paperly/releases",
            apkAsset = null,
            resolvedSha256 = null,
            currentVersionName = "1.17.0",
            currentVersionCode = 18,
            androidApiLevel = 34
        )
        assertTrue(noManifestResult is com.example.service.UpdateCheckResult.NotAvailable)

        // Prerelease must be skipped
        val preRawJson =
            """{"tag_name":"v1.19.0-rc1","prerelease":true,"draft":false}"""
        val preResult = UpdateCheckerService.evaluateStableReleaseFromRawJson(
            rawReleaseJson = preRawJson,
            manifest = upgradeManifest.copy(versionCode = 11900, versionName = "1.19.0"),
            fallbackHtmlUrl = "https://github.com/uniqueprince02/Paperly/releases",
            apkAsset = null,
            resolvedSha256 = null,
            currentVersionName = "1.18.0",
            currentVersionCode = 11800,
            androidApiLevel = 34
        )
        assertTrue(preResult is com.example.service.UpdateCheckResult.NotAvailable)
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

    @Test
    fun extractApkArchiveSignerDigests_readsV2SigningBlockCertSha256() {
        val fakeCert = byteArrayOf(0x30, 0x82.toByte(), 0x01, 0x0A, 0x02, 0x01, 0x01, 0x7F)
        val expectedSha = java.security.MessageDigest.getInstance("SHA-256")
            .digest(fakeCert)
            .joinToString("") { "%02x".format(it) }

        fun lenPrefixed(bytes: ByteArray): ByteArray {
            val out = java.nio.ByteBuffer.allocate(4 + bytes.size).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            out.putInt(bytes.size)
            out.put(bytes)
            return out.array()
        }

        val certsSeq = lenPrefixed(lenPrefixed(fakeCert))
        val digestsSeq = ByteArray(0)
        val signedDataContent = lenPrefixed(digestsSeq) + certsSeq
        val signerBytes = lenPrefixed(lenPrefixed(signedDataContent))
        val v2SchemeValue = lenPrefixed(signerBytes)

        val pairLen = 4L + v2SchemeValue.size
        val pairsSize = 8 + pairLen.toInt()
        val blockSizeFieldValue = pairsSize + 24L // pairs + footer (8 size + 16 magic)
        val totalSigBlockSize = (8 + blockSizeFieldValue).toInt()
        val sigBlock = java.nio.ByteBuffer.allocate(totalSigBlockSize).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        sigBlock.putLong(blockSizeFieldValue)
        sigBlock.putLong(pairLen)
        sigBlock.putInt(0x7109871a)
        sigBlock.put(v2SchemeValue)
        sigBlock.putLong(blockSizeFieldValue)
        sigBlock.put("APK Sig Block 42".toByteArray(Charsets.US_ASCII))

        val prefixPadding = ByteArray(16)
        val cdOffset = prefixPadding.size + totalSigBlockSize
        val eocd = java.nio.ByteBuffer.allocate(22).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x06054b50)
            putShort(0)
            putShort(0)
            putShort(0)
            putShort(0)
            putInt(0)
            putInt(cdOffset)
            putShort(0)
        }.array()

        val tempApk = File.createTempFile("v2_sig_test", ".apk")
        try {
            tempApk.writeBytes(prefixPadding + sigBlock.array() + eocd)
            val digests = UpdateCheckerService.extractApkArchiveSignerDigests(tempApk)
            assertEquals(setOf(expectedSha), digests)
        } finally {
            tempApk.delete()
        }

        val localBuiltApk = listOf(
            File(".build-outputs/app-debug.apk"),
            File("../.build-outputs/app-debug.apk")
        ).firstOrNull { it.exists() }
        if (localBuiltApk != null) {
            val builtDigests = UpdateCheckerService.extractApkArchiveSignerDigests(localBuiltApk)
            assertTrue(
                builtDigests.contains("933008b706986f83e4e7f8e0e7e49f012b53774acc65acecd4b9cc769960c12c")
            )
        }
    }

    @Test
    fun parseGithubReleasesAtomXml_andExtractTagFromReleaseUrl_workWithoutApiRateLimits() {
        assertEquals(
            "v1.18.8",
            UpdateCheckerService.extractTagFromReleaseUrl("https://github.com/uniqueprince02/Paperly/releases/tag/v1.18.8")
        )
        assertNull(
            UpdateCheckerService.extractTagFromReleaseUrl("https://github.com/uniqueprince02/Paperly/releases")
        )

        val atomXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <id>tag:github.com,2008:Repository/999/v1.18.8</id>
                <updated>2026-12-08T05:10:00Z</updated>
                <link rel="alternate" type="text/html" href="https://github.com/uniqueprince02/Paperly/releases/tag/v1.18.8"/>
                <title>Paperly v1.18.8</title>
                <content type="html">&lt;ul&gt;&lt;li&gt;Dynamic wallpaper theme hero card&lt;/li&gt;&lt;li&gt;Rate-limit-free updater&lt;/li&gt;&lt;/ul&gt;</content>
              </entry>
            </feed>
        """.trimIndent()
        val entries = com.example.service.ReleaseChangelogCatalog.parseGithubReleasesAtomXml(atomXml)
        assertEquals(1, entries.size)
        assertEquals("1.18.8", entries[0].versionName)
        assertEquals("2026-12-08", entries[0].releaseDate)
        assertEquals(
            listOf("Dynamic wallpaper theme hero card", "Rate-limit-free updater"),
            entries[0].highlights
        )
    }
}
