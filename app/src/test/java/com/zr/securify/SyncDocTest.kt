package com.zr.securify

import com.zr.securify.core.SyncDiff
import com.zr.securify.core.SyncDiff.Visit
import com.zr.securify.core.SyncDoc
import com.zr.securify.core.SyncItem
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncDocTest {
    private fun list(vararg names: String) = names.map { it to JSONObject().put("t", it) }
    private fun names(d: SyncDoc) = SyncDiff.order(d, "b:").map { it.first }

    @Test fun `it comes back as it was written`() {
        val d = SyncDoc(mapOf("s:a" to SyncItem("x \"y\" 😀", 5), "b:https://a.test/?q=1" to SyncItem(null, 9)), 3)
        assertEquals(d, SyncDoc.read(d.write()))
        assertThrows(SyncDoc.Newer::class.java) { SyncDoc.read("""{"v":99,"i":{}}""") }
    }

    @Test fun `the order of joining makes no difference`() {
        val a = SyncDoc(mapOf("x" to SyncItem("1", 5), "y" to SyncItem("a", 7), "z" to SyncItem(null, 9)))
        val b = SyncDoc(mapOf("x" to SyncItem("2", 6), "y" to SyncItem("b", 7), "z" to SyncItem("old", 2)), 4)
        val one = SyncDoc.join(a, b)
        assertEquals(one, SyncDoc.join(b, a)); assertEquals(one, SyncDoc.join(one, a)); assertEquals(one, SyncDoc.join(one, one))
        assertEquals(listOf("2", "b", null), listOf("x", "y", "z").map { one.items.getValue(it).value })
    }

    @Test fun `only what changed gets a new time`() {
        val a = SyncDiff.plain(SyncDoc(), "s:", mapOf("theme" to "1", "dns" to "x", "keep" to "k"), 100)
        val b = SyncDiff.plain(a, "s:", mapOf("theme" to "2"), 200, skip = setOf("keep"))
        assertEquals(mapOf("s:theme" to SyncItem("2", 200), "s:dns" to SyncItem(null, 200), "s:keep" to SyncItem("k", 100)), b.items)
        assertEquals(b, SyncDiff.plain(b, "s:", mapOf("theme" to "2", "keep" to "k"), 300))
        // Another device's clock is ahead: a change made here after it still counts.
        assertEquals(1001L, SyncDiff.plain(SyncDoc(mapOf("s:a" to SyncItem("1", 1000))), "s:", mapOf("a" to "2"), 300).items.getValue("s:a").time)
    }

    @Test fun `two devices change a list at once and both changes stay`() {
        val start = SyncDiff.ordered(SyncDoc(), "b:", list("a", "b", "c", "d"), 1)
        // One moves d to the top and removes b, the other adds e after b.
        val one = SyncDiff.ordered(start, "b:", list("d", "a", "c"), 10)
        val two = SyncDiff.ordered(start, "b:", list("a", "b", "e", "c", "d"), 11)
        val both = SyncDoc.join(one, two)
        assertEquals(listOf("d", "a", "e", "c"), names(both))
        assertEquals("only d has a new place", setOf("b:d", "b:b"), one.items.filter { it.value.time == 10L }.keys)
        // Each takes it over and finds nothing more to tell.
        assertEquals(both, SyncDiff.ordered(both, "b:", SyncDiff.order(both, "b:"), 50))
    }

    @Test fun `places go up whatever was there`() {
        val r = java.util.Random(4)
        repeat(300) {
            val old = List(r.nextInt(12)) { if (r.nextInt(3) == 0) null else r.nextInt(8).toDouble() }
            val now = SyncDiff.places(old)
            assertTrue("$old gave $now", now.zipWithNext().all { (a, b) -> a < b })
        }
        assertEquals(listOf(1.0, 2.0, 3.0), SyncDiff.places(listOf(1.0, 2.0, 3.0)))
        assertEquals(listOf(-1.0, 0.0, 1.0), SyncDiff.places(listOf(null, null, 1.0)))
    }

    @Test fun `two new at the top settle on one order`() {
        val start = SyncDiff.ordered(SyncDoc(), "b:", list("a"), 1)
        var x = SyncDiff.ordered(start, "b:", list("n", "a"), 5); var y = SyncDiff.ordered(start, "b:", list("m", "a"), 5)
        repeat(3) { i ->
            val all = SyncDoc.join(x, y)
            x = SyncDiff.ordered(all, "b:", SyncDiff.order(all, "b:"), 10L + i); y = SyncDiff.ordered(all, "b:", SyncDiff.order(all, "b:"), 11L + i)
        }
        assertEquals(x, y); assertEquals(listOf("m", "n", "a"), names(x))
    }

    @Test fun `history adds up, forgets what was removed and stays short`() {
        val a = SyncDiff.visits(SyncDoc(), listOf(Visit("u3", "Three", 30), Visit("u1", "One", 10)), 100, 3)
        val b = SyncDiff.visits(SyncDoc(), listOf(Visit("u4", "Four", 40), Visit("u1", "One again", 35)), 100, 3)
        val all = SyncDiff.trim(SyncDoc.join(a, b), 3)
        assertEquals(listOf("u4", "u1", "u3"), SyncDiff.visits(all).map { it.url })
        val less = SyncDiff.visits(all, SyncDiff.visits(all).filter { it.url != "u1" }, 200, 3)
        assertEquals(listOf("u4", "u3"), SyncDiff.visits(SyncDoc.join(less, all)).map { it.url })
        // A page that only fell off the end wasn't removed by anyone.
        val more = SyncDiff.visits(all, listOf(Visit("u9", "Nine", 90), Visit("u8", "Eight", 80), Visit("u4", "Four", 40)), 300, 3)
        assertTrue(more.items.values.none { it.value == null })
    }

    @Test fun `clearing history clears it everywhere, and later pages stay`() {
        val a = SyncDiff.visits(SyncDoc(), listOf(Visit("u1", "One", 10), Visit("u2", "Two", 20)), 100, 500)
        val gone = SyncDiff.visits(a, emptyList(), 200, 500)
        val away = SyncDiff.visits(a, listOf(Visit("u3", "Three", 300), Visit("u2", "Two", 20), Visit("u1", "One", 10)), 300, 500)
        assertEquals(listOf("u3"), SyncDiff.visits(SyncDiff.trim(SyncDoc.join(away, gone), 500)).map { it.url })
    }

    @Test fun `a device that joins takes the others' settings and brings its own bookmarks`() {
        fun mark(folder: String, place: Int) = JSONObject().put("f", folder).put("#", place).toString()
        fun folder(name: String, place: Int) = JSONObject().put("n", name).put("#", place).toString()
        val mine = SyncDoc(mapOf(
            "s:theme" to SyncItem("mine", 900), "s:only" to SyncItem("o", 900),
            "f:1" to SyncItem(folder("work", 1), 900), "f:2" to SyncItem(folder("Play", 2), 900),
            "b:x" to SyncItem(mark("1", 1), 900), "b:z" to SyncItem(mark("2", 2), 900), "b:gone" to SyncItem(mark("", 3), 900),
        ))
        val theirs = SyncDoc(mapOf(
            "s:theme" to SyncItem("theirs", 100), "f:9" to SyncItem(folder("Work", 5), 100),
            "b:y" to SyncItem(mark("9", 7), 100), "b:gone" to SyncItem(null, 1500),
        ))
        val all = SyncDiff.meet(SyncDoc(), mine, theirs, 1000)
        assertEquals("theirs", all.items.getValue("s:theme").value); assertEquals("o", all.items.getValue("s:only").value)
        assertEquals("theirs first", listOf("y", "x", "z", "gone"), names(all))
        assertEquals("one Work folder", listOf("9", "2"), SyncDiff.order(all, "f:").map { it.first })
        assertEquals("9", JSONObject(all.live("b:").getValue("x")).getString("f"))
        assertEquals(1501L, all.items.getValue("b:gone").time)
        // Once it knows them, the newer one counts.
        assertEquals("mine", SyncDiff.meet(theirs, mine, theirs, 1000).items.getValue("s:theme").value)
    }

    @Test fun `it looks often only while used on wi-fi`() {
        assertEquals(12_000L, com.zr.securify.core.SyncRunner.pace(busy = true, saver = false, metered = false))
        assertEquals("mobile data", 60_000L, com.zr.securify.core.SyncRunner.pace(busy = true, saver = false, metered = true))
        assertEquals("battery saver", 60_000L, com.zr.securify.core.SyncRunner.pace(busy = true, saver = true, metered = false))
        assertEquals("left alone", 60_000L, com.zr.securify.core.SyncRunner.pace(busy = false, saver = false, metered = false))
    }

    @Test fun `it waits as long as was picked`() {
        val o = com.zr.securify.core.SyncOften.HOUR; val now = 10_000_000_000L; val hour = 3_600_000L
        assertEquals("just synced", hour, o.rest(now, now)); assertEquals(hour / 4, o.rest(now - hour * 3 / 4, now))
        assertEquals("due", 0L, o.rest(now - hour, now)); assertEquals("never yet", 0L, o.rest(0, now)); assertEquals("clock put back", 0L, o.rest(now + 5, now))
        assertEquals(0L, com.zr.securify.core.SyncOften.LIVE.rest(now, now)); assertEquals(Long.MAX_VALUE, com.zr.securify.core.SyncOften.HAND.rest(0, now))
        assertEquals(com.zr.securify.core.SyncOften.LIVE, com.zr.securify.core.SyncOften.of(null))
        assertEquals(com.zr.securify.core.SyncOften.SIX, com.zr.securify.core.SyncOften.of("6h"))
        org.junit.Assert.assertFalse("each device its own", com.zr.securify.core.SyncEngine.synced("syncOften"))
    }
}
