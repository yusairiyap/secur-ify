package com.zr.securify.core

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration

/**
 * One accent choice: a main colour, a second colour for gradients and the
 * secure-mode marks, and a deep shade for secure tab bars.
 */
@Immutable
data class Accent(val name: String, val primary: Color, val secondary: Color, private val deepColor: Color? = null) {
    val deep: Color get() = deepColor ?: lerp(primary, Color(0xFF0B0D2A), 0.6f)

    val gradient: Brush get() = Brush.linearGradient(listOf(primary, secondary))
}

object Accents {
    val all = listOf(
        Accent("Ocean", Color(0xFF3D7BFF), Color(0xFF19C2A0), Color(0xFF2B2D7C)),
        Accent("Violet", Color(0xFF7C5CFF), Color(0xFFE05CC4)),
        Accent("Sunset", Color(0xFFFF6B3D), Color(0xFFFFB02E)),
        Accent("Forest", Color(0xFF2E9E5B), Color(0xFF9CCB3B)),
        Accent("Rose", Color(0xFFE5537A), Color(0xFFFF8A65)),
        Accent("Lagoon", Color(0xFF0FA3B1), Color(0xFF4ADE80)),
        Accent("Berry", Color(0xFFB4357F), Color(0xFF7C5CFF)),
        Accent("Gold", Color(0xFFC98A12), Color(0xFFE5537A)),
        Accent("Graphite", Color(0xFF5B6472), Color(0xFF8FA3BF)),
    )

    fun of(index: Int) = all[index.coerceIn(0, all.size - 1)]
}

/** The colours every screen reads, besides Material's own scheme. */
@Immutable
data class AppColors(
    val accent: Accent,
    val isDark: Boolean,
    val surface: Color,
    /** The pill behind the address text in a normal tab. */
    val pill: Color,
    /** The bar above each pane in a normal tab. */
    val bar: Color,
    val sheet: Color,
) {
    val primary get() = accent.primary
    val secondary get() = accent.secondary
    val deep get() = accent.deep

    /** A colour in the accent's family, [step] steps around the colour wheel. */
    fun tone(step: Int): Color {
        val hsl = FloatArray(3)
        androidx.core.graphics.ColorUtils.colorToHSL(primary.toArgb(), hsl)
        if (hsl[1] < 0.2f) return lerp(primary, secondary, (step % 4) / 4f)
        hsl[0] = (hsl[0] + step * 38f) % 360f
        return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
    }

    val secureGradient: Brush
        get() = Brush.horizontalGradient(
            listOf(deep, lerp(deep, secondary, 0.5f), lerp(secondary, Color.Black, 0.12f)),
        )

    val brandGradient: Brush get() = Brush.linearGradient(listOf(primary, secondary))
}

val LocalAppColors = staticCompositionLocalOf {
    AppColors(Accents.all[0], false, Color(0xFFF6F7FB), Color(0xFFECEEF4), Color.White, Color.White)
}

object App {
    val colors: AppColors
        @Composable @ReadOnlyComposable get() = LocalAppColors.current
}

fun schemeFor(accent: Accent, dark: Boolean): ColorScheme {
    val p = accent.primary
    val s = accent.secondary
    return if (dark) {
        val surface = Color(0xFF111318)
        darkColorScheme(
            primary = lerp(p, Color.White, 0.25f),
            onPrimary = lerp(p, Color.Black, 0.75f),
            primaryContainer = lerp(p, surface, 0.6f),
            onPrimaryContainer = lerp(p, Color.White, 0.8f),
            secondary = lerp(s, Color.White, 0.2f),
            onSecondary = lerp(s, Color.Black, 0.8f),
            secondaryContainer = lerp(p, surface, 0.72f),
            onSecondaryContainer = lerp(p, Color.White, 0.82f),
            tertiary = lerp(s, Color.White, 0.3f),
            tertiaryContainer = lerp(s, surface, 0.65f),
            onTertiaryContainer = lerp(s, Color.White, 0.8f),
            background = surface,
            surface = surface,
            onSurface = Color(0xFFE3E4EA),
            onSurfaceVariant = Color(0xFFB9BCC8),
            surfaceVariant = Color(0xFF2A2E38),
            surfaceContainerLowest = Color(0xFF0C0E12),
            surfaceContainerLow = Color(0xFF171A20),
            surfaceContainer = Color(0xFF1B1E25),
            surfaceContainerHigh = Color(0xFF22262E),
            surfaceContainerHighest = Color(0xFF2B2F39),
            outline = Color(0xFF8A8E9B),
            outlineVariant = Color(0xFF3A3E4A),
            inverseSurface = Color(0xFFE3E4EA),
            inverseOnSurface = Color(0xFF1B1E25),
            error = Color(0xFFFFB4AB),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
        )
    } else {
        val surface = Color(0xFFF6F7FB)
        lightColorScheme(
            primary = p,
            onPrimary = Color.White,
            primaryContainer = lerp(p, Color.White, 0.82f),
            onPrimaryContainer = lerp(p, Color.Black, 0.6f),
            secondary = lerp(s, Color.Black, 0.15f),
            onSecondary = Color.White,
            secondaryContainer = lerp(p, Color.White, 0.88f),
            onSecondaryContainer = lerp(p, Color.Black, 0.6f),
            tertiary = lerp(s, Color.Black, 0.25f),
            tertiaryContainer = lerp(s, Color.White, 0.8f),
            onTertiaryContainer = lerp(s, Color.Black, 0.6f),
            background = surface,
            surface = surface,
            onSurface = Color(0xFF1A1C22),
            onSurfaceVariant = Color(0xFF4A4E5A),
            surfaceVariant = Color(0xFFE3E5EC),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF1F2F7),
            surfaceContainer = Color(0xFFECEEF4),
            surfaceContainerHigh = Color(0xFFE6E8EF),
            surfaceContainerHighest = Color(0xFFE0E2EA),
            outline = Color(0xFF767A86),
            outlineVariant = Color(0xFFC9CCD6),
            inverseSurface = Color(0xFF2B2E36),
            inverseOnSurface = Color(0xFFF0F1F6),
        )
    }
}

/** 0 follows the phone, 1 light, 2 dark (the order Flutter's ThemeMode used). */
@Composable
fun SecurifyTheme(themeMode: Int, accentIndex: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val accent = Accents.of(accentIndex)
    val colors = AppColors(
        accent = accent,
        isDark = dark,
        surface = if (dark) Color(0xFF111318) else Color(0xFFF6F7FB),
        pill = if (dark) Color(0xFF242833) else Color(0xFFECEEF4),
        bar = if (dark) Color(0xFF181B22) else Color.White,
        sheet = if (dark) Color(0xFF1A1D24) else Color.White,
    )
    CompositionLocalProvider(LocalAppColors provides colors) {
        val scheme = schemeFor(accent, dark)
        MaterialTheme(colorScheme = scheme) {
            // Text and icons drawn straight on our own backgrounds take the
            // theme's text colour, not Compose's default black.
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides scheme.onSurface, content = content)
        }
    }
}

/** Tablets get panes side by side, tab strips and split settings. */
@Composable
fun isTablet(): Boolean {
    val c = LocalConfiguration.current
    return minOf(c.screenWidthDp, c.screenHeightDp) >= 600
}
