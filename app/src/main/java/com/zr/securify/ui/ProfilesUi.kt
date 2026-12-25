package com.zr.securify.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
import com.zr.securify.core.AppLock
import com.zr.securify.core.BrowserProfile
import com.zr.securify.core.ProfileList
import com.zr.securify.core.Profiles
import com.zr.securify.core.Shared
import com.zr.securify.core.Sharing
import com.zr.securify.data.Ink
import com.zr.securify.data.ThemeArea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun faceIcon(face: String): ImageVector = when (face) {
    "face" -> Icons.Rounded.Face
    "work" -> Icons.Rounded.Work
    "school" -> Icons.Rounded.School
    "home" -> Icons.Rounded.Home
    "family" -> Icons.Rounded.FamilyRestroom
    "star" -> Icons.Rounded.Star
    "heart" -> Icons.Rounded.Favorite
    "game" -> Icons.Rounded.SportsEsports
    "music" -> Icons.Rounded.MusicNote
    "travel" -> Icons.Rounded.Flight
    "shop" -> Icons.Rounded.ShoppingBag
    "coffee" -> Icons.Rounded.LocalCafe
    "pet" -> Icons.Rounded.Pets
    "sport" -> Icons.Rounded.SportsSoccer
    "code" -> Icons.Rounded.Code
    else -> Icons.Rounded.Person
}

/** A profile's picture: its icon on a round of its colour. */
@Composable
fun ProfileFace(p: BrowserProfile, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val c = Color(p.color)
    Box(
        modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(lerp(c, Color.White, 0.12f), lerp(c, Color.Black, 0.14f)))),
        contentAlignment = Alignment.Center,
    ) { Icon(faceIcon(p.face), null, Modifier.size(size * 0.56f), tint = Color(Ink.onAccent(p.color))) }
}

/** A few faces, one over the edge of the next, on a card of colour [ring]. */
@Composable
fun ProfileFaces(list: List<BrowserProfile>, size: Dp, ring: Color, most: Int = 3) {
    Row(horizontalArrangement = Arrangement.spacedBy(-size * 0.3f), verticalAlignment = Alignment.CenterVertically) {
        for (p in list.take(most)) ProfileFace(p, size, Modifier.clip(CircleShape).background(ring).padding(2.dp))
        if (list.size > most) Box(
            Modifier.size(size).clip(CircleShape).background(ring).padding(2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text("+${list.size - most}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer) }
    }
}

/** The top of Settings: whose settings these are. Opens the profiles. */
@Composable
fun ProfileCard(selected: Boolean, small: Boolean, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val p = Profiles.open
    val others = Profiles.others
    val own = Color(p.color)
    // The profile's own colour, faint, so two profiles never look alike here.
    val card = lerp(cs.primaryContainer, own, if (selected) 0.42f else 0.16f)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(card)
            .clickable(onClickLabel = "Profiles", onClick = onTap).padding(if (small) 14.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileFace(p, if (small) 48.dp else 64.dp)
        Spacer(Modifier.width(if (small) 14.dp else 18.dp))
        val ink = Color(Ink.on(card.toArgb()))
        Column(Modifier.weight(1f)) {
            Text(p.name, style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (others.isEmpty()) "Add another profile" else "Switch profile",
                style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (others.isNotEmpty()) {
            ProfileFaces(others, if (small) 28.dp else 34.dp, card, if (small) 2 else 3)
            Spacer(Modifier.width(6.dp))
        }
        Icon(if (others.isEmpty()) Icons.Rounded.Add else Icons.Rounded.ChevronRight, null, tint = ink)
    }
}

// ---- Switching ----

/** Opens another profile. The app starts again with that profile's files. */
fun AppState.switchProfile(id: String) = ui.launch {
    if (id == Profiles.openId || Profiles.list.none { it.id == id }) return@launch
    if (!mayRestart("Switch")) return@launch
    model.saveLayoutNow()
    withContext(Dispatchers.IO) { Profiles.openNext(activity, id) }
    restartApp()
}

/** Starting again stops downloads, so it asks when one is running. */
internal suspend fun AppState.mayRestart(yes: String): Boolean = model.activeDownloads.isEmpty() || ui.confirm(
    "$yes now?", "It stops the download that's running. You can carry on with it after.", yes = yes, icon = Icons.Rounded.Download,
)

private class SharedLook(val icon: ImageVector, val title: String, val help: String)

private fun lookOf(s: Shared) = when (s) {
    Shared.BOOKMARKS -> SharedLook(Icons.Outlined.Bookmarks, "Bookmarks", "With their folders")
    Shared.HISTORY -> SharedLook(Icons.Rounded.History, "History", "Pages and earlier searches")
    Shared.SHORTCUTS -> SharedLook(Icons.Rounded.Apps, "Home shortcuts", "The sites on your home page")
    Shared.PAGES -> SharedLook(Icons.Rounded.OfflinePin, "Saved pages", "The ones kept for offline")
    Shared.SIGNINS -> SharedLook(Icons.Rounded.Password, "Site sign-ins", "Everyone uses the first profile's")
}

/** Shares [what] between all profiles, or gives each its own again. */
private fun AppState.share(what: Shared, on: Boolean) = ui.launch {
    val look = lookOf(what)
    val name = look.title.lowercase()
    val jar = what == Shared.SIGNINS
    val first = Profiles.list.firstOrNull { it.id == ProfileList.FIRST }?.name.orEmpty()
    val also = when {
        !google.sync -> ""
        what in Shared.STAYS -> " Your other devices get the switch, not the $name."
        else -> " Your other devices do the same."
    }
    val ok = if (on) ui.confirm(
        "Share $name?",
        (if (jar) "Every profile is signed in where $first is. secur-ify starts again."
        else "Everyone's are put together, and all ${Profiles.list.size} profiles see them.") + also,
        yes = "Share", icon = look.icon,
    ) else ui.confirm(
        "Stop sharing $name?",
        (if (jar) "Each profile goes back to its own. secur-ify starts again." else "Each profile keeps a copy of them all.") + also,
        yes = "Stop sharing", icon = look.icon,
    )
    if (!ok) return@launch
    // What a locked profile has isn't shown to the others without its lock.
    val locked = Profiles.others.firstOrNull { Profiles.prefs(activity, it.id).getBool("lockApp") == true }
    if (on && locked != null && !AppLock.ask(activity, "Share what ${locked.name} has")) return@launch
    if (jar && !mayRestart("Restart")) return@launch
    // The open profile's own order leads.
    val ids = listOf(Profiles.openId) + Profiles.others.map { it.id }
    val done = withContext(Dispatchers.IO) { if (on) Sharing.start(activity, what, ids) else Sharing.stop(activity, what, ids) }
    if (!done) { ui.notify("There isn't enough room on the phone", look.icon, tone = NoticeTone.BAD); return@launch }
    if (jar) { model.saveLayoutNow(); restartApp(); return@launch }
    if (what == Shared.PAGES) saved.reload() else library.reload()
    ui.notify(if (on) "${look.title} are shared now".replace("History are", "History is") else "Each profile has its own $name now", look.icon, tone = NoticeTone.GOOD)
}

/** The quick way to another profile, from the menu. */
fun AppState.pickProfile() = ui.launch {
    val choices = Profiles.list.map { p -> Choice(p.id, p.name) { ProfileFace(p) } } +
        Choice("", "Add or edit") { SettingIcon(Icons.Rounded.Edit) }
    when (val id = ui.pick("Profiles", Icons.Rounded.AccountCircle, choices, Profiles.openId)) {
        null -> {}
        "" -> openProfiles()
        else -> switchProfile(id)
    }
}

fun AppState.openProfiles() = ui.launch { ui.screen<Unit>(area = ThemeArea.SETTINGS) { ProfilesPage { close() } } }

private fun AppState.addProfile() = ui.launch {
    val made = editProfile(ProfileList.suggest(Profiles.list, Profiles.freshId()), fresh = true) as? BrowserProfile ?: return@launch
    Profiles.put(activity, made)
    val p = Profiles.list.firstOrNull { it.id == made.id } ?: return@launch
    if (ui.confirm("Open ${p.name} now?", "It starts fresh, with its own setup.", yes = "Open", no = "Later", icon = faceIcon(p.face))) switchProfile(p.id)
}

private fun AppState.changeProfile(p: BrowserProfile) = ui.launch {
    when (val r = editProfile(p, fresh = false)) {
        is BrowserProfile -> Profiles.put(activity, r)
        DELETE -> deleteProfile(p)
    }
}

private suspend fun AppState.deleteProfile(p: BrowserProfile) {
    // A profile someone locked isn't anybody else's to throw away.
    if (Profiles.prefs(activity, p.id).getBool("lockApp") == true && !AppLock.ask(activity, "Delete ${p.name}")) return
    val what = if (Profiles.shared.isEmpty()) "Its settings, bookmarks, history and sign-ins are gone for good" else "All it has of its own is gone for good, and what you share stays"
    if (!ui.confirm("Delete ${p.name}?", what + if (google.sync) ". Your other devices lose it too." else ".", yes = "Delete", danger = true)) return
    if (Profiles.remove(activity, p.id)) ui.notify("${p.name} deleted", Icons.Outlined.DeleteOutline)
}

private const val DELETE = "delete"

/** Asks for a profile's name and picture. Returns it changed, [DELETE], or null. */
private suspend fun AppState.editProfile(p: BrowserProfile, fresh: Boolean): Any? = ui.dialog<Any>(tapOutside = true) {
    var name by remember { mutableStateOf(p.name) }
    var color by remember { mutableStateOf(p.color) }
    var face by remember { mutableStateOf(p.face) }
    val now = p.copy(color = color, face = face)
    AskCard(
        faceIcon(face), if (fresh) "New profile" else "Edit profile",
        yes = if (fresh) "Add" else "Save", onYes = { close(now.copy(name = name)) }, onNo = { close(null) }, enabled = name.isNotBlank(),
        lead = {
            Box(Modifier.fillMaxSize().background(Color(color)), contentAlignment = Alignment.Center) { Icon(faceIcon(face), null, Modifier.size(25.dp), tint = Color(Ink.onAccent(color))) }
        },
    ) {
        OutlinedTextField(
            name, { if (it.length <= ProfileList.LONGEST) name = it }, Modifier.fillMaxWidth(),
            singleLine = true, shape = RoundedCornerShape(18.dp), label = { Text("Name") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        )
        Spacer(Modifier.height(12.dp))
        Grid(ProfileList.COLORS, 8) { c -> ColorDot(c, c == color) { color = c } }
        Spacer(Modifier.height(6.dp))
        Grid(ProfileList.FACES, 8) { f -> FaceDot(f, f == face, color) { face = f } }
        if (!fresh && p.id != ProfileList.FIRST && p.id != Profiles.openId) {
            Spacer(Modifier.height(8.dp))
            TextButton({ close(DELETE) }, Modifier.align(Alignment.CenterHorizontally), colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Delete profile")
            }
        }
    }
}

@Composable
private fun <T> Grid(items: List<T>, across: Int, cell: @Composable (T) -> Unit) {
    Column {
        for (row in items.chunked(across)) Row(Modifier.fillMaxWidth()) { for (x in row) Box(Modifier.weight(1f)) { cell(x) } }
    }
}

/** One choice in a [Grid]. The space around it takes the tap too, so fingers don't have to aim. */
@Composable
private fun Dot(on: Boolean, name: String, look: Modifier, onPick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).selectable(on, role = Role.RadioButton, onClick = onPick).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(34.dp).then(look), contentAlignment = Alignment.Center) { content() } }
}

@Composable
private fun ColorDot(color: Int, on: Boolean, onPick: () -> Unit) {
    val corner by animateDpAsState(if (on) 10.dp else 17.dp, Motion.lively(), label = "corner")
    val shape = RoundedCornerShape(corner.coerceIn(0.dp, 17.dp))
    Dot(on, "Colour ${ProfileList.COLORS.indexOf(color) + 1}", Modifier.clip(shape).background(Color(color)), onPick) { PopVisible(on) { Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = Color(Ink.onAccent(color))) } }
}

@Composable
private fun FaceDot(face: String, on: Boolean, color: Int, onPick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val back by animateColorAsState(if (on) Color(color) else cs.surfaceContainerHighest, Motion.fade(), label = "back")
    Dot(on, face, Modifier.clip(CircleShape).background(back), onPick) { Icon(faceIcon(face), null, Modifier.size(19.dp), tint = if (on) Color(Ink.onAccent(color)) else cs.onSurfaceVariant) }
}

// ---- The page in Settings ----

/** Every profile: the open one on top, the others to switch to, and what they do and don't share. */
@Composable
fun ProfilesPage(onBack: (() -> Unit)?) {
    val app = LocalApp.current
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Profiles", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            OpenProfile(Profiles.open) { app.changeProfile(Profiles.open) }
            SettingsGroup(if (Profiles.others.isEmpty()) null else "Switch to") {
                for (p in Profiles.others) ProfileRow(p, { app.switchProfile(p.id) }) { app.changeProfile(p) }
                if (Profiles.list.size < ProfileList.MOST) SettingRow(Icons.Rounded.Add, "Add a profile", help = "Starts fresh, with its own setup", onTap = { app.addProfile() })
            }
            // An old WebView can't keep sign-ins apart, so there's nothing to choose.
            val apart = com.zr.securify.web.Features.multiProfile
            val choices = Shared.entries.filter { apart || it != Shared.SIGNINS }
            val several = Profiles.others.isNotEmpty() || Profiles.shared.isNotEmpty()
            if (several && !app.google.sync) SettingsGroup("Share between profiles") {
                for (s in choices) lookOf(s).let { l -> SwitchRow(l.icon, l.title, l.help, s in Profiles.shared) { on -> app.share(s, on) } }
            }
            // With sync on, a switch that's on everywhere could look like everything behind it travels too.
            if (several && app.google.sync) {
                val (stay, go) = choices.partition { it in Shared.STAYS }
                SettingsGroup("Share between profiles") {
                    Place(Icons.Rounded.Sync, "Synced to all your devices")
                    for (s in go) lookOf(s).let { l -> SwitchRow(l.icon, l.title, l.help, s in Profiles.shared) { on -> app.share(s, on) } }
                }
                SettingsGroup {
                    Place(Icons.Rounded.PhoneAndroid, "Stays on each device")
                    for (s in stay) lookOf(s).let { l ->
                        val on = s in Profiles.shared
                        SettingRow(
                            l.icon, l.title, subtitle = if (s == Shared.PAGES) "Your other devices don't get them" else "You sign in on each device",
                            onTap = { app.share(s, !on) }, help = l.help, on = on,
                        ) { AppSwitch(on) { app.share(s, it) } }
                    }
                }
            }
            Kinds("Each has its own", listOf(Icons.Rounded.Settings to "Settings", Icons.Rounded.Home to "Home page", Icons.Rounded.Tab to "Open tabs", Icons.Rounded.Extension to "Extensions") +
                if (several) emptyList() else choices.filter { it != Shared.SHORTCUTS }.map { s -> lookOf(s).let { it.icon to it.title } })
            Kinds("Always shared", listOfNotNull(
                Icons.Rounded.Download to "Downloads", Icons.Rounded.CloudSync to "Sync and backup", if (apart) null else Icons.Rounded.Password to "Site sign-ins",
            ))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

/** Where the things under it are kept. */
@Composable
private fun Place(icon: ImageVector, text: String) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(cs.secondaryContainer).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = cs.onSecondaryContainer) }
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = cs.onSecondaryContainer)
    }
}

@Composable
private fun OpenProfile(p: BrowserProfile, onEdit: () -> Unit) {
    val own = Color(p.color)
    val ink = Color(Ink.onAccent(p.color))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(own, lerp(own, Color.Black, 0.3f)))).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(ink.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Icon(faceIcon(p.face), null, Modifier.size(40.dp), tint = ink)
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.headlineSmall, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onEdit) { Icon(Icons.Rounded.Edit, "Edit profile", tint = ink) }
    }
}

@Composable
private fun ProfileRow(p: BrowserProfile, onOpen: () -> Unit, onEdit: () -> Unit) {
    SettingRow(null, p.name, onTap = onOpen, art = { ProfileFace(p, 44.dp) }) {
        IconButton(onEdit) { Icon(Icons.Rounded.Edit, "Edit ${p.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Kinds(title: String, list: List<Pair<ImageVector, String>>, modifier: Modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), back: Color = App.colors.pill) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Text(title, Modifier.padding(start = 12.dp, top = 6.dp, bottom = 10.dp), style = MaterialTheme.typography.titleSmall, color = cs.primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((icon, name) in list) Row(
                Modifier.clip(CircleShape).background(back).padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(name, style = MaterialTheme.typography.labelLarge, color = cs.onSurface)
            }
        }
    }
}

/** One of a backup's profiles to start with after the restore. */
@Composable
internal fun ProfileChoice(p: BrowserProfile, detail: String, on: Boolean, onPick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val back by animateColorAsState(if (on) cs.primaryContainer else cs.surfaceContainerHighest, Motion.fade(), label = "back")
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(18.dp)).background(back)
            .then(if (on) Modifier.border(1.5.dp, cs.primary, RoundedCornerShape(18.dp)) else Modifier)
            .selectable(on, role = Role.RadioButton, onClick = onPick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileFace(p, 38.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.titleSmall, color = if (on) cs.onPrimaryContainer else cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = if (on) cs.onPrimaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        PopVisible(on) { Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = cs.primary) }
    }
}

/** The other profiles on the lock screen, so a locked one doesn't keep the rest of the house out. */
@Composable
internal fun OtherProfiles() {
    val app = LocalApp.current
    if (Profiles.others.isEmpty()) return
    Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        for (p in Profiles.others.take(4)) Column(
            Modifier.width(68.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClickLabel = "Switch to ${p.name}") { app.switchLocked(p.id) }.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProfileFace(p, 46.dp)
            Text(p.name, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Like [switchProfile], without a question that would open under the lock. */
private fun AppState.switchLocked(id: String) {
    model.saveLayoutNow()
    Profiles.openNext(activity, id)
    restartApp()
}
