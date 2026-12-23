package com.zr.securify.ext

import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/** Hands out an extension's own files at its private address, which never reaches the network. */
object ExtFiles {
    const val HOME = ".ext.invalid"
    const val BACKGROUND = "_generated_background_page.html"

    fun origin(id: String) = "https://$id$HOME"

    /** The extension an address belongs to, or null for a real site. */
    fun owner(host: String?): String? = host?.takeIf { it.endsWith(HOME) }?.removeSuffix(HOME)

    private val TYPES = mapOf(
        "html" to "text/html", "htm" to "text/html", "js" to "text/javascript", "mjs" to "text/javascript", "css" to "text/css", "json" to "application/json", "map" to "application/json",
        "svg" to "image/svg+xml", "png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "gif" to "image/gif", "webp" to "image/webp", "avif" to "image/avif", "ico" to "image/x-icon",
        "woff" to "font/woff", "woff2" to "font/woff2", "ttf" to "font/ttf", "otf" to "font/otf", "wasm" to "application/wasm", "txt" to "text/plain", "xml" to "text/xml",
        "mp3" to "audio/mpeg", "ogg" to "audio/ogg", "wav" to "audio/wav", "mp4" to "video/mp4", "webm" to "video/webm", "pdf" to "application/pdf",
    )

    fun type(path: String) = TYPES[path.substringAfterLast('.', "").lowercase()] ?: "application/octet-stream"
    private fun isText(type: String) = type.startsWith("text/") || type.endsWith("json") || type.endsWith("xml")

    /** What to answer for [path]. [own] is one of its own pages asking, which gets the page rules too. */
    fun answer(e: Ext, path: String, own: Boolean): WebResourceResponse {
        val m = e.manifest
        if (own && path == BACKGROUND) return reply("text/html", backgroundPage(m).toByteArray(), mapOf("Content-Security-Policy" to "script-src 'self' 'unsafe-eval' 'wasm-unsafe-eval'; object-src 'none'"))
        val f = e.file(path) ?: return none()
        val type = type(f.name)
        val headers = HashMap<String, String>()
        if (type == "text/html") headers["Content-Security-Policy"] = when {
            path in m.sandboxed -> "sandbox allow-scripts allow-forms allow-popups allow-modals; script-src 'self' 'unsafe-inline' 'unsafe-eval'; child-src 'self'"
            // An older worker page runs its helper files through eval here.
            else -> m.pagePolicy
        }
        if (!own) headers["Access-Control-Allow-Origin"] = "*"
        if (type == "text/css" && f.length() < 2 shl 20) return reply(type, css(e, f.readText()).toByteArray(), headers)
        return WebResourceResponse(type, if (isText(type)) "utf-8" else null, 200, "OK", headers, f.inputStream())
    }

    /** Chrome fills in these words in style sheets. */
    fun css(e: Ext, text: String): String =
        if ("__MSG_" !in text) text else e.words.of(text.replace("chrome-extension://__MSG_@@extension_id__", origin(e.id)).replace("__MSG_@@extension_id__", e.id))

    private fun backgroundPage(m: ExtManifest): String = buildString {
        append("<!doctype html><html><head><meta charset=\"utf-8\">")
        for (s in if (m.worker != null) listOf(m.worker) else m.backgroundScripts) {
            append("<script").append(if (m.workerModule) " type=\"module\"" else "").append(" src=\"/").append(s.replace("&", "&amp;").replace("\"", "&quot;")).append("\"></script>")
        }
        append("</head><body></body></html>")
    }

    private fun reply(type: String, body: ByteArray, headers: Map<String, String>) = WebResourceResponse(type, "utf-8", 200, "OK", headers, ByteArrayInputStream(body))
    fun none() = WebResourceResponse("text/plain", "utf-8", 404, "Not found", mapOf("Access-Control-Allow-Origin" to "*"), ByteArrayInputStream(ByteArray(0)))
}
