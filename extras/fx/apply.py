#!/usr/bin/env python3
"""Cong tac nhat thuc + avatar noi len. Chay SAU extras/newyear/apply.py."""
import pathlib, re, shutil, sys

HERE = pathlib.Path(__file__).parent
APP = pathlib.Path("app/src/main/java/com/music/bitchord")
UI = APP / "ui/components"
SC = APP / "ui/screens"

def die(m):
    sys.exit("::error::fx: " + m)

def sub(s, pattern, repl, what):
    s, n = re.subn(pattern, repl, s, count=1, flags=re.M)
    if n != 1:
        die("khong khop: " + what)
    return s

if (UI / "EclipseFx.kt").exists():
    sys.exit(0)
out = {}

p = SC / "SettingsSheet.kt"
out[p] = sub(p.read_text(encoding="utf-8"),
    r"^([ \t]*)(SegmentedControl\(\n[ \t]*options = ThemeMode\.entries)",
    lambda m: f"""{m[1]}com.music.bitchord.ui.components.EclipseToggle(
{m[1]}    dark = theme == ThemeMode.DARK || (theme == ThemeMode.SYSTEM && androidx.compose.foundation.isSystemInDarkTheme()),
{m[1]}    animate = !reduceAnimation,
{m[1]}    onChange = {{ AppSettings.setThemeMode(if (it) ThemeMode.DARK else ThemeMode.LIGHT) }},
{m[1]}    modifier = Modifier.padding(start = ROW_INSET, bottom = 12.dp),
{m[1]})
{m[1]}{m[2]}""", "nut theme")

p = APP / "MainActivity.kt"
out[p] = sub(p.read_text(encoding="utf-8"),
    r"^([ \t]*)(appBackdrop = appBackdrop,\n[ \t]*\)\n)",
    lambda m: f"{m[1]}{m[2]}{m[1][:-4]}com.music.bitchord.ui.components.EclipseOverlay()\n", "overlay")

p = SC / "ListenTogetherSheets.kt"
s = p.read_text(encoding="utf-8")
start = s.find("internal fun MemberAvatarStack(")
end = s.find("\n}\n", start)
if start < 0 or end < 0:
    die("khong thay MemberAvatarStack")
f = s[start:end]
f = sub(f, r"^([ \t]*)Row\(\n([ \t]*)modifier = modifier,",
    lambda m: f"{m[1]}val lift = remember {{ AvatarLiftState() }}\n{m[1]}Row(\n{m[2]}modifier = modifier.avatarLift(lift),", "Row")
f = sub(f, r"faces\.forEach \{ \(name, avatar\) ->", "faces.forEachIndexed { index, (name, avatar) ->", "forEach")
f = sub(f, r"modifier = Modifier\n([ \t]*)\.size\(faceSize\)",
    lambda m: f"modifier = Modifier\n{m[1]}.avatarLiftItem(lift, index, faceSize)\n{m[1]}.size(faceSize)", "avatar")
if not re.search(r"^import androidx\.compose\.runtime\.(remember|\*)$", s, re.M):
    s = sub(s, r"^import ", "import androidx.compose.runtime.remember\nimport ", "import")
    start = s.find("internal fun MemberAvatarStack("); end = s.find("\n}\n", start)
out[p] = s[:start] + f + s[end:]

# Chi ghi khi moi cho deu khop.
for path, text in out.items():
    path.write_text(text, encoding="utf-8")
shutil.copy(HERE / "EclipseFx.kt", UI / "EclipseFx.kt")
shutil.copy(HERE / "AvatarLift.kt", SC / "AvatarLift.kt")
print("fx: ok")
