package com.example.ui.screens.pptx

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.PptxSlide
import com.example.service.SlideBitmapRenderer
import com.example.ui.theme.BurntOrange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val StripBg = Color(0xFF1E2023)
private val StripBorder = Color(0xFF2E3238)

@Composable
fun PptxBottomStripAndQuickBar(
    slides: List<PptxSlide>,
    currentIndex: Int,
    isEditMode: Boolean,
    activeTab: PptxEditorTab,
    isRibbonOpen: Boolean,
    drawTool: PptxDrawTool,
    onSelectSlide: (Int) -> Unit,
    onAddSlideClick: () -> Unit,
    onDuplicateSlideClick: () -> Unit,
    onDeleteSlideClick: () -> Unit,
    onOpenSlideSorter: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenComments: () -> Unit,
    onToggleRibbon: () -> Unit,
    onQuickInsertTextBox: () -> Unit,
    onQuickInsertPicture: () -> Unit,
    onQuickInsertShape: () -> Unit,
    onQuickInsertTable: () -> Unit,
    onQuickToggleDraw: () -> Unit,
    onOpenLayoutPicker: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onOpenThemePicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbListState = rememberLazyListState()
    LaunchedEffect(currentIndex, slides.size) {
        if (currentIndex in slides.indices) {
            thumbListState.animateScrollToItem(currentIndex)
        }
    }

    val currentSlide = slides.getOrNull(currentIndex)
    val commentCount = currentSlide?.comments?.size ?: 0
    val hasNotes = currentSlide?.notes?.isNotBlank() == true

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StripBg)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = StripBorder, thickness = 0.75.dp)

        // Row 1: Slide counter + Notes + Comments + Slide Sorter + Slide Edit Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (slides.isEmpty()) "0 slides" else "Slide ${currentIndex + 1} of ${slides.size}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.88f),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 6.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                StripBadgeButton(
                    icon = Icons.AutoMirrored.Filled.Notes,
                    label = "Notes",
                    active = hasNotes,
                    testTag = "pptx_strip_notes_btn",
                    onClick = onOpenNotes
                )
                StripBadgeButton(
                    icon = Icons.AutoMirrored.Filled.Comment,
                    label = if (commentCount > 0) "($commentCount)" else "Comments",
                    active = commentCount > 0,
                    testTag = "pptx_strip_comments_btn",
                    onClick = onOpenComments
                )
                StripBadgeButton(
                    icon = Icons.Default.GridView,
                    label = "Sorter",
                    active = false,
                    testTag = "pptx_strip_sorter_btn",
                    onClick = onOpenSlideSorter
                )
            }
        }

        // Row 2: Scrollable Slide Thumbnails + Add/Duplicate/Delete controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                state = thumbListState,
                contentPadding = PaddingValues(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(slides, key = { idx, s -> "${s.id}_$idx" }) { idx, slide ->
                    val ratio = (slide.slideWidthPt / slide.slideHeightPt.coerceAtLeast(1f)).coerceIn(0.6f, 2.2f)
                    val isSelected = idx == currentIndex
                    val thumbBmp by produceState<Bitmap?>(initialValue = null, slide) {
                        value = withContext(Dispatchers.Default) {
                            SlideBitmapRenderer.render(slide, width = 220)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.White,
                        border = BorderStroke(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) BurntOrange else Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .aspectRatio(ratio)
                            .alpha(if (slide.isHidden) 0.48f else 1f)
                            .clickable { onSelectSlide(idx) }
                            .testTag("pptx_thumb_${idx + 1}")
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            val bmp = thumbBmp
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Slide ${idx + 1}",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Surface(
                                color = Color.Black.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(bottomEnd = 4.dp),
                                modifier = Modifier.align(Alignment.TopStart)
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                            if (slide.isHidden) {
                                Icon(
                                    imageVector = Icons.Default.VisibilityOff,
                                    contentDescription = "Hidden slide",
                                    tint = Color.Black.copy(alpha = 0.78f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(3.dp)
                                        .size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (isEditMode) {
                Row(
                    modifier = Modifier.padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onAddSlideClick,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("pptx_add_slide_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add slide", tint = BurntOrange)
                    }
                    IconButton(
                        onClick = onDuplicateSlideClick,
                        enabled = slides.isNotEmpty(),
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("pptx_dup_slide_btn")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate slide", tint = Color.White)
                    }
                    if (slides.size > 1) {
                        IconButton(
                            onClick = onDeleteSlideClick,
                            modifier = Modifier
                                .size(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("pptx_del_slide_btn")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete slide", tint = Color(0xFFFF8A80))
                        }
                    }
                }
            }
        }

        // Row 3 (Edit mode only): PowerPoint Mobile Quick Action Bar + Ribbon Expand Toggle
        if (isEditMode) {
            HorizontalDivider(color = StripBorder, thickness = 0.5.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF17181B))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    onClick = onToggleRibbon,
                    shape = RoundedCornerShape(10.dp),
                    color = if (isRibbonOpen) BurntOrange else Color(0xFF282B30),
                    contentColor = Color.White,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pptx_ribbon_toggle_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = activeTab.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = if (isRibbonOpen) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                            contentDescription = if (isRibbonOpen) "Collapse ribbon" else "Expand ribbon",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(Modifier.width(2.dp))

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuickBarIcon(Icons.Default.Add, "New Slide", "pptx_quick_new_slide", onAddSlideClick)
                    QuickBarIcon(Icons.Default.Palette, "Theme", "pptx_quick_theme", onOpenThemePicker)
                    QuickBarIcon(Icons.Default.Dashboard, "Layout", "pptx_quick_layout", onOpenLayoutPicker)
                    QuickBarIcon(Icons.Default.FormatColorText, "Style", "pptx_quick_style", onOpenStylePicker)
                    QuickBarIcon(Icons.Default.TextFields, "Text Box", "pptx_quick_textbox", onQuickInsertTextBox)
                    QuickBarIcon(Icons.Default.AddPhotoAlternate, "Picture", "pptx_quick_picture", onQuickInsertPicture)
                    QuickBarIcon(Icons.Default.Category, "Shapes", "pptx_quick_shapes", onQuickInsertShape)
                    QuickBarIcon(Icons.Default.TableChart, "Table", "pptx_quick_table", onQuickInsertTable)
                    QuickBarIcon(
                        icon = Icons.Default.Brush,
                        label = "Draw",
                        testTag = "pptx_quick_draw",
                        highlighted = drawTool != PptxDrawTool.NONE,
                        onClick = onQuickToggleDraw
                    )
                }
            }
        }
    }
}

@Composable
private fun StripBadgeButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (active) BurntOrange.copy(alpha = 0.18f) else Color.Transparent,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) BurntOrange else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) BurntOrange else Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun QuickBarIcon(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    highlighted: Boolean = false
) {
    Surface(
        onClick = onClick,
        color = if (highlighted) BurntOrange.copy(alpha = 0.22f) else Color.Transparent,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) BurntOrange else Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) BurntOrange else Color.White.copy(alpha = 0.72f)
            )
        }
    }
}
