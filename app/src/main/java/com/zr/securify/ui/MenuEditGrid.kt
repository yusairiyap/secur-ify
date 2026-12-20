package com.zr.securify.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.VectorConverter
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/**
 * The menu's own edit mode: hold and drag to move, the minus badge hides an
 * item, the plus badge brings it back, and tapping a name renames it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MenuEditGrid(onDone: () -> Unit) {
    val app = LocalApp.current
    val settings = app.settings
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val items = MenuItems.ordered(settings.menuOrder)
    val shown = items.filter { it.id !in settings.menuHidden }
    val hidden = items.filter { it.id in settings.menuHidden }
    val reorder = remember { LiveReorder() }
    val dragging = reorder.dragging
    // The finger on screen, for the hide strip below the grid.
    var rootPointer by remember { mutableStateOf(Offset.Zero) }
    val gridAt = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun setHidden(id: String, hide: Boolean) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (hide) reorder.coords.remove(id)
        settings.update { menuHidden = if (hide) menuHidden + id else menuHidden - id }
    }

    var hideZone by remember { mutableStateOf(Rect.Zero) }
    val overHide = dragging != null && hideZone.contains(rootPointer)

    fun gridRect(): Rect? = gridAt[0]?.takeIf { it.isAttached }?.boundsInRoot()
    fun visibleOrder() = MenuItems.ordered(settings.menuOrder).map { it.id }.filter { it !in settings.menuHidden }

    fun lift(at: Offset) {
        reorder.container = gridAt[0]
        val order = visibleOrder()
        // The tile under the finger, or failing that the nearest one (all in the grid's coordinates).
        val id = order.firstOrNull { reorder.rectOf(it)?.contains(at) == true }
            ?: order.minByOrNull { reorder.rectOf(it)?.let { b -> (b.center - at).getDistanceSquared() } ?: Float.MAX_VALUE }
            ?: return
        if (reorder.start(id, order, at)) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            rootPointer = gridAt[0]?.takeIf { it.isAttached }?.localToRoot(at) ?: Offset.Zero
        } else com.zr.securify.Diag.drag("menu lift refused for $id")
    }

    fun follow(at: Offset) {
        rootPointer = gridAt[0]?.takeIf { it.isAttached }?.localToRoot(at) ?: rootPointer
        val moved = reorder.move(at, visibleOrder()) { from, to ->
            // Saved as it moves, so what you see is the order you get.
            val visible = visibleOrder().toMutableList()
            visible.add(to, visible.removeAt(from))
            settings.update { menuOrder = visible + MenuItems.ordered(menuOrder).map { it.id }.filter { it in menuHidden } }
        }
        if (moved) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun drop() {
        val id = reorder.dragging ?: return
        if (hideZone.contains(rootPointer)) {
            reorder.cancel()
            setHidden(id, true)
            return
        }
        reorder.record("menu drop", visibleOrder())
        scope.launch { reorder.drop() }
    }

    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.55f).dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = (maxWidth.value / 88).toInt().coerceIn(4, 6)
        // Whole pixels, so cols tiles always fit on one row.
        val w = with(androidx.compose.ui.platform.LocalDensity.current) { (constraints.maxWidth / cols).toDp() }
        Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).verticalScroll(rememberScrollState(), enabled = dragging == null)) {
            Text(
                "Hold and drag to move. Tap a name to rename it.",
                Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
            // The whole grid takes the drag, so the finger is tracked against something
            // that stays still while the tiles move around under it.
            FlowRow(
                Modifier.fillMaxWidth()
                    .testTag("menuEditGrid")
                    .onGloballyPositioned { gridAt[0] = it }
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { lift(it) },
                            onDrag = { change, _ ->
                                if (reorder.busy) {
                                    change.consume()
                                    follow(change.position)
                                }
                            },
                            onDragEnd = { drop() },
                            onDragCancel = { drop() },
                        )
                    },
            ) {
                shown.forEach { d -> androidx.compose.runtime.key(d.id) {
                    val label = settings.menuLabels[d.id] ?: d.label
                    val lifted = reorder.isLifted(d.id)
                    val scale by animateFloatAsState(if (lifted && !reorder.landing) 1.12f else 1f, tween(160), label = "s")
                    Box(
                        Modifier
                            .width(w)
                            .zIndex(if (lifted) 5f else 0f)
                            .onGloballyPositioned { reorder.coords[d.id] = it }
                            .slidePlacement(enabled = !lifted)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                val t = if (lifted) reorder.heldOffset(d.id) else Offset.Zero
                                translationX = t.x
                                translationY = t.y
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        EditTile(d, label, hiddenItem = false, lifted = lifted, onBadge = { setHidden(d.id, true) }) {
                            app.ui.launch { rename(app, d, label) }
                        }
                    }
                } }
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
            if (hidden.isNotEmpty()) {
                Text(
                    "Hidden", Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.titleSmall, color = cs.onSurfaceVariant,
                )
                FlowRow(Modifier.fillMaxWidth()) {
                    hidden.forEach { d ->
                        val label = settings.menuLabels[d.id] ?: d.label
                        Box(Modifier.width(w), contentAlignment = Alignment.Center) {
                            EditTile(d, label, hiddenItem = true, lifted = false, onBadge = { setHidden(d.id, false) }) {
                                app.ui.launch { rename(app, d, label) }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    settings.update {
                        menuOrder = emptyList()
                        menuHidden = emptySet()
                        menuLabels = emptyMap()
                    }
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
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-4).dp).clip(CircleShape).background(cs.surface).clickable(onClick = onBadge),
            ) {
                Icon(
                    if (hiddenItem) Icons.Rounded.AddCircle else Icons.Rounded.RemoveCircle,
                    if (hiddenItem) "Show" else "Hide",
                    Modifier.size(22.dp),
                    tint = if (hiddenItem) cs.primary else cs.error,
                )
            }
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

private suspend fun rename(app: AppState, d: MenuDef, current: String) {
    val result = app.ui.dialog<String> {
        var text by remember { mutableStateOf(current) }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.focusWhenReady() }
        AlertDialog(
            onDismissRequest = { close(null) },
            icon = { Icon(d.icon, null) },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    text, { if (it.length <= 18) text = it },
                    Modifier.fillMaxWidth().focusRequester(focus),
                    singleLine = true,
                    supportingText = { Text("Default: ${d.label}") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { close(text) }),
                )
            },
            dismissButton = { TextButton({ close("") }) { Text("Use default") } },
            confirmButton = { Button({ close(text) }) { Text("Save") } },
        )
    } ?: return
    val name = result.trim()
    app.settings.update {
        menuLabels = if (name.isEmpty() || name == d.label) menuLabels - d.id else menuLabels + (d.id to name)
    }
}
