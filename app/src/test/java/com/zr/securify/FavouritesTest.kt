package com.zr.securify

import com.zr.securify.data.Favourites
import com.zr.securify.data.FileWork
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class FavouritesTest {
    private val all = listOf("dl:Trips/", "dl:Trips/2026/Lake.jpg", "dl:Trips.zip", "file:/sd/DCIM/", "dl:Lake.jpg")

    @Test fun aTapAddsAndAnotherTakesAway() {
        assertEquals("dl:New.jpg", Favourites.toggle(all, "dl:New.jpg").first())
        assertEquals(all - "dl:Lake.jpg", Favourites.toggle(all, "dl:Lake.jpg"))
    }

    @Test fun aFolderTakesWhatIsInItAlong() {
        assertEquals(listOf("dl:Old/Trips/", "dl:Old/Trips/2026/Lake.jpg", "dl:Trips.zip", "file:/sd/DCIM/", "dl:Lake.jpg"), Favourites.moved(all, "dl:Trips", "dl:Old/Trips"))
        assertEquals(listOf("dl:Trips.zip", "file:/sd/DCIM/", "dl:Lake.jpg"), Favourites.moved(all, "dl:Trips", null))
    }

    @Test fun aFileMovesAlone() {
        assertEquals("file:/sd/Lake.jpg", Favourites.moved(all, "dl:Lake.jpg", "file:/sd/Lake.jpg").last())
        assertEquals(4, Favourites.moved(all, "dl:Lake.jpg", null).size)
        assertEquals(all, Favourites.moved(all, "dl:Nothing", null))
    }

    /** The newest pictures right in a folder, or those a step further in when it holds only folders. */
    @Test fun aFolderShowsItsNewestPictures() {
        val root = File.createTempFile("peek", "").apply { delete(); mkdirs() }
        try {
            val cam = File(root, "DCIM/Camera").apply { mkdirs() }
            for (i in 1..6) File(cam, "p$i.jpg").apply { writeText("x"); setLastModified(1_000_000L * i) }
            File(cam, "notes.txt").writeText("x"); File(cam, ".hidden.jpg").writeText("x")
            val isPicture = { f: File -> f.name.endsWith(".jpg") }
            assertEquals(listOf("p6.jpg", "p5.jpg", "p4.jpg", "p3.jpg"), FileWork.peek(cam, isPicture).map { it.name })
            assertEquals(4, FileWork.peek(File(root, "DCIM"), isPicture).size)
            assertEquals(0, FileWork.peek(File(root, "none"), isPicture).size)
        } finally { root.deleteRecursively() }
    }
}
