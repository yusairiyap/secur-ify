package com.zr.securify

import com.zr.securify.data.BookmarkFile
import com.zr.securify.data.BookmarkFile.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarkFileTest {
    private val chrome = """
        <!DOCTYPE NETSCAPE-Bookmark-file-1>
        <META HTTP-EQUIV="Content-Type" CONTENT="text/html; charset=UTF-8">
        <TITLE>Bookmarks</TITLE>
        <H1>Bookmarks</H1>
        <DL><p>
            <DT><H3 ADD_DATE="1700000000" PERSONAL_TOOLBAR_FOLDER="true">Bookmarks bar</H3>
            <DL><p>
                <DT><A HREF="https://example.com/" ADD_DATE="1700000001" ICON="data:x">Example &amp; Co</A>
                <DT><H3>Work</H3>
                <DL><p>
                    <DT><A HREF="https://github.com">GitHub</A>
                    <DT><A HREF="javascript:alert(1)">Not a page</A>
                </DL><p>
            </DL><p>
            <DT><A HREF="https://news.ycombinator.com">HN</A>
        </DL><p>
    """.trimIndent()

    @Test fun readsFoldersAndLinks() {
        val root = BookmarkFile.read(chrome)
        assertEquals(2, root.children.size)
        val bar = root.children[0] as Node.Folder
        assertEquals("Bookmarks bar", bar.name)
        val first = bar.children[0] as Node.Link
        assertEquals("Example & Co", first.title)
        assertEquals("https://example.com/", first.url)
        assertEquals(1700000001000L, first.time)
        val work = bar.children[1] as Node.Folder
        assertEquals("Work", work.name)
        assertEquals(1, work.children.size)
        assertEquals("HN", (root.children[1] as Node.Link).title)
        assertEquals(3, BookmarkFile.count(root))
    }

    @Test fun writeThenReadGivesTheSameTree() {
        val tree = Node.Folder(
            "Bookmarks",
            listOf(
                Node.Folder("Recipes <best>", listOf(Node.Link("Soup \"hot\"", "https://a.example/soup?x=1&y=2", 1_700_000_000_000L))),
                Node.Link("Top", "https://b.example", null),
            ),
        )
        val html = BookmarkFile.write(tree)
        assertTrue(html.startsWith("<!DOCTYPE NETSCAPE-Bookmark-file-1>"))
        val back = BookmarkFile.read(html)
        val folder = back.children[0] as Node.Folder
        assertEquals("Recipes <best>", folder.name)
        val soup = folder.children[0] as Node.Link
        assertEquals("Soup \"hot\"", soup.title)
        assertEquals("https://a.example/soup?x=1&y=2", soup.url)
        assertEquals(1_700_000_000_000L, soup.time)
        assertEquals("Top", (back.children[1] as Node.Link).title)
    }
}
