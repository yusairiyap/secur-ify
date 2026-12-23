package com.zr.securify.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Javascript
import androidx.compose.material.icons.rounded.Update
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.UrlUtil
import com.zr.securify.ext.Addon
import com.zr.securify.ext.Crx
import com.zr.securify.ext.Ext
import com.zr.securify.ext.ExtProblem
import com.zr.securify.ext.ExtShelf
import com.zr.securify.ext.ExtWorld
import com.zr.securify.ext.ScriptMeta
import com.zr.securify.ext.StoreUpdates
import com.zr.securify.ext.UserScript
import com.zr.securify.net.Online
import com.zr.securify.web.TabHolder
import com.zr.securify.web.UserAgents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** Extensions and userscripts as the screens see them: adding, updating, opening, and answering what they ask. */
@Stable
class Addons(private val app: AppState) : ExtWorld {
    /** IDs being downloaded right now. */
    val busy = mutableStateListOf<String>()
    var checking by mutableStateOf(false)
        private set
    /** Updates that want more than before, so they wait for a yes: name by ID. */
    val waiting = mutableStateListOf<String>()

    /** Closes the popup that's open, if any. */
    internal var shut: (() -> Unit)? = null
    /** The popup that's open. */
    internal var showing: com.zr.securify.ext.ExtPage? = null

    /** Before the first page opens, so what's added works on it too. */
    fun load() {
        ExtShelf.load(app.activity, app.prefs)
        app.host.ext.world = this
    }

    /** Their background pages, once the screen is up. */
    fun start() { if (app.host.ext.works) app.host.ext.startAll() }

    // ---- What extensions ask of the browser ----

    override val library get() = app.library
    override fun tabs(): List<BrowserTab> = app.model.tabs
    override fun active(): BrowserTab = app.model.focusedTab
    override fun open(url: String, secure: Boolean, show: Boolean): BrowserTab {
        if (show) shut?.invoke()
        return app.model.newTab(secure = secure, url = url.ifEmpty { null }, show = show)
    }
    override fun go(tab: BrowserTab, url: String) = app.model.navigate(tab, url)
    override fun show(tab: BrowserTab) { app.model.selectTab(tab.id, app.model.paneOfTab(tab.id) ?: app.model.focusedPane) }
    override fun close(tab: BrowserTab) = app.model.closeTab(tab.id)
    override fun copy(text: String) = app.copyText(text, "Text")
    override fun page(ext: Ext, path: String) { shut?.invoke(); app.openExtPage(ext, path) }
    override fun popup(ext: Ext) { app.tapAddon(ext, null) }
    override fun say(from: Addon, title: String, text: String, onTap: () -> Unit) =
        app.ui.notify(title.take(80), if (from is Ext) Icons.Rounded.Extension else Icons.Rounded.Javascript, listOf("Open" to onTap), detail = text.take(240).ifBlank { null })

    private val asking = HashSet<String>()

    override fun sure(from: Addon, title: String, text: String, yes: String, done: (Boolean) -> Unit) {
        // One question at a time, so nothing can bury the screen in them.
        if (!asking.add(from.id)) return done(false)
        app.ui.launch {
            val ok = try { app.ui.confirm(title, text, yes, icon = Icons.Rounded.Extension) } finally { asking.remove(from.id) }
            done(ok)
        }
    }

    // ---- Adding ----

    /** Downloads something for this browser itself, on the route [from] uses. */
    private suspend fun get(url: String, from: BrowserTab? = null): ByteArray = withContext(Dispatchers.IO) {
        val key = from?.let { app.host.tabs[it.id]?.proxyKey } ?: TabHolder.SHARED_KEY
        val a = app.host.downloads.request(url, "GET", emptyList(), null, key, UserAgents.build(app.activity, false), null, most = 120 shl 20)
        if (a.status !in 200..299) throw ExtProblem(if (a.status == 404 || a.status == 204) "It isn't there anymore" else "The site answered with error ${a.status}")
        if (a.body.isEmpty()) throw ExtProblem("The store has no version for this browser")
        a.body
    }

    private fun words(e: Throwable) = (e as? ExtProblem)?.message ?: if (Online.now != Online.State.ON) "You're offline" else "It didn't download. Try again"

    /** Fetches an extension from its store, checks it, and asks before adding it. */
    fun add(id: String, edge: Boolean, from: BrowserTab? = null) {
        if (id in busy) return
        if (!app.host.ext.works) return app.ui.notify("Extensions need a newer Android System WebView", Icons.Rounded.Extension, tone = NoticeTone.BAD)
        busy += id
        app.ui.launch {
            try { fetch(id, edge, from)?.let { offer(it) } }
            catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; app.ui.notify("Couldn't add it", Icons.Rounded.Extension, tone = NoticeTone.BAD, detail = words(e)) }
            finally { busy -= id }
        }
    }

    private suspend fun fetch(id: String, edge: Boolean, from: BrowserTab?): ExtShelf.Ready? {
        val bytes = get(Crx.downloadUrl(id, UserAgents.chromeMajor(app.activity).toString(), edge), from)
        return withContext(Dispatchers.IO) {
            val f = File.createTempFile("ext", ".crx", app.activity.cacheDir)
            try { f.writeBytes(bytes); ExtShelf.open(f, id, if (edge) "edge" else "chrome") } finally { f.delete() }
        }
    }

    private suspend fun offer(r: ExtShelf.Ready) {
        if (app.askToAdd(r)) finish(r) else withContext(Dispatchers.IO) { ExtShelf.drop(r) }
    }

    private suspend fun finish(r: ExtShelf.Ready, quiet: Boolean = false) {
        val (e, old) = ExtShelf.add(r)
        app.host.ext.stop(e.id)
        app.host.ext.start(e, if (old == null) "install" else "update", old)
        waiting -= e.id
        if (quiet) return
        app.ui.notify(if (old == null) "${e.name} added" else "${e.name} updated", Icons.Rounded.Extension, listOf("Open" to { app.tapAddon(e, null) }, "Reload page" to { reload() }), tone = NoticeTone.GOOD)
    }

    fun reload() { app.model.focusedTab.takeIf { !it.showHome && it.created }?.let { app.model.native.tab("reload", it.id) } }

    /** An extension or a script from a file on the phone. */
    fun addFile() = app.ui.launch {
        val f = app.docFiles.openFile("*/*") ?: return@launch
        try {
            val text = withContext(Dispatchers.IO) { if (f.length() < 5 shl 20) f.readText() else "" }
            if (ScriptMeta.read(text) != null) offerScript(text, "")
            else offer(withContext(Dispatchers.IO) { ExtShelf.open(f, null, null) })
        } catch (e: ExtProblem) {
            app.ui.notify("Couldn't add it", Icons.Rounded.Extension, tone = NoticeTone.BAD, detail = e.message)
        } catch (e: java.io.IOException) {
            app.ui.notify("Couldn't add it", Icons.Rounded.Extension, tone = NoticeTone.BAD, detail = "The file couldn't be read")
        } finally { f.delete() }
    }

    /** A tapped link to a userscript. */
    fun addScript(url: String, from: BrowserTab?) {
        if (url in busy) return
        busy += url
        app.ui.launch {
            try { offerScript(get(url, from).toString(Charsets.UTF_8), url, from) }
            catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; app.ui.notify("Couldn't add the script", Icons.Rounded.Javascript, tone = NoticeTone.BAD, detail = words(e)) }
            finally { busy -= url }
        }
    }

    private suspend fun offerScript(code: String, url: String, from: BrowserTab? = null) {
        val meta = ScriptMeta.read(code) ?: throw ExtProblem("This isn't a userscript")
        val old = ExtShelf.scripts.firstOrNull { it.meta.id == meta.id }
        if (!app.askToAdd(code, meta, old)) return
        val got = parts(meta, old, from, url)
        com.zr.securify.core.Steps.add("a script is added: ${if (from?.secure == true) "from a secure tab" else meta.name}")
        val s = ExtShelf.put(code, url, got.first, old)
        if (got.second.isNotEmpty()) {
            for (u in got.second) s.note("Didn't download: $u")
            app.ui.notify("${s.name} added", Icons.Rounded.Javascript, listOf("Details" to { app.showAddon(s) }), tone = NoticeTone.BAD, detail = "A file it needs is missing: ${UrlUtil.host(got.second[0])}")
        } else app.ui.notify(if (old == null) "${s.name} added" else "${s.name} updated", Icons.Rounded.Javascript, listOf("Reload page" to { reload() }), tone = NoticeTone.GOOD)
    }

    /** Saves a script written or changed here. */
    suspend fun saveScript(code: String, was: UserScript?): UserScript {
        val meta = ScriptMeta.read(code) ?: throw ExtProblem("The ==UserScript== lines at the top are missing")
        val got = parts(meta, was, null, was?.source.orEmpty())
        return ExtShelf.put(code, "", got.first, was, edited = true).also { s -> for (u in got.second) s.note("Didn't download: $u") }
    }

    /**
     * The files a script's header names, and the addresses that didn't answer. Ones it already had aren't
     * fetched again. A missing one doesn't keep the script out: many work without, and updates try again.
     */
    private suspend fun parts(meta: ScriptMeta, old: UserScript?, from: BrowserTab?, base: String): Pair<JSONObject, List<String>> {
        val had = old?.let { ExtShelf.parts(it) } ?: JSONObject()
        val out = JSONObject()
        val lost = ArrayList<String>()
        for (u in (meta.requires + meta.resources.values).distinct()) {
            val was = had.optJSONObject(u)
            if (was != null) { out.put(u, was); continue }
            var bytes: ByteArray? = null
            for (go in 1..2) {
                try { bytes = get(runCatching { java.net.URI(base).resolve(u).toString() }.getOrDefault(u).substringBefore('#'), from); break }
                catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; if (go == 1) delay(700) }
            }
            if (bytes == null) { lost += u; continue }
            out.put(u, withContext(Dispatchers.Default) {
                JSONObject().put("text", bytes.toString(Charsets.UTF_8)).put("type", com.zr.securify.ext.ExtFiles.type(u.substringBefore('?').substringBefore('#')))
                    // Pictures and the like, which text would spoil. Scripts never ask for theirs this way.
                    .also { if (u in meta.resources.values) it.put("data", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)) }
            })
        }
        return out to lost
    }

    // ---- Changing ----

    fun turn(a: Addon, on: Boolean) {
        a.on = on
        ExtShelf.changed(a)
        if (a is Ext) if (on) app.host.ext.start(a, null) else app.host.ext.stop(a.id)
        again()
    }

    fun change(a: Addon, f: () -> Unit) { f(); ExtShelf.changed(a); again() }

    /** What a page has already loaded stays until it loads again. */
    private fun again() {
        if (!app.model.focusedTab.showHome && app.model.focusedTab.created) app.ui.snack("Reload the page to see the change", "Reload") { reload() }
    }

    suspend fun remove(a: Addon): Boolean {
        val text = if (a is Ext) "What it saved goes too" else "The script and what it saved go too"
        if (!app.ui.confirm("Remove ${a.name}?", text, "Remove", danger = true)) return false
        app.host.ext.stop(a.id)
        ExtShelf.remove(a)
        waiting -= a.id
        return true
    }

    // ---- Updates ----

    /** Looks for newer versions. By itself at most once a day, and then only says something when there's news. */
    fun update(quiet: Boolean = false) {
        if (checking) return
        checking = true
        app.ui.launch {
            var done = 0
            var failed = false
            try {
                for ((edge, list) in ExtShelf.exts.filter { it.store != null }.groupBy { it.store == "edge" }) try {
                    val chrome = UserAgents.chromeMajor(app.activity).toString()
                    val news = StoreUpdates.read(get(StoreUpdates.url(list.associate { it.id to it.version }, chrome, edge)).toString(Charsets.UTF_8))
                    for (e in list) {
                        if (Crx.compare(news[e.id] ?: continue, e.version) <= 0) continue
                        val r = fetch(e.id, edge, null) ?: continue
                        val more = r.manifest.asks().filter { n -> n.strong && e.manifest.asks().none { it.words == n.words } }
                        // Asking for more than they agreed to waits for them.
                        if (more.isNotEmpty() && quiet) { if (e.id !in waiting) waiting += e.id; withContext(Dispatchers.IO) { ExtShelf.drop(r) } }
                        else if (more.isNotEmpty()) offer(r)
                        else { finish(r, quiet = true); done++ }
                    }
                } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; failed = true }
                for (s in ExtShelf.scripts.toList()) {
                    val at = s.meta.updateUrl ?: s.source
                    // A file that didn't download when it was added gets another try.
                    val names = s.meta.requires + s.meta.resources.values
                    if (names.any { !ExtShelf.parts(s).has(it) }) runCatching { parts(s.meta, s, null, s.source).first }.getOrNull()?.let { if (it.length() > ExtShelf.parts(s).length()) ExtShelf.put(s.code, s.source, it, s, s.edited) }
                    // Their own changes aren't written over.
                    if (s.edited || !at.startsWith("https://")) continue
                    try {
                        val head = ScriptMeta.read(get(at).toString(Charsets.UTF_8)) ?: continue
                        if (Crx.compare(head.version, s.version) <= 0) continue
                        val code = get((s.meta.downloadUrl ?: s.source).takeIf { it.startsWith("https://") } ?: at).toString(Charsets.UTF_8)
                        val meta = ScriptMeta.read(code)?.takeIf { it.id == s.meta.id } ?: continue
                        if (meta.rules.toSet() != s.meta.rules.toSet() || !s.meta.connects.containsAll(meta.connects)) { if (quiet) { if (s.id !in waiting) waiting += s.id } else offerScript(code, s.source); continue }
                        ExtShelf.put(code, s.source, parts(meta, s, null, s.source).first, s)
                        done++
                    } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; failed = true }
                }
                if (!failed) { ExtShelf.checked = System.currentTimeMillis(); ExtShelf.save() }
            } finally { checking = false }
            if (waiting.isNotEmpty() && quiet) app.ui.notify("Updates want your OK", Icons.Rounded.Update, listOf("Look" to { app.openExtensions() }))
            else if (!quiet) app.ui.toast(if (done > 0) "$done updated" else if (failed) "Couldn't check. Try again later" else "Everything is up to date")
        }
    }

    internal suspend fun daily() {
        delay(20_000)
        if (Online.now == Online.State.ON && (ExtShelf.exts.any { it.store != null } || ExtShelf.scripts.isNotEmpty()) && System.currentTimeMillis() - ExtShelf.checked > 24 * 3600_000L) update(quiet = true)
    }

    /** Puts an extension's button or a script's switch to use. See [tapAddon]. */
    fun where(tab: BrowserTab, a: Addon): Boolean = app.host.ext.runs(a, tab.secure) && !a.offOn(tab.url) && !tab.showHome &&
        (a is Ext || a is UserScript && com.zr.securify.ext.UrlRules.hits(a.meta.rules, tab.url) && !com.zr.securify.ext.UrlRules.hits(a.meta.excludes, tab.url))
}

/** Tells extensions about tabs as they come, go and take the screen. */
@Composable
fun AddonWatcher() {
    val app = LocalApp.current
    LaunchedEffect(Unit) {
        app.addons.start()
        app.addons.daily()
    }
    LaunchedEffect(Unit) {
        var had = app.model.tabs.map { it.id }.toSet()
        snapshotFlow { app.model.tabs.map { it.id }.toSet() }.collect { now ->
            for (id in now - had) app.host.ext.tabEvent(id, "created")
            for (id in had - now) app.host.ext.tabEvent(id, "removed")
            had = now
        }
    }
    LaunchedEffect(Unit) { snapshotFlow { app.model.focusedTab.id }.collect { app.host.ext.tabEvent(it, "active") } }
}

/** What a tap on an extension or script does here: its popup beside [at], its own action, or its page in secur-ify. */
fun AppState.tapAddon(a: Addon, at: Rect?) {
    val tab = model.focusedTab
    val h = host.ext
    if (a !is Ext) return showAddon(a)
    when {
        tab.veiled -> ui.toast("Unlock your secure tabs first")
        !a.on -> ui.snack("${a.name} is off", "Turn on") { addons.turn(a, true) }
        !h.works -> ui.toast("Extensions need a newer Android System WebView")
        tab.secure && !a.secure -> ui.snack("${a.name} is off in secure tabs", "Allow") { addons.change(a) { a.secure = true } }
        h.looks[a.id]?.of("panelTap", null) == true && h.sidePage(a) != null -> openExtPage(a, h.sidePage(a)!!)
        !h.enabled(a, tab.id) -> showAddon(a)
        h.popupOf(a, tab) != null -> openExtPopup(a, h.popupOf(a, tab)!!, tab, at)
        h.tapped(a, tab) -> Unit
        h.sidePage(a) != null -> openExtPage(a, h.sidePage(a)!!)
        a.manifest.options != null -> openExtPage(a, a.manifest.options)
        else -> showAddon(a)
    }
}
