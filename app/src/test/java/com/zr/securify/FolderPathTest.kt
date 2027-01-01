package com.zr.securify

import com.zr.securify.data.FileKind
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

    @Test fun `a name keeps its ending`() {
        assertEquals("Trip.jpg", FolderPath.withEnd("Trip", "IMG_1.jpg"))
        assertEquals("Trip.png", FolderPath.withEnd("Trip.png", "IMG_1.jpg"))
        assertEquals("Version 2.1.zip", FolderPath.withEnd("Version 2.1", "app.zip"))
        assertEquals("disk.001", FolderPath.withEnd("disk.001", "old.001"))
        assertEquals("notes", FolderPath.withEnd("notes", "README"))
    }

    @Test fun `a name can be used again with the date and time`() {
        val at = java.time.LocalDateTime.of(2026, 12, 8, 0, 30, 5)
        assertEquals("Trip 2026-12-08 00-30-05.jpg", FolderPath.stamped("Trip", "IMG_1.jpg", at))
        assertEquals("Version 2.1 2026-12-08 00-30-05.zip", FolderPath.stamped("Version 2.1", "app.zip", at))
        // Used again and again, the dates don't pile up.
        assertEquals("Trip", FolderPath.plain("Trip 2026-12-08 00-30-05.jpg", "IMG_1.jpg"))
        assertEquals("Trip", FolderPath.plain("Trip", "IMG_1.jpg"))
        assertEquals("Party 2026-12-08", FolderPath.plain("Party 2026-12-08.JPG", "IMG_1.jpg"))
    }

    @Test fun `webp is known by what's in the file`() {
        fun file(kind: String, flags: Int) = "RIFF".toByteArray() + ByteArray(4) + "WEBP$kind".toByteArray() + ByteArray(4) + byteArrayOf(flags.toByte()) + ByteArray(11)
        val w = com.zr.securify.web.ToJpg
        assertTrue(w.isWebp(file("VP8 ", 0))); assertFalse(w.isWebp("RIFF1234WAVEfmt ".toByteArray())); assertFalse(w.isWebp(ByteArray(3)))
        assertTrue(w.moves(file("VP8X", 0x12))); assertFalse(w.moves(file("VP8X", 0x10))); assertFalse(w.moves(file("VP8 ", 0x02)))
        assertEquals("Cat.jpg", w.nameOf("Cat.webp")); assertEquals("Cat.jpg", w.nameOf("Cat.png")); assertEquals("cat.jpg", w.nameOf("cat"))
    }

    @Test fun `avif is known by what's in the file`() {
        fun file(vararg kinds: String): ByteArray { val k = kinds.first().toByteArray() + ByteArray(4) + kinds.drop(1).joinToString("").toByteArray(); return byteArrayOf(0, 0, 0, (8 + k.size).toByte()) + "ftyp".toByteArray() + k + "\u0000\u0000\u0000\u0010metaavif".toByteArray() }
        val w = com.zr.securify.web.ToJpg
        assertTrue(w.takes(file("avif", "avif", "mif1", "miaf"))); assertFalse(w.moves(file("avif", "avif", "mif1")))
        assertTrue(w.takes(file("mif1", "miaf", "avif")))
        assertTrue(w.takes(file("avis", "avis", "msf1"))); assertTrue(w.moves(file("avis", "avis", "msf1")))
        // HEIC and MP4 start the same way, and what's after the first box doesn't count.
        assertFalse(w.takes(file("heic", "mif1", "heic"))); assertFalse(w.takes(file("isom", "mp41"))); assertFalse(w.takes(ByteArray(6)))
    }

    @Test fun `each kind of file has its folder`() {
        assertEquals(FileKind.PICTURES, FileKind.of("a.HEIC", "application/octet-stream"))
        assertEquals(FileKind.ZIPS, FileKind.of("a.tar.gz", ""))
        assertEquals(FileKind.APPS, FileKind.of("a.apk", "application/zip"))
        assertEquals(FileKind.DOCUMENTS, FileKind.of("download", "application/pdf; charset=x"))
        assertEquals(FileKind.MUSIC, FileKind.of("stream", "audio/mpeg"))
        assertEquals(FileKind.OTHER, FileKind.of("data.bin", "application/octet-stream"))
        // Nothing is sorted until it's turned on, and then only what has a folder.
        assertEquals(emptyMap<String, String>(), FileKind.folders(false, mapOf("zips" to "Old")))
        val on = FileKind.folders(true, mapOf("zips" to "Work/Archives", "videos" to ""))
        assertEquals("Work/Archives", on["zips"]); assertEquals("Pictures", on["pictures"]); assertEquals(null, on["videos"]); assertEquals(null, on["other"])
    }
}
