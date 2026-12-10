package com.example.service

import com.example.model.PptxSlide
import com.example.model.PresentationDocument
import com.example.model.PresentationThemeSpec
import com.example.model.SlideBulletKind
import com.example.model.SlideFill
import com.example.model.SlideLayoutType
import com.example.model.SlideParagraph
import com.example.model.SlideShapeKind
import com.example.model.SlideStroke
import com.example.model.SlideTableCell
import com.example.model.SlideTextAlign
import com.example.model.SlideTextBody
import com.example.model.SlideTextRun
import com.example.model.SlideTransitionSpec
import com.example.model.SlideTransitionType
import com.example.model.SlideVerticalAlign
import com.example.model.SlideVisualElement
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Pure-Kotlin factory constructing richly styled, editable multi-slide [PresentationDocument]s
 * for all built-in starter themes and designer templates.
 */
object PptTemplateDeckFactory {

    private const val WIDE_W = 960f
    private const val WIDE_H = 540f

    fun buildPresentation(
        template: PptTemplateSpec,
        customDeckTitle: String? = null
    ): PresentationDocument {
        if (template.isStarterQuickCard) {
            val slide = PptxPresentationTemplates.createSlideFromLayout(
                index = 1,
                layoutType = SlideLayoutType.TITLE_SLIDE,
                theme = template.theme,
                slideWidthPt = WIDE_W,
                slideHeightPt = WIDE_H,
                seedTitle = customDeckTitle?.takeIf { it.isNotBlank() }
            )
            return PresentationDocument(
                slides = listOf(slide),
                slideWidthPt = WIDE_W,
                slideHeightPt = WIDE_H,
                theme = template.theme,
                sourceFormat = "pptx",
                dirtySlideIds = setOf(slide.id),
                structureModified = true
            )
        }

        val profile = DeckBlueprintRegistry.profileFor(template, customDeckTitle)
        val slides = buildMultiSlideDeck(template, profile)
        return PresentationDocument(
            slides = slides,
            slideWidthPt = WIDE_W,
            slideHeightPt = WIDE_H,
            theme = template.theme,
            sourceFormat = "pptx",
            dirtySlideIds = slides.map { it.id }.toSet(),
            structureModified = true
        )
    }

    private fun buildMultiSlideDeck(
        tpl: PptTemplateSpec,
        profile: DeckProfile
    ): List<PptxSlide> {
        val theme = tpl.theme
        val bgArgb = theme.backgroundColorArgb
        val primary = theme.primaryColorArgb
        val accent = theme.accentColorArgb
        val titleColor = theme.titleColorArgb
        val bodyColor = theme.bodyColorArgb
        val isDarkCanvas = relativeLuminance(bgArgb) < 0.35f
        val surfaceTint = if (isDarkCanvas) {
            mixArgb(bgArgb, primary, 0.22f)
        } else {
            mixArgb(bgArgb, primary, 0.08f)
        }
        val subtleBorder = mixArgb(bgArgb, bodyColor, 0.28f)
        val pillTextColor = contrastTextOn(primary)

        val slideList = mutableListOf<PptxSlide>()
        val total = tpl.slideCount.coerceIn(5, 8)

        // Slide 1: Signature Hero Cover matching template visual style
        slideList += buildCoverSlide(tpl, profile, isDarkCanvas, surfaceTint, pillTextColor)

        // Slide 2: Agenda / Executive Overview (3 numbered pillar cards)
        slideList += makeSlide(
            index = 2,
            bg = SlideFill.Solid(bgArgb),
            notes = "Introduce core sections and presentation scope.",
            transition = SlideTransitionSpec(SlideTransitionType.FADE, 0.6f),
            layoutType = SlideLayoutType.TITLE_AND_CONTENT
        ) { els ->
            els += rect(0f, 0f, 1f, 0.014f, fill = SlideFill.Solid(primary))
            els += pill(0.06f, 0.07f, 0.16f, 0.055f, profile.sectionTag, surfaceTint, primary, 11f, theme.titleFontFamily)
            els += textBox(0.06f, 0.13f, 0.88f, 0.12f, profile.agendaTitle, 28f, titleColor, bold = true, fontFamily = theme.titleFontFamily, phType = "title")

            val colW = 0.275f
            val gap = 0.03f
            profile.pillars.take(3).forEachIndexed { idx, pillar ->
                val x = 0.06f + idx * (colW + gap)
                els += cardBox(x, 0.29f, colW, 0.56f, surfaceTint, subtleBorder)
                els += pill(x + 0.02f, 0.33f, 0.075f, 0.07f, "0${idx + 1}", if (idx == 1) accent else primary, contrastTextOn(if (idx == 1) accent else primary), 14f, theme.titleFontFamily)
                els += textBox(x + 0.02f, 0.43f, colW - 0.04f, 0.12f, pillar.first, 17f, titleColor, bold = true, fontFamily = theme.titleFontFamily)
                els += textBox(x + 0.02f, 0.56f, colW - 0.04f, 0.25f, pillar.second, 13.5f, bodyColor, fontFamily = theme.bodyFontFamily)
            }
        }

        // Slide 3: KPI / Highlight Metrics Dashboard
        slideList += makeSlide(
            index = 3,
            bg = if (isDarkCanvas) SlideFill.LinearGradient(listOf(bgArgb, mixArgb(bgArgb, primary, 0.18f)), listOf(0f, 1f), 135f) else SlideFill.Solid(bgArgb),
            notes = "Walk through baseline metrics and performance delta.",
            transition = SlideTransitionSpec(SlideTransitionType.PUSH, 0.6f),
            layoutType = SlideLayoutType.TWO_CONTENT
        ) { els ->
            els += textBox(0.06f, 0.07f, 0.88f, 0.12f, profile.kpiHeading, 28f, titleColor, bold = true, fontFamily = theme.titleFontFamily, phType = "title")
            els += textBox(0.06f, 0.19f, 0.86f, 0.08f, profile.kpiSubtitle, 15f, bodyColor, fontFamily = theme.bodyFontFamily)

            val kpis = profile.kpis
            kpis.take(4).forEachIndexed { i, kpi ->
                val x = 0.06f + i * 0.225f
                els += cardBox(x, 0.31f, 0.205f, 0.33f, surfaceTint, if (i == 0) accent else subtleBorder, strokeW = if (i == 0) 1.5f else 0.75f)
                els += rect(x + 0.02f, 0.34f, 0.06f, 0.012f, fill = SlideFill.Solid(if (i % 2 == 0) primary else accent), round = true)
                els += textBox(x + 0.02f, 0.38f, 0.165f, 0.13f, kpi.first, 28f, if (i == 0) accent else titleColor, bold = true, fontFamily = theme.titleFontFamily)
                els += textBox(x + 0.02f, 0.52f, 0.165f, 0.09f, kpi.second, 12.5f, bodyColor, fontFamily = theme.bodyFontFamily)
            }
            els += cardBox(0.06f, 0.70f, 0.88f, 0.18f, mixArgb(bgArgb, accent, 0.12f), subtleBorder)
            els += textBox(0.08f, 0.73f, 0.84f, 0.12f, profile.kpiTakeaway, 14.5f, titleColor, bold = true, fontFamily = theme.bodyFontFamily, vAlign = SlideVerticalAlign.MIDDLE)
        }

        // Slide 4: Two-Column Comparison / Problem vs Solution
        slideList += makeSlide(
            index = 4,
            bg = SlideFill.Solid(bgArgb),
            notes = "Compare current baseline against target approach.",
            transition = SlideTransitionSpec(SlideTransitionType.WIPE, 0.55f),
            layoutType = SlideLayoutType.COMPARISON
        ) { els ->
            els += textBox(0.06f, 0.07f, 0.88f, 0.12f, profile.compareTitle, 28f, titleColor, bold = true, fontFamily = theme.titleFontFamily, phType = "title")
            els += pill(0.06f, 0.22f, 0.42f, 0.085f, profile.leftColTitle, primary, contrastTextOn(primary), 16f, theme.titleFontFamily)
            els += pill(0.52f, 0.22f, 0.42f, 0.085f, profile.rightColTitle, accent, contrastTextOn(accent), 16f, theme.titleFontFamily)

            els += cardBox(0.06f, 0.33f, 0.42f, 0.56f, surfaceTint, subtleBorder)
            els += textBox(0.085f, 0.37f, 0.37f, 0.48f, profile.leftBullets, 15.5f, bodyColor, bullets = SlideBulletKind.BULLET, fontFamily = theme.bodyFontFamily, phType = "body")

            els += cardBox(0.52f, 0.33f, 0.42f, 0.56f, surfaceTint, subtleBorder)
            els += textBox(0.545f, 0.37f, 0.37f, 0.48f, profile.rightBullets, 15.5f, bodyColor, bullets = SlideBulletKind.BULLET, fontFamily = theme.bodyFontFamily, phType = "body")
        }

        // Slide 5 (when total >= 6): Structured Milestones / Data Table
        if (total >= 6) {
            slideList += makeSlide(
                index = slideList.size + 1,
                bg = SlideFill.Solid(bgArgb),
                notes = "Review deliverables table, owners, and completion metrics.",
                transition = SlideTransitionSpec(SlideTransitionType.FADE, 0.55f),
                layoutType = SlideLayoutType.TITLE_AND_CONTENT
            ) { els ->
                els += textBox(0.06f, 0.07f, 0.88f, 0.12f, profile.tableTitle, 28f, titleColor, bold = true, fontFamily = theme.titleFontFamily, phType = "title")
                els += styledTable(profile.tableHeaders, profile.tableRows, theme)
            }
        }

        // Slide 6 (when total >= 7): Picture & Narrative Split
        if (total >= 7) {
            slideList += makeSlide(
                index = slideList.size + 1,
                bg = SlideFill.Solid(bgArgb),
                notes = "Use Insert > Picture to place visual media or product screenshot on the left.",
                transition = SlideTransitionSpec(SlideTransitionType.FADE, 0.55f),
                layoutType = SlideLayoutType.PICTURE_WITH_CAPTION
            ) { els ->
                els += SlideVisualElement.ShapeElement(
                    id = UUID.randomUUID().toString(),
                    xFrac = 0.06f, yFrac = 0.12f, wFrac = 0.50f, hFrac = 0.76f,
                    kind = SlideShapeKind.ROUND_RECT,
                    roundRadiusFrac = 0.06f,
                    fill = SlideFill.LinearGradient(listOf(primary, accent), listOf(0f, 1f), 45f),
                    stroke = SlideStroke(contrastTextOn(primary), 1.25f, dashed = true),
                    textBody = SlideTextBody(
                        paragraphs = listOf(
                            SlideParagraph(
                                runs = listOf(
                                    SlideTextRun(
                                        text = "Visual Showcase Area\nUse Insert > Picture to drop product photo or chart",
                                        fontSizePt = 16f,
                                        colorArgb = contrastTextOn(primary),
                                        bold = true,
                                        fontFamily = theme.bodyFontFamily
                                    )
                                ),
                                align = SlideTextAlign.CENTER
                            )
                        ),
                        verticalAlign = SlideVerticalAlign.MIDDLE
                    )
                )
                els += textBox(0.60f, 0.14f, 0.34f, 0.16f, profile.visualTitle, 24f, titleColor, bold = true, fontFamily = theme.titleFontFamily, phType = "title")
                els += textBox(0.60f, 0.34f, 0.34f, 0.50f, profile.visualBody, 15.5f, bodyColor, bullets = SlideBulletKind.BULLET, fontFamily = theme.bodyFontFamily, phType = "body")
            }
        }

        // Slide 7 (when total >= 8): Section Spotlight / Quote
        if (total >= 8) {
            slideList += makeSlide(
                index = slideList.size + 1,
                bg = SlideFill.LinearGradient(listOf(primary, mixArgb(primary, accent, 0.65f)), listOf(0f, 1f), 120f),
                notes = "Key spotlight or market thesis statement.",
                transition = SlideTransitionSpec(SlideTransitionType.ZOOM, 0.6f),
                layoutType = SlideLayoutType.SECTION_HEADER
            ) { els ->
                val inkOnHero = contrastTextOn(primary)
                els += rect(0.08f, 0.24f, 0.12f, 0.015f, fill = SlideFill.Solid(inkOnHero), round = true)
                els += textBox(0.08f, 0.29f, 0.84f, 0.36f, profile.quoteLine, 30f, inkOnHero, bold = true, italic = true, fontFamily = theme.titleFontFamily, phType = "title")
                els += textBox(0.08f, 0.69f, 0.72f, 0.12f, profile.quoteAttribution, 16f, mixArgb(inkOnHero, primary, 0.22f), fontFamily = theme.bodyFontFamily, phType = "subTitle")
            }
        }

        // Final Closing / Thank You Slide
        slideList += makeSlide(
            index = slideList.size + 1,
            bg = if (isDarkCanvas) SlideFill.Solid(bgArgb) else SlideFill.Solid(mixArgb(bgArgb, primary, 0.05f)),
            notes = "Thank attendees and share contact details or next action.",
            transition = SlideTransitionSpec(SlideTransitionType.FADE, 0.65f),
            layoutType = SlideLayoutType.TITLE_ONLY
        ) { els ->
            els += rect(0f, 0.88f, 1f, 0.12f, fill = SlideFill.LinearGradient(listOf(primary, accent), listOf(0f, 1f), 0f))
            els += textBox(0.08f, 0.25f, 0.84f, 0.20f, profile.closingTitle, 38f, titleColor, bold = true, fontFamily = theme.titleFontFamily, align = SlideTextAlign.CENTER, phType = "ctrTitle")
            els += textBox(0.14f, 0.48f, 0.72f, 0.16f, profile.closingSubtitle, 18f, bodyColor, fontFamily = theme.bodyFontFamily, align = SlideTextAlign.CENTER, phType = "subTitle")
            els += pill(0.32f, 0.68f, 0.36f, 0.09f, profile.closingCta, primary, pillTextColor, 15f, theme.titleFontFamily)
        }

        return slideList
    }

    private fun buildCoverSlide(
        tpl: PptTemplateSpec,
        profile: DeckProfile,
        isDarkCanvas: Boolean,
        surfaceTint: Int,
        pillTextColor: Int
    ): PptxSlide {
        val t = tpl.theme
        val bgFill: SlideFill = when (tpl.id) {
            "tpl_apps_software_gradient", "tpl_blurry_gradient", "tpl_creative_brief", "tpl_startup_pitch_meridian" ->
                SlideFill.LinearGradient(
                    colors = listOf(t.backgroundColorArgb, mixArgb(t.backgroundColorArgb, t.primaryColorArgb, 0.35f), mixArgb(t.backgroundColorArgb, t.accentColorArgb, 0.25f)),
                    stops = listOf(0f, 0.55f, 1f),
                    angleDeg = 135f
                )
            "tpl_modernist_signal" -> SlideFill.Solid(t.primaryColorArgb)
            else -> SlideFill.Solid(t.backgroundColorArgb)
        }

        return makeSlide(
            index = 1,
            bg = bgFill,
            notes = "Cover slide generated from ${tpl.title} template.",
            transition = SlideTransitionSpec(SlideTransitionType.FADE, 0.6f),
            layoutType = SlideLayoutType.TITLE_SLIDE
        ) { els ->
            when (tpl.id) {
                "tpl_modernist_signal" -> {
                    els += rect(0.07f, 0.14f, 0.18f, 0.018f, fill = SlideFill.Solid(0xFFFFFFFF.toInt()), round = true)
                    els += textBox(0.07f, 0.24f, 0.86f, 0.34f, profile.coverTitle, 44f, 0xFFFFFFFF.toInt(), bold = true, fontFamily = t.titleFontFamily, phType = "ctrTitle")
                    els += textBox(0.07f, 0.61f, 0.78f, 0.16f, profile.coverSubtitle, 18f, 0xFFFFE4DE.toInt(), fontFamily = t.bodyFontFamily, phType = "subTitle")
                }
                "tpl_civic_geometry", "tpl_colorblock_modern" -> {
                    els += rect(0.68f, 0f, 0.32f, 1f, fill = SlideFill.Solid(mixArgb(t.backgroundColorArgb, t.primaryColorArgb, 0.28f)))
                    els += rect(0.68f, 0.62f, 0.32f, 0.38f, fill = SlideFill.Solid(t.accentColorArgb))
                    els += pill(0.07f, 0.16f, 0.20f, 0.065f, tpl.category.label.uppercase(), t.primaryColorArgb, pillTextColor, 11f, t.titleFontFamily)
                    els += textBox(0.07f, 0.28f, 0.58f, 0.32f, profile.coverTitle, 38f, t.titleColorArgb, bold = true, fontFamily = t.titleFontFamily, phType = "ctrTitle")
                    els += textBox(0.07f, 0.62f, 0.56f, 0.16f, profile.coverSubtitle, 16f, t.bodyColorArgb, fontFamily = t.bodyFontFamily, phType = "subTitle")
                }
                "tpl_startup_pitch_meridian", "tpl_apps_software_gradient" -> {
                    els += cardBox(0.66f, 0.16f, 0.27f, 0.68f, mixArgb(t.backgroundColorArgb, t.primaryColorArgb, 0.18f), t.primaryColorArgb, strokeW = 1.25f)
                    els += textBox(0.69f, 0.22f, 0.21f, 0.12f, profile.kpis[0].first, 28f, t.accentColorArgb, bold = true, fontFamily = t.titleFontFamily)
                    els += textBox(0.69f, 0.33f, 0.21f, 0.08f, profile.kpis[0].second, 12f, t.bodyColorArgb, fontFamily = t.bodyFontFamily)
                    els += textBox(0.69f, 0.45f, 0.21f, 0.12f, profile.kpis[1].first, 28f, t.titleColorArgb, bold = true, fontFamily = t.titleFontFamily)
                    els += textBox(0.69f, 0.56f, 0.21f, 0.08f, profile.kpis[1].second, 12f, t.bodyColorArgb, fontFamily = t.bodyFontFamily)
                    els += textBox(0.69f, 0.67f, 0.21f, 0.10f, profile.kpis[2].first, 24f, t.primaryColorArgb, bold = true, fontFamily = t.titleFontFamily)

                    els += pill(0.07f, 0.18f, 0.22f, 0.06f, tpl.category.label.uppercase(), t.primaryColorArgb, pillTextColor, 11f, t.titleFontFamily)
                    els += textBox(0.07f, 0.29f, 0.55f, 0.30f, profile.coverTitle, 40f, t.titleColorArgb, bold = true, fontFamily = t.titleFontFamily, phType = "ctrTitle")
                    els += textBox(0.07f, 0.61f, 0.55f, 0.18f, profile.coverSubtitle, 17f, t.bodyColorArgb, fontFamily = t.bodyFontFamily, phType = "subTitle")
                }
                else -> {
                    els += rect(0.07f, 0.18f, 0.13f, 0.018f, fill = SlideFill.Solid(t.primaryColorArgb), round = true)
                    els += pill(0.07f, 0.23f, 0.21f, 0.06f, tpl.category.label.uppercase(), surfaceTint, t.primaryColorArgb, 11f, t.titleFontFamily)
                    els += textBox(0.07f, 0.33f, 0.84f, 0.28f, profile.coverTitle, 40f, t.titleColorArgb, bold = true, fontFamily = t.titleFontFamily, phType = "ctrTitle")
                    els += textBox(0.07f, 0.63f, 0.78f, 0.15f, profile.coverSubtitle, 18f, t.bodyColorArgb, fontFamily = t.bodyFontFamily, phType = "subTitle")
                    els += rect(0f, 0.94f, 1f, 0.06f, fill = SlideFill.LinearGradient(listOf(t.primaryColorArgb, t.accentColorArgb), listOf(0f, 1f), 0f))
                }
            }
        }
    }

    private inline fun makeSlide(
        index: Int,
        bg: SlideFill,
        notes: String,
        transition: SlideTransitionSpec,
        layoutType: SlideLayoutType,
        builder: (MutableList<SlideVisualElement>) -> Unit
    ): PptxSlide {
        val els = mutableListOf<SlideVisualElement>()
        builder(els)
        val slide = PptxSlide(
            index = index,
            title = "",
            bodyLines = emptyList(),
            notes = notes,
            slideWidthPt = WIDE_W,
            slideHeightPt = WIDE_H,
            background = bg,
            elements = els,
            layoutType = layoutType,
            transition = transition
        )
        return PptxPresentationTemplates.recomputeSlideSummary(slide)
    }

    private fun rect(
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        fill: SlideFill,
        round: Boolean = false
    ) = SlideVisualElement.ShapeElement(
        id = UUID.randomUUID().toString(),
        xFrac = x, yFrac = y, wFrac = w, hFrac = h,
        kind = if (round) SlideShapeKind.ROUND_RECT else SlideShapeKind.RECTANGLE,
        roundRadiusFrac = if (round) 0.35f else 0f,
        fill = fill
    )

    private fun cardBox(
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        fillColor: Int,
        strokeColor: Int,
        strokeW: Float = 0.8f
    ) = SlideVisualElement.ShapeElement(
        id = UUID.randomUUID().toString(),
        xFrac = x, yFrac = y, wFrac = w, hFrac = h,
        kind = SlideShapeKind.ROUND_RECT,
        roundRadiusFrac = 0.06f,
        fill = SlideFill.Solid(fillColor),
        stroke = SlideStroke(strokeColor, strokeW)
    )

    private fun pill(
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        text: String,
        bgColor: Int,
        textColor: Int,
        fontSizePt: Float,
        fontFamily: String
    ) = SlideVisualElement.ShapeElement(
        id = UUID.randomUUID().toString(),
        xFrac = x, yFrac = y, wFrac = w, hFrac = h,
        kind = SlideShapeKind.ROUND_RECT,
        roundRadiusFrac = 0.4f,
        fill = SlideFill.Solid(bgColor),
        textBody = SlideTextBody(
            paragraphs = listOf(
                SlideParagraph(
                    runs = listOf(
                        SlideTextRun(
                            text = text,
                            fontSizePt = fontSizePt,
                            colorArgb = textColor,
                            bold = true,
                            fontFamily = fontFamily
                        )
                    ),
                    align = SlideTextAlign.CENTER
                )
            ),
            verticalAlign = SlideVerticalAlign.MIDDLE,
            marginLeftPt = 6f,
            marginRightPt = 6f
        )
    )

    private fun textBox(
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
        bullets: SlideBulletKind = SlideBulletKind.NONE,
        fontFamily: String = "Sans",
        phType: String? = null
    ): SlideVisualElement.ShapeElement {
        val lines = text.split('\n').ifEmpty { listOf("") }
        return SlideVisualElement.ShapeElement(
            id = UUID.randomUUID().toString(),
            xFrac = x, yFrac = y, wFrac = w, hFrac = h,
            placeholderType = phType,
            kind = SlideShapeKind.RECTANGLE,
            textBody = SlideTextBody(
                paragraphs = lines.mapIndexed { idx, line ->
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
                        bullet = if (bullets == SlideBulletKind.BULLET) "•" else null,
                        bulletKind = bullets,
                        bulletNumberStart = idx + 1,
                        spaceAfterPt = 6f,
                        lineSpacingMult = 1.2f
                    )
                },
                verticalAlign = vAlign,
                marginLeftPt = 6f,
                marginRightPt = 6f
            )
        )
    }

    private fun styledTable(
        headers: List<String>,
        rows: List<List<String>>,
        theme: PresentationThemeSpec
    ): SlideVisualElement.TableElement {
        val allRows = listOf(headers) + rows
        val cols = headers.size.coerceAtLeast(1)
        val isDarkCanvas = relativeLuminance(theme.backgroundColorArgb) < 0.35f
        val headerBg = theme.primaryColorArgb
        val evenBg = if (isDarkCanvas) mixArgb(theme.backgroundColorArgb, theme.primaryColorArgb, 0.20f) else mixArgb(theme.backgroundColorArgb, theme.primaryColorArgb, 0.08f)
        val oddBg = theme.backgroundColorArgb
        val borderColor = mixArgb(theme.backgroundColorArgb, theme.bodyColorArgb, 0.25f)
        val headerInk = contrastTextOn(headerBg)

        val cells = allRows.mapIndexed { rIdx, row ->
            val isHdr = rIdx == 0
            List(cols) { cIdx ->
                val txt = row.getOrElse(cIdx) { "" }
                SlideTableCell(
                    paragraphs = listOf(
                        SlideParagraph(
                            runs = listOf(
                                SlideTextRun(
                                    text = txt,
                                    fontSizePt = if (isHdr) 14f else 13f,
                                    colorArgb = if (isHdr) headerInk else theme.bodyColorArgb,
                                    bold = isHdr,
                                    fontFamily = theme.bodyFontFamily
                                )
                            ),
                            align = if (isHdr) SlideTextAlign.CENTER else SlideTextAlign.LEFT
                        )
                    ),
                    fillColorArgb = when {
                        isHdr -> headerBg
                        rIdx % 2 == 1 -> evenBg
                        else -> oddBg
                    },
                    borderColorArgb = borderColor,
                    borderWidthPt = 0.75f,
                    verticalAlign = SlideVerticalAlign.MIDDLE
                )
            }
        }
        return SlideVisualElement.TableElement(
            id = UUID.randomUUID().toString(),
            xFrac = 0.06f, yFrac = 0.24f, wFrac = 0.88f, hFrac = 0.62f,
            rows = cells,
            colWidthsFrac = List(cols) { 1f / cols },
            rowHeightsFrac = List(cells.size) { 1f / cells.size }
        )
    }

    private fun mixArgb(baseArgb: Int, blendArgb: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        val r = (((baseArgb ushr 16) and 0xFF) * (1f - t) + ((blendArgb ushr 16) and 0xFF) * t).roundToInt()
        val g = (((baseArgb ushr 8) and 0xFF) * (1f - t) + ((blendArgb ushr 8) and 0xFF) * t).roundToInt()
        val b = ((baseArgb and 0xFF) * (1f - t) + (blendArgb and 0xFF) * t).roundToInt()
        return (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    }

    private fun relativeLuminance(argb: Int): Float {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun contrastTextOn(bgArgb: Int): Int {
        return if (relativeLuminance(bgArgb) > 0.56f) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt()
    }
}

private data class DeckProfile(
    val coverTitle: String,
    val coverSubtitle: String,
    val sectionTag: String,
    val agendaTitle: String,
    val pillars: List<Pair<String, String>>,
    val kpiHeading: String,
    val kpiSubtitle: String,
    val kpis: List<Pair<String, String>>,
    val kpiTakeaway: String,
    val compareTitle: String,
    val leftColTitle: String,
    val rightColTitle: String,
    val leftBullets: String,
    val rightBullets: String,
    val tableTitle: String,
    val tableHeaders: List<String>,
    val tableRows: List<List<String>>,
    val visualTitle: String,
    val visualBody: String,
    val quoteLine: String,
    val quoteAttribution: String,
    val closingTitle: String,
    val closingSubtitle: String,
    val closingCta: String
)

private object DeckBlueprintRegistry {

    fun profileFor(tpl: PptTemplateSpec, customTitle: String?): DeckProfile {
        val title = customTitle?.takeIf { it.isNotBlank() } ?: tpl.title
        return when (tpl.id) {
            "tpl_startup_pitch_meridian", "tpl_agritech_pitch", "tpl_startup_strategy" -> DeckProfile(
                coverTitle = title,
                coverSubtitle = "Investor & Strategy Presentation · Double-tap any text to customize",
                sectionTag = "OVERVIEW",
                agendaTitle = "Executive Thesis & Plan",
                pillars = listOf(
                    "Market Problem" to "Identify high-friction workflows costing teams time and budget every week.",
                    "Our Solution" to "Automated mobile-first workflows that cut cycle times by over 60%.",
                    "Traction & Ask" to "Proven cohort retention and clear capital allocation for 18 months."
                ),
                kpiHeading = "Key Growth Metrics",
                kpiSubtitle = "Snapshot of customer adoption, revenue velocity, and net retention.",
                kpis = listOf("5.2M" to "Addressable Users", "312K" to "Active Accounts", "$3.8M" to "Annual Run Rate", "124%" to "Net Retention"),
                kpiTakeaway = "Highlight: Organic referrals drive 64% of new customer acquisition at near-zero CAC.",
                compareTitle = "Market Landscape",
                leftColTitle = "Legacy Workflows",
                rightColTitle = "With Our Platform",
                leftBullets = "Manual spreadsheets and slow exports\nFragmented tools across devices\nLimited offline reliability",
                rightBullets = "Real-time structured collaboration\nUnified cross-device editing\nInstant PDF & PPTX export offline",
                tableTitle = "Quarterly Roadmap & Milestones",
                tableHeaders = listOf("Quarter", "Focus Area", "Target Metric", "Owner"),
                tableRows = listOf(
                    listOf("Q1", "Enterprise Onboarding", "150+ Teams", "Growth"),
                    listOf("Q2", "Offline Sync Engine", "99.9% Uptime", "Engineering"),
                    listOf("Q3", "Analytics Suite v2", "$5.0M ARR", "Product"),
                    listOf("Q4", "Global Expansion", "3 New Regions", "Operations")
                ),
                visualTitle = "Product Walkthrough",
                visualBody = "Designed for speed on touchscreens\nFull offline editing without lock-in\nInstant cloud & device sharing",
                quoteLine = "\"Clarity turns complex strategy into immediate execution across every team.\"",
                quoteAttribution = "— Leadership Team · Strategic Review",
                closingTitle = "Thank You",
                closingSubtitle = "Questions, partnership inquiries, and next steps.",
                closingCta = "Let's Connect"
            )

            "tpl_academic_research" -> DeckProfile(
                coverTitle = title,
                coverSubtitle = "Department Seminar & Thesis Defense · Presenter Name & Date",
                sectionTag = "ABSTRACT",
                agendaTitle = "Research Structure",
                pillars = listOf(
                    "Hypothesis" to "Core research question, scope boundaries, and theoretical foundation.",
                    "Methodology" to "Controlled dataset sampling, instrumentation, and evaluation criteria.",
                    "Key Findings" to "Quantitative results, statistical confidence, and future work."
                ),
                kpiHeading = "Study Outcomes",
                kpiSubtitle = "Measured sample coverage and experimental accuracy improvements.",
                kpis = listOf("1,480" to "Samples Analyzed", "94.6%" to "Model Precision", "p<0.01" to "Significance", "38%" to "Error Reduction"),
                kpiTakeaway = "Result: Proposed methodology outperformed the baseline benchmark across all test splits.",
                compareTitle = "Baseline vs. Proposed Approach",
                leftColTitle = "Prior Baseline",
                rightColTitle = "Proposed Method",
                leftBullets = "Sensitive to noisy input signals\nHigher computational overhead\nLimited cross-domain generalization",
                rightBullets = "Robust normalization pipeline\nLinear memory footprint\nConsistent transfer across datasets",
                tableTitle = "Experimental Results Summary",
                tableHeaders = listOf("Configuration", "Precision", "Recall", "Latency"),
                tableRows = listOf(
                    listOf("Baseline A", "81.4%", "79.2%", "42 ms"),
                    listOf("Baseline B", "86.0%", "84.5%", "38 ms"),
                    listOf("Proposed v1", "91.8%", "90.4%", "24 ms"),
                    listOf("Proposed Final", "94.6%", "93.9%", "19 ms")
                ),
                visualTitle = "System Architecture",
                visualBody = "Replace placeholder with experiment diagram\nHighlight key pipeline stages\nCite dataset sources cleanly",
                quoteLine = "\"Reproducible evidence bridges academic insight with real-world impact.\"",
                quoteAttribution = "— Research Committee Notes",
                closingTitle = "Questions & Discussion",
                closingSubtitle = "Thank you for attending · Department of Applied Sciences",
                closingCta = "View References"
            )

            "tpl_brand_guidelines" -> DeckProfile(
                coverTitle = title,
                coverSubtitle = "Visual Identity, Voice & Design System Standards",
                sectionTag = "IDENTITY",
                agendaTitle = "Core Brand Pillars",
                pillars = listOf(
                    "Logo & Mark" to "Clearspace rules, minimum scale sizing, and dark/light lockups.",
                    "Color & Type" to "Primary palette tokens, surface hierarchy, and headline pairings.",
                    "Brand Voice" to "Direct, human copy principles across product, web, and print."
                ),
                kpiHeading = "System Tokens Overview",
                kpiSubtitle = "Standardized rhythm, contrast compliance, and typographic ratios.",
                kpis = listOf("1.25x" to "Type Scale", "7:1" to "Text Contrast", "8 dp" to "Grid Unit", "4" to "Core Swatches"),
                kpiTakeaway = "Rule: Never distort, rotate, or recolor the primary wordmark outside approved tokens.",
                compareTitle = "Usage Do's & Don'ts",
                leftColTitle = "Do This",
                rightColTitle = "Avoid This",
                leftBullets = "Keep generous whitespace around marks\nPair high-contrast ink with clean surfaces\nUse consistent sentence-case labels",
                rightBullets = "Stretching logos non-proportionally\nLow-contrast pastel text on photos\nMixing unrelated decorative fonts",
                tableTitle = "Design Token Reference",
                tableHeaders = listOf("Token", "Role", "Weight / Size", "Usage"),
                tableRows = listOf(
                    listOf("Display", "Hero Titles", "Bold · 36-44pt", "Slide & Web Headers"),
                    listOf("Heading", "Section Titles", "SemiBold · 24pt", "Cards & Callouts"),
                    listOf("Body", "Primary Copy", "Regular · 15-18pt", "Narratives & Bullets"),
                    listOf("Label", "Tags & Badges", "Medium · 11-12pt", "Chips & Eyebrows")
                ),
                visualTitle = "Editorial Photography",
                visualBody = "Natural lighting & authentic framing\nAvoid stocky staged poses\nPreserve crisp horizon lines",
                quoteLine = "\"Consistency builds recognition before a single word is read.\"",
                quoteAttribution = "— Brand Systems Team",
                closingTitle = "Brand Toolkit Ready",
                closingSubtitle = "Download assets and apply consistent design across every deck.",
                closingCta = "Design Portal"
            )

            else -> DeckProfile(
                coverTitle = title,
                coverSubtitle = "${tpl.description.substringBefore('.')} · Edit any element freely",
                sectionTag = tpl.category.label.uppercase(),
                agendaTitle = "Presentation Outline",
                pillars = listOf(
                    "Context & Goals" to "Define clear objectives, audience priorities, and expected outcomes.",
                    "Core Insights" to "Highlight data-backed evidence, key trends, and strategic options.",
                    "Action Plan" to "Assign owners, target timelines, and immediate next steps."
                ),
                kpiHeading = "Performance Highlights",
                kpiSubtitle = "Snapshot of key deliverables, velocity, and team impact.",
                kpis = listOf("+42%" to "Efficiency Gain", "98.4%" to "Quality Score", "14" to "Active Workstreams", "$1.9M" to "Projected Value"),
                kpiTakeaway = "Insight: Focusing on core milestones delivered steady quarter-over-quarter momentum.",
                compareTitle = "Strategic Comparison",
                leftColTitle = "Current State",
                rightColTitle = "Future Vision",
                leftBullets = "Dispersed team notes and static files\nLonger review cycles across stakeholders\nInconsistent slide formatting",
                rightBullets = "Unified narrative in a cohesive theme\nFast visual alignment with clear owners\nExport-ready slides on any device",
                tableTitle = "Execution Timeline",
                tableHeaders = listOf("Phase", "Deliverable", "Status", "Target Date"),
                tableRows = listOf(
                    listOf("Phase 1", "Discovery & Brief", "Complete", "Week 1-2"),
                    listOf("Phase 2", "Design & Prototyping", "In Progress", "Week 3-4"),
                    listOf("Phase 3", "Review & Refinement", "Scheduled", "Week 5"),
                    listOf("Phase 4", "Launch & Handoff", "Planned", "Week 6")
                ),
                visualTitle = "Featured Highlights",
                visualBody = "Double-tap any heading or list to edit\nDrag elements to refine composition\nSwitch layouts or themes anytime",
                quoteLine = "\"Great presentations make complex ideas effortless to understand.\"",
                quoteAttribution = "— Crafted with ${tpl.title}",
                closingTitle = "Thank You",
                closingSubtitle = "Ready to present, export as PPTX or PDF, or share with your team.",
                closingCta = "Q & A"
            )
        }
    }
}
