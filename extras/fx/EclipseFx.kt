package com.music.bitchord.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.*
import kotlin.random.Random

private data class Burst(val id: Int, val origin: Offset, val toDark: Boolean)
private var burst by mutableStateOf<Burst?>(null)

@Composable
fun EclipseToggle(dark: Boolean, animate: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val p = remember { Animatable(if (dark) 1f else 0f) }
    var dragging by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    var center by remember { mutableStateOf(Offset.Zero) }
    val haptics = LocalHapticFeedback.current
    val latestDark by rememberUpdatedState(dark)
    LaunchedEffect(dark, dragging) {
        if (!dragging) p.animateTo(if (dark) 1f else 0f, if (animate) spring(0.75f, 300f) else snap())
    }
    fun commit(next: Boolean) {
        if (next == latestDark) return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (animate) burst = Burst((burst?.id ?: 0) + 1, center, next)
        onChange(next)
    }
    val latestCommit by rememberUpdatedState(::commit)
    Canvas(
        modifier
            .size(112.dp, 56.dp)
            .semantics { contentDescription = "Dark mode" }
            .onGloballyPositioned {
                center = it.positionInRoot() + Offset(it.size.width * 0.75f, it.size.height / 2f)
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = p.value; dragging = true },
                    onDragEnd = { latestCommit(drag > 0.5f); dragging = false },
                    onDragCancel = { dragging = false },
                ) { change, dx ->
                    change.consume()
                    drag = (drag + dx / (size.width / 2f)).coerceIn(0f, 1f)
                }
            }
            .toggleable(dark, remember { MutableInteractionSource() }, null, role = Role.Switch) { commit(it) },
    ) {
        val t = (if (dragging) drag else p.value).coerceIn(0f, 1f)
        val r = size.height * 0.42f
        val left = Offset(size.height / 2f, size.height / 2f)
        val sun = Offset(size.width - left.x, left.y)
        val moon = Offset(left.x + (sun.x - left.x) * t, left.y)
        drawRoundRect(
            lerp(Color(0xFFE6E4DF), Color(0xFF101114), t),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
        )
        drawCircle(Brush.radialGradient(listOf(Color(0x99FFE58A), Color.Transparent), sun, r * 1.8f), r * 1.8f, sun)
        drawCircle(Color(0xFFFFF3B0), r, sun)
        // Corona fades in with the eclipse, so it never pops.
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = t), Color.Transparent), moon, r * 1.45f), r * 1.45f, moon)
        drawCircle(lerp(Color(0xFFB9B9BC), Color(0xFF151619), t), r, moon)
        listOf(Triple(-0.3f, -0.25f, 0.22f), Triple(0.32f, 0.1f, 0.16f), Triple(-0.1f, 0.42f, 0.12f)).forEach { (x, y, s) ->
            drawCircle(Color.Black.copy(alpha = 0.14f), r * s, moon + Offset(r * x, r * y))
        }
    }
}

/** Full-screen particle swirl. Takes no pointer input, so touches pass through. */
@Composable
fun EclipseOverlay() {
    val b = burst ?: return
    val time = remember(b.id) { Animatable(0f) }
    LaunchedEffect(b.id) {
        time.animateTo(1f, tween(2200, easing = LinearEasing))
        burst = null
    }
    val seeds = remember {
        val rnd = Random(7)
        List(240) { floatArrayOf(rnd.nextFloat(), rnd.nextFloat(), rnd.nextFloat()) }
    }
    val colors = listOf(Color(0xFFFFD27A), Color(0xFFFF8A4C), Color(0xFFE8607A), Color(0xFF9A7BFF))
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        // Veil in the old theme's colour softens the instant theme swap.
        val veil = (1f - t / 0.35f).coerceIn(0f, 1f)
        drawRect((if (b.toDark) Color(0xFFF2F0EC) else Color(0xFF101114)).copy(alpha = veil * 0.9f))
        val reach = hypot(size.width, size.height)
        seeds.forEach { (a, d, s) ->
            val local = ((t - s * 0.25f) / 0.75f).coerceIn(0f, 1f)
            if (local <= 0f || local >= 1f) return@forEach
            // Outward at nightfall, back into the sun at daybreak.
            val travel = 1f - (1f - local).pow(3)
            val q = if (b.toDark) travel else 1f - travel
            fun at(k: Float): Offset {
                val dist = 28.dp.toPx() + k * reach * (0.2f + d * 0.7f)
                val angle = a * 2f * PI.toFloat() + k * 2.4f
                return b.origin + Offset(cos(angle), sin(angle)) * dist
            }
            val c = local * (colors.size - 1)
            val i = c.toInt().coerceAtMost(colors.size - 2)
            drawLine(
                lerp(colors[i], colors[i + 1], c - i).copy(alpha = sin(local * PI.toFloat())),
                at((q - 0.03f).coerceAtLeast(0f)), at(q),
                strokeWidth = (1f + s * 2f).dp.toPx(), cap = StrokeCap.Round,
            )
        }
    }
}
