package com.zr.securify.ext

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.zr.securify.Diag
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.UrlUtil
import com.zr.securify.data.Library
import com.zr.securify.web.BrowserHost
import com.zr.securify.web.Downloads
import com.zr.securify.web.Features
import com.zr.securify.web.TabHolder
import com.zr.securify.web.UserAgents
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

/** What extensions may ask of the browser around them. The screens answer it. */
interface ExtWorld {
    val library: Library
    fun tabs(): List<BrowserTab>
    fun active(): BrowserTab
    /** Opens an address, and returns its tab. */
    fun open(url: String, secure: Boolean, show: Boolean): BrowserTab
    fun go(tab: BrowserTab, url: String)
    fun show(tab: BrowserTab)
    fun close(tab: BrowserTab)
    fun say(from: Addon, title: String, text: String, onTap: () -> Unit)
    fun copy(text: String)
    /** One of an extension's own pages, in a panel. */
    fun page(ext: Ext, path: String)
    fun popup(ext: Ext)
    fun sure(from: Addon, title: String, text: String, yes: String, done: (Boolean) -> Unit)
}

/**
 * Runs extensions and userscripts for one window. It puts their scripts into tabs, keeps their
 * background pages, and answers the calls `ext.js` and `gm.js` make. All on the main thread, except
 * [intercept] and requests to the web.
 */
@SuppressLint("RequiresFeature")
class ExtHost(val browser: BrowserHost) {
    var world: ExtWorld? = null
    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newCachedThreadPool()
    private val activity get() = browser.activity

    /** WebView can keep an extension's scripts in a world of their own, out of the page's reach. */
    val apart: Boolean by lazy { runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.JS_INJECTION_IN_FRAME_AND_WORLD) }.getOrDefault(false) }
    val works: Boolean by lazy { Features.documentStart && WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) }

    private fun asset(name: String) = activity.assets.open("js/$name").bufferedReader().use { it.readText() }
    private val extJs by lazy { asset("ext.js") }
    private val gmJs by lazy { asset("gm.js") }

    private val bridges = HashMap<String, ExtBuild.Bridge>()
    /** Made up anew each time the app runs, so no page can learn them. */
    private fun bridge(a: Addon) = bridges.getOrPut(a.id) { ExtBuild.Bridge("_" + word(8), word(24)) }
    private fun word(n: Int): String { val r = java.security.SecureRandom(); return (1..n).map { 'a' + r.nextInt(26) }.joinToString("") }

    // ---- Scripts in tabs ----

    private class Put(val stamp: Int, val scripts: List<ScriptHandler>)
    private val inTabs = HashMap<String, HashMap<String, Put>>()

    /** One way for a script to talk to the app: a name only it knows, and the sites and world that have it. */
    data class Ear(val name: String, val at: Set<String>, val world: String? = null, val kind: String)
    /** What an addon puts into a tab. */
    private class Plan(val ears: List<Ear>, val scripts: (WebView) -> List<ScriptHandler>)
    /** The ones each tab's page view was made with. */
    private val ears = HashMap<String, HashSet<Ear>>()

    /**
     * Brings a tab's scripts up to date before a page loads. A script can be swapped at any time, but a way
     * to talk to the app is only ever put into a [fresh] page view: adding one to a view with a page in it,
     * from inside WebView's own calls, is the likeliest cause of WebView taking the whole app down.
     * True when something has to wait for a fresh view.
     */
    fun prepare(tab: TabHolder, fresh: Boolean = false): Boolean {
        val view = tab.webView ?: return false
        if (!works) return false
        val now = inTabs.getOrPut(tab.id) { HashMap() }
        val heard = ears.getOrPut(tab.id) { HashSet() }
        var waits = false
        // Greasy Fork asks the browser whether scripts can be added, and which ones are here already.
        if (!tab.secure && now[SHOP]?.stamp != ExtShelf.stamp) {
            now.remove(SHOP)?.let(::takeOut)
            runCatching { now[SHOP] = Put(ExtShelf.stamp, listOf(WebViewCompat.addDocumentStartJavaScript(view, ExtBuild.shop(ExtShelf.scripts.filter { "greasyfork.org/" in it.source }), setOf("https://greasyfork.org", "https://*.greasyfork.org")))) }
        }
        val want = if (tab.id in resting) emptyList() else (ExtShelf.exts + ExtShelf.scripts).filter { runs(it, tab.secure) }
        for (id in now.keys - SHOP - want.map { it.id }.toSet()) now.remove(id)?.let(::takeOut)
        for (a in want) {
            if (now[a.id]?.stamp == a.stamp) continue
            runCatching {
                val plan = if (a is Ext) plan(tab, a) else plan(a as UserScript)
                val more = plan.ears.filter { it !in heard }
                if (more.isNotEmpty() && !fresh) { waits = true; return@runCatching }
                for (e in more) { listen(tab, view, a.id, e); heard += e }
                now.remove(a.id)?.let(::takeOut)
                now[a.id] = Put(a.stamp, plan.scripts(view))
            }.onFailure { Diag.error("extensions", "Couldn't start ${a.name}", it); a.note("Couldn't start: ${it.message}") }
        }
        return waits
    }

    private fun listen(tab: TabHolder, view: WebView, id: String, e: Ear) {
        val hear = WebViewCompat.WebMessageListener { _, msg, from, top, reply ->
            // By ID, because an update puts a new one in its place.
            (ExtShelf.ext(id) ?: ExtShelf.script(id))?.let { hear(it, e.kind, msg.data, from, top, reply, tab, null) }
        }
        if (e.world == null) WebViewCompat.addWebMessageListener(view, e.name, e.at, hear)
        else WebViewCompat.addWebMessageListener(view, e.name, e.at, WebViewCompat.getExecutionWorld(view, e.world), hear)
    }

    /** Tabs whose page kept stopping, which go on without extensions until the app starts again. */
    private val resting = HashSet<String>()

    /** Leaves extensions out of a tab. False when there were none in it. */
    fun rest(tab: String): Boolean = inTabs[tab].orEmpty().keys.any { it != SHOP } && resting.add(tab)

    /** What runs in a tab, for the log. */
    fun names(tab: String): String = inTabs[tab].orEmpty().keys.mapNotNull { ExtShelf.ext(it)?.name ?: ExtShelf.script(it)?.name }.joinToString(", ")

    fun runs(a: Addon, secure: Boolean) = a.on && (!secure || a.secure)

    private fun takeOut(p: Put) = p.scripts.forEach { runCatching { it.remove() } }

    /** The tab's page view is gone, and everything in it. */
    fun detach(tab: String) {
        inTabs.remove(tab)
        ears.remove(tab)
        contexts.values.filter { it.tab == tab }.forEach { gone(it) }
    }

    private fun plan(tab: TabHolder, e: Ext): Plan {
        val m = e.manifest
        val b = bridge(e)
        val ears = ArrayList<Ear>()
        val scripts = ArrayList<(WebView) -> ScriptHandler>()
        val all = m.scripts + (registered[e.id]?.values ?: emptyList())
        val own = all.filter { !it.mainWorld || it.css.isNotEmpty() }
        // Extensions that work when tapped need a way into any page, though nothing runs there until then.
        val bare = e.may("scripting") || e.may("activeTab") || !m.version3 && (e.may("tabs") || m.hosts.isNotEmpty())
        fun text(list: List<String>): String? = if (list.isEmpty()) null else list.joinToString("\n;\n") { n -> e.file(n)?.readText()?.removePrefix("\uFEFF") ?: "".also { e.note("Missing file: $n") } }
        if (own.isNotEmpty() || bare) {
            val where = if (bare) setOf("*") else UrlRules.origins(own.flatMap { it.patterns })
            val world = if (apart) "ext_" + e.id else null
            ears += Ear(b.name, where, world, "content")
            scripts += { v ->
                val js = ExtBuild.content(extJs, ExtBuild.facts(e, b, "content", !apart, tab.secure, bare, own), own.map { s -> text(s.css)?.let { ExtFiles.css(e, it) } to if (s.mainWorld) null else text(s.js) })
                if (world == null) WebViewCompat.addDocumentStartJavaScript(v, js, where)
                else WebViewCompat.addJavaScriptOnEvent(v, js, WebViewCompat.INJECTION_EVENT_DOCUMENT_START, where, WebViewCompat.getExecutionWorld(v, world))
            }
        }
        for (s in all) if (s.mainWorld && s.js.isNotEmpty()) scripts += { v -> WebViewCompat.addDocumentStartJavaScript(v, ExtBuild.main(s, e.off, text(s.js).orEmpty()), UrlRules.origins(s.patterns)) }
        // Its own pages, shown by it inside a site's page.
        if (m.shared.isNotEmpty()) {
            val inner = ExtBuild.Bridge(b.name + "p", b.key)
            val at = setOf(ExtFiles.origin(e.id))
            ears += Ear(inner.name, at, null, "page")
            scripts += { v -> WebViewCompat.addDocumentStartJavaScript(v, ExtBuild.page(extJs, ExtBuild.facts(e, inner, "page", true, tab.secure)), at) }
        }
        return Plan(ears) { v -> scripts.map { it(v) } }
    }

    private fun plan(s: UserScript): Plan {
        val m = s.meta
        if (m.rules.isEmpty()) return Plan(emptyList()) { emptyList() }
        val talks = m.grants.isNotEmpty() && m.grants != setOf("none") || m.runAt == "menu"
        val b = if (talks) bridge(s) else null
        val world = if (m.apart && apart) "script_" + s.id else null
        return Plan(listOfNotNull(b?.let { Ear(it.name, m.origins, world, "script") })) { v ->
            val values = if (m.grants.isEmpty() || m.grants == setOf("none")) JSONObject() else ExtShelf.store(s).use { JSONObject(it.toString()) }
            val js = ExtBuild.script(gmJs, s, b, values, ExtShelf.parts(s))
            listOf(
                if (world == null) WebViewCompat.addDocumentStartJavaScript(v, js, m.origins)
                else WebViewCompat.addJavaScriptOnEvent(v, js, WebViewCompat.INJECTION_EVENT_DOCUMENT_START, m.origins, WebViewCompat.getExecutionWorld(v, world)),
            )
        }
    }

    /** Sets up one of an extension's own page views. */
    fun ownPage(view: WebView, e: Ext, page: ExtPage) {
        if (!works) return
        val b = bridge(e).let { ExtBuild.Bridge(it.name + "p", it.key) }
        val at = setOf(ExtFiles.origin(e.id))
        WebViewCompat.addWebMessageListener(view, b.name, at) { _, msg, from, top, reply -> hear(e, if (page.background) "background" else "page", msg.data, from, top, reply, null, page) }
        WebViewCompat.addDocumentStartJavaScript(view, ExtBuild.page(extJs, ExtBuild.facts(e, b, if (page.background) "background" else "page", true, false)), at)
    }

    /**
     * On WebView's own thread, for each thing a page loads: an extension's files, and its rules for what
     * to block. Null leaves the request alone.
     */
    fun intercept(tab: TabHolder, r: WebResourceRequest, page: String, kind: Int): WebResourceResponse? {
        val host = r.url.host ?: return null
        val id = ExtFiles.owner(host)
        if (id != null) {
            // Only what the extension shares with this page, and never as a page of its own.
            val e = ExtShelf.exts.toList().firstOrNull { it.id == id && runs(it, tab.secure) }
            val path = r.url.path.orEmpty().trimStart('/')
            val from = r.requestHeaders.entries.firstOrNull { it.key.equals("Referer", true) }?.value
            val inside = from != null && from.startsWith(ExtFiles.origin(id) + "/")
            val shared = e != null && !r.isForMainFrame && e.manifest.shared.any { s -> UrlRules.hits(s.files, path) && UrlRules.hits(s.pages, "https://$page/") }
            // A shared page brings its own scripts and pictures along.
            return if (e != null && !r.isForMainFrame && (shared || inside)) ExtFiles.answer(e, path, own = false) else ExtFiles.none()
        }
        if (r.isForMainFrame || rules.isEmpty()) return null
        for ((eid, set) in rules) {
            val e = ExtShelf.exts.toList().firstOrNull { it.id == eid } ?: continue
            if (runs(e, tab.secure) && !UrlRules.onSite(page, e.off) && set.blocks(r.url.toString(), host.lowercase(), page, kind)) return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), java.io.ByteArrayInputStream(ByteArray(0)))
        }
        return null
    }

    private val rules = java.util.concurrent.ConcurrentHashMap<String, NetRules>()

    // ---- Who's there ----

    /** One frame or page where an extension or script is running. */
    class Ctx(val id: String, val owner: Addon, val kind: String, val tab: String?, val page: ExtPage?, val url: String, val top: Boolean, val frame: Int, val reply: JavaScriptReplyProxy)

    private val contexts = LinkedHashMap<String, Ctx>()
    private var frames = 0
    private val numbers = HashMap<String, Int>()
    private var lastNumber = 0
    private fun number(tab: String): Int = numbers.getOrPut(tab) { ++lastNumber }
    private fun tabOf(n: Any?): BrowserTab? { val i = (n as? Number)?.toInt() ?: return null; return world?.tabs()?.firstOrNull { numbers[it.id] == i } }

    /**
     * WebView is still in the middle of its own work when a message arrives. An answer that closes the
     * tab or page it came from would pull it away from under WebView, which ends the app without a word,
     * so every message is handled a moment later.
     */
    private fun hear(a: Addon, kind: String, data: String?, from: Uri, top: Boolean, reply: JavaScriptReplyProxy, tab: TabHolder?, page: ExtPage?) {
        val view = tab?.webView
        main.post { if (page?.closed != true && (tab == null || tab.webView === view && view != null)) heard(a, kind, data, from, top, reply, tab, page) }
    }

    private fun heard(a: Addon, kind: String, data: String?, from: Uri, top: Boolean, reply: JavaScriptReplyProxy, tab: TabHolder?, page: ExtPage?) {
        val o = runCatching { JSONObject(data ?: return) }.getOrNull() ?: return
        // Without the word it isn't the extension speaking, whatever reached the bridge.
        if (o.optString("k") != bridge(a).key) return
        if (!a.on) return
        val cid = o.optString("c")
        val args = o.optJSONArray("a") ?: JSONArray()
        val m = o.optString("m")
        if (m == "_hello") {
            // Who's asking is told by WebView, not by the page. Only the path within the site is its own word.
            val said = args.optString(1)
            val url = if (UrlUtil.host(said).equals(from.host.orEmpty(), true)) said else "$from/"
            if (top && tab != null) contexts.values.filter { it.owner === a && it.tab == tab.id }.forEach { gone(it) }
            contexts[cid] = Ctx(cid, a, kind, tab?.id, page, url, top, if (top) 0 else ++frames, reply)
            return
        }
        val c = contexts[cid] ?: return
        if (c.owner !== a) return
        if (m == "_bye") return gone(c)
        val n = o.optInt("n")
        if (page?.background == true || a is Ext) backs[a.id]?.used = System.currentTimeMillis()
        val done = { v: Any? -> if (n > 0) send(c, JSONObject().put("n", n).put("r", v ?: JSONObject.NULL)) }
        val fail = { why: String -> if (n > 0) send(c, JSONObject().put("n", n).put("e", why)) }
        try {
            if (a is Ext) call(a, c, m, args, done, fail) else gm(a as UserScript, c, m, args, done, fail)
        } catch (e: Exception) {
            Diag.log("warn", "extensions", "${a.name}: $m failed: ${e.message}")
            fail(e.message ?: "It didn't work")
        }
    }

    private fun send(c: Ctx, o: JSONObject) { runCatching { c.reply.postMessage(o.toString()) } }
    private fun event(c: Ctx, name: String, vararg a: Any?) = send(c, JSONObject().put("ev", name).put("a", JSONArray(a.map { it ?: JSONObject.NULL })))

    fun gone(page: ExtPage) = contexts.values.filter { it.page === page }.forEach { gone(it) }

    private fun gone(c: Ctx) {
        if (contexts.remove(c.id) == null) return
        questions.values.toList().forEach { q -> if (q.from === c) questions.remove(q.id) else if (q.left.remove(c)) settle(q) }
        ports.values.filter { it.from === c || c in it.to }.forEach { shut(it, c) }
        c.tab?.let { t -> menus[t]?.removeAll { it.ctx === c } }
    }

    // ---- Background pages ----

    private class Back(val page: ExtPage) { var ready = false; val waiting = ArrayList<() -> Unit>(); var used = System.currentTimeMillis() }
    private val backs = HashMap<String, Back>()
    private var away = false
    private val born = HashSet<String>()

    /** Runs [then] once the extension's background is up, or at once when it has none. */
    private fun wake(e: Ext, then: () -> Unit) {
        if (!e.on || !e.manifest.hasBackground || !works) return then()
        val b = backs[e.id]?.takeIf { it.page.ext === e && !it.page.closed } ?: run {
            backs.remove(e.id)?.page?.close()
            Back(ExtPage(this, e, e.manifest.backgroundPage ?: ExtFiles.BACKGROUND, background = true)).also { nb ->
                backs[e.id] = nb
                nb.page.load()
                // A script with a mistake in it never says it's ready; what waits for it still has to go on.
                main.postDelayed({ if (!nb.page.closed) up(nb) }, 8000)
            }
        }
        b.used = System.currentTimeMillis()
        if (b.ready) then() else b.waiting += then
    }

    private fun up(b: Back) {
        if (b.ready) return
        b.ready = true
        b.waiting.toList().also { b.waiting.clear() }.forEach { it() }
        rest(b)
    }

    /** Newer extensions expect to be put to sleep when nothing happens, which saves battery and memory. */
    private fun rest(b: Back) {
        if (b.page.ext.manifest.stays) return
        main.postDelayed({
            if (b.page.closed) return@postDelayed
            val busy = ports.values.any { p -> p.from.page === b.page || p.to.any { it.page === b.page } }
            if (!busy && System.currentTimeMillis() - b.used > SLEEPY) { backs.remove(b.page.ext.id); b.page.close() } else rest(b)
        }, SLEEPY)
    }

    /** Tells every page of the extension, waking its background if it listens for this. */
    fun fire(e: Ext, name: String, vararg a: Any?) {
        if (!e.on) return
        val tell = { contexts.values.filter { it.owner === e && it.kind != "content" }.forEach { event(it, name, *a) } }
        val up = backs[e.id]?.ready == true
        if (!up && name in e.wakes) wake(e, tell) else tell()
    }

    private fun fireAll(name: String, tab: BrowserTab?, vararg a: Any?) {
        for (e in ExtShelf.exts.toList()) if (e.on && (tab == null || runs(e, tab.secure))) fire(e, name, *a)
    }

    /** Once the app is up, and after something is added or switched on. */
    fun start(e: Ext, reason: String?, from: String? = null) {
        if (!e.on || !works) return
        loadRules(e)
        if (!e.manifest.hasBackground) return
        val first = born.add(e.id)
        wake(e) {
            val bg = contexts.values.filter { it.owner === e && it.kind == "background" }
            if (reason != null) bg.forEach { event(it, "runtime.onInstalled", JSONObject().put("reason", reason).also { o -> from?.let { v -> o.put("previousVersion", v) } }) }
            else if (first) bg.forEach { event(it, "runtime.onStartup") }
        }
        for (al in alarms(e).values) plan(e, al)
    }

    fun startAll() {
        for (e in ExtShelf.exts.toList()) {
            if (!e.on) continue
            if (e.manifest.stays || "runtime.onStartup" in e.wakes || e.wakes.isEmpty()) { start(e, null); continue }
            // The rest sleeps on until something it listens for happens, its own alarms included.
            loadRules(e)
            for (al in alarms(e).values) plan(e, al)
        }
    }

    /** Switched off, changed or removed: everything of it stops. Open pages keep what already ran until they reload. */
    fun stop(id: String) {
        backs.remove(id)?.page?.close()
        contexts.values.filter { it.owner.id == id && it.page != null }.mapNotNull { it.page }.distinct().forEach { it.onClose?.invoke() }
        rules.remove(id)
        contextMenus.remove(id)
        looks.remove(id)
        registered.remove(id)
        plans.keys.filter { it.first == id }.forEach { k -> plans.remove(k)?.let(main::removeCallbacks) }
    }

    fun pause() { away = true; backs.values.filter { !it.page.ext.manifest.stays && it.ready }.forEach { backs.remove(it.page.ext.id); it.page.close() } }
    fun resume() { away = false }

    fun dispose() {
        backs.values.toList().forEach { it.page.close() }
        backs.clear()
        plans.values.forEach(main::removeCallbacks)
        world = null
        pool.shutdown()
    }

    // ---- What tabs do ----

    fun tabEvent(id: String, what: String, url: String? = null) {
        if (ExtShelf.exts.isEmpty()) return
        val t = world?.tabs()?.firstOrNull { it.id == id }
        val n = number(id)
        if (what == "removed") return fireAll("tabs.onRemoved", null, n, JSONObject().put("windowId", 1).put("isWindowClosing", false))
        t ?: return
        val now = { System.currentTimeMillis().toDouble() }
        for (e in ExtShelf.exts.toList()) {
            if (!runs(e, t.secure)) continue
            val see = e.may("tabs") || e.mayTouch(url ?: t.url)
            val nav = JSONObject().put("tabId", n).put("frameId", 0).put("parentFrameId", -1).put("url", url ?: t.url).put("timeStamp", now()).put("transitionType", "link").put("transitionQualifiers", JSONArray())
            when (what) {
                "created" -> fire(e, "tabs.onCreated", info(e, t))
                "active" -> fire(e, "tabs.onActivated", JSONObject().put("tabId", n).put("windowId", 1))
                "started" -> {
                    if (grants[e.id]?.let { it.first == id && it.second != UrlUtil.host(url.orEmpty()) } == true) grants.remove(e.id)
                    looks[e.id]?.clear(id)
                    if (e.may("webNavigation")) { fire(e, "webNavigation.onBeforeNavigate", nav); fire(e, "webNavigation.onCommitted", nav) }
                    fire(e, "tabs.onUpdated", n, JSONObject().put("status", "loading").also { if (see) it.put("url", url) }, info(e, t).put("status", "loading").also { if (see) it.put("url", url) })
                }
                "finished" -> {
                    if (e.may("webNavigation")) { fire(e, "webNavigation.onDOMContentLoaded", nav); fire(e, "webNavigation.onCompleted", nav) }
                    fire(e, "tabs.onUpdated", n, JSONObject().put("status", "complete"), info(e, t).put("status", "complete"))
                }
                "moved" -> {
                    if (e.may("webNavigation")) fire(e, "webNavigation.onHistoryStateUpdated", nav)
                    if (see) fire(e, "tabs.onUpdated", n, JSONObject().put("url", url), info(e, t))
                }
                "title" -> if (see) fire(e, "tabs.onUpdated", n, JSONObject().put("title", t.title), info(e, t))
            }
        }
    }

    /** A tab as Chrome describes it. Its address and name only for those who may see them. */
    private fun info(e: Ext, t: BrowserTab): JSONObject {
        val all = world?.tabs().orEmpty()
        val o = JSONObject().put("id", number(t.id)).put("index", all.indexOf(t)).put("windowId", 1).put("active", t === world?.active()).put("highlighted", t === world?.active()).put("selected", t === world?.active())
            .put("pinned", false).put("incognito", t.secure).put("status", if (t.loading) "loading" else "complete").put("audible", false).put("discarded", false).put("autoDiscardable", true).put("groupId", -1)
            .put("mutedInfo", JSONObject().put("muted", false)).put("lastAccessed", t.openedAt.toDouble())
        browser.tabs[t.id]?.webView?.let { o.put("width", it.width).put("height", it.height) }
        t.openerId?.let { o.put("openerTabId", number(it)) }
        if (!t.showHome && (e.may("tabs") || e.mayTouch(t.url) || touched(e, t))) o.put("url", t.url).put("title", t.title).put("favIconUrl", "")
        return o
    }

    /** Tabs where it was tapped, which lets it at that page until it moves to another site. */
    private val grants = HashMap<String, Pair<String, String>>()
    private fun touched(e: Ext, t: BrowserTab) = grants[e.id]?.let { it.first == t.id && it.second == UrlUtil.host(t.url) } == true
    private fun canUse(e: Ext, t: BrowserTab) = runs(e, t.secure) && !e.offOn(t.url) && (e.mayTouch(t.url) || touched(e, t))
    fun touch(e: Ext, t: BrowserTab) { if (e.may("activeTab") || e.manifest.hasAction) grants[e.id] = t.id to UrlUtil.host(t.url) }

    // ---- Its button ----

    /** What an extension did to its button, for every tab and for single ones. */
    class Look {
        val values = mutableStateMapOf<String, Any>()
        fun clear(tab: String) = values.keys.filter { it.endsWith("@$tab") }.forEach { values.remove(it) }
        fun of(key: String, tab: String?): Any? = tab?.let { values["$key@$it"] } ?: values[key]
    }

    val looks = mutableStateMapOf<String, Look>()
    fun badge(e: Ext, tab: String?): String = looks[e.id]?.of("text", tab) as? String ?: ""
    fun badgeColor(e: Ext, tab: String?): Int? = looks[e.id]?.of("color", tab) as? Int
    fun picture(e: Ext, tab: String?): ImageBitmap? = looks[e.id]?.of("icon", tab) as? ImageBitmap ?: e.icon
    fun enabled(e: Ext, tab: String?): Boolean = looks[e.id]?.of("on", tab) as? Boolean ?: true

    /** The page its button opens on this tab, or null when it only listens for the tap. */
    fun popupOf(e: Ext, tab: BrowserTab): String? = ((looks[e.id]?.of("popup", tab.id) as? String) ?: e.manifest.popup)?.ifEmpty { null }

    /** A tap on its button without a popup. False when the extension does nothing with it. */
    fun tapped(e: Ext, tab: BrowserTab): Boolean {
        touch(e, tab)
        if ("action.onClicked" !in e.wakes) return false
        fire(e, "action.onClicked", info(e, tab))
        return true
    }

    fun sidePage(e: Ext): String? = if (e.may("sidePanel")) (looks[e.id]?.of("panel", null) as? String) ?: e.manifest.panel else null

    // ---- Menus ----

    class MenuLine(val id: Any, val title: String, val contexts: List<String>, val parent: Any?, val type: String, var checked: Boolean, val pages: List<String>, val shown: Boolean)
    private val contextMenus = HashMap<String, ArrayList<MenuLine>>()

    /** The lines extensions add for something held on a page: what to show, and what a tap does. */
    fun menuFor(tab: BrowserTab, link: String?, image: String?, text: String?, editable: Boolean): List<Triple<Ext, String, () -> Unit>> {
        val kinds = buildSet { add("all"); if (link != null) add("link"); if (image != null) add("image"); if (!text.isNullOrBlank()) add("selection"); if (editable) add("editable"); if (size == 1) add("page") }
        val out = ArrayList<Triple<Ext, String, () -> Unit>>()
        for (e in ExtShelf.exts) {
            if (!runs(e, tab.secure) || e.offOn(tab.url)) continue
            val lines = contextMenus[e.id] ?: continue
            for (l in lines) {
                if (!l.shown || l.type == "separator" || lines.any { it.parent == l.id } || l.contexts.none { it in kinds } || l.pages.isNotEmpty() && !UrlRules.hits(l.pages, tab.url)) continue
                out += Triple(e, l.title.replace("%s", text.orEmpty().trim().take(24))) {
                    touch(e, tab)
                    val was = l.checked
                    if (l.type == "checkbox") l.checked = !was
                    val o = JSONObject().put("menuItemId", l.id).put("editable", editable).put("pageUrl", tab.url).put("frameId", 0)
                    l.parent?.let { o.put("parentMenuItemId", it) }
                    link?.let { o.put("linkUrl", it) }
                    image?.let { o.put("srcUrl", it).put("mediaType", "image") }
                    if (!text.isNullOrBlank()) o.put("selectionText", text)
                    if (l.type == "checkbox" || l.type == "radio") o.put("wasChecked", was).put("checked", l.checked)
                    fire(e, "contextMenus.onClicked", o, info(e, tab))
                }
            }
        }
        return out
    }

    /** Commands userscripts offer on a tab's page. */
    class Command(val script: UserScript, val id: String, val name: String, val ctx: Ctx)
    val menus = mutableStateMapOf<String, androidx.compose.runtime.snapshots.SnapshotStateList<Command>>()
    fun run(c: Command) = event(c.ctx, "menu", c.id)

    // ---- Messages ----

    private class Question(val id: String, val from: Ctx, val left: HashSet<Ctx>, val done: (Any?) -> Unit, val fail: (String) -> Unit) { var heard = false }
    private val questions = HashMap<String, Question>()
    private var lastQuestion = 0

    private fun deliver(e: Ext, from: Ctx, to: List<Ctx>, msg: Any?, done: (Any?) -> Unit, fail: (String) -> Unit) {
        if (to.isEmpty()) return fail(NOBODY)
        val q = Question("q" + ++lastQuestion, from, HashSet(to), done, fail)
        questions[q.id] = q
        for (c in to) send(c, JSONObject().put("q", q.id).put("ev", "runtime.onMessage").put("a", JSONArray().put(msg ?: JSONObject.NULL).put(sender(e, from))))
    }

    private fun settle(q: Question) {
        if (q.left.isNotEmpty()) return
        questions.remove(q.id)
        if (q.heard) q.done(null) else q.fail(NOBODY)
    }

    private fun sender(e: Ext, c: Ctx): JSONObject {
        val o = JSONObject().put("id", e.id).put("url", c.url).put("origin", Regex("^[a-z]+://[^/]+").find(c.url)?.value ?: "null").put("documentLifecycle", "active")
        val t = c.tab?.let { id -> world?.tabs()?.firstOrNull { it.id == id } }
        if (t != null) o.put("frameId", c.frame).put("tab", info(e, t).put("url", t.url).put("title", t.title))
        return o
    }

    private class Port(val id: String, val from: Ctx, val to: HashSet<Ctx>)
    private val ports = HashMap<String, Port>()

    private fun shut(p: Port, by: Ctx, why: String? = null) {
        val last = p.to.remove(by) && p.to.isEmpty() || by === p.from
        if (!last) return
        ports.remove(p.id)
        for (c in p.to + p.from) if (c !== by) send(c, JSONObject().put("port", p.id).put("shut", true).also { o -> why?.let { o.put("why", it) } })
    }

    private fun others(e: Ext, c: Ctx) = contexts.values.filter { it.owner === e && it.kind != "content" && it !== c }

    // ---- The calls of ext.js ----

    private val sessions = HashMap<String, JSONObject>()
    private val registered = HashMap<String, LinkedHashMap<String, ContentScript>>()
    private val registeredRaw = HashMap<String, LinkedHashMap<String, JSONObject>>()
    private val jobs = HashMap<String, Pair<(Any?) -> Unit, (String) -> Unit>>()
    private val doors = HashMap<String, () -> Unit>()

    private fun call(e: Ext, c: Ctx, m: String, a: JSONArray, done: (Any?) -> Unit, fail: (String) -> Unit) {
        val w = world ?: return fail("Not ready")
        val o = a.optJSONObject(0) ?: JSONObject()
        // A script on a page gets only this much, even if someone got hold of its bridge.
        if (c.kind == "content" && !(m.startsWith("_") || m.startsWith("storage.") || m.startsWith("port.") || m == "runtime.send" || m == "log" || m == "listen")) return fail("Not allowed here")
        when (m) {
            "listen" -> { val n = a.optString(0); if (c.kind != "content" && n !in e.wakes) { e.wakes = e.wakes + n; ExtShelf.save() } }
            "log" -> e.note(a.optString(1))
            "_ready" -> backs[e.id]?.takeIf { it.page === c.page }?.let(::up)
            "_answer" -> {
                val q = questions[a.optString(0)] ?: return
                if (!q.left.remove(c)) return
                val r = a.optJSONObject(1) ?: JSONObject()
                when {
                    r.has("e") -> { questions.remove(q.id); q.fail(r.optString("e")) }
                    r.has("v") -> { questions.remove(q.id); q.done(r.opt("v")) }
                    else -> { if (r.optBoolean("heard")) q.heard = true; settle(q) }
                }
            }
            "_ran" -> jobs.remove(a.optString(0))?.let { (ok, no) -> if (a.isNull(2)) ok(a.opt(1)) else no(a.optString(2)) }
            "_door" -> doors.remove(a.optString(0))?.invoke()

            "runtime.send" -> wake(e) { deliver(e, c, others(e, c), a.opt(0), done, fail) }
            "tabs.send" -> {
                val t = tabOf(a.opt(0)) ?: return fail(NOBODY)
                val f = a.optJSONObject(2)?.takeIf { it.has("frameId") }?.optInt("frameId")
                deliver(e, c, contexts.values.filter { it.owner === e && it.tab == t.id && (f == null || it.frame == f) }, a.opt(1), done, fail)
            }
            "port.open" -> {
                val id = a.optString(0)
                val open = { to: List<Ctx> ->
                    if (c.id in contexts) {
                        if (to.isEmpty()) send(c, JSONObject().put("port", id).put("shut", true).put("why", NOBODY))
                        else {
                            ports[id] = Port(id, c, HashSet(to))
                            for (x in to) send(x, JSONObject().put("port", id).put("open", "runtime.onConnect").put("name", a.optString(1)).put("sender", sender(e, c)))
                            early.remove(id)?.forEach { v -> for (x in to) send(x, JSONObject().put("port", id).put("msg", v)) }
                        }
                    }
                }
                if (a.isNull(2)) { early[id] = ArrayList(); wake(e) { open(others(e, c)) } }
                else { val t = tabOf(a.opt(2)); val f = if (a.isNull(3)) null else a.optInt(3); open(contexts.values.filter { it.owner === e && it.tab == t?.id && (f == null || it.frame == f) }) }
            }
            "port.post" -> {
                val p = ports[a.optString(0)] ?: return Unit.also { early[a.optString(0)]?.add(a.opt(1)) }
                val v = JSONObject().put("port", p.id).put("msg", a.opt(1) ?: JSONObject.NULL)
                if (c === p.from) p.to.forEach { send(it, v) } else if (c in p.to) send(p.from, v)
            }
            "port.close" -> { early.remove(a.optString(0)); ports[a.optString(0)]?.let { shut(it, c) } }

            "storage.get", "storage.size" -> storage(e, a.optString(0)) { data ->
                val names = a.optJSONArray(1)
                val r = JSONObject()
                (if (m == "storage.size" || names == null) data.keys().asSequence().toList() else names.strings()).forEach { k -> data.opt(k)?.let { r.put(k, it) } }
                // A copy as text, because the reply is written after this lets go of the data.
                done(if (m == "storage.size") r.toString().length else JSONObject(r.toString()))
            }
            "storage.set" -> { change(e, a.optString(0), o = a.optJSONObject(1) ?: JSONObject()); done(null) }
            "storage.remove" -> { change(e, a.optString(0), drop = a.optJSONArray(1).strings()); done(null) }
            "storage.clear" -> { var all = emptyList<String>(); storage(e, a.optString(0)) { all = it.keys().asSequence().toList() }; change(e, a.optString(0), drop = all); done(null) }

            "runtime.openOptionsPage" -> { e.manifest.options?.let { w.page(e, it) }; done(null) }
            "runtime.getPlatformInfo" -> done(JSONObject().put("os", "android").put("arch", "arm64").put("nacl_arch", "arm"))
            "runtime.reload" -> { done(null); stop(e.id); main.post { start(e, null) } }
            "runtime.setUninstallURL" -> done(null)
            "runtime.getContexts" -> done(JSONArray(others(e, c).map { JSONObject().put("contextId", it.id).put("contextType", if (it.kind == "background") "BACKGROUND" else if (it.page?.background == true) "OFFSCREEN_DOCUMENT" else "POPUP").put("documentUrl", it.url) }))
            "management.getSelf" -> done(JSONObject().put("id", e.id).put("name", e.name).put("version", e.version).put("enabled", true).put("installType", if (e.store == null) "development" else "normal").put("type", "extension"))
            "commands.getAll" -> done(JSONArray())

            "tabs.query" -> done(JSONArray(w.tabs().filter { runs(e, it.secure) }.map { info(e, it) }.filter { t -> asked(t, o) }))
            "tabs.get" -> tabOf(a.opt(0))?.let { done(info(e, it)) } ?: fail("No tab with id: ${a.opt(0)}.")
            "tabs.getCurrent" -> done(c.tab?.let { id -> w.tabs().firstOrNull { it.id == id } }?.let { info(e, it) })
            "tabs.create", "windows.create" -> {
                val url = (o.opt("url") as? JSONArray)?.optString(0) ?: o.optString("url")
                val t = openFor(e, url, o.optBoolean("active", true), o.optBoolean("incognito") && e.secure)
                val i = t?.let { info(e, it) } ?: JSONObject().put("id", -1).put("windowId", 1)
                done(if (m == "tabs.create") i else JSONObject().put("id", 1).put("tabs", JSONArray().put(i)))
            }
            "tabs.update" -> {
                val given = a.opt(0) is Number
                val p = (if (given) a.optJSONObject(1) else o) ?: JSONObject()
                val t = (if (given) tabOf(a.opt(0)) else w.active()) ?: return fail("No such tab")
                if (!runs(e, t.secure)) return fail("No such tab")
                p.optString("url").takeIf { it.startsWith("http") }?.let { w.go(t, it) }
                if (p.optBoolean("active") || p.optBoolean("highlighted")) w.show(t)
                done(info(e, t))
            }
            "tabs.remove" -> { ((a.opt(0) as? JSONArray)?.let { l -> (0 until l.length()).map { l.opt(it) } } ?: listOf(a.opt(0))).mapNotNull(::tabOf).filter { runs(e, it.secure) }.forEach(w::close); done(null) }
            "tabs.reload" -> { (tabOf(a.opt(0)) ?: w.active()).takeIf { runs(e, it.secure) }?.let { browser.tabs[it.id]?.webView?.reload() }; done(null) }
            "tabs.duplicate" -> done(tabOf(a.opt(0))?.let { info(e, w.open(it.url, it.secure, true)) })
            "tabs.goBack" -> { (tabOf(a.opt(0)) ?: w.active()).takeIf { runs(e, it.secure) }?.let { browser.tabs[it.id]?.webView?.goBack() }; done(null) }
            "tabs.goForward" -> { (tabOf(a.opt(0)) ?: w.active()).takeIf { runs(e, it.secure) }?.let { browser.tabs[it.id]?.webView?.goForward() }; done(null) }
            "tabs.getZoom" -> done(1)
            "tabs.detectLanguage" -> done("und")
            "tabs.move", "tabs.group", "tabs.ungroup", "tabs.highlight", "tabs.discard", "tabs.setZoom", "windows.update", "windows.remove" -> done(null)
            "tabs.captureVisibleTab" -> {
                val t = w.active()
                if (!canUse(e, t)) return fail("Either the '<all_urls>' or 'activeTab' permission is required.")
                val p = (0 until a.length()).firstNotNullOfOrNull { a.optJSONObject(it) } ?: JSONObject()
                val shot = browser.tabs[t.id]?.snapshot() ?: return fail("Nothing to capture")
                pool.execute {
                    val jpg = p.optString("format", "jpeg") != "png"
                    val out = ByteArrayOutputStream()
                    shot.compress(if (jpg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, p.optInt("quality", 92), out)
                    val s = "data:image/${if (jpg) "jpeg" else "png"};base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    main.post { done(s) }
                }
            }
            "windows.get", "windows.getCurrent", "windows.getLastFocused", "windows.getAll" -> {
                val win = JSONObject().put("id", 1).put("focused", !away).put("type", "normal").put("state", "normal").put("incognito", false).put("alwaysOnTop", false)
                    .put("width", activity.resources.configuration.screenWidthDp).put("height", activity.resources.configuration.screenHeightDp).put("top", 0).put("left", 0)
                if ((0 until a.length()).any { a.optJSONObject(it)?.optBoolean("populate") == true }) win.put("tabs", JSONArray(w.tabs().filter { runs(e, it.secure) }.map { info(e, it) }))
                done(if (m == "windows.getAll") JSONArray().put(win) else win)
            }

            "scripting.executeScript" -> inject(e, o, done, fail)
            "scripting.insertCSS", "scripting.removeCSS" -> {
                val t = o.optJSONObject("target") ?: JSONObject()
                style(e, tabOf(t.opt("tabId")), t.optBoolean("allFrames") || t.has("frameIds"), o.optString("css").ifEmpty { files(e, o.optJSONArray("files")) }, m.endsWith("removeCSS"), done, fail)
            }
            "scripting.old" -> {
                val t = if (a.isNull(1)) w.active() else tabOf(a.opt(1))
                val d = a.optJSONObject(2) ?: JSONObject()
                val all = d.optBoolean("allFrames")
                val code = d.optString("code").ifEmpty { files(e, JSONArray().also { f -> d.optString("file").takeIf { it.isNotEmpty() }?.let(f::put) }) }
                if (a.optString(0) != "js") style(e, t, all, code, a.optString(0) == "nocss", done, fail)
                else run(e, t, all, null, code, false, { r -> done(JSONArray((r as JSONArray).let { l -> (0 until l.length()).map { l.optJSONObject(it)?.opt("result") ?: JSONObject.NULL } })) }, fail)
            }
            "scripting.registerContentScripts", "scripting.updateContentScripts" -> {
                val list = a.optJSONArray(0) ?: JSONArray()
                val raw = registeredRaw.getOrPut(e.id) { LinkedHashMap() }
                for (i in 0 until list.length()) list.optJSONObject(i)?.let { s ->
                    val id = s.optString("id")
                    val whole = raw[id]?.takeIf { m.endsWith("updateContentScripts") }?.also { was -> for (k in s.keys()) was.put(k, s.get(k)) } ?: s
                    raw[id] = whole
                    registered.getOrPut(e.id) { LinkedHashMap() }[id] = ExtManifest.script(whole)
                }
                e.stamp++
                done(null)
            }
            "scripting.unregisterContentScripts" -> {
                val ids = o.optJSONArray("ids")?.strings()
                (ids ?: registered[e.id]?.keys?.toList().orEmpty()).forEach { registered[e.id]?.remove(it); registeredRaw[e.id]?.remove(it) }
                e.stamp++
                done(null)
            }
            "scripting.getRegisteredContentScripts" -> { val ids = o.optJSONArray("ids")?.strings(); done(JSONArray(registeredRaw[e.id].orEmpty().filterKeys { ids == null || it in ids }.values)) }

            "permissions.contains" -> done(o.optJSONArray("permissions").strings().all(e::may) && o.optJSONArray("origins").strings().all { p -> holds(e, p) })
            "permissions.getAll" -> done(JSONObject().put("permissions", JSONArray((e.manifest.permissions + e.granted.filter { "://" !in it && it != "<all_urls>" }).toList())).put("origins", JSONArray(e.manifest.hosts + e.granted.filter { "://" in it || it == "<all_urls>" })))
            "permissions.request" -> {
                val more = (o.optJSONArray("permissions").strings().filterNot(e::may) + o.optJSONArray("origins").strings().filterNot { holds(e, it) }).toSet()
                if (more.isEmpty()) return done(true)
                if (more.any { x -> !offered(e, x) }) return fail("Only permissions specified in the manifest may be requested.")
                val names = ExtManifest(JSONObject().put("manifest_version", 3).put("permissions", JSONArray(more.toList())), Messages(JSONObject())).asks().map { it.words }.ifEmpty { more.toList() }
                w.sure(e, "${e.name} asks for more", names.joinToString("\n"), "Allow") { ok ->
                    if (ok) { e.granted = e.granted + more; ExtShelf.changed(e); fire(e, "permissions.onAdded", o) }
                    done(ok)
                }
            }
            "permissions.remove" -> { e.granted = e.granted - o.optJSONArray("permissions").strings().toSet() - o.optJSONArray("origins").strings().toSet(); ExtShelf.changed(e); done(true); fire(e, "permissions.onRemoved", o) }

            "alarms.create" -> {
                val d = a.optJSONObject(1) ?: JSONObject()
                val every = d.optDouble("periodInMinutes", 0.0)
                // More often than twice a minute would only drain the battery.
                val gap = if (every > 0) maxOf(every, 0.5) else 0.0
                val first = if (d.has("when")) d.optDouble("when").toLong() else System.currentTimeMillis() + ((if (d.has("delayInMinutes")) d.optDouble("delayInMinutes") else gap) * 60_000).toLong()
                val al = JSONObject().put("name", a.optString(0)).put("scheduledTime", first.toDouble()).also { if (gap > 0) it.put("periodInMinutes", gap) }
                alarms(e)[a.optString(0)] = al
                saveAlarms(e)
                plan(e, al)
                done(null)
            }
            "alarms.get" -> done(alarms(e)[if (a.isNull(0)) "" else a.optString(0)])
            "alarms.getAll" -> done(JSONArray(alarms(e).values))
            "alarms.clear", "alarms.clearAll" -> {
                val names = if (m == "alarms.clear") listOf(if (a.isNull(0)) "" else a.optString(0)) else alarms(e).keys.toList()
                val had = names.count { alarms(e).remove(it) != null; }
                names.forEach { n -> plans.remove(e.id to n)?.let(main::removeCallbacks) }
                saveAlarms(e)
                done(had > 0)
            }

            "contextMenus.create", "contextMenus.update" -> {
                val list = contextMenus.getOrPut(e.id) { ArrayList() }
                val up = m == "contextMenus.update"
                val d = if (up) a.optJSONObject(1) ?: JSONObject() else o
                val id = if (up) a.get(0) else o.get("id")
                val was = list.firstOrNull { it.id == id }
                if (up && was == null) return fail("Cannot find menu item with id $id")
                if (!up && was != null) return fail("Cannot create item with duplicate id $id")
                val line = MenuLine(
                    id, if (d.has("title")) d.optString("title") else was?.title.orEmpty(), d.optJSONArray("contexts")?.strings() ?: (d.opt("contexts") as? String)?.let { listOf(it) } ?: was?.contexts ?: listOf("page"),
                    d.opt("parentId") ?: was?.parent, d.optString("type").ifEmpty { was?.type ?: "normal" }, if (d.has("checked")) d.optBoolean("checked") else was?.checked == true,
                    d.optJSONArray("documentUrlPatterns")?.strings()?.mapNotNull(UrlRules::match) ?: was?.pages.orEmpty(), if (d.has("visible")) d.optBoolean("visible") else was?.shown ?: true,
                )
                if (was != null) list[list.indexOf(was)] = line else list += line
                done(null)
            }
            "contextMenus.remove" -> { contextMenus[e.id]?.removeAll { it.id == a.get(0) || it.parent == a.get(0) }; done(null) }
            "contextMenus.removeAll" -> { contextMenus.remove(e.id); done(null) }

            "notifications.create", "notifications.update" -> {
                val id = a.optString(0)
                val d = a.optJSONObject(1) ?: JSONObject()
                w.say(e, d.optString("title").ifEmpty { e.name }, d.optString("message")) { fire(e, "notifications.onClicked", id) }
                done(if (m.endsWith("create")) id else true)
            }
            "notifications.clear" -> done(true)
            "notifications.getAll" -> done(JSONObject())

            "cookies.get", "cookies.getAll" -> {
                val d = o
                val url = d.optString("url").ifEmpty { d.optString("domain").trimStart('.').let { if (it.isEmpty()) "" else "https://$it/" } }
                if (url.isEmpty() || !e.mayTouch(url)) return if (m.endsWith("get")) fail("No host permissions for cookies at url: \"$url\".") else done(JSONArray())
                val list = com.zr.securify.web.HomeJar.cookies.getCookie(url).orEmpty().split(';').mapNotNull { x -> x.trim().split('=', limit = 2).takeIf { it.size == 2 } }.filter { !d.has("name") || it[0] == d.optString("name") }.map { (k, v) ->
                    // Android tells no more than the name and value, so the rest is the likeliest.
                    JSONObject().put("name", k).put("value", v).put("domain", UrlUtil.host(url)).put("path", "/").put("secure", url.startsWith("https")).put("httpOnly", false).put("hostOnly", true).put("session", true).put("sameSite", "unspecified").put("storeId", "0")
                }
                done(if (m.endsWith("get")) list.firstOrNull() else JSONArray(list))
            }
            "cookies.set", "cookies.remove" -> {
                val url = o.optString("url")
                if (!e.mayTouch(url)) return fail("No host permissions for cookies at url: \"$url\".")
                val text = buildString {
                    append(o.optString("name")).append('=').append(if (m.endsWith("set")) o.optString("value") else "")
                    append("; Path=").append(o.optString("path").ifEmpty { "/" })
                    o.optString("domain").takeIf { it.isNotEmpty() }?.let { append("; Domain=").append(it) }
                    if (m.endsWith("remove")) append("; Max-Age=0") else if (o.has("expirationDate")) append("; Max-Age=").append((o.optDouble("expirationDate") - System.currentTimeMillis() / 1000.0).toLong())
                    if (o.optBoolean("secure") || url.startsWith("https")) append("; Secure")
                    if (o.optBoolean("httpOnly")) append("; HttpOnly")
                    when (o.optString("sameSite")) { "no_restriction" -> append("; SameSite=None"); "lax" -> append("; SameSite=Lax"); "strict" -> append("; SameSite=Strict") }
                }
                com.zr.securify.web.HomeJar.cookies.setCookie(url, text) { done(JSONObject().put("name", o.optString("name")).put("value", o.optString("value")).put("url", url).put("domain", UrlUtil.host(url)).put("path", "/")) }
            }
            "cookies.getAllCookieStores" -> done(JSONArray().put(JSONObject().put("id", "0").put("tabIds", JSONArray(w.tabs().filter { !it.secure }.map { number(it.id) }))))

            "webNavigation.getFrame", "webNavigation.getAllFrames" -> {
                val t = tabOf(o.opt("tabId")) ?: return done(null)
                if (!runs(e, t.secure)) return done(null)
                val all = listOf(0 to t.url) + contexts.values.filter { it.owner === e && it.tab == t.id && !it.top }.map { it.frame to it.url }
                val list = all.map { (f, u) -> JSONObject().put("frameId", f).put("parentFrameId", if (f == 0) -1 else 0).put("url", u).put("errorOccurred", false) }
                done(if (m.endsWith("getAllFrames")) JSONArray(list) else list.firstOrNull { it.optInt("frameId") == o.optInt("frameId") })
            }

            "declarativeNetRequest.updateDynamicRules", "declarativeNetRequest.updateSessionRules" -> {
                val set = if (m.contains("Dynamic")) "_dynamic" else "_session"
                val gone = o.optJSONArray("removeRuleIds").let { l -> if (l == null) emptySet() else (0 until l.length()).map { l.optInt(it) }.toSet() }
                val now = JSONArray()
                saved(e, set).let { l -> for (i in 0 until l.length()) l.optJSONObject(i)?.takeIf { it.optInt("id") !in gone }?.let(now::put) }
                o.optJSONArray("addRules")?.let { l -> for (i in 0 until l.length()) now.put(l.get(i)) }
                if (now.length() > NetRules.MOST) return fail("Too many rules")
                if (set == "_session") sessionRules[e.id] = now else ExtShelf.store(e).let { s -> s.use { it.put("_rules", now) }; s.save() }
                rules.getOrPut(e.id) { NetRules() }.put(set, now)
                done(null)
            }
            "declarativeNetRequest.getDynamicRules" -> done(saved(e, "_dynamic"))
            "declarativeNetRequest.getSessionRules" -> done(saved(e, "_session"))
            "declarativeNetRequest.updateEnabledRulesets" -> {
                val now = rulesets(e) - o.optJSONArray("disableRulesetIds").strings().toSet() + o.optJSONArray("enableRulesetIds").strings()
                ExtShelf.store(e).let { s -> s.use { it.put("_sets", JSONArray(now.toList())) }; s.save() }
                loadRules(e)
                done(null)
            }
            "declarativeNetRequest.getEnabledRulesets" -> done(JSONArray(rulesets(e).toList()))
            "declarativeNetRequest.getAvailableStaticRuleCount" -> done(NetRules.MOST)
            "declarativeNetRequest.isRegexSupported" -> done(JSONObject().put("isSupported", runCatching { Regex(o.optString("regex")) }.isSuccess))
            "declarativeNetRequest.getMatchedRules" -> done(JSONObject().put("rulesMatchedInfo", JSONArray()))
            "declarativeNetRequest.setExtensionActionOptions", "declarativeNetRequest.updateStaticRules", "webRequest.handlerBehaviorChanged" -> done(null)
            "declarativeNetRequest.getDisabledRuleIds" -> done(JSONArray())

            "downloads.download" -> {
                val url = o.optString("url")
                if (!url.startsWith("http")) return fail("Only web addresses can be downloaded")
                browser.downloads.start(w.active().takeIf { !it.secure }?.id ?: "", url, UserAgents.build(activity, false), o.optString("filename").takeIf { it.isNotEmpty() }?.let { "attachment; filename=\"${it.substringAfterLast('/').replace("\"", "")}\"" }, null, -1, com.zr.securify.web.HomeJar.cookies.getCookie(url), ask = false)
                done(++lastQuestion)
            }
            "downloads.search" -> done(JSONArray())
            "downloads.open", "downloads.show", "downloads.erase", "downloads.cancel", "downloads.pause", "downloads.resume" -> done(null)
            "page.save" -> browser.downloads.saveBytes("", a.optString(0).substringAfterLast('/').ifEmpty { "file" }, a.optString(1).ifEmpty { "application/octet-stream" }, Base64.decode(a.optString(2), Base64.DEFAULT))
            "page.close" -> c.page?.onClose?.invoke()
            "page.size" -> c.page?.let { it.width = a.optInt(0); it.height = a.optInt(1) }

            "history.search" -> {
                val text = o.optString("text")
                val from = o.optDouble("startTime", 0.0).toLong()
                done(JSONArray(w.library.history.filter { it.time >= from && (it.title.contains(text, true) || it.url.contains(text, true)) }.take(o.optInt("maxResults", 100)).map { page(it.url, it.title, it.time) }))
            }
            "history.getVisits" -> done(JSONArray(w.library.history.filter { it.url == o.optString("url") }.map { JSONObject().put("id", "1").put("visitId", "1").put("visitTime", it.time.toDouble()).put("transition", "link") }))
            "history.addUrl", "history.deleteUrl", "history.deleteAll" -> fail("Not available in secur-ify")
            "bookmarks.getTree" -> done(JSONArray().put(JSONObject().put("id", "0").put("title", "").put("children", JSONArray().put(JSONObject().put("id", "1").put("parentId", "0").put("title", "Bookmarks").put("children", JSONArray(marks { true }))))))
            "bookmarks.search" -> { val t = (a.opt(0) as? String) ?: o.optString("query").ifEmpty { o.optString("url").ifEmpty { o.optString("title") } }; done(JSONArray(marks { it.title.contains(t, true) || it.url.contains(t, true) })) }
            "bookmarks.getRecent" -> done(JSONArray(marks { true }.take(a.optInt(0, 10))))
            "bookmarks.getChildren" -> done(JSONArray(marks { true }))
            "bookmarks.get" -> done(JSONArray(marks { it.url == a.optString(0) }))
            "bookmarks.create" -> { if (o.has("url") && !w.library.isBookmarked(o.optString("url"))) w.library.toggleBookmark(o.optString("title"), o.optString("url")); done(JSONObject().put("id", o.optString("url")).put("title", o.optString("title")).put("url", o.optString("url"))) }
            "bookmarks.remove" -> fail("Not available in secur-ify")

            "sidePanel.setOptions" -> { if (o.has("path")) look(e).values["panel"] = o.optString("path").trimStart('/'); done(null) }
            "sidePanel.getOptions" -> done(JSONObject().put("path", sidePage(e) ?: "").put("enabled", true))
            "sidePanel.setPanelBehavior" -> { look(e).values["panelTap"] = o.optBoolean("openPanelOnActionClick"); done(null) }
            "sidePanel.getPanelBehavior" -> done(JSONObject().put("openPanelOnActionClick", look(e).values["panelTap"] == true))
            "sidePanel.open" -> { sidePage(e)?.let { w.page(e, it) }; done(null) }
            "sidePanel.close" -> done(null)

            "net.fetch" -> {
                if (!e.mayTouch(o.optString("url"))) return fail("No access to this site")
                fetch(o, TabHolder.SHARED_KEY, if (o.optBoolean("cookies")) com.zr.securify.web.HomeJar.cookies else null, done, fail)
            }
            else -> if (m.startsWith("action.")) button(e, m.substring(7), o, done, fail) else fail("$m isn't available in secur-ify")
        }
    }

    private val early = HashMap<String, ArrayList<Any?>>()

    private fun asked(t: JSONObject, q: JSONObject): Boolean {
        for (k in listOf("active", "pinned", "highlighted", "audible", "incognito", "discarded")) if (q.has(k) && q.optBoolean(k) != t.optBoolean(k)) return false
        if (q.has("status") && q.optString("status") != t.optString("status")) return false
        if (q.has("windowId") && q.optInt("windowId") !in listOf(1, -2)) return false
        if (q.has("index") && q.optInt("index") != t.optInt("index")) return false
        val url = q.opt("url")
        if (url != null) { val l = (url as? JSONArray).strings().ifEmpty { listOf(url.toString()) }.mapNotNull(UrlRules::match); if (!t.has("url") || !UrlRules.hits(l, t.optString("url"))) return false }
        if (q.has("title") && !UrlRules.hits(listOf(UrlRules.globs(q.optString("title"))), t.optString("title"))) return false
        return true
    }

    private fun page(url: String, title: String, time: Long) = JSONObject().put("id", url).put("url", url).put("title", title).put("lastVisitTime", time.toDouble()).put("visitCount", 1).put("typedCount", 0)
    private fun marks(f: (com.zr.securify.data.SiteLink) -> Boolean) = world?.library?.bookmarks.orEmpty().filter(f).map { JSONObject().put("id", it.url).put("parentId", "1").put("title", it.title).put("url", it.url).put("dateAdded", it.time.toDouble()) }

    private fun holds(e: Ext, pattern: String) = pattern in e.manifest.hosts || pattern in e.granted || "<all_urls>" in e.manifest.hosts + e.granted || "*://*/*" in e.manifest.hosts + e.granted
    private fun offered(e: Ext, p: String): Boolean {
        val all = e.manifest.optional + e.manifest.hosts
        if (p in all) return true
        // A single site out of a wider offer.
        if ("://" !in p) return false
        return all.any { it == "<all_urls>" || it == "*://*/*" || UrlRules.match(it)?.let { r -> Regex(r).containsMatchIn(p.replace("*://", "https://").replace("*.", "x.").replace("*", "x")) } == true }
    }

    /** Opens what an extension points to: its own pages in a panel, sites in a tab. */
    fun openFor(e: Ext, url: String, show: Boolean, secure: Boolean = false): BrowserTab? {
        val w = world ?: return null
        val u = Uri.parse(url)
        if (ExtFiles.owner(u.host) == e.id) { w.page(e, url.substringAfter(ExtFiles.HOME + "/", "")); return null }
        if (u.scheme == null && url.isNotEmpty()) { w.page(e, url.trimStart('/')); return null }
        return if (url.startsWith("http")) w.open(url, secure, show) else if (url.isEmpty()) w.open("", secure, show) else null
    }

    private fun look(e: Ext) = looks.getOrPut(e.id) { Look() }

    private fun button(e: Ext, m: String, o: JSONObject, done: (Any?) -> Unit, fail: (String) -> Unit) {
        val l = look(e)
        val tab = tabOf(o.opt("tabId"))?.id
        fun put(key: String, v: Any?) { val k = if (tab == null) key else "$key@$tab"; if (v == null) l.values.remove(k) else l.values[k] = v }
        when (m) {
            "setBadgeText" -> put("text", if (o.isNull("text")) null else o.optString("text").take(6))
            "setBadgeBackgroundColor" -> put("color", color(o.opt("color")))
            "setTitle" -> put("title", o.optString("title"))
            "setPopup" -> put("popup", o.optString("popup").substringAfter(ExtFiles.HOME + "/").trimStart('/'))
            "setIcon" -> {
                val bytes = o.optString("data").substringAfter(',', "").takeIf { it.isNotEmpty() }?.let { Base64.decode(it, Base64.DEFAULT) }
                val path = (o.opt("path") as? String) ?: o.optJSONObject("path")?.let { p -> p.keys().asSequence().maxByOrNull { it.toIntOrNull() ?: 0 }?.let(p::optString) }
                val b = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: path?.let { e.file(it.substringAfter(ExtFiles.HOME + "/")) }?.let { BitmapFactory.decodeFile(it.path) }
                if (b != null) put("icon", b.asImageBitmap())
            }
            "enable", "show" -> put("on", true)
            "disable", "hide" -> put("on", false)
            "openPopup" -> world?.popup(e)
            "getBadgeText" -> return done(badge(e, tab))
            "getTitle" -> return done(l.of("title", tab) as? String ?: e.manifest.actionTitle ?: e.name)
            "getPopup" -> return done(l.of("popup", tab) as? String ?: e.manifest.popup ?: "")
            "isEnabled" -> return done(enabled(e, tab))
            "getBadgeBackgroundColor" -> return done(JSONArray(listOf(0, 0, 0, 255)))
            "getUserSettings" -> return done(JSONObject().put("isOnToolbar", e.pinned))
        }
        done(null)
    }

    private fun color(v: Any?): Int? = when (v) {
        is JSONArray -> android.graphics.Color.argb(v.optInt(3, 255), v.optInt(0), v.optInt(1), v.optInt(2))
        is String -> runCatching { android.graphics.Color.parseColor(if (v.matches(Regex("#[0-9a-fA-F]{3}"))) "#" + v.drop(1).map { "$it$it" }.joinToString("") else v) }.getOrNull()
        else -> null
    }

    // ---- Storage ----

    private fun <T> storage(e: Ext, area: String, f: (JSONObject) -> T): T = when (area) {
        "session" -> f(sessions.getOrPut(e.id) { JSONObject() })
        "managed" -> f(JSONObject())
        else -> ExtShelf.store(e).use { all -> f(all.optJSONObject(area) ?: JSONObject().also { all.put(area, it) }) }
    }

    private fun change(e: Ext, area: String, o: JSONObject = JSONObject(), drop: List<String> = emptyList()) {
        if (area == "managed") return
        val changes = JSONObject()
        storage(e, area) { data ->
            for (k in o.keys()) {
                val was = data.opt(k)
                val now = o.get(k)
                if (was != null && was.toString() == now.toString()) continue
                changes.put(k, JSONObject().put("newValue", now).also { if (was != null) it.put("oldValue", was) })
                data.put(k, now)
            }
            for (k in drop) data.remove(k)?.let { changes.put(k, JSONObject().put("oldValue", it)) }
        }
        if (changes.length() == 0) return
        if (area != "session") ExtShelf.store(e).save()
        // As text already, since the data can change again before a page gets it.
        val copy = JSONObject(changes.toString())
        contexts.values.filter { it.owner === e && (area != "session" || it.kind != "content") }.forEach { event(it, "storage.onChanged", copy, area) }
        if (backs[e.id] == null && "storage.onChanged" in e.wakes) wake(e) { contexts.values.filter { it.owner === e && it.kind == "background" }.forEach { event(it, "storage.onChanged", copy, area) } }
    }

    // ---- Alarms, only while the app is open ----

    private val alarmLists = HashMap<String, LinkedHashMap<String, JSONObject>>()
    private val plans = HashMap<Pair<String, String>, Runnable>()
    private fun alarms(e: Ext) = alarmLists.getOrPut(e.id) {
        LinkedHashMap<String, JSONObject>().also { m -> ExtShelf.store(e).use { it.optJSONArray("_alarms") }?.let { l -> for (i in 0 until l.length()) l.optJSONObject(i)?.let { o -> m[o.optString("name")] = o } } }
    }
    private fun saveAlarms(e: Ext) = ExtShelf.store(e).let { s -> s.use { it.put("_alarms", JSONArray(alarms(e).values)) }; s.save() }

    private fun plan(e: Ext, al: JSONObject) {
        val name = al.optString("name")
        plans.remove(e.id to name)?.let(main::removeCallbacks)
        val r = Runnable {
            if (!e.on || ExtShelf.ext(e.id) !== e || alarms(e)[name] !== al) return@Runnable
            val every = al.optDouble("periodInMinutes", 0.0)
            fire(e, "alarms.onAlarm", JSONObject(al.toString()))
            if (every > 0) { al.put("scheduledTime", System.currentTimeMillis() + every * 60_000); plan(e, al) } else alarms(e).remove(name)
            saveAlarms(e)
        }
        plans[e.id to name] = r
        main.postDelayed(r, (al.optDouble("scheduledTime").toLong() - System.currentTimeMillis()).coerceAtLeast(500))
    }

    // ---- Block rules ----

    private val sessionRules = HashMap<String, JSONArray>()
    private fun saved(e: Ext, set: String): JSONArray = (if (set == "_session") sessionRules[e.id] else ExtShelf.store(e).use { it.optJSONArray("_rules") }) ?: JSONArray()
    private fun rulesets(e: Ext): Set<String> = ExtShelf.store(e).use { it.optJSONArray("_sets") }?.strings()?.toSet() ?: e.manifest.blockLists.map { it.first }.toSet()

    private fun loadRules(e: Ext) {
        if (!e.may("declarativeNetRequest") && !e.may("declarativeNetRequestWithHostAccess")) return
        val on = rulesets(e)
        val own = saved(e, "_dynamic")
        pool.execute {
            val n = NetRules()
            var big = false
            val all = e.manifest.raw.optJSONObject("declarative_net_request")?.optJSONArray("rule_resources")
            for (i in 0 until (all?.length() ?: 0)) all?.optJSONObject(i)?.takeIf { it.optString("id") in on }?.let { r ->
                val f = e.file(r.optString("path")) ?: return@let
                // A rule takes well over a hundred letters, so a file this big has too many to even look.
                if (f.length() > 3 shl 20 || n.size > NetRules.MOST || !runCatching { n.put(r.optString("id"), JSONArray(f.readText())) }.getOrDefault(true)) big = true
            }
            n.put("_dynamic", own)
            main.post { e.bigLists = big; if (e.on) rules[e.id] = n }
        }
    }

    // ---- Running code in a page ----

    private fun files(e: Ext, names: JSONArray?): String = names.strings().joinToString("\n;\n") { e.file(it)?.readText().orEmpty() }

    private fun inject(e: Ext, o: JSONObject, done: (Any?) -> Unit, fail: (String) -> Unit) {
        val target = o.optJSONObject("target") ?: JSONObject()
        val f = o.optString("func")
        val code = if (f.isNotEmpty()) "return ($f).apply(null,${o.optJSONArray("args") ?: "[]"})" else files(e, o.optJSONArray("files"))
        run(e, tabOf(target.opt("tabId")), target.optBoolean("allFrames") || target.has("frameIds"), target.optJSONArray("frameIds"), code, o.optString("world") == "MAIN", done, fail, body = f.isNotEmpty())
    }

    /** Runs [code] on a page and answers with a list of `{frameId, result}`. [body] is code that returns something. */
    private fun run(e: Ext, t: BrowserTab?, all: Boolean, frames: JSONArray?, code: String, page: Boolean, done: (Any?) -> Unit, fail: (String) -> Unit, body: Boolean = false) {
        if (t == null) return fail("No such tab")
        if (!canUse(e, t)) return fail("Cannot access contents of the page. Extension manifest must request permission to access the respective host.")
        val view = browser.tabs[t.id]?.webView ?: return fail("The page isn't open")
        if (page) {
            val whole = if (body) "(function(){$code})()" else code
            return view.evaluateJavascript("(function(){try{return JSON.stringify({v:(0,function(){return ${if (body) whole else "void(function(){$code\n}).call(window)"}})()})}catch(e){return JSON.stringify({e:String(e)})}})()") { raw ->
                val r = runCatching { JSONObject(org.json.JSONTokener(raw).nextValue() as String) }.getOrDefault(JSONObject())
                if (r.has("e")) e.note(r.optString("e"))
                done(JSONArray().put(JSONObject().put("frameId", 0).put("result", r.opt("v") ?: JSONObject.NULL)))
            }
        }
        val want = frames?.let { l -> (0 until l.length()).map { l.optInt(it) } }
        val to = contexts.values.filter { it.owner === e && it.tab == t.id && it.kind == "content" && (if (want != null) it.frame in want else all || it.top) }
        if (to.isEmpty()) return fail("Reload the page first")
        val out = JSONArray()
        var left = to.size
        fun one(c: Ctx, v: Any?) { out.put(JSONObject().put("frameId", c.frame).put("result", v ?: JSONObject.NULL)); if (--left == 0) done(out) }
        for (c in to) {
            val job = word(12)
            jobs[job] = { v: Any? -> one(c, v) } to { why: String -> e.note(why); one(c, null) }
            val fn = "function(chrome,browser){\n;$code\n}"
            if (apart) {
                val b = bridge(e).name
                val js = if (body) "globalThis['${b}_run']('$job',$fn)" else code
                c.reply.executeJavaScript(js, object : androidx.webkit.WebViewOutcomeReceiver<String, androidx.webkit.JavaScriptExecutionException> {
                    // Files run as they are, so what one declares the next can use. The last value is the answer.
                    override fun onResult(result: String?) { if (!body) jobs.remove(job)?.first?.invoke(result?.let { r -> runCatching { org.json.JSONTokener(r).nextValue() }.getOrNull() }) }
                    override fun onError(error: androidx.webkit.JavaScriptExecutionException) { jobs.remove(job)?.second?.invoke(error.message ?: "It didn't run") }
                })
            } else if (c.top) {
                val door = "_" + word(16)
                val key = word(16)
                doors[job] = { view.evaluateJavascript("window['$door']('$key',$fn)", null) }
                send(c, JSONObject().put("door", door).put("key", key).put("job", job))
            } else jobs.remove(job)?.first?.invoke(null)
        }
        // A page that went away in the middle never answers.
        main.postDelayed({ if (left > 0) { left = 0; done(out) } }, 30_000)
    }

    private fun style(e: Ext, t: BrowserTab?, all: Boolean, css: String, off: Boolean, done: (Any?) -> Unit, fail: (String) -> Unit) {
        if (t == null) return fail("No such tab")
        if (!canUse(e, t)) return fail("Cannot access contents of the page. Extension manifest must request permission to access the respective host.")
        val key = "x" + css.hashCode()
        contexts.values.filter { it.owner === e && it.tab == t.id && it.kind == "content" && (all || it.top) }.forEach { send(it, JSONObject().put("css", ExtFiles.css(e, css)).put("key", key).put("off", off)) }
        done(null)
    }

    // ---- The web ----

    private fun fetch(o: JSONObject, route: String, jar: CookieManager?, done: (Any?) -> Unit, fail: (String) -> Unit, agent: String = UserAgents.build(activity, false)) {
        val heads = ArrayList<Pair<String, String>>()
        o.optJSONArray("headers")?.let { l -> for (i in 0 until l.length()) l.optJSONArray(i)?.let { heads += it.optString(0) to it.optString(1) } }
        if (o.has("user") && !o.isNull("user")) heads += "Authorization" to "Basic " + Base64.encodeToString("${o.optString("user")}:${o.optString("password")}".toByteArray(), Base64.NO_WRAP)
        val body = o.optString("body").takeIf { !o.isNull("body") && it.isNotEmpty() }?.let { Base64.decode(it, Base64.DEFAULT) }
        val named = heads.firstOrNull { it.first.equals("User-Agent", true) }?.second
        pool.execute {
            val r = runCatching {
                val x: Downloads.Answer = browser.downloads.request(o.optString("url"), o.optString("method", "GET"), heads.filterNot { it.first.equals("User-Agent", true) }, body, route, named ?: agent, jar, o.optString("cookie").takeIf { !o.isNull("cookie") }, o.optString("redirect", "follow"))
                JSONObject().put("status", x.status).put("reason", x.reason).put("url", x.url).put("headers", JSONArray(x.headers.map { JSONArray().put(it.first).put(it.second) })).put("body", Base64.encodeToString(x.body, Base64.NO_WRAP))
            }
            main.post { r.fold(done) { fail(it.message ?: "It didn't load") } }
        }
    }

    // ---- The calls of gm.js ----

    private fun gm(s: UserScript, c: Ctx, m: String, a: JSONArray, done: (Any?) -> Unit, fail: (String) -> Unit) {
        val w = world ?: return fail("Not ready")
        val holder = c.tab?.let { browser.tabs[it] } ?: return fail("The page is gone")
        val may = { n: String -> "GM_$n" in s.meta.grants || "GM.$n" in s.meta.grants }
        when (m) {
            "log" -> s.note(a.optString(1))
            "gm.set" -> {
                val o = a.optJSONObject(0) ?: return
                ExtShelf.store(s).let { st -> st.use { all -> for (k in o.keys()) o.optJSONObject(k)?.let { all.put(k, it.get("v")) } ?: all.remove(k) }; st.save() }
                // The next page starts with these values already in it.
                s.stamp++
                val out = JSONObject().also { r -> for (k in o.keys()) r.put(k, o.optJSONObject(k) ?: JSONObject()) }
                contexts.values.filter { it.owner === s && it !== c }.forEach { event(it, "values", out) }
                done(null)
            }
            "gm.fetch" -> {
                if (!may("xmlhttpRequest") && !may("xmlHttpRequest")) return fail("The script didn't ask for this")
                val o = a.optJSONObject(0) ?: return
                val to = UrlUtil.host(o.optString("url")).lowercase()
                val go = { fetch(o, holder.proxyKey, if (o.optBoolean("cookies", true)) holder.cookieJar() else null, done, fail, holder.webView?.settings?.userAgentString.orEmpty()) }
                val own = UrlUtil.host(c.url).lowercase()
                val known = to == own || s.meta.connects.any { it == "*" || UrlRules.onSite(to, listOf(if (it == "self") own else it)) } || UrlRules.onSite(to, s.allowed)
                if (known) go()
                else w.sure(s, "Let ${s.name} use $to?", "The script didn't say it would.", "Allow") { ok -> if (ok) { s.allowed = s.allowed + to; ExtShelf.save(); go() } else fail("Not allowed") }
            }
            "gm.open" -> if (may("openInTab") && a.optString(0).startsWith("http")) done(w.open(a.optString(0), holder.secure, a.optBoolean(1)).id) else fail("Not allowed")
            "gm.close" -> w.tabs().firstOrNull { it.id == a.optString(0) }?.let(w::close)
            "gm.shut" -> if ("window.close" in s.meta.grants) w.tabs().firstOrNull { it.id == holder.id }?.let(w::close)
            "gm.copy" -> if (may("setClipboard")) w.copy(a.optString(0))
            "gm.note" -> if (may("notification")) { val o = a.optJSONObject(0) ?: JSONObject(); w.say(s, o.optString("title"), o.optString("text")) { done(true) } }
            "gm.download" -> if (may("download") && a.optString(0).startsWith("http")) {
                val name = a.optString(1).substringAfterLast('/').replace("\"", "")
                browser.downloads.start(holder.id, a.optString(0), holder.webView?.settings?.userAgentString, name.takeIf { it.isNotEmpty() }?.let { "attachment; filename=\"$it\"" }, null, -1, holder.cookieFor(a.optString(0)), ask = false)
                done(null)
            } else fail("Not allowed")
            "gm.menu" -> if (c.top) menus.getOrPut(holder.id) { mutableStateListOf() }.let { l -> l.removeAll { it.ctx === c && it.id == a.optString(0) }; l += Command(s, a.optString(0), a.optString(1).take(80), c) }
            "gm.unmenu" -> menus[holder.id]?.removeAll { it.ctx === c && it.id == a.optString(0) }
            else -> fail("$m isn't available")
        }
    }

    private companion object {
        /** In place of an addon's ID, for the line Greasy Fork looks for. */
        private const val SHOP = "shop"
        const val NOBODY = "Could not establish connection. Receiving end does not exist."
        const val SLEEPY = 90_000L
    }
}
