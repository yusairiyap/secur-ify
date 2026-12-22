package com.zr.securify.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zr.securify.browser.BrowserTab
import com.zr.securify.dev.DevSession
import com.zr.securify.dev.DevTool
import com.zr.securify.dev.PageScripts
import com.zr.securify.web.TabHolder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** The screen size a tab's page is being tested at, in the page's own pixels. */
data class TestSize(val name: String, val width: Int, val height: Int) {
    val turned get() = copy(width = height, height = width)
}

/** The developer tools that are open, by tab. */
@Stable
class DevTools(private val app: AppState) {
    val open = mutableStateMapOf<String, DevSession>()
    val sizes = mutableStateMapOf<String, TestSize>()

    /** The panel covers the whole pane. */
    var full by mutableStateOf(false)
    private val main = Handler(Looper.getMainLooper())

    fun of(tab: BrowserTab): DevSession? = open[tab.id]

    fun show(tab: BrowserTab, tool: DevTool? = null): DevSession? {
        if (!app.settings.devTools || !tab.created || tab.showHome) return null
        val s = open[tab.id] ?: start(tab)
        if (tool != null) s.tool = tool
        return s
    }

    private fun start(tab: BrowserTab): DevSession {
        app.host.setDebugging(true)
        val s = DevSession(
            scope = app.ui.scope,
            post = { main.post(it) },
            open = app.host::debugPipe,
            address = { app.host.tabs[tab.id]?.webView?.url.orEmpty() },
            mark = { script -> evaluate(tab.id, script) },
        )
        s.keepLog = app.settings.devKeep
        s.keepNetwork = app.settings.devKeep
        open[tab.id] = s
        s.connect()
        return s
    }

    private suspend fun evaluate(id: String, script: String): Boolean {
        val wv = app.host.tabs[id]?.webView ?: return false
        if (!wv.settings.javaScriptEnabled) return false
        val done = CompletableDeferred<Unit>()
        wv.evaluateJavascript(script) { done.complete(Unit) }
        return withTimeoutOrNull(1500) { done.await() } != null
    }

    fun close(id: String) {
        val s = open.remove(id) ?: return
        stopPicking(id)
        // Straight to the page, because the line to it is about to close.
        app.host.tabs[id]?.webView?.let { wv ->
            if (s.typing) wv.evaluateJavascript("${PageScripts.EDIT_TEXT}='off'", null)
            if (s.outline) wv.evaluateJavascript(PageScripts.outline(false), null)
        }
        s.end()
        setSize(id, null)
        full = false
        // Nothing may listen in on the pages once the tools are gone.
        if (open.isEmpty()) app.host.setDebugging(false)
    }

    fun toggle(tab: BrowserTab, tool: DevTool? = null) {
        val s = of(tab)
        if (s != null && (tool == null || s.tool == tool)) close(tab.id) else show(tab, tool)
    }

    /** Lets go of tools whose tabs have closed. */
    fun prune(live: Set<String>) = open.keys.filter { it !in live }.forEach { close(it) }

    fun closeAll() = open.keys.toList().forEach { close(it) }

    /** The next tap on the page picks an element. */
    fun startPicking(tab: BrowserTab) {
        val s = show(tab, DevTool.ELEMENTS) ?: return
        val holder = app.host.tabs[tab.id] ?: return
        s.picking = true
        full = false
        holder.picker = object : TabHolder.Picker {
            override fun over(fx: Float, fy: Float) = s.hoverAt(fx, fy)
            override fun pick(fx: Float, fy: Float) {
                holder.picker = null
                s.pickAt(fx, fy)
            }
        }
    }

    fun stopPicking(id: String) {
        app.host.tabs[id]?.picker = null
        open[id]?.let { if (it.picking) { it.picking = false; it.highlight(null) } }
    }

    fun setSize(id: String, size: TestSize?) {
        if (size == null) sizes.remove(id) else sizes[id] = size
        app.model.native.tab("pageSize", id, mapOf("width" to (size?.width ?: 0), "height" to (size?.height ?: 0)))
    }
}
