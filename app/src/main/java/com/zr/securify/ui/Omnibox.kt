package com.zr.securify.ui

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
import androidx.compose.material.icons.rounded.ContentPasteGo
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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

/** Full-screen address entry with suggestions from bookmarks and history. Closes with what to open. */
@Composable
fun OverlayScope.OmniboxPage(initial: String, secure: Boolean) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var text by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    var clipboard by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) {
        focus.focusWhenReady()
        val cm = app.activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = runCatching { cm?.primaryClip?.getItemAt(0)?.coerceToText(app.activity)?.toString()?.trim() }.getOrNull()
        if (!clip.isNullOrEmpty() && clip.length < 2000) clipboard = clip
    }

    // Leaves the address page with the keyboard closed, so it can't stay up over the page underneath.
    fun leave(value: String? = null) {
        focusManager.clearFocus()
        keyboard?.hide()
        close(value)
    }
    fun go(value: String) {
        if (value.isBlank()) return
        leave(value.trim())
    }

    val input = text.text.trim()
    val suggestions = remember(input, secure) { app.library.suggest(input, bookmarksOnly = secure) }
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
    val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)

    Column(Modifier.fillMaxSize().background(cs.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            Modifier.fillMaxWidth().height(64.dp).background(App.colors.bar).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Row(
                Modifier.weight(1f).height(44.dp).background(App.colors.pill, RoundedCornerShape(22.dp)).padding(horizontal = 14.dp),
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
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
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
                IconButton(onClick = { text = TextFieldValue("") }) { Icon(Icons.Rounded.Close, "Clear") }
            }
        }
        LazyColumn(Modifier.fillMaxSize().imePadding()) {
            if (input.isNotEmpty()) item {
                ListItem(
                    headlineContent = { Text(input, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(if (isSearch) "Search with $engineName" else "Go to site") },
                    leadingContent = { Icon(if (isSearch) Icons.Rounded.Search else Icons.Rounded.Public, null) },
                    colors = itemColors,
                    modifier = Modifier.clickable { go(input) },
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
                    modifier = Modifier.animateItem().clickable { go(q) },
                )
            }
            val clip = clipboard
            if (input.isEmpty() && clip != null) item {
                ListItem(
                    headlineContent = { Text(clip, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("Open what you copied") },
                    leadingContent = { Icon(Icons.Rounded.ContentPasteGo, null) },
                    colors = itemColors,
                    modifier = Modifier.clickable { go(clip) },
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
                    modifier = Modifier.clickable { go(link.url) },
                )
            }
            if (secure && input.isEmpty()) item {
                Text(
                    "Secure tabs don't show or save history.",
                    Modifier.fillMaxWidth().padding(24.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
