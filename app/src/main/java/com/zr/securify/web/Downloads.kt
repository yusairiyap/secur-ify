package com.zr.securify.web

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.content.FileProvider
import com.zr.securify.data.FileKind
import com.zr.securify.data.FileWork
import com.zr.securify.data.FolderPath
import com.zr.securify.net.LocalProxy
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transform
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Downloads go through the app's own proxy, so they follow the same route
 * (DNS over HTTPS, Tor or your proxy) as the page that started them. Files
 * stay inside the app until you open, share or drag them out.
 */
class Downloads(private val host: BrowserHost) {
    /** One byte range of a file fetched on its own connection. [end] is inclusive. */
    private class Seg(val start: Long, val end: Long) {
        @Volatile var pos = start
        val done get() = pos > end
    }

    private class Item(
        val id: String,
        @Volatile var file: File,
        var mime: String,
        var url: String,
        var total: Long,
        var received: Long,
        var status: String,
    ) {
        @Volatile var cancelled = false
        @Volatile var paused = false
        var phoneCopy = false
        /** The folder it's in, as in [FolderPath]. */
        var folder = ""
        var source = ""
        var userAgent: String? = null
        var cookie: String? = null
        var proxyKey = TabHolder.SHARED_KEY
        /** True once the server said it can send parts of the file, so it can pause and resume. */
        var resumable = false
        var segs: List<Seg>? = null
        var speed = 0L
        var resumed = false
        var referer: String? = null
        /** The folder it goes to once it's in, when one was picked for it. */
        var goal: String? = null
        /** The file itself, when it came in already while its size was looked up. */
        @Volatile var got: File? = null
        /** A video made of many parts (HLS or DASH): what to fetch and how to join it. */
        var video: VideoGrab.Choice? = null
        fun toMap(): Map<String, Any?> = mapOf(
            "id" to id, "name" to file.name, "mime" to mime, "url" to url,
            "total" to total, "received" to received, "status" to status,
            "time" to (file.lastModified().takeIf { it > 0 } ?: System.currentTimeMillis()),
            "phone" to phoneCopy,
            "path" to file.absolutePath,
            "folder" to folder,
            "source" to source,
            "speed" to speed,
            "resumable" to resumable,
            "parts" to (segs?.size ?: 1),
            "resumed" to resumed,
        )
    }

    private class Stop(val pause: Boolean) : java.io.IOException(if (pause) "paused" else "cancelled")

    private val items = ConcurrentHashMap<String, Item>()
    private val pool = Executors.newFixedThreadPool(3)
    private val parts = Executors.newCachedThreadPool()
    private val thumbs = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val dir = File(host.activity.filesDir, "downloads").apply { mkdirs() }
    private val notifier = DownloadNotifier(host.activity) { what, id ->
        when (what) {
            "pause" -> pause(id)
            "resume" -> resume(id)
            "retry" -> retry(id)
            "cancel" -> cancel(id)
        }
    }

    init {
        // Files from earlier runs.
        dir.walkTopDown().filter { it.isFile }.forEach { f ->
            if (!f.name.endsWith(".part")) add(f)
            else f.delete()
        }
    }

    /** Puts a finished file on the list, under its place in the folder. */
    private fun add(f: File, mime: String = mimeOf(f.name)): Item {
        val path = f.relativeTo(dir).path
        return Item(path, f, mime, "", f.length(), f.length(), "done").also { it.folder = FolderPath.parent(path); items[path] = it }
    }

    // ---- The folder on the phone. All of this is slow, so it never runs on the main thread ----

    private val phone get() = PhoneFolder.now(host.activity)
    /** Files that are only in the phone's folder: from before the app was put on again, or from somewhere else. */
    private val others = ConcurrentHashMap<String, PhoneFolder.Entry>()
    private val Item.path get() = FolderPath.join(folder, file.name)

    /** Everything there is: what's coming in, what the app has, and what else is in the phone's folder. */
    fun list(): List<Map<String, Any?>> {
        val there = phone.list()
        val own = items.values.mapTo(HashSet()) { it.path.lowercase() }
        val only = there.files.filter { FolderPath.join(it.folder, it.name).lowercase() !in own }.associateBy { "phone:" + FolderPath.join(it.folder, it.name) }
        others.keys.retainAll(only.keys)
        others.putAll(only)
        return items.values.sortedByDescending { it.file.lastModified() }.map { it.toMap() } + only.map { (id, e) ->
            mapOf(
                "id" to id, "name" to e.name, "mime" to typeOf(e), "url" to "", "total" to e.size, "received" to e.size, "status" to "done",
                "time" to e.time, "phone" to true, "path" to null, "uri" to e.uri.toString(), "source" to "", "folder" to e.folder,
            )
        }
    }

    private fun typeOf(e: PhoneFolder.Entry) = typeFor(e.mime, e.name)

    /** Many servers call every file a plain download. Its name knows better, and without a type a picture would get no preview. */
    private fun typeFor(told: String?, name: String) = told?.takeIf { it.isNotBlank() && it.substringBefore(';').trim().lowercase() !in VAGUE && !(com.zr.securify.data.FileKind.typeOf(name)?.startsWith("image/") == true && !it.startsWith("image/") && !it.startsWith("text/")) } ?: mimeOf(name)
    /** The first part of a picture, which says how many pixels it has, and the most that's fetched before it's wanted. */
    private val LOOK_SOME get() = 256 * 1024L
    private val LOOK_MOST get() = 12 * 1024 * 1024L
    private val VAGUE get() = setOf("application/octet-stream", "binary/octet-stream", "application/x-download", "application/download", "application/force-download", "application/x-octet-stream", "*/*")

    // ---- The file browser: files anywhere on the phone, by the id "file:" and a path ----

    val files = PhoneFiles(host.activity)

    /** What's in a folder on the phone, or null when Android keeps it closed. */
    fun look(folder: String): Map<String, Any?>? {
        val here = files.of(folder)?.let(FileWork::list) ?: return null
        return mapOf(
            "files" to here.files.map(::shown),
            "folders" to here.folders.map { mapOf("name" to it.name, "count" to countIn(it)) },
        )
    }

    private fun countIn(folder: File) = folder.list()?.count { n -> !n.startsWith(".") }
    private fun shown(f: File): Map<String, Any?> = f.length().let { size ->
        mapOf(
            "id" to PhoneFiles.idOf(f), "name" to f.name, "mime" to mimeOf(f.name), "url" to "", "total" to size, "received" to size, "status" to "done",
            "time" to f.lastModified(), "phone" to true, "path" to f.path, "source" to "",
        )
    }

    /** The newest pictures and videos in a folder on the phone, to show on it. Slow. */
    fun peek(folder: String): List<Map<String, Any?>> = files.of(folder)
        ?.let { d -> FileWork.peek(d, { f -> mimeOf(f.name).let { it.startsWith("image/") || it.startsWith("video/") } }) }.orEmpty().map(::shown)

    /** The files and folders on the phone out of [wanted] that are still there. */
    fun find(wanted: List<String>): Map<String, Any?> {
        val there = wanted.mapNotNull { files.of(it)?.takeIf(File::exists) }
        return mapOf("files" to there.filter { it.isFile }.map(::shown), "folders" to there.filter { it.isDirectory }.map { mapOf("id" to PhoneFiles.idOf(it), "count" to countIn(it)) })
    }

    /** Told on the main thread when a file or folder went somewhere else, or was deleted (null). Places are as in [com.zr.securify.data.Favourites]. */
    var onMoved: ((from: String, to: String?) -> Unit)? = null
    private fun gone(from: String, to: String?) { main.post { onMoved?.invoke(from, to) } }
    private fun placeOf(path: String) = if (PhoneFiles.isOne(path)) path else com.zr.securify.data.Favourites.DOWNLOADS + path

    private fun nameOf(id: String) = seen(id)?.name
    private fun read(id: String): java.io.InputStream {
        val f = seen(id) ?: throw java.io.IOException("no file")
        return f.file?.inputStream() ?: host.activity.contentResolver.openInputStream(f.uri) ?: throw java.io.IOException("no stream")
    }

    /** Puts a copy of a file or folder in another folder. Either can be the downloads folder's or anywhere on the phone. */
    fun copy(id: String, folder: String): Boolean = copyTo(id, folder) != null

    /** The downloads folder can be reached as a place on the phone too. An address in it goes back to its path there, so nothing is taken for being somewhere else. */
    private fun near(folder: String): String {
        val f = files.of(folder) ?: return folder
        val home = phone.home ?: return folder
        return if (FileWork.isInside(f, home)) f.canonicalFile.path.drop(home.canonicalFile.path.length).trim('/') else folder
    }

    /** As [copy], and answers with where the copy is. */
    private fun copyTo(id: String, where: String): String? {
        val from = files.of(id)
        val folder = if (from == null) near(where) else where
        // Never into itself, whichever way that's reached.
        if (from?.isDirectory == true && (files.of(folder) ?: phone.home?.let { File(it, folder) })?.let { FileWork.isInside(it, from) } == true) return null
        if (PhoneFiles.isOne(folder)) {
            val to = files.of(folder) ?: return null
            if (from != null) return FileWork.copy(from, to)?.also { files.tell(it) }?.let(PhoneFiles::idOf)
            val made = FileWork.spot(to, nameOf(id) ?: return null)
            return try {
                read(id).use { i -> made.outputStream().use { i.copyTo(it) } }
                files.tell(made)
                PhoneFiles.idOf(made)
            } catch (e: java.io.IOException) {
                made.delete()
                throw e
            }
        }
        if (from != null && from.isDirectory) {
            val path = FolderPath.join(folder, from.name)
            makeFolder(path)
            // Every one is tried, even when one before it couldn't be copied.
            // Hidden ones too: when this is a move, the folder is deleted next.
            return path.takeIf { (from.listFiles() ?: return null).map { copy(PhoneFiles.idOf(it), path) }.all { it } }
        }
        val name = nameOf(id) ?: return null
        return bring(folder, name, seen(id)?.mime) { read(id) }.path
    }

    /** Puts a new file in the downloads folder, under a name that's free. */
    private fun bring(folder: String, name: String, mime: String?, open: () -> java.io.InputStream): Item {
        val taken = phone.list().files.filter { it.folder == folder }.mapTo(HashSet()) { it.name.lowercase() }
        val file = File(dir, FolderPath.join(folder, FolderPath.free(name) { it.lowercase() in taken || File(dir, FolderPath.join(folder, it)).exists() }))
        file.parentFile?.mkdirs()
        try {
            open().use { i -> file.outputStream().use { i.copyTo(it) } }
        } catch (e: java.io.IOException) {
            file.delete()
            throw e
        }
        return add(file, typeFor(mime, file.name)).also { it.phoneCopy = copyToPhone(it) }
    }

    /** Saves an edited picture as a new file: next to [id], or in the downloads folder when it came from a page. */
    fun saveEdit(id: String?, made: File, name: String, mime: String): Map<String, Any?>? {
        val from = id?.let(files::of)
        if (from != null) {
            val to = FileWork.copy(made, from.parentFile ?: return null, name) ?: return null
            to.setLastModified(System.currentTimeMillis())
            files.tell(to)
            return mapOf("id" to PhoneFiles.idOf(to), "name" to to.name, "path" to to.path)
        }
        val item = bring(id?.let { items[it]?.folder ?: others[it]?.folder }.orEmpty(), name, mime) { made.inputStream() }
        // Copying to the phone can have given it another name.
        return mapOf("id" to item.id, "name" to item.file.name, "path" to item.file.path)
    }

    /** Puts an edited picture in the place of [id]. The old one is only gone once the new one is whole. */
    fun replaceWith(id: String, made: File): Boolean {
        files.of(id)?.let { f -> return swap(f, made).also { if (it) files.tell(f) } }
        val item = items[id]?.takeIf { it.status == "done" }
        if (item != null) {
            val there = phone.list().files.any { it.folder == item.folder && it.name == item.file.name }
            if (there && !phone.rewrite(item.folder, item.file.name) { made.inputStream() }) {
                phone.rewrite(item.folder, item.file.name) { item.file.inputStream() }
                return false
            }
            if (!swap(item.file, made)) return false
            item.total = item.file.length(); item.received = item.total
            return true
        }
        val other = others[id] ?: return false
        val old = File(host.activity.cacheDir, "edit-before")
        try {
            read(id).use { i -> old.outputStream().use { i.copyTo(it) } }
            if (phone.rewrite(other.folder, other.name) { made.inputStream() }) return true
            phone.rewrite(other.folder, other.name) { old.inputStream() }
            return false
        } finally { old.delete() }
    }

    /** Written beside it first, so there's never half a picture under its name. */
    private fun swap(f: File, made: File): Boolean {
        val next = File(f.parentFile, ".${f.name}.part")
        val ok = runCatching { made.copyTo(next, overwrite = true); next.renameTo(f) }.getOrDefault(false)
        if (!ok) next.delete()
        return ok
    }

    fun folders(): List<String> = FolderPath.all(phone.list().folders + dir.walkTopDown().filter { it.isDirectory && it != dir }.map { it.relativeTo(dir).path } + others.values.map { it.folder })

    /** What the folder is called, and whether everything in it can be seen. */
    fun place(): Map<String, Any?> = phone.let { mapOf("label" to it.label, "all" to (it is Picked)) }

    fun makeFolder(path: String): Boolean {
        if (PhoneFiles.isOne(path)) return files.of(path)?.let { it.isDirectory || it.mkdirs() } == true
        phone.makeFolder(path)
        return File(dir, path).let { it.isDirectory || it.mkdirs() }
    }

    /** Moves or renames a finished file. False when it couldn't. */
    fun move(id: String, where: String, name: String? = null): Boolean {
        val folder = if (PhoneFiles.isOne(id)) where else near(where)
        if (PhoneFiles.isOne(id) && PhoneFiles.isOne(folder)) {
            val from = files.of(id) ?: return false
            val old = if (from.isDirectory) from.walkTopDown().filter { it.isFile }.take(2000).toList() else listOf(from)
            val to = FileWork.move(from, files.of(folder) ?: return false, name ?: from.name) ?: return false
            files.tell(to, *old.toTypedArray())
            gone(PhoneFiles.idOf(from), PhoneFiles.idOf(to))
            return true
        }
        // Between the downloads folder and the rest of the phone: the first one goes once the second is there.
        if (PhoneFiles.isOne(id) || PhoneFiles.isOne(folder)) {
            val was = if (PhoneFiles.isOne(id)) id else (items[id]?.path ?: others[id]?.let { FolderPath.join(it.folder, it.name) } ?: return false)
            gone(placeOf(was), placeOf(copyTo(id, folder) ?: return false))
            delete(id)
            return true
        }
        val item = items[id]
        val other = others[id]
        val from = item?.folder ?: other?.folder ?: return false
        val was = item?.file?.name ?: other!!.name
        if (item != null && item.status != "done") return false
        val want = name ?: was
        if (from == folder && want == was) return true
        val there = phone.list().files.filter { it.folder == folder }.mapTo(HashSet()) { it.name.lowercase() }
        // Only the letters' size changing isn't in the way of itself.
        if (from == folder) there.remove(was.lowercase())
        val to = FolderPath.free(want) { n -> n.lowercase() in there || !(from == folder && n.equals(was, true)) && File(dir, FolderPath.join(folder, n)).exists() }
        val got = phone.move(from, was, folder, to)
        if (item == null) return (got != null).also { if (it) gone(placeOf(FolderPath.join(from, was)), placeOf(FolderPath.join(folder, got!!))) }
        val file = File(dir, FolderPath.join(folder, got ?: to))
        file.parentFile?.mkdirs()
        if (!item.file.renameTo(file)) return false
        items.remove(id)
        main.post { notifier.cancel(id) }
        add(file, item.mime).let { it.phoneCopy = got != null || item.phoneCopy; it.source = item.source }
        gone(placeOf(FolderPath.join(from, was)), placeOf(FolderPath.join(folder, file.name)))
        return true
    }

    /** Moves or renames a folder with all that's in it. */
    fun moveFolder(from: String, to: String): Boolean {
        if (PhoneFiles.isOne(from)) return File(to.removePrefix(PhoneFiles.MARK)).let { move(from, PhoneFiles.idOf(it.parentFile ?: return false), it.name) }
        if (from.isEmpty() || to.isEmpty() || FolderPath.isInside(to, from)) return false
        if (File(dir, to).exists()) return false
        val ok = phone.moveFolder(from, to)
        val here = File(dir, from)
        if (here.isDirectory) {
            File(dir, to).parentFile?.mkdirs()
            if (!here.renameTo(File(dir, to))) return false
            for (i in items.values.filter { FolderPath.isInside(it.folder, from) }) {
                items.remove(i.id)
                add(File(dir, FolderPath.moved(i.path, from, to)), i.mime).let { it.phoneCopy = i.phoneCopy; it.source = i.source }
            }
            gone(placeOf(from), placeOf(to))
            return true
        }
        if (ok) gone(placeOf(from), placeOf(to))
        return ok
    }

    /** Moves or copies a folder of the downloads folder into another one, there or anywhere on the phone, given by its address. */
    fun putFolder(path: String, where: String, copy: Boolean): Boolean {
        val to = near(where)
        fun at(folder: String, name: String) = if (PhoneFiles.isOne(folder)) "$folder/$name" else FolderPath.join(folder, name)
        if (path.isEmpty() || !PhoneFiles.isOne(to) && FolderPath.isInside(to, path)) return false
        val name = FolderPath.name(path)
        if (!copy && !PhoneFiles.isOne(to)) return moveFolder(path, FolderPath.join(to, name))
        // Never in with what's in a folder of the same name.
        val taken = if (PhoneFiles.isOne(to)) files.of(to)?.list()?.toSet() ?: return false else folders().filter { FolderPath.parent(it) == to }.mapTo(HashSet()) { FolderPath.name(it) }
        val made = at(to, FolderPath.free(name) { n -> taken.any { it.equals(n, true) } })
        fun there(folder: String) = if (folder == path) made else at(made, folder.removePrefix("$path/"))
        for (f in listOf(path) + folders().filter { it != path && FolderPath.isInside(it, path) }) if (!makeFolder(there(f))) return false
        // Every one is tried, even when one before it couldn't be copied.
        val ok = list().filter { FolderPath.isInside(it["folder"] as? String ?: "", path) }.map { copy(it["id"] as String, there(it["folder"] as String)) }.all { it }
        if (ok && !copy) { deleteFolder(path); gone(placeOf(path), placeOf(made)) }
        return ok
    }

    /**
     * Tells when files come or go in a folder: the downloads folder with all in it (""), or one elsewhere on
     * the phone by its address. Many at once are told as one. Nothing is told while nobody listens.
     */
    fun changes(folder: String): kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.callbackFlow<Unit> {
        val seen = object : android.database.ContentObserver(main) { override fun onChange(self: Boolean) { trySend(Unit) } }
        // Android's own list hears of what other apps save, a moment later.
        runCatching { host.activity.contentResolver.registerContentObserver(android.provider.MediaStore.Files.getContentUri("external"), true, seen) }
        val at = if (PhoneFiles.isOne(folder)) files.of(folder) else null
        // The folder itself tells at once.
        val watch = at?.let { d ->
            object : android.os.FileObserver(d, CREATE or DELETE or MOVED_FROM or MOVED_TO or CLOSE_WRITE) { override fun onEvent(event: Int, path: String?) { if (path?.startsWith(".") != true) trySend(Unit) } }
        }
        runCatching { watch?.startWatching() }
        awaitClose { runCatching { watch?.stopWatching() }; runCatching { host.activity.contentResolver.unregisterContentObserver(seen) } }
    }.flowOn(kotlinx.coroutines.Dispatchers.IO).conflate().transform { delay(350); emit(it) }

    fun deleteFolder(path: String) {
        if (PhoneFiles.isOne(path)) return delete(path)
        if (path.isEmpty()) return
        for (i in items.values.filter { FolderPath.isInside(it.folder, path) }) delete(i.id)
        phone.deleteFolder(path)
        File(dir, path).deleteRecursively()
        gone(placeOf(path), null)
    }

    /** Saves in another folder from now on. With [bring], what's in the old one goes along. Answers how many didn't. */
    fun changePlace(tree: Uri?, bring: Boolean): Int {
        val old = phone
        val files = if (bring) old.list() else null
        // Reading the old folder has to work until its files have moved, so it's let go of last.
        val next = if (tree == null) SavedByApp(host.activity) else { host.activity.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION); Picked(host.activity, tree) }
        var left = 0
        if (files != null && !old.same(next)) {
            for (f in files.folders) next.makeFolder(f)
            for (e in files.files) {
                val resolver = host.activity.contentResolver
                val name = next.save(e.folder, e.name, typeOf(e)) { resolver.openInputStream(e.uri) ?: throw java.io.IOException("no stream") }
                // The old one only goes once the new one is there.
                if (name == null) { left++; continue }
                old.delete(e.folder, e.name)
                val own = items.values.firstOrNull { it.folder == e.folder && it.file.name == e.name }
                if (own != null && name != e.name) rename(own, name)
            }
        }
        PhoneFolder.set(host.activity, tree)
        return left
    }

    private fun rename(item: Item, name: String) {
        val to = File(item.file.parentFile, name)
        if (to.exists() || !item.file.renameTo(to)) return
        items.remove(item.id)
        gone(placeOf(item.path), placeOf(FolderPath.join(item.folder, name)))
        add(to, item.mime).let { it.phoneCopy = item.phoneCopy; it.source = item.source }
    }

    /** A file to read, for looking inside a zip: the app's own, or a copy of one that's only on the phone. */
    fun fileOf(id: String): String? {
        files.of(id)?.let { return it.path }
        items[id]?.let { return it.file.path }
        val e = others[id] ?: return null
        val box = File(host.activity.cacheDir, "archive/look").apply { deleteRecursively(); mkdirs() }
        val to = File(box, FolderPath.clean(e.name) ?: "file")
        return runCatching { host.activity.contentResolver.openInputStream(e.uri)!!.use { i -> to.outputStream().use { i.copyTo(it) } }; to.path }.getOrNull()
    }

    /** A finished file as other apps get it. */
    private class Ready(val uri: Uri, val name: String, val mime: String)
    private fun ready(id: String): Ready? = if (PhoneFiles.isOne(id)) files.of(id)?.takeIf { it.isFile }?.let { Ready(fileUri(it), it.name, mimeOf(it.name)) } else items[id]?.takeIf { it.status == "done" }?.let { Ready(uriOf(it), it.file.name, it.mime) }
        ?: others[id]?.let { Ready(it.uri, it.name, typeOf(it)) }

    /** A download that hasn't begun: it waits for the person to have a look at it. */
    private class Want(
        val id: String, val url: String, val userAgent: String?, val cookie: String?, val disposition: String?,
        val source: String, val proxyKey: String, var name: String, var mime: String, @Volatile var total: Long,
    ) {
        /** Image hosts often refuse a file unless the request says which page it came from. */
        val referer get() = source.ifEmpty { null }
        @Volatile var width = 0
        @Volatile var height = 0
        /** Whether its size and shape are still being looked up. */
        @Volatile var looking = false
        /** A picture that came in whole while its size was looked up, so it needn't come twice. */
        @Volatile var got: File? = null
        @Volatile var left = false
    }
    private val wants = ConcurrentHashMap<String, Want>()
    private val wantIds = java.util.concurrent.atomic.AtomicInteger()

    /** Starts a download, or shows what it is first when that's on and [ask] doesn't say otherwise. */
    fun start(tabId: String, url: String, userAgent: String?, disposition: String?, mime: String?, length: Long, cookie: String?, ask: Boolean = true) {
        if (url.startsWith("blob:")) {
            host.emit(tabId, "downloadFailed", mapOf("reason" to "blob"))
            return
        }
        // Told "just a file", Android would call photo.jpg photo.bin.
        val name = URLUtil.guessFileName(url, disposition, mime?.takeIf { it.substringBefore(';').trim().lowercase() !in VAGUE })
        val holder = host.tabs[tabId]
        val w = Want(
            "want${wantIds.incrementAndGet()}", url, userAgent, cookie, disposition,
            holder?.currentUrl?.takeIf { it.startsWith("http") } ?: "",
            // Same Tor circuits as the tab the download came from.
            holder?.proxyKey ?: TabHolder.SHARED_KEY, name, typeFor(mime, name), length,
        )
        if (ask && Prefs.downloadAsk) {
            wants[w.id] = w
            // Asking a server about a file it only gives out once would use it up, so that's for pictures, which
            // come in whole, and for what's only an address so far.
            w.looking = w.url.startsWith("data:") || FileKind.of(w.name, w.mime) == FileKind.PICTURES || mime == null
            tell(w)
            if (w.looking) lookAt(w)
        } else begin(w, name, null)
        // A new tab that only opened to start this download can close again.
        val tell = { host.emit(tabId, "downloadStarted", mapOf("empty" to (host.tabs[tabId]?.showsNoPage ?: false))) }
        if (Looper.myLooper() == Looper.getMainLooper()) tell() else main.post { tell() }
    }

    private fun begin(w: Want, name: String, folder: String?) {
        notifier.askPermission()
        val file = uniqueFile(name)
        val item = Item(file.name, file, typeFor(w.mime, file.name), w.url, w.total, 0, "running")
        item.source = w.source
        item.referer = w.referer
        item.userAgent = w.userAgent
        item.cookie = w.cookie
        item.proxyKey = w.proxyKey
        item.goal = folder
        item.got = w.got
        items[item.id] = item
        emit(item)
        launch(item)
    }

    private fun tell(w: Want) = main.post {
        if (wants[w.id] === w) host.emitGlobal("downloadAsk", mapOf(
            "id" to w.id, "name" to w.name, "mime" to w.mime, "total" to w.total,
            // Never the address itself: one that holds the whole file would be megabytes of text.
            "site" to w.source.ifEmpty { w.url }.takeIf { it.startsWith("http") }?.let(com.zr.securify.core.UrlUtil::host),
            "width" to w.width, "height" to w.height, "looking" to w.looking, "picture" to (w.got != null),
        ))
    }

    /** Goes ahead with a download that was asked about. [folder] null leaves that to the kind of file it is. */
    fun take(id: String, name: String, folder: String?): Boolean {
        val w = wants.remove(id) ?: return false
        w.left = true
        begin(w, name, folder)
        return true
    }

    /** Forgets a download that was asked about. */
    fun leave(id: String) {
        val w = wants.remove(id) ?: return
        w.left = true
        w.got?.let { f -> pool.execute { f.delete() } }
    }

    /** The picture of a download that's asked about, small. */
    fun lookOf(id: String, px: Int): Bitmap? = wants[id]?.got?.let { f ->
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var by = 1
        while (minOf(o.outWidth, o.outHeight) / (by * 2) >= px) by *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = by })
    }

    /** Finds out how big a file is, what it's called, and how many pixels a picture has. */
    private fun lookAt(w: Want) = pool.execute {
        val part = File(dir, ".${w.id}.part")
        LocalProxy.loginName.set(w.proxyKey)
        try {
            if (w.url.startsWith("data:")) part.writeBytes(dataOf(w.url).also { w.total = it.size.toLong() })
            else {
                val conn = open(w.url, w.userAgent, w.cookie, w.referer, w.proxyKey)
                try {
                    val type = conn.contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() && it.lowercase() !in VAGUE }
                    val says = w.disposition ?: conn.getHeaderField("Content-Disposition")
                    if (type != null) w.mime = type
                    if (type != null || says != null) w.name = URLUtil.guessFileName(w.url, says, type ?: w.mime.takeIf { it !in VAGUE })
                    if (conn.contentLengthLong > 0) w.total = conn.contentLengthLong
                    if (FileKind.of(w.name, w.mime) != FileKind.PICTURES) return@execute
                    tell(w)
                    conn.inputStream.use { input ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(32 * 1024)
                            var had = 0L
                            // The shape is in the first part of a file. The rest comes along unless it's a lot.
                            val most = if (w.total > LOOK_MOST) LOOK_SOME else LOOK_MOST
                            while (true) {
                                if (w.left) return@execute
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                had += n
                                if (w.width == 0 && had >= LOOK_SOME) { shapeOf(part, w); if (w.width > 0) tell(w) }
                                if (had > most) return@execute
                            }
                            w.total = had
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
            shapeOf(part, w)
            if (FileKind.of(w.name, w.mime) == FileKind.PICTURES) w.got = part
        } catch (e: Exception) {
            // It's only not known then. Trying to download it will say what's wrong.
            if (e !is java.io.IOException) com.zr.securify.Diag.error("download", "Looking at a file before its download failed", e)
        } finally {
            LocalProxy.loginName.remove()
            w.looking = false
            if (w.got == null || w.left && wants[w.id] !== w && items.values.none { it.got === part }) { w.got = null; part.delete() }
            tell(w)
        }
    }

    private fun shapeOf(f: File, w: Want) {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth > 0 && o.outHeight > 0) { w.width = o.outWidth; w.height = o.outHeight }
    }

    private fun dataOf(url: String): ByteArray {
        val comma = url.indexOf(',')
        val body = url.substring(comma + 1)
        return if (url.substring(5, comma).endsWith(";base64")) Base64.decode(body, Base64.DEFAULT) else Uri.decode(body).toByteArray()
    }

    /** Puts a file that just came in where it's meant to be: the folder picked for it, or the one for its kind. */
    private fun settle(item: Item) {
        val to = item.goal ?: Prefs.kindFolders[FileKind.of(item.file.name, item.mime).key].orEmpty()
        if (to.isEmpty() || !makeFolder(to)) return
        val file = File(dir, FolderPath.join(to, FolderPath.free(item.file.name) { File(dir, FolderPath.join(to, it)).exists() }))
        if (item.file.renameTo(file)) { item.file = file; item.folder = to }
    }

    /** Saves bytes the app already has, like a frame taken from a video, as a finished download. */
    fun saveBytes(tabId: String, name: String, mime: String, bytes: ByteArray) {
        notifier.askPermission()
        val file = uniqueFile(name)
        val item = Item(file.name, file, typeFor(mime, file.name), "", bytes.size.toLong(), 0, "running")
        // The tab's address can only be read on the main thread.
        item.source = if (Looper.myLooper() == Looper.getMainLooper()) host.tabs[tabId]?.currentUrl?.takeIf { it.startsWith("http") } ?: "" else ""
        items[item.id] = item
        emit(item)
        pool.execute {
            try {
                file.writeBytes(bytes)
                item.received = item.total
                settle(item)
                item.status = "done"
                item.phoneCopy = copyToPhone(item)
            } catch (e: Exception) {
                com.zr.securify.Diag.error("download", "Saving ${file.name} failed", e)
                item.status = "failed"
            }
            emit(item)
        }
    }

    /**
     * Asks the server what [url] is (its content type) without fetching it,
     * through the same route as the tab. Answers on the main thread; null when
     * it can't tell.
     */
    fun whatIs(url: String, userAgent: String?, cookie: String?, proxyKey: String, done: (String?) -> Unit) {
        pool.execute {
            LocalProxy.loginName.set(proxyKey)
            val type = try {
                val probe = Item("probe", File(dir, ".probe"), "", url, -1, 0, "probe")
                probe.userAgent = userAgent
                probe.cookie = cookie
                probe.proxyKey = proxyKey
                val conn = connect(probe, 0L, 0L)
                val t = conn.contentType
                conn.disconnect()
                t
            } catch (_: Exception) {
                null
            } finally {
                LocalProxy.loginName.remove()
            }
            main.post { done(type) }
        }
    }

    private fun launch(item: Item) {
        pool.execute {
            LocalProxy.loginName.set(item.proxyKey)
            try { run(item) } finally { LocalProxy.loginName.remove() }
        }
    }

    private fun proxy(): Proxy =
        if (LocalProxy.port > 0) Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", LocalProxy.port)) else Proxy.NO_PROXY

    /** Opens the file's address, following redirects, asking for bytes from [from] (to [to]) when given. */
    private fun connect(item: Item, from: Long?, to: Long? = null): HttpURLConnection =
        open(item.url, item.userAgent, item.cookie, item.referer, item.proxyKey, if (from != null) "bytes=$from-${to ?: ""}" else null)

    /**
     * Opens [address] through the app's proxy on [proxyKey]'s route, following
     * redirects, with the tab's browser name, cookies and page address.
     * Throws for an HTTP error.
     */
    fun open(address: String, userAgent: String?, cookie: String?, referer: String?, proxyKey: String, range: String? = null): HttpURLConnection {
        var url = URL(address)
        var hops = 0
        while (true) {
            val conn = url.openConnection(proxy()) as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 30_000
            conn.readTimeout = 60_000
            userAgent?.let { conn.setRequestProperty("User-Agent", it) }
            cookie?.let { conn.setRequestProperty("Cookie", it) }
            referer?.let { conn.setRequestProperty("Referer", it) }
            if (LocalProxy.port > 0) conn.setRequestProperty("Proxy-Authorization", LocalProxy.loginHeader(proxyKey))
            if (range != null) conn.setRequestProperty("Range", range)
            val code = conn.responseCode
            if (code in 300..399 && hops < 8) {
                val loc = conn.getHeaderField("Location")
                if (loc != null) {
                    url = URL(url, loc)
                    conn.disconnect()
                    hops++
                    continue
                }
            }
            if (code >= 400) {
                conn.disconnect()
                throw java.io.IOException("HTTP $code")
            }
            return conn
        }
    }

    /**
     * Asks a web service something on [proxyKey]'s route and gives its answer as text. Sends [body] when
     * there is one. Blocking; throws for an HTTP error. The service sees a plain browser name, because
     * Android's own one tells it the phone's model.
     */
    fun ask(address: String, proxyKey: String, body: String? = null, type: String = "application/x-www-form-urlencoded;charset=utf-8"): String {
        LocalProxy.loginName.set(proxyKey)
        try {
            if (body == null) {
                val c = open(address, PLAIN_AGENT, null, null, proxyKey)
                try { return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
            }
            val c = URL(address).openConnection(proxy()) as HttpURLConnection
            try {
                // Following a redirect would drop the text or send it somewhere new.
                c.instanceFollowRedirects = false
                c.connectTimeout = 20_000
                c.readTimeout = 30_000
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("User-Agent", PLAIN_AGENT)
                c.setRequestProperty("Content-Type", type)
                if (LocalProxy.port > 0) c.setRequestProperty("Proxy-Authorization", LocalProxy.loginHeader(proxyKey))
                c.outputStream.use { it.write(body.toByteArray()) }
                val code = c.responseCode
                if (code !in 200..299) throw java.io.IOException("HTTP $code")
                return c.inputStream.bufferedReader().use { it.readText() }
            } finally {
                c.disconnect()
            }
        } finally {
            LocalProxy.loginName.remove()
        }
    }

    private val PLAIN_AGENT = "Mozilla/5.0"

    /** A whole answer from a web service, error pages included. */
    class Answer(val status: Int, val reason: String, val url: String, val headers: List<Pair<String, String>>, val body: ByteArray)

    /**
     * Any kind of request on [proxyKey]'s route, for extensions and scripts. [cookies] is where the
     * route's cookies live, or null to send none. Blocking.
     */
    fun request(
        address: String, method: String, headers: List<Pair<String, String>>, body: ByteArray?, proxyKey: String, userAgent: String?,
        cookies: android.webkit.CookieManager?, moreCookies: String? = null, follow: String = "follow", most: Int = 48 shl 20,
    ): Answer {
        var url = URL(address)
        var verb = method
        var send = body
        LocalProxy.loginName.set(proxyKey)
        try {
            for (hop in 0..10) {
                if (url.protocol != "http" && url.protocol != "https") throw java.io.IOException("Not a web address")
                val c = url.openConnection(proxy()) as HttpURLConnection
                try {
                    c.instanceFollowRedirects = false
                    c.useCaches = false
                    c.connectTimeout = 30_000
                    c.readTimeout = 60_000
                    c.requestMethod = verb
                    userAgent?.let { c.setRequestProperty("User-Agent", it) }
                    var own: String? = null
                    for ((k, v) in headers) when (k.lowercase()) {
                        "cookie" -> own = v
                        // Set by the connection itself, or not theirs to set.
                        "accept-encoding", "content-length", "host", "connection", "proxy-authorization", "transfer-encoding" -> Unit
                        "authorization" -> if (url.host == URL(address).host) c.setRequestProperty(k, v)
                        else -> c.setRequestProperty(k, v)
                    }
                    val jar = listOfNotNull(cookies?.getCookie(url.toString()), own, moreCookies).filter { it.isNotBlank() }.joinToString("; ")
                    if (jar.isNotEmpty()) c.setRequestProperty("Cookie", jar)
                    if (LocalProxy.port > 0) c.setRequestProperty("Proxy-Authorization", LocalProxy.loginHeader(proxyKey))
                    send?.let { b -> c.doOutput = true; c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) } }
                    val code = c.responseCode
                    val got = c.headerFields.entries.filter { it.key != null }.flatMap { (k, l) -> l.map { k to it } }
                    if (cookies != null) got.filter { it.first.equals("Set-Cookie", true) }.forEach { cookies.setCookie(url.toString(), it.second) }
                    val to = c.getHeaderField("Location")
                    if (code in setOf(301, 302, 303, 307, 308) && to != null && follow != "manual") {
                        if (follow == "error" || hop == 10) throw java.io.IOException("Redirected")
                        url = URL(url, to)
                        if (code == 303 || code < 303 && verb == "POST") { verb = "GET"; send = null }
                        continue
                    }
                    val s = if (code >= 400) c.errorStream else c.inputStream
                    val out = ByteArrayOutputStream()
                    s?.use { i ->
                        val part = ByteArray(64 * 1024)
                        while (true) {
                            val n = i.read(part)
                            if (n < 0) break
                            out.write(part, 0, n)
                            if (out.size() > most) throw java.io.IOException("Too big")
                        }
                    }
                    // Unpacked already, so these would be wrong now.
                    return Answer(code, c.responseMessage.orEmpty(), url.toString(), got.filterNot { it.first.lowercase() in setOf("content-encoding", "content-length", "transfer-encoding", "set-cookie") }, out.toByteArray())
                } finally {
                    c.disconnect()
                }
            }
            throw java.io.IOException("Too many redirects")
        } finally {
            LocalProxy.loginName.remove()
        }
    }


    /**
     * Fetches a picture (or any small file) for the viewer through the tab's
     * route, with its cookies. Answers on the main thread; null when it fails.
     */
    fun fetchBytes(tabId: String, url: String, done: (ByteArray?) -> Unit) {
        val holder = host.tabs[tabId]
        val ua = holder?.webView?.settings?.userAgentString
        val referer = holder?.currentUrl
        val key = holder?.proxyKey ?: TabHolder.SHARED_KEY
        val cookie = if (url.startsWith("http")) holder?.cookieFor(url) else null
        pool.execute {
            LocalProxy.loginName.set(key)
            val bytes = try {
                if (url.startsWith("data:")) {
                    val comma = url.indexOf(',')
                    val meta = url.substring(5, comma)
                    val body = url.substring(comma + 1)
                    if (meta.endsWith(";base64")) Base64.decode(body, Base64.DEFAULT) else Uri.decode(body).toByteArray()
                } else {
                    val conn = open(url, ua, cookie, referer, key)
                    val out = conn.inputStream.use { input ->
                        val buf = ByteArrayOutputStream()
                        val chunk = ByteArray(64 * 1024)
                        var total = 0
                        while (true) {
                            val n = input.read(chunk)
                            if (n < 0) break
                            total += n
                            if (total > 80 * 1024 * 1024) throw java.io.IOException("too big")
                            buf.write(chunk, 0, n)
                        }
                        buf.toByteArray()
                    }
                    conn.disconnect()
                    out
                }
            } catch (e: Exception) {
                null
            } finally {
                LocalProxy.loginName.remove()
            }
            main.post { done(bytes) }
        }
    }

    /** Starts saving a video made of many parts, as picked in the quality list. */
    fun startVideo(tabId: String, choice: VideoGrab.Choice, title: String) {
        notifier.askPermission()
        val holder = host.tabs[tabId]
        val ext = choice.ext
        val base = title.replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), " ").trim().take(80).ifBlank { "video" }
        val label = choice.label.takeIf { it.isNotBlank() && it != "Original" }?.let { " $it" } ?: ""
        val file = uniqueFile("$base$label.$ext")
        val mime = when (ext) { "webm" -> "video/webm"; "mov" -> "video/quicktime"; "mkv" -> "video/x-matroska"; else -> "video/mp4" }
        val item = Item(file.name, file, mime, choice.url, -1, 0, "running")
        item.source = holder?.currentUrl?.takeIf { it.startsWith("http") } ?: ""
        item.userAgent = holder?.webView?.settings?.userAgentString
        item.referer = choice.referer ?: item.source
        item.cookie = holder?.cookieFor(choice.url)
        item.proxyKey = holder?.proxyKey ?: TabHolder.SHARED_KEY
        if (choice.kind == "file") {
            // One plain file: the normal downloader, with its parts and pause.
            item.total = choice.size
        } else {
            item.video = choice
        }
        items[item.id] = item
        emit(item)
        launch(item)
    }

    /** Asks for the quality list of a video on a page, off the main thread. */
    fun videoOptions(tabId: String, info: String, done: (Map<String, Any?>) -> Unit) {
        val holder = host.tabs[tabId]
        val ua = holder?.webView?.settings?.userAgentString
        val key = holder?.proxyKey ?: TabHolder.SHARED_KEY
        val sniffed = holder?.sniffedMedia() ?: emptyList()
        val page = holder?.currentUrl ?: ""
        pool.execute {
            LocalProxy.loginName.set(key)
            val answer = try {
                VideoGrab(this, ua, { holder?.cookieFor(it) }, key).options(info, sniffed, page)
            } catch (e: Exception) {
                com.zr.securify.Diag.error("video", "Looking for video files failed", e)
                mapOf("error" to "Couldn't read this video's files.")
            } finally {
                LocalProxy.loginName.remove()
            }
            main.post { done(answer) }
        }
    }

    private fun checkStop(item: Item) {
        if (item.cancelled) throw Stop(false)
        if (item.paused) throw Stop(true)
    }

    private fun run(item: Item) {
        val part = File(item.file.path + ".part")
        try {
            val got = item.got
            item.got = null
            if (got != null && got.renameTo(part)) {
                item.total = part.length()
                item.received = item.total
            } else if (item.url.startsWith("data:")) {
                val bytes = dataOf(item.url)
                part.writeBytes(bytes)
                item.total = bytes.size.toLong()
                item.received = item.total
            } else if (item.video != null) {
                val v = item.video!!
                VideoGrab(this, item.userAgent, { item.cookie }, item.proxyKey).download(
                    v, part, dir,
                    stop = { checkStop(item) },
                    progress = { got, guess ->
                        item.received = got
                        if (guess > 0) item.total = guess
                        meterFor(item).tick()
                    },
                )
                item.total = part.length()
                item.received = item.total
            } else if (item.segs != null) {
                runParts(item, part)
            } else {
                val from = if (item.resumable && item.received > 0 && part.exists()) item.received else 0L
                val conn = connect(item, from)
                val partial = conn.responseCode == 206
                if (from == 0L) {
                    item.resumable = partial || conn.getHeaderField("Accept-Ranges")?.contains("bytes") == true
                    val range = conn.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                    if (range != null && range > 0) item.total = range
                    else if (item.total <= 0) item.total = conn.contentLengthLong
                    conn.contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() && it.lowercase() !in VAGUE }
                        ?.let { item.mime = it }
                }
                val threads = Prefs.downloadThreads.coerceIn(1, 8)
                if (from == 0L && item.resumable && threads > 1 && item.total >= 2L * 1024 * 1024) {
                    // Big file from a server that sends parts: fetch several parts at once.
                    conn.disconnect()
                    val size = item.total
                    val step = size / threads
                    item.segs = List(threads) { i ->
                        Seg(i * step, if (i == threads - 1) size - 1 else (i + 1) * step - 1)
                    }
                    java.io.RandomAccessFile(part, "rw").use { it.setLength(size) }
                    runParts(item, part)
                } else {
                    if (from > 0 && !partial) item.received = 0 // The server sent the whole file again.
                    streamTo(item, conn, part, append = from > 0 && partial)
                }
            }
            if (!part.renameTo(item.file)) throw java.io.IOException("could not save")
            settle(item)
            item.status = "done"
            item.speed = 0
            item.phoneCopy = copyToPhone(item)
        } catch (e: Exception) {
            val stop = e as? Stop
            item.speed = 0
            when {
                stop?.pause == true -> item.status = "paused"
                item.cancelled -> {
                    part.delete()
                    item.status = "cancelled"
                    items.remove(item.id)
                }
                else -> {
                    // A site refusing or dropping a file is about that site, so only app faults are logged.
                    if (e !is java.io.IOException) com.zr.securify.Diag.error("download", "Download of ${item.file.name} failed", e)
                    // Keep what arrived if it can carry on later.
                    if (!item.resumable) part.delete()
                    item.status = "failed"
                }
            }
        }
        emit(item)
    }

    /** One connection, start to finish (or from where a pause left off). */
    private fun streamTo(item: Item, conn: HttpURLConnection, part: File, append: Boolean) {
        val meter = Meter(item)
        conn.inputStream.use { input ->
            java.io.FileOutputStream(part, append).use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    checkStop(item)
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    item.received += n
                    meter.tick()
                }
            }
        }
        conn.disconnect()
    }

    /** Several connections, each filling its own part of the file. */
    private fun runParts(item: Item, part: File) {
        val segs = item.segs ?: return
        val errors = java.util.concurrent.atomic.AtomicReference<Exception?>(null)
        val latch = java.util.concurrent.CountDownLatch(segs.count { !it.done })
        for (seg in segs) {
            if (seg.done) continue
            parts.execute {
                LocalProxy.loginName.set(item.proxyKey)
                try {
                    var tries = 0
                    while (!seg.done) {
                        try {
                            fetchSeg(item, seg, part)
                        } catch (e: Stop) {
                            throw e
                        } catch (e: Exception) {
                            if (++tries >= 4 || item.cancelled || item.paused) throw e
                            Thread.sleep(800L * tries)
                        }
                    }
                } catch (e: Exception) {
                    errors.compareAndSet(null, e)
                } finally {
                    LocalProxy.loginName.remove()
                    latch.countDown()
                }
            }
        }
        val meter = Meter(item)
        while (!latch.await(250, java.util.concurrent.TimeUnit.MILLISECONDS)) {
            item.received = segs.sumOf { it.pos - it.start }
            meter.tick()
            // One part failing for good stops the rest, so the file can be tried again.
            if (errors.get() != null && errors.get() !is Stop) item.paused = true
        }
        item.received = segs.sumOf { it.pos - it.start }
        errors.get()?.let { e ->
            if (e is Stop) throw e
            item.paused = false
            throw e
        }
        if (item.paused) throw Stop(true)
        if (item.cancelled) throw Stop(false)
    }

    private fun fetchSeg(item: Item, seg: Seg, part: File) {
        val conn = connect(item, seg.pos, seg.end)
        if (conn.responseCode != 206) {
            conn.disconnect()
            throw java.io.IOException("Server stopped sending parts")
        }
        java.io.RandomAccessFile(part, "rw").use { raf ->
            raf.seek(seg.pos)
            conn.inputStream.use { input ->
                val buf = ByteArray(64 * 1024)
                while (!seg.done) {
                    checkStop(item)
                    val want = minOf(buf.size.toLong(), seg.end - seg.pos + 1).toInt()
                    val n = input.read(buf, 0, want)
                    if (n < 0) break
                    raf.write(buf, 0, n)
                    seg.pos += n
                }
            }
        }
        conn.disconnect()
        if (!seg.done) throw java.io.IOException("Connection closed early")
    }

    private val meters = ConcurrentHashMap<String, Meter>()
    private fun meterFor(item: Item) = meters.getOrPut(item.id) { Meter(item) }

    /** Works out the speed and sends progress a few times a second. */
    private inner class Meter(private val item: Item) {
        private var lastTime = System.currentTimeMillis()
        private var lastBytes = item.received
        fun tick() {
            val now = System.currentTimeMillis()
            if (now - lastTime < 400) return
            val rate = (item.received - lastBytes) * 1000 / (now - lastTime)
            item.speed = if (item.speed == 0L) rate else (item.speed * 6 + rate * 4) / 10
            lastTime = now
            lastBytes = item.received
            emit(item)
        }
    }

    fun pause(id: String) {
        val item = items[id]?.takeIf { it.status == "running" && it.resumable } ?: return
        item.paused = true
    }

    fun resume(id: String) {
        val item = items[id]?.takeIf { it.status == "paused" || (it.status == "failed" && it.resumable) } ?: return
        if (item.status == "failed" && !File(item.file.path + ".part").exists()) {
            item.received = 0
            item.segs = null
        }
        item.paused = false
        item.status = "running"
        item.resumed = true
        emit(item)
        launch(item)
    }

    /** Starts a failed or stopped download again from the beginning. */
    fun retry(id: String) {
        val item = items[id]?.takeIf { it.status == "failed" } ?: return
        File(item.file.path + ".part").delete()
        item.received = 0
        item.segs = null
        item.paused = false
        item.status = "running"
        item.resumed = true
        emit(item)
        launch(item)
    }

    /** Copies a finished download to the folder on the phone. */
    private fun copyToPhone(item: Item): Boolean {
        val open = { item.file.inputStream() }
        val name = phone.save(item.folder, item.file.name, item.mime, open)
        if (name != null) {
            // Both go by one name, so moving or deleting one finds the other.
            if (name != item.file.name) File(item.file.parentFile, name).let { if (!it.exists() && item.file.renameTo(it)) item.file = it }
            return true
        }
        // The picked folder is gone or full. Better in the usual place than nowhere.
        if (phone !is Picked || SavedByApp(host.activity).save(item.folder, item.file.name, item.mime, open) == null) return false
        main.post { host.emitGlobal("toast", mapOf("text" to "Couldn't reach your folder, so it's in ${PhoneFolder.USUAL}")) }
        return true
    }

    private fun emit(item: Item) {
        val data = item.toMap()
        val open = if (item.status == "done") runCatching {
            Intent(Intent.ACTION_VIEW).setDataAndType(uriOf(item), item.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }.getOrNull() else null
        main.post {
            host.emitGlobal("download", data)
            notifier.show(item.id, item.file.name, item.status, item.received, item.total, item.speed, item.resumable, open)
        }
    }

    private fun uniqueFile(name: String): File {
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "download" }
        var f = File(dir, safe)
        if (!f.exists() && !items.containsKey(f.name)) return f
        val dot = safe.lastIndexOf('.')
        val base = if (dot > 0) safe.substring(0, dot) else safe
        val ext = if (dot > 0) safe.substring(dot) else ""
        var i = 1
        while (f.exists() || items.containsKey(f.name)) {
            f = File(dir, "$base ($i)$ext")
            i++
        }
        return f
    }

    private fun mimeOf(name: String): String =
        com.zr.securify.data.FileKind.typeOf(name) ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"

    /** A content address a page can read, for a finished download. */
    fun contentUri(id: String): Uri? = ready(id)?.uri

    private fun uriOf(item: Item): Uri =
        FileProvider.getUriForFile(host.activity, host.activity.packageName + ".files", item.file)

    /** Copies a file dropped from another app into secur-ify's files. Returns its name. */
    fun importUri(uri: Uri, mime: String?): String? {
        val resolver = host.activity.contentResolver
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "dropped"
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) name = c.getString(0)
        }
        val file = uniqueFile(name)
        return try {
            resolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } } ?: return null
            val item = Item(file.name, file, typeFor(mime, file.name), "", file.length(), file.length(), "done")
            items[item.id] = item
            emit(item)
            item.file.name
        } catch (e: Exception) {
            file.delete()
            null
        }
    }

    fun open(id: String) {
        val item = ready(id) ?: return
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(item.uri, item.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            host.activity.startActivity(Intent.createChooser(intent, item.name))
        } catch (e: Exception) {
            host.emitGlobal("toast", mapOf("text" to "No app can open this file"))
        }
    }

    /**
     * Opens the phone's Files app at the downloads folder, where a copy of each
     * download lands. Falls back to the system's downloads list.
     */
    fun showInFiles(id: String) {
        val activity = host.activity
        val folder = phone.shown
        val tries = listOf(
            Intent(Intent.ACTION_VIEW).setDataAndType(folder, android.provider.DocumentsContract.Document.MIME_TYPE_DIR)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            Intent(Intent.ACTION_VIEW).setDataAndType(folder, "resource/folder"),
            Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS),
        )
        for (intent in tries) {
            try {
                activity.startActivity(intent)
                if (items[id]?.phoneCopy == false) host.emitGlobal("toast", mapOf("text" to "No copy in your phone's Downloads folder"))
                return
            } catch (_: Exception) {
            }
        }
        host.emitGlobal("toast", mapOf("text" to "No Files app found"))
    }

    /** Apps that can open this file, with their icons, for the "Open with" sheet. */
    fun apps(id: String): List<Map<String, Any?>> {
        val item = ready(id) ?: return emptyList()
        return appsFor(item.uri, item.mime)
    }

    /** Apps that can open [uri] of type [mime], with their icons, for the "Open with" sheet. */
    fun appsFor(uri: Uri, mime: String): List<Map<String, Any?>> {
        val pm = host.activity.packageManager
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val px = (40 * host.activity.resources.displayMetrics.density).toInt()
        return pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != host.activity.packageName }
            .map { r ->
                val icon = try {
                    val d = r.loadIcon(pm)
                    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                    val c = Canvas(bmp)
                    d.setBounds(0, 0, px, px)
                    d.draw(c)
                    ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
                } catch (e: Exception) { null }
                mapOf(
                    "pkg" to r.activityInfo.packageName,
                    "cls" to r.activityInfo.name,
                    "label" to r.loadLabel(pm).toString(),
                    "icon" to icon,
                )
            }
            .distinctBy { "${it["pkg"]}/${it["cls"]}" }
            .sortedBy { (it["label"] as String).lowercase() }
    }

    /** Opens the file straight in one app. False when that app is gone. */
    fun openWith(id: String, pkg: String, cls: String): Boolean {
        val item = ready(id) ?: return false
        return openUriWith(item.uri, item.mime, pkg, cls)
    }

    fun openUriWith(uri: Uri, mime: String, pkg: String, cls: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .setClassName(pkg, cls)
        return try {
            host.activity.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** A content address other apps can read, for a file in the app's own folders. */
    fun fileUri(file: File): Uri = FileProvider.getUriForFile(host.activity, host.activity.packageName + ".files", file)

    fun share(id: String) {
        val item = ready(id) ?: return
        val intent = Intent(Intent.ACTION_SEND).setType(item.mime)
            .putExtra(Intent.EXTRA_STREAM, item.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        host.activity.startActivity(Intent.createChooser(intent, item.name))
    }

    /** Deletes a file, here and in the phone's folder. */
    fun delete(id: String) {
        if (PhoneFiles.isOne(id)) {
            val f = files.of(id) ?: return
            // The storage itself is never something to delete.
            if (files.places().any { it["path"] == f.path }) return
            val gone = if (f.isDirectory) f.walkTopDown().filter { it.isFile }.take(2000).toList() else listOf(f)
            if (FileWork.delete(f)) gone(id, null)
            files.tell(*gone.toTypedArray())
            return
        }
        others.remove(id)?.let { if (phone.delete(it.folder, it.name)) gone(placeOf(FolderPath.join(it.folder, it.name)), null); return }
        val item = items.remove(id) ?: return
        item.cancelled = true
        main.post { notifier.cancel(id) }
        if (item.status == "done") phone.delete(item.folder, item.file.name)
        item.file.delete()
        gone(placeOf(item.path), null)
        File(item.file.path + ".part").delete()
    }

    fun cancel(id: String) {
        val item = items[id] ?: return
        item.cancelled = true
        if (item.status == "paused" || item.status == "failed") {
            File(item.file.path + ".part").delete()
            items.remove(id)
            item.status = "cancelled"
            emit(item)
        }
    }

    /** Drags a finished file out of the app, e.g. into another app beside it in split screen. */
    fun startDrag(id: String): Boolean {
        val item = ready(id) ?: return false
        val uri = item.uri
        val clip = ClipData(item.name, arrayOf(item.mime), ClipData.Item(uri))
        val view = host.activity.window.decorView
        return view.startDragAndDrop(
            clip, LabelShadow(item.name, host.activity.resources.displayMetrics.density), null,
            View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ,
        )
    }

    private val previews = Previews(host.activity)
    private fun seen(id: String): Seen? = items[id]?.takeIf { it.status == "done" }?.let { Seen(it.file.name, it.mime, it.file, null) }
        ?: files.of(id)?.takeIf { it.isFile }?.let { Seen(it.name, mimeOf(it.name), it, null) }
        ?: others[id]?.let { Seen(it.name, typeOf(it), null, it.uri) }

    /**
     * A preview of a finished picture, video, song or PDF: [px] on its longer side, or with [big] the
     * picture itself at [px] wide. Null when it has none; throws when it should be tried again. Slow.
     */
    fun preview(id: String, px: Int, big: Boolean): Bitmap? = seen(id)?.let { if (big) previews.big(it, px) else previews.small(it, px) }

    /** What there is to say about a file beyond its name and size, as it's shown: a name for each fact, and the fact. Slow. */
    fun facts(id: String): List<Pair<String, String>> = seen(id)?.let { FileFacts(host.activity).read(it) }.orEmpty()

    /** How many bytes a picture is once it's made smaller for a page, as [PageDrop] does it. Null when it goes as it is. Slow. */
    fun lighter(id: String, jpg: Boolean, quality: Int): Long? = seen(id)?.let { f ->
        runCatching { UploadPicture.make(read(id).use { it.readBytes() }, f.mime, shrink = true, jpg = jpg, quality = quality) }.getOrNull()?.bytes?.size?.toLong()
    }

    /** Adds up a folder on the phone, by its address. Null when it can't be read or [go] said to stop. Slow. */
    fun measure(folder: String, go: (FileWork.Load) -> Boolean): FileWork.Load? = files.of(folder)?.takeIf { it.isDirectory }?.let { runCatching { FileWork.measure(it, go) }.getOrNull() }

    /** The pictures in a folder on the phone, by its address, with [deep] also those in the folders inside it. Slow. */
    fun pictures(folder: String, deep: Boolean): List<Map<String, Any?>> =
        files.of(folder)?.let { d -> FileWork.every(d, deep) { mimeOf(it.name).startsWith("image/") } }.orEmpty().map(::shown)

    /** Something only the same file has, or null when it can't be read. Reads all of it. */
    fun print(id: String): String? = runCatching {
        val f = seen(id) ?: return null
        val sum = java.security.MessageDigest.getInstance("SHA-256")
        (if (f.file != null) f.file.inputStream() else host.activity.contentResolver.openInputStream(f.uri))!!.use { s ->
            val some = ByteArray(1 shl 16)
            while (true) { val n = s.read(some); if (n < 0) break; sum.update(some, 0, n) }
        }
        java.util.Base64.getEncoder().encodeToString(sum.digest())
    }.getOrNull()

    /** How a picture looks, to find others like it. Slow. */
    fun look(id: String, px: Int): com.zr.securify.data.Copies.Look? = runCatching {
        val f = seen(id) ?: return null
        val (w, h) = previews.sizeOf(f) ?: return null
        val b = previews.small(f, px)?.let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it } ?: return null
        val all = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        com.zr.securify.data.Copies.lookOf(all, b.width, b.height, w, h)
    }.getOrNull()

    /** Width over height of a picture, or null. Slow. */
    fun shape(id: String): Float? = runCatching { seen(id)?.let(previews::shape) }.getOrNull()

    /** A preview as bytes, for the viewer. */
    fun thumbnail(id: String, sizePx: Int, done: (ByteArray?) -> Unit) = thumbs.execute {
        val bytes = runCatching {
            preview(id, sizePx.coerceIn(64, 1024), false)?.let { b -> ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray() }
        }.getOrNull()
        main.post { done(bytes) }
    }

    fun dispose() {
        items.values.forEach { if (it.status == "running") it.cancelled = true }
        pool.shutdown()
        parts.shutdown()
        thumbs.shutdown()
    }
}

/** A small pill with the file name, shown under the finger while dragging. */
private class LabelShadow(label: String, private val density: Float) : View.DragShadowBuilder() {
    private val text = if (label.length > 28) label.take(25) + "..." else label
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 14 * density }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E63D7BFF") }
    private val width = (textPaint.measureText(text) + 32 * density).toInt()
    private val height = (40 * density).toInt()

    override fun onProvideShadowMetrics(size: Point, touch: Point) {
        size.set(width, height)
        touch.set(width / 2, height / 2)
    }

    override fun onDrawShadow(canvas: Canvas) {
        val r = height / 2f
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), r, r, bgPaint)
        canvas.drawText(text, 16 * density, height / 2f - (textPaint.ascent() + textPaint.descent()) / 2, textPaint)
    }
}
