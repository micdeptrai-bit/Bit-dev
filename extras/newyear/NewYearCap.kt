package com.music.bitchord.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.cos
import kotlin.math.sin

/** Chạm vào mũ trên logo để xem thử màn chúc mừng. */
object NewYearShow {
    var requests by mutableStateOf(0)
}

/** Mũ tiệc vàng đỏ, trên đỉnh nổ pháo hoa. Cùng khung 108x108 với mũ Noel cũ. */
@Composable
fun NewYearCap(modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)))
    Canvas(modifier) {
        scale(size.width / 108f, size.height / 108f, Offset.Zero) {
            val hat = Path().apply {
                moveTo(56f, 22f)
                lineTo(84f, 90f)
                quadraticTo(50f, 108f, 16f, 90f)
                close()
            }
            drawPath(hat, Brush.linearGradient(listOf(Color(0xFFFFF1A8), Color(0xFFFFB300), Color(0xFFC77800)), Offset(20f, 30f), Offset(90f, 100f)))
            clipPath(hat) {
                for (k in 0 until 4) {
                    val y = 40f + k * 20f
                    drawLine(Color(0xFFD50000), Offset(0f, y + 14f), Offset(108f, y - 14f), 8f)
                }
            }
            drawLine(Color(0xFFD50000), Offset(17f, 91f), Offset(50f, 99f), 7f, StrokeCap.Round)
            drawLine(Color(0xFFD50000), Offset(50f, 99f), Offset(83f, 91f), 7f, StrokeCap.Round)
            val c = Offset(56f, 22f)
            val colors = listOf(Color(0xFFFFD700), Color(0xFFFF3B30), Color(0xFF00E5FF), Color(0xFFFF2D9B))
            for (i in 0 until 12) {
                val a = i * 0.5236f
                val r = 8f + 24f * t
                val dir = Offset(cos(a), sin(a))
                drawLine(colors[i % 4].copy(alpha = 1f - t), c + dir * (r * 0.55f), c + dir * r, 3f, StrokeCap.Round)
            }
            drawCircle(Color.White, 6f, c)
        }
    }
}
