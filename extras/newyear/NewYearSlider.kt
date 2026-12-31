package com.music.bitchord.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin

object NewYearSliderState {
    var on by mutableStateOf(true)
}

/** Thanh vàng đỏ có vệt sáng chạy và pháo sáng ở đầu thanh. */
internal fun Modifier.newYearSlider(value: Float, idle: Dp, active: Dp): Modifier = composed {
    if (!NewYearSliderState.on) return@composed Modifier
    val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)))
    Modifier.drawWithContent {
        drawContent()
        val h = (idle.toPx() + active.toPx()) / 2f
        val top = (size.height - h) / 2f
        val end = size.width * value.coerceIn(0f, 1f)
        val round = CornerRadius(h / 2f)
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFB3001B), Color(0xFFFF6B00), Color(0xFFFFD700))), Offset(0f, top), Size(end, h), round)
        val x = end * t
        val w = h * 4f
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.85f), Color.Transparent), x - w, x + w),
            Offset(0f, top), Size(end, h), round,
        )
        val c = Offset(end, size.height / 2f)
        drawCircle(Color(0xFFFFD700).copy(alpha = 0.35f), h * 1.9f, c)
        for (i in 0 until 8) {
            val a = i * 0.785f + t * 6.283f
            val r = h * (if (i % 2 == 0) 2.2f else 1.4f)
            drawLine(Color(0xFFFFF3B0), c, Offset(c.x + cos(a) * r, c.y + sin(a) * r), h * 0.22f)
        }
        drawCircle(Color.White, h * 0.7f, c)
    }
}
