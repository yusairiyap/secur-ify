package com.zr.securify.ui

import androidx.compose.foundation.combinedClickable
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

/** Tapping does [onTap]. Holding or right clicking opens a menu, told where. */
@Composable
fun Modifier.tapMenu(onTap: () -> Unit, onMenu: (Offset) -> Unit): Modifier {
    val origin = remember { arrayOf(Offset.Zero, Offset.Zero) }
    return onGloballyPositioned { origin[0] = it.positionInRoot() }
        .pointerInput(Unit) {
            awaitEachGesture { origin[1] = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position }
        }
        .otherClicks(onRight = onMenu)
        .combinedClickable(onLongClick = { onMenu(origin[0] + origin[1]) }, onClick = onTap)
}

/** The mouse shows it can be dragged sideways ([across]) or up and down. */
fun Modifier.resizeCursor(across: Boolean): Modifier = pointerHoverIcon(
    PointerIcon(if (across) android.view.PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW else android.view.PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW),
)

/** Lets a mouse wheel, which only turns up and down, scroll a row sideways. */
fun Modifier.wheelAcross(state: ScrollableState): Modifier = pointerInput(state) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type != PointerEventType.Scroll) continue
            val c = e.changes.firstOrNull() ?: continue
            if (c.scrollDelta.x != 0f || c.scrollDelta.y == 0f) continue
            state.dispatchRawDelta(c.scrollDelta.y * 64.dp.toPx())
            c.consume()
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
