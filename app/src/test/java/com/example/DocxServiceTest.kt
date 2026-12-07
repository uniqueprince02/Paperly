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

    @Test
    fun renderDocxToHtmlDocument_resolvesTableGridStyleAndSplitsTableOnLastRenderedPageBreak() = runBlocking {
        val docxFile = tempFolder.newFile("question_bank.docx")
        val mediaOutDir = tempFolder.newFolder("media_qbank")

        val stylesXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:style w:type="table" w:styleId="TableGrid">
                <w:name w:val="Table Grid"/>
                <w:tblPr>
                  <w:tblBorders>
                    <w:top w:val="single" w:sz="4" w:space="0" w:color="auto"/>
                    <w:left w:val="single" w:sz="4" w:space="0" w:color="auto"/>
                    <w:bottom w:val="single" w:sz="4" w:space="0" w:color="auto"/>
                    <w:right w:val="single" w:sz="4" w:space="0" w:color="auto"/>
                    <w:insideH w:val="single" w:sz="4" w:space="0" w:color="auto"/>
                    <w:insideV w:val="single" w:sz="4" w:space="0" w:color="auto"/>
                  </w:tblBorders>
                </w:tblPr>
              </w:style>
            </w:styles>
        """.trimIndent()

        val footerXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:p>
                <w:pPr><w:jc w:val="center"/></w:pPr>
                <w:r><w:instrText xml:space="preserve"> PAGE </w:instrText></w:r>
              </w:p>
            </w:ftr>
        """.trimIndent()

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                        xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                        xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                        xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                        xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"
                        xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math">
              <w:body>
                <w:p>
                  <w:pPr><w:jc w:val="center"/></w:pPr>
                  <w:r>
                    <w:drawing>
                      <wp:anchor behindDoc="0">
                        <wp:positionH relativeFrom="margin"><wp:align>left</wp:align></wp:positionH>
                        <wp:extent cx="600000" cy="600000"/>
                        <a:graphic><a:graphicData><pic:pic><pic:blipFill><a:blip r:embed="rIdLogoL"/></pic:blipFill></pic:pic></a:graphicData></a:graphic>
                      </wp:anchor>
                    </w:drawing>
                  </w:r>
                  <w:r>
                    <w:drawing>
                      <wp:anchor behindDoc="0">
                        <wp:positionH relativeFrom="margin"><wp:align>right</wp:align></wp:positionH>
                        <wp:extent cx="600000" cy="600000"/>
                        <a:graphic><a:graphicData><pic:pic><pic:blipFill><a:blip r:embed="rIdLogoR"/></pic:blipFill></pic:pic></a:graphicData></a:graphic>
                      </wp:anchor>
                    </w:drawing>
                  </w:r>
                  <w:r><w:rPr><w:b/></w:rPr><w:t>Global Academy of Technology</w:t></w:r>
                </w:p>
                <w:tbl>
                  <w:tblPr>
                    <w:tblStyle w:val="TableGrid"/>
                    <w:tblW w:w="0" w:type="auto"/>
                  </w:tblPr>
                  <w:tblGrid>
                    <w:gridCol w:w="900"/>
                    <w:gridCol w:w="6200"/>
                    <w:gridCol w:w="1000"/>
                  </w:tblGrid>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Q. No.</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Questions</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Marks</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>1</w:t></w:r></w:p></w:tc>
                    <w:tc>
                      <w:p>
                        <w:r><w:t xml:space="preserve">Find the Laplace transform of </w:t></w:r>
                        <m:oMath>
                          <m:f>
                            <m:num><m:r><m:t>1-cos3t</m:t></m:r></m:num>
                            <m:den><m:r><m:t>t</m:t></m:r></m:den>
                          </m:f>
                        </m:oMath>
                      </w:p>
                    </w:tc>
                    <w:tc><w:p><w:r><w:t>6</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:lastRenderedPageBreak/><w:t>2</w:t></w:r></w:p></w:tc>
                    <w:tc>
                      <w:p>
                        <w:r><w:t xml:space="preserve">Express </w:t></w:r>
                        <m:oMath>
                          <m:rad><m:e><m:r><m:t>s</m:t></m:r></m:e></m:rad>
                        </m:oMath>
                      </w:p>
                    </w:tc>
                    <w:tc><w:p><w:r><w:t>7</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
                <w:sectPr>
                  <w:footerReference w:type="default" r:id="rIdFtr1"/>
                  <w:pgSz w:w="11906" w:h="16838"/>
                  <w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080"/>
                </w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent()

        val relsXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rIdLogoL" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/logo_l.png"/>
              <Relationship Id="rIdLogoR" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/logo_r.png"/>
              <Relationship Id="rIdFtr1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>
            </Relationships>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(docxFile)).use { zos ->
            fun put(name: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
            put("word/document.xml", documentXml.toByteArray(Charsets.UTF_8))
            put("word/styles.xml", stylesXml.toByteArray(Charsets.UTF_8))
            put("word/footer1.xml", footerXml.toByteArray(Charsets.UTF_8))
            put("word/_rels/document.xml.rels", relsXml.toByteArray(Charsets.UTF_8))
            put("word/media/logo_l.png", byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
            put("word/media/logo_r.png", byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
        }

        val service = DocxService()
        val rendered = service.renderDocxToHtmlDocument(docxFile, mediaOutDir, fitLandscape = false)

        // Page 1 holds row 0 & 1; Page 2 holds row 2 after <w:lastRenderedPageBreak/> inside <w:tr>
        assertEquals(2, rendered.pageCount)
        assertTrue(rendered.html.contains("data-page-index=\"0\""))
        assertTrue(rendered.html.contains("data-page-index=\"1\""))
        // TableGrid borders resolved and word-break:normal applied
        assertTrue(rendered.html.contains("border-top:1.0px solid #333333"))
        assertTrue(rendered.html.contains("border-left:1.0px solid #333333"))
        assertTrue(rendered.html.contains("word-break:normal"))
        // OMML math equations rendered cleanly
        assertTrue(rendered.html.contains("omml-frac"))
        assertTrue(rendered.html.contains("1-cos3t"))
        assertTrue(rendered.html.contains("omml-rad"))
        // Floating header logos positioned left and right
        assertTrue(rendered.html.contains("float:left"))
        assertTrue(rendered.html.contains("float:right"))
        // Footer rendered with page numbers 1 and 2
        assertTrue(rendered.html.contains("docx-footer"))

        // readDocx also captures OMML math text inside table cells
        val blocks = service.readDocx(docxFile, mediaOutDir)
        val tableBlock = blocks.first { it.type == RichBlockType.TABLE }
        assertTrue(tableBlock.tableRows.flatten().any { it.contains("1-cos3t") && it.contains("t") })
    }

    @Test
    fun renderDocxToHtmlDocument_splitsLongUnmarkedDocumentAcrossMultiplePages() = runBlocking {
        val docxFile = tempFolder.newFile("unmarked_long.docx")
        val mediaOutDir = tempFolder.newFolder("media_long")
        val paras = (1..95).joinToString("") { idx ->
            "<w:p><w:r><w:t>Question $idx: Evaluate the line integral along the given closed curve cleanly with full working steps and final proof.</w:t></w:r></w:p>"
        }
        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                $paras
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
        assertTrue("Expected multi-page split for long document, got ${rendered.pageCount}", rendered.pageCount >= 3)
    }

    @Test
    fun renderDocxToHtmlDocument_evaluatesComplexPageFieldOverStaleCacheAndDecodesSymbols() = runBlocking {
        val docxFile = tempFolder.newFile("stale_footer_field.docx")
        val mediaOutDir = tempFolder.newFolder("media_footer_field")

        val footerXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:p>
                <w:pPr><w:jc w:val="center"/></w:pPr>
                <w:r><w:t xml:space="preserve">Page </w:t></w:r>
                <w:r><w:fldChar w:fldCharType="begin"/></w:r>
                <w:r><w:instrText xml:space="preserve"> PAGE \* MERGEFORMAT </w:instrText></w:r>
                <w:r><w:fldChar w:fldCharType="separate"/></w:r>
                <w:r><w:t>12</w:t></w:r>
                <w:r><w:fldChar w:fldCharType="end"/></w:r>
                <w:r><w:t xml:space="preserve"> of </w:t></w:r>
                <w:r><w:fldChar w:fldCharType="begin"/></w:r>
                <w:r><w:instrText xml:space="preserve"> NUMPAGES </w:instrText></w:r>
                <w:r><w:fldChar w:fldCharType="separate"/></w:r>
                <w:r><w:t>99</w:t></w:r>
                <w:r><w:fldChar w:fldCharType="end"/></w:r>
              </w:p>
            </w:ftr>
        """.trimIndent()

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                        xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <w:body>
                <w:p><w:r><w:t>First page body</w:t></w:r></w:p>
                <w:p><w:r><w:br w:type="page"/></w:r></w:p>
                <w:p><w:r><w:t>Second page body</w:t></w:r><w:r><w:sym w:font="Symbol" w:char="F0A3"/></w:r></w:p>
                <w:sectPr>
                  <w:footerReference w:type="default" r:id="rIdFtr1"/>
                  <w:pgSz w:w="11906" w:h="16838"/>
                  <w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080"/>
                </w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent()

        val relsXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rIdFtr1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>
            </Relationships>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(docxFile)).use { zos ->
            fun put(name: String, s: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(s.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put("word/document.xml", documentXml)
            put("word/footer1.xml", footerXml)
            put("word/_rels/document.xml.rels", relsXml)
        }

        val rendered = DocxService().renderDocxToHtmlDocument(docxFile, mediaOutDir, fitLandscape = false)
        assertEquals(2, rendered.pageCount)
        assertTrue(rendered.html.contains("Page 1 of 2") || (rendered.html.contains(">1<") || rendered.html.contains("Page ") && rendered.html.contains(" of 2")))
        assertTrue(!rendered.html.contains(">12<") && !rendered.html.contains("Page 12"))
        assertTrue(!rendered.html.contains("99"))
        assertTrue(rendered.html.contains("≤"))

        // Verify MetafileRenderer Symbol & MT Extra character decoding directly
        assertEquals("≤", com.example.service.MetafileRenderer.decodeSymbolString("\u00A3", "Symbol", 2))
        assertEquals("√", com.example.service.MetafileRenderer.decodeSymbolString("\u00D6", "Symbol", 2))
        assertEquals("⎧", com.example.service.MetafileRenderer.decodeSymbolString("\u00EC", "Symbol", 2))
    }

    @Test
    fun renderDocxToHtmlDocument_handlesNarrowAcademicTableOmmlPiecewiseAndNoEmbeddedImageText() = runBlocking {
        val docxFile = tempFolder.newFile("bmate_like.docx")
        val mediaOutDir = tempFolder.newFolder("media_bmate")

        val themeXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="Office Theme">
              <a:themeElements>
                <a:clrScheme name="Office">
                  <a:dk1><a:srgbClr val="000000"/></a:dk1>
                  <a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
                  <a:accent1><a:srgbClr val="1B4F72"/></a:accent1>
                </a:clrScheme>
                <a:fontScheme name="Office">
                  <a:majorFont><a:latin typeface="Times New Roman"/></a:majorFont>
                  <a:minorFont><a:latin typeface="Times New Roman"/></a:minorFont>
                </a:fontScheme>
              </a:themeElements>
            </a:theme>
        """.trimIndent()

        val stylesXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:style w:type="table" w:styleId="GridTable4">
                <w:tblPr>
                  <w:tblBorders>
                    <w:top w:val="single" w:sz="4" w:color="auto"/>
                    <w:left w:val="single" w:sz="4" w:color="auto"/>
                    <w:bottom w:val="single" w:sz="4" w:color="auto"/>
                    <w:right w:val="single" w:sz="4" w:color="auto"/>
                    <w:insideH w:val="single" w:sz="4" w:color="auto"/>
                    <w:insideV w:val="single" w:sz="4" w:color="auto"/>
                  </w:tblBorders>
                </w:tblPr>
                <w:tblStylePr w:type="firstRow">
                  <w:tcPr><w:shd w:val="clear" w:fill="EBF5FB"/></w:tcPr>
                  <w:rPr><w:b/></w:rPr>
                </w:tblStylePr>
              </w:style>
            </w:styles>
        """.trimIndent()

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                        xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                        xmlns:v="urn:schemas-microsoft-com:vml"
                        xmlns:o="urn:schemas-microsoft-com:office:office"
                        xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math">
              <w:body>
                <w:p>
                  <w:pPr><w:jc w:val="center"/></w:pPr>
                  <w:r>
                    <w:rPr><w:color w:val="FFFFFF" w:themeColor="accent1"/></w:rPr>
                    <w:t>Module 1: Laplace Transforms</w:t>
                  </w:r>
                </w:p>
                <w:tbl>
                  <w:tblPr>
                    <w:tblStyle w:val="GridTable4"/>
                    <w:tblLook w:val="04A0" w:firstRow="1"/>
                  </w:tblPr>
                  <w:tblGrid>
                    <w:gridCol w:w="700"/>
                    <w:gridCol w:w="6200"/>
                    <w:gridCol w:w="900"/>
                    <w:gridCol w:w="900"/>
                    <w:gridCol w:w="1000"/>
                  </w:tblGrid>
                  <w:tr>
                    <w:tc><w:tcPr><w:tcW w:w="700"/></w:tcPr><w:p><w:r><w:t>Q. No.</w:t></w:r></w:p></w:tc>
                    <w:tc><w:tcPr><w:tcW w:w="6200"/></w:tcPr><w:p><w:r><w:t>Questions</w:t></w:r></w:p></w:tc>
                    <w:tc><w:tcPr><w:tcW w:w="900"/></w:tcPr><w:p><w:r><w:t>Marks</w:t></w:r></w:p></w:tc>
                    <w:tc><w:tcPr><w:tcW w:w="900"/></w:tcPr><w:p><w:r><w:t>CO</w:t></w:r></w:p></w:tc>
                    <w:tc><w:tcPr><w:tcW w:w="1000"/></w:tcPr><w:p><w:r><w:t>RBT Level</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>1</w:t></w:r></w:p></w:tc>
                    <w:tc>
                      <w:p>
                        <w:r><w:t xml:space="preserve">Express </w:t></w:r>
                        <m:oMath>
                          <m:r><m:t>f(t)=</m:t></m:r>
                          <m:d>
                            <m:dPr><m:begChr m:val="{"/><m:endChr m:val=""/></m:dPr>
                            <m:e><m:eqArr>
                              <m:e><m:f><m:num><m:r><m:t>1</m:t></m:r></m:num><m:den><m:r><m:t>s</m:t></m:r></m:den></m:f></m:e>
                              <m:e><m:r><m:rPr><m:scr m:val="double-struck"/></m:rPr><m:t>R</m:t></m:r></m:e>
                            </m:eqArr></m:e>
                          </m:d>
                        </m:oMath>
                        <w:r>
                          <w:object>
                            <v:shape style="width:42pt;height:18pt"><v:imagedata r:id="rIdWmf1"/></v:shape>
                            <o:OLEObject ProgID="Equation.3" r:id="rIdOle1"/>
                          </w:object>
                        </w:r>
                      </w:p>
                    </w:tc>
                    <w:tc><w:p><w:r><w:t>6</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>CO 1</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>L2</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
                <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="720" w:right="720" w:bottom="720" w:left="720"/></w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent()

        val relsXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rIdWmf1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image1.wmf"/>
              <Relationship Id="rIdOle1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/oleObject" Target="embeddings/oleObject1.bin"/>
            </Relationships>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(docxFile)).use { zos ->
            fun put(name: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
            put("word/document.xml", documentXml.toByteArray(Charsets.UTF_8))
            put("word/styles.xml", stylesXml.toByteArray(Charsets.UTF_8))
            put("word/theme/theme1.xml", themeXml.toByteArray(Charsets.UTF_8))
            put("word/_rels/document.xml.rels", relsXml.toByteArray(Charsets.UTF_8))
            put("word/media/image1.wmf", byteArrayOf(0xD7.toByte(), 0xCD.toByte(), 0xC6.toByte(), 0x9A.toByte()))
            put("word/embeddings/oleObject1.bin", ByteArray(16))
        }

        val rendered = DocxService().renderDocxToHtmlDocument(docxFile, mediaOutDir, fitLandscape = false)
        assertTrue(!rendered.html.contains("Embedded image"))
        assertTrue(rendered.html.contains("omml-delim-chr"))
        assertTrue(rendered.html.contains("omml-eqarr"))
        assertTrue(rendered.html.contains("omml-frac"))
        assertTrue(rendered.html.contains("ℝ"))
        assertTrue(rendered.html.contains("#EBF5FB"))
        assertTrue(rendered.html.contains("overflow-wrap:normal"))
        assertTrue(rendered.html.contains("https://paperly.assets/fonts/tinos.ttf"))
        assertTrue(rendered.html.contains("https://paperly.assets/fonts/noto_sans_math.ttf"))

        // Verify .odttf XOR de-obfuscation restores TrueType SFNT magic (00 01 00 00)
        val guid = "{11223344-5566-7788-99AA-BBCCDDEEFF00}"
        val keyBytes = byteArrayOf(
            0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88.toByte(),
            0x99.toByte(), 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(),
            0xDD.toByte(), 0xEE.toByte(), 0xFF.toByte(), 0x00
        )
        val plainTtf = ByteArray(64) { 0x42 }
        plainTtf[0] = 0x00; plainTtf[1] = 0x01; plainTtf[2] = 0x00; plainTtf[3] = 0x00
        val obfuscated = plainTtf.copyOf()
        for (i in 0 until 32) {
            obfuscated[i] = (obfuscated[i].toInt() xor keyBytes[15 - (i % 16)].toInt()).toByte()
        }
        val restored = com.example.service.docx.DocxThemeAndStyleResolver.deobfuscateOdttf(obfuscated, guid)
        assertEquals(0x00.toByte(), restored[0])
        assertEquals(0x01.toByte(), restored[1])
        assertEquals(0x00.toByte(), restored[2])
        assertEquals(0x00.toByte(), restored[3])
    }
}
