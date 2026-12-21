package com.zr.securify.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import kotlinx.coroutines.withContext

/** Bumped when the ad blocking choices change, so rows showing them read them again. */
private val adTick = mutableIntStateOf(0)

/** Saves new ad blocking choices, then downloads any list that's new and reads the rules again. */
private fun AppState.changeAdConfig(change: (AdLists.Config) -> AdLists.Config) {
    val ctx = activity
    val next = change(AdLists.read(ctx))
    AdLists.write(ctx, next)
    adTick.intValue++
    ui.launch {
        val needsDownload = withContext(Dispatchers.IO) { AdFilter.missing(ctx) }
        if (needsDownload) ui.toast("Getting filter lists")
        val n = withContext(Dispatchers.IO) {
            runCatching { if (needsDownload) AdFilter.update(ctx, onlyMissing = true) else { AdFilter.load(ctx); AdFilter.ruleCount } }.getOrNull()
        }
        adTick.intValue++
        if (n == null) ui.toast("Some lists couldn't be downloaded")
        else if (needsDownload) ui.toast("%,d rules ready".format(n))
    }
}

/** Standard, Aggressive, and the rows for lists, hiding, script fixes and your own rules. */
@Composable
fun AdBlockRows() {
    val app = LocalApp.current
    @Suppress("UNUSED_VARIABLE") val tick = adTick.intValue
    val config = AdLists.read(app.activity)
    SettingRow(
        Icons.Rounded.Shield, "Strength", on = config.level == AdLists.AGGRESSIVE,
        help = "Standard uses the lists Brave and uBlock Origin start with. Aggressive adds more, cookie notices too, and may break a page now and then",
        below = {
        Spacer(Modifier.height(10.dp))
        val options = listOf(AdLists.STANDARD to "Standard", AdLists.AGGRESSIVE to "Aggressive") +
            (if (config.level == AdLists.CUSTOM) listOf(AdLists.CUSTOM to "Custom") else emptyList())
        Segments(options, config.level) { level ->
            if (level == AdLists.CUSTOM) return@Segments
            app.changeAdConfig { c -> AdLists.Config(level, AdLists.defaults(level), c.customUrls, c.customRules, c.cosmetic, c.scripts) }
        }
    })
    val on = config.lists().size
    SettingRow(
        Icons.Outlined.FilterList, "Filter lists", value = "$on",
        onTap = { app.ui.launch { app.ui.sheet<Unit> { FilterListSheet() } } },
    )
    SwitchRow(
        Icons.Outlined.Visibility, "Hide empty ad spaces",
        "Hides the empty boxes ads leave, and page parts the lists name", config.cosmetic,
    ) { v -> app.changeAdConfig { c -> AdLists.Config(c.level, c.enabled, c.customUrls, c.customRules, v, c.scripts) } }
    SwitchRow(
        Icons.Rounded.AutoFixHigh, "Stop video ads and nags",
        "Runs the lists' small fixes that stop video ads, pop-unders and \"turn off your ad blocker\" walls, like uBlock Origin", config.scripts,
    ) { v -> app.changeAdConfig { c -> AdLists.Config(c.level, c.enabled, c.customUrls, c.customRules, c.cosmetic, v) } }
    val rules = config.customRules.lines().count { it.isNotBlank() && !it.trimStart().startsWith("!") }
    SettingRow(
        Icons.Outlined.Code, "My filters", value = if (rules == 0) "None" else "$rules",
        onTap = { app.ui.launch { app.editMyFilters() } },
    )
}

@Composable
private fun OverlayScope.FilterListSheet() {
    val app = LocalApp.current
    @Suppress("UNUSED_VARIABLE") val tick = adTick.intValue
    val config = AdLists.read(app.activity)
    val cs = MaterialTheme.colorScheme
    fun toggle(id: String, on: Boolean) = app.changeAdConfig { c ->
        val enabled = if (on) c.enabled + id else c.enabled - id
        AdLists.Config(AdLists.levelFor(enabled), enabled, c.customUrls, c.customRules, c.cosmetic, c.scripts)
    }
    Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Text("Filter lists", Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp), style = MaterialTheme.typography.titleLarge)
        for ((group, lists) in AdLists.ALL.groupBy { it.group }) {
            SettingsGroup(group) {
                for (l in lists) SwitchRow(null, l.name, l.about, l.id in config.enabled) { v -> toggle(l.id, v) }
            }
        }
        SettingsGroup(AdLists.YOURS) {
            for (url in config.customUrls) {
                SettingRow(null, com.zr.securify.core.UrlUtil.host(url).ifEmpty { url }, url, trailing = {
                    IconButton({
                        app.changeAdConfig { c -> AdLists.Config(c.level, c.enabled, c.customUrls - url, c.customRules, c.cosmetic, c.scripts) }
                    }, tip = "Remove") { Icon(Icons.Outlined.DeleteOutline, "Remove") }
                })
            }
            SheetRow(Icons.Rounded.Add, "Add a list") {
                app.ui.launch {
                    val typed = app.ui.prompt("Filter list address", label = "Address", ok = "Add", hint = "https://…/list.txt")?.trim() ?: return@launch
                    if (!typed.startsWith("https://") && !typed.startsWith("http://")) {
                        app.ui.toast("That isn't a web address")
                        return@launch
                    }
                    app.changeAdConfig { c -> AdLists.Config(AdLists.CUSTOM, c.enabled, (c.customUrls + typed).distinct(), c.customRules, c.cosmetic, c.scripts) }
                }
            }
        }
    }
}

/** Your own rules, one a line, read with the lists. */
private suspend fun AppState.editMyFilters() {
    val current = AdLists.read(activity).customRules
    val text = ui.dialog<String> {
        var value by remember { mutableStateOf(current) }
        DialogCard {
            DialogHeader("My filters", "One rule a line")
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                OutlinedTextField(
                    value, { value = it }, Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 360.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    placeholder = { Text("! Lines starting with ! are notes\n||ads.example.com^\nexample.com##.sticky-ad\n@@||example.com^\$document") },
                )
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                    TextButton({ close(null) }) { Text("Cancel") }
                    Button({ close(value) }) { Text("Save") }
                }
            }
        }
    } ?: return
    changeAdConfig { c -> AdLists.Config(c.level, c.enabled, c.customUrls, text, c.cosmetic, c.scripts) }
    ui.toast("Filters saved")
}
