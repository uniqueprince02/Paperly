package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.BatchOperationType
import com.example.model.DiffKind
import com.example.model.DocType
import com.example.model.PdfPageSize
import com.example.service.FileHelperService
import com.example.ui.components.GlassHeaderMetrics
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.QuickToolItem
import com.example.ui.components.QuickToolsCatalog
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.liquidGlassSurface
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.MainViewModel
import java.io.File

private data class ConvertedArtifact(
    val file: File,
    val name: String,
    val mimeType: String,
    val targetDocType: DocType?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsHubScreen(
    initialTool: String,
    mainVm: MainViewModel,
    onOpenSinglePicker: () -> Unit,
    onOpenPdfToolPicker: (String) -> Unit,
    onOpenScannerFromImages: () -> Unit,
    onOpenPageComposer: () -> Unit,
    onOpenPptCreator: (Boolean) -> Unit = {},
    onNavigateBack: () -> Unit,
    onOpenPaperlyHome: (() -> Unit)? = null
) {
    val tabs = listOf("Quick Tools", "Merge PDF", "Images to PDF", "Batch Queue", "Compare Text", "Convert", "Unlock PDF", "Protect PDF")
    var selectedTab by remember(initialTool) {
        mutableIntStateOf(
            when (initialTool) {
                "QUICK_TOOLS" -> 0
                "MERGE" -> 1
                "IMAGES_TO_PDF" -> 2
                "BATCH" -> 3
                "DIFF" -> 4
                "UNLOCK_PDF" -> 6
                "PROTECT_PDF" -> 7
                else -> 5
            }
        )
    }

    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()

    BackHandler(onBack = onNavigateBack)

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion,
        subtle = true
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTablet = maxWidth >= 600.dp
            val isLandscapeCompact = maxHeight < 480.dp && maxWidth > maxHeight
            val topGapDp = GlassHeaderMetrics.compactTopGapDp(
                isTablet = isTablet,
                isLandscapeCompact = isLandscapeCompact
            )
            val topSafeInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)

            Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassBarContainerColor(isDark, a11y.reduceTransparency))
                        .windowInsetsPadding(
                            topSafeInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .padding(top = topGapDp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Text(
                            text = "Paperly Tools",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (onOpenPaperlyHome != null) {
                            IconButton(
                                onClick = onOpenPaperlyHome,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Home, contentDescription = "Open Paperly Home")
                            }
                        }
                    }
                    ScrollableTabRow(
                        selectedTabIndex = selectedTab,
                        edgePadding = 8.dp,
                        containerColor = Color.Transparent
                    ) {
                        tabs.forEachIndexed { idx, title ->
                            Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(title) })
                        }
                    }
                    HorizontalDivider(color = glassBarHairlineColor(isDark))
                }

                var lastConverted by remember { mutableStateOf<ConvertedArtifact?>(null) }

                val openOfficeViewerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) mainVm.openSingleUri(uri)
                }

                val pdfToExcelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) {
                        mainVm.convertPdfToExcel(uri) { file, name, mime, type ->
                            lastConverted = ConvertedArtifact(file, name, mime, type)
                            selectedTab = 5
                        }
                    }
                }
                val excelToPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) {
                        mainVm.convertExcelToPdf(uri) { file, name, mime, type ->
                            lastConverted = ConvertedArtifact(file, name, mime, type)
                            selectedTab = 5
                        }
                    }
                }
                val pdfToWordLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) {
                        mainVm.convertPdfToWord(uri) { file, name, mime, type ->
                            lastConverted = ConvertedArtifact(file, name, mime, type)
                            selectedTab = 5
                        }
                    }
                }
                val wordToPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) {
                        mainVm.convertWordToPdf(uri) { file, name, mime, type ->
                            lastConverted = ConvertedArtifact(file, name, mime, type)
                            selectedTab = 5
                        }
                    }
                }

                val pinnedToolIds by mainVm.pinnedQuickToolIds.collectAsStateWithLifecycle()

                when (selectedTab) {
                    0 -> QuickToolsPane(
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        pinnedToolIds = pinnedToolIds,
                        onTogglePinTool = { id, title -> mainVm.togglePinnedQuickTool(id, title) },
                        onSelectTool = { toolId ->
                            when (toolId) {
                                "MERGE" -> selectedTab = 1
                                "IMAGES_TO_PDF" -> selectedTab = 2
                                "BATCH" -> selectedTab = 3
                                "DIFF" -> selectedTab = 4
                                "CONVERT" -> selectedTab = 5
                                "UNLOCK_PDF" -> selectedTab = 6
                                "PROTECT_PDF" -> selectedTab = 7
                                "NEW_SHEET" -> mainVm.createNewSpreadsheet()
                                "NEW_PPT" -> onOpenPptCreator(false)
                                "PPT_TEMPLATES" -> onOpenPptCreator(true)
                                "OPEN_WORD" -> openOfficeViewerLauncher.launch(arrayOf("*/*"))
                                "OPEN_EXCEL" -> openOfficeViewerLauncher.launch(arrayOf("*/*"))
                                "OPEN_PPT" -> openOfficeViewerLauncher.launch(arrayOf("*/*"))
                                "CONVERT_PDF_XLSX" -> pdfToExcelLauncher.launch(arrayOf("application/pdf"))
                                "CONVERT_XLSX_PDF" -> excelToPdfLauncher.launch(arrayOf("*/*"))
                                "CONVERT_PDF_DOCX" -> pdfToWordLauncher.launch(arrayOf("application/pdf"))
                                "CONVERT_DOCX_PDF" -> wordToPdfLauncher.launch(arrayOf("*/*"))
                                "PAGE_COMPOSER" -> onOpenPageComposer()
                                else -> onOpenPdfToolPicker(toolId)
                            }
                        }
                    )
                    1 -> MergePdfToolPane(mainVm, isDark, a11y.reduceTransparency)
                    2 -> ImagesToPdfToolPane(
                        mainVm = mainVm,
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        onOpenScanner = onOpenScannerFromImages,
                        onOpenPageComposer = onOpenPageComposer
                    )
                    3 -> BatchQueueToolPane(mainVm, isDark, a11y.reduceTransparency)
                    4 -> TextDiffToolPane(mainVm)
                    5 -> UniversalConvertPane(
                        mainVm = mainVm,
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        lastConverted = lastConverted,
                        onUpdateConverted = { lastConverted = it },
                        onOpenImagesToPdf = { selectedTab = 2 },
                        onOpenFile = onOpenSinglePicker
                    )
                    6 -> UnlockPdfToolPane(mainVm, isDark, a11y.reduceTransparency)
                    7 -> ProtectPdfToolPane(mainVm, isDark, a11y.reduceTransparency)
                }
            }
        }
    }
}

@Composable
private fun QuickToolsPane(
    isDark: Boolean,
    reduceTransparency: Boolean,
    pinnedToolIds: List<String>,
    onTogglePinTool: (String, String) -> Unit,
    onSelectTool: (String) -> Unit
) {
    val pinnedTools = remember(pinnedToolIds) {
        pinnedToolIds.mapNotNull { QuickToolsCatalog.findById(it) }
    }
    val pinnedSet = remember(pinnedToolIds) { pinnedToolIds.toSet() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        val cols = if (maxWidth >= 720.dp) 4 else 2

        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        isDark = isDark,
                        reduceTransparency = reduceTransparency,
                        cornerRadius = 14.dp,
                        elevation = 2.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.PushPin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Hold any tool card to pin or unpin it on Home for fast access.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (pinnedTools.isNotEmpty()) {
                QuickToolsSection(
                    title = "Pinned to Home",
                    tools = pinnedTools,
                    cols = cols,
                    pinnedSet = pinnedSet,
                    isDark = isDark,
                    reduceTransparency = reduceTransparency,
                    onSelectTool = onSelectTool,
                    onTogglePinTool = onTogglePinTool
                )
            }

            QuickToolsSection(
                title = "Viewers & Editors",
                tools = QuickToolsCatalog.viewerTools,
                cols = cols,
                pinnedSet = pinnedSet,
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                onSelectTool = onSelectTool,
                onTogglePinTool = onTogglePinTool
            )
            QuickToolsSection(
                title = "Quick Converters",
                tools = QuickToolsCatalog.converterTools,
                cols = cols,
                pinnedSet = pinnedSet,
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                onSelectTool = onSelectTool,
                onTogglePinTool = onTogglePinTool
            )
            QuickToolsSection(
                title = "PDF & Document Tools",
                tools = QuickToolsCatalog.pdfTools,
                cols = cols,
                pinnedSet = pinnedSet,
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                onSelectTool = onSelectTool,
                onTogglePinTool = onTogglePinTool
            )
        }
    }
}

@Composable
private fun QuickToolsSection(
    title: String,
    tools: List<QuickToolItem>,
    cols: Int,
    pinnedSet: Set<String>,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onSelectTool: (String) -> Unit,
    onTogglePinTool: (String, String) -> Unit
) {
    val chunked = tools.chunked(cols)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            chunked.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { tool ->
                        QuickToolWidgetCard(
                            tool = tool,
                            isPinned = tool.id in pinnedSet,
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            onClick = { onSelectTool(tool.id) },
                            onLongClick = { onTogglePinTool(tool.id, tool.title) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(cols - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickToolWidgetCard(
    tool: QuickToolItem,
    isPinned: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .liquidGlassSurface(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                cornerRadius = 18.dp,
                tintColor = if (isPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else null,
                elevation = 5.dp
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
            .minimumInteractiveComponentSize()
            .testTag("tool_shortcut_${tool.id.lowercase()}")
    ) {
        if (isPinned) {
            Icon(
                imageVector = Icons.Default.PushPin,
                contentDescription = "Pinned",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(14.dp)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        tool.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    tool.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    tool.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MergePdfToolPane(mainVm: MainViewModel, isDark: Boolean, reduceTransparency: Boolean) {
    val mergeList by mainVm.mergeList.collectAsStateWithLifecycle()
    var lastMerged by remember { mutableStateOf<Pair<File, String>?>(null) }

    val pdfMultiPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) mainVm.addMergeFiles(uris)
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { pdfMultiPicker.launch(arrayOf("application/pdf")) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Add PDFs")
            }
            Button(
                onClick = {
                    mainVm.executeMergePdfs { file, name ->
                        lastMerged = file to name
                    }
                },
                enabled = mergeList.size >= 2,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.CallMerge, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Merge (${mergeList.size})")
            }
        }

        lastMerged?.let { (file, name) ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(name, style = MaterialTheme.typography.titleSmall)
                        Text(FileHelperService.formatBytes(file.length()), style = MaterialTheme.typography.bodySmall)
                    }
                    Row {
                        IconButton(onClick = { mainVm.requestSaveAs(file, name, "application/pdf") }) {
                            Icon(Icons.Default.Download, contentDescription = "Save merged PDF")
                        }
                        IconButton(onClick = { mainVm.shareFile(file, "pdf", exactFileName = name) }) {
                            Icon(Icons.Default.Share, contentDescription = "Share merged PDF")
                        }
                    }
                }
            }
        }

        if (mergeList.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.CallMerge,
                title = "Merge multiple PDFs",
                subtitle = "Add 2 or more PDFs, reorder them up or down, and combine them into one document on-device."
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                itemsIndexed(mergeList) { idx, (name, file) ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                cornerRadius = 16.dp
                            )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${idx + 1}. ", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.titleSmall)
                                Text(FileHelperService.formatBytes(file.length()), style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { mainVm.moveMergeItem(idx, idx - 1) }, enabled = idx > 0) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                            }
                            IconButton(onClick = { mainVm.moveMergeItem(idx, idx + 1) }, enabled = idx < mergeList.lastIndex) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                            }
                            IconButton(onClick = { mainVm.removeMergeItem(idx) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImagesToPdfToolPane(
    mainVm: MainViewModel,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onOpenScanner: () -> Unit,
    onOpenPageComposer: () -> Unit
) {
    val images by mainVm.imagesForPdf.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    var pageSize by remember { mutableStateOf(settings.defaultPageSize) }
    var landscape by remember { mutableStateOf(false) }
    var marginPt by remember { mutableStateOf(24f) }
    var resultPdf by remember { mutableStateOf<Pair<File, String>?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) mainVm.addImagesForPdf(uris)
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PdfPageSize.entries.forEach { sz ->
                FilterChip(selected = pageSize == sz, onClick = { pageSize = sz }, label = { Text(sz.label) })
            }
            FilterChip(selected = landscape, onClick = { landscape = !landscape }, label = { Text(if (landscape) "Landscape" else "Portrait") })
            FilterChip(selected = marginPt == 0f, onClick = { marginPt = if (marginPt == 0f) 24f else 0f }, label = { Text(if (marginPt == 0f) "No Margin" else "24pt Margin") })
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Pick Images")
            }
            OutlinedButton(
                onClick = onOpenScanner,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.DocumentScanner, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Scan")
            }
        }
        Button(
            onClick = {
                mainVm.convertImagesToPdf(pageSize, marginPt, landscape) { f, name ->
                    resultPdf = f to name
                }
            },
            enabled = images.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Create PDF (${images.size})")
        }
        OutlinedButton(
            onClick = onOpenPageComposer,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_page_composer_button")
        ) {
            Icon(Icons.Default.GridView, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Page Composer (Collage to A4)")
        }

        resultPdf?.let { (file, name) ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$name (${FileHelperService.formatBytes(file.length())})", style = MaterialTheme.typography.titleSmall)
                    Row {
                        IconButton(onClick = { mainVm.requestSaveAs(file, name, "application/pdf") }) {
                            Icon(Icons.Default.Download, contentDescription = "Save PDF")
                        }
                        IconButton(onClick = { mainVm.shareFile(file, "pdf", exactFileName = name) }) {
                            Icon(Icons.Default.Share, contentDescription = "Share PDF")
                        }
                    }
                }
            }
        }

        if (images.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.Image,
                title = "Images to PDF",
                subtitle = "Select photos or scans via Android Photo Picker, reorder them, and build a PDF in A4, Letter, or Fit Image size."
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                itemsIndexed(images) { idx, (name, file) ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                cornerRadius = 16.dp
                            )
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${idx + 1}. ", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.titleSmall)
                                Text(FileHelperService.formatBytes(file.length()), style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { mainVm.moveImageForPdf(idx, idx - 1) }, enabled = idx > 0) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Up")
                            }
                            IconButton(onClick = { mainVm.moveImageForPdf(idx, idx + 1) }, enabled = idx < images.lastIndex) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Down")
                            }
                            IconButton(onClick = { mainVm.removeImageForPdf(idx) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchQueueToolPane(mainVm: MainViewModel, isDark: Boolean, reduceTransparency: Boolean) {
    val items by mainVm.batchItems.collectAsStateWithLifecycle()
    var selectedOp by remember { mutableStateOf(BatchOperationType.COMPRESS_IMAGES) }
    var batchResult by remember { mutableStateOf<Triple<File, String, String>?>(null) }

    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) mainVm.addBatchFiles(uris)
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BatchOperationType.entries.forEach { op ->
                FilterChip(selected = selectedOp == op, onClick = { selectedOp = op }, label = { Text(op.label) })
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { multiPicker.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Add Files")
            }
            OutlinedButton(onClick = { mainVm.clearBatchQueue(); batchResult = null }) {
                Text("Clear")
            }
            Button(
                onClick = {
                    mainVm.runBatchQueue(selectedOp) { f, name, mime ->
                        batchResult = Triple(f, name, mime)
                    }
                },
                enabled = items.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Run")
            }
        }

        batchResult?.let { (f, name, mime) ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$name (${FileHelperService.formatBytes(f.length())})", style = MaterialTheme.typography.titleSmall)
                    Row {
                        IconButton(onClick = { mainVm.requestSaveAs(f, name, mime) }) {
                            Icon(Icons.Default.Download, contentDescription = "Save batch output")
                        }
                        IconButton(onClick = { mainVm.shareFile(f, name.substringAfterLast('.'), exactFileName = name) }) {
                            Icon(Icons.Default.Share, contentDescription = "Share batch output")
                        }
                    }
                }
            }
        }

        if (items.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.PlaylistPlay,
                title = "Batch Queue is empty",
                subtitle = "Queue multiple images or PDFs to compress, merge, or OCR in one background batch with cancel support."
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                itemsIndexed(items) { _, item ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                cornerRadius = 16.dp
                            )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${FileHelperService.formatBytes(item.sizeBytes)} • ${item.status.name} ${item.detail}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextDiffToolPane(mainVm: MainViewModel) {
    val diffLines by mainVm.diffLines.collectAsStateWithLifecycle()
    val fileNames by mainVm.diffFileNames.collectAsStateWithLifecycle()
    var leftUri by remember { mutableStateOf<Uri?>(null) }
    var rightUri by remember { mutableStateOf<Uri?>(null) }

    val pickLeft = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        leftUri = uri
        if (uri != null && rightUri != null) mainVm.compareTextFiles(uri, rightUri!!)
    }
    val pickRight = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        rightUri = uri
        if (leftUri != null && uri != null) mainVm.compareTextFiles(leftUri!!, uri)
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { pickLeft.launch(arrayOf("text/*", "application/json")) },
                modifier = Modifier.weight(1f)
            ) {
                Text(fileNames.first.ifBlank { "Pick File A" })
            }
            OutlinedButton(
                onClick = { pickRight.launch(arrayOf("text/*", "application/json")) },
                modifier = Modifier.weight(1f)
            ) {
                Text(fileNames.second.ifBlank { "Pick File B" })
            }
        }

        if (diffLines.isEmpty()) {
            EmptyStateView(
                icon = Icons.AutoMirrored.Filled.CompareArrows,
                title = "Compare two text files",
                subtitle = "Pick any two TXT, MD, JSON, CSV, or HTML files to inspect additions and removals line-by-line."
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium)
            ) {
                itemsIndexed(diffLines) { _, line ->
                    val bg = when (line.kind) {
                        DiffKind.ADDED -> Color(0xFF2E7D52).copy(alpha = 0.16f)
                        DiffKind.REMOVED -> Color(0xFFBA2D2D).copy(alpha = 0.16f)
                        DiffKind.SAME -> Color.Transparent
                    }
                    val prefix = when (line.kind) {
                        DiffKind.ADDED -> "+"
                        DiffKind.REMOVED -> "-"
                        DiffKind.SAME -> " "
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${line.leftLineNum ?: ""} ${line.rightLineNum ?: ""} $prefix ",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(68.dp)
                        )
                        Text(
                            text = line.text,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UniversalConvertPane(
    mainVm: MainViewModel,
    isDark: Boolean,
    reduceTransparency: Boolean,
    lastConverted: ConvertedArtifact?,
    onUpdateConverted: (ConvertedArtifact) -> Unit,
    onOpenImagesToPdf: () -> Unit,
    onOpenFile: () -> Unit
) {
    val pdfToExcelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            mainVm.convertPdfToExcel(uri) { f, name, mime, type ->
                onUpdateConverted(ConvertedArtifact(f, name, mime, type))
            }
        }
    }
    val excelToPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            mainVm.convertExcelToPdf(uri) { f, name, mime, type ->
                onUpdateConverted(ConvertedArtifact(f, name, mime, type))
            }
        }
    }
    val pdfToWordLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            mainVm.convertPdfToWord(uri) { f, name, mime, type ->
                onUpdateConverted(ConvertedArtifact(f, name, mime, type))
            }
        }
    }
    val wordToPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            mainVm.convertWordToPdf(uri) { f, name, mime, type ->
                onUpdateConverted(ConvertedArtifact(f, name, mime, type))
            }
        }
    }
    val pptxToPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            mainVm.convertPptxToPdf(uri) { f, name, mime, type ->
                onUpdateConverted(ConvertedArtifact(f, name, mime, type))
            }
        }
    }
    val pptxToImagesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            mainVm.convertPptxToImagesZip(uri) { f, name, mime, type ->
                onUpdateConverted(ConvertedArtifact(f, name, mime, type))
            }
        }
    }

    val converters = listOf(
        Triple("PDF  →  Excel (.xlsx)", "Extract tables & structured rows into XLSX", Icons.Default.TableChart) to {
            pdfToExcelLauncher.launch(arrayOf("application/pdf"))
        },
        Triple("Excel / CSV  →  PDF (.pdf)", "Render all workbook sheets as a crisp PDF", Icons.Default.PictureAsPdf) to {
            excelToPdfLauncher.launch(arrayOf("*/*"))
        },
        Triple("PDF  →  Word (.docx)", "Convert PDF headings & paragraphs to editable DOCX", Icons.Default.Description) to {
            pdfToWordLauncher.launch(arrayOf("application/pdf"))
        },
        Triple("Word (.docx)  →  PDF (.pdf)", "Render Word document to shareable PDF", Icons.Default.PictureAsPdf) to {
            wordToPdfLauncher.launch(arrayOf("*/*"))
        },
        Triple("PowerPoint (.ppt / .pptx)  →  PDF (.pdf)", "Export all presentation slides as PDF pages", Icons.Default.Slideshow) to {
            pptxToPdfLauncher.launch(arrayOf("*/*"))
        },
        Triple("PowerPoint (.ppt / .pptx)  →  Images (.zip)", "Save every slide as a high-res PNG bundle", Icons.Default.Image) to {
            pptxToImagesLauncher.launch(arrayOf("*/*"))
        },
        Triple("Images  →  PDF (.pdf)", "Combine photos or scans into A4/Letter PDF", Icons.Default.Image) to {
            onOpenImagesToPdf()
        }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Document Converter", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Tap any converter below to pick a file and convert 100% on-device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        lastConverted?.let { item ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Converted Ready",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = FileHelperService.formatBytes(item.file.length()),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (item.targetDocType != null) {
                            Button(
                                onClick = {
                                    mainVm.openGeneratedFileInWorkspace(item.file, item.name, item.targetDocType)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open")
                            }
                        }
                        OutlinedButton(
                            onClick = { mainVm.requestSaveAs(item.file, item.name, item.mimeType) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save As")
                        }
                        IconButton(
                            onClick = { mainVm.shareFile(item.file, item.name.substringAfterLast('.'), exactFileName = item.name) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share converted file")
                        }
                    }
                }
            }
        }

        converters.forEach { (info, action) ->
            val (title, subtitle, icon) = info
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        isDark = isDark,
                        reduceTransparency = reduceTransparency,
                        cornerRadius = 18.dp
                    )
                    .clickable(onClick = action)
                    .minimumInteractiveComponentSize()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.Default.SwapHoriz,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        OutlinedButton(onClick = onOpenFile, modifier = Modifier.fillMaxWidth()) {
            Text("Or Open Any File in Workspace")
        }
    }
}



