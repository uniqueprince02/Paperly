package com.example

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.model.DocType
import com.example.composer.ui.PageComposerScreen
import com.example.scanner.ui.DocumentScannerScreen
import com.example.service.AppUpdaterInstaller
import com.example.service.ExternalBackAction
import com.example.service.IncomingIntentParser
import com.example.service.InstallStatusEvent
import com.example.ui.components.AppMessage
import com.example.ui.components.AppMessageHost
import com.example.ui.components.FileOptionsHost
import com.example.ui.components.FileOptionsTarget
import com.example.ui.components.MessageType
import com.example.ui.components.OnboardingTourDialog
import com.example.ui.components.PaperlySplashScreen
import com.example.ui.components.ProgressOverlayDialog
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.components.SaveFileBottomSheet
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.viewmodel.MainNavEvent
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.RenameTargetInfo
import com.example.ui.navigation.DocxWorkspaceRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.ImageWorkspaceRoute
import com.example.ui.navigation.PageComposerRoute
import com.example.ui.navigation.PdfWorkspaceRoute
import com.example.ui.navigation.PptTemplatesRoute
import com.example.ui.navigation.PptxWorkspaceRoute
import com.example.ui.navigation.ScannerRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.SpreadsheetWorkspaceRoute
import com.example.ui.navigation.TextCodeWorkspaceRoute
import com.example.ui.navigation.ToolsHubRoute
import com.example.ui.screens.DocxWorkspaceScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageWorkspaceScreen
import com.example.ui.screens.PdfWorkspaceScreen
import com.example.ui.screens.PptxWorkspaceScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SpreadsheetWorkspaceScreen
import com.example.ui.screens.TextCodeWorkspaceScreen
import com.example.ui.screens.ToolsHubScreen
import com.example.ui.screens.pptx.PptCreatorScreen
import com.example.ui.theme.PaperlyTheme
import com.example.widget.PaperlyWidgetActions

class MainActivity : ComponentActivity() {

    private val mainVm: MainViewModel by viewModels()
    private var isCurrentlyOnHome: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyPaperlyTaskDescription()

        val isWidgetLaunch = PaperlyWidgetActions.isWidgetIntent(intent)
        val initialExternalLaunch = !isWidgetLaunch && IncomingIntentParser.isExternalDocumentIntent(intent)
        if (savedInstanceState == null) {
            when {
                initialExternalLaunch -> {
                    mainVm.handleIncomingIntent(intent, isWarmNewIntent = false)
                }
                isWidgetLaunch -> {
                    mainVm.markLaunchSplashCompleted()
                    mainVm.handleWidgetIntent(intent, isWarmNewIntent = false)
                }
            }
        } else {
            val wasInExternalRoot = savedInstanceState.getBoolean(KEY_WAS_IN_EXTERNAL_ROOT, false)
            val coldIntentConsumed = savedInstanceState.getBoolean(KEY_COLD_INTENT_CONSUMED, false)
            if (wasInExternalRoot || coldIntentConsumed || isWidgetLaunch) {
                mainVm.markLaunchSplashCompleted()
            }
            if (wasInExternalRoot && initialExternalLaunch && mainVm.activeSession.value == null) {
                mainVm.handleIncomingIntent(intent, isWarmNewIntent = false)
            }
        }

        setContent {
            PaperlyRootApp(
                mainVm = mainVm,
                launchedFromExternalIntent = initialExternalLaunch,
                onHomeVisibilityChanged = { isHome -> isCurrentlyOnHome = isHome }
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val isExternalRoot = mainVm.openedExternally.value && !isCurrentlyOnHome
        val coldConsumed = (!PaperlyWidgetActions.isWidgetIntent(intent) &&
            IncomingIntentParser.isExternalDocumentIntent(intent)) ||
            mainVm.openedExternally.value
        outState.putBoolean(KEY_WAS_IN_EXTERNAL_ROOT, isExternalRoot)
        outState.putBoolean(KEY_COLD_INTENT_CONSUMED, coldConsumed)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (IncomingIntentParser.shouldIgnoreHistoryLaunch(intent.flags)) return
        setIntent(intent)
        mainVm.markLaunchSplashCompleted()
        if (PaperlyWidgetActions.isWidgetIntent(intent)) {
            mainVm.handleWidgetIntent(intent, isWarmNewIntent = true)
        } else {
            mainVm.handleIncomingIntent(
                intent = intent,
                isWarmNewIntent = true,
                isCurrentlyOnHome = isCurrentlyOnHome
            )
        }
    }

    private fun applyPaperlyTaskDescription() {
        runCatching {
            val label = getString(R.string.app_name)
            val description = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    ActivityManager.TaskDescription.Builder()
                        .setLabel(label)
                        .setIcon(R.mipmap.ic_launcher)
                        .setPrimaryColor(BRAND_ACCENT_COLOR)
                        .build()
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                    @Suppress("DEPRECATION")
                    ActivityManager.TaskDescription(
                        label,
                        R.mipmap.ic_launcher,
                        BRAND_ACCENT_COLOR
                    )
                }
                else -> {
                    val iconBitmap = BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
                    @Suppress("DEPRECATION")
                    ActivityManager.TaskDescription(
                        label,
                        iconBitmap,
                        BRAND_ACCENT_COLOR
                    )
                }
            }
            setTaskDescription(description)
        }
    }

    companion object {
        private const val KEY_WAS_IN_EXTERNAL_ROOT = "paperly_was_in_external_root"
        private const val KEY_COLD_INTENT_CONSUMED = "paperly_cold_intent_consumed"
        private const val BRAND_ACCENT_COLOR = 0xFFC4501B.toInt()
    }
}

@Composable
fun PaperlyRootApp(
    mainVm: MainViewModel,
    launchedFromExternalIntent: Boolean = false,
    onHomeVisibilityChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val recentFiles by mainVm.recentFiles.collectAsStateWithLifecycle()
    val progress by mainVm.progress.collectAsStateWithLifecycle()
    val pendingSaveSheet by mainVm.pendingSaveSheet.collectAsStateWithLifecycle()
    val safSaveTrigger by mainVm.safSaveTrigger.collectAsStateWithLifecycle()

    val storageGranted by mainVm.storagePermissionGranted.collectAsStateWithLifecycle()
    val deviceDocuments by mainVm.deviceDocuments.collectAsStateWithLifecycle()
    val docPageCounts by mainVm.docPageCounts.collectAsStateWithLifecycle()
    val isScanningDocs by mainVm.isScanningDocs.collectAsStateWithLifecycle()
    val docFilterCategory by mainVm.docFilterCategory.collectAsStateWithLifecycle()
    val docSearchQuery by mainVm.docSearchQuery.collectAsStateWithLifecycle()
    val favoriteDocIds by mainVm.favoriteDocIds.collectAsStateWithLifecycle()
    val updateState by mainVm.updateState.collectAsStateWithLifecycle()
    val showSettingsUpdateDot by mainVm.showSettingsUpdateDot.collectAsStateWithLifecycle()
    val pinnedQuickToolIds by mainVm.pinnedQuickToolIds.collectAsStateWithLifecycle()
    val hasSeenTour by mainVm.hasSeenOnboardingTour.collectAsStateWithLifecycle()
    val openedExternally by mainVm.openedExternally.collectAsStateWithLifecycle()
    val isResolvingColdIntent by mainVm.isResolvingColdIntent.collectAsStateWithLifecycle()
    val coldStartRoute by mainVm.coldStartRoute.collectAsStateWithLifecycle()
    val isViewingProtectedPdf by mainVm.isViewingProtectedPdf.collectAsStateWithLifecycle()

    val shouldSecureScreen = isViewingProtectedPdf && settings.hideProtectedPdfsInRecentsAndScreenshots
    DisposableEffect(activity, shouldSecureScreen) {
        val win = activity?.window
        if (win != null) {
            if (shouldSecureScreen) {
                win.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        onDispose { }
    }

    val navController = rememberNavController()
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    var activeRenameTarget by remember { mutableStateOf<RenameTargetInfo?>(null) }
    var activeOptionsTarget by remember { mutableStateOf<FileOptionsTarget?>(null) }
    var activePdfTabCallback by remember { mutableStateOf<((com.example.model.PdfWorkspaceTab) -> Unit)?>(null) }
    var switchedToHomeFromExternal by rememberSaveable { mutableStateOf(false) }

    val dest = currentBackStackEntry?.destination
    val isOnHomeRoute = dest?.hasRoute<HomeRoute>() == true
    LaunchedEffect(isOnHomeRoute) {
        onHomeVisibilityChanged(isOnHomeRoute)
    }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        mainVm.refreshStorageAndScan()
        if (!granted) {
            mainVm.showToast("Storage permission denied. You can still open files with Open File.", MessageType.ERROR)
        }
    }

    val allFilesSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        mainVm.refreshStorageAndScan()
    }

    val requestStoragePermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            runCatching {
                allFilesSettingsLauncher.launch(appIntent)
            }.onFailure {
                val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                allFilesSettingsLauncher.launch(fallback)
            }
        } else {
            legacyStorageLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    var mountAppUi by remember { mutableStateOf(mainVm.splashCompletedThisProcess) }
    var showSplashOverlay by remember { mutableStateOf(!mainVm.splashCompletedThisProcess) }
    var askedInitialPermission by rememberSaveable { mutableStateOf(false) }
    var showStoragePromptDialog by rememberSaveable { mutableStateOf(false) }
    val suppressExternalOnboarding = openedExternally || (launchedFromExternalIntent && !switchedToHomeFromExternal)

    LaunchedEffect(storageGranted, suppressExternalOnboarding, hasSeenTour, showSplashOverlay) {
        if (!showSplashOverlay && !suppressExternalOnboarding && hasSeenTour == true && !storageGranted && !askedInitialPermission) {
            askedInitialPermission = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                showStoragePromptDialog = true
            } else {
                legacyStorageLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                mainVm.refreshStorageAndScan()
                mainVm.onAppForegrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        AppUpdaterInstaller.installEvents.collect { event ->
            if (event is InstallStatusEvent.UserConfirmationNeeded) {
                runCatching {
                    context.startActivity(event.confirmIntent)
                }.onFailure {
                    mainVm.showToast("Unable to launch Android installer prompt.", MessageType.ERROR)
                }
            }
        }
    }

    val openSinglePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            mainVm.openSingleUri(uri)
        }
    }

    val openMultiplePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            mainVm.openMultipleUris(uris)
        }
    }

    val pickImagesForPdf = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            mainVm.addImagesForPdf(uris)
            navController.navigate(ToolsHubRoute("IMAGES_TO_PDF"))
        }
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        mainVm.completeSaveAs(uri)
    }

    val pinnedPdfToExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            mainVm.convertPdfToExcel(uri) { file, name, _, type ->
                if (type != null) mainVm.openGeneratedFileInWorkspace(file, name, type)
            }
        }
    }

    val pinnedExcelToPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            mainVm.convertExcelToPdf(uri) { file, name, _, type ->
                if (type != null) mainVm.openGeneratedFileInWorkspace(file, name, type)
            }
        }
    }

    val pinnedPdfToWordLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            mainVm.convertPdfToWord(uri) { file, name, _, type ->
                if (type != null) mainVm.openGeneratedFileInWorkspace(file, name, type)
            }
        }
    }

    val pinnedWordToPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            mainVm.convertWordToPdf(uri) { file, name, _, type ->
                if (type != null) mainVm.openGeneratedFileInWorkspace(file, name, type)
            }
        }
    }

    LaunchedEffect(safSaveTrigger) {
        val pending = safSaveTrigger ?: return@LaunchedEffect
        saveDocumentLauncher.launch(pending.suggestedName)
    }

    LaunchedEffect(Unit) {
        mainVm.toastEvents.collect { event ->
            if (event.type == MessageType.TOGGLE) return@collect
            when {
                event.renameTarget != null -> {
                    val renameTarget = event.renameTarget
                    AppMessage.show(
                        type = MessageType.ACTION,
                        text = event.message,
                        actionLabel = event.actionLabel ?: "Rename",
                        onAction = { activeRenameTarget = renameTarget }
                    )
                }
                event.undoDeleteBatchId != null -> {
                    val batchId = event.undoDeleteBatchId
                    AppMessage.show(
                        type = MessageType.ACTION,
                        text = event.message,
                        actionLabel = event.actionLabel ?: "Undo",
                        onAction = { mainVm.undoDeleteBatch(batchId) }
                    )
                }
                else -> {
                    AppMessage.show(
                        type = event.type,
                        text = event.message,
                        actionLabel = event.actionLabel
                    )
                }
            }
        }
    }

    LaunchedEffect(mountAppUi, isResolvingColdIntent) {
        if (!mountAppUi || isResolvingColdIntent) return@LaunchedEffect
        mainVm.navEvents.collect { event ->
            when (event) {
                is MainNavEvent.OpenWorkspace -> {
                    activeOptionsTarget = null
                    activeRenameTarget = null
                    val destRoute = when (event.docType) {
                        DocType.PDF -> PdfWorkspaceRoute
                        DocType.DOCX -> DocxWorkspaceRoute
                        DocType.XLSX, DocType.CSV -> SpreadsheetWorkspaceRoute
                        DocType.PPTX -> PptxWorkspaceRoute
                        DocType.TXT, DocType.MD, DocType.JSON, DocType.HTML -> TextCodeWorkspaceRoute
                        DocType.IMAGE -> ImageWorkspaceRoute
                        DocType.UNSUPPORTED -> HomeRoute
                    }
                    navController.navigate(destRoute)
                }
                is MainNavEvent.OpenTools -> {
                    activeOptionsTarget = null
                    activeRenameTarget = null
                    navController.popBackStack(HomeRoute, inclusive = false)
                    navController.navigate(ToolsHubRoute(event.tool)) { launchSingleTop = true }
                }
                MainNavEvent.OpenPageComposer -> {
                    activeOptionsTarget = null
                    activeRenameTarget = null
                    navController.popBackStack(HomeRoute, inclusive = false)
                    navController.navigate(PageComposerRoute) { launchSingleTop = true }
                }
                MainNavEvent.OpenHome -> {
                    activeOptionsTarget = null
                    activeRenameTarget = null
                    navController.popBackStack(HomeRoute, inclusive = false)
                }
                MainNavEvent.OpenScanner -> {
                    activeOptionsTarget = null
                    activeRenameTarget = null
                    navController.popBackStack(HomeRoute, inclusive = false)
                    navController.navigate(ScannerRoute()) { launchSingleTop = true }
                }
                is MainNavEvent.OpenPptTemplates -> {
                    activeOptionsTarget = null
                    activeRenameTarget = null
                    navController.popBackStack(HomeRoute, inclusive = false)
                    navController.navigate(PptTemplatesRoute(openGalleryImmediately = event.openGalleryImmediately)) {
                        launchSingleTop = true
                    }
                }
                MainNavEvent.LaunchSingleFilePicker -> {
                    activeOptionsTarget = null
                    activeRenameTarget = null
                    navController.popBackStack(HomeRoute, inclusive = false)
                    openSinglePicker.launch(arrayOf("*/*"))
                }
            }
        }
    }

    val onWorkspaceNavigateBack: () -> Unit = {
        val hasPrev = navController.previousBackStackEntry != null
        mainVm.popOrClearSessionOnBack()
        when (IncomingIntentParser.resolveExternalBackAction(hasPrev, openedExternally)) {
            ExternalBackAction.POP_BACK_STACK -> {
                navController.popBackStack()
            }
            ExternalBackAction.FINISH_EXTERNAL_TASK -> {
                activity?.finish()
            }
            ExternalBackAction.NAVIGATE_HOME -> {
                navController.navigate(HomeRoute) {
                    popUpTo(navController.graph.id) { inclusive = true }
                }
            }
        }
    }

    val onOpenPaperlyHome: () -> Unit = {
        switchedToHomeFromExternal = true
        mainVm.switchFromExternalToHome()
        navController.navigate(HomeRoute) {
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }

    PaperlyTheme(
        themeMode = settings.themeMode,
        dynamicColor = settings.useDynamicColor
    ) {
        val isDark = isPaperlyDarkTheme(settings.themeMode)
        val a11y = rememberGlassAccessibilityPrefs()

        val showTourModal = !showSplashOverlay && !suppressExternalOnboarding && hasSeenTour == false
        if (showTourModal) {
            OnboardingTourDialog(
                isDark = isDark,
                reduceTransparency = a11y.reduceTransparency,
                onSkip = { mainVm.completeOnboardingTour() },
                onFinish = { mainVm.completeOnboardingTour() }
            )
        }

        if (!showSplashOverlay && showStoragePromptDialog && !storageGranted && hasSeenTour == true) {
            AlertDialog(
                onDismissRequest = { showStoragePromptDialog = false },
                title = { Text("Allow Device Storage Access") },
                text = {
                    Text("Paperly needs storage access to scan and list all PDF, DOCX, XLSX, PPTX, TXT, and other documents stored on your device.")
                },
                confirmButton = {
                    Button(onClick = {
                        showStoragePromptDialog = false
                        requestStoragePermission()
                    }) {
                        Text("Allow")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showStoragePromptDialog = false }) {
                        Text("Not Now")
                    }
                }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (showTourModal) Modifier.blur(24.dp) else Modifier)
        ) {
            if (mountAppUi && !isResolvingColdIntent) {
                val initialStartDestination = remember { coldStartRoute ?: HomeRoute }
                NavHost(
                    navController = navController,
                    startDestination = initialStartDestination
                ) {
                composable<HomeRoute> {
                        val canShowUpdateBubble = !showSplashOverlay &&
                            !showTourModal &&
                            !showStoragePromptDialog &&
                            !isResolvingColdIntent &&
                            isOnHomeRoute &&
                            activeOptionsTarget == null &&
                            activeRenameTarget == null &&
                            pendingSaveSheet == null
                        HomeScreen(
                            settings = settings,
                            recentFiles = recentFiles,
                            storagePermissionGranted = storageGranted,
                            isScanningDocs = isScanningDocs,
                            deviceDocuments = deviceDocuments,
                            docPageCounts = docPageCounts,
                            favoriteDocIds = favoriteDocIds,
                            docFilterCategory = docFilterCategory,
                            docSearchQuery = docSearchQuery,
                            onRequestStoragePermission = requestStoragePermission,
                            onRefreshDocuments = { mainVm.refreshStorageAndScan() },
                            onSelectDocFilter = { mainVm.setDocFilterCategory(it) },
                            onDocSearchChange = { mainVm.setDocSearchQuery(it) },
                            onOpenDeviceDocument = { mainVm.openDeviceDocument(it) },
                            onToggleFavoriteDocument = { mainVm.toggleFavoriteDocument(it) },
                            onRenameDeviceDocument = { doc ->
                                activeRenameTarget = RenameTargetInfo(
                                    currentName = doc.name,
                                    filePath = doc.path,
                                    uriString = Uri.fromFile(java.io.File(doc.path)).toString(),
                                    recentSizeBytes = doc.sizeBytes
                                )
                            },
                            onRenameRecentFile = { item ->
                                val parsed = runCatching { Uri.parse(item.uriString) }.getOrNull()
                                activeRenameTarget = RenameTargetInfo(
                                    currentName = item.name,
                                    filePath = if (parsed?.scheme == "file") parsed.path else null,
                                    uriString = item.uriString.ifBlank { null },
                                    recentSizeBytes = item.sizeBytes
                                )
                            },
                            onShareDeviceDocument = { doc -> mainVm.shareDeviceDocuments(listOf(doc)) },
                            onShareRecentFile = { item -> mainVm.shareRecentFile(item) },
                            onShareSelectedDocuments = { mainVm.shareDeviceDocuments(it) },
                            onDeleteSelectedDocuments = { docs, onDone ->
                                mainVm.deleteDeviceDocuments(docs, onDone)
                            },
                            onOpenSingleFile = { openSinglePicker.launch(arrayOf("*/*")) },
                            onOpenMultipleFiles = { openMultiplePicker.launch(arrayOf("*/*")) },
                            onPickImagesForPdf = {
                                pickImagesForPdf.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onNewDocument = { mainVm.createNewDocx() },
                            onNewTextFile = { mainVm.createNewTextFile() },
                            onNewPresentation = { navController.navigate(PptTemplatesRoute(openGalleryImmediately = false)) },
                            onOpenRecent = { item ->
                                val parsed = runCatching { Uri.parse(item.uriString) }.getOrNull()
                                if (parsed != null && item.uriString.isNotBlank()) {
                                    mainVm.openSingleUri(parsed)
                                } else {
                                    mainVm.showToast("Select ${item.name} again to grant file access.")
                                    openSinglePicker.launch(arrayOf("*/*"))
                                }
                            },
                            onClearRecents = { mainVm.clearRecentFiles() },
                            onOpenScanner = { navController.navigate(ScannerRoute()) },
                            onOpenToolsHub = { navController.navigate(ToolsHubRoute("QUICK_TOOLS")) },
                            onCycleTheme = { mainVm.cycleThemeMode() },
                            pinnedQuickToolIds = pinnedQuickToolIds,
                            onOpenPinnedTool = { toolId ->
                                when (toolId) {
                                    "NEW_SHEET" -> mainVm.createNewSpreadsheet()
                                    "NEW_PPT" -> navController.navigate(PptTemplatesRoute(openGalleryImmediately = false))
                                    "PPT_TEMPLATES" -> navController.navigate(PptTemplatesRoute(openGalleryImmediately = true))
                                    "PAGE_COMPOSER" -> navController.navigate(PageComposerRoute)
                                    "MERGE", "IMAGES_TO_PDF", "BATCH", "DIFF", "CONVERT", "UNLOCK_PDF", "PROTECT_PDF" -> {
                                        navController.navigate(ToolsHubRoute(toolId))
                                    }
                                    "OPEN_WORD", "OPEN_EXCEL", "OPEN_PPT" -> {
                                        openSinglePicker.launch(arrayOf("*/*"))
                                    }
                                    "CONVERT_PDF_XLSX" -> pinnedPdfToExcelLauncher.launch(arrayOf("application/pdf"))
                                    "CONVERT_XLSX_PDF" -> pinnedExcelToPdfLauncher.launch(arrayOf("*/*"))
                                    "CONVERT_PDF_DOCX" -> pinnedPdfToWordLauncher.launch(arrayOf("application/pdf"))
                                    "CONVERT_DOCX_PDF" -> pinnedWordToPdfLauncher.launch(arrayOf("*/*"))
                                    "SPLIT", "COMPRESS", "OCR", "SIGN" -> {
                                        openSinglePicker.launch(arrayOf("application/pdf", "image/*"))
                                    }
                                    else -> navController.navigate(ToolsHubRoute("QUICK_TOOLS"))
                                }
                            },
                            onTogglePinTool = { id, title -> mainVm.togglePinnedQuickTool(id, title) },
                            onToggleDocViewMode = { mainVm.toggleHomeDocViewMode() },
                            onChangeHomeSort = { field, asc -> mainVm.setHomeSort(field, asc) },
                            onOpenDeviceFileOptions = { doc ->
                                activePdfTabCallback = null
                                activeOptionsTarget = FileOptionsTarget(
                                    displayName = doc.name,
                                    docType = doc.docType,
                                    filePath = doc.path,
                                    uriString = Uri.fromFile(java.io.File(doc.path)).toString(),
                                    sizeBytes = doc.sizeBytes,
                                    lastModifiedMs = doc.lastModifiedMs,
                                    deviceDoc = doc
                                )
                            },
                            onOpenRecentFileOptions = { item ->
                                activePdfTabCallback = null
                                val parsed = runCatching { Uri.parse(item.uriString) }.getOrNull()
                                val path = if (parsed?.scheme == "file") parsed.path else null
                                activeOptionsTarget = FileOptionsTarget(
                                    displayName = item.name,
                                    docType = item.docType,
                                    filePath = path,
                                    uriString = item.uriString.ifBlank { null },
                                    sizeBytes = item.sizeBytes,
                                    lastModifiedMs = item.lastOpenedMs,
                                    recentItem = item
                                )
                            },
                            onMergeSelectedDocuments = { docs -> mainVm.openMergeWithDeviceDocs(docs) },
                            onCompressSelectedDocuments = { docs -> mainVm.compressDeviceDocuments(docs) },
                            onStarSelectedDocuments = { docs, starred ->
                                mainVm.setDocumentsFavorite(docs.map { it.id }.toSet(), starred)
                            },
                            showSettingsUpdateDot = showSettingsUpdateDot,
                            showUpdateBubble = canShowUpdateBubble && updateState.shouldShowHomeBubble,
                            onOpenSettingsFromBubble = {
                                mainVm.prepareOpenSettingsFromUpdateIndicator()
                                navController.navigate(SettingsRoute(scrollToUpdates = true))
                            },
                            onOpenSettings = {
                                val hasUpdate = updateState.showNotificationDot
                                mainVm.prepareOpenSettingsFromUpdateIndicator()
                                navController.navigate(SettingsRoute(scrollToUpdates = hasUpdate))
                            }
                        )
                }

                composable<PdfWorkspaceRoute> {
                    PdfWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = onWorkspaceNavigateBack,
                        onOpenFileOptions = { target, tabSelect ->
                            activePdfTabCallback = tabSelect
                            activeOptionsTarget = target
                        },
                        onOpenPaperlyHome = if (openedExternally) onOpenPaperlyHome else null
                    )
                }

                composable<DocxWorkspaceRoute> {
                    DocxWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = onWorkspaceNavigateBack,
                        onOpenPaperlyHome = if (openedExternally) onOpenPaperlyHome else null
                    )
                }

                composable<SpreadsheetWorkspaceRoute> {
                    SpreadsheetWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = onWorkspaceNavigateBack,
                        onOpenPaperlyHome = if (openedExternally) onOpenPaperlyHome else null
                    )
                }

                composable<PptxWorkspaceRoute> {
                    PptxWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = onWorkspaceNavigateBack,
                        onOpenFileOptions = { target ->
                            activeOptionsTarget = target
                        },
                        onOpenPaperlyHome = if (openedExternally) onOpenPaperlyHome else null
                    )
                }

                composable<TextCodeWorkspaceRoute> {
                    TextCodeWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = onWorkspaceNavigateBack,
                        onOpenPaperlyHome = if (openedExternally) onOpenPaperlyHome else null
                    )
                }

                composable<ImageWorkspaceRoute> {
                    ImageWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = onWorkspaceNavigateBack,
                        onOpenPaperlyHome = if (openedExternally) onOpenPaperlyHome else null
                    )
                }

                composable<ToolsHubRoute> { entry ->
                    val route = entry.toRoute<ToolsHubRoute>()
                    ToolsHubScreen(
                        initialTool = route.initialTool,
                        mainVm = mainVm,
                        onOpenSinglePicker = { openSinglePicker.launch(arrayOf("*/*")) },
                        onOpenPdfToolPicker = { _ ->
                            openSinglePicker.launch(arrayOf("application/pdf", "image/*"))
                        },
                        onOpenScannerFromImages = { navController.navigate(ScannerRoute(returnToImagesToPdf = true)) },
                        onOpenPageComposer = { navController.navigate(PageComposerRoute) },
                        onOpenPptCreator = { openGallery ->
                            navController.navigate(PptTemplatesRoute(openGalleryImmediately = openGallery))
                        },
                        onNavigateBack = onWorkspaceNavigateBack,
                        onOpenPaperlyHome = if (openedExternally) onOpenPaperlyHome else null
                    )
                }

                composable<PptTemplatesRoute> { entry ->
                    val route = entry.toRoute<PptTemplatesRoute>()
                    PptCreatorScreen(
                        mainVm = mainVm,
                        initialOpenGallery = route.openGalleryImmediately,
                        onNavigateBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(SettingsRoute()) },
                        onOpenFileOptions = { target ->
                            activePdfTabCallback = null
                            activeOptionsTarget = target
                        }
                    )
                }

                composable<PageComposerRoute> {
                    PageComposerScreen(
                        mainVm = mainVm,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<ScannerRoute>(
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None }
                ) { entry ->
                    val route = entry.toRoute<ScannerRoute>()
                    DocumentScannerScreen(
                        mainVm = mainVm,
                        returnToImagesToPdf = route.returnToImagesToPdf,
                        onExitToHome = { navController.popBackStack() },
                        onOpenPdfTool = { file, name, tab ->
                            navController.popBackStack()
                            mainVm.openGeneratedPdfInWorkspace(file, name, tab)
                        },
                        onOpenMergeTool = { file, name ->
                            navController.popBackStack()
                            mainVm.addGeneratedPdfToMerge(file, name)
                        },
                        onOpenImagesToPdfTool = { files ->
                            mainVm.appendImagesForPdf(files, fromScanner = true)
                            navController.popBackStack()
                            if (!route.returnToImagesToPdf) {
                                navController.navigate(ToolsHubRoute("IMAGES_TO_PDF"))
                            }
                        }
                    )
                }

                    composable<SettingsRoute> { entry ->
                        val route = entry.toRoute<SettingsRoute>()
                        SettingsScreen(
                            mainVm = mainVm,
                            scrollToUpdates = route.scrollToUpdates,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }
            }

            val messageBottomClearance = when {
                dest?.hasRoute<HomeRoute>() == true -> 98.dp
                dest?.hasRoute<PdfWorkspaceRoute>() == true ||
                    dest?.hasRoute<DocxWorkspaceRoute>() == true ||
                    dest?.hasRoute<SpreadsheetWorkspaceRoute>() == true ||
                    dest?.hasRoute<PptxWorkspaceRoute>() == true ||
                    dest?.hasRoute<ImageWorkspaceRoute>() == true ||
                    dest?.hasRoute<PageComposerRoute>() == true ||
                    dest?.hasRoute<ScannerRoute>() == true -> 92.dp
                else -> 20.dp
            }
            AppMessageHost(bottomClearance = messageBottomClearance)

            progress?.let { op ->
                ProgressOverlayDialog(
                    progress = op,
                    onCancel = { mainVm.cancelActiveTask() }
                )
            }

            pendingSaveSheet?.let { sheetExport ->
                val rawName = sheetExport.suggestedName
                val ext = rawName.substringAfterLast('.', sheetExport.file.extension.ifBlank { "pdf" })
                val baseName = if (rawName.endsWith(".$ext", ignoreCase = true)) {
                    rawName.dropLast(ext.length + 1)
                } else {
                    rawName
                }
                SaveFileBottomSheet(
                    file = sheetExport.file,
                    defaultBaseName = baseName,
                    extension = ext,
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency,
                    onConfirmSave = { finalName -> mainVm.confirmSaveSheet(finalName) },
                    onDismiss = { mainVm.dismissSaveSheet() }
                )
            }

            FileOptionsHost(
                target = activeOptionsTarget,
                favoriteDocIds = favoriteDocIds,
                mainVm = mainVm,
                isDark = isDark,
                reduceTransparency = a11y.reduceTransparency,
                reduceMotion = a11y.reduceMotion,
                showOpenPaperlyHome = openedExternally && !isOnHomeRoute,
                onOpenPaperlyHome = onOpenPaperlyHome,
                onDismissSheet = { activeOptionsTarget = null },
                onRequestRename = { activeRenameTarget = it },
                onActivePdfTabRequest = activePdfTabCallback,
                onDeletedActiveFile = onWorkspaceNavigateBack
            )

            activeRenameTarget?.let { renameTarget ->
                val existingNames = remember(renameTarget, recentFiles, deviceDocuments) {
                    mainVm.existingNamesForRename(renameTarget)
                }
                RenameDocumentDialog(
                    currentFullName = renameTarget.currentName,
                    title = "Rename file",
                    existingNames = existingNames,
                    onConfirm = { newName ->
                        mainVm.renameDocument(renameTarget, newName)
                        activeRenameTarget = null
                    },
                    onDismiss = { activeRenameTarget = null }
                )
            }

            if (showSplashOverlay) {
                val isAppReady = (hasSeenTour != null && !isResolvingColdIntent)
                PaperlySplashScreen(
                    isAppReady = isAppReady,
                    isDark = isDark,
                    reduceMotion = a11y.reduceMotion,
                    onStartExit = { mountAppUi = true },
                    onFinished = {
                        mainVm.markLaunchSplashCompleted()
                        mountAppUi = true
                        showSplashOverlay = false
                    }
                )
            }
        }
    }
}
