package com.zr.securify.web

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.webkit.ProfileStore
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.zr.securify.core.Steps
import com.zr.securify.net.Blocklist
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random

/**
 * One browser tab: its WebView, kept alive while the tab is hidden or moved
 * between panes. A secure tab gets its own WebView profile (cookies, storage,
 * cache, service workers, HSTS) that is wiped on reset and on close.
 */
@SuppressLint("SetJavaScriptEnabled")
class TabHolder(
    val id: String,
    private val host: BrowserHost,
    var secure: Boolean,
    var desktop: Boolean,
) {
    val frame = FrameLayout(host.activity)

    /** Pull down at the top of a page to reload it. */
    private var refresh = newRefresh()

    private fun newRefresh() = PullRefresh(host.activity, { host.slide(id) }, { webView }) { picker != null }.apply {
        setOnRefreshListener { if (webView != null) reload() else isRefreshing = false }
        // Only pull when the page itself is at its top; a page that scrolls
        // gets the gesture for its own scrolling.
        setOnChildScrollUpCallback { _, _ ->
            val wv = webView
            // Pages that scroll inside a box keep scrollY at 0, so the page also says
            // whether the spot under the finger is scrolled down.
            wv == null || wv.scrollY > 0 || (host.slide(this@TabHolder.id)?.share ?: 0f) > 0f || wv.canScrollVertically(-1) || pageScrolled
        }
    }
    var webView: WebView? = null
        private set
    var owner: Any? = null

    /**
     * Still in the window behind the tab that shows, asleep. Taken out of the window a page view throws away all it
     * has drawn, and has to draw the page again from nothing when its tab is opened.
     */
    var resting = false
        private set

    /** On the screen in a pane. */
    val showing get() = owner != null && !resting

    /** What to open once the tab is looked at again, after the engine's process stopped behind its back. */
    private var later: String? = null
    val waits get() = later != null
    private var generation = 0
    private var profileName = DEFAULT_PROFILE

    /** This tab's own secure profile, if it has one. */
    val profile: String? get() = profileName.takeIf { it.startsWith(SECURE_PREFIX) }

    /**
     * The name this tab gives the app's own proxy. Secure tabs each have their
     * own profile (so their own login cache), which gives them their own Tor
     * circuits; normal tabs share one.
     */
    val proxyKey: String get() = profile ?: SHARED_KEY
    private var lastUrl: String? = null
    private var blockedOnPage = 0
    /** Set by the page on each touch: true when what's under the finger isn't at its top. */
    @Volatile private var pageScrolled = false
    private val main = Handler(Looper.getMainLooper())

    /** Where the last touch on the page went down, in window pixels, for menus that open there. */
    private var touchX = 0f
    private var touchY = 0f

    private val siteScripts = LinkedHashMap<String, androidx.webkit.ScriptHandler?>(16, 0.75f, true)
    private var siteScriptsVersion = -1

    /** A finger on the page, and when it last lifted. */
    private var touching = false
    private var touchUpAt = 0L

    /** A link held long enough for its menu; moving the finger well away from there drags it. */
    private var heldLink: String? = null
    /** Where the finger is now and where it was when the link's menu opened, in window pixels. */
    private var fingerX = 0f
    private var fingerY = 0f
    private var heldX = 0f
    private var heldY = 0f
    private var linkHeldAt = 0L

    /** Video and stream addresses this page loaded, newest last, for "Download video". */
    private val media = ArrayList<String>()

    /** A video the page said was held, waiting to join the hold menu. */
    private var heldVideo: String? = null
    private var heldAt = 0L
    private var menuAt = 0L

    /** Secure-tab protections are on for this tab: it's secure, or normal tabs are set to get them too. */
    private val shielded: Boolean get() = secure || Prefs.protectAllTabs

    /** The page's own host and whether the filter lists let it through whole, for ad blocking. */
    @Volatile private var pageHost = ""
    @Volatile private var pageAllowed = false
    @Volatile private var siteExcluded = false

    /** The last tap on the page: when, and whether it was on a real link or button. */
    @Volatile private var tapAt = 0L
    @Volatile private var tapReal = false

    private fun setPage(url: String) {
        pageHost = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: ""
        siteExcluded = excluded(pageHost)
        pageAllowed = siteExcluded || com.zr.securify.net.AdFilter.pageAllowed(url)
    }

    /** True for a site you turned ad blocking off for, or a page on it. */
    private fun excluded(host: String): Boolean = Prefs.listed(host, Prefs.adAllow)

    /** Media addresses this page loaded, newest first. */
    fun sniffedMedia(): List<String> = synchronized(media) { media.reversed() }

    private fun noteMedia(url: String) {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        val stream = path.endsWith(".m3u8") || path.endsWith(".mpd") || url.contains("format=m3u8", true)
        // Runs for every request a page makes, so the patterns are made once (below) and the cheap checks go first.
        val file = VIDEO_FILE.containsMatchIn(path) &&
            // Parts of a stream look like files; skip the ones named like parts.
            !STREAM_PART.containsMatchIn(url)
        if (!stream && !file) return
        synchronized(media) {
            media.remove(url)
            media.add(url)
            while (media.size > 40) media.removeAt(0)
        }
    }

    init {
        frame.setBackgroundColor(Color.WHITE)
        frame.addView(refresh, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        applyLivePrefs()
        create()
        frame.addOnLayoutChangeListener { _, l, t, right, b, ol, ot, or, ob ->
            if (testWidth > 0 && (right - l != or - ol || b - t != ob - ot)) frame.post { applyPageSize() }
        }
    }

    // ---- Developer tools ----

    /** While set, touches and the mouse choose an element instead of using the page. */
    interface Picker {
        fun over(fx: Float, fy: Float)
        fun pick(fx: Float, fy: Float)
    }
    var picker: Picker? = null

    /** The size the page is laid out for while it's being tested, in the page's own pixels; 0 fills the pane. */
    private var testWidth = 0
    private var testHeight = 0

    /** Where the last press went down on the page, as shares of its width and height. */
    private var spotX = 0f
    private var spotY = 0f

    /** The last press came from a mouse. */
    private var mouseDown = false
    private val mouseScripts = Features.documentStart && WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)

    /** Lays the page out for another screen size, shrunk to fit the pane. The page really is that size, so sites react as they would there. */
    fun setPageSize(width: Int, height: Int) {
        testWidth = width
        testHeight = height
        applyPageSize()
    }

    private fun applyPageSize() {
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        if (testWidth <= 0 || testHeight <= 0) {
            if (refresh.scaleX != 1f || refresh.layoutParams?.width != match) {
                refresh.scaleX = 1f
                refresh.scaleY = 1f
                refresh.translationX = 0f
                refresh.translationY = 0f
                refresh.layoutParams = FrameLayout.LayoutParams(match, match)
                frame.setBackgroundColor(Color.WHITE)
            }
            return
        }
        val d = frame.resources.displayMetrics.density
        val w = (testWidth * d).toInt()
        val h = (testHeight * d).toInt()
        val lp = refresh.layoutParams
        if (lp == null || lp.width != w || lp.height != h) refresh.layoutParams = FrameLayout.LayoutParams(w, h, android.view.Gravity.TOP or android.view.Gravity.LEFT)
        if (frame.width <= 0 || frame.height <= 0) return
        val scale = minOf(1f, frame.width / w.toFloat(), frame.height / h.toFloat())
        refresh.pivotX = 0f
        refresh.pivotY = 0f
        refresh.scaleX = scale
        refresh.scaleY = scale
        refresh.translationX = (frame.width - w * scale) / 2
        refresh.translationY = (frame.height - h * scale) / 2
        frame.setBackgroundColor(0xFF8A8F99.toInt())
    }

    /** Remembers the element last pressed, then opens the developer tools on it. */
    fun inspectHeld() {
        val wv = webView ?: return
        wv.evaluateJavascript(com.zr.securify.dev.PageScripts.keep(spotX, spotY)) { host.emit(id, "inspect") }
    }

    // ---- Translating held text ----

    /** Translating starts by itself once the finger that's still down lifts. */
    private var translateOnLift = false
    private val translateNow = Runnable { translateHeld(byItself = true) }

    private fun mayTranslate() = Prefs.translate != "off" && (!secure || Prefs.translateSecure)

    /** The app's own buttons in the menu over selected text. */
    private fun textButtons(): List<TextButton> = buildList {
        if (mayTranslate()) add(TextButton(PageView.TRANSLATE, 0, "Translate") { translateHeld() })
        if (Prefs.devTools) add(TextButton(PageView.INSPECT, 200, "Inspect") { inspectHeld(); (webView as? PageView)?.closeTextMenu() })
    }

    /** A secure tab never sends text anywhere by itself, and a mouse drag has only just begun choosing. */
    private fun translatesByItself() = Prefs.translate == "auto" && !secure && !mouseDown

    /** Text was just picked. */
    private fun textHeld() {
        if (!translatesByItself()) return
        // The menu waits out of sight meanwhile. In a box you type in it's still needed, for pasting.
        webView?.evaluateJavascript(HeldScript.SELECTED) { raw ->
            val o = runCatching { org.json.JSONObject(raw) }.getOrNull()
            if (o == null || o.optBoolean("editable")) (webView as? PageView)?.showTextMenu()
        }
        if (touching) translateOnLift = true else liftToTranslate()
    }

    private fun liftToTranslate() {
        translateOnLift = false
        main.removeCallbacks(translateNow)
        main.postDelayed(translateNow, 300)
    }

    /** The app shows a translation that follows the selection. */
    private var following = false

    /** The selection changed, by dragging its ends. Translated again once it's been still a moment. */
    private fun selectionMoved() {
        if (!following && (webView as? PageView)?.quietly != true) return
        if (following) host.emit(id, "translateMoving")
        main.removeCallbacks(translateNow)
        if (touching) translateOnLift = true else main.postDelayed(translateNow, 450)
    }

    /** The translation was closed, so the text it belonged to is let go too. */
    fun endHeld() {
        following = false
        main.removeCallbacks(translateNow)
        (webView as? PageView)?.closeTextMenu()
    }

    /** Hands the selected text to the app. [byItself] leaves boxes you type in alone, so holding there still edits. */
    private fun translateHeld(byItself: Boolean = false) {
        val wv = webView ?: return
        wv.evaluateJavascript(HeldScript.SELECTED) { raw ->
            val o = runCatching { org.json.JSONObject(raw) }.getOrNull()
            if (byItself) {
                val none = o == null || o.optBoolean("editable")
                if (!none) {
                    // The text stays selected, so it can be stretched over more lines.
                    following = true
                    sendHeld(o, live = true)
                } else if (!following) (wv as? PageView)?.showTextMenu()
                // Tapping the page lets go of the text. Using the card can too, and that must not close it.
                else if (touching || android.os.SystemClock.uptimeMillis() - touchUpAt < 1500) {
                    following = false
                    host.emit(id, "translateEnd")
                } else host.emit(id, "translateStay")
                return@evaluateJavascript
            }
            // Its menu floats above everything in the app, so it would cover the translation.
            (wv as? PageView)?.closeTextMenu()
            sendHeld(o)
        }
    }

    /** Hands over the words of the link last held. */
    fun translateLink() {
        webView?.evaluateJavascript(HeldScript.link(spotX, spotY)) { raw -> sendHeld(runCatching { org.json.JSONObject(raw) }.getOrNull()) }
    }

    /** Where the selected text shows, in window pixels, no further than the page's own edges. */
    private fun heldBox(o: org.json.JSONObject?): Map<String, Any?> {
        val b = o?.optJSONArray("box") ?: return emptyMap()
        val wv = webView ?: return emptyMap()
        val at = IntArray(2)
        wv.getLocationInWindow(at)
        val k = refresh.scaleX
        fun x(i: Int) = at[0] + b.optDouble(i).coerceIn(0.0, 1.0) * wv.width * k
        fun y(i: Int) = at[1] + b.optDouble(i).coerceIn(0.0, 1.0) * wv.height * k
        return mapOf("left" to x(0), "top" to y(1), "right" to x(2), "bottom" to y(3))
    }

    private fun sendHeld(o: org.json.JSONObject?, live: Boolean = false) = host.emit(
        id, "translate", mapOf("live" to live) + heldBox(o) +
        mapOf("text" to o?.optString("text"), "around" to o?.optString("around"), "at" to (o?.optInt("at") ?: 0)) + touchPoint(),
    )

    /** Loads the page again without using anything saved. */
    fun hardReload() {
        val wv = webView ?: return
        wv.settings.cacheMode = WebSettings.LOAD_NO_CACHE
        wv.reload()
    }

    private fun onMouseMessage(data: String?) {
        val o = runCatching { org.json.JSONObject(data ?: return) }.getOrNull() ?: return
        fun text(k: String) = o.optString(k).ifEmpty { null }
        when (o.optString("k")) {
            "pin" -> host.emit(id, "pin", mapOf("note" to o.optString("id"), "do" to o.optString("do"), "on" to o.optBoolean("on"), "dx" to o.optInt("dx"), "dy" to o.optInt("dy")))
            "part" -> host.emit(id, "part", mapOf("part" to data))
            "menu" -> if (pinPick == null) host.emit(id, "contextMenu", mapOf(
                "mouse" to true, "link" to text("link"), "image" to text("image"), "text" to text("text"), "editable" to o.optBoolean("editable"),
            ) + touchPoint())
            "sel" -> selectionMoved()
            "mid" -> host.emit(id, "middle", mapOf("mods" to o.optString("m")))
            "open" -> text("link")?.let { host.emit(id, "newTab", mapOf("url" to it, "secure" to secure, "background" to o.optBoolean("back"))) }
            "drag" -> text("link")?.let { link -> webView?.let { startLinkDrag(it, link) } }
        }
    }

    /** Hears which spot was tapped while someone picks a part of the page for a note. Scrolling still works meanwhile. */
    var pinPick: ((fx: Float, fy: Float) -> Unit)? = null
    /** What the page was last told of its notes. Nothing is ever sent to a page that has none. */
    private var pinsTold: String? = null

    /** Shows the notes that hang on parts of this page, or takes them down. */
    fun sendPins() {
        val to = linkMain ?: return
        val now = currentUrl?.takeIf { it.startsWith("http") }?.let { host.pinsFor?.invoke(it, webView?.width ?: 0) }
        if (now == pinsTold) return
        pinsTold = now
        runCatching { to.postMessage(now ?: NO_PINS) }
    }

    /** Asks the page's script for something about picking or showing notes. False when the page has none of our scripts. */
    fun askPins(what: org.json.JSONObject): Boolean = linkMain != null && runCatching { linkMain?.postMessage(what.toString()) }.isSuccess

    /** Where the last press was on the page, as shares of what's in view. */
    val pressed: Pair<Float, Float> get() = spotX to spotY

    // Every frame of the page, so a link inside one opens behind too. The page's own never makes room for others.
    private var linkMain: androidx.webkit.JavaScriptReplyProxy? = null
    private val linkFrames = ArrayDeque<androidx.webkit.JavaScriptReplyProxy>()
    private fun greet(isMain: Boolean, frame: androidx.webkit.JavaScriptReplyProxy) {
        if (isMain) { linkMain = frame; pinsTold = null; tellZoom() } else { linkFrames += frame; if (linkFrames.size > 24) linkFrames.removeFirst() }
        if (Prefs.linksBehind) runCatching { frame.postMessage("1") }
        if (Prefs.middleGlide) runCatching { frame.postMessage("m1") }
        if (isMain) sendPins()
    }

    /** Tells the page whether a tap on a link opens it in a tab behind, and whether the middle button scrolls. */
    fun tellLinks() {
        for (f in linkFrames + listOfNotNull(linkMain)) runCatching {
            f.postMessage(if (Prefs.linksBehind) "1" else "0")
            f.postMessage(if (Prefs.middleGlide) "m1" else "m0")
        }
    }

    val currentUrl: String? get() = webView?.url ?: lastUrl

    /**
     * True when the tab never showed a page of its own: a new tab a link opened
     * only to start a download. Read it on the main thread.
     */
    val showsNoPage: Boolean
        get() {
            val wv = webView ?: return true
            val url = wv.url
            return url.isNullOrBlank() || url == "about:blank" || wv.copyBackForwardList().size == 0
        }

    private fun create() {
        if (!secure) HomeJar.roomier()
        val activity = host.activity
        val wv = PageView(activity, { textButtons() }, { translatesByItself() }, { MediaCenter.holds(id) }) { textHeld() }
        if (secure && Features.multiProfile) {
            profileName = "$SECURE_PREFIX${id}_$generation"
            ProfileStore.getInstance().getOrCreateProfile(profileName)
            WebViewCompat.setProfile(wv, profileName)
        } else {
            HomeJar.wear(wv)
            profileName = HomeJar.name
        }

        wv.settings.apply {
            javaScriptEnabled = Prefs.javaScript
            domStorageEnabled = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            mediaPlaybackRequiresUserGesture = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            textZoom = Prefs.textZoom
            setGeolocationEnabled(true)
        }
        told = deviceFor(null)
        applyUserAgent(wv)
        applyDesktopView(wv)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            // Safe Browsing checks URL hashes with Google; secure tabs skip it.
            WebSettingsCompat.setSafeBrowsingEnabled(wv.settings, !shielded)
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            // Don't tell sites which app is browsing (X-Requested-With header).
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(wv.settings, emptySet())
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            runCatching { WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, Prefs.darkPages) }
        }
        // Going back shows the earlier page at once from memory, the way Chrome does,
        // instead of loading it again. Normal tabs only: secure tabs keep nothing.
        if (!secure && WebViewFeature.isFeatureSupported(WebViewFeature.BACK_FORWARD_CACHE)) {
            runCatching { WebSettingsCompat.setBackForwardCacheEnabled(wv.settings, true) }
            // A few pages, for ten minutes, where the page engine lets the app choose. Each is a whole live page in memory.
            @Suppress("OPT_IN_USAGE", "RestrictedApi")
            if (WebViewFeature.isFeatureSupported(WebViewFeature.BACK_FORWARD_CACHE_SETTINGS_EXPERIMENTAL_V3)) runCatching {
                WebSettingsCompat.getBackForwardCacheSettings(wv.settings).apply { maxPagesInCache = 3; timeoutSeconds = 600 }
            }
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !(shielded || Prefs.blockThirdPartyCookies))

        if (Features.documentStart) {
            val options = PrivacyScript.Options(
                seed = Random.nextInt(),
                fingerprint = secure || Prefs.fingerprintAllTabs,
                blockWebRtc = shielded && Prefs.blockWebRtcSecure,
                spoofLocation = shielded && Prefs.spoofLocationSecure,
                latitude = Prefs.latitude,
                longitude = Prefs.longitude,
                cores = if (Random.nextBoolean()) 4 else 8,
            )
            WebViewCompat.addDocumentStartJavaScript(wv, PrivacyScript.build(options), setOf("*"))
            WebViewCompat.addDocumentStartJavaScript(wv, NO_HOLD_DRAG_SCRIPT, setOf("*"))
            if (Prefs.forceZoom) WebViewCompat.addDocumentStartJavaScript(wv, FORCE_ZOOM_SCRIPT, setOf("*"))
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                // WebView ignores <a download> and just opens the file; send those links to Files instead.
                WebViewCompat.addWebMessageListener(wv, DOWNLOAD_BRIDGE, setOf("*")) { view, message, _, _, _ ->
                    onDownloadLink(view, message.data)
                }
                WebViewCompat.addDocumentStartJavaScript(wv, DOWNLOAD_SCRIPT, setOf("*"))
                WebViewCompat.addWebMessageListener(wv, SCROLL_BRIDGE, setOf("*")) { _, message, _, _, _ ->
                    pageScrolled = message.data == "1"
                }
                WebViewCompat.addDocumentStartJavaScript(wv, SCROLL_SCRIPT, setOf("*"))
                // A mouse: right click menus, and middle or Ctrl clicks that open links in new tabs.
                WebViewCompat.addWebMessageListener(wv, MOUSE_BRIDGE, setOf("*")) { _, message, _, isMain, reply ->
                    if (message.data?.contains("\"hello\"") == true) greet(isMain, reply) else onMouseMessage(message.data)
                }
                WebViewCompat.addDocumentStartJavaScript(wv, MOUSE_SCRIPT, setOf("*"))
                // Videos: a download button on each one, and "Download video" when you hold one.
                WebViewCompat.addWebMessageListener(wv, VIDEO_BRIDGE, setOf("*")) { _, message, _, isMain, reply ->
                    if (message.data?.contains("\"hello\"") == true) {
                        if (isMain) videoMain = reply
                        videoReplies.add(reply)
                        if (videoReplies.size > 24) videoReplies.removeAt(0)
                    }
                    onVideoMessage(message.data, reply)
                }
                WebViewCompat.addDocumentStartJavaScript(wv, VideoScript.SCRIPT, setOf("*"))
                // Ad hiding and the tap check for pop-ups.
                WebViewCompat.addWebMessageListener(wv, AD_BRIDGE, setOf("*")) { _, message, _, _, reply ->
                    onAdMessage(message.data, reply)
                }
                WebViewCompat.addDocumentStartJavaScript(wv, VideoScript.ADS, setOf("*"))
                // Audio and video playing: the media notification and playing on in the background.
                WebViewCompat.addWebMessageListener(wv, MediaCenter.BRIDGE, setOf("*")) { _, message, _, _, reply ->
                    MediaCenter.onMessage(this@TabHolder, message.data, reply)
                }
                WebViewCompat.addDocumentStartJavaScript(wv, MediaCenter.SCRIPT, setOf("*"))
            }
        }

        webView = wv
        host.ext.prepare(this, fresh = true)
        addRecentFixes(wv)
        used = false
        wv.webViewClient = Client()
        wv.webChromeClient = Chrome()
        wv.setFindListener { active, count, done ->
            host.emit(id, "find", mapOf("active" to active, "count" to count, "done" to done))
        }
        wv.setDownloadListener { url, userAgent, disposition, mime, length ->
            host.downloads.start(id, url, userAgent, disposition, mime, length, cookieFor(url))
        }
        // A right click's menu comes from the page script instead, which knows more about the spot.
        wv.setOnCreateContextMenuListener { _, _, _ -> if (pinPick != null) return@setOnCreateContextMenuListener; if (!mouseDown || !mouseScripts) onContextMenu(wv) }
        wv.setOnHoverListener { v, ev ->
            pinPick?.let { askPins(org.json.JSONObject().put("k", "over").put("x", (ev.x / v.width).toDouble()).put("y", (ev.y / v.height).toDouble())); return@setOnHoverListener false }
            val p = picker ?: return@setOnHoverListener false
            p.over((ev.x / v.width).coerceIn(0f, 1f), (ev.y / v.height).coerceIn(0f, 1f))
            true
        }
        val where = IntArray(2)
        // Mouse buttons come this way too, even when a menu lies over the page and takes the touch.
        var blocked = false
        wv.setOnGenericMotionListener { v, ev ->
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_BUTTON_PRESS -> {
                    v.getLocationInWindow(where)
                    val x = where[0] + ev.x * refresh.scaleX
                    val y = where[1] + ev.y * refresh.scaleX
                    val right = ev.actionButton == android.view.MotionEvent.BUTTON_SECONDARY
                    blocked = host.covered?.invoke(x, y, right) == true
                    if (right && !blocked) {
                        // The page's menu opens here, not where the last press it was told of was.
                        mouseDown = true
                        spotX = (ev.x / v.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        spotY = (ev.y / v.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        touchX = x
                        touchY = y
                    }
                    blocked
                }
                android.view.MotionEvent.ACTION_BUTTON_RELEASE -> blocked
                else -> false
            }
        }
        wv.setOnTouchListener { v, ev ->
            picker?.let { p ->
                val fx = (ev.x / v.width).coerceIn(0f, 1f)
                val fy = (ev.y / v.height).coerceIn(0f, 1f)
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_MOVE -> p.over(fx, fy)
                    android.view.MotionEvent.ACTION_UP -> p.pick(fx, fy)
                }
                return@setOnTouchListener true
            }
            // A tap picks a part for a note, and the page never hears that it was one.
            pinPick?.let { p ->
                val mouse = ev.getToolType(0) == android.view.MotionEvent.TOOL_TYPE_MOUSE
                if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) { touchX = ev.x; touchY = ev.y }
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP && ev.eventTime - ev.downTime < 600 && kotlin.math.hypot(ev.x - touchX, ev.y - touchY) < 12f * v.resources.displayMetrics.density) {
                    if (!mouse) android.view.MotionEvent.obtain(ev).let { c -> c.action = android.view.MotionEvent.ACTION_CANCEL; v.onTouchEvent(c); c.recycle() }
                    p((ev.x / v.width).coerceIn(0f, 1f), (ev.y / v.height).coerceIn(0f, 1f))
                    return@setOnTouchListener true
                }
                return@setOnTouchListener mouse
            }
            // A page shown at a test size is drawn smaller, and its touches count in its own size.
            val sx = refresh.scaleX
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    touching = true
                    heldLink = null
                    v.getLocationInWindow(where)
                    mouseDown = ev.getToolType(0) == android.view.MotionEvent.TOOL_TYPE_MOUSE
                    spotX = (ev.x / v.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    spotY = (ev.y / v.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    touchX = where[0] + ev.x * sx
                    touchY = where[1] + ev.y * sx
                    fingerX = touchX
                    fingerY = touchY
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    v.getLocationInWindow(where)
                    fingerX = where[0] + ev.x * sx
                    fingerY = where[1] + ev.y * sx
                    val link = heldLink
                    // Only a clear move after the menu is up drags the link: a finger
                    // that wobbles while holding still just gets the menu.
                    if (link != null && System.currentTimeMillis() - linkHeldAt > 150) {
                        val dx = fingerX - heldX
                        val dy = fingerY - heldY
                        val far = 48f * v.resources.displayMetrics.density
                        if (dx * dx + dy * dy > far * far) {
                            heldLink = null
                            startLinkDrag(v, link)
                            return@setOnTouchListener true
                        }
                    }
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    heldLink = null
                    touching = false
                    // A tap may have let the text go, and a scroll has moved it.
                    if (translateOnLift || following) liftToTranslate()
                    touchUpAt = android.os.SystemClock.uptimeMillis()
                    if (ev.actionMasked == android.view.MotionEvent.ACTION_UP && kotlin.math.hypot(where[0] + ev.x * sx - touchX, where[1] + ev.y * sx - touchY) < 12f * v.resources.displayMetrics.density) pictureAtTap()
                }
            }
            false
        }
        // The bars go by the finger (see PullRefresh), but only once the page itself scrolls with it.
        wv.setOnScrollChangeListener { _, _, y, _, oldY ->
            sendRead()
            host.slide(id)?.scrolled(y - oldY, y, wv.pageBelow(), android.os.SystemClock.uptimeMillis())
        }
        // Turned, split or beside a pinned panel: the zoom goes by the new width.
        wv.addOnLayoutChangeListener { _, l, _, right, _, oldL, _, oldR, _ -> if (right - l != oldR - oldL) wv.post { if (webView === wv) tellZoom() } }
        val pageDrop = PageDrop(host, wv)
        wv.setOnDragListener { _, event -> pageDrop.onDrag(event) }
        refresh.addView(wv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        webView = wv
    }

    /** What the page that's open, or on its way, is told this is. */
    private var told = Device.PHONE

    /** Sites that were seen to check for robots. A secure tab has its own, and no one else hears of them. */
    private val checks get() = if (secure) ownChecks ?: newChecks().also { ownChecks = it } else openChecks
    private var ownChecks: SiteChecks? = null

    private fun deviceFor(url: String?): Device {
        if (!desktop) return Device.PHONE
        val at = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: return Device.COMPUTER
        return if (SignInPages.asPhone(at)) Device.PHONE else checks.device(com.zr.securify.net.AdFilter.site(at))
    }

    /** Says what [url] should be told this is; true when that's different from before. Not while a page loads: WebView would open that one again. */
    private fun fitAgent(wv: WebView, url: String?): Boolean {
        val device = deviceFor(url)
        if (device == told) return false
        told = device
        applyUserAgent(wv)
        return true
    }

    /**
     * The page at [url] checks for robots. In desktop view it's opened again with the true answer to what this is, at
     * once when the [whole] page is the check or nobody has touched it yet. Otherwise something typed could be lost,
     * so they're told instead.
     */
    private fun checked(view: WebView, url: String, whole: Boolean) {
        if (webView !== view || !desktop || !url.startsWith("http")) return
        val at = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: return
        if (SignInPages.asPhone(at)) return
        checks.seen(com.zr.securify.net.AdFilter.site(at), url, told, System.currentTimeMillis())
        if (deviceFor(url) == told) return
        if (!whole && (touching || touchUpAt > pageAt || android.os.SystemClock.uptimeMillis() - pageAt > 10_000)) {
            host.emit(id, "siteCheck")
            return
        }
        view.stopLoading()
        fitAgent(view, url)
        view.loadUrl(SiteChecks.plain(url))
    }

    /** When the page began to open, and the page whose check was last acted on. */
    private var pageAt = 0L
    @Volatile private var checkedOn: String? = null

    private fun applyUserAgent(wv: WebView) {
        val desktop = told == Device.COMPUTER
        wv.settings.userAgentString = UserAgents.build(UserAgents.chromeMajor(host.activity), told)
        wv.settings.useWideViewPort = true
        wv.settings.loadWithOverviewMode = true
        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            val major = UserAgents.chromeMajor(host.activity)
            val brands = listOf(
                UserAgentMetadata.BrandVersion.Builder().setBrand("Chromium").setMajorVersion(major)
                    .setFullVersion("$major.0.0.0").build(),
                UserAgentMetadata.BrandVersion.Builder().setBrand("Not_A Brand").setMajorVersion("24")
                    .setFullVersion("24.0.0.0").build(),
            )
            val meta = UserAgentMetadata.Builder()
                .setBrandVersionList(brands)
                .setFullVersion("$major.0.0.0")
                .setPlatform(if (desktop) "Linux" else "Android")
                .setPlatformVersion(if (desktop) "" else "10.0.0")
                .setModel("")
                .setMobile(told == Device.PHONE)
                // The same computer as in the name above, as Chrome's own desktop site says it.
                .setArchitecture(if (desktop) "x86" else "")
                .setBitness(if (desktop) 64 else UserAgentMetadata.BITNESS_DEFAULT)
                .build()
            WebSettingsCompat.setUserAgentMetadata(wv.settings, meta)
        }
    }

    private fun onDownloadLink(view: WebView, data: String?) {
        data ?: return
        try {
            val o = org.json.JSONObject(data)
            val url = o.optString("url")
            if (url.isBlank()) return
            val name = o.optString("name").replace("\"", "").replace("/", "_").trim().takeIf { it.isNotEmpty() }
            val disposition = name?.let { "attachment; filename=\"$it\"" }
            val mime = if (url.startsWith("data:")) url.substring(5).substringBefore(',').substringBefore(';').ifBlank { null } else null
            val cookie = if (url.startsWith("http")) cookieFor(url) else null
            val ua = view.settings.userAgentString
            if (o.optBoolean("maybe")) {
                val blank = o.optBoolean("blank")
                host.downloads.whatIs(url, ua, cookie, proxyKey) { type ->
                    if (type == null || type.startsWith("text/html") || type.startsWith("application/xhtml")) {
                        // A page after all: open it the way the link meant.
                        if (blank) host.emit(id, "newTab", mapOf("url" to url, "secure" to secure)) else load(url)
                    } else {
                        host.downloads.start(id, url, ua, disposition, type.substringBefore(';').trim(), -1, cookie)
                    }
                }
                return
            }
            host.downloads.start(id, url, ua, disposition, mime, -1, cookie)
        } catch (_: Exception) {
        }
    }

    fun cookieFor(url: String): String? = try {
        if (profileName != DEFAULT_PROFILE && Features.multiProfile) {
            ProfileStore.getInstance().getProfile(profileName)?.cookieManager?.getCookie(url)
        } else {
            CookieManager.getInstance().getCookie(url)
        }
    } catch (e: Exception) {
        null
    }

    /** Where this tab's cookies live. */
    fun cookieJar(): CookieManager = (if (profileName != DEFAULT_PROFILE && Features.multiProfile) ProfileStore.getInstance().getProfile(profileName)?.cookieManager else null) ?: CookieManager.getInstance()

    /** Settings that change open tabs at once: pull to refresh and its colour. */
    fun applyLivePrefs() {
        webView?.settings?.textZoom = Prefs.textZoom
        refresh.isEnabled = Prefs.pullToRefresh
        refresh.setColorSchemeColors(Prefs.accentColor)
    }

    /** This tab's page zoom from the zoom buttons. The text size in Settings is a thing of its own, and both count. */
    private var zoomPercent = 100
    // Once a page was zoomed it keeps being told, as it may come back from memory at an older size.
    private var zoomUsed = false

    /**
     * Zooms the whole page: it's laid out for a narrower or wider screen and drawn to fit, so
     * everything grows and lines wrap again, unlike a pinch that only magnifies. [step] is 1 for
     * bigger, -1 for smaller, 0 for full size (which also undoes a pinch) and null just to ask.
     * Returns the size.
     */
    fun zoomPage(step: Int?): Int {
        when {
            step == null -> return zoomPercent
            step > 0 -> zoomPercent = ZOOM_STEPS.firstOrNull { it > zoomPercent } ?: zoomPercent
            step < 0 -> zoomPercent = ZOOM_STEPS.lastOrNull { it < zoomPercent } ?: zoomPercent
            else -> {
                zoomPercent = 100
                webView?.let { var n = 0; while (n++ < 30 && it.zoomOut()) {} }
            }
        }
        if (zoomPercent != 100) zoomUsed = true
        tellZoom()
        return zoomPercent
    }

    /** Lays the open page out for the zoom and the room it has now. */
    private fun tellZoom() {
        val wv = webView ?: return
        if (!zoomUsed || wv.width <= 0) return
        val room = wv.width / wv.resources.displayMetrics.density
        wv.evaluateJavascript("$ZOOM_SCRIPT(${zoomPercent / 100f},$room,${Prefs.forceZoom})", null)
    }

    /** The page being opened, and what went wrong with it if it failed. WebView then has its own error page open. */
    @Volatile private var asked: String? = null
    private var failure: com.zr.securify.net.PageProblem? = null
    private var failedAt = 0L

    /** Something else is being opened, so an earlier failure no longer counts. */
    fun fresh() { failure = null }

    // ---- Pictures of earlier pages ----

    /** Normal tabs only, in memory only. */
    fun forgetShots() {
        host.pastShots.forget(id)
        if (host.tapShot?.tab == id) host.tapShot = null
    }

    /**
     * Takes a picture of the page about to be left. From the screen when [quick], which costs nothing
     * while the page waits for the next one; by drawing it again when something may lie over it.
     */
    private fun pictureOfThis(quick: Boolean) {
        val wv = webView ?: return
        if (secure || failure != null || wv.width <= 0 || wv.height <= 0 || !wv.isAttachedToWindow || !wv.isShown || resting) return
        val list = wv.copyBackForwardList()
        val at = list.currentIndex
        val url = list.currentItem?.url ?: return
        if (host.tapShot?.tab == id) host.tapShot = null
        if (!quick || underSomething(wv)) {
            snapshot(half = true)?.let { host.pastShots.put(id, at, url, it) }
            return
        }
        copyScreen(wv) { host.pastShots.put(id, at, url, it) }
    }

    private fun underSomething(wv: WebView): Boolean =
        host.covered?.let { c -> val w = IntArray(2); wv.getLocationInWindow(w); c(w[0] + wv.width / 2f, w[1] + wv.height / 2f, false) } == true

    private var looked = 0L

    /**
     * Keeps the page as the screen shows it now, for when its tab is opened again. Copied from the screen, so it
     * doesn't hold anything up. [got] is told null when that can't be done, like with something lying over the page.
     */
    fun look(got: (Bitmap?) -> Unit = {}) {
        val wv = webView
        if (wv == null || !showing || secure || failure != null || wv.width <= 0 || wv.height <= 0 || !wv.isAttachedToWindow || !wv.isShown) return got(null)
        val list = wv.copyBackForwardList()
        val at = list.currentIndex
        val url = list.currentItem?.url ?: return got(null)
        val now = android.os.SystemClock.uptimeMillis()
        if (underSomething(wv)) {
            // An old picture could be of another place on the page.
            if (now - looked > 15_000) host.pastShots.drop(id, at)
            return got(null)
        }
        copyScreen(wv, { got(null) }) { looked = now; host.pastShots.put(id, at, url, it); got(it) }
    }

    /** A small picture for lists of tabs and pages, as a JPEG. */
    fun small(got: (ByteArray?) -> Unit) = look { bmp ->
        if (bmp == null) got(capture())
        else host.pictures.execute {
            val jpeg = runCatching {
                val tiny = Bitmap.createScaledBitmap(bmp, (bmp.width * 0.6f).toInt().coerceAtLeast(1), (bmp.height * 0.6f).toInt().coerceAtLeast(1), true)
                ByteArrayOutputStream().also { tiny.compress(Bitmap.CompressFormat.JPEG, 60, it) }.toByteArray()
            }.getOrNull()
            main.post { got(jpeg) }
        }
    }

    /** The page for the moment after its tab closed. From the screen when that's quick, or else drawn once more. */
    fun lastFrame(): Bitmap? {
        val wv = webView ?: return null
        if (!showing || wv.width <= 0 || wv.height <= 0 || !wv.isAttachedToWindow || !wv.isShown || underSomething(wv)) return snapshot()
        val spot = IntArray(2).also { wv.getLocationInWindow(it) }
        return runCatching {
            val bmp = Bitmap.createBitmap(wv.width, wv.height, Bitmap.Config.RGB_565)
            val done = java.util.concurrent.CountDownLatch(1)
            var ok = false
            android.view.PixelCopy.request(host.activity.window, android.graphics.Rect(spot[0], spot[1], spot[0] + wv.width, spot[1] + wv.height), bmp, { r ->
                ok = r == android.view.PixelCopy.SUCCESS
                done.countDown()
            }, host.copies)
            bmp.takeIf { done.await(60, java.util.concurrent.TimeUnit.MILLISECONDS) && ok }
        }.getOrNull() ?: snapshot()
    }

    private fun copyScreen(wv: WebView, none: () -> Unit = {}, got: (Bitmap) -> Unit) {
        val spot = IntArray(2).also { wv.getLocationInWindow(it) }
        val bmp = Bitmap.createBitmap((wv.width / 2).coerceAtLeast(1), (wv.height / 2).coerceAtLeast(1), Bitmap.Config.RGB_565)
        runCatching {
            android.view.PixelCopy.request(host.activity.window, android.graphics.Rect(spot[0], spot[1], spot[0] + wv.width, spot[1] + wv.height), bmp, { r ->
                if (r == android.view.PixelCopy.SUCCESS && webView === wv && !secure) got(bmp) else none()
            }, main)
        }.onFailure { none() }
    }

    /**
     * Sites that change pages by script say so only once it's done, and a link may open a tab over this one.
     * So a tap keeps what was tapped, and [keepTapped] puts it away if that led somewhere.
     */
    private fun pictureAtTap() {
        val wv = webView ?: return
        val now = android.os.SystemClock.uptimeMillis()
        if (secure || failure != null || wv.width <= 0 || wv.height <= 0 || !wv.isAttachedToWindow || !wv.isShown || resting) return
        if (host.tapShot?.let { it.tab == id && now - it.time < 300 } == true || host.covered?.invoke(touchX, touchY, false) == true) return
        val at = wv.copyBackForwardList().currentIndex
        copyScreen(wv) { host.tapShot = TapShot(id, at, now, it) }
    }

    /** [on]: how many pages on from the tapped one this tab is now. */
    private fun keepTapped(on: Int) {
        val s = host.tapShot?.takeIf { it.tab == id && android.os.SystemClock.uptimeMillis() - it.time < 5000 } ?: return
        val list = webView?.copyBackForwardList() ?: return
        if (secure || list.currentIndex != s.at + on) return
        list.at(s.at)?.url?.let { host.pastShots.put(id, s.at, it, s.shot) }
        host.tapShot = null
    }

    /** This tab as it was when a link in it opened another one. */
    fun lastLook(): Bitmap? {
        val l = webView?.copyBackForwardList() ?: return null
        return host.pastShots.get(id, l.currentIndex, l.currentItem?.url)
    }

    /** The page Back goes to: its picture, if there is one. */
    fun backShot(): Bitmap? {
        val l = webView?.copyBackForwardList() ?: return null
        return host.pastShots.get(id, l.currentIndex - 1, l.at(l.currentIndex - 1)?.url)
    }

    /** Going back, until the earlier page is there. */
    private var backing = false
    private var backedAt = 0L
    private var backPictured = false

    /** Tells that the earlier page can be seen, a little later: its picture hides it still finding its place. */
    private fun seenSoon(view: WebView, url: String, wait: Long) {
        val which = backedAt
        main.postDelayed({ if (webView === view && backedAt == which) host.emit(id, "visible", mapOf("url" to url)) }, wait)
    }

    fun goForward() {
        fresh()
        pictureOfThis(quick = true)
        webView?.goForward()
    }

    /** Some steps at once: back when [by] is below zero. */
    fun goBy(by: Int) {
        if (by == -1) return goBack()
        fresh()
        pictureOfThis(quick = true)
        webView?.goBackOrForward(by)
    }

    /** The pages Back or Forward would come to, the nearest first. */
    fun pastPages(forward: Boolean): List<Map<String, Any?>> {
        val list = webView?.copyBackForwardList() ?: return emptyList()
        val steps = if (forward) 1..8 else (-1 downTo -8)
        return steps.mapNotNull { by -> (list.currentIndex + by).takeIf { it in 0 until list.size }?.let { list.getItemAtIndex(it) }?.let { mapOf("by" to by, "title" to (it.title ?: ""), "url" to (it.url ?: "")) } }
    }

    fun goBack() {
        val wv = webView ?: return
        fresh()
        if (!wv.canGoBack()) return
        val shot = backShot()
        val to = wv.copyBackForwardList().let { it.at(it.currentIndex - 1) }
        backing = true
        backedAt = System.currentTimeMillis()
        backPictured = shot != null
        if (shot != null) host.emit(id, "goingBack", mapOf("title" to to?.title, "url" to to?.url, "shot" to shot))
        wv.goBack()
    }

    /** Notes for the diagnostics why the engine loaded a page again instead of bringing it back from memory. Reasons only, no addresses. */
    private fun whyLoaded(view: WebView) {
        if (!backing) return
        backing = false
        if (secure) return
        view.evaluateJavascript("($WHY_LOADED)($backedAt)") { raw ->
            val why = runCatching { org.json.JSONTokener(raw ?: "null").nextValue() as? String }.getOrNull() ?: return@evaluateJavascript
            com.zr.securify.Diag.log("info", "page", if (why == "memory") "Back brought the page from memory" else "Back loaded the page again: ${why.take(300)}")
        }
    }

    /** A page was opened in this page view. */
    private var used = false

    /**
     * A new page view for this tab, for extensions that can't be put into one with a page in it. Its
     * back and forward pages come along. Opens [url], or the same page again.
     */
    private fun refit(url: String?) {
        val was = webView ?: return
        Steps.add("a tab gets a fresh page view for ${ host.ext.names(id).ifEmpty { "new extensions" }.takeIf { !secure } ?: "extensions" }")
        val here = currentUrl
        val past = android.os.Bundle()
        val kept = runCatching { was.saveState(past) }.getOrNull() != null
        destroyWebView()
        create()
        used = true
        if (kept) runCatching { webView?.restoreState(past) }
        val to = url ?: here ?: return
        // Bringing the past back opens the page it was on by itself.
        if (url != null || !kept) load(to, refit = false)
    }

    fun reload() {
        later?.let { return load(it) }
        if (used && failure == null && host.ext.prepare(this)) return refit(null)
        val wv = webView ?: return
        val missed = failure?.url
        fresh()
        // A page refused before it began leaves the one before it in place.
        if (missed != null && wv.url != missed) return load(missed)
        // A site that was seen to check for robots since it opened gets the new answer.
        wv.url?.let { if (deviceFor(it) != told) { wv.stopLoading(); fitAgent(wv, it) } }
        wv.reload()
    }

    private fun failed(url: String, error: Int, detail: String) {
        // The first thing that went wrong is the reason; stopping the page brings more.
        if (failure?.url == url) return
        val problem = com.zr.securify.net.PageProblem.of(
            url, error, detail, com.zr.securify.net.Online.now, com.zr.securify.net.Router.problemWith(android.net.Uri.parse(url).host),
        ) ?: return
        failure = problem
        failedAt = System.currentTimeMillis()
        refresh.isRefreshing = false
        if (problem.kind.passing) com.zr.securify.net.Online.doubt()
        host.emit(id, "failed", mapOf("problem" to problem))
    }

    fun load(url: String, cached: Boolean = false, refit: Boolean = true) {
        later = null
        if (used) pictureOfThis(quick = false)
        if (refit && used && host.ext.prepare(this)) return refit(url)
        used = true
        val clean = if (Prefs.stripTrackingParams) Prefs.stripTracking(url) else url
        lastUrl = clean
        asked = clean
        failure = null
        prepareSite(clean)
        // A tab reopened after the app restarts shows the saved copy of its page at once,
        // without waiting for the network; the next load goes back to normal.
        if (cached && !secure) webView?.settings?.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
        webView?.let {
            if (deviceFor(clean) != told) { it.stopLoading(); fitAgent(it, clean) }
            it.loadUrl(clean)
        }
        sleepUnseen(30_000)
    }

    /**
     * A tab opened behind goes to sleep once its page is there, or after a while if it never gets there. WebView takes
     * a page for one on the screen until it has been shown once, so its scripts, timers and adverts would run on
     * at full speed for as long as the tab waits. Loading carries on asleep, and [attached] wakes it.
     */
    private fun sleepUnseen(wait: Long) {
        val view = webView ?: return
        if (!showing) main.postDelayed({ if (webView === view && !showing && !MediaCenter.holds(id)) view.onPause() }, wait)
    }

    /** Turns secure mode on or off for this tab: a new WebView in the matching profile. */
    fun changeSecure(value: Boolean) {
        if (value == secure) return
        val url = currentUrl
        val old = profileName
        val wasSecure = secure
        forgetShots()
        destroyWebView()
        if (wasSecure) wipeProfile(old)
        ownChecks = null
        secure = value
        generation++
        create()
        if (url != null && url.startsWith("http")) load(url)
        host.emit(id, "nav", navState())
    }

    fun changeDesktop(value: Boolean, reload: Boolean = true) {
        desktop = value
        // Turning it off and on again starts over.
        if (!value) checks.forget()
        told = deviceFor(webView?.url)
        webView?.let { applyUserAgent(it); applyDesktopView(it); if (reload) it.reload() }
    }

    private var desktopScript: androidx.webkit.ScriptHandler? = null

    /**
     * Desktop view on every page the tab opens, not just the one it was turned on
     * for: pages that ask for a phone-width layout get a computer-width one.
     */
    private fun applyDesktopView(wv: WebView) {
        runCatching { desktopScript?.remove() }
        desktopScript = null
        if (desktop && Features.documentStart) {
            desktopScript = runCatching { WebViewCompat.addDocumentStartJavaScript(wv, DESKTOP_SCRIPT, setOf("*")) }.getOrNull()
        }
    }

    fun attached() {
        resting = false
        webView?.onResume()
        catchUp()
    }

    /** Opens the page that waited for the tab to be looked at. */
    fun catchUp() {
        val url = later ?: return
        if (host.away || !showing) return
        host.emit(id, "waking")
        load(url)
    }

    /** Another tab shows in its pane now, and this one waits behind it with its page still drawn. */
    fun rest(behind: Boolean) {
        if (!behind) return rest()
        if (resting || owner == null) return
        keepTapped(0)
        resting = true
        if (frame.hasFocus()) frame.clearFocus()
        if (!MediaCenter.holds(id)) webView?.onPause()
    }

    /** Memory is short: out of the window, so what it has drawn goes. The page itself stays. */
    fun letGo() {
        if (!resting) return
        (frame.parent as? android.view.ViewGroup)?.removeView(frame)
        owner = null
        detached()
    }

    fun detached() {
        resting = false
        keepTapped(0)
        // Media playing here carries on when you switch tabs or go to the home page.
        if (MediaCenter.holds(id)) host.park(frame) else webView?.onPause()
    }

    /** Its media is over: a page that isn't showing goes to sleep like any other. */
    fun rest() {
        if (showing) return
        host.unpark(frame)
        webView?.onPause()
    }

    /**
     * A picture for the video playing here: the frame the page sent, or when it may not read that,
     * the site's own picture, or what the screen shows at the video's place.
     */
    fun videoPicture(o: org.json.JSONObject, done: (Bitmap?) -> Unit) {
        val data = o.optString("data")
        val art = o.optString("art")
        val route = proxyKey
        val ua = webView?.settings?.userAgentString
        val page = webView?.url
        Thread {
            val bytes = runCatching {
                if (data.startsWith("data:image/") && data.length < 2_000_000) android.util.Base64.decode(data.substringAfter(','), android.util.Base64.DEFAULT)
                else if (art.startsWith("https://") || art.startsWith("http://")) {
                    val c = host.downloads.open(art, ua, null, page, route)
                    try { c.inputStream.use { readUpTo(it, 6_000_000) } } finally { c.disconnect() }
                } else null
            }.getOrNull()
            val bmp = bytes?.let(::smallPicture)
            main.post {
                if (bmp != null || !o.optBoolean("screen") || !showing) done(bmp)
                else copyScreen(o, 0) { shot -> done(shot?.let { b -> val k = 640f / maxOf(b.width, b.height); if (k < 1f) Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true) else b }) }
            }
        }.start()
    }

    private fun readUpTo(s: java.io.InputStream, most: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val part = ByteArray(16_384)
        while (true) {
            val n = s.read(part)
            if (n < 0) return out.toByteArray()
            out.write(part, 0, n)
            if (out.size() > most) return null
        }
    }

    /** Decodes a picture at about 640 pixels, so a huge one from a site can't fill the memory. */
    private fun smallPicture(bytes: ByteArray): Bitmap? = runCatching {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var by = 1
        while (maxOf(o.outWidth, o.outHeight) / by > 1280) by *= 2
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = by })
    }.getOrNull()

    /** Captures a small JPEG of what the tab shows, for the tab switcher. */
    /** The page as it looks right now, full size, to cover the pane for a moment after the tab closes. */
    fun snapshot(half: Boolean = false): Bitmap? {
        val wv = webView ?: return null
        if (wv.width <= 0 || wv.height <= 0 || !wv.isAttachedToWindow) return null
        return try {
            // Drawn small from the start: a quarter of the dots to fill, while someone waits for the next page.
            val part = if (half) 2 else 1
            val bmp = Bitmap.createBitmap((wv.width / part).coerceAtLeast(1), (wv.height / part).coerceAtLeast(1), Bitmap.Config.RGB_565)
            val canvas = Canvas(bmp)
            if (half) canvas.scale(0.5f, 0.5f)
            canvas.translate(-wv.scrollX.toFloat(), -wv.scrollY.toFloat())
            wv.draw(canvas)
            bmp
        } catch (e: Throwable) {
            null
        }
    }

    fun capture(): ByteArray? {
        val wv = webView ?: return null
        if (wv.width <= 0 || wv.height <= 0) return null
        val scale = 0.3f
        return try {
            val bmp = Bitmap.createBitmap((wv.width * scale).toInt().coerceAtLeast(1),
                (wv.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.RGB_565)
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            canvas.translate(-wv.scrollX.toFloat(), -wv.scrollY.toFloat())
            wv.draw(canvas)
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 60, out)
            bmp.recycle()
            out.toByteArray()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Secure tab: throw away the whole identity (profile data, fingerprint
     * seed, Tor circuits) and start a fresh one. Normal tab: wipe this site's
     * data. Then reload the page if asked.
     */
    fun reset(reload: Boolean, done: () -> Unit) {
        forgetShots()
        val url = currentUrl
        if (secure) {
            val old = profileName
            destroyWebView()
            wipeProfile(old)
            generation++
            create()
            host.newIdentityForReset()
            if (reload && url != null && url.startsWith("http")) load(url)
            host.emit(id, "nav", navState())
            done()
        } else {
            clearSite(url) {
                if (reload) webView?.reload()
                done()
            }
        }
    }

    fun clearSite(url: String?, done: () -> Unit) {
        forgetShots()
        if (url == null || !url.startsWith("http")) return done()
        val storage = storage()
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            try {
                WebStorageCompat.deleteBrowsingDataForSite(storage, url) { done() }
                return
            } catch (e: Exception) {
                // Fall through to the older, partial clean-up.
            }
        }
        val origin = Uri.parse(url).let { "${it.scheme}://${it.host}" }
        storage.deleteOrigin(origin)
        webView?.clearCache(true)
        done()
    }

    private fun storage(): WebStorage = if (profileName != DEFAULT_PROFILE && Features.multiProfile) {
        ProfileStore.getInstance().getProfile(profileName)?.webStorage ?: WebStorage.getInstance()
    } else {
        WebStorage.getInstance()
    }

    private fun wipeProfile(name: String) {
        if (name == DEFAULT_PROFILE || !Features.multiProfile) {
            // No separate profile on this WebView version: wipe the shared data instead.
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
                WebStorageCompat.deleteBrowsingData(WebStorage.getInstance()) {}
            } else {
                WebStorage.getInstance().deleteAllData()
                CookieManager.getInstance().removeAllCookies(null)
            }
            return
        }
        val profile = ProfileStore.getInstance().getProfile(name) ?: return
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            WebStorageCompat.deleteBrowsingData(profile.webStorage) {}
        } else {
            profile.webStorage.deleteAllData()
            profile.cookieManager.removeAllCookies(null)
        }
        // The profile folder itself is deleted on the next app start (Android
        // can't delete a profile that was loaded in this run).
    }

    /** Logs in to the app's own proxy (Tor per tab). Returns false for any other login. */
    private fun answerProxyLogin(handler: HttpAuthHandler, authHost: String?, realm: String?): Boolean {
        val h = authHost.orEmpty()
        val local = h.startsWith("127.0.0.1") || h.startsWith("localhost")
        if (!local || realm != PROXY_REALM) return false
        handler.proceed(proxyKey, "x")
        return true
    }

    /**
     * A second page view for this tab, like reader mode's: the same cookies, route and name to sites,
     * and nothing from the page's own scripts. [onLink] gets links tapped in it.
     */
    fun sideView(onLink: (String) -> Unit): WebView {
        val wv = WebView(host.activity)
        if (profileName != DEFAULT_PROFILE) WebViewCompat.setProfile(wv, profileName)
        wv.settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        applyUserAgent(wv)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(wv.settings, emptySet())
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, false)
        wv.webViewClient = object : WebViewClient() {
            override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, authHost: String?, realm: String?) {
                if (!answerProxyLogin(handler, authHost, realm)) handler.cancel()
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url.toString()
                if (request.hasGesture() && u.startsWith("http")) onLink(u)
                return true
            }
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                if (Blocklist.isBlocked(request.url.host)) WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0))) else null
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean = true
        }
        return wv
    }

    /** The site's icon, for the media notification. */
    var icon: Bitmap? = null

    fun close() {
        forgetShots()
        MediaCenter.tabGone(id)
        host.unpark(frame)
        val old = profileName
        destroyWebView()
        if (secure) wipeProfile(old)
    }

    private fun destroyWebView() {
        // The site scripts belonged to that page view.
        siteScripts.clear()
        siteScriptsVersion = -1
        host.ext.detach(id)
        webView?.let {
            it.stopLoading()
            refresh.removeView(it)
            refresh.isRefreshing = false
            it.webChromeClient = null
            it.destroy()
        }
        webView = null
        // The pull-to-refresh layout remembers its first page for good, so a new
        // page put in the old one never gets a size and shows white. Start a new one.
        frame.removeView(refresh)
        refresh = newRefresh()
        frame.addView(refresh, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        applyPageSize()
        applyLivePrefs()
    }

    fun navState(): Map<String, Any?> {
        val wv = webView
        return mapOf(
            "url" to (wv?.url ?: lastUrl),
            "title" to if (failure != null) "" else wv?.title,
            "failed" to (failure != null),
            "canBack" to (wv?.canGoBack() ?: false),
            "canForward" to (wv?.canGoForward() ?: false),
            "index" to (wv?.copyBackForwardList()?.currentIndex ?: -1),
            "secure" to secure,
        )
    }

    /** A link another app opens, not a page. */
    private fun opensElsewhere(url: String): Boolean {
        val scheme = url.substringBefore(':', "").lowercase()
        return scheme.isNotEmpty() && scheme !in setOf("http", "https", "about", "data", "blob", "javascript", "file", "content", "view-source")
    }

    /**
     * A new window is taken for a pop-up ad when the filter lists name it, or
     * when it goes to another site and the tap that opened it wasn't on a real
     * link or button (the "tap anywhere opens an ad" trick).
     */
    private fun popupLooksLikeAd(url: String): Boolean {
        if (com.zr.securify.net.AdFilter.popupBlocked(url, pageHost)) return true
        if (!Prefs.strictPopups) return false
        val to = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: return false
        if (pageHost.isEmpty() || com.zr.securify.net.AdFilter.site(to) == com.zr.securify.net.AdFilter.site(pageHost)) return false
        val recent = System.currentTimeMillis() - tapAt < 2000
        // No tap seen at all: the page couldn't report it, so let it through.
        if (tapAt == 0L) return false
        return !(recent && tapReal)
    }

    private fun touchPoint(): Map<String, Any?> = mapOf("x" to touchX.toDouble(), "y" to touchY.toDouble())

    /** The video the page reported as held just now, if any. */
    private fun recentVideo(): String? = heldVideo?.takeIf { System.currentTimeMillis() - heldAt < 1500 }

    private fun onContextMenu(wv: WebView) {
        val hit = wv.hitTestResult
        val video = recentVideo()
        fun send(data: Map<String, Any?>) {
            menuAt = System.currentTimeMillis()
            heldVideo = null
            heldLink = (data["link"] as? String)?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            heldX = fingerX
            heldY = fingerY
            linkHeldAt = System.currentTimeMillis()
            host.emit(id, "contextMenu", data + touchPoint() + (if (video != null) mapOf("video" to video) else emptyMap()))
        }
        when (hit.type) {
            WebView.HitTestResult.SRC_ANCHOR_TYPE -> send(mapOf("link" to hit.extra))
            WebView.HitTestResult.IMAGE_TYPE -> send(mapOf("image" to hit.extra))
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                val image = hit.extra
                menuAt = System.currentTimeMillis()
                val handler = Handler(Looper.getMainLooper()) { msg ->
                    send(mapOf("link" to msg.data.getString("url"), "image" to image))
                    true
                }
                wv.requestFocusNodeHref(handler.obtainMessage())
            }
            else -> {}
        }
    }

    /**
     * Holding a link and moving on drags it, like a desktop browser: onto a
     * side of a pane for a new pane there, onto a pane to open it there, or out
     * to another app. The app draws what's dragged, so the system's picture of
     * it is left empty.
     */
    private fun startLinkDrag(v: View, link: String) {
        host.emit(id, "linkDrag", mapOf("url" to link))
        val clip = android.content.ClipData.newPlainText("link", link)
        val empty = object : View.DragShadowBuilder() {
            override fun onProvideShadowMetrics(size: android.graphics.Point, touch: android.graphics.Point) {
                size.set(1, 1)
                touch.set(0, 0)
            }
            override fun onDrawShadow(canvas: Canvas) {}
        }
        runCatching { v.startDragAndDrop(clip, empty, LinkDrag(link), View.DRAG_FLAG_GLOBAL) }
    }

    /** Each site's script fixes, added to this tab's page before it loads, for the last few sites. */

    /**
     * Gets a site's script fixes ready before its page loads: the browser runs
     * them at the very start of each page on that site (and its subdomains) only.
     */
    private fun prepareSite(url: String?) {
        val wv = webView ?: return
        Steps.add("a page starts in a ${if (secure) "secure tab" else "tab"}")
        host.ext.prepare(this)
        if (!Features.documentStart) return
        val v = com.zr.securify.net.AdFilter.version
        if (v != siteScriptsVersion) {
            siteScripts.values.forEach { h -> runCatching { h?.remove() } }
            siteScripts.clear()
            siteScriptsVersion = v
        }
        val h = runCatching { Uri.parse(url ?: return).host?.lowercase() }.getOrNull() ?: return
        if (h.isEmpty() || !Blocklist.enabled || excluded(h)) {
            if (h.isNotEmpty()) siteScripts.remove(com.zr.securify.net.AdFilter.site(h))?.let { runCatching { it.remove() } }
            return
        }
        val site = com.zr.securify.net.AdFilter.site(h)
        if (siteScripts.containsKey(site)) { siteScripts[site]; return }
        val js = runCatching { com.zr.securify.net.AdFilter.siteScript(site) }.getOrNull()
        if (!secure && js != null) RecentFixes.add(v, site, js)
        siteScripts[site] = js?.let { addFixes(wv, site, it) }
        // Kept for many sites: adding or taking out a script may cost the pages kept in memory for going back.
        while (siteScripts.size > 40) {
            val first = siteScripts.keys.first()
            siteScripts.remove(first)?.let { runCatching { it.remove() } }
        }
    }

    private fun addFixes(wv: WebView, site: String, js: String) =
        runCatching { WebViewCompat.addDocumentStartJavaScript(wv, js, setOf("https://$site", "https://*.$site", "http://$site", "http://*.$site")) }.getOrNull()

    /**
     * The fixes for sites used lately, put in before this page view has any page. Adding a script later
     * makes WebView drop every page it keeps for going back, so the fewer sites are new to a tab the better.
     */
    private fun addRecentFixes(wv: WebView) {
        if (secure || !Features.documentStart || !Blocklist.enabled) return
        val v = com.zr.securify.net.AdFilter.version
        siteScriptsVersion = v
        for ((site, js) in RecentFixes.all(v)) if (!excluded(site)) siteScripts[site] = addFixes(wv, site, js)
    }

    private var readSent = 0

    /** Tells the app how far down the page is, only when the whole percent changes. */
    private fun sendRead() {
        val wv = webView ?: return
        // The page's own zoom isn't told anywhere else; the event for it only comes on changes.
        @Suppress("DEPRECATION") val height = wv.contentHeight * wv.scale
        val share = com.zr.securify.data.WidgetMath.shareRead(wv.scrollY, height, wv.height) ?: 0f
        val percent = (share * 100).toInt()
        if (percent == readSent) return
        readSent = percent
        host.emit(id, "read", mapOf("share" to percent / 100f))
    }

    private fun onAdMessage(data: String?, reply: androidx.webkit.JavaScriptReplyProxy) {
        data ?: return
        val o = try { org.json.JSONObject(data) } catch (_: Exception) { return }
        when (o.optString("k")) {
            "tap" -> { tapAt = System.currentTimeMillis(); tapReal = o.optBoolean("real") }
            "site", "keys" -> {
                if (!Blocklist.enabled || pageAllowed) return
                val h = o.optString("h")
                val keys = o.optJSONArray("keys")?.let { a -> (0 until a.length()).map { a.optString(it) } }
                cssPool.execute {
                    val css = runCatching {
                        if (keys == null) com.zr.securify.net.AdFilter.siteCss(h) else com.zr.securify.net.AdFilter.genericCss(h, keys)
                    }.getOrDefault("")
                    if (css.isNotEmpty()) main.post { runCatching { reply.postMessage(css) } }
                }
            }
        }
    }

    /** Messages from the page's video script: hello, a tap on the download button, or a hold on a video. */
    /**
     * When a page may not read its own video's pixels (video from another site),
     * copies what the screen shows at the video's place instead. The page hides
     * our controls first and gets told when it can show them again.
     */
    private fun snapScreen(o: org.json.JSONObject, reply: androidx.webkit.JavaScriptReplyProxy) {
        fun done(ok: Boolean) = runCatching { reply.postMessage("{\"snapDone\":$ok}") }
        copyScreen(o, 120) { bmp ->
            done(bmp != null)
            if (bmp == null) {
                host.emit(id, "videoNote", mapOf("text" to "Couldn't take a picture of this video"))
                return@copyScreen
            }
            Thread {
                val out = java.io.ByteArrayOutputStream()
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                bmp.recycle()
                val bytes = out.toByteArray()
                // Saving reads the tab's address, which only works on the main thread.
                main.post { saveSnapBytes(o, bytes) }
            }.start()
        }
    }

    /** Copies what the screen shows at a place on the page, after [wait] ms. Null when it can't. */
    private fun copyScreen(o: org.json.JSONObject, wait: Long, then: (Bitmap?) -> Unit) {
        val wv = webView ?: return then(null)
        val dpr = o.optDouble("dpr", 1.0).toFloat().coerceAtLeast(0.1f)
        val view = host.fullscreenShown ?: wv
        val at = IntArray(2)
        view.getLocationInWindow(at)
        val left = (at[0] + o.optDouble("x") * dpr).toInt()
        val top = (at[1] + o.optDouble("y") * dpr).toInt()
        val w = (o.optDouble("w") * dpr).toInt()
        val h = (o.optDouble("h") * dpr).toInt()
        if (w < 8 || h < 8) return then(null)
        val window = host.activity.window
        val rect = android.graphics.Rect(left, top, left + w, top + h)
        if (!rect.intersect(0, 0, window.decorView.width, window.decorView.height) || rect.width() < 8 || rect.height() < 8) return then(null)
        // A frame for the page to draw itself without our controls.
        main.postDelayed({
            val bmp = android.graphics.Bitmap.createBitmap(rect.width(), rect.height(), android.graphics.Bitmap.Config.ARGB_8888)
            try {
                android.view.PixelCopy.request(window, rect, bmp, { result ->
                    if (result == android.view.PixelCopy.SUCCESS) then(bmp) else { bmp.recycle(); then(null) }
                }, main)
            } catch (e: Exception) {
                bmp.recycle()
                then(null)
            }
        }, wait)
    }

    private fun saveSnapBytes(o: org.json.JSONObject, bytes: ByteArray) {
        val base = o.optString("title").replace(Regex("[\\/:*?\"<>|\n\r\t]"), " ").trim().take(60).ifBlank { "Video" }
        val at = o.optDouble("t", 0.0).toLong()
        host.downloads.saveBytes(id, "$base %d-%02d.jpg".format(at / 60, at % 60), "image/jpeg", bytes)
    }

    // The page scripts' answer lines: the main page's and every frame's.
    private var videoMain: androidx.webkit.JavaScriptReplyProxy? = null
    private val videoReplies = ArrayList<androidx.webkit.JavaScriptReplyProxy>()

    /** Tells every frame of the page whether panes are split, so full screen stays inside the pane. */
    fun tellSplit(on: Boolean) {
        for (r in videoReplies.toList()) runCatching { r.postMessage("{\"split\":$on}") }
    }

    /** Puts the page's main video full screen in its pane, or takes every frame out of it. */
    fun paneFull(on: Boolean) {
        if (on) runCatching { videoMain?.postMessage("{\"paneFull\":true}") }
        else for (r in videoReplies.toList()) runCatching { r.postMessage("{\"paneFull\":false}") }
    }

    /** Saves a frame grabbed from a page's video as a JPEG in downloads. */
    private fun saveSnap(o: org.json.JSONObject) {
        val data = o.optString("data")
        val comma = data.indexOf(',')
        if (!data.startsWith("data:image/") || comma < 0) return
        val bytes = runCatching { android.util.Base64.decode(data.substring(comma + 1), android.util.Base64.DEFAULT) }.getOrNull() ?: return
        val base = o.optString("title").replace(Regex("[\\/:*?\"<>|\n\r\t]"), " ").trim().take(60).ifBlank { "Video" }
        val at = o.optDouble("t", 0.0).toLong()
        val stamp = "%d-%02d".format(at / 60, at % 60)
        host.downloads.saveBytes(id, "$base $stamp.jpg", "image/jpeg", bytes)
    }

    private fun onVideoMessage(data: String?, reply: androidx.webkit.JavaScriptReplyProxy) {
        data ?: return
        val o = try { org.json.JSONObject(data) } catch (_: Exception) { return }
        when (o.optString("kind")) {
            "hello" -> {
                val on = Prefs.videoDownload
                runCatching {
                    reply.postMessage(
                        "{\"on\":$on,\"button\":${on && Prefs.videoButton},\"full\":${Prefs.videoButtonFullscreen}," +
                            "\"ctl\":${Prefs.videoControls && !Prefs.listed(pageHost, Prefs.playerOff)},\"only\":${Prefs.videoFullOnly},\"peek\":${Prefs.videoPeek},\"split\":${host.splitPanes}}",
                    )
                }
            }
            "snap" -> saveSnap(o)
            "paneFull" -> host.emit(id, "paneFull", mapOf("on" to o.optBoolean("on"), "frame" to o.optBoolean("frame")))
            "snapScreen" -> snapScreen(o, reply)
            "snapFail" -> host.emit(id, "videoNote", mapOf(
                "text" to if (o.optString("why") == "drm") "This video is protected, so its picture can't be saved"
                else "This site doesn't let pictures be taken from its video",
            ))
            "tap" -> if (Prefs.videoDownload) host.emit(id, "videoTap", mapOf("info" to data) + touchPoint())
            "hold" -> if (Prefs.videoDownload) {
                heldVideo = data
                heldAt = System.currentTimeMillis()
                // A video on its own gets its own hold menu; one inside a link joins the link's.
                main.postDelayed({
                    if (heldVideo == data && System.currentTimeMillis() - menuAt > 600) {
                        heldVideo = null
                        menuAt = System.currentTimeMillis()
                        host.emit(id, "contextMenu", mapOf("video" to data) + touchPoint())
                    }
                }, 350)
            }
        }
    }

    private var offered = ""
    private var offeredAt = 0L
    private var stoppedAt = 0L

    private inner class Client : WebViewClient() {
        override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, authHost: String?, realm: String?) {
            if (!answerProxyLogin(handler, authHost, realm)) super.onReceivedHttpAuthRequest(view, handler, authHost, realm)
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url.toString()
            val scheme = request.url.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") {
                if (scheme == "about" || scheme == "data" || scheme == "blob" || scheme == "javascript") return false
                host.emit(id, "external", mapOf("url" to url, "empty" to showsNoPage, "tapped" to request.hasGesture()))
                return true
            }
            if (!request.isForMainFrame) return false
            // A userscript is offered to be added, rather than shown as text. Sites often send you to it
            // themselves a moment after the tap; one that keeps doing so gets the text and a button instead.
            if (com.zr.securify.ext.ScriptMeta.isLink(url) && (request.hasGesture() || url != offered || System.currentTimeMillis() - offeredAt > 30_000)) {
                offered = url
                offeredAt = System.currentTimeMillis()
                host.emit(id, "userScript", mapOf("url" to url))
                return true
            }
            pictureOfThis(quick = true)
            // Not from in here: WebView is in the middle of asking about this very link.
            if (!request.isRedirect && host.ext.prepare(this@TabHolder)) {
                main.post { if (webView === view) refit(url) }
                return true
            }
            asked = url
            prepareSite(url)
            // On the way to or from a page that's told something else, like a sign-in page: this request already says the wrong thing, so it's made again.
            if (deviceFor(url) != told) {
                val to = when {
                    shielded && Prefs.httpsOnlySecure && scheme == "http" -> "https" + url.substring(4)
                    Prefs.stripTrackingParams && !request.isRedirect -> Prefs.stripTracking(url)
                    else -> url
                }
                main.post { if (webView === view) { view.stopLoading(); fitAgent(view, to); view.loadUrl(to) } }
                return true
            }
            if (shielded && Prefs.httpsOnlySecure && scheme == "http") {
                view.loadUrl("https" + url.substring(4))
                return true
            }
            if (Prefs.stripTrackingParams) {
                val clean = Prefs.stripTracking(url)
                if (clean != url && !request.isRedirect) {
                    view.loadUrl(clean)
                    return true
                }
            }
            return false
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
            if (request.isForMainFrame) failed(request.url.toString(), error.errorCode, error.description?.toString().orEmpty())
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            if (request.isForMainFrame && desktop && SiteChecks.isCheck(response.responseHeaders)) {
                val url = request.url.toString()
                // What the page then loads for the check says nothing new.
                checkedOn = url
                main.post { checked(view, url, whole = true) }
                return
            }
            // Only answers from the app's own proxy; a site's own error page is shown as it is.
            if (!request.isForMainFrame || request.url.scheme != "http") return
            if (response.responseHeaders?.keys?.any { it.equals(com.zr.securify.net.LocalProxy.PROBLEM, ignoreCase = true) } == true) failed(request.url.toString(), 0, "")
        }

        override fun onReceivedSslError(view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError) {
            handler.cancel()
            // Pictures and scripts end up here too; only the page itself gets the error page.
            if (error.url == asked) failed(error.url, -11, "")
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            failure?.let {
                // WebView opening its own error page, not a new try.
                if (it.url.substringBefore('#') == url.substringBefore('#') && System.currentTimeMillis() - failedAt < 1000) return
                fresh()
            }
            lastUrl = url
            pageAt = android.os.SystemClock.uptimeMillis()
            prepareSite(url)
            // A new page starts with the bars showing.
            host.slide(id)?.show()
            blockedOnPage = 0
            readSent = 0
            pageScrolled = false
            synchronized(media) { media.clear() }
            videoReplies.clear()
            videoMain = null
            following = false
            icon = null
            MediaCenter.tabGone(id)
            setPage(url)
            host.emit(id, "pageStarted", mapOf("url" to url))
            host.ext.tabEvent(id, "started", url)
        }

        override fun onPageCommitVisible(view: WebView, url: String) {
            if (failure != null) return
            if (backing && backPictured) seenSoon(view, url, 300) else host.emit(id, "visible", mapOf("url" to url))
        }

        override fun onPageFinished(view: WebView, url: String) {
            lastUrl = url
            if (view.settings.cacheMode != WebSettings.LOAD_DEFAULT) view.settings.cacheMode = WebSettings.LOAD_DEFAULT
            refresh.isRefreshing = false
            // Got here some other way, like Back or a form. Only a sign-in page is worth opening again for it: one with a check asks by itself.
            if (failure == null && fitAgent(view, url) && told == Device.PHONE && SignInPages.asPhone(Uri.parse(url).host)) view.reload()
            // Also here, so turning on force zoom works on open tabs after a reload.
            if (Prefs.forceZoom) view.evaluateJavascript(FORCE_ZOOM_SCRIPT, null)
            host.emit(id, "pageFinished", navState())
            host.ext.tabEvent(id, "finished", url)
            if (failure == null) countMedia(view, url)
            whyLoaded(view)
            sleepUnseen(2_000)
        }

        /** Counts pictures and videos a little after the page settles, and again later for late loaders. */
        private fun countMedia(view: WebView, url: String) {
            for (delay in longArrayOf(1500L, 6000L)) main.postDelayed({
                if (view.url != url) return@postDelayed
                view.evaluateJavascript(VideoScript.COLLECT) { raw ->
                    val text = runCatching { org.json.JSONTokener(raw ?: "null").nextValue() as? String }.getOrNull() ?: return@evaluateJavascript
                    val n = runCatching { org.json.JSONArray(text).length() }.getOrDefault(0)
                    host.emit(id, "mediaCount", mapOf("count" to n))
                }
            }, delay)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            if (failure != null && failure?.url != url && url.startsWith("http") && System.currentTimeMillis() - failedAt > 1000) fresh()
            val moved = !isReload && url != lastUrl
            lastUrl = url
            host.emit(id, "nav", navState())
            if (moved) sendPins()
            if (moved && !backing) keepTapped(1)
            // A page from memory is there at once, and may not say so in any other way.
            if (backing) view.postVisualStateCallback(System.nanoTime(), object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) {
                    if (webView !== view || view.progress < 100) return
                    // One that a script puts back is drawn a moment after this.
                    seenSoon(view, url, 150)
                    whyLoaded(view)
                }
            })
            if (moved) host.ext.tabEvent(id, "moved", url)
        }

        /** What a request is for, told from what it accepts and its file type, for the ad filter rules. */
        private fun kindOf(request: WebResourceRequest): Int {
            val accept = request.requestHeaders.entries.firstOrNull { it.key.equals("Accept", true) }?.value?.lowercase() ?: ""
            val path = (request.url.path ?: "").lowercase()
            val ext = path.substringAfterLast('.', "").take(6)
            return when {
                accept.startsWith("text/css") || ext == "css" -> com.zr.securify.net.AdFilter.T_CSS
                accept.startsWith("text/html") -> com.zr.securify.net.AdFilter.T_FRAME
                accept.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "gif", "webp", "avif", "svg", "ico") -> com.zr.securify.net.AdFilter.T_IMAGE
                ext in setOf("woff", "woff2", "ttf", "otf", "eot") -> com.zr.securify.net.AdFilter.T_FONT
                ext in setOf("mp4", "webm", "m3u8", "mpd", "mp3", "m4a", "m4s", "ts", "aac") -> com.zr.securify.net.AdFilter.T_MEDIA
                ext == "js" || ext == "mjs" -> com.zr.securify.net.AdFilter.T_SCRIPT
                accept.contains("json") -> com.zr.securify.net.AdFilter.T_XHR
                else -> com.zr.securify.net.AdFilter.T_UNKNOWN
            }
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (Prefs.videoDownload && !request.isForMainFrame) {
                val u = request.url.toString()
                if (u.startsWith("http")) noteMedia(u)
            }
            if (request.isForMainFrame) {
                asked = request.url.toString()
                checkedOn = null
                return if (com.zr.securify.ext.ExtFiles.owner(request.url.host) != null) com.zr.securify.ext.ExtFiles.none() else null
            }
            if (desktop && SiteChecks.isCheck(request.url.host, request.url.path)) {
                // Once for a page, however much the check loads.
                val page = asked
                if (page != null && checkedOn != page) { checkedOn = page; main.post { if (asked == page) checked(view, page, whole = false) } }
            }
            val kind = kindOf(request)
            host.ext.intercept(this@TabHolder, request, pageHost, kind)?.let { return it }
            val verdict = when {
                !siteExcluded && Blocklist.isBlocked(request.url.host) -> ""
                Blocklist.enabled && !pageAllowed -> com.zr.securify.net.AdFilter.check(request.url.toString(), pageHost, kind)
                else -> null
            }
            if (verdict != null) {
                blockedOnPage++
                val count = blockedOnPage
                main.post { host.emit(id, "blocked", mapOf("count" to count)) }
                if (verdict.isNotEmpty()) {
                    // A harmless stand-in, so a page waiting for its ad script carries on.
                    val stub = com.zr.securify.net.AdStubs.forName(verdict, kind)
                    return WebResourceResponse(stub.mime, "utf-8", 200, "OK", mapOf("Access-Control-Allow-Origin" to "*"),
                        ByteArrayInputStream(stub.body))
                }
                return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(),
                    ByteArrayInputStream(ByteArray(0)))
            }
            return null
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // The page's process died (often memory). Rebuild the tab instead of crashing the app.
            val url = currentUrl
            val with = host.ext.names(id)
            com.zr.securify.Diag.log("warning", "page", "A page's process stopped (crashed: ${detail.didCrash()}), so the tab was rebuilt", with.ifEmpty { null }?.let { "Running in it: $it" })
            // Stopping again so soon would go on forever, so this tab tries without extensions.
            val again = System.currentTimeMillis() - stoppedAt < 60_000 && host.ext.rest(id)
            stoppedAt = System.currentTimeMillis()
            if (again) host.emit(id, "addonsRest", mapOf("names" to with))
            destroyWebView()
            create()
            if (showing && !host.away) {
                if (url != null) load(url)
                host.emit(id, "crashed", mapOf("url" to url))
                // All tabs share the process. Opening them all again at once would hold up the one being looked at.
            } else later = url?.takeIf { it.startsWith("http") }
            return true
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            if (newProgress >= 100) refresh.isRefreshing = false
            if (failure == null) host.emit(id, "progress", mapOf("value" to newProgress))
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            if (failure == null) host.emit(id, "title", mapOf("title" to title))
            host.ext.tabEvent(id, "title")
        }

        override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
            if (icon == null) return
            this@TabHolder.icon = icon
            val scaled = Bitmap.createScaledBitmap(icon, 48, 48, true)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            host.emit(id, "favicon", mapOf("bytes" to out.toByteArray()))
        }

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            if (Prefs.blockPopups && !isUserGesture) return false
            // Catch the first URL the new window wants and open it as a new tab.
            val temp = WebView(host.activity)
            if (profileName != DEFAULT_PROFILE && Features.multiProfile) {
                WebViewCompat.setProfile(temp, profileName)
            }
            temp.webViewClient = object : WebViewClient() {
                // All pages share a process. Without this answer from every view, even one waiting for
                // its first address, Android closes the whole app when that process stops.
                override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean { if (!sent) { sent = true; v.destroy() }; return true }

                var sent = false
                fun send(url: String) {
                    if (sent) return
                    sent = true
                    main.post { temp.destroy() }
                    if (com.zr.securify.ext.ScriptMeta.isLink(url)) {
                        host.emit(id, "userScript", mapOf("url" to url))
                        return
                    }
                    if (Prefs.blockPopups && popupLooksLikeAd(url)) {
                        host.emit(id, "popupBlocked", mapOf("url" to url))
                        return
                    }
                    // A link for another app needs no tab.
                    if (opensElsewhere(url)) {
                        host.emit(id, "external", mapOf("url" to url, "tapped" to true, "window" to true))
                        return
                    }
                    host.emit(id, "newTab", mapOf("url" to url, "secure" to secure))
                }

                override fun onReceivedHttpAuthRequest(v: WebView, handler: HttpAuthHandler, authHost: String?, realm: String?) {
                    if (!answerProxyLogin(handler, authHost, realm)) super.onReceivedHttpAuthRequest(v, handler, authHost, realm)
                }

                override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                    send(request.url.toString())
                    return true
                }

                override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
                    if (url.startsWith("http")) {
                        v.stopLoading()
                        send(url)
                    }
                }
            }
            (resultMsg.obj as WebView.WebViewTransport).webView = temp
            resultMsg.sendToTarget()
            return true
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            host.showFullscreen(id, view, callback)
        }

        override fun onHideCustomView() {
            host.hideFullscreen()
        }

        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams,
        ): Boolean = host.showFileChooser(filePathCallback, fileChooserParams)

        override fun onPermissionRequest(request: PermissionRequest) {
            if (shielded) {
                request.deny()
                return
            }
            host.askPermission(id, request)
        }

        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
            if (shielded) {
                // Secure tabs never share the real location (the page gets the spoofed one).
                callback.invoke(origin, false, false)
                return
            }
            host.askLocation(id, origin, callback)
        }

        override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    companion object {
        const val DEFAULT_PROFILE = "Default"
        const val SECURE_PREFIX = "sec_"
        const val SHARED_KEY = "shared"
        const val PROXY_REALM = "secur-ify"
        private const val WHY_LOADED = "function(since){try{if(performance.timeOrigin<since)return 'memory';var n=performance.getEntriesByType('navigation')[0]||{};" +
            "var o=[],walk=function(r){if(!r)return;(r.reasons||[]).forEach(function(x){o.push(x.reason||String(x))});(r.children||[]).forEach(walk)};" +
            "walk(n.notRestoredReasons);return o.length?o.join(', '):'no reason given'}catch(e){return 'no reason given'}}"
        private val VIDEO_FILE = Regex("\\.(mp4|webm|m4v|mov|mkv)$")
        private val STREAM_PART = Regex("(seg|chunk|frag|fragment|part)[-_]?\\d+|init[-_.]|/range/|bytes=", RegexOption.IGNORE_CASE)
        val ZOOM_STEPS = listOf(50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200, 250, 300)

        const val DOWNLOAD_BRIDGE = "__sfdl"
        const val SCROLL_BRIDGE = "__sfsc"
        const val MOUSE_BRIDGE = "__sfms"
        const val VIDEO_BRIDGE = "__sfvd"
        const val AD_BRIDGE = "__sfad"
        private val cssPool = java.util.concurrent.Executors.newSingleThreadExecutor()

        /**
         * Mouse habits from a computer. It listens after the page's own handlers and stays out
         * of anything the page dealt with itself, like a map with its own right click menu.
         */
        private const val NO_PINS = """{"k":"pins","list":[],"look":{},"w":0}"""
        val MOUSE_SCRIPT = """
            (function(){
              var bridge = window.__sfms; if (!bridge) return;
              try { delete window.__sfms; } catch (e) {}
              function send(o) { try { bridge.postMessage(JSON.stringify(o)); } catch (e) {} }
              function path(e) { return e.composedPath ? e.composedPath() : [e.target]; }
              function link(e) {
                var p = path(e);
                for (var i = 0; i < p.length; i++) if (p[i].tagName && /^(a|area)$/i.test(p[i].tagName) && p[i].href) {
                  var h = p[i].href.baseVal !== undefined ? new URL(p[i].href.baseVal, location.href).href : p[i].href;
                  return /^https?:/i.test(h) ? h : '';
                }
                return '';
              }
              var mouse = false;
              window.addEventListener('pointerdown', function (e) { mouse = e.pointerType === 'mouse'; if (mouse && e.button === 1) glide(e); }, { capture: true });
              window.addEventListener('contextmenu', function (e) {
                if (!e.isTrusted || e.defaultPrevented || e.pointerType !== 'mouse') return;
                e.preventDefault();
                var t = path(e)[0] || e.target, img = '';
                if (t.tagName === 'IMG') img = t.currentSrc || t.src || '';
                var editable = !!(t.isContentEditable || t.tagName === 'TEXTAREA' || (t.tagName === 'INPUT' && !/^(button|submit|checkbox|radio|image|file|range|color|reset)$/i.test(t.type)));
                var text = '';
                try { text = editable && t.selectionStart !== undefined && t.type !== 'password' ? t.value.slice(t.selectionStart, t.selectionEnd) : String(getSelection()); } catch (x) {}
                send({ k: 'menu', link: link(e), image: img, text: text.slice(0, 5000), editable: editable });
              });
              // Tells the app the selected text changed, at most a few times a second.
              var selAt = 0;
              document.addEventListener('selectionchange', function () {
                var n = Date.now();
                if (n - selAt > 120) { selAt = n; send({ k: 'sel' }); }
              });
              function open(e, back) { var l = link(e); if (!l) return; e.preventDefault(); send({ k: 'open', link: l, back: back }); }
              // The middle button opens a link behind. Anywhere else the app may have something for it to do.
              window.addEventListener('auxclick', function (e) {
                if (!e.isTrusted || e.button !== 1 || e.defaultPrevented || glided(e)) return;
                if (link(e)) open(e, !e.shiftKey);
                else send({ k: 'mid', m: (e.ctrlKey ? 'c' : '') + (e.shiftKey ? 's' : '') + (e.altKey ? 'a' : '') });
              });
              window.addEventListener('click', function (e) {
                if (!e.isTrusted || e.button !== 0 || e.defaultPrevented || !(e.ctrlKey || e.metaKey || e.shiftKey)) return;
                open(e, !e.shiftKey);
              });
              // Links open behind: every tap does what Ctrl does. Heard before the page hears it, since many sites
              // open their links themselves. Places on this same page and downloads stay as they are.
              var behind = false;
              bridge.onmessage = function (m) {
                var d = m.data;
                if (d === '1' || d === '0') behind = d === '1';
                else if (d === 'm1' || d === 'm0') glides = d === 'm1';
                else if (typeof d === 'string' && d.charAt(0) === '{') pins(JSON.parse(d));
              };
              // Scrolling along with the mouse, and notes that hang on parts of the page. See PageParts.
              ${PageParts.GLIDE}
              ${PageParts.PINS}
              function hello() { send({ k: 'hello' }); }
              hello();
              window.addEventListener('pageshow', function (e) { if (e.persisted) hello(); });
              window.addEventListener('click', function (e) {
                if (!behind || !e.isTrusted || e.button !== 0) return;
                var l = link(e);
                if (!l || (l.indexOf('#') >= 0 && l.split('#')[0] === location.href.split('#')[0])) return;
                if (path(e).some(function (n) { return n.hasAttribute && n.hasAttribute('download'); })) return;
                e.stopImmediatePropagation();
                open(e, true);
              }, true);
              window.addEventListener('dragstart', function (e) {
                if (!mouse || !e.isTrusted) return;
                var l = link(e), t = e.target;
                if (!l || (t && t.getAttribute && t.getAttribute('draggable') === 'true')) return;
                e.preventDefault();
                send({ k: 'drag', link: l });
              }, true);
            })();
        """.trimIndent()

        /** Undoes a page's "no zooming" setting, so you can always pinch to zoom. */
        /** By the device's own screen, not by how big the window is now. */
        private fun newChecks() = SiteChecks(android.content.res.Resources.getSystem().configuration.smallestScreenWidthDp >= 600)
        private val openChecks by lazy { newChecks() }

        /** Turns a phone-width viewport into a computer-width one, for desktop view. */
        val DESKTOP_SCRIPT = """
            (function(){
              // These come as phone pages, and would be tiny.
              if (/^accounts\.(google\.[a-z.]+|youtube\.com)$/.test(location.hostname)) return;
              // Only the page itself has a width to ask for. What's inside it, like a robot check, stays as it was made.
              if (window.top !== window) return;
              var W = 1100;
              function fix(m){
                if (!m || !m.getAttribute) return;
                var n = (m.getAttribute('name') || '').toLowerCase();
                if (n !== 'viewport' || m.getAttribute('data-sf-desk')) return;
                m.setAttribute('data-sf-desk', '1');
                m.setAttribute('content', 'width=' + W);
              }
              function scan(){ var ms = document.getElementsByTagName('meta'); for (var i = 0; i < ms.length; i++) fix(ms[i]); }
              var mo = new MutationObserver(function(rs){
                for (var i = 0; i < rs.length; i++) { var a = rs[i].addedNodes; for (var j = 0; j < a.length; j++) if (a[j].tagName === 'META') fix(a[j]); }
              });
              mo.observe(document, { childList: true, subtree: true });
              document.addEventListener('DOMContentLoaded', function(){ scan(); setTimeout(function(){ scan(); mo.disconnect(); }, 1500); });
            })();
        """.trimIndent()

        /**
         * Zooms a page by its viewport: (zoom, width of the page's room in CSS pixels, pinching always allowed).
         * It keeps what the page asked for, which may come or change later, and works from that.
         */
        val ZOOM_SCRIPT = """
            (function(z, room, pinch){
              var S = window.__sfzm;
              if (!S) {
                S = { asked: new Map(), ours: new Map(), n: 0 };
                try { Object.defineProperty(window, '__sfzm', { value: S }); } catch (e) { return; }
                S.apply = function () {
                  var all = document.querySelectorAll('meta[name="viewport" i]'), m = all[all.length - 1];
                  if (!m) {
                    // Without one, a page is laid out 980 wide. It may still be on its way while loading.
                    if (document.readyState === 'loading' || !document.head) return;
                    m = document.createElement('meta'); m.name = 'viewport'; m.content = 'width=980'; document.head.appendChild(m);
                  }
                  var now = m.getAttribute('content') || '';
                  if (now !== S.ours.get(m)) S.asked.set(m, now);
                  var asked = S.asked.get(m), w = /(^|[\s,;])width\s*=\s*([\d.]+)/i.exec(asked);
                  var base = w && +w[2] > 0 ? +w[2] : S.room;
                  var wide = Math.max(1, Math.round(base / S.z)), scale = S.room / wide;
                  var text = 'width=' + wide + ', initial-scale=' + scale.toFixed(4);
                  // Pages can't go below a quarter unless they say so.
                  if (scale < 0.25) text += ', minimum-scale=' + (scale - 0.001).toFixed(4);
                  if (!S.pinch && /user-scalable\s*=\s*(no|0)/i.test(asked)) text += ', user-scalable=no';
                  if (now === text) return;
                  S.ours.set(m, text);
                  // What's at the top stays there.
                  var root = document.scrollingElement, el = root && root.scrollTop > 0 ? document.elementFromPoint(innerWidth / 2, 1) : null;
                  var top = el ? el.getBoundingClientRect() : null, part = top && top.height ? -top.top / top.height : 0;
                  m.setAttribute('content', text);
                  if (el) requestAnimationFrame(function () { requestAnimationFrame(function () {
                    var r = el.getBoundingClientRect(); if (el.isConnected && r.height) window.scrollBy({ top: r.top + part * r.height, behavior: 'instant' });
                  }); });
                };
                // A page that insists on its own size gets its way in the end.
                new MutationObserver(function (rs) {
                  for (var i = 0; i < rs.length; i++) {
                    var r = rs[i], hit = r.type === 'attributes' ? r.target.nodeName === 'META' : [].some.call(r.addedNodes, function (n) { return n.nodeName === 'META' || (n.nodeName === 'HEAD'); });
                    if (hit) { if (S.n++ < 40) S.apply(); return; }
                  }
                }).observe(document, { childList: true, subtree: true, attributes: true, attributeFilter: ['content'] });
                document.addEventListener('DOMContentLoaded', function () { S.apply(); });
              }
              S.z = z; S.room = room; S.pinch = pinch; S.n = 0;
              S.apply();
            })
        """.trimIndent()
        val FORCE_ZOOM_SCRIPT = """
            (function(){
              function fix() {
                var ms = document.querySelectorAll('meta[name="viewport"]');
                for (var i = 0; i < ms.length; i++) {
                  var c = ms[i].getAttribute('content') || '';
                  var n = c.replace(/user-scalable\s*=\s*(no|0)/ig, 'user-scalable=yes').replace(/maximum-scale\s*=\s*[\d.]+/ig, 'maximum-scale=10');
                  if (n !== c) ms[i].setAttribute('content', n);
                }
              }
              fix();
              var mo = new MutationObserver(fix);
              mo.observe(document.documentElement, { childList: true, subtree: true });
              document.addEventListener('DOMContentLoaded', function () { fix(); setTimeout(function () { mo.disconnect(); fix(); }, 3000); });
            })();
        """.trimIndent()

        /** On each touch, tells the app whether the spot under the finger is scrolled down. */
        /**
         * WebView starts its own drag as soon as a link or picture is held, which
         * shows the drop hints under the menu. This stops it, so only
         * [startLinkDrag] drags, once the finger has clearly moved. Elements a
         * page marks draggable itself are left alone.
         */
        val NO_HOLD_DRAG_SCRIPT = """
            (function(){
              window.addEventListener('dragstart', function (e) {
                var t = e.target;
                if (t && t.nodeType !== 1) t = t.parentNode;
                if (!t || !t.closest || t.getAttribute('draggable') === 'true') return;
                if (t.closest('a[href], area[href], img')) e.preventDefault();
              }, true);
            })();
        """.trimIndent()

        val SCROLL_SCRIPT = """
            (function(){
              var bridge = window.__sfsc; if (!bridge) return;
              try { delete window.__sfsc; } catch (e) {}
              function down(el) {
                // Over a zoomed video a finger moves the picture.
                if (el && el.hasAttribute && el.hasAttribute('data-sf-zoomed')) return true;
                for (; el && el.nodeType === 1 && el !== document.body && el !== document.documentElement; el = el.parentElement) {
                  if (el.scrollTop > 0) {
                    var o = getComputedStyle(el).overflowY;
                    if (o === 'auto' || o === 'scroll' || o === 'overlay') return true;
                  }
                }
                var se = document.scrollingElement || document.documentElement;
                return (se && se.scrollTop > 0) || (document.body && document.body.scrollTop > 0) || window.scrollY > 0;
              }
              window.addEventListener('touchstart', function (e) {
                try { bridge.postMessage(down(e.target) ? '1' : '0'); } catch (x) {}
              }, { capture: true, passive: true });
            })();
        """.trimIndent()

        /** Sends <a download> links (and blob: files made by the page) to Files. */
        val DOWNLOAD_SCRIPT = """
            (function(){
              var bridge = window.__sfdl; if (!bridge) return;
              try { delete window.__sfdl; } catch (e) {}
              function send(url, name, maybe, blank) { try { bridge.postMessage(JSON.stringify({url: url, name: name || '', maybe: !!maybe, blank: !!blank})); } catch (e) {} }
              var FILE = /\.(jpe?g|png|gif|webp|avif|bmp|heic|svg|mp4|webm|mov|mkv|mp3|m4a|ogg|wav|flac|pdf|zip|rar|7z|apk|docx?|xlsx?|pptx?|csv|txt)([?#]|$)/i;
              function says(el) {
                for (var i = 0; el && i < 4; i++, el = el.parentElement) {
                  var t = ((el.getAttribute && (el.getAttribute('aria-label') || el.getAttribute('title'))) || (el.childElementCount < 6 ? el.textContent : '') || '');
                  if (/download/i.test(t.slice(0, 80))) return true;
                }
                return false;
              }
              // A link with a download attribute, or a "Download" button that points straight at a file.
              function want(a) {
                if (!a || !a.href || !/^(https?|blob|data):/i.test(a.href)) return false;
                if (a.hasAttribute && a.hasAttribute('download')) return true;
                return /^https?:/i.test(a.href) && FILE.test(a.href) && says(a);
              }
              // A "Download" link to another site with no file name, like an image server:
              // the app asks the server what it is first, and only saves it if it isn't a page.
              function maybe(a) {
                if (!a || !a.href || !/^https?:/i.test(a.href) || !says(a)) return false;
                try { return new URL(a.href).host !== location.host; } catch (e) { return false; }
              }
              function grab(a) {
                var href = a.href, name = a.getAttribute('download') || '';
                if (/^blob:/i.test(href)) {
                  fetch(href).then(function (r) { return r.blob(); }).then(function (b) {
                    var fr = new FileReader();
                    fr.onload = function () { send(fr.result, name); };
                    fr.readAsDataURL(b);
                  }).catch(function () {});
                } else {
                  send(href, name);
                }
              }
              // Caught before the page's own handlers, so a site can't turn it into a new tab.
              var lastPress = 0, lastSays = false;
              window.addEventListener('click', function (e) {
                if (e.button !== 0) return;
                lastPress = Date.now();
                lastSays = says(e.target);
                var a = e.target && e.target.closest ? e.target.closest('a') : null;
                if (want(a)) {
                  e.preventDefault();
                  e.stopImmediatePropagation();
                  grab(a);
                } else if (maybe(a)) {
                  e.preventDefault();
                  e.stopImmediatePropagation();
                  send(a.href, a.getAttribute('download') || '', true, a.target === '_blank');
                }
              }, true);
              // A "Download" button that opens the file in a new window: download it instead.
              var open = window.open;
              window.open = function (url) {
                try {
                  var abs = url ? new URL(url, location.href).href : '';
                  if (abs && lastSays && Date.now() - lastPress < 1500 && /^https?:/i.test(abs)) {
                    if (FILE.test(abs)) send(abs, ''); else send(abs, '', true, true);
                    return null;
                  }
                } catch (e) {}
                return open.apply(window, arguments);
              };
              var click = HTMLAnchorElement.prototype.click;
              HTMLAnchorElement.prototype.click = function () {
                if (!this.isConnected && want(this)) { grab(this); return; }
                return click.apply(this, arguments);
              };
            })();
        """.trimIndent()
    }
}

/** The page at [i], or null when there's none: a page view that was just made has no pages yet. */
internal fun android.webkit.WebBackForwardList.at(i: Int): android.webkit.WebHistoryItem? = if (i in 0 until size) getItemAtIndex(i) else null

/** What the installed WebView supports, checked once. */
object Features {
    val multiProfile: Boolean by lazy { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }
    val documentStart: Boolean by lazy { WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) }
    val proxyOverride: Boolean by lazy { WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) }
    val deleteData: Boolean by lazy { WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA) }

    fun asMap(): Map<String, Any> = mapOf(
        "multiProfile" to multiProfile,
        "documentStart" to documentStart,
        "proxyOverride" to proxyOverride,
        "deleteData" to deleteData,
    )
}

/** A reduced user agent that hides the phone model and the fact that this is a WebView. */
object UserAgents {
    private var major: String? = null

    fun chromeMajor(context: android.content.Context): String {
        major?.let { return it }
        val def = WebSettings.getDefaultUserAgent(context)
        val m = Regex("Chrome/(\\d+)").find(def)?.groupValues?.get(1) ?: "130"
        major = m
        return m
    }

    fun build(context: android.content.Context, desktop: Boolean): String = build(chromeMajor(context), if (desktop) Device.COMPUTER else Device.PHONE)

    fun build(v: String, device: Device): String = when (device) {
        Device.COMPUTER -> "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$v.0.0.0 Safari/537.36"
        // What Chrome says on a tablet.
        Device.TABLET -> "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$v.0.0.0 Safari/537.36"
        Device.PHONE -> "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$v.0.0.0 Mobile Safari/537.36"
    }
}
