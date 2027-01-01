package com.zr.securify.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab

/** Looks for the files behind a video on a page and lets you pick a quality to save. */
fun AppState.downloadVideo(tab: BrowserTab, info: String) = ui.launch {
    ui.sheet<Unit> { VideoDownloadSheet(tab, info) }
}

@Composable
private fun OverlayScope.VideoDownloadSheet(tab: BrowserTab, info: String) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var answer by remember { mutableStateOf<Map<*, *>?>(null) }
    var looking by remember { mutableStateOf(0) }
    LaunchedEffect(looking) {
        answer = null
        answer = runCatching { app.model.native.call("videoOptions", mapOf("id" to tab.id, "info" to info)) as? Map<*, *> }.getOrNull()
            ?: mapOf("error" to "Couldn't reach this video's files.")
    }
    val title = (answer?.get("title") as? String)
        ?: runCatching { org.json.JSONObject(info).optString("title") }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Video"
    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp).navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.VideoLibrary, null, tint = cs.onSecondaryContainer)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Download video", style = MaterialTheme.typography.titleMedium)
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        val a = answer
        when {
            a == null -> Row(Modifier.fillMaxWidth().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                Spacer(Modifier.width(16.dp))
                Text("Looking for the video's files", style = MaterialTheme.typography.bodyMedium)
            }
            a["error"] != null -> {
                val protectedVideo = a["protected"] == true
                Surface(color = cs.surfaceContainerHigh, shape = RoundedCornerShape(20.dp)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Top) {
                        Icon(if (protectedVideo) Icons.Outlined.GppBad else Icons.Outlined.SearchOff, null, tint = cs.onSurfaceVariant)
                        Spacer(Modifier.width(14.dp))
                        Text(a["error"] as String, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (!protectedVideo) {
                    TextButton({ looking++ }, Modifier.align(Alignment.End)) { Text("Look again") }
                }
            }
            else -> {
                val choices = (a["choices"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }
                Text(
                    if (choices.size == 1) "One version found" else "${choices.size} versions found. Bigger is sharper",
                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant,
                )
                Surface(color = cs.surfaceContainerLow, shape = RoundedCornerShape(24.dp)) {
                    Column {
                        choices.forEachIndexed { i, c ->
                            QualityRow(c, best = i == 0) {
                                close()
                                app.model.native.send("videoDownload", mapOf("id" to tab.id, "choice" to c, "title" to title))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QualityRow(c: Map<*, *>, best: Boolean, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onTap).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val h = (c["height"] as? Number)?.toInt() ?: 0
        Box(
            Modifier.size(width = 64.dp, height = 36.dp).clip(RoundedCornerShape(10.dp))
                .background(if (best) cs.primaryContainer else cs.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (h >= 720) Icon(Icons.Rounded.HighQuality, null, tint = if (best) cs.onPrimaryContainer else cs.onSurfaceVariant)
            else Text(c["label"] as? String ?: "", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(c["label"] as? String ?: "Video", style = MaterialTheme.typography.bodyLarge, fontWeight = if (best) FontWeight.SemiBold else null)
            Text(c["detail"] as? String ?: "", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.Download, "Download", tint = cs.primary)
    }
}

/** Opens a picture from a page in the viewer, fetched over the tab's own network. */
fun AppState.openImageViewer(url: String, tab: BrowserTab, pane: String) = ui.launch {
    val name = url.substringBefore('?').substringAfterLast('/').take(80).ifBlank { "Picture" }
    showViewer(
        listOf(ViewerItem(url, name, load = { model.native.call("fetchMedia", mapOf("id" to tab.id, "url" to url)) as? ByteArray })),
        0,
        onShare = { model.native.send("share", mapOf("text" to url)) },
        actions = listOf(
            ViewerAction(Icons.Rounded.Download, "Download") { model.native.tab("download", tab.id, mapOf("url" to url)) },
            ViewerAction(Icons.Rounded.Tab, "Open in new tab") {
                model.newTab(url = url, secure = tab.secure, pane = pane, show = !settings.newTabsInBackground, opener = tab.id)
            },
            ViewerAction(Icons.Rounded.Wallpaper, "Set as home background") { item -> setHomeBack(BackSource(name, false, null, null, 0, item.load)) },
            ViewerAction(Icons.Rounded.ContentCopy, "Copy address") {
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Address", url))
                ui.toast("Address copied")
            },
            ViewerAction(Icons.Outlined.Info, "Properties") { item -> showPageProperties(name, url, item.load) },
        ),
        onEdit = { item ->
            val bytes = item.load?.invoke()
            if (bytes == null) ui.notify("Couldn't open this picture", tone = NoticeTone.BAD)
            // The copy is in Downloads. Here only what's on the page is shown.
            else editPhoto(com.zr.securify.core.PhotoSource(name, bytes = bytes), null)
            null
        },
    )
}
