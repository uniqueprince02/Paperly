package com.example.ui.screens.pptx

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.DeviceDocumentItem
import com.example.model.DocType
import com.example.model.DocumentPageCountState
import com.example.model.RecentFileItem
import com.example.service.FileHelperService
import com.example.service.PptTemplateCatalog
import com.example.service.PptTemplateSpec
import com.example.ui.components.DocumentTypeIcon
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FileOptionsTarget
import com.example.ui.components.GlassHeaderMetrics
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.liquidGlassSurface
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.viewmodel.MainViewModel
import java.io.File
import java.text.DateFormat
import java.util.Date

private enum class PptCreatorSubView { HUB, GALLERY, DETAIL }

private data class PresentationListRow(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val subtitle: String,
    val filePath: String?,
    val uriString: String?,
    val deviceDoc: DeviceDocumentItem? = null,
    val recentItem: RecentFileItem? = null
)

@Composable
fun PptCreatorScreen(
    mainVm: MainViewModel,
    initialOpenGallery: Boolean = false,
    onNavigateBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFileOptions: (FileOptionsTarget) -> Unit
) {
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val customTemplates by mainVm.userPptTemplates.collectAsStateWithLifecycle()
    val recentFiles by mainVm.recentFiles.collectAsStateWithLifecycle()
    val deviceDocs by mainVm.deviceDocuments.collectAsStateWithLifecycle()
    val pageCounts by mainVm.docPageCounts.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()

    var subView by remember(initialOpenGallery) {
        mutableStateOf(if (initialOpenGallery) PptCreatorSubView.GALLERY else PptCreatorSubView.HUB)
    }
    var inspectedTemplate by remember { mutableStateOf<PptTemplateSpec?>(null) }

    val openPptFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) mainVm.openSingleUri(uri)
    }

    val importTemplateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            mainVm.importCustomPptTemplate(
                uri = uri,
                onImported = { spec ->
                    inspectedTemplate = spec
                    subView = PptCreatorSubView.DETAIL
                }
            )
        }
    }

    BackHandler(enabled = subView != PptCreatorSubView.HUB) {
        when (subView) {
            PptCreatorSubView.DETAIL -> {
                inspectedTemplate = null
                subView = PptCreatorSubView.GALLERY
            }
            PptCreatorSubView.GALLERY -> subView = PptCreatorSubView.HUB
            PptCreatorSubView.HUB -> onNavigateBack()
        }
    }

    when (subView) {
        PptCreatorSubView.DETAIL -> {
            val tpl = inspectedTemplate
            if (tpl != null) {
                PptTemplateDetailPreviewScreen(
                    template = tpl,
                    isDark = isDark,
                    onBack = {
                        inspectedTemplate = null
                        subView = PptCreatorSubView.GALLERY
                    },
                    onUseTemplate = { customTitle ->
                        mainVm.createPresentationFromTemplate(tpl, customTitle)
                    },
                    onDeleteCustomTemplate = if (tpl.isCustom) {
                        {
                            mainVm.deleteCustomPptTemplate(tpl.id)
                            inspectedTemplate = null
                            subView = PptCreatorSubView.GALLERY
                        }
                    } else null
                )
            } else {
                subView = PptCreatorSubView.GALLERY
            }
        }

        PptCreatorSubView.GALLERY -> {
            PptTemplateGalleryScreen(
                customTemplates = customTemplates,
                isDark = isDark,
                onBack = { subView = PptCreatorSubView.HUB },
                onSelectTemplate = { tpl ->
                    inspectedTemplate = tpl
                    subView = PptCreatorSubView.DETAIL
                },
                onImportCustomTemplate = {
                    importTemplateLauncher.launch(
                        arrayOf(
                            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                            "application/vnd.ms-powerpoint",
                            "*/*"
                        )
                    )
                }
            )
        }

        PptCreatorSubView.HUB -> {
            PptCreatorHubBody(
                mainVm = mainVm,
                isDark = isDark,
                reduceTransparency = a11y.reduceTransparency,
                reduceMotion = a11y.reduceMotion,
                customTemplates = customTemplates,
                recentFiles = recentFiles,
                deviceDocs = deviceDocs,
                pageCounts = pageCounts,
                onBack = onNavigateBack,
                onOpenSettings = onOpenSettings,
                onOpenMoreTemplates = { subView = PptCreatorSubView.GALLERY },
                onInspectTemplate = { tpl ->
                    inspectedTemplate = tpl
                    subView = PptCreatorSubView.DETAIL
                },
                onAddMyTemplate = {
                    importTemplateLauncher.launch(
                        arrayOf(
                            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                            "application/vnd.ms-powerpoint",
                            "*/*"
                        )
                    )
                },
                onOpenPptFile = {
                    openPptFileLauncher.launch(
                        arrayOf(
                            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                            "application/vnd.ms-powerpoint",
                            "*/*"
                        )
                    )
                },
                onOpenFileOptions = onOpenFileOptions
            )
        }
    }
}

@Composable
private fun PptCreatorHubBody(
    mainVm: MainViewModel,
    isDark: Boolean,
    reduceTransparency: Boolean,
    reduceMotion: Boolean,
    customTemplates: List<PptTemplateSpec>,
    recentFiles: List<RecentFileItem>,
    deviceDocs: List<DeviceDocumentItem>,
    pageCounts: Map<String, DocumentPageCountState>,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMoreTemplates: () -> Unit,
    onInspectTemplate: (PptTemplateSpec) -> Unit,
    onAddMyTemplate: () -> Unit,
    onOpenPptFile: () -> Unit,
    onOpenFileOptions: (FileOptionsTarget) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var sortByName by remember { mutableStateOf(false) }

    val combinedPresentations = remember(recentFiles, deviceDocs, pageCounts, searchQuery, sortByName) {
        val seenPaths = HashSet<String>()
        val list = mutableListOf<PresentationListRow>()

        recentFiles.filter { it.docType == DocType.PPTX }.forEach { item ->
            val parsed = runCatching { Uri.parse(item.uriString) }.getOrNull()
            val filePath = if (parsed?.scheme == "file") parsed.path else null
            if (!filePath.isNullOrBlank()) seenPaths.add(filePath)
            val pc = filePath?.let { pageCounts[it]?.pageCount }
            val slideLabel = if (pc != null && pc > 0) " · Slides: $pc" else ""
            list += PresentationListRow(
                id = "recent_${item.id}",
                name = item.name,
                sizeBytes = item.sizeBytes,
                modifiedMs = item.lastOpenedMs,
                subtitle = "${FileHelperService.formatBytes(item.sizeBytes)}$slideLabel",
                filePath = filePath,
                uriString = item.uriString.ifBlank { null },
                recentItem = item
            )
        }

        deviceDocs.filter { it.docType == DocType.PPTX }.forEach { doc ->
            if (doc.path !in seenPaths) {
                val pc = pageCounts[doc.path]?.pageCount
                val slideLabel = if (pc != null && pc > 0) " · Slides: $pc" else ""
                list += PresentationListRow(
                    id = "dev_${doc.id}",
                    name = doc.name,
                    sizeBytes = doc.sizeBytes,
                    modifiedMs = doc.lastModifiedMs,
                    subtitle = "${doc.folderName} · ${FileHelperService.formatBytes(doc.sizeBytes)}$slideLabel",
                    filePath = doc.path,
                    uriString = Uri.fromFile(File(doc.path)).toString(),
                    deviceDoc = doc
                )
            }
        }

        val q = searchQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) list else list.filter {
            it.name.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
        }
        if (sortByName) filtered.sortedBy { it.name.lowercase() }
        else filtered.sortedByDescending { it.modifiedMs }
    }

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = reduceMotion,
        subtle = true
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTablet = maxWidth >= 600.dp
            val isLandscapeCompact = maxHeight < 480.dp && maxWidth > maxHeight
            val topGapDp = GlassHeaderMetrics.compactTopGapDp(isTablet, isLandscapeCompact)
            val topSafeInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)

            Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassBarContainerColor(isDark, reduceTransparency))
                        .windowInsetsPadding(topSafeInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(top = topGapDp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("ppt_creator_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Text(
                            text = "PPT Creator",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    }
                    HorizontalDivider(color = glassBarHairlineColor(isDark))
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // "New" + "More templates >" Strip
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "New",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                TextButton(
                                    onClick = onOpenMoreTemplates,
                                    modifier = Modifier.testTag("ppt_creator_more_templates_link")
                                ) {
                                    Text("More templates", fontWeight = FontWeight.Medium)
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(end = 4.dp)
                            ) {
                                item {
                                    CreatorActionThumbnailTile(
                                        title = "Blank\nPresentation",
                                        icon = Icons.Default.Add,
                                        containerColor = Color.White,
                                        iconTint = MaterialTheme.colorScheme.primary,
                                        isDark = isDark,
                                        reduceTransparency = reduceTransparency,
                                        onClick = { mainVm.createNewPresentation() },
                                        testTag = "ppt_creator_blank_tile"
                                    )
                                }
                                items(PptTemplateCatalog.starterThemes, key = { it.id }) { starter ->
                                    StarterThemeThumbnailTile(
                                        template = starter,
                                        isDark = isDark,
                                        reduceTransparency = reduceTransparency,
                                        onClick = { mainVm.createPresentationFromTemplate(starter) }
                                    )
                                }
                                if (customTemplates.isNotEmpty()) {
                                    items(customTemplates.take(3), key = { "hub_${it.id}" }) { custom ->
                                        StarterThemeThumbnailTile(
                                            template = custom,
                                            isDark = isDark,
                                            reduceTransparency = reduceTransparency,
                                            onClick = { onInspectTemplate(custom) }
                                        )
                                    }
                                }
                                item {
                                    CreatorActionThumbnailTile(
                                        title = "More\ntemplates",
                                        icon = Icons.Default.GridView,
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        iconTint = MaterialTheme.colorScheme.primary,
                                        isDark = isDark,
                                        reduceTransparency = reduceTransparency,
                                        onClick = onOpenMoreTemplates,
                                        testTag = "ppt_creator_more_tile"
                                    )
                                }
                                item {
                                    CreatorActionThumbnailTile(
                                        title = "Add my\ntemplate",
                                        icon = Icons.Default.AddCircleOutline,
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        iconTint = MaterialTheme.colorScheme.primary,
                                        isDark = isDark,
                                        reduceTransparency = reduceTransparency,
                                        onClick = onAddMyTemplate,
                                        testTag = "ppt_creator_add_my_template_tile"
                                    )
                                }
                            }
                        }
                    }

                    // Featured Templates Quick Picks Row
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Featured Templates",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${PptTemplateCatalog.galleryTemplates.size + customTemplates.size} total",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(PptTemplateCatalog.galleryTemplates.take(6), key = { "feat_${it.id}" }) { tpl ->
                                    Box(
                                        modifier = Modifier
                                            .width(176.dp)
                                            .liquidGlassSurface(
                                                isDark = isDark,
                                                reduceTransparency = reduceTransparency,
                                                cornerRadius = 14.dp
                                            )
                                            .clickable { onInspectTemplate(tpl) }
                                            .padding(8.dp)
                                            .testTag("ppt_featured_${tpl.id}")
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                            ) {
                                                TemplateSlideThumbnail(template = tpl, slideIndex = 0, widthPx = 420)
                                            }
                                            Text(
                                                text = tpl.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${tpl.slideCount} slides · ${tpl.category.label}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Open File card
                    item {
                        Surface(
                            color = Color.Transparent,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    isDark = isDark,
                                    reduceTransparency = reduceTransparency,
                                    cornerRadius = 16.dp
                                )
                                .clickable(onClick = onOpenPptFile)
                                .minimumInteractiveComponentSize()
                                .testTag("ppt_creator_open_file")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Open file",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "PowerPoint (.pptx / .ppt) files in Files and Drive",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Search & Recent Presentations Header
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search names and folders...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("ppt_creator_search")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recent & Device Presentations (${combinedPresentations.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilterChip(
                                    selected = sortByName,
                                    onClick = { sortByName = !sortByName },
                                    label = { Text(if (sortByName) "Name" else "Recently opened") }
                                )
                            }
                        }
                    }

                    if (combinedPresentations.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassSurface(
                                        isDark = isDark,
                                        reduceTransparency = reduceTransparency,
                                        cornerRadius = 18.dp
                                    )
                            ) {
                                EmptyStateView(
                                    icon = Icons.Default.Slideshow,
                                    title = "No presentations yet",
                                    subtitle = "Pick Blank Presentation or explore a designer template above to get started."
                                )
                            }
                        }
                    } else {
                        items(combinedPresentations, key = { it.id }) { row ->
                            val dateStr = remember(row.modifiedMs) {
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(row.modifiedMs))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassSurface(
                                        isDark = isDark,
                                        reduceTransparency = reduceTransparency,
                                        cornerRadius = 16.dp
                                    )
                                    .clickable {
                                        when {
                                            row.deviceDoc != null -> mainVm.openDeviceDocument(row.deviceDoc)
                                            !row.uriString.isNullOrBlank() -> {
                                                runCatching { Uri.parse(row.uriString) }.getOrNull()?.let { mainVm.openSingleUri(it) }
                                            }
                                            !row.filePath.isNullOrBlank() -> {
                                                mainVm.openSingleUri(Uri.fromFile(File(row.filePath)))
                                            }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DocumentTypeIcon(docType = DocType.PPTX, isDark = isDark, modifier = Modifier.size(40.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = row.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$dateStr · ${row.subtitle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onOpenFileOptions(
                                            FileOptionsTarget(
                                                displayName = row.name,
                                                docType = DocType.PPTX,
                                                filePath = row.filePath,
                                                uriString = row.uriString,
                                                sizeBytes = row.sizeBytes,
                                                lastModifiedMs = row.modifiedMs,
                                                deviceDoc = row.deviceDoc,
                                                recentItem = row.recentItem
                                            )
                                        )
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "More options for ${row.name}")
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
private fun CreatorActionThumbnailTile(
    title: String,
    icon: ImageVector,
    containerColor: Color,
    iconTint: Color,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .width(124.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = if (reduceTransparency) containerColor else containerColor.copy(alpha = if (isDark) 0.92f else 0.96f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title.replace('\n', ' '),
                    tint = iconTint,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Text(
            text = title.replace('\n', ' '),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StarterThemeThumbnailTile(
    template: PptTemplateSpec,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(124.dp)
            .clickable(onClick = onClick)
            .testTag("ppt_starter_${template.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(template.theme.backgroundColorArgb))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = if (isDark) 0.35f else 0.28f),
                    shape = RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (template.isCustom) {
                TemplateSlideThumbnail(template = template, slideIndex = 0, widthPx = 360, modifier = Modifier.fillMaxSize())
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(template.theme.primaryColorArgb))
                    )
                    Text(
                        text = template.title,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(template.theme.titleColorArgb),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Text(
            text = template.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
