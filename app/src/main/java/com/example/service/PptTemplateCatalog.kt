package com.example.service

import com.example.model.PresentationThemeSpec
import com.example.model.PresentationThemes
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

enum class PptTemplateCategory(val label: String) {
    ALL("All"),
    PITCH_DECK("Pitch Deck"),
    BUSINESS("Business"),
    MINIMAL("Minimal"),
    CREATIVE("Creative"),
    PORTFOLIO("Portfolio"),
    EDUCATION("Education"),
    DATA_KPI("Data & KPI"),
    MY_TEMPLATES("My Templates")
}

data class PptTemplateSpec(
    val id: String,
    val title: String,
    val author: String,
    val category: PptTemplateCategory,
    val description: String,
    val slideCount: Int,
    val theme: PresentationThemeSpec,
    val previewSwatches: List<Int>,
    val isStarterQuickCard: Boolean = false,
    val isCustom: Boolean = false,
    val customFilePath: String? = null,
    val createdAtMs: Long = 0L
)

@Serializable
data class CustomPptTemplateRecord(
    val id: String,
    val title: String,
    val slideCount: Int,
    val filePath: String,
    val primaryColorArgb: Int,
    val accentColorArgb: Int,
    val backgroundColorArgb: Int,
    val titleColorArgb: Int,
    val bodyColorArgb: Int,
    val titleFontFamily: String = "Sans",
    val bodyFontFamily: String = "Sans",
    val createdAtMs: Long = System.currentTimeMillis()
)

object PptTemplateCatalog {

    val starterThemes: List<PptTemplateSpec> = listOf(
        PptTemplateSpec(
            id = "starter_white",
            title = "White",
            author = "Paperly Core",
            category = PptTemplateCategory.MINIMAL,
            description = "Clean crisp white canvas ready for everyday slides.",
            slideCount = 1,
            theme = PresentationThemes.DEFAULT,
            previewSwatches = listOf(0xFFFFFFFF.toInt(), 0xFF1E3A8A.toInt(), 0xFFC4501B.toInt(), 0xFF111827.toInt()),
            isStarterQuickCard = true
        ),
        PptTemplateSpec(
            id = "starter_charcoal",
            title = "Charcoal",
            author = "Paperly Core",
            category = PptTemplateCategory.MINIMAL,
            description = "Deep charcoal canvas with crisp light typography.",
            slideCount = 1,
            theme = PresentationThemeSpec(
                id = "charcoal_dark",
                name = "Charcoal",
                primaryColorArgb = 0xFF60A5FA.toInt(),
                accentColorArgb = 0xFF38BDF8.toInt(),
                backgroundColorArgb = 0xFF16181D.toInt(),
                titleColorArgb = 0xFFF8FAFC.toInt(),
                bodyColorArgb = 0xFFCBD5E1.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFF16181D.toInt(), 0xFF60A5FA.toInt(), 0xFF38BDF8.toInt(), 0xFFF8FAFC.toInt()),
            isStarterQuickCard = true
        ),
        PptTemplateSpec(
            id = "starter_sunset",
            title = "Sunset",
            author = "Paperly Core",
            category = PptTemplateCategory.CREATIVE,
            description = "Warm burnt-amber canvas with luminous ivory typography.",
            slideCount = 1,
            theme = PresentationThemeSpec(
                id = "sunset_canvas",
                name = "Sunset",
                primaryColorArgb = 0xFFFFB703.toInt(),
                accentColorArgb = 0xFFFB8500.toInt(),
                backgroundColorArgb = 0xFFB84314.toInt(),
                titleColorArgb = 0xFFFFFFFF.toInt(),
                bodyColorArgb = 0xFFFFEDD5.toInt(),
                titleFontFamily = "Georgia",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFFB84314.toInt(), 0xFFFFB703.toInt(), 0xFFFFEDD5.toInt(), 0xFFFFFFFF.toInt()),
            isStarterQuickCard = true
        ),
        PptTemplateSpec(
            id = "starter_emerald",
            title = "Emerald",
            author = "Paperly Core",
            category = PptTemplateCategory.BUSINESS,
            description = "Deep forest green editorial theme for sustainability and strategy.",
            slideCount = 1,
            theme = PresentationThemeSpec(
                id = "emerald_pine",
                name = "Emerald",
                primaryColorArgb = 0xFF34D399.toInt(),
                accentColorArgb = 0xFF10B981.toInt(),
                backgroundColorArgb = 0xFF0A2E23.toInt(),
                titleColorArgb = 0xFFECFDF5.toInt(),
                bodyColorArgb = 0xFFA7F3D0.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFF0A2E23.toInt(), 0xFF34D399.toInt(), 0xFFECFDF5.toInt(), 0xFFA7F3D0.toInt()),
            isStarterQuickCard = true
        ),
        PptTemplateSpec(
            id = "starter_blueprint",
            title = "Blueprint",
            author = "Paperly Core",
            category = PptTemplateCategory.BUSINESS,
            description = "Architectural cobalt blueprint canvas for specs and technical decks.",
            slideCount = 1,
            theme = PresentationThemeSpec(
                id = "cobalt_blueprint",
                name = "Blueprint",
                primaryColorArgb = 0xFF38BDF8.toInt(),
                accentColorArgb = 0xFF7DD3FC.toInt(),
                backgroundColorArgb = 0xFF0C2D57.toInt(),
                titleColorArgb = 0xFFF0F9FF.toInt(),
                bodyColorArgb = 0xFFBAE6FD.toInt(),
                titleFontFamily = "Calibri",
                bodyFontFamily = "Calibri"
            ),
            previewSwatches = listOf(0xFF0C2D57.toInt(), 0xFF38BDF8.toInt(), 0xFFF0F9FF.toInt(), 0xFFBAE6FD.toInt()),
            isStarterQuickCard = true
        )
    )

    val galleryTemplates: List<PptTemplateSpec> = listOf(
        PptTemplateSpec(
            id = "tpl_civic_geometry",
            title = "Civic Geometry",
            author = "By Paperly Studio",
            category = PptTemplateCategory.MINIMAL,
            description = "Crisp sky-blue geometric blocks with bold navy headlines, agenda grid, KPI strip, and roadmap.",
            slideCount = 6,
            theme = PresentationThemeSpec(
                id = "civic_geometry",
                name = "Civic Geometry",
                primaryColorArgb = 0xFF2B6CB0.toInt(),
                accentColorArgb = 0xFF63B3ED.toInt(),
                backgroundColorArgb = 0xFFEBF4FF.toInt(),
                titleColorArgb = 0xFF0F2942.toInt(),
                bodyColorArgb = 0xFF2D4A68.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFFEBF4FF.toInt(), 0xFF2B6CB0.toInt(), 0xFF63B3ED.toInt(), 0xFF0F2942.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_agritech_pitch",
            title = "AgriTech Pitch Deck",
            author = "By Fieldcraft Design",
            category = PptTemplateCategory.PITCH_DECK,
            description = "Horizon blue & meadow green pitch deck with problem/solution framing, market sizing, and traction table.",
            slideCount = 7,
            theme = PresentationThemeSpec(
                id = "agritech_pitch",
                name = "AgriTech",
                primaryColorArgb = 0xFF0284C7.toInt(),
                accentColorArgb = 0xFF16A34A.toInt(),
                backgroundColorArgb = 0xFFF4FBF7.toInt(),
                titleColorArgb = 0xFF0B253A.toInt(),
                bodyColorArgb = 0xFF334155.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFF0284C7.toInt(), 0xFF16A34A.toInt(), 0xFFF4FBF7.toInt(), 0xFF0B253A.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_apps_software_gradient",
            title = "Apps Software Gradient",
            author = "By Deck Supply",
            category = PptTemplateCategory.CREATIVE,
            description = "Modern obsidian dark deck with glowing cyan-violet cards, live SaaS metrics, and product launch slides.",
            slideCount = 7,
            theme = PresentationThemeSpec(
                id = "apps_gradient",
                name = "Apps Gradient",
                primaryColorArgb = 0xFF38BDF8.toInt(),
                accentColorArgb = 0xFFA855F7.toInt(),
                backgroundColorArgb = 0xFF090D16.toInt(),
                titleColorArgb = 0xFFF8FAFC.toInt(),
                bodyColorArgb = 0xFFCBD5E1.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFF090D16.toInt(), 0xFF38BDF8.toInt(), 0xFFA855F7.toInt(), 0xFFF8FAFC.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_architectural_mood",
            title = "Architectural Mood",
            author = "By Atelier Mono",
            category = PptTemplateCategory.PORTFOLIO,
            description = "Minimalist warm alabaster & slate editorial layout crafted for design studios, spatial briefs, and portfolios.",
            slideCount = 6,
            theme = PresentationThemeSpec(
                id = "architectural_mood",
                name = "Architectural Mood",
                primaryColorArgb = 0xFF475569.toInt(),
                accentColorArgb = 0xFFD97706.toInt(),
                backgroundColorArgb = 0xFFF7F5F0.toInt(),
                titleColorArgb = 0xFF1E293B.toInt(),
                bodyColorArgb = 0xFF475569.toInt(),
                titleFontFamily = "Georgia",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFFF7F5F0.toInt(), 0xFF1E293B.toInt(), 0xFFD97706.toInt(), 0xFF64748B.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_blurry_gradient",
            title = "Blurry Gradient Deck",
            author = "By Aurora Studio",
            category = PptTemplateCategory.CREATIVE,
            description = "Warm sunset coral-to-indigo layered gradient cards with crisp modern contrast and versatile multipurpose slides.",
            slideCount = 6,
            theme = PresentationThemeSpec(
                id = "blurry_gradient",
                name = "Blurry Gradient",
                primaryColorArgb = 0xFFEC4899.toInt(),
                accentColorArgb = 0xFFF97316.toInt(),
                backgroundColorArgb = 0xFF131126.toInt(),
                titleColorArgb = 0xFFFFFFFF.toInt(),
                bodyColorArgb = 0xFFE2E8F0.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFF131126.toInt(), 0xFFF97316.toInt(), 0xFFEC4899.toInt(), 0xFF6366F1.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_brand_guidelines",
            title = "Brand Guidelines",
            author = "By System Craft",
            category = PptTemplateCategory.BUSINESS,
            description = "Deep olive & electric lime identity book covering logo spacing, color tokens, typography scale, and tone rules.",
            slideCount = 6,
            theme = PresentationThemeSpec(
                id = "brand_guidelines",
                name = "Brand Guidelines",
                primaryColorArgb = 0xFF84CC16.toInt(),
                accentColorArgb = 0xFF4D7C0F.toInt(),
                backgroundColorArgb = 0xFF1A280A.toInt(),
                titleColorArgb = 0xFFF7FEE7.toInt(),
                bodyColorArgb = 0xFFD9F99D.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFF1A280A.toInt(), 0xFF84CC16.toInt(), 0xFFF7FEE7.toInt(), 0xFF4D7C0F.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_startup_pitch_meridian",
            title = "Startup Pitch — Meridian",
            author = "By Sid Ventures",
            category = PptTemplateCategory.PITCH_DECK,
            description = "Investor-grade midnight blue deck with headline metric callouts, TAM/SAM/SOM breakdown, and funding ask.",
            slideCount = 8,
            theme = PresentationThemeSpec(
                id = "meridian_pitch",
                name = "Meridian",
                primaryColorArgb = 0xFF3B82F6.toInt(),
                accentColorArgb = 0xFF22D3EE.toInt(),
                backgroundColorArgb = 0xFF06163A.toInt(),
                titleColorArgb = 0xFFFFFFFF.toInt(),
                bodyColorArgb = 0xFFBFDBFE.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFF06163A.toInt(), 0xFF3B82F6.toInt(), 0xFF22D3EE.toInt(), 0xFFFFFFFF.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_startup_strategy",
            title = "Startup Strategy",
            author = "By Deck Supply",
            category = PptTemplateCategory.PITCH_DECK,
            description = "High-contrast flame vermilion & ivory strategy deck built for GTM execution plans and quarterly OKRs.",
            slideCount = 6,
            theme = PresentationThemeSpec(
                id = "startup_strategy",
                name = "Startup Strategy",
                primaryColorArgb = 0xFFEA580C.toInt(),
                accentColorArgb = 0xFF1E293B.toInt(),
                backgroundColorArgb = 0xFFFFF8F5.toInt(),
                titleColorArgb = 0xFF1C1917.toInt(),
                bodyColorArgb = 0xFF44403C.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFFEA580C.toInt(), 0xFFFFF8F5.toInt(), 0xFF1C1917.toInt(), 0xFFFDBA74.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_creative_brief",
            title = "Creative Brief.",
            author = "By Slidekit",
            category = PptTemplateCategory.CREATIVE,
            description = "Bold cobalt-violet studio brief featuring editorial serif titles, project scope, and deliverables timeline.",
            slideCount = 5,
            theme = PresentationThemeSpec(
                id = "creative_brief",
                name = "Creative Brief",
                primaryColorArgb = 0xFF4F46E5.toInt(),
                accentColorArgb = 0xFF06B6D4.toInt(),
                backgroundColorArgb = 0xFF0F102B.toInt(),
                titleColorArgb = 0xFFFFFFFF.toInt(),
                bodyColorArgb = 0xFFC7D2FE.toInt(),
                titleFontFamily = "Georgia",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFF0F102B.toInt(), 0xFF4F46E5.toInt(), 0xFF06B6D4.toInt(), 0xFFFFFFFF.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_clean_green",
            title = "Clean Green Theme",
            author = "By Paperly Studio",
            category = PptTemplateCategory.BUSINESS,
            description = "Organic deep forest green & ivory business presentation suited for sustainability reports and executive briefs.",
            slideCount = 6,
            theme = PresentationThemeSpec(
                id = "clean_green",
                name = "Clean Green",
                primaryColorArgb = 0xFF15803D.toInt(),
                accentColorArgb = 0xFF86EFAC.toInt(),
                backgroundColorArgb = 0xFF123020.toInt(),
                titleColorArgb = 0xFFF0FDF4.toInt(),
                bodyColorArgb = 0xFFBBF7D0.toInt(),
                titleFontFamily = "Georgia",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFF123020.toInt(), 0xFF15803D.toInt(), 0xFF86EFAC.toInt(), 0xFFF0FDF4.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_coastal_keepsake",
            title = "Coastal Keepsake",
            author = "By Paperly Studio",
            category = PptTemplateCategory.PORTFOLIO,
            description = "Warm espresso & golden sand editorial storytelling deck with visual gallery placeholders and journey timeline.",
            slideCount = 5,
            theme = PresentationThemeSpec(
                id = "coastal_keepsake",
                name = "Coastal Keepsake",
                primaryColorArgb = 0xFFD97706.toInt(),
                accentColorArgb = 0xFFF59E0B.toInt(),
                backgroundColorArgb = 0xFF3E2412.toInt(),
                titleColorArgb = 0xFFFEF3C7.toInt(),
                bodyColorArgb = 0xFFFDE68A.toInt(),
                titleFontFamily = "Georgia",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFF3E2412.toInt(), 0xFFD97706.toInt(), 0xFFFEF3C7.toInt(), 0xFFF59E0B.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_colorblock_modern",
            title = "Colorblock Modern",
            author = "By Bauhaus Grid",
            category = PptTemplateCategory.MINIMAL,
            description = "Structured moss-olive & parchment geometric colorblocks for clean product reviews and workshop decks.",
            slideCount = 6,
            theme = PresentationThemeSpec(
                id = "colorblock_modern",
                name = "Colorblock Modern",
                primaryColorArgb = 0xFF6B7028.toInt(),
                accentColorArgb = 0xFFC4501B.toInt(),
                backgroundColorArgb = 0xFFFBF9F3.toInt(),
                titleColorArgb = 0xFF1F2414.toInt(),
                bodyColorArgb = 0xFF424632.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFFFBF9F3.toInt(), 0xFF6B7028.toInt(), 0xFFC4501B.toInt(), 0xFF1F2414.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_modernist_signal",
            title = "Modernist Signal",
            author = "By Signal Foundry",
            category = PptTemplateCategory.CREATIVE,
            description = "Swiss-modernist vermilion red cover paired with bold clean grids for product launches and keynote talks.",
            slideCount = 6,
            theme = PresentationThemeSpec(
                id = "modernist_signal",
                name = "Modernist Signal",
                primaryColorArgb = 0xFFE63919.toInt(),
                accentColorArgb = 0xFF111827.toInt(),
                backgroundColorArgb = 0xFFFAFAFA.toInt(),
                titleColorArgb = 0xFF111827.toInt(),
                bodyColorArgb = 0xFF374151.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFFE63919.toInt(), 0xFFFAFAFA.toInt(), 0xFF111827.toInt(), 0xFF374151.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_monochrome_abstract",
            title = "Monochrome Abstract",
            author = "By Noir Press",
            category = PptTemplateCategory.MINIMAL,
            description = "Stark black-and-alabaster brutalist typography deck with crisp tabular precision and high-impact quote slides.",
            slideCount = 6,
            theme = PresentationThemeSpec(
                id = "monochrome_abstract",
                name = "Monochrome Abstract",
                primaryColorArgb = 0xFF111111.toInt(),
                accentColorArgb = 0xFF52525B.toInt(),
                backgroundColorArgb = 0xFFF4F4F5.toInt(),
                titleColorArgb = 0xFF09090B.toInt(),
                bodyColorArgb = 0xFF27272A.toInt(),
                titleFontFamily = "Sans",
                bodyFontFamily = "Sans"
            ),
            previewSwatches = listOf(0xFFF4F4F5.toInt(), 0xFF09090B.toInt(), 0xFF52525B.toInt(), 0xFFFFFFFF.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_academic_research",
            title = "Academic Thesis & Seminar",
            author = "By Campus Press",
            category = PptTemplateCategory.EDUCATION,
            description = "Structured university seminar & thesis defense deck covering abstract, methodology, findings table, and citations.",
            slideCount = 7,
            theme = PresentationThemeSpec(
                id = "academic_teal",
                name = "Academic Teal",
                primaryColorArgb = 0xFF0F766E.toInt(),
                accentColorArgb = 0xFF0284C7.toInt(),
                backgroundColorArgb = 0xFFF8FAFC.toInt(),
                titleColorArgb = 0xFF0F172A.toInt(),
                bodyColorArgb = 0xFF334155.toInt(),
                titleFontFamily = "Georgia",
                bodyFontFamily = "Calibri"
            ),
            previewSwatches = listOf(0xFFF8FAFC.toInt(), 0xFF0F766E.toInt(), 0xFF0284C7.toInt(), 0xFF0F172A.toInt())
        ),
        PptTemplateSpec(
            id = "tpl_quarterly_kpi_review",
            title = "Quarterly KPI Review",
            author = "By Ledger Ops",
            category = PptTemplateCategory.DATA_KPI,
            description = "Executive quarterly performance review featuring 4-card KPI dashboard, comparison columns, and regional revenue table.",
            slideCount = 6,
            theme = PresentationThemeSpec(
                id = "quarterly_kpi",
                name = "Quarterly KPI",
                primaryColorArgb = 0xFF1D4ED8.toInt(),
                accentColorArgb = 0xFFF59E0B.toInt(),
                backgroundColorArgb = 0xFFFFFFFF.toInt(),
                titleColorArgb = 0xFF0F172A.toInt(),
                bodyColorArgb = 0xFF334155.toInt(),
                titleFontFamily = "Calibri",
                bodyFontFamily = "Calibri"
            ),
            previewSwatches = listOf(0xFFFFFFFF.toInt(), 0xFF1D4ED8.toInt(), 0xFFF59E0B.toInt(), 0xFF0F172A.toInt())
        )
    )

    val allBuiltInTemplates: List<PptTemplateSpec> = starterThemes + galleryTemplates

    fun findById(id: String, customTemplates: List<PptTemplateSpec> = emptyList()): PptTemplateSpec? {
        return customTemplates.firstOrNull { it.id == id }
            ?: allBuiltInTemplates.firstOrNull { it.id == id }
    }

    fun filterTemplates(
        templates: List<PptTemplateSpec>,
        category: PptTemplateCategory,
        query: String
    ): List<PptTemplateSpec> {
        val q = query.trim().lowercase()
        return templates.filter { tpl ->
            val matchesCat = when (category) {
                PptTemplateCategory.ALL -> true
                PptTemplateCategory.MY_TEMPLATES -> tpl.isCustom
                else -> tpl.category == category
            }
            val matchesQuery = q.isEmpty() ||
                tpl.title.lowercase().contains(q) ||
                tpl.author.lowercase().contains(q) ||
                tpl.description.lowercase().contains(q) ||
                tpl.category.label.lowercase().contains(q)
            matchesCat && matchesQuery
        }
    }
}

object UserPptTemplateStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun templatesDir(filesDir: File): File = File(filesDir, "user_ppt_templates").apply {
        if (!exists()) mkdirs()
    }

    private fun indexFile(filesDir: File): File = File(templatesDir(filesDir), "templates_index.json")

    fun loadCustomTemplates(filesDir: File): List<PptTemplateSpec> {
        val idxFile = indexFile(filesDir)
        if (!idxFile.exists()) return emptyList()
        val records = runCatching {
            json.decodeFromString<List<CustomPptTemplateRecord>>(idxFile.readText())
        }.getOrDefault(emptyList())

        val valid = records.filter { rec ->
            val f = File(rec.filePath)
            f.exists() && f.length() > 0L
        }
        if (valid.size != records.size) {
            saveRecords(filesDir, valid)
        }
        return valid.map { rec -> rec.toSpec() }
    }

    fun registerCustomTemplate(
        filesDir: File,
        record: CustomPptTemplateRecord
    ): List<PptTemplateSpec> {
        val existing = loadRecords(filesDir).filterNot { it.id == record.id }
        val updated = listOf(record) + existing
        saveRecords(filesDir, updated)
        return updated.map { it.toSpec() }
    }

    fun deleteCustomTemplate(filesDir: File, templateId: String): List<PptTemplateSpec> {
        val records = loadRecords(filesDir)
        val removed = records.firstOrNull { it.id == templateId }
        if (removed != null) {
            runCatching { File(removed.filePath).delete() }
        }
        val remaining = records.filterNot { it.id == templateId }
        saveRecords(filesDir, remaining)
        return remaining.map { it.toSpec() }
    }

    private fun loadRecords(filesDir: File): List<CustomPptTemplateRecord> {
        val idxFile = indexFile(filesDir)
        if (!idxFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<CustomPptTemplateRecord>>(idxFile.readText())
        }.getOrDefault(emptyList())
    }

    private fun saveRecords(filesDir: File, records: List<CustomPptTemplateRecord>) {
        runCatching {
            indexFile(filesDir).writeText(json.encodeToString(records))
        }
    }

    private fun CustomPptTemplateRecord.toSpec(): PptTemplateSpec {
        val theme = PresentationThemeSpec(
            id = "custom_$id",
            name = title,
            primaryColorArgb = primaryColorArgb,
            accentColorArgb = accentColorArgb,
            backgroundColorArgb = backgroundColorArgb,
            titleColorArgb = titleColorArgb,
            bodyColorArgb = bodyColorArgb,
            titleFontFamily = titleFontFamily,
            bodyFontFamily = bodyFontFamily
        )
        return PptTemplateSpec(
            id = id,
            title = title,
            author = "Imported by you",
            category = PptTemplateCategory.MY_TEMPLATES,
            description = "Custom PowerPoint template imported from your device (${slideCount} slide${if (slideCount == 1) "" else "s"}).",
            slideCount = slideCount.coerceAtLeast(1),
            theme = theme,
            previewSwatches = listOf(backgroundColorArgb, primaryColorArgb, accentColorArgb, titleColorArgb),
            isCustom = true,
            customFilePath = filePath,
            createdAtMs = createdAtMs
        )
    }
}
