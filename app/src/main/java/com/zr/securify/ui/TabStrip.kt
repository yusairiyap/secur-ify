package com.zr.securify.ui

import com.zr.securify.core.inkOf
import com.zr.securify.core.backOf
import com.zr.securify.core.LocalBaseTheme
import com.zr.securify.data.ThemeArea
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HorizontalSplit
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.outlined.ViewQuilt
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CopyAll
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.browser.Axis
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.core.isTablet

/** How long a new tab takes to open at the end of the strip, in milliseconds. */
private const val ADDING = 240

/** Whether panes show a tab strip (tablets, unless turned off in settings). */
@Composable
fun tabStripShown(): Boolean {
    val app = LocalApp.current
    if (app.settings.hideStripInSplit && app.model.multiPane) return false
    return isTablet() && app.settings.tabStrip && !captionTabsShown()
}

/**
 * What's over the top of a full screen page: the status bar, and in a desktop or freeform window its title bar with
 * the app's icon and the window's buttons. The status bar alone would leave the page's own top under them.
 */
val WindowInsets.Companion.topBars: WindowInsets
    @Composable get() = WindowInsets.statusBars.union(WindowInsets.captionBar).union(WindowInsets.displayCutout).only(androidx.compose.foundation.layout.WindowInsetsSides.Top)

/** True when the tabs sit in the window's title bar instead of above the pane. */
@Composable
fun captionTabsShown(): Boolean {
    if (android.os.Build.VERSION.SDK_INT < 35) return false
    val app = LocalApp.current
    if (!app.settings.captionTabs || app.model.multiPane || app.model.immersive) return false
    return WindowInsets.captionBar.getTop(androidx.compose.ui.platform.LocalDensity.current) > 0
}

/** Any row of tabs on screen, so the tab count button can step aside. */
@Composable
fun anyTabStrip(): Boolean = tabStripShown() || captionTabsShown()

/** Room the window's own buttons take at each end of the title bar. */
class CaptionArea(val height: Dp, val start: Dp, val end: Dp)

/**
 * How far from the right end of a desktop window's title bar the tabs and widgets stop, in dp. Samsung keeps about
 * 60 dp free in front of its four buttons, and says it needs that too. [near] is how much of it may be used: never
 * so much that it comes within four buttons of the end, so on other phones nothing changes.
 */
internal fun captionEnd(asked: Float, near: Int): Float = asked - (asked - 4 * 47f).coerceIn(0f, near.coerceAtLeast(0).toFloat())

@Composable
fun captionArea(): CaptionArea {
    val view = androidx.compose.ui.platform.LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val h = WindowInsets.captionBar.getTop(density)
    val w = view.width
    val near = LocalApp.current.settings.captionNear
    return androidx.compose.runtime.remember(h, w, near) {
        var l = 0
        var r = 0
        var found = false
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            val rects = view.rootWindowInsets?.getBoundingRects(android.view.WindowInsets.Type.captionBar()).orEmpty()
            for (rc in rects) {
                found = true
                if (rc.centerX() < w / 2) l = maxOf(l, rc.right) else r = maxOf(r, w - rc.left)
            }
        }
        with(density) { CaptionArea(h.toDp(), l.toDp(), if (found) captionEnd(r.toDp().value, near).dp else 140.dp) }
    }
}

/**
 * Chrome-style row of tabs above a pane, on tablets. Every pane has its own.
 * Tap a tab to show it; tap the open tab again or hold it for its menu; hold
 * and drag along the strip to reorder, or onto another pane to move it there.
 */
@Composable
fun TabStrip(paneId: String, caption: CaptionArea? = null) {
    val app = LocalApp.current
    val model = app.model
    val list = model.tabsIn(paneId)
    val active = model.paneTabs[paneId]
    val fg = MaterialTheme.colorScheme.onSurfaceVariant
    val state = rememberLazyListState()
    // Bring the open tab into view only when it's hidden, so adding a tab at the
    // end doesn't slide the others around.
    LaunchedEffect(active, list.size) {
        kotlinx.coroutines.delay(ADDING + 20L)
        val i = list.indexOfFirst { it.id == active }
        if (i < 0) return@LaunchedEffect
        val info = state.layoutInfo
        val seen = info.visibleItemsInfo.firstOrNull { it.index == i }
        when {
            seen == null -> if (i < state.firstVisibleItemIndex) state.animateScrollToItem(i) else state.animateScrollToItem(i, -(info.viewportEndOffset - info.viewportStartOffset) + (info.visibleItemsInfo.firstOrNull()?.size ?: 0))
            seen.offset < info.viewportStartOffset -> state.animateScrollBy((seen.offset - info.viewportStartOffset).toFloat())
            seen.offset + seen.size > info.viewportEndOffset -> state.animateScrollBy((seen.offset + seen.size - info.viewportEndOffset).toFloat())
        }
    }
    val haptics = LocalHapticFeedback.current
    val at = remember { arrayOf(Rect.Zero) }
    BoxWithConstraints(
        if (caption != null) {
            Modifier.fillMaxWidth().height(caption.height).onGloballyPositioned { at[0] = it.boundsInRoot() }.areaBackground(ThemeArea.TABS)
                .padding(start = caption.start + 6.dp, end = caption.end, top = 4.dp)
        } else {
            Modifier.fillMaxWidth().height(44.dp).onGloballyPositioned { at[0] = it.boundsInRoot() }.areaBackground(ThemeArea.TABS).padding(start = 6.dp, top = 6.dp)
        },
    ) {
        // In the window's title bar only + shows; All tabs is a swipe down on the address bar.
        val tabsButton = caption == null && app.settings.stripTabsButton
        // Widgets get room as long as a tab or two still fit beside them, so they stay in narrow panes too.
        val ownButtons = if (tabsButton) 48.dp * 2 else 48.dp
        val widgetRoom = barWidgetRoom(maxWidth - ownButtons - 48.dp - 112.dp * list.size.coerceIn(1, 2))
        WidgetZone(paneId, widgetRoom, caption != null, at)
        val widgetsWidth = 116.dp * app.barPlaces(widgetRoom)
        val buttons = ownButtons + widgetsWidth
        val width: Dp = ((maxWidth - buttons - 48.dp) / list.size.coerceAtLeast(1)).coerceIn(112.dp, 220.dp)
        // When a new tab makes the others narrower they give way smoothly, with the new one coming in
        // from the right. Everything else sets the width at once, as moving tabs then slide by themselves.
        val room = remember { androidx.compose.animation.core.Animatable(width, Dp.VectorConverter) }
        var had by remember { androidx.compose.runtime.mutableIntStateOf(list.size) }
        val adding = list.size > had
        LaunchedEffect(list.size, width) {
            if (list.size > had) room.animateTo(width, androidx.compose.animation.core.tween(ADDING, easing = androidx.compose.animation.core.FastOutSlowInEasing)) else room.snapTo(width)
            had = list.size
        }
        val each = if (adding) room.value else width
        // A tab that opened behind, out of view past the last one, lights up the strip's end instead.
        val edge = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(paneId) {
            androidx.compose.runtime.snapshotFlow { app.flights.landings[paneId] ?: 0 }.drop(1).collectLatest {
                kotlinx.coroutines.delay(ADDING.toLong())
                val last = model.tabsIn(paneId).lastIndex
                if (state.layoutInfo.visibleItemsInfo.any { i -> i.index == last }) return@collectLatest
                app.flights.lit.clear()
                edge.animateTo(1f, androidx.compose.animation.core.tween(120))
                edge.animateTo(0f, androidx.compose.animation.core.tween(800))
            }
        }
        val light = MaterialTheme.colorScheme.primary
        // The tabs take only the room they need, so the + sits right after the last one.
        val stripWidth by animateDpAsState(
            (width * list.size).coerceAtMost(maxWidth - buttons - 48.dp).coerceAtLeast(0.dp),
            androidx.compose.animation.core.tween(ADDING, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            label = "stripWidth",
        )
        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            // In the window's title bar the system takes touches for moving the window,
            // so the tabs and buttons ask for their own touches; the empty part still moves it.
            val own = if (caption != null) Modifier.systemGestureExclusion() else Modifier
            androidx.compose.runtime.DisposableEffect(paneId) { app.flights.strips.add(paneId); onDispose { app.flights.strips.remove(paneId) } }
            LazyRow(
                Modifier.width(stripWidth).fillMaxHeight().then(own).wheelAcross(state).drawWithContent {
                    drawContent()
                    if (edge.value > 0f) {
                        val from = size.width - 72.dp.toPx()
                        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, light.copy(alpha = 0.5f * edge.value)), startX = from, endX = size.width), topLeft = Offset(from, 0f))
                    }
                },
                state = state,
            ) {
                itemsIndexed(list, key = { _, t -> t.id }) { _, tab ->
                    StripTab(
                        paneId, tab, each, tab.id == active,
                        Modifier.animateItem(
                            fadeInSpec = androidx.compose.animation.core.tween(200),
                            // While the widths move, the places follow from them.
                            placementSpec = if (adding && each != width) null else androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                            fadeOutSpec = androidx.compose.animation.core.tween(150),
                        ),
                    )
                }
            }
            IconButton(onClick = { model.newTab(pane = paneId) }, own) { Icon(Icons.Rounded.Add, "New tab", tint = fg) }
            // Double tap the empty part of the strip for a new tab. In the window's
            // title bar the empty part is left alone, so the window can still be moved.
            Box(
                if (caption != null) Modifier.weight(1f).fillMaxHeight() else Modifier.weight(1f).fillMaxHeight().pointerInput(paneId) {
                    detectTapGestures(onDoubleTap = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        model.newTab(pane = paneId)
                    })
                },
            )
            @Composable
            fun AllTabs(tint: Color) {
                IconButton(
                    onClick = { app.openTabs(paneId) },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        model.newTab(pane = paneId)
                    },
                ) { Icon(Icons.Rounded.GridView, "All tabs", Modifier.size(20.dp), tint = tint) }
            }
            // Widgets that look like a tab end in the same round corner they start with. The button is
            // part of that tab, on the last widget's background.
            val joined = app.settings.barWidgetLook == "tab" && widgetsWidth > 0.dp && (!model.multiPane || model.focusedPane == paneId)
            Box(own.fillMaxHeight()) {
                BarWidgets(paneId, widgetRoom, inStrip = true, end = if (tabsButton && joined) ({ ink -> AllTabs(ink ?: fg) }) else null)
            }
            if (tabsButton && !joined) AllTabs(fg)
        }
    }
}

@Composable
private fun StripTab(paneId: String, tab: BrowserTab, width: Dp, active: Boolean, modifier: Modifier) {
    val app = LocalApp.current
    val model = app.model
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    val dragging = app.drag.tab?.id == tab.id
    // Opened behind, it's lit up for a moment, to be seen at the edge of your eye.
    val glow = remember(tab.id) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(tab.id) {
        androidx.compose.runtime.snapshotFlow { tab.id in app.flights.lit }.first { it }
        app.flights.lit.remove(tab.id)
        glow.animateTo(1f, androidx.compose.animation.core.tween(150))
        glow.animateTo(0f, androidx.compose.animation.core.tween(900))
    }
    val light = MaterialTheme.colorScheme.primary
    androidx.compose.runtime.DisposableEffect(tab.id, paneId) { onDispose { app.drag.stripTabs.remove(tab.id) } }
    Box(
        modifier
            .width(width)
            .fillMaxHeight()
            .alpha(if (dragging) 0.4f else 1f)
            .drawBehind { if (glow.value > 0f) drawRoundRect(light.copy(alpha = 0.3f * glow.value), size = androidx.compose.ui.geometry.Size(size.width - 4.dp.toPx(), size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx())) }
            .onGloballyPositioned { app.drag.stripTabs[tab.id] = paneId to it.boundsInRoot() },
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .otherClicks(onMiddle = { model.closeTab(tab.id) }) { menu = true }
                .tabDragSource(tab, paneId) { menu = true }
                // A plain tap, like a desktop browser's tabs: no ripple.
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                ) {
                    if (active) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        menu = true
                    } else model.selectTab(tab.id, paneId)
                },
        ) {
            TabFace(tab, active, onClose = if (active || width >= 140.dp) ({ model.closeTab(tab.id) }) else null)
        }
        DropdownMenu(menu, { menu = false }) {
            fun pick(block: () -> Unit) { menu = false; block() }
            MenuRow(Icons.Rounded.Add, "New tab to the right") {
                pick {
                    val fresh = model.newTab(secure = tab.secure, pane = paneId, show = false)
                    model.moveTab(fresh.id, model.tabs.indexOf(tab) + 1)
                    model.showTab(fresh.id, paneId)
                }
            }
            MenuRow(Icons.Rounded.CopyAll, "Duplicate") { pick { model.duplicateTab(tab.id) } }
            if (model.canSplit || model.multiPane) {
                MenuRow(Icons.Outlined.ViewQuilt, "Move to another pane") { pick { app.showMovePicker(tab, paneId) } }
            }
            MenuRow(
                if (tab.secure) Icons.Outlined.Shield else Icons.Rounded.Shield,
                if (tab.secure) "Turn off secure mode" else "Turn on secure mode",
            ) { pick { app.toggleSecure(tab) } }
            HorizontalDivider()
            MenuRow(Icons.Rounded.Close, "Close") { pick { model.closeTab(tab.id) } }
            if (model.tabsIn(paneId).size > 1) {
                MenuRow(Icons.Rounded.ClearAll, "Close other tabs here") { pick { model.closeOtherTabs(tab.id, paneId) } }
            }
        }
    }
}

@Composable
fun MenuRow(icon: ImageVector, text: String, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = { Icon(icon, null, Modifier.size(20.dp)) },
    )
}

/** How one tab looks in the strip. Secure tabs only add a small shield. */
@Composable
fun TabFace(tab: BrowserTab, active: Boolean, onClose: (() -> Unit)?, floating: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    // The open tab joins the address bar under it, so it takes that bar's colours.
    val base = LocalBaseTheme.current
    val text = if (active || floating) base.inkOf(ThemeArea.ADDRESS) else cs.onSurfaceVariant
    val home = tab.showHome || tab.url.isEmpty()
    val bg = if (active || floating) base.backOf(ThemeArea.ADDRESS) else Color.Transparent
    val divider = cs.outlineVariant.copy(alpha = 0.4f)
    Row(
        Modifier
            .fillMaxHeight()
            .padding(end = 4.dp)
            .clip(if (floating) RoundedCornerShape(12.dp) else RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .background(bg)
            .drawBehind {
                if (!active && !floating) drawLine(divider, Offset(size.width, 8f), Offset(size.width, size.height - 8f), 1.dp.toPx())
            }
            .padding(start = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A page that takes this long may never finish, and a turning ring keeps the whole screen drawing.
        var slow by remember(tab.id) { mutableStateOf(false) }
        LaunchedEffect(tab.id, tab.url, tab.loading) { slow = false; if (tab.loading) { kotlinx.coroutines.delay(20_000); slow = true } }
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            when {
                tab.loading && !home && !slow -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = cs.primary)
                home -> Icon(Icons.Rounded.Home, null, Modifier.size(16.dp), tint = text)
                else -> SiteIcon(tab.shownUrl, 16.dp, tab.shownIcon, tab.shownTitle, lookUp = false)
            }
        }
        if (tab.secure) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.Shield, "Secure", Modifier.size(14.dp), tint = App.colors.secondary)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            tab.label,
            Modifier.weight(1f),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            fontSize = 12.5.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = text,
        )
        if (onClose != null) {
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Close, "Close tab", Modifier.size(16.dp), tint = text)
            }
        } else Spacer(Modifier.width(8.dp))
    }
}
