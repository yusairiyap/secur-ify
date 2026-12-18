package com.zr.securify.ui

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
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil

private class Quick(val icon: ImageVector, val label: String, val tint: Color? = null, val onTap: () -> Unit)

/**
 * The hold menu for a link or picture on a page: what was pressed at the
 * top, the four most used actions as big buttons, the rest in a group.
 * Nothing here loads the picture again, so a press never leaks past Tor.
 */
fun AppState.showPageMenu(link: String?, image: String?, tab: BrowserTab, pane: String) {
    val target = link ?: image ?: ""
    if (target.isEmpty()) return
    val app = this
    ui.launch {
        ui.sheet<Unit> {
            val cs = MaterialTheme.colorScheme
            val clipboard = LocalClipboardManager.current
            val host = UrlUtil.host(target)
            fun run(f: () -> Unit) { close(); f() }
            fun copy(text: String, what: String) = run {
                clipboard.setText(AnnotatedString(text))
                app.ui.toast("$what copied")
            }
            fun share(text: String) = run { model.native.send("share", mapOf("text" to text)) }
            fun download(url: String) = run { model.native.tab("download", tab.id, mapOf("url" to url)) }

            val quick = if (link != null) listOf(
                Quick(Icons.Rounded.Tab, "New tab") { run { model.newTab(url = link, secure = tab.secure, pane = pane) } },
                Quick(Icons.Rounded.Shield, "Secure tab", App.colors.secondary) { run { model.newTab(url = link, secure = true, pane = pane) } },
                Quick(Icons.Rounded.ContentCopy, "Copy") { copy(link, "Link") },
                Quick(Icons.Outlined.Share, "Share") { share(link) },
            ) else listOf(
                Quick(Icons.Outlined.Image, "Open") { run { model.newTab(url = image, secure = tab.secure, pane = pane) } },
                Quick(Icons.Rounded.Download, "Download") { download(image!!) },
                Quick(Icons.Rounded.ContentCopy, "Copy address") { copy(image!!, "Address") },
                Quick(Icons.Outlined.Share, "Share") { share(image!!) },
            )

            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainerHigh).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(cs.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (image != null && link == null) Icon(Icons.Rounded.Image, null, tint = cs.onSecondaryContainer)
                        else SiteIcon(target, 28.dp)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            host.ifEmpty { if (link != null) "Link" else "Picture" },
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(target, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (q in quick) QuickButton(q, Modifier.weight(1f))
                }
                Spacer(Modifier.height(14.dp))
                val rows = buildList<@Composable () -> Unit> {
                    if (link != null) {
                        if (model.canSplit) add { MenuLine(Icons.Rounded.VerticalSplit, "Open beside this page", "Pick a side for a new pane") { run { app.showSplitPicker(pane, link, tab.secure) } } }
                        add { MenuLine(Icons.Rounded.OpenInNew, "Open in new window", null) { run { model.native.send("newWindow", mapOf("url" to link)) } } }
                        if (image == null) add { MenuLine(Icons.Rounded.Download, "Download link", "Save what the link points to") { download(link) } }
                    }
                    if (link != null && image != null) {
                        add { MenuLine(Icons.Outlined.Image, "Open picture in new tab", null) { run { model.newTab(url = image, secure = tab.secure, pane = pane) } } }
                        add { MenuLine(Icons.Rounded.Download, "Download picture", null) { download(image) } }
                    }
                    if (link == null && model.canSplit) {
                        add { MenuLine(Icons.Rounded.VerticalSplit, "Open picture beside this page", "Pick a side for a new pane") { run { app.showSplitPicker(pane, image, tab.secure) } } }
                    }
                }
                if (rows.isNotEmpty()) {
                    Surface(color = cs.surfaceContainerLow, shape = RoundedCornerShape(24.dp)) {
                        Column { rows.forEach { it() } }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickButton(q: Quick, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = q.onTap,
        modifier = modifier,
        color = q.tint?.copy(alpha = 0.16f) ?: cs.primaryContainer,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(vertical = 14.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(q.icon, null, tint = q.tint ?: cs.onPrimaryContainer)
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
