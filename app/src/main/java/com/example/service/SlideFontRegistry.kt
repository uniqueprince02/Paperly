package com.example.service

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.util.concurrent.ConcurrentHashMap

data class PresentationFontMeta(
    val id: String,
    val displayName: String,
    val category: String,
    val resId: Int? // null means built-in system family
)

/**
 * Central font catalog and Typeface cache shared between Jetpack Compose UI ([PresentationFonts])
 * and off-screen [SlideBitmapRenderer]. Safe to call in pure JVM unit tests without a Context.
 */
object SlideFontRegistry {

    val CATALOG: List<PresentationFontMeta> = listOf(
        PresentationFontMeta("Sans", "Sans", "Clean", null),
        PresentationFontMeta("Calibri", "Calibri", "Clean", null),
        PresentationFontMeta("Inter", "Inter", "Modern", R.font.inter),
        PresentationFontMeta("Poppins", "Poppins", "Geometric", R.font.poppins),
        PresentationFontMeta("Montserrat", "Montserrat", "Display", R.font.montserrat),
        PresentationFontMeta("Plus Jakarta Sans", "Jakarta Sans", "Editorial", R.font.plus_jakarta_sans),
        PresentationFontMeta("Oswald", "Oswald", "Condensed", R.font.oswald),
        PresentationFontMeta("Bebas Neue", "Bebas Neue", "Headline", R.font.bebas_neue),
        PresentationFontMeta("Playfair Display", "Playfair", "Serif", R.font.playfair_display),
        PresentationFontMeta("Lora", "Lora", "Serif", R.font.lora),
        PresentationFontMeta("Fraunces", "Fraunces", "Editorial", R.font.fraunces),
        PresentationFontMeta("Georgia", "Georgia", "Classic", null),
        PresentationFontMeta("Pacifico", "Pacifico", "Script", R.font.pacifico),
        PresentationFontMeta("Dancing Script", "Dancing Script", "Handwritten", R.font.dancing_script),
        PresentationFontMeta("JetBrains Mono", "JetBrains Mono", "Mono", R.font.jetbrains_mono)
    )

    @Volatile
    private var appContext: Context? = null

    private val baseTypefaceCache = ConcurrentHashMap<String, Typeface>()

    fun init(context: Context) {
        appContext = context.applicationContext
        baseTypefaceCache.clear()
    }

    fun resolveTypeface(fontFamilyName: String, bold: Boolean, italic: Boolean): Typeface {
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val key = fontFamilyName.trim()
        val matchedMeta = CATALOG.firstOrNull {
            it.id.equals(key, ignoreCase = true) || it.displayName.equals(key, ignoreCase = true)
        }

        val base: Typeface = when {
            matchedMeta?.resId != null -> {
                baseTypefaceCache.getOrPut(matchedMeta.id.lowercase()) {
                    val ctx = appContext
                    if (ctx != null) {
                        runCatching { ResourcesCompat.getFont(ctx, matchedMeta.resId) }.getOrNull()
                            ?: fallbackBaseTypeface(key)
                    } else {
                        fallbackBaseTypeface(key)
                    }
                }
            }
            key.contains("black", ignoreCase = true) ||
                key.contains("heavy", ignoreCase = true) ||
                key.contains("impact", ignoreCase = true) -> {
                return Typeface.create("sans-serif-black", if (italic) Typeface.ITALIC else Typeface.NORMAL)
            }
            else -> fallbackBaseTypeface(key)
        }

        return Typeface.create(base, style)
    }

    private fun fallbackBaseTypeface(name: String): Typeface {
        return when {
            name.contains("mono", ignoreCase = true) ||
                name.contains("courier", ignoreCase = true) ||
                name.contains("code", ignoreCase = true) ||
                name.contains("consolas", ignoreCase = true) -> Typeface.MONOSPACE

            name.contains("georgia", ignoreCase = true) ||
                name.contains("times", ignoreCase = true) ||
                name.contains("cambria", ignoreCase = true) ||
                name.contains("garamond", ignoreCase = true) ||
                name.contains("playfair", ignoreCase = true) ||
                name.contains("lora", ignoreCase = true) ||
                name.contains("fraunces", ignoreCase = true) ||
                (name.contains("serif", ignoreCase = true) && !name.contains("sans", ignoreCase = true)) -> Typeface.SERIF

            else -> Typeface.SANS_SERIF
        }
    }
}
