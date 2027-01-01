package com.zr.securify.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SwipeLeft
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import com.zr.securify.browser.Axis
import com.zr.securify.browser.LayoutNode
import com.zr.securify.browser.LayoutPreset
import com.zr.securify.browser.Layouts
import com.zr.securify.browser.PaneNode
import com.zr.securify.browser.SplitNode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The page menu for one pane: quick buttons on top, then the user's own items in pages you swipe between. */
@Composable
fun OverlayScope.MenuSheet(paneId: String, startEditing: Boolean = false, floating: Boolean = false) {
    val app = LocalApp.current
    val model = app.model
    val library = app.library
    val cs = MaterialTheme.colorScheme
    val tab = model.tabInPane(paneId)
    val hasPage = tab.created && !tab.showHome && tab.url.startsWith("http")
    val canBookmark = !tab.showHome && tab.url.startsWith("http")
    var editing by remember { mutableStateOf(startEditing) }

    fun run(action: () -> Unit) {
        close()
        action()
    }

    val entries = MenuItems.forTab(app, paneId, tab, floating = floating, run = ::run)

    // As a pane the menu fills the height, so its buttons rest on the bottom edge.
    val side = LocalSidePanel.current
    Column(Modifier.then(if (side) Modifier.fillMaxHeight() else Modifier).padding(start = 12.dp, end = 12.dp, bottom = 8.dp).navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().background(cs.surfaceContainerHigh, RoundedCornerShape(28.dp)).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconButton(onClick = { run { model.native.tab("back", tab.id) } }, enabled = tab.canBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
            }
            IconButton(onClick = { run { model.native.tab("forward", tab.id) } }, enabled = tab.canForward) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Forward")
            }
            IconButton(onClick = { run { model.native.tab("reload", tab.id) } }, enabled = hasPage) {
                Icon(Icons.Rounded.Refresh, "Reload")
            }
            val marked = library.isBookmarked(tab.url)
            IconButton(
                onClick = { run { app.toggleBookmarkFor(tab) } },
                enabled = canBookmark,
            ) {
                Icon(
                    if (marked) Icons.Rounded.Star else Icons.Rounded.StarOutline, "Bookmark",
                    tint = if (marked) cs.primary else androidx.compose.material3.LocalContentColor.current,
                )
            }
            IconButton(onClick = { run { model.goHome(tab) } }, enabled = !tab.showHome) {
                Icon(Icons.Outlined.Home, "Home")
            }
        }
        Spacer(Modifier.height(8.dp))
        AnimatedContent(
            editing,
            modifier = if (side) Modifier.weight(1f) else Modifier.animateContentSize(tween(260)),
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) },
            label = "menu",
        ) { edit ->
            if (edit) MenuEditGrid(tab, floating = floating, onDone = { if (floating) close() else editing = false })
            else Column(Modifier.fillMaxWidth()) {
                // Zoom needs the full width for its buttons, so it sits above the tiles.
                entries.firstOrNull { it.def.id == "zoom" }?.let { e ->
                    ZoomRow(e, tab, Modifier.background(cs.surfaceContainerHigh, RoundedCornerShape(28.dp)).padding(vertical = 2.dp))
                    Spacer(Modifier.height(8.dp))
                }
                MenuPages(entries.filter { it.def.id != "zoom" }, MenuHome(paneId, tab, floating, ::run) { editing = true }) { editing = true }
            }
        }
    }
}

@Composable
private fun MenuPages(entries: List<MenuEntry>, home: MenuHome, onEdit: () -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    if (LocalSidePanel.current) {
        // The pane on the right is tall enough for every item, so there are no pages to swipe.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cols = (maxWidth.value / 88).toInt().coerceIn(3, 6)
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) { TileRows(entries, cols, home) }
                // Same place as Done in the editor, so the finger can stay put.
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp), horizontalArrangement = Arrangement.End) {
                    FilledTonalButton(onClick = onEdit) {
                        Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Edit menu")
                    }
                }
            }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = (maxWidth.value / 88).toInt().coerceIn(4, 6)
        val perPage = cols * 2
        val pageCount = if (entries.isEmpty()) 1 else ceil(entries.size / perPage.toDouble()).toInt()
        val pager = rememberPagerState { pageCount }
        val tileWidth = maxWidth / cols
        val hint = pageCount > 1 && !app.settings.menuHintSeen

        // The first time the menu has more than one page, peek at the next one.
        LaunchedEffect(hint) {
            if (!hint) return@LaunchedEffect
            delay(450)
            pager.animateScrollBy(72f * app.activity.resources.displayMetrics.density, tween<Float>(320))
            pager.animateScrollToPage(0, animationSpec = tween(380))
        }
        LaunchedEffect(pager) {
            snapshotFlow { pager.settledPage }.collect { p ->
                if (p > 0 && !app.settings.menuHintSeen) app.settings.update { menuHintSeen = true }
            }
        }

        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(224.dp)) {
                if (entries.isEmpty()) {
                    Text(
                        "Everything is hidden",
                        Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                } else {
                    HorizontalPager(pager, Modifier.fillMaxSize(), verticalAlignment = Alignment.Top) { p ->
                        TileRows(entries.drop(p * perPage).take(perPage), cols, home)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(48.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (pageCount > 1) {
                        for (i in 0 until pageCount) {
                            val w by animateDpAsState(if (i == pager.currentPage) 22.dp else 8.dp, tween(220), label = "dot")
                            Box(
                                Modifier
                                    .padding(horizontal = 3.dp, vertical = 12.dp)
                                    .size(w, 8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (i == pager.currentPage) cs.primary else cs.outlineVariant)
                                    .clickable { scope.launch { pager.animateScrollToPage(i) } },
                            )
                        }
                    }
                    if (hint) {
                        val nudge by rememberInfiniteTransition(label = "nudge").animateFloat(
                            0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "nudge",
                        )
                        Row(
                            Modifier.padding(start = 10.dp).offset { IntOffset((-6 * nudge * density).roundToInt(), 0) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.SwipeLeft, null, Modifier.size(18.dp), tint = cs.primary)
                            Spacer(Modifier.width(4.dp))
                            Text("Swipe for more", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                        }
                    }
                }
                IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, "Edit menu") }
            }
        }
    }
}

/** Which page menu an item is in, for its own menu. [run] shuts the page menu before an action runs. */
private class MenuHome(val paneId: String, val tab: com.zr.securify.browser.BrowserTab, val floating: Boolean, val run: (() -> Unit) -> Unit, val edit: () -> Unit)

/** The menu of one item, where it was right clicked. */
@Composable
private fun ItemMenu(id: String, spot: MenuSpot, home: MenuHome) = SpotMenu(spot) {
    MenuItemMenu(id, home.paneId, home.tab, home.floating, run = { spot.close(); home.run(it) }, done = spot::close, edit = { spot.close(); home.edit() })
}

/** What moves the items of a menu with the mouse. [ids] are the ones that can be moved, as they stand. */
private class ItemMover(private val app: AppState, private val floating: Boolean, private val scope: kotlinx.coroutines.CoroutineScope) {
    val reorder = Reorder()
    val bounds = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>()

    /** The items that don't show, or are on another page, keep their places. */
    private fun save(ids: List<String>, from: Int, to: Int) {
        if (from !in ids.indices || to !in ids.indices) return
        val now = ids.toMutableList().apply { add(to, removeAt(from)) }
        app.settings.setMenuOrder(floating, MenuItems.ordered(app.settings.menuOrderOf(floating)).map { it.id }.withOrder(now))
    }

    @Composable
    fun Modifier.moves(ids: List<String>): Modifier {
        val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
        fun tick() = haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        return mouseCarry(
            find = { p -> ids.firstOrNull { bounds[it]?.contains(p) == true } },
            start = { id, at -> if (reorder.start(ids, bounds, id, at)) tick() },
            move = { if (reorder.move(it)) tick() },
            end = { dropped -> if (dropped) scope.launch { reorder.drop { f, t -> save(ids, f, t) } } else reorder.cancel() },
        )
    }

    @Composable
    fun Modifier.movable(id: String): Modifier {
        val shift by rememberShift(reorder, id)
        val lifted = reorder.isLifted(id)
        return zIndex(if (lifted) 5f else 0f)
            .onGloballyPositioned { if (!reorder.busy) bounds[id] = it.wholeBoundsInRoot() }
            .graphicsLayer {
                val t = if (lifted) reorder.liftedOffset() else if (reorder.busy) shift else androidx.compose.ui.geometry.Offset.Zero
                translationX = t.x; translationY = t.y
                val k = if (lifted && !reorder.landing) 1.08f else 1f
                scaleX = k; scaleY = k
            }
    }
}

/** Menu items in fixed columns that share the width, so a row never wraps early. */
@Composable
private fun TileRows(entries: List<MenuEntry>, cols: Int, home: MenuHome) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val mover = remember(home.floating) { ItemMover(app, home.floating, scope) }
    with(mover) {
        Column(Modifier.fillMaxWidth().moves(entries.map { it.def.id })) {
            entries.chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    for (i in 0 until cols) {
                        val e = row.getOrNull(i)
                        androidx.compose.runtime.key(e?.def?.id ?: i) {
                            val spot = remember { MenuSpot() }
                            Box(Modifier.weight(1f).then(if (e == null) Modifier else Modifier.movable(e.def.id)), contentAlignment = Alignment.Center) {
                                if (e != null) Box(Modifier.rightMenu(spot)) {
                                    ActionTile(e.icon, e.label, e.active, e.onTap, enabled = e.enabled, count = e.count, onHold = { spot.at = androidx.compose.ui.geometry.Offset(40f, 40f) })
                                    ItemMenu(e.def.id, spot, home)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Pick a pane layout: one, two, three, 2 x 2, 3 x 2 and more. */
fun AppState.showLayoutSheet() = ui.launch {
    ui.sheet<Unit> {
        val model = LocalApp.current.model
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp).navigationBarsPadding()) {
            Text("Pane layout", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LayoutPreset.entries.forEach { preset ->
                    Column(
                        Modifier.clip(RoundedCornerShape(14.dp)).clickable {
                            model.applyPreset(preset)
                            close()
                        }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LayoutIcon(preset)
                        Spacer(Modifier.height(6.dp))
                        Text(preset.label, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    model.evenOutPanes()
                    close()
                }) {
                    Icon(Icons.Outlined.AutoAwesomeMosaic, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Even out sizes")
                }
            }
        }
    }
}

@Composable
fun LayoutIcon(preset: LayoutPreset) {
    val ids = List(preset.count) { "$it" }
    Box(Modifier.size(72.dp, 50.dp)) { LayoutDrawing(Layouts.build(preset, ids)) }
}

@Composable
fun LayoutDrawing(node: LayoutNode, highlight: String? = null) {
    val color = MaterialTheme.colorScheme.primary
    when (node) {
        is PaneNode -> Box(
            Modifier
                .fillMaxSize()
                .padding(1.5.dp)
                .background(color.copy(alpha = if (node.id == highlight) 0.55f else 0.18f), RoundedCornerShape(4.dp))
                .androidBorder(color),
        )
        is SplitNode -> {
            val total = node.weights.sum()
            if (node.axis == Axis.HORIZONTAL) Row(Modifier.fillMaxSize()) {
                node.children.forEachIndexed { i, c -> Box(Modifier.weight((node.weights[i] / total).toFloat()).fillMaxSize()) { LayoutDrawing(c, highlight) } }
            } else Column(Modifier.fillMaxSize()) {
                node.children.forEachIndexed { i, c -> Box(Modifier.weight((node.weights[i] / total).toFloat()).fillMaxSize()) { LayoutDrawing(c, highlight) } }
            }
        }
    }
}

private fun Modifier.androidBorder(color: androidx.compose.ui.graphics.Color) =
    this.then(Modifier.border(1.5.dp, color, RoundedCornerShape(4.dp)))

/** Adds the tab's page to bookmarks, or takes it out, with a message to match. */
fun AppState.toggleBookmarkFor(tab: com.zr.securify.browser.BrowserTab) {
    val folder = if (settings.bookmarkLastFolder) settings.lastBookmarkFolder else ""
    val added = library.toggleBookmark(tab.title, tab.url, folder)
    if (added && !tab.secure) model.snapPage(tab)
    if (added) bookmarkAddedNotice(tab.url) else ui.notify(
        "Removed from bookmarks", Icons.Rounded.BookmarkRemove,
        actions = listOf("Undo" to { library.toggleBookmark(tab.title, tab.url, folder); Unit }),
    )
}

/** "Added to bookmarks" with the folder it went to, and a Move button that picks another folder. */
fun AppState.bookmarkAddedNotice(url: String) {
    val link = library.bookmarks.firstOrNull { it.url == url } ?: return
    val where = library.folder(link.folder)?.name
    ui.notify(
        if (where == null) "Added to bookmarks" else "Added to $where", Icons.Rounded.Bookmark, tone = NoticeTone.GOOD,
        actions = listOf(
            "Edit" to {
                ui.launch { library.bookmarks.firstOrNull { it.url == url }?.let { editBookmark(it) } }
                Unit
            },
        ),
    )
}

/** The page menu as a small floating list by the menu button. */
@Composable
fun OverlayScope.FloatingPageMenu(paneId: String) {
    val app = LocalApp.current
    val model = app.model
    val cs = MaterialTheme.colorScheme
    val tab = model.tabInPane(paneId)
    val hasPage = tab.created && !tab.showHome && tab.url.startsWith("http")
    val canBookmark = !tab.showHome && tab.url.startsWith("http")
    fun run(action: () -> Unit) {
        close()
        action()
    }
    val entries = MenuItems.forTab(app, paneId, tab, floating = true, run = ::run)
    FloatingCard(width = 280.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            IconButton(onClick = { run { model.native.tab("back", tab.id) } }, enabled = tab.canBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
            }
            IconButton(onClick = { run { model.native.tab("forward", tab.id) } }, enabled = tab.canForward) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Forward")
            }
            IconButton(onClick = { run { model.native.tab("reload", tab.id) } }, enabled = hasPage) {
                Icon(Icons.Rounded.Refresh, "Reload")
            }
            val marked = app.library.isBookmarked(tab.url)
            IconButton(onClick = { run { app.toggleBookmarkFor(tab) } }, enabled = canBookmark) {
                Icon(
                    if (marked) Icons.Rounded.Star else Icons.Rounded.StarOutline, "Bookmark",
                    tint = if (marked) cs.primary else androidx.compose.material3.LocalContentColor.current,
                )
            }
            IconButton(onClick = { run { model.goHome(tab) } }, enabled = !tab.showHome) {
                Icon(Icons.Outlined.Home, "Home")
            }
        }
        FloatingDivider()
        if (entries.isEmpty()) {
            Text(
                "Everything is hidden",
                Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
        }
        fun edit() = run { app.ui.launch { app.ui.sheet<Unit> { MenuSheet(paneId, startEditing = true, floating = true) } } }
        val scope = rememberCoroutineScope()
        val mover = remember { ItemMover(app, floating = true, scope) }
        val home = MenuHome(paneId, tab, true, ::run, ::edit)
        with(mover) {
            Column(Modifier.fillMaxWidth().moves(entries.map { it.def.id })) {
                for (e in entries) androidx.compose.runtime.key(e.def.id) {
                    val spot = remember { MenuSpot() }
                    Box(Modifier.fillMaxWidth().movable(e.def.id).rightMenu(spot)) {
                        if (e.def.id == "zoom") ZoomRow(e, tab)
                        else FloatingRow(e.icon, e.label, active = e.active, enabled = e.enabled, onLongClick = { spot.at = androidx.compose.ui.geometry.Offset(80f, 40f) }, trailing = if (e.count == 0) null else ({ CountBadge(e.count) })) { e.onTap() }
                        ItemMenu(e.def.id, spot, home)
                    }
                }
            }
        }
        FloatingDivider()
        FloatingRow(Icons.Outlined.Edit, "Edit menu") { edit() }
    }
}
