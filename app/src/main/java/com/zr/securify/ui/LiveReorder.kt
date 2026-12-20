package com.zr.securify.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.round
import androidx.compose.foundation.layout.offset
import kotlinx.coroutines.launch

/**
 * Drag to reorder where the order changes while you drag, the way phone home
 * screens do it. When the finger moves onto another tile, the held tile takes
 * that tile's place straight away and the others slide over. What you see is
 * already saved, so letting go (or anything else that ends the drag) can't
 * put it back somewhere else.
 */
class LiveReorder {
    var dragging by mutableStateOf<String?>(null)
        private set
    /** The finger, in the grid's own coordinates. */
    var pointer by mutableStateOf(Offset.Zero)
        private set
    /** True while the dropped tile glides into its place. */
    var landing by mutableStateOf(false)
        private set
    /** The tile gliding into its place after a drop. */
    var landingId by mutableStateOf<String?>(null)
        private set
    private val land = Animatable(Offset.Zero, Offset.VectorConverter)

    /** Each tile's layout, from a modifier placed before any offset or scale. */
    val coords = HashMap<String, LayoutCoordinates>()
    /** The grid the tiles sit in. Places are measured from it, so a moving sheet or page doesn't matter. */
    var container: LayoutCoordinates? = null

    /**
     * The places in the grid, by position, noted when the tile is lifted. The
     * places don't move while you drag (the same number of tiles fill them),
     * so the place under the finger never depends on a layout catching up.
     */
    private var slots: List<Rect> = emptyList()

    /** The finger's place on the tile, from its centre. */
    var grab = Offset.Zero
        private set
    /** True once the held tile has changed places in this drag. */
    var moved = false
        private set

    val busy get() = dragging != null

    // A record of this drag for Diagnostics.
    private var moves = 0
    private var overNone = 0
    private var swaps = 0
    private var startNote = ""

    /** A tile's place in the grid's coordinates, as laid out now. */
    fun rectOf(id: String): Rect? {
        val c = container?.takeIf { it.isAttached } ?: return null
        val t = coords[id]?.takeIf { it.isAttached } ?: return null
        return c.localBoundingBoxOf(t, clipBounds = false)
    }

    fun isLifted(id: String) = dragging == id || landingId == id

    /** Lifts [id] from [ids] (the order shown), with the finger at [at] in the grid's coordinates. */
    fun start(id: String, ids: List<String>, at: Offset): Boolean {
        if (landing) return false
        val s = ids.map { rectOf(it) ?: return false }
        val r = rectOf(id) ?: return false
        slots = s
        grab = at - r.center
        pointer = at
        moved = false
        moves = 0; overNone = 0; swaps = 0
        startNote = "lift ${id.takeLast(12)} at ${at.short()} tile ${r.short()} of ${s.size}"
        dragging = id
        return true
    }

    /**
     * The finger moved to [p] (grid coordinates). When it's over another place,
     * [swap] moves the held tile there at once. Returns true when it did.
     */
    fun move(p: Offset, ids: List<String>, swap: (from: Int, to: Int) -> Unit): Boolean {
        val d = dragging ?: return false
        if (landing) return false
        pointer = p
        moves++
        // The place under the finger, or in a gap between icons the nearest one, so the
        // others make room as soon as the finger heads there. Places don't move during
        // a drag, so this can't flip back and forth.
        var to = slots.indexOfFirst { r -> r.contains(p) }
        if (to < 0) {
            val near = slots.indices.minByOrNull { (slots[it].center - p).getDistance() } ?: -1
            if (near >= 0) {
                val r = slots[near]
                if ((r.center - p).getDistance() < maxOf(r.width, r.height) * 0.9f) to = near
            }
        }
        if (to < 0) { overNone++; return false }
        val from = ids.indexOf(d)
        if (from < 0 || to >= ids.size || from == to) return false
        swap(from, to)
        swaps++
        moved = true
        return true
    }

    /** How far the held tile is drawn from its own place, so it stays under the finger. */
    fun heldOffset(id: String): Offset {
        if (landing && landingId == id) return land.value
        val r = rectOf(id) ?: return Offset.Zero
        return pointer - grab - r.center
    }

    /** Where the held tile's centre is drawn right now, on screen. */
    fun heldCentre(): Offset? {
        val id = dragging ?: landingId ?: return null
        val c = container?.takeIf { it.isAttached } ?: return null
        val r = rectOf(id) ?: return null
        return c.localToRoot(r.center + heldOffset(id))
    }

    /** Writes this drag's record to Diagnostics. */
    fun record(how: String, order: List<String>) {
        com.zr.securify.Diag.drag(
            "$how: $swaps swaps from $moves moves",
            "$startNote | over no place $overNone | finger ${pointer.short()} | order ${order.joinToString(" ") { it.takeLast(10) }}",
        )
    }

    /** Lets go: the held tile glides from the finger into its place. */
    suspend fun drop() {
        val id = dragging ?: return
        if (landing) return
        land.snapTo(heldOffset(id))
        landing = true
        landingId = id
        dragging = null
        try {
            land.animateTo(Offset.Zero, spring(dampingRatio = 0.8f, stiffness = 500f))
        } finally {
            landing = false
            landingId = null
        }
    }

    fun cancel() {
        landing = false
        landingId = null
        dragging = null
    }
}

/**
 * Slides a tile to its new place when the layout moves it, instead of jumping.
 * Put it after the modifier that records the tile's place. Always kept in the
 * chain (switched off with [enabled]), so the modifiers after it, such as a
 * held tile's touch handling, aren't rebuilt mid-drag.
 */
fun Modifier.slidePlacement(enabled: Boolean = true): Modifier = composed {
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<IntOffset?>(null) }
    var anim by remember { mutableStateOf<Animatable<IntOffset, AnimationVector2D>?>(null) }
    this
        .onPlaced { target = it.positionInParent().round() }
        .offset {
            val t = target ?: return@offset IntOffset.Zero
            val a = anim ?: Animatable(t, IntOffset.VectorConverter).also { anim = it }
            if (!enabled) {
                if (a.targetValue != t || a.value != t) scope.launch { a.snapTo(t) }
                return@offset IntOffset.Zero
            }
            if (a.targetValue != t) scope.launch { a.animateTo(t, spring(dampingRatio = 0.85f, stiffness = 500f)) }
            a.value - t
        }
}

private fun Offset.short() = "(${x.toInt()},${y.toInt()})"
private fun Rect.short() = "[${left.toInt()},${top.toInt()} ${width.toInt()}x${height.toInt()}]"
