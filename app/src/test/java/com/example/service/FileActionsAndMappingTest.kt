package com.example.service

import com.example.model.DocType
import com.example.model.RichBlockType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileActionsAndMappingTest {

    @Test
    fun buildMenuSpec_pdfContainsRequiredGroupsAndStarToggle() {
        val unstarred = FileOptionsConfig.buildMenuSpec(
            docType = DocType.PDF,
            isStarred = false,
            canStar = true,
            canDelete = true
        )
        assertEquals(
            listOf(
                FileOptionAction.EDIT,
                FileOptionAction.ANNOTATE,
                FileOptionAction.MANAGE_PAGES,
                FileOptionAction.PDF_TO_WORD,
                FileOptionAction.COMPRESS,
                FileOptionAction.ADD_TO_PAGE_COMPOSER,
                FileOptionAction.TOGGLE_STAR
            ),
            unstarred.group1.map { it.action }
        )
        assertEquals("Star", unstarred.group1.last().label)
        assertEquals(
            listOf(
                FileOptionAction.CAST,
                FileOptionAction.OPEN_WITH_OTHER_APP,
                FileOptionAction.SHARE,
                FileOptionAction.RENAME,
                FileOptionAction.PRINT,
                FileOptionAction.ADD_TO_HOME_SCREEN,
                FileOptionAction.INFO,
                FileOptionAction.DELETE
            ),
            unstarred.group2.map { it.action }
        )
        assertTrue(unstarred.group2.last().isDestructive)

        val starred = FileOptionsConfig.buildMenuSpec(
            docType = DocType.PDF,
            isStarred = true,
            canStar = true,
            canDelete = true
        )
        assertEquals("Unstar", starred.group1.last().label)
    }

    @Test
    fun buildMenuSpec_coversAllSupportedDocumentTypesAndDisabledStates() {
        val docxSpec = FileOptionsConfig.buildMenuSpec(DocType.DOCX, isStarred = false, canStar = true, canDelete = true)
        assertEquals(listOf("Edit", "Word to PDF", "Star"), docxSpec.group1.map { it.label })

        val xlsxSpec = FileOptionsConfig.buildMenuSpec(DocType.XLSX, isStarred = false, canStar = true, canDelete = true)
        assertEquals(listOf("Edit", "Convert to PDF", "Star"), xlsxSpec.group1.map { it.label })

        val csvSpec = FileOptionsConfig.buildMenuSpec(DocType.CSV, isStarred = false, canStar = true, canDelete = true)
        assertEquals(listOf("Edit", "Convert to PDF", "Star"), csvSpec.group1.map { it.label })

        val imgSpec = FileOptionsConfig.buildMenuSpec(DocType.IMAGE, isStarred = false, canStar = true, canDelete = true)
        assertEquals(
            listOf("Edit", "Compress", "Image to PDF", "Add to Page Composer", "Star"),
            imgSpec.group1.map { it.label }
        )

        listOf(DocType.TXT, DocType.MD, DocType.JSON, DocType.HTML).forEach { t ->
            val txtSpec = FileOptionsConfig.buildMenuSpec(t, isStarred = false, canStar = false, canDelete = false)
            assertEquals(listOf("Edit", "Convert to PDF"), txtSpec.group1.map { it.label })
        }

        val pptxSpec = FileOptionsConfig.buildMenuSpec(
            docType = DocType.PPTX,
            isStarred = false,
            canStar = false,
            canDelete = false,
            canRename = false,
            supportsPrint = false,
            supportsPinShortcut = false
        )
        assertEquals(listOf("Edit Slides", "Open Slides", "Convert to PDF"), pptxSpec.group1.map { it.label })
        val renameRow = pptxSpec.group2.first { it.action == FileOptionAction.RENAME }
        val printRow = pptxSpec.group2.first { it.action == FileOptionAction.PRINT }
        val pinRow = pptxSpec.group2.first { it.action == FileOptionAction.ADD_TO_HOME_SCREEN }
        val deleteRow = pptxSpec.group2.first { it.action == FileOptionAction.DELETE }
        assertFalse(renameRow.enabled)
        assertFalse(printRow.enabled)
        assertFalse(pinRow.enabled)
        assertFalse(deleteRow.enabled)
        assertNotNull(renameRow.disabledReason)
        assertNotNull(printRow.disabledReason)
        assertNotNull(pinRow.disabledReason)
        assertNotNull(deleteRow.disabledReason)
    }

    @Test
    fun deleteConfirmationCopy_formatsSingleAndMultipleFiles() {
        val single = FileOptionsConfig.deleteConfirmationCopy(listOf("Invoice.pdf"))
        assertEquals("Delete Invoice.pdf?", single.first)
        assertEquals("Delete Invoice.pdf? This cannot be undone.", single.second)

        val multi = FileOptionsConfig.deleteConfirmationCopy(listOf("A.pdf", "B.docx", "C.jpg", "D.txt"))
        assertEquals("Delete 4 files?", multi.first)
        assertEquals("Delete A.pdf, B.docx, C.jpg and 1 more? This cannot be undone.", multi.second)
    }

    @Test
    fun validateRenameWithClash_detectsFolderClashesCaseInsensitively() {
        val folderFiles = listOf("Report.pdf", "Notes.pdf", "Paperly1.pdf")

        val clash = FileNamingEngine.validateRenameWithClash(
            rawBaseInput = "notes",
            extension = "pdf",
            existingNamesInFolder = folderFiles,
            currentFullName = "Report.pdf"
        )
        assertFalse(clash.isValid)
        assertTrue(clash.errorMessage.orEmpty().contains("already exists"))

        val sameSelf = FileNamingEngine.validateRenameWithClash(
            rawBaseInput = "Report",
            extension = "pdf",
            existingNamesInFolder = folderFiles,
            currentFullName = "Report.pdf"
        )
        assertTrue(sameSelf.isValid)
        assertNull(sameSelf.errorMessage)

        val unique = FileNamingEngine.validateRenameWithClash(
            rawBaseInput = "Report_Final",
            extension = "pdf",
            existingNamesInFolder = folderFiles,
            currentFullName = "Report.pdf"
        )
        assertTrue(unique.isValid)
    }

    @Test
    fun mapExtractedLinesToRichBlocks_mapsHeadingsListsParagraphsAndImages() {
        val lines = listOf(
            PdfService.PdfExtractedLine("Annual Project Summary", fontSizePt = 22f, yPos = 70f),
            PdfService.PdfExtractedLine("Key Findings", fontSizePt = 15f, yPos = 100f),
            PdfService.PdfExtractedLine("First line of body text", fontSizePt = 11f, yPos = 124f),
            PdfService.PdfExtractedLine("continues cleanly on next line.", fontSizePt = 11f, yPos = 138f),
            PdfService.PdfExtractedLine("• Bullet point one", fontSizePt = 11f, yPos = 160f),
            PdfService.PdfExtractedLine("1. Numbered step one", fontSizePt = 11f, yPos = 180f)
        )

        val blocks = PdfService.mapExtractedLinesToRichBlocks(
            lines = lines,
            pageIndex = 1,
            totalPages = 2,
            imagePaths = listOf("/tmp/pdf_p2_img1.png")
        )

        assertEquals(RichBlockType.HORIZONTAL_RULE, blocks[0].type)
        assertEquals(RichBlockType.HEADING_2, blocks[1].type)
        assertEquals("Page 2", blocks[1].text)
        assertEquals(RichBlockType.HEADING_1, blocks[2].type)
        assertEquals("Annual Project Summary", blocks[2].text)
        assertEquals(RichBlockType.HEADING_2, blocks[3].type)
        assertEquals("Key Findings", blocks[3].text)
        assertEquals(RichBlockType.PARAGRAPH, blocks[4].type)
        assertEquals("First line of body text continues cleanly on next line.", blocks[4].text)
        assertEquals(RichBlockType.BULLET_ITEM, blocks[5].type)
        assertEquals("Bullet point one", blocks[5].text)
        assertEquals(RichBlockType.NUMBERED_ITEM, blocks[6].type)
        assertEquals("Numbered step one", blocks[6].text)
        assertEquals(RichBlockType.IMAGE, blocks[7].type)
        assertEquals("/tmp/pdf_p2_img1.png", blocks[7].imagePath)
    }
}
