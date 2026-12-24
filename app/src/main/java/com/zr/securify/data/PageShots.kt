package com.zr.securify.data

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Small pictures of pages from normal tabs, for the picture view of
 * bookmarks and history. Never taken in secure tabs; cleared with history.
 */
object PageShots {
    private var dir: File? = null
    private val memory = ConcurrentHashMap<String, ImageBitmap>()
    private val missing = ConcurrentHashMap.newKeySet<String>()
    /** Changes when a picture is saved, so views showing that page redraw. */
    val version = mutableIntStateOf(0)

    fun init(context: Context) {
        dir = File(context.cacheDir, com.zr.securify.core.Profiles.part("pageshots")).apply { mkdirs() }
    }

    private fun key(url: String): String {
        val md = MessageDigest.getInstance("MD5").digest(url.substringBefore('#').toByteArray())
        return md.joinToString("") { "%02x".format(it) }
    }

    fun has(url: String) = memory.containsKey(key(url)) || dir?.let { File(it, key(url) + ".jpg").exists() } == true

    suspend fun save(url: String, jpeg: ByteArray) {
        val k = key(url)
        val d = dir ?: return
        withContext(Dispatchers.IO) {
            runCatching { File(d, "$k.jpg").writeBytes(jpeg) }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)?.asImageBitmap()?.let { memory[k] = it }
        }
        missing.remove(k)
        version.intValue++
        trim()
    }

    /** The saved picture of [url], or null. Reads from disk the first time. */
    suspend fun load(url: String): ImageBitmap? {
        val k = key(url)
        memory[k]?.let { return it }
        if (k in missing) return null
        val f = dir?.let { File(it, "$k.jpg") } ?: return null
        val img = withContext(Dispatchers.IO) {
            if (f.exists()) runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull() else null
        }
        if (img != null) memory[k] = img else missing.add(k)
        return img
    }

    fun clear() {
        memory.clear()
        missing.clear()
        dir?.listFiles()?.forEach { it.delete() }
        version.intValue++
    }

    /** Keeps the newest 400 pictures. */
    private suspend fun trim() = withContext(Dispatchers.IO) {
        val files = dir?.listFiles() ?: return@withContext
        if (files.size <= 400) return@withContext
        files.sortedByDescending { it.lastModified() }.drop(400).forEach { it.delete() }
        if (memory.size > 120) memory.clear()
    }
}
