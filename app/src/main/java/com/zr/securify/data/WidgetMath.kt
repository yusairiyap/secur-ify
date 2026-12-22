package com.zr.securify.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The sums and wording behind the toolbar and floating widgets, kept apart from the screens so they can be tested. */
object WidgetMath {
    private const val WORDS_A_MINUTE = 220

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

/** Data used today and this month. [day] is like "2026-01-31". */
data class DataTally(val day: String = "", val today: Long = 0, val month: Long = 0) {
    /** Adds [bytes] used on [now], starting again from zero on a new day or month. */
    fun add(bytes: Long, now: String): DataTally = DataTally(
        now,
        (if (now == day) today else 0) + bytes,
        (if (now.take(7) == day.take(7)) month else 0) + bytes,
    )
}
