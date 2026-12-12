package com.example

import com.example.model.RichBlockType
import com.example.service.DocxService
import com.example.service.docx.DocxEqFieldParser
import com.example.service.docx.DocxOmmlRenderer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocxMathEquationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseEqField_convertsFractionRadicalIntegralSubSupAndMatrices() {
        val fracHtml = DocxEqFieldParser.parseEqFieldToHtml("""EQ \f(x+1,2)""")
        assertNotNull(fracHtml)
        assertTrue(fracHtml!!.contains("omml-frac"))
        assertTrue(fracHtml.contains("x+1"))
        assertTrue(fracHtml.contains("2"))

        val radHtml = DocxEqFieldParser.parseEqFieldToHtml("""EQ \r(3,x+y)""")
        assertNotNull(radHtml)
        assertTrue(radHtml!!.contains("omml-rad"))
        assertTrue(radHtml.contains("3"))
        assertTrue(radHtml.contains("x+y"))

        val integralHtml = DocxEqFieldParser.parseEqFieldToHtml("""EQ \i(0,1,x dx)""")
        assertNotNull(integralHtml)
        assertTrue(integralHtml!!.contains("omml-nary"))
        assertTrue(integralHtml.contains("∫"))
        assertTrue(integralHtml.contains("x dx"))

        val matHtml = DocxEqFieldParser.parseEqFieldToHtml("""EQ \a\co2(a,b,c,d)""")
        assertNotNull(matHtml)
        assertTrue(matHtml!!.contains("omml-matrix"))
        assertTrue(matHtml.contains("<tr><td>a</td><td>b</td></tr>"))

        val plain = DocxEqFieldParser.parseEqFieldToPlainText("""EQ \f(a,b) + \r(x)""")
        assertEquals("a b + x", plain)
    }

    @Test
    fun renderDocxToHtml_handlesLegacyEqFieldsPrefixlessOmmlAndAlternateContentFallback() = runBlocking {
        val docxFile = tempFolder.newFile("legacy_eq_and_omml.docx")
        val mediaOutDir = tempFolder.newFolder("media_math")

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                        xmlns:mc="http://schemas.openxmlformats.org/markup-compatibility/2006"
                        xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math">
              <w:body>
                <w:p>
                  <w:r><w:t xml:space="preserve">Q1. Evaluate </w:t></w:r>
                  <w:fldSimple w:instr=" EQ \f(x+1,x-1) "/>
                </w:p>
                <w:p>
                  <w:r><w:t xml:space="preserve">Q2. Find </w:t></w:r>
                  <w:r><w:fldChar w:fldCharType="begin"/></w:r>
                  <w:r><w:instrText xml:space="preserve"> EQ \r(3,8x) </w:instrText></w:r>
                  <w:r><w:fldChar w:fldCharType="separate"/></w:r>
                  <w:r><w:fldChar w:fldCharType="end"/></w:r>
                </w:p>
                <oMathPara xmlns="http://schemas.openxmlformats.org/officeDocument/2006/math">
                  <oMath>
                    <nary>
                      <naryPr><chr val="∫"/></naryPr>
                      <sub><r><t>0</t></r></sub>
                      <sup><r><t>1</t></r></sup>
                      <e><r><t>t</t></r><w:r><w:sym w:font="Symbol" w:char="F061"/></w:r></e>
                    </nary>
                  </oMath>
                </oMathPara>
                <w:p>
                  <mc:AlternateContent>
                    <mc:Choice Requires="wps">
                      <w:r><w:t></w:t></w:r>
                    </mc:Choice>
                    <mc:Fallback>
                      <m:oMath>
                        <m:sSup>
                          <m:e><m:r><m:t>e</m:t></m:r></m:e>
                          <m:sup><m:r><m:t>-at</m:t></m:r></m:sup>
                        </m:sSup>
                      </m:oMath>
                    </mc:Fallback>
                  </mc:AlternateContent>
                </w:p>
                <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080"/></w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(docxFile)).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(documentXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val service = DocxService()
        val rendered = service.renderDocxToHtmlDocument(docxFile, mediaOutDir, fitLandscape = false)

        // Legacy EQ fields rendered as structured HTML math
        assertTrue(rendered.html.contains("omml-frac"))
        assertTrue(rendered.html.contains("x+1"))
        assertTrue(rendered.html.contains("x-1"))
        assertTrue(rendered.html.contains("omml-rad"))
        assertTrue(rendered.html.contains("8x"))
        // Prefix-less direct <oMathPara> in <w:body> + <w:sym> inside OMML run
        assertTrue(rendered.html.contains("omml-para"))
        assertTrue(rendered.html.contains("omml-nary"))
        assertTrue(rendered.html.contains("α"))
        // mc:AlternateContent Choice was empty -> fell back to mc:Fallback OMML
        assertTrue(rendered.html.contains("-at"))

        // Verify OMML SVG CSS ensures stretched signs never collapse to 0 height
        val css = DocxOmmlRenderer.buildCss()
        assertTrue(css.contains(".omml-rad-sign{") && css.contains("min-height:1.15em"))
        assertTrue(css.contains(".omml-delim-chr{") && css.contains("min-height:1.15em"))

        // Verify readDocx plain text also extracts EQ fields and direct oMathPara
        val blocks = service.readDocx(docxFile, mediaOutDir)
        val allText = blocks.filter { it.type == RichBlockType.PARAGRAPH }.joinToString("\n") { it.text }
        assertTrue(allText.contains("Q1. Evaluate"))
        assertTrue(allText.contains("x+1"))
        assertTrue(allText.contains("∫"))
        assertTrue(allText.contains("e^(-at)"))
    }
}
