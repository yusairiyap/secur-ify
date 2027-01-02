package com.zr.securify

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.DragEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import com.zr.securify.browser.BrowserModel
import com.zr.securify.browser.NativeBrowser
import com.zr.securify.core.Diagnostics
import com.zr.securify.core.SavedPrefs
import com.zr.securify.core.SecurifyTheme
import com.zr.securify.data.IconCache
import com.zr.securify.data.Library
import com.zr.securify.data.Settings
import com.zr.securify.ui.dropLink
import com.zr.securify.ui.takeSynced
import com.zr.securify.ui.AppState
import com.zr.securify.ui.BrowserScreen
import com.zr.securify.ui.LocalApp
import com.zr.securify.ui.LocalUi
import com.zr.securify.ui.Ui
import com.zr.securify.web.BrowserHost
import kotlinx.coroutines.launch

/**
 * The one window. The pages are native WebViews kept by [BrowserHost]; every
 * screen around them is Jetpack Compose.
 */
class MainActivity : ComponentActivity() {
    private var host: BrowserHost? = null
    internal var app: AppState? = null
        private set

    /** The photo picker has to be set up before the window starts. */
    val photos = com.zr.securify.core.Photos(this)

    /** The file picker for saving and opening bookmark files. */
    val docFiles = com.zr.securify.core.DocFiles(this)

    /** Backup to Google Drive. Made in onCreate, once the saved settings are open. */
    lateinit var google: com.zr.securify.core.GoogleBackup
        private set

    /** Keeps this device and the others the same, when that's turned on. */
    lateinit var sync: com.zr.securify.core.SyncRunner
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        Diag.init(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        com.zr.securify.core.Profiles.load(this)
        val prefs = com.zr.securify.core.Profiles.prefs(this)
        // The Google account and the diagnostics log are the same in every profile.
        val shared = SavedPrefs(this)
        google = com.zr.securify.core.GoogleBackup(this, shared)
        sync = com.zr.securify.core.SyncRunner(applicationContext, google) { app?.takeSynced(it) }
        val settings = Settings(prefs).apply { load() }
        // In a desktop window, draw the title bar ourselves so the tabs can sit in it, when that's turned on.
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            val t = android.view.WindowInsetsController.APPEARANCE_TRANSPARENT_CAPTION_BAR_BACKGROUND
            window.insetsController?.setSystemBarsAppearance(if (settings.captionTabs) t else 0, t)
        }
        com.zr.securify.core.AppLock.start(this, settings)
        val library = Library(prefs).apply { load() }
        Diagnostics.load(this, shared)
        Diag.enabled = Diagnostics.enabled
        com.zr.securify.core.LastExit.look(this)
        IconCache.init(this)
        com.zr.securify.data.PageShots.init(this)

        com.zr.securify.net.Online.start(this)
        val h = BrowserHost(this)
        h.setInitialUrl(urlFrom(intent))
        host = h
        val model = BrowserModel(NativeBrowser(h), settings, library, lifecycleScope)
        val ui = Ui(lifecycleScope)
        val state = AppState(this, prefs, settings, library, h, model, ui)
        app = state
        runCatching { state.addons.load() }.onFailure { Diag.error("extensions", "Couldn't load the extensions", it) }

        lifecycleScope.launch {
            model.init()
            autoBackup()
            (NativeBrowser(h).call("diagnosticsTake") as? String)?.let { if (it.isNotBlank()) Diagnostics.importNative(it) }
        }

        window.decorView.setOnDragListener(::onDrag)
        h.linkDrag = ::linkDrag
        h.slide = { tab -> model.paneOfTab(tab)?.let { app?.slide(it) } }
        h.covered = { x, y, right -> app?.ui?.covers(x, y, right) == true }

        h.pinsFor = { url, width -> app?.pins?.forPage(url, width) }

        setContent {
            SecurifyTheme(settings) {
                CompositionLocalProvider(LocalApp provides state, LocalUi provides ui) {
                    BrowserScreen()
                }
            }
            // The video player on pages takes the accent of the version showing.
            val night = androidx.compose.foundation.isSystemInDarkTheme()
            LaunchedEffect(night) { state.model.applyPrefs() }
            LaunchedEffect(Unit) {
                snapshotFlow { settings.highRefresh }.collect { setHighRefresh(it) }
            }
            LaunchedEffect(Unit) {
                snapshotFlow {
                    com.zr.securify.core.LockRules.hides(settings.hideScreen, model.panes.any { p -> model.paneTabs[p]?.let { model.tabById(it) }?.secure == true })
                }.collect { hide ->
                    val f = android.view.WindowManager.LayoutParams.FLAG_SECURE
                    if (hide) window.addFlags(f) else window.clearFlags(f)
                }
            }
            LaunchedEffect(Unit) {
                // Drawn once: this start worked, so the next one needn't be careful.
                window.decorView.post { library.markStarted() }
            }
        }
    }

    /** The daily backup to Google Drive, when it's turned on and the last one is a day old. */
    private fun autoBackup() {
        val g = google
        if (!g.auto || g.account == null || com.zr.securify.net.Online.now != com.zr.securify.net.Online.State.ON) return
        if (System.currentTimeMillis() - g.lastBackup < 24 * 60 * 60 * 1000L) return
        lifecycleScope.launch {
            kotlinx.coroutines.delay(8000)
            runCatching {
                val json = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.zr.securify.core.BackupData.export(this@MainActivity).json }
                g.upload(json, interactive = false)
            }
                .onFailure { com.zr.securify.Diag.log("warn", "backup", "Daily backup failed: ${it.message}") }
        }
    }

    /** Picks the fastest refresh rate at the current resolution, or lets Android choose. */
    private fun setHighRefresh(on: Boolean) {
        val d = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display
            else @Suppress("DEPRECATION") windowManager.defaultDisplay
        d ?: return
        val attrs = window.attributes
        if (on) {
            val now = d.mode
            val best = d.supportedModes
                .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
                .maxByOrNull { it.refreshRate } ?: return
            attrs.preferredDisplayModeId = best.modeId
            attrs.preferredRefreshRate = best.refreshRate
        } else {
            attrs.preferredDisplayModeId = 0
            attrs.preferredRefreshRate = 0f
        }
        window.attributes = attrs
    }

    /** Keyboard shortcuts come before the page. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        // Behind the lock no key may reach the page or a shortcut.
        if (com.zr.securify.core.AppLock.app) {
            if (event.keyCode == android.view.KeyEvent.KEYCODE_ENTER && event.action == android.view.KeyEvent.ACTION_UP) {
                lifecycleScope.launch { com.zr.securify.core.AppLock.openApp(this@MainActivity) }
            }
            return event.keyCode != android.view.KeyEvent.KEYCODE_BACK || super.dispatchKeyEvent(event)
        }
        if (app?.keys?.onKey(event) == true) return true
        // Left alone, Android can turn an unused Escape into Back, which would leave the page.
        return super.dispatchKeyEvent(event) || event.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE
    }

    private var dropping = false

    /** A second tap while a screen is still opening isn't for what's under it. */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        sync.touch()
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) dropping = app?.ui?.early(ev.eventTime) == true
        if (!dropping && app?.mouse?.onTouch(ev, { super.dispatchTouchEvent(it) }, { super.dispatchGenericMotionEvent(it) }) == true) return true
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN || ev.actionMasked == android.view.MotionEvent.ACTION_UP) app?.flights?.touched(ev.x, ev.y)
        return dropping || super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(ev: android.view.MotionEvent): Boolean =
        com.zr.securify.core.AppLock.app || app?.keys?.onWheel(ev) == true || app?.mouse?.onButton(ev) == true || super.dispatchGenericMotionEvent(ev)

    /** The list Android shows for its own shortcut key. */
    override fun onProvideKeyboardShortcuts(data: MutableList<android.view.KeyboardShortcutGroup>, menu: android.view.Menu?, deviceId: Int) {
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
        val dev = app?.settings?.devTools == true
        for ((group, list) in com.zr.securify.ui.Shortcut.entries.filter { !it.dev || dev }.groupBy { it.group }) {
            val binds = app?.keys?.binds ?: com.zr.securify.ui.Binds()
            data.add(android.view.KeyboardShortcutGroup(group, list.mapNotNull { s ->
                val c = binds.waysTo(s, com.zr.securify.ui.By.KEYS).firstOrNull()?.combo ?: return@mapNotNull null
                var mods = 0
                if (c.ctrl) mods = mods or android.view.KeyEvent.META_CTRL_ON
                if (c.shift) mods = mods or android.view.KeyEvent.META_SHIFT_ON
                if (c.alt) mods = mods or android.view.KeyEvent.META_ALT_ON
                android.view.KeyboardShortcutInfo(s.label, c.key, mods)
            }))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        urlFrom(intent)?.let { host?.openUrlFromIntent(it) }
    }

    @Deprecated("Needed for the WebView file chooser")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (host?.onActivityResult(requestCode, resultCode, data) == true) return
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        if (host?.onRequestPermissionsResult(requestCode, grantResults) == true) return
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    override fun onStart() {
        super.onStart()
        app?.let { com.zr.securify.core.AppLock.shown(this, it.settings) }
        host?.resumeAll()
        sync.start()
    }

    /** In the background with memory getting short: what's only for looks goes first. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) host?.let { it.pastShots.clear(); it.tapShot = null; it.tabs.values.toList().forEach { t -> t.letGo() } }
    }

    override fun onStop() {
        super.onStop()
        com.zr.securify.core.AppLock.hidden()
        host?.pauseAll()
        // The app can be swiped away from here, so the pane layout is saved now.
        app?.model?.saveLayoutNow()
        sync.stop()
    }

    override fun onDestroy() {
        sync.close()
        app?.reader?.voice?.close()
        app?.model?.dispose()
        host?.dispose()
        host = null
        super.onDestroy()
    }

    /** Links, text and files dropped onto secur-ify from another app or window. */
    private fun onDrag(v: View, event: DragEvent): Boolean {
        if (event.action != DragEvent.ACTION_DRAG_STARTED && !hasFiles(event)) linkDrag(event, event.x, event.y, false)
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> return true
            DragEvent.ACTION_DROP -> {
                val h = host ?: return false
                val clip = event.clipData ?: return false
                // A link or text: opened where it was dropped, in that pane or a new one.
                if (!hasFiles(event)) return true
                // secur-ify's own files, let go over secur-ify: they're here already, so nothing is brought in again.
                // Only another pane of the files panel has a use for them.
                if (com.zr.securify.web.OwnFiles.isOne(event.clipDescription)) { app?.filesBack?.invoke(androidx.compose.ui.geometry.Offset(event.x, event.y)); return true }
                val permissions = requestDragAndDropPermissions(event)
                val texts = ArrayList<String>()
                val files = ArrayList<String>()
                for (i in 0 until clip.itemCount) {
                    val item = clip.getItemAt(i)
                    val uri = item.uri
                    if (uri != null && (uri.scheme == "content" || uri.scheme == "file")) {
                        val mime = if (i < clip.description.mimeTypeCount) clip.description.getMimeType(i) else null
                        h.downloads.importUri(uri, mime)?.let { files += it }
                    } else {
                        (uri?.toString() ?: item.text?.toString())?.let { texts += it }
                    }
                }
                permissions?.release()
                val density = resources.displayMetrics.density
                h.onDrop(mapOf(
                    "x" to event.x / density,
                    "y" to event.y / density,
                    "texts" to texts,
                    "files" to files,
                ))
                return true
            }
        }
        return true
    }

    private fun hasFiles(event: DragEvent): Boolean {
        val desc = event.clipDescription ?: return false
        return (0 until desc.mimeTypeCount).any { val m = desc.getMimeType(it); !m.startsWith("text/") }
    }

    /** The dragged text, or the link it carries, or null. */
    private fun dragText(event: DragEvent): String? {
        (event.localState as? com.zr.securify.web.LinkDrag)?.let { return it.url }
        val clip = event.clipData ?: return null
        if (clip.itemCount == 0) return null
        val item = clip.getItemAt(0)
        return (item.uri?.toString()?.takeIf { it.startsWith("http") } ?: item.text?.toString())?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Links and text dragged over the app, from its pages or another app, at
     * window pixels (x, y): the panes show where a drop would go, and a link
     * dropped there opens in that pane, or in a new pane on the side it was
     * dropped on. Returns true when the app took the drop.
     */
    private var dragFrom: androidx.compose.ui.geometry.Offset? = null
    private var dragArmed = false

    private fun linkDrag(event: DragEvent, x: Float, y: Float, inPage: Boolean): Boolean {
        val a = app ?: return false
        val origin = IntArray(2)
        findViewById<View>(android.R.id.content).getLocationInWindow(origin)
        val at = androidx.compose.ui.geometry.Offset(x - origin[0], y - origin[1])
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> { dragFrom = null; dragArmed = false; return false }
            DragEvent.ACTION_DRAG_ENTERED, DragEvent.ACTION_DRAG_LOCATION -> {
                // A page starts its own drag of a held link as soon as the finger
                // moves a little, so nothing shows until the finger is well away.
                val from = dragFrom ?: at.also { dragFrom = it }
                if (!dragArmed && (at - from).getDistance() < 72f * resources.displayMetrics.density) return false
                dragArmed = true
                val label = (event.localState as? com.zr.securify.web.LinkDrag)?.url
                    ?: event.clipDescription?.label?.toString()?.takeIf { it.isNotBlank() && it != "link" }
                    ?: "Link"
                if (a.drag.link == null || a.drag.linkText == null) a.drag.hoverLink(at, label) else a.drag.hoverLink(at, null)
            }
            DragEvent.ACTION_DRAG_ENDED -> { a.drag.hoverLink(null, null); dragFrom = null; dragArmed = false }
            DragEvent.ACTION_DROP -> {
                if (!dragArmed) { a.drag.hoverLink(null, null); return false }
                val text = dragText(event)
                a.drag.hoverLink(at, null)
                val took = text != null && a.dropLink(text, inPage)
                a.drag.hoverLink(null, null)
                return took
            }
        }
        return false
    }

    private fun urlFrom(intent: Intent?): String? {
        intent ?: return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_WEB_SEARCH -> intent.getStringExtra("query")
            else -> null
        }
    }
}
