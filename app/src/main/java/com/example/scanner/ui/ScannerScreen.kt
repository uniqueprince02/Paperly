package com.example.scanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.OperationProgress
import com.example.scanner.camera.ScannerCameraStepScreen
import com.example.scanner.model.ScannerStep
import com.example.scanner.viewmodel.ScannerViewModel
import com.example.ui.components.ProgressOverlayDialog
import com.example.viewmodel.MainViewModel
import java.io.File

@Composable
fun DocumentScannerScreen(
    mainVm: MainViewModel,
    returnToImagesToPdf: Boolean = false,
    onExitToHome: () -> Unit,
    onOpenPdfTool: (File, String, String) -> Unit,
    onOpenMergeTool: (File, String) -> Unit,
    onOpenImagesToPdfTool: (List<Pair<String, File>>) -> Unit,
    scannerVm: ScannerViewModel = viewModel()
) {
    val uiState by scannerVm.state.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        scannerVm.toast.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(settings.watermarkScansAndCollages) {
        scannerVm.syncWatermarkSetting(settings.watermarkScansAndCollages)
    }

    LaunchedEffect(uiState.step, uiState.exportOptions.format) {
        if (uiState.step == ScannerStep.EXPORT) {
            val ext = if (uiState.pages.size > 1 &&
                (uiState.exportOptions.format == com.example.scanner.model.ScanExportFormat.JPG ||
                    uiState.exportOptions.format == com.example.scanner.model.ScanExportFormat.PNG)
            ) {
                "zip"
            } else {
                uiState.exportOptions.format.ext
            }
            scannerVm.seedDefaultExportBaseName(mainVm.nextPaperlyBaseName(ext))
        }
    }

    val handleExitRequest = {
        scannerVm.requestDiscardOrBack {
            onExitToHome()
        }
    }

    val toggleWatermark: (Boolean) -> Unit = { enabled ->
        scannerVm.syncWatermarkSetting(enabled)
        mainVm.setWatermarkScansAndCollages(enabled)
    }

    BackHandler {
        when (uiState.step) {
            ScannerStep.PRE_PERMISSION, ScannerStep.CAMERA -> {
                handleExitRequest()
            }
            ScannerStep.CROP_REVIEW -> {
                if (uiState.cropDraft?.editingPageId != null) {
                    scannerVm.navigateToStep(ScannerStep.ENHANCE)
                } else {
                    scannerVm.retakeFromCropReview()
                }
            }
            ScannerStep.ENHANCE -> {
                scannerVm.navigateToStep(ScannerStep.CAMERA)
            }
            ScannerStep.EXPORT -> {
                scannerVm.navigateToStep(ScannerStep.ENHANCE)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (uiState.step) {
            ScannerStep.PRE_PERMISSION, ScannerStep.CAMERA -> {
                ScannerCameraStepScreen(
                    uiState = uiState,
                    scannerVm = scannerVm,
                    watermarkEnabled = settings.watermarkScansAndCollages,
                    onToggleWatermark = toggleWatermark,
                    onClose = handleExitRequest
                )
            }
            ScannerStep.CROP_REVIEW -> {
                ScannerCropStepScreen(
                    uiState = uiState,
                    scannerVm = scannerVm
                )
            }
            ScannerStep.ENHANCE -> {
                ScannerEnhanceStepScreen(
                    uiState = uiState,
                    scannerVm = scannerVm,
                    onAddMorePages = { scannerVm.navigateToStep(ScannerStep.CAMERA) },
                    onBack = { scannerVm.navigateToStep(ScannerStep.CAMERA) }
                )
            }
            ScannerStep.EXPORT -> {
                ScannerExportStepScreen(
                    uiState = uiState,
                    scannerVm = scannerVm,
                    returnToImagesToPdf = returnToImagesToPdf,
                    watermarkEnabled = settings.watermarkScansAndCollages,
                    onToggleWatermark = toggleWatermark,
                    onSaveToDevice = { file, name, mime ->
                        mainVm.requestSaveAs(file, name, mime)
                    },
                    onShareFile = { file, ext, fileName ->
                        mainVm.shareFile(file, ext, exactFileName = fileName)
                    },
                    onSendToPdfTool = { file, name, tab ->
                        scannerVm.clearSession()
                        onOpenPdfTool(file, name, tab)
                    },
                    onSendToMergePdf = { file, name ->
                        scannerVm.clearSession()
                        onOpenMergeTool(file, name)
                    },
                    onSendToImagesToPdf = { files ->
                        scannerVm.clearSession()
                        onOpenImagesToPdfTool(files)
                    },
                    onBackToEnhance = { scannerVm.navigateToStep(ScannerStep.ENHANCE) }
                )
            }
        }

        if (uiState.showUnsavedDiscardDialog) {
            AlertDialog(
                onDismissRequest = { scannerVm.dismissDiscardDialog() },
                title = { Text("Discard unsaved scans?") },
                text = {
                    Text("You have ${uiState.pages.size.coerceAtLeast(1)} unsaved scanned page(s) in this session. Leave without saving?")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            scannerVm.clearSession()
                            onExitToHome()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Discard")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { scannerVm.dismissDiscardDialog() }) {
                        Text("Keep Editing")
                    }
                }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
        )

        if (uiState.isBusy) {
            ProgressOverlayDialog(
                progress = OperationProgress(
                    title = uiState.busyTitle.ifBlank { "Processing..." },
                    detail = uiState.busyDetail,
                    progress = uiState.busyProgress,
                    isCancellable = true
                ),
                onCancel = { scannerVm.cancelActiveTask() }
            )
        }
    }
}
