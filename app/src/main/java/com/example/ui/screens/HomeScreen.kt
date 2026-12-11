package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.service.DocumentFilterEngine
import com.example.service.FileHelperService
import com.example.service.FilterChipSpec
import com.example.service.HomeBubbleVisitState
import com.example.ui.components.DocumentTypeIcon
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FileDeleteConfirmDialog
import com.example.ui.components.GlassFadeEdgeDirection
import com.example.ui.components.GlassHeaderMetrics
import com.example.ui.components.GradientGlassOverlayBackdrop
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.NewUpdateSpeechBubble
import com.example.ui.components.PaperlyLogo
import com.example.ui.components.PaperlyWordmark
import com.example.ui.components.QuickToolItem
import com.example.ui.components.QuickToolsCatalog
import com.example.ui.components.UpdateBubbleLayoutCalculator
import com.example.ui.components.UpdateNotificationDot
import com.example.ui.components.UpdatePalette
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.liquidGlassSurface
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.ui.components.rememberUpdatePalette
import com.example.ui.responsive.HomeHeaderLayoutMode
import com.example.ui.responsive.ResponsiveLayoutRules
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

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
    onNewPresentation: () -> Unit = {},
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
    showUpdateBubble: Boolean = false,
    onOpenSettingsFromBubble: () -> Unit = {},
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
    var selectedDocIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showPermanentDeleteDialog by remember { mutableStateOf(false) }

    val availableIds = remember(deviceDocuments) { deviceDocuments.map { it.id }.toSet() }
    val activeSelectedIds = remember(selectedDocIds, availableIds) { selectedDocIds.intersect(availableIds) }
    val isSelectionMode = activeSelectedIds.isNotEmpty()
    val selectedDocs = remember(deviceDocuments, activeSelectedIds) {
        deviceDocuments.filter { it.id in activeSelectedIds }
    }

    val dynamicFilterState = remember(
        deviceDocuments,
        favoriteDocIds,
        docSearchQuery,
        docFilterCategory
    ) {
        DocumentFilterEngine.computeDynamicFilterState(
            docs = deviceDocuments,
            favoriteIds = favoriteDocIds,
            searchQuery = docSearchQuery,
            selectedCategory = docFilterCategory
        )
    }
    val effectiveFilterCategory = dynamicFilterState.effectiveCategory

    LaunchedEffect(effectiveFilterCategory, docFilterCategory) {
        if (effectiveFilterCategory != docFilterCategory && !isScanningDocs) {
            onSelectDocFilter(effectiveFilterCategory)
        }
    }

    val filteredDocs = remember(
        deviceDocuments,
        favoriteDocIds,
        effectiveFilterCategory,
        docSearchQuery,
        settings.homeSortField,
        settings.homeSortAscending
    ) {
        val base = deviceDocuments.filter { doc ->
            DocumentFilterEngine.matchesCategory(doc, effectiveFilterCategory, favoriteDocIds) &&
                DocumentFilterEngine.matchesSearchQuery(doc, docSearchQuery)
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
    val updatePalette = rememberUpdatePalette(
        isDark = isDark,
        reduceTransparency = a11y.reduceTransparency,
        matchWallpaperColors = settings.matchWallpaperUpdateColors
    )

    BackHandler(enabled = isSelectionMode) {
        selectedDocIds = emptySet()
    }

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion,
        subtle = true
    ) {
        val density = LocalDensity.current
        var overlayLayoutCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        var gearLayoutCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        val bubbleOverlayBridge = remember { HomeBubbleOverlayBridge() }
        var headerBodyHeightPx by remember { mutableIntStateOf(0) }
        var bottomBarBodyHeightPx by remember { mutableIntStateOf(0) }
        var bottomOverlayTopYPx by remember { mutableFloatStateOf(0f) }

        val gearRectInOverlay: Rect? = remember(overlayLayoutCoords, gearLayoutCoords) {
            val root = overlayLayoutCoords
            val gear = gearLayoutCoords
            if (root != null && gear != null && root.isAttached && gear.isAttached) {
                val topLeft = root.localPositionOf(gear, Offset.Zero)
                Rect(topLeft, Size(gear.size.width.toFloat(), gear.size.height.toFloat()))
            } else {
                null
            }
        }
        bubbleOverlayBridge.gearRectProvider = { gearRectInOverlay }

        val hairlineThresholdPx = with(density) { GlassHeaderMetrics.SCROLL_HAIRLINE_THRESHOLD_DP.dp.toPx() }
        val bubbleScrollHideThresholdPx = with(density) { 48.dp.toPx() }
        val isScrolledPastHeaderThreshold by remember(listState, hairlineThresholdPx) {
            derivedStateOf {
                listState.firstVisibleItemIndex > 0 ||
                    listState.firstVisibleItemScrollOffset > hairlineThresholdPx
            }
        }
        val canShowBottomHairline by remember(listState) {
            derivedStateOf { listState.canScrollForward }
        }
        val isHeaderVisibleAtTop by remember(listState, bubbleScrollHideThresholdPx) {
            derivedStateOf {
                listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset < bubbleScrollHideThresholdPx
            }
        }

        val backdropLayer = if (!a11y.disableBackdropBlur && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            rememberGraphicsLayer()
        } else {
            null
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    overlayLayoutCoords = coords
                }
                .pointerInput(bubbleOverlayBridge) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (!bubbleOverlayBridge.isVisible) continue
                            val downChange = event.changes.firstOrNull { it.changedToDownIgnoreConsumed() }
                            if (downChange != null) {
                                val pos = downChange.position
                                val insideBubble = bubbleOverlayBridge.bubbleRect?.contains(pos) == true
                                val insideGear = bubbleOverlayBridge.gearRectProvider()?.contains(pos) == true
                                if (!insideBubble && !insideGear) {
                                    bubbleOverlayBridge.onOutsideTap()
                                }
                            }
                        }
                    }
                }
        ) {
            val isWide = maxWidth >= 720.dp
            val isTablet = maxWidth >= 600.dp
            val isLandscapeCompact = maxHeight < 480.dp && maxWidth > maxHeight
            val gridCols = if (isWide) 3 else 2

            val topSafeInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
            val topSafeInsetDp = topSafeInsets.asPaddingValues().calculateTopPadding()
            val topSafeInsetPx = topSafeInsets.getTop(density).toFloat()
            val topGapDp = GlassHeaderMetrics.compactTopGapDp(
                isTablet = isTablet,
                isLandscapeCompact = isLandscapeCompact
            )
            val fadeEdgeHeightDp = GlassHeaderMetrics.FADE_EDGE_HEIGHT_DP.dp
            val headerContentTopPaddingDp = if (headerBodyHeightPx > 0) {
                with(density) { headerBodyHeightPx.toDp() } + 14.dp
            } else {
                topSafeInsetDp + topGapDp + 62.dp + 14.dp
            }
            val bottomBarContentPaddingDp = if (bottomBarBodyHeightPx > 0) {
                with(density) { bottomBarBodyHeightPx.toDp() } + 14.dp
            } else {
                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 84.dp
            }

            val pinnedTools = remember(pinnedQuickToolIds) {
                pinnedQuickToolIds.mapNotNull { QuickToolsCatalog.findById(it) }
            }
            val docItemsStartIndex = if (pinnedTools.isNotEmpty()) 4 else 3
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

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (backdropLayer != null) {
                            Modifier.drawWithContent {
                                backdropLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(backdropLayer)
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = headerContentTopPaddingDp,
                        bottom = bottomBarContentPaddingDp
                    ),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {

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
                                    onNewPresentation = onNewPresentation,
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
                                onNewPresentation = onNewPresentation,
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

                // All Device Documents Section (Responsive Header: never clips Grid/List or overlaps count)
                item {
                    AdaptiveDocumentsHeader(
                        storagePermissionGranted = storagePermissionGranted,
                        documentCount = deviceDocuments.size,
                        homeDocViewMode = settings.homeDocViewMode,
                        homeSortField = settings.homeSortField,
                        homeSortAscending = settings.homeSortAscending,
                        showSortMenu = showSortMenu,
                        onShowSortMenuChange = { showSortMenu = it },
                        onChangeHomeSort = onChangeHomeSort,
                        onToggleDocViewMode = onToggleDocViewMode,
                        onRefreshDocuments = onRefreshDocuments
                    )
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
                                    Text("Allow Storage Permission", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                placeholder = {
                                    Text(
                                        "Search documents by name or folder...",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (dynamicFilterState.visible) {
                                DynamicFilterChipsBar(
                                    chips = dynamicFilterState.chips,
                                    selectedCategory = effectiveFilterCategory,
                                    hasSearchQuery = docSearchQuery.isNotBlank(),
                                    onSelectCategory = onSelectDocFilter
                                )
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
                                            selectedDocIds = if (isSelected) {
                                                selectedDocIds - doc.id
                                            } else {
                                                selectedDocIds + doc.id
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
                                    selectedDocIds = if (isSelected) {
                                        selectedDocIds - doc.id
                                    } else {
                                        selectedDocIds + doc.id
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
                            modifier = Modifier.weight(1f).padding(end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Recent files",
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (recentFiles.isNotEmpty()) {
                            TextButton(
                                onClick = onClearRecents,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Clear", maxLines = 1, softWrap = false)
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
                            text = "100% on-device processing • Zero cloud uploads • Hold files to multi-select or tap ⋮ for options",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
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
                    .padding(end = 18.dp, bottom = bottomBarContentPaddingDp + 4.dp)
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

            // Pinned Compact Header Overlay with Real Backdrop Blur + Gradient Bottom Fade
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
            ) {
                GradientGlassOverlayBackdrop(
                    isDark = isDark,
                    a11y = a11y,
                    backdropLayer = backdropLayer,
                    fadeDirection = GlassFadeEdgeDirection.BOTTOM,
                    fadeHeight = fadeEdgeHeightDp,
                    backdropOffsetYPx = 0f,
                    showHairline = isScrolledPastHeaderThreshold,
                    modifier = Modifier.matchParentSize()
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { headerBodyHeightPx = it.height }
                            .windowInsetsPadding(
                                topSafeInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                            )
                            .padding(
                                top = topGapDp,
                                start = GlassHeaderMetrics.HEADER_HORIZONTAL_PADDING_DP.dp,
                                end = GlassHeaderMetrics.HEADER_HORIZONTAL_PADDING_DP.dp,
                                bottom = GlassHeaderMetrics.HEADER_VERTICAL_PADDING_DP.dp
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = GlassHeaderMetrics.HEADER_VERTICAL_PADDING_DP.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PaperlyLogo(size = 48.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    PaperlyWordmark(fontSize = 24.sp)
                                    Text(
                                        text = "Every document, made simple.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = onCycleTheme,
                                    modifier = Modifier
                                        .size(48.dp)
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
                                        .size(48.dp)
                                        .minimumInteractiveComponentSize()
                                        .onGloballyPositioned { gearCoords ->
                                            gearLayoutCoords = gearCoords
                                        }
                                        .testTag("home_settings_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.Settings,
                                            contentDescription = if (showSettingsUpdateDot) {
                                                "Settings, new update available"
                                            } else {
                                                "Settings"
                                            },
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                        if (showSettingsUpdateDot) {
                                            UpdateNotificationDot(
                                                fillColor = updatePalette.dotColor,
                                                ringColor = updatePalette.dotRingColor,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .testTag("settings_update_notification_dot")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.fillMaxWidth().height(fadeEdgeHeightDp))
                }
            }

            // Pinned Bottom Bar Overlay with matching Translucent Fade-Glass Top Edge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        val root = overlayLayoutCoords
                        if (root != null && root.isAttached && coords.isAttached) {
                            bottomOverlayTopYPx = root.localPositionOf(coords, Offset.Zero).y
                        }
                    }
            ) {
                GradientGlassOverlayBackdrop(
                    isDark = isDark,
                    a11y = a11y,
                    backdropLayer = backdropLayer,
                    fadeDirection = GlassFadeEdgeDirection.TOP,
                    fadeHeight = fadeEdgeHeightDp,
                    backdropOffsetYPx = bottomOverlayTopYPx,
                    showHairline = canShowBottomHairline,
                    modifier = Modifier.matchParentSize()
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.fillMaxWidth().height(fadeEdgeHeightDp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { bottomBarBodyHeightPx = it.height }
                    ) {
                        if (isSelectionMode) {
                            val allSelectedStarred = selectedDocs.isNotEmpty() && selectedDocs.all { it.id in favoriteDocIds }
                            SelectionActionBottomBar(
                                selectedCount = selectedDocs.size,
                                allFilteredSelected = filteredDocs.isNotEmpty() && filteredDocs.all { it.id in activeSelectedIds },
                                canMergePdfs = selectedDocs.count { it.docType == DocType.PDF } >= 2,
                                canCompress = selectedDocs.any { it.docType == DocType.PDF || it.docType == DocType.IMAGE },
                                allSelectedStarred = allSelectedStarred,
                                onToggleSelectAll = {
                                    selectedDocIds = if (filteredDocs.isNotEmpty() && filteredDocs.all { it.id in activeSelectedIds }) {
                                        emptySet()
                                    } else {
                                        filteredDocs.map { it.id }.toSet()
                                    }
                                },
                                onClearSelection = {
                                    selectedDocIds = emptySet()
                                },
                                onShareSelected = {
                                    onShareSelectedDocuments(selectedDocs)
                                    selectedDocIds = emptySet()
                                },
                                onMergeSelected = {
                                    onMergeSelectedDocuments(selectedDocs)
                                    selectedDocIds = emptySet()
                                },
                                onCompressSelected = {
                                    onCompressSelectedDocuments(selectedDocs)
                                    selectedDocIds = emptySet()
                                },
                                onStarSelected = {
                                    onStarSelectedDocuments(selectedDocs, !allSelectedStarred)
                                },
                                onDeleteSelected = { showPermanentDeleteDialog = true }
                            )
                        } else {
                            HomeBottomScanBar(
                                onOpenFiles = onOpenSingleFile,
                                onOpenScanner = onOpenScanner,
                                onOpenTools = onOpenToolsHub
                            )
                        }
                    }
                }
            }

            HomeUpdateBubbleHost(
                bubbleEligible = showUpdateBubble,
                isHeaderVisibleAtTopProvider = { isHeaderVisibleAtTop },
                overlayLayoutCoordsProvider = { overlayLayoutCoords },
                gearRectProvider = { gearRectInOverlay },
                containerWidthPx = this@BoxWithConstraints.constraints.maxWidth.toFloat(),
                topSafeInsetPx = topSafeInsetPx,
                isDark = isDark,
                reduceTransparency = a11y.reduceTransparency,
                reduceMotion = a11y.reduceMotion,
                palette = updatePalette,
                bridge = bubbleOverlayBridge,
                onOpenSettingsFromBubble = onOpenSettingsFromBubble
            )
        }
    }

    if (showPermanentDeleteDialog && selectedDocs.isNotEmpty()) {
        FileDeleteConfirmDialog(
            fileNames = selectedDocs.map { it.name },
            onConfirmDelete = {
                val toDelete = selectedDocs
                showPermanentDeleteDialog = false
                onDeleteSelectedDocuments(toDelete) {
                    selectedDocIds = emptySet()
                }
            },
            onDismiss = { showPermanentDeleteDialog = false }
        )
    }
}

private class HomeBubbleOverlayBridge {
    var isVisible: Boolean = false
    var bubbleRect: Rect? = null
    var gearRectProvider: () -> Rect? = { null }
    var onOutsideTap: () -> Unit = {}
}

@Composable
private fun HomeUpdateBubbleHost(
    bubbleEligible: Boolean,
    isHeaderVisibleAtTopProvider: () -> Boolean,
    overlayLayoutCoordsProvider: () -> LayoutCoordinates?,
    gearRectProvider: () -> Rect?,
    containerWidthPx: Float,
    topSafeInsetPx: Float,
    isDark: Boolean,
    reduceTransparency: Boolean,
    reduceMotion: Boolean,
    palette: UpdatePalette,
    bridge: HomeBubbleOverlayBridge,
    onOpenSettingsFromBubble: () -> Unit
) {
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var visitState by remember {
        mutableStateOf(
            HomeBubbleVisitState(
                isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            )
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    visitState = visitState.onResume()
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    visitState = visitState.onPauseOrStop()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val gearRect = gearRectProvider()
    val isHeaderVisibleAtTop = isHeaderVisibleAtTopProvider()
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val canDisplayBubbleNow = visitState.isVisible(
        bubbleEligible = bubbleEligible,
        hostReady = gearRect != null,
        isHeaderVisibleAtTop = isHeaderVisibleAtTop,
        isKeyboardVisible = imeVisible
    )

    bridge.isVisible = canDisplayBubbleNow
    bridge.onOutsideTap = {
        visitState = visitState.dismissForCurrentVisit()
    }

    LaunchedEffect(canDisplayBubbleNow) {
        if (!canDisplayBubbleNow) {
            bridge.bubbleRect = null
        }
    }

    LaunchedEffect(canDisplayBubbleNow, visitState.visitToken) {
        if (canDisplayBubbleNow) {
            delay(10_000L)
            visitState = visitState.dismissForCurrentVisit()
        }
    }

    val bubbleSafeTopPx = topSafeInsetPx + with(density) { 4.dp.toPx() }
    val bubbleIconVisualInsetPx = with(density) { 12.dp.toPx() }
    val bubbleGapPx = with(density) { 4.dp.toPx() }
    val estimatedBubbleHeightPx = with(density) { 36.dp.toPx() }
    val bubblePointsUpEstimate = if (gearRect != null) {
        ((gearRect.top + bubbleIconVisualInsetPx) - bubbleGapPx - bubbleSafeTopPx) < estimatedBubbleHeightPx
    } else {
        false
    }

    var dragOffsetX by remember(visitState.visitToken, canDisplayBubbleNow) { mutableFloatStateOf(0f) }
    var dragOffsetY by remember(visitState.visitToken, canDisplayBubbleNow) { mutableFloatStateOf(0f) }
    val swipeDismissThresholdPx = with(density) { 28.dp.toPx() }

    AnimatedVisibility(
        visible = canDisplayBubbleNow,
        enter = if (reduceMotion) {
            fadeIn(tween(200))
        } else {
            fadeIn(tween(200)) + scaleIn(
                animationSpec = tween(200),
                initialScale = 0.88f,
                transformOrigin = TransformOrigin(0.85f, if (bubblePointsUpEstimate) 0f else 1f)
            )
        },
        exit = fadeOut(tween(150)),
        modifier = Modifier.fillMaxSize()
    ) {
        val rect = gearRectProvider()
        if (rect != null) {
            val edgeMarginPx = with(density) { 12.dp.toPx() }
            val cornerRadiusPx = with(density) { 16.dp.toPx() }
            val tailWidthPx = with(density) { 12.dp.toPx() }
            val gearCenterX = (rect.left + rect.right) / 2f
            val gearVisualTop = rect.top + bubbleIconVisualInsetPx
            val gearVisualBottom = rect.bottom - bubbleIconVisualInsetPx

            var tailCenterXInBubble by remember {
                mutableFloatStateOf(with(density) { 82.dp.toPx() })
            }
            var bubblePointsUp by remember(bubblePointsUpEstimate) {
                mutableStateOf(bubblePointsUpEstimate)
            }

            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    NewUpdateSpeechBubble(
                        tailCenterXPx = tailCenterXInBubble,
                        isDark = isDark,
                        reduceTransparency = reduceTransparency,
                        pointUp = bubblePointsUp,
                        palette = palette,
                        onClick = {
                            visitState = visitState.dismissForCurrentVisit()
                            onOpenSettingsFromBubble()
                        },
                        modifier = Modifier
                            .graphicsLayer {
                                translationX = dragOffsetX
                                translationY = dragOffsetY
                            }
                            .pointerInput(visitState.visitToken) {
                                detectDragGestures(
                                    onDragEnd = {
                                        if (hypot(dragOffsetX, dragOffsetY) >= swipeDismissThresholdPx) {
                                            visitState = visitState.dismissForCurrentVisit()
                                        } else {
                                            dragOffsetX = 0f
                                            dragOffsetY = 0f
                                        }
                                    },
                                    onDragCancel = {
                                        dragOffsetX = 0f
                                        dragOffsetY = 0f
                                    }
                                ) { change, dragAmount ->
                                    change.consume()
                                    dragOffsetX += dragAmount.x
                                    dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-120f, 36f)
                                    if (hypot(dragOffsetX, dragOffsetY) >= swipeDismissThresholdPx) {
                                        visitState = visitState.dismissForCurrentVisit()
                                    }
                                }
                            }
                            .onGloballyPositioned { bCoords ->
                                val root = overlayLayoutCoordsProvider()
                                if (root != null && root.isAttached && bCoords.isAttached) {
                                    val tl = root.localPositionOf(bCoords, Offset.Zero)
                                    val bWidth = bCoords.size.width.toFloat()
                                    val bHeight = bCoords.size.height.toFloat()
                                    bridge.bubbleRect = Rect(tl, Size(bWidth, bHeight))
                                    val placement = UpdateBubbleLayoutCalculator.computePlacement(
                                        containerWidthPx = containerWidthPx,
                                        gearCenterXPx = gearCenterX,
                                        gearIconVisualTopPx = gearVisualTop,
                                        bubbleWidthPx = bWidth,
                                        bubbleHeightPx = bHeight,
                                        edgeMarginPx = edgeMarginPx,
                                        safeTopMarginPx = bubbleSafeTopPx,
                                        gapAboveIconPx = bubbleGapPx,
                                        cornerRadiusPx = cornerRadiusPx,
                                        tailWidthPx = tailWidthPx,
                                        gearIconVisualBottomPx = gearVisualBottom,
                                        allowBelowFallback = true
                                    )
                                    if (abs(tailCenterXInBubble - placement.tailCenterXInBubblePx) > 0.5f) {
                                        tailCenterXInBubble = placement.tailCenterXInBubblePx
                                    }
                                    if (bubblePointsUp != placement.pointsUp) {
                                        bubblePointsUp = placement.pointsUp
                                    }
                                }
                            }
                    )
                }
            ) { measurables, layoutConstraints ->
                val childConstraints = layoutConstraints.copy(minWidth = 0, minHeight = 0)
                val placeable = measurables.first().measure(childConstraints)
                val placement = UpdateBubbleLayoutCalculator.computePlacement(
                    containerWidthPx = containerWidthPx,
                    gearCenterXPx = gearCenterX,
                    gearIconVisualTopPx = gearVisualTop,
                    bubbleWidthPx = placeable.width.toFloat(),
                    bubbleHeightPx = placeable.height.toFloat(),
                    edgeMarginPx = edgeMarginPx,
                    safeTopMarginPx = bubbleSafeTopPx,
                    gapAboveIconPx = bubbleGapPx,
                    cornerRadiusPx = cornerRadiusPx,
                    tailWidthPx = tailWidthPx,
                    gearIconVisualBottomPx = gearVisualBottom,
                    allowBelowFallback = true
                )
                layout(layoutConstraints.maxWidth, layoutConstraints.maxHeight) {
                    placeable.place(
                        x = placement.bubbleLeftPx.roundToInt(),
                        y = placement.bubbleTopPx.roundToInt()
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionActionBottomBar(
    selectedCount: Int,
    allFilteredSelected: Boolean,
    canMergePdfs: Boolean,
    canCompress: Boolean,
    allSelectedStarred: Boolean,
    onToggleSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onShareSelected: () -> Unit,
    onMergeSelected: () -> Unit,
    onCompressSelected: () -> Unit,
    onStarSelected: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Surface(
        color = Color.Transparent,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onClearSelection,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("home_selection_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close multi-select")
                    }
                    Text(
                        text = "$selectedCount selected",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                    Text(
                        text = if (allFilteredSelected) "Deselect all" else "Select all",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val actionScroll = rememberScrollState()
            val showRightFade = actionScroll.maxValue > 0 && actionScroll.value < actionScroll.maxValue - 4
            val showLeftFade = actionScroll.value > 4
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        if (showLeftFade || showRightFade) {
                            val leftStop = if (showLeftFade) 0.06f else 0f
                            val rightStop = if (showRightFade) 0.92f else 1f
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0f to if (showLeftFade) Color.Transparent else Color.Black,
                                    leftStop to Color.Black,
                                    rightStop to Color.Black,
                                    1f to if (showRightFade) Color.Transparent else Color.Black
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
                    .horizontalScroll(actionScroll)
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
                    Text("Share", maxLines = 1, softWrap = false)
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
                    Text("Delete", maxLines = 1, softWrap = false)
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
                    Text("Merge", maxLines = 1, softWrap = false)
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
                    Text("Compress", maxLines = 1, softWrap = false)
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
                    Text(if (allSelectedStarred) "Unstar" else "Star", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun HomeBottomScanBar(
    onOpenFiles: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenTools: () -> Unit
) {
    Surface(
        color = Color.Transparent,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tightWidth = maxWidth < 330.dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (tightWidth) 8.dp else 16.dp, vertical = 8.dp),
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
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(99.dp)
                        ) {
                            Icon(
                                Icons.Default.Home,
                                contentDescription = "Files",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp).size(20.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Files",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Centered Large Scan CTA (scales height dynamically with fontScale)
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(onClick = onOpenScanner)
                            .minimumInteractiveComponentSize()
                            .testTag("home_scan_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = if (tightWidth) 16.dp else 22.dp,
                                vertical = 12.dp
                            ),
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
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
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
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag("home_tools_tab")
                    ) {
                        Icon(
                            Icons.Default.SwapHoriz,
                            contentDescription = "Tools",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp).size(20.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Tools",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun OpenFilesHeroCard(
    isDark: Boolean,
    reduceTransparency: Boolean,
    onOpenSingle: () -> Unit,
    onOpenMultiple: () -> Unit
) {
    val cardShape = RoundedCornerShape(28.dp)
    val scheme = MaterialTheme.colorScheme
    val primary = scheme.primary
    val onPrimary = scheme.onPrimary
    val primaryContainer = scheme.primaryContainer
    val surfaceContainerHigh = scheme.surfaceContainerHigh
    val surfaceContainer = scheme.surfaceContainer
    val surface = scheme.surface
    val titleColor = scheme.onSurface
    val subtitleColor = scheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val r = 28.dp.toPx()
                val cr = CornerRadius(r, r)
                // Dynamic wallpaper-tinted ambient outer glow
                drawRoundRect(
                    color = primary.copy(alpha = if (isDark) 0.20f else 0.12f),
                    cornerRadius = cr,
                    style = Stroke(width = 8.dp.toPx())
                )
                drawRoundRect(
                    color = primaryContainer.copy(alpha = if (isDark) 0.16f else 0.10f),
                    cornerRadius = cr,
                    style = Stroke(width = 16.dp.toPx())
                )
            }
            .clip(cardShape)
            .drawBehind {
                val r = 28.dp.toPx()
                val cr = CornerRadius(r, r)
                if (reduceTransparency) {
                    drawRoundRect(
                        color = if (isDark) surfaceContainerHigh else surface,
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        color = primaryContainer.copy(alpha = if (isDark) 0.45f else 0.38f),
                        cornerRadius = cr
                    )
                } else {
                    // Luminous frosted glass fill tinted dynamically by device wallpaper colorScheme
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(
                                    primaryContainer.copy(alpha = 0.72f),
                                    surfaceContainerHigh.copy(alpha = 0.84f),
                                    surfaceContainer.copy(alpha = 0.90f),
                                    primaryContainer.copy(alpha = 0.64f)
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.94f),
                                    primaryContainer.copy(alpha = 0.46f),
                                    surface.copy(alpha = 0.86f),
                                    primaryContainer.copy(alpha = 0.56f)
                                )
                            }
                        ),
                        cornerRadius = cr
                    )
                    // Top-center radiant specular glow
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = if (isDark) {
                                listOf(
                                    primary.copy(alpha = 0.28f),
                                    primaryContainer.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.88f),
                                    primaryContainer.copy(alpha = 0.22f),
                                    Color.Transparent
                                )
                            },
                            center = Offset(size.width * 0.5f, size.height * 0.08f),
                            radius = maxOf(size.width, size.height) * 0.72f
                        ),
                        cornerRadius = cr
                    )
                    // Soft inner edge bloom
                    drawRoundRect(
                        color = if (isDark) primary.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.60f),
                        cornerRadius = cr,
                        style = Stroke(width = 6.dp.toPx())
                    )
                }
                // Crisp luminous frosted glass rim border
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(
                                Color.White.copy(alpha = 0.62f),
                                primary.copy(alpha = 0.46f),
                                primaryContainer.copy(alpha = 0.65f)
                            )
                        } else {
                            listOf(
                                Color.White.copy(alpha = 0.96f),
                                primary.copy(alpha = 0.36f),
                                Color.White.copy(alpha = 0.86f)
                            )
                        }
                    ),
                    cornerRadius = cr,
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .drawBehind {
                        val cr = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                        drawRoundRect(
                            color = primary.copy(alpha = if (isDark) 0.28f else 0.16f),
                            cornerRadius = cr,
                            style = Stroke(width = 6.dp.toPx())
                        )
                    }
                    .clip(RoundedCornerShape(18.dp))
                    .background(primary)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.22f else 0.16f),
                                Color.Transparent
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = if (isDark) 0.56f else 0.45f),
                        shape = RoundedCornerShape(18.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.FileOpen,
                    contentDescription = null,
                    tint = onPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }

            Text(
                text = "Open any document",
                style = MaterialTheme.typography.headlineSmall,
                color = titleColor,
                textAlign = TextAlign.Center
            )
            Text(
                text = "PDF, DOCX, XLSX, CSV, PPT, PPTX, TXT, MD, JSON, HTML & Images",
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(2.dp))

            AdaptiveOpenFileButtons(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                onOpenSingle = onOpenSingle,
                onOpenMultiple = onOpenMultiple
            )
        }
    }
}

@Composable
internal fun AdaptiveOpenFileButtons(
    isDark: Boolean = false,
    reduceTransparency: Boolean = false,
    onOpenSingle: () -> Unit,
    onOpenMultiple: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackButtons = ResponsiveLayoutRules.shouldStackSideBySideButtons(
            availableWidthDp = maxWidth.value,
            fontScale = fontScale,
            minLabelWidthAt1xDp = 108f,
            extraChromePerButtonDp = 32f
        )
        if (stackButtons) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroGlassPrimaryPillButton(
                    label = "Open File",
                    isDark = isDark,
                    reduceTransparency = reduceTransparency,
                    onClick = onOpenSingle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_open_single_button")
                )
                HeroGlassSecondaryPillButton(
                    label = "Open Multiple",
                    isDark = isDark,
                    reduceTransparency = reduceTransparency,
                    onClick = onOpenMultiple,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_open_multiple_button")
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroGlassPrimaryPillButton(
                    label = "Open File",
                    isDark = isDark,
                    reduceTransparency = reduceTransparency,
                    onClick = onOpenSingle,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_open_single_button")
                )
                HeroGlassSecondaryPillButton(
                    label = "Open Multiple",
                    isDark = isDark,
                    reduceTransparency = reduceTransparency,
                    onClick = onOpenMultiple,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_open_multiple_button")
                )
            }
        }
    }
}

@Composable
private fun HeroGlassPrimaryPillButton(
    label: String,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = CircleShape
    val scheme = MaterialTheme.colorScheme
    val bgColor = scheme.primary
    val textColor = scheme.onPrimary
    val borderStroke = BorderStroke(
        width = 1.dp,
        color = Color.White.copy(alpha = if (isDark) 0.50f else 0.34f)
    )

    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .drawBehind {
                if (!reduceTransparency) {
                    val cr = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        color = bgColor.copy(alpha = if (isDark) 0.26f else 0.14f),
                        cornerRadius = cr,
                        style = Stroke(width = 7.dp.toPx())
                    )
                }
            }
            .clip(pillShape)
            .background(color = bgColor)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark && !reduceTransparency) 0.22f else 0.12f),
                        Color.Transparent
                    )
                )
            )
            .border(border = borderStroke, shape = pillShape)
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HeroGlassSecondaryPillButton(
    label: String,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = CircleShape
    val scheme = MaterialTheme.colorScheme
    val bgColor = when {
        reduceTransparency -> scheme.surfaceContainer
        isDark -> scheme.onSurface.copy(alpha = 0.06f)
        else -> Color.White.copy(alpha = 0.56f)
    }
    val borderColor = if (isDark) {
        scheme.outline.copy(alpha = 0.72f)
    } else {
        scheme.primary.copy(alpha = 0.42f)
    }
    val textColor = scheme.onSurface

    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(pillShape)
            .background(color = bgColor)
            .border(width = 1.dp, color = borderColor, shape = pillShape)
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Normal,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickStartButtons(
    onNewDocument: () -> Unit,
    onNewTextFile: () -> Unit,
    onNewPresentation: () -> Unit,
    onPickImagesForPdf: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackRow = ResponsiveLayoutRules.shouldStackSideBySideButtons(
            availableWidthDp = maxWidth.value,
            fontScale = fontScale,
            minLabelWidthAt1xDp = 92f,
            extraChromePerButtonDp = 50f
        )
        if (stackRow) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onNewDocument,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("home_new_document_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Doc", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = onNewTextFile,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("home_new_text_button")
                ) {
                    Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Text", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = onNewPresentation,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("home_new_slides_button")
                ) {
                    Icon(Icons.Default.Slideshow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Slides", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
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
                    Spacer(Modifier.width(6.dp))
                    Text("Images to PDF", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onNewDocument,
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("home_new_document_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Doc", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = onNewTextFile,
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("home_new_text_button")
                    ) {
                        Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Text", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onNewPresentation,
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("home_new_slides_button")
                    ) {
                        Icon(Icons.Default.Slideshow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Slides", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onPickImagesForPdf,
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("home_images_to_pdf_button")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Images to PDF", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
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

@Composable
private fun DocumentThumbnailWithLockBadge(
    docType: DocType,
    isDark: Boolean,
    pageCountState: DocumentPageCountState?,
    fileName: String,
    modifier: Modifier = Modifier
) {
    val isLocked = docType == DocType.PDF && pageCountState?.isLocked == true
    val isEncrypted = docType == DocType.PDF && (isLocked || pageCountState?.isEncrypted == true)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (isLocked) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isDark) Color(0xFF33201E) else Color(0xFFFFF1F0),
                border = BorderStroke(1.dp, Color(0xFFD93829).copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("locked_pdf_placeholder_$fileName")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Locked PDF",
                        tint = Color(0xFFD93829),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        } else {
            DocumentTypeIcon(
                docType = docType,
                isDark = isDark,
                modifier = Modifier.fillMaxSize(),
                fileName = fileName
            )
        }

        if (isEncrypted) {
            Surface(
                shape = CircleShape,
                color = if (isLocked) Color(0xFFD93829) else MaterialTheme.colorScheme.secondary,
                border = BorderStroke(1.5.dp, if (isDark) Color(0xFF1F1A17) else Color.White),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(18.dp)
                    .testTag("pdf_lock_badge_$fileName")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = if (isLocked) "Password required" else "Encrypted PDF",
                        tint = Color.White,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }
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
            DocumentThumbnailWithLockBadge(
                docType = item.docType,
                isDark = isDark,
                pageCountState = pageCountState,
                fileName = item.name,
                modifier = Modifier.size(44.dp)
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
            DocumentThumbnailWithLockBadge(
                docType = doc.docType,
                isDark = isDark,
                pageCountState = pageCountState,
                fileName = doc.name,
                modifier = Modifier.size(46.dp)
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
                DocumentThumbnailWithLockBadge(
                    docType = doc.docType,
                    isDark = isDark,
                    pageCountState = pageCountState,
                    fileName = doc.name,
                    modifier = Modifier.size(54.dp)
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

@Composable
internal fun AdaptiveDocumentsHeader(
    storagePermissionGranted: Boolean,
    documentCount: Int,
    homeDocViewMode: HomeDocViewMode,
    homeSortField: HomeSortField,
    homeSortAscending: Boolean,
    showSortMenu: Boolean,
    onShowSortMenuChange: (Boolean) -> Unit,
    onChangeHomeSort: (HomeSortField, Boolean) -> Unit,
    onToggleDocViewMode: () -> Unit,
    onRefreshDocuments: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    var showOverflowMenu by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val headerMode = if (!storagePermissionGranted) {
            HomeHeaderLayoutMode.SINGLE_ROW
        } else {
            ResponsiveLayoutRules.homeHeaderMode(maxWidth.value, fontScale)
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Storage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "All Documents",
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (storagePermissionGranted) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "$documentCount",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (storagePermissionGranted && headerMode == HomeHeaderLayoutMode.SINGLE_ROW) {
                    DocumentsHeaderActionRow(
                        homeDocViewMode = homeDocViewMode,
                        homeSortField = homeSortField,
                        homeSortAscending = homeSortAscending,
                        showSortMenu = showSortMenu,
                        onShowSortMenuChange = onShowSortMenuChange,
                        onChangeHomeSort = onChangeHomeSort,
                        onToggleDocViewMode = onToggleDocViewMode,
                        onRefreshDocuments = onRefreshDocuments
                    )
                }
            }

            if (storagePermissionGranted && headerMode == HomeHeaderLayoutMode.TWO_ROW_ALL_ICONS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DocumentsHeaderActionRow(
                        homeDocViewMode = homeDocViewMode,
                        homeSortField = homeSortField,
                        homeSortAscending = homeSortAscending,
                        showSortMenu = showSortMenu,
                        onShowSortMenuChange = onShowSortMenuChange,
                        onChangeHomeSort = onChangeHomeSort,
                        onToggleDocViewMode = onToggleDocViewMode,
                        onRefreshDocuments = onRefreshDocuments
                    )
                }
            } else if (storagePermissionGranted && headerMode == HomeHeaderLayoutMode.TWO_ROW_OVERFLOW_MORE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Always keep the Grid/List view toggle directly reachable on every screen width
                    IconButton(
                        onClick = onToggleDocViewMode,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("home_doc_view_mode_toggle")
                    ) {
                        Icon(
                            imageVector = if (homeDocViewMode == HomeDocViewMode.GRID) {
                                Icons.AutoMirrored.Filled.ViewList
                            } else {
                                Icons.Default.GridView
                            },
                            contentDescription = if (homeDocViewMode == HomeDocViewMode.GRID) {
                                "Switch to list view"
                            } else {
                                "Switch to grid view"
                            },
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("home_docs_overflow_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More document list actions",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            HomeSortField.entries.forEach { field ->
                                val selected = homeSortField == field
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Sort: ${field.label}" + if (selected) {
                                                if (homeSortAscending) " (Asc)" else " (Desc)"
                                            } else "",
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    leadingIcon = {
                                        if (selected) {
                                            Icon(
                                                imageVector = if (homeSortAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null)
                                        }
                                    },
                                    onClick = {
                                        val defaultAsc = field == HomeSortField.NAME || field == HomeSortField.TYPE
                                        val nextAsc = if (selected) !homeSortAscending else defaultAsc
                                        onChangeHomeSort(field, nextAsc)
                                        showOverflowMenu = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Refresh documents") },
                                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onRefreshDocuments()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentsHeaderActionRow(
    homeDocViewMode: HomeDocViewMode,
    homeSortField: HomeSortField,
    homeSortAscending: Boolean,
    showSortMenu: Boolean,
    onShowSortMenuChange: (Boolean) -> Unit,
    onChangeHomeSort: (HomeSortField, Boolean) -> Unit,
    onToggleDocViewMode: () -> Unit,
    onRefreshDocuments: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box {
            IconButton(
                onClick = { onShowSortMenuChange(true) },
                modifier = Modifier
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("home_doc_sort_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = "Sort documents",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            DropdownMenu(
                expanded = showSortMenu,
                onDismissRequest = { onShowSortMenuChange(false) }
            ) {
                HomeSortField.entries.forEach { field ->
                    val selected = homeSortField == field
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = field.label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        leadingIcon = {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        trailingIcon = {
                            if (selected) {
                                Icon(
                                    imageVector = if (homeSortAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                    contentDescription = if (homeSortAscending) "Ascending" else "Descending",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        onClick = {
                            val defaultAsc = field == HomeSortField.NAME || field == HomeSortField.TYPE
                            val nextAsc = if (selected) !homeSortAscending else defaultAsc
                            onChangeHomeSort(field, nextAsc)
                            onShowSortMenuChange(false)
                        }
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleDocViewMode,
            modifier = Modifier
                .size(48.dp)
                .minimumInteractiveComponentSize()
                .testTag("home_doc_view_mode_toggle")
        ) {
            Icon(
                imageVector = if (homeDocViewMode == HomeDocViewMode.GRID) {
                    Icons.AutoMirrored.Filled.ViewList
                } else {
                    Icons.Default.GridView
                },
                contentDescription = if (homeDocViewMode == HomeDocViewMode.GRID) {
                    "Switch to list view"
                } else {
                    "Switch to grid view"
                },
                tint = MaterialTheme.colorScheme.primary
            )
        }

        IconButton(
            onClick = onRefreshDocuments,
            modifier = Modifier
                .size(48.dp)
                .minimumInteractiveComponentSize()
                .testTag("home_doc_refresh_button")
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Refresh documents",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
internal fun DynamicFilterChipsBar(
    chips: List<FilterChipSpec>,
    selectedCategory: DocumentFilterCategory,
    hasSearchQuery: Boolean,
    onSelectCategory: (DocumentFilterCategory) -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    val rowState = rememberLazyListState()

    LaunchedEffect(selectedCategory, chips) {
        val idx = chips.indexOfFirst { it.category == selectedCategory }
        if (idx >= 0) {
            rowState.animateScrollToItem(idx)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val hideCount = ResponsiveLayoutRules.shouldHideFilterChipCount(maxWidth.value, fontScale)
        val showLeftFade by remember { derivedStateOf { rowState.canScrollBackward } }
        val showRightFade by remember { derivedStateOf { rowState.canScrollForward } }

        LazyRow(
            state = rowState,
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    if (showLeftFade || showRightFade) {
                        val leftStop = if (showLeftFade) 0.06f else 0f
                        val rightStop = if (showRightFade) 0.92f else 1f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to if (showLeftFade) Color.Transparent else Color.Black,
                                leftStop to Color.Black,
                                rightStop to Color.Black,
                                1f to if (showRightFade) Color.Transparent else Color.Black
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(chips, key = { it.category.name }) { chip ->
                val isSelected = selectedCategory == chip.category
                val displayCount = if (hasSearchQuery) chip.searchMatchCount else chip.totalCount
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectCategory(chip.category) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .alpha(if (chip.isDimmed && !isSelected) 0.48f else 1f)
                        .semantics {
                            role = Role.Tab
                            contentDescription = "${chip.label}, ${chip.totalCount} files"
                        }
                        .testTag("home_filter_chip_${chip.category.name.lowercase()}"),
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = chip.label,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!hideCount) {
                                Text(
                                    text = "$displayCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                )
            }
        }
    }
}
