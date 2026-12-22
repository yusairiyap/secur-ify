package com.zr.securify.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.dev.DevSession
import com.zr.securify.dev.JsValue
import com.zr.securify.dev.LogLevel
import com.zr.securify.dev.LogLine

/** What the page says, and a line to say something back. */
@Composable
fun DevConsole(s: DevSession) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var show by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    val lines = s.console.filter { l ->
        (show == "All" && l.level != LogLevel.VERBOSE || when (l.level) {
            LogLevel.ERROR -> show == "Errors"
            LogLevel.WARNING -> show == "Warnings"
            LogLevel.VERBOSE -> show == "Debug"
            LogLevel.INFO -> show == "Info"
            else -> false
        }) && (query.isEmpty() || l.text.contains(query, true) || l.source?.contains(query, true) == true)
    }
    val state = rememberLazyListState()
    // Follows new lines while you're at the end, and stays put while you read further up.
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(state.isScrollInProgress) { if (!state.isScrollInProgress) follow = !state.canScrollForward }
    LaunchedEffect(lines.lastOrNull()?.key) { if (follow && lines.isNotEmpty()) state.scrollToItem(lines.lastIndex) }
    Column(Modifier.fillMaxSize()) {
        ChipRow {
            IconButton({ s.clearConsole() }, Modifier.size(34.dp)) { Icon(Icons.Rounded.Block, "Clear", Modifier.size(18.dp)) }
            SmallField(query, { query = it }, "Filter", Modifier.width(170.dp), Icons.Rounded.Search)
            fun count(l: LogLevel) = s.console.count { it.level == l }.let { if (it == 0) "" else " $it" }
            SmallChip("All", show == "All", icon = Icons.Rounded.Apps) { show = "All" }
            SmallChip("Errors${count(LogLevel.ERROR)}", show == "Errors", icon = Icons.Rounded.Error, iconTint = MaterialTheme.colorScheme.error) { show = "Errors" }
            SmallChip("Warnings${count(LogLevel.WARNING)}", show == "Warnings", icon = Icons.Rounded.Warning, iconTint = carefulColor()) { show = "Warnings" }
            SmallChip("Info", show == "Info", icon = Icons.Rounded.Info) { show = "Info" }
            SmallChip("Debug${count(LogLevel.VERBOSE)}", show == "Debug", icon = Icons.Rounded.BugReport) { show = "Debug" }
            SmallChip("Keep", s.keepLog, icon = Icons.Rounded.PushPin) { s.keepLog = !s.keepLog; app.settings.update { devKeep = s.keepLog } }
            IconButton({ app.saveText("console.txt", s.console.joinToString("\n") { "${it.level.name.lowercase()}: ${it.text}" + (it.source?.let { f -> "  ($f)" } ?: "") }) }, Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Download, "Save", Modifier.size(18.dp))
            }
        }
        if (lines.isEmpty()) Quiet(if (s.console.isEmpty()) "Nothing here yet. Messages from the page show up as it runs" else "Nothing matches", Modifier.weight(1f))
        else LazyColumn(Modifier.weight(1f).fillMaxWidth(), state) { items(lines, key = { it.key }) { Line(s, it) } }
        HorizontalDivider(color = cs.outlineVariant)
        Prompt(s) { follow = true }
    }
}

@Composable
private fun Line(s: DevSession, l: LogLine) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val color = when (l.level) {
        LogLevel.ERROR -> cs.error
        LogLevel.WARNING -> carefulColor()
        LogLevel.VERBOSE, LogLevel.INPUT -> cs.onSurfaceVariant
        else -> cs.onSurface
    }
    var open by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth()
            .background(if (l.level == LogLevel.ERROR || l.level == LogLevel.WARNING) color.copy(alpha = 0.07f) else Color.Transparent)
            .tapMenu(onTap = { if (l.stack.isNotEmpty()) open = !open }) { app.copyText(l.text, "Message") }
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Row {
            Box(Modifier.size(20.dp, 17.dp), contentAlignment = Alignment.Center) {
                val icon = when (l.level) {
                    LogLevel.ERROR -> Icons.Rounded.Error
                    LogLevel.WARNING -> Icons.Rounded.Warning
                    LogLevel.INPUT -> Icons.Rounded.ChevronRight
                    LogLevel.RESULT -> Icons.AutoMirrored.Rounded.KeyboardArrowLeft
                    else -> null
                }
                if (icon != null) Icon(icon, null, Modifier.size(15.dp), tint = if (l.level == LogLevel.INPUT) cs.primary else color)
            }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                // Plain words run together on one line; anything that opens gets its own.
                val plain = l.values.takeWhile { it.objectId == null }
                if (plain.isNotEmpty()) Text(plain.joinToString(" ") { it.text }.take(8000), style = Mono, color = if (l.level == LogLevel.RESULT) typeColor(plain[0], color) else color, maxLines = if (open) 200 else 20, overflow = TextOverflow.Ellipsis)
                for (v in l.values.drop(plain.size)) Value(s, null, v, color, 0)
                if (open) for (f in l.stack) Text(f, style = Mono, color = cs.onSurfaceVariant)
            }
            if (l.times > 1) Text("${l.times}", Modifier.padding(start = 6.dp).clip(CircleShape).background(cs.secondaryContainer).padding(horizontal = 7.dp), style = MaterialTheme.typography.labelSmall, color = cs.onSecondaryContainer)
            l.source?.let { Text(it, Modifier.padding(start = 8.dp).heightIn(max = 34.dp), style = Mono, color = cs.onSurfaceVariant, maxLines = 1) }
        }
    }
    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
}

@Composable
private fun typeColor(v: JsValue, plain: Color): Color = when (v.type) {
    "string" -> codeColors().text
    "number", "boolean", "bigint" -> codeColors().number
    "undefined" -> codeColors().note
    else -> plain
}

/** A value that opens to show what's inside it, as deep as you like. */
@Composable
private fun Value(s: DevSession, name: String?, v: JsValue, plain: Color, depth: Int) {
    val app = LocalApp.current
    var open by remember(v) { mutableStateOf(false) }
    val id = v.objectId
    val inside by produceState<List<Pair<String, JsValue>>?>(null, open) { if (open && id != null && value == null) value = s.inside(id) }
    Row(Modifier.fillMaxWidth().tapMenu(onTap = { if (id != null) open = !open }) { app.copyText(v.text, "Value") }.padding(vertical = 1.dp)) {
        if (id != null) Icon(Icons.Rounded.ExpandMore, null, Modifier.size(16.dp).rotate(if (open) 0f else -90f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else Spacer(Modifier.width(16.dp))
        if (name != null) Text("$name: ", style = Mono, color = codeColors().name)
        Text(
            if (v.type == "string" && name != null) "\"${v.text}\"" else v.text, style = Mono, color = typeColor(v, plain),
            maxLines = if (open) 30 else 4, overflow = TextOverflow.Ellipsis,
        )
    }
    if (open) Column(Modifier.padding(start = if (depth < 8) 12.dp else 0.dp)) { inside?.forEach { (k, x) -> Value(s, k, x, plain, depth + 1) } }
}

/** Where you type JavaScript. Enter runs it, Shift and Enter starts a new line, and up brings back what you ran. */
@Composable
private fun Prompt(s: DevSession, onRun: () -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var text by remember(s) { mutableStateOf(TextFieldValue("")) }
    var back by remember(s) { mutableIntStateOf(0) }
    val ends by produceState(emptyList<String>(), text.text) {
        value = emptyList()
        if (text.text.isBlank()) return@produceState
        kotlinx.coroutines.delay(140)
        value = s.complete(text.text)
    }
    fun put(t: String) { text = TextFieldValue(t, TextRange(t.length)) }
    fun run() {
        if (text.text.isBlank()) return
        s.run(text.text)
        back = 0
        put("")
        onRun()
    }
    fun recall(by: Int) {
        back = (back + by).coerceIn(0, s.typed.size)
        put(if (back == 0) "" else s.typed[s.typed.size - back])
    }
    fun finish(word: String) = put(text.text.replace(Regex("[\\w$]*$"), "") + word)
    if (ends.isNotEmpty()) ChipRow { for (e in ends) SmallChip(e, false) { finish(e) } }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = cs.primary)
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f).padding(vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (text.text.isEmpty()) Text("Run JavaScript", style = Mono, color = cs.onSurfaceVariant)
            BasicTextField(
                text, { text = it },
                Modifier.fillMaxWidth().heightIn(max = 120.dp).onPreviewKeyEvent { e ->
                    val down = e.type == KeyEventType.KeyDown
                    when (e.key) {
                        Key.Enter, Key.NumPadEnter -> if (e.isShiftPressed) false else { if (down) run(); true }
                        Key.DirectionUp -> if ('\n' in text.text) false else { if (down) recall(1); true }
                        Key.DirectionDown -> if ('\n' in text.text) false else { if (down) recall(-1); true }
                        Key.Tab -> if (ends.isEmpty()) false else { if (down) finish(ends[0]); true }
                        else -> false
                    }
                },
                textStyle = Mono.copy(color = cs.onSurface), cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Go, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                keyboardActions = KeyboardActions(onAny = { run() }),
            )
        }
        IconButton({ recall(1) }) { Icon(Icons.Rounded.History, "Bring back what you ran", Modifier.size(19.dp), tint = cs.onSurfaceVariant) }
        IconButton({ run() }) { Icon(Icons.Rounded.PlayArrow, "Run", tint = cs.primary) }
    }
}
