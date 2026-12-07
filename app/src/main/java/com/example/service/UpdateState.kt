package com.example.service

import com.example.viewmodel.AppUpdateUiState
import kotlinx.serialization.Serializable

/**
 * Persisted snapshot of the latest verified remote update discovered by the updater.
 * Allows the Home notification dot, speech bubble, and Settings "App Updates" card
 * to stay in sync across launches—even when offline—without making extra network calls.
 */
@Serializable
data class CachedRemoteUpdate(
    val remoteVersionName: String,
    val remoteVersionCode: Int,
    val notes: String = "",
    val releaseUrl: String = "",
    val apkDownloadUrl: String? = null,
    val apkFileName: String? = null,
    val apkSizeBytes: Long? = null,
    val sha256: String? = null,
    val minAndroid: Int = 24,
    val releaseDate: String = "",
    val mandatory: Boolean = false,
    val checkedAtMs: Long = 0L
) {
    fun toUiAvailable(): AppUpdateUiState.Available = AppUpdateUiState.Available(
        latestVersion = remoteVersionName,
        releaseUrl = releaseUrl,
        apkDownloadUrl = apkDownloadUrl,
        apkFileName = apkFileName,
        apkSizeBytes = apkSizeBytes,
        releaseNotes = notes,
        versionCode = remoteVersionCode,
        sha256 = sha256,
        minAndroid = minAndroid,
        releaseDate = releaseDate,
        mandatory = mandatory
    )
}

/**
 * Single shared source of truth for update availability, Home notification dot,
 * Home "New update" bubble visibility, and Settings update indicators.
 */
data class UpdateState(
    val available: Boolean = false,
    val remoteVersionName: String = "",
    val remoteVersionCode: Int = 0,
    val installedVersionCode: Int = 0,
    val notes: String = "",
    val lastSeenBubbleVersionCode: Int = 0,
    val bubbleEnabled: Boolean = true,
    val releaseUrl: String = "",
    val apkDownloadUrl: String? = null,
    val apkFileName: String? = null,
    val apkSizeBytes: Long? = null,
    val sha256: String? = null,
    val minAndroid: Int = 24,
    val releaseDate: String = "",
    val mandatory: Boolean = false,
    val checkedAtMs: Long = 0L
) {
    /**
     * Dot persists until an update is installed or no longer newer.
     * Tapping "Later" or auto-hiding the bubble never clears this dot.
     */
    val showNotificationDot: Boolean
        get() = available &&
            remoteVersionCode > 0 &&
            installedVersionCode >= 0 &&
            remoteVersionCode > installedVersionCode &&
            remoteVersionName.isNotBlank()

    /**
     * Bubble appears once per newly discovered remote versionCode when enabled in Settings.
     */
    val shouldShowHomeBubble: Boolean
        get() = showNotificationDot &&
            bubbleEnabled &&
            remoteVersionCode > lastSeenBubbleVersionCode
}

object UpdateStateReducer {

    fun computeState(
        cachedUpdate: CachedRemoteUpdate?,
        installedVersionCode: Int,
        lastSeenBubbleVersionCode: Int,
        bubbleEnabled: Boolean,
        androidApiLevel: Int = android.os.Build.VERSION.SDK_INT.takeIf { it > 0 } ?: 24
    ): UpdateState {
        val validCached = cachedUpdate?.takeIf { cached ->
            cached.remoteVersionName.isNotBlank() &&
                UpdateCheckerService.isRemoteVersionHigher(cached.remoteVersionCode, installedVersionCode) &&
                !cached.apkDownloadUrl.isNullOrBlank() &&
                androidApiLevel >= cached.minAndroid
        }
        if (validCached == null) {
            return UpdateState(
                available = false,
                remoteVersionName = "",
                remoteVersionCode = 0,
                installedVersionCode = installedVersionCode,
                notes = "",
                lastSeenBubbleVersionCode = 0,
                bubbleEnabled = bubbleEnabled
            )
        }
        return UpdateState(
            available = true,
            remoteVersionName = validCached.remoteVersionName.trim().removePrefix("v").removePrefix("V"),
            remoteVersionCode = validCached.remoteVersionCode,
            installedVersionCode = installedVersionCode,
            notes = validCached.notes,
            lastSeenBubbleVersionCode = lastSeenBubbleVersionCode.coerceAtLeast(0),
            bubbleEnabled = bubbleEnabled,
            releaseUrl = validCached.releaseUrl,
            apkDownloadUrl = validCached.apkDownloadUrl,
            apkFileName = validCached.apkFileName,
            apkSizeBytes = validCached.apkSizeBytes,
            sha256 = validCached.sha256,
            minAndroid = validCached.minAndroid,
            releaseDate = validCached.releaseDate,
            mandatory = validCached.mandatory,
            checkedAtMs = validCached.checkedAtMs
        )
    }

    fun fromCheckAvailable(
        result: UpdateCheckResult.Available,
        checkedAtMs: Long
    ): CachedRemoteUpdate? {
        val code = result.versionCode ?: return null
        if (code <= 0 || result.latestVersion.isBlank() || result.apkDownloadUrl.isNullOrBlank()) {
            return null
        }
        return CachedRemoteUpdate(
            remoteVersionName = result.latestVersion.trim().removePrefix("v").removePrefix("V"),
            remoteVersionCode = code,
            notes = result.releaseNotes,
            releaseUrl = result.releaseUrl,
            apkDownloadUrl = result.apkDownloadUrl,
            apkFileName = result.apkFileName,
            apkSizeBytes = result.apkSizeBytes,
            sha256 = result.sha256,
            minAndroid = result.minAndroid,
            releaseDate = result.releaseDate,
            mandatory = result.mandatory,
            checkedAtMs = checkedAtMs
        )
    }
}
