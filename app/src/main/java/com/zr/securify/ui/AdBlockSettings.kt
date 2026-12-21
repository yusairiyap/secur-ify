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
        if (needsDownload) ui.toast("Downloading filter lists…")
        val n = withContext(Dispatchers.IO) {
            runCatching { if (needsDownload) AdFilter.update(ctx, onlyMissing = true) else { AdFilter.load(ctx); AdFilter.ruleCount } }.getOrNull()
        }
        adTick.intValue++
        if (n == null) ui.toast("Couldn't download every list. The others are in use")
        else if (needsDownload) ui.toast("Ad blocking now uses %,d rules. Reload a page to see it".format(n))
    }
}

/** Standard, Aggressive, and the rows for lists, hiding, script fixes and your own rules. */
@Composable
fun AdBlockRows() {
    val app = LocalApp.current
    @Suppress("UNUSED_VARIABLE") val tick = adTick.intValue
    val config = AdLists.read(app.activity)
    SettingRow(Icons.Rounded.Shield, "How hard to block", when (config.level) {
        AdLists.AGGRESSIVE -> "Aggressive: also AdGuard, mobile ad, cookie notice and annoyance lists. Blocks more, may break a page now and then"
        AdLists.CUSTOM -> "Custom: the lists you picked"
        else -> "Standard: the lists Brave and uBlock Origin use out of the box"
    }, below = {
        Spacer(Modifier.height(8.dp))
        val options = listOf(AdLists.STANDARD to "Standard", AdLists.AGGRESSIVE to "Aggressive") +
            (if (config.level == AdLists.CUSTOM) listOf(AdLists.CUSTOM to "Custom") else emptyList())
        Segments(options, config.level) { level ->
            if (level == AdLists.CUSTOM) return@Segments
            app.changeAdConfig { c -> AdLists.Config(level, AdLists.defaults(level), c.customUrls, c.customRules, c.cosmetic, c.scripts) }
        }
    })
    val on = config.lists().size
    SettingRow(
        Icons.Outlined.FilterList, "Filter lists", "$on in use. Pick lists one by one, or add one by its address",
        onTap = { app.ui.launch { app.ui.sheet<Unit> { FilterListSheet() } } },
    )
    SwitchRow(
        Icons.Outlined.Visibility, "Hide ad spaces",
        "Hides the empty boxes ads leave, and page parts the lists name", config.cosmetic,
    ) { v -> app.changeAdConfig { c -> AdLists.Config(c.level, c.enabled, c.customUrls, c.customRules, v, c.scripts) } }
    SwitchRow(
        Icons.Rounded.AutoFixHigh, "Fix ad scripts on sites",
        "Runs the lists' small fixes that stop video ads, pop-unders and \"turn off your ad blocker\" walls, like uBlock Origin", config.scripts,
    ) { v -> app.changeAdConfig { c -> AdLists.Config(c.level, c.enabled, c.customUrls, c.customRules, c.cosmetic, v) } }
    val rules = config.customRules.lines().count { it.isNotBlank() && !it.trimStart().startsWith("!") }
    SettingRow(
        Icons.Outlined.Code, "My filters", if (rules == 0) "Write your own rules, in the same form as the lists" else if (rules == 1) "1 rule of your own" else "$rules rules of your own",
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
        Text(
            "Each list is downloaded once and checked again every few days. More lists block more, but use more memory and can slow the first page a little.",
            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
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
            SheetRow(Icons.Rounded.Add, "Add a list by its address", "Any list in uBlock Origin or AdGuard form, or a hosts file") {
                app.ui.launch {
                    val typed = app.ui.prompt("Filter list address", label = "Address", ok = "Add", hint = "https://…/list.txt")?.trim() ?: return@launch
                    if (!typed.startsWith("https://") && !typed.startsWith("http://")) {
                        app.ui.toast("That doesn't look like a web address")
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
            DialogHeader("My filters", "One rule a line, like ||ads.example.com^ or example.com##.banner")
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
    ui.toast("Your filters are saved. Reload a page to see them")
}
