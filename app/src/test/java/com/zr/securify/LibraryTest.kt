package com.zr.securify

import com.zr.securify.data.BookmarkFolder
import com.zr.securify.data.Library
import com.zr.securify.data.SiteLink
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class LibraryTest {
    private val sp = FakePrefs()
    private val lib = Library(sp)
    private val marks get() = lib.bookmarks.map { it.url.takeLast(1) + it.folder }

    @Before fun begin() {
        lib.folders += listOf(BookmarkFolder("f", "News"), BookmarkFolder("g", "Inside", "f"), BookmarkFolder("h", "Work"))
        lib.bookmarks += listOf("a" to "", "b" to "", "c" to "f", "d" to "g", "e" to "").map { (n, f) -> SiteLink(n, "https://$n", 1, folder = f) }
        lib.history += listOf("https://ddg.test/1", "https://duckduckgo.com/?q=Tea", "https://ddg.test/2", "https://duckduckgo.com/?q=tea&ia=web").map { SiteLink("", it, 1) }
    }

    @Test fun severalMoveTogetherAndComeBack() {
        val was = lib.keepsake()
        // The ones that are there already, and a folder into itself, are no move.
        assertEquals(3, lib.moveMany(setOf("https://a", "https://e", "https://c"), setOf("h"), "f"))
        assertEquals(listOf("b", "af", "ef", "cf", "dg"), marks); assertEquals("f", lib.folder("h")!!.parent)
        assertEquals(0, lib.moveMany(emptySet(), setOf("f"), "g")); assertEquals("", lib.folder("f")!!.parent)
        lib.back(was, folders = true); assertEquals(listOf("a", "b", "cf", "dg", "e"), marks); assertEquals(was.folders, lib.folders.toList())
        // It's saved that way too.
        assertEquals(marks, Library(sp).apply { reload() }.bookmarks.map { it.url.takeLast(1) + it.folder })
    }

    @Test fun severalGoTogetherAndComeBack() {
        val was = lib.keepsake()
        lib.removeMany(setOf("https://b"), setOf("f")); assertEquals(listOf("a", "e"), marks); assertEquals(listOf("h"), lib.folders.map { it.id })
        // What was added meanwhile stays.
        lib.bookmarks.add(SiteLink("z", "https://z", 1)); lib.back(was)
        assertEquals(listOf("a", "b", "cf", "dg", "e", "z"), marks); assertEquals(setOf("f", "g", "h"), lib.folders.map { it.id }.toSet())
    }

    @Test fun historyGoesAndComesBackWhereItWas() {
        val was = lib.history.toList()
        val gone = lib.forgetSearch("TEA"); assertEquals(2, gone.size); assertEquals(listOf("1", "2"), lib.history.map { it.url.takeLast(1) })
        lib.putBack(gone); assertEquals(was, lib.history.toList())
        lib.putBack(lib.removeHistory(setOf(was[0].url, was[2].url)).also { assertEquals(2, lib.history.size) }); assertEquals(was, lib.history.toList())
    }
}
