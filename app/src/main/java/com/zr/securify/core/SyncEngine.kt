package com.zr.securify.core

import android.content.Context
import android.content.SharedPreferences
import com.zr.securify.data.BookmarkFolder
import com.zr.securify.data.SiteLink
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Where synced files are kept: secur-ify's own folder in Google Drive, or a pretend one in tests. */
interface SyncStore {
    /** [mark] changes whenever what's in it does. [made] is when it was first put there. */
    class Entry(val id: String, val name: String, val mark: String, val size: Long, val made: Long)

    fun list(): List<Entry>
    fun get(id: String): ByteArray
    /** Replaces the file [id], or makes a new one. */
    fun put(name: String, bytes: ByteArray, id: String?): Entry
    fun delete(id: String)
}

/** A device that takes part: its name, the profile it has open, and when it last said so. */
class SyncDevice(val id: String, val name: String, val profile: String, val seen: Long, val here: Boolean)

/**
 * One round of keeping this device and the others the same. It looks at what changed here since the
 * last round, gets what changed elsewhere, joins the two (see [SyncDoc]) and puts the result in both places.
 * Every profile has two files, so a page visited doesn't send all the bookmarks along: one for settings,
 * bookmarks, shortcuts and notes, and one for history. An index says which profiles there are.
 *
 * Nothing in the app has to tell it about a change, so nothing can forget to.
 */
class SyncEngine(
    private val context: Context,
    private val store: SyncStore,
    /** Runs what changes the open profile where the screens can't be changing it too. */
    private val main: suspend (() -> Boolean) -> Boolean = { it() },
    /** Told in the same breath which settings of the open profile are new, by the names they're kept under. */
    private val applied: (Set<String>) -> Unit = {},
    /** Big pictures wait while the internet is paid by the megabyte. */
    private val thrifty: Boolean = false,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** Something came in or went out. */
    var moved = false
        private set

    private class Kept(val doc: SyncDoc, val mark: String, val dirty: Boolean)

    private val folder = home(context).apply { mkdirs() }
    private var there: Map<String, List<SyncStore.Entry>> = emptyMap()

    /**
     * [seen] is what the last round gave back, when nothing changed here since: if nothing changed
     * there either, asking for the list is all it does.
     */
    suspend fun round(seen: String? = null): String {
        there = store.list().sortedWith(compareBy({ it.made }, { it.id })).groupBy { it.name }
        fun look() = there.values.flatten().joinToString("\n") { it.id + it.mark }
        if (seen != null && seen == look()) return seen
        val index = index()
        val docs = HashMap<String, SyncDoc>()
        for (owner in Profiles.list.map { it.id } + SHARED) for (part in listOf(MAIN, HISTORY)) document(owner, part)?.let { docs["$owner-$part"] = it }
        if (index != null && docs.size == (Profiles.list.size + 1) * 2) sweep(index, docs)
        return look()
    }

    /** Only writes down what changed here and when, for a change made without internet. */
    fun note() {
        val now = clock()
        keep(INDEX, kept(INDEX) ?: return) { indexHere(it, now) }
        for (owner in Profiles.list.map { it.id } + SHARED) for (part in listOf(MAIN, HISTORY)) keep(name(owner, part), kept(name(owner, part)) ?: continue) { here(it, owner, part, raw(owner), now) }
    }

    private fun keep(name: String, k: Kept, look: (SyncDoc) -> SyncDoc) {
        val next = look(k.doc)
        if (next != k.doc) keep(name, Kept(next, k.mark, true))
    }

    // ---- What was known after the last round ----

    private fun kept(name: String): Kept? = runCatching {
        val o = JSONObject(File(folder, "$name.json").readText())
        Kept(SyncDoc.read(o.getString("doc")), o.optString("mark"), o.optBoolean("dirty"))
    }.getOrNull()

    private fun keep(name: String, k: Kept) {
        val part = File(folder, "$name.part")
        part.writeText(JSONObject().put("doc", k.doc.write()).put("mark", k.mark).put("dirty", k.dirty).toString())
        part.renameTo(File(folder, "$name.json"))
    }

    // ---- One file ----

    private class Remote(val doc: SyncDoc?, val entry: SyncStore.Entry?, val extra: List<SyncStore.Entry>)

    /** What's in the store when it isn't what was left there. Two devices that started at once can have made two files. */
    private fun fetch(name: String, k: Kept?): Remote {
        val all = there[name].orEmpty()
        val first = all.firstOrNull() ?: return Remote(null, null, emptyList())
        if (all.size == 1 && k != null && k.mark == first.mark) return Remote(null, first, emptyList())
        val doc = all.map { SyncDoc.read(unzip(store.get(it.id))) }.reduce(SyncDoc::join)
        return Remote(doc, first, all.drop(1))
    }

    private fun send(name: String, doc: SyncDoc, r: Remote) {
        val e = store.put(name, zip(doc.write()), r.entry?.id)
        r.extra.forEach { store.delete(it.id) }
        there = there + (name to listOf(e))
        keep(name, Kept(doc, e.mark, false))
        moved = true
    }

    /** Joins this device's side of [name] with the store's, lets [apply] put it here, and sends it when the store has less. */
    private suspend fun settle(name: String, look: (SyncDoc) -> SyncDoc, clean: (SyncDoc) -> SyncDoc, apply: suspend (SyncDoc) -> Boolean): SyncDoc? {
        val k = kept(name)
        val r = fetch(name, k)
        repeat(4) {
            val known = k?.doc ?: SyncDoc()
            val mine = look(known)
            val all = clean(when {
                r.doc == null -> mine
                name.endsWith(HISTORY) -> SyncDoc.join(mine, r.doc)
                else -> SyncDiff.meet(known, mine, r.doc, clock())
            })
            // Something changed here meanwhile: look again.
            if (!apply(all)) return@repeat
            val same = r.entry != null && r.extra.isEmpty() && (if (r.doc != null) all == r.doc else !k!!.dirty && all == k.doc)
            keep(name, Kept(all, r.entry?.mark ?: "", !same))
            // An empty one isn't worth a file.
            if (!same && (r.entry != null || all.items.isNotEmpty() || all.cleared > 0)) {
                if (name.endsWith(MAIN)) picturesOut(name.removePrefix("sync-").removeSuffix("-$MAIN"), all)
                send(name, all, r)
            }
            return all
        }
        // Busy: the next round gets it.
        return null
    }

    // ---- A profile's settings, bookmarks and history ----

    private fun prefs(owner: String): SharedPreferences =
        if (owner == SHARED) Profiles.sharedPrefs(context) else context.getSharedPreferences(Profiles.prefsFile(owner), Context.MODE_PRIVATE)
    private fun ads(owner: String) = context.getSharedPreferences(Profiles.part("adfilter", owner), Context.MODE_PRIVATE)
    private fun dir(owner: String) = if (owner == SHARED) Profiles.sharedDir(context) else Profiles.dir(context, owner)

    private class Raw(val prefs: Map<String, Any?>, val ads: Map<String, Any?>)

    private fun raw(owner: String) = Raw(
        prefs(owner).all.filterKeys { it.startsWith(SavedPrefs.PREFIX) }.mapKeys { it.key.removePrefix(SavedPrefs.PREFIX) }.filterKeys(::synced),
        if (owner == SHARED) emptyMap() else HashMap(ads(owner).all),
    )

    /** Whether [owner] keeps [what] itself: the shared ones are nobody's own. */
    private fun has(owner: String, what: Shared) = (what in Profiles.shared) == (owner == SHARED)

    private fun out(v: String, owner: String) = BackupData.moved(v, dir(owner).path, HERE)
    /** In a list a path has a \ before each /, and so must the part that's put back. */
    private fun back(v: String, owner: String) = dir(owner).path.let { v.replace("$HERE\\/", it.replace("/", "\\/") + "\\/").replace(HERE, it) }

    /** What [owner] doesn't keep itself, so it isn't in its file either. */
    private fun foreign(owner: String) = buildList {
        if (!has(owner, Shared.BOOKMARKS)) { add("b:"); add("f:") }
        if (!has(owner, Shared.SHORTCUTS)) add("c:")
        if (owner == SHARED) { add("s:"); add("a:"); add("n:") }
    }

    private fun here(known: SyncDoc, owner: String, part: String, raw: Raw, now: Long): SyncDoc {
        // Nothing at all is a profile that's only just being filled, not one where everything was removed.
        if (raw.prefs.isEmpty()) return known
        if (part == HISTORY) {
            if (!has(owner, Shared.HISTORY)) return SyncDoc()
            val text = raw.prefs["history"] as? String ?: return known
            return SyncDiff.visits(known, SiteLink.listFromJson(text).filter { it.url.isNotEmpty() }.map { SyncDiff.Visit(it.url, it.title, it.time) }, now, MOST)
        }
        var d = known.without(foreign(owner))
        if (owner != SHARED) {
            val (fixed, free) = raw.prefs.filterKeys { it !in LISTS }.entries.partition { bound(it.value) }
            d = SyncDiff.plain(d, "s:", free.mapNotNull { (k, v) -> pack(v)?.let { k to out(it, owner) } }.toMap(), now, fixed.map { it.key }.toSet())
            // One that can't be read says nothing about which notes there are.
            (raw.prefs["notes"] as? String)?.let { t -> runCatching { JSONArray(t) }.getOrNull() }?.let { d = SyncDiff.plain(d, "n:", notes(it, owner), now) }
            if (raw.ads.isNotEmpty()) d = SyncDiff.plain(d, "a:", raw.ads.entries.mapNotNull { (k, v) -> pack(v)?.let { k to it } }.toMap(), now)
        }
        if (has(owner, Shared.BOOKMARKS)) {
            (raw.prefs["bookmarks"] as? String)?.let { d = SyncDiff.ordered(d, "b:", links(it, owner), now) }
            (raw.prefs["bookmarkFolders"] as? String)?.let { t -> d = SyncDiff.ordered(d, "f:", BookmarkFolder.listFromJson(t).map { f -> f.id to f.toJson().apply { remove("id") } }, now) }
        }
        if (has(owner, Shared.SHORTCUTS)) (raw.prefs["shortcuts"] as? String)?.let { d = SyncDiff.ordered(d, "c:", links(it, owner), now) }
        return d
    }

    private fun links(text: String, owner: String) = SiteLink.listFromJson(text).filter { it.url.isNotEmpty() }.map { l ->
        l.url to l.copy(icon = l.icon?.let { out(it, owner) }).toJson().apply { remove("u") }
    }

    /** Each note is an item of its own, so two written on two devices are both kept. */
    private fun notes(a: JSONArray, owner: String): Map<String, String> = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
        .mapNotNull { o -> o.optString("id").takeIf { it.isNotEmpty() }?.let { id -> id to out(o.apply { remove("id") }.toString(), owner) } }.toMap()

    private fun links(d: SyncDoc, kind: String, owner: String) = SiteLink.listToJson(SyncDiff.order(d, kind).map { (url, o) ->
        SiteLink.fromJson(o.put("u", url)).let { l -> l.copy(icon = l.icon?.let { back(it, owner) }) }
    })

    /** What has to change here for [d] to be true, as settings by name. Null takes one away. */
    private fun plan(d: SyncDoc, owner: String, part: String, raw: Raw): Pair<Map<String, Any?>, Map<String, Any?>> {
        val set = LinkedHashMap<String, Any?>()
        val ads = LinkedHashMap<String, Any?>()
        // Looked at the way it's looked at for changes: when that finds none, it's the same already.
        val now = if (raw.prefs.isEmpty()) SyncDoc() else here(d, owner, part, raw, clock())
        fun list(key: String, kind: String, text: () -> String) {
            if (key !in raw.prefs) { if (d.live(kind).isNotEmpty()) set[key] = text() }
            else if (now.live(kind) != d.live(kind)) set[key] = text()
        }
        if (part == HISTORY) {
            if (has(owner, Shared.HISTORY)) list("history", "") { SiteLink.listToJson(SyncDiff.visits(d).map { SiteLink(it.title, it.url, it.time) }) }
            return set to ads
        }
        if (owner != SHARED) for ((k, i) in d.items) {
            val key = k.substring(2)
            when {
                k.startsWith("s:") && synced(key) && key !in LISTS && !bound(raw.prefs[key]) -> {
                    if (i.value != raw.prefs[key]?.let { pack(it) }?.let { out(it, owner) }) set[key] = i.value?.let { unpack(back(it, owner)) }
                }
                k.startsWith("a:") -> i.value?.let(::unpack).let { if (it != raw.ads[key]) ads[key] = it }
            }
        }
        if (has(owner, Shared.BOOKMARKS)) {
            list("bookmarkFolders", "f:") { JSONArray(SyncDiff.order(d, "f:").map { (id, o) -> o.put("id", id) }).toString() }
            list("bookmarks", "b:") { links(d, "b:", owner) }
        }
        if (owner != SHARED) list("notes", "n:") {
            JSONArray(d.live("n:").map { (id, v) -> JSONObject(back(v, owner)).put("id", id) }.sortedWith(compareBy({ it.optLong("m") }, { it.optString("id") }))).toString()
        }
        if (has(owner, Shared.SHORTCUTS)) list("shortcuts", "c:") { links(d, "c:", owner) }
        return set to ads
    }

    private suspend fun document(owner: String, part: String): SyncDoc? {
        var seen = Raw(emptyMap(), emptyMap())
        val before = if (part == MAIN) kept(name(owner, part))?.doc?.let(::picturesOf).orEmpty() else emptySet()
        return settle(
            name(owner, part),
            look = { known -> seen = raw(owner); here(known, owner, part, seen, clock()) },
            clean = {
                when {
                    part == MAIN -> SyncDoc.tidy(it.without(foreign(owner)), clock() - 90 * DAY)
                    has(owner, Shared.HISTORY) -> SyncDiff.trim(SyncDoc.tidy(it, clock() - 30 * DAY), MOST)
                    else -> SyncDoc()
                }
            },
        ) { all ->
            if (part == MAIN) picturesIn(owner, all)
            val (set, ads) = plan(all, owner, part, seen)
            if (set.isEmpty() && ads.isEmpty()) return@settle true
            val ok = main {
                val now = raw(owner)
                if (now.prefs != seen.prefs || now.ads != seen.ads) return@main false
                write(prefs(owner), set, SavedPrefs.PREFIX); write(ads(owner), ads, "")
                if (owner == SHARED || owner == Profiles.openId) applied(set.keys + if (ads.isEmpty()) emptySet() else setOf(ADS))
                true
            }
            if (ok) {
                // On the disk before it counts as known: what's known and not there was removed.
                prefs(owner).edit().commit(); if (ads.isNotEmpty()) ads(owner).edit().commit()
                for (n in before - picturesOf(all)) File(dir(owner), n).delete()
                moved = true
            }
            ok
        }
    }

    private fun write(sp: SharedPreferences, set: Map<String, Any?>, prefix: String) {
        if (set.isEmpty()) return
        val e = sp.edit()
        for ((k, v) in set) when (v) {
            null -> e.remove(prefix + k)
            is String -> e.putString(prefix + k, v)
            is Boolean -> e.putBoolean(prefix + k, v)
            is Long -> e.putLong(prefix + k, v)
            is Int -> e.putInt(prefix + k, v)
            is Float -> e.putFloat(prefix + k, v)
            is Set<*> -> e.putStringSet(prefix + k, v.map { it.toString() }.toSet())
        }
        e.apply()
    }

    // ---- Which profiles there are, what they share, and who takes part ----

    private fun indexHere(known: SyncDoc, now: Long): SyncDoc {
        var d = SyncDiff.ordered(known, "p:", Profiles.list.map { p -> p.id to JSONObject().put("n", p.name).put("c", p.color).put("f", p.face) }, now)
        d = SyncDiff.plain(d, "x:", TOGETHER.associate { it.id to if (it in Profiles.shared) "1" else "0" }, now)
        val me = JSONObject().put("n", deviceName(context)).put("p", Profiles.openId).toString()
        // Off is only worth telling once someone had it on: a device that never chose doesn't turn it off for the others.
        d = SyncDiff.plain(d, "y:", ASIDE.filter { it in Profiles.shared || known.items["y:" + it.id] != null }
            .associate { it.id to (if (it in stuck) known.items["y:" + it.id]?.value else null).let { v -> v ?: if (it in Profiles.shared) "1" else "0" } }, now)
        val old = d.items["d:" + deviceId(context)]
        return if (old?.value == me && now - old.time < SEEN) d else SyncDoc(d.items + ("d:" + deviceId(context) to SyncItem(me, now)), d.cleared)
    }

    private suspend fun index(): SyncDoc? = settle(
        INDEX, look = { indexHere(it, clock()) },
        clean = { d ->
            val t = clock()
            // A profile that's open here isn't pulled away: it stays, and so it does on the others.
            val open = "p:" + Profiles.openId
            val i = d.items[open]
            val stay = if (i != null && i.value == null) d.items + (open to SyncItem(kept(INDEX)?.doc?.items?.get(open)?.value ?: JSONObject().put("n", Profiles.open.name).put("c", Profiles.open.color).put("f", Profiles.open.face).put("#", 99).toString(), i.time + 1)) else d.items
            SyncDoc.tidy(SyncDoc(stay.filterNot { (k, v) -> k.startsWith("d:") && t - v.time > 60 * DAY }), t - 180 * DAY)
        },
    ) { all ->
        val want = SyncDiff.order(all, "p:").mapNotNull { (id, o) -> ProfileList.fromJson(JSONObject().put("id", id).put("name", o.optString("n")).put("color", o.optInt("c")).put("face", o.optString("f"))) }
        val flags = all.live("x:")
        main {
            if (want.isNotEmpty() && want != Profiles.list.toList()) { Profiles.adopt(context, want); moved = true }
            val ids = Profiles.list.map { it.id }
            val new = HashSet<String>()
            for (w in TOGETHER) when {
                flags[w.id] == "1" && w !in Profiles.shared -> if (Sharing.start(context, w, ids)) new += w.keys
                flags[w.id] == "0" && w in Profiles.shared -> if (Sharing.stop(context, w, ids)) new += w.keys
            }
            if (new.isNotEmpty()) { moved = true; applied(new) }
            true
        }
        val more = all.live("y:")
        for (w in ASIDE) {
            val on = more[w.id]?.let { it == "1" } ?: continue
            if (on == (w in Profiles.shared)) { stuck -= w; continue }
            val ids = listOf(Profiles.openId) + Profiles.others.map { it.id }
            // Saved pages are files, and copying them could keep the screen waiting.
            if (if (on) Sharing.start(context, w, ids) else Sharing.stop(context, w, ids)) { stuck -= w; moved = true; main { applied(setOf(w.id)); true } } else stuck += w
        }
        true
    }

    // ---- Pictures: home backgrounds, slides, shortcut photos, those in notes. Each has a name of its own and never changes. ----

    private fun picturesOf(d: SyncDoc): Set<String> = (d.live("s:").values + d.live("c:").values + d.live("n:").values)
        .flatMap { PICTURE.findAll(it.replace("\\/", "/")).map { m -> m.groupValues[1] } }.toSet()

    private fun picture(owner: String, name: String) = "sync-pic-$owner-$name"
    private fun fits(size: Long) = size in 1..(if (thrifty) 3L shl 20 else 15L shl 20)

    private fun picturesIn(owner: String, d: SyncDoc) {
        for (n in picturesOf(d)) {
            val f = File(dir(owner), n)
            if (f.exists()) continue
            val e = there[picture(owner, n)]?.firstOrNull()?.takeIf { fits(it.size) } ?: continue
            val part = File(folder, "picture.part")
            part.writeBytes(store.get(e.id))
            if (!part.renameTo(f)) { part.copyTo(f, overwrite = true); part.delete() }
            moved = true
        }
    }

    private fun picturesOut(owner: String, d: SyncDoc) {
        for (n in picturesOf(d)) {
            val f = File(dir(owner), n)
            if (picture(owner, n) in there || !f.isFile || !fits(f.length())) continue
            there = there + (picture(owner, n) to listOf(store.put(picture(owner, n), f.readBytes(), null)))
            moved = true
        }
    }

    /** Pictures that waited for Wi-Fi go now, and files nobody needs any more are let go of. */
    private fun sweep(index: SyncDoc, docs: Map<String, SyncDoc>) {
        val gone = index.items.filter { it.key.startsWith("p:") && it.value.value == null }.map { it.key.substring(2) }
        val owners = Profiles.list.map { it.id } + SHARED
        val used = HashSet<String>()
        for (o in owners) docs["$o-$MAIN"]?.let { d -> picturesOut(o, d); picturesOf(d).forEach { used += picture(o, it) } }
        for ((name, list) in there) {
            val mine = owners.any { name.startsWith("sync-pic-$it-") }
            val left = gone.any { name == name(it, MAIN) || name == name(it, HISTORY) || name.startsWith("sync-pic-$it-") }
            // A week, as another device may have sent its picture before saying what it's for.
            val old = mine && name !in used && list.all { clock() - it.made > 7 * DAY }
            if (left || old) list.forEach { store.delete(it.id) }
            // Two devices sent the same picture at once.
            else if (mine) list.drop(1).forEach { store.delete(it.id) }
        }
        for (id in gone) for (p in listOf(MAIN, HISTORY)) File(folder, "${name(id, p)}.json").delete()
    }

    companion object {
        private const val SHARED = "_shared"
        private const val MAIN = "main"
        private const val HISTORY = "history"
        private const val INDEX = "sync-index"
        private const val HERE = "{here}"
        private const val DAY = 24 * 60 * 60 * 1000L
        private const val MOST = 500
        const val ADS = "adfilter"
        private val PICTURE = Regex("\\{here\\}/([A-Za-z0-9][A-Za-z0-9._-]*)")
        private val LISTS = setOf("bookmarks", "bookmarkFolders", "history", "shortcuts", "notes")
        private val TOGETHER = listOf(Shared.BOOKMARKS, Shared.HISTORY, Shared.SHORTCUTS)
        /**
         * Only the switch for these is synced: the pages and sign-ins themselves stay on each device.
         * Under a name of their own, as a secur-ify from before that would take them for removed.
         */
        private val ASIDE = Shared.STAYS
        /** What couldn't be switched here, for want of room. The others needn't switch back for that. */
        private val stuck = java.util.Collections.synchronizedSet(HashSet<Shared>())
        /** How often a device says it's still there. */
        const val SEEN = 10 * 60 * 1000L

        /**
         * What stays on the device: what's open, what depends on its screen and apps, how it's locked, and extensions, whose files
         * aren't synced. A lock that could be switched off from elsewhere wouldn't be one.
         */
        private val OWN = setOf(
            "openTabs", "openLayout", "starting", GoogleBackup.KEY_ACCOUNT, GoogleBackup.KEY_LAST, GoogleBackup.KEY_AUTO, GoogleBackup.KEY_SYNC, GoogleBackup.KEY_SYNCED, GoogleBackup.KEY_OFTEN,
            "lockApp", "lockSecure", "lockAfter", "highRefresh", "refreshAdaptive", "sidePanelWidth", "dockWidth", "lastName", "filePanes", "filesPinned", "linksBehind", "favFiles", "folderBacks", "folderSizes", "captionNear", "gridCols", "devDock", "devShare", "openWith", "lastBookmarkFolder",
            "diagEnabled", "diagDetailed", "extensions", "userScripts", "extChecked",
        )

        fun synced(key: String) = key !in OWN

        /** A folder or photo this device alone was allowed to read. */
        private fun bound(v: Any?) = v is String && "content:" in v

        private fun name(owner: String, part: String) = "sync-$owner-$part"

        private fun pack(v: Any?): String? = when (v) {
            is String -> "s$v"
            is Boolean -> "b$v"
            is Long -> "l$v"
            is Int -> "i$v"
            is Float -> "f$v"
            is Set<*> -> "a" + JSONArray(v.map { it.toString() }.sorted())
            else -> null
        }

        private fun unpack(v: String): Any? = v.drop(1).let { t ->
            when (v.firstOrNull()) {
                's' -> t
                'b' -> t.toBoolean()
                'l' -> t.toLongOrNull()
                'i' -> t.toIntOrNull()
                'f' -> t.toFloatOrNull()
                'a' -> JSONArray(t).let { a -> (0 until a.length()).map { a.optString(it) }.toSet() }
                else -> null
            }
        }

        private fun zip(text: String): ByteArray = java.io.ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(text.toByteArray()) } }.toByteArray()
        private fun unzip(b: ByteArray): String = GZIPInputStream(b.inputStream()).use { it.readBytes().toString(Charsets.UTF_8) }

        fun deviceId(context: Context): String = File(context.noBackupFilesDir, "sync_device").let { f ->
            runCatching { f.readText() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: java.util.UUID.randomUUID().toString().take(8).also { f.writeText(it) }
        }

        /** The name they gave it in Android's settings, or the model. */
        fun deviceName(context: Context): String =
            runCatching { android.provider.Settings.Global.getString(context.contentResolver, "device_name") }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: android.os.Build.MODEL

        /** Not in Android's own backup, or a new phone would think it was the old one. */
        private fun home(context: Context) = File(context.noBackupFilesDir, "sync")

        /** Forgets what was synced, for another account or a fresh start. What's in the profiles stays. */
        fun forget(context: Context) { home(context).deleteRecursively() }

        /** True once this device has taken part. */
        fun joined(context: Context) = File(home(context), "$INDEX.json").isFile

        fun devices(context: Context): List<SyncDevice> = runCatching {
            val d = SyncDoc.read(JSONObject(File(home(context), "$INDEX.json").readText()).getString("doc"))
            val me = deviceId(context)
            d.live("d:").map { (id, v) -> JSONObject(v).let { SyncDevice(id, it.optString("n"), it.optString("p"), d.items.getValue("d:$id").time, id == me) } }
                .sortedWith(compareByDescending<SyncDevice> { it.here }.thenBy { it.name })
        }.getOrDefault(emptyList())

        /** The profiles others already sync, or null when nobody does yet. */
        fun peek(store: SyncStore): List<BrowserProfile>? {
            val all = store.list().filter { it.name == INDEX }.ifEmpty { return null }
            val d = all.map { SyncDoc.read(unzip(store.get(it.id))) }.reduce(SyncDoc::join)
            return SyncDiff.order(d, "p:").mapNotNull { (id, o) -> ProfileList.fromJson(JSONObject().put("id", id).put("name", o.optString("n")).put("color", o.optInt("c")).put("face", o.optString("f"))) }
        }
    }
}
