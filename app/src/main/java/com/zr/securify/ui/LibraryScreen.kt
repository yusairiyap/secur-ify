package com.zr.securify.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.core.UrlUtil
import com.zr.securify.data.PageShots
import com.zr.securify.data.SiteLink
import java.util.Calendar

/**
 * Bookmarks and history in a sheet you can drag down to close, as pictures
 * of the pages or as a list. Tapping one closes the sheet with its address.
 */
@Composable
fun OverlayScope.LibraryScreen(page: Int) {
    val app = LocalApp.current
    val library = app.library
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    var tab by remember { mutableStateOf(page) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var folder by remember { mutableStateOf("") }
    /** While the search box has the keys, Ctrl A and Delete are for what's typed. */
    val typing = remember { BooleanArray(1) }
    if (folder.isNotEmpty() && library.folder(folder) == null) folder = ""
    // Back goes up one folder before it closes the sheet.
    androidx.activity.compose.BackHandler(tab == 0 && folder.isNotEmpty()) { folder = library.folder(folder)?.parent ?: "" }
    val grid = s.libraryGrid
    val all = if (tab == 0) library.bookmarks.toList() else library.history.toList()
    val shown = if (query.isBlank()) all else all.filter {
        it.title.contains(query, true) || it.url.contains(query, true)
    }

    // Several picked at once, for as long as the same list shows.
    val picks = remember(tab, folder, query.isNotBlank()) { LinkPicks() }
    /** What's in the list, in its order, as [LinkPicks] names it. */
    val order = if (tab == 1 || query.isNotBlank()) shown.map { "m:" + it.url } else library.foldersIn(folder).map { "d:" + it.id } + library.bookmarksIn(folder).map { "m:" + it.url }
    LaunchedEffect(order) { picks.keep(order) }
    androidx.activity.compose.BackHandler(picks.on) { picks.clear() }
    fun up(): Boolean { if (tab != 0 || folder.isEmpty()) return false; folder = library.folder(folder)?.parent ?: ""; return true }
    val onKey by rememberUpdatedState { k: FileKey ->
        app.pickKey(
            k, picks, order, tab == 0, ::up, { app.ui.launch { newFolder(app, folder) } },
            { key -> if (key.startsWith("d:")) folder = key.substring(2) else close(key.substring(2)) }, { link -> app.ui.launch { app.editBookmark(link) } },
        )
    }
    // The same keys as in the files panel, which has them again once this is closed.
    DisposableEffect(Unit) {
        val before = app.keys.files
        val mine = FileKeys({ onTop && !typing[0] }) { onKey(it) }
        app.keys.files = mine
        onDispose { if (app.keys.files === mine) app.keys.files = before }
    }
    val inApp = LocalSidePanel.current
    val focus = remember { FocusRequester() }
    if (!inApp) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box {
    Column(
        Modifier.fillMaxWidth().fillMaxHeight(panelShare(0.92f)).pickKeys(picks)
            .then(if (inApp) Modifier else Modifier.onPreviewKeyEvent { app.keys.onFileKey(it.nativeKeyEvent) }.focusRequester(focus).focusable()),
    ) {
        PanelHeader(
            if (picks.on) Icons.Rounded.Check else if (tab == 0) Icons.Rounded.Bookmarks else Icons.Rounded.History,
            if (picks.on) "${picks.picked.size} picked" else if (tab == 0) "Bookmarks" else "History",
            if (all.isEmpty() || picks.on) null else if (tab == 0) "${all.size} saved" else "${all.size} pages",
            Modifier.padding(start = 20.dp, end = 8.dp),
        ) {
            if (picks.on) { PickButtons(picks, order, tab == 0) { if (!inApp) close() }; return@PanelHeader }
            IconButton({ searching = !searching; if (!searching) query = "" }) { Icon(Icons.Rounded.Search, "Search") }
            IconButton({ s.update { libraryGrid = !libraryGrid } }) {
                Icon(if (grid) Icons.Rounded.ViewList else Icons.Rounded.GridView, if (grid) "Show as list" else "Show as pictures")
            }
            if (tab == 0) BookmarkActions(folder)
            if (tab == 1 && all.isNotEmpty()) IconButton({
                app.ui.launch {
                    app.askClearHistory()
                }
            }) { Icon(Icons.Outlined.DeleteSweep, "Clear history") }
        }
        Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Segments(
                listOf(0 to "Bookmarks", 1 to "History"), tab,
                mapOf(0 to Icons.Outlined.BookmarkBorder, 1 to Icons.Outlined.History),
            ) { tab = it }
        }
        if (searching) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.focusWhenReady() }
            TextField(
                query, { query = it },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focus).onFocusChanged { typing[0] = it.hasFocus },
                placeholder = { Text("Search ${if (tab == 0) "bookmarks" else "history"}") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
        AnimatedContent(
            Triple(tab, grid, if (tab == 0) "b:$folder" else shown.isEmpty().toString()),
            Modifier.weight(1f),
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
            label = "library",
        ) { (t, g, key) ->
            val empty = key == "true"
            if (t == 0) {
                BookmarksPane(key.removePrefix("b:"), { folder = it }, g, query, picks)
            } else if (empty) {
                EmptyState(
                    Icons.Outlined.History, if (query.isNotBlank()) "Nothing found" else "No history yet",
                    if (query.isBlank()) "Secure tabs leave none" else null,
                )
            } else {
                val list = if (t == tab) shown else emptyList()
                LinkGrid(list, g, picks, order) { link -> library.removeHistory(link) }
            }
        }
    }
    if (!inApp) SheetNotice()
    }
}

internal fun whenText(t: Long): String {
    val d = (System.currentTimeMillis() - t) / 60000
    return when {
        d < 1 -> "just now"
        d < 60 -> "$d min ago"
        d < 60 * 24 -> "${d / 60} h ago"
        else -> "${d / (60 * 24)} d ago"
    }
}

private fun dayLabel(t: Long): String {
    val now = Calendar.getInstance()
    val c = Calendar.getInstance().apply { timeInMillis = t }
    fun sameDay(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    if (sameDay(now, c)) return "Today"
    now.add(Calendar.DAY_OF_YEAR, -1)
    if (sameDay(now, c)) return "Yesterday"
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    return "${c.get(Calendar.DAY_OF_MONTH)} ${months[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR)}"
}

@Composable
private fun OverlayScope.LinkGrid(links: List<SiteLink>, grid: Boolean, picks: LinkPicks, order: List<String>, onRemove: (SiteLink) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val groups = links.groupBy { dayLabel(it.time) }
    val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val box = remember(picks) { PickBox() }
    val boxed = remember(picks) { arrayOf<List<String>>(emptyList()) }
    val pinch = rememberPinchGrid("history", !grid, 160.dp, onList = { l -> app.settings.update { libraryGrid = !l } })
    LazyVerticalGrid(
        pinch.cells(160.dp),
        Modifier.fillMaxSize().pinchGrid(pinch).pickBox(box, state, { boxed[0] = picks.picked.toList() }) { now -> picks.boxed(now, boxed[0]) },
        state = state,
        userScrollEnabled = !pinch.pinching,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 2.dp),
    ) {
        for ((day, list) in groups) {
            if (day.isNotEmpty()) item(key = "day$day", span = { GridItemSpan(maxLineSpan) }) {
                Text(day, Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleSmall, color = cs.primary)
            }
            items(list, key = { it.url + it.time }) { link ->
                val key = "m:" + link.url
                val open = { if (!picks.click(key, order)) close(link.url) }
                val newTab = { close(); app.model.newTab(url = link.url); Unit }
                val hold = { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); picks.toggle(key) }
                Box(Modifier.animateItem().onGloballyPositioned { box.place(key, it) }) {
                    if (grid) PageCard(link, true, open, newTab, { onRemove(link) }, picked = key in picks, onHold = hold)
                    else PageRow(link, true, open, newTab, { onRemove(link) }, picked = key in picks, onHold = hold)
                }
            }
        }
    }
}

@Composable
private fun pageShot(url: String): ImageBitmap? {
    val v = PageShots.version.intValue
    val img by produceState<ImageBitmap?>(null, url, v) { value = PageShots.load(url) }
    return img
}

/** A soft colour picked from the site's name, so each site's card looks its own. */
private fun siteTint(url: String): Color {
    val palette = listOf(0xFF3D7BFF, 0xFF19C2A0, 0xFF9C5BFF, 0xFFE0457B, 0xFFF2A33A, 0xFF2F9BD6, 0xFF5B8C5A, 0xFFE5533D)
    return Color(palette[(UrlUtil.host(url).hashCode() and 0x7fffffff) % palette.size])
}

@Composable
private fun LinkMenu(link: SiteLink, onNewTab: () -> Unit, onRemove: () -> Unit, onEdit: (() -> Unit)? = null, onPick: (() -> Unit)? = null, state: androidx.compose.runtime.MutableState<Boolean> = remember { mutableStateOf(false) }, icon: @Composable () -> Unit) {
    var open by state
    val clip = LocalClipboardManager.current
    val app = LocalApp.current
    Box {
        IconButton({ open = true }) { icon() }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("Open in new tab") }, { open = false; onNewTab() })
            DropdownMenuItem({ Text("Open in a tab behind") }, { open = false; app.openBehind(link.url) })
            if (onPick != null) DropdownMenuItem({ Text("Pick") }, { open = false; onPick() })
            DropdownMenuItem({ Text("Copy link") }, {
                open = false
                clip.setText(AnnotatedString(link.url))
                app.ui.toast("Link copied")
            })
            if (onEdit != null) DropdownMenuItem({ Text("Edit or move") }, { open = false; onEdit() })
            DropdownMenuItem({ Text("Add to home screen") }, { open = false; app.addToHome(link) })
            DropdownMenuItem({ Text("Remove") }, { open = false; onRemove() })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PageCard(
    link: SiteLink, showTime: Boolean, onOpen: () -> Unit, onNewTab: () -> Unit, onRemove: () -> Unit,
    onEdit: (() -> Unit)? = null, picked: Boolean = false, onHold: (() -> Unit)? = null, onPick: (() -> Unit)? = onHold,
) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val shot = pageShot(link.url)
    val shown by animateFloatAsState(if (shot != null) 1f else 0f, tween(220), label = "shot")
    val tint = siteTint(link.url)
    val back by androidx.compose.animation.animateColorAsState(if (picked) cs.primaryContainer else cs.surfaceContainerHigh, Motion.fade(), label = "card")
    Surface(color = back, contentColor = if (picked) cs.onPrimaryContainer else cs.onSurface, shape = RoundedCornerShape(20.dp), border = if (picked) androidx.compose.foundation.BorderStroke(2.dp, cs.primary) else null) {
        val menu = remember { mutableStateOf(false) }
        Column(Modifier.otherClicks({ app.openBehind(link.url) }) { menu.value = true }.combinedClickable(onClick = onOpen, onLongClick = onHold)) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.25f)
                    .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.85f), tint.copy(alpha = 0.45f)))),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center,
                ) {
                    SiteIcon(link.url, 32.dp, title = link.title)
                }
                if (shot != null) Image(
                    shot, null,
                    Modifier.fillMaxSize().graphicsLayer { alpha = shown },
                    contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                )
                PickTick(picked, Modifier.align(Alignment.TopStart))
                Box(Modifier.align(Alignment.TopEnd)) {
                    LinkMenu(link, onNewTab, onRemove, onEdit, onPick, menu) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(Color(0x80000000)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.MoreHoriz, "More", Modifier.size(18.dp), tint = Color.White)
                        }
                    }
                }
            }
            Row(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (shot != null) {
                    SiteIcon(link.url, 18.dp, title = link.title)
                    Spacer(Modifier.width(8.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(link.title.ifEmpty { link.url }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (showTime) "${UrlUtil.host(link.url)} · ${whenText(link.time)}" else UrlUtil.host(link.url),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PageRow(
    link: SiteLink, showTime: Boolean, onOpen: () -> Unit, onNewTab: () -> Unit, onRemove: () -> Unit,
    onEdit: (() -> Unit)? = null, picked: Boolean = false, onHold: (() -> Unit)? = null, onPick: (() -> Unit)? = onHold,
) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val shot = pageShot(link.url)
    val tint = siteTint(link.url)
    val menu = remember { mutableStateOf(false) }
    val back by androidx.compose.animation.animateColorAsState(if (picked) cs.primaryContainer else cs.primaryContainer.copy(alpha = 0f), Motion.fade(), label = "row")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(back).otherClicks({ app.openBehind(link.url) }) { menu.value = true }
            .combinedClickable(onClick = onOpen, onLongClick = onHold)
            .padding(start = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            if (shot != null) Image(shot, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            else SiteIcon(link.url, 28.dp, title = link.title)
            PickTick(picked)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(link.title.ifEmpty { link.url }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(
                if (showTime) "${UrlUtil.host(link.url)} · ${whenText(link.time)}" else UrlUtil.host(link.url),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
        }
        LinkMenu(link, onNewTab, onRemove, onEdit, onPick, menu) { Icon(Icons.Rounded.MoreVert, "More") }
    }
}
