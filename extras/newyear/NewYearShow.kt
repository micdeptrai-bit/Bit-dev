package com.music.bitchord.lockscreen

import android.app.Activity
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import android.widget.FrameLayout
import android.view.Gravity
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.NewYearShow
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

private const val LENGTH = 45f

// apply.py đổi thành true khi build trên Test-Bit-dev.
private const val TEST_BUTTON = false
private var showOn by mutableStateOf(false)

/** Màn đại tiệc: đếm 10 giây (nếu có), rồi pháo hoa dày đặc và lời chúc. */
internal fun attachShow(activity: Activity) {
    val view = ComposeView(activity)
    view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    view.setContent {
        var lead by remember { mutableFloatStateOf(0f) }
        var t by remember { mutableFloatStateOf(0f) }
        var year by remember { mutableStateOf(2027) }
        var seenRequest by remember { mutableStateOf(NewYearShow.requests) }

        // Canh giờ: 23:59:50 ngày 31/12, hoặc lần mở đầu tiên trong ngày 1/1.
        LaunchedEffect(Unit) {
            val prefs = activity.getSharedPreferences("newyear", Context.MODE_PRIVATE)
            while (true) {
                if (!showOn && view.hasWindowFocus()) {
                    val now = Calendar.getInstance()
                    val month = now.get(Calendar.MONTH)
                    val day = now.get(Calendar.DAY_OF_MONTH)
                    val eve = month == Calendar.DECEMBER && day == 31 && now.get(Calendar.HOUR_OF_DAY) == 23 &&
                        now.get(Calendar.MINUTE) == 59 && now.get(Calendar.SECOND) >= 50
                    val newDay = month == Calendar.JANUARY && day == 1
                    val y = now.get(Calendar.YEAR) + if (month == Calendar.DECEMBER) 1 else 0
                    val preview = NewYearShow.requests != seenRequest
                    val auto = NewYearPrefs.get("ny_midnight") && (eve || newDay) && !prefs.getBoolean("seen_$y", false)
                    if (preview || auto) {
                        if (auto) prefs.edit().putBoolean("seen_$y", true).apply()
                        seenRequest = NewYearShow.requests
                        year = if (month == Calendar.JANUARY) now.get(Calendar.YEAR) else now.get(Calendar.YEAR) + 1
                        lead = when {
                            eve -> 60f - now.get(Calendar.SECOND) - now.get(Calendar.MILLISECOND) / 1000f
                            preview -> 5f
                            else -> 0f
                        }
                        t = 0f
                        showOn = true
                    }
                }
                if (!view.hasWindowFocus()) seenRequest = NewYearShow.requests
                delay(200)
            }
        }
        LaunchedEffect(showOn) {
            if (!showOn) return@LaunchedEffect
            val start = withFrameNanos { it }
            while (t < lead + LENGTH) withFrameNanos { t = (it - start) / 1_000_000_000f }
            showOn = false
        }
        val paint = remember {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                setShadowLayer(30f, 0f, 0f, 0xFFFF6B00.toInt())
            }
        }
        if (showOn) Canvas(Modifier.fillMaxSize()) {
            fun line(s: String, y: Float, sizeDp: Float, color: Color) {
                paint.textSize = sizeDp.dp.toPx()
                val w = paint.measureText(s)
                if (w > size.width * 0.92f) paint.textSize *= size.width * 0.92f / w
                paint.color = color.toArgb()
                drawContext.canvas.nativeCanvas.drawText(s, size.width / 2f, y, paint)
            }
            val mid = Offset(size.width / 2f, size.height * 0.42f)
            val p = t - lead
            drawRect(Color(0xFF05001A).copy(alpha = if (p < LENGTH - 3f) 0.82f else 0.82f * ((LENGTH - p) / 3f).coerceIn(0f, 1f)))
            if (p < 0f) {
                val n = ceil(-p).toInt()
                val f = -p - (n - 1)
                drawCircle(Color(0xFFFFD700).copy(alpha = f), size.width * (0.2f + 0.35f * (1f - f)), mid, style = Stroke(6.dp.toPx()))
                line("$n", mid.y + 60.dp.toPx(), 130f + 60f * f, Color(0xFFFFF3B0))
                line("SẮP SANG NĂM $year", size.height * 0.68f, 22f, Color.White)
                return@Canvas
            }
            // Tia sáng xoay sau số năm
            for (i in 0 until 24) {
                val a = i * 0.2618f + p * 0.25f
                drawLine(Color(0xFFFFD700).copy(alpha = 0.13f), mid, Offset(mid.x + cos(a) * size.height, mid.y + sin(a) * size.height), 14.dp.toPx())
            }
            // Ba loạt pháo hoa lệch pha, tổng 15 bệ
            fireworks(p, 7)
            fireworks(p + 41.3f, 5)
            if (p > 6f) fireworks(p + 97.9f, 3)
            confetti(p)
            if (p < 1.2f) drawRect(Color.White.copy(alpha = (1f - p / 1.2f) * 0.9f))
            for (k in 0 until 3) {
                val e = ((p + k * 0.66f) % 2f) / 2f
                drawCircle(Color(0xFFFFE082).copy(alpha = 1f - e), size.width * e, mid, style = Stroke(3.dp.toPx()))
            }
            val grow = (p / 0.9f).coerceIn(0f, 1f)
            line("$year", mid.y + 40.dp.toPx(), 130f * grow * (1f + 0.06f * sin(p * 5f)) + 1f, Color(0xFFFFD700))
            line("CHÚC MỪNG NĂM MỚI", mid.y - 100.dp.toPx(), 34f, Color.White)
            val wishes = listOf("An khang thịnh vượng", "Vạn sự như ý", "Sức khoẻ dồi dào", "Tiền vào như nước", "Năm mới nhạc hay")
            val w = (p / 4f).toInt() % wishes.size
            line(wishes[w], mid.y + 120.dp.toPx(), 28f, Color(0xFFFFF3B0).copy(alpha = ((p % 4f) * 2f).coerceAtMost(1f)))
        }
    }
    activity.addContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    if (TEST_BUTTON) attachTestButton(activity)
}

/** Nút nổi ở mép trái: bật hoặc tắt đại tiệc để xem thử. */
private fun attachTestButton(activity: Activity) {
    val button = ComposeView(activity)
    button.setContent {
        Text(
            text = if (showOn) "✖ Tắt" else "🎆 Xem thử",
            color = Color.White,
            fontSize = 13.sp,
            modifier = Modifier
                .padding(start = 8.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xCCB3001B))
                .clickable { if (showOn) showOn = false else NewYearShow.requests++ }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
    activity.addContentView(
        button,
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL),
    )
}
