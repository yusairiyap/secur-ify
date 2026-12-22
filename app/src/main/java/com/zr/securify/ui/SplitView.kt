package com.zr.securify.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import kotlin.math.abs
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.Axis
import com.zr.securify.browser.LayoutNode
import com.zr.securify.browser.Layouts
import com.zr.securify.browser.PaneNode
import com.zr.securify.browser.SplitNode

/**
 * Draws a layout tree. Drag a divider to resize, double-tap it to make the
 * panes even again. With [live] off, an outline follows the finger and the
 * panes resize once, when it lets go (smoother with pages).
 */
@Composable
fun SplitView(node: LayoutNode, live: Boolean, tick: Int, gap: Dp = 10.dp, pane: @Composable (String) -> Unit) {
    when (node) {
        is PaneNode -> key(node.id) { Box(Modifier.fillMaxSize().paneMotion(node.id, tick)) { pane(node.id) } }
        is SplitNode -> SplitBox(node, live, tick, gap, pane)
    }
}

@Composable
private fun SplitBox(node: SplitNode, live: Boolean, tick: Int, gap: Dp, pane: @Composable (String) -> Unit) {
    val app = LocalApp.current
    val horizontal = node.axis == Axis.HORIZONTAL
    var dragIndex by remember { mutableStateOf(-1) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    // Where the finger is, which can be past the smallest size a pane can have, and where it started.
    val from = remember { doubleArrayOf(0.0) }
    var moved by remember { mutableFloatStateOf(0f) }
    var closing by remember { mutableFloatStateOf(0f) }
    val haptics = LocalHapticFeedback.current
    val gapPx = with(LocalDensity.current) { gap.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = with(LocalDensity.current) { if (horizontal) maxWidth.toPx() else maxHeight.toPx() }
        val extent = (full - gapPx * (node.children.size - 1)).coerceAtLeast(1f)
        val total = node.weights.sum()
        // Close to the far edge, but never so close that the finger can't get there.
        val closeAt = maxOf(0.05, (with(LocalDensity.current) { 36.dp.toPx() } / extent).toDouble())
        val content: @Composable ((Float) -> Modifier) -> Unit = { weighted ->
            node.children.forEachIndexed { i, child ->
                val w = (node.weights[i] / total).toFloat().coerceAtLeast(0.0001f)
                // Keyed by what's inside, so swapping two sides moves them instead of rebuilding both.
                key(if (child is PaneNode) "p:" + child.id else "s:" + System.identityHashCode(child)) {
                    Box(weighted(w)) { SplitView(child, live, tick, gap, pane) }
                }
                if (i < node.children.size - 1) {
                    Divider(
                        horizontal, gap,
                        onTap = { at -> app.showDividerMenu(node, i, at) },
                        onStart = {
                            PaneMotion.still = live
                            dragIndex = i
                            dragDelta = 0f
                            moved = 0f
                            closing = 0f
                            from[0] = node.weights[i] / node.weights.sum()
                        },
                        onDrag = { d ->
                            if (dragIndex == i) {
                                moved += d
                                val t = node.weights.sum()
                                val want = from[0] + moved / extent
                                if (live) app.model.resizeSplit(node, i, want - node.weights[i] / t)
                                else dragDelta = clampDelta(node, i, moved, extent)
                                val now = Layouts.closing(want, (node.weights[i] + node.weights[i + 1]) / t, closeAt).toFloat()
                                if (abs(now) == 1f != (abs(closing) == 1f)) {
                                    haptics.performHapticFeedback(if (abs(now) == 1f) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                                }
                                closing = now
                            }
                        },
                        onEnd = { let ->
                            PaneMotion.still = false
                            if (dragIndex == i) {
                                val shut = if (let && abs(closing) == 1f) node.children[if (closing < 0) i else i + 1].panes else emptyList()
                                if (shut.isNotEmpty()) shut.forEach { app.model.closePane(it) }
                                else if (!live) app.model.resizeSplit(node, i, (dragDelta / extent).toDouble())
                                dragIndex = -1
                                dragDelta = 0f
                                closing = 0f
                            }
                        },
                        onReset = { app.model.evenSplit(node) },
                    )
                }
            }
        }
        if (horizontal) Row(Modifier.fillMaxSize()) { content { Modifier.fillMaxHeight().weight(it) } }
        else Column(Modifier.fillMaxSize()) { content { Modifier.fillMaxWidth().weight(it) } }
        if (dragIndex >= 0 && !live) {
            val color = MaterialTheme.colorScheme.primary
            val weights = node.weights.toList()
            Canvas(Modifier.fillMaxSize()) {
                val cross = if (horizontal) size.height else size.width
                val t = weights.sum()
                fun startOf(i: Int): Float {
                    var pos = 0f
                    for (j in 0 until i) pos += (weights[j] / t * extent).toFloat() + gapPx
                    return pos
                }
                val start = startOf(dragIndex)
                val end = startOf(dragIndex + 1) + (weights[dragIndex + 1] / t * extent).toFloat()
                val split = start + (weights[dragIndex] / t * extent).toFloat() + dragDelta
                fun span(a: Float, b: Float) = if (horizontal) Rect(a, 0f, b, cross) else Rect(0f, a, cross, b)
                for (r in listOf(span(start, split), span(split + gapPx, end))) {
                    val d = r.deflate(2f)
                    drawRoundRect(color.copy(alpha = 0.10f), d.topLeft, d.size, CornerRadius(10.dp.toPx()))
                    drawRoundRect(color, d.topLeft, d.size, CornerRadius(10.dp.toPx()), style = Stroke(2.5.dp.toPx()))
                }
                val mid = split + gapPx / 2
                val bar = if (horizontal) Rect(mid - 3.dp.toPx(), cross / 2 - 32.dp.toPx(), mid + 3.dp.toPx(), cross / 2 + 32.dp.toPx())
                else Rect(cross / 2 - 32.dp.toPx(), mid - 3.dp.toPx(), cross / 2 + 32.dp.toPx(), mid + 3.dp.toPx())
                drawRoundRect(color, bar.topLeft, Size(bar.width, bar.height), CornerRadius(4.dp.toPx()))
            }
        }
        if (dragIndex in 0 until node.children.size - 1 && closing != 0f) {
            val i = dragIndex
            var a = 0f
            for (j in 0 until i) a += (node.weights[j] / total * extent).toFloat() + gapPx
            val split = a + (node.weights[i] / total * extent).toFloat() + dragDelta
            val b = a + ((node.weights[i] + node.weights[i + 1]) / total * extent).toFloat() + gapPx
            val (start, end) = if (closing < 0) a to split else split + gapPx to b
            with(LocalDensity.current) {
                val at = start.toDp()
                val long = (end - start).coerceAtLeast(0f).toDp()
                CloseSign(
                    abs(closing), node.children[if (closing < 0) i else i + 1].panes.size,
                    if (horizontal) Modifier.offset(x = at).width(long).fillMaxHeight() else Modifier.offset(y = at).height(long).fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Covers a pane that's being dragged shut. It comes in as the divider nears the edge ([near], 0 to 1);
 * at 1 it fills with colour, and letting go closes the pane, or all [count] of them on that side.
 */
@Composable
private fun CloseSign(near: Float, count: Int, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val ready = near >= 1f
    val back by animateColorAsState(if (ready) cs.error else cs.surfaceContainerHighest, tween(160), label = "closeBack")
    val ink by animateColorAsState(if (ready) cs.onError else cs.onSurfaceVariant, tween(160), label = "closeInk")
    val pop by animateFloatAsState(if (ready) 1.25f else 1f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "closePop")
    Box(
        modifier.graphicsLayer { alpha = (near * 1.4f).coerceAtMost(1f); shape = RoundedCornerShape(16.dp); clip = true }
            .background(back.copy(alpha = 0.92f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.graphicsLayer { val k = (0.5f + 0.5f * near) * pop; scaleX = k; scaleY = k },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.Close, if (count > 1) "Let go to close $count panes" else "Let go to close this pane", Modifier.size(28.dp), tint = ink)
            if (count > 1) androidx.compose.material3.Text("$count", style = MaterialTheme.typography.labelLarge, color = ink)
        }
    }
}

/** Keeps the outline within the sizes [Layouts.resize] allows (12% at least). */
private fun clampDelta(node: SplitNode, i: Int, delta: Float, extent: Float): Float {
    val total = node.weights.sum()
    val a = node.weights[i] / total
    val b = node.weights[i + 1] / total
    val na = (a + delta / extent).coerceIn(0.12, maxOf(0.12, a + b - 0.12))
    return ((na - a) * extent).toFloat()
}

@Composable
private fun Divider(horizontal: Boolean, size: Dp, onTap: (Offset) -> Unit, onStart: () -> Unit, onDrag: (Float) -> Unit, onEnd: (Boolean) -> Unit, onReset: () -> Unit) {
    // The gestures outlive a resize or a turn of the screen, so they always use the latest of these.
    val tap by rememberUpdatedState(onTap)
    val begin by rememberUpdatedState(onStart)
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    val reset by rememberUpdatedState(onReset)
    var active by remember { mutableStateOf(false) }
    var touching by remember { mutableStateOf(false) }
    val origin = remember { floatArrayOf(0f, 0f) }
    val haptics = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    // The handle grows as soon as a finger lands on it, so you can see you've got it.
    val big = active || touching
    val bounce = androidx.compose.animation.core.spring<Dp>(dampingRatio = 0.55f, stiffness = 500f)
    val thin by animateDpAsState(if (big) 7.dp else 4.dp, bounce, label = "thin")
    val long by animateDpAsState(if (big) 64.dp else 36.dp, bounce, label = "long")
    val glow by androidx.compose.animation.core.animateFloatAsState(if (big) 1f else 0f, androidx.compose.animation.core.tween(160), label = "glow")
    val color by androidx.compose.animation.animateColorAsState(if (big) cs.primary else cs.outlineVariant, androidx.compose.animation.core.tween(160), label = "color")
    // The bar itself stays thin, but it takes touches across a wider strip, over the edges
    // of the panes beside it, so it's easy to hit.
    Box(
        (if (horizontal) Modifier.width(size).fillMaxHeight() else Modifier.height(size).fillMaxWidth()).zIndex(1f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            (if (horizontal) Modifier.requiredWidth(TOUCH).fillMaxHeight() else Modifier.requiredHeight(TOUCH).fillMaxWidth()).resizeCursor(horizontal)
                .onGloballyPositioned { c -> c.positionInRoot().let { origin[0] = it.x; origin[1] = it.y } }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        touching = true
                        do {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                        } while (e.changes.any { it.pressed })
                        touching = false
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { at ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            tap(Offset(origin[0], origin[1]) + at)
                        },
                        onDoubleTap = { reset() },
                    )
                }
                .pointerInput(horizontal) {
                    detectDragGestures(
                        onDragStart = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            active = true
                            begin()
                        },
                        onDragEnd = { active = false; end(true) },
                        onDragCancel = { active = false; end(false) },
                        onDrag = { change, amount ->
                            change.consume()
                            drag(if (horizontal) amount.x else amount.y)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            // A soft halo behind the handle while it's held.
            Box(
                Modifier
                    .size(if (horizontal) 22.dp else long + 20.dp, if (horizontal) long + 20.dp else 22.dp)
                    .graphicsLayer { alpha = glow; scaleX = 0.8f + 0.2f * glow; scaleY = 0.8f + 0.2f * glow }
                    .background(cs.primary.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
            )
            Box(
                Modifier
                    .size(if (horizontal) thin else long, if (horizontal) long else thin)
                    .background(color, RoundedCornerShape(4.dp)),
            )
        }
    }
}

/** How wide a strip a divider takes touches across. */
private val TOUCH = 32.dp


/**
 * Where each pane was last put, so a pane that moves when the layout changes
 * (a swap, a new pane, a closed one) glides there from where it was. Only a
 * change to the layout itself animates: the keyboard or a rotation doesn't.
 */
object PaneMotion {
    internal val last = HashMap<String, Rect>()
    internal var tick = -1
    internal var armedAt = 0L

    /** True for a moment after the layout changed, so that change animates. */
    internal val armed get() = android.os.SystemClock.uptimeMillis() - armedAt < 600
    internal var root = IntSize.Zero
    internal var started = false

    /** True while a divider is dragged with live resizing, so the panes follow the finger. */
    var still = false
}

@Composable
private fun Modifier.paneMotion(id: String, tick: Int): Modifier {
    val scope = rememberCoroutineScope()
    val dx = remember { Animatable(0f) }
    val dy = remember { Animatable(0f) }
    val sx = remember { Animatable(1f) }
    val sy = remember { Animatable(1f) }
    val fade = remember { Animatable(1f) }
    if (tick != PaneMotion.tick) {
        if (PaneMotion.tick != -1) PaneMotion.armedAt = android.os.SystemClock.uptimeMillis()
        PaneMotion.tick = tick
    }
    return this
        .onPlaced { c ->
            val pos = c.positionInRoot()
            val r = Rect(pos, Size(c.size.width.toFloat(), c.size.height.toFloat()))
            if (r.width <= 0f || r.height <= 0f) return@onPlaced
            val rootSize = c.findRootCoordinates().size
            val prev = PaneMotion.last[id]
            PaneMotion.last[id] = r
            if (!PaneMotion.started) {
                scope.launch {
                    androidx.compose.runtime.withFrameNanos { }
                    PaneMotion.started = true
                    PaneMotion.root = rootSize
                }
                return@onPlaced
            }
            val rotated = PaneMotion.root != rootSize
            PaneMotion.root = rootSize
            if (rotated || PaneMotion.still || !PaneMotion.armed) return@onPlaced
            if (prev == null) {
                // A new pane grows in from the middle of its place.
                scope.launch {
                    fade.snapTo(0f); sx.snapTo(0.9f); sy.snapTo(0.9f)
                    dx.snapTo(r.width * 0.05f); dy.snapTo(r.height * 0.05f)
                    val spec = spring<Float>(dampingRatio = 0.85f, stiffness = 380f)
                    launch { fade.animateTo(1f, tween(220)) }
                    launch { sx.animateTo(1f, spec) }
                    launch { sy.animateTo(1f, spec) }
                    launch { dx.animateTo(0f, spec) }
                    launch { dy.animateTo(0f, spec) }
                }
                return@onPlaced
            }
            if (prev == r) return@onPlaced
            // Where it shows right now, including a glide that's still going.
            val seenLeft = prev.left + dx.value
            val seenTop = prev.top + dy.value
            val seenW = prev.width * sx.value
            val seenH = prev.height * sy.value
            scope.launch {
                dx.snapTo(seenLeft - r.left); dy.snapTo(seenTop - r.top)
                sx.snapTo(seenW / r.width); sy.snapTo(seenH / r.height)
                fade.snapTo(1f)
                val spec = tween<Float>(320, easing = FastOutSlowInEasing)
                launch { dx.animateTo(0f, spec) }
                launch { dy.animateTo(0f, spec) }
                launch { sx.animateTo(1f, spec) }
                launch { sy.animateTo(1f, spec) }
            }
        }
        .graphicsLayer {
            transformOrigin = TransformOrigin(0f, 0f)
            translationX = dx.value
            translationY = dy.value
            scaleX = sx.value
            scaleY = sy.value
            alpha = fade.value
        }
}

/** A pane that just closed: a picture of it, shrinking and fading where it was. */
class PaneGhost(val key: String, val rect: Rect, val shot: androidx.compose.ui.graphics.ImageBitmap?)

/** Draws [AppState.ghosts] over the panes. Put it over the pane area, filling it. */
@Composable
fun PaneGhostLayer() {
    val app = LocalApp.current
    val origin = remember { floatArrayOf(0f, 0f) }
    val density = LocalDensity.current
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().onGloballyPositioned { c -> c.positionInRoot().let { origin[0] = it.x; origin[1] = it.y } }) {
        for (g in app.ghosts) key(g.key) {
            val t = remember { Animatable(0f) }
            androidx.compose.runtime.LaunchedEffect(Unit) { t.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
            with(density) {
                Box(
                    Modifier
                        .offset((g.rect.left - origin[0]).toDp(), (g.rect.top - origin[1]).toDp())
                        .size(g.rect.width.toDp(), g.rect.height.toDp())
                        .graphicsLayer {
                            val k = 1f - 0.12f * t.value
                            scaleX = k
                            scaleY = k
                            alpha = 1f - t.value
                            shape = RoundedCornerShape(24.dp)
                            clip = true
                        }
                        .background(cs.surfaceContainer),
                ) {
                    g.shot?.let {
                        androidx.compose.foundation.Image(
                            it, null,
                            Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                            contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                        )
                    }
                }
            }
        }
    }
}

/** Tap a divider: swap the sides, turn the split, even it out or close a side. */
/** Bookmarks the page showing in every pane, skipping ones already bookmarked. */
fun AppState.bookmarkOpenPages() {
    val pages = model.panes.map { model.tabInPane(it) }
        .filter { !it.showHome && (it.url.startsWith("http://") || it.url.startsWith("https://")) }
        .distinctBy { it.url }
    val fresh = pages.filter { !library.isBookmarked(it.url) }
    fresh.forEach { library.toggleBookmark(it.title.ifEmpty { it.url }, it.url) }
    ui.toast(
        when {
            pages.isEmpty() -> "No pages open to bookmark"
            fresh.isEmpty() -> "Already bookmarked"
            fresh.size == pages.size -> if (fresh.size == 1) "Bookmarked 1 page" else "Bookmarked ${fresh.size} pages"
            else -> "Bookmarked ${fresh.size} of ${pages.size} pages"
        },
    )
}

fun AppState.showDividerMenu(node: SplitNode, i: Int, at: Offset) {
    val horizontal = node.axis == Axis.HORIZONTAL
    val first = if (horizontal) "left" else "top"
    val second = if (horizontal) "right" else "bottom"
    ui.launch {
        val pick = ui.popup<String>(at) {
            FloatingCard(width = 280.dp) {
                FloatingHeader("Panes", if (horizontal) "Side by side" else "Top and bottom")
                FloatingDivider()
                FloatingRow(
                    if (horizontal) Icons.Rounded.SwapHoriz else Icons.Rounded.SwapVert,
                    "Swap $first and $second",
                ) { close("swap") }
                FloatingRow(
                    Icons.Rounded.Rotate90DegreesCw,
                    if (horizontal) "Put them top and bottom" else "Put them side by side",
                ) { close("flip") }
                FloatingRow(Icons.Rounded.DragHandle, "Make them even", "Or double tap the bar") { close("even") }
                FloatingRow(Icons.Rounded.BookmarkAdd, "Bookmark all open pages", "The page showing in each pane") { close("bookmarkAll") }
                val canClose = node.children[i] is PaneNode || node.children[i + 1] is PaneNode
                if (canClose) FloatingDivider()
                if (node.children[i] is PaneNode) {
                    FloatingRow(Icons.Rounded.Close, "Close the $first pane") { close("closeFirst") }
                }
                if (node.children[i + 1] is PaneNode) {
                    FloatingRow(Icons.Rounded.Close, "Close the $second pane") { close("closeSecond") }
                }
            }
        }
        when (pick) {
            "swap" -> model.swapSplit(node, i)
            "flip" -> model.flipSplit(node)
            "even" -> model.evenSplit(node)
            "bookmarkAll" -> bookmarkOpenPages()
            "closeFirst" -> (node.children.getOrNull(i) as? PaneNode)?.let { model.closePane(it.id) }
            "closeSecond" -> (node.children.getOrNull(i + 1) as? PaneNode)?.let { model.closePane(it.id) }
        }
    }
}
