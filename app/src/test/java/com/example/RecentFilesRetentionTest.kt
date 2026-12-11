package com.example

import com.example.data.PreferencesRepository
import com.example.model.DocType
import com.example.model.RecentFileItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentFilesRetentionTest {

    @Test
    fun recentFilesExpireAutomaticallyAfterExactly24Hours() {
        val nowMs = 1_700_000_000_000L
        val retentionMs = PreferencesRepository.RECENT_FILES_RETENTION_MS
        assertEquals(24L * 60L * 60L * 1000L, retentionMs)

        val justOpened = RecentFileItem(
            id = "fresh",
            name = "fresh.pdf",
            sizeBytes = 1024L,
            docType = DocType.PDF,
            lastOpenedMs = nowMs - 60_000L
        )
        val almost24h = RecentFileItem(
            id = "almost",
            name = "almost.docx",
            sizeBytes = 2048L,
            docType = DocType.DOCX,
            lastOpenedMs = nowMs - retentionMs + 1_000L
        )
        val exact24h = RecentFileItem(
            id = "exact",
            name = "exact.pptx",
            sizeBytes = 3072L,
            docType = DocType.PPTX,
            lastOpenedMs = nowMs - retentionMs
        )
        val over24h = RecentFileItem(
            id = "expired",
            name = "old.xlsx",
            sizeBytes = 4096L,
            docType = DocType.XLSX,
            lastOpenedMs = nowMs - retentionMs - 3_600_000L
        )
        val invalidZero = RecentFileItem(
            id = "zero",
            name = "legacy.txt",
            sizeBytes = 512L,
            docType = DocType.TXT,
            lastOpenedMs = 0L
        )

        val active = PreferencesRepository.filterActiveRecentFiles(
            items = listOf(justOpened, almost24h, exact24h, over24h, invalidZero),
            nowMs = nowMs
        )

        assertEquals(listOf("fresh", "almost"), active.map { it.id })
    }

    @Test
    fun allExpiredRecentFilesReturnEmptyList() {
        val nowMs = 1_700_000_000_000L
        val oldItem = RecentFileItem(
            id = "old",
            name = "notes.pdf",
            sizeBytes = 500L,
            docType = DocType.PDF,
            lastOpenedMs = nowMs - PreferencesRepository.RECENT_FILES_RETENTION_MS - 1L
        )

        val active = PreferencesRepository.filterActiveRecentFiles(listOf(oldItem), nowMs = nowMs)
        assertTrue(active.isEmpty())
    }
}
