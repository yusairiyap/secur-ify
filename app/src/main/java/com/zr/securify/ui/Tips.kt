package com.zr.securify.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Every icon button in the app comes from here. It works like Material's,
 * and holding one shows a small tip with its name (taken from its icon's
 * description), unless the button does something of its own on a hold.
 */
class TipHolder {
    var text: String? = null
}

/** The button an icon sits in, so the icon can hand it its name for the tip. */
val LocalTip = compositionLocalOf<TipHolder?> { null }

@Composable
fun Icon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    note(contentDescription)
    androidx.compose.material3.Icon(imageVector, contentDescription, modifier, tint)
}

@Composable
fun Icon(painter: Painter, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    note(contentDescription)
    androidx.compose.material3.Icon(painter, contentDescription, modifier, tint)
}

@Composable
fun Icon(bitmap: ImageBitmap, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    note(contentDescription)
    androidx.compose.material3.Icon(bitmap, contentDescription, modifier, tint)
}

@Composable
private fun note(description: String?) {
    val holder = LocalTip.current ?: return
    if (!description.isNullOrBlank() && holder.text == null) holder.text = description
}

/**
 * Material's icon button, plus a tip on a hold. [tip] names it when its icon
 * has no description; [onLongClick] replaces the tip with an action. [onMenu] opens the button's own
 * menu on a hold or a right click, told where: right under it. With both, the menu is for the right click. It opens for a button that can't be tapped right now too.
 */
@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    tip: String? = null,
    onLongClick: (() -> Unit)? = null,
    onMenu: ((Offset) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val haptics = LocalHapticFeedback.current
    val menu by rememberUpdatedState(onMenu)
    // Near the right edge the menu lines up with the button's other side.
    val wide = with(LocalDensity.current) { 340.dp.toPx() }
    fun open() { at[0]?.takeIf { it.isAttached }?.let { menu?.invoke(it.localToRoot(Offset(if (it.localToRoot(Offset.Zero).x + wide > it.findRootCoordinates().size.width) it.size.width.toFloat() else 0f, it.size.height.toFloat()))) } }
    val holder = remember { TipHolder() }
    val state = rememberTooltipState()
    val scope = rememberCoroutineScope()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = {
            val label = tip ?: holder.text
            if (label != null) PlainTooltip { Text(label) }
        },
        state = state,
        modifier = modifier,
        focusable = false,
        enableUserInput = false,
    ) {
        Box(
            Modifier
                .minimumInteractiveComponentSize()
                // A mouse gets the name by resting on the button, and the hold's action by right clicking.
                .mouseRest({ if ((tip ?: holder.text) != null) scope.launch { state.show() } }, { state.dismiss() })
                .then(if (onMenu != null) Modifier.onGloballyPositioned { at[0] = it }.otherClicks(onRight = { open() }) else if (onLongClick != null) Modifier.otherClicks(onRight = { onLongClick() }) else Modifier)
                .size(40.dp)
                .clip(CircleShape)
                .background(if (enabled) colors.containerColor else colors.disabledContainerColor)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = if (enabled) ripple(bounded = false, radius = 20.dp) else null,
                    // Its menu can be had while there's nothing to tap it for.
                    enabled = enabled || onMenu != null,
                    role = Role.Button,
                    onLongClick = {
                        if (onLongClick != null) onLongClick()
                        else if (onMenu != null) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); open() }
                        else if ((tip ?: holder.text) != null) scope.launch { state.show() }
                    },
                    onClick = { if (enabled) onClick() },
                )
                .then(if (enabled || onMenu == null) Modifier else Modifier.semantics { disabled() }),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides if (enabled) colors.contentColor else colors.disabledContentColor,
                LocalTip provides holder,
            ) { content() }
        }
    }
}
