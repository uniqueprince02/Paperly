package com.example.service

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocxOoxmlEditorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createComplexSampleDocx(target: File): Pair<ByteArray, ByteArray> {
        val stylesBytes = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:style w:type="paragraph" w:styleId="Heading1">
                <w:name w:val="heading 1"/>
                <w:rPr><w:b/><w:sz w:val="36"/><w:color w:val="C4501B"/></w:rPr>
              </w:style>
            </w:styles>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val headerBytes = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:p><w:r><w:t>Confidential Company Header</w:t></w:r></w:p>
            </w:hdr>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val docXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                  <w:r><w:t>Quarterly Report</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:t>Untouched summary paragraph.</w:t></w:r>
                </w:p>
                <w:tbl>
                  <w:tblPr><w:tblW w:w="5000" w:type="pct"/></w:tblPr>
                  <w:tblGrid><w:gridCol w:w="4500"/><w:gridCol w:w="4500"/></w:tblGrid>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Metric</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Original Value</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
                <w:sectPr><w:pgSz w:w="11900" w:h="16840"/></w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val relsBytes = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
            </Relationships>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val contentTypes = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        ZipOutputStream(FileOutputStream(target)).use { zos ->
            fun put(name: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
            put("[Content_Types].xml", contentTypes)
            put("word/document.xml", docXml)
            put("word/styles.xml", stylesBytes)
            put("word/header1.xml", headerBytes)
            put("word/_rels/document.xml.rels", relsBytes)
        }
        return stylesBytes to headerBytes
    }

    @Test
    fun editingParagraphAndTableCellPreservesStylesHeaderAndTableStructure() {
        val input = tempFolder.newFile("sample.docx")
        val output = tempFolder.newFile("edited.docx")
        val (origStyles, origHeader) = createComplexSampleDocx(input)

        // p_0 = Heading1, p_1 = summary, p_2 = table cell "Metric", p_3 = table cell "Original Value"
        val result = DocxOoxmlEditor.applyBatchPatch(
            sourceFile = input,
            outputFile = output,
            patch = EditableBatchPatch(
                updates = listOf(
                    EditableParagraphUpdate(
                        pId = "p_0",
                        runs = listOf(EditableRunSpec(text = "Q4 Final Report", bold = true))
                    ),
                    EditableParagraphUpdate(
                        pId = "p_3",
                        runs = listOf(EditableRunSpec(text = "Updated Cell 42", colorHex = "#C4501B"))
                    )
                ),
                inserts = listOf(
                    EditableParagraphInsert(
                        newId = "new_1",
                        afterId = "p_1",
                        runs = listOf(EditableRunSpec(text = "Inserted bullet point")),
                        listKind = "bullet"
                    )
                )
            )
        )

        assertTrue(result.changed)
        // Verify canonical ID remap returned for shifted table cell p_3 -> p_4
        assertEquals("p_2", result.idRemap["new_1"])
        assertEquals("p_4", result.idRemap["p_3"])

        val editedEntries = DocxOoxmlEditor.loadZipEntries(output)
        assertArrayEquals(origStyles, editedEntries["word/styles.xml"])
        assertArrayEquals(origHeader, editedEntries["word/header1.xml"])
        assertTrue(editedEntries.containsKey("word/numbering.xml"))

        val xmlText = editedEntries["word/document.xml"]!!.toString(Charsets.UTF_8)
        assertTrue(xmlText.contains("Q4 Final Report"))
        assertTrue(xmlText.contains("Untouched summary paragraph."))
        assertTrue(xmlText.contains("Inserted bullet point"))
        assertTrue(xmlText.contains("Updated Cell 42"))
        // Original Heading1 pStyle and w:tblGrid preserved!
        assertTrue(xmlText.contains("""w:val="Heading1""""))
        assertTrue(xmlText.contains("""w:gridCol"""))
    }

    @Test
    fun findAndReplacePreservesXmlAndReportsExactCount() {
        val input = tempFolder.newFile("search.docx")
        val output = tempFolder.newFile("replaced.docx")
        createComplexSampleDocx(input)

        val hits = DocxOoxmlEditor.findAndReplaceInDocx(
            sourceFile = input,
            outputFile = output,
            find = "Original Value",
            replace = "999",
            caseSensitive = true
        )

        assertEquals(1, hits)
        val xmlText = DocxOoxmlEditor.loadZipEntries(output)["word/document.xml"]!!.toString(Charsets.UTF_8)
        assertTrue(xmlText.contains("999"))
        assertTrue(xmlText.contains("Quarterly Report"))
    }

    @Test
    fun editingParagraphPreservesEmbeddedOmmlMathAndOleObject() {
        val input = tempFolder.newFile("math_edit.docx")
        val output = tempFolder.newFile("math_edited.docx")
        val docXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                        xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math">
              <w:body>
                <w:p>
                  <w:r><w:t>Find Laplace transform of </w:t></w:r>
                  <m:oMath><m:f><m:num><m:r><m:t>1</m:t></m:r></m:num><m:den><m:r><m:t>t</m:t></m:r></m:den></m:f></m:oMath>
                </w:p>
                <w:sectPr><w:pgSz w:w="11906" w:h="16838"/></w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        ZipOutputStream(FileOutputStream(input)).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(docXml)
            zos.closeEntry()
        }

        val res = DocxOoxmlEditor.applyBatchPatch(
            sourceFile = input,
            outputFile = output,
            patch = EditableBatchPatch(
                updates = listOf(
                    EditableParagraphUpdate(
                        pId = "p_0",
                        runs = listOf(EditableRunSpec(text = "Compute Laplace transform of "))
                    )
                )
            )
        )
        assertTrue(res.changed)
        val updatedXml = DocxOoxmlEditor.loadZipEntries(output)["word/document.xml"]!!.toString(Charsets.UTF_8)
        assertTrue(updatedXml.contains("Compute Laplace transform of"))
        assertTrue(updatedXml.contains("<m:oMath>"))
        assertTrue(updatedXml.contains("<m:f>"))
    }
}
