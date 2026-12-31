package com.music.bitchord.ui.motion

import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
                        listOf(Color.Transparent, Color(0xFF9AD8FF), Color(0xFFFFB3E6), Color.Transparent),
                        start = Offset(at - size.width * 0.3f, 0f),
                        end = Offset(at + size.width * 0.3f, size.height),
                    ),
                    blendMode = BlendMode.SrcAtop,
                )
            }
        }
}

/** Một bảng màu và một nhịp cực quang cho toàn app. */
val AuroraColors = listOf(Color(0xFF2EE6A8), Color(0xFF00B8D4), Color(0xFF5B8CFF), Color(0xFFB45BFF), Color(0xFF2EE6A8))

/** 0..1, tính theo giờ khung hình nên mọi nơi luôn cùng pha. */
@Composable
fun rememberAuroraPhase(): State<Float> = produceState(0f) {
    while (true) withFrameMillis { value = (it % 14_000L) / 14_000f }
}

/** Nền cực quang: ba quầng màu trôi chậm, phủ rất nhẹ lên trang. */
fun Modifier.motionAurora(enabled: Boolean): Modifier = composed {
    if (!enabled) return@composed Modifier
    val phase = rememberAuroraPhase()
    Modifier.drawWithContent {
        drawContent()
        // đi rồi về, không giật ở cuối chu kỳ
        val t = 1f - kotlin.math.abs(phase.value * 2f - 1f)
        val radius = size.width * 0.9f
        listOf(
            AuroraColors[2] to Offset(size.width * t, size.height * 0.10f),
            AuroraColors[3] to Offset(size.width * (1f - t), size.height * 0.30f),
            AuroraColors[0] to Offset(size.width * 0.5f, size.height * (0.55f + 0.2f * t)),
        ).forEach { (color, center) ->
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.10f), Color.Transparent), center, radius), radius, center)
        }
    }
}

/** Nút trợ lý AI do module app cung cấp, để trang chủ (sharedUi) đặt cạnh logo. */
val LocalAgentButton = staticCompositionLocalOf<(@Composable (Dp) -> Unit)?> { null }
