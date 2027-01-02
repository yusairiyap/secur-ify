package com.zr.securify.ui

import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil

private class Quick(val icon: ImageVector, val label: String, val secure: Boolean = false, val onTap: () -> Unit)

/** One more action under the big buttons. */
private class Extra(val icon: ImageVector, val title: String, val subtitle: String? = null, val onTap: () -> Unit)

private val MEDIA_FILE = Regex("\\.(jpe?g|png|gif|webp|avif|bmp|heic)([?#]|$)", RegexOption.IGNORE_CASE)

/**
 * The hold menu for a link, picture or video on a page: what was pressed at
 * the top, the four most used actions as big buttons, the rest in a group.
 * With the floating style on, the same actions show as a small menu where you
 * pressed. Nothing here loads the picture again, so a press never leaks past Tor.
 */
fun AppState.showPageMenu(link: String?, image: String?, tab: BrowserTab, pane: String, at: Offset? = null, video: String? = null, mouse: Boolean = false, text: String? = null, editable: Boolean = false) {
    val target = link ?: image ?: videoAddress(video) ?: ""
    // A right click opens a menu anywhere on the page. A hold only does on something you can use.
    if (target.isEmpty() && video == null && !mouse) return
    val app = this
    // A right click somewhere else moves the menu there.
    ui.closePopups()
    ui.launch {
        var closer: (() -> Unit)? = null
        lateinit var clipboardSet: (String) -> Unit
        fun run(f: () -> Unit) { closer?.invoke(); f() }
        fun copy(text: String, what: String) = run {
            clipboardSet(text)
            app.ui.toast("$what copied")
        }
        fun share(text: String) = run { model.native.send("share", mapOf("text" to text)) }
        fun download(url: String) = run { model.native.tab("download", tab.id, mapOf("url" to url)) }
        fun openTab(url: String, secure: Boolean = tab.secure) = run {
            model.newTab(url = url, secure = secure, pane = pane, show = !app.settings.newTabsInBackground, opener = tab.id)
        }
        val videoUrl = videoAddress(video)

        val quick = when {
            link != null -> listOf(
                Quick(Icons.Rounded.Tab, "New tab") { openTab(link) },
                Quick(Icons.Rounded.Shield, "Secure tab", secure = true) { openTab(link, secure = true) },
                Quick(Icons.Rounded.ContentCopy, "Copy") { copy(link, "Link") },
                Quick(Icons.Outlined.Share, "Share") { share(link) },
            )
            image != null -> listOf(
                Quick(Icons.Outlined.Image, "Open") { run { app.openImageViewer(image, tab, pane) } },
                Quick(Icons.Rounded.Download, "Download") { download(image) },
                Quick(Icons.Rounded.ContentCopy, "Copy address") { copy(image, "Address") },
                Quick(Icons.Outlined.Share, "Share") { share(image) },
            )
            video == null -> emptyList()
            else -> listOfNotNull(
                Quick(Icons.Rounded.VideoLibrary, "Download video") { run { app.downloadVideo(tab, video!!) } },
                videoUrl?.let { u -> Quick(Icons.Rounded.ContentCopy, "Copy address") { copy(u, "Address") } },
                videoUrl?.let { u -> Quick(Icons.Outlined.Share, "Share") { share(u) } },
            )
        }
        val rows = buildList {
            if (video != null && (link != null || image != null)) {
                add(Extra(Icons.Rounded.VideoLibrary, "Download video", "Pick a quality") { run { app.downloadVideo(tab, video) } })
            }
            if (link != null) {
                if (MEDIA_FILE.containsMatchIn(link) && image == null) {
                    add(Extra(Icons.Outlined.Image, "Open in viewer", "See it here without a new tab") { run { app.openImageViewer(link, tab, pane) } })
                }
                if (model.canSplit) add(Extra(Icons.Rounded.VerticalSplit, "Open beside this page", "Pick a side for a new pane") { run { app.showSplitPicker(pane, link, tab.secure) } })
                if (image == null && app.canTranslate(tab)) add(Extra(Icons.Rounded.Translate, "Translate link text", "See what it says before you open it") { run { model.native.tab("translateLink", tab.id) } })
                if (image == null) add(Extra(Icons.Rounded.Download, "Download link", "Save what the link points to") { download(link) })
            }
            if (link != null && image != null) {
                add(Extra(Icons.Outlined.Image, "Open picture", "In the viewer") { run { app.openImageViewer(image, tab, pane) } })
                add(Extra(Icons.Rounded.Tab, "Open picture in new tab") { openTab(image) })
                add(Extra(Icons.Rounded.Download, "Download picture") { download(image) })
            }
            // Google Lens looks the picture up by its address, in a new tab.
            if (image != null && (image.startsWith("http://") || image.startsWith("https://"))) {
                add(Extra(Icons.Rounded.ImageSearch, "Search Google for this picture", null) {
                    openTab("https://lens.google.com/uploadbyurl?url=" + java.net.URLEncoder.encode(image, "UTF-8"))
                })
            }
            if (link == null && image != null) {
                add(Extra(Icons.Rounded.Tab, "Open picture in new tab") { openTab(image) })
                if (model.canSplit) add(Extra(Icons.Rounded.VerticalSplit, "Open picture beside this page", "Pick a side for a new pane") { run { app.showSplitPicker(pane, image, tab.secure) } })
            }
            for ((e, line, tap) in app.host.ext.menuFor(tab, link, image, text, editable)) add(Extra(Icons.Rounded.Extension, line, e.name) { run(tap) })
        }
        val plain = target.isEmpty() && video == null
        val native = model.native
        // Text you've picked, or a box you type in.
        val typing = buildList {
            if (editable && text != null) add(Extra(Icons.Rounded.ContentCut, "Cut") { run { app.pressCtrl(tab, KeyEvent.KEYCODE_X) } })
            if (text != null) add(Extra(Icons.Rounded.ContentCopy, "Copy") { copy(text, "Text") })
            if (editable) add(Extra(Icons.Rounded.ContentPaste, "Paste") { run { app.pressCtrl(tab, KeyEvent.KEYCODE_V) } })
            if (!text.isNullOrBlank() && app.canTranslate(tab)) add(Extra(Icons.Rounded.Translate, "Translate") { run { app.showTranslation(tab, com.zr.securify.data.HeldText(text), at) } })
            if (text != null && !editable) add(Extra(Icons.Rounded.Search, "Search for “${text.trim().take(24)}${if (text.trim().length > 24) "…" else ""}”") { openTab(text.trim().take(500)) })
        }
        val pageRows = if (!plain || text != null || editable) emptyList() else buildList {
            if (tab.canBack) add(Extra(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { run { model.handleBack() } })
            if (tab.canForward) add(Extra(Icons.AutoMirrored.Rounded.ArrowForward, "Forward") { run { native.tab("forward", tab.id) } })
            add(Extra(Icons.Rounded.Refresh, "Reload") { run { native.tab("reload", tab.id) } })
            val marked = library.isBookmarked(tab.url)
            add(Extra(if (marked) Icons.Rounded.Star else Icons.Rounded.StarOutline, if (marked) "Remove bookmark" else "Bookmark this page") { run { app.toggleBookmarkFor(tab) } })
            add(Extra(Icons.Outlined.FindInPage, "Find in page") { run { model.openFind(tab) } })
            add(Extra(Icons.Rounded.Download, "Save from page") { run { app.openPageMedia(tab) } })
            add(Extra(Icons.Outlined.Print, "Print or PDF") { run { native.tab("print", tab.id) } })
        }
        val inspect = if (settings.devTools) Extra(Icons.Rounded.Code, "Inspect", "Look at how this part of the page is made") { run { native.tab("inspectHeld", tab.id) } } else null
        // A note can hang on what was pressed, like a box to type in.
        val pin = if (tab.created && tab.url.startsWith("http")) Extra(Icons.Rounded.PushPin, "Pin a note here", "It shows above this each time") { run { app.pins.start(tab, held = true) } } else null
        val host = UrlUtil.host(target)
        val title = host.ifEmpty { if (link != null) "Link" else if (image != null) "Picture" else "Video" }
        val isPicture = image != null && link == null

        if ((settings.floatingHoldMenu || mouse) && at != null) {
            ui.popup<Unit>(at) {
                closer = { close() }
                val clipboard = LocalClipboardManager.current
                clipboardSet = { clipboard.setText(AnnotatedString(it)) }
                FloatingCard(width = 300.dp) {
                    if (!plain) FloatingHeader(title, target.ifEmpty { null }) {
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                video != null && link == null && image == null -> Icon(Icons.Rounded.VideoLibrary, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                isPicture -> Icon(Icons.Rounded.Image, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                else -> SiteIcon(target, 22.dp)
                            }
                        }
                    }
                    if (!plain) FloatingDivider()
                    for (r in typing + pageRows) FloatingRow(r.icon, r.title) { r.onTap() }
                    if (typing.isNotEmpty() && quick.isNotEmpty()) FloatingDivider()
                    for (q in quick) FloatingRow(q.icon, q.label, tint = if (q.secure) App.colors.secondary else null) { q.onTap() }
                    if (rows.isNotEmpty()) FloatingDivider()
                    for (r in rows) FloatingRow(r.icon, r.title) { r.onTap() }
                    val last = listOfNotNull(pin, inspect)
                    if (last.isNotEmpty() && (!plain || typing.isNotEmpty() || pageRows.isNotEmpty())) FloatingDivider()
                    for (r in last) FloatingRow(r.icon, r.title) { r.onTap() }
                }
            }
            return@launch
        }

        ui.sheet<Unit> {
            closer = { close() }
            val cs = MaterialTheme.colorScheme
            val clipboard = LocalClipboardManager.current
            clipboardSet = { clipboard.setText(AnnotatedString(it)) }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainerHigh).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(cs.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            video != null && link == null && image == null -> Icon(Icons.Rounded.VideoLibrary, null, tint = cs.onSecondaryContainer)
                            isPicture -> Icon(Icons.Rounded.Image, null, tint = cs.onSecondaryContainer)
                            else -> SiteIcon(target, 28.dp)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        if (target.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            Text(target, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (q in quick) QuickButton(q, Modifier.weight(1f))
                }
                Spacer(Modifier.height(14.dp))
                val all = rows + listOfNotNull(pin, inspect)
                if (all.isNotEmpty()) {
                    Surface(color = cs.surfaceContainerLow, shape = RoundedCornerShape(24.dp)) {
                        Column { all.forEach { r -> MenuLine(r.icon, r.title, r.subtitle, r.onTap) } }
                    }
                }
            }
        }
    }
}

/** Presses Ctrl and a key in the page, so it cuts or pastes with its own rules. */
private fun AppState.pressCtrl(tab: BrowserTab, key: Int) {
    val wv = host.tabs[tab.id]?.webView ?: return
    wv.requestFocus()
    val now = android.os.SystemClock.uptimeMillis()
    val ctrl = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
    for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) wv.dispatchKeyEvent(KeyEvent(now, now, action, key, 0, ctrl))
}

/** The first web address a video message names, if any. */
private fun videoAddress(video: String?): String? = video?.let {
    runCatching {
        val a = org.json.JSONObject(it).optJSONArray("sources") ?: return@runCatching null
        (0 until a.length()).map { i -> a.optString(i) }.firstOrNull { s -> s.startsWith("http") }
    }.getOrNull()
}

@Composable
private fun QuickButton(q: Quick, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val tint = if (q.secure) App.colors.secondary else null
    Surface(
        onClick = q.onTap,
        modifier = modifier,
        color = tint?.copy(alpha = 0.16f) ?: cs.primaryContainer,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(vertical = 14.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(q.icon, null, tint = tint ?: cs.onPrimaryContainer)
            Spacer(Modifier.height(6.dp))
            Text(q.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
        }
    }
}

@Composable
private fun MenuLine(icon: ImageVector, title: String, subtitle: String?, onTap: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onTap).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
