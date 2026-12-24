package com.music.bitchord.lockscreen

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.vibrancy
import com.music.bitchord.ui.components.backdrop.effects.runtimeShaderEffect
import com.music.bitchord.ui.components.isGlassSupported

private const val REFRACT = """
uniform shader content;
uniform float amount;
uniform float wave;
half4 main(float2 p) {
    return content.eval(p + amount * float2(sin(p.y / wave), cos(p.x / wave)));
}
"""

/** Đồng hồ bằng kính của app: nền phía sau được làm nhoè và cắt theo đúng hình chữ số. */
@Composable
internal fun LockGlassClock(backdrop: LayerBackdrop, clock: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.remember { LockGlassLevel.load(context); LockOptions.load(context) }
    // Follows the app's own "reduce dynamic blur" setting, like every glass surface.
    val reduce by com.music.bitchord.data.settings.AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val level = LockGlassLevel.value
    if (!isGlassSupported() || reduce) {
        clock()
        return
    }
    Box(contentAlignment = Alignment.TopCenter) {
        Box(Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            Box(
                Modifier.matchParentSize().drawBackdrop(
                    backdrop = backdrop,
                    shape = { RectangleShape },
                    effects = {
                        vibrancy()
                        blur((if (LockOptions.appGlass) 1f + 6f * level else 1f + 16f * level).dp.toPx())
                        if (LockOptions.appGlass) {
                            // Gợn khúc xạ trong lòng chữ số.
                            runtimeShaderEffect("clockRefract", REFRACT, "content") {
                                setFloatUniform("amount", 10.dp.toPx())
                                setFloatUniform("wave", 22.dp.toPx())
                            }
                        }
                    },
                    highlight = null,
                    shadow = null,
                    onDrawSurface = { drawRect(Color.White.copy(alpha = if (LockOptions.appGlass) 0.06f + 0.18f * level else 0.12f + 0.32f * level)) },
                ),
            )
            Box(
                Modifier.drawWithContent {
                    // Thickens the see-through digits into a solid mask and drops their faint shadow.
                    val paint = Paint().apply {
                        blendMode = BlendMode.DstIn
                        colorFilter = ColorFilter.colorMatrix(
                            ColorMatrix(
                                floatArrayOf(
                                    1f, 0f, 0f, 0f, 0f,
                                    0f, 1f, 0f, 0f, 0f,
                                    0f, 0f, 1f, 0f, 0f,
                                    0f, 0f, 0f, 3.5f, -150f,
                                ),
                            ),
                        )
                    }
                    drawIntoCanvas { canvas ->
                        canvas.saveLayer(size.toRect(), paint)
                        drawContent()
                        canvas.restore()
                    }
                },
            ) { clock() }
        }
        // The rim and the light on top of the glass.
        Box(Modifier.graphicsLayer { alpha = 0.55f }) { clock() }
    }
}
