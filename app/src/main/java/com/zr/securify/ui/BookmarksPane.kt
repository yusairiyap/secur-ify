package com.zr.securify.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.zr.securify.core.App
import com.zr.securify.data.BookmarkFile
import com.zr.securify.data.BookmarkFolder
import com.zr.securify.data.SiteLink
import kotlinx.coroutines.launch

/** One entry in a bookmarks folder: a folder or a bookmark. */
private sealed class Entry(val key: String) {
    class Dir(val folder: BookmarkFolder) : Entry("d:" + folder.id)
    class Mark(val link: SiteLink) : Entry("m:" + link.url)
}

/** The bookmarks page's own actions: new folder, import and export. */
@Composable
fun BookmarkActions(folder: String) {
    val app = LocalApp.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(Icons.Rounded.MoreVert, "More") }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("New folder") }, { open = false; app.ui.launch { newFolder(app, folder) } },
                leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) })
            DropdownMenuItem({ Text("Import bookmarks") }, { open = false; app.ui.launch { importBookmarks(app) } })
            DropdownMenuItem({ Text("Export bookmarks") }, { open = false; app.ui.launch { exportBookmarks(app) } })
        }
    }
}

internal suspend fun askName(app: AppState, title: String, current: String, action: String): String? =
    app.ui.dialog<String> {
        var text by remember { mutableStateOf(current) }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.focusWhenReady() }
        AlertDialog(
            onDismissRequest = { close(null) },
            icon = { Icon(Icons.Rounded.Folder, null) },
            title = { Text(title) },
            text = {
                OutlinedTextField(
                    text, { if (it.length <= 40) text = it },
                    Modifier.fillMaxWidth().focusRequester(focus),
                    singleLine = true,
                    placeholder = { Text("Folder name") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) close(text) }),
                )
            },
            dismissButton = { TextButton({ close(null) }) { Text("Cancel") } },
            confirmButton = { Button({ close(text) }, enabled = text.isNotBlank()) { Text(action) } },
        )
    }?.trim()?.takeIf { it.isNotEmpty() }

private suspend fun newFolder(app: AppState, parent: String) {
    val name = askName(app, "New folder", "", "Create") ?: return
    app.library.addFolder(name, parent)
}

private suspend fun importBookmarks(app: AppState) {
    val text = app.docFiles.openText("text/html", "text/plain", "application/octet-stream") ?: return
    val tree = BookmarkFile.read(text)
    val found = BookmarkFile.count(tree)
    if (found == 0) {
        app.ui.toast("No bookmarks found in that file")
        return
    }
    val added = app.library.importBookmarks(tree)
    app.ui.toast(
        when {
            added == 0 -> "You already have all $found of those bookmarks"
            added == found -> "Added $added ${if (added == 1) "bookmark" else "bookmarks"}"
            else -> "Added $added of $found bookmarks. The rest were already saved"
        },
    )
}

private suspend fun exportBookmarks(app: AppState) {
    val tree = app.library.bookmarkTree()
    val n = BookmarkFile.count(tree)
    if (n == 0) {
        app.ui.toast("No bookmarks to export yet")
        return
    }
    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    if (app.docFiles.save("secur-ify bookmarks $day.html", BookmarkFile.write(tree))) {
        app.ui.toast("Saved $n ${if (n == 1) "bookmark" else "bookmarks"}. Any browser can import this file")
    }
}

/** Lets the person pick a folder to move [what] into. Returns the folder id, "" for the top. */
internal suspend fun pickFolder(app: AppState, exclude: String?): String? = app.ui.dialog<String> {
    val lib = app.library
    @Composable
    fun Line(id: String, name: String, depth: Int) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { close(id) }
                .padding(start = (12 + depth * 18).dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (id.isEmpty()) Icons.Rounded.Bookmarks else Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    AlertDialog(
        onDismissRequest = { close(null) },
        title = { Text("Move to") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Line("", "Bookmarks", 0)
                fun walk(parent: String, depth: Int): List<Pair<BookmarkFolder, Int>> =
                    lib.foldersIn(parent).filter { exclude == null || !lib.isInside(it.id, exclude) }
                        .flatMap { listOf(it to depth) + walk(it.id, depth + 1) }
                for ((f, d) in walk("", 1)) Line(f.id, f.name, d)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton({ close(null) }) { Text("Cancel") } },
    )
}

/**
 * Bookmarks with folders. Tap a folder to open it. Hold anything to drag it:
 * drop it in a new place to reorder, on a folder to move it in, or on the
 * strip at the top to move it out of the folder you're in.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OverlayScope.BookmarksPane(
    folder: String,
    onFolder: (String) -> Unit,
    grid: Boolean,
    query: String,
) {
    val app = LocalApp.current
    val lib = app.library
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val searching = query.isNotBlank()
    val entries: List<Entry> = if (searching) {
        lib.bookmarks.filter { it.title.contains(query, true) || it.url.contains(query, true) }.map { Entry.Mark(it) }
    } else {
        lib.foldersIn(folder).map { Entry.Dir(it) } + lib.bookmarksIn(folder).map { Entry.Mark(it) }
    }

    // Each item's resting place, in the list's own coordinates, so a sheet that
    // grows or slides can't put the finger and the tiles out of step.
    val bounds = remember(folder) { mutableStateMapOf<String, Rect>() }
    val reorder = remember(folder) { Reorder() }
    val area = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var over by remember { mutableStateOf<String?>(null) }
    var upZone by remember { mutableStateOf(Rect.Zero) }
    var rootPointer by remember { mutableStateOf(Offset.Zero) }
    // While something is held, the folders here also show as a strip of drop spots,
    // so a bookmark can go into a folder that's scrolled out of view.
    val chips = remember(folder) { mutableStateMapOf<String, Rect>() }
    val dragging = reorder.dragging
    val overUp = dragging != null && folder.isNotEmpty() && upZone.contains(rootPointer)

    fun entryOf(key: String) = entries.firstOrNull { it.key == key }

    /** False when [key] is a folder and [dirKey] sits inside it (or is it). */
    fun canGoInto(key: String, dirKey: String): Boolean {
        val held = entryOf(key) as? Entry.Dir ?: return true
        val id = dirKey.removePrefix("d:")
        return id != held.folder.id && !lib.isInside(id, held.folder.id)
    }

    /** Where [key] is drawn right now: its resting place moved aside by the gap. */
    fun shown(key: String): Rect? = bounds[key]?.translate(reorder.shift(key))

    fun lift(at: Offset) {
        if (searching) return
        chips.clear()
        val key = entries.firstOrNull { bounds[it.key]?.contains(at) == true }?.key ?: return
        val dir = key.startsWith("d:")
        // Folders and bookmarks each keep their own order, so only the same kind make room.
        val order = entries.map { it.key }.filter { it.startsWith("d:") == dir && bounds[it] != null }
        if (reorder.start(order, bounds, key, at)) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            rootPointer = area[0]?.takeIf { it.isAttached }?.localToRoot(at) ?: Offset.Zero
        }
    }

    fun follow(at: Offset) {
        val d = reorder.dragging ?: return
        rootPointer = area[0]?.takeIf { it.isAttached }?.localToRoot(at) ?: rootPointer
        val chip = chips.entries.firstOrNull { (k, r) -> k != d && r.contains(rootPointer) && canGoInto(d, k) }?.key
        // Over the middle of another folder: drop into it, and leave the gap where it is.
        val target = chip ?: entries.firstOrNull { e ->
            e is Entry.Dir && e.key != d && shown(e.key)?.let { r ->
                Rect(r.left + r.width * 0.18f, r.top + r.height * 0.18f, r.right - r.width * 0.18f, r.bottom - r.height * 0.18f).contains(at)
            } == true && (entryOf(d) !is Entry.Dir || !lib.isInside((e as Entry.Dir).folder.id, (entryOf(d) as Entry.Dir).folder.id))
        }?.key
        if (target != over) {
            over = target
            if (target != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (target != null) {
            reorder.move(at, Rect(-1e6f, -1e6f, -1e6f + 1f, -1e6f + 1f))
            return
        }
        if (reorder.move(at)) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun moveInto(key: String, dest: String) {
        when (val e = entryOf(key)) {
            is Entry.Mark -> lib.moveBookmark(e.link, dest)
            is Entry.Dir -> lib.moveFolder(e.folder.id, dest)
            null -> return
        }
        val name = if (dest.isEmpty()) "Bookmarks" else lib.folder(dest)?.name ?: "folder"
        app.ui.toast("Moved to $name")
    }

    fun drop() {
        val d = reorder.dragging ?: return
        val into = over
        over = null
        when {
            into != null -> {
                reorder.cancel()
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                moveInto(d, into.removePrefix("d:"))
            }
            folder.isNotEmpty() && upZone.contains(rootPointer) -> {
                reorder.cancel()
                moveInto(d, lib.folder(folder)?.parent ?: "")
            }
            else -> scope.launch {
                reorder.drop { f, t ->
                    val dir = d.startsWith("d:")
                    val sameKind = entries.map { it.key }.filter { it.startsWith("d:") == dir && bounds[it] != null }.toMutableList()
                    val moved = sameKind.removeAt(f)
                    sameKind.add(t.coerceIn(0, sameKind.size), moved)
                    // Put the new order back among the ones that weren't on screen.
                    val all = entries.map { it.key }.toMutableList()
                    val slots = all.indices.filter { all[it] in sameKind }
                    slots.forEachIndexed { k, i -> all[i] = sameKind[k] }
                    lib.reorderIn(folder, all.map { it.substringAfter(':') })
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (!searching && folder.isNotEmpty()) FolderPath(folder, onFolder, dragging != null, overUp) { upZone = it }
        if (entries.isEmpty()) {
            EmptyFolder(searching, folder.isNotEmpty())
            return@Column
        }
        Box(
            Modifier.fillMaxSize()
                .onGloballyPositioned { area[0] = it }
                .pointerInput(folder, searching) {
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
            val pinch = rememberPinchGrid("bookmarks", !grid, 160.dp, onList = { l -> app.settings.update { libraryGrid = !l } })
            LazyVerticalGrid(
                pinch.cells(160.dp),
                Modifier.fillMaxSize().pinchGrid(pinch),
                userScrollEnabled = dragging == null && !pinch.pinching,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 2.dp),
            ) {
                items(entries, key = { it.key }) { e ->
                    val lifted = reorder.isLifted(e.key)
                    val shift by rememberShift(reorder, e.key)
                    val scale by animateFloatAsState(
                        when {
                            lifted && !reorder.landing -> 1.06f
                            over == e.key -> 1.05f
                            else -> 1f
                        },
                        tween(160), label = "s",
                    )
                    DisposableEffect(e.key) { onDispose { if (!reorder.busy) bounds.remove(e.key) } }
                    Box(
                        Modifier
                            .then(if (dragging == null) Modifier.animateItem() else Modifier)
                            .zIndex(if (lifted) 5f else 0f)
                            .onGloballyPositioned { c ->
                                val a = area[0]
                                if (!reorder.busy && a != null && a.isAttached) bounds[e.key] = a.localBoundingBoxOf(c, clipBounds = false)
                            }
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                alpha = if (lifted && over != null) 0.7f else 1f
                                val t = if (lifted) reorder.liftedOffset() else if (reorder.busy) shift else Offset.Zero
                                translationX = t.x
                                translationY = t.y
                            },
                    ) {
                        when (e) {
                            is Entry.Dir -> FolderTile(e.folder, grid, highlight = over == e.key, onOpen = { onFolder(e.folder.id) })
                            is Entry.Mark -> {
                                val link = e.link
                                val open = { close(link.url) }
                                val newTab = { close(); app.model.newTab(url = link.url); Unit }
                                val remove = {
                                    val i = lib.bookmarks.indexOf(link)
                                    lib.removeBookmark(link)
                                    app.ui.snack("Removed ${link.title}", "Undo") { lib.restoreBookmark(i, link) }
                                }
                                val move = { app.ui.launch { pickFolder(app, null)?.let { lib.moveBookmark(link, it) } }; Unit }
                                if (grid) PageCard(link, false, open, newTab, remove, onMove = move, holdOpensTab = false)
                                else PageRow(link, false, open, newTab, remove, onMove = move, holdOpensTab = false)
                            }
                        }
                    }
                }
            }
            val dropDirs = entries.filterIsInstance<Entry.Dir>().filter { dragging != null && it.key != dragging && canGoInto(dragging, it.key) }
            androidx.compose.animation.AnimatedVisibility(
                dragging != null && dropDirs.isNotEmpty(),
                Modifier.align(Alignment.BottomCenter),
                enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
            ) {
                Column(
                    Modifier.fillMaxWidth().background(cs.surfaceContainerHigh, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
                ) {
                    Text("Drop on a folder to move it in", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (dDir in dropDirs) {
                            val hot = over == dDir.key
                            Row(
                                Modifier
                                    .onGloballyPositioned { chips[dDir.key] = it.boundsInRoot() }
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (hot) cs.primaryContainer else cs.surfaceContainerHighest)
                                    .border(1.5.dp, if (hot) cs.primary else Color.Transparent, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Folder, null, Modifier.size(18.dp), tint = if (hot) cs.onPrimaryContainer else cs.primary)
                                Spacer(Modifier.width(8.dp))
                                Text((dDir as Entry.Dir).folder.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The way back up, which also takes a drop to move something out of this folder. */
@Composable
private fun FolderPath(folder: String, onFolder: (String) -> Unit, dragging: Boolean, overUp: Boolean, onZone: (Rect) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val path = app.library.pathTo(folder)
    val parent = path.dropLast(1).lastOrNull()
    val bg by animateColorAsState(
        when {
            overUp -> cs.primaryContainer
            dragging -> cs.surfaceContainerHighest
            else -> Color.Transparent
        },
        label = "up",
    )
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)
            .onGloballyPositioned { onZone(it.boundsInRoot()) }
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .then(if (dragging) Modifier.border(1.5.dp, if (overUp) cs.primary else cs.outlineVariant, RoundedCornerShape(16.dp)) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton({ onFolder(parent?.id ?: "") }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Up one folder") }
        if (dragging) {
            Text(
                "Drop here to move out to ${parent?.name ?: "Bookmarks"}",
                style = MaterialTheme.typography.labelLarge,
                color = if (overUp) cs.onPrimaryContainer else cs.onSurfaceVariant,
            )
        } else Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            Crumb("Bookmarks") { onFolder("") }
            for (f in path) {
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = cs.outline)
                Crumb(f.name, current = f.id == folder) { onFolder(f.id) }
            }
            Spacer(Modifier.width(8.dp))
        }
    }
}

@Composable
private fun Crumb(text: String, current: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Text(
        text,
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = !current, onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelLarge,
        color = if (current) cs.onSurface else cs.primary,
        maxLines = 1,
    )
}

@Composable
private fun EmptyFolder(searching: Boolean, inFolder: Boolean) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(top = 64.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(if (inFolder) Icons.Outlined.Folder else Icons.Rounded.Bookmarks, null, Modifier.size(56.dp), tint = cs.outline)
        Spacer(Modifier.height(12.dp))
        Text(
            when {
                searching -> "Nothing matches"
                inFolder -> "This folder is empty"
                else -> "No bookmarks yet"
            },
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            when {
                searching -> "Try another word"
                inFolder -> "Hold a bookmark and drop it on this folder to move it here"
                else -> "Tap the star in the menu to save a page, or import bookmarks from another browser"
            },
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun FolderMenu(f: BookmarkFolder, icon: @Composable () -> Unit) {
    val app = LocalApp.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { icon() }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("Rename") }, {
                open = false
                app.ui.launch { askName(app, "Rename folder", f.name, "Save")?.let { app.library.renameFolder(f.id, it) } }
            })
            DropdownMenuItem({ Text("Move to") }, {
                open = false
                app.ui.launch { pickFolder(app, f.id)?.let { app.library.moveFolder(f.id, it) } }
            }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, null) })
            DropdownMenuItem({ Text("Delete") }, {
                open = false
                app.ui.launch {
                    val n = app.library.countIn(f.id)
                    val sure = n == 0 || app.ui.confirm(
                        "Delete ${f.name}?",
                        "The $n ${if (n == 1) "bookmark" else "bookmarks"} in it will be deleted too.",
                        yes = "Delete",
                    )
                    if (sure) app.library.deleteFolder(f.id)
                }
            })
        }
    }
}

@Composable
private fun FolderTile(f: BookmarkFolder, grid: Boolean, highlight: Boolean, onOpen: () -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val n = app.library.countIn(f.id)
    val subs = app.library.foldersIn(f.id).size
    val sub = buildList {
        if (subs > 0) add("$subs ${if (subs == 1) "folder" else "folders"}")
        add("$n ${if (n == 1) "bookmark" else "bookmarks"}")
    }.joinToString(" · ")
    val ring = if (highlight) Modifier.border(2.dp, cs.primary, RoundedCornerShape(if (grid) 18.dp else 16.dp)) else Modifier
    if (grid) {
        Surface(color = if (highlight) cs.primaryContainer else cs.surfaceContainerHigh, shape = RoundedCornerShape(18.dp), modifier = ring) {
            Column(Modifier.clickable(onClick = onOpen)) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.25f)
                        .background(Brush.linearGradient(listOf(App.colors.primary.copy(alpha = 0.55f), App.colors.secondary.copy(alpha = 0.35f)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Folder, null, Modifier.size(64.dp), tint = Color.White.copy(alpha = 0.92f))
                    Box(Modifier.align(Alignment.TopEnd)) {
                        FolderMenu(f) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(Color(0x80000000)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.MoreHoriz, "More", Modifier.size(18.dp), tint = Color.White)
                            }
                        }
                    }
                }
                Column(Modifier.padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 10.dp)) {
                    Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                    Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth().then(ring).clip(RoundedCornerShape(16.dp))
                .background(if (highlight) cs.primaryContainer else Color.Transparent)
                .clickable(onClick = onOpen)
                .padding(start = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(cs.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Folder, null, Modifier.size(28.dp), tint = cs.primary) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            FolderMenu(f) { Icon(Icons.Rounded.MoreVert, "More") }
        }
    }
}
