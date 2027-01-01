package com.zr.securify.web

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Size
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A file to look at: the app's own [file], or an [uri] when there's no path to it. */
class Seen(val name: String, val mime: String, val file: File?, private val at: Uri?) { val uri: Uri get() = at!! }

/**
 * Draws the previews of files: the picture itself, a frame of a video, a song's cover, a PDF's first
 * page. Slow, so never used on the main thread. Null means there is nothing to show; anything that went
 * wrong is thrown, as it may work the next time.
 */
class Previews(private val context: Context) {
    /** Fits the longer side into [px]. */
    fun small(f: Seen, px: Int): Bitmap? = make(f, px, big = false)

    /**
     * [width] pixels wide, from the file itself and not from a stored thumbnail, so it's as sharp as the
     * picture is. Very long pictures are cut to the part [ShapeOf] shows.
     */
    fun big(f: Seen, width: Int): Bitmap? = make(f, width, big = true)

    private fun make(f: Seen, px: Int, big: Boolean): Bitmap? {
        val size = Size(px, px)
        val mime = f.mime
        return when {
            mime.startsWith("image/") -> (if (big) null else ready(f, size)) ?: try { picture(f, px, big) } catch (_: IOException) { plain(f, px, big) }
            mime.startsWith("video/") -> (if (big) null else ready(f, size)) ?: frame(f, px)
            // Most sound files have no cover, which isn't a fault.
            mime.startsWith("audio/") -> ready(f, size)
            mime.contains("pdf") || f.name.endsWith(".pdf", true) -> page(f, px, big)
            else -> null
        }
    }

    /** What Android makes or has kept. It gives up on some files that can be read all the same, so null isn't the end. */
    private fun ready(f: Seen, size: Size): Bitmap? = try {
        when {
            f.file == null -> context.contentResolver.loadThumbnail(f.uri, size, null)
            f.mime.startsWith("image/") -> ThumbnailUtils.createImageThumbnail(f.file, size, null)
            f.mime.startsWith("video/") -> ThumbnailUtils.createVideoThumbnail(f.file, size, null)
            else -> ThumbnailUtils.createAudioThumbnail(f.file, size, null)
        }
    } catch (_: Exception) { null }

    private fun picture(f: Seen, px: Int, big: Boolean): Bitmap {
        val source = if (f.file != null) ImageDecoder.createSource(f.file) else ImageDecoder.createSource(context.contentResolver, f.uri)
        return ImageDecoder.decodeBitmap(source) { d, info, _ ->
            val w = info.size.width
            val h = info.size.height
            // Never bigger than it is: stretching adds nothing.
            val k = min(1f, px / (if (big) w else max(w, h)).toFloat())
            val tw = max(1, (w * k).roundToInt())
            val th = max(1, (h * k).roundToInt())
            d.setTargetSize(tw, th)
            // Drawn into drag shadows and pictures too, which need one in normal memory.
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            if (big) {
                val most = max(1, (tw / ShapeOf.TALLEST).roundToInt())
                if (th > most) ((th - most) / 2).let { d.setCrop(Rect(0, it, tw, it + most)) }
            }
        }
    }

    /** The older reader, which still shows what it can of a damaged or cut-off file. */
    private fun plain(f: Seen, px: Int, big: Boolean): Bitmap {
        fun open() = (if (f.file != null) f.file.inputStream() else context.contentResolver.openInputStream(f.uri)) ?: throw IOException("no file")
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, o) }
        val turn = turnOf(::open)
        val wide = if (turn % 180 == 0) o.outWidth else o.outHeight
        val side = if (big) wide else max(o.outWidth, o.outHeight)
        if (side <= 0) throw IOException("not a picture")
        o.inJustDecodeBounds = false
        // Half as big as often as that still leaves enough, then the exact size below.
        o.inSampleSize = 1
        while (side / (o.inSampleSize * 2) >= px) o.inSampleSize *= 2
        val read = open().use { BitmapFactory.decodeStream(it, null, o) } ?: throw IOException("not a picture")
        val rw = if (turn % 180 == 0) read.width else read.height
        val rh = if (turn % 180 == 0) read.height else read.width
        val k = min(1f, px / (if (big) rw else max(rw, rh)).toFloat())
        val m = Matrix().apply { postRotate(turn.toFloat()); postScale(k, k) }
        val whole = if (m.isIdentity) read else Bitmap.createBitmap(read, 0, 0, read.width, read.height, m, true)
        val most = max(1, (whole.width / ShapeOf.TALLEST).roundToInt())
        return if (big && whole.height > most) Bitmap.createBitmap(whole, 0, (whole.height - most) / 2, whole.width, most) else whole
    }

    /** Phones store photos lying down with a note of how far to turn them. */
    private fun turnOf(open: () -> InputStream): Int = runCatching {
        when (open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }) { 3, 4 -> 180; 5, 6 -> 90; 7, 8 -> 270; else -> 0 }
    }.getOrDefault(0)

    private fun frame(f: Seen, px: Int): Bitmap {
        val r = MediaMetadataRetriever()
        try {
            if (f.file != null) r.setDataSource(f.file.path) else r.setDataSource(context, f.uri)
            return r.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, px, px) ?: throw IOException("no frame")
        } finally { r.release() }
    }

    private fun page(f: Seen, px: Int, big: Boolean): Bitmap {
        val fd = (if (f.file != null) ParcelFileDescriptor.open(f.file, ParcelFileDescriptor.MODE_READ_ONLY) else context.contentResolver.openFileDescriptor(f.uri, "r"))
            ?: throw IOException("no file")
        fd.use {
            PdfRenderer(it).use { renderer ->
                renderer.openPage(0).use { page ->
                    val scale = px.toFloat() / (if (big) page.width else max(page.width, page.height))
                    val w = max(1, (page.width * scale).roundToInt())
                    // A very long page shows its top.
                    val h = (page.height * scale).roundToInt().coerceIn(1, max(1, (w / ShapeOf.TALLEST).roundToInt().coerceAtLeast(px)))
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, Matrix().apply { setScale(scale, scale) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return bmp
                }
            }
        }
    }

    /** Width over height of a picture, read from its first bytes, or null. */
    fun shape(f: Seen): Float? = if (!f.mime.startsWith("image/")) null else sizeOf(f)?.let { (w, h) -> w / h.toFloat() }

    /** How many pixels wide and high a picture shows, or null. */
    fun sizeOf(f: Seen): Pair<Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        fun open() = (if (f.file != null) f.file.inputStream() else context.contentResolver.openInputStream(f.uri)) ?: throw IOException("no file")
        val plain = runCatching {
            open().use { BitmapFactory.decodeStream(it, null, o) }
            if (o.outWidth <= 0 || o.outHeight <= 0) null
            else if (turnOf(::open) % 180 == 0) o.outWidth to o.outHeight else o.outHeight to o.outWidth
        }.getOrNull()
        if (plain != null) return plain
        // AVIF, which the older reader doesn't know. The newer one only says how big it is while it reads it, as small as can be.
        var size: Pair<Int, Int>? = null
        runCatching {
            val source = if (f.file != null) ImageDecoder.createSource(f.file) else ImageDecoder.createSource(context.contentResolver, f.uri)
            ImageDecoder.decodeBitmap(source) { d, info, _ -> size = info.size.width to info.size.height; d.setTargetSampleSize(16); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE }.recycle()
        }
        return size?.takeIf { it.first > 0 && it.second > 0 }
    }
}

/** How tall or wide a big preview gets. */
object ShapeOf {
    /** Width over height of the tallest one, so a long screenshot doesn't fill several screens. */
    const val TALLEST = 0.5f
    const val WIDEST = 3f
    fun shown(shape: Float) = shape.coerceIn(TALLEST, WIDEST)
}
