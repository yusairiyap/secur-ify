package com.zr.securify

import com.zr.securify.data.Copies
import com.zr.securify.data.Copies.Look
import com.zr.securify.data.Copies.Pic
import com.zr.securify.data.FileWork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CopiesTest {
    private fun pic(id: String, size: Long, name: String = id, time: Long = 1, star: Boolean = false) = Pic(id, name, "", size, time, star)
    private fun ids(g: List<Copies.Group>) = g.map { it.pics.map { p -> p.id } to it.extra }

    @Test fun theSameFileIsFoundAndOneStays() {
        val all = listOf(pic("a1", 10, "sea (1).jpg", 1), pic("a2", 10, "sea.jpg", 5), pic("b", 10, "other.jpg"), pic("c1", 90, "x.jpg", 9), pic("c2", 90, "x - Copy.jpg", 2), pic("d", 7), pic("e1", 0), pic("e2", 0))
        val read = ArrayList<String>()
        val g = Copies.find(all, { read += it.id; it.id.take(1) }, null)
        // What frees most is on top. The one without "(1)" stays, though it's newer.
        assertEquals(listOf(listOf("c1", "c2") to setOf("c2"), listOf("a2", "a1") to setOf("a1")), ids(g)); assertTrue(g.all { it.exact })
        // A file that's the only one of its size is never read, and neither is an empty one.
        assertEquals(setOf("a1", "a2", "b", "c1", "c2"), read.toSet())
        // A favourite stays, whatever it's called. One that can't be read is no copy.
        assertEquals(listOf(listOf("q (2)", "p") to setOf("p")), ids(Copies.find(listOf(pic("p", 5), pic("q (2)", 5, star = true)), { "same" }, null)))
        assertTrue(Copies.find(listOf(pic("p", 5), pic("q", 5)), { null }, null).isEmpty())
    }

    @Test fun onesThatLookAlikeArentTicked() {
        val look = Look(0b1010L, IntArray(48) { 100 }, 4000, 3000); val small = Look(0b1011L, IntArray(48) { 104 }, 800, 600); val other = Look(-1L, IntArray(48) { 100 }, 4000, 3000)
        val looks = mapOf("big" to look, "small" to small, "copy" to look, "other" to other)
        val g = Copies.find(listOf(pic("small", 50), pic("big", 900), pic("copy", 900, "big (1)", 3), pic("other", 70)), { "k${it.size}" }, { looks[it.id] })
        assertEquals(listOf(listOf("big", "copy", "small") to setOf("copy")), ids(g)); assertFalse(g[0].exact)
    }

    @Test fun whatCountsAsAlike() {
        fun look(w: Int, h: Int, at: (Int, Int) -> Int) = Copies.lookOf(IntArray(w * h) { at(it % w * 100 / w, it / w * 100 / h) or (0xFF shl 24) }, w, h, w * 10, h * 10)
        fun hill(light: Int = 0) = { x: Int, y: Int -> val s = (if (y > 50 + x / 4) 60 else 180 + x / 2) + light; val c = s.coerceIn(0, 255); (c shl 16) or (c / 2 shl 8) or (255 - c) }
        val a = look(72, 48, hill()); assertTrue(Copies.alike(a, look(36, 24, hill()))); assertTrue(Copies.alike(a, look(60, 40, hill(4))))
        // Mirrored, much lighter, another shape or other colours is another picture.
        assertFalse(Copies.alike(a, look(72, 48) { x, y -> hill()(100 - x, y) })); assertFalse(Copies.alike(a, look(72, 48, hill(60)))); assertFalse(Copies.alike(a, look(48, 48, hill())))
        assertFalse(Copies.alike(look(40, 40) { _, _ -> 0xFF0000 }, look(40, 40) { _, _ -> 0x0000FF }))
    }

    @Test fun namesOfCopies() {
        for (n in listOf("a (1).jpg", "a - Copy.png", "a copy 2.png", "a_copy.webp", "Copy of a.jpg")) assertTrue(n, Copies.isNamedCopy(n))
        for (n in listOf("a.jpg", "photocopy.jpg", "2024 (trip).jpg", "IMG_0001.jpg")) assertFalse(n, Copies.isNamedCopy(n))
    }

    @Test fun everyPictureOfAFolder() {
        val root = kotlin.io.path.createTempDirectory("copies").toFile()
        for (p in listOf("a.jpg", "b.txt", "in/c.jpg", "in/deep/d.jpg", ".hidden/e.jpg")) File(root, p).apply { parentFile!!.mkdirs(); writeText(p) }
        fun names(deep: Boolean) = FileWork.every(root, deep) { it.name.endsWith(".jpg") }.map { it.name }.sorted()
        assertEquals(listOf("a.jpg"), names(false)); assertEquals(listOf("a.jpg", "c.jpg", "d.jpg"), names(true)); root.deleteRecursively()
    }
}
