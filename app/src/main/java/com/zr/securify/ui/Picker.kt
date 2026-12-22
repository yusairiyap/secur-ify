package com.zr.securify.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App

/** One thing to pick: its picture, its name and at most a few words more. */
class Choice<K>(val key: K, val name: String, val detail: String? = null, val art: @Composable () -> Unit)

/** Lets them pick one of [choices] in a panel. Returns its key, or null when they close it. */
suspend fun <K> Ui.pick(title: String, icon: ImageVector, choices: List<Choice<K>>, current: K? = null): K? = sheet {
    Panel(icon, title) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in choices) ChoiceRow(c, c.key == current) { close(c.key) }
        }
    }
}

/** The picked one fills with colour, rounds out and gets a tick. */
@Composable
private fun ChoiceRow(c: Choice<*>, on: Boolean, onPick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val back by animateColorAsState(if (on) cs.primaryContainer else App.colors.pill, Motion.fade(), label = "back")
    val corner by animateDpAsState(if (on) 32.dp else 18.dp, Motion.lively(), label = "corner")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(corner.coerceIn(0.dp, 32.dp))).background(back)
            .selectable(on, role = Role.RadioButton) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPick()
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        c.art()
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.titleSmall, color = if (on) cs.onPrimaryContainer else cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (c.detail != null) Text(
                c.detail, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (on) cs.onPrimaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant,
            )
        }
        PopVisible(on) {
            Box(Modifier.size(28.dp).background(cs.primary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = cs.onPrimary)
            }
        }
    }
}

/** A country's flag in a circle, from its two-letter code. */
@Composable
fun FlagBadge(code: String, size: Dp = 40.dp) {
    // Sized in dp, so a large text setting can't push the flag out of its circle.
    val text = with(LocalDensity.current) { (size * 0.58f).toSp() }
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        Text(IpInfo.flag(code), fontSize = text, lineHeight = text)
    }
}
