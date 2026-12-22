package com.zr.securify.web

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.zr.securify.Diag
import com.zr.securify.net.LocalProxy
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

/**
 * Finds a site's icon for the home screen shortcuts. It reads the page's
 * <link rel="icon"> tags and picks the largest one it can decode, falling
 * back to /favicon.ico. Requests go through the app's own proxy, so they
 * follow the same route (encrypted DNS, Tor or your proxy) as normal tabs.
 */
object SiteIcons {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36"
    private val linkTag = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
    private fun attr(tag: String, name: String): String? =
        Regex("\\b$name\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE)
            .find(tag)?.let { m -> m.groupValues[2].ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } } }

    /** PNG bytes, at most 128 x 128, or null when the site has no icon we can read. */
    fun fetch(pageUrl: String): ByteArray? {
        LocalProxy.loginName.set(TabHolder.SHARED_KEY)
        try {
            val base = URL(pageUrl)
            val candidates = mutableListOf<Pair<URL, Int>>()
            try {
                val (html, finalUrl) = get(base, 512 * 1024)?.let { String(it.first, Charsets.UTF_8) to it.second } ?: (null to base)
                if (html != null) {
                    val head = html.substringBefore("</head>", html)
                    for (m in linkTag.findAll(head)) {
                        val tag = m.value
                        val rel = attr(tag, "rel")?.lowercase() ?: continue
                        if (!rel.contains("icon")) continue
                        val href = attr(tag, "href")?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                        if (href.startsWith("data:")) continue
                        if (href.lowercase().substringBefore('?').endsWith(".svg")) continue
                        if (attr(tag, "type")?.contains("svg") == true) continue
                        val sizes = attr(tag, "sizes")?.lowercase()
                        var score = sizes?.split(' ')?.mapNotNull { it.substringBefore('x').toIntOrNull() }?.maxOrNull() ?: 0
                        if (rel.contains("apple-touch-icon")) score = maxOf(score, 180)
                        if (score == 0) score = 32
                        if (score > 512) score = 100 // huge images are slow; still fine as a last resort
                        candidates += URL(finalUrl, android.text.Html.fromHtml(href, 0).toString()) to score
                    }
                    if (candidates.none { it.first.path.endsWith("favicon.ico") }) {
                        candidates += URL(finalUrl, "/favicon.ico") to 16
                    }
                }
            } catch (_: Exception) {
            }
            if (candidates.isEmpty()) candidates += URL(base, "/favicon.ico") to 16
            for ((url, _) in candidates.sortedByDescending { it.second }.take(4)) {
                val bytes = get(url, 1024 * 1024)?.first ?: continue
                val png = toPng(bytes) ?: continue
                return png
            }
            return null
        } catch (e: Exception) {
            if (com.zr.securify.net.Online.now == com.zr.securify.net.Online.State.ON) Diag.log("warning", "icons", "Couldn't load the icon for ${hostOf(pageUrl)}", e.toString())
            return null
        } finally {
            LocalProxy.loginName.remove()
        }
    }

    private fun hostOf(url: String) = try { URL(url).host } catch (_: Exception) { "" }

    private fun get(start: URL, limit: Int): Pair<ByteArray, URL>? {
        var url = start
        var hops = 0
        while (true) {
            val proxy = if (LocalProxy.port > 0) Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", LocalProxy.port)) else Proxy.NO_PROXY
            val conn = url.openConnection(proxy) as HttpURLConnection
            try {
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 15_000
                conn.readTimeout = 20_000
                conn.setRequestProperty("User-Agent", UA)
                val code = conn.responseCode
                if (code in 300..399 && hops < 6) {
                    val loc = conn.getHeaderField("Location") ?: return null
                    url = URL(url, loc)
                    hops++
                    continue
                }
                if (code >= 400) return null
                conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (out.size() < limit) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                    }
                    return out.toByteArray() to url
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun toPng(bytes: ByteArray): ByteArray? {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        if (bmp.width < 8 || bmp.height < 8) return null
        val side = 128
        val scaled = if (bmp.width > side || bmp.height > side) {
            val f = side.toFloat() / maxOf(bmp.width, bmp.height)
            Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt().coerceAtLeast(1), (bmp.height * f).toInt().coerceAtLeast(1), true)
        } else bmp
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }
}
