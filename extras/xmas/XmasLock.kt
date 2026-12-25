package com.music.bitchord.lockscreen

import android.app.Activity
import android.content.Context
import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.player.XmasSliderState
import kotlin.math.PI
import kotlin.math.cos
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

    var santa by mutableStateOf(true)
        private set

    val items = listOf(
        "slider" to "Thanh tua và âm lượng Giáng Sinh",
        "pin" to "Ghim đồng hồ (vị trí và kiểu)",
        "snow" to "Màn khoá: tuyết rơi",
        "lights" to "Màn khoá: dây đèn nháy",
        "stars" to "Màn khoá: sao lấp lánh và sao băng",
        "santa" to "Màn khoá: ông già Noel và quà rơi",
    )

    private fun prefs(c: Context) = c.getSharedPreferences("xmas", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val p = prefs(c)
        slider = p.getBoolean("slider", false)
        clockPinned = p.getBoolean("pin", false)
        snow = p.getBoolean("snow", true)
        lights = p.getBoolean("lights", true)
        stars = p.getBoolean("stars", false)
        santa = p.getBoolean("santa", true)
        XmasSliderState.on = slider
    }

    fun get(key: String) = when (key) {
        "slider" -> slider
        "pin" -> clockPinned
        "snow" -> snow
        "lights" -> lights
        "santa" -> santa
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
    val moving = XmasPrefs.snow || XmasPrefs.lights || XmasPrefs.stars || XmasPrefs.santa
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1_000_000_000f }
    }
    val emoji = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textAlign = android.graphics.Paint.Align.CENTER } }
    Canvas(Modifier.fillMaxSize()) {
        fun sticker(text: String, x: Float, y: Float, sizeDp: Float, angle: Float = 0f) {
            drawContext.canvas.nativeCanvas.apply {
                save()
                rotate(angle, x, y)
                emoji.textSize = sizeDp.dp.toPx()
                drawText(text, x, y + emoji.textSize * 0.35f, emoji)
                restore()
            }
        }
        // Tuyết 3 lớp: hạt xa nhỏ, hạt gần là bông 6 cánh xoay tròn
        if (XmasPrefs.snow) flakes.forEachIndexed { i, f ->
            val near = i % 4 == 0
            val y = ((f.y + t * f.speed * (if (near) 1.8f else 1f)) % 1f) * size.height
            val x = f.x * size.width + sin(t * 1.3f + f.phase) * (if (near) 30 else 10).dp.toPx()
            if (near) {
                val r = (f.r * 2.6f).dp.toPx()
                repeat(6) { k ->
                    val g = k * PI.toFloat() / 3f + t * (0.4f + f.speed * 6f)
                    val end = Offset(x + cos(g) * r, y + sin(g) * r)
                    val mid = Offset(x + cos(g) * r * 0.6f, y + sin(g) * r * 0.6f)
                    drawLine(Color.White, Offset(x, y), end, 1.3.dp.toPx())
                    for (side in listOf(-0.8f, 0.8f)) {
                        drawLine(Color.White, mid, Offset(mid.x + cos(g + side) * r * 0.3f, mid.y + sin(g + side) * r * 0.3f), 1.dp.toPx())
                    }
                }
            } else {
                drawCircle(Color.White.copy(alpha = 0.6f), (f.r * 0.8f).dp.toPx(), Offset(x, y))
            }
        }
        if (XmasPrefs.stars) {
            flakes.take(16).forEach { f ->
                val a = ((sin(t * 2.5f + f.phase * 3f) + 1f) / 2f).let { it * it * it }
                val c = Offset(f.y * size.width, f.x * size.height * 0.6f)
                val r = (f.r * 3.5f).dp.toPx() * a
                val star = Path().apply {
                    moveTo(c.x, c.y - r)
                    quadraticTo(c.x, c.y, c.x + r, c.y)
                    quadraticTo(c.x, c.y, c.x, c.y + r)
                    quadraticTo(c.x, c.y, c.x - r, c.y)
                    quadraticTo(c.x, c.y, c.x, c.y - r)
                    close()
                }
                drawCircle(Color(0xFFFFE082).copy(alpha = a * 0.25f), r, c)
                drawPath(star, Color(0xFFFFF3C4).copy(alpha = a))
            }
            // Sao băng mỗi 6 giây
            val m = (t % 6f) / 1.1f
            if (m < 1f) {
                val head = Offset(size.width * (1.05f - m * 1.2f), size.height * (0.08f + m * 0.3f))
                for (k in 0 until 14) {
                    drawCircle(Color.White.copy(alpha = (1f - k / 14f) * (1f - m)), (3.5f - k * 0.22f).dp.toPx(),
                        Offset(head.x + k * 7.dp.toPx(), head.y - k * 4.dp.toPx()))
                }
            }
        }
        if (XmasPrefs.santa) {
            // Quà, kẹo, người tuyết xoay tròn rơi xuống
            listOf("🎁", "🍬", "⛄", "🎄", "🔔", "🎁").forEachIndexed { i, icon ->
                val f = flakes[i + 20]
                val y = ((f.y + t * (0.045f + i * 0.006f)) % 1f) * (size.height * 1.15f) - size.height * 0.07f
                val x = (i + 0.5f) / 6f * size.width + sin(t + f.phase) * 22.dp.toPx()
                sticker(icon, x, y, 24f, sin(t * 1.5f + f.phase) * 35f)
            }
            // Xe tuần lộc bay ngang mỗi 11 giây, rắc bụi vàng
            val p = (t % 11f) / 5.5f
            if (p < 1f) {
                val gap = 36.dp.toPx()
                val lead = size.width * 1.1f - p * (size.width * 1.2f + gap * 4f)
                val base = size.height * 0.3f - sin(p * PI.toFloat()) * size.height * 0.07f
                listOf("🦌", "🦌", "🛷", "🎅").forEachIndexed { i, icon ->
                    sticker(icon, lead + i * gap, base + sin(t * 7f + i * 1.2f) * 6.dp.toPx() - (if (i == 3) 14.dp.toPx() else 0f), if (i < 2) 34f else 40f)
                }
                for (k in 0 until 24) {
                    val x = lead + gap * 3.5f + k * 9.dp.toPx()
                    val y = base + sin(k * 2.4f + t * 9f) * (4f + k).dp.toPx()
                    drawCircle(Color(0xFFFFD54F).copy(alpha = 1f - k / 24f), (1.5f + (k % 3)).dp.toPx(), Offset(x, y))
                }
            }
        }
        if (XmasPrefs.lights) {
            // Dây đèn nằm dưới thanh trạng thái, đung đưa và chạy đuổi màu
            val colors = listOf(Color(0xFFFF3B30), Color(0xFFFFD60A), Color(0xFF32D74B), Color(0xFF0A84FF), Color(0xFFFF2D9B))
            val top = 34.dp.toPx()
            fun wireY(p: Float) = top + kotlin.math.abs(sin(p * 4f * PI.toFloat())) * (13f + sin(t * 1.6f) * 2f).dp.toPx()
            val wire = Path().apply {
                moveTo(0f, wireY(0f))
                for (i in 1..120) lineTo(i / 120f * size.width, wireY(i / 120f))
            }
            drawPath(wire, Color(0xFF1B5E20), style = Stroke(2.5.dp.toPx()))
            for (i in 0 until 14) {
                val p = (i + 0.5f) / 14f
                val c = Offset(p * size.width, wireY(p))
                val color = colors[(i + (t * 2.5f).toInt()) % colors.size]
                val glow = 0.5f + 0.5f * (sin(t * 5f - i * 0.9f) + 1f) / 2f
                rotate(sin(t * 2.2f + i) * 14f, c) {
                    drawCircle(color.copy(alpha = glow * 0.35f), 15.dp.toPx() * glow, Offset(c.x, c.y + 10.dp.toPx()))
                    drawRect(Color(0xFF37474F), Offset(c.x - 3.dp.toPx(), c.y), Size(6.dp.toPx(), 5.dp.toPx()))
                    drawOval(color.copy(alpha = glow), Offset(c.x - 5.dp.toPx(), c.y + 4.dp.toPx()), Size(10.dp.toPx(), 15.dp.toPx()))
                    drawCircle(Color.White.copy(alpha = glow * 0.8f), 1.6.dp.toPx(), Offset(c.x - 2.dp.toPx(), c.y + 9.dp.toPx()))
                }
            }
        }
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
