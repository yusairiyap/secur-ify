package com.zr.securify

import com.zr.securify.core.Omni
import com.zr.securify.data.SiteLink
import com.zr.securify.dev.JsPaint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OmniTest {
    private val history = listOf(
        SiteLink("test at DuckDuckGo", "https://duckduckgo.com/?q=test&ia=web"),
        SiteLink("test at DuckDuckGo", "https://duckduckgo.com/?q=test"),
        SiteLink("Internet Speed Test", "https://speed.example/"),
        SiteLink("A page about contests", "https://news.example/contests"),
        SiteLink("Models", "https://www.tesla.example/models"),
        SiteLink("Tesla", "https://www.tesla.example/"),
        SiteLink("Models", "https://www.tesla.example/models?ref=mail"),
    )

    @Test fun `sites that start with it come first and pages are shown once`() {
        val own = Omni.find("tes", emptyList(), history)
        assertEquals(listOf("https://www.tesla.example/", "https://www.tesla.example/models", "https://speed.example/", "https://news.example/contests"), own.sites.map { it.url })
        assertEquals(listOf("test"), own.searches)
    }

    @Test fun `every word has to be there`() {
        assertEquals(listOf("https://speed.example/"), Omni.find("speed test", emptyList(), history).sites.map { it.url })
        assertTrue(Omni.find("speed zebra", emptyList(), history).sites.isEmpty())
        assertTrue(Omni.find("  ", emptyList(), history).sites.isEmpty())
    }

    @Test fun `a bookmark beats a visit that matches as well`() {
        val own = Omni.find("speed", listOf(SiteLink("Speed notes", "https://notes.example/a")), listOf(SiteLink("Speed diary", "https://diary.example/a")))
        assertEquals(listOf("https://notes.example/a", "https://diary.example/a"), own.sites.map { it.url })
    }

    @Test fun `past searches, newest first and each once`() {
        val h = listOf("https://www.google.com/search?q=rain+boots", "https://news.example/", "https://duckduckgo.com/?q=Rain+Boots", "https://duckduckgo.com/?q=tea").map { SiteLink("", it) }
        assertEquals(listOf("rain boots", "tea"), Omni.recent(h)); assertEquals(listOf("rain boots"), Omni.recent(h, 1)); assertTrue(Omni.recent(emptyList()).isEmpty())
    }

    @Test fun `reads what was searched for`() {
        assertEquals("green tea & milk", Omni.searched("https://www.google.com/search?hl=en&q=green+tea+%26+milk"))
        assertNull(Omni.searched("https://duckduckgo.com/about"))
        assertNull(Omni.searched("https://shop.example/?q=tea"))
        // What's typed already isn't offered again.
        assertTrue(Omni.find("test", emptyList(), history).searches.isEmpty())
    }

    @Test fun `colours move along with typing`() {
        val m = JsPaint.read("const a = 'x'; // note")
        val before = (0 until m.size).map { m.from(it) to m.to(it) }
        val after = m.moved(6, 0, 3).let { n -> (0 until n.size).map { n.from(it) to n.to(it) } }
        assertEquals(before.first(), after.first())
        assertEquals(before.last().first + 3 to before.last().second + 3, after.last())
        val gone = m.moved(0, 14, 0)
        for (i in 0 until gone.size) assertTrue(gone.from(i) in 0..gone.to(i))
    }
}
