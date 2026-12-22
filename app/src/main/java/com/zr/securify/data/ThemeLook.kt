package com.zr.securify.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** The parts of the app that can each have their own colour or picture. */
enum class ThemeArea(val key: String, val label: String) {
    TABS("tabs", "Tab strip"),
    ADDRESS("address", "Address bar"),
    BOOKBAR("bookbar", "Bookmark bar"),
    BOTTOM("bottom", "Bottom bar"),
    SWITCHER("switcher", "All tabs"),
    MENU("menu", "Menus"),
    DOWNLOADS("downloads", "Downloads"),
    LIBRARY("library", "Bookmarks"),
    SETTINGS("settings", "Settings"),
    NOTICE("notice", "Notices");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key }
    }
}

/**
 * How one part of the app looks. Colours are ARGB numbers; null means "leave it to the app".
 * [x] and [y] say which part of a picture shows, from -1 (one edge) to 1 (the other), so
 * the same framing works on any screen shape.
 */
data class AreaStyle(
    val color: Int? = null,
    val image: String? = null,
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    /** How much the picture is toned down behind the text, 0 to 0.85. */
    val shade: Float = 0.3f,
    /** Text and icons. Null picks light or dark by what's behind them. */
    val ink: Int? = null,
    val accent: Int? = null,
    /** The picture's average colour, worked out when it's picked. */
    val tone: Int? = null,
) {
    val plain: Boolean get() = color == null && image == null && ink == null && accent == null

    /** Without the framing, which changes every frame of a pinch and never changes a colour. */
    fun still() = if (image == null) this else copy(scale = 1f, x = 0f, y = 0f)

    fun toJson(): JSONObject = JSONObject().apply {
        color?.let { put("color", it) }
        image?.let {
            put("image", it)
            put("scale", scale.toDouble()); put("x", x.toDouble()); put("y", y.toDouble())
            put("shade", shade.toDouble())
        }
        ink?.let { put("ink", it) }
        accent?.let { put("accent", it) }
        tone?.let { put("tone", it) }
    }

    companion object {
        const val MAX_SCALE = 6f

        fun fromJson(o: JSONObject): AreaStyle {
            fun int(key: String) = if (o.has(key) && !o.isNull(key)) o.optLong(key).toInt() else null
            fun num(key: String, or: Float) = o.optDouble(key, or.toDouble()).toFloat().let { if (it.isNaN()) or else it }
            return AreaStyle(
                color = int("color"),
                image = o.optString("image").takeIf { it.isNotEmpty() },
                scale = num("scale", 1f).coerceIn(1f, MAX_SCALE),
                x = num("x", 0f).coerceIn(-1f, 1f),
                y = num("y", 0f).coerceIn(-1f, 1f),
                shade = num("shade", 0.3f).coerceIn(0f, 0.85f),
                ink = int("ink"), accent = int("accent"), tone = int("tone"),
            )
        }
    }
}

/** One half of a theme, its light or its dark version: the accent and each part's own style. */
data class LookSide(
    val accent: Int = 0,
    /** A made-up accent pair, used instead of [accent] when set. */
    val primary: Int? = null,
    val secondary: Int? = null,
    val areas: Map<ThemeArea, AreaStyle> = emptyMap(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("accent", accent)
        primary?.let { put("primary", it) }
        secondary?.let { put("secondary", it) }
        put("areas", encodeAreas(areas))
    }

    companion object {
        private fun encodeAreas(areas: Map<ThemeArea, AreaStyle>): JSONObject = JSONObject().apply {
            for ((a, s) in areas) if (!s.plain) put(a.key, s.toJson())
        }

        fun decodeAreas(o: JSONObject?): Map<ThemeArea, AreaStyle> {
            o ?: return emptyMap()
            val out = LinkedHashMap<ThemeArea, AreaStyle>()
            for (a in ThemeArea.entries) o.optJSONObject(a.key)?.let { j ->
                AreaStyle.fromJson(j).takeIf { !it.plain }?.let { out[a] = it }
            }
            return out
        }

        fun fromJson(o: JSONObject): LookSide {
            fun int(key: String) = if (o.has(key) && !o.isNull(key)) o.optLong(key).toInt() else null
            return LookSide(o.optInt("accent"), int("primary"), int("secondary"), decodeAreas(o.optJSONObject("areas")))
        }
    }
}

/** A whole theme. Light and dark are two versions of it, and the app shows whichever is in use. */
data class ThemeLook(
    val id: String,
    val name: String,
    val light: LookSide = LookSide(),
    val dark: LookSide = LookSide(),
) {
    fun side(dark: Boolean) = if (dark) this.dark else light

    fun with(dark: Boolean, side: LookSide) = if (dark) copy(dark = side) else copy(light = side)

    /** The same look, whatever it's called. */
    fun sameAs(o: ThemeLook) = light == o.light && dark == o.dark

    val images: List<String> get() = (light.areas.values + dark.areas.values).mapNotNull { it.image }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("light", light.toJson()); put("dark", dark.toJson())
    }

    companion object {
        fun fromJson(o: JSONObject): ThemeLook? {
            val id = o.optString("id").ifEmpty { return null }
            val name = o.optString("name").ifEmpty { "My theme" }
            val light = o.optJSONObject("light")
            val dark = o.optJSONObject("dark")
            if (light == null && dark == null) return ofOne(LookSide.fromJson(o), o.optInt("mode"), id, name)
            return ThemeLook(id, name, LookSide.fromJson(light ?: JSONObject()), LookSide.fromJson(dark ?: JSONObject()))
        }

        /**
         * A theme from before each had two versions. It keeps its look in the [mode] it was made for
         * (0 both, 1 light, 2 dark), and gets a matching version for the other.
         */
        fun ofOne(side: LookSide, mode: Int, id: String = "", name: String = ""): ThemeLook = when (mode) {
            1 -> Looks.all.firstOrNull { it.light == side }?.copy(id = id, name = name) ?: ThemeLook(id, name, side, Looks.mate(side, true))
            2 -> Looks.all.firstOrNull { it.dark == side }?.copy(id = id, name = name) ?: ThemeLook(id, name, Looks.mate(side, false), side)
            else -> ThemeLook(id, name, side, side)
        }

        fun encodeList(list: List<ThemeLook>): String = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()

        fun decodeList(raw: String): List<ThemeLook> = runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { fromJson(it) } }
        }.getOrDefault(emptyList())
    }
}

/** Colour sums on plain ARGB numbers, so they work the same in tests as on a phone. */
object Ink {
    const val LIGHT = 0xFFF5F6FA.toInt()
    const val DARK = 0xFF16181D.toInt()

    private fun part(c: Int, shift: Int) = (c shr shift) and 0xFF

    fun luminance(c: Int): Double {
        fun lin(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(part(c, 16)) + 0.7152 * lin(part(c, 8)) + 0.0722 * lin(part(c, 0))
    }

    /** From 1 (the same) to 21 (black on white). 4.5 and up is easy to read. */
    fun contrast(a: Int, b: Int): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        fun m(shift: Int) = (part(a, shift) + (part(b, shift) - part(a, shift)) * t).roundToInt().coerceIn(0, 255) shl shift
        return (0xFF shl 24) or m(16) or m(8) or m(0)
    }

    /** Light or dark text, whichever reads better on [back]. */
    fun on(back: Int): Int = if (contrast(LIGHT, back) >= contrast(DARK, back)) LIGHT else DARK

    /**
     * Icons and short labels on a strong colour, like a filled button: white wherever it's clear
     * enough, so buttons side by side don't mix black and white.
     */
    fun onAccent(back: Int): Int = if (contrast(LIGHT, back) >= 3.0) LIGHT else on(back)

    /** [color], moved toward [ink] only as far as it takes to stand out on [back]. */
    fun lift(color: Int, back: Int, ink: Int, need: Double = 3.0): Int {
        var c = color
        var t = 0f
        while (contrast(c, back) < need && t < 1f) {
            t += 0.1f
            c = mix(color, ink, min(t, 1f))
        }
        return c
    }

    /** What a picture is toned down with: dark behind light text, light behind dark text. */
    fun shadeOf(style: AreaStyle): Int {
        val ink = style.ink ?: on(style.tone ?: DARK)
        return if (luminance(ink) > 0.4) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }

    /** The colour text has to be read on: the area's own colour, or its picture as toned down. */
    fun backdrop(style: AreaStyle?, plain: Int): Int = when {
        style == null -> plain
        style.image != null -> mix(style.tone ?: plain, shadeOf(style), style.shade)
        else -> style.color ?: plain
    }
}

/** Themes that come with the app. */
object Looks {
    private fun c(hex: Long) = hex.toInt()

    private fun side(
        primary: Long, secondary: Long, bar: Long, strip: Long, panel: Long, page: Long, bottom: Long = bar,
    ) = LookSide(
        0, c(primary), c(secondary),
        mapOf(
            ThemeArea.TABS to AreaStyle(color = c(strip)),
            ThemeArea.ADDRESS to AreaStyle(color = c(bar)),
            ThemeArea.BOOKBAR to AreaStyle(color = c(bar)),
            ThemeArea.BOTTOM to AreaStyle(color = c(bottom)),
            ThemeArea.SWITCHER to AreaStyle(color = c(page)),
            ThemeArea.SETTINGS to AreaStyle(color = c(page)),
            ThemeArea.MENU to AreaStyle(color = c(panel)),
            ThemeArea.DOWNLOADS to AreaStyle(color = c(panel)),
            ThemeArea.LIBRARY to AreaStyle(color = c(panel)),
            ThemeArea.NOTICE to AreaStyle(color = c(panel)),
        ),
    )

    /** A light or [dark] version to go with [other]: the same accent and pictures, on colours from its family. */
    fun mate(other: LookSide, dark: Boolean): LookSide {
        val white = 0xFFFFFFFF.toInt()
        val hue = other.primary ?: other.areas[ThemeArea.ADDRESS]?.color ?: c(0xFF5B6472)
        val base = if (dark) Ink.mix(hue, c(0xFF0B0D12), 0.86f) else Ink.mix(hue, white, 0.88f)
        val steps = spread(base)
        return other.copy(
            // An accent made for one background can be too faint on the other.
            primary = other.primary?.let { Ink.lift(it, base, Ink.on(base), 3.5) },
            areas = other.areas.mapValues { (area, s) ->
                when {
                    s.image != null -> s.copy(color = null, ink = null)
                    s.color == null -> s.copy(ink = null)
                    else -> s.copy(color = steps.getValue(area).color, ink = null)
                }
            }.filterValues { !it.plain },
        )
    }

    /** One colour for the whole app: each part gets its own step of it, so they still stand apart. */
    fun spread(base: Int): Map<ThemeArea, AreaStyle> {
        val dark = Ink.luminance(base) < 0.25
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        val strip = AreaStyle(color = Ink.mix(base, black, if (dark) 0.35f else 0.1f))
        val bar = AreaStyle(color = base)
        val page = AreaStyle(color = if (dark) Ink.mix(base, black, 0.2f) else Ink.mix(base, white, 0.3f))
        val panel = AreaStyle(color = Ink.mix(base, white, if (dark) 0.05f else 0.5f))
        return mapOf(
            ThemeArea.TABS to strip, ThemeArea.ADDRESS to bar, ThemeArea.BOOKBAR to bar, ThemeArea.BOTTOM to bar,
            ThemeArea.SWITCHER to page, ThemeArea.SETTINGS to page,
            ThemeArea.MENU to panel, ThemeArea.DOWNLOADS to panel, ThemeArea.LIBRARY to panel, ThemeArea.NOTICE to panel,
        )
    }

    val DEFAULT = ThemeLook("default", "Secur-ify")

    val all = listOf(
        DEFAULT,
        ThemeLook(
            "midnight", "Midnight",
            side(0xFF3E63C9, 0xFF2BA58F, bar = 0xFFE8EDFC, strip = 0xFFCFD8F3, panel = 0xFFF5F7FF, page = 0xFFEEF2FD),
            side(0xFF7AA2FF, 0xFF5EE0C8, bar = 0xFF11162A, strip = 0xFF0A0D1A, panel = 0xFF151B33, page = 0xFF0D1122),
        ),
        ThemeLook(
            "black", "Pure",
            side(0xFF3949AB, 0xFF1F8A70, bar = 0xFFFFFFFF, strip = 0xFFF0F0F2, panel = 0xFFFFFFFF, page = 0xFFFFFFFF),
            side(0xFFB9C4FF, 0xFF8EE3CF, bar = 0xFF000000, strip = 0xFF000000, panel = 0xFF0B0B0D, page = 0xFF000000),
        ),
        ThemeLook(
            "sakura", "Sakura",
            side(0xFFD6457B, 0xFFFF9A76, bar = 0xFFFFEDF3, strip = 0xFFFAD3E0, panel = 0xFFFFF5F8, page = 0xFFFFF1F5),
            side(0xFFFF9DBF, 0xFFFFB59A, bar = 0xFF2E1520, strip = 0xFF200D15, panel = 0xFF391B28, page = 0xFF27111A),
        ),
        ThemeLook(
            "aurora", "Aurora",
            side(0xFF0B8074, 0xFF7C5CE0, bar = 0xFFE0F5F1, strip = 0xFFC3E6E0, panel = 0xFFF1EFFD, page = 0xFFEBF8F6, bottom = 0xFFF1EFFD),
            side(0xFF5EEAD4, 0xFFA78BFA, bar = 0xFF10292E, strip = 0xFF0A1C22, panel = 0xFF1A2140, page = 0xFF0E1F27, bottom = 0xFF1A2140),
        ),
        ThemeLook(
            "dune", "Dune",
            side(0xFFB5651D, 0xFFE0A030, bar = 0xFFF9EBD6, strip = 0xFFEBD5B3, panel = 0xFFFFF6E8, page = 0xFFFCF1E0),
            side(0xFFF2B36B, 0xFFF0CF7A, bar = 0xFF2B2014, strip = 0xFF1E150C, panel = 0xFF36291A, page = 0xFF241A10),
        ),
        ThemeLook(
            "forest", "Forest",
            side(0xFF2F7D3B, 0xFF9A8420, bar = 0xFFE4F2E3, strip = 0xFFCBE2CA, panel = 0xFFF3FAF2, page = 0xFFECF6EB),
            side(0xFF8FD694, 0xFFE3D26F, bar = 0xFF17281D, strip = 0xFF0F1C14, panel = 0xFF1D3325, page = 0xFF132218),
        ),
        ThemeLook(
            "lagoon", "Lagoon",
            side(0xFF007C89, 0xFF2FB57A, bar = 0xFFDDF4F4, strip = 0xFFBEE5E6, panel = 0xFFEFFBFB, page = 0xFFE7F7F7),
            side(0xFF6FD6E0, 0xFF7FE0B0, bar = 0xFF0D282C, strip = 0xFF071B1E, panel = 0xFF123439, page = 0xFF0A2124),
        ),
        ThemeLook(
            "plum", "Plum",
            side(0xFF9235A8, 0xFFD0704A, bar = 0xFFF7E8FA, strip = 0xFFEBD0F0, panel = 0xFFFCF4FD, page = 0xFFF9EEFB),
            side(0xFFF0A6FF, 0xFFFFB38A, bar = 0xFF2C1534, strip = 0xFF1F0D26, panel = 0xFF371B41, page = 0xFF25112C),
        ),
        ThemeLook(
            "paper", "Paper",
            side(0xFF3F4756, 0xFF8A6D4B, bar = 0xFFFAFAF7, strip = 0xFFE9E8E1, panel = 0xFFFFFFFC, page = 0xFFF4F3EE),
            side(0xFFD5CDBD, 0xFFC9A77C, bar = 0xFF211F1B, strip = 0xFF171512, panel = 0xFF2A2823, page = 0xFF1C1A17),
        ),
    )
}
