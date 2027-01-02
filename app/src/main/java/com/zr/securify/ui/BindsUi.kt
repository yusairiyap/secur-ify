package com.zr.securify.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App

// Settings > Shortcuts: which keys, mouse buttons and mouse lines do what.

/** Saves what's changed, and tells the pages, which scroll along with the mouse by themselves. */
private fun AppState.keep(changed: Map<String, String>) { settings.update { binds = changed }; model.applyPrefs() }

/** Saves what [t] does from now on, and says what it did before. */
private fun AppState.bind(t: Trigger, s: Shortcut?) {
    val was = keys.binds.of(t)
    if (was == s) return
    val before = settings.binds
    keep(keys.binds.with(t, s))
    ui.notify(
        if (s == null) "${t.text} does nothing now" else "${t.text}: ${s.label}", Icons.Rounded.Check,
        listOf("Undo" to { keep(before) }), detail = if (was != null && s != null) "It was for: ${was.label}" else null,
    )
}

/** The whole page: keys by what they do, and the mouse and its lines each with what they do. */
@Composable
internal fun BindsPage() {
    val app = LocalApp.current
    val s = app.settings
    var by by rememberSaveable { mutableStateOf(By.KEYS) }
    val binds = app.keys.binds
    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Segments(
            listOf(By.KEYS to "Keyboard", By.MOUSE to "Mouse", By.LINE to "Gestures"), by,
            mapOf(By.KEYS to Icons.Rounded.Keyboard, By.MOUSE to Icons.Rounded.Mouse, By.LINE to Icons.Rounded.Gesture),
        ) { by = it }
    }
    AnimatedContent(by, transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "by") { shown ->
        Column {
            when (shown) {
                By.KEYS -> for ((group, list) in Shortcut.entries.filter { (!it.dev || s.devTools) && it != Shortcut.GLIDE }.groupBy { it.group }) SettingsGroup(group) {
                    for (action in list) {
                        val ways = binds.waysTo(action, By.KEYS)
                        BindRow(action.label, { Caps(ways) }) { app.changeKeys(action) }
                    }
                }
                By.MOUSE -> {
                    SettingsGroup("Over a page") {
                        for ((t, action) in binds.all(By.MOUSE).sortedBy { (t, _) -> Trigger.MOUSE.keys.indexOf(t.what) }) BindRow(t.text, { Text(action.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End) }) { app.pickFor(t) }
                        AddRow("Add a button or the wheel") { app.addWay(By.MOUSE) }
                    }
                    Hint("A middle click on a link still opens it in a tab behind")
                }
                By.LINE -> {
                    SettingsGroup {
                        SwitchRow(Icons.Rounded.Gesture, "Mouse gestures", "Hold the right button and draw", s.mouseLines) { v -> s.update { mouseLines = v } }
                        if (s.mouseLines) SwitchRow(Icons.Rounded.Timeline, "Show the line", "While you draw it", s.mouseTrail) { v -> s.update { mouseTrail = v } }
                    }
                    if (s.mouseLines) SettingsGroup("Lines") {
                        for ((t, action) in binds.all(By.LINE).sortedWith(compareBy({ it.first.what.length }, { it.first.what }))) BindRow(
                            action.label, { Text(t.text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                            lead = { Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) { LineShape(t.what, 30.dp, MaterialTheme.colorScheme.onSecondaryContainer) } },
                        ) { app.pickFor(t) }
                        AddRow("Draw another") { app.addWay(By.LINE) }
                    }
                }
            }
            if (binds.changedIn(shown) > 0) Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
                TextButton({
                    val before = s.binds
                    app.keep(app.keys.binds.reset(shown))
                    app.ui.notify("Back to how they came", Icons.Rounded.RestartAlt, listOf("Undo" to { app.keep(before) }))
                }) {
                    Icon(Icons.Rounded.RestartAlt, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(when (shown) { By.KEYS -> "Reset the keyboard"; By.MOUSE -> "Reset the mouse"; By.LINE -> "Reset the gestures" })
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(
    text, Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 4.dp),
    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Caps(ways: List<Trigger>) {
    if (ways.isEmpty()) Text("None", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    else Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        KeyCap(ways.first().text)
        if (ways.size > 1) Text("+${ways.size - 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BindRow(title: String, end: @Composable () -> Unit, lead: (@Composable () -> Unit)? = null, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(App.colors.pill).clickable(onClick = onTap).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (lead != null) { lead(); Spacer(Modifier.width(14.dp)) }
    Text(title, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Box(Modifier.widthIn(max = 200.dp)) { end() }
}

@Composable
private fun AddRow(title: String, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(App.colors.pill).clickable(onClick = onTap).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.width(14.dp))
    Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
}

/** What [t] should do: every action, and nothing. */
private fun AppState.pickFor(t: Trigger) = ui.launch {
    val now = keys.binds.of(t)
    val to = ui.sheet<String>(area = ThemeAreaOfSettings) {
        val cs = MaterialTheme.colorScheme
        Panel(if (t.by == By.LINE) Icons.Rounded.Gesture else if (t.by == By.MOUSE) Icons.Rounded.Mouse else Icons.Rounded.Keyboard, t.text, "What should it do?", lead = if (t.by != By.LINE) null else ({ LineShape(t.what, 32.dp, cs.primary) })) {
            @Composable
            fun Line(label: String, on: Boolean, name: String) = Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(14.dp)).background(if (on) cs.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { close(name) }.heightIn(min = 46.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = if (on) cs.onPrimaryContainer else cs.onSurface)
                if (on) Icon(Icons.Rounded.Check, null, tint = cs.onPrimaryContainer)
            }
            Line("Nothing", now == null, "")
            for ((group, list) in Shortcut.entries.filter { (!it.dev || settings.devTools) && it != Shortcut.PICK_TAB && t.fits(it) }.groupBy { it.group }) {
                Text(group, Modifier.padding(start = 26.dp, top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = cs.primary)
                for (a in list) Line(a.label, a == now, a.name)
            }
        }
    } ?: return@launch
    bind(t, Shortcut.entries.firstOrNull { it.name == to })
}

private val ThemeAreaOfSettings = com.zr.securify.data.ThemeArea.SETTINGS

/** A new button, wheel turn or line, and then what it should do. */
private fun AppState.addWay(by: By) = ui.launch {
    val t = ui.dialog<Trigger>(tapOutside = true) {
        var got by remember { mutableStateOf<Trigger?>(null) }
        AskCard(
            if (by == By.LINE) Icons.Rounded.Draw else Icons.Rounded.Mouse, if (by == By.LINE) "Draw a line" else "Use the mouse here",
            if (by == By.LINE) "With a finger or the mouse, like an L" else "A side button, the middle one, or the wheel with Ctrl, Alt or Shift",
            "Next", { close(got) }, no = "Cancel", onNo = { close(null) }, enabled = got?.let { it.refused == null } == true,
        ) { CatchPad(by, got, { close(null) }) { got = it } }
    } ?: return@launch
    pickFor(t)
}

/** All the keys for one action: take some away, or press new ones. */
private fun AppState.changeKeys(s: Shortcut) = ui.launch {
    ui.dialog<Unit>(tapOutside = true) {
        val app = LocalApp.current
        val cs = MaterialTheme.colorScheme
        var got by remember { mutableStateOf<Trigger?>(null) }
        val ways = app.keys.binds.waysTo(s)
        AskCard(
            Icons.Rounded.Keyboard, s.label, null, if (got == null) "Done" else "Use these",
            { got?.let { app.bind(it, s) }; close(Unit) }, no = if (got == null) "Close" else "Cancel", onNo = { close(Unit) }, enabled = got == null || got?.refused == null,
        ) {
            if (ways.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (t in ways) Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(cs.secondaryContainer).padding(start = 12.dp, end = 2.dp).height(36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t.text, style = MaterialTheme.typography.labelLarge, color = cs.onSecondaryContainer)
                    IconButton({ app.bind(t, null) }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Close, "Remove ${t.text}", Modifier.size(16.dp), tint = cs.onSecondaryContainer) }
                }
            }
            CatchPad(By.KEYS, got, { close(Unit) }) { got = it }
        }
    }
}

/**
 * Takes the next keys, mouse button or line, and shows what it got. Keys and the side buttons come from the whole
 * app while it's open, the rest from here.
 */
@Composable
private fun CatchPad(by: By, got: Trigger?, onLeave: () -> Unit, onGot: (Trigger) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val tell by rememberUpdatedState(onGot)
    DisposableEffect(by) {
        val catch: (Trigger) -> Unit = { if (it.by == by) tell(it) }
        app.keys.catcher = catch
        onDispose { if (app.keys.catcher === catch) app.keys.catcher = null }
    }
    // The card is a window of its own, so they come here first. A side button also comes as Android's Back.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.focusWhenReady() }
    BackHandler { if (by != By.MOUSE || !app.mouse.sideBack) onLeave() }
    val view = LocalView.current
    if (by == By.MOUSE) DisposableEffect(view) {
        view.setOnGenericMotionListener { _, e -> app.mouse.side(e)?.let { app.mouse.sideDone(it.what); tell(it); true } ?: false }
        onDispose { view.setOnGenericMotionListener(null) }
    }
    val points = remember { mutableStateListOf<Offset>() }
    val used = got?.takeIf { it.refused == null }?.let { app.keys.binds.of(it) }
    Box(
        Modifier.fillMaxWidth().height(if (by == By.LINE) 220.dp else 140.dp).clip(RoundedCornerShape(22.dp)).background(cs.surfaceContainerHighest)
            .border(2.dp, if (got == null) cs.outlineVariant else if (got.refused == null) cs.primary else cs.error, RoundedCornerShape(22.dp))
            .onPreviewKeyEvent { app.keys.onKey(it.nativeKeyEvent) }.focusRequester(focus).focusable()
            .then(if (by == By.LINE) Modifier.drawsLines(points) { tell(Trigger.line(it)) } else if (by == By.MOUSE) Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val c = e.changes.firstOrNull() ?: continue
                        val m = e.keyboardModifiers
                        fun say(what: String) { tell(Trigger(By.MOUSE, what, m.isCtrlPressed, m.isShiftPressed, m.isAltPressed)); e.changes.forEach { it.consume() } }
                        when {
                            e.type == PointerEventType.Scroll -> {
                                val d = c.scrollDelta.let { if (it.y == 0f) it.x else it.y }
                                val right = e.buttons.isSecondaryPressed
                                if (d != 0f) say(if (right) { if (d < 0) Trigger.RIGHT_UP else Trigger.RIGHT_DOWN } else if (d < 0) Trigger.WHEEL_UP else Trigger.WHEEL_DOWN)
                            }
                            e.type == PointerEventType.Press && c.type == PointerType.Mouse && e.buttons.isTertiaryPressed -> say(Trigger.MIDDLE)
                        }
                    }
                }
            } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (by == By.LINE) Canvas(Modifier.fillMaxSize()) { line(points, cs.primary, 4.dp) }
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (got == null) {
                Icon(when (by) { By.KEYS -> Icons.Rounded.Keyboard; By.MOUSE -> Icons.Rounded.Mouse; By.LINE -> Icons.Rounded.Draw }, null, Modifier.size(28.dp), tint = cs.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text(
                    when (by) { By.KEYS -> if (app.keys.hasKeyboard) "Press the new keys" else "Connect a keyboard, then press the new keys"; By.MOUSE -> "Click or turn the wheel here"; By.LINE -> "Draw here" },
                    style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            } else {
                if (by == By.LINE && points.isEmpty()) LineShape(got.what, 56.dp, cs.primary)
                Text(got.text, style = MaterialTheme.typography.headlineSmall, color = cs.onSurface, textAlign = TextAlign.Center)
                val note = got.refused ?: used?.let { "Now for: ${it.label}" }
                if (note != null) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (got.refused != null) { Icon(Icons.Rounded.DoNotDisturbOn, null, Modifier.size(16.dp), tint = cs.error); Spacer(Modifier.width(6.dp)) }
                    Text(note, style = MaterialTheme.typography.bodyMedium, color = if (got.refused != null) cs.error else cs.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Draws with any button or a finger, and answers with the strokes once it's let go. */
private fun Modifier.drawsLines(points: MutableList<Offset>, onDone: (String) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        down.consume()
        val read = Strokes(22.dp.toPx()).apply { start(down.position.x, down.position.y) }
        points.clear()
        points += down.position
        while (true) {
            val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            c.consume()
            if (!c.pressed) break
            points += c.position
            read.move(c.position.x, c.position.y)
        }
        points.clear()
        if (read.drawn.isNotEmpty()) onDone(read.drawn)
    }
}
