package com.zr.securify.ui

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.zr.securify.data.ThemeArea
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.ext.Ext
import com.zr.securify.ext.ExtPage

/** How an extension's popup is shown: beside its button on a tablet, sliding down on a phone. In dp. */
object PopupRoom {
    /** Phones slide: there's no room beside anything. */
    fun slides(screenW: Int, screenH: Int): Boolean = minOf(screenW, screenH) < 600

    /** The biggest a popup gets, so the page stays in sight around it. What's longer scrolls inside. */
    fun most(screenW: Int, screenH: Int): Pair<Int, Int> = minOf(560, screenW * 60 / 100) to minOf(600, screenH * 70 / 100)

    /** How much a page wider than its place is made smaller, so nothing is cut off. */
    fun shrink(pageW: Int, room: Int): Float = if (pageW <= room || pageW == 0) 1f else (room.toFloat() / pageW).coerceAtLeast(0.5f)
}

/**
 * Where something opened from the toolbar hangs: under the bars, in line with the button at [at], or
 * with the menu button when it was opened from the menu.
 */
internal fun AppState.under(at: Rect?): Offset {
    val m = activity.resources.displayMetrics
    val menu = menuSpots[model.focusedPane]
    val r = at ?: menu ?: Rect(m.widthPixels - 60 * m.density, 60 * m.density, m.widthPixels - 12 * m.density, 100 * m.density)
    val y = when {
        menu != null && r.center.y <= menu.bottom && r.bottom > menu.top - 100 * m.density -> maxOf(r.bottom, menu.bottom)
        // Low on the screen it opens upwards, and shouldn't cover its own button.
        r.center.y > m.heightPixels * 0.6f -> r.top - 4 * m.density
        else -> r.bottom
    }
    return Offset(if (r.center.x > m.widthPixels / 2f) r.right else r.left, y + 2 * m.density)
}

/** Opens an extension's popup. */
fun AppState.openExtPopup(e: Ext, path: String, tab: BrowserTab, at: Rect?) {
    addons.shut?.invoke()
    ui.closePopups()
    host.ext.touch(e, tab)
    ui.launch {
        val page = runCatching { ExtPage(host.ext, e, path) }.getOrElse { ui.toast("${e.name} couldn't open"); return@launch }
        addons.showing = page
        page.load()
        try {
            val c = activity.resources.configuration
            if (!PopupRoom.slides(c.screenWidthDp, c.screenHeightDp)) ui.popup<Unit>(under(at)) {
                addons.shut = { close(null) }
                page.onClose = { close(null) }
                BesidePopup(page)
            } else ui.screen<Unit>(Enter.FADE, transparent = true) {
                addons.shut = { close(null) }
                page.onClose = { close(null) }
                SlidePopup(e, page)
            }
        } finally {
            // Another popup may have taken its place by now.
            if (addons.showing === page) { addons.showing = null; addons.shut = null }
            page.close()
        }
    }
}

/** The page view of an extension. Taken out of where it was, so it can move from one place to another. */
@Composable
private fun PageBox(page: ExtPage, modifier: Modifier) {
    AndroidView({ c ->
        (page.view.parent as? ViewGroup)?.removeView(page.view)
        FrameLayout(c).also { it.addView(page.view, FrameLayout.LayoutParams(-1, -1)) }
    }, modifier, onRelease = { it.removeAllViews() })
}

/** Makes a page wider than [room] smaller, once, by the first size it says. */
@Composable
private fun rememberShrink(page: ExtPage, room: Int): Float {
    var small by remember { mutableStateOf(1f) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(page.width) {
        if (done || page.width == 0) return@LaunchedEffect
        done = true
        small = PopupRoom.shrink(page.width, room)
        if (small < 1f) page.view.evaluateJavascript("document.documentElement.style.zoom=$small", null)
    }
    return small
}

@Composable
private fun BesidePopup(page: ExtPage) {
    val c = LocalConfiguration.current
    val (mw, mh) = PopupRoom.most(c.screenWidthDp, c.screenHeightDp)
    val ready = page.width > 0 && page.height > 0
    val small = rememberShrink(page, mw)
    val w by animateDpAsState((if (ready) (page.width * small).toInt() else 320).coerceIn(160, mw).dp, Motion.move(), label = "popupW")
    val h by animateDpAsState((if (ready) (page.height * small).toInt() else 160).coerceIn(48, mh).dp, Motion.move(), label = "popupH")
    Surface(
        Modifier.pointerInput(Unit) { detectTapGestures { } }, shape = RoundedCornerShape(18.dp), color = Color.White, shadowElevation = 14.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Box(Modifier.size(w.coerceAtLeast(1.dp), h.coerceAtLeast(1.dp)), contentAlignment = Alignment.Center) {
            PageBox(page, Modifier.fillMaxSize())
            if (!ready) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        }
    }
}

@Composable
private fun OverlayScope.SlidePopup(e: Ext, page: ExtPage) {
    val app = LocalApp.current
    val screen = LocalConfiguration.current.screenWidthDp
    val small = rememberShrink(page, screen)
    val body = if (page.height > 0) (page.height * small).dp else null
    SlideDown(
        lead = { AddonIcon(e, 28.dp) }, title = e.name, body = body, solid = Color.White,
        actions = {
            IconButton({ close(); app.showAddon(e) }) { Icon(Icons.Rounded.MoreVert, "About this extension") }
        },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            PageBox(page, if (page.width in 1 until 360) Modifier.width(page.width.dp).fillMaxSize() else Modifier.fillMaxSize())
            if (page.height == 0) CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), strokeWidth = 3.dp)
        }
    }
}

/**
 * A panel that slides down from the top. The bar at its bottom edge drags it taller or shorter, and
 * pushing it far up closes it. [body] is how tall the content would like to be; null while that isn't known.
 */
@Composable
fun OverlayScope.SlideDown(
    lead: @Composable () -> Unit, title: String, body: Dp?, wide: Dp = 560.dp, solid: Color? = null,
    actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
) = ThemedArea(ThemeArea.MENU, solid = true) {
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, Motion.move()) }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).pointerInput(Unit) { detectTapGestures { close() } }.imePadding(),
    ) {
        val top = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
        val around = top + 56.dp + 28.dp
        val most = maxHeight * 0.96f
        val usual = (around + (body ?: 260.dp)).coerceIn(180.dp.coerceAtMost(most), most * 0.88f)
        var own by remember { mutableStateOf<Dp?>(null) }
        var dragging by remember { mutableStateOf(false) }
        val h by animateDpAsState((own ?: usual).coerceIn(80.dp, most.coerceAtLeast(80.dp)), if (dragging) snap() else Motion.move(), label = "slide")
        Surface(
            Modifier.align(Alignment.TopCenter).widthIn(max = wide).fillMaxWidth().height(h.coerceAtLeast(1.dp))
                .graphicsLayer { translationY = -size.height * (1f - shown.value).coerceIn(0f, 1f) }
                .pointerInput(Unit) { detectTapGestures { } },
            shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp), color = App.colors.sheet, contentColor = cs.onSurface, shadowElevation = 16.dp,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(top = top).height(56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    lead()
                    Spacer(Modifier.width(12.dp))
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    actions()
                    IconButton({ close() }) { Icon(Icons.Rounded.Close, "Close") }
                }
                Column(Modifier.weight(1f).fillMaxWidth().then(if (solid != null) Modifier.background(solid) else Modifier).clip(RoundedCornerShape(0.dp)), content = content)
                Box(
                    Modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = "Drag to resize" }.draggable(
                        rememberDraggableState { d -> own = ((own ?: h) + with(density) { d.toDp() }).coerceIn(80.dp, most.coerceAtLeast(80.dp)) },
                        Orientation.Vertical,
                        onDragStarted = { own = h; dragging = true },
                        onDragStopped = { speed ->
                            dragging = false
                            val now = own ?: usual
                            if (now < usual * 0.55f || speed < -1800f && now < usual) close()
                            else if (speed > 1800f) own = most
                        },
                    ),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(width = 40.dp, height = 4.dp).clip(CircleShape).background(cs.onSurfaceVariant.copy(alpha = 0.5f))) }
            }
        }
    }
}

/** One of an extension's own pages, like its options, on a screen of its own. */
fun AppState.openExtPage(e: Ext, path: String) = ui.launch {
    val page = runCatching { ExtPage(host.ext, e, path) }.getOrElse { ui.toast("${e.name} couldn't open"); return@launch }
    page.load()
    ui.screen<Unit>(area = ThemeArea.SETTINGS) {
        page.onClose = { close(null) }
        DisposableEffect(Unit) { onDispose { page.close() } }
        Column(Modifier.fillMaxSize().imePadding()) {
            ScreenTopBar(e.name, {
                if (page.view.canGoBack()) page.view.goBack() else close()
            }) {
                IconButton({ page.view.reload() }) { Icon(Icons.Rounded.Refresh, "Reload") }
                IconButton({ close() }) { Icon(Icons.Rounded.Close, "Close") }
            }
            PageBox(page, Modifier.weight(1f).fillMaxWidth().background(Color.White).windowInsetsPadding(WindowInsets.navigationBars))
        }
    }
}
