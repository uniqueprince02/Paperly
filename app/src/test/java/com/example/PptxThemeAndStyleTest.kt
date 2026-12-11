package com.example

import com.example.model.PptxSlide
import com.example.model.PresentationDocument
import com.example.model.PresentationThemes
import com.example.model.SlideFill
import com.example.model.SlideLayoutType
import com.example.model.SlideParagraph
import com.example.model.SlideShapeKind
import com.example.model.SlideStroke
import com.example.model.SlideTableCell
import com.example.model.SlideTextBody
import com.example.model.SlideTextRun
import com.example.model.SlideVisualElement
import com.example.scanner.camera.ScannerShutterSoundPlayer
import com.example.service.PptxOoxmlWriter
import com.example.service.PptxPresentationTemplates
import com.example.service.PptxService
import com.example.service.SlideFontRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.math.abs

class PptxThemeAndStyleTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun minimalValidPngBytes(): ByteArray = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
        0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, 0xC4.toByte(), 0x89.toByte(),
        0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41, 0x54,
        0x78, 0x9C.toByte(), 0x63, 0x00, 0x01, 0x00, 0x00, 0x05, 0x00, 0x01,
        0x0D, 0x0A, 0x2D, 0xB4.toByte(),
        0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
        0xAE.toByte(), 0x42, 0x60, 0x82.toByte()
    )

    @Test
    fun richFontShadowStrokeAndBorder_roundTripThroughOoxml() = runTest {
        val outFile = tempFolder.newFile("styled_text.pptx")
        val styledRun = SlideTextRun(
            text = "Styled Headline",
            fontSizePt = 34f,
            colorArgb = 0xFFFFE066.toInt(),
            bold = true,
            italic = true,
            highlightColorArgb = 0xFF1E293B.toInt(),
            fontFamily = "Playfair Display",
            shadow = true,
            shadowColorArgb = 0x99000000.toInt(),
            shadowRadiusPt = 5.5f,
            textOutlineColorArgb = 0xFFC4501B.toInt(),
            textOutlineWidthPt = 2.0f
        )
        val styledBox = SlideVisualElement.ShapeElement(
            id = "styled-box-1",
            xFrac = 0.08f,
            yFrac = 0.14f,
            wFrac = 0.84f,
            hFrac = 0.30f,
            kind = SlideShapeKind.ROUND_RECT,
            fill = SlideFill.Solid(0xFF0F172A.toInt()),
            stroke = SlideStroke(colorArgb = 0xFF38BDF8.toInt(), widthPt = 2.5f, dashed = true),
            textBody = SlideTextBody(paragraphs = listOf(SlideParagraph(runs = listOf(styledRun))))
        )

        val baseDoc = PptxOoxmlWriter.createBlankPresentation(
            initialLayout = SlideLayoutType.BLANK,
            theme = PresentationThemes.ALL.first { it.id == "midnight_slate" }
        )
        val firstSlide = baseDoc.slides.first().copy(elements = listOf(styledBox))
        val doc = baseDoc.copy(
            slides = listOf(firstSlide),
            dirtySlideIds = setOf(firstSlide.id),
            structureModified = true
        )

        PptxOoxmlWriter.writePresentation(doc, outFile)
        val reopened = PptxService().readPresentation(outFile)
        assertEquals(1, reopened.slides.size)

        val shape = reopened.slides.first().elements.first() as SlideVisualElement.ShapeElement
        assertEquals(SlideShapeKind.ROUND_RECT, shape.kind)
        assertNotNull(shape.stroke)
        assertEquals(0xFF38BDF8.toInt(), shape.stroke?.colorArgb)
        assertEquals(true, shape.stroke?.dashed)

        val parsedRun = shape.textBody?.paragraphs?.firstOrNull()?.runs?.firstOrNull()
        assertNotNull(parsedRun)
        assertEquals("Styled Headline", parsedRun!!.text)
        assertEquals("Playfair Display", parsedRun.fontFamily)
        assertTrue(parsedRun.shadow)
        assertTrue(parsedRun.shadowRadiusPt >= 4f)
        assertEquals(0xFFC4501B.toInt(), parsedRun.textOutlineColorArgb)
        assertEquals(2.0f, parsedRun.textOutlineWidthPt, 0.25f)
    }

    @Test
    fun applyThemeToOpenedPresentation_preservesAllImagesTextTablesAndReadableContrast() {
        val slideImageBytes = minimalValidPngBytes()
        val masterLogoBytes = minimalValidPngBytes() + byteArrayOf(0x01, 0x02)

        // Simulate an arbitrary imported .ppt/.pptx slide without placeholderType tags
        val importedSlide = PptxSlide(
            index = 1,
            title = "Quarterly Sales",
            bodyLines = emptyList(),
            notes = "",
            slideWidthPt = 960f,
            slideHeightPt = 540f,
            background = SlideFill.Solid(0xFFFFFFFF.toInt()),
            masterElements = listOf(
                // Fullscreen opaque white backdrop rectangle often emitted by PowerPoint masters
                SlideVisualElement.ShapeElement(
                    id = "master-bg-rect",
                    xFrac = 0f,
                    yFrac = 0f,
                    wFrac = 1f,
                    hFrac = 1f,
                    fill = SlideFill.Solid(0xFFFFFFFF.toInt())
                ),
                // Decorative non-fullscreen master logo image that MUST be preserved
                SlideVisualElement.PictureElement(
                    id = "master-logo",
                    xFrac = 0.85f,
                    yFrac = 0.04f,
                    wFrac = 0.10f,
                    hFrac = 0.08f,
                    imageBytes = masterLogoBytes
                )
            ),
            elements = listOf(
                SlideVisualElement.ShapeElement(
                    id = "imported-title",
                    xFrac = 0.06f,
                    yFrac = 0.06f,
                    wFrac = 0.72f,
                    hFrac = 0.14f,
                    placeholderType = null,
                    fill = null,
                    textBody = SlideTextBody(
                        paragraphs = listOf(
                            SlideParagraph(
                                runs = listOf(
                                    SlideTextRun(
                                        text = "Quarterly Sales",
                                        fontSizePt = 32f,
                                        colorArgb = 0xFF111111.toInt(),
                                        bold = true,
                                        fontFamily = "Arial"
                                    )
                                )
                            )
                        )
                    )
                ),
                SlideVisualElement.PictureElement(
                    id = "chart-photo",
                    xFrac = 0.56f,
                    yFrac = 0.24f,
                    wFrac = 0.36f,
                    hFrac = 0.45f,
                    imageBytes = slideImageBytes,
                    altText = "Revenue Chart"
                ),
                SlideVisualElement.ShapeElement(
                    id = "imported-body-card",
                    xFrac = 0.06f,
                    yFrac = 0.24f,
                    wFrac = 0.46f,
                    hFrac = 0.40f,
                    placeholderType = null,
                    fill = SlideFill.Solid(0xFFF3F4F6.toInt()),
                    stroke = SlideStroke(colorArgb = 0xFFD1D5DB.toInt(), widthPt = 1f),
                    textBody = SlideTextBody(
                        paragraphs = listOf(
                            SlideParagraph(
                                runs = listOf(
                                    SlideTextRun(
                                        text = "Revenue grew 38% YoY",
                                        fontSizePt = 18f,
                                        colorArgb = 0xFF1F2937.toInt(),
                                        fontFamily = "Calibri"
                                    )
                                )
                            )
                        )
                    )
                ),
                SlideVisualElement.TableElement(
                    id = "imported-table",
                    xFrac = 0.06f,
                    yFrac = 0.68f,
                    wFrac = 0.86f,
                    hFrac = 0.22f,
                    rows = listOf(
                        listOf(
                            SlideTableCell(
                                paragraphs = listOf(
                                    SlideParagraph(
                                        runs = listOf(SlideTextRun(text = "Region", colorArgb = 0xFFFFFFFF.toInt()))
                                    )
                                ),
                                fillColorArgb = 0xFF1E3A8A.toInt()
                            )
                        ),
                        listOf(
                            SlideTableCell(
                                paragraphs = listOf(
                                    SlideParagraph(
                                        runs = listOf(SlideTextRun(text = "APAC", colorArgb = 0xFF111111.toInt()))
                                    )
                                ),
                                fillColorArgb = 0xFFFFFFFF.toInt()
                            )
                        )
                    )
                )
            )
        )

        val importedDoc = PresentationDocument(
            slides = listOf(importedSlide),
            slideWidthPt = 960f,
            slideHeightPt = 540f,
            theme = PresentationThemes.DEFAULT
        )

        // Apply Dark Theme with theme fonts
        val darkTheme = PresentationThemes.ALL.first { it.id == "midnight_slate" }
        val darkThemedDoc = PptxPresentationTemplates.applyThemeToDocument(
            doc = importedDoc,
            theme = darkTheme,
            applyFonts = true
        )
        val darkSlide = darkThemedDoc.slides.first()

        // Blocking old master fullscreen rectangle should be removed so theme background shows cleanly
        assertFalse(darkSlide.masterElements.any { it.id == "master-bg-rect" })
        // Master image & slide image must be completely preserved
        val preservedMasterLogo = darkSlide.masterElements.filterIsInstance<SlideVisualElement.PictureElement>().single()
        assertArrayEquals(masterLogoBytes, preservedMasterLogo.imageBytes)
        val preservedSlideImg = darkSlide.elements.filterIsInstance<SlideVisualElement.PictureElement>().single()
        assertArrayEquals(slideImageBytes, preservedSlideImg.imageBytes)
        assertEquals("Revenue Chart", preservedSlideImg.altText)
        assertEquals(0.56f, preservedSlideImg.xFrac, 0.001f)

        // Title and body text should preserve strings, adopt theme fonts, and have >= 4.5 contrast
        val titleEl = darkSlide.elements.first { it.id == "imported-title" } as SlideVisualElement.ShapeElement
        val titleRun = titleEl.textBody!!.paragraphs.first().runs.first()
        assertEquals("Quarterly Sales", titleRun.text)
        assertEquals(darkTheme.titleFontFamily, titleRun.fontFamily)
        assertTrue(
            "Title contrast too low on dark theme: ${PptxPresentationTemplates.contrastRatio(titleRun.colorArgb, darkTheme.backgroundColorArgb)}",
            PptxPresentationTemplates.contrastRatio(titleRun.colorArgb, darkTheme.backgroundColorArgb) >= 4.5
        )

        val bodyEl = darkSlide.elements.first { it.id == "imported-body-card" } as SlideVisualElement.ShapeElement
        val bodyFillColor = (bodyEl.fill as SlideFill.Solid).colorArgb
        val bodyRun = bodyEl.textBody!!.paragraphs.first().runs.first()
        assertEquals("Revenue grew 38% YoY", bodyRun.text)
        assertEquals(darkTheme.bodyFontFamily, bodyRun.fontFamily)
        assertTrue(
            "Card body contrast too low: ${PptxPresentationTemplates.contrastRatio(bodyRun.colorArgb, bodyFillColor)}",
            PptxPresentationTemplates.contrastRatio(bodyRun.colorArgb, bodyFillColor) >= 4.5
        )

        // Apply Light Theme while opting out of overriding existing fonts
        val lightTheme = PresentationThemes.ALL.first { it.id == "sage_minimal" }
        val lightKeepFontDoc = PptxPresentationTemplates.applyThemeToDocument(
            doc = importedDoc,
            theme = lightTheme,
            applyFonts = false
        )
        val lightTitleEl = lightKeepFontDoc.slides.first().elements.first { it.id == "imported-title" } as SlideVisualElement.ShapeElement
        val lightTitleRun = lightTitleEl.textBody!!.paragraphs.first().runs.first()
        assertEquals("Arial", lightTitleRun.fontFamily)
        assertTrue(PptxPresentationTemplates.contrastRatio(lightTitleRun.colorArgb, lightTheme.backgroundColorArgb) >= 4.5)

        // Verify table cells preserved
        val tableEl = lightKeepFontDoc.slides.first().elements.filterIsInstance<SlideVisualElement.TableElement>().single()
        assertEquals("Region", tableEl.rows[0][0].paragraphs[0].runs[0].text)
        assertEquals("APAC", tableEl.rows[1][0].paragraphs[0].runs[0].text)
    }

    @Test
    fun allPresentationFontsAndThemesHaveValidCatalogMetadata() {
        assertTrue("Expected at least 12 bundled presentation fonts", SlideFontRegistry.CATALOG.size >= 12)
        assertTrue("Expected at least 12 themes", PresentationThemes.ALL.size >= 12)
        PresentationThemes.ALL.forEach { theme ->
            assertTrue(
                "Theme ${theme.name} title contrast too low",
                PptxPresentationTemplates.contrastRatio(theme.titleColorArgb, theme.backgroundColorArgb) >= 4.5
            )
            assertTrue(
                "Theme ${theme.name} body contrast too low",
                PptxPresentationTemplates.contrastRatio(theme.bodyColorArgb, theme.backgroundColorArgb) >= 4.5
            )
        }
    }

    @Test
    fun mechanicalShutterSoundGenerator_producesAudibleTransientClickWaveform() {
        val samples = ScannerShutterSoundPlayer.buildMechanicalShutterClickSamples(44_100)
        assertTrue(samples.size in 1500..3000)
        val peak = samples.maxOf { abs(it.toInt()) }
        assertTrue("Expected crisp non-silent shutter transient, peak=$peak", peak > 4_000)
    }
}
