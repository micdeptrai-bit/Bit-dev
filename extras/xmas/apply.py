#!/usr/bin/env python3
"""Giáng Sinh: thanh trượt kẹo gậy, hiệu ứng màn khoá, ghim đồng hồ. Chạy SAU bước BitChord 1.12."""
import pathlib, re, shutil, sys

HERE = pathlib.Path(__file__).parent
APP = pathlib.Path("app/src/main/java/com/music/bitchord")

def die(m):
    sys.exit("::error::xmas: " + m)

def edit(path, pattern, repl, what, count=1):
    s = path.read_text(encoding="utf-8")
    new, n = re.subn(pattern, repl, s, flags=re.M)
    if n < 1 or (count and n != count):
        die(f"{what}: thay {n} cho khop trong {path.name}")
    path.write_text(new, encoding="utf-8")

if (APP / "lockscreen/XmasLock.kt").exists():
    sys.exit(0)

# 1) ThinSlider
found = list(pathlib.Path("sharedUi/src").rglob("ThinSlider.kt"))
if len(found) != 1:
    die("khong tim thay ThinSlider.kt")
s = found[0].read_text(encoding="utf-8")
start = s.find("fun ThinSlider(")
if start < 0:
    die("khong co fun ThinSlider")
i, depth = s.index("(", start), 0
while True:
    depth += {"(": 1, ")": -1}.get(s[i], 0)
    if depth == 0:
        break
    i += 1
sig, head, body = s[start:i], s[:i], s[i:]
for name in ("value:", "idleHeight:", "activeHeight:", "modifier:"):
    if name not in sig:
        die("ThinSlider thieu tham so " + name)
body, n = re.subn(r"(?<![.\w])modifier\b(?!\s*[=:])", "modifier.xmasSlider(value, idleHeight, activeHeight)", body, count=1)
if n != 1:
    die("khong thay modifier trong ThinSlider")
found[0].write_text(head + body, encoding="utf-8")
shutil.copy(HERE / "XmasSlider.kt", found[0].parent / "XmasSlider.kt")

# 2) Man khoa
shutil.copy(HERE / "XmasLock.kt", APP / "lockscreen/XmasLock.kt")
edit(APP / "lockscreen/LockScreenActivity.kt", r"^(class LockScreenActivity\b[^\n]*\{\n)",
     r"\1    override fun onPostCreate(savedInstanceState: android.os.Bundle?) {\n"
     r"        super.onPostCreate(savedInstanceState)\n        attachXmasOverlay(this)\n    }\n\n", "overlay")
edit(APP / "lockscreen/LockPicker.kt", r"^([ \t]*)(SheetSwitch\(stringResource\(R\.string\.lock_show_clock\))",
     r"\1XmasLockSettings()\n\1\2", "bang tuy chinh man khoa")

# 3) Ghim: chan moi cho doi kieu, vi tri, co dong ho
edit(APP / "data/settings/AppSettings.kt",
     r"(fun (?:setLockScreenClock(?:Style|Offset|Scale)|resetLockScreenClock)\([^)]*\)[^{=\n]*\{\n)",
     r"\1        if (com.music.bitchord.lockscreen.XmasPrefs.clockPinned) return\n", "ghim", count=0)

# 4) Nap cai dat khi mo app + cong tac trong Cai dat
edit(APP / "MainActivity.kt", r"^([ \t]*)(super\.onCreate\(savedInstanceState\)\n)",
     r"\1\2\1com.music.bitchord.lockscreen.XmasPrefs.load(this)\n", "MainActivity")
rows = """            com.music.bitchord.lockscreen.XmasPrefs.items.forEach { (key, label) ->
                row(label, "noel", "christmas", "giáng sinh", "lockscreen") {
                    val on = com.music.bitchord.lockscreen.XmasPrefs.get(key)
                    SettingsRow(
                        icon = SfIcons.Lock,
                        title = label,
                        trailing = {
                            IosSwitch(checked = on, onCheckedChange = { com.music.bitchord.lockscreen.XmasPrefs.set(context, key, it) })
                        },
                        onClick = { com.music.bitchord.lockscreen.XmasPrefs.set(context, key, !on) },
                    )
                }
            }
"""
edit(APP / "ui/screens/SettingsSheet.kt", r"^[ \t]*val lockScreenPlayerTitle = ", lambda m: rows + m[0], "Cai dat")
print("xmas: ok")
