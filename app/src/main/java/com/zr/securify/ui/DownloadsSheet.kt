package com.zr.securify.ui

import androidx.compose.animation.AnimatedContent
import com.zr.securify.data.ThemeArea
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.NativeBrowser
import java.util.Calendar

private enum class Kind(val label: String, val icon: ImageVector) {
    ALL("All", Icons.Rounded.GridView), IMAGES("Pictures", Icons.Rounded.Image), VIDEOS("Videos", Icons.Rounded.Movie),
    DOCS("Documents", Icons.Rounded.Description), OTHER("Other", Icons.Rounded.InsertDriveFile),
}

private typealias Dl = Map<String, Any?>

private val Dl.id get() = this["id"] as? String ?: ""
private val Dl.name get() = this["name"] as? String ?: id
private val Dl.mime get() = this["mime"] as? String ?: ""
private val Dl.status get() = this["status"] as? String ?: "done"
private val Dl.total get() = (this["total"] as? Number)?.toLong() ?: 0L
private val Dl.time get() = (this["time"] as? Number)?.toLong() ?: 0L
/** Pictures and videos open in the app's own viewer. */
private val Dl.isViewable get() = mime.startsWith("image/") || mime.startsWith("video/")
/** Zip and RAR files open in the app's own archive viewer. */
private val Dl.isArchive get() = this["path"] != null && isArchiveName(name, mime)

/**
 * Hold a file, then move your finger: the file is picked up for dropping
 * somewhere else. A quick move is a scroll, and holding without moving is
 * left to the file's own hold action.
 */
private fun Modifier.dragOut(enabled: Boolean, start: () -> Unit): Modifier = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
        var ended = false
        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val c = ev.changes.firstOrNull { it.id == down.id }
                if (c == null || !c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop || ev.changes.size > 1) {
                    ended = true
                    break
                }
            }
        }
        if (ended) return@awaitEachGesture
        val far = 20.dp.toPx()
        while (true) {
            val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (!c.pressed) break
            if ((c.position - down.position).getDistance() > far) {
                c.consume()
                start()
                break
            }
        }
    }
}

/**
 * Starts a system drag of a finished download, with a card of its picture (or
 * its kind) and its name under your finger, like zrGallery's. Returns false
 * when it couldn't start.
 */
private fun startFileDrag(view: android.view.View, app: AppState, d: Dl): Boolean {
    val uri = app.model.native.host.downloads.contentUri(d.id) ?: return false
    val clip = android.content.ClipData(d.name, arrayOf(d.mime.ifEmpty { "application/octet-stream" }), android.content.ClipData.Item(uri))
    val thumb = FileThumbs.store.find("${d.id}|")
    val pic = thumb?.let { runCatching { it.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false) }.getOrNull() }
    val density = view.resources.displayMetrics.density
    val accent = look(d.mime).second.toArgb()
    val label = if (d.name.length > 24) d.name.take(21) + "..." else d.name
    val shadow = object : android.view.View.DragShadowBuilder(view) {
        val card = 112 * density
        val pad = 18 * density
        val textH = 30 * density
        val w = (card + pad * 2).toInt()
        val h = (card + pad * 2 + textH).toInt()
        override fun onProvideShadowMetrics(size: android.graphics.Point, touch: android.graphics.Point) {
            size.set(w, h)
            touch.set(w / 2, (pad + card / 2).toInt())
        }
        override fun onDrawShadow(canvas: android.graphics.Canvas) {
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            val r = 18 * density
            val rect = android.graphics.RectF(pad, pad, pad + card, pad + card)
            p.color = android.graphics.Color.argb(70, 0, 0, 0)
            canvas.drawRoundRect(android.graphics.RectF(rect).apply { offset(0f, 4 * density) }, r, r, p)
            p.color = android.graphics.Color.WHITE
            canvas.drawRoundRect(android.graphics.RectF(rect).apply { inset(-2 * density, -2 * density) }, r + 2 * density, r + 2 * density, p)
            canvas.save()
            canvas.clipPath(android.graphics.Path().apply { addRoundRect(rect, r, r, android.graphics.Path.Direction.CW) })
            if (pic != null) {
                val k = maxOf(card / pic.width, card / pic.height)
                val dw = pic.width * k
                val dh = pic.height * k
                val cx = rect.centerX()
                val cy = rect.centerY()
                canvas.drawBitmap(pic, null, android.graphics.RectF(cx - dw / 2, cy - dh / 2, cx + dw / 2, cy + dh / 2), p)
            } else {
                p.color = accent
                canvas.drawRect(rect, p)
                p.color = android.graphics.Color.WHITE
                p.textSize = 22 * density
                p.textAlign = android.graphics.Paint.Align.CENTER
                p.isFakeBoldText = true
                val ext = d.name.substringAfterLast('.', "").uppercase().take(4).ifEmpty { "FILE" }
                canvas.drawText(ext, rect.centerX(), rect.centerY() + 8 * density, p)
            }
            canvas.restore()
            // The file's name on a pill under the card.
            p.textSize = 12 * density
            p.isFakeBoldText = false
            p.textAlign = android.graphics.Paint.Align.CENTER
            val tw = p.measureText(label) + 20 * density
            val top = pad + card + 6 * density
            val pill = android.graphics.RectF(w / 2f - tw / 2, top, w / 2f + tw / 2, top + 22 * density)
            p.color = android.graphics.Color.argb(220, 28, 28, 34)
            canvas.drawRoundRect(pill, 11 * density, 11 * density, p)
            p.color = android.graphics.Color.WHITE
            canvas.drawText(label, w / 2f, pill.centerY() - (p.ascent() + p.descent()) / 2, p)
        }
    }
    return view.startDragAndDrop(clip, shadow, null, android.view.View.DRAG_FLAG_GLOBAL or android.view.View.DRAG_FLAG_GLOBAL_URI_READ)
}

/** Where the downloads list was scrolled to, kept while the app runs. */
private object DownloadsSpot {
    var index = 0
    var offset = 0
    var kind = Kind.ALL
}

private fun kindOf(d: Dl): Kind {
    val m = d.mime
    return when {
        m.startsWith("image/") -> Kind.IMAGES
        m.startsWith("video/") -> Kind.VIDEOS
        m.contains("pdf") || m.startsWith("text/") || m.contains("document") || m.contains("sheet") ||
            m.contains("presentation") || m.contains("msword") -> Kind.DOCS
        else -> Kind.OTHER
    }
}

private val sorts: Map<String, Pair<String, ImageVector>> = linkedMapOf(
    "newest" to ("Newest first" to Icons.Rounded.Schedule),
    "oldest" to ("Oldest first" to Icons.Rounded.HistoryToggleOff),
    "name" to ("Name" to Icons.Rounded.SortByAlpha),
    "largest" to ("Largest first" to Icons.Rounded.TrendingDown),
    "smallest" to ("Smallest first" to Icons.Rounded.TrendingUp),
    "type" to ("Type" to Icons.Outlined.Category),
)

private fun sorted(list: List<Dl>, sort: String): List<Dl> = when (sort) {
    "oldest" -> list.sortedBy { it.time }
    "name" -> list.sortedBy { it.name.lowercase() }
    "largest" -> list.sortedByDescending { it.total }
    "smallest" -> list.sortedBy { it.total }
    "type" -> list.sortedWith(compareBy<Dl> { kindOf(it).ordinal }.thenByDescending { it.time })
    else -> list.sortedByDescending { it.time }
}

fun fileSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = listOf("B", "KB", "MB", "GB")
    var v = bytes.toDouble()
    var u = 0
    while (v >= 1024 && u < units.size - 1) { v /= 1024; u++ }
    return if (u == 0) "${v.toLong()} ${units[u]}" else String.format(java.util.Locale.US, "%.1f %s", v, units[u])
}

private fun ago(ms: Long): String {
    if (ms <= 0) return ""
    val d = (System.currentTimeMillis() - ms) / 60000
    return when {
        d < 1 -> "just now"
        d < 60 -> "$d min ago"
        d < 60 * 24 -> "${d / 60} h ago"
        d < 60 * 24 * 7 -> "${d / (60 * 24)} d ago"
        else -> Calendar.getInstance().apply { timeInMillis = ms }.let {
            "${it.get(Calendar.DAY_OF_MONTH)}/${it.get(Calendar.MONTH) + 1}/${it.get(Calendar.YEAR)}"
        }
    }
}

/** Today, Yesterday, Last 7 days, Last 30 days or Older, for a file's time. */
private val groupNames = listOf("Today", "Yesterday", "Last 7 days", "Last 30 days", "Older")

private fun groupOf(ms: Long): String {
    val day = 24L * 60 * 60 * 1000
    val start = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return when {
        ms >= start -> "Today"
        ms >= start - day -> "Yesterday"
        ms >= start - 6 * day -> "Last 7 days"
        ms >= start - 29 * day -> "Last 30 days"
        else -> "Older"
    }
}

/** Asks whether to delete [count] downloads, and whether their copies on the phone go too. */
@Composable
private fun OverlayScope.DeleteDialog(count: Int, phoneBefore: Boolean) {
    var phone by remember { mutableStateOf(phoneBefore) }
    val what = if (count == 1) "this download" else "$count downloads"
    AskCard(Icons.Outlined.DeleteOutline, "Delete $what?", yes = "Delete", onYes = { close(phone) }, onNo = { close() }, danger = true) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = { phone = !phone }).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Checkbox(phone, { phone = it })
            Spacer(Modifier.width(4.dp))
            Text("Also from the phone's Downloads folder")
        }
    }
}

private fun ext(name: String): String {
    val dot = name.lastIndexOf('.')
    if (dot < 0 || dot == name.length - 1) return "FILE"
    return name.substring(dot + 1).uppercase().take(4)
}

internal fun look(mime: String): Pair<ImageVector, Color> = when {
    mime.startsWith("image/") -> Icons.Rounded.Image to Color(0xFF3D7BFF)
    mime.startsWith("video/") -> Icons.Rounded.Movie to Color(0xFFE0457B)
    mime.startsWith("audio/") -> Icons.Rounded.MusicNote to Color(0xFF9C5BFF)
    mime.contains("pdf") -> Icons.Rounded.PictureAsPdf to Color(0xFFE5533D)
    mime.contains("zip") || mime.contains("compressed") || mime.contains("tar") -> Icons.Rounded.FolderZip to Color(0xFFF2A33A)
    mime.contains("android.package") -> Icons.Rounded.Android to Color(0xFF19C2A0)
    mime.startsWith("text/") || mime.contains("document") || mime.contains("msword") -> Icons.Rounded.Description to Color(0xFF2F9BD6)
    else -> Icons.Rounded.InsertDriveFile to Color(0xFF7A8499)
}

/** Previews of downloaded files, kept while the app runs. Their keys are the file's id and size. */
object FileThumbs {
    val store = ThumbStore { native, key, size -> native.call("downloadThumb", mapOf("id" to key.substringBefore('|'), "size" to size)) as? ByteArray }

    fun forget(id: String) = store.forget("$id|")
}

/**
 * Downloaded and dropped files, as a grid or list of previews, sorted the
 * way the person picks. Hold a file to drag it into another app.
 */
@Composable
fun OverlayScope.DownloadsSheet(restore: Boolean = false, startArchive: Triple<String, String, String>? = null) {
    val app = LocalApp.current
    val model = app.model
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    val items = remember { mutableStateListOf<Dl>() }
    var kind by remember { mutableStateOf(if (restore) DownloadsSpot.kind else Kind.ALL) }
    // A zip or RAR being looked into: id, name and path.
    var archive by remember { mutableStateOf(startArchive) }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    var ready by remember { mutableStateOf(false) }
    val picked = remember { mutableStateListOf<String>() }
    val folded = remember { mutableStateMapOf<String, Boolean>() }
    val selecting = picked.isNotEmpty()
    var deleting by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    LaunchedEffect(Unit) {
        val list = runCatching { model.native.call("downloads") as? List<*> }.getOrNull()
        items.clear()
        list?.forEach { m -> (m as? Map<*, *>)?.let { items.add(it.entries.associate { e -> e.key.toString() to e.value }) } }
        ready = true
        // Keep up with downloads that change while the sheet is open.
        snapshotFlow { model.downloadUpdates.toMap() }.collect { all ->
            for ((id, e) in all) {
                val i = items.indexOfFirst { it.id == id }
                if (i >= 0) { if (items[i] != e) items[i] = items[i] + e } else items.add(0, e)
            }
        }
    }

    suspend fun act(method: String, id: String, extra: Map<String, Any?> = emptyMap()) {
        runCatching { model.native.call(method, mapOf("id" to id) + extra) }
        if (method == "downloadDelete" || method == "downloadCancel") {
            FileThumbs.forget(id)
            items.removeAll { it.id == id }
            model.downloadUpdates.remove(id)
        }
    }
    fun actLater(method: String, id: String) = app.ui.launch { act(method, id) }

    fun askDelete(ids: List<String>) = app.ui.launch {
        if (ids.isEmpty()) return@launch
        val phone = app.ui.dialog<Boolean> { DeleteDialog(ids.size, s.downloadDeletePhone) } ?: return@launch
        s.update { downloadDeletePhone = phone }
        picked.clear()
        // Each file leaves the list as it goes, with a bar showing how far along it is.
        deleting = 0 to ids.size
        ids.forEachIndexed { i, id ->
            act("downloadDelete", id, mapOf("phone" to phone))
            deleting = (i + 1) to ids.size
        }
        kotlinx.coroutines.delay(250)
        deleting = null
        app.ui.notify(if (ids.size == 1) "Deleted" else "Deleted ${ids.size} files", Icons.Outlined.DeleteOutline)
    }

    fun toggle(id: String) { if (id in picked) picked.remove(id) else picked.add(id) }

    fun open(d: Dl, shown: List<Dl>) {
        val media = shown.filter { it.status == "done" && it.isViewable && it["path"] != null }
        val i = media.indexOfFirst { it.id == d.id }
        when {
            // The viewer takes the screen; closing it brings the panel back where it was.
            i >= 0 -> {
                close()
                app.ui.launch {
                    app.showDownloadViewer(media, i)
                    app.openDownloads(restore = true)
                }
            }
            // Archives open right here in the panel.
            d.isArchive -> archive = Triple(d.id, d.name, d["path"] as? String ?: "")
            else -> {
                close()
                app.openDownload(d.id, d.name, d.mime)
            }
        }
    }

    fun source(d: Dl) {
        val url = d["source"] as? String ?: return
        if (url.isBlank()) return
        close()
        model.newTab(url = url)
    }

    val running = items.filter { it.status == "running" || it.status == "paused" }
    val finished = items.filter { it.status != "running" && it.status != "paused" }
    val sort = if (sorts.containsKey(s.downloadSort)) s.downloadSort else "newest"
    val grid = s.downloadGrid
    val shown = sorted(if (kind == Kind.ALL) finished else finished.filter { kindOf(it) == kind }, sort)
    val totalBytes = finished.filter { it.status == "done" }.sumOf { it.total }
    val counts = Kind.entries.associateWith { k -> if (k == Kind.ALL) finished.size else finished.count { kindOf(it) == k } }

    // Remember where the list was, so coming back from the viewer lands at the same spot.
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        if (restore) runCatching { gridState.scrollToItem(DownloadsSpot.index, DownloadsSpot.offset) }
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }.collect { (i, o) ->
            DownloadsSpot.index = i
            DownloadsSpot.offset = o
        }
    }
    LaunchedEffect(kind) { DownloadsSpot.kind = kind }

    val pinch = rememberPinchGrid("downloads", !grid, 150.dp, onList = { l -> s.update { downloadGrid = !l } })
    val dragView = androidx.compose.ui.platform.LocalView.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // A zip slides in over the list, and the list comes back from the other side.
    AnimatedContent(
        archive, Modifier.fillMaxWidth().fillMaxHeight(panelShare(0.9f)), transitionSpec = { Motion.step(deeper = targetState != null) },
        contentKey = { it?.first }, label = "archive",
    ) { inside ->
        if (inside != null) {
            val (id, name, path) = inside
            ArchivePanel(id, name, path, onClose = { archive = null }, Modifier.fillMaxSize(), here = archive?.first == id)
            return@AnimatedContent
        }
        LazyVerticalGrid(
            pinch.cells(150.dp),
            Modifier.fillMaxSize().pinchGrid(pinch),
            state = gridState,
            userScrollEnabled = !pinch.pinching,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 4.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PanelHeader(
                    if (selecting) Icons.Rounded.Check else Icons.Rounded.Download,
                    if (selecting) "${picked.size} picked" else "Downloads",
                    if (selecting) fileSize(finished.filter { it.id in picked }.sumOf { it.total })
                    else if (finished.isEmpty()) null
                    else "${finished.size} ${if (finished.size == 1) "file" else "files"} · ${fileSize(totalBytes)}",
                    Modifier.padding(start = 4.dp),
                ) {
                    if (selecting) {
                        IconButton({
                            val all = shown.map { it.id }
                            if (picked.containsAll(all)) picked.clear() else { picked.clear(); picked.addAll(all) }
                        }) { Icon(Icons.Rounded.SelectAll, "Pick all") }
                        IconButton({ askDelete(picked.toList()) }, enabled = deleting == null) { Icon(Icons.Outlined.DeleteOutline, "Delete picked", tint = cs.error) }
                        IconButton({ picked.clear() }) { Icon(Icons.Rounded.Close, "Stop picking") }
                    } else if (finished.isNotEmpty()) {
                        IconButton({ askDelete(finished.map { it.id }) }, enabled = deleting == null) { Icon(Icons.Rounded.DeleteSweep, "Delete all") }
                        SortButton(sort) { s.update { downloadSort = it } }
                        IconButton({ s.update { downloadGrid = !downloadGrid } }) {
                            Icon(if (grid) Icons.Rounded.ViewList else Icons.Rounded.GridView, if (grid) "Show as list" else "Show as grid")
                        }
                    }
                }
            }
            deleting?.let { (done, all) ->
                item(key = "deleting", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.animateItem().fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
                        Text("Deleting $done of $all", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        WavyProgress(if (all > 0) done / all.toFloat() else 1f, moving = done < all, color = cs.error, track = cs.error.copy(alpha = 0.18f))
                    }
                }
            }
            items(running, key = { "r" + it.id }, span = { GridItemSpan(maxLineSpan) }) { d ->
                Box(Modifier.animateItem(fadeInSpec = tween(300), placementSpec = Motion.move())) {
                    RunningCard(
                        d,
                        onPause = { actLater("downloadPause", d.id) },
                        onResume = { actLater("downloadResume", d.id) },
                        onCancel = { actLater("downloadCancel", d.id) },
                        onSource = if ((d["source"] as? String).isNullOrBlank()) null else ({ source(d) }),
                    )
                }
            }
            // One kind of file needs no filter.
            if (counts.count { it.key != Kind.ALL && it.value > 0 } > 1) {
                item(key = "kinds", span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
                        for (k in Kind.entries) {
                            if (k == Kind.ALL || counts[k]!! > 0) item(key = k.name) { FilterPill(k.icon, k.label, counts[k], kind == k) { kind = k } }
                        }
                    }
                }
            }
            if (items.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    if (ready) EmptyState(Icons.Outlined.DownloadForOffline, "No downloads yet")
                }
            } else {
                val groups = shown.groupBy { groupOf(it.time) }
                val order = if (sort == "oldest") groupNames.reversed() else groupNames
                for (g in order) {
                    val list = groups[g] ?: continue
                    val shut = folded[g] == true
                    item(key = "group-$g", span = { GridItemSpan(maxLineSpan) }) {
                        val turn by animateFloatAsState(if (shut) -90f else 0f, tween(200), label = "fold")
                        Row(
                            Modifier.animateItem().fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .combinedClickable(onClick = { folded[g] = !shut })
                                .padding(start = 4.dp, top = 8.dp, bottom = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(g, style = MaterialTheme.typography.titleSmall, color = cs.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("${list.size}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            Spacer(Modifier.weight(1f))
                            Icon(Icons.Rounded.ExpandMore, if (shut) "Show $g" else "Hide $g", Modifier.graphicsLayer { rotationZ = turn }, tint = cs.onSurfaceVariant)
                        }
                    }
                    if (!shut) items(list, key = { it.id }) { d ->
                        val onAction: (String, String) -> Unit = { m, id ->
                            when (m) {
                                "openWith" -> app.openDownload(id, d.name, d.mime, choose = true)
                                "source" -> source(d)
                                "pick" -> toggle(id)
                                "downloadDelete" -> askDelete(listOf(id))
                                else -> actLater(m, id)
                            }
                        }
                        val isPicked = d.id in picked
                        val tap: () -> Unit = { 
                            when {
                                selecting -> toggle(d.id)
                                d.status == "done" -> open(d, shown)
                                d.status == "failed" -> actLater(retryOf(d), d.id)
                            }
                        }
                        // Hold to pick. Holding a picked file drags it into another app.
                        val hold: () -> Unit = { toggle(d.id) }
                        // A finished download fades in and the others slide aside for it.
                        Box(
                            Modifier.animateItem(fadeInSpec = tween(350), placementSpec = androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 400f))
                                .dragOut(d.status == "done") {
                                    // Picked up from this panel's own window, which has the touch; then the panel
                                    // slides away so the file can be dropped on the page behind it.
                                    if (startFileDrag(dragView, app, d)) {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        app.ui.launch { kotlinx.coroutines.delay(150); close() }
                                    } else {
                                        app.ui.notify("Couldn't pick up this file", tone = NoticeTone.BAD)
                                    }
                                },
                        ) {
                            if (grid) FileCard(d, model.native, isPicked, tap, hold, onAction)
                            else FileRow(d, model.native, isPicked, tap, hold, onAction)
                        }
                    }
                }
            }
        }
    }
}

/** What brings a failed download back: carrying on where it stopped, or starting over. */
private fun retryOf(d: Dl) = if (d["resumable"] == true) "downloadResume" else "downloadRetry"

@Composable
private fun SortButton(current: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    Box {
        IconButton({ open = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort") }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp)) {
            for ((key, v) in sorts) {
                val on = key == current
                DropdownMenuItem(
                    { Text(v.first, color = if (on) cs.primary else cs.onSurface) }, { open = false; onPick(key) },
                    leadingIcon = { Icon(v.second, null, tint = if (on) cs.primary else cs.onSurfaceVariant) },
                    trailingIcon = if (on) ({ Icon(Icons.Rounded.Check, null, tint = cs.primary) }) else null,
                )
            }
        }
    }
}

@Composable
private fun FileMenu(d: Dl, onAction: (String, String) -> Unit, icon: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val done = d.status == "done"
    @Composable
    fun row(label: String, image: ImageVector, action: String) = DropdownMenuItem(
        { Text(label) }, { open = false; onAction(action, d.id) }, leadingIcon = { Icon(image, null) },
    )
    Box {
        IconButton({ open = true }) { icon() }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp)) {
            if (done) row("Open with", Icons.AutoMirrored.Rounded.OpenInNew, "openWith")
            if (done) row("Share", Icons.Rounded.Share, "downloadShare")
            if (d.status == "failed") row(if (d["resumable"] == true) "Carry on" else "Try again", Icons.Rounded.Refresh, retryOf(d))
            if (!(d["source"] as? String).isNullOrBlank()) row("Go to its page", Icons.Rounded.Language, "source")
            row("Pick", Icons.Rounded.CheckCircleOutline, "pick")
            row("Delete", Icons.Outlined.DeleteOutline, "downloadDelete")
        }
    }
}

/** What a file's second line says. The same words in the grid and in the list. */
private fun infoOf(d: Dl) = when (d.status) {
    "done" -> "${fileSize(d.total)} · ${ago(d.time)}"
    "failed" -> "Failed · tap to retry"
    else -> "Cancelled"
}

@Composable
private fun FileCard(d: Dl, native: NativeBrowser, picked: Boolean, onTap: () -> Unit, onHold: () -> Unit, onAction: (String, String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val done = d.status == "done"
    val back by animateColorAsState(if (picked) cs.primaryContainer else cs.surfaceContainerHigh, Motion.fade(), label = "card")
    val inset by animateDpAsState(if (picked) 8.dp else 0.dp, Motion.lively(), label = "inset")
    val corner by animateDpAsState(if (picked) 28.dp else 20.dp, Motion.lively(), label = "corner")
    Surface(color = back, contentColor = if (picked) cs.onPrimaryContainer else cs.onSurface, shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))) {
        Column(Modifier.combinedClickable(onClick = onTap, onLongClick = onHold)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.05f).padding(inset.coerceAtLeast(0.dp)).clip(RoundedCornerShape(20.dp))) {
                FileThumb(native, d)
                if (d.mime.startsWith("video/") && done) {
                    Box(Modifier.align(Alignment.Center).size(40.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                    }
                }
                Text(
                    ext(d.name),
                    Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 3.dp),
                    color = Color.White, style = MaterialTheme.typography.labelSmall,
                )
                PopVisible(picked, Modifier.align(Alignment.TopStart).padding(8.dp)) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = cs.onPrimary)
                    }
                }
                Box(Modifier.align(Alignment.TopEnd)) {
                    FileMenu(d, onAction) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(Color(0x80000000)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.MoreHoriz, "More", Modifier.size(18.dp), tint = Color.White)
                        }
                    }
                }
            }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
                Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(
                    infoOf(d), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                    color = if (done) cs.onSurfaceVariant else cs.error,
                )
            }
        }
    }
}

@Composable
private fun FileRow(d: Dl, native: NativeBrowser, picked: Boolean, onTap: () -> Unit, onHold: () -> Unit, onAction: (String, String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val done = d.status == "done"
    val back by animateColorAsState(if (picked) cs.primaryContainer else cs.primaryContainer.copy(alpha = 0f), Motion.fade(), label = "row")
    val corner by animateDpAsState(if (picked) 28.dp else 16.dp, Motion.lively(), label = "corner")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(back)
            .combinedClickable(onClick = onTap, onLongClick = onHold)
            .padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(corner.coerceIn(0.dp, 28.dp)))) {
            FileThumb(native, d)
            PopVisible(picked) {
                Box(Modifier.fillMaxSize().background(cs.primary.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, tint = cs.onPrimary)
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(
                infoOf(d), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                color = if (done) cs.onSurfaceVariant else cs.error,
            )
        }
        FileMenu(d, onAction) { Icon(Icons.Rounded.MoreVert, "More") }
    }
}

/** A file on its way in: its name and size, how far along it is in big numbers, and a wave that lies down while paused. */
@Composable
private fun RunningCard(d: Dl, onPause: () -> Unit, onResume: () -> Unit, onCancel: () -> Unit, onSource: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val received = (d["received"] as? Number)?.toLong() ?: 0L
    val total = d.total
    val speed = (d["speed"] as? Number)?.toLong() ?: 0L
    val paused = d.status == "paused"
    val value = if (total > 0) (received.toFloat() / total).coerceIn(0f, 1f) else null
    val (icon, color) = look(d.mime)
    val back by animateColorAsState(if (paused) cs.surfaceContainerHigh else cs.primaryContainer, Motion.fade(), label = "card")
    val ink by animateColorAsState(if (paused) cs.onSurface else cs.onPrimaryContainer, Motion.fade(), label = "ink")
    val line by animateColorAsState(if (paused) cs.outline else cs.primary, Motion.fade(), label = "line")
    val corner by animateDpAsState(if (paused) 28.dp else 16.dp, Motion.lively(), label = "tile")
    val quiet = ink.copy(alpha = 0.75f)
    Surface(color = back, contentColor = ink, shape = RoundedCornerShape(28.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(corner.coerceIn(0.dp, 28.dp))).background(color), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(28.dp), tint = Color.White)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text(downloadSize(received, total), maxLines = 1, style = MaterialTheme.typography.bodySmall, color = quiet)
                }
                if (value != null) {
                    Spacer(Modifier.width(12.dp))
                    // Every digit as wide as the next, so the number doesn't shiver as it counts.
                    Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"), maxLines = 1)
                }
            }
            Spacer(Modifier.height(12.dp))
            WavyProgress(value, moving = !paused, color = line, track = line.copy(alpha = 0.24f))
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (paused) "Paused" else downloadPace(received, total, speed), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (onSource != null) IconButton(onSource) { Icon(Icons.Rounded.Language, "Go to its page") }
                val filled = IconButtonDefaults.filledIconButtonColors()
                if (paused) IconButton(onResume, colors = filled) { Icon(Icons.Rounded.PlayArrow, "Carry on") }
                else if (d["resumable"] == true) IconButton(onPause, colors = filled) { Icon(Icons.Rounded.Pause, "Pause") }
                IconButton(onCancel) { Icon(Icons.Rounded.Close, "Stop and remove") }
            }
        }
    }
}

/**
 * A file's preview (picture, video frame, song cover or first PDF page),
 * or a coloured tile with its type icon when there is none.
 */
@Composable
internal fun FileThumb(native: NativeBrowser, d: Map<String, Any?>) {
    val m = d.mime
    val canPreview = d.status == "done" && (m.startsWith("image/") || m.startsWith("video/") || m.startsWith("audio/") ||
        m.contains("pdf") || d.name.lowercase().endsWith(".pdf"))
    val quality = LocalApp.current.settings.thumbQuality
    val (icon, color) = look(m)
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(color.copy(alpha = 0.9f), color.copy(alpha = 0.6f)))),
        contentAlignment = Alignment.Center,
    ) {
        val img = rememberThumb(FileThumbs.store, native, if (canPreview) "${d.id}|${d.total}" else null, thumbPixels(constraints.maxWidth, quality))
        val shown by animateFloatAsState(if (img != null) 1f else 0f, tween(200), label = "thumb")
        Icon(icon, null, Modifier.size((maxWidth * 0.46f).coerceAtMost(48.dp)), tint = Color.White)
        if (img != null) Image(
            img, null, Modifier.fillMaxSize().graphicsLayer { alpha = shown }, contentScale = ContentScale.Crop,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
        )
    }
}

/** "PDF files", "pictures" and the like, for a file type key. */
fun fileKindLabel(key: String): String = when {
    key.contains("pdf") -> "PDF files"
    key.startsWith("image/") -> "Pictures (${key.substringAfter('/').uppercase()})"
    key.startsWith("video/") -> "Videos (${key.substringAfter('/').uppercase()})"
    key.startsWith("audio/") -> "Music and audio (${key.substringAfter('/').uppercase()})"
    key.contains("android.package") -> "Android apps (APK)"
    key.contains("zip") -> "ZIP files"
    key.startsWith("text/") -> "Text files (${key.substringAfter('/')})"
    key.contains("word") -> "Word documents"
    key.contains("sheet") || key.contains("excel") -> "Spreadsheets"
    key.contains("presentation") || key.contains("powerpoint") -> "Slides"
    key.contains('/') -> key
    else -> "${key.uppercase()} files"
}

/**
 * Opens a downloaded file in the app picked for its type, or asks which app
 * to use, with a switch to always use it for files like this.
 */
fun AppState.openDownload(id: String, name: String, mime: String, choose: Boolean = false) = ui.launch {
    openWithApps(name, mime, choose,
        apps = { model.native.call("downloadApps", mapOf("id" to id)) as? List<*> },
        open = { pkg, cls -> model.native.call("downloadOpenWith", mapOf("id" to id, "pkg" to pkg, "cls" to cls)) == true },
    )
}

/** Opens a file in the app's own folders (like one taken out of a zip) in the app picked for its type. */
fun AppState.openLocalFile(path: String, name: String, mime: String, choose: Boolean = false) = ui.launch {
    openWithApps(name, mime, choose,
        apps = { model.native.call("fileApps", mapOf("path" to path, "mime" to mime)) as? List<*> },
        open = { pkg, cls -> model.native.call("fileOpenWith", mapOf("path" to path, "mime" to mime, "pkg" to pkg, "cls" to cls)) == true },
    )
}

private suspend fun AppState.openWithApps(
    name: String,
    mime: String,
    choose: Boolean,
    apps: suspend () -> List<*>?,
    open: suspend (String, String) -> Boolean,
) {
    val key = mime.ifBlank { name.substringAfterLast('.', "").lowercase() }.ifBlank { "file" }
    val saved = settings.openWith[key]
    if (!choose && saved != null) {
        val ok = runCatching { open(saved.substringBefore('/'), saved.substringAfter('/')) }.getOrNull() == true
        if (ok) return
        settings.update { openWith = openWith - key }
    }
    val list = runCatching { apps() }.getOrNull()
        ?.mapNotNull { m -> (m as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } }
        ?: emptyList()
    if (list.isEmpty()) {
        ui.notify("No app can open this file", detail = name, tone = NoticeTone.BAD)
        return
    }
    val picked = ui.sheet<Pair<Map<String, Any?>, Boolean>>(area = ThemeArea.DOWNLOADS) { OpenWithSheet(name, key, list) } ?: return
    val (target, always) = picked
    val pkg = target["pkg"] as String
    val cls = target["cls"] as String
    if (always) settings.update { openWith = openWith + (key to "$pkg/$cls") }
    val ok = runCatching { open(pkg, cls) }.getOrNull() == true
    if (!ok) ui.notify("${target["label"]} couldn't open this file", detail = name, tone = NoticeTone.BAD)
    else if (always) ui.notify("${fileKindLabel(key)} open in ${target["label"]}", detail = "Change it in Settings", tone = NoticeTone.GOOD)
}

@Composable
private fun OverlayScope.OpenWithSheet(name: String, key: String, apps: List<Map<String, Any?>>) {
    val cs = MaterialTheme.colorScheme
    var always by remember { mutableStateOf(false) }
    Column(Modifier.padding(bottom = 16.dp)) {
        Text("Open with", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLarge)
        Text(
            name, Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
        Surface(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(),
            shape = RoundedCornerShape(18.dp), color = cs.surfaceContainerHigh,
        ) {
            Row(
                Modifier.combinedClickable(onClick = { always = !always }).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Always use this app", style = MaterialTheme.typography.bodyLarge)
                    Text("For ${fileKindLabel(key).replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                AppSwitch(always) { always = it }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyVerticalGrid(
            GridCells.Adaptive(88.dp),
            Modifier.fillMaxWidth().height(((apps.size + 3) / 4 * 104).coerceAtMost(420).dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        ) {
            items(apps, key = { "${it["pkg"]}/${it["cls"]}" }) { a ->
                val img = remember(a) {
                    (a["icon"] as? ByteArray)?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }
                }
                Column(
                    Modifier.clip(RoundedCornerShape(16.dp)).combinedClickable(onClick = { close(a to always) }).padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (img != null) Image(img, null, Modifier.size(48.dp))
                    else Box(Modifier.size(48.dp).clip(CircleShape).background(cs.primaryContainer))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        a["label"] as? String ?: "", maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

/**
 * Shows downloaded pictures and videos in the viewer, with Share, Show in
 * Files, Open in another app and Delete in its menu.
 */
suspend fun AppState.showDownloadViewer(list: List<Map<String, Any?>>, index: Int) {
    showViewer(
        list.map { d ->
            val mime = d.mime
            ViewerItem(d.id, d.name, d["path"] as? String, video = mime.startsWith("video/"))
        },
        index,
        onShare = { id -> model.native.send("downloadShare", mapOf("id" to id)) },
        onDelete = { id ->
            runCatching { model.native.call("downloadDelete", mapOf("id" to id)) }
            FileThumbs.forget(id)
            model.downloadUpdates.remove(id)
        },
        actions = listOf(
            ViewerAction(Icons.Rounded.FolderOpen, "Show in Files") { item ->
                model.native.send("downloadShowInFiles", mapOf("id" to item.id))
            },
            ViewerAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open in another app") { item ->
                val mime = list.firstOrNull { it.id == item.id }?.mime ?: ""
                openDownload(item.id, item.name, mime, choose = true)
            },
        ),
    )
}

/** Opens a finished download: pictures and videos in the viewer, anything else in its app. */
fun AppState.openDownloadHere(id: String, name: String, mime: String) = ui.launch {
    if (mime.startsWith("image/") || mime.startsWith("video/") || isArchiveName(name, mime)) {
        val all = runCatching { model.native.call("downloads") as? List<*> }.getOrNull()
            ?.mapNotNull { m -> (m as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } }
            ?: emptyList()
        val d = all.firstOrNull { it.id == id && it["path"] != null }
        if (d != null) {
            if (isArchiveName(name, mime)) ui.sheet<Unit>(area = ThemeArea.DOWNLOADS) { DownloadsSheet(startArchive = Triple(id, name, d["path"] as String)) }
            else showDownloadViewer(listOf(d), 0)
            return@launch
        }
    }
    openDownload(id, name, mime)
}
