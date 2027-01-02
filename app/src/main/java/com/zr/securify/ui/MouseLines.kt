package com.zr.securify.ui

import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.roundToInt

// Lines drawn over a page with the right mouse button held, like Microsoft Edge has on a computer.

/**
 * The right mouse button over the pages. A press is kept back until it's clear what it is: let go where it
 * went down it's a right click, which the page or the bar under it gets whole, and moved first it's a line
 * that they never hear of. Spots are in window pixels.
 */
@Stable
class MouseDesk(private val app: AppState) {
    private val density get() = app.activity.resources.displayMetrics.density

    /** Where the line went so far, empty while none is drawn. */
    val path = mutableStateListOf<Offset>()
    /** Its strokes, and what letting go does. */
    var strokes by mutableStateOf("")
        private set
    val does: Shortcut? get() = app.keys.binds.of(Trigger.line(strokes))
    /** The pane it's drawn over. */
    var over by mutableStateOf(Rect.Zero)
        private set

    private var pane: String? = null
    /** The press that's kept back, with whether it came as a touch. */
    private val kept = ArrayList<Pair<MotionEvent, Boolean>>()
    private var held = false
    private var drawing = false
    private var turned = false
    private var from = Offset.Zero
    private var reading = Strokes(1f)

    /** The wheel was used while the button is held, so letting go is no right click. */
    internal fun wheeled() { if (held) turned = true }

    /** Whether a right press at [p] could be the start of a line: over a pane, with nothing open on top. */
    private fun mine(e: MotionEvent, p: Offset): Boolean {
        if (e.getToolType(0) != MotionEvent.TOOL_TYPE_MOUSE || e.buttonState != MotionEvent.BUTTON_SECONDARY || e.pointerCount != 1) return false
        if (app.ui.overlays.any { !it.closing } || app.model.fullscreen || app.drag.active) return false
        if (app.dock.open && app.dock.at.contains(p)) return false
        val (id, at) = app.drag.paneAt(p) ?: return false
        pane = id
        over = at
        return true
    }

    /** Sees every touch first. True when it's kept from everything else, for now or for good. */
    fun onTouch(e: MotionEvent, touch: (MotionEvent) -> Boolean, generic: (MotionEvent) -> Boolean): Boolean {
        val p = Offset(e.x, e.y)
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            clear()
            if (!app.settings.mouseLines && app.keys.binds.of(Trigger(By.MOUSE, Trigger.RIGHT_UP)) == null && app.keys.binds.of(Trigger(By.MOUSE, Trigger.RIGHT_DOWN)) == null) return false
            if (!mine(e, p)) return false
            held = true
            from = p
            reading = Strokes(22f * density).apply { start(p.x, p.y) }
            kept += MotionEvent.obtain(e) to true
            return true
        }
        if (!held) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (!drawing && app.settings.mouseLines && !turned && (p - from).getDistance() > 10f * density) { drawing = true; path += from }
                if (drawing) {
                    // Every place the mouse was since the last one, so a quick line stays round.
                    for (i in 0 until e.historySize) add(Offset(e.getHistoricalX(i), e.getHistoricalY(i)))
                    add(p)
                }
            }
            MotionEvent.ACTION_UP -> {
                val s = does.takeIf { drawing }
                val at = pane
                if (drawing || turned) clear()
                else {
                    // Only a right click after all: what was kept back goes on its way, then the end of it.
                    val all = kept.toList()
                    kept.clear()
                    held = false
                    for ((ev, asTouch) in all) { if (asTouch) touch(ev) else generic(ev); ev.recycle() }
                    touch(e)
                }
                if (s != null) { at?.let(app.model::focusPane); app.keys.run(s) }
            }
            MotionEvent.ACTION_CANCEL -> clear()
        }
        return true
    }

    /** When a side button was last dealt with, and which. */
    private var sideAt = 0L
    private var sideWas = ""

    /**
     * The side button that went down in [e], as in [Trigger], or null. Android sends each of them twice: like this, and as
     * its Back or Forward key. Newer versions keep that Back key to themselves, and go back when it's let go.
     */
    fun side(e: MotionEvent): Trigger? {
        if (e.actionMasked != MotionEvent.ACTION_BUTTON_PRESS && e.actionMasked != MotionEvent.ACTION_BUTTON_RELEASE) return null
        val what = when (e.actionButton) { MotionEvent.BUTTON_BACK -> Trigger.BACK; MotionEvent.BUTTON_FORWARD -> Trigger.FORWARD; else -> return null }
        if (e.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE) { if (sideWas == what) sideAt = now(); return null }
        fun meta(m: Int) = e.metaState and m != 0
        return Trigger(By.MOUSE, what, meta(KeyEvent.META_CTRL_ON), meta(KeyEvent.META_SHIFT_ON), meta(KeyEvent.META_ALT_ON))
    }

    private fun now() = android.os.SystemClock.uptimeMillis()
    /** It was dealt with, so what Android sends after it is the same press. */
    fun sideDone(what: String) { sideWas = what; sideAt = now() }
    private fun sideJust(what: String, within: Long) = sideWas == what && now() - sideAt < within
    /** Whether Android's Back comes from a side button that has done something else already. */
    val sideBack get() = sideJust(Trigger.BACK, 1200)

    /** A side button, however it came. True when it's taken. */
    fun onSide(t: Trigger): Boolean {
        if (sideJust(t.what, 250)) return true
        val s = app.keys.binds.of(t)
        // Going back also closes what's open over the page, as Android's own Back does.
        if (s == Shortcut.BACK && t.what == Trigger.BACK || s == null && t.id !in app.keys.binds.changed || app.ui.overlays.any { !it.closing && !it.stays }) return false
        sideDone(t.what)
        if (s != null) app.keys.run(s)
        return true
    }

    /** The buttons of the mouse come apart from its touches, and are kept back with them. */
    fun onButton(e: MotionEvent): Boolean {
        side(e)?.let { return onSide(it) }
        if (!held || e.actionMasked != MotionEvent.ACTION_BUTTON_PRESS && e.actionMasked != MotionEvent.ACTION_BUTTON_RELEASE) return false
        kept += MotionEvent.obtain(e) to false
        return true
    }

    private fun add(p: Offset) {
        if (path.isNotEmpty() && hypot(p.x - path.last().x, p.y - path.last().y) < 2f) return
        path += p
        if (reading.move(p.x, p.y)) strokes = reading.drawn
    }

    private fun clear() {
        for ((e, _) in kept) e.recycle()
        kept.clear()
        path.clear()
        strokes = ""
        held = false
        drawing = false
        turned = false
    }
}

/** The line as it's drawn, and what it does, over everything. */
@Composable
internal fun MouseLineLayer(mouse: MouseDesk) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val on = mouse.path.isNotEmpty()
    if (on && app.settings.mouseTrail) Canvas(Modifier.fillMaxSize()) { line(mouse.path, cs.primary, 4.dp) }
    val last = remember { arrayOf<Pair<String, Shortcut?>>("" to null) }
    if (mouse.strokes.isNotEmpty()) last[0] = mouse.strokes to mouse.does
    val seen by animateFloatAsState(if (mouse.strokes.isNotEmpty()) 1f else 0f, tween(if (on) 90 else 220), label = "line")
    if (seen < 0.01f) return
    val (strokes, does) = last[0]
    var size by remember { mutableStateOf(IntSize.Zero) }
    Surface(
        Modifier.offset { mouse.over.let { IntOffset((it.center.x - size.width / 2f).roundToInt(), (it.bottom - size.height - 64.dp.toPx()).roundToInt()) } }
            .onSizeChanged { size = it }.graphicsLayer { alpha = if (size == IntSize.Zero) 0f else seen },
        shape = RoundedCornerShape(22.dp), color = if (does != null) cs.inverseSurface else cs.surfaceContainerHighest, contentColor = if (does != null) cs.inverseOnSurface else cs.onSurfaceVariant, shadowElevation = 8.dp,
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            LineShape(strokes, 32.dp, if (does != null) cs.inversePrimary else cs.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(does?.label ?: if (strokes.length > Trigger.LONGEST) "Too long" else "Does nothing yet", style = MaterialTheme.typography.titleMedium)
        }
    }
}

internal fun DrawScope.line(points: List<Offset>, color: Color, wide: Dp) {
    if (points.size < 2) return
    val p = Path().apply { moveTo(points[0].x, points[0].y); for (i in 1 until points.size) lineTo(points[i].x, points[i].y) }
    // A light edge keeps it clear on a page of its own colour.
    drawPath(p, Color.White.copy(alpha = 0.7f), style = Stroke((wide + 3.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, color, style = Stroke(wide.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A small picture of a line: a dot where it starts, its strokes, and an arrow at its end. */
@Composable
internal fun LineShape(strokes: String, size: Dp, color: Color) = Box(Modifier.size(size), contentAlignment = Alignment.Center) {
    Canvas(Modifier.size(size)) {
        // Back and forth would lie on itself, so those strokes go a little aside.
        val pts = linePoints(strokes)
        val minX = pts.minOf { it.x }; val maxX = pts.maxOf { it.x }
        val minY = pts.minOf { it.y }; val maxY = pts.maxOf { it.y }
        val room = this.size.minDimension - 10.dp.toPx()
        val k = room / maxOf(maxX - minX, maxY - minY, 1f)
        val mid = Offset((minX + maxX) / 2f, (minY + maxY) / 2f)
        val on = pts.map { center + (it - mid) * k }
        val w = 2.5.dp.toPx()
        for (i in 1 until on.size) drawLine(color, on[i - 1], on[i], w, StrokeCap.Round)
        drawCircle(color, 3.5.dp.toPx(), on.first())
        if (on.size > 1) {
            val end = on.last()
            val way = (end - on[on.size - 2]).let { it / it.getDistance().coerceAtLeast(0.01f) }
            val a = 5.dp.toPx()
            for (side in listOf(-1f, 1f)) drawLine(color, end, end - way * a + Offset(-way.y, way.x) * (a * side), w, StrokeCap.Round)
        }
    }
}

/** Where the corners of a line lie, each stroke one long. */
internal fun linePoints(strokes: String): List<Offset> {
    val out = arrayListOf(Offset.Zero)
    var prev = ' '
    for (c in strokes) {
        val d = when (c) { 'L' -> Offset(-1f, 0f); 'R' -> Offset(1f, 0f); 'U' -> Offset(0f, -1f); else -> Offset(0f, 1f) }
        val turns = prev != ' ' && "$prev$c" in setOf("LR", "RL", "UD", "DU")
        val from = out.last()
        if (turns) { val side = if (d.x == 0f) Offset(0.3f, 0f) else Offset(0f, 0.3f); out += from + side; out += from + side + d } else out += from + d
        prev = c
    }
    return out
}
