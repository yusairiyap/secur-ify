package com.zr.securify.web

/** Browser preferences sent from Flutter. New and reset tabs pick them up. */
object Prefs {
    @Volatile var javaScript = true
    @Volatile var fingerprintAllTabs = true
    @Volatile var blockWebRtcSecure = true
    @Volatile var spoofLocationSecure = true
    @Volatile var latitude = 51.5072
    @Volatile var longitude = -0.1276
    @Volatile var blockThirdPartyCookies = true
    @Volatile var stripTrackingParams = true
    @Volatile var httpsOnlySecure = true
    @Volatile var textZoom = 100
    @Volatile var darkPages = false
    @Volatile var blockPopups = true
    @Volatile var saveToPhone = true
    @Volatile var downloadThreads = 4
    /** Shows what a download is, and asks for its name, before it starts. */
    @Volatile var downloadAsk = true
    /** The folder for each kind of file, by [com.zr.securify.data.FileKind.key]. Any other goes to the downloads folder itself. */
    @Volatile var kindFolders: Map<String, String> = emptyMap()
    @Volatile var pullToRefresh = true
    @Volatile var shrinkUploads = true
    /** Smaller without asking, and also for pictures dropped on a page. Goes with [shrinkUploads]. */
    @Volatile var shrinkAlways = false
    @Volatile var uploadQuality = 75
    /** WebP and AVIF pictures go to pages as JPG. */
    @Volatile var webpToJpg = true
    @Volatile var forceZoom = false
    @Volatile var showNetErrors = false
    @Volatile var accentColor = 0xFF3D7BFF.toInt()
    @Volatile var videoDownload = false
    @Volatile var videoButton = true
    @Volatile var videoButtonFullscreen = false
    @Volatile var videoControls = false
    /** The app's own player takes over only while a video fills the screen; on the page the site's stays. */
    @Volatile var videoFullOnly = true
    /** Sites that always keep their own player, by host. */
    @Volatile var playerOff: Set<String> = emptySet()
    /** Sites where ad and tracker blocking is off, by host. */
    @Volatile var adAllow: Set<String> = emptySet()
    @Volatile var videoPeek = false
    @Volatile var protectAllTabs = false
    @Volatile var strictPopups = true
    /** A tap on a link opens it in a tab behind the page. */
    @Volatile var linksBehind = false
    /** The middle mouse button scrolls a page along with the mouse. */
    @Volatile var middleGlide = true
    @Volatile var devTools = false
    /** What holding text does: "button" adds Translate to its menu, "auto" translates at once, "off" neither. */
    @Volatile var translate = "button"
    @Volatile var translateSecure = true

    fun update(map: Map<*, *>) {
        (map["javaScript"] as? Boolean)?.let { javaScript = it }
        (map["fingerprintAllTabs"] as? Boolean)?.let { fingerprintAllTabs = it }
        (map["blockWebRtcSecure"] as? Boolean)?.let { blockWebRtcSecure = it }
        (map["spoofLocationSecure"] as? Boolean)?.let { spoofLocationSecure = it }
        (map["latitude"] as? Number)?.let { latitude = it.toDouble() }
        (map["longitude"] as? Number)?.let { longitude = it.toDouble() }
        (map["blockThirdPartyCookies"] as? Boolean)?.let { blockThirdPartyCookies = it }
        (map["stripTrackingParams"] as? Boolean)?.let { stripTrackingParams = it }
        (map["httpsOnlySecure"] as? Boolean)?.let { httpsOnlySecure = it }
        (map["textZoom"] as? Number)?.let { textZoom = it.toInt() }
        (map["darkPages"] as? Boolean)?.let { darkPages = it }
        (map["blockPopups"] as? Boolean)?.let { blockPopups = it }
        (map["saveToPhone"] as? Boolean)?.let { saveToPhone = it }
        (map["downloadThreads"] as? Number)?.let { downloadThreads = it.toInt() }
        (map["downloadAsk"] as? Boolean)?.let { downloadAsk = it }
        (map["kindFolders"] as? Map<*, *>)?.let { m -> kindFolders = m.entries.associate { it.key.toString() to it.value.toString() } }
        (map["pullToRefresh"] as? Boolean)?.let { pullToRefresh = it }
        (map["shrinkUploads"] as? Boolean)?.let { shrinkUploads = it }
        (map["webpToJpg"] as? Boolean)?.let { webpToJpg = it }
        (map["shrinkAlways"] as? Boolean)?.let { shrinkAlways = it }
        (map["uploadQuality"] as? Number)?.let { uploadQuality = it.toInt() }
        (map["forceZoom"] as? Boolean)?.let { forceZoom = it }
        (map["showNetErrors"] as? Boolean)?.let { showNetErrors = it }
        (map["accentColor"] as? Number)?.let { accentColor = it.toInt() }
        (map["videoDownload"] as? Boolean)?.let { videoDownload = it }
        (map["videoButton"] as? Boolean)?.let { videoButton = it }
        (map["videoButtonFullscreen"] as? Boolean)?.let { videoButtonFullscreen = it }
        (map["videoControls"] as? Boolean)?.let { videoControls = it }
        (map["videoFullOnly"] as? Boolean)?.let { videoFullOnly = it }
        (map["playerOff"] as? List<*>)?.let { l -> playerOff = l.mapNotNull { it as? String }.toSet() }
        (map["adAllow"] as? List<*>)?.let { l -> adAllow = l.mapNotNull { it as? String }.toSet() }
        (map["videoPeek"] as? Boolean)?.let { videoPeek = it }
        (map["protectAllTabs"] as? Boolean)?.let { protectAllTabs = it }
        (map["strictPopups"] as? Boolean)?.let { strictPopups = it }
        (map["linksBehind"] as? Boolean)?.let { linksBehind = it }
        (map["middleGlide"] as? Boolean)?.let { middleGlide = it }
        (map["devTools"] as? Boolean)?.let { devTools = it }
        (map["translate"] as? String)?.let { translate = it }
        (map["translateSecure"] as? Boolean)?.let { translateSecure = it }
    }

    /** Whether [host] is one of the sites in [list], or a part of one, like "m.example.com" of "example.com". */
    fun listed(host: String, list: Set<String>): Boolean {
        if (list.isEmpty() || host.isEmpty()) return false
        var h = host.removePrefix("www.")
        while (true) {
            if (h in list) return true
            val dot = h.indexOf('.')
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) return false
            h = h.substring(dot + 1)
        }
    }

    private val trackingParams = setOf(
        "fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid", "mc_eid", "mc_cid",
        "igshid", "yclid", "_hsenc", "_hsmi", "mkt_tok", "oly_anon_id", "oly_enc_id", "vero_id",
        "twclid", "ttclid", "li_fat_id", "s_cid", "rb_clickid", "ref_src",
    )

    /** Removes utm_* and click-id parameters that only exist to track you. */
    fun stripTracking(url: String): String {
        val q = url.indexOf('?')
        if (q < 0) return url
        val hash = url.indexOf('#', q)
        val query = if (hash < 0) url.substring(q + 1) else url.substring(q + 1, hash)
        val kept = query.split('&').filter { part ->
            val key = part.substringBefore('=').lowercase()
            key.isNotEmpty() && !key.startsWith("utm_") && key !in trackingParams
        }
        if (kept.size == query.split('&').size) return url
        val base = url.substring(0, q)
        val fragment = if (hash < 0) "" else url.substring(hash)
        return if (kept.isEmpty()) base + fragment else base + "?" + kept.joinToString("&") + fragment
    }
}
