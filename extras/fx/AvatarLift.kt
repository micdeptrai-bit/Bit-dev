package com.music.bitchord.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.exp

internal class AvatarLiftState {
    var x by mutableFloatStateOf(0f)
    var held by mutableStateOf(false)
}

/** Press and slide along the stack; events are not consumed, so scrolling still works. */
internal fun Modifier.avatarLift(state: AvatarLiftState): Modifier = pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        state.x = down.position.x
        state.held = true
        try {
            do {
                val event = awaitPointerEvent()
                event.changes.firstOrNull { it.id == down.id }?.let { state.x = it.position.x }
            } while (event.changes.any { it.pressed })
        } finally {
            state.held = false
        }
    }
}

internal fun Modifier.avatarLiftItem(state: AvatarLiftState, index: Int, face: Dp): Modifier = composed {
    val strength by animateFloatAsState(if (state.held) 1f else 0f, spring(0.7f, 500f), label = "avatarLift")
    val density = LocalDensity.current
    val widthPx = with(density) { face.toPx() }
    val stepPx = with(density) { (face - 12.dp).toPx() }
    val d = (state.x - (index * stepPx + widthPx / 2f)) / stepPx
    val w = exp(-d * d * 1.6f) * strength
    zIndex(w).graphicsLayer {
        scaleX = 1f + 0.25f * w
        scaleY = scaleX
        translationY = -10.dp.toPx() * w
    }
}
