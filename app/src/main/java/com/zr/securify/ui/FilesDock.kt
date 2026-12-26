package com.zr.securify.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
import com.zr.securify.core.isTablet
import com.zr.securify.data.SIDE_PANEL_WIDTH
import com.zr.securify.data.ThemeArea

/**
 * The files panel pinned beside the pages. It's part of the browser's own screen and not one of the
 * panels that open over it, so pages stay usable and get the room that's left.
 */
@Stable
class FilesDock(private val app: AppState) {
    /** One opening of the panel. It closes itself through [overlay], as it does when it lies over the page. */
    internal class Open(val phoneFirst: Boolean, val restore: Boolean) {
        val overlay = Overlay(OverlayKind.SHEET, Enter.SIDE, true, false, {})
        /** Drawn once already: when it comes back after a full screen video, it's as it was. */
        var seen = false
        var used = false
    }

    internal var now by mutableStateOf<Open?>(null)
        private set
    val open get() = now?.overlay?.closing == false

    /** Whether Back is for the panel: only when that's what was touched last, or else it's the page's. */
    var hasBack by mutableStateOf(false)
        internal set

    fun show(phoneFirst: Boolean = false, restore: Boolean = false) { hasBack = false; now = Open(phoneFirst, restore) }
    fun close() { now?.let { app.ui.close(it.overlay, null) } }
    internal fun gone(o: Open) { if (now === o) { now = null; hasBack = false } }

    /** Pins the open panel beside the pages, or lets it lie over them again. */
    fun pin(on: Boolean) {
        app.settings.update { filesPinned = on }
        if (on) show(restore = true) else { close(); app.openDownloads(restore = true) }
    }
}

/** Set inside the pinned panel, for what has to behave differently there. */
val LocalDock = compositionLocalOf<FilesDock?> { null }

/** Lays [content] out beside the pinned panel, when there is one. */
@Composable
internal fun WithDock(content: @Composable () -> Unit) {
    val app = LocalApp.current
    val dock = app.dock
    val s = app.settings
    val open = dock.now
    val tablet = isTablet()
    // A window made small has no room for two things side by side.
    LaunchedEffect(tablet) { if (!tablet) dock.close() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val most = (maxWidth * 0.6f).coerceAtLeast(SideMin)
        var width by remember { mutableStateOf(s.sidePanelWidth.dp) }
        LaunchedEffect(s.sidePanelWidth) { width = s.sidePanelWidth.dp }
        val there = open != null && !app.model.immersive
        // Every new width makes the pages lay themselves out again, so they get one when the panel has come in
        // and one as it leaves. The panel does the moving.
        var settled by remember { mutableStateOf(false) }
        val taken = if (there && settled && open?.overlay?.closing == false) (if (s.liveResize) width else s.sidePanelWidth.dp).coerceIn(SideMin, most) + EDGE else 0.dp
        Box(
            Modifier.fillMaxSize().padding(end = taken)
                .pointerInput(dock) { awaitPointerEventScope { while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) dock.hasBack = false } },
        ) { content() }
        if (open != null && there) {
            val shown = remember { Animatable(if (open.seen) 1f else 0f) }
            LaunchedEffect(open, open.overlay.closing) {
                if (open.overlay.closing) {
                    settled = false
                    shown.animateTo(0f, tween(210, easing = FastOutSlowInEasing))
                    dock.gone(open)
                } else {
                    open.seen = true
                    shown.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 360f))
                    settled = true
                }
            }
            ThemedArea(ThemeArea.DOWNLOADS) {
                Row(
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(width.coerceIn(SideMin, most) + EDGE)
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                        .graphicsLayer { translationX = (1f - shown.value).coerceAtLeast(0f) * size.width }
                        .pointerInput(dock) { awaitPointerEventScope { while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) dock.hasBack = true } },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    var sizing by remember { mutableStateOf(false) }
                    val grip by animateDpAsState(if (sizing) 72.dp else 44.dp, Motion.lively(), label = "grip")
                    Box(
                        Modifier.width(EDGE - 6.dp).fillMaxHeight().resizeCursor(true)
                            .pointerInput(most) { detectTapGestures(onDoubleTap = { s.update { sidePanelWidth = SIDE_PANEL_WIDTH } }) }
                            .pointerInput(most) {
                                detectHorizontalDragGestures(
                                    onDragStart = { sizing = true; width = width.coerceIn(SideMin, most) },
                                    onDragEnd = { sizing = false; s.update { sidePanelWidth = width.value.toInt() } },
                                    onDragCancel = { sizing = false; width = s.sidePanelWidth.dp },
                                ) { change, dx -> change.consume(); width = (width - dx.toDp()).coerceIn(SideMin, most) }
                            }
                            .semantics { contentDescription = "Drag to resize the panel" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(5.dp, grip.coerceAtLeast(0.dp)).background(MaterialTheme.colorScheme.outline.copy(alpha = if (sizing) 1f else 0.6f), CircleShape))
                    }
                    Surface(
                        Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp), shape = RoundedCornerShape(26.dp),
                        color = App.colors.sheet, contentColor = MaterialTheme.colorScheme.onSurface, shadowElevation = 3.dp,
                    ) {
                        Column(Modifier.fillMaxSize().areaBackground(ThemeArea.DOWNLOADS).padding(top = 14.dp)) {
                            CompositionLocalProvider(LocalSidePanel provides true, LocalDock provides dock) {
                                // Built again for a new opening, but not slid in again.
                                key(open) {
                                    val restore = remember { open.restore || open.used }
                                    LaunchedEffect(Unit) { open.used = true }
                                    remember(open) { OverlayScope(app.ui, open.overlay) }.DownloadsSheet(restore, phoneFirst = open.phoneFirst && !restore)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                }
            }
        }
    }
}

/** The grip and the gap beside the panel. */
private val EDGE = 24.dp
