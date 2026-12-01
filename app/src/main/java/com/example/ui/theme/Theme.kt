package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.model.ThemeMode

private val PaperlyLightColorScheme = lightColorScheme(
    primary = BurntOrange,
    onPrimary = Color.White,
    primaryContainer = WarmPeach,
    onPrimaryContainer = BurntOrangeDeep,
    secondary = Color(0xFF5D534C),
    onSecondary = Color.White,
    secondaryContainer = PaperSurfaceVariant,
    onSecondaryContainer = InkCharcoal,
    tertiary = SlateInfo,
    onTertiary = Color.White,
    tertiaryContainer = SlateInfoBg,
    onTertiaryContainer = SlateInfo,
    background = PaperCream,
    onBackground = InkCharcoal,
    surface = PaperSurface,
    onSurface = InkCharcoal,
    surfaceVariant = PaperSurfaceVariant,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperCream,
    surfaceContainer = PaperSurfaceContainer,
    surfaceContainerHigh = PaperSurfaceVariant,
    outline = PaperOutline,
    outlineVariant = Color(0xFFEDE4DA),
    error = CrimsonError,
    onError = Color.White,
    errorContainer = CrimsonErrorBg,
    onErrorContainer = CrimsonError
)

private val PaperlyDarkColorScheme = darkColorScheme(
    primary = BurntOrangeLight,
    onPrimary = Color(0xFF280D02),
    primaryContainer = WarmPeachDark,
    onPrimaryContainer = Color(0xFFFFD6C4),
    secondary = Color(0xFFCBBFB7),
    onSecondary = Color(0xFF2E2722),
    secondaryContainer = ObsidianSurfaceVariant,
    onSecondaryContainer = WarmWhiteInk,
    tertiary = Color(0xFF8AB4DF),
    onTertiary = Color(0xFF0B253E),
    tertiaryContainer = Color(0xFF1E3752),
    onTertiaryContainer = Color(0xFFD0E4F7),
    background = ObsidianBackground,
    onBackground = WarmWhiteInk,
    surface = ObsidianSurface,
    onSurface = WarmWhiteInk,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = WarmMutedInk,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceVariant,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF2D2622),
    error = Color(0xFFF27D7D),
    onError = Color(0xFF420A0A),
    errorContainer = Color(0xFF5A1A1A),
    onErrorContainer = Color(0xFFFFDAD9)
)

val PaperlyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun PaperlyTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> PaperlyDarkColorScheme
        else -> PaperlyLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PaperlyTypography,
        shapes = PaperlyShapes
    ) {
        CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground) {
            content()
        }
    }
}
