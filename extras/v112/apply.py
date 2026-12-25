#!/usr/bin/env python3
"""BitChord 1.12: đệm cả bài, thư viện, chip Home, bìa ngang/tablet, mũ Noel,
dòng nhạc không lời, Discord, addon, Automix kiểu PC (công tắc riêng). Chạy SAU các bước lockscreen."""
import pathlib, subprocess, sys
patch = pathlib.Path(__file__).with_name("v112.patch").resolve()
if subprocess.run(["git", "apply", "--3way", "--whitespace=nowarn", str(patch)]).returncode:
    sys.exit("::error::Patch 1.12 không áp được, cây mã nguồn đã đổi. Gửi log để chỉnh.")
