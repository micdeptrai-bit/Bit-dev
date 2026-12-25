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
