package com.example

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PaperlyApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Initialize heavy PDFBox assets off the main thread so cold launch paints Frame 1 immediately
        appScope.launch {
            runCatching {
                PDFBoxResourceLoader.init(applicationContext)
            }
        }
    }
}
