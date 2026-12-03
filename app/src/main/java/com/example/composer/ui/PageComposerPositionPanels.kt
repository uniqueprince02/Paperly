package com.example.composer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.composer.engine.PageComposerEngine
import com.example.composer.model.GroupAlignType
import com.example.composer.model.PageComposerConstants
import com.example.composer.model.RelativeAlignMode
import com.example.composer.model.RelativeExtraAction
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.liquidGlassSurface
import com.example.ui.theme.BurntOrange
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class ComposerBottomPanel {
    NONE,
    POSITION,
    RELATIVE_POSITION
}

@Composable
fun ComposerPositionPanelsHost(
    activePanel: ComposerBottomPanel,
    stepPx: Int,
    readoutXMm: Float,
    readoutYMm: Float,
    selectedCount: Int,
    eligibleUnlockedCount: Int,
    isDark: Boolean,
    reduceTransparency: Boolean,
    reduceMotion: Boolean = false,
    onStepChange: (Int) -> Unit,
    onNudgePx: (Int, Int) -> Unit,
    onRelativeAlign: (GroupAlignType, RelativeAlignMode, Boolean) -> Unit,
    onRelativeExtra: (RelativeExtraAction, RelativeAlignMode, Boolean) -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit
) {
    val animDuration = if (reduceMotion) 0 else 200
    AnimatedVisibility(
        visible = activePanel != ComposerBottomPanel.NONE,
        enter = slideInVertically(tween(animDuration)) { it / 2 } + fadeIn(tween(animDuration)),
        exit = slideOutVertically(tween(animDuration)) { it / 2 } + fadeOut(tween(animDuration))
    ) {
        when (activePanel) {
            ComposerBottomPanel.POSITION -> {
                PositionPanel(
                    stepPx = stepPx,
                    readoutXMm = readoutXMm,
                    readoutYMm = readoutYMm,
                    isDark = isDark,
                    reduceTransparency = reduceTransparency,
                    onStepChange = onStepChange,
                    onNudgePx = onNudgePx,
                    onApply = onApply,
                    onCancel = onCancel
                )
            }
            ComposerBottomPanel.RELATIVE_POSITION -> {
                RelativePositionPanel(
                    selectedCount = selectedCount,
                    eligibleUnlockedCount = eligibleUnlockedCount,
                    isDark = isDark,
                    reduceTransparency = reduceTransparency,
                    onAlign = onRelativeAlign,
                    onExtra = onRelativeExtra,
                    onApply = onApply,
                    onCancel = onCancel
                )
            }
            ComposerBottomPanel.NONE -> Unit
        }
    }
}

@Composable
private fun PanelShellWithActions(
    isDark: Boolean,
    reduceTransparency: Boolean,
    applyTag: String,
    cancelTag: String,
    onApply: () -> Unit,
    onCancel: () -> Unit,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .height(IntrinsicSize.Min)
            .liquidGlassSurface(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                cornerRadius = 22.dp,
                elevation = 8.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 8.dp)
        ) {
            content()
        }

        VerticalDivider(
            color = glassBarHairlineColor(isDark),
            modifier = Modifier.fillMaxHeight()
        )

        Column(
            modifier = Modifier
                .width(62.dp)
                .fillMaxHeight()
                .background(BurntOrange.copy(alpha = if (isDark) 0.16f else 0.10f))
                .padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            RoundGlassActionButton(
                contentDescription = "Apply changes",
                testTag = applyTag,
                isDark = isDark,
                filledAccent = true,
                onClick = onApply
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.height(8.dp))

            RoundGlassActionButton(
                contentDescription = "Cancel changes",
                testTag = cancelTag,
                isDark = isDark,
                filledAccent = false,
                onClick = onCancel
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    tint = BurntOrange,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun PositionPanel(
    stepPx: Int,
    readoutXMm: Float,
    readoutYMm: Float,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onStepChange: (Int) -> Unit,
    onNudgePx: (Int, Int) -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit
) {
    val clampedStep = stepPx.coerceIn(
        PageComposerConstants.POSITION_MIN_PX,
        PageComposerConstants.POSITION_MAX_PX
    )
    val mmPerStep = PageComposerEngine.canvasPxToMm(clampedStep.toFloat())
    val xPx = PageComposerEngine.mmToCanvasPx(readoutXMm).roundToInt()
    val yPx = PageComposerEngine.mmToCanvasPx(readoutYMm).roundToInt()

    PanelShellWithActions(
        isDark = isDark,
        reduceTransparency = reduceTransparency,
        applyTag = "position_panel_apply",
        cancelTag = "position_panel_cancel",
        onApply = onApply,
        onCancel = onCancel
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildAnnotatedString {
                            append("Move by : ")
                            withStyle(SpanStyle(color = BurntOrange, fontWeight = FontWeight.Bold)) {
                                append("${clampedStep}px")
                            }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = "$clampedStep px = ${String.format("%.2f", mmPerStep)} mm",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
                ) {
                    Text(
                        text = "X ${xPx}px (${String.format("%.1f", readoutXMm)}mm)\nY ${yPx}px (${String.format("%.1f", readoutYMm)}mm)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("position_xy_readout")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoundGlassActionButton(
                    contentDescription = "Decrease move step by 1 px",
                    testTag = "position_step_minus",
                    isDark = isDark,
                    enabled = clampedStep > PageComposerConstants.POSITION_MIN_PX,
                    onClick = { onStepChange((clampedStep - 1).coerceAtLeast(PageComposerConstants.POSITION_MIN_PX)) }
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = null,
                        tint = BurntOrange,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Slider(
                    value = clampedStep.toFloat(),
                    onValueChange = {
                        onStepChange(
                            it.roundToInt().coerceIn(
                                PageComposerConstants.POSITION_MIN_PX,
                                PageComposerConstants.POSITION_MAX_PX
                            )
                        )
                    },
                    valueRange = PageComposerConstants.POSITION_MIN_PX.toFloat()..PageComposerConstants.POSITION_MAX_PX.toFloat(),
                    steps = PageComposerConstants.POSITION_MAX_PX - PageComposerConstants.POSITION_MIN_PX - 1,
                    colors = SliderDefaults.colors(
                        thumbColor = BurntOrange,
                        activeTrackColor = BurntOrange,
                        inactiveTrackColor = BurntOrange.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("position_step_slider")
                )

                RoundGlassActionButton(
                    contentDescription = "Increase move step by 1 px",
                    testTag = "position_step_plus",
                    isDark = isDark,
                    enabled = clampedStep < PageComposerConstants.POSITION_MAX_PX,
                    onClick = { onStepChange((clampedStep + 1).coerceAtMost(PageComposerConstants.POSITION_MAX_PX)) }
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = BurntOrange,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HoldRepeatRoundGlassButton(
                    contentDescription = "Move left by $clampedStep pixels",
                    testTag = "position_nudge_left",
                    isDark = isDark,
                    onRepeatMove = { onNudgePx(-clampedStep, 0) }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = BurntOrange,
                        modifier = Modifier.size(24.dp)
                    )
                }

                HoldRepeatRoundGlassButton(
                    contentDescription = "Move right by $clampedStep pixels",
                    testTag = "position_nudge_right",
                    isDark = isDark,
                    onRepeatMove = { onNudgePx(clampedStep, 0) }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = BurntOrange,
                        modifier = Modifier.size(24.dp)
                    )
                }

                HoldRepeatRoundGlassButton(
                    contentDescription = "Move up by $clampedStep pixels",
                    testTag = "position_nudge_up",
                    isDark = isDark,
                    onRepeatMove = { onNudgePx(0, -clampedStep) }
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = null,
                        tint = BurntOrange,
                        modifier = Modifier.size(24.dp)
                    )
                }

                HoldRepeatRoundGlassButton(
                    contentDescription = "Move down by $clampedStep pixels",
                    testTag = "position_nudge_down",
                    isDark = isDark,
                    onRepeatMove = { onNudgePx(0, clampedStep) }
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = BurntOrange,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun RelativePositionPanel(
    selectedCount: Int,
    eligibleUnlockedCount: Int,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onAlign: (GroupAlignType, RelativeAlignMode, Boolean) -> Unit,
    onExtra: (RelativeExtraAction, RelativeAlignMode, Boolean) -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit
) {
    var mode by remember { mutableStateOf(RelativeAlignMode.TO_PAGE) }
    var toMargins by remember { mutableStateOf(false) }
    var tooltipText by remember { mutableStateOf<String?>(null) }

    val canAlignSelection = eligibleUnlockedCount >= 2

    PanelShellWithActions(
        isDark = isDark,
        reduceTransparency = reduceTransparency,
        applyTag = "relative_panel_apply",
        cancelTag = "relative_panel_cancel",
        onApply = onApply,
        onCancel = onCancel
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = mode == RelativeAlignMode.TO_PAGE,
                    onClick = { mode = RelativeAlignMode.TO_PAGE },
                    label = { Text("To page") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BurntOrange.copy(alpha = 0.18f),
                        selectedLabelColor = BurntOrange
                    ),
                    modifier = Modifier.testTag("relative_mode_page")
                )

                FilterChip(
                    selected = mode == RelativeAlignMode.TO_SELECTION,
                    enabled = canAlignSelection,
                    onClick = {
                        if (canAlignSelection) {
                            mode = RelativeAlignMode.TO_SELECTION
                        }
                    },
                    label = { Text("To selection") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BurntOrange.copy(alpha = 0.18f),
                        selectedLabelColor = BurntOrange
                    ),
                    modifier = Modifier.testTag("relative_mode_selection")
                )

                if (mode == RelativeAlignMode.TO_PAGE) {
                    FilterChip(
                        selected = toMargins,
                        onClick = { toMargins = !toMargins },
                        label = { Text("To margins") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BurntOrange.copy(alpha = 0.18f),
                            selectedLabelColor = BurntOrange
                        ),
                        modifier = Modifier.testTag("relative_to_margins_toggle")
                    )
                }
            }

            if (tooltipText != null) {
                Text(
                    text = tooltipText.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = BurntOrange,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val scopeTarget = when {
                mode == RelativeAlignMode.TO_SELECTION && canAlignSelection -> "to selection"
                toMargins -> "to page margins"
                else -> "to page"
            }

            // Row 1: Horizontal alignments (Left, Center H, Right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RelativeAlignGlassButton(
                    alignType = GroupAlignType.LEFT,
                    tooltip = "Align left edge $scopeTarget",
                    testTag = "relative_align_left",
                    isDark = isDark,
                    onHint = { tooltipText = it },
                    onClick = { onAlign(GroupAlignType.LEFT, mode, toMargins) }
                )
                RelativeAlignGlassButton(
                    alignType = GroupAlignType.CENTER_H,
                    tooltip = "Align $scopeTarget centre horizontally",
                    testTag = "relative_align_center_h",
                    isDark = isDark,
                    onHint = { tooltipText = it },
                    onClick = { onAlign(GroupAlignType.CENTER_H, mode, toMargins) }
                )
                RelativeAlignGlassButton(
                    alignType = GroupAlignType.RIGHT,
                    tooltip = "Align right edge $scopeTarget",
                    testTag = "relative_align_right",
                    isDark = isDark,
                    onHint = { tooltipText = it },
                    onClick = { onAlign(GroupAlignType.RIGHT, mode, toMargins) }
                )
            }

            // Row 2: Vertical alignments (Top, Center V, Bottom)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RelativeAlignGlassButton(
                    alignType = GroupAlignType.TOP,
                    tooltip = "Align top edge $scopeTarget",
                    testTag = "relative_align_top",
                    isDark = isDark,
                    onHint = { tooltipText = it },
                    onClick = { onAlign(GroupAlignType.TOP, mode, toMargins) }
                )
                RelativeAlignGlassButton(
                    alignType = GroupAlignType.CENTER_V,
                    tooltip = "Align $scopeTarget centre vertically",
                    testTag = "relative_align_center_v",
                    isDark = isDark,
                    onHint = { tooltipText = it },
                    onClick = { onAlign(GroupAlignType.CENTER_V, mode, toMargins) }
                )
                RelativeAlignGlassButton(
                    alignType = GroupAlignType.BOTTOM,
                    tooltip = "Align bottom edge $scopeTarget",
                    testTag = "relative_align_bottom",
                    isDark = isDark,
                    onHint = { tooltipText = it },
                    onClick = { onAlign(GroupAlignType.BOTTOM, mode, toMargins) }
                )
            }

            HorizontalDivider(color = glassBarHairlineColor(isDark))

            // Extra actions: Centre on page always, plus Distribute H / Distribute V / Same size for >= 3 selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = false,
                    onClick = { onExtra(RelativeExtraAction.CENTER_BOTH, mode, toMargins) },
                    label = { Text("Centre on page") },
                    modifier = Modifier.testTag("relative_center_both")
                )
                if (selectedCount >= 3) {
                    FilterChip(
                        selected = false,
                        onClick = { onExtra(RelativeExtraAction.DISTRIBUTE_H, mode, toMargins) },
                        label = { Text("Distribute horizontally") },
                        modifier = Modifier.testTag("relative_distribute_h")
                    )
                    FilterChip(
                        selected = false,
                        onClick = { onExtra(RelativeExtraAction.DISTRIBUTE_V, mode, toMargins) },
                        label = { Text("Distribute vertically") },
                        modifier = Modifier.testTag("relative_distribute_v")
                    )
                    FilterChip(
                        selected = false,
                        onClick = { onExtra(RelativeExtraAction.SAME_SIZE, mode, toMargins) },
                        label = { Text("Same size") },
                        modifier = Modifier.testTag("relative_same_size")
                    )
                }
            }
        }
    }
}

@Composable
private fun RoundGlassActionButton(
    contentDescription: String,
    testTag: String,
    isDark: Boolean,
    enabled: Boolean = true,
    filledAccent: Boolean = false,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = tween(80),
        label = "btnScale"
    )
    val fill = when {
        filledAccent -> BurntOrange
        isDark -> Color.White.copy(alpha = 0.10f)
        else -> Color.White.copy(alpha = 0.72f)
    }
    val borderColor = when {
        pressed && enabled -> BurntOrange
        filledAccent -> BurntOrange
        else -> BurntOrange.copy(alpha = 0.30f)
    }
    val borderWidth = if (pressed && enabled) 2.dp else 1.dp

    Box(
        modifier = Modifier
            .size(48.dp)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.42f
            }
            .clip(CircleShape)
            .background(fill, CircleShape)
            .border(borderWidth, borderColor, CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                onClick = onClick
            )
            .semantics {
                this.role = Role.Button
                this.contentDescription = contentDescription
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        icon()
    }
}

@Composable
private fun HoldRepeatRoundGlassButton(
    contentDescription: String,
    testTag: String,
    isDark: Boolean,
    onRepeatMove: () -> Unit,
    icon: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val latestMove by rememberUpdatedState(onRepeatMove)
    var pressed by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = tween(70),
        label = "holdScale"
    )
    val fill = if (isDark) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.76f)
    val ringColor = if (pressed) BurntOrange else BurntOrange.copy(alpha = 0.30f)
    val ringWidth = if (pressed) 2.5.dp else 1.dp

    Box(
        modifier = Modifier
            .size(48.dp)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(fill, CircleShape)
            .border(ringWidth, ringColor, CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    val repeatJob = scope.launch {
                        latestMove()
                        delay(350L)
                        var intervalMs = 60L
                        while (isActive) {
                            latestMove()
                            delay(intervalMs)
                            intervalMs = (intervalMs - 3L).coerceAtLeast(32L)
                        }
                    }
                    waitForUpOrCancellation()
                    repeatJob.cancel()
                    pressed = false
                }
            }
            .semantics {
                this.role = Role.Button
                this.contentDescription = contentDescription
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        icon()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RelativeAlignGlassButton(
    alignType: GroupAlignType,
    tooltip: String,
    testTag: String,
    isDark: Boolean,
    onHint: (String) -> Unit,
    onClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = tween(80),
        label = "relScale"
    )
    val fill = if (isDark) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.76f)
    val borderColor = if (pressed) BurntOrange else BurntOrange.copy(alpha = 0.30f)
    val borderWidth = if (pressed) 2.dp else 1.dp

    Box(
        modifier = Modifier
            .size(48.dp)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(fill, CircleShape)
            .border(borderWidth, borderColor, CircleShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                onClick = {
                    onHint(tooltip)
                    onClick()
                },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onHint(tooltip)
                }
            )
            .semantics {
                this.role = Role.Button
                this.contentDescription = tooltip
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        RelativeAlignVectorIcon(
            alignType = alignType,
            tint = BurntOrange,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun PositionOutwardArrowsIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val strokeW = size.minDimension * 0.085f
        val tip = size.minDimension * 0.16f
        val arm = size.minDimension * 0.39f

        // Center cross shafts
        drawLine(tint, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = strokeW, cap = StrokeCap.Round)
        drawLine(tint, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = strokeW, cap = StrokeCap.Round)

        // 4 outward arrowheads
        val heads = Path().apply {
            // Up
            moveTo(cx - tip, cy - arm + tip)
            lineTo(cx, cy - arm)
            lineTo(cx + tip, cy - arm + tip)
            // Down
            moveTo(cx - tip, cy + arm - tip)
            lineTo(cx, cy + arm)
            lineTo(cx + tip, cy + arm - tip)
            // Left
            moveTo(cx - arm + tip, cy - tip)
            lineTo(cx - arm, cy)
            lineTo(cx - arm + tip, cy + tip)
            // Right
            moveTo(cx + arm - tip, cy - tip)
            lineTo(cx + arm, cy)
            lineTo(cx + arm - tip, cy + tip)
        }
        drawPath(
            path = heads,
            color = tint,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun RelativeInwardArrowsIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val strokeW = size.minDimension * 0.085f
        val outer = size.minDimension * 0.42f
        val inner = size.minDimension * 0.16f
        val head = size.minDimension * 0.12f

        // Center dot
        drawCircle(color = tint, radius = strokeW * 0.7f, center = Offset(cx, cy))

        // 4 inward shafts
        drawLine(tint, Offset(cx, cy - outer), Offset(cx, cy - inner), strokeWidth = strokeW, cap = StrokeCap.Round)
        drawLine(tint, Offset(cx, cy + outer), Offset(cx, cy + inner), strokeWidth = strokeW, cap = StrokeCap.Round)
        drawLine(tint, Offset(cx - outer, cy), Offset(cx - inner, cy), strokeWidth = strokeW, cap = StrokeCap.Round)
        drawLine(tint, Offset(cx + outer, cy), Offset(cx + inner, cy), strokeWidth = strokeW, cap = StrokeCap.Round)

        // 4 inward arrowheads pointing toward center
        val heads = Path().apply {
            // Top arrow pointing down
            moveTo(cx - head, cy - inner - head)
            lineTo(cx, cy - inner)
            lineTo(cx + head, cy - inner - head)
            // Bottom arrow pointing up
            moveTo(cx - head, cy + inner + head)
            lineTo(cx, cy + inner)
            lineTo(cx + head, cy + inner + head)
            // Left arrow pointing right
            moveTo(cx - inner - head, cy - head)
            lineTo(cx - inner, cy)
            lineTo(cx - inner - head, cy + head)
            // Right arrow pointing left
            moveTo(cx + inner + head, cy - head)
            lineTo(cx + inner, cy)
            lineTo(cx + inner + head, cy + head)
        }
        drawPath(
            path = heads,
            color = tint,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun RelativeAlignVectorIcon(
    alignType: GroupAlignType,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = size.minDimension * 0.09f
        val pad = size.minDimension * 0.14f
        val head = size.minDimension * 0.15f
        val cy = h / 2f
        val cx = w / 2f

        when (alignType) {
            GroupAlignType.LEFT -> {
                drawLine(tint, Offset(pad, pad), Offset(pad, h - pad), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(tint, Offset(w - pad, cy), Offset(pad + strokeW * 1.4f, cy), strokeWidth = strokeW, cap = StrokeCap.Round)
                val p = Path().apply {
                    moveTo(pad + strokeW * 1.4f + head, cy - head)
                    lineTo(pad + strokeW * 1.4f, cy)
                    lineTo(pad + strokeW * 1.4f + head, cy + head)
                }
                drawPath(p, tint, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            GroupAlignType.RIGHT -> {
                drawLine(tint, Offset(w - pad, pad), Offset(w - pad, h - pad), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(tint, Offset(pad, cy), Offset(w - pad - strokeW * 1.4f, cy), strokeWidth = strokeW, cap = StrokeCap.Round)
                val p = Path().apply {
                    moveTo(w - pad - strokeW * 1.4f - head, cy - head)
                    lineTo(w - pad - strokeW * 1.4f, cy)
                    lineTo(w - pad - strokeW * 1.4f - head, cy + head)
                }
                drawPath(p, tint, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            GroupAlignType.CENTER_H -> {
                drawLine(tint, Offset(cx, pad), Offset(cx, h - pad), strokeWidth = strokeW, cap = StrokeCap.Round)
                val gap = strokeW * 1.5f
                drawLine(tint, Offset(pad * 0.6f, cy), Offset(cx - gap, cy), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(tint, Offset(w - pad * 0.6f, cy), Offset(cx + gap, cy), strokeWidth = strokeW, cap = StrokeCap.Round)
                val p = Path().apply {
                    moveTo(cx - gap - head * 0.85f, cy - head * 0.85f)
                    lineTo(cx - gap, cy)
                    lineTo(cx - gap - head * 0.85f, cy + head * 0.85f)
                    moveTo(cx + gap + head * 0.85f, cy - head * 0.85f)
                    lineTo(cx + gap, cy)
                    lineTo(cx + gap + head * 0.85f, cy + head * 0.85f)
                }
                drawPath(p, tint, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            GroupAlignType.TOP -> {
                drawLine(tint, Offset(pad, pad), Offset(w - pad, pad), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(tint, Offset(cx, h - pad), Offset(cx, pad + strokeW * 1.4f), strokeWidth = strokeW, cap = StrokeCap.Round)
                val p = Path().apply {
                    moveTo(cx - head, pad + strokeW * 1.4f + head)
                    lineTo(cx, pad + strokeW * 1.4f)
                    lineTo(cx + head, pad + strokeW * 1.4f + head)
                }
                drawPath(p, tint, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            GroupAlignType.BOTTOM -> {
                drawLine(tint, Offset(pad, h - pad), Offset(w - pad, h - pad), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(tint, Offset(cx, pad), Offset(cx, h - pad - strokeW * 1.4f), strokeWidth = strokeW, cap = StrokeCap.Round)
                val p = Path().apply {
                    moveTo(cx - head, h - pad - strokeW * 1.4f - head)
                    lineTo(cx, h - pad - strokeW * 1.4f)
                    lineTo(cx + head, h - pad - strokeW * 1.4f - head)
                }
                drawPath(p, tint, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            GroupAlignType.CENTER_V -> {
                drawLine(tint, Offset(pad, cy), Offset(w - pad, cy), strokeWidth = strokeW, cap = StrokeCap.Round)
                val gap = strokeW * 1.5f
                drawLine(tint, Offset(cx, pad * 0.6f), Offset(cx, cy - gap), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(tint, Offset(cx, h - pad * 0.6f), Offset(cx, cy + gap), strokeWidth = strokeW, cap = StrokeCap.Round)
                val p = Path().apply {
                    moveTo(cx - head * 0.85f, cy - gap - head * 0.85f)
                    lineTo(cx, cy - gap)
                    lineTo(cx + head * 0.85f, cy - gap - head * 0.85f)
                    moveTo(cx - head * 0.85f, cy + gap + head * 0.85f)
                    lineTo(cx, cy + gap)
                    lineTo(cx + head * 0.85f, cy + gap + head * 0.85f)
                }
                drawPath(p, tint, style = Stroke(strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
