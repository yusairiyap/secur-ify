package com.zr.securify.core

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * What goes in a backup: of every profile, each saved setting, bookmark, note and history entry and the
 * pictures they use, but not open tabs. The first profile is where the whole backup was before there
 * were profiles, so an older secur-ify can still read that part, and a backup from one still works here.
 */
object BackupData {
    /** Kept per phone: open tabs, the pane layout and the backup's own account and times. */
    internal val SKIP = setOf(
        "openTabs", "openLayout", "starting",
        GoogleBackup.KEY_ACCOUNT, GoogleBackup.KEY_LAST, GoogleBackup.KEY_AUTO, GoogleBackup.KEY_SYNC, GoogleBackup.KEY_SYNCED,
    )

    private fun sp(context: Context, id: String) = context.getSharedPreferences(Profiles.prefsFile(id), Context.MODE_PRIVATE)
    private fun ads(context: Context, id: String) = context.getSharedPreferences(Profiles.part("adfilter", id), Context.MODE_PRIVATE)

    private fun keep(raw: String): Boolean = raw.startsWith(SavedPrefs.PREFIX) && raw.removePrefix(SavedPrefs.PREFIX) !in SKIP

    /** Files a setting points to (the home background, widget photos, shortcut pictures). */
    internal fun filesIn(context: Context, id: String, values: Collection<Any?>): List<File> {
        val dir = Profiles.dir(context, id)
        val re = Regex(Regex.escape(dir.absolutePath) + "/[^\"\\\\\\s,}\\]]+")
        val out = LinkedHashSet<File>()
        for (v in values) {
            val text = (v as? String)?.replace("\\/", "/") ?: continue
            for (m in re.findAll(text)) File(m.value).takeIf { it.isFile && it.length() > 0 }?.let { out += it }
        }
        return out.toList()
    }

    private const val MAX_FILE = 15L shl 20
    private const val MAX_TOTAL = 40L shl 20

    private fun pack(all: Map<String, *>): JSONObject {
        val out = JSONObject()
        for ((k, v) in all) {
            val e = when (v) {
                is String -> JSONObject().put("t", "s").put("v", v)
                is Boolean -> JSONObject().put("t", "b").put("v", v)
                is Long -> JSONObject().put("t", "l").put("v", v)
                is Int -> JSONObject().put("t", "i").put("v", v)
                is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                else -> null
            } ?: continue
            out.put(k, e)
        }
        return out
    }

    private fun unpack(from: JSONObject, e: SharedPreferences.Editor, ok: (String) -> Boolean, moved: (String) -> String) {
        for (k in from.keys()) {
            if (!ok(k)) continue
            val item = from.optJSONObject(k) ?: continue
            when (item.optString("t")) {
                "s" -> e.putString(k, moved(item.optString("v")))
                "b" -> e.putBoolean(k, item.optBoolean("v"))
                "l" -> e.putLong(k, item.optLong("v"))
                "i" -> e.putInt(k, item.optInt("v"))
                "f" -> e.putFloat(k, item.optDouble("v").toFloat())
                "set" -> item.optJSONArray("v")?.let { a -> e.putStringSet(k, (0 until a.length()).map { a.optString(it) }.toSet()) }
            }
        }
    }

    /** [v] with every path that starts with [there] starting with [here]. */
    internal fun moved(v: String, there: String, here: String): String =
        if (there == here) v else v.replace(there, here).replace(there.replace("/", "\\/"), here.replace("/", "\\/"))

    /** A finished backup, and how many pictures and videos were too big for it. */
    class Made(val json: String, val leftOut: Int)

    fun export(context: Context): Made {
        val people = Profiles.list.toList().ifEmpty { listOf(ProfileList.first) }
        // What they share goes in with the first profile's, where an older secur-ify looks for it.
        val common = Profiles.sharedPrefs(context).all.filterKeys { keep(it) }
        val saved = people.associate { p -> p.id to sp(context, p.id).all.filterKeys { keep(it) }.let { if (p.id == ProfileList.FIRST) it + common else it } }
        // The pictures the home screen uses go in too, so it looks the same after a restore. Small ones
        // first, so one long video in a profile doesn't take the room of everyone's pictures.
        val files = people.flatMap { p -> filesIn(context, p.id, saved.getValue(p.id).values).map { p.id to it } }
        val packed = HashMap<String, JSONObject>()
        var total = 0L
        var leftOut = 0
        for ((id, f) in files.sortedBy { it.second.length() }) {
            if (f.length() > MAX_FILE || total + f.length() > MAX_TOTAL) { leftOut++; continue }
            total += f.length()
            packed.getOrPut(id) { JSONObject() }.put(f.name, Base64.encodeToString(f.readBytes(), Base64.NO_WRAP))
        }
        val sharedDir = Profiles.sharedDir(context).path
        fun fill(o: JSONObject, id: String): JSONObject = o
            .put("prefs", pack(saved.getValue(id).mapValues { (_, v) -> if (v is String) moved(v, sharedDir, context.filesDir.path) else v }))
            .put("files", packed[id] ?: JSONObject())
            .put("ads", pack(ads(context, id).all))
        val o = JSONObject()
            .put("app", "secur-ify")
            .put("version", 3)
            .put("time", System.currentTimeMillis())
            .put("build", com.zr.securify.BuildConfig.BUILD_NUMBER)
            .put("device", (android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL).trim())
            .put("filesDir", context.filesDir.absolutePath)
            .put("open", Profiles.openId)
            .put("shared", Shared.write(Profiles.shared))
        fill(o, ProfileList.FIRST)
        o.put("profiles", JSONArray(people.map { p -> ProfileList.toJson(p).also { if (p.id != ProfileList.FIRST) fill(it, p.id) } }))
        return Made(o.toString(), leftOut)
    }

    /** One profile in a backup. */
    class Inside(val profile: BrowserProfile, val bookmarks: Int, val history: Int)

    class Info(
        val time: Long, val device: String, val bookmarks: Int, val history: Int,
        val shortcuts: Int, val widgets: Int, val background: Boolean, val notes: Int,
        /** Empty for a backup from before there were profiles. */
        val profiles: List<Inside>,
        /** The one that was open when it was made. */
        val open: String,
    ) {
        /** What's in it, in a few words, like "12 bookmarks, 300 history entries, 8 home shortcuts". */
        fun summary(): String = buildList {
            add("$bookmarks bookmarks")
            add("$history history entries")
            if (notes > 0) add(if (notes == 1) "1 note" else "$notes notes")
            if (shortcuts > 0) add("$shortcuts home shortcuts")
            if (widgets > 0) add("$widgets home widgets")
            if (background) add("your home background")
        }.joinToString(", ")
    }

    private fun text(prefs: JSONObject?, key: String): String? = prefs?.optJSONObject(SavedPrefs.PREFIX + key)?.optString("v")

    private fun count(prefs: JSONObject?, key: String): Int =
        text(prefs, key)?.let { s -> runCatching { JSONArray(s).length() }.getOrDefault(0) } ?: 0

    /** Each profile in [o] with the part of the backup that's its own. */
    private fun parts(o: JSONObject): List<Pair<BrowserProfile, JSONObject>> {
        val a = o.optJSONArray("profiles") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .mapNotNull { x -> ProfileList.fromJson(x)?.let { p -> p to if (p.id == ProfileList.FIRST) o else x } }
            .distinctBy { it.first.id }
            .filter { it.second.optJSONObject("prefs") != null }
    }

    fun describe(json: String): Info? = runCatching {
        val o = JSONObject(json)
        if (o.optString("app") != "secur-ify") return null
        o.getJSONObject("prefs")
        val inside = parts(o)
        val shared = Shared.read(o.optJSONArray("shared"))
        fun has(x: JSONObject, what: Shared, key: String) = count((if (what in shared) o else x).getJSONObject("prefs"), key)
        val all = if (inside.isEmpty()) listOf(o.getJSONObject("prefs")) else inside.map { it.second.getJSONObject("prefs") }
        Info(
            o.optLong("time"), o.optString("device"), all.sumOf { count(it, "bookmarks") }, all.sumOf { count(it, "history") },
            shortcuts = all.sumOf { count(it, "shortcuts") },
            widgets = all.sumOf { maxOf(count(it, "homeLayout"), count(it, "homeLayoutWide")) },
            background = all.any { !text(it, "homeBackground").isNullOrBlank() },
            notes = all.sumOf { count(it, "notes") },
            profiles = inside.map { (p, x) -> Inside(p, has(x, Shared.BOOKMARKS, "bookmarks"), has(x, Shared.HISTORY, "history")) },
            open = o.optString("open", ProfileList.FIRST),
        )
    }.getOrNull()

    /**
     * Puts back everything in [json]: every profile in it, over the one with the same ID here.
     * Profiles only this phone has are left alone. What the backup's profiles shared is shared after it. [open] is the one to start with. A backup from
     * before there were profiles goes into the open one. Returns false if it isn't a secur-ify backup.
     */
    fun import(context: Context, json: String, open: String? = null): Boolean {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return false
        if (o.optString("app") != "secur-ify" || o.optJSONObject("prefs") == null) return false
        val there = o.optString("filesDir").ifBlank { context.filesDir.absolutePath }
        val inside = parts(o)
        if (inside.isEmpty()) return restore(context, Profiles.openId, o, there, Profiles.dir(context).absolutePath).also { if (it) Sharing.handOver(context, Profiles.openId) }
        // Everyone gets a copy of what's shared here first, so the ones only this phone has lose nothing.
        // Saved pages aren't in a backup and stay the way they are.
        for (what in Profiles.shared - Shared.PAGES) if (!Sharing.stop(context, what, Profiles.list.map { it.id })) return false
        // Each profile's folder has the same name on every phone, so only the way to it changes.
        for ((p, part) in inside) if (!restore(context, p.id, part, there, context.filesDir.absolutePath)) return false
        val all = ProfileList.read(ProfileList.write(ProfileList.merge(Profiles.list, inside.map { it.first })))
        val first = listOf(open, o.optString("open"), Profiles.openId).firstOrNull { id -> all.any { it.id == id } } ?: ProfileList.FIRST
        for (what in Shared.read(o.optJSONArray("shared"))) Sharing.start(context, what, all.map { it.id })
        return Profiles.replace(context, all, first)
    }

    private fun restore(context: Context, id: String, from: JSONObject, there: String, here: String): Boolean {
        val prefs = from.optJSONObject("prefs") ?: return false
        // Pictures first, then every path in the settings is pointed at where they are on this phone.
        val dir = Profiles.dir(context, id)
        from.optJSONObject("files")?.let { files ->
            for (name in files.keys()) {
                if (name.contains('/') || name.startsWith(".")) continue
                runCatching { File(dir, name).writeBytes(Base64.decode(files.getString(name), Base64.NO_WRAP)) }
            }
        }
        val sp = sp(context, id)
        val e = sp.edit()
        for (k in sp.all.keys) if (keep(k)) e.remove(k)
        unpack(prefs, e, ::keep) { moved(it, there, here) }
        from.optJSONObject("ads")?.let { ads(context, id).edit().clear().also { a -> unpack(it, a, { true }, { v -> v }) }.commit() }
        return e.commit()
    }
}
