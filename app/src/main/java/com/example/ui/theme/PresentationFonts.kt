package com.example.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.R
import com.example.service.PresentationFontMeta
import com.example.service.SlideFontRegistry

data class PresentationFontOption(
    val id: String,
    val displayName: String,
    val category: String,
    val composeFontFamily: FontFamily
)

object PresentationFonts {
    private val fontCache = HashMap<String, FontFamily>()

    fun composeFamilyFor(fontName: String?): FontFamily {
        val normalized = fontName?.trim().orEmpty()
        if (normalized.isEmpty()) return FontFamily.SansSerif
        fontCache[normalized.lowercase()]?.let { return it }

        val meta = SlideFontRegistry.CATALOG.firstOrNull {
            it.id.equals(normalized, ignoreCase = true) ||
                it.displayName.equals(normalized, ignoreCase = true)
        }
        val resolved = when {
            meta?.resId != null -> FontFamily(Font(meta.resId, FontWeight.Normal))
            normalized.contains("mono", ignoreCase = true) ||
                normalized.contains("courier", ignoreCase = true) -> FontFamily.Monospace
            normalized.contains("georgia", ignoreCase = true) ||
                normalized.contains("times", ignoreCase = true) ||
                (normalized.contains("serif", ignoreCase = true) && !normalized.contains("sans", ignoreCase = true)) -> FontFamily.Serif
            else -> FontFamily.SansSerif
        }
        fontCache[normalized.lowercase()] = resolved
        return resolved
    }

    val options: List<PresentationFontOption> by lazy {
        SlideFontRegistry.CATALOG.map { meta: PresentationFontMeta ->
            PresentationFontOption(
                id = meta.id,
                displayName = meta.displayName,
                category = meta.category,
                composeFontFamily = composeFamilyFor(meta.id)
            )
        }
    }
}
