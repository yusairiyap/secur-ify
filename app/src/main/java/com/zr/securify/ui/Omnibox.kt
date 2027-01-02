package com.zr.securify.ui

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.ContentPasteGo
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.core.isTablet
import com.zr.securify.core.Omni
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.History
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil

/** The home page's search bar as it was when tapped, so it can travel to the top as itself. */
class HomeBar(val spot: Rect, val color: Color, val hint: String, val tab: String)

/**
 * Full-screen address entry with suggestions from bookmarks and history. Closes with what to open.
 * [spot] is where the field that was tapped is, in window pixels: this one grows out of it and goes
 * back into it. It's told whether a page is being opened.
 */
@Composable
fun OverlayScope.OmniboxPage(initial: String, secure: Boolean, page: Pair<String, String>? = null, typing: Boolean = false, spot: (going: Boolean) -> Rect? = { null }, bar: HomeBar? = null) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var text by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    var clipboard by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) {
        focus.focusWhenReady()
        // Letters typed on the home page while this was opening.
        if (typing) app.keys.takeAhead().let { t -> text = TextFieldValue(t + text.text, TextRange(t.length + text.text.length)) }
        val cm = app.activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = runCatching { cm?.primaryClip?.getItemAt(0)?.coerceToText(app.activity)?.toString()?.trim() }.getOrNull()
        if (!clip.isNullOrEmpty() && clip.length < 2000) clipboard = clip
    }

    // Leaves the address page with the keyboard closed, so it can't stay up over the page underneath.
    var going by remember { mutableStateOf(false) }
    fun leave(value: String? = null) {
        going = !value.isNullOrEmpty()
        focusManager.clearFocus()
        keyboard?.hide()
        close(value)
    }
    fun go(value: String) {
        if (value.isBlank()) return
        leave(value.trim())
    }
    // The middle button opens it in a tab behind, and this page stays for the next one.
    fun behind(value: String) {
        app.model.newTab(secure = secure, url = UrlUtil.fromInput(value, app.settings.searchTemplate), show = false, opener = app.model.focusedTab.id)
        app.ui.toast("Opened in a tab behind")
    }
    // What a held or right clicked site can do, besides opening here.
    fun siteActs(url: String, open: Boolean, edit: Boolean = true) = listOfNotNull(
        if (open) FolderAct("Open", Icons.AutoMirrored.Rounded.OpenInNew) { go(url) } else null,
        FolderAct("Open in new tab", Icons.Rounded.Tab) { leave(); app.model.newTab(secure = secure, url = url, show = !app.settings.newTabsInBackground) },
        if (secure) null else FolderAct("Open in secure tab", Icons.Rounded.Shield) { leave(); app.model.newTab(secure = true, url = url) },
        FolderAct("Copy address", Icons.Rounded.ContentCopy) { app.copyText(url, "Address") },
        FolderAct("Share", Icons.Rounded.Share) { leave(); app.model.native.send("share", mapOf("text" to url)) },
        if (edit) FolderAct("Edit address", Icons.Rounded.Edit) { text = TextFieldValue(url, TextRange(0, url.length)) } else null,
    )

    val input = text.text.trim()
    // With nothing typed, the row of site icons already shows bookmarks, so the list stays empty.
    // Instead it shows what you searched for lately, like Chrome.
    val past = if (input.isNotEmpty() || secure) emptyList() else remember(app.library.history.toList()) { Omni.recent(app.library.history) }
    fun forget(q: String) {
        val gone = app.library.forgetSearch(q)
        app.ui.notify("Search removed", Icons.Rounded.History, listOf("Undo" to { app.library.putBack(gone) }))
    }
    val own = remember(input, secure) { Omni.find(input, app.library.bookmarks, if (secure) emptyList() else app.library.history) }
    val suggestions = own.sites
    val isSearch = input.isNotEmpty() && UrlUtil.fromInput(input, "\u0000%s").startsWith("\u0000")
    val engineName = UrlUtil.engineName(app.settings.searchEngine)
    // What people often search for, from the search engine, as you type. Never in secure tabs.
    val fetched by androidx.compose.runtime.produceState(emptyList<String>(), input, secure) {
        value = if (secure || !app.settings.searchSuggestions || input.length < 2 || !isSearch) emptyList()
        else {
            kotlinx.coroutines.delay(160)
            com.zr.securify.core.Suggest.fetch(app.settings.searchEngine, input)
        }
    }
    // Your own earlier searches come before the search engine's guesses.
    val asked = if (isSearch) own.searches else emptyList()
    val predicted = asked + fetched.filter { f -> asked.none { it.equals(f, true) } }
    val mineFirst = app.settings.suggestFirst == Omni.MINE
    val panes = isTablet() && app.settings.suggestPanes && !secure && input.isNotEmpty()
    // What Enter opens: what's typed, or the row the arrow keys are on.
    val rows = if (input.isEmpty()) past + listOfNotNull(clipboard) else listOf(input) + if (mineFirst) suggestions.map { it.url } + predicted else predicted + suggestions.map { it.url }
    var at by remember(input) { androidx.compose.runtime.mutableIntStateOf(-1) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    fun step(by: Int) {
        if (rows.isEmpty()) return
        at = (at + by).coerceIn(-1, rows.lastIndex)
        app.ui.launch { if (at >= 0 && input.isNotEmpty() && !panes) list.animateScrollToItem((at - 2).coerceAtLeast(0)) }
    }
    @Composable
    fun Modifier.row(value: String) = if (at >= 0 && rows.getOrNull(at) == value) background(cs.secondaryContainer.copy(alpha = 0.7f)) else this
    val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)

    val grown = LocalGrown.current
    val base = cs.background
    val strip = App.colors.bar
    val pill = App.colors.pill
    // Where the field belongs, and where it's drawn on the way there.
    var here by remember { mutableStateOf(Rect.Zero) }
    // The home page's bar is this one now. Both change in the same frame, so there's never two or none.
    androidx.compose.runtime.DisposableEffect(bar) {
        if (bar != null) app.barAway = bar.tab
        onDispose { if (bar != null) app.barAway = null }
    }
    fun now(): Rect = lerp(spot(going) ?: here, here, grown())
    /** Comes in once the field is part of the way, and is gone before it's back. */
    fun late() = ((grown() - 0.5f) / 0.5f).coerceIn(0f, 1f)
    /** The same for the list, which the home page's bar has to have passed first. */
    fun lateList() = if (bar == null) late() else ((grown() - 0.92f) / 0.08f).coerceIn(0f, 1f)
    val fly = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }

    Column(Modifier.fillMaxSize().drawBehind { drawRect(base, alpha = grown()) }.windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            // Above the list, because from the home page the field comes up over it.
            Modifier.zIndex(1f).fillMaxWidth().height(64.dp).drawBehind { drawRect(strip, alpha = grown()) }.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { leave() }, modifier = Modifier.graphicsLayer { alpha = late() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Row(
                Modifier.weight(1f).height(44.dp).onPlaced { here = Rect(it.positionInRoot(), it.size.toSize()) }
                    .drawBehind {
                        val r = now()
                        val g = grown()
                        if (bar == null || going || g >= 1f) drawRoundRect(pill, r.topLeft - here.topLeft, r.size, CornerRadius(r.height / 2), alpha = (g * 5f).coerceIn(0f, 1f))
                        else {
                            // Still the home page's bar: solid all the way, settling onto the page as it arrives.
                            fly.color = androidx.compose.ui.graphics.lerp(bar.color, pill.compositeOver(strip), g).toArgb()
                            fly.setShadowLayer(8.dp.toPx() * (1f - g), 0f, 3.dp.toPx() * (1f - g), Color.Black.copy(alpha = 0.22f * (1f - g)).toArgb())
                            val x = r.left - here.left; val y = r.top - here.top
                            drawContext.canvas.nativeCanvas.drawRoundRect(x, y, x + r.width, y + r.height, r.height / 2, r.height / 2, fly)
                        }
                    }
                    .graphicsLayer {
                        val r = now()
                        translationX = r.left - here.left
                        translationY = r.center.y - here.center.y
                    }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (secure) {
                    Icon(Icons.Rounded.Shield, null, Modifier.size(18.dp).graphicsLayer { alpha = late() }, tint = App.colors.secondary)
                    Spacer(Modifier.width(10.dp))
                }
                val spotted = remember { MenuSpot() }
                // A right click picks all of it, like a desktop browser does.
                LaunchedEffect(spotted.at) { if (spotted.at != null) text = text.copy(selection = TextRange(0, text.text.length)) }
                Box(Modifier.weight(1f).fillMaxHeight().rightMenu(spotted), contentAlignment = Alignment.CenterStart) {
                    SpotMenu(spotted) {
                        val has = text.text.isNotEmpty()
                        Acts(
                            listOfNotNull(
                                if (has) FolderAct("Copy", Icons.Rounded.ContentCopy) { app.copyText(text.text, "Address") } else null,
                                if (has) FolderAct("Cut", Icons.Rounded.ContentCut) { app.copyText(text.text, "Address"); text = TextFieldValue("") } else null,
                                FolderAct("Paste", Icons.Rounded.ContentPaste) { app.pasted().let { text = TextFieldValue(it, TextRange(it.length)) } },
                                FolderAct("Paste and go", Icons.Rounded.ContentPasteGo) { go(app.pasted()) },
                                if (has) FolderAct("Clear", Icons.Rounded.Close) { text = TextFieldValue("") } else null,
                            ), spotted::close,
                        )
                    }
                    // The home page's bar brings its magnifier, which fades as the words slide into its place.
                    if (bar != null) Icon(Icons.Rounded.Search, null, Modifier.graphicsLayer { translationX = 4.dp.toPx(); alpha = if (going) 0f else (1f - grown() * 2.6f).coerceIn(0f, 1f) }, tint = cs.primary)
                    if (text.text.isEmpty()) {
                        Text(
                            bar?.hint ?: if (secure) "Search privately" else "Search or type address",
                            Modifier.graphicsLayer { if (bar == null || going) alpha = late() else translationX = 40.dp.toPx() * (1f - grown()) },
                            color = cs.onSurfaceVariant, fontSize = 16.sp, maxLines = 1,
                        )
                    }
                    BasicTextField(
                        text, { text = it },
                        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = late() }.focusRequester(focus).onPreviewKeyEvent { e ->
                            val down = e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown
                            when (e.key) {
                                androidx.compose.ui.input.key.Key.DirectionDown -> { if (down) step(1); true }
                                androidx.compose.ui.input.key.Key.DirectionUp -> { if (down) step(-1); true }
                                androidx.compose.ui.input.key.Key.Enter, androidx.compose.ui.input.key.Key.NumPadEnter -> { if (down) go(rows.getOrNull(at) ?: text.text); true }
                                else -> false
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 16.sp, color = cs.onSurface),
                        cursorBrush = SolidColor(cs.primary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go,
                            autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None,
                        ),
                        keyboardActions = KeyboardActions(onGo = { go(text.text) }),
                    )
                }
            }
            if (input.isNotEmpty()) {
                IconButton(onClick = { text = TextFieldValue("") }, modifier = Modifier.graphicsLayer { alpha = late() }) { Icon(Icons.Rounded.Close, "Clear") }
            }
        }
        if (panes) TwoPanes(
            Modifier.fillMaxSize().graphicsLayer { alpha = lateList() }.imePadding(), mineFirst,
            searches = {
                item(key = "typed") { TypedRow(input, isSearch, engineName, Modifier.row(input)) { go(input) } }
                items(predicted, key = { "p$it" }) { q -> SearchRow(q, input, q in asked, Modifier.animateItem().row(q).otherClicks({ behind(q) }), { go(q) }) { text = TextFieldValue("$q ", TextRange(q.length + 1)) } }
            },
            sites = {
                if (suggestions.isEmpty()) item(key = "none") { EmptyState(Icons.Rounded.TravelExplore, "None of your sites match") }
                items(suggestions, key = { it.url }) { link -> SiteRow(link, input, app.library.isBookmarked(link.url), Modifier.animateItem().row(link.url).otherClicks({ behind(link.url) }), { go(link.url) }) { text = TextFieldValue(link.url, TextRange(link.url.length)) } }
            },
        )
        else LazyColumn(Modifier.fillMaxSize().graphicsLayer { alpha = lateList(); translationY = (1f - grown()) * -20.dp.toPx() }.imePadding(), list) {
            // The page you're on, like Chrome: share it, copy its address, or edit it.
            if (input.isEmpty() && page != null) item(key = "page") {
                val (title, url) = page
                val spot = remember { MenuSpot() }
                val from = remember { arrayOf(Offset.Zero) }
                Box(Modifier.onGloballyPositioned { from[0] = it.positionInRoot() }) {
                SpotMenu(spot) { Acts(siteActs(url, open = false, edit = false), spot::close) }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(App.colors.pill)
                        .tapMenu({ go(url) }) { spot.at = it - from[0] }
                        .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SiteIcon(url, 28.dp, title = title, lookUp = app.settings.siteIcons)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                        Text(UrlUtil.host(url), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = cs.primary)
                    }
                    IconButton(onClick = { leave(); app.model.native.send("share", mapOf("text" to url)) }) {
                        Icon(Icons.Rounded.Share, "Share page")
                    }
                    IconButton(onClick = {
                        val cm = app.activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("Address", url))
                        app.ui.toast("Address copied")
                    }) { Icon(Icons.Rounded.ContentCopy, "Copy address") }
                    IconButton(onClick = { text = TextFieldValue(url, TextRange(0, url.length)) }) {
                        Icon(Icons.Rounded.Edit, "Edit address")
                    }
                }
                }
            }
            // Sites you go to most: your home screen shortcuts, bookmarks and recent pages, as icons.
            if (input.isEmpty()) {
                val sites = run {
                    val seen = HashSet<String>()
                    val all = app.library.shortcuts + app.library.bookmarks + (if (secure) emptyList() else app.library.history)
                    all.filter { it.url.startsWith("http") && seen.add(UrlUtil.host(it.url)) }.take(16)
                }
                if (sites.isNotEmpty()) item(key = "sites") {
                    androidx.compose.foundation.lazy.LazyRow(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                    ) {
                        items(sites, key = { "s" + it.url }) { link ->
                            val spot = remember { MenuSpot() }
                            val from = remember { arrayOf(Offset.Zero) }
                            Box(Modifier.onGloballyPositioned { from[0] = it.positionInRoot() }) {
                            SpotMenu(spot) { Acts(siteActs(link.url, open = true), spot::close) }
                            Column(
                                Modifier.width(84.dp).clip(RoundedCornerShape(16.dp)).tapMenu({ go(link.url) }, { behind(link.url) }) { spot.at = it - from[0] }.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape).background(App.colors.pill),
                                    contentAlignment = Alignment.Center,
                                ) { SiteIcon(link.url, 28.dp, title = link.title, lookUp = app.settings.siteIcons) }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    link.title.ifBlank { UrlUtil.host(link.url) }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                            }
                        }
                    }
                }
            }
            if (input.isNotEmpty()) item(key = "typed") { TypedRow(input, isSearch, engineName, Modifier.row(input)) { go(input) } }
            fun searches() = items(predicted, key = { "p$it" }) { q -> SearchRow(q, input, q in asked, Modifier.animateItem().row(q).otherClicks({ behind(q) }), { go(q) }) { text = TextFieldValue("$q ", TextRange(q.length + 1)) } }
            fun sites() = items(suggestions, key = { it.url }) { link -> SiteRow(link, input, app.library.isBookmarked(link.url), Modifier.animateItem().row(link.url).otherClicks({ behind(link.url) }), { go(link.url) }) { text = TextFieldValue(link.url, TextRange(link.url.length)) } }
            if (mineFirst) { sites(); searches() } else { searches(); sites() }
            items(past, key = { "h$it" }) { q -> PastRow(q, Modifier.animateItem().row(q), { go(q) }, { text = TextFieldValue("$q ", TextRange(q.length + 1)) }, { forget(q) }, { behind(q) }) }
            val clip = clipboard
            if (input.isEmpty() && clip != null) item {
                ListItem(
                    headlineContent = { Text(clip, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("Open what you copied") },
                    leadingContent = { Icon(Icons.Rounded.ContentPasteGo, null) },
                    colors = itemColors,
                    modifier = Modifier.row(clip).clickable { go(clip) },
                )
            }
            if (secure && input.isEmpty()) item {
                Text(
                    "No history in secure tabs",
                    Modifier.fillMaxWidth().padding(24.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** What's typed stands out less than what it could become, like in Chrome. */
private fun finished(text: String, typed: String) = buildAnnotatedString {
    val low = text.lowercase()
    if (low.length != text.length) { append(text); return@buildAnnotatedString }
    val plain = BooleanArray(text.length)
    for (w in typed.lowercase().split(' ')) if (w.isNotEmpty()) low.indexOf(w).let { if (it >= 0) plain.fill(true, it, it + w.length) }
    // In runs, not letter by letter, which would space them differently.
    var at = 0
    while (at < text.length) {
        var end = at
        while (end < text.length && plain[end] == plain[at]) end++
        if (plain[at]) append(text.substring(at, end)) else withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(text.substring(at, end)) }
        at = end
    }
}

@Composable
private fun TypedRow(input: String, isSearch: Boolean, engine: String, modifier: Modifier, onTap: () -> Unit) = ListItem(
    headlineContent = { Text(input, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    supportingContent = { Text(if (isSearch) "Search with $engine" else "Go to site") },
    leadingContent = { RowIcon(if (isSearch) Icons.Rounded.Search else Icons.Rounded.Public, true) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = modifier.clickable(onClick = onTap),
)

/** Every icon in the lists takes the same room, so the words start on one line. */
@Composable
private fun RowIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, strong: Boolean) = Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
    Icon(icon, null, tint = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Something to search for: a clock for what you searched before, a magnifier for the search engine's guess. */
@Composable
private fun SearchRow(q: String, typed: String, before: Boolean, modifier: Modifier, onTap: () -> Unit, onUse: () -> Unit) = ListItem(
    headlineContent = { Text(finished(q, typed), maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leadingContent = { RowIcon(if (before) Icons.Rounded.History else Icons.Rounded.Search, !before) },
    trailingContent = { IconButton(onClick = onUse) { Icon(Icons.Rounded.NorthWest, "Use this and keep typing", Modifier.size(18.dp)) } },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = modifier.clickable(onClick = onTap),
)

/** What was searched for before. Held or right clicked, it can be removed. */
@Composable
private fun PastRow(q: String, modifier: Modifier, onTap: () -> Unit, onUse: () -> Unit, onForget: () -> Unit, onMiddle: () -> Unit) {
    val spot = remember { MenuSpot() }
    val from = remember { arrayOf(Offset.Zero) }
    Box(modifier.onGloballyPositioned { from[0] = it.positionInRoot() }) {
        SpotMenu(spot) {
            Acts(
                listOf(
                    FolderAct("Search again", Icons.Rounded.Search, onTap),
                    FolderAct("Edit", Icons.Rounded.Edit, onUse),
                    FolderAct("Remove", Icons.Rounded.Close, onForget),
                ), spot::close,
            )
        }
        ListItem(
            headlineContent = { Text(q, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = { RowIcon(Icons.Rounded.History, false) },
            trailingContent = { IconButton(onClick = onUse) { Icon(Icons.Rounded.NorthWest, "Use this and keep typing", Modifier.size(18.dp)) } },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.tapMenu(onTap, onMiddle) { spot.at = it - from[0] },
        )
    }
}

/** A bookmark, with a star, or a page you visited. */
@Composable
private fun SiteRow(link: com.zr.securify.data.SiteLink, typed: String, saved: Boolean, modifier: Modifier, onTap: () -> Unit, onUse: () -> Unit) = ListItem(
    headlineContent = { Text(finished(link.title, typed), maxLines = 1, overflow = TextOverflow.Ellipsis) },
    supportingContent = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (saved) { Icon(Icons.Rounded.Star, "Bookmark", Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(4.dp)) }
            Text(UrlUtil.host(link.url), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    },
    leadingContent = { SiteIcon(link.url, 28.dp, title = link.title, lookUp = LocalApp.current.settings.siteIcons) },
    trailingContent = { IconButton(onClick = onUse) { Icon(Icons.Rounded.NorthWest, "Edit", Modifier.size(18.dp)) } },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = modifier.clickable(onClick = onTap),
)

/** Tablets have the room: what to search for on one side and your own sites on the other. */
@Composable
private fun TwoPanes(
    modifier: Modifier, mineFirst: Boolean,
    searches: androidx.compose.foundation.lazy.LazyListScope.() -> Unit, sites: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    @Composable
    fun androidx.compose.foundation.layout.RowScope.Side(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, rows: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) =
        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
            Row(Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
            LazyColumn(Modifier.fillMaxSize(), content = rows)
        }
    Row(modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        if (mineFirst) Side(Icons.Rounded.Bookmarks, "Your sites", sites)
        Side(Icons.Rounded.Search, "Searches", searches)
        if (!mineFirst) Side(Icons.Rounded.Bookmarks, "Your sites", sites)
    }
}
