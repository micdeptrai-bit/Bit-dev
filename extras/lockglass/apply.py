#!/usr/bin/env python3
"""Màn khoá dùng Liquid Glass gốc của app (ui/components/LiquidGlass.kt)."""
import sys

D = "app/src/main/java/com/music/bitchord/lockscreen/"

def edit(name, pairs):
    s = open(D + name, encoding="utf-8").read()
    for old, new in pairs:
        if s.count(old) != 1:
            sys.exit(f"::error::lockglass: {name} can dung 1 cho khop: {old.strip()[:50]!r}")
        s = s.replace(old, new)
    open(D + name, "w", encoding="utf-8").write(s)

if "lockBackdrop" in open(D + "LockScreenActivity.kt", encoding="utf-8").read():
    sys.exit(0)

B = "com.music.bitchord.ui.components"
edit("LockGlass.kt", [
    ("internal data class GlassSource(val url: String?, val width: Int, val height: Int)",
     f"""internal data class GlassSource(
    val url: String?,
    val width: Int,
    val height: Int,
    val backdrop: {B}.backdrop.backdrops.LayerBackdrop? = null,
)"""),
    ("    var origin by remember { mutableStateOf(Offset.Zero) }\n",
     f"""    val source = glass.backdrop
    if (source != null && shape is androidx.compose.foundation.shape.CornerBasedShape && {B}.isGlassSupported()) {{
        androidx.compose.runtime.CompositionLocalProvider({B}.LocalAppBackdrop provides source) {{
            Box(
                modifier = modifier
                    .then(Modifier.{'liquidGlass'}(shape, surfaceTint = Color.Black.copy(alpha = 0.22f)))
                    .clip(shape),
            ) {{
                Column(modifier = Modifier.padding(contentPadding), content = content)
            }}
        }}
        return
    }}
    var origin by remember {{ mutableStateOf(Offset.Zero) }}
"""),
])
s = open(D + "LockGlass.kt", encoding="utf-8").read()
s = s.replace("\nimport ", f"\nimport {B}.liquidGlass\nimport ", 1)
open(D + "LockGlass.kt", "w", encoding="utf-8").write(s)

edit("LockScreenActivity.kt", [
    ("    val glass = GlassSource(url = artworkUrl, width = rootSize.width, height = rootSize.height)\n",
     f"""    val lockBackdrop = {B}.backdrop.backdrops.rememberLayerBackdrop()
    val glass = GlassSource(url = artworkUrl, width = rootSize.width, height = rootSize.height, backdrop = lockBackdrop)
"""),
    ("            Modifier.fillMaxSize().graphicsLayer {\n                val p = parallaxOffset.value\n",
     "            Modifier.fillMaxSize().layerBackdrop(lockBackdrop).graphicsLayer {\n                val p = parallaxOffset.value\n"),
])
s = open(D + "LockScreenActivity.kt", encoding="utf-8").read()
s = s.replace("\nimport ", f"\nimport {B}.backdrop.backdrops.layerBackdrop\nimport ", 1)
open(D + "LockScreenActivity.kt", "w", encoding="utf-8").write(s)
print("lockglass: ok")
