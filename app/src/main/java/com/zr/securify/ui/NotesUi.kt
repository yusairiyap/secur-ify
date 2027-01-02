package com.zr.securify.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoSizeSelectActual
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.PhotoSizeSelectSmall
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.core.Profiles
import com.zr.securify.data.Note
import com.zr.securify.data.NoteBook
import com.zr.securify.data.NoteLook
import com.zr.securify.data.NotePic
import com.zr.securify.data.NoteSteps
import com.zr.securify.data.NoteText
import com.zr.securify.data.ThemeArea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

// Notes: about the site that's open, or general ones. The list, and the page a note is written on.

/** The site [tab]'s notes are kept under, or "" on the home page and behind a lock. */
internal fun AppState.noteSite(tab: BrowserTab): String = if (tab.showHome || tab.veiled) "" else Note.siteOf(tab.url)

/** How many notes there are about the site [tab] shows, for the badge. */
internal fun AppState.notesOn(tab: BrowserTab): Int = notes.count(noteSite(tab))

/** What the panel starts with: the list, a [fresh] note for a site or a general one, or the note [id]. */
internal class NotesStart(val fresh: String? = null, val id: String? = null, val pin: com.zr.securify.data.NotePin? = null)

/** Opens the notes as a panel, like downloads. [new] starts one for that site, or a general one with "", hanging on [pin] if there is one. */
fun AppState.openNotes(new: String? = null, id: String? = null, pin: com.zr.securify.data.NotePin? = null) = ui.launch {
    notesCard?.let { ui.close(it, null) }
    val url = ui.sheet<String>(area = ThemeArea.LIBRARY) { NotesPanel(NotesStart(new, id, pin), card = false) }
    if (url != null) model.navigate(model.focusedTab, url)
}

/** The toolbar's button at [at]. On a tablet the notes float under it, and the page stays usable. A second tap puts them away. */
fun AppState.tapNotes(at: Rect) {
    notesCard?.let { ui.close(it, null); return }
    val c = activity.resources.configuration
    if (minOf(c.screenWidthDp, c.screenHeightDp) < 600) { openNotes(); return }
    ui.launch {
        ui.closePopups()
        try {
            val url = ui.stay<String>(under(at), { notesCard = it }) { NotesCard() }
            if (url != null) model.navigate(model.focusedTab, url)
        } finally { notesCard = null }
    }
}

@Composable
private fun OverlayScope.NotesCard() {
    val c = LocalConfiguration.current
    Surface(
        Modifier.width(400.dp).heightIn(max = (c.screenHeightDp * 0.72f).coerceAtMost(620f).dp).pointerInput(Unit) { detectTapGestures { } },
        shape = RoundedCornerShape(26.dp), color = App.colors.sheet, contentColor = MaterialTheme.colorScheme.onSurface, shadowElevation = 16.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) { NotesPanel(NotesStart(), card = true) }
}

private enum class Shelf(val label: String) { SITE("This site"), GENERAL("General"), ALL("All") }

/** The list of notes, and over it the one that's being written. [card] is for the one that floats under the toolbar. */
@Composable
internal fun OverlayScope.NotesPanel(start: NotesStart, card: Boolean) {
    val app = LocalApp.current
    val book = app.notes
    // A floating one stays while they browse, so it follows the page.
    val site = app.noteSite(app.model.focusedTab)
    val draft = remember { start.fresh?.let { fresh(it).copy(pin = start.pin) } }
    /** The note that's open, kept apart from the list, as a new one isn't in it yet. */
    var writing by remember { mutableStateOf(draft ?: start.id?.let(book::note)) }
    var shelf by remember { mutableStateOf(if (site.isNotEmpty()) Shelf.SITE else Shelf.GENERAL) }
    val shown = if (shelf == Shelf.SITE && site.isEmpty()) Shelf.GENERAL else shelf
    val steps = rememberSteps(writing?.id ?: "", if (writing == null) null else "") { writing = null }
    val last = remember { arrayOfNulls<Note>(1) }
    writing?.let { last[0] = it }
    Box(if (card) Modifier.fillMaxSize() else Modifier.fillMaxWidth().fillMaxHeight(panelShare(0.92f))) {
        steps.AnimatedContent(
            Modifier.fillMaxSize(),
            transitionSpec = { Motion.step(targetState.isNotEmpty(), if (targetState.isNotEmpty()) 1 else 0) },
        ) { id ->
            if (id.isEmpty()) NoteList(shown, site, card, { shelf = it }, { writing = it }) { writing = fresh(if (shown == Shelf.SITE) site else "") }
            else Box(stepCard(if (card) ThemeArea.MENU else ThemeArea.LIBRARY).fillMaxSize()) { last[0]?.let { NoteEditor(it, site, card) { writing = null } } }
        }
        if (!card && !LocalSidePanel.current) SheetNotice()
    }
}

private fun fresh(site: String) = System.currentTimeMillis().let { Note(NoteBook.freshId(), site, NoteText(), it, it) }

// ---- The list ----

@Composable
private fun OverlayScope.NoteList(shelf: Shelf, site: String, card: Boolean, onShelf: (Shelf) -> Unit, onOpen: (Note) -> Unit, onNew: () -> Unit) {
    val app = LocalApp.current
    val book = app.notes
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { book.tidy(Profiles.dir(app.activity)) } }
    val all = book.list.toList()
    val shown = when {
        // Looking for something looks everywhere.
        query.isNotBlank() -> NoteBook.search(all, query)
        shelf == Shelf.SITE -> all.filter { it.site == site }
        shelf == Shelf.GENERAL -> all.filter { it.site.isEmpty() }
        else -> all
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            PanelHeader(
                Icons.AutoMirrored.Rounded.StickyNote2, "Notes", if (site.isNotEmpty()) site else if (all.isEmpty()) null else if (all.size == 1) "1 note" else "${all.size} notes",
                Modifier.padding(start = 20.dp, end = 8.dp, top = if (card) 8.dp else 0.dp),
            ) {
                if (all.any { it.pin != null }) {
                    val on = app.settings.notesOnPages
                    IconButton({ app.settings.update { notesOnPages = !on }; app.ui.toast(if (on) "Pinned notes are hidden on all pages" else "Pinned notes show on their pages") }) {
                        Icon(if (on) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (on) "Hide pinned notes on pages" else "Show pinned notes on pages")
                    }
                }
                if (all.isNotEmpty()) IconButton({ searching = !searching; if (!searching) query = "" }) { Icon(Icons.Rounded.Search, "Search") }
                if (card) IconButton({ close() }) { Icon(Icons.Rounded.Close, "Close") }
            }
            if (searching) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.focusWhenReady() }
                TextField(
                    query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focus),
                    placeholder = { Text("Search all notes") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
                    singleLine = true, shape = RoundedCornerShape(24.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                )
            } else Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                fun count(n: Int, s: Shelf) = s to if (n == 0) s.label else "${s.label} $n"
                Segments(
                    listOfNotNull(
                        if (site.isEmpty()) null else count(all.count { it.site == site }, Shelf.SITE),
                        count(all.count { it.site.isEmpty() }, Shelf.GENERAL), count(all.size, Shelf.ALL),
                    ), shelf,
                ) { onShelf(it) }
            }
            AnimatedContent(Triple(shelf, query.isNotBlank(), shown.isEmpty()), Modifier.weight(1f), transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "notes") { (of, looking, none) ->
                if (none) EmptyState(
                    Icons.AutoMirrored.Outlined.StickyNote2,
                    if (looking) "Nothing found" else if (of == Shelf.SITE) "No notes here yet" else "No notes yet",
                    // A secure tab forgets everything else.
                    if (looking) null else if (of != Shelf.SITE) "For anything, not just one site" else if (app.model.focusedTab.secure) "These stay after the secure tab closes" else "They're here each time you visit",
                ) else LazyColumn(
                    Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // While it fades out it keeps what it had, as far as that's still there.
                    val list = if (of == shelf) shown else emptyList()
                    if (of == Shelf.ALL && !looking) for ((s, notes) in list.groupBy { it.site }) {
                        item(key = "site $s") { SiteLine(s, notes.size, Modifier.animateItem()) }
                        items(notes, key = { it.id }) { n -> Box(Modifier.animateItem()) { NoteCard(n, site, false, onOpen) } }
                    } else items(list, key = { it.id }) { n -> Box(Modifier.animateItem()) { NoteCard(n, site, looking, onOpen) } }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onNew, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            icon = { Icon(Icons.Rounded.Add, "New note") }, text = { Text("New note") },
        )
    }
}

/** Whose notes follow, with a way to that site. */
@Composable
private fun OverlayScope.SiteLine(site: String, count: Int, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (site.isEmpty()) Modifier else Modifier.clickable(onClickLabel = "Open site") { close("https://$site") }).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaceIcon(site, 18)
        Spacer(Modifier.width(8.dp))
        Text(site.ifEmpty { "General" }, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = cs.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$count", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun PlaceIcon(site: String, size: Int) =
    if (site.isEmpty()) Icon(Icons.AutoMirrored.Rounded.StickyNote2, null, Modifier.size(size.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    else SiteIcon("https://$site/", size.dp, title = site)

@Composable
internal fun noteColors(): NoteColors {
    val cs = MaterialTheme.colorScheme
    val ink = cs.onSurface.toArgb()
    val ground = App.colors.sheet.copy(alpha = 1f).toArgb()
    val accent = cs.primary.toArgb()
    return remember(ink, ground, accent) { NoteColors(ink, ground, accent, cs.primary.copy(alpha = 0.3f).toArgb()) }
}

/** The words of a note for the list: with their looks, but all of one size. */
private fun NoteText.forList(colors: NoteColors): AnnotatedString = buildAnnotatedString {
    for (r in runs) {
        val l = r.look
        withStyle(
            SpanStyle(
                color = if (l.color == 0 && l.back == 0) Color.Unspecified else Color(colors.color(l.color, l.back)),
                background = if (l.back == 0) Color.Unspecified else Color(colors.back(l.back)),
                fontWeight = if (l.bold) FontWeight.Bold else null, fontStyle = if (l.italic) FontStyle.Italic else null,
                textDecoration = if (l.under || l.strike) TextDecoration.combine(listOfNotNull(TextDecoration.Underline.takeIf { l.under }, TextDecoration.LineThrough.takeIf { l.strike })) else null,
            ),
        ) { append(text, r.from, r.to) }
    }
}

@Composable
private fun OverlayScope.NoteCard(n: Note, site: String, named: Boolean, onOpen: (Note) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val colors = noteColors()
    val spot = remember { MenuSpot() }
    var wide by remember { mutableIntStateOf(0) }
    val rest = remember(n.body, colors) { n.body.rest().forList(colors) }
    Box(Modifier.fillMaxWidth().onSizeChanged { wide = it.width }.rightMenu(spot)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(App.colors.pill)
                .tapMenu(onTap = { onOpen(n) }) { spot.at = Offset(60f, 40f) }
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(n.body.title.ifEmpty { if (n.body.pics.size > 1) "${n.body.pics.size} pictures" else "Picture" }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (rest.isNotEmpty()) Text(rest, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
                n.pin?.let { p ->
                    Row(Modifier.padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).background(cs.secondaryContainer).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PushPin, "Pinned to", Modifier.size(13.dp), tint = cs.onSecondaryContainer)
                        Text(p.title, Modifier.padding(start = 5.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSecondaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text((if (named) n.site.ifEmpty { "General" } + " · " else "") + whenText(n.time), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            n.body.pics.firstOrNull()?.let { p ->
                Spacer(Modifier.width(12.dp))
                PicThumb(p)
            }
            IconButton({ spot.at = Offset(wide - 60f, 40f) }) { Icon(Icons.Rounded.MoreVert, "More", tint = cs.onSurfaceVariant) }
        }
        SpotMenu(spot) { NoteMenu(n, site, { spot.close() }) { onOpen(n) } }
    }
}

@Composable
private fun PicThumb(p: NotePic) {
    val img by produceState<ImageBitmap?>(null, p.path) { value = withContext(Dispatchers.IO) { readPicture(p, 200)?.asImageBitmap() } }
    Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        img?.let { Image(it, "Picture", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** What can be done with a note. [site] is the one that's open now. */
@Composable
private fun OverlayScope.NoteMenu(n: Note, site: String, done: () -> Unit, onOpen: () -> Unit) {
    val app = LocalApp.current
    @Composable
    fun act(icon: ImageVector, label: String, go: () -> Unit) = DropdownMenuItem({ Text(label) }, { done(); go() }, leadingIcon = { Icon(icon, null) })
    act(Icons.Rounded.Edit, "Edit", onOpen)
    if (n.site.isNotEmpty()) act(Icons.AutoMirrored.Rounded.OpenInNew, "Open ${n.site}") { close("https://${n.site}") }
    val text = n.body.without().text.trim()
    if (text.isNotEmpty()) {
        act(Icons.Rounded.ContentCopy, "Copy text") { app.copyText(text, "Note") }
        act(Icons.Rounded.Share, "Share text") { app.model.native.send("share", mapOf("text" to text)) }
    }
    val tab = app.model.focusedTab
    if (n.pin != null) {
        if (site.isNotEmpty() && n.site == site && n.pin.fits(tab.url)) act(Icons.Rounded.MyLocation, "Show on the page") { close(); app.pins.show(tab, n.id) }
        act(Icons.Rounded.LinkOff, "Unpin") { app.pins.unpin(n) }
    }
    if (site.isNotEmpty()) act(Icons.Rounded.PushPin, if (n.pin == null) "Pin to the page" else "Pin somewhere else") { close(); app.pins.start(tab, n.id) }
    fun move(to: String) { app.notes.put(n.movedTo(to)); app.ui.toast(if (to.isEmpty()) "Moved to General" else "Moved to $to") }
    if (n.site.isNotEmpty()) act(Icons.Rounded.DriveFileMove, "Make it general") { move("") }
    if (site.isNotEmpty() && n.site != site) act(Icons.Rounded.DriveFileMove, "Move to $site") { move(site) }
    act(Icons.Rounded.DeleteOutline, "Delete") { app.deleteNote(n) }
}

private fun AppState.deleteNote(n: Note) {
    notes.remove(n)
    ui.snack("Note deleted", "Undo") { notes.put(n) }
}

// ---- Writing one ----

private val INKS = listOf(0xFFE5484D, 0xFFE8710A, 0xFFB7860B, 0xFF2E9E5B, 0xFF0E8FA3, 0xFF3D7BFF, 0xFF8E5BF0, 0xFFD6457B).map { it.toInt() }
private val MARKERS = listOf(0xFFFFE066, 0xFFFFC078, 0xFF9BE7A5, 0xFF99E0F0, 0xFFC3B5FF, 0xFFFFB3C7).map { it.toInt() }

/** What's open above the row of buttons. */
private enum class Tray { SIZE, COLOR, MARKER }

/** Scrolls the note. A finger on it scrolls or picks text, and never drags the panel it's in down. */
@SuppressLint("ViewConstructor")
private class NoteScroll(val box: NoteBox) : ScrollView(box.context) {
    init { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(box, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        return super.dispatchTouchEvent(e)
    }
}

@Composable
private fun OverlayScope.NoteEditor(first: Note, here: String, card: Boolean, onBack: () -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val book = app.notes
    val context = LocalContext.current
    val colors = noteColors()
    val aside = card || LocalSidePanel.current
    /** As it was last saved. */
    val saved = remember { arrayOf(first) }
    var place by remember { mutableStateOf(first.site) }
    var edits by remember { mutableIntStateOf(0) }
    val gone = remember { booleanArrayOf(false) }
    val kept = remember { arrayOf(first.body) }
    val steps = remember { NoteSteps(first.body) }
    // Made again in other colours when the app turns dark.
    val scroll = remember(colors) { NoteScroll(NoteBox(context, kept[0], colors, steps).apply { hint = "Write something" }) }
    val box = scroll.box
    var tray by remember { mutableStateOf<Tray?>(null) }
    val picture = remember { MenuSpot() }
    var pictured by remember { mutableIntStateOf(-1) }

    fun save(last: Boolean) {
        if (gone[0]) return
        val body = box.now.clean()
        val was = saved[0]
        if (body == was.body && place == was.site) return
        val there = book.note(was.id) != null
        if (body.blank) {
            // Nothing left in it. While they're still writing it may only be a pause.
            if (last && there) { book.remove(was); app.ui.snack("Empty note removed", "Undo") { book.put(was) } }
            return
        }
        // Moving it isn't writing in it.
        // Where it hangs may have been changed on the page meanwhile.
        val now = if (there) was.copy(pin = book.note(was.id)?.pin) else was
        saved[0] = now.movedTo(place).copy(body = body, time = if (body == was.body) was.time else System.currentTimeMillis())
        book.put(saved[0])
    }
    val keep by rememberUpdatedState(::save)
    LaunchedEffect(edits, place) { if (edits > 0 || place != first.site) { delay(700); save(false) } }
    DisposableEffect(Unit) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) keep(false) }
        app.activity.lifecycle.addObserver(o)
        onDispose { app.activity.lifecycle.removeObserver(o); keep(true) }
    }
    // Another device wrote in it, and nobody did here.
    val stored = book.note(first.id)
    LaunchedEffect(stored) { if (stored != null && stored != saved[0] && box.now == saved[0].body) { saved[0] = stored; place = stored.site; box.refresh(stored.body) } }
    val pinned = (stored ?: saved[0].also { edits }).pin?.takeIf { place == saved[0].site }
    fun add(uris: List<Uri>?) = app.ui.launch {
        val pics = app.photos.forNote(uris)
        if (pics.isNotEmpty()) box.put(pics) else if (uris != null) app.ui.toast("That picture can't be read")
    }
    SideEffect {
        box.onEdit = { kept[0] = box.now; edits++ }
        box.onPictures = { add(it) }
        box.onPicture = { at, x, y -> pictured = at; picture.at = Offset(x, y - scroll.scrollY) }
    }
    // A new one is for typing in right away.
    LaunchedEffect(box) { if (first.body.blank && edits == 0) { delay(350); box.requestFocus(); box.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.showSoftInput(box, 0) } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = if (card) 6.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Box(Modifier.weight(1f)) { PlaceChip(place, listOf(first.site, here).filter { it.isNotEmpty() }.distinct() + "") { place = it } }
            if (here.isNotEmpty() && pinned == null) IconButton({
                save(false)
                val there = book.note(first.id) != null
                close()
                app.pins.start(app.model.focusedTab, first.id.takeIf { there })
            }) { Icon(Icons.Rounded.PushPin, "Pin to the page") }
            IconButton({ box.undo() }, enabled = box.canUndo) { Icon(Icons.AutoMirrored.Rounded.Undo, "Undo") }
            IconButton({ box.redo() }, enabled = box.canRedo) { Icon(Icons.AutoMirrored.Rounded.Redo, "Redo") }
            IconButton({ save(false); gone[0] = true; book.note(first.id)?.let { app.deleteNote(it) }; onBack() }) { Icon(Icons.Rounded.DeleteOutline, "Delete note") }
            if (card) IconButton({ close() }) { Icon(Icons.Rounded.Close, "Close") }
        }
        pinned?.let { p ->
            fun change(f: (com.zr.securify.data.NotePin) -> com.zr.securify.data.NotePin?) { saved[0] = saved[0].copy(pin = f(p)); book.pin(first.id, f); edits++ }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PushPin, null, Modifier.size(16.dp), tint = cs.primary)
                Text(p.title, Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.labelLarge, color = cs.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                SmallChip(if (p.all) "Whole site" else "This page", p.all) { change { it.copy(all = !it.all) } }
                IconButton({ change { null } }) { Icon(Icons.Rounded.LinkOff, "Unpin", Modifier.size(20.dp)) }
            }
            if (p.field) Text("Tapped on the page, all of this is filled in", Modifier.padding(start = 40.dp, end = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            key(scroll) { AndroidView({ (scroll.parent as? ViewGroup)?.removeView(scroll); scroll }, Modifier.fillMaxSize()) }
            SpotMenu(picture) {
                PictureMenu(box, pictured, { picture.close() }) {
                    val pics = box.now.pics
                    val one = box.now.looks.take(pictured).count { it.pic != null }
                    save(false)
                    val items = pics.mapIndexed { i, p -> ViewerItem("$i", "Picture ${i + 1}", path = p.path) }
                    // From the bottom sheet the viewer would be under it, so that steps aside and comes back to this note.
                    if (aside) app.ui.launch { app.showViewer(items, one) }
                    else { close(); app.ui.launch { app.showViewer(items, one); app.openNotes(id = first.id) } }
                }
            }
        }
        AnimatedContent(tray, transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "tray") { t -> if (t != null) TrayBox(t, box, colors) else Spacer(Modifier.fillMaxWidth()) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).clip(RoundedCornerShape(22.dp)).background(cs.surfaceContainerHigh).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val l = box.look
            fun open(t: Tray) { tray = if (tray == t) null else t }
            Row(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                LookButton(Icons.Rounded.FormatBold, "Bold", l.bold) { box.change { it.copy(bold = !l.bold) } }
                LookButton(Icons.Rounded.FormatItalic, "Italic", l.italic) { box.change { it.copy(italic = !l.italic) } }
                LookButton(Icons.Rounded.FormatUnderlined, "Underline", l.under) { box.change { it.copy(under = !l.under) } }
                LookButton(Icons.Rounded.FormatSize, "Text size", l.size != 0, tray == Tray.SIZE) { open(Tray.SIZE) }
                LookButton(Icons.Rounded.FormatColorText, "Text colour", false, tray == Tray.COLOR, if (l.color == 0) null else Color(colors.color(l.color, 0))) { open(Tray.COLOR) }
                LookButton(Icons.Rounded.FormatColorFill, "Highlight", false, tray == Tray.MARKER, if (l.back == 0) null else Color(colors.back(l.back))) { open(Tray.MARKER) }
                LookButton(Icons.AutoMirrored.Rounded.FormatListBulleted, "List", box.item) { box.list() }
                LookButton(Icons.Rounded.FormatStrikethrough, "Strike through", l.strike) { box.change { it.copy(strike = !l.strike) } }
            }
            // Always in sight, however narrow it is.
            LookButton(Icons.Rounded.AddPhotoAlternate, "Add pictures", false) { add(null) }
        }
    }
}

/** Where the note belongs. Tapping it moves it to another of [all]. */
@Composable
private fun PlaceChip(place: String, all: List<String>, onMove: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.height(36.dp).clip(CircleShape).background(cs.surfaceContainerHighest).clickable(all.size > 1, onClickLabel = "Move it") { open = true }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlaceIcon(place, 18)
            Spacer(Modifier.width(8.dp))
            Text(place.ifEmpty { "General" }, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (all.size > 1) Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
        }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp)) {
            for (p in all) DropdownMenuItem({ Text(p.ifEmpty { "General" }) }, { open = false; onMove(p) }, leadingIcon = { PlaceIcon(p, 20) })
        }
    }
}

/** One of the buttons under a note. [line] is the colour that's in use, drawn under it. */
@Composable
private fun LookButton(icon: ImageVector, label: String, on: Boolean, open: Boolean = false, line: Color? = null, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val back by animateColorAsState(if (on) cs.primary else if (open) cs.primary.copy(alpha = 0.18f) else Color.Transparent, Motion.fade(), label = "lookBack")
    val corner by animateDpAsState(if (on || open) 14.dp else 20.dp, Motion.lively(), label = "lookShape")
    IconButton(onTap, Modifier.semantics { selected = on || open }, tip = label) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(corner.coerceIn(0.dp, 20.dp))).background(back), contentAlignment = Alignment.Center) {
            Icon(icon, label, Modifier.size(22.dp), tint = if (on) cs.onPrimary else cs.onSurface)
            if (line != null) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(18.dp, 4.dp).clip(CircleShape).background(line))
        }
    }
}

/** The sizes or colours, above the buttons. The keyboard stays, so it's seen while typing goes on. */
@Composable
private fun TrayBox(t: Tray, box: NoteBox, colors: NoteColors) {
    val keys = LocalSoftwareKeyboardController.current
    var mixing by remember { mutableStateOf(false) }
    val l = box.look
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (t) {
            Tray.SIZE -> Segments(NoteLook.SIZES, l.size) { v -> box.change { it.copy(size = v) } }
            Tray.COLOR, Tray.MARKER -> {
                val now = if (t == Tray.COLOR) l.color else l.back
                fun set(c: Int) = box.change { if (t == Tray.COLOR) it.copy(color = c) else it.copy(back = c) }
                Swatches(if (t == Tray.COLOR) INKS else MARKERS, now.takeIf { it != 0 }, now == 0, mixing, { mixing = false; set(0) }, { mixing = !mixing; if (mixing) keys?.hide() }) { mixing = false; set(it) }
                if (mixing) {
                    var mix by remember { mutableIntStateOf(if (now != 0) now else colors.accent) }
                    ColorBoard(mix, { mix = it }) { set(mix) }
                }
            }
        }
    }
}

@Composable
private fun PictureMenu(box: NoteBox, at: Int, done: () -> Unit, onOpen: () -> Unit) {
    val now = box.now.looks.getOrNull(at)?.pic
    @Composable
    fun act(icon: ImageVector, label: String, enabled: Boolean = true, go: () -> Unit) = DropdownMenuItem({ Text(label) }, { done(); go() }, leadingIcon = { Icon(icon, null) }, enabled = enabled)
    act(Icons.Rounded.ZoomOutMap, "Open") { onOpen() }
    for ((share, icon, label) in listOf(Triple(100, Icons.Rounded.PhotoSizeSelectActual, "Full width"), Triple(60, Icons.Rounded.PhotoSizeSelectLarge, "Medium"), Triple(30, Icons.Rounded.PhotoSizeSelectSmall, "Small")))
        act(icon, label, enabled = now?.share != share) { box.picture(at, share) }
    act(Icons.Rounded.DeleteOutline, "Remove") { box.picture(at, null) }
}

/** The number on the menu button, while the notes themselves are only in the menu. */
@Composable
internal fun BoxScope.NotesInMenu(tab: BrowserTab) {
    val app = LocalApp.current
    val s = app.settings
    val there = "notes" !in s.barLeft && "notes" !in s.barButtons && "notes" !in s.menuHiddenOf(s.floatingMenu)
    ButtonBadge(if (there) app.notesOn(tab) else 0, dot = false)
}
