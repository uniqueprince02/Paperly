package com.example.ui.components

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import kotlin.math.pow
import kotlin.math.roundToInt

val PaperlyUpdateDotOrange = Color(0xFFC4501B)

/**
 * Resolved colours for Paperly's update notification indicators:
 * - Home "New update" speech bubble (container gradient, border, primary-tinted glow, text, small dot)
 * - Notification dot on the Home Settings gear (filled primary + 2 dp ring in surface colour)
 * - "New" pill and accents inside the Settings > App Updates card
 */
data class UpdatePalette(
    val isDynamic: Boolean,
    val usedSurfaceContrastFallback: Boolean,
    val dotColor: Color,
    val dotRingColor: Color,
    val bubbleContainerTop: Color,
    val bubbleContainerBottom: Color,
    val bubbleSolidContainer: Color,
    val bubbleContentColor: Color,
    val bubbleSmallDotColor: Color,
    val bubbleBorderTop: Color,
    val bubbleBorderBottom: Color,
    val bubbleGlowColor: Color,
    val bubbleShadowColor: Color,
    val pillContainerColor: Color,
    val pillBorderColor: Color,
    val pillContentColor: Color,
    val cardAccent: Color,
    val cardOnAccent: Color
)

/**
 * Pure ARGB specification matching [UpdatePalette], used for JVM unit testing without Compose UI.
 */
data class UpdatePaletteArgbSpec(
    val isDynamic: Boolean,
    val usedSurfaceContrastFallback: Boolean,
    val dotArgb: Int,
    val dotRingArgb: Int,
    val bubbleContainerTopArgb: Int,
    val bubbleContainerBottomArgb: Int,
    val bubbleSolidContainerArgb: Int,
    val bubbleContentArgb: Int,
    val bubbleSmallDotArgb: Int,
    val bubbleBorderTopArgb: Int,
    val bubbleBorderBottomArgb: Int,
    val bubbleGlowArgb: Int,
    val bubbleShadowArgb: Int,
    val pillContainerArgb: Int,
    val pillBorderArgb: Int,
    val pillContentArgb: Int,
    val cardAccentArgb: Int,
    val cardOnAccentArgb: Int
) {
    fun toComposePalette(): UpdatePalette = UpdatePalette(
        isDynamic = isDynamic,
        usedSurfaceContrastFallback = usedSurfaceContrastFallback,
        dotColor = Color(dotArgb),
        dotRingColor = Color(dotRingArgb),
        bubbleContainerTop = Color(bubbleContainerTopArgb),
        bubbleContainerBottom = Color(bubbleContainerBottomArgb),
        bubbleSolidContainer = Color(bubbleSolidContainerArgb),
        bubbleContentColor = Color(bubbleContentArgb),
        bubbleSmallDotColor = Color(bubbleSmallDotArgb),
        bubbleBorderTop = Color(bubbleBorderTopArgb),
        bubbleBorderBottom = Color(bubbleBorderBottomArgb),
        bubbleGlowColor = Color(bubbleGlowArgb),
        bubbleShadowColor = Color(bubbleShadowArgb),
        pillContainerColor = Color(pillContainerArgb),
        pillBorderColor = Color(pillBorderArgb),
        pillContentColor = Color(pillContentArgb),
        cardAccent = Color(cardAccentArgb),
        cardOnAccent = Color(cardOnAccentArgb)
    )
}

object UpdateColorContrast {

    const val MIN_TEXT_CONTRAST_RATIO = 4.5f

    fun relativeLuminance(argb: Int): Double {
        fun linearize(channel8Bit: Int): Double {
            val c = channel8Bit / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = linearize((argb ushr 16) and 0xFF)
        val g = linearize((argb ushr 8) and 0xFF)
        val b = linearize(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(fgArgb: Int, bgArgb: Int): Float {
        val opaqueFg = if (((fgArgb ushr 24) and 0xFF) < 0xFF) {
            compositeOver(fgArgb, bgArgb)
        } else {
            fgArgb
        }
        val opaqueBg = bgArgb or (0xFF shl 24)
        val l1 = relativeLuminance(opaqueFg)
        val l2 = relativeLuminance(opaqueBg)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return ((lighter + 0.05) / (darker + 0.05)).toFloat()
    }

    fun withAlpha(rgbOrArgb: Int, alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (rgbOrArgb and 0x00FFFFFF)
    }

    fun compositeOver(fgArgb: Int, bgArgb: Int): Int {
        val fgA = ((fgArgb ushr 24) and 0xFF) / 255f
        val invA = 1f - fgA
        val bgR = (bgArgb ushr 16) and 0xFF
        val bgG = (bgArgb ushr 8) and 0xFF
        val bgB = bgArgb and 0xFF
        val fgR = (fgArgb ushr 16) and 0xFF
        val fgG = (fgArgb ushr 8) and 0xFF
        val fgB = fgArgb and 0xFF
        val outR = (fgR * fgA + bgR * invA).roundToInt().coerceIn(0, 255)
        val outG = (fgG * fgA + bgG * invA).roundToInt().coerceIn(0, 255)
        val outB = (fgB * fgA + bgB * invA).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    fun blendRgb(baseArgb: Int, overlayArgb: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        val inv = 1f - t
        val r = (((baseArgb ushr 16) and 0xFF) * inv + ((overlayArgb ushr 16) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val g = (((baseArgb ushr 8) and 0xFF) * inv + ((overlayArgb ushr 8) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val b = ((baseArgb and 0xFF) * inv + (overlayArgb and 0xFF) * t).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun resolveUpdateColorsPure(
        isDark: Boolean,
        reduceTransparency: Boolean,
        supportsDynamicColor: Boolean,
        matchWallpaperColors: Boolean,
        dynamicPrimaryArgb: Int = 0,
        dynamicOnPrimaryArgb: Int = 0,
        dynamicSecondaryContainerArgb: Int = 0,
        dynamicOnSecondaryContainerArgb: Int = 0,
        dynamicSurfaceArgb: Int = 0,
        dynamicOnSurfaceArgb: Int = 0,
        dynamicSurfaceContainerHighArgb: Int = 0,
        hostSurfaceArgb: Int = if (isDark) 0xFF12100E.toInt() else 0xFFFAF7F4.toInt()
    ): UpdatePaletteArgbSpec {
        if (!supportsDynamicColor || !matchWallpaperColors) {
            return resolvePaperlyFallbackSpec(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                hostSurfaceArgb = hostSurfaceArgb
            )
        }

        val topAlpha = if (reduceTransparency) 1.0f else 0.91f
        val bottomAlpha = if (reduceTransparency) 1.0f else 0.86f
        val bubbleTopCandidate = withAlpha(dynamicSecondaryContainerArgb, topAlpha)
        val bubbleBottomCandidate = withAlpha(
            blendRgb(dynamicSecondaryContainerArgb, dynamicSurfaceContainerHighArgb, 0.14f),
            bottomAlpha
        )
        val compositedTop = compositeOver(bubbleTopCandidate, hostSurfaceArgb)
        val compositedBottom = compositeOver(bubbleBottomCandidate, hostSurfaceArgb)

        val dynamicPairContrast = minOf(
            contrastRatio(dynamicOnSecondaryContainerArgb, compositedTop),
            contrastRatio(dynamicOnSecondaryContainerArgb, compositedBottom),
            contrastRatio(dynamicOnSecondaryContainerArgb, dynamicSecondaryContainerArgb)
        )

        val useSurfaceFallback = dynamicPairContrast < MIN_TEXT_CONTRAST_RATIO

        val bubbleTop: Int
        val bubbleBottom: Int
        val bubbleSolid: Int
        val bubbleContent: Int

        if (!useSurfaceFallback) {
            bubbleTop = bubbleTopCandidate
            bubbleBottom = bubbleBottomCandidate
            bubbleSolid = dynamicSecondaryContainerArgb or (0xFF shl 24)
            bubbleContent = dynamicOnSecondaryContainerArgb or (0xFF shl 24)
        } else {
            val tintedSurface = blendRgb(dynamicSurfaceContainerHighArgb, dynamicSurfaceArgb, 0.45f)
            val fallbackTop = withAlpha(tintedSurface, if (reduceTransparency) 1.0f else 0.92f)
            val fallbackBottom = withAlpha(dynamicSurfaceArgb, if (reduceTransparency) 1.0f else 0.90f)
            val compFallbackTop = compositeOver(fallbackTop, hostSurfaceArgb)
            val compFallbackBottom = compositeOver(fallbackBottom, hostSurfaceArgb)
            val onSurfContrast = minOf(
                contrastRatio(dynamicOnSurfaceArgb, compFallbackTop),
                contrastRatio(dynamicOnSurfaceArgb, compFallbackBottom)
            )
            bubbleTop = fallbackTop
            bubbleBottom = fallbackBottom
            bubbleSolid = tintedSurface or (0xFF shl 24)
            bubbleContent = if (onSurfContrast >= MIN_TEXT_CONTRAST_RATIO) {
                dynamicOnSurfaceArgb or (0xFF shl 24)
            } else if (isDark) {
                0xFFFFFFFF.toInt()
            } else {
                0xFF000000.toInt()
            }
        }

        // Ensure "New" pill text also passes >= 4.5:1 against its container
        val pillCandidateContainer = withAlpha(dynamicSecondaryContainerArgb, 0.92f)
        val pillCandidateComp = compositeOver(pillCandidateContainer, hostSurfaceArgb)
        val pillContrastOk = !useSurfaceFallback &&
            contrastRatio(dynamicOnSecondaryContainerArgb, pillCandidateComp) >= MIN_TEXT_CONTRAST_RATIO

        val pillContainer = if (pillContrastOk) {
            pillCandidateContainer
        } else {
            withAlpha(dynamicSurfaceContainerHighArgb, 0.94f)
        }
        val pillContent = if (pillContrastOk) {
            dynamicOnSecondaryContainerArgb or (0xFF shl 24)
        } else {
            bubbleContent
        }

        // Ensure card accent on button works cleanly with dynamicOnPrimaryArgb
        val safeOnPrimary = if (contrastRatio(dynamicOnPrimaryArgb, dynamicPrimaryArgb) >= MIN_TEXT_CONTRAST_RATIO) {
            dynamicOnPrimaryArgb or (0xFF shl 24)
        } else if (relativeLuminance(dynamicPrimaryArgb) > 0.35) {
            0xFF000000.toInt()
        } else {
            0xFFFFFFFF.toInt()
        }

        return UpdatePaletteArgbSpec(
            isDynamic = true,
            usedSurfaceContrastFallback = useSurfaceFallback,
            dotArgb = dynamicPrimaryArgb or (0xFF shl 24),
            dotRingArgb = hostSurfaceArgb or (0xFF shl 24),
            bubbleContainerTopArgb = bubbleTop,
            bubbleContainerBottomArgb = bubbleBottom,
            bubbleSolidContainerArgb = bubbleSolid,
            bubbleContentArgb = bubbleContent,
            bubbleSmallDotArgb = withAlpha(bubbleContent, 0.94f),
            bubbleBorderTopArgb = if (isDark) {
                withAlpha(0xFFFFFFFF.toInt(), 0.56f)
            } else {
                withAlpha(0xFFFFFFFF.toInt(), 0.94f)
            },
            bubbleBorderBottomArgb = withAlpha(dynamicPrimaryArgb, if (isDark) 0.42f else 0.52f),
            bubbleGlowArgb = withAlpha(dynamicPrimaryArgb, if (isDark) 0.22f else 0.14f),
            bubbleShadowArgb = if (isDark) {
                withAlpha(0xFF000000.toInt(), 0.34f)
            } else {
                withAlpha(dynamicPrimaryArgb, 0.14f)
            },
            pillContainerArgb = pillContainer,
            pillBorderArgb = withAlpha(dynamicPrimaryArgb, 0.45f),
            pillContentArgb = pillContent,
            cardAccentArgb = dynamicPrimaryArgb or (0xFF shl 24),
            cardOnAccentArgb = safeOnPrimary
        )
    }

    private fun resolvePaperlyFallbackSpec(
        isDark: Boolean,
        reduceTransparency: Boolean,
        hostSurfaceArgb: Int
    ): UpdatePaletteArgbSpec {
        val paperlyOrange = 0xFFC4501B.toInt()
        val bubbleTop = if (isDark) {
            withAlpha(0xFF3864AB.toInt(), if (reduceTransparency) 1.0f else 0.90f)
        } else {
            withAlpha(0xFFF4F8FF.toInt(), if (reduceTransparency) 1.0f else 0.92f)
        }
        val bubbleBottom = if (isDark) {
            withAlpha(0xFF234173.toInt(), if (reduceTransparency) 1.0f else 0.86f)
        } else {
            withAlpha(0xFFD5E6FF.toInt(), if (reduceTransparency) 1.0f else 0.88f)
        }
        val bubbleSolid = if (isDark) 0xFF28477B.toInt() else 0xFFE1EDFF.toInt()
        val bubbleText = if (isDark) 0xFFFFFFFF.toInt() else 0xFF102A4C.toInt()
        val bubbleSmallDot = if (isDark) withAlpha(0xFFFFFFFF.toInt(), 0.94f) else 0xFF255EB8.toInt()

        // Ensure "New" pill achieves >= 4.5:1 text contrast on both light & dark Paperly surfaces
        val pillContainer = if (isDark) withAlpha(paperlyOrange, 0.24f) else withAlpha(paperlyOrange, 0.12f)
        val compPill = compositeOver(pillContainer, hostSurfaceArgb)
        val rawOrangeText = if (isDark) 0xFFFF9B6A.toInt() else 0xFFA63D0E.toInt()
        val pillText = if (contrastRatio(rawOrangeText, compPill) >= MIN_TEXT_CONTRAST_RATIO) {
            rawOrangeText
        } else if (isDark) {
            0xFFFFFFFF.toInt()
        } else {
            0xFF5D1F04.toInt()
        }

        return UpdatePaletteArgbSpec(
            isDynamic = false,
            usedSurfaceContrastFallback = false,
            dotArgb = paperlyOrange,
            dotRingArgb = hostSurfaceArgb or (0xFF shl 24),
            bubbleContainerTopArgb = bubbleTop,
            bubbleContainerBottomArgb = bubbleBottom,
            bubbleSolidContainerArgb = bubbleSolid,
            bubbleContentArgb = bubbleText,
            bubbleSmallDotArgb = bubbleSmallDot,
            bubbleBorderTopArgb = if (isDark) {
                withAlpha(0xFFFFFFFF.toInt(), 0.68f)
            } else {
                withAlpha(0xFFFFFFFF.toInt(), 0.98f)
            },
            bubbleBorderBottomArgb = if (isDark) {
                withAlpha(0xFF9AC2FF.toInt(), 0.28f)
            } else {
                withAlpha(0xFF8DB6F5.toInt(), 0.72f)
            },
            bubbleGlowArgb = if (isDark) {
                withAlpha(0xFF6BA2FF.toInt(), 0.18f)
            } else {
                withAlpha(0xFF3E75CC.toInt(), 0.14f)
            },
            bubbleShadowArgb = if (isDark) {
                withAlpha(0xFF000000.toInt(), 0.34f)
            } else {
                withAlpha(0xFF183668.toInt(), 0.14f)
            },
            pillContainerArgb = pillContainer,
            pillBorderArgb = withAlpha(paperlyOrange, 0.45f),
            pillContentArgb = pillText,
            cardAccentArgb = paperlyOrange,
            cardOnAccentArgb = 0xFFFFFFFF.toInt()
        )
    }
}

@Composable
fun rememberUpdatePalette(
    isDark: Boolean,
    reduceTransparency: Boolean,
    matchWallpaperColors: Boolean
): UpdatePalette {
    val context = LocalContext.current
    // Observing LocalConfiguration triggers live recomposition if wallpaper/uiMode/theme changes
    val configuration = LocalConfiguration.current
    val hostSurfaceArgb = MaterialTheme.colorScheme.surface.toArgb()
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    return if (supportsDynamic && matchWallpaperColors) {
        val dynamicScheme = if (isDark) {
            dynamicDarkColorScheme(context)
        } else {
            dynamicLightColorScheme(context)
        }
        UpdateColorContrast.resolveUpdateColorsPure(
            isDark = isDark,
            reduceTransparency = reduceTransparency,
            supportsDynamicColor = true,
            matchWallpaperColors = true,
            dynamicPrimaryArgb = dynamicScheme.primary.toArgb(),
            dynamicOnPrimaryArgb = dynamicScheme.onPrimary.toArgb(),
            dynamicSecondaryContainerArgb = dynamicScheme.secondaryContainer.toArgb(),
            dynamicOnSecondaryContainerArgb = dynamicScheme.onSecondaryContainer.toArgb(),
            dynamicSurfaceArgb = dynamicScheme.surface.toArgb(),
            dynamicOnSurfaceArgb = dynamicScheme.onSurface.toArgb(),
            dynamicSurfaceContainerHighArgb = dynamicScheme.surfaceContainerHigh.toArgb(),
            hostSurfaceArgb = hostSurfaceArgb
        ).toComposePalette()
    } else {
        // Keep reading configuration to silence unused warning and ensure uiMode/theme reactivity
        configuration.uiMode
        UpdateColorContrast.resolveUpdateColorsPure(
            isDark = isDark,
            reduceTransparency = reduceTransparency,
            supportsDynamicColor = false,
            matchWallpaperColors = false,
            hostSurfaceArgb = hostSurfaceArgb
        ).toComposePalette()
    }
}
