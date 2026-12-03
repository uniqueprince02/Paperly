package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CsvDelimiter
import com.example.model.DocType
import com.example.model.SpreadsheetWorkbook
import com.example.service.FileHelperService
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.GlassFloatingPill
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LoadingStateView
import com.example.ui.components.RenameDocumentDialog
import com.example.ui.components.ShareUnsavedChoiceSheet
import com.example.ui.components.UnsavedChangesDialog
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.viewmodel.MainViewModel
import kotlin.math.roundToInt

@Composable
fun SpreadsheetWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()

    val startedAsBlankSheet = remember(session?.id) {
        val name = session?.fileName.orEmpty()
        name.startsWith("New_Sheet", ignoreCase = true) ||
            name.startsWith("Untitled_Sheet", ignoreCase = true)
    }

    var workbook by remember { mutableStateOf<SpreadsheetWorkbook?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isDirty by remember { mutableStateOf(false) }
    var isEditMode by remember(session?.id) { mutableStateOf(startedAsBlankSheet) }
    var showViewerFilter by remember { mutableStateOf(false) }

    var selectedRow by remember { mutableIntStateOf(0) }
    var selectedCol by remember { mutableIntStateOf(0) }
    var filterQuery by remember { mutableStateOf("") }
    var sortAsc by remember { mutableStateOf(true) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showShareChoiceSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    val currentZoom by rememberUpdatedState(zoomScale)
    val isZoomed = zoomScale > 1.05f

    LaunchedEffect(session?.id) {
        val s = session ?: return@LaunchedEffect
        isLoading = true
        loadError = null
        zoomScale = 1f
        isDirty = s.isDirty
        runCatching {
            if (s.docType == DocType.CSV) {
                mainVm.spreadsheetService.readCsv(s.workingFile)
            } else {
                mainVm.spreadsheetService.readXlsx(s.workingFile)
            }
        }.onSuccess {
            workbook = it
            isLoading = false
        }.onFailure {
            loadError = it.message ?: "Unable to parse spreadsheet."
            isLoading = false
        }
    }

    val handleBack = {
        when {
            isZoomed -> zoomScale = 1f
            isEditMode && !startedAsBlankSheet && !isDirty -> isEditMode = false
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
            currentFullName = session?.fileName ?: "Spreadsheet",
            onConfirm = { newName ->
                showRenameDialog = false
                mainVm.renameActiveSession(newName)
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    val wb = workbook
    val activeSheet = wb?.sheets?.getOrNull(wb.activeSheetIndex)

    val exportWorkbookAsPdf: () -> Unit = {
        if (wb != null) {
            mainVm.runTask("Exporting PDF", "Rendering ${wb.sheets.size} sheet(s)...") {
                val out = mainVm.fileHelper.createTempFile("sheet", "pdf")
                mainVm.spreadsheetService.exportToPdf(wb, out)
                mainVm.requestSaveAs(
                    out,
                    mainVm.reservePaperlyName("pdf").fullFileName,
                    "application/pdf"
                )
            }
        }
    }

    val shareOriginalWorkbook: () -> Unit = {
        val origName = session?.fileName ?: if (session?.docType == DocType.CSV) "sheet.csv" else "sheet.xlsx"
        val orig = session?.originalFile ?: session?.workingFile
        if (orig != null) {
            mainVm.shareFile(orig, origName.substringAfterLast('.', "xlsx"), exactFileName = origName)
        }
    }

    val shareEditedWorkbook: () -> Unit = {
        if (wb != null) {
            val isCsv = session?.docType == DocType.CSV
            val origName = session?.fileName ?: if (isCsv) "sheet.csv" else "sheet.xlsx"
            mainVm.runTask("Preparing Share", if (isCsv) "Writing CSV..." else "Writing XLSX...") {
                if (isCsv && activeSheet != null) {
                    val out = mainVm.fileHelper.createTempFile("share", "csv")
                    out.writeText(mainVm.spreadsheetService.exportToCsv(activeSheet, wb.delimiter))
                    mainVm.shareFile(out, "csv", exactFileName = origName)
                } else {
                    val out = mainVm.fileHelper.createTempFile("share", "xlsx")
                    mainVm.spreadsheetService.writeXlsx(wb, out)
                    mainVm.shareFile(out, "xlsx", exactFileName = origName)
                }
            }
        }
    }

    val shareWorkbook: () -> Unit = {
        val origName = session?.fileName ?: if (session?.docType == DocType.CSV) "sheet.csv" else "sheet.xlsx"
        val working = session?.workingFile
        when {
            !isDirty && working != null -> {
                mainVm.shareFile(working, origName.substringAfterLast('.', "xlsx"), exactFileName = origName)
            }
            isDirty && session?.sourceUri != null -> showShareChoiceSheet = true
            else -> shareEditedWorkbook()
        }
    }

    if (showShareChoiceSheet) {
        val origName = session?.fileName ?: if (session?.docType == DocType.CSV) "sheet.csv" else "sheet.xlsx"
        ShareUnsavedChoiceSheet(
            fileName = origName,
            onDismiss = { showShareChoiceSheet = false },
            onShareOriginal = shareOriginalWorkbook,
            onShareEdited = shareEditedWorkbook
        )
    }

    if (showExportSheet && wb != null && activeSheet != null) {
        val baseName = session?.fileName ?: "sheet.xlsx"
        ExportBottomSheet(
            fileName = baseName,
            onDismiss = { showExportSheet = false },
            onSaveCopyAs = {
                mainVm.runTask("Exporting XLSX", "Writing workbook...") {
                    val out = mainVm.fileHelper.createTempFile("sheet", "xlsx")
                    mainVm.spreadsheetService.writeXlsx(wb, out)
                    mainVm.requestSaveAs(
                        out,
                        mainVm.reservePaperlyName("xlsx").fullFileName,
                        FileHelperService.mimeForExtension("xlsx")
                    )
                }
            },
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
                    visible = !isZoomed,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    if (isEditMode) {
                        WorkspaceTopBar(
                            fileName = session?.fileName ?: "Spreadsheet",
                            sizeBytes = session?.sizeBytes ?: 0L,
                            isDirty = isDirty,
                            onBack = handleBack,
                            onRenameClick = { showRenameDialog = true },
                            onExportClick = { showExportSheet = true }
                        )
                    } else {
                        SpreadsheetViewerTopBar(
                            fileName = session?.fileName ?: "Spreadsheet",
                            sizeBytes = session?.sizeBytes ?: 0L,
                            sheetCount = wb?.sheets?.size ?: 1,
                            isDirty = isDirty,
                            isDark = isDark,
                            reduceTransparency = a11y.reduceTransparency,
                            onBack = handleBack,
                            onRenameClick = { showRenameDialog = true },
                            onPdfExport = exportWorkbookAsPdf,
                            onMoreExport = { showExportSheet = true }
                        )
                    }
                }
            },
            bottomBar = {
                AnimatedVisibility(
                    visible = !isEditMode && !isLoading && loadError == null && !isZoomed && wb != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    SpreadsheetViewerBottomBar(
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        searchOpen = showViewerFilter,
                        onEdit = { isEditMode = true },
                        onToggleSearch = {
                            showViewerFilter = !showViewerFilter
                            if (!showViewerFilter) filterQuery = ""
                        },
                        onPdfExport = exportWorkbookAsPdf,
                        onShare = shareWorkbook
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (isEditMode || isZoomed) Modifier.navigationBarsPadding() else Modifier)
                ) {
                    when {
                        isLoading -> LoadingStateView("Loading spreadsheet...")
                        loadError != null -> ErrorStateView(loadError!!, onBack = onNavigateBack)
                        wb != null && activeSheet != null -> {
                            fun updateActiveRows(newRows: List<List<String>>) {
                                isDirty = true
                                val updatedSheets = wb.sheets.mapIndexed { idx, s ->
                                    if (idx == wb.activeSheetIndex) s.copy(rows = newRows) else s
                                }
                                workbook = wb.copy(sheets = updatedSheets)
                            }

                            val cellRef = "${mainVm.spreadsheetService.colIndexToLetter(selectedCol)}${selectedRow + 1}"
                            val rawCellVal = activeSheet.rows.getOrNull(selectedRow)?.getOrNull(selectedCol).orEmpty()
                            val evaluatedCellVal = mainVm.spreadsheetService.evaluateCellDisplay(activeSheet, selectedRow, selectedCol)

                            AnimatedVisibility(
                                visible = !isZoomed,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column {
                                    // Sheet Tabs
                                    if (wb.sheets.size > 1) {
                                        ScrollableTabRow(
                                            selectedTabIndex = wb.activeSheetIndex,
                                            edgePadding = 8.dp,
                                            containerColor = glassBarContainerColor(isDark, a11y.reduceTransparency)
                                        ) {
                                            wb.sheets.forEachIndexed { idx, s ->
                                                Tab(
                                                    selected = idx == wb.activeSheetIndex,
                                                    onClick = {
                                                        workbook = wb.copy(activeSheetIndex = idx)
                                                        selectedRow = 0
                                                        selectedCol = 0
                                                    },
                                                    text = { Text(s.name) }
                                                )
                                            }
                                        }
                                    }

                                    if (!isEditMode) {
                                        // View Mode: optional filter + compact selected cell inspector
                                        AnimatedVisibility(visible = showViewerFilter) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(glassBarContainerColor(isDark, a11y.reduceTransparency))
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedTextField(
                                                    value = filterQuery,
                                                    onValueChange = { filterQuery = it },
                                                    placeholder = { Text("Filter rows in sheet...") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(onClick = {
                                                    filterQuery = ""
                                                    showViewerFilter = false
                                                }) {
                                                    Icon(Icons.Default.Close, contentDescription = "Close filter")
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(glassBarContainerColor(isDark, a11y.reduceTransparency))
                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                                                shape = MaterialTheme.shapes.small
                                            ) {
                                                Text(
                                                    text = cellRef,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                            Text(
                                                text = when {
                                                    rawCellVal.startsWith("=") -> "$evaluatedCellVal  ($rawCellVal)"
                                                    evaluatedCellVal.isNotBlank() -> evaluatedCellVal
                                                    else -> "Double-tap any cell to edit"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (evaluatedCellVal.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "${activeSheet.rows.size}×${activeSheet.rows.maxOfOrNull { it.size } ?: 0}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        HorizontalDivider(color = glassBarHairlineColor(isDark))
                                    } else {
                                        // Edit Mode: Action & Delimiter bar
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(glassBarContainerColor(isDark, a11y.reduceTransparency))
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            FilterChip(
                                                selected = false,
                                                onClick = { isEditMode = false },
                                                leadingIcon = {
                                                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                                },
                                                label = { Text("View Sheet") },
                                                modifier = Modifier.testTag("sheet_switch_to_view_button")
                                            )

                                            OutlinedButton(onClick = {
                                                val cols = (activeSheet.rows.maxOfOrNull { it.size } ?: 3).coerceAtLeast(1)
                                                updateActiveRows(activeSheet.rows + listOf(List(cols) { "" }))
                                            }) { Text("+ Row") }

                                            OutlinedButton(onClick = {
                                                updateActiveRows(activeSheet.rows.map { it + "" })
                                            }) { Text("+ Col") }

                                            OutlinedButton(
                                                enabled = activeSheet.rows.size > 1,
                                                onClick = {
                                                    if (selectedRow in activeSheet.rows.indices && activeSheet.rows.size > 1) {
                                                        updateActiveRows(activeSheet.rows.filterIndexed { i, _ -> i != selectedRow })
                                                        selectedRow = (selectedRow - 1).coerceAtLeast(0)
                                                    }
                                                }
                                            ) { Text("- Row") }

                                            OutlinedButton(
                                                enabled = (activeSheet.rows.firstOrNull()?.size ?: 0) > 1,
                                                onClick = {
                                                    val colCount = activeSheet.rows.firstOrNull()?.size ?: 0
                                                    if (colCount > 1 && selectedCol in 0 until colCount) {
                                                        updateActiveRows(activeSheet.rows.map { r -> r.filterIndexed { ci, _ -> ci != selectedCol } })
                                                        selectedCol = (selectedCol - 1).coerceAtLeast(0)
                                                    }
                                                }
                                            ) { Text("- Col") }

                                            OutlinedButton(onClick = {
                                                val header = if (wb.freezeHeaderRow && activeSheet.rows.isNotEmpty()) listOf(activeSheet.rows.first()) else emptyList()
                                                val body = if (wb.freezeHeaderRow && activeSheet.rows.isNotEmpty()) activeSheet.rows.drop(1) else activeSheet.rows
                                                val sorted = if (sortAsc) {
                                                    body.sortedBy { it.getOrNull(selectedCol).orEmpty() }
                                                } else {
                                                    body.sortedByDescending { it.getOrNull(selectedCol).orEmpty() }
                                                }
                                                sortAsc = !sortAsc
                                                updateActiveRows(header + sorted)
                                            }) {
                                                Icon(Icons.Default.SortByAlpha, contentDescription = null)
                                                Spacer(Modifier.width(4.dp))
                                                Text("Sort Col ${mainVm.spreadsheetService.colIndexToLetter(selectedCol)}")
                                            }

                                            FilterChip(
                                                selected = wb.freezeHeaderRow,
                                                onClick = { workbook = wb.copy(freezeHeaderRow = !wb.freezeHeaderRow) },
                                                label = { Text("Freeze Row 1") }
                                            )

                                            CsvDelimiter.entries.forEach { del ->
                                                FilterChip(
                                                    selected = wb.delimiter == del,
                                                    onClick = { workbook = wb.copy(delimiter = del) },
                                                    label = { Text(del.label) }
                                                )
                                            }
                                        }

                                        // Formula / Cell Editor Bar + Quick Formula Helpers + Filter
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(glassBarContainerColor(isDark, a11y.reduceTransparency))
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                                shape = MaterialTheme.shapes.small
                                            ) {
                                                Text(
                                                    cellRef,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                                )
                                            }
                                            OutlinedTextField(
                                                value = rawCellVal,
                                                onValueChange = { newVal ->
                                                    val maxCol = (activeSheet.rows.maxOfOrNull { it.size } ?: 1).coerceAtLeast(selectedCol + 1)
                                                    val updated = activeSheet.rows.mapIndexed { r, row ->
                                                        if (r == selectedRow) {
                                                            val padded = if (row.size < maxCol) row + List(maxCol - row.size) { "" } else row
                                                            padded.mapIndexed { c, cell -> if (c == selectedCol) newVal else cell }
                                                        } else row
                                                    }
                                                    updateActiveRows(updated)
                                                },
                                                placeholder = { Text("Value or =SUM(A1:A5)") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1.4f)
                                            )
                                            OutlinedTextField(
                                                value = filterQuery,
                                                onValueChange = { filterQuery = it },
                                                placeholder = { Text("Filter") },
                                                singleLine = true,
                                                modifier = Modifier.weight(0.9f)
                                            )
                                        }

                                        // Quick Formula Chips
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(glassBarContainerColor(isDark, a11y.reduceTransparency))
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val colLetter = mainVm.spreadsheetService.colIndexToLetter(selectedCol)
                                            val endRow = (selectedRow).coerceAtLeast(1)
                                            listOf(
                                                "SUM" to "=SUM(${colLetter}1:${colLetter}$endRow)",
                                                "AVG" to "=AVERAGE(${colLetter}1:${colLetter}$endRow)",
                                                "COUNT" to "=COUNT(${colLetter}1:${colLetter}$endRow)",
                                                "MIN" to "=MIN(${colLetter}1:${colLetter}$endRow)",
                                                "MAX" to "=MAX(${colLetter}1:${colLetter}$endRow)"
                                            ).forEach { (label, expr) ->
                                                FilterChip(
                                                    selected = false,
                                                    onClick = {
                                                        val updated = activeSheet.rows.mapIndexed { r, row ->
                                                            if (r == selectedRow) row.mapIndexed { c, cell -> if (c == selectedCol) expr else cell } else row
                                                        }
                                                        updateActiveRows(updated)
                                                    },
                                                    label = { Text("=$label") }
                                                )
                                            }
                                        }
                                        HorizontalDivider(color = glassBarHairlineColor(isDark))
                                    }
                                }
                            }

                            // Scrollable & Pinch-Zoomable 2D Grid
                            val horizScroll = rememberScrollState()
                            val cols = activeSheet.rows.maxOfOrNull { it.size } ?: 0
                            val visibleRows = activeSheet.rows.mapIndexed { idx, row -> idx to row }
                                .filter { (idx, row) ->
                                    (wb.freezeHeaderRow && idx == 0) ||
                                        filterQuery.isBlank() ||
                                        row.any { it.contains(filterQuery, ignoreCase = true) }
                                }
                            val indexColWidth = (44f * zoomScale).dp
                            val dataColWidth = (124f * zoomScale).dp
                            val cellTextSp = (12f * zoomScale).sp

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                            do {
                                                val event = awaitPointerEvent()
                                                if (event.changes.count { it.pressed } >= 2) {
                                                    val z = event.calculateZoom()
                                                    val next = (currentZoom * z).coerceIn(1f, 2.5f)
                                                    zoomScale = if (next < 1.03f) 1f else next
                                                    event.changes.forEach { it.consume() }
                                                }
                                            } while (event.changes.any { it.pressed })
                                        }
                                    }
                                    .horizontalScroll(horizScroll)
                            ) {
                                // Column letters header
                                Row(modifier = Modifier.background(glassBarContainerColor(isDark, a11y.reduceTransparency))) {
                                    Box(
                                        modifier = Modifier
                                            .width(indexColWidth)
                                            .border(0.5.dp, MaterialTheme.colorScheme.outline)
                                            .padding(6.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text("#", style = MaterialTheme.typography.labelSmall.copy(fontSize = cellTextSp)) }
                                    for (c in 0 until cols) {
                                        Box(
                                            modifier = Modifier
                                                .width(dataColWidth)
                                                .border(0.5.dp, MaterialTheme.colorScheme.outline)
                                                .padding(6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                mainVm.spreadsheetService.colIndexToLetter(c),
                                                style = MaterialTheme.typography.labelMedium.copy(fontSize = cellTextSp),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                // Frozen header row if enabled
                                if (wb.freezeHeaderRow && activeSheet.rows.isNotEmpty()) {
                                    SpreadsheetGridRow(
                                        rowIndex = 0,
                                        row = activeSheet.rows.first(),
                                        selectedRow = selectedRow,
                                        selectedCol = selectedCol,
                                        isHeader = true,
                                        isDark = isDark,
                                        indexColWidth = indexColWidth,
                                        dataColWidth = dataColWidth,
                                        cellTextSp = cellTextSp,
                                        evaluate = { r, c -> mainVm.spreadsheetService.evaluateCellDisplay(activeSheet, r, c) },
                                        onSelect = { r, c -> selectedRow = r; selectedCol = c },
                                        onDoubleTap = { r, c ->
                                            selectedRow = r
                                            selectedCol = c
                                            isEditMode = true
                                        }
                                    )
                                }

                                LazyColumn(modifier = Modifier.weight(1f)) {
                                    val body = if (wb.freezeHeaderRow) visibleRows.filter { it.first != 0 } else visibleRows
                                    itemsIndexed(body, key = { _, pair -> pair.first }) { _, (rIdx, row) ->
                                        SpreadsheetGridRow(
                                            rowIndex = rIdx,
                                            row = row,
                                            selectedRow = selectedRow,
                                            selectedCol = selectedCol,
                                            isHeader = false,
                                            isDark = isDark,
                                            indexColWidth = indexColWidth,
                                            dataColWidth = dataColWidth,
                                            cellTextSp = cellTextSp,
                                            evaluate = { r, c -> mainVm.spreadsheetService.evaluateCellDisplay(activeSheet, r, c) },
                                            onSelect = { r, c -> selectedRow = r; selectedCol = c },
                                            onDoubleTap = { r, c ->
                                                selectedRow = r
                                                selectedCol = c
                                                isEditMode = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isZoomed) {
                    GlassFloatingPill(
                        text = "${(zoomScale * 100).roundToInt()}% • Reset",
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        onClick = { zoomScale = 1f },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpreadsheetViewerTopBar(
    fileName: String,
    sizeBytes: Long,
    sheetCount: Int,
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
                    .testTag("sheet_back_button")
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
                    text = buildString {
                        append(FileHelperService.formatBytes(sizeBytes))
                        if (sheetCount > 1) append(" • $sheetCount sheets")
                        if (isDirty) append(" • Edited")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            IconButton(
                onClick = onRenameClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sheet_rename_button")
            ) {
                Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename file")
            }
            IconButton(
                onClick = onPdfExport,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sheet_quick_pdf_button")
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = "Convert to PDF")
            }
            IconButton(
                onClick = onMoreExport,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sheet_more_export_button")
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = "Export options")
            }
        }
        HorizontalDivider(color = hairline)
    }
}

@Composable
private fun SpreadsheetViewerBottomBar(
    isDark: Boolean,
    reduceTransparency: Boolean,
    searchOpen: Boolean,
    onEdit: () -> Unit,
    onToggleSearch: () -> Unit,
    onPdfExport: () -> Unit,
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
                SheetBottomActionItem(
                    icon = Icons.Default.Edit,
                    label = "Edit",
                    selected = false,
                    onClick = onEdit,
                    modifier = Modifier.weight(1f).testTag("sheet_edit_action")
                )
                SheetBottomActionItem(
                    icon = Icons.Default.Search,
                    label = "Filter",
                    selected = searchOpen,
                    onClick = onToggleSearch,
                    modifier = Modifier.weight(1f).testTag("sheet_filter_action")
                )
                SheetBottomActionItem(
                    icon = Icons.Default.PictureAsPdf,
                    label = "To PDF",
                    selected = false,
                    onClick = onPdfExport,
                    modifier = Modifier.weight(1f).testTag("sheet_pdf_action")
                )
                SheetBottomActionItem(
                    icon = Icons.Default.Share,
                    label = "Share",
                    selected = false,
                    onClick = onShare,
                    modifier = Modifier.weight(1f).testTag("sheet_share_action")
                )
            }
        }
    }
}

@Composable
private fun SheetBottomActionItem(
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpreadsheetGridRow(
    rowIndex: Int,
    row: List<String>,
    selectedRow: Int,
    selectedCol: Int,
    isHeader: Boolean,
    isDark: Boolean,
    indexColWidth: Dp,
    dataColWidth: Dp,
    cellTextSp: TextUnit,
    evaluate: (Int, Int) -> String,
    onSelect: (Int, Int) -> Unit,
    onDoubleTap: (Int, Int) -> Unit
) {
    val rowBg = when {
        isHeader -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        isDark && rowIndex % 2 == 1 -> Color(0xFF282422).copy(alpha = 0.72f)
        isDark -> Color(0xFF1E1B19).copy(alpha = 0.70f)
        rowIndex % 2 == 1 -> Color(0xFFF6F5F3).copy(alpha = 0.78f)
        else -> Color.White.copy(alpha = 0.72f)
    }
    Row(modifier = Modifier.background(rowBg)) {
        Box(
            modifier = Modifier
                .width(indexColWidth)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("${rowIndex + 1}", style = MaterialTheme.typography.labelSmall.copy(fontSize = cellTextSp))
        }
        row.forEachIndexed { cIdx, _ ->
            val isSelected = rowIndex == selectedRow && cIdx == selectedCol
            val display = evaluate(rowIndex, cIdx)
            Box(
                modifier = Modifier
                    .width(dataColWidth)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        else Color.Transparent
                    )
                    .border(
                        width = if (isSelected) 1.5.dp else 0.5.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                    .combinedClickable(
                        onClick = { onSelect(rowIndex, cIdx) },
                        onDoubleClick = { onDoubleTap(rowIndex, cIdx) }
                    )
                    .padding(horizontal = 8.dp, vertical = 9.dp)
            ) {
                Text(
                    text = display,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = cellTextSp),
                    fontWeight = if (isHeader || rowIndex == 0) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
