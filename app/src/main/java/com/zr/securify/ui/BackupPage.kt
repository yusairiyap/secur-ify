package com.zr.securify.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
import com.zr.securify.core.BackupData
import com.zr.securify.core.GoogleBackup
import com.zr.securify.core.Profiles
import java.text.DateFormat
import java.util.Date

fun backupTime(ms: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

/** Settings > Sync and backup: sign in with Google, keep devices the same, back up, restore. */
@Composable
fun BackupGroups() {
    val app = LocalApp.current
    val g = app.google
    val cs = MaterialTheme.colorScheme
    SettingsGroup {
        SettingsTile {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(App.colors.brandGradient),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.CloudSync, null, Modifier.size(24.dp), tint = Color.White) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Google Drive", style = MaterialTheme.typography.titleMedium)
                    Text(
                        g.account ?: "Not signed in",
                        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                    )
                }
            }
            AnimatedVisibility(g.busy != null) {
                Column(Modifier.padding(top = 14.dp)) {
                    Text(g.busy ?: "", style = MaterialTheme.typography.labelLarge, color = cs.primary)
                    Spacer(Modifier.height(6.dp))
                    WavyProgress(null)
                }
            }
            if (g.account == null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    { app.googleSignIn() },
                    enabled = g.busy == null && !g.sync,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.AccountCircle, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign in with Google")
                }
            }
        }
    }
    SyncGroup()
    // Said once, on top of the first of the two, because it goes for the Drive and the file alike.
    val everyone: @Composable () -> Unit = {
        if (Profiles.list.size > 1) SettingsTile {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileFaces(Profiles.list, 36.dp, App.colors.pill, 4)
                Spacer(Modifier.width(14.dp))
                Text("Every backup has all ${Profiles.list.size} profiles", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
        }
    }
    if (g.account != null) {
        SettingsGroup("Backup") {
            everyone()
            SettingRow(
                Icons.Rounded.CloudUpload, "Back up now", value = if (g.lastBackup > 0) backupTime(g.lastBackup) else null,
                help = "To your Drive, but not over Tor",
                onTap = { if (g.busy == null) app.googleBackUp() },
            )
            SettingRow(
                Icons.Rounded.CloudDownload, "Restore", help = "Replaces what's on this phone",
                onTap = { if (g.busy == null) app.googleRestore() },
            )
            SwitchRow(
                Icons.Rounded.Schedule, "Every day",
                "Runs when you open secur-ify",
                g.auto,
            ) { g.changeAuto(it) }
        }
    }
    SettingsGroup("Backup file") {
        if (g.account == null) everyone()
        SettingRow(
            Icons.Rounded.SaveAlt, "Save a file", help = "No Google account needed",
            onTap = { app.saveBackupFile() },
        )
        SettingRow(
            Icons.Rounded.FileOpen, "Restore a file", help = "Replaces what's on this phone",
            onTap = { app.restoreBackupFile() },
        )
    }
    if (g.account != null) {
        SettingsGroup("Account") {
            SettingRow(Icons.Rounded.AccountCircle, g.account ?: "", help = "Backups stay after you sign out") {
                TextButton({ app.googleSignOut() }, enabled = g.busy == null) { Text("Sign out") }
            }
        }
    }
}

/** Big videos can be too much for a backup. Saying so beats finding out after a restore. */
private fun leftOut(m: BackupData.Made) = when (m.leftOut) { 0 -> ""; 1 -> ", without 1 file that was too big"; else -> ", without ${m.leftOut} files that were too big" }

/** Saves a backup as a file the person picks a place for. */
fun AppState.saveBackupFile() = ui.launch {
    // The file has every profile's bookmarks, so a locked one needs its lock opened first.
    val locked = Profiles.others.firstOrNull { Profiles.prefs(activity, it.id).getBool("lockApp") == true }
    if (locked != null && !com.zr.securify.core.AppLock.ask(activity, "Back up ${locked.name} too")) return@launch
    val made = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { BackupData.export(activity) }
    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(Date())
    if (docFiles.save("secur-ify backup $day.json", made.json, json = true)) {
        ui.notify("Backup file saved" + leftOut(made), Icons.Rounded.SaveAlt, tone = NoticeTone.GOOD)
    }
}

/** Restores from a backup file the person picks. */
fun AppState.restoreBackupFile() = ui.launch {
    val json = docFiles.openText("application/json", "application/octet-stream", "text/plain", "*/*", maxBytes = 80 shl 20) ?: return@launch
    val info = BackupData.describe(json)
    if (info == null) {
        ui.toast("That isn't a secur-ify backup file")
        return@launch
    }
    askRestore(json, info, found = false)
}

fun AppState.googleSignIn() = ui.launch {
    val g = google
    g.busy = "Signing in"
    try {
        val email = g.signIn()
        g.busy = "Looking for a backup"
        // Other devices already keep each other the same: joining them is better than an old copy.
        val there = runCatching { g.synced(false) { com.zr.securify.core.SyncEngine.peek(it) } }.getOrNull()
        if (there != null) {
            g.busy = null
            if (joinSync(there)) return@launch
            g.busy = "Looking for a backup"
        }
        val remote = runCatching { g.download(interactive = false) }.getOrNull()
        g.busy = null
        if (remote == null) {
            ui.toast("Signed in as $email")
            return@launch
        }
        askRestore(remote.json, remote.info, found = true)
    } catch (e: GoogleBackup.Failure) {
        ui.toast(e.message ?: "Sign-in failed")
    } catch (e: Exception) {
        ui.toast("Sign-in failed: ${e.message ?: e.javaClass.simpleName}")
    } finally {
        g.busy = null
    }
}

fun AppState.googleSignOut() = ui.launch {
    val g = google
    g.busy = "Signing out"
    try {
        g.signOut()
        ui.toast("Signed out")
    } finally {
        g.busy = null
    }
}

fun AppState.googleBackUp() = ui.launch {
    val g = google
    g.busy = "Backing up"
    try {
        val made = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { BackupData.export(activity) }
        g.upload(made.json, interactive = true)
        ui.notify("Backed up to Google Drive" + leftOut(made), androidx.compose.material.icons.Icons.Rounded.CloudUpload, tone = NoticeTone.GOOD)
    } catch (e: GoogleBackup.Failure) {
        ui.toast(e.message ?: "Backup failed")
    } catch (e: Exception) {
        ui.toast("Backup failed: ${e.message ?: e.javaClass.simpleName}")
    } finally {
        g.busy = null
    }
}

fun AppState.googleRestore() = ui.launch {
    val g = google
    g.busy = "Looking for your backup"
    try {
        val remote = g.download(interactive = true)
        g.busy = null
        if (remote == null) ui.toast("There's no backup in ${g.account ?: "this account"} yet")
        else askRestore(remote.json, remote.info, found = false)
    } catch (e: GoogleBackup.Failure) {
        ui.toast(e.message ?: "Restore failed")
    } catch (e: Exception) {
        ui.toast("Restore failed: ${e.message ?: e.javaClass.simpleName}")
    } finally {
        g.busy = null
    }
}

internal suspend fun AppState.askRestore(json: String, info: BackupData.Info, found: Boolean) {
    val from = "Made ${backupTime(info.time)}" + if (info.device.isNotBlank()) " on ${info.device}" else ""
    val no = if (found) "Not now" else "Cancel"
    val several = info.profiles.size > 1
    val open: String? = if (several) {
        val stay = Profiles.list.filter { h -> info.profiles.none { it.profile.id == h.id } }
        ui.dialog<String>(tapOutside = true) {
            var first by remember { mutableStateOf(info.open.takeIf { o -> info.profiles.any { it.profile.id == o } } ?: info.profiles.first().profile.id) }
            AskCard(Icons.Rounded.CloudDownload, "Restore ${info.profiles.size} profiles?", from, "Restore", { close(first) }, no, { close(null) }) {
                Text(
                    "All of them come back, over what's here" + (if (google.sync) " and on your other devices." else ".") + if (stay.isEmpty()) "" else " ${stay.joinToString(" and ") { it.name }} ${if (stay.size == 1) "stays" else "stay"} as is.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Open first", Modifier.padding(top = 14.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                for (p in info.profiles) ProfileChoice(p.profile, "${p.bookmarks} bookmarks, ${p.history} in history", p.profile.id == first) { first = p.profile.id }
            }
        } ?: return
    } else {
        val also = if (google.sync) " Your other devices get it too." else ""
        val into = if (info.profiles.isEmpty() && Profiles.list.size > 1) "It replaces what's in ${Profiles.open.name}" else "It replaces what's here"
        val ok = ui.confirm(
            if (found) "Restore your backup?" else "Restore this backup?",
            "$from, with ${info.summary()}. $into, then secur-ify restarts. Open tabs stay.$also",
            yes = "Restore", no = no, icon = Icons.Rounded.CloudDownload,
        )
        if (!ok) return
        null
    }
    // Saved before, since afterwards the open profile's file holds what the backup brought.
    model.saveLayoutNow()
    val done = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { BackupData.import(activity, json, open) }
    if (!done) {
        ui.toast("That backup couldn't be read")
        return
    }
    restartApp()
}

/** Starts secur-ify again, so a restored backup is read fresh. */
fun AppState.restartApp() {
    val intent = activity.packageManager.getLaunchIntentForPackage(activity.packageName) ?: return
    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
    // Waits for what's still being saved, since stopping this way doesn't.
    prefs.flush()
    runCatching { com.zr.securify.web.HomeJar.cookies.flush() }
    activity.startActivity(intent)
    Runtime.getRuntime().exit(0)
}
