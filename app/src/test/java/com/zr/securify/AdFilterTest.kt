package com.zr.securify

import com.zr.securify.net.AdFilter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AdFilterTest {
    @get:Rule val dir = TemporaryFolder()

    @After fun reset() = AdFilter.read(emptyList(), "")

    private fun use(vararg lists: String, custom: String = "") =
        AdFilter.read(lists.map { text -> dir.newFile().apply { writeText(text) } }, custom)

    private fun blocked(url: String, page: String = "news.example", kind: Int = AdFilter.T_SCRIPT) = AdFilter.shouldBlock(url, page, kind)

    @Test fun blocksHostsAndPaths() {
        use("[Adblock Plus 2.0]\n! a comment\n||ads.example^\n/banner/advert_\n")
        assertTrue(blocked("https://ads.example/a.js"))
        assertTrue(blocked("https://cdn.ads.example/a.js"))
        assertFalse(blocked("https://notads.example/a.js"))
        assertTrue(blocked("https://cdn.example/banner/advert_1.js"))
        assertFalse(blocked("https://cdn.example/app.js"))
    }

    @Test fun exceptionsInAnotherListWin() {
        use("||ads.example^\n||track.example^\n", "@@||ads.example/ok.js\n||track.example^\$badfilter\n")
        assertTrue(blocked("https://ads.example/a.js"))
        assertFalse(blocked("https://ads.example/ok.js"))
        assertFalse(blocked("https://track.example/a.js"))
    }

    /** Words, classes and ids are read by hand because patterns are slow on a phone. The patterns say what's right. */
    @Test fun readsWordsLikeThePatternsDid() {
        val words = Regex("[a-z0-9%]{2,}")
        fun token(p: String): String? {
            var best: String? = null
            for (m in words.findAll(p)) {
                if (p.getOrNull(m.range.first - 1) == '*' || p.getOrNull(m.range.last + 1) == '*') continue
                if (best == null || m.value.length > best.length) best = m.value
            }
            return best
        }
        val named = Regex("([.#])([A-Za-z_][A-Za-z0-9_-]*)")
        fun key(s: String): String? {
            val m = named.find(s) ?: return null
            val before = s.substring(0, m.range.first)
            if (before.contains(":not(") && !before.substringAfterLast(":not(").contains(')')) return null
            return (if (m.groupValues[1] == ".") "c:" else "i:") + m.groupValues[2]
        }
        val random = java.util.Random(7)
        val bits = listOf("a", "b7", "ads", "%2f", "*", "^", "/", ".", "#", "-", "_", "Z", ":not(", ")", " ", "9", "[x=", "é")
        repeat(20_000) {
            val s = (0..random.nextInt(9)).joinToString("") { bits[random.nextInt(bits.size)] }
            assertEquals(s, token(s), AdFilter.bestToken(s))
            assertEquals(s, key(s), AdFilter.keyOf(s))
        }
    }

    @Test fun yourOwnRulesCount() {
        // The list has no line break at its end, which must not join it to the next text.
        use("||ads.example^", custom = "||mine.example^\nshop.example##.promo")
        assertTrue(blocked("https://ads.example/a.js"))
        assertTrue(blocked("https://mine.example/a.js"))
        assertTrue(AdFilter.siteCss("shop.example").contains(".promo"))
    }

    @Test fun hidesPartsOnlyWhereAsked() {
        use("shop.example##.promo\nshop.example#@#.kept\n##.kept\n##.sponsor\n")
        assertTrue(AdFilter.siteCss("www.shop.example").contains(".promo"))
        assertFalse(AdFilter.siteCss("other.example").contains(".promo"))
        assertTrue(AdFilter.genericCss("other.example", listOf("c:kept", "c:sponsor")).contains(".kept"))
        val shop = AdFilter.genericCss("shop.example", listOf("c:kept", "c:sponsor"))
        assertFalse(shop.contains(".kept"))
        assertTrue(shop.contains(".sponsor"))
    }

    @Test fun pageScriptsAreFoundForTheirSite() {
        use("shop.example##+js(set-constant, adsOn, false)\n")
        assertNotNull(AdFilter.siteScript(AdFilter.site("shop.example")))
        assertNull(AdFilter.siteScript(AdFilter.site("other.example")))
    }

    @Test fun readsOddLines() {
        use("||one.example^\r\n\r\n||${"x".repeat(9000)}.example^\r\n||two.example^\r\n")
        assertTrue(blocked("https://one.example/a.js"))
        assertTrue(blocked("https://two.example/a.js"))
    }

    @Test fun aNewSetReplacesTheOldOne() {
        use("||one.example^\n")
        assertTrue(blocked("https://one.example/a.js"))
        use("||two.example^\n")
        assertFalse(blocked("https://one.example/a.js"))
        assertEquals(1, AdFilter.ruleCount)
    }

    @Test fun aLotOfRulesTakeLittleMemory() {
        fun used(): Long { repeat(3) { System.gc(); Thread.sleep(40) }; return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } }
        val before = used()
        use(buildString { for (i in 0 until 200_000) append("||host$i.example^\$third-party\n") })
        // Java may put a clean-up off, and then this test's own leftovers count too. Memory that's really held never goes away.
        var grew = (used() - before) / 1_000_000
        repeat(10) { if (grew >= 15) { Thread.sleep(200); grew = (used() - before) / 1_000_000 } }
        assertTrue(blocked("https://host199999.example/a.js"))
        // An object for each rule took about 50 MB here, which crashed the app.
        assertTrue("grew by $grew MB", grew < 15)
    }
}
