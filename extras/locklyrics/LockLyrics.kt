package com.music.bitchord.lockscreen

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
            delay(150)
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
    val state = rememberLazyListState()
    LaunchedEffect(current) {
        if (current >= 0) state.animateScrollToItem((current - 1).coerceAtLeast(0))
    }
    LazyColumn(
        state = state,
        // Unsynced words can only be read by scrolling; synced ones leave the swipe to unlock.
        userScrollEnabled = !synced,
        modifier = modifier.fillMaxSize().padding(horizontal = 28.dp),
    ) {
        itemsIndexed(all) { i, line ->
            Text(
                text = if (line.isGap) "• • •" else line.text,
                color = Color.White.copy(alpha = if (!synced || i == current) 1f else 0.38f),
                fontSize = 27.sp,
                lineHeight = 33.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
            )
        }
    }
}
