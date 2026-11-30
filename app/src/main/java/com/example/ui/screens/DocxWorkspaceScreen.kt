package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.BlockAlignment
import com.example.model.RichBlock
import com.example.model.RichBlockType
import com.example.service.FileHelperService
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.LoadingStateView
import com.example.ui.components.UnsavedChangesDialog
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocxWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val blocks = remember { mutableStateListOf<RichBlock>() }
    val undoStack = remember { ArrayDeque<List<RichBlock>>() }
    val redoStack = remember { ArrayDeque<List<RichBlock>>() }

    var activeBlockIdx by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isDirty by remember { mutableStateOf(false) }
    var pagePreviewMode by remember { mutableStateOf(false) }
    var showFindReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var showOutlineSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var linkPromptBlockIdx by remember { mutableStateOf<Int?>(null) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(session?.id) {
        val file = session?.workingFile ?: return@LaunchedEffect
        isLoading = true
        loadError = null
        runCatching {
            mainVm.docxService.readDocx(file)
        }.onSuccess { parsed ->
            blocks.clear()
            blocks.addAll(parsed)
            isLoading = false
        }.onFailure {
            loadError = it.message ?: "Unable to parse DOCX file."
            isLoading = false
        }
    }

    fun pushUndo() {
        undoStack.addLast(blocks.toList())
        redoStack.clear()
        isDirty = true
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(blocks.toList())
        blocks.clear()
        blocks.addAll(prev)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(blocks.toList())
        blocks.clear()
        blocks.addAll(next)
    }

    val wordStats by remember {
        derivedStateOf {
            val allText = blocks.joinToString(" ") { b ->
                if (b.type == RichBlockType.TABLE) b.tableRows.flatten().joinToString(" ") else b.text
            }
            val words = allText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            val chars = allText.length
            val mins = ceil(words / 200.0).toInt().coerceAtLeast(1)
            Triple(words, chars, mins)
        }
    }

    val handleBack = {
        if (isDirty) showUnsavedDialog = true else onNavigateBack()
    }
    BackHandler(onBack = handleBack)

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            onDiscard = { showUnsavedDialog = false; onNavigateBack() },
            onKeepEditing = { showUnsavedDialog = false }
        )
    }

    if (linkPromptBlockIdx != null) {
        val idx = linkPromptBlockIdx!!
        var urlInput by remember { mutableStateOf(blocks.getOrNull(idx)?.linkUrl.orEmpty()) }
        AlertDialog(
            onDismissRequest = { linkPromptBlockIdx = null },
            title = { Text("Attach Link to Block") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (idx in blocks.indices) {
                        pushUndo()
                        blocks[idx] = blocks[idx].copy(linkUrl = urlInput.ifBlank { null })
                    }
                    linkPromptBlockIdx = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { linkPromptBlockIdx = null }) { Text("Cancel") }
            }
        )
    }

    if (showOutlineSheet) {
        ModalBottomSheet(onDismissRequest = { showOutlineSheet = false }) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Document Outline", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                val headings = blocks.mapIndexedNotNull { idx, b ->
                    if (b.type in listOf(RichBlockType.HEADING_1, RichBlockType.HEADING_2, RichBlockType.HEADING_3)) {
                        idx to b
                    } else null
                }
                if (headings.isEmpty()) {
                    Text("No headings found yet. Format a block as H1, H2, or H3 to build an outline.")
                } else {
                    headings.forEach { (idx, b) ->
                        ListItem(
                            headlineContent = { Text(b.text.ifBlank { "(Untitled heading)" }) },
                            supportingContent = { Text(b.type.name.replace('_', ' ')) },
                            modifier = Modifier.clickable {
                                showOutlineSheet = false
                                activeBlockIdx = idx
                                scope.launch { listState.animateScrollToItem(idx) }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showExportSheet) {
        val baseName = session?.fileName ?: "document.docx"
        ExportBottomSheet(
            fileName = baseName,
            onDismiss = { showExportSheet = false },
            onSaveCopyAs = {
                mainVm.runTask("Saving DOCX", "Packaging document...") {
                    val out = mainVm.fileHelper.createTempFile("doc", "docx")
                    mainVm.docxService.writeDocx(blocks.toList(), out)
                    mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "edited", "docx"), FileHelperService.mimeForExtension("docx"))
                }
            },
            onShare = {
                mainVm.runTask("Preparing Share", "Packaging DOCX...") {
                    val out = mainVm.fileHelper.createTempFile("share", "docx")
                    mainVm.docxService.writeDocx(blocks.toList(), out)
                    mainVm.shareFile(out, "docx")
                }
            },
            extraActions = listOf(
                "Export as PDF" to {
                    mainVm.runTask("Exporting PDF", "Rendering pages...") {
                        val out = mainVm.fileHelper.createTempFile("doc", "pdf")
                        mainVm.docxService.exportToPdf(blocks.toList(), out)
                        mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "export", "pdf"), "application/pdf")
                    }
                },
                "Export as HTML" to {
                    val out = mainVm.fileHelper.createTempFile("doc", "html")
                    out.writeText(mainVm.docxService.exportToHtml(blocks.toList()))
                    mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "export", "html"), "text/html")
                },
                "Export as Markdown (.md)" to {
                    val out = mainVm.fileHelper.createTempFile("doc", "md")
                    out.writeText(mainVm.docxService.exportToMarkdown(blocks.toList()))
                    mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "export", "md"), "text/markdown")
                },
                "Export as Plain Text (.txt)" to {
                    val out = mainVm.fileHelper.createTempFile("doc", "txt")
                    out.writeText(mainVm.docxService.exportToPlainText(blocks.toList()))
                    mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "export", "txt"), "text/plain")
                }
            )
        )
    }

    Scaffold(
        topBar = {
            WorkspaceTopBar(
                fileName = session?.fileName ?: "Document.docx",
                sizeBytes = session?.sizeBytes ?: 0L,
                isDirty = isDirty,
                onBack = handleBack,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                onUndo = { undo() },
                onRedo = { redo() },
                onExportClick = { showExportSheet = true }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            when {
                isLoading -> LoadingStateView("Opening document...")
                loadError != null -> ErrorStateView(loadError!!, onBack = onNavigateBack)
                else -> {
                    val cur = blocks.getOrNull(activeBlockIdx)
                    // Formatting toolbar
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(onClick = {
                                    if (cur != null) {
                                        pushUndo()
                                        blocks[activeBlockIdx] = cur.copy(isBold = !cur.isBold)
                                    }
                                }) { Icon(Icons.Default.FormatBold, "Bold", tint = if (cur?.isBold == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }

                                IconButton(onClick = {
                                    if (cur != null) {
                                        pushUndo()
                                        blocks[activeBlockIdx] = cur.copy(isItalic = !cur.isItalic)
                                    }
                                }) { Icon(Icons.Default.FormatItalic, "Italic", tint = if (cur?.isItalic == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }

                                IconButton(onClick = {
                                    if (cur != null) {
                                        pushUndo()
                                        blocks[activeBlockIdx] = cur.copy(isUnderline = !cur.isUnderline)
                                    }
                                }) { Icon(Icons.Default.FormatUnderlined, "Underline", tint = if (cur?.isUnderline == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }

                                IconButton(onClick = {
                                    if (cur != null) {
                                        pushUndo()
                                        blocks[activeBlockIdx] = cur.copy(isStrikethrough = !cur.isStrikethrough)
                                    }
                                }) { Icon(Icons.Default.FormatStrikethrough, "Strikethrough", tint = if (cur?.isStrikethrough == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }

                                listOf(
                                    "P" to RichBlockType.PARAGRAPH,
                                    "H1" to RichBlockType.HEADING_1,
                                    "H2" to RichBlockType.HEADING_2,
                                    "H3" to RichBlockType.HEADING_3
                                ).forEach { (lbl, type) ->
                                    FilterChip(
                                        selected = cur?.type == type,
                                        onClick = {
                                            if (cur != null) {
                                                pushUndo()
                                                val sp = when (type) {
                                                    RichBlockType.HEADING_1 -> 24
                                                    RichBlockType.HEADING_2 -> 20
                                                    RichBlockType.HEADING_3 -> 18
                                                    else -> 16
                                                }
                                                blocks[activeBlockIdx] = cur.copy(type = type, fontSizeSp = sp)
                                            }
                                        },
                                        label = { Text(lbl) }
                                    )
                                }

                                IconButton(onClick = {
                                    if (cur != null) { pushUndo(); blocks[activeBlockIdx] = cur.copy(type = RichBlockType.BULLET_ITEM) }
                                }) { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, "Bullet List") }

                                IconButton(onClick = {
                                    if (cur != null) { pushUndo(); blocks[activeBlockIdx] = cur.copy(type = RichBlockType.NUMBERED_ITEM) }
                                }) { Icon(Icons.Default.FormatListNumbered, "Numbered List") }

                                IconButton(onClick = {
                                    if (cur != null) { pushUndo(); blocks[activeBlockIdx] = cur.copy(type = RichBlockType.BLOCKQUOTE) }
                                }) { Icon(Icons.Default.FormatQuote, "Blockquote") }

                                IconButton(onClick = {
                                    pushUndo()
                                    blocks.add((activeBlockIdx + 1).coerceAtMost(blocks.size), RichBlock(type = RichBlockType.HORIZONTAL_RULE))
                                }) { Icon(Icons.Default.HorizontalRule, "Horizontal Rule") }

                                IconButton(onClick = {
                                    pushUndo()
                                    blocks.add(
                                        (activeBlockIdx + 1).coerceAtMost(blocks.size),
                                        RichBlock(type = RichBlockType.TABLE, tableRows = listOf(listOf("Header 1", "Header 2"), listOf("Cell 1", "Cell 2")))
                                    )
                                }) { Icon(Icons.Default.TableChart, "Insert Table") }

                                IconButton(onClick = { linkPromptBlockIdx = activeBlockIdx }) {
                                    Icon(Icons.Default.Link, "Attach Link")
                                }

                                IconButton(onClick = {
                                    if (cur != null) { pushUndo(); blocks[activeBlockIdx] = cur.copy(alignment = BlockAlignment.START) }
                                }) { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, "Align Left") }
                                IconButton(onClick = {
                                    if (cur != null) { pushUndo(); blocks[activeBlockIdx] = cur.copy(alignment = BlockAlignment.CENTER) }
                                }) { Icon(Icons.Default.FormatAlignCenter, "Align Center") }
                                IconButton(onClick = {
                                    if (cur != null) { pushUndo(); blocks[activeBlockIdx] = cur.copy(alignment = BlockAlignment.END) }
                                }) { Icon(Icons.AutoMirrored.Filled.FormatAlignRight, "Align Right") }

                                IconButton(onClick = { showFindReplace = !showFindReplace }) {
                                    Icon(Icons.Default.FindReplace, "Find & Replace")
                                }
                                IconButton(onClick = { showOutlineSheet = true }) {
                                    Icon(Icons.Default.ListAlt, "Outline")
                                }
                                IconButton(onClick = { pagePreviewMode = !pagePreviewMode }) {
                                    Icon(Icons.Default.Preview, "Page Preview", tint = if (pagePreviewMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                }
                            }

                            if (showFindReplace) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = findQuery,
                                        onValueChange = { findQuery = it },
                                        placeholder = { Text("Find") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = replaceQuery,
                                        onValueChange = { replaceQuery = it },
                                        placeholder = { Text("Replace") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(selected = caseSensitive, onClick = { caseSensitive = !caseSensitive }, label = { Text("Aa") })
                                    Button(onClick = {
                                        if (findQuery.isNotEmpty()) {
                                            pushUndo()
                                            var count = 0
                                            for (i in blocks.indices) {
                                                val (res, hits) = mainVm.textCodeService.findAndReplace(blocks[i].text, findQuery, replaceQuery, caseSensitive)
                                                if (hits > 0) {
                                                    count += hits
                                                    blocks[i] = blocks[i].copy(text = res)
                                                }
                                            }
                                            mainVm.showToast("Replaced $count occurrence(s)")
                                        }
                                    }) { Text("All") }
                                }
                            }
                        }
                    }

                    // Document Canvas
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(if (pagePreviewMode) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background)
                    ) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = if (pagePreviewMode) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                                elevation = CardDefaults.cardElevation(defaultElevation = if (pagePreviewMode) 4.dp else 0.dp),
                                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(if (pagePreviewMode) 24.dp else 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    blocks.forEachIndexed { idx, block ->
                                        DocxBlockRow(
                                            index = idx,
                                            block = block,
                                            isActive = idx == activeBlockIdx,
                                            onSelect = { activeBlockIdx = idx },
                                            onChange = { updated ->
                                                isDirty = true
                                                blocks[idx] = updated
                                            },
                                            onDelete = {
                                                if (blocks.size > 1) {
                                                    pushUndo()
                                                    blocks.removeAt(idx)
                                                    activeBlockIdx = (idx - 1).coerceAtLeast(0)
                                                }
                                            }
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            pushUndo()
                                            blocks.add(RichBlock(text = ""))
                                            activeBlockIdx = blocks.lastIndex
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Add Paragraph")
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Counter Bar
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${wordStats.first} words • ${wordStats.second} chars", style = MaterialTheme.typography.labelMedium)
                            Text("~${wordStats.third} min read", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocxBlockRow(
    index: Int,
    block: RichBlock,
    isActive: Boolean,
    onSelect: () -> Unit,
    onChange: (RichBlock) -> Unit,
    onDelete: () -> Unit
) {
    val bgModifier = if (isActive) {
        Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f), MaterialTheme.shapes.small)
    } else Modifier

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(bgModifier)
            .clickable(onClick = onSelect)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        when (block.type) {
            RichBlockType.HORIZONTAL_RULE -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(modifier = Modifier.weight(1f), thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
                    IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove rule", modifier = Modifier.size(16.dp))
                    }
                }
            }
            RichBlockType.TABLE -> {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    block.tableRows.forEachIndexed { rIdx, row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEachIndexed { cIdx, cell ->
                                OutlinedTextField(
                                    value = cell,
                                    onValueChange = { newVal ->
                                        val updatedRows = block.tableRows.mapIndexed { ri, r ->
                                            if (ri == rIdx) r.mapIndexed { ci, c -> if (ci == cIdx) newVal else c } else r
                                        }
                                        onChange(block.copy(tableRows = updatedRows))
                                    },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            val cols = block.tableRows.firstOrNull()?.size ?: 2
                            onChange(block.copy(tableRows = block.tableRows + listOf(List(cols) { "" })))
                        }) { Text("+ Row") }
                        TextButton(onClick = {
                            onChange(block.copy(tableRows = block.tableRows.map { it + "" }))
                        }) { Text("+ Col") }
                        if (block.tableRows.size > 1) {
                            TextButton(onClick = { onChange(block.copy(tableRows = block.tableRows.dropLast(1))) }) { Text("- Row") }
                        }
                    }
                }
            }
            else -> {
                val fontFam: FontFamily = when (block.type) {
                    RichBlockType.HEADING_1, RichBlockType.HEADING_2, RichBlockType.HEADING_3 -> FrauncesFontFamily
                    else -> when (block.fontFamilyName) {
                        "Serif" -> FrauncesFontFamily
                        "Mono" -> JetBrainsMonoFontFamily
                        else -> PlusJakartaFontFamily
                    }
                }
                val textAlign = when (block.alignment) {
                    BlockAlignment.CENTER -> TextAlign.Center
                    BlockAlignment.END -> TextAlign.End
                    BlockAlignment.START -> TextAlign.Start
                }
                val dec = when {
                    block.isUnderline && block.isStrikethrough -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                    block.isUnderline -> TextDecoration.Underline
                    block.isStrikethrough -> TextDecoration.LineThrough
                    else -> TextDecoration.None
                }
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                    if (block.type == RichBlockType.BULLET_ITEM) {
                        Text("• ", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))
                    } else if (block.type == RichBlockType.NUMBERED_ITEM) {
                        Text("${index + 1}. ", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))
                    } else if (block.type == RichBlockType.BLOCKQUOTE) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(26.dp)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(Modifier.width(8.dp))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        BasicTextField(
                            value = block.text,
                            onValueChange = { onSelect(); onChange(block.copy(text = it)) },
                            textStyle = TextStyle(
                                fontFamily = fontFam,
                                fontSize = block.fontSizeSp.sp,
                                fontWeight = if (block.isBold || block.type == RichBlockType.HEADING_1 || block.type == RichBlockType.HEADING_2) FontWeight.Bold else FontWeight.Normal,
                                fontStyle = if (block.isItalic || block.type == RichBlockType.BLOCKQUOTE) FontStyle.Italic else FontStyle.Normal,
                                textDecoration = dec,
                                textAlign = textAlign,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!block.linkUrl.isNullOrBlank()) {
                            Text(
                                block.linkUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
