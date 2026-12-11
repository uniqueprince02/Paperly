package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import com.example.model.CompressionMode
import com.example.model.OcrLanguage
import com.example.model.PdfPageSize
import com.example.model.ThemeMode
import com.example.service.AppUpdaterInstaller
import com.example.ui.components.AppUpdatesGlassCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassChip
import com.example.ui.components.GlassFadeEdgeDirection
import com.example.ui.components.GlassHeaderMetrics
import com.example.ui.components.GlassRow
import com.example.ui.components.GradientGlassOverlayBackdrop
import com.example.ui.components.IndiaFlagBadge
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.PaperlyLogo
import com.example.ui.components.SignatureMismatchDialog
import com.example.ui.components.SupportCoffeeIcon
import com.example.ui.components.SupportInstagramIcon
import com.example.ui.components.SupportMailIcon
import com.example.ui.components.WhatsNewDialog
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.util.BrandConstants
import com.example.util.SupportConstants
import com.example.viewmodel.AppUpdateUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    mainVm: com.example.viewmodel.MainViewModel,
    scrollToUpdates: Boolean = false,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val savedGithubRepo by mainVm.githubRepo.collectAsStateWithLifecycle()
    val updateState by mainVm.appUpdateState.collectAsStateWithLifecycle()
    val sharedUpdateState by mainVm.updateState.collectAsStateWithLifecycle()
    val showWhatsNewBadge by mainVm.showWhatsNewBadge.collectAsStateWithLifecycle()
    val releaseChangelogs by mainVm.releaseChangelogs.collectAsStateWithLifecycle()
    val isRefreshingChangelogs by mainVm.isRefreshingChangelogs.collectAsStateWithLifecycle()
    val pendingWifiPrompt by mainVm.pendingWifiPrompt.collectAsStateWithLifecycle()
    val pendingResumeWifiPrompt by mainVm.pendingResumeWifiPrompt.collectAsStateWithLifecycle()
    val signatureMismatchPrompt by mainVm.signatureMismatchPrompt.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()
    val scrollState = rememberScrollState()
    val hairlineThresholdPx = with(density) { GlassHeaderMetrics.SCROLL_HAIRLINE_THRESHOLD_DP.dp.toPx().toInt() }
    val isScrolled by remember(scrollState, hairlineThresholdPx) {
        derivedStateOf { scrollState.value > hairlineThresholdPx }
    }

    var showClearRecentsConfirm by remember { mutableStateOf(false) }
    var showResetSettingsConfirm by remember { mutableStateOf(false) }
    var showGithubRepoDialog by remember { mutableStateOf(false) }
    var showWhatsNewDialog by remember { mutableStateOf(false) }
    var pendingInstallApk by remember { mutableStateOf<File?>(null) }
    var showInstallPermissionDialog by remember { mutableStateOf(false) }
    var compatibilityWarningDialog by remember { mutableStateOf<Pair<File, String>?>(null) }
    var appUpdatesCardTopPx by remember { mutableStateOf<Int?>(null) }
    var headerBodyHeightPx by remember { mutableIntStateOf(0) }
    var didScrollToUpdates by rememberSaveable(scrollToUpdates) { mutableStateOf(false) }
    val effectiveGithubRepo = savedGithubRepo.ifBlank { SupportConstants.GITHUB_REPO }

    val startInPlaceInstall: (File) -> Unit = { apkFile ->
        mainVm.installVerifiedApkInPlace(apkFile) { neededFile ->
            pendingInstallApk = neededFile
            showInstallPermissionDialog = true
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val queuedFile = pendingInstallApk
        pendingInstallApk = null
        if (queuedFile != null && AppUpdaterInstaller.canInstallPackages(context)) {
            mainVm.onAppResumedForPendingUpdate()
        } else if (queuedFile != null) {
            mainVm.showToast("Permission is needed to update Paperly in-place.", com.example.ui.components.MessageType.ERROR)
        }
    }

    LaunchedEffect(scrollToUpdates, appUpdatesCardTopPx, headerBodyHeightPx) {
        val targetY = appUpdatesCardTopPx ?: return@LaunchedEffect
        if (scrollToUpdates && !didScrollToUpdates && targetY > 0 && headerBodyHeightPx > 0) {
            didScrollToUpdates = true
            val topPaddingPx = headerBodyHeightPx + with(density) { 12.dp.roundToPx() }
            val scrollTarget = (targetY - topPaddingPx).coerceAtLeast(0)
            if (a11y.reduceMotion) {
                scrollState.scrollTo(scrollTarget)
            } else {
                scrollState.animateScrollTo(scrollTarget)
            }
        }
    }
    LaunchedEffect(showWhatsNewDialog) {
        if (showWhatsNewDialog) {
            mainVm.refreshReleaseChangelogs(silent = true)
        }
    }

    BackHandler(onBack = onNavigateBack)

    val accent = MaterialTheme.colorScheme.primary
    val installedVersion = remember(context) { AppUpdaterInstaller.getInstalledVersion(context) }
    val versionName = installedVersion.versionName.trim().removePrefix("v").removePrefix("V").ifBlank { "1.0" }
    val versionCode = installedVersion.versionCode

    val backdropLayer = if (!a11y.disableBackdropBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        rememberGraphicsLayer()
    } else {
        null
    }

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTablet = maxWidth >= 600.dp
            val isLandscapeCompact = maxHeight < 480.dp && maxWidth > maxHeight
            val topSafeInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
            val topSafeInsetDp = topSafeInsets.asPaddingValues().calculateTopPadding()
            val topGapDp = GlassHeaderMetrics.compactTopGapDp(
                isTablet = isTablet,
                isLandscapeCompact = isLandscapeCompact
            )
            val fadeEdgeHeightDp = GlassHeaderMetrics.FADE_EDGE_HEIGHT_DP.dp
            val bodyTopPaddingDp = if (headerBodyHeightPx > 0) {
                with(density) { headerBodyHeightPx.toDp() } + 10.dp
            } else {
                topSafeInsetDp + topGapDp + 62.dp + 10.dp
            }

            // Scrollable Settings Body (edge-to-edge behind pinned glass header)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (backdropLayer != null) {
                            Modifier.drawWithContent {
                                backdropLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(backdropLayer)
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .navigationBarsPadding()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = bodyTopPaddingDp,
                            bottom = 16.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                // 1. Theme
                GlassCard(
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency
                ) {
                    GlassSectionHeader(
                        icon = Icons.Outlined.Palette,
                        title = "Theme",
                        accent = accent
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            GlassChip(
                                label = mode.label,
                                selected = settings.themeMode == mode,
                                isDark = isDark,
                                reduceMotion = a11y.reduceMotion,
                                reduceTransparency = a11y.reduceTransparency,
                                onClick = { mainVm.setThemeMode(mode) }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = dynamicSupported) {
                                mainVm.setUseDynamicColor(!settings.useDynamicColor)
                            }
                            .padding(vertical = 4.dp)
                            .testTag("settings_dynamic_color_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Device Wallpaper Colors",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (dynamicSupported) {
                                    "Match Material You colors from your device theme"
                                } else {
                                    "Requires Android 12+; using Paperly Warm palette"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = dynamicSupported && settings.useDynamicColor,
                            onCheckedChange = { if (dynamicSupported) mainVm.setUseDynamicColor(it) },
                            enabled = dynamicSupported,
                            modifier = Modifier.testTag("settings_dynamic_color_switch")
                        )
                    }

                    if (dynamicSupported) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    mainVm.setMatchWallpaperUpdateColors(!settings.matchWallpaperUpdateColors)
                                }
                                .padding(vertical = 4.dp)
                                .testTag("settings_match_wallpaper_update_colors_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Match wallpaper colours",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tint the update dot, bubble, and card accents from your wallpaper",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.matchWallpaperUpdateColors,
                                onCheckedChange = { mainVm.setMatchWallpaperUpdateColors(it) },
                                modifier = Modifier.testTag("settings_match_wallpaper_update_colors_switch")
                            )
                        }
                    }
                }

                // 2. Default PDF Compression
                GlassCard(
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency
                ) {
                    GlassSectionHeader(
                        icon = Icons.Outlined.Compress,
                        title = "Default PDF Compression",
                        accent = accent
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompressionMode.entries.forEach { mode ->
                            GlassChip(
                                label = mode.label,
                                selected = settings.defaultCompression == mode,
                                isDark = isDark,
                                reduceMotion = a11y.reduceMotion,
                                reduceTransparency = a11y.reduceTransparency,
                                onClick = { mainVm.setDefaultCompression(mode) }
                            )
                        }
                    }
                    Text(
                        text = settings.defaultCompression.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 3. Default OCR Language (horizontally scrollable with soft edge fade)
                GlassCard(
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency
                ) {
                    GlassSectionHeader(
                        icon = Icons.Outlined.Translate,
                        title = "Default OCR Language",
                        accent = accent
                    )
                    val ocrScroll = rememberScrollState()
                    val showLeftFade = ocrScroll.value > 4
                    val showRightFade = ocrScroll.value < ocrScroll.maxValue - 4
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                if (showLeftFade || showRightFade) {
                                    val leftStop = if (showLeftFade) 0.08f else 0f
                                    val rightStop = if (showRightFade) 0.92f else 1f
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            0f to if (showLeftFade) Color.Transparent else Color.Black,
                                            leftStop to Color.Black,
                                            rightStop to Color.Black,
                                            1f to if (showRightFade) Color.Transparent else Color.Black
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                }
                            }
                            .horizontalScroll(ocrScroll),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OcrLanguage.entries.forEach { lang ->
                            GlassChip(
                                label = lang.label,
                                selected = settings.defaultOcrLanguage == lang,
                                isDark = isDark,
                                reduceMotion = a11y.reduceMotion,
                                reduceTransparency = a11y.reduceTransparency,
                                onClick = { mainVm.setDefaultOcrLanguage(lang) }
                            )
                        }
                    }
                }

                // 4. Default Page Size (Images to PDF)
                GlassCard(
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency
                ) {
                    GlassSectionHeader(
                        icon = Icons.Outlined.Description,
                        title = "Default Page Size (Images to PDF)",
                        accent = accent
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PdfPageSize.entries.forEach { sz ->
                            GlassChip(
                                label = sz.label,
                                selected = settings.defaultPageSize == sz,
                                isDark = isDark,
                                reduceMotion = a11y.reduceMotion,
                                reduceTransparency = a11y.reduceTransparency,
                                onClick = { mainVm.setDefaultPageSize(sz) }
                            )
                        }
                    }
                }

                // 5. Recent Files + Reset Settings
                GlassCard(
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency
                ) {
                    GlassSectionHeader(
                        icon = Icons.Outlined.DeleteOutline,
                        title = "Data & Preferences",
                        accent = accent
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Ask for file name before saving",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Show a quick Save sheet to review or rename Paperly1, Paperly2 files before saving.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassChip(
                                label = "On",
                                selected = settings.askFileNameBeforeSaving,
                                isDark = isDark,
                                reduceMotion = a11y.reduceMotion,
                                reduceTransparency = a11y.reduceTransparency,
                                modifier = Modifier.testTag("settings_ask_filename_on_chip"),
                                onClick = { mainVm.setAskFileNameBeforeSaving(true) }
                            )
                            GlassChip(
                                label = "Off",
                                selected = !settings.askFileNameBeforeSaving,
                                isDark = isDark,
                                reduceMotion = a11y.reduceMotion,
                                reduceTransparency = a11y.reduceTransparency,
                                modifier = Modifier.testTag("settings_ask_filename_off_chip"),
                                onClick = { mainVm.setAskFileNameBeforeSaving(false) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Watermark scans & collages",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Adds \"Made in Paperly\" corner badge to Scanner & Page Composer exports.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = settings.watermarkScansAndCollages,
                            onCheckedChange = { mainVm.setWatermarkScansAndCollages(it) },
                            modifier = Modifier.testTag("settings_watermark_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    val clearShape = RoundedCornerShape(16.dp)
                    Surface(
                        color = if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.56f),
                        shape = clearShape,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(clearShape)
                            .clickable { showClearRecentsConfirm = true }
                            .testTag("settings_clear_recents_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "Clear Recent Files List",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = accent
                            )
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(
                            onClick = { showResetSettingsConfirm = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_reset_defaults_button")
                        ) {
                            Text(
                                text = "Reset all settings to default",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 6. Help & Support (placed right above the Privacy card)
                GlassCard(
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency
                ) {
                    GlassSectionHeader(
                        icon = Icons.Outlined.HelpOutline,
                        title = "Help & Support",
                        accent = accent
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Contact the admin",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "We read every message. Typical reply within a few days.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // a) Email Support
                    GlassRow(
                        title = "Email Support",
                        subtitle = "Questions, bugs or feature requests",
                        accessibilityLabel = "Email support, opens your mail app",
                        isDark = isDark,
                        reduceMotion = a11y.reduceMotion,
                        reduceTransparency = a11y.reduceTransparency,
                        onClick = {
                            openSupportEmail(
                                context = context,
                                versionName = versionName,
                                onFallbackCopied = {
                                    mainVm.showToast("No mail app found. Email copied instead.")
                                }
                            )
                        },
                        leadingContent = {
                            GlassIconBadge(isDark = isDark, tint = accent) {
                                SupportMailIcon(tint = accent)
                            }
                        },
                        trailingAction = {
                            Surface(
                                color = accent.copy(alpha = if (isDark) 0.22f else 0.12f),
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable {
                                        copyTextToClipboard(
                                            context = context,
                                            label = "Support Email",
                                            text = SupportConstants.SUPPORT_EMAIL
                                        )
                                        mainVm.showToast("Email copied")
                                    }
                                    .testTag("settings_copy_email_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.ContentCopy,
                                        contentDescription = "Copy email",
                                        tint = accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Copy email",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent
                                    )
                                }
                            }
                            Spacer(Modifier.width(4.dp))
                        },
                        trailingChevron = {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    // b) Instagram
                    GlassRow(
                        title = "Chat on Instagram",
                        subtitle = "Message the developer",
                        accessibilityLabel = "Chat on Instagram, opens Instagram in browser",
                        isDark = isDark,
                        reduceMotion = a11y.reduceMotion,
                        reduceTransparency = a11y.reduceTransparency,
                        onClick = {
                            openExternalUrl(context, SupportConstants.INSTAGRAM_URL) {
                                mainVm.showToast("Unable to open Instagram link.", com.example.ui.components.MessageType.ERROR)
                            }
                        },
                        leadingContent = {
                            GlassIconBadge(isDark = isDark, tint = accent) {
                                SupportInstagramIcon(tint = accent)
                            }
                        },
                        trailingChevron = {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )

                    // c) Buy Me a Coffee (highlighted warm yellow-orange glass card)
                    val coffeeTint = if (isDark) {
                        Color(0xFFFFA726).copy(alpha = 0.16f)
                    } else {
                        Color(0xFFFFB74D).copy(alpha = 0.24f)
                    }
                    val coffeeBorder = if (isDark) {
                        Color(0xFFFFB74D).copy(alpha = 0.42f)
                    } else {
                        Color(0xFFE68A1E).copy(alpha = 0.48f)
                    }
                    val coffeeIconColor = if (isDark) Color(0xFFFFCC80) else Color(0xFFB54708)

                    GlassRow(
                        title = "Support the developer",
                        subtitle = "Buy me a coffee \u2615",
                        accessibilityLabel = "Support the developer, buy me a coffee, opens browser",
                        isDark = isDark,
                        reduceMotion = a11y.reduceMotion,
                        reduceTransparency = a11y.reduceTransparency,
                        highlightTint = coffeeTint,
                        highlightBorder = coffeeBorder,
                        onClick = {
                            openExternalUrl(context, SupportConstants.COFFEE_URL) {
                                mainVm.showToast("Unable to open Buy Me a Coffee link.", com.example.ui.components.MessageType.ERROR)
                            }
                        },
                        leadingContent = {
                            GlassIconBadge(
                                isDark = isDark,
                                tint = coffeeIconColor,
                                containerColor = if (isDark) {
                                    Color(0xFFFFB74D).copy(alpha = 0.20f)
                                } else {
                                    Color(0xFFFFE0B2).copy(alpha = 0.85f)
                                }
                            ) {
                                SupportCoffeeIcon(tint = coffeeIconColor)
                            }
                        },
                        trailingChevron = {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = coffeeIconColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )

                    // d) ⭐ Rate on GitHub
                    val starTint = if (isDark) {
                        Color(0xFFFACC15).copy(alpha = 0.14f)
                    } else {
                        Color(0xFFFEF08A).copy(alpha = 0.35f)
                    }
                    val starBorder = if (isDark) {
                        Color(0xFFFACC15).copy(alpha = 0.38f)
                    } else {
                        Color(0xFFD97706).copy(alpha = 0.42f)
                    }
                    val starIconColor = if (isDark) Color(0xFFFDE047) else Color(0xFFD97706)
                    val githubRepoUrl = if (effectiveGithubRepo.isNotBlank() && effectiveGithubRepo.contains('/')) {
                        "https://github.com/${effectiveGithubRepo.trim().trim('/')}"
                    } else {
                        SupportConstants.GITHUB_REPO_URL
                    }

                    GlassRow(
                        title = "\u2B50 Rate on GitHub",
                        subtitle = "Give Paperly a star on GitHub",
                        accessibilityLabel = "Rate on GitHub, opens Paperly repository in browser",
                        isDark = isDark,
                        reduceMotion = a11y.reduceMotion,
                        reduceTransparency = a11y.reduceTransparency,
                        highlightTint = starTint,
                        highlightBorder = starBorder,
                        onClick = {
                            openExternalUrl(context, githubRepoUrl) {
                                mainVm.showToast("Unable to open GitHub link.", com.example.ui.components.MessageType.ERROR)
                            }
                        },
                        leadingContent = {
                            GlassIconBadge(
                                isDark = isDark,
                                tint = starIconColor,
                                containerColor = if (isDark) {
                                    Color(0xFFFACC15).copy(alpha = 0.20f)
                                } else {
                                    Color(0xFFFEF3C7).copy(alpha = 0.90f)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = starIconColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        trailingChevron = {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = starIconColor,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("settings_rate_github_row")
                    )
                }

                // 7. Privacy Card (tinted glass card with shield icon)
                GlassCard(
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency,
                    tintColor = accent.copy(alpha = if (isDark) 0.10f else 0.08f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            GlassIconBadge(isDark = isDark, tint = accent) {
                                Icon(
                                    Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "100% On-Device Privacy",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "All document processing happens on your device. Paperly handles every PDF, Word document, spreadsheet, image, and OCR scan locally with zero uploads. The only internet use is the optional update check, which sends no personal data.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Hide protected PDFs in recents and screenshots",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Applies FLAG_SECURE on password dialogs and locked PDF screens so previews are hidden in Recents and screenshots.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.hideProtectedPdfsInRecentsAndScreenshots,
                                onCheckedChange = { mainVm.setHideProtectedPdfsInRecentsAndScreenshots(it) },
                                modifier = Modifier.testTag("settings_hide_protected_switch")
                            )
                        }
                    }
                }

                // 7b. Made in India Badge Card (above About Paperly)
                val tricolourGradient = Brush.horizontalGradient(
                    colors = listOf(
                        BrandConstants.IndiaSaffron,
                        if (isDark) Color.White.copy(alpha = 0.85f) else Color(0xFFEAEAEA),
                        BrandConstants.IndiaGreen
                    )
                )
                GlassCard(
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency,
                    modifier = Modifier.testTag("settings_made_in_india_card")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(tricolourGradient)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isDark) Color.White.copy(alpha = 0.08f)
                                    else Color.White.copy(alpha = 0.72f)
                                )
                                .border(
                                    1.dp,
                                    if (isDark) Color.White.copy(alpha = 0.14f)
                                    else Color.Black.copy(alpha = 0.08f),
                                    RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            IndiaFlagBadge(
                                reduceMotion = a11y.reduceMotion,
                                width = 34.dp
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = BrandConstants.MADE_IN_INDIA_TITLE,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = BrandConstants.SLOGAN,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = accent
                            )
                            Text(
                                text = BrandConstants.MADE_IN_INDIA_SUBTITLE,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(tricolourGradient)
                    )
                }

                // 8. Dedicated App Updates Card (right above About Paperly)
                Box(
                    modifier = Modifier.onGloballyPositioned { coords ->
                        appUpdatesCardTopPx = coords.positionInParent().y.toInt()
                    }
                ) {
                    AppUpdatesGlassCard(
                        settings = settings,
                        updateState = updateState,
                        effectiveGithubRepo = effectiveGithubRepo,
                        showWhatsNewBadge = showWhatsNewBadge,
                        hasUpdateDot = sharedUpdateState.showNotificationDot,
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        onCheckForUpdates = {
                            if (effectiveGithubRepo.isBlank()) {
                                showGithubRepoDialog = true
                            } else {
                                mainVm.checkForAppUpdates()
                            }
                        },
                        onToggleAutoCheck = { mainVm.setAutoCheckUpdatesOnLaunch(it) },
                        onToggleWifiOnly = { mainVm.setDownloadUpdatesOnWifiOnly(it) },
                        onToggleShowBubbleOnHome = { mainVm.setShowUpdateBubbleOnHome(it) },
                    onDownloadUpdate = { available ->
                        mainVm.downloadAndPrepareAppUpdate(
                            available = available,
                            onFallbackOpenReleaseUrl = { releaseUrl ->
                                openExternalUrl(context, releaseUrl) {
                                    mainVm.showToast("Unable to open GitHub release link.", com.example.ui.components.MessageType.ERROR)
                                }
                            },
                            onReadyToInstall = { apkFile, warning, isSigMismatch ->
                                if (isSigMismatch && warning != null) {
                                    // ViewModel updates signatureMismatchPrompt cleanly
                                } else if (warning != null) {
                                    compatibilityWarningDialog = apkFile to warning
                                } else {
                                    startInPlaceInstall(apkFile)
                                }
                            }
                        )
                    },
                    onLaterUpdate = { mainVm.dismissAvailableUpdate() },
                    onPauseDownload = { mainVm.pauseUpdateDownload() },
                    onResumeDownload = {
                        mainVm.resumePausedUpdateDownload(
                            onReadyToInstall = { apkFile, warning, isSigMismatch ->
                                if (!isSigMismatch && warning != null) {
                                    compatibilityWarningDialog = apkFile to warning
                                } else if (!isSigMismatch) {
                                    startInPlaceInstall(apkFile)
                                }
                            }
                        )
                    },
                    onCancelDownload = { mainVm.cancelUpdateDownload() },
                    onInstallApk = { apkFile -> startInPlaceInstall(apkFile) },
                    onOpenSignatureMismatchDialog = { file, msg ->
                        compatibilityWarningDialog = null
                        mainVm.openSignatureMismatchDialog(file, msg)
                    },
                    onOpenReleaseBrowser = { releaseUrl ->
                        openExternalUrl(context, releaseUrl) {
                            mainVm.showToast("Unable to open GitHub release link.", com.example.ui.components.MessageType.ERROR)
                        }
                    },
                    onEditGithubRepo = { showGithubRepoDialog = true },
                    onOpenWhatsNew = { showWhatsNewDialog = true }
                )
                }

                // 9. About Paperly Card
                GlassCard(
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PaperlyLogo(size = 44.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Paperly",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                Surface(
                                    color = accent.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(99.dp),
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                ) {
                                    Text(
                                        text = "Version $versionName (Build $versionCode)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Every document, made simple.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Made with \u2764\uFE0F by Prathap",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    GlassRow(
                        title = "What's new",
                        subtitle = "Changes in v1.18.2+ and every new release",
                        accessibilityLabel = "View release notes for version $versionName and v1.18.2 onward",
                        isDark = isDark,
                        reduceMotion = a11y.reduceMotion,
                        reduceTransparency = a11y.reduceTransparency,
                        onClick = { showWhatsNewDialog = true },
                        leadingContent = {
                            GlassIconBadge(isDark = isDark, tint = accent) {
                                Icon(
                                    Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        trailingChevron = {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier.testTag("settings_whats_new_row")
                    )

                    GlassRow(
                        title = "App Welcome Tour",
                        subtitle = "Replay the 4-step Paperly quick guide",
                        accessibilityLabel = "Replay the 4-step Paperly welcome tour",
                        isDark = isDark,
                        reduceMotion = a11y.reduceMotion,
                        reduceTransparency = a11y.reduceTransparency,
                        onClick = {
                            mainVm.reopenOnboardingTour()
                            onNavigateBack()
                        },
                        leadingContent = {
                            GlassIconBadge(isDark = isDark, tint = accent) {
                                Icon(
                                    Icons.Outlined.HelpOutline,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        },
                        trailingChevron = {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier.testTag("settings_replay_tour_row")
                    )
                }

                Spacer(Modifier.height(8.dp))
                }
            }

            // Pinned Compact Liquid Glass Settings Header with Blur + Gradient Bottom Fade
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
            ) {
                GradientGlassOverlayBackdrop(
                    isDark = isDark,
                    a11y = a11y,
                    backdropLayer = backdropLayer,
                    fadeDirection = GlassFadeEdgeDirection.BOTTOM,
                    fadeHeight = fadeEdgeHeightDp,
                    backdropOffsetYPx = 0f,
                    showHairline = isScrolled,
                    modifier = Modifier.matchParentSize()
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { headerBodyHeightPx = it.height }
                            .windowInsetsPadding(
                                topSafeInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                            )
                            .padding(top = topGapDp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_back_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Settings",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Spacer(modifier = Modifier.fillMaxWidth().height(fadeEdgeHeightDp))
                }
            }
        }
    }

    if (showClearRecentsConfirm) {
        AlertDialog(
            onDismissRequest = { showClearRecentsConfirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Clear recent files?") },
            text = { Text("This removes your recent files list from Paperly. Your documents on device storage will not be deleted.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearRecentsConfirm = false
                        mainVm.clearRecentFiles()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearRecentsConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showResetSettingsConfirm) {
        AlertDialog(
            onDismissRequest = { showResetSettingsConfirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Reset all settings?") },
            text = { Text("Reset Theme, PDF Compression, OCR Language, and Page Size back to their defaults?") },
            confirmButton = {
                Button(
                    onClick = {
                        showResetSettingsConfirm = false
                        mainVm.resetAllSettings()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetSettingsConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showGithubRepoDialog) {
        var repoDraft by remember(effectiveGithubRepo) { mutableStateOf(effectiveGithubRepo) }
        AlertDialog(
            onDismissRequest = { showGithubRepoDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("GitHub Release Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter your GitHub repository (e.g. username/Paperly or full GitHub URL) to check GitHub Releases for new app updates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = repoDraft,
                        onValueChange = { repoDraft = it },
                        label = { Text("GitHub repo or URL") },
                        placeholder = { Text("uniqueprince02/Paperly") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGithubRepoDialog = false
                        mainVm.saveGithubRepo(
                            rawInput = repoDraft,
                            checkAfterSave = true
                        )
                    },
                    enabled = repoDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("Save & Check")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showGithubRepoDialog = false
                    if (effectiveGithubRepo.isBlank()) {
                        mainVm.checkForAppUpdates()
                    }
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showInstallPermissionDialog && pendingInstallApk != null) {
        val queuedFile = pendingInstallApk
        AlertDialog(
            onDismissRequest = { showInstallPermissionDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Allow Paperly to install updates") },
            text = {
                Text(
                    "Grant permission in Android settings so newer versions install directly over your existing app without deleting it or losing your files. Paperly will resume installing automatically when you return."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showInstallPermissionDialog = false
                        if (queuedFile != null) {
                            mainVm.queueInstallAfterPermissionGrant(queuedFile)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            runCatching {
                                unknownSourcesLauncher.launch(
                                    AppUpdaterInstaller.createInstallPermissionSettingsIntent(context)
                                )
                            }.onFailure {
                                mainVm.showToast("Unable to open Install unknown apps settings.", com.example.ui.components.MessageType.ERROR)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("Allow & Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showInstallPermissionDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val wifiAvail = pendingWifiPrompt
    if (wifiAvail != null || pendingResumeWifiPrompt) {
        val sizeMbLabel = wifiAvail?.apkSizeBytes?.let { bytes ->
            val mb = bytes / (1024f * 1024f)
            " %.1f MB".format(mb)
        }.orEmpty()
        AlertDialog(
            onDismissRequest = { mainVm.dismissWifiDownloadPrompt() },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Download$sizeMbLabel on mobile data?") },
            text = {
                Text("\"Download on Wi-Fi only\" is turned on. Do you want to download this update using mobile data now?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pendingResumeWifiPrompt) {
                            mainVm.resumePausedUpdateDownload(allowMeteredBypass = true)
                        } else if (wifiAvail != null) {
                            mainVm.downloadAndPrepareAppUpdate(
                                available = wifiAvail,
                                allowMeteredBypass = true
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("Download anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { mainVm.dismissWifiDownloadPrompt() }) {
                    Text("Wait for Wi-Fi")
                }
            }
        )
    }

    val sigMismatch = signatureMismatchPrompt
    if (sigMismatch != null) {
        val (apkFile, _) = sigMismatch
        SignatureMismatchDialog(
            accent = accent,
            onOpenInstallFile = {
                mainVm.dismissSignatureMismatchDialog()
                AppUpdaterInstaller.openApkWithSystemViewer(context, apkFile).onFailure { err ->
                    mainVm.showToast(err.message ?: "Unable to open install file.", com.example.ui.components.MessageType.ERROR)
                }
            },
            onDismiss = { mainVm.dismissSignatureMismatchDialog() }
        )
    }

    if (showWhatsNewDialog) {
        WhatsNewDialog(
            installedVersionName = versionName,
            changelogs = releaseChangelogs,
            isRefreshing = isRefreshingChangelogs,
            accent = accent,
            onRefresh = { mainVm.refreshReleaseChangelogs(silent = false) },
            onOpenReleaseUrl = { releaseUrl ->
                openExternalUrl(context, releaseUrl) {
                    mainVm.showToast(
                        "Unable to open GitHub release link.",
                        com.example.ui.components.MessageType.ERROR
                    )
                }
            },
            onDismiss = {
                showWhatsNewDialog = false
                mainVm.markWhatsNewSeen()
            }
        )
    }

    val compatPair = compatibilityWarningDialog
    if (compatPair != null) {
        val (apkFile, warningText) = compatPair
        AlertDialog(
            onDismissRequest = { compatibilityWarningDialog = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Update Compatibility Check") },
            text = { Text(warningText) },
            confirmButton = {
                Button(
                    onClick = {
                        compatibilityWarningDialog = null
                        startInPlaceInstall(apkFile)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("Install Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { compatibilityWarningDialog = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun GlassSectionHeader(
    icon: ImageVector,
    title: String,
    accent: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun GlassIconBadge(
    isDark: Boolean,
    tint: Color,
    containerColor: Color? = null,
    content: @Composable () -> Unit
) {
    val bg = containerColor ?: tint.copy(alpha = if (isDark) 0.18f else 0.12f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, tint.copy(alpha = 0.25f), CircleShape)
    ) {
        content()
    }
}

private fun openSupportEmail(
    context: Context,
    versionName: String,
    onFallbackCopied: () -> Unit
) {
    val body = "Hi, I need help with:\n\n\nApp: Paperly\nVersion: $versionName"
    val mailUri = Uri.parse(
        "mailto:${SupportConstants.SUPPORT_EMAIL}" +
            "?subject=${Uri.encode(SupportConstants.SUPPORT_EMAIL_SUBJECT)}" +
            "&body=${Uri.encode(body)}"
    )
    val intent = Intent(Intent.ACTION_SENDTO, mailUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        copyTextToClipboard(context, "Support Email", SupportConstants.SUPPORT_EMAIL)
        onFallbackCopied()
    } catch (_: Exception) {
        copyTextToClipboard(context, "Support Email", SupportConstants.SUPPORT_EMAIL)
        onFallbackCopied()
    }
}

private fun openExternalUrl(
    context: Context,
    url: String,
    onError: () -> Unit
) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        onError()
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}
