package com.example.service

import com.example.model.PptxSlide
import com.example.model.SlideFill
import com.example.model.SlideTextAlign
import com.example.model.SlideVisualElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PptxAndPptParserTest {

    @Test
    fun ooxmlParser_preservesSlideOrderDimensionsThemeColorsAndMasterShapes() {
        val presentationXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <p:sldIdLst>
                <p:sldId id="256" r:id="rId2"/>
                <p:sldId id="257" r:id="rId1"/>
              </p:sldIdLst>
              <p:sldSz cx="9144000" cy="6858000"/>
            </p:presentation>
        """.trimIndent().toByteArray()

        val presRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide2.xml"/>
              <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide1.xml"/>
              <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>
            </Relationships>
        """.trimIndent().toByteArray()

        val themeXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <a:themeElements>
                <a:clrScheme name="Paperly">
                  <a:dk1><a:srgbClr val="111111"/></a:dk1>
                  <a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
                  <a:dk2><a:srgbClr val="223344"/></a:dk2>
                  <a:lt2><a:srgbClr val="EEEEEE"/></a:lt2>
                  <a:accent1><a:srgbClr val="CC0000"/></a:accent1>
                </a:clrScheme>
              </a:themeElements>
            </a:theme>
        """.trimIndent().toByteArray()

        val masterXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sldMaster xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                         xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld>
                <p:bg><p:bgPr><a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill></p:bgPr></p:bg>
                <p:spTree>
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="2" name="Wave"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
                    <p:spPr>
                      <a:xfrm><a:off x="0" y="6000000"/><a:ext cx="4000000" cy="858000"/></a:xfrm>
                      <a:prstGeom prst="rect"/>
                      <a:solidFill><a:srgbClr val="0088AA"/></a:solidFill>
                    </p:spPr>
                  </p:sp>
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="3" name="Prompt"/><p:cNvSpPr/><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                    <p:spPr><a:xfrm><a:off x="500000" y="300000"/><a:ext cx="8000000" cy="900000"/></a:xfrm></p:spPr>
                    <p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:t>Click to edit Master title</a:t></a:r></a:p></p:txBody>
                  </p:sp>
                </p:spTree>
              </p:cSld>
            </p:sldMaster>
        """.trimIndent().toByteArray()

        val layoutXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sldLayout xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                         xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld><p:spTree/></p:cSld>
            </p:sldLayout>
        """.trimIndent().toByteArray()

        val slide1Rels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
            </Relationships>
        """.trimIndent().toByteArray()

        val layoutRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
            </Relationships>
        """.trimIndent().toByteArray()

        val slide1Xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld>
                <p:spTree>
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="4" name="Title"/><p:cNvSpPr/><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                    <p:spPr/>
                    <p:txBody>
                      <a:bodyPr/>
                      <a:p>
                        <a:pPr algn="ctr"/>
                        <a:r><a:rPr b="1" sz="4000"><a:solidFill><a:schemeClr val="accent1"/></a:solidFill></a:rPr><a:t>www.studymafia.org</a:t></a:r>
                      </a:p>
                    </p:txBody>
                  </p:sp>
                </p:spTree>
              </p:cSld>
            </p:sld>
        """.trimIndent().toByteArray()

        val slide2Xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld>
                <p:spTree>
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="5" name="ContentBox"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
                    <p:spPr><a:xfrm><a:off x="500000" y="500000"/><a:ext cx="6000000" cy="4000000"/></a:xfrm></p:spPr>
                    <p:txBody>
                      <a:bodyPr/>
                      <a:p><a:r><a:t>Content</a:t></a:r></a:p>
                      <a:p><a:pPr><a:buChar char="•"/></a:pPr><a:r><a:t>Introduction</a:t></a:r></a:p>
                    </p:txBody>
                  </p:sp>
                </p:spTree>
              </p:cSld>
            </p:sld>
        """.trimIndent().toByteArray()

        val entries = mapOf(
            "ppt/presentation.xml" to presentationXml,
            "ppt/_rels/presentation.xml.rels" to presRels,
            "ppt/theme/theme1.xml" to themeXml,
            "ppt/slideMasters/slideMaster1.xml" to masterXml,
            "ppt/slideLayouts/slideLayout1.xml" to layoutXml,
            "ppt/slideLayouts/_rels/slideLayout1.xml.rels" to layoutRels,
            "ppt/slides/slide1.xml" to slide1Xml,
            "ppt/slides/_rels/slide1.xml.rels" to slide1Rels,
            "ppt/slides/slide2.xml" to slide2Xml,
            "ppt/slides/_rels/slide2.xml.rels" to slide1Rels
        )

        val slides = OoxmlPptxParser.parse(entries)
        assertEquals(2, slides.size)

        val s1 = slides[0]
        assertEquals(720f, s1.slideWidthPt, 0.5f)
        assertEquals(540f, s1.slideHeightPt, 0.5f)
        assertEquals("www.studymafia.org", s1.title)
        assertEquals(SlideFill.Solid(0xFFFFFFFF.toInt()), s1.background)
        // Must keep decorative master shape (Wave) in masterElements (excluding master prompt placeholder) + slide 1 title in elements
        assertEquals(1, s1.masterElements.size)
        assertEquals(1, s1.elements.size)
        val titleShape = s1.elements[0] as SlideVisualElement.ShapeElement
        val textBody = titleShape.textBody!!
        val titleRun = textBody.paragraphs.first().runs.first()
        assertEquals(40f, titleRun.fontSizePt, 0.1f)
        assertTrue(titleRun.bold)
        assertEquals(0xFFCC0000.toInt(), titleRun.colorArgb)
        assertEquals(SlideTextAlign.CENTER, textBody.paragraphs.first().align)

        val s2 = slides[1]
        assertEquals("Content", s2.title)
        assertEquals(listOf("Introduction"), s2.bodyLines)
    }

    @Test
    fun legacyPptParser_resolvesUserEditPersistPtrAndPositionedShapes() {
        // Build a valid minimal MS-PPT binary stream with:
        // Document (persistId=1), Slide1 (persistId=2), PersistPtrInc, UserEditAtom, CurrentUserAtom
        val pptOut = ByteArrayOutputStream()

        fun rec(ver: Int, inst: Int, type: Int, payload: ByteArray): ByteArray {
            val out = ByteArray(8 + payload.size)
            val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            bb.putShort((((inst and 0x0FFF) shl 4) or (ver and 0x0F)).toShort())
            bb.putShort(type.toShort())
            bb.putInt(payload.size)
            System.arraycopy(payload, 0, out, 8, payload.size)
            return out
        }

        fun intBytes(vararg ints: Int): ByteArray {
            val bb = ByteBuffer.allocate(ints.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            ints.forEach { bb.putInt(it) }
            return bb.array()
        }

        // RT_DOCUMENT (persistId 1) at offset 0
        val docAtom = rec(0, 0, 0x03E9, intBytes(5760, 4320, 0, 0))
        val slidePersistAtom1 = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(2) // persistIdRef = 2 -> Slide 1
            putInt(0)
            putInt(1) // cTexts
            putInt(256) // slideId
            putInt(0)
        }.array()
        val slidePersistAtom2 = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(3) // persistIdRef = 3 -> Slide 2 (text stored only inside RT_SLIDE!)
            putInt(0)
            putInt(0)
            putInt(257)
            putInt(0)
        }.array()
        val slwtPayload = rec(0, 0, 0x03F3, slidePersistAtom1) +
            rec(0, 0, 0x0FA0, "Cover Slide".toByteArray(Charsets.UTF_16LE)) +
            rec(0, 0, 0x03F3, slidePersistAtom2)
        val slwt = rec(0x0F, 0, 0x0FF0, slwtPayload)
        val docRec = rec(0x0F, 0, 0x03E8, docAtom + slwt)
        val docOffset = 0
        pptOut.write(docRec)

        // RT_SLIDE 1 (persistId 2)
        val slide1Offset = pptOut.size()
        val slide1Atom = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0); putInt(0); putInt(0); putInt(0); putInt(0); putShort(7)
        }.array()
        val slide1Rec = rec(0x0F, 0, 0x03EE, rec(0, 0, 0x03EF, slide1Atom))
        pptOut.write(slide1Rec)

        // RT_SLIDE 2 (persistId 3) with OfficeArt ClientTextbox inside PPDrawing
        val slide2Offset = pptOut.size()
        val anchorPayload = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(400)   // top
            putShort(300)   // left
            putShort(5400)  // right
            putShort(3800)  // bottom
        }.array()
        val tbPayload = rec(0, 0, 0x0F9F, intBytes(0)) +
            rec(0, 0, 0x0FA0, "Content\rIntroduction".toByteArray(Charsets.UTF_16LE))
        val spPayload = rec(0, 202, 0xF00A, intBytes(1025, 0)) +
            rec(0, 0, 0xF010, anchorPayload) +
            rec(0x0F, 0, 0x0F0D, tbPayload)
        val spContainer = rec(0x0F, 0, 0xF004, spPayload)
        val spgrContainer = rec(0x0F, 0, 0xF003, spContainer)
        val dgContainer = rec(0x0F, 0, 0xF002, spgrContainer)
        val ppDrawing = rec(0x0F, 0, 0x040C, dgContainer)
        val slide2Rec = rec(0x0F, 0, 0x03EE, rec(0, 0, 0x03EF, slide1Atom) + ppDrawing)
        pptOut.write(slide2Rec)

        // PersistPtrIncrementalBlock (1..3)
        val persistDirOffset = pptOut.size()
        val persistEntryHeader = (3 shl 20) or 1
        val persistRec = rec(0, 0, 0x1772, intBytes(persistEntryHeader, docOffset, slide1Offset, slide2Offset))
        pptOut.write(persistRec)

        // UserEditAtom pointing to persistDirOffset and docPersistIdRef = 1
        val userEditOffset = pptOut.size()
        val userEditPayload = intBytes(257, 0, 0, persistDirOffset, 1, 0)
        pptOut.write(rec(0, 0, 0x0FF5, userEditPayload))

        val currentUserPayload = intBytes(20, 0x5F8D8D8D, userEditOffset)
        val currentUserStream = rec(0, 0, 0x0FF6, currentUserPayload)

        val slides = LegacyPptParser.parsePowerPointDocumentStream(
            stream = pptOut.toByteArray(),
            currentUserStream = currentUserStream
        )
        assertEquals(2, slides.size)
        assertEquals("Cover Slide", slides[0].title)
        assertEquals("Content", slides[1].title)
        assertEquals(listOf("Introduction"), slides[1].bodyLines)
        assertEquals(720f, slides[1].slideWidthPt, 0.5f)
        assertEquals(540f, slides[1].slideHeightPt, 0.5f)
        assertTrue(slides[1].elements.any { it is SlideVisualElement.ShapeElement })
    }

    @Test
    fun pptxService_exportTextFormatsMarkdownAndPlainText() {
        val service = PptxService()
        val slides = listOf(
            PptxSlide(1, "Global Warming", listOf("Line A", "Line B"), notes = "Speaker note 1")
        )
        val md = service.exportText(slides, asMarkdown = true)
        assertTrue(md.contains("## Slide 1: Global Warming"))
        assertTrue(md.contains("- Line A"))
        assertTrue(md.contains("> Notes: Speaker note 1"))
    }
}
