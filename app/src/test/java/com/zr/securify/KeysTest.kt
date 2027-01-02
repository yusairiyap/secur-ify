package com.zr.securify

import android.view.KeyEvent
import com.zr.securify.ui.Shortcut
import com.zr.securify.ui.TabSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeysTest {
    @Test
    fun shortcutsStartHiddenInTheMenu() {
        val h = com.zr.securify.data.MenuHiding
        // Nothing saved, or a menu saved before the item existed.
        assertEquals(setOf("shortcuts", "translate", "videoPlayer"), h.read(emptySet()))
        assertEquals(setOf("print", "shortcuts", "translate", "videoPlayer"), h.read(setOf("print")))
        // Shown stays shown, hidden stays hidden, and a reset hides it again without saving anything.
        assertEquals(setOf("print"), h.read(h.write(setOf("print"))))
        assertEquals(setOf("print", "shortcuts"), h.read(h.write(setOf("print", "shortcuts"))))
        assertEquals(emptySet<String>(), h.write(h.OFF))
    }

    @Test
    fun newMenuItemsKeepTheirPlace() {
        val all = com.zr.securify.ui.MenuItems.all.map { it.id }
        // An order saved before dark mode was added, with Exit moved to the top.
        val saved = listOf("exit") + all.filter { it != "dark" && it != "exit" }
        val now = com.zr.securify.ui.MenuItems.ordered(saved).map { it.id }
        assertEquals("exit", now.first())
        assertEquals("desktop", now[now.indexOf("dark") - 1])
        assertEquals(all, com.zr.securify.ui.MenuItems.ordered(emptyList()).map { it.id })
        assertEquals(all.toSet(), now.toSet())
        assertEquals(all.size, now.size)
    }

    @Test fun viewerKeysDontClash() {
        val v = com.zr.securify.ui.ViewKey
        val all = com.zr.securify.ui.ViewKey.entries.flatMap { it.combos.toList() }
        assertEquals(all.size, all.toSet().size)
        assertEquals(com.zr.securify.ui.ViewKey.NEXT, v.of(KeyEvent.KEYCODE_DPAD_RIGHT, false, false, false))
        assertEquals(com.zr.securify.ui.ViewKey.LAST, v.of(KeyEvent.KEYCODE_MEDIA_PREVIOUS, false, false, false))
        assertEquals(com.zr.securify.ui.ViewKey.SKIP, v.of(KeyEvent.KEYCODE_DPAD_RIGHT, false, true, false))
        // Every key in the list has a name to show.
        assertEquals(emptyList<String>(), com.zr.securify.ui.ViewKey.entries.filter { it.combos.first().text.isBlank() || it.combos.first().text.endsWith("+ ") }.map { it.name })
    }

    @Test
    fun filesHaveKeysOfTheirOwn() {
        val k = com.zr.securify.ui.FileKey
        val all = com.zr.securify.ui.FileKey.entries.flatMap { it.combos.toList() }
        assertEquals(all.size, all.toSet().size)
        assertTrue(all.all { it.text.substringAfterLast(" + ").isNotEmpty() || it.key == KeyEvent.KEYCODE_NUMPAD_ENTER || it.key == KeyEvent.KEYCODE_DPAD_UP })
        assertEquals(com.zr.securify.ui.FileKey.ALL, k.of(KeyEvent.KEYCODE_A, true, false, false))
        assertEquals(com.zr.securify.ui.FileKey.DELETE, k.of(KeyEvent.KEYCODE_FORWARD_DEL, false, false, false))
        assertEquals(com.zr.securify.ui.FileKey.UP, k.of(KeyEvent.KEYCODE_DEL, false, false, false))
        // The browser's own, which go on working there.
        assertNull(k.of(KeyEvent.KEYCODE_T, true, false, false))
        assertNull(k.of(KeyEvent.KEYCODE_A, false, false, false))
    }

    @Test
    fun aTurnedWheelGlidesTheSameOnAnyScreen() {
        val g = com.zr.securify.ui.Glide
        fun after(frame: Long) = generateSequence(0L to 1f) { (t, left) -> t + frame to left * (1f - g.share(frame)) }.first { it.first >= 100_000_000L }.second
        assertEquals(after(20_000_000L), after(10_000_000L), 0.001f)
        assertEquals(0f, g.share(0L), 0f)
        assertTrue(g.share(16_666_667L) in 0.2f..0.4f)
    }

    private fun of(key: Int, ctrl: Boolean = false, shift: Boolean = false, alt: Boolean = false) = Shortcut.of(key, ctrl, shift, alt)

    @Test
    fun noTwoShortcutsShareKeys() {
        val all = Shortcut.entries.flatMap { it.combos.toList() }
        assertEquals(all.size, all.toSet().size)
        assertTrue(Shortcut.entries.all { s -> s.combos.all { c -> c.text.split(" + ").none { it.isEmpty() } } })
    }

    private val none = com.zr.securify.ui.Binds()
    private fun line(s: String) = com.zr.securify.ui.Trigger.line(s)
    private fun keys(key: Int, ctrl: Boolean = false, shift: Boolean = false, alt: Boolean = false) = com.zr.securify.ui.Trigger.of(com.zr.securify.ui.Combo(key, ctrl, shift, alt))
    private fun mouse(what: String, ctrl: Boolean = false) = com.zr.securify.ui.Trigger(com.zr.securify.ui.By.MOUSE, what, ctrl)

    @Test
    fun whatComesWithIt() {
        assertEquals(Shortcut.BACK, none.of(line("L"))); assertEquals(Shortcut.RELOAD, none.of(line("UD"))); assertEquals(Shortcut.CLOSE_TAB, none.of(line("DR")))
        assertEquals(Shortcut.BACK, none.of(mouse("back"))); assertEquals(Shortcut.GLIDE, none.of(mouse("middle"))); assertEquals(Shortcut.ZOOM_IN, none.of(mouse("wheelUp", ctrl = true)))
        assertEquals(Shortcut.RESET, none.of(keys(KeyEvent.KEYCODE_X, ctrl = true, shift = true))); assertEquals(Shortcut.CLEAR_SITE, none.of(keys(KeyEvent.KEYCODE_FORWARD_DEL, ctrl = true, shift = true)))
        assertNull(none.of(line("LRLR"))); assertNull(none.of(mouse("wheelUp")))
        // Each saved form reads back as the same thing, and nothing it comes with is refused.
        for (t in com.zr.securify.ui.Binds.MADE.keys) { assertEquals(t, com.zr.securify.ui.Trigger.read(t.id)); assertTrue(t.text, t.text.isNotBlank()); if (t.by != com.zr.securify.ui.By.KEYS) assertNull(t.text, t.refused) }
        for (bad in listOf("", "k.5", "x.c.48", "k.zz.48", "g..")) assertNull(bad, com.zr.securify.ui.Trigger.read(bad))
    }

    @Test
    fun theirOwnKeysWin() {
        val f9 = keys(KeyEvent.KEYCODE_F9)
        var b = com.zr.securify.ui.Binds(none.with(f9, Shortcut.CLEAR_HISTORY))
        assertEquals(Shortcut.CLEAR_HISTORY, b.of(f9)); assertEquals(listOf(f9), b.waysTo(Shortcut.CLEAR_HISTORY))
        // What did something else does this now, and only this.
        b = com.zr.securify.ui.Binds(b.with(line("L"), Shortcut.RESET)); assertEquals(Shortcut.RESET, b.of(line("L"))); assertEquals(line("L"), b.waysTo(Shortcut.RESET).first()); assertTrue(line("L") !in b.waysTo(Shortcut.BACK))
        // Switched off, and back to how it came, which leaves nothing saved.
        b = com.zr.securify.ui.Binds(b.with(line("R"), null)); assertNull(b.of(line("R"))); assertEquals(2, b.changedIn(com.zr.securify.ui.By.LINE))
        assertEquals(mapOf(f9.id to "CLEAR_HISTORY"), b.reset(com.zr.securify.ui.By.LINE)); assertEquals(b.changed - line("R").id, b.with(line("R"), Shortcut.FORWARD))
        // Something only a newer version can do leaves what it came with.
        assertEquals(Shortcut.BACK, com.zr.securify.ui.Binds(mapOf(line("L").id to "FLY")).of(line("L")))
        // Ctrl with 1 to 8 goes together.
        assertEquals(Shortcut.PICK_TAB, none.of(com.zr.securify.ui.Combo(KeyEvent.KEYCODE_4, true, false, false)))
    }

    @Test
    fun whatCantBeUsed() {
        assertTrue(keys(KeyEvent.KEYCODE_A).refused != null); assertTrue(keys(KeyEvent.KEYCODE_A, shift = true).refused != null); assertTrue(keys(KeyEvent.KEYCODE_C, ctrl = true).refused != null)
        assertTrue(keys(KeyEvent.KEYCODE_CTRL_LEFT, ctrl = true).refused != null); assertTrue(mouse("wheelDown").refused != null); assertTrue(line("LRLRL").refused != null)
        assertNull(keys(KeyEvent.KEYCODE_F9).refused); assertNull(keys(KeyEvent.KEYCODE_Q, alt = true).refused); assertNull(mouse("wheelDown", ctrl = true).refused); assertNull(line("LRLR").refused)
        assertTrue(mouse("middle").fits(Shortcut.GLIDE)); assertTrue(!mouse("back").fits(Shortcut.GLIDE)); assertTrue(!line("L").fits(Shortcut.GLIDE))
    }

    @Test
    fun aDrawnLineIsReadByItsTurns() {
        fun draw(vararg p: Pair<Float, Float>): String { val s = com.zr.securify.ui.Strokes(24f); s.start(0f, 0f); var at = 0f to 0f; for (to in p) { for (i in 1..20) s.move(at.first + (to.first - at.first) * i / 20, at.second + (to.second - at.second) * i / 20); at = to }; return s.drawn }
        assertEquals("L", draw(-200f to 12f)); assertEquals("DR", draw(5f to 180f, 200f to 190f)); assertEquals("UD", draw(6f to -160f, 0f to 20f))
        // Hardly moved, or slanting all the way, it's nothing.
        assertEquals("", draw(10f to 9f)); assertEquals("", draw(200f to 200f))
    }

    @Test
    fun theStripScrollsToATab() {
        fun by(i: Int, now: Float, count: Int = 20) = com.zr.securify.ui.stripScroll(i, count, 100f, now, 500f, 28f)
        assertEquals(0f, by(2, 0f)); assertEquals(0f, by(4, 0f))
        // Just past the end, with a bit of the next one; the last one goes all the way.
        assertEquals(128f, by(5, 0f)); assertEquals(1500f, by(19, 0f)); assertEquals(1200f, by(19, 300f))
        assertEquals(-128f, by(3, 400f)); assertEquals(-400f, by(0, 400f)); assertEquals(0f, by(-1, 0f)); assertEquals(0f, by(3, 0f, 4))
        // A strip hardly wider than a tab shows the tab.
        assertEquals(190f, com.zr.securify.ui.stripScroll(2, 9, 100f, 0f, 120f, 28f))
    }

    @Test
    fun severalBookmarksArePickedLikeFiles() {
        val p = com.zr.securify.ui.LinkPicks(); val order = listOf("d:a", "m:1", "m:2", "m:3", "m:4")
        assertTrue(!p.click("m:1", order)); assertTrue(!p.on)
        p.shift = true; assertTrue(p.click("m:3", order)); assertEquals(listOf("m:1", "m:2", "m:3"), p.picked.toList())
        p.shift = false; p.ctrl = true; p.click("m:2", order); p.click("d:a", order); assertEquals(setOf("1", "3"), p.links); assertEquals(setOf("a"), p.dirs)
        // With some picked, a plain click goes on picking.
        p.ctrl = false; assertTrue(p.click("m:4", order)); p.keep(listOf("m:4")); assertEquals(listOf("m:4"), p.picked.toList())
        p.boxed(setOf("m:1", "m:4"), listOf("m:2")); assertEquals(setOf("m:1", "m:4"), p.picked.toSet()); p.all(order); assertEquals(5, p.picked.size); p.all(order); assertTrue(!p.on)
    }

    @Test
    fun keysDoWhatTheyDoOnAComputer() {
        assertEquals(Shortcut.NEW_TAB, of(KeyEvent.KEYCODE_T, ctrl = true))
        assertEquals(Shortcut.REOPEN, of(KeyEvent.KEYCODE_T, ctrl = true, shift = true))
        assertEquals(Shortcut.PICK_TAB, of(KeyEvent.KEYCODE_5, ctrl = true))
        assertEquals(Shortcut.END_TAB, of(KeyEvent.KEYCODE_9, ctrl = true))
        assertEquals(Shortcut.BACK, of(KeyEvent.KEYCODE_DPAD_LEFT, alt = true))
        assertEquals(Shortcut.DEV_TOOLS, of(KeyEvent.KEYCODE_F12))
        assertEquals("Ctrl + Shift + T", Shortcut.REOPEN.combos.first().text)
    }

    @Test
    fun typingIsLeftToThePage() {
        for (k in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
            assertNull(of(k))
            assertNull(of(k, shift = true))
        }
        for (k in listOf(KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_V, KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_Z)) assertNull(of(k, ctrl = true))
        for (k in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) assertNull(of(k))
        assertNull(of(KeyEvent.KEYCODE_ENTER))
        assertNull(of(KeyEvent.KEYCODE_TAB))
    }

    @Test
    fun tabsAreFoundByTitleAddressAndGroup() {
        data class T(val title: String, val url: String, val group: String? = null)
        val tabs = listOf(
            T("Weekly plan", "https://docs.test/news"), T("News today", "https://www.bbc.test/"),
            T("Kotlin docs", "https://kotlinlang.test/", "Work"), T("", "https://news.test/"),
        )
        fun find(q: String) = TabSearch.find(q, tabs) { TabSearch.score(q, it.title, it.url, it.group) }
        assertEquals(tabs, find(" "))
        assertEquals(listOf(tabs[1], tabs[3], tabs[0]), find("news"))
        assertEquals(listOf(tabs[2]), find("work kot"))
        assertEquals(listOf(tabs[1]), find("BBC"))
        assertTrue(find("news kotlin").isEmpty())
        // "www" and "https" are on nearly every address, so they find nothing.
        assertTrue(find("https").isEmpty())
    }
}
