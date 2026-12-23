package com.zr.securify.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The sums and wording behind the toolbar and floating widgets, kept apart from the screens so they can be tested. */
object WidgetMath {
    private const val WORDS_A_MINUTE = 220

    /** How long to wait after [fails] failures in a row: [first] milliseconds, doubling each time, at most 32 times as long. */
    fun backOff(first: Long, fails: Int): Long = first shl (fails - 1).coerceIn(0, 5)

    /** Minutes of reading left on a page of [words], [share] (0 to 1) of the way down. */
    fun minutesLeft(words: Int, share: Float): Int =
        ceil(words.coerceAtLeast(0) * (1f - share.coerceIn(0f, 1f)) / WORDS_A_MINUTE.toDouble()).toInt()

    /** How far down a page is, or null when it all fits on the screen. */
    fun shareRead(scrolled: Int, pageHeight: Float, viewHeight: Int): Float? {
        val room = pageHeight - viewHeight
        // A few pixels of rounding don't make a page that scrolls.
        if (viewHeight <= 0 || room < 8f) return null
        return (scrolled / room).coerceIn(0f, 1f)
    }

    /** "4:59", or "1:02:03" from an hour up. */
    fun clock(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
        else String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }

    /** "640 KB", "12.4 MB", "1.3 GB". */
    fun size(bytes: Long): String {
        var x = bytes.coerceAtLeast(0) / 1024.0
        var unit = 0
        // Moves up before 1000, so there are never more than three digits.
        while (x >= 999.5 && unit < 3) { x /= 1024; unit++ }
        val names = listOf("KB", "MB", "GB", "TB")
        return (if (unit == 0 || x >= 99.95) "${x.roundToInt()}" else String.format(Locale.US, "%.1f", x)) + " " + names[unit]
    }

    /** An exchange rate with enough digits to be useful, whether it's 16250 or 0.0000615. */
    fun rate(value: Double): String = when {
        abs(value) >= 1000 -> String.format(Locale.US, "%,.0f", value)
        abs(value) >= 10 -> String.format(Locale.US, "%.2f", value)
        abs(value) >= 0.1 -> String.format(Locale.US, "%.4f", value)
        else -> String.format(Locale.US, "%.6f", value)
    }

    /** "860", "1.2k", "34k", "1.2M", for a small badge. */
    fun count(n: Int): String = when {
        n < 1000 -> "$n"
        n < 9950 -> String.format(Locale.US, "%.1fk", n / 1000.0)
        n < 999_500 -> "${(n / 1000.0).roundToInt()}k"
        else -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
    }

    /** A picture and words for a weather code (the World Meteorological Organization's list). */
    fun weather(code: Int, day: Boolean): Pair<String, String> = when (code) {
        0 -> (if (day) "☀️" else "🌙") to "Clear"
        1, 2 -> (if (day) "🌤️" else "☁️") to "Some cloud"
        3 -> "☁️" to "Cloudy"
        45, 48 -> "🌫️" to "Fog"
        in 51..57 -> "🌦️" to "Drizzle"
        in 61..67 -> "🌧️" to "Rain"
        in 71..77, 85, 86 -> "🌨️" to "Snow"
        in 80..82 -> "🌧️" to "Showers"
        in 95..99 -> "⛈️" to "Thunder"
        else -> "🌡️" to "Weather"
    }
}

/**
 * What a widget shows in the room it has, from everything down to its icon alone. The text keeps
 * its size; what matters least goes first.
 */
enum class FaceFit(val icon: Boolean, val short: Boolean, val words: Boolean, val second: Boolean) {
    FULL(true, false, true, true),
    ONE_LINE(true, false, true, false),
    SHORT(true, true, true, true),
    SHORT_LINE(true, true, true, false),
    NO_ICON(false, true, true, true),
    NO_ICON_LINE(false, true, true, false),
    ICON(true, true, false, false);

    companion object {
        /**
         * The fullest one that fits in [room], from the widths of each part. [short] and [shortSecond]
         * are the brief wording; [short] is 0 when only the icon makes sense.
         */
        fun pick(room: Float, icon: Float, top: Float, second: Float, short: Float, shortSecond: Float): FaceFit = entries.first { f ->
            when {
                f == ICON -> true
                f.short && short <= 0f -> false
                else -> (if (f.icon) icon else 0f) + maxOf(if (f.short) short else top, if (!f.second) 0f else if (f.short) shortSecond else second) <= room
            }
        }
    }
}

/**
 * How a toolbar without a tab strip shares its room. The address always keeps some; two of the
 * user's buttons and one small widget come next, then more buttons, more widgets, and room to grow.
 */
data class BarPlan(val buttons: Int, val widgets: Int, /** For all the widgets together, in dp. */ val room: Float) {
    companion object {
        const val BUTTON = 48f
        /** The least the address gets, and what it gets before anything optional is added. */
        private const val TIGHT = 100f
        private const val COMFY = 150f

        /** [free] is what's left after the buttons that are always there; [small] is a widget at its smallest. */
        fun of(free: Float, buttons: Int, widgets: Int, small: Float): BarPlan {
            var b = minOf(buttons, 2)
            var w = 0
            if (widgets > 0) for (keep in b downTo minOf(b, 1)) if (free - BUTTON * keep - small >= TIGHT) { b = keep; w = 1; break }
            while (b > 0 && free - BUTTON * b - small * w < TIGHT) b--
            while (b < buttons && free - BUTTON * (b + 1) - small * w >= COMFY) b++
            while (w in 1 until minOf(widgets, 4) && free - BUTTON * b - small * (w + 1) >= COMFY) w++
            return BarPlan(b, w, if (w == 0) 0f else maxOf(small * w, free - BUTTON * b - COMFY))
        }
    }
}

/** Data used today and this month. [day] is like "2026-01-31". */
data class DataTally(val day: String = "", val today: Long = 0, val month: Long = 0) {
    /** Adds [bytes] used on [now], starting again from zero on a new day or month. */
    fun add(bytes: Long, now: String): DataTally = DataTally(
        now,
        (if (now == day) today else 0) + bytes,
        (if (now.take(7) == day.take(7)) month else 0) + bytes,
    )
}

/**
 * What a phone says about its battery's current, made the same for all. Android asks makers for millionths of
 * an amp, less than zero when it's being used up, but some give thousandths and some turn the sign around.
 * What can be told apart for certain is remembered: [micro] once a reading is too big to be thousandths, and
 * [flipped] from how it reads with no charger in.
 */
data class PowerSense(val micro: Boolean = false, val flipped: Boolean = false) {
    fun learn(raw: Long, plugged: Boolean) = PowerSense(
        micro || abs(raw) >= 20_000,
        if (plugged || raw == 0L) flipped else raw > 0,
    )

    /** In milliamps: above zero while charging. Null where the phone doesn't say. */
    fun milliamps(raw: Long): Int? {
        if (raw == 0L || raw == Long.MIN_VALUE || raw == Int.MIN_VALUE.toLong()) return null
        return ((if (micro) raw / 1000.0 else raw.toDouble()) * if (flipped) -1 else 1).roundToInt()
    }

    companion object {
        /** "−620 mA", or in watts with the battery's [volts] "−2.4 W". */
        fun words(milliamps: Int, volts: Float, watts: Boolean): String {
            val sign = if (milliamps < 0) "\u2212" else if (milliamps > 0) "+" else ""
            return sign + if (watts && volts > 0f) String.format(Locale.US, "%.1f W", abs(milliamps) / 1000f * volts) else "${abs(milliamps)} mA"
        }
    }
}
