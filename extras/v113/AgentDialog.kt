package com.music.bitchord.agent

import com.music.bitchord.ui.motion.AuroraColors
import com.music.bitchord.ui.motion.rememberAuroraPhase
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.playback.MusicLink
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.Dp
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.SleepTimer
import com.music.bitchord.playback.rememberMediaController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

private data class Line(val mine: Boolean, val text: String, val error: Boolean = false, val albums: List<BrowseItem> = emptyList())

/** Giữ hội thoại khi đóng màn hình, mất khi tắt app. */
private val chat = mutableStateListOf<Line>()

/** Sống cùng app: đóng màn trợ lý giữa chừng thì yêu cầu vẫn chạy tiếp. */
private val agentScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
private var agentBusy by mutableStateOf(false)
private var latestController: MediaController? = null

/** Nút mở trợ lý: quả cầu cực quang xoay. */
@Composable
fun AgentButton(height: Dp) {
    var open by remember { mutableStateOf(false) }
    Box(
        Modifier.size(height).clip(CircleShape).clickable { open = true },
        contentAlignment = Alignment.Center,
    ) {
        AuroraOrb(height * 0.62f, fast = false)
    }
    if (open) AgentDialog(onDismiss = { open = false })
}

private val Aurora = AuroraColors

/** Góc xoay lấy từ nhịp cực quang chung; turns là số vòng nguyên mỗi chu kỳ. */
@Composable
private fun auroraAngle(turns: Int): State<Float> {
    val phase = rememberAuroraPhase()
    val count by rememberUpdatedState(turns)
    return remember(phase) { derivedStateOf { phase.value * 360f * count % 360f } }
}

@Composable
private fun AuroraOrb(size: Dp, fast: Boolean) {
    val angle by auroraAngle(if (fast) 12 else 3)
    Canvas(Modifier.size(size)) {
        rotate(angle) {
            drawCircle(Brush.sweepGradient(Aurora))
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.85f), Color.Transparent), radius = this.size.minDimension * 0.42f))
        }
    }
}

@Composable
private fun TypingDots() {
    val wave = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(10.dp)) {
        repeat(3) { i ->
            val up by wave.animateFloat(
                0f, 1f,
                infiniteRepeatable(tween(420), RepeatMode.Reverse, initialStartOffset = StartOffset(i * 140)),
                label = "dot",
            )
            Box(Modifier.offset(y = (-6 * up).dp).size(8.dp).clip(CircleShape).background(Aurora[i + 1]))
        }
    }
}

private fun openAlbum(item: BrowseItem) {
    // Đi qua đúng đường mở liên kết sẵn có của app.
    MusicLink.consume(Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/browse/${item.browseId}")))
}

/** Trợ lý AI dạng pop-up cỡ vừa. */
@Composable
fun AgentDialog(onDismiss: () -> Unit) {
    val controller = rememberMediaController()
    val lines = chat
    SideEffect { latestController = controller }
    DisposableEffect(Unit) { onDispose { latestController = null } }
    // Cấu hình riêng của trợ lý, không dùng chung với dịch lời.
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("agent_ai", Context.MODE_PRIVATE) }
    var urlInput by remember { mutableStateOf(prefs.getString("url", "").orEmpty()) }
    var keyInput by remember { mutableStateOf(prefs.getString("key", "").orEmpty()) }
    var modelInput by remember { mutableStateOf(prefs.getString("model", "").orEmpty()) }
    var setup by remember { mutableStateOf(keyInput.isBlank()) }
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) list.animateScrollToItem(lines.lastIndex) }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || agentBusy) return
        val url = prefs.getString("url", "").orEmpty()
        val key = prefs.getString("key", "").orEmpty()
        val model = prefs.getString("model", "").orEmpty()
        lines += Line(true, text)
        input = ""
        if (key.isEmpty()) {
            lines += Line(false, "Chưa có API key cho trợ lý. Bấm “API key” ở trên để nhập.", error = true)
            return
        }
        agentBusy = true
        val playing = controller?.currentMediaItem?.mediaMetadata?.let { "${it.title ?: ""} - ${it.artist ?: ""}" }.orEmpty()
        // Bỏ dòng báo lỗi, và hội thoại gửi đi phải mở đầu bằng người dùng.
        val history = lines.filterNot { it.error }.takeLast(10).dropWhile { !it.mine }
        agentScope.launch {
            val answer = runCatching { withContext(Dispatchers.IO) { ask(url, key, model, history, playing) } }
            agentBusy = false
            answer.onSuccess { json ->
                val actions = json.optJSONArray("actions")
                val albums = findAlbums(actions)
                val done = perform(actions, latestController)
                lines += Line(false, listOf(json.optString("reply"), done).filter { it.isNotBlank() }.joinToString("\n"), albums = albums)
                // "Mở album X": mở luôn kết quả đầu tiên.
                val wantsOpen = (0 until (actions?.length() ?: 0)).any { actions?.optJSONObject(it)?.optString("type") == "open_album" }
                if (wantsOpen && latestController != null) albums.firstOrNull()?.let { openAlbum(it); onDismiss() }
            }.onFailure {
                lines += Line(false, "Không gọi được AI: ${it.message}", error = true)
            }
        }
    }

    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(14.dp), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss))
            AnimatedVisibility(
                visibleState = shown,
                enter = scaleIn(spring(dampingRatio = 0.7f, stiffness = 300f), 0.6f, TransformOrigin(0.5f, 1f)) +
                    slideInVertically(spring(dampingRatio = 0.75f, stiffness = 300f)) { it / 3 } + fadeIn(),
            ) {
                val angle by auroraAngle(2)
                Surface(
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(0.66f).drawWithContent {
                        drawContent()
                        // Viền cực quang chạy quanh khung.
                        val shift = angle / 360f * size.width * 2
                        drawRoundRect(
                            Brush.linearGradient(Aurora, Offset(shift, 0f), Offset(shift + size.width, size.height), TileMode.Mirror),
                            cornerRadius = CornerRadius(30.dp.toPx()),
                            style = Stroke(2.dp.toPx()),
                        )
                    }.clickable(remember { MutableInteractionSource() }, null) {},
                    shape = RoundedCornerShape(30.dp),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AuroraOrb(30.dp, fast = agentBusy)
                            Spacer(Modifier.width(10.dp))
                            Text("Trợ lý AI", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            TextButton(onClick = { setup = !setup }) { Text("API key") }
                            TextButton(onClick = onDismiss) { Text("Đóng") }
                        }
                if (setup) Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Địa chỉ API (để trống = Gemini)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("API key của trợ lý") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = modelInput,
                        onValueChange = { modelInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Mã model (Gemini có thể để trống)") },
                        singleLine = true,
                    )
                    TextButton(
                        onClick = {
                            prefs.edit().putString("url", urlInput.trim()).putString("key", keyInput.trim())
                                .putString("model", modelInput.trim()).apply()
                            setup = false
                        },
                        enabled = keyInput.isNotBlank(),
                    ) { Text("Lưu") }
                }
                else LazyColumn(
                    state = list,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (lines.isEmpty()) item {
                        Column {
                            listOf("Gợi ý vài album buồn", "Mở album 1989 của Taylor Swift", "Phát nhạc chill", "Hẹn giờ tắt 30 phút").forEach { hint ->
                                SuggestionChip(onClick = { input = hint; send() }, label = { Text(hint) })
                            }
                        }
                    }
                    items(lines) { line ->
                        Column(Modifier.fillMaxWidth().animateItem(), horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start) {
                            Text(
                                line.text,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.clip(RoundedCornerShape(18.dp))
                                    .background(if (line.mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            )
                            if (line.albums.isNotEmpty()) LazyRow(
                                Modifier.padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(line.albums) { album ->
                                    Column(Modifier.width(112.dp).clickable { openAlbum(album); onDismiss() }) {
                                        AsyncImage(album.thumbnailUrl, album.title, Modifier.size(112.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                                        Text(album.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                    if (agentBusy) item { TypingDots() }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        placeholder = { Text("Nhắn trợ lý…") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                        maxLines = 3,
                    )
                    TextButton(onClick = { send() }, enabled = !agentBusy) { Text("Gửi") }
                }
                    }
                }
            }
        }
    }
}

private suspend fun findAlbums(actions: JSONArray?): List<BrowseItem> {
    if (actions == null) return emptyList()
    val found = mutableListOf<BrowseItem>()
    for (i in 0 until minOf(actions.length(), 8)) {
        val action = actions.optJSONObject(i) ?: continue
        val type = action.optString("type")
        val query = action.optString("query").trim()
        if ((type != "albums" && type != "open_album") || query.isEmpty()) continue
        val hits = YtMusicRepository.search(query, SearchFilter.ALBUMS).getOrNull()
            ?.filterIsInstance<SearchResult.Browse>()?.map { it.item }.orEmpty()
        found += hits.take(if (type == "albums") 4 else 1)
    }
    return found.distinctBy { it.browseId }.take(12)
}

private const val RULES = """Bạn là trợ lý trong app nghe nhạc BitChord. Trả lời ngắn gọn bằng ngôn ngữ của người dùng.
Chỉ trả về JSON: {"reply": "...", "actions": [...]}. Các action hợp lệ:
{"type":"play","query":"tên bài ca sĩ"} phát ngay; {"type":"queue","query":"..."} thêm vào hàng chờ (tối đa 20);
{"type":"pause"} {"type":"resume"} {"type":"next"} {"type":"previous"};
{"type":"sleep","minutes":30} (0 là hủy);
{"type":"set","name":"automix|pc_automix|motion|aurora","on":true};
{"type":"albums","query":"tên album hoặc chủ đề"} hiện danh sách album để chọn (khi người dùng nhờ gợi ý, hỏi về album; dùng nhiều lần nếu gợi ý nhiều album cụ thể);
{"type":"open_album","query":"tên album ca sĩ"} mở luôn một album.
Muốn làm playlist thì dùng một play rồi nhiều queue. Không tự bịa action khác; việc không làm được thì nói thẳng."""

private fun ask(url: String, key: String, savedModel: String, history: List<Line>, playing: String): JSONObject {
    val system = "$RULES\nĐang phát: $playing"
    val text = if (url.isBlank()) askGemini(key, savedModel, system, history) else askOpenAi(url, key, savedModel, system, history)
    val clean = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    return runCatching { JSONObject(clean) }.getOrElse { JSONObject().put("reply", clean) }
}

private const val FALLBACK = "gemini-flash-lite-latest"

private fun askGemini(key: String, savedModel: String, system: String, history: List<Line>): String {
    // Người dùng hay gõ tên hiển thị ("Gemini 3.5 Flash"): đổi sang dạng mã model.
    val model = savedModel.removePrefix("models/").lowercase().replace(' ', '-').ifEmpty { "gemini-flash-latest" }
    val contents = JSONArray()
    history.forEach {
        contents.put(
            JSONObject().put("role", if (it.mine) "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", it.text))),
        )
    }
    val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
    val body = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        .put("contents", contents)
        .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
    // Model chính chậm hoặc quá tải thì chuyển sang bản nhẹ.
    val raw = try {
        send(endpoint, "x-goog-api-key", key, key, model, body)
    } catch (e: Exception) {
        val busyModel = e is SocketTimeoutException || e.message?.contains("quá tải") == true
        if (!busyModel || model == FALLBACK) throw e
        send(endpoint.replace("/$model:", "/$FALLBACK:"), "x-goog-api-key", key, key, FALLBACK, body)
    }
    val parts = JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
    return (0 until parts.length()).map { parts.getJSONObject(it) }
        .filterNot { it.optBoolean("thought") }.joinToString("") { it.optString("text") }
}

/** API kiểu OpenAI (/chat/completions): OpenAI, OpenRouter, Groq, ... */
private fun askOpenAi(url: String, key: String, model: String, system: String, history: List<Line>): String {
    require(url.startsWith("https://")) { "địa chỉ API phải bắt đầu bằng https://" }
    require(model.isNotEmpty()) { "cần nhập mã model" }
    val base = url.trimEnd('/')
    val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system))
    history.forEach {
        messages.put(JSONObject().put("role", if (it.mine) "user" else "assistant").put("content", it.text))
    }
    val raw = send(endpoint, "Authorization", "Bearer $key", key, model, JSONObject().put("model", model).put("messages", messages))
    return JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
}

/** Gửi yêu cầu; máy chủ quá tải (503) thì tự thử lại hai lần. */
private fun send(endpoint: String, header: String, value: String, key: String, model: String, body: JSONObject): String {
    var result = post(endpoint, header, value, body)
    for (wait in longArrayOf(2_000, 5_000)) {
        if (result.first != 503) break
        Thread.sleep(wait)
        result = post(endpoint, header, value, body)
    }
    val (code, raw) = result
    if (code in 200..299) return raw
    val detail = runCatching { JSONObject(raw).getJSONObject("error").getString("message") }.getOrDefault("")
    error(
        when (code) {
            429 -> "hết lượt, thử lại sau"
            503 -> "model $model đang quá tải, thử lại sau hoặc đổi model"
            else -> "lỗi HTTP $code (model $model) ${detail.replace(key, "***").take(200)}"
        },
    )
}

private fun post(endpoint: String, header: String, value: String, body: JSONObject): Pair<Int, String> {
    val connection = URL(endpoint).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty(header, value)
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        return code to stream?.bufferedReader()?.use { it.readText() }.orEmpty()
    } finally {
        connection.disconnect()
    }
}

/** Chạy các việc Gemini yêu cầu; trả về dòng ghi lại việc đã làm. */
private fun perform(actions: JSONArray?, controller: MediaController?): String {
    if (actions == null) return ""
    val done = mutableListOf<String>()
    var queued = 0
    for (i in 0 until minOf(actions.length(), 21)) {
        val action = actions.optJSONObject(i) ?: continue
        val type = action.optString("type")
        val query = action.optString("query").trim()
        if (type == "set") {
            val on = action.optBoolean("on")
            when (action.optString("name")) {
                "automix" -> { AppSettings.setPcAutomix(false); AppSettings.setSmartFadeEnabled(on) }
                "pc_automix" -> { AppSettings.setPcAutomix(on); AppSettings.setSmartFadeEnabled(on) }
                "motion" -> AppSettings.setMotionEnabled(on)
                "aurora" -> AppSettings.setMotionAurora(on)
                else -> continue
            }
            done += "✓ ${action.optString("name")}: ${if (on) "bật" else "tắt"}"
            continue
        }
        if (type == "sleep") {
            val minutes = action.optInt("minutes")
            if (minutes > 0) SleepTimer.start(minutes) else SleepTimer.cancel()
            done += if (minutes > 0) "✓ Hẹn giờ tắt $minutes phút" else "✓ Hủy hẹn giờ"
            continue
        }
        if (type == "albums" || type == "open_album") continue
        val player = controller ?: return "Chưa nối được trình phát, thử lại."
        // Service tự tìm bài theo searchQuery, giống lệnh giọng nói trên Android Auto.
        val item = MediaItem.Builder()
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery(query).build())
            .build()
        when (type) {
            "play" -> if (query.isNotEmpty()) { player.setMediaItem(item); player.prepare(); player.play(); done += "▶ $query" }
            "queue" -> if (query.isNotEmpty()) { player.addMediaItem(item); queued++ }
            "pause" -> player.pause()
            "resume" -> player.play()
            "next" -> player.seekToNext()
            "previous" -> player.seekToPrevious()
        }
    }
    if (queued > 0) done += "＋ $queued bài vào hàng chờ"
    return done.joinToString("\n")
}
