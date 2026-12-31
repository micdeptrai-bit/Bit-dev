package com.music.bitchord.lockscreen

import android.app.Activity
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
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
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.player.NewYearSliderState
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

object NewYearPrefs {
    val items = listOf(
        "ny_slider" to "Năm Mới: thanh tua và âm lượng rực lửa",
        "ny_fire" to "Năm Mới: pháo hoa",
        "ny_confetti" to "Năm Mới: mưa vàng và hoa mai, hoa đào",
        "ny_lantern" to "Năm Mới: đèn lồng",
        "ny_count" to "Năm Mới: đếm ngược và lời chúc",
        "ny_intro" to "Năm Mới: pháo hoa khi mở app",
        "ny_midnight" to "Năm Mới: đại tiệc lúc 0:00 ngày 1/1",
    )
    private val state = items.associate { it.first to mutableStateOf(true) }

    fun load(c: Context) {
        val p = c.getSharedPreferences("newyear", Context.MODE_PRIVATE)
        state.forEach { (k, v) -> v.value = p.getBoolean(k, true) }
        NewYearSliderState.on = get("ny_slider")
    }

    fun get(key: String) = state[key]?.value == true

    fun set(c: Context, key: String, v: Boolean) {
        c.getSharedPreferences("newyear", Context.MODE_PRIVATE).edit().putBoolean(key, v).apply()
        load(c)
    }
}

@Composable
internal fun NewYearLockSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        NewYearPrefs.items.forEach { (key, label) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(checked = NewYearPrefs.get(key), onCheckedChange = { NewYearPrefs.set(context, key, it) })
            }
        }
    }
}

private val COLORS = listOf(Color(0xFFFFD700), Color(0xFFFF3B30), Color(0xFFFF2D9B), Color(0xFF00E5FF), Color(0xFF7CFF4F), Color(0xFFB388FF), Color(0xFFFF9500))

/** Pháo hoa tính hoàn toàn theo thời gian: bắn lên, nổ 3 kiểu (cầu, vòng đôi, trái tim). */
internal fun DrawScope.fireworks(t: Float, launchers: Int) {
    for (n in 0 until launchers) {
        val period = 2.4f + n * 0.37f
        val local = t + n * 0.71f
        val rnd = Random((local / period).toInt() * 31 + n * 997)
        val age = local % period
        val x = size.width * (0.12f + rnd.nextFloat() * 0.76f)
        val y = size.height * (0.12f + rnd.nextFloat() * 0.34f)
        val color = COLORS[rnd.nextInt(COLORS.size)]
        val color2 = COLORS[rnd.nextInt(COLORS.size)]
        val kind = rnd.nextInt(3)
        if (age < 0.75f) {
            val p = 1f - (1f - age / 0.75f).pow(2)
            val head = Offset(x, size.height - (size.height - y) * p)
            drawLine(color.copy(alpha = 0.8f), head, Offset(x, head.y + 40.dp.toPx() * (1f - p) + 6.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
            drawCircle(Color.White, 2.5.dp.toPx(), head)
            continue
        }
        val e = (age - 0.75f) / 1.5f
        if (e >= 1f) continue
        val spread = (1f - (1f - e).pow(3)) * size.width * 0.34f
        val fall = e * e * 70.dp.toPx()
        val fade = 1f - e * e
        if (e < 0.18f) drawCircle(color.copy(alpha = 0.3f * (1f - e / 0.18f)), size.width * 0.3f, Offset(x, y))
        val outer = ArrayList<Offset>(72)
        val inner = ArrayList<Offset>(72)
        for (i in 0 until 72) {
            val a = i / 72f * 2f * PI.toFloat()
            var dx: Float
            var dy: Float
            if (kind == 2) {
                dx = sin(a).pow(3)
                dy = -(13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a)) / 16f
            } else {
                val s = if (kind == 0) 0.55f + rnd.nextFloat() * 0.45f else 1f
                dx = cos(a) * s
                dy = sin(a) * s
            }
            outer.add(Offset(x + dx * spread, y + dy * spread + fall))
            inner.add(Offset(x + dx * spread * 0.55f, y + dy * spread * 0.55f + fall))
            if (i % 3 == 0) drawLine(color.copy(alpha = fade * 0.45f), inner[i], outer[i], 1.2.dp.toPx())
        }
        drawPoints(outer, PointMode.Points, color.copy(alpha = fade), (if (blink(t, n)) 5 else 3).dp.toPx(), StrokeCap.Round)
        if (kind != 0) drawPoints(inner, PointMode.Points, color2.copy(alpha = fade), 3.dp.toPx(), StrokeCap.Round)
    }
}

/** Nhấp nháy cho tàn pháo. */
private fun blink(t: Float, n: Int) = ((t * 14f).toInt() + n) % 2 == 0

internal fun DrawScope.confetti(t: Float) {
    for (n in 0 until 70) {
        val r = Random(n * 7919)
        val y = ((r.nextFloat() + t * (0.06f + r.nextFloat() * 0.09f)) % 1f) * size.height
        val x = r.nextFloat() * size.width + sin(t * 2f + n) * 16.dp.toPx()
        val c = Offset(x, y)
        if (n % 5 == 0) {
            val petal = if (n % 10 == 0) Color(0xFFFFD60A) else Color(0xFFFF8FB1)
            rotate(t * 60f + n * 20f, c) {
                for (k in 0 until 5) {
                    val a = k * 1.2566f
                    drawCircle(petal, 4.dp.toPx(), Offset(x + cos(a) * 5.dp.toPx(), y + sin(a) * 5.dp.toPx()))
                }
                drawCircle(Color(0xFFB3541E), 2.dp.toPx(), c)
            }
        } else {
            val flip = kotlin.math.abs(sin(t * 5f + n))
            rotate(t * 120f + n * 33f, c) {
                drawRect(if (n % 3 == 0) COLORS[n % COLORS.size] else Color(0xFFFFD700), c, Size(9.dp.toPx() * flip + 1f, 5.dp.toPx()))
            }
        }
    }
}

private fun DrawScope.text(paint: Paint, s: String, y: Float, sizeDp: Float, color: Color, scale: Float = 1f) {
    paint.textSize = sizeDp.dp.toPx() * scale
    val max = size.width * 0.92f
    val w = paint.measureText(s)
    if (w > max) paint.textSize *= max / w
    paint.color = color.toArgb()
    drawContext.canvas.nativeCanvas.drawText(s, size.width / 2f, y, paint)
}

private fun DrawScope.lanterns(t: Float, paint: Paint) {
    listOf(0.08f to "PHÚC", 0.92f to "LỘC").forEachIndexed { n, (px, word) ->
        val pivot = Offset(size.width * px, 0f)
        val w = 46.dp.toPx()
        val top = 62.dp.toPx()
        rotate(sin(t * 1.7f + n * 2f) * 9f, pivot) {
            drawLine(Color(0xFFFFD700), pivot, Offset(pivot.x, top), 2.dp.toPx())
            drawCircle(Color(0xFFFF6B00).copy(alpha = 0.22f + 0.1f * sin(t * 4f)), w, Offset(pivot.x, top + w * 0.55f))
            drawOval(Color(0xFFD50000), Offset(pivot.x - w / 2f, top), Size(w, w * 1.1f))
            for (f in listOf(0.66f, 0.3f)) {
                drawOval(Color(0xFFFF5252).copy(alpha = 0.55f), Offset(pivot.x - w * f / 2f, top), Size(w * f, w * 1.1f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
            }
            drawRect(Color(0xFFFFD700), Offset(pivot.x - w * 0.27f, top - 4.dp.toPx()), Size(w * 0.54f, 6.dp.toPx()))
            drawRect(Color(0xFFFFD700), Offset(pivot.x - w * 0.27f, top + w * 1.1f - 2.dp.toPx()), Size(w * 0.54f, 6.dp.toPx()))
            for (k in -3..3) {
                val bx = pivot.x + k * 3.dp.toPx()
                drawLine(Color(0xFFFFD700), Offset(bx, top + w * 1.15f), Offset(bx + sin(t * 3f + k) * 3.dp.toPx(), top + w * 1.65f), 1.5.dp.toPx())
            }
            paint.textSize = 10.dp.toPx()
            paint.color = Color(0xFFFFE082).toArgb()
            drawContext.canvas.nativeCanvas.drawText(word, pivot.x, top + w * 0.64f, paint)
        }
    }
}

private fun DrawScope.countdown(t: Float, paint: Paint) {
    val now = Calendar.getInstance()
    val greeting = now.get(Calendar.MONTH) == Calendar.JANUARY && now.get(Calendar.DAY_OF_MONTH) <= 7
    val year = if (greeting) now.get(Calendar.YEAR) else now.get(Calendar.YEAR) + 1
    val y = size.height * 0.33f
    val pulse = 1f + 0.05f * sin(t * 4f)
    val gold = if ((t * 2f).toInt() % 2 == 0) Color(0xFFFFD700) else Color(0xFFFFF3B0)
    if (greeting) {
        text(paint, "CHÚC MỪNG NĂM MỚI", y, 30f, Color.White, pulse)
        text(paint, "$year", y + 78.dp.toPx(), 80f, gold, pulse)
    } else {
        val target = Calendar.getInstance().apply { clear(); set(year, Calendar.JANUARY, 1) }.timeInMillis
        val s = ((target - now.timeInMillis) / 1000).coerceAtLeast(0)
        val clock = String.format("%02d:%02d:%02d", s % 86400 / 3600, s % 3600 / 60, s % 60)
        text(paint, "ĐẾM NGƯỢC ĐẾN $year", y, 20f, Color.White)
        text(paint, if (s >= 86400) "${s / 86400} ngày  $clock" else clock, y + 48.dp.toPx(), 38f, gold, pulse)
    }
}

/** intro = true: chỉ bắn pháo hoa 6 giây rồi tự gỡ. */
@Composable
private fun NewYearOverlay(intro: Boolean, done: () -> Unit) {
    var t by remember { mutableFloatStateOf(0f) }
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(18f, 0f, 3f, 0xCC000000.toInt())
        }
    }
    val moving = intro || listOf("ny_fire", "ny_confetti", "ny_lantern", "ny_count").any { NewYearPrefs.get(it) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (!intro || t < 6f) withFrameNanos { t = (it - start) / 1_000_000_000f }
        done()
    }
    Canvas(Modifier.fillMaxSize()) {
        if (intro) {
            fireworks(t, 6)
            text(paint, "HAPPY NEW YEAR", size.height * 0.5f, 34f, Color(0xFFFFD700).copy(alpha = (6f - t).coerceIn(0f, 1f)))
        } else {
            if (NewYearPrefs.get("ny_fire")) fireworks(t, 5)
            if (NewYearPrefs.get("ny_confetti")) confetti(t)
            if (NewYearPrefs.get("ny_lantern")) lanterns(t, paint)
            if (NewYearPrefs.get("ny_count")) countdown(t, paint)
        }
    }
}

internal fun attachNewYear(activity: Activity, intro: Boolean = false) {
    NewYearPrefs.load(activity)
    activity.window.decorView.post { attachShow(activity) }
    if (intro && !NewYearPrefs.get("ny_intro")) return
    val view = ComposeView(activity)
    view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    view.setContent { NewYearOverlay(intro) { (view.parent as? ViewGroup)?.removeView(view) } }
    activity.addContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
}
