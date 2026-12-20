package com.zr.securify.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/**
 * Drag to reorder in a grid that doesn't move while you drag.
 *
 * When a tile is lifted, every tile's place is noted. The lifted tile follows
 * the finger, the slot under the finger becomes the landing place, and the other
 * tiles slide aside to leave a gap there. Nothing is reordered until the tile
 * is dropped, so the grid can't shift under the finger and the place you see
 * is the place it lands.
 */
class Reorder {
    var dragging by mutableStateOf<String?>(null)
        private set
    var from by mutableIntStateOf(-1)
        private set
    var target by mutableIntStateOf(-1)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set

    /** Counts drags, so tiles can forget the last drag's offsets. */
    var session by mutableIntStateOf(0)
        private set

    /** True while the dropped tile glides into its place. */
    var landing by mutableStateOf(false)
        private set
    val land = Animatable(Offset.Zero, Offset.VectorConverter)

    private var ids: List<String> = emptyList()
    private var slots: List<Rect> = emptyList()

    /**
     * Each tile's place as laid out right now, in [ids] order. When set, it's read
     * on every move and at the drop, so a sheet or page that shifts while you drag
     * can't leave the drop aimed at where things used to be.
     */
    var live: ((List<String>) -> List<Rect>?)? = null

    private fun refresh() {
        live?.invoke(ids)?.takeIf { it.size == ids.size }?.let { slots = it }
    }

    /** Where the finger holds the tile, from the tile's centre. */
    var grab = Offset.Zero
        private set

    val busy get() = dragging != null

    /** Lifts [id] from [order], with each tile's resting place in [bounds]. */
    fun start(order: List<String>, bounds: Map<String, Rect>, id: String, at: Offset): Boolean {
        if (landing) return false
        val s = order.map { bounds[it] ?: return false }
        val i = order.indexOf(id)
        if (i < 0) return false
        ids = order
        slots = s
        from = i
        target = i
        grab = at - s[i].center
        pointer = at
        session++
        dragging = id
        return true
    }

    /**
     * The finger moved to [p]. The landing place is the slot under the finger
     * itself (not the tile's centre), so it lands where the finger lets go.
     * Between slots, or outside [area], the landing place stays as it was, so a
     * small wobble as the finger lifts can't move it to the next slot.
     */
    fun move(p: Offset, area: Rect? = null): Boolean {
        if (dragging == null || landing) return false
        pointer = p
        if (area != null && !area.inflate(64f).contains(p)) return false
        refresh()
        val t = slotAt(p) ?: return false
        if (t == target) return false
        target = t
        return true
    }

    /** The slot under [p]. Past the last tile, the last slot; elsewhere between tiles, none. */
    private fun slotAt(p: Offset): Int? {
        slots.indexOfFirst { it.contains(p) }.takeIf { it >= 0 }?.let { return it }
        val last = slots.lastOrNull() ?: return null
        // To the right of the last tile on its row, or below every row: the end.
        val pastRow = p.y >= last.top && p.y <= last.bottom && p.x > last.right
        val below = p.y > slots.maxOf { it.bottom }
        return if (pastRow || below) slots.size - 1 else null
    }

    /** The resting place of [id], or null when it isn't part of this drag. */
    fun restOf(id: String): Rect? = ids.indexOf(id).takeIf { it >= 0 }?.let { slots[it] }

    /** The landing place of the lifted tile. */
    val targetRect: Rect? get() = slots.getOrNull(target)

    /** How far [id] is moved aside to leave the gap. */
    fun shift(id: String): Offset {
        val d = dragging ?: return Offset.Zero
        if (id == d) return Offset.Zero
        val j = ids.indexOf(id)
        if (j < 0) return Offset.Zero
        val k = when {
            from < target && j in (from + 1)..target -> j - 1
            from > target && j in target until from -> j + 1
            else -> j
        }
        return slots[k].topLeft - slots[j].topLeft
    }

    /** Where the lifted tile is drawn, from its resting place. */
    fun liftedOffset(): Offset {
        val r = slots.getOrNull(from) ?: return Offset.Zero
        return if (landing) land.value else pointer - grab - r.center
    }

    /**
     * Glides the lifted tile into its landing place, then calls [commit] with
     * the old and new index (in the same frame the tiles stop being moved aside).
     */
    suspend fun drop(commit: (from: Int, to: Int) -> Unit) {
        if (dragging == null || landing) return
        // Where the finger let go decides, the same rule as the gap shown.
        refresh()
        slotAt(pointer)?.let { target = it }
        val f = from
        val t = target
        val r = slots.getOrNull(f) ?: return cancel()
        landing = true
        land.snapTo(pointer - grab - r.center)
        land.animateTo(slots[t].center - r.center, spring(dampingRatio = 0.8f, stiffness = 500f))
        if (f != t) commit(f, t)
        landing = false
        dragging = null
    }

    /** Lets go without moving anything. */
    fun cancel() {
        landing = false
        dragging = null
    }
}

/**
 * Where this sits on screen, whole. Unlike boundsInRoot this isn't cut by a
 * scrolling parent, so a tile half out of view still gets its real place
 * (a cut-down box would pull its centre and land drops in the wrong slot).
 */
fun androidx.compose.ui.layout.LayoutCoordinates.wholeBoundsInRoot(): Rect {
    val p = localToRoot(Offset.Zero)
    return Rect(p, androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat()))
}

/** How far a tile is moved aside right now, eased. Reset at the start of each drag. */
@Composable
fun rememberShift(reorder: Reorder, id: String): State<Offset> {
    val a = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val target = reorder.shift(id)
    LaunchedEffect(reorder.session) { a.snapTo(Offset.Zero) }
    LaunchedEffect(target, reorder.session) { a.animateTo(target, spring(dampingRatio = 0.8f, stiffness = 450f)) }
    return a.asState()
}
