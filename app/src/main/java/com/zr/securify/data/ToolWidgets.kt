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

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("type", type); put("place", place); put("x", x.toDouble()); put("y", y.toDouble())
        put("c", JSONObject().apply { config.forEach { (k, v) -> put(k, v) } })
    }

    companion object {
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
}

/** A kind of widget: its name, what it shows and what can be changed. Add new kinds here. */
class ToolWidgetKind(val type: String, val label: String, val about: String, val options: List<WidgetOption>)

object ToolWidgetKinds {
    val list = listOf(
        ToolWidgetKind(
            "speed", "Network speed", "How fast secur-ify is downloading and uploading right now",
            listOf(
                WidgetOption.Choice("show", "Show", listOf("both" to "Down and up", "down" to "Down", "up" to "Up"), "both"),
                WidgetOption.Choice("unit", "Units", listOf("bytes" to "KB/s, MB/s", "bits" to "Kbps, Mbps"), "bytes"),
                WidgetOption.Toggle("graph", "Small graph", "The last 30 seconds behind the numbers", true),
                WidgetOption.Toggle("arrows", "Arrows", "Down and up arrows by the numbers", true),
            ),
        ),
        ToolWidgetKind(
            "ip", "Country and IP", "The country and IP address sites see for the tab you're on",
            listOf(
                WidgetOption.Toggle("flag", "Flag", null, true),
                WidgetOption.Toggle("code", "Country code", "Like MY or DE", true),
                WidgetOption.Toggle("ip", "IP address", null, true),
                WidgetOption.Toggle("name", "Country name", "Only when floating", false),
                WidgetOption.Choice("refresh", "Check again", listOf("5" to "Every 5 min", "15" to "Every 15 min", "0" to "Only when the route changes"), "15"),
            ),
        ),
        ToolWidgetKind(
            "media", "Slideshow", "Your photos and videos playing in the toolbar or over the page",
            listOf(
                WidgetOption.Choice("shape", "Shape", listOf("wide" to "Wide", "square" to "Square", "tall" to "Tall"), "wide"),
            ),
        ),
    )

    /** Settings every widget has, whatever its kind. */
    val common = listOf(
        WidgetOption.Choice("size", "Size", listOf("small" to "Small", "normal" to "Normal", "large" to "Large"), "normal"),
        WidgetOption.Choice("opacity", "Floating see-through", listOf("1.0" to "Solid", "0.85" to "A little", "0.65" to "More"), "0.85"),
    )

    fun byType(type: String) = list.firstOrNull { it.type == type }

    fun make(type: String, place: String): ToolWidget {
        val kind = byType(type) ?: list.first()
        val config = HashMap<String, Any>()
        for (o in kind.options + common) when (o) {
            is WidgetOption.Toggle -> config[o.key] = o.default
            is WidgetOption.Choice -> config[o.key] = o.default
        }
        return ToolWidget("w" + System.nanoTime().toString(36), kind.type, place, config = config)
    }
}
