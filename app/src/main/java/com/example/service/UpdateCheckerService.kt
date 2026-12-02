package com.example.service

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ApkReleaseAsset(
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

sealed interface UpdateCheckResult {
    data class Available(
        val latestVersion: String,
        val releaseUrl: String,
        val apkDownloadUrl: String? = null,
        val apkFileName: String? = null,
        val apkSizeBytes: Long? = null,
        val releaseNotes: String = ""
    ) : UpdateCheckResult

    data class NotAvailable(
        val message: String
    ) : UpdateCheckResult

    data class Error(
        val message: String
    ) : UpdateCheckResult
}

sealed interface ApkCompatibilityResult {
    data class CompatibleUpgrade(
        val versionName: String,
        val versionCode: Long
    ) : ApkCompatibilityResult

    data class AlreadyCurrentOrOlder(
        val versionName: String,
        val versionCode: Long
    ) : ApkCompatibilityResult

    data class SignatureMismatch(
        val message: String
    ) : ApkCompatibilityResult

    data class PackageMismatch(
        val archivePackageName: String
    ) : ApkCompatibilityResult

    data class InvalidApk(
        val message: String
    ) : ApkCompatibilityResult
}

object UpdateCheckerService {

    /**
     * Extracts "owner/repo" from either "owner/repo", "https://github.com/owner/repo",
     * or "https://github.com/owner/repo/releases".
     */
    fun parseGithubOwnerRepo(rawInput: String): Pair<String, String>? {
        val cleaned = rawInput.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .removePrefix("github.com/")
            .trim('/')
        val parts = cleaned.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val owner = parts[0].trim()
        val repo = parts[1].removeSuffix(".git").trim()
        if (owner.isBlank() || repo.isBlank()) return null
        return owner to repo
    }

    fun normalizeGithubRepoInput(rawInput: String): String? {
        val pair = parseGithubOwnerRepo(rawInput) ?: return null
        return "${pair.first}/${pair.second}"
    }

    suspend fun checkForUpdate(
        repoInput: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val parsed = parseGithubOwnerRepo(repoInput)
            ?: return@withContext UpdateCheckResult.NotAvailable("Update not available")

        val (owner, repo) = parsed
        val releasesFallbackUrl = "https://github.com/$owner/$repo/releases"

        val releaseJson = fetchJson("https://api.github.com/repos/$owner/$repo/releases/latest")
            ?: fetchFirstReleaseFromList("https://api.github.com/repos/$owner/$repo/releases?per_page=1")

        if (releaseJson == null) {
            return@withContext UpdateCheckResult.NotAvailable(
                "No updates available (v$currentVersionName)"
            )
        }

        if (releaseJson.optBoolean("draft", false)) {
            return@withContext UpdateCheckResult.NotAvailable(
                "No updates available (v$currentVersionName)"
            )
        }

        val tagName = releaseJson.optString("tag_name", "").trim()
        val releaseName = releaseJson.optString("name", "").trim()
        val htmlUrl = releaseJson.optString("html_url", "").ifBlank { releasesFallbackUrl }
        val bodyNotes = releaseJson.optString("body", "").trim()
        val apkAsset = extractApkAsset(releaseJson)

        if (isRemoteNewer(tagName, releaseName, currentVersionName, currentVersionCode)) {
            val displayLabel = tagName.ifBlank { releaseName.ifBlank { "New Release" } }
            UpdateCheckResult.Available(
                latestVersion = displayLabel,
                releaseUrl = htmlUrl,
                apkDownloadUrl = apkAsset?.downloadUrl,
                apkFileName = apkAsset?.fileName,
                apkSizeBytes = apkAsset?.sizeBytes?.takeIf { it > 0L },
                releaseNotes = bodyNotes
            )
        } else {
            UpdateCheckResult.NotAvailable("Not available — you're on the latest version (v$currentVersionName)")
        }
    }

    /**
     * Parses the first valid downloadable .apk asset from a GitHub Release JSON object.
     */
    fun extractApkAsset(releaseJson: JSONObject): ApkReleaseAsset? {
        return extractApkAssetFromRawJson(releaseJson.toString())
    }

    /**
     * Pure-Kotlin parser for GitHub Release assets so APK metadata extraction works cleanly on JVM and Android.
     */
    fun extractApkAssetFromRawJson(rawReleaseJson: String): ApkReleaseAsset? {
        if (rawReleaseJson.isBlank()) return null
        val root = runCatching { Json.parseToJsonElement(rawReleaseJson).jsonObject }.getOrNull() ?: return null
        val assets = runCatching { root["assets"]?.jsonArray }.getOrNull() ?: return null
        for (item in assets) {
            val obj = runCatching { item.jsonObject }.getOrNull() ?: continue
            val name = runCatching { obj["name"]?.jsonPrimitive?.content?.trim() }.getOrNull().orEmpty()
            val url = runCatching { obj["browser_download_url"]?.jsonPrimitive?.content?.trim() }.getOrNull().orEmpty()
            val size = runCatching { obj["size"]?.jsonPrimitive?.longOrNull }.getOrNull() ?: -1L
            if (name.endsWith(".apk", ignoreCase = true) &&
                (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true))
            ) {
                return ApkReleaseAsset(
                    fileName = name,
                    downloadUrl = url,
                    sizeBytes = size
                )
            }
        }
        return null
    }

    /**
     * Downloads an APK asset cleanly into [destFile] via an atomic temp file, following GitHub CDN redirects.
     */
    suspend fun downloadApkToFile(
        apkUrl: String,
        destFile: File,
        expectedSizeBytes: Long? = null,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        destFile.parentFile?.let { dir ->
            if (!dir.exists()) dir.mkdirs()
            // Remove older cached APK updates so cache stays tidy
            dir.listFiles()?.forEach { old ->
                if (old.isFile && (old.name.endsWith(".apk") || old.name.endsWith(".tmp"))) {
                    runCatching { old.delete() }
                }
            }
        }

        val tmpFile = File(destFile.parentFile, "${destFile.name}.tmp")
        if (tmpFile.exists()) tmpFile.delete()

        var currentUrl = apkUrl
        var redirects = 0
        var conn: HttpURLConnection? = null

        try {
            while (true) {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 30000
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("User-Agent", "Paperly-Android")
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val next = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Redirect missing Location header (HTTP $code)")
                    conn.disconnect()
                    conn = null
                    currentUrl = URL(URL(currentUrl), next).toString()
                    redirects++
                    if (redirects > 6) {
                        throw IllegalStateException("Too many redirects downloading update")
                    }
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Download failed with HTTP $code")
                }
                break
            }

            val activeConn = checkNotNull(conn) { "No download connection established" }
            val headerLength = activeConn.contentLengthLong.takeIf { it > 0L }
            val totalBytes = headerLength ?: expectedSizeBytes ?: -1L

            activeConn.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var lastReportTime = 0L
                    onProgress(0L, totalBytes)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportTime >= 90L || downloaded == totalBytes) {
                            lastReportTime = now
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                    onProgress(downloaded, totalBytes)
                }
            }

            if (!tmpFile.exists() || tmpFile.length() < 64 * 1024L) {
                throw IllegalStateException("Downloaded APK is incomplete or empty.")
            }

            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }
            destFile
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Verifies package name, version progression, and signing certificate continuity against the
     * currently installed app so we know before launching the system installer whether an in-place
     * upgrade (keeping all app data) will succeed cleanly.
     */
    fun inspectApkCompatibility(context: Context, apkFile: File): ApkCompatibilityResult {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) {
            return ApkCompatibilityResult.InvalidApk("Downloaded APK file could not be read.")
        }

        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

        val archiveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            }
        }.getOrNull() ?: return ApkCompatibilityResult.InvalidApk("The downloaded file is not a valid Android APK.")

        val archivePkg = archiveInfo.packageName.orEmpty()
        if (archivePkg != context.packageName) {
            return ApkCompatibilityResult.PackageMismatch(archivePkg)
        }

        val installedInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, flags)
            }
        }.getOrNull()

        val archiveVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
        val archiveVersionName = archiveInfo.versionName ?: archiveVersionCode.toString()

        if (installedInfo != null) {
            val installedCerts = extractSignerDigests(installedInfo)
            val archiveCerts = extractSignerDigests(archiveInfo)
            if (installedCerts.isNotEmpty() && archiveCerts.isNotEmpty() &&
                installedCerts.intersect(archiveCerts).isEmpty()
            ) {
                return ApkCompatibilityResult.SignatureMismatch(
                    "Your currently installed Paperly build was signed with a different temporary key than this release. " +
                        "Installing over it would be blocked by Android until the older build is removed once — all future updates with this keystore will upgrade automatically without uninstalling."
                )
            }

            val installedVersionCode = PackageInfoCompat.getLongVersionCode(installedInfo)
            if (archiveVersionCode < installedVersionCode) {
                return ApkCompatibilityResult.AlreadyCurrentOrOlder(
                    versionName = archiveVersionName,
                    versionCode = archiveVersionCode
                )
            }
        }

        return ApkCompatibilityResult.CompatibleUpgrade(
            versionName = archiveVersionName,
            versionCode = archiveVersionCode
        )
    }

    private fun extractSignerDigests(pkgInfo: PackageInfo): Set<String> {
        val rawSignatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return emptySet()
            val list = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            list?.map { it.toByteArray() } ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.map { it.toByteArray() } ?: emptyList()
        }

        if (rawSignatures.isEmpty()) return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return rawSignatures.map { bytes ->
            md.reset()
            md.digest(bytes).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun isRemoteNewer(
        tagName: String,
        releaseName: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): Boolean {
        val remoteSemver = extractSemver(tagName) ?: extractSemver(releaseName)
        val localSemver = extractSemver(currentVersionName)
        if (remoteSemver != null && localSemver != null) {
            return compareVersionLists(remoteSemver, localSemver) > 0
        }

        // Fallback for CI workflow tags like "debug-apk-build-<runNumber>-<attempt>"
        val buildRegex = Regex("""(?:debug-apk-build-|build[-_#]?)(\d+)""", RegexOption.IGNORE_CASE)
        val remoteBuild = buildRegex.find(tagName)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: buildRegex.find(releaseName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (remoteBuild != null) {
            return remoteBuild > currentVersionCode
        }
        return false
    }

    internal fun extractSemver(raw: String): List<Int>? {
        val match = Regex("""v?(\d+(?:\.\d+)+)""", RegexOption.IGNORE_CASE).find(raw.trim()) ?: return null
        return match.groupValues[1].split('.').mapNotNull { it.toIntOrNull() }.takeIf { it.isNotEmpty() }
    }

    private fun compareVersionLists(remote: List<Int>, local: List<Int>): Int {
        val maxLen = maxOf(remote.size, local.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val l = local.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    private fun fetchJson(urlString: String): JSONObject? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 9000
            readTimeout = 9000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Paperly-Android")
        }
        return try {
            val code = conn.responseCode
            if (code in 200..299) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(body)
            } else if (code == 404) {
                null
            } else {
                throw IllegalStateException("GitHub returned HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchFirstReleaseFromList(urlString: String): JSONObject? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 9000
            readTimeout = 9000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Paperly-Android")
        }
        return try {
            val code = conn.responseCode
            if (code in 200..299) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                if (arr.length() > 0) arr.optJSONObject(0) else null
            } else if (code == 404) {
                null
            } else {
                throw IllegalStateException("GitHub returned HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }
}
