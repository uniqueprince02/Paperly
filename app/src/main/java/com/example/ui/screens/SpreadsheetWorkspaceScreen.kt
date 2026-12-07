package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CellCoord
import com.example.model.CellRange
import com.example.model.CsvDelimiter
import com.example.model.DocType
import com.example.model.OperationProgress
import com.example.model.SheetCellKey
import com.example.model.SheetCellStyle
import com.example.model.SheetEmbeddedImage
import com.example.model.SheetHAlign
import com.example.model.SheetVAlign
import com.example.model.SheetViewMode
import com.example.model.SpreadsheetSheet
import com.example.model.SpreadsheetWorkbook
import com.example.service.FileActionsService
import com.example.service.FileHelperService
import com.example.service.FormulaCategory
import com.example.service.SpreadsheetFormulaEngine
import com.example.service.SpreadsheetFormatter
import com.example.service.TvCastManager
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.MessageType
import com.example.ui.components.ProgressOverlayDialog
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.components.ShareUnsavedChoiceSheet
import com.example.ui.components.TvCastSheet
import com.example.ui.components.UnsavedChangesDialog
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.ui.spreadsheet.BorderAndNumberFormatDialog
import com.example.ui.spreadsheet.CellClipboardData
import com.example.ui.spreadsheet.CellSizeCmDialog
import com.example.ui.spreadsheet.ColorPaletteDialog
import com.example.ui.spreadsheet.ConditionalHighlightDialog
import com.example.ui.spreadsheet.FilterColumnDialog
import com.example.ui.spreadsheet.FormulaLibraryBottomSheet
import com.example.ui.spreadsheet.FreezePanesDialog
import com.example.ui.spreadsheet.SpecialSymbolsDialog
import com.example.ui.spreadsheet.SpreadsheetBottomSheetBar
import com.example.ui.spreadsheet.SpreadsheetDraftStore
import com.example.ui.spreadsheet.SpreadsheetFindBar
import com.example.ui.spreadsheet.SpreadsheetFormulaBar
import com.example.ui.spreadsheet.SpreadsheetGlassRibbon
import com.example.ui.spreadsheet.SpreadsheetGridCanvas
import com.example.ui.spreadsheet.SpreadsheetHistoryEntry
import com.example.ui.spreadsheet.SpreadsheetOperations
import com.example.ui.spreadsheet.SpreadsheetRibbonTab
import com.example.ui.spreadsheet.SpreadsheetSearchMatch
import com.example.ui.spreadsheet.SpreadsheetUndoManager
import com.example.ui.spreadsheet.TextPromptDialog
import com.example.ui.theme.BurntOrange
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SheetModalDialog {
    NONE,
    SAVE_CHOICE,
    RENAME_DOC,
    EXPORT_SHEET,
    SHARE_CHOICE,
    UNSAVED_EXIT,
    FORMULA_LIBRARY,
    TEXT_COLOR,
    FILL_COLOR,
    CELL_SIZE,
    BORDERS,
    NUMBER_FORMAT,
    CONDITIONAL_RULE,
    FREEZE_PANES,
    SPECIAL_SYMBOLS,
    INSERT_LINK,
    INSERT_COMMENT,
    FILTER_COL,
    RENAME_SHEET,
    TAB_COLOR,
    VIEW_SHEET_SUMMARY,
    LARGE_FILE_CONFIRM
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpreadsheetWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit,
    onOpenPaperlyHome: (() -> Unit)? = null
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val docKey = remember(session?.id, session?.fileName, session?.workingFile?.absolutePath) {
        session?.sourceUri?.toString() ?: session?.workingFile?.absolutePath ?: session?.fileName ?: "sheet"
    }

    var workbook by remember(session?.id) { mutableStateOf<SpreadsheetWorkbook?>(null) }
    var isLoading by remember(session?.id) { mutableStateOf(true) }
    var loadError by remember(session?.id) { mutableStateOf<String?>(null) }
    var loadingJob by remember { mutableStateOf<Job?>(null) }
    var allowLargeFileLoad by remember(session?.id) { mutableStateOf(false) }

    var isDirty by remember(session?.id) { mutableStateOf(session?.isDirty == true) }
    val undoManager = remember(session?.id) { SpreadsheetUndoManager(maxSteps = 120) }
    var undoVersion by remember(session?.id) { mutableIntStateOf(0) }

    // View & layout state
    var viewMode by remember(session?.id) { mutableStateOf(SheetViewMode.FIT_SHEET) }
    var zoomScale by remember(session?.id) { mutableFloatStateOf(1f) }
    var darkGrid by remember(session?.id) { mutableStateOf(false) }

    // Ribbon & bars
    var activeRibbonTab by remember(session?.id) { mutableStateOf(SpreadsheetRibbonTab.FORMAT) }
    var ribbonExpanded by remember(session?.id) { mutableStateOf(false) }
    var activeModal by remember { mutableStateOf(SheetModalDialog.NONE) }
    var formulaLibraryCat by remember { mutableStateOf<FormulaCategory?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showClearPopup by remember { mutableStateOf(false) }

    // Selection & editing
    var activeCell by remember(session?.id) { mutableStateOf(CellCoord(0, 0)) }
    var selectionRanges by remember(session?.id) { mutableStateOf(listOf(CellRange(0, 0, 0, 0))) }
    var multiSelectMode by remember(session?.id) { mutableStateOf(false) }
    var showFloatingMiniMenu by remember(session?.id) { mutableStateOf(false) }
    var clipboardData by remember { mutableStateOf<CellClipboardData?>(null) }
    var tapRefMode by remember { mutableStateOf(false) }
    var recentFunctions = remember { mutableStateListOf("SUM", "AVERAGE", "COUNT", "IF", "VLOOKUP") }

    // Formula bar buffer
    var formulaInput by remember(session?.id) { mutableStateOf(TextFieldValue("")) }
    var formulaBarFocusedCell by remember(session?.id) { mutableStateOf(CellCoord(0, 0)) }

    // Filter state (preserve Filter!)
    var filterCol by remember(session?.id) { mutableIntStateOf(-1) }
    var filterQuery by remember(session?.id) { mutableStateOf("") }

    // Find & Replace state
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }
    var wholeCell by remember { mutableStateOf(false) }
    var searchFormulas by remember { mutableStateOf(false) }
    var searchAllSheets by remember { mutableStateOf(false) }
    var currentMatchIdx by remember { mutableIntStateOf(0) }

    // Sheet tab action state
    var pendingSheetActionIdx by remember { mutableIntStateOf(0) }
    var pendingDraftToRestore by remember(session?.id) { mutableStateOf<SpreadsheetWorkbook?>(null) }

    // Screen Cast state
    var showCastSheet by remember { mutableStateOf(false) }
    val tvCastStatus by TvCastManager.status.collectAsStateWithLifecycle()

    // Photo Picker for Insert Image
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val wb = workbook ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val imgBytes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }.getOrNull()
                }
                if (imgBytes != null && imgBytes.isNotEmpty()) {
                    val sheet = wb.sheets[wb.activeSheetIndex]
                    undoManager.recordBeforeMutation(
                        SpreadsheetHistoryEntry(wb, activeCell, selectionRanges.lastOrNull() ?: CellRange(activeCell.row, activeCell.col, activeCell.row, activeCell.col))
                    )
                    undoVersion++
                    val newImg = SheetEmbeddedImage(
                        fromRow = activeCell.row,
                        fromCol = activeCell.col,
                        toRow = activeCell.row + 4,
                        toCol = activeCell.col + 2,
                        imageBytes = imgBytes
                    )
                    val updatedSheet = sheet.copy(images = sheet.images + newImg)
                    workbook = wb.copy(sheets = wb.sheets.mapIndexed { idx, s -> if (idx == wb.activeSheetIndex) updatedSheet else s })
                    isDirty = true
                }
            }
        }
    }

    // Load file with >50MB guard + draft restore check
    LaunchedEffect(session?.id, allowLargeFileLoad) {
        val s = session ?: return@LaunchedEffect
        val fileBytes = maxOf(s.sizeBytes, s.workingFile.length())
        if (fileBytes > 50L * 1024L * 1024L && !allowLargeFileLoad) {
            isLoading = false
            activeModal = SheetModalDialog.LARGE_FILE_CONFIRM
            return@LaunchedEffect
        }
        isLoading = true
        loadError = null
        val job = scope.launch {
            val res = runCatching {
                if (s.docType == DocType.CSV) {
                    mainVm.spreadsheetService.readCsv(s.workingFile)
                } else {
                    mainVm.spreadsheetService.readXlsx(s.workingFile)
                }
            }
            res.onSuccess { parsed ->
                val savedDraft = withContext(Dispatchers.IO) {
                    SpreadsheetDraftStore.loadDraft(context, docKey, parsed)
                }
                workbook = parsed
                isLoading = false
                if (savedDraft != null) {
                    pendingDraftToRestore = savedDraft
                }
                // Sync formula bar to initial cell
                val initRaw = parsed.sheets.getOrNull(parsed.activeSheetIndex)
                    ?.rows?.getOrNull(0)?.getOrNull(0).orEmpty()
                formulaInput = TextFieldValue(initRaw, TextRange(initRaw.length))
                formulaBarFocusedCell = CellCoord(0, 0)
            }.onFailure { err ->
                if (err !is CancellationException) {
                    loadError = err.message ?: "Unable to open spreadsheet."
                    isLoading = false
                }
            }
        }
        loadingJob = job
    }

    // Debounced Autosave Draft Persistence
    LaunchedEffect(workbook, isDirty) {
        val wb = workbook ?: return@LaunchedEffect
        if (isDirty) {
            delay(850L)
            withContext(Dispatchers.IO) {
                SpreadsheetDraftStore.saveDraft(context, docKey, wb)
            }
        }
    }

    // Live Cast update when workbook edits or sheet changes
    LaunchedEffect(tvCastStatus.isRunning, workbook, session?.fileName) {
        if (tvCastStatus.isRunning && workbook != null) {
            TvCastManager.updateDocumentOrPage(
                title = session?.fileName ?: "Spreadsheet",
                invalidateCache = true
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            loadingJob?.cancel()
            TvCastManager.stopCasting()
        }
    }

    val wb = workbook
    val activeSheet = wb?.sheets?.getOrNull(wb.activeSheetIndex)

    fun activePrimaryRange(): CellRange =
        selectionRanges.lastOrNull() ?: CellRange(activeCell.row, activeCell.col, activeCell.row, activeCell.col)

    fun mutateSheet(recordUndo: Boolean = true, transform: (SpreadsheetSheet) -> SpreadsheetSheet) {
        val currentWb = workbook ?: return
        val sIdx = currentWb.activeSheetIndex.coerceIn(0, currentWb.sheets.lastIndex)
        val curSheet = currentWb.sheets[sIdx]
        if (recordUndo) {
            undoManager.recordBeforeMutation(
                SpreadsheetHistoryEntry(currentWb, activeCell, activePrimaryRange())
            )
            undoVersion++
        }
        val nextSheet = transform(curSheet)
        workbook = currentWb.copy(
            sheets = currentWb.sheets.mapIndexed { idx, s -> if (idx == sIdx) nextSheet else s }
        )
        isDirty = true
    }

    fun mutateWorkbook(recordUndo: Boolean = true, transform: (SpreadsheetWorkbook) -> SpreadsheetWorkbook) {
        val currentWb = workbook ?: return
        if (recordUndo) {
            undoManager.recordBeforeMutation(
                SpreadsheetHistoryEntry(currentWb, activeCell, activePrimaryRange())
            )
            undoVersion++
        }
        workbook = transform(currentWb)
        isDirty = true
    }

    fun syncFormulaBarToCell(wbNow: SpreadsheetWorkbook, row: Int, col: Int) {
        val s = wbNow.sheets.getOrNull(wbNow.activeSheetIndex)
        val raw = s?.rows?.getOrNull(row)?.getOrNull(col).orEmpty()
        formulaInput = TextFieldValue(raw, TextRange(raw.length))
        formulaBarFocusedCell = CellCoord(row, col)
    }

    fun commitFormulaBar(moveDown: Boolean = true) {
        val currentWb = workbook ?: return
        val target = formulaBarFocusedCell
        val curRaw = currentWb.sheets.getOrNull(currentWb.activeSheetIndex)
            ?.rows?.getOrNull(target.row)?.getOrNull(target.col).orEmpty()
        if (formulaInput.text != curRaw) {
            mutateSheet(recordUndo = true) { sheet ->
                SpreadsheetOperations.applyCellInput(sheet, target.row, target.col, formulaInput.text, currentWb.date1904)
            }
        }
        if (moveDown) {
            val nextR = target.row + 1
            activeCell = CellCoord(nextR, target.col)
            selectionRanges = listOf(CellRange(nextR, target.col, nextR, target.col))
            workbook?.let { syncFormulaBarToCell(it, nextR, target.col) }
        }
    }

    fun selectCellOrInsertRef(row: Int, col: Int) {
        val currentWb = workbook ?: return
        val lastOp = formulaInput.text.lastOrNull()
        val isEditingFormula = formulaInput.text.startsWith("=") && (tapRefMode || lastOp == '=' || lastOp == '+' || lastOp == '-' || lastOp == '*' || lastOp == '/' || lastOp == '(' || lastOp == ',' || lastOp == ':')
        if (isEditingFormula) {
            val ref = "${mainVm.spreadsheetService.colIndexToLetter(col)}${row + 1}"
            val txt = formulaInput.text
            val pos = formulaInput.selection.start.coerceIn(0, txt.length)
            val endPos = formulaInput.selection.end.coerceIn(pos, txt.length)
            val newText = txt.substring(0, pos) + ref + txt.substring(endPos)
            val newCursor = pos + ref.length
            formulaInput = TextFieldValue(newText, TextRange(newCursor))
            return
        }

        // Commit any pending edit in previous cell automatically
        val prevRaw = currentWb.sheets.getOrNull(currentWb.activeSheetIndex)
            ?.rows?.getOrNull(formulaBarFocusedCell.row)?.getOrNull(formulaBarFocusedCell.col).orEmpty()
        if (formulaInput.text != prevRaw) {
            mutateSheet(recordUndo = true) { sheet ->
                SpreadsheetOperations.applyCellInput(sheet, formulaBarFocusedCell.row, formulaBarFocusedCell.col, formulaInput.text, currentWb.date1904)
            }
        }

        val rangeForTap = currentWb.sheets.getOrNull(currentWb.activeSheetIndex)
            ?.merges?.firstOrNull { it.contains(row, col) }
            ?: CellRange(row, col, row, col)
        activeCell = CellCoord(rangeForTap.minRow, rangeForTap.minCol)
        selectionRanges = if (multiSelectMode) {
            selectionRanges + rangeForTap
        } else {
            listOf(rangeForTap)
        }
        showFloatingMiniMenu = false
        workbook?.let { syncFormulaBarToCell(it, rangeForTap.minRow, rangeForTap.minCol) }
    }

    fun performUndo() {
        val currentWb = workbook ?: return
        val prev = undoManager.undo(
            SpreadsheetHistoryEntry(currentWb, activeCell, activePrimaryRange())
        ) ?: return
        undoVersion++
        workbook = prev.workbook
        activeCell = prev.activeCell
        selectionRanges = listOf(prev.selection)
        syncFormulaBarToCell(prev.workbook, prev.activeCell.row, prev.activeCell.col)
        isDirty = true
    }

    fun performRedo() {
        val currentWb = workbook ?: return
        val next = undoManager.redo(
            SpreadsheetHistoryEntry(currentWb, activeCell, activePrimaryRange())
        ) ?: return
        undoVersion++
        workbook = next.workbook
        activeCell = next.activeCell
        selectionRanges = listOf(next.selection)
        syncFormulaBarToCell(next.workbook, next.activeCell.row, next.activeCell.col)
        isDirty = true
    }

    fun performCopy(isCut: Boolean) {
        val currentWb = workbook ?: return
        val sIdx = currentWb.activeSheetIndex
        val s = currentWb.sheets[sIdx]
        val r = activePrimaryRange()
        val data = SpreadsheetOperations.copyRange(s, sIdx, r, isCut = isCut)
        clipboardData = data
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Cells", data.toPlainTsv()))
        if (isCut) {
            mutateSheet { cur -> SpreadsheetOperations.clearRange(cur, listOf(r), clearContents = true, clearFormats = false) }
        }
        showFloatingMiniMenu = false
        mainVm.showToast(if (isCut) "Cut ${r.cellCount} cell(s)" else "Copied ${r.cellCount} cell(s)")
    }

    fun performPaste(valuesOnly: Boolean) {
        val currentWb = workbook ?: return
        val cb = clipboardData ?: run {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val plain = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
            if (!plain.isNullOrEmpty()) {
                val parsed = plain.lines().map { line -> line.split('\t') }
                CellClipboardData(parsed, List(parsed.size) { r -> List(parsed[r].size) { null } })
            } else null
        } ?: return

        mutateSheet { cur ->
            SpreadsheetOperations.pasteAt(
                sheet = cur,
                targetRow = activeCell.row,
                targetCol = activeCell.col,
                clipboard = cb,
                valuesOnly = valuesOnly,
                workbook = currentWb
            )
        }
        workbook?.let { syncFormulaBarToCell(it, activeCell.row, activeCell.col) }
        showFloatingMiniMenu = false
    }

    val performSaveCopyAs: () -> Unit = {
        val currentWb = workbook
        if (currentWb != null) {
            val isCsv = session?.docType == DocType.CSV
            mainVm.runTask("Saving Copy", if (isCsv) "Writing CSV..." else "Writing XLSX...") {
                if (isCsv && activeSheet != null) {
                    val out = mainVm.fileHelper.createTempFile("sheet", "csv")
                    out.writeText(mainVm.spreadsheetService.exportToCsv(activeSheet, currentWb.delimiter))
                    mainVm.requestSaveAs(out, mainVm.reservePaperlyName("csv").fullFileName, "text/csv")
                } else {
                    val out = mainVm.fileHelper.createTempFile("sheet", "xlsx")
                    mainVm.spreadsheetService.writeXlsx(currentWb, out)
                    mainVm.requestSaveAs(out, mainVm.reservePaperlyName("xlsx").fullFileName, FileHelperService.mimeForExtension("xlsx"))
                }
                withContext(Dispatchers.IO) { SpreadsheetDraftStore.clearDraft(context, docKey) }
                isDirty = false
            }
        }
    }

    val performReplaceOriginalSave: () -> Unit = {
        val currentWb = workbook
        if (currentWb != null) {
            val isCsv = session?.docType == DocType.CSV
            val isLegacyXls = session?.fileName?.endsWith(".xls", ignoreCase = true) == true
            mainVm.runTask("Saving Spreadsheet", "Updating original file...") {
                val out = if (isCsv && activeSheet != null) {
                    mainVm.fileHelper.createTempFile("save", "csv").apply {
                        writeText(mainVm.spreadsheetService.exportToCsv(activeSheet, currentWb.delimiter))
                    }
                } else {
                    val f = mainVm.fileHelper.createTempFile("save", "xlsx")
                    mainVm.spreadsheetService.writeXlsx(currentWb, f)
                }
                val filePath = if (session?.sourceUri?.scheme == "file") session?.sourceUri?.path else session?.workingFile?.absolutePath
                val uriStr = session?.sourceUri?.toString()
                if (isLegacyXls) {
                    // Legacy .xls cannot be overwritten in-place as OOXML; save a modern .xlsx copy cleanly
                    val base = session?.fileName?.substringBeforeLast('.') ?: "Spreadsheet"
                    mainVm.requestSaveAs(out, "$base.xlsx", FileHelperService.mimeForExtension("xlsx"))
                    withContext(Dispatchers.IO) { SpreadsheetDraftStore.clearDraft(context, docKey) }
                    isDirty = false
                } else {
                    withContext(Dispatchers.Main) {
                        mainVm.overwriteLocalOrUriFile(out, filePath, uriStr) { ok ->
                            if (ok) {
                                scope.launch(Dispatchers.IO) { SpreadsheetDraftStore.clearDraft(context, docKey) }
                                isDirty = false
                                mainVm.showToast("Saved ${session?.fileName ?: "spreadsheet"}")
                            } else {
                                mainVm.showToast("Read-only location — save as a new copy.", MessageType.INFO)
                                performSaveCopyAs()
                            }
                        }
                    }
                }
            }
        }
    }

    val exportWorkbookAsPdf: () -> Unit = {
        val currentWb = workbook
        if (currentWb != null) {
            mainVm.runTask("Exporting PDF", "Rendering ${currentWb.sheets.size} sheet(s)...") {
                val out = mainVm.fileHelper.createTempFile("sheet", "pdf")
                mainVm.spreadsheetService.exportToPdf(currentWb, out)
                mainVm.requestSaveAs(out, mainVm.reservePaperlyName("pdf").fullFileName, "application/pdf")
            }
        }
    }

    val shareEditedWorkbook: () -> Unit = {
        val currentWb = workbook
        val curSheet = currentWb?.sheets?.getOrNull(currentWb.activeSheetIndex)
        if (currentWb != null) {
            val isCsv = session?.docType == DocType.CSV
            val origName = session?.fileName ?: if (isCsv) "sheet.csv" else "sheet.xlsx"
            mainVm.runTask("Preparing Share", if (isCsv) "Writing CSV..." else "Writing workbook...") {
                if (isCsv && curSheet != null) {
                    val out = mainVm.fileHelper.createTempFile("share", "csv")
                    out.writeText(mainVm.spreadsheetService.exportToCsv(curSheet, currentWb.delimiter))
                    mainVm.shareFile(out, "csv", exactFileName = origName)
                } else {
                    val out = mainVm.fileHelper.createTempFile("share", "xlsx")
                    mainVm.spreadsheetService.writeXlsx(currentWb, out)
                    mainVm.shareFile(out, "xlsx", exactFileName = origName)
                }
            }
        }
    }

    val shareWorkbook: () -> Unit = {
        val origName = session?.fileName ?: if (session?.docType == DocType.CSV) "sheet.csv" else "sheet.xlsx"
        val working = session?.workingFile
        when {
            !isDirty && working != null -> mainVm.shareFile(working, origName.substringAfterLast('.', "xlsx"), exactFileName = origName)
            isDirty && session?.sourceUri != null -> activeModal = SheetModalDialog.SHARE_CHOICE
            else -> shareEditedWorkbook()
        }
    }

    val printWorkbook: () -> Unit = {
        val currentWb = workbook
        if (currentWb != null) {
            scope.launch {
                val tmp = withContext(Dispatchers.IO) {
                    val out = File.createTempFile("sheet_print_", ".pdf", context.cacheDir)
                    mainVm.spreadsheetService.exportToPdf(currentWb, out)
                    out
                }
                val res = FileActionsService.printDocument(
                    context = context,
                    sourceFile = tmp,
                    displayName = session?.fileName ?: "Spreadsheet",
                    docType = DocType.PDF,
                    pdfService = mainVm.pdfService,
                    docxService = mainVm.docxService,
                    spreadsheetService = mainVm.spreadsheetService,
                    pptxService = mainVm.pptxService
                )
                res.onFailure { mainVm.showToast(it.message ?: "Unable to print.", MessageType.ERROR) }
            }
        }
    }

    val openOrStartCast: () -> Unit = {
        val currentWb = workbook
        if (currentWb != null) {
            scope.launch {
                if (!tvCastStatus.isRunning) {
                    val castPdf = File(context.cacheDir, "sheet_cast_${session?.id ?: "active"}.pdf")
                    val count = runCatching {
                        withContext(Dispatchers.IO) {
                            mainVm.spreadsheetService.exportToPdf(currentWb, castPdf)
                            mainVm.pdfService.getPageCount(castPdf).coerceAtLeast(1)
                        }
                    }.getOrElse { err ->
                        mainVm.showToast(err.message ?: "Unable to cast spreadsheet.", MessageType.ERROR)
                        return@launch
                    }
                    TvCastManager.startCasting(
                        context = context,
                        title = session?.fileName ?: "Spreadsheet",
                        totalPages = count,
                        initialPage = 0
                    ) { idx ->
                        val bmp = mainVm.pdfService.renderPageBitmap(castPdf, idx, targetWidthPx = 1440)
                        try { TvCastManager.bitmapToPngBytes(bmp) } finally { bmp.recycle() }
                    }
                } else {
                    TvCastManager.refreshEndpoints()
                }
                showCastSheet = true
            }
        }
    }

    // Derived formula highlights & Find matches
    val formulaHighlights = remember(formulaInput.text) {
        if (formulaInput.text.startsWith("=")) {
            SpreadsheetFormulaEngine.extractFormulaHighlights(formulaInput.text)
        } else emptyList()
    }

    val searchMatches by remember(wb, wb?.activeSheetIndex, findQuery, matchCase, wholeCell, searchFormulas, searchAllSheets, activeRibbonTab) {
        derivedStateOf {
            if (wb == null || activeRibbonTab != SpreadsheetRibbonTab.FIND || findQuery.isBlank()) {
                emptyList()
            } else {
                SpreadsheetOperations.findMatches(wb, wb.activeSheetIndex, findQuery, matchCase, wholeCell, searchFormulas, searchAllSheets)
            }
        }
    }

    val filteredRowIndices by remember(activeSheet, filterCol, filterQuery) {
        derivedStateOf<Set<Int>?> {
            if (activeSheet == null || filterCol < 0 || filterQuery.isBlank()) {
                null
            } else {
                buildSet<Int> {
                    add(0)
                    activeSheet.rows.forEachIndexed { rIdx, _ ->
                        val v = if (wb != null) {
                            mainVm.spreadsheetService.evaluateCellDisplay(wb, wb.activeSheetIndex, rIdx, filterCol)
                        } else ""
                        if (v.contains(filterQuery, ignoreCase = true)) add(rIdx)
                    }
                }
            }
        }
    }

    fun jumpToMatch(index: Int) {
        if (searchMatches.isEmpty() || wb == null) return
        val wrapped = ((index % searchMatches.size) + searchMatches.size) % searchMatches.size
        currentMatchIdx = wrapped
        val m = searchMatches[wrapped]
        if (m.sheetIndex != wb.activeSheetIndex) {
            workbook = wb.copy(activeSheetIndex = m.sheetIndex)
        }
        activeCell = CellCoord(m.row, m.col)
        selectionRanges = listOf(CellRange(m.row, m.col, m.row, m.col))
        workbook?.let { syncFormulaBarToCell(it, m.row, m.col) }
    }

    fun handleRibbonAction(action: String) {
        val currentWb = workbook ?: return
        val curSheet = currentWb.sheets.getOrNull(currentWb.activeSheetIndex) ?: return
        val range = activePrimaryRange()
        when (action) {
            "SAVE" -> activeModal = SheetModalDialog.SAVE_CHOICE
            "SAVE_AS" -> performSaveCopyAs()
            "PRINT" -> printWorkbook()
            "SHARE" -> shareWorkbook()
            "CAST" -> openOrStartCast()
            "EXPORT_PDF" -> exportWorkbookAsPdf()
            "EXPORT_CSV" -> {
                val out = mainVm.fileHelper.createTempFile("sheet", "csv")
                out.writeText(mainVm.spreadsheetService.exportToCsv(curSheet, currentWb.delimiter))
                mainVm.requestSaveAs(out, mainVm.reservePaperlyName("csv").fullFileName, "text/csv")
            }
            "EXPORT_JSON" -> {
                val out = mainVm.fileHelper.createTempFile("sheet", "json")
                out.writeText(mainVm.spreadsheetService.exportToJson(curSheet))
                mainVm.requestSaveAs(out, mainVm.reservePaperlyName("json").fullFileName, "application/json")
            }
            "TOGGLE_DARK_GRID" -> darkGrid = !darkGrid
            "CUT" -> performCopy(isCut = true)
            "COPY" -> performCopy(isCut = false)
            "PASTE" -> performPaste(valuesOnly = false)
            "PASTE_VALUES" -> performPaste(valuesOnly = true)
            "CLEAR_MENU" -> showClearPopup = true
            "FILL_DOWN" -> {
                val targetRange = if (range.minRow == range.maxRow) {
                    CellRange(range.minRow, range.minCol, range.minRow + 1, range.maxCol)
                } else range
                mutateSheet { SpreadsheetOperations.fillDown(it, targetRange) }
                syncFormulaBarToCell(workbook!!, activeCell.row, activeCell.col)
            }
            "FILL_RIGHT" -> {
                val targetRange = if (range.minCol == range.maxCol) {
                    CellRange(range.minRow, range.minCol, range.maxRow, range.minCol + 1)
                } else range
                mutateSheet { SpreadsheetOperations.fillRight(it, targetRange) }
                syncFormulaBarToCell(workbook!!, activeCell.row, activeCell.col)
            }
            "SORT_ASC" -> mutateSheet { SpreadsheetOperations.sortColumn(it, activeCell.col, ascending = true, keepHeaderRow = currentWb.freezeHeaderRow || curSheet.frozenRows > 0) }
            "SORT_DESC" -> mutateSheet { SpreadsheetOperations.sortColumn(it, activeCell.col, ascending = false, keepHeaderRow = currentWb.freezeHeaderRow || curSheet.frozenRows > 0) }
            "FILTER" -> activeModal = SheetModalDialog.FILTER_COL
            "FREEZE_PANES" -> activeModal = SheetModalDialog.FREEZE_PANES
            "SELECT_ALL" -> {
                val maxR = (curSheet.rows.size - 1).coerceAtLeast(0)
                val maxC = ((curSheet.rows.maxOfOrNull { it.size } ?: 1) - 1).coerceAtLeast(0)
                selectionRanges = listOf(CellRange(0, 0, maxR, maxC))
            }
            "TOGGLE_MULTI_SELECT" -> multiSelectMode = !multiSelectMode
            "ADD_ROW", "INSERT_ROW_BELOW" -> mutateSheet { SpreadsheetOperations.insertRow(it, activeCell.row + 1) }
            "INSERT_ROW_ABOVE" -> mutateSheet { SpreadsheetOperations.insertRow(it, activeCell.row) }
            "ADD_COL", "INSERT_COL_RIGHT" -> mutateSheet { SpreadsheetOperations.insertColumn(it, activeCell.col + 1) }
            "INSERT_COL_LEFT" -> mutateSheet { SpreadsheetOperations.insertColumn(it, activeCell.col) }
            "DEL_ROW" -> {
                if (curSheet.rows.size > 1) {
                    mutateSheet { SpreadsheetOperations.deleteRow(it, activeCell.row) }
                    val nextR = activeCell.row.coerceAtMost((workbook?.sheets?.getOrNull(currentWb.activeSheetIndex)?.rows?.lastIndex ?: 0))
                    activeCell = CellCoord(nextR, activeCell.col)
                    selectionRanges = listOf(CellRange(nextR, activeCell.col, nextR, activeCell.col))
                }
            }
            "DEL_COL" -> {
                val maxC = curSheet.rows.maxOfOrNull { it.size } ?: 0
                if (maxC > 1) {
                    mutateSheet { SpreadsheetOperations.deleteColumn(it, activeCell.col) }
                    val nextC = activeCell.col.coerceAtMost(maxC - 2).coerceAtLeast(0)
                    activeCell = CellCoord(activeCell.row, nextC)
                    selectionRanges = listOf(CellRange(activeCell.row, nextC, activeCell.row, nextC))
                }
            }
            "NEW_SHEET" -> {
                val nextNum = currentWb.sheets.size + 1
                mutateWorkbook { w ->
                    w.copy(
                        sheets = w.sheets + SpreadsheetSheet(name = "Sheet$nextNum", rows = List(20) { List(8) { "" } }),
                        activeSheetIndex = w.sheets.size
                    )
                }
                activeCell = CellCoord(0, 0)
                selectionRanges = listOf(CellRange(0, 0, 0, 0))
            }
            "DUP_SHEET" -> {
                val clone = curSheet.copy(name = "${curSheet.name} (Copy)")
                mutateWorkbook { w ->
                    val list = w.sheets.toMutableList().apply { add(w.activeSheetIndex + 1, clone) }
                    w.copy(sheets = list, activeSheetIndex = w.activeSheetIndex + 1)
                }
            }
            "INSERT_LINK" -> activeModal = SheetModalDialog.INSERT_LINK
            "INSERT_COMMENT" -> activeModal = SheetModalDialog.INSERT_COMMENT
            "INSERT_IMAGE" -> imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            "INSERT_DATE" -> {
                val today = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date())
                mutateSheet { SpreadsheetOperations.applyCellInput(it, activeCell.row, activeCell.col, today, currentWb.date1904) }
                workbook?.let { syncFormulaBarToCell(it, activeCell.row, activeCell.col) }
            }
            "INSERT_TIME" -> {
                val now = SimpleDateFormat("HH:mm", Locale.US).format(Date())
                mutateSheet { SpreadsheetOperations.applyCellInput(it, activeCell.row, activeCell.col, now, currentWb.date1904) }
                workbook?.let { syncFormulaBarToCell(it, activeCell.row, activeCell.col) }
            }
            "INSERT_SYMBOL" -> activeModal = SheetModalDialog.SPECIAL_SYMBOLS
            "TOGGLE_BOLD" -> mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(bold = !st.bold) } }
            "TOGGLE_ITALIC" -> mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(italic = !st.italic) } }
            "TOGGLE_UNDERLINE" -> mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(underline = !st.underline) } }
            "TOGGLE_STRIKE" -> mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(strikethrough = !st.strikethrough) } }
            "CYCLE_FONT_SIZE" -> {
                val sizes = listOf(9f, 10f, 11f, 12f, 14f, 16f, 18f, 22f)
                val families = listOf("Sans", "Serif", "Monospace")
                val curStyle = curSheet.cellStyles[SheetCellKey.of(activeCell.row, activeCell.col)] ?: SheetCellStyle()
                val nextSize = sizes.firstOrNull { it > curStyle.fontSizeSp + 0.5f } ?: sizes.first()
                val nextFamily = if (nextSize == sizes.first()) {
                    families[(families.indexOf(curStyle.fontFamily) + 1) % families.size]
                } else curStyle.fontFamily
                mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(fontSizeSp = nextSize, fontFamily = nextFamily) } }
            }
            "TEXT_COLOR" -> activeModal = SheetModalDialog.TEXT_COLOR
            "FILL_COLOR" -> activeModal = SheetModalDialog.FILL_COLOR
            "BORDERS" -> activeModal = SheetModalDialog.BORDERS
            "ALIGN_LEFT" -> mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(hAlign = SheetHAlign.LEFT) } }
            "ALIGN_CENTER" -> mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(hAlign = SheetHAlign.CENTER) } }
            "ALIGN_RIGHT" -> mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(hAlign = SheetHAlign.RIGHT) } }
            "VALIGN_TOP" -> mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(vAlign = SheetVAlign.TOP) } }
            "VALIGN_MID" -> mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(vAlign = SheetVAlign.MIDDLE) } }
            "VALIGN_BOT" -> mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(vAlign = SheetVAlign.BOTTOM) } }
            "TOGGLE_WRAP" -> mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(wrapText = !st.wrapText) } }
            "TOGGLE_MERGE" -> {
                mutateSheet { sheet -> SpreadsheetOperations.toggleMerge(sheet, range).first }
            }
            "NUM_FORMAT" -> activeModal = SheetModalDialog.NUMBER_FORMAT
            "INC_DECIMALS", "DEC_DECIMALS" -> {
                val delta = if (action == "INC_DECIMALS") 1 else -1
                mutateSheet {
                    SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st ->
                        val nextFmt = SpreadsheetFormatter.adjustDecimals(st.numberFormat, delta)
                        st.copy(numberFormat = nextFmt)
                    }
                }
            }
            "CELL_SIZE_CM" -> activeModal = SheetModalDialog.CELL_SIZE
            "HIDE_TOGGLE" -> {
                mutateSheet { sheet ->
                    val nextHiddenRows = if (range.minRow != range.maxRow || range.maxCol - range.minCol == 0) {
                        val allHidden = (range.minRow..range.maxRow).all { it in sheet.hiddenRows }
                        if (allHidden) sheet.hiddenRows - (range.minRow..range.maxRow).toSet()
                        else sheet.hiddenRows + (range.minRow..range.maxRow).toSet()
                    } else sheet.hiddenRows
                    sheet.copy(hiddenRows = nextHiddenRows)
                }
            }
            "CONDITIONAL_RULE" -> activeModal = SheetModalDialog.CONDITIONAL_RULE
            "CLEAR_FORMATS" -> mutateSheet { SpreadsheetOperations.clearRange(it, selectionRanges, clearContents = false, clearFormats = true) }
            "FIND_NEXT" -> jumpToMatch(currentMatchIdx + 1)
            "REPLACE_ONE" -> {
                val target = searchMatches.getOrNull(currentMatchIdx) ?: return
                mutateWorkbook { w ->
                    val s = w.sheets[target.sheetIndex]
                    val curVal = s.rows.getOrNull(target.row)?.getOrNull(target.col).orEmpty()
                    val replaced = if (wholeCell) replaceQuery else curVal.replace(findQuery, replaceQuery, ignoreCase = !matchCase)
                    val nextS = SpreadsheetOperations.applyCellInput(s, target.row, target.col, replaced, w.date1904)
                    w.copy(sheets = w.sheets.mapIndexed { i, sh -> if (i == target.sheetIndex) nextS else sh })
                }
            }
            "REPLACE_ALL" -> {
                if (searchMatches.isEmpty()) return
                mutateWorkbook { w ->
                    var sheetsList = w.sheets.toMutableList()
                    searchMatches.forEach { m ->
                        val s = sheetsList[m.sheetIndex]
                        val curVal = s.rows.getOrNull(m.row)?.getOrNull(m.col).orEmpty()
                        val replaced = if (wholeCell) replaceQuery else curVal.replace(findQuery, replaceQuery, ignoreCase = !matchCase)
                        sheetsList[m.sheetIndex] = SpreadsheetOperations.applyCellInput(s, m.row, m.col, replaced, w.date1904)
                    }
                    w.copy(sheets = sheetsList)
                }
            }
        }
    }

    val handleBack = {
        when {
            activeModal != SheetModalDialog.NONE -> activeModal = SheetModalDialog.NONE
            isDirty -> activeModal = SheetModalDialog.UNSAVED_EXIT
            else -> onNavigateBack()
        }
    }
    BackHandler(onBack = handleBack)

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion,
        subtle = true
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .fillMaxSize()
                .focusable()
                .onPreviewKeyEvent { evt ->
                    if (evt.type != KeyEventType.KeyDown || workbook == null) return@onPreviewKeyEvent false
                    if (evt.isCtrlPressed) {
                        when (evt.key) {
                            Key.Z -> { performUndo(); true }
                            Key.Y -> { performRedo(); true }
                            Key.C -> { performCopy(isCut = false); true }
                            Key.X -> { performCopy(isCut = true); true }
                            Key.V -> { performPaste(valuesOnly = false); true }
                            Key.S -> { activeModal = SheetModalDialog.SAVE_CHOICE; true }
                            Key.F -> { activeRibbonTab = SpreadsheetRibbonTab.FIND; ribbonExpanded = true; true }
                            else -> false
                        }
                    } else {
                        when (evt.key) {
                            Key.DirectionDown -> {
                                selectCellOrInsertRef(activeCell.row + 1, activeCell.col); true
                            }
                            Key.DirectionUp -> {
                                selectCellOrInsertRef((activeCell.row - 1).coerceAtLeast(0), activeCell.col); true
                            }
                            Key.DirectionRight, Key.Tab -> {
                                selectCellOrInsertRef(activeCell.row, activeCell.col + 1); true
                            }
                            Key.DirectionLeft -> {
                                selectCellOrInsertRef(activeCell.row, (activeCell.col - 1).coerceAtLeast(0)); true
                            }
                            Key.Enter -> { commitFormulaBar(moveDown = true); true }
                            Key.Delete -> {
                                mutateSheet { SpreadsheetOperations.clearRange(it, selectionRanges, clearContents = true, clearFormats = false) }
                                workbook?.let { syncFormulaBarToCell(it, activeCell.row, activeCell.col) }
                                true
                            }
                            else -> false
                        }
                    }
                },
            topBar = {
                val bg = glassBarContainerColor(isDark = isDark, reduceTransparency = a11y.reduceTransparency)
                val hairline = glassBarHairlineColor(isDark = isDark)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .statusBarsPadding()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        IconButton(
                            onClick = handleBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sheet_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { activeModal = SheetModalDialog.RENAME_DOC }
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = session?.fileName ?: "Spreadsheet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(FileHelperService.formatBytes(session?.sizeBytes ?: 0L))
                                    if ((wb?.sheets?.size ?: 1) > 1) append(" • ${wb?.sheets?.size} sheets")
                                    if (isDirty) append(" • Unsaved")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isDirty) BurntOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }

                        // Always accessible Undo / Redo / Save
                        @Suppress("UNUSED_EXPRESSION")
                        undoVersion
                        IconButton(
                            onClick = { performUndo() },
                            enabled = undoManager.canUndo,
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("sheet_undo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                        }
                        IconButton(
                            onClick = { performRedo() },
                            enabled = undoManager.canRedo,
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("sheet_redo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                        }
                        IconButton(
                            onClick = { activeModal = SheetModalDialog.SAVE_CHOICE },
                            enabled = isDirty,
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("sheet_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = "Save spreadsheet",
                                tint = if (isDirty) BurntOrange else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                            )
                        }
                        IconButton(
                            onClick = openOrStartCast,
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("sheet_cast_button")
                        ) {
                            Icon(
                                imageVector = if (tvCastStatus.isRunning) Icons.Default.CastConnected else Icons.Default.Cast,
                                contentDescription = "Cast spreadsheet to screen",
                                tint = if (tvCastStatus.isRunning) BurntOrange else MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier
                                    .size(42.dp)
                                    .testTag("sheet_more_export_button")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More spreadsheet options")
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(text = { Text("Save / Export") }, onClick = { showOverflowMenu = false; activeModal = SheetModalDialog.EXPORT_SHEET })
                                DropdownMenuItem(text = { Text("Export as PDF") }, onClick = { showOverflowMenu = false; exportWorkbookAsPdf() })
                                DropdownMenuItem(text = { Text("Share") }, onClick = { showOverflowMenu = false; shareWorkbook() })
                                DropdownMenuItem(text = { Text("Print") }, onClick = { showOverflowMenu = false; printWorkbook() })
                                DropdownMenuItem(text = { Text("Rename file") }, onClick = { showOverflowMenu = false; activeModal = SheetModalDialog.RENAME_DOC })
                                DropdownMenuItem(text = { Text("View Sheet Summary") }, onClick = { showOverflowMenu = false; activeModal = SheetModalDialog.VIEW_SHEET_SUMMARY })
                                DropdownMenuItem(
                                    text = { Text(if (darkGrid) "Light Grid Surround" else "Dark Grid Mode") },
                                    onClick = { showOverflowMenu = false; darkGrid = !darkGrid }
                                )
                                if (onOpenPaperlyHome != null) {
                                    DropdownMenuItem(
                                        text = { Text("Open Paperly Home") },
                                        leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) },
                                        onClick = { showOverflowMenu = false; onOpenPaperlyHome() }
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = hairline)
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
            ) {
                when {
                    isLoading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ProgressOverlayDialog(
                                progress = OperationProgress(
                                    title = "Opening Spreadsheet",
                                    detail = session?.fileName ?: "Parsing cells & styles...",
                                    progress = null,
                                    isCancellable = true
                                ),
                                onCancel = {
                                    loadingJob?.cancel()
                                    isLoading = false
                                    onNavigateBack()
                                }
                            )
                        }
                    }

                    loadError != null -> ErrorStateView(loadError!!, onBack = onNavigateBack)

                    wb != null && activeSheet != null -> {
                        val activeStyle = activeSheet.cellStyles[SheetCellKey.of(activeCell.row, activeCell.col)] ?: SheetCellStyle()
                        val isRangeMerged = activeSheet.merges.any { m ->
                            val r = activePrimaryRange().normalized()
                            m.minRow <= r.maxRow && m.maxRow >= r.minRow && m.minCol <= r.maxCol && m.maxCol >= r.minCol
                        }
                        val colLetter = mainVm.spreadsheetService.colIndexToLetter(activeCell.col)
                        val cellRef = "$colLetter${activeCell.row + 1}"
                        val cycleErr = remember(wb, activeSheet, activeCell) {
                            val raw = activeSheet.rows.getOrNull(activeCell.row)?.getOrNull(activeCell.col).orEmpty()
                            raw.startsWith("=") && mainVm.spreadsheetService.evaluateCellDisplay(wb, wb.activeSheetIndex, activeCell.row, activeCell.col) == "#CYCLE!"
                        }

                        // 1) Glass Ribbon (FILE, EDIT, INSERT, FORMAT, FORMULAS, FIND + Fit/Grid/Page)
                        Box {
                            SpreadsheetGlassRibbon(
                                activeTab = activeRibbonTab,
                                isExpanded = ribbonExpanded,
                                docType = session?.docType ?: DocType.XLSX,
                                delimiter = wb.delimiter,
                                viewMode = viewMode,
                                darkGrid = darkGrid,
                                isDirty = isDirty,
                                canPaste = clipboardData != null,
                                multiSelectActive = multiSelectMode,
                                filterActive = filterCol >= 0 && filterQuery.isNotBlank(),
                                activeStyle = activeStyle,
                                isMerged = isRangeMerged,
                                onSelectTab = { tab ->
                                    activeRibbonTab = tab
                                    ribbonExpanded = true
                                },
                                onToggleExpanded = { ribbonExpanded = !ribbonExpanded },
                                onViewModeChange = { nextMode ->
                                    viewMode = nextMode
                                    if (nextMode == SheetViewMode.FIT_SHEET) zoomScale = 1f
                                },
                                onDelimiterChange = { del ->
                                    if (session?.docType == DocType.CSV && session?.workingFile != null) {
                                        scope.launch {
                                            val reloaded = mainVm.spreadsheetService.readCsv(session!!.workingFile, del)
                                            workbook = reloaded.copy(delimiter = del)
                                            activeCell = CellCoord(0, 0)
                                            selectionRanges = listOf(CellRange(0, 0, 0, 0))
                                        }
                                    } else {
                                        workbook = wb.copy(delimiter = del)
                                    }
                                },
                                onOpenFormulaCategory = { cat ->
                                    formulaLibraryCat = cat
                                    activeModal = SheetModalDialog.FORMULA_LIBRARY
                                },
                                onQuickFormulaChip = { chip ->
                                    val endRow = activeCell.row.coerceAtLeast(1)
                                    val fnName = when (chip) {
                                        "=AVG" -> "AVERAGE"
                                        else -> chip.removePrefix("=")
                                    }
                                    val expr = "=$fnName(${colLetter}1:${colLetter}$endRow)"
                                    mutateSheet { SpreadsheetOperations.applyCellInput(it, activeCell.row, activeCell.col, expr, wb.date1904) }
                                    workbook?.let { syncFormulaBarToCell(it, activeCell.row, activeCell.col) }
                                },
                                onAction = ::handleRibbonAction
                            )

                            DropdownMenu(expanded = showClearPopup, onDismissRequest = { showClearPopup = false }) {
                                DropdownMenuItem(
                                    text = { Text("Clear Contents") },
                                    onClick = {
                                        showClearPopup = false
                                        mutateSheet { SpreadsheetOperations.clearRange(it, selectionRanges, clearContents = true, clearFormats = false) }
                                        workbook?.let { syncFormulaBarToCell(it, activeCell.row, activeCell.col) }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear Formats") },
                                    onClick = {
                                        showClearPopup = false
                                        mutateSheet { SpreadsheetOperations.clearRange(it, selectionRanges, clearContents = false, clearFormats = true) }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear All (Contents & Formats)") },
                                    onClick = {
                                        showClearPopup = false
                                        mutateSheet { SpreadsheetOperations.clearRange(it, selectionRanges, clearContents = true, clearFormats = true) }
                                        workbook?.let { syncFormulaBarToCell(it, activeCell.row, activeCell.col) }
                                    }
                                )
                            }
                        }

                        // 2) Active Find & Replace Bar when FIND tab is open
                        AnimatedVisibility(visible = activeRibbonTab == SpreadsheetRibbonTab.FIND && ribbonExpanded) {
                            SpreadsheetFindBar(
                                query = findQuery,
                                replaceWith = replaceQuery,
                                matchCase = matchCase,
                                wholeCell = wholeCell,
                                searchFormulas = searchFormulas,
                                allSheets = searchAllSheets,
                                matchCount = searchMatches.size,
                                currentMatchIndex = currentMatchIdx.coerceIn(0, (searchMatches.size - 1).coerceAtLeast(0)),
                                onQueryChange = { findQuery = it; currentMatchIdx = 0 },
                                onReplaceWithChange = { replaceQuery = it },
                                onToggleMatchCase = { matchCase = !matchCase },
                                onToggleWholeCell = { wholeCell = !wholeCell },
                                onToggleSearchFormulas = { searchFormulas = !searchFormulas },
                                onToggleAllSheets = { searchAllSheets = !searchAllSheets },
                                onPrevMatch = { jumpToMatch(currentMatchIdx - 1) },
                                onNextMatch = { jumpToMatch(currentMatchIdx + 1) },
                                onReplaceOne = { handleRibbonAction("REPLACE_ONE") },
                                onReplaceAll = { handleRibbonAction("REPLACE_ALL") },
                                onClose = { ribbonExpanded = false }
                            )
                        }

                        // 3) fx Formula Bar + Formula Keyboard
                        SpreadsheetFormulaBar(
                            cellRef = cellRef,
                            value = formulaInput,
                            hasCycleError = cycleErr,
                            tapCellToInsertRef = tapRefMode,
                            isDarkTheme = isDark,
                            onValueChange = { nextVal ->
                                formulaInput = nextVal
                                // Keep grid live-synced with typed text on non-formula quick edit or formula draft
                                formulaBarFocusedCell = activeCell
                            },
                            onCommit = { moveDown -> commitFormulaBar(moveDown) },
                            onCancel = { syncFormulaBarToCell(wb, activeCell.row, activeCell.col) },
                            onToggleTapRef = { tapRefMode = !tapRefMode },
                            onInsertFormulaToken = { tok ->
                                val txt = formulaInput.text.ifEmpty { "=" }
                                val pos = formulaInput.selection.end.coerceIn(0, txt.length)
                                val inserted = if (tok == "=" && txt.startsWith("=")) "" else tok
                                val newTxt = txt.substring(0, pos) + inserted + txt.substring(pos)
                                formulaInput = TextFieldValue(newTxt, TextRange(pos + inserted.length))
                            },
                            onToggleAbsoluteRef = {
                                val toggled = SpreadsheetFormulaEngine.toggleAbsoluteRefAtCursor(
                                    formulaInput.text,
                                    formulaInput.selection.start
                                )
                                formulaInput = TextFieldValue(toggled, TextRange(toggled.length))
                            },
                            onOpenFormulaLibrary = {
                                formulaLibraryCat = null
                                activeModal = SheetModalDialog.FORMULA_LIBRARY
                            }
                        )

                        // Active filter pill bar if filter is active
                        if (filterCol >= 0 && filterQuery.isNotBlank()) {
                            Surface(color = BurntOrange.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Filter Col ${mainVm.spreadsheetService.colIndexToLetter(filterCol)} contains \"$filterQuery\"",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BurntOrange,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { filterCol = -1; filterQuery = "" }) {
                                        Text("Clear Filter")
                                    }
                                }
                            }
                        }

                        // 4) High-Speed 60fps Virtualized Canvas Grid with Corner Handles
                        SpreadsheetGridCanvas(
                            workbook = wb,
                            sheetIndex = wb.activeSheetIndex,
                            viewMode = viewMode,
                            zoomScale = zoomScale,
                            darkGrid = darkGrid,
                            activeCell = activeCell,
                            selectionRanges = selectionRanges,
                            formulaHighlights = formulaHighlights,
                            searchMatches = searchMatches,
                            currentMatchIndex = currentMatchIdx,
                            filteredRowIndices = filteredRowIndices,
                            showFloatingMiniMenu = showFloatingMiniMenu,
                            canPaste = clipboardData != null,
                            isDarkTheme = isDark,
                            accentColor = BurntOrange,
                            onZoomChange = { zoomScale = it },
                            onCellTap = { r, c -> selectCellOrInsertRef(r, c) },
                            onCellDoubleTap = { r, c ->
                                val hyperlink = activeSheet.hyperlinks[SheetCellKey.of(r, c)]
                                val comment = activeSheet.comments[SheetCellKey.of(r, c)]
                                if (!hyperlink.isNullOrBlank() && (hyperlink.startsWith("http://") || hyperlink.startsWith("https://"))) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(hyperlink)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                } else {
                                    selectCellOrInsertRef(r, c)
                                    if (!comment.isNullOrBlank()) {
                                        mainVm.showToast("Note: $comment")
                                    }
                                    // Expand formula bar focus cue by appending cursor cleanly
                                    syncFormulaBarToCell(wb, r, c)
                                }
                            },
                            onSelectionChange = { newRange, finished ->
                                val norm = newRange.normalized()
                                activeCell = CellCoord(norm.minRow, norm.minCol)
                                selectionRanges = listOf(norm)
                                syncFormulaBarToCell(wb, norm.minRow, norm.minCol)
                                if (finished && norm.cellCount > 0L) {
                                    showFloatingMiniMenu = true
                                }
                            },
                            onDismissMiniMenu = { showFloatingMiniMenu = false },
                            onHeaderTap = { isColumn, idx ->
                                showFloatingMiniMenu = true
                                if (isColumn) {
                                    val maxR = (activeSheet.rows.size - 1).coerceAtLeast(0)
                                    activeCell = CellCoord(0, idx)
                                    selectionRanges = listOf(CellRange(0, idx, maxR, idx))
                                } else {
                                    val maxC = ((activeSheet.rows.maxOfOrNull { it.size } ?: 1) - 1).coerceAtLeast(0)
                                    activeCell = CellCoord(idx, 0)
                                    selectionRanges = listOf(CellRange(idx, 0, idx, maxC))
                                }
                                syncFormulaBarToCell(wb, activeCell.row, activeCell.col)
                            },
                            onResizeColumn = { colIdx, newPt ->
                                mutateSheet { s ->
                                    s.copy(colWidthsPt = s.colWidthsPt + (colIdx to newPt))
                                }
                            },
                            onResizeRow = { rowIdx, newPt ->
                                mutateSheet { s ->
                                    s.copy(rowHeightsPt = s.rowHeightsPt + (rowIdx to newPt))
                                }
                            },
                            onMiniMenuAction = { action ->
                                showFloatingMiniMenu = false
                                when (action) {
                                    "CUT" -> performCopy(isCut = true)
                                    "COPY" -> performCopy(isCut = false)
                                    "PASTE" -> performPaste(valuesOnly = false)
                                    "CLEAR" -> {
                                        mutateSheet { SpreadsheetOperations.clearRange(it, selectionRanges, clearContents = true, clearFormats = false) }
                                        workbook?.let { syncFormulaBarToCell(it, activeCell.row, activeCell.col) }
                                    }
                                    "MERGE" -> handleRibbonAction("TOGGLE_MERGE")
                                    "FILL_DOWN" -> handleRibbonAction("FILL_DOWN")
                                    "FORMAT" -> {
                                        activeRibbonTab = SpreadsheetRibbonTab.FORMAT
                                        ribbonExpanded = true
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )

                        // 5) Bottom Sheet Tabs Bar (+, SHEET X OF Y, View Sheet preserved, long-press context menu)
                        SpreadsheetBottomSheetBar(
                            workbook = wb,
                            activeSheetIndex = wb.activeSheetIndex,
                            onSelectSheet = { idx ->
                                commitFormulaBar(moveDown = false)
                                workbook = wb.copy(activeSheetIndex = idx)
                                activeCell = CellCoord(0, 0)
                                selectionRanges = listOf(CellRange(0, 0, 0, 0))
                                syncFormulaBarToCell(wb.copy(activeSheetIndex = idx), 0, 0)
                                filterCol = -1
                                filterQuery = ""
                            },
                            onAddSheet = { handleRibbonAction("NEW_SHEET") },
                            onViewSheetTextSummary = { activeModal = SheetModalDialog.VIEW_SHEET_SUMMARY },
                            onSheetAction = { sIdx, act ->
                                pendingSheetActionIdx = sIdx
                                when (act) {
                                    "RENAME" -> activeModal = SheetModalDialog.RENAME_SHEET
                                    "DUPLICATE" -> {
                                        val src = wb.sheets[sIdx]
                                        mutateWorkbook { w ->
                                            val list = w.sheets.toMutableList().apply { add(sIdx + 1, src.copy(name = "${src.name} (Copy)")) }
                                            w.copy(sheets = list, activeSheetIndex = sIdx + 1)
                                        }
                                    }
                                    "TAB_COLOR" -> activeModal = SheetModalDialog.TAB_COLOR
                                    "MOVE_LEFT" -> if (sIdx > 0) {
                                        mutateWorkbook { w ->
                                            val list = w.sheets.toMutableList()
                                            val item = list.removeAt(sIdx)
                                            list.add(sIdx - 1, item)
                                            w.copy(sheets = list, activeSheetIndex = sIdx - 1)
                                        }
                                    }
                                    "MOVE_RIGHT" -> if (sIdx < wb.sheets.lastIndex) {
                                        mutateWorkbook { w ->
                                            val list = w.sheets.toMutableList()
                                            val item = list.removeAt(sIdx)
                                            list.add(sIdx + 1, item)
                                            w.copy(sheets = list, activeSheetIndex = sIdx + 1)
                                        }
                                    }
                                    "HIDE" -> if (wb.sheets.count { !it.isHidden } > 1) {
                                        mutateWorkbook { w ->
                                            val updated = w.sheets.mapIndexed { i, sh -> if (i == sIdx) sh.copy(isHidden = true) else sh }
                                            val nextVisible = updated.indexOfFirst { !it.isHidden }.coerceAtLeast(0)
                                            w.copy(sheets = updated, activeSheetIndex = nextVisible)
                                        }
                                    }
                                    "DELETE" -> if (wb.sheets.count { !it.isHidden } > 1) {
                                        mutateWorkbook { w ->
                                            val list = w.sheets.filterIndexed { i, _ -> i != sIdx }
                                            val nextIdx = w.activeSheetIndex.coerceIn(0, list.lastIndex)
                                            w.copy(sheets = list, activeSheetIndex = nextIdx)
                                        }
                                    }
                                    "UNHIDE_ALL" -> mutateWorkbook { w ->
                                        w.copy(sheets = w.sheets.map { it.copy(isHidden = false) })
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // --- Dialogs & Bottom Sheets ---

    pendingDraftToRestore?.let { draftWb ->
        AlertDialog(
            onDismissRequest = { pendingDraftToRestore = null },
            title = { Text("Restore Unsaved Draft?") },
            text = { Text("An autosaved local draft for ${session?.fileName ?: "this workbook"} was found. Would you like to restore your previous edits?") },
            confirmButton = {
                Button(onClick = {
                    workbook = draftWb
                    isDirty = true
                    val r = draftWb.sheets.getOrNull(draftWb.activeSheetIndex)?.rows?.getOrNull(0)?.getOrNull(0).orEmpty()
                    formulaInput = TextFieldValue(r, TextRange(r.length))
                    pendingDraftToRestore = null
                }) { Text("Restore Draft") }
            },
            dismissButton = {
                TextButton(onClick = {
                    scope.launch(Dispatchers.IO) { SpreadsheetDraftStore.clearDraft(context, docKey) }
                    pendingDraftToRestore = null
                }) { Text("Discard Draft") }
            }
        )
    }

    when (activeModal) {
        SheetModalDialog.NONE -> Unit

        SheetModalDialog.LARGE_FILE_CONFIRM -> {
            AlertDialog(
                onDismissRequest = { activeModal = SheetModalDialog.NONE; onNavigateBack() },
                title = { Text("Large Spreadsheet (>50 MB)") },
                text = { Text("${session?.fileName ?: "This file"} is ${FileHelperService.formatBytes(session?.sizeBytes ?: 0L)}. Opening very large workbooks on-device may take extra time and memory.") },
                confirmButton = {
                    Button(onClick = {
                        activeModal = SheetModalDialog.NONE
                        allowLargeFileLoad = true
                    }) { Text("Open Anyway") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        activeModal = SheetModalDialog.NONE
                        onNavigateBack()
                    }) { Text("Cancel") }
                }
            )
        }

        SheetModalDialog.SAVE_CHOICE -> {
            AlertDialog(
                onDismissRequest = { activeModal = SheetModalDialog.NONE },
                title = { Text("Save Spreadsheet") },
                text = { Text("Choose whether to overwrite the original file or save a new copy using Paperly naming.") },
                confirmButton = {
                    Button(onClick = {
                        activeModal = SheetModalDialog.NONE
                        performReplaceOriginalSave()
                    }) { Text("Replace Original") }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = {
                            activeModal = SheetModalDialog.NONE
                            performSaveCopyAs()
                        }) { Text("Save Copy As") }
                        TextButton(onClick = { activeModal = SheetModalDialog.NONE }) { Text("Cancel") }
                    }
                }
            )
        }

        SheetModalDialog.UNSAVED_EXIT -> {
            UnsavedChangesDialog(
                onDiscard = {
                    activeModal = SheetModalDialog.NONE
                    scope.launch(Dispatchers.IO) { SpreadsheetDraftStore.clearDraft(context, docKey) }
                    onNavigateBack()
                },
                onKeepEditing = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.RENAME_DOC -> {
            RenameDocumentDialog(
                currentFullName = session?.fileName ?: "Spreadsheet",
                onConfirm = { newName ->
                    activeModal = SheetModalDialog.NONE
                    mainVm.renameActiveSession(newName)
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.SHARE_CHOICE -> {
            val origName = session?.fileName ?: if (session?.docType == DocType.CSV) "sheet.csv" else "sheet.xlsx"
            ShareUnsavedChoiceSheet(
                fileName = origName,
                onDismiss = { activeModal = SheetModalDialog.NONE },
                onShareOriginal = {
                    val orig = session?.originalFile ?: session?.workingFile
                    if (orig != null) mainVm.shareFile(orig, origName.substringAfterLast('.', "xlsx"), exactFileName = origName)
                },
                onShareEdited = shareEditedWorkbook
            )
        }

        SheetModalDialog.EXPORT_SHEET -> if (wb != null && activeSheet != null) {
            ExportBottomSheet(
                fileName = session?.fileName ?: "sheet.xlsx",
                onDismiss = { activeModal = SheetModalDialog.NONE },
                onSaveCopyAs = performSaveCopyAs,
                onShare = shareWorkbook,
                extraActions = listOf(
                    "Export as PDF" to exportWorkbookAsPdf,
                    "Export as CSV (${wb.delimiter.label})" to {
                        val out = mainVm.fileHelper.createTempFile("sheet", "csv")
                        out.writeText(mainVm.spreadsheetService.exportToCsv(activeSheet, wb.delimiter))
                        mainVm.requestSaveAs(out, mainVm.reservePaperlyName("csv").fullFileName, "text/csv")
                    },
                    "Export as JSON" to {
                        val out = mainVm.fileHelper.createTempFile("sheet", "json")
                        out.writeText(mainVm.spreadsheetService.exportToJson(activeSheet))
                        mainVm.requestSaveAs(out, mainVm.reservePaperlyName("json").fullFileName, "application/json")
                    }
                ),
                onOpenPaperlyHome = onOpenPaperlyHome
            )
        }

        SheetModalDialog.FORMULA_LIBRARY -> {
            FormulaLibraryBottomSheet(
                initialCategory = formulaLibraryCat,
                recentFunctions = recentFunctions,
                onSelectFunction = { entry ->
                    recentFunctions.remove(entry.name)
                    recentFunctions.add(0, entry.name)
                    if (recentFunctions.size > 8) recentFunctions.removeAt(recentFunctions.lastIndex)

                    val curTxt = formulaInput.text
                    val insertion = if (curTxt.startsWith("=")) "${entry.name}(" else "=${entry.name}("
                    val newTxt = if (curTxt.startsWith("=")) {
                        val pos = formulaInput.selection.end.coerceIn(0, curTxt.length)
                        curTxt.substring(0, pos) + "${entry.name}(" + curTxt.substring(pos)
                    } else insertion
                    formulaInput = TextFieldValue(newTxt, TextRange(newTxt.length))
                    tapRefMode = true
                    activeModal = SheetModalDialog.NONE
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.TEXT_COLOR -> {
            val curCol = activeSheet?.cellStyles?.get(SheetCellKey.of(activeCell.row, activeCell.col))?.textColorArgb
            ColorPaletteDialog(
                title = "Text Color",
                currentArgb = curCol,
                onSelect = { argb ->
                    mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(textColorArgb = argb) } }
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.FILL_COLOR -> {
            val curFill = activeSheet?.cellStyles?.get(SheetCellKey.of(activeCell.row, activeCell.col))?.fillColorArgb
            ColorPaletteDialog(
                title = "Cell Fill Color",
                currentArgb = curFill,
                onSelect = { argb ->
                    mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(fillColorArgb = argb) } }
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.CELL_SIZE -> if (activeSheet != null) {
            val curW = activeSheet.colWidthsPt[activeCell.col] ?: activeSheet.defaultColWidthPt
            val curH = activeSheet.rowHeightsPt[activeCell.row] ?: activeSheet.defaultRowHeightPt
            CellSizeCmDialog(
                colWidthPt = curW,
                rowHeightPt = curH,
                colLetterLabel = mainVm.spreadsheetService.colIndexToLetter(activeCell.col),
                rowNumberLabel = activeCell.row + 1,
                onApply = { newW, newH ->
                    val r = activePrimaryRange().normalized()
                    mutateSheet { sheet ->
                        val nextW = sheet.colWidthsPt.toMutableMap()
                        for (c in r.minCol..r.maxCol) nextW[c] = newW
                        val nextH = sheet.rowHeightsPt.toMutableMap()
                        for (row in r.minRow..r.maxRow) nextH[row] = newH
                        sheet.copy(colWidthsPt = nextW, rowHeightsPt = nextH)
                    }
                },
                onAutoFit = {
                    val r = activePrimaryRange().normalized()
                    mutateSheet { sheet ->
                        val nextW = sheet.colWidthsPt.toMutableMap()
                        for (c in r.minCol..r.maxCol) {
                            val maxLen = sheet.rows.maxOfOrNull { row ->
                                if (c < row.size) SpreadsheetFormulaEngine.evaluateDisplay(sheet, sheet.rows.indexOf(row), c).length else 0
                            } ?: 8
                            nextW[c] = (maxLen * 6.5f + 16f).coerceIn(48f, 320f)
                        }
                        sheet.copy(colWidthsPt = nextW)
                    }
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.BORDERS, SheetModalDialog.NUMBER_FORMAT -> {
            val curFmt = activeSheet?.cellStyles?.get(SheetCellKey.of(activeCell.row, activeCell.col))?.numberFormat
            BorderAndNumberFormatDialog(
                modeIsBorder = activeModal == SheetModalDialog.BORDERS,
                currentFormat = curFmt,
                onApplyBorders = { mode, style, color ->
                    mutateSheet { SpreadsheetOperations.applyBordersToRange(it, activePrimaryRange(), mode, style, color) }
                },
                onApplyNumberFormat = { fmt ->
                    mutateSheet { SpreadsheetOperations.applyStyleToRanges(it, selectionRanges) { st -> st.copy(numberFormat = fmt) } }
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.CONDITIONAL_RULE -> {
            ConditionalHighlightDialog(
                selection = activePrimaryRange(),
                onAddRule = { rule ->
                    mutateSheet { s -> s.copy(conditionalRules = s.conditionalRules + rule) }
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.FREEZE_PANES -> if (activeSheet != null) {
            FreezePanesDialog(
                activeRow = activeCell.row,
                activeCol = activeCell.col,
                currentFrozenRows = activeSheet.frozenRows,
                currentFrozenCols = activeSheet.frozenCols,
                onSetFreeze = { fr, fc ->
                    mutateWorkbook { w ->
                        w.copy(
                            freezeHeaderRow = fr > 0,
                            sheets = w.sheets.mapIndexed { idx, sh ->
                                if (idx == w.activeSheetIndex) sh.copy(frozenRows = fr, frozenCols = fc) else sh
                            }
                        )
                    }
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.SPECIAL_SYMBOLS -> {
            SpecialSymbolsDialog(
                onInsertSymbol = { sym ->
                    val curTxt = formulaInput.text
                    val pos = formulaInput.selection.end.coerceIn(0, curTxt.length)
                    val newTxt = curTxt.substring(0, pos) + sym + curTxt.substring(pos)
                    formulaInput = TextFieldValue(newTxt, TextRange(pos + sym.length))
                    mutateSheet { SpreadsheetOperations.applyCellInput(it, activeCell.row, activeCell.col, newTxt, wb?.date1904 ?: false) }
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.INSERT_LINK -> {
            val cur = activeSheet?.hyperlinks?.get(SheetCellKey.of(activeCell.row, activeCell.col)).orEmpty()
            TextPromptDialog(
                title = "Insert Hyperlink",
                label = "URL (https://...)",
                initialValue = cur.ifBlank { "https://" },
                onConfirm = { url ->
                    val trimmed = url.trim()
                    mutateSheet { s ->
                        val links = s.hyperlinks.toMutableMap()
                        val key = SheetCellKey.of(activeCell.row, activeCell.col)
                        if (trimmed.isBlank()) links.remove(key) else links[key] = trimmed
                        s.copy(hyperlinks = links)
                    }
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.INSERT_COMMENT -> {
            val cur = activeSheet?.comments?.get(SheetCellKey.of(activeCell.row, activeCell.col)).orEmpty()
            TextPromptDialog(
                title = "Cell Comment / Note",
                label = "Note text",
                initialValue = cur,
                onConfirm = { note ->
                    val trimmed = note.trim()
                    mutateSheet { s ->
                        val cmts = s.comments.toMutableMap()
                        val key = SheetCellKey.of(activeCell.row, activeCell.col)
                        if (trimmed.isBlank()) cmts.remove(key) else cmts[key] = trimmed
                        s.copy(comments = cmts)
                    }
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.FILTER_COL -> if (activeSheet != null) {
            FilterColumnDialog(
                sheet = activeSheet,
                initialCol = activeCell.col,
                onApplyFilter = { colIdx, q -> filterCol = colIdx; filterQuery = q },
                onClearFilter = { filterCol = -1; filterQuery = "" },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.RENAME_SHEET -> if (wb != null) {
            val targetName = wb.sheets.getOrNull(pendingSheetActionIdx)?.name ?: "Sheet"
            TextPromptDialog(
                title = "Rename Sheet",
                label = "Sheet name",
                initialValue = targetName,
                onConfirm = { newName ->
                    val clean = newName.trim().ifBlank { return@TextPromptDialog }
                    mutateWorkbook { w ->
                        w.copy(sheets = w.sheets.mapIndexed { idx, s -> if (idx == pendingSheetActionIdx) s.copy(name = clean) else s })
                    }
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.TAB_COLOR -> if (wb != null) {
            val curArgb = wb.sheets.getOrNull(pendingSheetActionIdx)?.tabColorArgb
            ColorPaletteDialog(
                title = "Sheet Tab Color",
                currentArgb = curArgb,
                onSelect = { argb ->
                    mutateWorkbook { w ->
                        w.copy(sheets = w.sheets.mapIndexed { idx, s -> if (idx == pendingSheetActionIdx) s.copy(tabColorArgb = argb) else s })
                    }
                },
                onDismiss = { activeModal = SheetModalDialog.NONE }
            )
        }

        SheetModalDialog.VIEW_SHEET_SUMMARY -> if (wb != null && activeSheet != null) {
            ModalBottomSheet(onDismissRequest = { activeModal = SheetModalDialog.NONE }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .heightIn(max = 520.dp)
                ) {
                    Text(
                        text = "${activeSheet.name} — Sheet Summary",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap any row to jump directly to it on the grid",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                        itemsIndexed(activeSheet.rows.take(500)) { rIdx, row ->
                            val line = row.indices.joinToString("  |  ") { cIdx ->
                                mainVm.spreadsheetService.evaluateCellDisplay(wb, wb.activeSheetIndex, rIdx, cIdx)
                            }.trim()
                            if (line.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            activeCell = CellCoord(rIdx, 0)
                                            selectionRanges = listOf(CellRange(rIdx, 0, rIdx, 0))
                                            syncFormulaBarToCell(wb, rIdx, 0)
                                            activeModal = SheetModalDialog.NONE
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${rIdx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BurntOrange,
                                        modifier = Modifier.width(36.dp)
                                    )
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }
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
                    mainVm.showToast("No external display attached; use Wi-Fi / Hotspot URL in any browser.", MessageType.INFO)
                }
            },
            onStopCasting = { TvCastManager.stopCasting() },
            onCopiedUrl = { url -> mainVm.showToast("Copied $url") },
            onDismiss = { showCastSheet = false }
        )
    }
}
