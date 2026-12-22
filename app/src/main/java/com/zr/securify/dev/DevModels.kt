package com.zr.securify.dev

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

// ---- Elements ---------------------------------------------------------------------

/** One node of the page's element tree. Children arrive the first time it's opened. */
@Stable
class DomNode(val id: Int, val type: Int, val name: String, value: String, val parent: DomNode?, val label: String = "") {
    var value by mutableStateOf(value)
    var attrs by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var children by mutableStateOf<List<DomNode>?>(null)
    var childCount by mutableStateOf(0)
    var open by mutableStateOf(false)
    /** Whether the engine has sent the plain children; a component's inside can arrive before them. */
    var loaded = false

    val isElement get() = type == 1
    val hasChildren get() = children?.isNotEmpty() ?: (childCount > 0)

    /** An element whose only child is a little text, shown on one line. */
    val inlineText: String?
        get() = children?.singleOrNull()?.takeIf { it.type == 3 && it.value.length <= 120 }?.value

    fun attr(name: String): String? = attrs.firstOrNull { it.first == name }?.second

    /** The way a stylesheet would name it: tag#id.class. */
    val selector: String
        get() = buildString {
            append(name)
            attr("id")?.takeIf { it.isNotBlank() }?.let { append('#').append(it) }
            attr("class")?.split(' ', '\n', '\t')?.filter { it.isNotBlank() }?.take(3)?.forEach { append('.').append(it) }
        }

    companion object {
        fun attrsOf(a: JSONArray?): List<Pair<String, String>> =
            if (a == null) emptyList() else (0 until a.length() / 2).map { a.optString(it * 2) to a.optString(it * 2 + 1) }
    }
}

/** A line of the drawn tree: a node, or the closing tag of an open one. */
class DomRow(val node: DomNode, val depth: Int, val closing: Boolean) {
    val key get() = if (closing) "c${node.id}" else "o${node.id}"
}

/** One "name: value" in a style rule. [index] is its place in the rule, for editing. */
class StyleProp(
    val index: Int, val name: String, val value: String,
    val important: Boolean, val disabled: Boolean, val overridden: Boolean,
    /** Doesn't reach the picked element, but must stay in the rule when another line changes. */
    val hidden: Boolean = false,
)

/** One style rule that applies to the picked element. */
class StyleRule(
    val selector: String, val origin: String, val media: String?, val inheritedFrom: String?,
    val sheetId: String?, val range: JSONObject?, val props: List<StyleProp>,
) {
    val shown = props.filter { !it.hidden }
    val editable get() = sheetId != null && range != null && origin != "user-agent"
}

/** The element's box: each edge as top, right, bottom, left. */
class BoxSizes(val margin: List<Int>, val border: List<Int>, val padding: List<Int>, val width: Int, val height: Int)

object Styles {
    /** Reads the engine's answer into rules, strongest first, marking what a stronger rule beats. */
    fun parse(o: JSONObject, ancestors: List<String>): List<StyleRule> {
        val out = ArrayList<StyleRule>()
        // Names already set by a stronger rule; "!important" beats a plain one wherever it is.
        val important = HashSet<String>()
        collect(o) { style -> each(style) { p -> if (p.optBoolean("important") && !p.optBoolean("disabled")) important.add(p.optString("name")) } }
        val taken = HashSet<String>()
        fun rule(style: JSONObject, selector: String, origin: String, media: String?, from: String?) {
            val props = ArrayList<StyleProp>()
            val list = style.optJSONArray("cssProperties") ?: JSONArray()
            for (i in 0 until list.length()) {
                val p = list.getJSONObject(i)
                val written = p.has("range")
                // The parts a shorthand was spread into have no text of their own.
                if (!written && origin != "user-agent") continue
                if (p.optBoolean("implicit")) continue
                val name = p.optString("name")
                val hidden = from != null && name !in INHERITED && !name.startsWith("--")
                val off = p.optBoolean("disabled")
                val imp = p.optBoolean("important")
                val bad = p.has("parsedOk") && !p.optBoolean("parsedOk")
                // Within one rule the later of two wins.
                val beaten = !off && (bad || name in taken || (!imp && name in important) || laterSame(list, i, name))
                props.add(StyleProp(i, name, p.optString("value").removeSuffix("!important").trim(), imp, off, beaten, hidden))
            }
            props.filter { !it.disabled && !it.overridden && !it.hidden }.forEach { taken.add(it.name) }
            if (props.isNotEmpty() || selector == INLINE) {
                out.add(StyleRule(selector, origin, media, from, style.optString("styleSheetId").ifEmpty { null }, style.optJSONObject("range"), props))
            }
        }
        fun matches(a: JSONArray?, from: String?) {
            if (a == null) return
            for (i in a.length() - 1 downTo 0) {
                val r = a.getJSONObject(i).optJSONObject("rule") ?: continue
                val m = r.optJSONArray("media")
                val media = if (m == null || m.length() == 0) null else (0 until m.length()).joinToString(" and ") { m.getJSONObject(it).optString("text") }
                rule(r.getJSONObject("style"), r.optJSONObject("selectorList")?.optString("text").orEmpty(), r.optString("origin"), media, from)
            }
        }
        o.optJSONObject("inlineStyle")?.let { rule(it, INLINE, "inline", null, null) }
        matches(o.optJSONArray("matchedCSSRules"), null)
        o.optJSONObject("attributesStyle")?.let { rule(it, "Attributes", "user-agent", null, null) }
        val up = o.optJSONArray("inherited") ?: JSONArray()
        for (i in 0 until up.length()) {
            val from = ancestors.getOrNull(i) ?: "parent"
            val e = up.getJSONObject(i)
            e.optJSONObject("inlineStyle")?.let { if (it.optString("cssText").isNotBlank()) rule(it, INLINE, "inline", null, from) }
            matches(e.optJSONArray("matchedCSSRules"), from)
        }
        // A rule from higher up with nothing that carries down has nothing to say.
        return out.filter { it.inheritedFrom == null || it.shown.isNotEmpty() }
    }

    private fun laterSame(list: JSONArray, i: Int, name: String): Boolean {
        val imp = list.getJSONObject(i).optBoolean("important")
        for (j in i + 1 until list.length()) {
            val p = list.getJSONObject(j)
            if (p.has("range") && !p.optBoolean("disabled") && p.optString("name") == name && (p.optBoolean("important") || !imp)) return true
        }
        return false
    }

    private fun collect(o: JSONObject, f: (JSONObject) -> Unit) {
        o.optJSONObject("inlineStyle")?.let(f)
        o.optJSONArray("matchedCSSRules")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).optJSONObject("rule")?.optJSONObject("style")?.let(f) }
    }

    private fun each(style: JSONObject, f: (JSONObject) -> Unit) {
        val l = style.optJSONArray("cssProperties") ?: return
        for (i in 0 until l.length()) f(l.getJSONObject(i))
    }

    /** A rule's text again with one line changed ([edit] null removes it) or, past the end, added. */
    fun rewrite(rule: StyleRule, index: Int?, edit: String?): String {
        val lines = rule.props.mapNotNull { p -> if (p.index == index) edit else line(p) }.toMutableList()
        if (index == null && edit != null) lines.add(edit)
        return lines.joinToString("\n  ", prefix = "\n  ", postfix = "\n")
    }

    /** A property as written in a rule; one that's switched off is kept inside a comment. */
    fun line(p: StyleProp, off: Boolean = p.disabled): String {
        val plain = "${p.name}: ${p.value}${if (p.important) " !important" else ""};"
        return if (off) "/* $plain */" else plain
    }

    const val INLINE = "element.style"

    /** The properties children take from their parents. */
    private val INHERITED = setOf(
        "color", "cursor", "direction", "font", "font-family", "font-size", "font-style", "font-variant", "font-weight", "font-stretch",
        "letter-spacing", "line-height", "list-style", "list-style-type", "list-style-position", "list-style-image", "quotes",
        "text-align", "text-indent", "text-transform", "text-shadow", "text-size-adjust", "-webkit-text-size-adjust", "visibility",
        "white-space", "word-break", "word-spacing", "word-wrap", "overflow-wrap", "hyphens", "tab-size", "writing-mode",
        "border-collapse", "border-spacing", "caption-side", "empty-cells", "orphans", "widows", "-webkit-font-smoothing",
        "pointer-events", "color-scheme", "accent-color", "caret-color", "fill", "stroke", "user-select",
    )
}

// ---- Console ----------------------------------------------------------------------

/** A value the page handed over: text for simple ones, something to open for objects. */
class JsValue(val text: String, val type: String, val subtype: String, val objectId: String?) {
    companion object {
        fun of(o: JSONObject): JsValue {
            val type = o.optString("type")
            val sub = o.optString("subtype")
            val text = when {
                type == "undefined" -> "undefined"
                sub == "null" -> "null"
                o.has("unserializableValue") -> o.optString("unserializableValue")
                type == "string" -> o.optString("value")
                o.has("value") && type != "object" -> o.get("value").toString()
                o.has("preview") -> preview(o.getJSONObject("preview"), o.optString("description"))
                type == "function" -> o.optString("description").lineSequence().first().take(120)
                else -> o.optString("description").ifEmpty { o.opt("value")?.toString() ?: type }
            }
            return JsValue(text, type, sub, o.optString("objectId").ifEmpty { null })
        }

        private fun preview(p: JSONObject, description: String): String {
            val sub = p.optString("subtype")
            if (sub == "error" || sub == "node" || sub == "date" || sub == "regexp") return description
            val props = p.optJSONArray("properties") ?: JSONArray()
            val list = sub == "array" || sub == "typedarray"
            val parts = (0 until props.length()).map { i ->
                val q = props.getJSONObject(i)
                val v = q.optString("value").let { if (q.optString("type") == "string") "\"$it\"" else it.ifEmpty { q.optString("type") } }
                if (list) v else "${q.optString("name")}: $v"
            }
            val more = if (p.optBoolean("overflow")) ", …" else ""
            val body = parts.joinToString(", ") + more
            return when {
                list -> (if (description.isNotEmpty()) "$description " else "") + "[$body]"
                description == "Object" || description.isEmpty() -> "{$body}"
                else -> "$description {$body}"
            }
        }
    }
}

enum class LogLevel { INPUT, RESULT, VERBOSE, INFO, WARNING, ERROR }

class LogLine(
    val key: Long, val level: LogLevel, val values: List<JsValue>,
    val source: String?, val stack: List<String>, val time: Long,
) {
    /** How many times in a row the page said this. */
    var times by mutableStateOf(1)
    val text = values.joinToString(" ") { it.text }
}

object Logs {
    /** Fills in "%s"-style markers the way the console does, dropping "%c" styling. */
    fun format(values: List<JsValue>): List<JsValue> {
        val first = values.firstOrNull() ?: return values
        if (first.type != "string" || !first.text.contains('%') || values.size < 2) return values
        val rest = values.drop(1).toMutableList()
        val s = first.text
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '%' || i + 1 >= s.length) { out.append(c); i++; continue }
            when (val k = s[i + 1]) {
                '%' -> out.append('%')
                'c' -> if (rest.isNotEmpty()) rest.removeAt(0) else out.append("%c")
                's', 'o', 'O', 'd', 'i', 'f' -> if (rest.isEmpty()) out.append('%').append(k) else {
                    val v = rest.removeAt(0).text
                    out.append(if (k == 'd' || k == 'i') v.toDoubleOrNull()?.toLong()?.toString() ?: "NaN" else v)
                }
                else -> out.append('%').append(k)
            }
            i += 2
        }
        return listOf(JsValue(out.toString(), "string", "", null)) + rest
    }
}

// ---- Network ----------------------------------------------------------------------

enum class NetKind(val label: String) {
    DOC("Pages"), FETCH("Fetch"), JS("Scripts"), CSS("Styles"), IMG("Pictures"), MEDIA("Media"), FONT("Fonts"), WS("Sockets"), OTHER("Other");

    companion object {
        fun of(type: String) = when (type) {
            "Document" -> DOC
            "XHR", "Fetch", "EventSource", "Preflight" -> FETCH
            "Script" -> JS
            "Stylesheet" -> CSS
            "Image" -> IMG
            "Media", "TextTrack" -> MEDIA
            "Font" -> FONT
            "WebSocket" -> WS
            else -> OTHER
        }
    }
}

class WsFrame(val sent: Boolean, val text: String, val time: Double)

/** One request the page made. Its answer fills in as it arrives. */
@Stable
class NetEntry(val key: Long, val requestId: String, val url: String, val method: String, val kind: NetKind, val start: Double, val wallStart: Double) {
    var requestHeaders by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var postData by mutableStateOf<String?>(null)
    var initiator: String? = null
    var status by mutableStateOf(0)
    var statusText by mutableStateOf("")
    var mime by mutableStateOf("")
    var responseHeaders by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var protocol by mutableStateOf("")
    var address by mutableStateOf("")
    var cached by mutableStateOf(false)
    var secure by mutableStateOf<String?>(null)
    var responded by mutableStateOf(0.0)
    var end by mutableStateOf(0.0)
    var size by mutableStateOf(0L)
    /** Unpacked size, counted as the data comes in. */
    var bodySize by mutableStateOf(0L)
    var error by mutableStateOf<String?>(null)
    var timing: JSONObject? = null
    var frames by mutableStateOf<List<WsFrame>>(emptyList())

    val done get() = end > 0
    val failed get() = error != null || status >= 400
    val millis: Double? get() = if (done) (end - start) * 1000 else null

    /** The last part of the address, which is what tells requests apart. */
    val name: String
        get() {
            if (url.startsWith("data:")) return url.take(40)
            val noHash = url.substringBefore('#')
            val query = noHash.substringAfter('?', "")
            val path = noHash.substringBefore('?').trimEnd('/')
            val last = path.substringAfterLast('/')
            return last + if (query.isEmpty()) "" else "?$query"
        }
    val host: String get() = url.substringAfter("://", "").substringBefore('/').substringBefore('?')
}

/** Requests written out for other tools. */
object NetExport {
    private fun shell(s: String) = "'" + s.replace("'", "'\\''") + "'"

    fun curl(e: NetEntry): String = buildString {
        append("curl ").append(shell(e.url))
        if (e.method != "GET" || e.postData != null) append(" \\\n  -X ").append(shell(e.method))
        for ((k, v) in e.requestHeaders) if (!k.startsWith(":") && !k.equals("content-length", true) && !k.equals("accept-encoding", true)) {
            append(" \\\n  -H ").append(shell("$k: $v"))
        }
        e.postData?.let { append(" \\\n  --data-raw ").append(shell(it)) }
        append(" \\\n  --compressed")
    }

    fun fetch(e: NetEntry): String {
        val o = JSONObject().put("method", e.method)
        val h = JSONObject()
        for ((k, v) in e.requestHeaders) if (!k.startsWith(":")) h.put(k, v)
        o.put("headers", h)
        e.postData?.let { o.put("body", it) }
        return "fetch(${JSONObject.quote(e.url)}, ${o.toString(2)});"
    }

    /** All of [list] as a HAR file, which desktop browsers and API tools open. */
    fun har(list: List<NetEntry>, iso: (Double) -> String): String {
        fun headers(l: List<Pair<String, String>>) = JSONArray().apply { l.forEach { put(JSONObject().put("name", it.first).put("value", it.second)) } }
        val entries = JSONArray()
        for (e in list) {
            val total = e.millis ?: 0.0
            val wait = if (e.responded > 0) (e.responded - e.start) * 1000 else total
            val query = JSONArray()
            e.url.substringBefore('#').substringAfter('?', "").split('&').filter { it.isNotEmpty() }
                .forEach { query.put(JSONObject().put("name", it.substringBefore('=')).put("value", it.substringAfter('=', ""))) }
            val request = JSONObject().put("method", e.method).put("url", e.url).put("httpVersion", e.protocol.ifEmpty { "unknown" })
                .put("headers", headers(e.requestHeaders)).put("queryString", query).put("cookies", JSONArray())
                .put("headersSize", -1).put("bodySize", e.postData?.toByteArray()?.size ?: 0)
            e.postData?.let { d ->
                val type = e.requestHeaders.firstOrNull { it.first.equals("content-type", true) }?.second.orEmpty()
                request.put("postData", JSONObject().put("mimeType", type).put("text", d))
            }
            val response = JSONObject().put("status", e.status).put("statusText", e.statusText).put("httpVersion", e.protocol.ifEmpty { "unknown" })
                .put("headers", headers(e.responseHeaders)).put("cookies", JSONArray())
                .put("content", JSONObject().put("size", e.bodySize).put("mimeType", e.mime))
                .put("redirectURL", e.responseHeaders.firstOrNull { it.first.equals("location", true) }?.second.orEmpty())
                .put("headersSize", -1).put("bodySize", e.size)
            entries.put(
                JSONObject().put("startedDateTime", iso(e.wallStart)).put("time", total).put("request", request).put("response", response)
                    .put("cache", JSONObject()).put("timings", JSONObject().put("send", 0).put("wait", wait).put("receive", (total - wait).coerceAtLeast(0.0))),
            )
        }
        return JSONObject().put(
            "log",
            JSONObject().put("version", "1.2").put("creator", JSONObject().put("name", "secur-ify").put("version", "1")).put("entries", entries),
        ).toString(2)
    }
}

// ---- Page files, storage and test conditions ------------------------------------------

class PageFile(val frameId: String, val url: String, val type: String, val mime: String)

class Cookie(val name: String, val value: String, val domain: String, val path: String, val notes: String)

/** What the page has stored on the phone. */
class Stored(
    val local: List<Pair<String, String>>, val session: List<Pair<String, String>>, val cookies: List<Cookie>,
    val databases: List<String>, val caches: List<String>, val workers: List<String>,
)

/** A screen the page can be laid out for. */
class DeviceSize(val name: String, val width: Int, val height: Int)

val DEVICES = listOf(
    DeviceSize("Small phone", 320, 568),
    DeviceSize("iPhone SE", 375, 667),
    DeviceSize("iPhone 16", 393, 852),
    DeviceSize("iPhone 16 Pro Max", 440, 956),
    DeviceSize("Pixel 9", 412, 923),
    DeviceSize("Galaxy S24", 360, 780),
    DeviceSize("Galaxy Z Fold, open", 673, 841),
    DeviceSize("iPad mini", 744, 1133),
    DeviceSize("iPad Pro 11", 834, 1194),
    DeviceSize("Galaxy Tab S9", 800, 1280),
    DeviceSize("Small laptop", 1280, 720),
    DeviceSize("Laptop", 1440, 900),
)

/** How fast the page's network is made to run: bytes a second and delay in milliseconds. */
enum class Throttle(val label: String, val down: Double, val up: Double, val delay: Int) {
    NONE("Full speed", -1.0, -1.0, 0),
    FAST_4G("Fast 4G", 9_000_000 / 8.0, 1_500_000 / 8.0, 60),
    SLOW_4G("Slow 4G", 1_600_000 / 8.0, 750_000 / 8.0, 150),
    SLOW_3G("3G", 500_000 / 8.0, 500_000 / 8.0, 400),
    OFFLINE("Offline", 0.0, 0.0, 0),
}

enum class Agent(val label: String, val text: String, val platform: String) {
    OWN("As it is", "", ""),
    CHROME_DESKTOP("Chrome on Windows", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36", "Win32"),
    SAFARI_MAC("Safari on Mac", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Safari/605.1.15", "MacIntel"),
    IPHONE("Safari on iPhone", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1", "iPhone"),
    FIREFOX("Firefox on Windows", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:141.0) Gecko/20100101 Firefox/141.0", "Win32"),
    GOOGLEBOT("Googlebot", "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)", ""),
}

/** A finding from the page check. */
class Finding(val good: Boolean, val title: String, val detail: String)

class PageReport(val numbers: List<Pair<String, String>>, val findings: List<Finding>, val info: List<Pair<String, String>>)
