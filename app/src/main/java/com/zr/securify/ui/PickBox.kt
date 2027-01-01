package com.zr.securify.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The box a mouse draws from an empty spot in a grid, and the tiles it touches. It starts at a place in the
 * list, not on the screen, so it grows as the list scrolls under it, and keeps tiles that scroll out of view.
 */
@Stable
internal class PickBox {
    /** As it's drawn, or null when there's none. */
    var shown by mutableStateOf<Rect?>(null)
        private set
    var inside: Set<String> = emptySet()
        private set
    internal var grid: LayoutCoordinates? = null
    private val tiles = HashMap<String, LayoutCoordinates>()
    /** Where tiles were last, as if the list hadn't moved since the box began. */
    private val seen = HashMap<String, Rect>()
    private var from = Offset.Zero
    private var moved = 0f
    private var tops = emptyMap<Any, Int>()

    fun place(id: String, at: LayoutCoordinates) { tiles[id] = at }

    fun begin(at: Offset, state: LazyGridState) {
        from = at; moved = 0f; seen.clear(); inside = emptySet()
        tops = state.layoutInfo.visibleItemsInfo.associate { it.key to it.offset.y }
    }

    /** Follows the mouse, and whatever moved the list since the last time. */
    fun follow(to: Offset, state: LazyGridState) {
        val room = grid?.takeIf { it.isAttached } ?: return
        val now = state.layoutInfo.visibleItemsInfo.associate { it.key to it.offset.y }
        // By what's nearest to where the box began: something further off may have changed its size.
        now.entries.filter { it.key in tops }.minByOrNull { abs(it.value - from.y - moved) }?.let { moved += it.value - tops.getValue(it.key) }
        tops = now
        tiles.values.removeAll { !it.isAttached }
        for ((id, tile) in tiles) seen[id] = room.localBoundingBoxOf(tile, clipBounds = false).translate(0f, -moved)
        val x = to.x.coerceIn(0f, room.size.width.toFloat())
        val y = to.y.coerceIn(0f, room.size.height.toFloat())
        val start = from.y + moved
        val box = Rect(minOf(from.x, x), minOf(start, y), maxOf(from.x, x), maxOf(start, y))
        shown = box
        val still = box.translate(0f, -moved)
        inside = seen.filterValues { it.overlaps(still) }.keys.toSet()
    }

    fun end() { shown = null; seen.clear(); tops = emptyMap() }
}

/**
 * Lets a mouse draw [box] from an empty spot. Tiles, told about with [PickBox.place], buttons and headings take
 * their own clicks, so it never starts on one. Near the top or bottom edge the list scrolls along. [onPick] gets
 * all that's in the box each time that changes.
 */
@Composable
internal fun Modifier.pickBox(box: PickBox, state: LazyGridState, onStart: () -> Unit, onPick: (Set<String>) -> Unit): Modifier {
    val begin by rememberUpdatedState(onStart)
    val pick by rememberUpdatedState(onPick)
    val color = MaterialTheme.colorScheme.primary
    return onGloballyPositioned { box.grid = it }
        .pointerInput(box, state) {
            coroutineScope {
                val scope = this
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                    var at = down.position
                    do {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                        if (!c.pressed || c.isConsumed) return@awaitEachGesture
                        at = c.position
                    } while ((at - down.position).getDistance() < 6.dp.toPx())
                    begin()
                    box.begin(down.position, state)
                    fun look() { val before = box.inside; box.follow(at, state); if (box.inside != before) pick(box.inside) }
                    look()
                    val edge = minOf(40.dp.toPx(), size.height / 6f)
                    val fast = 900.dp.toPx()
                    val follow = scope.launch {
                        var last = withFrameNanos { it }
                        while (true) {
                            val now = withFrameNanos { it }
                            // Only towards the edge the mouse is going to, not the one it began beside.
                            val over = if (at.y < edge && at.y < down.position.y) at.y - edge else if (at.y > size.height - edge && at.y > down.position.y) at.y - (size.height - edge) else 0f
                            if (over != 0f) state.dispatchRawDelta((over / edge).coerceIn(-2f, 2f) * fast * (now - last).coerceAtMost(50_000_000L) / 1_000_000_000f)
                            last = now
                            look()
                        }
                    }
                    try {
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            c.consume()
                            if (!c.pressed) break
                            at = c.position
                        }
                        look()
                    } finally {
                        follow.cancel()
                        box.end()
                    }
                }
            }
        }
        .drawWithContent {
            drawContent()
            val r = box.shown ?: return@drawWithContent
            clipRect {
                val round = CornerRadius(4.dp.toPx())
                drawRoundRect(color.copy(alpha = 0.16f), r.topLeft, r.size, round)
                drawRoundRect(color, r.topLeft, r.size, round, style = Stroke(1.5.dp.toPx()))
            }
        }
}
