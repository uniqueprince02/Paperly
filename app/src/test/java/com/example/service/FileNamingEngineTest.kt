package com.example.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FileNamingEngineTest {

    @Test
    fun buildReservedName_startsAtPaperly1WhenEmpty() {
        val first = FileNamingEngine.buildReservedName(
            persistedCounter = 0,
            existingFileNames = emptyList(),
            extension = "pdf"
        )
        assertEquals(1, first.number)
        assertEquals("Paperly1", first.baseName)
        assertEquals("pdf", first.extension)
        assertEquals("Paperly1.pdf", first.fullFileName)
    }

    @Test
    fun buildReservedName_monotonicAcrossFormatsAndSkipsExistingClashes() {
        val existing = listOf("Paperly1.pdf", "Paperly2.jpg", "Paperly4_1.png")
        val next = FileNamingEngine.buildReservedName(
            persistedCounter = 2,
            existingFileNames = existing,
            extension = ".docx"
        )
        // Highest existing is 4 (from Paperly4_1.png), so next must be 5
        assertEquals(5, next.number)
        assertEquals("Paperly5.docx", next.fullFileName)
    }

    @Test
    fun nextAvailableNumber_neverReusesPersistedNumber() {
        val num = FileNamingEngine.nextAvailableNumber(
            persistedCounter = 7,
            existingFileNames = listOf("Paperly2.pdf")
        )
        assertEquals(8, num)
    }

    @Test
    fun childEntryName_formatsIndexedEntriesCleanly() {
        assertEquals("Paperly3_1.jpg", FileNamingEngine.childEntryName("Paperly3", 1, "jpg"))
        assertEquals("Paperly3_2.png", FileNamingEngine.childEntryName("Paperly3.zip", 2, ".png"))
        assertEquals("MyScan_1.pdf", FileNamingEngine.childEntryName("MyScan.pdf", 0, "pdf"))
    }

    @Test
    fun validateFileBaseName_rejectsEmptyBlankTooLongIllegalCharsAndTrailingDotOrSpace() {
        assertFalse(FileNamingEngine.validateFileBaseName("").isValid)
        assertFalse(FileNamingEngine.validateFileBaseName("   ").isValid)
        assertFalse(FileNamingEngine.validateFileBaseName("a".repeat(101)).isValid)
        assertTrue(FileNamingEngine.validateFileBaseName("a".repeat(100)).isValid)

        val illegalSamples = listOf("a\\b", "a/b", "a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b")
        illegalSamples.forEach { bad ->
            val res = FileNamingEngine.validateFileBaseName(bad)
            assertFalse("Expected invalid for $bad", res.isValid)
        }

        assertFalse(FileNamingEngine.validateFileBaseName("Report.").isValid)
        assertFalse(FileNamingEngine.validateFileBaseName("Report ").isValid)
        assertFalse(FileNamingEngine.validateFileBaseName(".hidden").isValid)

        val ok = FileNamingEngine.validateFileBaseName("Exam Notes 2026_v2")
        assertTrue(ok.isValid)
        assertNull(ok.errorMessage)
    }

    @Test
    fun fullNameWithExtension_avoidsDuplicateExtension() {
        assertEquals("Paperly9.pdf", FileNamingEngine.fullNameWithExtension("Paperly9", "pdf"))
        assertEquals("Paperly9.pdf", FileNamingEngine.fullNameWithExtension("Paperly9.pdf", ".pdf"))
        assertEquals("Notes.txt", FileNamingEngine.fullNameWithExtension("Notes", "txt"))
    }

    @Test
    fun resolveShareDisplayName_preservesOriginalSpacesCaseAndUnicode() {
        val tempWorking = File("/tmp/a1b2c3d4_ecactivity2.pdf")
        assertEquals(
            "ecactivity2.pdf",
            FileHelperService.resolveShareDisplayName("ecactivity2.pdf", tempWorking)
        )
        assertEquals(
            "list of python programs.docx",
            FileHelperService.resolveShareDisplayName(
                "list of python programs.docx",
                File("/tmp/12345678_list_of_python_programs.docx")
            )
        )
        assertEquals(
            "Résumé — Café 2026 (Final).pptx",
            FileHelperService.resolveShareDisplayName(
                "Résumé — Café 2026 (Final).pptx",
                File("/tmp/99999999_slide.pptx")
            )
        )
        assertFalse(
            FileHelperService.resolveShareDisplayName("ecactivity2.pdf", tempWorking).startsWith("Paperly")
        )
    }

    @Test
    fun resolveShareDisplayName_sanitizesPathSeparatorsAndFallsBackCleanly() {
        val fallbackFile = File("/tmp/My Report Q4.xlsx")
        assertEquals(
            "Quarterly Budget 2026.xlsx",
            FileHelperService.resolveShareDisplayName("folder/sub/Quarterly Budget 2026.xlsx", fallbackFile)
        )
        assertEquals(
            "My Report Q4.xlsx",
            FileHelperService.resolveShareDisplayName("   ", fallbackFile)
        )
        assertEquals(
            "document.pdf",
            FileHelperService.resolveShareDisplayName("..", File("/tmp/..pdf"))
        )
    }

    @Test
    fun replaceExtensionPreservingBase_keepsOriginalNameAcrossFormats() {
        assertEquals("Photo 01.png", FileHelperService.replaceExtensionPreservingBase("Photo 01.jpg", "png"))
        assertEquals("Lecture Slides.pdf", FileHelperService.replaceExtensionPreservingBase("Lecture Slides.pptx", ".pdf"))
        assertEquals("Notes.pdf", FileHelperService.replaceExtensionPreservingBase("Notes", "pdf"))
    }

    @Test
    fun mimeForExtension_supportsPptPptxAndCommonDocuments() {
        assertEquals("application/vnd.ms-powerpoint", FileHelperService.mimeForExtension("ppt"))
        assertEquals(
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            FileHelperService.mimeForExtension("PPTX")
        )
        assertEquals("application/pdf", FileHelperService.mimeForExtension("pdf"))
        assertEquals("text/html", FileHelperService.mimeForExtension("htm"))
        assertEquals(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            FileHelperService.mimeForExtension("docx")
        )
    }
}
