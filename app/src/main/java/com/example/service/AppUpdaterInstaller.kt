package com.example.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

data class InstalledAppVersionInfo(
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val signingCertSha256: String?
)

sealed interface InstallStatusEvent {
    data class UserConfirmationNeeded(val confirmIntent: Intent) : InstallStatusEvent
    data object Success : InstallStatusEvent
    data class Failure(
        val kind: UpdateErrorKind,
        val message: String,
        val howToFix: String? = null
    ) : InstallStatusEvent
}

object AppUpdaterInstaller {

    const val ACTION_INSTALL_STATUS = "com.example.paperly.ACTION_UPDATE_INSTALL_STATUS"

    private val _installEvents = MutableSharedFlow<InstallStatusEvent>(extraBufferCapacity = 8)
    val installEvents: SharedFlow<InstallStatusEvent> = _installEvents.asSharedFlow()

    internal fun emitStatusEvent(event: InstallStatusEvent) {
        _installEvents.tryEmit(event)
    }

    fun getInstalledVersion(context: Context): InstalledAppVersionInfo {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, flags)
            }
        }.getOrNull()

        val versionCode = pkgInfo?.let { PackageInfoCompat.getLongVersionCode(it).toInt() }
            ?: BuildConfig.VERSION_CODE
        val versionName = pkgInfo?.versionName ?: BuildConfig.VERSION_NAME
        val certSha = pkgInfo?.let { UpdateCheckerService.extractSignerDigests(it).firstOrNull() }
        return InstalledAppVersionInfo(
            packageName = context.packageName,
            versionName = versionName,
            versionCode = versionCode,
            signingCertSha256 = certSha
        )
    }

    fun canInstallPackages(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun createInstallPermissionSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    /**
     * Installs [apkFile] over the existing app using Android PackageInstaller sessions so internal
     * settings, counters, recent files, and stars are preserved across the upgrade.
     */
    suspend fun installApk(context: Context, apkFile: File): Result<Unit> = withContext(Dispatchers.IO) {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("Update APK file is missing."))
        }

        if (!canInstallPackages(context)) {
            return@withContext Result.failure(
                SecurityException("Install permission is needed before updating Paperly.")
            )
        }

        runCatching {
            val packageInstaller = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }

            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)
            try {
                FileInputStream(apkFile).use { input ->
                    session.openWrite("paperly_update.apk", 0L, apkFile.length()).use { out ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                        }
                        session.fsync(out)
                    }
                }

                val callbackIntent = Intent(context, UpdateInstallStatusReceiver::class.java).apply {
                    action = ACTION_INSTALL_STATUS
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val statusPendingIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    callbackIntent,
                    flags
                )
                session.commit(statusPendingIntent.intentSender)
            } catch (t: Throwable) {
                runCatching { session.abandon() }
                throw t
            } finally {
                session.close()
            }
        }
    }

    /**
     * Fallback action opening the APK directly with the Android package installer via FileProvider
     * (used e.g. from the signature-mismatch recovery flow after backing up settings).
     */
    fun openApkWithSystemViewer(context: Context, apkFile: File): Result<Unit> = runCatching {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }
}

class UpdateInstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AppUpdaterInstaller.ACTION_INSTALL_STATUS) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val rawMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    AppUpdaterInstaller.emitStatusEvent(InstallStatusEvent.UserConfirmationNeeded(confirmIntent))
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                UpdateCheckerService.cleanupOldUpdates(context, keepFilePath = null, maxAgeDays = 0L)
                AppUpdaterInstaller.emitStatusEvent(InstallStatusEvent.Success)
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                AppUpdaterInstaller.emitStatusEvent(
                    InstallStatusEvent.Failure(
                        kind = UpdateErrorKind.SIGNATURE_MISMATCH,
                        message = "This update was signed with a different key, so Android cannot update over the installed app.",
                        howToFix = "Uninstall Paperly once, then install this version. Future updates will install normally."
                    )
                )
            }
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                AppUpdaterInstaller.emitStatusEvent(
                    InstallStatusEvent.Failure(
                        kind = UpdateErrorKind.INSUFFICIENT_STORAGE,
                        message = "Insufficient storage space to complete the installation.",
                        howToFix = "Free up space on your phone and tap Retry."
                    )
                )
            }
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                AppUpdaterInstaller.emitStatusEvent(
                    InstallStatusEvent.Failure(
                        kind = UpdateErrorKind.SERVER_ERROR,
                        message = "This update APK is incompatible with your device.",
                        howToFix = "Check that you downloaded the right release for your Android version."
                    )
                )
            }
            PackageInstaller.STATUS_FAILURE_BLOCKED, PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AppUpdaterInstaller.emitStatusEvent(
                    InstallStatusEvent.Failure(
                        kind = UpdateErrorKind.PERMISSION_NEEDED,
                        message = "Installation was cancelled or blocked by Android.",
                        howToFix = "Tap Install again and confirm the Android prompt."
                    )
                )
            }
            else -> {
                val detail = rawMsg.ifBlank { "Package installation failed (code $status)." }
                AppUpdaterInstaller.emitStatusEvent(
                    InstallStatusEvent.Failure(
                        kind = UpdateErrorKind.NETWORK_OR_UNKNOWN,
                        message = detail,
                        howToFix = "Tap Retry or open the downloaded APK manually."
                    )
                )
            }
        }
    }
}
