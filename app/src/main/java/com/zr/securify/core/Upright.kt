package com.zr.securify.core

import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.InputStream

/**
 * Phone photos are often saved sideways with a note saying which way is up,
 * and the plain picture decoder ignores that note. This turns a decoded
 * picture the right way up.
 */
object Upright {
    /** The older reader knows no AVIF. The newer one does, and turns it by itself; [bytes] is the whole file. Slow. */
    fun newer(bytes: ByteArray?, longest: Int): Bitmap? = bytes?.takeIf { it.isNotEmpty() }?.let { com.zr.securify.web.ToJpg.read(it, longest) }


    /** The note's turn and flip, read from the picture's own data. */
    fun orientation(open: () -> InputStream?): Int = runCatching {
        open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    fun apply(bmp: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return bmp
        }
        return runCatching { Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true) }.getOrDefault(bmp)
    }

    /** Decodes with [decode], then turns it the right way up. */
    fun decode(open: () -> InputStream?, decode: () -> Bitmap?): Bitmap? {
        val bmp = decode() ?: return null
        return apply(bmp, orientation(open))
    }
}

/** The picture as it was read, or read by [Upright.newer] when that gave nothing. */
fun Bitmap?.orNewer(bytes: () -> ByteArray?, longest: Int): Bitmap? = this ?: runCatching { Upright.newer(bytes(), longest) }.getOrNull()
