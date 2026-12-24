package com.zr.securify

import com.zr.securify.core.BrowserProfile
import com.zr.securify.core.ProfileList
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilesTest {
    private val work = BrowserProfile("abc1", "Work", ProfileList.COLORS[2], "work")

    @Test fun `there is always the first profile`() {
        for (text in listOf(null, "", "[]", "not json", "[{\"id\":\"../x\"}]")) assertEquals(listOf(ProfileList.first), ProfileList.read(text))
        assertEquals(listOf("main", "abc1"), ProfileList.read(ProfileList.write(listOf(work))).map { it.id })
    }

    @Test fun `a list comes back as it was saved`() {
        val all = listOf(ProfileList.first.copy(name = "Me"), work)
        assertEquals(all, ProfileList.read(ProfileList.write(all)))
        assertEquals(all, ProfileList.read(ProfileList.write(all + work)))
    }

    @Test fun `an id that could name another folder is refused`() {
        for (id in listOf("", "../../x", "a/b", "A", "a b", "x".repeat(25))) assertNull(ProfileList.fromJson(JSONObject().put("id", id).put("name", "x")))
    }

    @Test fun `an odd picture or name becomes a plain one`() {
        val p = ProfileList.fromJson(JSONObject().put("id", "a").put("name", "  ").put("face", "dragon").put("color", 0x123456))!!
        assertEquals("Profile", p.name)
        assertEquals("person", p.face)
        assertEquals(0xFF123456.toInt(), p.color)
        assertEquals("Kids tablet", ProfileList.named("  Kids \n tablet "))
        assertTrue(ProfileList.named("x".repeat(99)).length <= ProfileList.LONGEST)
    }

    @Test fun `a new one looks like nobody else`() {
        val here = listOf(ProfileList.first, work)
        val p = ProfileList.suggest(here, "new")
        assertFalse(here.any { it.color == p.color || it.face == p.face })
        assertEquals("", p.name)
    }

    @Test fun `a restore keeps what only this phone has`() {
        val here = listOf(ProfileList.first, work, BrowserProfile("kids", "Kids", ProfileList.COLORS[4], "game"))
        val backup = listOf(ProfileList.first.copy(name = "Me"), work.copy(name = "Office"), BrowserProfile("trip", "Trip", ProfileList.COLORS[5], "travel"))
        assertEquals(listOf("Me", "Office", "Trip", "Kids"), ProfileList.merge(here, backup).map { it.name })
    }
}
