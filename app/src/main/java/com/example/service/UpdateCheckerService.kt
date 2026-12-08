package com.example.service

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.jar.JarFile
import kotlin.coroutines.coroutineContext

data class ApkReleaseAsset(
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

@Serializable
data class UpdateManifest(
    val versionName: String,
    val versionCode: Int,
    val apkUrl: String,
    val sha256: String = "",
    val sizeBytes: Long = -1L,
    val minAndroid: Int = 24,
    val notes: String = "",
    val mandatory: Boolean = false
)

@Serializable
data class PendingUpdateDownload(
    val versionName: String,
    val versionCode: Int = 0,
    val releaseUrl: String,
    val apkUrl: String,
    val apkFileName: String,
    val destPath: String,
    val sha256: String = "",
    val totalBytes: Long = -1L,
    val releaseNotes: String = "",
    val releaseDate: String = "",
    val mandatory: Boolean = false
)

@Serializable
data class ReleaseChangelogEntry(
    val versionName: String,
    val title: String = "",
    val releaseDate: String = "",
    val releaseUrl: String = "",
    val highlights: List<String> = emptyList(),
    val isAvailableUpdate: Boolean = false
)

enum class UpdateErrorKind {
    OFFLINE,
    RATE_LIMITED,
    SERVER_ERROR,
    INSUFFICIENT_STORAGE,
    CORRUPTED_DOWNLOAD,
    PERMISSION_NEEDED,
    SIGNATURE_MISMATCH,
    NETWORK_OR_UNKNOWN
}

class CorruptedDownloadException(message: String) : IllegalStateException(message)
class InsufficientStorageException(message: String) : IllegalStateException(message)

sealed interface UpdateCheckResult {
    data class Available(
        val latestVersion: String,
        val releaseUrl: String,
        val apkDownloadUrl: String? = null,
        val apkFileName: String? = null,
        val apkSizeBytes: Long? = null,
        val releaseNotes: String = "",
        val versionCode: Int? = null,
        val sha256: String? = null,
        val minAndroid: Int = 24,
        val releaseDate: String = "",
        val mandatory: Boolean = false,
        val fromCache: Boolean = false,
        val etag: String? = null,
        val rawReleaseJson: String? = null
    ) : UpdateCheckResult

    data class NotAvailable(
        val message: String,
        val etag: String? = null,
        val rawReleaseJson: String? = null
    ) : UpdateCheckResult

    data class Error(
        val message: String,
        val kind: UpdateErrorKind = UpdateErrorKind.NETWORK_OR_UNKNOWN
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

    private val json = Json {
        ignoreUnknownKeys = true
    }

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

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun isMeteredConnection(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return cm.isActiveNetworkMetered
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        ) {
            return false
        }
        return cm.isActiveNetworkMetered || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    fun resolveUpdatesDirectory(context: Context): File {
        val externalUpdates = runCatching { context.getExternalFilesDir("updates") }.getOrNull()
        val chosen = externalUpdates ?: File(context.filesDir, "updates")
        if (!chosen.exists()) chosen.mkdirs()
        return chosen
    }

    fun hasEnoughStorageForApk(targetDir: File, apkSizeBytes: Long): Boolean {
        if (!targetDir.exists()) targetDir.mkdirs()
        val requiredBytes = if (apkSizeBytes > 0L) {
            apkSizeBytes * 2L
        } else {
            32L * 1024L * 1024L
        }
        val availableBytes = runCatching {
            StatFs(targetDir.absolutePath).availableBytes
        }.getOrDefault(Long.MAX_VALUE)
        return availableBytes >= requiredBytes
    }

    fun cleanupOldUpdates(
        context: Context,
        keepFilePath: String? = null,
        maxAgeDays: Long = 7L
    ) {
        val cutoffMs = if (maxAgeDays <= 0L) Long.MAX_VALUE else {
            System.currentTimeMillis() - TimeUnit.DAYS.toMillis(maxAgeDays)
        }
        val dirs = listOfNotNull(
            runCatching { context.getExternalFilesDir("updates") }.getOrNull(),
            File(context.filesDir, "updates"),
            File(context.cacheDir, "updates")
        )
        dirs.forEach { dir ->
            if (!dir.exists() || !dir.isDirectory) return@forEach
            dir.listFiles()?.forEach { file ->
                if (keepFilePath != null && file.absolutePath == keepFilePath) return@forEach
                val isUpdateFile = file.name.endsWith(".apk", ignoreCase = true) ||
                    file.name.endsWith(".part", ignoreCase = true) ||
                    file.name.endsWith(".tmp", ignoreCase = true)
                if (file.isFile && isUpdateFile && (maxAgeDays <= 0L || file.lastModified() < cutoffMs)) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    suspend fun checkForUpdate(
        repoInput: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): UpdateCheckResult = checkForUpdateWithCaching(
        context = null,
        repoInput = repoInput,
        currentVersionName = currentVersionName,
        currentVersionCode = currentVersionCode,
        cachedEtag = null,
        cachedReleaseJson = null
    )

    suspend fun checkForUpdateWithCaching(
        context: Context?,
        repoInput: String,
        currentVersionName: String,
        currentVersionCode: Int,
        cachedEtag: String? = null,
        cachedReleaseJson: String? = null,
        androidApiLevel: Int = Build.VERSION.SDK_INT
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (context != null && !isOnline(context)) {
            return@withContext UpdateCheckResult.Error(
                message = "You're offline. Updates need internet once.",
                kind = UpdateErrorKind.OFFLINE
            )
        }

        val parsed = parseGithubOwnerRepo(repoInput)
            ?: return@withContext UpdateCheckResult.NotAvailable("Update not available")

        val (owner, repo) = parsed
        val releasesFallbackUrl = "https://github.com/$owner/$repo/releases"
        val latestUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"

        val cleanLocalVersion = currentVersionName.trim().removePrefix("v").removePrefix("V")
        val fetchResult = try {
            fetchReleaseJsonWithEtag(latestUrl, cachedEtag)
        } catch (_: RateLimitedException) {
            return@withContext checkViaGithubWebFallback(
                context = context,
                owner = owner,
                repo = repo,
                cleanLocalVersion = cleanLocalVersion,
                currentVersionCode = currentVersionCode,
                androidApiLevel = androidApiLevel
            )
        } catch (err: IOException) {
            return@withContext UpdateCheckResult.Error(
                message = if (context != null && !isOnline(context)) {
                    "You're offline. Updates need internet once."
                } else {
                    "Could not reach update server. Check your connection and retry."
                },
                kind = UpdateErrorKind.OFFLINE
            )
        } catch (err: Exception) {
            val webResult = runCatching {
                checkViaGithubWebFallback(
                    context = context,
                    owner = owner,
                    repo = repo,
                    cleanLocalVersion = cleanLocalVersion,
                    currentVersionCode = currentVersionCode,
                    androidApiLevel = androidApiLevel
                )
            }.getOrNull()
            if (webResult != null && webResult !is UpdateCheckResult.Error) {
                return@withContext webResult
            }
            return@withContext UpdateCheckResult.Error(
                message = err.message ?: "Unable to check for updates right now.",
                kind = UpdateErrorKind.SERVER_ERROR
            )
        }

        var responseEtag = fetchResult.etag
        var usedCache = false
        val releaseJson: JSONObject? = when {
            fetchResult.notModified && !cachedReleaseJson.isNullOrBlank() -> {
                usedCache = true
                runCatching { JSONObject(cachedReleaseJson) }.getOrNull()
            }
            fetchResult.json != null -> fetchResult.json
            else -> null
        }

        if (releaseJson == null) {
            return@withContext UpdateCheckResult.NotAvailable(
                message = "You have the latest version (v$cleanLocalVersion)",
                etag = responseEtag,
                rawReleaseJson = null
            )
        }

        if (releaseJson.optBoolean("draft", false) || releaseJson.optBoolean("prerelease", false)) {
            return@withContext UpdateCheckResult.NotAvailable(
                message = "You have the latest version (v$cleanLocalVersion)",
                etag = responseEtag,
                rawReleaseJson = releaseJson.toString()
            )
        }

        val rawReleaseString = releaseJson.toString()
        val manifestAsset = extractNamedAssetFromRawJson(rawReleaseString, "update.json")
        val manifest = manifestAsset?.let { asset ->
            runCatching { fetchTextFromUrl(asset.downloadUrl) }
                .getOrNull()
                ?.let { parseUpdateManifestJson(it) }
        }

        val apkAsset = extractApkAssetFromRawJson(rawReleaseString)
        val shaAsset = extractSha256AssetFromRawJson(rawReleaseString)

        val resolvedSha256 = manifest?.sha256?.trim()?.lowercase()?.takeIf { isValidSha256Hex(it) }
            ?: shaAsset?.let { asset ->
                val rawSha = runCatching { fetchTextFromUrl(asset.downloadUrl) }.getOrNull()
                if (!rawSha.isNullOrBlank()) {
                    parseSha256Text(rawSha, apkAsset?.fileName)
                } else {
                    null
                }
            }

        evaluateStableReleaseWithManifest(
            releaseJson = releaseJson,
            manifest = manifest,
            fallbackHtmlUrl = releasesFallbackUrl,
            apkAsset = apkAsset,
            resolvedSha256 = resolvedSha256,
            currentVersionName = cleanLocalVersion,
            currentVersionCode = currentVersionCode,
            androidApiLevel = androidApiLevel,
            usedCache = usedCache,
            responseEtag = responseEtag
        )
    }

    /**
     * Evaluates a stable GitHub Release strictly using its parsed [UpdateManifest] (`update.json`)
     * and numeric [versionCode]. Missing or invalid manifest data is treated as "You have the latest version".
     */
    fun evaluateStableReleaseWithManifest(
        releaseJson: JSONObject,
        manifest: UpdateManifest?,
        fallbackHtmlUrl: String,
        apkAsset: ApkReleaseAsset?,
        resolvedSha256: String?,
        currentVersionName: String,
        currentVersionCode: Int,
        androidApiLevel: Int = Build.VERSION.SDK_INT,
        usedCache: Boolean = false,
        responseEtag: String? = null
    ): UpdateCheckResult = evaluateStableReleaseFromRawJson(
        rawReleaseJson = releaseJson.toString(),
        manifest = manifest,
        fallbackHtmlUrl = fallbackHtmlUrl,
        apkAsset = apkAsset,
        resolvedSha256 = resolvedSha256,
        currentVersionName = currentVersionName,
        currentVersionCode = currentVersionCode,
        androidApiLevel = androidApiLevel,
        usedCache = usedCache,
        responseEtag = responseEtag
    )

    fun evaluateStableReleaseFromRawJson(
        rawReleaseJson: String,
        manifest: UpdateManifest?,
        fallbackHtmlUrl: String,
        apkAsset: ApkReleaseAsset?,
        resolvedSha256: String?,
        currentVersionName: String,
        currentVersionCode: Int,
        androidApiLevel: Int = 24,
        usedCache: Boolean = false,
        responseEtag: String? = null
    ): UpdateCheckResult {
        val cleanLocalVersion = currentVersionName.trim().removePrefix("v").removePrefix("V")
        val root = runCatching { Json.parseToJsonElement(rawReleaseJson).jsonObject }.getOrNull()
        val isDraft = runCatching { root?.get("draft")?.jsonPrimitive?.booleanOrNull }.getOrNull() ?: false
        val isPrerelease = runCatching { root?.get("prerelease")?.jsonPrimitive?.booleanOrNull }.getOrNull() ?: false
        if (root == null || isDraft || isPrerelease) {
            return UpdateCheckResult.NotAvailable(
                message = "You have the latest version (v$cleanLocalVersion)",
                etag = responseEtag,
                rawReleaseJson = rawReleaseJson
            )
        }

        if (manifest == null || manifest.versionCode <= 0 || manifest.versionName.isBlank() || manifest.apkUrl.isBlank()) {
            return UpdateCheckResult.NotAvailable(
                message = "You have the latest version (v$cleanLocalVersion)",
                etag = responseEtag,
                rawReleaseJson = rawReleaseJson
            )
        }

        if (androidApiLevel < manifest.minAndroid) {
            return UpdateCheckResult.NotAvailable(
                message = "Newest release requires Android API ${manifest.minAndroid}+",
                etag = responseEtag,
                rawReleaseJson = rawReleaseJson
            )
        }

        if (!isRemoteVersionHigher(remoteVersionCode = manifest.versionCode, currentVersionCode = currentVersionCode)) {
            return UpdateCheckResult.NotAvailable(
                message = "You have the latest version (v$cleanLocalVersion)",
                etag = responseEtag,
                rawReleaseJson = rawReleaseJson
            )
        }

        val htmlUrl = runCatching { root["html_url"]?.jsonPrimitive?.content?.trim() }.getOrNull()
            .orEmpty().ifBlank { fallbackHtmlUrl }
        val publishedAt = runCatching { root["published_at"]?.jsonPrimitive?.content?.trim() }.getOrNull().orEmpty()
        val bodyNotes = runCatching { root["body"]?.jsonPrimitive?.content?.trim() }.getOrNull().orEmpty()
        val cleanRemoteVersion = manifest.versionName.trim().removePrefix("v").removePrefix("V")
        val effectiveApkFileName = apkAsset?.fileName
            ?: manifest.apkUrl.substringAfterLast('/').substringBefore('?').takeIf { it.endsWith(".apk", true) }
        val effectiveSizeBytes = manifest.sizeBytes.takeIf { it > 0L } ?: apkAsset?.sizeBytes?.takeIf { it > 0L }
        val effectiveNotes = manifest.notes.takeIf { it.isNotBlank() } ?: bodyNotes

        return UpdateCheckResult.Available(
            latestVersion = cleanRemoteVersion,
            releaseUrl = htmlUrl,
            apkDownloadUrl = manifest.apkUrl,
            apkFileName = effectiveApkFileName,
            apkSizeBytes = effectiveSizeBytes,
            releaseNotes = effectiveNotes,
            versionCode = manifest.versionCode,
            sha256 = resolvedSha256,
            minAndroid = manifest.minAndroid,
            releaseDate = formatReleaseDate(publishedAt),
            mandatory = manifest.mandatory,
            fromCache = usedCache,
            etag = responseEtag,
            rawReleaseJson = rawReleaseJson
        )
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
        return findReleaseAsset(rawReleaseJson) { name ->
            name.endsWith(".apk", ignoreCase = true)
        }
    }

    fun extractNamedAssetFromRawJson(rawReleaseJson: String, targetName: String): ApkReleaseAsset? {
        return findReleaseAsset(rawReleaseJson) { name ->
            name.equals(targetName, ignoreCase = true)
        }
    }

    fun extractSha256AssetFromRawJson(rawReleaseJson: String): ApkReleaseAsset? {
        return findReleaseAsset(rawReleaseJson) { name ->
            name.endsWith(".sha256", ignoreCase = true) || name.equals("checksums.txt", ignoreCase = true)
        }
    }

    private inline fun findReleaseAsset(
        rawReleaseJson: String,
        predicate: (String) -> Boolean
    ): ApkReleaseAsset? {
        if (rawReleaseJson.isBlank()) return null
        val root = runCatching { Json.parseToJsonElement(rawReleaseJson).jsonObject }.getOrNull() ?: return null
        val assets = runCatching { root["assets"]?.jsonArray }.getOrNull() ?: return null
        for (item in assets) {
            val obj = runCatching { item.jsonObject }.getOrNull() ?: continue
            val name = runCatching { obj["name"]?.jsonPrimitive?.content?.trim() }.getOrNull().orEmpty()
            val url = runCatching { obj["browser_download_url"]?.jsonPrimitive?.content?.trim() }.getOrNull().orEmpty()
            val size = runCatching { obj["size"]?.jsonPrimitive?.longOrNull }.getOrNull() ?: -1L
            if (predicate(name) &&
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

    fun parseUpdateManifestJson(rawJson: String): UpdateManifest? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            val versionName = obj["versionName"]?.jsonPrimitive?.content?.trim().orEmpty()
            val versionCode = obj["versionCode"]?.jsonPrimitive?.intOrNull ?: 0
            val apkUrl = obj["apkUrl"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (versionName.isBlank() || versionCode <= 0 || apkUrl.isBlank()) return null
            UpdateManifest(
                versionName = versionName,
                versionCode = versionCode,
                apkUrl = apkUrl,
                sha256 = obj["sha256"]?.jsonPrimitive?.content?.trim().orEmpty(),
                sizeBytes = obj["sizeBytes"]?.jsonPrimitive?.longOrNull ?: -1L,
                minAndroid = obj["minAndroid"]?.jsonPrimitive?.intOrNull ?: 24,
                notes = obj["notes"]?.jsonPrimitive?.content?.trim().orEmpty(),
                mandatory = obj["mandatory"]?.jsonPrimitive?.booleanOrNull ?: false
            )
        }.getOrNull()
    }

    fun parseSha256Text(rawText: String, expectedFileName: String? = null): String? {
        val lines = rawText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toList()
        if (lines.isEmpty()) return null

        val regex = Regex("""\b([a-fA-F0-9]{64})\b""")
        if (!expectedFileName.isNullOrBlank()) {
            val matchingLine = lines.firstOrNull { line ->
                line.contains(expectedFileName, ignoreCase = true) && regex.containsMatchIn(line)
            }
            if (matchingLine != null) {
                return regex.find(matchingLine)?.groupValues?.getOrNull(1)?.lowercase()
            }
        }
        return lines.firstNotNullOfOrNull { line ->
            regex.find(line)?.groupValues?.getOrNull(1)?.lowercase()
        }
    }

    fun isValidSha256Hex(value: String): Boolean {
        return Regex("""^[a-fA-F0-9]{64}$""").matches(value.trim())
    }

    fun computeFileSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = fis.read(buf)
                if (read == -1) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifyFileSha256(file: File, expectedSha256: String?): Boolean {
        if (!file.exists() || !file.isFile) return false
        val normalized = expectedSha256?.trim()?.lowercase().orEmpty()
        if (normalized.isBlank()) return true
        if (!isValidSha256Hex(normalized)) return false
        return computeFileSha256(file).equals(normalized, ignoreCase = true)
    }

    /**
     * Backward-compatible download entry point delegating to resumable download + optional SHA-256 check.
     */
    suspend fun downloadApkToFile(
        apkUrl: String,
        destFile: File,
        expectedSizeBytes: Long? = null,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File = downloadApkResumable(
        apkUrl = apkUrl,
        destFile = destFile,
        expectedSizeBytes = expectedSizeBytes,
        expectedSha256 = null,
        allowResume = false,
        onProgress = { downloaded, total, _ -> onProgress(downloaded, total) }
    )

    /**
     * Resumable APK downloader using `.part` files + HTTP Range headers + SHA-256 verification.
     * Note: On coroutine cancellation (e.g., user Pause), keeps `.part` intact for future resume.
     */
    suspend fun downloadApkResumable(
        apkUrl: String,
        destFile: File,
        expectedSizeBytes: Long? = null,
        expectedSha256: String? = null,
        allowResume: Boolean = true,
        onProgress: (downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val dir = destFile.parentFile?.also { if (!it.exists()) it.mkdirs() }
        if (dir != null && !hasEnoughStorageForApk(dir, expectedSizeBytes ?: -1L)) {
            throw InsufficientStorageException(
                "Not enough storage space to download this update safely (requires at least 2x APK size)."
            )
        }

        val partFile = File(destFile.parentFile, "${destFile.name}.part")
        if (!allowResume && partFile.exists()) {
            partFile.delete()
        }

        // Remove unrelated stale .apk / .tmp files in the directory while keeping current .part
        dir?.listFiles()?.forEach { old ->
            if (old.isFile &&
                old.absolutePath != partFile.absolutePath &&
                old.absolutePath != destFile.absolutePath &&
                (old.name.endsWith(".apk", true) || old.name.endsWith(".tmp", true) || old.name.endsWith(".part", true))
            ) {
                runCatching { old.delete() }
            }
        }

        val resumeOffset = if (allowResume && partFile.exists() && partFile.length() > 0L) {
            partFile.length()
        } else {
            0L
        }

        // If the previous attempt already finished writing the exact expected file size, verify immediately
        if (resumeOffset > 64 * 1024L && expectedSizeBytes != null && expectedSizeBytes > 0L && resumeOffset == expectedSizeBytes) {
            if (!expectedSha256.isNullOrBlank() && !verifyFileSha256(partFile, expectedSha256)) {
                runCatching { partFile.delete() }
                throw CorruptedDownloadException("Download corrupted, retry")
            }
            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
            onProgress(destFile.length(), destFile.length(), 0L)
            return@withContext destFile
        }

        var currentUrl = apkUrl
        var redirects = 0
        var conn: HttpURLConnection? = null
        var appendedMode = false
        var startBytes = 0L

        try {
            while (true) {
                coroutineContext.ensureActive()
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 30000
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("User-Agent", "Paperly-Android")
                    if (resumeOffset > 0L) {
                        setRequestProperty("Range", "bytes=$resumeOffset-")
                    }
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
                if (code == 206 && resumeOffset > 0L) {
                    appendedMode = true
                    startBytes = resumeOffset
                    break
                }
                if (code == 416 && resumeOffset > 64 * 1024L) {
                    // Server says range starts at or past EOF -> verify existing .part
                    conn.disconnect()
                    conn = null
                    if (!expectedSha256.isNullOrBlank() && !verifyFileSha256(partFile, expectedSha256)) {
                        runCatching { partFile.delete() }
                        throw CorruptedDownloadException("Download corrupted, retry")
                    }
                    if (destFile.exists()) destFile.delete()
                    if (!partFile.renameTo(destFile)) {
                        partFile.copyTo(destFile, overwrite = true)
                        partFile.delete()
                    }
                    onProgress(destFile.length(), destFile.length(), 0L)
                    return@withContext destFile
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Download failed with HTTP $code")
                }
                appendedMode = false
                startBytes = 0L
                break
            }

            val activeConn = checkNotNull(conn) { "No download connection established" }
            val headerLen = activeConn.contentLengthLong.takeIf { it > 0L }
            val totalBytes = when {
                appendedMode && headerLen != null -> startBytes + headerLen
                headerLen != null -> headerLen
                else -> expectedSizeBytes ?: -1L
            }

            if (dir != null && totalBytes > 0L && !hasEnoughStorageForApk(dir, totalBytes - startBytes)) {
                throw InsufficientStorageException(
                    "Not enough free space to download this update."
                )
            }

            activeConn.inputStream.use { input ->
                FileOutputStream(partFile, appendedMode).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = startBytes
                    var windowBytes = 0L
                    var windowStartMs = System.currentTimeMillis()
                    var lastReportTime = 0L
                    var smoothedSpeed = 0L

                    onProgress(downloaded, totalBytes, 0L)

                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        windowBytes += read

                        val now = System.currentTimeMillis()
                        val elapsedMs = now - windowStartMs
                        if (elapsedMs >= 250L) {
                            val instantSpeed = (windowBytes * 1000L) / elapsedMs.coerceAtLeast(1L)
                            smoothedSpeed = if (smoothedSpeed == 0L) {
                                instantSpeed
                            } else {
                                ((smoothedSpeed * 6L) + (instantSpeed * 4L)) / 10L
                            }
                            windowBytes = 0L
                            windowStartMs = now
                        }
                        if (now - lastReportTime >= 90L || downloaded == totalBytes) {
                            lastReportTime = now
                            onProgress(downloaded, totalBytes, smoothedSpeed)
                        }
                    }
                    output.flush()
                    onProgress(downloaded, totalBytes, smoothedSpeed)
                }
            }

            if (!partFile.exists() || partFile.length() < 64 * 1024L) {
                runCatching { partFile.delete() }
                throw IllegalStateException("Downloaded APK is incomplete or empty.")
            }

            if (!expectedSha256.isNullOrBlank()) {
                val validHash = verifyFileSha256(partFile, expectedSha256)
                if (!validHash) {
                    runCatching { partFile.delete() }
                    runCatching { destFile.delete() }
                    throw CorruptedDownloadException("Download corrupted, retry")
                }
            }

            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
            destFile
        } catch (ce: kotlinx.coroutines.CancellationException) {
            // Preserve .part file on Pause / cancellation so HTTP Range resume picks up where it left off
            throw ce
        } catch (t: Throwable) {
            if (t is CorruptedDownloadException) {
                runCatching { partFile.delete() }
                runCatching { destFile.delete() }
            }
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
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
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
            val archiveCerts = extractSignerDigests(archiveInfo).ifEmpty {
                extractApkArchiveSignerDigests(apkFile)
            }
            if (installedCerts.isNotEmpty() && archiveCerts.isNotEmpty() &&
                installedCerts.intersect(archiveCerts).isEmpty()
            ) {
                return ApkCompatibilityResult.SignatureMismatch(
                    "This update was signed with a different key, so Android cannot update over the installed app. " +
                        "Uninstall Paperly once, then install this version. Future updates will install normally."
                )
            }

            val installedVersionCode = PackageInfoCompat.getLongVersionCode(installedInfo)
            if (archiveVersionCode <= installedVersionCode) {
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

    fun extractSignerDigests(pkgInfo: PackageInfo): Set<String> {
        val rawSignatures = mutableListOf<ByteArray>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo
            if (signingInfo != null) {
                val list = if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
                list?.forEach { rawSignatures.add(it.toByteArray()) }
            }
        }
        if (rawSignatures.isEmpty()) {
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.forEach { rawSignatures.add(it.toByteArray()) }
        }

        if (rawSignatures.isEmpty()) return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return rawSignatures.map { bytes ->
            md.reset()
            md.digest(bytes).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    /**
     * Pure-Kotlin fallback for extracting SHA-256 certificate digests directly from an APK file
     * (APK Signature Scheme v2/v3 signing block, then JAR v1 certificates) when Android's
     * getPackageArchiveInfo omits signingInfo/signatures.
     */
    fun extractApkArchiveSignerDigests(apkFile: File): Set<String> {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() < 22L) return emptySet()
        val v2OrV3 = runCatching { extractApkSigBlockV2V3CertDigests(apkFile) }.getOrDefault(emptySet())
        if (v2OrV3.isNotEmpty()) return v2OrV3
        return runCatching { extractJarV1CertDigests(apkFile) }.getOrDefault(emptySet())
    }

    private fun extractApkSigBlockV2V3CertDigests(apkFile: File): Set<String> {
        RandomAccessFile(apkFile, "r").use { raf ->
            val len = raf.length()
            if (len < 64L) return emptySet()

            // Locate ZIP End of Central Directory (0x06054b50)
            val maxSearch = minOf(len, 65557L).toInt()
            val tail = ByteArray(maxSearch)
            raf.seek(len - maxSearch)
            raf.readFully(tail)

            var eocdIdx = -1
            for (i in maxSearch - 22 downTo 0) {
                if (tail[i] == 0x50.toByte() &&
                    tail[i + 1] == 0x4B.toByte() &&
                    tail[i + 2] == 0x05.toByte() &&
                    tail[i + 3] == 0x06.toByte()
                ) {
                    val commentLen = ((tail[i + 20].toInt() and 0xFF) or
                        ((tail[i + 21].toInt() and 0xFF) shl 8))
                    if (i + 22 + commentLen == maxSearch) {
                        eocdIdx = i
                        break
                    }
                }
            }
            if (eocdIdx < 0) return emptySet()

            val cdOffset = ByteBuffer.wrap(tail, eocdIdx + 16, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .int
                .toLong() and 0xFFFFFFFFL
            if (cdOffset < 32L || cdOffset > len) return emptySet()

            // Verify "APK Sig Block 42" magic right before Central Directory
            val footer = ByteArray(24)
            raf.seek(cdOffset - 24L)
            raf.readFully(footer)
            val magic = "APK Sig Block 42".toByteArray(Charsets.US_ASCII)
            for (m in magic.indices) {
                if (footer[8 + m] != magic[m]) return emptySet()
            }
            val blockSizeFooter = ByteBuffer.wrap(footer, 0, 8).order(ByteOrder.LITTLE_ENDIAN).long
            if (blockSizeFooter < 24L || blockSizeFooter > cdOffset - 8L) return emptySet()

            val blockStart = cdOffset - 8L - blockSizeFooter
            val totalBlockBytes = (cdOffset - blockStart).toInt()
            if (totalBlockBytes <= 32 || totalBlockBytes > 4 * 1024 * 1024) return emptySet()

            val blockBuf = ByteArray(totalBlockBytes)
            raf.seek(blockStart)
            raf.readFully(blockBuf)
            val bb = ByteBuffer.wrap(blockBuf).order(ByteOrder.LITTLE_ENDIAN)
            val blockSizeHeader = bb.long
            if (blockSizeHeader != blockSizeFooter) return emptySet()

            val pairsEnd = totalBlockBytes - 24
            val digests = linkedSetOf<String>()
            val md = MessageDigest.getInstance("SHA-256")

            while (bb.position() + 12 <= pairsEnd) {
                val pairLen = bb.long
                if (pairLen < 4L || bb.position() + pairLen > pairsEnd) break
                val id = bb.int
                val valueLen = (pairLen - 4L).toInt()
                val valueStart = bb.position()
                if (id == 0x7109871a || id == 0xf05368c0.toInt() || id == 0x1b93ad61) {
                    val valueSlice = ByteBuffer.wrap(blockBuf, valueStart, valueLen).order(ByteOrder.LITTLE_ENDIAN)
                    parseV2V3SignersCertificates(valueSlice, md, digests)
                }
                bb.position(valueStart + valueLen)
            }
            return digests
        }
    }

    private fun parseV2V3SignersCertificates(
        schemeBlock: ByteBuffer,
        md: MessageDigest,
        outDigests: MutableSet<String>
    ) {
        if (schemeBlock.remaining() < 4) return
        val signersLen = schemeBlock.int
        if (signersLen <= 0 || signersLen > schemeBlock.remaining()) return
        val signersEnd = schemeBlock.position() + signersLen

        while (schemeBlock.position() + 4 <= signersEnd) {
            val signerLen = schemeBlock.int
            if (signerLen <= 0 || schemeBlock.position() + signerLen > signersEnd) break
            val signerEnd = schemeBlock.position() + signerLen

            // signed-data length-prefixed block is first inside signer
            if (schemeBlock.position() + 4 <= signerEnd) {
                val signedDataLen = schemeBlock.int
                if (signedDataLen > 0 && schemeBlock.position() + signedDataLen <= signerEnd) {
                    val signedDataStart = schemeBlock.position()
                    // Skip digests length-prefixed sequence
                    if (schemeBlock.remaining() >= 4) {
                        val digestsLen = schemeBlock.int
                        if (digestsLen >= 0 && schemeBlock.position() + digestsLen <= signedDataStart + signedDataLen) {
                            schemeBlock.position(schemeBlock.position() + digestsLen)
                            // Read certificates length-prefixed sequence
                            if (schemeBlock.position() + 4 <= signedDataStart + signedDataLen) {
                                val certsLen = schemeBlock.int
                                val certsEnd = schemeBlock.position() + certsLen
                                if (certsLen > 0 && certsEnd <= signedDataStart + signedDataLen) {
                                    while (schemeBlock.position() + 4 <= certsEnd) {
                                        val certLen = schemeBlock.int
                                        if (certLen <= 0 || schemeBlock.position() + certLen > certsEnd) break
                                        val certBytes = ByteArray(certLen)
                                        schemeBlock.get(certBytes)
                                        md.reset()
                                        outDigests.add(md.digest(certBytes).joinToString("") { "%02x".format(it) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            schemeBlock.position(signerEnd)
        }
    }

    private fun extractJarV1CertDigests(apkFile: File): Set<String> {
        val digests = linkedSetOf<String>()
        val md = MessageDigest.getInstance("SHA-256")
        JarFile(apkFile, true).use { jar ->
            val entries = jar.entries()
            val buf = ByteArray(8192)
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory || entry.name.startsWith("META-INF/")) continue
                jar.getInputStream(entry).use { stream ->
                    while (stream.read(buf) != -1) {
                        // reading exhausts stream so JarFile populates entry.certificates
                    }
                }
                val certs = entry.certificates
                if (!certs.isNullOrEmpty()) {
                    certs.forEach { cert ->
                        md.reset()
                        digests.add(md.digest(cert.encoded).joinToString("") { "%02x".format(it) })
                    }
                    break
                }
            }
        }
        return digests
    }

    fun isRemoteVersionHigher(
        remoteVersionCode: Int?,
        currentVersionCode: Int
    ): Boolean {
        return remoteVersionCode != null && remoteVersionCode > 0 && remoteVersionCode > currentVersionCode
    }

    fun isRemoteVersionHigher(
        remoteVersionCode: Int?,
        @Suppress("UNUSED_PARAMETER") tagName: String,
        @Suppress("UNUSED_PARAMETER") releaseName: String,
        @Suppress("UNUSED_PARAMETER") currentVersionName: String,
        currentVersionCode: Int
    ): Boolean = isRemoteVersionHigher(remoteVersionCode, currentVersionCode)

    private fun formatReleaseDate(isoTimestamp: String): String {
        if (isoTimestamp.isBlank()) return ""
        return isoTimestamp.substringBefore('T')
    }

    private data class EtagFetchResult(
        val json: JSONObject? = null,
        val etag: String? = null,
        val notModified: Boolean = false
    )

    private class RateLimitedException(message: String) : IllegalStateException(message)

    private fun fetchReleaseJsonWithEtag(urlString: String, cachedEtag: String?): EtagFetchResult {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 9000
            readTimeout = 9000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Paperly-Android")
            if (!cachedEtag.isNullOrBlank()) {
                setRequestProperty("If-None-Match", cachedEtag)
            }
        }
        return try {
            val code = conn.responseCode
            val etag = conn.getHeaderField("ETag")?.trim() ?: cachedEtag
            when {
                code == 304 -> EtagFetchResult(json = null, etag = etag, notModified = true)
                code in 200..299 -> {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    EtagFetchResult(json = JSONObject(body), etag = etag, notModified = false)
                }
                code == 404 -> EtagFetchResult(json = null, etag = etag, notModified = false)
                code == 403 || code == 429 -> {
                    throw RateLimitedException("GitHub API rate limit reached. Please wait a few minutes and retry.")
                }
                else -> throw IllegalStateException("Update server returned HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchTextFromUrl(urlString: String): String? {
        var currentUrl = urlString
        var redirects = 0
        var conn: HttpURLConnection? = null
        try {
            while (true) {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 9000
                    readTimeout = 9000
                    setRequestProperty("User-Agent", "Paperly-Android")
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val next = conn.getHeaderField("Location") ?: return null
                    conn.disconnect()
                    conn = null
                    currentUrl = URL(URL(currentUrl), next).toString()
                    redirects++
                    if (redirects > 6) return null
                    continue
                }
                if (code in 200..299) {
                    return conn.inputStream.bufferedReader().use { it.readText() }
                }
                return null
            }
        } finally {
            conn?.disconnect()
        }
    }

    internal fun extractTagFromReleaseUrl(releaseUrl: String): String? {
        if (releaseUrl.isBlank()) return null
        val marker = "/releases/tag/"
        val idx = releaseUrl.indexOf(marker, ignoreCase = true)
        if (idx < 0) return null
        val tag = releaseUrl.substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('#')
            .trim('/')
            .trim()
        return tag.takeIf { it.isNotBlank() }
    }

    private fun resolveLatestReleaseWebTag(owner: String, repo: String): Pair<String, String>? {
        val url = "https://github.com/$owner/$repo/releases/latest"
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 9000
                readTimeout = 9000
                setRequestProperty("User-Agent", "Paperly-Android")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location").orEmpty()
                val resolvedUrl = runCatching { URL(URL(url), location).toString() }.getOrDefault(location)
                val tag = extractTagFromReleaseUrl(resolvedUrl) ?: return null
                tag to "https://github.com/$owner/$repo/releases/tag/$tag"
            } else if (code in 200..299) {
                val finalUrl = conn.url?.toString().orEmpty()
                val tag = extractTagFromReleaseUrl(finalUrl) ?: return null
                tag to "https://github.com/$owner/$repo/releases/tag/$tag"
            } else {
                null
            }
        } finally {
            conn?.disconnect()
        }
    }

    private fun checkViaGithubWebFallback(
        context: Context?,
        owner: String,
        repo: String,
        cleanLocalVersion: String,
        currentVersionCode: Int,
        androidApiLevel: Int
    ): UpdateCheckResult {
        val fallbackHtmlUrl = "https://github.com/$owner/$repo/releases"
        val resolvedWebTag = try {
            resolveLatestReleaseWebTag(owner, repo)
        } catch (_: IOException) {
            return UpdateCheckResult.Error(
                message = if (context != null && !isOnline(context)) {
                    "You're offline. Updates need internet once."
                } else {
                    "Could not reach update server. Check your connection and retry."
                },
                kind = UpdateErrorKind.OFFLINE
            )
        } catch (err: Exception) {
            return UpdateCheckResult.Error(
                message = err.message ?: "Unable to check for updates right now.",
                kind = UpdateErrorKind.SERVER_ERROR
            )
        }

        if (resolvedWebTag == null) {
            return UpdateCheckResult.NotAvailable("You have the latest version (v$cleanLocalVersion)")
        }

        val (tag, htmlUrl) = resolvedWebTag
        val directManifestText = try {
            fetchTextFromUrl("https://github.com/$owner/$repo/releases/latest/download/update.json")
                ?: fetchTextFromUrl("https://github.com/$owner/$repo/releases/download/$tag/update.json")
        } catch (_: IOException) {
            return UpdateCheckResult.Error(
                message = if (context != null && !isOnline(context)) {
                    "You're offline. Updates need internet once."
                } else {
                    "Could not reach update server. Check your connection and retry."
                },
                kind = UpdateErrorKind.OFFLINE
            )
        }

        val manifest = directManifestText?.let { parseUpdateManifestJson(it) }
            ?: return UpdateCheckResult.NotAvailable("You have the latest version (v$cleanLocalVersion)")

        if (androidApiLevel < manifest.minAndroid) {
            return UpdateCheckResult.NotAvailable("Newest release requires Android API ${manifest.minAndroid}+")
        }

        if (!isRemoteVersionHigher(remoteVersionCode = manifest.versionCode, currentVersionCode = currentVersionCode)) {
            return UpdateCheckResult.NotAvailable("You have the latest version (v$cleanLocalVersion)")
        }

        val cleanRemoteVersion = manifest.versionName.trim().removePrefix("v").removePrefix("V")
        val effectiveApkFileName = manifest.apkUrl
            .substringAfterLast('/')
            .substringBefore('?')
            .takeIf { it.endsWith(".apk", true) }
        val resolvedSha = manifest.sha256.trim().lowercase().takeIf { isValidSha256Hex(it) }
            ?: runCatching {
                fetchTextFromUrl("${manifest.apkUrl}.sha256")
                    ?.let { parseSha256Text(it, effectiveApkFileName) }
            }.getOrNull()

        var releaseDate = ""
        var effectiveNotes = manifest.notes
        if (effectiveNotes.isBlank() || releaseDate.isBlank()) {
            val atomXml = runCatching { fetchTextFromUrl("https://github.com/$owner/$repo/releases.atom") }.getOrNull()
            if (!atomXml.isNullOrBlank()) {
                val atomEntries = ReleaseChangelogCatalog.parseGithubReleasesAtomXml(atomXml)
                val match = atomEntries.firstOrNull {
                    ReleaseChangelogCatalog.normalizeVersion(it.versionName)
                        .equals(ReleaseChangelogCatalog.normalizeVersion(cleanRemoteVersion), ignoreCase = true) ||
                        it.releaseUrl.endsWith("/$tag", ignoreCase = true)
                }
                if (match != null) {
                    if (releaseDate.isBlank()) releaseDate = match.releaseDate
                    if (effectiveNotes.isBlank() && match.highlights.isNotEmpty()) {
                        effectiveNotes = match.highlights.joinToString("\n") { "- $it" }
                    }
                }
            }
        }

        return UpdateCheckResult.Available(
            latestVersion = cleanRemoteVersion,
            releaseUrl = htmlUrl.ifBlank { fallbackHtmlUrl },
            apkDownloadUrl = manifest.apkUrl,
            apkFileName = effectiveApkFileName,
            apkSizeBytes = manifest.sizeBytes.takeIf { it > 0L },
            releaseNotes = effectiveNotes,
            versionCode = manifest.versionCode,
            sha256 = resolvedSha,
            minAndroid = manifest.minAndroid,
            releaseDate = releaseDate,
            mandatory = manifest.mandatory,
            fromCache = false
        )
    }

    suspend fun fetchReleaseChangelogs(
        context: Context?,
        repoInput: String,
        installedVersionName: String
    ): Result<List<ReleaseChangelogEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            if (context != null && !isOnline(context)) {
                error("Offline")
            }
            val parsed = parseGithubOwnerRepo(repoInput) ?: error("Invalid GitHub repository")
            val (owner, repo) = parsed
            val url = "https://api.github.com/repos/$owner/$repo/releases?per_page=25"
            val parsedEntries = try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 9000
                    readTimeout = 9000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Paperly-Android")
                }
                val rawArrayText = try {
                    val code = conn.responseCode
                    when {
                        code in 200..299 -> conn.inputStream.bufferedReader().use { it.readText() }
                        code == 403 || code == 429 -> throw RateLimitedException("GitHub API rate limit reached.")
                        else -> throw IllegalStateException("GitHub returned HTTP $code")
                    }
                } finally {
                    conn.disconnect()
                }
                ReleaseChangelogCatalog.parseGithubReleasesArrayJson(rawArrayText)
            } catch (_: RateLimitedException) {
                val atomXml = fetchTextFromUrl("https://github.com/$owner/$repo/releases.atom")
                    ?: error("GitHub releases feed unavailable")
                ReleaseChangelogCatalog.parseGithubReleasesAtomXml(atomXml)
            } catch (apiErr: Exception) {
                val atomXml = runCatching { fetchTextFromUrl("https://github.com/$owner/$repo/releases.atom") }.getOrNull()
                if (!atomXml.isNullOrBlank()) {
                    ReleaseChangelogCatalog.parseGithubReleasesAtomXml(atomXml)
                } else {
                    throw apiErr
                }
            }

            ReleaseChangelogCatalog.mergeWithBuiltIn(
                remoteEntries = parsedEntries,
                installedVersionName = installedVersionName
            )
        }
    }
}

object ReleaseChangelogCatalog {

    const val MIN_TRACKED_VERSION = "1.18.2"

    fun normalizeVersion(raw: String): String {
        val trimmed = raw.trim()
        val match = Regex("""(\d+\.\d+(?:\.\d+)*)""").find(trimmed)
        if (match != null) return match.groupValues[1]
        return trimmed.removePrefix("Paperly-").removePrefix("paperly-")
            .removePrefix("v").removePrefix("V").trim()
    }

    fun compareSemver(a: String, b: String): Int {
        val pa = parseSemverParts(a)
        val pb = parseSemverParts(b)
        val len = maxOf(pa.size, pb.size)
        for (i in 0 until len) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return normalizeVersion(a).compareTo(normalizeVersion(b))
    }

    private fun parseSemverParts(version: String): List<Int> {
        val norm = normalizeVersion(version)
        val parts = norm.split('.').mapNotNull { it.trim().toIntOrNull() }
        return if (parts.isEmpty()) listOf(0) else parts
    }

    fun isAtLeastMinVersion(version: String, minVersion: String = MIN_TRACKED_VERSION): Boolean {
        val parts = parseSemverParts(version)
        if (parts.all { it == 0 }) return false
        return compareSemver(version, minVersion) >= 0
    }

    fun builtInEntries(installedVersionName: String): List<ReleaseChangelogEntry> {
        val cleanInstalled = normalizeVersion(installedVersionName).ifBlank { MIN_TRACKED_VERSION }
        val entries = mutableListOf(
            ReleaseChangelogEntry(
                versionName = "1.18.2",
                title = "Paperly v1.18.2",
                highlights = listOf(
                    "In-app Download & Update in Settings with resumable downloads, SHA-256 verification, and PackageInstaller support (preserves all settings & files).",
                    "Responsive layout refinements across all screen sizes and font scales, plus dynamic document filter chips."
                )
            )
        )
        if (compareSemver(cleanInstalled, "1.18.2") > 0) {
            entries += ReleaseChangelogEntry(
                versionName = cleanInstalled,
                title = "Paperly v$cleanInstalled",
                highlights = listOf(
                    "PowerPoint (.ppt / .pptx) clipart (WMF/EMF), transparent illustrations, text shadows, and heavy display fonts render cleanly.",
                    "Settings \"What's new\" now tracks per-version changelogs for v1.18.2+ and future releases automatically.",
                    "Cast PDFs, presentations, Word docs, spreadsheets, text, and images to any TV on your Wi-Fi or mobile hotspot.",
                    "Open files directly with other installed apps from the Home 3-dots menu."
                )
            )
        }
        return entries
    }

    fun parseReleaseNotesToBullets(rawBody: String): List<String> {
        if (rawBody.isBlank()) return emptyList()
        val cleanedLines = mutableListOf<String>()
        rawBody.lineSequence().forEach { rawLine ->
            var line = rawLine.trim()
            if (line.isBlank()) return@forEach
            if (line.startsWith("---")) return@forEach
            // Skip SHA/APK checksum noise lines unless informative
            if (line.startsWith("sha256:", ignoreCase = true)) return@forEach
            // Strip markdown heading prefixes and bullet markers
            line = line.replace(Regex("""^#{1,6}\s*"""), "")
            line = line.replace(Regex("""^[-*•+]\s+"""), "")
            line = line.replace(Regex("""^\d+\.\s+"""), "")
            // Clean inline markdown (**bold**, `code`)
            line = line.replace(Regex("""\*\*(.+?)\*\*"""), "$1")
            line = line.replace(Regex("""__(.+?)__"""), "$1")
            line = line.replace("`", "")
            line = line.trim()
            if (line.length >= 3) {
                cleanedLines += line
            }
        }
        return cleanedLines.distinct()
    }

    fun parseGithubReleasesArrayJson(rawArrayJson: String): List<ReleaseChangelogEntry> {
        if (rawArrayJson.isBlank()) return emptyList()
        val array = runCatching { Json.parseToJsonElement(rawArrayJson).jsonArray }.getOrNull()
            ?: return emptyList()
        val out = mutableListOf<ReleaseChangelogEntry>()
        for (item in array) {
            val obj = runCatching { item.jsonObject }.getOrNull() ?: continue
            val isDraft = runCatching { obj["draft"]?.jsonPrimitive?.booleanOrNull }.getOrNull() ?: false
            if (isDraft) continue
            val tagName = runCatching { obj["tag_name"]?.jsonPrimitive?.content?.trim() }.getOrNull().orEmpty()
            val name = runCatching { obj["name"]?.jsonPrimitive?.content?.trim() }.getOrNull().orEmpty()
            val version = normalizeVersion(tagName.ifBlank { name })
            if (version.isBlank() || !isAtLeastMinVersion(version, MIN_TRACKED_VERSION)) continue
            val body = runCatching { obj["body"]?.jsonPrimitive?.content?.trim() }.getOrNull().orEmpty()
            val htmlUrl = runCatching { obj["html_url"]?.jsonPrimitive?.content?.trim() }.getOrNull().orEmpty()
            val publishedAt = runCatching { obj["published_at"]?.jsonPrimitive?.content?.trim() }.getOrNull().orEmpty()
            val bullets = parseReleaseNotesToBullets(body)
            out += ReleaseChangelogEntry(
                versionName = version,
                title = name.ifBlank { "Paperly v$version" },
                releaseDate = publishedAt.substringBefore('T'),
                releaseUrl = htmlUrl,
                highlights = bullets.ifEmpty { listOf("Release v$version published on GitHub.") }
            )
        }
        return out
    }

    fun parseGithubReleasesAtomXml(rawAtomXml: String): List<ReleaseChangelogEntry> {
        if (rawAtomXml.isBlank()) return emptyList()
        val entryRegex = Regex("""<entry>([\s\S]*?)</entry>""", RegexOption.IGNORE_CASE)
        val idRegex = Regex("""<id>([\s\S]*?)</id>""", RegexOption.IGNORE_CASE)
        val titleRegex = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
        val updatedRegex = Regex("""<updated>([\s\S]*?)</updated>""", RegexOption.IGNORE_CASE)
        val linkRegex = Regex("""<link[^>]*href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val contentRegex = Regex("""<content[^>]*>([\s\S]*?)</content>""", RegexOption.IGNORE_CASE)

        val out = mutableListOf<ReleaseChangelogEntry>()
        for (match in entryRegex.findAll(rawAtomXml)) {
            val block = match.groupValues[1]
            val idText = decodeXmlEntities(idRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty())
            val titleText = decodeXmlEntities(titleRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty())
            val updatedText = updatedRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val linkUrl = decodeXmlEntities(linkRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty())
            val tagFromId = idText.substringAfterLast('/', "").trim()
            val tagFromLink = UpdateCheckerService.extractTagFromReleaseUrl(linkUrl).orEmpty()
            val version = normalizeVersion(tagFromLink.ifBlank { tagFromId.ifBlank { titleText } })
            if (version.isBlank() || !isAtLeastMinVersion(version, MIN_TRACKED_VERSION)) continue

            val rawContent = contentRegex.find(block)?.groupValues?.get(1).orEmpty()
            val plainNotes = htmlNotesToPlainText(decodeXmlEntities(rawContent))
            val bullets = parseReleaseNotesToBullets(plainNotes)

            out += ReleaseChangelogEntry(
                versionName = version,
                title = titleText.ifBlank { "Paperly v$version" },
                releaseDate = updatedText.substringBefore('T'),
                releaseUrl = linkUrl,
                highlights = bullets.ifEmpty { listOf("Release v$version published on GitHub.") }
            )
        }
        return out
    }

    private fun decodeXmlEntities(text: String): String {
        if (text.isBlank()) return ""
        return text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
    }

    private fun htmlNotesToPlainText(html: String): String {
        if (html.isBlank()) return ""
        return html
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</(?:p|li|h1|h2|h3|h4|div)>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<li[^>]*>""", RegexOption.IGNORE_CASE), "- ")
            .replace(Regex("""<[^>]+>"""), "")
            .trim()
    }

    fun mergeWithBuiltIn(
        remoteEntries: List<ReleaseChangelogEntry>,
        installedVersionName: String,
        availableUpdate: ReleaseChangelogEntry? = null
    ): List<ReleaseChangelogEntry> {
        val byVersion = linkedMapOf<String, ReleaseChangelogEntry>()
        val cleanInstalled = normalizeVersion(installedVersionName)

        builtInEntries(installedVersionName).forEach { entry ->
            val key = normalizeVersion(entry.versionName)
            byVersion[key] = entry
        }

        remoteEntries.forEach { entry ->
            val key = normalizeVersion(entry.versionName)
            if (key.isBlank() || !isAtLeastMinVersion(key, MIN_TRACKED_VERSION)) return@forEach
            val existing = byVersion[key]
            val mergedHighlights = entry.highlights.ifEmpty { existing?.highlights.orEmpty() }
            byVersion[key] = entry.copy(
                versionName = key,
                title = entry.title.ifBlank { existing?.title ?: "Paperly v$key" },
                releaseDate = entry.releaseDate.ifBlank { existing?.releaseDate.orEmpty() },
                releaseUrl = entry.releaseUrl.ifBlank { existing?.releaseUrl.orEmpty() },
                highlights = mergedHighlights,
                isAvailableUpdate = entry.isAvailableUpdate || (existing?.isAvailableUpdate == true)
            )
        }

        if (availableUpdate != null) {
            val key = normalizeVersion(availableUpdate.versionName)
            if (key.isNotBlank() && isAtLeastMinVersion(key, MIN_TRACKED_VERSION)) {
                val existing = byVersion[key]
                byVersion[key] = ReleaseChangelogEntry(
                    versionName = key,
                    title = availableUpdate.title.ifBlank { existing?.title ?: "Paperly v$key" },
                    releaseDate = availableUpdate.releaseDate.ifBlank { existing?.releaseDate.orEmpty() },
                    releaseUrl = availableUpdate.releaseUrl.ifBlank { existing?.releaseUrl.orEmpty() },
                    highlights = availableUpdate.highlights.ifEmpty { existing?.highlights.orEmpty() },
                    isAvailableUpdate = compareSemver(key, cleanInstalled) > 0
                )
            }
        }

        return byVersion.values.sortedWith { a, b ->
            compareSemver(b.versionName, a.versionName)
        }
    }
}

