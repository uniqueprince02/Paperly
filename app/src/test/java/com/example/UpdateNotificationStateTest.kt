package com.example

import com.example.data.SettingsMigrationEngine
import com.example.service.CachedRemoteUpdate
import com.example.service.HomeBubbleVisitState
import com.example.service.UpdateCheckCadence
import com.example.service.UpdateCheckResult
import com.example.service.UpdateStateReducer
import com.example.ui.components.UpdateBubbleLayoutCalculator
import com.example.ui.components.UpdateColorContrast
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
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertFalse(equalState.available)
        assertFalse(equalState.showNotificationDot)
        assertFalse(equalState.shouldShowHomeBubble)

        val lowerState = UpdateStateReducer.computeState(
            cachedUpdate = sameCached?.copy(remoteVersionCode = 11800),
            installedVersionCode = 11802,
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
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertFalse(higherMinApi.available)
        assertFalse(higherMinApi.showNotificationDot)
    }

    @Test
    fun newerVersionFound_remainsEligibleAcrossVisitsUntilInstalled() {
        val cached = UpdateStateReducer.fromCheckAvailable(sampleAvailable(), checkedAtMs = 5000L)
        assertNotNull(cached)

        val state = UpdateStateReducer.computeState(
            cachedUpdate = cached,
            installedVersionCode = 11802,
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertTrue(state.available)
        assertTrue(state.showNotificationDot)
        assertTrue(state.shouldShowHomeBubble)
        assertEquals("1.19.0", state.remoteVersionName)
        assertEquals(11900, state.remoteVersionCode)

        // Simulating multiple Home visits while the update is not yet installed:
        var visit = HomeBubbleVisitState().onResume()
        assertTrue(visit.isVisible(state.shouldShowHomeBubble, hostReady = true, isHeaderVisibleAtTop = true, isKeyboardVisible = false))

        // Auto-hide or swipe dismisses ONLY for this visit
        visit = visit.dismissForCurrentVisit()
        assertFalse(visit.isVisible(state.shouldShowHomeBubble, hostReady = true, isHeaderVisibleAtTop = true, isKeyboardVisible = false))

        // Navigating to Settings / Viewer / background -> returning to Home resets dismissal
        visit = visit.onPauseOrStop()
        assertFalse(visit.isVisible(state.shouldShowHomeBubble, hostReady = true, isHeaderVisibleAtTop = true, isKeyboardVisible = false))
        visit = visit.onResume()
        assertTrue(visit.isVisible(state.shouldShowHomeBubble, hostReady = true, isHeaderVisibleAtTop = true, isKeyboardVisible = false))

        // Keyboard open hides bubble cleanly without permanently dismissing the visit
        assertFalse(visit.isVisible(state.shouldShowHomeBubble, hostReady = true, isHeaderVisibleAtTop = true, isKeyboardVisible = true))
        assertTrue(visit.isVisible(state.shouldShowHomeBubble, hostReady = true, isHeaderVisibleAtTop = true, isKeyboardVisible = false))
    }

    @Test
    fun installCompletes_clearsDotBubbleAndState() {
        val cached = UpdateStateReducer.fromCheckAvailable(sampleAvailable(), checkedAtMs = 5000L)
        val postInstall = UpdateStateReducer.computeState(
            cachedUpdate = cached,
            installedVersionCode = 11900,
            bubbleEnabled = true,
            androidApiLevel = 34
        )
        assertFalse(postInstall.available)
        assertFalse(postInstall.showNotificationDot)
        assertFalse(postInstall.shouldShowHomeBubble)
    }

    @Test
    fun bubbleToggleOff_suppressesBubbleWhileKeepingDot() {
        val cached = UpdateStateReducer.fromCheckAvailable(sampleAvailable(), checkedAtMs = 5000L)
        val state = UpdateStateReducer.computeState(
            cachedUpdate = cached,
            installedVersionCode = 11802,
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
    fun foregroundCheckCadence_respectsToggleOnlineAndSixHourCooldown() {
        val t0 = 1_700_000_000_000L
        val twoHoursLater = t0 + 2L * 3600_000L
        val sixHoursLater = t0 + 6L * 3600_000L

        assertFalse(
            UpdateCheckCadence.shouldRunSilentForegroundCheck(
                autoCheckEnabled = false,
                lastCheckedAtMs = 0L,
                nowMs = t0,
                isOnline = true
            )
        )
        assertFalse(
            UpdateCheckCadence.shouldRunSilentForegroundCheck(
                autoCheckEnabled = true,
                lastCheckedAtMs = 0L,
                nowMs = t0,
                isOnline = false
            )
        )
        assertTrue(
            UpdateCheckCadence.shouldRunSilentForegroundCheck(
                autoCheckEnabled = true,
                lastCheckedAtMs = 0L,
                nowMs = t0,
                isOnline = true
            )
        )
        assertFalse(
            UpdateCheckCadence.shouldRunSilentForegroundCheck(
                autoCheckEnabled = true,
                lastCheckedAtMs = t0,
                nowMs = twoHoursLater,
                isOnline = true
            )
        )
        assertTrue(
            UpdateCheckCadence.shouldRunSilentForegroundCheck(
                autoCheckEnabled = true,
                lastCheckedAtMs = t0,
                nowMs = sixHoursLater,
                isOnline = true
            )
        )
    }

    @Test
    fun wallpaperColorResolver_matchesDynamicColorsAndEnforcesMinimumContrast() {
        // Blue Material You light palette
        val blueLight = UpdateColorContrast.resolveUpdateColorsPure(
            isDark = false,
            reduceTransparency = false,
            supportsDynamicColor = true,
            matchWallpaperColors = true,
            dynamicPrimaryArgb = 0xFF1A5FD1.toInt(),
            dynamicOnPrimaryArgb = 0xFFFFFFFF.toInt(),
            dynamicSecondaryContainerArgb = 0xFFD6E4FF.toInt(),
            dynamicOnSecondaryContainerArgb = 0xFF0A1D3D.toInt(),
            dynamicSurfaceArgb = 0xFFFBF9FF.toInt(),
            dynamicOnSurfaceArgb = 0xFF1A1B20.toInt(),
            dynamicSurfaceContainerHighArgb = 0xFFEAE7F2.toInt(),
            hostSurfaceArgb = 0xFFFBF9FF.toInt()
        )
        assertTrue(blueLight.isDynamic)
        assertFalse(blueLight.usedSurfaceContrastFallback)
        assertEquals(0xFF1A5FD1.toInt(), blueLight.dotArgb)
        assertTrue(
            UpdateColorContrast.contrastRatio(
                blueLight.bubbleContentArgb,
                UpdateColorContrast.compositeOver(blueLight.bubbleContainerBottomArgb, 0xFFFBF9FF.toInt())
            ) >= 4.5f
        )

        // Green Material You dark palette
        val greenDark = UpdateColorContrast.resolveUpdateColorsPure(
            isDark = true,
            reduceTransparency = false,
            supportsDynamicColor = true,
            matchWallpaperColors = true,
            dynamicPrimaryArgb = 0xFF7AD99E.toInt(),
            dynamicOnPrimaryArgb = 0xFF00391D.toInt(),
            dynamicSecondaryContainerArgb = 0xFF284735.toInt(),
            dynamicOnSecondaryContainerArgb = 0xFFDDF5E4.toInt(),
            dynamicSurfaceArgb = 0xFF101511.toInt(),
            dynamicOnSurfaceArgb = 0xFFE2E6E0.toInt(),
            dynamicSurfaceContainerHighArgb = 0xFF262B27.toInt(),
            hostSurfaceArgb = 0xFF101511.toInt()
        )
        assertTrue(greenDark.isDynamic)
        assertFalse(greenDark.usedSurfaceContrastFallback)
        assertEquals(0xFF7AD99E.toInt(), greenDark.dotArgb)
        assertTrue(
            UpdateColorContrast.contrastRatio(
                greenDark.bubbleContentArgb,
                UpdateColorContrast.compositeOver(greenDark.bubbleContainerTopArgb, 0xFF101511.toInt())
            ) >= 4.5f
        )

        // Low-contrast dynamic secondary pair falls back cleanly to onSurface on surface-tinted container
        val lowContrastFallback = UpdateColorContrast.resolveUpdateColorsPure(
            isDark = false,
            reduceTransparency = false,
            supportsDynamicColor = true,
            matchWallpaperColors = true,
            dynamicPrimaryArgb = 0xFF4267B2.toInt(),
            dynamicOnPrimaryArgb = 0xFFFFFFFF.toInt(),
            dynamicSecondaryContainerArgb = 0xFFAAC0D8.toInt(),
            dynamicOnSecondaryContainerArgb = 0xFF748CA6.toInt(),
            dynamicSurfaceArgb = 0xFFFDFCFE.toInt(),
            dynamicOnSurfaceArgb = 0xFF1A1B1E.toInt(),
            dynamicSurfaceContainerHighArgb = 0xFFECEEF4.toInt(),
            hostSurfaceArgb = 0xFFFDFCFE.toInt()
        )
        assertTrue(lowContrastFallback.usedSurfaceContrastFallback)
        assertTrue(
            UpdateColorContrast.contrastRatio(
                lowContrastFallback.bubbleContentArgb,
                UpdateColorContrast.compositeOver(lowContrastFallback.bubbleContainerTopArgb, 0xFFFDFCFE.toInt())
            ) >= 4.5f
        )

        // Toggle Off or Android 10/11 uses Paperly orange dot + fallback glass blue-navy bubble >= 4.5:1
        val toggleOff = UpdateColorContrast.resolveUpdateColorsPure(
            isDark = true,
            reduceTransparency = false,
            supportsDynamicColor = true,
            matchWallpaperColors = false,
            hostSurfaceArgb = 0xFF12100E.toInt()
        )
        assertFalse(toggleOff.isDynamic)
        assertEquals(0xFFC4501B.toInt(), toggleOff.dotArgb)
        assertTrue(
            UpdateColorContrast.contrastRatio(
                toggleOff.bubbleContentArgb,
                UpdateColorContrast.compositeOver(toggleOff.bubbleContainerTopArgb, 0xFF12100E.toInt())
            ) >= 4.5f
        )

        val preAndroid12 = UpdateColorContrast.resolveUpdateColorsPure(
            isDark = false,
            reduceTransparency = false,
            supportsDynamicColor = false,
            matchWallpaperColors = true,
            hostSurfaceArgb = 0xFFFAF7F4.toInt()
        )
        assertFalse(preAndroid12.isDynamic)
        assertEquals(0xFFC4501B.toInt(), preAndroid12.dotArgb)
        assertTrue(
            UpdateColorContrast.contrastRatio(
                preAndroid12.bubbleContentArgb,
                UpdateColorContrast.compositeOver(preAndroid12.bubbleContainerBottomArgb, 0xFFFAF7F4.toInt())
            ) >= 4.5f
        )
    }

    @Test
    fun settingsMigration_defaultsShowBubbleAndMatchWallpaperToTrue() {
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
        assertTrue(res.settings.matchWallpaperUpdateColors)

        val v4ExplicitFalse = """
            {
              "schemaVersion": 4,
              "useDynamicColor": false
            }
        """.trimIndent()
        val v5Res = SettingsMigrationEngine.migrateRawSettings(v4ExplicitFalse)
        assertTrue(v5Res.didMigrate)
        assertFalse(v5Res.settings.useDynamicColor)
        assertTrue(v5Res.settings.matchWallpaperUpdateColors)
    }

    @Test
    fun bubbleLayoutCalculator_clampsEdgesAlignsTailInLtrAndRtlAndRespectsTopSafeMargin() {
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
