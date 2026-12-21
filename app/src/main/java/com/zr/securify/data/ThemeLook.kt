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

/** A whole theme: light or dark, the accent, and each part's own style. */
data class ThemeLook(
    val id: String,
    val name: String,
    /** 0 follows the phone, 1 light, 2 dark. */
    val mode: Int = 0,
    val accent: Int = 0,
    /** A made-up accent pair, used instead of [accent] when set. */
    val primary: Int? = null,
    val secondary: Int? = null,
    val areas: Map<ThemeArea, AreaStyle> = emptyMap(),
) {
    /** The same look, whatever it's called. */
    fun sameAs(o: ThemeLook) = copy(id = "", name = "") == o.copy(id = "", name = "")

    val images: List<String> get() = areas.values.mapNotNull { it.image }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("mode", mode); put("accent", accent)
        primary?.let { put("primary", it) }
        secondary?.let { put("secondary", it) }
        put("areas", encodeAreas(areas))
    }

    companion object {
        fun encodeAreas(areas: Map<ThemeArea, AreaStyle>): JSONObject = JSONObject().apply {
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

        fun fromJson(o: JSONObject): ThemeLook? {
            val id = o.optString("id").ifEmpty { return null }
            fun int(key: String) = if (o.has(key) && !o.isNull(key)) o.optLong(key).toInt() else null
            return ThemeLook(
                id, o.optString("name").ifEmpty { "My theme" }, o.optInt("mode").coerceIn(0, 2), o.optInt("accent"),
                int("primary"), int("secondary"), decodeAreas(o.optJSONObject("areas")),
            )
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

    private fun full(
        id: String, name: String, mode: Int, primary: Long, secondary: Long,
        bar: Long, strip: Long, panel: Long, page: Long, bottom: Long = bar,
    ) = ThemeLook(
        id, name, mode, 0, c(primary), c(secondary),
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
        full("midnight", "Midnight", 2, 0xFF7AA2FF, 0xFF5EE0C8, bar = 0xFF11162A, strip = 0xFF0A0D1A, panel = 0xFF151B33, page = 0xFF0D1122),
        full("black", "Pure black", 2, 0xFFB9C4FF, 0xFF8EE3CF, bar = 0xFF000000, strip = 0xFF000000, panel = 0xFF0B0B0D, page = 0xFF000000),
        full("sakura", "Sakura", 1, 0xFFD6457B, 0xFFFF9A76, bar = 0xFFFFEDF3, strip = 0xFFFAD3E0, panel = 0xFFFFF5F8, page = 0xFFFFF1F5),
        full("aurora", "Aurora", 2, 0xFF5EEAD4, 0xFFA78BFA, bar = 0xFF10292E, strip = 0xFF0A1C22, panel = 0xFF1A2140, page = 0xFF0E1F27, bottom = 0xFF1A2140),
        full("dune", "Dune", 1, 0xFFB5651D, 0xFFE0A030, bar = 0xFFF9EBD6, strip = 0xFFEBD5B3, panel = 0xFFFFF6E8, page = 0xFFFCF1E0),
        full("forest", "Forest", 2, 0xFF8FD694, 0xFFE3D26F, bar = 0xFF17281D, strip = 0xFF0F1C14, panel = 0xFF1D3325, page = 0xFF132218),
        full("lagoon", "Lagoon", 1, 0xFF007C89, 0xFF2FB57A, bar = 0xFFDDF4F4, strip = 0xFFBEE5E6, panel = 0xFFEFFBFB, page = 0xFFE7F7F7),
        full("plum", "Plum", 2, 0xFFF0A6FF, 0xFFFFB38A, bar = 0xFF2C1534, strip = 0xFF1F0D26, panel = 0xFF371B41, page = 0xFF25112C),
        full("paper", "Paper", 1, 0xFF3F4756, 0xFF8A6D4B, bar = 0xFFFAFAF7, strip = 0xFFE9E8E1, panel = 0xFFFFFFFC, page = 0xFFF4F3EE),
    )
}
