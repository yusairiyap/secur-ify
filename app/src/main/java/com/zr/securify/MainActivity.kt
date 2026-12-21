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

    override fun onCreate(savedInstanceState: Bundle?) {
        Diag.init(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val prefs = SavedPrefs(this)
        google = com.zr.securify.core.GoogleBackup(this, prefs)
        val settings = Settings(prefs).apply { load() }
        // In a desktop window, draw the title bar ourselves so the tabs can sit in it, when that's turned on.
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            val t = android.view.WindowInsetsController.APPEARANCE_TRANSPARENT_CAPTION_BAR_BACKGROUND
            window.insetsController?.setSystemBarsAppearance(if (settings.captionTabs) t else 0, t)
        }
        val library = Library(prefs).apply { load() }
        Diagnostics.load(this, prefs)
        Diag.enabled = Diagnostics.enabled
        IconCache.init(this)
        com.zr.securify.data.PageShots.init(this)

        val h = BrowserHost(this)
        h.setInitialUrl(urlFrom(intent))
        host = h
        val model = BrowserModel(NativeBrowser(h), settings, library, lifecycleScope)
        val ui = Ui(lifecycleScope)
        val state = AppState(this, prefs, settings, library, h, model, ui)
        app = state

        lifecycleScope.launch {
            model.init()
            autoBackup()
            (NativeBrowser(h).call("diagnosticsTake") as? String)?.let { if (it.isNotBlank()) Diagnostics.importNative(it) }
        }

        window.decorView.setOnDragListener(::onDrag)

        setContent {
            SecurifyTheme(settings.themeMode, settings.accent) {
                CompositionLocalProvider(LocalApp provides state, LocalUi provides ui) {
                    BrowserScreen()
                }
            }
            LaunchedEffect(Unit) {
                snapshotFlow { settings.highRefresh }.collect { setHighRefresh(it) }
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
        if (!g.auto || g.account == null) return
        if (System.currentTimeMillis() - g.lastBackup < 24 * 60 * 60 * 1000L) return
        lifecycleScope.launch {
            kotlinx.coroutines.delay(8000)
            runCatching {
                val json = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.zr.securify.core.BackupData.export(this@MainActivity) }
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
        host?.resumeAll()
    }

    override fun onStop() {
        super.onStop()
        host?.pauseAll()
        // The app can be swiped away from here, so the pane layout is saved now.
        app?.model?.saveLayoutNow()
    }

        override fun onDestroy() {
        app?.model?.dispose()
        host?.dispose()
        host = null
        super.onDestroy()
    }

    /** Links, text and files dropped onto secur-ify from another app or window. */
    private fun onDrag(v: View, event: DragEvent): Boolean {
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> return true
            DragEvent.ACTION_DROP -> {
                val h = host ?: return false
                val clip = event.clipData ?: return false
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

    private fun urlFrom(intent: Intent?): String? {
        intent ?: return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_WEB_SEARCH -> intent.getStringExtra("query")
            else -> null
        }
    }
}
