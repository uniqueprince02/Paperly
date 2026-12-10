package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.FileHelperService
import com.example.service.FileNamingEngine
import com.example.service.MediaStoreSaveHelper
import com.example.service.PdfPermissionConfig
import com.example.service.PdfSecurityEngine
import com.example.service.PdfSecurityInspection
import com.example.service.PdfUnlockStatus
import com.example.ui.components.MessageType
import com.example.ui.components.SecurePasswordOutlinedField
import com.example.ui.components.liquidGlassSurface
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private enum class UnlockSaveMode {
    KEEP_BOTH,
    REPLACE_ORIGINAL
}

private enum class BatchUnlockState {
    PENDING,
    SUCCESS,
    WRONG_PASSWORD,
    CORRUPT_OR_UNSUPPORTED,
    NOT_ENCRYPTED
}

private data class BatchUnlockEntry(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val sourceFile: File,
    val inspection: PdfSecurityInspection,
    val status: BatchUnlockState = BatchUnlockState.PENDING,
    val detail: String = "",
    val unlockedFile: File? = null,
    val pageCount: Int = 0,
    val savedName: String? = null
)

private data class SingleUnlockSuccess(
    val file: File,
    val savedName: String,
    val sizeBytes: Long,
    val pageCount: Int
)

@Composable
fun UnlockPdfToolPane(
    mainVm: MainViewModel,
    isDark: Boolean,
    reduceTransparency: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by mainVm.settings.collectAsStateWithLifecycle()

    var batchMode by remember { mutableStateOf(false) }

    // Single unlock state
    var singleSourceFile by remember { mutableStateOf<File?>(null) }
    var singleDisplayName by remember { mutableStateOf("") }
    var singleFilePath by remember { mutableStateOf<String?>(null) }
    var singleUriString by remember { mutableStateOf<String?>(null) }
    var singleInspection by remember { mutableStateOf(PdfSecurityInspection()) }
    var saveMode by remember { mutableStateOf(UnlockSaveMode.KEEP_BOTH) }
    val singlePwdChars = remember { mutableStateListOf<Char>() }
    var singleError by remember { mutableStateOf<String?>(null) }
    var singleWrongAttempts by remember { mutableIntStateOf(0) }
    var singleBusy by remember { mutableStateOf(false) }
    var showReplaceConfirmDialog by remember { mutableStateOf(false) }
    var singleResult by remember { mutableStateOf<SingleUnlockSuccess?>(null) }

    // Batch unlock state
    var batchEntries by remember { mutableStateOf<List<BatchUnlockEntry>>(emptyList()) }
    val batchPwdChars = remember { mutableStateListOf<Char>() }
    var batchWrongAttempts by remember { mutableIntStateOf(0) }
    var batchBusy by remember { mutableStateOf(false) }
    var batchError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            singlePwdChars.fill('\u0000'); singlePwdChars.clear()
            batchPwdChars.fill('\u0000'); batchPwdChars.clear()
        }
    }

    val loadSingleFile: (File, String, String?, String?) -> Unit = { file, name, path, uri ->
        scope.launch {
            val insp = withContext(Dispatchers.IO) { mainVm.pdfService.inspectSecurity(file) }
            singleSourceFile = file
            singleDisplayName = name
            singleFilePath = path
            singleUriString = uri
            singleInspection = insp
            singleError = null
            singleWrongAttempts = 0
            singleResult = null
            saveMode = UnlockSaveMode.KEEP_BOTH
        }
    }

    LaunchedEffect(Unit) {
        val target = mainVm.consumeSecurityToolTarget()
        if (target != null) {
            mainVm.prepareFileForAction(target.filePath, target.uriString, target.displayName) { file ->
                loadSingleFile(file, target.displayName, target.filePath, target.uriString)
            }
        }
    }

    val pickSinglePdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val info = withContext(Dispatchers.IO) { mainVm.fileHelper.inspectUri(uri) }
                val copied = withContext(Dispatchers.IO) { mainVm.fileHelper.copyUriToTempFile(uri, info.name) }
                loadSingleFile(copied, info.name, null, uri.toString())
            }
        }
    }

    val pickBatchPdfs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    uris.mapNotNull { u ->
                        runCatching {
                            val info = mainVm.fileHelper.inspectUri(u)
                            val copied = mainVm.fileHelper.copyUriToTempFile(u, info.name)
                            val insp = mainVm.pdfService.inspectSecurity(copied)
                            BatchUnlockEntry(
                                displayName = info.name,
                                sourceFile = copied,
                                inspection = insp,
                                status = if (!insp.isEncrypted && !insp.isCorrupt) BatchUnlockState.NOT_ENCRYPTED else BatchUnlockState.PENDING,
                                detail = when {
                                    insp.isCorrupt || insp.isUnsupportedEncryption -> insp.errorMessage ?: "Corrupt or unsupported"
                                    !insp.isEncrypted -> "Already unprotected"
                                    insp.hasRestrictions && !insp.requiresOpenPassword -> "Restrictions (${insp.cipher.displayLabel})"
                                    else -> "Locked (${insp.cipher.displayLabel})"
                                }
                            )
                        }.getOrNull()
                    }
                }
                batchEntries = loaded
                batchError = null
            }
        }
    }

    val executeSingleUnlock: (confirmReplace: Boolean) -> Unit = { confirmReplace ->
        val src = singleSourceFile
        if (src != null) {
            scope.launch {
                if (singleWrongAttempts >= 5) {
                    singleBusy = true
                    singleError = "Incorrect password — please wait..."
                    delay(1000L)
                }
                singleBusy = true
                singleError = null
                val pwdCopy = singlePwdChars.toCharArray()
                val outTemp = mainVm.fileHelper.createDecryptedTempFile("unlocked_export", "pdf")
                val requireOwner = singleInspection.hasRestrictions && !singleInspection.requiresOpenPassword
                val unlockRes = withContext(Dispatchers.IO) {
                    mainVm.pdfService.unlockPdf(
                        encryptedFile = src,
                        password = pwdCopy,
                        outputFile = outTemp,
                        requireOwnerPermission = requireOwner,
                        wipePassword = true
                    )
                }
                singleBusy = false
                when (unlockRes.status) {
                    PdfUnlockStatus.SUCCESS -> {
                        singleWrongAttempts = 0
                        singlePwdChars.fill('\u0000'); singlePwdChars.clear()
                        val unlockedFile = unlockRes.outputFile ?: outTemp
                        if (confirmReplace && saveMode == UnlockSaveMode.REPLACE_ORIGINAL) {
                            mainVm.overwriteLocalOrUriFile(unlockedFile, singleFilePath, singleUriString) { ok ->
                                if (ok) {
                                    singleResult = SingleUnlockSuccess(
                                        file = unlockedFile,
                                        savedName = singleDisplayName,
                                        sizeBytes = unlockedFile.length(),
                                        pageCount = unlockRes.pageCount
                                    )
                                    mainVm.showToast("Replaced $singleDisplayName with unlocked copy")
                                } else {
                                    val keepName = FileNamingEngine.keepBothVariantName(
                                        originalFileName = singleDisplayName,
                                        existingFileNames = mainVm.knownExistingFileNames(),
                                        fallbackExt = "pdf"
                                    )
                                    singleResult = SingleUnlockSuccess(unlockedFile, keepName, unlockedFile.length(), unlockRes.pageCount)
                                    mainVm.requestSaveCopyKeepingName(unlockedFile, keepName, "application/pdf") { finalName, _ ->
                                        singleResult = singleResult?.copy(savedName = finalName)
                                    }
                                }
                            }
                        } else {
                            val keepName = FileNamingEngine.keepBothVariantName(
                                originalFileName = singleDisplayName,
                                existingFileNames = mainVm.knownExistingFileNames(),
                                fallbackExt = "pdf"
                            )
                            singleResult = SingleUnlockSuccess(unlockedFile, keepName, unlockedFile.length(), unlockRes.pageCount)
                            mainVm.requestSaveCopyKeepingName(unlockedFile, keepName, "application/pdf") { finalName, _ ->
                                singleResult = singleResult?.copy(savedName = finalName)
                            }
                        }
                    }
                    PdfUnlockStatus.WRONG_PASSWORD, PdfUnlockStatus.NOT_OWNER_PASSWORD -> {
                        mainVm.fileHelper.cleanupDecryptedTempFile(outTemp)
                        singleWrongAttempts++
                        singleError = if (unlockRes.status == PdfUnlockStatus.NOT_OWNER_PASSWORD) {
                            "Incorrect password (permissions owner password required)"
                        } else {
                            "Incorrect password"
                        }
                    }
                    PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED -> {
                        mainVm.fileHelper.cleanupDecryptedTempFile(outTemp)
                        singleError = unlockRes.errorMessage ?: "Unsupported encryption or damaged file."
                    }
                }
            }
        }
    }

    if (showReplaceConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showReplaceConfirmDialog = false },
            title = { Text("Replace original file?", fontWeight = FontWeight.Bold) },
            text = {
                Text("This will replace $singleDisplayName with the unprotected PDF copy.")
            },
            confirmButton = {
                Button(onClick = {
                    showReplaceConfirmDialog = false
                    executeSingleUnlock(true)
                }) { Text("Replace") }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirmDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !batchMode,
                onClick = { batchMode = false },
                label = { Text("Single PDF") },
                modifier = Modifier.testTag("unlock_mode_single")
            )
            FilterChip(
                selected = batchMode,
                onClick = { batchMode = true },
                label = { Text("Batch Unlock") },
                modifier = Modifier.testTag("unlock_mode_batch")
            )
        }

        if (!batchMode) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(isDark = isDark, reduceTransparency = reduceTransparency, cornerRadius = 20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.LockOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Unlock PDF", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Only removes protection when you enter the valid password.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    OutlinedButton(
                        onClick = { pickSinglePdf.launch(arrayOf("application/pdf")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("unlock_choose_single_pdf")
                    ) {
                        Text(if (singleSourceFile == null) "Choose PDF" else "Change PDF ($singleDisplayName)")
                    }

                    singleSourceFile?.let { srcFile ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(singleDisplayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${FileHelperService.formatBytes(srcFile.length())} • Encrypted: ${singleInspection.encryptedSummaryLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (!singleInspection.isEncrypted && !singleInspection.isCorrupt && !singleInspection.isUnsupportedEncryption) {
                            Text(
                                "This PDF is not password protected.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else if (singleInspection.isCorrupt || singleInspection.isUnsupportedEncryption) {
                            Text(
                                singleInspection.errorMessage ?: "Unsupported encryption or damaged file.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            if (singleInspection.hasRestrictions && !singleInspection.requiresOpenPassword) {
                                Text(
                                    "This PDF has owner permissions restrictions. Enter the owner password to unlock.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SecurePasswordOutlinedField(
                                chars = singlePwdChars,
                                onCharsChanged = { singleError = null },
                                label = "Password",
                                isError = !singleError.isNullOrBlank(),
                                enabled = !singleBusy,
                                onDone = {
                                    if (singlePwdChars.isNotEmpty()) {
                                        if (saveMode == UnlockSaveMode.REPLACE_ORIGINAL) showReplaceConfirmDialog = true
                                        else executeSingleUnlock(false)
                                    }
                                },
                                testTagPrefix = "unlock_single_password",
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text("The password stays on your device", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            singleError?.let { err ->
                                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }

                            val canReplace = !singleFilePath.isNullOrBlank() || !singleUriString.isNullOrBlank()
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = saveMode == UnlockSaveMode.KEEP_BOTH,
                                    onClick = { saveMode = UnlockSaveMode.KEEP_BOTH },
                                    label = { Text("Keep both") },
                                    modifier = Modifier.testTag("unlock_save_keep_both")
                                )
                                if (canReplace) {
                                    FilterChip(
                                        selected = saveMode == UnlockSaveMode.REPLACE_ORIGINAL,
                                        onClick = { saveMode = UnlockSaveMode.REPLACE_ORIGINAL },
                                        label = { Text("Replace original") },
                                        modifier = Modifier.testTag("unlock_save_replace")
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    if (saveMode == UnlockSaveMode.REPLACE_ORIGINAL) {
                                        showReplaceConfirmDialog = true
                                    } else {
                                        executeSingleUnlock(false)
                                    }
                                },
                                enabled = singlePwdChars.isNotEmpty() && !singleBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("unlock_single_submit")
                            ) {
                                Text(if (singleBusy) "Unlocking..." else "Unlock PDF")
                            }
                        }
                    }

                    singleResult?.let { res ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.testTag("unlock_single_result_card")
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Unlocked PDF saved", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${res.savedName} • ${FileHelperService.formatBytes(res.sizeBytes)} • ${res.pageCount} page(s)",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { mainVm.openGeneratedPdfInWorkspace(res.file, res.savedName) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Open")
                                    }
                                    OutlinedButton(
                                        onClick = { mainVm.shareFile(res.file, "pdf", exactFileName = res.savedName) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(isDark = isDark, reduceTransparency = reduceTransparency, cornerRadius = 20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Batch Unlock PDFs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Apply one password across multiple protected PDFs and retry failed files if needed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { pickBatchPdfs.launch(arrayOf("application/pdf")) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("unlock_batch_pick")
                        ) {
                            Text("Select PDFs (${batchEntries.size})")
                        }
                        if (batchEntries.isNotEmpty()) {
                            TextButton(onClick = { batchEntries = emptyList(); batchError = null }) {
                                Text("Clear")
                            }
                        }
                    }

                    if (batchEntries.isNotEmpty()) {
                        SecurePasswordOutlinedField(
                            chars = batchPwdChars,
                            onCharsChanged = { batchError = null },
                            label = "Password for selected PDFs",
                            enabled = !batchBusy,
                            testTagPrefix = "unlock_batch_password",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("The password stays on your device", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        batchError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }

                        val hasFailedWrongPwd = batchEntries.any { it.status == BatchUnlockState.WRONG_PASSWORD }
                        val unlockedReady = batchEntries.filter { it.status == BatchUnlockState.SUCCESS && it.unlockedFile != null }

                        val runBatchPass: (Boolean) -> Unit = { retryFailedOnly ->
                            scope.launch {
                                if (batchWrongAttempts >= 5) {
                                    batchBusy = true
                                    delay(1000L)
                                }
                                batchBusy = true
                                val sharedChars = batchPwdChars.toCharArray()
                                val existingSet = mainVm.knownExistingFileNames().toMutableSet()
                                val updated = withContext(Dispatchers.IO) {
                                    batchEntries.map { entry ->
                                        val shouldProcess = if (retryFailedOnly) {
                                            entry.status == BatchUnlockState.WRONG_PASSWORD
                                        } else {
                                            entry.status == BatchUnlockState.PENDING || entry.status == BatchUnlockState.WRONG_PASSWORD
                                        }
                                        if (!shouldProcess) return@map entry
                                        val requireOwner = entry.inspection.hasRestrictions && !entry.inspection.requiresOpenPassword
                                        val outTemp = mainVm.fileHelper.createDecryptedTempFile("batch_unlocked", "pdf")
                                        val res = mainVm.pdfService.unlockPdf(
                                            encryptedFile = entry.sourceFile,
                                            password = sharedChars.copyOf(),
                                            outputFile = outTemp,
                                            requireOwnerPermission = requireOwner,
                                            wipePassword = true
                                        )
                                        when (res.status) {
                                            PdfUnlockStatus.SUCCESS -> {
                                                val keepName = FileNamingEngine.keepBothVariantName(entry.displayName, existingSet, "pdf")
                                                existingSet.add(keepName)
                                                entry.copy(
                                                    status = BatchUnlockState.SUCCESS,
                                                    detail = "Unlocked (${res.pageCount} pages)",
                                                    unlockedFile = res.outputFile ?: outTemp,
                                                    pageCount = res.pageCount,
                                                    savedName = keepName
                                                )
                                            }
                                            PdfUnlockStatus.WRONG_PASSWORD, PdfUnlockStatus.NOT_OWNER_PASSWORD -> {
                                                mainVm.fileHelper.cleanupDecryptedTempFile(outTemp)
                                                entry.copy(
                                                    status = BatchUnlockState.WRONG_PASSWORD,
                                                    detail = if (res.status == PdfUnlockStatus.NOT_OWNER_PASSWORD) "Wrong owner password" else "Wrong password"
                                                )
                                            }
                                            PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED -> {
                                                mainVm.fileHelper.cleanupDecryptedTempFile(outTemp)
                                                entry.copy(
                                                    status = BatchUnlockState.CORRUPT_OR_UNSUPPORTED,
                                                    detail = res.errorMessage ?: "Corrupt or unsupported"
                                                )
                                            }
                                        }
                                    }
                                }
                                PdfSecurityEngine.wipeChars(sharedChars)
                                batchPwdChars.fill('\u0000'); batchPwdChars.clear()
                                val anyFailedNow = updated.any { it.status == BatchUnlockState.WRONG_PASSWORD }
                                batchWrongAttempts = if (anyFailedNow) batchWrongAttempts + 1 else 0
                                batchEntries = updated
                                batchBusy = false
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { runBatchPass(false) },
                                enabled = batchPwdChars.isNotEmpty() && !batchBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("unlock_batch_run")
                            ) {
                                Text(if (batchBusy) "Working..." else "Unlock All")
                            }
                            if (hasFailedWrongPwd) {
                                OutlinedButton(
                                    onClick = { runBatchPass(true) },
                                    enabled = batchPwdChars.isNotEmpty() && !batchBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("unlock_batch_retry_failed")
                                ) {
                                    Text("Retry Failed")
                                }
                            }
                        }

                        if (unlockedReady.isNotEmpty()) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        var savedCount = 0
                                        unlockedReady.forEach { entry ->
                                            val f = entry.unlockedFile ?: return@forEach
                                            val name = entry.savedName ?: FileNamingEngine.keepBothVariantName(entry.displayName, mainVm.knownExistingFileNames(), "pdf")
                                            if (settings.askFileNameBeforeSaving && unlockedReady.size == 1) {
                                                mainVm.requestSaveCopyKeepingName(f, name, "application/pdf")
                                                return@launch
                                            } else {
                                                runCatching {
                                                    MediaStoreSaveHelper.saveFileDirectlyToDownloads(context, f, name, "application/pdf")
                                                }.onSuccess { savedCount++ }
                                            }
                                        }
                                        if (savedCount > 0) {
                                            mainVm.refreshStorageAndScan()
                                            mainVm.showToast("Saved $savedCount unlocked PDF(s) to Downloads")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("unlock_batch_save_all")
                            ) {
                                Text("Save All Unlocked (${unlockedReady.size})")
                            }
                        }

                        HorizontalDivider()
                        batchEntries.forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = when (entry.status) {
                                        BatchUnlockState.SUCCESS -> Icons.Default.CheckCircle
                                        BatchUnlockState.WRONG_PASSWORD, BatchUnlockState.CORRUPT_OR_UNSUPPORTED -> Icons.Default.ErrorOutline
                                        else -> Icons.Default.Lock
                                    },
                                    contentDescription = null,
                                    tint = when (entry.status) {
                                        BatchUnlockState.SUCCESS -> Color(0xFF2E7D32)
                                        BatchUnlockState.WRONG_PASSWORD, BatchUnlockState.CORRUPT_OR_UNSUPPORTED -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(entry.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                entry.unlockedFile?.let { unlocked ->
                                    IconButton(onClick = { mainVm.openGeneratedPdfInWorkspace(unlocked, entry.savedName ?: entry.displayName) }) {
                                        Icon(Icons.Default.OpenInNew, contentDescription = "Open ${entry.displayName}", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { mainVm.shareFile(unlocked, "pdf", exactFileName = entry.savedName ?: entry.displayName) }) {
                                        Icon(Icons.Default.Share, contentDescription = "Share ${entry.displayName}", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProtectPdfToolPane(
    mainVm: MainViewModel,
    isDark: Boolean,
    reduceTransparency: Boolean
) {
    val scope = rememberCoroutineScope()
    var sourceFile by remember { mutableStateOf<File?>(null) }
    var displayName by remember { mutableStateOf("") }

    val openChars = remember { mutableStateListOf<Char>() }
    val confirmOpenChars = remember { mutableStateListOf<Char>() }
    var useSeparateOwner by remember { mutableStateOf(false) }
    val ownerChars = remember { mutableStateListOf<Char>() }
    val confirmOwnerChars = remember { mutableStateListOf<Char>() }

    var pwdRev by remember { mutableIntStateOf(0) }
    var allowPrinting by remember { mutableStateOf(true) }
    var allowCopying by remember { mutableStateOf(true) }
    var allowEditing by remember { mutableStateOf(true) }
    var allowAnnotating by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<SingleUnlockSuccess?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            openChars.fill('\u0000'); openChars.clear()
            confirmOpenChars.fill('\u0000'); confirmOpenChars.clear()
            ownerChars.fill('\u0000'); ownerChars.clear()
            confirmOwnerChars.fill('\u0000'); confirmOwnerChars.clear()
        }
    }

    LaunchedEffect(Unit) {
        val target = mainVm.consumeSecurityToolTarget()
        if (target != null) {
            mainVm.prepareFileForAction(target.filePath, target.uriString, target.displayName) { file ->
                sourceFile = file
                displayName = target.displayName
            }
        }
    }

    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val info = withContext(Dispatchers.IO) { mainVm.fileHelper.inspectUri(uri) }
                val copied = withContext(Dispatchers.IO) { mainVm.fileHelper.copyUriToTempFile(uri, info.name) }
                sourceFile = copied
                displayName = info.name
                result = null
                errorMsg = null
            }
        }
    }

    val strength = remember(pwdRev) { PdfSecurityEngine.evaluatePasswordStrength(openChars.toCharArray()) }
    val strengthFraction = (strength.score / 4f).coerceIn(0f, 1f)
    val strengthColor = when (strength.score) {
        0, 1 -> Color(0xFFD32F2F)
        2 -> Color(0xFFF57C00)
        3 -> Color(0xFF2E7D32)
        else -> Color(0xFF1B5E20)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(isDark = isDark, reduceTransparency = reduceTransparency, cornerRadius = 20.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Protect PDF (AES-256)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Password & permission encryption runs locally on your device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                OutlinedButton(
                    onClick = { pickPdf.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("protect_tool_choose_pdf")
                ) {
                    Text(if (sourceFile == null) "Choose PDF" else "Change PDF ($displayName)")
                }

                if (sourceFile != null) {
                    SecurePasswordOutlinedField(
                        chars = openChars,
                        onCharsChanged = { pwdRev++; errorMsg = null },
                        label = "Open password",
                        testTagPrefix = "protect_tool_open",
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pwdRev > 0 && openChars.isNotEmpty()) {
                        LinearProgressIndicator(
                            progress = { strengthFraction },
                            color = strengthColor,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small)
                        )
                        Text("${strength.label} • ${strength.hint}", style = MaterialTheme.typography.labelSmall, color = strengthColor)
                    }
                    SecurePasswordOutlinedField(
                        chars = confirmOpenChars,
                        onCharsChanged = { pwdRev++; errorMsg = null },
                        label = "Confirm open password",
                        testTagPrefix = "protect_tool_open_confirm",
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Separate permissions (owner) password", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useSeparateOwner, onCheckedChange = { useSeparateOwner = it; errorMsg = null })
                    }
                    if (useSeparateOwner) {
                        SecurePasswordOutlinedField(
                            chars = ownerChars,
                            onCharsChanged = { errorMsg = null },
                            label = "Owner password",
                            testTagPrefix = "protect_tool_owner",
                            modifier = Modifier.fillMaxWidth()
                        )
                        SecurePasswordOutlinedField(
                            chars = confirmOwnerChars,
                            onCharsChanged = { errorMsg = null },
                            label = "Confirm owner password",
                            testTagPrefix = "protect_tool_owner_confirm",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Allow printing", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = allowPrinting, onCheckedChange = { allowPrinting = it })
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Allow copying text", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = allowCopying, onCheckedChange = { allowCopying = it })
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Allow editing pages", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = allowEditing, onCheckedChange = { allowEditing = it })
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Allow annotating", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = allowAnnotating, onCheckedChange = { allowAnnotating = it })
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Text("A forgotten password cannot be recovered.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }

                    errorMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }

                    Button(
                        onClick = {
                            val src = sourceFile ?: return@Button
                            when {
                                openChars.isEmpty() -> errorMsg = "Enter an open password."
                                openChars != confirmOpenChars -> errorMsg = "Open passwords do not match."
                                useSeparateOwner && ownerChars.isEmpty() -> errorMsg = "Enter an owner password."
                                useSeparateOwner && ownerChars != confirmOwnerChars -> errorMsg = "Owner passwords do not match."
                                else -> {
                                    scope.launch {
                                        busy = true
                                        errorMsg = null
                                        val openCopy = openChars.toCharArray()
                                        val ownerCopy = if (useSeparateOwner) ownerChars.toCharArray() else null
                                        val outTemp = mainVm.fileHelper.createTempFile("protected_aes256", "pdf")
                                        val pagesResult = withContext(Dispatchers.IO) {
                                            runCatching {
                                                PdfSecurityEngine.protectPdf(
                                                    sourceFile = src,
                                                    outputFile = outTemp,
                                                    openPassword = openCopy,
                                                    ownerPassword = ownerCopy,
                                                    permissions = PdfPermissionConfig(allowPrinting, allowCopying, allowEditing, allowAnnotating),
                                                    wipePasswords = true
                                                )
                                            }
                                        }
                                        busy = false
                                        pagesResult.onSuccess { pages ->
                                            val keepName = FileNamingEngine.keepBothVariantName(
                                                originalFileName = displayName,
                                                existingFileNames = mainVm.knownExistingFileNames(),
                                                fallbackExt = "pdf"
                                            )
                                            result = SingleUnlockSuccess(outTemp, keepName, outTemp.length(), pages)
                                            mainVm.requestSaveCopyKeepingName(outTemp, keepName, "application/pdf") { savedName, _ ->
                                                result = result?.copy(savedName = savedName)
                                            }
                                        }.onFailure { err ->
                                            errorMsg = err.message ?: "Unable to protect this PDF. If it is already encrypted, unlock it first."
                                        }
                                    }
                                }
                            }
                        },
                        enabled = openChars.isNotEmpty() && !busy,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("protect_tool_submit")
                    ) {
                        Text(if (busy) "Encrypting..." else "Protect & Save PDF")
                    }

                    result?.let { res ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Protected PDF saved", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${res.savedName} • ${FileHelperService.formatBytes(res.sizeBytes)} • ${res.pageCount} page(s)",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { mainVm.openGeneratedPdfInWorkspace(res.file, res.savedName) }, modifier = Modifier.weight(1f)) {
                                        Text("Open")
                                    }
                                    OutlinedButton(onClick = { mainVm.shareFile(res.file, "pdf", exactFileName = res.savedName) }, modifier = Modifier.weight(1f)) {
                                        Text("Share")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
