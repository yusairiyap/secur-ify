package com.zr.securify.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.HorizontalSplit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.data.ThemeArea
import com.zr.securify.dev.DevSession
import com.zr.securify.dev.DevState
import com.zr.securify.dev.DevTool
import com.zr.securify.dev.LogLevel

val DevTool.icon: ImageVector
    get() = when (this) {
        DevTool.ELEMENTS -> Icons.Rounded.Code
        DevTool.CONSOLE -> Icons.Rounded.Terminal
        DevTool.NETWORK -> Icons.Rounded.SwapVert
        DevTool.DEVICE -> Icons.Rounded.Devices
        DevTool.FILES -> Icons.Rounded.Folder
        DevTool.STORAGE -> Icons.Rounded.Storage
        DevTool.CHECK -> Icons.Rounded.Checklist
    }

/**
 * A pane's page with the developer tools beside or under it. The page keeps its place in the
 * tree whether they're open or not, so opening them never loads it again.
 */
@Composable
fun DevDock(tab: BrowserTab, modifier: Modifier, page: @Composable () -> Unit) {
    val app = LocalApp.current
    val hidden = tab.showHome || app.model.fullscreen || app.model.paneFull
    val opened = app.dev.of(tab)
    // Switching to a tab whose tools are already open shows them at once: only opening and closing move.
    val slide = remember(tab.id) { Animatable(if (opened != null) 1f else 0f) }
    // The page changes size once, behind the panel: laying a website out again on every frame would stutter.
    var settled by remember(tab.id) { mutableStateOf(opened != null) }
    // The tools that were just closed stay on screen until they've slid away.
    var last by remember(tab.id) { mutableStateOf(opened) }
    LaunchedEffect(tab.id, opened) {
        if (opened != null) {
            last = opened
            if (!settled) {
                slide.animateTo(1f, Motion.move())
                settled = true
            }
        } else if (last != null) {
            settled = false
            slide.animateTo(0f, Motion.move())
            last = null
        }
    }
    val session = if (hidden) null else opened ?: last
    val leaving = opened == null
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val w = with(density) { size.width.toDp() }
    val h = with(density) { size.height.toDp() }
    val right = when (app.settings.devDock) {
        "right" -> w >= 520.dp
        "bottom" -> false
        else -> w >= 760.dp
    }
    // With the keyboard up on a phone there's no room for both, so the tools take it all.
    val cover = session != null && !session.picking && (app.dev.full || (!right && h < 380.dp))
    var share by remember { mutableFloatStateOf(app.settings.devShare / 100f) }
    val part = when {
        cover -> 1f
        // While picking, the page gets most of the room.
        session?.picking == true && !right -> share.coerceAtMost(0.3f)
        else -> share
    }
    Box(modifier.clipToBounds().onSizeChanged { size = it }) {
        val room = session != null && !cover && settled && !leaving
        Box(
            Modifier.fillMaxSize().padding(
                end = if (room && right) w * part else 0.dp,
                bottom = if (room && !right) h * part else 0.dp,
            ),
        ) { page() }
        if (session != null && size != IntSize.Zero) Box(
            Modifier.align(if (right) Alignment.CenterEnd else Alignment.BottomCenter)
                .then(if (right) Modifier.fillMaxHeight().width(w * part) else Modifier.fillMaxWidth().height(h * part))
                .graphicsLayer {
                    // Clamped, as the spring runs a little past its end.
                    val away = 1f - slide.value.coerceIn(0f, 1f)
                    if (right) translationX = this.size.width * away else translationY = this.size.height * away
                },
        ) {
            ThemedArea(ThemeArea.MENU, solid = true) {
                androidx.compose.runtime.key(session) {
                    DevPanel(tab, session, right, leaving, wide = (if (right) w * part else w) >= 640.dp, tall = (if (right) h else h * part) >= 460.dp) { by, done ->
                        val whole = (if (right) size.width else size.height).coerceAtLeast(1)
                        share = (share - by / whole).coerceIn(0.2f, 0.85f)
                        if (done) app.settings.update { devShare = (share * 100).toInt() }
                    }
                }
            }
        }
    }
}

/** The tools themselves: a row of pages, and the one that's open. */
@Composable
private fun DevPanel(tab: BrowserTab, s: DevSession, right: Boolean, leaving: Boolean, wide: Boolean, tall: Boolean, onSize: (Float, Boolean) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val resize by rememberUpdatedState(onSize)
    // Closing cuts the line to the page first, so what was showing is kept while the panel slides away.
    val kept = remember { arrayOf(s.state) }
    if (!leaving) kept[0] = s.state
    LaunchedEffect(s.message) {
        s.message?.let { app.ui.toast(it); s.message = null }
    }
    val grip = Modifier.resizeCursor(right).pointerInput(right) {
        detectDragGestures(onDragEnd = { resize(0f, true) }, onDragCancel = { resize(0f, true) }) { c, d ->
            c.consume()
            app.dev.full = false
            resize(if (right) d.x else d.y, false)
        }
    }
    Row(Modifier.fillMaxSize().background(App.colors.sheet)) {
        if (right) Box(Modifier.width(12.dp).fillMaxHeight().then(grip), contentAlignment = Alignment.Center) {
            Box(Modifier.size(4.dp, 40.dp).background(cs.outlineVariant, CircleShape))
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            if (!right) Box(Modifier.fillMaxWidth().height(14.dp).then(grip), contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp, 4.dp).background(cs.outlineVariant, CircleShape))
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Where there isn't room for every name, only the open page keeps its own.
            val roomy = maxWidth >= 600.dp
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ if (s.picking) app.dev.stopPicking(tab.id) else app.dev.startPicking(tab) }) {
                    Icon(Icons.Rounded.AdsClick, "Pick an element on the page", tint = if (s.picking) cs.primary else cs.onSurfaceVariant)
                }
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (t in DevTool.entries) ToolTab(t, s.tool == t, s, names = roomy) { s.tool = t }
                }
                var at by remember { mutableStateOf(Rect.Zero) }
                IconButton({ app.dockMenu(tab, s, at) }, Modifier.onGloballyPositioned { at = it.boundsInRoot() }) { Icon(Icons.Rounded.MoreVert, "More") }
                IconButton({ app.dev.close(tab.id) }) { Icon(Icons.Rounded.Close, "Close the developer tools") }
            }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (kept[0]) {
                    DevState.CONNECTING -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp) }
                    DevState.FAILED, DevState.OFF -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.LinkOff, null, tint = cs.onSurfaceVariant)
                        Quiet(s.problem.ifEmpty { "The tools aren't connected to this page" })
                        Button({ s.connect() }) { Text("Try again") }
                    }
                    DevState.ON -> when (s.tool) {
                        DevTool.ELEMENTS -> DevElements(s, wide, tall)
                        DevTool.CONSOLE -> DevConsole(s)
                        DevTool.NETWORK -> DevNetwork(tab, s, wide)
                        DevTool.DEVICE -> DevDevice(tab, s)
                        DevTool.FILES -> DevFiles(s, wide)
                        DevTool.STORAGE -> DevStorage(s)
                        DevTool.CHECK -> DevCheck(s)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolTab(t: DevTool, on: Boolean, s: DevSession, names: Boolean, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    // Errors show as a number on the console's name, so they're seen from any page.
    val bad = if (t == DevTool.CONSOLE) s.console.count { it.level == LogLevel.ERROR } else 0
    val ink = if (on) cs.onSecondaryContainer else cs.onSurfaceVariant
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(on) { if (on) { kotlinx.coroutines.delay(60); view.bringIntoView() } }
    Row(
        Modifier.bringIntoViewRequester(view).height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) cs.secondaryContainer else Color.Transparent)
            .clickable(onClick = onTap).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(t.icon, if (names || on) null else t.label, Modifier.size(17.dp), tint = ink)
        if (names || on) {
            Spacer(Modifier.width(6.dp))
            Text(t.label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
        }
        if (bad > 0) Text(
            if (bad > 99) "99+" else "$bad",
            Modifier.padding(start = 6.dp).clip(CircleShape).background(cs.error).padding(horizontal = 6.dp),
            style = MaterialTheme.typography.labelSmall, color = cs.onError,
        )
    }
}

private fun AppState.dockMenu(tab: BrowserTab, s: DevSession, at: Rect) {
    fun dock(to: String) { dev.full = false; settings.update { devDock = to } }
    val now = settings.devDock
    devMenu(
        androidx.compose.ui.geometry.Offset(at.right, at.bottom), "Developer tools", null,
        listOfNotNull(
            DevAction(if (dev.full) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull, if (dev.full) "Show the page again" else "Fill the pane") { dev.full = !dev.full },
            if (now != "right") DevAction(Icons.Rounded.VerticalSplit, "Keep on the right") { dock("right") } else null,
            if (now != "bottom") DevAction(Icons.Rounded.HorizontalSplit, "Keep at the bottom") { dock("bottom") } else null,
            if (now != "auto") DevAction(Icons.Rounded.AutoAwesome, "Choose by screen size") { dock("auto") } else null,
        ) + listOf(
            null,
            DevAction(Icons.Rounded.Refresh, "Reload the page") { s.reload(false) },
            DevAction(Icons.Rounded.Sync, "Reload without the cache") { s.reload(true) },
        ),
    )
}
