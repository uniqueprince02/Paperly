package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.BatchOperationType
import com.example.model.CompressionMode
import com.example.model.DiffKind
import com.example.model.OcrLanguage
import com.example.model.PdfPageSize
import com.example.model.ThemeMode
import com.example.service.FileHelperService
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.MainViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsHubScreen(
    initialTool: String,
    mainVm: MainViewModel,
    onOpenSinglePicker: () -> Unit,
    onOpenScannerFromImages: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val tabs = listOf("Merge PDF", "Images to PDF", "Batch Queue", "Compare Text", "Convert")
    var selectedTab by remember(initialTool) {
        mutableIntStateOf(
            when (initialTool) {
                "MERGE" -> 0
                "IMAGES_TO_PDF" -> 1
                "BATCH" -> 2
                "DIFF" -> 3
                else -> 4
            }
        )
    }

    BackHandler(onBack = onNavigateBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Paperly Tools") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                tabs.forEachIndexed { idx, title ->
                    Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(title) })
                }
            }

            when (selectedTab) {
                0 -> MergePdfToolPane(mainVm)
                1 -> ImagesToPdfToolPane(mainVm, onOpenScanner = onOpenScannerFromImages)
                2 -> BatchQueueToolPane(mainVm)
                3 -> TextDiffToolPane(mainVm)
                4 -> UniversalConvertPane(onOpenSinglePicker)
            }
        }
    }
}

@Composable
private fun MergePdfToolPane(mainVm: MainViewModel) {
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
                        mainVm.showToast("Merged ${mergeList.size} PDFs!")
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
                        IconButton(onClick = { mainVm.shareFile(file, "pdf") }) {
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
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
    onOpenScanner: () -> Unit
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
                    mainVm.showToast("PDF created from ${images.size} image(s)!")
                }
            },
            enabled = images.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Create PDF (${images.size})")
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
                        IconButton(onClick = { mainVm.shareFile(file, "pdf") }) {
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
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
private fun BatchQueueToolPane(mainVm: MainViewModel) {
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
                        mainVm.showToast("Batch complete: $name")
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
                        IconButton(onClick = { mainVm.shareFile(f, name.substringAfterLast('.')) }) {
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
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
private fun UniversalConvertPane(onOpenFile: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Universal Document Converter", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Open any file in Paperly and use its Workspace Export button to convert cleanly on-device:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        listOf(
            "DOCX  →  PDF, HTML, Markdown (.md), Plain Text (.txt)",
            "PDF  →  PNG / JPG Images (ZIP), Extracted Text (.txt / .md), Searchable OCR PDF",
            "Images (JPG/PNG/WebP)  →  PDF, JPG, WebP, PNG, or OCR Text",
            "XLSX / CSV  →  XLSX, CSV (custom delimiter), JSON, PDF",
            "PPTX  →  Slide PNGs (ZIP), Speaker Notes & Text (.txt / .md)",
            "TXT / MD  →  PDF or DOCX"
        ).forEach { mapping ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(mapping, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Button(onClick = onOpenFile, modifier = Modifier.fillMaxWidth()) {
            Text("Open a File to Convert")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit
) {
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    BackHandler(onBack = onNavigateBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Theme", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { mainVm.setThemeMode(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }

            Text("Default PDF Compression", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompressionMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.defaultCompression == mode,
                        onClick = { mainVm.setDefaultCompression(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }

            Text("Default OCR Language", style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OcrLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.defaultOcrLanguage == lang,
                        onClick = { mainVm.setDefaultOcrLanguage(lang) },
                        label = { Text(lang.label) }
                    )
                }
            }

            Text("Default Page Size (Images to PDF)", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PdfPageSize.entries.forEach { sz ->
                    FilterChip(
                        selected = settings.defaultPageSize == sz,
                        onClick = { mainVm.setDefaultPageSize(sz) },
                        label = { Text(sz.label) }
                    )
                }
            }

            OutlinedButton(
                onClick = { mainVm.clearRecentFiles() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Clear Recent Files List")
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Default.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("100% On-Device Privacy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Paperly processes every PDF, Word document, spreadsheet, image, and OCR scan completely locally on your device. No files or document contents are ever uploaded or stored on any server.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
