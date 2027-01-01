package com.zr.securify

import com.zr.securify.web.PastShots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PastShotsTest {
    @Test fun oneLimitForAllTabs() {
        val s = PastShots<String>(3)
        s.put("a", 0, "u0", "A0"); s.put("a", 1, "u1", "A1"); s.put("b", 0, "u0", "B0")
        // Looked at just now, so it outlasts the others.
        assertEquals("A0", s.get("a", 0, "u0"))
        s.put("b", 1, "u1", "B1")
        assertEquals(3, s.size)
        assertNull(s.get("a", 1, "u1"))
        assertEquals("A0", s.get("a", 0, "u0"))
    }

    @Test fun onlyForTheSamePageAndTab() {
        val s = PastShots<String>(5)
        s.put("a", 0, "u0", "A0"); s.put("b", 0, "u0", "B0")
        assertNull(s.get("a", 0, "elsewhere"))
        s.forget("a")
        assertNull(s.get("a", 0, "u0"))
        assertEquals("B0", s.get("b", 0, "u0"))
    }

    @Test fun oneCanBeDropped() {
        val s = PastShots<String>(3)
        s.put("a", 0, "u", "first"); s.put("a", 1, "v", "second"); s.drop("a", 1)
        assertEquals("first", s.get("a", 0, "u")); assertNull(s.get("a", 1, "v"))
    }
}
