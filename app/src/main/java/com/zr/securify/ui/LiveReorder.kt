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

    /** The finger's place on the tile, from its centre. */
    var grab = Offset.Zero
        private set
    /** True once the held tile has changed places in this drag. */
    var moved = false
        private set

    val busy get() = dragging != null

    /** After a swap, the held tile's place before the layout caught up; no more swaps until it has. */
    private var waitFrom: Rect? = null
    private var waitSince = 0L

    // A record of this drag for Diagnostics: how many moves came in and what each one did.
    private var moves = 0
    private var outside = 0
    private var overNone = 0
    private var waited = 0
    private var swaps = 0
    private var startNote = ""
    private var lastOverNote = ""

    fun rectOf(id: String): Rect? = coords[id]?.takeIf { it.isAttached }?.wholeBoundsInRoot()

    fun isLifted(id: String) = dragging == id || landingId == id

    fun start(id: String, at: Offset): Boolean {
        if (landing) return false
        val r = rectOf(id) ?: return false
        grab = at - r.center
        pointer = at
        moved = false
        waitFrom = null
        moves = 0; outside = 0; overNone = 0; waited = 0; swaps = 0; lastOverNote = ""
        startNote = "lift $id at ${at.short()} tile ${r.short()}"
        dragging = id
        return true
    }

    /**
     * The finger moved to [p]. When it's over another tile in [ids] (inside
     * [area], if given), [swap] moves the held tile into that tile's place.
     * Returns true when it did.
     */
    fun move(p: Offset, ids: List<String>, area: Rect?, swap: (from: Int, to: Int) -> Unit): Boolean {
        val d = dragging ?: return false
        if (landing) return false
        pointer = p
        moves++
        if (area != null && !area.inflate(64f).contains(p)) { outside++; return false }
        waitFrom?.let { w ->
            val now = android.os.SystemClock.uptimeMillis()
            if (rectOf(d) == w && now - waitSince < 300) { waited++; return false }
            waitFrom = null
        }
        // Only the middle of a tile counts, so the edge between two can't flip back and forth.
        val over = ids.firstOrNull { id ->
            id != d && rectOf(id)?.let { r -> r.deflate(minOf(r.width, r.height) * 0.12f).contains(p) } == true
        } ?: run {
            overNone++
            lastOverNote = "at ${p.short()}: " + ids.take(6).joinToString(" ") { "${it.takeLast(8)}=${rectOf(it)?.short() ?: "none"}" }
            return false
        }
        val from = ids.indexOf(d)
        val to = ids.indexOf(over)
        if (from < 0 || to < 0 || from == to) return false
        waitFrom = rectOf(d)
        waitSince = android.os.SystemClock.uptimeMillis()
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
        val r = rectOf(id) ?: return null
        return r.center + heldOffset(id)
    }

    /** Lets go: the held tile glides from the finger into its place. */
    /** Writes this drag's record to Diagnostics. */
    fun record(how: String, order: List<String>) {
        com.zr.securify.Diag.drag(
            "$how: $swaps swaps from $moves moves",
            "$startNote | outside $outside, over nothing $overNone, waited $waited | pointer ${pointer.short()} | $lastOverNote | order ${order.joinToString(" ") { it.takeLast(10) }}",
        )
    }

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
 * Put it after the modifier that records the tile's place.
 */
fun Modifier.animatePlacement(): Modifier = composed {
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<IntOffset?>(null) }
    var anim by remember { mutableStateOf<Animatable<IntOffset, AnimationVector2D>?>(null) }
    this
        .onPlaced { target = it.positionInParent().round() }
        .offset {
            val t = target ?: return@offset IntOffset.Zero
            val a = anim ?: Animatable(t, IntOffset.VectorConverter).also { anim = it }
            if (a.targetValue != t) scope.launch { a.animateTo(t, spring(dampingRatio = 0.85f, stiffness = 500f)) }
            a.value - t
        }
}

private fun Offset.short() = "(${x.toInt()},${y.toInt()})"
private fun Rect.short() = "[${left.toInt()},${top.toInt()} ${width.toInt()}x${height.toInt()}]"
