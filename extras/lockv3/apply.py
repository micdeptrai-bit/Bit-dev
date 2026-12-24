#!/usr/bin/env python3
import shutil, sys
D = "app/src/main/java/com/music/bitchord/lockscreen/"

def edit(name, pairs):
    s = open(D + name, encoding="utf-8").read()
    for old, new in pairs:
        if s.count(old) != 1:
            sys.exit(f"::error::lockv3: {name} khong khop: {old.strip()[:60]!r}")
        s = s.replace(old, new)
    open(D + name, "w", encoding="utf-8").write(s)

for f in ("LockV3.kt", "LockLyrics.kt", "LockGlassClock.kt", "LockCardGlass.kt"):
    shutil.copy("extras/lockv3/" + f, D + f)
A = "LockScreenActivity.kt"
if "LockDockV3(" in open(D + A, encoding="utf-8").read():
    sys.exit(0)
full = "!(lyricsOn && !LockOptions.oneLine)"
edit(A, [
    ("val lyricsPrefs = remember {", "remember { LockOptions.load(context) }\n    val lyricsPrefs = remember {"),
    ("showClockSetting && !bare && !lyricsOn", "showClockSetting && !bare && " + full),
    ("val playerShown = showPlayerSetting && !bare\n", f"val playerShown = showPlayerSetting && !bare && {full}\n"),
    ("LockDock(glass = glass, onOpenApp = {", "LockDockV3(glass = glass, onOpenApp = {"),
    ("modifier = Modifier.background(Color.Black.copy(alpha = 0.35f)),", "modifier = Modifier,"),
    ("position = { controller.currentPosition },",
     'position = { controller.currentPosition },\n                        onClose = { lyricsOn = false; lyricsPrefs.edit().putBoolean("on", false).apply() },\n                        art = artworkUrl,\n                        onStar = { controller.sendCustomCommand(androidx.media3.session.SessionCommand(com.music.bitchord.playback.ACTION_TOGGLE_FAVORITE, android.os.Bundle.EMPTY), android.os.Bundle.EMPTY) },'),
    # Full lyrics: the art melts into its own colours behind the words.
    (".layerBackdrop(lockBackdrop).drawWithContent {",
     ".blur(if (lyricsOn && !LockOptions.oneLine) 70.dp else 0.dp).layerBackdrop(lockBackdrop).drawWithContent {"),
    ("drawContent()\n                val tint",
     "drawContent()\n                if (lyricsOn && !LockOptions.oneLine) drawRect(LockGlassTint.color.copy(alpha = 0.45f))\n                val tint"),
])
s = open(D + A, encoding="utf-8").read()
if "import androidx.compose.ui.draw.blur\n" not in s:
    s = s.replace("\nimport ", "\nimport androidx.compose.ui.draw.blur\nimport ", 1)
    open(D + A, "w", encoding="utf-8").write(s)
edit("LockGlass.kt", [(".then(Modifier.liquidGlass(shape, surfaceTint = Color.Black.copy(alpha = 0.05f + 0.50f * LockGlassLevel.value), blurScale = 0.15f + 1.7f * LockGlassLevel.value))",
                      ".then(Modifier.lockLiquid(source, shape))")])
# Softer, even fade so the card has picture to bend.
edit(A, [("0.48f to Color.Transparent,", "0.44f to Color.Transparent,\n                        0.52f to tint.copy(alpha = 0.08f * bottomBlur),"),
         ("0.55f * bottomBlur)", "0.25f * bottomBlur)"),
         ("0.95f * bottomBlur),", "0.50f * bottomBlur),\n                        0.80f to tint.copy(alpha = 0.78f * bottomBlur),")])
edit("LockPicker.kt", [("LockGlassSlider()\n", "LockGlassSlider()\n                LockV3Settings()\n")])
print("lockv3: ok")
