package com.zr.securify.ui

import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import com.zr.securify.data.ThemeArea
import kotlin.math.roundToInt
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

import androidx.compose.runtime.snapshotFlow

import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.zr.securify.browser.BarSlide
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil
import kotlinx.coroutines.launch

/**
 * One pane: its own address bar, the page (or the home screen), find bar.
 * Drop a dragged tab here to show that tab in this pane.
 */
@Composable
fun PaneView(paneId: String) {
    val app = LocalApp.current
    val model = app.model
    val tab = model.tabInPane(paneId)
    androidx.compose.runtime.DisposableEffect(paneId) { onDispose { app.ui.bars.remove(paneId); app.drag.panes.remove(paneId) } }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { app.drag.panes[paneId] = it.boundsInRoot() }
            .pointerInput(paneId) {
                // Any touch in the pane gives it focus, without taking the touch.
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.changes.any { it.pressed && !it.previousPressed }) model.focusPane(paneId)
                    }
                }
            },
    ) {
        // The bars go up out of the way as the page scrolls down, and come back as it scrolls up.
        val slide = app.slide(paneId)
        LaunchedEffect(tab.id) { slide.show() }
        SlideMotion(slide)
        val may = app.settings.hideBarsOnScroll && !model.fullscreen && !tab.showHome && !tab.findOpen && !tab.veiled
        LaunchedEffect(slide, may) { slide.allowed = may; if (!may) slide.show() }
        // In split full screen each pane is just its page.
        val bars = !model.paneFull
        UnderBars(slide, bars = {
            if (bars && tabStripShown()) ThemedArea(ThemeArea.TABS) { TabStrip(paneId) }
            if (bars && !tab.veiled) ThemedArea(ThemeArea.ADDRESS) { PaneToolbar(paneId, tab) }
            if (bars && !tab.veiled && bookmarkBarShown() && !app.model.fullscreen) ThemedArea(ThemeArea.BOOKBAR) { BookmarkBar(paneId, tab) }
        }) {
            if (tab.veiled) SecureCover(paneId, Modifier.weight(1f).fillMaxWidth())
            else {
                if (bars) ProgressLine(tab)
                if (bars && tab.findOpen) ThemedArea(ThemeArea.ADDRESS, solid = true) { FindBar(tab) }
                DevDock(tab, Modifier.weight(1f).fillMaxWidth()) { BackPeekFrame(paneId, tab) { OpeningTab(paneId, tab) } }
            }
        }
        // Drop hints for dragged tabs and links are drawn over every pane at once, in DropOverlay.
    }
}

@Composable
private fun OpeningTab(paneId: String, tab: BrowserTab) {
    val app = LocalApp.current
    val model = app.model
    val opening = remember { Opening() }
    // Tabs on screen right now. When you switch, the new tab is put underneath the old
    // one, and the old one only goes once the new page has actually drawn, so there's
    // never a blank white frame. On phones a newly
    // opened tab opens out from the link or button it came from. On tablets it's just there.
    val shown = remember { androidx.compose.runtime.mutableStateListOf(tab.id) }
    var visible by remember { mutableStateOf(tab.id) }
    var cover by remember { mutableStateOf<String?>(null) }
    // The tabs used last wait behind the one that shows, the latest first, with their pages drawn: going back
    // to one of them has nothing to draw.
    val resting = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    val room = remember { if (TabDraw.room < 0) TabDraw.room = restingRoom(app.activity); TabDraw.room }
    // How the tab being opened looked last time, until its page has drawn.
    var look by remember { mutableStateOf<Pair<String, androidx.compose.ui.graphics.ImageBitmap>?>(null) }
    /** [id] no longer shows. Its page stays drawn behind when there's room, and it's a page at all. */
    fun leave(id: String) {
        val t = model.tabById(id)
        if (t != null && t.created && !t.showHome && t.failed == null && model.ownerOf(t) == paneId) { resting.remove(id); resting.add(0, id) }
        resting.retainAll { i -> model.tabById(i).let { it != null && !it.showHome && model.ownerOf(it) == paneId } }
        while (resting.size > room) resting.removeAt(resting.lastIndex)
        shown.removeAll { it != model.paneTabs[paneId] && it !in resting }
    }
    /**
     * Waits until the tab's page can be seen. When that takes a while and there's no picture up yet, one from the phone's
     * storage comes: smaller and less sharp, but long before the page. [up] is told when it's there.
     */
    suspend fun drawn(again: Boolean, up: () -> Unit) = kotlinx.coroutines.coroutineScope {
        val asking = if (look != null || tab.secure) null else launch {
            if (!again) kotlinx.coroutines.delay(120)
            look = tab.id to (com.zr.securify.data.PageShots.load(tab.url) ?: return@launch)
            up()
        }
        suspend fun wait(most: Long) = kotlinx.coroutines.withTimeoutOrNull(most) { snapshotFlow { TabDraw.there(tab) }.first { it } } != null
        // With no picture to show, the tab before it doesn't stand in for long: the page loads in sight.
        if (!wait(700) && look != null) wait(if (again) 5_300 else 1_500)
        asking?.cancel()
        kotlinx.coroutines.delay(32)
    }
    val graphics = androidx.compose.ui.platform.LocalGraphicsContext.current
    LaunchedEffect(tab.id) {
        val old = visible.takeIf { it != tab.id }
        val opened = model.justOpened == tab.id
        val began = android.os.SystemClock.uptimeMillis()
        val waited = tab.id in resting && app.host.tabs[tab.id]?.resting == true
        shown.removeAll { it != old && it != tab.id && it !in resting }
        look = null
        // From the screen, so before anything on it changes.
        if (old != null) app.host.tabs[old]?.look()
        opening.tab = null
        opening.v = 1f
        if (old == null) {
            resting.remove(tab.id)
            if (tab.id !in shown) shown.add(tab.id)
            // The first page after the app starts: how it looked, instead of white, until it's there.
            if (!tab.created && tab.reopened && !tab.showHome) drawn(true) {}
            look = null
            return@LaunchedEffect
        }
        if (opened && app.flights.still(paneId)) {
            if (tab.id !in shown) shown.add(tab.id)
        } else if (opened) {
            val pane = app.drag.panes[paneId]
            val from = app.flights.lastTouch()
            // From the bar above or the button below it starts at that edge.
            opening.from = if (pane == null || from == null || pane.width <= 0f) null else Offset(from.x - pane.left, from.y - pane.top)
            opening.v = 0f
            opening.tab = tab.id
            cover = null
            if (tab.id !in shown) shown.add(tab.id)
            steadily(TabMotion.OPEN) { opening.v = TabMotion.opened(it) }
        } else {
            val page = !tab.showHome && tab.failed == null
            // A tab from the last time the app ran, or one whose page was let go of, opens its page again.
            val again = page && (!tab.created && tab.reopened || tab.waking || app.host.tabs[tab.id]?.waits == true)
            val last = if (page) app.host.tabs[tab.id]?.lastLook()?.asImageBitmap() else null
            look = last?.let { tab.id to it }
            cover = if (last == null) old else null
            TabDraw.ready[tab.id] = false
            resting.remove(tab.id)
            if (tab.id !in shown) shown.add(tab.id)
            // Back to it before it had even gone: nothing would tell that it's drawn.
            app.host.tabs[tab.id]?.takeIf { it.showing }?.let { tellDrawn(it) }
            // The new tab is up already, as it was.
            if (last != null) { visible = tab.id; leave(old) }
            if (page && (tab.created || again)) {
                drawn(again) { visible = tab.id; cover = null; leave(old) }
                val took = android.os.SystemClock.uptimeMillis() - began
                com.zr.securify.Diag.log("info", "tabs", "Switched tab: page drawn after $took ms", (if (again) "opened again" else if (waited) "waited drawn" else "had to draw") + (if (look != null) ", its picture was up meanwhile" else ""))
            }
        }
        look = null
        resting.remove(tab.id)
        visible = tab.id
        cover = null
        opening.tab = null
        if (old !in resting) leave(old)
        if (old != null && model.tabById(old) == null) { TabDraw.shots.remove(old); TabDraw.slid.remove(old) }
        // Let go of pictures of home pages whose tabs are gone.
        TabDraw.layers.keys.filter { model.tabById(it) == null && it !in shown }.forEach { gone ->
            TabDraw.layers.remove(gone)?.let { graphics.releaseGraphicsLayer(it) }
        }
        if (model.justOpened == tab.id) model.justOpened = null
    }
    Box(Modifier.fillMaxSize()) {
        for (id in shown) androidx.compose.runtime.key(id) {
            val t = model.tabById(id)
            val behind = id in resting
            // Closed, gone home or moved to another pane while it waited.
            val gone = behind && (t == null || t.showHome || !t.created || model.ownerOf(t) != paneId)
            val shot = if (t == null && !gone) TabDraw.shots[id] else null
            val homeLayer = if (t == null && !gone && shot == null && id !in TabDraw.slid) TabDraw.layers[id] else null
            if (homeLayer != null) {
                // A closed new-tab page, as it last looked, so the page under it never flashes white.
                Box(Modifier.fillMaxSize().zIndex(1f).drawBehind { drawLayer(homeLayer) })
            } else if (shot != null) {
                // The tab that just closed, as it last looked, until the next one has drawn.
                androidx.compose.foundation.Image(
                    shot, null,
                    Modifier.fillMaxSize().zIndex(1f),
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                )
            } else if (t != null && !gone) {
                val up = opening.tab == id
                val back = MaterialTheme.colorScheme.background
                val line = MaterialTheme.colorScheme.outlineVariant
                Box(
                    Modifier.fillMaxSize()
                        .behind(behind)
                        .zIndex(if (id == cover) 1f else if (up) 2f else 0f)
                        .graphicsLayer {
                            if (!up || opening.v >= 1f) return@graphicsLayer
                            // The new page is there at its full size from the start, and the card is a window onto it.
                            // Its edge and shadow tell it from the old page, which stays as it is behind it.
                            shape = opening.shape()
                            clip = true
                            shadowElevation = 12.dp.toPx()
                        }
                        .drawWithContent {
                            if (!up || opening.v >= 1f) return@drawWithContent drawContent()
                            drawRect(back)
                            drawContent()
                            val card = opening.card(size, this)
                            drawRoundRect(
                                line.copy(alpha = 1f - opening.v), card.topLeft, card.size,
                                androidx.compose.ui.geometry.CornerRadius(opening.corner(size, this)),
                                androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()),
                            )
                        },
                ) { PaneContent(paneId, t, opening.takeIf { up }, behind) }
            }
        }
        look?.let { (id, picture) ->
            if (id == tab.id) androidx.compose.foundation.Image(
                picture, null, Modifier.fillMaxSize().clip(androidx.compose.ui.graphics.RectangleShape).zIndex(1f),
                alignment = Alignment.TopCenter, contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
            )
        }
    }
}

/** How many pages may wait drawn behind the one that shows. Each takes up a few screens' worth of memory. */
private fun restingRoom(context: android.content.Context): Int {
    val m = android.app.ActivityManager.MemoryInfo()
    context.getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(m)
    val gb = m.totalMem / (1024f * 1024 * 1024)
    return when { gb < 3.5f -> 0; gb < 5.5f -> 1; gb < 7.5f -> 2; else -> 4 }
}

/** Keeps a waiting tab in the window at the size it had, but nowhere on the screen, so no finger gets to it either. */
@Composable
private fun Modifier.behind(on: Boolean): Modifier {
    val size = remember { arrayOfNulls<androidx.compose.ui.unit.Constraints>(1) }
    return layout { page, room ->
        // Not laid out anew for a keyboard or a bar that only the tab in front has to do with.
        val p = page.measure(size[0]?.takeIf { on } ?: room)
        if (!on) size[0] = room
        layout(room.maxWidth, room.maxHeight) { if (!on) p.place(0, 0) }
    }
}

@Composable
private fun PaneContent(paneId: String, tab: BrowserTab, opening: Opening?, behind: Boolean = false) {
    val app = LocalApp.current
    // The home page sits on top of the page and fades in or out over it, so going home
    // (or leaving it) animates, and a page only shows once it's ready to be drawn.
    val homeState = remember(tab.id) { androidx.compose.animation.core.MutableTransitionState(tab.showHome || tab.revealing) }
    homeState.targetState = tab.showHome || tab.revealing
    val needWeb = !tab.showHome || !homeState.isIdle
    // While the home page shows, keep the last frame of it, so closing this tab can
    // leave that frame in place until the tab underneath has drawn.
    val graphics = androidx.compose.ui.platform.LocalGraphicsContext.current
    val homeLayer = if (tab.showHome && !needWeb) remember(tab.id) { TabDraw.layers.getOrPut(tab.id) { graphics.createGraphicsLayer() } } else null
    LaunchedEffect(tab.revealing) {
        if (tab.revealing) {
            kotlinx.coroutines.delay(8000)
            tab.revealing = false
        }
    }
    Box(
        Modifier.fillMaxSize().then(
            if (homeLayer == null) Modifier else Modifier.drawWithContent {
                homeLayer.record { this@drawWithContent.drawContent() }
                drawLayer(homeLayer)
            },
        ),
    ) {
        if (needWeb) {
            if (!tab.created) LaunchedEffect(tab.id) { app.model.ensureCreated(tab) }
            else WebTabView(
                app.host, tab.id,
                // Under the card that opens out there's nothing of the page to see, and drawing it would cost frames.
                Modifier.fillMaxSize().drawWithContent { if (opening == null) drawContent() }.background(Color.White),
                resting = behind,
            )
        }
        if (needWeb) FailedPage(tab)
        Arriving(tab, opening)
        StoreButton(tab, Modifier.align(Alignment.BottomCenter))
        ReaderLayer(tab, behind)
        androidx.compose.animation.AnimatedVisibility(
            homeState,
            enter = if (app.backPeek.landed) androidx.compose.animation.EnterTransition.None
            else androidx.compose.animation.fadeIn(tween(220)) + androidx.compose.animation.scaleIn(tween(280, easing = FastOutSlowInEasing), 0.94f),
            exit = androidx.compose.animation.fadeOut(tween(200)) + androidx.compose.animation.scaleOut(tween(240), 1.04f),
        ) { HomePage(tab, paneId) }
        BackCover(tab)
    }
}

/**
 * On a tab a link just opened: the site's icon, until its page can be drawn. On a phone it starts out on the small card
 * at the link and gets to the middle as the card opens out, and the name joins it if the page isn't there by then.
 * Without a card both wait a little, so a quick page comes without them flashing by. A slow one doesn't hide for long.
 */
@Composable
private fun Arriving(tab: BrowserTab, opening: Opening?) {
    val on = (tab.arriving || opening != null) && tab.failed == null && !tab.showHome
    LaunchedEffect(tab.id, on) { if (on) { kotlinx.coroutines.delay(4000); tab.arriving = false } }
    androidx.compose.animation.AnimatedVisibility(on, enter = androidx.compose.animation.EnterTransition.None, exit = fadeOut(tween(200))) {
        val carried = remember { opening != null }
        val come = remember { Animatable(0f) }
        LaunchedEffect(opening == null) {
            if (opening != null) return@LaunchedEffect
            kotlinx.coroutines.delay(if (carried) 120 else 400)
            come.animateTo(1f, tween(260))
        }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    if (!carried) alpha = come.value
                    if (opening == null || opening.v >= 1f) return@graphicsLayer
                    val at = opening.card(size, this).center
                    val k = TabMotion.ICON / TabMotion.BIG_ICON
                    scaleX = k + (1f - k) * opening.v
                    scaleY = scaleX
                    translationX = at.x - size.width / 2f
                    translationY = at.y - size.height / 2f
                },
                contentAlignment = Alignment.Center,
            ) { SiteIcon(tab.shownUrl, TabMotion.BIG_ICON.dp, tab.shownIcon, tab.shownTitle, lookUp = !tab.secure) }
            Text(
                com.zr.securify.core.UrlUtil.host(tab.shownUrl),
                Modifier.align(Alignment.Center).padding(horizontal = 32.dp).graphicsLayer {
                    translationY = (TabMotion.BIG_ICON / 2f + 26f + 6f * (1f - come.value)).dp.toPx()
                    alpha = come.value
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** After going back, what the swipe showed stays over the page until that has drawn. The line under the address bar says it's loading. */
@Composable
private fun BackCover(tab: BrowserTab) {
    val cover = tab.backTo
    val last = remember { arrayOfNulls<Pair<String, String>>(1) }
    if (cover != null) last[0] = cover
    LaunchedEffect(cover) {
        kotlinx.coroutines.delay(if (cover != null) 8000 else 300)
        if (cover != null) tab.backTo = null else tab.backShot = null
    }
    androidx.compose.animation.AnimatedVisibility(cover != null, enter = androidx.compose.animation.EnterTransition.None, exit = fadeOut(tween(140))) {
        EarlierPage(tab.backShot, last[0]?.second.orEmpty(), tab.secure)
    }
}

@Composable
private fun ProgressLine(tab: BrowserTab) {
    val show = tab.loading && !tab.showHome
    val alpha by animateFloatAsState(if (show) 1f else 0f, tween(250), label = "progress")
    val value by animateFloatAsState(tab.progress / 100f, label = "value")
    Box(Modifier.fillMaxWidth().height(2.dp)) {
        if (alpha > 0f) {
            LinearProgressIndicator(
                progress = { value },
                modifier = Modifier.fillMaxSize(),
                color = (if (tab.secure) App.colors.secondary else App.colors.primary).copy(alpha = alpha),
                trackColor = Color.Transparent,
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
        }
    }
}

/** The bar above each pane. */
@Composable
fun PaneToolbar(paneId: String, tab: BrowserTab) {
    val app = LocalApp.current
    val model = app.model
    val cs = MaterialTheme.colorScheme
    val secure = tab.secure
    val focused = model.focusedPane == paneId && model.multiPane
    val fg = cs.onSurface
    val bottomBar = bottomBarShown()
    val strip = anyTabStrip()
    val swipe = app.settings.swipeTabs
    val haptics = LocalHapticFeedback.current
    val line by animateColorAsState(if (focused) cs.primary else cs.outlineVariant.copy(alpha = 0.5f), tween(300), label = "line")
    val lineWidth by animateDpAsState(if (focused) 3.dp else 1.dp, tween(300), label = "width")
    val torLine = torConnectingProgress(secure)
    val torColor = torPurple()
    val barAt = remember { arrayOf(androidx.compose.ui.geometry.Rect.Zero) }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .onGloballyPositioned { barAt[0] = it.boundsInRoot(); app.ui.bars[paneId] = barAt[0] }
            .areaBackground(ThemeArea.ADDRESS)
            .drawBehind {
                val w = lineWidth.toPx()
                drawRect(line, Offset(0f, size.height - w), androidx.compose.ui.geometry.Size(size.width, w))
                // While Tor connects, a purple line fills along the bottom of the bar.
                if (torLine != null) {
                    val t = 3.dp.toPx()
                    drawRect(torColor, Offset(0f, size.height - t), androidx.compose.ui.geometry.Size(size.width * torLine, t))
                }
            }
            .flings(
                enabled = swipe,
                onHorizontal = { v -> app.swipeTabs(paneId, v, haptics) },
                onVertical = { v -> if (v > 350) app.openTabs(paneId) },
            )
            .padding(horizontal = 6.dp),
    ) {
        val barWidth = maxWidth
        // The user's own buttons, as many as fit, sliding in and out as they change. The ones on the left come first.
        val fixed = (if (!strip && !bottomBar) 1 else 0) + (if (!bottomBar) 1 else 0)
        // Only buttons with something to show take a place, or one without would leave a gap.
        val usable = BarButtons.usable(app, paneId, tab)
        // Without a tab strip, toolbar widgets sit after the address, before the buttons there.
        val plan = com.zr.securify.data.BarPlan.of(
            (barWidth - 48.dp * (1 + fixed)).value, usable.size, if (strip) 0 else app.barCarry.list.count { it.place == "bar" }, smallestWidget(),
        )
        val carry = app.barCarry
        if (!strip) {
            // As many as there are, and one more if that fits.
            val more = app.toolWidgets.count { it.place == "bar" } + 1
            WidgetZone(paneId, com.zr.securify.data.BarPlan.of((barWidth - 48.dp * (1 + fixed)).value, usable.size, more, smallestWidget()).widgets, "toolbar", barAt)
        }
        val moving = carry.button != null && carry.pane == paneId
        // The buttons that show, with the address among them. While the mouse carries one it's where it would go.
        val settled = usable.take(plan.buttons).partition { it in app.settings.barLeft }.let { (l, r) -> l + BarButtons.ADDRESS + r }
        val (left, right) = BarButtons.sides(if (moving) carry.order else settled)
        val slack = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
        Row(
            Modifier.fillMaxSize().mouseCarry(
                find = { p -> carry.spotAt(paneId, p, settled - BarButtons.ADDRESS) },
                start = { id, at -> carry.lift(paneId, id, false, settled, at, app.ui.bars[paneId] ?: androidx.compose.ui.geometry.Rect.Zero) },
                move = { carry.follow(it, slack) },
                end = { dropped ->
                    carry.drop(dropped)?.let { now ->
                        val s = app.settings
                        // Buttons that don't show right now keep their places around the ones that do.
                        val (l, r) = BarButtons.sides(BarButtons.order(s.barLeft, s.barButtons).withOrder(now))
                        s.update { barLeft = l; barButtons = r }
                    }
                },
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The first button: site info, home or back, as chosen in the top bar
            // settings. Hold and drag it to move the tab to another pane.
            val lead = app.settings.barLead
            val leadAt = remember { arrayOf(androidx.compose.ui.geometry.Rect.Zero) }
            val leadMenu = { app.showButtonMenu(if (lead == "site") BarSpot.SITE else lead, paneId, tab, leadAt[0].bottomLeft + Offset(4f, 0f)); Unit }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .onGloballyPositioned { leadAt[0] = it.boundsInRoot() }
                    // Held without moving, it opens the menu; the mouse does that with a right click.
                    .otherClicks(onRight = { leadMenu() })
                    .tabDragSource(tab, paneId, onHold = leadMenu)
                    .clickable(
                        onClickLabel = when (lead) { "home" -> "Home"; "back" -> "Back"; else -> "Site info" },
                        enabled = when (lead) { "home" -> !tab.showHome; "back" -> tab.canBack && !tab.showHome; else -> true },
                    ) {
                        // Letting go after a hold isn't a tap: that's the menu's, or the end of a drag.
                        if (app.drag.tab != null) return@clickable
                        when (lead) {
                            "home" -> model.goHome(tab)
                            "back" -> model.native.tab("back", tab.id)
                            else -> app.openSiteSheet(tab, paneId)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(lead, transitionSpec = { (fadeIn(tween(200)) + scaleIn(tween(200), 0.7f)) togetherWith fadeOut(tween(150)) }, label = "lead") { l ->
                    when (l) {
                        "home" -> Icon(Icons.Rounded.Home, null, tint = fg.copy(alpha = if (tab.showHome) 0.5f else 1f))
                        "back" -> Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = fg.copy(alpha = if (tab.canBack && !tab.showHome) 1f else 0.38f))
                        // Not a house: the Home button may stand right beside it.
                        else -> if (tab.showHome) Icon(if (secure) Icons.Rounded.Shield else Icons.Outlined.Info, "Site info", tint = fg)
                        else SiteIcon(tab.url, image = tab.favicon, title = tab.title, lookUp = false)
                    }
                }
                TorMark(secure)
            }
            UserButtons(left, paneId, tab, fg)
            // Switching tabs just swaps the address, with no zoom or bounce.
            Box(Modifier.weight(1f).onGloballyPositioned { carry.spots[carry.key(paneId, BarButtons.ADDRESS)] = it.boundsInRoot() }) { AddressPill(paneId, tab, fg, siteButton = lead != "site") }
            if (plan.widgets > 0) BarWidgets(paneId, app.barPlacesIn(plan), room = plan.room.dp)
            UserButtons(right, paneId, tab, fg)
            // With the tab strip on screen, the tab count button isn't needed.
            if (!strip && !bottomBar) TabsButton(paneId, fg)
            if (!bottomBar) {
                var menuAt by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
                Box {
                    IconButton(
                        onClick = { app.openMenu(paneId, Offset(menuAt.right - 8f, menuAt.bottom - 6f)) },
                        modifier = Modifier.onGloballyPositioned { menuAt = it.boundsInRoot(); app.menuSpots[paneId] = menuAt },
                        onMenu = { app.showButtonMenu(BarSpot.MENU, paneId, tab, it) },
                    ) { Icon(Icons.Rounded.MoreVert, "Menu", tint = fg) }
                    NotesInMenu(tab)
                }
            }
        }
    }
}

/** The user's buttons on one side of the address. */
@Composable
private fun UserButtons(ids: List<String>, paneId: String, tab: BrowserTab, fg: Color) {
    val carry = LocalApp.current.barCarry
    Row(Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 500f)), verticalAlignment = Alignment.CenterVertically) {
        for (id in ids) androidx.compose.runtime.key(id) {
            Box(Modifier.onGloballyPositioned { carry.spots[carry.key(paneId, id)] = it.wholeBoundsInRoot() }.glides(carry.button != null).leftBehind(carry.button == id)) { PopIn { BarButton(id, paneId, tab, fg) { menu -> ResetButton(tab, menu) } } }
        }
    }
}

@Composable
private fun AddressPill(paneId: String, tab: BrowserTab, fg: Color, siteButton: Boolean = false) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val secure = tab.secure
    val home = tab.showHome || tab.url.isEmpty()
    val https = UrlUtil.isHttps(tab.url)
    val text = if (home) (if (secure) "Search privately" else "Search or type address") else UrlUtil.host(tab.url)
    Row(
        Modifier
            .fillMaxWidth()
            .height(ADDRESS_HEIGHT)
            .onGloballyPositioned { app.pillSpots[paneId] = androidx.compose.ui.geometry.Rect(it.positionInRoot(), it.size.toSize()) }
            .clip(RoundedCornerShape(ADDRESS_HEIGHT / 2))
            // A clear step up from the bar, so it reads as the place to type.
            .background(cs.surfaceContainerHighest)
            .otherClicks(onRight = { app.showAddressMenu(tab, paneId, it) })
            .clickable { app.openOmnibox(tab) }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Secure mode shows on its own toolbar button, so the pill keeps its normal icon.
        Icon(
            when {
                home -> Icons.Rounded.Search
                // A page that never opened has no safe connection to show.
                tab.failed != null -> when (tab.failed?.kind) {
                    com.zr.securify.net.PageProblem.Kind.UNSAFE -> Icons.Rounded.GppBad
                    com.zr.securify.net.PageProblem.Kind.OFFLINE -> Icons.Rounded.CloudOff
                    else -> Icons.Rounded.LinkOff
                }
                https -> Icons.Rounded.Lock
                else -> Icons.Rounded.LockOpen
            },
            if (siteButton && !home) "Site info" else null,
            Modifier.size(20.dp).then(
                if (siteButton && !home) Modifier.clickable { app.openSiteSheet(tab, paneId) } else Modifier,
            ),
            tint = when {
                home -> cs.primary
                https -> fg.copy(alpha = 0.85f)
                else -> Color(0xFFFF9800)
            },
        )
        Spacer(Modifier.width(10.dp))
        // Right clicked, the whole address is picked, as it will be copied.
        val picked = app.addressPicked == paneId && !home
        Text(
            if (picked) tab.url else text,
            if (picked) Modifier.background(cs.primary.copy(alpha = 0.32f), RoundedCornerShape(4.dp)) else Modifier,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (home) fg.copy(alpha = 0.82f) else fg,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** The broom: wipes the secure tab's identity and reloads. */
@Composable
private fun ResetButton(tab: BrowserTab, onMenu: (Offset) -> Unit) {
    val app = LocalApp.current
    val haptics = LocalHapticFeedback.current
    val spin = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    IconButton(onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            spin.snapTo(0f)
            spin.animateTo(360f, tween(700, easing = androidx.compose.animation.core.EaseOutBack))
        }
        app.ui.launch { app.resetTab(tab) }
    }, onMenu = onMenu) {
        Icon(
            Icons.Rounded.CleaningServices, "New identity: wipe this tab and reload",
            Modifier.rotate(spin.value), tint = App.colors.secondary,
        )
    }
}

@Composable
fun FindBar(tab: BrowserTab) {
    val app = LocalApp.current
    val native = app.model.native
    var text by remember(tab.id) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(tab.id) { focus.focusWhenReady() }
    Row(
        Modifier.fillMaxWidth().background(App.colors.bar).padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            text,
            { v ->
                text = v
                native.tab("find", tab.id, mapOf("text" to v))
            },
            // Enter goes to the next match, and with Shift to the one before.
            modifier = Modifier.weight(1f).focusRequester(focus).onPreviewKeyEvent { e ->
                if (e.key != androidx.compose.ui.input.key.Key.Enter) return@onPreviewKeyEvent false
                if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) native.tab("findNext", tab.id, mapOf("forward" to !e.isShiftPressed))
                true
            },
            placeholder = { Text("Find in page") },
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { native.tab("findNext", tab.id, mapOf("forward" to true)) }),
        )
        Text(
            if (tab.findCount == 0) "0/0" else "${tab.findActive + 1}/${tab.findCount}",
            style = MaterialTheme.typography.labelMedium,
        )
        IconButton(onClick = { native.tab("findNext", tab.id, mapOf("forward" to false)) }) {
            Icon(Icons.Rounded.KeyboardArrowUp, "Previous")
        }
        IconButton(onClick = { native.tab("findNext", tab.id, mapOf("forward" to true)) }) {
            Icon(Icons.Rounded.KeyboardArrowDown, "Next")
        }
        IconButton(onClick = {
            focusManager.clearFocus()
            app.model.closeFind(tab)
        }) { Icon(Icons.Rounded.Close, "Close find") }
    }
}


/**
 * Going back from a page, the way Chrome does it: the page follows the finger off to the side, the earlier
 * one waits in the shade behind it, and letting go carries on from there. The numbers are Chrome's own.
 */
@androidx.compose.runtime.Stable
class BackPeek {
    var pane by mutableStateOf<String?>(null)
        private set
    var fromLeft by mutableStateOf(true)
        private set
    /** The page behind: its title and address, and what it looked like. Without a picture its icon shows. */
    var earlier by mutableStateOf<Pair<String, String>?>(null)
        private set
    var shot by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        private set
    /** The tab whose home page is what Back goes to. */
    var home by mutableStateOf<BrowserTab?>(null)
        private set
    /** How far the page has moved off: 0 in place, 1 gone. */
    var away by androidx.compose.runtime.mutableFloatStateOf(0f)
        private set
    /** A picture of the page being left, which slides off in its place, so the real one can go back at once. */
    var leaving by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        private set

    /** Where each pane's page is in the window, for taking that picture. */
    internal val spots = HashMap<String, androidx.compose.ui.geometry.Rect>()
    private var job: kotlinx.coroutines.Job? = null
    private var step: (() -> Unit)? = null
    private var landedAt = 0L

    /** The home page was just uncovered by a swipe, so it's in full view and needn't fade in. */
    val landed get() = android.os.SystemClock.uptimeMillis() - landedAt < 300

    fun begin(paneId: String, earlier: Pair<String, String>?, shot: androidx.compose.ui.graphics.ImageBitmap?, home: BrowserTab?) {
        finish()
        this.earlier = earlier
        this.shot = shot
        this.home = home
        fromLeft = true
        pane = paneId
    }

    fun follow(progress: Float, left: Boolean) {
        fromLeft = left
        away = (progress * FOLLOW).coerceIn(0f, 1f)
    }

    /** Let go: [back] takes the step, at once when [picture] can slide off instead of the page, or else once that has. */
    fun leave(scope: kotlinx.coroutines.CoroutineScope, picture: kotlinx.coroutines.Deferred<androidx.compose.ui.graphics.ImageBitmap?>?, back: () -> Unit) {
        val toHome = home != null
        val take = { step = null; if (toHome) landedAt = android.os.SystemClock.uptimeMillis(); back() }
        step = take
        job = scope.launch {
            if (picture != null) kotlinx.coroutines.withTimeoutOrNull(60) { picture.await() }?.let { leaving = it; take() }
            // It starts at the finger's pace and eases out, so letting go doesn't feel like a new movement.
            androidx.compose.animation.core.animate(away, 1f, animationSpec = tween(280, easing = LinearOutSlowInEasing)) { v, _ -> away = v.coerceIn(0f, 1f) }
            finish(keep = true)
        }
    }

    /** The finger went back: so does the page. */
    fun cancel(scope: kotlinx.coroutines.CoroutineScope) {
        job = scope.launch {
            androidx.compose.animation.core.animate(away, 0f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f, visibilityThreshold = 0.001f)) { v, _ -> away = v.coerceIn(0f, 1f) }
            finish(keep = true)
        }
    }

    /** Ends what's still moving, and takes its step if that was waiting. Another swipe may start any moment. */
    private fun finish(keep: Boolean = false) {
        if (!keep) job?.cancel()
        job = null
        step?.invoke()
        pane = null
        away = 0f
        leaving = null
        shot = null
        home = null
        earlier = null
    }

    companion object {
        const val FOLLOW = 0.85f
        const val BEHIND = 0.25f
        const val SHADE = 0.65f
    }
}

/** The earlier page as it was left, or the site's icon on a plain page. The same while swiping and while it loads, so nothing changes at letting go. */
@Composable
private fun EarlierPage(shot: androidx.compose.ui.graphics.ImageBitmap?, url: String, secure: Boolean, icon: () -> Float = { 1f }) {
    if (shot != null) return androidx.compose.foundation.Image(
        shot, null, Modifier.fillMaxSize().background(Color.White),
        contentScale = androidx.compose.ui.layout.ContentScale.FillWidth, alignment = Alignment.TopCenter,
    )
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(cs.background), contentAlignment = Alignment.Center) {
        if (url.isNotEmpty()) Box(
            Modifier.graphicsLayer { alpha = icon().coerceIn(0f, 1f) }.size(56.dp).clip(RoundedCornerShape(20.dp)).background(cs.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) { SiteIcon(url, 28.dp, lookUp = !secure) }
    }
}

/** The page moves aside under a back swipe, over the one it goes back to. */
@Composable
private fun BackPeekFrame(paneId: String, tab: BrowserTab, content: @Composable () -> Unit) {
    val peek = LocalApp.current.backPeek
    val mine = peek.pane == paneId
    val leaving = if (mine) peek.leaving else null
    fun side() = if (peek.fromLeft) 1f else -1f
    androidx.compose.runtime.DisposableEffect(paneId) { onDispose { peek.spots.remove(paneId) } }
    Box(Modifier.fillMaxSize().clipToBounds().onGloballyPositioned { peek.spots[paneId] = it.boundsInWindow() }) {
        // Over the page once a picture slides off for it, since the page is changing by then.
        if (mine) Box(Modifier.fillMaxSize().zIndex(if (leaving != null) 1f else 0f).clipToBounds()) {
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = -side() * size.width * BackPeek.BEHIND * (1f - peek.away / BackPeek.FOLLOW).coerceIn(0f, 1f) }) {
                peek.home?.let { HomePage(it, paneId) } ?: EarlierPage(peek.shot, peek.earlier?.second.orEmpty(), tab.secure) { peek.away * 4f - 1f }
            }
            Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = (BackPeek.SHADE * (1f - peek.away)).coerceIn(0f, 1f)) })
        }
        Box(
            Modifier.fillMaxSize().zIndex(if (leaving != null) 0f else 1f).graphicsLayer {
                val moved = mine && leaving == null && peek.away > 0f
                translationX = if (moved) side() * size.width * peek.away else 0f
                shadowElevation = if (moved) 8.dp.toPx() else 0f
            },
        ) { content() }
        if (leaving != null) androidx.compose.foundation.Image(
            leaving, null,
            Modifier.fillMaxSize().zIndex(2f).graphicsLayer { translationX = side() * size.width * peek.away; shadowElevation = 8.dp.toPx() },
            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
        )
    }
}

/** The page in [paneId] as it is on screen now, or null when there's no telling. */
internal fun AppState.pageNow(paneId: String): kotlinx.coroutines.Deferred<androidx.compose.ui.graphics.ImageBitmap?>? {
    val r = backPeek.spots[paneId]?.takeIf { it.width >= 1f && it.height >= 1f } ?: return null
    val got = kotlinx.coroutines.CompletableDeferred<androidx.compose.ui.graphics.ImageBitmap?>()
    runCatching {
        val bmp = android.graphics.Bitmap.createBitmap(r.width.roundToInt(), r.height.roundToInt(), android.graphics.Bitmap.Config.RGB_565)
        val from = android.graphics.Rect(r.left.roundToInt(), r.top.roundToInt(), r.left.roundToInt() + bmp.width, r.top.roundToInt() + bmp.height)
        android.view.PixelCopy.request(activity.window, from, bmp, { got.complete(if (it == android.view.PixelCopy.SUCCESS) bmp.asImageBitmap() else null) }, android.os.Handler(android.os.Looper.getMainLooper()))
    }.onFailure { got.complete(null) }
    return got
}

/** Slides a pane's bars back into view. The next scroll down takes them away as usual. */
fun AppState.showBars(paneId: String) = slide(paneId).show()

/** Whether a pane's bars are away, or on their way, because its page scrolled down. */
fun AppState.barsScrolledAway(paneId: String): Boolean = slide(paneId).away

/** Moves the bars when no finger does, and gives the page its smaller size back once all is quiet. */
@Composable
private fun SlideMotion(slide: BarSlide) {
    LaunchedEffect(slide, slide.goal) {
        val to = if (slide.goal ?: return@LaunchedEffect) 1f else 0f
        val time = (200 * kotlin.math.abs(to - slide.share)).roundToInt().coerceAtLeast(80)
        androidx.compose.animation.core.animate(slide.share, to, animationSpec = tween(time, easing = LinearOutSlowInEasing)) { v, _ -> slide.glide(v) }
        slide.arrived()
    }
    LaunchedEffect(slide) {
        snapshotFlow { slide.roomy && slide.share == 0f && slide.goal == null }.collectLatest { wait ->
            while (wait && slide.roomy) {
                kotlinx.coroutines.delay(60)
                if (slide.quiet(android.os.SystemClock.uptimeMillis())) slide.settle()
            }
        }
    }
}

/**
 * [bars] over a page. The page keeps its size while the bars move: it's only placed higher or lower,
 * and when it's as tall as it is without them its last bit is under the pane's edge meanwhile.
 */
@Composable
private fun UnderBars(slide: BarSlide, bars: @Composable ColumnScope.() -> Unit, page: @Composable ColumnScope.() -> Unit) {
    Layout(
        { Column(content = bars); Column(content = page) }, Modifier.fillMaxSize().clipToBounds(),
    ) { (over, under), c ->
        val o = over.measure(c.copy(minHeight = 0))
        slide.top = o.height
        val room = (c.maxHeight - if (slide.roomy) 0 else o.height).coerceAtLeast(0)
        val u = under.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, room))
        layout(c.maxWidth, c.maxHeight) {
            val up = (o.height * slide.share).roundToInt()
            slide.placed = if (o.height > 0) up.toFloat() / o.height else slide.share
            u.place(0, o.height - up)
            o.place(0, -up)
        }
    }
}

/** The bar at the bottom of the screen: takes no room while the page has it, and lies over the page then. */
fun Modifier.overPage(slide: BarSlide): Modifier = this.layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0))
    val over = slide.roomy
    slide.bottom = p.height
    layout(p.width, if (over) 0 else p.height) { p.place(0, if (over) (p.height * (slide.share - 1f)).roundToInt() else 0) }
}
