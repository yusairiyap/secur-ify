package com.zr.securify.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App

// The pieces every settings page is built from. A row says what it is with a picture
// and a couple of words; anything longer waits behind holding the row, unless descriptions are on.

/** Inside a [SettingsGroup], where each row is its own tile. */
private val LocalInGroup = compositionLocalOf { false }

/** Rows as one block of tiles: big corners outside, small ones where the tiles meet. */
@Composable
fun SettingsGroup(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (title != null) {
            Text(
                title, Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            )
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            CompositionLocalProvider(LocalInGroup provides true) { content() }
        }
    }
}

/** One tile of a [SettingsGroup], for anything that isn't a plain row. */
@Composable
fun SettingsTile(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(App.colors.pill).padding(16.dp), content = content)
}

/** A setting's picture. It fills with colour and squares up a little while the setting is on. */
@Composable
fun SettingIcon(icon: ImageVector, on: Boolean = false, size: Dp = 40.dp) {
    val cs = MaterialTheme.colorScheme
    val back by animateColorAsState(if (on) cs.primary else cs.secondaryContainer, Motion.fade(), label = "iconBack")
    val tint by animateColorAsState(if (on) cs.onPrimary else cs.onSecondaryContainer, Motion.fade(), label = "iconTint")
    val corner by animateDpAsState(if (on) size * 0.3f else size * 0.5f, Motion.lively(), label = "iconShape")
    Box(
        Modifier.size(size).clip(RoundedCornerShape(corner.coerceIn(0.dp, size / 2))).background(back),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(size * 0.52f), tint = tint) }
}

/** What a setting is set to, as a small pill at the end of its row. */
@Composable
fun ValuePill(text: String) {
    val cs = MaterialTheme.colorScheme
    AnimatedContent(text, transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "value") { t ->
        Text(
            t,
            Modifier.widthIn(max = 150.dp).clip(CircleShape).background(cs.secondaryContainer).padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge, color = cs.onSecondaryContainer,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * One setting: a picture, a title and what it's set to. [subtitle] is only for a few words
 * that matter right now; [help] says more when the row is held, or always with descriptions on.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingRow(
    icon: ImageVector?,
    title: String,
    subtitle: String? = null,
    onTap: (() -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
    value: String? = null,
    help: String? = null,
    on: Boolean = false,
    /** Drawn in place of [icon], like the logo or flag of what's picked. */
    art: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    var more by rememberSaveable(title) { mutableStateOf(false) }
    val tile = LocalInGroup.current
    val always = LocalApp.current.settings.showHelp
    val holds = help != null && !always
    Column(
        Modifier.fillMaxWidth()
            .then(if (tile) Modifier.clip(RoundedCornerShape(7.dp)).background(App.colors.pill) else Modifier)
            .then(
                if (onTap == null && !holds) Modifier
                else Modifier.rightHold(if (holds) ({ more = !more }) else null).combinedClickable(
                    onLongClickLabel = if (holds) "What this does" else null,
                    onLongClick = if (!holds) null else ({
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        more = !more
                    }),
                    onClick = { if (onTap != null) onTap() else if (holds) more = !more },
                ),
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            if (art != null || icon != null) {
                if (art != null) art() else if (icon != null) SettingIcon(icon, on)
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (help != null) AnimatedVisibility(
                    always,
                    enter = expandVertically(Motion.move()) + fadeIn(Motion.fade()),
                    exit = shrinkVertically(Motion.move()) + fadeOut(Motion.fade()),
                ) { Text(help, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
            }
            if (value != null) {
                Spacer(Modifier.width(12.dp))
                ValuePill(value)
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
        below?.invoke()
        if (help != null) {
            AnimatedVisibility(
                more && !always,
                enter = expandVertically(Motion.move()) + fadeIn(Motion.fade()),
                exit = shrinkVertically(Motion.move()) + fadeOut(Motion.fade()),
            ) {
                Text(
                    help, Modifier.padding(start = if (icon != null || art != null) 56.dp else 0.dp, top = 6.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                )
            }
        }
    }
}

/** A setting that's on or off. [help] shows like it does in [SettingRow]. */
@Composable
fun SwitchRow(icon: ImageVector?, title: String, help: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    fun set(v: Boolean) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onChange(v)
    }
    SettingRow(icon, title, onTap = { set(!checked) }, help = help, on = checked) { AppSwitch(checked) { set(it) } }
}

/** The app's switch, with a tick on its thumb while it's on. */
@Composable
fun AppSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?) {
    Switch(
        checked, onChange,
        thumbContent = if (checked) ({ Icon(Icons.Rounded.Check, null, Modifier.size(SwitchDefaults.IconSize)) }) else null,
    )
}

/** A few choices side by side. The picked one rounds out and fills with colour. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, icons: Map<T, ImageVector> = emptyMap(), onPick: (T) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEachIndexed { i, (value, label) ->
            val on = value == selected
            val back by animateColorAsState(if (on) cs.primary else cs.surfaceContainerHighest, Motion.fade(), label = "segBack")
            val ink by animateColorAsState(if (on) cs.onPrimary else cs.onSurface, Motion.fade(), label = "segInk")
            val near by animateDpAsState(if (on) 22.dp else 7.dp, Motion.lively(), label = "segShape")
            val inner = near.coerceIn(0.dp, 22.dp)
            val shape = RoundedCornerShape(
                topStart = if (i == 0) 22.dp else inner, bottomStart = if (i == 0) 22.dp else inner,
                topEnd = if (i == options.lastIndex) 22.dp else inner, bottomEnd = if (i == options.lastIndex) 22.dp else inner,
            )
            Row(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(shape).background(back)
                    .selectable(on, role = Role.RadioButton) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPick(value)
                    }
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                icons[value]?.let {
                    Icon(it, null, Modifier.size(18.dp), tint = ink)
                    Spacer(Modifier.width(6.dp))
                }
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge, color = ink)
            }
        }
    }
}

/** A setting on a scale, with its value in the pill. */
@Composable
fun SliderRow(
    icon: ImageVector?, title: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0,
    help: String? = null, show: (Float) -> String, onChange: (Float) -> Unit,
) {
    SettingRow(icon, title, value = show(value), help = help, below = {
        Slider(value, onChange, valueRange = range, steps = steps)
    })
}
