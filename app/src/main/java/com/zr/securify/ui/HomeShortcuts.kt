package com.zr.securify.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil
import com.zr.securify.data.IconCache
import com.zr.securify.data.SiteLink
import kotlinx.coroutines.launch
import java.io.File

/**
 * A shortcut being held and moved: where the finger is, which shortcut it is
 * over, and the drop spots at the top of the home page.
 */
class ShortcutDrag {
    var link by mutableStateOf<SiteLink?>(null)
    var finger by mutableStateOf(Offset.Zero)
    var start = Offset.Zero
    var over by mutableStateOf<SiteLink?>(null)
    var spot by mutableStateOf<String?>(null)
    val tiles = mutableStateMapOf<SiteLink, Rect>()
    val spots = HashMap<String, Rect>()

    fun update(p: Offset) {
        finger = p
        spot = spots.entries.firstOrNull { it.value.contains(p) }?.key
        over = if (spot != null) null else tiles.entries.firstOrNull { it.key != link && it.value.contains(p) }?.key
    }
}

/** A shortcut's picture: the site's own icon, its letter, or a photo. */
@Composable
fun ShortcutIcon(link: SiteLink, size: Dp = 30.dp) {
    val app = LocalApp.current
    val icon = link.icon
    if (icon != null && icon != "letter") {
        val px = with(androidx.compose.ui.platform.LocalDensity.current) { (size * 3).roundToPx() }
        val img = rememberFileImage(icon, px)
        if (img != null) {
            Image(img, null, Modifier.size(size).clip(RoundedCornerShape(size * 0.25f)), contentScale = ContentScale.Crop)
            return
        }
    }
    SiteIcon(link.url, size, title = link.title, lookUp = icon != "letter" && app.settings.siteIcons)
}

/**
 * The shortcuts widget. Hold an icon to drag it: drop it on another icon to
 * swap places, or on Edit or Remove at the top. Hold without moving for options.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShortcutsGrid(tab: BrowserTab, onBg: Color, shadow: Boolean, editing: Boolean, drag: ShortcutDrag) {
    val app = LocalApp.current
    val haptic = LocalHapticFeedback.current
    val links = app.library.shortcuts
    Box(Modifier.verticalScroll(rememberScrollState(), enabled = !editing && drag.link == null)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (link in links) androidx.compose.runtime.key(link.url) {
                val lifted = drag.link == link
                val at = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
                fun screen(p: Offset) = at[0]?.takeIf { it.isAttached }?.localToRoot(p) ?: p
                ShortcutTile(
                    onBg, shadow, link.title, { ShortcutIcon(link) },
                    highlight = drag.over == link,
                    modifier = Modifier
                        .alpha(if (lifted) 0.2f else 1f)
                        .onGloballyPositioned { drag.tiles[link] = it.boundsInRoot() }
                        .animatePlacement()
                        .onGloballyPositioned { at[0] = it }
                        .then(
                            if (editing) Modifier else Modifier.pointerInput(link) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { p ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        drag.start = screen(p)
                                        drag.link = link
                                        drag.update(drag.start)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        drag.update(screen(change.position))
                                    },
                                    onDragEnd = {
                                        val moved = (drag.finger - drag.start).getDistance()
                                        val target = drag.over
                                        val spot = drag.spot
                                        drag.link = null
                                        drag.over = null
                                        drag.spot = null
                                        when {
                                            spot == "edit" -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); app.editShortcut(link) }
                                            spot == "remove" -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); app.removeShortcutWithUndo(link) }
                                            target != null -> { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); app.library.moveShortcut(link, target) }
                                            moved < 14f * density -> app.showShortcutOptions(link)
                                        }
                                    },
                                    onDragCancel = { drag.link = null; drag.over = null; drag.spot = null },
                                )
                            },
                        ),
                    onTap = if (editing) null else ({ app.model.navigate(tab, link.url) }),
                )
            }
            ShortcutTile(
                onBg, shadow, "Add",
                { Icon(Icons.Rounded.Add, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary) },
                onTap = if (editing) null else ({ app.editShortcut(null) }),
            )
        }
    }
}

@Composable
fun ShortcutTile(
    onBg: Color,
    shadow: Boolean,
    label: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    lifted: Boolean = false,
    onTap: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val dark = App.colors.isDark
    val bg by animateColorAsState(if (highlight) cs.primaryContainer else if (dark) Color(0xFF232733) else Color.White, label = "tileBg")
    Column(
        modifier.width(76.dp).clip(RoundedCornerShape(18.dp))
            .then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(54.dp)
                .shadow(if (lifted) 12.dp else 5.dp, RoundedCornerShape(18.dp))
                .background(bg, RoundedCornerShape(18.dp))
                .then(if (highlight) Modifier.border(2.dp, cs.primary, RoundedCornerShape(18.dp)) else Modifier),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Spacer(Modifier.height(6.dp))
        Text(
            label, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = onBg, fontSize = 12.sp, shadow = if (shadow) Shadow(Color(0x8A000000), blurRadius = 8f) else null),
        )
    }
}

/** Open, edit or remove one shortcut. */
fun AppState.showShortcutOptions(link: SiteLink) = ui.launch {
    ui.sheet<Unit> {
        Column(Modifier.padding(bottom = 8.dp)) {
            androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) { ShortcutIcon(link, 28.dp) }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(link.title, style = MaterialTheme.typography.titleMedium)
                    Text(UrlUtil.host(link.url), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider()
            SheetRow(Icons.Rounded.OpenInNew, "Open in new tab") { close(); model.newTab(url = link.url) }
            SheetRow(Icons.Outlined.Edit, "Edit") { close(); editShortcut(link) }
            SheetRow(Icons.Outlined.DeleteOutline, "Remove") { close(); removeShortcutWithUndo(link) }
        }
    }
}

fun AppState.removeShortcutWithUndo(link: SiteLink) {
    val index = library.shortcuts.indexOf(link)
    library.removeShortcut(link)
    ui.snack("Removed ${link.title}", "Undo") { library.insertShortcut(index, link) }
}

/** Add a shortcut ([link] null) or change its name, address and picture. */
fun AppState.editShortcut(link: SiteLink?) = ui.launch {
    val result = ui.dialog<SiteLink> { ShortcutDialog(link) } ?: return@launch
    if (link == null) {
        library.addShortcut(result.title, result.url)
        if (result.icon != null) library.shortcuts.lastOrNull()?.let { library.editShortcut(it, result.title, result.url, result.icon) }
    } else {
        val old = link.icon
        if (old != null && old != result.icon && old != "letter") runCatching { File(old).delete() }
        library.editShortcut(link, result.title, result.url, result.icon)
    }
}

@Composable
private fun OverlayScope.ShortcutDialog(link: SiteLink?) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(link?.title ?: "") }
    var url by remember { mutableStateOf(link?.url ?: "") }
    var mode by remember { mutableStateOf(when (link?.icon) { null -> "site"; "letter" -> "letter"; else -> "photo" }) }
    var photo by remember { mutableStateOf(if (mode == "photo") link?.icon else null) }
    val clean = url.trim().let { if (it.isEmpty()) "" else if (it.contains("://")) it else "https://$it" }
    val preview = SiteLink(
        name.ifEmpty { UrlUtil.host(clean) }, clean, 0L,
        when (mode) { "letter" -> "letter"; "photo" -> photo; else -> null },
    )
    fun pickPhoto() = scope.launch {
        app.photos.pickAndKeep("shortcut", 256, png = true)?.let { photo = it }
    }
    AlertDialog(
        onDismissRequest = { close() },
        title = { Text(if (link == null) "Add shortcut" else "Edit shortcut") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    if (clean.isEmpty()) Icon(Icons.Rounded.Public, null) else ShortcutIcon(preview, 36.dp)
                }
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    url, { url = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                )
                Spacer(Modifier.height(16.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val options = listOf("site" to "Site icon", "letter" to "Letter", "photo" to "Photo")
                    options.forEachIndexed { i, (key, label) ->
                        SegmentedButton(
                            selected = mode == key,
                            onClick = {
                                mode = key
                                if (key == "photo" && photo == null) pickPhoto()
                            },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                            icon = {},
                        ) { Text(label, maxLines = 1) }
                    }
                }
                if (mode == "site" && clean.isNotEmpty()) {
                    TextButton({ IconCache.refresh(clean) }) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Load the icon again")
                    }
                }
                if (mode == "photo") {
                    TextButton({ pickPhoto() }) {
                        Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (photo == null) "Choose a photo" else "Choose another photo")
                    }
                }
            }
        },
        confirmButton = { Button({ close(preview) }, enabled = clean.isNotEmpty()) { Text("Save") } },
        dismissButton = { TextButton({ close() }) { Text("Cancel") } },
    )
}
