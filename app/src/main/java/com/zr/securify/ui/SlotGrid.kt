package com.zr.securify.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A grid of equal cells where every tile is placed by its number in the list, not by
 * where the layout last put it. The finger is mapped straight to a cell, so a held tile
 * always goes where it's dropped, and the others slide aside as soon as the finger
 * reaches their cell, even in the gap between two icons.
 */
class SlotGridState {
    var held by mutableStateOf<String?>(null)
        internal set
    var finger by mutableStateOf(Offset.Zero)
        internal set
    internal var grab = Offset.Zero
    var cellW = 0
        internal set
    var cellH = 0
        internal set
    internal var cols = 1
    internal var count = 0
    internal var clamp = true
    internal val pos = HashMap<String, Animatable<Offset, AnimationVector2D>>()
    internal var lifts = 0
    internal var moves = 0
    internal var startNote = ""

    fun slotOf(i: Int) = Offset((i % cols * cellW).toFloat(), (i / cols * cellH).toFloat())

    /** The cell under [p], or the nearest one when the finger is past the edge. */
    fun indexAt(p: Offset): Int {
        if (cellW <= 0 || cellH <= 0 || count == 0) return -1
        if (!clamp) {
            // Only while the finger is over the grid itself.
            val rows = (count + cols - 1) / cols
            if (p.x < 0 || p.y < 0 || p.x >= cols * cellW || p.y >= rows * cellH) return -1
        }
        val c = (p.x / cellW).toInt().coerceIn(0, cols - 1)
        val r = (p.y / cellH).toInt().coerceIn(0, (count - 1) / cols)
        return (r * cols + c).coerceIn(0, count - 1)
    }

    /** The cell the finger is really on, or -1 outside the grid. */
    fun hitAt(p: Offset): Int {
        if (cellW <= 0 || cellH <= 0) return -1
        if (p.x < 0 || p.y < 0 || p.x >= cols * cellW) return -1
        val i = (p.y / cellH).toInt() * cols + (p.x / cellW).toInt()
        return if (i in 0 until count) i else -1
    }
}

/**
 * [ids] in their order. [onMove] changes the order (from, to). [onLift] and [onDrop]
 * tell the caller a tile was picked up or let go; [onDrop] returns false to keep the
 * tile from gliding back (for example when it was dropped on the hide strip).
 */
@Composable
fun SlotGrid(
    state: SlotGridState,
    ids: List<String>,
    cols: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    clampOutside: Boolean = true,
    canLift: (String) -> Boolean = { true },
    onLift: (String, Offset) -> Unit = { _, _ -> },
    onMove: (from: Int, to: Int) -> Unit,
    onFinger: (Offset) -> Unit = {},
    onDrop: (String) -> Boolean = { true },
    tile: @Composable (id: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val order by rememberUpdatedState(ids)
    val move by rememberUpdatedState(onMove)
    val lift by rememberUpdatedState(onLift)
    val finger by rememberUpdatedState(onFinger)
    val drop by rememberUpdatedState(onDrop)
    val liftable by rememberUpdatedState(canLift)
    state.clamp = clampOutside
    // Composed in a fixed order, so moving a tile never rebuilds it. Only where it's placed changes.
    val stable = remember(ids.toSet()) { ids.sorted() }

    fun letGo() {
        val id = state.held ?: return
        val keep = drop(id)
        val a = state.pos[id]
        val at = state.finger - state.grab
        scope.launch {
            if (keep) a?.snapTo(at)
            state.held = null
        }
    }

    Layout(
        content = { stable.forEach { id -> key(id) { tile(id) } } },
        modifier = modifier.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectDragGesturesAfterLongPress(
                onDragStart = { p ->
                    val i = state.hitAt(p)
                    val id = order.getOrNull(i) ?: return@detectDragGesturesAfterLongPress
                    if (!liftable(id)) return@detectDragGesturesAfterLongPress
                    state.grab = p - state.slotOf(i)
                    state.finger = p
                    state.held = id
                    state.lifts++
                    state.moves = 0
                    state.startNote = "lift ${id.takeLast(12)} at cell $i of ${order.size}, ${state.cols} across"
                    lift(id, p)
                    finger(p)
                },
                onDrag = { change, _ ->
                    val id = state.held ?: return@detectDragGesturesAfterLongPress
                    change.consume()
                    state.finger = change.position
                    finger(change.position)
                    val from = order.indexOf(id)
                    val to = state.indexAt(change.position)
                    if (from >= 0 && to >= 0 && from != to) {
                        state.moves++
                        move(from, to)
                    }
                },
                onDragEnd = { letGo() },
                onDragCancel = { letGo() },
            )
        },
    ) { measurables, constraints ->
        val n = cols.coerceAtLeast(1)
        val w = if (constraints.hasBoundedWidth) constraints.maxWidth / n else 0
        val placeables = measurables.map { it.measure(Constraints(minWidth = w, maxWidth = w)) }
        val h = placeables.maxOfOrNull { it.height } ?: 0
        val list = order
        state.cellW = w
        state.cellH = h
        state.cols = n
        state.count = list.size
        val rows = (list.size + n - 1) / n
        layout(w * n, h * rows) {
            stable.forEachIndexed { k, id ->
                val idx = list.indexOf(id)
                if (idx < 0) return@forEachIndexed
                val target = state.slotOf(idx)
                val a = state.pos.getOrPut(id) { Animatable(target, Offset.VectorConverter) }
                val held = state.held == id
                val p = if (held) state.finger - state.grab else {
                    if (a.targetValue != target) scope.launch { a.animateTo(target, spring(dampingRatio = 0.82f, stiffness = 520f)) }
                    a.value
                }
                placeables[k].place(IntOffset(p.x.roundToInt(), p.y.roundToInt()), zIndex = if (held) 2f else if (a.isRunning) 1f else 0f)
            }
        }
    }
}
