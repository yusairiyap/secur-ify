package com.zr.securify.ui

import com.zr.securify.core.colors
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
import com.zr.securify.core.BaseTheme
import com.zr.securify.core.LocalBaseTheme
import com.zr.securify.core.backOf
import com.zr.securify.core.baseThemeOf
import com.zr.securify.core.inkOf
import com.zr.securify.data.Looks
import com.zr.securify.data.ThemeArea
import com.zr.securify.data.ThemeLook
import java.io.File
import java.util.UUID

/** A theme's colours without using it. */
@Composable
fun rememberBase(look: ThemeLook, dark: Boolean): BaseTheme {
    val side = look.side(dark)
    return remember(side, dark) { baseThemeOf(side.colors, dark, side.areas.mapValues { it.value.still() }) { side.areas } }
}

/** Puts a whole theme on, for the app and the pages' own video player. */
fun AppState.wear(look: ThemeLook) {
    settings.applyLook(look)
    model.applyPrefs()
}

/** Saves [look] as a theme of its own, once it has a name. */
suspend fun AppState.saveLook(look: ThemeLook): ThemeLook? {
    val name = ui.prompt("Name this theme", "My theme ${settings.savedLooks.size + 1}", icon = Icons.Rounded.Palette)?.trim()?.take(24) ?: return null
    val kept = look.copy(id = UUID.randomUUID().toString(), name = name.ifEmpty { "My theme" })
    settings.update { savedLooks = savedLooks + kept }
    ui.notify("$name saved", Icons.Rounded.Check, tone = NoticeTone.GOOD)
    return kept
}

/** What holding a theme opens: both its versions, big, and what to do with it. */
private suspend fun AppState.lookOptions(look: ThemeLook, saved: Boolean) {
    val pick = ui.sheet<String> {
        Panel(Icons.Rounded.Palette, look.name) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
                for (dark in listOf(false, true)) Column(Modifier.weight(1f, fill = false).widthIn(max = 180.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val shape = RoundedCornerShape(28.dp)
                    LookMini(look, dark, Modifier.fillMaxWidth().aspectRatio(0.66f).clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape))
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (dark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (dark) "Dark" else "Light", Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LookAction(Icons.Rounded.Check, "Use", Modifier.weight(1f), main = true) { close("use") }
                LookAction(Icons.Rounded.Brush, "Customise", Modifier.weight(1f)) { close("edit") }
                if (saved) {
                    LookAction(Icons.Rounded.Edit, "Rename", Modifier.weight(1f)) { close("name") }
                    LookAction(Icons.Outlined.DeleteOutline, "Delete", Modifier.weight(1f), danger = true) { close("delete") }
                }
            }
        }
    }
    when (pick) {
        "use" -> wear(look)
        "edit" -> {
            wear(look)
            openThemeStudio(look.takeIf { saved })
        }
        "name" -> {
            val name = ui.prompt("Rename", look.name, icon = Icons.Rounded.Palette)?.trim()?.take(24)?.ifEmpty { null } ?: return
            settings.update { savedLooks = savedLooks.map { if (it.id == look.id) it.copy(name = name) else it } }
        }
        "delete" -> {
            val before = settings.savedLooks
            settings.update { savedLooks = savedLooks.filter { it.id != look.id } }
            ui.snack("${look.name} deleted", "Undo") { settings.update { savedLooks = before } }
        }
    }
}

/** A square button with a picture over one word. */
@Composable
private fun LookAction(icon: ImageVector, label: String, modifier: Modifier, main: Boolean = false, danger: Boolean = false, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val back = when { main -> cs.primary; danger -> cs.errorContainer; else -> cs.secondaryContainer }
    val ink = when { main -> cs.onPrimary; danger -> cs.onErrorContainer; else -> cs.onSecondaryContainer }
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(back).clickable(role = Role.Button, onClick = onTap).padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = ink)
        Text(label, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Removes theme pictures nothing uses any more. Only looks at pictures the theme studio made. */
fun AppState.tidyThemePictures() {
    val used = (settings.currentLook().images + settings.savedLooks.flatMap { it.images }).toSet()
    val old = System.currentTimeMillis() - 60 * 60 * 1000L
    // Recent ones are left for later, since an undo may still bring one back.
    com.zr.securify.core.Profiles.dir(activity).listFiles { f: File -> f.name.startsWith("theme_") && f.absolutePath !in used && f.lastModified() < old }
        ?.forEach { runCatching { it.delete() } }
}

/** A tiny drawing of the browser wearing [look], in its light or [dark] version. */
@Composable
fun LookMini(look: ThemeLook, dark: Boolean, modifier: Modifier = Modifier) {
    val base = rememberBase(look, dark)
    CompositionLocalProvider(LocalBaseTheme provides base) {
        val primary = base.colors.primary
        val second = base.colors.secondary
        @Composable
        fun Dot(area: ThemeArea, size: Int = 7) = Box(Modifier.size(size.dp).background(base.inkOf(area).copy(alpha = 0.75f), CircleShape))
        Column(modifier) {
            Row(Modifier.fillMaxWidth().height(15.dp).areaBackground(ThemeArea.TABS).padding(start = 8.dp, top = 4.dp)) {
                Box(Modifier.width(36.dp).fillMaxHeight().background(base.backOf(ThemeArea.ADDRESS), RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)))
            }
            Row(
                Modifier.fillMaxWidth().height(24.dp).areaBackground(ThemeArea.ADDRESS).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Dot(ThemeArea.ADDRESS)
                Box(Modifier.weight(1f).height(12.dp).background(base.inkOf(ThemeArea.ADDRESS).copy(alpha = 0.12f), CircleShape))
                Dot(ThemeArea.ADDRESS)
            }
            Box(
                Modifier.fillMaxWidth().weight(1f)
                    .background(Brush.linearGradient(listOf(lerp(base.scheme.background, primary, 0.14f), base.scheme.background, lerp(base.scheme.background, second, 0.14f)))),
            ) {
                Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    for (t in listOf(0f, 0.35f, 0.7f, 1f)) Box(Modifier.size(14.dp).background(lerp(primary, second, t), RoundedCornerShape(5.dp)))
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp).fillMaxWidth().height(44.dp)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)).areaBackground(ThemeArea.MENU).padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (w in listOf(0.7f, 0.45f)) {
                        Box(Modifier.fillMaxWidth(w).height(5.dp).background(base.inkOf(ThemeArea.MENU).copy(alpha = 0.55f), CircleShape))
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().height(22.dp).areaBackground(ThemeArea.BOTTOM).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                Dot(ThemeArea.BOTTOM)
                Box(Modifier.size(20.dp, 11.dp).background(primary, CircleShape))
                Dot(ThemeArea.BOTTOM)
            }
        }
    }
}

/** One theme to pick. The one in use has a ring and a tick; holding one shows it bigger, with its options. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LookCard(look: ThemeLook, name: String, picked: Boolean, onHold: (() -> Unit)? = null, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val ring by animateDpAsState(if (picked) 3.dp else 0.dp, Motion.lively(), label = "ring")
    val corner by animateDpAsState(if (picked) 30.dp else 20.dp, Motion.lively(), label = "corner")
    val outer = RoundedCornerShape(corner.coerceIn(0.dp, 40.dp))
    Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.66f).clip(outer).rightHold(onHold)
                .combinedClickable(
                    onClickLabel = name,
                    onLongClick = onHold?.let { h -> { haptics.performHapticFeedback(HapticFeedbackType.LongPress); h() } },
                    onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onTap() },
                ),
        ) {
            // Light in the top corner and dark in the bottom one: every theme has both.
            LookMini(look, false, Modifier.fillMaxSize())
            LookMini(look, true, Modifier.fillMaxSize().clip(Corner))
            Box(Modifier.fillMaxSize().border(1.dp, cs.outlineVariant.copy(alpha = 0.6f), outer))
            if (ring > 0.2.dp) Box(Modifier.fillMaxSize().border(ring.coerceAtLeast(0.dp), cs.primary, outer))
            PopVisible(picked, Modifier.align(Alignment.Center)) {
                Box(Modifier.size(36.dp).background(cs.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, "In use", tint = cs.onPrimary)
                }
            }
        }
        Text(
            name, Modifier.padding(top = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge, color = if (picked) cs.primary else cs.onSurface,
        )
    }
}

/** Every theme side by side: a card for how things look now when it isn't saved, saved ones, then the app's own. */
@Composable
fun LookCarousel(
    look: ThemeLook = LocalApp.current.settings.currentLook(),
    side: androidx.compose.ui.unit.Dp = 16.dp,
    onPick: (ThemeLook) -> Unit = LocalApp.current.let { app -> { app.wear(it) } },
) {
    val app = LocalApp.current
    val saved = app.settings.savedLooks
    val known = (saved + Looks.all).any { it.sameAs(look) }
    val cs = MaterialTheme.colorScheme
    LazyRow(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!known) item(key = "now") {
            Box(Modifier.animateItem()) {
                LookCard(look, "Save", picked = false) { app.ui.launch { app.saveLook(look) } }
                Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp).background(cs.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Add, null, Modifier.size(20.dp), tint = cs.onPrimary) }
            }
        }
        items(saved, key = { it.id }) { l ->
            Box(Modifier.animateItem()) { LookCard(l, l.name, l.sameAs(look), onHold = { app.ui.launch { app.lookOptions(l, saved = true) } }) { onPick(l) } }
        }
        items(Looks.all, key = { it.id }) { l -> LookCard(l, l.name, l.sameAs(look), onHold = { app.ui.launch { app.lookOptions(l, saved = false) } }) { onPick(l) } }
    }
}

/** The title over the themes, with the way into the theme studio beside it. */
@Composable
fun ThemesTitle() {
    val app = LocalApp.current
    Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Themes", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        androidx.compose.material3.FilledTonalButton({ app.openThemeStudio() }, contentPadding = PaddingValues(start = 14.dp, end = 18.dp)) {
            Icon(Icons.Rounded.Palette, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Customise")
        }
    }
}

/** The lower right half, for showing light and dark in one card. */
private val Corner = GenericShape { size, _ ->
    moveTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** Automatic, light and dark as small drawings. */
@Composable
fun ModeCards(mode: Int, onPick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val accent = App.colors.primary
    @Composable
    fun Page(dark: Boolean, modifier: Modifier) {
        val back = if (dark) Color(0xFF15181F) else Color(0xFFF6F7FB)
        val ink = if (dark) Color.White else Color(0xFF16181D)
        Column(modifier.background(back).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth().height(9.dp).background(ink.copy(alpha = 0.14f), CircleShape))
            Box(Modifier.fillMaxWidth(0.75f).height(6.dp).background(ink.copy(alpha = 0.5f), CircleShape))
            Box(Modifier.fillMaxWidth(0.5f).height(6.dp).background(ink.copy(alpha = 0.3f), CircleShape))
            Spacer(Modifier.weight(1f))
            Box(Modifier.align(Alignment.End).size(26.dp, 12.dp).background(accent, CircleShape))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((value, label) in listOf(0 to "Automatic", 1 to "Light", 2 to "Dark")) {
            val on = value == mode
            val corner by animateDpAsState(if (on) 26.dp else 16.dp, Motion.lively(), label = "corner")
            val ring by animateDpAsState(if (on) 3.dp else 1.dp, Motion.fade(), label = "ring")
            val shape = RoundedCornerShape(corner.coerceIn(0.dp, 40.dp))
            Column(
                Modifier.weight(1f).clip(shape).selectable(on, role = Role.RadioButton) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPick(value)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().height(92.dp).clip(shape).border(ring.coerceAtLeast(0.dp), if (on) cs.primary else cs.outlineVariant, shape)) {
                    Page(value == 2, Modifier.fillMaxSize())
                    if (value == 0) Page(true, Modifier.fillMaxSize().clip(Corner))
                    if (on) Box(Modifier.fillMaxSize().border(ring.coerceAtLeast(0.dp), cs.primary, shape))
                }
                Text(
                    label, Modifier.padding(vertical = 8.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge, color = if (on) cs.primary else cs.onSurface,
                )
            }
        }
    }
}
