package com.zr.securify.web

import android.content.ClipData
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Base64
import android.util.Size
import android.view.View
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.content.FileProvider
import com.zr.securify.net.LocalProxy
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
    private class Item(
        val id: String,
        val file: File,
        var mime: String,
        var url: String,
        var total: Long,
        var received: Long,
        var status: String,
    ) {
        @Volatile var cancelled = false
        var phoneCopy = false
        fun toMap(): Map<String, Any?> = mapOf(
            "id" to id, "name" to file.name, "mime" to mime, "url" to url,
            "total" to total, "received" to received, "status" to status,
            "time" to (file.lastModified().takeIf { it > 0 } ?: System.currentTimeMillis()),
            "phone" to phoneCopy,
            "path" to file.absolutePath,
        )
    }

    private val items = ConcurrentHashMap<String, Item>()
    private val pool = Executors.newFixedThreadPool(3)
    private val thumbs = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val dir = File(host.activity.filesDir, "downloads").apply { mkdirs() }

    init {
        // Files from earlier runs.
        dir.listFiles()?.forEach { f ->
            if (f.isFile && !f.name.endsWith(".part")) {
                items[f.name] = Item(f.name, f, mimeOf(f.name), "", f.length(), f.length(), "done")
            } else if (f.name.endsWith(".part")) {
                f.delete()
            }
        }
    }

    fun list(): List<Map<String, Any?>> = items.values.sortedByDescending { it.file.lastModified() }.map { it.toMap() }

    fun start(tabId: String, url: String, userAgent: String?, disposition: String?, mime: String?, length: Long, cookie: String?) {
        if (url.startsWith("blob:")) {
            host.emit(tabId, "downloadFailed", mapOf("reason" to "blob"))
            return
        }
        val guessed = URLUtil.guessFileName(url, disposition, mime)
        val file = uniqueFile(guessed)
        val item = Item(file.name, file, mime ?: mimeOf(file.name), url, length, 0, "running")
        items[item.id] = item
        emit(item)
        // Same Tor circuits as the tab the download came from.
        val key = host.tabs[tabId]?.proxyKey ?: TabHolder.SHARED_KEY
        pool.execute {
            LocalProxy.loginName.set(key)
            try { run(item, userAgent, cookie) } finally { LocalProxy.loginName.remove() }
        }
    }

    private fun run(item: Item, userAgent: String?, cookie: String?) {
        val part = File(item.file.path + ".part")
        try {
            if (item.url.startsWith("data:")) {
                val comma = item.url.indexOf(',')
                val meta = item.url.substring(5, comma)
                val body = item.url.substring(comma + 1)
                val bytes = if (meta.endsWith(";base64")) Base64.decode(body, Base64.DEFAULT)
                else Uri.decode(body).toByteArray()
                part.writeBytes(bytes)
                item.total = bytes.size.toLong()
                item.received = item.total
            } else {
                var url = URL(item.url)
                var conn: HttpURLConnection
                var hops = 0
                while (true) {
                    val proxy = if (LocalProxy.port > 0) Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", LocalProxy.port)) else Proxy.NO_PROXY
                    conn = url.openConnection(proxy) as HttpURLConnection
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = 30_000
                    conn.readTimeout = 60_000
                    userAgent?.let { conn.setRequestProperty("User-Agent", it) }
                    cookie?.let { conn.setRequestProperty("Cookie", it) }
                    val code = conn.responseCode
                    if (code in 300..399 && hops < 8) {
                        val loc = conn.getHeaderField("Location") ?: break
                        url = URL(url, loc)
                        conn.disconnect()
                        hops++
                        continue
                    }
                    if (code >= 400) throw java.io.IOException("HTTP $code")
                    break
                }
                if (item.total <= 0) item.total = conn.contentLengthLong
                conn.contentType?.substringBefore(';')?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                    ?.let { item.mime = it }
                var lastEmit = 0L
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            if (item.cancelled) throw java.io.IOException("cancelled")
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            item.received += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit > 400) {
                                lastEmit = now
                                emit(item)
                            }
                        }
                    }
                }
                conn.disconnect()
            }
            if (!part.renameTo(item.file)) throw java.io.IOException("could not save")
            item.status = "done"
            if (Prefs.saveToPhone) item.phoneCopy = copyToPhone(item)
        } catch (e: Exception) {
            part.delete()
            if (!item.cancelled) com.zr.securify.Diag.error("download", "Download of ${item.file.name} failed", e)
            item.status = if (item.cancelled) "cancelled" else "failed"
            if (item.cancelled) items.remove(item.id)
        }
        emit(item)
    }

    /** Copies a finished download to the phone's Download/secur-ify folder. */
    private fun copyToPhone(item: Item): Boolean {
        val resolver = host.activity.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, item.file.name)
            put(MediaStore.Downloads.MIME_TYPE, item.mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/secur-ify")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = try {
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        } catch (e: Exception) {
            null
        } ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { out -> item.file.inputStream().use { it.copyTo(out) } }
                ?: throw java.io.IOException("no stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            true
        } catch (e: Exception) {
            com.zr.securify.Diag.error("download", "Copy of ${item.file.name} to the phone failed", e)
            try { resolver.delete(uri, null, null) } catch (_: Exception) {}
            false
        }
    }

    private fun emit(item: Item) {
        val data = item.toMap()
        main.post { host.emitGlobal("download", data) }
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
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"

    /** A content address a page can read, for a finished download. */
    fun contentUri(id: String): Uri? = items[id]?.takeIf { it.status == "done" }?.let { uriOf(it) }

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
            val item = Item(file.name, file, mime ?: mimeOf(file.name), "", file.length(), file.length(), "done")
            items[item.id] = item
            emit(item)
            item.file.name
        } catch (e: Exception) {
            file.delete()
            null
        }
    }

    fun open(id: String) {
        val item = items[id]?.takeIf { it.status == "done" } ?: return
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uriOf(item), item.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            host.activity.startActivity(Intent.createChooser(intent, item.file.name))
        } catch (e: Exception) {
            host.emitGlobal("toast", mapOf("text" to "No app can open this file"))
        }
    }

    fun share(id: String) {
        val item = items[id]?.takeIf { it.status == "done" } ?: return
        val intent = Intent(Intent.ACTION_SEND).setType(item.mime)
            .putExtra(Intent.EXTRA_STREAM, uriOf(item))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        host.activity.startActivity(Intent.createChooser(intent, item.file.name))
    }

    fun delete(id: String) {
        val item = items.remove(id) ?: return
        item.cancelled = true
        item.file.delete()
    }

    fun cancel(id: String) {
        items[id]?.cancelled = true
    }

    /** Drags a finished file out of the app, e.g. into another app beside it in split screen. */
    fun startDrag(id: String): Boolean {
        val item = items[id]?.takeIf { it.status == "done" } ?: return false
        val uri = uriOf(item)
        val clip = ClipData(item.file.name, arrayOf(item.mime), ClipData.Item(uri))
        val view = host.activity.window.decorView
        return view.startDragAndDrop(
            clip, LabelShadow(item.file.name, host.activity.resources.displayMetrics.density), null,
            View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ,
        )
    }

    /** A small preview of a finished picture, video, song cover or PDF, or null. */
    fun thumbnail(id: String, sizePx: Int, done: (ByteArray?) -> Unit) {
        val item = items[id]?.takeIf { it.status == "done" }
        if (item == null) {
            done(null)
            return
        }
        thumbs.execute {
            val bytes = try {
                makeThumbnail(item, sizePx.coerceIn(64, 1024))
            } catch (e: Throwable) {
                null
            }
            main.post { done(bytes) }
        }
    }

    private fun makeThumbnail(item: Item, px: Int): ByteArray? {
        val size = Size(px, px)
        val mime = item.mime
        val bmp: Bitmap = when {
            mime.startsWith("image/") -> ThumbnailUtils.createImageThumbnail(item.file, size, null)
            mime.startsWith("video/") -> ThumbnailUtils.createVideoThumbnail(item.file, size, null)
            mime.startsWith("audio/") -> ThumbnailUtils.createAudioThumbnail(item.file, size, null)
            mime == "application/pdf" || item.file.name.endsWith(".pdf", true) -> pdfThumbnail(item.file, px)
            else -> return null
        }
        return ByteArrayOutputStream().use { out ->
            bmp.compress(if (bmp.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 85, out)
            bmp.recycle()
            out.toByteArray()
        }
    }

    private fun pdfThumbnail(file: File, px: Int): Bitmap {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                renderer.openPage(0).use { page ->
                    val scale = px.toFloat() / maxOf(page.width, page.height)
                    val bmp = Bitmap.createBitmap(
                        maxOf(1, (page.width * scale).toInt()), maxOf(1, (page.height * scale).toInt()),
                        Bitmap.Config.ARGB_8888,
                    )
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return bmp
                }
            }
        }
    }

    fun dispose() {
        items.values.forEach { if (it.status == "running") it.cancelled = true }
        pool.shutdown()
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
