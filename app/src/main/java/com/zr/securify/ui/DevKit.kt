package com.zr.securify.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.core.App
import com.zr.securify.dev.CodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The small pieces every page of the developer tools is built from. They're denser than the
// rest of the app, because there's a lot to read in half a screen.

val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)

/** The colours code is written in, for light and dark. */
class CodeColors(val tag: Color, val name: Color, val text: Color, val number: Color, val note: Color)

private val CodeLight = CodeColors(Color(0xFF8A1A6B), Color(0xFF8F4A00), Color(0xFF1A4FB4), Color(0xFF1C6B3A), Color(0xFF6B7280))
private val CodeDark = CodeColors(Color(0xFFF29BD0), Color(0xFFFFC27A), Color(0xFF9CC4FF), Color(0xFF8EDBA8), Color(0xFF9CA3AF))

@Composable
fun codeColors(): CodeColors = if (App.colors.isDark) CodeDark else CodeLight

/** Good, careful and bad, readable on the tools' background. */
@Composable
fun goodColor() = if (App.colors.isDark) Color(0xFF7FDB9A) else Color(0xFF1C6B3A)

@Composable
fun carefulColor() = if (App.colors.isDark) Color(0xFFFFC96B) else Color(0xFF8A5300)

fun AppState.copyText(text: String, what: String = "It") {
    val cm = activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? ClipboardManager
    // Android refuses very long copies and would close the app over them.
    if (text.length > 400_000) return ui.toast("That's too long to copy. Save it instead")
    cm?.setPrimaryClip(ClipData.newPlainText(what, text))
    ui.toast("$what copied")
}

fun AppState.saveText(name: String, text: String, json: Boolean = false) = ui.launch {
    if (docFiles.save(name, text, json)) ui.toast("Saved $name")
}

/** A one-line box for typing, as tall as the buttons beside it. */
@Composable
fun SmallField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    icon: ImageVector? = null, mono: Boolean = false, number: Boolean = false, focus: FocusRequester? = null,
    action: ImeAction = ImeAction.Search, onKey: (KeyEvent) -> Boolean = { false }, onEnter: () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.height(38.dp).clip(RoundedCornerShape(19.dp)).background(cs.surfaceContainerHighest).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            val style = (if (mono) Mono.copy(fontSize = 13.sp) else MaterialTheme.typography.bodyMedium).copy(color = cs.onSurface)
            if (value.isEmpty()) Text(hint, style = style, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value, onChange,
                Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier).onPreviewKeyEvent(onKey),
                singleLine = true, textStyle = style, cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (number) KeyboardType.Number else KeyboardType.Ascii, imeAction = action,
                    autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None,
                ),
                keyboardActions = KeyboardActions(onAny = { onEnter() }),
            )
        }
        if (value.isNotEmpty() && !number) Icon(
            Icons.Rounded.Close, "Clear",
            Modifier.padding(start = 6.dp).size(20.dp).clip(CircleShape).clickable { onChange("") }.padding(2.dp), tint = cs.onSurfaceVariant,
        )
    }
}

/** A small word that's picked or not. */
@Composable
fun SmallChip(label: String, on: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, tint: Color? = null, iconTint: Color? = null, lead: (@Composable (Color) -> Unit)? = null, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ink = if (on) cs.onPrimary else tint ?: cs.onSurfaceVariant
    Row(
        modifier.height(32.dp).clip(RoundedCornerShape(if (on) 16.dp else 10.dp))
            .background(if (on) cs.primary else cs.surfaceContainerHighest)
            .clickable(onClick = onTap).padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Something drawn instead of an icon, in the chip's own colour.
        if (lead != null) {
            lead(ink)
            Spacer(Modifier.width(6.dp))
        }
        if (icon != null) {
            Icon(icon, null, Modifier.size(16.dp), tint = if (on) ink else iconTint ?: ink)
            Spacer(Modifier.width(6.dp))
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1)
    }
}

/** Chips in a line that scrolls sideways when they don't fit. */
@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

/** A part that folds away under its title. */
@Composable
fun Fold(title: String, count: Int? = null, startOpen: Boolean = true, icon: ImageVector? = null, actions: @Composable RowScope.() -> Unit = {}, content: @Composable () -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable { open = !open }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.ExpandMore, if (open) "Fold" else "Open", Modifier.size(18.dp).rotate(if (open) 0f else -90f), tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            if (icon != null) {
                Icon(icon, null, Modifier.size(18.dp), tint = cs.primary)
                Spacer(Modifier.width(8.dp))
            }
            Text(title, style = MaterialTheme.typography.titleSmall, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (count != null) Text("$count", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            actions()
        }
        AnimatedVisibility(open) { Column(Modifier.fillMaxWidth()) { content() } }
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
    }
}

/** A name and a value. Tapping copies the value, unless [onTap] does something else. */
@Composable
fun PairRow(name: String, value: String, valueColor: Color? = null, most: Int = 6, onTap: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val c = codeColors()
    Row(
        Modifier.fillMaxWidth().tapMenu(onTap = { if (onTap != null) onTap() else app.copyText(value, "Value") }) { app.copyText("$name: $value", "Line") }
            .padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString {
                pushStyle(SpanStyle(color = c.name)); append(name); pop()
                append("  ")
                pushStyle(SpanStyle(color = valueColor ?: cs.onSurface)); append(value.take(4000)); pop()
            },
            Modifier.weight(1f), style = Mono, maxLines = most, overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke()
    }
}

/** A message where a list would be. */
@Composable
fun Quiet(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
fun painted(line: String, kind: String): AnnotatedString {
    val c = codeColors()
    return remember(line, kind, c) {
        buildAnnotatedString {
            append(line)
            for ((from, to, ink) in CodeFormat.paint(line, kind)) addStyle(
                SpanStyle(
                    color = when (ink) {
                        CodeFormat.Ink.WORD -> c.tag
                        CodeFormat.Ink.TEXT -> c.text
                        CodeFormat.Ink.NUMBER -> c.number
                        CodeFormat.Ink.NOTE -> c.note
                        CodeFormat.Ink.PLAIN -> Color.Unspecified
                    },
                ),
                from, to,
            )
        }
    }
}

/** A file with line numbers, colours and search. Tidying up only changes how it's shown. */
@Composable
fun CodeView(text: String, kind: String, name: String, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var tidy by remember(text) { mutableStateOf(false) }
    var wrap by rememberSaveable { mutableStateOf(true) }
    var query by remember(text) { mutableStateOf("") }
    var at by remember(text, query, tidy) { mutableIntStateOf(0) }
    val lines by produceState(emptyList<String>(), text, tidy) {
        value = withContext(Dispatchers.Default) { CodeFormat.lines(if (tidy) CodeFormat.pretty(text, kind) else text) }
    }
    val hits by produceState(emptyList<Int>(), lines, query) {
        value = if (query.isEmpty()) emptyList() else withContext(Dispatchers.Default) { lines.indices.filter { lines[it].contains(query, true) } }
    }
    val state = rememberLazyListState()
    LaunchedEffect(hits, at) { hits.getOrNull(at)?.let { state.animateScrollToItem((it - 2).coerceAtLeast(0)) } }
    fun step(by: Int) { if (hits.isNotEmpty()) at = Math.floorMod(at + by, hits.size) }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallField(query, { query = it }, "Find in this file", Modifier.weight(1f), Icons.Rounded.Search) { step(1) }
            if (query.isNotEmpty()) {
                Text(if (hits.isEmpty()) "0" else "${at + 1}/${hits.size}", Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.labelMedium)
                IconButton({ step(-1) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Previous") }
                IconButton({ step(1) }) { Icon(Icons.Rounded.KeyboardArrowDown, "Next") }
            } else {
                if (kind != "text" && kind != "html") IconButton({ tidy = !tidy }) { Icon(Icons.Rounded.DataObject, "Tidy up", tint = if (tidy) cs.primary else cs.onSurfaceVariant) }
                IconButton({ wrap = !wrap }) { Icon(Icons.AutoMirrored.Rounded.WrapText, "Wrap long lines", tint = if (wrap) cs.primary else cs.onSurfaceVariant) }
                IconButton({ app.copyText(text, "File") }) { Icon(Icons.Rounded.ContentCopy, "Copy all", Modifier.size(20.dp)) }
                IconButton({ app.saveText(name, text) }) { Icon(Icons.Rounded.Download, "Save") }
            }
        }
        val digits = lines.size.toString().length
        val longest = remember(lines) { lines.maxOfOrNull { it.length } ?: 0 }
        Box(Modifier.weight(1f).fillMaxWidth().then(if (wrap) Modifier else Modifier.horizontalScroll(rememberScrollState()))) {
            LazyColumn(if (wrap) Modifier.fillMaxSize() else Modifier.fillMaxHeight().width((60 + (longest + digits) * 8).dp), state) {
                itemsIndexed(lines) { i, l ->
                    val hit = query.isNotEmpty() && hits.getOrNull(at) == i
                    Row(
                        Modifier.fillMaxWidth().background(if (hit) cs.primary.copy(alpha = 0.18f) else Color.Transparent)
                            .tapMenu(onTap = {}) { app.copyText(l, "Line") }.padding(horizontal = 8.dp),
                    ) {
                        Text("${i + 1}".padStart(digits), style = Mono, color = cs.onSurfaceVariant.copy(alpha = 0.6f))
                        Spacer(Modifier.width(10.dp))
                        Text(painted(l, kind), style = Mono, color = cs.onSurface, softWrap = wrap)
                    }
                }
            }
        }
    }
}

/** Asks for a longer piece of text, like code. Null when it's closed without saving. */
suspend fun Ui.askCode(icon: ImageVector, title: String, initial: String, ok: String = "Save", detail: String? = null): String? = dialog<String> {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.focusWhenReady() }
    AskCard(icon, title, detail, ok, { close(value.text) }, "Cancel", { close(null) }) {
        OutlinedTextField(
            value, { value = it }, Modifier.fillMaxWidth().heightIn(min = 90.dp, max = 320.dp).focusRequester(focus),
            textStyle = Mono.copy(fontSize = 13.sp), shape = RoundedCornerShape(18.dp),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii),
        )
    }
}

/** One line of a developer tools menu: a picture, a name and what it does. */
class DevAction(val icon: ImageVector, val label: String, val danger: Boolean = false, val run: () -> Unit)

fun AppState.devMenu(at: androidx.compose.ui.geometry.Offset, title: String, detail: String?, actions: List<DevAction?>) = ui.launch {
    ui.popup<Unit>(at) {
        FloatingCard(width = 300.dp) {
            FloatingHeader(title, detail)
            FloatingDivider()
            for (a in actions) {
                if (a == null) FloatingDivider()
                else FloatingRow(a.icon, a.label, tint = if (a.danger) MaterialTheme.colorScheme.error else null) { close(); a.run() }
            }
        }
    }
}

/** A column that scrolls and fills the tools' page. */
@Composable
fun DevScroll(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), content = content)
