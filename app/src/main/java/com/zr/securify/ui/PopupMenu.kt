package com.zr.securify.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
import kotlin.math.roundToInt

/**
 * A floating menu: it grows out of the spot you pressed, stays inside the
 * screen, and closes when you tap anywhere else or go back.
 */
@Composable
internal fun PopupOverlay(ui: Ui, o: Overlay, scope: OverlayScope) {
    val shown = remember(o) { Animatable(0f) }
    LaunchedEffect(o.closing) {
        if (o.closing) {
            shown.animateTo(0f, tween(if (o.gentle) 220 else 130, easing = FastOutSlowInEasing))
            ui.remove(o)
        } else {
            // The first frame also builds the card, and starting before it's done would skip the beginning.
            if (o.gentle) { withFrameNanos { }; withFrameNanos { } }
            shown.animateTo(1f, if (o.gentle) spring(dampingRatio = 0.86f, stiffness = 320f) else spring(dampingRatio = 0.82f, stiffness = 900f))
        }
    }
    val seen by animateFloatAsState(if (o.ghost) 0f else 1f, tween(140), label = "seen")
    BackHandler(enabled = !o.closing && ui.overlays.lastOrNull() === o) { scope.close(null) }
    val density = LocalDensity.current
    val dir = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing
    val margin = with(density) { 8.dp.roundToPx() }
    Box(
        Modifier
            .fillMaxSize()
            .then(if (o.live) Modifier else Modifier.deafOnceClosed(o))
            .graphicsLayer { alpha = (shown.value * seen).coerceIn(0f, 1f) }
            .then(
                if (o.live) Modifier
                else Modifier.background(Color.Black.copy(alpha = 0.10f)).pointerInput(o) { detectTapGestures { if (o.onMouse?.invoke(it, true) != true) scope.close(null) } }.pointerInput(o) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val c = e.changes.firstOrNull() ?: continue
                            if (c.type == PointerType.Mouse && !c.pressed && (e.type == PointerEventType.Move || e.type == PointerEventType.Enter) && !o.card.contains(c.position)) o.onMouse?.invoke(c.position, false)
                        }
                    }
                },
            ),
    ) {
        var origin = TransformOrigin(0f, 0f)
        // Gone along to something else, it glides there instead of jumping.
        val to = o.moved ?: o.anchor
        val glide = remember(o) { if (o.anchor.isSpecified) Animatable(o.anchor, Offset.VectorConverter) else null }
        LaunchedEffect(to) { if (glide != null && glide.targetValue != to) glide.animateTo(to, spring(dampingRatio = 0.9f, stiffness = 700f)) }
        Layout(
            content = {
                Box(
                    Modifier.graphicsLayer {
                        val v = shown.value
                        // Fading here as well would cut a gliding card, and its shadow, off at its edges.
                        if (!o.gentle) alpha = v.coerceIn(0f, 1f)
                        val small = if (o.gentle) 0.9f else 0.82f
                        scaleX = small + (1f - small) * v
                        scaleY = small + (1f - small) * v
                        // Slides out of the text, away from it.
                        if (o.gentle) translationY = (1f - v) * 14.dp.toPx() * if (origin.pivotFractionY > 0.5f) 1f else -1f
                        transformOrigin = origin
                    },
                ) { o.content(scope) }
            },
        ) { measurables, constraints ->
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val top = insets.getTop(density) + margin
            val bottom = h - insets.getBottom(density) - margin
            val left = insets.getLeft(density, dir) + margin
            val right = w - insets.getRight(density, dir) - margin
            val p = measurables.first().measure(
                Constraints(maxWidth = (right - left).coerceAtLeast(0), maxHeight = (bottom - top).coerceAtLeast(0)),
            )
            if (o.live && !o.stays) {
                // Under the selected text, past its handles; above it when there's more room there.
                val s = o.spot
                val tall = maxOf(p.height, 320.dp.roundToPx())
                val under = s.bottom.roundToInt() + 44.dp.roundToPx()
                val over = s.top.roundToInt() - 14.dp.roundToPx()
                val below = under + tall <= bottom || bottom - under >= over - top
                val x = (s.center.x.roundToInt() - p.width / 2).coerceIn(left, (right - p.width).coerceAtLeast(left))
                val y = (if (below) under else over - p.height).coerceIn(top, (bottom - p.height).coerceAtLeast(top))
                origin = TransformOrigin(((s.center.x - x) / p.width.coerceAtLeast(1)).coerceIn(0f, 1f), if (below) 0f else 1f)
                o.card = Rect(x.toFloat(), y.toFloat(), (x + p.width).toFloat(), (y + p.height).toFloat())
                return@Layout layout(w, h) { p.place(x, y) }
            }
            val at = glide?.value ?: Offset(w / 2f, h / 2f)
            // Opens to the right of and below the finger, and flips when there's no room.
            var x = at.x.roundToInt()
            if (x + p.width > right) x = at.x.roundToInt() - p.width
            x = x.coerceIn(left, (right - p.width).coerceAtLeast(left))
            var y = at.y.roundToInt()
            // A gentle one leaves room to grow, so it doesn't jump to the other side when more arrives.
            val tall = if (o.gentle) maxOf(p.height, 320.dp.roundToPx()) else p.height
            if (y + tall > bottom && (!o.gentle || at.y - top > bottom - at.y)) y = at.y.roundToInt() - p.height
            y = y.coerceIn(top, (bottom - p.height).coerceAtLeast(top))
            origin = TransformOrigin(
                ((at.x - x) / p.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                ((at.y - y) / p.height.coerceAtLeast(1)).coerceIn(0f, 1f),
            )
            o.card = Rect(x.toFloat(), y.toFloat(), (x + p.width).toFloat(), (y + p.height).toFloat())
            layout(w, h) { p.place(x, y) }
        }
    }
}

/** The card a floating menu sits on, in the app's sheet colour. */
@Composable
fun FloatingCard(width: Dp = 260.dp, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        Modifier.widthIn(min = 200.dp, max = width).pointerInput(Unit) { detectTapGestures { } },
        shape = RoundedCornerShape(22.dp),
        color = App.colors.sheet,
        tonalElevation = 2.dp,
        shadowElevation = 14.dp,
        border = BorderStroke(0.5.dp, cs.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) { content() }
    }
}

/** One line of a floating menu. */
@Composable
fun FloatingRow(
    icon: ImageVector?,
    label: String,
    hint: String? = null,
    tint: Color? = null,
    enabled: Boolean = true,
    active: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    /** Touch handling of its own, like a drag. It gets each touch before the tap does. */
    touch: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    /** In place of [icon], for one that's a picture. */
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val fg = when {
        !enabled -> cs.onSurface.copy(alpha = 0.38f)
        tint != null -> tint
        else -> cs.onSurface
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) cs.primary.copy(alpha = 0.12f) else Color.Transparent)
            .rightHold(onLongClick.takeIf { enabled })
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
            .then(touch)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(14.dp)) }
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (active) cs.primary else if (tint != null || !enabled) fg else cs.onSurfaceVariant)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            if (hint != null) Text(hint, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** A thin line between groups in a floating menu. */
@Composable
fun FloatingDivider() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp, horizontal = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

/** A small heading at the top of a floating menu: what was pressed. */
@Composable
fun FloatingHeader(title: String, subtitle: String? = null, lead: (@Composable () -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        if (lead != null) {
            lead()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(2.dp))
}
