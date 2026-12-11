package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.model.DocumentPageCountState
import com.example.model.HomeDocViewMode
import com.example.model.HomeSortField
import com.example.model.ImageEditConfig
import com.example.model.OcrLanguage
import com.example.model.OperationProgress
import com.example.model.PdfPageSize
import com.example.model.RecentFileItem
import com.example.model.RichBlock
import com.example.model.RichBlockType
import com.example.model.ThemeMode
import com.example.service.ApkCompatibilityResult
import com.example.service.AppUpdaterInstaller
import com.example.service.CachedRemoteUpdate
import com.example.service.CorruptedDownloadException
import com.example.service.DeviceDocumentScanner
import com.example.service.DocumentFilterEngine
import com.example.service.DocumentPageCountService
import com.example.service.DocxService
import com.example.service.FileActionsService
import com.example.service.FileHelperService
import com.example.service.FileNamingEngine
import com.example.service.ImageService
import com.example.service.IncomingIntentParser
import com.example.service.InstallStatusEvent
import com.example.service.InsufficientStorageException
import com.example.service.MediaStoreSaveHelper
import com.example.service.OcrService
import com.example.service.ParsedExternalIntent
import com.example.service.PdfService
import com.example.service.PendingUpdateDownload
import com.example.service.PptTemplateCatalog
import com.example.service.PptTemplateDeckFactory
import com.example.service.PptTemplateSpec
import com.example.service.PptxService
import com.example.service.CustomPptTemplateRecord
import com.example.service.UserPptTemplateStore
import com.example.service.ReleaseChangelogCatalog
import com.example.service.ReleaseChangelogEntry
import com.example.service.ReservedPaperlyName
import com.example.service.SpreadsheetService
import com.example.service.TextCodeService
import com.example.service.HomeBubbleVisitState
import com.example.service.UpdateCheckCadence
import com.example.service.UpdateCheckResult
import com.example.service.UpdateCheckerService
import com.example.service.UpdateErrorKind
import com.example.service.UpdateState
import com.example.service.UpdateStateReducer
import com.example.ui.components.MessageType
import com.example.ui.navigation.DocxWorkspaceRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.ImageWorkspaceRoute
import com.example.ui.navigation.PdfWorkspaceRoute
import com.example.ui.navigation.PptxWorkspaceRoute
import com.example.ui.navigation.SpreadsheetWorkspaceRoute
import com.example.ui.navigation.TextCodeWorkspaceRoute
import com.example.ui.navigation.ToolsHubRoute
import com.example.util.SupportConstants
import com.example.widget.PaperlyQuickWidgetProvider
import com.example.widget.PaperlyWidgetActions
import com.example.widget.ParsedWidgetIntent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

sealed interface MainNavEvent {
    data class OpenWorkspace(val docType: DocType) : MainNavEvent
    data class OpenTools(val tool: String) : MainNavEvent
    data object OpenPageComposer : MainNavEvent
    data object OpenHome : MainNavEvent
    data object OpenScanner : MainNavEvent
    data class OpenPptTemplates(val openGalleryImmediately: Boolean = false) : MainNavEvent
    data object LaunchSingleFilePicker : MainNavEvent
}

data class PendingExport(
    val file: File,
    val suggestedName: String,
    val mimeType: String,
    val usedNumber: Int = 0,
    val onSaved: ((displayName: String, uriString: String?) -> Unit)? = null
)

data class SecurityToolTarget(
    val displayName: String,
    val filePath: String? = null,
    val uriString: String? = null,
    val isActiveSession: Boolean = false
)

data class RenameTargetInfo(
    val currentName: String,
    val filePath: String? = null,
    val uriString: String? = null,
    val recentSizeBytes: Long = 0L,
    val isActiveSession: Boolean = false
)

data class PaperlyToastEvent(
    val message: String,
    val type: MessageType = MessageType.INFO,
    val actionLabel: String? = null,
    val renameTarget: RenameTargetInfo? = null,
    val undoDeleteBatchId: String? = null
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
        val releaseNotes: String = "",
        val versionCode: Int? = null,
        val sha256: String? = null,
        val minAndroid: Int = 24,
        val releaseDate: String = "",
        val mandatory: Boolean = false
    ) : AppUpdateUiState
    data class Downloading(
        val latestVersion: String,
        val releaseUrl: String = "",
        val apkDownloadUrl: String = "",
        val apkFileName: String = "",
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long = 0L,
        val isPaused: Boolean = false,
        val isResumable: Boolean = true,
        val releaseNotes: String = "",
        val versionCode: Int? = null,
        val sha256: String? = null,
        val releaseDate: String = "",
        val mandatory: Boolean = false
    ) : AppUpdateUiState {
        val progressFraction: Float?
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }
    data class ReadyToInstall(
        val latestVersion: String,
        val releaseUrl: String,
        val apkFile: File,
        val compatibilityWarning: String? = null,
        val isSignatureMismatch: Boolean = false,
        val releaseNotes: String = "",
        val verifiedSha256: Boolean = false,
        val versionCode: Int? = null
    ) : AppUpdateUiState
    data class Installing(
        val latestVersion: String,
        val apkFile: File,
        val versionCode: Int? = null
    ) : AppUpdateUiState
    data class InstalledDone(
        val latestVersion: String,
        val versionCode: Int? = null
    ) : AppUpdateUiState
    data class NotAvailable(val message: String) : AppUpdateUiState
    data class Error(
        val message: String,
        val kind: UpdateErrorKind = UpdateErrorKind.NETWORK_OR_UNKNOWN,
        val howToFix: String? = null
    ) : AppUpdateUiState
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

    val fileSaveCounter: StateFlow<Int> = prefsRepo.fileSaveCounterFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val _showWhatsNewBadge = MutableStateFlow(false)
    val showWhatsNewBadge: StateFlow<Boolean> = _showWhatsNewBadge.asStateFlow()

    private val _pendingWifiPrompt = MutableStateFlow<AppUpdateUiState.Available?>(null)
    val pendingWifiPrompt: StateFlow<AppUpdateUiState.Available?> = _pendingWifiPrompt.asStateFlow()

    private val _pendingResumeWifiPrompt = MutableStateFlow<Boolean>(false)
    val pendingResumeWifiPrompt: StateFlow<Boolean> = _pendingResumeWifiPrompt.asStateFlow()

    private val _signatureMismatchPrompt = MutableStateFlow<Pair<File, String>?>(null)
    val signatureMismatchPrompt: StateFlow<Pair<File, String>?> = _signatureMismatchPrompt.asStateFlow()

    private val _appUpdateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val appUpdateState: StateFlow<AppUpdateUiState> = _appUpdateState.asStateFlow()

    private val _isRefreshingChangelogs = MutableStateFlow(false)
    val isRefreshingChangelogs: StateFlow<Boolean> = _isRefreshingChangelogs.asStateFlow()

    val releaseChangelogs: StateFlow<List<ReleaseChangelogEntry>> = combine(
        prefsRepo.cachedReleaseChangelogsFlow,
        _appUpdateState
    ) { cached, updateState ->
        val installedVer = AppUpdaterInstaller.getInstalledVersion(getApplication()).versionName
        val availableEntry = (updateState as? AppUpdateUiState.Available)?.let { avail ->
            val bullets = ReleaseChangelogCatalog.parseReleaseNotesToBullets(avail.releaseNotes)
            if (bullets.isEmpty()) null else ReleaseChangelogEntry(
                versionName = ReleaseChangelogCatalog.normalizeVersion(avail.latestVersion),
                title = "Paperly v${ReleaseChangelogCatalog.normalizeVersion(avail.latestVersion)}",
                releaseDate = avail.releaseDate,
                releaseUrl = avail.releaseUrl,
                highlights = bullets,
                isAvailableUpdate = true
            )
        }
        ReleaseChangelogCatalog.mergeWithBuiltIn(
            remoteEntries = cached,
            installedVersionName = installedVer,
            availableUpdate = availableEntry
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ReleaseChangelogCatalog.builtInEntries(
            AppUpdaterInstaller.getInstalledVersion(getApplication()).versionName
        )
    )

    private val _installedVersionCode = MutableStateFlow(
        AppUpdaterInstaller.getInstalledVersion(application).versionCode
    )

    val updateState: StateFlow<UpdateState> = combine(
        prefsRepo.cachedAvailableUpdateFlow,
        settings,
        _installedVersionCode
    ) { cached, currentSettings, installedCode ->
        UpdateStateReducer.computeState(
            cachedUpdate = cached,
            installedVersionCode = installedCode,
            bubbleEnabled = currentSettings.showUpdateBubbleOnHome
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        UpdateState(
            installedVersionCode = _installedVersionCode.value,
            bubbleEnabled = true
        )
    )

    val showSettingsUpdateDot: StateFlow<Boolean> = updateState
        .map { it.showNotificationDot }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private var updateDownloadJob: Job? = null
    private var pendingPermissionInstallApk: File? = null
    private var lastUpdateCheckAttempt: AppUpdateUiState.Available? = null

    @Volatile
    private var isStartupMigrationCompleted: Boolean = false

    @Volatile
    private var isSilentUpdateCheckRunning: Boolean = false

    private val _activeSession = MutableStateFlow<ActiveDocumentSession?>(null)
    val activeSession: StateFlow<ActiveDocumentSession?> = _activeSession.asStateFlow()

    private val _openedExternally = MutableStateFlow(false)
    val openedExternally: StateFlow<Boolean> = _openedExternally.asStateFlow()

    private val _isResolvingColdIntent = MutableStateFlow(false)
    val isResolvingColdIntent: StateFlow<Boolean> = _isResolvingColdIntent.asStateFlow()

    private val _coldStartRoute = MutableStateFlow<Any?>(null)
    val coldStartRoute: StateFlow<Any?> = _coldStartRoute.asStateFlow()

    private val sessionHistory = ArrayDeque<ActiveDocumentSession>()
    private var handledColdCreateIntentSignature: String? = null
    private var handledColdWidgetIntentSignature: String? = null

    private val _progress = MutableStateFlow<OperationProgress?>(null)
    val progress: StateFlow<OperationProgress?> = _progress.asStateFlow()

    private val _toastMessage = Channel<String>(Channel.BUFFERED)
    val toastMessage = _toastMessage.receiveAsFlow()

    private val _toastEvents = Channel<PaperlyToastEvent>(Channel.BUFFERED)
    val toastEvents = _toastEvents.receiveAsFlow()

    private val _navEvents = Channel<MainNavEvent>(Channel.BUFFERED)
    val navEvents = _navEvents.receiveAsFlow()

    private val _pendingSaveSheet = MutableStateFlow<PendingExport?>(null)
    val pendingSaveSheet: StateFlow<PendingExport?> = _pendingSaveSheet.asStateFlow()

    private val _safSaveTrigger = MutableStateFlow<PendingExport?>(null)
    val safSaveTrigger: StateFlow<PendingExport?> = _safSaveTrigger.asStateFlow()
    val pendingExport: StateFlow<PendingExport?> = _safSaveTrigger.asStateFlow()

    // Merge PDFs state
    private val _mergeList = MutableStateFlow<List<Pair<String, File>>>(emptyList())
    val mergeList: StateFlow<List<Pair<String, File>>> = _mergeList.asStateFlow()

    // Images to PDF state
    private val _imagesForPdf = MutableStateFlow<List<Pair<String, File>>>(emptyList())
    val imagesForPdf: StateFlow<List<Pair<String, File>>> = _imagesForPdf.asStateFlow()

    @Volatile
    private var imagesFromScan: Boolean = false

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

    private val _docPageCounts = MutableStateFlow<Map<String, DocumentPageCountState>>(emptyMap())
    val docPageCounts: StateFlow<Map<String, DocumentPageCountState>> = _docPageCounts.asStateFlow()

    private val _isScanningDocs = MutableStateFlow(false)
    val isScanningDocs: StateFlow<Boolean> = _isScanningDocs.asStateFlow()

    private val _docFilterCategory = MutableStateFlow(DocumentFilterCategory.ALL)
    val docFilterCategory: StateFlow<DocumentFilterCategory> = _docFilterCategory.asStateFlow()

    private val _docSearchQuery = MutableStateFlow("")
    val docSearchQuery: StateFlow<String> = _docSearchQuery.asStateFlow()

    private val _pendingPdfInitialTab = MutableStateFlow<String?>(null)
    val pendingPdfInitialTab: StateFlow<String?> = _pendingPdfInitialTab.asStateFlow()

    private val _pendingPptxInitialEditMode = MutableStateFlow(false)
    val pendingPptxInitialEditMode: StateFlow<Boolean> = _pendingPptxInitialEditMode.asStateFlow()

    private val _pendingComposerImages = MutableStateFlow<List<Pair<String, File>>>(emptyList())
    val pendingComposerImages: StateFlow<List<Pair<String, File>>> = _pendingComposerImages.asStateFlow()

    private val _isViewingProtectedPdf = MutableStateFlow(false)
    val isViewingProtectedPdf: StateFlow<Boolean> = _isViewingProtectedPdf.asStateFlow()

    private val _pendingSecurityToolTarget = MutableStateFlow<SecurityToolTarget?>(null)
    val pendingSecurityToolTarget: StateFlow<SecurityToolTarget?> = _pendingSecurityToolTarget.asStateFlow()

    private val _userPptTemplates = MutableStateFlow(
        UserPptTemplateStore.loadCustomTemplates(application.filesDir)
    )
    val userPptTemplates: StateFlow<List<PptTemplateSpec>> = _userPptTemplates.asStateFlow()

    private var activeJob: Job? = null
    private var pageCountJob: Job? = null

    private data class TrashedDocEntry(
        val doc: DeviceDocumentItem,
        val backupFile: File?,
        val wasFavorite: Boolean
    )

    private var trashBatch: Pair<String, List<TrashedDocEntry>>? = null
    private var trashPurgeJob: Job? = null

    @Volatile
    private var highestCommittedCounterInSession: Int = 0

    @Volatile
    var splashCompletedThisProcess: Boolean = false
        private set

    fun markLaunchSplashCompleted() {
        splashCompletedThisProcess = true
    }

    @Volatile
    private var hasCompletedInitialScan: Boolean = false

    @Volatile
    private var hasRestoredInitialFilter: Boolean = false

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                fileHelper.cleanupDecryptedTempFiles(maxAgeMs = 0L)
                fileHelper.cleanupWorkspaceCache(FileHelperService.DEFAULT_WORKSPACE_CACHE_MAX_AGE_MS)
            }
        }
        if (_storagePermissionGranted.value) {
            refreshStorageAndScan()
        }
        viewModelScope.launch {
            val installed = AppUpdaterInstaller.getInstalledVersion(getApplication())
            _installedVersionCode.value = installed.versionCode
            val installedVersionLabel = installed.versionName.trim().removePrefix("v").removePrefix("V")
            val migration = runCatching {
                prefsRepo.runStartupMigrations(installed.versionCode)
            }.getOrNull()
            val currentSettings = runCatching { prefsRepo.settingsFlow.first() }.getOrDefault(AppSettings())
            val versionChanged = migration != null &&
                migration.previousInstalledVersionCode != 0 &&
                migration.previousInstalledVersionCode != installed.versionCode

            if (versionChanged) {
                prefsRepo.clearUpdateCacheAndPending()
                withContext(Dispatchers.IO) {
                    UpdateCheckerService.cleanupOldUpdates(
                        context = getApplication(),
                        keepFilePath = null,
                        maxAgeDays = 0L
                    )
                }
                _appUpdateState.value = AppUpdateUiState.NotAvailable(
                    "You have the latest version (v$installedVersionLabel)"
                )
                showToast("Updated to v$installedVersionLabel")
                if (migration?.upgradedFromOlderVersion == true) {
                    _showWhatsNewBadge.value = true
                }
            } else {
                if (migration != null &&
                    migration.hasExistingData &&
                    currentSettings.lastSeenChangelogVersionCode in 1 until installed.versionCode
                ) {
                    _showWhatsNewBadge.value = true
                }
                val cachedUpdate = runCatching { prefsRepo.getCachedAvailableUpdate() }.getOrNull()
                if (cachedUpdate != null) {
                    if (UpdateCheckerService.isRemoteVersionHigher(cachedUpdate.remoteVersionCode, installed.versionCode) &&
                        android.os.Build.VERSION.SDK_INT >= cachedUpdate.minAndroid &&
                        cachedUpdate.remoteVersionName.isNotBlank() &&
                        !cachedUpdate.apkDownloadUrl.isNullOrBlank()
                    ) {
                        val avail = cachedUpdate.toUiAvailable()
                        lastUpdateCheckAttempt = avail
                        if (_appUpdateState.value is AppUpdateUiState.Idle || _appUpdateState.value is AppUpdateUiState.NotAvailable) {
                            _appUpdateState.value = avail
                        }
                    } else {
                        prefsRepo.clearUpdateCacheAndPending()
                    }
                }
                val pendingDl = runCatching { prefsRepo.getPendingUpdateDownload() }.getOrNull()
                withContext(Dispatchers.IO) {
                    UpdateCheckerService.cleanupOldUpdates(
                        context = getApplication(),
                        keepFilePath = pendingDl?.destPath,
                        maxAgeDays = 7L
                    )
                }
                restorePendingDownloadIfPresent(pendingDl, installed)
            }

            isStartupMigrationCompleted = true
            if (UpdateCheckCadence.shouldRunSilentForegroundCheck(
                    autoCheckEnabled = currentSettings.autoCheckUpdatesOnLaunch,
                    lastCheckedAtMs = currentSettings.lastUpdateCheckMs,
                    nowMs = System.currentTimeMillis(),
                    isOnline = UpdateCheckerService.isOnline(getApplication()),
                    checkInFlight = isSilentUpdateCheckRunning
                )
            ) {
                checkForAppUpdatesSilently()
            }
        }
        viewModelScope.launch {
            AppUpdaterInstaller.installEvents.collect { event ->
                when (event) {
                    is InstallStatusEvent.UserConfirmationNeeded -> Unit // Handled by Activity
                    InstallStatusEvent.Success -> {
                        val installed = AppUpdaterInstaller.getInstalledVersion(getApplication())
                        _installedVersionCode.value = installed.versionCode
                        val st = _appUpdateState.value
                        val ver = when (st) {
                            is AppUpdateUiState.Installing -> st.latestVersion
                            is AppUpdateUiState.ReadyToInstall -> st.latestVersion
                            else -> installed.versionName.trim().removePrefix("v").removePrefix("V")
                        }
                        val vCode = when (st) {
                            is AppUpdateUiState.Installing -> st.versionCode
                            is AppUpdateUiState.ReadyToInstall -> st.versionCode
                            else -> installed.versionCode
                        }
                        lastUpdateCheckAttempt = null
                        prefsRepo.clearUpdateCacheAndPending()
                        withContext(Dispatchers.IO) {
                            UpdateCheckerService.cleanupOldUpdates(
                                context = getApplication(),
                                keepFilePath = null,
                                maxAgeDays = 0L
                            )
                        }
                        _appUpdateState.value = AppUpdateUiState.InstalledDone(
                            latestVersion = ver,
                            versionCode = vCode
                        )
                        _showWhatsNewBadge.value = true
                        showToast("Updated to v${ver.removePrefix("v")}")
                    }
                    is InstallStatusEvent.Failure -> {
                        val apkFile = (_appUpdateState.value as? AppUpdateUiState.Installing)?.apkFile
                            ?: (_appUpdateState.value as? AppUpdateUiState.ReadyToInstall)?.apkFile
                        val verCode = (_appUpdateState.value as? AppUpdateUiState.Installing)?.versionCode
                            ?: (_appUpdateState.value as? AppUpdateUiState.ReadyToInstall)?.versionCode
                        val verName = (_appUpdateState.value as? AppUpdateUiState.Installing)?.latestVersion
                            ?: (_appUpdateState.value as? AppUpdateUiState.ReadyToInstall)?.latestVersion
                            ?: AppUpdaterInstaller.getInstalledVersion(getApplication()).versionName
                        if (event.kind == UpdateErrorKind.SIGNATURE_MISMATCH && apkFile != null) {
                            _signatureMismatchPrompt.value = apkFile to event.message
                            _appUpdateState.value = AppUpdateUiState.ReadyToInstall(
                                latestVersion = verName,
                                releaseUrl = "",
                                apkFile = apkFile,
                                compatibilityWarning = event.message,
                                isSignatureMismatch = true,
                                verifiedSha256 = true,
                                versionCode = verCode
                            )
                        } else {
                            _appUpdateState.value = AppUpdateUiState.Error(
                                message = event.message,
                                kind = event.kind,
                                howToFix = event.howToFix
                            )
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            prefsRepo.pruneExpiredRecentFiles()
        }
        viewModelScope.launch {
            recentFiles.collect { items ->
                scheduleRecentPageCountResolution(items)
                PaperlyQuickWidgetProvider.requestWidgetUpdate(getApplication())
            }
        }
        viewModelScope.launch {
            recentFiles.collectLatest { items ->
                if (items.isEmpty()) return@collectLatest
                val oldestOpenedMs = items.minOf { it.lastOpenedMs }
                val waitMs = (oldestOpenedMs + PreferencesRepository.RECENT_FILES_RETENTION_MS - System.currentTimeMillis())
                    .coerceAtLeast(1_000L)
                delay(waitMs)
                prefsRepo.pruneExpiredRecentFiles()
            }
        }
        viewModelScope.launch {
            settings
                .map { it.hideProtectedPdfsInRecentsAndScreenshots }
                .distinctUntilChanged()
                .collect {
                    PaperlyQuickWidgetProvider.requestWidgetUpdate(getApplication())
                }
        }
        viewModelScope.launch {
            combine(_deviceDocuments, favoriteDocIds) { docs, favs ->
                docs to favs
            }.collect { (docs, favs) ->
                if (!hasCompletedInitialScan) return@collect
                val current = _docFilterCategory.value
                if (current != DocumentFilterCategory.ALL) {
                    val safe = DocumentFilterEngine.resolveSafeSelectedCategory(docs, favs, current)
                    if (safe != current) {
                        _docFilterCategory.value = safe
                        prefsRepo.updateSettings { it.copy(lastHomeFilterCategory = safe) }
                    }
                }
            }
        }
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
                val favs = runCatching { prefsRepo.favoriteDocIdsFlow.first() }.getOrDefault(favoriteDocIds.value)
                if (!hasRestoredInitialFilter) {
                    hasRestoredInitialFilter = true
                    val savedCategory = runCatching {
                        prefsRepo.settingsFlow.first().lastHomeFilterCategory
                    }.getOrDefault(settings.value.lastHomeFilterCategory)
                    val safe = DocumentFilterEngine.resolveSafeSelectedCategory(docs, favs, savedCategory)
                    _docFilterCategory.value = safe
                    if (safe != savedCategory) {
                        prefsRepo.updateSettings { it.copy(lastHomeFilterCategory = safe) }
                    }
                } else {
                    val current = _docFilterCategory.value
                    val safe = DocumentFilterEngine.resolveSafeSelectedCategory(docs, favs, current)
                    if (safe != current) {
                        _docFilterCategory.value = safe
                        prefsRepo.updateSettings { it.copy(lastHomeFilterCategory = safe) }
                    }
                }
                hasCompletedInitialScan = true
                scheduleDevicePageCountResolution(docs)
            }.onFailure {
                showToast("Could not scan device documents.", MessageType.ERROR)
            }
            _isScanningDocs.value = false
        }
    }

    private fun scheduleDevicePageCountResolution(docs: List<DeviceDocumentItem>) {
        pageCountJob?.cancel()
        pageCountJob = viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            for (doc in docs.take(120)) {
                if (_docPageCounts.value.containsKey(doc.id)) continue
                val resolved = DocumentPageCountService.resolvePageCount(
                    context = app,
                    docType = doc.docType,
                    filePath = doc.path,
                    uriString = null
                )
                if (resolved.pageCount != null || resolved.isLocked) {
                    _docPageCounts.value = _docPageCounts.value + (doc.id to resolved)
                }
            }
        }
    }

    private fun scheduleRecentPageCountResolution(items: List<RecentFileItem>) {
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            for (item in items) {
                val key = recentPageCountKey(item)
                if (_docPageCounts.value.containsKey(key)) continue
                val parsedUri = runCatching { Uri.parse(item.uriString) }.getOrNull()
                val filePath = if (parsedUri?.scheme == "file") parsedUri.path else null
                val resolved = DocumentPageCountService.resolvePageCount(
                    context = app,
                    docType = item.docType,
                    filePath = filePath,
                    uriString = item.uriString.ifBlank { null }
                )
                if (resolved.pageCount != null || resolved.isLocked) {
                    _docPageCounts.value = _docPageCounts.value + (key to resolved)
                }
            }
        }
    }

    companion object {
        fun recentPageCountKey(item: RecentFileItem): String = "recent:${item.name}:${item.sizeBytes}"
    }

    fun setDocFilterCategory(category: DocumentFilterCategory) {
        _docFilterCategory.value = category
        viewModelScope.launch {
            prefsRepo.updateSettings { it.copy(lastHomeFilterCategory = category) }
        }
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
                    displayNames = docs.map { it.name },
                    title = if (docs.size == 1) "Share ${docs.first().name}" else "Share ${docs.size} documents",
                    onFallbackSaveCopy = if (docs.size == 1) {
                        {
                            val single = docs.first()
                            val mime = FileHelperService.mimeForExtension(single.name.substringAfterLast('.', ""))
                            showToast("No share app available — save a copy instead")
                            requestSaveCopyKeepingName(File(single.path), single.name, mime)
                        }
                    } else null
                )
            }.onFailure {
                showToast(it.message ?: "Unable to share selected document(s).", MessageType.ERROR)
            }
        }
    }

    fun shareRecentFile(item: RecentFileItem) {
        val parsed = runCatching { Uri.parse(item.uriString) }.getOrNull()
        if (parsed == null || item.uriString.isBlank()) {
            showToast("Re-open ${item.name} once to grant file access before sharing.", MessageType.ERROR)
            return
        }
        viewModelScope.launch {
            runCatching {
                val localSource = if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
                    File(parsed.path!!).also { f ->
                        if (!f.exists() || !f.canRead()) {
                            throw IllegalStateException("${item.name} is no longer readable on storage.")
                        }
                    }
                } else {
                    fileHelper.copyUriToTempFile(parsed, item.name)
                }
                val mime = FileHelperService.mimeForExtension(item.name.substringAfterLast('.', ""))
                fileHelper.shareFile(
                    file = localSource,
                    mimeType = mime,
                    displayName = item.name,
                    title = "Share ${item.name}",
                    onFallbackSaveCopy = {
                        showToast("No share app available — save a copy instead")
                        requestSaveCopyKeepingName(localSource, item.name, mime)
                    }
                )
            }.onFailure {
                showToast(it.message ?: "Unable to share ${item.name}.", MessageType.ERROR)
            }
        }
    }

    fun setDocumentsFavorite(docIds: Set<String>, starred: Boolean) {
        if (docIds.isEmpty()) return
        viewModelScope.launch {
            prefsRepo.setFavoriteDocs(docIds, starred)
        }
    }

    fun deleteDeviceDocumentsWithUndo(docs: List<DeviceDocumentItem>, onComplete: () -> Unit = {}) {
        if (docs.isEmpty()) return
        viewModelScope.launch {
            purgeActiveTrashBatch()

            val batchId = UUID.randomUUID().toString()
            val trashDir = File(getApplication<Application>().filesDir, "paperly_trash/$batchId").apply {
                mkdirs()
            }
            val currentFavs = favoriteDocIds.value
            val trashed = mutableListOf<TrashedDocEntry>()
            val deletedIds = mutableSetOf<String>()
            var failedCount = 0

            withContext(Dispatchers.IO) {
                docs.forEachIndexed { idx, doc ->
                    val src = File(doc.path)
                    val backup: File? = if (src.exists() && src.isFile && src.length() <= 25L * 1024L * 1024L) {
                        val b = File(trashDir, "${idx}_${doc.name}")
                        runCatching { src.copyTo(b, overwrite = true); b }.getOrNull()
                    } else null

                    val ok = runCatching { fileHelper.deleteDeviceFile(src) }.getOrDefault(false)
                    if (ok) {
                        deletedIds.add(doc.id)
                        trashed.add(TrashedDocEntry(doc, backup, doc.id in currentFavs))
                    } else {
                        runCatching { backup?.delete() }
                        failedCount++
                    }
                }
            }

            if (deletedIds.isNotEmpty()) {
                _deviceDocuments.value = _deviceDocuments.value.filterNot { it.id in deletedIds }
                prefsRepo.removeFavoriteDocs(deletedIds)
                trashBatch = batchId to trashed
                trashPurgeJob = viewModelScope.launch {
                    delay(5500L)
                    if (trashBatch?.first == batchId) {
                        purgeActiveTrashBatch()
                    }
                }
            } else {
                runCatching { trashDir.deleteRecursively() }
            }

            onComplete()
            when {
                failedCount == 0 && trashed.any { it.backupFile != null } -> {
                    val msg = if (deletedIds.size == 1) "Deleted ${docs.first().name}" else "Deleted ${deletedIds.size} files"
                    _toastEvents.trySend(
                        PaperlyToastEvent(
                            message = msg,
                            type = MessageType.ACTION,
                            actionLabel = "Undo",
                            undoDeleteBatchId = batchId
                        )
                    )
                }
                failedCount == 0 -> showToast(
                    if (deletedIds.size == 1) "Deleted 1 document"
                    else "Deleted ${deletedIds.size} documents"
                )
                deletedIds.isNotEmpty() -> showToast(
                    "Deleted ${deletedIds.size}, failed to delete $failedCount file(s)",
                    MessageType.ERROR
                )
                else -> showToast("Could not delete selected file(s). Check storage permissions.", MessageType.ERROR)
            }
        }
    }

    fun undoDeleteBatch(batchId: String) {
        val current = trashBatch ?: return
        if (current.first != batchId) return
        trashPurgeJob?.cancel()
        trashPurgeJob = null
        trashBatch = null

        viewModelScope.launch {
            val restored = mutableListOf<DeviceDocumentItem>()
            val favIdsToRestore = mutableSetOf<String>()
            val scanPaths = mutableListOf<String>()

            withContext(Dispatchers.IO) {
                current.second.forEach { entry ->
                    val backup = entry.backupFile
                    val target = File(entry.doc.path)
                    if (backup != null && backup.exists()) {
                        runCatching {
                            target.parentFile?.mkdirs()
                            backup.copyTo(target, overwrite = true)
                            restored.add(entry.doc)
                            scanPaths.add(target.absolutePath)
                            if (entry.wasFavorite) favIdsToRestore.add(entry.doc.id)
                        }
                    }
                }
                runCatching {
                    File(getApplication<Application>().filesDir, "paperly_trash/$batchId").deleteRecursively()
                }
            }

            if (scanPaths.isNotEmpty()) {
                MediaScannerConnection.scanFile(
                    getApplication(),
                    scanPaths.toTypedArray(),
                    null,
                    null
                )
            }
            if (restored.isNotEmpty()) {
                val existingIds = _deviceDocuments.value.map { it.id }.toSet()
                val toAdd = restored.filterNot { it.id in existingIds }
                _deviceDocuments.value = (toAdd + _deviceDocuments.value)
                if (favIdsToRestore.isNotEmpty()) {
                    prefsRepo.setFavoriteDocs(favIdsToRestore, starred = true)
                }
                showToast(if (restored.size == 1) "Restored ${restored.first().name}" else "Restored ${restored.size} files")
            } else {
                showToast("Could not restore deleted file(s).", MessageType.ERROR)
            }
        }
    }

    private fun purgeActiveTrashBatch() {
        trashPurgeJob?.cancel()
        trashPurgeJob = null
        val current = trashBatch ?: return
        trashBatch = null
        val dir = File(getApplication<Application>().filesDir, "paperly_trash/${current.first}")
        runCatching { dir.deleteRecursively() }
    }

    fun deleteDeviceDocuments(docs: List<DeviceDocumentItem>, onComplete: () -> Unit = {}) {
        deleteDeviceDocumentsWithUndo(docs, onComplete)
    }

    fun existingNamesForRename(target: RenameTargetInfo): Set<String> {
        val names = linkedSetOf<String>()
        val path = target.filePath
        if (!path.isNullOrBlank()) {
            val parent = File(path).parentFile
            if (parent != null && parent.exists() && parent.isDirectory) {
                parent.listFiles()?.forEach { f ->
                    if (f.isFile) names.add(f.name)
                }
            }
        }
        recentFiles.value.forEach { names.add(it.name) }
        deviceDocuments.value.forEach { d ->
            if (path.isNullOrBlank() || File(d.path).parent == File(path).parent) {
                names.add(d.name)
            }
        }
        return names
    }

    fun prepareFileForAction(
        filePath: String?,
        uriString: String?,
        displayName: String,
        onReady: (File) -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val local = filePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.canRead() }
                    if (local != null) return@withContext local
                    val uri = uriString?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                    if (uri != null) {
                        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                            val uf = File(uri.path!!)
                            if (uf.exists() && uf.canRead()) return@withContext uf
                        }
                        return@withContext fileHelper.copyUriToTempFile(uri, displayName)
                    }
                    error("File is no longer accessible on device storage.")
                }
            }.onSuccess { file ->
                onReady(file)
            }.onFailure { err ->
                showToast(err.message ?: "Unable to read $displayName.", MessageType.ERROR)
            }
        }
    }

    fun overwriteLocalOrUriFile(
        updatedFile: File,
        filePath: String?,
        uriString: String?,
        onDone: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val target = filePath?.takeIf { it.isNotBlank() }?.let { File(it) }
                    if (target != null && target.exists() && target.canWrite()) {
                        updatedFile.copyTo(target, overwrite = true)
                        return@runCatching true
                    }
                    val parsed = uriString?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                    if (parsed != null) {
                        if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
                            val tf = File(parsed.path!!)
                            if (tf.exists() && tf.canWrite()) {
                                updatedFile.copyTo(tf, overwrite = true)
                                return@runCatching true
                            }
                        } else if (parsed.scheme == "content") {
                            fileHelper.writeFileToUri(updatedFile, parsed)
                            return@runCatching true
                        }
                    }
                    false
                }.getOrDefault(false)
            }
            if (ok) {
                updateActiveSessionFile(updatedFile, markDirty = false)
                refreshStorageAndScan()
            }
            onDone(ok)
        }
    }

    fun addDocumentToPageComposer(file: File, displayName: String, docType: DocType) {
        runTask("Preparing Page Composer", "Loading $displayName...") { update ->
            val prepared = mutableListOf<Pair<String, File>>()
            if (docType == DocType.IMAGE) {
                val copy = fileHelper.copyLocalFileToTempFile(file, displayName)
                prepared.add(displayName to copy)
            } else if (docType == DocType.PDF) {
                val count = pdfService.getPageCount(file)
                val limit = minOf(count, 8)
                for (i in 0 until limit) {
                    update("Rendering page ${i + 1}/$limit...", (i + 1).toFloat() / limit.coerceAtLeast(1))
                    val bmp = pdfService.renderPageBitmap(file, i, targetWidthPx = 1440)
                    try {
                        val outImg = fileHelper.createTempFile("composer_pdf_p${i + 1}", "png")
                        FileOutputStream(outImg).use { fos ->
                            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, fos)
                        }
                        val base = displayName.substringBeforeLast('.')
                        prepared.add("${base}_p${i + 1}.png" to outImg)
                    } finally {
                        bmp.recycle()
                    }
                }
                if (count > limit) {
                    showToast("Added first $limit of $count pages to Page Composer")
                }
            }
            if (prepared.isEmpty()) {
                showToast("No pages or images could be added.")
            } else {
                _pendingComposerImages.value = _pendingComposerImages.value + prepared
                _navEvents.trySend(MainNavEvent.OpenPageComposer)
            }
        }
    }

    fun consumePendingComposerImages(): List<Pair<String, File>> {
        val current = _pendingComposerImages.value
        if (current.isNotEmpty()) {
            _pendingComposerImages.value = emptyList()
        }
        return current
    }

    fun openMergeWithDeviceDocs(docs: List<DeviceDocumentItem>) {
        val pdfs = docs.filter { it.docType == DocType.PDF }
        if (pdfs.size < 2) {
            showToast("Select at least 2 PDF files to merge.", MessageType.ERROR)
            return
        }
        viewModelScope.launch {
            val copied = withContext(Dispatchers.IO) {
                pdfs.mapNotNull { d ->
                    runCatching { d.name to fileHelper.copyLocalFileToTempFile(File(d.path), d.name) }.getOrNull()
                }
            }
            if (copied.size < 2) {
                showToast("Could not read selected PDF files.", MessageType.ERROR)
                return@launch
            }
            _mergeList.value = copied
            _navEvents.trySend(MainNavEvent.OpenTools("MERGE"))
        }
    }

    fun compressDeviceDocuments(docs: List<DeviceDocumentItem>) {
        val supported = docs.filter { it.docType == DocType.PDF || it.docType == DocType.IMAGE }
        if (supported.isEmpty()) {
            showToast("Compress works on PDF or image files.", MessageType.ERROR)
            return
        }
        if (supported.size == 1) {
            val single = supported.first()
            openDeviceDocument(single, initialPdfTab = if (single.docType == DocType.PDF) "COMPRESS" else null)
            return
        }
        val imagesOnly = supported.all { it.docType == DocType.IMAGE }
        if (imagesOnly) {
            viewModelScope.launch {
                _batchItems.value = supported.map { doc ->
                    BatchQueueItem(
                        name = doc.name,
                        sizeBytes = doc.sizeBytes,
                        uri = Uri.fromFile(File(doc.path))
                    )
                }
                _navEvents.trySend(MainNavEvent.OpenTools("BATCH"))
            }
        } else {
            val firstPdf = supported.first { it.docType == DocType.PDF }
            openDeviceDocument(firstPdf, initialPdfTab = "COMPRESS")
        }
    }

    fun routeForDocType(docType: DocType): Any = when (docType) {
        DocType.PDF -> PdfWorkspaceRoute
        DocType.DOCX -> DocxWorkspaceRoute
        DocType.XLSX, DocType.CSV -> SpreadsheetWorkspaceRoute
        DocType.PPTX -> PptxWorkspaceRoute
        DocType.TXT, DocType.MD, DocType.JSON, DocType.HTML -> TextCodeWorkspaceRoute
        DocType.IMAGE -> ImageWorkspaceRoute
        DocType.UNSUPPORTED -> HomeRoute
    }

    fun popOrClearSessionOnBack() {
        val closing = _activeSession.value
        val previous = sessionHistory.removeLastOrNull()
        _activeSession.value = previous
        _isViewingProtectedPdf.value = previous?.isProtectedPdf == true
        if (closing != null) {
            val stillUsed = (previous?.workingFile?.absolutePath == closing.workingFile.absolutePath) ||
                sessionHistory.any { it.workingFile.absolutePath == closing.workingFile.absolutePath }
            if (!stillUsed) {
                viewModelScope.launch(Dispatchers.IO) {
                    if (closing.isExternalTempCopy) {
                        fileHelper.cleanupExternalWorkspaceFile(closing.workingFile)
                    }
                    fileHelper.cleanupDecryptedTempFile(closing.workingFile)
                }
            }
        }
    }

    fun switchFromExternalToHome() {
        val closing = _activeSession.value
        val historyCopy = sessionHistory.toList()
        sessionHistory.clear()
        _openedExternally.value = false
        _coldStartRoute.value = null
        _isResolvingColdIntent.value = false
        _isViewingProtectedPdf.value = false
        _activeSession.value = null
        viewModelScope.launch(Dispatchers.IO) {
            if (closing != null) {
                if (closing.isExternalTempCopy) {
                    fileHelper.cleanupExternalWorkspaceFile(closing.workingFile)
                }
                fileHelper.cleanupDecryptedTempFile(closing.workingFile)
            }
            historyCopy.forEach {
                if (it.isExternalTempCopy) {
                    fileHelper.cleanupExternalWorkspaceFile(it.workingFile)
                }
                fileHelper.cleanupDecryptedTempFile(it.workingFile)
            }
        }
    }

    private fun pushOrReplaceSession(newSession: ActiveDocumentSession, pushPrevious: Boolean) {
        val current = _activeSession.value
        if (pushPrevious && current != null) {
            sessionHistory.addLast(current)
        } else if (!pushPrevious) {
            val oldHistory = sessionHistory.toList()
            sessionHistory.clear()
            viewModelScope.launch(Dispatchers.IO) {
                if (current != null && current.workingFile.absolutePath != newSession.workingFile.absolutePath) {
                    if (current.isExternalTempCopy) {
                        fileHelper.cleanupExternalWorkspaceFile(current.workingFile)
                    }
                    fileHelper.cleanupDecryptedTempFile(current.workingFile)
                }
                oldHistory.forEach {
                    if (it.workingFile.absolutePath != newSession.workingFile.absolutePath) {
                        if (it.isExternalTempCopy) {
                            fileHelper.cleanupExternalWorkspaceFile(it.workingFile)
                        }
                        fileHelper.cleanupDecryptedTempFile(it.workingFile)
                    }
                }
            }
        }
        _activeSession.value = newSession
    }

    fun openDeviceDocument(
        item: DeviceDocumentItem,
        initialPdfTab: String? = null,
        initialPptxEdit: Boolean = false,
        isColdExternalLaunch: Boolean = false,
        pushPreviousSession: Boolean = false
    ) {
        if (isColdExternalLaunch) {
            _isResolvingColdIntent.value = true
        }
        viewModelScope.launch {
            val progressJob = launch {
                delay(250L)
                _progress.value = OperationProgress("Opening document", item.name, null, false)
            }
            try {
                val src = File(item.path)
                val localFile = fileHelper.copyLocalFileToTempFile(src, item.name)
                val session = ActiveDocumentSession(
                    fileName = item.name,
                    workingFile = localFile,
                    docType = item.docType,
                    sizeBytes = item.sizeBytes,
                    sourceUri = Uri.fromFile(src),
                    isDirty = false,
                    isExternalTempCopy = false
                )
                if (item.docType == DocType.PDF && !initialPdfTab.isNullOrBlank()) {
                    _pendingPdfInitialTab.value = initialPdfTab
                }
                if (item.docType == DocType.PPTX) {
                    _pendingPptxInitialEditMode.value = initialPptxEdit
                }
                pushOrReplaceSession(session, pushPrevious = pushPreviousSession)
                prefsRepo.addRecentFile(
                    RecentFileItem(
                        name = item.name,
                        sizeBytes = item.sizeBytes,
                        docType = item.docType,
                        uriString = Uri.fromFile(src).toString()
                    )
                )
                if (isColdExternalLaunch) {
                    _openedExternally.value = true
                    _coldStartRoute.value = routeForDocType(item.docType)
                } else {
                    _navEvents.trySend(MainNavEvent.OpenWorkspace(item.docType))
                }
            } catch (e: Exception) {
                showToast(e.message ?: "Unable to open ${item.name}.", MessageType.ERROR)
                if (isColdExternalLaunch) {
                    _openedExternally.value = false
                    _coldStartRoute.value = HomeRoute
                }
            } finally {
                progressJob.cancel()
                _progress.value = null
                if (isColdExternalLaunch) {
                    _isResolvingColdIntent.value = false
                }
            }
        }
    }

    fun handleIncomingIntent(
        intent: Intent?,
        isWarmNewIntent: Boolean = false,
        isCurrentlyOnHome: Boolean = true
    ) {
        if (intent == null) {
            if (!isWarmNewIntent) _isResolvingColdIntent.value = false
            return
        }

        if (!isWarmNewIntent) {
            val extractedUris = IncomingIntentParser.extractUris(intent).map { it.toString() }
            val sig = IncomingIntentParser.computeColdIntentSignature(
                action = intent.action,
                uriStrings = extractedUris,
                pinnedPath = intent.getStringExtra(FileActionsService.EXTRA_PINNED_DOC_PATH),
                pinnedUri = intent.getStringExtra(FileActionsService.EXTRA_PINNED_DOC_URI)
            )
            if (sig == handledColdCreateIntentSignature) {
                _isResolvingColdIntent.value = false
                return
            }
            handledColdCreateIntentSignature = sig
        }

        when (val parsed = IncomingIntentParser.parse(intent)) {
            ParsedExternalIntent.Ignore -> {
                if (!isWarmNewIntent) _isResolvingColdIntent.value = false
            }
            is ParsedExternalIntent.Invalid -> {
                showToast(parsed.reason, MessageType.ERROR)
                if (!isWarmNewIntent) {
                    _openedExternally.value = false
                    _coldStartRoute.value = HomeRoute
                    _isResolvingColdIntent.value = false
                }
            }
            is ParsedExternalIntent.PinnedShortcut -> {
                val pushPrev = isWarmNewIntent && _activeSession.value != null && !isCurrentlyOnHome
                if (!isWarmNewIntent) {
                    _openedExternally.value = true
                }
                val pinnedPath = parsed.filePath
                val pinnedUri = parsed.uriString
                val pinnedName = parsed.displayName
                if (!pinnedPath.isNullOrBlank()) {
                    val f = File(pinnedPath)
                    if (f.exists() && f.canRead()) {
                        val ext = f.extension.lowercase()
                        val docType = fileHelper.classifyFile(ext, FileHelperService.mimeForExtension(ext)).first
                        if (docType != DocType.UNSUPPORTED) {
                            openDeviceDocument(
                                item = DeviceDocumentItem(
                                    id = f.absolutePath,
                                    name = pinnedName ?: f.name,
                                    path = f.absolutePath,
                                    folderName = f.parentFile?.name.orEmpty(),
                                    sizeBytes = f.length(),
                                    lastModifiedMs = f.lastModified(),
                                    docType = docType
                                ),
                                isColdExternalLaunch = !isWarmNewIntent,
                                pushPreviousSession = pushPrev
                            )
                            return
                        }
                    }
                    showToast("${pinnedName ?: "Pinned file"} is no longer on this device.", MessageType.ERROR)
                    if (!isWarmNewIntent) {
                        _openedExternally.value = false
                        _coldStartRoute.value = HomeRoute
                        _isResolvingColdIntent.value = false
                    }
                    return
                }
                val parsedUri = pinnedUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                if (parsedUri != null) {
                    openSingleUri(
                        uri = parsedUri,
                        isExternalOpen = true,
                        isColdExternalLaunch = !isWarmNewIntent,
                        pushPreviousSession = pushPrev
                    )
                } else {
                    showToast("${pinnedName ?: "Pinned file"} could not be opened.", MessageType.ERROR)
                    if (!isWarmNewIntent) {
                        _openedExternally.value = false
                        _coldStartRoute.value = HomeRoute
                        _isResolvingColdIntent.value = false
                    }
                }
            }
            is ParsedExternalIntent.OpenUris -> {
                parsed.uris.forEach { uri ->
                    IncomingIntentParser.tryTakePersistableReadPermission(
                        context = getApplication(),
                        uri = uri,
                        intentFlags = parsed.intentFlags
                    )
                }
                val pushPrev = isWarmNewIntent && _activeSession.value != null && !isCurrentlyOnHome
                if (!isWarmNewIntent) {
                    _openedExternally.value = true
                }
                if (parsed.uris.size == 1) {
                    openSingleUri(
                        uri = parsed.uris.first(),
                        isExternalOpen = true,
                        isColdExternalLaunch = !isWarmNewIntent,
                        pushPreviousSession = pushPrev
                    )
                } else {
                    openMultipleUris(
                        uris = parsed.uris,
                        isColdExternalLaunch = !isWarmNewIntent
                    )
                }
            }
        }
    }

    fun handleWidgetIntent(
        intent: Intent?,
        isWarmNewIntent: Boolean = false
    ) {
        val parsed = PaperlyWidgetActions.parse(intent) ?: return
        if (!isWarmNewIntent) {
            val sig = PaperlyWidgetActions.computeSignature(intent)
            if (sig.isNotBlank() && sig == handledColdWidgetIntentSignature) {
                return
            }
            handledColdWidgetIntentSignature = sig
        }
        if (_openedExternally.value) {
            switchFromExternalToHome()
        }
        when (parsed) {
            ParsedWidgetIntent.OpenHome -> {
                _navEvents.trySend(MainNavEvent.OpenHome)
            }
            ParsedWidgetIntent.OpenFile -> {
                _navEvents.trySend(MainNavEvent.LaunchSingleFilePicker)
            }
            ParsedWidgetIntent.Scan -> {
                _navEvents.trySend(MainNavEvent.OpenScanner)
            }
            ParsedWidgetIntent.PageComposer -> {
                _navEvents.trySend(MainNavEvent.OpenPageComposer)
            }
            ParsedWidgetIntent.NewSlides -> {
                _navEvents.trySend(MainNavEvent.OpenPptTemplates(openGalleryImmediately = false))
            }
            ParsedWidgetIntent.NewDoc -> {
                createNewDocx()
            }
            ParsedWidgetIntent.MergePdf -> {
                _navEvents.trySend(MainNavEvent.OpenTools("MERGE"))
            }
            ParsedWidgetIntent.ImagesToPdf -> {
                _navEvents.trySend(MainNavEvent.OpenTools("IMAGES_TO_PDF"))
            }
            ParsedWidgetIntent.UnlockPdf -> {
                _navEvents.trySend(MainNavEvent.OpenTools("UNLOCK_PDF"))
            }
            ParsedWidgetIntent.OpenTools -> {
                _navEvents.trySend(MainNavEvent.OpenTools("QUICK_TOOLS"))
            }
            is ParsedWidgetIntent.OpenRecent -> {
                val uri = runCatching { Uri.parse(parsed.uriString) }.getOrNull()
                if (uri != null) {
                    openSingleUri(
                        uri = uri,
                        isExternalOpen = false,
                        isColdExternalLaunch = false,
                        pushPreviousSession = false
                    )
                } else {
                    showToast("${parsed.displayName ?: "Recent file"} could not be opened.", MessageType.ERROR)
                    _navEvents.trySend(MainNavEvent.OpenHome)
                }
            }
        }
    }

    fun showToast(msg: String, type: MessageType = MessageType.INFO) {
        if (type == MessageType.TOGGLE) return
        _toastMessage.trySend(msg)
        _toastEvents.trySend(PaperlyToastEvent(message = msg, type = type))
    }

    private fun showToastWithRename(msg: String, renameTarget: RenameTargetInfo) {
        _toastMessage.trySend(msg)
        _toastEvents.trySend(
            PaperlyToastEvent(
                message = msg,
                type = MessageType.ACTION,
                actionLabel = "Rename",
                renameTarget = renameTarget
            )
        )
    }

    fun cancelActiveTask() {
        activeJob?.cancel()
        _progress.value = null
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
                showToast("File is too large for available memory. Try a smaller resolution or page range.", MessageType.ERROR)
            } catch (e: Exception) {
                showToast(e.message ?: "Something went wrong while processing.", MessageType.ERROR)
            } finally {
                _progress.value = null
            }
        }
    }

    fun openSingleUri(
        uri: Uri,
        initialPdfTab: String? = null,
        initialPptxEdit: Boolean = false,
        isExternalOpen: Boolean = false,
        isColdExternalLaunch: Boolean = false,
        pushPreviousSession: Boolean = false
    ) {
        if (isColdExternalLaunch) {
            _isResolvingColdIntent.value = true
        }
        viewModelScope.launch {
            val inspected = withContext(Dispatchers.IO) { fileHelper.inspectUri(uri) }
            if (inspected.docType == DocType.UNSUPPORTED) {
                showToast(inspected.unsupportedReason ?: "Unsupported file format.", MessageType.ERROR)
                if (isColdExternalLaunch) {
                    _openedExternally.value = false
                    _coldStartRoute.value = HomeRoute
                    _isResolvingColdIntent.value = false
                }
                return@launch
            }
            val progressJob = launch {
                delay(250L)
                _progress.value = OperationProgress("Opening file", inspected.name, null, false)
            }
            try {
                val localFile = if (isExternalOpen) {
                    fileHelper.copyUriToExternalCacheFile(uri, inspected.name)
                } else {
                    fileHelper.copyUriToTempFile(uri, inspected.name)
                }
                val size = if (inspected.sizeBytes > 0) inspected.sizeBytes else localFile.length()
                val session = ActiveDocumentSession(
                    fileName = inspected.name,
                    workingFile = localFile,
                    docType = inspected.docType,
                    sizeBytes = size,
                    sourceUri = uri,
                    isDirty = false,
                    isExternalTempCopy = isExternalOpen
                )
                if (inspected.docType == DocType.PDF && !initialPdfTab.isNullOrBlank()) {
                    _pendingPdfInitialTab.value = initialPdfTab
                }
                if (inspected.docType == DocType.PPTX) {
                    _pendingPptxInitialEditMode.value = initialPptxEdit
                }
                pushOrReplaceSession(session, pushPrevious = pushPreviousSession)
                prefsRepo.addRecentFile(
                    RecentFileItem(
                        name = inspected.name,
                        sizeBytes = size,
                        docType = inspected.docType,
                        uriString = uri.toString()
                    )
                )
                if (isColdExternalLaunch) {
                    _openedExternally.value = true
                    _coldStartRoute.value = routeForDocType(inspected.docType)
                } else {
                    _navEvents.trySend(MainNavEvent.OpenWorkspace(inspected.docType))
                }
            } catch (e: Exception) {
                showToast(e.message ?: "Could not open ${inspected.name}.", MessageType.ERROR)
                if (isColdExternalLaunch) {
                    _openedExternally.value = false
                    _coldStartRoute.value = HomeRoute
                }
            } finally {
                progressJob.cancel()
                _progress.value = null
                if (isColdExternalLaunch) {
                    _isResolvingColdIntent.value = false
                }
            }
        }
    }

    fun openMultipleUris(
        uris: List<Uri>,
        isColdExternalLaunch: Boolean = false
    ) {
        if (uris.isEmpty()) {
            if (isColdExternalLaunch) {
                _openedExternally.value = false
                _coldStartRoute.value = HomeRoute
                _isResolvingColdIntent.value = false
            }
            return
        }
        if (uris.size == 1) {
            openSingleUri(
                uri = uris.first(),
                isExternalOpen = isColdExternalLaunch,
                isColdExternalLaunch = isColdExternalLaunch
            )
            return
        }
        if (isColdExternalLaunch) {
            _isResolvingColdIntent.value = true
        }
        viewModelScope.launch {
            val progressJob = launch {
                delay(250L)
                _progress.value = OperationProgress("Opening files", "Preparing ${uris.size} items...", null, false)
            }
            try {
                val inspected = withContext(Dispatchers.IO) { uris.map { it to fileHelper.inspectUri(it) } }
                val pdfs = inspected.filter { it.second.docType == DocType.PDF }
                val images = inspected.filter { it.second.docType == DocType.IMAGE }
                val targetTool = when {
                    pdfs.size == inspected.size -> {
                        val copied = pdfs.map { (uri, info) -> info.name to fileHelper.copyUriToTempFile(uri, info.name) }
                        _mergeList.value = copied
                        "MERGE"
                    }
                    images.size == inspected.size -> {
                        val copied = images.map { (uri, info) -> info.name to fileHelper.copyUriToTempFile(uri, info.name) }
                        _imagesForPdf.value = copied
                        "IMAGES_TO_PDF"
                    }
                    else -> {
                        _batchItems.value = inspected
                            .filter { it.second.docType != DocType.UNSUPPORTED }
                            .map { (uri, info) ->
                                BatchQueueItem(name = info.name, sizeBytes = info.sizeBytes, uri = uri)
                            }
                        if (_batchItems.value.isEmpty()) {
                            showToast("None of the selected files are in a supported format.", MessageType.ERROR)
                            null
                        } else {
                            "BATCH"
                        }
                    }
                }
                if (targetTool == null) {
                    if (isColdExternalLaunch) {
                        _openedExternally.value = false
                        _coldStartRoute.value = HomeRoute
                    }
                } else if (isColdExternalLaunch) {
                    _openedExternally.value = true
                    _coldStartRoute.value = ToolsHubRoute(targetTool)
                } else {
                    _navEvents.trySend(MainNavEvent.OpenTools(targetTool))
                }
            } catch (e: Exception) {
                showToast(e.message ?: "Could not open selected files.", MessageType.ERROR)
                if (isColdExternalLaunch) {
                    _openedExternally.value = false
                    _coldStartRoute.value = HomeRoute
                }
            } finally {
                progressJob.cancel()
                _progress.value = null
                if (isColdExternalLaunch) {
                    _isResolvingColdIntent.value = false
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

    fun createNewPresentation(
        layoutType: com.example.model.SlideLayoutType = com.example.model.SlideLayoutType.TITLE_SLIDE,
        theme: com.example.model.PresentationThemeSpec = com.example.model.PresentationThemes.DEFAULT,
        wide16x9: Boolean = true
    ) {
        viewModelScope.launch {
            val file = fileHelper.createTempFile("Presentation", "pptx")
            val doc = pptxService.createBlankPresentation(layoutType, theme, wide16x9)
            pptxService.savePresentation(doc, file)
            _pendingPptxInitialEditMode.value = true
            _activeSession.value = ActiveDocumentSession(
                fileName = "Presentation.pptx",
                workingFile = file,
                docType = DocType.PPTX,
                sizeBytes = file.length(),
                isDirty = true
            )
            _navEvents.trySend(MainNavEvent.OpenWorkspace(DocType.PPTX))
        }
    }

    fun createPresentationFromTemplate(
        template: PptTemplateSpec,
        customTitle: String? = null
    ) {
        viewModelScope.launch {
            runTask("Creating Presentation", "Building ${template.title} slides...") {
                val baseTitle = customTitle?.trim()?.takeIf { it.isNotBlank() }
                    ?: if (template.isStarterQuickCard) "Presentation" else template.title
                val safeBase = FileNamingEngine.validateFileBaseName(
                    baseTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trimEnd('.').ifBlank { "Presentation" }
                ).sanitized.take(64).ifBlank { "Presentation" }
                val targetFileName = FileNamingEngine.fullNameWithExtension(safeBase, "pptx")
                val workingFile = fileHelper.createTempFile(safeBase, "pptx")

                if (template.isCustom && !template.customFilePath.isNullOrBlank()) {
                    val srcFile = File(template.customFilePath)
                    if (!srcFile.exists() || srcFile.length() <= 0L) {
                        throw IllegalStateException("Custom template file could not be found.")
                    }
                    withContext(Dispatchers.IO) {
                        srcFile.copyTo(workingFile, overwrite = true)
                    }
                } else {
                    val doc = withContext(Dispatchers.Default) {
                        PptTemplateDeckFactory.buildPresentation(
                            template = template,
                            customDeckTitle = customTitle?.trim()?.takeIf { it.isNotBlank() }
                        )
                    }
                    pptxService.savePresentation(doc, workingFile)
                }

                _pendingPptxInitialEditMode.value = true
                _activeSession.value = ActiveDocumentSession(
                    fileName = targetFileName,
                    workingFile = workingFile,
                    docType = DocType.PPTX,
                    sizeBytes = workingFile.length(),
                    isDirty = true
                )
                _navEvents.trySend(MainNavEvent.OpenWorkspace(DocType.PPTX))
            }
        }
    }

    fun importCustomPptTemplate(
        uri: Uri,
        onImported: (PptTemplateSpec) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val info = withContext(Dispatchers.IO) { fileHelper.inspectUri(uri) }
                val ext = info.name.substringAfterLast('.', "").lowercase()
                if (ext != "pptx" && ext != "ppt") {
                    val msg = "Select a PowerPoint (.pptx or .ppt) file to add as a template."
                    onError(msg)
                    showToast(msg, MessageType.ERROR)
                    return@launch
                }
                val tempCopy = withContext(Dispatchers.IO) {
                    fileHelper.copyUriToTempFile(uri, info.name)
                }
                val parsedDoc = withContext(Dispatchers.IO) {
                    pptxService.readPresentation(tempCopy)
                }
                if (parsedDoc.slides.isEmpty()) {
                    val msg = "No slides found in ${info.name}."
                    onError(msg)
                    showToast(msg, MessageType.ERROR)
                    return@launch
                }

                val filesDir = getApplication<Application>().filesDir
                val id = java.util.UUID.randomUUID().toString().take(12)
                val destFile = File(UserPptTemplateStore.templatesDir(filesDir), "$id.pptx")
                val normalizedDoc = if (ext == "ppt") {
                    parsedDoc.copy(
                        sourceFormat = "pptx",
                        dirtySlideIds = parsedDoc.slides.map { it.id }.toSet(),
                        structureModified = true
                    )
                } else {
                    parsedDoc
                }
                pptxService.savePresentation(normalizedDoc, destFile)

                val firstBg = parsedDoc.slides.firstOrNull()?.background
                val bgColor = when (firstBg) {
                    is com.example.model.SlideFill.Solid -> firstBg.colorArgb
                    is com.example.model.SlideFill.LinearGradient -> firstBg.colors.firstOrNull() ?: parsedDoc.theme.backgroundColorArgb
                    else -> parsedDoc.theme.backgroundColorArgb
                }
                val cleanTitle = info.name.substringBeforeLast('.').ifBlank { "My Template" }
                val record = CustomPptTemplateRecord(
                    id = id,
                    title = cleanTitle,
                    slideCount = parsedDoc.slides.size,
                    filePath = destFile.absolutePath,
                    primaryColorArgb = parsedDoc.theme.primaryColorArgb,
                    accentColorArgb = parsedDoc.theme.accentColorArgb,
                    backgroundColorArgb = bgColor,
                    titleColorArgb = parsedDoc.theme.titleColorArgb,
                    bodyColorArgb = parsedDoc.theme.bodyColorArgb,
                    titleFontFamily = parsedDoc.theme.titleFontFamily,
                    bodyFontFamily = parsedDoc.theme.bodyFontFamily
                )
                val updated = withContext(Dispatchers.IO) {
                    UserPptTemplateStore.registerCustomTemplate(filesDir, record)
                }
                _userPptTemplates.value = updated
                val createdSpec = updated.firstOrNull { it.id == id }
                showToast("Added \"$cleanTitle\" to My Templates", MessageType.INFO)
                if (createdSpec != null) onImported(createdSpec)
            } catch (e: Exception) {
                val msg = e.message?.takeIf { it.isNotBlank() } ?: "Could not import PowerPoint template."
                onError(msg)
                showToast(msg, MessageType.ERROR)
            }
        }
    }

    fun deleteCustomPptTemplate(templateId: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                UserPptTemplateStore.deleteCustomTemplate(getApplication<Application>().filesDir, templateId)
            }
            _userPptTemplates.value = updated
            showToast("Template removed")
        }
    }

    fun consumePendingPptxInitialEditMode(): Boolean {
        val flag = _pendingPptxInitialEditMode.value
        _pendingPptxInitialEditMode.value = false
        return flag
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
            isDirty = markDirty,
            originalFile = if (!markDirty) newFile else current.originalFile
        )
    }

    fun updateActiveSessionUnlockedTemp(newFile: File, stillProtected: Boolean = true) {
        val current = _activeSession.value ?: return
        val prevWorking = current.workingFile
        _activeSession.value = current.copy(
            workingFile = newFile,
            sizeBytes = newFile.length(),
            isDirty = false,
            isProtectedPdf = stillProtected
        )
        _isViewingProtectedPdf.value = stillProtected
        if (prevWorking.absolutePath != newFile.absolutePath) {
            viewModelScope.launch(Dispatchers.IO) {
                fileHelper.cleanupDecryptedTempFile(prevWorking)
            }
        }
    }

    fun setViewingProtectedPdf(protected: Boolean) {
        _isViewingProtectedPdf.value = protected
    }

    fun openUnlockToolForTarget(
        displayName: String,
        filePath: String?,
        uriString: String?,
        isActiveSession: Boolean = false
    ) {
        _pendingSecurityToolTarget.value = SecurityToolTarget(
            displayName = displayName,
            filePath = filePath,
            uriString = uriString,
            isActiveSession = isActiveSession
        )
        _navEvents.trySend(MainNavEvent.OpenTools("UNLOCK_PDF"))
    }

    fun openProtectToolForTarget(
        displayName: String,
        filePath: String?,
        uriString: String?,
        isActiveSession: Boolean = false
    ) {
        _pendingSecurityToolTarget.value = SecurityToolTarget(
            displayName = displayName,
            filePath = filePath,
            uriString = uriString,
            isActiveSession = isActiveSession
        )
        _navEvents.trySend(MainNavEvent.OpenTools("PROTECT_PDF"))
    }

    fun consumeSecurityToolTarget(): SecurityToolTarget? {
        val current = _pendingSecurityToolTarget.value
        _pendingSecurityToolTarget.value = null
        return current
    }

    fun markSessionSaved() {
        _activeSession.value = _activeSession.value?.copy(isDirty = false)
    }

    private fun currentEffectiveCounter(): Int = maxOf(fileSaveCounter.value, highestCommittedCounterInSession)

    fun knownExistingFileNames(): List<String> = collectKnownFileNames()

    private fun collectKnownFileNames(): List<String> = buildList {
        _activeSession.value?.fileName?.let { add(it) }
        recentFiles.value.forEach { add(it.name) }
        deviceDocuments.value.forEach { add(it.name) }
        fileHelper.exportsDir().listFiles()?.forEach { add(it.name) }
    }

    fun reservePaperlyName(ext: String): ReservedPaperlyName {
        val cleanExt = ext.trim().trimStart('.').ifBlank { "pdf" }.lowercase()
        return FileNamingEngine.buildReservedName(
            persistedCounter = currentEffectiveCounter(),
            existingFileNames = collectKnownFileNames(),
            extension = cleanExt
        )
    }

    fun nextPaperlyBaseName(ext: String): String = reservePaperlyName(ext).baseName

    private suspend fun commitUsedSaveNumber(usedNumber: Int) {
        if (usedNumber <= 0) return
        highestCommittedCounterInSession = maxOf(highestCommittedCounterInSession, usedNumber)
        prefsRepo.commitSavedFileNumber(usedNumber)
    }

    private fun resolveReservationForExport(suggestedName: String, file: File): ReservedPaperlyName {
        val ext = suggestedName.substringAfterLast('.', "")
            .ifBlank { file.extension }
            .ifBlank { "pdf" }
            .lowercase()
        val effectiveCounter = currentEffectiveCounter()
        val preNum = FileNamingEngine.extractPaperlyNumber(suggestedName)
        if (preNum != null && preNum > effectiveCounter) {
            val base = "${FileNamingEngine.PREFIX}$preNum"
            return ReservedPaperlyName(
                number = preNum,
                baseName = base,
                extension = ext,
                fullFileName = FileNamingEngine.fullNameWithExtension(base, ext)
            )
        }
        return reservePaperlyName(ext)
    }

    fun requestSaveAs(file: File, suggestedName: String, mimeType: String) {
        val reserved = resolveReservationForExport(suggestedName, file)
        if (settings.value.askFileNameBeforeSaving) {
            _pendingSaveSheet.value = PendingExport(
                file = file,
                suggestedName = reserved.fullFileName,
                mimeType = mimeType,
                usedNumber = reserved.number
            )
        } else {
            viewModelScope.launch {
                runCatching {
                    MediaStoreSaveHelper.saveFileDirectlyToDownloads(
                        context = getApplication(),
                        sourceFile = file,
                        fileName = reserved.fullFileName,
                        mimeType = mimeType
                    )
                }.onSuccess { result ->
                    commitUsedSaveNumber(reserved.number)
                    prefsRepo.addRecentFile(
                        RecentFileItem(
                            name = result.displayName,
                            sizeBytes = file.length(),
                            docType = fileHelper.classifyFile(reserved.extension, mimeType).first,
                            uriString = result.uriString
                        )
                    )
                    markSessionSaved()
                    refreshStorageAndScan()
                    showToastWithRename(
                        msg = "Saved ${result.displayName}",
                        renameTarget = RenameTargetInfo(
                            currentName = result.displayName,
                            filePath = result.savedFilePath,
                            uriString = result.uriString,
                            recentSizeBytes = file.length()
                        )
                    )
                }.onFailure { err ->
                    showToast(err.message ?: "Failed to save ${reserved.fullFileName}", MessageType.ERROR)
                }
            }
        }
    }

    fun requestSaveCopyKeepingName(
        file: File,
        exactFileName: String,
        mimeType: String,
        onSaved: ((displayName: String, uriString: String?) -> Unit)? = null
    ) {
        val resolvedName = FileHelperService.resolveShareDisplayName(exactFileName, file)
        if (settings.value.askFileNameBeforeSaving) {
            _pendingSaveSheet.value = PendingExport(
                file = file,
                suggestedName = resolvedName,
                mimeType = mimeType,
                usedNumber = 0,
                onSaved = onSaved
            )
        } else {
            viewModelScope.launch {
                runCatching {
                    MediaStoreSaveHelper.saveFileDirectlyToDownloads(
                        context = getApplication(),
                        sourceFile = file,
                        fileName = resolvedName,
                        mimeType = mimeType
                    )
                }.onSuccess { result ->
                    val ext = resolvedName.substringAfterLast('.', file.extension.ifBlank { "pdf" })
                    prefsRepo.addRecentFile(
                        RecentFileItem(
                            name = result.displayName,
                            sizeBytes = file.length(),
                            docType = fileHelper.classifyFile(ext, mimeType).first,
                            uriString = result.uriString
                        )
                    )
                    markSessionSaved()
                    refreshStorageAndScan()
                    onSaved?.invoke(result.displayName, result.uriString)
                    showToastWithRename(
                        msg = "Saved ${result.displayName}",
                        renameTarget = RenameTargetInfo(
                            currentName = result.displayName,
                            filePath = result.savedFilePath,
                            uriString = result.uriString,
                            recentSizeBytes = file.length()
                        )
                    )
                }.onFailure { err ->
                    showToast(err.message ?: "Failed to save $resolvedName", MessageType.ERROR)
                }
            }
        }
    }

    fun confirmSaveSheet(finalFullFileName: String) {
        val pending = _pendingSaveSheet.value ?: return
        _pendingSaveSheet.value = null
        val ext = pending.suggestedName.substringAfterLast('.', pending.file.extension.ifBlank { "pdf" })
        val normalized = FileNamingEngine.fullNameWithExtension(finalFullFileName, ext)
        _safSaveTrigger.value = pending.copy(suggestedName = normalized)
    }

    fun dismissSaveSheet() {
        _pendingSaveSheet.value = null
    }

    fun completeSaveAs(targetUri: Uri?) {
        val pending = _safSaveTrigger.value ?: return
        _safSaveTrigger.value = null
        if (targetUri == null) return
        viewModelScope.launch {
            runCatching {
                fileHelper.writeFileToUri(pending.file, targetUri)
                commitUsedSaveNumber(pending.usedNumber)
                val ext = pending.suggestedName.substringAfterLast('.', pending.file.extension.ifBlank { "pdf" })
                prefsRepo.addRecentFile(
                    RecentFileItem(
                        name = pending.suggestedName,
                        sizeBytes = pending.file.length(),
                        docType = fileHelper.classifyFile(ext, pending.mimeType).first,
                        uriString = targetUri.toString()
                    )
                )
                markSessionSaved()
                refreshStorageAndScan()
            }.onSuccess {
                pending.onSaved?.invoke(pending.suggestedName, targetUri.toString())
                showToastWithRename(
                    msg = "Saved ${pending.suggestedName}",
                    renameTarget = RenameTargetInfo(
                        currentName = pending.suggestedName,
                        uriString = targetUri.toString(),
                        recentSizeBytes = pending.file.length()
                    )
                )
            }.onFailure {
                showToast(it.message ?: "Failed to save file.", MessageType.ERROR)
            }
        }
    }

    fun shareFile(
        file: File,
        ext: String,
        exactFileName: String? = null,
        allowSaveFallback: Boolean = true
    ) {
        viewModelScope.launch {
            runCatching {
                val active = _activeSession.value
                val inferredActiveName = if (
                    exactFileName.isNullOrBlank() &&
                    active != null &&
                    (file.absolutePath == active.workingFile.absolutePath ||
                        file.absolutePath == active.originalFile.absolutePath)
                ) {
                    active.fileName
                } else {
                    null
                }
                val resolvedName = FileHelperService.resolveShareDisplayName(
                    explicitName = exactFileName ?: inferredActiveName,
                    file = file
                )
                val cleanExt = resolvedName.substringAfterLast('.', "").ifBlank {
                    ext.trim().trimStart('.').ifBlank { file.extension }.ifBlank { "pdf" }
                }
                val mime = FileHelperService.mimeForExtension(cleanExt)
                fileHelper.shareFile(
                    file = file,
                    mimeType = mime,
                    displayName = resolvedName,
                    title = "Share $resolvedName",
                    onFallbackSaveCopy = if (allowSaveFallback) {
                        {
                            showToast("No share app available — save a copy instead")
                            requestSaveCopyKeepingName(file, resolvedName, mime)
                        }
                    } else null
                )
            }.onFailure {
                showToast(it.message ?: "Unable to open share sheet.", MessageType.ERROR)
            }
        }
    }

    fun openWithOtherApp(
        file: File,
        ext: String,
        exactFileName: String? = null
    ) {
        viewModelScope.launch {
            runCatching {
                val active = _activeSession.value
                val inferredActiveName = if (
                    exactFileName.isNullOrBlank() &&
                    active != null &&
                    (file.absolutePath == active.workingFile.absolutePath ||
                        file.absolutePath == active.originalFile.absolutePath)
                ) {
                    active.fileName
                } else {
                    null
                }
                val resolvedName = FileHelperService.resolveShareDisplayName(
                    explicitName = exactFileName ?: inferredActiveName,
                    file = file
                )
                val cleanExt = resolvedName.substringAfterLast('.', "").ifBlank {
                    ext.trim().trimStart('.').ifBlank { file.extension }.ifBlank { "pdf" }
                }
                val mime = FileHelperService.mimeForExtension(cleanExt)
                fileHelper.openWithOtherApp(
                    file = file,
                    mimeType = mime,
                    displayName = resolvedName,
                    title = "Open $resolvedName with"
                )
            }.onFailure {
                showToast(it.message ?: "No external app found to open this file.", MessageType.ERROR)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        fileHelper.cleanupShareStaging(maxAgeMs = 0L)
        fileHelper.cleanupDecryptedTempFiles(maxAgeMs = 0L)
    }

    fun renameDocument(target: RenameTargetInfo, newFullFileName: String) {
        viewModelScope.launch {
            val currentExt = target.currentName.substringAfterLast('.', "")
            val finalName = if (currentExt.isNotBlank()) {
                FileNamingEngine.fullNameWithExtension(newFullFileName, currentExt)
            } else {
                newFullFileName.trim()
            }
            if (finalName == target.currentName) return@launch

            if (target.isActiveSession) {
                renameActiveSession(finalName)
                return@launch
            }

            val res = MediaStoreSaveHelper.renameBackedDocument(
                context = getApplication(),
                filePath = target.filePath,
                uriString = target.uriString,
                newFullFileName = finalName
            )
            res.onSuccess { (updatedPath, updatedUri) ->
                prefsRepo.renameRecentFile(
                    oldName = target.currentName,
                    oldSizeBytes = target.recentSizeBytes,
                    newName = finalName,
                    newUriString = updatedUri
                )
                if (!target.filePath.isNullOrBlank()) {
                    _deviceDocuments.value = _deviceDocuments.value.map { d ->
                        if (d.path == target.filePath) {
                            val newPath = updatedPath ?: d.path
                            d.copy(id = newPath, name = finalName, path = newPath)
                        } else d
                    }
                }
                val active = _activeSession.value
                if (active != null && (active.fileName == target.currentName || (!target.uriString.isNullOrBlank() && active.sourceUri?.toString() == target.uriString))) {
                    _activeSession.value = active.copy(
                        fileName = finalName,
                        sourceUri = updatedUri?.let { Uri.parse(it) } ?: active.sourceUri
                    )
                }
                showToast("Renamed to $finalName")
            }.onFailure { err ->
                showToast(err.message ?: "Could not rename ${target.currentName}.", MessageType.ERROR)
            }
        }
    }

    fun renameActiveSession(newFullFileName: String) {
        val current = _activeSession.value ?: return
        val ext = current.fileName.substringAfterLast('.', current.workingFile.extension.ifBlank { "pdf" })
        val finalName = FileNamingEngine.fullNameWithExtension(newFullFileName, ext)
        if (finalName == current.fileName) return

        viewModelScope.launch {
            val sourceUriStr = current.sourceUri?.toString()
            val filePath = if (current.sourceUri?.scheme == "file") current.sourceUri.path else null
            val res = if (!filePath.isNullOrBlank() || sourceUriStr?.startsWith("content://") == true) {
                MediaStoreSaveHelper.renameBackedDocument(
                    context = getApplication(),
                    filePath = filePath,
                    uriString = sourceUriStr,
                    newFullFileName = finalName
                )
            } else {
                Result.success(null to sourceUriStr)
            }
            res.onSuccess { (updatedPath, updatedUri) ->
                val renamedWorking = withContext(Dispatchers.IO) {
                    val dest = File(current.workingFile.parentFile, finalName)
                    if (current.workingFile.exists() && current.workingFile.absolutePath != dest.absolutePath && !dest.exists()) {
                        if (current.workingFile.renameTo(dest)) dest else current.workingFile
                    } else {
                        current.workingFile
                    }
                }
                _activeSession.value = current.copy(
                    fileName = finalName,
                    workingFile = renamedWorking,
                    sourceUri = updatedUri?.let { Uri.parse(it) } ?: current.sourceUri
                )
                prefsRepo.renameRecentFile(
                    oldName = current.fileName,
                    oldSizeBytes = current.sizeBytes,
                    newName = finalName,
                    newUriString = updatedUri
                )
                if (!filePath.isNullOrBlank()) {
                    _deviceDocuments.value = _deviceDocuments.value.map { d ->
                        if (d.path == filePath) d.copy(name = finalName, path = updatedPath ?: d.path)
                        else d
                    }
                }
                showToast("Renamed to $finalName")
            }.onFailure { err ->
                showToast(err.message ?: "Could not rename file.", MessageType.ERROR)
            }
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
            showToast("Add at least 2 PDF files to merge.", MessageType.ERROR)
            return
        }
        runTask("Merging PDFs", "Combining ${items.size} documents...") { update ->
            val out = fileHelper.createTempFile("merged", "pdf")
            update("Merging pages...", 0.5f)
            pdfService.mergePdfs(items.map { it.second }, out)
            onReady(out, reservePaperlyName("pdf").fullFileName)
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
            imagesFromScan = false
            _imagesForPdf.value = _imagesForPdf.value + added
        }
    }

    fun removeImageForPdf(index: Int) {
        val list = _imagesForPdf.value.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            _imagesForPdf.value = list
            if (list.isEmpty()) imagesFromScan = false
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

    fun appendImagesForPdf(files: List<Pair<String, File>>, fromScanner: Boolean = false) {
        if (files.isEmpty()) return
        if (fromScanner) {
            imagesFromScan = true
        }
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
            showToast("Select at least one image.", MessageType.ERROR)
            return
        }
        val shouldWatermark = imagesFromScan && settings.value.watermarkScansAndCollages
        runTask("Creating PDF", "Converting ${items.size} images...") { update ->
            val out = fileHelper.createTempFile("images_bundle", "pdf")
            pdfService.imagesToPdf(
                imageFiles = items.map { it.second },
                outputFile = out,
                pageSize = pageSize,
                marginPt = marginPt,
                landscape = landscape,
                applyPaperlyWatermark = shouldWatermark
            ) { cur, total ->
                update("Embedding image $cur of $total", cur.toFloat() / total.coerceAtLeast(1))
            }
            onReady(out, reservePaperlyName("pdf").fullFileName)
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
            showToast("Add files to the batch queue first.", MessageType.ERROR)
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
                    val reserved = reservePaperlyName("zip")
                    val outZip = fileHelper.createTempFile("batch_compressed_images", "zip")
                    imageService.batchCompressToZip(
                        items = localPairs,
                        config = ImageEditConfig(),
                        outputZip = outZip,
                        entryBaseName = reserved.baseName
                    ) { idx, name ->
                        update("Compressing $name...", 0.5f + (idx + 1).toFloat() / (localPairs.size * 2f))
                        _batchItems.value = _batchItems.value.mapIndexed { i, q ->
                            if (i <= idx) q.copy(status = BatchItemStatus.DONE, detail = "Compressed") else q
                        }
                    }
                    onOutputReady(outZip, reserved.fullFileName, "application/zip")
                }
                BatchOperationType.IMAGES_TO_PDF -> {
                    val outPdf = fileHelper.createTempFile("batch_images", "pdf")
                    pdfService.imagesToPdf(localPairs.map { it.second }, outPdf, settings.value.defaultPageSize) { cur, total ->
                        update("Adding image $cur/$total...", 0.5f + cur.toFloat() / (total * 2f))
                    }
                    _batchItems.value = _batchItems.value.map { it.copy(status = BatchItemStatus.DONE, detail = "Added to PDF") }
                    onOutputReady(outPdf, reservePaperlyName("pdf").fullFileName, "application/pdf")
                }
                BatchOperationType.MERGE_PDFS -> {
                    val outPdf = fileHelper.createTempFile("batch_merged", "pdf")
                    pdfService.mergePdfs(localPairs.map { it.second }, outPdf)
                    _batchItems.value = _batchItems.value.map { it.copy(status = BatchItemStatus.DONE, detail = "Merged") }
                    onOutputReady(outPdf, reservePaperlyName("pdf").fullFileName, "application/pdf")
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
                    onOutputReady(outTxt, reservePaperlyName("txt").fullFileName, "text/plain")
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
                showToast(it.message ?: "Failed to compare files.", MessageType.ERROR)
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
            val outName = reservePaperlyName("xlsx").fullFileName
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
                throw IllegalArgumentException("Please select an Excel (.xlsx / .xls) or CSV (.csv) file.")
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
            val outName = reservePaperlyName("pdf").fullFileName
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
            val outName = reservePaperlyName("docx").fullFileName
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
            val outName = reservePaperlyName("pdf").fullFileName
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
            val outName = reservePaperlyName("pdf").fullFileName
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
            val reserved = reservePaperlyName("zip")
            val out = fileHelper.createTempFile("slides_png", "zip")
            pptxService.exportSlidesAsZip(slides, out, entryBaseName = reserved.baseName)
            onReady(out, reserved.fullFileName, "application/zip", null)
        }
    }

    // --- Settings ---
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(themeMode = mode) }
    }

    fun setUseDynamicColor(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(useDynamicColor = enabled) }
    }

    fun setMatchWallpaperUpdateColors(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(matchWallpaperUpdateColors = enabled) }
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
    }

    fun setDefaultOcrLanguage(lang: OcrLanguage) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(defaultOcrLanguage = lang) }
    }

    fun setDefaultPageSize(size: PdfPageSize) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(defaultPageSize = size) }
    }

    fun setAskFileNameBeforeSaving(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(askFileNameBeforeSaving = enabled) }
    }

    fun setWatermarkScansAndCollages(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(watermarkScansAndCollages = enabled) }
    }

    fun setComposerPositionStepPx(stepPx: Int) = viewModelScope.launch {
        val clamped = stepPx.coerceIn(1, 30)
        prefsRepo.updateSettings { it.copy(composerPositionStepPx = clamped) }
    }

    fun toggleHomeDocViewMode() = viewModelScope.launch {
        val next = if (settings.value.homeDocViewMode == HomeDocViewMode.LIST) {
            HomeDocViewMode.GRID
        } else {
            HomeDocViewMode.LIST
        }
        prefsRepo.updateSettings { it.copy(homeDocViewMode = next) }
    }

    fun setHomeSort(field: HomeSortField, ascending: Boolean) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(homeSortField = field, homeSortAscending = ascending) }
    }

    fun markPdfEditCoachMarkSeen() = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(hasSeenPdfEditCoachMark = true) }
    }

    fun togglePinnedQuickTool(toolId: String, label: String) = viewModelScope.launch {
        prefsRepo.togglePinnedQuickTool(toolId)
    }

    fun completeOnboardingTour() = viewModelScope.launch {
        prefsRepo.setHasSeenOnboardingTour(true)
    }

    fun reopenOnboardingTour() = viewModelScope.launch {
        prefsRepo.setHasSeenOnboardingTour(false)
    }

    fun clearRecentFiles() = viewModelScope.launch {
        prefsRepo.clearRecentFiles()
    }

    fun resetAllSettings() = viewModelScope.launch {
        prefsRepo.resetSettings()
    }

    fun setAutoCheckUpdatesOnLaunch(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(autoCheckUpdatesOnLaunch = enabled) }
    }

    fun setDownloadUpdatesOnWifiOnly(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(downloadUpdatesOnWifiOnly = enabled) }
    }

    fun setShowUpdateBubbleOnHome(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(showUpdateBubbleOnHome = enabled) }
    }

    fun setHideProtectedPdfsInRecentsAndScreenshots(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateSettings { it.copy(hideProtectedPdfsInRecentsAndScreenshots = enabled) }
    }

    fun markWhatsNewSeen() = viewModelScope.launch {
        _showWhatsNewBadge.value = false
        val installedCode = AppUpdaterInstaller.getInstalledVersion(getApplication()).versionCode
        prefsRepo.updateSettings { it.copy(lastSeenChangelogVersionCode = installedCode) }
    }

    private suspend fun restorePendingDownloadIfPresent(
        pending: PendingUpdateDownload?,
        installed: com.example.service.InstalledAppVersionInfo = AppUpdaterInstaller.getInstalledVersion(getApplication())
    ) {
        if (pending == null) return
        val dest = File(pending.destPath)
        val part = File("${pending.destPath}.part")
        if (pending.versionCode <= 0 || pending.versionCode <= installed.versionCode) {
            withContext(Dispatchers.IO) {
                runCatching { dest.delete() }
                runCatching { part.delete() }
            }
            prefsRepo.clearUpdateCacheAndPending()
            val cleanVer = installed.versionName.trim().removePrefix("v").removePrefix("V")
            _appUpdateState.value = AppUpdateUiState.NotAvailable("You have the latest version (v$cleanVer)")
            return
        }
        if (dest.exists() && dest.length() >= 64 * 1024L &&
            UpdateCheckerService.verifyFileSha256(dest, pending.sha256.ifBlank { null })
        ) {
            val compat = UpdateCheckerService.inspectApkCompatibility(getApplication(), dest)
            if (compat is ApkCompatibilityResult.AlreadyCurrentOrOlder) {
                withContext(Dispatchers.IO) { runCatching { dest.delete() } }
                prefsRepo.clearUpdateCacheAndPending()
                val cleanVer = installed.versionName.trim().removePrefix("v").removePrefix("V")
                _appUpdateState.value = AppUpdateUiState.NotAvailable("You have the latest version (v$cleanVer)")
                return
            }
            val isSigMismatch = compat is ApkCompatibilityResult.SignatureMismatch
            val warning = compatibilityWarningText(compat)
            _appUpdateState.value = AppUpdateUiState.ReadyToInstall(
                latestVersion = pending.versionName,
                releaseUrl = pending.releaseUrl,
                apkFile = dest,
                compatibilityWarning = warning,
                isSignatureMismatch = isSigMismatch,
                releaseNotes = pending.releaseNotes,
                verifiedSha256 = pending.sha256.isNotBlank(),
                versionCode = pending.versionCode
            )
        } else if (part.exists() && part.length() > 0L) {
            _appUpdateState.value = AppUpdateUiState.Downloading(
                latestVersion = pending.versionName,
                releaseUrl = pending.releaseUrl,
                apkDownloadUrl = pending.apkUrl,
                apkFileName = pending.apkFileName,
                downloadedBytes = part.length(),
                totalBytes = pending.totalBytes,
                speedBytesPerSec = 0L,
                isPaused = true,
                isResumable = true,
                releaseNotes = pending.releaseNotes,
                versionCode = pending.versionCode.takeIf { it > 0 },
                sha256 = pending.sha256.takeIf { it.isNotBlank() },
                releaseDate = pending.releaseDate,
                mandatory = pending.mandatory
            )
        } else {
            prefsRepo.savePendingUpdateDownload(null)
        }
    }

    private fun compatibilityWarningText(compat: ApkCompatibilityResult): String? = when (compat) {
        is ApkCompatibilityResult.CompatibleUpgrade -> null
        is ApkCompatibilityResult.AlreadyCurrentOrOlder -> "No newer version available"
        is ApkCompatibilityResult.SignatureMismatch -> compat.message
        is ApkCompatibilityResult.PackageMismatch ->
            "Package ID mismatch (${compat.archivePackageName}). Cannot update Paperly in-place."
        is ApkCompatibilityResult.InvalidApk -> compat.message
    }

    fun saveGithubRepo(
        rawInput: String,
        checkAfterSave: Boolean = false,
        onUpdateAvailable: (AppUpdateUiState.Available) -> Unit = {}
    ) = viewModelScope.launch {
        val normalized = UpdateCheckerService.normalizeGithubRepoInput(rawInput)
        if (normalized == null) {
            showToast("Enter a valid GitHub repo (e.g. username/Paperly)", MessageType.ERROR)
            return@launch
        }
        prefsRepo.setGithubRepo(normalized)
        lastUpdateCheckAttempt = null
        prefsRepo.clearUpdateCacheAndPending()
        _appUpdateState.value = AppUpdateUiState.Idle
        if (checkAfterSave) {
            checkForAppUpdates(repoOverride = normalized, onUpdateAvailable = onUpdateAvailable)
        }
    }

    fun onAppForegrounded() {
        viewModelScope.launch {
            runCatching { prefsRepo.pruneExpiredRecentFiles() }
        }
        onAppResumedForPendingUpdate()
        if (!isStartupMigrationCompleted) return
        val currentSettings = settings.value
        if (UpdateCheckCadence.shouldRunSilentForegroundCheck(
                autoCheckEnabled = currentSettings.autoCheckUpdatesOnLaunch,
                lastCheckedAtMs = currentSettings.lastUpdateCheckMs,
                nowMs = System.currentTimeMillis(),
                isOnline = UpdateCheckerService.isOnline(getApplication()),
                checkInFlight = isSilentUpdateCheckRunning
            )
        ) {
            checkForAppUpdatesSilently()
        }
    }

    fun checkForAppUpdatesSilently() {
        if (isSilentUpdateCheckRunning) return
        isSilentUpdateCheckRunning = true
        viewModelScope.launch {
            try {
                val savedRepo = runCatching { prefsRepo.githubRepoFlow.first() }.getOrDefault("")
                val targetRepo = savedRepo.ifBlank { SupportConstants.GITHUB_REPO }
                if (targetRepo.isBlank()) return@launch
                val installed = AppUpdaterInstaller.getInstalledVersion(getApplication())
                _installedVersionCode.value = installed.versionCode
                val (cachedEtag, cachedJson) = runCatching { prefsRepo.getCachedUpdateHttpMeta() }
                    .getOrDefault(null to null)

                runCatching {
                    UpdateCheckerService.checkForUpdateWithCaching(
                        context = getApplication(),
                        repoInput = targetRepo,
                        currentVersionName = installed.versionName,
                        currentVersionCode = installed.versionCode,
                        cachedEtag = cachedEtag,
                        cachedReleaseJson = cachedJson
                    )
                }.onSuccess { result ->
                    when (result) {
                        is UpdateCheckResult.Available -> {
                            val checkedAt = System.currentTimeMillis()
                            prefsRepo.saveCachedUpdateHttpMeta(result.etag, result.rawReleaseJson)
                            prefsRepo.saveCachedAvailableUpdate(
                                UpdateStateReducer.fromCheckAvailable(result, checkedAt)
                            )
                            prefsRepo.updateSettings { it.copy(lastUpdateCheckMs = checkedAt) }
                            val available = result.toUiAvailable()
                            lastUpdateCheckAttempt = available
                            // Keep paused/ready downloads intact rather than overwriting progress on background checks
                            if (_appUpdateState.value is AppUpdateUiState.Idle || _appUpdateState.value is AppUpdateUiState.NotAvailable) {
                                _appUpdateState.value = available
                            }
                        }
                        is UpdateCheckResult.NotAvailable -> {
                            lastUpdateCheckAttempt = null
                            prefsRepo.saveCachedUpdateHttpMeta(result.etag, result.rawReleaseJson)
                            prefsRepo.saveCachedAvailableUpdate(null)
                            prefsRepo.savePendingUpdateDownload(null)
                            prefsRepo.updateSettings { it.copy(lastUpdateCheckMs = System.currentTimeMillis()) }
                            withContext(Dispatchers.IO) {
                                UpdateCheckerService.cleanupOldUpdates(
                                    context = getApplication(),
                                    keepFilePath = null,
                                    maxAgeDays = 0L
                                )
                            }
                            if (_appUpdateState.value is AppUpdateUiState.Available ||
                                _appUpdateState.value is AppUpdateUiState.ReadyToInstall
                            ) {
                                _appUpdateState.value = AppUpdateUiState.NotAvailable(result.message)
                            }
                        }
                        is UpdateCheckResult.Error -> Unit // Never show scary popup or wipe cached update when silent check is offline
                    }
                }
                refreshReleaseChangelogs(silent = true, repoOverride = targetRepo)
            } finally {
                isSilentUpdateCheckRunning = false
            }
        }
    }

    fun refreshReleaseChangelogs(
        silent: Boolean = false,
        repoOverride: String? = null
    ) {
        if (_isRefreshingChangelogs.value) return
        val targetRepo = (repoOverride ?: githubRepo.value).ifBlank { SupportConstants.GITHUB_REPO }
        if (targetRepo.isBlank()) return
        viewModelScope.launch {
            _isRefreshingChangelogs.value = true
            val installedVer = AppUpdaterInstaller.getInstalledVersion(getApplication()).versionName
            val res = UpdateCheckerService.fetchReleaseChangelogs(
                context = getApplication(),
                repoInput = targetRepo,
                installedVersionName = installedVer
            )
            res.onSuccess { entries ->
                prefsRepo.saveCachedReleaseChangelogs(entries)
            }.onFailure { err ->
                if (!silent) {
                    showToast(
                        if (err.message == "Offline") "Offline — showing saved release history."
                        else "Could not refresh release notes right now.",
                        MessageType.INFO
                    )
                }
            }
            _isRefreshingChangelogs.value = false
        }
    }

    fun prepareOpenSettingsFromUpdateIndicator() {
        if (updateState.value.showNotificationDot) {
            val currentUi = _appUpdateState.value
            if (currentUi is AppUpdateUiState.Idle ||
                currentUi is AppUpdateUiState.NotAvailable ||
                currentUi is AppUpdateUiState.Error
            ) {
                viewModelScope.launch {
                    val cached = prefsRepo.getCachedAvailableUpdate()
                    if (cached != null &&
                        UpdateCheckerService.isRemoteVersionHigher(cached.remoteVersionCode, _installedVersionCode.value)
                    ) {
                        val avail = cached.toUiAvailable()
                        lastUpdateCheckAttempt = avail
                        _appUpdateState.value = avail
                    }
                }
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
            return
        }
        viewModelScope.launch {
            _appUpdateState.value = AppUpdateUiState.Checking
            refreshReleaseChangelogs(silent = true, repoOverride = targetRepo)
            val installed = AppUpdaterInstaller.getInstalledVersion(getApplication())
            _installedVersionCode.value = installed.versionCode
            val (cachedEtag, cachedJson) = runCatching { prefsRepo.getCachedUpdateHttpMeta() }
                .getOrDefault(null to null)
            runCatching {
                UpdateCheckerService.checkForUpdateWithCaching(
                    context = getApplication(),
                    repoInput = targetRepo,
                    currentVersionName = installed.versionName,
                    currentVersionCode = installed.versionCode,
                    cachedEtag = cachedEtag,
                    cachedReleaseJson = cachedJson
                )
            }.onSuccess { result ->
                when (result) {
                    is UpdateCheckResult.Available -> {
                        val checkedAt = System.currentTimeMillis()
                        prefsRepo.saveCachedUpdateHttpMeta(result.etag, result.rawReleaseJson)
                        prefsRepo.saveCachedAvailableUpdate(
                            UpdateStateReducer.fromCheckAvailable(result, checkedAt)
                        )
                        prefsRepo.updateSettings { it.copy(lastUpdateCheckMs = checkedAt) }
                        val available = result.toUiAvailable()
                        lastUpdateCheckAttempt = available
                        _appUpdateState.value = available
                        onUpdateAvailable(available)
                    }
                    is UpdateCheckResult.NotAvailable -> {
                        prefsRepo.saveCachedUpdateHttpMeta(result.etag, result.rawReleaseJson)
                        prefsRepo.saveCachedAvailableUpdate(null)
                        prefsRepo.savePendingUpdateDownload(null)
                        prefsRepo.updateSettings { it.copy(lastUpdateCheckMs = System.currentTimeMillis()) }
                        withContext(Dispatchers.IO) {
                            UpdateCheckerService.cleanupOldUpdates(
                                context = getApplication(),
                                keepFilePath = null,
                                maxAgeDays = 0L
                            )
                        }
                        lastUpdateCheckAttempt = null
                        _appUpdateState.value = AppUpdateUiState.NotAvailable(result.message)
                    }
                    is UpdateCheckResult.Error -> {
                        _appUpdateState.value = AppUpdateUiState.Error(
                            message = result.message,
                            kind = result.kind,
                            howToFix = errorGuidanceFor(result.kind)
                        )
                    }
                }
            }.onFailure {
                _appUpdateState.value = AppUpdateUiState.Error(
                    message = "Unable to check for updates. Check your internet connection.",
                    kind = UpdateErrorKind.OFFLINE,
                    howToFix = errorGuidanceFor(UpdateErrorKind.OFFLINE)
                )
            }
        }
    }

    private fun UpdateCheckResult.Available.toUiAvailable(): AppUpdateUiState.Available {
        return AppUpdateUiState.Available(
            latestVersion = latestVersion,
            releaseUrl = releaseUrl,
            apkDownloadUrl = apkDownloadUrl,
            apkFileName = apkFileName,
            apkSizeBytes = apkSizeBytes,
            releaseNotes = releaseNotes,
            versionCode = versionCode,
            sha256 = sha256,
            minAndroid = minAndroid,
            releaseDate = releaseDate,
            mandatory = mandatory
        )
    }

    private fun errorGuidanceFor(kind: UpdateErrorKind): String = when (kind) {
        UpdateErrorKind.OFFLINE -> "Connect to Wi-Fi or mobile data and tap Retry."
        UpdateErrorKind.RATE_LIMITED -> "GitHub limits anonymous checks. Wait a few minutes and tap Retry."
        UpdateErrorKind.INSUFFICIENT_STORAGE -> "Free up at least 2x the update file size on your device and tap Retry."
        UpdateErrorKind.CORRUPTED_DOWNLOAD -> "The partial file was removed for safety. Tap Retry to download a clean copy."
        UpdateErrorKind.PERMISSION_NEEDED -> "Allow Paperly to install updates in Android Settings, then return to auto-continue."
        UpdateErrorKind.SIGNATURE_MISMATCH -> "Uninstall Paperly once, then install this version. Future updates will install normally."
        UpdateErrorKind.SERVER_ERROR, UpdateErrorKind.NETWORK_OR_UNKNOWN -> "Try again in a moment or open the GitHub Releases page."
    }

    fun dismissWifiDownloadPrompt() {
        _pendingWifiPrompt.value = null
        _pendingResumeWifiPrompt.value = false
    }

    fun openSignatureMismatchDialog(apkFile: File, message: String) {
        _signatureMismatchPrompt.value = apkFile to message
    }

    fun dismissSignatureMismatchDialog() {
        _signatureMismatchPrompt.value = null
    }

    fun dismissAvailableUpdate() {
        val current = _appUpdateState.value
        if (current is AppUpdateUiState.Available && !current.mandatory) {
            _appUpdateState.value = AppUpdateUiState.Idle
        }
    }

    fun downloadAndPrepareAppUpdate(
        available: AppUpdateUiState.Available,
        allowMeteredBypass: Boolean = false,
        onFallbackOpenReleaseUrl: (String) -> Unit = {},
        onReadyToInstall: (apkFile: File, compatibilityWarning: String?, isSignatureMismatch: Boolean) -> Unit = { _, _, _ -> }
    ) {
        val apkUrl = available.apkDownloadUrl
        if (apkUrl.isNullOrBlank()) {
            onFallbackOpenReleaseUrl(available.releaseUrl)
            return
        }

        val app = getApplication<Application>()
        if (!UpdateCheckerService.isOnline(app)) {
            _appUpdateState.value = AppUpdateUiState.Error(
                message = "You're offline. Updates need internet once.",
                kind = UpdateErrorKind.OFFLINE,
                howToFix = errorGuidanceFor(UpdateErrorKind.OFFLINE)
            )
            return
        }

        if (settings.value.downloadUpdatesOnWifiOnly && !allowMeteredBypass && UpdateCheckerService.isMeteredConnection(app)) {
            lastUpdateCheckAttempt = available
            _pendingWifiPrompt.value = available
            _pendingResumeWifiPrompt.value = false
            return
        }

        _pendingWifiPrompt.value = null
        _pendingResumeWifiPrompt.value = false

        val updatesDir = UpdateCheckerService.resolveUpdatesDirectory(app)
        if (!UpdateCheckerService.hasEnoughStorageForApk(updatesDir, available.apkSizeBytes ?: -1L)) {
            _appUpdateState.value = AppUpdateUiState.Error(
                message = "Not enough free storage space for this update (needs at least 2x APK size).",
                kind = UpdateErrorKind.INSUFFICIENT_STORAGE,
                howToFix = errorGuidanceFor(UpdateErrorKind.INSUFFICIENT_STORAGE)
            )
            return
        }

        val safeName = (available.apkFileName ?: "paperly-${available.latestVersion}.apk")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
        val destFile = File(updatesDir, safeName)

        launchResumableDownloadJob(
            latestVersion = available.latestVersion,
            releaseUrl = available.releaseUrl,
            apkUrl = apkUrl,
            apkFileName = safeName,
            destFile = destFile,
            expectedSizeBytes = available.apkSizeBytes ?: -1L,
            sha256 = available.sha256,
            versionCode = available.versionCode ?: 0,
            releaseNotes = available.releaseNotes,
            releaseDate = available.releaseDate,
            mandatory = available.mandatory,
            onReadyToInstall = onReadyToInstall
        )
    }

    fun resumePausedUpdateDownload(
        allowMeteredBypass: Boolean = false,
        onReadyToInstall: (apkFile: File, compatibilityWarning: String?, isSignatureMismatch: Boolean) -> Unit = { _, _, _ -> }
    ) {
        val current = _appUpdateState.value as? AppUpdateUiState.Downloading ?: return
        val app = getApplication<Application>()
        if (!UpdateCheckerService.isOnline(app)) {
            _appUpdateState.value = AppUpdateUiState.Error(
                message = "You're offline. Connect to internet and tap Retry to resume.",
                kind = UpdateErrorKind.OFFLINE,
                howToFix = errorGuidanceFor(UpdateErrorKind.OFFLINE)
            )
            return
        }
        if (settings.value.downloadUpdatesOnWifiOnly && !allowMeteredBypass && UpdateCheckerService.isMeteredConnection(app)) {
            _pendingResumeWifiPrompt.value = true
            _pendingWifiPrompt.value = null
            return
        }
        _pendingResumeWifiPrompt.value = false
        _pendingWifiPrompt.value = null

        viewModelScope.launch {
            val pending = prefsRepo.getPendingUpdateDownload()
            val updatesDir = UpdateCheckerService.resolveUpdatesDirectory(app)
            val safeName = current.apkFileName.ifBlank { pending?.apkFileName ?: "paperly-${current.latestVersion}.apk" }
            val destFile = pending?.destPath?.let { File(it) } ?: File(updatesDir, safeName)
            val apkUrl = current.apkDownloadUrl.ifBlank { pending?.apkUrl.orEmpty() }
            if (apkUrl.isBlank()) {
                checkForAppUpdates()
                return@launch
            }
            launchResumableDownloadJob(
                latestVersion = current.latestVersion,
                releaseUrl = current.releaseUrl.ifBlank { pending?.releaseUrl.orEmpty() },
                apkUrl = apkUrl,
                apkFileName = safeName,
                destFile = destFile,
                expectedSizeBytes = current.totalBytes.takeIf { it > 0L } ?: (pending?.totalBytes ?: -1L),
                sha256 = current.sha256 ?: pending?.sha256,
                versionCode = current.versionCode ?: (pending?.versionCode ?: 0),
                releaseNotes = current.releaseNotes.ifBlank { pending?.releaseNotes.orEmpty() },
                releaseDate = current.releaseDate.ifBlank { pending?.releaseDate.orEmpty() },
                mandatory = current.mandatory,
                onReadyToInstall = onReadyToInstall
            )
        }
    }

    private fun launchResumableDownloadJob(
        latestVersion: String,
        releaseUrl: String,
        apkUrl: String,
        apkFileName: String,
        destFile: File,
        expectedSizeBytes: Long,
        sha256: String?,
        versionCode: Int,
        releaseNotes: String,
        releaseDate: String,
        mandatory: Boolean,
        onReadyToInstall: (apkFile: File, compatibilityWarning: String?, isSignatureMismatch: Boolean) -> Unit
    ) {
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            prefsRepo.savePendingUpdateDownload(
                PendingUpdateDownload(
                    versionName = latestVersion,
                    versionCode = versionCode,
                    releaseUrl = releaseUrl,
                    apkUrl = apkUrl,
                    apkFileName = apkFileName,
                    destPath = destFile.absolutePath,
                    sha256 = sha256.orEmpty(),
                    totalBytes = expectedSizeBytes,
                    releaseNotes = releaseNotes,
                    releaseDate = releaseDate,
                    mandatory = mandatory
                )
            )

            val initialDownloaded = File("${destFile.absolutePath}.part").takeIf { it.exists() }?.length() ?: 0L
            _appUpdateState.value = AppUpdateUiState.Downloading(
                latestVersion = latestVersion,
                releaseUrl = releaseUrl,
                apkDownloadUrl = apkUrl,
                apkFileName = apkFileName,
                downloadedBytes = initialDownloaded,
                totalBytes = expectedSizeBytes,
                speedBytesPerSec = 0L,
                isPaused = false,
                isResumable = true,
                releaseNotes = releaseNotes,
                versionCode = versionCode.takeIf { it > 0 },
                sha256 = sha256,
                releaseDate = releaseDate,
                mandatory = mandatory
            )

            runCatching {
                UpdateCheckerService.downloadApkResumable(
                    apkUrl = apkUrl,
                    destFile = destFile,
                    expectedSizeBytes = expectedSizeBytes.takeIf { it > 0L },
                    expectedSha256 = sha256,
                    allowResume = true
                ) { downloaded, total, speed ->
                    _appUpdateState.value = AppUpdateUiState.Downloading(
                        latestVersion = latestVersion,
                        releaseUrl = releaseUrl,
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkFileName,
                        downloadedBytes = downloaded,
                        totalBytes = total,
                        speedBytesPerSec = speed,
                        isPaused = false,
                        isResumable = true,
                        releaseNotes = releaseNotes,
                        versionCode = versionCode.takeIf { it > 0 },
                        sha256 = sha256,
                        releaseDate = releaseDate,
                        mandatory = mandatory
                    )
                }
            }.onSuccess { apkFile ->
                val compat = UpdateCheckerService.inspectApkCompatibility(getApplication(), apkFile)
                if (compat is ApkCompatibilityResult.AlreadyCurrentOrOlder) {
                    withContext(Dispatchers.IO) { runCatching { apkFile.delete() } }
                    prefsRepo.clearUpdateCacheAndPending()
                    val installed = AppUpdaterInstaller.getInstalledVersion(getApplication())
                    val cleanVer = installed.versionName.trim().removePrefix("v").removePrefix("V")
                    _appUpdateState.value = AppUpdateUiState.NotAvailable("You have the latest version (v$cleanVer)")
                    return@onSuccess
                }
                val warning = compatibilityWarningText(compat)
                val isSigMismatch = compat is ApkCompatibilityResult.SignatureMismatch
                _appUpdateState.value = AppUpdateUiState.ReadyToInstall(
                    latestVersion = latestVersion,
                    releaseUrl = releaseUrl,
                    apkFile = apkFile,
                    compatibilityWarning = warning,
                    isSignatureMismatch = isSigMismatch,
                    releaseNotes = releaseNotes,
                    verifiedSha256 = !sha256.isNullOrBlank(),
                    versionCode = versionCode.takeIf { it > 0 }
                )
                if (isSigMismatch && warning != null) {
                    _signatureMismatchPrompt.value = apkFile to warning
                }
                onReadyToInstall(apkFile, warning, isSigMismatch)
            }.onFailure { err ->
                if (err is CancellationException) {
                    // User tapped Pause — keep .part and switch state to paused cleanly
                    return@onFailure
                }
                val kind = when (err) {
                    is CorruptedDownloadException -> UpdateErrorKind.CORRUPTED_DOWNLOAD
                    is InsufficientStorageException -> UpdateErrorKind.INSUFFICIENT_STORAGE
                    is java.io.IOException -> UpdateErrorKind.OFFLINE
                    else -> UpdateErrorKind.NETWORK_OR_UNKNOWN
                }
                if (kind == UpdateErrorKind.CORRUPTED_DOWNLOAD) {
                    prefsRepo.savePendingUpdateDownload(null)
                }
                _appUpdateState.value = AppUpdateUiState.Error(
                    message = err.message ?: "Failed to download update APK.",
                    kind = kind,
                    howToFix = errorGuidanceFor(kind)
                )
            }
        }
    }

    fun pauseUpdateDownload() {
        val current = _appUpdateState.value as? AppUpdateUiState.Downloading ?: return
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _appUpdateState.value = current.copy(isPaused = true, speedBytesPerSec = 0L)
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        val current = _appUpdateState.value as? AppUpdateUiState.Downloading
        viewModelScope.launch {
            val pending = prefsRepo.getPendingUpdateDownload()
            withContext(Dispatchers.IO) {
                pending?.destPath?.let { path ->
                    runCatching { File(path).delete() }
                    runCatching { File("$path.part").delete() }
                }
                UpdateCheckerService.cleanupOldUpdates(getApplication(), keepFilePath = null, maxAgeDays = 0L)
            }
            prefsRepo.savePendingUpdateDownload(null)
            val fallbackAvailable = lastUpdateCheckAttempt ?: current?.let {
                AppUpdateUiState.Available(
                    latestVersion = it.latestVersion,
                    releaseUrl = it.releaseUrl,
                    apkDownloadUrl = it.apkDownloadUrl.ifBlank { null },
                    apkFileName = it.apkFileName.ifBlank { null },
                    apkSizeBytes = it.totalBytes.takeIf { b -> b > 0L },
                    releaseNotes = it.releaseNotes,
                    versionCode = it.versionCode,
                    sha256 = it.sha256,
                    releaseDate = it.releaseDate,
                    mandatory = it.mandatory
                )
            }
            _appUpdateState.value = fallbackAvailable ?: AppUpdateUiState.Idle
        }
    }

    fun queueInstallAfterPermissionGrant(apkFile: File) {
        pendingPermissionInstallApk = apkFile
    }

    fun onAppResumedForPendingUpdate() {
        val app = getApplication<Application>()
        val installed = AppUpdaterInstaller.getInstalledVersion(app)
        _installedVersionCode.value = installed.versionCode
        val currentState = _appUpdateState.value
        val stateRemoteCode = when (currentState) {
            is AppUpdateUiState.Available -> currentState.versionCode
            is AppUpdateUiState.Downloading -> currentState.versionCode
            is AppUpdateUiState.ReadyToInstall -> currentState.versionCode
            is AppUpdateUiState.InstalledDone -> currentState.versionCode
            else -> null
        }
        val effectiveRemoteCode = maxOf(stateRemoteCode ?: 0, updateState.value.remoteVersionCode)
        if (effectiveRemoteCode > 0 && effectiveRemoteCode <= installed.versionCode) {
            pendingPermissionInstallApk = null
            lastUpdateCheckAttempt = null
            val cleanVer = installed.versionName.trim().removePrefix("v").removePrefix("V")
            _appUpdateState.value = AppUpdateUiState.NotAvailable("You have the latest version (v$cleanVer)")
            viewModelScope.launch {
                prefsRepo.clearUpdateCacheAndPending()
                withContext(Dispatchers.IO) {
                    UpdateCheckerService.cleanupOldUpdates(app, keepFilePath = null, maxAgeDays = 0L)
                }
            }
            return
        }

        val queued = pendingPermissionInstallApk ?: return
        if (AppUpdaterInstaller.canInstallPackages(app)) {
            pendingPermissionInstallApk = null
            installVerifiedApkInPlace(queued)
        }
    }

    fun installVerifiedApkInPlace(
        apkFile: File,
        onNeedInstallPermission: (File) -> Unit = {}
    ) {
        val app = getApplication<Application>()
        val compat = UpdateCheckerService.inspectApkCompatibility(app, apkFile)
        if (compat is ApkCompatibilityResult.SignatureMismatch) {
            _signatureMismatchPrompt.value = apkFile to compat.message
            return
        }
        if (compat is ApkCompatibilityResult.AlreadyCurrentOrOlder) {
            runCatching { apkFile.delete() }
            val installed = AppUpdaterInstaller.getInstalledVersion(app)
            val cleanVer = installed.versionName.trim().removePrefix("v").removePrefix("V")
            _appUpdateState.value = AppUpdateUiState.NotAvailable("You have the latest version (v$cleanVer)")
            viewModelScope.launch { prefsRepo.clearUpdateCacheAndPending() }
            return
        }
        if (compat is ApkCompatibilityResult.PackageMismatch) {
            _appUpdateState.value = AppUpdateUiState.Error(
                message = "Package ID mismatch (${compat.archivePackageName}). Cannot update Paperly in-place.",
                kind = UpdateErrorKind.SIGNATURE_MISMATCH,
                howToFix = errorGuidanceFor(UpdateErrorKind.SIGNATURE_MISMATCH)
            )
            return
        }
        if (compat is ApkCompatibilityResult.InvalidApk) {
            _appUpdateState.value = AppUpdateUiState.Error(
                message = compat.message,
                kind = UpdateErrorKind.CORRUPTED_DOWNLOAD,
                howToFix = errorGuidanceFor(UpdateErrorKind.CORRUPTED_DOWNLOAD)
            )
            return
        }
        if (!AppUpdaterInstaller.canInstallPackages(app)) {
            pendingPermissionInstallApk = apkFile
            onNeedInstallPermission(apkFile)
            return
        }

        val ready = _appUpdateState.value as? AppUpdateUiState.ReadyToInstall
        val ver = ready?.latestVersion
            ?: AppUpdaterInstaller.getInstalledVersion(app).versionName
        _appUpdateState.value = AppUpdateUiState.Installing(
            latestVersion = ver,
            apkFile = apkFile,
            versionCode = ready?.versionCode
        )
        viewModelScope.launch {
            AppUpdaterInstaller.installApk(app, apkFile).onFailure { err ->
                _appUpdateState.value = AppUpdateUiState.Error(
                    message = err.message ?: "Unable to start Android package installer.",
                    kind = UpdateErrorKind.PERMISSION_NEEDED,
                    howToFix = errorGuidanceFor(UpdateErrorKind.PERMISSION_NEEDED)
                )
            }
        }
    }
}
