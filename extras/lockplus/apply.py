#!/usr/bin/env python3
"""Nut thoat loi toan man hinh + nut tron/lap. Chay SAU extras/fx/apply.py."""
import pathlib, re, shutil, sys
L = pathlib.Path("app/src/main/java/com/music/bitchord/lockscreen")
def sub(s, pat, repl, what):
    s, n = re.subn(pat, repl, s, count=1, flags=re.M)
    if n != 1: sys.exit("::error::lockplus: khong khop " + what)
    return s
if (L / "LockPlus.kt").exists(): sys.exit(0)
t = (L / "LockTransport.kt").read_text(encoding="utf-8")
t = sub(t, r"^([ \t]*)onToggleLyrics: \(\) -> Unit,\n([ \t]*)modifier: Modifier = Modifier,\n",
    lambda m: m[0] + m[1] + "modeButton: @Composable () -> Unit = {},\n", "tham so")
t = sub(t, r"^([ \t]*)ControlButton\(onClick = onToggleLyrics", lambda m: m[1] + "modeButton()\n" + m[0], "nut")
a = (L / "LockScreenActivity.kt").read_text(encoding="utf-8")
a = sub(a, r"^([ \t]*)TransportCard\(\n", lambda m: m[0] + m[1] + "    modeButton = { LockModeButton(controller) },\n", "TransportCard")
a = sub(a, r"^([ \t]*)LockLyrics\(\n(?:.*\n)*?\1\)\n", lambda m: (
    f"{m[1]}androidx.compose.foundation.layout.Box {{\n{m[0]}"
    f"{m[1]}LockLyricsClose(Modifier.align(androidx.compose.ui.Alignment.TopEnd)) {{\n"
    f"{m[1]}    subExpanded = false\n{m[1]}    lyricsOn = false\n"
    f"{m[1]}    lyricsPrefs.edit().putBoolean(\"on\", false).apply()\n{m[1]}}}\n{m[1]}}}\n"), "LockLyrics")
v = (L / "LockV3.kt").read_text(encoding="utf-8")
v = sub(v, r'listOf\("torch" to', 'listOf("automix" to "AutoMix", "torch" to', "danh sach")
v = sub(v, r'right = p\.getString\("right", "app"\) \?: "app"',
    'right = (p.getString("right", "automix") ?: "automix").let { if (it == "app" || it == "camera") "automix" else it }', "mac dinh")
v = sub(v, r'var right by mutableStateOf\("app"\)', 'var right by mutableStateOf("automix")', "bien")
v = sub(v, r'"camera" -> Icons\.Rounded\.PhotoCamera\n', lambda m: m[0] + '                    "automix" -> Icons.Rounded.Tune\n', "icon")
v = sub(v, r'var menu by remember \{ mutableStateOf\(false\) \}\n', lambda m: m[0] + '    var mix by remember { mutableStateOf(false) }\n', "state")
v = sub(v, r'onClick = \{ run\(key\) \}', 'onClick = { if (key == "automix") mix = true else run(key) }', "bam")
v = sub(v, r'^([ \t]*)DropdownMenu\(expanded = menu', lambda m: m[1] + 'LockMixMenu(mix) { mix = false }\n' + m[0], "menu")
v = sub(v, r'^import ', 'import androidx.compose.material.icons.rounded.Tune\nimport ', "import")
y = (L / "LockLyrics.kt").read_text(encoding="utf-8")
y = sub(y, r'transitionSpec = \{\n[\s\S]*?SizeTransform\(clip = false\)\n([ \t]*)\},', lambda m: (
    "transitionSpec = {\n"
    "                    val move = tween<androidx.compose.ui.unit.IntOffset>(420, easing = androidx.compose.animation.core.FastOutSlowInEasing)\n"
    "                    (slideInVertically(move) { it / 3 } + fadeIn(tween(420))) togetherWith\n"
    "                        (slideOutVertically(move) { -it / 3 } + fadeOut(tween(420))) using androidx.compose.animation.SizeTransform(clip = false)\n"
    + m[1] + "},"), "chuyen phu de")
(L / "LockV3.kt").write_text(v, encoding="utf-8")
(L / "LockLyrics.kt").write_text(y, encoding="utf-8")
g = (L / "LockCardGlass.kt").read_text(encoding="utf-8")
g = sub(g, r'saturation = 1\.5f', 'saturation = 1.15f', "bao hoa")
g = sub(g, r'blur\(\(1f \+ 10f \* level\)', 'blur((1f + 5f * level)', "do mo")
g = sub(g, r'alpha = 0\.04f \+ 0\.32f \* level', 'alpha = 0.04f + 0.24f * level', "nen")
t = sub(t, r'Row\(modifier = Modifier\.fillMaxWidth\(\), (?=verticalAlignment[^\n]*\n[ \t]*Text\(formatTime\(shownPosition)',
    'Row(modifier = Modifier.fillMaxWidth().lockMixSweep(title, positionMs, durationMs), ', "thanh nhac")
a = sub(a, r'^([ \t]*)(AsyncImage\(\n[ \t]*model = remember\(url\) \{\n[ \t]*ImageRequest\.Builder\(context\)\.data\(url\)\.size\(1080, 1080\)[\s\S]*?border\(width = 1\.2\.dp[^\n]*\n(?:[^\n]*\n)*?\1\)\n)',
    lambda m: f"{m[1]}androidx.compose.animation.Crossfade(targetState = url, animationSpec = tween(900), label = \"coverMix\") {{ url ->\n{m[1]}{m[2]}{m[1]}}}\n", "anh tan bien")
(L / "LockCardGlass.kt").write_text(g, encoding="utf-8")
(L / "LockTransport.kt").write_text(t, encoding="utf-8")
(L / "LockScreenActivity.kt").write_text(a, encoding="utf-8")
shutil.copy(pathlib.Path(__file__).parent / "LockPlus.kt", L / "LockPlus.kt")
print("lockplus: ok")
