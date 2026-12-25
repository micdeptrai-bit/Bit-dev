package com.music.bitchord.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp

object XmasSliderState {
    var on by mutableStateOf(false)
}

/** Kẹo gậy + quả châu, vẽ đè lên ThinSlider (thanh tua và âm lượng). */
internal fun Modifier.xmasSlider(value: Float, idle: Dp, active: Dp): Modifier = drawWithContent {
    drawContent()
    if (!XmasSliderState.on) return@drawWithContent
    val h = ((idle.toPx() + active.toPx()) / 2f)
    val top = (size.height - h) / 2f
    val end = size.width * value.coerceIn(0f, 1f)
    val clip = Path().apply { addRoundRect(RoundRect(0f, top, end, top + h, CornerRadius(h / 2f))) }
    clipPath(clip) {
        drawRect(Color(0xFFD7263D), Offset(0f, top), Size(end, h))
        var x = -h
        while (x < end + h) {
            drawLine(Color.White, Offset(x, top + h), Offset(x + h, top), strokeWidth = h * 0.55f)
            x += h * 1.8f
        }
    }
    val r = h * 1.15f
    val c = Offset(end.coerceIn(r, (size.width - r).coerceAtLeast(r)), size.height / 2f)
    drawRect(Color(0xFFFFD54F), Offset(c.x - r * 0.3f, c.y - r * 1.35f), Size(r * 0.6f, r * 0.45f))
    drawCircle(Color(0xFFC1121F), r, c)
    drawCircle(Color.White.copy(alpha = 0.65f), r * 0.28f, Offset(c.x - r * 0.35f, c.y - r * 0.35f))
}
