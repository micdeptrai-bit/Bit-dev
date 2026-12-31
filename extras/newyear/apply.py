#!/usr/bin/env python3
"""Chủ đề Năm Mới. Chạy SAU extras/xmas/apply.py."""
import os, pathlib, re, shutil, sys

HERE = pathlib.Path(__file__).parent
APP = pathlib.Path("app/src/main/java/com/music/bitchord")

def die(m):
    sys.exit("::error::newyear: " + m)

def edit(path, pattern, repl, what, count=1):
    s = path.read_text(encoding="utf-8")
    new, n = re.subn(pattern, repl, s, flags=re.M)
    if n < 1 or (count and n != count):
        die(f"{what}: thay {n} cho khop trong {path.name}")
    path.write_text(new, encoding="utf-8")

if (APP / "lockscreen/NewYear.kt").exists():
    sys.exit(0)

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
sig, top, rest = s[start:i], s[:i], s[i:]
for name in ("value:", "idleHeight:", "activeHeight:", "modifier:"):
    if name not in sig:
        die("ThinSlider thieu tham so " + name)
rest, n = re.subn(r"(?<![.\w])modifier\b(?!\s*[=:])", "modifier.newYearSlider(value, idleHeight, activeHeight)", rest, count=1)
if n != 1:
    die("khong thay modifier trong ThinSlider")
found[0].write_text(top + rest, encoding="utf-8")
shutil.copy(HERE / "NewYearSlider.kt", found[0].parent / "NewYearSlider.kt")

shutil.copy(HERE / "NewYear.kt", APP / "lockscreen/NewYear.kt")
edit(APP / "lockscreen/LockScreenActivity.kt", r"^(class LockScreenActivity\b[^\n]*\{\n)",
     r"\1    override fun onAttachedToWindow() {\n        super.onAttachedToWindow()\n        attachNewYear(this)\n    }\n\n", "man khoa")
edit(APP / "lockscreen/LockPicker.kt", r"^([ \t]*)(SheetSwitch\(stringResource\(R\.string\.lock_show_clock\))",
     r"\1NewYearLockSettings()\n\1\2", "bang tuy chinh")
edit(APP / "MainActivity.kt", r"^([ \t]*)(super\.onCreate\(savedInstanceState\)\n)",
     r"\1\2\1com.music.bitchord.lockscreen.NewYearPrefs.load(this)\n"
     r"\1window.decorView.post { com.music.bitchord.lockscreen.attachNewYear(this, true) }\n", "MainActivity")
rows = """            com.music.bitchord.lockscreen.NewYearPrefs.items.forEach { (key, label) ->
                row(label, "năm mới", "tết", "pháo hoa") {
                    val on = com.music.bitchord.lockscreen.NewYearPrefs.get(key)
                    SettingsRow(
                        icon = SfIcons.Lock,
                        title = label,
                        trailing = {
                            IosSwitch(checked = on, onCheckedChange = { com.music.bitchord.lockscreen.NewYearPrefs.set(context, key, it) })
                        },
                        onClick = { com.music.bitchord.lockscreen.NewYearPrefs.set(context, key, !on) },
                    )
                }
            }
"""
edit(APP / "ui/screens/SettingsSheet.kt", r"^[ \t]*val lockScreenPlayerTitle = ", lambda m: rows + m[0], "Cai dat")
# Logo trang chu: thay mu Noel bang mu Nam Moi, cham vao de xem thu dai tiec
cap = pathlib.Path("sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/components/SantaCap.kt")
if not cap.exists():
    die("khong thay SantaCap.kt")
edit(cap, r"^fun SantaCap\(", "private fun SantaCapCu(", "doi ten mu Noel")
cap.write_text(cap.read_text(encoding="utf-8") + "\n@Composable\nfun SantaCap(modifier: Modifier = Modifier) = NewYearCap(modifier)\n", encoding="utf-8")
shutil.copy(HERE / "NewYearCap.kt", cap.parent / "NewYearCap.kt")
shutil.copy(HERE / "NewYearShow.kt", APP / "lockscreen/NewYearShow.kt")
hits = 0
for f in (APP).rglob("*.kt"):
    s = f.read_text(encoding="utf-8")
    if "onSantaCapTap = playChristmas," in s:
        f.write_text(s.replace("onSantaCapTap = playChristmas,", "onSantaCapTap = { com.music.bitchord.ui.components.NewYearShow.requests++ },"), encoding="utf-8")
        hits += 1
if hits != 1:
    die("khong thay cho cham mu tren trang chu")
if os.environ.get("GITHUB_REPOSITORY", "").endswith("/Test-Bit-dev"):
    edit(APP / "lockscreen/NewYearShow.kt", r"TEST_BUTTON = false", "TEST_BUTTON = false", "nut xem thu")
print("newyear: ok")
