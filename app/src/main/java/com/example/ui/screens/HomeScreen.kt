package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppSettings
import com.example.model.DeviceDocumentItem
import com.example.model.DocType
import com.example.model.DocumentFilterCategory
import com.example.model.DocumentPageCountState
import com.example.model.HomeDocViewMode
import com.example.model.HomeSortField
import com.example.model.RecentFileItem
import com.example.model.ThemeMode
import com.example.service.FileHelperService
import com.example.ui.components.DocumentTypeIcon
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FileDeleteConfirmDialog
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.PaperlyLogo
import com.example.ui.components.PaperlyWordmark
import com.example.ui.components.QuickToolItem
import com.example.ui.components.QuickToolsCatalog
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.liquidGlassSurface
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    settings: AppSettings,
    recentFiles: List<RecentFileItem>,
    storagePermissionGranted: Boolean,
    isScanningDocs: Boolean,
    deviceDocuments: List<DeviceDocumentItem>,
    favoriteDocIds: Set<String>,
    docFilterCategory: DocumentFilterCategory,
    docSearchQuery: String,
    onRequestStoragePermission: () -> Unit,
    onRefreshDocuments: () -> Unit,
    onSelectDocFilter: (DocumentFilterCategory) -> Unit,
    onDocSearchChange: (String) -> Unit,
    onOpenDeviceDocument: (DeviceDocumentItem) -> Unit,
    onToggleFavoriteDocument: (DeviceDocumentItem) -> Unit,
    onShareSelectedDocuments: (List<DeviceDocumentItem>) -> Unit,
    onDeleteSelectedDocuments: (List<DeviceDocumentItem>, onDone: () -> Unit) -> Unit,
    onOpenSingleFile: () -> Unit,
    onOpenMultipleFiles: () -> Unit,
    onPickImagesForPdf: () -> Unit,
    onNewDocument: () -> Unit,
    onNewTextFile: () -> Unit,
    onOpenRecent: (RecentFileItem) -> Unit,
    onClearRecents: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenToolsHub: () -> Unit,
    onCycleTheme: () -> Unit,
    pinnedQuickToolIds: List<String> = emptyList(),
    onOpenPinnedTool: (String) -> Unit = {},
    onTogglePinTool: (String, String) -> Unit = { _, _ -> },
    onToggleDocViewMode: () -> Unit = {},
    onChangeHomeSort: (HomeSortField, Boolean) -> Unit = { _, _ -> },
    showSettingsUpdateDot: Boolean = false,
    docPageCounts: Map<String, DocumentPageCountState> = emptyMap(),
    onOpenDeviceFileOptions: (DeviceDocumentItem) -> Unit = {},
    onOpenRecentFileOptions: (RecentFileItem) -> Unit = {},
    onMergeSelectedDocuments: (List<DeviceDocumentItem>) -> Unit = {},
    onCompressSelectedDocuments: (List<DeviceDocumentItem>) -> Unit = {},
    onStarSelectedDocuments: (List<DeviceDocumentItem>, Boolean) -> Unit = { _, _ -> },
    onRenameDeviceDocument: (DeviceDocumentItem) -> Unit = {},
    onRenameRecentFile: (RecentFileItem) -> Unit = {},
    onShareDeviceDocument: (DeviceDocumentItem) -> Unit = {},
    onShareRecentFile: (RecentFileItem) -> Unit = {},
    onOpenSettings: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var explicitSelectionMode by remember { mutableStateOf(false) }
    var selectedDocIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showPermanentDeleteDialog by remember { mutableStateOf(false) }

    val availableIds = remember(deviceDocuments) { deviceDocuments.map { it.id }.toSet() }
    val activeSelectedIds = remember(selectedDocIds, availableIds) { selectedDocIds.intersect(availableIds) }
    val isSelectionMode = explicitSelectionMode || activeSelectedIds.isNotEmpty()
    val selectedDocs = remember(deviceDocuments, activeSelectedIds) {
        deviceDocuments.filter { it.id in activeSelectedIds }
    }

    val filteredDocs = remember(
        deviceDocuments,
        favoriteDocIds,
        docFilterCategory,
        docSearchQuery,
        settings.homeSortField,
        settings.homeSortAscending
    ) {
        val base = deviceDocuments.filter { doc ->
            val matchesCat = when (docFilterCategory) {
                DocumentFilterCategory.ALL -> true
                DocumentFilterCategory.STARRED -> doc.id in favoriteDocIds
                DocumentFilterCategory.PDF -> doc.docType == DocType.PDF
                DocumentFilterCategory.DOCX -> doc.docType == DocType.DOCX
                DocumentFilterCategory.SHEETS -> doc.docType == DocType.XLSX || doc.docType == DocType.CSV
                DocumentFilterCategory.SLIDES -> doc.docType == DocType.PPTX
                DocumentFilterCategory.TEXT -> doc.docType in listOf(DocType.TXT, DocType.MD, DocType.JSON, DocType.HTML)
            }
            val matchesQuery = docSearchQuery.isBlank() ||
                doc.name.contains(docSearchQuery, ignoreCase = true) ||
                doc.folderName.contains(docSearchQuery, ignoreCase = true)
            matchesCat && matchesQuery
        }
        val asc = settings.homeSortAscending
        when (settings.homeSortField) {
            HomeSortField.DATE_MODIFIED -> if (asc) base.sortedBy { it.lastModifiedMs } else base.sortedByDescending { it.lastModifiedMs }
            HomeSortField.NAME -> if (asc) base.sortedBy { it.name.lowercase() } else base.sortedByDescending { it.name.lowercase() }
            HomeSortField.SIZE -> if (asc) base.sortedBy { it.sizeBytes } else base.sortedByDescending { it.sizeBytes }
            HomeSortField.TYPE -> if (asc) {
                base.sortedWith(compareBy<DeviceDocumentItem> { it.docType.label }.thenBy { it.name.lowercase() })
            } else {
                base.sortedWith(compareByDescending<DeviceDocumentItem> { it.docType.label }.thenBy { it.name.lowercase() })
            }
        }
    }

    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()

    BackHandler(enabled = isSelectionMode) {
        explicitSelectionMode = false
        selectedDocIds = emptySet()
    }

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion,
        subtle = true
    ) {
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            if (isSelectionMode) {
                val allSelectedStarred = selectedDocs.isNotEmpty() && selectedDocs.all { it.id in favoriteDocIds }
                SelectionActionBottomBar(
                    selectedCount = selectedDocs.size,
                    allFilteredSelected = filteredDocs.isNotEmpty() && filteredDocs.all { it.id in activeSelectedIds },
                    canMergePdfs = selectedDocs.count { it.docType == DocType.PDF } >= 2,
                    canCompress = selectedDocs.any { it.docType == DocType.PDF || it.docType == DocType.IMAGE },
                    allSelectedStarred = allSelectedStarred,
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency,
                    onToggleSelectAll = {
                        selectedDocIds = if (filteredDocs.isNotEmpty() && filteredDocs.all { it.id in activeSelectedIds }) {
                            emptySet()
                        } else {
                            filteredDocs.map { it.id }.toSet()
                        }
                    },
                    onClearSelection = {
                        explicitSelectionMode = false
                        selectedDocIds = emptySet()
                    },
                    onShareSelected = {
                        onShareSelectedDocuments(selectedDocs)
                        explicitSelectionMode = false
                        selectedDocIds = emptySet()
                    },
                    onMergeSelected = {
                        onMergeSelectedDocuments(selectedDocs)
                        explicitSelectionMode = false
                        selectedDocIds = emptySet()
                    },
                    onCompressSelected = {
                        onCompressSelectedDocuments(selectedDocs)
                        explicitSelectionMode = false
                        selectedDocIds = emptySet()
                    },
                    onStarSelected = {
                        onStarSelectedDocuments(selectedDocs, !allSelectedStarred)
                    },
                    onDeleteSelected = { showPermanentDeleteDialog = true }
                )
            } else {
                HomeBottomScanBar(
                    isDark = isDark,
                    reduceTransparency = a11y.reduceTransparency,
                    onOpenFiles = onOpenSingleFile,
                    onOpenScanner = onOpenScanner,
                    onOpenTools = onOpenToolsHub
                )
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            val isWide = maxWidth >= 720.dp
            val gridCols = if (isWide) 3 else 2
            val pinnedTools = remember(pinnedQuickToolIds) {
                pinnedQuickToolIds.mapNotNull { QuickToolsCatalog.findById(it) }
            }
            val docItemsStartIndex = if (pinnedTools.isNotEmpty()) 5 else 4
            val docsPerItem = if (settings.homeDocViewMode == HomeDocViewMode.GRID) gridCols else 1
            val showScrollToTop by remember(filteredDocs.size, docItemsStartIndex, docsPerItem) {
                derivedStateOf {
                    if (filteredDocs.size < 5) {
                        false
                    } else {
                        val docsScrolledPast = (listState.firstVisibleItemIndex - docItemsStartIndex)
                            .coerceAtLeast(0) * docsPerItem
                        val reachedBottomWithDocs = !listState.canScrollForward &&
                            listState.firstVisibleItemIndex > 0 &&
                            filteredDocs.size in 5..10
                        docsScrolledPast >= 5 || reachedBottomWithDocs
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PaperlyLogo(size = 44.dp)
                            Column {
                                PaperlyWordmark(fontSize = 24.sp)
                                Text(
                                    text = "Every document, made simple.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = onCycleTheme,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (settings.themeMode == ThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = "Toggle theme (${settings.themeMode.label})",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_settings_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Settings,
                                        contentDescription = "Settings",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                    if (showSettingsUpdateDot) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.error)
                                                .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                                .testTag("settings_update_notification_dot")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Hero + Quick Actions (Two-pane on wide screens)
                item {
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.weight(1.25f)) {
                                OpenFilesHeroCard(isDark, a11y.reduceTransparency, onOpenSingleFile, onOpenMultipleFiles)
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                QuickStartButtons(
                                    onNewDocument = onNewDocument,
                                    onNewTextFile = onNewTextFile,
                                    onPickImagesForPdf = onPickImagesForPdf
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            OpenFilesHeroCard(isDark, a11y.reduceTransparency, onOpenSingleFile, onOpenMultipleFiles)
                            QuickStartButtons(
                                onNewDocument = onNewDocument,
                                onNewTextFile = onNewTextFile,
                                onPickImagesForPdf = onPickImagesForPdf
                            )
                        }
                    }
                }

                // Pinned Quick Tools (visible when user holds to pin any tool in Tools tab)
                if (pinnedTools.isNotEmpty()) {
                    item {
                        PinnedQuickToolsStrip(
                            tools = pinnedTools,
                            isDark = isDark,
                            reduceTransparency = a11y.reduceTransparency,
                            onOpenTool = onOpenPinnedTool,
                            onUnpinTool = { tool ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTogglePinTool(tool.id, tool.title)
                            }
                        )
                    }
                }

                // All Device Documents Section (Quick Tools moved to Tools page)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (storagePermissionGranted) "All Documents (${deviceDocuments.size})" else "Device Documents",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (storagePermissionGranted) {
                                Box {
                                    IconButton(
                                        onClick = { showSortMenu = true },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("home_sort_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Sort,
                                            contentDescription = "Sort documents (${settings.homeSortField.label})",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showSortMenu,
                                        onDismissRequest = { showSortMenu = false }
                                    ) {
                                        HomeSortField.entries.forEach { field ->
                                            val isSelectedField = settings.homeSortField == field
                                            DropdownMenuItem(
                                                text = { Text(field.label) },
                                                leadingIcon = {
                                                    if (isSelectedField) {
                                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                    }
                                                },
                                                onClick = {
                                                    showSortMenu = false
                                                    val defaultAsc = if (field == settings.homeSortField) {
                                                        !settings.homeSortAscending
                                                    } else {
                                                        field == HomeSortField.NAME || field == HomeSortField.TYPE
                                                    }
                                                    onChangeHomeSort(field, defaultAsc)
                                                }
                                            )
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text(if (settings.homeSortAscending) "Order: Ascending" else "Order: Descending") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (settings.homeSortAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                showSortMenu = false
                                                onChangeHomeSort(settings.homeSortField, !settings.homeSortAscending)
                                            }
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        if (isSelectionMode) {
                                            explicitSelectionMode = false
                                            selectedDocIds = emptySet()
                                        } else {
                                            explicitSelectionMode = true
                                        }
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_multiselect_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (isSelectionMode) Icons.Default.CheckBox else Icons.Outlined.CheckBox,
                                        contentDescription = if (isSelectionMode) "Exit multi-select" else "Select multiple files",
                                        tint = if (isSelectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground
                                    )
                                }
                                IconButton(
                                    onClick = onToggleDocViewMode,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_doc_view_mode_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (settings.homeDocViewMode == HomeDocViewMode.GRID) {
                                            Icons.AutoMirrored.Filled.ViewList
                                        } else {
                                            Icons.Default.GridView
                                        },
                                        contentDescription = if (settings.homeDocViewMode == HomeDocViewMode.GRID) {
                                            "Switch to list view"
                                        } else {
                                            "Switch to grid view"
                                        },
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                                IconButton(
                                    onClick = onRefreshDocuments,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = "Rescan device documents",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }
                }

                if (!storagePermissionGranted) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    isDark = isDark,
                                    reduceTransparency = a11y.reduceTransparency,
                                    cornerRadius = 22.dp,
                                    tintColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "Allow Device Storage Access",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Grant storage permission so Paperly can find and list all PDF, DOCX, XLSX, CSV, PPT, PPTX, TXT, MD, JSON, and HTML documents on your phone.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onRequestStoragePermission,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_grant_storage_button")
                                ) {
                                    Text("Allow Storage Permission")
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = docSearchQuery,
                                onValueChange = onDocSearchChange,
                                placeholder = { Text("Search documents by name or folder...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DocumentFilterCategory.entries.forEach { cat ->
                                    FilterChip(
                                        selected = docFilterCategory == cat,
                                        onClick = { onSelectDocFilter(cat) },
                                        label = { Text(cat.label) }
                                    )
                                }
                            }
                        }
                    }

                    if (isScanningDocs) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(12.dp))
                                Text("Scanning device storage...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else if (filteredDocs.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassSurface(
                                        isDark = isDark,
                                        reduceTransparency = a11y.reduceTransparency,
                                        cornerRadius = 20.dp
                                    )
                            ) {
                                EmptyStateView(
                                    icon = Icons.Default.FolderOpen,
                                    title = if (docFilterCategory == DocumentFilterCategory.STARRED) {
                                        "No starred documents yet"
                                    } else {
                                        "No matching documents found"
                                    },
                                    subtitle = if (docFilterCategory == DocumentFilterCategory.STARRED) {
                                        "Tap the star icon on any document to pin it to your favourites."
                                    } else {
                                        "Try another filter or open any document directly using Open File above."
                                    }
                                )
                            }
                        }
                    } else if (settings.homeDocViewMode == HomeDocViewMode.GRID) {
                        val gridRows = filteredDocs.chunked(gridCols)
                        itemsIndexed(
                            items = gridRows,
                            key = { _, rowDocs -> "grid_${rowDocs.joinToString("_") { it.id }}" }
                        ) { _, rowDocs ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowDocs.forEach { doc ->
                                    val isSelected = doc.id in activeSelectedIds
                                    val isFavorite = doc.id in favoriteDocIds
                                    DeviceDocumentGridCard(
                                        doc = doc,
                                        pageCountState = docPageCounts[doc.id],
                                        isFavorite = isFavorite,
                                        isSelected = isSelected,
                                        isSelectionMode = isSelectionMode,
                                        isDark = isDark,
                                        reduceTransparency = a11y.reduceTransparency,
                                        onClick = {
                                            if (isSelectionMode) {
                                                selectedDocIds = if (isSelected) {
                                                    selectedDocIds - doc.id
                                                } else {
                                                    selectedDocIds + doc.id
                                                }
                                            } else {
                                                onOpenDeviceDocument(doc)
                                            }
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (isSelectionMode) {
                                                selectedDocIds = if (isSelected) {
                                                    selectedDocIds - doc.id
                                                } else {
                                                    selectedDocIds + doc.id
                                                }
                                            } else {
                                                onOpenDeviceFileOptions(doc)
                                            }
                                        },
                                        onToggleFavorite = { onToggleFavoriteDocument(doc) },
                                        onMoreClick = { onOpenDeviceFileOptions(doc) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(gridCols - rowDocs.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(filteredDocs, key = { it.id }) { doc ->
                            val isSelected = doc.id in activeSelectedIds
                            val isFavorite = doc.id in favoriteDocIds
                            DeviceDocumentCard(
                                doc = doc,
                                pageCountState = docPageCounts[doc.id],
                                isFavorite = isFavorite,
                                isSelected = isSelected,
                                isSelectionMode = isSelectionMode,
                                isDark = isDark,
                                reduceTransparency = a11y.reduceTransparency,
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedDocIds = if (isSelected) {
                                            selectedDocIds - doc.id
                                        } else {
                                            selectedDocIds + doc.id
                                        }
                                    } else {
                                        onOpenDeviceDocument(doc)
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (isSelectionMode) {
                                        selectedDocIds = if (isSelected) {
                                            selectedDocIds - doc.id
                                        } else {
                                            selectedDocIds + doc.id
                                        }
                                    } else {
                                        onOpenDeviceFileOptions(doc)
                                    }
                                },
                                onToggleFavorite = { onToggleFavoriteDocument(doc) },
                                onMoreClick = { onOpenDeviceFileOptions(doc) }
                            )
                        }
                    }
                }

                // Recent Files Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("Recent files", style = MaterialTheme.typography.headlineSmall)
                        }
                        if (recentFiles.isNotEmpty()) {
                            TextButton(onClick = onClearRecents) {
                                Text("Clear")
                            }
                        }
                    }
                }

                if (recentFiles.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    isDark = isDark,
                                    reduceTransparency = a11y.reduceTransparency,
                                    cornerRadius = 20.dp
                                )
                        ) {
                            EmptyStateView(
                                icon = Icons.Default.FolderOpen,
                                title = "No recent files yet",
                                subtitle = "Open a PDF, Word doc, spreadsheet, presentation, code file, or image. File contents never leave your device."
                            )
                        }
                    }
                } else {
                    items(recentFiles, key = { it.id }) { item ->
                        RecentFileCard(
                            item = item,
                            pageCountState = docPageCounts[MainViewModel.recentPageCountKey(item)],
                            isDark = isDark,
                            reduceTransparency = a11y.reduceTransparency,
                            onClick = { onOpenRecent(item) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onOpenRecentFileOptions(item)
                            },
                            onMoreClick = { onOpenRecentFileOptions(item) }
                        )
                    }
                }

                // Privacy footer badge
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                isDark = isDark,
                                reduceTransparency = a11y.reduceTransparency,
                                cornerRadius = 16.dp,
                                elevation = 2.dp
                            )
                    ) {
                        Text(
                            text = "100% on-device processing • Zero cloud uploads • Hold any file for options or use the checkbox to multi-select",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // Circle Liquid Glass Scroll-to-Top Floating Up Arrow Button (visible once 5+ docs scrolled)
            AnimatedVisibility(
                visible = showScrollToTop,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 18.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.dp)
                        .liquidGlassSurface(
                            isDark = isDark,
                            reduceTransparency = a11y.reduceTransparency,
                            cornerRadius = 99.dp,
                            tintColor = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.24f else 0.16f),
                            elevation = 10.dp
                        )
                        .clickable {
                            coroutineScope.launch {
                                listState.animateScrollToItem(0)
                            }
                        }
                        .minimumInteractiveComponentSize()
                        .testTag("home_scroll_to_top_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowUpward,
                        contentDescription = "Scroll back to top",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
    }

    if (showPermanentDeleteDialog && selectedDocs.isNotEmpty()) {
        FileDeleteConfirmDialog(
            fileNames = selectedDocs.map { it.name },
            onConfirmDelete = {
                val toDelete = selectedDocs
                showPermanentDeleteDialog = false
                onDeleteSelectedDocuments(toDelete) {
                    explicitSelectionMode = false
                    selectedDocIds = emptySet()
                }
            },
            onDismiss = { showPermanentDeleteDialog = false }
        )
    }
}

@Composable
private fun SelectionActionBottomBar(
    selectedCount: Int,
    allFilteredSelected: Boolean,
    canMergePdfs: Boolean,
    canCompress: Boolean,
    allSelectedStarred: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onToggleSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onShareSelected: () -> Unit,
    onMergeSelected: () -> Unit,
    onCompressSelected: () -> Unit,
    onStarSelected: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Surface(
        color = glassBarContainerColor(isDark, reduceTransparency),
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = glassBarHairlineColor(isDark))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onClearSelection,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_selection_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close multi-select")
                    }
                    Text(
                        text = "$selectedCount selected",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(
                    onClick = onToggleSelectAll,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_select_all_button")
                ) {
                    Icon(
                        Icons.Default.SelectAll,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (allFilteredSelected) "Deselect all" else "Select all")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onShareSelected,
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_share_selected_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Share")
                }
                OutlinedButton(
                    onClick = onMergeSelected,
                    enabled = canMergePdfs,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_merge_selected_button")
                ) {
                    Icon(Icons.Default.CallMerge, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Merge")
                }
                OutlinedButton(
                    onClick = onCompressSelected,
                    enabled = canCompress,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_compress_selected_button")
                ) {
                    Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Compress")
                }
                OutlinedButton(
                    onClick = onStarSelected,
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_star_selected_button")
                ) {
                    Icon(
                        if (allSelectedStarred) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(if (allSelectedStarred) "Unstar" else "Star")
                }
                Button(
                    onClick = onDeleteSelected,
                    enabled = selectedCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_delete_selected_button")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Delete")
                }
            }
        }
    }
}

@Composable
private fun HomeBottomScanBar(
    isDark: Boolean,
    reduceTransparency: Boolean,
    onOpenFiles: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenTools: () -> Unit
) {
    Surface(
        color = glassBarContainerColor(isDark, reduceTransparency),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = glassBarHairlineColor(isDark))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Tab: Files
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenFiles)
                        .minimumInteractiveComponentSize()
                        .padding(vertical = 4.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(99.dp)
                    ) {
                        Icon(
                            Icons.Default.Home,
                            contentDescription = "Files",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).size(20.dp)
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Files",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Centered Large Scan CTA
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(24.dp),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .height(52.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onOpenScanner)
                        .minimumInteractiveComponentSize()
                        .testTag("home_scan_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.DocumentScanner,
                            contentDescription = "Scan document",
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Scan",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Right Tab: Tools
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenTools)
                        .minimumInteractiveComponentSize()
                        .padding(vertical = 4.dp)
                        .testTag("home_tools_tab")
                ) {
                    Icon(
                        Icons.Default.SwapHoriz,
                        contentDescription = "Tools",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).size(20.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Tools",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OpenFilesHeroCard(
    isDark: Boolean,
    reduceTransparency: Boolean,
    onOpenSingle: () -> Unit,
    onOpenMultiple: () -> Unit
) {
    val borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val gradStart = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    val gradEnd = Color.Transparent

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                cornerRadius = 28.dp,
                elevation = 8.dp
            )
            .drawBehind {
                drawRoundRect(
                    color = borderColor,
                    cornerRadius = CornerRadius(28.dp.toPx(), 28.dp.toPx()),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                    )
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(gradStart, gradEnd)))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.FileOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Text(
                "Open any document",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "PDF, DOCX, XLSX, CSV, PPT, PPTX, TXT, MD, JSON, HTML & Images",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenSingle,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("home_open_single_button")
                ) {
                    Text("Open File")
                }
                OutlinedButton(
                    onClick = onOpenMultiple,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("home_open_multiple_button")
                ) {
                    Text("Open Multiple")
                }
            }
        }
    }
}

@Composable
private fun QuickStartButtons(
    onNewDocument: () -> Unit,
    onNewTextFile: () -> Unit,
    onPickImagesForPdf: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FilledTonalButton(
            onClick = onNewDocument,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("home_new_document_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("New Doc", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(
            onClick = onNewTextFile,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("home_new_text_button")
        ) {
            Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("New Text", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    OutlinedButton(
        onClick = onPickImagesForPdf,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("home_images_to_pdf_button")
    ) {
        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Images to PDF")
    }
}



private fun formatPageCountSuffix(pageCountState: DocumentPageCountState?): String {
    if (pageCountState == null) return ""
    return when {
        pageCountState.isLocked -> " • Locked"
        pageCountState.pageCount != null && pageCountState.pageCount > 0 -> {
            val n = pageCountState.pageCount
            if (n == 1) " • 1 page" else " • $n pages"
        }
        else -> ""
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentFileCard(
    item: RecentFileItem,
    pageCountState: DocumentPageCountState?,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val countSuffix = formatPageCountSuffix(pageCountState)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                cornerRadius = 18.dp,
                elevation = 4.dp
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DocumentTypeIcon(
                docType = item.docType,
                isDark = isDark,
                modifier = Modifier.size(44.dp),
                fileName = item.name
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${item.docType.label} • ${FileHelperService.formatBytes(item.sizeBytes)}$countSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("recent_more_${item.name}")
            ) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "More options for ${item.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeviceDocumentCard(
    doc: DeviceDocumentItem,
    pageCountState: DocumentPageCountState?,
    isFavorite: Boolean,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoreClick: () -> Unit
) {
    val selectedTint = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else null
    val countSuffix = formatPageCountSuffix(pageCountState)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                cornerRadius = 18.dp,
                tintColor = selectedTint,
                elevation = if (isSelected) 8.dp else 4.dp
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Selected" else "Not selected",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
            DocumentTypeIcon(
                docType = doc.docType,
                isDark = isDark,
                modifier = Modifier.size(46.dp),
                fileName = doc.name
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = doc.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Text(
                    "${doc.folderName} • ${FileHelperService.formatBytes(doc.sizeBytes)}$countSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("doc_star_${doc.name}")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Default.StarBorder,
                    contentDescription = if (isFavorite) "Remove ${doc.name} from favourites" else "Add ${doc.name} to favourites",
                    tint = if (isFavorite) Color(0xFFE09112) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("doc_more_${doc.name}")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "More options for ${doc.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeviceDocumentGridCard(
    doc: DeviceDocumentItem,
    pageCountState: DocumentPageCountState?,
    isFavorite: Boolean,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedTint = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else null
    val countSuffix = formatPageCountSuffix(pageCountState)

    Box(
        modifier = modifier
            .liquidGlassSurface(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                cornerRadius = 18.dp,
                tintColor = selectedTint,
                elevation = if (isSelected) 8.dp else 4.dp
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .minimumInteractiveComponentSize()
            .testTag("doc_grid_card_${doc.name}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSelectionMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (isSelected) "Selected" else "Not selected",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Text(
                            text = doc.docType.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Default.StarBorder,
                            contentDescription = if (isFavorite) "Remove from favourites" else "Add to favourites",
                            tint = if (isFavorite) Color(0xFFE09112) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoreClick,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("doc_grid_more_${doc.name}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More options for ${doc.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                DocumentTypeIcon(
                    docType = doc.docType,
                    isDark = isDark,
                    modifier = Modifier.size(54.dp),
                    fileName = doc.name
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = doc.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${doc.folderName} • ${FileHelperService.formatBytes(doc.sizeBytes)}$countSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedQuickToolsStrip(
    tools: List<QuickToolItem>,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onOpenTool: (String) -> Unit,
    onUnpinTool: (QuickToolItem) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Default.PushPin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Pinned Tools",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = "Hold to unpin",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            tools.forEach { tool ->
                Box(
                    modifier = Modifier
                        .liquidGlassSurface(
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            cornerRadius = 16.dp,
                            tintColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            elevation = 4.dp
                        )
                        .combinedClickable(
                            onClick = { onOpenTool(tool.id) },
                            onLongClick = { onUnpinTool(tool) }
                        )
                        .minimumInteractiveComponentSize()
                        .testTag("home_pinned_tool_${tool.id.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    tool.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = tool.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

