package com.zr.securify.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.zr.securify.data.ToolWidget
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// Moving the toolbar's buttons, the menu's items and the title bar's widgets with the mouse. A finger holds them
// for their menu, so only a mouse picks them up: pressed and moved, without a wait.

/**
 * Lets a mouse carry one of the things in here. [find] says what's at a spot, [start] picks it up, [move] follows,
 * and [end] hears whether it was let go or the drag was broken off. Spots are in window pixels. It sits on what holds
 * the things and not on each of them, since they're built again as they change places.
 */
@Composable
internal fun Modifier.mouseCarry(find: (Offset) -> String?, start: (String, Offset) -> Unit, move: (Offset) -> Unit, end: (dropped: Boolean) -> Unit): Modifier {
    val seek by rememberUpdatedState(find)
    val begin by rememberUpdatedState(start)
    val go by rememberUpdatedState(move)
    val finish by rememberUpdatedState(end)
    val spot = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onGloballyPositioned { spot[0] = it }.pointerInput(Unit) {
        fun root(at: Offset) = spot[0]?.takeIf { it.isAttached }?.localToRoot(at)
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            val from = root(down.position) ?: return@awaitEachGesture
            val id = seek(from) ?: return@awaitEachGesture
            var carrying = false
            try {
                while (true) {
                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) { if (carrying) { c.consume(); carrying = false; finish(true) }; break }
                    if (!carrying && (c.position - down.position).getDistance() > 6.dp.toPx()) { carrying = true; begin(id, from) }
                    if (carrying) { c.consume(); root(c.position)?.let(go) }
                }
            } finally { if (carrying) finish(false) }
        }
    }
}

/** This list with the things in [part] in the order they have there. Everything else stays where it is. */
internal fun <T> List<T>.withOrder(part: List<T>): List<T> {
    val moved = part.toSet()
    val next = part.iterator()
    return map { if (it in moved && next.hasNext()) next.next() else it }
}

/** [order] with [id] at the mouse: after everything whose middle is left of [x]. */
internal fun ordered(order: List<String>, id: String, x: Float, middles: Map<String, Float>): List<String> {
    val rest = order - id
    return rest.toMutableList().apply { add(rest.count { (middles[it] ?: Float.MAX_VALUE) < x }, id) }
}

/** A toolbar button or a toolbar widget that the mouse carries. There's one for the whole app. */
@Stable
internal class BarCarry(private val app: AppState) {
    var button by mutableStateOf<String?>(null)
        private set
    var widget by mutableStateOf<String?>(null)
        private set
    /** The pane whose toolbar it came from. */
    var pane by mutableStateOf<String?>(null)
        private set
    /** Where the mouse is, and where on the thing it holds on to. */
    var at by mutableStateOf(Offset.Zero)
        private set
    var grab = Offset.Zero
        private set
    /** What's in the bar, in the order it would have if it was let go now. A widget on its way out isn't in it. */
    var order by mutableStateOf<List<String>>(emptyList())
        private set
    /** A widget that's out of the bar, and would float here. */
    var out by mutableStateOf(false)
        private set
    /** A floating widget on its way around, and where it's drawn. */
    var floating by mutableStateOf<String?>(null)
        private set
    var face by mutableStateOf(Rect.Zero)
        private set
    /** The pane whose bar it's close to, and the one whose bar it would go into if it was let go now. */
    var near by mutableStateOf<String?>(null)
        private set
    var into by mutableStateOf<String?>(null)
        private set
    /** The bar's widgets with it among them, where it would go. */
    private var spotFor by mutableIntStateOf(0)

    private var was = emptyList<String>()
    private var bar = Rect.Zero
    private var ease: Job? = null

    /** Where the buttons, with the address among them, and the widgets of each pane's bar are, in window pixels. */
    val spots = HashMap<String, Rect>()
    /** Where the widgets of a bar are all together. */
    val widgets = HashMap<String, Rect>()
    /** The bar that widgets can be put in, per pane: where it is, how many it has room for, and whether it's the title bar. */
    class Zone(private val spot: Array<Rect>, val room: Int, val title: Boolean) { val at get() = spot[0] }
    val zones = HashMap<String, Zone>()
    fun key(pane: String, id: String) = "$pane|$id"
    fun spotAt(pane: String, p: Offset, of: List<String>) = of.firstOrNull { spots[key(pane, it)]?.contains(p) == true }
    private fun middles(pane: String) = order.associateWith { spots[key(pane, it)]?.center?.x ?: Float.MAX_VALUE }

    fun lift(pane: String, id: String, isWidget: Boolean, all: List<String>, from: Offset, bar: Rect) {
        ease?.cancel()
        this.bar = bar
        this.pane = pane
        was = all; order = all; at = from; out = false
        grab = spots[key(pane, id)]?.let { from - it.center } ?: Offset.Zero
        if (isWidget) widget = id else button = id
    }

    /** [slack] is how far past the bar's edges still counts as in it. */
    fun follow(to: Offset, slack: Float) {
        val p = pane ?: return
        at = to
        val id = button ?: widget ?: return
        val near = to.y > bar.top - slack && to.y < bar.bottom + slack && (widget == null || to.x > bar.left - slack * 3 && to.x < bar.right + slack * 3)
        out = widget != null && !near
        val now = when { near -> ordered(if (id in order) order else order + id, id, to.x, middles(p)); widget != null -> order - id; else -> was }
        if (now != order) order = now
    }

    /** Lets go of it. Answers with the order it ended in, or null when nothing changed or the drag was broken off. */
    fun drop(dropped: Boolean): List<String>? = order.takeIf { dropped && it != was }.also { button = null; widget = null; pane = null }

    /** The size the floating face of the carried widget has, to put it down exactly where it's seen. */
    internal var ghost = IntSize.Zero

    /** Puts the carried widget over the pages, right where it is, and then lets it go to the nearer side like any other. */
    fun float(id: String, area: Rect, pad: Float) {
        val roomX = area.width - ghost.width - pad * 2
        val roomY = area.height - ghost.height - pad * 2
        val x = if (roomX > 0) ((at.x - ghost.width / 2f - area.left - pad) / roomX).coerceIn(0f, 1f) else 0f
        val y = if (roomY > 0) ((at.y - ghost.height / 2f - area.top - pad) / roomY).coerceIn(0f, 1f) else 0f
        app.changeToolWidget(id) { it.copy(place = "float", x = x, y = y) }
        ease = app.ui.launch {
            kotlinx.coroutines.delay(120)
            app.changeToolWidget(id) { if (it.place == "float") it.copy(x = if (x < 0.5f) 0f else 1f) else it }
        }
    }

    /**
     * Follows a floating widget that's being dragged to [p], with its face at [face]. Within [reach] of a bar it says so,
     * and over one the others make room for it. [slack] is how far past the bar's edges still counts as over it.
     */
    fun hover(id: String, p: Offset, face: Rect, slack: Float, reach: Float) {
        at = p
        this.face = face
        if (floating != id) floating = id
        val z = zones.entries.filter { (_, z) -> p.x in z.at.left..z.at.right && p.y < z.at.bottom + reach && p.y > z.at.top - reach }.minByOrNull { (_, z) -> abs(p.y - z.at.center.y) }
        if (near != z?.key) near = z?.key
        val over = z?.takeIf { (_, z) -> p.y < z.at.bottom + slack && inBar().size < z.room }?.key
        if (over != null) spotFor = place(id, over, p.x).indexOf(id)
        if (into != over) into = over
    }

    /** It was let go, or the drag was broken off. True when it went into the bar. */
    fun settle(id: String, dropped: Boolean): Boolean {
        val bar = into.takeIf { dropped }
        val list = docked(id, spotFor)
        floating = null; near = null; into = null
        if (bar != null) app.saveToolWidgets(list)
        return bar != null
    }

    private fun inBar() = app.toolWidgets.filter { it.place == "bar" }.map { it.id }
    private fun place(id: String, bar: String, x: Float) = ordered(inBar() + id, id, x, inBar().associateWith { spots[key(bar, it)]?.center?.x ?: Float.MAX_VALUE })
    private fun docked(id: String, at: Int): List<ToolWidget> {
        val order = inBar().toMutableList().apply { add(at.coerceIn(0, size), id) }
        return app.toolWidgets.map { if (it.id == id) it.copy(place = "bar") else it }.byId(app.toolWidgets.map { it.id }.withOrder(order))
    }

    /** The toolbar's and floating widgets, with one that's being put back already in its place. */
    val list: List<ToolWidget> get() = floating?.takeIf { into != null }?.let { docked(it, spotFor) } ?: app.toolWidgets
}

/** The widgets in the order of their [ids]. */
internal fun List<ToolWidget>.byId(ids: List<String>): List<ToolWidget> = sortedBy { ids.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }

/** Slides to its new place when its neighbours make it move, while [on]. */
internal fun Modifier.glides(on: Boolean): Modifier = composed {
    val last = remember { arrayOfNulls<Offset>(1) }
    var off by remember { mutableStateOf(Offset.Zero) }
    val job = remember { arrayOfNulls<Job>(1) }
    val scope = rememberCoroutineScope()
    onPlaced { c ->
        val now = c.positionInParent()
        val was = last[0]
        last[0] = now
        if (was == null || was == now || !on) return@onPlaced
        // Set back at once, so it isn't seen in its new place before it has gone there.
        off += was - now
        job[0]?.cancel()
        job[0] = scope.launch { Animatable(off, Offset.VectorConverter).animateTo(Offset.Zero, spring(dampingRatio = 0.85f, stiffness = 600f)) { off = value } }
    }.graphicsLayer { translationX = off.x; translationY = off.y }
}

/** What the mouse carries, drawn over everything. */
@Composable
internal fun BarCarryLayer(carry: BarCarry) {
    val app = LocalApp.current
    val cs = MaterialTheme.colorScheme
    carry.button?.let { id ->
        val def = BarButtons.byId(id) ?: return@let
        Surface(
            Modifier.offset { (carry.at - carry.grab).let { IntOffset((it.x - 22.dp.toPx()).roundToInt(), (it.y - 22.dp.toPx()).roundToInt()) } }.size(44.dp),
            shape = CircleShape, color = cs.primaryContainer, contentColor = cs.onPrimaryContainer, shadowElevation = 8.dp,
        ) { Box(contentAlignment = Alignment.Center) { Icon(def.icon, null) } }
    }
    BarHint(carry)
    val w = carry.widget?.let { id -> app.toolWidgets.firstOrNull { it.id == id } } ?: return
    // Grows from its look in the bar into the one it has over a page.
    val grown by animateFloatAsState(if (carry.out) 1f else 0.86f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "grown")
    LaunchedEffect(w.id) { carry.ghost = IntSize.Zero }
    Box(
        Modifier.offset { IntOffset((carry.at.x - carry.ghost.width / 2f).roundToInt(), (carry.at.y - carry.ghost.height / 2f).roundToInt()) }
            .onSizeChanged { carry.ghost = it }.graphicsLayer { scaleX = grown; scaleY = grown },
    ) { ToolWidgetFace(w, floating = true) }
}

/** Shows a floating widget the way back: the bar lights up, and words under the widget say what letting go does. */
@Composable
private fun BarHint(carry: BarCarry) {
    val cs = MaterialTheme.colorScheme
    val last = remember { arrayOfNulls<BarCarry.Zone>(1) }
    val zone = carry.near?.let { carry.zones[it] }
    if (zone != null) last[0] = zone
    val shown by animateFloatAsState(if (zone != null) 1f else 0f, spring(stiffness = 700f), label = "hint")
    val z = last[0]?.takeIf { shown > 0.01f } ?: return
    val over = carry.into != null
    val full = !over && LocalApp.current.toolWidgets.count { it.place == "bar" } >= z.room
    val name = if (z.title) "title bar" else "toolbar"
    val lit by animateFloatAsState(if (over) 1f else 0.45f, spring(stiffness = 700f), label = "lit")
    if (!full) Canvas(Modifier.offset { IntOffset(z.at.left.roundToInt(), z.at.top.roundToInt()) }.size(with(LocalDensity.current) { DpSize(z.at.width.toDp(), z.at.height.toDp()) })) {
        val r = CornerRadius(12.dp.toPx())
        val inset = 2.dp.toPx()
        val area = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
        drawRoundRect(cs.primary.copy(alpha = 0.16f * lit * shown), Offset(inset, inset), area, r)
        drawRoundRect(
            cs.primary.copy(alpha = lit * shown), Offset(inset, inset), area, r,
            style = Stroke(2.dp.toPx(), pathEffect = if (over) null else PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
        )
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val room = LocalWindowInfo.current.containerSize.width
    Surface(
        Modifier.offset {
            val gap = 10.dp.toPx()
            IntOffset(
                (carry.face.center.x - size.width / 2f).coerceIn(gap, (room - size.width - gap).coerceAtLeast(gap)).roundToInt(),
                (maxOf(carry.face.bottom, z.at.bottom) + gap).roundToInt(),
            )
        }.onSizeChanged { size = it }.graphicsLayer { alpha = if (size == IntSize.Zero) 0f else shown },
        shape = CircleShape, color = if (over) cs.primary else cs.inverseSurface, contentColor = if (over) cs.onPrimary else cs.inverseOnSurface, shadowElevation = 6.dp,
    ) {
        Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (full) Icons.Rounded.Block else Icons.Rounded.VerticalAlignTop, null, Modifier.size(18.dp))
            Text(
                when { full -> "No room in the $name"; over -> "Let go to put it in the $name"; else -> "Drag it onto the $name to put it back" },
                Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1,
            )
        }
    }
}

/** A faint place in the bar for what's being carried. */
internal fun Modifier.leftBehind(on: Boolean): Modifier = if (on) graphicsLayer { alpha = 0.25f } else this

/** Says where floating widgets can be put back in this pane's bar, and for how many there's [room]. */
@Composable
internal fun WidgetZone(paneId: String, room: Int, title: Boolean, at: Array<Rect>) {
    val app = LocalApp.current
    val carry = app.barCarry
    val mine = !app.model.multiPane || app.model.focusedPane == paneId
    androidx.compose.runtime.SideEffect { if (mine) carry.zones[paneId] = BarCarry.Zone(at, room, title) else carry.zones.remove(paneId) }
    androidx.compose.runtime.DisposableEffect(paneId) { onDispose { carry.zones.remove(paneId) } }
}
