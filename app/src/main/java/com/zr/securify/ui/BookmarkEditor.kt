package com.zr.securify.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil
import com.zr.securify.data.SiteLink

/** A dialog card in the app's own look: the sheet colour, big round corners and a soft edge. */
@Composable
internal fun DialogCard(width: Dp = 440.dp, content: @Composable ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        Modifier.padding(20.dp).imePadding().widthIn(max = width).fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = App.colors.sheet,
        tonalElevation = 2.dp,
        shadowElevation = 18.dp,
        border = BorderStroke(0.5.dp, cs.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(Modifier.padding(vertical = 18.dp).animateContentSize(spring(stiffness = 700f)), content = content)
    }
}

/** The top of a dialog card: a round badge, a title and a line under it. */
@Composable
internal fun DialogHeader(title: String, subtitle: String?, icon: ImageVector? = null, danger: Boolean = false, lead: (@Composable () -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead == null && icon != null && !danger) SettingIcon(icon, on = true, size = 44.dp)
        else if (lead != null || icon != null) Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(if (danger) cs.errorContainer else cs.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { if (lead != null) lead() else if (icon != null) Icon(icon, null, Modifier.size(23.dp), tint = cs.onErrorContainer) }
        if (lead != null || icon != null) Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * A dialog that asks one thing: its picture, the question, what to fill in and two buttons.
 * Every question in the app uses this, so they all look alike and always have a picture.
 */
@Composable
internal fun AskCard(
    icon: ImageVector, title: String, detail: String? = null,
    yes: String, onYes: () -> Unit, no: String = "Cancel", onNo: () -> Unit,
    enabled: Boolean = true, danger: Boolean = false,
    lead: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    DialogCard {
        DialogHeader(title, detail, icon, danger, lead)
        if (content != null) Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp),
            content = content,
        )
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onNo) { Text(no) }
            Button(
                onYes, enabled = enabled,
                colors = if (danger) androidx.compose.material3.ButtonDefaults.buttonColors(cs.error, cs.onError) else androidx.compose.material3.ButtonDefaults.buttonColors(),
            ) { Text(yes) }
        }
    }
}

/**
 * Every bookmark folder as a tree you can open and close. Tap a folder to
 * pick it. The last line makes a new folder inside the picked one.
 */
@Composable
internal fun FolderTree(selected: String, onSelect: (String) -> Unit, exclude: String? = null, maxHeight: Dp = 280.dp) {
    val app = LocalApp.current
    val lib = app.library
    val cs = MaterialTheme.colorScheme
    val open = remember { mutableStateMapOf<String, Boolean>().apply { lib.pathTo(selected).forEach { put(it.id, true) }; put("", true) } }
    var naming by remember { mutableStateOf(false) }

    @Composable
    fun Line(id: String, name: String, depth: Int, count: Int, hasKids: Boolean) {
        val on = id == selected
        val bg by animateColorAsState(if (on) cs.primary.copy(alpha = 0.14f) else Color.Transparent, tween(180), label = "pick")
        val turn by animateFloatAsState(if (open[id] == true) 90f else 0f, spring(stiffness = 600f), label = "chev")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(14.dp)).background(bg)
                .clickable { onSelect(id); if (hasKids) open[id] = true }
                .heightIn(min = 46.dp).padding(start = (4 + depth * 18).dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).then(if (hasKids) Modifier.clickable { open[id] = open[id] != true } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (hasKids) Icon(Icons.Rounded.ChevronRight, if (open[id] == true) "Close folder" else "Open folder", Modifier.size(20.dp).rotate(turn), tint = cs.onSurfaceVariant)
            }
            Icon(
                when {
                    id.isEmpty() -> Icons.Rounded.Bookmarks
                    on -> Icons.Rounded.FolderOpen
                    else -> Icons.Rounded.Folder
                },
                null, Modifier.size(22.dp), tint = if (on) cs.primary else cs.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge, fontWeight = if (on) FontWeight.SemiBold else null,
                color = if (on) cs.primary else cs.onSurface,
            )
            Text("$count", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            AnimatedVisibility(on, enter = fadeIn(), exit = fadeOut()) {
                Icon(Icons.Rounded.CheckCircle, null, Modifier.padding(start = 10.dp).size(20.dp), tint = cs.primary)
            }
        }
    }

    @Composable
    fun Branch(parent: String, depth: Int) {
        for (f in lib.foldersIn(parent)) {
            if (exclude != null && lib.isInside(f.id, exclude)) continue
            val kids = lib.foldersIn(f.id).any { exclude == null || !lib.isInside(it.id, exclude) }
            Line(f.id, f.name, depth, lib.countIn(f.id), kids)
            AnimatedVisibility(
                kids && open[f.id] == true,
                enter = expandVertically(spring(stiffness = 700f)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = 700f)) + fadeOut(),
            ) { Column { Branch(f.id, depth + 1) } }
        }
    }

    Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).verticalScroll(rememberScrollState())) {
        Line("", "Bookmarks", 0, lib.bookmarksIn("").size, lib.foldersIn("").isNotEmpty())
        AnimatedVisibility(open[""] == true, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column { Branch("", 1) }
        }
        AnimatedVisibility(!naming, enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(14.dp))
                    .clickable { naming = true }.heightIn(min = 46.dp).padding(start = 36.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.CreateNewFolder, null, Modifier.size(22.dp), tint = cs.primary)
                Spacer(Modifier.width(12.dp))
                val inside = lib.folder(selected)?.name
                Text(if (inside == null) "New folder" else "New folder in $inside", color = cs.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        AnimatedVisibility(naming, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            var text by remember { mutableStateOf("") }
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.focusWhenReady() }
            fun make() {
                if (text.isBlank()) return
                val f = lib.addFolder(text, selected)
                open[selected] = true
                onSelect(f.id)
                text = ""
                naming = false
            }
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    text, { if (it.length <= 40) text = it },
                    Modifier.weight(1f).focusRequester(focus),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("Folder name") },
                    leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { make() }),
                )
                IconButton({ make() }, enabled = text.isNotBlank(), tip = "Create folder") { Icon(Icons.Rounded.Check, "Create folder", tint = cs.primary) }
            }
        }
    }
}

/** Lets the person pick a folder. Returns the folder id, "" for the top, or null when cancelled. */
internal suspend fun pickFolder(app: AppState, exclude: String?, current: String = "", title: String = "Move to"): String? =
    app.ui.sheet<String>(area = com.zr.securify.data.ThemeArea.LIBRARY) {
        var picked by remember { mutableStateOf(current) }
        Panel(
            Icons.AutoMirrored.Rounded.DriveFileMove, title, scroll = false,
            footer = { Button({ close(picked) }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) { Text("Move here") } },
        ) { FolderTree(picked, { picked = it }, exclude, maxHeight = Dp.Infinity) }
    }

/**
 * Edits a bookmark in one place: its name, address and folder. Delete is
 * here too, with Undo afterwards.
 */
suspend fun AppState.editBookmark(link: SiteLink) {
    val lib = library
    val appUi = ui
    data class Result(val title: String, val url: String, val folder: String, val delete: Boolean = false, val iconOnly: Boolean = false)
    val r = appUi.dialog<Result> {
        var name by remember { mutableStateOf(link.title) }
        var address by remember { mutableStateOf(link.url) }
        var folder by remember { mutableStateOf(link.folder.takeIf { it.isEmpty() || lib.folder(it) != null } ?: "") }
        var choosing by remember { mutableStateOf(false) }
        var iconOnly by remember { mutableStateOf(link.iconOnly) }
        val cs = MaterialTheme.colorScheme
        val fixed = address.trim().let { if (it.isEmpty() || it.contains("://")) it else "https://$it" }
        val clash = fixed != link.url && lib.isBookmarked(fixed)
        DialogCard {
            DialogHeader("Edit bookmark", UrlUtil.host(link.url).ifEmpty { link.url }, lead = { SiteIcon(link.url, 26.dp, title = link.title) })
            Spacer(Modifier.size(10.dp))
            // Only this part scrolls when the keyboard leaves little room, so the buttons always show whole.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Spacer(Modifier.size(6.dp))
                Column(Modifier.padding(horizontal = 20.dp)) {
                    OutlinedTextField(
                        name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name") },
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    )
                    Spacer(Modifier.size(10.dp))
                    OutlinedTextField(
                        address, { address = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Address") },
                        shape = RoundedCornerShape(16.dp), isError = clash || fixed.isEmpty(),
                        supportingText = if (clash) ({ Text("Already bookmarked") }) else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    )
                    Spacer(Modifier.size(12.dp))
                    Text("Folder", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                }
                Spacer(Modifier.size(6.dp))
                // The folder it's in, as one line that opens into the whole tree.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(16.dp))
                        .background(cs.surfaceContainerHigh).clickable { choosing = !choosing }
                        .heightIn(min = 52.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (folder.isEmpty()) Icons.Rounded.Bookmarks else Icons.Rounded.Folder, null, Modifier.size(22.dp), tint = cs.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        (listOf("Bookmarks") + lib.pathTo(folder).map { it.name }).joinToString("  ›  "),
                        Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val turn by animateFloatAsState(if (choosing) 90f else 0f, spring(stiffness = 600f), label = "open")
                    Icon(Icons.Rounded.ChevronRight, if (choosing) "Hide folders" else "Change folder", Modifier.rotate(turn), tint = cs.onSurfaceVariant)
                }
                AnimatedVisibility(choosing, enter = expandVertically(spring(stiffness = 700f)) + fadeIn(), exit = shrinkVertically(spring(stiffness = 700f)) + fadeOut()) {
                    Column(Modifier.padding(top = 6.dp)) { FolderTree(folder, { folder = it }, maxHeight = 260.dp) }
                }
                // On the bookmark bar: its icon alone saves room for more bookmarks.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp).clip(RoundedCornerShape(16.dp))
                        .clickable { iconOnly = !iconOnly }.heightIn(min = 52.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Icon only on the bookmark bar", style = MaterialTheme.typography.bodyLarge)
                    }
                    AppSwitch(iconOnly) { iconOnly = it }
                }
            }
            Spacer(Modifier.size(10.dp))
            // On a narrow screen Delete and Home become plain icons, so Save keeps its room.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                val narrow = maxWidth < 380.dp
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val addHome = {
                        if (!lib.shortcuts.any { it.url == link.url }) lib.addShortcut(name.ifBlank { link.url }, link.url)
                        appUi.toast("Added to your home screen")
                    }
                    if (narrow) {
                        IconButton({ close(Result(name, fixed, folder, delete = true)) }, tip = "Delete") {
                            Icon(Icons.Outlined.DeleteOutline, "Delete", tint = cs.error)
                        }
                        IconButton({ addHome() }, tip = "Add to home screen") {
                            Icon(Icons.Rounded.Home, "Add to home screen", tint = cs.primary)
                        }
                    } else {
                        TextButton({ close(Result(name, fixed, folder, delete = true)) }) {
                            Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp), tint = cs.error)
                            Spacer(Modifier.width(6.dp))
                            Text("Delete", color = cs.error)
                        }
                        TextButton({ addHome() }) {
                            Icon(Icons.Rounded.Home, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Home")
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton({ close(null) }) { Text("Cancel", maxLines = 1, softWrap = false) }
                    Spacer(Modifier.width(6.dp))
                    Button({ close(Result(name, fixed, folder, iconOnly = iconOnly)) }, enabled = fixed.isNotEmpty() && !clash) { Text("Save", maxLines = 1, softWrap = false) }
                }
            }
        }
    } ?: return
    if (r.delete) {
        val index = lib.bookmarks.indexOfFirst { it.url == link.url }
        val now = lib.bookmarks.getOrNull(index) ?: return
        lib.removeBookmark(now)
        ui.snack("Deleted ${now.title.ifBlank { "bookmark" }}", "Undo") { lib.restoreBookmark(index, now) }
        return
    }
    lib.updateBookmark(link, r.title, r.url)
    lib.bookmarks.firstOrNull { it.url == r.url }?.let { lib.moveBookmark(it, r.folder) }
    lib.setIconOnly(r.url, r.iconOnly)
    settings.update { lastBookmarkFolder = r.folder }
}

/** Puts a bookmark (or any page) on the home screen as a shortcut. */
fun AppState.addToHome(link: SiteLink) {
    if (library.shortcuts.any { it.url == link.url }) {
        ui.toast("Already on your home screen")
        return
    }
    library.addShortcut(link.title.ifBlank { UrlUtil.host(link.url) }, link.url)
    ui.notify("Added to your home screen", Icons.Rounded.Home, tone = NoticeTone.GOOD)
}
