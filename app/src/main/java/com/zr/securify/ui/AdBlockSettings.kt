package com.zr.securify.ui

import com.zr.securify.core.App
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.outlined.RemoveModerator
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Block
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.net.AdFilter
import com.zr.securify.net.AdLists
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Bumped when the ad blocking choices change, so rows showing them read them again. */
private val adTick = mutableIntStateOf(0)

/** What the filter lists are doing, whoever asked for it, so every row about them shows the same thing. */
private object AdWork {
    var now by mutableStateOf<AdFilter.Work?>(null)
    /** Changes made here that aren't in use yet. */
    var waiting by mutableIntStateOf(0)
    val busy get() = waiting > 0 || now != null
    val text get() = now?.let { if (it.total > 0) "Downloading ${it.done + 1} of ${it.total}" else "Reading the rules" } ?: "Getting ready"
    /** How far the downloads are, or null when there's no telling. */
    val part get() = now?.takeIf { it.total > 1 }?.let { (it.done + 0.5f) / it.total }

    init {
        AdFilter.onWork = { now = it }
    }
}

/** Whether the lists are busy, without the flicker of work that's over at once or pauses between two steps. */
@Composable
private fun adBusy(): Boolean {
    val busy = AdWork.busy
    var shown by remember { mutableStateOf(busy) }
    LaunchedEffect(busy) {
        delay(if (busy) 120 else 350)
        shown = busy
    }
    return shown
}

/** A moving wave that slides open while the lists are busy. */
@Composable
private fun AdWave(busy: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(busy, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        WavyProgress(AdWork.part, modifier)
    }
}

/** Saves new ad blocking choices and puts them to work. */
private fun AppState.changeAdConfig(change: (AdLists.Config) -> AdLists.Config) {
    val ctx = activity
    val next = change(AdLists.read(ctx))
    AdLists.write(ctx, next)
    readAds()
}

/** Downloads any list that's new and reads the rules again, after the choices changed here or on another device. */
internal fun AppState.readAds() {
    val ctx = activity
    adTick.intValue++
    AdWork.waiting++
    ui.launch {
        try {
            val needsDownload = withContext(Dispatchers.IO) { AdFilter.missing(ctx) }
            val n = withContext(Dispatchers.IO) {
                runCatching { if (needsDownload) AdFilter.update(ctx, onlyMissing = true) else { AdFilter.load(ctx); AdFilter.ruleCount } }.getOrNull()
            }
            adTick.intValue++
            if (n == null) ui.notify("Some lists couldn't be downloaded", tone = NoticeTone.BAD)
            else if (needsDownload) ui.notify("%,d rules ready".format(n), Icons.Rounded.Shield, tone = NoticeTone.GOOD)
        } finally {
            AdWork.waiting--
        }
    }
}

/** The main switch, as a big shield that says how much it has stopped. */
@Composable
fun BlockingCard(on: Boolean, onChange: (Boolean) -> Unit) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val stopped by produceState(-1) {
        value = runCatching { (app.model.native.call("blockedTotal") as? Number)?.toInt() }.getOrNull() ?: -1
    }
    val back by animateColorAsState(if (on) cs.primaryContainer else App.colors.pill, Motion.fade(), label = "back")
    val ink by animateColorAsState(if (on) cs.onPrimaryContainer else cs.onSurface, Motion.fade(), label = "ink")
    val badge by animateColorAsState(if (on) cs.primary else cs.surfaceContainerHighest, Motion.fade(), label = "badge")
    val turn by animateFloatAsState(if (on) 0f else -40f, Motion.lively(), label = "turn")
    fun set(v: Boolean) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onChange(v)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(back).clickable { set(!on) }.padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(64.dp).graphicsLayer { rotationZ = turn }.clip(CookieShape).background(badge))
            Icon(if (on) Icons.Rounded.Shield else Icons.Outlined.RemoveModerator, null, Modifier.size(32.dp), tint = if (on) cs.onPrimary else cs.onSurfaceVariant)
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text("Block ads and trackers", style = MaterialTheme.typography.titleMedium, color = ink)
            if (stopped > 0) Text("%,d stopped so far".format(stopped), style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.8f))
        }
        Spacer(Modifier.width(12.dp))
        AppSwitch(on) { set(it) }
    }
}

/** A picture for each kind of filter list. */
private fun kindIcon(group: String): ImageVector = when (group) {
    AdLists.ADS -> Icons.Rounded.Block
    AdLists.PRIVACY -> Icons.Rounded.TrackChanges
    AdLists.ANNOY -> Icons.Rounded.NotificationsOff
    AdLists.SAFETY -> Icons.Rounded.GppMaybe
    AdLists.FIXES -> Icons.Rounded.Build
    AdLists.REGION -> Icons.Rounded.Public
    else -> Icons.Rounded.Link
}

/** How hard to block, the lists in use, and the two page fixes. */
@Composable
fun AdBlockRows() {
    val app = LocalApp.current
    @Suppress("UNUSED_VARIABLE") val tick = adTick.intValue
    val config = AdLists.read(app.activity)
    SettingRow(
        Icons.Rounded.Speed, "Strength", on = config.level == AdLists.AGGRESSIVE,
        help = "Aggressive can break some pages",
        below = {
            Spacer(Modifier.height(10.dp))
            val options = listOf(AdLists.STANDARD to "Standard", AdLists.AGGRESSIVE to "Aggressive") +
                (if (config.level == AdLists.CUSTOM) listOf(AdLists.CUSTOM to "Custom") else emptyList())
            Segments(
                options, config.level,
                mapOf(AdLists.STANDARD to Icons.Rounded.Shield, AdLists.AGGRESSIVE to Icons.Rounded.LocalFireDepartment, AdLists.CUSTOM to Icons.Rounded.Tune),
            ) { level ->
                if (level == AdLists.CUSTOM) return@Segments
                app.changeAdConfig { c -> AdLists.Config(level, AdLists.defaults(level), c.customUrls, c.customRules, c.cosmetic, c.scripts) }
            }
        },
    )
    FilterListsRow(config)
    SwitchRow(
        Icons.Outlined.VisibilityOff, "Hide empty ad spaces",
        "Closes the gaps ads leave", config.cosmetic,
    ) { v -> app.changeAdConfig { c -> AdLists.Config(c.level, c.enabled, c.customUrls, c.customRules, v, c.scripts) } }
    SwitchRow(
        Icons.Rounded.AutoFixHigh, "Stop video ads and nags",
        "And \"turn off your ad blocker\" walls", config.scripts,
    ) { v -> app.changeAdConfig { c -> AdLists.Config(c.level, c.enabled, c.customUrls, c.customRules, c.cosmetic, v) } }
}

/** The filter lists at a glance: how many of each kind are on, how fresh they are, and a button to update them. */
@Composable
private fun FilterListsRow(config: AdLists.Config) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val busy = adBusy()
    var info by remember { mutableStateOf<Map<*, *>?>(null) }
    LaunchedEffect(AdWork.busy, adTick.intValue) { if (!AdWork.busy) info = runCatching { app.model.native.call("adFilterInfo") as? Map<*, *> }.getOrNull() }
    val rules = (info?.get("rules") as? Number)?.toInt() ?: 0
    val updated = (info?.get("updated") as? Number)?.toLong() ?: 0L
    // Counts up or down to the new number, so a change of strength can be seen.
    val counted by animateIntAsState(rules, tween(700), label = "rules")
    fun update() = app.ui.launch {
        AdWork.waiting++
        try {
            val n = (app.model.native.call("adFilterUpdate") as? Number)?.toInt() ?: 0
            app.ui.notify("%,d rules ready".format(n), Icons.Rounded.Shield, tone = NoticeTone.GOOD)
        } catch (_: Exception) {
            app.ui.notify("Couldn't update the lists", tone = NoticeTone.BAD)
        } finally {
            AdWork.waiting--
        }
    }
    SettingRow(
        Icons.Outlined.FilterList, "Filter lists", help = "They update on their own",
        subtitle = when {
            busy -> AdWork.text
            rules == 0 -> "Not downloaded yet"
            else -> "%,d rules · %s".format(counted, java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(updated)))
        },
        onTap = { app.ui.launch { app.ui.sheet<Unit> { FilterListSheet() } } },
        below = {
            AdWave(busy, Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(12.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val names = maxWidth > 520.dp
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((group, lists) in AdLists.ALL.groupBy { it.group }) {
                        val n = lists.count { it.id in config.enabled }
                        val ink = if (n > 0) cs.onSecondaryContainer else cs.onSurfaceVariant.copy(alpha = 0.7f)
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                .background(if (n > 0) cs.secondaryContainer else cs.surfaceContainerHighest.copy(alpha = 0.5f))
                                .semantics(mergeDescendants = true) { contentDescription = "$group, $n of ${lists.size} on" }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(kindIcon(group), null, Modifier.size(20.dp), tint = ink)
                            Text("$n/${lists.size}", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, color = ink)
                            if (names) Text(group, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
    ) {
        FilledTonalButton({ update() }, enabled = !busy, contentPadding = PaddingValues(horizontal = 16.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (rules == 0) "Download" else "Update")
        }
    }
}

/** Your own rules. */
@Composable
fun MyFiltersRow() {
    val app = LocalApp.current
    @Suppress("UNUSED_VARIABLE") val tick = adTick.intValue
    val rules = AdLists.read(app.activity).customRules.lines().count { it.isNotBlank() && !it.trimStart().startsWith("!") }
    SettingRow(
        Icons.Outlined.Code, "My filters", help = "Your own rules, uBlock Origin style", value = if (rules == 0) "None" else "$rules",
        onTap = { app.ui.launch { app.editMyFilters() } },
    )
}

@Composable
private fun OverlayScope.FilterListSheet() {
    val app = LocalApp.current
    @Suppress("UNUSED_VARIABLE") val tick = adTick.intValue
    val config = AdLists.read(app.activity)
    fun toggle(id: String, on: Boolean) = app.changeAdConfig { c ->
        val enabled = if (on) c.enabled + id else c.enabled - id
        AdLists.Config(AdLists.levelFor(enabled), enabled, c.customUrls, c.customRules, c.cosmetic, c.scripts)
    }
    val busy = adBusy()
    Panel(Icons.Outlined.FilterList, "Filter lists", if (busy) AdWork.text else "${config.lists().size} in use") {
        AdWave(busy, Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
        for ((group, lists) in AdLists.ALL.groupBy { it.group }) {
            SettingsGroup(group) {
                for (l in lists) SwitchRow(kindIcon(group), l.name, l.about, l.id in config.enabled) { v -> toggle(l.id, v) }
            }
        }
        SettingsGroup(AdLists.YOURS) {
            for (url in config.customUrls) {
                SettingRow(kindIcon(AdLists.YOURS), com.zr.securify.core.UrlUtil.host(url).ifEmpty { url }, url, trailing = {
                    IconButton({
                        app.changeAdConfig { c -> AdLists.Config(c.level, c.enabled, c.customUrls - url, c.customRules, c.cosmetic, c.scripts) }
                    }, tip = "Remove") { Icon(Icons.Outlined.DeleteOutline, "Remove") }
                })
            }
            SettingRow(Icons.Rounded.Add, "Add a list", onTap = {
                app.ui.launch {
                    val typed = app.ui.prompt("Filter list address", ok = "Add", hint = "https://…/list.txt", icon = Icons.Rounded.Link)?.trim() ?: return@launch
                    if (!typed.startsWith("https://") && !typed.startsWith("http://")) {
                        app.ui.toast("That isn't a web address")
                        return@launch
                    }
                    app.changeAdConfig { c -> AdLists.Config(AdLists.CUSTOM, c.enabled, (c.customUrls + typed).distinct(), c.customRules, c.cosmetic, c.scripts) }
                }
            })
        }
    }
}

/** Your own rules, one a line, read with the lists. */
private suspend fun AppState.editMyFilters() {
    val current = AdLists.read(activity).customRules
    val text = ui.dialog<String> {
        var value by remember { mutableStateOf(current) }
        AskCard(Icons.Outlined.Code, "My filters", "One rule a line", yes = "Save", onYes = { close(value) }, onNo = { close(null) }) {
            OutlinedTextField(
                value, { value = it }, Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 360.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                placeholder = { Text("! Lines starting with ! are notes\n||ads.example.com^\nexample.com##.sticky-ad\n@@||example.com^\$document") },
            )
        }
    } ?: return
    changeAdConfig { c -> AdLists.Config(c.level, c.enabled, c.customUrls, text, c.cosmetic, c.scripts) }
    ui.toast("Filters saved")
}
