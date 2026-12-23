package com.zr.securify.ext

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Writes the JavaScript that goes into pages: the app's own part, its facts, then the extension's files. */
object ExtBuild {
    /** What both ends of the bridge know: its name, and a word only the extension's own scripts can say. */
    class Bridge(val name: String, val key: String)

    private fun q(s: String) = JSONObject.quote(s)

    fun facts(e: Ext, b: Bridge, kind: String, open: Boolean, secure: Boolean, bare: Boolean = false, scripts: List<ContentScript> = emptyList(), locale: Locale = Locale.getDefault()): JSONObject {
        val m = e.manifest
        // Names of words count the same in capitals or not.
        val words = JSONObject().also { w -> for (k in e.words.all.keys()) w.put(k.lowercase(), e.words.all.get(k)) }
        return JSONObject().put("b", b.name).put("k", b.key).put("id", e.id).put("kind", kind).put("open", open).put("secure", secure).put("inSecure", e.secure)
            .put("bare", bare).put("off", JSONArray(e.off)).put("v3", m.version3).put("perms", JSONArray((m.permissions + e.granted).toList())).put("hosts", JSONArray(e.hosts))
            .put("lang", locale.toLanguageTag()).put("rtl", android.text.TextUtils.getLayoutDirectionFromLocale(locale) == android.view.View.LAYOUT_DIRECTION_RTL)
            .put("words", words.toString()).put("manifest", m.raw.toString()).put("script", m.worker ?: JSONObject.NULL)
            .put("scripts", JSONArray(scripts.map { rules(it) }))
    }

    fun rules(s: ContentScript): JSONObject = JSONObject().put("m", JSONArray(s.matches)).put("x", JSONArray(s.excludes)).put("g", JSONArray(s.globs)).put("y", JSONArray(s.notGlobs)).put("f", s.allFrames).put("at", s.runAt)

    /** Content scripts of one extension. A semicolon and a new line between files keep one's ending out of the next. */
    fun content(library: String, facts: JSONObject, scripts: List<Pair<String?, String?>>): String = buildString {
        append("(function(){").append(library).append("\nvar X=securifyExt(").append(facts).append(");if(!X)return;\n")
        scripts.forEachIndexed { i, (css, js) ->
            append("X.run(").append(i).append(',').append(if (css == null) "null" else q(css)).append(',')
            if (js == null) append("null") else append("function(chrome,browser){\n;").append(js).append("\n}")
            append(");\n")
        }
        append("})();")
    }

    fun page(library: String, facts: JSONObject): String = "(function(){$library\nsecurifyExt($facts)})();"

    /** One entry for the page's own world, where an extension gets no chrome.* at all. */
    fun main(s: ContentScript, off: List<String>, js: String): String =
        "(function(){var m=${rules(s)},off=${JSONArray(off)},h=location.hostname,u=String(location.href).split('#')[0],t=true;try{t=top===window}catch(e){t=false}" +
            "function z(l){return l.some(function(r){return new RegExp(r).test(u)})}" +
            "if(!t&&!m.f||!z(m.m)||z(m.x)||m.g.length&&!z(m.g)||z(m.y)||off.some(function(s){return h===s||h.endsWith('.'+s)}))return;" +
            "function go(){\n;$js\n}\nif(m.at==='document_start'||document.readyState!=='loading')go.call(window);else document.addEventListener('DOMContentLoaded',function(){go.call(window)},{once:true})})();"

    /** What Greasy Fork looks for before it lets a script be added. Answers only for scripts that came from there. */
    fun shop(have: List<UserScript>): String {
        val list = JSONObject()
        for (s in have) list.put("${s.meta.space}\n${s.meta.plainName}", s.version)
        return "(function(){try{if(!window.external||external.Violentmonkey)return;var have=$list;" +
            "Object.defineProperty(external,'Violentmonkey',{value:{version:'2.0.0',isInstalled:function(name,space){var k=space+'\\n'+name;return Promise.resolve(Object.prototype.hasOwnProperty.call(have,k)?have[k]:null)}}})}catch(e){}})();"
    }

    /**
     * A userscript with everything it needs in one piece, so it can start before the page does.
     * [parts] are the files its header names, by address.
     */
    fun script(library: String, s: UserScript, b: Bridge?, values: JSONObject, parts: JSONObject): String {
        val m = s.meta
        val plain = m.grants.isEmpty() || m.grants == setOf("none")
        val texts = JSONObject()
        for ((n, u) in m.resources) parts.optJSONObject(u)?.let { p -> texts.put(n, JSONObject().put("type", p.optString("type")).put("data", p.optString("data")).put("text", p.optString("text"))) }
        val about = JSONObject().put("name", m.plainName).put("namespace", m.space).put("version", m.version).put("description", m.about).put("author", m.author)
            .put("matches", JSONArray(m.matches)).put("includes", JSONArray(m.includes)).put("grant", JSONArray(m.grants.toList())).put("requires", JSONArray(m.requires))
            .put("resources", JSONArray(m.resources.map { JSONObject().put("name", it.key).put("url", it.value) })).put("run-at", m.runAt.replace('_', '-')).put("noframes", !m.framesToo)
        val info = JSONObject().put("script", about).put("scriptHandler", "secur-ify").put("version", "1.0").put("scriptWillUpdate", !s.edited).put("scriptMetaStr", "")
        val facts = JSONObject().put("b", b?.name ?: "").put("k", b?.key ?: "").put("rules", JSONArray(m.rules)).put("not", JSONArray(m.excludes)).put("off", JSONArray(s.off)).put("frames", m.framesToo)
            .put("at", m.runAt).put("grants", JSONArray(m.grants.toList())).put("info", info).put("values", values).put("texts", texts)
        val need = m.requires.mapNotNull { parts.optJSONObject(it)?.optString("text") }.joinToString("\n;\n")
        val names = listOf(
            "GM_getValue", "GM_setValue", "GM_deleteValue", "GM_listValues", "GM_getValues", "GM_setValues", "GM_deleteValues", "GM_addValueChangeListener", "GM_removeValueChangeListener", "GM_xmlhttpRequest", "GM_addStyle", "GM_addElement",
            "GM_openInTab", "GM_setClipboard", "GM_notification", "GM_download", "GM_registerMenuCommand", "GM_unregisterMenuCommand", "GM_getResourceText", "GM_getResourceURL", "GM_log",
        )
        return buildString {
            append("(function(){").append(library).append("\nvar X=securifyScript(").append(facts).append(");if(!X)return;\nX.run(function(){(function(GM,GM_info,unsafeWindow")
            if (!plain) { append(",close,").append(names.joinToString(",")) }
            append("){\n;").append(need).append("\n;").append(s.code).append("\n}).call(window,X.GM,X.info,window")
            if (!plain) { append(",X.close,").append(names.joinToString(",") { "X.old.$it" }) }
            append(")})})();")
        }
    }
}
