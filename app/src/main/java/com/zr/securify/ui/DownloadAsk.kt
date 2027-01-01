package com.zr.securify.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.data.FileKind
import com.zr.securify.data.FolderPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A download that waits to be looked at, or news about one. Several at once share one panel. */
internal fun AppState.askDownload(e: Map<String, Any?>) {
    val i = asks.indexOfFirst { it["id"] == e["id"] }
    if (i >= 0) { asks[i] = e; return }
    asks.add(e)
    if (asks.size > 1) return
    ui.launch {
        // Closed without an answer, none of them start.
        while (asks.isNotEmpty()) {
            ui.sheet<Unit> { DownloadAsk() }
            asks.toList().forEach { model.native.send("downloadLeave", mapOf("id" to it["id"])) }
            asks.clear()
        }
    }
}

/** What's changed about a download before it starts. */
@Stable
private class Changes {
    /** The name as it's typed, or null while it's the file's own. */
    var name by mutableStateOf<TextFieldValue?>(null)
    /** The folder picked for it, or null for the one for its kind. */
    var folder by mutableStateOf<String?>(null)
}

@Composable
private fun OverlayScope.DownloadAsk() {
    val app = LocalApp.current
    val s = app.settings
    val list = app.asks.toList()
    // The last one stays on show while the panel slides out.
    val last = remember { arrayOf(list) }
    if (list.isNotEmpty()) last[0] = list
    val shown = last[0]
    val changes = remember { mutableStateMapOf<Any?, Changes>() }
    val one = shown.size == 1
    // One time for all of them, from when the panel opened.
    val now = remember { java.time.LocalDateTime.now() }
    val again = s.nameAgain && s.lastName.isNotEmpty()
    fun ownName(e: Map<String, Any?>) = e["name"] as? String ?: "download"
    fun nameOf(e: Map<String, Any?>) = if (again) FolderPath.stamped(s.lastName, ownName(e), now) else ownName(e)

    fun kindOf(e: Map<String, Any?>) = FileKind.of(e["name"] as? String ?: "", e["mime"] as? String ?: "")
    fun folderOf(e: Map<String, Any?>) = changes[e["id"]]?.folder ?: FileKind.folders(s.kindSort, s.kindPlaces)[kindOf(e).key].orEmpty()
    fun drop(e: Map<String, Any?>) { app.asks.removeAll { it["id"] == e["id"] }; if (app.asks.isEmpty()) close() }
    fun take(all: List<Map<String, Any?>>) = app.ui.launch {
        val names = all.map { e -> changes[e["id"]]?.name?.text?.let(FolderPath::clean)?.let { FolderPath.withEnd(it, ownName(e)) } ?: nameOf(e) }
        // The last one somebody typed is kept for the next download, without its date and time.
        all.indices.lastOrNull { changes[all[it]["id"]]?.name != null && names[it] != ownName(all[it]) }
            ?.let { FolderPath.plain(names[it], ownName(all[it])) }?.takeIf { it.isNotEmpty() && it != s.lastName }?.let { n -> s.update { lastName = n } }
        all.forEachIndexed { i, e ->
            val name = names[i]
            app.model.native.call("downloadTake", mapOf("id" to e["id"], "name" to name, "folder" to changes[e["id"]]?.folder))
            drop(e)
        }
    }

    val known = shown.sumOf { (it["total"] as? Number)?.toLong()?.coerceAtLeast(0) ?: 0L }
    Panel(
        Icons.Rounded.Download, if (one) "Download this file?" else "Download ${shown.size} files?",
        if (one) (shown.first()["site"] as? String)?.takeIf { it.isNotEmpty() }?.let { "From $it" } else if (known > 0) fileSize(known) else null,
        footer = {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ close() }) { Text(if (one) "Cancel" else "None") }
                Button({ take(app.asks.toList()) }, Modifier.weight(1f)) { Text(if (one) "Download" else "Download all") }
            }
        },
    ) {
        for (e in shown) key(e["id"]) {
            val c = changes.getOrPut(e["id"]) { Changes() }
            AskedFile(
                e, nameOf(e), c, folderOf(e), onLeave = if (one) null else ({ app.model.native.send("downloadLeave", mapOf("id" to e["id"])); drop(e) }),
                onFolder = { app.ui.launch { app.pickKindFolder(folderOf(e))?.let { c.folder = it } } },
                onDone = { if (one) take(listOf(e)) },
            )
        }
        SettingsGroup {
            SettingRow(
                Icons.Rounded.DriveFileRenameOutline, "Use the last name", if (s.lastName.isEmpty()) "Type a name once, and it's kept for the next" else "\u201c${s.lastName}\u201d with the date and time",
                onTap = if (s.lastName.isEmpty()) null else ({ changes.values.forEach { it.name = null }; s.update { nameAgain = !nameAgain } }), on = again,
            ) { Checkbox(again, { v -> changes.values.forEach { it.name = null }; s.update { nameAgain = v } }, enabled = s.lastName.isNotEmpty()) }
            SwitchRow(Icons.Rounded.FactCheck, "Ask before each download", "Off: they start at once. It's in Settings too", s.downloadAsk) { v ->
                s.update { downloadAsk = v }
                app.model.applyPrefs()
            }
        }
    }
}

/** One file: how it looks, a name that can be changed, what's known about it, and where it goes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AskedFile(e: Map<String, Any?>, shownName: String, c: Changes, folder: String, onLeave: (() -> Unit)?, onFolder: () -> Unit, onDone: () -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val id = e["id"] as? String ?: ""
    val name = e["name"] as? String ?: ""
    val mime = e["mime"] as? String ?: ""
    val total = (e["total"] as? Number)?.toLong() ?: 0L
    val wide = (e["width"] as? Number)?.toInt() ?: 0
    val high = (e["height"] as? Number)?.toInt() ?: 0
    val looking = e["looking"] == true
    val kind = FileKind.of(name, mime)
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(e["picture"]) { if (e["picture"] == true && picture == null) picture = withContext(Dispatchers.IO) { runCatching { app.host.downloads.lookOf(id, 240)?.asImageBitmap() }.getOrNull() } }

    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), color = cs.surfaceContainerHigh, shape = RoundedCornerShape(26.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(76.dp).clip(RoundedCornerShape(18.dp)).background(kindColor(kind)), contentAlignment = Alignment.Center) {
                    AnimatedContent(picture, transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "picture") { p ->
                        if (p != null) Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(kindIcon(kind), null, Modifier.size(34.dp), tint = Color.White) }
                    }
                }
                Spacer(Modifier.width(14.dp))
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Fact(if (total > 0) fileSize(total) else if (looking) "Checking the size" else "Size not known")
                    if (wide > 0) Fact("$wide × $high") else if (looking && kind == FileKind.PICTURES) Fact("Checking the pixels")
                    Fact(name.substringAfterLast('.', "").takeIf { it.length in 1..5 }?.uppercase() ?: kind.label)
                }
                if (onLeave != null) IconButton(onLeave) { Icon(Icons.Rounded.Close, "Leave this one out") }
            }
            Spacer(Modifier.height(10.dp))
            var had by remember { mutableStateOf(false) }
            OutlinedTextField(
                c.name ?: TextFieldValue(shownName), { v -> if (c.name != null || v.text != shownName) c.name = v },
                Modifier.fillMaxWidth().onFocusChanged { f ->
                    // The part before the ending is picked, since that's what there is to change.
                    if (f.isFocused && !had) c.name = (c.name ?: TextFieldValue(shownName)).let { v -> v.copy(selection = TextRange(0, v.text.lastIndexOf('.').takeIf { it > 0 } ?: v.text.length)) }
                    had = f.isFocused
                },
                singleLine = true, shape = RoundedCornerShape(18.dp), label = { Text("Name") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone() }),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClickLabel = "Pick a folder", onClick = onFolder).padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Folder, null, Modifier.size(22.dp), tint = cs.primary)
                Spacer(Modifier.width(10.dp))
                Text("Saved in", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(folder.ifEmpty { "Downloads" }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge, color = cs.primary)
            }
        }
    }
}

@Composable
private fun Fact(text: String) = Text(
    text, Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 10.dp, vertical = 5.dp),
    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1,
)

/** Picks a folder in the downloads folder. "" is the downloads folder itself, and null is no answer. */
internal suspend fun AppState.pickKindFolder(now: String): String? {
    val all = (model.native.call("downloadFolders") as? List<*>).orEmpty().filterIsInstance<String>()
    val root = (model.native.call("downloadPlace") as? Map<*, *>)?.get("label") as? String ?: com.zr.securify.web.PhoneFolder.USUAL
    // One that's set but not made yet is still a choice.
    return pickDownloadFolder(root, FolderPath.all(all + listOf(now).filter { it.isNotEmpty() }), now, title = "Save in")
}

internal fun kindIcon(k: FileKind): ImageVector = when (k) {
    FileKind.PICTURES -> Icons.Rounded.Image
    FileKind.VIDEOS -> Icons.Rounded.Movie
    FileKind.MUSIC -> Icons.Rounded.MusicNote
    FileKind.DOCUMENTS -> Icons.Rounded.Description
    FileKind.ZIPS -> Icons.Rounded.FolderZip
    FileKind.APPS -> Icons.Rounded.Android
    FileKind.OTHER -> Icons.Rounded.InsertDriveFile
}

private fun kindColor(k: FileKind) = when (k) {
    FileKind.PICTURES -> Color(0xFF3D7BFF)
    FileKind.VIDEOS -> Color(0xFFE0457B)
    FileKind.MUSIC -> Color(0xFF9C5BFF)
    FileKind.DOCUMENTS -> Color(0xFF2F9BD6)
    FileKind.ZIPS -> Color(0xFFF2A33A)
    FileKind.APPS -> Color(0xFF19C2A0)
    FileKind.OTHER -> Color(0xFF7A8499)
}
