package com.zr.securify.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.data.ThemeArea
import com.zr.securify.core.UrlUtil
import com.zr.securify.dev.CodeFormat
import com.zr.securify.ext.CodeEdit
import com.zr.securify.ext.ExtProblem
import com.zr.securify.ext.ScriptMeta
import com.zr.securify.ext.UserScript
import kotlinx.coroutines.CancellationException

/** Opens the editor on a script, or on a new one for the site that's open. */
fun AppState.editScript(s: UserScript?) = ui.launch {
    val tab = model.focusedTab
    val start = s?.code ?: ScriptMeta.blank(if (tab.showHome || tab.secure) null else UrlUtil.host(tab.url))
    ui.screen<Unit>(area = ThemeArea.SETTINGS) { ScriptEditor(s, start) }
}

/** Colours for code. Each line is worked out once and kept, so typing in a long script stays quick. */
private class Paint(private val c: CodeColors) : VisualTransformation {
    private val known = object : LinkedHashMap<String, List<Triple<Int, Int, CodeFormat.Ink>>>(256, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, List<Triple<Int, Int, CodeFormat.Ink>>>) = size > 4000
    }
    private var last: Pair<String, TransformedText>? = null

    override fun filter(text: AnnotatedString): TransformedText {
        last?.let { if (it.first == text.text) return it.second }
        // Past this the colours would cost more than they help.
        val t = if (text.length > 120_000) TransformedText(text, OffsetMapping.Identity) else TransformedText(buildAnnotatedString {
            append(text.text)
            var at = 0
            for (line in text.text.split('\n')) {
                for ((from, to, ink) in known.getOrPut(line) { CodeFormat.paint(line, "js") }) {
                    val color = when (ink) { CodeFormat.Ink.WORD -> c.tag; CodeFormat.Ink.TEXT -> c.text; CodeFormat.Ink.NUMBER -> c.number; CodeFormat.Ink.NOTE -> c.note; CodeFormat.Ink.PLAIN -> continue }
                    addStyle(SpanStyle(color = color), at + from, at + to)
                }
                at += line.length + 1
            }
        }, OffsetMapping.Identity)
        last = text.text to t
        return t
    }
}

private val KEYS = listOf("⇥", "{}", "()", "[]", ";", "=", "'", "\"", "`", ".", ",", "=>", "<", ">", "!", "&", "|", "$", "/", "*", "+", "-", "_", ":", "?")

@Composable
private fun OverlayScope.ScriptEditor(first: UserScript?, start: String) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var script by remember { mutableStateOf(first) }
    var saved by remember { mutableStateOf(start) }
    var value by remember { mutableStateOf(TextFieldValue(start)) }
    val undo = remember { mutableStateListOf<TextFieldValue>() }
    val redo = remember { mutableStateListOf<TextFieldValue>() }
    var stepAt by remember { mutableStateOf(0L) }
    var saving by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val colors = codeColors()
    val paint = remember(colors) { Paint(colors) }
    val changed = value.text != saved

    fun at(v: TextFieldValue) = CodeEdit.At(v.text, v.selection.start, v.selection.end)
    fun set(v: TextFieldValue, step: Boolean = false) {
        if (v.text != value.text) {
            val now = System.currentTimeMillis()
            // Quick typing is undone together, not letter by letter.
            if (step || now - stepAt > 700) { undo += value; if (undo.size > 200) undo.removeAt(0) }
            stepAt = now
            redo.clear()
        }
        value = v
    }
    fun put(a: CodeEdit.At) = set(TextFieldValue(a.text, TextRange(a.from, a.to)), step = true)
    fun back() { undo.removeLastOrNull()?.let { redo += value; value = it } }
    fun forth() { redo.removeLastOrNull()?.let { undo += value; value = it } }
    fun find(up: Boolean = false) {
        val i = CodeEdit.find(value.text, query, if (up) value.selection.min else value.selection.max, up)
        if (i == null) app.ui.toast("Not in this script") else { value = value.copy(selection = TextRange(i, i + query.length)); focus.requestFocus() }
    }
    fun save() {
        if (saving) return
        saving = true
        val code = value.text
        app.ui.launch {
            try {
                script = app.addons.saveScript(code, script)
                saved = code
                app.ui.snack("Saved", "Reload page") { app.addons.reload() }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { app.ui.notify("Not saved", Icons.Rounded.ReportProblem, tone = NoticeTone.BAD, detail = (e as? ExtProblem)?.message ?: "There may be no room left") }
            finally { saving = false }
        }
    }
    fun leave() {
        if (!changed) return close()
        app.ui.launch { if (app.ui.confirm("Leave without saving?", "Your changes will be lost", "Leave", "Keep editing", icon = Icons.Rounded.Edit)) close() }
    }
    BackHandler(changed && app.ui.overlays.lastOrNull()?.kind == OverlayKind.SCREEN) { leave() }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenTopBar(remember(value.text.take(4000)) { ScriptMeta.read(value.text)?.name } ?: "Script", { leave() }) {
            IconButton({ back() }, enabled = undo.isNotEmpty()) { Icon(Icons.AutoMirrored.Rounded.Undo, "Undo") }
            IconButton({ forth() }, enabled = redo.isNotEmpty()) { Icon(Icons.AutoMirrored.Rounded.Redo, "Redo") }
            IconButton({ finding = !finding }) { Icon(Icons.Rounded.Search, "Find", tint = if (finding) cs.primary else cs.onSurface) }
            if (saving) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.5.dp)
            else IconButton({ save() }, enabled = changed || script == null) { Icon(Icons.Rounded.Check, "Save", tint = if (changed || script == null) cs.primary else cs.onSurface.copy(alpha = 0.38f)) }
        }
        if (finding) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallField(query, { query = it }, "Find in this script", Modifier.weight(1f), Icons.Rounded.Search) { find() }
            IconButton({ find(true) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Previous") }
            IconButton({ find() }) { Icon(Icons.Rounded.KeyboardArrowDown, "Next") }
        }
        val style = Mono.copy(fontSize = 13.sp, lineHeight = 19.sp)
        val lines = remember(value.text) { value.text.count { it == '\n' } + 1 }
        Row(Modifier.weight(1f).fillMaxWidth().background(cs.surfaceContainerLowest).verticalScroll(rememberScrollState())) {
            Text(
                remember(lines) { (1..lines).joinToString("\n") }, Modifier.background(cs.surfaceContainerLow).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                style = style, color = cs.onSurfaceVariant.copy(alpha = 0.6f), textAlign = TextAlign.End,
            )
            Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                BasicTextField(
                    value, { n -> set(CodeEdit.indent(at(value), at(n)).let { a -> if (a.text == n.text) n else TextFieldValue(a.text, TextRange(a.from, a.to)) }) },
                    Modifier.widthIn(min = 600.dp).padding(8.dp).focusRequester(focus).onPreviewKeyEvent { k ->
                        if (k.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when {
                            k.key == Key.Tab -> { put(CodeEdit.put(at(value), "    ")); true }
                            !k.isCtrlPressed -> false
                            k.key == Key.S -> { save(); true }
                            k.key == Key.F -> { finding = true; true }
                            k.key == Key.Y || k.key == Key.Z && k.isShiftPressed -> { forth(); true }
                            k.key == Key.Z -> { back(); true }
                            else -> false
                        }
                    },
                    textStyle = style.copy(color = cs.onSurface), cursorBrush = SolidColor(cs.primary), visualTransformation = paint,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii),
                )
            }
        }
        // What's slow to reach on a phone's keyboard.
        Row(Modifier.fillMaxWidth().background(cs.surfaceContainer).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 5.dp).navigationBarsPadding()) {
            for (k in KEYS) Box(
                Modifier.padding(horizontal = 2.dp).clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainerHighest).clickable {
                    val a = at(value)
                    put(if (k == "⇥") CodeEdit.put(a, "    ") else if (k.length == 2 && k != "=>") CodeEdit.wrap(a, k.take(1), k.drop(1)) else CodeEdit.put(a, k))
                    focus.requestFocus()
                }.height(38.dp).defaultMinSize(minWidth = 38.dp).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(k, style = Mono.copy(fontSize = 15.sp), color = cs.onSurface) }
        }
    }
}
