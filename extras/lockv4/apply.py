#!/usr/bin/env python3
"""Màn khoá v4: tâm ảnh, mờ đều, đồng hồ kính khúc xạ, phụ đề cố định + 3 kiểu. Chạy SAU lockv3."""
import shutil, sys

D = "app/src/main/java/com/music/bitchord/lockscreen/"

def die(m):
    sys.exit("::error::lockv4: " + m)

def read(n):
    return open(D + n, encoding="utf-8").read()

def write(n, s):
    open(D + n, "w", encoding="utf-8").write(s)

def sub(s, old, new, count=1):
    if s.count(old) != count:
        die(f"can {count} cho khop, thay {s.count(old)}: {old.strip()[:60]!r}")
    return s.replace(old, new)

a = read("LockScreenActivity.kt")
if "LockSubtitle(" in a:
    sys.exit(0)

# 1) Phụ đề một dòng tách khỏi lời toàn màn hình
a = sub(a, "remember { LockOptions.load(context) }", "remember { LockOptions.load(context); LockSub.load(context) }")
full = "lyricsOn && !LockOptions.oneLine"
if a.count(full) < 3:
    die("khong thay dieu kien loi toan man hinh")
a = a.replace("!(" + full + ")", "!lyricsFull").replace(full, "lyricsFull")
on = '    var lyricsOn by remember { mutableStateOf(lyricsPrefs.getBoolean("on", false)) }\n'
a = sub(a, on, on + """    var subExpanded by remember { mutableStateOf(false) }
    val lyricsFull = lyricsOn && (!LockOptions.oneLine || subExpanded)
    BackHandler(enabled = subExpanded) { subExpanded = false }
""")
a = sub(a, "if (lyricsOn && song != null && controller != null) {", "if (lyricsFull && song != null && controller != null) {")
a = sub(a, 'onClose = { lyricsOn = false; lyricsPrefs.edit().putBoolean("on", false).apply() },',
        'onClose = { if (subExpanded) subExpanded = false else { lyricsOn = false; lyricsPrefs.edit().putBoolean("on", false).apply() } },')
a = sub(a, "visible = !lyricsOn && showCoverCard", "visible = !lyricsFull && showCoverCard")
a = sub(a, "lyricsOn = !lyricsOn\n", "lyricsOn = !lyricsOn\n                                subExpanded = false\n")
card = """            AnimatedVisibility(
                visible = playerShown,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(180)),
            ) {
                Column("""
a = sub(a, card, """            if (lyricsOn && !lyricsFull && !bare && song != null && controller != null) {
                LockSubtitle(
                    glass = glass,
                    videoId = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    album = song.albumName,
                    durationMs = player.durationMs,
                    active = active,
                    position = { controller.currentPosition },
                    onOpenFull = { subExpanded = true },
                )
            }

""" + card)

# 2) Đồng hồ kính
a = sub(a, "LockGlassClock(lockBackdrop) {", "LockGlassClock(lockBackdrop, listOf(clockStyle, time.hour, time.minute, time.toLocalDate(), is24h)) {")

# 3) Mờ đều, cùng màu ảnh bìa
i = a.find("                val tint = androidx.compose.ui.graphics.lerp(LockGlassTint.color")
j = a.find("            }.graphicsLayer {", i)
if i < 0 or j < 0:
    die("khong thay lop phu mau")
a = a[:i] + """                val tint = androidx.compose.ui.graphics.lerp(LockGlassTint.color.copy(alpha = 1f), Color.Black, 0.55f)
                drawRect(lockVeil(tint, topBlur, bottomBlur))
""" + a[j:]
a = sub(a, ".size(360, 360)", ".size(96, 96)", 3)
a = sub(a, ".blur(36.dp)", ".blur(72.dp)", 3)
a = sub(a, "0.52f * topBoost", "0.34f * topBoost")
a = sub(a, "0.24f * topBoost", "0.16f * topBoost")

# 4) Tâm ảnh và bìa động
a = sub(a, "Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.BiasAlignment(0f, CoverVerticalBias)) {",
        "Box(Modifier.fillMaxSize()) {")
a = sub(a, """                        modifier = Modifier
                            .fillMaxWidth(CoverWidthFrac)
                            .aspectRatio(aspect)""", """                        modifier = Modifier
                            .lockFocus()
                            .fillMaxWidth(CoverWidthFrac)
                            .aspectRatio(aspect)""")
a = sub(a, """                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = androidx.compose.ui.BiasAlignment(0f, CoverVerticalBias),
                    ) {""", """                    Box(Modifier.fillMaxSize()) {""")
a = sub(a, """                            modifier = Modifier
                                .fillMaxWidth(CoverWidthFrac)
                                .aspectRatio(clipBoxAspect),""", """                            modifier = Modifier
                                .lockFocus()
                                .fillMaxWidth(CoverWidthFrac)
                                .aspectRatio(clipBoxAspect),""")
a = sub(a, "val clipTop = (h - clipH) * (1f + CoverVerticalBias) / 2f", "val clipTop = lockFocusTop(h, clipH)")
# Bìa dọc phủ kín màn hình: nhấc lên 8% (mép dưới đã nằm dưới lớp mờ)
up = "Modifier.fillMaxSize().graphicsLayer { translationY = -size.height * 0.08f }"
a = sub(a, """                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {""", f"""                    contentScale = ContentScale.Crop,
                    modifier = {up},
                )
            }} else {{""")
a = sub(a, """                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }""", f"""                        modifier = {up},
                    )
                }}
            }}""")
a = sub(a, "private const val CoverFeatherTop = 0.20f", "private const val CoverFeatherTop = 0.18f")
a = sub(a, "private const val CoverFeatherBottom = 0.20f", "private const val CoverFeatherBottom = 0.30f")
a = sub(a, "\nprivate const val CoverVerticalBias = -0.15f\n", "\n")
i = a.find("/**\n * Where the cover sits up and down")
j = a.find("*/\n", i)
if i >= 0 and j >= 0:
    a = a[:i] + a[j + 3:]
if "CoverVerticalBias" in a:
    die("con sot CoverVerticalBias")
# Bớt hạt nhiễu để ảnh và lớp mờ mịn như mẫu
a = sub(a, "drawRect(grain, alpha = 0.55f)", "drawRect(grain, alpha = 0.10f)")
write("LockScreenActivity.kt", a)

v = read("LockV3.kt")
row = '    row("Lời một dòng (giữ đồng hồ và trình phát)", LockOptions.oneLine) { LockOptions.oneLine = it }\n'
write("LockV3.kt", sub(v, row, row + "    LockSubStylePicker()\n"))

for f in ("LockV4.kt", "LockLyrics.kt", "LockGlassClock.kt", "LockCardGlass.kt"):
    shutil.copy("extras/lockv4/" + f, D + f)
print("lockv4: ok")
