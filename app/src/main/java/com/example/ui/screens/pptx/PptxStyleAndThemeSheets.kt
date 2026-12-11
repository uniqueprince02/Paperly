package com.example.ui.screens.pptx

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PresentationThemeSpec
import com.example.model.PresentationThemes
import com.example.model.SlideBulletKind
import com.example.model.SlideFill
import com.example.model.SlideShapeKind
import com.example.model.SlideStroke
import com.example.model.SlideTextAlign
import com.example.model.SlideVisualElement
import com.example.service.PptxPresentationTemplates
import com.example.ui.theme.BurntOrange
import com.example.ui.theme.PresentationFonts
import kotlin.math.roundToInt

val RichSlideColors: List<Int> = listOf(
    AndroidColor.BLACK,
    AndroidColor.WHITE,
    0xFF1F2937.toInt(),
    0xFF64748B.toInt(),
    0xFF1E3A8A.toInt(),
    0xFF0284C7.toInt(),
    0xFF38BDF8.toInt(),
    0xFF059669.toInt(),
    0xFF10B981.toInt(),
    0xFF84CC16.toInt(),
    0xFFC4501B.toInt(),
    0xFFDC2626.toInt(),
    0xFFEC4899.toInt(),
    0xFF7C3AED.toInt(),
    0xFFA855F7.toInt(),
    0xFFD97706.toInt(),
    0xFFFACC15.toInt(),
    0xFF78350F.toInt()
)

val RichHighlightColors: List<Int?> = listOf(
    null,
    0xFFFFFF00.toInt(),
    0xFF86EFAC.toInt(),
    0xFF7DD3FC.toInt(),
    0xFFFCA5A5.toInt(),
    0xFFFDE047.toInt(),
    0xFFE9D5FF.toInt()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PptxTextStyleSheet(
    shape: SlideVisualElement.ShapeElement,
    slideBackgroundColorArgb: Int,
    onUpdateTextStyle: (
        fontSizeDelta: Float?,
        toggleBold: Boolean,
        toggleItalic: Boolean,
        toggleUnderline: Boolean,
        toggleStrike: Boolean,
        fontFamily: String?,
        textColorArgb: Int?,
        highlightArgb: Int?,
        align: SlideTextAlign?,
        bulletKind: SlideBulletKind?
    ) -> Unit,
    onUpdateTextEffects: (
        shadow: Boolean?,
        shadowColorArgb: Int?,
        shadowRadiusPt: Float?,
        textOutlineColorArgb: Int?,
        clearTextOutline: Boolean,
        textOutlineWidthPt: Float?
    ) -> Unit,
    onUpdateBoxAppearance: (
        fill: SlideFill?,
        clearFill: Boolean,
        stroke: SlideStroke?,
        clearStroke: Boolean,
        shapeKind: SlideShapeKind?,
        roundRadiusFrac: Float?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val firstParagraph = shape.textBody?.paragraphs?.firstOrNull()
    val firstRun = firstParagraph?.runs?.firstOrNull()
    val fontName = firstRun?.fontFamily ?: "Sans"
    val fontSize = firstRun?.fontSizePt ?: 18f
    val textColor = firstRun?.colorArgb ?: AndroidColor.BLACK
    val hasShadow = firstRun?.shadow == true
    val shadowColor = firstRun?.shadowColorArgb ?: 0x99000000.toInt()
    val shadowRadius = firstRun?.shadowRadiusPt ?: 2.5f
    val outlineColor = firstRun?.textOutlineColorArgb
    val outlineWidth = firstRun?.textOutlineWidthPt ?: 0f
    val sampleText = firstParagraph?.runs?.joinToString("") { it.text }
        ?.trim()?.take(38)?.ifBlank { "Sample Slide Text" } ?: "Sample Slide Text"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1B1E24),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Text Font, Effects & Border",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Done", tint = Color.White)
                }
            }

            // Live interactive preview box
            val boxBgColor = when (val f = shape.fill) {
                is SlideFill.Solid -> Color(f.colorArgb)
                is SlideFill.LinearGradient -> Color(f.colors.firstOrNull() ?: slideBackgroundColorArgb)
                else -> Color(slideBackgroundColorArgb)
            }
            val borderStroke = shape.stroke?.let {
                BorderStroke(it.widthPt.coerceIn(1f, 5f).dp, Color(it.colorArgb))
            }
            val boxCorner = if (shape.kind == SlideShapeKind.ROUND_RECT) 14.dp else 4.dp
            Surface(
                color = boxBgColor,
                shape = RoundedCornerShape(boxCorner),
                border = borderStroke,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pptx_style_preview_box")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    val baseStyle = TextStyle(
                        fontFamily = PresentationFonts.composeFamilyFor(fontName),
                        fontSize = fontSize.coerceIn(14f, 30f).sp,
                        fontWeight = if (firstRun?.bold == true) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (firstRun?.italic == true) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = when {
                            firstRun?.underline == true && firstRun.strikethrough -> TextDecoration.combine(
                                listOf(TextDecoration.Underline, TextDecoration.LineThrough)
                            )
                            firstRun?.underline == true -> TextDecoration.Underline
                            firstRun?.strikethrough == true -> TextDecoration.LineThrough
                            else -> TextDecoration.None
                        },
                        shadow = if (hasShadow) {
                            Shadow(
                                color = Color(shadowColor),
                                offset = Offset(3f, 3f),
                                blurRadius = (shadowRadius * 2f).coerceIn(2f, 16f)
                            )
                        } else null
                    )
                    if (outlineColor != null && outlineWidth > 0f) {
                        Text(
                            text = sampleText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = baseStyle.copy(
                                color = Color(outlineColor),
                                drawStyle = Stroke(
                                    width = (outlineWidth * 3.2f).coerceIn(2f, 14f),
                                    join = StrokeJoin.Round
                                )
                            )
                        )
                    }
                    Text(
                        text = sampleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = Color(textColor),
                        style = baseStyle
                    )
                }
            }

            // 1. Fonts (rendered in each font's own typeface!)
            SheetSectionTitle("Fonts ($fontName)")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PresentationFonts.options.forEach { fontOpt ->
                    val selected = fontName.equals(fontOpt.id, ignoreCase = true)
                    Surface(
                        onClick = {
                            onUpdateTextStyle(null, false, false, false, false, fontOpt.id, null, null, null, null)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) BurntOrange else Color(0xFF282C35),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pptx_font_opt_${fontOpt.id.lowercase().replace(' ', '_')}")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = fontOpt.displayName,
                                fontFamily = fontOpt.composeFontFamily,
                                fontSize = 15.sp,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = fontOpt.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 2. Size, Format & Align
            SheetSectionTitle("Size (${fontSize.roundToInt()} pt) & Formatting")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StyleChip("A-") {
                    onUpdateTextStyle(-2f, false, false, false, false, null, null, null, null, null)
                }
                StyleChip("A+") {
                    onUpdateTextStyle(2f, false, false, false, false, null, null, null, null, null)
                }
                StyleIconToggle(Icons.Default.FormatBold, "Bold", firstRun?.bold == true) {
                    onUpdateTextStyle(null, true, false, false, false, null, null, null, null, null)
                }
                StyleIconToggle(Icons.Default.FormatItalic, "Italic", firstRun?.italic == true) {
                    onUpdateTextStyle(null, false, true, false, false, null, null, null, null, null)
                }
                StyleIconToggle(Icons.Default.FormatUnderlined, "Underline", firstRun?.underline == true) {
                    onUpdateTextStyle(null, false, false, true, false, null, null, null, null, null)
                }
                StyleIconToggle(Icons.Default.FormatStrikethrough, "Strike", firstRun?.strikethrough == true) {
                    onUpdateTextStyle(null, false, false, false, true, null, null, null, null, null)
                }
                StyleIconToggle(Icons.AutoMirrored.Filled.FormatAlignLeft, "Left", firstParagraph?.align == SlideTextAlign.LEFT) {
                    onUpdateTextStyle(null, false, false, false, false, null, null, null, SlideTextAlign.LEFT, null)
                }
                StyleIconToggle(Icons.Default.FormatAlignCenter, "Center", firstParagraph?.align == SlideTextAlign.CENTER) {
                    onUpdateTextStyle(null, false, false, false, false, null, null, null, SlideTextAlign.CENTER, null)
                }
                StyleIconToggle(Icons.AutoMirrored.Filled.FormatAlignRight, "Right", firstParagraph?.align == SlideTextAlign.RIGHT) {
                    onUpdateTextStyle(null, false, false, false, false, null, null, null, SlideTextAlign.RIGHT, null)
                }
                StyleIconToggle(Icons.AutoMirrored.Filled.FormatListBulleted, "Bullets", firstParagraph?.bulletKind == SlideBulletKind.BULLET) {
                    val next = if (firstParagraph?.bulletKind == SlideBulletKind.BULLET) SlideBulletKind.NONE else SlideBulletKind.BULLET
                    onUpdateTextStyle(null, false, false, false, false, null, null, null, null, next)
                }
                StyleIconToggle(Icons.Default.FormatListNumbered, "Numbered", firstParagraph?.bulletKind == SlideBulletKind.NUMBERED) {
                    val next = if (firstParagraph?.bulletKind == SlideBulletKind.NUMBERED) SlideBulletKind.NONE else SlideBulletKind.NUMBERED
                    onUpdateTextStyle(null, false, false, false, false, null, null, null, null, next)
                }
            }

            // 3. Text Colour & Highlight
            SheetSectionTitle("Text Colour & Highlight")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RichSlideColors.forEach { argb ->
                    StyleColorDot(
                        colorArgb = argb,
                        selected = textColor == argb,
                        onClick = { onUpdateTextStyle(null, false, false, false, false, null, argb, null, null, null) }
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Highlight:", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                RichHighlightColors.forEach { hi ->
                    Surface(
                        onClick = { onUpdateTextStyle(null, false, false, false, false, null, null, hi ?: -1, null, null) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (hi != null) Color(hi) else Color(0xFF333742),
                        border = BorderStroke(
                            width = if (firstRun?.highlightColorArgb == hi) 2.dp else 1.dp,
                            color = if (firstRun?.highlightColorArgb == hi) BurntOrange else Color.White.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.size(28.dp)
                    ) {
                        if (hi == null) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Close, contentDescription = "No highlight", tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

            // 4. Text Shadow
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    SheetSectionTitle("Text Shadow")
                    Text(
                        text = if (hasShadow) "Soft glow / drop shadow (${shadowRadius.roundToInt()}pt)" else "Off",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
                Switch(
                    checked = hasShadow,
                    onCheckedChange = { enabled ->
                        onUpdateTextEffects(enabled, shadowColor, shadowRadius, null, false, null)
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BurntOrange),
                    modifier = Modifier.testTag("pptx_style_shadow_switch")
                )
            }
            if (hasShadow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Blur", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                    Slider(
                        value = shadowRadius.coerceIn(1f, 8f),
                        onValueChange = { onUpdateTextEffects(true, shadowColor, it, null, false, null) },
                        valueRange = 1f..8f,
                        colors = SliderDefaults.colors(thumbColor = BurntOrange, activeTrackColor = BurntOrange),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        0x99000000.toInt(),
                        0xCC0F172A.toInt(),
                        0xDDFFFFFF.toInt(),
                        0xCCC4501B.toInt(),
                        0xCC0284C7.toInt(),
                        0xCCF59E0B.toInt(),
                        0xCC7C3AED.toInt(),
                        0xCCDC2626.toInt()
                    ).forEach { shCol ->
                        StyleColorDot(
                            colorArgb = shCol,
                            selected = shadowColor == shCol,
                            onClick = { onUpdateTextEffects(true, shCol, shadowRadius, null, false, null) }
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

            // 5. Text Stroke (Letter Outline)
            val hasTextStroke = outlineColor != null && outlineWidth > 0f
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    SheetSectionTitle("Text Stroke (Letter Outline)")
                    Text(
                        text = if (hasTextStroke) "Active outline (${"%.1f".format(outlineWidth)}pt)" else "Off",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
                Switch(
                    checked = hasTextStroke,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            val defaultOut = if (PptxPresentationTemplates.relativeLuminance(textColor) < 0.3) {
                                AndroidColor.WHITE
                            } else {
                                AndroidColor.BLACK
                            }
                            onUpdateTextEffects(null, null, null, outlineColor ?: defaultOut, false, if (outlineWidth > 0f) outlineWidth else 1.5f)
                        } else {
                            onUpdateTextEffects(null, null, null, null, true, 0f)
                        }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BurntOrange),
                    modifier = Modifier.testTag("pptx_style_stroke_switch")
                )
            }
            if (hasTextStroke) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0.8f, 1.5f, 2.5f, 4.0f).forEach { wPt ->
                        FilterChip(
                            selected = kotlin.math.abs(outlineWidth - wPt) < 0.35f,
                            onClick = { onUpdateTextEffects(null, null, null, outlineColor, false, wPt) },
                            label = { Text("${wPt}pt") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RichSlideColors.forEach { stCol ->
                        StyleColorDot(
                            colorArgb = stCol,
                            selected = outlineColor == stCol,
                            onClick = { onUpdateTextEffects(null, null, null, stCol, false, if (outlineWidth > 0f) outlineWidth else 1.5f) }
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

            // 6. Text Box Border & Background Fill
            SheetSectionTitle("Text Border & Box Fill")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = shape.stroke == null,
                    onClick = { onUpdateBoxAppearance(null, false, null, true, null, null) },
                    label = { Text("No Border") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
                )
                FilterChip(
                    selected = shape.stroke != null && !shape.stroke.dashed,
                    onClick = {
                        val st = shape.stroke?.copy(dashed = false) ?: SlideStroke(0xFFC4501B.toInt(), 2f, false)
                        onUpdateBoxAppearance(null, false, st, false, null, null)
                    },
                    label = { Text("Solid Border") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
                )
                FilterChip(
                    selected = shape.stroke?.dashed == true,
                    onClick = {
                        val st = shape.stroke?.copy(dashed = true) ?: SlideStroke(0xFFC4501B.toInt(), 2f, true)
                        onUpdateBoxAppearance(null, false, st, false, null, null)
                    },
                    label = { Text("Dashed") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
                )
                FilterChip(
                    selected = shape.kind == SlideShapeKind.ROUND_RECT,
                    onClick = {
                        val nextKind = if (shape.kind == SlideShapeKind.ROUND_RECT) SlideShapeKind.RECTANGLE else SlideShapeKind.ROUND_RECT
                        onUpdateBoxAppearance(null, false, null, false, nextKind, 0.12f)
                    },
                    label = { Text("Rounded") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
                )
            }

            if (shape.stroke != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Border Width:", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                    listOf(1f, 2f, 3.5f, 5f).forEach { wPt ->
                        FilterChip(
                            selected = kotlin.math.abs(shape.stroke.widthPt - wPt) < 0.4f,
                            onClick = { onUpdateBoxAppearance(null, false, shape.stroke.copy(widthPt = wPt), false, null, null) },
                            label = { Text("${wPt}pt") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RichSlideColors.forEach { bCol ->
                        StyleColorDot(
                            colorArgb = bCol,
                            selected = shape.stroke.colorArgb == bCol,
                            onClick = { onUpdateBoxAppearance(null, false, shape.stroke.copy(colorArgb = bCol), false, null, null) }
                        )
                    }
                }
            }

            // Box Fill row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Box Fill:", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                FilterChip(
                    selected = shape.fill == null,
                    onClick = { onUpdateBoxAppearance(null, true, null, false, null, null) },
                    label = { Text("Transparent") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
                )
                RichSlideColors.forEach { fCol ->
                    StyleColorDot(
                        colorArgb = fCol,
                        selected = (shape.fill as? SlideFill.Solid)?.colorArgb == fCol,
                        onClick = { onUpdateBoxAppearance(SlideFill.Solid(fCol), false, null, false, null, null) }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PptxThemePickerSheet(
    currentTheme: PresentationThemeSpec,
    onApplyTheme: (theme: PresentationThemeSpec, applyFonts: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var applyFontsToo by remember { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1B1E24),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = BurntOrange)
                    Column {
                        Text(
                            text = "Change Presentation Theme",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Keeps all text, tables, layouts & pictures intact",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            Surface(
                color = Color(0xFF252932),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Also apply theme fonts",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = "Turn off to restyle colors only and preserve custom fonts",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                    Switch(
                        checked = applyFontsToo,
                        onCheckedChange = { applyFontsToo = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BurntOrange),
                        modifier = Modifier.testTag("pptx_theme_apply_fonts_switch")
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
            ) {
                items(PresentationThemes.ALL, key = { it.id }) { theme ->
                    val isCurrent = currentTheme.id == theme.id
                    val isDarkTheme = PptxPresentationTemplates.relativeLuminance(theme.backgroundColorArgb) < 0.35
                    Surface(
                        onClick = { onApplyTheme(theme, applyFontsToo) },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(theme.backgroundColorArgb),
                        border = BorderStroke(
                            width = if (isCurrent) 2.5.dp else 1.dp,
                            color = if (isCurrent) BurntOrange else Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pptx_theme_card_${theme.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(theme.primaryColorArgb))
                                )
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(theme.accentColorArgb))
                                )
                            }

                            Text(
                                text = theme.name,
                                fontFamily = PresentationFonts.composeFamilyFor(theme.titleFontFamily),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(theme.titleColorArgb),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${if (isDarkTheme) "Dark" else "Light"} • ${theme.titleFontFamily}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(theme.bodyColorArgb),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isCurrent) {
                                    Surface(
                                        shape = CircleShape,
                                        color = BurntOrange,
                                        modifier = Modifier.size(18.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = "Applied theme",
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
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
private fun SheetSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White.copy(alpha = 0.78f),
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun StyleChip(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFF2D313B),
        contentColor = Color.White,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StyleIconToggle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) BurntOrange else Color(0xFF2D313B),
        contentColor = Color.White,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Box(modifier = Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = desc, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun StyleColorDot(
    colorArgb: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(colorArgb),
        border = BorderStroke(
            width = if (selected) 2.5.dp else 1.dp,
            color = if (selected) BurntOrange else Color.White.copy(alpha = 0.45f)
        ),
        modifier = Modifier.size(30.dp)
    ) {}
}
