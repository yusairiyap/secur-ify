package com.zr.securify.ui

import android.view.KeyEvent
import com.zr.securify.ui.Shortcut.*
import kotlin.math.abs
import kotlin.math.hypot

/** What asks for something: keys, a button or the wheel of a mouse, or a line drawn with its right button held. */
enum class By(val code: Char) { KEYS('k'), MOUSE('m'), LINE('g') }

/**
 * One way to ask for something. [what] is the key's number, the mouse part as in [MOUSE], or the line's
 * directions, like "DR" for down and then right.
 */
data class Trigger(val by: By, val what: String, val ctrl: Boolean = false, val shift: Boolean = false, val alt: Boolean = false) {
    /** How it's saved, like "k.cs.48". */
    val id: String get() = "${by.code}.${mods}.$what"
    private val mods get() = (if (ctrl) "c" else "") + (if (shift) "s" else "") + (if (alt) "a" else "")

    /** How it's written, like "Ctrl + Shift + T", "Ctrl + Wheel up" or "↓ →". */
    val text: String
        get() = when (by) {
            By.LINE -> what.map { ARROWS[it] ?: '?' }.joinToString(" ")
            By.KEYS -> combo.text
            By.MOUSE -> listOfNotNull("Ctrl".takeIf { ctrl }, "Alt".takeIf { alt }, "Shift".takeIf { shift }, MOUSE[what] ?: what).joinToString(" + ")
        }

    val combo get() = Combo(what.toIntOrNull() ?: 0, ctrl, shift, alt)

    /** Why it can't do [s]: gliding goes by the mouse, so only the middle button alone starts it. */
    fun fits(s: Shortcut) = s != GLIDE || this == Trigger(By.MOUSE, MIDDLE)

    /** Why it can't be used for anything else, or null when it can. */
    val refused: String?
        get() {
            if (by == By.MOUSE) return if (what in PLAIN_WHEEL && !ctrl && !shift && !alt) "The wheel alone scrolls. Hold Ctrl, Alt or Shift too" else null
            if (by == By.LINE) return if (what.isEmpty() || what.length > LONGEST) "Draw one to $LONGEST straight strokes" else null
            val k = what.toIntOrNull() ?: return "That key can't be used"
            return when {
                k in ONLY_MODS -> "Hold it, and press another key too"
                k in SYSTEM -> "Android keeps that key for itself"
                ctrl && !shift && !alt && k in EDITING -> "That's for working with text"
                ctrl || alt -> null
                k in ALONE -> null
                else -> "Hold Ctrl or Alt too, or it can't be typed"
            }
        }

    companion object {
        const val BACK = "back"
        const val FORWARD = "forward"
        const val MIDDLE = "middle"
        const val WHEEL_UP = "wheelUp"
        const val WHEEL_DOWN = "wheelDown"
        const val RIGHT_UP = "rightWheelUp"
        const val RIGHT_DOWN = "rightWheelDown"

        /** The parts of a mouse, as they're called. */
        val MOUSE = linkedMapOf(
            BACK to "Back button", FORWARD to "Forward button", MIDDLE to "Middle click", WHEEL_UP to "Wheel up", WHEEL_DOWN to "Wheel down",
            RIGHT_UP to "Right button + Wheel up", RIGHT_DOWN to "Right button + Wheel down",
        )
        val ARROWS = mapOf('L' to '←', 'R' to '→', 'U' to '↑', 'D' to '↓')
        /** The most strokes a line has. */
        const val LONGEST = 4
        private val PLAIN_WHEEL = setOf(WHEEL_UP, WHEEL_DOWN)
        private val EDITING = setOf(KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_V, KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_Z)
        private val ONLY_MODS = setOf(
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT, KeyEvent.KEYCODE_FUNCTION, KeyEvent.KEYCODE_CAPS_LOCK, KeyEvent.KEYCODE_NUM_LOCK,
        )
        private val SYSTEM = setOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_APP_SWITCH, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT,
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_SYSRQ, KeyEvent.KEYCODE_UNKNOWN,
        )
        /** Keys that don't type or move anything, so they can be used by themselves. */
        private val ALONE = (KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12).toSet() +
            setOf(KeyEvent.KEYCODE_REFRESH, KeyEvent.KEYCODE_SEARCH, KeyEvent.KEYCODE_FORWARD, KeyEvent.KEYCODE_BOOKMARK, KeyEvent.KEYCODE_EXPLORER, KeyEvent.KEYCODE_BREAK, KeyEvent.KEYCODE_SCROLL_LOCK, KeyEvent.KEYCODE_INSERT)

        fun of(c: Combo) = Trigger(By.KEYS, "${c.key}", c.ctrl, c.shift, c.alt)
        fun line(strokes: String) = Trigger(By.LINE, strokes)

        fun read(id: String): Trigger? {
            val (by, mods, what) = id.split('.', limit = 3).takeIf { it.size == 3 } ?: return null
            val kind = By.entries.firstOrNull { "${it.code}" == by } ?: return null
            return Trigger(kind, what, 'c' in mods, 's' in mods, 'a' in mods).takeIf { what.isNotEmpty() && it.id == id }
        }
    }
}

/**
 * What every trigger does: the ones secur-ify comes with, and over those what the person [changed],
 * as saved: a trigger's id, and the [Shortcut] it's for or "" for nothing. A trigger does one thing, so none can clash.
 */
class Binds(val changed: Map<String, String> = emptyMap()) {
    private val now: Map<Trigger, Shortcut> = LinkedHashMap<Trigger, Shortcut>().apply {
        // What they chose themselves comes first, so that's what lists and hints show.
        for ((id, to) in changed) { val t = Trigger.read(id) ?: continue; Shortcut.entries.firstOrNull { it.name == to }?.let { put(t, it) } }
        // Something a newer version can do and this one can't is left as it's made.
        for ((t, s) in MADE) if (changed[t.id] != "" && t !in this) put(t, s)
    }

    fun of(t: Trigger): Shortcut? = now[t]

    /** What a key press means here, or null to leave it to the page. */
    fun of(c: Combo): Shortcut? = of(Trigger.of(c)) ?: c.takeIf { it.key in KeyEvent.KEYCODE_2..KeyEvent.KEYCODE_8 }?.let { of(Trigger.of(it.copy(key = KeyEvent.KEYCODE_1))) }?.takeIf { it == PICK_TAB }

    /** Everything that asks for [s], what they chose first. */
    fun waysTo(s: Shortcut, by: By? = null): List<Trigger> = now.entries.filter { it.value == s && (by == null || it.key.by == by) }.map { it.key }

    fun all(by: By): List<Pair<Trigger, Shortcut>> = now.entries.filter { it.key.by == by }.map { it.key to it.value }

    /** These with [t] doing [s], or nothing. What's the same as it came isn't kept. */
    fun with(t: Trigger, s: Shortcut?): Map<String, String> = if (MADE[t] == s) changed - t.id else changed + (t.id to (s?.name ?: ""))

    /** These with everything of one kind as it came. */
    fun reset(by: By): Map<String, String> = changed.filterKeys { Trigger.read(it)?.by != by }

    fun changedIn(by: By) = changed.keys.count { Trigger.read(it)?.by == by }

    companion object {
        /** What the app comes with. The lines are much like those of Microsoft Edge. */
        val MADE: Map<Trigger, Shortcut> = buildMap {
            for (s in Shortcut.entries) for (c in s.combos) put(Trigger.of(c), s)
            fun mouse(what: String, s: Shortcut, ctrl: Boolean = false) = put(Trigger(By.MOUSE, what, ctrl), s)
            mouse(Trigger.BACK, Shortcut.BACK)
            mouse(Trigger.FORWARD, Shortcut.FORWARD)
            mouse(Trigger.MIDDLE, GLIDE)
            mouse(Trigger.WHEEL_UP, ZOOM_IN, ctrl = true)
            mouse(Trigger.WHEEL_DOWN, ZOOM_OUT, ctrl = true)
            mouse(Trigger.RIGHT_UP, LAST_TAB)
            mouse(Trigger.RIGHT_DOWN, NEXT_TAB)
            for ((line, s) in listOf(
                "L" to Shortcut.BACK, "R" to Shortcut.FORWARD, "U" to TOP, "D" to BOTTOM, "UD" to RELOAD, "DR" to CLOSE_TAB, "LU" to REOPEN,
                "RU" to NEW_TAB, "UL" to LAST_TAB, "UR" to NEXT_TAB, "RD" to ALL_TABS, "LD" to HOME,
            )) put(Trigger.line(line), s)
        }
    }
}

/** Tells which way a line goes as it's drawn: a new letter each time it clearly turns. [step] is how far counts. */
class Strokes(private val step: Float) {
    private var x = 0f
    private var y = 0f
    var drawn = ""
        private set

    fun start(atX: Float, atY: Float) { x = atX; y = atY; drawn = "" }

    /** The line goes on to here. True when that was a new stroke. */
    fun move(toX: Float, toY: Float): Boolean {
        val dx = toX - x
        val dy = toY - y
        if (hypot(dx, dy) < step) return false
        x = toX
        y = toY
        // Something between two directions is the line turning a corner, or a shaky hand.
        val to = when {
            abs(dx) > abs(dy) * 1.6f -> if (dx > 0) 'R' else 'L'
            abs(dy) > abs(dx) * 1.6f -> if (dy > 0) 'D' else 'U'
            else -> return false
        }
        if (drawn.lastOrNull() == to) return false
        drawn += to
        return true
    }
}
