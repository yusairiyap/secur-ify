package com.zr.securify.ui

import androidx.compose.ui.unit.dp
import com.zr.securify.core.OtherApps
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.graphics.luminance
import com.zr.securify.core.inkOf
import com.zr.securify.core.backOf
import com.zr.securify.core.LocalBaseTheme
import com.zr.securify.data.ThemeArea
import androidx.compose.material.icons.rounded.Check
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import android.net.Uri
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WebAssetOff
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.zr.securify.core.UrlUtil
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce

/** The browser window: panes in their layout, plus the dialogs pages ask for. */
@Composable
fun BrowserScreen() {
    val app = LocalApp.current
    val model = app.model
    val ui = app.ui

    LaunchedEffect(Unit) { model.events.collect { app.onPageEvent(it) } }
    // Pages keep full screen inside their pane while more than one pane is on screen.
    LaunchedEffect(model.multiPane) {
        model.native.send("splitPanes", mapOf("on" to model.multiPane))
        if (!model.multiPane && model.paneFull) model.setPaneFull(false)
    }
    TorWatcher()
    OnlineWatcher()
    AddonWatcher()
    // The developer tools of a closed tab go with it.
    LaunchedEffect(Unit) { snapshotFlow { model.tabs.map { it.id }.toSet() }.collect { app.dev.prune(it) } }
    // New here: the setup guide comes first, unless a link opened the app. Then it waits for the next start.
    LaunchedEffect(Unit) {
        if (!app.settings.onboarded && app.activity.intent?.action != android.content.Intent.ACTION_VIEW) app.openSetupGuide()
    }
    // Closing the only tab closes the app, with a fresh tab ready for next time.
    val tablet = com.zr.securify.core.isTablet()
    androidx.compose.runtime.SideEffect { app.flights.tablet = tablet }
    LaunchedEffect(Unit) {
        model.onBackgroundTab = {
            // The bars slide back if scrolling had hidden them, so the tab can be seen landing.
            app.showBars(model.ownerOf(it))
            app.flights.launch(it, model.ownerOf(it))
        }
    }
    LaunchedEffect(Unit) { model.onLastTabClosed = { if (app.settings.lastTabCloses) app.activity.finish() } }

    // Only hold Back when the browser has a use for it, so leaving the app
    // keeps Android's predictive back animation.
    // On a page the swipe moves it aside, over what Back goes to.
    val backScope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = ui.overlays.isEmpty() && model.canHandleBack) { progress ->
        val tab = model.focusedTab
        // Back on a page with no history goes to the home page, so the swipe shows it.
        val peek = !model.fullscreen && !tab.findOpen && !tab.showHome
        val kind = model.backKind(tab)
        val opener = if (kind == "opener") model.openerOf(tab) else null
        if (peek) {
            // The earlier page (or the tab a link came from) shows behind this one, and stays up while it loads.
            val prev = when (kind) {
                "home" -> null
                "opener" -> opener?.let { it.title to it.url }
                else -> (runCatching { model.native.call("backItem", mapOf("id" to tab.id)) }.getOrNull() as? Map<*, *>)?.let {
                    (it["title"] as? String).orEmpty() to (it["url"] as? String).orEmpty()
                }
            }
            val shot = when (kind) {
                "history" -> app.host.tabs[tab.id]?.backShot()
                "opener" -> opener?.let { app.host.tabs[it.id]?.lastLook() }
                else -> null
            }?.asImageBitmap()
            app.backPeek.begin(model.focusedPane, prev, shot, if (kind == "home") tab else opener?.takeIf { it.showHome })
            // Going home leaves the page where it is, so that can slide off itself.
            val picture = if (kind == "home") null else app.pageNow(model.focusedPane)
            try {
                progress.collect { e -> app.backPeek.follow(e.progress, e.swipeEdge == BackEventCompat.EDGE_LEFT) }
            } catch (c: CancellationException) {
                app.backPeek.cancel(backScope)
                throw c
            }
            app.backPeek.leave(backScope, picture) {
                val to = if (kind == "history") tab else opener?.takeIf { !it.showHome }
                if (to != null) { to.backShot = shot; to.backTo = prev ?: ("" to "") }
                if (opener != null) { TabDraw.slid.add(tab.id); TabDraw.ready[opener.id] = false }
                model.handleBack()
                // A tab that's still open has nothing to load: it only has to be drawn again.
                if (opener != null && to?.created == true) backScope.launch {
                    kotlinx.coroutines.withTimeoutOrNull(900) { androidx.compose.runtime.snapshotFlow { TabDraw.ready[to.id] == true }.first { it } }
                    kotlinx.coroutines.delay(48)
                    to.backTo = null
                }
            }
            return@PredictiveBackHandler
        }
        progress.collect { }
        if (!model.handleBack()) app.activity.moveTaskToBack(true)
    }

    // With another job for the mouse's Back button, Android still sends its own Back after it, which is then left alone.
    val sideBack = app.keys.binds.of(Trigger(By.MOUSE, Trigger.BACK)) != Shortcut.BACK
    BackHandler(enabled = sideBack && ui.overlays.isEmpty()) { if (!app.mouse.sideBack && !model.handleBack()) app.activity.moveTaskToBack(true) }

    val strip = anyTabStrip()
    val captionTabs = captionTabsShown()
    // In a desktop window the tabs sit in the title bar, next to the window's own buttons.
    // The phone's own icons follow whatever is behind them: a full screen on top, or the bars.
    val base = LocalBaseTheme.current
    val screen = ui.overlays.lastOrNull { it.kind == OverlayKind.SCREEN && !it.closing }
    fun darkBehind(area: ThemeArea?) =
        if (area == null) base.colors.isDark else base.inkOf(area).luminance() > base.backOf(area).luminance()
    val darkTop = if (screen != null) darkBehind(screen.area) else darkBehind(if (strip) ThemeArea.TABS else ThemeArea.ADDRESS)
    val darkBottom = if (screen != null) darkBehind(screen.area) else darkBehind(ThemeArea.BOTTOM)
    LaunchedEffect(app.settings.captionTabs) {
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            val t = android.view.WindowInsetsController.APPEARANCE_TRANSPARENT_CAPTION_BAR_BACKGROUND
            app.activity.window.insetsController?.setSystemBarsAppearance(if (app.settings.captionTabs) t else 0, t)
        }
    }
    LaunchedEffect(darkTop, darkBottom) {
        // Status and navigation bar icons follow the app's own theme, not the phone's,
        // so they stay readable when the app is light and the phone is dark.
        androidx.core.view.WindowCompat.getInsetsController(app.activity.window, app.activity.window.decorView).apply {
            isAppearanceLightStatusBars = !darkTop
            isAppearanceLightNavigationBars = !darkBottom
        }
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            val light = android.view.WindowInsetsController.APPEARANCE_LIGHT_CAPTION_BARS
            app.activity.window.insetsController?.setSystemBarsAppearance(if (darkTop) 0 else light, light)
        }
    }
    Box(Modifier.fillMaxSize().hiddenWhen { ui.hidden() }.background(base.backOf(if (strip) ThemeArea.TABS else ThemeArea.ADDRESS))) {
    if (captionTabs) ThemedArea(ThemeArea.TABS) { TabStrip(model.focusedPane, captionArea()) }
    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(if (model.immersive) WindowInsets(0) else WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        KeyboardInset(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { keyboardComing, keyboardIn ->
            WithDock { Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    SplitView(model.root, app.settings.liveResize, model.layoutTick) { id -> PaneView(id) }
                    PaneGhostLayer()
                    FloatingWidgetLayer()
                    PinPickLayer(app.pins)
                    DropOverlay()
                }
                // The bottom bar steps aside for the keyboard like Chrome's: it fades and slides
                // down as the keyboard comes up, and leaves the layout once the keyboard is in, so
                // the page resizes only once. It comes back as soon as the keyboard starts closing.
                if (bottomBarShown() && !model.immersive && !keyboardIn) {
                    val away by androidx.compose.animation.core.animateFloatAsState(
                        if (keyboardComing) 1f else 0f,
                        androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                        label = "barAway",
                    )
                    // Slides down out of the way while the page in focus scrolls down.
                    val slide = app.slide(model.focusedPane)
                    androidx.compose.runtime.DisposableEffect(slide) { onDispose { slide.bottom = 0 } }
                    Box(Modifier.overPage(slide).graphicsLayer { alpha = 1f - away; translationY = size.height * 0.6f * away }) { ThemedArea(ThemeArea.BOTTOM) { BottomToolbar() } }
                }
                if (!model.immersive) NavigationBarSpace()
            } }
        }
    }
    }
    OverlayHost(ui)
    TabFlightLayer(app.flights)
    BarCarryLayer(app.barCarry)
    MouseLineLayer(app.mouse)
    NoticeHost(ui)
    AppLockLayer()
}

/** Keeps the page clear of the gesture or button bar at the bottom. */
@Composable
private fun NavigationBarSpace() {
    Box(Modifier.fillMaxWidth().areaBackground(ThemeArea.BOTTOM, picture = false).windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)))
}

/**
 * Makes room for the keyboard once, after it has finished sliding, instead of
 * on every frame. Each resize makes every open page lay itself out again, so
 * this keeps typing smooth. Does nothing while another screen is on top.
 */
@OptIn(FlowPreview::class)
@Composable
private fun KeyboardInset(modifier: Modifier, content: @Composable (coming: Boolean, isIn: Boolean) -> Unit) {
    val app = LocalApp.current
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    var applied by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        snapshotFlow { if (app.ui.clear) ime.getBottom(density) else -1 }
            .debounce(140)
            .collect { if (it >= 0) applied = it }
    }
    // Closing: the page takes its full height as soon as the keyboard starts going
    // down, so the keyboard slides away over the page instead of leaving a gap.
    val target = WindowInsets.imeAnimationTarget
    LaunchedEffect(Unit) {
        snapshotFlow { if (app.ui.clear) target.getBottom(density) else -1 }
            .collect { if (it >= 0 && it < applied) applied = it }
    }
    // The bottom inset under the keyboard is the navigation bar, already left out.
    val nav = with(density) { WindowInsets.navigationBars.getBottom(this) }
    val coming by remember { androidx.compose.runtime.derivedStateOf { app.ui.clear && target.getBottom(density) > 0 } }
    Box(modifier.padding(bottom = with(density) { (applied - if (applied > 0) nav else 0).coerceAtLeast(0).toDp() })) {
        content(coming, applied > 0)
    }
}

// ---- What pages ask for ---------------------------------------------------------

private fun AppState.onPageEvent(e: Map<String, Any?>) {
    when (e["type"]) {
        "permission" -> permission(e)
        "userScript" -> addons.addScript(e["url"] as? String ?: "", model.tabById(e["tab"] as? String))
        "addonsRest" -> ui.notify("This page kept stopping", androidx.compose.material.icons.Icons.Rounded.Extension, listOf("Extensions" to { openExtensions() }), tone = NoticeTone.BAD, detail = "Its tab goes on without extensions")
        "external" -> external(e)
        "pin" -> pins.onPage(e)
        "part" -> pins.onPart(model.tabById(e["tab"] as? String), e["part"] as? String)
        "middle" -> model.tabById(e["tab"] as? String)?.let { keys.onMiddle(it, e["mods"] as? String ?: "") }
        "contextMenu" -> {
            val tab = model.tabById(e["tab"] as? String) ?: model.focusedTab
            val x = (e["x"] as? Number)?.toFloat()
            val y = (e["y"] as? Number)?.toFloat()
            showPageMenu(
                e["link"] as? String, e["image"] as? String, tab, model.paneOfTab(tab.id) ?: model.focusedPane,
                at = if (x != null && y != null) androidx.compose.ui.geometry.Offset(x, y) else null,
                video = e["video"] as? String,
                mouse = e["mouse"] == true, text = e["text"] as? String, editable = e["editable"] == true,
            )
        }
        // The selection is being changed: the card steps aside until it's settled, or goes with it.
        "translateMoving" -> HeldCard.moving(e["tab"] as? String)
        "translateStay" -> HeldCard.back(e["tab"] as? String)
        "translateEnd" -> HeldCard.end(e["tab"] as? String)
        "translate" -> {
            val tab = model.tabById(e["tab"] as? String) ?: model.focusedTab
            val text = (e["text"] as? String).orEmpty()
            val x = (e["x"] as? Number)?.toFloat()
            val y = (e["y"] as? Number)?.toFloat()
            if (text.isBlank()) ui.toast("There's no text to translate there")
            else if (e["live"] == true) {
                fun at(k: String, or: Float?) = (e[k] as? Number)?.toFloat() ?: or ?: 0f
                followSelection(
                    tab, com.zr.securify.data.HeldText(text, (e["around"] as? String).orEmpty(), (e["at"] as? Number)?.toInt() ?: 0),
                    androidx.compose.ui.geometry.Rect(at("left", x), at("top", y), at("right", x), at("bottom", y)),
                )
            } else showTranslation(
                tab, com.zr.securify.data.HeldText(text, (e["around"] as? String).orEmpty(), (e["at"] as? Number)?.toInt() ?: 0),
                if (x != null && y != null) androidx.compose.ui.geometry.Offset(x, y) else null,
            )
        }
        // "Inspect" in a page's own menu: the element it was opened on is already marked in the page.
        "inspect" -> model.tabById(e["tab"] as? String)?.let { tab ->
            val open = dev.of(tab) != null
            dev.show(tab, com.zr.securify.dev.DevTool.ELEMENTS)?.let { if (open) it.takePicked() }
        }
        // Over a full-screen video the app's own notices are hidden, so the phone's toast shows instead.
        "videoNote" -> (e["text"] as? String)?.let {
            if (model.fullscreen) android.widget.Toast.makeText(activity, it, android.widget.Toast.LENGTH_SHORT).show() else ui.toast(it)
        }
        // The next time the page opens it's told what this really is, so the check can pass.
        "siteCheck" -> model.tabById(e["tab"] as? String)?.let { tab ->
            if (tab === model.focusedTab) ui.snack("If this site's robot check repeats, reload the page", "Reload") { model.native.tab("reload", tab.id) }
        }
        "popupBlocked" -> {
            val url = e["url"] as? String ?: ""
            val tab = model.tabById(e["tab"] as? String)
            ui.notify(
                "Pop-up blocked", Icons.Outlined.WebAssetOff,
                actions = if (url.isEmpty()) emptyList() else listOf("Open" to {
                    model.newTab(url = url, secure = tab?.secure == true, pane = tab?.let { model.paneOfTab(it.id) } ?: model.focusedPane, opener = tab?.id)
                }),
            )
        }
        "videoTap" -> {
            val tab = model.tabById(e["tab"] as? String) ?: model.focusedTab
            (e["info"] as? String)?.let { downloadVideo(tab, it) }
        }
        "download" -> {
            val name = e["name"] as? String ?: "file"
            val id = e["id"] as? String ?: ""
            // The bars slide back if scrolling had hidden them, so the downloads button can be seen filling.
            if (e["begins"] == true) showBars(model.focusedPane)
            when (e["status"]) {
                "running" -> if (((e["received"] as? Number)?.toLong() ?: 0L) == 0L && e["resumed"] != true) ui.notify(
                    name, download = id,
                    actions = listOf("Downloads" to { openDownloads(); Unit }),
                )
                "done" -> ui.notify(
                    name,
                    detail = fileSize((e["total"] as? Number)?.toLong()?.takeIf { it > 0 } ?: (e["received"] as? Number)?.toLong() ?: 0L).let { if (it == "0 B") "Downloaded" else "Downloaded · $it" } + ((e["folder"] as? String)?.takeIf { it.isNotEmpty() }?.let { " · ${com.zr.securify.data.FolderPath.name(it)}" } ?: ""),
                    icon = Icons.Rounded.Check, download = id,
                    tone = NoticeTone.GOOD, long = true,
                    actions = listOf("Open" to { openDownloadHere(id, name, e["mime"] as? String ?: ""); Unit }, "Downloads" to { openDownloads(); Unit }),
                )
                "failed" -> ui.notify(
                    "Download failed", detail = name, tone = NoticeTone.BAD,
                    actions = listOf("Downloads" to { openDownloads(); Unit }),
                )
            }
        }
        "downloadAsk" -> askDownload(e)
        "downloadFailed" -> ui.notify("This file can't be saved", tone = NoticeTone.BAD)
        "crashed" -> ui.notify("The page crashed and was reloaded", Icons.Rounded.Refresh)
        "toast" -> ui.toast(e["text"] as? String ?: "")
        "drop" -> drop(e)
        // Moving on from a held link drags it, so its menu steps aside.
        "linkDrag" -> ui.closeAll()
        "filePicker" -> runFilePicker(e)
    }
}

private fun AppState.permission(e: Map<String, Any?>) = ui.launch {
    val kinds = (e["kinds"] as? List<*>)?.map { it.toString() } ?: emptyList()
    val host = UrlUtil.host(e["origin"] as? String ?: "")
    val allow = ui.confirm(
        "$host wants your ${kinds.joinToString(" and ")}", "Just this once, for this page", yes = "Allow", no = "Block",
        icon = when {
            e["location"] == true -> Icons.Outlined.Place
            kinds.any { it.contains("camera", true) } -> Icons.Outlined.Videocam
            kinds.any { it.contains("mic", true) } -> Icons.Outlined.Mic
            else -> Icons.Outlined.PrivacyTip
        },
    )
    val method = if (e["location"] == true) "respondLocation" else "respondPermission"
    model.native.call(method, mapOf("request" to e["request"], "allow" to allow))
}

/** A page wants to open another app: says which one, and closes the tab when it only led there. */
private fun AppState.external(e: Map<String, Any?>) {
    // Some pages ask again and again.
    if (asksToLeave) return
    asksToLeave = true
    val url = e["url"] as? String ?: ""
    ui.launch {
        try {
            val to = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { OtherApps.find(activity, url) }
            fun tab() = model.tabById(e["tab"] as? String)
            fun host(of: String?) = of.orEmpty().takeIf { it.startsWith("http") }?.let { UrlUtil.host(it) }.orEmpty()
            val page = host(tab()?.shownUrl)
            val leaves = e["window"] != true && tab()?.let {
                model.justALink(it) && OtherApps.leftOver(
                    com.zr.securify.net.AdFilter.site(host(it.url)), e["empty"] == true, e["tapped"] == true,
                    System.currentTimeMillis() - it.openedAt, OtherApps.scheme(OtherApps.intent(url), url), to.packages,
                )
            } == true
            val ok = ui.dialog<Boolean>(tapOutside = true) {
                AskCard(
                    Icons.AutoMirrored.Rounded.OpenInNew, if (to.name != null) "Open ${to.name}?" else "Open in another app?",
                    listOfNotNull(if (page.isNotEmpty()) "From $page" else null, if (leaves) "This tab closes after" else null).joinToString(". ").ifEmpty { null },
                    "Open", { close(true) }, "Stay here", { close(false) },
                    lead = to.icon?.let { b -> { androidx.compose.foundation.Image(b.asImageBitmap(), null, Modifier.size(44.dp)) } },
                )
            } == true
            if (!ok) return@launch
            if (model.native.call("openExternal", mapOf("url" to url)) != true) { ui.toast("No app can open this link"); return@launch }
            if (leaves) tab()?.let { model.closeLeftOver(it) }
        } finally { asksToLeave = false }
    }
}

/** Something was dropped on the window: open links in the pane under the finger. */
private fun AppState.drop(e: Map<String, Any?>) {
    val density = activity.resources.displayMetrics.density
    val x = ((e["x"] as? Number)?.toFloat() ?: 0f) * density
    val y = ((e["y"] as? Number)?.toFloat() ?: 0f) * density
    val texts = (e["texts"] as? List<*>)?.map { it.toString() } ?: emptyList()
    val files = (e["files"] as? List<*>)?.map { it.toString() } ?: emptyList()
    val pane = drag.panes.entries.firstOrNull { it.value.contains(androidx.compose.ui.geometry.Offset(x, y)) }?.key
        ?: model.focusedPane
    if (texts.isNotEmpty()) {
        val tab = model.tabInPane(pane)
        model.newTab(url = texts.first().trim(), secure = tab.secure, pane = pane)
    }
    if (files.isNotEmpty()) {
        ui.toast(if (files.size == 1) "Saved ${files.first()} to Downloads" else "Saved ${files.size} files to Downloads")
    }
}
