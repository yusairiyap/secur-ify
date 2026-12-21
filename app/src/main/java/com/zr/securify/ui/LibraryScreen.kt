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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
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
    if (folder.isNotEmpty() && library.folder(folder) == null) folder = ""
    // Back goes up one folder before it closes the sheet.
    androidx.activity.compose.BackHandler(tab == 0 && folder.isNotEmpty()) { folder = library.folder(folder)?.parent ?: "" }
    val grid = s.libraryGrid
    val all = if (tab == 0) library.bookmarks.toList() else library.history.toList()
    val shown = if (query.isBlank()) all else all.filter {
        it.title.contains(query, true) || it.url.contains(query, true)
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(App.colors.brandGradient), contentAlignment = Alignment.Center) {
                Icon(if (tab == 0) Icons.Rounded.Bookmarks else Icons.Rounded.History, null, tint = Color.White)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (tab == 0) "Bookmarks" else "History", style = MaterialTheme.typography.titleLarge)
                val folders = library.folders.size
                Text(
                    when {
                        tab == 0 && all.isEmpty() && folders == 0 -> "Pages you save show up here"
                        all.isEmpty() && tab == 1 -> "Pages you visit in normal tabs"
                        tab == 0 -> "${all.size} saved" + if (folders > 0) " · $folders ${if (folders == 1) "folder" else "folders"}" else ""
                        else -> "${all.size} pages"
                    },
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
            }
            IconButton({ searching = !searching; if (!searching) query = "" }) { Icon(Icons.Rounded.Search, "Search") }
            IconButton({ s.update { libraryGrid = !libraryGrid } }) {
                Icon(if (grid) Icons.Rounded.ViewList else Icons.Rounded.GridView, if (grid) "Show as list" else "Show as pictures")
            }
            if (tab == 0) BookmarkActions(folder)
            if (tab == 1 && all.isNotEmpty()) IconButton({
                app.ui.launch {
                    if (app.ui.confirm("Clear all history?", "Bookmarks stay.", yes = "Clear")) library.clearHistory()
                }
            }) { Icon(Icons.Outlined.DeleteSweep, "Clear history") }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            listOf("Bookmarks" to Icons.Outlined.BookmarkBorder, "History" to Icons.Outlined.History).forEachIndexed { i, (label, icon) ->
                SegmentedButton(
                    tab == i, { tab = i },
                    SegmentedButtonDefaults.itemShape(i, 2),
                    icon = { Icon(icon, null, Modifier.size(18.dp)) },
                ) { Text(label) }
            }
        }
        if (searching) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.focusWhenReady() }
            TextField(
                query, { query = it },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focus),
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
                BookmarksPane(key.removePrefix("b:"), { folder = it }, g, query)
            } else if (empty) {
                Column(Modifier.fillMaxSize().padding(top = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (t == 0) Icons.Outlined.BookmarkBorder else Icons.Outlined.History, null, Modifier.size(56.dp), tint = cs.outline)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (query.isNotBlank()) "Nothing matches" else if (t == 0) "No bookmarks yet" else "No history yet",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (t == 0) "Tap the star in the menu to save a page" else "Secure tabs never leave history",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                }
            } else {
                val list = if (t == tab) shown else emptyList()
                LinkGrid(list, g, byDay = t == 1, onRemove = { link ->
                    if (t == 0) {
                        library.removeBookmark(link)
                        app.ui.snack("Removed ${link.title}", "Undo") { library.toggleBookmark(link.title, link.url) }
                    } else library.removeHistory(link)
                })
            }
        }
    }
}

private fun whenText(t: Long): String {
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
private fun OverlayScope.LinkGrid(links: List<SiteLink>, grid: Boolean, byDay: Boolean, onRemove: (SiteLink) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val groups = if (byDay) links.groupBy { dayLabel(it.time) } else mapOf("" to links)
    val pinch = rememberPinchGrid("history", !grid, 160.dp, onList = { l -> app.settings.update { libraryGrid = !l } })
    LazyVerticalGrid(
        pinch.cells(160.dp),
        Modifier.fillMaxSize().pinchGrid(pinch),
        userScrollEnabled = !pinch.pinching,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 2.dp),
    ) {
        for ((day, list) in groups) {
            if (day.isNotEmpty()) item(key = "day$day", span = { GridItemSpan(maxLineSpan) }) {
                Text(day, Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge, color = cs.primary)
            }
            items(list, key = { it.url + it.time }) { link ->
                val open = { close(link.url) }
                val newTab = { close(); app.model.newTab(url = link.url); Unit }
                Box(Modifier.animateItem()) {
                    if (grid) PageCard(link, byDay, open, newTab, onRemove = { onRemove(link) })
                    else PageRow(link, byDay, open, newTab, onRemove = { onRemove(link) })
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
private fun LinkMenu(link: SiteLink, onNewTab: () -> Unit, onRemove: () -> Unit, onEdit: (() -> Unit)? = null, icon: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val clip = LocalClipboardManager.current
    val app = LocalApp.current
    Box {
        IconButton({ open = true }) { icon() }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("Open in new tab") }, { open = false; onNewTab() })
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
    onEdit: (() -> Unit)? = null, holdOpensTab: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    val shot = pageShot(link.url)
    val shown by animateFloatAsState(if (shot != null) 1f else 0f, tween(220), label = "shot")
    val tint = siteTint(link.url)
    Surface(color = cs.surfaceContainerHigh, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.combinedClickable(onClick = onOpen, onLongClick = if (holdOpensTab) onNewTab else null)) {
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
                Box(Modifier.align(Alignment.TopEnd)) {
                    LinkMenu(link, onNewTab, onRemove, onEdit) {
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
                    Text(link.title.ifEmpty { link.url }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                    Text(
                        if (showTime) "${UrlUtil.host(link.url)} · ${whenText(link.time)}" else UrlUtil.host(link.url),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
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
    onEdit: (() -> Unit)? = null, holdOpensTab: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    val shot = pageShot(link.url)
    val tint = siteTint(link.url)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onOpen, onLongClick = if (holdOpensTab) onNewTab else null)
            .padding(start = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            if (shot != null) Image(shot, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            else SiteIcon(link.url, 28.dp, title = link.title)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(link.title.ifEmpty { link.url }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (showTime) "${UrlUtil.host(link.url)} · ${whenText(link.time)}" else UrlUtil.host(link.url),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
        }
        LinkMenu(link, onNewTab, onRemove, onEdit) { Icon(Icons.Rounded.MoreVert, "More") }
    }
}
