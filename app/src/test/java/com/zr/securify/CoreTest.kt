package com.zr.securify

import com.zr.securify.browser.Axis
import com.zr.securify.browser.LayoutPreset
import com.zr.securify.browser.Layouts
import com.zr.securify.browser.PaneNode
import com.zr.securify.browser.SplitNode
import com.zr.securify.core.SavedPrefs
import com.zr.securify.core.UrlUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlTest {
    private val ddg = "https://duckduckgo.com/?q=%s"

    @Test fun addressGetsHttps() = assertEquals("https://example.com", UrlUtil.fromInput("example.com", ddg))
    @Test fun localGetsHttp() = assertEquals("http://192.168.1.1", UrlUtil.fromInput("192.168.1.1", ddg))
    @Test fun wordsAreSearched() = assertEquals("https://duckduckgo.com/?q=hello+world", UrlUtil.fromInput("hello world", ddg))
    @Test fun schemeKept() = assertEquals("http://a.b/c", UrlUtil.fromInput(" http://a.b/c ", ddg))
    @Test fun hostDropsWww() = assertEquals("example.com", UrlUtil.host("https://www.example.com:8080/a?b"))
    @Test fun emptyStaysEmpty() = assertEquals("", UrlUtil.fromInput("   ", ddg))
}

class LayoutTest {
    @Test fun presetsHaveEnoughPanes() {
        val ids = List(6) { "p$it" }
        for (p in LayoutPreset.entries) assertEquals(p.count, Layouts.build(p, ids).panes.size)
    }

    @Test fun splitAndRemove() {
        var root = Layouts.split(PaneNode("a"), "a", "b", Axis.HORIZONTAL)
        assertEquals(listOf("a", "b"), root.panes)
        root = Layouts.split(root, "a", "c", Axis.HORIZONTAL, before = true)
        assertEquals(listOf("c", "a", "b"), root.panes)
        root = Layouts.remove(root, "a")
        root = Layouts.remove(root, "b")
        assertTrue(root is PaneNode)
    }

    @Test fun draggingToTheEdgeCloses() {
        assertEquals(0.0, Layouts.closing(0.5, 1.0, 0.05), 1e-9)
        assertEquals(0.0, Layouts.closing(0.12, 1.0, 0.05), 1e-9)
        assertTrue(Layouts.closing(0.09, 1.0, 0.05).let { it < 0 && it > -1 })
        assertEquals(-1.0, Layouts.closing(0.04, 1.0, 0.05), 1e-9)
        assertEquals(-1.0, Layouts.closing(-0.3, 1.0, 0.05), 1e-9)
        assertEquals(1.0, Layouts.closing(0.97, 1.0, 0.05), 1e-9)
        // Between two of many panes, only the two beside the divider count.
        assertEquals(1.0, Layouts.closing(0.19, 0.2, 0.05), 1e-9)
        assertEquals(0.0, Layouts.closing(0.1, 0.2, 0.05), 1e-9)
    }

    @Test fun resizeKeepsMinimum() {
        val s = Layouts.build(LayoutPreset.COLUMNS2, listOf("a", "b")) as SplitNode
        Layouts.resize(s, 0, 0.9)
        val share = s.weights[1] / s.weights.sum()
        assertTrue(share >= 0.119)
    }

    @Test fun gridNames() {
        val names = Layouts.positionNames(Layouts.build(LayoutPreset.GRID2X2, listOf("a", "b", "c", "d")))
        assertEquals("Top left", names["a"])
        assertEquals("Bottom right", names["d"])
    }
}

class SavedPrefsTest {
    @Test fun readsFlutterList() {
        val raw = SavedPrefs.JSON_LIST_PREFIX + "[\"a\",\"b\"]"
        assertEquals(listOf("a", "b"), SavedPrefs.decode(raw))
    }

    @Test fun readsFlutterDouble() = assertEquals(1.5, SavedPrefs.decode(SavedPrefs.DOUBLE_PREFIX + "1.5"))
    @Test fun plainValuesPass() = assertEquals(true, SavedPrefs.decode(true))
}
