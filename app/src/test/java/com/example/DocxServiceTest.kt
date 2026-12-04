package com.example

import com.example.model.BlockAlignment
import com.example.model.RichBlock
import com.example.model.RichBlockType
import com.example.service.DocxService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocxServiceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun renderDocxToHtmlDocument_preservesTwoColumnResumeTableAndCircularMedia() = runBlocking {
        val docxFile = tempFolder.newFile("resume_sample.docx")
        val mediaOutDir = tempFolder.newFolder("media_out")

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                        xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                        xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                        xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                        xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
              <w:body>
                <w:tbl>
                  <w:tblGrid>
                    <w:gridCol w:w="3600"/>
                    <w:gridCol w:w="6400"/>
                  </w:tblGrid>
                  <w:tr>
                    <w:tc>
                      <w:tcPr>
                        <w:shd w:val="clear" w:fill="1D2B4F"/>
                      </w:tcPr>
                      <w:p>
                        <w:r>
                          <w:drawing>
                            <wp:inline>
                              <wp:extent cx="914400" cy="914400"/>
                              <a:graphic>
                                <a:graphicData>
                                  <pic:pic>
                                    <pic:blipFill>
                                      <a:blip r:embed="rIdImg1"/>
                                    </pic:blipFill>
                                    <pic:spPr>
                                      <a:prstGeom prst="ellipse"/>
                                    </pic:spPr>
                                  </pic:pic>
                                </a:graphicData>
                              </a:graphic>
                            </wp:inline>
                          </w:drawing>
                        </w:r>
                      </w:p>
                      <w:p>
                        <w:pPr><w:pBdr><w:bottom w:val="single" w:sz="6" w:color="FFFFFF"/></w:pBdr></w:pPr>
                        <w:r><w:rPr><w:b/><w:color w:val="FFFFFF"/></w:rPr><w:t>SKILLS</w:t></w:r>
                      </w:p>
                    </w:tc>
                    <w:tc>
                      <w:p>
                        <w:r><w:rPr><w:b/><w:sz w:val="36"/><w:color w:val="1D2B4F"/></w:rPr><w:t>SUDEEP NAIK</w:t></w:r>
                      </w:p>
                      <w:p>
                        <w:r><w:rPr><w:shd w:fill="E8F0FE"/></w:rPr><w:t>Finance Analyst</w:t></w:r>
                      </w:p>
                    </w:tc>
                  </w:tr>
                </w:tbl>
                <w:sectPr>
                  <w:pgSz w:w="11906" w:h="16838"/>
                </w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent()

        val relsXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rIdImg1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/avatar.png"/>
            </Relationships>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(docxFile)).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(documentXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("word/_rels/document.xml.rels"))
            zos.write(relsXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("word/media/avatar.png"))
            zos.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
            zos.closeEntry()
        }

        val service = DocxService()
        val rendered = service.renderDocxToHtmlDocument(docxFile, mediaOutDir, fitLandscape = false)

        assertEquals(595.3f, rendered.pageWidthPt, 0.5f)
        assertTrue(rendered.html.contains("SUDEEP NAIK"))
        assertTrue(rendered.html.contains("background-color:#1D2B4F"))
        assertTrue(rendered.html.contains("border-bottom:"))
        assertTrue(rendered.html.contains("width:36.00%"))
        assertTrue(rendered.html.contains("width:64.00%"))
        assertTrue(rendered.html.contains("border-radius:50%"))
        assertTrue(rendered.html.contains("media/avatar.png"))
        assertTrue(File(mediaOutDir, "media/avatar.png").exists())
    }

    @Test
    fun renderBlocksToHtmlDocument_rendersEditedBlocksAndEscapesHtml() {
        val service = DocxService()
        val blocks = listOf(
            RichBlock(type = RichBlockType.HEADING_1, text = "Profile Summary", alignment = BlockAlignment.START),
            RichBlock(type = RichBlockType.BULLET_ITEM, text = "Financial Modeling & <Audit>"),
            RichBlock(type = RichBlockType.TABLE, tableRows = listOf(listOf("Year", "Role"), listOf("2025", "Analyst")))
        )

        val rendered = service.renderBlocksToHtmlDocument(blocks, fitLandscape = true)
        assertTrue(rendered.html.contains("Profile Summary"))
        assertTrue(rendered.html.contains("&lt;Audit&gt;"))
        assertTrue(rendered.html.contains("<table"))
        assertTrue(rendered.html.contains("max-width:100%"))
    }

    @Test
    fun renderDocxToHtmlDocument_usesDesktopPageWidthAndCornerMarksInPortraitMode() = runBlocking {
        val docxFile = tempFolder.newFile("single_page_program_list.docx")
        val mediaOutDir = tempFolder.newFolder("media_single")
        val service = DocxService()

        val blocks = listOf(
            RichBlock(type = RichBlockType.HEADING_1, text = "Department of Electrical and Electronics Engineering", alignment = BlockAlignment.CENTER),
            RichBlock(type = RichBlockType.PARAGRAPH, text = "1. Write a python program for verification of Ohm's law")
        )
        service.writeDocx(blocks, docxFile)

        val rendered = service.renderDocxToHtmlDocument(docxFile, mediaOutDir, fitLandscape = false)
        assertEquals(1, rendered.pageCount)
        assertTrue(rendered.html.contains("width:794px"))
        assertTrue(rendered.html.contains("content=\"width=818"))
        assertTrue(rendered.html.contains("crop-tl"))
        assertTrue(rendered.html.contains("crop-br"))
    }

    @Test
    fun renderDocxToHtmlDocument_splitsExplicitPageBreaksIntoSeparatePages() = runBlocking {
        val docxFile = tempFolder.newFile("two_pages.docx")
        val mediaOutDir = tempFolder.newFolder("media_two")

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>Page One Content</w:t></w:r></w:p>
                <w:p><w:r><w:br w:type="page"/></w:r></w:p>
                <w:p><w:r><w:t>Page Two Content</w:t></w:r></w:p>
                <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080"/></w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(docxFile)).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(documentXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val rendered = DocxService().renderDocxToHtmlDocument(docxFile, mediaOutDir, fitLandscape = false)
        assertEquals(2, rendered.pageCount)
        assertTrue(rendered.html.contains("Page One Content"))
        assertTrue(rendered.html.contains("Page Two Content"))
    }

    @Test
    fun writeAndReadDocx_preservesFontsColorsHighlightsAndEmbeddedImages() = runBlocking {
        val pngFile = tempFolder.newFile("sig_sample.png").apply {
            // Minimal valid 1x1 PNG header + data
            writeBytes(
                byteArrayOf(
                    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                    0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
                    0x00, 0x00, 0x01, 0x90.toByte(), 0x00, 0x00, 0x00, 0x64,
                    0x08, 0x06, 0x00, 0x00, 0x00
                )
            )
        }
        val outDocx = tempFolder.newFile("styled_with_sig.docx")
        val mediaExtractDir = tempFolder.newFolder("extracted_media")
        val service = DocxService()

        val inputBlocks = listOf(
            RichBlock(
                type = RichBlockType.PARAGRAPH,
                text = "Styled Serif Line",
                fontFamilyName = "Serif",
                fontSizeSp = 18,
                textColorHex = "#1D4ED8",
                highlightColorHex = "#FFF59D",
                isBold = true
            ),
            RichBlock(
                type = RichBlockType.IMAGE,
                imagePath = pngFile.absolutePath,
                imageWidthPercent = 45,
                alignment = BlockAlignment.END,
                isSignature = true
            )
        )

        service.writeDocx(inputBlocks, outDocx)
        val parsed = service.readDocx(outDocx, mediaExtractDir)

        assertEquals(2, parsed.size)
        val textBlock = parsed[0]
        assertEquals("Styled Serif Line", textBlock.text)
        assertEquals("Serif", textBlock.fontFamilyName)
        assertEquals("#1D4ED8", textBlock.textColorHex)
        assertEquals("#FFF59D", textBlock.highlightColorHex)
        assertEquals(18, textBlock.fontSizeSp)

        val sigBlock = parsed[1]
        assertEquals(RichBlockType.IMAGE, sigBlock.type)
        assertTrue(sigBlock.isSignature)
        assertEquals(BlockAlignment.END, sigBlock.alignment)
        assertTrue(sigBlock.imageWidthPercent in 40..50)
        assertTrue(File(sigBlock.imagePath!!).exists())

        val htmlOut = service.renderBlocksToHtmlDocument(parsed, fitLandscape = false)
        assertTrue(htmlOut.html.contains("Georgia"))
        assertTrue(htmlOut.html.contains("#1D4ED8"))
        assertTrue(htmlOut.html.contains("#FFF59D"))
        assertTrue(htmlOut.html.contains("<img"))
        assertTrue(!htmlOut.html.contains("initial-scale=1.0"))
        assertTrue(htmlOut.viewportCssWidthPx > 700)
    }
}
