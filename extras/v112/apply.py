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
