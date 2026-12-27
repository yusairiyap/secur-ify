package com.zr.securify.web

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream

/** What a page gets in place of a picture that's picked or dropped: a smaller one, or a JPG. */
object UploadPicture {
    class Made(val bytes: ByteArray, val type: String, val end: String)

    private const val LONGEST = 4096

    /** Whether there may be something to do for a file, by its type and its first [ToJpg.HEAD] bytes. Moving pictures always go as they are. */
    fun may(head: ByteArray, mime: String, shrink: Boolean, jpg: Boolean): Boolean {
        if (ToJpg.moves(head) || isGif(head) || movesAsPng(head)) return false
        if (ToJpg.takes(head)) return shrink || jpg
        return shrink && mime.startsWith("image/") && mime != "image/gif" && mime != "image/svg+xml"
    }

    /**
     * With [shrink], the picture saved again at [quality] percent and no longer than [LONGEST], if that makes it
     * smaller. With [jpg], a WebP or AVIF goes as JPG either way. Null when it should go as it is.
     */
    fun make(file: ByteArray, mime: String, shrink: Boolean, jpg: Boolean, quality: Int = Prefs.uploadQuality): Made? {
        if (!may(file, mime, shrink, jpg)) return null
        val change = jpg && ToJpg.takes(file)
        if (shrink) runCatching { smaller(file, jpg, change, quality) }.getOrNull()?.takeIf { change || it.bytes.size < file.size }?.let { return it }
        return if (change) ToJpg.make(file)?.let { Made(it, "image/jpeg", "jpg") } else null
    }

    private fun smaller(file: ByteArray, jpg: Boolean, change: Boolean, quality: Int): Made? {
        val b = ToJpg.read(file, LONGEST) ?: return null
        val through = seeThrough(b)
        // Keeping what's see-through takes a WebP, which isn't wanted then.
        if (through && jpg && !change) { b.recycle(); return null }
        val webp = through && !change
        val flat = if (webp) b else ToJpg.onWhite(b)
        val out = ByteArrayOutputStream()
        @Suppress("DEPRECATION")
        val ok = flat.compress(if (webp) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.JPEG, quality.coerceIn(10, 100), out)
        flat.recycle()
        return if (ok) Made(out.toByteArray(), if (webp) "image/webp" else "image/jpeg", if (webp) "webp" else "jpg") else null
    }

    /** Whether something in it really is see-through. Screenshots say they could be, but aren't. */
    private fun seeThrough(b: Bitmap): Boolean {
        if (!b.hasAlpha()) return false
        val row = IntArray(b.width)
        for (y in 0 until b.height) { b.getPixels(row, 0, b.width, 0, y, b.width, 1); if (row.any { Color.alpha(it) < 255 }) return true }
        return false
    }

    private fun isGif(b: ByteArray) = b.size > 3 && b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte()
    private fun movesAsPng(b: ByteArray) = b.size > 41 && b[1] == 'P'.code.toByte() && "acTL".indices.all { b[37 + it] == "acTL"[it].code.toByte() }
}
