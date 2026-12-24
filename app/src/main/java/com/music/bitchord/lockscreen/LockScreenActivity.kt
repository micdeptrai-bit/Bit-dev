package com.music.bitchord.lockscreen

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.music.bitchord.R
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.rememberMediaController
import com.music.bitchord.playback.rememberPlayerState
import com.music.bitchord.ui.components.LocalAppBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.liquidGlass
import com.music.bitchord.ui.player.AndroidCanvasArtworkPlayer
import com.music.bitchord.ui.player.ThinSlider
import com.music.bitchord.ui.theme.ArtworkPalette
import com.music.bitchord.ui.theme.BitChordTheme
import com.music.bitchord.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.util.Locale

class LockScreenActivity : AppCompatActivity() {

    private val closeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        ContextCompat.registerReceiver(
            this,
            closeReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        setContent {
            BitChordTheme(darkTheme = true) {
                LockScreenPlayer(onUnlock = { unlock() }, onClose = { finish() })
            }
        }
    }

    override fun onStop() {
        super.onStop()
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        if (!locked && !isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(closeReceiver) }
        super.onDestroy()
    }

    private fun unlock() {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isKeyguardLocked) {
            finish()
            return
        }
        keyguard.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    finish()
                }
            },
        )
    }
}

private val UnlockThreshold = 120.dp

@Composable
private fun LockScreenPlayer(onUnlock: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val controller = rememberMediaController()
    val player = rememberPlayerState(controller)
    val song = player.song
    val currentOnUnlock by rememberUpdatedState(onUnlock)
    val currentOnClose by rememberUpdatedState(onClose)

    LaunchedEffect(controller) {
        val c = controller ?: return@LaunchedEffect
        if (!c.playWhenReady) currentOnClose()
    }

    val canvasEnabled by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val overCellular by AppSettings.canvasOverCellular.collectAsStateWithLifecycle()
    val metered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val disableSpotify by AppSettings.disableSpotifyCanvas.collectAsStateWithLifecycle()
    val canvasAllowed = canvasEnabled && (metered != true || overCellular)
    var canvas by remember(song?.title, song?.artist) { mutableStateOf<CanvasArtwork?>(null) }
    LaunchedEffect(song?.videoId, song?.albumName, canvasAllowed, disableSpotify) {
        val s = song
        canvas = if (s == null || !canvasAllowed) {
            null
        } else {
            CanvasRepository.cached(s) ?: CanvasRepository.canvasFor(s)
        }
    }

    var positionMs by remember { mutableStateOf(0L) }
    LaunchedEffect(controller, player.isPlaying, song?.videoId) {
        val c = controller ?: return@LaunchedEffect
        val playing = player.isPlaying
        while (true) {
            positionMs = c.currentPosition.coerceAtLeast(0L)
            if (!playing) break
            delay(500)
        }
    }

    val styleName by AppSettings.lockScreenClockStyle.collectAsStateWithLifecycle()
    val clockStyle = LockClockStyle.from(styleName)
    val is24h = remember { DateFormat.is24HourFormat(context) }
    val time = rememberClockTime(withSeconds = clockStyle.usesSeconds)
    var pickerOpen by remember { mutableStateOf(false) }
    val pickerOpenNow by rememberUpdatedState(pickerOpen)
    var hintTick by remember { mutableIntStateOf(0) }
    var hintVisible by remember { mutableStateOf(false) }
    LaunchedEffect(hintTick) {
        if (hintTick == 0) return@LaunchedEffect
        hintVisible = true
        delay(1_500)
        hintVisible = false
    }
    BackHandler(enabled = pickerOpen) { pickerOpen = false }
    val hintAlpha by animateFloatAsState(
        targetValue = if (hintVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (hintVisible) 160 else 260),
        label = "lockHint",
    )

    val showClockSetting by AppSettings.lockScreenShowClock.collectAsStateWithLifecycle()
    val showPlayerSetting by AppSettings.lockScreenShowPlayer.collectAsStateWithLifecycle()
    val fxName by AppSettings.lockScreenTrackFx.collectAsStateWithLifecycle()
    val fullCoverSetting by AppSettings.lockScreenFullCover.collectAsStateWithLifecycle()
    val trackFx = TrackFx.from(fxName)
    var bare by remember { mutableStateOf(false) }
    val clockShown = showClockSetting && !bare
    val playerShown = showPlayerSetting && !bare

    val fxProgress = remember { Animatable(1f) }
    var lastTrack by remember { mutableStateOf<Any?>(null) }
    var fxPreview by remember { mutableIntStateOf(0) }
    LaunchedEffect(song?.videoId) {
        val id: Any? = song?.videoId
        val before = lastTrack
        lastTrack = id
        if (before != null && id != null && before != id && trackFx != TrackFx.NONE) {
            fxProgress.snapTo(0f)
            fxProgress.animateTo(1f, tween(durationMillis = 560, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(fxPreview) {
        if (fxPreview > 0) {
            fxProgress.snapTo(0f)
            fxProgress.animateTo(1f, tween(durationMillis = 560, easing = FastOutSlowInEasing))
        }
    }

    val artworkUrl = song?.artworkAt(if (fullCoverSetting) 1600 else 1080)
    val canvasClip = canvas
    val palette = rememberArtworkPalette(imageUrl = artworkUrl, dark = true)
    val backdrop = rememberLayerBackdrop()
    val scrim = remember(palette.background, fullCoverSetting) {
        scrimBrush(
            baseColor = palette.background,
            bottomAlpha = if (fullCoverSetting) 0.78f else 0.96f,
        )
    }
    val grain = rememberGrainBrush()

    var torchOn by remember { mutableStateOf(false) }
    var isFavorite by remember(song?.videoId) { mutableStateOf(false) }

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val enter by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
        label = "lockEnter",
    )
    var dragPx by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val dragSpec: FiniteAnimationSpec<Float> = if (dragging) {
        snap()
    } else {
        spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)
    }
    val dragShown by animateFloatAsState(
        targetValue = if (dragging) dragPx else 0f,
        animationSpec = dragSpec,
        label = "unlockDrag",
    )

    CompositionLocalProvider(LocalAppBackdrop provides backdrop) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
                .pointerInput(Unit) {
                    val threshold = UnlockThreshold.toPx()
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragPx = 0f
                            dragging = true
                        },
                        onDragEnd = {
                            val pulled = dragPx
                            dragging = false
                            if (pulled < -threshold && !pickerOpenNow) currentOnUnlock()
                        },
                        onDragCancel = { dragging = false },
                    ) { _, dragAmount ->
                        dragPx = (dragPx + dragAmount).coerceIn(-threshold * 2.5f, 0f)
                    }
                },
        ) {
            // Recorded into layerBackdrop so LiquidGlass cards refract the actual artwork & Canvas.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    .graphicsLayer { applyTrackFx(trackFx, fxProgress.value) },
            ) {
                LockBackdrop(
                    url = artworkUrl,
                    bottomColor = palette.background,
                    fullBleed = fullCoverSetting,
                )
                if (canvasClip != null) {
                    AndroidCanvasArtworkPlayer(
                        canvas = canvasClip,
                        isPlaying = player.isPlaying,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(Modifier.fillMaxSize().background(scrim))
                Box(Modifier.fillMaxSize().drawBehind { drawRect(grain, alpha = 0.40f) })
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .graphicsLayer {
                        translationY = dragShown * 0.55f
                        alpha = (1f + dragShown / (UnlockThreshold.toPx() * 3f)).coerceIn(0.35f, 1f)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(
                    visible = clockShown,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(180)),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .padding(top = 24.dp)
                                .pointerInput(clockStyle) {
                                    detectTapGestures(
                                        onTap = {
                                            AppSettings.setLockScreenClockStyle(clockStyle.next().name)
                                            hintTick++
                                        },
                                        onLongPress = { pickerOpen = true },
                                    )
                                },
                        ) {
                            LockClock(style = clockStyle, time = time, is24h = is24h)
                        }
                        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) {
                            if (hintAlpha > 0.01f) {
                                Box(Modifier.graphicsLayer { alpha = hintAlpha }) {
                                    HintPill(text = stringResource(clockStyle.labelRes))
                                }
                            }
                        }
                    }
                }

                // Clear middle area over artwork; tap hides chrome, long-press opens picker.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { bare = !bare },
                                onLongPress = { pickerOpen = true },
                            )
                        },
                )

                AnimatedVisibility(
                    visible = playerShown,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(180)),
                ) {
                    Column(
                        modifier = Modifier.graphicsLayer {
                            alpha = enter
                            translationY = (1f - enter) * 40.dp.toPx()
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (song != null && controller != null) {
                            TransportCard(
                                palette = palette,
                                title = song.title,
                                artist = song.artist,
                                isExplicit = song.isExplicit == true,
                                isFavorite = isFavorite,
                                isPlaying = player.isPlaying,
                                positionMs = positionMs,
                                durationMs = player.durationMs,
                                onFavorite = { isFavorite = !isFavorite },
                                onPrevious = { controller.seekToPrevious() },
                                onPlayPause = {
                                    if (controller.isPlaying) controller.pause() else controller.play()
                                },
                                onNext = { controller.seekToNextMediaItem() },
                                onLyrics = { currentOnUnlock() },
                                onSeekFraction = { fraction ->
                                    val duration = controller.duration
                                    if (duration > 0L) {
                                        val target = (fraction * duration).toLong()
                                        positionMs = target
                                        controller.seekTo(target)
                                    }
                                },
                            )
                        }
                        BottomShortcuts(
                            palette = palette,
                            torchOn = torchOn,
                            onFlashlight = {
                                torchOn = toggleTorch(context, !torchOn)
                            },
                            onRightAction = { currentOnUnlock() },
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = pickerOpen,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(160)),
            ) {
                ClockStylePicker(
                    selected = clockStyle,
                    is24h = is24h,
                    onSelect = { AppSettings.setLockScreenClockStyle(it.name) },
                    showClock = showClockSetting,
                    onShowClock = { AppSettings.setLockScreenShowClock(it) },
                    showPlayer = showPlayerSetting,
                    onShowPlayer = { AppSettings.setLockScreenShowPlayer(it) },
                    fullCover = fullCoverSetting,
                    onFullCover = { AppSettings.setLockScreenFullCover(it) },
                    fx = trackFx,
                    onFx = {
                        AppSettings.setLockScreenTrackFx(it.name)
                        fxPreview++
                    },
                    onDismiss = { pickerOpen = false },
                )
            }
        }
    }
}

private fun toggleTorch(context: Context, enable: Boolean): Boolean {
    return runCatching {
        val cm = context.getSystemService(CameraManager::class.java) ?: return false
        val id = cm.cameraIdList.firstOrNull { camId ->
            cm.getCameraCharacteristics(camId)
                .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return false
        cm.setTorchMode(id, enable)
        enable
    }.getOrDefault(false)
}

// --- track change ------------------------------------------------------------

private enum class TrackFx(@StringRes val labelRes: Int) {
    NONE(R.string.lock_fx_none),
    FLIP(R.string.lock_fx_flip),
    FLIP_V(R.string.lock_fx_flip_v),
    SLIDE(R.string.lock_fx_slide),
    ZOOM(R.string.lock_fx_zoom),
    ;

    companion object {
        fun from(name: String?): TrackFx = TrackFx.entries.firstOrNull { it.name == name } ?: TrackFx.FLIP
    }
}

private fun GraphicsLayerScope.applyTrackFx(fx: TrackFx, p: Float) {
    if (fx == TrackFx.NONE || p >= 1f) return
    val rest = 1f - p
    when (fx) {
        TrackFx.FLIP -> {
            cameraDistance = 14f * density
            rotationY = -90f * rest
            alpha = smoothstep(p * 2.2f)
        }
        TrackFx.FLIP_V -> {
            cameraDistance = 14f * density
            rotationX = 90f * rest
            alpha = smoothstep(p * 2.2f)
        }
        TrackFx.SLIDE -> {
            translationX = size.width * 0.28f * rest
            alpha = smoothstep(p * 1.6f)
        }
        TrackFx.ZOOM -> {
            val grown = 0.84f + 0.16f * p
            scaleX = grown
            scaleY = grown
            alpha = smoothstep(p * 1.8f)
        }
        TrackFx.NONE -> Unit
    }
}

// --- backdrop ----------------------------------------------------------------

private fun smoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private fun scrimBrush(baseColor: Color, bottomAlpha: Float = 0.96f): Brush {
    val steps = 8
    val stops = ArrayList<Pair<Float, Color>>()
    for (i in 0..steps) {
        val t = i / steps.toFloat()
        stops += (t * 0.34f) to baseColor.copy(alpha = 0.42f * (1f - smoothstep(t)))
    }
    for (i in 1..steps) {
        val t = i / steps.toFloat()
        stops += (0.46f + t * 0.54f) to baseColor.copy(alpha = bottomAlpha * smoothstep(t))
    }
    return Brush.verticalGradient(*stops.toTypedArray())
}

@Composable
private fun rememberGrainBrush(): Brush = remember {
    val side = 96
    val rnd = java.util.Random(0x5EED)
    val pixels = IntArray(side * side) {
        val v = if (rnd.nextBoolean()) 255 else 0
        val a = rnd.nextInt(34)
        (a shl 24) or (v shl 16) or (v shl 8) or v
    }
    val bitmap = Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

@Composable
private fun LockBackdrop(url: String?, bottomColor: Color, fullBleed: Boolean) {
    val context = LocalContext.current
    val heightFraction = if (fullBleed) 1f else 0.74f
    Box(Modifier.fillMaxSize().background(bottomColor)) {
        AsyncImage(
            model = remember(url) {
                ImageRequest.Builder(context).data(url).crossfade(400).build()
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(heightFraction)
                .align(Alignment.TopCenter),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(if (fullBleed) 0.42f else 0.52f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.42f to bottomColor.copy(alpha = 0.78f),
                        0.72f to bottomColor.copy(alpha = 0.96f),
                        1f to bottomColor,
                    ),
                ),
        )
    }
}

// --- clock chrome -------------------------------------------------------------

@Composable
private fun HintPill(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.36f))
            .padding(horizontal = 14.dp, vertical = 5.dp),
    ) {
        Text(text = text, color = Color.White.copy(alpha = 0.92f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ClockStylePicker(
    selected: LockClockStyle,
    is24h: Boolean,
    onSelect: (LockClockStyle) -> Unit,
    showClock: Boolean,
    onShowClock: (Boolean) -> Unit,
    showPlayer: Boolean,
    onShowPlayer: (Boolean) -> Unit,
    fullCover: Boolean,
    onFullCover: (Boolean) -> Unit,
    fx: TrackFx,
    onFx: (TrackFx) -> Unit,
    onDismiss: () -> Unit,
) {
    val faces = remember { LockClockStyle.entries.toList() }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (selected.ordinal - 1).coerceAtLeast(0),
    )
    val previewTime = remember { LocalDateTime.of(2000, 1, 1, 10, 9, 36) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.45f to Color.Black.copy(alpha = 0.25f),
                    1f to Color.Black.copy(alpha = 0.86f),
                ),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.lock_clock_picker_title),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Text(
                text = stringResource(R.string.lock_clock_picker_hint),
                color = Color.White.copy(alpha = 0.66f),
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 2.dp, bottom = 14.dp),
            )
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(faces) { face ->
                    StyleTile(
                        style = face,
                        selected = face == selected,
                        time = previewTime,
                        is24h = is24h,
                        onClick = { onSelect(face) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            SheetSwitch(stringResource(R.string.lock_show_clock), showClock, onShowClock)
            SheetSwitch(stringResource(R.string.lock_show_player), showPlayer, onShowPlayer)
            SheetSwitch(stringResource(R.string.lock_full_cover), fullCover, onFullCover)
            Text(
                text = stringResource(R.string.lock_fx_title),
                color = Color.White.copy(alpha = 0.66f),
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 8.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(TrackFx.entries.toList()) { option ->
                    FxChip(fx = option, selected = option == fx, onClick = { onFx(option) })
                }
            }
        }
    }
}

@Composable
private fun StyleTile(
    style: LockClockStyle,
    selected: Boolean,
    time: LocalDateTime,
    is24h: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .width(112.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = 112.dp, height = 92.dp)
                .clip(shape)
                .background(Color.White.copy(alpha = if (selected) 0.18f else 0.10f))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.18f),
                    shape = shape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            LockClock(
                style = style,
                time = time,
                is24h = is24h,
                scale = style.previewScale,
                showDate = false,
                live = false,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(style.labelRes),
            color = Color.White.copy(alpha = if (selected) 1f else 0.7f),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SheetSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onChange(!checked) },
            )
            .padding(horizontal = 24.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun FxChip(fx: TrackFx, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(Color.White.copy(alpha = if (selected) 0.22f else 0.10f))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.18f),
                shape = shape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(
            text = stringResource(fx.labelRes),
            color = Color.White.copy(alpha = if (selected) 1f else 0.72f),
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

// --- liquid glass ---------------------------------------------------------------

@Composable
private fun GlassSurface(
    shape: CornerBasedShape,
    tint: Color,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val surfaceMod = if (isGlassSupported()) {
        modifier.liquidGlass(shape = shape, surfaceTint = tint.copy(alpha = 0.34f))
    } else {
        modifier
            .clip(shape)
            .background(tint.copy(alpha = 0.62f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
    }
    Column(modifier = surfaceMod.padding(contentPadding), content = content)
}

// --- transport -----------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransportCard(
    palette: ArtworkPalette,
    title: String,
    artist: String,
    isExplicit: Boolean,
    isFavorite: Boolean,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onFavorite: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onLyrics: () -> Unit,
    onSeekFraction: (Float) -> Unit,
) {
    val shape = RoundedCornerShape(32.dp)
    var scrub by remember { mutableStateOf<Float?>(null) }
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val scrubbing = scrub
    val shownPosition = if (scrubbing != null && durationMs > 0L) (scrubbing * durationMs).toLong() else positionMs
    val digits = TextStyle(fontFeatureSettings = "tnum")
    val barActive = lerp(Color.White.copy(alpha = 0.85f), palette.accent, 0.35f)
    val barInactive = lerp(Color.White, palette.onBackgroundVariant, 0.5f).copy(alpha = 0.28f)

    GlassSurface(
        shape = shape,
        tint = palette.elevated,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isExplicit) {
                Box(
                    modifier = Modifier
                        .padding(end = 7.dp)
                        .background(Color.White.copy(alpha = 0.58f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text("E", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                text = title,
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.basicMarquee(),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = artist,
            color = palette.onBackgroundVariant,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatTime(shownPosition),
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 12.sp,
                style = digits,
            )
            Spacer(Modifier.width(10.dp))
            ThinSlider(
                value = scrubbing ?: progress,
                onValueChange = { scrub = it },
                onValueChangeFinished = {
                    val target = scrub
                    scrub = null
                    if (target != null) onSeekFraction(target)
                },
                idleHeight = 6.dp,
                activeHeight = 10.dp,
                activeColor = barActive,
                inactiveColor = barInactive,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "-" + formatTime((durationMs - shownPosition).coerceAtLeast(0L)),
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 12.sp,
                style = digits,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlButton(onClick = onFavorite, touch = 48.dp) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = null,
                    tint = if (isFavorite) palette.accent else Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(26.dp),
                )
            }
            ControlButton(onClick = onPrevious, touch = 56.dp) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(38.dp),
                )
            }
            ControlButton(onClick = onPlayPause, touch = 64.dp) {
                Crossfade(targetState = isPlaying, animationSpec = tween(180), label = "playPause") { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(46.dp),
                    )
                }
            }
            ControlButton(onClick = onNext, touch = 56.dp) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(38.dp),
                )
            }
            ControlButton(onClick = onLyrics, touch = 48.dp) {
                Icon(
                    Icons.Rounded.ChatBubbleOutline,
                    contentDescription = null,
                    tint = palette.onBackgroundVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun BottomShortcuts(
    palette: ArtworkPalette,
    torchOn: Boolean,
    onFlashlight: () -> Unit,
    onRightAction: () -> Unit,
) {
    val iconColor = lerp(Color.White.copy(alpha = 0.72f), palette.accent, 0.25f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShortcutCircle(
            tint = if (torchOn) Color.White.copy(alpha = 0.28f) else palette.elevated,
            onClick = onFlashlight,
        ) {
            Icon(
                imageVector = if (torchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                contentDescription = null,
                tint = if (torchOn) Color.White else iconColor,
                modifier = Modifier.size(24.dp),
            )
        }
        ShortcutCircle(
            tint = palette.elevated,
            onClick = onRightAction,
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun ShortcutCircle(
    tint: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "shortcutPress",
    )
    Box(
        modifier = Modifier
            .size(54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isGlassSupported()) {
                    Modifier.liquidGlass(shape = CircleShape, surfaceTint = tint.copy(alpha = 0.26f))
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.50f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                },
            )
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun ControlButton(onClick: () -> Unit, touch: Dp, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.82f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "controlPress",
    )
    Box(
        modifier = Modifier
            .size(touch)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.ROOT, "%d:%02d", totalSeconds / 60L, totalSeconds % 60L)
}
