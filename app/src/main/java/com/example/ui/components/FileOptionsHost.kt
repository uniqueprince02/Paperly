package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.model.DeviceDocumentItem
import com.example.model.DocType
import com.example.model.PdfWorkspaceTab
import com.example.model.RecentFileItem
import com.example.service.FileActionsService
import com.example.service.FileDetailsInfo
import com.example.service.FileOptionAction
import com.example.service.PinShortcutResult
import com.example.service.TvCastManager
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.RenameTargetInfo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class FileOptionsTarget(
    val displayName: String,
    val docType: DocType,
    val filePath: String? = null,
    val inspectionFilePath: String? = null,
    val uriString: String? = null,
    val sizeBytes: Long = 0L,
    val lastModifiedMs: Long = 0L,
    val deviceDoc: DeviceDocumentItem? = null,
    val recentItem: RecentFileItem? = null,
    val isActiveSession: Boolean = false,
    val isPasswordProtected: Boolean = false,
    val hasRestrictions: Boolean = false,
    val supportsPrint: Boolean? = null
)

private data class ConversionSheetRequest(
    val file: File,
    val fileName: String,
    val docType: DocType,
    val mode: ConversionPreviewMode,
    val originalTarget: FileOptionsTarget
)

private data class CastRenderPlan(
    val noun: String,
    val count: Int,
    val renderer: suspend (Int) -> ByteArray?
)

@Composable
fun FileOptionsHost(
    target: FileOptionsTarget?,
    favoriteDocIds: Set<String>,
    mainVm: MainViewModel,
    isDark: Boolean,
    reduceTransparency: Boolean,
    reduceMotion: Boolean,
    onDismissSheet: () -> Unit,
    onRequestRename: (RenameTargetInfo) -> Unit,
    onActivePdfTabRequest: ((PdfWorkspaceTab) -> Unit)? = null,
    onDeletedActiveFile: (() -> Unit)? = null,
    showOpenPaperlyHome: Boolean = false,
    onOpenPaperlyHome: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var infoTarget by remember { mutableStateOf<FileOptionsTarget?>(null) }
    var loadedDetails by remember { mutableStateOf<FileDetailsInfo?>(null) }
    var isLoadingDetails by remember { mutableStateOf(false) }

    var pendingDeleteTarget by remember { mutableStateOf<FileOptionsTarget?>(null) }
    var conversionRequest by remember { mutableStateOf<ConversionSheetRequest?>(null) }
    var showCastSheet by remember { mutableStateOf(false) }
    var castItemNoun by remember { mutableStateOf("Page") }
    val castStatus by TvCastManager.status.collectAsStateWithLifecycle()
    val docPageCounts by mainVm.docPageCounts.collectAsStateWithLifecycle()

    LaunchedEffect(infoTarget) {
        val current = infoTarget
        if (current == null) {
            loadedDetails = null
            isLoadingDetails = false
            return@LaunchedEffect
        }
        isLoadingDetails = true
        loadedDetails = FileActionsService.inspectFileDetails(
            context = context,
            displayName = current.displayName,
            docType = current.docType,
            filePath = current.inspectionFilePath ?: current.filePath,
            uriString = current.uriString,
            sizeBytesHint = current.sizeBytes,
            modifiedMsHint = current.lastModifiedMs
        )
        isLoadingDetails = false
    }

    if (target != null) {
        val docIdForStar = target.deviceDoc?.id ?: target.filePath
        val canStar = target.deviceDoc != null || (!target.filePath.isNullOrBlank() && File(target.filePath).exists())
        val isStarred = docIdForStar != null && docIdForStar in favoriteDocIds
        val canDelete = target.deviceDoc != null || (!target.filePath.isNullOrBlank() && File(target.filePath).exists())
        val canRename = !target.filePath.isNullOrBlank() || !target.uriString.isNullOrBlank() || target.isActiveSession
        val baseSupportsPrint = remember(context) { FileActionsService.isPrintSupported(context) }
        val supportsPrint = baseSupportsPrint && (target.supportsPrint ?: true)
        val supportsPin = remember(context) { FileActionsService.isPinShortcutSupported(context) }
        val pageCountKey = when {
            target.deviceDoc != null -> target.deviceDoc.id
            target.recentItem != null -> MainViewModel.recentPageCountKey(target.recentItem)
            else -> null
        }
        val pageState = pageCountKey?.let { docPageCounts[it] }
        val effectiveLocked = target.isPasswordProtected || (pageState?.isLocked == true) || (pageState?.isEncrypted == true)
        val effectiveRestricted = target.hasRestrictions || (pageState?.isEncrypted == true && pageState?.isLocked == false)
        val includeSecurityActions = target.docType == DocType.PDF

        val fullPathDisplay = target.filePath?.takeIf { it.isNotBlank() }
            ?: target.uriString?.takeIf { it.isNotBlank() }
            ?: target.displayName

        val openTarget: (String?, Boolean) -> Unit = { pdfTab, pptxEdit ->
            when {
                target.isActiveSession && target.docType == DocType.PDF && pdfTab != null -> {
                    val mappedTab = when (pdfTab) {
                        "EDIT" -> PdfWorkspaceTab.EDIT
                        "ANNOTATE" -> PdfWorkspaceTab.ANNOTATE
                        "PAGES" -> PdfWorkspaceTab.PAGES
                        "COMPRESS" -> PdfWorkspaceTab.COMPRESS
                        "TEXT" -> PdfWorkspaceTab.TEXT
                        else -> PdfWorkspaceTab.VIEW
                    }
                    onActivePdfTabRequest?.invoke(mappedTab)
                }
                target.deviceDoc != null -> mainVm.openDeviceDocument(
                    target.deviceDoc,
                    initialPdfTab = pdfTab,
                    initialPptxEdit = pptxEdit
                )
                !target.uriString.isNullOrBlank() -> {
                    val parsed = runCatching { Uri.parse(target.uriString) }.getOrNull()
                    if (parsed != null) {
                        mainVm.openSingleUri(
                            parsed,
                            initialPdfTab = pdfTab,
                            initialPptxEdit = pptxEdit
                        )
                    } else {
                        mainVm.showToast("Select ${target.displayName} again to open.", MessageType.ERROR)
                    }
                }
                !target.filePath.isNullOrBlank() -> {
                    val f = File(target.filePath)
                    if (f.exists()) {
                        mainVm.openDeviceDocument(
                            DeviceDocumentItem(
                                id = f.absolutePath,
                                name = target.displayName,
                                path = f.absolutePath,
                                folderName = f.parentFile?.name.orEmpty(),
                                sizeBytes = f.length(),
                                lastModifiedMs = f.lastModified(),
                                docType = target.docType
                            ),
                            initialPdfTab = pdfTab,
                            initialPptxEdit = pptxEdit
                        )
                    } else {
                        mainVm.showToast("File not found on device.", MessageType.ERROR)
                    }
                }
            }
        }

        FileOptionsSheet(
            fileName = target.displayName,
            fullPath = fullPathDisplay,
            docType = target.docType,
            isStarred = isStarred,
            canStar = canStar,
            canDelete = canDelete,
            canRename = canRename,
            supportsPrint = supportsPrint,
            supportsPinShortcut = supportsPin,
            showOpenPaperlyHome = showOpenPaperlyHome && target.isActiveSession,
            isPasswordProtected = effectiveLocked,
            hasRestrictions = effectiveRestricted,
            includeSecurityActions = includeSecurityActions,
            isDark = isDark,
            reduceTransparency = reduceTransparency,
            reduceMotion = reduceMotion,
            onPathCopied = { mainVm.showToast("Path copied") },
            onDisabledAction = { msg -> mainVm.showToast(msg) },
            onDismiss = onDismissSheet,
            onAction = { action ->
                onDismissSheet()
                when (action) {
                    FileOptionAction.EDIT -> openTarget(
                        if (target.docType == DocType.PDF) "EDIT" else null,
                        target.docType == DocType.PPTX
                    )
                    FileOptionAction.ANNOTATE -> openTarget("ANNOTATE", false)
                    FileOptionAction.MANAGE_PAGES -> openTarget("PAGES", false)
                    FileOptionAction.OPEN_SLIDES -> openTarget(null, false)
                    FileOptionAction.COMPRESS -> openTarget(if (target.docType == DocType.PDF) "COMPRESS" else null, false)
                    FileOptionAction.UNLOCK_PDF -> {
                        mainVm.openUnlockToolForTarget(
                            displayName = target.displayName,
                            filePath = target.inspectionFilePath ?: target.filePath,
                            uriString = target.uriString,
                            isActiveSession = target.isActiveSession
                        )
                    }
                    FileOptionAction.PROTECT_PDF -> {
                        if (target.isActiveSession && onActivePdfTabRequest != null) {
                            onActivePdfTabRequest(PdfWorkspaceTab.PROTECT)
                        } else {
                            mainVm.openProtectToolForTarget(
                                displayName = target.displayName,
                                filePath = target.inspectionFilePath ?: target.filePath,
                                uriString = target.uriString,
                                isActiveSession = target.isActiveSession
                            )
                        }
                    }
                    FileOptionAction.PDF_TO_WORD -> {
                        mainVm.prepareFileForAction(target.filePath, target.uriString, target.displayName) { file ->
                            conversionRequest = ConversionSheetRequest(
                                file = file,
                                fileName = target.displayName,
                                docType = target.docType,
                                mode = ConversionPreviewMode.PDF_TO_WORD,
                                originalTarget = target
                            )
                        }
                    }
                    FileOptionAction.CONVERT_TO_PDF -> {
                        mainVm.prepareFileForAction(target.filePath, target.uriString, target.displayName) { file ->
                            conversionRequest = ConversionSheetRequest(
                                file = file,
                                fileName = target.displayName,
                                docType = target.docType,
                                mode = ConversionPreviewMode.TO_PDF,
                                originalTarget = target
                            )
                        }
                    }
                    FileOptionAction.ADD_TO_PAGE_COMPOSER -> {
                        mainVm.prepareFileForAction(target.filePath, target.uriString, target.displayName) { file ->
                            mainVm.addDocumentToPageComposer(file, target.displayName, target.docType)
                        }
                    }
                    FileOptionAction.TOGGLE_STAR -> {
                        val id = target.deviceDoc?.id ?: target.filePath
                        if (!id.isNullOrBlank()) {
                            mainVm.setDocumentsFavorite(setOf(id), starred = !isStarred)
                        }
                    }
                    FileOptionAction.CAST -> {
                        mainVm.prepareFileForAction(target.filePath, target.uriString, target.displayName) { file ->
                            scope.launch {
                                val mediaDir = File(mainVm.fileHelper.workspaceDir(), "docx_media")
                                val prepared = withContext(Dispatchers.IO) {
                                    runCatching {
                                        when (target.docType) {
                                            DocType.PDF -> {
                                                val count = mainVm.pdfService.getPageCount(file).coerceAtLeast(1)
                                                CastRenderPlan("Page", count) { idx ->
                                                    val bmp = mainVm.pdfService.renderPageBitmap(file, idx, targetWidthPx = 1440)
                                                    try { TvCastManager.bitmapToPngBytes(bmp) } finally { bmp.recycle() }
                                                }
                                            }
                                            DocType.PPTX -> {
                                                val slides = mainVm.pptxService.readPptx(file)
                                                val safeSlides = slides.ifEmpty { error("No slides found.") }
                                                CastRenderPlan("Slide", safeSlides.size) { idx ->
                                                    val s = safeSlides.getOrNull(idx) ?: return@CastRenderPlan null
                                                    val bmp = mainVm.pptxService.renderSlideToBitmap(s, width = 1280)
                                                    try { TvCastManager.bitmapToPngBytes(bmp) } finally { bmp.recycle() }
                                                }
                                            }
                                            DocType.IMAGE -> {
                                                CastRenderPlan("Image", 1) { _ ->
                                                    val bmp = mainVm.imageService.loadBitmapSafely(file, 1600)
                                                        ?: error("Unable to decode image.")
                                                    try { TvCastManager.bitmapToPngBytes(bmp) } finally { bmp.recycle() }
                                                }
                                            }
                                            DocType.DOCX -> {
                                                val castPdf = File(context.cacheDir, "host_cast_docx_${file.name.hashCode()}.pdf")
                                                val blocks = mainVm.docxService.readDocx(file, mediaDir = mediaDir)
                                                mainVm.docxService.exportToPdf(blocks, castPdf)
                                                val count = mainVm.pdfService.getPageCount(castPdf).coerceAtLeast(1)
                                                CastRenderPlan("Page", count) { idx ->
                                                    val bmp = mainVm.pdfService.renderPageBitmap(castPdf, idx, targetWidthPx = 1440)
                                                    try { TvCastManager.bitmapToPngBytes(bmp) } finally { bmp.recycle() }
                                                }
                                            }
                                            DocType.XLSX, DocType.CSV -> {
                                                val castPdf = File(context.cacheDir, "host_cast_sheet_${file.name.hashCode()}.pdf")
                                                val wb = if (target.docType == DocType.CSV) {
                                                    mainVm.spreadsheetService.readCsv(file)
                                                } else {
                                                    mainVm.spreadsheetService.readXlsx(file)
                                                }
                                                mainVm.spreadsheetService.exportToPdf(wb, castPdf)
                                                val count = mainVm.pdfService.getPageCount(castPdf).coerceAtLeast(1)
                                                CastRenderPlan("Page", count) { idx ->
                                                    val bmp = mainVm.pdfService.renderPageBitmap(castPdf, idx, targetWidthPx = 1440)
                                                    try { TvCastManager.bitmapToPngBytes(bmp) } finally { bmp.recycle() }
                                                }
                                            }
                                            DocType.TXT, DocType.MD, DocType.JSON, DocType.HTML -> {
                                                val castPdf = File(context.cacheDir, "host_cast_text_${file.name.hashCode()}.pdf")
                                                mainVm.pdfService.textToPdf(file.readText(), target.displayName, castPdf)
                                                val count = mainVm.pdfService.getPageCount(castPdf).coerceAtLeast(1)
                                                CastRenderPlan("Page", count) { idx ->
                                                    val bmp = mainVm.pdfService.renderPageBitmap(castPdf, idx, targetWidthPx = 1440)
                                                    try { TvCastManager.bitmapToPngBytes(bmp) } finally { bmp.recycle() }
                                                }
                                            }
                                            DocType.UNSUPPORTED -> error("Unsupported file format.")
                                        }
                                    }
                                }
                                prepared.onSuccess { (noun, count, renderer) ->
                                    castItemNoun = noun
                                    TvCastManager.startCasting(
                                        context = context,
                                        title = target.displayName,
                                        totalPages = count,
                                        initialPage = 0,
                                        renderPagePng = renderer
                                    )
                                    showCastSheet = true
                                }.onFailure { err ->
                                    mainVm.showToast(err.message ?: "Unable to cast ${target.displayName}.", MessageType.ERROR)
                                }
                            }
                        }
                    }
                    FileOptionAction.OPEN_WITH_OTHER_APP -> {
                        mainVm.prepareFileForAction(target.filePath, target.uriString, target.displayName) { file ->
                            val ext = target.displayName.substringAfterLast('.', file.extension.ifBlank { "pdf" })
                            mainVm.openWithOtherApp(file, ext, exactFileName = target.displayName)
                        }
                    }
                    FileOptionAction.SHARE -> {
                        when {
                            target.deviceDoc != null -> mainVm.shareDeviceDocuments(listOf(target.deviceDoc))
                            target.recentItem != null -> mainVm.shareRecentFile(target.recentItem)
                            else -> {
                                mainVm.prepareFileForAction(target.filePath, target.uriString, target.displayName) { file ->
                                    val ext = target.displayName.substringAfterLast('.', file.extension.ifBlank { "pdf" })
                                    mainVm.shareFile(file, ext, exactFileName = target.displayName)
                                }
                            }
                        }
                    }
                    FileOptionAction.RENAME -> {
                        onRequestRename(
                            RenameTargetInfo(
                                currentName = target.displayName,
                                filePath = target.filePath,
                                uriString = target.uriString,
                                recentSizeBytes = target.sizeBytes,
                                isActiveSession = target.isActiveSession
                            )
                        )
                    }
                    FileOptionAction.PRINT -> {
                        mainVm.prepareFileForAction(target.filePath, target.uriString, target.displayName) { file ->
                            scope.launch {
                                val res = FileActionsService.printDocument(
                                    context = context,
                                    sourceFile = file,
                                    displayName = target.displayName,
                                    docType = target.docType,
                                    pdfService = mainVm.pdfService,
                                    docxService = mainVm.docxService,
                                    spreadsheetService = mainVm.spreadsheetService,
                                    pptxService = mainVm.pptxService,
                                    mediaDir = File(mainVm.fileHelper.workspaceDir(), "docx_media")
                                )
                                res.onFailure { err ->
                                    mainVm.showToast(err.message ?: "Unable to open print preview.", MessageType.ERROR)
                                }
                            }
                        }
                    }
                    FileOptionAction.ADD_TO_HOME_SCREEN -> {
                        val pinResult = FileActionsService.pinToHomeScreen(
                            context = context,
                            displayName = target.displayName,
                            docType = target.docType,
                            filePath = target.filePath,
                            uriString = target.uriString
                        )
                        if (pinResult is PinShortcutResult.UnsupportedOrFailed) {
                            mainVm.showToast(pinResult.message, MessageType.ERROR)
                        }
                    }
                    FileOptionAction.INFO -> {
                        infoTarget = target
                    }
                    FileOptionAction.DELETE -> {
                        pendingDeleteTarget = target
                    }
                    FileOptionAction.OPEN_PAPERLY_HOME -> {
                        onOpenPaperlyHome?.invoke()
                    }
                }
            }
        )
    }

    if (infoTarget != null) {
        FileInfoDetailsSheet(
            info = loadedDetails,
            isLoading = isLoadingDetails,
            isDark = isDark,
            reduceTransparency = reduceTransparency,
            onCopyPath = { path ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("File Path", path))
                mainVm.showToast("Path copied")
            },
            onDismiss = { infoTarget = null }
        )
    }

    pendingDeleteTarget?.let { delTarget ->
        FileDeleteConfirmDialog(
            fileNames = listOf(delTarget.displayName),
            onConfirmDelete = {
                pendingDeleteTarget = null
                val docItem = delTarget.deviceDoc ?: delTarget.filePath?.let { path ->
                    val f = File(path)
                    DeviceDocumentItem(
                        id = path,
                        name = delTarget.displayName,
                        path = path,
                        folderName = f.parentFile?.name.orEmpty(),
                        sizeBytes = delTarget.sizeBytes,
                        lastModifiedMs = delTarget.lastModifiedMs,
                        docType = delTarget.docType
                    )
                }
                if (docItem != null) {
                    mainVm.deleteDeviceDocumentsWithUndo(listOf(docItem)) {
                        if (delTarget.isActiveSession) {
                            onDeletedActiveFile?.invoke()
                        }
                    }
                }
            },
            onDismiss = { pendingDeleteTarget = null }
        )
    }

    conversionRequest?.let { req ->
        ConversionPreviewSheet(
            sourceFile = req.file,
            sourceFileName = req.fileName,
            sourceDocType = req.docType,
            mode = req.mode,
            mainVm = mainVm,
            isDark = isDark,
            reduceTransparency = reduceTransparency,
            onOpenGenerated = { outFile, outName, outType ->
                conversionRequest = null
                mainVm.openGeneratedFileInWorkspace(outFile, outName, outType)
            },
            onRunOcrFirst = if (req.docType == DocType.PDF && req.mode == ConversionPreviewMode.PDF_TO_WORD) {
                {
                    conversionRequest = null
                    if (req.originalTarget.isActiveSession) {
                        onActivePdfTabRequest?.invoke(PdfWorkspaceTab.TEXT)
                    } else if (req.originalTarget.deviceDoc != null) {
                        mainVm.openDeviceDocument(req.originalTarget.deviceDoc, initialPdfTab = "TEXT")
                    } else if (!req.originalTarget.uriString.isNullOrBlank()) {
                        runCatching { Uri.parse(req.originalTarget.uriString) }.getOrNull()?.let { u ->
                            mainVm.openSingleUri(u, initialPdfTab = "TEXT")
                        }
                    }
                }
            } else null,
            onDismiss = { conversionRequest = null }
        )
    }

    if (showCastSheet) {
        TvCastSheet(
            status = castStatus,
            itemNoun = castItemNoun,
            onRefreshEndpoints = { TvCastManager.refreshEndpoints() },
            onPrevPage = { TvCastManager.stepPage(-1) },
            onNextPage = { TvCastManager.stepPage(1) },
            onToggleBlankScreen = { TvCastManager.toggleBlankScreen() },
            onToggleExternalDisplay = {
                if (!TvCastManager.toggleExternalDisplayMirror(context) &&
                    castStatus.activeExternalDisplayName == null
                ) {
                    mainVm.showToast("No external display attached; use Wi-Fi / Hotspot URL in any browser.", MessageType.INFO)
                }
            },
            onStopCasting = { TvCastManager.stopCasting() },
            onCopiedUrl = { url -> mainVm.showToast("Copied $url") },
            onDismiss = { showCastSheet = false }
        )
    }
}
