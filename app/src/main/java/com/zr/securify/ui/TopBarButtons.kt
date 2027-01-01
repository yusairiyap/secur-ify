package com.zr.securify.ui

import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Download
import androidx.compose.animation.core.animateFloat
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.unit.sp
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import kotlinx.coroutines.launch

/** A button the top bar can show on either side of the address bar. */
data class BarDef(val id: String, val icon: ImageVector, val label: String)

object BarButtons {
    private val own = listOf(
        BarDef("secureToggle", Icons.Rounded.Shield, "Secure mode"),
        BarDef("reload", Icons.Rounded.Refresh, "Reload"),
        BarDef("resetIdentity", Icons.Rounded.CleaningServices, "Reset identity (secure tabs)"),
        BarDef("back", Icons.AutoMirrored.Rounded.ArrowBack, "Back"),
        BarDef("forward", Icons.AutoMirrored.Rounded.ArrowForward, "Forward"),
        BarDef("home", Icons.Rounded.Home, "Home"),
        BarDef("bookmark", Icons.Rounded.StarOutline, "Bookmark"),
    )

    /** Every button: the bar's own ones, then anything from the menu. */
    val all: List<BarDef> = own + MenuItems.all.filter { m -> own.none { it.id == m.id } }.map { BarDef(it.id, it.icon, it.label) }

    val defaults = listOf("secureToggle", "reload", "resetIdentity", "pageMedia")

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** Stands for the address bar itself in [order]. */
    const val ADDRESS = "address"

    /** Both sides as one list, left to right, with [ADDRESS] where the address bar sits. */
    fun order(left: List<String>, right: List<String>): List<String> =
        left.filter { byId(it) != null } + ADDRESS + right.filter { byId(it) != null && it !in left }

    /** What's before and after the address in [order]. */
    fun sides(order: List<String>): Pair<List<String>, List<String>> =
        order.takeWhile { it != ADDRESS } to order.dropWhile { it != ADDRESS }.drop(1)

    /** The user's buttons that have something to show on this page, in their order: left of the address, then right. */
    fun usable(app: AppState, paneId: String, tab: BrowserTab): List<String> {
        val menu by lazy { MenuItems.forTab(app, paneId, tab, includeHidden = true) { it() }.filter { it.enabled }.map { it.def.id }.toSet() }
        return (app.settings.barLeft + app.settings.barButtons).distinct().filter { id ->
            when (id) {
                "secureToggle", "back", "forward", "bookmark", "home", "downloads", "notes" -> true
                "reload" -> !tab.showHome
                "resetIdentity" -> tab.secure && tab.created && !tab.showHome
                else -> byId(id) != null && id in menu
            }
        }
    }

    /** The choices for the button before the address bar. */
    val leads = listOf(
        "site" to "Site info",
        "home" to "Home",
        "back" to "Back",
    )
}

/** Grows in when a button joins the bar. */
@Composable
fun PopIn(content: @Composable () -> Unit) {
    val a = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) { a.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 500f)) }
    Box(Modifier.graphicsLayer { scaleX = a.value; scaleY = a.value; alpha = ((a.value - 0.4f) / 0.6f).coerceIn(0f, 1f) }) { content() }
}

/** One of the user's buttons in the top bar, or nothing when it has no use right now. */
@Composable
fun BarButton(id: String, paneId: String, tab: BrowserTab, fg: Color, reset: @Composable (onMenu: (Offset) -> Unit) -> Unit) {
    val app = LocalApp.current
    val model = app.model
    val cs = MaterialTheme.colorScheme
    val menu: (Offset) -> Unit = { app.showButtonMenu(id, paneId, tab, it) }
    when (id) {
        "secureToggle" -> IconButton(onClick = { app.toggleSecure(tab) }, onMenu = menu) {
            Box {
                Icon(
                    if (tab.secure) Icons.Rounded.Shield else Icons.Outlined.Shield,
                    if (tab.secure) "Turn off secure mode" else "Turn on secure mode",
                    tint = if (tab.secure) App.colors.secondary else cs.primary,
                )
                // A small tick shows secure mode is on.
                androidx.compose.animation.AnimatedVisibility(
                    tab.secure,
                    Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 3.dp),
                    enter = androidx.compose.animation.scaleIn() + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut(),
                ) {
                    Box(
                        Modifier.size(13.dp).clip(androidx.compose.foundation.shape.CircleShape).background(cs.surface).padding(1.5.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape).background(App.colors.secondary),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Check, null, Modifier.size(9.dp), tint = cs.surface) }
                }
            }
        }
        // Only in secure tabs with a page open; reload has its own button now.
        "resetIdentity" -> if (tab.secure && tab.created && !tab.showHome) reset(menu)
        "reload" -> when {
            !tab.showHome -> IconButton(onClick = { model.native.tab(if (tab.loading) "stop" else "reload", tab.id) }, onMenu = menu) {
                Icon(
                    if (tab.loading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                    if (tab.loading) "Stop" else "Reload", tint = fg,
                )
            }
        }
        "back" -> IconButton(onClick = { model.native.tab("back", tab.id) }, enabled = tab.canBack && !tab.showHome, onMenu = menu) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = fg.copy(alpha = if (tab.canBack && !tab.showHome) 1f else 0.38f))
        }
        "forward" -> IconButton(onClick = { model.native.tab("forward", tab.id) }, enabled = tab.canForward && !tab.showHome, onMenu = menu) {
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Forward", tint = fg.copy(alpha = if (tab.canForward && !tab.showHome) 1f else 0.38f))
        }
        "bookmark" -> {
            // A star to add or remove this page from bookmarks, like other browsers.
            val lib = app.library
            val page = !tab.showHome && tab.url.startsWith("http")
            val marked = page && lib.isBookmarked(tab.url)
            IconButton(
                onClick = { app.toggleBookmarkFor(tab) },
                enabled = page,
                onMenu = menu,
            ) {
                Icon(
                    if (marked) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    if (marked) "Remove bookmark" else "Bookmark this page",
                    tint = if (marked) cs.primary else fg.copy(alpha = if (page) 1f else 0.38f),
                )
            }
        }
        "home" -> IconButton(onClick = { model.goHome(tab) }, enabled = !tab.showHome, onMenu = menu) {
            Icon(Icons.Rounded.Home, "Home", tint = fg.copy(alpha = if (!tab.showHome) 1f else 0.38f))
        }
        "downloads" -> DownloadsBarButton(fg, menu) { app.tapDownloads() }
        "notes" -> {
            val count = app.notesOn(tab)
            val at = remember { arrayOf(Rect.Zero) }
            Box {
                IconButton(
                    onClick = { app.tapNotes(at[0]) }, modifier = Modifier.onGloballyPositioned { at[0] = it.boundsInRoot() },
                    tip = if (count > 0) "Notes, $count for this site" else "Notes", onMenu = menu,
                ) { Icon(MenuItems.byId(id)!!.icon, "Notes", tint = if (app.notesCard != null) cs.primary else fg) }
                ButtonBadge(count, dot = false)
            }
        }
        "zoom" -> {
            // The menu's zoom line on its own, right under the button.
            val entry = MenuItems.forTab(app, paneId, tab, includeHidden = true) { it() }.firstOrNull { it.def.id == id && it.enabled } ?: return
            val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
            IconButton(
                onClick = {
                    val c = at[0]?.takeIf { it.isAttached }
                    val under = c?.localToRoot(Offset(0f, c.size.height.toFloat())) ?: Offset.Unspecified
                    app.ui.launch { app.ui.popup<Unit>(under) { FloatingCard(width = 280.dp) { ZoomRow(entry, tab) } } }
                },
                modifier = Modifier.onGloballyPositioned { at[0] = it },
                onMenu = menu,
            ) { Icon(entry.icon, entry.label, tint = fg) }
        }
        else -> {
            val entry = MenuItems.forTab(app, paneId, tab, includeHidden = true) { it() }.firstOrNull { it.def.id == id && it.enabled } ?: return
            val count = if (id == "pageMedia") tab.mediaCount else 0
            // The badge sits beside the button, not inside it, so the button's round edge doesn't cut it.
            Box {
                IconButton(onClick = entry.onTap, tip = if (count > 0) "${entry.label}, $count found" else entry.label, onMenu = menu) {
                    Icon(entry.icon, entry.label, tint = if (entry.active) cs.primary else fg)
                }
                ButtonBadge(count, dot = app.settings.mediaDot)
            }
        }
    }
}

/** Pick the top bar's buttons, their order, their side of the address and what the first button does. */
fun AppState.editTopBar() = ui.launch { ui.sheet<Unit> { TopBarEditor() } }

@Composable
private fun TopBarEditor() {
    val app = LocalApp.current
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    fun order() = BarButtons.order(s.barLeft, s.barButtons)
    fun save(order: List<String>) = BarButtons.sides(order).let { (l, r) -> s.update { barLeft = l; barButtons = r } }
    val order = order()
    val (left, right) = BarButtons.sides(order)
    val others = BarButtons.all.filter { it.id !in order }
    val reorder = remember { Reorder() }
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    val listAt = remember { arrayOfNulls<LayoutCoordinates>(1) }

    fun root(p: Offset) = listAt[0]?.takeIf { it.isAttached }?.localToRoot(p)

    Panel(Icons.Rounded.Tune, "Top bar", canScroll = !reorder.busy) {

        // What the bar will look like.
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp))
                .background(App.colors.bar).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    when (s.barLead) { "home" -> Icons.Rounded.Home; "back" -> Icons.AutoMirrored.Rounded.ArrowBack; else -> Icons.Outlined.Info },
                    null, tint = cs.onSurface,
                )
            }
            PreviewButtons(left)
            Row(
                Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp)).background(App.colors.pill).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text("Address", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1)
            }
            PreviewButtons(right)
            if (!s.bottomBar) Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MoreVert, null, tint = cs.onSurfaceVariant) }
        }
        Spacer(Modifier.height(8.dp))
        SettingsGroup("First button") {
            Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                Segments(BarButtons.leads, s.barLead) { v -> s.update { barLead = v } }
            }
        }

        SettingsGroup("In the bar") {
            Text(
                if (order.size == 1) "No buttons. Add some below." else "Drag above or below the address to pick a side",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
            Column(
                Modifier.fillMaxWidth()
                    .onGloballyPositioned { listAt[0] = it }
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { p ->
                                val r = root(p) ?: return@detectDragGesturesAfterLongPress
                                val now = order()
                                val id = now.firstOrNull { bounds[it]?.contains(r) == true } ?: return@detectDragGesturesAfterLongPress
                                if (reorder.start(now, bounds, id, r)) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, _ ->
                                if (!reorder.busy) return@detectDragGesturesAfterLongPress
                                change.consume()
                                val r = root(change.position) ?: return@detectDragGesturesAfterLongPress
                                if (reorder.move(r)) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragEnd = {
                                scope.launch {
                                    reorder.drop { f, t ->
                                        val list = order().toMutableList()
                                        if (f in list.indices && t in list.indices) {
                                            list.add(t, list.removeAt(f))
                                            save(list)
                                        }
                                    }
                                }
                            },
                            onDragCancel = { reorder.cancel() },
                        )
                    },
            ) {
                for (id in order) key(id) {
                    val lifted = reorder.isLifted(id)
                    val shift by rememberShift(reorder, id)
                    val place = Modifier
                        .zIndex(if (lifted) 5f else 0f)
                        .onGloballyPositioned { if (!reorder.busy) bounds[id] = it.wholeBoundsInRoot() }
                        .graphicsLayer {
                            val t = if (lifted) reorder.liftedOffset() else if (reorder.busy) shift else Offset.Zero
                            translationX = 0f
                            translationY = t.y
                            val k = if (lifted && !reorder.landing) 1.03f else 1f
                            scaleX = k
                            scaleY = k
                            shadowElevation = if (lifted) 16f else 0f
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (lifted) cs.surfaceContainerHighest else Color.Transparent)
                    val def = BarButtons.byId(id)
                    if (def == null) AddressRow(place)
                    else EditRow(
                        def, added = true, modifier = place, onLeft = id in left,
                        // It lands right beside the address, on the other side.
                        onSide = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            save(if (id in left) left - id + BarButtons.ADDRESS + id + right else left + id + BarButtons.ADDRESS + (right - id))
                        },
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        save(order() - id)
                    }
                }
            }
        }

        SettingsGroup("Add a button") {
            for (def in others) key(def.id) {
                EditRow(def, added = false, modifier = Modifier) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    s.update { barButtons = barButtons + def.id }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
            TextButton(
                onClick = { s.update { barButtons = BarButtons.defaults; barLeft = emptyList(); barLead = "site" } },
                enabled = s.barButtons != BarButtons.defaults || s.barLeft.isNotEmpty() || s.barLead != "site",
            ) { Text("Reset") }
        }
    }
}

@Composable
private fun PreviewButtons(ids: List<String>) {
    Row(Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 500f))) {
        for (id in ids) key(id) {
            PopIn {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(BarButtons.byId(id)!!.icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** The address bar's own row in the list: buttons above it sit on its left, buttons below it on its right. */
@Composable
private fun AddressRow(modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.DragIndicator, "Hold to move", Modifier.size(20.dp), tint = cs.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Row(
            Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp)).background(App.colors.pill).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text("Address", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
    }
}

/** A button in the list. [onSide] moves an added one to the other side of the address. */
@Composable
private fun EditRow(def: BarDef, added: Boolean, modifier: Modifier, onLeft: Boolean = false, onSide: () -> Unit = {}, onToggle: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (added) Icon(Icons.Rounded.DragIndicator, "Hold to move", Modifier.size(20.dp), tint = cs.onSurfaceVariant)
        else Spacer(Modifier.width(20.dp))
        Spacer(Modifier.width(12.dp))
        Icon(def.icon, null, Modifier.size(22.dp), tint = cs.onSurface)
        Spacer(Modifier.width(14.dp))
        Text(def.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (added) IconButton(onClick = onSide, tip = if (onLeft) "Move to the right of the address" else "Move to the left of the address") {
            Icon(
                if (onLeft) Icons.AutoMirrored.Rounded.ArrowForward else Icons.AutoMirrored.Rounded.ArrowBack,
                if (onLeft) "Move ${def.label} to the right" else "Move ${def.label} to the left", Modifier.size(20.dp), tint = cs.onSurfaceVariant,
            )
        }
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            if (added) Icon(Icons.Rounded.RemoveCircle, "Remove ${def.label}", tint = cs.error)
            else Icon(Icons.Rounded.AddCircle, "Add ${def.label}", tint = cs.primary)
        }
    }
}


/**
 * The downloads button. While files download, the same wavy ring as on the
 * download message fills with their progress (or turns when the size isn't known) and a count shows how
 * many are going when there's more than one. When one finishes, a green tick
 * pops in for a moment, then a count of finished files you haven't
 * looked at yet stays until you open Downloads.
 */
@Composable
fun DownloadsBarButton(fg: Color, onMenu: (Offset) -> Unit, onClick: () -> Unit) {
    val model = LocalApp.current.model
    val cs = MaterialTheme.colorScheme
    val good = App.colors.secondary
    val active = model.activeDownloads
    val count = active.size
    val known = active.values.filter { it.second > 0 }
    val progress = if (known.isEmpty()) null else known.sumOf { it.first }.toFloat() / known.sumOf { it.second }.coerceAtLeast(1)
    val busy = count > 0
    val unseen = model.downloadsUnseen.size
    // The tick shows for a moment after each finished download.
    // The button is made again when the layout changes (a split, the strip showing),
    // so the tick only shows for what's left of its moment, not again from the start.
    val left = { 1600L - (System.currentTimeMillis() - model.downloadDoneAt) }
    var ticking by remember { mutableStateOf(model.downloadDoneAt != 0L && left() > 0) }
    LaunchedEffect(model.downloadDoneAt) {
        if (model.downloadDoneAt == 0L) return@LaunchedEffect
        val wait = left()
        if (wait <= 0) { ticking = false; return@LaunchedEffect }
        ticking = true
        kotlinx.coroutines.delay(wait)
        ticking = false
    }
    val ring by androidx.compose.animation.core.animateFloatAsState(
        if (busy || ticking) 1f else 0f, androidx.compose.animation.core.tween(220), label = "ring",
    )
    val ringColor by androidx.compose.animation.animateColorAsState(if (ticking && !busy) good else cs.primary, androidx.compose.animation.core.tween(220), label = "ringColor")
    Box {
        IconButton(
            onClick = onClick,
            onMenu = onMenu,
            tip = when {
                busy -> "Downloads, $count going"
                unseen > 0 -> "Downloads, $unseen new"
                else -> "Downloads"
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                // Only there while it's needed, so nothing keeps moving once downloads are done.
                if (ring > 0.01f) WavyRing(
                    if (busy) progress else 1f, Modifier.size(38.dp).graphicsLayer { alpha = ring }, moving = busy,
                    color = ringColor, track = ringColor.copy(alpha = 0.22f), width = 2.5.dp,
                )
                androidx.compose.animation.AnimatedContent(
                    when {
                        busy -> 1
                        ticking -> 2
                        else -> 0
                    },
                    transitionSpec = {
                        (androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f), 0.6f) + androidx.compose.animation.fadeIn()) togetherWith
                            (androidx.compose.animation.scaleOut(targetScale = 0.6f) + androidx.compose.animation.fadeOut())
                    },
                    label = "dlIcon",
                ) { state ->
                    when (state) {
                        1 -> Icon(Icons.Rounded.Download, "Downloads", Modifier.size(18.dp), tint = cs.primary)
                        2 -> Icon(Icons.Rounded.Check, "Download finished", Modifier.size(20.dp), tint = good)
                        else -> Icon(DownloadListIcon, "Downloads", Modifier.size(24.dp), tint = fg)
                    }
                }
            }
        }
        // While downloading: how many are going (when more than one). After: how many finished that you haven't seen.
        val badge = when {
            busy && count > 1 -> count
            !busy && !ticking && unseen > 0 -> unseen
            else -> 0
        }
        // Always a number: it tells the button apart from Save from page, and how many files are ready.
        ButtonBadge(badge, dot = false)
    }
}

/** What a toolbar button has to show, as a [dot] on its icon or a number. Put it in a Box with the button. */
@Composable
fun androidx.compose.foundation.layout.BoxScope.ButtonBadge(count: Int, dot: Boolean) {
    val cs = MaterialTheme.colorScheme
    // The number stays as it was while the badge shrinks away.
    val last = remember { intArrayOf(1) }
    if (count > 0) last[0] = count
    PopVisible(count > 0 && !dot, Modifier.align(Alignment.TopEnd).offset(x = (-2).dp, y = 4.dp)) { CountBadge(last[0]) }
    // The thin edge keeps the dot apart from the icon's lines.
    PopVisible(count > 0 && dot, Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = 8.dp)) {
        Box(
            Modifier.size(11.dp).clip(androidx.compose.foundation.shape.CircleShape).background(cs.surface).padding(1.5.dp)
                .clip(androidx.compose.foundation.shape.CircleShape).background(cs.primary),
        )
    }
}


/** The small count on a toolbar button, the same on every button. */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier
            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
            .background(cs.primary)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            color = cs.onPrimary, fontSize = 10.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            style = androidx.compose.ui.text.TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                    androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                    androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                ),
            ),
            maxLines = 1,
        )
    }
}
