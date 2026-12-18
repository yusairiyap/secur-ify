package com.zr.securify.core

import com.zr.securify.net.LocalProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder

/**
 * Search suggestions from the chosen search engine, fetched through the
 * app's own proxy so they take the same route (Tor, encrypted DNS) as pages.
 */
object Suggest {
    private val endpoints = mapOf(
        "duckduckgo" to "https://duckduckgo.com/ac/?type=list&q=%s",
        "startpage" to "https://duckduckgo.com/ac/?type=list&q=%s",
        "brave" to "https://search.brave.com/api/suggest?q=%s",
        "ecosia" to "https://ac.ecosia.org/autocomplete?type=list&q=%s",
        "google" to "https://suggestqueries.google.com/complete/search?client=firefox&q=%s",
        "bing" to "https://api.bing.com/osjson.aspx?query=%s",
    )

    suspend fun fetch(engine: String, text: String, max: Int = 5): List<String> = withContext(Dispatchers.IO) {
        val template = endpoints[engine] ?: endpoints.getValue("duckduckgo")
        val url = URL(template.replace("%s", URLEncoder.encode(text, "UTF-8")))
        runCatching {
            val proxy = if (LocalProxy.port > 0) Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", LocalProxy.port)) else Proxy.NO_PROXY
            val conn = url.openConnection(proxy) as HttpURLConnection
            conn.connectTimeout = 3000
            conn.readTimeout = 3000
            conn.setRequestProperty("Accept", "application/json")
            val body = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            conn.disconnect()
            val list = JSONArray(body).optJSONArray(1) ?: return@runCatching emptyList<String>()
            (0 until list.length()).mapNotNull { list.optString(it).takeIf { s -> s.isNotBlank() && !s.equals(text, true) } }
                .distinct().take(max)
        }.getOrDefault(emptyList())
    }
}
