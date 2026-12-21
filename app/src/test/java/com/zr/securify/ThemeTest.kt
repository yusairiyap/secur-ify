package com.zr.securify

import com.zr.securify.data.AreaStyle
import com.zr.securify.data.Ink
import com.zr.securify.data.Looks
import com.zr.securify.data.ThemeArea
import com.zr.securify.data.ThemeLook
import com.zr.securify.ui.frameOf
import com.zr.securify.ui.nudged
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test fun contrastMatchesTheUsualScale() {
        assertEquals(21.0, Ink.contrast(black, white), 0.01)
        assertEquals(1.0, Ink.contrast(white, white), 0.001)
    }

    @Test fun textIsReadableOnEveryBuiltInTheme() {
        for (look in Looks.all) for ((area, style) in look.areas) {
            val back = Ink.backdrop(style, black)
            assertTrue("${look.name} ${area.label}", Ink.contrast(Ink.on(back), back) >= 7.0)
        }
    }

    @Test fun liftStopsOnceTheColourStandsOut() {
        val dim = 0xFF202020.toInt()
        assertTrue(Ink.contrast(Ink.lift(dim, black, white), black) >= 3.0)
        assertEquals(white, Ink.lift(white, black, white))
    }

    @Test fun aThemeSurvivesSaving() {
        val look = ThemeLook(
            "a", "Mine", 2, 0, 0xFF112233.toInt(), 0xFF445566.toInt(),
            mapOf(
                ThemeArea.TABS to AreaStyle(color = 0xFF010203.toInt(), ink = white),
                ThemeArea.MENU to AreaStyle(image = "/x/theme_1.jpg", scale = 2.5f, x = -0.5f, y = 0.25f, shade = 0.5f, tone = black),
            ),
        )
        assertEquals(listOf(look), ThemeLook.decodeList(ThemeLook.encodeList(listOf(look))))
        assertEquals(emptyList<ThemeLook>(), ThemeLook.decodeList("not json"))
    }

    @Test fun oneColourGivesEveryPartAShade() {
        for (c in listOf(black, white, 0xFF11162A.toInt())) assertEquals(ThemeArea.entries.toSet(), Looks.spread(c).keys)
    }

    @Test fun aPictureNeverLeavesAGap() {
        var s = AreaStyle(image = "x")
        // Pulled far past every edge, zoomed in and back out.
        for ((zoom, dx, dy) in listOf(Triple(1f, 9000f, 0f), Triple(3f, -9000f, 9000f), Triple(0.1f, 50f, -9000f), Triple(20f, 5f, 5f))) {
            s = s.nudged(zoom, dx, dy, 1600, 900, 400f, 300f)
            val f = frameOf(1600, 900, 400f, 300f, s)
            assertTrue(f.left <= 0.01f && f.top <= 0.01f)
            assertTrue(f.left + f.width >= 399.99f && f.top + f.height >= 299.99f)
        }
        assertEquals(AreaStyle.MAX_SCALE, s.scale, 0.001f)
    }

    @Test fun aDragFollowsTheFinger() {
        val s = AreaStyle(image = "x")
        val before = frameOf(1600, 900, 400f, 300f, s).left
        val after = frameOf(1600, 900, 400f, 300f, s.nudged(1f, 20f, 0f, 1600, 900, 400f, 300f)).left
        assertEquals(20f, after - before, 0.01f)
    }
}
