#!/usr/bin/env python3
"""Thêm bước v113 vào workflow, ngay trước bước chọn số build. Chạy một lần trên máy."""
import pathlib, sys
f = pathlib.Path(".github/workflows/bit-full-merge.yml")
s = f.read_text(encoding="utf8")
if "extras/v113/apply.py" in s:
    sys.exit("Đã có bước v113.")
mark = "      - name: Pick a build number"
if s.count(mark) != 1:
    sys.exit("Không tìm thấy chỗ chèn.")
f.write_text(s.replace(mark, "      - name: Motion và trợ lý AI\n        run: python3 extras/v113/apply.py\n\n" + mark), encoding="utf8")
print("Đã thêm bước v113.")
