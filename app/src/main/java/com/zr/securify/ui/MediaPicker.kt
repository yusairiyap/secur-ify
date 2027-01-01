package com.zr.securify.ui

import androidx.compose.material.icons.rounded.Compress
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.foundation.gestures.draggable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.NativeBrowser
import com.zr.securify.core.App
import kotlinx.coroutines.launch

/** What the page's file box will take. */
private class PickRequest(val images: Boolean, val videos: Boolean, val multiple: Boolean)

private class Picked(val uris: List<String> = emptyList(), val downloads: List<String> = emptyList(), val system: Boolean = false, val shrink: Boolean = false)

private const val ALL = ""
private const val DOWNLOADS = "__downloads__"

private fun Map<*, *>.str(): Map<String, Any?> = entries.associate { it.key.toString() to it.value }

/**
 * A page asked for a photo or video: show secur-ify's picker, then tell
 * Android what was chosen (or hand over to Android's own picker).
 */
fun AppState.runFilePicker(e: Map<String, Any?>) {
    val request = PickRequest(
        images = e["images"] as? Boolean ?: true,
        videos = e["videos"] as? Boolean ?: false,
        multiple = e["multiple"] as? Boolean ?: false,
    )
    ui.launch {
        // Beside the page like the other panels on a tablet; elsewhere a sheet you can pull up to the full screen.
        val c = activity.resources.configuration
        val pane = settings.sidePanels && minOf(c.screenWidthDp, c.screenHeightDp) >= 600
        val picked = if (pane) ui.sheet<Picked> { MediaPicker(request, pane = true) }
        else ui.screen<Picked>(Enter.BOTTOM) { MediaPicker(request, pane = false) }
        when {
            picked == null -> model.native.call("filePick", mapOf("uris" to emptyList<String>()))
            picked.system -> model.native.call("filePick", mapOf("system" to true))
            else -> model.native.call("filePick", mapOf("uris" to picked.uris, "downloads" to picked.downloads, "shrink" to picked.shrink))
        }
    }
}

/** Phone picture thumbnails, kept while the app runs. */
private val mediaThumbs = ThumbStore { native, uri, size ->
    val bytes = native.call("mediaThumb", mapOf("uri" to uri, "size" to size)) as? ByteArray ?: error("no picture")
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
}

/**
 * Albums across the top, the album's pictures in a grid below. Tap to pick
 * (or to select, when the page takes several); the corner button opens a
 * preview you can zoom and pan.
 */
@Composable
private fun OverlayScope.MediaPicker(req: PickRequest, pane: Boolean) {
    val app = LocalApp.current
    val native = app.model.native
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var access by remember { mutableStateOf<String?>(null) }
    val albums = remember { mutableStateListOf<Map<String, Any?>>() }
    val downloadItems = remember { mutableStateListOf<Map<String, Any?>>() }
    var album by remember { mutableStateOf(ALL) }
    val items = remember { mutableStateListOf<Map<String, Any?>>() }
    var loading by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<Pair<String, Map<String, Any?>>>() }
    val grid = rememberLazyGridState()

    fun fits(d: Map<String, Any?>): Boolean {
        if (d["status"] != "done" || d["path"] == null) return false
        val mime = d["mime"] as? String ?: ""
        return (req.images && mime.startsWith("image/")) || (req.videos && mime.startsWith("video/"))
    }
    suspend fun more() {
        if (loading || end || album == DOWNLOADS || access == null || access == "none") return
        loading = true
        val wanted = album
        val page = runCatching {
            native.call("mediaItems", mapOf(
                "images" to req.images, "videos" to req.videos,
                "album" to wanted.ifEmpty { null }, "offset" to items.size, "limit" to 120,
            )) as? List<*>
        }.getOrNull()
        loading = false
        if (wanted != album) return
        val list = page.orEmpty().mapNotNull { (it as? Map<*, *>)?.str() }
        items.addAll(list)
        if (list.size < 120) end = true
    }
    suspend fun reload() {
        val list = runCatching { native.call("mediaAlbums", mapOf("images" to req.images, "videos" to req.videos)) as? List<*> }.getOrNull()
        albums.clear()
        list.orEmpty().forEach { a -> (a as? Map<*, *>)?.let { albums.add(it.str()) } }
        items.clear()
        end = false
        more()
    }
    fun allow() = scope.launch {
        access = runCatching { native.call("mediaRequest") as? String }.getOrNull() ?: "none"
        if (access != "none") reload()
    }
    fun openAlbum(id: String) {
        if (id == album) return
        album = id
        items.clear()
        end = false
        scope.launch { grid.scrollToItem(0); more() }
    }
    fun keyOf(d: Map<String, Any?>) = d["uri"] as? String ?: "dl:${d["id"]}"
    // With smaller uploads on, picks wait for a choice of Add or Add smaller, even when the page takes one.
    val twoWays = app.settings.shrinkUploads && !app.settings.shrinkAlways && req.images
    val always = app.settings.shrinkUploads && app.settings.shrinkAlways && req.images
    val quality = app.settings.uploadQuality
    fun finish(chosen: List<Map<String, Any?>>, shrink: Boolean) = close(
        Picked(
            uris = chosen.mapNotNull { it["uri"] as? String },
            downloads = chosen.filter { it["uri"] == null }.mapNotNull { it["id"] as? String },
            shrink = shrink,
        ),
    )
    fun tap(d: Map<String, Any?>) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (!req.multiple && !twoWays) return finish(listOf(d), always)
        val key = keyOf(d)
        val i = selected.indexOfFirst { it.first == key }
        if (i >= 0) selected.removeAt(i)
        else {
            if (!req.multiple) selected.clear()
            selected.add(key to d)
        }
    }

    LaunchedEffect(Unit) {
        val a = runCatching { native.call("mediaAccess") as? String }.getOrNull() ?: "none"
        val list = runCatching { native.call("downloads") as? List<*> }.getOrNull()
        list.orEmpty().forEach { m -> (m as? Map<*, *>)?.str()?.takeIf { fits(it) }?.let { downloadItems.add(it) } }
        access = a
        if (a != "none") reload()
    }
    // Load the next page when the grid nears its end.
    LaunchedEffect(grid) {
        snapshotFlow { grid.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) > it.totalItemsCount - 30 } }
            .collect { if (it) more() }
    }

    val shown = if (album == DOWNLOADS) downloadItems else items
    fun preview(index: Int) = app.ui.launch {
        val list = shown.toList()
        val shrink = twoWays || always
        val picked = app.showViewer(
            list.map { d ->
                val uri = d["uri"] as? String
                val chips = pickerChips(d, if (uri != null && shrink) quality else null)
                if (uri != null) ViewerItem(keyOf(d), d["name"] as? String ?: "", load = {
                    native.call("mediaThumb", mapOf("uri" to uri, "size" to 2048)) as? ByteArray
                }, video = d["video"] == true, chips = chips)
                else ViewerItem(
                    keyOf(d), d["name"] as? String ?: "", path = d["path"] as? String,
                    video = (d["mime"] as? String ?: "").startsWith("video/"), chips = chips,
                )
            },
            index,
            pickLabel = if (req.multiple) "Select or unselect" else "Use this one",
        )
        if (picked != null && picked in list.indices) tap(list[picked])
    }
    val title = when {
        req.images && req.videos -> if (req.multiple) "Choose photos or videos" else "Choose a photo or video"
        req.videos -> if (req.multiple) "Choose videos" else "Choose a video"
        else -> if (req.multiple) "Choose photos" else "Choose a photo"
    }

    // Opens at the height of the downloads panel. Drag it up for the full screen, or down to close.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenH = with(density) { androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val restTop = screenH * 0.1f
    var expanded by remember { mutableStateOf(false) }
    var pull by androidx.compose.runtime.mutableFloatStateOf(0f)
    val closeAt = with(density) { 140.dp.toPx() }
    fun release(velocity: Float) {
        when {
            !expanded && (pull < -restTop / 3f || (pull < 0f && velocity < -2000f)) -> {
                val from = pull
                expanded = true
                // The panel's resting place moved up, so the same spot on screen is now a smaller pull.
                pull = from + restTop
                scope.launch { androidx.compose.animation.core.animate(pull, 0f) { v, _ -> pull = v } }
            }
            expanded && (pull > closeAt / 2f || (pull > 0f && velocity > 2000f)) -> {
                val from = pull
                expanded = false
                pull = from - restTop
                scope.launch { androidx.compose.animation.core.animate(pull, 0f) { v, _ -> pull = v } }
            }
            !expanded && (pull > closeAt || (pull > 0f && velocity > 2500f)) -> close()
            else -> scope.launch { androidx.compose.animation.core.animate(pull, 0f) { v, _ -> pull = v } }
        }
    }
    val pullDown = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (available.y < 0f && pull > 0f) {
                    val used = maxOf(available.y, -pull)
                    pull += used
                    return Offset(0f, used)
                }
                // Scrolling the pictures up first lifts the panel to the full screen.
                if (available.y < 0f && !expanded && source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                    val used = maxOf(available.y, -restTop - pull)
                    if (used < 0f) {
                        pull += used
                        return Offset(0f, used)
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (available.y > 0f && source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                    pull += available.y
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (pull != 0f) {
                    release(available.y)
                    return available
                }
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }

    val top = (if (expanded) 0f else restTop) + pull
    val statusPx = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(density).toFloat()
    val pinch = rememberPinchGrid("picker", false, 110.dp, min = 2, max = 8)
    val albumName = when (album) {
        ALL -> "All"
        DOWNLOADS -> "Downloads"
        else -> albums.firstOrNull { it["id"] == album }?.get("name") as? String
    }

    @Composable
    fun Header(modifier: Modifier) = PanelHeader(
        if (req.images) Icons.Rounded.PhotoLibrary else Icons.Rounded.VideoLibrary, title,
        if (req.multiple && selected.isNotEmpty()) "${selected.size} selected" else albumName,
        modifier.padding(horizontal = 20.dp),
    ) {
        FilledTonalIconButton({ close(Picked(system = true)) }) { Icon(Icons.Rounded.FolderOpen, "Other files") }
    }

    /** The albums and the pictures in the one that's open. */
    @Composable
    fun androidx.compose.foundation.layout.ColumnScope.Albums() {
        LazyRow(
            Modifier.height(132.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (access != null && access != "none") item {
                AlbumCard("All", albums.sumOf { (it["count"] as? Number)?.toInt() ?: 0 }, album == ALL, albums.firstOrNull()?.get("cover") as? String, Icons.Rounded.PhotoLibrary, native) { openAlbum(ALL) }
            }
            if (downloadItems.isNotEmpty()) item {
                AlbumCard("Downloads", downloadItems.size, album == DOWNLOADS, null, Icons.Rounded.Download, native) { openAlbum(DOWNLOADS) }
            }
            items(albums, key = { it["id"].toString() }) { a ->
                AlbumCard(a["name"] as? String ?: "", (a["count"] as? Number)?.toInt() ?: 0, album == a["id"], a["cover"] as? String, null, native) {
                    openAlbum(a["id"] as? String ?: ALL)
                }
            }
        }
        if (access == "partial" && album != DOWNLOADS) {
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(cs.secondaryContainer).padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("secur-ify only sees the photos you chose", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = cs.onSecondaryContainer)
                TextButton({ allow() }) { Text("Change") }
            }
        }
        Box(Modifier.weight(1f)) {
            when {
                access == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                access == "none" && album != DOWNLOADS -> NoAccess(
                    onAllow = { allow() },
                    onSystem = { close(Picked(system = true)) },
                    onDownloads = if (downloadItems.isEmpty()) null else ({ openAlbum(DOWNLOADS) }),
                )
                shown.isEmpty() && (end || album == DOWNLOADS) ->
                    Text("Nothing here yet", Modifier.align(Alignment.Center), style = MaterialTheme.typography.bodyLarge)
                else -> LazyVerticalGrid(
                    pinch.cells(110.dp),
                    Modifier.fillMaxSize().pinchGrid(pinch),
                    state = grid,
                    userScrollEnabled = !pinch.pinching,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 4.dp, end = 4.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(shown, key = { _, d -> keyOf(d) }) { i, d ->
                        val order = selected.indexOfFirst { it.first == keyOf(d) }
                        Box(Modifier.animateItem()) {
                            Tile(d, native, if (order < 0) null else order + 1, req.multiple || twoWays, app.settings.pickerSizes, if (twoWays || always) quality else null, { tap(d) }, { preview(i) })
                        }
                    }
                }
            }
        }
    }

    /** What to do with the ones picked. */
    @Composable
    fun Buttons(modifier: Modifier) {
        if ((req.multiple || twoWays) && selected.isNotEmpty()) {
            val n = selected.size
            val chosen = selected.map { it.second }
            Row(
                modifier.navigationBarsPadding().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val saved = if (!twoWays && !always) 0L else chosen.sumOf { (it["size"] as? Number)?.toLong() ?: 0L } - chosen.sumOf { smallerSize(it, quality) ?: ((it["size"] as? Number)?.toLong() ?: 0L) }
                if (twoWays) {
                    ExtendedFloatingActionButton(
                        onClick = { finish(chosen, false) },
                        containerColor = cs.surfaceContainerHighest,
                        icon = { Icon(Icons.Rounded.Check, null) },
                        text = { Text(if (req.multiple) "Add $n" else "Add") },
                    )
                    ExtendedFloatingActionButton(
                        onClick = { finish(chosen, true) },
                        icon = { Icon(Icons.Rounded.Compress, null) },
                        text = {
                            Column {
                                Text(if (req.multiple) "Add $n smaller" else "Add smaller")
                                if (saved > 0) Text("about ${fileSize(saved)} less", style = MaterialTheme.typography.labelSmall)
                            }
                        },
                    )
                } else {
                    ExtendedFloatingActionButton(
                        onClick = { finish(chosen, always) },
                        icon = { Icon(if (always) Icons.Rounded.Compress else Icons.Rounded.Check, null) },
                        text = {
                            Column {
                                Text("Add $n")
                                if (saved > 0) Text("about ${fileSize(saved)} less", style = MaterialTheme.typography.labelSmall)
                            }
                        },
                    )
                }
            }
        }
    }

    if (pane) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Header(Modifier)
                Spacer(Modifier.height(10.dp))
                Albums()
            }
            Buttons(Modifier.align(Alignment.BottomCenter))
        }
        return
    }

    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = (0.45f * (1f - (top / screenH))).coerceIn(0f, 0.45f)))
            .pointerInput(Unit) { detectTapGestures { close() } },
    ) {
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { translationY = top.coerceAtLeast(0f) }
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .pointerInput(Unit) { detectTapGestures { } }
            .nestedScroll(pullDown)
            .background(cs.surface),
    ) {
        Column(Modifier.fillMaxSize().padding(bottom = with(density) { top.coerceAtLeast(0f).toDp() })) {
            Box(Modifier.fillMaxWidth().height(with(density) { (statusPx - top).coerceAtLeast(0f).toDp() }))
            Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(cs.onSurfaceVariant.copy(alpha = 0.4f)))
            }
            Header(
                Modifier.padding(top = 4.dp, bottom = 6.dp).draggable(
                    androidx.compose.foundation.gestures.rememberDraggableState { d ->
                        pull = (pull + d).coerceAtLeast(if (expanded) 0f else -restTop)
                    },
                    androidx.compose.foundation.gestures.Orientation.Vertical,
                    onDragStopped = { v -> release(v) },
                ),
            )
            Albums()
        }
        Buttons(Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { top.coerceAtLeast(0f).toDp() }))
    }
    }
}

/**
 * About how big a picture gets when it's saved again at [quality] for upload.
 * A quick guess from its pixel count, never more than the file is now. Null
 * for anything that isn't made smaller (videos, GIFs).
 */
private fun smallerSize(d: Map<String, Any?>, quality: Int): Long? {
    val mime = d["mime"] as? String ?: ""
    if (d["video"] == true || !mime.startsWith("image/") || mime == "image/gif" || mime == "image/svg+xml") return null
    val w = (d["w"] as? Number)?.toInt() ?: 0
    val h = (d["h"] as? Number)?.toInt() ?: 0
    val now = (d["size"] as? Number)?.toLong() ?: (d["total"] as? Number)?.toLong() ?: return null
    if (w <= 0 || h <= 0) return null
    val long = maxOf(w, h)
    val k = if (long > 4096) 4096.0 / long else 1.0
    val px = w * k * h * k
    val q = quality.coerceIn(10, 100) / 100.0
    val perPixel = 0.04 + 0.3 * q * q
    return minOf(now, (px * perPixel).toLong())
}

/** Size, resolution and length for the preview, plus what a picture uploads as when shrinking is on. */
private fun pickerChips(d: Map<String, Any?>, quality: Int?): List<ViewerChip> {
    val mime = d["mime"] as? String ?: ""
    val video = d["video"] == true || mime.startsWith("video/")
    val bytes = (d["size"] as? Number)?.toLong()?.takeIf { it > 0 } ?: (d["total"] as? Number)?.toLong()?.takeIf { it > 0 }
    var w = (d["w"] as? Number)?.toInt() ?: 0
    var h = (d["h"] as? Number)?.toInt() ?: 0
    val path = d["path"] as? String
    if ((w <= 0 || h <= 0) && path != null && !video) {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { android.graphics.BitmapFactory.decodeFile(path, o) }
        w = o.outWidth; h = o.outHeight
    }
    val out = ArrayList<ViewerChip>()
    if (bytes != null) out += ViewerChip(fileSize(bytes), Icons.Rounded.Storage)
    if (w > 0 && h > 0) out += ViewerChip("$w × $h", Icons.Rounded.AspectRatio)
    val ms = (d["duration"] as? Number)?.toLong() ?: 0L
    if (video && ms > 0) out += ViewerChip(formatTime(ms), Icons.Rounded.PlayArrow)
    val shrinks = quality != null && mime.startsWith("image/") && mime != "image/gif" && mime != "image/svg+xml"
    if (shrinks && w > 0 && h > 0) {
        val long = maxOf(w, h)
        val k = if (long > 4096) 4096f / long else 1f
        val est = smallerSize(d, quality!!)
        out += ViewerChip(
            "Smaller: ${(w * k).toInt()} × ${(h * k).toInt()}" + (est?.let { " · about ${fileSize(it)}" } ?: ""),
            Icons.Rounded.Upload, accent = true,
        )
    }
    return out
}

@Composable
private fun NoAccess(onAllow: () -> Unit, onSystem: () -> Unit, onDownloads: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(App.colors.brandGradient), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(40.dp), tint = Color.White)
        }
        Spacer(Modifier.height(20.dp))
        Text("Show your albums here?", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "secur-ify needs to see your photos to list them. The page only gets what you pick.",
            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onAllow, Modifier.widthIn(min = 220.dp).height(48.dp)) {
            Icon(Icons.Rounded.LockOpen, null)
            Spacer(Modifier.width(8.dp))
            Text("Allow access")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onSystem, Modifier.widthIn(min = 220.dp).height(48.dp)) { Text("Use Android's picker") }
        if (onDownloads != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(onDownloads) { Text("Pick from Downloads") }
        }
    }
}

@Composable
private fun AlbumCard(name: String, count: Int, selected: Boolean, cover: String?, icon: androidx.compose.ui.graphics.vector.ImageVector?, native: NativeBrowser, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val pad by animateDpAsState(if (selected) 3.dp else 0.dp, tween(200), label = "albumPad")
    Column(
        Modifier.width(84.dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = onTap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(76.dp)
                .border(2.5.dp, if (selected) cs.primary else Color.Transparent, RoundedCornerShape(if (selected) 26.dp else 22.dp))
                .padding(pad)
                .clip(RoundedCornerShape(if (selected) 20.dp else 22.dp)),
        ) {
            if (cover != null) MediaThumb(native, cover)
            else Box(Modifier.fillMaxSize().background(App.colors.brandGradient), contentAlignment = Alignment.Center) {
                Icon(icon ?: Icons.Rounded.PhotoAlbum, null, tint = Color.White)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium,
            color = if (selected) cs.primary else cs.onSurface, fontWeight = if (selected) FontWeight.Bold else null,
        )
        Text("$count", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun Tile(d: Map<String, Any?>, native: NativeBrowser, number: Int?, multiple: Boolean, sizes: Boolean, quality: Int?, onTap: () -> Unit, onPreview: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val isSelected = number != null
    val uri = d["uri"] as? String
    val mime = d["mime"] as? String ?: ""
    val video = d["video"] == true || mime.startsWith("video/")
    val ms = (d["duration"] as? Number)?.toLong() ?: 0L
    val pad by animateDpAsState(if (isSelected) 10.dp else 0.dp, Motion.lively(), label = "tilePad")
    val corner by animateDpAsState(if (isSelected) 24.dp else 8.dp, Motion.lively(), label = "tileCorner")
    Box(Modifier.aspectRatio(1f).rightHold(onPreview).combinedClickable(onClick = onTap, onLongClick = onPreview)) {
        Box(Modifier.fillMaxSize().padding(pad.coerceAtLeast(0.dp)).clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))) {
            if (uri != null) MediaThumb(native, uri) else FileThumb(native, d)
        }
        if (video) {
            Row(
                Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(14.dp), tint = Color.White)
                if (ms > 0) Text("${ms / 60000}:${((ms / 1000) % 60).toString().padStart(2, '0')}", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
        }
        val bytes = (d["size"] as? Number)?.toLong()?.takeIf { it > 0 } ?: (d["total"] as? Number)?.toLong()?.takeIf { it > 0 }
        if (sizes && bytes != null) {
            // With smaller uploads on, the size it would upload at, as a quick guess.
            val small = quality?.let { smallerSize(d, it) }
            Text(
                if (small != null) "≈" + fileSize(small) else fileSize(bytes),
                Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1,
            )
        }
        if (multiple) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape)
                    .background(if (isSelected) cs.primary else Color(0x55000000)).border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (number != null) Text("$number", color = cs.onPrimary, style = MaterialTheme.typography.labelMedium)
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(4.dp).size(30.dp).clip(CircleShape).clickable(onClick = onPreview),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0x80000000)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.ZoomOutMap, "Preview", Modifier.size(15.dp), tint = Color.White)
            }
        }
    }
}

/** A phone picture's thumbnail, sharp enough for the tile it fills. */
@Composable
private fun MediaThumb(native: NativeBrowser, uri: String) {
    val quality = LocalApp.current.settings.thumbQuality
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val img = rememberThumb(mediaThumbs, native, uri, thumbPixels(constraints.maxWidth, quality))
        val shown by androidx.compose.animation.core.animateFloatAsState(if (img != null) 1f else 0f, tween(180), label = "thumb")
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest))
        if (img != null) Image(
            img, null, Modifier.fillMaxSize().graphicsLayer { alpha = shown }, contentScale = ContentScale.Crop,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
        )
    }
}
