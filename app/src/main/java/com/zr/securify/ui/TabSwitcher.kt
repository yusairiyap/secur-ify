package com.zr.securify.ui

import com.zr.securify.core.isTablet
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ViewQuilt
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Output
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.browser.FRect
import com.zr.securify.browser.Layouts
import com.zr.securify.browser.TabGroup
import com.zr.securify.core.App
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val Gap = 12.dp
private val Side = 12.dp
private val Header = 52.dp

/** A tab being held in the overview, and where the finger is. */
internal class CardDrag {
    var id by mutableStateOf<String?>(null)
    var finger by mutableStateOf(Offset.Zero)
    var grab = Offset.Zero
    var lastTarget: String? = null
    val cards = HashMap<String, Rect>()
    val spots = HashMap<String, Rect>()
    val headers = HashMap<String, Rect>()

    /** The panes' boards when they're all on screen at once, and the one under the finger. */
    val boards = HashMap<String, Rect>()
    var board by mutableStateOf<String?>(null)

    /** Over the split map: the pane, and the side for a new pane (no side: show it in that pane). */
    var target by mutableStateOf<Pair<String, SplitSide?>?>(null)

    /** Closes the tab list after a drop that puts the tab in a pane, so you see it there. */
    var afterPane: (() -> Unit)? = null

    fun spotUnder(): String? = spots.entries.firstOrNull { it.value.contains(finger) }?.key

    /** Works out [target] from where the finger is on the split map. */
    fun aim(model: com.zr.securify.browser.BrowserModel) {
        val map = spots["map"]
        if (map == null || !map.contains(finger)) {
            target = null
            return
        }
        val fx = ((finger.x - map.left) / map.width.coerceAtLeast(1f)).toDouble()
        val fy = ((finger.y - map.top) / map.height.coerceAtLeast(1f)).toDouble()
        val (pane, r) = Layouts.rects(model.root).entries.firstOrNull { (_, r) ->
            fx >= r.left && fx <= r.left + r.width && fy >= r.top && fy <= r.top + r.height
        } ?: run { target = null; return }
        val rx = ((fx - r.left) / r.width).toFloat()
        val ry = ((fy - r.top) / r.height).toFloat()
        val edges = listOf(SplitSide.LEFT to rx, SplitSide.RIGHT to 1f - rx, SplitSide.TOP to ry, SplitSide.BOTTOM to 1f - ry)
        val (side, d) = edges.minBy { it.second }
        target = when {
            !model.canSplit -> pane to null
            // With one pane, showing the tab there is just a tap, so the middle splits too.
            !model.multiPane || d < 0.3f -> pane to side
            else -> pane to null
        }
    }
}

/**
 * All tabs as cards. Tap one to show it in the pane you came from, hold one to
 * drag it to a new place or into a group, swipe one sideways to close it.
 */
@Composable
fun OverlayScope.TabSwitcher(paneId: String) {
    val app = LocalApp.current
    val model = app.model
    val drag = remember { CardDrag() }
    drag.afterPane = { close() }
    // With panes, each pane lists its own tabs; null shows every tab.
    var view by remember { mutableStateOf<String?>(if (model.multiPane) paneId else null) }
    if (view != null && view !in model.panes) view = null
    val target = view ?: paneId
    val tabs = if (view == null) model.tabs else model.tabsIn(view!!)
    var menuOpen by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var at by remember(query) { androidx.compose.runtime.mutableIntStateOf(0) }
    val found = if (query.isBlank()) emptyList() else TabSearch.find(query, model.tabs.toList()) { TabSearch.score(query, it.label, it.shownUrl, model.groupById(it.groupId)?.name) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.windowInsetsPadding(WindowInsets.statusBars).fillMaxWidth().height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton({ close() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text(
                    if (query.isNotBlank()) "${found.size} found" else "${tabs.size} ${if (tabs.size == 1) "tab" else "tabs"}",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                )
                Box {
                    IconButton({ menuOpen = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                    DropdownMenu(menuOpen, { menuOpen = false }) {
                        if (isTablet()) DropdownMenuItem(text = { Text("Show panes side by side") }, onClick = { menuOpen = false; app.settings.update { tabletSwitcher = true } })
                        DropdownMenuItem(text = { Text("Close all tabs") }, onClick = {
                            menuOpen = false
                            model.closeAllTabs()
                            close()
                        })
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(start = Side, end = Side, bottom = 8.dp), contentAlignment = Alignment.Center) {
                SearchPill(query, { query = it }, onMove = { by -> at = (at + by).coerceIn(0, (found.size - 1).coerceAtLeast(0)) }) {
                    found.getOrNull(at)?.let { model.showTab(it.id, model.ownerOf(it)); close() }
                }
            }
            // A search looks through every pane, so the panes make way for what it found.
            if (query.isNotBlank()) Box(Modifier.weight(1f).fillMaxWidth().imePadding()) { Found(query, found, at, list = false, cell = 150.dp) }
            if (model.multiPane && query.isBlank()) PaneChips(view, paneId) { view = it }
            if (query.isBlank()) AnimatedContent(
                view,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                label = "paneTabs",
                modifier = Modifier.weight(1f),
            ) { v -> TabGrid(v ?: paneId, v, drag, Modifier.fillMaxSize()) }
        }

        if (query.isBlank()) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            AnimatedContent(
                drag.id,
                transitionSpec = {
                    (slideInVertically(tween(180)) { it } + fadeIn(tween(180))) togetherWith
                        (slideOutVertically(tween(180)) { it } + fadeOut(tween(180)))
                },
                label = "bottom",
            ) { id ->
                if (id == null) NewTabButtons(target) else DropBar(id, drag)
            }
        }

        // The held card follows the finger above everything else.
        val held = model.tabById(drag.id)
        val heldRect = drag.id?.let { drag.cards[it] }
        if (held != null && heldRect != null) {
            val d = LocalDensity.current
            Box(
                Modifier
                    .offset { (drag.finger - drag.grab).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
                    .size(with(d) { heldRect.width.toDp() }, with(d) { heldRect.height.toDp() })
                    .graphicsLayer { scaleX = 1.05f; scaleY = 1.05f },
            ) {
                TabCard(held, target, null, lifted = true, onClose = {})
            }
        }
    }
}

/** The split screen in small, with [pane] filled in. */
@Composable
internal fun PaneGlyph(pane: String, modifier: Modifier, color: Color) {
    val model = LocalApp.current.model
    @Suppress("UNUSED_VARIABLE") val tick = model.layoutTick
    val rects = Layouts.rects(model.root)
    val line = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        for ((id, r) in rects) {
            val tl = Offset(r.left.toFloat() * size.width + 1.5f, r.top.toFloat() * size.height + 1.5f)
            val sz = Size(r.width.toFloat() * size.width - 3f, r.height.toFloat() * size.height - 3f)
            if (id == pane) drawRoundRect(color, tl, sz, CornerRadius(4f))
            else drawRoundRect(line, tl, sz, CornerRadius(4f), style = Stroke(2f))
        }
    }
}

/** One chip per pane, named by where it is, and one for every tab. */
@Composable
private fun PaneChips(view: String?, from: String, onPick: (String?) -> Unit) {
    val model = LocalApp.current.model
    val names = Layouts.positionNames(model.root)
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (pane in model.panes) {
            val count = model.tabsIn(pane).size
            FilterChip(
                selected = view == pane,
                onClick = { onPick(pane) },
                label = { Text("${names[pane] ?: "Pane"} · $count" + if (pane == from) " (here)" else "") },
                leadingIcon = {
                    PaneGlyph(pane, Modifier.size(22.dp, 16.dp), cs.primary)
                },
            )
        }
        FilterChip(selected = view == null, onClick = { onPick(null) }, label = { Text("All · ${model.tabs.size}") })
    }
}

@Composable
private fun OverlayScope.NewTabButtons(paneId: String) {
    val model = LocalApp.current.model
    val surface = App.colors.surface
    Box(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to surface.copy(alpha = 0f), 0.35f to surface.copy(alpha = 0.95f), 1f to surface))
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.widthIn(max = 520.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(
                onClick = { model.newTab(secure = false, pane = paneId); close() },
                modifier = Modifier.weight(1f).height(52.dp),
            ) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("New tab")
            }
            Button(
                onClick = { model.newTab(secure = true, pane = paneId); close() },
                modifier = Modifier.weight(1f).height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = App.colors.deep, contentColor = Color.White),
            ) {
                Icon(Icons.Rounded.Shield, null)
                Spacer(Modifier.width(8.dp))
                Text("Secure tab")
            }
        }
    }
}

/** Drop spots shown while a tab is held: start a group, leave a group, close. */
@Composable
internal fun DropBar(tabId: String, drag: CardDrag) {
    val model = LocalApp.current.model
    val grouped = model.tabById(tabId)?.groupId != null
    val split = model.canSplit || model.multiPane
    Column(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            when (drag.spotUnder()) {
                "group" -> "Let go to start a new group"
                "leave" -> "Let go to take it out of its group"
                "close" -> "Let go to close it"
                "map" -> "Let go to put it in that pane"
                else -> "Drop on a spot below"
            },
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DropSpot("group", Icons.Outlined.LibraryAdd, "New group", drag, false, Modifier.fillMaxWidth())
                if (grouped) DropSpot("leave", Icons.Rounded.Output, "Leave group", drag, false, Modifier.fillMaxWidth())
                DropSpot("close", Icons.Outlined.DeleteOutline, "Close", drag, true, Modifier.fillMaxWidth())
            }
            if (split) SplitMapSpot(drag, Modifier.weight(1.3f))
        }
    }
}

@Composable
private fun DropSpot(
    id: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    drag: CardDrag,
    danger: Boolean,
    modifier: Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val over = drag.id != null && drag.spotUnder() == id
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(over) { if (over) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    DisposableEffect(id) { onDispose { drag.spots.remove(id) } }
    // Lights up the same way as the pane map: a soft fill in its colour, an edge and a small lift.
    val tint = if (danger) cs.error else cs.primary
    val fill = if (danger) cs.errorContainer else cs.primaryContainer
    val fg by animateColorAsState(if (over) (if (danger) cs.onErrorContainer else cs.onPrimaryContainer) else cs.onSurface, tween(160), label = "spotFg")
    val bg by animateColorAsState(if (over) fill else cs.surfaceContainerHighest, tween(160), label = "spot")
    val edge by animateColorAsState(if (over) tint else Color.Transparent, tween(160), label = "spotEdge")
    val grow by animateFloatAsState(if (over) 1.03f else 1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 600f), label = "grow")
    Row(
        modifier
            .height(64.dp)
            .onGloballyPositioned { drag.spots[id] = it.boundsInRoot() }
            .graphicsLayer { scaleX = grow; scaleY = grow }
            .shadow(8.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .border(2.dp, edge, RoundedCornerShape(20.dp)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (over) fg else tint)
        Spacer(Modifier.width(8.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

private sealed class Slot {
    abstract val key: String
    abstract val rect: Rect
}

private class CardSlot(val tab: BrowserTab, override val rect: Rect) : Slot() {
    override val key get() = "slot-${tab.id}"
}

private class HeaderSlot(val group: TabGroup, val seg: Int, override val rect: Rect) : Slot() {
    override val key get() = "head-${group.id}-$seg"
}

private class BandSlot(val group: TabGroup, val seg: Int, override val rect: Rect) : Slot() {
    override val key get() = "band-${group.id}-$seg"
}

/**
 * The cards laid out by hand, so when one closes or moves the others slide
 * into their new places instead of jumping. Groups get a header and a soft
 * band in their colour.
 */
@Composable
internal fun OverlayScope.TabGrid(
    paneId: String, only: String?, drag: CardDrag, modifier: Modifier,
    /** How wide a card is at least, and the fewest side by side. */
    cell: Int = 200, fewest: Int = 2,
    /** Whether a card says which pane shows it. */
    badges: Boolean = true,
) {
    val app = LocalApp.current
    val model = app.model
    val closing = remember { mutableStateMapOf<String, Boolean>() }
    val initial = remember { model.tabs.map { it.id }.toSet() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val names = if (badges && model.multiPane) Layouts.positionNames(model.root) else emptyMap()
    @Suppress("UNUSED_VARIABLE") val tick = model.layoutTick

    fun closeCard(id: String) {
        if (closing[id] == true) return
        closing[id] = true
        scope.launch {
            delay(160)
            closing.remove(id)
            model.closeTab(id)
        }
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val cols = (maxWidth.value / cell).toInt().coerceIn(fewest, 6.coerceAtLeast(fewest))
        val full = maxWidth
        val cellW = (full - Side * 2 - Gap * (cols - 1)) / cols
        val cellH = cellW / 0.72f

        val slots = ArrayList<Slot>()
        var y = 4.dp
        var col = 0
        var seg = 0
        var current: String? = null
        var bandGroup: TabGroup? = null
        var bandTop = 0.dp
        fun newRow() {
            if (col != 0) { y += cellH + Gap; col = 0 }
        }
        fun dpRect(l: Dp, t: Dp, w: Dp, h: Dp) = Rect(l.value, t.value, l.value + w.value, t.value + h.value)
        fun closeBand() {
            val g = bandGroup ?: return
            newRow()
            slots.add(0, BandSlot(g, seg, dpRect(Side / 2, bandTop, full - Side, y - bandTop - Gap / 2)))
            y += Gap / 2
            bandGroup = null
        }
        for (tab in (if (only == null) model.tabs else model.tabsIn(only))) {
            val group = model.groupById(tab.groupId)
            if (group?.id != current) {
                closeBand()
                newRow()
                current = group?.id
                if (group != null) {
                    seg++
                    bandTop = y
                    bandGroup = group
                    slots.add(HeaderSlot(group, seg, dpRect(Side, y + 4.dp, full - Side * 2, Header - 6.dp)))
                    y += Header
                }
            }
            if (group != null && group.collapsed) continue
            slots.add(CardSlot(tab, dpRect(Side + (cellW + Gap) * col, y, cellW, cellH)))
            col++
            if (col == cols) { col = 0; y += cellH + Gap }
        }
        closeBand()
        newRow()
        val height = y + 110.dp

        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(height)) {
                for (slot in slots) {
                    key(slot.key) {
                        Placed(slot.rect) {
                            when (slot) {
                                is BandSlot -> Box(
                                    Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp))
                                        .background(slot.group.value.copy(alpha = if (App.colors.isDark) 0.14f else 0.09f)),
                                )
                                is HeaderSlot -> GroupHeader(slot.group, paneId, drag)
                                is CardSlot -> {
                                    val tab = slot.tab
                                    val gone = closing[tab.id] == true
                                    val scale by animateFloatAsState(if (gone) 0.85f else 1f, tween(160), label = "s")
                                    val alpha by animateFloatAsState(if (gone) 0f else 1f, tween(160), label = "a")
                                    val appear = remember { Animatable(if (tab.id in initial) 1f else 0.9f) }
                                    LaunchedEffect(Unit) { appear.animateTo(1f, tween(220)) }
                                    val swipe = remember { Animatable(0f) }
                                    val held = drag.id == tab.id
                                    // Its place is forgotten with it, unless another view has drawn the same tab since.
                                    val place = remember { arrayOfNulls<Rect>(1) }
                                    DisposableEffect(tab.id) { onDispose { if (drag.cards[tab.id] === place[0]) drag.cards.remove(tab.id) } }
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .onGloballyPositioned { val at = it.boundsInRoot(); place[0] = at; drag.cards[tab.id] = at }
                                            .graphicsLayer {
                                                val s = scale * appear.value
                                                scaleX = s; scaleY = s
                                                translationX = swipe.value
                                                this.alpha = (alpha * ((appear.value - 0.9f) * 10f).coerceIn(0f, 1f)) *
                                                    (1f - (abs(swipe.value) / (size.width * 1.2f)).coerceIn(0f, 1f)) *
                                                    (if (held) 0.25f else 1f)
                                            }
                                            .pointerInput(tab.id) {
                                                detectHorizontalDragGestures(
                                                    onDragEnd = {
                                                        scope.launch {
                                                            if (abs(swipe.value) > size.width * 0.4f) {
                                                                swipe.animateTo(if (swipe.value > 0) size.width * 1.3f else -size.width * 1.3f, tween(140))
                                                                model.closeTab(tab.id)
                                                            } else swipe.animateTo(0f)
                                                        }
                                                    },
                                                    onDragCancel = { scope.launch { swipe.animateTo(0f) } },
                                                ) { change, amount ->
                                                    change.consume()
                                                    scope.launch { swipe.snapTo(swipe.value + amount) }
                                                }
                                            }
                                            .otherClicks(onMiddle = { closeCard(tab.id) }) { app.showTabOptions(tab, paneId, { closeCard(tab.id) }, this@TabGrid) }
                                            .cardDrag(tab, drag) { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                                    ) {
                                        TabCard(tab, paneId, names[model.paneOfTab(tab.id)], onClose = { closeCard(tab.id) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Puts [content] at [rect] (in dp), sliding to new places when it changes. */
@Composable
internal fun Placed(rect: Rect, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    val x = remember { Animatable(rect.left) }
    val y = remember { Animatable(rect.top) }
    LaunchedEffect(rect.left) { x.animateTo(rect.left, tween(260)) }
    LaunchedEffect(rect.top) { y.animateTo(rect.top, tween(260)) }
    Box(
        Modifier
            .offset { with(d) { IntOffset(x.value.dp.roundToPx(), y.value.dp.roundToPx()) } }
            .size(rect.width.dp, rect.height.dp),
    ) { content() }
}

/** Hold a card, then drag: passing over another card moves it there and into that card's group. */
@Composable
internal fun Modifier.cardDrag(tab: BrowserTab, drag: CardDrag, onStart: () -> Unit): Modifier {
    val model = LocalApp.current.model
    val haptics = LocalHapticFeedback.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { origin = it.positionInRoot() }
        .pointerInput(tab.id) {
            detectDragGesturesAfterLongPress(
                onDragStart = { at ->
                    drag.id = tab.id
                    drag.grab = at
                    drag.finger = origin + at
                    drag.lastTarget = null
                    onStart()
                },
                onDragEnd = {
                    when (drag.spotUnder()) {
                        "group" -> {
                            val g = model.newGroup(tab.id)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            model.toast("Added to ${g.name}")
                        }
                        "leave" -> model.removeFromGroup(tab.id)
                        "close" -> model.closeTab(tab.id)
                        "map" -> {
                            val t = drag.target
                            if (t != null) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                val side = t.second
                                if (side != null) model.moveTabToNewPane(tab.id, t.first, side.axis, side.before)
                                else model.showTab(tab.id, t.first)
                                drag.afterPane?.invoke()
                            }
                        }
                        else -> {
                            // Let go over another pane's board: it's listed there from now on.
                            drag.board?.let { to ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                val over = drag.cards.entries.firstOrNull { (id, r) -> id != tab.id && r.contains(drag.finger) }?.key
                                model.assignTab(tab.id, to)
                                if (over != null) model.moveTabTo(tab.id, over)
                            }
                            val head = drag.headers.entries.firstOrNull { it.value.contains(drag.finger) }?.key
                            if (head != null && model.tabById(tab.id)?.groupId != head) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                model.addToGroup(tab.id, head)
                            }
                        }
                    }
                    drag.id = null
                    drag.target = null
                    drag.board = null
                },
                onDragCancel = { drag.id = null; drag.target = null; drag.board = null },
            ) { change, amount ->
                change.consume()
                drag.finger += amount
                val before = drag.target
                drag.aim(model)
                if (drag.target != null && drag.target != before) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val spot = drag.spotUnder()
                val own = model.tabById(tab.id)?.let { model.ownerOf(it) }
                val board = if (spot != null) null else drag.boards.entries.firstOrNull { it.key != own && it.value.contains(drag.finger) }?.key
                if (board != null && board != drag.board) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                drag.board = board
                // Cards only shuffle live inside the tab's own pane.
                if (spot != null || board != null) return@detectDragGesturesAfterLongPress
                val over = drag.cards.entries.firstOrNull { (id, r) -> id != tab.id && r.contains(drag.finger) }?.key
                if (over != null && over != drag.lastTarget) {
                    drag.lastTarget = over
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    model.moveTabTo(tab.id, over)
                } else if (over == null) drag.lastTarget = null
            }
        }
}

@Composable
internal fun OverlayScope.TabCard(tab: BrowserTab, paneId: String, paneName: String?, lifted: Boolean = false, onClose: () -> Unit) {
    val app = LocalApp.current
    val model = app.model
    val cs = MaterialTheme.colorScheme
    val here = model.paneOfTab(tab.id) == paneId
    val group = model.groupById(tab.groupId)
    val outline = when {
        here -> if (tab.secure) App.colors.secondary else cs.primary
        else -> group?.value ?: Color.Transparent
    }
    val shape = RoundedCornerShape(18.dp)
    Surface(
        Modifier.fillMaxSize(),
        shape = shape,
        color = App.colors.card,
        shadowElevation = if (lifted) 12.dp else if (here) 6.dp else 1.dp,
        border = androidx.compose.foundation.BorderStroke(if (here) 2.5.dp else 1.5.dp, outline),
    ) {
        Column(
            Modifier.clickable(enabled = !lifted) {
                model.showTab(tab.id, paneId)
                close()
            },
        ) {
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(10.dp))
                SiteIcon(tab.shownUrl, 16.dp, tab.shownIcon, tab.shownTitle)
                if (tab.secure) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Shield, "Secure", Modifier.size(14.dp), tint = App.colors.secondary)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    tab.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge, color = cs.onSurface,
                )
                MiniButton(Icons.Rounded.MoreVert, "More", enabled = !lifted) {
                    app.showTabOptions(tab, paneId, onClose, this@TabCard)
                }
                MiniButton(Icons.Rounded.Close, "Close tab", enabled = !lifted, onTap = onClose)
                Spacer(Modifier.width(4.dp))
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val thumb = tab.shownThumb
                if (thumb != null && !tab.showHome) {
                    Image(
                        thumb, null, Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize().background(
                            if (tab.secure) App.colors.secureGradient
                            else Brush.linearGradient(listOf(cs.primaryContainer.copy(alpha = 0.5f), App.colors.surface)),
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (tab.showHome || tab.url.isEmpty()) BrandMark(44.dp, tab.secure)
                        else SiteIcon(tab.shownUrl, 44.dp, tab.shownIcon, tab.shownTitle)
                    }
                }
                if (paneName != null) {
                    Text(
                        paneName,
                        Modifier.align(Alignment.BottomStart).padding(8.dp)
                            .clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.54f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        color = Color.White, style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

/** A small icon button that fits in a card or group header. */
@Composable
internal fun MiniButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    size: Dp = 18.dp,
    turns: Float = 0f,
    enabled: Boolean = true,
    onTap: () -> Unit,
) {
    val angle by animateFloatAsState(turns * 360f, tween(180), label = "turn")
    Box(
        Modifier.size(32.dp, 40.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(size).rotate(angle), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A sheet row with a title, an optional line under it and an optional end icon. */
@Composable
fun ListRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String? = null,
    trailing: androidx.compose.ui.graphics.vector.ImageVector? = null,
    trailingTint: Color = Color.Unspecified,
    onTap: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onTap).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(cs.secondaryContainer), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) {
            Icon(trailing, null, tint = if (trailingTint == Color.Unspecified) cs.onSurfaceVariant else trailingTint)
        }
    }
}

/** The three-dot menu on a tab card. */
internal fun AppState.showTabOptions(tab: BrowserTab, paneId: String, onClose: () -> Unit, switcher: OverlayScope) = ui.launch {
    val pick = ui.sheet<String> {
        val cs = MaterialTheme.colorScheme
        val group = model.groupById(tab.groupId)
        val others = model.groups.filter { it.id != tab.groupId }
        Panel(Icons.Rounded.Public, tab.label, lead = { SiteIcon(tab.shownUrl, 44.dp, tab.shownIcon, tab.shownTitle) }) {
            ListRow(
                { Icon(Icons.Outlined.ViewQuilt, null, tint = cs.onSurfaceVariant) },
                "Move to another pane",
                null,
                Icons.Rounded.ChevronRight,
            ) { close("pane") }
            ListRow({ Icon(Icons.Rounded.ContentCopy, null, tint = cs.onSurfaceVariant) }, "Duplicate tab") {
                model.duplicateTab(tab.id); close()
            }
            if (group != null) {
                ListRow({ Icon(Icons.Rounded.Output, null, tint = group.value) }, "Remove from ${group.name}") {
                    model.removeFromGroup(tab.id); close()
                }
            }
            ListRow({ Icon(Icons.Outlined.LibraryAdd, null, tint = cs.onSurfaceVariant) }, "Add to new group") { close("newgroup") }
            for (g in others) {
                ListRow({ Icon(Icons.Rounded.Circle, null, Modifier.size(16.dp), tint = g.value) }, "Add to ${g.name}") {
                    model.addToGroup(tab.id, g.id); close()
                }
            }
            // Would open a locked tab's page in the clear.
            if (!tab.veiled) ListRow(
                { Icon(if (tab.secure) Icons.Outlined.Shield else Icons.Rounded.Shield, null, tint = cs.onSurfaceVariant) },
                if (tab.secure) "Turn off secure mode" else "Turn on secure mode",
            ) { model.setSecure(tab, !tab.secure); close() }
            ListRow({ Icon(Icons.Rounded.Close, null, tint = cs.onSurfaceVariant) }, "Close tab") { close("close") }
        }
    }
    when (pick) {
        "close" -> onClose()
        "newgroup" -> renameGroup(model.newGroup(tab.id))
        "pane" -> {
            switcher.close()
            showMovePicker(tab, model.paneOfTab(tab.id) ?: model.ownerOf(tab))
        }
    }
}

/**
 * A group's title row: colour, name, count, collapse and a menu. Drop a tab on
 * it to add the tab to the group.
 */
@Composable
private fun OverlayScope.GroupHeader(group: TabGroup, paneId: String, drag: CardDrag) {
    val app = LocalApp.current
    val model = app.model
    val cs = MaterialTheme.colorScheme
    val members = model.tabsInGroup(group.id)
    val over = drag.id != null && model.tabById(drag.id)?.groupId != group.id &&
        drag.headers[group.id]?.contains(drag.finger) == true
    val bg by animateColorAsState(if (over) group.value.copy(alpha = 0.25f) else Color.Transparent, tween(140), label = "head")
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { drag.headers[group.id] = it.boundsInRoot() }
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable { model.updateGroup(group.id, collapsed = !group.collapsed) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(8.dp))
        // The name and count take what's left, so the buttons always sit at the far end.
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(group.value))
            Spacer(Modifier.width(10.dp))
            Text(
                group.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall, color = cs.onSurface,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "${members.size}",
                Modifier.clip(RoundedCornerShape(10.dp)).background(group.value.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelMedium, color = cs.onSurface,
            )
            if (group.collapsed) {
                Spacer(Modifier.width(8.dp))
                for (t in members.take(4)) {
                    Box(Modifier.padding(end = 4.dp)) { SiteIcon(t.shownUrl, 16.dp, t.shownIcon, t.shownTitle) }
                }
            }
        }
        // The group's buttons in one soft pill in its colour.
        Row(
            Modifier.padding(end = 4.dp).clip(RoundedCornerShape(18.dp)).background(group.value.copy(alpha = 0.12f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        MiniButton(Icons.Rounded.Add, "New tab in this group", 20.dp) {
            model.newTabInGroup(group.id, paneId)
            close()
        }
        MiniButton(
            Icons.Rounded.ExpandMore, if (group.collapsed) "Show tabs" else "Hide tabs", 22.dp,
            turns = if (group.collapsed) -0.25f else 0f,
        ) { model.updateGroup(group.id, collapsed = !group.collapsed) }
        Box {
            MiniButton(Icons.Rounded.MoreVert, "Group options", 20.dp) { menu = true }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; app.ui.launch { app.renameGroup(group) } })
                DropdownMenuItem(text = { Text("Change colour") }, onClick = { menu = false; app.pickGroupColour(group) })
                DropdownMenuItem(text = { Text("Ungroup") }, onClick = { menu = false; model.ungroup(group.id) })
                DropdownMenuItem(text = { Text("Close group") }, onClick = { menu = false; model.closeGroup(group.id) })
            }
        }
        }
    }
}

suspend fun AppState.renameGroup(group: TabGroup) {
    val name = ui.prompt("Name this group", group.name) ?: return
    model.updateGroup(group.id, name = name.take(24))
}

fun AppState.pickGroupColour(group: TabGroup) = ui.launch {
    ui.sheet<Unit> {
        Panel(Icons.Rounded.Palette, "Group colour") { FlowRow(
            Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TabGroup.colors.forEachIndexed { i, colour ->
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(colour)
                        .clickable { model.updateGroup(group.id, color = i); close() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (group.color == i) Icon(Icons.Rounded.Check, TabGroup.colorNames[i], tint = Color.White)
                }
            }
        } }
    }
}


/**
 * A small map of the panes, shown while a tab is held. Drop on a pane to show
 * the tab there, or near a pane's edge for a new pane on that side. The part
 * the tab would take lights up and slides as the finger moves.
 */
@Composable
private fun SplitMapSpot(drag: CardDrag, modifier: Modifier) {
    val model = LocalApp.current.model
    val cs = MaterialTheme.colorScheme
    val rects = Layouts.rects(model.root)
    val names = Layouts.positionNames(model.root)
    DisposableEffect(Unit) { onDispose { drag.spots.remove("map") } }
    val t = drag.target
    val over = t != null
    val bg by animateColorAsState(if (over) cs.primaryContainer else cs.surfaceContainerHighest, tween(160), label = "mapBg")
    val grow by animateFloatAsState(if (over) 1.03f else 1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 600f), label = "mapGrow")
    // The lit part of the map, in shares of the map, sliding between places.
    val box = run {
        val r = t?.let { rects[it.first] } ?: FRect(0.0, 0.0, 0.0, 0.0)
        val l = r.left.toFloat(); val tp = r.top.toFloat(); val w = r.width.toFloat(); val h = r.height.toFloat()
        when (t?.second) {
            SplitSide.LEFT -> floatArrayOf(l, tp, l + w / 2, tp + h)
            SplitSide.RIGHT -> floatArrayOf(l + w / 2, tp, l + w, tp + h)
            SplitSide.TOP -> floatArrayOf(l, tp, l + w, tp + h / 2)
            SplitSide.BOTTOM -> floatArrayOf(l, tp + h / 2, l + w, tp + h)
            null -> floatArrayOf(l, tp, l + w, tp + h)
        }
    }
    val spec = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.8f, stiffness = 700f)
    val bl by animateFloatAsState(box[0], spec, label = "bl")
    val bt by animateFloatAsState(box[1], spec, label = "bt")
    val br by animateFloatAsState(box[2], spec, label = "br")
    val bb by animateFloatAsState(box[3], spec, label = "bb")
    val lit by animateFloatAsState(if (over) 1f else 0f, tween(160), label = "lit")
    Column(
        modifier
            .graphicsLayer { scaleX = grow; scaleY = grow }
            .shadow(8.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .border(2.dp, if (over) cs.primary else Color.Transparent, RoundedCornerShape(20.dp))
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(t?.second?.icon ?: Icons.Outlined.ViewQuilt, null, Modifier.size(18.dp), tint = if (over) cs.onPrimaryContainer else cs.primary)
            Spacer(Modifier.width(8.dp))
            AnimatedContent(
                when {
                    t == null -> "Open in split"
                    t.second != null -> "New pane " + when (t.second) {
                        SplitSide.LEFT -> "on the left"; SplitSide.RIGHT -> "on the right"; SplitSide.TOP -> "on top"; else -> "below"
                    } + (names[t.first]?.takeIf { it.isNotBlank() && model.multiPane }?.let { " of $it" } ?: "")
                    else -> "Show in ${names[t.first]?.ifBlank { null } ?: "this pane"}"
                },
                transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
                label = "mapLabel",
            ) { label ->
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = if (over) cs.onPrimaryContainer else cs.onSurface, style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier.fillMaxWidth().height(96.dp)
                .onGloballyPositioned { drag.spots["map"] = it.boundsInRoot() },
        ) {
            val gap = 3.dp.toPx()
            for ((_, r) in rects) {
                drawRoundRect(
                    cs.outline.copy(alpha = 0.7f),
                    Offset(r.left.toFloat() * size.width + gap, r.top.toFloat() * size.height + gap),
                    Size(r.width.toFloat() * size.width - gap * 2, r.height.toFloat() * size.height - gap * 2),
                    CornerRadius(8.dp.toPx()), style = Stroke(1.5.dp.toPx()),
                )
            }
            if (lit > 0.01f) {
                drawRoundRect(
                    cs.primary.copy(alpha = 0.85f * lit),
                    Offset(bl * size.width + gap, bt * size.height + gap),
                    Size(((br - bl) * size.width - gap * 2).coerceAtLeast(0f), ((bb - bt) * size.height - gap * 2).coerceAtLeast(0f)),
                    CornerRadius(8.dp.toPx()),
                )
            }
        }
    }
}
