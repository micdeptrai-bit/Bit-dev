package com.music.bitchord.lockscreen

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.delay

/** null = đang tải. */
@Composable
private fun rememberLockLines(
    videoId: String, title: String, artist: String, album: String?, durationMs: Long,
): List<LyricLine>? {
    var lines by remember(videoId) { mutableStateOf<List<LyricLine>?>(null) }
    LaunchedEffect(videoId, durationMs > 0L) {
        if (durationMs <= 0L) return@LaunchedEffect
        lines = LyricsRepository.lyrics(
            videoId = videoId,
            title = title,
            artist = artist,
            durationMs = durationMs,
            album = album,
            order = AppSettings.lyricsSourceOrder.value,
        )?.lines.orEmpty()
    }
    return lines
}

@Composable
private fun rememberLockNow(videoId: String, active: Boolean, position: () -> Long): Long {
    var now by remember(videoId) { mutableStateOf(0L) }
    LaunchedEffect(videoId, active) {
        while (active) {
            now = position()
            delay(50)
        }
    }
    return now
}

/** Số ký tự đã hát: theo từng chữ nếu lời có giờ từng chữ, không thì chia đều. */
private fun sungChars(line: LyricLine, now: Long, end: Long): Int {
    if (line.words.isEmpty()) {
        val p = ((now - line.timeMs).toFloat() / (end - line.timeMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
        return (p * line.text.length).toInt()
    }
    var from = 0
    var sung = 0
    for (word in line.words) {
        if (now <= word.startMs) break
        val at = line.text.indexOf(word.text, from)
        if (at < 0) continue
        sung = at + word.charsSungAt(now).toInt()
        from = at + word.text.length
    }
    return sung.coerceIn(0, line.text.length)
}

/** Phụ đề một dòng, đứng cố định ngay trên thẻ nhạc. */
@Composable
internal fun LockSubtitle(
    glass: GlassSource,
    videoId: String,
    title: String,
    artist: String,
    album: String?,
    durationMs: Long,
    active: Boolean,
    position: () -> Long,
    onOpenFull: () -> Unit,
) {
    val lines = rememberLockLines(videoId, title, artist, album, durationMs)
    val now = rememberLockNow(videoId, active, position)
    val style = LockSub.style
    val big = style == "big"
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(bottom = 6.dp).height(if (big) 76.dp else 56.dp),
        contentAlignment = if (style == "glass") Alignment.Center else Alignment.CenterStart,
    ) {
        if (lines.isNullOrEmpty()) {
            Text(
                if (lines == null) "Đang tải lời…" else "Không tìm thấy lời",
                color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp,
            )
        } else {
            val synced = lines.any { it.timeMs > 0L }
            val current = if (synced) lines.indexOfLast { it.timeMs <= now } else -1
            AnimatedContent(
                targetState = current,
                transitionSpec = {
                    (slideInVertically(tween(520, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it / 2 } +
                        fadeIn(tween(420, delayMillis = 60)) +
                        androidx.compose.animation.scaleIn(tween(520), initialScale = 0.94f)) togetherWith
                        (slideOutVertically(tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { -it / 2 } +
                            fadeOut(tween(220))) using androidx.compose.animation.SizeTransform(clip = false)
                },
                label = "lockSubtitle",
            ) { index ->
                val line = lines.getOrNull(index)
                val text = when {
                    !synced -> "Mở lời bài hát"
                    line == null || line.isGap -> "• • •"
                    else -> line.text
                }
                val end = lines.getOrNull(index + 1)?.timeMs ?: ((line?.timeMs ?: 0L) + 4000L)
                val sung = if (line == null || line.isGap) text.length else sungChars(line, now, end)
                val smooth by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = sung.toFloat(),
                    animationSpec = tween(140, easing = androidx.compose.animation.core.LinearEasing),
                    label = "lockSweep",
                )
                val words = buildAnnotatedString {
                    append(text)
                    // A soft edge a few letters wide, so the fill glides instead of stepping.
                    text.indices.forEach { i ->
                        val lit = ((smooth - i + 2f) / 3f).coerceIn(0f, 1f)
                        val shown = if (smooth >= text.length) 1f else lit
                        addStyle(SpanStyle(color = Color.White.copy(alpha = 0.45f + 0.55f * shown)), i, i + 1)
                    }
                }
                val content: @Composable () -> Unit = {
                    Row(Modifier.clickable(onClick = onOpenFull), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            words,
                            fontSize = if (big) 22.sp else 16.sp,
                            lineHeight = if (big) 28.sp else 19.sp,
                            fontWeight = if (big) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Xem toàn bộ lời",
                            tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (style == "glass") {
                    GlassSurface(
                        glass = glass,
                        shape = RoundedCornerShape(22.dp),
                        showCover = false,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    ) { content() }
                } else {
                    content()
                }
            }
        }
    }
}

/** Lời toàn màn hình: đầu trang ảnh + tên bài, dòng đang hát ở trên, các dòng sau nhoè dần. */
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
    val lines = rememberLockLines(videoId, title, artist, album, durationMs)
    val now = rememberLockNow(videoId, active, position)
    val all = lines.orEmpty()
    val synced = all.any { it.timeMs > 0L }
    val current = if (synced) all.indexOfLast { it.timeMs <= now } else -1
    val state = rememberLazyListState()
    val lead = with(LocalDensity.current) { 44.dp.roundToPx() }
    LaunchedEffect(current, all.size) {
        if (current >= 0) state.animateScrollToItem(current, -lead)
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
        if (all.isEmpty()) {
            Text(
                if (lines == null) "Đang tải lời…" else "Không tìm thấy lời",
                color = Color.White.copy(alpha = 0.7f), fontSize = 20.sp,
            )
            return@Column
        }
        LazyColumn(
            state = state,
            userScrollEnabled = !synced,
            contentPadding = PaddingValues(bottom = 420.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.07f to Color.Black,
                        0.78f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
        ) {
            itemsIndexed(all) { i, line ->
                val far = if (!synced || current < 0) 0 else kotlin.math.abs(i - current)
                Text(
                    text = if (line.isGap) "• • •" else line.text,
                    color = Color.White.copy(alpha = if (far == 0) 1f else 0.34f),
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
