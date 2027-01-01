package com.zr.securify.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.NativeBrowser
import com.zr.securify.core.UrlUtil
import com.zr.securify.data.FileWork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * How big the folders on the phone are, by address. Adding one up reads every name in it, so they go one at a
 * time, and what was added up a moment ago is good enough.
 */
internal object FolderLoads {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val one = Dispatchers.IO.limitedParallelism(1)
    val known = mutableStateMapOf<String, FileWork.Load>()
    private val at = HashMap<String, Long>()
    private const val FRESH = 60_000L

    /** Brings [folders] up to date. The old numbers stay until the new ones are there. [again] also does the ones that are fresh. */
    suspend fun look(native: NativeBrowser, folders: List<String>, again: Boolean = false) {
        for (f in folders) {
            if (!again && f in known && System.currentTimeMillis() - (at[f] ?: 0) < FRESH) continue
            val load = measure(native, f) ?: continue
            known[f] = load
            at[f] = System.currentTimeMillis()
        }
    }

    /** Adds up one folder, telling [step] how far it is. It stops when whoever asked is gone. */
    suspend fun measure(native: NativeBrowser, folder: String, step: (FileWork.Load) -> Unit = {}): FileWork.Load? = withContext(one) {
        var told = 0L
        native.host.downloads.measure(folder) { so ->
            val now = System.currentTimeMillis()
            if (now - told > 150) { told = now; step(so) }
            isActive
        }.also { ensureActive() }
    }
}

/** A folder whose properties are asked for. [address] is where to add it up; without one [load] is known already. */
internal class FolderAsked(val name: String, val where: String, val address: String?, val load: FileWork.Load = FileWork.Load.NONE)

private fun date(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

private fun count(n: Int, one: String) = "%,d %s%s".format(n, one, if (n == 1) "" else "s")

/** What a file is and what's in it: its size, place and date, and for pictures and videos their resolution, length and more. */
internal fun AppState.showProperties(d: Map<String, Any?>, where: String) = ui.launch {
    val name = d["name"] as? String ?: ""
    val mime = d["mime"] as? String ?: ""
    val total = (d["total"] as? Number)?.toLong() ?: 0L
    val time = (d["time"] as? Number)?.toLong() ?: 0L
    val from = (d["source"] as? String)?.takeIf { it.isNotBlank() }?.let(UrlUtil::host)
    ui.dialog<Unit>(tapOutside = true) {
        var more by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        LaunchedEffect(Unit) { more = withContext(Dispatchers.IO) { runCatching { model.native.host.downloads.facts(d["id"] as String) }.getOrDefault(emptyList()) } }
        PropertiesCard(
            name, null, lead = { FileThumb(model.native, d) },
            facts = listOfNotNull(
                "Kind" to kindName(name, mime),
                "Size" to if (total >= 1024) "${fileSize(total)} (${"%,d".format(total)} bytes)" else fileSize(total),
            ) + more + listOfNotNull(
                if (time > 0) "Changed" to date(time) else null,
                "Where" to where,
                from?.let { "From" to it },
            ),
        ) { close() }
    }
}

/** A picture from a page, which isn't a file yet: what's known once it's read, and where it's from. */
internal fun AppState.showPageProperties(name: String, url: String, load: (suspend () -> ByteArray?)?) = ui.launch {
    ui.dialog<Unit>(tapOutside = true) {
        var facts by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
        LaunchedEffect(Unit) {
            val bytes = runCatching { load?.invoke() }.getOrNull()
            facts = withContext(Dispatchers.Default) { pageFacts(bytes) }
        }
        val known = facts
        PropertiesCard(
            name, null, icon = Icons.Rounded.Image,
            facts = listOfNotNull(
                "Kind" to kindName(name, known?.firstOrNull { it.first == "type" }?.second ?: "image/"),
            ) + (known?.filter { it.first != "type" } ?: listOf("Size" to "Reading…")) + listOfNotNull(
                UrlUtil.host(url).takeIf { it.isNotBlank() }?.let { "From" to it },
                "Address" to url.take(300),
            ),
        ) { close() }
    }
}

/** Size and resolution of a picture's [bytes], and its type as "type". */
internal fun pageFacts(bytes: ByteArray?): List<Pair<String, String>> {
    if (bytes == null) return listOf("Size" to "Couldn't read it")
    val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    return listOfNotNull(
        o.outMimeType?.let { "type" to it },
        "Size" to if (bytes.size >= 1024) "${fileSize(bytes.size.toLong())} (${"%,d".format(bytes.size)} bytes)" else fileSize(bytes.size.toLong()),
        if (o.outWidth > 0 && o.outHeight > 0) "Resolution" to "${o.outWidth} × ${o.outHeight}" else null,
    )
}

/** "WEBP picture", "PDF file" and the like. */
internal fun kindName(name: String, mime: String): String {
    val end = name.substringAfterLast('.', "").uppercase().takeIf { it.length in 1..5 && it != name.uppercase() }
    val kind = when {
        mime.startsWith("image/") -> "picture"
        mime.startsWith("video/") -> "video"
        mime.startsWith("audio/") -> "sound"
        else -> "file"
    }
    return if (end == null) kind.replaceFirstChar { it.uppercase() } else "$end $kind"
}

/** What a folder holds, or several files and folders together: how much, and how many. A big one counts up while you look. */
internal fun AppState.showProperties(folders: List<FolderAsked>, files: List<Map<String, Any?>>) = ui.launch {
    val own = FileWork.Load(files.sumOf { (it["total"] as? Number)?.toLong() ?: 0L }, files.size, 0)
    val alone = folders.singleOrNull()?.takeIf { files.isEmpty() }
    ui.dialog<Unit>(tapOutside = true) {
        val loads = remember { mutableStateMapOf<Int, FileWork.Load>() }
        var done by remember { mutableStateOf(folders.all { it.address == null }) }
        LaunchedEffect(Unit) {
            folders.forEachIndexed { i, f ->
                // Each one counts itself as a folder, unless it's the one that's asked about.
                val self = if (alone == null) FileWork.Load(0, 0, 1) else FileWork.Load.NONE
                if (f.address == null) loads[i] = f.load + self
                else FolderLoads.measure(model.native, f.address) { so -> ui.launch { if (!done) loads[i] = so + self } }?.let { loads[i] = it + self; FolderLoads.known[f.address] = it }
            }
            done = true
        }
        val all = loads.values.fold(own, FileWork.Load::plus)
        PropertiesCard(
            alone?.name ?: "${folders.size + files.size} picked", if (done) null else "Still counting",
            icon = if (alone != null) Icons.Rounded.Folder else Icons.Rounded.SelectAll,
            facts = listOfNotNull(
                "Size" to fileSize(all.size) + if (done && all.size >= 1024) " (${"%,d".format(all.size)} bytes)" else "",
                "Holds" to listOfNotNull(count(all.files, "file"), if (all.folders > 0) count(all.folders, "folder") else null).joinToString(" and "),
                alone?.let { "Where" to it.where.trimEnd('/') },
            ),
        ) { close() }
    }
}

@Composable
private fun PropertiesCard(
    title: String, about: String?, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, lead: (@Composable () -> Unit)? = null,
    facts: List<Pair<String, String>>, onClose: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    DialogCard {
        DialogHeader(title, about ?: "Properties", icon, lead = lead)
        SelectionContainer(Modifier.weight(1f, fill = false)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 14.dp)) {
                for ((name, what) in facts) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(name, Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    Text(what, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(end = 16.dp, top = 8.dp), contentAlignment = Alignment.CenterEnd) { TextButton(onClose) { Text("Close") } }
    }
}
