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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.zr.securify.data.ThemeArea
import com.zr.securify.core.UrlUtil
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

private val KEYS = listOf("⇥", "{}", "()", "[]", ";", "=", "'", "\"", "`", ".", ",", "=>", "<", ">", "!", "&", "|", "$", "/", "*", "+", "-", "_", ":", "?")

@Composable
private fun OverlayScope.ScriptEditor(first: UserScript?, start: String) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    var script by remember { mutableStateOf(first) }
    var saved by remember { mutableStateOf(start) }
    var changed by remember { mutableStateOf(false) }
    var edits by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf(ScriptMeta.read(start)?.name) }
    var saving by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val colors = codeColors()
    val view = androidx.compose.ui.platform.LocalContext.current
    val box = remember {
        CodeBox(view, start, colors, cs.onSurface.toArgb(), cs.primary.toArgb(), cs.onSurfaceVariant.copy(alpha = 0.6f).toArgb(), cs.surfaceContainerLow.toArgb(), cs.primary.copy(alpha = 0.3f).toArgb())
    }

    fun find(up: Boolean = false) { if (query.isNotEmpty() && !box.find(query, up)) app.ui.toast("Not in this script") }
    fun save() {
        if (saving) return
        saving = true
        val code = box.text.toString()
        app.ui.launch {
            try {
                script = app.addons.saveScript(code, script)
                saved = code
                changed = box.text.toString() != saved
                app.ui.snack("Saved", "Reload page") { app.addons.reload() }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { app.ui.notify("Not saved", Icons.Rounded.ReportProblem, tone = NoticeTone.BAD, detail = (e as? ExtProblem)?.message ?: "There may be no room left") }
            finally { saving = false }
        }
    }
    SideEffect {
        box.onSave = { save() }
        box.onFind = { finding = true }
        box.onEdit = {
            edits++
            changed = !box.text.contentEquals(saved)
            title = ScriptMeta.read(box.text.take(8000).toString())?.name ?: title
        }
    }
    fun leave() {
        if (!changed) return close()
        app.ui.launch { if (app.ui.confirm("Leave without saving?", "Your changes will be lost", "Leave", "Keep editing", icon = Icons.Rounded.Edit)) close() }
    }
    BackHandler(changed && app.ui.overlays.lastOrNull()?.kind == OverlayKind.SCREEN) { leave() }

    // The cursor waits in the code; the keyboard only comes when it's tapped.
    LaunchedEffect(Unit) { box.requestFocus() }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenTopBar(title ?: "Script", { leave() }) {
            @Suppress("UNUSED_EXPRESSION") edits
            IconButton({ box.undo() }, enabled = edits >= 0 && box.edits.canUndo) { Icon(Icons.AutoMirrored.Rounded.Undo, "Undo") }
            IconButton({ box.redo() }, enabled = edits >= 0 && box.edits.canRedo) { Icon(Icons.AutoMirrored.Rounded.Redo, "Redo") }
            IconButton({ finding = !finding }) { Icon(Icons.Rounded.Search, "Find", tint = if (finding) cs.primary else cs.onSurface) }
            if (saving) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.5.dp)
            else IconButton({ save() }, enabled = changed || script == null) { Icon(Icons.Rounded.Check, "Save", tint = if (changed || script == null) cs.primary else cs.onSurface.copy(alpha = 0.38f)) }
        }
        if (finding) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallField(query, { query = it }, "Find in this script", Modifier.weight(1f), Icons.Rounded.Search) { find() }
            IconButton({ find(true) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Previous") }
            IconButton({ find() }) { Icon(Icons.Rounded.KeyboardArrowDown, "Next") }
        }
        // In a layer of its own, so scrolling it doesn't draw the bars around it again.
        AndroidView({ box }, Modifier.weight(1f).fillMaxWidth().graphicsLayer().background(cs.surfaceContainerLowest))
        // What's slow to reach on a phone's keyboard.
        Row(Modifier.fillMaxWidth().background(cs.surfaceContainer).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 5.dp).navigationBarsPadding()) {
            for (k in KEYS) Box(
                Modifier.padding(horizontal = 2.dp).clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainerHighest).clickable {
                    box.put({ a -> if (k == "⇥") CodeEdit.put(a, "    ") else if (k.length == 2 && k != "=>") CodeEdit.wrap(a, k.take(1), k.drop(1)) else CodeEdit.put(a, k) }, k)
                }.height(38.dp).defaultMinSize(minWidth = 38.dp).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(k, style = Mono.copy(fontSize = 15.sp), color = cs.onSurface) }
        }
    }
}
