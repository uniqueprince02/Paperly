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
 * Home "New update" bubble eligibility, and Settings update indicators.
 */
data class UpdateState(
    val available: Boolean = false,
    val remoteVersionName: String = "",
    val remoteVersionCode: Int = 0,
    val installedVersionCode: Int = 0,
    val notes: String = "",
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
     * Dot persists until an update is installed or is no longer newer than the installed build.
     * Tapping "Later" or auto-hiding/swiping the bubble never clears this dot.
     */
    val showNotificationDot: Boolean
        get() = available &&
            remoteVersionCode > 0 &&
            installedVersionCode >= 0 &&
            remoteVersionCode > installedVersionCode &&
            remoteVersionName.isNotBlank()

    /**
     * Bubble is eligible to show on every visit to Home as long as a newer version is available
     * and the user has enabled "Show update bubble on Home". Per-visit auto-hide/swipe dismissal
     * is scoped strictly to the active Home visit and resets when Home returns to the foreground.
     */
    val shouldShowHomeBubble: Boolean
        get() = showNotificationDot && bubbleEnabled
}

object UpdateStateReducer {

    fun computeState(
        cachedUpdate: CachedRemoteUpdate?,
        installedVersionCode: Int,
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
                bubbleEnabled = bubbleEnabled
            )
        }
        return UpdateState(
            available = true,
            remoteVersionName = validCached.remoteVersionName.trim().removePrefix("v").removePrefix("V"),
            remoteVersionCode = validCached.remoteVersionCode,
            installedVersionCode = installedVersionCode,
            notes = validCached.notes,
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

/**
 * Pure foreground update-check cadence rules (cold start and app resume).
 */
object UpdateCheckCadence {

    const val SILENT_CHECK_COOLDOWN_MS: Long = 6L * 60L * 60L * 1000L

    fun shouldRunSilentForegroundCheck(
        autoCheckEnabled: Boolean,
        lastCheckedAtMs: Long,
        nowMs: Long,
        isOnline: Boolean,
        checkInFlight: Boolean = false
    ): Boolean {
        if (!autoCheckEnabled || !isOnline || checkInFlight) return false
        if (lastCheckedAtMs <= 0L) return true
        if (nowMs < lastCheckedAtMs) return true
        return (nowMs - lastCheckedAtMs) >= SILENT_CHECK_COOLDOWN_MS
    }
}

/**
 * Pure per-visit visibility state machine for the Home "New update" speech bubble.
 * Resets automatically whenever Home leaves and returns to the RESUMED foreground state.
 */
data class HomeBubbleVisitState(
    val isResumed: Boolean = false,
    val dismissedThisVisit: Boolean = false,
    val visitToken: Int = 0
) {
    fun onResume(): HomeBubbleVisitState = copy(
        isResumed = true,
        dismissedThisVisit = false,
        visitToken = visitToken + 1
    )

    fun onPauseOrStop(): HomeBubbleVisitState = copy(
        isResumed = false,
        dismissedThisVisit = false
    )

    fun dismissForCurrentVisit(): HomeBubbleVisitState = copy(
        dismissedThisVisit = true
    )

    fun isVisible(
        bubbleEligible: Boolean,
        hostReady: Boolean,
        isHeaderVisibleAtTop: Boolean,
        isKeyboardVisible: Boolean
    ): Boolean = bubbleEligible &&
        hostReady &&
        isResumed &&
        isHeaderVisibleAtTop &&
        !isKeyboardVisible &&
        !dismissedThisVisit
}
