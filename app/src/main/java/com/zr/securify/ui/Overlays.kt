package com.zr.securify.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.ui.graphics.TransformOrigin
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

/** How a full screen slides in: from the side (pages), or from the top or bottom (the tab overview). */
enum class Enter { SIDE, TOP, BOTTOM, FADE }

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
) {
    internal val result = CompletableDeferred<Any?>()
    internal var value: Any? = null
    var closing by mutableStateOf(false)
        internal set
    internal val visible = MutableTransitionState(false).apply { targetState = true }
}

/** What a screen, sheet or dialog can do to itself. */
@Stable
class OverlayScope(private val ui: Ui, private val overlay: Overlay) {
    /** Closes it, answering whoever opened it with [value]. */
    fun close(value: Any? = null) = ui.close(overlay, value)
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
        content: @Composable OverlayScope.() -> Unit,
    ): T? {
        val o = Overlay(kind, enter, skipPartial, transparent, content)
        overlays.add(o)
        @Suppress("UNCHECKED_CAST")
        return o.result.await() as T?
    }

    suspend fun <T> screen(enter: Enter = Enter.SIDE, transparent: Boolean = false, content: @Composable OverlayScope.() -> Unit): T? =
        open(OverlayKind.SCREEN, enter, transparent = transparent, content = content)

    suspend fun <T> sheet(skipPartial: Boolean = true, content: @Composable OverlayScope.() -> Unit): T? =
        open(OverlayKind.SHEET, skipPartial = skipPartial, content = content)

    suspend fun <T> dialog(content: @Composable OverlayScope.() -> Unit): T? =
        open(OverlayKind.DIALOG, content = content)

    /** A small floating menu that opens at [at] (window pixels) and closes when you tap outside it. */
    suspend fun <T> popup(at: androidx.compose.ui.geometry.Offset, content: @Composable OverlayScope.() -> Unit): T? {
        val o = Overlay(OverlayKind.POPUP, Enter.FADE, true, true, content, at)
        overlays.add(o)
        @Suppress("UNCHECKED_CAST")
        return o.result.await() as T?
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
    ) {
        if (text.isBlank()) return
        noticeJob?.cancel()
        val same = notice?.takeIf { download != null && it.download == download && it.text == text }
        // The same download message again just stays up longer, so it doesn't flicker.
        val n = same ?: Notice(text, icon, actions, download, tone)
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
) {
    val key = System.nanoTime()
}

val LocalUi = staticCompositionLocalOf<Ui> { error("No Ui") }

/** Draws every open screen, sheet and dialog, oldest at the bottom. */
@Composable
fun OverlayHost(ui: Ui) {
    for (o in ui.overlays) {
        key(o) {
            val scope = remember(o) { OverlayScope(ui, o) }
            when (o.kind) {
                OverlayKind.SCREEN -> ScreenOverlay(ui, o, scope)
                OverlayKind.SHEET -> SheetOverlay(ui, o, scope)
                OverlayKind.POPUP -> PopupOverlay(ui, o, scope)
                OverlayKind.DIALOG -> Dialog(
                    onDismissRequest = { scope.close(null) },
                    properties = DialogProperties(usePlatformDefaultWidth = false),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { o.content(scope) }
                }
            }
        }
    }
}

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
    }
    val exitAnim = when (o.enter) {
        Enter.SIDE -> slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(180))
        Enter.TOP -> slideOutVertically(tween(190)) { -it / 12 } + fadeOut(tween(170))
        Enter.BOTTOM -> slideOutVertically(tween(190)) { it / 12 } + fadeOut(tween(170))
        Enter.FADE -> fadeOut(tween(160))
    }
    LaunchedEffect(o.visible.isIdle, o.visible.currentState) {
        if (o.visible.isIdle && !o.visible.currentState && o.closing) ui.remove(o)
    }
    AnimatedVisibility(visibleState = o.visible, enter = enterAnim, exit = exitAnim) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Predictive back: the screen shrinks toward the edge you swipe from.
                    val s = 1f - 0.1f * back
                    scaleX = s
                    scaleY = s
                    translationX = (if (edgeLeft) 1 else -1) * size.width * 0.06f * back
                    shape = androidx.compose.foundation.shape.RoundedCornerShape((28 * back).coerceAtLeast(0f).let { androidx.compose.ui.unit.Dp(it) })
                    clip = back > 0f
                }
                .then(if (o.transparent) Modifier else Modifier.background(App.colors.surface)),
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
    ModalBottomSheet(
        onDismissRequest = { o.closing = true; ui.remove(o) },
        sheetState = state,
        containerColor = App.colors.sheet,
        contentColor = MaterialTheme.colorScheme.onSurface,
        // Back is handled inside the sheet, so something open in it (like a zip file in
        // Downloads) can go back to the sheet first; back on the sheet itself closes it.
        properties = androidx.compose.material3.ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        androidx.activity.compose.BackHandler(enabled = !o.closing) { scope.close(null) }
        o.content(scope)
    }
}
