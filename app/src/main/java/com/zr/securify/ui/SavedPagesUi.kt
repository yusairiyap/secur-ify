package com.zr.securify.ui

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil
import com.zr.securify.data.SavedPage
import com.zr.securify.data.ThemeArea
import java.text.DateFormat
import java.util.Date

/** Keeps the whole page on the phone. A secure tab leaves nothing behind by itself, so there it asks first. */
fun AppState.savePage(tab: BrowserTab) = ui.launch {
    val view = host.tabs[tab.id]?.webView ?: return@launch
    if (tab.secure && !ui.confirm("Keep this page?", "It stays on your phone after the secure tab closes.", yes = "Keep it", icon = Icons.Rounded.Shield)) return@launch
    if (tab.failed != null || tab.loading && tab.progress < 60) return@launch ui.toast("Wait for the page to open first")
    val url = tab.url
    val title = tab.title.ifBlank { UrlUtil.host(url) }
    val id = saved.fresh()
    view.saveWebArchive(saved.file(id).absolutePath, false) { path ->
        if (path == null || saved.file(id).length() == 0L) {
            saved.file(id).delete()
            return@saveWebArchive ui.notify("Couldn't save this page", Icons.Rounded.OfflinePin, tone = NoticeTone.BAD)
        }
        saved.add(id, url, title)
        ui.notify("Saved for offline", Icons.Rounded.OfflinePin, tone = NoticeTone.GOOD, detail = fileSize(saved.file(id).length()), actions = listOf("Saved pages" to { openSavedPages(tab); Unit }))
    }
}

fun AppState.openSavedPages(tab: BrowserTab) = ui.launch {
    val pick = ui.sheet<SavedPage>(area = ThemeArea.LIBRARY) { SavedList { close(it) } }
    if (pick != null) openSavedPage(pick)
}

@Composable
private fun SavedList(onOpen: (SavedPage) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val list = app.saved.list
    Panel(Icons.Rounded.OfflinePin, "Saved pages", if (list.isEmpty()) null else "${list.size} · ${fileSize(list.sumOf { it.size })}") {
        if (list.isEmpty()) EmptyState(Icons.Rounded.OfflinePin, "Nothing saved yet", "Menu > Save for offline")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (p in list.toList()) androidx.compose.runtime.key(p.id) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(App.colors.pill).clickable { onOpen(p) }.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SiteIcon(p.url, 32.dp, title = p.title, lookUp = false)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${UrlUtil.host(p.url)} · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(p.time))} · ${fileSize(p.size)}",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton({ app.ui.launch { if (app.ui.confirm("Delete this copy?", p.title, yes = "Delete", danger = true)) app.saved.remove(p) } }) { Icon(Icons.Rounded.Delete, "Delete", tint = cs.onSurfaceVariant) }
                }
            }
        }
    }
}

/** A saved page on its own screen. Nothing in it can reach the internet. */
fun AppState.openSavedPage(p: SavedPage) = ui.launch {
    val url = ui.screen<String>(area = ThemeArea.LIBRARY) { SavedFace(p, { close(null) }) { close(it) } }
    if (url != null) model.newTab(url = url)
}

@Composable
private fun SavedFace(p: SavedPage, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val view = remember { arrayOfNulls<WebView>(1) }
    DisposableEffect(Unit) { onDispose { view[0]?.destroy(); view[0] = null } }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Saved ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(p.time))}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            IconButton({ onOpen(p.url) }) { Icon(Icons.Rounded.Public, "Open the live page") }
        }
        AndroidView({ c ->
            WebView(c).also { wv ->
                view[0] = wv
                wv.settings.apply {
                    javaScriptEnabled = false
                    // Only for the saved file itself.
                    allowFileAccess = true
                    blockNetworkLoads = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                }
                wv.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                        val u = request.url.toString()
                        if (request.hasGesture() && u.startsWith("http")) onOpen(u)
                        return true
                    }
                    override fun onRenderProcessGone(v: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean { onBack(); return true }
                }
                wv.loadUrl("file://" + app.saved.file(p.id).absolutePath)
            }
        }, Modifier.weight(1f).fillMaxWidth().background(Color.White).windowInsetsPadding(WindowInsets.navigationBars))
    }
}
