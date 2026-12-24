package com.zr.securify

import com.zr.securify.data.FileWork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileWorkTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var root: File
    private fun put(path: String, text: String = path) = File(root, path).apply { parentFile!!.mkdirs(); writeText(text) }

    @Before fun begin() { root = temp.newFolder("phone") }

    @Test fun `a list leaves out hidden things and sorts folders`() {
        put("b/x"); put("A/x"); put(".thumbnails/x"); put("one.jpg"); put(".nomedia")
        val l = FileWork.list(root)!!
        assertEquals(listOf("A", "b"), l.folders.map { it.name })
        assertEquals(listOf("one.jpg"), l.files.map { it.name })
        assertNull(FileWork.list(File(root, "gone")))
    }

    @Test fun `nothing is written over`() {
        val a = put("a.txt", "first"); put("to/a.txt", "second")
        val made = FileWork.copy(a, File(root, "to"))!!
        assertEquals("a (1).txt", made.name)
        val moved = FileWork.move(a, File(root, "to"))!!
        assertEquals("a (2).txt", moved.name)
        assertEquals("second", File(root, "to/a.txt").readText())
        assertEquals("first", moved.readText())
        assertFalse(a.exists())
    }

    @Test fun `a copy keeps its date`() {
        val a = put("a.jpg").apply { setLastModified(1_600_000_000_000) }
        assertEquals(1_600_000_000_000, FileWork.copy(a, File(root, "to"))!!.lastModified())
    }

    @Test fun `a folder never goes into itself`() {
        put("trip/a.jpg"); put("trip/day/b.jpg"); put("trip old/c.jpg")
        val trip = File(root, "trip")
        assertNull(FileWork.copy(trip, File(trip, "day")))
        assertNull(FileWork.move(trip, File(trip, "day")))
        assertNull(FileWork.move(trip, trip))
        assertTrue(File(trip, "a.jpg").exists() && File(trip, "day/b.jpg").exists())
        assertNotNull(FileWork.move(trip, File(root, "trip old")))
        assertEquals("trip/day/b.jpg", File(root, "trip old/trip/day/b.jpg").readText())
        assertFalse(trip.exists())
    }

    @Test fun `a folder is copied with everything, hidden things too`() {
        put("trip/a.jpg"); put("trip/.notes"); put("trip/day/b.jpg")
        val made = FileWork.copy(File(root, "trip"), root)!!
        assertEquals("trip (1)", made.name)
        assertTrue(File(made, ".notes").exists() && File(made, "day/b.jpg").exists() && File(root, "trip/a.jpg").exists())
    }

    @Test fun `staying where it is changes nothing, and a new name works`() {
        val a = put("a.txt")
        assertEquals(a, FileWork.move(a, root))
        assertEquals("A.txt", FileWork.move(a, root, "A.txt")!!.name)
        assertEquals(1, root.listFiles()!!.size)
        assertNull(FileWork.move(File(root, "gone"), root, "b"))
    }
}
