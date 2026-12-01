package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.PreferencesRepository
import com.example.model.ActiveDocumentSession
import com.example.model.AppSettings
import com.example.model.BatchItemStatus
import com.example.model.BatchOperationType
import com.example.model.BatchQueueItem
import com.example.model.CompressionMode
import com.example.model.DeviceDocumentItem
import com.example.model.DiffLine
import com.example.model.DocType
import com.example.model.DocumentFilterCategory
import com.example.model.HomeDocViewMode
import com.example.model.ImageEditConfig
import com.example.model.OcrLanguage
import com.example.model.OperationProgress
import com.example.model.PdfPageSize
import com.example.model.RecentFileItem
import com.example.model.RichBlock
import com.example.model.RichBlockType
import com.example.model.ThemeMode
import com.example.service.DeviceDocumentScanner
import com.example.service.DocxService
import com.example.service.FileHelperService
import com.example.service.ImageService
import com.example.service.OcrService
import com.example.service.PdfService
import com.example.service.PptxService
import com.example.service.SpreadsheetService
import com.example.service.TextCodeService
import com.example.service.ApkCompatibilityResult
import com.example.service.UpdateCheckResult
import com.example.service.UpdateCheckerService
import com.example.util.SupportConstants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface MainNavEvent {
    data class OpenWorkspace(val docType: DocType) : MainNavEvent
    data class OpenTools(val tool: String) : MainNavEvent
}

data class PendingExport(
    val file: File,
    val suggestedName: String,
    val mimeType: String
)

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class Available(
        val latestVersion: String,
        val releaseUrl: String,
        val apkDownloadUrl: String? = null,
        val apkFileName: String? = null,
        val apkSizeBytes: Long? = null,
        val releaseNotes: String = ""
    ) : AppUpdateUiState
    data class Downloading(
        val latestVersion: String,
        val progressFraction: Float?,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateUiState
    data class ReadyToInstall(
        val latestVersion: String,
        val releaseUrl: String,
        val apkFile: File,
        val compatibilityWarning: String? = null
    ) : AppUpdateUiState
    data class NotAvailable(val message: String) : AppUpdateUiState
    data class Error(val message: String) : AppUpdateUiState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val prefsRepo = PreferencesRepository(application)
    val fileHelper = FileHelperService(application)
    val documentScanner = DeviceDocumentScanner(application)
    val ocrService = OcrService()
    val pdfService = PdfService(ocrService)
    val docxService = DocxService()
    val spreadsheetService = SpreadsheetService()
    val pptxService = PptxService()
    val imageService = ImageService()
    val textCodeService = TextCodeService()

    val settings: StateFlow<AppSettings> = prefsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val recentFiles: StateFlow<List<RecentFileItem>> = prefsRepo.recentFilesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favoriteDocIds: StateFlow<Set<String>> = prefsRepo.favoriteDocIdsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val githubRepo: StateFlow<String> = prefsRepo.githubRepoFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val lastSeenUpdateVersion: StateFlow<String> = prefsRepo.lastSeenUpdateVersionFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val pinnedQuickToolIds: StateFlow<List<String>> = prefsRepo.pinnedQuickToolIdsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val hasSeenOnboardingTour: StateFlow<Boolean?> = prefsRepo.hasSeenOnboardingTourFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _appUpdateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val appUpdateState: StateFlow<AppUpdateUiState> = _appUpdateState.asStateFlow()

    val showSettingsUpdateDot: StateFlow<Boolean> = combine(
        _appUpdateState,
        lastSeenUpdateVersion
    ) { state, seenVersion ->
        state is AppUpdateUiState.Available &&
            state.latestVersion.isNotBlank() &&
            state.latestVersion != seenVersion
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _activeSession = MutableStateFlow<ActiveDocumentSession?>(null)
    val activeSession: StateFlow<ActiveDocumentSession?> = _activeSession.asStateFlow()

    private val _progress = MutableStateFlow<OperationProgress?>(null)
    val progress: StateFlow<OperationProgress?> = _progress.asStateFlow()

    private val _toastMessage = Channel<String>(Channel.BUFFERED)
    val toastMessage = _toastMessage.receiveAsFlow()

    private val _navEvents = Channel<MainNavEvent>(Channel.BUFFERED)
    val navEvents = _navEvents.receiveAsFlow()

    private val _pendingExport = MutableStateFlow<PendingExport?>(null)
    val pendingExport: StateFlow<PendingExport?> = _pendingExport.asStateFlow()

    // Merge PDFs state
    private val _mergeList = MutableStateFlow<List<Pair<String, File>>>(emptyList())
    val mergeList: StateFlow<List<Pair<String, File>>> = _mergeList.asStateFlow()

    // Images to PDF state
    private val _imagesForPdf = MutableStateFlow<List<Pair<String, File>>>(emptyList())
    val imagesForPdf: StateFlow<List<Pair<String, File>>> = _imagesForPdf.asStateFlow()

    // Batch Queue state
    private val _batchItems = MutableStateFlow<List<BatchQueueItem>>(emptyList())
    val batchItems: StateFlow<List<BatchQueueItem>> = _batchItems.asStateFlow()

    // Diff state
    private val _diffLines = MutableStateFlow<List<DiffLine>>(emptyList())
    val diffLines: StateFlow<List<DiffLine>> = _diffLines.asStateFlow()
    private val _diffFileNames = MutableStateFlow<Pair<String, String>>("" to "")
    val diffFileNames: StateFlow<Pair<String, String>> = _diffFileNames.asStateFlow()

    // Device Storage Documents state
    private val _storagePermissionGranted = MutableStateFlow(documentScanner.hasStoragePermission())
    val storagePermissionGranted: StateFlow<Boolean> = _storagePermissionGranted.asStateFlow()

    private val _deviceDocuments = MutableStateFlow<List<DeviceDocumentItem>>(emptyList())
    val deviceDocuments: StateFlow<List<DeviceDocumentItem>> = _deviceDocuments.asStateFlow()

    private val _isScanningDocs = MutableStateFlow(false)
    val isScanningDocs: StateFlow<Boolean> = _isScanningDocs.asStateFlow()

    private val _docFilterCategory = MutableStateFlow(DocumentFilterCategory.ALL)
    val docFilterCategory: StateFlow<DocumentFilterCategory> = _docFilterCategory.asStateFlow()

    private val _docSearchQuery = MutableStateFlow("")
    val docSearchQuery: StateFlow<String> = _docSearchQuery.asStateFlow()

    private val _pendingPdfInitialTab = MutableStateFlow<String?>(null)
    val pendingPdfInitialTab: StateFlow<String?> = _pendingPdfInitialTab.asStateFlow()

    private var activeJob: Job? = null

    @Volatile
    var splashCompletedThisProcess: Boolean = false
        private set

    fun markLaunchSplashCompleted() {
        splashCompletedThisProcess = true
    }

    init {
        if (_storagePermissionGranted.value) {
            refreshStorageAndScan()
        }
        checkForAppUpdatesSilently()
    }

    fun refreshStorageAndScan() {
        val granted = documentScanner.hasStoragePermission()
        _storagePermissionGranted.value = granted
        if (!granted) {
            _deviceDocuments.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isScanningDocs.value = true
            runCatching {
                documentScanner.scanAllDocuments()
            }.onSuccess { docs ->
                _deviceDocuments.value = docs
            }.onFailure {
                showToast("Could not scan device documents.")
            }
            _isScanningDocs.value = false
        }
    }

    fun setDocFilterCategory(category: DocumentFilterCategory) {
        _docFilterCategory.value = category
    }

    fun setDocSearchQuery(query: String) {
        _docSearchQuery.value = query
    }

    fun toggleFavoriteDocument(doc: DeviceDocumentItem) {
        viewModelScope.launch {
            prefsRepo.toggleFavoriteDoc(doc.id)
        }
    }

    fun shareDeviceDocuments(docs: List<DeviceDocumentItem>) {
        if (docs.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                fileHelper.shareFiles(
                    files = docs.map { File(it.path) },
                    title = if (docs.size == 1) "Share ${docs.first().name}" else "Share ${docs.size} documents"
                )
            }.onFailure {
                showToast(it.message ?: "Unable to share selected document(s).")
            }
        }
    }

    fun deleteDeviceDocuments(docs: List<DeviceDocumentItem>, onComplete: () -> Unit = {}) {
        if (docs.isEmpty()) return
        viewModelScope.launch {
            val deletedIds = mutableSetOf<String>()
            var failedCount = 0
            docs.forEach { doc ->
                val ok = runCatching { fileHelper.deleteDeviceFile(File(doc.path)) }.getOrDefault(false)
                if (ok) deletedIds.add(doc.id) else failedCount++
            }
            if (deletedIds.isNotEmpty()) {
                _deviceDocuments.value = _deviceDocuments.value.filterNot { it.id in deletedIds }
                prefsRepo.removeFavoriteDocs(deletedIds)
            }
            onComplete()
            when {
                failedCount == 0 -> showToast(
                    if (deletedIds.size == 1) "Deleted 1 document permanently"
                    else "Deleted ${deletedIds.size} documents permanently"
                )
                deletedIds.isNotEmpty() -> showToast(
                    "Deleted ${deletedIds.size}, failed to delete $failedCount file(s)"
                )
                else -> showToast("Could not delete selected file(s). Check storage permissions.")
            }
        }
    }

    fun openDeviceDocument(item: DeviceDocumentItem) {
        viewModelScope.launch {
            _progress.value = OperationProgress("Opening document", item.name, null, false)
            try {
                val src = File(item.path)
                val localFile = fileHelper.copyLocalFileToTempFile(src, item.name)
                val session = ActiveDocumentSession(
                    fileName = item.name,
                    workingFile = localFile,
                    docType = item.docType,
                    sizeBytes = item.sizeBytes,
                    sourceUri = Uri.fromFile(src),
                    isDirty = false
                )
                _activeSession.value = session
                prefsRepo.addRecentFile(
                    RecentFileItem(
                        name = item.name,
                        sizeBytes = item.sizeBytes,
                        docType = item.docType,
                        uriString = Uri.fromFile(src).toString()
                    )
                )
                _navEvents.trySend(MainNavEvent.OpenWorkspace(item.docType))
            } catch (e: Exception) {
                showToast(e.message ?: "Unable to open ${item.name}.")
            } finally {
                _progress.value = null
            }
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (uri != null) openSingleUri(uri)
            }
            Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (uri != null) openSingleUri(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                if (!uris.isNullOrEmpty()) openMultipleUris(uris)
            }
        }
    }

    fun showToast(msg: String) {
        _toastMessage.trySend(msg)
    }

    fun cancelActiveTask() {
        activeJob?.cancel()
        _progress.value = null
        showToast("Operation cancelled")
    }

    fun runTask(
        title: String,
        detail: String = "",
        cancellable: Boolean = true,
        block: suspend (updateProgress: (String, Float?) -> Unit) -> Unit
    ) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _progress.value = OperationProgress(title, detail, null, cancellable)
            try {
                block { msg, pct ->
                    _progress.value = OperationProgress(title, msg, pct, cancellable)
                }
            } catch (_: CancellationException) {
                // User cancelled
            } catch (oom: OutOfMemoryError) {
                showToast("File is too large for available memory. Try a smaller resolution or page range.")
            } catch (e: Exception) {
                showToast(e.message ?: "Something went wrong while processing.")
            } finally {
                _progress.value = null
            }
        }
    }

    fun openSingleUri(uri: Uri) {
        viewModelScope.launch {
            val inspected = fileHelper.inspectUri(uri)
            if (inspected.docType == DocType.UNSUPPORTED) {
                showToast(inspected.unsupportedReason ?: "Unsupported file format.")
                return@launch
            }
            _progress.value = OperationProgress("Opening file", inspected.name, null, false)
            try {
                val localFile = fileHelper.copyUriToTempFile(uri, inspected.name)
                val size = if (inspected.sizeBytes > 0) inspected.sizeBytes else localFile.length()
                val session = ActiveDocumentSession(
                    fileName = inspected.name,
                    workingFile = localFile,
                    docType = inspected.docType,
                    sizeBytes = size,
                    sourceUri = uri,
                    isDirty = false
                )
                _activeSession.value = session
                prefsRepo.addRecentFile(
                    RecentFileItem(
                        name = inspected.name,
                        sizeBytes = size,
                        docType = inspected.docType,
                        uriString = uri.toString()
                    )
                )
                _navEvents.trySend(MainNavEvent.OpenWorkspace(inspected.docType))
            } catch (e: Exception) {
                showToast(e.message ?: "Could not open ${inspected.name}.")
            } finally {
                _progress.value = null
            }
        }
    }

    fun openMultipleUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (uris.size == 1) {
            openSingleUri(uris.first())
            return
        }
        viewModelScope.launch {
            val inspected = uris.map { it to fileHelper.inspectUri(it) }
            val pdfs = inspected.filter { it.second.docType == DocType.PDF }
            val images = inspected.filter { it.second.docType == DocType.IMAGE }
            when {
                pdfs.size == inspected.size -> {
                    val copied = pdfs.map { (uri, info) -> info.name to fileHelper.copyUriToTempFile(uri, info.name) }
                    _mergeList.value = copied
                    _navEvents.trySend(MainNavEvent.OpenTools("MERGE"))
                }
                images.size == inspected.size -> {
                    val copied = images.map { (uri, info) -> info.name to fileHelper.copyUriToTempFile(uri, info.name) }
                    _imagesForPdf.value = copied
                    _navEvents.trySend(MainNavEvent.OpenTools("IMAGES_TO_PDF"))
                }
                else -> {
                    _batchItems.value = inspected
                        .filter { it.second.docType != DocType.UNSUPPORTED }
                        .map { (uri, info) ->
                            BatchQueueItem(name = info.name, sizeBytes = info.sizeBytes, uri = uri)
                        }
                    if (_batchItems.value.isEmpty()) {
                        showToast("None of the selected files are in a supported format.")
                    } else {
                        _navEvents.trySend(MainNavEvent.OpenTools("BATCH"))
                    }
                }
            }
        }
    }

    fun createNewDocx() {
        viewModelScope.launch {
            val file = fileHelper.createTempFile("Untitled_Document", "docx")
            docxService.writeDocx(
                listOf(
                    RichBlock(type = RichBlockType.HEADING_1, text = "Untitled Document", isBold = true, fontSizeSp = 24),
                    RichBlock(type = RichBlockType.PARAGRAPH, text = "Start writing your document here...")
                ),
                file
            )
            _activeSession.value = ActiveDocumentSession(
                fileName = "Untitled Document.docx",
                workingFile = file,
                docType = DocType.DOCX,
                sizeBytes = file.length(),
                isDirty = true
            )
            _navEvents.trySend(MainNavEvent.OpenWorkspace(DocType.DOCX))
        }
    }

    fun createNewTextFile() {
        viewModelScope.launch {
            val file = fileHelper.createTempFile("notes", "md")
            file.writeText("# New Note\n\nWrite Markdown, plain text, or paste JSON here.\n")
            _activeSession.value = ActiveDocumentSession(
                fileName = "notes.md",
                workingFile = file,
                docType = DocType.MD,
                sizeBytes = file.length(),
                isDirty = true
            )
            _navEvents.trySend(MainNavEvent.OpenWorkspace(DocType.MD))
        }
    }

    fun createNewSpreadsheet() {
        viewModelScope.launch {
            val file = fileHelper.createTempFile("New_Sheet", "xlsx")
            val initialSheet = com.example.model.SpreadsheetSheet(
                name = "Sheet1",
                rows = listOf(
                    listOf("Item", "Category", "Qty", "Amount"),
                    listOf("", "", "", ""),
                    listOf("", "", "", ""),
                    listOf("Total", "", "", "=SUM(D2:D3)")
                )
            )
            spreadsheetService.writeXlsx(
                com.example.model.SpreadsheetWorkbook(sheets = listOf(initialSheet)),
                file
            )
            _activeSession.value = ActiveDocumentSession(
                fileName = "New_Sheet.xlsx",
                workingFile = file,
                docType = DocType.XLSX,
                sizeBytes = file.length(),
                isDirty = true
            )
            _navEvents.trySend(MainNavEvent.OpenWorkspace(DocType.XLSX))
        }
    }

    fun openGeneratedFileInWorkspace(file: File, name: String, docType: DocType) {
        viewModelScope.launch {
            val workingCopy = fileHelper.copyLocalFileToTempFile(file, name)
            _activeSession.value = ActiveDocumentSession(
                fileName = name,
                workingFile = workingCopy,
                docType = docType,
                sizeBytes = workingCopy.length(),
                sourceUri = Uri.fromFile(workingCopy),
                isDirty = false
            )
            _navEvents.trySend(MainNavEvent.OpenWorkspace(docType))
        }
    }

    fun updateActiveSessionFile(newFile: File, newName: String? = null, markDirty: Boolean = true) {
        val current = _activeSession.value ?: return
        _activeSession.value = current.copy(
            workingFile = newFile,
            fileName = newName ?: current.fileName,
            sizeBytes = newFile.length(),
            isDirty = markDirty
        )
    }

    fun markSessionSaved() {
        _activeSession.value = _activeSession.value?.copy(isDirty = false)
    }

    fun requestSaveAs(file: File, suggestedName: String, mimeType: String) {
        _pendingExport.value = PendingExport(file, suggestedName, mimeType)
    }

    fun completeSaveAs(targetUri: Uri?) {
        val pending = _pendingExport.value ?: return
        _pendingExport.value = null
        if (targetUri == null) return
        viewModelScope.launch {
            runCatching {
                fileHelper.writeFileToUri(pending.file, targetUri)
                markSessionSaved()
            }.onSuccess {
                showToast("Saved ${pending.suggestedName}")
            }.onFailure {
                showToast(it.message ?: "Failed to save file.")
            }
        }
    }

    fun shareFile(file: File, ext: String) {
        runCatching {
            fileHelper.shareFile(file, FileHelperService.mimeForExtension(ext))
        }.onFailure {
            showToast(it.message ?: "Unable to open share sheet.")
        }
    }

    // --- Merge PDFs ---
    fun addMergeFiles(uris: List<Uri>) {
        viewModelScope.launch {
            val added = uris.mapNotNull { uri ->
                val info = fileHelper.inspectUri(uri)
                if (info.docType == DocType.PDF) {
                    info.name to fileHelper.copyUriToTempFile(uri, info.name)
                } else null
            }
            _mergeList.value = _mergeList.value + added
            if (added.size < uris.size) showToast("Skipped non-PDF files.")
        }
    }

    fun moveMergeItem(from: Int, to: Int) {
        val list = _mergeList.value.toMutableList()
        if (from in list.indices && to in list.indices) {
            val item = list.removeAt(from)
            list.add(to, item)
            _mergeList.value = list
        }
    }

    fun removeMergeItem(index: Int) {
        val list = _mergeList.value.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            _mergeList.value = list
        }
    }

    fun executeMergePdfs(onReady: (File, String) -> Unit) {
        val items = _mergeList.value
        if (items.size < 2) {
            showToast("Add at least 2 PDF files to merge.")
            return
        }
        runTask("Merging PDFs", "Combining ${items.size} documents...") { update ->
            val out = fileHelper.createTempFile("merged", "pdf")
            update("Merging pages...", 0.5f)
            pdfService.mergePdfs(items.map { it.second }, out)
            onReady(out, "merged_document.pdf")
        }
    }

    // --- Images to PDF ---
    fun addImagesForPdf(uris: List<Uri>) {
        viewModelScope.launch {
            val added = uris.mapNotNull { uri ->
                val info = fileHelper.inspectUri(uri)
                if (info.docType == DocType.IMAGE) {
                    info.name to fileHelper.copyUriToTempFile(uri, info.name)
                } else null
            }
            _imagesForPdf.value = _imagesForPdf.value + added
        }
    }

    fun removeImageForPdf(index: Int) {
        val list = _imagesForPdf.value.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            _imagesForPdf.value = list
        }
    }

    fun moveImageForPdf(from: Int, to: Int) {
        val list = _imagesForPdf.value.toMutableList()
        if (from in list.indices && to in list.indices) {
            val item = list.removeAt(from)
            list.add(to, item)
            _imagesForPdf.value = list
        }
    }

    fun appendImagesForPdf(files: List<Pair<String, File>>) {
        if (files.isEmpty()) return
        _imagesForPdf.value = _imagesForPdf.value + files
    }

    fun openGeneratedPdfInWorkspace(file: File, name: String, initialTab: String = "VIEW") {
        viewModelScope.launch {
            val workingCopy = fileHelper.copyLocalFileToTempFile(file, name)
            _pendingPdfInitialTab.value = initialTab
            _activeSession.value = ActiveDocumentSession(
                fileName = name,
                workingFile = workingCopy,
                docType = DocType.PDF,
                sizeBytes = workingCopy.length(),
                sourceUri = Uri.fromFile(workingCopy),
                isDirty = false
            )
            _navEvents.trySend(MainNavEvent.OpenWorkspace(DocType.PDF))
        }
    }

    fun consumePendingPdfInitialTab(): String? {
        val tab = _pendingPdfInitialTab.value
        _pendingPdfInitialTab.value = null
        return tab
    }

    fun addGeneratedPdfToMerge(file: File, name: String) {
        viewModelScope.launch {
            val copy = fileHelper.copyLocalFileToTempFile(file, name)
            _mergeList.value = _mergeList.value + (name to copy)
            _navEvents.trySend(MainNavEvent.OpenTools("MERGE"))
        }
    }

    fun convertImagesToPdf(
        pageSize: PdfPageSize,
        marginPt: Float,
        landscape: Boolean,
        onReady: (File, String) -> Unit
    ) {
        val items = _imagesForPdf.value
        if (items.isEmpty()) {
            showToast("Select at least one image.")
            return
        }
        runTask("Creating PDF", "Converting ${items.size} images...") { update ->
            val out = fileHelper.createTempFile("images_bundle", "pdf")
            pdfService.imagesToPdf(items.map { it.second }, out, pageSize, marginPt, landscape) { cur, total ->
                update("Embedding image $cur of $total", cur.toFloat() / total.coerceAtLeast(1))
            }
            onReady(out, "images_to_pdf.pdf")
        }
    }

    // --- Batch Queue ---
    fun addBatchFiles(uris: List<Uri>) {
        viewModelScope.launch {
            val added = uris.mapNotNull { uri ->
                val info = fileHelper.inspectUri(uri)
                if (info.docType != DocType.UNSUPPORTED) {
                    BatchQueueItem(name = info.name, sizeBytes = info.sizeBytes, uri = uri)
                } else null
            }
            _batchItems.value = _batchItems.value + added
        }
    }

    fun clearBatchQueue() {
        _batchItems.value = emptyList()
    }

    fun runBatchQueue(operation: BatchOperationType, onOutputReady: (File, String, String) -> Unit) {
        val queue = _batchItems.value
        if (queue.isEmpty()) {
            showToast("Add files to the batch queue first.")
            return
        }
        runTask("Running Batch Queue", operation.label) { update ->
            val localPairs = mutableListOf<Pair<String, File>>()
            queue.forEachIndexed { idx, item ->
                _batchItems.value = _batchItems.value.map {
                    if (it.id == item.id) it.copy(status = BatchItemStatus.RUNNING, detail = "Preparing...") else it
                }
                val copied = fileHelper.copyUriToTempFile(item.uri, item.name)
                localPairs.add(item.name to copied)
                update("Prepared ${idx + 1}/${queue.size}", (idx + 1).toFloat() / (queue.size * 2f))
            }

            when (operation) {
                BatchOperationType.COMPRESS_IMAGES -> {
                    val outZip = fileHelper.createTempFile("batch_compressed_images", "zip")
                    imageService.batchCompressToZip(localPairs, ImageEditConfig(), outZip) { idx, name ->
                        update("Compressing $name...", 0.5f + (idx + 1).toFloat() / (localPairs.size * 2f))
                        _batchItems.value = _batchItems.value.mapIndexed { i, q ->
                            if (i <= idx) q.copy(status = BatchItemStatus.DONE, detail = "Compressed") else q
                        }
                    }
                    onOutputReady(outZip, "compressed_images.zip", "application/zip")
                }
                BatchOperationType.IMAGES_TO_PDF -> {
                    val outPdf = fileHelper.createTempFile("batch_images", "pdf")
                    pdfService.imagesToPdf(localPairs.map { it.second }, outPdf, settings.value.defaultPageSize) { cur, total ->
                        update("Adding image $cur/$total...", 0.5f + cur.toFloat() / (total * 2f))
                    }
                    _batchItems.value = _batchItems.value.map { it.copy(status = BatchItemStatus.DONE, detail = "Added to PDF") }
                    onOutputReady(outPdf, "batch_images.pdf", "application/pdf")
                }
                BatchOperationType.MERGE_PDFS -> {
                    val outPdf = fileHelper.createTempFile("batch_merged", "pdf")
                    pdfService.mergePdfs(localPairs.map { it.second }, outPdf)
                    _batchItems.value = _batchItems.value.map { it.copy(status = BatchItemStatus.DONE, detail = "Merged") }
                    onOutputReady(outPdf, "merged_batch.pdf", "application/pdf")
                }
                BatchOperationType.OCR_IMAGES -> {
                    val combined = StringBuilder()
                    localPairs.forEachIndexed { idx, (name, file) ->
                        update("OCR $name...", 0.5f + (idx + 1).toFloat() / (localPairs.size * 2f))
                        val bmp = imageService.loadBitmapSafely(file)
                        try {
                            val res = ocrService.recognizeBitmap(bmp, settings.value.defaultOcrLanguage)
                            combined.append("=== $name ===\n${res.fullText}\n\n")
                            _batchItems.value = _batchItems.value.mapIndexed { i, q ->
                                if (i == idx) q.copy(status = BatchItemStatus.DONE, detail = "OCR complete") else q
                            }
                        } finally {
                            bmp.recycle()
                        }
                    }
                    val outTxt = fileHelper.createTempFile("batch_ocr", "txt")
                    outTxt.writeText(combined.toString())
                    onOutputReady(outTxt, "ocr_results.txt", "text/plain")
                }
            }
        }
    }

    // --- Diff Compare ---
    fun compareTextFiles(leftUri: Uri, rightUri: Uri) {
        viewModelScope.launch {
            runCatching {
                val leftInfo = fileHelper.inspectUri(leftUri)
                val rightInfo = fileHelper.inspectUri(rightUri)
                val leftFile = fileHelper.copyUriToTempFile(leftUri, leftInfo.name)
                val rightFile = fileHelper.copyUriToTempFile(rightUri, rightInfo.name)
                val lines = textCodeService.computeDiff(leftFile.readText(), rightFile.readText())
                _diffFileNames.value = leftInfo.name to rightInfo.name
                _diffLines.value = lines
            }.onFailure {
                showToast(it.message ?: "Failed to compare files.")
            }
        }
    }

    // --- Format Conversions ---
    fun convertPdfToExcel(
        uri: Uri,
        onReady: (outputFile: File, outputName: String, mimeType: String, targetDocType: DocType?) -> Unit
    ) {
        runTask("PDF to Excel", "Inspecting PDF tables...") { update ->
            val info = fileHelper.inspectUri(uri)
            if (info.docType != DocType.PDF) {
                throw IllegalArgumentException("Please select a valid PDF file.")
            }
            val src = fileHelper.copyUriToTempFile(uri, info.name)
            val workbook = pdfService.extractPdfToWorkbook(src) { page, total ->
                update("Extracting page $page/$total...", (page.toFloat() / total.coerceAtLeast(1)) * 0.85f)
            }
            update("Writing Excel workbook...", 0.92f)
            val out = fileHelper.createTempFile("pdf_table", "xlsx")
            spreadsheetService.writeXlsx(workbook, out)
            val outName = FileHelperService.suggestOutputName(info.name, "converted", "xlsx")
            onReady(out, outName, FileHelperService.mimeForExtension("xlsx"), DocType.XLSX)
        }
    }

    fun convertExcelToPdf(
        uri: Uri,
        onReady: (outputFile: File, outputName: String, mimeType: String, targetDocType: DocType?) -> Unit
    ) {
        runTask("Excel to PDF", "Reading spreadsheet...") { update ->
            val info = fileHelper.inspectUri(uri)
            if (info.docType != DocType.XLSX && info.docType != DocType.CSV) {
                throw IllegalArgumentException("Please select an Excel (.xlsx) or CSV (.csv) file.")
            }
            val src = fileHelper.copyUriToTempFile(uri, info.name)
            update("Parsing sheets...", 0.35f)
            val workbook = if (info.docType == DocType.CSV) {
                spreadsheetService.readCsv(src)
            } else {
                spreadsheetService.readXlsx(src)
            }
            update("Rendering PDF pages...", 0.7f)
            val out = fileHelper.createTempFile("sheet_pdf", "pdf")
            spreadsheetService.exportToPdf(workbook, out)
            val outName = FileHelperService.suggestOutputName(info.name, "pdf", "pdf")
            onReady(out, outName, "application/pdf", DocType.PDF)
        }
    }

    fun convertPdfToWord(
        uri: Uri,
        onReady: (outputFile: File, outputName: String, mimeType: String, targetDocType: DocType?) -> Unit
    ) {
        runTask("PDF to Word", "Extracting structured text...") { update ->
            val info = fileHelper.inspectUri(uri)
            if (info.docType != DocType.PDF) {
                throw IllegalArgumentException("Please select a valid PDF file.")
            }
            val src = fileHelper.copyUriToTempFile(uri, info.name)
            val blocks = pdfService.extractPdfToRichBlocks(src) { page, total ->
                update("Extracting page $page/$total...", (page.toFloat() / total.coerceAtLeast(1)) * 0.85f)
            }
            update("Generating Word (.docx)...", 0.92f)
            val out = fileHelper.createTempFile("pdf_word", "docx")
            docxService.writeDocx(blocks, out)
            val outName = FileHelperService.suggestOutputName(info.name, "converted", "docx")
            onReady(out, outName, FileHelperService.mimeForExtension("docx"), DocType.DOCX)
        }
    }

    fun convertWordToPdf(
        uri: Uri,
        onReady: (outputFile: File, outputName: String, mimeType: String, targetDocType: DocType?) -> Unit
    ) {
        runTask("Word to PDF", "Reading Word document...") { update ->
            val info = fileHelper.inspectUri(uri)
            if (info.docType != DocType.DOCX) {
                throw IllegalArgumentException("Please select a valid Word (.docx) file.")
            }
            val src = fileHelper.copyUriToTempFile(uri, info.name)
            update("Formatting paragraphs & tables...", 0.45f)
            val blocks = docxService.readDocx(src)
            update("Rendering PDF...", 0.8f)
            val out = fileHelper.createTempFile("word_pdf", "pdf")
            docxService.exportToPdf(blocks, out)
            val outName = FileHelperService.suggestOutputName(info.name, "pdf", "pdf")
            onReady(out, outName, "application/pdf", DocType.PDF)
        }
    }

    fun convertPptxToPdf(
        uri: Uri,
        onReady: (outputFile: File, outputName: String, mimeType: String, targetDocType: DocType?) -> Unit
    ) {
        runTask("PowerPoint to PDF", "Reading slides...") { update ->
            val info = fileHelper.inspectUri(uri)
            if (info.docType != DocType.PPTX) {
                throw IllegalArgumentException("Please select a valid PowerPoint (.ppt / .pptx) file.")
            }
            val src = fileHelper.copyUriToTempFile(uri, info.name)
            update("Parsing slides...", 0.35f)
            val slides = pptxService.readPptx(src)
            update("Rendering ${slides.size} slide(s) to PDF...", 0.75f)
            val out = fileHelper.createTempFile("slides_pdf", "pdf")
            pptxService.exportToPdf(slides, out)
            val outName = FileHelperService.suggestOutputName(info.name, "slides", "pdf")
            onReady(out, outName, "application/pdf", DocType.PDF)
        }
    }

    fun convertPptxToImagesZip(
        uri: Uri,
        onReady: (outputFile: File, outputName: String, mimeType: String, targetDocType: DocType?) -> Unit
    ) {
        runTask("PowerPoint to Images", "Reading slides...") { update ->
            val info = fileHelper.inspectUri(uri)
            if (info.docType != DocType.PPTX) {
                throw IllegalArgumentException("Please select a valid PowerPoint (.ppt / .pptx) file.")
            }
            val src = fileHelper.copyUriToTempFile(uri, info.name)
            val slides = pptxService.readPptx(src)
            update("Rendering ${slides.size} PNG slides...", 0.65f)
            val out = fileHelper.createTempFile("slides_png", "zip")
            pptxService.exportSlidesAsZip(slides, out)
            val outName = FileHelperService.suggestOutputName(info.name, "slides", "zip")
            onReady(out, outName, "application/zip", null)
        }
    }

    // --- Settings ---
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(themeMode = mode) }
        showToast("Theme set to ${mode.label}")
    }

    fun setUseDynamicColor(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(useDynamicColor = enabled) }
        showToast(
            if (enabled) "Device wallpaper colors enabled"
            else "Using default Paperly colors"
        )
    }

    fun cycleThemeMode() {
        val next = when (settings.value.themeMode) {
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.SYSTEM
        }
        setThemeMode(next)
    }

    fun setDefaultCompression(mode: CompressionMode) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(defaultCompression = mode) }
        showToast("Default compression set to ${mode.label}")
    }

    fun setDefaultOcrLanguage(lang: OcrLanguage) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(defaultOcrLanguage = lang) }
        showToast("OCR language set to ${lang.label}")
    }

    fun setDefaultPageSize(size: PdfPageSize) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(defaultPageSize = size) }
        showToast("Default page size set to ${size.label}")
    }

    fun toggleHomeDocViewMode() = viewModelScope.launch {
        val next = if (settings.value.homeDocViewMode == HomeDocViewMode.LIST) {
            HomeDocViewMode.GRID
        } else {
            HomeDocViewMode.LIST
        }
        prefsRepo.updateSettings { it.copy(homeDocViewMode = next) }
    }

    fun togglePinnedQuickTool(toolId: String, label: String) = viewModelScope.launch {
        val pinnedNow = prefsRepo.togglePinnedQuickTool(toolId)
        showToast(if (pinnedNow) "Pinned $label to Home" else "Unpinned $label")
    }

    fun completeOnboardingTour() = viewModelScope.launch {
        prefsRepo.setHasSeenOnboardingTour(true)
    }

    fun reopenOnboardingTour() = viewModelScope.launch {
        prefsRepo.setHasSeenOnboardingTour(false)
    }

    fun clearRecentFiles() = viewModelScope.launch {
        prefsRepo.clearRecentFiles()
        showToast("Recent files list cleared")
    }

    fun resetAllSettings() = viewModelScope.launch {
        prefsRepo.resetSettings()
        showToast("All settings reset to default")
    }

    fun saveGithubRepo(
        rawInput: String,
        checkAfterSave: Boolean = false,
        onUpdateAvailable: (String) -> Unit = {}
    ) = viewModelScope.launch {
        val normalized = UpdateCheckerService.normalizeGithubRepoInput(rawInput)
        if (normalized == null) {
            showToast("Enter a valid GitHub repo (e.g. username/Paperly)")
            return@launch
        }
        prefsRepo.setGithubRepo(normalized)
        _appUpdateState.value = AppUpdateUiState.Idle
        showToast("GitHub repo saved: $normalized")
        if (checkAfterSave) {
            checkForAppUpdates(repoOverride = normalized, onUpdateAvailable = onUpdateAvailable)
        }
    }

    fun checkForAppUpdatesSilently() {
        viewModelScope.launch {
            val savedRepo = runCatching { prefsRepo.githubRepoFlow.first() }.getOrDefault("")
            val targetRepo = savedRepo.ifBlank { SupportConstants.GITHUB_REPO }
            if (targetRepo.isBlank()) return@launch
            runCatching {
                UpdateCheckerService.checkForUpdate(
                    repoInput = targetRepo,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    currentVersionCode = BuildConfig.VERSION_CODE
                )
            }.onSuccess { result ->
                when (result) {
                    is UpdateCheckResult.Available -> {
                        _appUpdateState.value = AppUpdateUiState.Available(
                            latestVersion = result.latestVersion,
                            releaseUrl = result.releaseUrl,
                            apkDownloadUrl = result.apkDownloadUrl,
                            apkFileName = result.apkFileName,
                            apkSizeBytes = result.apkSizeBytes,
                            releaseNotes = result.releaseNotes
                        )
                    }
                    is UpdateCheckResult.NotAvailable -> {
                        _appUpdateState.value = AppUpdateUiState.NotAvailable(result.message)
                    }
                    is UpdateCheckResult.Error -> Unit
                }
            }
        }
    }

    fun markSettingsUpdateDotSeen() {
        val state = _appUpdateState.value
        if (state is AppUpdateUiState.Available && state.latestVersion.isNotBlank()) {
            viewModelScope.launch {
                prefsRepo.setLastSeenUpdateVersion(state.latestVersion)
            }
        }
    }

    fun checkForAppUpdates(
        repoOverride: String? = null,
        onUpdateAvailable: (AppUpdateUiState.Available) -> Unit = {}
    ) {
        val targetRepo = (repoOverride ?: githubRepo.value).ifBlank { SupportConstants.GITHUB_REPO }
        if (targetRepo.isBlank()) {
            _appUpdateState.value = AppUpdateUiState.NotAvailable("Not available — no GitHub release link configured")
            showToast("Update not available")
            return
        }
        viewModelScope.launch {
            _appUpdateState.value = AppUpdateUiState.Checking
            runCatching {
                UpdateCheckerService.checkForUpdate(
                    repoInput = targetRepo,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    currentVersionCode = BuildConfig.VERSION_CODE
                )
            }.onSuccess { result ->
                when (result) {
                    is UpdateCheckResult.Available -> {
                        val available = AppUpdateUiState.Available(
                            latestVersion = result.latestVersion,
                            releaseUrl = result.releaseUrl,
                            apkDownloadUrl = result.apkDownloadUrl,
                            apkFileName = result.apkFileName,
                            apkSizeBytes = result.apkSizeBytes,
                            releaseNotes = result.releaseNotes
                        )
                        _appUpdateState.value = available
                        prefsRepo.setLastSeenUpdateVersion(result.latestVersion)
                        showToast("Update ${result.latestVersion} available!")
                        onUpdateAvailable(available)
                    }
                    is UpdateCheckResult.NotAvailable -> {
                        _appUpdateState.value = AppUpdateUiState.NotAvailable(result.message)
                        showToast("Update not available")
                    }
                    is UpdateCheckResult.Error -> {
                        _appUpdateState.value = AppUpdateUiState.Error(result.message)
                        showToast(result.message)
                    }
                }
            }.onFailure {
                val msg = "Unable to check for updates. Check your internet connection."
                _appUpdateState.value = AppUpdateUiState.Error(msg)
                showToast(msg)
            }
        }
    }

    fun downloadAndPrepareAppUpdate(
        available: AppUpdateUiState.Available,
        onFallbackOpenReleaseUrl: (String) -> Unit,
        onReadyToInstall: (apkFile: File, compatibilityWarning: String?) -> Unit
    ) {
        val apkUrl = available.apkDownloadUrl
        if (apkUrl.isNullOrBlank()) {
            showToast("Opening GitHub Release page to download APK...")
            onFallbackOpenReleaseUrl(available.releaseUrl)
            return
        }

        viewModelScope.launch {
            val safeName = (available.apkFileName ?: "Paperly-${available.latestVersion}.apk")
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
            val destFile = File(getApplication<Application>().cacheDir, "updates/$safeName")

            _appUpdateState.value = AppUpdateUiState.Downloading(
                latestVersion = available.latestVersion,
                progressFraction = 0f,
                downloadedBytes = 0L,
                totalBytes = available.apkSizeBytes ?: -1L
            )

            runCatching {
                UpdateCheckerService.downloadApkToFile(
                    apkUrl = apkUrl,
                    destFile = destFile,
                    expectedSizeBytes = available.apkSizeBytes
                ) { downloaded, total ->
                    val fraction = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
                    _appUpdateState.value = AppUpdateUiState.Downloading(
                        latestVersion = available.latestVersion,
                        progressFraction = fraction,
                        downloadedBytes = downloaded,
                        totalBytes = total
                    )
                }
            }.onSuccess { apkFile ->
                val warning = when (val compat = UpdateCheckerService.inspectApkCompatibility(getApplication(), apkFile)) {
                    is ApkCompatibilityResult.CompatibleUpgrade -> null
                    is ApkCompatibilityResult.AlreadyCurrentOrOlder ->
                        "This release (v${compat.versionName}, build ${compat.versionCode}) is not newer than your installed version."
                    is ApkCompatibilityResult.SignatureMismatch -> compat.message
                    is ApkCompatibilityResult.PackageMismatch ->
                        "Package ID mismatch (${compat.archivePackageName}). Cannot update Paperly in-place."
                    is ApkCompatibilityResult.InvalidApk -> compat.message
                }
                _appUpdateState.value = AppUpdateUiState.ReadyToInstall(
                    latestVersion = available.latestVersion,
                    releaseUrl = available.releaseUrl,
                    apkFile = apkFile,
                    compatibilityWarning = warning
                )
                onReadyToInstall(apkFile, warning)
            }.onFailure { err ->
                _appUpdateState.value = available
                showToast(err.message ?: "Failed to download update APK.")
            }
        }
    }
}
