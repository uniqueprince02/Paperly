package com.example.ui.screens.pptx

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PptxSlide
import com.example.service.OoxmlPptxParser
import com.example.service.PptTemplateCatalog
import com.example.service.PptTemplateCategory
import com.example.service.PptTemplateDeckFactory
import com.example.service.PptTemplateSpec
import com.example.service.SlideBitmapRenderer
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassHeaderMetrics
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.liquidGlassSurface
import com.example.ui.components.rememberGlassAccessibilityPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipInputStream

private fun parseCustomTemplateSlides(file: File): List<PptxSlide> {
    if (!file.exists()) return emptyList()
    val entries = LinkedHashMap<String, ByteArray>()
    ZipInputStream(FileInputStream(file)).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
            if (!entry.isDirectory) {
                entries[entry.name] = zis.readBytes()
            }
            entry = zis.nextEntry
        }
    }
    return OoxmlPptxParser.parsePresentation(entries).slides
}

internal object PptTemplatePreviewCache {
    private val cache = object : LruCache<String, Bitmap>(48) {}

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }
}

@Composable
internal fun TemplateSlideThumbnail(
    template: PptTemplateSpec,
    slideIndex: Int,
    widthPx: Int = 560,
    explicitSlide: PptxSlide? = null,
    modifier: Modifier = Modifier
) {
    val cacheKey = "${template.id}_${slideIndex}_${widthPx}_${template.createdAtMs}"
    val bmpState by produceState<Bitmap?>(
        initialValue = PptTemplatePreviewCache.get(cacheKey),
        key1 = cacheKey,
        key2 = explicitSlide?.id
    ) {
        if (value != null) return@produceState
        val rendered = withContext(Dispatchers.Default) {
            runCatching {
                val slide = explicitSlide ?: if (template.isCustom && !template.customFilePath.isNullOrBlank()) {
                    val customFile = File(template.customFilePath)
                    if (customFile.exists()) {
                        parseCustomTemplateSlides(customFile).getOrNull(slideIndex)
                    } else null
                } else {
                    PptTemplateDeckFactory.buildPresentation(template).slides.getOrNull(slideIndex)
                }
                slide?.let { SlideBitmapRenderer.render(it, width = widthPx) }
            }.getOrNull()
        }
        if (rendered != null) {
            PptTemplatePreviewCache.put(cacheKey, rendered)
            value = rendered
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .background(Color(template.theme.backgroundColorArgb)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bmpState
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "${template.title} slide ${slideIndex + 1}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = Color(template.theme.primaryColorArgb)
            )
        }
    }
}

@Composable
fun PptTemplateGalleryScreen(
    customTemplates: List<PptTemplateSpec>,
    isDark: Boolean,
    onBack: () -> Unit,
    onSelectTemplate: (PptTemplateSpec) -> Unit,
    onImportCustomTemplate: () -> Unit
) {
    val a11y = rememberGlassAccessibilityPrefs()
    var selectedCategory by remember { mutableStateOf(PptTemplateCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    val allGalleryTemplates = remember(customTemplates) {
        customTemplates + PptTemplateCatalog.galleryTemplates
    }
    val filtered = remember(allGalleryTemplates, selectedCategory, searchQuery) {
        PptTemplateCatalog.filterTemplates(allGalleryTemplates, selectedCategory, searchQuery)
    }

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion,
        subtle = true
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTablet = maxWidth >= 600.dp
            val isWide = maxWidth >= 840.dp
            val isLandscapeCompact = maxHeight < 480.dp && maxWidth > maxHeight
            val topGapDp = GlassHeaderMetrics.compactTopGapDp(isTablet, isLandscapeCompact)
            val topSafeInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
            val cols = when {
                isWide -> 3
                isTablet -> 3
                else -> 2
            }

            Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassBarContainerColor(isDark, a11y.reduceTransparency))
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
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("ppt_gallery_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "More templates",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Designer templates ready offline. Tap one to inspect every slide.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onImportCustomTemplate,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("ppt_gallery_import_template")
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = "Add my template")
                        }
                    }
                    HorizontalDivider(color = glassBarHairlineColor(isDark))
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(cols),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(span = { GridItemSpan(cols) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search templates by name or style...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("ppt_gallery_search")
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PptTemplateCategory.entries.forEach { cat ->
                                    val countSuffix = if (cat == PptTemplateCategory.MY_TEMPLATES && customTemplates.isNotEmpty()) {
                                        " (${customTemplates.size})"
                                    } else {
                                        ""
                                    }
                                    FilterChip(
                                        selected = selectedCategory == cat,
                                        onClick = { selectedCategory = cat },
                                        label = { Text("${cat.label}$countSuffix") }
                                    )
                                }
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item(span = { GridItemSpan(cols) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    EmptyStateView(
                                        icon = Icons.Default.Slideshow,
                                        title = if (selectedCategory == PptTemplateCategory.MY_TEMPLATES) {
                                            "No custom templates yet"
                                        } else {
                                            "No matching templates"
                                        },
                                        subtitle = if (selectedCategory == PptTemplateCategory.MY_TEMPLATES) {
                                            "Import any .pptx or .ppt file to reuse its slides and style anytime."
                                        } else {
                                            "Try clearing your search or choosing another category."
                                        }
                                    )
                                    if (selectedCategory == PptTemplateCategory.MY_TEMPLATES) {
                                        Button(onClick = onImportCustomTemplate) {
                                            Text("Add My Template")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { template ->
                            GalleryTemplateGridCard(
                                template = template,
                                isDark = isDark,
                                reduceTransparency = a11y.reduceTransparency,
                                onClick = { onSelectTemplate(template) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryTemplateGridCard(
    template: PptTemplateSpec,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                cornerRadius = 16.dp,
                elevation = 2.dp
            )
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag("ppt_gallery_card_${template.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
        ) {
            TemplateSlideThumbnail(
                template = template,
                slideIndex = 0,
                widthPx = 480,
                modifier = Modifier.fillMaxWidth()
            )
            Surface(
                color = Color.Black.copy(alpha = 0.62f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
            ) {
                Text(
                    text = "${template.slideCount} slides",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)) {
            Text(
                text = template.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = template.author,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PptTemplateDetailPreviewScreen(
    template: PptTemplateSpec,
    isDark: Boolean,
    onBack: () -> Unit,
    onUseTemplate: (customTitle: String?) -> Unit,
    onDeleteCustomTemplate: (() -> Unit)? = null
) {
    val a11y = rememberGlassAccessibilityPrefs()
    val scope = rememberCoroutineScope()
    var customDeckTitle by remember(template.id) { mutableStateOf(template.title) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val previewSlides by produceState<List<PptxSlide>>(
        initialValue = emptyList(),
        key1 = template.id,
        key2 = template.createdAtMs
    ) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                if (template.isCustom && !template.customFilePath.isNullOrBlank()) {
                    val file = File(template.customFilePath)
                    if (file.exists()) parseCustomTemplateSlides(file) else emptyList()
                } else {
                    PptTemplateDeckFactory.buildPresentation(template).slides
                }
            }.getOrDefault(emptyList())
        }
    }

    val slideCount = previewSlides.size.coerceAtLeast(template.slideCount.coerceAtLeast(1))
    val pagerState = rememberPagerState(initialPage = 0) { slideCount }

    if (showDeleteConfirm && onDeleteCustomTemplate != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Remove Custom Template?") },
            text = { Text("\"${template.title}\" will be removed from My Templates. Existing presentations you already created stay untouched.") },
            confirmButton = {
                Button(onClick = {
                    showDeleteConfirm = false
                    onDeleteCustomTemplate()
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion,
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
                        .background(glassBarContainerColor(isDark, a11y.reduceTransparency))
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
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("ppt_template_detail_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Text(
                            text = template.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (template.isCustom && onDeleteCustomTemplate != null) {
                            IconButton(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("ppt_template_delete_custom")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove template")
                            }
                        }
                    }
                    HorizontalDivider(color = glassBarHairlineColor(isDark))
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Slide-by-Slide Interactive Preview Carousel
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    isDark = isDark,
                                    reduceTransparency = a11y.reduceTransparency,
                                    cornerRadius = 18.dp,
                                    elevation = 3.dp
                                )
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                                ) {
                                    HorizontalPager(
                                        state = pagerState,
                                        modifier = Modifier.fillMaxWidth()
                                    ) { page ->
                                        TemplateSlideThumbnail(
                                            template = template,
                                            slideIndex = page,
                                            widthPx = 960,
                                            explicitSlide = previewSlides.getOrNull(page),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    if (slideCount > 1) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.45f),
                                                shape = CircleShape
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                                                        scope.launch { pagerState.animateScrollToPage(prev) }
                                                    },
                                                    enabled = pagerState.currentPage > 0,
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous slide", tint = Color.White)
                                                }
                                            }
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.45f),
                                                shape = CircleShape
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        val next = (pagerState.currentPage + 1).coerceAtMost(slideCount - 1)
                                                        scope.launch { pagerState.animateScrollToPage(next) }
                                                    },
                                                    enabled = pagerState.currentPage < slideCount - 1,
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next slide", tint = Color.White)
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val slideTitle = previewSlides.getOrNull(pagerState.currentPage)?.title?.takeIf { it.isNotBlank() }
                                        ?: "Slide ${pagerState.currentPage + 1}"
                                    Text(
                                        text = "${pagerState.currentPage + 1} / $slideCount · $slideTitle",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        repeat(minOf(slideCount, 8)) { dotIdx ->
                                            val active = dotIdx == pagerState.currentPage
                                            Box(
                                                modifier = Modifier
                                                    .size(width = if (active) 16.dp else 6.dp, height = 6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (active) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Metadata & Palette Info
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    isDark = isDark,
                                    reduceTransparency = a11y.reduceTransparency,
                                    cornerRadius = 18.dp
                                )
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = template.author,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "$slideCount slides · 16:9 Widescreen · ${template.category.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    template.previewSwatches.take(4).forEach { swatchArgb ->
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color(swatchArgb))
                                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), CircleShape)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = template.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            ) {
                                Text(
                                    text = "Fonts paired: ${template.theme.titleFontFamily} (headings) & ${template.theme.bodyFontFamily} (body). Ready offline—all slides stay editable.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }

                            OutlinedTextField(
                                value = customDeckTitle,
                                onValueChange = { customDeckTitle = it },
                                label = { Text("Presentation title") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("ppt_template_custom_title_input")
                            )
                        }
                    }
                }

                // Bottom Sticky Action Bar
                Surface(
                    color = glassBarContainerColor(isDark, a11y.reduceTransparency),
                    tonalElevation = 2.dp
                ) {
                    Column {
                        HorizontalDivider(color = glassBarHairlineColor(isDark))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Back")
                            }
                            Button(
                                onClick = { onUseTemplate(customDeckTitle.trim().ifBlank { null }) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("ppt_template_use_button")
                            ) {
                                Text("Use Template · $slideCount Slides")
                            }
                        }
                    }
                }
            }
        }
    }
}
