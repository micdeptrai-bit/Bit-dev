package com.music.bitchord.lockscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.music.bitchord.playback.toggleShuffle

/** One button: off -> shuffle -> repeat all -> repeat one -> off. */
@Composable
internal fun LockModeButton(player: Player?) {
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) { tick++ }
        }
        player?.addListener(listener)
        onDispose { player?.removeListener(listener) }
    }
    val repeat = tick.let { player?.repeatMode ?: Player.REPEAT_MODE_OFF }
    val shuffle = tick.let { player?.shuffleModeEnabled == true }
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable {
            val c = player ?: return@clickable
            when {
                c.repeatMode == Player.REPEAT_MODE_ONE -> c.repeatMode = Player.REPEAT_MODE_OFF
                c.repeatMode == Player.REPEAT_MODE_ALL -> c.repeatMode = Player.REPEAT_MODE_ONE
                c.shuffleModeEnabled -> { (c as? androidx.media3.session.MediaController)?.toggleShuffle(); c.repeatMode = Player.REPEAT_MODE_ALL }
                else -> (c as? androidx.media3.session.MediaController)?.toggleShuffle()
            }
            tick++
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            when {
                repeat == Player.REPEAT_MODE_ONE -> Icons.Rounded.RepeatOne
                repeat == Player.REPEAT_MODE_ALL -> Icons.Rounded.Repeat
                else -> Icons.Rounded.Shuffle
            },
            contentDescription = "Trộn / lặp lại",
            tint = Color.White.copy(alpha = if (shuffle || repeat != Player.REPEAT_MODE_OFF) 1f else 0.55f),
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
internal fun LockLyricsClose(modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Close, contentDescription = "Thoát lời bài hát", tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
internal fun LockMixMenu(open: Boolean, close: () -> Unit) {
    val on by com.music.bitchord.data.settings.AppSettings.smartFadeEnabled.collectAsState()
    val style by com.music.bitchord.data.settings.AppSettings.automixMixStyle.collectAsState()
    androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = close) {
        androidx.compose.material3.DropdownMenuItem(
            text = { androidx.compose.material3.Text(if (on) "AutoMix: Bật" else "AutoMix: Tắt") },
            onClick = { com.music.bitchord.data.settings.AppSettings.setSmartFadeEnabled(!on) },
        )
        style.declaringJavaClass.enumConstants.orEmpty().forEach { option ->
            androidx.compose.material3.DropdownMenuItem(
                text = { androidx.compose.material3.Text((if (option == style) "✓ " else "    ") + option.name) },
                onClick = { com.music.bitchord.data.settings.AppSettings.setAutomixMixStyle(option) },
            )
        }
    }
}

/** Light sweep over the seek bar when the song changes, and repeating in the last 10 s (mix window). */
internal fun Modifier.lockMixSweep(title: String, positionMs: Long, durationMs: Long): Modifier = composed {
    val sweep = remember { Animatable(1f) }
    val nearEnd = durationMs > 0L && durationMs - positionMs in 1L..10_000L
    LaunchedEffect(title, nearEnd) {
        do {
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(1500, easing = FastOutSlowInEasing))
        } while (nearEnd)
    }
    drawWithContent {
        drawContent()
        val v = sweep.value
        if (v < 1f) {
            val half = size.width * 0.18f
            val x = -half + (size.width + half * 2) * v
            drawRect(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent),
                    startX = x - half, endX = x + half,
                ),
                topLeft = Offset(0f, size.height * 0.3f),
                size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.4f),
            )
        }
    }
}
