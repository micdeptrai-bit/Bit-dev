#!/usr/bin/env python3
"""Thêm 2 nút tròn (đèn pin, mở app) dưới thẻ nhạc ở màn khoá."""
import sys

P = "app/src/main/java/com/music/bitchord/lockscreen/LockScreenActivity.kt"
s = open(P, encoding="utf-8").read()
if "LockDock(" in s:
    sys.exit(0)

anchor = "            // The unlock affordance:"
if s.count(anchor) != 1:
    sys.exit("::error::lockdock: khong tim thay cho chen nut")

s = s.replace(anchor, """            AnimatedVisibility(visible = playerShown, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
                LockDock(glass = glass, onOpenApp = {
                    context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { context.startActivity(it) }
                    currentOnUnlock()
                })
            }

""" + anchor)

s += """
@Composable
private fun LockDock(glass: GlassSource, onOpenApp: () -> Unit) {
    val context = LocalContext.current
    val camera = remember { context.getSystemService(android.hardware.camera2.CameraManager::class.java) }
    var torchId by remember { mutableStateOf<String?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    DisposableEffect(camera) {
        val callback = object : android.hardware.camera2.CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                // Only cameras with a flash report here.
                if (torchId == null) torchId = cameraId
                if (cameraId == torchId) torchOn = enabled
            }
        }
        camera?.registerTorchCallback(callback, null)
        onDispose { camera?.unregisterTorchCallback(callback) }
    }
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 18.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
    ) {
        LockDockButton(glass, lit = torchOn, onClick = {
            torchId?.let { id -> runCatching { camera?.setTorchMode(id, !torchOn) } }
        }) {
            androidx.compose.material3.Icon(
                painter = androidx.compose.ui.graphics.vector.rememberVectorPainter(
                    androidx.compose.material.icons.Icons.Rounded.FlashlightOn,
                ),
                contentDescription = "Đèn pin",
                tint = if (torchOn) Color.Black else Color.White,
                modifier = Modifier.size(26.dp),
            )
        }
        LockDockButton(glass, lit = false, onClick = onOpenApp) {
            androidx.compose.material3.Icon(
                painter = androidx.compose.ui.res.painterResource(R.drawable.ic_notification_logo),
                contentDescription = "Mở app",
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun LockDockButton(glass: GlassSource, lit: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    GlassSurface(
        glass = glass,
        shape = androidx.compose.foundation.shape.CircleShape,
        tint = 0.10f,
        showCover = false,
        modifier = Modifier.size(58.dp),
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .background(if (lit) Color.White else Color.Transparent)
                .pointerInput(onClick) { detectTapGestures(onTap = { onClick() }) },
            contentAlignment = Alignment.Center,
        ) { icon() }
    }
}
"""
if "import androidx.compose.material.icons.rounded.FlashlightOn\n" not in s:
    s = s.replace("\nimport ", "\nimport androidx.compose.material.icons.rounded.FlashlightOn\nimport ", 1)
open(P, "w", encoding="utf-8").write(s)
print("lockdock: ok")
