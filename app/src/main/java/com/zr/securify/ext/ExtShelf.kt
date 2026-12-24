package com.zr.securify.ext

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.zr.securify.Diag
import com.zr.securify.core.SavedPrefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** What extensions and userscripts have in common on the shelf: on or off, and where. */
@Stable
abstract class Addon(val id: String) {
    abstract val name: String
    abstract val version: String
    abstract val about: String
    var on by mutableStateOf(true)
    /** Allowed in secure tabs too. Off until they say so. */
    var secure by mutableStateOf(false)
    /** Sites it was switched off for. */
    var off by mutableStateOf(listOf<String>())
    /** Shown in the extensions widget. */
    var pinned by mutableStateOf(true)
    var added = 0L
    var icon by mutableStateOf<ImageBitmap?>(null)
    /** What went wrong lately, newest first. */
    val log = mutableStateListOf<String>()
    /** Changes whenever pages need its newer scripts. */
    @Volatile var stamp = 0

    fun note(text: String) {
        val line = text.take(600)
        if (log.firstOrNull() == line) return
        log.add(0, line)
        while (log.size > 30) log.removeAt(log.size - 1)
    }

    fun offOn(url: String): Boolean = UrlRules.onSite(com.zr.securify.core.UrlUtil.host(url).lowercase(), off)
}

@Stable
class Ext(id: String, val dir: File, val manifest: ExtManifest, val words: Messages) : Addon(id) {
    override val name get() = manifest.name
    override val version get() = manifest.version
    override val about get() = manifest.about
    /** Permissions given later, when it asked while in use. */
    var granted by mutableStateOf(setOf<String>())
    /** Came from Microsoft's store, so updates do too. Null for a file. */
    var store: String? = null
    /** Events its background listens for, so it can sleep until one comes. */
    var wakes = setOf<String>()
    /** Its lists of blocked addresses are too long to run beside the app's own blocker. */
    var bigLists = false

    fun may(p: String) = p in manifest.permissions || p in granted
    val hosts: List<String> get() = (manifest.hosts + granted.filter { "://" in it || it == "<all_urls>" }).mapNotNull(UrlRules::match)
    fun mayTouch(url: String) = UrlRules.hits(hosts, url)

    /** A file of its own, or null when the name points somewhere else. */
    fun file(path: String): File? = File(dir, path.substringBefore('?').substringBefore('#').trimStart('/')).takeIf { it.isFile && it.canonicalPath.startsWith(dir.canonicalPath + File.separator) }
}

@Stable
class UserScript(id: String, val file: File) : Addon(id) {
    var code by mutableStateOf("")
    var meta by mutableStateOf(ScriptMeta(emptyMap()))
    override val name get() = meta.name
    override val version get() = meta.version
    override val about get() = meta.about
    /** Where it came from, to look for newer versions. */
    var source = ""
    /** Changed by hand, so an update would throw their work away. */
    var edited by mutableStateOf(false)
    /** Servers they let it talk to when it asked. */
    var allowed by mutableStateOf(setOf<String>())
    val partsFile get() = File(file.parentFile, "${file.name}.parts.json")
    val valuesFile get() = File(file.parentFile, "${file.name}.values.json")
}

/** Keeps one JSON object in a file, written a moment after the last change. */
class JsonFile(private val file: File) {
    val data: JSONObject = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
    private var due = false

    @Synchronized fun <T> use(f: (JSONObject) -> T): T = f(data)

    fun save() {
        synchronized(this) { if (due) return; due = true }
        worker.execute {
            Thread.sleep(150)
            val text = synchronized(this) { due = false; data.toString() }
            runCatching {
                file.parentFile?.mkdirs()
                val part = File(file.path + ".part")
                part.writeText(text)
                part.renameTo(file)
            }.onFailure { Diag.error("extensions", "Couldn't save ${file.name}", it) }
        }
    }

    companion object { private val worker = Executors.newSingleThreadExecutor() }
}

/**
 * Everything added to the browser, for all its windows: extensions, each unpacked in a folder of its
 * own, and userscripts, each a text file. The list itself is a setting, so it's in the backup.
 */
object ExtShelf {
    val exts = mutableStateListOf<Ext>()
    val scripts = mutableStateListOf<UserScript>()
    /** Extensions a restored backup names whose files aren't on this phone yet: ID and name. */
    val missing = mutableStateListOf<Pair<String, String>>()
    var stamp by mutableIntStateOf(0)
        private set
    /** When updates were last looked for. */
    var checked = 0L

    private var loaded = false
    private lateinit var prefs: SavedPrefs
    private lateinit var home: File
    private lateinit var files: File
    private val stores = HashMap<String, JsonFile>()

    fun load(context: Context, p: SavedPrefs) {
        if (loaded) return
        loaded = true
        prefs = p
        files = com.zr.securify.core.Profiles.dir(context.applicationContext)
        home = File(files, "ext")
        read(p.getString("extensions")).forEach { o ->
            val id = o.optString("id")
            if (!id.matches(Regex("[a-z0-9]{8,40}"))) return@forEach
            val dir = File(home, "$id/${o.optString("folder")}")
            val made = runCatching { ExtManifest.load(dir) }.getOrNull()
            if (made == null) { missing += id to o.optString("name"); held[id] = o; return@forEach }
            exts += Ext(id, dir, made.first, made.second).also { fill(it, o) }
        }
        read(p.getString("userScripts")).forEach { o ->
            val f = File(o.optString("file"))
            if (f.parentFile != files || !f.isFile) return@forEach
            scripts += UserScript(o.optString("id"), f).also { s ->
                s.code = runCatching { f.readText() }.getOrDefault("")
                s.meta = ScriptMeta.read(s.code) ?: ScriptMeta(emptyMap())
                s.source = o.optString("source")
                s.edited = o.optBoolean("edited")
                s.allowed = o.optJSONArray("allowed").strings().toSet()
                common(s, o)
            }
        }
        checked = p.getLong("extChecked") ?: 0
    }

    /** What the list said about extensions that aren't here, so installing one again brings it back as it was. */
    private val held = HashMap<String, JSONObject>()

    private fun read(text: String?): List<JSONObject> = runCatching { JSONArray(text ?: "[]").let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } } }.getOrDefault(emptyList())

    private fun common(a: Addon, o: JSONObject) {
        a.on = o.optBoolean("on", true)
        a.secure = o.optBoolean("secure")
        a.off = o.optJSONArray("off").strings()
        a.pinned = o.optBoolean("pinned", true)
        a.added = o.optLong("added")
    }

    private fun fill(e: Ext, o: JSONObject) {
        common(e, o)
        e.granted = o.optJSONArray("granted").strings().toSet()
        e.store = o.optString("store").ifEmpty { null }
        e.wakes = o.optJSONArray("wakes").strings().toSet()
        e.icon = e.manifest.icon?.let { e.file(it) }?.let { f -> runCatching { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = if (f.length() > 200_000) 2 else 1 })?.asImageBitmap() }.getOrNull() }
    }

    private fun base(a: Addon) = JSONObject().put("id", a.id).put("name", a.name).put("on", a.on).put("secure", a.secure).put("off", JSONArray(a.off)).put("pinned", a.pinned).put("added", a.added)

    fun save() {
        val e = JSONArray()
        for (x in exts) e.put(base(x).put("folder", x.dir.name).put("granted", JSONArray(x.granted.toList())).put("store", x.store ?: "").put("wakes", JSONArray(x.wakes.toList())))
        for ((id, _) in missing) held[id]?.let { e.put(it) }
        val s = JSONArray()
        // The whole paths, because the backup takes along every file a setting names.
        for (x in scripts) s.put(base(x).put("file", x.file.path).put("parts", x.partsFile.path).put("values", x.valuesFile.path).put("source", x.source).put("edited", x.edited).put("allowed", JSONArray(x.allowed.toList())))
        prefs.edit { putString("extensions", e.toString()); putString("userScripts", s.toString()); putLong("extChecked", checked) }
    }

    /** After a change pages should follow: saves, and gives [a] a new stamp. */
    fun changed(a: Addon? = null) {
        a?.let { it.stamp++ }
        stamp++
        save()
    }

    val empty get() = exts.isEmpty() && scripts.isEmpty()
    fun ext(id: String) = exts.firstOrNull { it.id == id }
    fun script(id: String) = scripts.firstOrNull { it.id == id }

    /** An extension's saved data, or a script's values. */
    fun store(a: Addon): JsonFile = synchronized(stores) { stores.getOrPut(a.id) { JsonFile(if (a is UserScript) a.valuesFile else File(home, "${a.id}/data.json")) } }

    // ---- Adding and removing ----

    /** An extension file that was checked and unpacked, waiting for a yes. */
    class Ready(val id: String, val dir: File, val manifest: ExtManifest, val words: Messages, val store: String?, val icon: ImageBitmap?)

    /** Checks [file] and unpacks it aside. Blocking; throws [ExtProblem] with words for the person. */
    fun open(file: File, want: String?, store: String?): Ready {
        val head = Crx.check(file, want)
        val aside = File(home, "new_" + System.nanoTime().toString(36))
        aside.mkdirs()
        try {
            Crx.unpack(file, head.zipAt, aside)
            // A zip made from a folder often has that folder as its only entry.
            val root = if (File(aside, "manifest.json").isFile) aside else aside.listFiles()?.singleOrNull { it.isDirectory && File(it, "manifest.json").isFile } ?: throw ExtProblem("There's no extension in this file")
            val (m, w) = ExtManifest.load(root)
            val key = m.raw.optString("key").ifEmpty { null }?.let { runCatching { android.util.Base64.decode(it, android.util.Base64.DEFAULT) }.getOrNull() }
            // Without a signature a file can't have the ID of one from the store.
            val id = head.id ?: Crx.idOf((key ?: "file:${m.raw.optString("name")}".toByteArray())).let { x -> if (ext(x)?.store != null) throw ExtProblem("You already have this one from the store") else x }
            val icon = m.icon?.let { runCatching { BitmapFactory.decodeFile(File(root, it).path)?.asImageBitmap() }.getOrNull() }
            return Ready(id, root, m, w, store, icon)
        } catch (e: Throwable) {
            aside.deleteRecursively()
            throw e
        }
    }

    fun drop(r: Ready) { top(r.dir).deleteRecursively() }

    private fun top(dir: File): File = if (dir.parentFile == home) dir else dir.parentFile!!

    /** Puts a [Ready] one on the shelf, over an older version of itself. Returns it and the version it replaces. */
    fun add(r: Ready): Pair<Ext, String?> {
        val old = ext(r.id)
        val folder = r.manifest.version.replace(Regex("[^A-Za-z0-9.]"), "_") + "_" + System.currentTimeMillis().toString(36)
        val dir = File(home, "${r.id}/$folder")
        dir.parentFile?.mkdirs()
        if (!r.dir.renameTo(dir)) throw ExtProblem("There's no room to keep it")
        top(r.dir).takeIf { it.name.startsWith("new_") }?.deleteRecursively()
        val e = Ext(r.id, dir, r.manifest, r.words)
        fill(e, old?.let { base(it).put("granted", JSONArray(it.granted.toList())) } ?: held.remove(r.id) ?: JSONObject().put("added", System.currentTimeMillis()))
        e.store = r.store
        e.stamp = (old?.stamp ?: 0) + 1
        missing.removeAll { it.first == r.id }
        val at = exts.indexOf(old)
        if (at >= 0) exts[at] = e else exts.add(e)
        old?.dir?.takeIf { it != dir }?.deleteRecursively()
        changed(e)
        return e to old?.version
    }

    fun remove(a: Addon) {
        a.on = false
        synchronized(stores) { stores.remove(a.id) }
        if (a is Ext) { exts.remove(a); File(home, a.id).deleteRecursively() }
        if (a is UserScript) { scripts.remove(a); a.file.delete(); a.partsFile.delete(); a.valuesFile.delete() }
        changed()
    }

    /** Forgets a restored one that they don't want to download again. */
    fun forget(id: String) { missing.removeAll { it.first == id }; held.remove(id); save() }

    /** Keeps a script, new or changed. [parts] are the files its header names, already fetched. */
    fun put(code: String, source: String, parts: JSONObject, was: UserScript? = null, edited: Boolean = false): UserScript {
        val meta = ScriptMeta.read(code) ?: throw ExtProblem("This isn't a userscript")
        // One written here is always new, even when it's still called "My script".
        val old = was ?: if (source.isEmpty()) null else scripts.firstOrNull { it.meta.id == meta.id }
        val id = if (script(meta.id) == null) meta.id else meta.id + System.currentTimeMillis().toString(36)
        val s = old ?: UserScript(id, File(files, "script_$id.user.js")).also { it.added = System.currentTimeMillis() }
        s.file.writeText(code)
        s.partsFile.writeText(parts.toString())
        s.code = code
        s.meta = meta
        if (source.isNotEmpty()) s.source = source
        s.edited = edited
        if (old == null) scripts.add(s)
        changed(s)
        return s
    }

    fun parts(s: UserScript): JSONObject = runCatching { JSONObject(s.partsFile.readText()) }.getOrDefault(JSONObject())
}
