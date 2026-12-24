package com.music.bitchord.lockscreen

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Mức Liquid Glass của màn khoá: 0 = trong suốt, 1 = đậm (như iPhone). */
internal object LockGlassLevel {
    var value by mutableFloatStateOf(0.55f)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("lock_glass", Context.MODE_PRIVATE)

    fun load(context: Context) {
        value = prefs(context).getFloat("level", 0.55f).coerceIn(0f, 1f)
    }

    fun set(context: Context, level: Float) {
        value = level.coerceIn(0f, 1f)
        prefs(context).edit().putFloat("level", value).apply()
    }
}

@Composable
internal fun LockGlassSlider() {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("Liquid Glass: trong suốt ↔ đậm  ${(LockGlassLevel.value * 100).toInt()}%", color = Color.White, fontSize = 14.sp)
        Slider(
            value = LockGlassLevel.value,
            onValueChange = { LockGlassLevel.set(context, it) },
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
        )
    }
}
