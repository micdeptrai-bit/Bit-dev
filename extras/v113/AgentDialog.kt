package com.music.bitchord.agent

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import coil3.compose.AsyncImage
import com.music.bitchord.auth.EncryptedPrefs
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.MusicLink
import com.music.bitchord.playback.SleepTimer
import com.music.bitchord.playback.rememberMediaController
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.motion.AuroraColors
import com.music.bitchord.ui.motion.rememberAuroraPhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.max

private data class PlaylistCard(
    val playlistId: String,
    val title: String,
    val trackCount: Int,
    val privacyLabel: String,
    val thumbnailUrl: String?,
)

private data class InfoCard(
    val title: String,
    val snippet: String,
    val url: String,
    val source: String,
)

private data class AttachedImage(
    val base64: String,
    val mimeType: String,
    val preview: Bitmap,
)

private data class Line(
    val mine: Boolean,
    val text: String,
    val error: Boolean = false,
    val hasImage: Boolean = false,
    val imagePreview: Bitmap? = null,
    val albums: List<BrowseItem> = emptyList(),
    val playlists: List<PlaylistCard> = emptyList(),
    val infos: List<InfoCard> = emptyList(),
)

private val chat = mutableStateListOf<Line>()
private var chatLoaded = false
private val agentScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
private var agentBusy by mutableStateOf(false)
private var agentStatus by mutableStateOf("")
private var streamingText by mutableStateOf("")
private var activeJob: Job? = null
private var latestController: MediaController? = null

private var cachedPlaylists: List<UserPlaylist> = emptyList()
private var cachedPlaylistsAtMs: Long = 0L

private const val MAX_SAVED_LINES = 60
private const val MAX_HISTORY_LINES = 32
private const val MAX_AGENT_STEPS = 4
private const val MAX_PLAYLIST_TRACKS = 50
private const val MAX_PLAYLISTS_PER_TURN = 5
private const val MAX_ACTIONS_PER_TURN = 60
private const val MAX_ALBUMS_PER_TURN = 24
private const val MAX_WEB_QUERIES = 4
private const val MAX_INFO_CARDS = 8
private const val FALLBACK_MODEL = "gemini-flash-lite-latest"

/** Mở kho lưu trữ API key được mã hóa (EncryptedPrefs), tự di chuyển key cũ từ plain prefs. */
private fun openSecureAgentPrefs(context: Context): android.content.SharedPreferences {
    val enc = EncryptedPrefs.open(context, "agent_ai_enc", "agent_ai")
    val legacy = context.getSharedPreferences("agent_ai", Context.MODE_PRIVATE)
    if (enc !== legacy && legacy.contains("key")) {
        val oldKey = legacy.getString("key", "").orEmpty()
        if (oldKey.isNotEmpty() && enc.getString("key", "").isNullOrEmpty()) {
            enc.edit()
                .putString("url", legacy.getString("url", "").orEmpty())
                .putString("key", oldKey)
                .putString("model", legacy.getString("model", "").orEmpty())
                .putBoolean("google_search", legacy.getBoolean("google_search", false))
                .apply()
        }
        legacy.edit().remove("key").remove("url").remove("model").apply()
    }
    return enc
}

private fun loadChatHistory(context: Context) {
    if (chatLoaded) return
    chatLoaded = true
    runCatching {
        val raw = context.getSharedPreferences("agent_ai_chat", Context.MODE_PRIVATE).getString("lines", null) ?: return
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val albums = mutableListOf<BrowseItem>()
            o.optJSONArray("albums")?.let { a ->
                for (j in 0 until a.length()) {
                    val ao = a.optJSONObject(j) ?: continue
                    albums += BrowseItem(
                        browseId = ao.optString("browseId"),
                        title = ao.optString("title"),
                        subtitle = ao.optString("subtitle"),
                        thumbnailUrl = ao.optString("thumb").ifEmpty { null },
                        type = BrowseType.ALBUM,
                    )
                }
            }
            val playlists = mutableListOf<PlaylistCard>()
            o.optJSONArray("playlists")?.let { p ->
                for (j in 0 until p.length()) {
                    val po = p.optJSONObject(j) ?: continue
                    playlists += PlaylistCard(
                        playlistId = po.optString("id"),
                        title = po.optString("title"),
                        trackCount = po.optInt("count"),
                        privacyLabel = po.optString("privacy"),
                        thumbnailUrl = po.optString("thumb").ifEmpty { null },
                    )
                }
            }
            val infos = mutableListOf<InfoCard>()
            o.optJSONArray("infos")?.let { inf ->
                for (j in 0 until inf.length()) {
                    val io = inf.optJSONObject(j) ?: continue
                    infos += InfoCard(
                        title = io.optString("title"),
                        snippet = io.optString("snippet"),
                        url = io.optString("url"),
                        source = io.optString("source"),
                    )
                }
            }
            chat += Line(
                mine = o.optBoolean("mine"),
                text = o.optString("text"),
                error = o.optBoolean("error"),
                hasImage = o.optBoolean("hasImage"),
                albums = albums,
                playlists = playlists,
                infos = infos,
            )
        }
    }
}

private fun saveChatHistory(context: Context) {
    runCatching {
        val arr = JSONArray()
        chat.takeLast(MAX_SAVED_LINES).forEach { line ->
            val o = JSONObject()
                .put("mine", line.mine)
                .put("text", line.text)
                .put("error", line.error)
                .put("hasImage", line.hasImage)
            if (line.albums.isNotEmpty()) {
                val a = JSONArray()
                line.albums.forEach {
                    a.put(
                        JSONObject()
                            .put("title", it.title)
                            .put("subtitle", it.subtitle)
                            .put("thumb", it.thumbnailUrl.orEmpty())
                            .put("browseId", it.browseId),
                    )
                }
                o.put("albums", a)
            }
            if (line.playlists.isNotEmpty()) {
                val p = JSONArray()
                line.playlists.forEach {
                    p.put(
                        JSONObject()
                            .put("id", it.playlistId)
                            .put("title", it.title)
                            .put("count", it.trackCount)
                            .put("privacy", it.privacyLabel)
                            .put("thumb", it.thumbnailUrl.orEmpty()),
                    )
                }
                o.put("playlists", p)
            }
            if (line.infos.isNotEmpty()) {
                val inf = JSONArray()
                line.infos.forEach {
                    inf.put(
                        JSONObject()
                            .put("title", it.title)
                            .put("snippet", it.snippet)
                            .put("url", it.url)
                            .put("source", it.source),
                    )
                }
                o.put("infos", inf)
            }
            arr.put(o)
        }
        context.getSharedPreferences("agent_ai_chat", Context.MODE_PRIVATE)
            .edit()
            .putString("lines", arr.toString())
            .apply()
    }
}

private fun decodeAndResizeImage(context: Context, uri: Uri): AttachedImage? = runCatching {
    val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
    var sample = 1
    val maxDim = 1280
    while (max(bounds.outWidth / sample, bounds.outHeight / sample) > maxDim * 2) sample *= 2
    val bmp = BitmapFactory.decodeByteArray(
        rawBytes,
        0,
        rawBytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return null
    val scale = (maxDim.toFloat() / max(bmp.width, bmp.height).toFloat()).coerceAtMost(1f)
    val resized = if (scale < 1f) {
        Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
    } else bmp
    val out = ByteArrayOutputStream()
    resized.compress(Bitmap.CompressFormat.JPEG, 82, out)
    val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    AttachedImage(base64 = b64, mimeType = "image/jpeg", preview = resized)
}.getOrNull()

/** Nút mở trợ lý: quả cầu cực quang xoay mềm. */
@Composable
fun AgentButton(height: Dp) {
    var open by remember { mutableStateOf(false) }
    Box(
        Modifier.size(height).clip(CircleShape).clickable { open = true },
        contentAlignment = Alignment.Center,
    ) {
        AuroraOrb(height * 0.64f, fast = false)
    }
    if (open) AgentDialog(onDismiss = { open = false })
}

private val Aurora = AuroraColors

@Composable
private fun auroraAngle(turns: Int): State<Float> {
    val phase = rememberAuroraPhase()
    val count by rememberUpdatedState(turns)
    return remember(phase) { derivedStateOf { phase.value * 360f * count % 360f } }
}

@Composable
private fun AuroraOrb(size: Dp, fast: Boolean) {
    val angle by auroraAngle(if (fast) 10 else 3)
    Canvas(Modifier.size(size)) {
        rotate(angle) {
            drawCircle(Brush.sweepGradient(Aurora))
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.88f), Color.Transparent),
                    radius = this.size.minDimension * 0.44f,
                ),
            )
        }
    }
}

@Composable
private fun TypingDots(status: String) {
    val wave = rememberInfiniteTransition(label = "dots")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { i ->
                val up by wave.animateFloat(
                    0f, 1f,
                    infiniteRepeatable(tween(420), RepeatMode.Reverse, initialStartOffset = StartOffset(i * 140)),
                    label = "dot",
                )
                Box(Modifier.offset(y = (-4.5f * up).dp).size(7.dp).clip(CircleShape).background(Aurora[i % Aurora.size]))
            }
        }
        if (status.isNotBlank()) {
            Text(
                status,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(onSurface.copy(alpha = 0.09f))
            .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

private fun openAlbum(item: BrowseItem) {
    MusicLink.consume(Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/browse/${item.browseId}")))
}

private fun openPlaylist(playlistId: String) {
    MusicLink.consume(Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/playlist?list=${playlistId.removePrefix("VL")}")))
}

private fun openExternalUrl(context: Context, url: String) {
    if (url.startsWith("https://") || url.startsWith("http://")) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

private fun formatMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
}

private suspend fun getPlaylistsCached(force: Boolean = false): List<UserPlaylist> {
    val now = System.currentTimeMillis()
    if (!force && cachedPlaylists.isNotEmpty() && now - cachedPlaylistsAtMs < 60_000L) {
        return cachedPlaylists
    }
    val fetched = YtMusicRepository.userPlaylists().getOrNull()
    if (fetched != null) {
        cachedPlaylists = fetched
        cachedPlaylistsAtMs = now
    }
    return cachedPlaylists
}

private fun buildAppContextSnapshot(controller: MediaController?, playlists: List<UserPlaylist>): String = buildString {
    if (controller != null) {
        val meta = controller.currentMediaItem?.mediaMetadata
        val title = meta?.title?.toString().orEmpty()
        val artist = meta?.artist?.toString().orEmpty()
        val pos = formatMs(controller.currentPosition)
        val dur = formatMs(controller.duration)
        val playState = if (controller.isPlaying) "ĐANG PHÁT" else "TẠM DỪNG"
        val repeat = when (controller.repeatMode) {
            Player.REPEAT_MODE_ONE -> "ONE"
            Player.REPEAT_MODE_ALL -> "ALL"
            else -> "OFF"
        }
        appendLine("Trạng thái phát: $playState | ${if (title.isBlank()) "chưa chọn bài" else "$title - $artist"} ($pos / $dur)")
        appendLine("Player: shuffle=${controller.shuffleModeEnabled}, repeat=$repeat, volume=${"%.2f".format(controller.volume)}, queueSize=${controller.mediaItemCount}, currentIndex=${controller.currentMediaItemIndex}")
        if (controller.mediaItemCount > 0) {
            val start = (controller.currentMediaItemIndex).coerceAtLeast(0)
            val end = minOf(controller.mediaItemCount, start + 12)
            val items = (start until end).map { idx ->
                val item = controller.getMediaItemAt(idx).mediaMetadata
                val label = listOfNotNull(item.title?.toString(), item.artist?.toString()).joinToString(" - ").ifBlank { "Bài $idx" }
                "[$idx] $label"
            }
            appendLine("Hàng chờ gần nhất: ${items.joinToString(" | ")}")
        }
    } else {
        appendLine("Trạng thái phát: chưa kết nối trình phát")
    }
    val deadline = SleepTimer.deadline.value
    val sleepText = when {
        SleepTimer.afterTrack.value -> "hết bài hiện tại"
        deadline != null -> {
            val leftMin = ((deadline - SystemClock.elapsedRealtime()) / 60_000L).coerceAtLeast(0L)
            "còn ~$leftMin phút"
        }
        else -> "tắt"
    }
    appendLine(
        "Cài đặt app: automix=${AppSettings.smartFadeEnabled.value}, pc_automix=${AppSettings.pcAutomix.value}, " +
            "motion=${AppSettings.motionEnabled.value}, aurora=${AppSettings.motionAurora.value}, " +
            "lock_seek_fx=${AppSettings.lockSeekFx.value}, lock_track_fx=${AppSettings.lockScreenTrackFx.value}, sleep=$sleepText",
    )
    if (playlists.isNotEmpty()) {
        val plText = playlists.take(25).joinToString(" | ") { "${it.title} (id=${it.playlistId})" }
        appendLine("Playlist có sẵn (${playlists.size}): $plText")
    } else {
        appendLine("Playlist có sẵn: chưa tải hoặc trống (có thể gọi list_playlists)")
    }
}

/** Trợ lý AI dạng pop-up thiết kế Material 3 pha lẫn Liquid Glass. */
@Composable
fun AgentDialog(onDismiss: () -> Unit) {
    val controller = rememberMediaController()
    val context = LocalContext.current
    val lines = chat
    var dialogAlive by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) { loadChatHistory(context.applicationContext) }
    SideEffect { latestController = controller }
    DisposableEffect(Unit) {
        onDispose {
            dialogAlive = false
            latestController = null
        }
    }

    val prefs = remember { openSecureAgentPrefs(context) }
    var urlInput by remember { mutableStateOf(prefs.getString("url", "").orEmpty()) }
    var keyInput by remember { mutableStateOf(prefs.getString("key", "").orEmpty()) }
    var modelInput by remember { mutableStateOf(prefs.getString("model", "").orEmpty()) }
    var serperKeyInput by remember { mutableStateOf(prefs.getString("serper_key", "").orEmpty()) }
    var tavilyKeyInput by remember { mutableStateOf(prefs.getString("tavily_key", "").orEmpty()) }
    var braveKeyInput by remember { mutableStateOf(prefs.getString("brave_key", "").orEmpty()) }
    var googleSearchOn by remember { mutableStateOf(prefs.getBoolean("google_search", false)) }
    var setup by remember { mutableStateOf(keyInput.isBlank()) }
    var input by remember { mutableStateOf("") }
    var attachedImage by remember { mutableStateOf<AttachedImage?>(null) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val img = withContext(Dispatchers.IO) { decodeAndResizeImage(context.applicationContext, uri) }
                if (img != null) attachedImage = img
            }
        }
    }

    val cs = MaterialTheme.colorScheme
    val isDark = cs.surface.red * 0.299f + cs.surface.green * 0.587f + cs.surface.blue * 0.114f < 0.5f
    val glassBase = if (isDark) Color(0xFF14161E).copy(alpha = 0.80f) else Color(0xFFF6F7FB).copy(alpha = 0.84f)
    val cardBorder = Brush.verticalGradient(
        if (isDark) listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.14f))
        else listOf(Color.White.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.08f), Color.White.copy(alpha = 0.55f)),
    )

    LaunchedEffect(lines.size, agentBusy, streamingText.length / 40) {
        if (lines.isNotEmpty() || streamingText.isNotEmpty()) {
            val target = (lines.size + if (agentBusy || streamingText.isNotEmpty()) 0 else -1).coerceAtLeast(0)
            list.animateScrollToItem(target)
        }
    }

    fun stopCurrent() {
        activeJob?.cancel()
        activeJob = null
        agentBusy = false
        agentStatus = ""
        streamingText = ""
    }

    fun send(customText: String? = null) {
        val text = (customText ?: input).trim()
        val image = if (customText == null) attachedImage else null
        if ((text.isEmpty() && image == null) || agentBusy) return
        val url = prefs.getString("url", "").orEmpty()
        val key = prefs.getString("key", "").orEmpty()
        val model = prefs.getString("model", "").orEmpty()
        val serperKey = prefs.getString("serper_key", "").orEmpty().trim()
        val tavilyKey = prefs.getString("tavily_key", "").orEmpty().trim()
        val braveKey = prefs.getString("brave_key", "").orEmpty().trim()
        val useGoogleSearch = googleSearchOn && url.isBlank()

        val displayText = text.ifEmpty { "Phân tích hình ảnh này giúp mình." }
        lines += Line(true, displayText, hasImage = image != null, imagePreview = image?.preview)
        saveChatHistory(context.applicationContext)
        if (customText == null) {
            input = ""
            attachedImage = null
        }
        if (key.isEmpty()) {
            lines += Line(false, "Chưa có API key cho trợ lý. Bấm biểu tượng cài đặt ở góc trên để nhập.", error = true)
            saveChatHistory(context.applicationContext)
            return
        }

        agentBusy = true
        agentStatus = if (useGoogleSearch) "Đang tìm Google…" else "Đang suy nghĩ…"
        streamingText = ""
        val appCtx = context.applicationContext

        activeJob = agentScope.launch {
            try {
                val playlistsSnapshot = withContext(Dispatchers.IO) { runCatching { getPlaylistsCached(false) }.getOrDefault(emptyList()) }
                val snapshot = buildAppContextSnapshot(latestController, playlistsSnapshot)
                val baseHistory = lines.filterNot { it.error }.takeLast(MAX_HISTORY_LINES).dropWhile { !it.mine }

                // Chế độ Google Search Grounding (Gemini gốc, streaming chữ chạy dần + nguồn thật)
                if (useGoogleSearch) {
                    val result = try {
                        withContext(Dispatchers.IO) {
                            askGeminiGoogleSearchStream(key, model, snapshot, baseHistory, image) { partial ->
                                streamingText = partial
                            }
                        }
                    } catch (e: Exception) {
                        if (!isQuotaError(e)) throw e
                        streamingText = ""
                        agentStatus = "Google Search hết lượt • Đang tra nguồn thay thế…"
                        val freeCards = withContext(Dispatchers.IO) {
                            lookupInfo(displayText, serperKey, tavilyKey, braveKey)
                        }
                        val fallbackReply = try {
                            withContext(Dispatchers.IO) {
                                askGeminiWithFreeSearchFallback(key, model, snapshot, baseHistory, image, freeCards) { partial ->
                                    streamingText = partial
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            streamingText = ""
                            ""
                        }.trim()
                        val bodyText = when {
                            fallbackReply.isNotBlank() -> fallbackReply
                            freeCards.isNotEmpty() -> freeCards.joinToString("\n\n") { card ->
                                val summary = card.snippet.ifBlank { card.url }
                                "**${card.title}** (${card.source})\n$summary"
                            }
                            else -> "Chưa tìm thấy thông tin phù hợp trên nguồn thay thế (Serper/Tavily/Brave/DuckDuckGo/Wikipedia)."
                        }
                        val usedSources = freeCards.map { it.source }.distinct().joinToString(", ")
                        val notice = if (usedSources.isNotEmpty()) {
                            "Google Search hết lượt → đã dùng nguồn miễn phí ($usedSources)"
                        } else {
                            "Google Search hết lượt → đã dùng nguồn miễn phí"
                        }
                        val detailLine = e.message?.takeIf { it.isNotBlank() }?.let { "\n($it)" }.orEmpty()
                        "$notice$detailLine\n\n$bodyText" to freeCards
                    }
                    streamingText = ""
                    lines += Line(
                        mine = false,
                        text = result.first.ifBlank { "Không tìm thấy thông tin phù hợp." },
                        infos = result.second,
                    )
                    saveChatHistory(appCtx)
                    return@launch
                }

                // Agent Loop nhiều bước (tối đa MAX_AGENT_STEPS vòng)
                val loopHistory = baseHistory.toMutableList()
                var finalReply = ""
                var lastActions: JSONArray? = null
                val allAlbums = mutableListOf<BrowseItem>()
                val allPlaylists = mutableListOf<PlaylistCard>()
                val allInfos = mutableListOf<InfoCard>()
                val actionLogs = mutableListOf<String>()

                for (step in 1..MAX_AGENT_STEPS) {
                    agentStatus = if (step == 1) "Đang suy nghĩ…" else "Bước $step/$MAX_AGENT_STEPS…"
                    streamingText = ""
                    val currentImg = if (step == 1) image else null
                    val json = withContext(Dispatchers.IO) {
                        askStructuredStream(url, key, model, snapshot, loopHistory, currentImg) { partial ->
                            streamingText = partial
                        }
                    }
                    streamingText = ""
                    val actions = json.optJSONArray("actions")
                    lastActions = actions
                    val stepReply = json.optString("reply").trim()

                    val feedbackParts = mutableListOf<String>()

                    // Các action cần trả dữ liệu ngược lại cho AI suy luận bước kế tiếp
                    if (hasAction(actions, "list_playlists")) {
                        agentStatus = "Đang đọc danh sách playlist…"
                        val pls = withContext(Dispatchers.IO) { getPlaylistsCached(true) }
                        pls.take(10).forEach {
                            allPlaylists += PlaylistCard(it.playlistId, it.title, 0, "Có sẵn", it.thumbnailUrl)
                        }
                        val summary = if (pls.isEmpty()) "Không tìm thấy playlist nào (hoặc chưa đăng nhập)."
                        else pls.joinToString("\n") { "- ${it.title} (id=${it.playlistId})" }
                        feedbackParts += "Kết quả list_playlists:\n$summary"
                    }

                    val webQueries = extractWebQueries(actions)
                    if (webQueries.isNotEmpty()) {
                        agentStatus = "Đang tra thông tin…"
                        val cards = withContext(Dispatchers.IO) {
                            webQueries.flatMap { lookupInfo(it, serperKey, tavilyKey, braveKey) }.distinctBy { it.url }.take(MAX_INFO_CARDS)
                        }
                        allInfos += cards
                        val facts = if (cards.isEmpty()) "Không tìm thấy dữ liệu ngoài."
                        else cards.joinToString("\n\n") { "[${it.source}] ${it.title}: ${it.snippet}" }
                        feedbackParts += "Kết quả web_search:\n$facts"
                    }

                    val readTargets = extractActionStrings(actions, "read_playlist", "playlist")
                    if (readTargets.isNotEmpty()) {
                        agentStatus = "Đang đọc bài trong playlist…"
                        val pls = withContext(Dispatchers.IO) { getPlaylistsCached(false) }
                        for (t in readTargets.take(2)) {
                            val match = resolvePlaylist(pls, t)
                            if (match != null) {
                                val tracks = withContext(Dispatchers.IO) { YtMusicRepository.playlistEntries(match.browseId).getOrNull().orEmpty() }
                                val listText = tracks.take(30).joinToString("\n") { "- ${it.title} - ${it.artist}" }
                                feedbackParts += "Bài trong playlist '${match.title}' (${tracks.size} bài):\n$listText"
                            } else {
                                feedbackParts += "Không tìm thấy playlist '$t'."
                            }
                        }
                    }

                    // Các action thực thi ngay (tạo/sửa playlist, album, điều khiển player, cài đặt)
                    val plCreated = if (hasAction(actions, "create_playlist")) {
                        agentStatus = "Đang tạo playlist…"
                        createPlaylistsFromActions(actions)
                    } else emptyList<PlaylistCard>() to ""
                    allPlaylists += plCreated.first
                    if (plCreated.second.isNotBlank()) actionLogs += plCreated.second

                    val plEdited = if (hasAnyAction(actions, setOf("add_to_playlist", "remove_from_playlist", "rename_playlist", "delete_playlist"))) {
                        agentStatus = "Đang cập nhật playlist…"
                        editExistingPlaylists(actions)
                    } else emptyList<PlaylistCard>() to ""
                    allPlaylists += plEdited.first
                    if (plEdited.second.isNotBlank()) actionLogs += plEdited.second

                    val foundAlbums = findAlbums(actions)
                    allAlbums += foundAlbums

                    val performed = perform(actions, latestController)
                    if (performed.isNotBlank()) actionLogs += performed

                    if (feedbackParts.isNotEmpty() && step < MAX_AGENT_STEPS) {
                        loopHistory += Line(false, if (stepReply.isNotBlank()) stepReply else "Đã chạy công cụ tra cứu.")
                        loopHistory += Line(
                            true,
                            "Dữ liệu công cụ trả về:\n${feedbackParts.joinToString("\n\n")}\n" +
                                "Hãy dùng dữ liệu này để trả lời trực tiếp, đầy đủ yêu cầu của người dùng hoặc gọi thêm action tiếp theo nếu cần.",
                        )
                        continue
                    }

                    finalReply = stepReply
                    break
                }

                val combinedText = listOf(finalReply, actionLogs.joinToString("\n"))
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
                    .ifBlank { "Xong rồi nhé!" }

                val line = Line(
                    mine = false,
                    text = combinedText,
                    albums = allAlbums.distinctBy { it.browseId }.take(MAX_ALBUMS_PER_TURN),
                    playlists = allPlaylists.distinctBy { it.playlistId }.take(12),
                    infos = allInfos.distinctBy { it.url }.take(MAX_INFO_CARDS),
                )
                lines += line
                saveChatHistory(appCtx)

                if (dialogAlive) {
                    if (hasAction(lastActions, "open_album")) {
                        line.albums.firstOrNull()?.let { openAlbum(it); onDismiss(); return@launch }
                    }
                    val wantsOpenPlaylist = (0 until (lastActions?.length() ?: 0)).any {
                        val a = lastActions?.optJSONObject(it)
                        a?.optString("type") == "create_playlist" && a.optBoolean("open", false)
                    }
                    if (wantsOpenPlaylist) {
                        allPlaylists.firstOrNull()?.let { openPlaylist(it.playlistId); onDismiss() }
                    }
                }
            } catch (_: CancellationException) {
                streamingText = ""
                lines += Line(false, "Đã hủy yêu cầu.", error = true)
                saveChatHistory(appCtx)
            } catch (e: Throwable) {
                streamingText = ""
                lines += Line(false, "Không gọi được AI: ${e.message}", error = true)
                saveChatHistory(appCtx)
            } finally {
                agentBusy = false
                agentStatus = ""
                streamingText = ""
                activeJob = null
            }
        }
    }

    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.42f else 0.24f))
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss))
            AnimatedVisibility(
                visibleState = shown,
                enter = scaleIn(spring(dampingRatio = 0.78f, stiffness = 320f), 0.88f, TransformOrigin(0.5f, 1f)) +
                    slideInVertically(spring(dampingRatio = 0.8f, stiffness = 300f)) { it / 4 } + fadeIn(tween(200)),
            ) {
                val angle by auroraAngle(2)
                val shellShape = RoundedCornerShape(32.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.80f)
                        .clip(shellShape)
                        .background(glassBase)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Aurora[0].copy(alpha = if (isDark) 0.11f else 0.08f),
                                    Color.Transparent,
                                    Aurora[3].copy(alpha = if (isDark) 0.12f else 0.07f),
                                ),
                            ),
                        )
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = if (isDark) 0.14f else 0.35f), Color.Transparent),
                                    startY = 0f,
                                    endY = size.height * 0.16f,
                                ),
                            )
                            val shift = angle / 360f * size.width * 2f
                            drawRoundRect(
                                Brush.linearGradient(
                                    Aurora.map { it.copy(alpha = if (isDark) 0.75f else 0.65f) },
                                    Offset(shift, 0f),
                                    Offset(shift + size.width, size.height),
                                    TileMode.Mirror,
                                ),
                                cornerRadius = CornerRadius(32.dp.toPx()),
                                style = Stroke(1.35.dp.toPx()),
                            )
                        }
                        .border(0.75.dp, cardBorder, shellShape)
                        .clickable(remember { MutableInteractionSource() }, null) {},
                ) {
                    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
                        // Thanh tiêu đề Liquid Glass
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = if (isDark) 0.08f else 0.55f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                AuroraOrb(24.dp, fast = agentBusy)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Trợ lý AI",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = cs.onSurface,
                                )
                                Text(
                                    when {
                                        agentBusy && agentStatus.isNotBlank() -> agentStatus
                                        googleSearchOn && urlInput.isBlank() -> "Google Search Grounding • Trực tiếp"
                                        urlInput.isNotBlank() -> "OpenAI API • Stream + Ảnh"
                                        else -> "Gemini • Agent Loop + Ảnh + Playlist"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurface.copy(alpha = 0.62f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (lines.isNotEmpty() && !setup) {
                                GlassIconButton(onClick = {
                                    chat.clear()
                                    saveChatHistory(context.applicationContext)
                                }) {
                                    Icon(SfIcons.DeleteSweep, contentDescription = "Xóa hội thoại", tint = cs.onSurface.copy(alpha = 0.85f), modifier = Modifier.size(17.dp))
                                }
                            }
                            GlassIconButton(onClick = { setup = !setup }) {
                                Icon(
                                    SfIcons.Settings,
                                    contentDescription = "Cài đặt API",
                                    tint = if (setup) cs.primary else cs.onSurface.copy(alpha = 0.85f),
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                            GlassIconButton(onClick = onDismiss) {
                                Icon(SfIcons.Close, contentDescription = "Đóng", tint = cs.onSurface.copy(alpha = 0.85f), modifier = Modifier.size(17.dp))
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth().height(0.75.dp).background(cs.onSurface.copy(alpha = 0.08f)))

                        if (setup) {
                            Column(
                                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    "Cấu hình API (đã mã hóa bằng Android Keystore)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = cs.onSurface.copy(alpha = 0.85f),
                                )
                                OutlinedTextField(
                                    value = urlInput,
                                    onValueChange = { urlInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    label = { Text("Địa chỉ API (để trống = Gemini)") },
                                    singleLine = true,
                                )
                                OutlinedTextField(
                                    value = keyInput,
                                    onValueChange = { keyInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    label = { Text("API key của trợ lý (mã hóa)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                )
                                OutlinedTextField(
                                    value = modelInput,
                                    onValueChange = { modelInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    label = { Text("Mã model (Gemini có thể để trống)") },
                                    singleLine = true,
                                )
                                Text(
                                    "Nguồn tìm kiếm thay thế Google Search (tùy chọn — bỏ trống tự dùng DuckDuckGo & Wikipedia)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onSurface.copy(alpha = 0.7f),
                                )
                                OutlinedTextField(
                                    value = serperKeyInput,
                                    onValueChange = { serperKeyInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    label = { Text("Serper.dev API key (Google thật, 2500 lượt free)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                )
                                OutlinedTextField(
                                    value = tavilyKeyInput,
                                    onValueChange = { tavilyKeyInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    label = { Text("Tavily API key (1000 lượt/tháng free)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                )
                                OutlinedTextField(
                                    value = braveKeyInput,
                                    onValueChange = { braveKeyInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    label = { Text("Brave Search API key (tùy chọn)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                )
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = {
                                        prefs.edit()
                                            .putString("url", urlInput.trim())
                                            .putString("key", keyInput.trim())
                                            .putString("model", modelInput.trim())
                                            .putString("serper_key", serperKeyInput.trim())
                                            .putString("tavily_key", tavilyKeyInput.trim())
                                            .putString("brave_key", braveKeyInput.trim())
                                            .apply()
                                        setup = false
                                    },
                                    enabled = keyInput.isNotBlank(),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.fillMaxWidth().height(46.dp),
                                ) {
                                    Text("Lưu cấu hình an toàn", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else {
                            LazyColumn(
                                state = list,
                                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (lines.isEmpty()) item {
                                    Column(
                                        Modifier.fillMaxWidth().padding(top = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            "Bạn cần mình giúp gì hôm nay?",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = cs.onSurface.copy(alpha = 0.85f),
                                        )
                                        val suggestions = listOf(
                                            "Xem danh sách playlist của mình",
                                            "Tạo playlist nhạc chill đêm 15 bài",
                                            "Bật chế độ trộn và tua tới 1 phút",
                                            "Giải thích cực quang hình thành thế nào?",
                                            "Đổi hiệu ứng thanh tua sang Sóng cực quang",
                                        )
                                        suggestions.forEach { hint ->
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .background(cs.onSurface.copy(alpha = if (isDark) 0.08f else 0.05f))
                                                    .border(0.75.dp, Color.White.copy(alpha = if (isDark) 0.14f else 0.5f), RoundedCornerShape(18.dp))
                                                    .clickable { send(hint) }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(
                                                    when {
                                                        hint.contains("playlist") -> SfIcons.AddToPlaylist
                                                        hint.startsWith("Giải thích") -> Icons.Rounded.Public
                                                        hint.startsWith("Đổi hiệu ứng") -> SfIcons.Tune
                                                        else -> SfIcons.AutoAwesome
                                                    },
                                                    contentDescription = null,
                                                    tint = cs.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(hint, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface.copy(alpha = 0.90f))
                                            }
                                        }
                                    }
                                }

                                items(lines) { line ->
                                    Column(
                                        Modifier.fillMaxWidth().animateItem(),
                                        horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start,
                                    ) {
                                        val bubbleShape = if (line.mine) {
                                            RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)
                                        } else {
                                            RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
                                        }
                                        Box(
                                            Modifier
                                                .widthIn(max = 316.dp)
                                                .clip(bubbleShape)
                                                .background(
                                                    when {
                                                        line.error -> Brush.linearGradient(
                                                            listOf(cs.errorContainer.copy(alpha = 0.72f), cs.errorContainer.copy(alpha = 0.55f)),
                                                        )
                                                        line.mine -> Brush.linearGradient(
                                                            listOf(cs.primary.copy(alpha = 0.85f), Color(0xFF4C7CFF).copy(alpha = 0.82f)),
                                                        )
                                                        else -> Brush.linearGradient(
                                                            if (isDark) listOf(Color.White.copy(alpha = 0.11f), Color.White.copy(alpha = 0.06f))
                                                            else listOf(Color.White.copy(alpha = 0.78f), Color.White.copy(alpha = 0.56f)),
                                                        )
                                                    },
                                                )
                                                .border(
                                                    0.75.dp,
                                                    if (line.mine) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = if (isDark) 0.15f else 0.7f),
                                                    bubbleShape,
                                                )
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                line.imagePreview?.let { bmp ->
                                                    Image(
                                                        bitmap = bmp.asImageBitmap(),
                                                        contentDescription = "Ảnh đính kèm",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .widthIn(max = 220.dp)
                                                            .heightIn(max = 180.dp)
                                                            .clip(RoundedCornerShape(14.dp)),
                                                    )
                                                }
                                                if (line.hasImage && line.imagePreview == null) {
                                                    Text("[Đã gửi kèm ảnh]", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                                                }
                                                Text(
                                                    line.text,
                                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                                    color = when {
                                                        line.error -> cs.onErrorContainer
                                                        line.mine -> Color.White
                                                        else -> cs.onSurface
                                                    },
                                                )
                                            }
                                        }

                                        line.playlists.forEach { pl ->
                                            Spacer(Modifier.height(8.dp))
                                            Row(
                                                Modifier
                                                    .fillMaxWidth(0.92f)
                                                    .clip(RoundedCornerShape(20.dp))
                                                    .background(cs.onSurface.copy(alpha = if (isDark) 0.10f else 0.06f))
                                                    .border(0.75.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(20.dp))
                                                    .clickable { openPlaylist(pl.playlistId); onDismiss() }
                                                    .padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                if (!pl.thumbnailUrl.isNullOrBlank()) {
                                                    AsyncImage(pl.thumbnailUrl, pl.title, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                                                } else {
                                                    Box(
                                                        Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(cs.primary.copy(alpha = 0.22f)),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(SfIcons.PlaylistPlay, null, tint = cs.primary, modifier = Modifier.size(22.dp))
                                                    }
                                                }
                                                Column(Modifier.weight(1f)) {
                                                    Text(pl.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, color = cs.onSurface)
                                                    Text(
                                                        if (pl.trackCount > 0) "${pl.trackCount} bài • ${pl.privacyLabel}" else pl.privacyLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = cs.onSurface.copy(alpha = 0.65f),
                                                    )
                                                }
                                                Box(
                                                    Modifier
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(cs.primary.copy(alpha = 0.22f))
                                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                                ) {
                                                    Text("Mở", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = cs.primary)
                                                }
                                            }
                                        }

                                        line.infos.forEach { info ->
                                            Spacer(Modifier.height(6.dp))
                                            Column(
                                                Modifier
                                                    .fillMaxWidth(0.94f)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(cs.onSurface.copy(alpha = if (isDark) 0.08f else 0.05f))
                                                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                                                    .clickable { openExternalUrl(context, info.url) }
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Icon(Icons.Rounded.Public, null, tint = cs.primary, modifier = Modifier.size(14.dp))
                                                    Text(info.title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = cs.onSurface)
                                                    Icon(Icons.Rounded.OpenInNew, null, tint = cs.onSurface.copy(alpha = 0.5f), modifier = Modifier.size(13.dp))
                                                }
                                                if (info.snippet.isNotBlank()) {
                                                    Text(info.snippet, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis, color = cs.onSurface.copy(alpha = 0.74f))
                                                }
                                                Text(info.source, style = MaterialTheme.typography.labelSmall, color = cs.primary.copy(alpha = 0.85f))
                                            }
                                        }

                                        if (line.albums.isNotEmpty()) LazyRow(
                                            Modifier.padding(top = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            items(line.albums) { album ->
                                                Column(
                                                    Modifier
                                                        .width(114.dp)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(cs.onSurface.copy(alpha = if (isDark) 0.08f else 0.05f))
                                                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                                                        .clickable { openAlbum(album); onDismiss() }
                                                        .padding(6.dp),
                                                ) {
                                                    AsyncImage(album.thumbnailUrl, album.title, Modifier.size(102.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                                                    Spacer(Modifier.height(5.dp))
                                                    Text(album.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = cs.onSurface)
                                                }
                                            }
                                        }
                                    }
                                }

                                // Bong bóng chữ đang stream trực tiếp
                                if (agentBusy) item {
                                    if (streamingText.isNotBlank()) {
                                        val bubbleShape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
                                        Box(
                                            Modifier
                                                .widthIn(max = 316.dp)
                                                .clip(bubbleShape)
                                                .background(
                                                    Brush.linearGradient(
                                                        if (isDark) listOf(Color.White.copy(alpha = 0.11f), Color.White.copy(alpha = 0.06f))
                                                        else listOf(Color.White.copy(alpha = 0.78f), Color.White.copy(alpha = 0.56f)),
                                                    ),
                                                )
                                                .border(0.75.dp, Color.White.copy(alpha = 0.16f), bubbleShape)
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                        ) {
                                            Text(streamingText, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp), color = cs.onSurface)
                                        }
                                    } else {
                                        TypingDots(agentStatus)
                                    }
                                }
                            }

                            // Thanh công cụ nhanh: bật/tắt Google Search + chip gợi ý
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (urlInput.isBlank()) {
                                    val gsActive = googleSearchOn
                                    Row(
                                        Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (gsActive) cs.primary.copy(alpha = 0.28f) else cs.onSurface.copy(alpha = if (isDark) 0.09f else 0.06f))
                                            .border(0.75.dp, if (gsActive) cs.primary.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                                            .clickable {
                                                googleSearchOn = !googleSearchOn
                                                prefs.edit().putBoolean("google_search", googleSearchOn).apply()
                                            }
                                            .padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(Icons.Rounded.Public, null, tint = if (gsActive) cs.primary else cs.onSurface.copy(alpha = 0.75f), modifier = Modifier.size(14.dp))
                                        Text(
                                            if (gsActive) "Google Search: BẬT" else "Google Search",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (gsActive) FontWeight.SemiBold else FontWeight.Normal),
                                            color = if (gsActive) cs.primary else cs.onSurface.copy(alpha = 0.85f),
                                        )
                                    }
                                }
                                if (lines.isNotEmpty()) {
                                    listOf("Thêm 5 bài hợp vibe vào playlist", "Tóm tắt hàng chờ", "Phát tiếp nhạc tương tự").forEach { chip ->
                                        Box(
                                            Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(cs.onSurface.copy(alpha = if (isDark) 0.09f else 0.06f))
                                                .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                                                .clickable(enabled = !agentBusy) { send(chip) }
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                        ) {
                                            Text(chip, style = MaterialTheme.typography.labelSmall, color = cs.onSurface.copy(alpha = 0.85f))
                                        }
                                    }
                                }
                            }

                            // Xem trước ảnh đã đính kèm
                            attachedImage?.let { img ->
                                Row(
                                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box {
                                        Image(
                                            bitmap = img.preview.asImageBitmap(),
                                            contentDescription = "Xem trước ảnh",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(14.dp)),
                                        )
                                        Box(
                                            Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(x = 4.dp, y = (-4).dp)
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.72f))
                                                .clickable { attachedImage = null },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(SfIcons.Close, "Bỏ ảnh", tint = Color.White, modifier = Modifier.size(12.dp))
                                        }
                                    }
                                    Text("Đã đính kèm ảnh", style = MaterialTheme.typography.labelSmall, color = cs.onSurface.copy(alpha = 0.72f))
                                }
                            }

                            // Thanh nhập Liquid Glass nổi + nút chọn ảnh + nút Gửi / Dừng
                            val inputShape = RoundedCornerShape(28.dp)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(inputShape)
                                    .background(cs.onSurface.copy(alpha = if (isDark) 0.10f else 0.06f))
                                    .border(0.85.dp, Color.White.copy(alpha = if (isDark) 0.22f else 0.72f), inputShape)
                                    .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(cs.onSurface.copy(alpha = 0.08f))
                                        .clickable(enabled = !agentBusy) { imagePicker.launch("image/*") },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = "Chọn ảnh", tint = cs.onSurface.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
                                }
                                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (input.isEmpty()) {
                                        Text(
                                            if (googleSearchOn && urlInput.isBlank()) "Hỏi bất cứ điều gì trên Google…" else "Nhắn, gửi ảnh, quản lý playlist…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = cs.onSurface.copy(alpha = 0.45f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = input,
                                        onValueChange = { input = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp, lineHeight = 20.sp),
                                        cursorBrush = SolidColor(cs.primary),
                                        maxLines = 3,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                        keyboardActions = KeyboardActions(onSend = { send() }),
                                    )
                                }
                                if (agentBusy) {
                                    Box(
                                        Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(cs.errorContainer.copy(alpha = 0.90f))
                                            .clickable { stopCurrent() },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Stop, contentDescription = "Dừng", tint = cs.onErrorContainer, modifier = Modifier.size(20.dp))
                                    }
                                } else {
                                    val canSend = input.isNotBlank() || attachedImage != null
                                    Box(
                                        Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (canSend) Brush.linearGradient(listOf(Aurora[0], Aurora[2], Aurora[3]))
                                                else Brush.linearGradient(listOf(cs.onSurface.copy(alpha = 0.14f), cs.onSurface.copy(alpha = 0.14f))),
                                            )
                                            .clickable(enabled = canSend) { send() },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.ArrowUpward,
                                            contentDescription = "Gửi",
                                            tint = if (canSend) Color.White else cs.onSurface.copy(alpha = 0.42f),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun hasAction(actions: JSONArray?, type: String): Boolean =
    actions != null && (0 until actions.length()).any { actions.optJSONObject(it)?.optString("type") == type }

private fun hasAnyAction(actions: JSONArray?, types: Set<String>): Boolean =
    actions != null && (0 until actions.length()).any { actions.optJSONObject(it)?.optString("type") in types }

private fun extractActionStrings(actions: JSONArray?, type: String, field: String): List<String> {
    if (actions == null) return emptyList()
    return (0 until actions.length())
        .mapNotNull { actions.optJSONObject(it) }
        .filter { it.optString("type") == type }
        .map { it.optString(field).trim() }
        .filter { it.isNotEmpty() }
        .distinct()
}

private fun extractWebQueries(actions: JSONArray?): List<String> =
    extractActionStrings(actions, "web_search", "query").take(MAX_WEB_QUERIES)

private fun resolvePlaylist(playlists: List<UserPlaylist>, key: String): UserPlaylist? {
    val clean = key.trim().removePrefix("VL")
    if (clean.isEmpty()) return null
    return playlists.firstOrNull { it.playlistId.removePrefix("VL").equals(clean, ignoreCase = true) }
        ?: playlists.firstOrNull { it.title.equals(clean, ignoreCase = true) }
        ?: playlists.firstOrNull { it.title.contains(clean, ignoreCase = true) }
}

private suspend fun searchSongsParallel(queries: List<String>): List<Pair<String, String?>> = coroutineScope {
    val limit = Semaphore(6)
    val jobs = queries.distinct().take(MAX_PLAYLIST_TRACKS).map { q ->
        async(Dispatchers.IO) {
            limit.withPermit {
                YtMusicRepository.search(q, SearchFilter.SONGS).getOrNull()
                    ?.filterIsInstance<SearchResult.Track>()
                    ?.firstOrNull()?.song
                    ?.let { it.videoId to it.thumbnailUrl }
            }
        }
    }
    jobs.awaitAll().filterNotNull().distinctBy { it.first }
}

private suspend fun createPlaylistsFromActions(actions: JSONArray?): Pair<List<PlaylistCard>, String> {
    if (actions == null) return emptyList<PlaylistCard>() to ""
    val cards = mutableListOf<PlaylistCard>()
    val notes = mutableListOf<String>()
    var count = 0
    for (i in 0 until actions.length()) {
        if (count >= MAX_PLAYLISTS_PER_TURN) break
        val action = actions.optJSONObject(i) ?: continue
        if (action.optString("type") != "create_playlist") continue
        count++
        val title = action.optString("title").trim().ifEmpty { "Playlist AI" }
        val privacy = when (action.optString("privacy").uppercase()) {
            "PUBLIC" -> PlaylistPrivacy.PUBLIC
            "UNLISTED" -> PlaylistPrivacy.UNLISTED
            else -> PlaylistPrivacy.PRIVATE
        }
        val queryArr = action.optJSONArray("queries") ?: JSONArray()
        val queries = (0 until minOf(queryArr.length(), MAX_PLAYLIST_TRACKS))
            .map { queryArr.optString(it).trim() }
            .filter { it.isNotEmpty() }

        val foundSongs = searchSongsParallel(queries)
        val videoIds = foundSongs.map { it.first }
        YtMusicRepository.createPlaylist(title, privacy, videoIds).onSuccess { pid ->
            cachedPlaylistsAtMs = 0L
            val privacyVi = when (privacy) {
                PlaylistPrivacy.PUBLIC -> "Công khai"
                PlaylistPrivacy.UNLISTED -> "Không công khai"
                PlaylistPrivacy.PRIVATE -> "Riêng tư"
            }
            cards += PlaylistCard(pid, title, videoIds.size, privacyVi, foundSongs.firstOrNull()?.second)
            notes += "✓ Đã tạo playlist “$title” (${videoIds.size} bài)"
        }.onFailure { err ->
            notes += "✕ Không tạo được playlist “$title”: ${err.message ?: "chưa đăng nhập YouTube Music"}"
        }
    }
    return cards to notes.joinToString("\n")
}

private suspend fun editExistingPlaylists(actions: JSONArray?): Pair<List<PlaylistCard>, String> {
    if (actions == null) return emptyList<PlaylistCard>() to ""
    val cards = mutableListOf<PlaylistCard>()
    val notes = mutableListOf<String>()
    val playlists = withContext(Dispatchers.IO) { getPlaylistsCached(false) }

    for (i in 0 until minOf(actions.length(), MAX_ACTIONS_PER_TURN)) {
        val action = actions.optJSONObject(i) ?: continue
        val type = action.optString("type")
        if (type !in setOf("add_to_playlist", "remove_from_playlist", "rename_playlist", "delete_playlist")) continue
        val targetKey = action.optString("playlist").ifBlank { action.optString("playlistId") }
        val target = resolvePlaylist(playlists, targetKey)
        if (target == null) {
            notes += "✕ Không tìm thấy playlist “$targetKey”"
            continue
        }
        when (type) {
            "add_to_playlist" -> {
                val qList = mutableListOf<String>()
                action.optJSONArray("queries")?.let { arr ->
                    for (j in 0 until minOf(arr.length(), MAX_PLAYLIST_TRACKS)) {
                        arr.optString(j).trim().takeIf { it.isNotEmpty() }?.let(qList::add)
                    }
                }
                action.optString("query").trim().takeIf { it.isNotEmpty() }?.let(qList::add)
                val songs = searchSongsParallel(qList)
                if (songs.isEmpty()) {
                    notes += "✕ Không tìm thấy bài phù hợp để thêm vào “${target.title}”"
                    continue
                }
                YtMusicRepository.addToPlaylist(target.playlistId, songs.map { it.first }).onSuccess {
                    cards += PlaylistCard(target.playlistId, target.title, songs.size, "Đã thêm bài", songs.firstOrNull()?.second ?: target.thumbnailUrl)
                    notes += "✓ Đã thêm ${songs.size} bài vào “${target.title}”"
                }.onFailure { err ->
                    notes += "✕ Lỗi thêm bài vào “${target.title}”: ${err.message}"
                }
            }
            "remove_from_playlist" -> {
                val q = action.optString("query").trim().lowercase()
                val entries = withContext(Dispatchers.IO) { YtMusicRepository.playlistEntries(target.browseId).getOrNull().orEmpty() }
                val match = entries.firstOrNull {
                    it.title.lowercase().contains(q) || "${it.title} ${it.artist}".lowercase().contains(q)
                }
                val setId = match?.setVideoId
                if (match == null || setId == null) {
                    notes += "✕ Không thấy bài “$q” trong “${target.title}”"
                    continue
                }
                YtMusicRepository.removeFromPlaylist(target.playlistId, listOf(setId to match.videoId)).onSuccess {
                    notes += "✓ Đã xóa “${match.title}” khỏi “${target.title}”"
                }.onFailure { err ->
                    notes += "✕ Lỗi xóa bài: ${err.message}"
                }
            }
            "rename_playlist" -> {
                val newTitle = action.optString("title").trim()
                if (newTitle.isEmpty()) continue
                YtMusicRepository.renamePlaylist(target.playlistId, newTitle).onSuccess {
                    cachedPlaylistsAtMs = 0L
                    notes += "✓ Đã đổi tên “${target.title}” → “$newTitle”"
                }.onFailure { err ->
                    notes += "✕ Lỗi đổi tên: ${err.message}"
                }
            }
            "delete_playlist" -> {
                YtMusicRepository.deletePlaylist(target.playlistId).onSuccess {
                    cachedPlaylistsAtMs = 0L
                    notes += "✓ Đã xóa playlist “${target.title}”"
                }.onFailure { err ->
                    notes += "✕ Lỗi xóa playlist: ${err.message}"
                }
            }
        }
    }
    return cards to notes.joinToString("\n")
}

private suspend fun findAlbums(actions: JSONArray?): List<BrowseItem> {
    if (actions == null) return emptyList()
    val found = mutableListOf<BrowseItem>()
    for (i in 0 until minOf(actions.length(), 12)) {
        val action = actions.optJSONObject(i) ?: continue
        val type = action.optString("type")
        val query = action.optString("query").trim()
        if ((type != "albums" && type != "open_album") || query.isEmpty()) continue
        val hits = YtMusicRepository.search(query, SearchFilter.ALBUMS).getOrNull()
            ?.filterIsInstance<SearchResult.Browse>()?.map { it.item }.orEmpty()
        found += hits.take(if (type == "albums") 6 else 1)
    }
    return found.distinctBy { it.browseId }.take(MAX_ALBUMS_PER_TURN)
}

private fun lookupInfo(
    query: String,
    serperKey: String = "",
    tavilyKey: String = "",
    braveKey: String = "",
): List<InfoCard> {
    val results = mutableListOf<InfoCard>()
    val encoded = URLEncoder.encode(query, "UTF-8")

    // 1. Serper.dev (kết quả Google Search thật)
    if (serperKey.isNotBlank()) {
        runCatching {
            val payload = JSONObject()
                .put("q", query)
                .put("hl", "vi")
                .put("gl", "vn")
                .put("num", 4)
            val raw = httpPostJson(
                "https://google.serper.dev/search",
                payload,
                mapOf("X-API-KEY" to serperKey),
            )
            val organic = JSONObject(raw).optJSONArray("organic")
            if (organic != null) {
                for (i in 0 until organic.length()) {
                    if (results.size >= 4) break
                    val obj = organic.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val snippet = obj.optString("snippet").trim()
                    val link = obj.optString("link").trim()
                    if (title.isNotEmpty() && link.isNotEmpty()) {
                        results += InfoCard(title, snippet, link, "Serper")
                    }
                }
            }
        }
    }

    // 2. Tavily Search API (tối ưu riêng cho AI)
    if (results.isEmpty() && tavilyKey.isNotBlank()) {
        runCatching {
            val payload = JSONObject()
                .put("api_key", tavilyKey)
                .put("query", query)
                .put("max_results", 4)
                .put("include_answer", true)
            val raw = httpPostJson("https://api.tavily.com/search", payload)
            val obj = JSONObject(raw)
            val items = obj.optJSONArray("results")
            if (items != null) {
                for (i in 0 until items.length()) {
                    if (results.size >= 4) break
                    val item = items.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    val snippet = item.optString("content").trim().take(320)
                    val url = item.optString("url").trim()
                    if (title.isNotEmpty() && url.isNotEmpty()) {
                        results += InfoCard(title, snippet, url, "Tavily")
                    }
                }
            }
        }
    }

    // 3. Brave Search API
    if (results.isEmpty() && braveKey.isNotBlank()) {
        runCatching {
            val raw = httpGet(
                "https://api.search.brave.com/res/v1/web/search?q=$encoded&count=4",
                mapOf("X-Subscription-Token" to braveKey, "Accept" to "application/json"),
            )
            val items = JSONObject(raw).optJSONObject("web")?.optJSONArray("results")
            if (items != null) {
                for (i in 0 until items.length()) {
                    if (results.size >= 4) break
                    val item = items.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    val snippet = item.optString("description").replace(Regex("<[^>]+>"), "").trim()
                    val url = item.optString("url").trim()
                    if (title.isNotEmpty() && url.isNotEmpty()) {
                        results += InfoCard(title, snippet, url, "Brave Search")
                    }
                }
            }
        }
    }

    // 4. DuckDuckGo HTML (miễn phí, không cần key, kết quả web thật)
    if (results.isEmpty()) {
        results += searchDuckDuckGoHtml(encoded)
    }

    // 5. Wikipedia (vi/en) bổ sung khi chưa đủ kết quả
    for (lang in listOf("vi", "en")) {
        if (results.size >= 4) break
        runCatching {
            val api = "https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=2&utf8=1&format=json"
            val raw = httpGet(api)
            val arr = JSONObject(raw).getJSONObject("query").getJSONArray("search")
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val title = obj.optString("title").trim()
                val snippet = cleanHtmlText(obj.optString("snippet"))
                if (title.isNotEmpty()) {
                    val pageUrl = "https://$lang.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                    results += InfoCard(title, snippet, pageUrl, "Wikipedia (${lang.uppercase()})")
                }
            }
        }
    }

    // 6. DuckDuckGo Instant Answer API (fallback cuối)
    if (results.size < 4) {
        runCatching {
            val raw = httpGet("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
            val obj = JSONObject(raw)
            val abs = obj.optString("AbstractText").trim()
            val heading = obj.optString("Heading").ifBlank { query }
            val absUrl = obj.optString("AbstractURL").trim()
            if (abs.isNotEmpty() && absUrl.isNotEmpty()) {
                results += InfoCard(heading, abs, absUrl, obj.optString("AbstractSource").ifBlank { "DuckDuckGo" })
            } else {
                val related = obj.optJSONArray("RelatedTopics")
                if (related != null) {
                    for (i in 0 until related.length()) {
                        if (results.size >= 4) break
                        val item = related.optJSONObject(i) ?: continue
                        val text = item.optString("Text").trim()
                        val firstUrl = item.optString("FirstURL").trim()
                        if (text.isNotEmpty() && firstUrl.isNotEmpty()) {
                            val title = text.substringBefore(" - ").take(80).ifBlank { query }
                            results += InfoCard(title, text, firstUrl, "DuckDuckGo")
                        }
                    }
                }
            }
        }
    }
    return results.distinctBy { it.url }.take(4)
}

private fun cleanHtmlText(raw: String): String = raw
    .replace(Regex("<[^>]+>"), "")
    .replace("&quot;", "\"")
    .replace("&amp;", "&")
    .replace("&#039;", "'")
    .replace("&#x27;", "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&nbsp;", " ")
    .replace(Regex("\\s+"), " ")
    .trim()

private fun searchDuckDuckGoHtml(encodedQuery: String): List<InfoCard> = runCatching {
    val html = httpGet(
        "https://html.duckduckgo.com/html/?q=$encodedQuery",
        mapOf("Accept" to "text/html", "Accept-Language" to "vi-VN,vi;q=0.9,en;q=0.8"),
    )
    if (html.isBlank()) return@runCatching emptyList()
    val out = mutableListOf<InfoCard>()
    val linkRegex = Regex("""class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL))
    val snippetRegex = Regex("""class="result__snippet"[^>]*>(.*?)</(?:a|div)>""", setOf(RegexOption.DOT_MATCHES_ALL))
    val links = linkRegex.findAll(html).take(4).toList()
    val snippets = snippetRegex.findAll(html).take(4).toList()
    links.forEachIndexed { idx, match ->
        val rawHref = match.groupValues[1].replace("&amp;", "&")
        val targetUrl = when {
            rawHref.contains("uddg=") -> runCatching {
                URLDecoder.decode(rawHref.substringAfter("uddg=").substringBefore("&"), "UTF-8")
            }.getOrDefault(rawHref)
            rawHref.startsWith("//") -> "https:$rawHref"
            else -> rawHref
        }
        val title = cleanHtmlText(match.groupValues[2])
        val snippet = snippets.getOrNull(idx)?.groupValues?.get(1)?.let(::cleanHtmlText).orEmpty()
        if (title.isNotEmpty() && targetUrl.startsWith("http")) {
            out += InfoCard(title, snippet, targetUrl, "DuckDuckGo")
        }
    }
    out
}.getOrDefault(emptyList())

private const val RULES = """Bạn là trợ lý AI đa năng thông minh tích hợp trong app nghe nhạc BitChord.
Bạn hiểu toàn bộ trạng thái app được cung cấp và có thể trả lời MỌI chủ đề (kiến thức, khoa học, công nghệ, học tập, đời sống, hình ảnh...), không chỉ âm nhạc.
Trả lời tự nhiên, rõ ràng bằng ngôn ngữ của người dùng.
CHỈ trả về JSON hợp lệ: {"reply": "...", "actions": [...]}.
Các action hợp lệ:
- {"type":"play","query":"tên bài ca sĩ"} phát ngay.
- {"type":"queue","query":"tên bài ca sĩ"} thêm vào hàng chờ.
- {"type":"pause"} {"type":"resume"} {"type":"next"} {"type":"previous"}
- {"type":"seek","seconds":90} hoặc {"type":"seek","percent":50} tua bài đang phát.
- {"type":"shuffle","on":true} bật/tắt trộn bài.
- {"type":"repeat","mode":"off|one|all"} chỉnh chế độ lặp lại.
- {"type":"volume","level":0.6} chỉnh âm lượng (0.0..1.0).
- {"type":"jump_to","index":2} phát bài thứ index trong hàng chờ.
- {"type":"remove_queue","index":2} xóa bài thứ index khỏi hàng chờ.
- {"type":"clear_queue","all":false} xóa hàng chờ (giữ bài hiện tại nếu all=false).
- {"type":"sleep","minutes":30} (0 = hủy; hoặc "afterTrack":true).
- {"type":"set","name":"automix|pc_automix|motion|aurora","on":true}
- {"type":"set","name":"lock_seek_fx","value":"BOTH|SWEEP|AURORA|NONE"}
- {"type":"set","name":"lock_track_fx","value":"FLIP|FLIP_V|SLIDE|ZOOM|VINYL|NONE"}
- {"type":"list_playlists"} lấy danh sách playlist có sẵn của người dùng (Agent Loop sẽ trả dữ liệu để bạn đọc tiếp).
- {"type":"read_playlist","playlist":"id hoặc tên"} xem bài hát trong một playlist có sẵn.
- {"type":"create_playlist","title":"Tên","privacy":"PRIVATE|UNLISTED|PUBLIC","open":false,"queries":["bài 1 ca sĩ",...]} tạo playlist YouTube Music mới (tối đa 50 bài).
- {"type":"add_to_playlist","playlist":"id hoặc tên","queries":["bài 1 ca sĩ",...]} thêm bài vào playlist có sẵn.
- {"type":"remove_from_playlist","playlist":"id hoặc tên","query":"tên bài"} xóa bài khỏi playlist.
- {"type":"rename_playlist","playlist":"id hoặc tên","title":"Tên mới"} đổi tên playlist.
- {"type":"delete_playlist","playlist":"id hoặc tên"} xóa playlist (chỉ khi người dùng yêu cầu rõ).
- {"type":"web_search","query":"từ khóa"} tra nhanh Wikipedia/Web (Agent Loop sẽ trả kết quả để bạn tổng hợp).
- {"type":"albums","query":"tên album/chủ đề"} hiện thẻ album gợi ý.
- {"type":"open_album","query":"tên album ca sĩ"} mở luôn album.
Không bịa action khác; nếu cần thông tin playlist trước khi sửa thì gọi list_playlists trước."""

private fun parseJsonLoose(text: String): JSONObject {
    val clean = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    runCatching { return JSONObject(clean) }
    val first = clean.indexOf('{')
    val last = clean.lastIndexOf('}')
    if (first >= 0 && last > first) {
        runCatching { return JSONObject(clean.substring(first, last + 1)) }
    }
    return JSONObject().put("reply", clean)
}

/** Rút phần text của trường "reply" để hiển thị mượt khi đang stream JSON. */
private fun extractStreamingReply(partial: String): String {
    val keyIdx = partial.indexOf("\"reply\"")
    if (keyIdx < 0) return if (partial.trimStart().startsWith("{")) "" else partial
    val colon = partial.indexOf(':', keyIdx + 7)
    if (colon < 0) return ""
    val startQuote = partial.indexOf('"', colon + 1)
    if (startQuote < 0) return ""
    val out = StringBuilder()
    var i = startQuote + 1
    while (i < partial.length) {
        val c = partial[i]
        if (c == '\\' && i + 1 < partial.length) {
            when (val next = partial[i + 1]) {
                'n' -> out.append('\n')
                't' -> out.append('\t')
                'r' -> {}
                '"', '\\', '/' -> out.append(next)
                else -> out.append(next)
            }
            i += 2
            continue
        }
        if (c == '"') break
        out.append(c)
        i++
    }
    return out.toString()
}

private fun askGeminiGoogleSearchStream(
    key: String,
    savedModel: String,
    snapshot: String,
    history: List<Line>,
    image: AttachedImage?,
    onPartial: (String) -> Unit,
): Pair<String, List<InfoCard>> {
    val model = savedModel.removePrefix("models/").lowercase().replace(' ', '-').ifEmpty { "gemini-flash-latest" }
    val system = "Bạn là trợ lý AI đa năng trong app BitChord. Hãy trả lời tự nhiên, chính xác bằng tiếng Việt (hoặc ngôn ngữ người dùng) dựa trên kết quả Google Search mới nhất.\n\nTrạng thái app:\n$snapshot"
    val contents = buildGeminiContents(history, image)
    val body = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        .put("contents", contents)
        .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))

    val rawBuilder = StringBuilder()
    val infoCards = mutableListOf<InfoCard>()
    val seenUrls = mutableSetOf<String>()

    val exec: (String) -> Unit = { m ->
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$m:streamGenerateContent?alt=sse"
        streamSse(endpoint, "x-goog-api-key", key, key, m, body) { data ->
            if (data == "[DONE]") return@streamSse
            runCatching {
                val obj = JSONObject(data)
                val cand = obj.optJSONArray("candidates")?.optJSONObject(0) ?: return@runCatching
                val parts = cand.optJSONObject("content")?.optJSONArray("parts")
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val p = parts.getJSONObject(i)
                        if (!p.optBoolean("thought")) {
                            rawBuilder.append(p.optString("text"))
                        }
                    }
                    onPartial(rawBuilder.toString())
                }
                cand.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")?.let { chunks ->
                    for (i in 0 until chunks.length()) {
                        val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                        val url = web.optString("uri").trim()
                        val title = web.optString("title").ifBlank { url }
                        if (url.isNotEmpty() && seenUrls.add(url)) {
                            infoCards += InfoCard(title, "", url, "Google Search")
                        }
                    }
                }
            }
        }
    }

    try {
        exec(model)
    } catch (e: Exception) {
        if (!shouldFallback(e) || model == FALLBACK_MODEL) throw e
        rawBuilder.setLength(0)
        infoCards.clear()
        seenUrls.clear()
        exec(FALLBACK_MODEL)
    }
    return rawBuilder.toString().trim() to infoCards.take(MAX_INFO_CARDS)
}

private fun askGeminiWithFreeSearchFallback(
    key: String,
    savedModel: String,
    snapshot: String,
    history: List<Line>,
    image: AttachedImage?,
    freeCards: List<InfoCard>,
    onPartial: (String) -> Unit,
): String {
    val model = savedModel.removePrefix("models/").lowercase().replace(' ', '-').ifEmpty { "gemini-flash-latest" }
    val facts = if (freeCards.isEmpty()) {
        "Không có kết quả bổ sung từ Wikipedia/DuckDuckGo."
    } else {
        freeCards.joinToString("\n\n") { "[${it.source}] ${it.title}: ${it.snippet}" }
    }
    val system = "Bạn là trợ lý AI đa năng trong app BitChord. Google Search đang hết lượt nên hãy trả lời tự nhiên, chính xác bằng tiếng Việt (hoặc ngôn ngữ người dùng) dựa trên dữ liệu Wikipedia/DuckDuckGo miễn phí bên dưới và kiến thức sẵn có.\n\nDữ liệu tra cứu:\n$facts\n\nTrạng thái app:\n$snapshot"
    val body = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        .put("contents", buildGeminiContents(history, image))

    val rawBuilder = StringBuilder()
    val exec: (String) -> Unit = { m ->
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$m:streamGenerateContent?alt=sse"
        streamSse(endpoint, "x-goog-api-key", key, key, m, body) { data ->
            if (data == "[DONE]") return@streamSse
            runCatching {
                val cand = JSONObject(data).optJSONArray("candidates")?.optJSONObject(0) ?: return@runCatching
                val parts = cand.optJSONObject("content")?.optJSONArray("parts") ?: return@runCatching
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    if (!p.optBoolean("thought")) {
                        rawBuilder.append(p.optString("text"))
                    }
                }
                onPartial(rawBuilder.toString())
            }
        }
    }
    try {
        exec(model)
    } catch (e: Exception) {
        if (!shouldFallback(e) || model == FALLBACK_MODEL) throw e
        rawBuilder.setLength(0)
        exec(FALLBACK_MODEL)
    }
    return rawBuilder.toString().trim()
}

private fun askStructuredStream(
    url: String,
    key: String,
    savedModel: String,
    snapshot: String,
    history: List<Line>,
    image: AttachedImage?,
    onPartial: (String) -> Unit,
): JSONObject {
    val system = "$RULES\n\nTrạng thái app hiện tại:\n$snapshot"
    val fullText = if (url.isBlank()) {
        askGeminiStream(key, savedModel, system, history, image, onPartial)
    } else {
        askOpenAiStream(url, key, savedModel, system, history, image, onPartial)
    }
    return parseJsonLoose(fullText)
}

private fun buildGeminiContents(history: List<Line>, image: AttachedImage?): JSONArray {
    val contents = JSONArray()
    history.forEachIndexed { idx, line ->
        val parts = JSONArray().put(JSONObject().put("text", line.text))
        if (image != null && idx == history.lastIndex && line.mine) {
            parts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().put("mimeType", image.mimeType).put("data", image.base64),
                ),
            )
        }
        contents.put(JSONObject().put("role", if (line.mine) "user" else "model").put("parts", parts))
    }
    return contents
}

private fun askGeminiStream(
    key: String,
    savedModel: String,
    system: String,
    history: List<Line>,
    image: AttachedImage?,
    onPartial: (String) -> Unit,
): String {
    val model = savedModel.removePrefix("models/").lowercase().replace(' ', '-').ifEmpty { "gemini-flash-latest" }
    val body = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        .put("contents", buildGeminiContents(history, image))
        .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))

    val builder = StringBuilder()
    val exec: (String) -> Unit = { m ->
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$m:streamGenerateContent?alt=sse"
        streamSse(endpoint, "x-goog-api-key", key, key, m, body) { data ->
            if (data == "[DONE]") return@streamSse
            runCatching {
                val parts = JSONObject(data).optJSONArray("candidates")?.optJSONObject(0)
                    ?.optJSONObject("content")?.optJSONArray("parts") ?: return@runCatching
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    if (!p.optBoolean("thought")) builder.append(p.optString("text"))
                }
                val preview = extractStreamingReply(builder.toString())
                if (preview.isNotEmpty()) onPartial(preview)
            }
        }
    }
    try {
        exec(model)
    } catch (e: Exception) {
        if (!shouldFallback(e) || model == FALLBACK_MODEL) throw e
        builder.setLength(0)
        exec(FALLBACK_MODEL)
    }
    return builder.toString()
}

private fun askOpenAiStream(
    url: String,
    key: String,
    model: String,
    system: String,
    history: List<Line>,
    image: AttachedImage?,
    onPartial: (String) -> Unit,
): String {
    require(url.startsWith("https://")) { "địa chỉ API phải bắt đầu bằng https://" }
    require(model.isNotEmpty()) { "cần nhập mã model" }
    val base = url.trimEnd('/')
    val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

    val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system))
    history.forEachIndexed { idx, line ->
        if (image != null && idx == history.lastIndex && line.mine) {
            val content = JSONArray()
                .put(JSONObject().put("type", "text").put("text", line.text))
                .put(
                    JSONObject().put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:${image.mimeType};base64,${image.base64}")),
                )
            messages.put(JSONObject().put("role", "user").put("content", content))
        } else {
            messages.put(JSONObject().put("role", if (line.mine) "user" else "assistant").put("content", line.text))
        }
    }

    val builder = StringBuilder()
    val exec: (Boolean) -> Unit = { useJsonFormat ->
        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("stream", true)
        if (useJsonFormat) body.put("response_format", JSONObject().put("type", "json_object"))
        streamSse(endpoint, "Authorization", "Bearer $key", key, model, body) { data ->
            if (data == "[DONE]") return@streamSse
            runCatching {
                val delta = JSONObject(data).optJSONArray("choices")?.optJSONObject(0)
                    ?.optJSONObject("delta")?.optString("content").orEmpty()
                if (delta.isNotEmpty()) {
                    builder.append(delta)
                    val preview = extractStreamingReply(builder.toString())
                    if (preview.isNotEmpty()) onPartial(preview)
                }
            }
        }
    }

    try {
        exec(true)
    } catch (e: Exception) {
        if (e.message?.contains("HTTP 400") == true) {
            builder.setLength(0)
            exec(false)
        } else throw e
    }
    return builder.toString()
}

private fun isQuotaError(e: Exception): Boolean {
    val msg = e.message.orEmpty()
    return msg.contains("HTTP 429") ||
        msg.contains("hết lượt", ignoreCase = true) ||
        msg.contains("quota", ignoreCase = true) ||
        msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
        msg.contains("rate limit", ignoreCase = true)
}

private fun shouldFallback(e: Exception): Boolean {
    val msg = e.message.orEmpty()
    return e is SocketTimeoutException ||
        msg.contains("quá tải") ||
        msg.contains("hết lượt") ||
        msg.contains("HTTP 404") ||
        msg.contains("HTTP 429") ||
        msg.contains("HTTP 503")
}

private fun streamSse(
    endpoint: String,
    header: String,
    value: String,
    key: String,
    model: String,
    body: JSONObject,
    onData: (String) -> Unit,
) {
    var lastError = ""
    val waits = longArrayOf(0L, 1_800L, 4_000L)
    for (wait in waits) {
        if (wait > 0L) Thread.sleep(wait)
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "text/event-stream")
            connection.setRequestProperty(header, value)
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = connection.responseCode
            if (code in 200..299) {
                connection.inputStream.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        if (line.startsWith("data:")) {
                            onData(line.removePrefix("data:").trim())
                        }
                    }
                }
                return
            }
            val raw = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val detail = runCatching {
                val errObj = JSONObject(raw).optJSONObject("error")
                val msg = errObj?.optString("message").orEmpty().trim()
                val status = errObj?.optString("status").orEmpty().trim()
                when {
                    msg.isNotEmpty() -> msg
                    status.isNotEmpty() -> status
                    else -> raw.trim()
                }
            }.getOrDefault(raw.trim())
            val safeDetail = detail.replace(key, "***").trim().take(600)
            lastError = when (code) {
                429 -> if (safeDetail.isNotEmpty()) {
                    "HTTP 429 hết lượt ($model): $safeDetail"
                } else {
                    "HTTP 429 hết lượt, thử lại sau"
                }
                503 -> "HTTP 503 model $model đang quá tải"
                else -> "lỗi HTTP $code (model $model) $safeDetail"
            }
            if (code != 503) error(lastError)
        } finally {
            connection.disconnect()
        }
    }
    error(lastError.ifBlank { "lỗi kết nối model $model" })
}

private fun httpGet(endpoint: String, headers: Map<String, String> = emptyMap()): String {
    val connection = URL(endpoint).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "GET"
        connection.connectTimeout = 8_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", "BitChord/1.0 (Android)")
        headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
        val code = connection.responseCode
        if (code !in 200..299) return ""
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

private fun httpPostJson(endpoint: String, body: JSONObject, headers: Map<String, String> = emptyMap()): String {
    val connection = URL(endpoint).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 8_000
        connection.readTimeout = 12_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "BitChord/1.0 (Android)")
        headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = connection.responseCode
        if (code !in 200..299) return ""
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

private fun perform(actions: JSONArray?, controller: MediaController?): String {
    if (actions == null) return ""
    val done = mutableListOf<String>()
    var queued = 0
    val skipTypes = setOf("albums", "open_album", "create_playlist", "add_to_playlist", "remove_from_playlist", "rename_playlist", "delete_playlist", "list_playlists", "read_playlist", "web_search")

    for (i in 0 until minOf(actions.length(), MAX_ACTIONS_PER_TURN)) {
        val action = actions.optJSONObject(i) ?: continue
        val type = action.optString("type")
        val query = action.optString("query").trim()
        if (type in skipTypes) continue

        if (type == "set") {
            val name = action.optString("name")
            val on = action.optBoolean("on")
            val strVal = action.optString("value").uppercase()
            when (name) {
                "automix" -> { AppSettings.setPcAutomix(false); AppSettings.setSmartFadeEnabled(on); done += "✓ automix: ${if (on) "bật" else "tắt"}" }
                "pc_automix" -> { AppSettings.setPcAutomix(on); AppSettings.setSmartFadeEnabled(on); done += "✓ pc_automix: ${if (on) "bật" else "tắt"}" }
                "motion" -> { AppSettings.setMotionEnabled(on); done += "✓ motion: ${if (on) "bật" else "tắt"}" }
                "aurora" -> { AppSettings.setMotionAurora(on); done += "✓ aurora: ${if (on) "bật" else "tắt"}" }
                "lock_seek_fx" -> if (strVal in setOf("BOTH", "SWEEP", "AURORA", "NONE")) {
                    AppSettings.setLockSeekFx(strVal)
                    done += "✓ Hiệu ứng thanh tua: $strVal"
                }
                "lock_track_fx" -> if (strVal in setOf("FLIP", "FLIP_V", "SLIDE", "ZOOM", "VINYL", "NONE")) {
                    AppSettings.setLockScreenTrackFx(strVal)
                    done += "✓ Hiệu ứng chuyển bài: $strVal"
                }
            }
            continue
        }

        if (type == "sleep") {
            val afterTrack = action.optBoolean("afterTrack", false)
            val minutes = action.optInt("minutes")
            when {
                afterTrack -> { SleepTimer.startAfterTrack(); done += "✓ Hẹn giờ tắt hết bài hiện tại" }
                minutes > 0 -> { SleepTimer.start(minutes); done += "✓ Hẹn giờ tắt $minutes phút" }
                else -> { SleepTimer.cancel(); done += "✓ Đã hủy hẹn giờ tắt" }
            }
            continue
        }

        val player = controller ?: return (done + "Chưa nối được trình phát, thử lại.").joinToString("\n")
        when (type) {
            "play" -> if (query.isNotEmpty()) {
                val item = MediaItem.Builder().setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery(query).build()).build()
                player.setMediaItem(item); player.prepare(); player.play(); done += "▶ $query"
            }
            "queue" -> if (query.isNotEmpty()) {
                val item = MediaItem.Builder().setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery(query).build()).build()
                player.addMediaItem(item); queued++
            }
            "pause" -> { player.pause(); done += "⏸ Tạm dừng" }
            "resume" -> { player.play(); done += "▶ Tiếp tục phát" }
            "next" -> { player.seekToNext(); done += "⏭ Chuyển bài tiếp" }
            "previous" -> { player.seekToPrevious(); done += "⏮ Quay lại bài trước" }
            "seek" -> {
                val targetMs = if (action.has("percent") && player.duration > 0L) {
                    ((action.optDouble("percent") / 100.0) * player.duration).toLong()
                } else {
                    action.optLong("seconds", 0L) * 1000L
                }.coerceAtLeast(0L)
                player.seekTo(targetMs)
                done += "⏩ Tua tới ${formatMs(targetMs)}"
            }
            "shuffle" -> {
                val on = action.optBoolean("on")
                player.shuffleModeEnabled = on
                done += "🔀 Trộn bài: ${if (on) "bật" else "tắt"}"
            }
            "repeat" -> {
                val mode = action.optString("mode").lowercase()
                player.repeatMode = when (mode) {
                    "one" -> Player.REPEAT_MODE_ONE
                    "all" -> Player.REPEAT_MODE_ALL
                    else -> Player.REPEAT_MODE_OFF
                }
                done += "🔁 Lặp lại: $mode"
            }
            "volume" -> {
                val level = action.optDouble("level", 1.0).toFloat().coerceIn(0f, 1f)
                player.volume = level
                done += "🔊 Âm lượng: ${(level * 100).toInt()}%"
            }
            "jump_to" -> {
                val idx = action.optInt("index", -1)
                if (idx in 0 until player.mediaItemCount) {
                    player.seekToDefaultPosition(idx)
                    player.play()
                    done += "▶ Nhảy tới bài #$idx"
                }
            }
            "remove_queue" -> {
                val idx = action.optInt("index", -1)
                if (idx in 0 until player.mediaItemCount) {
                    player.removeMediaItem(idx)
                    done += "✕ Đã xóa bài #$idx khỏi hàng chờ"
                }
            }
            "clear_queue" -> {
                val all = action.optBoolean("all", false)
                if (all) {
                    player.clearMediaItems()
                    done += "✓ Đã xóa toàn bộ hàng chờ"
                } else {
                    val cur = player.currentMediaItemIndex
                    if (cur >= 0 && cur < player.mediaItemCount - 1) {
                        player.removeMediaItems(cur + 1, player.mediaItemCount)
                    }
                    if (cur > 0) player.removeMediaItems(0, cur)
                    done += "✓ Đã dọn hàng chờ (giữ bài đang phát)"
                }
            }
        }
    }
    if (queued > 0) done += "＋ $queued bài vào hàng chờ"
    return done.joinToString("\n")
}
