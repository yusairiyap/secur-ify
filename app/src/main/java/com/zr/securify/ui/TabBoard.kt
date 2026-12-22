package com.zr.securify.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserModel
import com.zr.securify.browser.BrowserTab
import com.zr.securify.browser.Layouts
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil
import kotlin.math.roundToInt

/** What the overview is showing. */
private sealed interface BoardView {
    data object Panes : BoardView
    data class Pane(val id: String) : BoardView
    data class Group(val id: String) : BoardView
    data object Secure : BoardView
    data object Closed : BoardView
}

/**
 * All tabs on a tablet: every pane is a board with its own cards, side by side, so tabs can be
 * carried from one to the other. A search at the top looks through all of them, and the side
 * lists the panes, groups, secure tabs and what was closed lately.
 */
@Composable
fun OverlayScope.TabBoard(paneId: String) {
    val app = LocalApp.current
    val model = app.model
    val drag = remember { CardDrag() }
    drag.afterPane = { close() }
    var look by remember { mutableStateOf<BoardView>(BoardView.Panes) }
    // What it was showing can go away: a closed pane, an emptied group.
    val gone = when (val l = look) {
        is BoardView.Pane -> l.id !in model.panes
        is BoardView.Group -> model.groupById(l.id) == null
        BoardView.Closed -> model.closedTabs.isEmpty()
        else -> false
    }
    if (gone) look = BoardView.Panes
    var query by remember { mutableStateOf("") }
    var at by remember(query) { mutableIntStateOf(0) }
    val found = if (query.isBlank()) emptyList() else TabSearch.find(query, model.tabs.toList()) { TabSearch.score(query, it.label, it.url, model.groupById(it.groupId)?.name) }
    fun open(tab: BrowserTab) { model.showTab(tab.id, model.ownerOf(tab)); close() }

    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val wide = maxWidth >= 840.dp
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ close() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                if (wide) Text(
                    "${model.tabs.size} ${if (model.tabs.size == 1) "tab" else "tabs"}", Modifier.width(150.dp).padding(start = 6.dp),
                    style = MaterialTheme.typography.titleLarge, maxLines = 1,
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    SearchPill(query, { query = it }, onMove = { by -> at = (at + by).coerceIn(0, (found.size - 1).coerceAtLeast(0)) }) {
                        found.getOrNull(at)?.let { open(it) }
                    }
                }
                BoardButtons(paneId = (look as? BoardView.Pane)?.id ?: model.focusedPane.takeIf { it in model.panes } ?: paneId)
            }
            if (!wide) LookChips(look) { look = it; query = "" }
            Row(Modifier.weight(1f).fillMaxWidth().imePadding()) {
                if (wide) SideList(look, Modifier.width(236.dp).fillMaxHeight()) { look = it; query = "" }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (query.isNotBlank()) Found(query, found, at, ::open)
                    else AnimatedContent(look, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "look") { l ->
                        when (l) {
                            BoardView.Panes -> Boards(paneId, drag)
                            is BoardView.Pane -> if (l.id in model.panes) Tabs(l.id, drag, Modifier.fillMaxSize().padding(horizontal = 8.dp))
                            is BoardView.Group -> Flat(model.tabsInGroup(l.id), -1)
                            BoardView.Secure -> Flat(model.tabs.filter { it.secure }, -1)
                            BoardView.Closed -> ClosedList { close() }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            drag.id != null, Modifier.align(Alignment.BottomCenter).widthIn(max = 720.dp),
            enter = slideInVertically(tween(180)) { it } + fadeIn(tween(180)), exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(180)),
        ) {
            // Kept while it slides away, when nothing is held any more.
            val id = remember { drag.id }
            if (id != null) DropBar(id, drag)
        }
    }

    // The held card follows the finger above everything else.
    val held = model.tabById(drag.id)
    val from = drag.id?.let { drag.cards[it] }
    if (held != null && from != null) {
        val d = LocalDensity.current
        Box(
            Modifier.offset { (drag.finger - drag.grab).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
                .size(with(d) { from.width.toDp() }, with(d) { from.height.toDp() })
                .graphicsLayer { scaleX = 1.04f; scaleY = 1.04f },
        ) { TabCard(held, model.ownerOf(held), null, lifted = true, onClose = {}) }
    }
}

@Composable
private fun SearchPill(query: String, onQuery: (String) -> Unit, onMove: (Int) -> Unit, onGo: () -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    // With a real keyboard you can type straight away. Without one, the on-screen one would cover half the tabs.
    LaunchedEffect(Unit) { if (app.keys.hasKeyboard) focus.focusWhenReady() }
    Row(
        Modifier.widthIn(max = 560.dp).fillMaxWidth().height(46.dp).clip(CircleShape).background(App.colors.pill).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text("Search tabs", style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
            BasicTextField(
                query, onQuery,
                Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { e ->
                    val down = e.type == KeyEventType.KeyDown
                    when (e.key) {
                        Key.DirectionDown -> { if (down) onMove(1); true }
                        Key.DirectionUp -> { if (down) onMove(-1); true }
                        Key.Enter, Key.NumPadEnter -> { if (down) onGo(); true }
                        else -> false
                    }
                },
                singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface), cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, autoCorrectEnabled = false), keyboardActions = KeyboardActions(onGo = { onGo() }),
            )
        }
        if (query.isNotEmpty()) IconButton({ onQuery("") }) { Icon(Icons.Rounded.Close, "Clear", Modifier.size(20.dp)) }
    }
}

@Composable
private fun OverlayScope.BoardButtons(paneId: String) {
    val app = LocalApp.current
    val model = app.model
    val list = app.settings.switcherList
    var menu by remember { mutableStateOf(false) }
    IconButton({ model.newTab(secure = false, pane = paneId); close() }) { Icon(Icons.Rounded.Add, "New tab") }
    IconButton({ model.newTab(secure = true, pane = paneId); close() }) { Icon(Icons.Rounded.Shield, "New secure tab", tint = App.colors.secondary) }
    IconButton({ app.settings.update { switcherList = !list } }) {
        Icon(if (list) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList, if (list) "Show as pictures" else "Show as a list")
    }
    Box {
        IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text("Use the phone's overview") }, onClick = { menu = false; app.settings.update { tabletSwitcher = false } })
            DropdownMenuItem(text = { Text("Close all tabs") }, onClick = { menu = false; model.closeAllTabs(); close() })
        }
    }
}

// ---- What to look at -----------------------------------------------------------

private class Place(val look: BoardView, val name: String, val count: Int, val icon: ImageVector, val tint: Color? = null)

@Composable
private fun places(model: BrowserModel): List<Place> {
    val names = Layouts.positionNames(model.root)
    val secure = model.tabs.count { it.secure }
    return buildList {
        add(Place(BoardView.Panes, if (model.multiPane) "All panes" else "All tabs", model.tabs.size, Icons.Rounded.SpaceDashboard))
        if (model.multiPane) for (p in model.panes) add(Place(BoardView.Pane(p), names[p]?.ifBlank { null } ?: "Pane", model.tabsIn(p).size, Icons.Rounded.Tab))
        for (g in model.groups) add(Place(BoardView.Group(g.id), g.name, model.tabsInGroup(g.id).size, Icons.Rounded.Tab, g.value))
        if (secure > 0) add(Place(BoardView.Secure, "Secure tabs", secure, Icons.Rounded.Shield, App.colors.secondary))
        if (model.closedTabs.isNotEmpty()) add(Place(BoardView.Closed, "Closed lately", model.closedTabs.size, Icons.Rounded.History))
    }
}

@Composable
private fun SideList(look: BoardView, modifier: Modifier, onLook: (BoardView) -> Unit) {
    val model = LocalApp.current.model
    val cs = MaterialTheme.colorScheme
    Column(modifier.verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (model.multiPane) PaneMap((look as? BoardView.Pane)?.id) { onLook(if (look == BoardView.Pane(it)) BoardView.Panes else BoardView.Pane(it)) }
        for (p in places(model)) {
            val on = p.look == look
            val ink = if (on) cs.onSecondaryContainer else cs.onSurface
            Row(
                Modifier.fillMaxWidth().height(46.dp).clip(CircleShape).background(if (on) cs.secondaryContainer else Color.Transparent)
                    .clickable { onLook(p.look) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (p.look is BoardView.Group) Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(13.dp).background(p.tint ?: ink, CircleShape)) }
                else Icon(p.icon, null, Modifier.size(20.dp), tint = p.tint ?: if (on) ink else cs.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${p.count}", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LookChips(look: BoardView, onLook: (BoardView) -> Unit) {
    val model = LocalApp.current.model
    val scroll = rememberScrollState()
    Row(Modifier.fillMaxWidth().wheelAcross(scroll).horizontalScroll(scroll).padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (p in places(model)) SmallChip("${p.name}  ${p.count}", p.look == look) { onLook(p.look) }
    }
}

/** The panes in small, where they are on screen. Tap one to see only its tabs. */
@Composable
private fun PaneMap(on: String?, onPick: (String) -> Unit) {
    val model = LocalApp.current.model
    val cs = MaterialTheme.colorScheme
    @Suppress("UNUSED_VARIABLE") val tick = model.layoutTick
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 10.dp).aspectRatio(1.6f)) {
        val w = maxWidth
        val h = maxHeight
        for ((pane, r) in Layouts.rects(model.root)) {
            val here = pane == on
            Box(
                Modifier.offset(w * r.left.toFloat(), h * r.top.toFloat()).size(w * r.width.toFloat(), h * r.height.toFloat()).padding(2.dp)
                    .clip(RoundedCornerShape(12.dp)).background(if (here) cs.primaryContainer else cs.surfaceContainerHigh)
                    .border(1.5.dp, if (pane == model.focusedPane) cs.primary else Color.Transparent, RoundedCornerShape(12.dp))
                    .clickable { onPick(pane) },
                contentAlignment = Alignment.Center,
            ) { Text("${model.tabsIn(pane).size}", style = MaterialTheme.typography.titleMedium, color = if (here) cs.onPrimaryContainer else cs.onSurface) }
        }
    }
}

// ---- The tabs --------------------------------------------------------------------

/** One board per pane, as many side by side as there's room for. */
@Composable
private fun OverlayScope.Boards(paneId: String, drag: CardDrag) {
    val model = LocalApp.current.model
    if (!model.multiPane) return Tabs(paneId.takeIf { it in model.panes } ?: model.panes.first(), drag, Modifier.fillMaxSize().padding(horizontal = 8.dp))
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 8.dp, end = 12.dp, bottom = 12.dp)) {
        val cols = (maxWidth / 300.dp).toInt().coerceIn(1, model.panes.size)
        val rows = model.panes.chunked(cols)
        // Too many to share the height: each keeps enough to be useful, and the rows scroll.
        val each = ((maxHeight - 10.dp * (rows.size - 1)) / rows.size).coerceAtLeast(280.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in rows) Row(Modifier.fillMaxWidth().height(each), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (p in row) androidx.compose.runtime.key(p) { Board(p, drag, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun OverlayScope.Board(pane: String, drag: CardDrag, modifier: Modifier) {
    val model = LocalApp.current.model
    val cs = MaterialTheme.colorScheme
    val names = Layouts.positionNames(model.root)
    val over = drag.board == pane
    val edge by animateColorAsState(if (over) cs.primary else if (pane == model.focusedPane) cs.outline.copy(alpha = 0.6f) else Color.Transparent, tween(160), label = "edge")
    DisposableEffect(pane) { onDispose { drag.boards.remove(pane) } }
    Column(
        modifier.onGloballyPositioned { drag.boards[pane] = it.boundsInRoot() }
            .clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainerLow.copy(alpha = if (over) 1f else 0.7f)).border(2.dp, edge, RoundedCornerShape(24.dp)),
    ) {
        Row(Modifier.fillMaxWidth().height(46.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(names[pane]?.ifBlank { null } ?: "Pane", Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${model.tabsIn(pane).size}", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
            IconButton({ model.newTab(pane = pane); close() }) { Icon(Icons.Rounded.Add, "New tab in this pane", Modifier.size(20.dp)) }
            IconButton({ model.closePane(pane) }) { Icon(Icons.Outlined.CloseFullscreen, "Close this pane. Its tabs move to another one", Modifier.size(18.dp)) }
        }
        Tabs(pane, drag, Modifier.weight(1f).fillMaxWidth())
    }
}

/** A pane's tabs, as pictures or as a list. */
@Composable
private fun OverlayScope.Tabs(pane: String, drag: CardDrag, modifier: Modifier) {
    val app = LocalApp.current
    if (!app.settings.switcherList) return TabGrid(pane, pane, drag, modifier, cell = 170, fewest = 1, badges = false)
    val haptics = LocalHapticFeedback.current
    LazyColumn(modifier, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 80.dp)) {
        items(app.model.tabsIn(pane), key = { it.id }) { t ->
            val place = remember { arrayOfNulls<Rect>(1) }
            DisposableEffect(t.id) { onDispose { if (drag.cards[t.id] === place[0] && drag.id != t.id) drag.cards.remove(t.id) } }
            TabLine(
                t, pane, false,
                Modifier.animateItem().onGloballyPositioned { val r = it.boundsInRoot(); place[0] = r; drag.cards[t.id] = r }
                    .graphicsLayer { alpha = if (drag.id == t.id) 0.25f else 1f }
                    .cardDrag(t, drag) { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
            )
        }
    }
}

/** One tab as a line. */
@Composable
private fun OverlayScope.TabLine(tab: BrowserTab, pane: String, picked: Boolean, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val model = app.model
    val cs = MaterialTheme.colorScheme
    val shown = model.paneOfTab(tab.id) != null
    val group = model.groupById(tab.groupId)
    Row(
        modifier.fillMaxWidth().padding(vertical = 2.dp).height(56.dp).clip(RoundedCornerShape(16.dp))
            .background(if (picked) cs.primaryContainer else if (shown) cs.secondaryContainer.copy(alpha = 0.7f) else Color.Transparent)
            .otherClicks(onMiddle = { model.closeTab(tab.id) }) { app.showTabOptions(tab, pane, { model.closeTab(tab.id) }, this@TabLine) }
            .clickable { model.showTab(tab.id, pane); close() }.padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (group != null) { Box(Modifier.size(4.dp, 28.dp).background(group.value, CircleShape)); Spacer(Modifier.width(10.dp)) }
        SiteIcon(tab.url, 22.dp, tab.favicon, tab.title)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tab.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!tab.showHome && tab.url.isNotEmpty()) Text(UrlUtil.host(tab.url), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (tab.secure) Icon(Icons.Rounded.Shield, "Secure", Modifier.padding(horizontal = 6.dp).size(16.dp), tint = App.colors.secondary)
        MiniButton(Icons.Rounded.MoreVert, "More") { app.showTabOptions(tab, pane, { model.closeTab(tab.id) }, this@TabLine) }
        MiniButton(Icons.Rounded.Close, "Close tab") { model.closeTab(tab.id) }
        Spacer(Modifier.width(6.dp))
    }
}

/** What a search found: tabs first, then ones closed lately. */
@Composable
private fun OverlayScope.Found(query: String, found: List<BrowserTab>, at: Int, onOpen: (BrowserTab) -> Unit) {
    val model = LocalApp.current.model
    val closed = TabSearch.find(query, model.closedTabs.toList()) { TabSearch.score(query, it.title, it.url) }
    if (found.isEmpty() && closed.isEmpty()) return EmptyState(Icons.Rounded.SearchOff, "No tabs match")
    Flat(found, at, closed)
}

/** Tabs from anywhere in one grid. Tapping one shows it in the pane it belongs to. */
@Composable
private fun OverlayScope.Flat(tabs: List<BrowserTab>, at: Int, closed: List<BrowserModel.ClosedTab> = emptyList()) {
    val app = LocalApp.current
    val model = app.model
    val list = app.settings.switcherList
    val names = if (model.multiPane) Layouts.positionNames(model.root) else emptyMap()
    val state = rememberLazyGridState()
    LaunchedEffect(at) { if (at in tabs.indices) state.animateScrollToItem(at) }
    LazyVerticalGrid(
        if (list) GridCells.Fixed(1) else GridCells.Adaptive(190.dp), Modifier.fillMaxSize(), state,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(if (list) 0.dp else 12.dp),
    ) {
        itemsIndexed(tabs, key = { _, t -> t.id }) { i, t ->
            val pane = model.ownerOf(t)
            if (list) TabLine(t, pane, i == at, Modifier.animateItem())
            else Box(
                Modifier.animateItem().aspectRatio(0.8f).then(if (i == at) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp)).padding(3.dp) else Modifier)
                    .otherClicks(onMiddle = { model.closeTab(t.id) }) { app.showTabOptions(t, pane, { model.closeTab(t.id) }, this@Flat) },
            ) { TabCard(t, pane, names[pane], onClose = { model.closeTab(t.id) }) }
        }
        if (closed.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Text("Closed lately", Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
            items(closed, span = { GridItemSpan(maxLineSpan) }) { c -> ClosedLine(c) { close() } }
        }
    }
}

@Composable
private fun ClosedList(onDone: () -> Unit) {
    val closed = LocalApp.current.model.closedTabs
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { items(closed) { ClosedLine(it, onDone) } }
}

@Composable
private fun ClosedLine(c: BrowserModel.ClosedTab, onDone: () -> Unit) {
    val model = LocalApp.current.model
    ListRow({ SiteIcon(c.url, 22.dp, title = c.title) }, c.title.ifBlank { UrlUtil.host(c.url) }, UrlUtil.host(c.url)) { model.reopenClosed(which = c); onDone() }
}
