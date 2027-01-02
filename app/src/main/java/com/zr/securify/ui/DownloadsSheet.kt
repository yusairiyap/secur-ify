package com.zr.securify.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import com.zr.securify.data.ThemeArea
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.HorizontalSplit
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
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
import kotlinx.coroutines.flow.collectLatest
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
import com.zr.securify.core.isTablet
import com.zr.securify.data.Favourites
import com.zr.securify.data.FolderPath
import com.zr.securify.web.ShapeOf
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.foundation.layout.wrapContentWidth
import com.zr.securify.core.App
import kotlinx.coroutines.isActive
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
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
private val Dl.isArchive get() = (this["path"] != null || this["uri"] != null) && isArchiveName(name, mime)
private val Dl.folder get() = this["folder"] as? String ?: ""
/** Its file can be read: the app's own, or one that's only in the phone's folder. */
private val Dl.isThere get() = this["path"] != null || this["uri"] != null

/**
 * Starts a system drag of finished downloads, with a card of the first one's picture (or
 * its kind) and its name, or how many there are, under your finger, like zrGallery's. Returns false
 * when it couldn't start.
 */
private fun startFileDrag(view: android.view.View, app: AppState, files: List<Dl>, lighter: Lighter): Boolean {
    val there = files.mapNotNull { f -> app.model.native.host.downloads.contentUri(f.id)?.let { f to it } }
    val d = there.firstOrNull()?.first ?: return false
    val count = there.size
    val clip = com.zr.securify.web.OwnFiles.clip(if (count == 1) d.name else "$count files", there.map { (f, uri) -> f.mime.ifEmpty { "application/octet-stream" } to uri })
    val thumb = FileThumbs.store.find("${d.id}|")
    val pic = thumb?.let { runCatching { it.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false) }.getOrNull() }
    val density = view.resources.displayMetrics.density
    val accent = look(d.mime).second.toArgb()
    val label = if (count > 1) "$count files" else if (d.name.length > 24) d.name.take(21) + "..." else d.name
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
            // More cards look out from behind it.
            for (i in minOf(count - 1, 2) downTo 1) {
                canvas.save()
                canvas.rotate(i * 5f, rect.centerX(), rect.bottom)
                p.color = if (i == 1) 0xFFE4E6EC.toInt() else 0xFFC9CDD8.toInt()
                canvas.drawRoundRect(android.graphics.RectF(rect).apply { inset(2 * density, 2 * density) }, r, r, p)
                canvas.restore()
            }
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
            // How big it arrives, when pictures are made smaller on the way: across the foot of the card.
            lighter.text?.let { words ->
                p.textSize = 11 * density
                p.isFakeBoldText = true
                val wide = (p.measureText(words) + 16 * density).coerceAtMost(w.toFloat())
                val foot = pad + card - 6 * density
                val badge = android.graphics.RectF(w / 2f - wide / 2, foot - 20 * density, w / 2f + wide / 2, foot)
                p.color = 0xFF19A974.toInt()
                canvas.drawRoundRect(badge, 10 * density, 10 * density, p)
                p.color = android.graphics.Color.WHITE
                p.textScaleX = ((wide - 10 * density) / p.measureText(words)).coerceAtMost(1f)
                canvas.drawText(words, w / 2f, badge.centerY() - (p.ascent() + p.descent()) / 2, p)
                p.textScaleX = 1f
            }
        }
    }
    // Android refuses a drag of more addresses than it can pass on at once.
    val on = runCatching { view.startDragAndDrop(clip, shadow, null, android.view.View.DRAG_FLAG_GLOBAL or android.view.View.DRAG_FLAG_GLOBAL_URI_READ) }.getOrDefault(false)
    // Still being worked out when the drag began: the card under the finger is drawn again with it.
    if (on) lighter.whenKnown { runCatching { view.updateDragShadow(shadow) } }
    return on
}

/**
 * How much smaller the pictures that are carried will be when they're dropped on a page, as "4.2 MB → 900 KB".
 * Only with Smaller pictures on Always, since otherwise they go as they are, and it's only worked out while
 * something is carried.
 */
@Stable
private class Lighter(private val app: AppState) {
    var text by mutableStateOf<String?>(null)
        private set
    private var job: kotlinx.coroutines.Job? = null
    private var tell: (() -> Unit)? = null

    fun begin(files: List<Dl>) {
        stop()
        val s = app.settings
        val pictures = files.filter { it.mime.startsWith("image/") }
        if (!s.shrinkUploads || !s.shrinkAlways || pictures.isEmpty() || pictures.size > MANY) return
        job = app.ui.launch {
            val sizes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                pictures.map { d -> isActive || return@withContext null; app.model.native.host.downloads.lighter(d.id, s.webpToJpg, s.uploadQuality) ?: d.total }
            } ?: return@launch
            val before = pictures.sumOf { it.total }
            val after = sizes.sum()
            text = sizeChange(before, after)
            tell?.invoke()
        }
    }

    fun whenKnown(go: () -> Unit) { if (text == null) tell = go }
    fun stop() { job?.cancel(); job = null; text = null; tell = null }

    /** More than these would still be at it long after they were dropped. */
    private companion object { const val MANY = 12 }
}

/** What a badge says about a picture that's made smaller: both sizes, or just its own when nothing comes off. */
internal fun sizeChange(before: Long, after: Long): String = if (after in 1 until before) "${fileSize(before)} → ${fileSize(after)}" else fileSize(before)

/** What one of the phone's folders holds. [inside] has the folders in it and how much is in each. */
private data class FolderLook(val files: List<Dl>, val folders: List<String>, val inside: Map<String, Int?>, val closed: Boolean)

/**
 * Where the panel is: a folder in a place, and the zip file (id, name, path) that's open over it. Steps with the
 * same [page] are drawn on one page, whose chips and files move over; to another page the panel slides.
 */
private data class PaneStep(val place: String, val folder: String, val archive: Triple<String, String, String>?, val page: String, val viewing: Viewing? = null) {
    val key get() = "$place|$folder"
    val depth get() = (if (folder.isEmpty()) 0 else folder.count { it == '/' } + 1) + (if (archive == null) 0 else 1) + if (viewing == null) 0 else 1
}

/** Pictures and videos shown in a pane, where its list was. */
private class Viewing(val list: List<Dl>, val index: Int)

/**
 * One pane of the panel: where it is and what it shows. It outlives the screen it's drawn on: on a phone
 * the viewer can't lie over the panel, which has a window of its own, so the panel closes and opens again
 * and has to look untouched.
 */
@Stable
private class FilesPane(place: String = "", folder: String = "", grows: Boolean = false) {
    val id = next++
    // Where the files shown are: "" for downloads, or the path of the phone's storage or a memory card.
    var place by mutableStateOf(place)
    var folder by mutableStateOf(folder)
    var page by mutableStateOf("$place|$folder")
    var kind by mutableStateOf(Kind.ALL)
    /** The favourite folder (place and folder) that was opened from the favourites, so Back from it returns there. */
    var door by mutableStateOf<Pair<String, String>?>(null)
    /** A zip or RAR being looked into: id, name and path. */
    var archive by mutableStateOf<Triple<String, String, String>?>(null)
    var viewing by mutableStateOf<Viewing?>(null)
    /** How far down each folder was, by [PaneStep.key]. */
    val spots = HashMap<String, Pair<Int, Int>>()
    /** Its share of the panel's height, beside the other panes'. */
    var share by mutableFloatStateOf(1f)
    /** From 0 to 1 as it opens, and back as it closes. */
    val grown = androidx.compose.animation.core.Animatable(if (grows) 0f else 1f)
    /** On its way out: it goes once it has given its room back. */
    var leaving by mutableStateOf(false)
    /** Brought back from the settings: its folder may be gone by now. */
    var unsure = false
    val key get() = "$place|$folder"
    /** Brings files in from elsewhere: their ids, which move to the folder that's open. */
    var take: ((List<String>) -> Unit)? = null
    /** A background for the open folder that's being framed, and not saved yet. */
    var framing by mutableStateOf<com.zr.securify.data.FolderBack?>(null)
    /** Does what a key press asks for, and answers whether there was anything to do. */
    var keys: ((FileKey) -> Boolean)? = null
    /** Whether Back has something to do in it. */
    val deep get() = folder.isNotEmpty() || archive != null || viewing != null

    /** What the rest of the app calls the folder that's open. Null where nothing can be put, like the favourites. */
    val address get() = if (place == FAVOURITES || place == PHONE_SOON) null else fullIn(place, folder)

    private companion object { var next = 0 }
}

private fun fullIn(place: String, f: String) = if (place.isEmpty() || place == FAVOURITES) f else com.zr.securify.web.PhoneFiles.MARK + FolderPath.join(place, f).trimEnd('/')

/** What all panes share: the files that were read, the places there are, and what's on its way between folders. */
private object Kept {
    val panes = mutableStateListOf(FilesPane())
    /** The pane that was touched last, which Back is for. */
    var touched by mutableStateOf<FilesPane?>(null)
    var root by mutableStateOf(com.zr.securify.web.PhoneFolder.USUAL)
    var allowed by mutableStateOf<Boolean?>(null)
    val places = mutableStateListOf<Map<*, *>>()
    /** Everything in the downloads folder, and every folder in it. */
    val own = mutableStateListOf<Dl>()
    val ownDirs = mutableStateListOf<String>()
    var ready by mutableStateOf(false)
    /** What the phone's folders held, by [PaneStep.key]. */
    val looks = mutableStateMapOf<String, FolderLook>()
    /** The pictures on the phone's folders. */
    val peeks = mutableStateMapOf<String, List<Dl>>()
    var held by mutableStateOf<Held?>(null)
    /** Files that were dragged out of the panel, and the pane they came from. */
    var out: Pair<List<String>, Int>? = null

    /** Panes put aside while a zip from elsewhere has the panel to itself. */
    private var aside: List<FilesPane>? = null
    /** Whose panes these are. After the app was away they come from the settings instead. */
    private var owner = java.lang.ref.WeakReference<AppState>(null)

    /**
     * For a panel that opens anew. Several panes come back as they were left; one alone starts afresh at
     * [first], as does a zip that's opened [alone].
     */
    fun open(app: AppState, first: FilesPane, alone: Boolean) {
        val mine = owner.get() === app
        val was = (if (!mine) emptyList() else aside ?: panes.toList()).filter { !it.leaving }
        owner = java.lang.ref.WeakReference(app)
        aside = null
        if (alone) { clear(first); if (was.size > 1) aside = was; return }
        val back = was.takeIf { it.size > 1 }
        if (back == null) clear(first) else { touched = null; held = null }
        val all = back ?: (if (mine) emptyList() else read(app.settings.filePanes)).takeIf { it.size > 1 } ?: return
        panes.clear(); panes.addAll(all); even()
        // Asked for the phone's files while none of them shows any: the first one does.
        if (first.place == PHONE_SOON && all.none { it.place.isNotEmpty() && it.place != FAVOURITES }) panes[0] = first.apply { share = all[0].share }
    }

    /** Remembers where the panes are, for when the app has been away. */
    fun save(app: AppState) {
        if (aside != null || owner.get() !== app || panes.any { it.place == PHONE_SOON }) return
        val now = panes.filter { !it.leaving }
        val text = if (now.size < 2) "" else org.json.JSONArray(now.map { org.json.JSONObject().put("place", it.place).put("folder", it.folder).put("share", it.share.toDouble()) }).toString()
        if (text != app.settings.filePanes) app.settings.update { filePanes = text }
    }

    private fun read(text: String): List<FilesPane> = runCatching {
        val all = org.json.JSONArray(text)
        List(all.length().coerceAtMost(MOST)) { i ->
            all.getJSONObject(i).let { o -> FilesPane(o.getString("place"), o.getString("folder")).apply { share = o.optDouble("share", 1.0).toFloat().coerceIn(0.05f, 1f); unsure = true } }
        }
    }.getOrDefault(emptyList())

    /** The panes fill the panel between them. */
    fun even() { val sum = panes.sumOf { it.share.toDouble() }.toFloat(); for (p in panes) p.share /= sum }

    private fun clear(first: FilesPane) {
        panes.clear(); panes.add(first)
        touched = null; allowed = null; held = null; ready = false
        places.clear(); own.clear(); ownDirs.clear(); looks.clear(); peeks.clear()
    }

    /** Opens another pane under [from]. It takes half of its room. */
    fun split(from: FilesPane, place: String, folder: String): FilesPane? {
        if (panes.size >= MOST) return null
        val made = FilesPane(place, folder, grows = true)
        from.share /= 2
        made.share = from.share
        panes.add(panes.indexOf(from) + 1, made)
        touched = made
        return made
    }

    const val MOST = 3
}

/** The place that shows the favourites from everywhere. */
private const val FAVOURITES = "*"

/** The phone's storage, before it's known where that is. */
private const val PHONE_SOON = "?"

/** A file's place among the [Favourites]. */
private fun placeOf(d: Dl) = if (com.zr.securify.web.PhoneFiles.isOne(d.id)) d.id else Favourites.DOWNLOADS + FolderPath.join(d.folder, d.name)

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
private const val PINNED = "Favourites"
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

/** Previews of files, kept while the app runs. */
object FileThumbs {
    private const val SMALL = "small"
    private const val BIG = "big"
    // A tile that's scrolled away before its turn drops out of the queue, so the ones on screen don't wait for it.
    private val light = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(4)
    // Whole pictures take a lot of memory while they're read, so only two at a time.
    private val heavy = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(2)

    val store = ThumbStore { native, key, size ->
        val big = key.endsWith("|$BIG")
        kotlinx.coroutines.withContext(if (big) heavy else light) { native.host.downloads.preview(key.split('|').dropLast(3).joinToString("|"), size, big)?.asImageBitmap() }
    }

    /** The file's id, then its size and time, so a file that changed gets a new picture. */
    internal fun keyOf(d: Map<String, Any?>, big: Boolean) = "${d.id}|${d.total}|${d.time}|${if (big) BIG else SMALL}"

    /** Width over height of the files seen so far, so a big preview has its room before it's loaded. */
    val shapes = mutableStateMapOf<String, Float>()
    internal fun shapeKey(d: Map<String, Any?>) = "${d.id}|${d.total}|${d.time}"

    /** Reads the shapes of the pictures in [list] ahead of scrolling, so nothing jumps when they come into view. */
    internal suspend fun measure(native: NativeBrowser, list: List<Map<String, Any?>>) {
        for (some in list.filter { it.status == "done" && it.mime.startsWith("image/") && shapeKey(it) !in shapes }.chunked(24)) {
            shapes.putAll(kotlinx.coroutines.withContext(light) { some.mapNotNull { d -> native.host.downloads.shape(d.id)?.let { shapeKey(d) to it } } })
        }
    }

    fun forget(id: String) = store.forget("$id|")

    /** The pictures for the front of a folder on the phone. Waits its turn, so a long list of folders doesn't keep the card busy. */
    internal suspend fun peek(native: NativeBrowser, folder: String) = kotlinx.coroutines.withContext(light) { native.host.downloads.peek(folder) }
}

/**
 * Downloaded and dropped files, as a grid or list of previews, sorted the
 * way the person picks. Hold a file to drag it into another app. The rest of
 * the phone's files show here in the same way, one folder at a time.
 */
@Composable
fun OverlayScope.DownloadsSheet(restore: Boolean = false, startArchive: Triple<String, String, String>? = null, phoneFirst: Boolean = false) {
    val app = LocalApp.current
    val model = app.model
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    // A panel opened afresh starts at the top, unless it was left with several panes; one that's come back to is as it was.
    remember { if (!restore) Kept.open(app, FilesPane(if (phoneFirst) PHONE_SOON else "").apply { archive = startArchive }, alone = startArchive != null) }
    LaunchedEffect(Unit) { snapshotFlow { Kept.panes.map { listOf(it.place, it.folder, it.share, it.leaving) } }.collectLatest { kotlinx.coroutines.delay(400); Kept.save(app) } }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Kept.save(app) } }
    val carry = remember { Carry { id -> Kept.panes.firstOrNull { it.id == id }?.address } }
    val lighter = remember { Lighter(app) }
    // Files that were dragged out of the panel and come back to it. Let go where they came from, nothing happens;
    // over another pane they go to its folder, as they do when they never left.
    androidx.compose.runtime.DisposableEffect(carry) {
        val take: (androidx.compose.ui.geometry.Offset) -> Unit = { at -> Kept.out?.let { (ids, from) -> carry.paneAt(at)?.takeIf { it != from }?.let { id -> Kept.panes.firstOrNull { it.id == id }?.take?.invoke(ids) } }; Kept.out = null }
        app.filesBack = take
        onDispose { if (app.filesBack === take) app.filesBack = null }
    }
    val dock = LocalDock.current
    val shelf = remember { FilesShelf(app) }
    // Seen as they come in, while this stays open beside the page.
    if (dock != null) LaunchedEffect(model.downloadsUnseen.size, Kept.panes.any { it.place.isEmpty() }) { if (Kept.panes.any { it.place.isEmpty() }) model.downloadsUnseen.clear() }
    LaunchedEffect(Unit) { FileThumbs.store.forgive() }
    // Coming back from the phone's settings, the answer there may have changed.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { val look = app.ui.launch { shelf.findPlaces(); shelf.refresh() }; onPauseOrDispose { look.cancel() } }
    LaunchedEffect(Unit) {
        shelf.readOwn()
        Kept.ready = true
        // Keep up with downloads that change while the sheet is open.
        snapshotFlow { model.downloadUpdates.toMap() }.collect { all ->
            var strange = false
            for ((id, e) in all) {
                val i = Kept.own.indexOfFirst { it.id == id }
                if (i >= 0) { if (Kept.own[i] != e) Kept.own[i] = Kept.own[i] + e } else Kept.own.add(0, e)
                if (e.folder.isNotEmpty() && e.folder !in Kept.ownDirs) strange = true
            }
            // Its folder was made for it.
            if (strange) shelf.readOwn()
        }
    }
    // Files that others put in the downloads folder, or took out of it.
    LaunchedEffect(Unit) { model.native.host.downloads.changes("").collect { shelf.readOwn() } }

    val inApp = LocalSidePanel.current
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.DisposableEffect(this) {
        val keys = FileKeys({ onTop && (dock == null || dock.hasBack) }) { k -> (Kept.touched ?: Kept.panes.firstOrNull())?.keys?.invoke(k) == true }
        app.keys.files = keys
        onDispose { if (app.keys.files === keys) app.keys.files = null }
    }
    // On a phone this is a window of its own, which hands its keys to whatever in it has them.
    if (!inApp) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().fillMaxHeight(panelShare(0.9f)).onGloballyPositioned { carry.pane = it.boundsInRoot() }
            .then(if (inApp) Modifier else Modifier.onPreviewKeyEvent { app.keys.onFileKey(it.nativeKeyEvent) }.focusRequester(focus).focusable()),
    ) {
        val high = maxHeight
        Column(Modifier.fillMaxSize()) {
            val all = Kept.panes.toList()
            all.forEachIndexed { i, pane ->
                androidx.compose.runtime.key(pane.id) {
                    LaunchedEffect(pane.leaving) {
                        pane.grown.animateTo(if (pane.leaving) 0f else 1f, Motion.move())
                        if (pane.leaving) shelf.gone(pane)
                    }
                    if (i > 0) PaneEdge(all[i - 1], pane, all, high)
                    // Grows out of the edge under the pane above it, which gives way at the same pace.
                    Box(Modifier.fillMaxWidth().weight((pane.share * pane.grown.value).coerceAtLeast(0.0001f)).clipToBounds()) {
                        // By how high it will be, so it doesn't change halfway while it grows.
                        val low = all.size > 1 && high * (pane.share / all.sumOf { it.share.toDouble() }.toFloat()) < 440.dp
                        PaneFiles(pane, shelf, carry, lighter, first = i == 0, alone = all.size == 1, low = low, close = { shelf.shut(pane) }, closeAll = { close() })
                    }
                }
            }
        }
        carry.what?.let { d ->
            Box(Modifier.graphicsLayer { translationX = carry.at.x - carry.pane.left - size.width / 2; translationY = carry.at.y - carry.pane.top - size.height * 0.8f }.size(76.dp)) {
                Surface(Modifier.padding(6.dp).fillMaxSize(), shape = RoundedCornerShape(18.dp), shadowElevation = 10.dp) {
                    if (d.isNotEmpty()) FileThumb(model.native, d)
                    else Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Folder, null, Modifier.size(34.dp), tint = cs.primary) }
                }
                if (carry.ids.size > 1) Box(Modifier.align(Alignment.TopEnd).size(26.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) {
                    Text("${carry.ids.size}", style = MaterialTheme.typography.labelMedium, color = cs.onPrimary)
                }
                // Wider than the tile it hangs under, so it's let out of it.
                lighter.text?.let {
                    Text(
                        it, Modifier.align(Alignment.BottomCenter).wrapContentWidth(unbounded = true).clip(CircleShape).background(App.colors.secondary).padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall, color = cs.surface, maxLines = 1, softWrap = false,
                    )
                }
            }
        }
    }
}

/** Reads what the panes show. */
private class FilesShelf(private val app: AppState) {
    private val model get() = app.model

    fun rootOf(place: String) = if (place.isEmpty()) Kept.root else if (place == FAVOURITES) "Favourites" else Kept.places.firstOrNull { it["path"] == place }?.get("name") as? String ?: com.zr.securify.web.PhoneFiles.MAIN
    fun foldersAt(place: String, folder: String): List<String> = if (place.isEmpty()) Kept.ownDirs else Kept.looks["$place|$folder"]?.folders.orEmpty()
    fun filesAt(place: String, folder: String): List<Dl> = if (place.isEmpty()) Kept.own else Kept.looks["$place|$folder"]?.files.orEmpty()

    /** What a folder address, as [FilesPane.address], is called. */
    fun nameOf(address: String): String {
        if (address.isEmpty()) return Kept.root
        val path = address.removePrefix(com.zr.securify.web.PhoneFiles.MARK)
        return Kept.places.firstOrNull { it["path"] == path }?.get("name") as? String ?: FolderPath.name(path)
    }

    suspend fun findPlaces() {
        val now = model.native.call("phonePlaces") as? Map<*, *>
        val found = (now?.get("places") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
        if (found != Kept.places.toList()) { Kept.places.clear(); Kept.places.addAll(found) }
        Kept.allowed = now?.get("allowed") == true
        // The card that was open may have been taken out.
        for (p in Kept.panes) if (p.place.isNotEmpty() && p.place != FAVOURITES && found.none { it["path"] == p.place }) { p.place = found.firstOrNull()?.get("path") as? String ?: ""; p.folder = "" }
        // A folder that was open the last time the app ran may be gone. The nearest one around it that's there opens then.
        if (Kept.allowed == true) for (p in Kept.panes.filter { it.unsure }) {
            p.unsure = false
            if (p.place.isEmpty() || p.place == FAVOURITES) continue
            val there = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { generateSequence(p.folder) { f -> f.takeIf { it.isNotEmpty() }?.let(FolderPath::parent) }.first { it.isEmpty() || java.io.File(p.place, it).isDirectory } }
            if (there != p.folder) p.folder = there
        }
    }

    private fun maps(l: Any?) = (l as? List<*>).orEmpty().mapNotNull { m -> (m as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } }

    /** The downloads folder. */
    suspend fun readOwn() {
        val list = model.native.call("downloads") as? List<*> ?: return
        val dirs = (model.native.call("downloadFolders") as? List<*>).orEmpty().filterIsInstance<String>()
        (model.native.call("downloadPlace") as? Map<*, *>)?.get("label")?.let { Kept.root = it as String }
        val now = maps(list)
        val had = model.downloadUpdates.keys.filter { id -> now.none { it.id == id } && model.downloadUpdates[id]?.status != "running" }
        // What moved goes by another id now, so news about the old one is over.
        had.forEach { model.downloadUpdates.remove(it) }
        // The same list again would only make every tile think it's new.
        if (Kept.own.toList() != now) { Kept.own.clear(); Kept.own.addAll(now) }
        if (Kept.ownDirs.toList() != dirs) { Kept.ownDirs.clear(); Kept.ownDirs.addAll(dirs) }
        for (p in Kept.panes) while (p.place.isEmpty() && p.folder.isNotEmpty() && p.folder !in dirs) p.folder = FolderPath.parent(p.folder)
    }

    /** The favourites that are still there, wherever they are. */
    private suspend fun readFavourites() {
        readOwn()
        val all = app.settings.favFiles
        val far = model.native.call("phoneFind", mapOf("ids" to all.filter { com.zr.securify.web.PhoneFiles.isOne(it) }.map { it.trimEnd('/') })) as? Map<*, *>
        val counts = maps(far?.get("folders")).associate { Favourites.folder(it.id) to it["count"] as? Int } +
            Kept.ownDirs.associate { d -> Favourites.folder(Favourites.DOWNLOADS + d) to Kept.own.count { it.status == "done" && FolderPath.isInside(it.folder, d) } }
        val files = (Kept.own.toList() + maps(far?.get("files"))).associateBy(::placeOf)
        put("$FAVOURITES|", FolderLook(all.mapNotNull { files[it] }, all.filter { it in counts }, counts, closed = false))
    }

    private fun put(key: String, look: FolderLook) { if (Kept.looks[key] != look) Kept.looks[key] = look }

    /** Reads what's in a folder of a place. */
    suspend fun read(place: String, folder: String) {
        if (place.isEmpty()) return readOwn()
        if (place == FAVOURITES) return readFavourites()
        if (Kept.allowed != true || place == PHONE_SOON) return
        val here = model.native.call("phoneLook", mapOf("folder" to fullIn(place, folder))) as? Map<*, *>
        val files = maps(here?.get("files")).map { it + ("folder" to folder) }
        val inside = (here?.get("folders") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().associate { FolderPath.join(folder, it["name"] as String) to it["count"] as? Int }
        put("$place|$folder", FolderLook(files, inside.keys.sortedWith(String.CASE_INSENSITIVE_ORDER), inside, closed = here == null))
    }

    /** Everything that shows in a pane, read again after something changed. */
    suspend fun refresh() { for ((place, folder) in Kept.panes.map { it.place to if (it.place.isEmpty()) "" else it.folder }.distinct()) read(place, folder) }

    /** The place and folder a favourite folder is in: a path of the downloads folder, or an address elsewhere. */
    fun whereIs(spot: String): Pair<String, String>? {
        if (!com.zr.securify.web.PhoneFiles.isOne(spot)) return "" to spot.removePrefix(Favourites.DOWNLOADS)
        val path = spot.removePrefix(com.zr.securify.web.PhoneFiles.MARK)
        return Kept.places.mapNotNull { it["path"] as? String }.filter { FolderPath.isInside(path, it) }.maxByOrNull { it.length }?.let { it to path.removePrefix(it).trimStart('/') }
    }

    /** Opens [folder] of [place] in a pane under [from]. */
    fun split(from: FilesPane, place: String, folder: String) {
        Kept.split(from, place, folder) ?: app.ui.toast("Three panes is the most")
    }

    /** Closes a pane, and gives its room to the ones that stay. */
    fun shut(pane: FilesPane) { if (Kept.panes.count { !it.leaving } > 1) pane.leaving = true }

    fun gone(pane: FilesPane) {
        if (Kept.panes.size < 2) return
        // Shared out as it was, so nothing moves when it's taken away.
        Kept.panes.remove(pane)
        if (Kept.touched === pane) Kept.touched = null
        Kept.even()
    }
}

/** Between two panes. Drag it to give one more room, or double tap for the same for each. */
@Composable
private fun PaneEdge(above: FilesPane, below: FilesPane, all: List<FilesPane>, high: androidx.compose.ui.unit.Dp) {
    var sizing by remember { mutableStateOf(false) }
    val grip by animateDpAsState(if (sizing) 72.dp else 44.dp, Motion.lively(), label = "grip")
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().height(16.dp * below.grown.value.coerceIn(0f, 1f)).background(cs.outlineVariant.copy(alpha = 0.35f)).resizeCursor(false)
            .pointerInput(all.size) { detectTapGestures(onDoubleTap = { val even = all.sumOf { it.share.toDouble() }.toFloat() / all.size; for (p in all) p.share = even }) }
            .pointerInput(above, below, all.size, high) {
                detectVerticalDragGestures(onDragStart = { sizing = true }, onDragEnd = { sizing = false }, onDragCancel = { sizing = false }) { change, dy ->
                    change.consume()
                    val sum = all.sumOf { it.share.toDouble() }.toFloat()
                    val both = above.share + below.share
                    val least = (LeastPane / high * sum).coerceAtMost(both / 2)
                    above.share = (above.share + dy / high.toPx() * sum).coerceIn(least, both - least)
                    below.share = both - above.share
                }
            }
            .semantics { contentDescription = "Drag to resize the panes" },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(grip.coerceAtLeast(0.dp), 5.dp).background(cs.outline.copy(alpha = if (sizing) 1f else 0.6f), CircleShape)) }
}

private val LeastPane = 96.dp

/** One pane: a folder's files, the inside of a zip, or a picture that's looked at right here. A [low] one keeps its room for the files. */
@Composable
private fun PaneFiles(pane: FilesPane, shelf: FilesShelf, carry: Carry, lighter: Lighter, first: Boolean, alone: Boolean, low: Boolean, close: () -> Unit, closeAll: () -> Unit) {
    val app = LocalApp.current
    val model = app.model
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    val own = Kept.own
    val looks = Kept.looks
    val places = Kept.places
    val allowed = Kept.allowed
    val held = Kept.held
    var kind by pane::kind
    var archive by pane::archive
    var place by pane::place
    var folder by pane::folder
    var page by pane::page
    var door by pane::door
    val picked = remember { mutableStateListOf<String>() }
    val folded = remember { mutableStateMapOf<String, Boolean>() }
    val phone = place.isNotEmpty()
    val dock = LocalDock.current
    fun rootOf(place: String) = shelf.rootOf(place)
    val root = rootOf(place)
    fun foldersAt(place: String, folder: String) = shelf.foldersAt(place, folder)
    fun filesAt(place: String, folder: String) = shelf.filesAt(place, folder)
    fun full(f: String) = fullIn(place, f)
    fun finishedAt(at: PaneStep) = filesAt(at.place, at.folder).filter { it.status != "running" && it.status != "paused" }
    /** A kind of file is looked for in the folders inside this one too. */
    fun hereAt(at: PaneStep) = finishedAt(at).let { all -> if (at.place == FAVOURITES) all else all.filter { FolderPath.isInside(it.folder, at.folder) } }
    fun ofKind(at: PaneStep, here: List<Dl>) = if (kind != Kind.ALL) here.filter { kindOf(it) == kind } else if (at.place == FAVOURITES) here else here.filter { it.folder == at.folder }
    val selecting = picked.isNotEmpty()
    // What is being done to several files, how many are done, and how many there are.
    var working by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
    suspend fun load() = shelf.refresh()
    /** Opens a folder, or another [to] place. One gone into starts at the top; one gone back to is where it was. */
    val going = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    fun pageOf(place: String, folder: String) = "$place|$folder".let { if (it == page) "$it'" else it }
    // [across] goes over to another place on the page that's open; [through] says it's a favourite that's opened.
    fun go(f: String, to: String = place, across: Boolean = false, through: Boolean = false) {
        going[0]?.cancel()
        going[0] = app.ui.launch {
            if (to == place && FolderPath.isInside(f, folder)) pane.spots.remove("$to|$f")
            if (across || through) pane.spots.remove("$to|$f")
            // Read before it's shown, so it never looks empty on the way in. A slow memory card doesn't hold it up for long.
            if (to.isNotEmpty() && "$to|$f" !in looks) kotlinx.coroutines.withTimeoutOrNull(250) { shelf.read(to, f) }
            picked.clear()
            if (to.isNotEmpty() || to != place) kind = Kind.ALL
            if (through) door = to to f else door?.let { (p, d) -> if (p != to || !FolderPath.isInside(f, d)) door = null }
            if (!across) page = pageOf(to, f)
            place = to; folder = f
        }
    }
    // Downloads are all known at once; anywhere else a folder is read when it's opened.
    LaunchedEffect(place, if (phone) folder else "", if (phone) allowed else null, if (place == FAVOURITES) s.favFiles else null) {
        if (place == PHONE_SOON || phone && allowed == null) return@LaunchedEffect
        shelf.read(place, folder)
        // From here on, files that come or go show by themselves.
        if (phone && place != FAVOURITES && allowed == true) model.native.host.downloads.changes(fullIn(place, folder)).collect { shelf.read(place, folder) }
    }

    suspend fun act(method: String, id: String, extra: Map<String, Any?> = emptyMap()) {
        runCatching { model.native.call(method, mapOf("id" to id) + extra) }
        if (method == "downloadDelete" || method == "downloadCancel") {
            FileThumbs.forget(id)
            Kept.own.removeAll { it.id == id }
            for ((key, l) in looks.toMap()) if (l.files.any { it.id == id }) looks[key] = l.copy(files = l.files.filter { it.id != id })
            model.downloadUpdates.remove(id)
        }
    }
    fun actLater(method: String, id: String) = app.ui.launch { act(method, id) }

    fun failed(what: String) = app.ui.notify(what, Icons.Rounded.ReportProblem, tone = NoticeTone.BAD)

    suspend fun sureDelete(ids: List<String>): Boolean {
        if (ids.isEmpty()) return false
        val dirs = ids.count { it.startsWith(DIR) }
        val what = if (dirs == 0) "files" else if (dirs == ids.size) "folders" else "files and folders"
        val sure = app.ui.confirm(
            if (ids.size == 1) "Delete this ${if (dirs == 1) "folder" else "file"}?" else "Delete ${ids.size} $what?",
            (if (dirs > 0) "With all that's in ${if (dirs == 1) "it" else "them"}. " else "") +
                if (phone) (if (ids.size == 1) "It can't be brought back" else "They can't be brought back") else "Also gone from $root",
            "Delete", danger = true,
        )
        if (!sure) return false
        picked.clear()
        // Each file leaves the list as it goes, with a bar showing how far along it is.
        working = Triple("Deleting", 0, ids.size)
        ids.forEachIndexed { i, id ->
            if (id.startsWith(DIR)) model.native.call("folderDelete", mapOf("folder" to full(id.removePrefix(DIR)))) else act("downloadDelete", id)
            working = Triple("Deleting", i + 1, ids.size)
        }
        kotlinx.coroutines.delay(250)
        working = null
        load()
        app.ui.notify(if (ids.size == 1) "Deleted" else "Deleted ${ids.size} $what", Icons.Outlined.DeleteOutline)
        return true
    }
    fun askDelete(ids: List<String>) = app.ui.launch { sureDelete(ids) }

    // Where a range picked with Shift starts.
    val anchor = remember { arrayOfNulls<String>(1) }
    fun toggle(id: String) { anchor[0] = id; if (id in picked) picked.remove(id) else picked.add(id) }

    /** Moves or copies one file or folder to a folder's address. Folders of the downloads folder start with [DIR]. */
    suspend fun put(id: String, there: String, copy: Boolean): Boolean {
        val ok = if (id.startsWith(DIR)) model.native.call("folderPut", mapOf("folder" to id.removePrefix(DIR), "to" to there, "copy" to copy))
            else model.native.call(if (copy) "downloadCopy" else "downloadMove", mapOf("id" to id, "folder" to there))
        if (ok == true && !copy) FileThumbs.forget(id)
        return ok == true
    }
    /** What was picked, as [put] and [Held] take it: a folder elsewhere on the phone goes by its address. */
    fun goods(ids: List<String>) = ids.map { if (it.startsWith(DIR) && phone) full(it.removePrefix(DIR)) else it }

    /** Moves files and folders to a folder, given by its address: it can be another pane's. */
    fun moveTo(ids: List<String>, there: String) = app.ui.launch {
        val all = goods(ids)
        var missed = 0
        if (all.size > 1) working = Triple("Moving", 0, all.size)
        all.forEachIndexed { i, id ->
            if (!put(id, there, copy = false)) missed++
            if (all.size > 1) working = Triple("Moving", i + 1, all.size)
        }
        working = null
        picked.clear()
        load()
        if (missed > 0) failed(if (missed == 1) "One couldn't be moved" else "$missed couldn't be moved")
        else app.ui.notify("Moved ${if (all.size > 1) "${all.size} " else ""}to ${shelf.nameOf(there)}", Icons.AutoMirrored.Rounded.DriveFileMove, tone = NoticeTone.GOOD)
    }
    fun moveToNew(ids: List<String>) = app.ui.launch { app.newDownloadFolder(folder, foldersAt(place, folder), ::full)?.let { moveTo(ids, full(it)) } }
    fun hold(ids: List<String>, copy: Boolean) { if (ids.isNotEmpty()) Kept.held = Held(goods(ids), copy); picked.clear() }
    fun putDown() = app.ui.launch {
        val h = Kept.held ?: return@launch
        Kept.held = null
        val to = full(folder)
        val name = FolderPath.name(folder).ifEmpty { root }
        val doing = if (h.copy) "Copying" else "Moving"
        var missed = 0
        working = Triple(doing, 0, h.ids.size)
        h.ids.forEachIndexed { i, id ->
            if (!put(id, to, h.copy)) missed++
            working = Triple(doing, i + 1, h.ids.size)
        }
        working = null
        load()
        if (missed > 0) failed(if (missed == 1) "One couldn't be ${if (h.copy) "copied" else "moved"}" else "$missed couldn't be ${if (h.copy) "copied" else "moved"}")
        else app.ui.notify("${if (h.copy) "Copied" else "Moved"} to $name", if (h.copy) Icons.Rounded.ContentCopy else Icons.AutoMirrored.Rounded.DriveFileMove, tone = NoticeTone.GOOD)
    }
    // The phone has too many folders for one list, so there you open the one you want.
    fun askMove(ids: List<String>) = if (phone) hold(ids, copy = false) else app.ui.launch {
        val going = ids.filter { it.startsWith(DIR) }.map { it.removePrefix(DIR) }
        app.pickDownloadFolder(root, foldersAt(place, folder).filter { f -> going.none { FolderPath.isInside(f, it) } }, folder)?.let { if (it != folder) moveTo(ids, full(it)) }
    }

    fun rename(d: Dl) = app.ui.launch {
        val typed = app.ui.prompt("Rename", d.name, icon = Icons.Rounded.DriveFileRenameOutline, blankOk = false)?.let(FolderPath::clean) ?: return@launch
        val name = FolderPath.withEnd(typed, d.name)
        if (model.native.call("downloadMove", mapOf("id" to d.id, "folder" to (if (com.zr.securify.web.PhoneFiles.isOne(d.id)) d.id.substringBeforeLast('/') else d.folder), "name" to name)) == true) { FileThumbs.forget(d.id); picked.clear(); load() } else failed("Couldn't rename this file")
    }
    fun newFolder() = app.ui.launch { if (app.newDownloadFolder(folder, foldersAt(place, folder), ::full) != null) load() }
    fun shiftFolder(from: String, to: String) = app.ui.launch {
        if (from == to) return@launch
        if (foldersAt(place, folder).any { it != from && it.equals(to, true) }) return@launch failed("There's a folder with that name already")
        val ok = model.native.call("folderMove", mapOf("folder" to full(from), "to" to full(to))) == true
        picked.clear()
        load()
        if (!ok) failed("Couldn't move everything in this folder")
    }
    fun renameFolder(f: String) = app.ui.launch {
        askName(app, "Rename folder", FolderPath.name(f), "Save")?.let(FolderPath::clean)?.let { shiftFolder(f, FolderPath.join(FolderPath.parent(f), it)) }
    }
    fun askMoveFolder(f: String) = if (phone) hold(listOf(DIR + f), copy = false) else app.ui.launch { app.pickDownloadFolder(root, foldersAt(place, folder), FolderPath.parent(f), except = f)?.let { shiftFolder(f, FolderPath.join(it, FolderPath.name(f))) } }
    fun deleteFolder(f: String) = app.ui.launch {
        val n = if (phone) looks["$place|$folder"]?.inside?.get(f) ?: 0 else own.count { FolderPath.isInside(it.folder, f) }
        if (!app.ui.confirm("Delete ${FolderPath.name(f)}?", if (n == 0) (if (phone) "With all that's in it" else "It's empty") else "With ${if (n == 1) (if (phone) "1 thing" else "1 file") else (if (phone) "$n things" else "$n files")} in it", "Delete", danger = true)) return@launch
        model.native.call("folderDelete", mapOf("folder" to full(f)))
        load()
    }

    // Beside the page this is part of the same window, so whatever opens can lie over it and it's still there after.
    val aside = LocalSidePanel.current
    fun open(d: Dl, shown: List<Dl>) {
        val media = shown.filter { it.status == "done" && it.isViewable && it.isThere }
        val i = media.indexOfFirst { it.id == d.id }
        when {
            i >= 0 && aside -> app.ui.launch {
                app.showDownloadViewer(media, i)
                load()
            }
            // Here the viewer would be under this sheet, so the sheet steps aside and comes back as it was.
            i >= 0 -> {
                closeAll()
                app.ui.launch {
                    app.showDownloadViewer(media, i)
                    app.openDownloads(restore = true)
                }
            }
            // Archives open right here in the panel.
            d.isArchive -> app.ui.launch {
                (model.native.call("downloadFile", mapOf("id" to d.id)) as? String)?.let { archive = Triple(d.id, d.name, it) } ?: failed("Couldn't open this file")
            }
            // Stays open, so Back from the choice of apps, or from the app itself, comes back here.
            else -> app.openDownload(d.id, d.name, d.mime)
        }
    }

    /** Shows a picture or video right here in this pane, with the others around it. */
    fun view(d: Dl, shown: List<Dl>) {
        val media = shown.filter { it.status == "done" && it.isViewable && it.isThere }
        val i = media.indexOfFirst { it.id == d.id }
        if (i >= 0) pane.viewing = Viewing(media, i)
    }

    fun edit(d: Dl) {
        if (aside) app.ui.launch { if (app.editFile(d) != null) load() }
        else { closeAll(); app.ui.launch { app.editFile(d); app.openDownloads(restore = true) } }
    }

    fun source(d: Dl) {
        val url = d["source"] as? String ?: return
        if (url.isBlank()) return
        if (dock == null) closeAll()
        model.newTab(url = url)
    }

    /** What the folder at [f] of [place] goes by, for its background. */
    fun backAt(place: String, f: String) = if (place == FAVOURITES) "$FAVOURITES/" else Favourites.folder(if (place.isEmpty()) Favourites.DOWNLOADS + f else fullIn(place, f))
    fun frame(make: suspend () -> com.zr.securify.data.FolderBack?) = app.ui.launch {
        val at = pane.key
        val got = make() ?: return@launch
        // Gone elsewhere while it was read: then it's for a folder that doesn't show.
        if (pane.key == at) { pane.framing?.let(app::forgetFolderBack); pane.viewing = null; pane.framing = got } else app.forgetFolderBack(got)
    }
    fun pickBack() = frame { app.pickFolderBack() }
    fun useAsBack(d: Dl) = frame { app.folderBackOf(app.backSource(d)).also { if (it == null) failed("Couldn't read this ${if (d.mime.startsWith("video/")) "video" else "picture"}") } }
    val back = pane.framing ?: s.folderBacks[backAt(place, folder)]
    fun backActs(): List<FolderAct> = if (phone && allowed != true) emptyList() else s.folderBacks[backAt(place, folder)].let { old ->
        if (old == null) listOf(FolderAct("Folder background", Icons.Rounded.Wallpaper) { pickBack() })
        else listOf(
            FolderAct("Adjust background", Icons.Rounded.Wallpaper) { pane.framing = old },
            FolderAct("Remove background", Icons.Outlined.HideImage) {
                val at = backAt(place, folder)
                // Only out of sight at first, so it can come back.
                s.update { folderBacks = folderBacks - at }
                var kept = false
                app.ui.notify("Background removed", Icons.Outlined.HideImage, listOf("Undo" to { kept = true; s.update { folderBacks = folderBacks + (at to old) } }))
                app.ui.launch { kotlinx.coroutines.delay(8000); if (!kept) app.forgetFolderBack(old) }
            },
        )
    }
    fun whereOf(d: Dl) = folderOf(d)
    fun folderAsked(f: String): FolderAsked {
        val where = FolderPath.parent(full(f).removePrefix(com.zr.securify.web.PhoneFiles.MARK)).let { if (phone) it else FolderPath.join(Kept.root, it) }
        if (phone) return FolderAsked(FolderPath.name(f).ifEmpty { root }, where, full(f))
        val within = own.filter { it.status == "done" && FolderPath.isInside(it.folder, f) }
        return FolderAsked(FolderPath.name(f).ifEmpty { root }, where, null, com.zr.securify.data.FileWork.Load(within.sumOf { it.total }, within.size, Kept.ownDirs.count { it != f && FolderPath.isInside(it, f) }))
    }
    /** Looks for pictures that are in folder [f] more than once. What's ticked there is deleted as always. */
    fun findCopies(f: String) {
        val address = full(f)
        app.findCopies(
            FolderPath.name(f).ifEmpty { root },
            load = { deep ->
                if (phone) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { model.native.host.downloads.pictures(address, deep) }
                else own.filter { it.status == "done" && it.isThere && it.mime.startsWith("image/") && (it.folder == f || deep && FolderPath.isInside(it.folder, f)) }
            },
            starred = { placeOf(it) in s.favFiles },
            where = { d -> folderOf(d).trimEnd('/').substringAfterLast('/') },
            view = { list, i -> app.showDownloadViewer(list, i) },
            remove = { sureDelete(it) },
        )
    }
    fun copiesAct(f: String) = FolderAct("Find duplicate pictures", Icons.Rounded.Difference) { findCopies(f) }
    fun properties(ids: List<String>) {
        val files = filesAt(place, folder).filter { it.id in ids }
        val dirs = ids.filter { it.startsWith(DIR) }.map { it.removePrefix(DIR) }
        if (dirs.isEmpty() && files.size == 1) app.showProperties(files[0], whereOf(files[0])) else if (files.isNotEmpty() || dirs.isNotEmpty()) app.showProperties(dirs.map(::folderAsked), files)
    }
    pane.take = { ids -> if (place != FAVOURITES) moveTo(ids, full(folder)) }
    // The folders here are added up while they show, one after the other.
    val loads = s.folderSizes && phone && place != FAVOURITES && allowed == true
    if (loads) looks[pane.key]?.let { look -> LaunchedEffect(pane.key, look.inside) { FolderLoads.look(model.native, look.folders.map { full(it) }) } }

    val sort = if (sorts.containsKey(s.downloadSort)) s.downloadSort else "newest"
    val grid = s.downloadGrid
    val pinch = rememberPinchGrid("downloads", !grid, 150.dp, min = 1, max = 8, onList = { l -> s.update { downloadGrid = !l } })
    val single = pinch.single
    val dragView = androidx.compose.ui.platform.LocalView.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val step = PaneStep(place, folder, archive, page, pane.viewing)
    val (backPlace, backFolder) = if (door == place to folder) FAVOURITES to "" else place to FolderPath.parent(folder)
    // Going into a folder or a zip slides it in over the list, and back is the same the other way, under the finger if it's swiped.
    // With several panes, Back is for the one that was touched last, as long as it has somewhere to go.
    val mine = alone || Kept.touched === pane || Kept.touched?.deep != true
    fun up() { if (pane.viewing != null) pane.viewing = null else if (archive != null) archive = null else if (folder.isNotEmpty()) go(backFolder, backPlace) }
    val steps = rememberSteps(
        step,
        if (pane.viewing != null) step.copy(viewing = null) else if (archive != null) step.copy(archive = null)
        else if (folder.isNotEmpty()) PaneStep(backPlace, backFolder, null, pageOf(backPlace, backFolder)) else null,
        mine,
    ) { up() }
    // After the steps, so it gets the first say.
    androidx.activity.compose.BackHandler(pane.framing != null && mine && dockHasBack()) { pane.framing?.let(app::forgetFolderBack); pane.framing = null }
    androidx.activity.compose.BackHandler(archive == null && pane.viewing == null && selecting && mine && dockHasBack()) { picked.clear() }

    // What shows on the page that's open, for the keys and for picking a range: folders first, as they stand.
    val shownNow = remember { arrayOf<Pair<List<String>, List<Dl>>>(emptyList<String>() to emptyList()) }
    val canPut = !phone || allowed == true && place != FAVOURITES && looks[pane.key]?.closed != true
    val busyNow by androidx.compose.runtime.rememberUpdatedState(working != null)
    pane.keys = keys@{ k ->
        if (k == FileKey.STOP) {
            if (pane.framing != null) { pane.framing?.let(app::forgetFolderBack); pane.framing = null } else if (pane.viewing != null) pane.viewing = null else if (picked.isNotEmpty()) picked.clear() else if (Kept.held != null) Kept.held = null else return@keys false
            return@keys true
        }
        if (k == FileKey.UP && pane.framing == null) { val any = pane.deep; up(); return@keys any }
        if (pane.viewing != null || archive != null || pane.framing != null) return@keys false
        val (dirs, files) = shownNow[0]
        val one = picked.singleOrNull()
        val file = files.firstOrNull { it.id == one }
        when (k) {
            FileKey.ALL -> { picked.clear(); if (place != FAVOURITES) picked.addAll(dirs.map { DIR + it }); picked.addAll(files.map { it.id }) }
            FileKey.DELETE -> if (!busyNow) askDelete(picked.toList())
            FileKey.COPY -> hold(picked.toList(), copy = true)
            FileKey.CUT -> hold(picked.toList(), copy = false)
            FileKey.PASTE -> if (canPut && Kept.held != null) putDown()
            FileKey.RENAME -> if (file != null) rename(file) else if (one?.startsWith(DIR) == true) renameFolder(one.removePrefix(DIR))
            FileKey.OPEN -> { if (file != null) { picked.clear(); open(file, files) } else if (one?.startsWith(DIR) == true) { picked.clear(); go(one.removePrefix(DIR)) } else return@keys false }
            FileKey.NEW_FOLDER -> if (canPut) newFolder()
            FileKey.REFRESH -> app.ui.launch { shelf.refresh() }
            else -> return@keys false
        }
        true
    }
    androidx.compose.runtime.DisposableEffect(pane) { onDispose { pane.keys = null; pane.take = null } }

    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val chipText = MaterialTheme.typography.labelLarge
    val density = androidx.compose.ui.platform.LocalDensity.current
    val chipNames = listOf("Downloads", "Favourites") + places.map { it["name"] as? String ?: "" }
    // What the chips take with the longest name spelled out, so it's the same whichever is picked.
    val chipsWide = remember(chipNames, chipText, density) { with(density) { chipNames.maxOf { measure.measure(it, chipText, maxLines = 1).size.width }.toDp() } + 8.dp + 56.dp * chipNames.size - 8.dp }
    val room = remember { MenuSpot() }
    val held2 = held
    val aimed = carry.on && carry.over == Carry.Spot(pane.id, Carry.HERE)
    val ring by animateFloatAsState(if (aimed) 1f else 0f, tween(140), label = "aimed")
    androidx.compose.runtime.DisposableEffect(pane) { onDispose { carry.area(pane.id, null) } }
    // Ctrl and Shift, as they were when a click began.
    val mods = remember { BooleanArray(2) }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().onGloballyPositioned { carry.area(pane.id, it.boundsInRoot()) }
            .pointerInput(pane) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (e.type != androidx.compose.ui.input.pointer.PointerEventType.Press) continue
                        Kept.touched = pane
                        mods[0] = e.keyboardModifiers.isCtrlPressed || e.keyboardModifiers.isMetaPressed
                        mods[1] = e.keyboardModifiers.isShiftPressed
                    }
                }
            }
            .rightMenu(room, under = true),
    ) {
    // How much of it can be shown: small panes leave out what isn't needed to find a file.
    val tiny = maxWidth < 280.dp
    // The buttons for what's picked leave no room for a picture beside how many there are.
    val tight = maxWidth < 440.dp
    val side = if (tiny) 8.dp else 16.dp
    val gap = if (tiny) 8.dp else 12.dp
    val small = grid && (maxWidth - side * 2 + gap) / pinch.columns - gap < 104.dp
    val narrow = maxWidth - 32.dp - (if (!isTablet()) 0.dp else if (dock != null) 96.dp else 48.dp) < chipsWide
    // What's above the files stays where it is, while they scroll and while a folder opens or closes. In a low pane, or on
    // a phone held sideways, only the name and the buttons do, or there would be no room for the files.
    val flows = low || maxHeight < 400.dp
    val favourites = place == FAVOURITES
    val folders = foldersAt(place, folder)
    val finished = finishedAt(step)
    val shown = ofKind(step, hereAt(step))
    val closed = phone && looks[pane.key]?.closed == true
    // Inside a folder of a low pane only its name and a way back show, not where it is or what kinds there are.
    val bare = low && folder.isNotEmpty()

    /** For everything that's picked, when one of several is right clicked. */
    fun groupActs() = buildList {
        val ids = picked.toList()
        add(FolderAct("Move ${ids.size}", Icons.AutoMirrored.Rounded.DriveFileMove) { askMove(ids) })
        add(FolderAct("Copy ${ids.size}", Icons.Rounded.ContentCopy) { hold(ids, copy = true) })
        add(FolderAct("Properties", Icons.Outlined.Info) { properties(ids) })
        add(FolderAct("Delete ${ids.size}", Icons.Outlined.DeleteOutline) { askDelete(ids) })
        add(FolderAct("Stop picking", Icons.Rounded.Close) { picked.clear() })
    }
    /** What the whole folder's menu holds. With [buttons] beside it, what those do isn't said twice. */
    fun viewActs(buttons: Boolean = false): List<FolderAct> = buildList {
        if (canPut && !buttons) add(FolderAct("New folder", Icons.Rounded.CreateNewFolder) { newFolder() })
        if (canPut && held2 != null) add(FolderAct(if (held2.copy) "Copy ${held2.ids.size} here" else "Move ${held2.ids.size} here", if (held2.copy) Icons.Rounded.ContentCopy else Icons.AutoMirrored.Rounded.DriveFileMove) { putDown() })
        if (!buttons && (finished.isNotEmpty() || folders.isNotEmpty())) add(FolderAct(if (!grid) "Show as grid" else if (single) "Show as list" else "Show one by one", if (!grid) Icons.Rounded.GridView else if (single) Icons.Rounded.ViewList else Icons.Rounded.ViewAgenda) { pinch.next() })
        if (shown.isNotEmpty()) add(FolderAct("Pick all", Icons.Rounded.SelectAll) { pane.keys?.invoke(FileKey.ALL) })
        if (!phone && shown.isNotEmpty()) add(FolderAct("Delete all here", Icons.Rounded.DeleteSweep) { askDelete(shown.map { it.id }) })
        if (Kept.panes.size < Kept.MOST) add(FolderAct("Split below", Icons.Rounded.HorizontalSplit) { shelf.split(pane, pane.place, pane.folder) })
        addAll(backActs())
        if (!favourites && (!phone || allowed == true)) { add(copiesAct(folder)); add(FolderAct("Properties", Icons.Outlined.Info) { app.showProperties(listOf(folderAsked(folder)), emptyList()) }) }
        if (!alone) add(FolderAct("Close this pane", Icons.Rounded.Close) { close() })
    }

    /** The panel's or the folder's name, and what's in it. It goes along with the files on a step, also under the finger. */
    @Composable
    fun Words() = Column(Modifier.fillMaxWidth()) {
        val named = { at: PaneStep -> if (!alone && at.folder.isNotEmpty()) FolderPath.name(at.folder) else if (at.place == FAVOURITES) "Favourites" else if (at.place.isNotEmpty()) "Files" else "Downloads" }
        steps.AnimatedContent(Modifier.fillMaxWidth(), transitionSpec = { if (named(initialState) == named(targetState)) Motion.still else Motion.slip(targetState.depth - initialState.depth) }, contentKey = { named(it) }) { at -> HeaderName(named(at), narrow || !alone) }
        steps.AnimatedContent(Modifier.fillMaxWidth(), transitionSpec = { if (initialState.key == targetState.key) Motion.still else Motion.slip(targetState.depth - initialState.depth) }, contentKey = { it.key }) { at ->
            // Under a folder's name, what's in that folder.
            val all = if (!alone && at.folder.isNotEmpty()) hereAt(at) else finishedAt(at)
            val own = com.zr.securify.data.FileWork.Load(all.sumOf { if (it.status == "done") it.total else 0L }, all.size, 0)
            // On the phone only the files right here are known, until the folders are added up too.
            val dirs = if (loads && at.place == place) foldersAt(at.place, at.folder).map { FolderLoads.known[fullIn(at.place, it)] } else emptyList()
            val sum = dirs.filterNotNull().fold(own) { a, b -> a + b }
            if (sum.files > 0) HeaderDetail(if (tiny) "${sum.files}" else "${"%,d".format(sum.files)} ${if (sum.files == 1) "file" else "files"} · ${fileSize(sum.size)}${if (null in dirs) " so far" else ""}")
        }
    }

    @Composable
    fun Top() = Row(verticalAlignment = Alignment.CenterVertically) {
        if (bare && !selecting) IconButton({ go(backFolder, backPlace) }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Up one folder") }
        PanelHeader(
            if (selecting) Icons.Rounded.Check else if (favourites) Icons.Rounded.Star else if (phone) Icons.Rounded.Folder else Icons.Rounded.Download,
            if (selecting) "${picked.size} picked" else "", if (selecting) fileSize(finished.filter { it.id in picked }.sumOf { it.total }).takeIf { picked.any { p -> !p.startsWith(DIR) } } else null,
            Modifier.weight(1f).padding(start = 4.dp), face = place, plain = narrow || !alone || selecting && tight, words = if (selecting) null else ({ Words() }),
        ) {
            if (selecting && tiny) {
                IconButton({ picked.clear() }) { Icon(Icons.Rounded.Close, "Stop picking") }
                ActsButton(groupActs().dropLast(1) + FolderAct("Pick all", Icons.Rounded.SelectAll) { pane.keys?.invoke(FileKey.ALL) })
            } else if (selecting) {
                IconButton({
                    val all = shown.map { it.id }
                    if (picked.containsAll(all)) picked.clear() else { picked.clear(); picked.addAll(all) }
                }) { Icon(Icons.Rounded.SelectAll, "Pick all") }
                IconButton({ askMove(picked.toList()) }) { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, "Move picked") }
                IconButton({ hold(picked.toList(), copy = true) }) { Icon(Icons.Rounded.ContentCopy, "Copy picked") }
                IconButton({ askDelete(picked.toList()) }, enabled = working == null) { Icon(Icons.Outlined.DeleteOutline, "Delete picked", tint = cs.error) }
                IconButton({ picked.clear() }) { Icon(Icons.Rounded.Close, "Stop picking") }
            } else {
                if (!tiny) {
                    if (!phone || allowed == true && !closed && !favourites) IconButton({ newFolder() }) { Icon(Icons.Rounded.CreateNewFolder, "New folder") }
                    // These stay in a folder with no files too, or the ones beside them would jump on the way in and out.
                    SortButton(sort) { s.update { downloadSort = it } }
                    if (alone) IconButton({ pinch.next() }) {
                        Icon(
                            if (!grid) Icons.Rounded.GridView else if (single) Icons.Rounded.ViewList else Icons.Rounded.ViewAgenda,
                            if (!grid) "Show as grid" else if (single) "Show as list" else "Show one by one",
                        )
                    }
                }
                if (tiny || !alone) ActsButton(
                    viewActs() + (if (!tiny || finished.isEmpty()) emptyList() else sorts.filterKeys { it != sort }.map { (k, v) -> FolderAct(v.first, v.second) { s.update { downloadSort = k } } }) +
                        (if (!tiny && !bare || dock == null || !first) emptyList() else listOf(FolderAct("Unpin", Icons.Rounded.PushPin) { app.dock.pin(false) })),
                )
                else ActsButton(viewActs(buttons = true), "More for this folder")
                if (!alone && !first) IconButton({ close() }) { Icon(Icons.Rounded.Close, "Close this pane") }
                else if ((tiny || bare) && dock != null) IconButton({ closeAll() }) { Icon(Icons.Rounded.Close, "Close", tint = cs.onSurfaceVariant) }
            }
        }
    }

    @Composable
    fun Places() = Row(verticalAlignment = Alignment.CenterVertically) {
        @Composable
        fun Place(icon: ImageVector, name: String, to: String) {
            val spot = remember { MenuSpot() }
            Box(Modifier.rightMenu(spot)) {
                FilterPill(icon, name, null, place == to, !narrow) { if (place != to) go("", to, across = true) }
                SpotMenu(spot) { Acts(listOf(FolderAct("Open", icon) { if (pane.place != to || pane.folder.isNotEmpty()) go("", to, across = true) }, FolderAct("Open below", Icons.Rounded.HorizontalSplit) { shelf.split(pane, to, "") })) { spot.close() } }
            }
        }
        LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
            item(key = "") { Place(Icons.Rounded.Download, "Downloads", "") }
            for (p in places) item(key = p["path"] as String) { Place(if (p["card"] == true) Icons.Rounded.SdCard else Icons.Rounded.Smartphone, p["name"] as? String ?: "", p["path"] as String) }
            item(key = FAVOURITES) { Place(Icons.Rounded.Star, "Favourites", FAVOURITES) }
        }
        if (isTablet() && first && !tiny) {
            val pinned = dock != null
            IconButton({ if (!pinned) closeAll(); app.dock.pin(!pinned) }) {
                Icon(if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, if (pinned) "Unpin" else "Pin beside the page", tint = if (pinned) cs.primary else cs.onSurfaceVariant)
            }
            if (pinned) IconButton({ closeAll() }) { Icon(Icons.Rounded.Close, "Close", tint = cs.onSurfaceVariant) }
        }
    }

    @Composable
    fun Crumbs(at: PaneStep) {
        if (at.place.isEmpty() || allowed == true && at.place != FAVOURITES) FolderCrumbs(rootOf(at.place), at.folder, { go(it) }, if (at.place.isNotEmpty() || tiny) null else ({ app.ui.launch { if (app.changeDownloadPlace()) load() } }))
    }

    /** The files of one folder. During a step two of them show. */
    @Composable
    fun androidx.compose.animation.AnimatedVisibilityScope.Files(at: PaneStep) {
        // This page's own, not where the panel is by now.
        val place = at.place
        val folder = at.folder
        val phone = place.isNotEmpty()
        val favourites = place == FAVOURITES
        val root = rootOf(place)
        val look = if (phone) looks[at.key] else null
        val known = if (phone) look != null || allowed == false && !favourites else Kept.ready
        val closed = look?.closed == true
        val folders = foldersAt(place, folder)
        val items = filesAt(place, folder)
        val running = items.filter { it.status == "running" || it.status == "paused" }
        val here = hereAt(at)
        // A camera folder can hold thousands, too many to sort again each time one is picked.
        val shown = remember(here, kind, folder, sort) { sorted(ofKind(at, here), sort) }
        // Favourites have a group of their own at the top. Among the favourites themselves it would hold everything.
        val groups = remember(shown, s.favFiles, favourites) { shown.groupBy { if (!favourites && placeOf(it) in s.favFiles) PINNED else groupOf(it.time) } }
        val order = listOf(PINNED) + if (sort == "oldest") groupNames.reversed() else groupNames
        val dirs = (if (kind != Kind.ALL) emptyList() else if (favourites) folders else FolderPath.inside(folder, folders)).let { all ->
            // The ones that are favourites come first, like the files do.
            val up = if (favourites || s.favFiles.isEmpty()) all else all.sortedByDescending { Favourites.folder(if (phone) fullIn(place, it) else Favourites.DOWNLOADS + it) in s.favFiles }
            if (sort != "largest" && sort != "smallest") return@let up
            // By size once every one of them is known. Before that they'd keep changing places.
            val sizes = all.associateWith { f -> if (phone) FolderLoads.known[fullIn(place, f)]?.size.takeIf { loads } else items.sumOf { if (it.status == "done" && FolderPath.isInside(it.folder, f)) it.total else 0L } }
            if (null in sizes.values) up else if (sort == "largest") all.sortedByDescending { sizes[it] } else all.sortedBy { sizes[it] }
        }
        if (at.key == pane.key) androidx.compose.runtime.SideEffect { shownNow[0] = dirs to order.filter { folded[it] != true }.flatMap { groups[it].orEmpty() } }
        val counts = Kind.entries.associateWith { k -> if (k == Kind.ALL) here.size else here.count { kindOf(it) == k } }
        LaunchedEffect(single, shown) { if (single) FileThumbs.measure(model.native, shown) }

        /** A click with Ctrl picks one more, and with Shift all from the last one picked. False when it's a plain click. */
        fun pickClick(id: String): Boolean {
            if (mods[1] && anchor[0] != null) {
                val all = (if (favourites) emptyList() else dirs.map { DIR + it }) + shownNow[0].second.map { it.id }
                val a = all.indexOf(anchor[0])
                val b = all.indexOf(id)
                if (a >= 0 && b >= 0) { for (i in minOf(a, b)..maxOf(a, b)) if (all[i] !in picked) picked.add(all[i]); return true }
            }
            if (!mods[0] && !mods[1]) return false
            toggle(id)
            return true
        }
        // Drawn with the mouse from an empty spot. What it touches joins what was picked already.
        val box = remember(at.page) { PickBox() }
        val boxed = remember(at.page) { arrayOf<List<String>>(emptyList()) }
        /**
         * Lets a file, or a folder as [DIR] and its path, be carried to another folder or pane. All that's picked
         * goes along when it's one of them. Files can go on to a page or another app; folders stay in the panel.
         */
        fun Modifier.carried(id: String, what: Dl, on: Boolean) = onGloballyPositioned { if (!id.startsWith(DIR) || !favourites) box.place(id, it) }.graphicsLayer { alpha = if (carry.from == pane.id && id in carry.ids) 0.4f else 1f }.pickUp(
            on && working == null,
            start = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                val ids = if (id in picked) picked.toList() else listOf(id)
                carry.begin(ids, what, pane.id, ids.filter { it.startsWith(DIR) }.map { full(it.removePrefix(DIR)) })
                lighter.begin(items.filter { it.id in ids })
            },
            move = { at ->
                val files = if (carry.pane.contains(at)) emptyList() else carry.ids.toSet().let { ids -> items.filter { it.id in ids } }
                if (files.isEmpty()) {
                    if (carry.move(at)) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    true
                } else {
                    // Out of the panel, it's for a page or another app. Picked up from this panel's own window,
                    // which has the touch; then the panel slides away from what's behind it.
                    val stay = carry.ids.size - files.size
                    carry.end()
                    // The one under the finger goes on top.
                    if (startFileDrag(dragView, app, files.sortedByDescending { it.id == id }, lighter)) {
                        Kept.out = files.map { it.id } to pane.id
                        if (stay > 0) app.ui.toast(if (stay == 1) "The folder stays here" else "The folders stay here")
                        if (dock == null) app.ui.launch { kotlinx.coroutines.delay(150); closeAll() }
                    } else failed(if (files.size == 1) "Couldn't pick up this file" else "Couldn't pick up these files")
                    false
                }
            },
            end = { dropped ->
                val spot = carry.over
                val ids = carry.ids
                val outside = !carry.pane.contains(carry.at)
                carry.end()
                lighter.stop()
                // Dropped on the empty part of another pane, it goes to the folder that's open there.
                val to = if (spot?.to == Carry.HERE) Kept.panes.firstOrNull { it.id == spot.pane }?.address else spot?.to
                if (dropped && outside) app.ui.toast("Folders can't be dragged out, but files can")
                else if (dropped && to == Carry.NEW) moveToNew(ids) else if (dropped && to != null && to != full(folder)) moveTo(ids, to)
            },
        )
        val early = remember(at.page) { !known }
        val gridState = remember(at.page) { (pane.spots[at.key] ?: (0 to 0)).let { (i, o) -> androidx.compose.foundation.lazy.grid.LazyGridState(i, o) } }
        LaunchedEffect(gridState, known, at.key) {
            if (!known) return@LaunchedEffect
            // Its place in the list means nothing until there is a list.
            if (early) pane.spots[at.key]?.let { (i, o) -> gridState.scrollToItem(i, o) }
            snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }.collect { pane.spots[at.key] = it }
        }
        // Shows that there's more of the list above it.
        val edge by animateFloatAsState(if (gridState.canScrollBackward) 1f else 0f, tween(160), label = "edge")
        LazyVerticalGrid(
            pinch.cells(150.dp),
            stepCard(ThemeArea.DOWNLOADS).fillMaxSize().drawWithContent {
                drawContent()
                if (edge > 0f) drawRect(cs.outlineVariant.copy(alpha = edge), size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
            }.pinchGrid(pinch).pickBox(box, gridState, { boxed[0] = picked.toList() }) { now ->
                val was = boxed[0]
                picked.removeAll { it !in now && it !in was }
                picked.addAll(now.filter { it !in picked })
            },
            state = gridState,
            userScrollEnabled = !pinch.pinching && !carry.on,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = side, end = side, top = 4.dp, bottom = if (held != null) 104.dp else 24.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(if (grid) gap else 4.dp),
        ) {
            if (flows && !(low && folder.isNotEmpty())) item(key = "places", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.animateItem()) { Places() } }
            if (flows && !low) item(key = "crumbs", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.animateItem()) { Crumbs(at) } }
            items(running, key = { "r" + it.id }, span = { GridItemSpan(maxLineSpan) }) { d ->
                Box(Modifier.animateItem(fadeInSpec = tween(300), placementSpec = Motion.move())) {
                    RunningCard(
                        d, tiny,
                        onPause = { actLater("downloadPause", d.id) },
                        onResume = { actLater("downloadResume", d.id) },
                        onCancel = { actLater("downloadCancel", d.id) },
                        onSource = if ((d["source"] as? String).isNullOrBlank()) null else ({ source(d) }),
                    )
                }
            }
            // One kind of file needs no filter.
            if (counts.count { it.key != Kind.ALL && it.value > 0 } > 1 && (!low || kind != Kind.ALL)) {
                item(key = "kinds", span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(Modifier.animateItem(), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
                        for (k in Kind.entries) {
                            if (k == Kind.ALL || counts[k]!! > 0) item(key = k.name) { FilterPill(k.icon, k.label, counts[k], kind == k) { kind = k } }
                        }
                    }
                }
            }
            // In a list each takes the whole width, like the files do.
            items(dirs, key = { "folder-$it" }) { f ->
                // Where it is: a favourite one can be in Downloads or on the phone.
                val spot = if (favourites) f.trimEnd('/') else if (phone) fullIn(place, f) else Favourites.DOWNLOADS + f
                val far = com.zr.securify.web.PhoneFiles.isOne(spot)
                val star = Favourites.folder(spot)
                val within = if (far) emptyList() else own.filter { it.status == "done" && FolderPath.isInside(it.folder, spot.removePrefix(Favourites.DOWNLOADS)) }
                if (far) LaunchedEffect(spot, look) { Kept.peeks[spot] = FileThumbs.peek(model.native, spot) }
                val front = if (far) Kept.peeks[spot].orEmpty() else remember(within) { within.filter { it.isViewable }.sortedByDescending { it.time }.take(4) }
                val target = if (favourites) null else Carry.Spot(pane.id, full(f))
                androidx.compose.runtime.DisposableEffect(target) { onDispose { target?.let { carry.place(it, null, false) } } }
                val starred = star in s.favFiles
                val acts = buildList {
                    add(FolderAct(if (starred) "Not a favourite" else "Favourite", if (starred) Icons.Rounded.Star else Icons.Rounded.StarOutline) { s.update { favFiles = Favourites.toggle(favFiles, star) } })
                    // Among the favourites a folder is only looked at. The rest is done where it is.
                    if (Kept.panes.size < Kept.MOST) add(FolderAct("Open below", Icons.Rounded.HorizontalSplit) {
                        if (!favourites) shelf.split(pane, place, f) else shelf.whereIs(spot)?.let { (p, inside) -> shelf.split(pane, p, inside) }
                    })
                    if (favourites) return@buildList
                    add(FolderAct("Rename", Icons.Rounded.DriveFileRenameOutline) { renameFolder(f) })
                    add(FolderAct("Move", Icons.AutoMirrored.Rounded.DriveFileMove) { askMoveFolder(f) })
                    add(FolderAct("Copy", Icons.Rounded.ContentCopy) { hold(listOf(DIR + f), copy = true) })
                    add(FolderAct("Pick", Icons.Rounded.CheckCircleOutline) { toggle(DIR + f) })
                    add(copiesAct(f))
                    add(FolderAct("Properties", Icons.Outlined.Info) { properties(listOf(DIR + f)) })
                    add(FolderAct("Delete", Icons.Outlined.DeleteOutline) { deleteFolder(f) })
                }
                // Among the favourites a folder is only looked at.
                Box(Modifier.animateItem().carried(DIR + f, emptyMap(), !favourites)) {
                    FolderTile(
                        FolderPath.name(spot).removePrefix(Favourites.DOWNLOADS),
                        if (far) look?.inside?.get(f).let { n ->
                            val load = if (loads) FolderLoads.known[spot] else null
                            if (n == null) "Closed by Android" else if (n == 0) "Empty" else (if (n == 1) "1 inside" else "$n inside") + if (load != null) " · ${fileSize(load.size)}" else ""
                        } else if (within.isEmpty()) "Empty" else "${within.size} · ${fileSize(within.sumOf { it.total })}",
                        grid, single, if (grid) small else tiny, low, carry.on && target != null && carry.over == target, DIR + f in picked, starred, front, model.native,
                        onOpen = {
                            if (!favourites && pickClick(DIR + f)) Unit
                            else if (!favourites && selecting) toggle(DIR + f)
                            else if (!favourites) go(f)
                            else shelf.whereIs(spot)?.let { (p, inside) -> go(inside, p, through = true) }
                        },
                        onWhere = { target?.let { t -> carry.place(t, it, false) } },
                        acts = if (DIR + f in picked && picked.size > 1) groupActs() else acts, carried = carry.from == pane.id && DIR + f in carry.ids,
                    )
                }
            }
            if (shown.isEmpty() && dirs.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    if (phone && allowed == false && !favourites) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(Icons.Rounded.FolderOpen, "See all files on this phone", "Turn on access for secur-ify, then come back")
                        androidx.compose.material3.Button({ app.ui.launch { if (model.native.call("phoneAllow") != true) failed("Couldn't open the phone's settings") } }) { Text("Allow") }
                    }
                    else if (closed) EmptyState(Icons.Rounded.Lock, "Android keeps this folder closed")
                    else if (!known) Reading()
                    else if (favourites) EmptyState(Icons.Rounded.StarOutline, "No favourites yet", "Star a file or folder in its menu")
                    else if (running.isEmpty()) EmptyState(if (folder.isEmpty() && !phone) Icons.Outlined.DownloadForOffline else Icons.Rounded.FolderOpen, if (folder.isEmpty() && !phone) "No downloads yet" else "Nothing in here yet")
                }
            } else {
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
                            androidx.compose.animation.AnimatedVisibility(selecting, enter = fadeIn() + androidx.compose.animation.expandHorizontally(Motion.move(), clip = false), exit = fadeOut() + androidx.compose.animation.shrinkHorizontally(Motion.move(), clip = false)) {
                                GroupTick(g, list.count { it.id in picked }, list.size) { all ->
                                    if (all) picked.addAll(list.map { it.id }.filter { it !in picked }) else list.forEach { picked.remove(it.id) }
                                }
                            }
                            if (g == PINNED) Icon(Icons.Rounded.Star, null, Modifier.padding(end = 6.dp).size(18.dp), tint = cs.primary)
                            Text(g, style = MaterialTheme.typography.titleSmall, color = cs.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("${list.size}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            Spacer(Modifier.weight(1f))
                            Icon(Icons.Rounded.ExpandMore, if (shut) "Show $g" else "Hide $g", Modifier.graphicsLayer { rotationZ = turn }, tint = cs.onSurfaceVariant)
                        }
                    }
                    if (!shut) items(list, key = { it.id }) { d ->
                        val isPicked = d.id in picked
                        val starred = placeOf(d) in s.favFiles
                        val acts = if (isPicked && picked.size > 1) groupActs() else buildList {
                            val done = d.status == "done"
                            if (done && d.isViewable && d.isThere) add(FolderAct("View in this pane", Icons.Rounded.PhotoSizeSelectLarge) { view(d, shown) })
                            if (done) add(FolderAct("Open with", Icons.AutoMirrored.Rounded.OpenInNew) { app.openDownload(d.id, d.name, d.mime, choose = true) })
                            if (done && d.isThere && d.mime.startsWith("image/")) add(FolderAct("Edit", Icons.Rounded.Edit) { edit(d) })
                            if (done && d.isThere && d.isViewable) {
                                add(FolderAct("Set as home background", Icons.Rounded.Wallpaper) { app.ui.launch { app.setHomeBack(app.backSource(d)) } })
                                if (!favourites) add(FolderAct("Set as folder background", Icons.Rounded.Folder) { useAsBack(d) })
                            }
                            if (done) add(FolderAct("Share", Icons.Rounded.Share) { actLater("downloadShare", d.id) })
                            if (d.status == "failed") add(FolderAct(if (d["resumable"] == true) "Carry on" else "Try again", Icons.Rounded.Refresh) { actLater(retryOf(d), d.id) })
                            if (!(d["source"] as? String).isNullOrBlank()) add(FolderAct("Go to its page", Icons.Rounded.Language) { source(d) })
                            if (done) add(FolderAct(if (starred) "Not a favourite" else "Favourite", if (starred) Icons.Rounded.Star else Icons.Rounded.StarOutline) { s.update { favFiles = Favourites.toggle(favFiles, placeOf(d)) } })
                            if (done) add(FolderAct("Rename", Icons.Rounded.DriveFileRenameOutline) { rename(d) })
                            if (done) add(FolderAct("Move", Icons.AutoMirrored.Rounded.DriveFileMove) { askMove(listOf(d.id)) })
                            if (done) add(FolderAct("Copy", Icons.Rounded.ContentCopy) { hold(listOf(d.id), copy = true) })
                            add(FolderAct("Pick", Icons.Rounded.CheckCircleOutline) { toggle(d.id) })
                            if (done) add(FolderAct("Properties", Icons.Outlined.Info) { app.showProperties(d, whereOf(d)) })
                            add(FolderAct("Delete", Icons.Outlined.DeleteOutline) { askDelete(listOf(d.id)) })
                        }
                        val tap: () -> Unit = {
                            when {
                                pickClick(d.id) -> Unit
                                selecting -> toggle(d.id)
                                d.status == "done" -> open(d, shown)
                                d.status == "failed" -> actLater(retryOf(d), d.id)
                            }
                        }
                        // Hold to pick. One that's picked stays so, to be carried off with the others; a tap lets go of it.
                        val hold: () -> Unit = { if (!isPicked) toggle(d.id) }
                        // A finished download fades in and the others slide aside for it.
                        Box(
                            Modifier.animateItem(fadeInSpec = tween(350), placementSpec = androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 400f))
                                .carried(d.id, d, d.status == "done"),
                        ) {
                            if (grid) FileCard(d, model.native, isPicked, starred, single, small, tap, hold, acts)
                            else FileRow(d, model.native, isPicked, starred, tiny, tap, hold, acts)
                        }
                    }
                }
            }
        }
    }

    PaneBackdrop(backAt(place, folder), back.takeIf { archive == null && pane.viewing == null }, pane.framing != null, playing = !app.ui.hidden(), Modifier.fillMaxSize())
    steps.AnimatedContent(
        Modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState.depth == initialState.depth) fadeIn(tween(200)) togetherWith fadeOut(tween(120))
            else Motion.step(targetState.depth > initialState.depth, targetState.depth)
        },
        // A zip and the viewer have a top of their own, so they slide over all of it. The folders are all one page here.
        contentKey = { if (it.viewing != null) "view " + System.identityHashCode(it.viewing) else if (it.archive != null) it.page + "|" + it.archive.first else "" },
    ) whole@{ over ->
        over.viewing?.let { v ->
            PaneViewer(v, stepCard(ThemeArea.DOWNLOADS).fillMaxSize(), { app.keys.files?.mine?.invoke() == true && (Kept.touched ?: Kept.panes.firstOrNull()) === pane }, onClose = { pane.viewing = null }, onChange = { load() }, onFull = { d -> pane.viewing = null; open(d, v.list) })
            return@whole
        }
        val zip = over.archive
        if (zip != null) {
            val (id, name, path) = zip
            ArchivePanel(id, name, path, onClose = { archive = null }, stepCard(ThemeArea.DOWNLOADS).fillMaxSize(), here = archive?.first == id && mine)
            return@whole
        }
        Column(stepCard(ThemeArea.DOWNLOADS).fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = side)) {
                Top()
                if (!flows) {
                    Places()
                    steps.AnimatedContent(Modifier.fillMaxWidth(), transitionSpec = { if (initialState.key == targetState.key) Motion.still else Motion.slip(0) }, contentKey = { it.key }) { Crumbs(it) }
                }
                val doing = remember { arrayOf(Triple("", 0, 0)) }.also { was -> working?.let { was[0] = it } }[0]
                AnimatedVisibility(working != null) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
                        Text("${doing.first} ${doing.second} of ${doing.third}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        val ink = if (doing.first == "Deleting") cs.error else cs.primary
                        WavyProgress(if (doing.third > 0) doing.second / doing.third.toFloat() else 1f, moving = doing.second < doing.third, color = ink, track = ink.copy(alpha = 0.18f))
                    }
                }
            }
            steps.AnimatedContent(
                Modifier.fillMaxWidth().weight(1f),
                transitionSpec = {
                    if (targetState.page == initialState.page) Motion.still
                    else if (targetState.depth == initialState.depth) fadeIn(tween(200)) togetherWith fadeOut(tween(120))
                    else Motion.step(targetState.depth > initialState.depth, targetState.depth)
                },
                contentKey = { it.page },
            ) { Files(it) }
        }
    }
        if (ring > 0f) Box(Modifier.fillMaxSize().padding(4.dp).border(3.dp, cs.primary.copy(alpha = ring), RoundedCornerShape(24.dp)))
        pane.framing?.let { now ->
            FrameBack(
                now, low, onChange = { if (pane.framing != null) pane.framing = it }, onOther = { pickBack() },
                onCancel = { app.forgetFolderBack(now); pane.framing = null },
                onSave = { app.setFolderBack(backAt(place, folder), now); pane.framing = null },
            )
        }
        val listed = archive == null && pane.viewing == null
        val dirs = if (kind == Kind.ALL) FolderPath.inside(folder, foldersAt(place, folder)) else emptyList()
        HeldBar(held.takeIf { listed && place != FAVOURITES }, working != null, tiny, { putDown() }, { newFolder() }, { Kept.held = null }, Modifier.align(Alignment.BottomCenter))
        if (place != FAVOURITES && carry.from == pane.id) DropTray(carry, pane.id, folder, root, dirs, ::full, Modifier.align(Alignment.BottomCenter))
        SpotMenu(room) {
            if (listed && pane.framing == null) Acts(buildList {
                if (canPut) add(FolderAct("New folder", Icons.Rounded.CreateNewFolder) { newFolder() })
                if (canPut && held != null) add(FolderAct(if (held.copy) "Copy ${held.ids.size} here" else "Move ${held.ids.size} here", if (held.copy) Icons.Rounded.ContentCopy else Icons.AutoMirrored.Rounded.DriveFileMove) { putDown() })
                add(FolderAct("Pick all", Icons.Rounded.SelectAll) { pane.keys?.invoke(FileKey.ALL) })
                add(FolderAct(if (!grid) "Show as grid" else if (single) "Show as list" else "Show one by one", if (!grid) Icons.Rounded.GridView else if (single) Icons.Rounded.ViewList else Icons.Rounded.ViewAgenda) { pinch.next() })
                if (Kept.panes.size < Kept.MOST) add(FolderAct("Split below", Icons.Rounded.HorizontalSplit) { shelf.split(pane, place, folder) })
                addAll(backActs())
                if (!favourites && (!phone || allowed == true)) { add(copiesAct(folder)); add(FolderAct("Properties", Icons.Outlined.Info) { app.showProperties(listOf(folderAsked(folder)), emptyList()) }) }
                if (!alone) add(FolderAct("Close this pane", Icons.Rounded.Close) { close() })
                add(FolderAct("Look again", Icons.Rounded.Refresh) { app.ui.launch { shelf.refresh() } })
            }) { room.close() }
        }
    }
}

/** A menu's rows. */
@Composable
internal fun Acts(acts: List<FolderAct>, close: () -> Unit) {
    for (a in acts) DropdownMenuItem({ Text(a.label) }, { close(); a.run() }, leadingIcon = { Icon(a.icon, null) })
}

/** What there's no room for as buttons. */
@Composable
private fun ActsButton(acts: List<FolderAct>, tip: String = "More") {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(Icons.Rounded.MoreVert, tip) }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp)) { Acts(acts) { open = false } }
    }
}

/** In a list of picked things, what stands for a folder of the pane's place starts with this, and its path follows. */
internal const val DIR = "dir:"

/** For a folder that takes long to read. Most are read before this shows, so it doesn't flash by. */
@Composable
private fun Reading() = Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(300); slow = true }
    if (slow) androidx.compose.material3.CircularProgressIndicator()
}

/** Picks everything under a heading like "Last 7 days", or lets go of it when all of it is picked. A dash shows that some are. */
@Composable
private fun GroupTick(name: String, picked: Int, of: Int, onPick: (all: Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val all = picked == of
    val back by animateColorAsState(if (picked > 0) cs.primary else cs.primary.copy(alpha = 0f), Motion.fade(), label = "tick")
    Box(
        // No higher than the heading, which would push the files down as picking begins.
        Modifier.padding(end = 6.dp).size(36.dp, 24.dp).requiredSize(36.dp).clip(CircleShape)
            .triStateToggleable(if (all) ToggleableState.On else if (picked > 0) ToggleableState.Indeterminate else ToggleableState.Off, role = androidx.compose.ui.semantics.Role.Checkbox) { onPick(!all) }
            .semantics { contentDescription = "Pick all of $name" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(22.dp).background(back, CircleShape).border(2.dp, if (picked > 0) cs.primary else cs.onSurfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
            if (picked > 0) Icon(if (all) Icons.Rounded.Check else Icons.Rounded.Remove, null, Modifier.size(15.dp), tint = cs.onPrimary)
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
private fun FileMenu(acts: List<FolderAct>, slim: Boolean = false, icon: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        // On a small tile a whole button would cover the picture.
        if (slim) Box(Modifier.size(32.dp).clip(CircleShape).combinedClickable(role = androidx.compose.ui.semantics.Role.Button) { open = true }, contentAlignment = Alignment.Center) { icon() }
        else IconButton({ open = true }) { icon() }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp)) { Acts(acts) { open = false } }
    }
}

/** What a file's second line says. The same words in the grid and in the list. */
private fun infoOf(d: Dl) = when (d.status) {
    "done" -> "${fileSize(d.total)} · ${ago(d.time)}"
    "failed" -> "Failed · tap to retry"
    else -> "Cancelled"
}

@Composable
private fun FileCard(d: Dl, native: NativeBrowser, picked: Boolean, starred: Boolean, big: Boolean, small: Boolean, onTap: () -> Unit, onHold: () -> Unit, acts: List<FolderAct>) {
    val cs = MaterialTheme.colorScheme
    val done = d.status == "done"
    val back by animateColorAsState(if (picked) cs.primaryContainer else cs.surfaceContainerHigh, Motion.fade(), label = "card")
    val inset by animateDpAsState(if (picked) 8.dp else 0.dp, Motion.lively(), label = "inset")
    val corner by animateDpAsState(if (picked) 28.dp else 20.dp, Motion.lively(), label = "corner")
    Surface(color = back, contentColor = if (picked) cs.onPrimaryContainer else cs.onSurface, shape = RoundedCornerShape(if (small) corner.coerceAtLeast(0.dp) * 0.7f else corner.coerceAtLeast(0.dp))) {
        val spot = remember { MenuSpot() }
        Box(Modifier.rightMenu(spot)) {
        Column(Modifier.combinedClickable(onClick = onTap, onLongClick = onHold)) {
            Box(Modifier.fillMaxWidth().aspectRatio(if (big) bigShape(d) else 1.05f).padding(inset.coerceAtLeast(0.dp)).clip(RoundedCornerShape(if (small) 14.dp else 20.dp))) {
                FileThumb(native, d, big)
                if (d.mime.startsWith("video/") && done) {
                    Box(Modifier.align(Alignment.Center).size(if (small) 26.dp else 40.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, null, if (small) Modifier.size(18.dp) else Modifier, tint = Color.White)
                    }
                }
                if (!small) Text(
                    ext(d.name),
                    Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 3.dp),
                    color = Color.White, style = MaterialTheme.typography.labelSmall,
                )
                PopVisible(picked, Modifier.align(Alignment.TopStart).padding(if (small) 2.dp else 8.dp)) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = cs.onPrimary)
                    }
                }
                Box(Modifier.align(Alignment.TopEnd)) {
                    FileMenu(acts, small) {
                        Box(Modifier.size(if (small) 22.dp else 28.dp).clip(CircleShape).background(Color(0x80000000)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.MoreHoriz, "More", Modifier.size(18.dp), tint = Color.White)
                        }
                    }
                }
            }
            if (small) Text(
                d.name, Modifier.padding(start = 6.dp, end = 6.dp, top = 3.dp, bottom = 5.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall, color = if (done) androidx.compose.material3.LocalContentColor.current else cs.error,
            )
            else Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
                StarredName(d.name, starred)
                Text(
                    infoOf(d), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                    color = if (done) cs.onSurfaceVariant else cs.error,
                )
            }
        }
        SpotMenu(spot) { Acts(acts, spot::close) }
        }
    }
}

@Composable
private fun FileRow(d: Dl, native: NativeBrowser, picked: Boolean, starred: Boolean, tiny: Boolean, onTap: () -> Unit, onHold: () -> Unit, acts: List<FolderAct>) {
    val cs = MaterialTheme.colorScheme
    val done = d.status == "done"
    val back by animateColorAsState(if (picked) cs.primaryContainer else cs.primaryContainer.copy(alpha = 0f), Motion.fade(), label = "row")
    val corner by animateDpAsState(if (picked) 28.dp else 16.dp, Motion.lively(), label = "corner")
    val spot = remember { MenuSpot() }
    Box(Modifier.fillMaxWidth().rightMenu(spot)) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(back)
            .combinedClickable(onClick = onTap, onLongClick = onHold)
            .padding(start = if (tiny) 4.dp else 8.dp, top = if (tiny) 4.dp else 8.dp, bottom = if (tiny) 4.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (tiny) 36.dp else 56.dp).clip(RoundedCornerShape(corner.coerceIn(0.dp, 28.dp)))) {
            FileThumb(native, d)
            PopVisible(picked) {
                Box(Modifier.fillMaxSize().background(cs.primary.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, tint = cs.onPrimary)
                }
            }
        }
        Spacer(Modifier.width(if (tiny) 8.dp else 14.dp))
        Column(Modifier.weight(1f)) {
            StarredName(d.name, starred)
            Text(
                infoOf(d), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                color = if (done) cs.onSurfaceVariant else cs.error,
            )
        }
        FileMenu(acts, tiny) { Icon(Icons.Rounded.MoreVert, "More") }
    }
    SpotMenu(spot) { Acts(acts, spot::close) }
    }
}

/** A file on its way in: its name and size, how far along it is in big numbers, and a wave that lies down while paused. */
@Composable
private fun RunningCard(d: Dl, tiny: Boolean, onPause: () -> Unit, onResume: () -> Unit, onCancel: () -> Unit, onSource: (() -> Unit)?) {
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
    val spot = remember { MenuSpot() }
    val menu = @Composable {
        SpotMenu(spot) {
            Acts(buildList {
                if (paused) add(FolderAct("Carry on", Icons.Rounded.PlayArrow, onResume)) else if (d["resumable"] == true) add(FolderAct("Pause", Icons.Rounded.Pause, onPause))
                if (onSource != null) add(FolderAct("Go to its page", Icons.Rounded.Language, onSource))
                add(FolderAct("Stop and remove", Icons.Rounded.Close, onCancel))
            }, spot::close)
        }
    }
    if (tiny) return Surface(color = back, contentColor = ink, shape = RoundedCornerShape(18.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        Box(Modifier.rightMenu(spot)) {
            Column(Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
                Text(d.name, Modifier.padding(end = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Box(Modifier.padding(end = 6.dp)) { WavyProgress(value, moving = !paused, color = line, track = line.copy(alpha = 0.24f)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (value != null) "${(value * 100).toInt()}%" else fileSize(received), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = quiet, maxLines = 1)
                    if (paused || d["resumable"] == true) SlimButton(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (paused) "Carry on" else "Pause", if (paused) onResume else onPause)
                    SlimButton(Icons.Rounded.Close, "Stop and remove", onCancel)
                }
            }
            menu()
        }
    }
    Surface(color = back, contentColor = ink, shape = RoundedCornerShape(28.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        Box(Modifier.rightMenu(spot)) {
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
        menu()
        }
    }
}

/** A button for where a whole one has no room. */
@Composable
private fun SlimButton(icon: ImageVector, name: String, onTap: () -> Unit) =
    Box(Modifier.size(32.dp).clip(CircleShape).combinedClickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onTap), contentAlignment = Alignment.Center) { Icon(icon, name, Modifier.size(18.dp)) }

private val Dl.canPreview get() = status == "done" && (mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/") ||
    mime.contains("pdf") || name.lowercase().endsWith(".pdf"))

/** The shape of a file's preview when it has the panel's whole width: its own, or a guess until that's known. */
private fun bigShape(d: Dl): Float = ShapeOf.shown(
    FileThumbs.shapes[FileThumbs.shapeKey(d)] ?: when {
        !d.canPreview || d.mime.startsWith("audio/") -> ShapeOf.WIDEST
        d.mime.startsWith("image/") -> 4 / 3f
        d.mime.startsWith("video/") -> 16 / 9f
        else -> 0.71f
    },
)

/**
 * A file's preview (picture, video frame, song cover or first PDF page),
 * or a coloured tile with its type icon when there is none. A [big] one is
 * drawn from the file itself, as sharp as the screen can show it.
 */
@Composable
internal fun FileThumb(native: NativeBrowser, d: Map<String, Any?>, big: Boolean = false) {
    val quality = LocalApp.current.settings.thumbQuality
    val (icon, color) = look(d.mime)
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(color.copy(alpha = 0.9f), color.copy(alpha = 0.6f)))),
        contentAlignment = Alignment.Center,
    ) {
        // In steps, so a panel being made wider doesn't read the picture again at every pixel.
        val size = if (big) (constraints.maxWidth + 127) / 128 * 128 else thumbPixels(constraints.maxWidth, quality)
        val own = rememberThumb(FileThumbs.store, native, if (d.canPreview) FileThumbs.keyOf(d, big) else null, size)
        // The small one stands in while the big one is read.
        val img = own ?: if (big) FileThumbs.store.peek(FileThumbs.keyOf(d, false)) else null
        if (big && img != null && !d.mime.startsWith("image/")) LaunchedEffect(img) { FileThumbs.shapes[FileThumbs.shapeKey(d)] = img.width / img.height.toFloat() }
        val shown by animateFloatAsState(if (img != null) 1f else 0f, tween(200), label = "thumb")
        Icon(icon, null, Modifier.size((maxWidth * 0.46f).coerceAtMost(48.dp)), tint = Color.White)
        if (img != null) Image(
            img, null, Modifier.fillMaxSize().graphicsLayer { alpha = shown }, contentScale = ContentScale.Crop,
            filterQuality = if (big) androidx.compose.ui.graphics.FilterQuality.High else androidx.compose.ui.graphics.FilterQuality.Medium,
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

/** A download as the viewer takes it. */
private fun AppState.viewerItem(d: Dl): ViewerItem {
    val mime = d.mime
    val uri = d["uri"] as? String
    return ViewerItem(
        d.id, d.name, d["path"] as? String, video = mime.startsWith("video/"), media = uri,
        // A file that's only in the phone's folder has an address and no path.
        load = if (uri == null) null else ({
            if (mime.startsWith("video/")) model.native.call("downloadThumb", mapOf("id" to d.id, "size" to 1024)) as? ByteArray
            else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { activity.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use { it.readBytes() } }.getOrNull() }
        }),
    )
}

/** Which folder of the phone a download or a phone file is in, as the Files app names it. */
private fun folderOf(d: Dl) = if (com.zr.securify.web.PhoneFiles.isOne(d.id)) d.id.removePrefix(com.zr.securify.web.PhoneFiles.MARK).substringBeforeLast('/') else FolderPath.join(Kept.root, d.folder)

/** What the viewer's menu can do with a download. */
private fun AppState.viewerActions(list: List<Dl>): List<ViewerAction> = listOfNotNull(
    // That opens the downloads folder, which is no use for a file from elsewhere.
    if (list.any { com.zr.securify.web.PhoneFiles.isOne(it.id) }) null else ViewerAction(Icons.Rounded.FolderOpen, "Show in Files") { item ->
        model.native.send("downloadShowInFiles", mapOf("id" to item.id))
    },
    ViewerAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open in another app") { item ->
        val mime = list.firstOrNull { it.id == item.id }?.mime ?: ""
        openDownload(item.id, item.name, mime, choose = true)
    },
    ViewerAction(Icons.Rounded.Wallpaper, "Set as home background") { item -> list.firstOrNull { it.id == item.id }?.let { setHomeBack(backSource(it)) } },
    ViewerAction(Icons.Outlined.Info, "Properties") { item -> list.firstOrNull { it.id == item.id }?.let { showProperties(it, folderOf(it)) } },
)

/** A downloaded picture or video, or one on the phone, for a background. */
private fun AppState.backSource(d: Dl) = BackSource(d.name, d.mime.startsWith("video/"), model.native.host.downloads.contentUri(d.id) ?: (d["uri"] as? String)?.let(android.net.Uri::parse), d["path"] as? String, d.total)

private suspend fun AppState.deleteViewed(id: String) {
    runCatching { model.native.call("downloadDelete", mapOf("id" to id)) }
    FileThumbs.forget(id)
    model.downloadUpdates.remove(id)
}

private suspend fun AppState.editViewed(list: List<Dl>, item: ViewerItem) =
    editFile(list.firstOrNull { it.id == item.id } ?: mapOf("id" to item.id, "name" to item.name, "path" to item.path))

/**
 * Shows downloaded pictures and videos in the viewer, with Share, Show in
 * Files, Open in another app and Delete in its menu.
 */
suspend fun AppState.showDownloadViewer(list: List<Map<String, Any?>>, index: Int) {
    showViewer(
        list.map { viewerItem(it) }, index,
        onShare = { id -> model.native.send("downloadShare", mapOf("id" to id)) },
        onDelete = { id -> deleteViewed(id) },
        actions = viewerActions(list),
        onEdit = { item -> editViewed(list, item) },
    )
}

/** The viewer in a pane's own place, with all it can do over the whole screen. */
@Composable
private fun PaneViewer(v: Viewing, modifier: Modifier, hasKeys: () -> Boolean, onClose: () -> Unit, onChange: suspend () -> Unit, onFull: (Dl) -> Unit) {
    val app = LocalApp.current
    // Beside the page an editor can lie over it all; from a panel with a window of its own it can't.
    val aside = LocalSidePanel.current
    Box(modifier) {
        MediaViewer(
            remember(v) { v.list.map { app.viewerItem(it) } }, v.index, onClose = { onClose() }, inPane = true, hasKeys = hasKeys,
            onShare = { id -> app.model.native.send("downloadShare", mapOf("id" to id)) },
            onDelete = { id -> app.deleteViewed(id); onChange() },
            actions = listOf(ViewerAction(Icons.Rounded.Fullscreen, "Whole screen") { item -> v.list.firstOrNull { it.id == item.id }?.let(onFull) }) + app.viewerActions(v.list),
            onEdit = if (!aside) null else ({ item -> app.editViewed(v.list, item).also { onChange() } }),
        )
    }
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
