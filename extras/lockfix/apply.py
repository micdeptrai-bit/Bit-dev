#!/usr/bin/env python3
"""Sửa màn khoá: làm mờ mép theo màu ảnh, thẻ nhạc theo mẫu, đồng hồ kính, bỏ thanh vuốt thừa."""
import shutil, sys

D = "app/src/main/java/com/music/bitchord/lockscreen/"

def read(n):
    return open(D + n, encoding="utf-8").read()

def write(n, s):
    open(D + n, "w", encoding="utf-8").write(s)

def one(s, old, new):
    if s.count(old) != 1:
        sys.exit(f"::error::lockfix: can dung 1 cho khop: {old.strip()[:60]!r}")
    return s.replace(old, new)

a = read("LockScreenActivity.kt")
if "LockGlassClock(" in a:
    sys.exit(0)
shutil.copy("extras/lockfix/LockGlassClock.kt", D + "LockGlassClock.kt")

# The fade is drawn inside the recorded backdrop, so the glass sees it too.
a = one(a, ".layerBackdrop(lockBackdrop).graphicsLayer {", """.layerBackdrop(lockBackdrop).drawWithContent {
                drawContent()
                val tint = androidx.compose.ui.graphics.lerp(LockGlassTint.color.copy(alpha = 1f), Color.Black, 0.55f)
                drawRect(
                    Brush.verticalGradient(
                        0f to tint.copy(alpha = 0.85f * topBlur),
                        0.09f to tint.copy(alpha = 0.45f * topBlur),
                        0.20f to Color.Transparent,
                        0.48f to Color.Transparent,
                        0.58f to tint.copy(alpha = 0.55f * bottomBlur),
                        0.68f to tint.copy(alpha = 0.95f * bottomBlur),
                        1f to androidx.compose.ui.graphics.lerp(tint, Color.Black, 0.35f).copy(alpha = bottomBlur),
                    ),
                )
            }.graphicsLayer {""")
a = one(a, "        Box(Modifier.fillMaxSize().background(scrim))\n", "")
a = one(a, "LockClock(style = clockStyle, time = time, is24h = is24h, live = active)",
        "LockGlassClock(lockBackdrop) { LockClock(style = clockStyle, time = time, is24h = is24h, live = active) }")
# The system already draws a gesture bar: ours only shows while swiping.
a = one(a, "alpha = 0.50f + pull * 0.50f", "alpha = pull")
write("LockScreenActivity.kt", a)

t = read("LockTransport.kt")
start = t.index("        // A long title drifts sideways")
end = t.index("        VolumeBar()\n") + len("        VolumeBar()\n")
card = """        Text(
            text = title,
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.align(Alignment.CenterHorizontally).basicMarquee(),
        )
        Text(
            text = artist,
            color = Color.White.copy(alpha = 0.60f),
            fontSize = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime(shownPosition), color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, style = digits)
            ThinSlider(
                value = scrubbing ?: progress,
                onValueChange = { scrub = it },
                onValueChangeFinished = {
                    val target = scrub
                    scrub = null
                    if (target != null) onSeekFraction(target)
                },
                idleHeight = 6.dp,
                activeHeight = 11.dp,
                activeColor = Color.White.copy(alpha = 0.85f),
                inactiveColor = Color.White.copy(alpha = 0.30f),
                modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
            )
            Text(
                "-" + formatTime((durationMs - shownPosition).coerceAtLeast(0L)),
                color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, style = digits,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlButton(onClick = onPrevious, touch = 56.dp) {
                Icon(Icons.Rounded.FastRewind, contentDescription = null, tint = Color.White, modifier = Modifier.size(42.dp))
            }
            ControlButton(onClick = onPlayPause, touch = 68.dp) {
                Crossfade(targetState = isPlaying, animationSpec = tween(180), label = "playPause") { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(48.dp),
                    )
                }
            }
            ControlButton(onClick = onNext, touch = 56.dp) {
                Icon(Icons.Rounded.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(42.dp))
            }
            ControlButton(onClick = onToggleLyrics, touch = 48.dp) {
                Icon(
                    androidx.compose.material.icons.Icons.Rounded.FormatQuote,
                    contentDescription = "Lời bài hát",
                    tint = Color.White.copy(alpha = if (lyricsOn) 1f else 0.55f),
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        VolumeBar()
"""
t = t[:start] + card + t[end:]
t = t.replace("\nimport ", "\nimport androidx.compose.material.icons.rounded.FastForward\nimport androidx.compose.material.icons.rounded.FastRewind\nimport ", 1)
write("LockTransport.kt", t)

g = read("LockGlass.kt")
g = one(g, "surfaceTint = Color.Black.copy(alpha = 0.22f))",
        "surfaceTint = Color.Black.copy(alpha = 0.05f + 0.50f * LockGlassLevel.value), blurScale = 0.15f + 1.7f * LockGlassLevel.value)")
g = one(g, "    val source = glass.backdrop\n",
        "    val levelContext = androidx.compose.ui.platform.LocalContext.current\n    remember { LockGlassLevel.load(levelContext) }\n    val source = glass.backdrop\n")
write("LockGlass.kt", g)
shutil.copy("extras/lockfix/LockGlassLevel.kt", D + "LockGlassLevel.kt")

# The app's own Liquid Glass gains a blur strength; 1f leaves every other screen as it was.
L = "app/src/main/java/com/music/bitchord/ui/components/LiquidGlass.kt"
l = open(L, encoding="utf-8").read()
l = one(l, "    surfaceTint: Color? = null,\n): Modifier {\n    if (!isGlassSupported()) return this",
        "    surfaceTint: Color? = null,\n    blurScale: Float = 1f,\n): Modifier {\n    if (!isGlassSupported()) return this")
l = one(l, "val blurPx = with(density) { blurRadiusDp.dp.toPx() } * resolutionScale",
        "val blurPx = with(density) { blurRadiusDp.dp.toPx() } * resolutionScale * blurScale")
open(L, "w", encoding="utf-8").write(l)

k = read("LockPicker.kt")
row = "                SheetSwitch(stringResource(R.string.lock_show_clock), showClock, onShowClock)\n"
k = one(k, row, "                LockGlassSlider()\n" + row)
write("LockPicker.kt", k)
print("lockfix: ok")
