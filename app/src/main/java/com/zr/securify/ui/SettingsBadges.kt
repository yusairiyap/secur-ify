package com.zr.securify.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
import com.zr.securify.core.Diagnostics
import com.zr.securify.data.Looks
import com.zr.securify.data.Settings
import com.zr.securify.data.WidgetMath
import com.zr.securify.net.AdFilter
import com.zr.securify.net.Blocklist
import kotlin.math.roundToInt

/** The name of the theme in use, or null for one that isn't saved under a name. */
internal fun themeName(s: Settings): String? {
    val now = s.currentLook()
    return (s.savedLooks + Looks.all).firstOrNull { it.sameAs(now) }?.name
}

/** A small live picture of how a settings category stands, for its tile or its row. */
@Composable
internal fun CategoryBadge(page: SettingsPage) {
    val app = LocalApp.current
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    when (page) {
        SettingsPage.LOOK -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((-7).dp)) {
            val c = App.colors
            for (dot in listOf(c.primary, c.secondary)) Box(Modifier.size(22.dp).clip(CircleShape).background(c.pill).padding(2.dp).clip(CircleShape).background(dot))
            Box(Modifier.size(22.dp).clip(CircleShape).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(
                    when (s.themeMode) { 1 -> Icons.Rounded.LightMode; 2 -> Icons.Rounded.DarkMode; else -> Icons.Rounded.BrightnessAuto },
                    null, Modifier.size(14.dp), tint = cs.onSecondaryContainer,
                )
            }
        }
        SettingsPage.LAYOUT -> LayoutSketch(bookmarks = s.bookmarkBar == "always" || (s.bookmarkBar == "tablet" && isTabletScreen(app)), bottom = s.bottomBar && !isTabletScreen(app), strip = s.tabStrip && isTabletScreen(app))
        SettingsPage.WIDGETS -> Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
            // One of each kind, and no more than fit.
            for (type in app.toolWidgets.map { it.type }.distinct().take(3)) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(App.colors.pill).padding(1.5.dp).clip(CircleShape).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
                    Icon(toolIcon(type), null, Modifier.size(13.dp), tint = cs.onSecondaryContainer)
                }
            }
        }
        SettingsPage.KEYS -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            // The keys for a new tab, as they're set.
            val t = app.keys.binds.waysTo(Shortcut.NEW_TAB).firstOrNull()
            for (k in t?.text.orEmpty().split(" + ").take(3)) if (k.isNotEmpty()) Box(
                Modifier.defaultMinSize(22.dp, 22.dp).border(1.5.dp, cs.primary, RoundedCornerShape(6.dp)).padding(horizontal = 4.dp), contentAlignment = Alignment.Center,
            ) { Text(k, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.primary, maxLines = 1) }
        }
        SettingsPage.EXTENSIONS -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (a in (com.zr.securify.ext.ExtShelf.exts + com.zr.securify.ext.ExtShelf.scripts).filter { it.on }.take(3)) AddonIcon(a, 22.dp)
        }
        SettingsPage.TABS -> {
            val n = app.model.tabs.size
            Box(Modifier.defaultMinSize(24.dp, 24.dp).border(2.dp, cs.primary, RoundedCornerShape(7.dp)).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                Text(if (n > 99) "99+" else "$n", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.primary)
            }
        }
        SettingsPage.PAGES -> BrandBadge(s.searchEngine, 26.dp)
        SettingsPage.TRANSLATE -> if (s.translateOn) BadgePill(s.translateTarget.substringBefore('-').uppercase())
        SettingsPage.DOWNLOADS -> {
            val going = app.model.activeDownloads.size
            val fresh = app.model.downloadsUnseen.size
            when {
                going > 0 -> BadgePill("$going", Icons.Rounded.Download, strong = true)
                fresh > 0 -> BadgePill("$fresh", Icons.Rounded.Check)
                else -> PartBars(s.downloadThreads)
            }
        }
        SettingsPage.SECURITY -> {
            if (!s.blockTrackers) BadgePill(null, Icons.Rounded.GppBad, bad = true)
            else BadgePill(WidgetMath.count((Blocklist.blockedCount.get() + AdFilter.blocked.get()).toInt()), Icons.Rounded.Shield)
        }
        SettingsPage.NETWORK -> {
            // Only what the flag widget already found out; opening Settings never asks a service.
            val seen = IpInfo.seen[IpInfo.routeOf(app).first]
            when {
                seen != null -> FlagBadge(seen.country, 28.dp)
                s.usesTor || s.usesProxy -> BadgePill(null, Icons.Rounded.Lock, strong = !s.usesTor || app.model.torReady)
            }
        }
        SettingsPage.SPEED -> {
            // Off, the phone picks the rate itself and speeds up while things move, so a number read now would mislead.
            val view = LocalView.current
            val top = remember(view) { view.display?.supportedModes?.maxOfOrNull { it.refreshRate }?.roundToInt() ?: 0 }
            if (s.highRefresh) BadgePill(if (top > 0) "$top Hz" else null, Icons.Rounded.Bolt, strong = true) else BadgePill("Auto")
        }
        SettingsPage.BACKUP -> {
            val g = app.google
            when {
                g.busy != null -> BadgePill(null, Icons.Rounded.Sync, strong = true)
                g.account == null -> BadgePill(null, Icons.Rounded.CloudOff, quiet = true)
                g.sync -> if (app.sync.problem != null) BadgePill(null, Icons.Rounded.CloudOff, bad = true) else BadgePill(null, Icons.Rounded.Sync, strong = app.sync.working)
                g.lastBackup > 0 -> BadgePill(null, Icons.Rounded.CloudDone)
            }
        }
        SettingsPage.DIAGNOSTICS -> {
            val n = Diagnostics.errorCount
            if (n > 0) BadgePill(WidgetMath.count(n), bad = true) else if (Diagnostics.enabled) BadgePill(null, Icons.Rounded.Check)
        }
    }
}

private fun isTabletScreen(app: AppState) = app.activity.resources.configuration.smallestScreenWidthDp >= 600

@Composable
private fun BadgePill(text: String?, icon: ImageVector? = null, strong: Boolean = false, bad: Boolean = false, quiet: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val back = when { bad -> cs.errorContainer; strong -> cs.primary; quiet -> cs.surfaceContainerHighest; else -> cs.secondaryContainer }
    val ink = when { bad -> cs.onErrorContainer; strong -> cs.onPrimary; quiet -> cs.onSurfaceVariant; else -> cs.onSecondaryContainer }
    Row(
        Modifier.defaultMinSize(24.dp, 24.dp).clip(CircleShape).background(back).padding(horizontal = if (text == null) 5.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = ink)
        if (icon != null && text != null) Spacer(Modifier.width(4.dp))
        if (text != null) Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
    }
}

/** The browser in miniature, with the bars that are on filled in. */
@Composable
private fun LayoutSketch(bookmarks: Boolean, bottom: Boolean, strip: Boolean) {
    val cs = MaterialTheme.colorScheme
    val on = cs.primary
    Column(
        Modifier.size(if (strip) 34.dp else 22.dp, 28.dp).clip(RoundedCornerShape(6.dp)).background(cs.surfaceContainerHighest)
            .border(1.5.dp, cs.outline, RoundedCornerShape(6.dp)).padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        @Composable
        fun Bar(share: Float, color: Color) = Box(Modifier.fillMaxWidth(share).height(3.dp).background(color, CircleShape))
        if (strip) Bar(0.6f, on.copy(alpha = 0.55f))
        Bar(1f, on)
        if (bookmarks) Bar(0.75f, on.copy(alpha = 0.55f))
        Spacer(Modifier.weight(1f))
        if (bottom) Bar(1f, on)
    }
}

/** One bar for each part a file is fetched in. */
@Composable
private fun PartBars(parts: Int) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size((parts * 5 - 2).dp, 18.dp)) {
        for (i in 0 until parts) drawRoundRect(
            color.copy(alpha = if (i % 2 == 0) 1f else 0.55f), Offset(i * 5.dp.toPx(), size.height * (if (i % 2 == 0) 0f else 0.25f)),
            Size(3.dp.toPx(), size.height * (if (i % 2 == 0) 1f else 0.75f)), CornerRadius(1.5.dp.toPx()),
        )
    }
}
