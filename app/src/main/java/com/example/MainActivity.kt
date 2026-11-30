package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.model.DocType
import com.example.ui.components.ProgressOverlayDialog
import com.example.ui.navigation.DocxWorkspaceRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.ImageWorkspaceRoute
import com.example.ui.navigation.PdfWorkspaceRoute
import com.example.ui.navigation.PptxWorkspaceRoute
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
import com.example.ui.theme.PaperlyTheme
import com.example.viewmodel.MainNavEvent
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PaperlyRootApp()
        }
    }
}

@Composable
fun PaperlyRootApp(mainVm: MainViewModel = viewModel()) {
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val recentFiles by mainVm.recentFiles.collectAsStateWithLifecycle()
    val progress by mainVm.progress.collectAsStateWithLifecycle()
    val pendingExport by mainVm.pendingExport.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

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

    LaunchedEffect(pendingExport) {
        val pending = pendingExport ?: return@LaunchedEffect
        saveDocumentLauncher.launch(pending.suggestedName)
    }

    LaunchedEffect(Unit) {
        mainVm.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        mainVm.navEvents.collect { event ->
            when (event) {
                is MainNavEvent.OpenWorkspace -> {
                    val dest = when (event.docType) {
                        DocType.PDF -> PdfWorkspaceRoute
                        DocType.DOCX -> DocxWorkspaceRoute
                        DocType.XLSX, DocType.CSV -> SpreadsheetWorkspaceRoute
                        DocType.PPTX -> PptxWorkspaceRoute
                        DocType.TXT, DocType.MD, DocType.JSON, DocType.HTML -> TextCodeWorkspaceRoute
                        DocType.IMAGE -> ImageWorkspaceRoute
                        DocType.UNSUPPORTED -> HomeRoute
                    }
                    navController.navigate(dest)
                }
                is MainNavEvent.OpenTools -> {
                    navController.navigate(ToolsHubRoute(event.tool))
                }
            }
        }
    }

    PaperlyTheme(themeMode = settings.themeMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = HomeRoute
            ) {
                composable<HomeRoute> {
                    HomeScreen(
                        settings = settings,
                        recentFiles = recentFiles,
                        onOpenSingleFile = { openSinglePicker.launch(arrayOf("*/*")) },
                        onOpenMultipleFiles = { openMultiplePicker.launch(arrayOf("*/*")) },
                        onPickImagesForPdf = {
                            pickImagesForPdf.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onNewDocument = { mainVm.createNewDocx() },
                        onNewTextFile = { mainVm.createNewTextFile() },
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
                        onOpenTool = { toolId ->
                            when (toolId) {
                                "MERGE" -> navController.navigate(ToolsHubRoute("MERGE"))
                                "BATCH" -> navController.navigate(ToolsHubRoute("BATCH"))
                                "DIFF" -> navController.navigate(ToolsHubRoute("DIFF"))
                                "CONVERT" -> navController.navigate(ToolsHubRoute("CONVERT"))
                                "SPLIT", "COMPRESS", "OCR", "SIGN" -> {
                                    mainVm.showToast("Pick a PDF or Image to use $toolId")
                                    openSinglePicker.launch(arrayOf("application/pdf", "image/*"))
                                }
                                else -> navController.navigate(ToolsHubRoute("CONVERT"))
                            }
                        },
                        onCycleTheme = { mainVm.cycleThemeMode() },
                        onOpenSettings = { navController.navigate(SettingsRoute) }
                    )
                }

                composable<PdfWorkspaceRoute> {
                    PdfWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<DocxWorkspaceRoute> {
                    DocxWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<SpreadsheetWorkspaceRoute> {
                    SpreadsheetWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<PptxWorkspaceRoute> {
                    PptxWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<TextCodeWorkspaceRoute> {
                    TextCodeWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<ImageWorkspaceRoute> {
                    ImageWorkspaceScreen(
                        mainVm = mainVm,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<ToolsHubRoute> { entry ->
                    val route = entry.toRoute<ToolsHubRoute>()
                    ToolsHubScreen(
                        initialTool = route.initialTool,
                        mainVm = mainVm,
                        onOpenSinglePicker = { openSinglePicker.launch(arrayOf("*/*")) },
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<SettingsRoute> {
                    SettingsScreen(
                        mainVm = mainVm,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp)
            )

            progress?.let { op ->
                ProgressOverlayDialog(
                    progress = op,
                    onCancel = { mainVm.cancelActiveTask() }
                )
            }
        }
    }
}
