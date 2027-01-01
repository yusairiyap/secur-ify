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
        assertTrue(Shortcut.entries.all { s -> s.combos.isNotEmpty() && s.combos.first().text.split(" + ").none { it.isEmpty() } })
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
