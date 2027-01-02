package com.zr.securify.ui

import androidx.compose.animation.core.animateFloat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.zr.securify.core.isTablet
import com.zr.securify.data.SIDE_PANEL_WIDTH
import com.zr.securify.data.ThemeArea
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zr.securify.core.App
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class OverlayKind { SCREEN, SHEET, DIALOG, POPUP }

/** How a full screen slides in: from the side (pages), from the top or bottom (the tab overview), or growing by itself with [LocalGrown]. */
enum class Enter { SIDE, TOP, BOTTOM, FADE, GROW }

/** How far a screen that opens with [Enter.GROW] is, from 0 to 1. Read it while drawing, so nothing is built again on the way. */
val LocalGrown = androidx.compose.runtime.staticCompositionLocalOf<() -> Float> { { 1f } }

/** One screen, sheet or dialog on top of the browser. */
@Stable
class Overlay internal constructor(
    val kind: OverlayKind,
    val enter: Enter,
    val skipPartial: Boolean,
    val transparent: Boolean,
    val content: @Composable OverlayScope.() -> Unit,
    /** Where a floating menu opens from, in window pixels. */
    val anchor: androidx.compose.ui.geometry.Offset = androidx.compose.ui.geometry.Offset.Unspecified,
    /** Whose colours and background it takes. */
    val area: ThemeArea? = null,
    /** A side pane that comes in from the left, for something opened from the left of the screen. */
    val fromLeft: Boolean = false,
    /** Whether a tap beside a dialog closes it. */
    val tapOutside: Boolean = false,
    /** A floating menu that glides in and out, for something to read rather than a menu to tap. */
    val gentle: Boolean = false,
    /** Floats beside the page instead of over it: everything around the card can still be used. */
    val live: Boolean = false,
) {
    /** A [live] card that hangs from a place of its own, like a button, and stays there while they browse. */
    val stays get() = live && anchor.isSpecified
    /** What a [live] card keeps clear of, in window pixels. */
    var spot by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    /** Where a floating menu has gone since it opened, when it moves along to something else. It glides there. */
    internal var moved by mutableStateOf<androidx.compose.ui.geometry.Offset?>(null)
    /** Hears where the mouse is around a floating menu, and a click there first: true keeps the menu open. */
    internal var onMouse: ((androidx.compose.ui.geometry.Offset, click: Boolean) -> Boolean)? = null
    /** Where a floating card is, in window pixels. */
    internal var card = androidx.compose.ui.geometry.Rect.Zero
    internal val result = CompletableDeferred<Any?>()
    internal var value: Any? = null
    var closing by mutableStateOf(false)
        internal set
    /** Out of sight but still open, while something picked up from it is dragged over the page. */
    var ghost by mutableStateOf(false)
        internal set
    internal val openedAt = android.os.SystemClock.uptimeMillis()
    /** When it first was on screen, or 0 before that. */
    internal var drawnAt = 0L
    /** A full screen that has finished opening and hides everything under it. */
    internal var solid by mutableStateOf(false)
    internal val visible = MutableTransitionState(false).apply { targetState = true }
}

/** What a screen, sheet or dialog can do to itself. */
@Stable
class OverlayScope(private val ui: Ui, private val overlay: Overlay) {
    /** Closes it, answering whoever opened it with [value]. */
    fun close(value: Any? = null) = ui.close(overlay, value)

    /** Whether nothing lies over it. What's part of the browser's own screen is under anything that opens. */
    val onTop get() = ui.overlays.lastOrNull { !it.closing }.let { it == null || it === overlay }

    /** Fades a floating menu out without closing it, so a finger that started on it can keep dragging. */
    fun ghost(on: Boolean) { overlay.ghost = on }

    /** Takes a floating menu along to hang from [at]. */
    internal fun moveTo(at: androidx.compose.ui.geometry.Offset) { overlay.moved = at }

    /** Tells [on] where the mouse goes around a floating menu, and of clicks there, as in [Overlay.onMouse]. */
    internal fun onMouse(on: (androidx.compose.ui.geometry.Offset, click: Boolean) -> Boolean) { overlay.onMouse = on }
}

/**
 * The app's screens, sheets, dialogs and messages, kept as a stack above the
 * browser. Opening one can wait for its answer, like Flutter's Navigator.
 */
@Stable
class Ui(val scope: CoroutineScope) {
    val overlays = mutableStateListOf<Overlay>()
    private var noticeJob: Job? = null

    suspend fun <T> open(
        kind: OverlayKind,
        enter: Enter = Enter.SIDE,
        skipPartial: Boolean = true,
        transparent: Boolean = false,
        area: ThemeArea? = null,
        fromLeft: Boolean = false,
        tapOutside: Boolean = false,
        content: @Composable OverlayScope.() -> Unit,
    ): T? {
        val o = Overlay(kind, enter, skipPartial, transparent, content, area = area, fromLeft = fromLeft, tapOutside = tapOutside)
        overlays.add(o)
        @Suppress("UNCHECKED_CAST")
        return o.result.await() as T?
    }

    suspend fun <T> screen(
        enter: Enter = Enter.SIDE, transparent: Boolean = false, area: ThemeArea? = null, content: @Composable OverlayScope.() -> Unit,
    ): T? = open(OverlayKind.SCREEN, enter, transparent = transparent, area = area, content = content)

    /** A panel: a sheet from the bottom, or a pane on the right (or left) on tablets. */
    suspend fun <T> sheet(
        skipPartial: Boolean = true, area: ThemeArea = ThemeArea.MENU, fromLeft: Boolean = false, content: @Composable OverlayScope.() -> Unit,
    ): T? = open(OverlayKind.SHEET, skipPartial = skipPartial, area = area, fromLeft = fromLeft, content = content)

    suspend fun <T> dialog(tapOutside: Boolean = false, content: @Composable OverlayScope.() -> Unit): T? =
        open(OverlayKind.DIALOG, tapOutside = tapOutside, content = content)

    /**
     * A small floating menu that opens at [at] (window pixels) and closes when you tap outside it. A
     * [gentle] one glides in and out more slowly and keeps to its side of [at] as it grows.
     */
    suspend fun <T> popup(at: androidx.compose.ui.geometry.Offset, gentle: Boolean = false, content: @Composable OverlayScope.() -> Unit): T? {
        val o = Overlay(OverlayKind.POPUP, Enter.FADE, true, true, content, at, gentle = gentle)
        overlays.add(o)
        @Suppress("UNCHECKED_CAST")
        return o.result.await() as T?
    }

    /** A card that hangs from [at] like a [popup], but leaves the page usable and stays until it's closed. */
    suspend fun <T> stay(at: androidx.compose.ui.geometry.Offset, made: (Overlay) -> Unit, content: @Composable OverlayScope.() -> Unit): T? {
        val o = Overlay(OverlayKind.POPUP, Enter.FADE, true, true, content, at, gentle = true, live = true)
        overlays.add(o)
        made(o)
        @Suppress("UNCHECKED_CAST")
        return o.result.await() as T?
    }

    /** A card that floats clear of [spot] while the page stays usable. [made] gets it, to move it along. */
    suspend fun live(spot: androidx.compose.ui.geometry.Rect, made: (Overlay) -> Unit, content: @Composable OverlayScope.() -> Unit) {
        val o = Overlay(OverlayKind.POPUP, Enter.FADE, true, true, content, gentle = true, live = true)
        o.spot = spot
        overlays.add(o)
        made(o)
        o.result.await()
    }

    /**
     * Whether a full screen hides what's under [o], or the browser itself. Android would still draw it for
     * every frame, web page and all, which cost power and made scrolling in the full screen stutter.
     */
    fun hidden(o: Overlay? = null) = overlays.any { it.solid && !it.closing && it !== o && (o == null || overlays.indexOf(it) > overlays.indexOf(o)) }

    /** Nothing is on top of the browser, apart from a card that leaves it usable. */
    val clear get() = overlays.none { !it.live }

    /**
     * Whether a finger that came down at [time] was meant for what's now covered. Building a big screen
     * takes a moment, and a second tap in that moment used to open it twice.
     * A little longer still, so the second half of a double tap doesn't close what the first one opened.
     */
    fun early(time: Long): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        return overlays.any { !it.live && !it.closing && now - it.openedAt < 1500 && (it.drawnAt == 0L || time in it.openedAt until it.drawnAt + 250) }
    }

    /** Closes the floating menus, but not a card that stays beside the page. */
    fun closePopups() = overlays.filter { it.kind == OverlayKind.POPUP && !it.live }.forEach { close(it, null) }

    /**
     * Whether something covers the page at a spot (window pixels), so a mouse button pressed there
     * isn't for the page. A right click beside a floating menu is: it opens the page's menu there.
     */
    fun covers(x: Float, y: Float, right: Boolean): Boolean {
        val at = androidx.compose.ui.geometry.Offset(x, y)
        for (o in overlays.reversed()) {
            if (o.closing) continue
            if (o.kind != OverlayKind.POPUP || o.card.contains(at)) return true
            if (!o.live && !right) return true
        }
        return false
    }

    /** Starts [block] without waiting, for button handlers. */
    fun launch(block: suspend CoroutineScope.() -> Unit) = scope.launch(block = block)

    internal fun close(o: Overlay, value: Any?) {
        if (o.closing) return
        o.value = value
        o.closing = true
        if (o.kind == OverlayKind.DIALOG) remove(o)
        else if (o.kind == OverlayKind.SCREEN) o.visible.targetState = false
    }

    internal fun remove(o: Overlay) {
        overlays.remove(o)
        o.result.complete(o.value)
    }

    /** Closes everything on top of the browser. */
    fun closeAll() = overlays.toList().forEach { close(it, null) }

    val topIsScreen get() = overlays.lastOrNull()?.kind == OverlayKind.SCREEN

    /** The message card under the address bar, or null. */
    var notice by mutableStateOf<Notice?>(null)
        private set

    /** Where each pane's address bar sits, so notices land just below the one in use. */
    val bars = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>()

    /**
     * Shows a short message under the address bar. [download] links it to a
     * download so it shows live progress. Replaces whatever was showing.
     */
    fun notify(
        text: String,
        icon: ImageVector? = null,
        actions: List<Pair<String, () -> Unit>> = emptyList(),
        download: String? = null,
        long: Boolean = false,
        tone: NoticeTone = NoticeTone.NORMAL,
        detail: String? = null,
    ) {
        if (text.isBlank()) return
        noticeJob?.cancel()
        val same = notice?.takeIf { download != null && it.download == download && it.text == text && it.tone == tone }
        // The same download message again just stays up longer, so it doesn't flicker.
        val n = same ?: Notice(text, icon, actions, download, tone, detail)
        notice = n
        noticeJob = scope.launch {
            delay(if (long || actions.isNotEmpty() || download != null) 5000 else 2800)
            if (notice === n) notice = null
        }
    }

    fun dismissNotice() {
        noticeJob?.cancel()
        notice = null
    }

    /** Keeps the message up while a finger is on it. */
    fun holdNotice(hold: Boolean) {
        val n = notice ?: return
        noticeJob?.cancel()
        if (!hold) noticeJob = scope.launch { delay(2500); if (notice === n) notice = null }
    }

    fun toast(text: String) = notify(text)

    fun snack(text: String, action: String, long: Boolean = false, onAction: () -> Unit) =
        notify(text, actions = listOf(action to onAction), long = long)
}

enum class NoticeTone { NORMAL, GOOD, BAD }

/** One message for [NoticeHost]. */
class Notice(
    val text: String,
    val icon: ImageVector?,
    val actions: List<Pair<String, () -> Unit>>,
    val download: String?,
    val tone: NoticeTone,
    /** A short second line, like a file's size. */
    val detail: String? = null,
) {
    val key = System.nanoTime()
}

val LocalUi = staticCompositionLocalOf<Ui> { error("No Ui") }

/** Draws every open screen, sheet and dialog, oldest at the bottom. */
@Composable
fun OverlayHost(ui: Ui) {
    // Sheets and dialogs are windows of their own, so one that opens now would land on top of the lock.
    val locked = com.zr.securify.core.AppLock.app
    val before = remember(locked) { ui.overlays.toSet() }
    // Picked out here, never with a continue in the loop: Compose then stops telling the rest apart by
    // their key, so closing one builds those above it again and their opening plays twice.
    val drawn = if (locked) ui.overlays.filter { it in before } else ui.overlays
    for (o in drawn) {
        key(o) {
            val scope = remember(o) { OverlayScope(ui, o) }
            LaunchedEffect(o) { androidx.compose.runtime.withFrameNanos { }; o.drawnAt = android.os.SystemClock.uptimeMillis() }
            when (o.kind) {
                OverlayKind.SCREEN -> if (o.area == null) ScreenOverlay(ui, o, scope) else ThemedArea(o.area) { ScreenOverlay(ui, o, scope) }
                OverlayKind.SHEET -> {
                    // Decided once as it opens, so turning a tablet or changing the setting never swaps an open panel.
                    val side = sidePanelsOn()
                    val aside = remember(o) { side }
                    ThemedArea(o.area ?: ThemeArea.MENU) { if (aside) SidePanelOverlay(ui, o, scope) else SheetOverlay(ui, o, scope) }
                }
                OverlayKind.POPUP -> ThemedArea(ThemeArea.MENU, solid = true) { PopupOverlay(ui, o, scope) }
                OverlayKind.DIALOG -> Dialog(
                    onDismissRequest = { scope.close(null) },
                    properties = DialogProperties(usePlatformDefaultWidth = false),
                ) {
                    ThemedArea(ThemeArea.MENU, solid = true) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            // The dialog's window covers the screen, so taps beside the card land here.
                            if (o.tapOutside) Box(Modifier.fillMaxSize().pointerInput(o) { detectTapGestures { scope.close(null) } })
                            val pull = remember(o) { Animatable(0f) }
                            BackPull(!o.closing, pull, rememberCoroutineScope()) { scope.close(null) }
                            Box(Modifier.graphicsLayer { scaleX = 1f - 0.1f * pull.value; scaleY = scaleX }) { PopCard { o.content(scope) } }
                        }
                    }
                }
            }
        }
    }
}

/** Leaves this out of the drawing while [hidden]. It stays where it is and comes back within the same frame. */
internal fun Modifier.hiddenWhen(hidden: () -> Boolean) = graphicsLayer().drawWithContent { if (!hidden()) drawContent() }

/** On its way out it no longer answers, so a double tap on a line in it counts once. */
internal fun Modifier.deafOnceClosed(o: Overlay) = pointerInput(o) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            if (o.closing) e.changes.forEach { it.consume() }
        }
    }
}

private val GrowEasing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
private fun ScreenOverlay(ui: Ui, o: Overlay, scope: OverlayScope) {
    var back by remember { mutableFloatStateOf(0f) }
    var edgeLeft by remember { mutableStateOf(true) }
    PredictiveBackHandler(enabled = !o.closing && ui.overlays.lastOrNull() === o) { progress ->
        try {
            progress.collect { e ->
                back = e.progress
                edgeLeft = e.swipeEdge == androidx.activity.BackEventCompat.EDGE_LEFT
            }
            scope.close(null)
        } catch (c: CancellationException) {
            back = 0f
            throw c
        }
    }
    val enterAnim = when (o.enter) {
        Enter.SIDE -> slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 5 } + fadeIn(tween(200))
        Enter.TOP -> slideInVertically(tween(240, easing = FastOutSlowInEasing)) { -it / 12 } +
            scaleIn(tween(240), initialScale = 0.97f, transformOrigin = TransformOrigin(0.5f, 0f)) + fadeIn(tween(200))
        Enter.BOTTOM -> slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 12 } +
            scaleIn(tween(240), initialScale = 0.97f, transformOrigin = TransformOrigin(0.5f, 1f)) + fadeIn(tween(200))
        Enter.FADE -> fadeIn(tween(180))
        Enter.GROW -> androidx.compose.animation.EnterTransition.None
    }
    val exitAnim = when (o.enter) {
        Enter.SIDE -> slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(180))
        Enter.TOP -> slideOutVertically(tween(190)) { -it / 12 } + fadeOut(tween(170))
        Enter.BOTTOM -> slideOutVertically(tween(190)) { it / 12 } + fadeOut(tween(170))
        Enter.FADE -> fadeOut(tween(160))
        Enter.GROW -> androidx.compose.animation.ExitTransition.None
    }
    LaunchedEffect(o.visible.isIdle, o.visible.currentState) {
        if (o.visible.isIdle && !o.visible.currentState && o.closing) ui.remove(o)
    }
    val there = o.visible.isIdle && o.visible.currentState && back == 0f && !o.transparent
    androidx.compose.runtime.SideEffect { o.solid = there }
    AnimatedVisibility(visibleState = o.visible, modifier = Modifier.hiddenWhen { ui.hidden(o) }, enter = enterAnim, exit = exitAnim) {
        val ground = if (o.transparent) Modifier else if (o.area != null) Modifier.areaBackground(o.area) else Modifier.background(App.colors.surface)
        if (o.enter == Enter.GROW) {
            // The screen stays until this is back at 0.
            val far = transition.animateFloat(
                { if (targetState == androidx.compose.animation.EnterExitState.Visible) tween(340, easing = GrowEasing) else tween(260, easing = FastOutSlowInEasing) }, label = "grown",
            ) { if (it == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
            // Swiping back already takes it part of the way.
            val grown = remember { { (far.value * (1f - 0.35f * back)).coerceIn(0f, 1f) } }
            Box(Modifier.fillMaxSize().deafOnceClosed(o)) {
                Box(Modifier.matchParentSize().graphicsLayer { alpha = grown() }.then(ground))
                CompositionLocalProvider(LocalGrown provides grown) { o.content(scope) }
            }
        } else Box(
            Modifier
                .fillMaxSize()
                .deafOnceClosed(o)
                .graphicsLayer {
                    // Predictive back: the screen shrinks toward the edge you swipe from.
                    val s = 1f - 0.1f * back
                    scaleX = s
                    scaleY = s
                    translationX = (if (edgeLeft) 1 else -1) * size.width * 0.06f * back
                    shape = androidx.compose.foundation.shape.RoundedCornerShape((28 * back).coerceAtLeast(0f).let { androidx.compose.ui.unit.Dp(it) })
                    clip = back > 0f
                }
                .then(ground),
        ) { o.content(scope) }
    }
}

@Composable
private fun SheetOverlay(ui: Ui, o: Overlay, scope: OverlayScope) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = o.skipPartial)
    LaunchedEffect(o.closing) {
        if (o.closing) {
            runCatching { state.hide() }
            ui.remove(o)
        }
    }
    val area = o.area ?: ThemeArea.MENU
    val dark = App.colors.isDark
    val pull = remember(o) { Animatable(0f) }
    val run = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = { o.closing = true; ui.remove(o) },
        // A back swipe shrinks it a little, like the full screens.
        modifier = Modifier.graphicsLayer {
            scaleX = 1f - 0.1f * pull.value
            scaleY = scaleX
            transformOrigin = TransformOrigin(0.5f, 1f)
        },
        sheetState = state,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = App.colors.sheet,
        contentColor = MaterialTheme.colorScheme.onSurface,
        // The handle is drawn below, over the panel's own background.
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
        // Back is handled inside the sheet, so something open in it (like a zip file in
        // Downloads) can go back to the sheet first; back on the sheet itself closes it.
        properties = androidx.compose.material3.ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        // The sheet is its own window, so its navigation buttons need telling what's behind them.
        val view = androidx.compose.ui.platform.LocalView.current
        LaunchedEffect(dark) {
            (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
                androidx.core.view.WindowCompat.getInsetsController(w, view).isAppearanceLightNavigationBars = !dark
            }
        }
        BackPull(!o.closing, pull, run) { scope.close(null) }
        // The sheet is its own window, so Escape comes here and not to the browser.
        Box(Modifier.deafOnceClosed(o).onKeyEvent { e ->
            if (e.key != androidx.compose.ui.input.key.Key.Escape) return@onKeyEvent false
            if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyUp) scope.close(null)
            true
        }) {
            Box(Modifier.matchParentSize().areaBackground(area))
            Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp, bottom = 14.dp).size(36.dp, 5.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), CircleShape),
                )
                o.content(scope)
            }
        }
    }
}

/** Follows a back swipe with [pull], from 0 to 1, and springs back when it's called off. */
@Composable
private fun BackPull(enabled: Boolean, pull: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, run: CoroutineScope, onBack: () -> Unit) =
    PredictiveBackHandler(enabled) { progress ->
        try {
            progress.collect { e -> pull.snapTo(e.progress) }
            onBack()
        } catch (c: CancellationException) {
            run.launch { pull.animateTo(0f) }
            throw c
        }
    }

/** Dialogs grow in with a small spring instead of just appearing. */
@Composable
private fun PopCard(content: @Composable () -> Unit) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 520f)) }
    Box(
        Modifier.graphicsLayer {
            val v = shown.value
            alpha = (v * 1.6f).coerceIn(0f, 1f)
            scaleX = 0.88f + 0.12f * v
            scaleY = 0.88f + 0.12f * v
        },
    ) { content() }
}

/** Whether panels open as a pane on the right: on tablets, unless it's turned off. */
@Composable
fun sidePanelsOn(): Boolean = LocalApp.current.settings.sidePanels && isTablet()

internal val SideMin = 320.dp

/**
 * A panel as a rounded pane that slides in on the right, or the left. Drag its inner edge to
 * make it wider or narrower, and swipe it back out, go back or tap beside it to put it away.
 */
@Composable
private fun SidePanelOverlay(ui: Ui, o: Overlay, scope: OverlayScope) {
    val settings = LocalApp.current.settings
    // Which way is out: the right edge, or the left one.
    val out = if (o.fromLeft) -1f else 1f
    val density = LocalDensity.current
    val run = rememberCoroutineScope()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val shown = remember(o) { Animatable(0f) }
    val pull = remember(o) { Animatable(0f) }
    LaunchedEffect(o.closing) {
        if (o.closing) {
            shown.animateTo(0f, tween(210, easing = FastOutSlowInEasing))
            ui.remove(o)
        } else shown.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 360f))
    }
    PredictiveBackHandler(enabled = !o.closing && ui.overlays.lastOrNull() === o) { progress ->
        try {
            progress.collect { e -> pull.snapTo(with(density) { 72.dp.toPx() } * e.progress) }
            scope.close(null)
        } catch (c: CancellationException) {
            run.launch { pull.animateTo(0f) }
            throw c
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().deafOnceClosed(o)) {
        val most = (maxWidth * 0.7f).coerceAtLeast(SideMin)
        var width by remember { mutableStateOf(settings.sidePanelWidth.dp) }
        val wide = width.coerceIn(SideMin, most)
        var sizing by remember { mutableStateOf(false) }
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = shown.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = 0.26f))
                .pointerInput(o) { detectTapGestures { scope.close(null) } },
        )
        Row(
            Modifier.align(if (o.fromLeft) Alignment.CenterStart else Alignment.CenterEnd).fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(vertical = 8.dp)
                .width(wide + 28.dp)
                .graphicsLayer { translationX = out * ((1f - shown.value).coerceAtLeast(0f) * (size.width + 24.dp.toPx()) + pull.value) }
                .pointerInput(o) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (pull.value > size.width * 0.22f) scope.close(null)
                            else run.launch { pull.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 500f)) }
                        },
                        onDragCancel = { run.launch { pull.animateTo(0f) } },
                    ) { change, dx ->
                        change.consume()
                        run.launch { pull.snapTo((pull.value + dx * out).coerceAtLeast(0f)) }
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val grip by animateDpAsState(if (sizing) 72.dp else 44.dp, spring(dampingRatio = 0.6f, stiffness = 500f), label = "grip")
            @Composable
            fun Grip() {
                Box(
                    Modifier.width(20.dp).fillMaxHeight().resizeCursor(true)
                        .pointerInput(most) {
                            detectTapGestures(onDoubleTap = {
                                width = SIDE_PANEL_WIDTH.dp
                                settings.update { sidePanelWidth = SIDE_PANEL_WIDTH }
                            })
                        }
                        .pointerInput(most) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    sizing = true
                                    width = width.coerceIn(SideMin, most)
                                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                },
                                onDragEnd = { sizing = false; settings.update { sidePanelWidth = width.value.toInt() } },
                                onDragCancel = { sizing = false },
                            ) { change, dx ->
                                change.consume()
                                width = (width - (dx * out).toDp()).coerceIn(SideMin, most)
                            }
                        }
                        .semantics { contentDescription = "Drag to resize the panel" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(5.dp, grip.coerceAtLeast(0.dp)).background(Color.White.copy(alpha = if (sizing) 1f else 0.85f), CircleShape))
                }
            }
            if (o.fromLeft) Spacer(Modifier.width(8.dp)) else Grip()
            Surface(
                Modifier.weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(30.dp),
                color = App.colors.sheet,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 16.dp,
            ) {
                Box(Modifier.fillMaxSize().areaBackground(o.area ?: ThemeArea.MENU)) {
                    Column(Modifier.fillMaxSize().padding(top = 18.dp)) {
                        CompositionLocalProvider(LocalSidePanel provides true) { o.content(scope) }
                    }
                }
            }
            if (o.fromLeft) Grip() else Spacer(Modifier.width(8.dp))
        }
    }
}
