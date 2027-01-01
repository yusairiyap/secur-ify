package com.zr.securify.ui

import com.zr.securify.core.SyncOften
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.core.AppLock
import com.zr.securify.core.BrowserProfile
import com.zr.securify.core.GoogleBackup
import com.zr.securify.core.ProfileList
import com.zr.securify.core.Profiles
import com.zr.securify.core.Shared
import com.zr.securify.core.SyncEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val LISTS = setOf("bookmarks", "bookmarkFolders", "history", "shortcuts", "notes")
private val ASIDE = setOf(Shared.PAGES.id, Shared.SIGNINS.id)

/** Another device changed the open profile, and it's saved here already: the screens and pages follow. */
fun AppState.takeSynced(keys: Set<String>) {
    if (keys.any { it in LISTS }) library.reload()
    if ("notes" in keys) notes.reload()
    if (Shared.PAGES.id in keys) saved.reload()
    if (Shared.SIGNINS.id in keys && Profiles.openId != ProfileList.FIRST && com.zr.securify.web.Features.multiProfile) {
        ui.snack("Site sign-ins are ${if (Shared.SIGNINS in Profiles.shared) "shared" else "apart"} after a restart", "Restart") {
            ui.launch { if (mayRestart("Restart")) { model.saveLayoutNow(); restartApp() } }
        }
    }
    if (keys.any { it !in LISTS && it !in ASIDE && it != SyncEngine.ADS }) {
        val net = settings.networkMap
        settings.load()
        model.applyPrefs()
        if (settings.networkMap != net) model.applyNetwork()
    }
    if (SyncEngine.ADS in keys) readAds()
}

/** Today the time says enough. It's in the way the phone shows time. */
internal fun clockTime(context: android.content.Context, ms: Long): String =
    if (android.text.format.DateUtils.isToday(ms)) android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(ms)) else backupTime(ms)

/** The switch for it, how it's going, and who takes part. */
@Composable
internal fun SyncGroup() {
    val app = LocalApp.current
    val g = app.google
    val on = g.sync && g.account != null
    SettingsGroup("Sync") {
        SwitchRow(Icons.Rounded.Sync, "Keep devices in sync", when { !on || g.often == SyncOften.LIVE -> "Changes follow in seconds"; g.often == SyncOften.HAND -> "Changes wait for Sync now"; else -> "Changes follow at the next sync" }, on) { if (g.busy == null) app.turnSync(it) }
        if (on) {
            val problem = app.sync.problem
            SettingRow(
                if (problem != null) Icons.Rounded.CloudOff else Icons.Rounded.Sync, "Sync now",
                subtitle = problem ?: if (g.lastSync > 0) "Last synced ${clockTime(app.activity, g.lastSync)}" +
                    (if (g.often.gap in 1 until Long.MAX_VALUE) ", next after ${clockTime(app.activity, g.lastSync + g.often.gap)}" else "") else null,
                value = if (app.sync.working) "Syncing" else if (problem != null && g.lastSync > 0) clockTime(app.activity, g.lastSync) else null,
                onTap = { app.ui.launch { app.sync.again(); app.sync.round(interactive = true) } },
            )
            SettingRow(
                Icons.Rounded.Schedule, "How often", subtitle = if (g.often == SyncOften.LIVE) "Less often saves battery" else "While secur-ify is open",
                value = if (g.often == SyncOften.HAND) "Only by hand" else g.often.label,
                onTap = {
                    app.ui.launch {
                        app.ui.pick("How often to sync", Icons.Rounded.Schedule, SyncOften.entries.map { o ->
                            Choice(o, o.label, when (o) {
                                SyncOften.LIVE -> "On opening the app and while it's open"
                                SyncOften.HAND -> "The lightest on the battery"
                                else -> "Opening the app in between doesn't sync"
                            }) { SettingIcon(if (o == SyncOften.LIVE) Icons.Rounded.Sync else if (o == SyncOften.HAND) Icons.Rounded.TouchApp else Icons.Rounded.Schedule) }
                        }, g.often)?.let { g.changeOften(it); app.sync.paced() }
                    }
                },
            )
            for (d in app.sync.devices) {
                val p = Profiles.list.firstOrNull { it.id == d.profile }
                SettingsTile {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (p != null) ProfileFace(p, 40.dp) else SettingIcon(Icons.Rounded.Devices)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(if (d.here) "This device" else null, p?.let { "in ${it.name}" }, if (d.here || d.seen <= 0) null else "last synced ${clockTime(app.activity, d.seen)}").joinToString(", ").replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun AppState.turnSync(on: Boolean) = ui.launch {
    if (!on) {
        if (ui.confirm("Stop syncing here?", "All that's here stays. Changes no longer go to your other devices, or come from them.", yes = "Stop", icon = Icons.Rounded.Sync)) google.changeSync(false)
        return@launch
    }
    val g = google
    try {
        if (g.account == null) { g.busy = "Signing in"; g.signIn() }
        g.busy = "Looking for your devices"
        val there = g.synced(true) { SyncEngine.peek(it) }
        g.busy = null
        joinSync(there)
    } catch (e: GoogleBackup.Failure) {
        ui.toast(e.message ?: "Sync couldn't start")
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: com.zr.securify.core.SyncDoc.Newer) {
        ui.toast("Another device has a newer secur-ify. Update this one first.")
    } catch (e: Exception) {
        ui.toast("Google Drive can't be reached")
    } finally {
        g.busy = null
    }
}

/** Whether the first profile here was used, so it can't just be written over. */
private fun AppState.firstUsed(): Boolean = Profiles.prefs(activity, ProfileList.FIRST).let { p -> listOf("bookmarks", "history").any { (p.getString(it) ?: "[]").length > 2 } }

/** Asks, then joins the others, whose profiles are [there], or starts when nobody syncs yet. False when they'd rather not. */
internal suspend fun AppState.joinSync(there: List<BrowserProfile>?): Boolean {
    val g = google
    val go = ui.dialog<Boolean>(tapOutside = true) {
        AskCard(
            Icons.Rounded.Sync, if (there == null) "Keep your devices in sync?" else "Join your other devices?", "Through a private folder in your Google Drive",
            if (there == null) "Turn on" else "Join", { close(true) }, "Not now", { close(false) },
        ) {
            Kinds("The same everywhere", listOf(
                Icons.Outlined.Bookmarks to "Bookmarks", Icons.Rounded.History to "History", Icons.Rounded.Home to "Home page", Icons.Rounded.Settings to "Settings", Icons.Rounded.AccountCircle to "Profiles",
            ), Modifier, MaterialTheme.colorScheme.surfaceContainerHighest)
            Kinds("Stays on each device", listOf(
                Icons.Rounded.Tab to "Open tabs", Icons.Rounded.Password to "Site sign-ins", Icons.Rounded.Extension to "Extensions", Icons.Rounded.OfflinePin to "Saved pages", Icons.Rounded.Lock to "App lock",
            ), Modifier.padding(top = 10.dp), MaterialTheme.colorScheme.surfaceContainerHighest)
        }
    }
    if (go != true) return false
    // What a locked profile has goes nowhere without its lock.
    val locked = Profiles.others.firstOrNull { Profiles.prefs(activity, it.id).getBool("lockApp") == true }
    if (locked != null && !AppLock.ask(activity, "Sync ${locked.name} too")) return false
    // Every device starts with a first profile. When the two never met, only the person knows whether they're the same.
    val theirs = there?.firstOrNull { it.id == ProfileList.FIRST }
    val mine = Profiles.list.first { it.id == ProfileList.FIRST }
    val strangers = there != null && !SyncEngine.joined(activity) && Profiles.list.none { h -> h.id != ProfileList.FIRST && there.any { it.id == h.id } }
    if (theirs != null && strangers && firstUsed()) {
        val apart = ui.dialog<Boolean>(tapOutside = true) {
            var own by remember { mutableStateOf(!theirs.name.equals(mine.name, true)) }
            AskCard(Icons.Rounded.Devices, "What about ${mine.name}?", "It's on this device only", "Continue", { close(own) }, "Cancel", { close(null) }) {
                ProfileChoice(theirs, "Goes in with this one", !own) { own = false }
                ProfileChoice(mine, "Stays a profile of its own", own) { own = true }
                Text(
                    if (own) "secur-ify starts again, and sites ask you to sign in there again." else "Bookmarks and history are put together. Settings come from your other devices.",
                    Modifier.padding(top = 14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } ?: return false
        if (apart) {
            model.saveLayoutNow()
            val done = withContext(Dispatchers.IO) {
                runCatching {
                    val p = Profiles.splitFirst(activity)
                    if (Profiles.openId == ProfileList.FIRST) Profiles.openNext(activity, p.id)
                }.isSuccess
            }
            if (!done) { ui.notify("There isn't enough room on the phone", Icons.Rounded.CloudOff, tone = NoticeTone.BAD); return false }
            g.changeSync(true)
            restartApp()
            return true
        }
    }
    g.changeSync(true)
    sync.again()
    g.busy = "Syncing"
    val ok = try { sync.round(interactive = true) } finally { g.busy = null }
    sync.start()
    if (ok) ui.notify("Your devices are in sync", Icons.Rounded.Sync, tone = NoticeTone.GOOD) else ui.toast(sync.problem ?: "Sync tries again by itself")
    return true
}
