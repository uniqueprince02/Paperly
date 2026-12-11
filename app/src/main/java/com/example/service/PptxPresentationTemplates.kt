package com.example.service

import android.content.Context
import android.graphics.Color
import com.example.model.PptxSlide
import com.example.model.PresentationDocument
import com.example.model.PresentationThemeSpec
import com.example.model.PresentationThemes
import com.example.model.SlideBulletKind
import com.example.model.SlideFill
import com.example.model.SlideLayoutType
import com.example.model.SlideParagraph
import com.example.model.SlidePathCmd
import com.example.model.SlideShapeKind
import com.example.model.SlideStroke
import com.example.model.SlideTableCell
import com.example.model.SlideTextAlign
import com.example.model.SlideTextBody
import com.example.model.SlideTextRun
import com.example.model.SlideVerticalAlign
import com.example.model.SlideVisualElement
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

/**
 * Generates editable PowerPoint slide layouts, applies themes, handles vector ink strokes,
 * summarizes slide text, and persists crash-recovery drafts locally.
 */
object PptxPresentationTemplates {

    fun createSlideFromLayout(
        index: Int,
        layoutType: SlideLayoutType,
        theme: PresentationThemeSpec = PresentationThemes.DEFAULT,
        slideWidthPt: Float = 960f,
        slideHeightPt: Float = 540f,
        seedTitle: String? = null
    ): PptxSlide {
        val elements = mutableListOf<SlideVisualElement>()
        val accentHex = theme.primaryColorArgb
        val subtleCardFill = blendArgb(theme.backgroundColorArgb, theme.primaryColorArgb, 0.06f)
        val borderColor = blendArgb(theme.backgroundColorArgb, theme.bodyColorArgb, 0.25f)

        fun textPlaceholder(
            x: Float,
            y: Float,
            w: Float,
            h: Float,
            text: String,
            fontSizePt: Float,
            colorArgb: Int,
            bold: Boolean = false,
            italic: Boolean = false,
            align: SlideTextAlign = SlideTextAlign.LEFT,
            vAlign: SlideVerticalAlign = SlideVerticalAlign.TOP,
            fontFamily: String = theme.bodyFontFamily,
            bulletKind: SlideBulletKind = SlideBulletKind.NONE,
            phType: String? = null,
            fill: SlideFill? = null,
            stroke: SlideStroke? = null
        ): SlideVisualElement.ShapeElement {
            val lines = text.split('\n').ifEmpty { listOf("") }
            val paragraphs = lines.mapIndexed { idx, line ->
                SlideParagraph(
                    runs = listOf(
                        SlideTextRun(
                            text = line,
                            fontSizePt = fontSizePt,
                            colorArgb = colorArgb,
                            bold = bold,
                            italic = italic,
                            fontFamily = fontFamily
                        )
                    ),
                    align = align,
                    bullet = if (bulletKind == SlideBulletKind.BULLET) "•" else null,
                    bulletKind = bulletKind,
                    bulletNumberStart = idx + 1,
                    spaceAfterPt = 6f,
                    lineSpacingMult = 1.2f
                )
            }
            return SlideVisualElement.ShapeElement(
                id = UUID.randomUUID().toString(),
                xFrac = x,
                yFrac = y,
                wFrac = w,
                hFrac = h,
                placeholderType = phType,
                kind = SlideShapeKind.RECTANGLE,
                fill = fill,
                stroke = stroke,
                textBody = SlideTextBody(
                    paragraphs = paragraphs,
                    verticalAlign = vAlign,
                    marginLeftPt = 10f,
                    marginTopPt = 8f,
                    marginRightPt = 10f,
                    marginBottomPt = 8f
                )
            )
        }

        when (layoutType) {
            SlideLayoutType.TITLE_SLIDE -> {
                // Top accent ribbon
                elements += SlideVisualElement.ShapeElement(
                    xFrac = 0.08f, yFrac = 0.28f, wFrac = 0.14f, hFrac = 0.015f,
                    kind = SlideShapeKind.ROUND_RECT,
                    fill = SlideFill.Solid(accentHex)
                )
                elements += textPlaceholder(
                    x = 0.08f, y = 0.32f, w = 0.84f, h = 0.24f,
                    text = seedTitle ?: "Presentation Title",
                    fontSizePt = 40f,
                    colorArgb = theme.titleColorArgb,
                    bold = true,
                    align = SlideTextAlign.LEFT,
                    vAlign = SlideVerticalAlign.BOTTOM,
                    fontFamily = theme.titleFontFamily,
                    phType = "ctrTitle"
                )
                elements += textPlaceholder(
                    x = 0.08f, y = 0.58f, w = 0.78f, h = 0.14f,
                    text = "Tap twice to add subtitle or presenter name",
                    fontSizePt = 20f,
                    colorArgb = blendArgb(theme.bodyColorArgb, theme.backgroundColorArgb, 0.2f),
                    align = SlideTextAlign.LEFT,
                    vAlign = SlideVerticalAlign.TOP,
                    phType = "subTitle"
                )
            }

            SlideLayoutType.TITLE_AND_CONTENT -> {
                elements += textPlaceholder(
                    x = 0.06f, y = 0.06f, w = 0.88f, h = 0.14f,
                    text = seedTitle ?: "Slide Title",
                    fontSizePt = 28f,
                    colorArgb = theme.titleColorArgb,
                    bold = true,
                    vAlign = SlideVerticalAlign.MIDDLE,
                    fontFamily = theme.titleFontFamily,
                    phType = "title"
                )
                elements += textPlaceholder(
                    x = 0.06f, y = 0.23f, w = 0.88f, h = 0.68f,
                    text = "Add main point here\nAdd supporting details\nDouble-tap any text box to edit",
                    fontSizePt = 18f,
                    colorArgb = theme.bodyColorArgb,
                    bulletKind = SlideBulletKind.BULLET,
                    phType = "body"
                )
            }

            SlideLayoutType.SECTION_HEADER -> {
                elements += SlideVisualElement.ShapeElement(
                    xFrac = 0f, yFrac = 0f, wFrac = 1f, hFrac = 0.58f,
                    kind = SlideShapeKind.RECTANGLE,
                    fill = SlideFill.Solid(accentHex)
                )
                elements += textPlaceholder(
                    x = 0.08f, y = 0.22f, w = 0.84f, h = 0.26f,
                    text = seedTitle ?: "Section Title",
                    fontSizePt = 36f,
                    colorArgb = Color.WHITE,
                    bold = true,
                    vAlign = SlideVerticalAlign.BOTTOM,
                    fontFamily = theme.titleFontFamily,
                    phType = "title"
                )
                elements += textPlaceholder(
                    x = 0.08f, y = 0.63f, w = 0.80f, h = 0.18f,
                    text = "Section overview or key takeaway",
                    fontSizePt = 19f,
                    colorArgb = theme.bodyColorArgb,
                    phType = "body"
                )
            }

            SlideLayoutType.TWO_CONTENT -> {
                elements += textPlaceholder(
                    x = 0.06f, y = 0.06f, w = 0.88f, h = 0.13f,
                    text = seedTitle ?: "Two Column Layout",
                    fontSizePt = 28f,
                    colorArgb = theme.titleColorArgb,
                    bold = true,
                    fontFamily = theme.titleFontFamily,
                    phType = "title"
                )
                elements += textPlaceholder(
                    x = 0.06f, y = 0.22f, w = 0.42f, h = 0.69f,
                    text = "Left column content\nKey metric or bullet\nSupporting point",
                    fontSizePt = 17f,
                    colorArgb = theme.bodyColorArgb,
                    bulletKind = SlideBulletKind.BULLET,
                    phType = "body",
                    fill = SlideFill.Solid(subtleCardFill),
                    stroke = SlideStroke(borderColor, 0.75f)
                )
                elements += textPlaceholder(
                    x = 0.52f, y = 0.22f, w = 0.42f, h = 0.69f,
                    text = "Right column content\nKey metric or bullet\nSupporting point",
                    fontSizePt = 17f,
                    colorArgb = theme.bodyColorArgb,
                    bulletKind = SlideBulletKind.BULLET,
                    phType = "body",
                    fill = SlideFill.Solid(subtleCardFill),
                    stroke = SlideStroke(borderColor, 0.75f)
                )
            }

            SlideLayoutType.COMPARISON -> {
                elements += textPlaceholder(
                    x = 0.06f, y = 0.06f, w = 0.88f, h = 0.12f,
                    text = seedTitle ?: "Comparison",
                    fontSizePt = 28f,
                    colorArgb = theme.titleColorArgb,
                    bold = true,
                    fontFamily = theme.titleFontFamily,
                    phType = "title"
                )
                elements += textPlaceholder(
                    x = 0.06f, y = 0.21f, w = 0.42f, h = 0.10f,
                    text = "Option A",
                    fontSizePt = 18f,
                    colorArgb = Color.WHITE,
                    bold = true,
                    align = SlideTextAlign.CENTER,
                    vAlign = SlideVerticalAlign.MIDDLE,
                    fill = SlideFill.Solid(theme.primaryColorArgb)
                )
                elements += textPlaceholder(
                    x = 0.52f, y = 0.21f, w = 0.42f, h = 0.10f,
                    text = "Option B",
                    fontSizePt = 18f,
                    colorArgb = Color.WHITE,
                    bold = true,
                    align = SlideTextAlign.CENTER,
                    vAlign = SlideVerticalAlign.MIDDLE,
                    fill = SlideFill.Solid(theme.accentColorArgb)
                )
                elements += textPlaceholder(
                    x = 0.06f, y = 0.33f, w = 0.42f, h = 0.58f,
                    text = "Advantage one\nAdvantage two\nCost & timeline",
                    fontSizePt = 16f,
                    colorArgb = theme.bodyColorArgb,
                    bulletKind = SlideBulletKind.BULLET,
                    fill = SlideFill.Solid(subtleCardFill),
                    stroke = SlideStroke(borderColor, 0.75f)
                )
                elements += textPlaceholder(
                    x = 0.52f, y = 0.33f, w = 0.42f, h = 0.58f,
                    text = "Advantage one\nAdvantage two\nCost & timeline",
                    fontSizePt = 16f,
                    colorArgb = theme.bodyColorArgb,
                    bulletKind = SlideBulletKind.BULLET,
                    fill = SlideFill.Solid(subtleCardFill),
                    stroke = SlideStroke(borderColor, 0.75f)
                )
            }

            SlideLayoutType.TITLE_ONLY -> {
                elements += textPlaceholder(
                    x = 0.06f, y = 0.06f, w = 0.88f, h = 0.14f,
                    text = seedTitle ?: "Slide Title",
                    fontSizePt = 28f,
                    colorArgb = theme.titleColorArgb,
                    bold = true,
                    fontFamily = theme.titleFontFamily,
                    phType = "title"
                )
            }

            SlideLayoutType.BLANK -> Unit

            SlideLayoutType.CONTENT_WITH_CAPTION -> {
                elements += textPlaceholder(
                    x = 0.06f, y = 0.10f, w = 0.30f, h = 0.16f,
                    text = seedTitle ?: "Key Topic",
                    fontSizePt = 24f,
                    colorArgb = theme.titleColorArgb,
                    bold = true,
                    fontFamily = theme.titleFontFamily,
                    phType = "title"
                )
                elements += textPlaceholder(
                    x = 0.06f, y = 0.28f, w = 0.30f, h = 0.58f,
                    text = "Describe the visual or dataset shown on the right.",
                    fontSizePt = 16f,
                    colorArgb = theme.bodyColorArgb,
                    phType = "body"
                )
                elements += textPlaceholder(
                    x = 0.40f, y = 0.10f, w = 0.54f, h = 0.80f,
                    text = "Content Area\nAdd bullets, chart box, or table",
                    fontSizePt = 18f,
                    colorArgb = theme.bodyColorArgb,
                    align = SlideTextAlign.CENTER,
                    vAlign = SlideVerticalAlign.MIDDLE,
                    fill = SlideFill.Solid(subtleCardFill),
                    stroke = SlideStroke(borderColor, 1f, dashed = true)
                )
            }

            SlideLayoutType.PICTURE_WITH_CAPTION -> {
                elements += SlideVisualElement.ShapeElement(
                    xFrac = 0.06f, yFrac = 0.10f, wFrac = 0.56f, hFrac = 0.78f,
                    kind = SlideShapeKind.ROUND_RECT,
                    fill = SlideFill.Solid(subtleCardFill),
                    stroke = SlideStroke(theme.primaryColorArgb, 1.25f, dashed = true),
                    textBody = SlideTextBody(
                        paragraphs = listOf(
                            SlideParagraph(
                                runs = listOf(
                                    SlideTextRun(
                                        text = "Use Insert > Picture to place an image here",
                                        fontSizePt = 16f,
                                        colorArgb = theme.primaryColorArgb,
                                        bold = true
                                    )
                                ),
                                align = SlideTextAlign.CENTER
                            )
                        ),
                        verticalAlign = SlideVerticalAlign.MIDDLE
                    )
                )
                elements += textPlaceholder(
                    x = 0.65f, y = 0.14f, w = 0.29f, h = 0.18f,
                    text = seedTitle ?: "Featured Visual",
                    fontSizePt = 22f,
                    colorArgb = theme.titleColorArgb,
                    bold = true,
                    fontFamily = theme.titleFontFamily,
                    phType = "title"
                )
                elements += textPlaceholder(
                    x = 0.65f, y = 0.35f, w = 0.29f, h = 0.50f,
                    text = "Add image caption, source, or key takeaway here.",
                    fontSizePt = 15f,
                    colorArgb = theme.bodyColorArgb,
                    phType = "body"
                )
            }

            SlideLayoutType.VERTICAL_TITLE_AND_TEXT -> {
                elements += SlideVisualElement.ShapeElement(
                    xFrac = 0.04f, yFrac = 0.08f, wFrac = 0.24f, hFrac = 0.84f,
                    kind = SlideShapeKind.ROUND_RECT,
                    fill = SlideFill.Solid(theme.primaryColorArgb),
                    textBody = SlideTextBody(
                        paragraphs = listOf(
                            SlideParagraph(
                                runs = listOf(
                                    SlideTextRun(
                                        text = seedTitle ?: "Vertical Topic",
                                        fontSizePt = 24f,
                                        colorArgb = Color.WHITE,
                                        bold = true,
                                        fontFamily = theme.titleFontFamily
                                    )
                                ),
                                align = SlideTextAlign.CENTER
                            )
                        ),
                        verticalAlign = SlideVerticalAlign.MIDDLE
                    )
                )
                elements += textPlaceholder(
                    x = 0.32f, y = 0.10f, w = 0.62f, h = 0.80f,
                    text = "Point one details\nPoint two details\nPoint three details",
                    fontSizePt = 18f,
                    colorArgb = theme.bodyColorArgb,
                    bulletKind = SlideBulletKind.NUMBERED,
                    phType = "body"
                )
            }

            SlideLayoutType.VERTICAL_TITLE_AND_CONTENT -> {
                elements += SlideVisualElement.ShapeElement(
                    xFrac = 0f, yFrac = 0f, wFrac = 1f, hFrac = 0.24f,
                    kind = SlideShapeKind.RECTANGLE,
                    fill = SlideFill.Solid(subtleCardFill)
                )
                elements += textPlaceholder(
                    x = 0.06f, y = 0.04f, w = 0.88f, h = 0.16f,
                    text = seedTitle ?: "Executive Summary",
                    fontSizePt = 28f,
                    colorArgb = theme.primaryColorArgb,
                    bold = true,
                    vAlign = SlideVerticalAlign.MIDDLE,
                    fontFamily = theme.titleFontFamily,
                    phType = "title"
                )
                elements += textPlaceholder(
                    x = 0.06f, y = 0.30f, w = 0.88f, h = 0.60f,
                    text = "Summary highlight one\nSummary highlight two\nAction item & owner",
                    fontSizePt = 18f,
                    colorArgb = theme.bodyColorArgb,
                    bulletKind = SlideBulletKind.BULLET,
                    phType = "body"
                )
            }
        }

        val slide = PptxSlide(
            index = index,
            title = "",
            bodyLines = emptyList(),
            notes = "",
            slideWidthPt = slideWidthPt,
            slideHeightPt = slideHeightPt,
            background = SlideFill.Solid(theme.backgroundColorArgb),
            elements = elements,
            layoutType = layoutType
        )
        return recomputeSlideSummary(slide)
    }

    fun applyThemeToSlide(
        slide: PptxSlide,
        theme: PresentationThemeSpec,
        applyFonts: Boolean = true
    ): PptxSlide {
        val subtleCardFill = blendArgb(theme.backgroundColorArgb, theme.primaryColorArgb, 0.09f)
        val borderColor = blendArgb(theme.backgroundColorArgb, theme.bodyColorArgb, 0.28f)

        fun restyleShape(
            el: SlideVisualElement.ShapeElement,
            isMaster: Boolean
        ): SlideVisualElement.ShapeElement {
            if (el.isInkStroke) return el

            val firstRun = el.textBody?.paragraphs?.firstOrNull()?.runs?.firstOrNull()
            val maxSizePt = el.textBody?.paragraphs?.flatMap { it.runs }?.maxOfOrNull { it.fontSizePt } ?: 16f
            val isTitleRole = el.placeholderType == "title" ||
                el.placeholderType == "ctrTitle" ||
                (el.placeholderType == null && el.textBody != null && (maxSizePt >= 23f || (el.yFrac < 0.25f && el.hFrac < 0.26f && maxSizePt >= 16f)))
            val isSubtitleRole = el.placeholderType == "subTitle"

            // Adapt fills cleanly for theme changes without touching ImageFill
            val nextFill: SlideFill? = when (val f = el.fill) {
                null -> null
                is SlideFill.ImageFill -> f
                is SlideFill.LinearGradient -> f
                is SlideFill.Solid -> {
                    when {
                        // Decorative accent divider bar with no text
                        el.textBody == null && (el.hFrac <= 0.04f || el.wFrac <= 0.04f) ->
                            SlideFill.Solid(theme.primaryColorArgb)
                        // Subtle neutral card/panel fill -> adapt to new theme surface card
                        isNeutralTintColor(f.colorArgb) ->
                            SlideFill.Solid(subtleCardFill)
                        else -> f
                    }
                }
            }

            val nextStroke: SlideStroke? = el.stroke?.let { st ->
                if (el.kind == SlideShapeKind.LINE) {
                    st.copy(colorArgb = theme.accentColorArgb)
                } else if (isNeutralTintColor(st.colorArgb)) {
                    st.copy(colorArgb = borderColor)
                } else {
                    st
                }
            }

            // Compute actual surface color under text inside this shape
            val effectiveBgArgb: Int? = when (nextFill) {
                null -> theme.backgroundColorArgb
                is SlideFill.Solid -> nextFill.colorArgb
                is SlideFill.LinearGradient -> nextFill.colors.firstOrNull() ?: theme.backgroundColorArgb
                is SlideFill.ImageFill -> null // Keep existing text color over embedded photo fills unless illegible
            }

            val updatedText = el.textBody?.let { tb ->
                tb.copy(
                    paragraphs = tb.paragraphs.map { p ->
                        val nextBulletColor = if (p.bulletColorArgb != null && effectiveBgArgb != null) {
                            pickReadableTextColor(effectiveBgArgb, theme.primaryColorArgb, theme.accentColorArgb)
                        } else {
                            p.bulletColorArgb
                        }
                        p.copy(
                            bulletColorArgb = nextBulletColor,
                            runs = p.runs.map { r ->
                                val nextColor = when {
                                    effectiveBgArgb == null -> r.colorArgb
                                    nextFill == null -> when {
                                        isTitleRole -> theme.titleColorArgb
                                        isSubtitleRole -> blendArgb(theme.bodyColorArgb, theme.backgroundColorArgb, 0.16f)
                                        isMaster -> blendArgb(theme.bodyColorArgb, theme.backgroundColorArgb, 0.28f)
                                        else -> theme.bodyColorArgb
                                    }
                                    else -> {
                                        val preferred = if (isTitleRole) theme.titleColorArgb else theme.bodyColorArgb
                                        pickReadableTextColor(effectiveBgArgb, preferred, r.colorArgb)
                                    }
                                }
                                val nextFont = if (applyFonts) {
                                    if (isTitleRole) theme.titleFontFamily else theme.bodyFontFamily
                                } else {
                                    r.fontFamily
                                }
                                r.copy(
                                    colorArgb = nextColor,
                                    fontFamily = nextFont
                                )
                            }
                        )
                    }
                )
            }

            return el.copy(
                fill = nextFill,
                stroke = nextStroke,
                textBody = updatedText
            )
        }

        // Preserve all PictureElements & content shapes on masterElements, but drop opaque full-canvas old backgrounds
        val updatedMasterElements = slide.masterElements.mapNotNull { el ->
            when (el) {
                is SlideVisualElement.PictureElement -> el
                is SlideVisualElement.ShapeElement -> {
                    val isFullCanvasBg = el.textBody == null && el.wFrac >= 0.80f && el.hFrac >= 0.80f && el.fill !is SlideFill.ImageFill
                    if (isFullCanvasBg) null else restyleShape(el, isMaster = true)
                }
                is SlideVisualElement.TableElement -> el
            }
        }

        val evenRowBg = blendArgb(theme.backgroundColorArgb, theme.primaryColorArgb, 0.08f)
        val oddRowBg = theme.backgroundColorArgb
        val updatedElements = slide.elements.map { el ->
            when (el) {
                is SlideVisualElement.PictureElement -> el
                is SlideVisualElement.ShapeElement -> restyleShape(el, isMaster = false)
                is SlideVisualElement.TableElement -> {
                    val nextRows = el.rows.mapIndexed { rIdx, row ->
                        row.map { cell ->
                            val cellFill = when {
                                rIdx == 0 -> theme.primaryColorArgb
                                rIdx % 2 == 1 -> evenRowBg
                                else -> oddRowBg
                            }
                            val cellTextColor = if (rIdx == 0) {
                                pickReadableTextColor(cellFill, Color.WHITE, 0xFF0F172A.toInt())
                            } else {
                                pickReadableTextColor(cellFill, theme.bodyColorArgb, theme.titleColorArgb)
                            }
                            cell.copy(
                                fillColorArgb = cellFill,
                                borderColorArgb = borderColor,
                                paragraphs = cell.paragraphs.map { p ->
                                    p.copy(
                                        runs = p.runs.map { r ->
                                            r.copy(
                                                colorArgb = cellTextColor,
                                                fontFamily = if (applyFonts) theme.bodyFontFamily else r.fontFamily
                                            )
                                        }
                                    )
                                }
                            )
                        }
                    }
                    el.copy(rows = nextRows)
                }
            }
        }

        return recomputeSlideSummary(
            slide.copy(
                background = SlideFill.Solid(theme.backgroundColorArgb),
                masterElements = updatedMasterElements,
                elements = updatedElements
            )
        )
    }

    fun applyThemeToDocument(
        doc: PresentationDocument,
        theme: PresentationThemeSpec,
        applyFonts: Boolean = true
    ): PresentationDocument {
        val updatedSlides = doc.slides.map { applyThemeToSlide(it, theme, applyFonts = applyFonts) }
        return doc.copy(
            slides = updatedSlides,
            theme = theme,
            dirtySlideIds = doc.dirtySlideIds + updatedSlides.map { it.id },
            structureModified = true
        )
    }

    internal fun relativeLuminance(argb: Int): Double {
        fun linearize(channel: Int): Double {
            val srgb = (channel and 0xFF) / 255.0
            return if (srgb <= 0.03928) srgb / 12.92 else Math.pow((srgb + 0.055) / 1.055, 2.4)
        }
        val r = linearize(argb ushr 16)
        val g = linearize(argb ushr 8)
        val b = linearize(argb)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    internal fun contrastRatio(fgArgb: Int, bgArgb: Int): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun isNeutralTintColor(argb: Int): Boolean {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val spread = max(r, max(g, b)) - min(r, min(g, b))
        return spread <= 28
    }

    private fun pickReadableTextColor(bgArgb: Int, primaryChoice: Int, secondaryChoice: Int): Int {
        if (contrastRatio(primaryChoice, bgArgb) >= 4.5) return primaryChoice
        if (contrastRatio(secondaryChoice, bgArgb) >= 4.5) return secondaryChoice
        val white = 0xFFFFFFFF.toInt()
        val darkInk = 0xFF111827.toInt()
        return if (contrastRatio(white, bgArgb) >= contrastRatio(darkInk, bgArgb)) white else darkInk
    }

    fun updateSlideSize(doc: PresentationDocument, newWidthPt: Float, newHeightPt: Float): PresentationDocument {
        val updatedSlides = doc.slides.map {
            it.copy(slideWidthPt = newWidthPt, slideHeightPt = newHeightPt)
        }
        return doc.copy(
            slides = updatedSlides,
            slideWidthPt = newWidthPt,
            slideHeightPt = newHeightPt,
            dirtySlideIds = doc.dirtySlideIds + updatedSlides.map { it.id },
            structureModified = true
        )
    }

    fun createDefaultTable(rows: Int, cols: Int, theme: PresentationThemeSpec): SlideVisualElement.TableElement {
        val rCount = rows.coerceIn(1, 10)
        val cCount = cols.coerceIn(1, 10)
        val headerBg = theme.primaryColorArgb
        val evenBg = blendArgb(theme.backgroundColorArgb, theme.primaryColorArgb, 0.08f)
        val oddBg = theme.backgroundColorArgb
        val borderArgb = blendArgb(theme.backgroundColorArgb, theme.bodyColorArgb, 0.30f)

        val tableRows = List(rCount) { r ->
            List(cCount) { c ->
                val isHeader = r == 0
                val label = if (isHeader) "Column ${c + 1}" else ""
                SlideTableCell(
                    paragraphs = listOf(
                        SlideParagraph(
                            runs = listOf(
                                SlideTextRun(
                                    text = label,
                                    fontSizePt = if (isHeader) 14f else 13f,
                                    colorArgb = if (isHeader) Color.WHITE else theme.bodyColorArgb,
                                    bold = isHeader,
                                    fontFamily = theme.bodyFontFamily
                                )
                            ),
                            align = if (isHeader) SlideTextAlign.CENTER else SlideTextAlign.LEFT
                        )
                    ),
                    fillColorArgb = when {
                        isHeader -> headerBg
                        r % 2 == 1 -> evenBg
                        else -> oddBg
                    },
                    borderColorArgb = borderArgb,
                    borderWidthPt = 0.75f,
                    verticalAlign = SlideVerticalAlign.MIDDLE
                )
            }
        }
        val rowHeightFrac = (0.08f * rCount).coerceIn(0.18f, 0.65f)
        return SlideVisualElement.TableElement(
            id = UUID.randomUUID().toString(),
            xFrac = 0.12f,
            yFrac = 0.24f,
            wFrac = 0.76f,
            hFrac = rowHeightFrac,
            rows = tableRows,
            colWidthsFrac = List(cCount) { 1f / cCount },
            rowHeightsFrac = List(rCount) { 1f / rCount }
        )
    }

    fun pointsToInkShapeElement(
        pointsNorm: List<Pair<Float, Float>>,
        colorArgb: Int,
        strokeWidthPt: Float,
        opacity: Float = 1f
    ): SlideVisualElement.ShapeElement? {
        if (pointsNorm.isEmpty()) return null
        val simplified = if (pointsNorm.size == 1) {
            listOf(pointsNorm.first(), (pointsNorm.first().first + 0.002f) to (pointsNorm.first().second + 0.002f))
        } else {
            pointsNorm
        }
        val minX = (simplified.minOf { it.first } - 0.006f).coerceIn(0f, 0.99f)
        val minY = (simplified.minOf { it.second } - 0.006f).coerceIn(0f, 0.99f)
        val maxX = (simplified.maxOf { it.first } + 0.006f).coerceIn(minX + 0.01f, 1f)
        val maxY = (simplified.maxOf { it.second } + 0.006f).coerceIn(minY + 0.01f, 1f)
        val w = (maxX - minX).coerceAtLeast(0.01f)
        val h = (maxY - minY).coerceAtLeast(0.01f)

        val cmds = ArrayList<SlidePathCmd>(simplified.size)
        simplified.forEachIndexed { idx, (px, py) ->
            val nx = ((px - minX) / w).coerceIn(0f, 1f)
            val ny = ((py - minY) / h).coerceIn(0f, 1f)
            if (idx == 0) {
                cmds.add(SlidePathCmd.MoveTo(nx, ny))
            } else {
                cmds.add(SlidePathCmd.LineTo(nx, ny))
            }
        }
        return SlideVisualElement.ShapeElement(
            id = UUID.randomUUID().toString(),
            xFrac = minX,
            yFrac = minY,
            wFrac = w,
            hFrac = h,
            opacity = opacity.coerceIn(0.05f, 1f),
            altText = "PaperlyInk",
            kind = SlideShapeKind.CUSTOM_PATH,
            customPaths = listOf(cmds),
            fill = null,
            stroke = SlideStroke(colorArgb = colorArgb, widthPt = strokeWidthPt),
            isInkStroke = true
        )
    }

    fun recomputeSlideSummary(slide: PptxSlide): PptxSlide {
        val extracted = mutableListOf<String>()
        for (el in slide.elements) {
            when (el) {
                is SlideVisualElement.ShapeElement -> {
                    el.textBody?.paragraphs?.forEach { p ->
                        val t = p.runs.joinToString("") { it.text }.trim()
                        if (t.isNotEmpty()) extracted.add(t)
                    }
                }
                is SlideVisualElement.TableElement -> {
                    el.rows.forEach { row ->
                        val line = row.map { cell ->
                            cell.paragraphs.joinToString(" ") { p -> p.runs.joinToString("") { it.text }.trim() }.trim()
                        }.filter { it.isNotEmpty() }.joinToString(" | ")
                        if (line.isNotEmpty()) extracted.add(line)
                    }
                }
                is SlideVisualElement.PictureElement -> Unit
            }
        }
        val title = extracted.firstOrNull().orEmpty().ifBlank { "Slide ${slide.index}" }
        val body = extracted.drop(1)
        return slide.copy(title = title, bodyLines = body)
    }

    fun blendArgb(base: Int, tint: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        val inv = 1f - f
        val r = (((base ushr 16) and 0xFF) * inv + ((tint ushr 16) and 0xFF) * f).toInt().coerceIn(0, 255)
        val g = (((base ushr 8) and 0xFF) * inv + ((tint ushr 8) and 0xFF) * f).toInt().coerceIn(0, 255)
        val b = ((base and 0xFF) * inv + (tint and 0xFF) * f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}

data class PptxRecoveryDraftInfo(
    val sessionKey: String,
    val draftFile: File,
    val displayName: String,
    val savedAtMs: Long
)

object PptxRecoveryManager {

    private fun recoveryDir(context: Context): File =
        File(context.filesDir, "ppt_recovery").apply { mkdirs() }

    private fun safeKey(key: String): String =
        key.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64).ifBlank { "default" }

    fun saveRecoveryDraft(
        context: Context,
        sessionKey: String,
        displayName: String,
        document: PresentationDocument
    ) {
        val dir = recoveryDir(context)
        val key = safeKey(sessionKey)
        val draftZip = File(dir, "$key.pptx")
        val metaFile = File(dir, "$key.meta")
        PptxOoxmlWriter.writePresentation(document, draftZip)
        metaFile.writeText("$displayName\n${System.currentTimeMillis()}")
    }

    fun checkRecoveryDraft(context: Context, sessionKey: String): PptxRecoveryDraftInfo? {
        val dir = recoveryDir(context)
        val key = safeKey(sessionKey)
        val draftZip = File(dir, "$key.pptx")
        val metaFile = File(dir, "$key.meta")
        if (!draftZip.exists() || draftZip.length() <= 0L || !metaFile.exists()) return null
        val lines = runCatching { metaFile.readLines() }.getOrNull() ?: return null
        val name = lines.firstOrNull().orEmpty().ifBlank { "Recovered.pptx" }
        val ts = lines.getOrNull(1)?.toLongOrNull() ?: draftZip.lastModified()
        return PptxRecoveryDraftInfo(
            sessionKey = sessionKey,
            draftFile = draftZip,
            displayName = name,
            savedAtMs = ts
        )
    }

    fun clearRecoveryDraft(context: Context, sessionKey: String) {
        val dir = recoveryDir(context)
        val key = safeKey(sessionKey)
        runCatching { File(dir, "$key.pptx").delete() }
        runCatching { File(dir, "$key.meta").delete() }
    }
}
