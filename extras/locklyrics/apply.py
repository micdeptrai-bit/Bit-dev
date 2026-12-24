#!/usr/bin/env python3
"""Lời bài hát trên màn khoá, bật/tắt bằng nút trên thẻ nhạc."""
import shutil, sys

D = "app/src/main/java/com/music/bitchord/lockscreen/"

def edit(name, pairs):
    s = open(D + name, encoding="utf-8").read()
    for old, new in pairs:
        if s.count(old) != 1:
            sys.exit(f"::error::locklyrics: {name} can dung 1 cho khop: {old.strip()[:50]!r}")
        s = s.replace(old, new)
    open(D + name, "w", encoding="utf-8").write(s)

if "LockLyrics(" in open(D + "LockScreenActivity.kt", encoding="utf-8").read():
    sys.exit(0)
shutil.copy("extras/locklyrics/LockLyrics.kt", D + "LockLyrics.kt")

edit("LockTransport.kt", [
    ("    onSeekFraction: (Float) -> Unit,\n    modifier: Modifier = Modifier,\n",
     "    onSeekFraction: (Float) -> Unit,\n    lyricsOn: Boolean,\n    onToggleLyrics: () -> Unit,\n    modifier: Modifier = Modifier,\n"),
    ("Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = glassInk(0.96f), modifier = Modifier.size(36.dp))\n            }\n",
     """Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = glassInk(0.96f), modifier = Modifier.size(36.dp))
            }
            ControlButton(onClick = onToggleLyrics, touch = 48.dp) {
                Icon(
                    androidx.compose.material.icons.Icons.Rounded.FormatQuote,
                    contentDescription = "Lời bài hát",
                    tint = glassInk(if (lyricsOn) 0.98f else 0.45f),
                    modifier = Modifier.size(28.dp),
                )
            }
"""),
])
s = open(D + "LockTransport.kt", encoding="utf-8").read()
s = s.replace("\nimport ", "\nimport androidx.compose.material.icons.rounded.FormatQuote\nimport ", 1)
open(D + "LockTransport.kt", "w", encoding="utf-8").write(s)

edit("LockScreenActivity.kt", [
    ("    val clockShown = showClockSetting && !bare\n",
     """    val lyricsPrefs = remember { context.getSharedPreferences("lock_lyrics", Context.MODE_PRIVATE) }
    var lyricsOn by remember { mutableStateOf(lyricsPrefs.getBoolean("on", false)) }
    val clockShown = showClockSetting && !bare && !lyricsOn
"""),
    ("                this@Column.AnimatedVisibility(\n                    visible = showCoverCard && side >= 150.dp,\n",
     """                if (lyricsOn && song != null && controller != null) {
                    LockLyrics(
                        videoId = song.videoId,
                        title = song.title,
                        artist = song.artist,
                        album = song.albumName,
                        durationMs = player.durationMs,
                        active = active,
                        position = { controller.currentPosition },
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.35f)),
                    )
                }
                this@Column.AnimatedVisibility(
                    visible = !lyricsOn && showCoverCard && side >= 150.dp,
"""),
    ("                            onNext = { controller.seekToNextMediaItem() },\n",
     """                            onNext = { controller.seekToNextMediaItem() },
                            lyricsOn = lyricsOn,
                            onToggleLyrics = {
                                lyricsOn = !lyricsOn
                                lyricsPrefs.edit().putBoolean("on", lyricsOn).apply()
                            },
"""),
])
print("locklyrics: ok")
