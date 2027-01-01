package com.zr.securify.web

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/** WebP and AVIF pictures on their way to a page as JPG, since many sites don't take them. */
object ToJpg {
    /** How much of a file [takes] and [moves] need to see. */
    const val HEAD = 64
    private const val LONGEST = 8192

    /** Whether it's one of the kinds to change, by what's in the file: its name and type are often wrong. */
    fun takes(head: ByteArray): Boolean = isWebp(head) || isAvif(head)

    fun isWebp(head: ByteArray): Boolean = has(head, 0, "RIFF") && has(head, 8, "WEBP")

    /** Its first box names the kind it is, or it's among the kinds it also counts as. */
    fun isAvif(head: ByteArray): Boolean {
        if (!has(head, 4, "ftyp")) return false
        val box = (0..3).fold(0) { n, i -> n shl 8 or (head[i].toInt() and 0xFF) }
        // The four bytes after the main kind are its version.
        return (listOf(8) + (16 until minOf(box, head.size) step 4)).any { has(head, it, "avif") || has(head, it, "avis") }
    }

    /** Whether it's a moving picture. As a JPG only its first frame would be left. */
    fun moves(head: ByteArray): Boolean =
        isWebp(head) && has(head, 12, "VP8X") && head.size > 20 && head[20].toInt() and 0x02 != 0 || has(head, 4, "ftyp") && has(head, 8, "avis")

    private fun has(b: ByteArray, at: Int, word: String) = b.size >= at + word.length && word.indices.all { b[at + it] == word[it].code.toByte() }

    /** The name of the JPG, or another kind by its [end], made from [name]. */
    fun nameOf(name: String, end: String = "jpg"): String = name.substringBeforeLast('.').ifEmpty { "picture" } + "." + end

    /** The same picture as a JPG, or null when it should go as it is. */
    fun make(file: ByteArray): ByteArray? {
        if (!takes(file) || moves(file)) return null
        // Android reads AVIF from version 12 on. Before that nothing comes of it here, so it goes as it is.
        val b = runCatching { read(file, LONGEST) }.getOrNull() ?: return null
        val flat = onWhite(b)
        val out = ByteArrayOutputStream()
        val ok = flat.compress(Bitmap.CompressFormat.JPEG, 92, out)
        flat.recycle()
        return if (ok) out.toByteArray() else null
    }

    /** The picture the right way up, and no longer than [longest]. */
    fun read(file: ByteArray, longest: Int): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(file))) { d, info, _ ->
            val long = maxOf(info.size.width, info.size.height)
            if (long > longest) d.setTargetSize((info.size.width.toLong() * longest / long).toInt().coerceAtLeast(1), (info.size.height.toLong() * longest / long).toInt().coerceAtLeast(1))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (_: Throwable) {
        BitmapFactory.decodeByteArray(file, 0, file.size)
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
