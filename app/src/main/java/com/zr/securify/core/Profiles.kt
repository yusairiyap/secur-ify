package com.zr.securify.core

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Someone who uses secur-ify, or something they use it for. [face] is one of [ProfileList.FACES]. */
@Immutable
data class BrowserProfile(val id: String, val name: String, val color: Int, val face: String)

/** The list of profiles as plain data, apart from the phone, so unit tests cover it. */
object ProfileList {
    /** The one everybody starts with. It keeps what secur-ify saved before there were profiles, so it can't be deleted. */
    const val FIRST = "main"
    const val MOST = 12
    const val LONGEST = 24

    val FACES = listOf(
        "person", "face", "work", "school", "home", "family", "star", "heart",
        "game", "music", "travel", "shop", "coffee", "pet", "sport", "code",
    )
    val COLORS = listOf(0xFF3D7BFF, 0xFF12916F, 0xFF8E5BF0, 0xFFD6457B, 0xFFE0662B, 0xFF0E8FA3, 0xFFB07A10, 0xFF5B6472).map { it.toInt() }

    val first get() = BrowserProfile(FIRST, "Personal", COLORS[0], FACES[0])

    /** Names files and folders, so nothing but plain letters and digits may come out of a backup. */
    private val ID = Regex("[a-z0-9]{1,24}")

    fun write(list: List<BrowserProfile>): String = JSONArray(list.map { toJson(it) }).toString()

    fun toJson(p: BrowserProfile): JSONObject = JSONObject().put("id", p.id).put("name", p.name).put("color", p.color).put("face", p.face)

    fun fromJson(o: JSONObject): BrowserProfile? {
        val id = o.optString("id")
        if (!id.matches(ID)) return null
        return BrowserProfile(
            id, named(o.optString("name")), o.optInt("color", COLORS[0]) or 0xFF000000.toInt(),
            o.optString("face").takeIf { it in FACES } ?: FACES[0],
        )
    }

    /** What's saved, never empty and always with the first one. */
    fun read(text: String?): List<BrowserProfile> {
        val a = runCatching { JSONArray(text ?: "[]") }.getOrDefault(JSONArray())
        val got = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::fromJson) }.distinctBy { it.id }
        return if (got.any { it.id == FIRST }) got else listOf(first) + got
    }

    fun named(text: String): String = text.trim().replace(Regex("\\s+"), " ").take(LONGEST).trim().ifEmpty { "Profile" }

    /** A picture and colour nobody has yet, for a new one. */
    fun suggest(list: List<BrowserProfile>, id: String): BrowserProfile = BrowserProfile(
        id, "",
        COLORS.firstOrNull { c -> list.none { it.color == c } } ?: COLORS[list.size % COLORS.size],
        FACES.firstOrNull { f -> list.none { it.face == f } } ?: FACES[0],
    )

    /** After a restore: what the backup has, in its order, then the ones only this phone has. */
    fun merge(here: List<BrowserProfile>, backup: List<BrowserProfile>): List<BrowserProfile> =
        backup + here.filter { h -> backup.none { it.id == h.id } }
}

/**
 * Profiles: each has its own settings, bookmarks, history, home page, open tabs, extensions and
 * sign-ins. Everything of the first one is where it was before there were profiles; another one's
 * is in files with its ID in their name. The open one is set when the app starts, so switching
 * starts the app again.
 *
 * Shared by all: downloads, the Google account backups go to, the diagnostics log, and what they
 * chose to share (see [Sharing]).
 */
object Profiles {
    val list = mutableStateListOf<BrowserProfile>()
    var openId by mutableStateOf(ProfileList.FIRST)
        private set

    /** What all profiles have together. Changed by [Sharing] alone. */
    var shared by mutableStateOf(emptySet<Shared>())
        private set
    @Volatile private var sharedKeys = emptySet<String>()

    private fun nowShared(set: Set<Shared>) { sharedKeys = set.flatMap { it.keys }.toSet(); shared = set }

    val open: BrowserProfile get() = list.firstOrNull { it.id == openId } ?: ProfileList.first
    val others: List<BrowserProfile> get() = list.filter { it.id != openId }

    private fun sp(context: Context) = context.getSharedPreferences("profiles", Context.MODE_PRIVATE)

    /** Comes first when the app starts: it says which files everything else reads. */
    fun load(context: Context) {
        val got = ProfileList.read(sp(context).getString("list", null))
        list.clear()
        list.addAll(got)
        openId = sp(context).getString("open", null)?.takeIf { id -> got.any { it.id == id } } ?: ProfileList.FIRST
        nowShared(Shared.read(sp(context).getString("shared", null)))
    }

    // ---- Where a profile keeps things ----

    /** The name [id] uses for something the first profile calls [base]. */
    fun part(base: String, id: String = openId): String = if (id == ProfileList.FIRST) base else "${base}_$id"

    fun prefsFile(id: String = openId): String = if (id == ProfileList.FIRST) SavedPrefs.FILE else "profile_$id"

    fun prefs(context: Context, id: String = openId) =
        SavedPrefs(context.getSharedPreferences(prefsFile(id), Context.MODE_PRIVATE), sharedPrefs(context)) { it in sharedKeys }

    /** What's shared. A profile's own names all start with "profile_", so this can't be one. */
    fun sharedPrefs(context: Context) = context.getSharedPreferences("shared_items", Context.MODE_PRIVATE)
    fun sharedDir(context: Context): File = File(context.filesDir, "shared_items").apply { mkdirs() }

    /** Where the files of [what] are now: with everyone's, or with the open profile's. */
    fun dirOf(context: Context, what: Shared): File = if (what in shared) sharedDir(context) else dir(context)

    /** Its pictures, scripts, extensions and saved pages. */
    fun dir(context: Context, id: String = openId): File =
        if (id == ProfileList.FIRST) context.filesDir else File(context.filesDir, "profile_$id").apply { mkdirs() }

    // ---- Changes ----

    private fun keep(context: Context) = sp(context).edit().putString("list", ProfileList.write(list)).commit()

    /** Adds [p], or changes its name and picture when it's there already. */
    fun put(context: Context, p: BrowserProfile) {
        val clean = p.copy(name = ProfileList.named(p.name))
        val i = list.indexOfFirst { it.id == p.id }
        if (i >= 0) list[i] = clean else if (list.size < ProfileList.MOST) list.add(clean)
        keep(context)
    }

    fun freshId(): String {
        var n = System.currentTimeMillis()
        while (list.any { it.id == n.toString(36) }) n++
        return n.toString(36)
    }

    /** The profile the next start opens. */
    fun openNext(context: Context, id: String) { if (list.any { it.id == id }) sp(context).edit().putString("open", id).commit() }

    internal fun setShared(context: Context, set: Set<Shared>) {
        sp(context).edit().putString("shared", Shared.write(set).toString()).commit()
        nowShared(set)
    }

    /** The list as other devices have it. Ones that are gone there go here too, but never the open one. */
    internal fun adopt(context: Context, want: List<BrowserProfile>) {
        val ids = want.map { it.id }.toSet()
        for (p in list.toList()) if (p.id !in ids) remove(context, p.id)
        val left = list.filter { it.id !in ids }
        list.clear()
        list.addAll(want + left)
        keep(context)
    }

    /**
     * Makes what's in the first profile a profile of its own and leaves the first one empty, for a
     * device that joins others whose first profile is someone else's.
     */
    fun splitFirst(context: Context): BrowserProfile {
        val old = list.first { it.id == ProfileList.FIRST }
        val p = old.copy(id = freshId())
        val from = context.getSharedPreferences(prefsFile(ProfileList.FIRST), Context.MODE_PRIVATE)
        val here = dir(context, p.id)
        val all = from.all.filterKeys { it.startsWith(SavedPrefs.PREFIX) && it.removePrefix(SavedPrefs.PREFIX) !in BackupData.SKIP - setOf("openTabs", "openLayout") }
        val files = BackupData.filesIn(context, ProfileList.FIRST, all.values)
        val folders = listOf("saved", "ext").map { File(context.filesDir, it) }.filter { it.isDirectory }
        for (f in files) f.copyTo(File(here, f.name), overwrite = true)
        for (f in folders) f.copyRecursively(File(here, f.name), overwrite = true)
        copy(all, context.getSharedPreferences(prefsFile(p.id), Context.MODE_PRIVATE)) { BackupData.moved(it, context.filesDir.path, here.path) }
        copy(context.getSharedPreferences("adfilter", Context.MODE_PRIVATE).all, context.getSharedPreferences(part("adfilter", p.id), Context.MODE_PRIVATE)) { it }
        list.add(p)
        keep(context)
        from.edit().apply { for (k in all.keys) remove(k) }.commit()
        (files + folders).forEach { it.deleteRecursively() }
        return p
    }

    private fun copy(all: Map<String, *>, to: android.content.SharedPreferences, moved: (String) -> String) {
        val e = to.edit()
        for ((k, v) in all) when (v) {
            is String -> e.putString(k, moved(v))
            is Boolean -> e.putBoolean(k, v)
            is Long -> e.putLong(k, v)
            is Int -> e.putInt(k, v)
            is Float -> e.putFloat(k, v)
            is Set<*> -> e.putStringSet(k, v.map { it.toString() }.toSet())
        }
        e.commit()
    }

    /** What a restore brought. */
    fun replace(context: Context, all: List<BrowserProfile>, open: String): Boolean =
        sp(context).edit().putString("list", ProfileList.write(all)).putString("open", open).commit()

    /** Removes a profile and everything it kept. Not the first one, and not the one that's open. */
    fun remove(context: Context, id: String): Boolean {
        if (id == ProfileList.FIRST || id == openId || list.none { it.id == id }) return false
        list.removeAll { it.id == id }
        keep(context)
        context.deleteSharedPreferences(prefsFile(id))
        context.deleteSharedPreferences(part("adfilter", id))
        File(context.filesDir, "profile_$id").deleteRecursively()
        File(context.cacheDir, part("pageshots", id)).deleteRecursively()
        return true
    }
}
