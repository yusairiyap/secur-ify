package com.zr.securify.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.net.Uri
import android.util.Size
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.core.Upright
import com.zr.securify.core.orNewer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/** One picture or video in the viewer: a file on disk, or bytes loaded on demand. */
class ViewerItem(
    val id: String,
    val name: String,
    val path: String? = null,
    val load: (suspend () -> ByteArray?)? = null,
    /** Videos play in the viewer when [media] or [path] points at them; otherwise they show their first frame. */
    val video: Boolean = false,
    /** What the player plays: a file path or a content:// address. */
    val media: String? = null,
    /** Small facts shown under the name, like size and resolution. */
    val chips: List<ViewerChip> = emptyList(),
)

/** One fact in the viewer's top bar. An accent chip stands out, like the size a picture uploads at. */
class ViewerChip(val text: String, val icon: androidx.compose.ui.graphics.vector.ImageVector? = null, val accent: Boolean = false)

/** One more thing the viewer's menu can do with the item on screen. */
class ViewerAction(
    val icon: ImageVector,
    val label: String,
    /** True when the action takes the item away (it leaves the viewer). */
    val removes: Boolean = false,
    val run: suspend (ViewerItem) -> Unit,
)

/**
 * Opens the full-screen viewer as a window over the page. Returns the index
 * picked when [pickLabel] is set and the person taps that button, otherwise null.
 */
suspend fun AppState.showViewer(
    items: List<ViewerItem>,
    initial: Int,
    onShare: ((String) -> Unit)? = null,
    onOpenElsewhere: ((String) -> Unit)? = null,
    onDelete: (suspend (String) -> Unit)? = null,
    pickLabel: String? = null,
    actions: List<ViewerAction> = emptyList(),
    /** Opens the editor on a picture, and answers with what was saved. */
    onEdit: (suspend (ViewerItem) -> PhotoSaved?)? = null,
): Int? = ui.screen(Enter.FADE, transparent = true) {
    ImageViewer(items, initial, onShare, onOpenElsewhere, onDelete, pickLabel, actions, onEdit)
}

private const val DRAG_CLOSE = 1

/**
 * Full-screen pictures and videos: swipe between them, pinch or double tap
 * to zoom, twist two fingers to turn, drag to pan, and swipe down to close.
 */
@Composable
fun OverlayScope.ImageViewer(
    source: List<ViewerItem>,
    initial: Int,
    onShare: ((String) -> Unit)?,
    onOpenElsewhere: ((String) -> Unit)?,
    onDelete: (suspend (String) -> Unit)?,
    pickLabel: String?,
    actions: List<ViewerAction> = emptyList(),
    onEdit: (suspend (ViewerItem) -> PhotoSaved?)? = null,
) = MediaViewer(source, initial, { close(it) }, false, { onTop }, onShare, onOpenElsewhere, onDelete, pickLabel, actions, onEdit)

/**
 * The viewer itself. It fills the screen, or just the room it's given when it's [inPane]: then it leaves
 * the edges of the screen alone, and what needs a lot of room makes do with less.
 */
@Composable
fun MediaViewer(
    source: List<ViewerItem>,
    initial: Int,
    onClose: (Int?) -> Unit,
    inPane: Boolean = false,
    /** Whether a keyboard's keys are for this one. */
    hasKeys: () -> Boolean = { false },
    onShare: ((String) -> Unit)? = null,
    onOpenElsewhere: ((String) -> Unit)? = null,
    onDelete: (suspend (String) -> Unit)? = null,
    pickLabel: String? = null,
    actions: List<ViewerAction> = emptyList(),
    onEdit: (suspend (ViewerItem) -> PhotoSaved?)? = null,
) {
    fun close(picked: Int? = null) = onClose(picked)
    val items = remember { mutableStateListOf<ViewerItem>().apply { addAll(source) } }
    val pager = rememberPagerState(initialPage = initial.coerceIn(0, (source.size - 1).coerceAtLeast(0))) { items.size }
    var chrome by remember { mutableStateOf(true) }
    // Each page says whether it holds the swipe (zoomed in, or a video playing).
    val locks = remember { mutableStateMapOf<String, Boolean>() }
    val zooms = remember { HashMap<String, MediaZoomState>() }
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    if (items.isEmpty()) return
    val index = pager.currentPage.coerceIn(0, items.size - 1)
    val item = items[index]
    val fade = (1f - abs(drag.value) / 500f).coerceIn(0f, 1f)
    // How often each picture was changed here, so it's read again.
    val edits = remember { mutableStateMapOf<String, Int>() }
    fun zoomOf(it: ViewerItem) = zooms.getOrPut(it.id) { MediaZoomState(8f) }

    fun dismissDrag(dy: Float) { scope.launch { drag.snapTo(dy) } }
    fun dismissEnd(velocity: Float) {
        if (abs(drag.value) > 140f || abs(velocity) > 1800f) close() else scope.launch { drag.animateTo(0f, tween(200)) }
    }
    suspend fun remove(it: ViewerItem) {
        items.remove(it)
        if (items.isEmpty()) close()
    }

    fun edit(it: ViewerItem) = scope.launch {
        val saved = onEdit?.invoke(it) ?: return@launch
        val copy = saved.copy
        if (copy == null) {
            stripCache.remove(it.id)
            zoomOf(it).reset()
            locks[it.id] = false
            edits[it.id] = (edits[it.id] ?: 0) + 1
        } else {
            // The copy goes beside the picture it was made from, and is what you see.
            val at = items.indexOf(it) + 1
            items.add(at, copy)
            pager.scrollToPage(at)
        }
    }

    val video = remember { arrayOfNulls<(ViewKey) -> Boolean>(1) }
    fun goTo(i: Int) { if (i in items.indices) scope.launch { pager.animateScrollToPage(i) } }
    fun zoomBy(by: Float) { val it = item; scope.launch { zoomOf(it).step(by); locks[it.id] = zoomOf(it).zoomed } }
    val onKey by rememberUpdatedState { k: ViewKey ->
        when (k) {
            // From where it's going, so quick presses add up.
            ViewKey.NEXT -> goTo(pager.targetPage + 1)
            ViewKey.LAST -> goTo(pager.targetPage - 1)
            ViewKey.START -> goTo(0)
            ViewKey.END -> goTo(items.lastIndex)
            ViewKey.ZOOM_IN -> zoomBy(1.4f)
            ViewKey.ZOOM_OUT -> zoomBy(1 / 1.4f)
            ViewKey.ZOOM_RESET -> zoomBy(1 / zoomOf(item).scale)
            ViewKey.TURN, ViewKey.TURN_BACK -> if (!item.video) scope.launch { zoomOf(item).rotate(k == ViewKey.TURN) }
            ViewKey.CLOSE -> close()
            // For a picture these do nothing, and neither does what lies under it.
            else -> video[0]?.invoke(k)
        }
        true
    }
    val mine by rememberUpdatedState(hasKeys)
    val app = LocalApp.current
    DisposableEffect(Unit) {
        val keys = ViewKeys({ mine() }) { onKey(it) }
        app.keys.viewers.add(keys)
        onDispose { app.keys.viewers.remove(keys) }
    }

    /** The menu's rows. With [all], also what usually has a button of its own. */
    @Composable
    fun Choices(all: Boolean, done: () -> Unit) {
        if (all && onEdit != null && !item.video) DropdownMenuItem({ Text("Edit") }, { done(); edit(item) }, leadingIcon = { Icon(Icons.Rounded.Edit, null) })
        if (all && onShare != null) DropdownMenuItem({ Text("Share") }, { done(); onShare(item.id) }, leadingIcon = { Icon(Icons.Outlined.Share, null) })
        for (a in actions) {
            DropdownMenuItem({ Text(a.label) }, {
                done()
                val target = item
                scope.launch {
                    a.run(target)
                    if (a.removes) remove(target)
                }
            }, leadingIcon = { Icon(a.icon, null) })
        }
        if (onOpenElsewhere != null) DropdownMenuItem({ Text("Open in another app") }, { done(); onOpenElsewhere(item.id) }, leadingIcon = { Icon(Icons.Rounded.OpenInNew, null) })
        if (!item.video) {
            if (all) DropdownMenuItem({ Text("Turn right") }, { done(); scope.launch { zoomOf(item).rotate(true) } }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.RotateRight, null) })
            DropdownMenuItem({ Text("Turn left") }, { done(); scope.launch { zoomOf(item).rotate(false) } }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.RotateLeft, null) })
        }
        if (onDelete != null) DropdownMenuItem({ Text("Delete") }, {
            done()
            val target = item
            scope.launch {
                onDelete(target.id)
                remove(target)
            }
        }, leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) })
    }

    val spot = remember { MenuSpot() }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().background(Color.Black.copy(alpha = fade)).rightMenu(spot)) {
        // A small pane has room for the picture and little else.
        val slim = inPane && maxWidth < 280.dp
        val low = inPane && maxHeight < 260.dp
        HorizontalPager(
            pager,
            Modifier.fillMaxSize().graphicsLayer { translationY = drag.value },
            userScrollEnabled = locks[item.id] != true,
            key = { items[it].id },
            beyondViewportPageCount = 1,
        ) { i ->
            val it = items[i]
            val playable = it.video && (it.media ?: it.path) != null
            if (playable) {
                VideoPlayer(
                    it,
                    zoom = zoomOf(it),
                    active = i == pager.currentPage && pager.settledPage == i,
                    chromeVisible = chrome,
                    onToggleChrome = { chrome = !chrome },
                    onLockChanged = { l -> locks[it.id] = l },
                    onDismissDrag = ::dismissDrag,
                    onDismissEnd = ::dismissEnd,
                    controlsLift = if (items.size > 1 && !low) 76.dp else 0.dp,
                    inPane = inPane,
                    onKeys = { k -> video[0] = k },
                )
            } else {
                ZoomImage(it, edits[it.id] ?: 0, zoomOf(it), onTap = { chrome = !chrome }, onLock = { l -> locks[it.id] = l }, onDismissDrag = ::dismissDrag, onDismissEnd = ::dismissEnd)
            }
        }
        AnimatedVisibility(chrome && drag.value == 0f, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent)))
                        .then(if (inPane) Modifier else Modifier.windowInsetsPadding(WindowInsets.topBars)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton({ close() }) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (items.size > 1) Text("${index + 1} of ${items.size}", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    }
                    if (!item.video && !slim) {
                        IconButton({ scope.launch { zoomOf(item).rotate(true) } }) {
                            Icon(Icons.AutoMirrored.Rounded.RotateRight, "Turn right", tint = Color.White)
                        }
                    }
                    if (onEdit != null && !item.video && !slim) IconButton({ edit(item) }) { Icon(Icons.Rounded.Edit, "Edit", tint = Color.White) }
                    if (onShare != null && !slim) IconButton({ onShare(item.id) }) { Icon(Icons.Outlined.Share, "Share", tint = Color.White) }
                    val more = onOpenElsewhere != null || onDelete != null || actions.isNotEmpty() || !item.video
                    if (more) Box {
                        IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "More", tint = Color.White) }
                        DropdownMenu(menu, { menu = false }) { Choices(all = slim) { menu = false } }
                    }
                }
                if (item.chips.isNotEmpty() && !low) {
                    androidx.compose.foundation.layout.FlowRow(
                        Modifier.fillMaxWidth().padding(start = 52.dp, end = 12.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (c in item.chips) {
                            Row(
                                Modifier.clip(RoundedCornerShape(12.dp))
                                    .background(if (c.accent) MaterialTheme.colorScheme.primary.copy(alpha = 0.92f) else Color(0x66FFFFFF).copy(alpha = 0.22f))
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (c.icon != null) {
                                    Icon(c.icon, null, Modifier.size(14.dp), tint = if (c.accent) MaterialTheme.colorScheme.onPrimary else Color.White)
                                    Spacer(Modifier.width(5.dp))
                                }
                                Text(c.text, color = if (c.accent) MaterialTheme.colorScheme.onPrimary else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (items.size > 1 && !low) {
                    FileStrip(items, index, edits, (if (inPane) Modifier else Modifier.navigationBarsPadding()).padding(bottom = if (pickLabel != null) 0.dp else 12.dp)) { i ->
                        scope.launch { pager.animateScrollToPage(i) }
                    }
                }
                if (pickLabel != null) {
                    Button(
                        { close(source.indexOf(item)) },
                        Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Check, null)
                        Spacer(Modifier.size(8.dp))
                        Text(pickLabel)
                    }
                }
            }
        }
        // A right click has everything, whatever is on the bar.
        SpotMenu(spot) { Choices(all = true, spot::close) }
    }
}

/** Decodes a picture (or a video's first frame) no bigger than the screen needs, off the main thread. */
internal suspend fun decodeViewerItem(context: Context, item: ViewerItem, maxSide: Int): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        if (item.video) {
            val media = item.media ?: item.path
            val bmp: Bitmap? = when {
                media != null && media.startsWith("content:") ->
                    context.contentResolver.loadThumbnail(Uri.parse(media), Size(maxSide, maxSide), null)
                media != null -> ThumbnailUtils.createVideoThumbnail(File(media), Size(maxSide, maxSide), null)
                else -> null
            }
            if (bmp != null) return@runCatching bmp.asImageBitmap()
        }
        val bytes = if (item.path == null || item.video) item.load?.invoke() ?: return@runCatching null else null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds) else BitmapFactory.decodeFile(item.path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        // Phone photos are often saved sideways, with a note saying which way is up.
        val bmp = Upright.decode({ bytes?.inputStream() ?: File(item.path!!).inputStream() }) {
            if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) else BitmapFactory.decodeFile(item.path, opts)
        }.orNewer({ bytes ?: File(item.path!!).readBytes() }, maxSide)
        bmp?.asImageBitmap()
    }.getOrNull()
}

/** One picture you can pinch, twist, double tap and pan. Swipe down when not zoomed to close. */
@Composable
private fun ZoomImage(
    item: ViewerItem,
    version: Int,
    zoom: MediaZoomState,
    onTap: () -> Unit,
    onLock: (Boolean) -> Unit,
    onDismissDrag: (Float) -> Unit,
    onDismissEnd: (Float) -> Unit,
) {
    val context = LocalContext.current
    var image by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    var done by remember(item.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val handler = remember {
        object : DragHandler {
            override fun classify(start: Offset, horizontal: Boolean, size: androidx.compose.ui.geometry.Size): Int =
                if (horizontal) 0 else DRAG_CLOSE
            override fun drag(kind: Int, total: Offset, delta: Offset) { onDismissDrag(total.y) }
            override fun end(kind: Int, velocityY: Float) { onDismissEnd(velocityY) }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxSide = with(LocalDensity.current) { max(maxWidth.toPx(), maxHeight.toPx()).toInt() * 2 }
        LaunchedEffect(item.id, version) {
            image = decodeViewerItem(context, item, maxSide.coerceAtLeast(1024))
            done = true
        }
        Box(
            Modifier.fillMaxSize()
                .zoomGestures(zoom, scope, handler) { onLock(it) }
                .pointerInput(item.id) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = { at -> scope.launch { zoom.toggle(at, 2.5f); onLock(zoom.zoomed) } },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            val img = image
            Box(Modifier.fillMaxSize().zoomLayer(zoom), contentAlignment = Alignment.Center) {
                when {
                    img != null -> Image(img, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    done -> Icon(Icons.Outlined.BrokenImage, null, Modifier.size(56.dp), tint = Color.White.copy(alpha = 0.54f))
                    else -> CircularProgressIndicator()
                }
            }
            if (item.video && img != null) {
                Box(Modifier.size(60.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(36.dp), tint = Color.White)
                }
            }
        }
    }
}

/** Small previews of every file in the viewer, along the bottom. Tap one to go to it. */
@Composable
private fun FileStrip(list: List<ViewerItem>, current: Int, edits: Map<String, Int>, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val context = LocalContext.current
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(current) {
        val visible = state.layoutInfo.visibleItemsInfo
        if (visible.none { it.index == current && it.offset >= 0 && it.offset + it.size <= state.layoutInfo.viewportEndOffset }) {
            state.animateScrollToItem((current - 2).coerceAtLeast(0))
        }
    }
    androidx.compose.foundation.lazy.LazyRow(
        modifier.fillMaxWidth().height(64.dp).wheelAcross(state),
        state = state,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(list.size, key = { list[it].id }) { i ->
            val it = list[i]
            val version = edits[it.id] ?: 0
            var thumb by remember(it.id, version) { mutableStateOf(stripCache[it.id]) }
            LaunchedEffect(it.id, version) {
                if (thumb == null) {
                    thumb = decodeViewerItem(context, it, 240)
                    thumb?.let { b -> stripCache[it.id] = b }
                }
            }
            val on = i == current
            Box(
                Modifier
                    .size(if (on) 60.dp else 50.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .then(if (on) Modifier.border(2.dp, Color.White, androidx.compose.foundation.shape.RoundedCornerShape(10.dp)) else Modifier)
                    .clickable { onPick(i) },
                contentAlignment = Alignment.Center,
            ) {
                thumb?.let { b -> Image(b, null, Modifier.fillMaxSize().graphicsLayer { alpha = if (on) 1f else 0.7f }, contentScale = ContentScale.Crop) }
                if (it.video) Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp), tint = Color.White)
            }
        }
    }
}

/** Strip previews already made while the app runs. */
private val stripCache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 120
}
