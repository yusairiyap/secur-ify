package com.zr.securify.core

import com.zr.securify.data.LookSide
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.data.AreaStyle
import com.zr.securify.data.Ink
import com.zr.securify.data.Settings
import com.zr.securify.data.ThemeArea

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

    /** A card on a page: the bar's own colour, or a shade off the page when the page is styled. */
    val card get() = if (bar == surface) pill else bar

    /** A colour in the accent's family, [step] steps around the colour wheel. */
    fun tone(step: Int): Color {
        val hsl = FloatArray(3)
        androidx.core.graphics.ColorUtils.colorToHSL(primary.toArgb(), hsl)
        if (hsl[1] < 0.2f) return lerp(primary, secondary, step.mod(4) / 4f)
        hsl[0] = (hsl[0] + step * 38f + 720f) % 360f
        // Calm rather than neon, and always dark enough for a white picture on top.
        hsl[1] = hsl[1].coerceAtMost(0.62f)
        hsl[2] = hsl[2].coerceIn(0.4f, 0.58f)
        while (hsl[2] > 0.2f && androidx.core.graphics.ColorUtils.calculateContrast(-1, androidx.core.graphics.ColorUtils.HSLToColor(hsl)) < 3.4) hsl[2] -= 0.02f
        return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
    }

    val secureGradient: Brush
        get() = Brush.horizontalGradient(
            listOf(deep, lerp(deep, secondary, 0.5f), lerp(secondary, Color.Black, 0.12f)),
        )

    val brandGradient: Brush get() = Brush.linearGradient(listOf(primary, secondary))

    /** Behind secur-ify's own mark: one colour going deeper, like the launcher icon, dark enough for the white on it. */
    val markGradient: Brush
        get() {
            var c = primary
            while (androidx.core.graphics.ColorUtils.calculateContrast(-1, c.copy(alpha = 1f).toArgb()) < 3.0) c = lerp(c, Color.Black, 0.08f)
            return Brush.linearGradient(listOf(c, lerp(c, Color.Black, 0.28f)))
        }
}

/** The whole app's colours, before any part's own style. */
@Immutable
class BaseTheme(
    val colors: AppColors,
    val scheme: ColorScheme,
    /** Each part's style without its picture's framing, so a pinch doesn't redraw every screen. */
    val areas: Map<ThemeArea, AreaStyle>,
    /** The same with the framing. Read it only while drawing. */
    val live: () -> Map<ThemeArea, AreaStyle>,
)

val LocalBaseTheme = staticCompositionLocalOf<BaseTheme> { error("No theme") }

val LocalAppColors = staticCompositionLocalOf {
    AppColors(Accents.all[0], false, Color(0xFFF6F7FB), Color(0xFFECEEF4), Color.White, Color.White)
}

object App {
    val colors: AppColors
        @Composable @ReadOnlyComposable get() = LocalAppColors.current
}

/** A grey with a breath of the accent in it, so plain surfaces belong to the theme too. */
private fun Color.warmed(accent: Color, dark: Boolean) = lerp(this, accent, if (dark) 0.05f else 0.035f)

fun schemeFor(accent: Accent, dark: Boolean): ColorScheme {
    val p = accent.primary
    val s = accent.secondary
    fun grey(argb: Long) = Color(argb).warmed(p, dark)
    return if (dark) {
        val surface = grey(0xFF111318)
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
            surfaceVariant = grey(0xFF2A2E38),
            surfaceContainerLowest = grey(0xFF0C0E12),
            surfaceContainerLow = grey(0xFF171A20),
            surfaceContainer = grey(0xFF1B1E25),
            surfaceContainerHigh = grey(0xFF22262E),
            surfaceContainerHighest = grey(0xFF2B2F39),
            outline = Color(0xFF8A8E9B),
            outlineVariant = grey(0xFF3A3E4A),
            inverseSurface = Color(0xFFE3E4EA),
            inverseOnSurface = Color(0xFF1B1E25),
            error = Color(0xFFFFB4AB),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
        )
    } else {
        val surface = grey(0xFFF6F7FB)
        lightColorScheme(
            primary = p,
            onPrimary = Color.White,
            primaryContainer = lerp(p, Color.White, 0.78f),
            onPrimaryContainer = lerp(p, Color.Black, 0.6f),
            secondary = lerp(s, Color.Black, 0.15f),
            onSecondary = Color.White,
            secondaryContainer = lerp(p, Color.White, 0.76f),
            onSecondaryContainer = lerp(p, Color.Black, 0.6f),
            tertiary = lerp(s, Color.Black, 0.25f),
            tertiaryContainer = lerp(s, Color.White, 0.8f),
            onTertiaryContainer = lerp(s, Color.Black, 0.6f),
            background = surface,
            surface = surface,
            onSurface = Color(0xFF1A1C22),
            onSurfaceVariant = Color(0xFF4A4E5A),
            surfaceVariant = grey(0xFFE3E5EC),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = grey(0xFFF1F2F7),
            surfaceContainer = grey(0xFFECEEF4),
            surfaceContainerHigh = grey(0xFFE6E8EF),
            surfaceContainerHighest = grey(0xFFE0E2EA),
            outline = Color(0xFF767A86),
            outlineVariant = grey(0xFFC9CCD6),
            inverseSurface = Color(0xFF2B2E36),
            inverseOnSurface = Color(0xFFF0F1F6),
        )
    }
}

/** Rounder than Material's own, for the softer expressive look. Menus use the smallest, sheets the biggest. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(16.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/**
 * One set of text sizes for every screen. Titles are heavier than Material's own, so
 * a screen reads by weight instead of by extra lines of text.
 */
private val AppType = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Keeps the app's own shapes and text sizes wherever a part of it swaps the colours. */
@Composable
internal fun Painted(colors: AppColors, scheme: ColorScheme, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppColors provides colors) {
        MaterialTheme(colorScheme = scheme, shapes = AppShapes, typography = AppType) {
            // Text and icons drawn straight on our own backgrounds take the
            // theme's text colour, not Compose's default black.
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
        }
    }
}

val LookSide.colors: Accent
    get() = primary?.let { Accent("Yours", Color(it), Color(secondary ?: it)) } ?: Accents.of(accent)

/** The app in its theme. A change of theme, accent, or light and dark spreads out from the last tap. */
@Composable
fun SecurifyTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = darkFor(settings.themeMode)
    val side by remember(settings, dark) { derivedStateOf { settings.look(dark).let { it.copy(areas = it.areas.mapValues { a -> a.value.still() }) } } }
    val next = remember(side, dark) {
        // The pictures' framing is read as it's drawn. While the old theme is still on screen it
        // keeps its own pictures, even though the settings already hold the new ones.
        var known = settings.look(dark).areas
        baseThemeOf(side.colors, dark, side.areas) {
            val now = settings.look(dark).areas
            if (now !== known && now.mapValues { it.value.still() } == side.areas) known = now
            known
        }
    }
    ThemeChange(next) { base ->
        CompositionLocalProvider(LocalBaseTheme provides base) {
            Painted(base.colors, base.scheme, content)
        }
    }
}

/** Whether a light or dark setting (0 follows the phone, 1 light, 2 dark) means dark right now. */
@Composable
fun darkFor(mode: Int): Boolean = when (mode) {
    1 -> false
    2 -> true
    else -> isSystemInDarkTheme()
}

fun baseThemeOf(accent: Accent, dark: Boolean, areas: Map<ThemeArea, AreaStyle>, live: () -> Map<ThemeArea, AreaStyle>): BaseTheme {
    val scheme = schemeFor(accent, dark)
    val colors = AppColors(
        accent = accent,
        isDark = dark,
        surface = scheme.surface,
        pill = scheme.surfaceContainer,
        bar = if (dark) Color(0xFF181B22).warmed(accent.primary, true) else Color.White,
        sheet = if (dark) Color(0xFF1A1D24).warmed(accent.primary, true) else Color(0xFFFDFDFF),
    )
    return BaseTheme(colors, scheme, areas, live)
}

/** What a part of the app sits on when it has no style of its own. */
fun BaseTheme.plainOf(area: ThemeArea): Color = when (area) {
    ThemeArea.TABS -> if (colors.isDark) lerp(colors.bar, Color.Black, 0.42f) else scheme.surfaceContainerHigh
    ThemeArea.ADDRESS, ThemeArea.BOTTOM, ThemeArea.BOOKBAR -> colors.bar
    ThemeArea.SWITCHER, ThemeArea.SETTINGS -> colors.surface
    ThemeArea.MENU, ThemeArea.DOWNLOADS, ThemeArea.LIBRARY -> colors.sheet
    ThemeArea.NOTICE -> if (colors.isDark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest
}

/**
 * The area whose style [area] uses: its own, or the one it goes with until it gets one.
 * Panels follow the menus, and the bookmark bar follows the address bar above it.
 */
fun BaseTheme.ownerOf(area: ThemeArea): ThemeArea = when {
    area in areas -> area
    area == ThemeArea.DOWNLOADS || area == ThemeArea.LIBRARY -> ThemeArea.MENU
    area == ThemeArea.BOOKBAR -> ThemeArea.ADDRESS
    else -> area
}

fun BaseTheme.styleOf(area: ThemeArea): AreaStyle? {
    val owner = ownerOf(area)
    val style = areas[owner] ?: return null
    // The address bar's picture isn't drawn again under it, just its colour.
    if (area == ThemeArea.BOOKBAR && owner != area && style.image != null) {
        return style.copy(image = null, color = Ink.backdrop(style, plainOf(owner).toArgb()))
    }
    return style
}

/** The colour behind an area's text: its own, or its picture's average as toned down. */
fun BaseTheme.backOf(area: ThemeArea): Color {
    val style = styleOf(area) ?: return plainOf(area)
    return Color(Ink.backdrop(style, plainOf(area).toArgb()))
}

/** Text and icons for an area. */
fun BaseTheme.inkOf(area: ThemeArea): Color {
    val style = styleOf(area) ?: return scheme.onSurface
    return Color(style.ink ?: Ink.on(backOf(area).toArgb()))
}

/**
 * The colours for everything inside [area], worked out from what's behind it so text,
 * icons and cards stay readable on any colour or picture. [solid] keeps cards opaque,
 * for menus and dialogs that float with no picture of their own.
 */
fun BaseTheme.paint(area: ThemeArea, solid: Boolean): Pair<AppColors, ColorScheme> {
    val style = styleOf(area) ?: return colors to scheme
    val back = backOf(area)
    val ink = inkOf(area)
    val dark = Ink.luminance(back.toArgb()) < Ink.luminance(ink.toArgb())
    val tint = style.accent?.let { Color(it) }
    val accent = if (tint == null) colors.accent else Accent("", tint, lerp(tint, ink, 0.25f))
    val glass = style.image != null && !solid
    fun level(t: Float) = lerp(back, ink, t).let { if (glass) it.copy(alpha = 0.74f) else it }
    fun seen(c: Color, need: Double = 3.0) = Color(Ink.lift(c.toArgb(), back.toArgb(), ink.toArgb(), need))
    val own = schemeFor(accent, dark)
    val main = seen(own.primary)
    val mainBox = lerp(back, main, 0.24f)
    val next = seen(own.secondary)
    val s = own.copy(
        primary = main,
        onPrimary = Color(Ink.onAccent(main.toArgb())),
        primaryContainer = mainBox,
        onPrimaryContainer = Color(Ink.lift(main.toArgb(), mainBox.toArgb(), ink.toArgb(), 4.5)),
        secondary = next,
        onSecondary = Color(Ink.onAccent(next.toArgb())),
        secondaryContainer = lerp(back, main, 0.18f),
        onSecondaryContainer = ink,
        background = back,
        surface = back,
        onBackground = ink,
        onSurface = ink,
        onSurfaceVariant = lerp(ink, back, 0.26f),
        surfaceVariant = level(0.1f),
        surfaceContainerLowest = level(0.02f),
        surfaceContainerLow = level(0.045f),
        // Drop-down menus sit on this one, so it's always opaque.
        surfaceContainer = lerp(back, ink, 0.065f),
        surfaceContainerHigh = level(0.09f),
        surfaceContainerHighest = level(0.13f),
        outline = lerp(ink, back, 0.45f),
        outlineVariant = lerp(ink, back, 0.8f),
        inverseSurface = ink,
        inverseOnSurface = back,
    )
    return AppColors(accent, dark, back, level(0.08f), back, back) to s
}

/** Tablets get panes side by side, tab strips and split settings. */
@Composable
fun isTablet(): Boolean {
    val c = LocalConfiguration.current
    return minOf(c.screenWidthDp, c.screenHeightDp) >= 600
}
