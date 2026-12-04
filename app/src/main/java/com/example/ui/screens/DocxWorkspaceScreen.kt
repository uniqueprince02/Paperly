package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.BlockAlignment
import com.example.model.RichBlock
import com.example.model.RichBlockType
import com.example.service.DocxRenderedHtml
import com.example.service.FileHelperService
import com.example.ui.components.DocumentPageIndicator
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.GlassFloatingPill
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LoadingStateView
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.components.ShareUnsavedChoiceSheet
import com.example.ui.components.SignaturePadDialog
import com.example.ui.components.UnsavedChangesDialog
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.components.documentPageKeyShortcuts
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocxWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()

    val blocks = remember { mutableStateListOf<RichBlock>() }
    val undoStack = remember { ArrayDeque<List<RichBlock>>() }
    val redoStack = remember { ArrayDeque<List<RichBlock>>() }

    var activeBlockIdx by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isDirty by remember { mutableStateOf(false) }

    // View mode (faithful formatted document) vs Edit mode
    var isEditMode by remember { mutableStateOf(false) }
    var startedAsBlankDoc by remember { mutableStateOf(false) }
    var fitLandscape by remember { mutableStateOf(false) }
    var renderedHtml by remember { mutableStateOf<DocxRenderedHtml?>(null) }

    // View mode zoom + search
    var viewZoomScale by remember { mutableFloatStateOf(1f) }
    var showViewerSearch by remember { mutableStateOf(false) }
    var viewerSearchQuery by remember { mutableStateOf("") }
    var viewerSearchStatus by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var baselineScale by remember { mutableFloatStateOf(0f) }
    var currentWebScale by remember { mutableFloatStateOf(1f) }
    var webScrollY by remember { mutableIntStateOf(0) }
    var webContentHeightPx by remember { mutableIntStateOf(1) }
    var webViewWidthPx by remember { mutableIntStateOf(1) }
    var webViewHeightPx by remember { mutableIntStateOf(1) }
    var openGoToDialog by remember { mutableStateOf(false) }

    // Edit mode zoom + tools
    var editZoomScale by remember { mutableFloatStateOf(1f) }
    var editPanOffset by remember { mutableStateOf(Offset.Zero) }
    var pagePreviewMode by remember { mutableStateOf(true) }
    var showFindReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var showOutlineSheet by remember { mutableStateOf(false) }
    var showStyleSheet by remember { mutableStateOf(false) }
    var showSignatureDialog by remember { mutableStateOf(false) }
    var replacingImageBlockIdx by remember { mutableStateOf<Int?>(null) }
    var replacingSignatureBlockIdx by remember { mutableStateOf<Int?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showShareChoiceSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var linkPromptBlockIdx by remember { mutableStateOf<Int?>(null) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val isImmersiveZoomed = if (isEditMode) editZoomScale > 1.05f else viewZoomScale > 1.05f

    val editMediaDir = remember(session?.id) {
        File(context.cacheDir, "docx_edit_media_${session?.id ?: "active"}").apply { mkdirs() }
    }

    fun copyPickedUriToEditMedia(uri: Uri): String? = runCatching {
        editMediaDir.mkdirs()
        val rawFile = File(editMediaDir, "picked_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { inp ->
            rawFile.outputStream().use { out -> inp.copyTo(out) }
        }
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(rawFile.absolutePath, boundsOpts)
        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        if (maxDim > 1600) {
            var sample = 1
            while (maxDim / sample > 1600) sample *= 2
            val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val scaled = BitmapFactory.decodeFile(rawFile.absolutePath, decOpts)
            if (scaled != null) {
                val outFile = File(editMediaDir, "img_${System.currentTimeMillis()}.jpg")
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                }
                scaled.recycle()
                rawFile.delete()
                return@runCatching outFile.absolutePath
            }
        }
        rawFile.absolutePath
    }.getOrNull()

    fun saveSignatureBitmapToMedia(bmp: Bitmap): String? = runCatching {
        editMediaDir.mkdirs()
        val outFile = File(editMediaDir, "sig_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        outFile.absolutePath
    }.getOrNull()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) {
            replacingImageBlockIdx = null
            return@rememberLauncherForActivityResult
        }
        val path = copyPickedUriToEditMedia(uri)
        if (path != null) {
            val replaceIdx = replacingImageBlockIdx
            replacingImageBlockIdx = null
            // Push undo before mutating blocks
            undoStack.addLast(blocks.toList())
            redoStack.clear()
            isDirty = true
            if (replaceIdx != null && replaceIdx in blocks.indices) {
                blocks[replaceIdx] = blocks[replaceIdx].copy(
                    imagePath = path,
                    imageRotationDeg = 0,
                    isSignature = false
                )
                activeBlockIdx = replaceIdx
            } else {
                val insertAt = (activeBlockIdx + 1).coerceIn(0, blocks.size)
                blocks.add(
                    insertAt,
                    RichBlock(
                        type = RichBlockType.IMAGE,
                        imagePath = path,
                        imageWidthPercent = 85,
                        alignment = BlockAlignment.CENTER,
                        isSignature = false
                    )
                )
                activeBlockIdx = insertAt
            }
        } else {
            replacingImageBlockIdx = null
            mainVm.showToast("Could not load selected image")
        }
    }

    LaunchedEffect(session?.id) {
        val file = session?.workingFile ?: return@LaunchedEffect
        isLoading = true
        loadError = null
        isDirty = false
        viewZoomScale = 1f
        editZoomScale = 1f
        editPanOffset = Offset.Zero
        baselineScale = 0f

        runCatching {
            val parsed = mainVm.docxService.readDocx(file, editMediaDir)
            val isBlank = parsed.size == 1 && parsed.first().text.isBlank() &&
                (session?.fileName.orEmpty().startsWith("Untitled", ignoreCase = true) ||
                    session?.fileName.orEmpty().startsWith("New_", ignoreCase = true))
            val mediaDir = File(context.cacheDir, "docx_media_${session?.id ?: "active"}")
            val htmlDoc = mainVm.docxService.renderDocxToHtmlDocument(file, mediaDir, fitLandscape)
            Triple(parsed, isBlank, htmlDoc)
        }.onSuccess { (parsed, isBlank, htmlDoc) ->
            blocks.clear()
            blocks.addAll(parsed)
            startedAsBlankDoc = isBlank
            isEditMode = isBlank
            renderedHtml = htmlDoc
            isLoading = false
        }.onFailure {
            loadError = it.message ?: "Unable to parse DOCX file."
            isLoading = false
        }
    }

    // Re-render HTML when switching fitLandscape or returning from Edit mode
    LaunchedEffect(fitLandscape, isEditMode) {
        val file = session?.workingFile ?: return@LaunchedEffect
        if (!isEditMode && !isLoading && loadError == null) {
            baselineScale = 0f
            viewZoomScale = 1f
            renderedHtml = if (isDirty) {
                mainVm.docxService.renderBlocksToHtmlDocument(blocks.toList(), fitLandscape)
            } else {
                val mediaDir = File(context.cacheDir, "docx_media_${session?.id ?: "active"}")
                runCatching {
                    mainVm.docxService.renderDocxToHtmlDocument(file, mediaDir, fitLandscape)
                }.getOrElse {
                    mainVm.docxService.renderBlocksToHtmlDocument(blocks.toList(), fitLandscape)
                }
            }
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
        when {
            isEditMode && !startedAsBlankDoc -> {
                editZoomScale = 1f
                editPanOffset = Offset.Zero
                isEditMode = false
            }
            isDirty -> showUnsavedDialog = true
            else -> onNavigateBack()
        }
    }
    BackHandler(onBack = handleBack)

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            onDiscard = { showUnsavedDialog = false; onNavigateBack() },
            onKeepEditing = { showUnsavedDialog = false }
        )
    }

    if (showRenameDialog) {
        RenameDocumentDialog(
            currentFullName = session?.fileName ?: "Document.docx",
            onConfirm = { newName ->
                showRenameDialog = false
                mainVm.renameActiveSession(newName)
            },
            onDismiss = { showRenameDialog = false }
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

    if (showSignatureDialog) {
        SignaturePadDialog(
            onDismiss = {
                showSignatureDialog = false
                replacingSignatureBlockIdx = null
            },
            onConfirmBitmap = { bmp ->
                val path = saveSignatureBitmapToMedia(bmp)
                bmp.recycle()
                showSignatureDialog = false
                if (path != null) {
                    val replaceIdx = replacingSignatureBlockIdx
                    replacingSignatureBlockIdx = null
                    pushUndo()
                    if (replaceIdx != null && replaceIdx in blocks.indices) {
                        blocks[replaceIdx] = blocks[replaceIdx].copy(
                            imagePath = path,
                            imageRotationDeg = 0,
                            isSignature = true
                        )
                        activeBlockIdx = replaceIdx
                    } else {
                        val insertAt = (activeBlockIdx + 1).coerceIn(0, blocks.size)
                        blocks.add(
                            insertAt,
                            RichBlock(
                                type = RichBlockType.IMAGE,
                                imagePath = path,
                                imageWidthPercent = 45,
                                alignment = BlockAlignment.END,
                                isSignature = true
                            )
                        )
                        activeBlockIdx = insertAt
                    }
                } else {
                    replacingSignatureBlockIdx = null
                    mainVm.showToast("Could not save signature")
                }
            }
        )
    }

    if (showStyleSheet) {
        val activeBlock = blocks.getOrNull(activeBlockIdx)
        DocxTypographyAndColorSheet(
            block = activeBlock,
            onDismiss = { showStyleSheet = false },
            onSelectFont = { fontName ->
                if (activeBlock != null) {
                    pushUndo()
                    blocks[activeBlockIdx] = activeBlock.copy(fontFamilyName = fontName)
                }
            },
            onChangeFontSize = { newSize ->
                if (activeBlock != null) {
                    pushUndo()
                    blocks[activeBlockIdx] = activeBlock.copy(fontSizeSp = newSize.coerceIn(10, 36))
                }
            },
            onSelectTextColor = { hex ->
                if (activeBlock != null) {
                    pushUndo()
                    blocks[activeBlockIdx] = activeBlock.copy(textColorHex = hex)
                }
            },
            onSelectHighlight = { hex ->
                if (activeBlock != null) {
                    pushUndo()
                    blocks[activeBlockIdx] = activeBlock.copy(highlightColorHex = hex)
                }
            },
            onApplyToAllTextBlocks = {
                if (activeBlock != null) {
                    pushUndo()
                    for (i in blocks.indices) {
                        val b = blocks[i]
                        if (b.type != RichBlockType.IMAGE && b.type != RichBlockType.HORIZONTAL_RULE && b.type != RichBlockType.TABLE) {
                            blocks[i] = b.copy(
                                fontFamilyName = activeBlock.fontFamilyName,
                                textColorHex = activeBlock.textColorHex,
                                highlightColorHex = activeBlock.highlightColorHex
                            )
                        }
                    }
                    mainVm.showToast("Applied font & color to all text")
                }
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

    val exportAsPdf: () -> Unit = {
        mainVm.runTask("Exporting PDF", "Rendering pages...") {
            val out = mainVm.fileHelper.createTempFile("doc", "pdf")
            mainVm.docxService.exportToPdf(blocks.toList(), out)
            mainVm.requestSaveAs(out, mainVm.reservePaperlyName("pdf").fullFileName, "application/pdf")
        }
    }

    val shareOriginalDocx: () -> Unit = {
        val targetName = session?.fileName ?: "document.docx"
        val orig = session?.originalFile ?: session?.workingFile
        if (orig != null) {
            mainVm.shareFile(orig, "docx", exactFileName = targetName)
        }
    }

    val shareEditedDocx: () -> Unit = {
        val targetName = session?.fileName ?: "document.docx"
        mainVm.runTask("Preparing Share", "Packaging DOCX...") {
            val out = mainVm.fileHelper.createTempFile("share", "docx")
            mainVm.docxService.writeDocx(blocks.toList(), out)
            mainVm.shareFile(out, "docx", exactFileName = targetName)
        }
    }

    val shareDocx: () -> Unit = {
        val targetName = session?.fileName ?: "document.docx"
        val file = session?.workingFile
        when {
            !isDirty && file != null -> mainVm.shareFile(file, "docx", exactFileName = targetName)
            isDirty && session?.sourceUri != null -> showShareChoiceSheet = true
            else -> shareEditedDocx()
        }
    }

    if (showShareChoiceSheet) {
        ShareUnsavedChoiceSheet(
            fileName = session?.fileName ?: "document.docx",
            onDismiss = { showShareChoiceSheet = false },
            onShareOriginal = shareOriginalDocx,
            onShareEdited = shareEditedDocx
        )
    }

    if (showExportSheet) {
        val baseName = session?.fileName ?: "document.docx"
        ExportBottomSheet(
            fileName = baseName,
            onDismiss = { showExportSheet = false },
            onSaveCopyAs = {
                mainVm.runTask("Saving DOCX", "Packaging document...") {
                    val out = mainVm.fileHelper.createTempFile("doc", "docx")
                    if (!isDirty && session?.workingFile != null) {
                        session!!.workingFile.copyTo(out, overwrite = true)
                    } else {
                        mainVm.docxService.writeDocx(blocks.toList(), out)
                    }
                    mainVm.requestSaveAs(out, mainVm.reservePaperlyName("docx").fullFileName, FileHelperService.mimeForExtension("docx"))
                }
            },
            onShare = shareDocx,
            extraActions = listOf(
                "Export as PDF" to exportAsPdf,
                "Export as HTML" to {
                    val out = mainVm.fileHelper.createTempFile("doc", "html")
                    val htmlStr = renderedHtml?.html ?: mainVm.docxService.exportToHtml(blocks.toList())
                    out.writeText(htmlStr)
                    mainVm.requestSaveAs(out, mainVm.reservePaperlyName("html").fullFileName, "text/html")
                },
                "Export as Markdown (.md)" to {
                    val out = mainVm.fileHelper.createTempFile("doc", "md")
                    out.writeText(mainVm.docxService.exportToMarkdown(blocks.toList()))
                    mainVm.requestSaveAs(out, mainVm.reservePaperlyName("md").fullFileName, "text/markdown")
                },
                "Export as Plain Text (.txt)" to {
                    val out = mainVm.fileHelper.createTempFile("doc", "txt")
                    out.writeText(mainVm.docxService.exportToPlainText(blocks.toList()))
                    mainVm.requestSaveAs(out, mainVm.reservePaperlyName("txt").fullFileName, "text/plain")
                }
            )
        )
    }

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion,
        subtle = true
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                AnimatedVisibility(
                    visible = !isImmersiveZoomed,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    if (isEditMode) {
                        WorkspaceTopBar(
                            fileName = session?.fileName ?: "Document.docx",
                            sizeBytes = session?.sizeBytes ?: 0L,
                            isDirty = isDirty,
                            onBack = handleBack,
                            canUndo = undoStack.isNotEmpty(),
                            canRedo = redoStack.isNotEmpty(),
                            onUndo = { undo() },
                            onRedo = { redo() },
                            onRenameClick = { showRenameDialog = true },
                            onExportClick = { showExportSheet = true }
                        )
                    } else {
                        DocxViewerTopBar(
                            fileName = session?.fileName ?: "Document.docx",
                            sizeBytes = session?.sizeBytes ?: 0L,
                            isDirty = isDirty,
                            isDark = isDark,
                            reduceTransparency = a11y.reduceTransparency,
                            onBack = handleBack,
                            onRenameClick = { showRenameDialog = true },
                            onPdfExport = exportAsPdf,
                            onMoreExport = { showExportSheet = true }
                        )
                    }
                }
            },
            bottomBar = {
                AnimatedVisibility(
                    visible = !isEditMode && !isLoading && loadError == null && !isImmersiveZoomed,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    DocxViewerBottomBar(
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        fitLandscape = fitLandscape,
                        searchOpen = showViewerSearch,
                        onEdit = { isEditMode = true },
                        onToggleLandscape = { fitLandscape = !fitLandscape },
                        onToggleSearch = {
                            showViewerSearch = !showViewerSearch
                            if (!showViewerSearch) {
                                webViewRef?.clearMatches()
                                viewerSearchQuery = ""
                                viewerSearchStatus = ""
                            }
                        },
                        onShare = shareDocx
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when {
                    isLoading -> LoadingStateView("Opening document...")
                    loadError != null -> ErrorStateView(loadError!!, onBack = onNavigateBack)
                    !isEditMode -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            AnimatedVisibility(
                                visible = showViewerSearch && !isImmersiveZoomed,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Surface(
                                    color = glassBarContainerColor(isDark, a11y.reduceTransparency),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = viewerSearchQuery,
                                            onValueChange = { q ->
                                                viewerSearchQuery = q
                                                if (q.isBlank()) {
                                                    webViewRef?.clearMatches()
                                                    viewerSearchStatus = ""
                                                } else {
                                                    webViewRef?.findAllAsync(q)
                                                }
                                            },
                                            placeholder = { Text("Find in document...") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (viewerSearchStatus.isNotBlank()) {
                                            Text(viewerSearchStatus, style = MaterialTheme.typography.labelMedium)
                                        }
                                        IconButton(onClick = { webViewRef?.findNext(false) }) {
                                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match")
                                        }
                                        IconButton(onClick = { webViewRef?.findNext(true) }) {
                                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match")
                                        }
                                        IconButton(onClick = {
                                            showViewerSearch = false
                                            viewerSearchQuery = ""
                                            viewerSearchStatus = ""
                                            webViewRef?.clearMatches()
                                        }) {
                                            Icon(Icons.Default.Close, contentDescription = "Close search")
                                        }
                                    }
                                }
                            }

                            val doc = renderedHtml
                            val aspectPageHeightPx = if (!fitLandscape && doc != null && webViewWidthPx > 0) {
                                (webViewWidthPx * (doc.pageHeightPt / doc.pageWidthPt.coerceAtLeast(1f))).roundToInt().coerceAtLeast(1)
                            } else {
                                webViewHeightPx.coerceAtLeast(1)
                            }
                            val declaredPageCount = (doc?.pageCount ?: 1).coerceAtLeast(1)
                            val webTotalPages = if (!fitLandscape && declaredPageCount == 1 && webContentHeightPx <= (aspectPageHeightPx * 1.12f).roundToInt()) {
                                1
                            } else {
                                maxOf(
                                    declaredPageCount,
                                    ((webContentHeightPx - 16).coerceAtLeast(1) + aspectPageHeightPx - 1) / aspectPageHeightPx
                                ).coerceAtLeast(1)
                            }
                            val webCurrentPage = if (webTotalPages <= 1) {
                                1
                            } else {
                                ((webScrollY + aspectPageHeightPx / 3) / aspectPageHeightPx + 1).coerceIn(1, webTotalPages)
                            }
                            val jumpWebPageZeroBased: (Int) -> Unit = { idx ->
                                val clamped = idx.coerceIn(0, (webTotalPages - 1).coerceAtLeast(0))
                                val maxScroll = (webContentHeightPx - webViewHeightPx.coerceAtLeast(1)).coerceAtLeast(0)
                                val targetY = (clamped * aspectPageHeightPx).coerceIn(0, maxScroll)
                                webViewRef?.scrollTo(0, targetY)
                                webScrollY = targetY
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .documentPageKeyShortcuts(
                                        currentZeroBased = webCurrentPage - 1,
                                        totalPages = webTotalPages,
                                        onSelectPageZeroBased = jumpWebPageZeroBased,
                                        onOpenGoToDialog = { openGoToDialog = true }
                                    )
                            ) {
                                if (doc != null) {
                                    DocxWebPageViewer(
                                        renderedHtml = doc,
                                        fitLandscape = fitLandscape,
                                        onWebViewReady = { webViewRef = it },
                                        onSearchMatchesUpdated = { active, total ->
                                            viewerSearchStatus = if (total == 0) "0 hits" else "${active + 1}/$total"
                                        },
                                        onScaleRatioChanged = { ratio, base, cur ->
                                            baselineScale = base
                                            currentWebScale = cur
                                            viewZoomScale = ratio
                                        },
                                        onScrollMetricsChanged = { sy, contentH, viewW, viewH ->
                                            webScrollY = sy
                                            webContentHeightPx = contentH
                                            webViewWidthPx = viewW
                                            webViewHeightPx = viewH
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                DocumentPageIndicator(
                                    currentPageOneBased = webCurrentPage,
                                    totalPages = webTotalPages,
                                    isDark = isDark,
                                    reduceMotion = a11y.reduceMotion,
                                    reduceTransparency = a11y.reduceTransparency,
                                    onSelectPageZeroBased = jumpWebPageZeroBased,
                                    externalGoToDialogOpen = openGoToDialog,
                                    onDismissExternalGoToDialog = { openGoToDialog = false }
                                )

                                if (viewZoomScale > 1.05f) {
                                    GlassFloatingPill(
                                        text = "${(viewZoomScale * 100).roundToInt()}% • Reset",
                                        isDark = isDark,
                                        reduceTransparency = a11y.reduceTransparency,
                                        onClick = {
                                            val wv = webViewRef
                                            if (wv != null && baselineScale > 0f && currentWebScale > baselineScale) {
                                                val factor = (baselineScale / currentWebScale).coerceIn(0.15f, 1f)
                                                wv.zoomBy(factor)
                                            }
                                            viewZoomScale = 1f
                                        },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .statusBarsPadding()
                                            .padding(14.dp)
                                            .testTag("docx_reset_zoom_pill")
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        // Edit Mode
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                        ) {
                            val cur = blocks.getOrNull(activeBlockIdx)
                            AnimatedVisibility(
                                visible = editZoomScale <= 1.05f,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Surface(
                                    color = glassBarContainerColor(isDark, a11y.reduceTransparency),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                             if (!startedAsBlankDoc) {
                                                FilterChip(
                                                    selected = false,
                                                    onClick = {
                                                        editZoomScale = 1f
                                                        editPanOffset = Offset.Zero
                                                        isEditMode = false
                                                    },
                                                    leadingIcon = {
                                                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    },
                                                    label = { Text("View Page") },
                                                    modifier = Modifier.testTag("docx_switch_to_view_button")
                                                )
                                                Spacer(Modifier.width(4.dp))
                                            }

                                            // Font Family & Size selector chip
                                            FilterChip(
                                                selected = showStyleSheet,
                                                onClick = { showStyleSheet = true },
                                                leadingIcon = {
                                                    Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
                                                },
                                                label = {
                                                    Text("${cur?.fontFamilyName ?: "Sans"} ${cur?.fontSizeSp ?: 16}")
                                                },
                                                modifier = Modifier.testTag("docx_font_picker_chip")
                                            )

                                            Spacer(Modifier.width(2.dp))

                                            // Color & Highlight button with live ink dot
                                            val curColor = parseColorSafe(cur?.textColorHex, Color(0xFF1F1A17))
                                            FilterChip(
                                                selected = false,
                                                onClick = { showStyleSheet = true },
                                                leadingIcon = {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(curColor)
                                                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                                    )
                                                },
                                                label = { Text("Color") },
                                                modifier = Modifier.testTag("docx_color_picker_chip")
                                            )

                                            Spacer(Modifier.width(2.dp))

                                            // Insert Image via Photo Picker
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    replacingImageBlockIdx = null
                                                    photoPickerLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                                },
                                                label = { Text("Image") },
                                                modifier = Modifier.testTag("docx_insert_image_chip")
                                            )

                                            Spacer(Modifier.width(2.dp))

                                            // Insert Signature via Signature Pad
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    replacingSignatureBlockIdx = null
                                                    showSignatureDialog = true
                                                },
                                                leadingIcon = {
                                                    Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                                                },
                                                label = { Text("Sign") },
                                                modifier = Modifier.testTag("docx_insert_signature_chip")
                                            )

                                            Spacer(Modifier.width(4.dp))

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
                                                        if (cur != null && cur.type != RichBlockType.IMAGE) {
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
                                                if (cur != null && cur.type != RichBlockType.IMAGE) { pushUndo(); blocks[activeBlockIdx] = cur.copy(type = RichBlockType.BULLET_ITEM) }
                                            }) { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, "Bullet List") }

                                            IconButton(onClick = {
                                                if (cur != null && cur.type != RichBlockType.IMAGE) { pushUndo(); blocks[activeBlockIdx] = cur.copy(type = RichBlockType.NUMBERED_ITEM) }
                                            }) { Icon(Icons.Default.FormatListNumbered, "Numbered List") }

                                            IconButton(onClick = {
                                                if (cur != null && cur.type != RichBlockType.IMAGE) { pushUndo(); blocks[activeBlockIdx] = cur.copy(type = RichBlockType.BLOCKQUOTE) }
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
                                                Icon(Icons.Default.Preview, "Margin Guides", tint = if (pagePreviewMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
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
                                        HorizontalDivider(color = glassBarHairlineColor(isDark))
                                    }
                                }
                            }

                            // Pinch-zoomable Document Editor Canvas
                            var viewportW by remember { mutableFloatStateOf(1f) }
                            var viewportH by remember { mutableFloatStateOf(1f) }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .onSizeChanged {
                                        viewportW = it.width.toFloat().coerceAtLeast(1f)
                                        viewportH = it.height.toFloat().coerceAtLeast(1f)
                                    }
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                            do {
                                                val event = awaitPointerEvent()
                                                val pressedCount = event.changes.count { it.pressed }
                                                val z = event.calculateZoom()
                                                val pan = event.calculatePan()
                                                if (pressedCount >= 2 || (editZoomScale > 1.05f && pan != Offset.Zero)) {
                                                    if (pressedCount >= 2 || z != 1f) {
                                                        val newZoom = (editZoomScale * z).coerceIn(1f, 3.5f)
                                                        editZoomScale = if (newZoom < 1.03f) 1f else newZoom
                                                        val maxX = viewportW * (editZoomScale - 1f) / 2f
                                                        val maxY = viewportH * (editZoomScale - 1f) / 2f
                                                        editPanOffset = if (editZoomScale <= 1.05f) {
                                                            Offset.Zero
                                                        } else {
                                                            Offset(
                                                                (editPanOffset.x + pan.x).coerceIn(-maxX, maxX),
                                                                (editPanOffset.y + pan.y).coerceIn(-maxY, maxY)
                                                            )
                                                        }
                                                        event.changes.forEach { it.consume() }
                                                    } else if (editZoomScale > 1.05f && kotlin.math.abs(pan.x) > kotlin.math.abs(pan.y)) {
                                                        val maxX = viewportW * (editZoomScale - 1f) / 2f
                                                        editPanOffset = editPanOffset.copy(
                                                            x = (editPanOffset.x + pan.x).coerceIn(-maxX, maxX)
                                                        )
                                                        event.changes.forEach { it.consume() }
                                                    }
                                                }
                                            } while (event.changes.any { it.pressed })
                                        }
                                    }
                            ) {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = editZoomScale
                                            scaleY = editZoomScale
                                            translationX = editPanOffset.x
                                            translationY = editPanOffset.y
                                        }
                                ) {
                                    item {
                                        Surface(
                                            color = Color.White,
                                            contentColor = Color(0xFF1F1A17),
                                            shape = RoundedCornerShape(3.dp),
                                            border = BorderStroke(1.dp, if (isDark) Color(0xFF424242) else Color(0xFFBDBDBD)),
                                            shadowElevation = 6.dp,
                                            modifier = Modifier
                                                .widthIn(max = 680.dp)
                                                .fillMaxWidth()
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .drawBehind {
                                                        if (pagePreviewMode) {
                                                            val padPx = 22.dp.toPx()
                                                            val armPx = 14.dp.toPx()
                                                            val strokePx = 1.2.dp.toPx()
                                                            val markColor = Color(0xFFC8C8C8)
                                                            val r = size.width - padPx
                                                            val b = size.height - padPx
                                                            // Top-left L mark
                                                            drawLine(markColor, Offset(padPx - armPx, padPx), Offset(padPx, padPx), strokePx)
                                                            drawLine(markColor, Offset(padPx, padPx - armPx), Offset(padPx, padPx), strokePx)
                                                            // Top-right L mark
                                                            drawLine(markColor, Offset(r, padPx), Offset(r + armPx, padPx), strokePx)
                                                            drawLine(markColor, Offset(r, padPx - armPx), Offset(r, padPx), strokePx)
                                                            // Bottom-left L mark
                                                            drawLine(markColor, Offset(padPx - armPx, b), Offset(padPx, b), strokePx)
                                                            drawLine(markColor, Offset(padPx, b), Offset(padPx, b + armPx), strokePx)
                                                            // Bottom-right L mark
                                                            drawLine(markColor, Offset(r, b), Offset(r + armPx, b), strokePx)
                                                            drawLine(markColor, Offset(r, b), Offset(r, b + armPx), strokePx)
                                                        }
                                                    }
                                                    .padding(if (pagePreviewMode) 28.dp else 16.dp)
                                            ) {
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    blocks.forEachIndexed { idx, block ->
                                                        DocxBlockRow(
                                                            index = idx,
                                                            block = block,
                                                            isActive = idx == activeBlockIdx,
                                                            canDelete = blocks.size > 1,
                                                            onSelect = { activeBlockIdx = idx },
                                                            onChange = { updated ->
                                                                isDirty = true
                                                                blocks[idx] = updated
                                                            },
                                                            onChangeWithUndo = { updated ->
                                                                pushUndo()
                                                                blocks[idx] = updated
                                                            },
                                                            onReplaceImage = {
                                                                if (block.isSignature) {
                                                                    replacingSignatureBlockIdx = idx
                                                                    showSignatureDialog = true
                                                                } else {
                                                                    replacingImageBlockIdx = idx
                                                                    photoPickerLauncher.launch(
                                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                                    )
                                                                }
                                                            },
                                                            onDelete = {
                                                                if (blocks.size > 1) {
                                                                    pushUndo()
                                                                    blocks.removeAt(idx)
                                                                    activeBlockIdx = (idx - 1).coerceAtLeast(0)
                                                                } else if (block.type == RichBlockType.IMAGE) {
                                                                    pushUndo()
                                                                    blocks[0] = RichBlock(text = "")
                                                                }
                                                            }
                                                        )
                                                    }

                                                    Spacer(Modifier.height(6.dp))
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        OutlinedButton(
                                                            onClick = {
                                                                pushUndo()
                                                                blocks.add(RichBlock(text = ""))
                                                                activeBlockIdx = blocks.lastIndex
                                                            },
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Text", maxLines = 1)
                                                        }
                                                        OutlinedButton(
                                                            onClick = {
                                                                replacingImageBlockIdx = null
                                                                photoPickerLauncher.launch(
                                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                                )
                                                            },
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Image", maxLines = 1)
                                                        }
                                                        OutlinedButton(
                                                            onClick = {
                                                                replacingSignatureBlockIdx = null
                                                                showSignatureDialog = true
                                                            },
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Sign", maxLines = 1)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                val blocksPerPage = 8
                                val editTotalPages = ((blocks.size - 1).coerceAtLeast(0) / blocksPerPage + 1).coerceAtLeast(1)
                                val editCurrentPage = (activeBlockIdx / blocksPerPage + 1).coerceIn(1, editTotalPages)

                                DocumentPageIndicator(
                                    currentPageOneBased = editCurrentPage,
                                    totalPages = editTotalPages,
                                    isDark = isDark,
                                    reduceMotion = a11y.reduceMotion,
                                    reduceTransparency = a11y.reduceTransparency,
                                    onSelectPageZeroBased = { pageIdx ->
                                        val targetBlock = (pageIdx * blocksPerPage).coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
                                        activeBlockIdx = targetBlock
                                        scope.launch { listState.animateScrollToItem(0) }
                                    }
                                )

                                if (editZoomScale > 1.05f) {
                                    GlassFloatingPill(
                                        text = "${(editZoomScale * 100).roundToInt()}% • Reset",
                                        isDark = isDark,
                                        reduceTransparency = a11y.reduceTransparency,
                                        onClick = {
                                            editZoomScale = 1f
                                            editPanOffset = Offset.Zero
                                        },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .statusBarsPadding()
                                            .padding(14.dp)
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = editZoomScale <= 1.05f,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Surface(
                                    color = glassBarContainerColor(isDark, a11y.reduceTransparency),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        HorizontalDivider(color = glassBarHairlineColor(isDark))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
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
            }
        }
    }
}

@Composable
private fun DocxViewerTopBar(
    fileName: String,
    sizeBytes: Long,
    isDirty: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onBack: () -> Unit,
    onRenameClick: () -> Unit,
    onPdfExport: () -> Unit,
    onMoreExport: () -> Unit
) {
    val bg = glassBarContainerColor(isDark = isDark, reduceTransparency = reduceTransparency)
    val hairline = glassBarHairlineColor(isDark = isDark)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("docx_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = FileHelperService.formatBytes(sizeBytes) + if (isDirty) " • Edited" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            IconButton(
                onClick = onRenameClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("docx_rename_button")
            ) {
                Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename file")
            }
            IconButton(
                onClick = onPdfExport,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("docx_quick_pdf_button")
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = "Export as PDF")
            }
            IconButton(
                onClick = onMoreExport,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("docx_more_export_button")
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = "Save or Export options")
            }
        }
        HorizontalDivider(color = hairline)
    }
}

@Composable
private fun DocxViewerBottomBar(
    isDark: Boolean,
    reduceTransparency: Boolean,
    fitLandscape: Boolean,
    searchOpen: Boolean,
    onEdit: () -> Unit,
    onToggleLandscape: () -> Unit,
    onToggleSearch: () -> Unit,
    onShare: () -> Unit
) {
    val bg = glassBarContainerColor(isDark = isDark, reduceTransparency = reduceTransparency)
    val hairline = glassBarHairlineColor(isDark = isDark)
    Surface(
        color = bg,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = hairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DocxBottomActionItem(
                    icon = Icons.Default.Edit,
                    label = "Edit",
                    selected = false,
                    onClick = onEdit,
                    modifier = Modifier.weight(1f).testTag("docx_edit_action")
                )
                DocxBottomActionItem(
                    icon = if (fitLandscape) Icons.Default.FitScreen else Icons.Default.ScreenRotation,
                    label = if (fitLandscape) "Page Fit" else "Landscape",
                    selected = fitLandscape,
                    onClick = onToggleLandscape,
                    modifier = Modifier.weight(1f).testTag("docx_landscape_action")
                )
                DocxBottomActionItem(
                    icon = Icons.Default.Search,
                    label = "Search",
                    selected = searchOpen,
                    onClick = onToggleSearch,
                    modifier = Modifier.weight(1f).testTag("docx_search_action")
                )
                DocxBottomActionItem(
                    icon = Icons.Default.Share,
                    label = "Share",
                    selected = false,
                    onClick = onShare,
                    modifier = Modifier.weight(1f).testTag("docx_share_action")
                )
            }
        }
    }
}

@Composable
private fun DocxBottomActionItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DocxWebPageViewer(
    renderedHtml: DocxRenderedHtml,
    fitLandscape: Boolean,
    onWebViewReady: (WebView) -> Unit,
    onSearchMatchesUpdated: (activeOrdinal: Int, totalMatches: Int) -> Unit,
    onScaleRatioChanged: (ratio: Float, baseScale: Float, curScale: Float) -> Unit,
    onScrollMetricsChanged: (scrollY: Int, contentHeightPx: Int, viewWidthPx: Int, viewHeightPx: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var baseScale by remember { mutableFloatStateOf(0f) }
    var pageFinished by remember { mutableStateOf(false) }
    var awaitingOverviewFit by remember { mutableStateOf(false) }
    val latestRendered by rememberUpdatedState(renderedHtml)
    val latestFitLandscape by rememberUpdatedState(fitLandscape)

    fun reportScrollMetrics(view: WebView) {
        @Suppress("DEPRECATION")
        val contentH = (view.contentHeight * view.scale).roundToInt().coerceAtLeast(view.height)
        onScrollMetricsChanged(
            view.scrollY,
            contentH,
            view.width.coerceAtLeast(1),
            view.height.coerceAtLeast(1)
        )
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                isVerticalScrollBarEnabled = true
                setInitialScale(0)
                settings.apply {
                    javaScriptEnabled = false
                    allowFileAccess = true
                    defaultTextEncodingName = "UTF-8"
                    builtInZoomControls = true
                    displayZoomControls = false
                    setSupportZoom(true)
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    textZoom = 100
                }
                setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                    onSearchMatchesUpdated(activeMatchOrdinal, numberOfMatches)
                }
                setOnScrollChangeListener { v, _, _, _, _ ->
                    (v as? WebView)?.let { reportScrollMetrics(it) }
                }
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        val v = view ?: return
                        v.post {
                            @Suppress("DEPRECATION")
                            val cur = v.scale.coerceAtLeast(0.1f)
                            val cssW = latestRendered.viewportCssWidthPx
                            if (!latestFitLandscape && cssW > 0 && v.width > 0) {
                                val expectedFit = (v.width.toFloat() / cssW.toFloat()).coerceIn(0.2f, 2.5f)
                                if (cur > expectedFit * 1.12f) {
                                    awaitingOverviewFit = true
                                    baseScale = expectedFit
                                    onScaleRatioChanged(1f, expectedFit, expectedFit)
                                    v.zoomBy((expectedFit / cur).coerceIn(0.15f, 1f))
                                    reportScrollMetrics(v)
                                    return@post
                                }
                            }
                            awaitingOverviewFit = false
                            baseScale = cur
                            pageFinished = true
                            onScaleRatioChanged(1f, cur, cur)
                            reportScrollMetrics(v)
                        }
                    }

                    override fun onScaleChanged(view: WebView?, oldScale: Float, newScale: Float) {
                        super.onScaleChanged(view, oldScale, newScale)
                        if (awaitingOverviewFit) {
                            awaitingOverviewFit = false
                            val anchor = newScale.coerceAtLeast(0.1f)
                            baseScale = anchor
                            pageFinished = true
                            onScaleRatioChanged(1f, anchor, anchor)
                        } else if (!pageFinished || baseScale <= 0f) {
                            baseScale = newScale.coerceAtLeast(0.1f)
                            onScaleRatioChanged(1f, baseScale, newScale)
                        } else {
                            val ratio = (newScale / baseScale).coerceAtLeast(0.5f)
                            onScaleRatioChanged(ratio, baseScale, newScale)
                        }
                        view?.let { reportScrollMetrics(it) }
                    }
                }
                onWebViewReady(this)
            }
        },
        update = { webView ->
            onWebViewReady(webView)
            val prevTag = webView.tag as? Int
            val newTag = renderedHtml.html.hashCode() * 31 + fitLandscape.hashCode()
            if (prevTag != newTag) {
                webView.tag = newTag
                baseScale = 0f
                pageFinished = false
                awaitingOverviewFit = false
                webView.setInitialScale(0)
                webView.loadDataWithBaseURL(
                    renderedHtml.baseUrl,
                    renderedHtml.html,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        },
        modifier = modifier
    )
}

@Composable
private fun DocxBlockRow(
    index: Int,
    block: RichBlock,
    isActive: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onChange: (RichBlock) -> Unit,
    onChangeWithUndo: (RichBlock) -> Unit,
    onReplaceImage: () -> Unit,
    onDelete: () -> Unit
) {
    val bgModifier = if (isActive) {
        Modifier.background(Color(0xFFC4501B).copy(alpha = 0.08f), RoundedCornerShape(6.dp))
    } else Modifier

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(bgModifier)
            .clickable(onClick = onSelect)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        when (block.type) {
            RichBlockType.IMAGE -> {
                val decodedBmp = remember(block.imagePath) {
                    val path = block.imagePath
                    if (path.isNullOrBlank() || !File(path).exists()) null
                    else runCatching {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(path, opts)
                        var sample = 1
                        val maxSide = maxOf(opts.outWidth, opts.outHeight)
                        while (maxSide / sample > 1200) sample *= 2
                        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                    }.getOrNull()
                }
                val hAlign = when (block.alignment) {
                    BlockAlignment.CENTER -> Alignment.CenterHorizontally
                    BlockAlignment.END -> Alignment.End
                    BlockAlignment.START -> Alignment.Start
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = hAlign,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(block.imageWidthPercent.coerceIn(20, 100) / 100f)
                            .clip(RoundedCornerShape(4.dp))
                            .then(
                                if (isActive) Modifier.border(1.5.dp, Color(0xFFC4501B), RoundedCornerShape(4.dp))
                                else Modifier
                            )
                            .clickable(onClick = onSelect)
                    ) {
                        if (decodedBmp != null) {
                            Image(
                                bitmap = decodedBmp.asImageBitmap(),
                                contentDescription = if (block.isSignature) "Signature" else "Document image",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { rotationZ = block.imageRotationDeg.toFloat() }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                                    .background(Color(0xFFF3EFEA)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (block.isSignature) "Signature unavailable" else "Image unavailable",
                                    color = Color(0xFF6B6560),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    if (isActive) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFF7F4F0), RoundedCornerShape(8.dp))
                                .border(1.dp, Color(0xFFE0D8CF), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (block.isSignature) "Signature" else "Image",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFC4501B),
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                                listOf(25, 50, 75, 100).forEach { pct ->
                                    FilterChip(
                                        selected = block.imageWidthPercent == pct,
                                        onClick = { onChangeWithUndo(block.copy(imageWidthPercent = pct)) },
                                        label = { Text("$pct%", color = Color(0xFF1F1A17)) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { onChangeWithUndo(block.copy(alignment = BlockAlignment.START)) }) {
                                    Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, contentDescription = "Align left", tint = Color(0xFF1F1A17))
                                }
                                IconButton(onClick = { onChangeWithUndo(block.copy(alignment = BlockAlignment.CENTER)) }) {
                                    Icon(Icons.Default.FormatAlignCenter, contentDescription = "Align center", tint = Color(0xFF1F1A17))
                                }
                                IconButton(onClick = { onChangeWithUndo(block.copy(alignment = BlockAlignment.END)) }) {
                                    Icon(Icons.AutoMirrored.Filled.FormatAlignRight, contentDescription = "Align right", tint = Color(0xFF1F1A17))
                                }
                                IconButton(onClick = {
                                    onChangeWithUndo(block.copy(imageRotationDeg = (block.imageRotationDeg + 90) % 360))
                                }) {
                                    Icon(Icons.Default.RotateRight, contentDescription = "Rotate 90 degrees", tint = Color(0xFF1F1A17))
                                }
                                TextButton(onClick = onReplaceImage) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF1F1A17))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Replace", color = Color(0xFF1F1A17))
                                }
                                TextButton(onClick = onDelete) {
                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFDC2626))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete", color = Color(0xFFDC2626))
                                }
                            }
                        }
                    }
                }
            }
            RichBlockType.HORIZONTAL_RULE -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(modifier = Modifier.weight(1f), thickness = 2.dp, color = Color(0xFFC4501B))
                    if (canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove rule", modifier = Modifier.size(16.dp), tint = Color(0xFF6B6560))
                        }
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
                        if (canDelete) {
                            TextButton(onClick = onDelete) { Text("Delete", color = Color(0xFFDC2626)) }
                        }
                    }
                }
            }
            else -> {
                val fontFam = docxEditorFontFamily(block.fontFamilyName)
                val inkColor = parseColorSafe(block.textColorHex, Color(0xFF1F1A17))
                val hlColor = block.highlightColorHex?.let { parseColorSafe(it, Color.Transparent) }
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
                        Text("• ", color = inkColor, fontFamily = fontFam, fontSize = block.fontSizeSp.sp, modifier = Modifier.padding(top = 1.dp))
                    } else if (block.type == RichBlockType.NUMBERED_ITEM) {
                        Text("${index + 1}. ", color = inkColor, fontFamily = fontFam, fontSize = block.fontSizeSp.sp, modifier = Modifier.padding(top = 1.dp))
                    } else if (block.type == RichBlockType.BLOCKQUOTE) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(26.dp)
                                .background(Color(0xFFC4501B))
                        )
                        Spacer(Modifier.width(8.dp))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (hlColor != null && hlColor != Color.Transparent) {
                                        Modifier.background(hlColor, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 2.dp)
                                    } else Modifier
                                )
                        ) {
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
                                    color = inkColor
                                ),
                                cursorBrush = SolidColor(Color(0xFFC4501B)),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (!block.linkUrl.isNullOrBlank()) {
                            Text(
                                block.linkUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF1B5E9E)
                            )
                        }
                    }

                    if (isActive && canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete block", modifier = Modifier.size(16.dp), tint = Color(0xFF8C827A))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DocxTypographyAndColorSheet(
    block: RichBlock?,
    onDismiss: () -> Unit,
    onSelectFont: (String) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onSelectTextColor: (String) -> Unit,
    onSelectHighlight: (String?) -> Unit,
    onApplyToAllTextBlocks: () -> Unit
) {
    val fonts = listOf("Sans", "Clean", "Serif", "Classic", "Mono", "Script")
    val textColors = listOf(
        "#1F1A17" to "Ink",
        "#374151" to "Slate",
        "#C4501B" to "Paperly",
        "#1D4ED8" to "Navy",
        "#0F766E" to "Teal",
        "#15803D" to "Forest",
        "#DC2626" to "Crimson",
        "#7C3AED" to "Violet",
        "#B45309" to "Amber",
        "#6B7280" to "Gray"
    )
    val highlights = listOf<Pair<String?, String>>(
        null to "None",
        "#FFF59D" to "Yellow",
        "#B9F6CA" to "Mint",
        "#B2EBF2" to "Cyan",
        "#FFCDD2" to "Rose",
        "#E1BEE7" to "Lavender",
        "#FFE0B2" to "Peach"
    )

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Font, Size & Color", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                TextButton(onClick = onDismiss) { Text("Done") }
            }

            // Font Family chips
            Text("Font Style", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                fonts.forEach { fontName ->
                    val selected = (block?.fontFamilyName ?: "Sans") == fontName
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFont(fontName) },
                        label = {
                            Text(
                                text = fontName,
                                fontFamily = docxEditorFontFamily(fontName),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            // Font Size
            val curSize = block?.fontSizeSp ?: 16
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Font Size: ${curSize}pt", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { onChangeFontSize(curSize - 2) }) { Text("A-") }
                    OutlinedButton(onClick = { onChangeFontSize(curSize + 2) }) { Text("A+") }
                }
            }

            // Text Color swatches
            Text("Text Color", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                textColors.forEach { (hex, label) ->
                    val swatchColor = parseColorSafe(hex, Color(0xFF1F1A17))
                    val selected = (block?.textColorHex ?: "#1F1A17").equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { onSelectTextColor(hex) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Default.Check, contentDescription = "$label selected", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // Highlight Color swatches
            Text("Highlight", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                highlights.forEach { (hex, label) ->
                    val swatchColor = if (hex == null) Color.White else parseColorSafe(hex, Color.Yellow)
                    val selected = block?.highlightColorHex?.equals(hex, ignoreCase = true) ?: (hex == null)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { onSelectHighlight(hex) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (hex == null) {
                            Icon(Icons.Default.Close, contentDescription = "No highlight", tint = Color(0xFF6B6560), modifier = Modifier.size(18.dp))
                        } else if (selected) {
                            Icon(Icons.Default.Check, contentDescription = "$label highlight selected", tint = Color(0xFF1F1A17), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onApplyToAllTextBlocks,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.FormatColorText, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Apply Font & Color to All Text")
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

private fun docxEditorFontFamily(fontFamilyName: String): FontFamily = when (fontFamilyName) {
    "Serif" -> FrauncesFontFamily
    "Classic" -> FontFamily.Serif
    "Mono" -> JetBrainsMonoFontFamily
    "Clean" -> FontFamily.SansSerif
    "Script" -> FontFamily.Cursive
    else -> PlusJakartaFontFamily
}

private fun parseColorSafe(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}
