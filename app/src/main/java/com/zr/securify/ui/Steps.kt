package com.zr.securify.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Steps inside a panel, like folders or a zip file, for an AnimatedContent with [Motion.step]. A back
 * swipe already pulls [back] into view under the finger; letting go finishes the step with [onBack],
 * and moving the finger back puts everything where it was. With no [back] the gesture is left to
 * whatever is around it, which closes the panel. So it is when it isn't [mine], but another pane's.
 */
@Composable
fun <T> rememberSteps(now: T, back: T?, mine: Boolean = true, onBack: () -> Unit): Transition<T> {
    val state = remember { SeekableTransitionState(now) }
    val run = rememberCoroutineScope()
    val here by rememberUpdatedState(now)
    val behind by rememberUpdatedState(back)
    val done by rememberUpdatedState(onBack)
    LaunchedEffect(now) { if (state.currentState != now || state.targetState != now) state.animateTo(now) }
    PredictiveBackHandler(enabled = back != null && mine && dockHasBack()) { progress ->
        try {
            progress.collect { e -> behind?.let { state.seekTo((e.progress * PULL).coerceIn(0f, 1f), it) } }
            done()
        } catch (c: CancellationException) {
            run.launch {
                val stays = here
                if (state.currentState == stays && state.targetState != stays) {
                    animate(state.fraction, 0f) { v, _ -> run.launch { if (v > 0f) state.seekTo(v.coerceAtMost(1f)) } }
                    state.snapTo(stays)
                }
            }
            throw c
        }
    }
    return rememberTransition(state, label = "steps")
}

/** In the panel pinned beside a page, Back is for whichever of the two was touched last. */
@Composable
internal fun dockHasBack(): Boolean = LocalDock.current?.let { it.hasBack && LocalApp.current.ui.overlays.isEmpty() } ?: true

/** How much of the step a whole swipe shows. All of it would look finished before the finger lets go. */
private const val PULL = 0.3f
