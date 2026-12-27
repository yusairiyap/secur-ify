package com.zr.securify

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.zr.securify.ui.TabMotion
import com.zr.securify.ui.steadily
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabMotionTest {
    private val room = Size(400f, 700f)

    @Test fun cardGoesFromTheLinkToTheWholePane() {
        val link = Offset(120f, 500f)
        assertEquals(link, TabMotion.card(link, room, 40f, 0f).center)
        assertEquals(40f, TabMotion.card(link, room, 40f, 0f).width, 0.01f)
        assertEquals(Rect(Offset.Zero, room), TabMotion.card(link, room, 40f, 1f))
        var last = 0f
        for (i in 0..100) {
            val c = TabMotion.card(link, room, 40f, TabMotion.opened(i / 100f))
            assertTrue("only ever grows", c.width >= last); last = c.width
        }
        assertEquals("square once it fills the pane", 0f, TabMotion.corner(1f), 0.001f)
        // A button above the pane: it starts at that edge.
        assertEquals(0f, TabMotion.card(Offset(120f, -60f), room, 40f, 0f).center.y, 0.01f)
    }

    @Test fun cardFliesToTheCounterWithoutJumps() {
        val from = Offset(120f, 500f); val to = Offset(360f, 20f)
        assertEquals(from, TabMotion.arc(from, to, 0f))
        val end = TabMotion.arc(from, to, TabMotion.LANDS)
        assertEquals(to.x, end.x, 0.5f); assertEquals(to.y, end.y, 0.5f)
        val steps = (0..100).map { it / 100f }
        for ((a, b) in steps.zipWithNext()) {
            assertTrue((TabMotion.arc(from, to, b) - TabMotion.arc(from, to, a)).getDistance() < 45f)
            assertTrue(kotlin.math.abs(TabMotion.flySize(b) - TabMotion.flySize(a)) < 0.12f)
            assertTrue(kotlin.math.abs(TabMotion.hopSize(b) - TabMotion.hopSize(a)) < 0.12f)
        }
        assertEquals("seen until it has landed", 1f, TabMotion.flyAlpha(TabMotion.LANDS), 0.001f)
        assertEquals(0f, TabMotion.flyAlpha(1f), 0.001f)
        assertEquals(0f, TabMotion.hopAlpha(1f), 0.001f)
    }

    /** A phone that's busy for a fifth of a second makes the motion later, not shorter. */
    @Test fun busyFramesAreNotSkipped() = runBlocking {
        val clock = BroadcastFrameClock()
        val seen = ArrayList<Float>()
        val job = launch(Dispatchers.Unconfined + clock, CoroutineStart.UNDISPATCHED) { steadily(TabMotion.OPEN) { seen += it } }
        var now = 1_000_000_000L
        for (i in 0 until 60) { now += if (i == 1 || i == 5) 200_000_000L else 16_000_000L; clock.sendFrame(now) }
        job.join()
        assertEquals(0f, seen.first(), 0f); assertEquals(1f, seen.last(), 0f)
        assertTrue("$seen", seen.zipWithNext().all { (a, b) -> b >= a && b - a <= 0.101f })
        assertTrue("${seen.size} frames", seen.size > 18)
    }
}
