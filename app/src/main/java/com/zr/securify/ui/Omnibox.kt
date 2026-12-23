package com.zr.securify.ui

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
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
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil

/**
 * Full-screen address entry with suggestions from bookmarks and history. Closes with what to open.
 * [spot] is where the field that was tapped is, in window pixels: this one grows out of it and goes
 * back into it. It's told whether a page is being opened.
 */
@Composable
fun OverlayScope.OmniboxPage(initial: String, secure: Boolean, page: Pair<String, String>? = null, typing: Boolean = false, spot: (going: Boolean) -> Rect? = { null }) {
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

    val input = text.text.trim()
    // With nothing typed, the row of site icons already shows bookmarks, so the list stays empty.
    val suggestions = remember(input, secure) { if (input.isEmpty()) emptyList() else app.library.suggest(input, bookmarksOnly = secure) }
    val isSearch = input.isNotEmpty() && UrlUtil.fromInput(input, "\u0000%s").startsWith("\u0000")
    val engineName = UrlUtil.engineName(app.settings.searchEngine)
    // What people often search for, from the search engine, as you type. Never in secure tabs.
    val predicted by androidx.compose.runtime.produceState(emptyList<String>(), input, secure) {
        value = if (secure || !app.settings.searchSuggestions || input.length < 2 || !isSearch) emptyList()
        else {
            kotlinx.coroutines.delay(160)
            com.zr.securify.core.Suggest.fetch(app.settings.searchEngine, input)
        }
    }
    // What Enter opens: what's typed, or the row the arrow keys are on.
    val rows = if (input.isEmpty()) listOfNotNull(clipboard) else listOf(input) + predicted + suggestions.map { it.url }
    var at by remember(input) { androidx.compose.runtime.mutableIntStateOf(-1) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    fun step(by: Int) {
        if (rows.isEmpty()) return
        at = (at + by).coerceIn(-1, rows.lastIndex)
        app.ui.launch { if (at >= 0 && input.isNotEmpty()) list.animateScrollToItem((at - 2).coerceAtLeast(0)) }
    }
    @Composable
    fun Modifier.row(value: String) = if (at >= 0 && rows.getOrNull(at) == value) background(cs.secondaryContainer.copy(alpha = 0.7f)) else this
    val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)

    val grown = LocalGrown.current
    val base = cs.background
    val bar = App.colors.bar
    val pill = App.colors.pill
    // Where the field belongs, and where it's drawn on the way there.
    var here by remember { mutableStateOf(Rect.Zero) }
    fun now(): Rect = lerp(spot(going) ?: here, here, grown())
    /** Comes in once the field is part of the way, and is gone before it's back. */
    fun late() = ((grown() - 0.5f) / 0.5f).coerceIn(0f, 1f)

    Column(Modifier.fillMaxSize().drawBehind { drawRect(base, alpha = grown()) }.windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            // Above the list, because from the home page the field comes up over it.
            Modifier.zIndex(1f).fillMaxWidth().height(64.dp).drawBehind { drawRect(bar, alpha = grown()) }.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { leave() }, modifier = Modifier.graphicsLayer { alpha = late() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Row(
                Modifier.weight(1f).height(44.dp).onPlaced { here = Rect(it.positionInRoot(), it.size.toSize()) }
                    .drawBehind {
                        val r = now()
                        drawRoundRect(pill, r.topLeft - here.topLeft, r.size, CornerRadius(r.height / 2), alpha = (grown() * 5f).coerceIn(0f, 1f))
                    }
                    .graphicsLayer {
                        val r = now()
                        translationX = r.left - here.left
                        translationY = r.center.y - here.center.y
                    }
                    // Apart from the moving: in one layer, fading cuts the words off where the field ends up.
                    .graphicsLayer { alpha = late() }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (secure) {
                    Icon(Icons.Rounded.Shield, null, Modifier.size(18.dp), tint = App.colors.secondary)
                    Spacer(Modifier.width(10.dp))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (text.text.isEmpty()) {
                        Text(
                            if (secure) "Search privately" else "Search or type address",
                            color = cs.onSurfaceVariant, fontSize = 16.sp,
                        )
                    }
                    BasicTextField(
                        text, { text = it },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { e ->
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
        LazyColumn(Modifier.fillMaxSize().graphicsLayer { alpha = late(); translationY = (1f - grown()) * -20.dp.toPx() }.imePadding(), list) {
            // The page you're on, like Chrome: share it, copy its address, or edit it.
            if (input.isEmpty() && page != null) item(key = "page") {
                val (title, url) = page
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                        .background(App.colors.pill, RoundedCornerShape(24.dp))
                        .clickable { go(url) }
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
                            Column(
                                Modifier.width(84.dp).clip(RoundedCornerShape(16.dp)).clickable { go(link.url) }.padding(vertical = 8.dp),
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
            if (input.isNotEmpty()) item {
                ListItem(
                    headlineContent = { Text(input, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(if (isSearch) "Search with $engineName" else "Go to site") },
                    leadingContent = { Icon(if (isSearch) Icons.Rounded.Search else Icons.Rounded.Public, null) },
                    colors = itemColors,
                    modifier = Modifier.row(input).clickable { go(input) },
                )
            }
            items(predicted, key = { "p$it" }) { q ->
                ListItem(
                    headlineContent = { Text(q, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Icon(Icons.Rounded.Search, null, tint = cs.primary) },
                    trailingContent = {
                        IconButton(onClick = { text = TextFieldValue("$q ", TextRange(q.length + 1)) }) {
                            Icon(Icons.Rounded.NorthWest, "Use this and keep typing", Modifier.size(18.dp))
                        }
                    },
                    colors = itemColors,
                    modifier = Modifier.animateItem().row(q).clickable { go(q) },
                )
            }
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
            items(suggestions, key = { it.url }) { link ->
                ListItem(
                    headlineContent = { Text(link.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(UrlUtil.host(link.url), maxLines = 1) },
                    leadingContent = { SiteIcon(link.url, 28.dp, title = link.title, lookUp = app.settings.siteIcons) },
                    trailingContent = {
                        IconButton(onClick = { text = TextFieldValue(link.url, TextRange(link.url.length)) }) {
                            Icon(Icons.Rounded.NorthWest, "Edit", Modifier.size(18.dp))
                        }
                    },
                    colors = itemColors,
                    modifier = Modifier.row(link.url).clickable { go(link.url) },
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
