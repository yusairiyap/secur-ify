package com.zr.securify.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.LooksOne
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.zr.securify.browser.BrowserTab
import com.zr.securify.core.App
import com.zr.securify.data.HomeItem
import com.zr.securify.data.HomeKind
import com.zr.securify.data.HomeKinds
import com.zr.securify.data.HomeLayout
import java.io.File
import kotlin.math.roundToInt

/** The widget being moved or resized, and where it would land. */
private class Move(val id: String, val resize: Boolean, val base: List<HomeItem>, val start: Offset) {
    var delta by mutableStateOf(Offset.Zero)
    var preview by mutableStateOf<List<HomeItem>?>(null)
    var snap by mutableStateOf<List<Int>?>(null)
}

/**
 * The new tab screen: your background photo and widgets you can move,
 * resize, add and remove. Hold an empty spot, or tap the edit button, to
 * change it.
 */
@Composable
fun HomePage(tab: BrowserTab, paneId: String) {
    // Tablets and wide panes get a wider grid with more columns, and their own layout.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        HomeBody(tab, paneId, wide = maxWidth >= 600.dp)
    }
}

private object HomeHints { var pinchShown = false }

@Composable
private fun HomeBody(tab: BrowserTab, paneId: String, wide: Boolean) {
    val app = LocalApp.current
    val s = app.settings
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var editing by remember { mutableStateOf(false) }
    var move by remember { mutableStateOf<Move?>(null) }
    val shortcutDrag = remember { ShortcutDrag() }

    val cols = if (wide) HomeLayout.WIDE_COLUMNS else HomeLayout.COLUMNS
    fun items() = HomeLayout.parse(if (wide) s.homeLayoutWide else s.homeLayout, cols)
    fun save(list: List<HomeItem>) {
        val json = HomeLayout.encode(HomeLayout.reflow(list, null))
        s.update { if (wide) homeLayoutWide = json else homeLayout = json }
    }
    fun resetLayout() = s.update { if (wide) homeLayoutWide = "" else homeLayout = "" }
    fun change(id: String, f: (HomeItem) -> Unit) = save(items().onEach { if (it.id == id) f(it) })
    fun setEditing(on: Boolean) {
        if (on) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (on && !editing && s.homeBackground != null && !s.homeBgSlidesOn && !HomeHints.pinchShown) {
            HomeHints.pinchShown = true
            app.ui.toast("Pinch with two fingers to zoom and move the background")
        }
        editing = on
    }

    // Back leaves edit mode instead of leaving the app.
    androidx.activity.compose.BackHandler(enabled = editing) { setEditing(false) }

    val screenW = with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val slides = if (s.homeBgSlidesOn) SlideConfig.parse(s.homeBgSlides).takeIf { it.src.isNotEmpty() } else null
    val photo = if (slides != null) null else s.homeBackground?.takeIf { File(it).exists() }
    val bg = rememberFileImage(photo, screenW)
    var slideShowing by remember { mutableStateOf<String?>(null) }
    val hasPhoto = photo != null || slides != null
    val onBg = if (hasPhoto) Color.White else MaterialTheme.colorScheme.onSurface
    val m = move
    val shown = m?.preview ?: m?.base ?: items()

    // The photo's zoom and place, set with two fingers while editing.
    var bgScale by remember(s.homeBgScale) { mutableFloatStateOf(s.homeBgScale.toFloat().coerceIn(1f, 5f)) }
    var bgX by remember(s.homeBgX) { mutableFloatStateOf(s.homeBgX.toFloat()) }
    var bgY by remember(s.homeBgY) { mutableFloatStateOf(s.homeBgY.toFloat()) }

    BoxWithConstraints(
        Modifier.fillMaxSize().clipToBounds().pointerInput(editing, photo) {
            if (!editing || photo == null) return@pointerInput
            awaitEachGesture {
                var event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                while (event.changes.count { it.pressed } < 2) {
                    if (event.changes.none { it.pressed }) return@awaitEachGesture
                    event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                }
                val w = size.width.toFloat().coerceAtLeast(1f)
                val h = size.height.toFloat().coerceAtLeast(1f)
                while (event.changes.count { it.pressed } >= 2) {
                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    bgScale = (bgScale * zoom).coerceIn(1f, 5f)
                    // Kept as a share of the screen, so it fits phone and tablet alike.
                    val limit = (bgScale - 1f) / 2f
                    bgX = (bgX + pan.x / w).coerceIn(-limit, limit)
                    bgY = (bgY + pan.y / h).coerceIn(-limit, limit)
                    event.changes.forEach { it.consume() }
                    event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                }
                s.update { homeBgScale = bgScale.toDouble(); homeBgX = bgX.toDouble(); homeBgY = bgY.toDouble() }
            }
        },
    ) {
        val viewH = maxHeight
        val compact = maxHeight < 420.dp || maxWidth < 300.dp
        val gridW = if (wide) (maxWidth - 32.dp).coerceAtMost(1600.dp) else (maxWidth - 24.dp).coerceIn(200.dp, 640.dp)
        val colW = gridW / cols
        val rowH = if (compact) 40.dp else 44.dp
        val colPx = with(density) { colW.toPx() }
        val rowPx = with(density) { rowH.toPx() }
        val rows = HomeLayout.rows(shown) + if (editing) 4 else 0
        // Editing makes room for its bar at the top, sliding the widgets down with it.
        val topPad by androidx.compose.animation.core.animateDpAsState(
            if (editing) 72.dp else if (compact) 12.dp else maxHeight * 0.08f,
            androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 400f), label = "topPad",
        )

        // Positions are the finger's place on screen, so the widget stays under the
        // finger however it has moved or grown since the drag began.
        fun begin(item: HomeItem, resize: Boolean, at: Offset) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            move = Move(item.id, resize, items(), at).apply { snap = listOf(item.x, item.y, item.w, item.h) }
        }
        fun drag(at: Offset) {
            val mv = move ?: return
            val item = mv.base.firstOrNull { it.id == mv.id } ?: return
            val kind = HomeKinds.all.getValue(item.type)
            mv.delta = at - mv.start
            var (x, y, w, h) = listOf(item.x, item.y, item.w, item.h)
            if (mv.resize) {
                w = ((item.w * colPx + mv.delta.x) / colPx).roundToInt().coerceIn(kind.minW, cols - item.x)
                h = ((item.h * rowPx + mv.delta.y) / rowPx).roundToInt().coerceIn(kind.minH, 24)
            } else {
                x = ((item.x * colPx + mv.delta.x) / colPx).roundToInt().coerceIn(0, cols - item.w)
                y = ((item.y * rowPx + mv.delta.y) / rowPx).roundToInt().coerceIn(0, 400)
            }
            val snap = listOf(x, y, w, h)
            if (snap != mv.snap) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val moved = mv.base.map {
                    if (it.id == mv.id) it.clone().apply {
                        this.x = x; this.y = y; this.w = w; this.h = h
                        if (mv.resize) config["sized"] = true
                    } else it
                }
                mv.preview = HomeLayout.reflow(moved, mv.id)
                mv.snap = snap
            }
        }
        fun end() {
            move?.preview?.let { save(it) }
            move = null
        }

        // Background
        if (slides != null) {
            // A slideshow: each new tab can start on its own picture, and pictures fade into each other.
            SlideShow(
                slides, Modifier.fillMaxSize(), seed = if (slides.perTab) tab.id else "home", maxWidth = screenW, fade = 1200,
                onShow = { slideShowing = it },
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = s.homeDim.toFloat())))
        } else if (photo != null) {
            // Fades in when it had to load; from memory it's there at once. While it
            // loads the page stays plain, so the default gradient never flashes first.
            androidx.compose.animation.Crossfade(bg, Modifier.fillMaxSize(), animationSpec = androidx.compose.animation.core.tween(350), label = "bg") { pic ->
                if (pic != null) Image(
                    pic, null,
                    Modifier.fillMaxSize().graphicsLayer {
                        scaleX = bgScale; scaleY = bgScale
                        translationX = bgX * size.width; translationY = bgY * size.height
                    },
                    contentScale = ContentScale.Crop,
                )
            }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = s.homeDim.toFloat())))
        } else {
            val dark = App.colors.isDark
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        if (dark) listOf(Color(0xFF151A2B), Color(0xFF101418), Color(0xFF0F2522))
                        else listOf(Color(0xFFE8EEFF), Color(0xFFF6F7FB), Color(0xFFE3F7F2)),
                    ),
                ),
            )
        }

        Box(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState(), enabled = move == null && shortcutDrag.link == null)
                .padding(top = topPad, bottom = 96.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.width(gridW).height(maxOf(rowH * rows, viewH - topPad - 96.dp))) {
                // Holding an empty spot starts editing.
                Box(Modifier.matchParentSize().pointerInput(editing) { if (!editing) detectTapGestures(onLongPress = { setEditing(true) }) })
                androidx.compose.animation.AnimatedVisibility(
                    editing, Modifier.matchParentSize(),
                    enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(260)),
                    exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180)),
                ) {
                    val dot = onBg.copy(alpha = 0.22f)
                    Canvas(Modifier.fillMaxSize()) {
                        var y = 0f
                        while (y <= size.height + 0.5f) {
                            var x = 0f
                            while (x <= size.width + 0.5f) { drawCircle(dot, 1.6.dp.toPx(), Offset(x, y)); x += colPx }
                            y += rowPx
                        }
                    }
                }
                val snap = m?.snap
                if (m != null && snap != null) {
                    Box(
                        Modifier.offset(colW * snap[0], rowH * snap[1]).size(colW * snap[2], rowH * snap[3]).padding(4.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(22.dp)),
                    )
                }
                for (item in shown) {
                    androidx.compose.runtime.key(item.id) {
                        val active = m?.id == item.id
                        val base = if (active) m!!.base.first { it.id == item.id } else item
                        val kind = HomeKinds.all.getValue(item.type)
                        var left = colW * base.x
                        var top = rowH * base.y
                        var width = colW * base.w
                        var height = rowH * base.h
                        if (active && !m!!.resize) {
                            left += with(density) { m.delta.x.toDp() }
                            top += with(density) { m.delta.y.toDp() }
                        } else if (active) {
                            width = (width + with(density) { m!!.delta.x.toDp() }).coerceIn(colW * kind.minW, colW * (cols - base.x))
                            height = (height + with(density) { m!!.delta.y.toDp() }).coerceIn(rowH * kind.minH, rowH * 24)
                        }
                        val spec = tween<androidx.compose.ui.unit.Dp>(if (active) 0 else 220)
                        val aL by animateDpAsState(left, spec, label = "l")
                        val aT by animateDpAsState(top, spec, label = "t")
                        val aW by animateDpAsState(width, spec, label = "w")
                        val aH by animateDpAsState(height, spec, label = "h")
                        Box(Modifier.zIndex(if (active) 2f else 0f).offset(aL, aT).size(aW, aH)) {
                            val content = @Composable {
                                Box(Modifier.fillMaxSize().padding(4.dp)) {
                                    when (item.type) {
                                        "greeting" -> GreetingView(tab, onBg, hasPhoto)
                                        "clock" -> ClockView(item, onBg, hasPhoto)
                                        "search" -> SearchView(tab)
                                        "shortcuts" -> ShortcutsGrid(tab, onBg, hasPhoto, editing, shortcutDrag)
                                        "photo" -> PhotoView(item) { app.pickWidgetPhoto(item.id, item.text("path"), ::change) }
                                        "slideshow", "video" -> SlideWidget(item) { app.configureSlides(item, ::change) }
                                        "note" -> NoteView(item) { app.editNote(item, ::change) }
                                        "bookmarks" -> BookmarksView(tab)
                                        "status" -> StatusView(tab) { px ->
                                            // Grows or shrinks to fit what it shows, until you size it yourself.
                                            if (item.flag("sized")) return@StatusView
                                            val need = kotlin.math.ceil((px + with(density) { 32.dp.toPx() }) / rowPx).toInt()
                                                .coerceAtLeast(kind.minH)
                                            if (move == null && need != item.h) change(item.id) { it.h = need }
                                        }
                                    }
                                }
                            }
                            if (!editing) content()
                            else EditChrome(
                                active = active,
                                lifted = active && !m!!.resize,
                                onRemove = {
                                    val before = if (wide) s.homeLayoutWide else s.homeLayout
                                    save(items().filter { it.id != item.id })
                                    app.ui.snack("Removed ${kind.label}", "Undo") { s.update { if (wide) homeLayoutWide = before else homeLayout = before } }
                                },
                                onTap = { app.configureWidget(item, ::change) },
                                onMoveStart = { at -> begin(item, false, at) },
                                onResizeStart = { at -> begin(item, true, at) },
                                onDrag = ::drag,
                                onEnd = ::end,
                                content = content,
                            )
                        }
                    }
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            editing,
            Modifier.align(Alignment.TopCenter),
            enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 500f)) { -it } +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)),
            exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(200)) { -it } +
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)),
        ) {
            Surface(
                Modifier.padding(8.dp).fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(28.dp),
                shadowElevation = 4.dp,
            ) {
                Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ app.showAddWidget { kind -> app.addWidget(kind, cols, ::items, ::save, ::change) } }) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Add widget")
                    }
                    IconButton({ app.showBackgroundSheet() }) { Icon(Icons.Rounded.Wallpaper, "Background") }
                    IconButton({
                        app.ui.launch {
                            if (app.ui.confirm(
                                    "Reset the home screen?",
                                    "Your widgets go back to the greeting, search and shortcuts. Your shortcuts stay.",
                                    yes = "Reset",
                                )
                            ) resetLayout()
                        }
                    }) { Icon(Icons.Rounded.RestartAlt, "Reset") }
                    Spacer(Modifier.weight(1f))
                    Button({ setEditing(false) }) { Text("Done") }
                }
            }
        }

        // While a shortcut is held: drop it on Edit or Remove.
        androidx.compose.animation.AnimatedVisibility(
            visible = shortcutDrag.link != null,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = androidx.compose.animation.slideInVertically { -it } + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.slideOutVertically { -it } + androidx.compose.animation.fadeOut(),
        ) {
            Row(Modifier.padding(8.dp).fillMaxWidth()) {
                DropZone("edit", "Edit", Icons.Outlined.Edit, MaterialTheme.colorScheme.primary, shortcutDrag, Modifier.weight(1f))
                DropZone("remove", "Remove", Icons.Outlined.DeleteOutline, MaterialTheme.colorScheme.error, shortcutDrag, Modifier.weight(1f))
            }
        }

        // The shortcut under the finger, which glides into its place when dropped.
        shortcutDrag.link?.let { link ->
            var origin by remember { mutableStateOf(Offset.Zero) }
            Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
                var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(0, 0)) }
                val landing = shortcutDrag.landing
                val lift by androidx.compose.animation.core.animateFloatAsState(if (landing) 1f else 1.12f, label = "lift")
                Box(
                    Modifier.offset {
                        val c = shortcutDrag.centre() ?: shortcutDrag.finger
                        IntOffset((c.x - origin.x - size.width / 2f).roundToInt(), (c.y - origin.y - size.height / 2f).roundToInt())
                    }.onSizeChanged { size = it }.scale(lift)
                        // Over a pane's edge or another pane the drop hints draw it instead.
                        .graphicsLayer { alpha = if (shortcutDrag.out) 0f else 1f },
                ) {
                    ShortcutTile(onBg, true, link.title, { ShortcutIcon(link) }, lifted = !landing)
                }
            }
        }

        // With a slideshow background: keep the picture showing now on every new tab, or let it change again.
        if (slides != null && !editing) {
            val pinned = slides.pin != null
            val tint by androidx.compose.animation.animateColorAsState(
                if (pinned) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.35f), label = "pinBg",
            )
            IconButton(
                onClick = {
                    val now = SlideConfig.parse(s.homeBgSlides)
                    val next = if (now.pin != null) now.copy(pin = null) else now.copy(pin = slideShowing)
                    if (next.pin == null && now.pin == null) return@IconButton
                    s.update { homeBgSlides = next.toJson() }
                    app.ui.toast(if (next.pin != null) "New tabs keep this picture" else "New tabs change pictures again")
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(40.dp).clip(CircleShape).background(tint),
                tip = if (pinned) "Let new tabs change pictures" else "Keep this picture on new tabs",
            ) {
                Icon(
                    if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    if (pinned) "Let new tabs change pictures" else "Keep this picture on new tabs",
                    Modifier.size(20.dp), tint = if (pinned) MaterialTheme.colorScheme.onPrimary else Color.White,
                )
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            !editing,
            Modifier.align(Alignment.BottomEnd),
            enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f)) + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(160)) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)),
        ) {
            FilledTonalIconButton({ setEditing(true) }, Modifier.padding(12.dp)) {
                Icon(Icons.Outlined.DashboardCustomize, "Edit home")
            }
        }
    }
}

@Composable
private fun DropZone(key: String, label: String, icon: ImageVector, color: Color, drag: ShortcutDrag, modifier: Modifier) {
    val on = drag.spot == key
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.padding(horizontal = 4.dp).height(52.dp)
            .onGloballyPositioned { drag.spots[key] = it.boundsInRoot() }
            .shadow(6.dp, RoundedCornerShape(26.dp))
            .background(if (on) color else cs.surfaceContainerHigh, RoundedCornerShape(26.dp)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (on) Color.White else cs.onSurface)
        Spacer(Modifier.width(8.dp))
        Text(label, color = if (on) Color.White else cs.onSurface, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EditChrome(
    active: Boolean,
    lifted: Boolean,
    onRemove: () -> Unit,
    onTap: () -> Unit,
    onMoveStart: (Offset) -> Unit,
    onResizeStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onEnd: () -> Unit,
    content: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tap by rememberUpdatedState(onTap)
    val moveStart by rememberUpdatedState(onMoveStart)
    val resizeStart by rememberUpdatedState(onResizeStart)
    val dragBy by rememberUpdatedState(onDrag)
    val finish by rememberUpdatedState(onEnd)
    val scale by animateFloatAsState(if (lifted) 1.03f else 1f, tween(160), label = "lift")
    val body = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val handle = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    fun Array<androidx.compose.ui.layout.LayoutCoordinates?>.screen(p: Offset): Offset =
        this[0]?.takeIf { it.isAttached }?.localToRoot(p) ?: p
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().scale(scale)
                .onGloballyPositioned { body[0] = it }
                .pointerInput(Unit) { detectTapGestures(onTap = { tap() }) }
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { moveStart(body.screen(it)) },
                        onDrag = { c, _ -> c.consume(); dragBy(body.screen(c.position)) },
                        onDragEnd = { finish() },
                        onDragCancel = { finish() },
                    )
                },
        ) {
            // The widget is shown but doesn't take touches while editing.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {}) { content() }
            Box(
                Modifier.fillMaxSize().padding(2.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(cs.primary.copy(alpha = 0.04f))
                    .border(if (active) 2.dp else 1.5.dp, cs.primary.copy(alpha = if (active) 1f else 0.55f), RoundedCornerShape(24.dp)),
            )
        }
        Badge(Icons.Rounded.Close, cs.error, Modifier.align(Alignment.TopStart).offset((-4).dp, (-4).dp).clickable(onClick = onRemove))
        Badge(
            Icons.Rounded.OpenInFull, cs.primary,
            Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).onGloballyPositioned { handle[0] = it }.pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { resizeStart(handle.screen(it)) },
                    onDrag = { c, _ -> c.consume(); dragBy(handle.screen(c.position)) },
                    onDragEnd = { finish() },
                    onDragCancel = { finish() },
                )
            },
            rotate = 90f,
        )
    }
}

@Composable
private fun Badge(icon: ImageVector, color: Color, modifier: Modifier, rotate: Float = 0f) {
    Box(
        modifier.size(30.dp).shadow(4.dp, CircleShape).clip(CircleShape).background(color)
            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(16.dp).rotate(rotate), tint = Color.White) }
}

// Changing widgets

private fun AppState.addWidget(kind: HomeKind, cols: Int, items: () -> List<HomeItem>, save: (List<HomeItem>) -> Unit, change: (String, (HomeItem) -> Unit) -> Unit) {
    val list = items()
    val (x, y) = HomeLayout.freeSpot(list, kind.w, kind.h, cols)
    val item = HomeItem("${kind.type}_${System.nanoTime()}", kind.type, x, y, kind.w, kind.h)
    save(list + item)
    if (kind.type == "photo") pickWidgetPhoto(item.id, null, change)
    if (kind.type == "note") editNote(item, change)
}

private fun AppState.pickWidgetPhoto(id: String, old: String?, change: (String, (HomeItem) -> Unit) -> Unit) = ui.launch {
    val path = photos.pickAndKeep("widget", 1600) ?: return@launch
    change(id) { it.config["path"] = path }
    if (old != null) runCatching { File(old).delete() }
}

private fun AppState.editNote(item: HomeItem, change: (String, (HomeItem) -> Unit) -> Unit) = ui.launch {
    val result = ui.dialog<Pair<String, Int>> {
        var text by remember { mutableStateOf(item.text("text") ?: "") }
        var tint by remember { mutableStateOf((item.number("tint") ?: 0.0).toInt()) }
        AlertDialog(
            onDismissRequest = { close() },
            title = { Text("Note") },
            text = {
                Column {
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), placeholder = { Text("Write something") }, minLines = 3, maxLines = 8)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        noteTints.forEachIndexed { t, c ->
                            Box(
                                Modifier.padding(horizontal = 4.dp).size(30.dp).clip(CircleShape).background(c)
                                    .border(if (t == tint) 3.dp else 1.dp, if (t == tint) MaterialTheme.colorScheme.primary else Color(0x1F000000), CircleShape)
                                    .clickable { tint = t },
                            )
                        }
                    }
                }
            },
            confirmButton = { Button({ close(text to tint) }) { Text("Save") } },
            dismissButton = { TextButton({ close() }) { Text("Cancel") } },
        )
    } ?: return@launch
    change(item.id) { it.config["text"] = result.first; it.config["tint"] = result.second }
}

private fun AppState.configureWidget(item: HomeItem, change: (String, (HomeItem) -> Unit) -> Unit) {
    when (item.type) {
        "clock" -> ui.launch {
            ui.sheet<Unit> {
                var style by remember { mutableStateOf(item.text("style") ?: "digital") }
                var seconds by remember { mutableStateOf(item.flag("seconds")) }
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    Text("Clock", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val options = listOf(Triple("digital", "Digital", Icons.Outlined.LooksOne), Triple("analog", "With hands", Icons.Rounded.Schedule))
                        options.forEachIndexed { i, (key, label, icon) ->
                            SegmentedButton(
                                selected = style == key,
                                onClick = { style = key; change(item.id) { it.config["style"] = key } },
                                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                                icon = { Icon(icon, null, Modifier.size(18.dp)) },
                            ) { Text(label) }
                        }
                    }
                    if (style == "digital") {
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Show seconds", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Switch(seconds, { v -> seconds = v; change(item.id) { it.config["seconds"] = v } })
                        }
                    }
                }
            }
        }
        "photo" -> if (item.text("path") == null) pickWidgetPhoto(item.id, null, change) else ui.launch {
            val pick = ui.sheet<String> {
                Column(Modifier.padding(bottom = 16.dp)) {
                    Text("Photo", Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
                    SheetRow(Icons.Rounded.RotateRight, "Turn a quarter", "For a photo that shows sideways") { close("turn") }
                    SheetRow(Icons.Outlined.PhotoLibrary, "Choose another photo") { close("pick") }
                }
            }
            when (pick) {
                "turn" -> change(item.id) { it.config["turn"] = (((it.number("turn") ?: 0.0).toInt() + 90) % 360).toDouble() }
                "pick" -> pickWidgetPhoto(item.id, item.text("path"), change)
            }
        }
        "slideshow", "video" -> configureSlides(item, change)
        "note" -> editNote(item, change)
        else -> ui.toast("Hold and drag to move it. Drag the corner to resize.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun AppState.showAddWidget(onPick: (HomeKind) -> Unit) = ui.launch {
    val kind = ui.sheet<HomeKind> {
        val density = LocalDensity.current
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
            Text("Add a widget", Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp), style = MaterialTheme.typography.titleMedium)
            BoxWithConstraints {
                val cols = if (maxWidth > 520.dp) 3 else 2
                val w = with(density) { ((constraints.maxWidth - (10.dp * (cols - 1)).roundToPx()) / cols).toDp() }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (k in HomeKinds.list) {
                        Surface(
                            onClick = { close(k) },
                            modifier = Modifier.width(w),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Icon(widgetIcon(k.type), null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(10.dp))
                                Text(k.label, style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(2.dp))
                                Text(k.about, maxLines = 2, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    if (kind != null) onPick(kind)
}

private fun widgetIcon(type: String): ImageVector = when (type) {
    "greeting" -> Icons.Rounded.WavingHand
    "clock" -> Icons.Rounded.Schedule
    "search" -> Icons.Rounded.Search
    "shortcuts" -> Icons.Rounded.Apps
    "photo" -> Icons.Outlined.PhotoLibrary
    "slideshow" -> Icons.Outlined.PhotoLibrary
    "video" -> Icons.Rounded.Movie
    "note" -> Icons.Outlined.StickyNote2
    "bookmarks" -> Icons.Outlined.BookmarkBorder
    else -> Icons.Outlined.Shield
}

/** Pick, remove or dim the home background photo. */
fun AppState.showBackgroundSheet() = ui.launch {
    val s = settings
    ui.sheet<Unit> {
        Column(Modifier.padding(bottom = 8.dp)) {
            SheetRow(Icons.Outlined.PhotoLibrary, "Slideshow", hint = if (s.homeBgSlidesOn) "On: photos change with a fade" else "Several photos or folders, changing on their own or with each new tab") {
                close()
                showBackgroundSlides()
            }
            SheetRow(Icons.Outlined.PhotoLibrary, "Choose a photo") {
                close()
                ui.launch {
                    val path = photos.pickAndKeep("home_bg", 2560) ?: return@launch
                    val old = s.homeBackground
                    s.update { homeBackground = path; homeBgSlidesOn = false; homeBgScale = 1.0; homeBgX = 0.0; homeBgY = 0.0 }
                    if (old != null && old != path) runCatching { File(old).delete() }
                }
            }
            if (s.homeBackground != null || s.homeBgSlidesOn) {
                SheetRow(Icons.Outlined.HideImage, "Use the plain background") {
                    val old = s.homeBackground
                    s.update { homeBackground = null; homeBgSlidesOn = false }
                    if (old != null) runCatching { File(old).delete() }
                    close()
                }
                if (s.homeBgScale != 1.0 || s.homeBgX != 0.0 || s.homeBgY != 0.0) {
                    SheetRow(Icons.Outlined.PhotoLibrary, "Reset zoom and position", hint = "Pinch with two fingers while editing the home page to change it") {
                        s.update { homeBgScale = 1.0; homeBgX = 0.0; homeBgY = 0.0 }
                        close()
                    }
                }
                Row(Modifier.padding(start = 16.dp, end = 24.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.BrightnessMedium, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Darken the photo", style = MaterialTheme.typography.bodyLarge)
                        Slider(s.homeDim.toFloat(), { v -> s.update { homeDim = v.toDouble() } }, valueRange = 0f..0.7f)
                    }
                }
            }
        }
    }
}


/** A slideshow or video widget on the home page. Empty, it asks for pictures. */
@Composable
private fun SlideWidget(item: HomeItem, onPick: () -> Unit) {
    val config = SlideConfig.parse(item.text("slides"))
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))) {
        if (config.src.isEmpty()) {
            Column(
                Modifier.fillMaxSize().background(cs.surfaceContainerHigh.copy(alpha = 0.85f)).clickable(onClick = onPick),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(if (item.type == "video") Icons.Rounded.Movie else Icons.Outlined.PhotoLibrary, null, tint = cs.primary)
                Spacer(Modifier.height(6.dp))
                Text(if (item.type == "video") "Pick a video" else "Pick photos or a folder", style = MaterialTheme.typography.labelLarge)
            }
        } else SlideShow(config, Modifier.fillMaxSize(), seed = item.id)
    }
}

/** The slideshow or video widget's settings, with a live preview. */
private fun AppState.configureSlides(item: HomeItem, change: (String, (HomeItem) -> Unit) -> Unit) = ui.launch {
    ui.sheet<Unit> {
        var config by remember { mutableStateOf(SlideConfig.parse(item.text("slides")).let { if (item.text("slides") == null && item.type == "video") it.copy(every = 0) else it }) }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            DialogHeader(if (item.type == "video") "Video" else "Slideshow", "Pick what plays, then frame it", if (item.type == "video") Icons.Rounded.Movie else Icons.Outlined.PhotoLibrary)
            Spacer(Modifier.height(14.dp))
            SlideSettings(config, aspect = (item.w * 1.5f / item.h.coerceAtLeast(1)), background = false) { c ->
                config = c
                change(item.id) { it.config["slides"] = c.toJson() }
            }
        }
    }
}


/** The home background slideshow: pictures, folders, timing and framing, with a preview. */
fun AppState.showBackgroundSlides() = ui.launch {
    val s = settings
    ui.sheet<Unit> {
        val screen = androidx.compose.ui.platform.LocalConfiguration.current
        var config by remember { mutableStateOf(SlideConfig.parse(s.homeBgSlides)) }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            DialogHeader("Background slideshow", "Photos and videos behind your home page", Icons.Outlined.PhotoLibrary)
            Spacer(Modifier.height(8.dp))
            SwitchRow(null, "Use a slideshow", "Instead of one photo", s.homeBgSlidesOn) { v -> s.update { homeBgSlidesOn = v } }
            SlideSettings(config, aspect = screen.screenWidthDp.toFloat() / screen.screenHeightDp.coerceAtLeast(1), background = true) { c ->
                config = c
                s.update { homeBgSlides = c.toJson(); if (c.src.isNotEmpty()) homeBgSlidesOn = true }
            }
        }
    }
}
