package com.zr.securify.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * A small live widget shown over the browser: in the toolbar (or the tab strip
 * on tablets), or floating over the page where you put it.
 */
data class ToolWidget(
    val id: String,
    val type: String,
    /** "bar" for the toolbar or tab strip, "float" for a panel over the page. */
    val place: String = "bar",
    /** Where a floating one sits, as a share of the screen from the top left. */
    val x: Float = 0.96f,
    val y: Float = 0.18f,
    val config: Map<String, Any> = emptyMap(),
) {
    fun flag(key: String, fallback: Boolean): Boolean = config[key] as? Boolean ?: fallback
    fun text(key: String, fallback: String): String = config[key] as? String ?: fallback
    fun number(key: String, fallback: Double): Double = (config[key] as? Number)?.toDouble() ?: fallback
    fun with(key: String, value: Any): ToolWidget = copy(config = config + (key to value))

    /** The widget's own colours. One that isn't set follows the theme. */
    val colors: Map<String, Any> get() = config.filterKeys { it in COLORS }
    fun color(key: String): Int? = (config[key] as? Number)?.toInt()
    fun withColor(key: String, value: Int?): ToolWidget = copy(config = if (value == null) config - key else config + (key to value))
    fun withColors(from: Map<String, Any>): ToolWidget = copy(config = config - COLORS + from)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("type", type); put("place", place); put("x", x.toDouble()); put("y", y.toDouble())
        put("c", JSONObject().apply { config.forEach { (k, v) -> put(k, v) } })
    }

    companion object {
        const val BACK = "cBack"
        const val INK = "cInk"
        /** The highlight: icons and rings, or downloads on the speed graph. */
        const val ACCENT = "cAccent"
        /** Uploads on the speed graph. */
        const val SECOND = "cSecond"
        val COLORS = setOf(BACK, INK, ACCENT, SECOND)

        fun fromJson(j: JSONObject): ToolWidget? {
            val type = j.optString("type")
            if (ToolWidgetKinds.byType(type) == null) return null
            val c = j.optJSONObject("c")
            val config = HashMap<String, Any>()
            c?.keys()?.forEach { k -> c.opt(k)?.takeIf { it != JSONObject.NULL }?.let { config[k] = it } }
            return ToolWidget(
                id = j.optString("id").ifEmpty { "w" + System.nanoTime().toString(36) },
                type = type,
                place = if (j.optString("place") == "float") "float" else "bar",
                x = j.optDouble("x", 0.96).toFloat().coerceIn(0f, 1f),
                y = j.optDouble("y", 0.18).toFloat().coerceIn(0f, 1f),
                config = config,
            )
        }

        fun parse(raw: String): List<ToolWidget> = runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::fromJson) }
        }.getOrDefault(emptyList())

        fun encode(list: List<ToolWidget>): String = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()
    }
}

/** One setting of a widget kind, for its options sheet. */
sealed class WidgetOption(val key: String, val label: String) {
    class Toggle(key: String, label: String, val about: String?, val default: Boolean) : WidgetOption(key, label)
    class Choice(key: String, label: String, val choices: List<Pair<String, String>>, val default: String) : WidgetOption(key, label)
    /** Like [Choice], for more than fit side by side: picked from a list. */
    class Pick(key: String, label: String, val choices: List<Pair<String, String>>, val default: String) : WidgetOption(key, label)
}

/** A kind of widget: its name, what it shows and what can be changed. Add new kinds here. */
class ToolWidgetKind(val type: String, val label: String, val about: String, val options: List<WidgetOption>)

object ToolWidgetKinds {
    /** The currencies the European Central Bank gives a daily rate for. */
    private val currencies = listOf(
        "AUD" to "Australian dollar", "BRL" to "Brazilian real", "CAD" to "Canadian dollar", "CHF" to "Swiss franc",
        "CNY" to "Chinese yuan", "CZK" to "Czech koruna", "DKK" to "Danish krone", "EUR" to "Euro", "GBP" to "British pound",
        "HKD" to "Hong Kong dollar", "HUF" to "Hungarian forint", "IDR" to "Indonesian rupiah", "ILS" to "Israeli shekel",
        "INR" to "Indian rupee", "ISK" to "Icelandic krona", "JPY" to "Japanese yen", "KRW" to "South Korean won",
        "MXN" to "Mexican peso", "MYR" to "Malaysian ringgit", "NOK" to "Norwegian krone", "NZD" to "New Zealand dollar",
        "PHP" to "Philippine peso", "PLN" to "Polish zloty", "RON" to "Romanian leu", "SEK" to "Swedish krona",
        "SGD" to "Singapore dollar", "THB" to "Thai baht", "TRY" to "Turkish lira", "USD" to "US dollar", "ZAR" to "South African rand",
    )

    private val zones = listOf(
        "" to "Where you are", "Pacific/Honolulu" to "Honolulu", "America/Los_Angeles" to "Los Angeles", "America/Denver" to "Denver",
        "America/Chicago" to "Chicago", "America/New_York" to "New York", "America/Sao_Paulo" to "São Paulo", "UTC" to "UTC",
        "Europe/London" to "London", "Europe/Paris" to "Paris", "Europe/Berlin" to "Berlin", "Africa/Cairo" to "Cairo",
        "Africa/Johannesburg" to "Johannesburg", "Europe/Istanbul" to "Istanbul", "Asia/Riyadh" to "Riyadh", "Asia/Dubai" to "Dubai",
        "Asia/Karachi" to "Karachi", "Asia/Kolkata" to "Mumbai", "Asia/Dhaka" to "Dhaka", "Asia/Bangkok" to "Bangkok",
        "Asia/Jakarta" to "Jakarta", "Asia/Kuala_Lumpur" to "Kuala Lumpur", "Asia/Singapore" to "Singapore", "Asia/Shanghai" to "Shanghai",
        "Asia/Hong_Kong" to "Hong Kong", "Asia/Manila" to "Manila", "Asia/Tokyo" to "Tokyo", "Asia/Seoul" to "Seoul",
        "Australia/Perth" to "Perth", "Australia/Sydney" to "Sydney", "Pacific/Auckland" to "Auckland",
    )

    val list = listOf(
        ToolWidgetKind(
            "speed", "Network speed", "Download and upload speed now",
            listOf(
                WidgetOption.Choice("show", "Show", listOf("both" to "Down and up", "down" to "Down", "up" to "Up"), "both"),
                WidgetOption.Choice("unit", "Units", listOf("bytes" to "KB/s, MB/s", "bits" to "Kbps, Mbps"), "bytes"),
                WidgetOption.Toggle("graph", "Small graph", "The last 30 seconds", true),
                WidgetOption.Choice("style", "Graph style", listOf("fill" to "Filled", "line" to "Line", "bars" to "Bars"), "fill"),
                WidgetOption.Toggle("arrows", "Arrows", "Down and up arrows by the numbers", true),
            ),
        ),
        ToolWidgetKind(
            "ip", "Country and IP", "What sites see for this tab",
            listOf(
                WidgetOption.Toggle("flag", "Flag", null, true),
                WidgetOption.Toggle("code", "Country code", "Like MY or DE", true),
                WidgetOption.Toggle("ip", "IP address", null, true),
                WidgetOption.Toggle("name", "Country name", "Only when floating", false),
                WidgetOption.Choice("refresh", "Check again", listOf("5" to "Every 5 min", "15" to "Every 15 min", "0" to "Only when the route changes"), "15"),
            ),
        ),
        ToolWidgetKind(
            "extensions", "Extensions", "Tap an icon for its popup",
            listOf(WidgetOption.Toggle("badge", "Numbers", "Like how many ads were blocked", true)),
        ),
        ToolWidgetKind(
            "media", "Slideshow", "Your own photos and videos",
            listOf(
                WidgetOption.Choice("shape", "Shape", listOf("wide" to "Wide", "square" to "Square", "tall" to "Tall"), "wide"),
            ),
        ),
        ToolWidgetKind(
            "read", "Reading progress", "Tap for the top of the page and back",
            listOf(WidgetOption.Toggle("minutes", "Minutes left", "How long the rest takes to read", true)),
        ),
        ToolWidgetKind(
            "scroll", "Auto scroll", "Tap to start and stop",
            listOf(
                WidgetOption.Choice("speed", "Speed", listOf("20" to "Slow", "45" to "Normal", "90" to "Fast"), "45"),
            ),
        ),
        ToolWidgetKind(
            "blocked", "Ads blocked", "Stopped on this page",
            listOf(WidgetOption.Toggle("total", "Total", "Since secur-ify started", true)),
        ),
        ToolWidgetKind(
            "playing", "Now playing", "Sound or video from any tab",
            listOf(
                WidgetOption.Choice("cover", "Behind it", listOf("color" to "Colour", "frame" to "Picture from the video"), "color"),
                WidgetOption.Toggle("title", "Title", "What's playing", true),
                WidgetOption.Toggle("play", "Play and pause", null, true),
                WidgetOption.Toggle("prev", "Previous", "Or back to the start", true),
                WidgetOption.Toggle("next", "Next", "Grey when there isn't one", true),
                WidgetOption.Toggle("skip", "Skip 10 seconds", "Back and forward", true),
                WidgetOption.Toggle("quieter", "Volume down", null, false),
                WidgetOption.Toggle("louder", "Volume up", null, false),
                WidgetOption.Toggle("download", "Download", "You pick a quality first", false),
                WidgetOption.Toggle("barButtons", "Buttons in the toolbar", "Only when there's room", false),
            ),
        ),
        ToolWidgetKind(
            "timer", "Timer", "Countdown or stopwatch",
            listOf(
                WidgetOption.Choice("mode", "Kind", listOf("down" to "Countdown", "up" to "Stopwatch"), "down"),
                WidgetOption.Choice("minutes", "Countdown minutes", listOf("5" to "5", "10" to "10", "15" to "15", "25" to "25", "45" to "45", "60" to "60"), "25"),
                WidgetOption.Toggle("sound", "Sound at the end", "While secur-ify is running", true),
            ),
        ),
        ToolWidgetKind(
            "clock", "Clock", "Here or in another city",
            listOf(
                WidgetOption.Pick("zone", "City", zones, ""),
                WidgetOption.Choice("hours", "Hours", listOf("phone" to "Like phone", "12" to "12", "24" to "24"), "phone"),
                WidgetOption.Toggle("date", "Date", "The day under the time", true),
                WidgetOption.Toggle("seconds", "Seconds", "Uses a little more battery", false),
            ),
        ),
        ToolWidgetKind(
            "weather", "Weather", "For a place you choose",
            listOf(
                WidgetOption.Choice("unit", "Temperature", listOf("celsius" to "°C", "fahrenheit" to "°F"), "celsius"),
                WidgetOption.Toggle("range", "High, low and rain", "Today's, only when floating", true),
            ),
        ),
        ToolWidgetKind(
            "rates", "Currency", "Daily rates. Tap to swap",
            listOf(
                WidgetOption.Pick("from", "From", currencies, "USD"),
                WidgetOption.Pick("to", "To", currencies, "EUR"),
            ),
        ),
        ToolWidgetKind(
            "data", "Data used", "What your browsing has used",
            listOf(WidgetOption.Choice("span", "Count", listOf("today" to "Today", "month" to "This month"), "today")),
        ),
        ToolWidgetKind(
            "battery", "Battery", "For when the status bar is hidden",
            listOf(WidgetOption.Toggle("heat", "Temperature", "How warm the battery is", false)),
        ),
        ToolWidgetKind(
            "power", "Power use", "What the battery gives or takes",
            listOf(
                WidgetOption.Choice("unit", "Units", listOf("amps" to "mA", "watts" to "Watts"), "amps"),
                WidgetOption.Toggle("graph", "Small graph", "The last 30 readings", true),
                WidgetOption.Choice("style", "Graph style", listOf("fill" to "Filled", "line" to "Line", "bars" to "Bars"), "fill"),
                WidgetOption.Toggle("words", "Using or charging", "Which way the power goes", true),
                WidgetOption.Toggle("volts", "Volts", null, false),
                WidgetOption.Toggle("heat", "Temperature", "How warm the battery is", false),
                WidgetOption.Choice("every", "Read", listOf("1" to "Every second", "3" to "Every 3 s", "10" to "Every 10 s"), "3"),
            ),
        ),
        ToolWidgetKind(
            "note", "Quick note", "Tap to write",
            emptyList(),
        ),
    )

    /** Settings every widget has, whatever its kind. */
    val common = listOf(
        WidgetOption.Choice("size", "Size", listOf("small" to "Small", "normal" to "Normal", "large" to "Large"), "normal"),
        WidgetOption.Choice("opacity", "Floating see-through", listOf("1.0" to "Solid", "0.85" to "A little", "0.65" to "More"), "0.85"),
    )

    fun zoneName(zone: String): String = zones.firstOrNull { it.first == zone }?.second ?: zone.substringAfterLast('/').replace('_', ' ')

    /** The buttons a now playing widget shows, in order. */
    fun playingButtons(w: ToolWidget): List<String> = buildList {
        if (w.flag("prev", true)) add("prev")
        if (w.flag("skip", true)) add("back")
        if (w.flag("play", true)) add("toggle")
        if (w.flag("skip", true)) add("fwd")
        if (w.flag("next", true)) add("next")
        if (w.flag("quieter", false)) add("quieter")
        if (w.flag("louder", false)) add("louder")
        if (w.flag("download", false)) add("download")
    }

    /** The ones that matter most, when only [most] fit, still in their usual order. */
    fun fewButtons(all: List<String>, most: Int): List<String> {
        val first = listOf("toggle", "next", "prev", "fwd", "back", "louder", "quieter", "download").filter { it in all }.take(most)
        return all.filter { it in first }
    }

    /**
     * Which of the toolbar's widgets fit in [room] places, and whether each gets two of them,
     * which a now playing widget with buttons wants.
     */
    fun fitBar(list: List<ToolWidget>, room: Int): List<Pair<ToolWidget, Boolean>> {
        val bar = list.filter { it.place == "bar" }
        var spare = room - bar.size
        return bar.take(room.coerceAtLeast(0)).map { w ->
            val wide = spare > 0 && w.type == "playing" && w.flag("barButtons", false)
            if (wide) spare--
            w to wide
        }
    }

    fun byType(type: String) = list.firstOrNull { it.type == type }

    fun make(type: String, place: String): ToolWidget {
        val kind = byType(type) ?: list.first()
        val config = HashMap<String, Any>()
        for (o in kind.options + common) when (o) {
            is WidgetOption.Toggle -> config[o.key] = o.default
            is WidgetOption.Choice -> config[o.key] = o.default
            is WidgetOption.Pick -> config[o.key] = o.default
        }
        return ToolWidget("w" + System.nanoTime().toString(36), kind.type, place, config = config)
    }
}
