package com.example.service

import com.example.model.DeviceDocumentItem
import com.example.model.DocType
import com.example.model.DocumentFilterCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentFilterEngineTest {

    private fun doc(
        id: String,
        name: String,
        docType: DocType,
        folder: String = "Documents",
        size: Long = 1024L
    ) = DeviceDocumentItem(
        id = id,
        name = name,
        path = "/storage/emulated/0/$folder/$name",
        folderName = folder,
        sizeBytes = size,
        lastModifiedMs = 1_700_000_000_000L,
        docType = docType
    )

    @Test
    fun `shows only existing document types in canonical order`() {
        val docs = listOf(
            doc("1", "Report.pdf", DocType.PDF),
            doc("2", "Notes.docx", DocType.DOCX),
            doc("3", "Budget.xlsx", DocType.XLSX),
            doc("4", "Slides.ppt", DocType.PPTX)
        )

        val state = DocumentFilterEngine.computeDynamicFilterState(
            docs = docs,
            favoriteIds = emptySet(),
            searchQuery = "",
            selectedCategory = DocumentFilterCategory.ALL
        )

        assertTrue(state.visible)
        assertEquals(
            listOf(
                DocumentFilterCategory.ALL,
                DocumentFilterCategory.PDF,
                DocumentFilterCategory.DOCX,
                DocumentFilterCategory.SHEETS,
                DocumentFilterCategory.SLIDES
            ),
            state.chips.map { it.category }
        )
        assertFalse(state.chips.any { it.category == DocumentFilterCategory.TEXT })
        assertFalse(state.chips.any { it.category == DocumentFilterCategory.JSON })
        assertFalse(state.chips.any { it.category == DocumentFilterCategory.HTML })
        assertFalse(state.chips.any { it.category == DocumentFilterCategory.STARRED })
    }

    @Test
    fun `adding txt and starring reveals Text and Starred chips live`() {
        val initial = listOf(
            doc("1", "A.pdf", DocType.PDF),
            doc("2", "B.docx", DocType.DOCX)
        )
        val state1 = DocumentFilterEngine.computeDynamicFilterState(
            docs = initial,
            favoriteIds = emptySet(),
            searchQuery = "",
            selectedCategory = DocumentFilterCategory.ALL
        )
        assertFalse(state1.chips.any { it.category == DocumentFilterCategory.TEXT })

        val updated = initial + doc("3", "Readme.txt", DocType.TXT) + doc("4", "Notes.md", DocType.MD)
        val state2 = DocumentFilterEngine.computeDynamicFilterState(
            docs = updated,
            favoriteIds = setOf("1"),
            searchQuery = "",
            selectedCategory = DocumentFilterCategory.TEXT
        )

        assertEquals(
            listOf(
                DocumentFilterCategory.ALL,
                DocumentFilterCategory.STARRED,
                DocumentFilterCategory.PDF,
                DocumentFilterCategory.DOCX,
                DocumentFilterCategory.TEXT
            ),
            state2.chips.map { it.category }
        )
        assertEquals(2, state2.chips.first { it.category == DocumentFilterCategory.TEXT }.totalCount)
        assertEquals(1, state2.chips.first { it.category == DocumentFilterCategory.STARRED }.totalCount)
        assertEquals(DocumentFilterCategory.TEXT, state2.effectiveCategory)
    }

    @Test
    fun `deleting last matching document resets selected filter to ALL`() {
        val afterDelete = listOf(
            doc("1", "Report.pdf", DocType.PDF),
            doc("2", "Proposal.docx", DocType.DOCX)
        )

        val state = DocumentFilterEngine.computeDynamicFilterState(
            docs = afterDelete,
            favoriteIds = emptySet(),
            searchQuery = "report",
            selectedCategory = DocumentFilterCategory.TEXT
        )

        assertEquals(DocumentFilterCategory.ALL, state.effectiveCategory)
        assertFalse(state.chips.any { it.category == DocumentFilterCategory.TEXT })
    }

    @Test
    fun `single document type with zero starred hides filter strip completely`() {
        val onlyPdfs = listOf(
            doc("1", "One.pdf", DocType.PDF),
            doc("2", "Two.pdf", DocType.PDF)
        )

        val stateNoStar = DocumentFilterEngine.computeDynamicFilterState(
            docs = onlyPdfs,
            favoriteIds = emptySet(),
            searchQuery = "",
            selectedCategory = DocumentFilterCategory.PDF
        )
        assertFalse(stateNoStar.visible)
        assertEquals(DocumentFilterCategory.ALL, stateNoStar.effectiveCategory)

        val stateWithStar = DocumentFilterEngine.computeDynamicFilterState(
            docs = onlyPdfs,
            favoriteIds = setOf("1"),
            searchQuery = "",
            selectedCategory = DocumentFilterCategory.STARRED
        )
        assertTrue(stateWithStar.visible)
        assertEquals(DocumentFilterCategory.STARRED, stateWithStar.effectiveCategory)
    }

    @Test
    fun `search dims zero-match existing type chips without removing them`() {
        val docs = listOf(
            doc("1", "Invoice.pdf", DocType.PDF),
            doc("2", "Budget2026.csv", DocType.CSV),
            doc("3", "Agenda.md", DocType.MD)
        )

        val state = DocumentFilterEngine.computeDynamicFilterState(
            docs = docs,
            favoriteIds = setOf("1"),
            searchQuery = "Budget",
            selectedCategory = DocumentFilterCategory.ALL
        )

        val pdfChip = state.chips.first { it.category == DocumentFilterCategory.PDF }
        val sheetsChip = state.chips.first { it.category == DocumentFilterCategory.SHEETS }
        val starredChip = state.chips.first { it.category == DocumentFilterCategory.STARRED }

        assertTrue(pdfChip.isDimmed)
        assertEquals(1, pdfChip.totalCount)
        assertEquals(0, pdfChip.searchMatchCount)

        assertFalse(sheetsChip.isDimmed)
        assertEquals(1, sheetsChip.searchMatchCount)

        assertTrue(starredChip.isDimmed)
    }

    @Test
    fun `resolveSafeSelectedCategory restores persisted chip only when docs match`() {
        val docs = listOf(
            doc("1", "A.pdf", DocType.PDF),
            doc("2", "B.pptx", DocType.PPTX)
        )
        assertEquals(
            DocumentFilterCategory.SLIDES,
            DocumentFilterEngine.resolveSafeSelectedCategory(docs, emptySet(), DocumentFilterCategory.SLIDES)
        )
        assertEquals(
            DocumentFilterCategory.ALL,
            DocumentFilterEngine.resolveSafeSelectedCategory(docs, emptySet(), DocumentFilterCategory.JSON)
        )
        assertEquals(
            DocumentFilterCategory.ALL,
            DocumentFilterEngine.resolveSafeSelectedCategory(docs, emptySet(), DocumentFilterCategory.STARRED)
        )
    }

    @Test
    fun `1000 documents compute single-pass filter state under 50ms`() {
        val docs = (0 until 1000).map { i ->
            when (i % 5) {
                0 -> doc("id_$i", "File_$i.pdf", DocType.PDF)
                1 -> doc("id_$i", "Sheet_$i.xlsx", DocType.XLSX)
                2 -> doc("id_$i", "Deck_$i.ppt", DocType.PPTX)
                3 -> doc("id_$i", "Config_$i.json", DocType.JSON)
                else -> doc("id_$i", "Page_$i.html", DocType.HTML)
            }
        }
        val favs = setOf("id_0", "id_10", "id_20")

        // Warm up JIT slightly then time
        DocumentFilterEngine.computeDynamicFilterState(docs, favs, "", DocumentFilterCategory.ALL)
        val startNs = System.nanoTime()
        val state = DocumentFilterEngine.computeDynamicFilterState(docs, favs, "Deck", DocumentFilterCategory.SLIDES)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0

        assertTrue("Expected < 50ms but took ${elapsedMs}ms", elapsedMs < 50.0)
        assertEquals(200, state.chips.first { it.category == DocumentFilterCategory.SLIDES }.searchMatchCount)
    }
}
