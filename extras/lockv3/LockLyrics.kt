package com.music.bitchord.lockscreen

import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.delay

/** Lời bài hát chạy theo nhạc trên màn khoá. */
@Composable
internal fun LockLyrics(
    videoId: String,
    title: String,
    artist: String,
    album: String?,
    durationMs: Long,
    active: Boolean,
    position: () -> Long,
    modifier: Modifier = Modifier,
    onClose: () -> Unit = {},
    art: String? = null,
    onStar: () -> Unit = {},
) {
    var lines by remember(videoId) { mutableStateOf<List<LyricLine>?>(null) }
    var done by remember(videoId) { mutableStateOf(false) }
    LaunchedEffect(videoId, durationMs > 0L) {
        if (durationMs <= 0L) return@LaunchedEffect
        lines = LyricsRepository.lyrics(
            videoId = videoId,
            title = title,
            artist = artist,
            durationMs = durationMs,
            album = album,
            order = AppSettings.lyricsSourceOrder.value,
        )?.lines
        done = true
    }
    var now by remember(videoId) { mutableStateOf(0L) }
    LaunchedEffect(videoId, active) {
        while (active) {
            now = position()
            delay(50)
        }
    }
    val all = lines.orEmpty()
    if (all.isEmpty()) {
        Text(
            if (done) "Không tìm thấy lời" else "Đang tải lời…",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 20.sp,
            modifier = modifier.padding(28.dp),
        )
        return
    }
    val synced = all.any { it.timeMs > 0L }
    val current = if (synced) all.indexOfLast { it.timeMs <= now } else -1
    if (LockOptions.oneLine) {
        // Một dòng, sáng dần từ trái sang theo nhạc.
        val line = all.getOrNull(current) ?: return
        val end = all.getOrNull(current + 1)?.timeMs ?: (line.timeMs + 4000L)
        val p = ((now - line.timeMs).toFloat() / (end - line.timeMs).coerceAtLeast(1L)).coerceIn(0.001f, 0.97f)
        Text(
            if (line.isGap) "• • •" else line.text,
            style = TextStyle(brush = Brush.horizontalGradient(0f to Color.White, p to Color.White,
                p + 0.03f to Color.White.copy(alpha = 0.4f), 1f to Color.White.copy(alpha = 0.4f))),
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = modifier.padding(horizontal = 28.dp),
        )
        return
    }
    val state = rememberLazyListState()
    LaunchedEffect(current) {
        if (current >= 0) state.animateScrollToItem((current - 1).coerceAtLeast(0))
    }
    Column(modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            coil3.compose.AsyncImage(
                model = art, contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(9.dp)),
            )
            Column(Modifier.weight(1f).padding(start = 12.dp).clickable(onClick = onClose)) {
                Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(artist, color = Color.White.copy(alpha = 0.65f), fontSize = 15.sp, maxLines = 1)
            }
            val liked = com.music.bitchord.data.LikeState.overrides.collectAsState().value[videoId]?.name == "LIKE"
            val context = LocalContext.current
            Icon(if (liked) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Yêu thích", tint = Color.White,
                modifier = Modifier.clickable(onClick = onStar).padding(8.dp).size(28.dp))
            Icon(Icons.Rounded.IosShare, "Chia sẻ", tint = Color.White, modifier = Modifier.clickable {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=$videoId")
                runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }.padding(8.dp).size(26.dp))
        }
        LazyColumn(
            state = state,
            userScrollEnabled = !synced,
            modifier = Modifier.weight(1f).fillMaxWidth()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // Mờ dần hai đầu trên chính chữ, không phủ khối nền nào.
                    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.08f to Color.Black,
                        0.82f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
        ) {
            itemsIndexed(all) { i, line ->
                val far = if (!synced || current < 0) 0 else kotlin.math.abs(i - current)
                Text(
                    text = if (line.isGap) "• • •" else line.text,
                    color = Color.White.copy(alpha = if (far == 0) 1f else 0.40f),
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.fillMaxWidth().blur(minOf(far, 4).dp, BlurredEdgeTreatment.Unbounded)
                        .padding(vertical = 14.dp),
                )
            }
        }
    }
}
