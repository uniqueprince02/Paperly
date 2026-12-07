package com.example

import android.content.Intent
import com.example.model.DocType
import com.example.service.ExternalBackAction
import com.example.service.FileOptionAction
import com.example.service.FileOptionsConfig
import com.example.service.IncomingIntentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingIntentParserTest {

    @Test
    fun shouldIgnoreHistoryLaunch_detectsHistoryFlag() {
        assertTrue(IncomingIntentParser.shouldIgnoreHistoryLaunch(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        assertTrue(
            IncomingIntentParser.shouldIgnoreHistoryLaunch(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY
            )
        )
        assertFalse(IncomingIntentParser.shouldIgnoreHistoryLaunch(0))
        assertFalse(IncomingIntentParser.shouldIgnoreHistoryLaunch(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    @Test
    fun isAllowedScheme_acceptsOnlyContentAndFile() {
        assertTrue(IncomingIntentParser.isAllowedScheme("content"))
        assertTrue(IncomingIntentParser.isAllowedScheme("CONTENT"))
        assertTrue(IncomingIntentParser.isAllowedScheme("file"))
        assertFalse(IncomingIntentParser.isAllowedScheme("http"))
        assertFalse(IncomingIntentParser.isAllowedScheme("https"))
        assertFalse(IncomingIntentParser.isAllowedScheme("javascript"))
        assertFalse(IncomingIntentParser.isAllowedScheme("data"))
        assertFalse(IncomingIntentParser.isAllowedScheme(null))
        assertFalse(IncomingIntentParser.isAllowedScheme(""))
    }

    @Test
    fun isDangerousFile_blocksExecutablesAndInstallers() {
        assertTrue(IncomingIntentParser.isDangerousFile("apk", null))
        assertTrue(IncomingIntentParser.isDangerousFile(".dex", null))
        assertTrue(IncomingIntentParser.isDangerousFile("exe", null))
        assertTrue(IncomingIntentParser.isDangerousFile("bat", null))
        assertTrue(IncomingIntentParser.isDangerousFile("sh", null))
        assertTrue(IncomingIntentParser.isDangerousFile("jar", null))
        assertTrue(
            IncomingIntentParser.isDangerousFile(
                extension = "bin",
                mimeType = "application/vnd.android.package-archive"
            )
        )

        assertFalse(IncomingIntentParser.isDangerousFile("pdf", "application/pdf"))
        assertFalse(
            IncomingIntentParser.isDangerousFile(
                "docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            )
        )
        assertFalse(IncomingIntentParser.isDangerousFile("xlsx", "text/csv"))
        assertFalse(IncomingIntentParser.isDangerousFile("pptx", "application/vnd.ms-powerpoint"))
    }

    @Test
    fun sanitizeIncomingFileName_stripsTraversalAndAppendsMimeExtension() {
        val cleanedTraversal = IncomingIntentParser.sanitizeIncomingFileName(
            rawName = "../../secret/notes.pdf",
            fallbackSegment = "fallback",
            mimeType = "application/pdf"
        )
        assertEquals("notes.pdf", cleanedTraversal)
        assertFalse(cleanedTraversal.contains(".."))
        assertFalse(cleanedTraversal.contains("/"))

        val withMimeExt = IncomingIntentParser.sanitizeIncomingFileName(
            rawName = "WhatsApp Attachment",
            fallbackSegment = "1234",
            mimeType = "application/pdf"
        )
        assertEquals("WhatsApp Attachment.pdf", withMimeExt)

        val fallbackName = IncomingIntentParser.sanitizeIncomingFileName(
            rawName = "   ",
            fallbackSegment = "report.docx",
            mimeType = null
        )
        assertEquals("report.docx", fallbackName)

        val controlCharsStripped = IncomingIntentParser.sanitizeIncomingFileName(
            rawName = "doc\u0000name..\u0007.xlsx",
            fallbackSegment = null,
            mimeType = null
        )
        assertEquals("docname_.xlsx", controlCharsStripped)
    }

    @Test
    fun deduplicateUriStrings_preservesOrderAndRemovesDuplicates() {
        val input = listOf(
            "content://com.whatsapp.provider.media/item/1",
            "content://com.whatsapp.provider.media/item/2",
            "content://com.whatsapp.provider.media/item/1",
            "   ",
            "content://com.whatsapp.provider.media/item/3"
        )
        val result = IncomingIntentParser.deduplicateUriStrings(input)
        assertEquals(
            listOf(
                "content://com.whatsapp.provider.media/item/1",
                "content://com.whatsapp.provider.media/item/2",
                "content://com.whatsapp.provider.media/item/3"
            ),
            result
        )
    }

    @Test
    fun computeColdIntentSignature_distinguishesDistinctLaunches() {
        val sigA = IncomingIntentParser.computeColdIntentSignature(
            action = Intent.ACTION_VIEW,
            uriStrings = listOf("content://auth/1"),
            pinnedPath = null,
            pinnedUri = null
        )
        val sigB = IncomingIntentParser.computeColdIntentSignature(
            action = Intent.ACTION_VIEW,
            uriStrings = listOf("content://auth/2"),
            pinnedPath = null,
            pinnedUri = null
        )
        val sigA2 = IncomingIntentParser.computeColdIntentSignature(
            action = Intent.ACTION_VIEW,
            uriStrings = listOf("content://auth/1"),
            pinnedPath = null,
            pinnedUri = null
        )
        assertEquals(sigA, sigA2)
        assertFalse(sigA == sigB)
    }

    @Test
    fun resolveExternalBackAction_handlesRootWarmAndInternalBack() {
        assertEquals(
            ExternalBackAction.FINISH_EXTERNAL_TASK,
            IncomingIntentParser.resolveExternalBackAction(
                hasPreviousBackStackEntry = false,
                openedExternally = true
            )
        )
        assertEquals(
            ExternalBackAction.POP_BACK_STACK,
            IncomingIntentParser.resolveExternalBackAction(
                hasPreviousBackStackEntry = true,
                openedExternally = true
            )
        )
        assertEquals(
            ExternalBackAction.POP_BACK_STACK,
            IncomingIntentParser.resolveExternalBackAction(
                hasPreviousBackStackEntry = true,
                openedExternally = false
            )
        )
        assertEquals(
            ExternalBackAction.NAVIGATE_HOME,
            IncomingIntentParser.resolveExternalBackAction(
                hasPreviousBackStackEntry = false,
                openedExternally = false
            )
        )
    }

    @Test
    fun fileOptionsConfig_includesOpenPaperlyHomeOnlyWhenRequested() {
        val externalSpec = FileOptionsConfig.buildMenuSpec(
            docType = DocType.PDF,
            isStarred = false,
            canStar = true,
            canDelete = false,
            showOpenPaperlyHome = true
        )
        assertEquals(FileOptionAction.OPEN_PAPERLY_HOME, externalSpec.group1.first().action)
        assertEquals("Open Paperly Home", externalSpec.group1.first().label)

        val internalSpec = FileOptionsConfig.buildMenuSpec(
            docType = DocType.PDF,
            isStarred = false,
            canStar = true,
            canDelete = false,
            showOpenPaperlyHome = false
        )
        assertFalse(internalSpec.group1.any { it.action == FileOptionAction.OPEN_PAPERLY_HOME })
    }
}
