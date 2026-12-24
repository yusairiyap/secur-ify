package com.zr.securify

import com.zr.securify.browser.BarSlide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BarSlideTest {
    private val top = 100
    private fun slide() = BarSlide().apply { allowed = true; top = this@BarSlideTest.top }

    /** A page under the bars that scrolls the way WebView does: by the finger as it sees it, once it has moved past the slop. */
    private inner class Page(val s: BarSlide, val long: Int, var y: Int = 0, val view: Int = 800) {
        var now = 1000L
        var finger = 0f
        private var seen = 0f
        private var from = 0f
        private var going = false
        private val height get() = view + if (s.roomy) top else 0
        private val below get() = (long - y - height).coerceAtLeast(0)
        /** Where the top of the page's content is on the screen. */
        val content get() = top * (1 - s.share) - y
        private fun onPage() = finger - top * (1 - s.placed) + s.shift()
        fun down(at: Float) { finger = at; s.down(at); seen = onPage(); from = seen; going = false; now += 16 }
        fun drag(by: Float) {
            finger += by; now += 16
            s.move(finger, y == 0, below, 8, now)
            val p = onPage()
            if (!going && abs(p - from) > 8) going = true
            if (going) scroll((seen - p).toInt())
            seen = p
            s.placed = s.share
        }
        fun scroll(by: Int) { val to = (y + by).coerceIn(0, long - height); val d = to - y; y = to; if (d != 0) s.scrolled(d, y, below, now) }
        fun up(speed: Float) = s.up(speed, 50, now)
    }

    @Test fun `what is under the finger stays under it, both ways`() {
        val p = Page(slide(), 9000, y = 2000)
        p.down(700f); repeat(4) { p.drag(-7f) }
        val at = p.content - p.finger
        var bars = 0
        for (step in List(20) { -13f } + List(25) { 11f } + List(6) { -3f }) {
            p.drag(step); if (p.s.share > 0f && p.s.share < 1f) bars++
            assertEquals(at, p.content - p.finger, 2f)
        }
        assertTrue("The bars moved with it", bars > 5)
    }

    @Test fun `halfway goes to the nearer side, and a flick goes its own way`() {
        for ((drag, speed, away) in listOf(Triple(-70f, 0f, true), Triple(-30f, 0f, false), Triple(-30f, -900f, true), Triple(-70f, 900f, false))) {
            val p = Page(slide(), 9000, y = 2000)
            p.down(700f); repeat(3) { p.drag(-7f) }
            val had = p.s.share; repeat(10) { p.drag((drag + had * top) / 10) }
            p.up(speed)
            assertEquals("$drag at $speed", away, p.s.goal)
        }
    }

    @Test fun `a flick the bars took goes on in the page, one the page saw is left alone`() {
        val p = Page(slide(), 9000, y = 2000)
        p.down(700f); repeat(6) { p.drag(-14f) }
        assertEquals(1500, p.up(-1500f))
        val q = Page(slide(), 9000, y = 2000)
        q.down(700f); repeat(30) { q.drag(-14f) }
        assertEquals(1f, q.s.share, 0f)
        assertEquals(0, q.up(-1500f))
    }

    @Test fun `a flick over before the page scrolled still takes the bars`() {
        val s = slide(); s.down(700f); s.move(660f, false, 5000, 8, 10); s.up(-2000f, 50, 20)
        assertEquals(null, s.goal)
        s.scrolled(30, 430, 5000, 40); assertEquals(true, s.goal)
    }

    @Test fun `a page too short to need the room keeps its bars`() {
        val p = Page(slide(), 860)
        p.down(700f); repeat(30) { p.drag(-7f) }
        assertEquals(0f, p.s.share, 0f); assertFalse(p.s.roomy)
    }

    @Test fun `a box that scrolls on the page leaves the bars alone`() {
        val s = slide(); s.down(700f)
        for (i in 1..30) s.move(700f - i * 10, false, 5000, 8, i * 16L)
        assertEquals(0f, s.share, 0f)
        s.up(0f, 50, 900); assertEquals(null, s.goal)
    }

    @Test fun `at either end of the page the bars still come and go`() {
        val s = slide(); s.hide(); s.arrived()
        s.down(300f); s.move(315f, true, 5000, 8, 0); s.move(415f, true, 5000, 8, 16)
        assertEquals(0f, s.share, 0f)
        // In again, with the page still tall: its last bit can be reached.
        s.up(0f, 50, 20); s.down(700f); s.move(685f, false, 0, 8, 30); s.move(585f, false, 0, 8, 46)
        assertEquals(1f, s.share, 0f)
    }

    @Test fun `the page keeps its size until all is quiet`() {
        val s = slide(); s.hide(); s.arrived(); s.show(); assertTrue(s.roomy); s.arrived()
        s.down(300f); assertFalse(s.quiet(9000)); s.up(0f, 50, 9000)
        s.scrolled(3, 900, 5000, 9100); assertFalse(s.quiet(9200)); assertTrue(s.quiet(9300))
        s.settle(); assertFalse(s.roomy)
    }

    @Test fun `scrolling by itself to the top brings them back, and the setting keeps them`() {
        val s = slide(); s.hide(); s.arrived(); s.scrolled(-400, 0, 5000, 0); assertEquals(false, s.goal)
        val off = slide().apply { allowed = false }
        off.down(700f); off.scrolled(9, 900, 5000, 0); off.move(600f, false, 5000, 8, 0); assertEquals(0f, off.share, 0f)
    }
}
