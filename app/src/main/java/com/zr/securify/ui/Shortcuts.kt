package com.zr.securify.ui

import android.view.KeyEvent

/** One way to press a shortcut. */
data class Combo(val key: Int, val ctrl: Boolean = false, val shift: Boolean = false, val alt: Boolean = false) {
    /** How it's written on the keyboard, like "Ctrl + Shift + T". */
    val text: String
        get() = listOfNotNull("Ctrl".takeIf { ctrl }, "Alt".takeIf { alt }, "Shift".takeIf { shift }, keyName(key)).joinToString(" + ")
}

private fun ctrl(key: Int) = Combo(key, ctrl = true)
private fun ctrlShift(key: Int) = Combo(key, ctrl = true, shift = true)
private fun alt(key: Int) = Combo(key, alt = true)

internal fun keyName(k: Int): String = when (k) {
    in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> ('A' + (k - KeyEvent.KEYCODE_A)).toString()
    in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> ('0' + (k - KeyEvent.KEYCODE_0)).toString()
    in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12 -> "F${k - KeyEvent.KEYCODE_F1 + 1}"
    KeyEvent.KEYCODE_TAB -> "Tab"
    KeyEvent.KEYCODE_DPAD_LEFT -> "←"
    KeyEvent.KEYCODE_DPAD_RIGHT -> "→"
    KeyEvent.KEYCODE_FORWARD_DEL -> "Delete"
    KeyEvent.KEYCODE_DEL -> "Backspace"
    KeyEvent.KEYCODE_ENTER -> "Enter"
    KeyEvent.KEYCODE_ESCAPE -> "Esc"
    KeyEvent.KEYCODE_MOVE_HOME -> "Home"
    KeyEvent.KEYCODE_MOVE_END -> "End"
    KeyEvent.KEYCODE_SPACE -> "Space"
    KeyEvent.KEYCODE_EQUALS -> "+"
    KeyEvent.KEYCODE_MINUS -> "-"
    KeyEvent.KEYCODE_COMMA -> ","
    KeyEvent.KEYCODE_SLASH -> "/"
    KeyEvent.KEYCODE_BACKSLASH -> "\\"
    KeyEvent.KEYCODE_DPAD_UP -> "↑"
    KeyEvent.KEYCODE_DPAD_DOWN -> "↓"
    KeyEvent.KEYCODE_PAGE_UP -> "Page up"
    KeyEvent.KEYCODE_PAGE_DOWN -> "Page down"
    KeyEvent.KEYCODE_INSERT -> "Insert"
    KeyEvent.KEYCODE_PERIOD -> "."
    KeyEvent.KEYCODE_SEMICOLON -> ";"
    KeyEvent.KEYCODE_APOSTROPHE -> "'"
    KeyEvent.KEYCODE_LEFT_BRACKET -> "["
    KeyEvent.KEYCODE_RIGHT_BRACKET -> "]"
    KeyEvent.KEYCODE_GRAVE -> "`"
    KeyEvent.KEYCODE_PLUS, KeyEvent.KEYCODE_NUMPAD_ADD -> "Number +"
    KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> "Number -"
    in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> "Number ${k - KeyEvent.KEYCODE_NUMPAD_0}"
    KeyEvent.KEYCODE_SEARCH -> "Search key"
    KeyEvent.KEYCODE_REFRESH -> "Refresh key"
    KeyEvent.KEYCODE_FORWARD -> "Forward key"
    KeyEvent.KEYCODE_NUMPAD_ENTER -> ""
    // The rest by Android's own names, like "MEDIA_PLAY" as "Media play".
    else -> KeyEvent.keyCodeToString(k).removePrefix("KEYCODE_").lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}

/**
 * Everything a keyboard can do in the browser, the way desktop browsers do it. The first
 * way to press each one is the one the list shows. People can change which keys, mouse buttons and lines
 * ask for each of these in Settings; those changes are in [Binds], and the ones here are what it comes with.
 * [repeats] ones go on while the keys are held.
 */
enum class Shortcut(val group: String, val label: String, vararg val combos: Combo, val repeats: Boolean = false) {
    NEW_TAB("Tabs", "New tab", ctrl(KeyEvent.KEYCODE_T)),
    SECURE_TAB("Tabs", "New secure tab", ctrlShift(KeyEvent.KEYCODE_N)),
    NEW_WINDOW("Tabs", "New window", ctrl(KeyEvent.KEYCODE_N)),
    CLOSE_TAB("Tabs", "Close the tab", ctrl(KeyEvent.KEYCODE_W), ctrl(KeyEvent.KEYCODE_F4)),
    REOPEN("Tabs", "Open the last closed tab again", ctrlShift(KeyEvent.KEYCODE_T)),
    NEXT_TAB("Tabs", "Next tab", ctrl(KeyEvent.KEYCODE_TAB), ctrl(KeyEvent.KEYCODE_PAGE_DOWN), repeats = true),
    LAST_TAB("Tabs", "Previous tab", ctrlShift(KeyEvent.KEYCODE_TAB), ctrl(KeyEvent.KEYCODE_PAGE_UP), repeats = true),
    // The number pressed is read separately, so 1 stands for 1 to 8 here.
    PICK_TAB("Tabs", "Go to a tab by its place, 1 to 8", ctrl(KeyEvent.KEYCODE_1)),
    END_TAB("Tabs", "Go to the tab at the end", ctrl(KeyEvent.KEYCODE_9)),
    ALL_TABS("Tabs", "Search your tabs", ctrlShift(KeyEvent.KEYCODE_A)),
    SPLIT("Tabs", "Split the screen", ctrl(KeyEvent.KEYCODE_BACKSLASH)),
    NEXT_PANE("Tabs", "Next pane", Combo(KeyEvent.KEYCODE_DPAD_RIGHT, ctrl = true, alt = true)),
    LAST_PANE("Tabs", "Previous pane", Combo(KeyEvent.KEYCODE_DPAD_LEFT, ctrl = true, alt = true)),
    DUPLICATE("Tabs", "Duplicate the tab"),

    ADDRESS("Pages", "Go to the address bar", ctrl(KeyEvent.KEYCODE_L), alt(KeyEvent.KEYCODE_D), Combo(KeyEvent.KEYCODE_F6), Combo(KeyEvent.KEYCODE_SEARCH)),
    BACK("Pages", "Back", alt(KeyEvent.KEYCODE_DPAD_LEFT)),
    FORWARD("Pages", "Forward", alt(KeyEvent.KEYCODE_DPAD_RIGHT), Combo(KeyEvent.KEYCODE_FORWARD)),
    HOME("Pages", "Home page", alt(KeyEvent.KEYCODE_MOVE_HOME)),
    RELOAD("Pages", "Reload", ctrl(KeyEvent.KEYCODE_R), Combo(KeyEvent.KEYCODE_F5), Combo(KeyEvent.KEYCODE_REFRESH)),
    FRESH("Pages", "Reload without the cache", ctrlShift(KeyEvent.KEYCODE_R), ctrl(KeyEvent.KEYCODE_F5), Combo(KeyEvent.KEYCODE_F5, shift = true)),
    STOP("Pages", "Stop loading"),
    TOP("Pages", "To the top of the page"),
    BOTTOM("Pages", "To the end of the page"),
    SCREEN_UP("Pages", "Up one screen", repeats = true),
    SCREEN_DOWN("Pages", "Down one screen", repeats = true),
    GLIDE("Pages", "Scroll by moving the mouse"),
    FIND("Pages", "Find in the page", ctrl(KeyEvent.KEYCODE_F)),
    FIND_NEXT("Pages", "Next match", ctrl(KeyEvent.KEYCODE_G), Combo(KeyEvent.KEYCODE_F3), repeats = true),
    FIND_LAST("Pages", "Previous match", ctrlShift(KeyEvent.KEYCODE_G), Combo(KeyEvent.KEYCODE_F3, shift = true), repeats = true),
    ZOOM_IN("Pages", "Bigger", ctrl(KeyEvent.KEYCODE_EQUALS), ctrlShift(KeyEvent.KEYCODE_EQUALS), ctrl(KeyEvent.KEYCODE_PLUS), ctrl(KeyEvent.KEYCODE_NUMPAD_ADD), repeats = true),
    ZOOM_OUT("Pages", "Smaller", ctrl(KeyEvent.KEYCODE_MINUS), ctrl(KeyEvent.KEYCODE_NUMPAD_SUBTRACT), repeats = true),
    ZOOM_RESET("Pages", "Usual size", ctrl(KeyEvent.KEYCODE_0), ctrl(KeyEvent.KEYCODE_NUMPAD_0)),
    PRINT("Pages", "Print or save as PDF", ctrl(KeyEvent.KEYCODE_P)),
    WHOLE_SCREEN("Pages", "Whole screen", Combo(KeyEvent.KEYCODE_F11)),

    COPY_ADDRESS("Pages", "Copy the address"),
    SHARE("Pages", "Share the page"),
    READER("Pages", "Reader mode"),
    TRANSLATE("Pages", "Translate"),
    DESKTOP("Pages", "Desktop site on or off"),
    SAVE_MEDIA("Pages", "Save from the page"),
    SAVE_PAGE("Pages", "Save for offline"),

    RESET("Privacy", "Reset identity", ctrlShift(KeyEvent.KEYCODE_X)),
    CLEAR_SITE("Privacy", "Clear this site's data", ctrlShift(KeyEvent.KEYCODE_FORWARD_DEL), ctrlShift(KeyEvent.KEYCODE_DEL)),
    CLEAR_HISTORY("Privacy", "Clear all history"),
    SECURE_MODE("Privacy", "Secure mode on or off"),
    LOCK_SECURE("Privacy", "Lock secure tabs"),
    AD_BLOCK("Privacy", "Ad blocker on or off"),
    TOR_ROUTE("Privacy", "New Tor circuits"),

    BOOKMARK("Library", "Bookmark this page", ctrl(KeyEvent.KEYCODE_D)),
    BOOKMARKS("Library", "Bookmarks", ctrlShift(KeyEvent.KEYCODE_O)),
    HISTORY("Library", "History", ctrl(KeyEvent.KEYCODE_H)),
    DOWNLOADS("Library", "Downloads", ctrl(KeyEvent.KEYCODE_J)),
    NOTES("Library", "Notes", ctrlShift(KeyEvent.KEYCODE_Y)),
    FILES("Library", "Files"),
    MENU("Library", "The menu"),
    SETTINGS("Library", "Settings", ctrl(KeyEvent.KEYCODE_COMMA)),
    HELP("Library", "This list", ctrl(KeyEvent.KEYCODE_SLASH)),

    DEV_TOOLS("Developer tools", "Open or close them", Combo(KeyEvent.KEYCODE_F12), ctrlShift(KeyEvent.KEYCODE_I)),
    DEV_PICK("Developer tools", "Pick an element", ctrlShift(KeyEvent.KEYCODE_C)),
    DEV_CONSOLE("Developer tools", "Console", ctrlShift(KeyEvent.KEYCODE_J)),
    ;

    /** Whether it has to do with the developer tools, which stay out of the way until they're turned on. */
    val dev get() = group == "Developer tools"

    companion object {
        private val byCombo: Map<Combo, Shortcut> = buildMap { for (s in Shortcut.entries) for (c in s.combos) put(c, s) }

        /** What a key press means here, or null to leave it to the page. */
        fun of(key: Int, ctrl: Boolean, shift: Boolean, alt: Boolean): Shortcut? {
            val k = when (key) {
                in KeyEvent.KEYCODE_2..KeyEvent.KEYCODE_8 -> KeyEvent.KEYCODE_1
                else -> key
            }
            return byCombo[Combo(k, ctrl, shift, alt)]
        }
    }
}

/**
 * What a keyboard does in the files panel, once it's what was touched last. These come before the
 * browser's own there, so F5 looks at the folder again and not at the page.
 */
enum class FileKey(val label: String, vararg val combos: Combo) {
    ALL("Pick everything", ctrl(KeyEvent.KEYCODE_A)),
    DELETE("Delete what's picked", Combo(KeyEvent.KEYCODE_FORWARD_DEL), Combo(KeyEvent.KEYCODE_FORWARD_DEL, shift = true)),
    COPY("Copy", ctrl(KeyEvent.KEYCODE_C)),
    CUT("Move", ctrl(KeyEvent.KEYCODE_X)),
    PASTE("Put it here", ctrl(KeyEvent.KEYCODE_V)),
    RENAME("Rename", Combo(KeyEvent.KEYCODE_F2)),
    OPEN("Open", Combo(KeyEvent.KEYCODE_ENTER), Combo(KeyEvent.KEYCODE_NUMPAD_ENTER)),
    UP("Up one folder", Combo(KeyEvent.KEYCODE_DEL), alt(KeyEvent.KEYCODE_DPAD_UP), alt(KeyEvent.KEYCODE_DPAD_LEFT)),
    NEW_FOLDER("New folder", ctrlShift(KeyEvent.KEYCODE_N)),
    REFRESH("Look again", Combo(KeyEvent.KEYCODE_F5), ctrl(KeyEvent.KEYCODE_R)),
    STOP("Stop picking", Combo(KeyEvent.KEYCODE_ESCAPE)),
    ;

    companion object {
        fun of(key: Int, ctrl: Boolean, shift: Boolean, alt: Boolean): FileKey? = Combo(key, ctrl, shift, alt).let { c -> entries.firstOrNull { c in it.combos } }
    }
}

/** What a keyboard does in the viewer for pictures and videos, over the whole screen or in a pane. */
enum class ViewKey(val label: String, vararg val combos: Combo, val repeats: Boolean = false) {
    NEXT("Next picture or video", Combo(KeyEvent.KEYCODE_DPAD_RIGHT), Combo(KeyEvent.KEYCODE_PAGE_DOWN), Combo(KeyEvent.KEYCODE_MEDIA_NEXT), repeats = true),
    LAST("Previous picture or video", Combo(KeyEvent.KEYCODE_DPAD_LEFT), Combo(KeyEvent.KEYCODE_PAGE_UP), Combo(KeyEvent.KEYCODE_MEDIA_PREVIOUS), repeats = true),
    START("The first one", Combo(KeyEvent.KEYCODE_MOVE_HOME)),
    END("The one at the end", Combo(KeyEvent.KEYCODE_MOVE_END)),
    PLAY("Play or pause a video", Combo(KeyEvent.KEYCODE_SPACE), Combo(KeyEvent.KEYCODE_K), Combo(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)),
    SKIP("Skip 10 seconds", Combo(KeyEvent.KEYCODE_DPAD_RIGHT, shift = true), Combo(KeyEvent.KEYCODE_L), Combo(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD), repeats = true),
    SKIP_BACK("Go back 10 seconds", Combo(KeyEvent.KEYCODE_DPAD_LEFT, shift = true), Combo(KeyEvent.KEYCODE_J), Combo(KeyEvent.KEYCODE_MEDIA_REWIND), repeats = true),
    MUTE("Sound on or off", Combo(KeyEvent.KEYCODE_M)),
    ZOOM_IN("Zoom in", Combo(KeyEvent.KEYCODE_EQUALS), Combo(KeyEvent.KEYCODE_EQUALS, shift = true), ctrl(KeyEvent.KEYCODE_EQUALS), Combo(KeyEvent.KEYCODE_PLUS), Combo(KeyEvent.KEYCODE_NUMPAD_ADD), repeats = true),
    ZOOM_OUT("Zoom out", Combo(KeyEvent.KEYCODE_MINUS), ctrl(KeyEvent.KEYCODE_MINUS), Combo(KeyEvent.KEYCODE_NUMPAD_SUBTRACT), repeats = true),
    ZOOM_RESET("Whole picture", Combo(KeyEvent.KEYCODE_0), ctrl(KeyEvent.KEYCODE_0), Combo(KeyEvent.KEYCODE_NUMPAD_0)),
    TURN("Turn a picture right", Combo(KeyEvent.KEYCODE_R)),
    TURN_BACK("Turn a picture left", Combo(KeyEvent.KEYCODE_R, shift = true)),
    CLOSE("Close it", Combo(KeyEvent.KEYCODE_ESCAPE)),
    ;

    companion object {
        fun of(key: Int, ctrl: Boolean, shift: Boolean, alt: Boolean): ViewKey? = Combo(key, ctrl, shift, alt).let { c -> entries.firstOrNull { c in it.combos } }
    }
}

/** A viewer that's open, as the keyboard sees it: whether the keys are for it, and what they do. */
class ViewKeys(val mine: () -> Boolean, val run: (ViewKey) -> Boolean)

/** The files panel, as the keyboard sees it. */
class FileKeys(
    /** Whether the keys are for the panel: nothing lies over it, and beside the page it was touched last. */
    val mine: () -> Boolean,
    /** Does it, and answers whether there was anything to do. */
    val run: (FileKey) -> Boolean,
)
