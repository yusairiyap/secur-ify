package com.zr.securify

import com.zr.securify.data.Favourites
import com.zr.securify.data.FileKind
import com.zr.securify.data.FileWork
import com.zr.securify.data.FolderBack
import com.zr.securify.data.ToolWidget
import com.zr.securify.ui.byId
import com.zr.securify.ui.captionEnd
import com.zr.securify.ui.clock
import com.zr.securify.ui.kindName
import com.zr.securify.ui.ordered
import com.zr.securify.ui.sizeChange
import com.zr.securify.ui.withOrder
import com.zr.securify.web.FileFacts
import com.zr.securify.web.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Folder backgrounds, folder sizes, what properties say, and moving things in the bars and menus. */
@RunWith(RobolectricTestRunner::class)
class PanesAndMenusTest {
    @Test fun aFolderBackgroundIsSavedAndReadBack() {
        val all = mapOf("dl:Trips/" to FolderBack("/a/b.mp4", true, 2f, -0.5f, 1f, 0.25f, 0.75f, 0.3f), "file:/storage/emulated/0/DCIM/" to FolderBack("/a/c.jpg"))
        assertEquals(all, FolderBack.decode(FolderBack.encode(all)))
        assertEquals(emptyMap<String, FolderBack>(), FolderBack.decode("not json"))
        // What can't be right is put right, and one without a picture is dropped.
        val odd = FolderBack.decode("""{"dl:A/":{"src":"/x.mp4","video":true,"scale":99,"from":0.9,"to":0.1,"fade":5},"dl:B/":{"scale":2}}""")
        assertEquals(setOf("dl:A/"), odd.keys)
        odd.getValue("dl:A/").let { assertTrue(it.to > it.from); assertEquals(FolderBack.MOST_FADE, it.fade); assertEquals(6f, it.scale) }
    }

    @Test fun aFolderBackgroundGoesAlongWithItsFolder() {
        val b = FolderBack("/a.jpg")
        val all = mapOf("dl:Trips/" to b, "dl:Trips/Japan/" to b, "dl:Trips 2/" to b)
        assertEquals(setOf("dl:Old/Trips/", "dl:Old/Trips/Japan/", "dl:Trips 2/"), FolderBack.moved(all, "dl:Trips", "dl:Old/Trips").keys)
        assertEquals(setOf("dl:Trips 2/"), FolderBack.moved(all, "dl:Trips", null).keys)
        assertEquals("dl:Trips/", Favourites.folder(Favourites.DOWNLOADS + "Trips"))
    }

    @Test fun aFolderIsAddedUpWithAllThatsInIt() {
        val top = File.createTempFile("load", "").let { it.delete(); it.mkdirs(); it }
        try {
            File(top, "a.txt").writeBytes(ByteArray(100))
            File(top, "in/deep").mkdirs()
            File(top, "in/b.txt").writeBytes(ByteArray(20))
            File(top, "in/deep/.hidden").writeBytes(ByteArray(3))
            assertEquals(FileWork.Load(123, 3, 2), FileWork.measure(top))
            repeat(400) { File(top, "in/f$it").writeBytes(ByteArray(1)) }
            assertNull("stops when it's told to", FileWork.measure(top) { false })
            var told = 0
            FileWork.measure(top) { told++; true }
            assertTrue(told > 0)
        } finally { top.deleteRecursively() }
    }

    @Test fun theNameSaysWhatKindOfPictureItIs() {
        assertEquals("image/webp", FileKind.typeOf("A.WEBP"))
        assertEquals("image/avif", FileKind.typeOf("a.b.avif"))
        assertNull(FileKind.typeOf("a.jpg"))
        assertEquals("AVIF picture", kindName("a.avif", "image/avif"))
        assertEquals("File", kindName("LICENSE", "application/octet-stream"))
    }

    @Test fun propertiesReadLikeWords() {
        assertEquals("4032 × 3024 (12.2 MP)", FileFacts.resolution(4032, 3024))
        assertEquals("640 × 480", FileFacts.resolution(640, 480))
        assertEquals("1:05", FileFacts.length(65_000))
        assertEquals("1:01:01", FileFacts.length(3_661_000))
        assertEquals("2026-12-31 18:05", FileFacts.taken("2026:12:31 18:05:09"))
        assertNull(FileFacts.taken("0000:00:00 00:00:00"))
        assertEquals("Google Pixel 8", FileFacts.camera("Google", "Pixel 8"))
        assertEquals("samsung SM-X910", FileFacts.camera("samsung", "SM-X910"))
        assertEquals("Canon EOS R5", FileFacts.camera("Canon", "Canon EOS R5"))
        assertEquals("0:07.5", clock(7500f))
        assertEquals("1:05", clock(65_000f))
    }

    @Test fun theBadgeSaysWhatComesOff() {
        assertEquals("4.0 MB → 1.0 MB", sizeChange(4L shl 20, 1L shl 20))
        assertEquals("1.0 MB", sizeChange(1L shl 20, 2L shl 20))
    }

    @Test fun whatDoesntShowKeepsItsPlace() {
        assertEquals(listOf("c", "x", "a", "y", "b"), listOf("a", "x", "b", "y", "c").withOrder(listOf("c", "a", "b")))
        assertEquals(listOf("a", "b"), listOf("a", "b").withOrder(emptyList()))
    }

    @Test fun aCarriedButtonGoesWhereTheMouseIs() {
        val order = listOf("a", "address", "b", "c")
        val at = mapOf("a" to 50f, "address" to 300f, "b" to 550f, "c" to 600f)
        assertEquals(listOf("a", "address", "b", "c"), ordered(order, "a", 20f, at))
        assertEquals(listOf("address", "a", "b", "c"), ordered(order, "a", 320f, at))
        assertEquals(listOf("c", "a", "address", "b"), ordered(order, "c", 10f, at))
        assertEquals(listOf("address", "b", "c", "a"), ordered(order, "a", 900f, at))
    }

    @Test fun widgetsTakeTheirNewOrder() {
        val all = listOf("1", "2", "3").map { ToolWidget(it, "clock") }
        assertEquals(listOf("3", "1", "2"), all.byId(listOf("3", "1", "2")).map { it.id })
    }

    @Test fun theTitleBarEndsNearerSamsungsButtons() {
        assertEquals(194f, captionEnd(246f, 52), 0.01f)
        assertEquals(246f, captionEnd(246f, 0), 0.01f)
        // Never over the buttons, and nothing changes where the phone asks for just what they take.
        assertEquals(188f, captionEnd(200f, 52), 0.01f)
        assertEquals(176f, captionEnd(176f, 52), 0.01f)
    }

    @Test fun aSiteIsLeftOutWithItsParts() {
        val out = setOf("example.com")
        assertTrue(Prefs.listed("www.example.com", out))
        assertTrue(Prefs.listed("m.video.example.com", out))
        assertFalse(Prefs.listed("notexample.com", out))
        assertFalse(Prefs.listed("", out))
    }
}
