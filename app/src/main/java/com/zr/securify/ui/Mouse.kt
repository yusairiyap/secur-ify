package com.zr.securify.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.round
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/**
 * What a mouse's other buttons do here: a right click, told where it was so a menu can open
 * there, and a middle click. Fingers and plain clicks pass through untouched.
 */
@Composable
fun Modifier.otherClicks(onMiddle: (() -> Unit)? = null, onRight: ((Offset) -> Unit)? = null): Modifier {
    val middle by rememberUpdatedState(onMiddle)
    val right by rememberUpdatedState(onRight)
    val origin = remember { arrayOf(Offset.Zero) }
    return onGloballyPositioned { origin[0] = it.positionInRoot() }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val c = e.changes.firstOrNull() ?: continue
                if (e.type != PointerEventType.Press || c.type != PointerType.Mouse || c.isConsumed) continue
                val run: () -> Unit = when {
                    e.buttons.isSecondaryPressed -> right?.let { f -> { f(origin[0] + c.position) } }
                    e.buttons.isTertiaryPressed -> middle
                    else -> null
                } ?: continue
                // Taken whole, press to release, so it never also counts as a plain click.
                e.changes.forEach { it.consume() }
                do {
                    val next = awaitPointerEvent(PointerEventPass.Initial)
                    next.changes.forEach { it.consume() }
                } while (next.changes.any { it.pressed })
                run()
            }
        }
    }
}

/** A right click does what holding does, for things without a menu of their own. */
@Composable
fun Modifier.rightHold(onHold: (() -> Unit)?): Modifier = if (onHold == null) this else otherClicks(onRight = { onHold() })

/** Where a menu opened with the mouse stands, inside what was right clicked. */
@Stable
class MenuSpot {
    var at by mutableStateOf<Offset?>(null)
    fun close() { at = null }
}

/**
 * A right click opens [spot]'s menu where the mouse is. With [under], things inside that have a menu of
 * their own go first, so this is for the empty room around them.
 */
fun Modifier.rightMenu(spot: MenuSpot, under: Boolean = false): Modifier = pointerInput(spot, under) {
    val pass = if (under) PointerEventPass.Main else PointerEventPass.Initial
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(pass)
            val c = e.changes.firstOrNull() ?: continue
            if (e.type != PointerEventType.Press || c.type != PointerType.Mouse || c.isConsumed || !e.buttons.isSecondaryPressed) continue
            val at = c.position
            e.changes.forEach { it.consume() }
            do {
                val next = awaitPointerEvent(pass)
                next.changes.forEach { it.consume() }
            } while (next.changes.any { it.pressed })
            spot.at = at
        }
    }
}

/** The menu [rightMenu] opens. Put in a Box with that modifier, after its content. */
@Composable
fun SpotMenu(spot: MenuSpot, content: @Composable ColumnScope.() -> Unit) {
    // Kept while it fades out, so it doesn't jump to the corner first.
    val last = remember { arrayOf(Offset.Zero) }
    spot.at?.let { last[0] = it }
    Box(Modifier.offset { (spot.at ?: last[0]).round() }.size(1.dp)) {
        DropdownMenu(spot.at != null, spot::close, shape = RoundedCornerShape(20.dp), content = content)
    }
}

/** Gives out what a wheel turned over the next few frames, so things glide instead of jumping. */
internal class Glide(private val scope: CoroutineScope, private val rest: Float, private val step: (Float) -> Unit) {
    private var left = 0f
    private var job: Job? = null

    fun push(by: Float) {
        // Turned the other way: what was still to come is over.
        if (left * by < 0f) left = 0f
        left += by
        if (job?.isActive == true) return
        job = scope.launch {
            var last = withFrameNanos { it }
            while (abs(left) > rest) {
                val now = withFrameNanos { it }
                val part = left * share(now - last)
                last = now
                left -= part
                step(part)
            }
            step(left)
            left = 0f
        }
    }

    companion object {
        /** How much of what's left goes in a frame this long. The same speed on a 60 and a 120 Hz screen. */
        fun share(nanos: Long): Float = 1f - exp(-nanos.coerceAtLeast(0L) / 50_000_000f)
    }
}

/** Tapping does [onTap]. Holding or right clicking opens a menu, told where. The middle button can have its own. */
@Composable
fun Modifier.tapMenu(onTap: () -> Unit, onMiddle: (() -> Unit)? = null, onMenu: (Offset) -> Unit): Modifier {
    val origin = remember { arrayOf(Offset.Zero, Offset.Zero) }
    return onGloballyPositioned { origin[0] = it.positionInRoot() }
        .pointerInput(Unit) {
            awaitEachGesture { origin[1] = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position }
        }
        .otherClicks(onMiddle, onMenu)
        .combinedClickable(onLongClick = { onMenu(origin[0] + origin[1]) }, onClick = onTap)
}

/** The mouse shows it can be dragged sideways ([across]) or up and down. */
fun Modifier.resizeCursor(across: Boolean): Modifier = pointerHoverIcon(
    PointerIcon(if (across) android.view.PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW else android.view.PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW),
)

/** Lets a mouse wheel, which only turns up and down, scroll a row sideways. */
fun Modifier.wheelAcross(state: ScrollableState): Modifier = pointerInput(state) {
    coroutineScope {
    val glide = Glide(this, 0.5f) { state.dispatchRawDelta(it) }
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type != PointerEventType.Scroll) continue
            val c = e.changes.firstOrNull() ?: continue
            if (c.scrollDelta.x != 0f || c.scrollDelta.y == 0f) continue
            glide.push(c.scrollDelta.y * 80.dp.toPx())
            c.consume()
        }
    }
    }
}

/** Calls [onRest] once a mouse has rested here a moment, and [onLeave] when it goes. Fingers never set it off. */
fun Modifier.mouseRest(onRest: () -> Unit, onLeave: () -> Unit): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            var e = awaitPointerEvent()
            if (e.type != PointerEventType.Enter || e.changes.firstOrNull()?.type != PointerType.Mouse) continue
            var gone = false
            withTimeoutOrNull(600) {
                do e = awaitPointerEvent() while (e.type == PointerEventType.Move)
                gone = true
            }
            if (gone) continue
            onRest()
            do e = awaitPointerEvent() while (e.type == PointerEventType.Move)
            onLeave()
        }
    }
}
