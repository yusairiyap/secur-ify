package com.zr.securify

import com.zr.securify.data.FolderPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderPathTest {
    @Test fun `names can't lead out of the folder`() {
        assertEquals("_etc_passwd", FolderPath.clean("../etc/passwd"))
        assertNull(FolderPath.clean(".."))
        assertNull(FolderPath.clean(" / "))
        assertEquals("Trip 2026", FolderPath.clean("  Trip 2026. "))
        assertEquals("a_b", FolderPath.clean("a:b"))
    }

    @Test fun `folders around a folder are there too`() {
        val all = FolderPath.all(listOf("Trips/2026/June", "Work", ""))
        assertEquals(listOf("Trips", "Trips/2026", "Trips/2026/June", "Work"), all)
        assertEquals(listOf("Trips", "Work"), FolderPath.inside("", all))
        assertEquals(listOf("Trips/2026"), FolderPath.inside("Trips", all))
    }

    @Test fun `a folder with a longer name isn't inside`() {
        assertTrue(FolderPath.isInside("Trips/2026", "Trips"))
        assertFalse(FolderPath.isInside("Trips old", "Trips"))
        assertEquals("Travel/2026", FolderPath.moved("Trips/2026", "Trips", "Travel"))
        assertEquals("Trips old", FolderPath.moved("Trips old", "Trips", "Travel"))
    }

    @Test fun `a taken name gets a number before its ending`() {
        val taken = setOf("a.pdf", "a (1).pdf", "notes")
        assertEquals("a (2).pdf", FolderPath.free("a.pdf") { it in taken })
        assertEquals("notes (1)", FolderPath.free("notes") { it in taken })
        assertEquals("b.pdf", FolderPath.free("b.pdf") { it in taken })
    }
}
