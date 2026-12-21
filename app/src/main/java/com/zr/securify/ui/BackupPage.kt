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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
import com.zr.securify.core.BackupData
import com.zr.securify.core.GoogleBackup
import java.text.DateFormat
import java.util.Date

fun backupTime(ms: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

/** Settings > Backup: sign in with Google, back up, restore. */
@Composable
fun BackupGroups() {
    val app = LocalApp.current
    val g = app.google
    val cs = MaterialTheme.colorScheme
    SettingsGroup {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(App.colors.brandGradient),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.CloudSync, null, Modifier.size(24.dp), tint = Color.White) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Back up to Google Drive", style = MaterialTheme.typography.titleMedium)
                    Text(
                        g.account?.let { "Signed in as $it" } ?: "Not signed in",
                        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Your settings, bookmarks, history and home screen (shortcuts, widgets and background) go to a private secur-ify folder in your own Google Drive. " +
                    "Only secur-ify can open it. Secure tabs never keep history, so nothing from them is in it. " +
                    "Backups go straight to Google, not through Tor.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
            AnimatedVisibility(g.busy != null) {
                Column(Modifier.padding(top = 14.dp)) {
                    Text(g.busy ?: "", style = MaterialTheme.typography.labelLarge, color = cs.primary)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            if (g.account == null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    { app.googleSignIn() },
                    enabled = g.busy == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.AccountCircle, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign in with Google")
                }
            }
        }
    }
    if (g.account != null) {
        SettingsGroup("Backup") {
            SettingRow(
                Icons.Rounded.CloudUpload, "Back up now",
                if (g.lastBackup > 0) "Last backup ${backupTime(g.lastBackup)}" else "No backup from this phone yet",
                onTap = { if (g.busy == null) app.googleBackUp() },
            )
            SettingRow(
                Icons.Rounded.CloudDownload, "Restore from Google Drive",
                "Replaces this phone's settings, bookmarks, history and home screen with the backup",
                onTap = { if (g.busy == null) app.googleRestore() },
            )
            SwitchRow(
                Icons.Rounded.Schedule, "Back up every day",
                "When secur-ify opens and the last backup is a day old",
                g.auto,
            ) { g.changeAuto(it) }
        }
        SettingsGroup("Account") {
            SettingRow(Icons.Rounded.AccountCircle, g.account ?: "", "Your backup stays in Drive after you sign out") {
                TextButton({ app.googleSignOut() }, enabled = g.busy == null) { Text("Sign out") }
            }
        }
    }
    SettingsGroup("Backup file") {
        SettingRow(
            Icons.Rounded.SaveAlt, "Save a backup file",
            "Everything above in one file you keep yourself, with no Google account",
            onTap = { app.saveBackupFile() },
        )
        SettingRow(
            Icons.Rounded.FileOpen, "Restore from a file",
            "Pick a secur-ify backup file to bring everything back",
            onTap = { app.restoreBackupFile() },
        )
    }
}

/** Saves a backup as a file the person picks a place for. */
fun AppState.saveBackupFile() = ui.launch {
    val json = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { BackupData.export(activity) }
    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(Date())
    if (docFiles.save("secur-ify backup $day.json", json, json = true)) {
        ui.notify("Backup file saved", Icons.Rounded.SaveAlt, tone = NoticeTone.GOOD)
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
        ui.toast("Signed out. Your backup is still in Google Drive.")
    } finally {
        g.busy = null
    }
}

fun AppState.googleBackUp() = ui.launch {
    val g = google
    g.busy = "Backing up"
    try {
        val json = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { BackupData.export(activity) }
        g.upload(json, interactive = true)
        ui.notify("Backed up to Google Drive", androidx.compose.material.icons.Icons.Rounded.CloudUpload, tone = NoticeTone.GOOD)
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

private suspend fun AppState.askRestore(json: String, info: BackupData.Info, found: Boolean) {
    val made = buildString {
        append("Made ${backupTime(info.time)}")
        if (info.device.isNotBlank()) append(" on ${info.device}")
        append(", with ${info.summary()}. ")
        append("This phone's settings, bookmarks, history and home screen are replaced and secur-ify restarts. Open tabs stay.")
    }
    val ok = ui.confirm(
        if (found) "Restore your backup?" else "Restore this backup?",
        made,
        yes = "Restore",
        no = if (found) "Not now" else "Cancel",
    )
    if (!ok) return
    val done = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { BackupData.import(activity, json) }
    if (!done) {
        ui.toast("That backup couldn't be read")
        return
    }
    model.saveLayoutNow()
    restartApp()
}

/** Starts secur-ify again, so a restored backup is read fresh. */
fun AppState.restartApp() {
    val intent = activity.packageManager.getLaunchIntentForPackage(activity.packageName) ?: return
    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
    activity.startActivity(intent)
    Runtime.getRuntime().exit(0)
}
