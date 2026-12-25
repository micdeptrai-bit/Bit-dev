package com.music.bitchord.lockscreen

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Tâm ảnh bìa và bìa động, tính theo chiều cao màn hình. */
internal const val LockFocusCenter = 0.394f

internal fun lockFocusTop(screen: Float, box: Float): Float =
    (screen * LockFocusCenter - box / 2f).coerceIn(0f, (screen - box).coerceAtLeast(0f))

internal fun Modifier.lockFocus(): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    layout(constraints.maxWidth, constraints.maxHeight) {
        p.place(
            (constraints.maxWidth - p.width) / 2,
            lockFocusTop(constraints.maxHeight.toFloat(), p.height.toFloat()).roundToInt(),
        )
    }
}

private fun ease(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** Lớp phủ màu ảnh bìa, chuyển mượt nhiều bước nên không thấy vạch. */
internal fun lockVeil(tint: Color, top: Float, bottom: Float): Brush {
    val low = lerp(tint, Color.Black, 0.60f)
    val stops = ArrayList<Pair<Float, Color>>()
    for (i in 0..8) {
        val t = i / 8f
        stops += t * 0.20f to tint.copy(alpha = 0.82f * top * (1f - ease(t)))
    }
    for (i in 0..10) {
        val t = i / 10f
        stops += 0.46f + t * 0.20f to tint.copy(alpha = 0.97f * bottom * ease(t))
    }
    stops += 0.80f to lerp(tint, low, 0.5f).copy(alpha = 0.98f * bottom)
    stops += 1f to low.copy(alpha = bottom)
    return Brush.verticalGradient(*stops.toTypedArray())
}

/** Kiểu phụ đề một dòng: player, big, glass. */
internal object LockSub {
    var style by mutableStateOf("player")
    private fun prefs(c: Context) = c.getSharedPreferences("lock_v4", Context.MODE_PRIVATE)
    fun load(c: Context) {
        style = prefs(c).getString("sub", "player") ?: "player"
    }
    fun pick(c: Context, value: String) {
        style = value
        prefs(c).edit().putString("sub", value).apply()
    }
}

@Composable
internal fun LockSubStylePicker() {
    val c = LocalContext.current
    remember { LockSub.load(c) }
    Text("Kiểu phụ đề một dòng", color = Color.White)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("player" to "Trình phát", "big" to "Chữ lớn", "glass" to "Kính").forEach { (key, label) ->
            Text(
                label,
                color = if (LockSub.style == key) Color.Black else Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (LockSub.style == key) Color.White else Color.White.copy(alpha = 0.16f))
                    .clickable { LockSub.pick(c, key) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}
