package com.zr.securify

import com.zr.securify.data.Note
import com.zr.securify.data.NoteBook
import com.zr.securify.data.NoteLook
import com.zr.securify.data.NotePic
import com.zr.securify.data.NoteSteps
import com.zr.securify.data.NoteText
import com.zr.securify.data.NoteText.Companion.DOT
import com.zr.securify.data.NoteText.Companion.PIC
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesTest {
    private val bold = NoteLook(bold = true)
    private val red = NoteLook(color = 0xFFE5484D.toInt(), size = 135)
    private val pic = NotePic("/data/app/files/note_1.jpg", 800, 600, 60)
    private fun plain(t: String) = NoteText.of(t)
    private fun NoteText.looksOf(part: String) = text.indexOf(part).let { looks.subList(it, it + part.length).toSet() }

    @Test fun typingKeepsEveryLettersLook() {
        val n = plain("one two three").look(4, 7) { it.copy(bold = true) }
        // A keyboard hands over the whole word again for each letter.
        val more = n.typed(4, 3, "twos", bold)
        assertEquals("one twos three", more.text); assertEquals(setOf(bold), more.looksOf("twos")); assertEquals(setOf(NoteLook.PLAIN), more.looksOf(" three"))
        // A correction in the middle leaves both ends alone.
        val fixed = plain("teh end").look(0, 1) { it.copy(italic = true) }.typed(0, 3, "the", NoteLook.PLAIN)
        assertTrue(fixed.looks[0].italic); assertFalse(fixed.looks[1].italic); assertEquals("the end", fixed.text)
        assertEquals("one  three", n.typed(4, 3, "", bold).text)
        // What's typed never becomes a picture.
        assertNull(plain("a").typed(1, 0, "b", NoteLook(pic = pic)).looks[1].pic)
    }

    @Test fun aNoteThatHangsOnAPage() {
        val pin = com.zr.securify.data.NotePin("shop.test/cart", tag = "input", id = "code", label = "Gift code", css = "#code", field = true, dx = -12, dy = 30, small = true)
        val n = Note("n1", "shop.test", plain("A"), 5, 6, pin)
        assertEquals(listOf(n), Note.listFromJson(Note.listToJson(listOf(n)))); assertNull(Note.listFromJson(Note.listToJson(listOf(n.copy(pin = null))))!![0].pin)
        assertEquals("shop.test/cart", com.zr.securify.data.NotePin.pageOf("https://www.shop.test/cart/?id=4#top"))
        assertTrue(pin.fits("https://shop.test/cart?b=2")); assertFalse(pin.fits("https://shop.test/")); assertTrue(pin.copy(all = true).fits("https://shop.test/"))
        assertEquals("Gift code", pin.title); assertEquals("A box to type in", pin.copy(label = "").title); assertEquals("A link", pin.copy(label = "", field = false, tag = "a").title)
        // On another site there's nothing for it to hang on.
        assertNull(n.movedTo("b.test").pin); assertEquals(n, n.movedTo("shop.test"))
        val book = NoteBook(FakePrefs()); book.put(n); assertEquals(listOf(n), book.pinnedOn("https://www.shop.test/cart")); assertTrue(book.pinnedOn("https://shop.test/").isEmpty() && book.pinnedOn("https://b.test/cart").isEmpty())
        book.pin("n1") { it.copy(dx = 4) }; assertEquals(4, book.note("n1")!!.pin!!.dx); assertEquals(6, book.note("n1")!!.time); book.pin("n1") { null }; assertNull(book.note("n1")!!.pin)
        // Words from a page are only words, and cut short.
        val got = com.zr.securify.ui.PinWords.read("""{"tag":"input","label":"${"x".repeat(200)}","field":true}""", "https://a.test/b"); assertEquals(80, got!!.label.length); assertTrue(got.field); assertEquals("a.test/b", got.page)
        assertNull(com.zr.securify.ui.PinWords.read("nonsense", "https://a.test/")); assertNull(com.zr.securify.ui.PinWords.read("{}", "https://a.test/"))
    }

    @Test fun nextLettersLook() {
        val n = NoteText.of("Title", red).put(5, 0, NoteText.of("\nplain"))
        assertEquals(red, n.lookAt(5)); assertEquals(red, n.lookAt(2)); assertEquals(NoteLook.PLAIN, n.lookAt(6))
        // A new line after a title goes on in its colour, but not in its size.
        assertEquals(red.copy(size = 0), NoteText.of("Title\n", red).lookAt(6))
        assertEquals(NoteLook.PLAIN, plain("").lookAt(0))
        assertEquals(bold, NoteText.of("ab", bold).lookAt(0))
    }

    @Test fun whatTheButtonsShow() {
        val n = plain("one two").look(0, 7) { it.copy(bold = true) }.look(0, 3) { it.copy(color = 5, size = 175) }
        assertEquals(NoteLook(bold = true, color = 5, size = 175), n.shared(0, 3))
        assertEquals(bold, n.shared(0, 7)); assertEquals(NoteLook.PLAIN, n.shared(3, 3))
    }

    @Test fun lists() {
        val n = plain("milk\neggs\nbread")
        val on = n.list(0, 9)
        assertEquals("${DOT}milk\n${DOT}eggs\nbread", on.now.text); assertEquals(DOT.length to 9 + 2 * DOT.length, on.from to on.to)
        assertTrue(on.now.isItem(6)); assertFalse(on.now.isItem(on.now.text.length))
        assertEquals(n, on.now.list(on.from, on.to).now)
        // Enter goes on with it, and an empty item ends it.
        val typed = plain("${DOT}milk\n"); val next = typed.entered(typed.text.length)!!
        assertEquals("${DOT}milk\n$DOT", next.now.text); assertEquals(next.now.text.length, next.from)
        val twice = next.now.put(next.from, 0, plain("\n")); val out = twice.entered(twice.text.length)!!
        assertEquals("${DOT}milk\n", out.now.text); assertEquals(out.now.text.length, out.from)
        assertNull(plain("milk\n").entered(5)); assertNull(plain("").entered(0)); assertEquals(DOT, plain("").list(0, 0).now.text)
    }

    @Test fun picturesGetALine() {
        val n = plain("before after").pictures(6, 7, listOf(pic, pic.copy(share = 30)))
        assertEquals("before\n$PIC\n$PIC\nafter", n.now.text); assertEquals(listOf(60, 30), n.now.pics.map { it.share })
        assertEquals("after", n.now.text.substring(n.from))
        assertEquals("$PIC\n", plain("").pictures(0, 0, listOf(pic)).now.text)
        assertEquals("a\n$PIC\nb", plain("a\n\nb").pictures(2, 2, listOf(pic)).now.text)
        // They can't be given a look, and two of the same stay two.
        assertEquals(n.now.pics, n.now.look(0, n.now.text.length) { it.copy(bold = true) }.pics)
        val two = NoteText("$PIC$PIC", listOf(NoteLook(pic = pic), NoteLook(pic = pic))); assertEquals(2, two.runs.size); assertEquals(two, NoteText.read(two.write()))
    }

    @Test fun savedAndReadAgain() {
        val body = plain("Title\nsome bold and red\n").look(0, 5) { it.copy(size = 175, under = true) }.look(11, 15) { it.copy(bold = true, italic = true, strike = true) }.look(20, 23) { it.copy(color = -12345, back = 0xFFFFE066.toInt()) }
            .let { it.pictures(it.text.length, it.text.length, listOf(pic)).now }
        val list = listOf(Note("n1", "example.com", body, 5, 9), Note("n2", "", plain("just words"), 6, 7))
        assertEquals(list, Note.listFromJson(Note.listToJson(list)))
        assertFalse(JSONObject(Note.listToJson(listOf(list[1])).drop(1).dropLast(1)).has("r"))
        assertNull(Note.listFromJson("not a list")); assertNull(Note.listFromJson(null)); assertEquals(emptyList<Note>(), Note.listFromJson("[]"))
        // Something odd in it loses at most a look.
        assertEquals("abc", NoteText.read(JSONObject("""{"t":"abc","r":[[2,1],[900,2],"x"]}""")).text)
        assertEquals("ab", NoteText.read(JSONObject().put("t", "a${PIC}b")).text)
    }

    @Test fun inTheList() {
        val n = plain("\n\n${DOT}Shopping  \nmilk and\n\neggs").look(15, 20) { it.copy(bold = true) }.pictures(0, 0, listOf(pic)).now
        assertEquals("Shopping", n.title); assertEquals("milk and\neggs", n.rest().text); assertEquals(1, n.pics.size); assertFalse(n.blank)
        assertTrue(plain(" \n ").blank); assertEquals("", plain("").title); assertEquals("", plain("only this").rest().text)
        assertEquals(10, plain("a\n" + "b".repeat(50)).rest(10).text.length)
        val a = Note("a", "example.com", plain("Milk"), 1, 1); val b = Note("b", "", plain("eggs"), 2, 2)
        assertEquals(listOf(a), NoteBook.search(listOf(a, b), " milk ")); assertEquals(listOf(a), NoteBook.search(listOf(a, b), "example")); assertEquals(listOf(a, b), NoteBook.search(listOf(a, b), " "))
    }

    @Test fun whichSite() {
        assertEquals("example.com", Note.siteOf("https://www.example.com/a?b")); assertEquals("example.com", Note.siteOf("https://m.example.com/"))
        assertEquals("example.co.uk", Note.siteOf("http://shop.example.co.uk")); assertEquals("me.github.io", Note.siteOf("https://me.github.io/x"))
        assertEquals("192.168.1.5", Note.siteOf("http://192.168.1.5:8080/")); assertEquals("localhost", Note.siteOf("http://localhost:3000"))
        assertEquals("", Note.siteOf("about:blank")); assertEquals("", Note.siteOf(""))
    }

    @Test fun backAndForth() {
        val s = NoteSteps(plain("")); assertFalse(s.canUndo)
        s.add(plain("a"), 1, true, 1000); s.add(plain("ab"), 2, true, 1300); s.add(NoteText.of("ab", bold), 2, false, 1500); s.add(NoteText.of("abc", bold), 3, true, 1600)
        assertEquals(NoteText.of("ab", bold), s.undo()!!.now); assertEquals(plain("ab"), s.undo()!!.now); assertEquals("", s.undo()!!.now.text); assertNull(s.undo())
        assertEquals("ab", s.redo()!!.now.text); s.add(plain("x"), 1, true, 5000); assertFalse(s.canRedo); assertEquals("ab", s.undo()!!.now.text)
        for (i in 0..300) s.add(plain("$i"), 1, false, 9000L + i); var n = 0; while (s.undo() != null) n++; assertEquals(99, n)
    }
}
