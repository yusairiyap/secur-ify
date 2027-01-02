package com.zr.securify.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.zr.securify.data.SiteLink

/**
 * Several bookmarks, folders or pages of the history picked at once, the same way as files: Ctrl and Shift with a
 * click, a box drawn with the mouse, or a hold. A folder is "d:" and its id, a page "m:" and its address.
 */
@Stable
internal class LinkPicks {
    val picked = mutableStateListOf<String>()
    val on get() = picked.isNotEmpty()
    /** Where a range picked with Shift starts. */
    private var anchor: String? = null
    /** Ctrl and Shift, as they were when a click began. */
    var ctrl = false
    var shift = false

    operator fun contains(key: String) = key in picked

    fun toggle(key: String) { anchor = key; if (!picked.remove(key)) picked.add(key) }

    /** A click on [key] in a list with this [order]. False when it's a plain one, which opens it. */
    fun click(key: String, order: List<String>): Boolean {
        val from = order.indexOf(anchor)
        val to = order.indexOf(key)
        when {
            shift && from >= 0 && to >= 0 -> for (i in minOf(from, to)..maxOf(from, to)) if (order[i] !in picked) picked.add(order[i])
            ctrl || shift || on -> toggle(key)
            else -> { anchor = key; return false }
        }
        return true
    }

    fun clear() { picked.clear(); anchor = null }
    fun all(order: List<String>) { if (picked.size == order.size && picked.containsAll(order)) clear() else { picked.clear(); picked.addAll(order) } }

    /** What a box touches [now] joins what was picked before it ([was]). */
    fun boxed(now: Set<String>, was: List<String>) { picked.removeAll { it !in now && it !in was }; picked.addAll(now.filter { it !in picked }) }

    /** What isn't there any more is let go of. */
    fun keep(there: Collection<String>) { val s = there.toHashSet(); picked.removeAll { it !in s } }

    val links: Set<String> get() = picked.mapNotNullTo(LinkedHashSet()) { k -> k.takeIf { it.startsWith("m:") }?.substring(2) }
    val dirs: Set<String> get() = picked.mapNotNullTo(LinkedHashSet()) { k -> k.takeIf { it.startsWith("d:") }?.substring(2) }
}

/** Keeps [picks] told of Ctrl and Shift, before whatever is clicked hears of it. */
internal fun Modifier.pickKeys(picks: LinkPicks): Modifier = pointerInput(picks) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type != PointerEventType.Press) continue
            picks.ctrl = e.keyboardModifiers.isCtrlPressed || e.keyboardModifiers.isMetaPressed
            picks.shift = e.keyboardModifiers.isShiftPressed
        }
    }
}

/** The tick on something that's picked. */
@Composable
internal fun PickTick(on: Boolean, modifier: Modifier = Modifier) = PopVisible(on, modifier) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.padding(6.dp).size(26.dp).background(cs.primary, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Check, "Picked", Modifier.size(17.dp), tint = cs.onPrimary)
    }
}

/** What can be done with everything that's picked. [bookmarks] can be moved too. */
@Composable
internal fun PickButtons(picks: LinkPicks, order: List<String>, bookmarks: Boolean, done: () -> Unit) {
    val app = LocalApp.current
    IconButton({ picks.all(order) }) { Icon(Icons.Rounded.SelectAll, "Pick all") }
    if (picks.links.isNotEmpty()) IconButton({ app.openPicked(picks); done() }) { Icon(Icons.Rounded.Tab, "Open in new tabs") }
    if (bookmarks) IconButton({ app.movePicked(picks) }) { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, "Move picked") }
    else IconButton({ app.copyPicked(picks) }) { Icon(Icons.Rounded.ContentCopy, "Copy links") }
    IconButton({ app.deletePicked(picks, bookmarks) }) { Icon(Icons.Outlined.DeleteOutline, "Delete picked", tint = MaterialTheme.colorScheme.error) }
    IconButton({ picks.clear() }) { Icon(Icons.Rounded.Close, "Stop picking") }
}

/** Opens [url] in a tab behind the one that's open, as a middle click on a link does. */
internal fun AppState.openBehind(url: String) {
    val tab = model.focusedTab
    model.newTab(url = url, secure = tab.secure, show = false, opener = tab.id)
}

internal fun AppState.openPicked(picks: LinkPicks) {
    val urls = picks.links
    for (u in urls) openBehind(u)
    picks.clear()
    ui.toast(if (urls.size == 1) "Opened in a tab behind" else "Opened ${urls.size} tabs behind")
}

internal fun AppState.copyPicked(picks: LinkPicks) {
    val n = picks.links.size
    if (n == 0) return
    copyText(picks.links.joinToString("\n"), if (n == 1) "Link" else "$n links")
    picks.clear()
}

internal fun AppState.movePicked(picks: LinkPicks) = ui.launch {
    val to = pickFolder(this@movePicked, picks.dirs.singleOrNull(), title = "Move ${picks.picked.size} to") ?: return@launch
    moveInto(picks, to)
}

/** Moves everything that's picked into a folder, or to the top with "". */
internal fun AppState.moveInto(picks: LinkPicks, folder: String) {
    val undo = library.keepsake()
    val n = library.moveMany(picks.links, picks.dirs, folder)
    picks.clear()
    if (n == 0) return
    val name = if (folder.isEmpty()) "Bookmarks" else library.folder(folder)?.name ?: "the folder"
    ui.notify("Moved $n to $name", Icons.AutoMirrored.Rounded.DriveFileMove, listOf("Undo" to { library.back(undo, folders = true) }))
}

internal fun AppState.deletePicked(picks: LinkPicks, bookmarks: Boolean) {
    val n = picks.picked.size
    if (n == 0) return
    val undo: () -> Unit = if (bookmarks) {
        val was = library.keepsake()
        library.removeMany(picks.links, picks.dirs)
        ({ library.back(was) })
    } else {
        val gone = library.removeHistory(picks.links)
        ({ library.putBack(gone) })
    }
    picks.clear()
    ui.notify(if (n == 1) "Deleted 1" else "Deleted $n", Icons.Outlined.DeleteOutline, listOf("Undo" to undo), long = true)
}

/** The keys for a list of links, the same as in the files panel. Answers whether there was anything to do. */
internal fun AppState.pickKey(k: FileKey, picks: LinkPicks, order: List<String>, bookmarks: Boolean, onUp: () -> Boolean, onNew: () -> Unit, onOpen: (String) -> Unit, onEdit: (SiteLink) -> Unit): Boolean {
    when (k) {
        FileKey.ALL -> { picks.picked.clear(); picks.picked.addAll(order) }
        FileKey.STOP -> { if (!picks.on) return false; picks.clear() }
        FileKey.UP -> return onUp()
        FileKey.NEW_FOLDER -> { if (!bookmarks) return false; onNew() }
        FileKey.PASTE, FileKey.REFRESH -> return false
        else -> {
            if (!picks.on) return false
            when (k) {
                FileKey.DELETE -> deletePicked(picks, bookmarks)
                FileKey.COPY -> copyPicked(picks)
                FileKey.CUT -> if (bookmarks) movePicked(picks)
                FileKey.RENAME -> if (bookmarks) picks.links.singleOrNull()?.takeIf { picks.dirs.isEmpty() }?.let { u -> library.bookmarks.firstOrNull { it.url == u } }?.let(onEdit)
                FileKey.OPEN -> if (picks.picked.size == 1) onOpen(picks.picked.first().also { picks.clear() }) else openPicked(picks)
                else -> Unit
            }
        }
    }
    return true
}
