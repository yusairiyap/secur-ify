package com.zr.securify.web

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/** WebP pictures on their way to a page as JPG, since many sites don't take WebP. */
object WebpToJpg {
    /** How much of a file [isWebp] and [moves] need to see. */
    const val HEAD = 32
    private const val LONGEST = 8192

    /** By what's in the file: its name and type are often wrong. */
    fun isWebp(head: ByteArray): Boolean = has(head, 0, "RIFF") && has(head, 8, "WEBP")

    /** Whether it's a moving picture. As a JPG only its first frame would be left. */
    fun moves(head: ByteArray): Boolean = isWebp(head) && has(head, 12, "VP8X") && head.size > 20 && head[20].toInt() and 0x02 != 0

    private fun has(b: ByteArray, at: Int, word: String) = b.size >= at + word.length && word.indices.all { b[at + it] == word[it].code.toByte() }

    /** The name of the JPG made from [name]. */
    fun nameOf(name: String): String = (if (name.endsWith(".webp", true)) name.dropLast(5) else name.substringBeforeLast('.')).ifEmpty { "picture" } + ".jpg"

    /** The same picture as a JPG, or null when it should go as it is. */
    fun make(webp: ByteArray): ByteArray? {
        if (!isWebp(webp) || moves(webp)) return null
        val b = runCatching { read(webp) }.getOrNull() ?: return null
        val flat = onWhite(b)
        val out = ByteArrayOutputStream()
        val ok = flat.compress(Bitmap.CompressFormat.JPEG, 92, out)
        flat.recycle()
        return if (ok) out.toByteArray() else null
    }

    private fun read(webp: ByteArray): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(webp))) { d, info, _ ->
            val long = maxOf(info.size.width, info.size.height)
            if (long > LONGEST) d.setTargetSize((info.size.width.toLong() * LONGEST / long).toInt().coerceAtLeast(1), (info.size.height.toLong() * LONGEST / long).toInt().coerceAtLeast(1))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (_: Throwable) {
        BitmapFactory.decodeByteArray(webp, 0, webp.size)
    }

    /** JPG has no see-through parts, and they'd come out black. */
    fun onWhite(b: Bitmap): Bitmap {
        if (!b.hasAlpha()) return b
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply { drawColor(Color.WHITE); drawBitmap(b, 0f, 0f, null) }
        b.recycle()
        return out
    }
}
