package com.example.service

import com.example.model.DeviceDocumentItem
import com.example.model.DocType
import com.example.model.DocumentFilterCategory

data class FileTypeGroupRule(
    val category: DocumentFilterCategory,
    val extensions: Set<String>,
    val docTypes: Set<DocType>
)

data class FilterChipSpec(
    val category: DocumentFilterCategory,
    val label: String,
    val totalCount: Int,
    val searchMatchCount: Int,
    val isDimmed: Boolean
)

data class DynamicFilterBarState(
    val chips: List<FilterChipSpec>,
    val visible: Boolean,
    val effectiveCategory: DocumentFilterCategory
)

object DocumentFilterEngine {

    /**
     * Single source of truth for grouping device document extensions into Home filter chips.
     * Order here dictates the exact display order after "All" and "Starred".
     */
    val FILE_TYPE_GROUPS: List<FileTypeGroupRule> = listOf(
        FileTypeGroupRule(
            category = DocumentFilterCategory.PDF,
            extensions = setOf("pdf"),
            docTypes = setOf(DocType.PDF)
        ),
        FileTypeGroupRule(
            category = DocumentFilterCategory.DOCX,
            extensions = setOf("docx", "doc"),
            docTypes = setOf(DocType.DOCX)
        ),
        FileTypeGroupRule(
            category = DocumentFilterCategory.SHEETS,
            extensions = setOf("xlsx", "xls", "csv"),
            docTypes = setOf(DocType.XLSX, DocType.CSV)
        ),
        FileTypeGroupRule(
            category = DocumentFilterCategory.SLIDES,
            extensions = setOf("ppt", "pptx"),
            docTypes = setOf(DocType.PPTX)
        ),
        FileTypeGroupRule(
            category = DocumentFilterCategory.TEXT,
            extensions = setOf("txt", "md", "markdown", "log"),
            docTypes = setOf(DocType.TXT, DocType.MD)
        ),
        FileTypeGroupRule(
            category = DocumentFilterCategory.JSON,
            extensions = setOf("json"),
            docTypes = setOf(DocType.JSON)
        ),
        FileTypeGroupRule(
            category = DocumentFilterCategory.HTML,
            extensions = setOf("html", "htm"),
            docTypes = setOf(DocType.HTML)
        )
    )

    private val extensionToCategory: Map<String, DocumentFilterCategory> = buildMap {
        for (rule in FILE_TYPE_GROUPS) {
            for (ext in rule.extensions) {
                put(ext, rule.category)
            }
        }
    }

    private val docTypeToCategory: Map<DocType, DocumentFilterCategory> = buildMap {
        for (rule in FILE_TYPE_GROUPS) {
            for (type in rule.docTypes) {
                put(type, rule.category)
            }
        }
    }

    fun classifyDocumentCategory(doc: DeviceDocumentItem): DocumentFilterCategory {
        val ext = doc.name.substringAfterLast('.', "").lowercase()
        if (ext.isNotEmpty()) {
            extensionToCategory[ext]?.let { return it }
        }
        return docTypeToCategory[doc.docType] ?: DocumentFilterCategory.OTHER
    }

    fun matchesSearchQuery(doc: DeviceDocumentItem, query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true
        return doc.name.contains(trimmed, ignoreCase = true) ||
            doc.folderName.contains(trimmed, ignoreCase = true)
    }

    fun matchesCategory(
        doc: DeviceDocumentItem,
        category: DocumentFilterCategory,
        favoriteIds: Set<String>
    ): Boolean {
        return when (category) {
            DocumentFilterCategory.ALL -> true
            DocumentFilterCategory.STARRED -> doc.id in favoriteIds
            else -> classifyDocumentCategory(doc) == category
        }
    }

    /**
     * Single-pass O(N) calculation of visible filter chips, total & search-filtered counts,
     * dimmed search state, bar visibility, and safe fallback category.
     */
    fun computeDynamicFilterState(
        docs: List<DeviceDocumentItem>,
        favoriteIds: Set<String>,
        searchQuery: String,
        selectedCategory: DocumentFilterCategory
    ): DynamicFilterBarState {
        val queryTrimmed = searchQuery.trim()
        val hasQuery = queryTrimmed.isNotEmpty()

        val categories = DocumentFilterCategory.entries
        val totalCounts = IntArray(categories.size)
        val searchCounts = IntArray(categories.size)

        var starredTotal = 0
        var starredSearch = 0
        var allSearch = 0

        for (doc in docs) {
            val queryMatched = !hasQuery || matchesSearchQuery(doc, queryTrimmed)
            if (queryMatched) allSearch++

            val cat = classifyDocumentCategory(doc)
            val ord = cat.ordinal
            totalCounts[ord]++
            if (queryMatched) searchCounts[ord]++

            if (doc.id in favoriteIds) {
                starredTotal++
                if (queryMatched) starredSearch++
            }
        }

        val chips = ArrayList<FilterChipSpec>(categories.size)
        chips.add(
            FilterChipSpec(
                category = DocumentFilterCategory.ALL,
                label = DocumentFilterCategory.ALL.label,
                totalCount = docs.size,
                searchMatchCount = allSearch,
                isDimmed = false
            )
        )

        if (starredTotal > 0) {
            chips.add(
                FilterChipSpec(
                    category = DocumentFilterCategory.STARRED,
                    label = DocumentFilterCategory.STARRED.label,
                    totalCount = starredTotal,
                    searchMatchCount = starredSearch,
                    isDimmed = hasQuery && starredSearch == 0
                )
            )
        }

        val orderedTypeCategories = listOf(
            DocumentFilterCategory.PDF,
            DocumentFilterCategory.DOCX,
            DocumentFilterCategory.SHEETS,
            DocumentFilterCategory.SLIDES,
            DocumentFilterCategory.TEXT,
            DocumentFilterCategory.JSON,
            DocumentFilterCategory.HTML,
            DocumentFilterCategory.OTHER
        )

        var nonZeroTypeGroups = 0
        for (cat in orderedTypeCategories) {
            val total = totalCounts[cat.ordinal]
            if (total > 0) {
                nonZeroTypeGroups++
                val searchMatch = searchCounts[cat.ordinal]
                chips.add(
                    FilterChipSpec(
                        category = cat,
                        label = cat.label,
                        totalCount = total,
                        searchMatchCount = searchMatch,
                        isDimmed = hasQuery && searchMatch == 0
                    )
                )
            }
        }

        // Hide the chip strip when there's nothing meaningful to filter
        // (0 docs -> only All, or only 1 document type present and 0 starred docs).
        val visible = docs.isNotEmpty() && (nonZeroTypeGroups > 1 || starredTotal > 0)

        val effectiveCategory = if (!visible) {
            DocumentFilterCategory.ALL
        } else if (selectedCategory == DocumentFilterCategory.ALL) {
            DocumentFilterCategory.ALL
        } else {
            val hasSelectedChip = chips.any { it.category == selectedCategory && it.totalCount > 0 }
            if (hasSelectedChip) selectedCategory else DocumentFilterCategory.ALL
        }

        return DynamicFilterBarState(
            chips = chips,
            visible = visible,
            effectiveCategory = effectiveCategory
        )
    }

    fun resolveSafeSelectedCategory(
        docs: List<DeviceDocumentItem>,
        favoriteIds: Set<String>,
        candidate: DocumentFilterCategory
    ): DocumentFilterCategory {
        if (candidate == DocumentFilterCategory.ALL) return DocumentFilterCategory.ALL
        return computeDynamicFilterState(
            docs = docs,
            favoriteIds = favoriteIds,
            searchQuery = "",
            selectedCategory = candidate
        ).effectiveCategory
    }
}
