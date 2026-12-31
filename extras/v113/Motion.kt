package com.music.bitchord.ui.motion

import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Hiệu ứng kiểu Motion / React Bits. Tắt mặc định ở nơi không được cấp (trình phát). */
val LocalMotion = compositionLocalOf { false }

/** Nhấn thì lún, thả ra nảy lại kiểu lò xo; thay cho vệt nhấn mặc định. */
object SpringIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource)

    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this

    private class Node(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private val zoom = Animatable(1f)

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect { event ->
                    when (event) {
                        is PressInteraction.Press -> launch { zoom.animateTo(0.96f, spring(stiffness = Spring.StiffnessMedium)) }
                        is PressInteraction.Release, is PressInteraction.Cancel ->
                            launch { zoom.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            val value = zoom.value
            scale(value, value) { this@draw.drawContent() }
        }
    }
}

/** Bọc phần không muốn có hiệu ứng (trình phát): giữ đúng vệt nhấn [original]. */
@Composable
fun MotionOff(original: androidx.compose.foundation.Indication, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMotion provides false, LocalIndication provides original, content = content)
}

/** Mục hiện dần và trượt lên khi vừa xuất hiện. */
fun Modifier.motionAppear(): Modifier = composed {
    if (!LocalMotion.current) return@composed Modifier
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, spring(0.8f, Spring.StiffnessLow)) }
    Modifier.graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 22.dp.toPx()
    }
}

/** Thẻ nghiêng theo ngón tay, có vệt sáng chạy theo. Chỉ nghe chạm, không chặn bấm hay cuộn. */
fun Modifier.motionTilt(): Modifier = composed {
    if (!LocalMotion.current) return@composed Modifier
    val x = remember { Animatable(0f) }
    val y = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var touch by remember { mutableStateOf<Offset?>(null) }
    Modifier
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: continue
                    val down = change.pressed && !change.isConsumed
                    touch = if (down) change.position else null
                    val tx = if (down) (change.position.x / size.width - 0.5f).coerceIn(-0.5f, 0.5f) else 0f
                    val ty = if (down) (change.position.y / size.height - 0.5f).coerceIn(-0.5f, 0.5f) else 0f
                    scope.launch { x.animateTo(tx, spring(0.6f, Spring.StiffnessMediumLow)) }
                    scope.launch { y.animateTo(ty, spring(0.6f, Spring.StiffnessMediumLow)) }
                }
            }
        }
        .graphicsLayer {
            rotationY = x.value * 14f
            rotationX = -y.value * 14f
            cameraDistance = 12f * density
        }
        .drawWithContent {
            drawContent()
            touch?.let {
                drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), it, this.size.width * 0.7f))
            }
        }
}

/** Một vệt sáng quét qua chữ tiêu đề khi nó xuất hiện. */
fun Modifier.motionShine(): Modifier = composed {
    if (!LocalMotion.current) return@composed Modifier
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(1400, delayMillis = 250, easing = LinearEasing)) }
    Modifier
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val p = sweep.value
            if (p > 0f && p < 1f) {
                val at = -0.4f * size.width + p * 1.8f * size.width
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color(0xFFA8E6FF), Color(0xFFD6B4FF), Color(0xFFFFB8EC), Color.Transparent),
                        start = Offset(at - size.width * 0.3f, 0f),
                        end = Offset(at + size.width * 0.3f, size.height),
                    ),
                    blendMode = BlendMode.SrcAtop,
                )
            }
        }
}

/** Bảng màu cực quang cao cấp: ngọc lục bảo -> xanh băng -> chàm -> tím lụa -> hồng ngọc. */
val AuroraColors = listOf(
    Color(0xFF2EE6B8),
    Color(0xFF00D2FF),
    Color(0xFF6688FF),
    Color(0xFFB46BFF),
    Color(0xFFF07DFF),
    Color(0xFF2EE6B8),
)

/** Bảng màu dịu hơn cho nền kính và lớp phủ ánh sáng ambient. */
val AuroraSoftColors = listOf(
    Color(0xFF1ECFA3),
    Color(0xFF29B6F6),
    Color(0xFF5C7CFA),
    Color(0xFF9C5BFF),
    Color(0xFFD86BFF),
)

/** 0..1, tính theo giờ khung hình nên mọi nơi luôn cùng pha và nối vòng mượt mà. */
@Composable
fun rememberAuroraPhase(): State<Float> = produceState(0f) {
    while (true) withFrameMillis { value = (it % 16_000L) / 16_000f }
}

/** Nền cực quang đa lớp: dải rèm ánh sáng mềm và 4 quầng màu trôi theo quỹ đạo elip. */
fun Modifier.motionAurora(enabled: Boolean): Modifier = composed {
    if (!enabled) return@composed Modifier
    val phase = rememberAuroraPhase()
    Modifier.drawWithContent {
        drawContent()
        val theta = phase.value * 2f * PI.toFloat()
        val w = size.width
        val h = size.height

        // Lớp rèm cực quang nhẹ ở vùng trên tạo chiều sâu như ánh sáng Bắc cực thật.
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to AuroraSoftColors[0].copy(alpha = 0.085f),
                    0.22f to AuroraSoftColors[1].copy(alpha = 0.055f),
                    0.50f to AuroraSoftColors[3].copy(alpha = 0.025f),
                    0.82f to Color.Transparent,
                ),
                startY = 0f,
                endY = h * 0.72f,
            ),
            topLeft = Offset.Zero,
            size = Size(w, h * 0.72f),
        )

        // 4 quầng màu trôi theo quỹ đạo hình sin/cos lệch pha để không bao giờ khựng đầu chu kỳ.
        val orbs = listOf(
            Triple(AuroraSoftColors[2], Offset(w * (0.28f + 0.34f * sin(theta)), h * (0.12f + 0.06f * cos(theta))), w * 0.85f to 0.13f),
            Triple(AuroraSoftColors[3], Offset(w * (0.76f - 0.32f * cos(theta * 0.99f)), h * (0.26f + 0.08f * sin(theta))), w * 0.92f to 0.11f),
            Triple(AuroraSoftColors[0], Offset(w * (0.50f + 0.30f * cos(theta + 1.8f)), h * (0.48f + 0.12f * sin(theta + 0.6f))), w * 0.78f to 0.10f),
            Triple(AuroraSoftColors[4], Offset(w * (0.22f + 0.42f * sin(theta + 3.1f)), h * (0.68f + 0.07f * cos(theta + 1.2f))), w * 0.72f to 0.07f),
        )
        for ((color, center, spec) in orbs) {
            val (radius, alpha) = spec
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to color.copy(alpha = alpha),
                        0.45f to color.copy(alpha = alpha * 0.42f),
                        1f to Color.Transparent,
                    ),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
    }
}

/** Nút trợ lý AI do module app cung cấp, để trang chủ (sharedUi) đặt cạnh logo. */
val LocalAgentButton = staticCompositionLocalOf<(@Composable (Dp) -> Unit)?> { null }
