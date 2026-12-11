package com.example

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.security.MessageDigest

class PaperlyApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        com.example.service.SlideFontRegistry.init(applicationContext)
        if (BuildConfig.DEBUG) {
            logDebugBuildSelfCheck()
        }
        // Initialize heavy PDFBox assets off the main thread so cold launch paints Frame 1 immediately
        appScope.launch {
            runCatching {
                PDFBoxResourceLoader.init(applicationContext)
            }
        }
    }

    private fun logDebugBuildSelfCheck() {
        runCatching {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, flags)
            }
            val certSha256 = extractFirstSignerSha256(pkgInfo)
            val versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo)
            Log.d(
                "PaperlyBuildCheck",
                "Self-check OK | package=$packageName | versionName=${pkgInfo.versionName} | versionCode=$versionCode | certSha256=$certSha256"
            )
        }.onFailure { err ->
            Log.w("PaperlyBuildCheck", "Debug build self-check failed: ${err.message}")
        }
    }

    private fun extractFirstSignerSha256(pkgInfo: android.content.pm.PackageInfo): String {
        val rawSignatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return "unknown"
            val arr = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            arr?.map { it.toByteArray() }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.map { it.toByteArray() }.orEmpty()
        }
        val first = rawSignatures.firstOrNull() ?: return "none"
        val digest = MessageDigest.getInstance("SHA-256").digest(first)
        return digest.joinToString(":") { "%02X".format(it) }
    }
}
