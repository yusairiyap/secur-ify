package com.zr.securify

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.DragEvent
import android.view.View
import com.zr.securify.web.BrowserHost
import com.zr.securify.web.TabViewFactory
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private var host: BrowserHost? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val h = BrowserHost(this, flutterEngine.dartExecutor.binaryMessenger)
        h.setInitialUrl(urlFrom(intent))
        flutterEngine.platformViewsController.registry.registerViewFactory("securify/tab", TabViewFactory(h))
        host = h
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "securify/display").setMethodCallHandler { call, result ->
            when (call.method) {
                "highRefresh" -> {
                    setHighRefresh(call.arguments as? Boolean ?: true)
                    result.success(null)
                }
                else -> result.notImplemented()
            }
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

    override fun onCreate(savedInstanceState: Bundle?) {
        Diag.init(this)
        super.onCreate(savedInstanceState)
        window.decorView.setOnDragListener(::onDrag)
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

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (host?.onRequestPermissionsResult(requestCode, grantResults) == true) return
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    @Deprecated("Back closes a fullscreen video first")
    override fun onBackPressed() {
        if (host?.hideFullscreen() == true) return
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onDestroy() {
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
