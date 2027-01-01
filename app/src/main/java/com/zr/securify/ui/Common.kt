package com.zr.securify.ui

import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.composed
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.zr.securify.R
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil
import com.zr.securify.data.IconCache
import com.zr.securify.web.BrowserHost
import kotlin.math.abs

private val sitePalette = listOf(
    Color(0xFF3D7BFF), Color(0xFF19C2A0), Color(0xFFFF8A3D), Color(0xFFB45CFF),
    Color(0xFFFF4F79), Color(0xFF2EA8E6), Color(0xFF6E7BFF),
)

/** A site's icon, or its first letter on a soft colour when it has none. */
@Composable
fun SiteIcon(url: String, size: Dp = 20.dp, image: ImageBitmap? = null, title: String = "", lookUp: Boolean = true) {
    // Reading the cache's version redraws this once a fetched icon arrives.
    @Suppress("UNUSED_VARIABLE") val v = IconCache.version.intValue
    val icon = image ?: if (lookUp && url.startsWith("http")) IconCache.iconFor(url) else null
    if (icon != null) {
        Image(
            icon, null,
            Modifier.size(size).clip(RoundedCornerShape(size * 0.25f)),
        )
        return
    }
    val host = UrlUtil.host(url)
    val color = sitePalette[abs(host.hashCode()) % sitePalette.size]
    Box(
        Modifier.size(size).background(color.copy(alpha = 0.16f), RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            UrlUtil.initial(if (host.isEmpty()) title else url),
            color = color, fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.55f).sp, lineHeight = (size.value * 0.55f).sp,
        )
    }
}

/** The secur-ify mark, two tabs with a ticked shield on the front one, in the theme's colour. Its shape comes from tools/icon.py, like the launcher icon. */
@Composable
fun BrandMark(size: Dp = 40.dp, secure: Boolean = false) {
    val c = App.colors
    Box(
        Modifier
            .shadow(size * 0.2f, RoundedCornerShape(size * 0.3f), ambientColor = c.primary.copy(alpha = 0.25f), spotColor = c.primary.copy(alpha = 0.25f))
            .size(size)
            .background(if (secure) c.secureGradient else c.markGradient, RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_mark), null, tint = Color.White, modifier = Modifier.size(size * 0.7f))
    }
}

/** A rounded tile used in the menu sheet. */
@Composable
fun ActionTile(icon: ImageVector, label: String, active: Boolean = false, onTap: () -> Unit, enabled: Boolean = true, count: Int = 0, onHold: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (active) cs.primary else cs.surfaceContainerHighest, Motion.fade(), label = "tile")
    val corner by animateDpAsState(if (active) 16.dp else 26.dp, Motion.lively(), label = "tileShape")
    Column(
        Modifier.width(84.dp).clip(RoundedCornerShape(20.dp))
            // One that can't be used right now still has a menu.
            .then(if (onHold == null) Modifier.clickable(enabled = enabled, onClick = onTap) else Modifier.combinedClickable(onLongClick = onHold) { if (enabled) onTap() })
            .padding(vertical = 8.dp)
            .alpha(if (enabled) 1f else 0.38f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp).background(bg, RoundedCornerShape(corner.coerceIn(0.dp, 26.dp))), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (active) cs.onPrimary else cs.onSurface)
            if (count > 0) CountBadge(count, Modifier.align(Alignment.TopEnd))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** A section heading in settings. */
@Composable
fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        modifier = Modifier.padding(start = 20.dp, top = 24.dp, end = 20.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        letterSpacing = 1.1.sp,
        fontWeight = FontWeight.Bold,
    )
}

/**
 * Shows a tab's native WebView. The WebView lives in the tab's holder, so
 * moving a tab to another pane only moves its frame and the page keeps running.
 */
@Composable
fun WebTabView(host: BrowserHost, tabId: String, modifier: Modifier = Modifier, resting: Boolean = false) {
    AndroidView(
        factory = { ctx -> FrameLayout(ctx) },
        modifier = modifier,
        update = { box ->
            box.standAside(resting)
            if (resting) host.tabs[tabId]?.takeIf { it.owner === box }?.rest(behind = true) else attachTab(host, box, tabId, 0)
        },
        onRelease = { box ->
            host.tabs.values.filter { it.owner === box }.forEach { it.owner = null; it.detached() }
            box.removeAllViews()
        },
    )
}

/**
 * While its tab waits behind another, the view that holds this one keeps its old place in the window. Mouse clicks and
 * drops go by that, whatever Compose shows there, so they'd reach the waiting page: it's moved well clear instead.
 */
internal fun android.view.View.standAside(on: Boolean) { (parent as? android.view.View)?.translationX = if (on) -100_000f else 0f }

private fun attachTab(host: BrowserHost, box: FrameLayout, tabId: String, tries: Int) {
    box.tag = tabId
    val tab = host.tabs[tabId]
    if (tab == null) {
        // The tab's page is still being made; look again shortly.
        if (tries < 20) box.postDelayed({ if (box.tag == tabId) attachTab(host, box, tabId, tries + 1) }, 50)
        return
    }
    if (tab.frame.parent === box) {
        if (!tab.resting) return
        // It waited behind another tab, so it's drawn already.
        tab.attached()
        return tellDrawn(tab)
    }
    host.tabs.values.filter { it.owner === box && it !== tab }.forEach { it.owner = null; it.detached() }
    box.removeAllViews()
    (tab.frame.parent as? ViewGroup)?.let { old ->
        old.removeView(tab.frame)
    }
    box.addView(tab.frame, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    tab.owner = box
    tab.attached()
    tellDrawn(tab)
}

/** Tells the pane when the page has really drawn here, so what covers it can go. */
internal fun tellDrawn(tab: com.zr.securify.web.TabHolder) {
    val tabId = tab.id
    TabDraw.ready[tabId] = false
    val wv = tab.webView
    if (wv == null) TabDraw.ready[tabId] = true
    else wv.postVisualStateCallback(System.nanoTime(), object : android.webkit.WebView.VisualStateCallback() {
        override fun onComplete(requestId: Long) { TabDraw.ready[tabId] = true }
    })
}

/** Whether each tab's page has drawn since it was last put on screen. */
object TabDraw {
    val ready = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

    /** How many pages may wait drawn behind the one that shows, or below zero while nobody has looked. */
    var room = -1

    /** The page of [tab] can be seen. */
    fun there(tab: com.zr.securify.browser.BrowserTab) = tab.failed != null || tab.created && ready[tab.id] == true && !tab.waking

    /** Pictures of tabs that just closed, shown in their place until the next tab has drawn. */
    val shots = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.graphics.ImageBitmap>()

    /** Tabs that closed by a back swipe: they've slid off already, so nothing stands in for them. */
    val slid = HashSet<String>()

    /** The last drawn frame of each tab's home page, kept until the tab is gone. */
    val layers = HashMap<String, androidx.compose.ui.graphics.layer.GraphicsLayer>()
}

// ---- Dialog helpers -----------------------------------------------------------

/** Asks a yes or no question; true when they press [yes]. */
suspend fun Ui.confirm(
    title: String, text: String? = null, yes: String = "OK", no: String = "Cancel", danger: Boolean = false,
    icon: ImageVector = if (danger) Icons.Outlined.DeleteOutline else Icons.Rounded.QuestionMark,
): Boolean = dialog<Boolean>(tapOutside = true) {
    // Beside the picture there's room for two lines. More goes under it, so none of it is cut off.
    val long = text != null && text.length > 80
    AskCard(icon, title, text.takeIf { !long }, yes, { close(true) }, no, { close(false) }, danger = danger, content = if (!long) null else ({
        androidx.compose.material3.Text(text!!, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
    }))
} == true

/** Asks for a line of text; null when they cancel. */
suspend fun Ui.prompt(
    title: String, initial: String = "", label: String? = null, ok: String = "Save", hint: String? = null,
    icon: ImageVector = Icons.Rounded.Edit, most: Int = Int.MAX_VALUE, blankOk: Boolean = true, detail: String? = null,
    no: String = "Cancel", onNo: String? = null,
): String? = dialog<String>(tapOutside = true) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.focusWhenReady() }
    val ready = blankOk || value.text.isNotBlank()
    AskCard(icon, title, detail, ok, { close(value.text) }, no, { close(onNo) }, enabled = ready) {
        OutlinedTextField(
            value, { if (it.text.length <= most) value = it },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            label = label?.let { { Text(it) } },
            placeholder = hint?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (ready) close(value.text) }),
        )
    }
}

/** A row in a sheet: icon, label and an optional trailing hint. */
@Composable
fun SheetRow(icon: ImageVector, label: String, hint: String? = null, danger: Boolean = false, enabled: Boolean = true, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tint = when {
        !enabled -> cs.onSurface.copy(alpha = 0.38f)
        danger -> cs.error
        else -> cs.onSurfaceVariant
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onTap).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(if (danger) cs.errorContainer else cs.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(21.dp), tint = if (!enabled) tint else if (danger) cs.onErrorContainer else cs.onSecondaryContainer) }
        Spacer(Modifier.width(16.dp))
        // The hint goes under the label, so a long one never squeezes the label.
        Column(Modifier.weight(1f)) {
            Text(
                label, style = MaterialTheme.typography.bodyLarge,
                color = if (!enabled) tint else if (danger) cs.error else cs.onSurface,
            )
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
    }
}

/**
 * Slides a child to its new spot when the layout moves it, for example when
 * tiles reorder during a drag. Turn it off for the item under the finger.
 */
fun Modifier.animatePlacement(enabled: Boolean = true): Modifier = composed {
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf(androidx.compose.ui.unit.IntOffset.Zero) }
    val anim = remember { mutableStateOf<androidx.compose.animation.core.Animatable<androidx.compose.ui.unit.IntOffset, androidx.compose.animation.core.AnimationVector2D>?>(null) }
    this
        .onPlaced { target = it.positionInParent().let { p -> androidx.compose.ui.unit.IntOffset(p.x.toInt(), p.y.toInt()) } }
        .offset {
            val a = anim.value ?: androidx.compose.animation.core.Animatable(target, IntOffset.VectorConverter).also { anim.value = it }
            if (a.targetValue != target) {
                scope.launch {
                    if (enabled) a.animateTo(target, androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow))
                    else a.snapTo(target)
                }
            }
            a.value - target
        }
}

/**
 * Gives [this] the keyboard once its field is on screen. A dialog's field joins the screen a frame
 * after the dialog itself, and asking too early closes the app, so this waits for it.
 */
suspend fun FocusRequester.focusWhenReady() {
    repeat(40) {
        if (runCatching { requestFocus() }.isSuccess) return
        kotlinx.coroutines.delay(25)
    }
}
