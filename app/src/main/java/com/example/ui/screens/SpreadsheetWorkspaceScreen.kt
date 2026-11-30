package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CsvDelimiter
import com.example.model.DocType
import com.example.model.SpreadsheetWorkbook
import com.example.service.FileHelperService
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.LoadingStateView
import com.example.ui.components.UnsavedChangesDialog
import com.example.ui.components.WorkspaceTopBar
import com.example.viewmodel.MainViewModel

@Composable
fun SpreadsheetWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    var workbook by remember { mutableStateOf<SpreadsheetWorkbook?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isDirty by remember { mutableStateOf(false) }
    var selectedRow by remember { mutableIntStateOf(0) }
    var selectedCol by remember { mutableIntStateOf(0) }
    var filterQuery by remember { mutableStateOf("") }
    var sortAsc by remember { mutableStateOf(true) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }

    LaunchedEffect(session?.id) {
        val s = session ?: return@LaunchedEffect
        isLoading = true
        loadError = null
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

    val handleBack = { if (isDirty) showUnsavedDialog = true else onNavigateBack() }
    BackHandler(onBack = handleBack)

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            onDiscard = { showUnsavedDialog = false; onNavigateBack() },
            onKeepEditing = { showUnsavedDialog = false }
        )
    }

    val wb = workbook
    val activeSheet = wb?.sheets?.getOrNull(wb.activeSheetIndex)

    if (showExportSheet && wb != null && activeSheet != null) {
        val baseName = session?.fileName ?: "sheet.xlsx"
        ExportBottomSheet(
            fileName = baseName,
            onDismiss = { showExportSheet = false },
            onSaveCopyAs = {
                mainVm.runTask("Exporting XLSX", "Writing workbook...") {
                    val out = mainVm.fileHelper.createTempFile("sheet", "xlsx")
                    mainVm.spreadsheetService.writeXlsx(wb, out)
                    mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "edited", "xlsx"), FileHelperService.mimeForExtension("xlsx"))
                }
            },
            onShare = {
                mainVm.runTask("Preparing Share", "Writing XLSX...") {
                    val out = mainVm.fileHelper.createTempFile("share", "xlsx")
                    mainVm.spreadsheetService.writeXlsx(wb, out)
                    mainVm.shareFile(out, "xlsx")
                }
            },
            extraActions = listOf(
                "Export as CSV (${wb.delimiter.label})" to {
                    val out = mainVm.fileHelper.createTempFile("sheet", "csv")
                    out.writeText(mainVm.spreadsheetService.exportToCsv(activeSheet, wb.delimiter))
                    mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "export", "csv"), "text/csv")
                },
                "Export as JSON" to {
                    val out = mainVm.fileHelper.createTempFile("sheet", "json")
                    out.writeText(mainVm.spreadsheetService.exportToJson(activeSheet))
                    mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "export", "json"), "application/json")
                },
                "Export as PDF" to {
                    mainVm.runTask("Exporting PDF", "Rendering spreadsheet...") {
                        val out = mainVm.fileHelper.createTempFile("sheet", "pdf")
                        mainVm.spreadsheetService.exportToPdf(activeSheet, out)
                        mainVm.requestSaveAs(out, FileHelperService.suggestOutputName(baseName, "export", "pdf"), "application/pdf")
                    }
                }
            )
        )
    }

    Scaffold(
        topBar = {
            WorkspaceTopBar(
                fileName = session?.fileName ?: "Spreadsheet",
                sizeBytes = session?.sizeBytes ?: 0L,
                isDirty = isDirty,
                onBack = handleBack,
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

                    // Sheet Tabs
                    if (wb.sheets.size > 1) {
                        ScrollableTabRow(selectedTabIndex = wb.activeSheetIndex, edgePadding = 8.dp) {
                            wb.sheets.forEachIndexed { idx, s ->
                                Tab(
                                    selected = idx == wb.activeSheetIndex,
                                    onClick = { workbook = wb.copy(activeSheetIndex = idx); selectedRow = 0; selectedCol = 0 },
                                    text = { Text(s.name) }
                                )
                            }
                        }
                    }

                    // Action & Delimiter bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = {
                            val cols = activeSheet.rows.firstOrNull()?.size ?: 3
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

                    // Formula / Cell Editor Bar + Filter
                    val cellRef = "${mainVm.spreadsheetService.colIndexToLetter(selectedCol)}${selectedRow + 1}"
                    val rawCellVal = activeSheet.rows.getOrNull(selectedRow)?.getOrNull(selectedCol).orEmpty()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                cellRef,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        OutlinedTextField(
                            value = rawCellVal,
                            onValueChange = { newVal ->
                                val updated = activeSheet.rows.mapIndexed { r, row ->
                                    if (r == selectedRow) row.mapIndexed { c, cell -> if (c == selectedCol) newVal else cell } else row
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

                    // Scrollable 2D Grid
                    val horizScroll = rememberScrollState()
                    val cols = activeSheet.rows.maxOfOrNull { it.size } ?: 0
                    val visibleRows = activeSheet.rows.mapIndexed { idx, row -> idx to row }
                        .filter { (idx, row) ->
                            (wb.freezeHeaderRow && idx == 0) ||
                                filterQuery.isBlank() ||
                                row.any { it.contains(filterQuery, ignoreCase = true) }
                        }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .horizontalScroll(horizScroll)
                    ) {
                        // Column letters header
                        Row(modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Box(
                                modifier = Modifier
                                    .width(44.dp)
                                    .border(0.5.dp, MaterialTheme.colorScheme.outline)
                                    .padding(6.dp),
                                contentAlignment = Alignment.Center
                            ) { Text("#", style = MaterialTheme.typography.labelSmall) }
                            for (c in 0 until cols) {
                                Box(
                                    modifier = Modifier
                                        .width(124.dp)
                                        .border(0.5.dp, MaterialTheme.colorScheme.outline)
                                        .padding(6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        mainVm.spreadsheetService.colIndexToLetter(c),
                                        style = MaterialTheme.typography.labelMedium,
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
                                evaluate = { r, c -> mainVm.spreadsheetService.evaluateCellDisplay(activeSheet, r, c) },
                                onSelect = { r, c -> selectedRow = r; selectedCol = c }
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
                                    evaluate = { r, c -> mainVm.spreadsheetService.evaluateCellDisplay(activeSheet, r, c) },
                                    onSelect = { r, c -> selectedRow = r; selectedCol = c }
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
private fun SpreadsheetGridRow(
    rowIndex: Int,
    row: List<String>,
    selectedRow: Int,
    selectedCol: Int,
    isHeader: Boolean,
    evaluate: (Int, Int) -> String,
    onSelect: (Int, Int) -> Unit
) {
    Row(
        modifier = Modifier.background(
            if (isHeader) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("${rowIndex + 1}", style = MaterialTheme.typography.labelSmall)
        }
        row.forEachIndexed { cIdx, _ ->
            val isSelected = rowIndex == selectedRow && cIdx == selectedCol
            val display = evaluate(rowIndex, cIdx)
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                    )
                    .border(
                        width = if (isSelected) 1.5.dp else 0.5.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                    .clickable { onSelect(rowIndex, cIdx) }
                    .padding(horizontal = 8.dp, vertical = 9.dp)
            ) {
                Text(
                    text = display,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
