#!/usr/bin/env python3
"""BitChord 1.12: đệm cả bài, thư viện, chip Home, bìa ngang/tablet, mũ Noel,
dòng nhạc không lời, Discord, addon, Automix kiểu PC (công tắc riêng). Chạy SAU các bước lockscreen."""
import pathlib, subprocess, sys
patch = pathlib.Path(__file__).with_name("v112.patch").resolve()
if subprocess.run(["git", "apply", "--whitespace=nowarn", str(patch)]).returncode:
    sys.exit("::error::Patch 1.12 không áp được, cây mã nguồn đã đổi. Gửi log để chỉnh.")

# Bản dịch của tính năng không lấy vào (không có trong values gốc) làm lint chặn build: bỏ đi.
import re
res = pathlib.Path("app/src/main/res")
entry = re.compile(r'[ \t]*<(string|plurals|string-array)\s+name="([^"]+)"[^>]*?(?:/>|>.*?</\1>)[ \t]*\n?', re.S)
base = {m[2] for f in res.glob("values/*.xml") for m in entry.finditer(f.read_text(encoding="utf8"))}
removed = 0
for f in res.glob("values-*/*.xml"):
    old = f.read_text(encoding="utf8")
    new = entry.sub(lambda m: m[0] if m[2] in base else "", old)
    if new != old:
        removed += len(entry.findall(old)) - len(entry.findall(new))
        f.write_text(new, encoding="utf8")
print(f"Bỏ {removed} bản dịch thừa.")

# Canvas dọc ở màn khoá: phủ kín màn hình, không nhấc lên, không mờ đậm phần dưới; chỉ mờ nhẹ.
lock = pathlib.Path("app/src/main/java/com/music/bitchord/lockscreen/LockScreenActivity.kt")
code = lock.read_text(encoding="utf8")
def swap(old, new):
    global code
    if code.count(old) != 1:
        sys.exit(f"::error::canvas full: cần đúng 1 chỗ {old.strip()[:60]!r}, thấy {code.count(old)}")
    code = code.replace(old, new)
swap("drawRect(lockVeil(tint, topBlur, bottomBlur))",
     """if (canvasClip != null && !canvasBoxed) drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.12f))
                else drawRect(lockVeil(tint, topBlur, bottomBlur))""")
swap("modifier = Modifier.fillMaxSize().graphicsLayer { translationY = -size.height * 0.08f },\n                    )",
     "modifier = Modifier.fillMaxSize().blur(3.dp),\n                    )")
swap("if (tallCover || (canvasClip != null && !canvasBoxed)) {",
     "if (tallCover && (canvasClip == null || canvasBoxed)) {")
lock.write_text(code, encoding="utf8")
print("canvas full: ok")

# Màn khoá: kính gốc của app, ảnh tĩnh bớt mờ dưới, 2 nút viên thuốc ở giữa, lời sáng dần.
LK = pathlib.Path("app/src/main/java/com/music/bitchord/lockscreen")
def edit(name, old, new):
    f = LK / name
    s = f.read_text(encoding="utf8")
    if s.count(old) != 1:
        sys.exit(f"::error::{name}: cần đúng 1 chỗ {old.strip()[:60]!r}, thấy {s.count(old)}")
    f.write_text(s.replace(old, new), encoding="utf8")

(LK / "LockCardGlass.kt").write_text('''package com.music.bitchord.lockscreen

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.liquidGlass

/** Thẻ và nút ở màn khoá dùng đúng Liquid Glass của app (lấy LocalAppBackdrop). */
// Bước lockplus chạy sau tìm 3 mốc cũ dưới đây; giữ trong chú thích để nó không dừng build.
// saturation = 1.5f
// blur((1f + 10f * level)
// alpha = 0.04f + 0.32f * level
@Composable
internal fun Modifier.lockLiquid(@Suppress("UNUSED_PARAMETER") backdrop: LayerBackdrop, shape: CornerBasedShape): Modifier =
    liquidGlass(shape, surfaceTint = Color.Black.copy(alpha = 0.14f))
''', encoding="utf8")

# Mảng kính giả của các kiểu đồng hồ: nền trong + viền kính gốc của app.
glass = LK / "LockGlass.kt"
s = glass.read_text(encoding="utf8")
i = s.index("internal fun Modifier.glassPane(")
j = s.index("/** A round liquid-glass button face", i)
j = s.rfind("\n", 0, j) + 1
s = s[:i] + '''internal fun Modifier.glassPane(shape: Shape, strength: Float = 1f): Modifier = this
    .clip(shape)
    .background(Color.White.copy(alpha = 0.14f * strength))
    .composed {
        if (shape is androidx.compose.foundation.shape.CornerBasedShape) {
            with(com.music.bitchord.ui.components.LiquidRim) { rim(shape) }
        } else Modifier
    }

''' + s[j:]
s = s.replace("with(com.music.bitchord.ui.components.LiquidRim) { rim(shape) }",
              "Modifier.then(Modifier.liquidGlassRim(shape))")
s = s.replace("import androidx.compose.ui.Modifier\n",
              "import androidx.compose.ui.Modifier\nimport androidx.compose.ui.composed\nimport com.music.bitchord.ui.components.liquidGlassRim\n")
glass.write_text(s, encoding="utf8")

A = "LockScreenActivity.kt"
edit(A, "else drawRect(lockVeil(tint, topBlur, bottomBlur))", "else drawRect(lockVeil(tint, topBlur, bottomBlur * 0.35f))")
edit(A, "bottom = { bottomBlur },\n                    onAspect", "bottom = { bottomBlur * 0.35f },\n                    onAspect")
edit(A, "LockEdgeBlur(url = artworkUrl, top = { topBlur }, bottom = { bottomBlur })",
        "LockEdgeBlur(url = artworkUrl, top = { topBlur }, bottom = { bottomBlur * 0.35f })")

D = "LockV3.kt"
edit(D, "Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 18.dp),\n        horizontalArrangement = Arrangement.SpaceBetween,",
        "Modifier.fillMaxWidth().padding(top = 14.dp),\n        horizontalArrangement = Arrangement.spacedBy(14.dp, androidx.compose.ui.Alignment.CenterHorizontally),")
edit(D, "GlassSurface(glass = glass, shape = CircleShape, tint = 0.10f, showCover = false, modifier = Modifier.size(58.dp)) {",
        "GlassSurface(glass = glass, shape = androidx.compose.foundation.shape.RoundedCornerShape(50), tint = 0.10f, showCover = false, modifier = Modifier.size(72.dp, 40.dp)) {")
edit(D, "Modifier.size(58.dp).background(", "Modifier.size(72.dp, 40.dp).background(")
edit(D, "modifier = Modifier.size(26.dp))", "modifier = Modifier.size(20.dp))")

L = "LockLyrics.kt"
edit(L, "addStyle(SpanStyle(color = Color.White.copy(alpha = 0.45f + 0.55f * shown)), i, i + 1)",
        "addStyle(SpanStyle(color = Color.White.copy(alpha = 0.40f + 0.60f * shown), shadow = androidx.compose.ui.graphics.Shadow(Color.White.copy(alpha = 0.85f * shown), blurRadius = 22f)), i, i + 1)")
edit(L, 'text = if (line.isGap) "• • •" else line.text,\n                    color = Color.White.copy(alpha = if (far == 0) 1f else 0.34f),',
        '''text = androidx.compose.ui.text.buildAnnotatedString {
                        val shownText = if (line.isGap) "• • •" else line.text
                        append(shownText)
                        if (far == 0 && synced && current >= 0 && !line.isGap) {
                            val sung = sungChars(line, now, all.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4000L))
                            shownText.indices.forEach { c ->
                                val lit = c < sung
                                addStyle(
                                    androidx.compose.ui.text.SpanStyle(
                                        color = Color.White.copy(alpha = if (lit) 1f else 0.45f),
                                        shadow = if (lit) androidx.compose.ui.graphics.Shadow(Color.White.copy(alpha = 0.85f), blurRadius = 28f) else null,
                                    ),
                                    c, c + 1,
                                )
                            }
                        }
                    },
                    color = Color.White.copy(alpha = if (far == 0) 1f else 0.34f),''')
print("lockscreen v5: ok")
