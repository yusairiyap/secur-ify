package com.zr.securify.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.core.DiagEntry
import com.zr.securify.core.Diagnostics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Amber = Color(0xFFE29A12)

/** Settings > Diagnostics: the app's own log of errors, with times, ready to copy into a message. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun DiagnosticsPage(onBack: (() -> Unit)?) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    var filter by remember { mutableStateOf("all") }
    val open = remember { mutableStateMapOf<DiagEntry, Boolean>() }

    LaunchedEffect(Unit) {
        (runCatching { app.model.native.call("diagnosticsTake") }.getOrNull() as? String)?.let { Diagnostics.importNative(it) }
    }

    fun about() = mapOf(
        "Network" to "${app.settings.networkMode}, secure tabs ${app.settings.networkSecure}",
        "Tabs open" to "${app.model.tabs.size}",
        "Panes" to "${app.model.panes.size}",
        "Bottom navigation bar" to if (app.settings.bottomBar) "on" else "off",
    )

    fun copy(errorsOnly: Boolean) {
        clipboard.setText(AnnotatedString(Diagnostics.exportText(errorsOnly, about())))
        app.ui.toast(if (errorsOnly) "Errors copied" else "Log copied")
    }

    val all = Diagnostics.entries.asReversed().toList()
    val errors = all.count { it.level == "error" }
    val warnings = all.count { it.level == "warning" }
    val shown = when (filter) {
        "error" -> all.filter { it.level == "error" }
        "warning" -> all.filter { it.level == "warning" }
        else -> all
    }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Diagnostics", onBack) {
            IconButton({ app.model.native.send("share", mapOf("text" to Diagnostics.exportText(about = about()))) }) {
                Icon(Icons.Rounded.Share, "Share log")
            }
            IconButton({
                app.ui.launch {
                    if (app.ui.confirm("Clear the log?", "Every entry is removed from this phone.", yes = "Clear", no = "Keep")) {
                        Diagnostics.clear()
                    }
                }
            }) { Icon(Icons.Outlined.DeleteSweep, "Clear log") }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Count(errors, "Errors", cs.error, Modifier.weight(1f))
                    Count(warnings, "Warnings", Amber, Modifier.weight(1f))
                    Count(all.size, "Entries", cs.primary, Modifier.weight(1f))
                }
            }
            item {
                SettingsGroup {
                    SwitchRow(
                        Icons.Rounded.ReceiptLong, "Keep a diagnostic log",
                        "Errors from the app, Tor and downloads, with times. Stays on this phone", Diagnostics.enabled,
                    ) { Diagnostics.turnOn(it) }
                    SwitchRow(
                        Icons.Outlined.ErrorOutline, "Show page load errors",
                        "A message when a page can't be reached, for checking a proxy or Tor. Page errors aren't logged", app.settings.showNetErrors,
                    ) { v ->
                        app.settings.update { showNetErrors = v }
                        app.model.applyPrefs()
                    }
                    SwitchRow(
                        Icons.Outlined.Timer, "Log each startup step",
                        "Adds how long starting takes, to find slow or stuck starts", Diagnostics.detailed,
                    ) { if (Diagnostics.enabled) Diagnostics.showDetail(it) }
                }
            }
            item {
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton({ copy(false) }, Modifier.weight(1f), enabled = all.isNotEmpty()) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copy log")
                    }
                    OutlinedButton({ copy(true) }, Modifier.weight(1f), enabled = errors > 0) {
                        Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copy errors")
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((id, label) in listOf("all" to "All", "error" to "Errors", "warning" to "Warnings")) {
                        FilterChip(filter == id, { filter = id }, label = { Text(label) })
                    }
                }
            }
            if (shown.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.CheckCircleOutline, null, Modifier.size(48.dp), tint = cs.outline)
                        Spacer(Modifier.height(12.dp))
                        Text("Nothing logged", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "If something goes wrong, it shows up here with the time it happened.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(shown) { e ->
                    EntryTile(
                        e, open[e] == true,
                        onTap = { if (open.remove(e) == null) open[e] = true },
                        onCopy = {
                            clipboard.setText(AnnotatedString(e.asText()))
                            app.ui.toast("Entry copied")
                        },
                    )
                }
            }
            item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}

@Composable
private fun Count(value: Int, label: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text("$value", style = MaterialTheme.typography.headlineSmall, color = color, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun EntryTile(entry: DiagEntry, open: Boolean, onTap: () -> Unit, onCopy: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val color = when (entry.level) { "error" -> cs.error; "warning" -> Amber; else -> cs.primary }
    val icon = when (entry.level) { "error" -> Icons.Rounded.Error; "warning" -> Icons.Rounded.WarningAmber; else -> Icons.Outlined.Info }
    val date = Date(entry.time)
    val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
    val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(date)
    Surface(
        Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp).fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = cs.surfaceContainerLow,
    ) {
        Row(
            Modifier
                .combinedClickable(onClick = { if (entry.detail != null) onTap() }, onLongClick = onCopy)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Icon(icon, null, Modifier.size(20.dp), tint = color)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(time, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Text(day, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Text(
                        entry.source,
                        Modifier.clip(RoundedCornerShape(8.dp)).background(cs.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(entry.message, style = MaterialTheme.typography.bodyMedium)
                if (entry.detail != null && open) {
                    Spacer(Modifier.height(8.dp))
                    SelectionContainer {
                        Text(
                            entry.detail,
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cs.surfaceContainerHighest).padding(10.dp),
                            fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, lineHeight = 15.5.sp,
                        )
                    }
                } else if (entry.detail != null) {
                    Text(
                        "Tap for details · hold to copy", Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.labelSmall, color = cs.outline,
                    )
                }
            }
        }
    }
}
