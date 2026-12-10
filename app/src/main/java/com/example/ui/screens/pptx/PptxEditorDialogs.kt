package com.example.ui.screens.pptx

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PptxSlide
import com.example.model.SlideLayoutType
import com.example.model.SlideShapeKind
import com.example.model.SlideVisualElement
import com.example.ui.theme.BurntOrange
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PptxLayoutPickerSheet(
    title: String,
    selectedLayout: SlideLayoutType?,
    onSelectLayout: (SlideLayoutType) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1F2227),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                items(SlideLayoutType.entries) { layout ->
                    val isSel = layout == selectedLayout
                    Surface(
                        onClick = { onSelectLayout(layout) },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF282C33),
                        border = BorderStroke(
                            width = if (isSel) 2.dp else 1.dp,
                            color = if (isSel) BurntOrange else Color.White.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier.testTag("pptx_layout_${layout.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Miniature layout wireframe preview
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .background(Color(0xFF1A1D22), RoundedCornerShape(6.dp))
                                    .padding(6.dp)
                            ) {
                                when (layout) {
                                    SlideLayoutType.TITLE_SLIDE -> {
                                        Box(Modifier.fillMaxWidth(0.7f).height(8.dp).align(Alignment.Center).background(BurntOrange))
                                    }
                                    SlideLayoutType.SECTION_HEADER -> {
                                        Box(Modifier.fillMaxWidth().height(16.dp).align(Alignment.TopStart).background(BurntOrange.copy(alpha = 0.8f)))
                                    }
                                    SlideLayoutType.TWO_CONTENT, SlideLayoutType.COMPARISON -> {
                                        Row(Modifier.fillMaxWidth().height(26.dp).align(Alignment.BottomStart), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Box(Modifier.weight(1f).height(26.dp).background(Color.White.copy(alpha = 0.25f)))
                                            Box(Modifier.weight(1f).height(26.dp).background(Color.White.copy(alpha = 0.25f)))
                                        }
                                    }
                                    SlideLayoutType.BLANK -> Unit
                                    else -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Box(Modifier.fillMaxWidth(0.6f).height(6.dp).background(BurntOrange))
                                            Box(Modifier.fillMaxWidth().height(18.dp).background(Color.White.copy(alpha = 0.22f)))
                                        }
                                    }
                                }
                            }
                            Text(
                                text = layout.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = layout.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

private val ShapeCatalog = listOf(
    "Basic Shapes" to listOf(
        SlideShapeKind.RECTANGLE to "Rectangle",
        SlideShapeKind.ROUND_RECT to "Rounded Rect",
        SlideShapeKind.ELLIPSE to "Circle / Oval",
        SlideShapeKind.TRIANGLE to "Triangle",
        SlideShapeKind.RIGHT_TRIANGLE to "Right Tri",
        SlideShapeKind.DIAMOND to "Diamond",
        SlideShapeKind.PARALLELOGRAM to "Parallelogram",
        SlideShapeKind.TRAPEZOID to "Trapezoid",
        SlideShapeKind.PENTAGON to "Pentagon",
        SlideShapeKind.HEXAGON to "Hexagon"
    ),
    "Lines & Block Arrows" to listOf(
        SlideShapeKind.LINE to "Line",
        SlideShapeKind.ARROW_RIGHT to "Right Arrow",
        SlideShapeKind.ARROW_LEFT to "Left Arrow",
        SlideShapeKind.ARROW_UP to "Up Arrow",
        SlideShapeKind.ARROW_DOWN to "Down Arrow",
        SlideShapeKind.DOUBLE_ARROW_H to "Double Arrow"
    ),
    "Flowchart, Callouts & Stars" to listOf(
        SlideShapeKind.FLOWCHART_PROCESS to "Process",
        SlideShapeKind.FLOWCHART_DECISION to "Decision",
        SlideShapeKind.FLOWCHART_TERMINATOR to "Terminator",
        SlideShapeKind.CALLOUT_RECT to "Rect Callout",
        SlideShapeKind.CALLOUT_OVAL to "Oval Callout",
        SlideShapeKind.CLOUD to "Cloud",
        SlideShapeKind.STAR to "5-Point Star",
        SlideShapeKind.STAR_8 to "8-Point Star",
        SlideShapeKind.BRACE_LEFT to "Left Brace",
        SlideShapeKind.BRACE_RIGHT to "Right Brace"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PptxShapeGallerySheet(
    onSelectShape: (SlideShapeKind) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1F2227),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Insert Shape",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            ShapeCatalog.forEach { (category, items) ->
                Text(
                    text = category,
                    style = MaterialTheme.typography.labelMedium,
                    color = BurntOrange,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Wrap cleanly via 2-3 column grid inside Column if many
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        items.chunked(3).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                rowItems.forEach { (kind, label) ->
                                    Surface(
                                        onClick = { onSelectShape(kind) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF2B2F37),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("pptx_shape_${kind.name.lowercase()}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun PptxTableSizeDialog(
    onConfirm: (rows: Int, cols: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var rows by remember { mutableIntStateOf(3) }
    var cols by remember { mutableIntStateOf(4) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Table ($rows × $cols)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tap a grid square to pick table dimensions:",
                    style = MaterialTheme.typography.bodySmall
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 1..6) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 1..6) {
                                val selected = r <= rows && c <= cols
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(
                                            if (selected) BurntOrange else Color.Gray.copy(alpha = 0.25f),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .clickable {
                                            rows = r
                                            cols = c
                                        }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(rows, cols) },
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                modifier = Modifier.testTag("pptx_table_insert_confirm")
            ) { Text("Insert $rows×$cols") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PptxNotesSheet(
    slide: PptxSlide,
    isEditMode: Boolean,
    onSaveNotes: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(slide.id, slide.notes) { mutableStateOf(slide.notes) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1F2227),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Slide ${slide.index} • Speaker Notes",
                    style = MaterialTheme.typography.titleMedium,
                    color = BurntOrange,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            if (isEditMode) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Type presenter notes for this slide...") },
                    minLines = 4,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pptx_notes_editor_field")
                )
                Button(
                    onClick = {
                        onSaveNotes(draft)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pptx_notes_save_button")
                ) {
                    Text("Save Notes")
                }
            } else {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(slide.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        slide.bodyLines.forEach { line ->
                            Text("• $line", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (slide.notes.isNotBlank()) {
                            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Color.White.copy(alpha = 0.14f))
                            Text(slide.notes, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text(
                                "No speaker notes recorded for this slide.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PptxCommentsSheet(
    slide: PptxSlide,
    isEditMode: Boolean,
    onAddComment: (String) -> Unit,
    onDeleteComment: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1F2227),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Slide ${slide.index} Comments (${slide.comments.size})",
                style = MaterialTheme.typography.titleMedium,
                color = BurntOrange,
                fontWeight = FontWeight.Bold
            )

            if (slide.comments.isEmpty()) {
                Text(
                    text = "No comments yet on this slide.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            } else {
                slide.comments.forEach { comment ->
                    Surface(
                        color = Color(0xFF282B32),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = comment.author,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BurntOrange,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = comment.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White
                                )
                            }
                            if (isEditMode) {
                                IconButton(
                                    onClick = { onDeleteComment(comment.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete comment", tint = Color(0xFFFF8A80))
                                }
                            }
                        }
                    }
                }
            }

            if (isEditMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Add a review comment...") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pptx_comment_input")
                    )
                    IconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onAddComment(draft)
                                draft = ""
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pptx_comment_send")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Post comment", tint = BurntOrange)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun PptxLinkAndAltTextDialog(
    initialUrl: String,
    initialAltText: String,
    onSave: (url: String?, altText: String) -> Unit,
    onDismiss: () -> Unit
) {
    var url by remember { mutableStateOf(initialUrl) }
    var alt by remember { mutableStateOf(initialAltText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hyperlink & Alt Text") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Hyperlink URL (optional)") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = alt,
                    onValueChange = { alt = it },
                    label = { Text("Accessibility Alt Text") },
                    placeholder = { Text("Describe object for screen readers") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(url.trim().takeIf { it.isNotEmpty() }, alt.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange)
            ) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PptxPictureCropDialog(
    picture: SlideVisualElement.PictureElement,
    onApplyCrop: (l: Float, t: Float, r: Float, b: Float) -> Unit,
    onDismiss: () -> Unit
) {
    var left by remember { mutableFloatStateOf(picture.cropLeftFrac) }
    var top by remember { mutableFloatStateOf(picture.cropTopFrac) }
    var right by remember { mutableFloatStateOf(picture.cropRightFrac) }
    var bottom by remember { mutableFloatStateOf(picture.cropBottomFrac) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Crop Picture Edges") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CropSliderRow("Left", left) { left = it.coerceAtMost(0.75f - right) }
                CropSliderRow("Top", top) { top = it.coerceAtMost(0.75f - bottom) }
                CropSliderRow("Right", right) { right = it.coerceAtMost(0.75f - left) }
                CropSliderRow("Bottom", bottom) { bottom = it.coerceAtMost(0.75f - top) }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApplyCrop(left, top, right, bottom) },
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange)
            ) { Text("Apply Crop") }
        },
        dismissButton = {
            TextButton(
                onClick = { onApplyCrop(0f, 0f, 0f, 0f) }
            ) { Text("Reset") }
        }
    )
}

@Composable
private fun CropSliderRow(label: String, value: Float, onValueChange: (Float) -> Unit) {
    Column {
        Text("$label: ${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..0.45f,
            colors = SliderDefaults.colors(thumbColor = BurntOrange, activeTrackColor = BurntOrange)
        )
    }
}
