package com.zr.securify.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import com.zr.securify.browser.BrowserTab
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import kotlin.math.abs

/**
 * Flings across a bar. [onHorizontal] and [onVertical] get the release speed in
 * dp per second along the axis the finger mostly moved on; taps still reach
 * the buttons on the bar.
 */
@Composable
fun Modifier.flings(
    enabled: Boolean = true,
    onHorizontal: ((Float) -> Unit)? = null,
    onVertical: ((Float) -> Unit)? = null,
): Modifier {
    val density = LocalDensity.current.density
    val h by rememberUpdatedState(onHorizontal)
    val v by rememberUpdatedState(onVertical)
    if (!enabled) return this
    return this.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var dx = 0f
            var dy = 0f
            val slop = awaitTouchSlopOrCancellation(down.id) { change, over ->
                dx += over.x
                dy += over.y
                change.consume()
            } ?: return@awaitEachGesture
            tracker.addPosition(slop.uptimeMillis, slop.position)
            drag(slop.id) { change ->
                val d = change.positionChange()
                dx += d.x
                dy += d.y
                tracker.addPosition(change.uptimeMillis, change.position)
                change.consume()
            }
            val vel = tracker.calculateVelocity()
            if (abs(dx) > abs(dy)) h?.invoke(vel.x / density) else v?.invoke(vel.y / density)
        }
    }
}

/**
 * Long-press and drag a tab: onto another pane to show it there, or along a
 * tab strip to reorder. Held without moving calls [onHold] instead.
 */
@Composable
fun Modifier.tabDragSource(tab: BrowserTab, paneId: String?, onHold: (() -> Unit)? = null): Modifier {
    val app = LocalApp.current
    val haptics = LocalHapticFeedback.current
    val hold by rememberUpdatedState(onHold)
    val origin = remember { floatArrayOf(0f, 0f) }
    return this
        .onGloballyPositioned { c -> c.positionInRoot().let { origin[0] = it.x; origin[1] = it.y } }
        // A mouse drags straight away, like in a desktop browser.
        .pointerInput(tab.id) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.type != androidx.compose.ui.input.pointer.PointerType.Mouse) return@awaitEachGesture
                val slop = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                if (app.drag.tab != null) return@awaitEachGesture
                app.drag.start(tab, Offset(origin[0], origin[1]) + down.position, paneId)
                app.drag.move(slop.position - down.position)
                val done = drag(slop.id) { change ->
                    val by = change.positionChange()
                    change.consume()
                    app.drag.move(by)
                }
                if (done) app.drag.end() else app.drag.cancel()
            }
        }
        .pointerInput(tab.id) {
            detectDragGesturesAfterLongPress(
                onDragStart = { at ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    app.drag.start(tab, Offset(origin[0], origin[1]) + at, paneId)
                },
                onDrag = { change, amount ->
                    change.consume()
                    app.drag.move(amount)
                },
                onDragEnd = { if (app.drag.end()) hold?.invoke() },
                // What's inside takes the finger's letting go for a tap, which ends it here as well.
                onDragCancel = { if (hold != null && app.drag.still && app.drag.end()) hold?.invoke() else app.drag.cancel() },
            )
        }
}
