package com.zr.securify.ui

import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.animation.core.tween
import com.zr.securify.core.colors
import com.zr.securify.core.BaseTheme
import com.zr.securify.data.LookSide
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CallToAction
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatColorReset
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.zr.securify.core.Accents
import com.zr.securify.core.App
import com.zr.securify.core.LocalBaseTheme
import com.zr.securify.core.Painted
import com.zr.securify.core.backOf
import com.zr.securify.core.baseThemeOf
import com.zr.securify.core.darkFor
import com.zr.securify.core.inkOf
import com.zr.securify.core.isTablet
import com.zr.securify.data.AreaStyle
import com.zr.securify.data.Ink
import com.zr.securify.data.Looks
import com.zr.securify.data.ThemeArea
import com.zr.securify.data.ThemeLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Opens the studio on the theme in use. [saved] is the saved theme it changes, or null to make a new one. */
fun AppState.openThemeStudio(saved: ThemeLook? = null) = ui.launch { ui.screen<Unit>(Enter.BOTTOM) { ThemeStudio(saved) } }

internal val ThemeArea.icon: ImageVector
    get() = when (this) {
        ThemeArea.TABS -> Icons.Rounded.Tab
        ThemeArea.ADDRESS -> Icons.Rounded.Lock
        ThemeArea.BOOKBAR -> Icons.Rounded.Star
        ThemeArea.BOTTOM -> Icons.Rounded.CallToAction
        ThemeArea.SWITCHER -> Icons.Rounded.GridView
        ThemeArea.MENU -> Icons.Rounded.Menu
        ThemeArea.DOWNLOADS -> Icons.Rounded.Download
        ThemeArea.LIBRARY -> Icons.Rounded.Bookmarks
        ThemeArea.SETTINGS -> Icons.Rounded.Settings
        ThemeArea.NOTICE -> Icons.Rounded.Notifications
    }

/**
 * Colours and pictures for every part of the app, on a small working model of the
 * browser. Everything is tried on the model first and goes on the real app when the
 * finger lifts, so a drag never has to redraw the whole browser.
 */
@Composable
private fun OverlayScope.ThemeStudio(saved: ThemeLook?) {
    val app = LocalApp.current
    val start = remember { app.settings.currentLook() }
    var look by remember { mutableStateOf(start) }
    // Which version is being changed. It starts as the one the app is showing.
    val darkNow = darkFor(app.settings.themeMode)
    var night by remember { mutableStateOf(darkNow) }
    // The part being changed; null is the whole app.
    var area by remember { mutableStateOf<ThemeArea?>(null) }
    // A drag's callbacks can outlive the frame they were made in, so they read the state, never a copy.
    fun commit() { if (!look.sameAs(app.settings.currentLook())) app.wear(look) }
    fun side() = look.side(night)
    fun setSide(s: LookSide) { look = look.with(night, s) }
    fun style(a: ThemeArea, dark: Boolean = night) = look.side(dark).areas[a] ?: AreaStyle()
    fun put(a: ThemeArea, s: AreaStyle) = side().let { setSide(it.copy(areas = if (s.plain) it.areas - a else it.areas + (a to s))) }
    DisposableEffect(Unit) { onDispose { app.tidyThemePictures() } }

    @Composable
    fun baseOf(dark: Boolean): BaseTheme {
        val still by remember(dark) { derivedStateOf { look.side(dark).areas.mapValues { it.value.still() } } }
        val accent = look.side(dark).colors
        return remember(accent, dark, still) { baseThemeOf(accent, dark, still) { look.side(dark).areas } }
    }
    val base = baseOf(night)

    val controls: @Composable (Modifier) -> Unit = { m ->
        Column(m.verticalScroll(rememberScrollState())) {
            LookCarousel(look) { look = it; commit() }
            Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                Segments(
                    listOf(false to "Light", true to "Dark"), night,
                    mapOf(false to Icons.Rounded.LightMode, true to Icons.Rounded.DarkMode),
                ) { night = it }
            }
            AreaChips(area, side()) { area = it }
            AnimatedContent(
                area to night, transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "part",
            ) { (a, dark) ->
                // The version fading out must not be drawn, or changed, with the other one's colours.
                if (a == null) WholeApp(look.side(dark), dark, { look = look.with(dark, it) }, ::commit) {
                    look = look.with(dark, Looks.mate(look.side(!dark), dark))
                    commit()
                }
                else PartControls(a, style(a), base.backOf(a), base.inkOf(a), { put(a, it) }, ::commit) {
                    val s = style(a)
                    setSide(side().copy(areas = ThemeArea.entries.associateWith { s }))
                    commit()
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
    val model: @Composable (Modifier) -> Unit = { m ->
        AnimatedContent(night, transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(320)) }, contentAlignment = Alignment.Center, label = "version") { dark ->
            val b = baseOf(dark)
            CompositionLocalProvider(LocalBaseTheme provides b) {
                Painted(b.colors, b.scheme) {
                    Model(area, m, { area = it }, { style(it, dark) }, { a, s -> if (dark == night) put(a, s) }, ::commit)
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 720.dp
        Column(Modifier.fillMaxSize()) {
            ScreenTopBar("Theme studio", { close() }) {
                IconButton({ look = start; commit() }, enabled = !look.sameAs(start)) { Icon(Icons.AutoMirrored.Rounded.Undo, "Undo everything") }
                FilledTonalButton({
                    if (saved == null) app.ui.launch { app.saveLook(look) }
                    else {
                        app.settings.update { savedLooks = savedLooks.map { if (it.id == saved.id) look.copy(id = it.id, name = it.name) else it } }
                        app.ui.notify("${saved.name} saved", Icons.Rounded.Check, tone = NoticeTone.GOOD)
                    }
                }, Modifier.padding(start = 4.dp, end = 12.dp)) { Text("Save") }
            }
            if (wide) Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight().padding(24.dp).navigationBarsPadding(), contentAlignment = Alignment.Center) { model(Modifier) }
                controls(Modifier.width(400.dp).fillMaxHeight())
            } else {
                Box(Modifier.fillMaxWidth().height((this@BoxWithConstraints.maxHeight * 0.42f)).padding(vertical = 8.dp), contentAlignment = Alignment.Center) { model(Modifier) }
                controls(Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}

/** Which part to change. A dot marks the ones with a style of their own. */
@Composable
private fun AreaChips(area: ThemeArea?, look: LookSide, onPick: (ThemeArea?) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scroll = rememberScrollState()
    // Where each chip's middle is along the strip.
    val middles = remember { HashMap<ThemeArea?, Float>() }
    val strip = remember { BringIntoViewRequester() }
    var first by remember { mutableStateOf(true) }
    // A part can be picked on the model too, so its chip slides to the middle, and the
    // strip comes back if the controls were scrolled past it.
    LaunchedEffect(area) {
        if (first) { first = false; return@LaunchedEffect }
        launch { strip.bringIntoView() }
        middles[area]?.let { scroll.animateScrollTo((it - scroll.viewportSize / 2f).roundToInt().coerceIn(0, scroll.maxValue), Motion.move()) }
    }
    Row(
        Modifier.fillMaxWidth().bringIntoViewRequester(strip).horizontalScroll(scroll).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (a in listOf<ThemeArea?>(null) + ThemeArea.entries) {
            val on = a == area
            val back by animateColorAsState(if (on) cs.primary else App.colors.pill, Motion.fade(), label = "back")
            val corner by animateDpAsState(if (on) 14.dp else 22.dp, Motion.lively(), label = "corner")
            val ink = if (on) cs.onPrimary else cs.onSurface
            Row(
                Modifier.onGloballyPositioned { middles[a] = it.positionInParent().x + it.size.width / 2f }
                    .height(44.dp).clip(RoundedCornerShape(corner.coerceIn(0.dp, 22.dp))).background(back)
                    .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPick(a) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(a?.icon ?: Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp), tint = ink)
                Spacer(Modifier.width(8.dp))
                Text(a?.label ?: "Whole app", style = MaterialTheme.typography.labelLarge, color = ink)
                if (a != null && a in look.areas) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(7.dp).background(if (on) cs.onPrimary else cs.primary, CircleShape))
                }
            }
        }
    }
}

/** One colour for everything, the accent, and starting over from the other version. */
@Composable
private fun WholeApp(look: LookSide, dark: Boolean, set: (LookSide) -> Unit, commit: () -> Unit, onMatch: () -> Unit) {
    var mixing by remember { mutableStateOf<String?>(null) }
    Column {
        SettingsGroup("Base colour") {
            SettingsTile {
                val now = look.areas[ThemeArea.ADDRESS]?.color
                Swatches(
                    Bases, now, auto = look.areas.isEmpty(), mixing = mixing == "base",
                    onAuto = { set(look.copy(areas = emptyMap())); mixing = null; commit() },
                    onMix = { mixing = if (mixing == "base") null else "base" },
                ) { set(look.copy(areas = Looks.spread(it))); commit() }
                Mixer(mixing == "base", now ?: Bases.first(), { set(look.copy(areas = Looks.spread(it))) }, commit)
            }
        }
        SettingsGroup("Accent") {
            SettingsTile {
                fun own(c: Int) = look.copy(accent = 0, primary = c, secondary = turned(c))
                AccentPicker(if (look.primary == null) look.accent else -1) { set(look.copy(accent = it, primary = null, secondary = null)); commit() }
                Spacer(Modifier.height(12.dp))
                MixButton(mixing == "accent", look.primary) { mixing = if (mixing == "accent") null else "accent" }
                Mixer(mixing == "accent", look.colors.primary.toArgb(), { set(own(it)) }, commit)
            }
        }
        SettingsGroup { SettingRow(Icons.Rounded.AutoFixHigh, if (dark) "Match the light version" else "Match the dark version", onTap = onMatch) }
    }
}

/** A mate for a mixed accent: the same colour a short way round the wheel. */
private fun turned(c: Int): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c, hsv)
    hsv[0] = (hsv[0] + 42f) % 360f
    return android.graphics.Color.HSVToColor(hsv)
}

private fun c(v: Long) = v.toInt()
internal val Bases = listOf(
    c(0xFF11162A), c(0xFF10292E), c(0xFF17281D), c(0xFF2C1534), c(0xFF301A1C), c(0xFF1C1C1E), c(0xFF000000),
    c(0xFFDDE8FF), c(0xFFDDF4F4), c(0xFFE2F3DF), c(0xFFFFEDF3), c(0xFFF9EBD6), c(0xFFFFFBE0), c(0xFFFFFFFF),
)
internal val Inks = listOf(
    Ink.LIGHT, Ink.DARK, c(0xFFFFE9C7), c(0xFFCFE3FF), c(0xFFD7F5DF), c(0xFFFFD6E0), c(0xFF1B2F66), c(0xFF4A1230),
)

/** Round colours to tap: leave it to the app, a few picks, and mixing your own. */
@Composable
internal fun Swatches(colors: List<Int>, picked: Int?, auto: Boolean, mixing: Boolean, onAuto: () -> Unit, onMix: () -> Unit, onPick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    @Composable
    fun Spot(on: Boolean, label: String, tap: () -> Unit, back: Modifier, content: @Composable BoxScope.() -> Unit) {
        val corner by animateDpAsState(if (on) 13.dp else 22.dp, Motion.lively(), label = "corner")
        val shape = RoundedCornerShape(corner.coerceIn(0.dp, 22.dp))
        Box(
            Modifier.size(44.dp).clip(shape).then(back).border(if (on) 3.dp else 1.dp, if (on) cs.primary else cs.outlineVariant, shape)
                .clickable(onClickLabel = label) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); tap() },
            contentAlignment = Alignment.Center, content = content,
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Spot(auto, "Automatic", onAuto, Modifier.background(cs.surfaceContainerHighest)) { Icon(Icons.Rounded.FormatColorReset, "Automatic", Modifier.size(20.dp), tint = cs.onSurface) }
        for (v in colors) Spot(!auto && v == picked, "Use this colour", { onPick(v) }, Modifier.background(Color(v))) {
            PopVisible(!auto && v == picked) { Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = Color(Ink.on(v))) }
        }
        Spot(mixing || (!auto && picked != null && picked !in colors), "Mix a colour", onMix, Modifier.background(Rainbow)) {
            Icon(Icons.Rounded.Colorize, "Mix a colour", Modifier.size(20.dp), tint = Color.White)
        }
    }
}

private val Rainbow = Brush.sweepGradient((0..6).map { Color.hsv((it * 60f) % 360f, 0.75f, 0.9f) })

@Composable
private fun MixButton(open: Boolean, own: Int?, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.clip(CircleShape).background(if (open || own != null) cs.secondaryContainer else cs.surfaceContainerHighest)
            .clickable(onClick = onTap).padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp).clip(CircleShape).then(if (own != null) Modifier.background(Color(own)) else Modifier.background(Rainbow)))
        Spacer(Modifier.width(10.dp))
        Text("Mix your own", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun Mixer(open: Boolean, color: Int, onChange: (Int) -> Unit, onDone: () -> Unit) {
    AnimatedVisibility(open, enter = expandVertically(Motion.move()) + fadeIn(Motion.fade()), exit = shrinkVertically(Motion.move()) + fadeOut(Motion.fade())) {
        Box(Modifier.padding(top = 14.dp)) { ColorBoard(color, onChange, onDone) }
    }
}

/** One part's background, text and accent. */
@Composable
private fun PartControls(
    area: ThemeArea, style: AreaStyle, back: Color, ink: Color,
    set: (AreaStyle) -> Unit, commit: () -> Unit, onEverywhere: () -> Unit,
) {
    val app = LocalApp.current
    var mixing by remember(area) { mutableStateOf<String?>(null) }
    fun mix(what: String) { mixing = if (mixing == what) null else what }
    fun pick() = app.ui.launch {
        val path = app.photos.pickAndKeep("theme", 2048) ?: return@launch
        val tone = withContext(Dispatchers.IO) {
            runCatching {
                val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 16 }
                android.graphics.BitmapFactory.decodeFile(path, o)?.let { averageColor(it) }
            }.getOrNull()
        }
        set(style.copy(image = path, tone = tone, scale = 1f, x = 0f, y = 0f, shade = 0.3f))
        commit()
    }
    Column(Modifier.animateContentSize(Motion.move())) {
        SettingsGroup("Background") {
            SettingsTile {
                Swatches(
                    Bases, if (style.image == null) style.color else null,
                    auto = style.color == null && style.image == null, mixing = mixing == "back",
                    onAuto = { set(style.copy(color = null, image = null, tone = null)); mixing = null; commit() },
                    onMix = { mix("back") },
                ) { set(style.copy(color = it, image = null, tone = null)); commit() }
                Mixer(mixing == "back", style.color ?: back.toArgb(), { set(style.copy(color = it, image = null, tone = null)) }, commit)
            }
            if (style.image == null) SettingRow(Icons.Rounded.AddPhotoAlternate, "Use a picture", onTap = { pick() })
            else {
                SettingRow(Icons.Rounded.Image, "Picture", "Pinch and drag it above", on = true) {
                    IconButton({ pick() }) { Icon(Icons.Rounded.AddPhotoAlternate, "Choose another") }
                    IconButton({ set(style.copy(image = null, tone = null)); commit() }) { Icon(Icons.Rounded.DeleteOutline, "Remove picture") }
                }
                SettingsTile {
                    Dial("Zoom", style.scale, 1f..AreaStyle.MAX_SCALE, "%.1fx".format(style.scale), { set(style.copy(scale = it)) }, commit)
                    Dial("Dim", style.shade, 0f..0.85f, "${(style.shade * 100).toInt()}%", { set(style.copy(shade = it)) }, commit)
                }
            }
        }
        SettingsGroup("Text and icons") {
            SettingsTile {
                Swatches(
                    Inks, style.ink, auto = style.ink == null, mixing = mixing == "ink",
                    onAuto = { set(style.copy(ink = null)); mixing = null; commit() }, onMix = { mix("ink") },
                ) { set(style.copy(ink = it)); commit() }
                Mixer(mixing == "ink", style.ink ?: ink.toArgb(), { set(style.copy(ink = it)) }, commit)
                AnimatedVisibility(style.ink != null && Ink.contrast(style.ink, back.toArgb()) < 3.0) {
                    Text(
                        "Hard to read on this background", Modifier.padding(top = 10.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        SettingsGroup("Buttons and highlights") {
            SettingsTile {
                Swatches(
                    Accents.all.map { it.primary.toArgb() }, style.accent, auto = style.accent == null, mixing = mixing == "accent",
                    onAuto = { set(style.copy(accent = null)); mixing = null; commit() }, onMix = { mix("accent") },
                ) { set(style.copy(accent = it)); commit() }
                Mixer(mixing == "accent", style.accent ?: App.colors.primary.toArgb(), { set(style.copy(accent = it)) }, commit)
            }
        }
        if (!style.plain) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ set(AreaStyle()); mixing = null; commit() }) { Text("Reset this part") }
            TextButton(onEverywhere) { Text("Use everywhere") }
        }
    }
}

@Composable
private fun Dial(label: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(52.dp), style = MaterialTheme.typography.labelLarge)
        Slider(value, onChange, Modifier.weight(1f), valueRange = range, onValueChangeFinished = onDone)
        Text(shown, Modifier.width(48.dp).padding(start = 10.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

// ---- The model -------------------------------------------------------------------

/** A small browser drawn in the colours being tried. Tap a part to change it; pinch and drag to frame its picture. */
@Composable
private fun Model(
    area: ThemeArea?, modifier: Modifier, onPick: (ThemeArea) -> Unit,
    styleOf: (ThemeArea) -> AreaStyle, put: (ThemeArea, AreaStyle) -> Unit, commit: () -> Unit,
) {
    val sizes = remember { mutableStateMapOf<ThemeArea, IntSize>() }
    val image = rememberThemeImage(area?.let { styleOf(it).image })
    val tablet = isTablet()
    // Holds every part in place while the scene behind it changes.
    val part: @Composable (ThemeArea, Modifier, @Composable BoxScope.() -> Unit) -> Unit = { a, m, content ->
        val on = a == area
        val ring by animateDpAsState(if (on) 2.5.dp else 0.dp, Motion.fade(), label = "ring")
        ThemedArea(a) {
            Box(m.onSizeChanged { sizes[a] = it }.areaBackground(a).clickable { onPick(a) }) {
                content()
                if (ring > 0.1.dp) Box(Modifier.matchParentSize().border(ring.coerceAtLeast(0.dp), MaterialTheme.colorScheme.primary))
            }
        }
    }
    val frame = RoundedCornerShape(26.dp)
    Box(
        modifier.aspectRatio(if (tablet) 1.25f else 0.62f, matchHeightConstraintsFirst = !tablet)
            .shadow(14.dp, frame).clip(frame)
            .pointerInput(area, image) {
                val a = area ?: return@pointerInput
                val pic = image ?: return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var past = false
                    var gone = Offset.Zero
                    var grown = 1f
                    do {
                        val e = awaitPointerEvent()
                        val pan = e.calculatePan()
                        val zoom = e.calculateZoom()
                        if (!past) {
                            gone += pan
                            grown *= zoom
                            // A still finger is a tap, which picks a part instead.
                            past = gone.getDistance() > viewConfiguration.touchSlop || kotlin.math.abs(grown - 1f) > 0.03f
                        }
                        if (past) {
                            val s = sizes[a]
                            if (s != null && s.width > 0 && s.height > 0) {
                                put(a, styleOf(a).nudged(zoom, pan.x, pan.y, pic.width, pic.height, s.width.toFloat(), s.height.toFloat()))
                            }
                            e.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (e.changes.any { it.pressed })
                    if (past) commit()
                }
            },
    ) {
        val scene = when (area) {
            ThemeArea.SWITCHER, ThemeArea.SETTINGS, ThemeArea.MENU, ThemeArea.DOWNLOADS, ThemeArea.LIBRARY -> area
            else -> null
        }
        AnimatedContent(scene, transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "scene") { s ->
            when (s) {
                ThemeArea.SWITCHER -> part(ThemeArea.SWITCHER, Modifier.fillMaxSize()) { ModelTabs() }
                ThemeArea.SETTINGS -> part(ThemeArea.SETTINGS, Modifier.fillMaxSize()) { ModelSettings() }
                null -> ModelBrowser(tablet, part)
                else -> Box(Modifier.fillMaxSize()) {
                    ModelBrowser(tablet, part, notice = false)
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
                    val sheet = if (tablet) Modifier.align(Alignment.CenterEnd).padding(8.dp).fillMaxHeight().fillMaxWidth(0.46f).clip(RoundedCornerShape(20.dp))
                    else Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.72f).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    part(s, sheet) {
                        when (s) {
                            ThemeArea.MENU -> ModelMenu()
                            ThemeArea.DOWNLOADS -> ModelDownloads()
                            else -> ModelBookmarks()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Mark(icon: ImageVector, size: Dp = 16.dp, tint: Color = MaterialTheme.colorScheme.onSurface) = Icon(icon, null, Modifier.size(size), tint = tint)

@Composable
private fun ModelBrowser(
    tablet: Boolean, part: @Composable (ThemeArea, Modifier, @Composable BoxScope.() -> Unit) -> Unit, notice: Boolean = true,
) {
    val base = LocalBaseTheme.current
    val c = App.colors
    val bg = MaterialTheme.colorScheme.background
    Column(Modifier.fillMaxSize()) {
        part(ThemeArea.TABS, Modifier.fillMaxWidth().height(34.dp)) {
            Row(Modifier.fillMaxSize().padding(start = 10.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.fillMaxHeight().background(base.backOf(ThemeArea.ADDRESS), RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Mark(Icons.Rounded.Home, 13.dp, base.inkOf(ThemeArea.ADDRESS))
                    Text("  New tab", style = MaterialTheme.typography.labelSmall, color = base.inkOf(ThemeArea.ADDRESS), maxLines = 1)
                }
                Text("   News", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Spacer(Modifier.width(12.dp))
                Mark(Icons.Rounded.Add, 15.dp)
            }
        }
        part(ThemeArea.ADDRESS, Modifier.fillMaxWidth().height(44.dp)) {
            Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mark(Icons.Rounded.Shield, tint = MaterialTheme.colorScheme.primary)
                Row(
                    Modifier.weight(1f).height(28.dp).background(App.colors.pill, CircleShape).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Mark(Icons.Rounded.Lock, 12.dp)
                    Text("  example.com", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                Mark(Icons.Rounded.MoreVert)
            }
        }
        part(ThemeArea.BOOKBAR, Modifier.fillMaxWidth().height(26.dp)) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((i, t) in listOf(Icons.Rounded.Folder to "Work", Icons.Rounded.Public to "Wiki", Icons.Rounded.Public to "Mail")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Mark(i, 12.dp, MaterialTheme.colorScheme.primary)
                        Text(" $t", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().weight(1f).background(Brush.linearGradient(listOf(lerp(bg, c.primary, 0.14f), bg, lerp(bg, c.secondary, 0.14f)))),
        ) {
            Row(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (i in 0..3) Box(Modifier.size(34.dp).background(lerp(c.primary, c.secondary, i / 3f), RoundedCornerShape(12.dp)))
            }
            if (notice) part(ThemeArea.NOTICE, Modifier.padding(10.dp).fillMaxWidth().shadow(6.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mark(Icons.Rounded.CheckCircle, 20.dp, MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Photo saved", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    Text("Open", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        // Tablets have no bottom bar, but the strip behind the phone's own buttons still takes its colour.
        part(ThemeArea.BOTTOM, Modifier.fillMaxWidth().height(if (tablet) 26.dp else 44.dp)) {
            if (!tablet) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Mark(Icons.AutoMirrored.Rounded.ArrowBack)
                Mark(Icons.Rounded.Home)
                Box(Modifier.size(40.dp, 26.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
                    Mark(Icons.Rounded.Add, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Mark(Icons.Rounded.GridView)
                Mark(Icons.Rounded.MoreVert)
            }
        }
    }
}

@Composable
private fun ModelPage(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.padding(start = 2.dp, bottom = 2.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1)
        content()
    }
}

@Composable
private fun ModelTabs() = ModelPage("3 tabs") {
    val cs = MaterialTheme.colorScheme
    for (pair in listOf(listOf("Home", "News"), listOf("Mail", ""))) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (t in pair) if (t.isEmpty()) Spacer(Modifier.weight(1f)) else Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(App.colors.card)) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Mark(Icons.Rounded.Public, 12.dp, cs.primary)
                Text(" $t", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                Mark(Icons.Rounded.Close, 12.dp)
            }
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(cs.primaryContainer, cs.secondaryContainer))))
        }
    }
}

@Composable
private fun ModelSettings() = ModelPage("Settings") {
    val c = App.colors
    val tiles = listOf(Icons.Rounded.AutoAwesome to "Appearance", Icons.Rounded.Shield to "Security", Icons.Rounded.Download to "Downloads", Icons.Rounded.Public to "Network")
    for (pair in tiles.chunked(2).withIndex()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((j, t) in pair.value.withIndex()) Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(c.pill).padding(10.dp)) {
            val tone = c.tone(pair.index * 2 + j)
            Box(Modifier.size(26.dp).background(tone, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) { Mark(t.first, 14.dp, Color(Ink.onAccent(tone.toArgb()))) }
            Text(t.second, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.pill).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Block ads", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
        Box(Modifier.size(34.dp, 20.dp).background(MaterialTheme.colorScheme.primary, CircleShape).padding(3.dp), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.size(14.dp).background(MaterialTheme.colorScheme.onPrimary, CircleShape))
        }
    }
}

@Composable
private fun ModelMenu() = ModelPage("Menu") {
    val cs = MaterialTheme.colorScheme
    val icons = listOf(Icons.Rounded.Add, Icons.Rounded.Star, Icons.Rounded.Download, Icons.Rounded.Bookmarks, Icons.Rounded.Shield, Icons.Rounded.Apps, Icons.Rounded.Public, Icons.Rounded.Settings)
    for ((r, four) in icons.chunked(4).withIndex()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for ((i, icon) in four.withIndex()) {
            val on = r == 1 && i == 0
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(38.dp).background(if (on) cs.primary else cs.surfaceContainerHighest, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    Mark(icon, 18.dp, if (on) cs.onPrimary else cs.onSurface)
                }
                Box(Modifier.padding(top = 6.dp).size(26.dp, 4.dp).background(cs.onSurface.copy(alpha = 0.4f), CircleShape))
            }
        }
    }
}

@Composable
private fun RowScope.Lines(title: String, sub: String) = Column(Modifier.weight(1f)) {
    Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
}

@Composable
private fun ModelDownloads() = ModelPage("Downloads") {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(App.colors.pill).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).background(cs.primaryContainer, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { Mark(Icons.Rounded.Movie, 17.dp, cs.onPrimaryContainer) }
            Spacer(Modifier.width(10.dp))
            Lines("Holiday.mp4", "2 min left")
            Text("62%", style = MaterialTheme.typography.titleSmall, color = cs.primary)
        }
        // Still, since a picture of a download doesn't need to keep the phone busy.
        WavyProgress(0.62f, Modifier.padding(top = 6.dp), moving = false)
    }
    for ((icon, name) in listOf(Icons.Rounded.Image to "Photo.jpg", Icons.Rounded.SmartDisplay to "Clip.webm")) Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).background(cs.secondaryContainer, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { Mark(icon, 17.dp, cs.onSecondaryContainer) }
        Spacer(Modifier.width(10.dp))
        Lines(name, "4 MB")
        Mark(Icons.Rounded.MoreVert)
    }
}

@Composable
private fun ModelBookmarks() = ModelPage("Bookmarks") {
    val cs = MaterialTheme.colorScheme
    for ((icon, name, sub) in listOf(
        Triple(Icons.Rounded.Folder, "Recipes", "12 inside"), Triple(Icons.Rounded.Public, "Wikipedia", "wikipedia.org"), Triple(Icons.Rounded.Public, "Weather", "example.com"),
    )) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(App.colors.pill).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Mark(icon, 20.dp, cs.primary)
        Spacer(Modifier.width(10.dp))
        Lines(name, sub)
    }
}
