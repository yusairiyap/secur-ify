package com.zr.securify.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.data.Copies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private const val LOOK_PX = 72

/**
 * Finds the pictures a folder holds more than once and lets them be deleted. Exact copies come ticked, all but one.
 * Ones that only look alike, like a smaller copy, aren't, as only a person can tell which is which.
 */
internal fun AppState.findCopies(
    name: String, load: suspend (deep: Boolean) -> List<Map<String, Any?>>, starred: (Map<String, Any?>) -> Boolean, where: (Map<String, Any?>) -> String,
    view: suspend (List<Map<String, Any?>>, Int) -> Unit, remove: suspend (List<String>) -> Boolean,
) = ui.launch {
    val host = model.native.host.downloads
    // What was read of a picture is kept while this is open, so a switch doesn't start all over.
    val prints = ConcurrentHashMap<String, String>()
    val looks = ConcurrentHashMap<String, Copies.Look>()
    ui.dialog<Unit>(tapOutside = true) {
        var deep by remember { mutableStateOf(false) }
        var alike by remember { mutableStateOf(false) }
        var again by remember { mutableIntStateOf(0) }
        var files by remember { mutableStateOf<Map<String, Map<String, Any?>>>(emptyMap()) }
        var groups by remember { mutableStateOf<List<Copies.Group>?>(null) }
        var read by remember { mutableIntStateOf(0) }
        val ticked = remember { mutableStateListOf<String>() }
        val sizes = remember { mutableStateMapOf<String, String>() }
        LaunchedEffect(deep, alike, again) {
            groups = null
            read = 0
            val all = load(deep)
            files = all.associateBy { it["id"] as String }
            val pics = all.map { Copies.Pic(it["id"] as String, it["name"] as? String ?: "", where(it), (it["total"] as? Number)?.toLong() ?: 0, (it["time"] as? Number)?.toLong() ?: 0, starred(it)) }
            val found = withContext(Dispatchers.IO) {
                var told = 0L
                fun step(n: Int) { val now = System.currentTimeMillis(); if (now - told > 120) { told = now; ui.launch { read = n } } }
                // Closing this stops it at the next picture. What was read before then is thrown away with it.
                fun go() { if (!isActive) throw kotlinx.coroutines.CancellationException() }
                if (alike) {
                    // Several at once: most of the time goes into waiting for the files.
                    val n = java.util.concurrent.atomic.AtomicInteger()
                    val some = Dispatchers.IO.limitedParallelism(4)
                    kotlinx.coroutines.coroutineScope {
                        for (p in pics) launch(some) { go(); if (!looks.containsKey(p.id)) host.look(p.id, LOOK_PX)?.let { looks[p.id] = it }; step(n.incrementAndGet()) }
                    }
                }
                var n = 0
                Copies.find(pics, { p -> go(); if (!alike) step(++n); prints[p.id] ?: host.print(p.id)?.also { prints[p.id] = it } }, if (alike) { p -> looks[p.id] } else null)
            }
            ticked.clear()
            ticked += found.flatMap { it.extra }
            groups = found
            // How big each one is helps to choose between ones that look alike.
            withContext(Dispatchers.IO) {
                for (p in found.flatMap { it.pics }) { if (!isActive) break; val l = looks[p.id] ?: host.look(p.id, LOOK_PX)?.also { looks[p.id] = it }; if (l != null) ui.launch { sizes[p.id] = "${l.w} × ${l.h}" } }
            }
        }
        val cs = MaterialTheme.colorScheme
        val found = groups
        val gone = found.orEmpty().flatMap { it.pics }.filter { it.id in ticked }
        DialogCard(560.dp) {
            DialogHeader(
                "Duplicate pictures",
                when {
                    found == null -> "Looking in $name"
                    found.isEmpty() -> "In $name"
                    else -> found.sumOf { it.pics.size - 1 }.let { "$it in $name" }
                },
                Icons.Rounded.Difference,
            )
            Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallChip("Look alike too", alike) { alike = !alike }
                SmallChip("Folders inside too", deep) { deep = !deep }
            }
            when {
                found == null -> Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp)) {
                    val much = files.size
                    if (read == 0 || much == 0) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else { val at by animateFloatAsState((read / much.toFloat()).coerceIn(0f, 1f), label = "read"); LinearProgressIndicator({ at }, Modifier.fillMaxWidth()) }
                    Text(if (much == 0) "Looking for pictures" else "Comparing ${"%,d".format(much)} pictures", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
                found.isEmpty() -> Text(
                    if (files.isEmpty()) "There are no pictures here" else "No duplicates in ${"%,d".format(files.size)} ${if (files.size == 1) "picture" else "pictures"}",
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp), style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant,
                )
                else -> LazyColumn(Modifier.weight(1f, fill = false).padding(top = 6.dp)) {
                    items(found, key = { it.pics[0].id }) { g ->
                        CopySet(g, files, sizes, ticked, deep, onView = { p ->
                            val list = g.pics.mapNotNull { files[it.id] }
                            launch { view(list, list.indexOfFirst { it["id"] == p.id }.coerceAtLeast(0)); if (load(deep).size != files.size) again++ }
                        }) { p ->
                            when {
                                p.id in ticked -> ticked.remove(p.id)
                                // The last one of a set can't go: this is for copies, not for the picture.
                                g.pics.count { it.id !in ticked } == 1 -> ui.toast("One of each stays")
                                else -> ticked.add(p.id)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                TextButton({ close() }) { Text("Close") }
                AnimatedVisibility(gone.isNotEmpty()) {
                    Button(
                        { launch { if (remove(gone.map { it.id })) { if (found.orEmpty().all { g -> g.pics.count { it !in gone } < 2 }) close() else again++ } } },
                        Modifier.padding(start = 6.dp), colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                    ) { Text("Delete ${gone.size} (${fileSize(gone.sumOf { it.size })})") }
                }
            }
        }
    }
}

/** One picture and its copies. A tap ticks one, and holding it or a right click shows it big. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CopySet(
    g: Copies.Group, files: Map<String, Map<String, Any?>>, sizes: Map<String, String>, ticked: List<String>, places: Boolean,
    onView: (Copies.Pic) -> Unit, onTap: (Copies.Pic) -> Unit,
) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)) {
        Text(if (g.exact) "${g.pics.size} the same" else "${g.pics.size} look alike", style = MaterialTheme.typography.labelLarge, color = if (g.exact) cs.primary else cs.tertiary)
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (p in g.pics) {
                val on = p.id in ticked
                val shrink by animateFloatAsState(if (on) 0.9f else 1f, Motion.fade(), label = "tick")
                Column(Modifier.width(104.dp)) {
                    Box(
                        Modifier.size(104.dp).graphicsLayer { scaleX = shrink; scaleY = shrink }.clip(RoundedCornerShape(16.dp))
                            .then(if (on) Modifier.border(3.dp, cs.error, RoundedCornerShape(16.dp)) else Modifier)
                            .semantics { selected = on; contentDescription = "${p.name}, ${if (on) "goes" else "stays"}" }
                            .tapMenu({ onTap(p) }) { onView(p) },
                    ) {
                        files[p.id]?.let { FileThumb(app.model.native, it) }
                        if (on) Box(Modifier.align(Alignment.TopEnd)) { PickTick(true) }
                    }
                    Text(if (on) "Goes" else "Stays", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, color = if (on) cs.error else cs.onSurface)
                    Text(p.name, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                    Text(listOfNotNull(sizes[p.id], fileSize(p.size)).joinToString("\n"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    if (places && p.folder.isNotEmpty()) Text("In ${p.folder}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
