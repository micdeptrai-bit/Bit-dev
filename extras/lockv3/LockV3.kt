package com.music.bitchord.lockscreen

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

internal object LockOptions {
    var oneLine by mutableStateOf(false)
    var appGlass by mutableStateOf(true)
    var left by mutableStateOf("torch")
    var right by mutableStateOf("app")
    private fun prefs(c: Context) = c.getSharedPreferences("lock_v3", Context.MODE_PRIVATE)
    fun load(c: Context) {
        val p = prefs(c)
        oneLine = p.getBoolean("oneLine", false)
        appGlass = p.getBoolean("appGlass", true)
        left = p.getString("left", "torch") ?: "torch"
        right = p.getString("right", "app") ?: "app"
    }
    fun save(c: Context) {
        prefs(c).edit().putBoolean("oneLine", oneLine).putBoolean("appGlass", appGlass)
            .putString("left", left).putString("right", right).apply()
    }
}

@Composable
internal fun LockV3Settings() {
    val c = LocalContext.current
    @Composable
    fun row(label: String, on: Boolean, set: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.White, modifier = Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = { set(it); LockOptions.save(c) })
        }
    }
    row("Lời một dòng (giữ đồng hồ và trình phát)", LockOptions.oneLine) { LockOptions.oneLine = it }
    row("Đồng hồ kính gốc của app", LockOptions.appGlass) { LockOptions.appGlass = it }
}

private val actions = listOf("torch" to "Đèn pin", "app" to "Bitchord", "camera" to "Máy ảnh", "alarm" to "Báo thức")

@Composable
internal fun LockDockV3(glass: GlassSource, onOpenApp: () -> Unit) {
    val c = LocalContext.current
    remember { LockOptions.load(c) }
    val camera = remember { c.getSystemService(android.hardware.camera2.CameraManager::class.java) }
    var torchId by remember { mutableStateOf<String?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    DisposableEffect(camera) {
        val cb = object : android.hardware.camera2.CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (torchId == null) torchId = cameraId
                if (cameraId == torchId) torchOn = enabled
            }
        }
        camera?.registerTorchCallback(cb, null)
        onDispose { camera?.unregisterTorchCallback(cb) }
    }
    fun open(action: String) {
        runCatching { c.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onSuccess { onOpenApp() }
    }
    fun run(key: String) {
        when (key) {
            "torch" -> torchId?.let { runCatching { camera?.setTorchMode(it, !torchOn) } }
            "camera" -> open(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "alarm" -> open(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
            else -> onOpenApp()
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        DockButton(glass, LockOptions.left, torchOn, ::run) { LockOptions.left = it; LockOptions.save(c) }
        DockButton(glass, LockOptions.right, torchOn, ::run) { LockOptions.right = it; LockOptions.save(c) }
    }
}

/** Chạm để chạy, nhấn giữ để đổi chức năng. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockButton(glass: GlassSource, key: String, torchOn: Boolean, run: (String) -> Unit, pick: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val lit = key == "torch" && torchOn
    Box {
        GlassSurface(glass = glass, shape = CircleShape, tint = 0.10f, showCover = false, modifier = Modifier.size(58.dp)) {
            Box(
                Modifier.size(58.dp).background(if (lit) Color.White else Color.Transparent)
                    .combinedClickable(onClick = { run(key) }, onLongClick = { menu = true }),
                contentAlignment = Alignment.Center,
            ) {
                val icon = when (key) {
                    "torch" -> Icons.Rounded.FlashlightOn
                    "camera" -> Icons.Rounded.PhotoCamera
                    "alarm" -> Icons.Rounded.Alarm
                    else -> Icons.Rounded.MusicNote
                }
                Icon(icon, contentDescription = key, tint = if (lit) Color.Black else Color.White, modifier = Modifier.size(26.dp))
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            actions.forEach { (k, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { pick(k); menu = false })
            }
        }
    }
}
