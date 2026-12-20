package com.zr.securify.data

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.zr.securify.core.UrlUtil
import com.zr.securify.web.SiteIcons
import java.io.File
import java.util.concurrent.Executors

/**
 * Site icons for the home shortcuts, fetched once and kept on disk (the same
 * folder the Flutter version used). A site with no readable icon is tried
 * again after a day.
 */
object IconCache {
    private val main = Handler(Looper.getMainLooper())
    private val work = Executors.newFixedThreadPool(3)
    private var dir: File? = null
    private val memory = HashMap<String, ImageBitmap?>()
    private val pending = HashSet<String>()

    /** Bumped whenever an icon arrives, so screens showing icons redraw. */
    val version = mutableIntStateOf(0)

    fun init(context: Context) {
        dir = File(context.filesDir, "site_icons").apply { mkdirs() }
    }

    private fun key(url: String) = UrlUtil.host(url).replace(Regex("[^a-zA-Z0-9.\\-]"), "_")

    /** The icon for [url] if it's ready. Starts loading it when it isn't. */
    fun iconFor(url: String): ImageBitmap? {
        val key = key(url)
        if (key.isEmpty()) return null
        if (memory.containsKey(key)) return memory[key]
        if (pending.add(key)) load(key, url)
        return null
    }

    /** Forget the saved icon for [url] and fetch it again. */
    fun refresh(url: String) {
        val key = key(url)
        if (key.isEmpty()) return
        memory.remove(key)
        pending.remove(key)
        val d = dir ?: return
        work.execute {
            File(d, "$key.png").delete()
            File(d, "$key.none").delete()
            main.post { version.intValue++ }
        }
    }

    private fun load(key: String, url: String) {
        val d = dir ?: return
        work.execute {
            val png = File(d, "$key.png")
            val miss = File(d, "$key.none")
            var bytes: ByteArray? = null
            if (png.exists()) {
                bytes = runCatching { png.readBytes() }.getOrNull()
            } else if (miss.exists() && System.currentTimeMillis() - miss.lastModified() < 86_400_000L) {
                bytes = null
            } else {
                bytes = try {
                    if (url.startsWith("http")) SiteIcons.fetch(url) else null
                } catch (_: Exception) {
                    null
                }
                runCatching {
                    if (bytes != null && bytes.isNotEmpty()) png.writeBytes(bytes) else miss.writeText("")
                }
            }
            val image = bytes?.let { b ->
                runCatching { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }.getOrNull()
            }
            main.post {
                memory[key] = image
                pending.remove(key)
                version.intValue++
            }
        }
    }
}
