package com.zr.securify.ui

import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.zr.securify.browser.NativeBrowser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * How many pixels to load for a tile [tile] pixels wide. Previews fit their longer
 * side into this, so a wide photo cropped to a square tile needs some to spare.
 */
fun thumbPixels(tile: Int, quality: String): Int {
    val (factor, most) = when (quality) {
        "light" -> 0.7f to 256
        "sharp" -> 1.6f to 1024
        else -> 1.25f to 640
    }
    // In steps, so a tile that grows by a hair doesn't load its picture again.
    val px = ((tile * factor / 128f).let { kotlin.math.ceil(it) } * 128).toInt()
    return px.coerceIn(128, most)
}

/**
 * Pictures already loaded, up to a share of the app's memory; the ones not seen for longest go first.
 * [load] answers null when something has no picture, and throws when it's worth trying again.
 */
class ThumbStore(private val load: suspend (NativeBrowser, String, Int) -> ImageBitmap?) {
    private class Entry(val image: ImageBitmap, val asked: Int)

    private val room = (Runtime.getRuntime().maxMemory() / 1024 / 8).coerceIn(16_384, 98_304).toInt()
    private val kept = object : LruCache<String, Entry>(room) {
        override fun sizeOf(key: String, value: Entry) = (value.image.width * value.image.height * 4 / 1024).coerceAtLeast(1)
    }
    private val failed = HashMap<String, Int>()

    fun peek(key: String): ImageBitmap? = kept.get(key)?.image

    /** The picture of the first key that starts with [prefix]. */
    fun find(prefix: String): ImageBitmap? = kept.snapshot().entries.firstOrNull { it.key.startsWith(prefix) }?.value?.image

    fun forget(prefix: String) {
        kept.snapshot().keys.filter { it.startsWith(prefix) }.forEach { kept.remove(it) }
        failed.keys.removeAll { it.startsWith(prefix) }
    }

    /** Gives everything that failed another chance, like when a panel is opened again. */
    fun forgive() = failed.clear()

    /** How often [key] failed so far, or null when it isn't worth another try. */
    fun again(key: String): Int? = (failed[key] ?: 0).takeIf { it in 1 until TRIES }

    /** Loads [key] at [size] pixels, unless it's here already at that size or better. */
    suspend fun fetch(native: NativeBrowser, key: String, size: Int): ImageBitmap? {
        val had = kept.get(key)
        if (had != null && had.asked >= size) return had.image
        // A file with no preview isn't asked about for ever.
        val tries = failed[key] ?: 0
        if (tries >= TRIES) return had?.image
        val img = try {
            load(native, key, size).also { if (it == null) failed[key] = TRIES }
        } catch (e: CancellationException) {
            // Scrolled past before its turn came. Counting that as a failure once left tiles without a picture for good.
            throw e
        } catch (_: Throwable) {
            failed[key] = tries + 1
            null
        } ?: return had?.image
        failed.remove(key)
        kept.put(key, Entry(img, size))
        return img
    }

    private companion object { const val TRIES = 3 }
}

/**
 * [key]'s picture from [store], loading it when needed. The tile holds on to its own
 * picture, so making room for others never blanks one that's on screen.
 */
@Composable
fun rememberThumb(store: ThumbStore, native: NativeBrowser, key: String?, size: Int): ImageBitmap? {
    var img by remember(key) { mutableStateOf(key?.let { store.peek(it) }) }
    LaunchedEffect(key, size) {
        if (key == null) return@LaunchedEffect
        while (true) {
            store.fetch(native, key, size)?.let { img = it }
            val tries = store.again(key) ?: break
            // Often it's a file that was still being written, or a moment without memory.
            delay(700L * tries)
        }
    }
    return img
}
