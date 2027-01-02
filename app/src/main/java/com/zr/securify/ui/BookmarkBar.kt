package com.zr.securify.ui

import androidx.compose.ui.graphics.Color
import com.zr.securify.data.ThemeArea
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.core.isTablet
import com.zr.securify.data.BookmarkFolder
import com.zr.securify.data.SiteLink

/** Whether the bookmark bar shows, from the setting: always, on tablets, or never. */
@Composable
fun bookmarkBarShown(): Boolean = when (LocalApp.current.settings.bookmarkBar) {
    "always" -> true
    "tablet" -> isTablet()
    else -> false
}

private val BarHeight = 40.dp

/** One thing on the bar: a folder or a bookmark. Ids are folder ids and bookmark addresses, as the library keeps them. */
internal class BarEntry(val id: String, val folder: BookmarkFolder?, val link: SiteLink?)

/**
 * The bookmark bar under the address bar, like a desktop browser's: your
 * top-level folders and bookmarks. Tap to open, tap a folder to see inside,
 * hold for more. Hold and drag to move an item along the bar, or drop it on
 * a folder to put it inside.
 */
@Composable
fun BookmarkBar(paneId: String, tab: BrowserTab) {
    val app = LocalApp.current
    val lib = app.library
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val entries = lib.foldersIn("").map { BarEntry(it.id, it, null) } + lib.bookmarksIn("").map { BarEntry(it.url, null, it) }
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragBy by remember { mutableStateOf(Offset.Zero) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var intoFolder by remember { mutableStateOf<String?>(null) }
    var gapX by remember { mutableStateOf<Float?>(null) }
    var barRect by remember { mutableStateOf(Rect.Zero) }
    // The folder whose list is open. With the mouse, going along the bar opens the next one's instead.
    var opened by remember { mutableStateOf<String?>(null) }
    // A bookmark dragged off the bar, over a pane: a drop opens it there or in a new pane.
    var outside by remember { mutableStateOf(false) }
    val band = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.toPx() }
    val current by rememberUpdatedState(entries)
    // The bar stays while its pane switches tabs, and each item's touch handler starts only once,
    // so it has to look these up on each touch or it would open pages in an older tab.
    val tabNow by rememberUpdatedState(tab)
    val paneNow by rememberUpdatedState(paneId)

    /** Where a drop at [at] would go: into a folder, or before the item at an index among its own kind. */
    fun target(at: Offset): Pair<String?, Int> {
        val moving = current.firstOrNull { it.id == dragId } ?: return null to -1
        for (e in current) {
            if (e.id == moving.id || e.folder == null) continue
            val r = bounds[e.id] ?: continue
            val inner = Rect(r.left + r.width * 0.22f, r.top - 8f, r.right - r.width * 0.22f, r.bottom + 8f)
            if (inner.contains(at) && !(moving.folder != null && lib.isInside(e.id, moving.id))) return e.id to -1
        }
        val sameKind = current.filter { (it.folder != null) == (moving.folder != null) && it.id != moving.id }
        val index = sameKind.count { e -> bounds[e.id]?.let { it.center.x < at.x } == true }
        return null to index
    }

    fun drop() {
        val moving = current.firstOrNull { it.id == dragId } ?: return
        val (folder, index) = target(finger)
        if (folder != null) {
            if (moving.folder != null) lib.moveFolder(moving.id, folder) else moving.link?.let { lib.moveBookmark(it, folder) }
            app.ui.toast("Moved to ${lib.folder(folder)?.name ?: "the folder"}")
        } else if (index >= 0 && barRect.contains(finger)) {
            val folders = current.filter { it.folder != null }.map { it.id }.toMutableList()
            val marks = current.filter { it.link != null }.map { it.id }.toMutableList()
            val list = if (moving.folder != null) folders else marks
            list.remove(moving.id)
            list.add(index.coerceIn(0, list.size), moving.id)
            lib.reorderIn("", folders + marks)
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .height(BarHeight)
            .onGloballyPositioned { barRect = it.boundsInRoot() }
            .areaBackground(ThemeArea.BOOKBAR)
            .zIndex(if (dragId != null) 3f else 0f)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val scroll = rememberScrollState()
        Row(
            Modifier.weight(1f).fillMaxHeight().wheelAcross(scroll).horizontalScroll(scroll, enabled = dragId == null),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (entries.isEmpty()) {
                Text(
                    "Bookmarks you add show up here",
                    Modifier.padding(horizontal = 10.dp),
                    style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant,
                )
            }
            for (e in entries) key(e.id) {
                val dragging = dragId == e.id
                val lift by animateFloatAsState(if (dragging) 1f else 0f, tween(160), label = "lift")
                val hovered = intoFolder == e.id
                BarChip(
                    e,
                    highlighted = hovered, open = opened == e.id,
                    modifier = Modifier
                        .onGloballyPositioned { bounds[e.id] = it.boundsInRoot() }
                        .zIndex(if (dragging) 2f else 0f)
                        .graphicsLayer {
                            if (dragging) {
                                translationX = dragBy.x
                                translationY = dragBy.y
                                // Over a pane the drop hints draw it under the finger instead.
                                alpha = if (outside) 0f else 1f
                            }
                            scaleX = 1f + 0.06f * lift
                            scaleY = 1f + 0.06f * lift
                            shadowElevation = 12f * lift
                            shape = RoundedCornerShape(12.dp)
                            clip = lift > 0f
                        }
                        .otherClicks(
                            onMiddle = e.link?.let { l -> { app.model.newTab(url = l.url, secure = tabNow.secure, pane = paneNow, show = false, opener = tabNow.id) } },
                        ) { at -> app.showBarMenu(current.firstOrNull { it.id == e.id } ?: e, tabNow, paneNow, at) }
                        .pointerInput(e.id) {
                            awaitPointerEventScope {
                                while (true) {
                                    val down = awaitPointerEvent(PointerEventPass.Main).changes
                                        // A right or middle click was already dealt with, and must not open the bookmark too.
                                        .firstOrNull { it.pressed && !it.previousPressed && !it.isConsumed } ?: continue
                                    // The bookmark as it is now, with any edits made since the handler started.
                                    val item = current.firstOrNull { it.id == e.id } ?: e
                                    val origin = (bounds[e.id]?.topLeft ?: Offset.Zero) + down.position
                                    var moved = Offset.Zero
                                    var released = false
                                    // A short press opens it; moving early lets the bar scroll; holding starts a hold.
                                    val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                        while (true) {
                                            val ev = awaitPointerEvent(PointerEventPass.Main)
                                            val c = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                                            if (!c.pressed) { released = true; return@withTimeoutOrNull false }
                                            moved += c.positionChange()
                                            if (moved.getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull false
                                        }
                                        false
                                    } == null
                                    if (released) {
                                        if (item.link != null) app.model.navigate(tabNow, item.link.url, fromHome = false)
                                        else app.openBarFolder(e.id, tabNow, paneNow, { opened = it }) { current.filter { it.folder != null }.mapNotNull { f -> bounds[f.id]?.let { f.id to it } } }
                                        continue
                                    }
                                    if (!held) continue
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dragId = e.id
                                    dragBy = Offset.Zero
                                    finger = origin
                                    var travel = 0f
                                    while (true) {
                                        val ev = awaitPointerEvent(PointerEventPass.Main)
                                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!c.pressed) break
                                        val d = c.positionChange()
                                        c.consume()
                                        dragBy += d
                                        finger += d
                                        travel += d.getDistance()
                                        val url = item.link?.url
                                        outside = url != null && travel > viewConfiguration.touchSlop &&
                                            app.hoverPaneDrop(finger, item.link?.title.orEmpty().ifEmpty { url }, paneNow, barRect, band)
                                        if (outside) {
                                            intoFolder = null
                                            gapX = null
                                        } else if (travel > viewConfiguration.touchSlop) {
                                            val (f, i) = target(finger)
                                            intoFolder = f
                                            gapX = if (f == null && i >= 0) {
                                                val moving = current.firstOrNull { it.id == e.id }
                                                val same = current.filter { (it.folder != null) == (moving?.folder != null) && it.id != e.id }
                                                val before = same.getOrNull(i)?.let { bounds[it.id]?.left }
                                                before ?: same.lastOrNull()?.let { bounds[it.id]?.right }
                                            } else null
                                        }
                                    }
                                    if (travel <= viewConfiguration.touchSlop) app.showBarMenu(item, tabNow, paneNow, origin)
                                    else if (outside && item.link != null) app.dropLink(item.link.url, false)
                                    else drop()
                                    outside = false
                                    app.drag.hoverLink(null, null)
                                    dragId = null
                                    dragBy = Offset.Zero
                                    intoFolder = null
                                    gapX = null
                                }
                            }
                        },
                )
            }
        }
        Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(20.dp).background(cs.outlineVariant))
        // On a narrow bar only the icon shows, so the bookmarks get the room.
        val narrow = with(androidx.compose.ui.platform.LocalDensity.current) { barRect.width.toDp() } in 1.dp..560.dp
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).clickable { app.openLibrary(tab, 0) }.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Bookmarks, if (narrow) "All bookmarks" else null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
            if (!narrow) {
                Spacer(Modifier.width(8.dp))
                Text("All bookmarks", style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
    // Where the item would land, as a thin line in the accent colour.
    val gx = gapX
    if (gx != null && dragId != null) {
        val primary = cs.primary
        Box(
            Modifier.fillMaxWidth().height(0.dp).zIndex(4f).drawBehind {
                val left = gx - barRect.left
                drawRect(primary, Offset(left - 1.5f, -36.dp.toPx()), androidx.compose.ui.geometry.Size(3f, 32.dp.toPx()))
            },
        )
    }
}

@Composable
private fun BarChip(e: BarEntry, highlighted: Boolean, open: Boolean, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted || open) cs.primary.copy(alpha = 0.18f) else Color.Transparent)
            .then(if (highlighted) Modifier.border(1.5.dp, cs.primary, RoundedCornerShape(12.dp)) else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .widthIn(max = 200.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (e.folder != null) Icon(if (highlighted || open) Icons.Rounded.FolderOpen else Icons.Rounded.Folder, null, Modifier.size(18.dp), tint = cs.primary)
        else SiteIcon(e.link!!.url, 18.dp, title = e.link.title)
        // A bookmark set to icon only shows just its icon here.
        if (e.link?.iconOnly != true) {
            Spacer(Modifier.width(8.dp))
            Text(
                e.folder?.name ?: e.link!!.title.ifBlank { e.link.url },
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/**
 * A folder's bookmarks in a small floating list under the bar; folders inside open in the same list. The list goes
 * along with the mouse to the other folders of the bar, which are at [spots], like in a desktop browser. [onOpen]
 * hears which one it's at, and null once it's closed.
 */
private fun AppState.openBarFolder(id: String, tab: BrowserTab, paneId: String, onOpen: (String?) -> Unit, spots: () -> List<Pair<String, Rect>>) = ui.launch {
    val gap = 6f * activity.resources.displayMetrics.density
    fun under(r: Rect) = Offset(r.left, r.bottom + gap)
    val from = spots().firstOrNull { it.first == id }?.second ?: return@launch
    try { ui.popup<Unit>(under(from)) {
        val lib = LocalApp.current.library
        /** The folder on the bar it hangs from, and the one in the list. */
        var root by remember { mutableStateOf(id) }
        var folder by remember { mutableStateOf(id) }
        val at = under(spots().firstOrNull { it.first == root }?.second ?: from)
        androidx.compose.runtime.LaunchedEffect(root) { onOpen(root) }
        androidx.compose.runtime.SideEffect {
            onMouse { p, click ->
                val (to, r) = spots().firstOrNull { it.second.contains(p) } ?: return@onMouse false
                // A click on the one that's open closes it.
                if (to == root) return@onMouse false
                root = to
                folder = to
                moveTo(under(r))
                click
            }
        }
        FloatingCard(width = 300.dp) {
            if (lib.folder(folder) == null) {
                close()
                return@FloatingCard
            }
            // Going into a folder slides its list in from the right; going back slides from the left,
            // and the card grows or shrinks to fit.
            androidx.compose.animation.AnimatedContent(
                folder,
                transitionSpec = {
                    val to = lib.pathTo(targetState).size
                    val was = lib.pathTo(initialState).size
                    // Along the bar it slides the way the mouse went.
                    val bar = lib.foldersIn("").map { it.id }
                    val deeper = if (targetState in bar && initialState in bar) bar.indexOf(targetState) > bar.indexOf(initialState) else to > was
                    val dir = if (deeper) 1 else -1
                    (androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(240)) { it / 3 * dir } +
                        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)))
                        .togetherWith(
                            androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(240)) { -it / 3 * dir } +
                                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)),
                        )
                        .using(androidx.compose.animation.SizeTransform(clip = true) { _, _ -> androidx.compose.animation.core.tween(240) })
                },
                label = "barFolder",
            ) { shown ->
                val here = lib.folder(shown) ?: return@AnimatedContent
                androidx.compose.foundation.layout.Column {
                    FloatingHeader(here.name, "${lib.countIn(shown)} bookmarks")
                    if (here.parent.isNotEmpty()) FloatingRow(Icons.AutoMirrored.Rounded.ArrowBack, lib.folder(here.parent)?.name ?: "Back") { folder = here.parent }
                    FloatingDivider()
                    val subs = lib.foldersIn(shown)
                    val marks = lib.bookmarksIn(shown)
                    if (subs.isEmpty() && marks.isEmpty()) {
                        Text("Nothing in here yet", Modifier.padding(horizontal = 18.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    for (f in subs) {
                        FloatingRow(Icons.Rounded.Folder, f.name, onLongClick = { close(); showBarMenu(BarEntry(f.id, f, null), tab, paneId, at) }) { folder = f.id }
                    }
                    for (m in marks) {
                        FloatingRow(
                            null, m.title.ifBlank { m.url }, hint = com.zr.securify.core.UrlUtil.host(m.url),
                            touch = Modifier.otherClicks({ openBehind(m.url) }) { spot -> showBarMenu(BarEntry(m.url, null, m), tab, paneId, spot) }.folderItemDrag(this@popup, m, paneId) { showBarMenu(BarEntry(m.url, null, m), tab, paneId, at) },
                            trailing = { SiteIcon(m.url, 18.dp, title = m.title) },
                        ) {
                            close()
                            model.navigate(tab, m.url, fromHome = false)
                        }
                    }
                }
            }
        }
    } } finally { onOpen(null) }
}

/**
 * Hold a bookmark in a folder's list for its menu, or hold and drag it to a pane, or a pane's
 * edge, to open it there. The list gets out of the way during the drag. Letting go over the
 * bars puts it back.
 */
@Composable
private fun Modifier.folderItemDrag(list: OverlayScope, link: SiteLink, paneId: String, onHold: () -> Unit): Modifier {
    val app = LocalApp.current
    val haptics = LocalHapticFeedback.current
    val hold by rememberUpdatedState(onHold)
    val place = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val dragging = remember { booleanArrayOf(false) }
    // Going back in the middle of a drag closes the list, and the hints have to go with it.
    DisposableEffect(Unit) { onDispose { if (dragging[0]) app.drag.hoverLink(null, null) } }
    return this
        .onGloballyPositioned { place[0] = it }
        .pointerInput(link.url) {
            var finger = Offset.Zero
            var from = Offset.Zero
            var over = false
            fun end(cancelled: Boolean) {
                val dragged = dragging[0]
                val took = !cancelled && over && app.dropLink(link.url, false)
                dragging[0] = false
                over = false
                app.drag.hoverLink(null, null)
                if (took || (!dragged && !cancelled)) list.close() else list.ghost(false)
                if (!dragged && !cancelled) hold()
            }
            detectDragGesturesAfterLongPress(
                onDragStart = { p ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    from = place[0]?.takeIf { it.isAttached }?.localToRoot(p) ?: p
                    finger = from
                },
                onDrag = { change, by ->
                    change.consume()
                    finger += by
                    // One pane that can't be split has nowhere to drop, so holding only opens the menu.
                    val somewhere = app.model.canSplit || app.model.panes.size > 1
                    if (!dragging[0] && somewhere && (finger - from).getDistance() > 16.dp.toPx()) {
                        dragging[0] = true
                        list.ghost(true)
                    }
                    if (dragging[0]) {
                        // Everything above this pane's page: its tab strip, address and bookmarks.
                        val pane = app.drag.paneRect(paneId) ?: Rect.Zero
                        val bars = Rect(pane.left, 0f, pane.right, (app.ui.bars[paneId]?.bottom ?: pane.top) + BarHeight.toPx())
                        over = app.hoverPaneDrop(finger, link.title.ifBlank { link.url }, paneId, bars, 0f)
                    }
                },
                onDragEnd = { end(false) },
                onDragCancel = { end(true) },
            )
        }
}

/** The hold menu for a bar item, as a small floating menu where you pressed. */
internal fun AppState.showBarMenu(e: BarEntry, tab: BrowserTab, paneId: String, at: Offset) = ui.launch {
    val lib = library
    val appUi = ui
    appUi.popup<Unit>(at) {
        fun run(f: suspend () -> Unit) { close(); appUi.launch { f() } }
        FloatingCard(width = 290.dp) {
            val link = e.link
            val folder = e.folder
            if (link != null) {
                FloatingHeader(link.title.ifBlank { link.url }, link.url) { SiteIcon(link.url, 24.dp, title = link.title) }
                FloatingDivider()
                FloatingRow(Icons.Rounded.Tab, "Open in new tab") {
                    run { model.newTab(url = link.url, secure = tab.secure, pane = paneId, show = !settings.newTabsInBackground, opener = tab.id) }
                }
                FloatingRow(Icons.Rounded.Shield, "Open in secure tab", tint = App.colors.secondary) {
                    run { model.newTab(url = link.url, secure = true, pane = paneId, show = !settings.newTabsInBackground, opener = tab.id) }
                }
                if (model.canSplit) FloatingRow(Icons.Rounded.VerticalSplit, "Open beside this page") { run { showSplitPicker(paneId, link.url, tab.secure) } }
                FloatingDivider()
                FloatingRow(Icons.Outlined.Edit, "Edit or move", hint = "Name, address and folder") { run { editBookmark(link) } }
                FloatingRow(Icons.Rounded.Home, "Add to home screen") { run { addToHome(link) } }
                FloatingRow(Icons.Rounded.ContentCopy, "Copy address") {
                    run {
                        val cm = activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Address", link.url))
                        appUi.toast("Address copied")
                    }
                }
                FloatingRow(Icons.Outlined.DeleteOutline, "Delete", tint = MaterialTheme.colorScheme.error) {
                    run {
                        val index = lib.bookmarks.indexOf(link)
                        lib.removeBookmark(link)
                        appUi.snack("Deleted ${link.title.ifBlank { "bookmark" }}", "Undo") { lib.restoreBookmark(index, link) }
                    }
                }
            } else if (folder != null) {
                FloatingHeader(folder.name, "${lib.countIn(folder.id)} bookmarks") {
                    Icon(Icons.Rounded.Folder, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                }
                FloatingDivider()
                FloatingRow(Icons.Rounded.Tab, "Open all in new tabs") {
                    run {
                        val marks = lib.bookmarksIn(folder.id)
                        marks.forEach { m -> model.newTab(url = m.url, secure = tab.secure, pane = paneId, show = false, opener = tab.id) }
                        appUi.toast(if (marks.isEmpty()) "No bookmarks in ${folder.name}" else "Opened ${marks.size} tabs")
                    }
                }
                FloatingRow(Icons.Rounded.CreateNewFolder, "New folder inside") {
                    run { askName(this@showBarMenu, "New folder", "", "Create")?.let { lib.addFolder(it, folder.id) } }
                }
                FloatingRow(Icons.Outlined.Edit, "Rename") {
                    run { askName(this@showBarMenu, "Rename folder", folder.name, "Save")?.let { lib.renameFolder(folder.id, it) } }
                }
                FloatingRow(Icons.AutoMirrored.Rounded.DriveFileMove, "Move to") {
                    run { pickFolder(this@showBarMenu, folder.id, folder.parent)?.let { lib.moveFolder(folder.id, it) } }
                }
                FloatingRow(Icons.Outlined.DeleteOutline, "Delete", tint = MaterialTheme.colorScheme.error) {
                    run {
                        val n = lib.countIn(folder.id)
                        val sure = n == 0 || appUi.confirm(
                            "Delete ${folder.name}?",
                            "The $n ${if (n == 1) "bookmark" else "bookmarks"} in it will be deleted too.",
                            yes = "Delete", danger = true,
                        )
                        if (sure) lib.deleteFolder(folder.id)
                    }
                }
            }
        }
    }
}
