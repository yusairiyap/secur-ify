package com.zr.securify.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ImageNotSupported
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.UrlUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** One picture or video found on the page. */
private class Found(val kind: String, val url: String, val w: Int, val h: Int, val alt: String, val poster: String, val dur: Double, val info: String?) {
    val video get() = kind == "video"
    val name: String
        get() = if (url.startsWith("data:")) (alt.ifBlank { "Picture" })
        else url.substringBefore('?').substringBefore('#').substringAfterLast('/').take(60).ifBlank { alt.ifBlank { if (video) "Video" else "Picture" } }
}

/** Lists the pictures and videos on the page so you can save them. */
fun AppState.openPageMedia(tab: BrowserTab) = ui.launch {
    while (true) {
        // A preview opened from here comes back to the list when it closes.
        val next = ui.sheet<suspend () -> Unit> { PageMediaSheet(tab) } ?: return@launch
        next()
        if (model.tabById(tab.id) == null) return@launch
    }
}

@Composable
private fun OverlayScope.PageMediaSheet(tab: BrowserTab) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val found = remember { mutableStateListOf<Found>() }
    var loaded by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf("all") }
    val picked = remember { mutableStateListOf<String>() }
    val thumbs = remember { mutableStateMapOf<String, ImageBitmap?>() }
    val gate = remember { Semaphore(4) }

    LaunchedEffect(Unit) {
        val text = runCatching { app.model.native.call("pageMedia", mapOf("id" to tab.id)) as? String }.getOrNull() ?: "[]"
        val list = runCatching {
            val a = org.json.JSONArray(text)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Found(
                    o.optString("kind"), o.optString("url"), o.optInt("w"), o.optInt("h"), o.optString("alt"),
                    o.optString("poster"), o.optDouble("dur", 0.0), o.optString("info").takeIf { it.isNotBlank() },
                )
            }
        }.getOrDefault(emptyList())
        found.clear()
        // Videos first, then the biggest pictures.
        found.addAll(list.sortedWith(compareByDescending<Found> { it.video }.thenByDescending { it.w * it.h }))
        loaded = true
    }

    val shown = found.filter { kind == "all" || (kind == "video") == it.video }
    val pictures = shown.filter { !it.video }

    fun download(urls: List<String>) {
        urls.forEach { u -> app.model.native.tab("download", tab.id, mapOf("url" to u)) }
        app.ui.toast(if (urls.size == 1) "Downloading 1 picture" else "Downloading ${urls.size} pictures")
        close()
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Save from page", style = MaterialTheme.typography.titleLarge)
                Text(
                    UrlUtil.host(tab.url).ifEmpty { tab.title },
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
            }
            if (pictures.isNotEmpty()) {
                IconButton({
                    if (picked.size == pictures.size) picked.clear() else { picked.clear(); picked.addAll(pictures.map { it.url }) }
                }) { Icon(Icons.Rounded.SelectAll, "Pick all pictures") }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val nPics = found.count { !it.video }
            val nVids = found.count { it.video }
            FilterChip(kind == "all", { kind = "all" }, { Text("All ${found.size}") })
            FilterChip(kind == "image", { kind = "image" }, { Text("Pictures $nPics") }, leadingIcon = { Icon(Icons.Rounded.Image, null, Modifier.size(18.dp)) })
            FilterChip(kind == "video", { kind = "video" }, { Text("Videos $nVids") }, leadingIcon = { Icon(Icons.Rounded.Movie, null, Modifier.size(18.dp)) })
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                !loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                shown.isEmpty() -> Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.ImageNotSupported, null, Modifier.size(40.dp), tint = cs.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text("No pictures or videos of a useful size on this page", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
                else -> LazyVerticalGrid(
                    GridCells.Adaptive(150.dp),
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (shown.any { it.video } && !app.settings.videoDownload) item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "Turn on Video downloads in Settings, Downloads to save videos.",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                        )
                    }
                    items(shown, key = { it.url }) { f ->
                        val key = if (f.video) f.poster else f.url
                        if (key.isNotEmpty() && !thumbs.containsKey(key)) LaunchedEffect(key) {
                            thumbs[key] = null
                            val bytes = gate.withPermit {
                                runCatching { app.model.native.call("fetchMedia", mapOf("id" to tab.id, "url" to key)) as? ByteArray }.getOrNull()
                            }
                            thumbs[key] = bytes?.let { b ->
                                withContext(Dispatchers.Default) {
                                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                    BitmapFactory.decodeByteArray(b, 0, b.size, o)
                                    var sample = 1
                                    while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= 360) sample *= 2
                                    BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
                                }
                            }
                        }
                        MediaCard(
                            f, thumbs[key], picked = f.url in picked,
                            onTap = {
                                when {
                                    picked.isNotEmpty() && !f.video -> if (f.url in picked) picked.remove(f.url) else picked.add(f.url)
                                    f.video -> {
                                        val info = f.info
                                        if (info != null && app.settings.videoDownload) close(suspend { app.downloadVideo(tab, info).join() })
                                        else app.ui.toast("Turn on Video downloads in Settings, Downloads first")
                                    }
                                    else -> close(suspend { app.openImageViewer(f.url, tab, app.model.paneOfTab(tab.id) ?: app.model.focusedPane).join() })
                                }
                            },
                            onHold = { if (!f.video) { if (f.url in picked) picked.remove(f.url) else picked.add(f.url) } },
                        )
                    }
                }
            }
            if (picked.isNotEmpty()) {
                Button(
                    { download(picked.toList()) },
                    Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Rounded.Download, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (picked.size == 1) "Download 1 picture" else "Download ${picked.size} pictures")
                }
            }
        }
    }
}

@Composable
private fun MediaCard(f: Found, thumb: ImageBitmap?, picked: Boolean, onTap: () -> Unit, onHold: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val (icon, color) = look(if (f.video) "video/mp4" else "image/jpeg")
    Surface(
        color = if (picked) cs.primaryContainer else cs.surfaceContainerHigh, shape = RoundedCornerShape(18.dp),
        border = if (picked) BorderStroke(2.dp, cs.primary) else null,
    ) {
        Column(Modifier.combinedClickable(onClick = onTap, onLongClick = onHold)) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.05f)
                    .background(Brush.linearGradient(listOf(color.copy(alpha = 0.85f), color.copy(alpha = 0.55f)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(44.dp), tint = Color.White)
                if (thumb != null) Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (f.video) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                    }
                }
                val tag = if (f.video) "VIDEO" else f.name.substringAfterLast('.', "").uppercase().take(4).ifBlank { "IMG" }
                Text(
                    tag,
                    Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color(0xB3000000)).padding(horizontal = 7.dp, vertical = 3.dp),
                    color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp,
                )
                if (picked) Box(Modifier.align(Alignment.TopStart).padding(8.dp).size(26.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = cs.onPrimary)
                }
            }
            Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp)) {
                Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(2.dp))
                val info = when {
                    f.video && f.dur > 0 -> formatTime((f.dur * 1000).toLong()) + if (f.h > 0) " · ${f.h}p" else ""
                    f.w > 0 && f.h > 0 -> "${f.w} × ${f.h}"
                    else -> if (f.video) "Video" else "Picture"
                }
                Text(info, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
    }
}
