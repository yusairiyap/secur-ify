package com.zr.securify.ui

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import com.zr.securify.browser.NativeBrowser
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.data.FolderPath
import com.zr.securify.web.PhoneFolder
import com.zr.securify.web.Picked

/** What a finger carries over the files panel, and the folders it can be dropped in, in any of its panes. [openIn] is the address of the folder that's open in a pane, if things can be put there. */
class Carry(private val openIn: (pane: Int) -> String? = { null }) {
    /** Somewhere to drop things: a folder's address in one of the panes, [NEW], or [HERE] for the folder that's open there. */
    data class Spot(val pane: Int, val to: String)

    var ids by mutableStateOf<List<String>>(emptyList())
        private set
    /** The file under the finger, to draw (nothing in it when that's a folder), and the pane it came from. */
    var what by mutableStateOf<Map<String, Any?>?>(null)
        private set
    var from by mutableStateOf(-1)
        private set
    /** Where the finger is, in window pixels. */
    var at by mutableStateOf(Offset.Zero)
    /** What it would be dropped on, or null. */
    var over by mutableStateOf<Spot?>(null)
        private set
    val on get() = ids.isNotEmpty()
    /** The panel's own place. */
    var pane: Rect = Rect.Zero
    /** Addresses of the folders that are carried, which can't go into themselves. */
    private var folders = emptyList<String>()
    private val tiles = HashMap<Spot, Rect>()
    private val tray = HashMap<Spot, Rect>()
    private val areas = HashMap<Int, Rect>()

    fun place(spot: Spot, where: Rect?, inTray: Boolean) { val m = if (inTray) tray else tiles; if (where == null) m.remove(spot) else m[spot] = where }
    /** Where a whole pane is. */
    fun area(pane: Int, where: Rect?) { if (where == null) areas.remove(pane) else areas[pane] = where }

    fun paneAt(at: Offset): Int? = areas.entries.firstOrNull { it.value.contains(at) }?.key

    fun begin(ids: List<String>, what: Map<String, Any?>, from: Int, folders: List<String> = emptyList()) { this.ids = ids; this.what = what; this.from = from; this.folders = folders }

    /** Whether what's carried can go in the folder at this address. */
    fun fits(to: String) = folders.none { FolderPath.isInside(to, it) }

    /** Follows the finger. The tray lies over the list, so it goes first, and the empty room of another pane comes last. */
    fun move(to: Offset): Boolean {
        at = to
        val pane = areas.entries.firstOrNull { it.value.contains(to) }?.key
        val now = (tray.entries.firstOrNull { it.value.contains(to) }?.key
            // Tiles scrolled out of their pane are still known, under the next one.
            ?: tiles.entries.firstOrNull { it.key.pane == pane && it.value.contains(to) && fits(it.key.to) }?.key
            ?: pane?.takeIf { it != from }?.let { Spot(it, HERE) })
            ?.takeIf { s -> if (s.to == HERE) openIn(s.pane)?.let(::fits) == true else fits(s.to) }
        return (now != over).also { over = now }
    }

    fun end() { ids = emptyList(); what = null; from = -1; over = null; folders = emptyList(); tray.clear() }

    companion object { const val NEW = "/new"; const val HERE = "/here" }
}

/**
 * Hold, then move your finger, to pick something up. A quick move is a scroll, and holding without
 * moving is left to the thing's own hold action. A mouse scrolls with its wheel, so it needs no hold. [move] gets window pixels and answers false when it
 * has let go of the finger, for a drag that goes on outside the app.
 */
internal fun Modifier.pickUp(enabled: Boolean, start: () -> Unit, move: (Offset) -> Boolean, end: (dropped: Boolean) -> Unit): Modifier = if (!enabled) this else composed {
    val begin by rememberUpdatedState(start)
    val go by rememberUpdatedState(move)
    val finish by rememberUpdatedState(end)
    val spot = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onGloballyPositioned { spot[0] = it }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var ended = false
            var carrying = false
            val mouse = down.type == PointerType.Mouse
            if (mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id }
                    if (c == null || !c.pressed || ev.changes.size > 1) { ended = true; break }
                    if ((c.position - down.position).getDistance() > (if (mouse) 6.dp.toPx() else viewConfiguration.touchSlop)) { if (mouse) { carrying = true; c.consume() } else ended = true; break }
                }
            }
            if (ended) return@awaitEachGesture
            try {
                if (carrying) {
                    begin()
                    if (spot[0]?.takeIf { it.isAttached }?.localToRoot(currentEvent.changes.first().position)?.let(go) != true) { carrying = false; return@awaitEachGesture }
                }
                while (true) {
                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) { if (carrying) { c.consume(); carrying = false; finish(true) }; break }
                    if (!carrying && (c.position - down.position).getDistance() > 20.dp.toPx()) { carrying = true; begin() }
                    if (carrying) {
                        c.consume()
                        val at = spot[0]?.takeIf { it.isAttached }?.localToRoot(c.position) ?: break
                        if (!go(at)) { carrying = false; break }
                    }
                }
            } finally { if (carrying) finish(false) }
        }
    }
}

/** What can be done with a folder, for its menu. */
internal class FolderAct(val label: String, val icon: ImageVector, val run: () -> Unit)

/** A folder in the downloads list, with what's in it on the front. Files can be dropped on it. */
@Composable
internal fun FolderTile(
    name: String, info: String, grid: Boolean, big: Boolean, small: Boolean, flat: Boolean, hot: Boolean, picked: Boolean, starred: Boolean, inside: List<Map<String, Any?>>, native: NativeBrowser,
    onOpen: () -> Unit, onWhere: (Rect) -> Unit, acts: List<FolderAct>, carried: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val back by animateColorAsState(if (hot || picked) cs.primaryContainer else cs.surfaceContainerHigh, Motion.fade(), label = "folder")
    val size by animateFloatAsState(if (hot) 1.04f else 1f, Motion.lively(), label = "big")
    var open by remember { mutableStateOf(false) }
    // Holding it opens its menu, which is out of the way once it's carried off.
    LaunchedEffect(carried) { if (carried) open = false }
    @Composable
    fun Words(modifier: Modifier) = Column(modifier) {
        StarredName(name, starred)
        Text(info, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
    }
    @Composable
    fun Menu(modifier: Modifier = Modifier, icon: @Composable () -> Unit) = Box(modifier) {
        if (small) Box(Modifier.size(32.dp).clip(CircleShape).combinedClickable(role = androidx.compose.ui.semantics.Role.Button) { open = true }, contentAlignment = Alignment.Center) { icon() }
        else IconButton({ open = true }) { icon() }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp)) { Acts(acts) { open = false } }
    }
    Surface(
        Modifier.fillMaxWidth().onGloballyPositioned { onWhere(it.boundsInRoot()) }.graphicsLayer { scaleX = size; scaleY = size }.padding(vertical = if (grid) 0.dp else 2.dp),
        color = back, shape = RoundedCornerShape(if (small) 14.dp else 20.dp),
    ) {
        val spot = remember { MenuSpot() }
        Box(Modifier.rightMenu(spot)) {
        val touch = Modifier.combinedClickable(onClick = onOpen, onLongClick = { open = true })
        if (grid) Column(touch) {
            Box(Modifier.fillMaxWidth().aspectRatio(if (big || flat) 2f else 1.05f).padding(if (small) 3.dp else 6.dp)) {
                Collage(inside, native, hot, if (small) 11.dp else 14.dp)
                if (picked) PickedMark(Modifier.align(Alignment.TopStart).padding(if (small) 2.dp else 6.dp))
                Menu(Modifier.align(Alignment.TopEnd)) {
                    Box(Modifier.size(if (small) 22.dp else 28.dp).clip(CircleShape).background(if (inside.isEmpty()) cs.surfaceContainerHighest else Color(0x80000000)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.MoreHoriz, "More", Modifier.size(18.dp), tint = if (inside.isEmpty()) cs.onSurfaceVariant else Color.White)
                    }
                }
            }
            if (small) Row(Modifier.padding(start = 5.dp, end = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Folder, null, Modifier.size(13.dp), tint = cs.primary)
                Text(name, Modifier.padding(start = 3.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
            }
            else Row(Modifier.padding(start = 10.dp, end = 12.dp, top = 2.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (hot) Icons.Rounded.FolderOpen else Icons.Rounded.Folder, null, Modifier.size(22.dp), tint = cs.primary)
                Spacer(Modifier.width(8.dp))
                Words(Modifier.weight(1f))
            }
        } else Row(touch.heightIn(min = if (small) 44.dp else 60.dp).padding(start = if (small) 4.dp else 8.dp, top = if (small) 4.dp else 6.dp, bottom = if (small) 4.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (small) 36.dp else 56.dp)) {
                Collage(inside, native, hot, if (small) 10.dp else 14.dp)
                if (picked) PickedMark(Modifier.align(Alignment.TopStart))
                // Beside files with the same pictures, this says it's a folder.
                if (inside.isNotEmpty()) Box(Modifier.align(Alignment.BottomEnd).size(22.dp).background(back, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Folder, null, Modifier.size(16.dp), tint = cs.primary) }
            }
            Spacer(Modifier.width(if (small) 8.dp else 12.dp))
            Words(Modifier.weight(1f))
            Menu { Icon(Icons.Rounded.MoreVert, "More") }
        }
        SpotMenu(spot) { Acts(acts, spot::close) }
        }
    }
}

/** The tick on a folder that's picked, like the one on files. */
@Composable
private fun PickedMark(modifier: Modifier) = Box(modifier.size(26.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
    Icon(Icons.Rounded.Check, "Picked", Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onPrimary)
}

/** A name, with a star after it for a favourite. */
@Composable
internal fun StarredName(name: String, starred: Boolean) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
    if (starred) Icon(Icons.Rounded.Star, "Favourite", Modifier.padding(start = 4.dp).size(15.dp), tint = MaterialTheme.colorScheme.primary)
}

/** Up to four pictures or videos as one, or a plain folder when there are none. */
@Composable
private fun Collage(files: List<Map<String, Any?>>, native: NativeBrowser, hot: Boolean, corner: androidx.compose.ui.unit.Dp) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(corner)).background(if (files.isEmpty()) cs.primary.copy(alpha = 0.1f) else Color.Transparent), contentAlignment = Alignment.Center) {
        if (files.isEmpty()) return@Box Icon(if (hot) Icons.Rounded.FolderOpen else Icons.Rounded.Folder, null, Modifier.fillMaxSize(0.42f), tint = cs.primary)
        val gap = Arrangement.spacedBy(2.dp)
        @Composable
        fun One(i: Int, modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) {
            val d = files[i]
            androidx.compose.runtime.key(d["id"]) { FileThumb(native, d) }
            if ((d["mime"] as? String).orEmpty().startsWith("video/")) Box(Modifier.fillMaxSize(0.36f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().background(Color(0x99000000), CircleShape))
                Icon(Icons.Rounded.PlayArrow, null, Modifier.fillMaxSize(0.7f), tint = Color.White)
            }
        }
        // Two and three share the space as well, so there's never a hole in it.
        Row(Modifier.fillMaxSize(), gap) {
            Column(Modifier.weight(1f).fillMaxHeight(), gap) {
                One(0, Modifier.weight(1f).fillMaxWidth())
                if (files.size > 3) One(2, Modifier.weight(1f).fillMaxWidth())
            }
            if (files.size > 1) Column(Modifier.weight(1f).fillMaxHeight(), gap) {
                One(1, Modifier.weight(1f).fillMaxWidth())
                if (files.size > 2) One(if (files.size > 3) 3 else 2, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/** Where you are: the downloads folder and the folders on the way. Tap one to go there. */
@Composable
internal fun FolderCrumbs(root: String, folder: String, onGo: (String) -> Unit, onPlace: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    LaunchedEffect(folder) { scroll.animateScrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
            @Composable
            fun Part(name: String, to: String) {
                val here = to == folder
                Text(
                    name, Modifier.clip(RoundedCornerShape(10.dp)).combinedClickable(enabled = !here) { onGo(to) }.padding(horizontal = 6.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLarge, color = if (here) cs.onSurface else cs.primary, maxLines = 1,
                )
            }
            Part(root, "")
            val parts = folder.split('/').filter { it.isNotEmpty() }
            parts.forEachIndexed { i, p ->
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                Part(p, parts.take(i + 1).joinToString("/"))
            }
        }
        if (onPlace != null) IconButton(onPlace) { Icon(Icons.Rounded.FolderSpecial, "Change where files are saved", tint = cs.onSurfaceVariant) }
    }
}

/** Folders within reach of the finger while something is carried, however far down the list it came from. */
@Composable
internal fun DropTray(carry: Carry, pane: Int, folder: String, root: String, folders: List<String>, full: (String) -> String, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    AnimatedVisibility(carry.on, modifier, enter = slideInVertically(Motion.move()) { it } + fadeIn(), exit = slideOutVertically(Motion.move()) { it } + fadeOut()) {
        Column(Modifier.fillMaxWidth().background(cs.surfaceContainerHighest, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 18.dp)) {
            Text(if (carry.what.isNullOrEmpty()) "Drop on a folder" else "Drop on a folder, or drag ${if (carry.ids.size > 1) "them" else "it"} out of here", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxLines = 3) {
                @Composable
                fun Spot(to: String, name: String, icon: ImageVector) {
                    // A place in the tray, not the tile of the same folder in the list.
                    val key = Carry.Spot(pane, to)
                    val hot = carry.over == key
                    val back by animateColorAsState(if (hot) cs.primary else cs.surfaceContainerLow, Motion.fade(), label = "spot")
                    Row(
                        Modifier.onGloballyPositioned { carry.place(key, it.boundsInRoot(), true) }.clip(RoundedCornerShape(16.dp)).background(back)
                            .border(1.dp, cs.outlineVariant, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icon, null, Modifier.size(20.dp), tint = if (hot) cs.onPrimary else cs.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge, color = if (hot) cs.onPrimary else cs.onSurface)
                    }
                }
                Spot(Carry.NEW, "New folder", Icons.Rounded.CreateNewFolder)
                if (folder.isNotEmpty()) FolderPath.parent(folder).let { Spot(full(it), if (it.isEmpty()) root.substringAfterLast('/') else FolderPath.name(it), Icons.Rounded.ArrowUpward) }
                for (f in folders) if (carry.fits(full(f))) Spot(full(f), FolderPath.name(f), Icons.Rounded.Folder)
            }
        }
    }
}

/** Files and folders on their way to another folder, which is looked for by opening it. Folders of the downloads folder start with [DIR]. */
internal class Held(val ids: List<String>, val copy: Boolean)

/** Lies over the bottom of the list while something is on its way, with what puts it down here. */
@Composable
internal fun HeldBar(held: Held?, busy: Boolean, tiny: Boolean, onHere: () -> Unit, onNew: () -> Unit, onStop: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    // Kept while the bar slides away, so its words don't go first.
    var last by remember { mutableStateOf(held) }
    if (held != null) last = held
    AnimatedVisibility(held != null, modifier, enter = slideInVertically(Motion.move()) { it } + fadeIn(), exit = slideOutVertically(Motion.move()) { it } + fadeOut()) {
        val h = last ?: return@AnimatedVisibility
        Row(
            Modifier.fillMaxWidth().padding(12.dp).background(cs.surfaceContainerHighest, RoundedCornerShape(28.dp)).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onStop, enabled = !busy) { Icon(Icons.Rounded.Close, "Stop") }
            if (tiny) Text("${h.ids.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            else Text("${h.ids.size} to ${if (h.copy) "copy" else "move"}", Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!tiny) IconButton(onNew, enabled = !busy) { Icon(Icons.Rounded.CreateNewFolder, "New folder") }
            androidx.compose.material3.Button(onHere, enabled = !busy) {
                Icon(if (h.copy) Icons.Rounded.ContentCopy else Icons.AutoMirrored.Rounded.DriveFileMove, if (!tiny) null else if (h.copy) "Copy here" else "Move here", Modifier.size(18.dp))
                if (!tiny) Spacer(Modifier.width(8.dp))
                if (!tiny) Text(if (h.copy) "Copy here" else "Move here")
            }
        }
    }
}

/** Asks for a new folder's name and makes it in [parent]. Answers with its path, or null. [full] turns a path into its address when it's elsewhere on the phone. */
internal suspend fun AppState.newDownloadFolder(parent: String, all: List<String>, full: (String) -> String = { it }): String? {
    val name = askName(this, "New folder", "", "Create")?.let(FolderPath::clean) ?: return null
    val path = FolderPath.join(parent, name)
    // The same name in other capitals is the same folder on a phone.
    all.firstOrNull { it.equals(path, true) }?.let { return it }
    if (model.native.call("folderMake", mapOf("folder" to full(path))) != true) {
        ui.notify("Couldn't make this folder", Icons.Rounded.ReportProblem, tone = NoticeTone.BAD)
        return null
    }
    return path
}

/** Lets the person pick one of the folders in the downloads folder, or make one. "" is the downloads folder itself. */
internal suspend fun AppState.pickDownloadFolder(root: String, all: List<String>, current: String, except: String? = null, title: String = "Move to"): String? {
    val list = all.filter { except == null || !FolderPath.isInside(it, except) }
    val to = ui.pick(
        title, Icons.AutoMirrored.Rounded.DriveFileMove,
        listOf(Choice(Carry.NEW, "New folder") { SettingIcon(Icons.Rounded.CreateNewFolder) }, Choice("", root) { SettingIcon(Icons.Rounded.FolderSpecial) }) +
            list.map { f -> Choice(f, FolderPath.name(f), FolderPath.parent(f).ifEmpty { null }) { SettingIcon(Icons.Rounded.Folder) } },
        current,
    ) ?: return null
    return if (to == Carry.NEW) newDownloadFolder("", all) else to
}

/** Asks where downloads go from now on, and whether the files there move along. True when something changed. */
internal suspend fun AppState.changeDownloadPlace(): Boolean {
    val now = model.native.call("downloadPlace") as? Map<*, *>
    val label = now?.get("label") as? String ?: PhoneFolder.USUAL
    val all = now?.get("all") == true
    val how = ui.pick(
        "Save downloads in", Icons.Rounded.FolderSpecial,
        listOf(
            Choice("usual", PhoneFolder.USUAL, "Shows what secur-ify saved") { SettingIcon(Icons.Rounded.Folder) },
            Choice("all", "${PhoneFolder.USUAL}, all files", "Android asks you to allow it") { SettingIcon(Icons.Rounded.Visibility) },
            Choice("other", if (all && label != PhoneFolder.USUAL) label else "Another folder", if (all && label != PhoneFolder.USUAL) "Tap for another one" else "On the phone or a memory card") { SettingIcon(Icons.Rounded.FolderOpen) },
        ),
        if (!all) "usual" else if (label == PhoneFolder.USUAL) "all" else "other",
    ) ?: return false
    if (how == "usual" && !all) return false
    // The picker can only start in a folder that's there.
    if (how == "all") model.native.call("folderMake", mapOf("folder" to ""))
    val tree = if (how == "usual") null else docFiles.pickFolder(PhoneFolder.usual) ?: return false
    val next = if (tree == null) PhoneFolder.USUAL else Picked(activity, tree).label
    val bring = next != label && ui.confirm("Move your files too?", "From $label to $next", "Move", "Leave them", icon = Icons.AutoMirrored.Rounded.DriveFileMove)
    if (bring) ui.notify("Moving your files", Icons.AutoMirrored.Rounded.DriveFileMove, long = true)
    val left = model.native.call("downloadPlaceSet", mapOf("tree" to tree?.toString(), "bring" to bring)) as? Int
    when {
        left == null -> ui.notify("Couldn't use this folder", Icons.Rounded.ReportProblem, tone = NoticeTone.BAD)
        left > 0 -> ui.notify("$left ${if (left == 1) "file" else "files"} couldn't be moved", Icons.Rounded.ReportProblem, tone = NoticeTone.BAD, detail = "Still in $label")
        else -> ui.notify("Downloads go to $next", Icons.Rounded.FolderSpecial, tone = NoticeTone.GOOD)
    }
    return left != null
}
