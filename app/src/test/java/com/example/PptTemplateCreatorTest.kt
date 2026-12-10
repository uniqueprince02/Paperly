package com.example

import com.example.service.CustomPptTemplateRecord
import com.example.service.OoxmlPptxParser
import com.example.service.PptTemplateCatalog
import com.example.service.PptTemplateCategory
import com.example.service.PptTemplateDeckFactory
import com.example.service.PptxOoxmlWriter
import com.example.service.UserPptTemplateStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipInputStream

class PptTemplateCreatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun catalog_hasUniqueIdsStarterThemesAndRichGalleryTemplates() {
        val all = PptTemplateCatalog.allBuiltInTemplates
        assertEquals(21, all.size)
        assertEquals(5, PptTemplateCatalog.starterThemes.size)
        assertEquals(16, PptTemplateCatalog.galleryTemplates.size)

        val uniqueIds = all.map { it.id }.toSet()
        assertEquals("Template IDs must be unique", all.size, uniqueIds.size)

        all.forEach { tpl ->
            assertTrue(tpl.title.isNotBlank())
            assertTrue(tpl.author.isNotBlank())
            assertTrue(tpl.description.isNotBlank())
            assertEquals(4, tpl.previewSwatches.size)
            assertTrue(tpl.slideCount >= 1)
        }
    }

    @Test
    fun buildPresentation_andRoundTripPptxExport_succeedsForEveryTemplate() {
        PptTemplateCatalog.allBuiltInTemplates.forEachIndexed { idx, tpl ->
            val customTitle = if (tpl.isStarterQuickCard) "Starter Custom Title" else "Q4 Deck - ${tpl.title}"
            val doc = PptTemplateDeckFactory.buildPresentation(tpl, customTitle)

            assertEquals("Slide count mismatch for ${tpl.id}", tpl.slideCount, doc.slides.size)
            assertEquals(960f, doc.slideWidthPt, 0.1f)
            assertEquals(540f, doc.slideHeightPt, 0.1f)
            assertTrue("Expected non-empty elements on slide 1 of ${tpl.id}", doc.slides.first().elements.isNotEmpty())
            assertTrue("Expected custom cover title in ${tpl.id}", doc.slides.first().title.contains(customTitle) || doc.slides.first().bodyLines.any { it.contains(customTitle) })

            val outPptx = tempFolder.newFile("tpl_${idx}_${tpl.id}.pptx")
            PptxOoxmlWriter.writePresentation(doc, outPptx)
            assertTrue(outPptx.exists() && outPptx.length() > 1024L)

            val entries = LinkedHashMap<String, ByteArray>()
            ZipInputStream(FileInputStream(outPptx)).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    if (!e.isDirectory) entries[e.name] = zis.readBytes()
                    e = zis.nextEntry
                }
            }
            val reparsed = OoxmlPptxParser.parsePresentation(entries)
            assertEquals("Roundtrip slide count mismatch for ${tpl.id}", tpl.slideCount, reparsed.slides.size)
            assertTrue(reparsed.slides.first().elements.isNotEmpty())
        }
    }

    @Test
    fun filterTemplates_filtersByCategorySearchAndCustomTemplates() {
        val gallery = PptTemplateCatalog.galleryTemplates

        val pitch = PptTemplateCatalog.filterTemplates(gallery, PptTemplateCategory.PITCH_DECK, "")
        assertEquals(3, pitch.size)
        assertTrue(pitch.all { it.category == PptTemplateCategory.PITCH_DECK })

        val gradientMatch = PptTemplateCatalog.filterTemplates(gallery, PptTemplateCategory.ALL, "gradient")
        assertTrue(gradientMatch.any { it.id == "tpl_apps_software_gradient" })
        assertTrue(gradientMatch.any { it.id == "tpl_blurry_gradient" })

        val thesisMatch = PptTemplateCatalog.filterTemplates(gallery, PptTemplateCategory.EDUCATION, "thesis")
        assertEquals(1, thesisMatch.size)
        assertEquals("tpl_academic_research", thesisMatch.first().id)
    }

    @Test
    fun userPptTemplateStore_registersLoadsAndDeletesCustomTemplate() {
        val filesDir = tempFolder.newFolder("app_files")
        val sourceTemplate = PptTemplateCatalog.galleryTemplates.first()
        val doc = PptTemplateDeckFactory.buildPresentation(sourceTemplate, "My Saved Deck")
        val storedFile = File(UserPptTemplateStore.templatesDir(filesDir), "custom_1.pptx")
        PptxOoxmlWriter.writePresentation(doc, storedFile)

        val record = CustomPptTemplateRecord(
            id = "custom_1",
            title = "My Saved Deck",
            slideCount = doc.slides.size,
            filePath = storedFile.absolutePath,
            primaryColorArgb = sourceTemplate.theme.primaryColorArgb,
            accentColorArgb = sourceTemplate.theme.accentColorArgb,
            backgroundColorArgb = sourceTemplate.theme.backgroundColorArgb,
            titleColorArgb = sourceTemplate.theme.titleColorArgb,
            bodyColorArgb = sourceTemplate.theme.bodyColorArgb
        )

        val registered = UserPptTemplateStore.registerCustomTemplate(filesDir, record)
        assertEquals(1, registered.size)
        val loaded = UserPptTemplateStore.loadCustomTemplates(filesDir)
        assertEquals(1, loaded.size)
        val item = loaded.first()
        assertTrue(item.isCustom)
        assertEquals(PptTemplateCategory.MY_TEMPLATES, item.category)
        assertEquals("My Saved Deck", item.title)
        assertEquals(sourceTemplate.slideCount, item.slideCount)

        val found = PptTemplateCatalog.findById("custom_1", customTemplates = loaded)
        assertNotNull(found)

        val afterDelete = UserPptTemplateStore.deleteCustomTemplate(filesDir, "custom_1")
        assertTrue(afterDelete.isEmpty())
        assertFalse(storedFile.exists())
        assertTrue(UserPptTemplateStore.loadCustomTemplates(filesDir).isEmpty())
    }
}
