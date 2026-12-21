package com.zr.securify.ui

import kotlinx.coroutines.flow.first

import androidx.compose.runtime.snapshotFlow

import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AssistChip
import androidx.compose.material.icons.outlined.ViewQuilt
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
    val dropHere = app.drag.active && app.drag.hoverPane == paneId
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
        Column(Modifier.fillMaxSize()) {
            // In split full screen each pane is just its page.
            val bars = !model.paneFull
            if (bars && tabStripShown()) TabStrip(paneId)
            if (bars) PaneToolbar(paneId, tab)
            if (bars && bookmarkBarShown() && !app.model.fullscreen) BookmarkBar(paneId, tab)
            if (bars) ProgressLine(tab)
            if (bars && tab.findOpen) FindBar(tab)
            Box(Modifier.weight(1f).fillMaxWidth()) { BackPeekFrame(paneId, tab) { OpeningTab(paneId, tab) } }
        }
        val spot = if (app.drag.active) app.drag.spot?.takeIf { it.pane == paneId } else null
        SideDropHint(spot?.side)
        DropGuide(paneId, spot)
        if (dropHere) {
            val cs = MaterialTheme.colorScheme
            Box(
                Modifier
                    .fillMaxSize()
                    .zIndex(2f)
                    .background(cs.primary.copy(alpha = 0.12f))
                    .border(3.dp, cs.primary),
                contentAlignment = Alignment.Center,
            ) {
                AssistChip(
                    onClick = {},
                    label = { Text("Show tab here") },
                    leadingIcon = { Icon(Icons.Rounded.OpenInBrowser, null, Modifier.size(18.dp)) },
                )
            }
        }
    }
}

@Composable
private fun OpeningTab(paneId: String, tab: BrowserTab) {
    val model = LocalApp.current.model
    // Tabs on screen right now. When you switch, the new tab is put underneath the old
    // one, and the old one only goes once the new page has actually drawn, so there's
    // never a blank white frame. A newly opened tab rises in over the one it came from.
    val shown = remember { androidx.compose.runtime.mutableStateListOf(tab.id) }
    var visible by remember { mutableStateOf(tab.id) }
    var cover by remember { mutableStateOf<String?>(null) }
    var rising by remember { mutableStateOf<String?>(null) }
    val graphics = androidx.compose.ui.platform.LocalGraphicsContext.current
    LaunchedEffect(tab.id) {
        val old = visible.takeIf { it != tab.id }
        val opened = model.justOpened == tab.id
        shown.removeAll { it != old && it != tab.id }
        if (old == null) {
            if (tab.id !in shown) shown.add(tab.id)
            return@LaunchedEffect
        }
        if (opened) {
            rising = tab.id
            cover = null
            if (tab.id !in shown) shown.add(tab.id)
            kotlinx.coroutines.delay(400)
        } else {
            cover = old
            TabDraw.ready[tab.id] = false
            if (tab.id !in shown) shown.add(tab.id)
            if (tab.created && !tab.showHome) {
                kotlinx.coroutines.withTimeoutOrNull(900) {
                    snapshotFlow { TabDraw.ready[tab.id] == true }.first { it }
                }
                kotlinx.coroutines.delay(48)
            }
        }
        visible = tab.id
        cover = null
        rising = null
        shown.removeAll { it != tab.id }
        if (old != null && model.tabById(old) == null) TabDraw.shots.remove(old)
        // Let go of pictures of home pages whose tabs are gone.
        TabDraw.layers.keys.filter { model.tabById(it) == null && it !in shown }.forEach { gone ->
            TabDraw.layers.remove(gone)?.let { graphics.releaseGraphicsLayer(it) }
        }
        if (model.justOpened == tab.id) model.justOpened = null
    }
    Box(Modifier.fillMaxSize()) {
        for (id in shown) androidx.compose.runtime.key(id) {
            val t = model.tabById(id)
            val shot = if (t == null) TabDraw.shots[id] else null
            val homeLayer = if (t == null && shot == null) TabDraw.layers[id] else null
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
            } else if (t != null) {
                val rise = remember { Animatable(if (rising == id) 0f else 1f) }
                LaunchedEffect(rising == id) {
                    if (rising == id) rise.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
                }
                Box(
                    Modifier.fillMaxSize()
                        .zIndex(if (id == cover) 1f else if (id == rising) 2f else 0f)
                        .graphicsLayer {
                            val v = rise.value
                            alpha = v.coerceIn(0f, 1f)
                            translationY = (1f - v) * size.height / 6f
                            val sc = 0.92f + 0.08f * v
                            scaleX = sc
                            scaleY = sc
                        },
                ) { PaneContent(paneId, t) }
            }
        }
    }
}

@Composable
private fun PaneContent(paneId: String, tab: BrowserTab) {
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
            else WebTabView(app.host, tab.id, Modifier.fillMaxSize().background(Color.White))
        }
        androidx.compose.animation.AnimatedVisibility(
            homeState,
            enter = androidx.compose.animation.fadeIn(tween(220)) + androidx.compose.animation.scaleIn(tween(280, easing = FastOutSlowInEasing), 0.94f),
            exit = androidx.compose.animation.fadeOut(tween(200)) + androidx.compose.animation.scaleOut(tween(240), 1.04f),
        ) { HomePage(tab, paneId) }
        BackCover(tab)
    }
}

/**
 * After a back swipe, while the earlier page loads: its name and a spinner over the
 * page, the way Chrome shows the page it's going back to. Pages that come back at
 * once never show it.
 */
@Composable
private fun BackCover(tab: BrowserTab) {
    val cover = tab.backTo
    var shown by remember { mutableStateOf(false) }
    val last = remember { arrayOfNulls<Pair<String, String>>(1) }
    if (cover != null) last[0] = cover
    LaunchedEffect(cover) {
        shown = false
        if (cover != null) {
            kotlinx.coroutines.delay(150)
            shown = true
            kotlinx.coroutines.delay(8000)
            tab.backTo = null
        }
    }
    val cs = MaterialTheme.colorScheme
    androidx.compose.animation.AnimatedVisibility(
        shown && cover != null,
        enter = androidx.compose.animation.fadeIn(tween(180)),
        exit = androidx.compose.animation.fadeOut(tween(220)),
    ) {
        val (title, url) = last[0] ?: ("" to "")
        Box(Modifier.fillMaxSize().background(cs.surface), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                if (url.isNotEmpty()) SiteIcon(url, 48.dp, title = title)
                Spacer(Modifier.height(16.dp))
                if (title.isNotEmpty()) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                if (url.isNotEmpty()) Text(UrlUtil.host(url), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(20.dp))
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            }
        }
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
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .onGloballyPositioned { app.ui.bars[paneId] = it.boundsInRoot() }
            .background(App.colors.bar)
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
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            // The first button: site info, home or back, as chosen in the top bar
            // settings. Hold and drag it to move the tab to another pane.
            val lead = app.settings.barLead
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .tabDragSource(tab, paneId)
                    .clickable(
                        onClickLabel = when (lead) { "home" -> "Home"; "back" -> "Back"; else -> "Site info" },
                        enabled = when (lead) { "home" -> !tab.showHome; "back" -> tab.canBack && !tab.showHome; else -> true },
                    ) {
                        when (lead) {
                            "home" -> model.goHome(tab)
                            "back" -> model.native.tab("back", tab.id)
                            else -> app.openSiteSheet(tab)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(lead, transitionSpec = { (fadeIn(tween(200)) + scaleIn(tween(200), 0.7f)) togetherWith fadeOut(tween(150)) }, label = "lead") { l ->
                    when (l) {
                        "home" -> Icon(Icons.Rounded.Home, null, tint = fg.copy(alpha = if (tab.showHome) 0.5f else 1f))
                        "back" -> Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = fg.copy(alpha = if (tab.canBack && !tab.showHome) 1f else 0.38f))
                        else -> if (tab.showHome) Icon(if (secure) Icons.Rounded.Shield else Icons.Rounded.Home, "Site info", tint = fg)
                        else SiteIcon(tab.url, image = tab.favicon, title = tab.title, lookUp = false)
                    }
                }
                TorMark(secure)
            }
            // Switching tabs just swaps the address, with no zoom or bounce.
            Box(Modifier.weight(1f)) { AddressPill(tab, fg, siteButton = lead != "site") }
            // The user's own buttons, as many as fit, sliding in and out as they change.
            val fixed = (if (!strip && !bottomBar) 1 else 0) + (if (!bottomBar) 1 else 0)
            // Without a tab strip, toolbar widgets sit here, before the buttons.
            val widgetMax = if (strip) 0 else barWidgetRoom(barWidth - 250.dp)
            val widgetCount = app.toolWidgets.count { it.place == "bar" }.coerceAtMost(widgetMax)
            val room = ((barWidth - 48.dp - 150.dp - 48.dp * fixed - 92.dp * widgetCount) / 48.dp).toInt().coerceAtLeast(0)
            val resetShown = tab.secure && tab.created && !tab.showHome
            val buttons = app.settings.barButtons.filter { BarButtons.byId(it) != null && (it != "resetIdentity" || resetShown) }.take(room)
            if (widgetCount > 0) BarWidgets(paneId, widgetCount)
            Row(Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 500f)), verticalAlignment = Alignment.CenterVertically) {
                for (id in buttons) androidx.compose.runtime.key(id) {
                    PopIn { BarButton(id, paneId, tab, fg) { ResetButton(tab) } }
                }
            }
            // With the tab strip on screen, the tab count button isn't needed.
            if (!strip && !bottomBar) TabsButton(paneId, fg)
            if (!bottomBar) {
                var menuAt by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
                IconButton(
                    onClick = { app.openMenu(paneId, Offset(menuAt.right - 8f, menuAt.bottom - 6f)) },
                    modifier = Modifier.onGloballyPositioned { menuAt = it.boundsInRoot() },
                ) { Icon(Icons.Rounded.MoreVert, "Menu", tint = fg) }
            }
        }
    }
}

@Composable
private fun AddressPill(tab: BrowserTab, fg: Color, siteButton: Boolean = false) {
    val app = LocalApp.current
    val secure = tab.secure
    val home = tab.showHome || tab.url.isEmpty()
    val https = UrlUtil.isHttps(tab.url)
    val text = if (home) (if (secure) "Search privately" else "Search or type address") else UrlUtil.host(tab.url)
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(App.colors.pill)
            .clickable { app.openOmnibox(tab) }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Secure mode shows on its own toolbar button, so the pill keeps its normal icon.
        Icon(
            when {
                home -> Icons.Rounded.Search
                https -> Icons.Rounded.Lock
                else -> Icons.Rounded.LockOpen
            },
            if (siteButton && !home) "Site info" else null,
            Modifier.size(16.dp).then(
                if (siteButton && !home) Modifier.clickable { app.openSiteSheet(tab) } else Modifier,
            ),
            tint = when {
                home || https -> fg.copy(alpha = 0.7f)
                else -> Color(0xFFFF9800)
            },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (home) fg.copy(alpha = 0.6f) else fg,
            fontSize = 15.sp,
            fontWeight = if (home) FontWeight.Normal else FontWeight.Medium,
        )
    }
}

/** The broom: wipes the secure tab's identity and reloads. */
@Composable
private fun ResetButton(tab: BrowserTab) {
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
    }) {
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
            modifier = Modifier.weight(1f).focusRequester(focus),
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


/** How far a back swipe that steps back in a page's history has gone. */
@androidx.compose.runtime.Stable
class BackPeek {
    var pane by mutableStateOf<String?>(null)
        private set
    var fromLeft by mutableStateOf(true)
        private set
    /** The earlier page's title and address, shown behind the page while swiping back. */
    var earlier by mutableStateOf<Pair<String, String>?>(null)
    /** True when this back leaves the page for the home page, which shows behind it. */
    var toHome by mutableStateOf(false)
        private set
    val progress = androidx.compose.animation.core.Animatable(0f)

    suspend fun follow(paneId: String, p: Float, left: Boolean, home: Boolean = false) {
        pane = paneId
        fromLeft = left
        toHome = home
        progress.snapTo(p)
    }

    /** Eases the page back into place once the swipe ends either way. */
    suspend fun settle(committed: Boolean) {
        if (pane == null) return
        if (committed && toHome) {
            // The home page is already showing behind, so it just takes over.
            progress.snapTo(0f)
            pane = null
            toHome = false
            return
        }
        progress.animateTo(0f, if (committed) tween(260, easing = FastOutSlowInEasing) else spring(dampingRatio = 0.85f, stiffness = 500f))
        pane = null
    }
}

/** The page shrinks and moves aside while a back swipe is held, with a back arrow behind it. */
@Composable
private fun BackPeekFrame(paneId: String, tab: BrowserTab, content: @Composable () -> Unit) {
    val app = LocalApp.current
    val peek = app.backPeek
    val mine = peek.pane == paneId
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        if (mine && peek.toHome && !tab.showHome) {
            // Going back to the home page: it waits behind the page as it shrinks away.
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = (0.4f + peek.progress.value * 2f).coerceAtMost(1f) }) {
                HomePage(tab, paneId)
            }
        } else if (mine) {
            Box(Modifier.fillMaxSize().background(cs.surfaceContainer)) {
                val p = peek.progress.value
                // Where the swipe goes back to.
                peek.earlier?.let { (title, url) ->
                    if (url.isNotEmpty()) Column(
                        Modifier.align(Alignment.Center).padding(32.dp).graphicsLayer { alpha = (p * 2f).coerceAtMost(1f) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SiteIcon(url, 40.dp, title = title)
                        Spacer(Modifier.height(10.dp))
                        Text(title.ifEmpty { UrlUtil.host(url) }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text(UrlUtil.host(url), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
                Box(
                    Modifier
                        .align(if (peek.fromLeft) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 14.dp)
                        .graphicsLayer {
                            alpha = (p * 2.5f).coerceAtMost(1f)
                            val k = 0.6f + 0.4f * p
                            scaleX = k
                            scaleY = k
                        }
                        .size(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(cs.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack, null, tint = cs.onPrimaryContainer)
                }
            }
        }
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val p = if (mine) peek.progress.value else 0f
                if (p > 0f) {
                    val k = 1f - 0.08f * p
                    scaleX = k
                    scaleY = k
                    translationX = (if (peek.fromLeft) 1f else -1f) * size.width * 0.05f * p
                    shape = RoundedCornerShape((28 * p).dp)
                    clip = true
                    shadowElevation = 12f * p
                } else {
                    scaleX = 1f; scaleY = 1f; translationX = 0f; clip = false; shadowElevation = 0f
                }
            },
        ) { content() }
    }
}


/**
 * While a tab is dragged near an edge of this pane's page: the part a new pane
 * would take, sliding between sides as the finger moves, like Split screen.
 */
@Composable
private fun SideDropHint(side: SplitSide?) {
    val last = remember { arrayOfNulls<SplitSide>(1) }
    if (side != null) last[0] = side
    val s = last[0] ?: SplitSide.RIGHT
    val shown by animateFloatAsState(if (side != null) 1f else 0f, tween(160), label = "hintShown")
    val spec = spring<Float>(dampingRatio = 0.8f, stiffness = 600f)
    val l by animateFloatAsState(if (s == SplitSide.RIGHT) 0.5f else 0f, spec, label = "hintL")
    val t by animateFloatAsState(if (s == SplitSide.BOTTOM) 0.5f else 0f, spec, label = "hintT")
    val r by animateFloatAsState(if (s == SplitSide.LEFT) 0.5f else 1f, spec, label = "hintR")
    val b by animateFloatAsState(if (s == SplitSide.TOP) 0.5f else 1f, spec, label = "hintB")
    if (shown <= 0.01f) return
    val cs = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize().zIndex(3f).graphicsLayer { alpha = shown }) {
        Box(
            Modifier
                // The spring can overshoot a little past an edge, so the sizes are kept inside the pane.
                .padding(start = maxWidth * l.coerceIn(0f, 1f), top = maxHeight * t.coerceIn(0f, 1f))
                .size(maxWidth * (r - l).coerceIn(0f, 1f), maxHeight * (b - t).coerceIn(0f, 1f))
                .padding(8.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(cs.primary.copy(alpha = 0.18f))
                .border(3.dp, cs.primary, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AssistChip(
                onClick = {},
                label = { Text("New pane on the ${s.label.lowercase()}") },
                leadingIcon = { Icon(s.icon, null, Modifier.size(18.dp)) },
            )
        }
    }
}


/**
 * While a tab is dragged over this pane (from a tab strip, the title bar or the
 * address bar), small markers at each edge show where it can go: a new pane on
 * that side, or this pane itself. The one under the finger lights up.
 */
@Composable
private fun DropGuide(paneId: String, spot: TabDrag.Spot?) {
    val app = LocalApp.current
    val model = app.model
    val drag = app.drag
    val r = drag.panes[paneId]?.takeIf { paneId in model.panes }
    val here = drag.moving && r != null && r.contains(drag.position)
    val shown by animateFloatAsState(if (here) 1f else 0f, tween(180), label = "guide")
    if (shown <= 0.01f) return
    val cs = MaterialTheme.colorScheme
    val own = drag.tab?.let { model.paneTabs[paneId] == it.id } == true
    BoxWithConstraints(Modifier.fillMaxSize().zIndex(4f).graphicsLayer { alpha = shown }) {
        val wide = maxWidth > 420.dp
        if (model.canSplit) for (side in SplitSide.values()) {
            val on = spot?.side == side
            val grow by animateFloatAsState(if (on) 1.15f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "edge")
            val bg by animateColorAsState(if (on) cs.primary else cs.surfaceContainerHighest.copy(alpha = 0.92f), tween(140), label = "edgeBg")
            val align = when (side) {
                SplitSide.LEFT -> Alignment.CenterStart
                SplitSide.RIGHT -> Alignment.CenterEnd
                SplitSide.TOP -> Alignment.TopCenter
                SplitSide.BOTTOM -> Alignment.BottomCenter
            }
            // The top marker sits under the bars, where the page starts.
            val topPad = ((app.ui.bars[paneId]?.bottom ?: r?.top ?: 0f) - (r?.top ?: 0f)).coerceAtLeast(0f)
            Box(
                Modifier.align(align)
                    .padding(top = if (side == SplitSide.TOP) with(androidx.compose.ui.platform.LocalDensity.current) { topPad.toDp() } + 12.dp else 12.dp, bottom = 12.dp, start = 12.dp, end = 12.dp)
                    .graphicsLayer { scaleX = grow; scaleY = grow }
                    .shadow(6.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(bg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(side.icon, null, Modifier.size(18.dp), tint = if (on) cs.onPrimary else cs.primary)
                    if (wide || on) {
                        Spacer(Modifier.width(6.dp))
                        Text(side.label, style = MaterialTheme.typography.labelLarge, color = if (on) cs.onPrimary else cs.onSurface)
                    }
                }
            }
        }
        // In the middle: what letting go there does.
        if (spot?.side == null && own) {
            AssistChip(
                onClick = {},
                modifier = Modifier.align(Alignment.Center),
                label = {
                    Text(
                        when {
                            model.canSplit -> "Drag to an edge to split"
                            else -> "Drag onto another pane"
                        },
                    )
                },
                leadingIcon = { Icon(Icons.Outlined.ViewQuilt, null, Modifier.size(18.dp)) },
            )
        }
    }
}
