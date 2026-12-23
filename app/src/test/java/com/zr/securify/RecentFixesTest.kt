package com.zr.securify

import com.zr.securify.web.RecentFixes
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentFixesTest {
    @Test fun keepsTheLatestTwelveOfTheseLists() {
        RecentFixes.clear()
        for (i in 1..14) RecentFixes.add(1, "s$i.test", "js$i")
        RecentFixes.add(1, "s3.test", "again")
        val now = RecentFixes.all(1)
        assertEquals(12, now.size)
        assertEquals("again", now["s3.test"])
        assertEquals("s3.test", now.keys.last())
        assertEquals(null, now["s2.test"])
        // New filter lists: the old fixes may be wrong now.
        assertEquals(0, RecentFixes.all(2).size)
    }
}
