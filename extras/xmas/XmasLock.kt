package com.music.bitchord.lockscreen

import android.app.Activity
import android.content.Context
import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.player.XmasSliderState
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

object XmasPrefs {
    var slider by mutableStateOf(false)
        private set
    var clockPinned by mutableStateOf(false)
        private set
    var snow by mutableStateOf(true)
        private set
    var lights by mutableStateOf(true)
        private set
    var stars by mutableStateOf(false)
        private set

    val items = listOf(
        "slider" to "Thanh tua và âm lượng Giáng Sinh",
        "pin" to "Ghim đồng hồ (vị trí và kiểu)",
        "snow" to "Màn khoá: tuyết rơi",
        "lights" to "Màn khoá: dây đèn nháy",
        "stars" to "Màn khoá: sao lấp lánh",
    )

    private fun prefs(c: Context) = c.getSharedPreferences("xmas", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val p = prefs(c)
        slider = p.getBoolean("slider", false)
        clockPinned = p.getBoolean("pin", false)
        snow = p.getBoolean("snow", true)
        lights = p.getBoolean("lights", true)
        stars = p.getBoolean("stars", false)
        XmasSliderState.on = slider
    }

    fun get(key: String) = when (key) {
        "slider" -> slider
        "pin" -> clockPinned
        "snow" -> snow
        "lights" -> lights
        else -> stars
    }

    fun set(c: Context, key: String, v: Boolean) {
        prefs(c).edit().putBoolean(key, v).apply()
        load(c)
    }
}

/** Công tắc trong bảng tuỳ chỉnh của màn khoá. */
@Composable
internal fun XmasLockSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        XmasPrefs.items.forEach { (key, label) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(checked = XmasPrefs.get(key), onCheckedChange = { XmasPrefs.set(context, key, it) })
            }
        }
    }
}

private class Flake(val x: Float, val y: Float, val r: Float, val speed: Float, val phase: Float)

@Composable
private fun XmasOverlay() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val flakes = remember { List(70) { Flake(Random.nextFloat(), Random.nextFloat(), 1f + Random.nextFloat() * 2.5f, 0.03f + Random.nextFloat() * 0.07f, Random.nextFloat() * 6.28f) } }
    var t by remember { mutableFloatStateOf(0f) }
    val moving = XmasPrefs.snow || XmasPrefs.lights || XmasPrefs.stars
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1_000_000_000f }
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            if (XmasPrefs.snow) flakes.forEach { f ->
                val y = ((f.y + t * f.speed) % 1f) * size.height
                val x = f.x * size.width + sin(t + f.phase) * 12.dp.toPx()
                drawCircle(Color.White.copy(alpha = 0.75f), f.r.dp.toPx(), Offset(x, y))
            }
            if (XmasPrefs.stars) flakes.take(18).forEach { f ->
                val a = (sin(t * 2f + f.phase * 3f) + 1f) / 2f
                val c = Offset(f.y * size.width, f.x * size.height * 0.45f)
                val r = (f.r * 2f).dp.toPx() * a
                val gold = Color(0xFFFFE082).copy(alpha = a)
                drawLine(gold, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.5.dp.toPx())
                drawLine(gold, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.5.dp.toPx())
            }
            if (XmasPrefs.lights) {
                val colors = listOf(Color(0xFFFF3B30), Color(0xFFFFD60A), Color(0xFF32D74B), Color(0xFF0A84FF))
                val count = 16
                val wire = Path()
                for (i in 0..120) {
                    val p = i / 120f
                    val y = 4.dp.toPx() + kotlin.math.abs(sin(p * 4 * PI.toFloat())) * 14.dp.toPx()
                    if (i == 0) wire.moveTo(0f, y) else wire.lineTo(p * size.width, y)
                }
                drawPath(wire, Color(0xFF1B5E20), style = Stroke(2.dp.toPx()))
                for (i in 0 until count) {
                    val p = (i + 0.5f) / count
                    val c = Offset(p * size.width, 8.dp.toPx() + kotlin.math.abs(sin(p * 4 * PI.toFloat())) * 14.dp.toPx())
                    val glow = 0.45f + 0.55f * (sin(t * 3f + i * 1.7f) + 1f) / 2f
                    drawCircle(colors[i % 4].copy(alpha = glow * 0.3f), 9.dp.toPx(), c)
                    drawCircle(colors[i % 4].copy(alpha = glow), 4.dp.toPx(), c)
                }
            }
        }
        Text(
            text = if (XmasPrefs.clockPinned) "🔒 Đã ghim" else "📌 Ghim",
            color = Color.White,
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 28.dp, end = 12.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable { XmasPrefs.set(context, "pin", !XmasPrefs.clockPinned) }
                .padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

/** Lớp phủ nằm trên màn khoá; chỗ không có nút thì chạm lọt xuống dưới. */
internal fun attachXmasOverlay(activity: Activity) {
    XmasPrefs.load(activity)
    activity.addContentView(
        ComposeView(activity).apply { setContent { XmasOverlay() } },
        ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
    )
}
