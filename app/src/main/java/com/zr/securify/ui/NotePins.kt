package com.zr.securify.ui

import android.graphics.Bitmap
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.data.Ink
import com.zr.securify.data.Note
import com.zr.securify.data.NotePic
import com.zr.securify.data.NotePin
import com.zr.securify.data.NoteText
import com.zr.securify.data.ThemeArea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

// Notes that hang on a part of a page, like a box to type in. The page's script draws them and finds their parts
// (PageParts.PINS); here is what it's told, what it answers, and picking the part.

/** What a page is told of the notes that hang on it. */
internal object PinWords {
    private fun hex(c: Int) = "#%06x".format(c and 0xffffff)

    /** A note's words with their looks, and its pictures as [shots] has them so far. */
    fun of(n: Note, colors: NoteColors, shots: (NotePic) -> String?): JSONObject {
        val runs = JSONArray()
        val pics = JSONArray()
        for (r in n.body.clean().runs) {
            val l = r.look
            if (l.pic != null) { shots(l.pic)?.let { runs.put(JSONObject().put("p", pics.length())); pics.put(it) }; continue }
            runs.put(JSONObject().put("t", n.body.clean().text.substring(r.from, r.to)).apply {
                if (l.bold) put("b", 1); if (l.italic) put("i", 1); if (l.under) put("u", 1); if (l.strike) put("s", 1)
                if (l.size != 0) put("z", l.size / 100.0)
                if (l.color != 0 || l.back != 0) put("c", hex(colors.color(l.color, l.back)))
                if (l.back != 0) put("g", hex(colors.back(l.back)))
            })
        }
        val p = n.pin!!
        return JSONObject().put("id", n.id).put("runs", runs).put("pics", pics).put("dx", p.dx).put("dy", p.dy).put("small", p.small)
            .put("pin", JSONObject().put("tag", p.tag).put("id", p.id).put("name", p.name).put("type", p.type).put("label", p.label).put("css", p.css).put("field", p.field))
    }

    fun look(colors: NoteColors): JSONObject = JSONObject().put("b", hex(colors.ground)).put("i", hex(colors.ink)).put("a", hex(colors.accent))
        .put("h", hex(Ink.mix(colors.ground, colors.accent, 0.14f))).put("l", hex(Ink.mix(colors.ground, colors.ink, 0.22f)))

    /** What the page's script says of a part, as a pin on [url]. Only plain, short words are taken from it. */
    fun read(raw: String?, url: String): NotePin? = runCatching {
        val o = JSONObject(raw!!)
        fun s(k: String, most: Int = 80) = o.optString(k).take(most)
        NotePin(NotePin.pageOf(url), tag = s("tag", 40).ifEmpty { return null }, id = s("id"), name = s("name"), type = s("type", 20), label = s("label"), css = s("css", 600), field = o.optBoolean("field"))
    }.getOrNull()
}

@Stable
internal class NotePins(private val app: AppState) {
    /** Someone is picking a part of this tab's page, for the note [id], or for a new one. */
    class Picking(val tab: BrowserTab, val id: String?, val url: String) {
        var part by mutableStateOf<NotePin?>(null)
        var secret = false
        var wider by mutableStateOf(false)
        var back by mutableStateOf(false)
    }
    var picking by mutableStateOf<Picking?>(null)
        private set

    /** How notes look in the version of the theme that shows now. */
    var colors: NoteColors? = null
    /** Small pictures for the page, as they've been read. */
    private val shots = HashMap<String, String?>()

    private fun shot(p: NotePic): String? {
        if (p.path in shots) return shots[p.path]
        shots[p.path] = null
        app.ui.launch {
            val made = withContext(Dispatchers.IO) {
                readPicture(p, 480)?.let { b -> ByteArrayOutputStream().use { out -> b.compress(Bitmap.CompressFormat.JPEG, 82, out); Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP) } }
            }
            if (made != null) { shots[p.path] = made; tell() }
        }
        return null
    }

    /** What the page at [url] should show, or null when nothing hangs on it. [width] is how wide it's drawn, in pixels. */
    fun forPage(url: String, width: Int): String? {
        val look = colors ?: return null
        if (!app.settings.notesOnPages) return null
        val list = app.notes.pinnedOn(url).sortedBy { it.made }
        if (list.isEmpty()) return null
        return JSONObject().put("k", "pins").put("list", JSONArray(list.map { PinWords.of(it, look, ::shot) })).put("look", PinWords.look(look))
            .put("w", wide(width)).toString()
    }

    private fun wide(px: Int) = (px / app.activity.resources.displayMetrics.density).toInt()

    /** Tells every open page what hangs on it now. Pages that have nothing new hear nothing. */
    fun tell() { for (t in app.host.tabs.values.toList()) t.sendPins() }

    // ---- What's done to a note on the page ----

    fun onPage(e: Map<String, Any?>) {
        val n = app.notes.note(e["note"] as? String ?: return) ?: return
        if (n.pin == null) return
        when (e["do"]) {
            "move" -> app.notes.pin(n.id) { it.copy(dx = (e["dx"] as? Int ?: 0).coerceIn(-5000, 5000), dy = (e["dy"] as? Int ?: 0).coerceIn(-5000, 5000)) }
            "small" -> app.notes.pin(n.id) { it.copy(small = e["on"] == true) }
            "edit" -> app.openNotes(id = n.id)
            "remove" -> { app.notes.remove(n); app.ui.snack("Note deleted", "Undo") { app.notes.put(n) } }
        }
    }

    fun unpin(n: Note) {
        app.notes.pin(n.id) { null }
        app.ui.snack("Unpinned", "Undo") { app.notes.note(n.id)?.let { app.notes.put(it.copy(pin = n.pin)) } }
    }

    /** Scrolls the page to a note that hangs on it. */
    fun show(tab: BrowserTab, id: String) { app.host.tabs[tab.id]?.askPins(JSONObject().put("k", "show").put("id", id)) }

    // ---- Picking a part ----

    /** Lets them pick a part of [tab]'s page for the note [id], or for a new one. [held] starts with what was pressed last. */
    fun start(tab: BrowserTab, id: String? = null, held: Boolean = false) {
        stop()
        val page = app.host.tabs[tab.id] ?: return
        if (!page.askPins(JSONObject().put("k", "pick").put("look", colors?.let(PinWords::look)).put("w", wide(page.webView?.width ?: 0)))) { app.ui.toast("Reload the page, then try again"); return }
        picking = Picking(tab, id, tab.url)
        page.pinPick = { x, y -> take(page, x, y) }
        if (held) page.pressed.let { (x, y) -> take(page, x, y) }
    }

    private fun take(page: com.zr.securify.web.TabHolder, x: Float, y: Float) { page.askPins(JSONObject().put("k", "take").put("x", x.toDouble()).put("y", y.toDouble())) }

    fun grow(by: Int) { picking?.let { app.host.tabs[it.tab.id]?.askPins(JSONObject().put("k", "grow").put("by", by)) } }

    fun onPart(tab: BrowserTab?, raw: String?) {
        val p = picking?.takeIf { it.tab === tab } ?: return
        p.part = PinWords.read(raw, p.tab.url) ?: return
        val o = JSONObject(raw!!)
        p.secret = o.optBoolean("secret"); p.wider = o.optBoolean("wider"); p.back = o.optBoolean("back")
    }

    fun stop() {
        val p = picking ?: return
        picking = null
        app.host.tabs[p.tab.id]?.let { it.pinPick = null; it.askPins(JSONObject().put("k", "done")) }
    }

    /** Hangs the note on what was picked, or starts one that will. */
    fun done() {
        val p = picking ?: return
        val pin = p.part ?: return
        stop()
        val site = Note.siteOf(p.tab.url)
        val n = p.id?.let(app.notes::note)
        if (n != null) {
            app.notes.put(n.copy(site = site, pin = pin.copy(all = n.pin?.all == true)))
            app.ui.notify("Pinned to ${pin.title}", Icons.Rounded.PushPin, listOf("Undo" to { app.notes.put(n) }))
        } else app.openNotes(new = site, pin = pin)
        if (p.secret) app.ui.notify("Notes aren't locked", Icons.Rounded.PushPin, detail = "Anyone with this device can read a password in one", long = true)
    }
}

/** What's told to whoever picks a part of a page, over its lower end. The page itself can still be scrolled. */
@Composable
internal fun PinPickLayer(pins: NotePins) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val colors = noteColors()
    // Every open page shows its notes as they are now, in the colours that show now.
    LaunchedEffect(colors) { pins.colors = colors; snapshotFlow { app.notes.list.toList() to app.settings.notesOnPages }.collect { pins.tell() } }
    val p = pins.picking
    val last = remember { arrayOfNulls<NotePins.Picking>(1) }
    if (p != null) last[0] = p
    BackHandler(p != null) { pins.stop() }
    // Another tab or page is no place to go on picking.
    if (p != null && (app.model.focusedTab !== p.tab || p.tab.url != p.url || p.tab.showHome)) LaunchedEffect(Unit) { pins.stop() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(p != null, enter = slideInVertically(Motion.move()) { it } + fadeIn(Motion.fade()), exit = slideOutVertically(Motion.move()) { it } + fadeOut(Motion.fade())) {
            val now = last[0] ?: return@AnimatedVisibility
            Surface(
                Modifier.padding(16.dp).widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(26.dp), color = App.colors.sheet, contentColor = cs.onSurface, shadowElevation = 14.dp,
                border = BorderStroke(0.5.dp, cs.outlineVariant.copy(alpha = 0.6f)),
            ) {
                AnimatedContent(now.part != null, transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "part") { got ->
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!got) {
                            Icon(Icons.Rounded.TouchApp, null, tint = cs.primary)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Tap a part of the page", style = MaterialTheme.typography.titleSmall)
                                Text("A box to type in, a button, anything", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            IconButton({ pins.stop() }) { Icon(Icons.Rounded.Close, "Cancel") }
                        } else {
                            val part = now.part ?: return@Row
                            Column(Modifier.weight(1f)) {
                                Text(part.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (part.field) "Tap the note later to fill this in" else "Tap another part to change it", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2)
                            }
                            IconButton({ pins.grow(-1) }, enabled = now.back) { Icon(Icons.Rounded.UnfoldLess, "Smaller part") }
                            IconButton({ pins.grow(1) }, enabled = now.wider) { Icon(Icons.Rounded.UnfoldMore, "Bigger part") }
                            IconButton({ pins.stop() }) { Icon(Icons.Rounded.Close, "Cancel") }
                            Button({ pins.done() }, Modifier.padding(start = 4.dp, end = 4.dp)) { Text("Pin") }
                        }
                    }
                }
            }
        }
    }
}
