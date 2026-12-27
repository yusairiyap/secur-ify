package com.zr.securify.ui

import com.zr.securify.data.ThemeArea
import android.webkit.MimeTypeMap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
import com.zr.securify.core.Archives
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Zip and RAR files, by name or type. */
internal fun isArchiveName(name: String, mime: String): Boolean {
    val n = name.lowercase()
    return n.endsWith(".zip") || n.endsWith(".rar") || n.endsWith(".cbz") || n.endsWith(".cbr") ||
        mime.contains("zip") || mime.contains("rar")
}

private fun mimeFor(name: String): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

/**
 * Opens a zip or RAR file in a window: folders you can go into and back out
 * of, and files that open in the app picked for their type. Files taken out
 * to open are deleted when the window closes.
 */
/** Where files taken out of an archive wait while they're open. Emptied when you leave the archive. */
internal fun archiveTemp(context: android.content.Context) = File(context.cacheDir, "archive")

/**
 * The inside of a zip or RAR file, shown in the downloads panel: folders you
 * go into and back out of, files that open in the app picked for their type.
 * Files taken out to open are deleted when you leave it.
 */
@Composable
internal fun ArchivePanel(id: String, title: String, path: String, onClose: () -> Unit, modifier: Modifier = Modifier, here: Boolean = true) {
    val app = LocalApp.current
    val root = remember { archiveTemp(app.activity) }
    val temp = remember(id) { File(root, id.hashCode().toUInt().toString(36)) }
    DisposableEffect(id) {
        onDispose { Thread { temp.deleteRecursively() }.start() }
    }
    ArchiveScreen(title, File(path), temp, onClose, modifier, here)
}

private enum class Stage { READING, PROBLEM, LIST }

private class Node(val name: String, val path: String, val dir: Boolean, val size: Long, val locked: Boolean, val count: Int)

@Composable
private fun ArchiveScreen(title: String, file: File, temp: File, close: () -> Unit, modifier: Modifier, here: Boolean) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<Archives.Entry>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var folder by remember { mutableStateOf("") }
    var opening by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            entries = withContext(Dispatchers.IO) { archiveTemp(app.activity).deleteRecursively(); Archives.list(file) }
        } catch (e: Archives.Problem) {
            problem = e.message
        } catch (e: Exception) {
            problem = "This file couldn't be opened."
        }
    }
    // Back goes up a folder first. From the top it's the panel's turn, which goes back to its list.
    val steps = rememberSteps(folder, if (here && folder.isNotEmpty()) folder.substringBeforeLast('/', "") else null) { folder = folder.substringBeforeLast('/', "") }

    fun open(n: Node, choose: Boolean) {
        if (opening != null) return
        opening = n.path
        scope.launch {
            try {
                val safe = n.path.split('/').filter { it.isNotEmpty() && it != ".." && it != "." }.joinToString("/")
                val out = File(temp, safe)
                if (!out.canonicalPath.startsWith(temp.canonicalPath)) throw Archives.Problem("This file's name isn't safe to open")
                withContext(Dispatchers.IO) { if (!out.exists()) Archives.extract(file, n.path, out) }
                app.openLocalFile(out.path, n.name, mimeFor(n.name), choose)
            } catch (e: Archives.Problem) {
                app.ui.notify(e.message ?: "Couldn't open it", tone = NoticeTone.BAD)
            } catch (e: Exception) {
                app.ui.notify("Couldn't open ${n.name}", tone = NoticeTone.BAD)
            } finally {
                opening = null
            }
        }
    }

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ if (folder.isEmpty()) close() else folder = folder.substringBeforeLast('/', "") }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, if (folder.isEmpty()) "Back to downloads" else "Up a folder")
            }
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                entries?.let { list ->
                    Text(
                        "${list.count { !it.dir }} files",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    )
                }
            }
        }
        // Where you are: tap a step to go back to it.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Crumb(title.substringBeforeLast('.'), folder.isEmpty()) { folder = "" }
            val parts = folder.split('/').filter { it.isNotEmpty() }
            parts.forEachIndexed { i, p ->
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                Crumb(p, i == parts.size - 1) { folder = parts.take(i + 1).joinToString("/") }
            }
        }
        val stage = if (problem != null) Stage.PROBLEM else if (entries == null) Stage.READING else Stage.LIST
        AnimatedContent(stage, Modifier.fillMaxWidth(), transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(120)) }, label = "stage") { now -> when (now) {
            Stage.PROBLEM -> Row(Modifier.fillMaxWidth().padding(24.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.FolderZip, null, tint = cs.onSurfaceVariant)
                Spacer(Modifier.width(14.dp))
                Text(problem.orEmpty(), style = MaterialTheme.typography.bodyMedium)
            }
            Stage.READING -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                // Most files are read before this shows, so it doesn't flash by.
                var slow by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { delay(300); slow = true }
                if (slow) CircularProgressIndicator()
            }
            Stage.LIST -> steps.AnimatedContent(
                transitionSpec = { Motion.step(targetState.length > initialState.length, if (targetState.isEmpty()) 0 else targetState.count { it == '/' } + 1) },
            ) { at ->
                val list = entries.orEmpty()
                val nodes = remember(list, at) { childrenOf(list, at) }
                LazyColumn(stepCard(ThemeArea.DOWNLOADS).fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
                    if (nodes.isEmpty()) item {
                        Text("This folder is empty", Modifier.padding(24.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                    items(nodes, key = { it.path }) { n ->
                        NodeRow(n, busy = opening == n.path, onTap = { if (n.dir) folder = n.path else open(n, false) }, onHold = { if (!n.dir) open(n, true) })
                    }
                    item { Spacer(Modifier.navigationBarsPadding()) }
                }
            }
        } }
    }
}

/** What sits directly inside [folder]: folders first, then files, each by name. */
private fun childrenOf(all: List<Archives.Entry>, folder: String): List<Node> {
    val prefix = if (folder.isEmpty()) "" else "$folder/"
    val dirs = LinkedHashMap<String, Int>()
    val files = ArrayList<Node>()
    for (e in all) {
        val p = e.path.trimEnd('/')
        if (!p.startsWith(prefix) || p.length == prefix.length) continue
        val rest = p.substring(prefix.length)
        val slash = rest.indexOf('/')
        if (slash >= 0) {
            val d = rest.substring(0, slash)
            dirs[d] = (dirs[d] ?: 0) + if (e.dir) 0 else 1
        } else if (e.dir) {
            dirs.getOrPut(rest) { 0 }
        } else {
            files += Node(rest, p, false, e.size, e.locked, 0)
        }
    }
    return dirs.map { (d, n) -> Node(d, prefix + d, true, 0, false, n) }.sortedBy { it.name.lowercase() } +
        files.sortedBy { it.name.lowercase() }
}

@Composable
private fun Crumb(text: String, current: Boolean, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Text(
        text,
        Modifier.clip(RoundedCornerShape(10.dp)).combinedClickable(onClick = onTap).padding(horizontal = 8.dp, vertical = 6.dp),
        maxLines = 1,
        style = MaterialTheme.typography.labelLarge,
        color = if (current) cs.primary else cs.onSurfaceVariant,
    )
}

@Composable
private fun NodeRow(n: Node, busy: Boolean, onTap: () -> Unit, onHold: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val spot = remember { MenuSpot() }
    Box(Modifier.fillMaxWidth().rightMenu(spot)) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onTap, onLongClick = onHold).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val (icon, color) = if (n.dir) Icons.Rounded.Folder to App.colors.primary else look(mimeFor(n.name))
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(color.copy(alpha = 0.85f), color.copy(alpha = 0.55f)))),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = androidx.compose.ui.graphics.Color.White)
            else Icon(icon, null, Modifier.size(24.dp), tint = androidx.compose.ui.graphics.Color.White)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(n.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (n.dir) "${n.count} ${if (n.count == 1) "file" else "files"}" else fileSize(n.size),
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
        }
        if (n.locked) Icon(Icons.Outlined.Lock, "Locked with a password", Modifier.size(18.dp), tint = cs.onSurfaceVariant)
        if (n.dir) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
    }
    SpotMenu(spot) {
        androidx.compose.material3.DropdownMenuItem({ Text("Open") }, { spot.close(); onTap() }, leadingIcon = { Icon(if (n.dir) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.OpenInNew, null) })
        if (!n.dir) androidx.compose.material3.DropdownMenuItem({ Text("Open with") }, { spot.close(); onHold() }, leadingIcon = { Icon(Icons.Rounded.Apps, null) })
    }
    }
}
