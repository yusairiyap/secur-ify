package com.zr.securify.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.zr.securify.core.App
import com.zr.securify.core.AppLock
import com.zr.securify.core.Profiles
import com.zr.securify.core.LockRules

/** The lock over everything. It asks by itself as soon as the app is in front. */
@Composable
fun AppLockLayer() {
    val app = LocalApp.current
    val locked = AppLock.app
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(locked) {
        if (!locked) return@LaunchedEffect
        app.activity.currentFocus?.clearFocus()
        // Once each time the app comes to the front, not again after they said no.
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!AppLock.asking && !asked) { asked = true; app.ui.launch { AppLock.openApp(app.activity) } }
        }
    }
    LaunchedEffect(locked) {
        if (locked) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try { kotlinx.coroutines.awaitCancellation() } finally { if (!AppLock.asking) asked = false }
        } else asked = false
    }
    // Solid from the first frame, so nothing of the pages shows through.
    AnimatedVisibility(locked, enter = EnterTransition.None, exit = fadeOut(tween(220)) + scaleOut(tween(260), 1.04f)) { LockFace() }
    val windows = app.ui.overlays.any { it.kind == OverlayKind.SHEET || it.kind == OverlayKind.DIALOG }
    if (locked && windows) Dialog({}, DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { LockFace() }
}

private var asked = false

@Composable
private fun LockFace() {
    val app = LocalApp.current
    BackHandler(AppLock.app) { app.activity.moveTaskToBack(true) }
    // With more than one profile, the face says whose lock this is.
    val several = Profiles.others.isNotEmpty()
    Cover(
        if (several) "${Profiles.open.name} is locked" else "secur-ify is locked", Modifier,
        mark = { if (several) ProfileFace(Profiles.open, 88.dp) else BrandMark(88.dp) }, below = { OtherProfiles() },
    ) {
        Button({ app.ui.launch { AppLock.openApp(app.activity) } }, Modifier.heightIn(min = 52.dp), enabled = !AppLock.asking) {
            Icon(Icons.Rounded.Fingerprint, null, Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text("Unlock")
        }
    }
}

/** In place of a secure tab's page and address while secure tabs are locked. */
@Composable
fun SecureCover(paneId: String, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    Cover("Secure tabs are locked", modifier, mark = {
        Box(Modifier.size(104.dp).clip(CookieShape).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Shield, null, Modifier.size(46.dp), tint = App.colors.secondary)
        }
    }) {
        TextButton({ app.openTabs(paneId) }, Modifier.heightIn(min = 52.dp)) {
            Icon(Icons.Rounded.Tab, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("All tabs")
        }
        Button({ app.ui.launch { AppLock.openSecure(app.activity) } }, Modifier.heightIn(min = 52.dp), enabled = !AppLock.asking) {
            Icon(Icons.Rounded.Fingerprint, null, Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text("Unlock")
        }
    }
}

@Composable
private fun Cover(title: String, modifier: Modifier, mark: @Composable () -> Unit, below: @Composable () -> Unit = {}, actions: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val pop = remember { Animatable(0.7f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, Motion.lively()) }
    // Takes every touch, so none lands on the page behind it.
    Box(
        modifier.fillMaxSize().background(cs.surface).clickable(remember { MutableInteractionSource() }, null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) { mark() }
            Spacer(Modifier.height(24.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, color = cs.onSurface)
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
            below()
        }
    }
}

/** Settings > Security: what asks for the phone's lock, and when. */
@Composable
fun LockGroup() {
    val app = LocalApp.current
    val s = app.settings
    // Changing a lock takes the lock itself, or anyone holding the open app could switch it off.
    fun change(set: com.zr.securify.data.Settings.() -> Unit) = app.ui.launch {
        if (!AppLock.ready(app.activity)) {
            app.ui.notify("Set a screen lock on your phone first", Icons.Rounded.PhonelinkLock, tone = NoticeTone.BAD, actions = listOf("Phone settings" to {
                runCatching { app.activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)) }; Unit
            }))
            return@launch
        }
        if (!AppLock.ask(app.activity, "Change the lock")) return@launch
        s.update(set)
        AppLock.follow(s)
    }
    SettingsGroup("Lock") {
        SwitchRow(Icons.Rounded.Fingerprint, "Lock the app", "Fingerprint, face or phone PIN", s.lockApp) { v -> change { lockApp = v } }
        SwitchRow(Icons.Rounded.Shield, "Lock secure tabs", "Covers pages, names and pictures", s.lockSecure) { v -> change { lockSecure = v } }
        if (s.lockApp || s.lockSecure) SettingRow(Icons.Rounded.LockClock, "Lock again after", help = "Time away from the app", below = {
            Spacer(Modifier.height(10.dp))
            Segments(LockRules.waits, s.lockAfter) { v -> s.update { lockAfter = v } }
        })
        SettingRow(Icons.Rounded.VisibilityOff, "Block screenshots", help = "Also hides it in recent apps", below = {
            Spacer(Modifier.height(10.dp))
            Segments(listOf("off" to "Never", "secure" to "Secure tabs", "always" to "Always"), s.hideScreen) { v -> s.update { hideScreen = v } }
        })
    }
}
