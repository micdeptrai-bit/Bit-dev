"""Add the 15 older clock faces to the merged lock screen. Stops if an anchor is missing."""
import re, shutil, sys, pathlib

NAMES = [("CLASSIC", 0.30), ("THIN", 0.26), ("STACKED", 0.24), ("SERIF", 0.30), ("DIGITAL", 0.25),
         ("CONDENSED", 0.26), ("OUTLINE", 0.28), ("GRADIENT", 0.30), ("DUAL", 0.28), ("EDITORIAL", 0.30),
         ("SCRIPT", 0.28), ("GHOST", 0.25), ("WIRE", 0.26), ("NEON", 0.28), ("MINIMAL", 0.62)]
EN = {n: n.title() for n, _ in NAMES}

def die(msg):
    sys.exit(f"::error::Đồng hồ cũ: {msg}")

pkg = pathlib.Path("app/src/main/java/com/music/bitchord/lockscreen")
target = pkg / "LockClockStyle.kt"
t = target.read_text(encoding="utf8")

head = re.search(r"enum class LockClockStyle\([^\n]*\{\n", t) or die("không thấy enum")
end = re.compile(r"(?m)^    ;\n").search(t, head.end()) or die("không thấy cuối enum")
have = set(re.findall(r"(?m)^    ([A-Z0-9_]+)\(", t[head.end():end.start()]))
add = [(n, s) for n, s in NAMES if n not in have]
t = t[:end.start()] + "".join(f"    {n}(R.string.lock_clock_{n.lower()}, {s:.2f}f),\n" for n, s in add) + t[end.start():]

# seconds tick for the digital face
t, k = re.subn(r"(get\(\) = this == RING \|\| this == ANALOG)", r"\1 || this == DIGITAL", t, count=1)
if k != 1: die("không thấy usesSeconds")

fun = t.index("internal fun LockClock(")
sig = t[fun:t.index(") {", fun)]
params = re.findall(r"(?m)^\s+(\w+):", sig)
when = t.find("    when (style) {\n", fun)
if when < 0: die("không thấy when (style)")
old = (pathlib.Path("extras/lockclock/LockClockClassic.kt")).read_text(encoding="utf8")
o = old.index("internal fun ClassicClock(")
old_params = re.findall(r"(?m)^\s+(\w+):", old[o:old.index(") {", o)])
missing = [p for p in old_params if p not in params]
if missing: die(f"thiếu tham số {missing}")
call = ", ".join(f"{p} = {p}" for p in old_params)
at = when + len("    when (style) {\n")
cases = ", ".join(f"LockClockStyle.{n}" for n, _ in add)
t = t[:at] + f"        {cases} ->\n            ClassicClock({call})\n" + t[at:]
target.write_text(t, encoding="utf8")
shutil.copy("extras/lockclock/LockClockClassic.kt", pkg / "LockClockClassic.kt")

res = pathlib.Path("app/src/main/res")
have_str = set()
for f in res.glob("values/*.xml"):
    have_str |= set(re.findall(r'<string name="(\w+)"', f.read_text(encoding="utf8")))
need = [n for n, _ in add if f"lock_clock_{n.lower()}" not in have_str]
if need:
    body = "".join(f'    <string name="lock_clock_{n.lower()}">{EN[n]}</string>\n' for n in need)
    (res / "values/lock_clock_classic_names.xml").write_text(f"<resources>\n{body}</resources>\n", encoding="utf8")
print(f"Đã thêm {len(add)} kiểu đồng hồ cũ, thêm {len(need)} tên.")
