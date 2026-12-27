package com.zr.securify.web

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import com.zr.securify.Diag
import com.zr.securify.data.FolderPath
import java.io.File
import java.io.InputStream

/**
 * The folder on the phone that downloads are saved in, with the folders inside it. Paths are as in
 * [FolderPath]. Everything here touches the disk, so it's never used on the main thread.
 */
sealed class PhoneFolder(protected val context: Context) {
    class Entry(val folder: String, val name: String, val size: Long, val time: Long, val mime: String, val uri: Uri)
    class Listing(val files: List<Entry>, val folders: List<String>)

    protected val resolver get() = context.contentResolver

    /** What to call it, like "Download/secur-ify". */
    abstract val label: String
    /** For the phone's own Files app. */
    abstract val shown: Uri
    /** Where it really is, when that's known. The panel's phone side can come to it that way too. */
    abstract val home: File?

    abstract fun list(): Listing
    /** Saves a file and answers with the name it got, or null when it couldn't. */
    abstract fun save(folder: String, name: String, mime: String, open: () -> InputStream): String?
    /** Moves and renames a file. Answers with the name it got, or null when it isn't there or couldn't be moved. */
    abstract fun move(folder: String, name: String, toFolder: String, toName: String): String?
    abstract fun delete(folder: String, name: String): Boolean
    protected abstract fun at(folder: String, name: String): Uri?
    /** Puts something else in a file that's there. False when it isn't there or can't be written. */
    fun rewrite(folder: String, name: String, open: () -> InputStream): Boolean = tried("Changing a file", false) {
        val uri = at(folder, name) ?: return@tried false
        // Cut off first: a shorter file would keep the end of the longer one.
        (resolver.openOutputStream(uri, "wt") ?: error("no stream")).use { out -> open().use { it.copyTo(out) } }
        true
    }
    abstract fun makeFolder(path: String): Boolean
    abstract fun moveFolder(from: String, to: String): Boolean
    abstract fun deleteFolder(path: String): Boolean

    /** Runs [what], or logs why it failed. Never names the file: names say what was downloaded. */
    protected fun <T> tried(doing: String, none: T, what: () -> T): T = try { what() } catch (e: Exception) {
        Diag.error("download", "$doing in the downloads folder failed", e)
        none
    }

    companion object {
        private const val PREFS = "download_place"
        const val USUAL = "Download/secur-ify"
        private const val DOCS = "com.android.externalstorage.documents"
        private const val BOTH = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        /** [USUAL] as an address, for the folder picker to start at and the Files app to open. */
        val usual: Uri get() = DocumentsContract.buildDocumentUri(DOCS, "primary:$USUAL")

        /** Where downloads go now. Kept out of the backup, since another phone doesn't have the folder. */
        fun now(context: Context): PhoneFolder {
            val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("tree", null) ?: return SavedByApp(context)
            return Picked(context, Uri.parse(saved))
        }

        /** Saves in [tree] from now on, or in the usual place when it's null. */
        fun set(context: Context, tree: Uri?) {
            val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val before = sp.getString("tree", null)
            // Asked for first: without it the folder would be out of reach after a restart.
            if (tree != null) context.contentResolver.takePersistableUriPermission(tree, BOTH)
            sp.edit().putString("tree", tree?.toString()).apply()
            if (before != null && before != tree?.toString()) runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(before), BOTH) }
        }
    }

    /** Whether [other] is the same folder on the phone, reached another way. */
    fun same(other: PhoneFolder) = label == other.label
}

/**
 * Download/secur-ify, through Android's own list of files. Needs no permission, but Android then only
 * shows an app what it saved itself.
 */
class SavedByApp(context: Context) : PhoneFolder(context) {
    override val label = USUAL
    override val shown get() = usual
    override val home get() = root
    private val all = MediaStore.Downloads.EXTERNAL_CONTENT_URI
    @Suppress("DEPRECATION")
    private val root get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "secur-ify")
    private fun relative(folder: String) = FolderPath.join(USUAL, folder).trimEnd('/') + "/"
    private fun folderOf(relative: String) = relative.trim('/').removePrefix(USUAL).trim('/')

    override fun list(): Listing = tried("Looking", Listing(emptyList(), emptyList())) {
        val files = ArrayList<Entry>()
        resolver.query(
            all, arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME, MediaStore.Downloads.RELATIVE_PATH, MediaStore.Downloads.SIZE, MediaStore.Downloads.DATE_MODIFIED, MediaStore.Downloads.MIME_TYPE),
            "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?", arrayOf("$USUAL/%"), null,
        )?.use { c ->
            while (c.moveToNext()) {
                val mime = c.getString(5)
                // Folders are in the list too, without a type.
                if (mime == null && c.getLong(3) == 0L) continue
                files += Entry(folderOf(c.getString(2)), c.getString(1) ?: continue, c.getLong(3), c.getLong(4) * 1000, mime.orEmpty(), ContentUris.withAppendedId(all, c.getLong(0)))
            }
        }
        val folders = if (Build.VERSION.SDK_INT >= 30) root.walkTopDown().maxDepth(8).filter { it.isDirectory && it != root }.map { it.relativeTo(root).path }.toList() else emptyList()
        Listing(files, folders)
    }

    private fun find(folder: String, name: String): Uri? =
        resolver.query(all, arrayOf(MediaStore.Downloads._ID), "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?", arrayOf(name, relative(folder)), null)
            ?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(all, c.getLong(0)) else null }

    override fun at(folder: String, name: String) = find(folder, name)

    private fun nameOf(uri: Uri): String? =
        resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }

    override fun save(folder: String, name: String, mime: String, open: () -> InputStream): String? {
        val uri = tried("Saving", null) {
            resolver.insert(all, ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, relative(folder).trimEnd('/'))
                put(MediaStore.Downloads.IS_PENDING, 1)
            })
        } ?: return null
        return tried("Saving", null) {
            try {
                (resolver.openOutputStream(uri) ?: error("no stream")).use { out -> open().use { it.copyTo(out) } }
                resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                runCatching { nameOf(uri) }.getOrNull() ?: name
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        }
    }

    override fun move(folder: String, name: String, toFolder: String, toName: String): String? = tried("Moving", null) {
        val uri = find(folder, name) ?: return@tried null
        val n = resolver.update(uri, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, toName)
            put(MediaStore.Downloads.RELATIVE_PATH, relative(toFolder).trimEnd('/'))
        }, null, null)
        if (n > 0) nameOf(uri) ?: toName else null
    }

    override fun delete(folder: String, name: String) = tried("Deleting", false) { find(folder, name)?.let { resolver.delete(it, null, null) > 0 } == true }
    // Android 10 keeps apps from making folders here; they come with the first file moved in.
    override fun makeFolder(path: String) = Build.VERSION.SDK_INT >= 30 && tried("Making a folder", false) { File(root, path).let { it.isDirectory || it.mkdirs() } }

    override fun moveFolder(from: String, to: String): Boolean {
        makeFolder(to)
        val here = list()
        for (f in here.folders.filter { it.startsWith("$from/") }) makeFolder(FolderPath.moved(f, from, to))
        var ok = true
        for (e in here.files) if (FolderPath.isInside(e.folder, from)) { if (move(e.folder, e.name, FolderPath.moved(e.folder, from, to), e.name) == null) ok = false }
        clear(from)
        return ok
    }

    override fun deleteFolder(path: String): Boolean {
        var ok = true
        for (e in list().files) if (FolderPath.isInside(e.folder, path)) { if (!tried("Deleting", false) { resolver.delete(e.uri, null, null) > 0 }) ok = false }
        clear(path)
        return ok
    }

    /** Takes away folders that are empty. One with somebody else's files in it stays. */
    private fun clear(path: String) { if (Build.VERSION.SDK_INT >= 30) runCatching { File(root, path).walkBottomUp().forEach { if (it.isDirectory) it.delete() } } }
}

/** A folder the person picked and allowed, so everything in it shows, whoever put it there. */
class Picked(context: Context, private val tree: Uri) : PhoneFolder(context) {
    private val rootId = DocumentsContract.getTreeDocumentId(tree)
    override val label: String get() {
        val path = rootId.substringAfter(':', "").trim('/')
        return when {
            rootId.startsWith("primary:") -> path.ifEmpty { "Phone storage" }
            tree.authority == "com.android.externalstorage.documents" -> if (path.isEmpty()) "Memory card" else "Memory card/$path"
            else -> runCatching { row(rootId)?.name }.getOrNull() ?: "Picked folder"
        }
    }
    override val shown: Uri get() = uri(rootId)
    override val home: File? get() {
        if (tree.authority != "com.android.externalstorage.documents" || ':' !in rootId) return null
        val card = rootId.substringBefore(':')
        return File(if (card == "primary") Environment.getExternalStorageDirectory() else File("/storage", card), rootId.substringAfter(':'))
    }

    private class Row(val id: String, val name: String, val mime: String, val size: Long, val time: Long) { val dir get() = mime == Document.MIME_TYPE_DIR }
    private val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
    private fun uri(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)
    private fun rows(at: Uri): List<Row> = resolver.query(at, columns, null, null, null)?.use { c ->
        buildList { while (c.moveToNext()) add(Row(c.getString(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getLong(3), c.getLong(4))) }
    }.orEmpty()
    private fun row(id: String) = rows(uri(id)).firstOrNull()
    private fun inside(id: String) = rows(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id))

    override fun list(): Listing = tried("Looking", Listing(emptyList(), emptyList())) {
        val files = ArrayList<Entry>()
        val folders = ArrayList<String>()
        val next = ArrayDeque(listOf(rootId to ""))
        while (next.isNotEmpty() && files.size < MOST) {
            val (id, path) = next.removeFirst()
            for (r in inside(id)) {
                // Files that start with a dot are the phone's own business, like half-saved ones.
                if (r.name.startsWith(".")) continue
                if (r.dir) { val p = FolderPath.join(path, r.name); folders += p; if (p.count { it == '/' } < 8) next += r.id to p }
                else files += Entry(path, r.name, r.size, r.time, r.mime, uri(r.id))
            }
        }
        Listing(files, folders)
    }

    /** The document at a path, or null. */
    private fun find(path: String): String? {
        var id = rootId
        for (part in path.split('/').filter { it.isNotEmpty() }) id = inside(id).firstOrNull { it.name == part }?.id ?: return null
        return id
    }

    override fun at(folder: String, name: String) = find(FolderPath.join(folder, name))?.let(::uri)

    private fun folder(path: String): String {
        var id = rootId
        for (part in path.split('/').filter { it.isNotEmpty() }) id = inside(id).firstOrNull { it.dir && it.name == part }?.id
            ?: DocumentsContract.getDocumentId(DocumentsContract.createDocument(resolver, uri(id), Document.MIME_TYPE_DIR, part) ?: error("no folder"))
        return id
    }

    override fun save(folder: String, name: String, mime: String, open: () -> InputStream): String? = tried("Saving", null) {
        val made = DocumentsContract.createDocument(resolver, uri(folder(folder)), mime.ifEmpty { "application/octet-stream" }, name) ?: return@tried null
        try {
            (resolver.openOutputStream(made) ?: error("no stream")).use { out -> open().use { it.copyTo(out) } }
            // It's saved by now, whether or not its name can be asked for.
            runCatching { rows(made).firstOrNull()?.name }.getOrNull() ?: name
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, made) }
            throw e
        }
    }

    private fun shift(from: String, to: String): String? {
        var id = find(from) ?: return null
        if (FolderPath.parent(from) != FolderPath.parent(to)) {
            val old = find(FolderPath.parent(from)) ?: return null
            id = DocumentsContract.getDocumentId(DocumentsContract.moveDocument(resolver, uri(id), uri(old), uri(folder(FolderPath.parent(to)))) ?: return null)
        }
        // Moving can give it another name when that one was taken.
        if (row(id)?.name != FolderPath.name(to)) DocumentsContract.renameDocument(resolver, uri(id), FolderPath.name(to))?.let { id = DocumentsContract.getDocumentId(it) }
        return row(id)?.name ?: FolderPath.name(to)
    }

    override fun move(folder: String, name: String, toFolder: String, toName: String) = tried("Moving", null) { shift(FolderPath.join(folder, name), FolderPath.join(toFolder, toName)) }
    override fun delete(folder: String, name: String) = tried("Deleting", false) { find(FolderPath.join(folder, name))?.let { DocumentsContract.deleteDocument(resolver, uri(it)) } == true }
    override fun makeFolder(path: String) = tried("Making a folder", false) { folder(path); true }
    override fun moveFolder(from: String, to: String) = tried("Moving a folder", false) { shift(from, to) != null }
    override fun deleteFolder(path: String) = path.isNotEmpty() && tried("Deleting a folder", false) { find(path)?.let { DocumentsContract.deleteDocument(resolver, uri(it)) } == true }

    private companion object { const val MOST = 5000 }
}
