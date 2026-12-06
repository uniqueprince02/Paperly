package com.example.ui.spreadsheet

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CellRange
import com.example.model.ConditionalFormatRule
import com.example.model.ConditionalRuleType
import com.example.model.SheetBorderStyle
import com.example.model.SpreadsheetSheet
import com.example.service.FormulaCategory
import com.example.service.FormulaDocEntry
import com.example.service.SpreadsheetFormulaEngine
import java.util.Locale
import kotlin.math.roundToInt

private const val CM_TO_PT = 28.3465f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormulaLibraryBottomSheet(
    initialCategory: FormulaCategory?,
    recentFunctions: List<String>,
    onSelectFunction: (FormulaDocEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(selectedCategory, searchQuery) {
        SpreadsheetFormulaEngine.FUNCTION_CATALOG.filter { entry ->
            val catOk = selectedCategory == null || entry.category == selectedCategory
            val qOk = searchQuery.isBlank() ||
                entry.name.contains(searchQuery, ignoreCase = true) ||
                entry.description.contains(searchQuery, ignoreCase = true)
            catOk && qOk
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .heightIn(max = 560.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Functions, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Function Library", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search 90+ Excel functions...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    { IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Clear search") } }
                } else null,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("formula_library_search")
            )

            Spacer(Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All (${SpreadsheetFormulaEngine.FUNCTION_CATALOG.size})", maxLines = 1, softWrap = false) }
                )
                FormulaCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label, maxLines = 1, softWrap = false) }
                    )
                }
            }

            if (recentFunctions.isNotEmpty() && searchQuery.isBlank() && selectedCategory == null) {
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    Icon(Icons.Rounded.History, contentDescription = "Recent", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Recent:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    recentFunctions.forEach { fnName ->
                        val doc = SpreadsheetFormulaEngine.FUNCTION_CATALOG.firstOrNull { it.name == fnName }
                        if (doc != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.clickable { onSelectFunction(doc) }
                            ) {
                                Text(
                                    text = "${doc.name}()",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider()

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                items(filtered, key = { "${it.category.name}_${it.name}" }) { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectFunction(entry) }
                            .padding(vertical = 10.dp, horizontal = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = entry.signature,
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = entry.category.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = entry.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPaletteDialog(
    title: String,
    currentArgb: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val swatches = remember {
        listOf(
            0xFF000000.toInt(), 0xFF374151.toInt(), 0xFF6B7280.toInt(), 0xFFD1D5DB.toInt(), 0xFFFFFFFF.toInt(),
            0xFFC4501B.toInt(), 0xFFEA580C.toInt(), 0xFFF97316.toInt(), 0xFFFDBA74.toInt(), 0xFFFFEDD5.toInt(),
            0xFFDC2626.toInt(), 0xFFEF4444.toInt(), 0xFFFCA5A5.toInt(), 0xFFFEE2E2.toInt(), 0xFF991B1B.toInt(),
            0xFF16A34A.toInt(), 0xFF22C55E.toInt(), 0xFF86EFAC.toInt(), 0xFFDCFCE7.toInt(), 0xFF166534.toInt(),
            0xFF2563EB.toInt(), 0xFF3B82F6.toInt(), 0xFF93C5FD.toInt(), 0xFFDBEAFE.toInt(), 0xFF1E40AF.toInt(),
            0xFF7C3AED.toInt(), 0xFFCA8A04.toInt(), 0xFFFEF08A.toInt(), 0xFF0891B2.toInt(), 0xFFCFFAFE.toInt()
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    swatches.forEach { argb ->
                        val selected = currentArgb == argb
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { onSelect(argb) }
                        )
                    }
                }
                OutlinedButton(onClick = { onSelect(null) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Reset / Automatic Color")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun CellSizeCmDialog(
    colWidthPt: Float,
    rowHeightPt: Float,
    colLetterLabel: String,
    rowNumberLabel: Int,
    onApply: (newWidthPt: Float, newHeightPt: Float) -> Unit,
    onAutoFit: () -> Unit,
    onDismiss: () -> Unit
) {
    var widthCm by remember(colWidthPt) { mutableFloatStateOf((colWidthPt / CM_TO_PT).coerceIn(0.6f, 15f)) }
    var heightCm by remember(rowHeightPt) { mutableFloatStateOf((rowHeightPt / CM_TO_PT).coerceIn(0.4f, 10f)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cell Size ($colLetterLabel$rowNumberLabel)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SizeStepperRow(
                    label = "Column $colLetterLabel Width (cm)",
                    valueCm = widthCm,
                    minCm = 0.6f,
                    maxCm = 15.0f,
                    onChange = { widthCm = it }
                )
                SizeStepperRow(
                    label = "Row $rowNumberLabel Height (cm)",
                    valueCm = heightCm,
                    minCm = 0.4f,
                    maxCm = 10.0f,
                    onChange = { heightCm = it }
                )
                OutlinedButton(
                    onClick = {
                        onAutoFit()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Auto-fit Column & Row to Content")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onApply(widthCm * CM_TO_PT, heightCm * CM_TO_PT)
                onDismiss()
            }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SizeStepperRow(
    label: String,
    valueCm: Float,
    minCm: Float,
    maxCm: Float,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = { onChange((valueCm - 0.25f).coerceIn(minCm, maxCm)) },
                modifier = Modifier
                    .size(48.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label")
            }
            Text(
                text = "${String.format(Locale.US, "%.2f", valueCm)} cm",
                style = MaterialTheme.typography.titleSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            IconButton(
                onClick = { onChange((valueCm + 0.25f).coerceIn(minCm, maxCm)) },
                modifier = Modifier
                    .size(48.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase $label")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BorderAndNumberFormatDialog(
    modeIsBorder: Boolean,
    currentFormat: String?,
    onApplyBorders: (mode: String, style: SheetBorderStyle, colorArgb: Int) -> Unit,
    onApplyNumberFormat: (formatCode: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedStyle by remember { mutableStateOf(SheetBorderStyle.THIN) }
    var customFormat by remember(currentFormat) { mutableStateOf(currentFormat ?: "General") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (modeIsBorder) "Cell Borders" else "Number Format") },
        text = {
            if (modeIsBorder) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Border Weight / Style", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SheetBorderStyle.entries.filter { it != SheetBorderStyle.NONE }.forEach { st ->
                            FilterChip(
                                selected = selectedStyle == st,
                                onClick = { selectedStyle = st },
                                label = { Text(st.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    Text("Apply Sides", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL" to "All Borders", "OUTER" to "Outer Box", "TOP" to "Top", "BOTTOM" to "Bottom", "LEFT" to "Left", "RIGHT" to "Right", "NONE" to "Clear Borders").forEach { (code, lbl) ->
                            OutlinedButton(onClick = {
                                onApplyBorders(code, selectedStyle, 0xFF1F2937.toInt())
                                onDismiss()
                            }) {
                                Text(lbl, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val presets = listOf(
                        "General" to "General",
                        "#,##0.00" to "Number (1,234.50)",
                        "$#,##0.00" to "Currency ($1,234.50)",
                        "₹#,##0.00" to "INR (₹1,234.50)",
                        "0%" to "Percent (78%)",
                        "0.0%" to "Percent (78.5%)",
                        "dd/mm/yyyy" to "Date (01/01/2024)",
                        "d-mmm-yy" to "Date (1-Jan-24)",
                        "h:mm AM/PM" to "Time (2:30 PM)",
                        "0.00E+00" to "Scientific (1.23E+03)",
                        "@" to "Plain Text (@)"
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.forEach { (fmt, label) ->
                            FilterChip(
                                selected = customFormat == fmt,
                                onClick = { customFormat = fmt },
                                label = { Text(label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customFormat,
                        onValueChange = { customFormat = it },
                        label = { Text("Custom format string") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (!modeIsBorder) {
                Button(onClick = {
                    onApplyNumberFormat(customFormat.ifBlank { "General" })
                    onDismiss()
                }) { Text("Apply") }
            } else {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        dismissButton = {
            if (!modeIsBorder) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun ConditionalHighlightDialog(
    selection: CellRange,
    onAddRule: (ConditionalFormatRule) -> Unit,
    onDismiss: () -> Unit
) {
    var ruleType by remember { mutableStateOf(ConditionalRuleType.GREATER_THAN) }
    var valueText by remember { mutableStateOf("") }
    var colorPreset by remember { mutableStateOf(0) } // 0=Red, 1=Green, 2=Amber
    val colors = listOf(
        Triple("Red", 0xFFFEE2E2.toInt(), 0xFF991B1B.toInt()),
        Triple("Green", 0xFFDCFCE7.toInt(), 0xFF166534.toInt()),
        Triple("Amber", 0xFFFEF3C7.toInt(), 0xFF92400E.toInt())
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Conditional Highlight") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    ConditionalRuleType.entries.forEach { t ->
                        val lbl = when (t) {
                            ConditionalRuleType.GREATER_THAN -> "Greater >"
                            ConditionalRuleType.LESS_THAN -> "Less <"
                            ConditionalRuleType.EQUAL_TO -> "Equal ="
                            ConditionalRuleType.TEXT_CONTAINS -> "Contains"
                            ConditionalRuleType.DUPLICATES -> "Duplicates"
                        }
                        FilterChip(selected = ruleType == t, onClick = { ruleType = t }, label = { Text(lbl) })
                    }
                }
                if (ruleType != ConditionalRuleType.DUPLICATES) {
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { valueText = it },
                        label = { Text("Threshold / text") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.forEachIndexed { idx, (name, bg, _) ->
                        FilterChip(
                            selected = colorPreset == idx,
                            onClick = { colorPreset = idx },
                            label = { Text(name) },
                            leadingIcon = {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(bg)))
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val chosen = colors[colorPreset]
                onAddRule(
                    ConditionalFormatRule(
                        range = selection.normalized(),
                        type = ruleType,
                        value1 = valueText.trim(),
                        fillColorArgb = chosen.second,
                        textColorArgb = chosen.third
                    )
                )
                onDismiss()
            }) { Text("Add Rule") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecialSymbolsDialog(
    onInsertSymbol: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val symbols = listOf("₹", "$", "€", "£", "¥", "°", "±", "×", "÷", "≤", "≥", "≠", "≈", "√", "∞", "•", "✓", "©", "™", "§")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Symbol") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                symbols.forEach { sym ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable {
                                onInsertSymbol(sym)
                                onDismiss()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(sym, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun FreezePanesDialog(
    activeRow: Int,
    activeCol: Int,
    currentFrozenRows: Int,
    currentFrozenCols: Int,
    onSetFreeze: (frozenRows: Int, frozenCols: Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Freeze Panes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Current: ${currentFrozenRows} row(s), ${currentFrozenCols} col(s) frozen",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = { onSetFreeze(0, 0); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Unfreeze All")
                }
                OutlinedButton(onClick = { onSetFreeze(1, 0); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Freeze Top Row (Row 1)")
                }
                OutlinedButton(onClick = { onSetFreeze(0, 1); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Freeze First Column (Col A)")
                }
                OutlinedButton(
                    onClick = { onSetFreeze(activeRow.coerceAtLeast(1), activeCol.coerceAtLeast(0)); onDismiss() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Freeze Above & Left of Selection (${activeRow.coerceAtLeast(1)}R, ${activeCol}C)")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun TextPromptDialog(
    title: String,
    label: String,
    initialValue: String,
    confirmLabel: String = "Apply",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(value); onDismiss() }) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun FilterColumnDialog(
    sheet: SpreadsheetSheet,
    initialCol: Int,
    onApplyFilter: (colIdx: Int, query: String) -> Unit,
    onClearFilter: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filter Column") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Keep header row and rows matching in column ${initialCol + 1}:",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Contains text or value") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onApplyFilter(initialCol, query); onDismiss() }) {
                Text("Apply Filter")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onClearFilter(); onDismiss() }) { Text("Show All") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
