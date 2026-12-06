package com.example.ui.spreadsheet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.BorderAll
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Comment
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HideSource
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.South
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignCenter
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.WrapText
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CsvDelimiter
import com.example.model.DocType
import com.example.model.SheetCellStyle
import com.example.model.SheetHAlign
import com.example.model.SheetVAlign
import com.example.model.SheetViewMode
import com.example.model.SpreadsheetWorkbook
import com.example.service.FormulaCategory
import com.example.ui.theme.BurntOrange

enum class SpreadsheetRibbonTab(val label: String) {
    FILE("FILE"),
    EDIT("EDIT"),
    INSERT("INSERT"),
    FORMAT("FORMAT"),
    FORMULAS("FORMULAS"),
    FIND("FIND")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpreadsheetGlassRibbon(
    activeTab: SpreadsheetRibbonTab,
    isExpanded: Boolean,
    docType: DocType,
    delimiter: CsvDelimiter,
    viewMode: SheetViewMode,
    darkGrid: Boolean,
    isDirty: Boolean,
    canPaste: Boolean,
    multiSelectActive: Boolean,
    filterActive: Boolean,
    activeStyle: SheetCellStyle,
    isMerged: Boolean,
    onSelectTab: (SpreadsheetRibbonTab) -> Unit,
    onToggleExpanded: () -> Unit,
    onViewModeChange: (SheetViewMode) -> Unit,
    onDelimiterChange: (CsvDelimiter) -> Unit,
    onOpenFormulaCategory: (FormulaCategory) -> Unit,
    onQuickFormulaChip: (String) -> Unit,
    onAction: (String) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Single-line scrollable Ribbon Tabs with subtle edge fades + Collapse button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp)
                    ) {
                        SpreadsheetRibbonTab.entries.forEach { tab ->
                            val selected = activeTab == tab && isExpanded
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) BurntOrange.copy(alpha = 0.14f) else Color.Transparent)
                                    .clickable {
                                        if (activeTab == tab && isExpanded) {
                                            onToggleExpanded()
                                        } else {
                                            onSelectTab(tab)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("ribbon_tab_${tab.name.lowercase()}")
                            ) {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (selected) BurntOrange else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    // Subtle right edge fade
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(14.dp)
                            .height(38.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceContainer)
                                )
                            )
                    )
                }

                // Segmented View Mode compact pills
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    SheetViewMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = viewMode == mode,
                            onClick = { onViewModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(idx, SheetViewMode.entries.size),
                            icon = {},
                            label = {
                                Text(
                                    text = when (mode) {
                                        SheetViewMode.FIT_SHEET -> "Fit"
                                        SheetViewMode.GRID -> "Grid"
                                        SheetViewMode.PAGE -> "Page"
                                    },
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.heightIn(max = 32.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse ribbon" else "Expand ribbon"
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val iconOnly = maxWidth < 360.dp
                    val scrollState = rememberScrollState()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        when (activeTab) {
                            SpreadsheetRibbonTab.FILE -> {
                                RibbonToolButton(Icons.Rounded.Save, "Save", enabled = isDirty, iconOnly = iconOnly) { onAction("SAVE") }
                                RibbonToolButton(Icons.Rounded.SaveAs, "Save As", iconOnly = iconOnly) { onAction("SAVE_AS") }
                                RibbonToolButton(Icons.Rounded.Print, "Print", iconOnly = iconOnly) { onAction("PRINT") }
                                RibbonToolButton(Icons.Rounded.Share, "Share", iconOnly = iconOnly) { onAction("SHARE") }
                                RibbonToolButton(Icons.Rounded.Cast, "Cast", iconOnly = iconOnly) { onAction("CAST") }
                                VerticalDivider(modifier = Modifier.height(34.dp))
                                RibbonToolButton(Icons.Rounded.PictureAsPdf, "To PDF", iconOnly = iconOnly) { onAction("EXPORT_PDF") }
                                RibbonToolButton(Icons.Rounded.TableChart, "To CSV", iconOnly = iconOnly) { onAction("EXPORT_CSV") }
                                RibbonToolButton(Icons.Rounded.DataObject, "To JSON", iconOnly = iconOnly) { onAction("EXPORT_JSON") }
                                VerticalDivider(modifier = Modifier.height(34.dp))
                                RibbonToolButton(Icons.Rounded.Contrast, "Dark grid", active = darkGrid, iconOnly = iconOnly) { onAction("TOGGLE_DARK_GRID") }
                                if (docType == DocType.CSV || activeTab == SpreadsheetRibbonTab.FILE) {
                                    VerticalDivider(modifier = Modifier.height(34.dp))
                                    CsvDelimiter.entries.forEach { d ->
                                        FilterChip(
                                            selected = delimiter == d,
                                            onClick = { onDelimiterChange(d) },
                                            label = { Text(d.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }
                            }

                            SpreadsheetRibbonTab.EDIT -> {
                                RibbonToolButton(Icons.Rounded.ContentCut, "Cut", iconOnly = iconOnly) { onAction("CUT") }
                                RibbonToolButton(Icons.Rounded.ContentCopy, "Copy", iconOnly = iconOnly) { onAction("COPY") }
                                RibbonToolButton(Icons.Rounded.ContentPaste, "Paste", enabled = canPaste, iconOnly = iconOnly) { onAction("PASTE") }
                                RibbonToolButton(Icons.Rounded.ContentPaste, "Values", enabled = canPaste, iconOnly = iconOnly) { onAction("PASTE_VALUES") }
                                RibbonToolButton(Icons.Rounded.CleaningServices, "Clear", iconOnly = iconOnly) { onAction("CLEAR_MENU") }
                                VerticalDivider(modifier = Modifier.height(34.dp))
                                RibbonToolButton(Icons.Rounded.South, "Fill Down", iconOnly = iconOnly) { onAction("FILL_DOWN") }
                                RibbonToolButton(Icons.Rounded.ArrowForward, "Fill Right", iconOnly = iconOnly) { onAction("FILL_RIGHT") }
                                RibbonToolButton(Icons.Rounded.SortByAlpha, "Sort A-Z", iconOnly = iconOnly) { onAction("SORT_ASC") }
                                RibbonToolButton(Icons.Rounded.SortByAlpha, "Sort Z-A", iconOnly = iconOnly) { onAction("SORT_DESC") }
                                RibbonToolButton(Icons.Rounded.FilterList, "Filter", active = filterActive, iconOnly = iconOnly) { onAction("FILTER") }
                                RibbonToolButton(Icons.Rounded.Lock, "Freeze", iconOnly = iconOnly) { onAction("FREEZE_PANES") }
                                RibbonToolButton(Icons.Rounded.SelectAll, "Select All", iconOnly = iconOnly) { onAction("SELECT_ALL") }
                                RibbonToolButton(Icons.Rounded.Checklist, "Multi-Sel", active = multiSelectActive, iconOnly = iconOnly) { onAction("TOGGLE_MULTI_SELECT") }
                                VerticalDivider(modifier = Modifier.height(34.dp))
                                RibbonToolButton(Icons.Rounded.Add, "+Row", iconOnly = iconOnly) { onAction("ADD_ROW") }
                                RibbonToolButton(Icons.Rounded.Add, "+Col", iconOnly = iconOnly) { onAction("ADD_COL") }
                                RibbonToolButton(Icons.Rounded.DeleteOutline, "-Row", iconOnly = iconOnly) { onAction("DEL_ROW") }
                                RibbonToolButton(Icons.Rounded.DeleteOutline, "-Col", iconOnly = iconOnly) { onAction("DEL_COL") }
                            }

                            SpreadsheetRibbonTab.INSERT -> {
                                RibbonToolButton(Icons.Rounded.Add, "Row Above", iconOnly = iconOnly) { onAction("INSERT_ROW_ABOVE") }
                                RibbonToolButton(Icons.Rounded.Add, "Row Below", iconOnly = iconOnly) { onAction("INSERT_ROW_BELOW") }
                                RibbonToolButton(Icons.Rounded.Add, "Col Left", iconOnly = iconOnly) { onAction("INSERT_COL_LEFT") }
                                RibbonToolButton(Icons.Rounded.Add, "Col Right", iconOnly = iconOnly) { onAction("INSERT_COL_RIGHT") }
                                RibbonToolButton(Icons.Rounded.DeleteOutline, "Del Row", iconOnly = iconOnly) { onAction("DEL_ROW") }
                                RibbonToolButton(Icons.Rounded.DeleteOutline, "Del Col", iconOnly = iconOnly) { onAction("DEL_COL") }
                                VerticalDivider(modifier = Modifier.height(34.dp))
                                RibbonToolButton(Icons.Rounded.InsertDriveFile, "New Sheet", iconOnly = iconOnly) { onAction("NEW_SHEET") }
                                RibbonToolButton(Icons.Rounded.FileCopy, "Dup Sheet", iconOnly = iconOnly) { onAction("DUP_SHEET") }
                                RibbonToolButton(Icons.Rounded.Link, "Link", iconOnly = iconOnly) { onAction("INSERT_LINK") }
                                RibbonToolButton(Icons.Rounded.Comment, "Comment", iconOnly = iconOnly) { onAction("INSERT_COMMENT") }
                                RibbonToolButton(Icons.Rounded.Image, "Image", iconOnly = iconOnly) { onAction("INSERT_IMAGE") }
                                RibbonToolButton(Icons.Rounded.CalendarToday, "Date", iconOnly = iconOnly) { onAction("INSERT_DATE") }
                                RibbonToolButton(Icons.Rounded.Schedule, "Time", iconOnly = iconOnly) { onAction("INSERT_TIME") }
                                RibbonToolButton(Icons.Rounded.Title, "Symbol", iconOnly = iconOnly) { onAction("INSERT_SYMBOL") }
                            }

                            SpreadsheetRibbonTab.FORMAT -> {
                                RibbonToolButton(Icons.Rounded.FormatBold, "Bold", active = activeStyle.bold, iconOnly = iconOnly) { onAction("TOGGLE_BOLD") }
                                RibbonToolButton(Icons.Rounded.FormatItalic, "Italic", active = activeStyle.italic, iconOnly = iconOnly) { onAction("TOGGLE_ITALIC") }
                                RibbonToolButton(Icons.Rounded.FormatUnderlined, "Underline", active = activeStyle.underline, iconOnly = iconOnly) { onAction("TOGGLE_UNDERLINE") }
                                RibbonToolButton(Icons.Rounded.FormatStrikethrough, "Strike", active = activeStyle.strikethrough, iconOnly = iconOnly) { onAction("TOGGLE_STRIKE") }
                                RibbonToolButton(Icons.Rounded.Title, "${activeStyle.fontFamily} ${activeStyle.fontSizeSp.toInt()}", iconOnly = false) { onAction("CYCLE_FONT_SIZE") }
                                VerticalDivider(modifier = Modifier.height(34.dp))
                                RibbonToolButton(Icons.Rounded.FormatColorText, "Text Color", iconOnly = iconOnly) { onAction("TEXT_COLOR") }
                                RibbonToolButton(Icons.Rounded.FormatColorFill, "Fill Color", iconOnly = iconOnly) { onAction("FILL_COLOR") }
                                RibbonToolButton(Icons.Rounded.BorderAll, "Borders", iconOnly = iconOnly) { onAction("BORDERS") }
                                VerticalDivider(modifier = Modifier.height(34.dp))
                                RibbonToolButton(Icons.AutoMirrored.Rounded.FormatAlignLeft, "Left", active = activeStyle.hAlign == SheetHAlign.LEFT, iconOnly = iconOnly) { onAction("ALIGN_LEFT") }
                                RibbonToolButton(Icons.Rounded.FormatAlignCenter, "Center", active = activeStyle.hAlign == SheetHAlign.CENTER, iconOnly = iconOnly) { onAction("ALIGN_CENTER") }
                                RibbonToolButton(Icons.AutoMirrored.Rounded.FormatAlignRight, "Right", active = activeStyle.hAlign == SheetHAlign.RIGHT, iconOnly = iconOnly) { onAction("ALIGN_RIGHT") }
                                RibbonToolButton(Icons.Rounded.VerticalAlignTop, "Top", active = activeStyle.vAlign == SheetVAlign.TOP, iconOnly = iconOnly) { onAction("VALIGN_TOP") }
                                RibbonToolButton(Icons.Rounded.VerticalAlignCenter, "Middle", active = activeStyle.vAlign == SheetVAlign.MIDDLE, iconOnly = iconOnly) { onAction("VALIGN_MID") }
                                RibbonToolButton(Icons.Rounded.VerticalAlignBottom, "Bottom", active = activeStyle.vAlign == SheetVAlign.BOTTOM, iconOnly = iconOnly) { onAction("VALIGN_BOT") }
                                VerticalDivider(modifier = Modifier.height(34.dp))
                                RibbonToolButton(Icons.Rounded.WrapText, "Wrap", active = activeStyle.wrapText, iconOnly = iconOnly) { onAction("TOGGLE_WRAP") }
                                RibbonToolButton(Icons.Rounded.AutoAwesomeMosaic, if (isMerged) "Unmerge" else "Merge", active = isMerged, iconOnly = iconOnly) { onAction("TOGGLE_MERGE") }
                                RibbonToolButton(Icons.Rounded.Numbers, "Num Format", iconOnly = iconOnly) { onAction("NUM_FORMAT") }
                                RibbonToolButton(Icons.Rounded.Add, ".00->", iconOnly = false) { onAction("INC_DECIMALS") }
                                RibbonToolButton(Icons.Rounded.ArrowBack, ".0<-", iconOnly = false) { onAction("DEC_DECIMALS") }
                                RibbonToolButton(Icons.Rounded.AspectRatio, "Cell Size cm", iconOnly = false) { onAction("CELL_SIZE_CM") }
                                RibbonToolButton(Icons.Rounded.HideSource, "Hide Row/Col", iconOnly = iconOnly) { onAction("HIDE_TOGGLE") }
                                RibbonToolButton(Icons.Rounded.Highlight, "Cond. Rule", iconOnly = iconOnly) { onAction("CONDITIONAL_RULE") }
                                RibbonToolButton(Icons.Rounded.CleaningServices, "Clear Fmt", iconOnly = iconOnly) { onAction("CLEAR_FORMATS") }
                            }

                            SpreadsheetRibbonTab.FORMULAS -> {
                                // Existing Paperly quick chips preserved!
                                listOf("=SUM", "=AVG", "=COUNT", "=MIN", "=MAX").forEach { chip ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = BurntOrange.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .heightIn(min = 38.dp)
                                            .clickable { onQuickFormulaChip(chip) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                            Text(
                                                text = chip,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = BurntOrange,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                                VerticalDivider(modifier = Modifier.height(34.dp))
                                FormulaCategory.entries.forEach { cat ->
                                    val icon = when (cat) {
                                        FormulaCategory.SUM -> Icons.Rounded.Functions
                                        FormulaCategory.DATE_TIME -> Icons.Rounded.CalendarToday
                                        FormulaCategory.ENGINEERING -> Icons.Rounded.Science
                                        FormulaCategory.FINANCIAL -> Icons.Rounded.AccountBalance
                                        FormulaCategory.INFORMATION -> Icons.Rounded.Info
                                        FormulaCategory.LOGICAL -> Icons.Rounded.SwapHoriz
                                        FormulaCategory.LOOKUP -> Icons.Rounded.Search
                                        FormulaCategory.MATH -> Icons.Rounded.Calculate
                                        FormulaCategory.STATISTICAL -> Icons.Rounded.GridOn
                                        FormulaCategory.TEXT -> Icons.Rounded.TextFields
                                    }
                                    RibbonToolButton(
                                        icon = icon,
                                        label = cat.label,
                                        iconOnly = iconOnly
                                    ) { onOpenFormulaCategory(cat) }
                                }
                            }

                            SpreadsheetRibbonTab.FIND -> {
                                RibbonToolButton(Icons.Rounded.Search, "Find Next", iconOnly = false) { onAction("FIND_NEXT") }
                                RibbonToolButton(Icons.Rounded.FindReplace, "Replace", iconOnly = false) { onAction("REPLACE_ONE") }
                                RibbonToolButton(Icons.Rounded.FindReplace, "Replace All", iconOnly = false) { onAction("REPLACE_ALL") }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RibbonToolButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    enabled: Boolean = true,
    iconOnly: Boolean = false,
    onClick: () -> Unit
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        active -> BurntOrange
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .size(width = if (iconOnly) 48.dp else 60.dp, height = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) BurntOrange.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 4.dp, vertical = 3.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        if (!iconOnly) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                lineHeight = 11.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                color = tint,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
fun SpreadsheetFormulaBar(
    cellRef: String,
    value: TextFieldValue,
    hasCycleError: Boolean,
    tapCellToInsertRef: Boolean,
    isDarkTheme: Boolean,
    onValueChange: (TextFieldValue) -> Unit,
    onCommit: (moveDown: Boolean) -> Unit,
    onCancel: () -> Unit,
    onToggleTapRef: () -> Unit,
    onInsertFormulaToken: (String) -> Unit,
    onToggleAbsoluteRef: () -> Unit,
    onOpenFormulaLibrary: () -> Unit
) {
    val isFormulaMode = value.text.startsWith("=")
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                // Active cell ref badge (e.g. B12)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = BurntOrange.copy(alpha = 0.14f),
                    modifier = Modifier.widthIn(min = 48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            text = cellRef,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = BurntOrange
                        )
                    }
                }

                IconButton(
                    onClick = onOpenFormulaLibrary,
                    modifier = Modifier.size(40.dp)
                ) {
                    Text(
                        text = "fx",
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Serif,
                        fontSize = 16.sp,
                        color = BurntOrange
                    )
                }

                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isDarkTheme) Color(0xFF1F232A) else Color(0xFFF3F4F6))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    if (value.text.isEmpty()) {
                        Text(
                            text = "Enter value or =formula...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontFamily = if (isFormulaMode) FontFamily.Monospace else FontFamily.Default
                        ),
                        cursorBrush = SolidColor(BurntOrange),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onCommit(true) }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("formula_bar_input")
                    )
                }

                if (hasCycleError) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.padding(start = 6.dp)
                    ) {
                        Text(
                            text = "#CYCLE!",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                IconButton(onClick = onCancel, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel edit", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onCommit(true) }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.Check, contentDescription = "Apply edit", tint = BurntOrange, modifier = Modifier.size(20.dp))
                }
            }

            // Formula keyboard toolbar shown whenever typing a formula
            AnimatedVisibility(visible = isFormulaMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    FilterChip(
                        selected = tapCellToInsertRef,
                        onClick = onToggleTapRef,
                        leadingIcon = { Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = { Text("Tap Ref", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.clickable { onToggleAbsoluteRef() }
                    ) {
                        Text(
                            text = "\$A\$1",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                    listOf("=", "+", "-", "*", "/", "(", ")", ",", ":", "$").forEach { tok ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clickable { onInsertFormulaToken(tok) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                                Text(tok, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

@Composable
fun SpreadsheetFindBar(
    query: String,
    replaceWith: String,
    matchCase: Boolean,
    wholeCell: Boolean,
    searchFormulas: Boolean,
    allSheets: Boolean,
    matchCount: Int,
    currentMatchIndex: Int,
    onQueryChange: (String) -> Unit,
    onReplaceWithChange: (String) -> Unit,
    onToggleMatchCase: () -> Unit,
    onToggleWholeCell: () -> Unit,
    onToggleSearchFormulas: () -> Unit,
    onToggleAllSheets: () -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Find...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = replaceWith,
                    onValueChange = onReplaceWithChange,
                    placeholder = { Text("Replace...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (matchCount == 0) "0 of 0" else "${currentMatchIndex + 1} of $matchCount",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
                IconButton(onClick = onPrevMatch, enabled = matchCount > 0, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Previous match", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onNextMatch, enabled = matchCount > 0, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.ArrowForward, contentDescription = "Next match", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Find", modifier = Modifier.size(18.dp))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(selected = matchCase, onClick = onToggleMatchCase, label = { Text("Aa", fontSize = 11.sp) })
                FilterChip(selected = wholeCell, onClick = onToggleWholeCell, label = { Text("Whole Cell", fontSize = 11.sp, maxLines = 1, softWrap = false) })
                FilterChip(selected = searchFormulas, onClick = onToggleSearchFormulas, label = { Text(if (searchFormulas) "Formulas" else "Values", fontSize = 11.sp, maxLines = 1, softWrap = false) })
                FilterChip(selected = allSheets, onClick = onToggleAllSheets, label = { Text(if (allSheets) "All Sheets" else "This Sheet", fontSize = 11.sp, maxLines = 1, softWrap = false) })
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = BurntOrange.copy(alpha = 0.14f),
                    modifier = Modifier.clickable(enabled = matchCount > 0) { onReplaceOne() }
                ) {
                    Text("Replace", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = BurntOrange, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = BurntOrange.copy(alpha = 0.14f),
                    modifier = Modifier.clickable(enabled = matchCount > 0) { onReplaceAll() }
                ) {
                    Text("Replace All", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = BurntOrange, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpreadsheetBottomSheetBar(
    workbook: SpreadsheetWorkbook,
    activeSheetIndex: Int,
    onSelectSheet: (Int) -> Unit,
    onAddSheet: () -> Unit,
    onViewSheetTextSummary: () -> Unit,
    onSheetAction: (sheetIdx: Int, action: String) -> Unit
) {
    var contextMenuSheetIdx by remember { mutableStateOf<Int?>(null) }
    val hiddenSheets = remember(workbook.sheets) {
        workbook.sheets.mapIndexedNotNull { idx, s -> if (s.isHidden) idx to s.name else null }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            // Preserve existing "View Sheet" action
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clickable(onClick = onViewSheetTextSummary)
                    .testTag("view_sheet_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text("View Sheet", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }

            Spacer(Modifier.width(6.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
            ) {
                workbook.sheets.forEachIndexed { idx, sheet ->
                    if (sheet.isHidden) return@forEachIndexed
                    val selected = idx == activeSheetIndex
                    Box {
                        Column(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) BurntOrange.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) BurntOrange else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .combinedClickable(
                                    onClick = { onSelectSheet(idx) },
                                    onLongClick = { contextMenuSheetIdx = idx }
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = sheet.name,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) BurntOrange else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                            sheet.tabColorArgb?.let { argb ->
                                Box(
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .width(24.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color(argb))
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = contextMenuSheetIdx == idx,
                            onDismissRequest = { contextMenuSheetIdx = null }
                        ) {
                            DropdownMenuItem(text = { Text("Rename Sheet") }, onClick = { contextMenuSheetIdx = null; onSheetAction(idx, "RENAME") })
                            DropdownMenuItem(text = { Text("Duplicate Sheet") }, onClick = { contextMenuSheetIdx = null; onSheetAction(idx, "DUPLICATE") })
                            DropdownMenuItem(text = { Text("Tab Color") }, onClick = { contextMenuSheetIdx = null; onSheetAction(idx, "TAB_COLOR") })
                            if (idx > 0) {
                                DropdownMenuItem(text = { Text("Move Left") }, onClick = { contextMenuSheetIdx = null; onSheetAction(idx, "MOVE_LEFT") })
                            }
                            if (idx < workbook.sheets.lastIndex) {
                                DropdownMenuItem(text = { Text("Move Right") }, onClick = { contextMenuSheetIdx = null; onSheetAction(idx, "MOVE_RIGHT") })
                            }
                            if (workbook.sheets.count { !it.isHidden } > 1) {
                                DropdownMenuItem(text = { Text("Hide Sheet") }, onClick = { contextMenuSheetIdx = null; onSheetAction(idx, "HIDE") })
                                DropdownMenuItem(text = { Text("Delete Sheet", color = MaterialTheme.colorScheme.error) }, onClick = { contextMenuSheetIdx = null; onSheetAction(idx, "DELETE") })
                            }
                            if (hiddenSheets.isNotEmpty()) {
                                DropdownMenuItem(text = { Text("Unhide All Sheets (${hiddenSheets.size})") }, onClick = { contextMenuSheetIdx = null; onSheetAction(idx, "UNHIDE_ALL") })
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = onAddSheet,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("add_sheet_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add sheet", tint = BurntOrange)
            }

            val visibleCount = workbook.sheets.count { !it.isHidden }.coerceAtLeast(1)
            val visiblePos = workbook.sheets.take(activeSheetIndex + 1).count { !it.isHidden }.coerceIn(1, visibleCount)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Text(
                    text = "SHEET $visiblePos OF $visibleCount",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }
    }
}
