package com.zr.securify.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.ExifInterface
import android.os.Build
import com.zr.securify.data.ColorMath
import com.zr.securify.data.Crop
import com.zr.securify.data.EditMath
import com.zr.securify.data.Fill
import com.zr.securify.data.Geometry
import com.zr.securify.data.PhotoEdit
import com.zr.securify.data.Tone
import com.zr.securify.data.effectiveVignette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A picture to edit: a [file], or [bytes] that are only in memory. */
class PhotoSource(val name: String, private val file: File? = null, private val bytes: ByteArray? = null) {
    fun open(): InputStream = file?.inputStream() ?: bytes!!.inputStream()
    fun forDecoder(): ImageDecoder.Source = if (file != null) ImageDecoder.createSource(file) else ImageDecoder.createSource(ByteBuffer.wrap(bytes!!))
    /** What it really is. Names on the web often say .jpg for something else. */
    val mime: String by lazy {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { open().use { BitmapFactory.decodeStream(it, null, o) } }
        o.outMimeType.orEmpty()
    }
}

/** The file type an edit is saved as: the picture's own when that can be written, or else JPEG. */
class PhotoFormat private constructor(val mime: String, val ext: String, private val format: Bitmap.CompressFormat, private val quality: Int) {
    val seeThrough get() = mime != "image/jpeg"
    fun write(bmp: Bitmap, to: File) = to.outputStream().use { check(bmp.compress(format, quality, it)) { "not written" } }

    companion object {
        @Suppress("DEPRECATION")
        fun of(mime: String) = when (mime) {
            "image/png" -> PhotoFormat(mime, "png", Bitmap.CompressFormat.PNG, 100)
            "image/webp" -> PhotoFormat(mime, "webp", if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 95)
            else -> PhotoFormat("image/jpeg", "jpg", Bitmap.CompressFormat.JPEG, 95)
        }
    }
}

/**
 * Draws a [PhotoEdit] with Android's canvas. The same code draws the small picture on screen and the
 * saved one at full size, so what you see is what you get.
 */
object PhotoDraw {
    class Decoded(val bitmap: Bitmap, val moves: Boolean)

    /** Reads [src] the right way up, as a bitmap that can be changed, no bigger than [maxLong] and [maxArea]. */
    suspend fun decode(src: PhotoSource, maxLong: Int = Int.MAX_VALUE, maxArea: Long = Long.MAX_VALUE): Decoded = withContext(Dispatchers.IO) {
        fun shrink(w: Int, h: Int) = min(1.0, min(maxLong.toDouble() / max(w, h), sqrt(maxArea.toDouble() / (w.toLong() * h))))
        var moves = false
        val bmp = try {
            ImageDecoder.decodeBitmap(src.forDecoder()) { dec, info, _ ->
                moves = info.isAnimated
                val w = info.size.width; val h = info.size.height; val k = shrink(w, h)
                if (k < 1.0) dec.setTargetSize(max(1, (w * k).roundToInt()), max(1, (h * k).roundToInt()))
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                dec.isMutableRequired = true
                dec.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            }
        } catch (e: OutOfMemoryError) {
            throw e
        } catch (e: Throwable) {
            // The older reader is less strict about pictures that are cut short.
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            src.open().use { BitmapFactory.decodeStream(it, null, o) }
            check(o.outWidth > 0) { "not a picture" }
            val k = shrink(o.outWidth, o.outHeight)
            var sample = 1
            while (sample * 2 * k <= 1.0) sample *= 2
            val b = Upright.decode({ src.open() }) { src.open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } } ?: error("not a picture")
            val left = shrink(b.width, b.height)
            if (left < 1.0) Bitmap.createScaledBitmap(b, max(1, (b.width * left).roundToInt()), max(1, (b.height * left).roundToInt()), true) else b
        }
        Decoded(if (bmp.config == Bitmap.Config.ARGB_8888 && bmp.isMutable) bmp else bmp.copy(Bitmap.Config.ARGB_8888, true), moves)
    }

    /** How many pixels a saved picture can have without the phone running out of memory. */
    private fun saveArea() = (Runtime.getRuntime().maxMemory() / 14).coerceIn(24_000_000L, 64_000_000L)

    /** Applies the colour work of [tone] to [bmp], a band of rows at a time so a big picture needs no second copy. */
    fun develop(bmp: Bitmap, tone: Tone) {
        if (tone == Tone()) return
        val w = bmp.width; val h = bmp.height; val band = 256
        var before: IntArray? = null
        var y0 = 0
        while (y0 < h) {
            val y1 = min(h, y0 + band)
            // One more row above and below, since sharpening looks at the neighbours.
            val top = if (y0 > 0) 1 else 0
            val bottom = if (y1 < h) 1 else 0
            val rows = (y1 - y0) + top + bottom
            val buf = IntArray(w * rows)
            before?.copyInto(buf)
            bmp.getPixels(buf, top * w, w, 0, y0, w, (y1 - y0) + bottom)
            // The last row as it was, for the next band.
            before = buf.copyOfRange((top + y1 - y0 - 1) * w, (top + y1 - y0) * w)
            ColorMath.apply(buf, w, rows, tone)
            bmp.setPixels(buf, top * w, w, 0, y0, w, y1 - y0)
            y0 = y1
        }
    }

    /** A tiny copy, for the blurred fill around a picture in perspective. */
    fun blurSeed(bmp: Bitmap): Bitmap {
        val k = 24f / max(bmp.width, bmp.height)
        fun to(b: Bitmap, k: Float) = Bitmap.createScaledBitmap(b, max(1, (bmp.width * k).roundToInt()), max(1, (bmp.height * k).roundToInt()), true)
        return to(to(bmp, k * 2), k)
    }

    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private fun matrix(values: FloatArray) = Matrix().apply { setValues(values) }

    /** Draws [bmp] on the canvas area (0,0)-(cw,ch) with [g]'s turns, flips and perspective, and fills the corners that leaves empty. */
    fun geometry(c: Canvas, bmp: Bitmap, g: Geometry, blur: Bitmap?) {
        val (cwI, chI) = g.canvasSize(bmp.width, bmp.height)
        val cw = cwI.toFloat(); val ch = chI.toFloat()
        val m = matrix(EditMath.full(g, bmp.width.toFloat(), bmp.height.toFloat()))
        if (g.hasPerspective) when (g.fill) {
            Fill.Mirror, Fill.Stretch -> {
                val mode = if (g.fill == Fill.Mirror) Shader.TileMode.MIRROR else Shader.TileMode.CLAMP
                val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
                p.shader = BitmapShader(bmp, mode, mode).also { it.setLocalMatrix(m) }
                c.drawRect(0f, 0f, cw, ch, p)
                return
            }
            Fill.Blur -> if (blur != null) {
                val o = matrix(EditMath.orientation(g, blur.width.toFloat(), blur.height.toFloat()))
                val (bw, bh) = g.canvasSize(blur.width, blur.height)
                // A little larger than the canvas, so its soft edge never shows.
                val k = max(cw / bw, ch / bh) * 1.12f
                o.postScale(k, k)
                o.postTranslate((cw - bw * k) / 2f, (ch - bh * k) / 2f)
                c.drawBitmap(blur, o, smooth)
                c.drawRect(0f, 0f, cw, ch, Paint().apply { color = Color.argb(40, 0, 0, 0) })
            }
            Fill.White -> c.drawRect(0f, 0f, cw, ch, Paint().apply { color = Color.WHITE })
            Fill.Black -> c.drawRect(0f, 0f, cw, ch, Paint().apply { color = Color.BLACK })
            // The crop leaves the empty corners out.
            Fill.Crop -> {}
        }
        c.drawBitmap(bmp, m, smooth)
    }

    /** Darkens (or lightens) the edges of [crop], only where there's a picture. */
    private fun vignette(c: Canvas, tone: Tone, cw: Float, ch: Float, crop: Crop) {
        val v = effectiveVignette(tone)
        val left = crop.l * cw; val top = crop.t * ch; val w = crop.w * cw; val h = crop.h * ch
        if (v == 0f || w <= 0f || h <= 0f) return
        val edge = if (v > 0f) Color.argb((v.coerceAtMost(1f) * 215).roundToInt(), 0, 0, 0) else Color.argb((-v * 180).roundToInt(), 255, 255, 255)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { blendMode = BlendMode.SRC_ATOP }
        val clear = edge and 0x00FFFFFF
        p.shader = RadialGradient(left + w / 2, top + h / 2, hypot(w, h) / 2f, intArrayOf(clear, clear, edge), floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(left, top, left + w, top + h, p)
    }

    /** The whole edit of [toned], a picture that already has its colours, on a canvas that isn't cropped. */
    fun draw(c: Canvas, toned: Bitmap, edit: PhotoEdit, blur: Bitmap?) {
        val g = edit.geometry
        val (cwI, chI) = g.canvasSize(toned.width, toned.height)
        val cw = cwI.toFloat(); val ch = chI.toFloat()
        // On its own layer, a see-through picture keeps what's behind it out of the vignette.
        val layer = toned.hasAlpha() && effectiveVignette(edit.tone) != 0f
        if (layer) c.saveLayer(0f, 0f, cw, ch, null)
        geometry(c, toned, g, blur)
        vignette(c, edit.tone, cw, ch, EditMath.effectiveCrop(g, cw, ch))
        if (layer) c.restore()
    }

    /** The finished picture at full size, cropped. */
    suspend fun export(src: PhotoSource, edit: PhotoEdit, format: PhotoFormat): Bitmap {
        val full = decode(src, maxArea = saveArea()).bitmap
        return withContext(Dispatchers.Default) {
            develop(full, edit.tone)
            val g = edit.geometry
            val blur = if (g.fill == Fill.Blur && g.hasPerspective) blurSeed(full) else null
            val (cwI, chI) = g.canvasSize(full.width, full.height)
            val crop = EditMath.effectiveCrop(g, cwI.toFloat(), chI.toFloat())
            val (w, h) = EditMath.outputSize(g, full.width, full.height)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            // JPEG has no see-through parts, and they would turn black.
            if (!format.seeThrough) c.drawColor(Color.WHITE)
            c.translate(-(crop.l * cwI).roundToInt().toFloat(), -(crop.t * chI).roundToInt().toFloat())
            draw(c, full, edit, blur)
            full.recycle()
            out
        }
    }

    // Spelled out, so every one works on every Android version.
    private val details = listOf(
        "DateTime", "DateTimeOriginal", "DateTimeDigitized", "OffsetTime", "OffsetTimeOriginal", "OffsetTimeDigitized", "SubSecTime", "SubSecTimeOriginal",
        "Make", "Model", "FNumber", "ExposureTime", "FocalLength", "FocalLengthIn35mmFilm", "Flash", "WhiteBalance", "LensMake", "LensModel", "ISOSpeedRatings",
        "GPSLatitude", "GPSLatitudeRef", "GPSLongitude", "GPSLongitudeRef", "GPSAltitude", "GPSAltitudeRef", "GPSTimeStamp", "GPSDateStamp",
    )

    /** Writes [bmp] to [to]. A JPEG keeps the date, camera and place the original had. */
    suspend fun write(src: PhotoSource, bmp: Bitmap, format: PhotoFormat, to: File) = withContext(Dispatchers.IO) {
        format.write(bmp, to)
        // The picture is fine without them.
        if (format.mime == "image/jpeg") runCatching {
            val from = src.open().use { ExifInterface(it) }
            val had = details.mapNotNull { t -> from.getAttribute(t)?.let { t to it } }
            if (had.isNotEmpty()) ExifInterface(to.path).apply { had.forEach { (t, v) -> setAttribute(t, v) }; setAttribute("Orientation", "1"); saveAttributes() }
        }
    }
}
