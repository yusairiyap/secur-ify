package com.zr.securify.web

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.print.PrintManager
import android.view.View
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.ProfileStore
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import com.zr.securify.net.Blocklist
import com.zr.securify.net.DohResolver
import com.zr.securify.net.LocalProxy
import com.zr.securify.net.Router
import com.zr.securify.net.TorManager
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * The native browser for one window (Activity): its tabs, downloads, file
 * picker and permissions. The network layer is shared by all windows.
 * The Compose model talks to it with [call] and hears back through [listener].
 */
class BrowserHost(val activity: Activity) {
    /** Page and app events: tab id ("" for app-wide), type, details. Always on the main thread. */
    var listener: ((String, String, Map<String, Any?>) -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    val pictures: java.util.concurrent.Executor = Executors.newSingleThreadExecutor()

    /** Where the screen's copies are answered while the main thread waits for one. */
    val copies: Handler by lazy { Handler(android.os.HandlerThread("copies").apply { start() }.looper) }
    val tabs = HashMap<String, TabHolder>()
    val downloads = Downloads(this)
    /** Pictures of earlier pages, shared by all tabs. */
    val pastShots = PastShots<android.graphics.Bitmap>(12)
    /** The last tapped page, kept only if the tap leads to another. */
    var tapShot: TapShot? = null

    /** Extensions and userscripts. */
    val ext = com.zr.securify.ext.ExtHost(this)
    internal val media = MediaLibrary(activity)
    private var chooserIntent: Intent? = null

    private var nextRequest = 1
    private val permissionRequests = HashMap<Int, PermissionRequest>()
    private val locationRequests = HashMap<Int, Pair<String, GeolocationPermissions.Callback>>()
    private var pendingGrant: (() -> Unit)? = null
    private var pendingDeny: (() -> Unit)? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var fullscreenView: View? = null
    /** More than one pane on screen: a page's full screen then stays inside its pane. */
    @Volatile var splitPanes = false
    /** The page part showing full screen, if any. */
    val fullscreenShown: View? get() = fullscreenView
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var pendingUrl: String? = null

    /** The app is off screen. */
    var away = false
        private set

    /** A tab's media ended. Its page rests, unless the next song or video starts within a few seconds. */
    private val letGo: (String) -> Unit = { id ->
        main.postDelayed({
            if (!MediaCenter.holds(id)) {
                tabs[id]?.rest()
                if (away) pauseAll()
            }
        }, 5000)
    }

    /**
     * Where the page of a tab that plays waits while another tab shows: still in the window, but
     * far off to the side. Taken out of the window, its video would stop.
     */
    private var parking: android.widget.FrameLayout? = null

    fun park(v: View) {
        val w = v.width
        val h = v.height
        if (w <= 0 || h <= 0) return
        val lot = parking ?: android.widget.FrameLayout(activity).apply {
            translationX = 100_000f
            descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            activity.findViewById<android.view.ViewGroup>(android.R.id.content).addView(this)
            parking = this
        }
        (v.parent as? android.view.ViewGroup)?.removeView(v)
        // Its own size, so the page doesn't lay itself out again.
        lot.addView(v, android.widget.FrameLayout.LayoutParams(w, h))
    }

    fun unpark(v: View) {
        if (parking != null && v.parent === parking) parking?.removeView(v)
    }

    private val torListener: () -> Unit = { main.post { emitGlobal("tor", torState()) } }

    init {
        MediaCenter.init(activity)
        MediaCenter.onLetGo = letGo
        TorManager.listeners.add(torListener)
        Router.onProblem = { text -> main.post { emitGlobal("toast", mapOf("text" to text)) } }
    }

    fun emit(tabId: String, type: String, data: Map<String, Any?> = emptyMap()) {
        val payload = HashMap<String, Any?>(data)
        if (Looper.myLooper() == Looper.getMainLooper()) listener?.invoke(tabId, type, payload)
        else main.post { listener?.invoke(tabId, type, payload) }
    }

    fun emitGlobal(type: String, data: Map<String, Any?> = emptyMap()) = emit("", type, data)

    /** Lets the developer tools talk to the pages. Only on while they're open. */
    fun setDebugging(on: Boolean) = android.webkit.WebView.setWebContentsDebuggingEnabled(on)

    /** A line to the page engine, over a socket inside the phone that only this app can use. */
    fun debugPipe(): com.zr.securify.dev.DevPipe {
        val s = android.net.LocalSocket()
        s.connect(android.net.LocalSocketAddress("webview_devtools_remote_" + android.os.Process.myPid()))
        return object : com.zr.securify.dev.DevPipe {
            override val input = s.inputStream
            override val output = s.outputStream
            override fun close() {
                // Closing alone doesn't wake a thread that's waiting to read.
                runCatching { s.shutdownInput() }
                runCatching { s.shutdownOutput() }
                s.close()
            }
        }
    }

    fun setInitialUrl(url: String?) {
        pendingUrl = url
    }

    fun openUrlFromIntent(url: String) = emitGlobal("openUrl", mapOf("url" to url))

    /** Runs one browser command. [result] is answered once, on the main thread. */
    fun call(method: String, arguments: Any?, result: Result) {
        val c = Call(method, arguments)
        try {
            handle(c, result)
        } catch (e: Exception) {
            com.zr.securify.Diag.error("native", "$method failed", e)
            result.error("native", e.message ?: e.javaClass.simpleName, null)
        }
    }

    private fun tab(call: Call): TabHolder? = tabs[call.argument<String>("id")]

    private fun handle(call: Call, result: Result) {
        when (call.method) {
            "init" -> {
                // Keep the first screen fast: nothing slow runs before the app answers.
                // Old secure profiles are deleted a bit later, one at a time, and the
                // custom blocklist file is read off the main thread.
                main.postDelayed({ cleanUpOldProfiles() }, 2000)
                thread(isDaemon = true, name = "blocklist-load") {
                    runCatching { Blocklist.load(activity) }
                    // Ad filter lists: read the saved ones, and fetch fresh ones when they're old.
                    val had = runCatching { com.zr.securify.net.AdFilter.load(activity) }.getOrDefault(false)
                    if (Blocklist.enabled && com.zr.securify.net.Online.now != com.zr.securify.net.Online.State.OFF && (!had || com.zr.securify.net.AdFilter.stale(activity))) {
                        runCatching { com.zr.securify.net.AdFilter.update(activity) }
                    }
                }
                call.argument<Map<*, *>>("prefs")?.let { Prefs.update(it) }
                LocalProxy.start()
                call.argument<Map<*, *>>("network")?.let { setNetwork(it) }
                val url = pendingUrl
                pendingUrl = null
                result.success(mapOf(
                    "features" to Features.asMap(),
                    "initialUrl" to url,
                    "tor" to torState(),
                    "blocklistSize" to Blocklist.extraSize,
                    "firstWindow" to (windows++ == 0),
                ))
            }
            "setPrefs" -> {
                val behind = Prefs.linksBehind to Prefs.middleGlide
                call.arguments<Map<*, *>>()?.let { Prefs.update(it) }
                tabs.values.forEach { it.applyLivePrefs(); if (behind != Prefs.linksBehind to Prefs.middleGlide) it.tellLinks() }
                result.success(null)
            }
            "setNetwork" -> {
                call.arguments<Map<*, *>>()?.let { setNetwork(it) }
                result.success(torState())
            }
            "torState" -> result.success(torState())
            "siteIcon" -> {
                val url = call.argument<String>("url") ?: ""
                thread(isDaemon = true, name = "site-icon") {
                    val bytes = try { SiteIcons.fetch(url) } catch (_: Exception) { null }
                    main.post { result.success(bytes) }
                }
            }
            "connectionInfo" -> {
                val t = tab(call)
                val pageUrl = call.argument<String>("url") ?: t?.currentUrl.orEmpty()
                val key = t?.proxyKey
                thread(isDaemon = true, name = "connection-info") {
                    val info = connectionInfo(pageUrl, key)
                    main.post { result.success(info) }
                }
            }
            "newIdentity" -> {
                TorManager.newIdentity()
                Router.identityEpoch = System.currentTimeMillis()
                result.success(null)
            }
            "createTab" -> {
                val id = call.argument<String>("id")!!
                val t = tabs[id] ?: TabHolder(
                    id, this,
                    secure = call.argument<Boolean>("secure") ?: false,
                    desktop = call.argument<Boolean>("desktop") ?: false,
                ).also { tabs[id] = it }
                call.argument<String>("url")?.let { if (it.isNotEmpty()) t.load(it, cached = call.argument<Boolean>("cached") == true) }
                result.success(null)
            }
            "closeTab" -> {
                tabs.remove(call.argument<String>("id"))?.close()
                result.success(null)
            }
            "load" -> { tab(call)?.load(call.argument<String>("url")!!); result.success(null) }
            "back" -> { tab(call)?.goBack(); result.success(null) }
            "forward" -> { tab(call)?.goForward(); result.success(null) }
            "goBy" -> { tab(call)?.goBy(call.argument<Int>("by") ?: 0); result.success(null) }
            "pastPages" -> result.success(tab(call)?.pastPages(call.argument<Boolean>("forward") == true))
            "hardReload" -> { tab(call)?.hardReload(); result.success(null) }
            "focus" -> { tab(call)?.webView?.let { if (it.isAttachedToWindow) it.requestFocus() }; result.success(null) }
            "translateLink" -> { tab(call)?.translateLink(); result.success(null) }
            "inspectHeld" -> { tab(call)?.inspectHeld(); result.success(null) }
            "pageSize" -> { tab(call)?.setPageSize(call.argument<Int>("width") ?: 0, call.argument<Int>("height") ?: 0); result.success(null) }
            "reload" -> { tab(call)?.reload(); result.success(null) }
            "stop" -> { tab(call)?.webView?.stopLoading(); result.success(null) }
            "navState" -> result.success(tab(call)?.navState())
            "backItem" -> result.success(
                tab(call)?.webView?.copyBackForwardList()?.let { l ->
                    l.at(l.currentIndex - 1)?.let { mapOf("title" to (it.title ?: ""), "url" to (it.url ?: "")) }
                },
            )
            "reset" -> {
                val t = tab(call) ?: return result.success(null)
                t.reset(call.argument<Boolean>("reload") ?: true) { result.success(null) }
            }
            "clearSite" -> {
                val t = tab(call) ?: return result.success(null)
                t.clearSite(t.currentUrl) { result.success(null) }
            }
            "setSecure" -> { tab(call)?.changeSecure(call.argument<Boolean>("secure") ?: false); result.success(null) }
            "setDesktop" -> { tab(call)?.changeDesktop(call.argument<Boolean>("desktop") ?: false, call.argument<Boolean>("reload") ?: true); result.success(null) }
            "find" -> { tab(call)?.webView?.findAllAsync(call.argument<String>("text") ?: ""); result.success(null) }
            "findNext" -> { tab(call)?.webView?.findNext(call.argument<Boolean>("forward") ?: true); result.success(null) }
            "clearFind" -> { tab(call)?.webView?.clearMatches(); result.success(null) }
            "zoomIn" -> result.success(tab(call)?.zoomPage(1))
            "zoomOut" -> result.success(tab(call)?.zoomPage(-1))
            "zoomReset" -> result.success(tab(call)?.zoomPage(0))
            "zoomLevel" -> result.success(tab(call)?.zoomPage(null))
            "capture" -> tab(call)?.small { result.success(it) } ?: result.success(null)
            "print" -> {
                val wv = tab(call)?.webView ?: return result.success(null)
                val pm = activity.getSystemService(PrintManager::class.java)
                val name = wv.title?.takeIf { it.isNotBlank() } ?: "secur-ify page"
                pm.print(name, wv.createPrintDocumentAdapter(name), null)
                result.success(null)
            }
            "exitFullscreen" -> result.success(hideFullscreen())
            "splitPanes" -> {
                splitPanes = call.argument<Boolean>("on") == true
                tabs.values.forEach { it.tellSplit(splitPanes) }
                result.success(null)
            }
            "paneFull" -> { tab(call)?.paneFull(call.argument<Boolean>("on") == true); result.success(null) }
            "immersive" -> {
                val decor = activity.window.decorView
                val ctl = WindowCompat.getInsetsController(activity.window, decor)
                if (call.argument<Boolean>("on") == true) {
                    ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    ctl.hide(WindowInsetsCompat.Type.systemBars())
                } else if (fullscreenView == null) {
                    ctl.show(WindowInsetsCompat.Type.systemBars())
                }
                result.success(null)
            }
            "diagnosticsTake" -> result.success(com.zr.securify.Diag.take())
            "diagnosticsEnabled" -> {
                com.zr.securify.Diag.enabled = call.arguments as? Boolean ?: true
                result.success(null)
            }
            "share" -> {
                val text = call.argument<String>("text") ?: ""
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                activity.startActivity(Intent.createChooser(send, null))
                result.success(null)
            }
            "openExternal" -> result.success(openExternal(call.argument<String>("url") ?: ""))
            "exit" -> {
                result.success(null)
                // Close tabs first so secure tabs wipe their data, then end Tor,
                // the local proxy and the whole process for a clean next start.
                tabs.values.forEach { runCatching { it.close() } }
                tabs.clear()
                runCatching { TorManager.stop(activity) }
                runCatching { LocalProxy.stop() }
                activity.finishAndRemoveTask()
                main.postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 500)
            }
            "newWindow" -> {
                val intent = Intent(activity, activity.javaClass)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                        Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
                call.argument<String>("url")?.let { intent.action = Intent.ACTION_VIEW; intent.data = Uri.parse(it) }
                activity.startActivity(intent)
                result.success(null)
            }
            "respondPermission" -> {
                respondPermission(call.argument<Int>("request")!!, call.argument<Boolean>("allow") ?: false)
                result.success(null)
            }
            "respondLocation" -> {
                respondLocation(call.argument<Int>("request")!!, call.argument<Boolean>("allow") ?: false)
                result.success(null)
            }
            "blocklistUpdate" -> {
                val url = call.argument<String>("url")!!
                io.execute {
                    try {
                        val n = Blocklist.update(activity, url)
                        main.post { result.success(n) }
                    } catch (e: Exception) {
                        main.post { result.error("blocklist", e.message, null) }
                    }
                }
            }
            "blocklistClear" -> { Blocklist.clearExtra(activity); result.success(null) }
            "blockedTotal" -> result.success(Blocklist.blockedCount.get() + com.zr.securify.net.AdFilter.blocked.get())
            "adFilterInfo" -> result.success(mapOf(
                "rules" to com.zr.securify.net.AdFilter.ruleCount,
                "updated" to com.zr.securify.net.AdFilter.loadedAt,
            ))
            "adFilterUpdate" -> io.execute {
                try {
                    val n = com.zr.securify.net.AdFilter.update(activity)
                    main.post { result.success(n) }
                } catch (e: Exception) {
                    main.post { result.error("filters", e.message, null) }
                }
            }
            "download" -> {
                val t = tab(call)
                val url = call.argument<String>("url")!!
                downloads.start(t?.id ?: "", url, t?.webView?.settings?.userAgentString, null, null, -1,
                    t?.cookieFor(url), ask = call.argument<Boolean>("ask") != false)
                result.success(null)
            }
            // Asked before it started: go ahead under this name and in this folder, or leave it.
            "downloadTake" -> result.success(downloads.take(call.argument<String>("id")!!, call.argument<String>("name")!!, call.argument<String>("folder")))
            "downloadLeave" -> { downloads.leave(call.argument<String>("id")!!); result.success(null) }
            // The phone's folder is slow to read, so all of these run off the main thread.
            "downloads" -> aside(result, emptyList<Any>()) { downloads.list() }
            "downloadFolders" -> aside(result, emptyList<String>()) { downloads.folders() }
            "downloadPlace" -> aside(result, null) { downloads.place() }
            "downloadPlaceSet" -> { val to = call.argument<String>("tree")?.let(Uri::parse); val bring = call.argument<Boolean>("bring") == true; aside(result, null) { downloads.changePlace(to, bring) } }
            "downloadFile" -> { val id = call.argument<String>("id")!!; aside(result, null) { downloads.fileOf(id) } }
            "downloadMove" -> { val id = call.argument<String>("id")!!; val to = call.argument<String>("folder")!!; val name = call.argument<String>("name"); if (PhoneFiles.isOne(id) || PhoneFiles.isOne(to)) files(result, false) { downloads.move(id, to, name) } else aside(result, false) { downloads.move(id, to, name) } }
            "downloadCopy" -> { val id = call.argument<String>("id")!!; val to = call.argument<String>("folder")!!; files(result, false) { downloads.copy(id, to) } }
            "photoSave" -> { val id = call.argument<String>("id"); val made = java.io.File(call.argument<String>("made")!!); val name = call.argument<String>("name")!!; val mime = call.argument<String>("mime")!!; files(result, null) { downloads.saveEdit(id, made, name, mime) } }
            "photoReplace" -> { val id = call.argument<String>("id")!!; val made = java.io.File(call.argument<String>("made")!!); files(result, false) { downloads.replaceWith(id, made) } }
            "phonePlaces" -> aside(result, null) { if (downloads.files.possible) mapOf("allowed" to downloads.files.allowed, "places" to downloads.files.places()) else null }
            "phoneLook" -> { val f = call.argument<String>("folder")!!; files(result, null) { downloads.look(f) } }
            "phoneFind" -> { val wanted = call.argument<List<String>>("ids")!!; files(result, null) { downloads.find(wanted) } }
            "phoneAllow" -> {
                // Not every maker has the page for one app; the list of all apps is the way round.
                val opened = downloads.files.askIntents().any { runCatching { activity.startActivity(it) }.isSuccess }
                result.success(opened)
            }
            "folderMake" -> { val f = call.argument<String>("folder")!!; aside(result, false) { downloads.makeFolder(f) } }
            "folderMove" -> { val f = call.argument<String>("folder")!!; val to = call.argument<String>("to")!!; aside(result, false) { downloads.moveFolder(f, to) } }
            "folderPut" -> { val f = call.argument<String>("folder")!!; val to = call.argument<String>("to")!!; val copy = call.argument<Boolean>("copy") == true; files(result, false) { downloads.putFolder(f, to, copy) } }
            "folderDelete" -> { val f = call.argument<String>("folder")!!; aside(result, null) { downloads.deleteFolder(f) } }
            "downloadThumb" -> downloads.thumbnail(call.argument<String>("id")!!, call.argument<Int>("size") ?: 256) {
                result.success(it)
            }
            "downloadOpen" -> { downloads.open(call.argument<String>("id")!!); result.success(null) }
            "pageMedia" -> {
                val wv = tab(call)?.webView
                if (wv == null) result.success("[]")
                else wv.evaluateJavascript(VideoScript.COLLECT) { raw ->
                    // The page answers with JSON text inside a JSON string.
                    val text = runCatching { org.json.JSONTokener(raw ?: "null").nextValue() as? String }.getOrNull() ?: "[]"
                    result.success(text)
                }
            }
            "saveSnapshot" -> {
                val bytes = call.argument<ByteArray>("bytes")
                if (bytes != null) downloads.saveBytes("", call.argument<String>("name") ?: "Snapshot.jpg", "image/jpeg", bytes)
                result.success(null)
            }
            "downloadShowInFiles" -> { downloads.showInFiles(call.argument<String>("id")!!); result.success(null) }
            "fetchMedia" -> downloads.fetchBytes(call.argument<String>("id") ?: "", call.argument<String>("url")!!) { result.success(it) }
            "videoOptions" -> downloads.videoOptions(call.argument<String>("id") ?: "", call.argument<String>("info") ?: "{}") { result.success(it) }
            "videoDownload" -> {
                val choice = call.argument<Map<*, *>>("choice")
                if (choice != null) downloads.startVideo(call.argument<String>("id") ?: "", VideoGrab.Choice.fromMap(choice), call.argument<String>("title") ?: "video")
                result.success(null)
            }
            "downloadShare" -> { downloads.share(call.argument<String>("id")!!); result.success(null) }
            "downloadDelete" -> {
                val id = call.argument<String>("id")!!
                aside(result, null) { downloads.delete(id) }
            }
            "downloadCancel" -> { downloads.cancel(call.argument<String>("id")!!); result.success(null) }
            "downloadPause" -> { downloads.pause(call.argument<String>("id")!!); result.success(null) }
            "downloadResume" -> { downloads.resume(call.argument<String>("id")!!); result.success(null) }
            "downloadRetry" -> { downloads.retry(call.argument<String>("id")!!); result.success(null) }
            "downloadApps" -> {
                val id = call.argument<String>("id")!!
                io.execute {
                    val list = runCatching { downloads.apps(id) }.getOrDefault(emptyList())
                    main.post { result.success(list) }
                }
            }
            "downloadOpenWith" -> result.success(
                downloads.openWith(call.argument<String>("id")!!, call.argument<String>("pkg")!!, call.argument<String>("cls")!!),
            )
            "fileApps" -> {
                val file = java.io.File(call.argument<String>("path")!!)
                val mime = call.argument<String>("mime") ?: "*/*"
                io.execute {
                    val list = runCatching { downloads.appsFor(downloads.fileUri(file), mime) }.getOrDefault(emptyList())
                    main.post { result.success(list) }
                }
            }
            "fileOpenWith" -> result.success(
                runCatching {
                    val file = java.io.File(call.argument<String>("path")!!)
                    downloads.openUriWith(downloads.fileUri(file), call.argument<String>("mime") ?: "*/*", call.argument<String>("pkg")!!, call.argument<String>("cls")!!)
                }.getOrDefault(false),
            )
            "downloadDrag" -> result.success(downloads.startDrag(call.argument<String>("id")!!))
            "filePick" -> {
                val cb = fileCallback
                if (call.argument<Boolean>("system") == true) {
                    val intent = chooserIntent
                    chooserIntent = null
                    try {
                        if (intent == null) throw ActivityNotFoundException()
                        activity.startActivityForResult(intent, REQ_FILE)
                    } catch (e: ActivityNotFoundException) {
                        fileCallback = null
                        cb?.onReceiveValue(null)
                    }
                } else {
                    val picked = (call.argument<List<String>>("uris") ?: emptyList()).map { Uri.parse(it) } +
                        (call.argument<List<String>>("downloads") ?: emptyList()).mapNotNull { downloads.contentUri(it) }
                    fileCallback = null
                    chooserIntent = null
                    if (picked.isEmpty()) cb?.onReceiveValue(null)
                    else media.shrinkForUpload(picked, (call.argument<Boolean>("shrink") ?: Prefs.shrinkUploads) && !noJpg, Prefs.webpToJpg && !noJpg) { cb?.onReceiveValue(it.toTypedArray()) }
                }
                result.success(null)
            }
            "mediaAccess" -> result.success(media.access())
            "mediaRequest" -> withAndroidPermissions(
                media.permissions(),
                { result.success(media.access()) },
                { result.success(media.access()) },
            )
            "mediaAlbums" -> media.albums(
                call.argument<Boolean>("images") ?: true,
                call.argument<Boolean>("videos") ?: false,
            ) { result.success(it) }
            "mediaItems" -> media.items(
                call.argument<Boolean>("images") ?: true,
                call.argument<Boolean>("videos") ?: false,
                call.argument<String>("album"),
                call.argument<Int>("offset") ?: 0,
                call.argument<Int>("limit") ?: 120,
            ) { result.success(it) }
            "mediaThumb" -> media.thumbnail(call.argument<String>("uri")!!, call.argument<Int>("size") ?: 256) {
                result.success(it)
            }
            else -> result.notImplemented()
        }
    }

    // ---- Network ------------------------------------------------------------

    private fun modeOf(v: Any?) = when (v as? String) {
        "tor" -> Router.Mode.TOR
        "socks" -> Router.Mode.SOCKS
        "http" -> Router.Mode.HTTP
        else -> Router.Mode.DIRECT
    }

    private fun setNetwork(map: Map<*, *>) {
        val mode = modeOf(map["mode"])
        val secureMode = if (map.containsKey("secureMode")) modeOf(map["secureMode"]) else mode
        fun resolverAt(url: String): DohResolver? = if (!url.startsWith("https://")) null else DohResolver(url).apply {
            onUnreachable = { Router.report("Encrypted DNS is blocked here, so your phone's DNS is used for now") }
        }
        val doh = (map["doh"] as? String)?.trim().orEmpty()
        val dohSecure = (map["dohSecure"] as? String)?.trim() ?: doh
        val normal = resolverAt(doh)
        Router.resolver = normal
        Router.secureResolver = if (dohSecure == doh) normal else resolverAt(dohSecure)
        Router.upstreamHost = (map["host"] as? String)?.trim().orEmpty()
        Router.upstreamPort = (map["port"] as? Number)?.toInt() ?: 0
        Router.upstreamUser = (map["user"] as? String).orEmpty()
        Router.upstreamPass = (map["pass"] as? String).orEmpty()
        (map["blocklist"] as? Boolean)?.let { Blocklist.enabled = it; com.zr.securify.net.AdFilter.enabled = it }
        (map["perTab"] as? Boolean)?.let { Router.perTab = it }
        Router.canTellTabs = Features.multiProfile
        Router.secureMode = secureMode
        Router.mode = mode
        if (Router.usesTor) TorManager.start(activity) else TorManager.stop(activity)
        applyProxy(mode != Router.Mode.DIRECT || secureMode != Router.Mode.DIRECT || Router.resolver != null || Router.secureResolver != null)
    }

    private fun applyProxy(on: Boolean) {
        if (!Features.proxyOverride) return
        val exec = ContextCompat.getMainExecutor(activity)
        if (on && LocalProxy.port > 0) {
            val config = ProxyConfig.Builder()
                .addProxyRule("http://127.0.0.1:${LocalProxy.port}")
                .build()
            ProxyController.getInstance().setProxyOverride(config, exec) {}
        } else {
            ProxyController.getInstance().clearProxyOverride(exec) {}
        }
    }

    private fun torState(): Map<String, Any?> = mapOf(
        "status" to TorManager.status,
        "progress" to TorManager.progress,
        "ready" to TorManager.isReady,
    )

    fun newIdentityForReset() {
        Router.identityEpoch = System.currentTimeMillis()
        if (Router.usesTor) TorManager.newIdentity()
    }

    /** Leftover secure profiles from the last run (the app was closed or killed). */
    /**
     * Deletes the secure profiles left from the last run. Each secure tab and each
     * "new identity" makes a profile, so there can be hundreds. Deleting them all at
     * once froze the app on a blank screen, so this deletes one per main-thread turn.
     */
    private fun cleanUpOldProfiles() {
        if (cleaned || !Features.multiProfile) return
        cleaned = true
        val store = try { ProfileStore.getInstance() } catch (e: Exception) { return }
        val inUse = tabs.values.mapNotNull { it.profile }.toSet()
        val old = store.allProfileNames
            .filter { (it.startsWith(TabHolder.SECURE_PREFIX) && it !in inUse) || HomeJar.orphan(it) }
            .toMutableList()
        fun next() {
            val name = old.removeFirstOrNull() ?: return
            try {
                store.deleteProfile(name)
            } catch (e: Exception) {
                // In use by another window of this run; it gets wiped when its tab closes.
            }
            main.postDelayed({ next() }, 30)
        }
        next()
    }

    // ---- Connection info (site sheet) --------------------------------------

    /**
     * Who this tab appears as, and where the site's server is. Asked the same
     * way the page goes out (same Tor circuit), so "you" is what the site sees.
     * Uses ipwho.is for places, with Cloudflare's trace page as a backup for
     * your own address; both only when the site sheet is opened.
     */
    private fun connectionInfo(pageUrl: String, key: String?): Map<String, Any?> {
        val pageHost = runCatching { java.net.URI(pageUrl).host }.getOrNull().orEmpty()
        val out = HashMap<String, Any?>()
        val mode = Router.modeFor(key)
        out["mode"] = mode.name.lowercase()
        out["perTab"] = mode == Router.Mode.TOR && Router.perTab &&
            key != null && key != TabHolder.SHARED_KEY
        out["you"] = try {
            place(Router.fetch("https://ipwho.is/", pageHost, key))
        } catch (e: Exception) {
            try {
                traceIp(Router.fetch("https://www.cloudflare.com/cdn-cgi/trace", pageHost, key))
            } catch (e2: Exception) {
                mapOf("error" to (e2.message ?: "Couldn't look up your address"))
            }
        }
        if (pageHost.isNotEmpty()) {
            out["site"] = try {
                val ip = serverIp(pageHost, key) ?: throw java.io.IOException("No address found for $pageHost")
                try {
                    place(Router.fetch("https://ipwho.is/$ip", pageHost, key))
                } catch (e: Exception) {
                    mapOf("ip" to ip)
                }
            } catch (e: Exception) {
                mapOf("error" to (e.message ?: "Couldn't look up $pageHost"))
            }
        }
        return out
    }

    private fun place(json: String): Map<String, Any?> {
        val o = org.json.JSONObject(json)
        if (!o.optBoolean("success", true)) throw java.io.IOException(o.optString("message", "Lookup failed"))
        val conn = o.optJSONObject("connection")
        return mapOf(
            "ip" to o.optString("ip"),
            "country" to o.optString("country"),
            "code" to o.optString("country_code"),
            "city" to o.optString("city"),
            "region" to o.optString("region"),
            "isp" to (conn?.optString("isp")?.ifEmpty { null } ?: conn?.optString("org")),
            "asn" to conn?.optInt("asn"),
        )
    }

    private fun traceIp(text: String): Map<String, Any?> {
        val fields = text.lines().mapNotNull { line ->
            val i = line.indexOf('=')
            if (i > 0) line.substring(0, i) to line.substring(i + 1) else null
        }.toMap()
        return mapOf("ip" to fields["ip"], "code" to fields["loc"])
    }

    /** The site's server address: through the same route when a proxy or Tor is on. */
    private fun serverIp(pageHost: String, key: String?): String? {
        if (pageHost.all { it.isDigit() || it == '.' } || pageHost.contains(':')) return pageHost
        if (Router.modeFor(key) == Router.Mode.DIRECT) {
            val r = Router.resolverFor(key)
            val list = if (r != null) r.resolve(pageHost) else java.net.InetAddress.getAllByName(pageHost).toList()
            return list.firstOrNull { it is java.net.Inet4Address }?.hostAddress ?: list.firstOrNull()?.hostAddress
        }
        val json = Router.fetch("https://cloudflare-dns.com/dns-query?name=$pageHost&type=A", pageHost, key)
        val answers = org.json.JSONObject(json).optJSONArray("Answer") ?: return null
        for (i in 0 until answers.length()) {
            val a = answers.getJSONObject(i)
            if (a.optInt("type") == 1) return a.optString("data")
        }
        return null
    }

    // ---- Links, files, permissions, fullscreen ------------------------------

    private fun openExternal(url: String): Boolean {
        return try {
            val intent = com.zr.securify.core.OtherApps.intent(url) ?: return false
            activity.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    /** The page asked for WebP or AVIF and wouldn't take a JPG. */
    private var noJpg = false

    fun showFileChooser(callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Boolean {
        fileCallback?.onReceiveValue(null)
        fileCallback = callback
        val intent = params.createIntent()
        val multiple = params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
        if (multiple) {
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        // Pages that only want pictures or videos get secur-ify's own picker,
        // which can still hand over to Android's.
        val accept = params.acceptTypes.orEmpty()
            .flatMap { it.split(',') }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        noJpg = accept.any { "webp" in it || "avif" in it } && accept.none { it == "*/*" || it == "image/*" || "jpg" in it || "jpeg" in it }
        val imageExt = setOf(".jpg", ".jpeg", ".png", ".gif", ".webp", ".heic", ".heif", ".bmp", ".avif")
        val videoExt = setOf(".mp4", ".webm", ".mov", ".mkv", ".3gp", ".m4v")
        fun isImage(a: String) = a.startsWith("image/") || a in imageExt
        fun isVideo(a: String) = a.startsWith("video/") || a in videoExt
        if (accept.isNotEmpty() && accept.all { isImage(it) || isVideo(it) } && !params.isCaptureEnabled) {
            chooserIntent = intent
            emitGlobal("filePicker", mapOf(
                "images" to accept.any { isImage(it) },
                "videos" to accept.any { isVideo(it) },
                "multiple" to multiple,
            ))
            return true
        }
        chooserIntent = null
        return try {
            activity.startActivityForResult(intent, REQ_FILE)
            true
        } catch (e: ActivityNotFoundException) {
            fileCallback = null
            false
        }
    }

    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQ_FILE) return false
        val cb = fileCallback ?: return true
        fileCallback = null
        if (resultCode != Activity.RESULT_OK || data == null) {
            cb.onReceiveValue(null)
            return true
        }
        val clip: ClipData? = data.clipData
        val uris = if (clip != null && clip.itemCount > 0) {
            Array(clip.itemCount) { clip.getItemAt(it).uri }
        } else {
            WebChromeClient.FileChooserParams.parseResult(resultCode, data) ?: data.data?.let { arrayOf(it) }
        }
        if (uris == null || uris.isEmpty()) cb.onReceiveValue(uris)
        else media.shrinkForUpload(uris.toList(), Prefs.shrinkUploads && !noJpg, jpg = Prefs.webpToJpg && !noJpg) { cb.onReceiveValue(it.toTypedArray()) }
        return true
    }

    fun askPermission(tabId: String, request: PermissionRequest) {
        val id = nextRequest++
        permissionRequests[id] = request
        val kinds = request.resources.map {
            when (it) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "camera"
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "microphone"
                PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> "protected media"
                PermissionRequest.RESOURCE_MIDI_SYSEX -> "MIDI"
                else -> it
            }
        }
        emit(tabId, "permission", mapOf("request" to id, "origin" to request.origin.toString(), "kinds" to kinds))
    }

    fun askLocation(tabId: String, origin: String, callback: GeolocationPermissions.Callback) {
        val id = nextRequest++
        locationRequests[id] = origin to callback
        emit(tabId, "permission", mapOf("request" to id, "origin" to origin, "kinds" to listOf("location"), "location" to true))
    }

    private fun respondPermission(id: Int, allow: Boolean) {
        val req = permissionRequests.remove(id) ?: return respondLocation(id, allow)
        if (!allow) return req.deny()
        val needed = ArrayList<String>()
        if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in req.resources) needed += Manifest.permission.CAMERA
        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in req.resources) needed += Manifest.permission.RECORD_AUDIO
        withAndroidPermissions(needed, { req.grant(req.resources) }, { req.deny() })
    }

    private fun respondLocation(id: Int, allow: Boolean) {
        val (origin, cb) = locationRequests.remove(id) ?: return
        if (!allow) return cb.invoke(origin, false, false)
        withAndroidPermissions(
            listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION),
            { cb.invoke(origin, true, false) },
            { cb.invoke(origin, false, false) },
        )
    }

    private fun withAndroidPermissions(perms: List<String>, grant: () -> Unit, deny: () -> Unit) {
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) return grant()
        pendingDeny?.invoke()
        pendingGrant = grant
        pendingDeny = deny
        activity.requestPermissions(missing.toTypedArray(), REQ_PERMISSION)
    }

    fun onRequestPermissionsResult(requestCode: Int, results: IntArray): Boolean {
        if (requestCode != REQ_PERMISSION) return false
        val ok = results.isNotEmpty() && results.any { it == PackageManager.PERMISSION_GRANTED }
        if (ok) pendingGrant?.invoke() else pendingDeny?.invoke()
        pendingGrant = null
        pendingDeny = null
        return true
    }

    fun showFullscreen(tabId: String, view: View, callback: WebChromeClient.CustomViewCallback) {
        hideFullscreen()
        val decor = activity.window.decorView as ViewGroup
        view.setBackgroundColor(android.graphics.Color.BLACK)
        decor.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        fullscreenView = view
        fullscreenCallback = callback
        val ctl = WindowCompat.getInsetsController(activity.window, decor)
        ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctl.hide(WindowInsetsCompat.Type.systemBars())
        emit(tabId, "fullscreen", mapOf("on" to true))
    }

    fun hideFullscreen(): Boolean {
        val view = fullscreenView ?: return false
        val decor = activity.window.decorView as ViewGroup
        decor.removeView(view)
        fullscreenView = null
        WindowCompat.getInsetsController(activity.window, decor).show(WindowInsetsCompat.Type.systemBars())
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
        emitGlobal("fullscreen", mapOf("on" to false))
        return true
    }

    fun onDrop(data: Map<String, Any?>) = emitGlobal("drop", data)

    /**
     * Text and link drags over the app, at window pixels (x, y), from a page when
     * inPage. Returns true when the app took the drop. Set by the activity.
     */
    var linkDrag: ((event: android.view.DragEvent, x: Float, y: Float, inPage: Boolean) -> Boolean)? = null

    /** Works something out off the main thread, and answers with [none] when it goes wrong. */
    private fun aside(result: Result, none: Any?, work: () -> Any?) = away(io, result, none, work)

    /** As [aside], for what can take minutes, like copying a big video. The rest of the app's work doesn't wait behind it. */
    private fun files(result: Result, none: Any?, work: () -> Any?) = away(fileIo, result, none, work)
    private val fileIo = Executors.newCachedThreadPool()

    private fun away(on: java.util.concurrent.Executor, result: Result, none: Any?, work: () -> Any?) = on.execute {
        val answer = runCatching(work).getOrElse { com.zr.securify.Diag.error("download", "Something in the downloads folder failed", it); none }
        main.post { result.success(answer) }
    }

    /**
     * Whether something of the app's lies over the page at window pixels (x, y) for a mouse button,
     * the right one or another. Android hands mouse buttons to the page even then. Set by the activity.
     */
    /** What to tell a page about its notes, from its address and how wide it's shown, or null when it has none. */
    var pinsFor: ((url: String, width: Int) -> String?)? = null
    var covered: ((x: Float, y: Float, right: Boolean) -> Boolean)? = null

    /** The bars over a tab's page, while a pane shows it. Set by the activity. */
    var slide: (tab: String) -> com.zr.securify.browser.BarSlide? = { null }

    /**
     * The app left the screen: every page stops its timers and scripts, so open
     * tabs don't use the battery in the background. Downloads and Tor carry on.
     */
    fun pauseAll() {
        away = true
        ext.pause()
        // Media that's playing carries on (its tab keeps running), with its notification.
        tabs.values.filter { !MediaCenter.holds(it.id) }.forEach { it.webView?.onPause() }
        if (MediaCenter.tab == null) tabs.values.firstNotNullOfOrNull { it.webView }?.pauseTimers()
    }

    /** Back on screen: the pages showing in a pane run again. */
    fun resumeAll() {
        away = false
        ext.resume()
        tabs.values.firstNotNullOfOrNull { it.webView }?.resumeTimers()
        tabs.values.filter { it.showing }.forEach { it.webView?.onResume(); it.catchUp() }
    }

    fun dispose() {
        ext.dispose()
        MediaCenter.stop()
        // A new window may already have put its own here.
        if (MediaCenter.onLetGo === letGo) MediaCenter.onLetGo = null
        TorManager.listeners.remove(torListener)
        Router.onProblem = null
        listener = null
        tabs.values.forEach { it.close() }
        tabs.clear()
        downloads.dispose()
        io.shutdown()
        fileIo.shutdown()
    }

    /** The answer to one [call]. */
    interface Result {
        fun success(value: Any?)
        fun error(code: String, message: String?, details: Any?)
        fun notImplemented()
    }

    /** One command and its arguments (a map, or a single value). */
    class Call(val method: String, val arguments: Any?) {
        @Suppress("UNCHECKED_CAST")
        fun <T> argument(key: String): T? = (arguments as? Map<*, *>)?.get(key) as T?

        @Suppress("UNCHECKED_CAST")
        fun <T> arguments(): T? = arguments as T?
    }

    companion object {
        const val REQ_FILE = 4101
        const val REQ_PERMISSION = 4102
        @Volatile private var cleaned = false
        @Volatile private var windows = 0
    }
}
