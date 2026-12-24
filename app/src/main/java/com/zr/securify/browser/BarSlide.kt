package com.zr.securify.browser

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs

/**
 * How far a pane's bars have slid away for the page under them, done the way Chrome does it:
 *
 * - The bars go with the finger, pixel for pixel. While they move the page itself stands still, so
 *   what's on it stays under the finger, and only then does it scroll. Letting go halfway sends them
 *   to the nearer side, or the way of the flick.
 * - The page changes size once each time and never while something moves, because each new size makes
 *   it lay itself out again. It gets the room under the bars before they go ([roomy]), and gives it
 *   back when they are in again and all is quiet.
 *
 * Only scrolling of the page itself counts, not of a box, a map or a drawing on it.
 * Distances are pixels, times are milliseconds, and up the page is less than zero.
 */
class BarSlide {
    /** 0 while the bars are in, 1 when they are gone. Only read where things are placed, not measured. */
    var share by mutableFloatStateOf(0f)
        private set

    /** The page is as tall as it is without the bars. */
    var roomy by mutableStateOf(false)
        private set

    /** Where the bars are going by themselves: true is away, null is nowhere. */
    var goal by mutableStateOf<Boolean?>(null)
        private set

    /** Whether they may go at all: the setting, and nothing open that needs them. */
    var allowed = false

    /** How tall the bars over the page and the bar at the bottom of the screen are, set as they are measured. */
    var top = 0
    var bottom = 0

    /** The [share] the page was last placed at, which is a frame behind while a finger moves. */
    var placed = 0f

    private val travel get() = if (top > 0) top else bottom

    private var touching = false
    /** The finger has the bars. */
    private var holding = false
    private var startY = 0f
    private var lastY = 0f
    private var movedAt = 0L
    private var scrolledAt = 0L
    /** The way of a flick that ended before the page had scrolled: 1 is down the page. */
    private var flick = 0
    private var flickAt = 0L

    val away: Boolean get() = goal ?: (share > 0.5f)

    // ---- A finger on the page. [y] is where it is on the screen. ----

    fun down(y: Float) {
        touching = true
        holding = false
        flick = 0
        startY = y
        lastY = y
    }

    /** [below] is how much page there is under what shows. */
    fun move(y: Float, atTop: Boolean, below: Int, slop: Int, now: Long) {
        if (!touching) return
        val step = lastY - y
        lastY = y
        if (!allowed || travel == 0) return
        if (holding) return slide(step, below, now)
        // At either end the page can't scroll, so it won't say so, but the bars still have a way to go.
        val drag = startY - y
        if ((drag < -slop && atTop && share > 0f) || (drag > slop && below <= 0 && roomy && share < 1f)) hold()
    }

    /** The page scrolled by [dy] and is now at [y]. */
    fun scrolled(dy: Int, y: Int, below: Int, now: Long) {
        scrolledAt = now
        if (dy == 0 || !allowed || travel == 0) return
        if (touching) {
            // From here on the finger moves the bars. Waiting for the page to scroll first leaves taps
            // and boxes that scroll by themselves alone.
            if (!holding && (dy > 0) == (startY - lastY > 0f)) hold()
        } else if (flick != 0 && now - flickAt < 600 && (dy > 0) == (flick > 0)) {
            flick = 0
            if (dy > 0) { if (makeRoom(below)) goal = true } else show()
        } else if (dy < 0 && y <= 8) show()
    }

    private fun hold() { holding = true; goal = null }

    /** A page that ends sooner than the bars are tall would jump back up as it grew, so they stay for it. */
    private fun makeRoom(below: Int): Boolean {
        if (!roomy && below < top + bottom) return false
        roomy = true
        return true
    }

    private fun slide(step: Float, below: Int, now: Long) {
        val to = (share + step / travel).coerceIn(0f, 1f)
        if (to == share || (to > share && !makeRoom(below))) return
        share = to
        movedAt = now
    }

    /** What to add to where the finger is on the page, so the page only sees what the bars left over. */
    fun shift(): Float = (share - placed) * top

    /**
     * The finger lifted at [speed] a second, less than zero is upward. Returns how fast the page
     * should go on scrolling down when the bars took so much of a flick that it saw none of it.
     */
    fun up(speed: Float, slowest: Int, now: Long): Int {
        if (!touching) return 0
        touching = false
        val quick = abs(speed) > slowest
        if (!holding) {
            if (quick) { flick = if (speed < 0) 1 else -1; flickAt = now }
            if (goal == null && share > 0f && share < 1f) goal = share > 0.5f
            return 0
        }
        holding = false
        scrolledAt = now
        if (share > 0f && share < 1f) goal = if (quick) speed < 0 else share > 0.5f
        return if (quick && now - movedAt < 60) -speed.toInt() else 0
    }

    // ---- By themselves ----

    fun show() { if (share > 0f) goal = false else goal = null }

    fun hide() { roomy = true; goal = true }

    /** One step of the way to [goal]. */
    fun glide(to: Float) { share = to.coerceIn(0f, 1f) }

    fun arrived() { share = if (goal == true) 1f else 0f; goal = null }

    /** The page may take its smaller size: the bars are in and nothing has moved for a moment. */
    fun quiet(now: Long) = !touching && now - scrolledAt > 150

    fun settle() { if (share == 0f && goal == null) roomy = false }
}
