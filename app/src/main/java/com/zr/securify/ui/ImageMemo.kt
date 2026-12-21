package com.zr.securify.ui

import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Pictures already decoded for the home screen (backgrounds, slideshows, photo
 * widgets), kept in memory so a new tab, a closed tab or a tab switch shows
 * them at once instead of waiting for them to load again.
 */
object ImageMemo {
    private val cache = object : LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 6).toInt().coerceAtLeast(16 shl 20)) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun key(path: String, width: Int) = "$path|$width"
    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, img: ImageBitmap) { cache.put(key, img) }
}
