package com.zr.securify

import com.zr.securify.data.AreaStyle
import com.zr.securify.data.Ink
import com.zr.securify.data.LookSide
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

    @Test fun accentLabelsStayReadable() {
        for (hue in 0 until 360 step 15) for (light in listOf(0.2, 0.4, 0.6, 0.8)) {
            fun part(n: Int): Int {
                val h = (n + hue / 30.0) % 12
                return ((light - 0.8 * minOf(light, 1 - light) * maxOf(-1.0, minOf(h - 3, 9 - h, 1.0))) * 255).toInt()
            }
            val back = (0xFF shl 24) or (part(0) shl 16) or (part(8) shl 8) or part(4)
            assertTrue("hue $hue light $light", Ink.contrast(Ink.onAccent(back), back) >= 3.0)
        }
    }

    @Test fun contrastMatchesTheUsualScale() {
        assertEquals(21.0, Ink.contrast(black, white), 0.01)
        assertEquals(1.0, Ink.contrast(white, white), 0.001)
    }

    @Test fun textIsReadableOnEveryBuiltInTheme() {
        for (look in Looks.all) for (dark in listOf(false, true)) for ((area, style) in look.side(dark).areas) {
            val back = Ink.backdrop(style, black)
            assertTrue("${look.name} ${area.label}", Ink.contrast(Ink.on(back), back) >= 7.0)
            assertEquals("${look.name} ${area.label} is ${if (dark) "dark" else "light"}", dark, Ink.luminance(back) < 0.2)
        }
    }

    @Test fun liftStopsOnceTheColourStandsOut() {
        val dim = 0xFF202020.toInt()
        assertTrue(Ink.contrast(Ink.lift(dim, black, white), black) >= 3.0)
        assertEquals(white, Ink.lift(white, black, white))
    }

    private val mine = LookSide(
        0, 0xFF112233.toInt(), 0xFF445566.toInt(),
        mapOf(
            ThemeArea.TABS to AreaStyle(color = 0xFF010203.toInt(), ink = white),
            ThemeArea.MENU to AreaStyle(image = "/x/theme_1.jpg", scale = 2.5f, x = -0.5f, y = 0.25f, shade = 0.5f, tone = black),
        ),
    )

    @Test fun anOlderThemeKeepsItsLookAndGetsTheOtherVersion() {
        val old = org.json.JSONObject(mine.toJson().toString()).put("id", "a").put("name", "Mine").put("mode", 2)
        val look = ThemeLook.decodeList("[$old]").single()
        assertEquals(mine, look.dark)
        assertTrue(Ink.luminance(look.light.areas.getValue(ThemeArea.TABS).color!!) > 0.5)
        assertEquals("/x/theme_1.jpg", look.light.areas.getValue(ThemeArea.MENU).image)
        // One that comes with the app gets the light version made for it.
        val forest = Looks.all.first { it.id == "forest" }
        assertTrue(ThemeLook.ofOne(forest.dark, 2).sameAs(forest))
        assertEquals(mine, ThemeLook.ofOne(mine, 0).light)
    }

    @Test fun aMatchingVersionIsReadable() {
        for (look in Looks.all.drop(1)) for (dark in listOf(false, true)) {
            val mate = Looks.mate(look.side(!dark), dark)
            val bar = mate.areas.getValue(ThemeArea.ADDRESS).color!!
            assertEquals(look.name, dark, Ink.luminance(bar) < 0.2)
            assertTrue(look.name, Ink.contrast(mate.primary!!, bar) >= 3.5)
        }
    }

    @Test fun aThemeSurvivesSaving() {
        val look = ThemeLook("a", "Mine", LookSide(3), mine)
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
