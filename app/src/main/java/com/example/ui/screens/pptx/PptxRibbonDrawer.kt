package com.example.ui.screens.pptx

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignCenter
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AnimationEffect
import com.example.model.AnimationTrigger
import com.example.model.PptxSlide
import com.example.model.PresentationDocument
import com.example.model.PresentationThemeSpec
import com.example.model.PresentationThemes
import com.example.model.SlideBulletKind
import com.example.model.SlideFill
import com.example.model.SlideStroke
import com.example.model.SlideTextAlign
import com.example.model.SlideTransitionSpec
import com.example.model.SlideTransitionType
import com.example.model.SlideVerticalAlign
import com.example.model.SlideVisualElement
import com.example.ui.theme.BurntOrange
import com.example.ui.theme.PresentationFonts
import kotlin.math.roundToInt

private val PaletteColors = RichSlideColors

private val HighlightColors = RichHighlightColors

@Composable
fun PptxRibbonDrawer(
    visible: Boolean,
    activeTab: PptxEditorTab,
    document: PresentationDocument,
    currentSlideIndex: Int,
    selectedElement: SlideVisualElement?,
    clipboardElement: SlideVisualElement?,
    selectedTableCell: Pair<Int, Int>,
    drawTool: PptxDrawTool,
    inkColorArgb: Int,
    inkStrokeWidthPt: Float,
    onSelectTab: (PptxEditorTab) -> Unit,
    onCloseRibbon: () -> Unit,
    onAction: (String) -> Unit,
    onUpdateShapeTextStyle: (
        fontSizeDelta: Float?,
        toggleBold: Boolean,
        toggleItalic: Boolean,
        toggleUnderline: Boolean,
        toggleStrike: Boolean,
        fontFamily: String?,
        textColorArgb: Int?,
        highlightArgb: Int?,
        align: SlideTextAlign?,
        vAlign: SlideVerticalAlign?,
        bulletKind: SlideBulletKind?,
        lineSpacingMult: Float?
    ) -> Unit,
    onUpdateShapeVisual: (
        fill: SlideFill?,
        clearFill: Boolean,
        stroke: SlideStroke?,
        clearStroke: Boolean,
        opacity: Float?
    ) -> Unit,
    onUpdateTextEffects: (
        shadow: Boolean?,
        shadowColorArgb: Int?,
        shadowRadiusPt: Float?,
        textOutlineColorArgb: Int?,
        clearTextOutline: Boolean,
        textOutlineWidthPt: Float?
    ) -> Unit,
    onUpdatePictureOpacity: (Float) -> Unit,
    onUpdatePictureStroke: (SlideStroke?, Boolean) -> Unit,
    onUpdateTableAction: (String, Int?) -> Unit,
    onSetDrawTool: (PptxDrawTool) -> Unit,
    onSetInkColor: (Int) -> Unit,
    onSetInkWidth: (Float) -> Unit,
    onApplyTheme: (PresentationThemeSpec) -> Unit,
    onSetSlideBackground: (Int) -> Unit,
    onSetSlideSize: (Boolean) -> Unit,
    onApplyTransition: (SlideTransitionSpec, Boolean) -> Unit,
    onSetAnimation: (AnimationEffect?, AnimationTrigger) -> Unit
) {
    val currentSlide = document.slides.getOrNull(currentSlideIndex)
    val availableTabs = buildList {
        add(PptxEditorTab.HOME)
        add(PptxEditorTab.INSERT)
        add(PptxEditorTab.DRAW)
        add(PptxEditorTab.DESIGN)
        add(PptxEditorTab.TRANSITIONS)
        add(PptxEditorTab.ANIMATIONS)
        add(PptxEditorTab.SLIDESHOW)
        add(PptxEditorTab.REVIEW)
        add(PptxEditorTab.VIEW)
        when (selectedElement) {
            is SlideVisualElement.ShapeElement -> add(PptxEditorTab.SHAPE)
            is SlideVisualElement.PictureElement -> add(PptxEditorTab.PICTURE)
            is SlideVisualElement.TableElement -> add(PptxEditorTab.TABLE)
            null -> Unit
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(),
        exit = shrinkVertically()
    ) {
        Surface(
            color = Color(0xFF1B1D20),
            contentColor = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = Color(0xFF2E3238))
                // Tab bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availableTabs.forEach { tab ->
                            val selected = tab == activeTab
                            Surface(
                                onClick = { onSelectTab(tab) },
                                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                                color = if (selected) Color(0xFF282B30) else Color.Transparent,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("pptx_ribbon_tab_${tab.name.lowercase()}")
                            ) {
                                Text(
                                    text = tab.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        selected && tab.isContextual -> Color(0xFF38BDF8)
                                        selected -> BurntOrange
                                        tab.isContextual -> Color(0xFF7DD3FC)
                                        else -> Color.White.copy(alpha = 0.72f)
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onCloseRibbon,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pptx_ribbon_close")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Ribbon", tint = Color.White.copy(alpha = 0.8f))
                    }
                }

                // Active Tab Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 176.dp, max = 270.dp)
                        .background(Color(0xFF24272C))
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (activeTab) {
                        PptxEditorTab.HOME -> HomeTabContent(
                            selectedShape = selectedElement as? SlideVisualElement.ShapeElement,
                            hasSelected = selectedElement != null,
                            canPaste = clipboardElement != null,
                            onAction = onAction,
                            onUpdateStyle = onUpdateShapeTextStyle,
                            onUpdateTextEffects = onUpdateTextEffects,
                            onUpdateVisual = onUpdateShapeVisual
                        )

                        PptxEditorTab.INSERT -> InsertTabContent(onAction = onAction)

                        PptxEditorTab.DRAW -> DrawTabContent(
                            drawTool = drawTool,
                            inkColorArgb = inkColorArgb,
                            inkStrokeWidthPt = inkStrokeWidthPt,
                            onSetDrawTool = onSetDrawTool,
                            onSetInkColor = onSetInkColor,
                            onSetInkWidth = onSetInkWidth,
                            onClearSlideInk = { onAction("CLEAR_SLIDE_INK") }
                        )

                        PptxEditorTab.DESIGN -> DesignTabContent(
                            document = document,
                            onApplyTheme = onApplyTheme,
                            onSetSlideBackground = onSetSlideBackground,
                            onSetSlideSize = onSetSlideSize,
                            onOpenThemePicker = { onAction("OPEN_THEME_PICKER") }
                        )

                        PptxEditorTab.TRANSITIONS -> TransitionsTabContent(
                            current = currentSlide?.transition ?: SlideTransitionSpec(),
                            onApplyTransition = onApplyTransition
                        )

                        PptxEditorTab.ANIMATIONS -> AnimationsTabContent(
                            selectedElement = selectedElement,
                            onSetAnimation = onSetAnimation
                        )

                        PptxEditorTab.SLIDESHOW -> SlideShowTabContent(
                            isCurrentHidden = currentSlide?.isHidden == true,
                            onAction = onAction
                        )

                        PptxEditorTab.REVIEW -> ReviewTabContent(
                            commentCount = currentSlide?.comments?.size ?: 0,
                            onAction = onAction
                        )

                        PptxEditorTab.VIEW -> ViewTabContent(
                            onAction = onAction
                        )

                        PptxEditorTab.SHAPE -> ShapeContextualTabContent(
                            shape = selectedElement as? SlideVisualElement.ShapeElement,
                            onUpdateVisual = onUpdateShapeVisual,
                            onAction = onAction
                        )

                        PptxEditorTab.PICTURE -> PictureContextualTabContent(
                            picture = selectedElement as? SlideVisualElement.PictureElement,
                            onUpdateOpacity = onUpdatePictureOpacity,
                            onUpdateStroke = onUpdatePictureStroke,
                            onAction = onAction
                        )

                        PptxEditorTab.TABLE -> TableContextualTabContent(
                            selectedCell = selectedTableCell,
                            onTableAction = onUpdateTableAction,
                            onAction = onAction
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    selectedShape: SlideVisualElement.ShapeElement?,
    hasSelected: Boolean,
    canPaste: Boolean,
    onAction: (String) -> Unit,
    onUpdateStyle: (Float?, Boolean, Boolean, Boolean, Boolean, String?, Int?, Int?, SlideTextAlign?, SlideVerticalAlign?, SlideBulletKind?, Float?) -> Unit,
    onUpdateTextEffects: (Boolean?, Int?, Float?, Int?, Boolean, Float?) -> Unit,
    onUpdateVisual: (SlideFill?, Boolean, SlideStroke?, Boolean, Float?) -> Unit
) {
    val firstParagraph = selectedShape?.textBody?.paragraphs?.firstOrNull()
    val firstRun = firstParagraph?.runs?.firstOrNull()

    RibbonSectionLabel("Clipboard & Slides")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        RibbonPillButton(Icons.Default.Add, "New Slide") { onAction("ADD_SLIDE") }
        RibbonPillButton(Icons.Default.Dashboard, "Layout") { onAction("LAYOUT_PICKER") }
        RibbonPillButton(Icons.Default.Palette, "Theme") { onAction("OPEN_THEME_PICKER") }
        if (hasSelected) {
            RibbonPillButton(Icons.Default.ContentCut, "Cut") { onAction("CUT_ELEMENT") }
            RibbonPillButton(Icons.Default.ContentCopy, "Copy") { onAction("COPY_ELEMENT") }
            RibbonPillButton(Icons.Default.Delete, "Delete") { onAction("DELETE_ELEMENT") }
        }
        if (canPaste) {
            RibbonPillButton(Icons.Default.ContentPaste, "Paste") { onAction("PASTE_ELEMENT") }
        }
    }

    if (selectedShape != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            RibbonSectionLabel("Font (${firstRun?.fontSizePt?.roundToInt() ?: 18} pt • ${firstRun?.fontFamily ?: "Sans"})")
            RibbonPillButton(Icons.Default.Tune, "All Text Styles", active = true) {
                onAction("OPEN_TEXT_STYLE")
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RibbonTextChip("A-", enabled = true) {
                onUpdateStyle(-2f, false, false, false, false, null, null, null, null, null, null, null)
            }
            RibbonTextChip("A+", enabled = true) {
                onUpdateStyle(2f, false, false, false, false, null, null, null, null, null, null, null)
            }
            RibbonIconToggle(Icons.Default.FormatBold, "Bold", firstRun?.bold == true) {
                onUpdateStyle(null, true, false, false, false, null, null, null, null, null, null, null)
            }
            RibbonIconToggle(Icons.Default.FormatItalic, "Italic", firstRun?.italic == true) {
                onUpdateStyle(null, false, true, false, false, null, null, null, null, null, null, null)
            }
            RibbonIconToggle(Icons.Default.FormatUnderlined, "Underline", firstRun?.underline == true) {
                onUpdateStyle(null, false, false, true, false, null, null, null, null, null, null, null)
            }
            RibbonIconToggle(Icons.Default.FormatStrikethrough, "Strike", firstRun?.strikethrough == true) {
                onUpdateStyle(null, false, false, false, true, null, null, null, null, null, null, null)
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PresentationFonts.options.forEach { fontOpt ->
                FilterChip(
                    selected = firstRun?.fontFamily?.equals(fontOpt.id, ignoreCase = true) == true,
                    onClick = { onUpdateStyle(null, false, false, false, false, fontOpt.id, null, null, null, null, null, null) },
                    label = {
                        Text(
                            text = fontOpt.displayName,
                            fontFamily = fontOpt.composeFontFamily,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BurntOrange,
                        selectedLabelColor = Color.White,
                        labelColor = Color.White.copy(alpha = 0.85f)
                    )
                )
            }
        }

        RibbonSectionLabel("Font Color & Highlight")
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PaletteColors.forEach { argb ->
                ColorSwatchDot(
                    colorArgb = argb,
                    selected = firstRun?.colorArgb == argb,
                    onClick = { onUpdateStyle(null, false, false, false, false, null, argb, null, null, null, null, null) }
                )
            }
            Spacer(Modifier.width(8.dp))
            HighlightColors.forEach { hi ->
                Surface(
                    onClick = { onUpdateStyle(null, false, false, false, false, null, null, hi ?: -1, null, null, null, null) },
                    shape = RoundedCornerShape(6.dp),
                    color = if (hi != null) Color(hi) else Color(0xFF3A3D45),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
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

        val hasShadow = firstRun?.shadow == true
        val hasStroke = firstRun?.textOutlineColorArgb != null && (firstRun.textOutlineWidthPt > 0f)
        val hasBorder = selectedShape.stroke != null
        RibbonSectionLabel("Shadow, Text Stroke & Box Border")
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = hasShadow,
                onClick = {
                    onUpdateTextEffects(!hasShadow, firstRun?.shadowColorArgb ?: 0x99000000.toInt(), firstRun?.shadowRadiusPt ?: 2.5f, null, false, null)
                },
                label = { Text(if (hasShadow) "Shadow: On" else "Shadow") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
            )
            FilterChip(
                selected = hasStroke,
                onClick = {
                    if (hasStroke) {
                        onUpdateTextEffects(null, null, null, null, true, 0f)
                    } else {
                        onUpdateTextEffects(null, null, null, AndroidColor.WHITE, false, 1.8f)
                    }
                },
                label = { Text(if (hasStroke) "Stroke: On" else "Text Stroke") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
            )
            FilterChip(
                selected = hasBorder,
                onClick = {
                    if (hasBorder) {
                        onUpdateVisual(null, false, null, true, null)
                    } else {
                        onUpdateVisual(null, false, SlideStroke(0xFFC4501B.toInt(), 2f, false), false, null)
                    }
                },
                label = { Text(if (hasBorder) "Border: On" else "Text Border") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
            )
            RibbonPillButton(Icons.Default.FormatColorText, "Customize Effects") {
                onAction("OPEN_TEXT_STYLE")
            }
        }

        RibbonSectionLabel("Paragraph & Lists")
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RibbonIconToggle(Icons.AutoMirrored.Filled.FormatAlignLeft, "Left", firstParagraph?.align == SlideTextAlign.LEFT) {
                onUpdateStyle(null, false, false, false, false, null, null, null, SlideTextAlign.LEFT, null, null, null)
            }
            RibbonIconToggle(Icons.Default.FormatAlignCenter, "Center", firstParagraph?.align == SlideTextAlign.CENTER) {
                onUpdateStyle(null, false, false, false, false, null, null, null, SlideTextAlign.CENTER, null, null, null)
            }
            RibbonIconToggle(Icons.AutoMirrored.Filled.FormatAlignRight, "Right", firstParagraph?.align == SlideTextAlign.RIGHT) {
                onUpdateStyle(null, false, false, false, false, null, null, null, SlideTextAlign.RIGHT, null, null, null)
            }
            RibbonIconToggle(Icons.Default.FormatAlignJustify, "Justify", firstParagraph?.align == SlideTextAlign.JUSTIFY) {
                onUpdateStyle(null, false, false, false, false, null, null, null, SlideTextAlign.JUSTIFY, null, null, null)
            }
            RibbonIconToggle(Icons.AutoMirrored.Filled.FormatListBulleted, "Bullets", firstParagraph?.bulletKind == SlideBulletKind.BULLET) {
                val next = if (firstParagraph?.bulletKind == SlideBulletKind.BULLET) SlideBulletKind.NONE else SlideBulletKind.BULLET
                onUpdateStyle(null, false, false, false, false, null, null, null, null, null, next, null)
            }
            RibbonIconToggle(Icons.Default.FormatListNumbered, "Numbered", firstParagraph?.bulletKind == SlideBulletKind.NUMBERED) {
                val next = if (firstParagraph?.bulletKind == SlideBulletKind.NUMBERED) SlideBulletKind.NONE else SlideBulletKind.NUMBERED
                onUpdateStyle(null, false, false, false, false, null, null, null, null, null, next, null)
            }
            RibbonIconToggle(Icons.Default.VerticalAlignTop, "Top", selectedShape.textBody?.verticalAlign == SlideVerticalAlign.TOP) {
                onUpdateStyle(null, false, false, false, false, null, null, null, null, SlideVerticalAlign.TOP, null, null)
            }
            RibbonIconToggle(Icons.Default.VerticalAlignCenter, "Middle", selectedShape.textBody?.verticalAlign == SlideVerticalAlign.MIDDLE) {
                onUpdateStyle(null, false, false, false, false, null, null, null, null, SlideVerticalAlign.MIDDLE, null, null)
            }
            RibbonIconToggle(Icons.Default.VerticalAlignBottom, "Bottom", selectedShape.textBody?.verticalAlign == SlideVerticalAlign.BOTTOM) {
                onUpdateStyle(null, false, false, false, false, null, null, null, null, SlideVerticalAlign.BOTTOM, null, null)
            }
        }
    } else {
        Text(
            text = "Tap any text box or shape on the slide to format fonts, colors, shadows, strokes & borders.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun InsertTabContent(onAction: (String) -> Unit) {
    RibbonSectionLabel("Insert Objects")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RibbonPillButton(Icons.Default.Add, "New Slide") { onAction("ADD_SLIDE") }
        RibbonPillButton(Icons.Default.TextFields, "Text Box") { onAction("INSERT_TEXTBOX") }
        RibbonPillButton(Icons.Default.AddPhotoAlternate, "Picture") { onAction("INSERT_PICTURE") }
        RibbonPillButton(Icons.Default.Category, "Shapes") { onAction("INSERT_SHAPE") }
        RibbonPillButton(Icons.Default.TableChart, "Table") { onAction("INSERT_TABLE") }
        RibbonPillButton(Icons.Default.Link, "Hyperlink") { onAction("EDIT_LINK") }
        RibbonPillButton(Icons.AutoMirrored.Filled.Comment, "Comment") { onAction("OPEN_COMMENTS") }
    }
}

@Composable
private fun DrawTabContent(
    drawTool: PptxDrawTool,
    inkColorArgb: Int,
    inkStrokeWidthPt: Float,
    onSetDrawTool: (PptxDrawTool) -> Unit,
    onSetInkColor: (Int) -> Unit,
    onSetInkWidth: (Float) -> Unit,
    onClearSlideInk: () -> Unit
) {
    RibbonSectionLabel("Drawing & Ink Tools")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PptxDrawTool.entries.forEach { tool ->
            FilterChip(
                selected = drawTool == tool,
                onClick = { onSetDrawTool(tool) },
                label = { Text(tool.label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BurntOrange,
                    selectedLabelColor = Color.White,
                    labelColor = Color.White.copy(alpha = 0.85f)
                )
            )
        }
        RibbonPillButton(Icons.Default.Delete, "Clear Ink") { onClearSlideInk() }
    }

    RibbonSectionLabel("Ink Color & Thickness (${inkStrokeWidthPt.roundToInt()} pt)")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PaletteColors.forEach { col ->
            ColorSwatchDot(col, selected = inkColorArgb == col) { onSetInkColor(col) }
        }
        Spacer(Modifier.width(8.dp))
        listOf(2f, 4f, 8f, 14f).forEach { w ->
            FilterChip(
                selected = inkStrokeWidthPt == w,
                onClick = { onSetInkWidth(w) },
                label = { Text("${w.toInt()}pt") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BurntOrange,
                    selectedLabelColor = Color.White,
                    labelColor = Color.White.copy(alpha = 0.85f)
                )
            )
        }
    }
}

@Composable
private fun DesignTabContent(
    document: PresentationDocument,
    onApplyTheme: (PresentationThemeSpec) -> Unit,
    onSetSlideBackground: (Int) -> Unit,
    onSetSlideSize: (Boolean) -> Unit,
    onOpenThemePicker: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        RibbonSectionLabel("Presentation Themes (Keeps Content & Images)")
        RibbonPillButton(Icons.Default.Palette, "Browse All") { onOpenThemePicker() }
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PresentationThemes.ALL.forEach { theme ->
            val isCurrent = document.theme.id == theme.id
            Surface(
                onClick = { onApplyTheme(theme) },
                shape = RoundedCornerShape(10.dp),
                color = Color(theme.backgroundColorArgb),
                border = BorderStroke(
                    width = if (isCurrent) 2.5.dp else 1.dp,
                    color = if (isCurrent) BurntOrange else Color.White.copy(alpha = 0.3f)
                ),
                modifier = Modifier
                    .width(96.dp)
                    .height(54.dp)
            ) {
                Column(
                    modifier = Modifier.padding(6.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(theme.primaryColorArgb))
                    )
                    Text(
                        text = theme.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(theme.titleColorArgb),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }

    RibbonSectionLabel("Slide Background & Aspect Ratio")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val is16x9 = (document.slideWidthPt / document.slideHeightPt.coerceAtLeast(1f)) > 1.5f
        FilterChip(
            selected = is16x9,
            onClick = { onSetSlideSize(true) },
            label = { Text("16:9 Wide") },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
        )
        FilterChip(
            selected = !is16x9,
            onClick = { onSetSlideSize(false) },
            label = { Text("4:3 Classic") },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
        )
        Spacer(Modifier.width(6.dp))
        PaletteColors.forEach { bg ->
            ColorSwatchDot(bg, selected = false) { onSetSlideBackground(bg) }
        }
    }
}

@Composable
private fun TransitionsTabContent(
    current: SlideTransitionSpec,
    onApplyTransition: (SlideTransitionSpec, Boolean) -> Unit
) {
    RibbonSectionLabel("Slide Transition Effect")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SlideTransitionType.entries.forEach { t ->
            FilterChip(
                selected = current.type == t,
                onClick = { onApplyTransition(current.copy(type = t), false) },
                label = { Text(t.label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BurntOrange,
                    selectedLabelColor = Color.White,
                    labelColor = Color.White.copy(alpha = 0.85f)
                )
            )
        }
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(0.4f to "Fast", 0.7f to "Medium", 1.2f to "Slow").forEach { (dur, label) ->
            FilterChip(
                selected = kotlin.math.abs(current.durationSec - dur) < 0.1f,
                onClick = { onApplyTransition(current.copy(durationSec = dur), false) },
                label = { Text(label) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
            )
        }
        RibbonPillButton(Icons.Default.Slideshow, "Apply to All") {
            onApplyTransition(current, true)
        }
    }
}

@Composable
private fun AnimationsTabContent(
    selectedElement: SlideVisualElement?,
    onSetAnimation: (AnimationEffect?, AnimationTrigger) -> Unit
) {
    if (selectedElement == null) {
        Text(
            text = "Select any text box, shape, picture, or table on the slide to add an Entrance, Emphasis, or Exit animation.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.72f)
        )
        return
    }
    val existing = selectedElement.animations.firstOrNull()
    val trigger = existing?.trigger ?: AnimationTrigger.ON_CLICK
    RibbonSectionLabel("Object Animation")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = existing == null,
            onClick = { onSetAnimation(null, trigger) },
            label = { Text("None") },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
        )
        AnimationEffect.entries.forEach { eff ->
            FilterChip(
                selected = existing?.effect == eff,
                onClick = { onSetAnimation(eff, trigger) },
                label = { Text("${eff.label} (${eff.category.label.take(3)})") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
            )
        }
    }
    if (existing != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AnimationTrigger.entries.forEach { trig ->
                FilterChip(
                    selected = trigger == trig,
                    onClick = { onSetAnimation(existing.effect, trig) },
                    label = { Text(trig.label) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
                )
            }
        }
    }
}

@Composable
private fun SlideShowTabContent(
    isCurrentHidden: Boolean,
    onAction: (String) -> Unit
) {
    RibbonSectionLabel("Start Slideshow & Visibility")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RibbonPillButton(Icons.Default.PlayArrow, "From Beginning") { onAction("PRESENT_FROM_START") }
        RibbonPillButton(Icons.Default.Slideshow, "From Current Slide") { onAction("PRESENT_FROM_CURRENT") }
        RibbonPillButton(
            icon = Icons.Default.VisibilityOff,
            label = if (isCurrentHidden) "Unhide Slide" else "Hide Slide",
            active = isCurrentHidden
        ) { onAction("TOGGLE_HIDE_SLIDE") }
    }
}

@Composable
private fun ReviewTabContent(commentCount: Int, onAction: (String) -> Unit) {
    RibbonSectionLabel("Review, Comments & Notes")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RibbonPillButton(Icons.AutoMirrored.Filled.Comment, "Comments ($commentCount)") { onAction("OPEN_COMMENTS") }
        RibbonPillButton(Icons.AutoMirrored.Filled.Notes, "Speaker Notes") { onAction("OPEN_NOTES") }
        RibbonPillButton(Icons.Default.Search, "Find Text") { onAction("OPEN_SEARCH") }
    }
}

@Composable
private fun ViewTabContent(onAction: (String) -> Unit) {
    RibbonSectionLabel("Presentation Views")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RibbonPillButton(Icons.Default.GridView, "Slide Sorter") { onAction("OPEN_SORTER") }
        RibbonPillButton(Icons.Default.ZoomOutMap, "Reset Zoom") { onAction("RESET_ZOOM") }
        RibbonPillButton(Icons.Default.Edit, "Done Editing") { onAction("EXIT_EDIT_MODE") }
    }
}

@Composable
private fun ShapeContextualTabContent(
    shape: SlideVisualElement.ShapeElement?,
    onUpdateVisual: (SlideFill?, Boolean, SlideStroke?, Boolean, Float?) -> Unit,
    onAction: (String) -> Unit
) {
    if (shape == null) return
    RibbonSectionLabel("Shape Fill")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = shape.fill == null,
            onClick = { onUpdateVisual(null, true, null, false, null) },
            label = { Text("No Fill") },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
        )
        PaletteColors.forEach { c ->
            ColorSwatchDot(c, selected = (shape.fill as? SlideFill.Solid)?.colorArgb == c) {
                onUpdateVisual(SlideFill.Solid(c), false, null, false, null)
            }
        }
    }

    RibbonSectionLabel("Border & Opacity (${(shape.opacity * 100).roundToInt()}%)")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = shape.stroke == null,
            onClick = { onUpdateVisual(null, false, null, true, null) },
            label = { Text("No Border") },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
        )
        PaletteColors.forEach { c ->
            ColorSwatchDot(c, selected = shape.stroke?.colorArgb == c) {
                onUpdateVisual(null, false, SlideStroke(c, shape.stroke?.widthPt ?: 2f, shape.stroke?.dashed ?: false), false, null)
            }
        }
        FilterChip(
            selected = shape.stroke?.dashed == true,
            onClick = {
                val base = shape.stroke ?: SlideStroke(AndroidColor.WHITE, 2f)
                onUpdateVisual(null, false, base.copy(dashed = !base.dashed), false, null)
            },
            label = { Text("Dashed") },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Slider(
            value = shape.opacity,
            onValueChange = { onUpdateVisual(null, false, null, false, it) },
            valueRange = 0.2f..1f,
            colors = SliderDefaults.colors(thumbColor = BurntOrange, activeTrackColor = BurntOrange),
            modifier = Modifier.weight(1f)
        )
        RibbonPillButton(Icons.Default.FlipToFront, "Front") { onAction("BRING_FRONT") }
        RibbonPillButton(Icons.Default.FlipToBack, "Back") { onAction("SEND_BACK") }
        RibbonPillButton(Icons.Default.Link, "Link / Alt") { onAction("EDIT_LINK") }
    }
}

@Composable
private fun PictureContextualTabContent(
    picture: SlideVisualElement.PictureElement?,
    onUpdateOpacity: (Float) -> Unit,
    onUpdateStroke: (SlideStroke?, Boolean) -> Unit,
    onAction: (String) -> Unit
) {
    if (picture == null) return
    RibbonSectionLabel("Picture Tools")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RibbonPillButton(Icons.Default.AddPhotoAlternate, "Replace Image") { onAction("REPLACE_PICTURE") }
        RibbonPillButton(Icons.Default.Crop, "Crop") { onAction("CROP_PICTURE") }
        RibbonPillButton(Icons.Default.Link, "Link / Alt") { onAction("EDIT_LINK") }
        RibbonPillButton(Icons.Default.FlipToFront, "Front") { onAction("BRING_FRONT") }
        RibbonPillButton(Icons.Default.FlipToBack, "Back") { onAction("SEND_BACK") }
    }

    RibbonSectionLabel("Opacity (${(picture.opacity * 100).roundToInt()}%) & Frame Border")
    Slider(
        value = picture.opacity,
        onValueChange = onUpdateOpacity,
        valueRange = 0.2f..1f,
        colors = SliderDefaults.colors(thumbColor = BurntOrange, activeTrackColor = BurntOrange)
    )
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = picture.stroke == null,
            onClick = { onUpdateStroke(null, true) },
            label = { Text("No Frame") },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurntOrange, selectedLabelColor = Color.White, labelColor = Color.White)
        )
        PaletteColors.forEach { c ->
            ColorSwatchDot(c, selected = picture.stroke?.colorArgb == c) {
                onUpdateStroke(SlideStroke(c, 2f), false)
            }
        }
    }
}

@Composable
private fun TableContextualTabContent(
    selectedCell: Pair<Int, Int>,
    onTableAction: (String, Int?) -> Unit,
    onAction: (String) -> Unit
) {
    RibbonSectionLabel("Table Structure & Cell (Active: R${selectedCell.first + 1}, C${selectedCell.second + 1})")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        RibbonPillButton(Icons.Default.Add, "+ Row") { onTableAction("ADD_ROW", null) }
        RibbonPillButton(Icons.Default.Delete, "- Row") { onTableAction("DEL_ROW", null) }
        RibbonPillButton(Icons.Default.Add, "+ Col") { onTableAction("ADD_COL", null) }
        RibbonPillButton(Icons.Default.Delete, "- Col") { onTableAction("DEL_COL", null) }
        RibbonPillButton(Icons.Default.FlipToFront, "Front") { onAction("BRING_FRONT") }
    }
    RibbonSectionLabel("Cell Fill Shading")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = false,
            onClick = { onTableAction("CELL_FILL", null) },
            label = { Text("Clear Fill") },
            colors = FilterChipDefaults.filterChipColors(labelColor = Color.White)
        )
        PaletteColors.forEach { c ->
            ColorSwatchDot(c, selected = false) { onTableAction("CELL_FILL", c) }
        }
    }
}

@Composable
private fun RibbonSectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White.copy(alpha = 0.65f),
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun RibbonPillButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (active) BurntOrange else Color(0xFF32363D),
        contentColor = Color.White,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun RibbonIconToggle(
    icon: ImageVector,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) BurntOrange else Color(0xFF32363D),
        contentColor = Color.White,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Box(modifier = Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = desc, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun RibbonTextChip(label: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFF32363D),
        contentColor = Color.White,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ColorSwatchDot(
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
