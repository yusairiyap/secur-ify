package com.zr.securify.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab

/**
 * The menu's own edit mode: hold and drag to move, the minus badge hides an
 * item, the plus badge brings it back, and tapping a name renames it. Zoom shows as
 * the same line of controls it is in the menu.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MenuEditGrid(tab: BrowserTab, floating: Boolean = false, onDone: () -> Unit) {
    val app = LocalApp.current
    val settings = app.settings
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val items = MenuItems.ordered(settings.menuOrderOf(floating))
    val zoom = items.first { it.id == "zoom" }
    val zoomHidden = zoom.id in settings.menuHiddenOf(floating)
    // Zoom always sits above the tiles. In the floating list it has a place among the rest, so there it's a tile that moves.
    fun apart(id: String) = !floating && id == zoom.id
    val shown = items.filter { it.id !in settings.menuHiddenOf(floating) && !apart(it.id) }
    val hidden = items.filter { it.id in settings.menuHiddenOf(floating) && it.id != zoom.id }
    val grid = remember { SlotGridState() }
    val dragging = grid.held
    // The finger on screen, for the hide strip below the grid.
    var rootPointer by remember { mutableStateOf(Offset.Zero) }
    val gridAt = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }

    fun setHidden(id: String, hide: Boolean) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val h = settings.menuHiddenOf(floating)
        settings.setMenuHidden(floating, if (hide) h + id else h - id)
    }

    var hideZone by remember { mutableStateOf(Rect.Zero) }
    val overHide = dragging != null && hideZone.contains(rootPointer)

    fun visibleOrder() = MenuItems.ordered(settings.menuOrderOf(floating)).map { it.id }.filter { it !in settings.menuHiddenOf(floating) && !apart(it) }

    @Composable
    fun Zoom() {
        val label = settings.menuLabelsOf(floating)[zoom.id] ?: zoom.label
        Box(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)) {
            ZoomRow(
                MenuEntry(zoom, zoom.icon, label, false) {}, tab,
                Modifier.graphicsLayer { alpha = if (zoomHidden) 0.55f else 1f }
                    .background(cs.surfaceContainerHigh, RoundedCornerShape(28.dp)).padding(vertical = 2.dp),
                onRename = { app.ui.launch { rename(app, zoom, label, floating) } },
            )
            EditBadge(zoomHidden, "${if (zoomHidden) "Show" else "Hide"} zoom", Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-6).dp)) { setHidden(zoom.id, !zoomHidden) }
        }
    }

    val side = LocalSidePanel.current
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.55f).dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = (maxWidth.value / 88).toInt().coerceIn(4, 6)
        val w = with(androidx.compose.ui.platform.LocalDensity.current) { (constraints.maxWidth / cols).toDp() }
        // Reset and Done stay in view below the part that scrolls.
        Column(Modifier.fillMaxWidth().then(if (side) Modifier.fillMaxHeight() else Modifier.heightIn(max = maxHeight))) {
            Column(Modifier.weight(1f, fill = side).fillMaxWidth().verticalScroll(rememberScrollState(), enabled = dragging == null)) {
                androidx.compose.animation.AnimatedVisibility(!floating && !zoomHidden) { Zoom() }
                Text(
                    "Drag to move, tap a name to rename",
                    Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
                SlotGrid(
                    state = grid,
                    ids = shown.map { it.id },
                    cols = cols,
                    modifier = Modifier.fillMaxWidth().testTag("menuEditGrid").onGloballyPositioned { gridAt[0] = it },
                    onLift = { _, _ -> haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onFinger = { p -> rootPointer = gridAt[0]?.takeIf { it.isAttached }?.localToRoot(p) ?: rootPointer },
                    onMove = { from, to ->
                        // Saved as it moves, so what you see is the order you get.
                        val visible = visibleOrder().toMutableList()
                        if (from in visible.indices && to in visible.indices) {
                            visible.add(to, visible.removeAt(from))
                            settings.setMenuOrder(floating, visible + MenuItems.ordered(settings.menuOrderOf(floating)).map { it.id }.filter { it !in visible })
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDrop = { id ->
                        if (hideZone.contains(rootPointer)) { setHidden(id, true); false } else true
                    },
                ) { id ->
                    val d = shown.firstOrNull { it.id == id } ?: return@SlotGrid
                    val label = settings.menuLabelsOf(floating)[d.id] ?: d.label
                    val lifted = dragging == d.id
                    val scale by animateFloatAsState(if (lifted) 1.12f else 1f, tween(160), label = "s")
                    Box(Modifier.width(w).graphicsLayer { scaleX = scale; scaleY = scale }, contentAlignment = Alignment.Center) {
                        EditTile(d, label, hiddenItem = false, lifted = lifted, onBadge = { setHidden(d.id, true) }) {
                            app.ui.launch { rename(app, d, label, floating) }
                        }
                    }
                }
                // While a tile is held, a strip to drop it on to hide it.
                androidx.compose.animation.AnimatedVisibility(dragging != null) {
                    val bg by androidx.compose.animation.animateColorAsState(
                        if (overHide) cs.errorContainer else cs.surfaceContainerHighest, label = "hideBg",
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)
                            .onGloballyPositioned { hideZone = it.boundsInRoot() }
                            .background(bg, RoundedCornerShape(20.dp))
                            .border(1.5.dp, if (overHide) cs.error else cs.outlineVariant, RoundedCornerShape(20.dp))
                            .padding(vertical = 14.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.RemoveCircle, null, tint = if (overHide) cs.error else cs.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text("Drop here to hide", color = if (overHide) cs.onErrorContainer else cs.onSurfaceVariant)
                    }
                }
                if (hidden.isNotEmpty() || zoomHidden) {
                    Text(
                        "Hidden", Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.titleSmall, color = cs.onSurfaceVariant,
                    )
                    if (zoomHidden) Zoom()
                    FlowRow(Modifier.fillMaxWidth()) {
                        hidden.forEach { d ->
                            val label = settings.menuLabelsOf(floating)[d.id] ?: d.label
                            Box(Modifier.width(w), contentAlignment = Alignment.Center) {
                                EditTile(d, label, hiddenItem = true, lifted = false, onBadge = { setHidden(d.id, false) }) {
                                    app.ui.launch { rename(app, d, label, floating) }
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    settings.setMenuOrder(floating, emptyList())
                    settings.setMenuHidden(floating, com.zr.securify.data.MenuHiding.OFF)
                    settings.setMenuLabels(floating, emptyMap())
                }) { Text("Reset") }
                Spacer(Modifier.weight(1f))
                Button(onClick = onDone) {
                    Icon(Icons.Rounded.Check, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Done")
                }
            }
        }
    }
}

/** Minus to hide an item, plus to bring it back. */
@Composable
private fun EditBadge(hiddenItem: Boolean, name: String, modifier: Modifier, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(modifier.clip(CircleShape).background(cs.surface).clickable(onClick = onTap)) {
        Icon(
            if (hiddenItem) Icons.Rounded.AddCircle else Icons.Rounded.RemoveCircle, name,
            Modifier.size(22.dp), tint = if (hiddenItem) cs.primary else cs.error,
        )
    }
}

@Composable
private fun EditTile(d: MenuDef, label: String, hiddenItem: Boolean, lifted: Boolean, onBadge: () -> Unit, onRename: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (lifted) cs.primaryContainer else cs.surfaceContainerHighest, label = "bg")
    Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(60.dp, 56.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .then(if (lifted) Modifier.shadow(8.dp, RoundedCornerShape(16.dp)) else Modifier)
                    .size(48.dp)
                    .background(bg, RoundedCornerShape(16.dp))
                    .then(if (lifted) Modifier.border(2.dp, cs.primary, RoundedCornerShape(16.dp)) else Modifier),
                contentAlignment = Alignment.Center,
            ) { Icon(d.icon, null, tint = if (hiddenItem) cs.outline else cs.onSurfaceVariant) }
            EditBadge(hiddenItem, if (hiddenItem) "Show" else "Hide", Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-4).dp), onBadge)
        }
        Spacer(Modifier.size(4.dp))
        Text(
            label,
            // The name fades while the tile is held, so it doesn't sit over the names below.
            Modifier.graphicsLayer { alpha = if (lifted) 0f else 1f }.clip(RoundedCornerShape(6.dp)).clickable(onClick = onRename).padding(horizontal = 2.dp),
            textAlign = TextAlign.Center, maxLines = 2,
            style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.Underline),
            color = if (hiddenItem) cs.outline else cs.onSurface,
        )
    }
}

private suspend fun rename(app: AppState, d: MenuDef, current: String, floating: Boolean) {
    val result = app.ui.prompt(
        "Rename", current, icon = d.icon, most = 18, detail = "Default: ${d.label}", no = "Use default", onNo = "",
    ) ?: return
    val name = result.trim()
    val labels = app.settings.menuLabelsOf(floating)
    app.settings.setMenuLabels(floating, if (name.isEmpty() || name == d.label) labels - d.id else labels + (d.id to name))
}
