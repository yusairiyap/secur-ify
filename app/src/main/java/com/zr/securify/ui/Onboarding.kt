package com.zr.securify.ui

import android.app.role.RoleManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.SwipeDown
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zr.securify.R
import com.zr.securify.core.App
import com.zr.securify.core.SearchEngines
import com.zr.securify.core.isTablet
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.sin

/** The setup guide: for new people on the first start, and again from the About page. */
fun AppState.openSetupGuide() = ui.launch { ui.screen<Unit>(Enter.FADE) { SetupGuide() } }

private enum class Step { WELCOME, LOOK, LAYOUT, PRIVACY, SEARCH, READY }

@Composable
private fun OverlayScope.SetupGuide() {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    val c = App.colors
    val steps = Step.entries
    val pager = rememberPagerState { steps.size }
    val run = rememberCoroutineScope()
    fun go(to: Int) { run.launch { pager.animateScrollToPage(to.coerceIn(0, steps.lastIndex), animationSpec = tween(420)) } }
    // Leaving in any way counts as seen, so it never comes back on its own.
    DisposableEffect(Unit) { onDispose { if (!app.settings.onboarded) app.settings.update { onboarded = true } } }
    BackHandler(enabled = pager.currentPage > 0) { go(pager.currentPage - 1) }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(cs.background, c.primary, 0.16f), cs.background, lerp(cs.background, c.secondary, 0.1f))))) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(pager.currentPage < steps.lastIndex, enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
                    TextButton({ close() }) { Text("Skip") }
                }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1) { i ->
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        // Each step eases back and fades as it slides away.
                        val far = ((pager.currentPage - i) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                        alpha = 1f - far * 0.6f
                        scaleX = 1f - far * 0.1f
                        scaleY = 1f - far * 0.1f
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    when (steps[i]) {
                        Step.WELCOME -> Welcome(pager.currentPage == i)
                        Step.LOOK -> LookStep()
                        Step.LAYOUT -> LayoutStep()
                        Step.PRIVACY -> PrivacyStep()
                        Step.SEARCH -> SearchStep()
                        Step.READY -> Ready(pager.currentPage == i)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Dots(steps.size, pager.currentPage, Modifier.weight(1f))
                val last = pager.currentPage == steps.lastIndex
                Button({ if (last) close() else go(pager.currentPage + 1) }, Modifier.heightIn(min = 56.dp)) {
                    AnimatedContent(
                        when { last -> "Start browsing"; pager.currentPage == 0 -> "Get started"; else -> "Next" },
                        transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "next",
                    ) { Text(it, style = MaterialTheme.typography.titleMedium) }
                    Spacer(Modifier.width(10.dp))
                    Icon(if (last) Icons.Rounded.RocketLaunch else Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(20.dp))
                }
            }
        }
    }
}

/** Where you are: the current dot stretches into a bar. */
@Composable
private fun Dots(count: Int, at: Int, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0 until count) {
            val wide by animateDpAsState(if (i == at) 28.dp else 9.dp, Motion.lively(), label = "dot")
            val color by animateColorAsState(if (i <= at) cs.primary else cs.outlineVariant, Motion.fade(), label = "dotColor")
            Box(Modifier.size(wide.coerceAtLeast(0.dp), 9.dp).background(color, CircleShape))
        }
    }
}

/** A step's title over its content, scrolling when the screen is short. */
@Composable
private fun StepPage(title: String, line: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        if (line != null) {
            Text(
                line, Modifier.padding(horizontal = 32.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(20.dp))
        content()
    }
}

/** A soft shape with [petals] bumps that slowly turns, with something in the middle. */
@Composable
private fun Bloom(moving: Boolean, petals: Int, picture: Painter, pictureSize: Dp = 84.dp) {
    val c = App.colors
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(moving) { if (moving) pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 220f)) else pop.snapTo(0.8f) }
    // Only turns while its step is on screen.
    val spin = if (!moving) remember { androidx.compose.runtime.mutableFloatStateOf(0f) } else rememberInfiniteTransition(label = "bloom").animateFloat(
        0f, 1f, infiniteRepeatable(tween(26000, easing = LinearEasing)), label = "turn",
    )
    val breath = if (!moving) remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) } else rememberInfiniteTransition(label = "breath").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "breath",
    )
    Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
            fun flower(r: Float, depth: Float, turn: Float): Path = Path().apply {
                val n = 180
                for (i in 0..n) {
                    val a = i * 2 * PI / n
                    val rr = r * (1f + depth * cos(a * petals).toFloat())
                    val x = center.x + rr * cos(a + turn).toFloat()
                    val y = center.y + rr * sin(a + turn).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            val turn = (spin.value * 2 * PI).toFloat()
            val b = breath.value
            drawPath(flower(size.minDimension * (0.40f + 0.03f * b), 0.09f, -turn), Brush.linearGradient(listOf(c.secondary, c.primary)), alpha = 0.22f)
            drawPath(flower(size.minDimension * 0.33f, 0.07f + 0.03f * b, turn), Brush.linearGradient(listOf(c.primary, c.secondary)))
        }
        Icon(picture, null, Modifier.size(pictureSize).graphicsLayer { scaleX = pop.value; scaleY = pop.value }, tint = Color.White)
    }
}

@Composable
private fun Welcome(moving: Boolean) {
    val app = LocalApp.current
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Bloom(moving, 9, painterResource(R.drawable.ic_mark), 104.dp)
        Spacer(Modifier.height(20.dp))
        Text("secur-ify", style = MaterialTheme.typography.displaySmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        Text(
            "Private browsing, your way", Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        Text("Coming back?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ app.googleSignIn() }, enabled = app.google.busy == null) {
                Icon(Icons.Rounded.CloudDownload, null, Modifier.size(18.dp))
                Text(app.google.busy ?: "Google Drive", Modifier.padding(start = 8.dp))
            }
            FilledTonalButton({ app.restoreBackupFile() }) {
                Icon(Icons.Rounded.FileOpen, null, Modifier.size(18.dp))
                Text("Backup file", Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun LookStep() {
    val app = LocalApp.current
    StepPage("Pick a look") {
        LookCarousel(side = 24.dp)
        Box(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) { ModeCards(app.settings.themeMode) { v -> app.settings.update { themeMode = v } } }
        TextButton({ app.openThemeStudio() }) { Text("Make your own") }
    }
}

/** A drawing to choose, with its name under it. */
@Composable
private fun PictureChoice(label: String, on: Boolean, modifier: Modifier, onPick: () -> Unit, drawing: @Composable BoxScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val corner by animateDpAsState(if (on) 32.dp else 20.dp, Motion.lively(), label = "corner")
    val shape = RoundedCornerShape(corner.coerceIn(0.dp, 48.dp))
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(170.dp).clip(shape).background(App.colors.pill)
                .border(if (on) 3.dp else 1.dp, if (on) cs.primary else cs.outlineVariant, shape)
                .selectable(on, role = Role.RadioButton) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPick() }
                .padding(18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(cs.background), content = drawing)
            PopVisible(on, Modifier.align(Alignment.Center)) {
                Box(Modifier.size(40.dp).background(cs.primary, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, null, tint = cs.onPrimary) }
            }
        }
        Text(label, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall, color = if (on) cs.primary else cs.onSurface)
    }
}

@Composable
private fun LayoutStep() {
    val app = LocalApp.current
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    val tablet = isTablet()
    @Composable
    fun Bar(modifier: Modifier) = Box(modifier.background(cs.primary.copy(alpha = 0.75f)))
    StepPage(if (tablet) "Where should panels open?" else "Where should the buttons go?") {
        Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (tablet) {
                PictureChoice("On the right", s.sidePanels, Modifier.weight(1f), { s.update { sidePanels = true } }) {
                    Bar(Modifier.align(Alignment.CenterEnd).padding(6.dp).fillMaxHeight().fillMaxWidth(0.4f).clip(RoundedCornerShape(10.dp)))
                }
                PictureChoice("From the bottom", !s.sidePanels, Modifier.weight(1f), { s.update { sidePanels = false } }) {
                    Bar(Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.7f).fillMaxHeight(0.6f).clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)))
                }
            } else {
                PictureChoice("At the bottom", s.bottomBar, Modifier.weight(1f), { s.update { bottomBar = true } }) {
                    Box(Modifier.fillMaxWidth().height(16.dp).background(cs.onSurface.copy(alpha = 0.12f)))
                    Bar(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(24.dp))
                }
                PictureChoice("At the top", !s.bottomBar, Modifier.weight(1f), { s.update { bottomBar = false } }) {
                    Bar(Modifier.fillMaxWidth().height(24.dp))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BigSwitch(Icons.Rounded.SwipeDown, "Hide bars while scrolling", s.hideBarsOnScroll) { v -> s.update { hideBarsOnScroll = v }; if (!v) app.barsAway.clear() }
        }
    }
}

/** A whole card that switches on and off. */
@Composable
private fun BigSwitch(icon: ImageVector, title: String, on: Boolean, line: String? = null, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val back by animateColorAsState(if (on) cs.primaryContainer else App.colors.pill, Motion.fade(), label = "back")
    val corner by animateDpAsState(if (on) 32.dp else 20.dp, Motion.lively(), label = "corner")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(corner.coerceIn(0.dp, 48.dp))).background(back)
            .toggleable(on, role = Role.Switch) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(it) }
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingIcon(icon, on, 48.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (line != null) Text(line, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        AppSwitch(on, null)
    }
}

@Composable
private fun PrivacyStep() {
    val app = LocalApp.current
    val s = app.settings
    StepPage("Your protection") {
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BigSwitch(Icons.Rounded.Block, "Block ads and trackers", s.blockTrackers) { v -> s.update { blockTrackers = v }; app.model.applyNetwork() }
            BigSwitch(Icons.Rounded.Hub, "Tor in secure tabs", s.networkSecure == "tor", "Hides where you are. Slower") { v ->
                s.update { networkSecure = if (v) "tor" else "direct" }
                app.model.applyNetwork()
            }
            BigSwitch(Icons.Rounded.Fingerprint, "Fingerprint shield", s.fingerprintAllTabs, "Harder to recognise in every tab") { v ->
                s.update { fingerprintAllTabs = v }
                app.model.applyPrefs()
            }
        }
    }
}

@Composable
private fun SearchStep() {
    val app = LocalApp.current
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    StepPage("Search with") {
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (pair in SearchEngines.all.entries.toList().chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((key, engine) in pair) {
                    val on = s.searchEngine == key
                    val back by animateColorAsState(if (on) cs.primaryContainer else App.colors.pill, Motion.fade(), label = "back")
                    val corner by animateDpAsState(if (on) 36.dp else 20.dp, Motion.lively(), label = "corner")
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(corner.coerceIn(0.dp, 48.dp))).background(back)
                            .selectable(on, role = Role.RadioButton) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                s.update { searchEngine = key }
                            }
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // The logos are kept in the app: nothing is fetched before the person has chosen anything.
                        BrandBadge(key, 44.dp)
                        Text(engine.first, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun Ready(moving: Boolean) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Bloom(moving, 6, rememberVectorPainter(Icons.Rounded.Check))
        Text("You're all set", Modifier.padding(top = 12.dp, bottom = 20.dp), style = MaterialTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((icon, text) in listOf(
                Icons.Rounded.Swipe to "Swipe the address bar to change tabs",
                Icons.Rounded.SwipeDown to "Swipe it down for all tabs",
                Icons.Rounded.TouchApp to "Hold a link for more",
            )) Column(
                Modifier.weight(1f).height(132.dp).clip(RoundedCornerShape(24.dp)).background(App.colors.pill).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(icon, null, Modifier.size(28.dp), tint = cs.primary)
                Text(text, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            }
        }
        val roles = remember { app.activity.getSystemService(RoleManager::class.java) }
        if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_BROWSER) && !roles.isRoleHeld(RoleManager.ROLE_BROWSER)) {
            FilledTonalButton({ app.askDefaultBrowser(roles) }, Modifier.padding(top = 20.dp)) { Text("Make it my default browser") }
        }
    }
}

private fun AppState.askDefaultBrowser(roles: RoleManager) {
    val asked = runCatching { @Suppress("DEPRECATION") activity.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_BROWSER), 7301) }.isSuccess
    if (!asked) runCatching { activity.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
}
