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
import androidx.compose.ui.graphics.toArgb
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

private fun lockShade(color: Color, maxValue: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    // Bìa nhạt được tăng nhẹ độ đậm màu; bìa đen trắng vẫn giữ xám.
    if (hsv[1] > 0.04f) hsv[1] = (hsv[1] * 1.6f).coerceAtMost(0.75f)
    hsv[2] = hsv[2].coerceAtMost(maxValue)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** Lớp phủ màu ảnh bìa, chuyển mượt nhiều bước nên không thấy vạch. */
internal fun lockVeil(tint: Color, top: Float, bottom: Float): Brush {
    // Giữ đúng tông màu của ảnh bìa, chỉ giới hạn độ sáng để chữ trắng còn đọc được.
    val head = lockShade(tint, 0.68f)
    val body = lockShade(tint, 0.46f)
    val foot = lockShade(tint, 0.30f)
    val stops = ArrayList<Pair<Float, Color>>()
    for (i in 0..8) {
        val t = i / 8f
        stops += t * 0.16f to head.copy(alpha = 0.50f * top * (1f - ease(t)))
    }
    for (i in 0..10) {
        val t = i / 10f
        stops += 0.48f + t * 0.20f to body.copy(alpha = 0.94f * bottom * ease(t))
    }
    stops += 0.82f to lerp(body, foot, 0.5f).copy(alpha = 0.95f * bottom)
    stops += 1f to foot.copy(alpha = 0.97f * bottom)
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
