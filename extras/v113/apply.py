#!/usr/bin/env python3
"""Hiệu ứng Motion toàn app (trừ trình phát) và trợ lý Gemini. Chạy sau cùng."""
import pathlib, re, shutil, sys

HERE = pathlib.Path(__file__).parent
APP = pathlib.Path("app/src/main/java/com/music/bitchord")
UI = pathlib.Path("sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui")

def edit(path, old, new):
    s = path.read_text(encoding="utf8")
    if s.count(old) != 1:
        sys.exit(f"::error::v113 {path.name}: cần đúng 1 chỗ {old.strip()[:70]!r}, thấy {s.count(old)}")
    path.write_text(s.replace(old, new), encoding="utf8")

def add_import(path, *names):
    s = path.read_text(encoding="utf8")
    i = s.index("\nimport ") + 1
    path.write_text(s[:i] + "".join(f"import {n}\n" for n in names if f"import {n}\n" not in s) + s[i:], encoding="utf8")

(UI / "motion").mkdir(exist_ok=True)
shutil.copy(HERE / "Motion.kt", UI / "motion" / "Motion.kt")
(APP / "agent").mkdir(exist_ok=True)
shutil.copy(HERE / "AgentDialog.kt", APP / "agent" / "AgentDialog.kt")

st = APP / "data/settings/AppSettings.kt"
edit(st, "    val pcAutomix = MutableStateFlow(false)\n",
     "    val pcAutomix = MutableStateFlow(false)\n    val motionEnabled = MutableStateFlow(true)\n    val motionAurora = MutableStateFlow(false)\n")
edit(st, '        pcAutomix.value = prefs.getBoolean("pc_automix_enabled", false)\n',
     '        pcAutomix.value = prefs.getBoolean("pc_automix_enabled", false)\n        motionEnabled.value = prefs.getBoolean("motion_enabled", true)\n        motionAurora.value = prefs.getBoolean("motion_aurora", false)\n')
edit(st, "    fun setPcAutomix(value: Boolean) {",
     '''    fun setMotionEnabled(value: Boolean) {
        motionEnabled.value = value
        prefs.edit().putBoolean("motion_enabled", value).apply()
    }

    fun setMotionAurora(value: Boolean) {
        motionAurora.value = value
        prefs.edit().putBoolean("motion_aurora", value).apply()
    }

    fun setPcAutomix(value: Boolean) {''')

main = APP / "MainActivity.kt"
edit(main, "                CompositionLocalProvider(\n                    LocalOverscrollFactory provides iosOverscrollFactory,\n",
     """                val motion by AppSettings.motionEnabled.collectAsStateWithLifecycle()
                val pressIndication = androidx.compose.foundation.LocalIndication.current
                CompositionLocalProvider(
                    com.music.bitchord.ui.motion.LocalMotion provides motion,
                    com.music.bitchord.ui.motion.LocalAgentButton provides { height -> com.music.bitchord.agent.AgentButton(height) },
                    LocalPlainIndication provides pressIndication,
                    androidx.compose.foundation.LocalIndication provides
                        if (motion) com.music.bitchord.ui.motion.SpringIndication else pressIndication,
                    LocalOverscrollFactory provides iosOverscrollFactory,
""")
# trình phát: giữ nguyên, không hiệu ứng
s = main.read_text(encoding="utf8")
start = "        NowPlayingScreen(\n            song = displayedSong,"
if s.count(start) != 1:
    sys.exit("::error::v113: không thấy lời gọi trình phát")
i = s.index(start)
j = s.index("\n        )\n", i) + len("\n        )\n")
s = s[:i] + "        com.music.bitchord.ui.motion.MotionOff(LocalPlainIndication.current) {\n" + s[i:j] + "        }\n" + s[j:]
s += "\nprivate val LocalPlainIndication = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.foundation.Indication> { error(\"indication\") }\n"
main.write_text(s, encoding="utf8")

# chuyển trang kiểu lò xo, nền cực quang
edit(main, "                                fadeIn(tween(180)) togetherWith fadeOut(tween(180))\n                            }\n                        },\n                        modifier = Modifier\n                            .hazeSource(hazeState)\n",
     """                                if (AppSettings.motionEnabled.value) {
                                    (fadeIn(tween(220)) +
                                        androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(0.85f, 380f)) { it / 14 }) togetherWith
                                        fadeOut(tween(140))
                                } else {
                                    fadeIn(tween(180)) togetherWith fadeOut(tween(180))
                                }
                            }
                        },
                        modifier = Modifier
                            .motionAurora(AppSettings.motionAurora.collectAsStateWithLifecycle().value)
                            .hazeSource(hazeState)
""")
add_import(main, "com.music.bitchord.ui.motion.motionAurora")

home = UI / "screens/HomeScreen.kt"
s = home.read_text(encoding="utf8")
a = s.index("internal fun SectionHeader(")
b = s.index("modifier = Modifier.weight(1f, fill = false),", a)
if b - a > 2000:
    sys.exit("::error::v113: không thấy tiêu đề mục")
s = s[:b] + "modifier = Modifier.weight(1f, fill = false).motionShine()," + s[b + len("modifier = Modifier.weight(1f, fill = false),"):]
home.write_text(s, encoding="utf8")
s = home.read_text(encoding="utf8")
i = s.index("internal fun ShelfCard(")
k = s.index("        modifier = modifier\n            .longPressMenuClickable(", i)
s = s[:k] + s[k:].replace("        modifier = modifier\n", "        modifier = modifier\n            .motionAppear()\n            .motionTilt()\n", 1)
home.write_text(s, encoding="utf8")
add_import(home, "com.music.bitchord.ui.motion.motionShine", "com.music.bitchord.ui.motion.motionAppear", "com.music.bitchord.ui.motion.motionTilt")

common = UI / "components/Common.kt"
edit(common, "        onSwipeToQueue = onSwipeToQueue,\n        modifier = modifier,\n    ) {\n        SongRowContent(",
     "        onSwipeToQueue = onSwipeToQueue,\n        modifier = modifier.motionAppear(),\n    ) {\n        SongRowContent(")
add_import(common, "com.music.bitchord.ui.motion.motionAppear")

sheet = APP / "ui/screens/SettingsSheet.kt"
edit(sheet, "            val pcTitle = stringResource(R.string.pc_automix)\n", '''            row("Trợ lý AI", "ai", "gemini", "agent", "tro ly") {
                var agentOpen by remember { mutableStateOf(false) }
                SettingsRow(
                    icon = SfIcons.AutoAwesome,
                    title = "Trợ lý AI",
                    subtitle = "Trò chuyện và điều khiển nhạc bằng AI",
                    trailing = {},
                    onClick = { agentOpen = true },
                )
                if (agentOpen) com.music.bitchord.agent.AgentDialog(onDismiss = { agentOpen = false })
            }
            row("Hiệu ứng Motion", "motion", "animation", "hieu ung") {
                val on by AppSettings.motionEnabled.collectAsStateWithLifecycle()
                val aurora by AppSettings.motionAurora.collectAsStateWithLifecycle()
                SettingsRow(
                    icon = SfIcons.AutoAwesome,
                    title = "Hiệu ứng Motion",
                    subtitle = "Nút nảy, thẻ nghiêng, danh sách trượt vào",
                    trailing = { IosSwitch(checked = on, onCheckedChange = AppSettings::setMotionEnabled) },
                    onClick = { AppSettings.setMotionEnabled(!on) },
                )
                SettingsRow(
                    icon = SfIcons.Waves,
                    title = "Nền cực quang",
                    subtitle = "Đẹp hơn nhưng tốn pin hơn",
                    trailing = { IosSwitch(checked = aurora, onCheckedChange = AppSettings::setMotionAurora) },
                    onClick = { AppSettings.setMotionAurora(!aurora) },
                )
            }
            val pcTitle = stringResource(R.string.pc_automix)
''')
# Trang chủ: thay nút Replay cạnh logo bằng nút trợ lý AI (Replay vẫn còn trong Thư viện)
s = home.read_text(encoding="utf8")
# Thay cả khối if, gồm cả nút chọn giọng mà bước Replay năm chèn thêm vào trong.
mark = "if (replayYear != null) {"
if s.count(mark) != 1:
    sys.exit(f"::error::v113: không thấy khối nút Replay cạnh logo ({s.count(mark)})")
a = s.index(mark)
depth, b = 0, a + len(mark) - 1
while True:
    depth += {"{": 1, "}": -1}.get(s[b], 0)
    b += 1
    if depth == 0:
        break
if "ReplayYearButton(" not in s[a:b]:
    sys.exit("::error::v113: khối tìm được không phải nút Replay")
s = s[:a] + """com.music.bitchord.ui.motion.LocalAgentButton.current?.let { agent ->
                Spacer(Modifier.width(14.dp))
                agent(logoHeight * 0.68f)
            }""" + s[b:]
home.write_text(s, encoding="utf8")
print("v113: ok")

# Màn khoá: gộp hai viên nhỏ thành MỘT viên thuốc chia đôi, viền cực quang chung nhịp.
dock = APP / "lockscreen/LockV3.kt"
if dock.exists():
    s = dock.read_text(encoding="utf8")
    a = s.index("    Row(\n        Modifier.fillMaxWidth().padding(top = 14.dp),")
    b = s.index("/** Chạm để chạy")
    s = s[:a] + '''    val phase = com.music.bitchord.ui.motion.rememberAuroraPhase()
    val capsule = androidx.compose.foundation.shape.RoundedCornerShape(50)
    Box(Modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
        Box(
            Modifier.drawWithContent {
                drawContent()
                val shift = phase.value * size.width * 2f
                drawRoundRect(
                    androidx.compose.ui.graphics.Brush.linearGradient(
                        com.music.bitchord.ui.motion.AuroraColors,
                        androidx.compose.ui.geometry.Offset(shift, 0f),
                        androidx.compose.ui.geometry.Offset(shift + size.width, size.height),
                        androidx.compose.ui.graphics.TileMode.Repeated,
                    ),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
                )
            },
        ) {
            GlassSurface(glass = glass, shape = capsule, tint = 0.10f, showCover = false, modifier = Modifier.size(145.dp, 40.dp)) {
                Row(Modifier.size(145.dp, 40.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    DockButton(glass, LockOptions.left, torchOn, ::run) { LockOptions.left = it; LockOptions.save(c) }
                    Box(Modifier.size(1.dp, 22.dp).background(Color.White.copy(alpha = 0.35f)))
                    DockButton(glass, LockOptions.right, torchOn, ::run) { LockOptions.right = it; LockOptions.save(c) }
                }
            }
        }
    }
}

''' + s[b:]
    # bỏ lớp kính riêng của từng nửa
    head = re.search(r"^        GlassSurface\(glass = glass, shape = [^\n]*Modifier\.size\(72\.dp, 40\.dp\)\) \{\n", s, re.M)
    if not head:
        sys.exit("::error::v113: không thấy nút dưới màn khoá")
    end = s.index("\n        }\n", head.end())
    inner = "".join(l[4:] + "\n" for l in s[head.end():end].split("\n"))
    s = s[:head.start()] + inner + s[end + len("\n        }\n"):]
    dock.write_text(s, encoding="utf8")
    add_import(dock, "androidx.compose.ui.draw.drawWithContent")
    print("v113 dock: ok")

# Màn khoá: kính bớt đục, thẻ và nút cùng theo thanh chỉnh "trong suốt ↔ đậm".
card = APP / "lockscreen/LockCardGlass.kt"
level = APP / "lockscreen/LockGlassLevel.kt"
if card.exists() and level.exists():
    edit(card, "liquidGlass(shape, surfaceTint = Color.Black.copy(alpha = 0.14f))",
         "liquidGlass(shape, surfaceTint = Color.Black.copy(alpha = 0.02f + 0.20f * LockGlassLevel.value), blurScale = 0.10f + 1.20f * LockGlassLevel.value)")
    s = level.read_text(encoding="utf8")
    if s.count("0.55f") != 2:
        sys.exit("::error::v113: không thấy mức kính mặc định")
    level.write_text(s.replace("0.55f", "0.20f"), encoding="utf8")
    print("v113 kính: ok")

# Màn khoá: hiệu ứng chuyển bài mới "Đĩa than": bìa mới xoáy vào trong một vòng tròn rồi nở kín.
act = APP / "lockscreen/LockScreenActivity.kt"
if act.exists():
    s = act.read_text(encoding="utf8")
    s, n1 = re.subn(r"^([ \t]*)ZOOM\(R\.string\.lock_fx_zoom\),\n", lambda m: m[0] + m[1] + "VINYL(R.string.lock_fx_vinyl),\n", s, flags=re.M)
    s, n2 = re.subn(r"^([ \t]*)TrackFx\.NONE -> Unit\n", lambda m: (
        m[1] + "TrackFx.VINYL -> {\n"
        + m[1] + "    val open = smoothstep((p - 0.35f) / 0.65f)\n"
        + m[1] + "    val grow = smoothstep(p * 1.6f)\n"
        + m[1] + "    rotationZ = -220f * rest * rest\n"
        + m[1] + "    scaleX = 0.55f + 0.45f * grow\n"
        + m[1] + "    scaleY = scaleX\n"
        + m[1] + "    alpha = smoothstep(p * 3f)\n"
        + m[1] + "    clip = true\n"
        + m[1] + "    shape = androidx.compose.foundation.shape.GenericShape { area, _ ->\n"
        + m[1] + "        val disc = minOf(area.width, area.height) * 0.48f\n"
        + m[1] + "        val full = kotlin.math.hypot(area.width, area.height) * 0.52f\n"
        + m[1] + "        val r = disc + (full - disc) * open\n"
        + m[1] + "        addOval(androidx.compose.ui.geometry.Rect(area.width / 2f - r, area.height / 2f - r, area.width / 2f + r, area.height / 2f + r))\n"
        + m[1] + "    }\n"
        + m[1] + "}\n" + m[0]), s, flags=re.M)
    if n1 != 1 or n2 != 1:
        sys.exit(f"::error::v113: không chèn được hiệu ứng đĩa than ({n1}, {n2})")
    s = s.replace("tween(durationMillis = 560, easing = FastOutSlowInEasing)",
                  "tween(durationMillis = if (trackFx == TrackFx.VINYL) 1100 else 560, easing = FastOutSlowInEasing)")
    act.write_text(s, encoding="utf8")
    for f in ("values/strings.xml", "values-vi/strings.xml"):
        x = pathlib.Path("app/src/main/res") / f
        t = x.read_text(encoding="utf8")
        if 'name="lock_fx_vinyl"' not in t:
            x.write_text(t.replace("</resources>", '    <string name="lock_fx_vinyl">Đĩa than</string>\n</resources>'), encoding="utf8")
    print("v113 đĩa than: ok")

# Thanh nhạc màn khoá: thay vệt sáng bằng sóng cực quang khi chuyển bài và 10 giây cuối.
plus = APP / "lockscreen/LockPlus.kt"
if plus.exists():
    s = plus.read_text(encoding="utf8")
    mark = "/** Light sweep over the seek bar"
    if s.count(mark) != 1:
        sys.exit("::error::v113: không thấy hiệu ứng thanh nhạc cũ")
    s = s[:s.index(mark)] + '''/** Sóng cực quang bùng ra từ đầu thanh khi đổi bài, lặp lại trong 10 giây cuối. */
internal fun Modifier.lockMixSweep(title: String, positionMs: Long, durationMs: Long): Modifier = composed {
    val burst = remember { Animatable(1f) }
    val nearEnd = durationMs > 0L && durationMs - positionMs in 1L..10_000L
    LaunchedEffect(title, nearEnd) {
        do {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(1800, easing = LinearEasing))
        } while (nearEnd)
    }
    drawWithContent {
        drawContent()
        val v = burst.value
        if (v < 1f) {
            // thanh tua nằm giữa hai mốc thời gian
            val left = size.width * 0.16f
            val width = size.width - left * 2f
            val mid = size.height / 2f
            val head = left + width * (1f - (1f - v) * (1f - v))
            val fade = if (v < 0.7f) 1f else (1f - v) / 0.3f
            val colors = com.music.bitchord.ui.motion.AuroraColors
            val brush = Brush.horizontalGradient(colors, startX = left, endX = left + width)
            for (wave in 0..2) {
                val path = androidx.compose.ui.graphics.Path()
                var x = left
                path.moveTo(x, mid)
                while (x < head) {
                    x = minOf(x + 6f, head)
                    // cao nhất ngay sau đầu sóng, hai đầu áp sát thanh
                    val tail = ((head - x) / (width * 0.45f)).coerceIn(0f, 1f)
                    val swell = kotlin.math.sin(tail * Math.PI.toFloat())
                    val y = mid + kotlin.math.sin(x / (9.dp.toPx() + wave * 5.dp.toPx()) - v * 22f + wave * 2f) *
                        swell * (11 - wave * 3).dp.toPx()
                    path.lineTo(x, y)
                }
                drawPath(path, brush, alpha = fade * (1f - wave * 0.25f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
            val centre = Offset(head, mid)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f * fade), Color.Transparent), centre, 14.dp.toPx()), 14.dp.toPx(), centre)
            for (spark in 0..5) {
                val angle = spark * 1.047f + v * 6f
                val reach = (8f + 14f * ((v * 3f + spark * 0.17f) % 1f)).dp.toPx()
                drawCircle(
                    colors[spark % 4], 1.6f.dp.toPx(),
                    Offset(head + kotlin.math.cos(angle) * reach, mid + kotlin.math.sin(angle) * reach), alpha = fade,
                )
            }
        }
    }
}
'''
    plus.write_text(s, encoding="utf8")
    print("v113 sóng thanh nhạc: ok")
