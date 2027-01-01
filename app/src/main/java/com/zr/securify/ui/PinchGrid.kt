package com.zr.securify.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pinch a grid with two fingers to change how many columns it has, the way
 * zrGallery does: each step of the pinch adds or takes away a column right
 * away, and the tiles glide to their new places (give them animateItem).
 * Nothing else on screen moves. Spreading past two columns turns a panel
 * that has a list view into a list, and pinching a list makes it a grid.
 * With [min] at 1, spreading ends at one big picture across instead, and any
 * pinch on a list brings back the grid as it was.
 */
class PinchGrid internal constructor(
    private val key: String,
    private val app: AppState,
    private val minPx: Float,
    private val gap: Float,
    private val edges: Float,
    private val least: Float,
    val min: Int,
    val max: Int,
    private val onList: ((Boolean) -> Unit)?,
) {
    var list by mutableStateOf(false)
    /** True while two fingers are down, so the grid can stop scrolling. */
    var pinching by mutableStateOf(false)
    internal var width by mutableIntStateOf(0)
    internal lateinit var haptics: HapticFeedback

    private val stored get() = app.settings.gridCols[key]

    /** The most columns there's room for: a tile smaller than this can't be told from the next. */
    private val fit get() = if (width == 0) max else ((width - edges) / (least + gap)).toInt().coerceIn(maxOf(min, 2), max)

    /** The columns on screen now. */
    val columns: Int
        get() = when {
            list -> 1
            stored != null -> stored!!.coerceIn(min, fit)
            // One across is only ever picked, never where a grid starts. As adaptive cells count it, with the panel's edges and gaps.
            min == 1 -> ((width - edges) / (minPx + gap)).toInt().coerceIn(2, fit)
            else -> (width / minPx).toInt().coerceIn(min, fit)
        }

    fun cells(adaptive: Dp): GridCells = when {
        list -> GridCells.Fixed(1)
        min == 1 -> GridCells.Fixed(columns)
        stored != null -> GridCells.Fixed(columns)
        else -> GridCells.Adaptive(adaptive)
    }

    /** One across, each as big as the panel is wide. */
    val single get() = !list && columns == 1

    /** From many across to one, to a list, and round again, for the button. */
    fun next() {
        when {
            list -> { if (stored == 1) app.settings.update { gridCols = gridCols - key }; onList?.invoke(false); list = false }
            single -> { onList?.invoke(true); list = true }
            else -> setCols(1)
        }
    }

    private fun setCols(n: Int) {
        val k = key
        app.settings.update { gridCols = gridCols + (k to n) }
    }

    /** One step: spread for fewer, bigger tiles; pinch for more, smaller ones. */
    internal fun step(bigger: Boolean): Boolean {
        val now = columns
        when {
            min == 1 && list -> {
                onList?.invoke(false)
                list = false
            }
            min == 1 && bigger && now <= 1 -> return false
            bigger && !list && now <= min -> {
                val l = onList ?: return false
                l(true)
                list = true
            }
            bigger && now > min -> setCols(now - 1)
            !bigger && list -> {
                onList?.invoke(false)
                list = false
                setCols(min)
            }
            !bigger && now < fit -> setCols(now + 1)
            else -> return false
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        return true
    }
}

@Composable
fun rememberPinchGrid(key: String, list: Boolean, adaptive: Dp, min: Int = 2, max: Int = 6, onList: ((Boolean) -> Unit)? = null): PinchGrid {
    val app = LocalApp.current
    val density = LocalDensity.current
    val p = remember(key) { with(density) { PinchGrid(key, app, adaptive.toPx(), 12.dp.toPx(), 20.dp.toPx(), 48.dp.toPx(), min, max, onList) } }
    p.haptics = LocalHapticFeedback.current
    p.list = list
    return p
}

/** Put on the grid: two fingers, or the wheel with Ctrl, change its columns. One finger scrolls as usual. */
fun Modifier.pinchGrid(p: PinchGrid): Modifier = this
    .onSizeChanged { p.width = it.width }
    .pointerInput(p) {
        awaitPointerEventScope {
            var turned = 0f
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.type != PointerEventType.Scroll || !(e.keyboardModifiers.isCtrlPressed || e.keyboardModifiers.isMetaPressed)) continue
                val c = e.changes.firstOrNull() ?: continue
                // A touchpad turns in small parts, so they add up to a step.
                if (turned * c.scrollDelta.y < 0f) turned = 0f
                turned += c.scrollDelta.y
                if (kotlin.math.abs(turned) >= 1f) { p.step(bigger = turned < 0f); turned = 0f }
                e.changes.forEach { it.consume() }
            }
        }
    }
    .pointerInput(p) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var zoom = 1f
            var active = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.count { it.pressed }
                if (pressed == 0) break
                if (pressed >= 2 && !active) { active = true; p.pinching = true }
                if (active) {
                    if (pressed >= 2) {
                        zoom *= event.calculateZoom()
                        if (zoom > 1.18f) { p.step(bigger = true); zoom = 1f }
                        else if (zoom < 0.85f) { p.step(bigger = false); zoom = 1f }
                    }
                    // Once it's a pinch, every touch is ours until all fingers lift.
                    event.changes.forEach { it.consume() }
                }
            }
            if (active) p.pinching = false
        }
    }
