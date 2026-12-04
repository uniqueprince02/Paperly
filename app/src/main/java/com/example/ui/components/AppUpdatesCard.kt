package com.example.ui.components

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppSettings
import com.example.service.AppUpdaterInstaller
import com.example.service.UpdateErrorKind
import com.example.viewmodel.AppUpdateUiState
import java.io.File
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppUpdatesGlassCard(
    settings: AppSettings,
    updateState: AppUpdateUiState,
    effectiveGithubRepo: String,
    showWhatsNewBadge: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onCheckForUpdates: () -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onDownloadUpdate: (AppUpdateUiState.Available) -> Unit,
    onLaterUpdate: () -> Unit,
    onPauseDownload: () -> Unit,
    onResumeDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: (File) -> Unit,
    onOpenSignatureMismatchDialog: (File, String) -> Unit,
    onOpenReleaseBrowser: (String) -> Unit,
    onEditGithubRepo: () -> Unit,
    onOpenWhatsNew: () -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val installedVersion = remember(context) { AppUpdaterInstaller.getInstalledVersion(context) }
    val versionName = installedVersion.versionName.trim().removePrefix("v").removePrefix("V").ifBlank { "1.0" }
    val installedVersionCode = installedVersion.versionCode
    val lastCheckedLabel = remember(settings.lastUpdateCheckMs) {
        formatLastCheckedLabel(settings.lastUpdateCheckMs)
    }

    GlassCard(
        isDark = isDark,
        reduceTransparency = reduceTransparency,
        modifier = Modifier.testTag("settings_app_updates_card")
    ) {
        // Header row with title, current version pill, repo edit button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "App Updates",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        Surface(
                            color = accent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Text(
                                text = "Installed: v$versionName ($installedVersionCode)",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Last checked: $lastCheckedLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onEditGithubRepo,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("settings_edit_github_repo_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Configure update source repository",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Optional "What's new" banner after upgrading
        if (showWhatsNewBadge) {
            Surface(
                color = accent.copy(alpha = if (isDark) 0.18f else 0.10f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenWhatsNew)
                    .testTag("settings_whats_new_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Updated to v$versionName — Tap to see What's new",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Dynamic updater state panel (polite live region for progress/status accessibility)
        Surface(
            color = if (isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.62f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                1.dp,
                if (isDark) Color.White.copy(alpha = 0.12f) else accent.copy(alpha = 0.18f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (updateState) {
                    AppUpdateUiState.Idle -> {
                        Text(
                            text = "Source: $effectiveGithubRepo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onCheckForUpdates,
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_check_updates_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Check for updates")
                        }
                    }

                    AppUpdateUiState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Checking GitHub Releases for updates...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    is AppUpdateUiState.NotAvailable -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Up to date",
                                tint = Color(0xFF1E7E48),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = updateState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedButton(
                            onClick = onCheckForUpdates,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_check_updates_button")
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Check again")
                        }
                    }

                    is AppUpdateUiState.Available -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val cleanAvailableVersion = updateState.latestVersion.trim().removePrefix("v").removePrefix("V")
                                Text(
                                    text = "Update v$cleanAvailableVersion available",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                                val metaParts = buildList {
                                    updateState.versionCode?.let { add("Build $it") }
                                    updateState.apkSizeBytes?.let { add(formatSizeMb(it)) }
                                    if (updateState.releaseDate.isNotBlank()) add(updateState.releaseDate)
                                }
                                if (metaParts.isNotEmpty()) {
                                    Text(
                                        text = metaParts.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onOpenReleaseBrowser(updateState.releaseUrl) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_open_release_browser_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open GitHub release page",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (updateState.releaseNotes.isNotBlank()) {
                            ReleaseNotesBox(
                                notes = updateState.releaseNotes,
                                versionKey = updateState.latestVersion,
                                isDark = isDark,
                                accent = accent
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { onDownloadUpdate(updateState) },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_download_update_button")
                            ) {
                                Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Download & Update")
                            }
                            if (!updateState.mandatory) {
                                OutlinedButton(
                                    onClick = onLaterUpdate,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_later_update_button")
                                ) {
                                    Text("Later")
                                }
                            }
                        }
                    }

                    is AppUpdateUiState.Downloading -> {
                        val pctText = updateState.progressFraction?.let { "${(it * 100).toInt()}%" } ?: "..."
                        val downloadedText = formatSizeMb(updateState.downloadedBytes)
                        val totalText = if (updateState.totalBytes > 0L) formatSizeMb(updateState.totalBytes) else "?"
                        val speedText = if (updateState.isPaused) {
                            "Paused"
                        } else if (updateState.speedBytesPerSec > 0L) {
                            formatSpeed(updateState.speedBytesPerSec)
                        } else {
                            "Starting..."
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (updateState.isPaused) {
                                    "Paused ${updateState.latestVersion} ($pctText)"
                                } else {
                                    "Downloading ${updateState.latestVersion} ($pctText)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = speedText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = accent
                            )
                        }

                        val frac = updateState.progressFraction
                        if (frac != null) {
                            LinearProgressIndicator(
                                progress = { frac },
                                color = accent,
                                trackColor = accent.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                            )
                        } else {
                            LinearProgressIndicator(
                                color = accent,
                                trackColor = accent.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                            )
                        }

                        Text(
                            text = "$downloadedText / $totalText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (updateState.isPaused) {
                                Button(
                                    onClick = onResumeDownload,
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_resume_download_button")
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Resume")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onPauseDownload,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_pause_download_button")
                                ) {
                                    Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pause")
                                }
                            }
                            TextButton(
                                onClick = onCancelDownload,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_cancel_download_button")
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cancel")
                            }
                        }
                    }

                    is AppUpdateUiState.ReadyToInstall -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (updateState.isSignatureMismatch) {
                                    Icons.Outlined.ErrorOutline
                                } else {
                                    Icons.Outlined.VerifiedUser
                                },
                                contentDescription = null,
                                tint = if (updateState.isSignatureMismatch) MaterialTheme.colorScheme.error else Color(0xFF1E7E48),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = when {
                                    updateState.isSignatureMismatch ->
                                        "Key mismatch detected for ${updateState.latestVersion}"
                                    updateState.verifiedSha256 ->
                                        "Verified (SHA-256). Tap Install"
                                    else ->
                                        "Update ${updateState.latestVersion} ready. Tap Install"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (!updateState.compatibilityWarning.isNullOrBlank()) {
                            Text(
                                text = updateState.compatibilityWarning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (updateState.isSignatureMismatch) {
                                Button(
                                    onClick = {
                                        onOpenSignatureMismatchDialog(
                                            updateState.apkFile,
                                            updateState.compatibilityWarning.orEmpty()
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_resolve_sig_mismatch_button")
                                ) {
                                    Text("How to update")
                                }
                            } else {
                                Button(
                                    onClick = { onInstallApk(updateState.apkFile) },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_install_update_button")
                                ) {
                                    Text("Install")
                                }
                            }
                        }
                    }

                    is AppUpdateUiState.Installing -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Installing Paperly ${updateState.latestVersion}...",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    is AppUpdateUiState.InstalledDone -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Installed",
                                tint = Color(0xFF1E7E48),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Paperly ${updateState.latestVersion} installed",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = onOpenWhatsNew,
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("What's new")
                        }
                    }

                    is AppUpdateUiState.Error -> {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (updateState.kind == UpdateErrorKind.OFFLINE) {
                                    Icons.Outlined.WifiOff
                                } else {
                                    Icons.Outlined.ErrorOutline
                                },
                                contentDescription = "Update error",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = updateState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!updateState.howToFix.isNullOrBlank()) {
                                    Text(
                                        text = updateState.howToFix,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onCheckForUpdates,
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_retry_updates_button")
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Toggle 1: Auto-check when app opens (default off)
        UpdaterToggleRow(
            title = "Auto-check on launch",
            subtitle = "Quietly checks GitHub Releases on launch when online",
            checked = settings.autoCheckUpdatesOnLaunch,
            onCheckedChange = onToggleAutoCheck,
            testTag = "settings_auto_check_updates_switch"
        )

        // Toggle 2: Wi-Fi only (default on)
        UpdaterToggleRow(
            title = "Download on Wi-Fi only",
            subtitle = "Ask for confirmation before downloading APKs on mobile data",
            checked = settings.downloadUpdatesOnWifiOnly,
            onCheckedChange = onToggleWifiOnly,
            testTag = "settings_wifi_only_updates_switch"
        )
    }
}

@Composable
private fun UpdaterToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ReleaseNotesBox(
    notes: String,
    versionKey: String,
    isDark: Boolean,
    accent: Color
) {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val collapsedMax = (screenHeightDp * 0.30f).coerceIn(132f, 240f).dp
    val expandedMax = (screenHeightDp * 0.56f).coerceIn(240f, 440f).dp
    var expanded by remember(versionKey, notes) { mutableStateOf(false) }
    var isOverflowing by remember(versionKey, notes) { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(scrollState.maxValue) {
        if (scrollState.maxValue > 0) {
            isOverflowing = true
        }
    }

    val containerBg = if (isDark) Color(0xFF161A22) else Color(0xFFF6F7FB)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            color = containerBg,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                1.dp,
                if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = if (expanded) expandedMax else collapsedMax)
            ) {
                Text(
                    text = notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(10.dp)
                )
                if (!expanded && scrollState.canScrollForward) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(28.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        containerBg.copy(alpha = 0f),
                                        containerBg
                                    )
                                )
                            )
                    )
                }
            }
        }
        if (isOverflowing || expanded) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier
                    .align(Alignment.End)
                    .heightIn(min = 48.dp)
                    .testTag("settings_release_notes_toggle")
            ) {
                Text(
                    text = if (expanded) "Show less" else "Show more",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }
        }
    }
}

@Composable
fun SignatureMismatchDialog(
    accent: Color,
    onOpenInstallFile: () -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("signature_mismatch_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "Different Signing Key",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "This update was signed with a different key, so Android cannot update over the installed app. Uninstall Paperly once, then install this version. Future updates will install normally.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onOpenInstallFile,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("sig_mismatch_open_apk_button")
                ) {
                    Text("Open install file")
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
fun WhatsNewDialog(
    versionName: String,
    accent: Color,
    onDismiss: () -> Unit
) {
    val cleanVersion = versionName.trim().removePrefix("v").removePrefix("V")
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("What's new in Paperly v$cleanVersion") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "• In-app Download & Update in Settings with resumable downloads, SHA-256 verification, and PackageInstaller support (preserves all settings & files).",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "• Responsive layout refinements across all screen sizes and font scales, plus dynamic document filter chips.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) {
                Text("Got it")
            }
        }
    )
}

private fun formatSizeMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024f * 1024f)
    return if (mb >= 10f) "%.1f MB".format(mb) else "%.2f MB".format(mb)
}

private fun formatSpeed(bytesPerSec: Long): String {
    val kb = bytesPerSec / 1024f
    return if (kb >= 1024f) {
        "%.1f MB/s".format(kb / 1024f)
    } else {
        "${kb.toInt().coerceAtLeast(1)} KB/s"
    }
}

private fun formatLastCheckedLabel(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Never"
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86400L -> "${diffSec / 3600L}h ago"
        else -> DateFormat.format("MMM d, h:mm a", Date(timestampMs)).toString()
    }
}
