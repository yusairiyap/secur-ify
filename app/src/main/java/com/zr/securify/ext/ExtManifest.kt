package com.zr.securify.ext

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

internal fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { opt(it) as? String }
private fun JSONObject.text(key: String): String? = (opt(key) as? String)?.takeIf { it.isNotBlank() }

/** Scripts and styles an extension puts on pages. The rules are regular expressions from [UrlRules]. */
class ContentScript(
    val patterns: List<String>, val matches: List<String>, val excludes: List<String>, val globs: List<String>, val notGlobs: List<String>,
    val js: List<String>, val css: List<String>, val runAt: String, val allFrames: Boolean, val mainWorld: Boolean,
)

/** An extension's own words in the phone's language. */
class Messages(val all: JSONObject) {
    fun of(text: String): String = Regex("__MSG_([A-Za-z0-9_@]+)__").replace(text) { m -> find(m.groupValues[1]) ?: "" }

    fun find(name: String): String? {
        val key = all.keys().asSequence().firstOrNull { it.equals(name, true) } ?: return null
        val o = all.optJSONObject(key) ?: return null
        val holes = o.optJSONObject("placeholders")
        return Regex("\\$([A-Za-z0-9_@]+)\\$").replace(o.optString("message")) { m ->
            holes?.keys()?.asSequence()?.firstOrNull { it.equals(m.groupValues[1], true) }?.let { holes.optJSONObject(it)?.optString("content") } ?: ""
        }
    }

    companion object {
        /** The phone's language first, then the same language elsewhere, then the extension's own. */
        fun load(dir: File, fallback: String?, locale: Locale): Messages {
            val out = JSONObject()
            val names = listOfNotNull(fallback, locale.language, if (locale.country.isEmpty()) null else "${locale.language}_${locale.country}").distinct()
            for (n in names) {
                val f = File(dir, "_locales/$n/messages.json").takeIf { it.isFile && n.matches(Regex("[A-Za-z0-9_-]+")) } ?: continue
                val o = runCatching { JSONObject(f.readText().removePrefix("\uFEFF")) }.getOrNull() ?: continue
                for (k in o.keys()) out.put(k, o.get(k))
            }
            return Messages(out)
        }
    }
}

/** What an extension says about itself, for both generations of Chrome's format. */
class ExtManifest(val raw: JSONObject, words: Messages) {
    val version3 = raw.optInt("manifest_version", 2) >= 3
    val name = words.of(raw.optString("name")).trim().ifEmpty { "Extension" }.take(80)
    val about = words.of(raw.optString("description")).trim()
    val version = raw.optString("version", "0")
    val home = raw.text("homepage_url")

    private val action = raw.optJSONObject("action") ?: raw.optJSONObject("browser_action") ?: raw.optJSONObject("page_action")
    val hasAction = action != null
    val popup = action?.text("default_popup")?.trimStart('/')
    val actionTitle = action?.text("default_title")?.let { words.of(it) }
    val icon: String? = best(raw.optJSONObject("icons")) ?: best(action?.optJSONObject("default_icon")) ?: action?.text("default_icon")?.trimStart('/')
    val options: String? = (raw.optJSONObject("options_ui")?.text("page") ?: raw.text("options_page"))?.trimStart('/')
    val panel: String? = raw.optJSONObject("side_panel")?.text("default_path")?.trimStart('/')

    private val background = raw.optJSONObject("background")
    val worker = background?.text("service_worker")?.trimStart('/')
    val workerModule = background?.optString("type") == "module"
    val backgroundPage = background?.text("page")?.trimStart('/')
    val backgroundScripts = background?.optJSONArray("scripts").strings().map { it.trimStart('/') }
    val hasBackground = worker != null || backgroundPage != null || backgroundScripts.isNotEmpty()

    /** Older extensions expect their background page to stay; newer ones to come and go. */
    val stays = !version3 && background?.optBoolean("persistent", true) == true

    private val asked = raw.optJSONArray("permissions").strings()
    private fun isHost(s: String) = "://" in s || s == "<all_urls>"
    val permissions: Set<String> = asked.filterNot(::isHost).toSet()
    val hosts: List<String> = (raw.optJSONArray("host_permissions").strings() + asked.filter(::isHost)).distinct()
    val optional: Set<String> = (raw.optJSONArray("optional_permissions").strings() + raw.optJSONArray("optional_host_permissions").strings()).toSet()

    val scripts: List<ContentScript> = raw.optJSONArray("content_scripts").let { a ->
        if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { script(it) }.filter { it.matches.isNotEmpty() }
    }

    /** Files pages may load, each with the pages allowed to. */
    class Shared(val files: List<String>, val pages: List<String>)
    val shared: List<Shared> = raw.optJSONArray("web_accessible_resources").let { a ->
        if (a == null) return@let emptyList()
        val plain = a.strings()
        if (plain.isNotEmpty()) return@let listOf(Shared(plain.map { UrlRules.globs(it.trimStart('/')) }, listOf("^https?://")))
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { o ->
            Shared(o.optJSONArray("resources").strings().map { UrlRules.globs(it.trimStart('/')) }, o.optJSONArray("matches").strings().mapNotNull(UrlRules::match))
        }
    }

    val blockLists: List<Pair<String, String>> = raw.optJSONObject("declarative_net_request")?.optJSONArray("rule_resources").let { a ->
        if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optBoolean("enabled", true) }.map { it.optString("id") to it.optString("path").trimStart('/') }
    }

    /** The rules for extension pages. What the extension asks for, or Chrome's own: only its own scripts. */
    val pagePolicy: String = when (val p = raw.opt("content_security_policy")) {
        is String -> p
        is JSONObject -> p.text("extension_pages")
        else -> null
    } ?: "script-src 'self' 'wasm-unsafe-eval'; object-src 'self'"
    val sandboxed: List<String> = raw.optJSONObject("sandbox")?.optJSONArray("pages").strings().map { it.trimStart('/') }

    companion object {
        private fun best(o: JSONObject?): String? =
            o?.keys()?.asSequence()?.mapNotNull { k -> k.toIntOrNull()?.let { it to o.optString(k) } }?.sortedBy { it.first }?.toList()
                ?.let { l -> (l.firstOrNull { it.first >= 96 } ?: l.lastOrNull())?.second }?.trimStart('/')?.ifEmpty { null }

        /** One entry of `content_scripts`, or one registered while running. */
        fun script(o: JSONObject): ContentScript {
            val patterns = o.optJSONArray("matches").strings()
            return ContentScript(
                patterns, patterns.mapNotNull(UrlRules::match), (o.optJSONArray("exclude_matches") ?: o.optJSONArray("excludeMatches")).strings().mapNotNull(UrlRules::match),
                o.optJSONArray("include_globs").strings().map(UrlRules::globs), o.optJSONArray("exclude_globs").strings().map(UrlRules::globs),
                o.optJSONArray("js").strings().map { it.trimStart('/') }, o.optJSONArray("css").strings().map { it.trimStart('/') },
                o.optString("run_at").ifEmpty { o.optString("runAt") }.ifEmpty { "document_idle" }, o.optBoolean("all_frames") || o.optBoolean("allFrames"), o.optString("world") == "MAIN",
            )
        }

        fun load(dir: File, locale: Locale = Locale.getDefault()): Pair<ExtManifest, Messages> {
            val f = File(dir, "manifest.json")
            if (!f.isFile) throw ExtProblem("There's no extension in this file")
            val raw = runCatching { JSONObject(f.readText().removePrefix("\uFEFF")) }.getOrNull() ?: throw ExtProblem("This extension's description can't be read")
            if (raw.has("theme")) throw ExtProblem("This is a Chrome theme. secur-ify has its own themes")
            if (raw.has("app")) throw ExtProblem("This is a Chrome app, which no browser runs anymore")
            val words = Messages.load(dir, raw.text("default_locale"), locale)
            return ExtManifest(raw, words) to words
        }
    }

    /** One line about what it may do. [strong] ones reach what you read and type. */
    class Ask(val key: String, val words: String, val strong: Boolean)

    fun asks(): List<Ask> = buildList {
        val everywhere = (hosts + scripts.flatMap { it.patterns }).distinct()
        val open = everywhere.any { UrlRules.origins(listOf(it)) == setOf("*") }
        if (open) add(Ask("hosts", "Read and change every page you open", true))
        else if (everywhere.isNotEmpty()) {
            val names = everywhere.mapNotNull { Regex("://(?:\\*\\.)?([^/:]+)").find(it)?.groupValues?.get(1) }.distinct()
            add(Ask("hosts", "Read and change " + names.take(3).joinToString(", ") + if (names.size > 3) " and ${names.size - 3} more" else "", true))
        }
        for (p in permissions) when (p) {
            "tabs", "webNavigation" -> if (none { it.key == "tabs" }) add(Ask("tabs", "See the pages in your tabs", true))
            "cookies" -> add(Ask(p, "Read and change cookies on its sites", true))
            "history" -> add(Ask(p, "See your history", true))
            "bookmarks" -> add(Ask(p, "See your bookmarks", true))
            "downloads" -> add(Ask(p, "Download files", false))
            "clipboardRead" -> add(Ask(p, "Read what you copied", true))
            "notifications" -> add(Ask(p, "Show messages", false))
        }
    }

    /** What it wants that a phone browser can't give it, in a few words each. */
    fun gaps(): List<String> = buildList {
        val all = permissions + optional
        if ("webRequestBlocking" in all || "webRequest" in all && !version3) add("Can't change requests as they load")
        if ("nativeMessaging" in permissions) add("Can't talk to other programs")
        if ("debugger" in permissions) add("Can't use developer access")
        if ("proxy" in permissions) add("Can't change the network")
        if ("tabCapture" in permissions || "desktopCapture" in permissions) add("Can't record tabs")
        if ("identity" in permissions) add("Signing in with Google may not work")
        if (raw.has("devtools_page")) add("No developer tools page")
        if (raw.has("chrome_url_overrides")) add("Can't replace the new tab page")
    }
}
