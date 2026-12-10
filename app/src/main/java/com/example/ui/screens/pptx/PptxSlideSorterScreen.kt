package com.example.ui.screens.pptx

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PptxSlide
import com.example.service.SlideBitmapRenderer
import com.example.ui.theme.BurntOrange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PptxSlideSorterScreen(
    slides: List<PptxSlide>,
    currentSlideIndex: Int,
    canPasteSlides: Boolean,
    onOpenSlide: (Int) -> Unit,
    onAddSlide: () -> Unit,
    onDuplicateSlides: (Set<Int>) -> Unit,
    onCopySlides: (Set<Int>) -> Unit,
    onPasteSlides: () -> Unit,
    onDeleteSlides: (Set<Int>) -> Unit,
    onToggleHideSlides: (Set<Int>) -> Unit,
    onMoveSlide: (fromIdx: Int, toIdx: Int) -> Unit,
    onClose: () -> Unit
) {
    var selectedIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    val hasSelection = selectedIndices.isNotEmpty()

    BackHandler {
        if (hasSelection) selectedIndices = emptySet() else onClose()
    }

    Scaffold(
        containerColor = Color(0xFF151618),
        contentColor = Color.White,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E2023))
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (hasSelection) selectedIndices = emptySet() else onClose()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pptx_sorter_close")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Slide Sorter", tint = Color.White)
                    }
                    Text(
                        text = if (hasSelection) "${selectedIndices.size} selected" else "Slide Sorter (${slides.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onAddSlide,
                        colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                        modifier = Modifier.testTag("pptx_sorter_add_slide")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("New")
                    }
                }
                HorizontalDivider(color = Color(0xFF2E3238))
            }
        },
        bottomBar = {
            if (hasSelection || canPasteSlides) {
                Surface(
                    color = Color(0xFF1E2023),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasSelection) {
                            IconButton(
                                onClick = {
                                    onCopySlides(selectedIndices)
                                    selectedIndices = emptySet()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy slides", tint = Color.White)
                            }
                            IconButton(
                                onClick = {
                                    onDuplicateSlides(selectedIndices)
                                    selectedIndices = emptySet()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Duplicate slides", tint = Color.White)
                            }
                            val anyVisible = selectedIndices.any { idx -> slides.getOrNull(idx)?.isHidden == false }
                            IconButton(
                                onClick = {
                                    onToggleHideSlides(selectedIndices)
                                    selectedIndices = emptySet()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (anyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Toggle hide slide",
                                    tint = Color.White
                                )
                            }
                            if (slides.size > selectedIndices.size) {
                                IconButton(
                                    onClick = {
                                        onDeleteSlides(selectedIndices)
                                        selectedIndices = emptySet()
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete slides", tint = Color(0xFFFF8A80))
                                }
                            }
                        }
                        if (canPasteSlides) {
                            IconButton(
                                onClick = onPasteSlides,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste slides", tint = BurntOrange)
                            }
                        }
                    }
                }
            }
        }
    ) { inner ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
        ) {
            val cols = when {
                maxWidth >= 900.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(slides, key = { idx, s -> "${s.id}_$idx" }) { idx, slide ->
                    val ratio = (slide.slideWidthPt / slide.slideHeightPt.coerceAtLeast(1f)).coerceIn(0.6f, 2.2f)
                    val isSelected = idx in selectedIndices
                    val isCurrent = idx == currentSlideIndex
                    val thumb by produceState<Bitmap?>(initialValue = null, slide) {
                        value = withContext(Dispatchers.Default) {
                            SlideBitmapRenderer.render(slide, width = 420)
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                width = if (isSelected || isCurrent) 2.5.dp else 1.dp,
                                color = when {
                                    isSelected -> Color(0xFF38BDF8)
                                    isCurrent -> BurntOrange
                                    else -> Color.White.copy(alpha = 0.2f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(ratio)
                                .alpha(if (slide.isHidden) 0.5f else 1f)
                                .clickable {
                                    if (hasSelection) {
                                        selectedIndices = if (idx in selectedIndices) {
                                            selectedIndices - idx
                                        } else {
                                            selectedIndices + idx
                                        }
                                    } else {
                                        onOpenSlide(idx)
                                    }
                                }
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                val bmp = thumb
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Slide ${idx + 1}",
                                        contentScale = ContentScale.FillBounds,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(bottomEnd = 6.dp),
                                    color = Color.Black.copy(alpha = 0.72f),
                                    modifier = Modifier.align(Alignment.TopStart)
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (slide.isHidden) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color.Black.copy(alpha = 0.75f),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(Icons.Default.VisibilityOff, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                            Text("Hidden", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        selectedIndices = if (idx in selectedIndices) {
                                            selectedIndices - idx
                                        } else {
                                            selectedIndices + idx
                                        }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Select slide ${idx + 1}",
                                        tint = if (isSelected) Color(0xFF38BDF8) else Color.Black.copy(alpha = 0.4f),
                                        modifier = Modifier
                                            .size(22.dp)
                                            .background(Color.White.copy(alpha = 0.85f), CircleShape)
                                    )
                                }
                            }
                        }

                        // Reorder & title bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { if (idx > 0) onMoveSlide(idx, idx - 1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Move earlier",
                                    tint = if (idx > 0) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.25f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = slide.title.ifBlank { "Slide ${idx + 1}" },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { if (idx < slides.lastIndex) onMoveSlide(idx, idx + 1) },
                                enabled = idx < slides.lastIndex,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Move later",
                                    tint = if (idx < slides.lastIndex) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.25f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
