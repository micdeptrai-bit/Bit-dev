package com.music.bitchord.lockscreen

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.ColorMatrixColorFilter
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.components.backdrop.asAndroidRuntimeShader
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.colorControls
import com.music.bitchord.ui.components.backdrop.effects.runtimeShaderEffect
import com.music.bitchord.ui.components.isGlassSupported
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Thấu kính theo hình chữ số: khúc xạ mép, tán sắc, viền bắt sáng. */
private const val GLYPH_LENS = """
uniform shader content;
uniform shader glyph;
uniform shader hmap;
uniform float pad;
uniform float px;
uniform float amount;
uniform float lift;
half4 main(float2 p) {
    float2 q = p - float2(pad, pad);
    float a = glyph.eval(q).a;
    if (a <= 0.001) return half4(0.0);
    float2 g = float2(
        hmap.eval(q + float2(px, 0.0)).a - hmap.eval(q - float2(px, 0.0)).a,
        hmap.eval(q + float2(0.0, px)).a - hmap.eval(q - float2(0.0, px)).a);
    float h = hmap.eval(q).a;
    float len = length(g);
    float2 n = len > 0.0001 ? g / len : float2(0.0);
    float edge = 1.0 - smoothstep(0.45, 0.95, h);
    float2 d = n * amount * edge * edge;
    float3 c = float3(
        content.eval(p + d * 1.18).r,
        content.eval(p + d).g,
        content.eval(p + d * 0.82).b);
    c = mix(c, float3(1.0), lift);
    float2 light = normalize(float2(-0.55, -0.83));
    float rim = 1.0 - smoothstep(0.50, 0.78, h);
    float spec = pow(max(dot(-n, light), 0.0), 2.0) + 0.6 * pow(max(dot(n, light), 0.0), 3.0);
    c += rim * (0.10 + 0.75 * spec);
    c = clamp(c, 0.0, 1.0);
    return half4(half3(c * a), a);
}
"""

private class GlyphMaps(val mask: BitmapShader, val field: BitmapShader)

/** mask = hình chữ đặc; field = bản nhoè của nó, dùng làm độ cao của mặt kính. */
@RequiresApi(31)
private fun glyphMaps(shot: Bitmap, blurPx: Float): GlyphMaps {
    val source = shot.copy(Bitmap.Config.ARGB_8888, false)
    val mask = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val solid = android.graphics.Paint().apply {
        colorFilter = ColorMatrixColorFilter(
            floatArrayOf(
                0f, 0f, 0f, 0f, 255f,
                0f, 0f, 0f, 0f, 255f,
                0f, 0f, 0f, 0f, 255f,
                0f, 0f, 0f, 3.5f, -150f,
            ),
        )
    }
    android.graphics.Canvas(mask).drawBitmap(source, 0f, 0f, solid)
    val offset = IntArray(2)
    val soft = mask.extractAlpha(
        android.graphics.Paint().apply { maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL) },
        offset,
    )
    val field = Bitmap.createBitmap(mask.width, mask.height, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(field).drawBitmap(
        soft, offset[0].toFloat(), offset[1].toFloat(),
        android.graphics.Paint().apply { color = android.graphics.Color.WHITE },
    )
    return GlyphMaps(
        BitmapShader(mask, Shader.TileMode.DECAL, Shader.TileMode.DECAL),
        BitmapShader(field, Shader.TileMode.DECAL, Shader.TileMode.DECAL),
    )
}

/**
 * Đồng hồ kính dùng chung bộ Liquid Glass của app với thẻ nhạc (cùng nền, cùng thanh chỉnh độ kính).
 * Tắt "Đồng hồ kính gốc của app" (hoặc máy dưới Android 13) thì dùng kính mờ.
 */
@Composable
internal fun LockGlassClock(backdrop: LayerBackdrop, key: Any, clock: @Composable () -> Unit) {
    val userScale by com.music.bitchord.data.settings.AppSettings.lockScreenClockScale.collectAsStateWithLifecycle()
    Box(
        Modifier.layout { measurable, constraints ->
            val p = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
            val room = constraints.maxWidth.toFloat()
            val fit = (room * 0.94f / (p.width * userScale.coerceAtLeast(1f))).coerceAtMost(1f)
            layout(constraints.maxWidth, (p.height * fit).toInt()) {
                p.placeWithLayer((constraints.maxWidth - p.width) / 2, 0) {
                    scaleX = fit
                    scaleY = fit
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
            }
        },
    ) { LockGlassClockFace(backdrop, key, clock) }
}

@Composable
private fun LockGlassClockFace(backdrop: LayerBackdrop, key: Any, clock: @Composable () -> Unit) {
    val context = LocalContext.current
    remember { LockGlassLevel.load(context); LockOptions.load(context) }
    val reduce by com.music.bitchord.data.settings.AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    if (!isGlassSupported() || reduce) {
        clock()
        return
    }
    if (Build.VERSION.SDK_INT < 33 || !LockOptions.appGlass) {
        FrostClock(backdrop, clock)
        return
    }
    val level = LockGlassLevel.value
    val layer = rememberGraphicsLayer()
    // A new minute drops the old mask at once, so old digits never linger.
    var maps by remember(key) { mutableStateOf<GlyphMaps?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val blurPx = with(LocalDensity.current) { 7.dp.toPx() }
    LaunchedEffect(key, size) {
        if (size.width == 0 || size.height == 0) return@LaunchedEffect
        // Chụp khi mặt đồng hồ đã vẽ, rồi chụp lại sau hiệu ứng đổi số.
        for (wait in longArrayOf(450L, 700L, 1400L)) {
            delay(wait)
            maps = runCatching {
                val shot = layer.toImageBitmap().asAndroidBitmap()
                withContext(Dispatchers.Default) { glyphMaps(shot, blurPx) }
            }.getOrNull() ?: maps
        }
    }
    Box(contentAlignment = Alignment.TopCenter) {
        if (maps != null) {
            Box(
                Modifier.matchParentSize().drawBackdrop(
                    backdrop = backdrop,
                    shape = { RectangleShape },
                    effects = {
                        maps?.let { m ->
                            colorControls(saturation = 1.5f)
                            blur((1f + 5f * level).dp.toPx())
                            val edge = padding
                            runtimeShaderEffect("lockClockGlass", GLYPH_LENS, "content") {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    asAndroidRuntimeShader().setInputShader("glyph", m.mask)
                                    asAndroidRuntimeShader().setInputShader("hmap", m.field)
                                }
                                setFloatUniform("pad", edge)
                                setFloatUniform("px", 2.dp.toPx())
                                setFloatUniform("amount", 18.dp.toPx())
                                setFloatUniform("lift", 0.14f + 0.22f * level)
                            }
                        }
                    },
                    highlight = null,
                    shadow = null,
                ),
            )
        }
        Box(
            Modifier
                .graphicsLayer { alpha = if (maps != null) 0.20f else 1f }
                .onSizeChanged { size = it }
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
        ) { clock() }
    }
}

@Composable
private fun FrostClock(backdrop: LayerBackdrop, clock: @Composable () -> Unit) {
    val level = LockGlassLevel.value
    Box(contentAlignment = Alignment.TopCenter) {
        Box(Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            Box(
                Modifier.matchParentSize().drawBackdrop(
                    backdrop = backdrop,
                    shape = { RectangleShape },
                    effects = {
                        colorControls(saturation = 1.5f)
                        blur((1f + 16f * level).dp.toPx())
                    },
                    highlight = null,
                    shadow = null,
                    onDrawSurface = { drawRect(Color.White.copy(alpha = 0.12f + 0.32f * level)) },
                ),
            )
            Box(
                Modifier.drawWithContent {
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
        Box(Modifier.graphicsLayer { alpha = 0.55f }) { clock() }
    }
}
