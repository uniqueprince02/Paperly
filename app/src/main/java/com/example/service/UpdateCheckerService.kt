package com.example.service

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateCheckResult {
    data class Available(
        val latestVersion: String,
        val releaseUrl: String
    ) : UpdateCheckResult

    data class NotAvailable(
        val message: String
    ) : UpdateCheckResult

    data class Error(
        val message: String
    ) : UpdateCheckResult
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

        if (isRemoteNewer(tagName, releaseName, currentVersionName, currentVersionCode)) {
            val displayLabel = tagName.ifBlank { releaseName.ifBlank { "New Release" } }
            UpdateCheckResult.Available(
                latestVersion = displayLabel,
                releaseUrl = htmlUrl
            )
        } else {
            UpdateCheckResult.NotAvailable("Not available — you're on the latest version (v$currentVersionName)")
        }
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
