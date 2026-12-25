package com.zr.securify

import com.zr.securify.core.Shared
import com.zr.securify.core.Together
import com.zr.securify.data.BookmarkFolder
import com.zr.securify.data.SavedPage
import com.zr.securify.data.SiteLink
import org.junit.Assert.assertEquals
import org.junit.Test

class SharingTest {
    private fun link(name: String, folder: String = "", time: Long = 1) = SiteLink(name, "https://$name.test/", time, folder = folder)

    @Test fun `folders with the same name in the same place become one`() {
        val mine = Together.Marks(listOf(link("a", "f1"), link("b")), listOf(BookmarkFolder("f1", "Work"), BookmarkFolder("f2", "Docs", "f1")))
        val yours = Together.Marks(
            listOf(link("c", "g1"), link("d", "g2"), link("a", "g1"), link("e", "g3")),
            // The child comes before its parent, and one folder has the ID of another here.
            listOf(BookmarkFolder("g2", "docs", "g1"), BookmarkFolder("g1", "Work"), BookmarkFolder("g3", "Docs"), BookmarkFolder("f1", "Fun")),
        )
        val all = Together.marks(listOf(mine, yours))
        assertEquals(listOf("a" to "f1", "b" to "", "c" to "f1", "d" to "f2", "e" to "g3"), all.list.map { it.title to it.folder })
        assertEquals(listOf("Work" to "", "Docs" to "f1", "Docs" to "", "Fun" to ""), all.folders.map { it.name to it.parent })
        assertEquals(all.folders.size, all.folders.map { it.id }.toSet().size)
    }

    @Test fun `folders that are lost or in a ring lose no bookmark`() {
        val odd = Together.Marks(
            listOf(link("a", "x"), link("b", "r1"), link("c", "gone")),
            listOf(BookmarkFolder("x", "Left", "gone"), BookmarkFolder("r1", "One", "r2"), BookmarkFolder("r2", "Two", "r1")),
        )
        assertEquals(listOf("a" to "x", "b" to "", "c" to ""), Together.marks(listOf(odd)).list.map { it.title to it.folder })
    }

    @Test fun `history is newest first with each page once`() {
        val h = Together.history(listOf(listOf(link("a", time = 9), link("b", time = 3)), listOf(link("b", time = 7), link("c", time = 1))), most = 2)
        assertEquals(listOf("a" to 9L, "b" to 7L), h.map { it.title to it.time })
    }

    @Test fun `the newest copy of a saved page is the one that stays`() {
        val p = Together.pages(listOf(SavedPage("p1", "https://a.test/x#top", "Old", 1, 5), SavedPage("p1", "https://a.test/x", "New", 4, 6), SavedPage("p2", "https://b.test/", "B", 2, 7)))
        assertEquals(listOf("New", "B"), p.map { it.title })
    }

    @Test fun `what's shared is read back, and odd words are skipped`() {
        val set = setOf(Shared.HISTORY, Shared.SIGNINS)
        assertEquals(set, Shared.read(Shared.write(set).toString()))
        assertEquals(setOf(Shared.PAGES), Shared.read("[\"pages\",\"passwords\",3]"))
        assertEquals(emptySet<Shared>(), Shared.read("nope"))
    }
}
