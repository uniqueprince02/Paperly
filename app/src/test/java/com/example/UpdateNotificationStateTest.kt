package com.example

import com.example.data.SettingsMigrationEngine
import com.example.service.CachedRemoteUpdate
import com.example.service.UpdateCheckResult
import com.example.service.UpdateStateReducer
import com.example.ui.components.UpdateBubbleLayoutCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateNotificationStateTest {

    private fun sampleAvailable(
        versionName: String = "1.19.0",
        versionCode: Int = 11900,
        notes: String = "- New equation renderer\n- Faster DOCX pages"
    ) = UpdateCheckResult.Available(
        latestVersion = versionName,
        releaseUrl = "https://github.com/uniqueprince02/Paperly/releases/tag/v$versionName",
        apkDownloadUrl = "https://github.com/uniqueprince02/Paperly/releases/download/v$versionName/paperly-$versionName-$versionCode.apk",
        apkFileName = "paperly-$versionName-$versionCode.apk",
        apkSizeBytes = 25_000_000L,
        releaseNotes = notes,
        versionCode = versionCode,
        sha256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
        minAndroid = 24,
        releaseDate = "2026-12-07",
        mandatory = false
    )

    @Test
    fun noUpdateOrEqualOrLowerVersion_hidesDotAndBubble() {
        val emptyState = UpdateStateReducer.computeState(
            cachedUpdate = null,
            installedVersionCode = 11802,
            lastSeenBubbleVersionCode = 0,
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertFalse(emptyState.available)
        assertFalse(emptyState.showNotificationDot)
        assertFalse(emptyState.shouldShowHomeBubble)

        val sameCached = UpdateStateReducer.fromCheckAvailable(
            sampleAvailable(versionName = "1.18.2", versionCode = 11802),
            checkedAtMs = 1000L
        )
        val equalState = UpdateStateReducer.computeState(
            cachedUpdate = sameCached,
            installedVersionCode = 11802,
            lastSeenBubbleVersionCode = 0,
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertFalse(equalState.available)
        assertFalse(equalState.showNotificationDot)
        assertFalse(equalState.shouldShowHomeBubble)

        val lowerState = UpdateStateReducer.computeState(
            cachedUpdate = sameCached?.copy(remoteVersionCode = 11800),
            installedVersionCode = 11802,
            lastSeenBubbleVersionCode = 0,
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertFalse(lowerState.available)
        assertFalse(lowerState.showNotificationDot)
        assertFalse(lowerState.shouldShowHomeBubble)
    }

    @Test
    fun invalidCachedData_neverShowsDotOrBubble() {
        val missingUrl = CachedRemoteUpdate(
            remoteVersionName = "1.19.0",
            remoteVersionCode = 11900,
            apkDownloadUrl = null
        )
        val state = UpdateStateReducer.computeState(
            cachedUpdate = missingUrl,
            installedVersionCode = 11802,
            lastSeenBubbleVersionCode = 0,
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertFalse(state.available)
        assertFalse(state.showNotificationDot)
        assertFalse(state.shouldShowHomeBubble)

        val higherMinApi = UpdateStateReducer.computeState(
            cachedUpdate = missingUrl.copy(
                apkDownloadUrl = "https://example.com/a.apk",
                minAndroid = 35
            ),
            installedVersionCode = 11802,
            lastSeenBubbleVersionCode = 0,
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertFalse(higherMinApi.available)
        assertFalse(higherMinApi.showNotificationDot)
    }

    @Test
    fun newerVersionFound_showsDotAndBubbleOncePerVersion() {
        val cached = UpdateStateReducer.fromCheckAvailable(sampleAvailable(), checkedAtMs = 5000L)
        assertNotNull(cached)

        val initial = UpdateStateReducer.computeState(
            cachedUpdate = cached,
            installedVersionCode = 11802,
            lastSeenBubbleVersionCode = 0,
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertTrue(initial.available)
        assertTrue(initial.showNotificationDot)
        assertTrue(initial.shouldShowHomeBubble)
        assertEquals("1.19.0", initial.remoteVersionName)
        assertEquals(11900, initial.remoteVersionCode)

        // After 8s auto-hide OR tap Later OR tap bubble: dot stays across relaunches, bubble hides
        val afterSeen = UpdateStateReducer.computeState(
            cachedUpdate = cached,
            installedVersionCode = 11802,
            lastSeenBubbleVersionCode = 11900,
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertTrue(afterSeen.available)
        assertTrue(afterSeen.showNotificationDot)
        assertFalse(afterSeen.shouldShowHomeBubble)

        // Strictly newer version arrives later (12000 > 11900): bubble reappears once
        val newerCached = UpdateStateReducer.fromCheckAvailable(
            sampleAvailable(versionName = "1.20.0", versionCode = 12000),
            checkedAtMs = 9000L
        )
        val newerState = UpdateStateReducer.computeState(
            cachedUpdate = newerCached,
            installedVersionCode = 11802,
            lastSeenBubbleVersionCode = 11900,
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertTrue(newerState.available)
        assertTrue(newerState.showNotificationDot)
        assertTrue(newerState.shouldShowHomeBubble)
    }

    @Test
    fun installCompletes_clearsDotBubbleAndState() {
        val cached = UpdateStateReducer.fromCheckAvailable(sampleAvailable(), checkedAtMs = 5000L)
        val postInstall = UpdateStateReducer.computeState(
            cachedUpdate = cached,
            installedVersionCode = 11900,
            lastSeenBubbleVersionCode = 11900,
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertFalse(postInstall.available)
        assertFalse(postInstall.showNotificationDot)
        assertFalse(postInstall.shouldShowHomeBubble)
        assertEquals(0, postInstall.lastSeenBubbleVersionCode)
    }

    @Test
    fun bubbleToggleOff_suppressesBubbleWhileKeepingDot() {
        val cached = UpdateStateReducer.fromCheckAvailable(sampleAvailable(), checkedAtMs = 5000L)
        val state = UpdateStateReducer.computeState(
            cachedUpdate = cached,
            installedVersionCode = 11802,
            lastSeenBubbleVersionCode = 0,
            bubbleEnabled = false,
            androidApiLevel = 34
        )
        assertTrue(state.available)
        assertTrue(state.showNotificationDot)
        assertFalse(state.shouldShowHomeBubble)
    }

    @Test
    fun offlineCachedUpdate_hydratesFullSettingsCardDetails() {
        val cached = UpdateStateReducer.fromCheckAvailable(sampleAvailable(), checkedAtMs = 42_000L)
        assertNotNull(cached)
        val uiAvailable = cached!!.toUiAvailable()
        assertEquals("1.19.0", uiAvailable.latestVersion)
        assertEquals(11900, uiAvailable.versionCode)
        assertEquals(25_000_000L, uiAvailable.apkSizeBytes)
        assertEquals("- New equation renderer\n- Faster DOCX pages", uiAvailable.releaseNotes)
        assertEquals("2026-12-07", uiAvailable.releaseDate)
    }

    @Test
    fun v2SettingsMigration_defaultsShowUpdateBubbleOnHomeToTrue() {
        val v2Json = """
            {
              "schemaVersion": 2,
              "autoCheckUpdatesOnLaunch": true,
              "downloadUpdatesOnWifiOnly": false
            }
        """.trimIndent()
        val res = SettingsMigrationEngine.migrateRawSettings(v2Json)
        assertTrue(res.didMigrate)
        assertEquals(SettingsMigrationEngine.CURRENT_SCHEMA_VERSION, res.settings.schemaVersion)
        assertTrue(res.settings.autoCheckUpdatesOnLaunch)
        assertFalse(res.settings.downloadUpdatesOnWifiOnly)
        assertTrue(res.settings.showUpdateBubbleOnHome)
    }

    @Test
    fun bubbleLayoutCalculator_clampsEdgesAlignsTailInLtrAndRtlAndRespectsTopSafeMargin() {
        // LTR: gear at Home header position (1080 - 60px padding - 72px half button = 948px)
        val ltrPlacement = UpdateBubbleLayoutCalculator.computePlacement(
            containerWidthPx = 1080f,
            gearCenterXPx = 948f,
            gearIconVisualTopPx = 132f,
            bubbleWidthPx = 320f,
            bubbleHeightPx = 108f,
            edgeMarginPx = 36f,
            safeTopMarginPx = 12f,
            gapAboveIconPx = 9f,
            cornerRadiusPx = 48f,
            tailWidthPx = 36f
        )
        assertEquals(1080f - 320f - 36f, ltrPlacement.bubbleLeftPx, 0.5f)
        assertEquals(132f - 9f - 108f, ltrPlacement.bubbleTopPx, 0.5f)
        assertEquals(948f - ltrPlacement.bubbleLeftPx, ltrPlacement.tailCenterXInBubblePx, 0.5f)

        // RTL: gear mirrored at left side (60px padding + 72px half button = 132px)
        val rtlPlacement = UpdateBubbleLayoutCalculator.computePlacement(
            containerWidthPx = 1080f,
            gearCenterXPx = 132f,
            gearIconVisualTopPx = 132f,
            bubbleWidthPx = 320f,
            bubbleHeightPx = 108f,
            edgeMarginPx = 36f,
            safeTopMarginPx = 12f,
            gapAboveIconPx = 9f,
            cornerRadiusPx = 48f,
            tailWidthPx = 36f
        )
        assertEquals(36f, rtlPlacement.bubbleLeftPx, 0.5f)
        assertEquals(132f - 36f, rtlPlacement.tailCenterXInBubblePx, 0.5f)

        // Large 200% font scale taller bubble clamps cleanly below status bar safeTopMarginPx
        val tallBubble = UpdateBubbleLayoutCalculator.computePlacement(
            containerWidthPx = 1080f,
            gearCenterXPx = 948f,
            gearIconVisualTopPx = 110f,
            bubbleWidthPx = 420f,
            bubbleHeightPx = 170f,
            edgeMarginPx = 36f,
            safeTopMarginPx = 12f,
            gapAboveIconPx = 9f,
            cornerRadiusPx = 48f,
            tailWidthPx = 36f
        )
        assertTrue(tallBubble.bubbleTopPx >= 12f)
        assertNull(
            UpdateStateReducer.fromCheckAvailable(
                sampleAvailable().copy(versionCode = null),
                checkedAtMs = 1L
            )
        )
    }
}
