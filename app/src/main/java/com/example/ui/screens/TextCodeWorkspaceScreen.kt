package com.example.ui.screens

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.WrapText
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.DocType
import com.example.model.RichBlock
import com.example.model.RichBlockType
import com.example.model.ThemeMode
import com.example.service.FileHelperService
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.LoadingStateView
import com.example.ui.components.UnsavedChangesDialog
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.MainViewModel

@Composable
fun TextCodeWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val isDark = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    var content by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var isDirty by remember { mutableStateOf(false) }
    var wordWrap by remember { mutableStateOf(true) }
    var showPreview by remember { mutableStateOf(false) }
    var showFindReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var jsonStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }

    val undoStack = remember { ArrayDeque<String>() }
    val redoStack = remember { ArrayDeque<String>() }

    val docType = session?.docType ?: DocType.TXT

    LaunchedEffect(session?.id) {
        val file = session?.workingFile ?: return@LaunchedEffect
        isLoading = true
        content = runCatching { file.readText() }.getOrDefault("")
        isLoading = false
        if (docType == DocType.JSON) {
            val res = mainVm.textCodeService.validateAndFormatJson(content, minify = false)
            jsonStatus = res.isValid to res.message
        }
    }

    fun updateContent(newVal: String) {
        if (newVal != content) {
            undoStack.addLast(content)
            if (undoStack.size > 50) undoStack.removeFirst()
            redoStack.clear()
            content = newVal
            isDirty = true
        }
    }

    val handleBack = { if (isDirty) showUnsavedDialog = true else onNavigateBack() }
    BackHandler(onBack = handleBack)

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            onDiscard = { showUnsavedDialog = false; onNavigateBack() },
            onKeepEditing = { showUnsavedDialog = false }
        )
    }

    if (showExportSheet) {
        val baseName = session?.fileName ?: "note.txt"
        val ext = when (docType) {
            DocType.MD -> "md"
            DocType.JSON -> "json"
            DocType.HTML -> "html"
            else -> "txt"
        }
        ExportBottomSheet(
            fileName = baseName,
            onDismiss = { showExportSheet = false },
            onSaveCopyAs = {
                val out = mainVm.fileHelper.createTempFile("text", ext)
                out.writeText(content)
                mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "edited", ext), FileHelperService.mimeForExtension(ext))
            },
            onShare = {
                val out = mainVm.fileHelper.createTempFile("share", ext)
                out.writeText(content)
                mainVm.shareFile(out, ext)
            },
            extraActions = listOf(
                "Convert to PDF" to {
                    mainVm.runTask("Converting to PDF", "Formatting text...") {
                        val out = mainVm.fileHelper.createTempFile("text_pdf", "pdf")
                        val blocks = content.lines().map { line ->
                            when {
                                line.startsWith("# ") -> RichBlock(type = RichBlockType.HEADING_1, text = line.drop(2), isBold = true, fontSizeSp = 22)
                                line.startsWith("## ") -> RichBlock(type = RichBlockType.HEADING_2, text = line.drop(3), isBold = true, fontSizeSp = 18)
                                else -> RichBlock(text = line, fontSizeSp = 14)
                            }
                        }
                        mainVm.docxService.exportToPdf(blocks, out)
                        mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "converted", "pdf"), "application/pdf")
                    }
                },
                "Convert to DOCX" to {
                    mainVm.runTask("Converting to DOCX", "Packaging Word file...") {
                        val out = mainVm.fileHelper.createTempFile("text_docx", "docx")
                        val blocks = content.lines().map { line ->
                            when {
                                line.startsWith("# ") -> RichBlock(type = RichBlockType.HEADING_1, text = line.drop(2), isBold = true, fontSizeSp = 22)
                                line.startsWith("## ") -> RichBlock(type = RichBlockType.HEADING_2, text = line.drop(3), isBold = true, fontSizeSp = 18)
                                else -> RichBlock(text = line, fontSizeSp = 14)
                            }
                        }
                        mainVm.docxService.writeDocx(blocks, out)
                        mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "converted", "docx"), FileHelperService.mimeForExtension("docx"))
                    }
                }
            )
        )
    }

    Scaffold(
        topBar = {
            WorkspaceTopBar(
                fileName = session?.fileName ?: "Text File",
                sizeBytes = content.toByteArray().size.toLong(),
                isDirty = isDirty,
                onBack = handleBack,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                onUndo = {
                    undoStack.removeLastOrNull()?.let { prev ->
                        redoStack.addLast(content)
                        content = prev
                    }
                },
                onRedo = {
                    redoStack.removeLastOrNull()?.let { next ->
                        undoStack.addLast(content)
                        content = next
                    }
                },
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
            if (isLoading) {
                LoadingStateView("Loading file...")
            } else {
                // Toolbar
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = wordWrap,
                                onClick = { wordWrap = !wordWrap },
                                label = { Text("Wrap") },
                                leadingIcon = { Icon(Icons.Default.WrapText, contentDescription = null) }
                            )
                            FilterChip(
                                selected = showFindReplace,
                                onClick = { showFindReplace = !showFindReplace },
                                label = { Text("Find & Replace") },
                                leadingIcon = { Icon(Icons.Default.FindReplace, contentDescription = null) }
                            )
                            if (docType == DocType.MD || docType == DocType.HTML) {
                                FilterChip(
                                    selected = showPreview,
                                    onClick = { showPreview = !showPreview },
                                    label = { Text(if (showPreview) "Edit Code" else "Live Preview") },
                                    leadingIcon = { Icon(Icons.Default.Preview, contentDescription = null) }
                                )
                            }
                            if (docType == DocType.JSON) {
                                OutlinedButton(onClick = {
                                    val res = mainVm.textCodeService.validateAndFormatJson(content, minify = false)
                                    jsonStatus = res.isValid to res.message
                                    res.formatted?.let { updateContent(it) }
                                }) {
                                    Icon(Icons.Default.Code, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Prettify")
                                }
                                OutlinedButton(onClick = {
                                    val res = mainVm.textCodeService.validateAndFormatJson(content, minify = true)
                                    jsonStatus = res.isValid to res.message
                                    res.formatted?.let { updateContent(it) }
                                }) {
                                    Text("Minify")
                                }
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
                                    placeholder = { Text("Find (${mainVm.textCodeService.countOccurrences(content, findQuery, caseSensitive)})") },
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
                                    val (replaced, hits) = mainVm.textCodeService.findAndReplace(content, findQuery, replaceQuery, caseSensitive)
                                    updateContent(replaced)
                                    mainVm.showToast("Replaced $hits match(es)")
                                }) { Text("All") }
                            }
                        }

                        jsonStatus?.let { (valid, msg) ->
                            Surface(
                                color = if (valid) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Content Area: Live Preview OR Line-numbered Syntax Editor
                if (showPreview && docType == DocType.HTML) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                this.settings.javaScriptEnabled = false
                            }
                        },
                        update = { webView ->
                            webView.loadDataWithBaseURL(null, content, "text/html", "UTF-8", null)
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                } else if (showPreview && docType == DocType.MD) {
                    MarkdownPreviewPane(content = content, modifier = Modifier.weight(1f).fillMaxWidth())
                } else {
                    val lines = content.lines().ifEmpty { listOf("") }
                    val syntaxVisual = remember(docType, isDark) {
                        VisualTransformation { text ->
                            TransformedText(
                                mainVm.textCodeService.highlightSyntax(text.text, docType, isDark),
                                OffsetMapping.Identity
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        // Line numbers gutter
                        Column(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            lines.indices.forEach { i ->
                                Text(
                                    text = "${i + 1}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        val editorModifier = if (wordWrap) {
                            Modifier.weight(1f).padding(vertical = 8.dp)
                        } else {
                            Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(vertical = 8.dp)
                        }
                        BasicTextField(
                            value = content,
                            onValueChange = {
                                updateContent(it)
                                if (docType == DocType.JSON) {
                                    val res = mainVm.textCodeService.validateAndFormatJson(it, minify = false)
                                    jsonStatus = res.isValid to res.message
                                }
                            },
                            textStyle = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            ),
                            visualTransformation = syntaxVisual,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = editorModifier
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownPreviewPane(content: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        content.lines().forEach { line ->
            when {
                line.startsWith("# ") -> Text(line.drop(2), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                line.startsWith("## ") -> Text(line.drop(3), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                line.startsWith("### ") -> Text(line.drop(4), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                line.startsWith("> ") -> Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Text(line.drop(2), modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                }
                line.startsWith("- ") || line.startsWith("* ") -> Text("•  ${line.drop(2)}", style = MaterialTheme.typography.bodyLarge)
                else -> Text(line, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
