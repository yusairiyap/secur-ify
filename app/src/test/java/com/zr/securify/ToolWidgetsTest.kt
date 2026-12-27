package com.zr.securify

import com.zr.securify.data.DataTally
import com.zr.securify.data.ToolWidget
import com.zr.securify.data.ToolWidgetKinds
import com.zr.securify.data.BarPlan
import com.zr.securify.data.FaceFit
import com.zr.securify.data.WidgetMath
import com.zr.securify.data.WidgetOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolWidgetsTest {
    @Test fun everyKindIsSavedAndReadBack() {
        val made = ToolWidgetKinds.list.map { ToolWidgetKinds.make(it.type, "float").with("place", "Kuala Lumpur") }
        val back = ToolWidget.parse(ToolWidget.encode(made))
        assertEquals(made.map { it.type }, back.map { it.type })
        assertEquals(made.map { it.config }, back.map { it.config })
    }

    @Test fun coloursAreKeptUntilTheyFollowTheThemeAgain() {
        val white = 0xFFFFFFFF.toInt()
        val w = ToolWidgetKinds.make("speed", "bar").withColor(ToolWidget.BACK, white).withColor(ToolWidget.ACCENT, 0xFF102030.toInt())
        val back = ToolWidget.parse(ToolWidget.encode(listOf(w))).single()
        assertEquals(white, back.color(ToolWidget.BACK))
        assertEquals(0xFF102030.toInt(), back.color(ToolWidget.ACCENT))
        assertNull(back.color(ToolWidget.INK))
        val plain = back.withColors(emptyMap())
        assertTrue(plain.colors.isEmpty())
        assertEquals("bytes", plain.text("unit", ""))
    }

    @Test fun defaultsAreAmongTheChoices() {
        for (k in ToolWidgetKinds.list) for (o in k.options) when (o) {
            is WidgetOption.Choice -> assertTrue("${k.type} ${o.key}", o.choices.any { it.first == o.default })
            is WidgetOption.Pick -> assertTrue("${k.type} ${o.key}", o.choices.any { it.first == o.default })
            is WidgetOption.Toggle -> Unit
        }
    }

    @Test fun everyCityHasARealTimeZone() {
        val zones = ToolWidgetKinds.byType("clock")!!.options.filterIsInstance<WidgetOption.Pick>().single().choices
        for ((zone, _) in zones) if (zone.isNotEmpty()) java.time.ZoneId.of(zone)
    }

    @Test fun nowPlayingButtonsFollowTheirSwitches() {
        val w = ToolWidgetKinds.make("playing", "bar")
        assertEquals("color", w.text("cover", ""))
        assertEquals(listOf("prev", "back", "toggle", "fwd", "next"), ToolWidgetKinds.playingButtons(w))
        val some = ToolWidgetKinds.playingButtons(w.with("skip", false).with("louder", true).with("quieter", true).with("download", true))
        assertEquals(listOf("prev", "toggle", "next", "quieter", "louder", "download"), some)
        assertEquals(listOf("prev", "toggle", "next"), ToolWidgetKinds.fewButtons(some, 3))
    }

    @Test fun toolbarButtonsOnlyTakeSpareRoom() {
        val clock = ToolWidgetKinds.make("clock", "bar")
        val playing = ToolWidgetKinds.make("playing", "bar").with("barButtons", true)
        val list = listOf(clock, playing, ToolWidgetKinds.make("note", "float"))
        fun fit(room: Int) = ToolWidgetKinds.fitBar(list, room).map { (w, wide) -> w.type to wide }
        assertEquals(listOf("clock" to false, "playing" to true), fit(4))
        assertEquals(listOf("clock" to false, "playing" to false), fit(2))
        assertEquals(listOf("clock" to false), fit(1))
        assertTrue(fit(0).isEmpty())
    }

    @Test fun otherTranslateButtonsAreSpotted() {
        for (t in listOf("Translate", "Terjemahkan", "Google Translate", "翻译", "Übersetzen", "Перевести")) assertTrue(t, com.zr.securify.web.OtherTranslate.named(t))
        for (t in listOf("Copy", "Share", "Select all", "Web search", "Inspect", null)) assertTrue(t ?: "none", !com.zr.securify.web.OtherTranslate.named(t))
    }

    @Test fun widgetsShowLessInLessRoom() {
        // An icon of 24, "23 blocked" 60, "1,284 in total" 75, brief "23" 14.
        fun at(room: Float) = FaceFit.pick(room, 24f, 60f, 75f, 14f, 0f)
        assertEquals(FaceFit.FULL, at(99f))
        assertEquals(FaceFit.ONE_LINE, at(98f))
        assertEquals(FaceFit.SHORT, at(83f))
        assertEquals(FaceFit.NO_ICON, at(37f))
        assertEquals(FaceFit.ICON, at(13f))
        // With no brief wording, the icon is all that's left.
        assertEquals(FaceFit.ICON, FaceFit.pick(50f, 24f, 60f, 0f, 0f, 0f))
    }

    @Test fun phoneToolbarKeepsTwoButtonsAndAWidget() {
        // What's left on 360, 393 and 411 dp phones after the button before the address.
        for (free in listOf(300f, 333f, 351f)) {
            val plan = BarPlan.of(free, 4, 1, 80f)
            assertTrue("$free", plan.buttons >= 2 && plan.widgets == 1 && plan.room >= 80f)
            assertTrue("$free", free - plan.buttons * 48 - plan.room >= 100f)
        }
        // A tight split pane gives up the widget's place last, then buttons.
        assertEquals(BarPlan(1, 1, 80f), BarPlan.of(240f, 4, 1, 80f))
        assertEquals(BarPlan(1, 0, 0f), BarPlan.of(150f, 4, 1, 80f))
        assertEquals(0, BarPlan.of(120f, 4, 0, 80f).buttons)
        // Plenty of room: everything shows.
        val wide = BarPlan.of(900f, 4, 3, 80f)
        assertEquals(4 to 3, wide.buttons to wide.widgets)
    }

    @Test fun toolbarButtonsKeepTheirSide() {
        val bar = com.zr.securify.ui.BarButtons
        val order = bar.order(listOf("back", "gone"), listOf("reload", "back", "home"))
        assertEquals(listOf("back", bar.ADDRESS, "reload", "home"), order)
        assertEquals(listOf("back") to listOf("reload", "home"), bar.sides(order))
        // Dragging the address itself past a button changes that button's side.
        assertEquals(listOf("back", "reload") to listOf("home"), bar.sides(listOf("back", "reload", bar.ADDRESS, "home")))
        assertEquals(emptyList<String>() to emptyList<String>(), bar.sides(bar.order(emptyList(), emptyList())))
    }

    @Test fun bigNumbersStayShort() {
        assertEquals(listOf("0", "999", "1.3k", "35k", "1.2M"), listOf(0, 999, 1284, 34_600, 1_234_000).map(WidgetMath::count))
    }

    /** One short line each: see "Show, don't explain" in CLAUDE.md. */
    @Test fun widgetDescriptionsAreShort() {
        for (k in ToolWidgetKinds.list) for (t in listOf(k.about) + k.options.mapNotNull { (it as? WidgetOption.Toggle)?.about }) assertTrue(t, t.length <= 36)
    }

    @Test fun readingProgress() {
        assertNull(WidgetMath.shareRead(0, 800f, 800))
        assertEquals(0.5f, WidgetMath.shareRead(600, 2000f, 800)!!, 0.001f)
        assertEquals(1f, WidgetMath.shareRead(5000, 2000f, 800)!!, 0f)
        assertEquals(5, WidgetMath.minutesLeft(1100, 0f))
        assertEquals(3, WidgetMath.minutesLeft(1100, 0.5f))
        assertEquals(0, WidgetMath.minutesLeft(1100, 1f))
    }

    @Test fun numbersReadWell() {
        assertEquals("0:00", WidgetMath.clock(0))
        assertEquals("4:59", WidgetMath.clock(299))
        assertEquals("1:02:03", WidgetMath.clock(3723))
        assertEquals("0 KB", WidgetMath.size(0))
        assertEquals("12.0 MB", WidgetMath.size(12L * 1024 * 1024))
        assertEquals("1.0 GB", WidgetMath.size(1023L * 1024 * 1024))
        assertEquals("16,250", WidgetMath.rate(16250.0))
        assertEquals("0.000062", WidgetMath.rate(0.0000615))
    }

    @Test fun dataStartsAgainEachDayAndMonth() {
        var t = DataTally().add(100, "2026-01-30").add(50, "2026-01-30")
        assertEquals(DataTally("2026-01-30", 150, 150), t)
        t = t.add(10, "2026-01-31")
        assertEquals(DataTally("2026-01-31", 10, 160), t)
        assertEquals(DataTally("2026-02-01", 5, 5), t.add(5, "2026-02-01"))
    }

    @Test
    fun `current reads the same on every maker's phone`() {
        // As Android asks: millionths, below zero while used up.
        assertEquals(-620, com.zr.securify.data.PowerSense().learn(-620_000, false).milliamps(-620_000))
        // Thousandths, and the other way around.
        assertEquals(-620, com.zr.securify.data.PowerSense().learn(620, false).milliamps(620))
        // Learned without a charger, it still holds with one in, also when a weak charger can't keep up.
        val s = com.zr.securify.data.PowerSense().learn(620_000, false)
        assertEquals(1500, s.learn(-1_500_000, true).milliamps(-1_500_000))
        assertEquals(-90, s.learn(90_000, true).milliamps(90_000))
        assertEquals(null, s.milliamps(Int.MIN_VALUE.toLong()))
        assertEquals("\u2212620 mA", com.zr.securify.data.PowerSense.words(-620, 3.9f, false))
        assertEquals("+5.9 W", com.zr.securify.data.PowerSense.words(1500, 3.9f, true))
    }
}
