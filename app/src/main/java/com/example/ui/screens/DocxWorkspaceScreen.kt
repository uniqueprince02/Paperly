package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.RichBlock
import com.example.model.RichBlockType
import com.example.service.DocxOoxmlEditor
import com.example.service.DocxRenderedHtml
import com.example.service.EditableBatchPatch
import com.example.service.FileHelperService
import com.example.service.MetafileRenderer
import com.example.service.SelectionStyleState
import com.example.service.TvCastManager
import com.example.ui.components.DocumentPageIndicator
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.GlassFloatingPill
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MessageType
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.components.ShareUnsavedChoiceSheet
import com.example.ui.components.SignaturePadDialog
import com.example.ui.components.TvCastSheet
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocxWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit,
    onOpenPaperlyHome: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()

    // Register bundled TTF asset loader for WMF/EMF GDI text & Equation 3.0 symbol rendering
    LaunchedEffect(context) {
        val fontCache = ConcurrentHashMap<String, Typeface>()
        fun loadAssetFont(fileName: String): Typeface? = fontCache[fileName] ?: runCatching {
            Typeface.createFromAsset(context.assets, "fonts/$fileName").also {
                fontCache[fileName] = it
            }
        }.getOrNull()

        MetafileRenderer.typefaceProvider = { faceName, bold, italic, isSymbolOrMath ->
            val lower = faceName.lowercase(Locale.US)
            val assetFile = when {
                isSymbolOrMath || "symbol" in lower || "mt extra" in lower || "math" in lower || "cambria math" in lower ->
                    "noto_sans_math.ttf"
                "times" in lower || "cambria" in lower || "georgia" in lower || "serif" in lower -> "tinos.ttf"
                "courier" in lower || "consolas" in lower || "mono" in lower -> "cousine.ttf"
                "arial" in lower || "helvetica" in lower || "tahoma" in lower || "verdana" in lower -> "arimo.ttf"
                else -> "carlito.ttf"
            }
            val base = loadAssetFont(assetFile)
            if (base != null && (bold || italic)) {
                val style = when {
                    bold && italic -> Typeface.BOLD_ITALIC
                    bold -> Typeface.BOLD
                    else -> Typeface.ITALIC
                }
                Typeface.create(base, style)
            } else {
                base
            }
        }
    }

    val draftFile = remember(session?.id) {
        File(context.cacheDir, "docx_draft_${session?.id ?: "active"}.docx")
    }
    val sessionOutFile = remember(session?.id) {
        File(context.cacheDir, "docx_session_${session?.id ?: "active"}.docx")
    }
    val editMediaDir = remember(session?.id) {
        File(context.cacheDir, "docx_edit_media_${session?.id ?: "active"}").apply { mkdirs() }
    }
    val renderMediaDir = remember(session?.id) {
        File(context.cacheDir, "docx_media_${session?.id ?: "active"}").apply { mkdirs() }
    }

    val fileMutex = remember(session?.id) { Mutex() }
    val undoDocxBytes = remember(session?.id) { mutableStateListOf<ByteArray>() }
    val redoDocxBytes = remember(session?.id) { mutableStateListOf<ByteArray>() }

    var outlineHeadings by remember { mutableStateOf<List<RichBlock>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isDirty by remember { mutableStateOf(false) }

    var isEditMode by remember { mutableStateOf(false) }
    var startedAsBlankDoc by remember { mutableStateOf(false) }
    var fitLandscape by remember { mutableStateOf(false) }
    var renderedHtml by remember { mutableStateOf<DocxRenderedHtml?>(null) }
    var renderRevision by remember { mutableIntStateOf(0) }
    var pendingRestoreScrollY by remember { mutableStateOf<Int?>(null) }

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

    var selectionStyle by remember { mutableStateOf(SelectionStyleState()) }
    var wordCount by remember { mutableIntStateOf(0) }
    var charCount by remember { mutableIntStateOf(0) }
    var showFindReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var findReplaceResultLabel by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var showOutlineSheet by remember { mutableStateOf(false) }
    var showStyleSheet by remember { mutableStateOf(false) }
    var showSignatureDialog by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showShareChoiceSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showCastSheet by remember { mutableStateOf(false) }
    val tvCastStatus by TvCastManager.status.collectAsStateWithLifecycle()

    var pendingFlushSignal by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }

    val scope = rememberCoroutineScope()
    val isImmersiveZoomed = viewZoomScale > 1.05f

    fun pushUndoSnapshot(bytes: ByteArray) {
        if (undoDocxBytes.size >= 25) {
            undoDocxBytes.removeAt(0)
        }
        undoDocxBytes.add(bytes)
        redoDocxBytes.clear()
    }

    suspend fun reloadRenderedPage(keepScroll: Boolean) {
        if (!draftFile.exists()) return
        if (keepScroll) pendingRestoreScrollY = webScrollY
        val htmlDoc = mainVm.docxService.renderDocxToHtmlDocument(
            file = draftFile,
            mediaDir = renderMediaDir,
            fitLandscape = fitLandscape,
            editable = isEditMode
        )
        renderedHtml = htmlDoc
        renderRevision++
    }

    suspend fun syncSessionFromDraft(markDirtyFlag: Boolean) {
        withContext(Dispatchers.IO) {
            fileMutex.withLock {
                if (draftFile.exists()) {
                    draftFile.copyTo(sessionOutFile, overwrite = true)
                }
            }
        }
        if (sessionOutFile.exists()) {
            mainVm.updateActiveSessionFile(sessionOutFile, markDirty = markDirtyFlag)
        }
    }

    suspend fun flushEditorToDiskAndAwait() {
        if (!isEditMode) return
        val wv = webViewRef ?: return
        val jsHasDirty = CompletableDeferred<Boolean>()
        val batchDone = CompletableDeferred<Unit>()
        pendingFlushSignal = batchDone
        wv.evaluateJavascript("window.paperlyFlushEdits ? window.paperlyFlushEdits(true) : false;") { result ->
            val sent = result?.trim().equals("true", ignoreCase = true)
            jsHasDirty.complete(sent)
        }
        val sentBatch = withTimeoutOrNull(700L) { jsHasDirty.await() } ?: false
        if (sentBatch) {
            withTimeoutOrNull(2500L) { batchDone.await() }
        } else {
            pendingFlushSignal = null
        }
        // Wait for any already-in-flight disk mutation
        withContext(Dispatchers.IO) {
            fileMutex.withLock { }
        }
    }

    fun applyBatchFromBridge(patchJson: String, pushUndo: Boolean) {
        scope.launch {
            val signal = pendingFlushSignal
            try {
                val patch = runCatching {
                    DocxOoxmlEditor.json.decodeFromString<EditableBatchPatch>(patchJson)
                }.getOrNull() ?: return@launch

                val result = withContext(Dispatchers.IO) {
                    fileMutex.withLock {
                        if (!draftFile.exists()) return@withLock null
                        val prevBytes = if (pushUndo) draftFile.readBytes() else null
                        val res = DocxOoxmlEditor.applyBatchPatch(draftFile, draftFile, patch)
                        if (res.changed && prevBytes != null) {
                            withContext(Dispatchers.Main) {
                                pushUndoSnapshot(prevBytes)
                            }
                        }
                        res
                    }
                }

                if (result?.changed == true) {
                    isDirty = true
                    if (result.idRemap.isNotEmpty()) {
                        val jsMap = JSONObject(result.idRemap).toString()
                        webViewRef?.evaluateJavascript("window.paperlyRemapIds && window.paperlyRemapIds($jsMap);", null)
                    }
                    syncSessionFromDraft(markDirtyFlag = true)
                }
            } finally {
                if (pendingFlushSignal === signal) {
                    pendingFlushSignal = null
                }
                signal?.complete(Unit)
            }
        }
    }

    fun updateSelectionFromBridge(stateJson: String) {
        runCatching {
            DocxOoxmlEditor.json.decodeFromString<SelectionStyleState>(stateJson)
        }.getOrNull()?.let { st ->
            scope.launch(Dispatchers.Main) {
                selectionStyle = st
                if (st.wordCount > 0 || st.charCount > 0 || isEditMode) {
                    wordCount = st.wordCount
                    charCount = st.charCount
                }
            }
        }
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

    fun performStructuralInsert(
        widthPercent: Int = 75,
        isSignature: Boolean = false,
        imagePath: String? = null,
        insertTable: Boolean = false,
        insertRule: Boolean = false
    ) {
        scope.launch {
            flushEditorToDiskAndAwait()
            val afterId = selectionStyle.activePId.ifBlank { null }
            val ok = runCatching {
                withContext(Dispatchers.IO) {
                    fileMutex.withLock {
                        val prevBytes = draftFile.readBytes()
                        when {
                            imagePath != null -> DocxOoxmlEditor.insertImageAfter(
                                sourceFile = draftFile,
                                outputFile = draftFile,
                                afterPId = afterId,
                                imageFile = File(imagePath),
                                widthPercent = widthPercent,
                                isSignature = isSignature
                            )
                            insertTable -> DocxOoxmlEditor.insertTableAfter(
                                sourceFile = draftFile,
                                outputFile = draftFile,
                                afterPId = afterId,
                                rows = 2,
                                cols = 2
                            )
                            insertRule -> DocxOoxmlEditor.insertHorizontalRuleAfter(
                                sourceFile = draftFile,
                                outputFile = draftFile,
                                afterPId = afterId
                            )
                        }
                        prevBytes
                    }
                }
            }.onSuccess { prevBytes ->
                pushUndoSnapshot(prevBytes)
                isDirty = true
                syncSessionFromDraft(markDirtyFlag = true)
                reloadRenderedPage(keepScroll = true)
            }.onFailure { err ->
                mainVm.showToast(err.message ?: "Could not insert element", MessageType.ERROR)
            }.isSuccess
            if (!ok) return@launch
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val path = copyPickedUriToEditMedia(uri)
        if (path != null) {
            performStructuralInsert(imagePath = path, widthPercent = 82, isSignature = false)
        } else {
            mainVm.showToast("Could not load selected image", MessageType.ERROR)
        }
    }

    LaunchedEffect(session?.id) {
        val file = session?.workingFile ?: return@LaunchedEffect
        isLoading = true
        loadError = null
        isDirty = false
        undoDocxBytes.clear()
        redoDocxBytes.clear()
        viewZoomScale = 1f
        baselineScale = 0f

        runCatching {
            withContext(Dispatchers.IO) {
                file.copyTo(draftFile, overwrite = true)
            }
            val parsed = mainVm.docxService.readDocx(draftFile, editMediaDir)
            val isBlank = parsed.size == 1 && parsed.first().text.isBlank() &&
                (session?.fileName.orEmpty().startsWith("Untitled", ignoreCase = true) ||
                    session?.fileName.orEmpty().startsWith("New_", ignoreCase = true))
            val fullText = parsed.joinToString(" ") { b ->
                if (b.type == RichBlockType.TABLE) b.tableRows.flatten().joinToString(" ") else b.text
            }
            val words = fullText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            val htmlDoc = mainVm.docxService.renderDocxToHtmlDocument(
                file = draftFile,
                mediaDir = renderMediaDir,
                fitLandscape = fitLandscape,
                editable = isBlank
            )
            Triple(Triple(words, fullText.length, isBlank), htmlDoc, Unit)
        }.onSuccess { (stats, htmlDoc, _) ->
            wordCount = stats.first
            charCount = stats.second
            startedAsBlankDoc = stats.third
            isEditMode = stats.third
            renderedHtml = htmlDoc
            renderRevision++
            isLoading = false
        }.onFailure {
            loadError = it.message ?: "Unable to parse DOCX file."
            isLoading = false
        }
    }

    // Re-render HTML when switching fitLandscape or Edit/View mode
    LaunchedEffect(fitLandscape, isEditMode) {
        if (isLoading || loadError != null || !draftFile.exists()) return@LaunchedEffect
        baselineScale = 0f
        viewZoomScale = 1f
        runCatching {
            reloadRenderedPage(keepScroll = false)
        }
    }

    fun undo() {
        scope.launch {
            flushEditorToDiskAndAwait()
            val prev = undoDocxBytes.removeLastOrNull() ?: return@launch
            val currentBytes = withContext(Dispatchers.IO) {
                fileMutex.withLock {
                    val cur = draftFile.readBytes()
                    draftFile.writeBytes(prev)
                    cur
                }
            }
            redoDocxBytes.add(currentBytes)
            isDirty = undoDocxBytes.isNotEmpty()
            syncSessionFromDraft(markDirtyFlag = isDirty)
            reloadRenderedPage(keepScroll = true)
        }
    }

    fun redo() {
        scope.launch {
            flushEditorToDiskAndAwait()
            val next = redoDocxBytes.removeLastOrNull() ?: return@launch
            val currentBytes = withContext(Dispatchers.IO) {
                fileMutex.withLock {
                    val cur = draftFile.readBytes()
                    draftFile.writeBytes(next)
                    cur
                }
            }
            undoDocxBytes.add(currentBytes)
            isDirty = true
            syncSessionFromDraft(markDirtyFlag = true)
            reloadRenderedPage(keepScroll = true)
        }
    }

    fun finishEditingToViewPage() {
        scope.launch {
            flushEditorToDiskAndAwait()
            syncSessionFromDraft(markDirtyFlag = isDirty)
            viewZoomScale = 1f
            startedAsBlankDoc = false
            isEditMode = false
        }
    }

    val readMins = ceil(wordCount / 200.0).toInt().coerceAtLeast(1)

    val handleBack = {
        when {
            isEditMode && !startedAsBlankDoc -> finishEditingToViewPage()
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

    if (showSignatureDialog) {
        SignaturePadDialog(
            onDismiss = { showSignatureDialog = false },
            onConfirmBitmap = { bmp ->
                val path = saveSignatureBitmapToMedia(bmp)
                bmp.recycle()
                showSignatureDialog = false
                if (path != null) {
                    performStructuralInsert(imagePath = path, widthPercent = 45, isSignature = true)
                } else {
                    mainVm.showToast("Could not save signature", MessageType.ERROR)
                }
            }
        )
    }

    if (showStyleSheet) {
        DocxTypographyAndColorSheet(
            fontName = selectionStyle.fontName,
            fontSizePt = selectionStyle.fontSizePt.roundToInt(),
            textColorHex = selectionStyle.colorHex,
            highlightHex = selectionStyle.highlightHex,
            onDismiss = { showStyleSheet = false },
            onSelectFont = { fontName ->
                val safeFont = JSONObject.quote(fontName)
                webViewRef?.evaluateJavascript("window.paperlyFormat('fontFamily', $safeFont);", null)
            },
            onChangeFontSize = { newSize ->
                val clamped = newSize.coerceIn(8, 42)
                webViewRef?.evaluateJavascript("window.paperlyFormat('fontSizePt', '$clamped');", null)
            },
            onSelectTextColor = { hex ->
                val safeHex = JSONObject.quote(hex)
                webViewRef?.evaluateJavascript("window.paperlyFormat('foreColor', $safeHex);", null)
            },
            onSelectHighlight = { hex ->
                val arg = if (hex == null) "null" else JSONObject.quote(hex)
                webViewRef?.evaluateJavascript("window.paperlyFormat('hiliteColor', $arg);", null)
            },
            onApplyToAllTextBlocks = {
                val safeFont = JSONObject.quote(selectionStyle.fontName)
                val safeHex = JSONObject.quote(selectionStyle.colorHex)
                webViewRef?.evaluateJavascript(
                    """
                    (function(){
                      document.querySelectorAll('[data-p-id]').forEach(function(p){
                        p.focus();
                        window.paperlyFormat('fontFamily', $safeFont);
                        window.paperlyFormat('foreColor', $safeHex);
                      });
                    })();
                    """.trimIndent(),
                    null
                )
                showStyleSheet = false
            }
        )
    }

    if (showOutlineSheet) {
        LaunchedEffect(showOutlineSheet) {
            if (showOutlineSheet && draftFile.exists()) {
                val parsed = mainVm.docxService.readDocx(draftFile, editMediaDir)
                outlineHeadings = parsed.filter {
                    it.type in listOf(RichBlockType.HEADING_1, RichBlockType.HEADING_2, RichBlockType.HEADING_3)
                }
            }
        }
        ModalBottomSheet(onDismissRequest = { showOutlineSheet = false }) {
            Column(modifier = Modifier.padding(16.dp).navigationBarsPadding()) {
                Text("Document Outline", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                if (outlineHeadings.isEmpty()) {
                    Text("No headings found in this document.")
                } else {
                    outlineHeadings.forEach { b ->
                        ListItem(
                            headlineContent = { Text(b.text.ifBlank { "(Untitled heading)" }) },
                            supportingContent = { Text(b.type.name.replace('_', ' ')) },
                            modifier = Modifier.clickable {
                                showOutlineSheet = false
                                val q = JSONObject.quote(b.text.take(40))
                                webViewRef?.evaluateJavascript(
                                    """
                                    (function(){
                                      var target = Array.from(document.querySelectorAll('[data-p-id]'))
                                        .find(function(el){ return (el.textContent || '').indexOf($q) >= 0; });
                                      if (target) target.scrollIntoView({behavior:'smooth', block:'center'});
                                    })();
                                    """.trimIndent(),
                                    null
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    val exportAsPdf: () -> Unit = {
        scope.launch {
            flushEditorToDiskAndAwait()
            mainVm.runTask("Exporting PDF", "Rendering pages...") {
                val currentBlocks = mainVm.docxService.readDocx(draftFile, editMediaDir)
                val out = mainVm.fileHelper.createTempFile("doc", "pdf")
                mainVm.docxService.exportToPdf(currentBlocks, out)
                mainVm.requestSaveAs(out, mainVm.reservePaperlyName("pdf").fullFileName, "application/pdf")
            }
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
        scope.launch {
            flushEditorToDiskAndAwait()
            mainVm.runTask("Preparing Share", "Packaging DOCX...") {
                val out = mainVm.fileHelper.createTempFile("share", "docx")
                fileMutex.withLock {
                    draftFile.copyTo(out, overwrite = true)
                }
                mainVm.shareFile(out, "docx", exactFileName = targetName)
            }
        }
    }

    val shareDocx: () -> Unit = {
        scope.launch {
            flushEditorToDiskAndAwait()
            val targetName = session?.fileName ?: "document.docx"
            when {
                !isDirty && session?.workingFile != null -> mainVm.shareFile(session!!.workingFile, "docx", exactFileName = targetName)
                isDirty && session?.sourceUri != null -> showShareChoiceSheet = true
                else -> shareEditedDocx()
            }
        }
    }

    val openOrStartTvCast: () -> Unit = {
        scope.launch {
            flushEditorToDiskAndAwait()
            if (!tvCastStatus.isRunning) {
                val castPdfFile = File(context.cacheDir, "docx_cast_${session?.id ?: "active"}.pdf")
                val pageCountResult = runCatching {
                    val blocks = withContext(Dispatchers.IO) {
                        fileMutex.withLock {
                            mainVm.docxService.readDocx(draftFile, renderMediaDir)
                        }
                    }
                    mainVm.docxService.exportToPdf(blocks, castPdfFile)
                    mainVm.pdfService.getPageCount(castPdfFile).coerceAtLeast(1)
                }
                val count = pageCountResult.getOrElse { err ->
                    mainVm.showToast(err.message ?: "Unable to prepare document for TV Cast.", MessageType.ERROR)
                    return@launch
                }
                val initialPage = if (count <= 1 || webContentHeightPx <= webViewHeightPx) {
                    0
                } else {
                    val maxScroll = (webContentHeightPx - webViewHeightPx).coerceAtLeast(1)
                    ((webScrollY.toFloat() / maxScroll.toFloat()) * (count - 1)).roundToInt().coerceIn(0, count - 1)
                }
                TvCastManager.startCasting(
                    context = context,
                    title = session?.fileName ?: "Document.docx",
                    totalPages = count,
                    initialPage = initialPage,
                    onRemotePageStep = { targetIdx ->
                        val maxScroll = (webContentHeightPx - webViewHeightPx).coerceAtLeast(0)
                        val targetY = if (count > 1) ((targetIdx.toFloat() / (count - 1)) * maxScroll).roundToInt() else 0
                        webViewRef?.scrollTo(0, targetY)
                        webScrollY = targetY
                    }
                ) { idx ->
                    val bmp = mainVm.pdfService.renderPageBitmap(castPdfFile, idx, targetWidthPx = 1440)
                    try {
                        TvCastManager.bitmapToPngBytes(bmp)
                    } finally {
                        bmp.recycle()
                    }
                }
            } else {
                TvCastManager.refreshEndpoints()
            }
            showCastSheet = true
        }
    }

    LaunchedEffect(tvCastStatus.isRunning, webScrollY, webContentHeightPx, webViewHeightPx, tvCastStatus.totalPages) {
        if (tvCastStatus.isRunning && tvCastStatus.totalPages > 1 && webContentHeightPx > webViewHeightPx) {
            val maxScroll = (webContentHeightPx - webViewHeightPx).coerceAtLeast(1)
            val syncedPage = ((webScrollY.toFloat() / maxScroll.toFloat()) * (tvCastStatus.totalPages - 1))
                .roundToInt().coerceIn(0, tvCastStatus.totalPages - 1)
            if (syncedPage != tvCastStatus.currentPage) {
                TvCastManager.updateDocumentOrPage(currentPage = syncedPage)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            TvCastManager.stopCasting()
        }
    }

    if (showCastSheet) {
        TvCastSheet(
            status = tvCastStatus,
            itemNoun = "Page",
            onRefreshEndpoints = { TvCastManager.refreshEndpoints() },
            onPrevPage = { TvCastManager.stepPage(-1) },
            onNextPage = { TvCastManager.stepPage(1) },
            onToggleBlankScreen = { TvCastManager.toggleBlankScreen() },
            onToggleExternalDisplay = {
                if (!TvCastManager.toggleExternalDisplayMirror(context) &&
                    tvCastStatus.activeExternalDisplayName == null
                ) {
                    mainVm.showToast("No external TV display attached; use Wireless Cast or TV URL.", MessageType.INFO)
                }
            },
            onStopCasting = { TvCastManager.stopCasting() },
            onCopiedUrl = { url -> mainVm.showToast("Copied $url", MessageType.INFO) },
            onDismiss = { showCastSheet = false }
        )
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
                scope.launch {
                    flushEditorToDiskAndAwait()
                    mainVm.runTask("Saving DOCX", "Packaging document...") {
                        val out = mainVm.fileHelper.createTempFile("doc", "docx")
                        fileMutex.withLock {
                            if (draftFile.exists()) {
                                draftFile.copyTo(out, overwrite = true)
                            } else {
                                session?.workingFile?.copyTo(out, overwrite = true)
                            }
                        }
                        mainVm.requestSaveAs(
                            out,
                            mainVm.reservePaperlyName("docx").fullFileName,
                            FileHelperService.mimeForExtension("docx")
                        )
                    }
                }
            },
            onShare = shareDocx,
            extraActions = listOf(
                "Export as PDF" to exportAsPdf,
                "Export as HTML" to {
                    scope.launch {
                        flushEditorToDiskAndAwait()
                        mainVm.runTask("Exporting HTML", "Rendering HTML...") {
                            val out = mainVm.fileHelper.createTempFile("doc", "html")
                            val htmlOut = mainVm.docxService.renderDocxToHtmlDocument(
                                draftFile,
                                renderMediaDir,
                                fitLandscape = false,
                                editable = false
                            ).html
                            out.writeText(htmlOut)
                            mainVm.requestSaveAs(out, mainVm.reservePaperlyName("html").fullFileName, "text/html")
                        }
                    }
                },
                "Export as Markdown (.md)" to {
                    scope.launch {
                        flushEditorToDiskAndAwait()
                        mainVm.runTask("Exporting Markdown", "Converting text...") {
                            val currentBlocks = mainVm.docxService.readDocx(draftFile, editMediaDir)
                            val out = mainVm.fileHelper.createTempFile("doc", "md")
                            out.writeText(mainVm.docxService.exportToMarkdown(currentBlocks))
                            mainVm.requestSaveAs(out, mainVm.reservePaperlyName("md").fullFileName, "text/markdown")
                        }
                    }
                },
                "Export as Plain Text (.txt)" to {
                    scope.launch {
                        flushEditorToDiskAndAwait()
                        mainVm.runTask("Exporting Text", "Extracting text...") {
                            val currentBlocks = mainVm.docxService.readDocx(draftFile, editMediaDir)
                            val out = mainVm.fileHelper.createTempFile("doc", "txt")
                            out.writeText(mainVm.docxService.exportToPlainText(currentBlocks))
                            mainVm.requestSaveAs(out, mainVm.reservePaperlyName("txt").fullFileName, "text/plain")
                        }
                    }
                }
            ),
            onOpenPaperlyHome = onOpenPaperlyHome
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
                    visible = !isImmersiveZoomed || isEditMode,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    if (isEditMode) {
                        WorkspaceTopBar(
                            fileName = session?.fileName ?: "Document.docx",
                            sizeBytes = session?.sizeBytes ?: 0L,
                            isDirty = isDirty,
                            onBack = handleBack,
                            canUndo = undoDocxBytes.isNotEmpty(),
                            canRedo = redoDocxBytes.isNotEmpty(),
                            onUndo = { undo() },
                            onRedo = { redo() },
                            onRenameClick = { showRenameDialog = true },
                            isCasting = tvCastStatus.isRunning,
                            onCastClick = openOrStartTvCast,
                            onExportClick = { showExportSheet = true }
                        )
                    } else {
                        DocxViewerTopBar(
                            fileName = session?.fileName ?: "Document.docx",
                            sizeBytes = session?.sizeBytes ?: 0L,
                            isDirty = isDirty,
                            isCasting = tvCastStatus.isRunning,
                            isDark = isDark,
                            reduceTransparency = a11y.reduceTransparency,
                            onBack = handleBack,
                            onRenameClick = { showRenameDialog = true },
                            onCastClick = openOrStartTvCast,
                            onPdfExport = exportAsPdf,
                            onMoreExport = { showExportSheet = true }
                        )
                    }
                }
            },
            bottomBar = {
                if (!isLoading && loadError == null) {
                    if (isEditMode) {
                        DocxEditFloatingToolbar(
                            isDark = isDark,
                            reduceTransparency = a11y.reduceTransparency,
                            selectionStyle = selectionStyle,
                            showFindReplace = showFindReplace,
                            onDone = ::finishEditingToViewPage,
                            onFormatCommand = { cmd, value ->
                                val arg = if (value == null) "null" else JSONObject.quote(value)
                                webViewRef?.evaluateJavascript("window.paperlyFormat('$cmd', $arg);", null)
                            },
                            onOpenTypographySheet = { showStyleSheet = true },
                            onInsertImage = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onInsertSignature = { showSignatureDialog = true },
                            onInsertTable = { performStructuralInsert(insertTable = true) },
                            onInsertRule = { performStructuralInsert(insertRule = true) },
                            onToggleFindReplace = { showFindReplace = !showFindReplace },
                            onOpenOutline = { showOutlineSheet = true }
                        )
                    } else if (!isImmersiveZoomed) {
                        DocxViewerBottomBar(
                            isDark = isDark,
                            reduceTransparency = a11y.reduceTransparency,
                            fitLandscape = fitLandscape,
                            searchOpen = showViewerSearch,
                            onEdit = {
                                viewZoomScale = 1f
                                baselineScale = 0f
                                isEditMode = true
                            },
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
                    else -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Viewer Search Strip (View Mode)
                            AnimatedVisibility(
                                visible = !isEditMode && showViewerSearch && !isImmersiveZoomed,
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

                            // Edit Mode Status & Find/Replace Strip
                            AnimatedVisibility(
                                visible = isEditMode,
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
                                                .padding(horizontal = 14.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "$wordCount words • $charCount chars • ~$readMins min read",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            FilterChip(
                                                selected = fitLandscape,
                                                onClick = {
                                                    scope.launch {
                                                        flushEditorToDiskAndAwait()
                                                        fitLandscape = !fitLandscape
                                                    }
                                                },
                                                label = { Text(if (fitLandscape) "Page Fit" else "Reflow") },
                                                modifier = Modifier.testTag("docx_edit_fit_chip")
                                            )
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
                                                FilterChip(
                                                    selected = caseSensitive,
                                                    onClick = { caseSensitive = !caseSensitive },
                                                    label = { Text("Aa") }
                                                )
                                                Button(onClick = {
                                                    if (findQuery.isNotEmpty()) {
                                                        scope.launch {
                                                            flushEditorToDiskAndAwait()
                                                            val hits = withContext(Dispatchers.IO) {
                                                                fileMutex.withLock {
                                                                    val prev = draftFile.readBytes()
                                                                    val count = DocxOoxmlEditor.findAndReplaceInDocx(
                                                                        draftFile,
                                                                        draftFile,
                                                                        findQuery,
                                                                        replaceQuery,
                                                                        caseSensitive
                                                                    )
                                                                    if (count > 0) {
                                                                        withContext(Dispatchers.Main) {
                                                                            pushUndoSnapshot(prev)
                                                                        }
                                                                    }
                                                                    count
                                                                }
                                                            }
                                                            findReplaceResultLabel = "$hits hit(s)"
                                                            if (hits > 0) {
                                                                isDirty = true
                                                                syncSessionFromDraft(markDirtyFlag = true)
                                                                reloadRenderedPage(keepScroll = true)
                                                            }
                                                        }
                                                    }
                                                }) { Text("All") }
                                            }
                                            if (findReplaceResultLabel.isNotBlank()) {
                                                Text(
                                                    text = findReplaceResultLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        HorizontalDivider(color = glassBarHairlineColor(isDark))
                                    }
                                }
                            }

                            val doc = renderedHtml
                            val aspectPageHeightPx = if (!fitLandscape && doc != null && webViewWidthPx > 0) {
                                (webViewWidthPx * (doc.pageHeightPt / doc.pageWidthPt.coerceAtLeast(1f)))
                                    .roundToInt().coerceAtLeast(1)
                            } else {
                                webViewHeightPx.coerceAtLeast(1)
                            }
                            val declaredPageCount = (doc?.pageCount ?: 1).coerceAtLeast(1)
                            val webTotalPages = if (!fitLandscape && declaredPageCount > 1) {
                                declaredPageCount
                            } else if (!fitLandscape && declaredPageCount == 1 &&
                                webContentHeightPx <= (aspectPageHeightPx * 1.12f).roundToInt()
                            ) {
                                1
                            } else {
                                maxOf(
                                    declaredPageCount,
                                    ((webContentHeightPx - 16).coerceAtLeast(1) + aspectPageHeightPx - 1) / aspectPageHeightPx
                                ).coerceAtLeast(1)
                            }
                            val effectivePageStepPx = if (!fitLandscape && declaredPageCount > 1 && webContentHeightPx > aspectPageHeightPx) {
                                (webContentHeightPx.toFloat() / webTotalPages.toFloat()).roundToInt().coerceAtLeast(aspectPageHeightPx)
                            } else {
                                aspectPageHeightPx
                            }
                            val webCurrentPage = if (webTotalPages <= 1) {
                                1
                            } else {
                                ((webScrollY + effectivePageStepPx / 3) / effectivePageStepPx + 1).coerceIn(1, webTotalPages)
                            }
                            val jumpWebPageZeroBased: (Int) -> Unit = { idx ->
                                val clamped = idx.coerceIn(0, (webTotalPages - 1).coerceAtLeast(0))
                                val maxScroll = (webContentHeightPx - webViewHeightPx.coerceAtLeast(1)).coerceAtLeast(0)
                                val targetY = (clamped * effectivePageStepPx).coerceIn(0, maxScroll)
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
                                        mediaDir = renderMediaDir,
                                        revision = renderRevision,
                                        fitLandscape = fitLandscape,
                                        editable = isEditMode,
                                        restoreScrollY = pendingRestoreScrollY,
                                        onScrollRestored = { pendingRestoreScrollY = null },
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
                                        onSelectionStateJson = ::updateSelectionFromBridge,
                                        onBatchPatchJson = ::applyBatchFromBridge,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                if (!isEditMode || webTotalPages > 1) {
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
                                }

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
                }
            }
        }
    }
}

@Composable
private fun DocxEditFloatingToolbar(
    isDark: Boolean,
    reduceTransparency: Boolean,
    selectionStyle: SelectionStyleState,
    showFindReplace: Boolean,
    onDone: () -> Unit,
    onFormatCommand: (cmd: String, value: String?) -> Unit,
    onOpenTypographySheet: () -> Unit,
    onInsertImage: () -> Unit,
    onInsertSignature: () -> Unit,
    onInsertTable: () -> Unit,
    onInsertRule: () -> Unit,
    onToggleFindReplace: () -> Unit,
    onOpenOutline: () -> Unit
) {
    val bg = glassBarContainerColor(isDark = isDark, reduceTransparency = reduceTransparency)
    val hairline = glassBarHairlineColor(isDark = isDark)
    val curColor = parseColorSafe(selectionStyle.colorHex, Color(0xFF1F1A17))

    Surface(
        color = bg,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = hairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                FilterChip(
                    selected = true,
                    onClick = onDone,
                    leadingIcon = {
                        Icon(
                            Icons.Default.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Done", fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("docx_done_editing_chip")
                )

                Spacer(Modifier.width(4.dp))

                IconButton(
                    onClick = { onFormatCommand("bold", null) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("docx_bold_button")
                ) {
                    Icon(
                        Icons.Default.FormatBold,
                        contentDescription = "Bold",
                        tint = if (selectionStyle.bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { onFormatCommand("italic", null) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("docx_italic_button")
                ) {
                    Icon(
                        Icons.Default.FormatItalic,
                        contentDescription = "Italic",
                        tint = if (selectionStyle.italic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { onFormatCommand("underline", null) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("docx_underline_button")
                ) {
                    Icon(
                        Icons.Default.FormatUnderlined,
                        contentDescription = "Underline",
                        tint = if (selectionStyle.underline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { onFormatCommand("strikeThrough", null) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("docx_strike_button")
                ) {
                    Icon(
                        Icons.Default.FormatStrikethrough,
                        contentDescription = "Strikethrough",
                        tint = if (selectionStyle.strike) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }

                FilterChip(
                    selected = false,
                    onClick = onOpenTypographySheet,
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(curColor)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        )
                    },
                    trailingIcon = {
                        Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("${selectionStyle.fontName} ${selectionStyle.fontSizePt.roundToInt()}") },
                    modifier = Modifier.testTag("docx_font_picker_chip")
                )

                Spacer(Modifier.width(2.dp))

                IconButton(
                    onClick = { onFormatCommand("justifyLeft", null) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.FormatAlignLeft,
                        contentDescription = "Align Left",
                        tint = if (selectionStyle.align == "left") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { onFormatCommand("justifyCenter", null) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Default.FormatAlignCenter,
                        contentDescription = "Align Center",
                        tint = if (selectionStyle.align == "center") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { onFormatCommand("justifyRight", null) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.FormatAlignRight,
                        contentDescription = "Align Right",
                        tint = if (selectionStyle.align == "right") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = { onFormatCommand("bulletList", null) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.FormatListBulleted,
                        contentDescription = "Bullet List",
                        tint = if (selectionStyle.listKind == "bullet") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { onFormatCommand("orderedList", null) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Default.FormatListNumbered,
                        contentDescription = "Numbered List",
                        tint = if (selectionStyle.listKind == "number") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = { onFormatCommand("outdent", null) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Filled.FormatIndentDecrease, contentDescription = "Outdent")
                }
                IconButton(
                    onClick = { onFormatCommand("indent", null) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Filled.FormatIndentIncrease, contentDescription = "Indent")
                }

                IconButton(
                    onClick = onInsertImage,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("docx_insert_image_button")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Insert Image")
                }
                IconButton(
                    onClick = onInsertSignature,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("docx_insert_signature_button")
                ) {
                    Icon(Icons.Default.Draw, contentDescription = "Insert Signature")
                }
                IconButton(
                    onClick = onInsertTable,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("docx_insert_table_button")
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = "Insert Table")
                }
                IconButton(
                    onClick = onInsertRule,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.HorizontalRule, contentDescription = "Horizontal Divider")
                }
                IconButton(
                    onClick = onToggleFindReplace,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Default.FindReplace,
                        contentDescription = "Find & Replace",
                        tint = if (showFindReplace) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onOpenOutline,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.ListAlt, contentDescription = "Document Outline")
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
    isCasting: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onBack: () -> Unit,
    onRenameClick: () -> Unit,
    onCastClick: () -> Unit,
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
                onClick = onCastClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("docx_cast_button")
            ) {
                Icon(
                    imageVector = if (isCasting) Icons.Default.CastConnected else Icons.Default.Cast,
                    contentDescription = "Cast document to TV",
                    tint = if (isCasting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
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

private class DocxJsBridge(
    private val isEditableProvider: () -> Boolean,
    private val onSelectionState: (String) -> Unit,
    private val onBatchPatch: (String, Boolean) -> Unit
) {
    @JavascriptInterface
    fun onSelectionState(json: String) {
        if (isEditableProvider()) onSelectionState.invoke(json)
    }

    @JavascriptInterface
    fun onBatchPatch(json: String, pushUndo: Boolean) {
        if (isEditableProvider()) onBatchPatch.invoke(json, pushUndo)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DocxWebPageViewer(
    renderedHtml: DocxRenderedHtml,
    mediaDir: File,
    revision: Int,
    fitLandscape: Boolean,
    editable: Boolean,
    restoreScrollY: Int?,
    onScrollRestored: () -> Unit,
    onWebViewReady: (WebView) -> Unit,
    onSearchMatchesUpdated: (activeOrdinal: Int, totalMatches: Int) -> Unit,
    onScaleRatioChanged: (ratio: Float, baseScale: Float, curScale: Float) -> Unit,
    onScrollMetricsChanged: (scrollY: Int, contentHeightPx: Int, viewWidthPx: Int, viewHeightPx: Int) -> Unit,
    onSelectionStateJson: (String) -> Unit,
    onBatchPatchJson: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var baseScale by remember { mutableFloatStateOf(0f) }
    var pageFinished by remember { mutableStateOf(false) }
    var awaitingOverviewFit by remember { mutableStateOf(false) }
    val latestRendered by rememberUpdatedState(renderedHtml)
    val latestFitLandscape by rememberUpdatedState(fitLandscape)
    val latestEditable by rememberUpdatedState(editable)
    val latestRestoreScrollY by rememberUpdatedState(restoreScrollY)
    val latestOnScrollRestored by rememberUpdatedState(onScrollRestored)
    val latestOnSelection by rememberUpdatedState(onSelectionStateJson)
    val latestOnBatch by rememberUpdatedState(onBatchPatchJson)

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
                isFocusable = true
                isFocusableInTouchMode = true
                setInitialScale(0)
                settings.apply {
                    javaScriptEnabled = editable
                    allowFileAccess = true
                    defaultTextEncodingName = "UTF-8"
                    builtInZoomControls = true
                    displayZoomControls = false
                    setSupportZoom(true)
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    textZoom = 100
                }
                addJavascriptInterface(
                    DocxJsBridge(
                        isEditableProvider = { latestEditable },
                        onSelectionState = { latestOnSelection(it) },
                        onBatchPatch = { json, undoFlag -> latestOnBatch(json, undoFlag) }
                    ),
                    "PaperlyBridge"
                )
                setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                    onSearchMatchesUpdated(activeMatchOrdinal, numberOfMatches)
                }
                setOnScrollChangeListener { v, _, _, _, _ ->
                    (v as? WebView)?.let { reportScrollMetrics(it) }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val uri = request?.url ?: return null
                        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
                        if (scheme != "http" && scheme != "https") return null

                        val corsHeaders = mapOf("Access-Control-Allow-Origin" to "*")
                        if (uri.host.equals("paperly.assets", ignoreCase = true)) {
                            val relPath = uri.path.orEmpty().removePrefix("/")
                            if (relPath.contains("..")) {
                                return WebResourceResponse(
                                    "text/plain",
                                    "UTF-8",
                                    403,
                                    "Forbidden",
                                    emptyMap(),
                                    ByteArrayInputStream(ByteArray(0))
                                )
                            }
                            if (relPath.startsWith("fonts/")) {
                                val fontFile = relPath.removePrefix("fonts/")
                                val stream = runCatching { ctx.assets.open("fonts/$fontFile") }.getOrNull()
                                if (stream != null) {
                                    return WebResourceResponse("font/ttf", null, 200, "OK", corsHeaders, stream)
                                }
                            } else if (relPath.startsWith("media/")) {
                                val sub = relPath.removePrefix("media/")
                                val target = File(mediaDir, sub).canonicalFile
                                val rootCanon = mediaDir.canonicalFile
                                if (target.path.startsWith(rootCanon.path + File.separator) && target.isFile) {
                                    val mime = when (target.extension.lowercase(Locale.US)) {
                                        "ttf", "otf" -> "font/ttf"
                                        "png" -> "image/png"
                                        "jpg", "jpeg" -> "image/jpeg"
                                        "svg" -> "image/svg+xml"
                                        else -> "application/octet-stream"
                                    }
                                    return WebResourceResponse(mime, null, 200, "OK", corsHeaders, FileInputStream(target))
                                }
                            }
                        }
                        // Strict offline guarantee: block any external network requests
                        return WebResourceResponse(
                            "text/plain",
                            "UTF-8",
                            403,
                            "Offline",
                            emptyMap(),
                            ByteArrayInputStream(ByteArray(0))
                        )
                    }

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
                                    latestRestoreScrollY?.let { sy ->
                                        v.scrollTo(0, sy.coerceAtLeast(0))
                                        latestOnScrollRestored()
                                    }
                                    reportScrollMetrics(v)
                                    return@post
                                }
                            }
                            awaitingOverviewFit = false
                            baseScale = cur
                            pageFinished = true
                            onScaleRatioChanged(1f, cur, cur)
                            latestRestoreScrollY?.let { sy ->
                                v.scrollTo(0, sy.coerceAtLeast(0))
                                latestOnScrollRestored()
                            }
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
            if (webView.settings.javaScriptEnabled != editable) {
                webView.settings.javaScriptEnabled = editable
            }
            val newTag = Triple(revision, fitLandscape, editable).hashCode()
            val prevTag = webView.tag as? Int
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DocxTypographyAndColorSheet(
    fontName: String,
    fontSizePt: Int,
    textColorHex: String,
    highlightHex: String?,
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

            Text("Font Style", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                fonts.forEach { f ->
                    val selected = fontName == f
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFont(f) },
                        label = {
                            Text(
                                text = f,
                                fontFamily = docxEditorFontFamily(f),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Font Size: ${fontSizePt}pt", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { onChangeFontSize(fontSizePt - 2) }) { Text("A-") }
                    OutlinedButton(onClick = { onChangeFontSize(fontSizePt + 2) }) { Text("A+") }
                }
            }

            Text("Text Color", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                textColors.forEach { (hex, label) ->
                    val swatchColor = parseColorSafe(hex, Color(0xFF1F1A17))
                    val selected = textColorHex.equals(hex, ignoreCase = true)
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

            Text("Highlight", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                highlights.forEach { (hex, label) ->
                    val swatchColor = if (hex == null) Color.White else parseColorSafe(hex, Color.Yellow)
                    val selected = highlightHex?.equals(hex, ignoreCase = true) ?: (hex == null)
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
