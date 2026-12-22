package com.zr.securify.ui

import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.data.HeldText
import com.zr.securify.data.Languages
import com.zr.securify.data.Settings
import com.zr.securify.data.ThemeArea
import com.zr.securify.data.TranslateWire
import com.zr.securify.data.Translated
import com.zr.securify.web.TabHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

/** Whether the menus of [tab]'s pages offer translating. */
fun AppState.canTranslate(tab: BrowserTab): Boolean = settings.translateOn && (!tab.secure || settings.translateSecure)

/** One translation on screen: what's being translated, between which languages, and how it's going. */
@Stable
internal class Translation(private val app: AppState, private val tab: BrowserTab, first: HeldText) {
    var held by mutableStateOf(first)
        private set
    val secure = tab.secure
    private val s get() = app.settings
    var scope by mutableStateOf(held.take(s.translateStart).first)
        private set
    var text by mutableStateOf(held.take(s.translateStart).second)
        private set
    /** Typed over, so the word, sentence and paragraph choices no longer fit. */
    var typed by mutableStateOf(false)
        private set
    var from by mutableStateOf(s.translateFrom)
        private set
    var to by mutableStateOf(s.translateTarget)
        private set
    /** What [answer] was really translated to: the second language when the text already was in [to]. */
    var into by mutableStateOf(to)
        private set
    var answer by mutableStateOf<Translated?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null
    /** Answers so far, so going back to one doesn't send the text again. */
    private val kept = HashMap<List<String>, Pair<Translated, String>>()

    private var shown = 0

    fun show() { shown++ }

    /** Stops once nothing shows it. Going from the card to the panel, the panel is up before the card has gone. */
    fun hide() {
        if (--shown > 0) return
        job?.cancel()
        job = null
        busy = false
    }

    /** The selection was changed on the page: what's picked now is what to translate. */
    fun follow(now: HeldText) {
        if (now == held) return
        held = now
        typed = false
        now.take(HeldText.PICKED).let { scope = it.first; text = it.second }
        run()
    }

    fun pickScope(key: String) { held.take(key).let { scope = it.first; text = it.second }; run() }

    fun type(value: String) { text = value.take(TranslateWire.MOST); typed = true; run(600) }

    fun setLanguage(source: Boolean, code: String) {
        if (source) from = code else to = code
        if (s.translateRemember) s.update { if (source) translateFrom = code else translateTo = code }
        if (code != Languages.AUTO) s.update { translateRecent = Languages.recent(translateRecent, code).joinToString(",") }
        run()
    }

    /** Turns it around: the translation becomes the text, going back to the language it came from. */
    fun swap() {
        val a = answer ?: return
        val source = a.from ?: from.takeIf { it != Languages.AUTO } ?: return app.ui.toast("Pick the language it's in first")
        val target = into
        text = a.text.take(TranslateWire.MOST); typed = true
        from = target; to = source
        run()
    }

    fun run(wait: Long = 0) {
        job?.cancel()
        problem = null
        if (text.isBlank()) { answer = null; busy = false; return }
        val key = listOf(text, from, to, s.translateBy, s.translateSecond)
        kept[key]?.let { (a, i) -> answer = a; into = i; busy = false; return }
        busy = true
        job = app.ui.launch {
            delay(wait)
            // Already in the language it would go to, so the other one is more use. Some services refuse
            // the same language twice, so when that's picked they're only asked for the other.
            val sure = TranslateWire.otherTarget(from, to, s.translateSecond)
            val got = if (sure == null) translate(to) else null
            val other = sure ?: got?.let { TranslateWire.otherTarget(it.from, to, s.translateSecond, same = it.text.trim().equals(text.trim(), true)) }
            val second = other?.let { translate(it) }
            val done = second ?: got
            busy = false
            if (done == null) {
                answer = null
                problem = if (s.translateBy == TranslateWire.LIBRE) "Your server didn't answer. Check its address in Settings" else "Couldn't translate that right now"
            } else {
                into = if (second != null) other else to
                answer = done
                kept[key] = done to into
            }
        }
    }

    private suspend fun translate(target: String): Translated? {
        // Each secure tab's text leaves on that tab's own route.
        val route = app.host.tabs[tab.id]?.proxyKey ?: if (secure) {
            // Without a page there's no route of its own yet, and it must not borrow the normal tabs' one.
            model().ensureCreated(tab)
            app.host.tabs[tab.id]?.proxyKey ?: return null
        } else TabHolder.SHARED_KEY
        val what = text
        val source = from
        val server = s.translateServer
        val key = s.translateKey
        for (by in TranslateWire.order(s.translateBy, s.translateBackup)) {
            val got = withContext(Dispatchers.IO) {
                runCatching {
                    val d = app.host.downloads
                    when (by) {
                        TranslateWire.GOOGLE -> TranslateWire.readGoogle(d.ask(TranslateWire.googleUrl(source, target), route, TranslateWire.googleBody(what)))
                        TranslateWire.LIBRE -> TranslateWire.libreUrl(server)?.let {
                            TranslateWire.readLibre(d.ask(it, route, TranslateWire.libreBody(what, source, target, key), "application/json"))
                        }
                        else -> {
                            val parts = TranslateWire.memoryParts(what).map { TranslateWire.readMemory(d.ask(TranslateWire.memoryUrl(it, source, target), route)) }
                            if (parts.isEmpty() || parts.any { it == null }) null
                            else Translated(parts.joinToString(" ") { it!!.text }, parts.first()!!.from)
                        }
                    }
                }.getOrNull()
            }
            if (got != null) return got
        }
        return null
    }

    private fun model() = app.model
}

/** The phone's own voice, started the first time it's needed. */
private class Voice(private val app: AppState) {
    var speaking by mutableStateOf<String?>(null)
        private set
    private var engine: TextToSpeech? = null
    private var ready = false

    fun toggle(text: String, language: String) {
        if (speaking == text) return hush()
        speaking = text
        fun say() {
            val e = engine ?: return
            if (e.setLanguage(Locale.forLanguageTag(language)) < TextToSpeech.LANG_AVAILABLE) {
                speaking = null
                app.ui.toast("Your phone has no ${Languages.name(language)} voice")
                return
            }
            e.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) = over(id)
                @Deprecated("Android still asks for it") override fun onError(id: String?) = over(id)
                // Comes on a thread of its own. Only the text that ended goes quiet, not one started since.
                fun over(id: String?) { app.activity.runOnUiThread { if (speaking?.hashCode().toString() == id) speaking = null } }
            })
            e.speak(text.take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_FLUSH, null, text.hashCode().toString())
        }
        if (ready) say()
        else if (engine == null) engine = TextToSpeech(app.activity) { status ->
            app.activity.runOnUiThread {
                ready = status == TextToSpeech.SUCCESS
                if (ready) say() else { speaking = null; engine = null; app.ui.toast("Your phone can't read aloud") }
            }
        }
    }

    fun hush() { speaking = null; engine?.stop() }
    fun close() { engine?.shutdown(); engine = null; ready = false }
}

/** Translates text held on a page, in a card by the text or in a panel, as set. */
fun AppState.showTranslation(tab: BrowserTab, held: HeldText, at: Offset?) {
    val t = Translation(this, tab, held)
    if (settings.translateOpen == "card" && at != null) translationCard(t, at) else translationPanel(t)
}

/**
 * The card that translates right away. It stays beside the selected text and leaves the page
 * alone, so the selection can still be stretched over more lines, and follows it.
 */
internal object HeldCard {
    private var tab: String? = null
    private var t: Translation? = null
    private var card: Overlay? = null

    private fun mine(id: String?) = card?.takeIf { !it.closing && tab == id }

    fun moving(id: String?) { mine(id)?.ghost = true }
    fun back(id: String?) { mine(id)?.ghost = false }
    fun end(id: String?) { mine(id)?.let { it.ghost = false; shut?.invoke() } }
    private var shut: (() -> Unit)? = null

    fun show(app: AppState, of: BrowserTab, held: HeldText, spot: Rect) {
        mine(of.id)?.let { o ->
            o.spot = spot
            o.ghost = false
            t?.follow(held)
            return
        }
        shut?.invoke()
        val now = Translation(app, of, held)
        t = now
        tab = of.id
        app.ui.launch {
            var o: Overlay? = null
            app.ui.live(spot, { o = it; card = it }) {
                shut = { close() }
                val url = remember { of.url }
                val gone = app.model.focusedTab.id != of.id || of.showHome || of.url != url
                LaunchedEffect(gone) { if (gone) close() }
                FloatingCard(width = 360.dp) {
                    Column(Modifier.animateContentSize(Motion.move()).padding(horizontal = 14.dp, vertical = 6.dp)) {
                        TranslationBody(now, panel = false, openAsPanel = { close(); app.translationPanel(now) }, openSettings = { close(); app.openTranslateSettings() }, onClose = { close() })
                    }
                }
            }
            // A newer card may already have taken over, with a selection of its own.
            if (card === o) {
                card = null; t = null; shut = null
                app.host.tabs[of.id]?.endHeld()
            }
        }
    }
}

internal fun AppState.followSelection(tab: BrowserTab, held: HeldText, spot: Rect) = HeldCard.show(this, tab, held, spot)

/** The panel with nothing in it yet, for typing or pasting. */
fun AppState.openTranslator(tab: BrowserTab, text: String = "") = translationPanel(Translation(this, tab, HeldText(text)))

internal fun AppState.translationCard(t: Translation, at: Offset) = ui.launch {
    ui.popup<Unit>(at, gentle = true) {
        val app = LocalApp.current
        FloatingCard(width = 360.dp) {
            Column(Modifier.animateContentSize(Motion.move()).padding(horizontal = 14.dp, vertical = 6.dp)) {
                TranslationBody(t, panel = false, openAsPanel = { close(); app.translationPanel(t) }, openSettings = { close(); app.openTranslateSettings() })
            }
        }
    }
}

internal fun AppState.translationPanel(t: Translation) = ui.launch {
    ui.sheet<Unit> {
        val app = LocalApp.current
        Panel(Icons.Rounded.Translate, "Translate", actions = {
            IconButton({ close(); app.openTranslateSettings() }) { Icon(Icons.Outlined.Settings, "Translate settings") }
        }) {
            Column(Modifier.padding(horizontal = 20.dp)) { TranslationBody(t, panel = true) }
        }
    }
}

private fun AppState.openTranslateSettings() = ui.launch {
    ui.screen<Unit>(area = ThemeArea.SETTINGS) { SettingsPageScreen(SettingsPage.TRANSLATE) { close() } }
}

/** A language to tap and change. */
@Composable
private fun LanguagePill(name: String, modifier: Modifier, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.clip(CircleShape).background(cs.secondaryContainer).clickable(onClickLabel = "Change language", onClick = onTap)
            .heightIn(min = 40.dp).padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Text(name, Modifier.weight(1f, fill = false), color = cs.onSecondaryContainer, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp), tint = cs.onSecondaryContainer)
    }
}

/** Everything about one translation; the card and the panel both show this. */
@Composable
private fun TranslationBody(t: Translation, panel: Boolean, openAsPanel: () -> Unit = {}, openSettings: () -> Unit = {}, onClose: (() -> Unit)? = null) {
    val app = LocalApp.current
    val s = app.settings
    val cs = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val clipboard = LocalClipboardManager.current
    val voice = remember { Voice(app) }
    val answer = t.answer
    // Reading aloud hands the text to another app, so a secure tab keeps it to itself.
    val speaks = s.translateSpeak && !t.secure
    LaunchedEffect(t) { if (t.answer == null && !t.busy) t.run() }
    DisposableEffect(t) {
        t.show()
        onDispose { t.hide(); voice.close() }
    }

    @Composable
    fun Speak(text: String, language: String?) {
        if (speaks && language != null && text.isNotBlank()) IconButton({ voice.toggle(text, language) }, Modifier.size(40.dp)) {
            val on = voice.speaking == text
            Icon(if (on) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp, if (on) "Stop reading" else "Read aloud", Modifier.size(20.dp), tint = cs.onSurfaceVariant)
        }
    }

    val source = answer?.from ?: t.from.takeIf { it != Languages.AUTO }
    Row(verticalAlignment = Alignment.CenterVertically) {
        LanguagePill(if (t.from == Languages.AUTO) source?.let { "${Languages.name(it)} (found)" } ?: "Any language" else Languages.name(t.from), Modifier.weight(1f)) {
            app.ui.launch { app.pickLanguage("Translate from", t.from, auto = "Find it for me")?.let { t.setLanguage(true, it) } }
        }
        IconButton({ t.swap() }, Modifier.size(44.dp), enabled = answer != null) { Icon(Icons.Rounded.SwapHoriz, "Swap languages") }
        LanguagePill(Languages.name(if (answer != null) t.into else t.to), Modifier.weight(1f)) {
            app.ui.launch { app.pickLanguage("Translate to", t.to)?.let { t.setLanguage(false, it) } }
        }
    }
    val choices = remember(t.held) { t.held.choices() }
    if (choices.size > 1 && !t.typed) {
        Spacer(Modifier.height(10.dp))
        Segments(
            choices.map { (key, text) ->
                key to when (key) { HeldText.SENTENCE -> "Sentence"; HeldText.PARAGRAPH -> "Paragraph"; else -> if (text.any(Char::isWhitespace)) "Picked" else "Word" }
            },
            t.scope,
        ) { t.pickScope(it) }
    }
    Spacer(Modifier.height(12.dp))
    if (panel) OutlinedTextField(
        t.text, { t.type(it) }, Modifier.fillMaxWidth(), minLines = 2, maxLines = 7, shape = RoundedCornerShape(18.dp),
        placeholder = { Text("Type or paste something") },
        trailingIcon = if (t.text.isEmpty()) null else ({ IconButton({ t.type("") }) { Icon(Icons.Rounded.Close, "Clear") } }),
    )
    else if (s.translateOriginal) {
        var all by remember(t.text) { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                t.text, Modifier.weight(1f).clickable(onClickLabel = "Show all of it") { all = !all }.padding(vertical = 4.dp),
                style = type.bodyMedium, color = cs.onSurfaceVariant, maxLines = if (all) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
            )
            Speak(t.text, source)
        }
    }
    Spacer(Modifier.height(8.dp))
    val state = when { t.busy -> "busy"; t.problem != null -> "problem"; answer != null -> "done"; else -> "empty" }
    AnimatedContent(state, transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "translation") { now ->
        when (now) {
            "busy" -> WavyProgress(null, Modifier.fillMaxWidth().padding(vertical = 22.dp))
            "problem" -> Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t.problem.orEmpty(), style = type.bodyMedium, color = cs.error, textAlign = TextAlign.Center)
                TextButton({ t.run() }) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Try again")
                }
            }
            "done" -> t.answer?.let { a -> TranslatedText(a, t.into) { Speak(a.text, t.into) } }
            else -> Spacer(Modifier.fillMaxWidth().height(8.dp))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val ready = answer != null && !t.busy
        IconButton({ answer?.let { clipboard.setText(AnnotatedString(it.text)); app.ui.toast("Translation copied") } }, enabled = ready) { Icon(Icons.Rounded.ContentCopy, "Copy translation") }
        IconButton({ answer?.let { app.model.native.send("share", mapOf("text" to it.text)) } }, enabled = ready) { Icon(Icons.Outlined.Share, "Share translation") }
        Spacer(Modifier.weight(1f))
        if (!panel) {
            IconButton(openSettings) { Icon(Icons.Outlined.Settings, "Translate settings") }
            IconButton(openAsPanel) { Icon(Icons.Rounded.OpenInFull, "Open as a panel") }
            if (onClose != null) IconButton(onClose) { Icon(Icons.Rounded.Close, "Close") }
        }
    }
}

/** The translation itself, big enough to be what you see first. */
@Composable
private fun TranslatedText(a: Translated, into: String, after: @Composable () -> Unit) {
    val s = LocalApp.current.settings
    val cs = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val size = when (s.translateSize) { "small" -> 15.sp; "large" -> 22.sp; else -> 18.sp }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.primaryContainer.copy(alpha = 0.55f)).padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 6.dp)) {
                SelectionContainer { Text(a.text, fontSize = size, lineHeight = size * 1.35f, fontWeight = FontWeight.Medium, color = cs.onSurface) }
                if (s.translateSound && a.sound != null) Text(a.sound, Modifier.padding(top = 4.dp), style = type.bodySmall, color = cs.onSurfaceVariant)
            }
            after()
        }
        if (s.translateMeanings) for ((kind, words) in a.meanings.take(3)) Column(Modifier.padding(top = 8.dp, end = 10.dp)) {
            if (kind.isNotEmpty()) Text(kind.replaceFirstChar { it.uppercase() }, style = type.labelMedium, color = cs.primary)
            Text(words.joinToString(", "), style = type.bodyMedium, color = cs.onSurface)
        }
    }
}

/** Every language, the recent ones first, with a search box. [auto] adds a first line that leaves it open. */
internal suspend fun AppState.pickLanguage(title: String, now: String, auto: String? = null, autoKey: String = Languages.AUTO, autoIcon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.AutoAwesome): String? =
    ui.sheet {
        var find by remember { mutableStateOf("") }
        val recent = remember { Languages.recent(settings.translateRecent) }
        val cs = MaterialTheme.colorScheme
        @Composable
        fun Line(code: String, name: String, art: @Composable () -> Unit) {
            val on = code == now
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) cs.primaryContainer else App.colors.pill)
                    .clickable { close(code) }.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                art()
                Text(name, Modifier.weight(1f).padding(horizontal = 14.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (on) cs.onPrimaryContainer else cs.onSurface)
                if (on) Icon(Icons.Rounded.Check, "Picked", tint = cs.primary)
            }
        }
        @Composable
        fun Languages(codes: List<String>) = codes.forEach { code ->
            Line(code, Languages.name(code)) {
                Text(
                    code.substringBefore('-').uppercase(), Modifier.width(36.dp).clip(RoundedCornerShape(12.dp)).background(cs.secondaryContainer).padding(vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge, color = cs.onSecondaryContainer, textAlign = TextAlign.Center, maxLines = 1,
                )
            }
        }
        @Composable
        fun Head(text: String) = Text(text, Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge, color = cs.primary)
        Panel(Icons.Rounded.Language, title) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    find, { find = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(18.dp),
                    placeholder = { Text("Find a language") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                )
                val q = find.trim()
                if (q.isEmpty()) {
                    if (auto != null) Line(autoKey, auto) { SettingIcon(autoIcon, size = 36.dp) }
                    if (recent.isNotEmpty()) { Head("Recent"); Languages(recent) }
                    Head("All languages")
                    Languages(Languages.all.map { it.first }.filter { it !in recent })
                } else {
                    val found = Languages.all.filter { (code, name) -> name.contains(q, true) || code.equals(q, true) }.map { it.first }
                    if (found.isEmpty()) EmptyState(Icons.Rounded.Search, "No language like that") else Languages(found)
                }
            }
        }
    }

/** Settings > Translate. */
@Composable
internal fun TranslateGroups() {
    val app = LocalApp.current
    val s = app.settings
    fun set(change: Settings.() -> Unit) { s.update(change); app.model.applyPrefs() }
    SettingsGroup {
        SwitchRow(Icons.Rounded.Translate, "Translate held text", "Hold words on a page to see them in your language. Links have it in their hold menu", s.translateOn) { v -> set { translateOn = v } }
        SettingRow(Icons.Rounded.OpenInFull, "Open the translator", onTap = { app.openTranslator(app.model.focusedTab) }, help = "Type or paste anything to translate. You can also add Translate to the menu in Layout")
    }
    if (s.translateOn) SettingsGroup("Holding text") {
        SettingRow(Icons.Rounded.TouchApp, "When you hold text", help = "Right away translates as soon as you pick text, and again when you drag the ends to pick more. Not in secure tabs or boxes you type in. To copy text, use the button or a mouse", below = {
            Spacer(Modifier.height(8.dp))
            Segments(listOf("button" to "Show a button", "auto" to "Right away"), s.translateHold) { v -> set { translateHold = v } }
        })
        SettingRow(null, "Start with", help = "You can always switch between them while reading", below = {
            Spacer(Modifier.height(8.dp))
            Segments(listOf(HeldText.PICKED to "What I pick", HeldText.SENTENCE to "Sentence", HeldText.PARAGRAPH to "Paragraph"), s.translateStart) { v -> set { translateStart = v } }
        })
        SettingRow(null, "Show it in", help = "A card floats by the text. A panel opens at the side on tablets, or from the bottom. Right away always starts with the card, so you can still pick more text", below = {
            Spacer(Modifier.height(8.dp))
            Segments(
                listOf("card" to "Floating card", "panel" to "Panel"), s.translateOpen,
                icons = mapOf("card" to Icons.Rounded.PictureInPicture, "panel" to Icons.Rounded.VerticalSplit),
            ) { v -> set { translateOpen = v } }
        })
        SwitchRow(null, "In secure tabs", "The text leaves on the tab's own route, but the service still sees the words. It's never sent unless you tap Translate", s.translateSecure) { v -> set { translateSecure = v } }
    }
    SettingsGroup("Languages") {
        SettingRow(
            Icons.Rounded.Language, "Translate to", value = if (s.translateTo.isEmpty()) "Phone's (${Languages.name(s.translateTarget)})" else Languages.name(s.translateTo),
            help = "The language you read", onTap = {
                app.ui.launch { app.pickLanguage("Translate to", s.translateTo, "Same as the phone", "", Icons.Rounded.Language)?.let { v -> set { translateTo = v } } }
            },
        )
        SettingRow(null, "Translate from", value = if (s.translateFrom == Languages.AUTO) "Automatic" else Languages.name(s.translateFrom), help = "Automatic works out the language from the text", onTap = {
            app.ui.launch { app.pickLanguage("Translate from", s.translateFrom, "Find it for me")?.let { v -> set { translateFrom = v } } }
        })
        SettingRow(null, "Second language", value = if (s.translateSecond.isEmpty()) "None" else Languages.name(s.translateSecond), help = "Text that's already in your language is translated to this one instead", onTap = {
            app.ui.launch { app.pickLanguage("Second language", s.translateSecond, "None", "", Icons.Rounded.Close)?.let { v -> set { translateSecond = v } } }
        })
        SwitchRow(null, "Remember changes", "Languages you pick while translating are kept for next time", s.translateRemember) { v -> set { translateRemember = v } }
    }
    SettingsGroup("What to show") {
        SettingRow(null, "Text size", below = {
            Spacer(Modifier.height(8.dp))
            Segments(listOf("small" to "Small", "normal" to "Normal", "large" to "Large"), s.translateSize) { v -> set { translateSize = v } }
        }, help = "How big the translation is")
        SwitchRow(null, "Original text", "Above the translation, on the floating card", s.translateOriginal) { v -> set { translateOriginal = v } }
        SwitchRow(null, "Other meanings", "More words for a single word. Only Google has these", s.translateMeanings) { v -> set { translateMeanings = v } }
        SwitchRow(null, "How to say it", "In our letters, for languages like Japanese. Only Google has these", s.translateSound) { v -> set { translateSound = v } }
        SwitchRow(null, "Read aloud button", "Uses your phone's own voice. Not in secure tabs", s.translateSpeak) { v -> set { translateSpeak = v } }
    }
    SettingsGroup("Service") {
        SettingRow(Icons.Rounded.Dns, "Translated by", help = "The words you translate are sent there, on the same route as the tab. All of them are free. Google knows the most languages, but may turn you away when you use Tor", below = {
            Spacer(Modifier.height(8.dp))
            Segments(listOf(TranslateWire.GOOGLE to "Google", TranslateWire.MEMORY to "MyMemory", TranslateWire.LIBRE to "My server"), s.translateBy) { v -> set { translateBy = v } }
        })
        if (s.translateBy == TranslateWire.LIBRE) {
            SettingRow(null, "Server address", value = s.translateServer.ifEmpty { "Add" }, help = "A LibreTranslate server, which you can run yourself", onTap = {
                app.ui.launch {
                    val v = app.ui.prompt("Server address", s.translateServer, hint = "https://translate.example.com", icon = Icons.Rounded.Dns)?.trim() ?: return@launch
                    if (v.isNotEmpty() && TranslateWire.libreUrl(v) == null) app.ui.notify("That isn't a web address", tone = NoticeTone.BAD) else set { translateServer = v }
                }
            })
            SettingRow(Icons.Rounded.Key, "Server key", value = if (s.translateKey.isEmpty()) "None" else "Saved", help = "Only if your server asks for one", onTap = {
                app.ui.launch { app.ui.prompt("Server key", s.translateKey, icon = Icons.Rounded.Key)?.let { v -> set { translateKey = v.trim() } } }
            })
        } else SwitchRow(null, "Try another if it fails", "Google and MyMemory stand in for each other, so the words may go to both", s.translateBackup) { v -> set { translateBackup = v } }
    }
}
