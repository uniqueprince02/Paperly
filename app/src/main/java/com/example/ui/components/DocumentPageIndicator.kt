package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BurntOrange
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Right-edge slim vertical glass pill showing "X / Total", supporting:
 * - Auto-fade to 0.25 alpha after 2 seconds idle (respecting reduceMotion)
 * - Smooth 60fps vertical drag scrubber with floating live page bubble & optional thumbnail
 * - Tap -> "Go to page" dialog (1..total validation)
 * - Full RTL & safe-area awareness + TalkBack description ("Page X of Y")
 */
@Composable
fun BoxScope.DocumentPageIndicator(
    currentPageOneBased: Int,
    totalPages: Int,
    isDark: Boolean,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
    onSelectPageZeroBased: (Int) -> Unit,
    modifier: Modifier = Modifier,
    thumbnailLoader: (suspend (zeroBasedIndex: Int) -> Bitmap?)? = null,
    externalGoToDialogOpen: Boolean = false,
    onDismissExternalGoToDialog: () -> Unit = {}
) {
    if (totalPages <= 0) return

    val safeCurrent = currentPageOneBased.coerceIn(1, totalPages)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(((safeCurrent - 1f) / (totalPages - 1).coerceAtLeast(1)).coerceIn(0f, 1f)) }
    var dragPreviewPage by remember(safeCurrent) { mutableIntStateOf(safeCurrent) }
    var showGoToDialog by remember { mutableStateOf(false) }
    var trackHeightPx by remember { mutableFloatStateOf(1f) }
    var isActive by remember { mutableStateOf(true) }

    LaunchedEffect(externalGoToDialogOpen) {
        if (externalGoToDialogOpen) {
            showGoToDialog = true
        }
    }

    // Wake indicator when page changes or drag occurs, then auto-fade to 0.25 after 2s idle
    LaunchedEffect(safeCurrent, isDragging, showGoToDialog, totalPages) {
        isActive = true
        if (!isDragging && !showGoToDialog && totalPages > 1) {
            delay(2000L)
            isActive = false
        }
    }

    val targetAlpha = when {
        totalPages <= 1 -> 0.85f
        isDragging || showGoToDialog || isActive -> 0.96f
        reduceMotion -> 0.80f
        else -> 0.25f
    }
    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = if (reduceMotion || isActive) 120 else 320),
        label = "pageIndicatorAlpha"
    )

    val displayPage = if (isDragging) dragPreviewPage else safeCurrent
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()

    val pillBg = when {
        reduceTransparency -> MaterialTheme.colorScheme.surfaceContainerHigh
        isDark -> Color(0xCC241E1A)
        else -> Color(0xDCFFFFFF)
    }
    val pillBorder = if (isDark) Color.White.copy(alpha = 0.20f) else BurntOrange.copy(alpha = 0.28f)

    // Floating drag preview bubble + optional page thumbnail next to finger
    val dragThumbnail by produceState<Bitmap?>(
        initialValue = null,
        key1 = isDragging,
        key2 = dragPreviewPage,
        key3 = totalPages
    ) {
        if (isDragging && thumbnailLoader != null) {
            value = runCatching { thumbnailLoader(dragPreviewPage - 1) }.getOrNull()
        } else {
            value = null
        }
    }

    Row(
        modifier = modifier
            .align(Alignment.CenterEnd)
            .padding(end = 6.dp)
            .padding(safePadding)
            .alpha(animatedAlpha),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnimatedVisibility(
            visible = isDragging,
            enter = fadeIn(tween(if (reduceMotion) 0 else 100)),
            exit = fadeOut(tween(if (reduceMotion) 0 else 140))
        ) {
            Surface(
                color = pillBg,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, pillBorder),
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val bmp = dragThumbnail
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Page $dragPreviewPage preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(width = 74.dp, height = 98.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                        )
                    }
                    Text(
                        text = "$dragPreviewPage / $totalPages",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Right-edge scrubber track & compact glass pill (>= 48dp touch area)
        Box(
            modifier = Modifier
                .width(48.dp)
                .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(totalPages) {
                    if (totalPages <= 1) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            isDragging = true
                            val frac = (startOffset.y / trackHeightPx).coerceIn(0f, 1f)
                            dragFraction = frac
                            val targetZero = ((totalPages - 1) * frac).roundToInt().coerceIn(0, totalPages - 1)
                            dragPreviewPage = targetZero + 1
                            onSelectPageZeroBased(targetZero)
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val nextFrac = (dragFraction + dragAmount / (trackHeightPx * 2.2f).coerceAtLeast(180f)).coerceIn(0f, 1f)
                            dragFraction = nextFrac
                            val targetZero = ((totalPages - 1) * nextFrac).roundToInt().coerceIn(0, totalPages - 1)
                            if (targetZero + 1 != dragPreviewPage) {
                                dragPreviewPage = targetZero + 1
                                onSelectPageZeroBased(targetZero)
                            }
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false }
                    )
                },
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                color = pillBg,
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(1.dp, pillBorder),
                shadowElevation = 5.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(99.dp))
                    .clickable(enabled = totalPages > 1) { showGoToDialog = true }
                    .semantics {
                        contentDescription = "Page $safeCurrent of $totalPages"
                    }
                    .testTag("document_page_indicator_pill")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "$displayPage",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = BurntOrange
                    )
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                    Text(
                        text = "$totalPages",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showGoToDialog) {
        GoToPageDialog(
            currentPageOneBased = safeCurrent,
            totalPages = totalPages,
            onConfirmZeroBased = { zeroIdx ->
                showGoToDialog = false
                onDismissExternalGoToDialog()
                onSelectPageZeroBased(zeroIdx)
            },
            onDismiss = {
                showGoToDialog = false
                onDismissExternalGoToDialog()
            }
        )
    }
}

@Composable
fun GoToPageDialog(
    currentPageOneBased: Int,
    totalPages: Int,
    onConfirmZeroBased: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var pageInput by remember(currentPageOneBased) { mutableStateOf(currentPageOneBased.toString()) }
    val parsed = pageInput.toIntOrNull()
    val isValid = parsed != null && parsed in 1..totalPages

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Go to page", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter a page number between 1 and $totalPages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { raw -> pageInput = raw.filter { it.isDigit() } },
                    label = { Text("Page (1–$totalPages)") },
                    singleLine = true,
                    isError = pageInput.isNotEmpty() && !isValid,
                    supportingText = {
                        if (pageInput.isNotEmpty() && !isValid) {
                            Text("Must be 1 to $totalPages", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            if (isValid && parsed != null) {
                                onConfirmZeroBased(parsed - 1)
                            }
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goto_page_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (parsed != null) onConfirmZeroBased(parsed - 1) },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                modifier = Modifier.testTag("goto_page_confirm_button")
            ) {
                Text("Go")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

fun Modifier.documentPageKeyShortcuts(
    currentZeroBased: Int,
    totalPages: Int,
    onSelectPageZeroBased: (Int) -> Unit,
    onOpenGoToDialog: () -> Unit
): Modifier = this.onPreviewKeyEvent { event ->
    if (event.type != KeyEventType.KeyDown || totalPages <= 1) return@onPreviewKeyEvent false
    when {
        event.key == Key.PageDown -> {
            onSelectPageZeroBased((currentZeroBased + 1).coerceAtMost(totalPages - 1))
            true
        }
        event.key == Key.PageUp -> {
            onSelectPageZeroBased((currentZeroBased - 1).coerceAtLeast(0))
            true
        }
        event.key == Key.MoveHome -> {
            onSelectPageZeroBased(0)
            true
        }
        event.key == Key.MoveEnd -> {
            onSelectPageZeroBased(totalPages - 1)
            true
        }
        event.key == Key.G && event.isCtrlPressed -> {
            onOpenGoToDialog()
            true
        }
        else -> false
    }
}
