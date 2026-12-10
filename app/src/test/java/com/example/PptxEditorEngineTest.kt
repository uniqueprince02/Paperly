package com.example

import android.graphics.Color
import com.example.model.AnimationEffect
import com.example.model.AnimationTrigger
import com.example.model.PresentationThemes
import com.example.model.SlideBulletKind
import com.example.model.SlideFill
import com.example.model.SlideLayoutType
import com.example.model.SlideParagraph
import com.example.model.SlideShapeKind
import com.example.model.SlideStroke
import com.example.model.SlideTextAlign
import com.example.model.SlideTextBody
import com.example.model.SlideTextRun
import com.example.model.SlideTransitionSpec
import com.example.model.SlideTransitionType
import com.example.model.SlideVisualElement
import com.example.service.OoxmlPptxParser
import com.example.service.PptxOoxmlWriter
import com.example.service.PptxPresentationTemplates
import com.example.service.PptxService
import com.example.ui.screens.pptx.PptxElementMutator
import com.example.ui.screens.pptx.PptxUndoController
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipInputStream

class PptxEditorEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun readZipEntries(file: File): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        ZipInputStream(FileInputStream(file)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    map[entry.name] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }
        return map
    }

    /** Minimal valid 1x1 PNG file header + IHDR + IDAT + IEND bytes for pure JVM tests. */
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
    fun allSlideLayouts_generateValidNonEmptySlides() {
        SlideLayoutType.entries.forEachIndexed { idx, layout ->
            val slide = PptxPresentationTemplates.createSlideFromLayout(
                index = idx + 1,
                layoutType = layout,
                theme = PresentationThemes.ALL[idx % PresentationThemes.ALL.size],
                seedTitle = "Title ${layout.name}"
            )
            assertEquals(idx + 1, slide.index)
            assertEquals(layout, slide.layoutType)
            if (layout != SlideLayoutType.BLANK) {
                assertTrue("Expected elements for $layout", slide.elements.isNotEmpty())
            }
        }
    }

    @Test
    fun createBlankWriteAndRoundTrip_preservesPackageStructureAndContent() = runTest {
        val outFile = tempFolder.newFile("blank_roundtrip.pptx")

        val doc = PptxOoxmlWriter.createBlankPresentation(
            initialLayout = SlideLayoutType.TITLE_SLIDE,
            theme = PresentationThemes.ALL[1],
            wide16x9 = true
        )
        assertEquals(960f, doc.slideWidthPt, 0.1f)
        assertEquals(540f, doc.slideHeightPt, 0.1f)

        PptxOoxmlWriter.writePresentation(doc, outFile)
        assertTrue(outFile.exists() && outFile.length() > 500L)

        val entries = readZipEntries(outFile)
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("_rels/.rels"))
        assertTrue(entries.containsKey("ppt/presentation.xml"))
        assertTrue(entries.containsKey("ppt/_rels/presentation.xml.rels"))
        assertTrue(entries.containsKey("ppt/slides/slide1.xml"))
        assertTrue(entries.containsKey("ppt/theme/theme1.xml"))

        val service = PptxService()
        val reopened = service.readPresentation(outFile)
        assertEquals(1, reopened.slides.size)
        assertEquals("Presentation Title", reopened.slides.first().title)
    }

    @Test
    fun richTextShapesInkTablesImagesTransitionsAnimationsNotesComments_roundTripCleanly() = runTest {
        val outFile = tempFolder.newFile("full_features_roundtrip.pptx")

        var doc = PptxOoxmlWriter.createBlankPresentation(
            initialLayout = SlideLayoutType.TITLE_AND_CONTENT,
            theme = PresentationThemes.DEFAULT
        )

        val richShape = SlideVisualElement.ShapeElement(
            xFrac = 0.08f,
            yFrac = 0.25f,
            wFrac = 0.42f,
            hFrac = 0.28f,
            kind = SlideShapeKind.HEXAGON,
            opacity = 0.85f,
            hyperlinkUrl = "https://example.com/report",
            altText = "Key Status Hexagon",
            fill = SlideFill.Solid(0xFF1E3A8A.toInt()),
            stroke = SlideStroke(colorArgb = 0xFFC4501B.toInt(), widthPt = 2f, dashed = true),
            textBody = SlideTextBody(
                paragraphs = listOf(
                    SlideParagraph(
                        runs = listOf(
                            SlideTextRun(
                                text = "Quarterly Metric",
                                fontSizePt = 16f,
                                colorArgb = Color.WHITE,
                                bold = true,
                                italic = true,
                                underline = true,
                                strikethrough = true,
                                highlightColorArgb = Color.YELLOW,
                                baselineOffset = 30000,
                                fontFamily = "Georgia"
                            )
                        ),
                        align = SlideTextAlign.CENTER,
                        bulletKind = SlideBulletKind.NUMBERED,
                        bulletNumberStart = 1
                    )
                )
            )
        )
        doc = PptxElementMutator.addElementToSlide(doc, 0, richShape)
        doc = PptxElementMutator.setElementAnimation(
            doc = doc,
            slideIndex = 0,
            elementId = richShape.id,
            effect = AnimationEffect.FLY_IN,
            trigger = AnimationTrigger.AFTER_PREVIOUS
        )

        val inkEl = PptxPresentationTemplates.pointsToInkShapeElement(
            pointsNorm = listOf(0.1f to 0.7f, 0.25f to 0.75f, 0.4f to 0.72f),
            colorArgb = Color.RED,
            strokeWidthPt = 4f,
            opacity = 0.9f
        )!!
        doc = PptxElementMutator.addElementToSlide(doc, 0, inkEl)

        var table = PptxPresentationTemplates.createDefaultTable(2, 2, doc.theme)
        table = PptxElementMutator.addTableRow(table)
        table = PptxElementMutator.addTableColumn(table)
        table = PptxElementMutator.updateTableCellText(table, 1, 1, "Cell 1,1")
        table = PptxElementMutator.updateTableCellFill(table, 1, 1, Color.CYAN)
        assertEquals(3, table.rows.size)
        assertEquals(3, table.rows.first().size)
        doc = PptxElementMutator.addElementToSlide(doc, 0, table)

        val pic = SlideVisualElement.PictureElement(
            xFrac = 0.56f,
            yFrac = 0.25f,
            wFrac = 0.32f,
            hFrac = 0.30f,
            imageBytes = minimalValidPngBytes(),
            cropLeftFrac = 0.10f,
            cropTopFrac = 0.05f,
            cropRightFrac = 0.15f,
            cropBottomFrac = 0.05f,
            altText = "Blue Swatch"
        )
        doc = PptxElementMutator.addElementToSlide(doc, 0, pic)

        doc = PptxElementMutator.applyTransition(
            doc = doc,
            slideIndex = 0,
            transition = SlideTransitionSpec(SlideTransitionType.FADE, durationSec = 1.1f),
            applyToAll = false
        )
        doc = PptxElementMutator.updateSlideAt(doc, 0) { it.copy(notes = "Remember Q4 forecast") }
        doc = PptxElementMutator.addComment(doc, 0, "Looks sharp!")

        val (docWithSlide2, newIdx) = PptxElementMutator.addSlide(doc, 0, SlideLayoutType.TWO_CONTENT)
        assertEquals(1, newIdx)
        doc = PptxElementMutator.toggleSlideHidden(docWithSlide2, setOf(1))

        PptxOoxmlWriter.writePresentation(doc, outFile)
        val reopened = PptxService().readPresentation(outFile)

        assertEquals(2, reopened.slides.size)
        val s1 = reopened.slides[0]
        val s2 = reopened.slides[1]
        assertFalse(s1.isHidden)
        assertTrue(s2.isHidden)
        assertEquals(SlideTransitionType.FADE, s1.transition.type)
        assertEquals("Remember Q4 forecast", s1.notes)
        assertEquals(1, s1.comments.size)
        assertEquals("Looks sharp!", s1.comments.first().text)

        val parsedHex = s1.elements.filterIsInstance<SlideVisualElement.ShapeElement>()
            .firstOrNull { it.kind == SlideShapeKind.HEXAGON }
        assertNotNull(parsedHex)
        assertEquals("https://example.com/report", parsedHex!!.hyperlinkUrl)
        assertEquals("Key Status Hexagon", parsedHex.altText)
        assertEquals(0.85f, parsedHex.opacity, 0.05f)
        assertEquals(1, parsedHex.animations.size)
        assertEquals(AnimationEffect.FLY_IN, parsedHex.animations.first().effect)
        assertEquals(AnimationTrigger.AFTER_PREVIOUS, parsedHex.animations.first().trigger)

        val run = parsedHex.textBody!!.paragraphs.first().runs.first()
        assertEquals("Quarterly Metric", run.text)
        assertTrue(run.bold && run.italic && run.underline && run.strikethrough)
        assertNotNull(run.highlightColorArgb)
        assertEquals(30000, run.baselineOffset)

        val parsedInk = s1.elements.filterIsInstance<SlideVisualElement.ShapeElement>()
            .firstOrNull { it.isInkStroke }
        assertNotNull(parsedInk)
        assertTrue(parsedInk!!.customPaths.first().size >= 3)

        val parsedTable = s1.elements.filterIsInstance<SlideVisualElement.TableElement>().firstOrNull()
        assertNotNull(parsedTable)
        assertEquals(3, parsedTable!!.rows.size)
        assertEquals(3, parsedTable.rows.first().size)
        val cellText = parsedTable.rows[1][1].paragraphs.first().runs.first().text
        assertEquals("Cell 1,1", cellText)

        val parsedPic = s1.elements.filterIsInstance<SlideVisualElement.PictureElement>().firstOrNull()
        assertNotNull(parsedPic)
        assertEquals(0.10f, parsedPic!!.cropLeftFrac, 0.02f)
        assertEquals(0.15f, parsedPic.cropRightFrac, 0.02f)
    }

    @Test
    fun lossAwarePreservation_keepsUntouchedSlideAndUnsupportedNodes() {
        val initialDoc = PptxOoxmlWriter.createBlankPresentation(SlideLayoutType.TITLE_SLIDE)
        val (twoSlideDoc, _) = PptxElementMutator.addSlide(initialDoc, 0, SlideLayoutType.TITLE_AND_CONTENT)

        val rawEntries = PptxOoxmlWriter.buildPackageEntries(twoSlideDoc).toMutableMap()
        val origSlide1 = String(rawEntries["ppt/slides/slide1.xml"]!!, Charsets.UTF_8)
        val injectedSlide1 = origSlide1.replace(
            "</p:spTree>",
            "<mc:AlternateContent><mc:Choice Requires=\"v\"><p:sp/></mc:Choice></mc:AlternateContent></p:spTree>"
        )
        rawEntries["ppt/slides/slide1.xml"] = injectedSlide1.toByteArray(Charsets.UTF_8)

        val parsed = OoxmlPptxParser.parsePresentation(rawEntries)
        assertEquals(2, parsed.slides.size)
        assertTrue(parsed.slides[0].preservedUnsupportedNodes.any { it.contains("AlternateContent") })

        val edited = PptxElementMutator.updateSlideAt(parsed, 1) { s ->
            s.copy(notes = "Edited slide 2 notes")
        }
        val rebuiltEntries = PptxOoxmlWriter.buildPackageEntries(edited)
        val rebuiltSlide1 = String(rebuiltEntries["ppt/slides/slide1.xml"]!!, Charsets.UTF_8)
        assertTrue(
            "Untouched slide 1 should keep injected node intact",
            rebuiltSlide1.contains("mc:AlternateContent")
        )
    }

    @Test
    fun undoRedoThemeResizeAndSlideOperations_workCleanly() {
        val undoCtrl = PptxUndoController()
        var doc = PptxOoxmlWriter.createBlankPresentation(SlideLayoutType.TITLE_SLIDE)

        undoCtrl.recordBeforeMutation(doc)
        doc = PptxElementMutator.addSlide(doc, 0, SlideLayoutType.BLANK).first
        assertEquals(2, doc.slides.size)
        assertTrue(undoCtrl.canUndo)

        doc = undoCtrl.undo(doc)!!
        assertEquals(1, doc.slides.size)
        assertTrue(undoCtrl.canRedo)

        doc = undoCtrl.redo(doc)!!
        assertEquals(2, doc.slides.size)

        // Duplicate, reorder, and delete slides
        val (duped, dupIdx) = PptxElementMutator.duplicateSlides(doc, setOf(0))
        assertEquals(3, duped.slides.size)
        assertEquals(1, dupIdx)

        val moved = PptxElementMutator.moveSlide(duped, fromIdx = 0, toIdx = 2)
        assertEquals(listOf(1, 2, 3), moved.slides.map { it.index })

        val (afterDel, nextSel) = PptxElementMutator.deleteSlides(moved, setOf(2))
        assertEquals(2, afterDel.slides.size)
        assertEquals(1, nextSel)

        // Theme switch & 4:3 resize
        val themed = PptxPresentationTemplates.applyThemeToDocument(afterDel, PresentationThemes.ALL[2])
        val resized = PptxPresentationTemplates.updateSlideSize(themed, 720f, 540f)
        assertEquals(720f, resized.slides.first().slideWidthPt, 0.1f)
        assertEquals(PresentationThemes.ALL[2].id, resized.theme.id)
    }
}
