package com.music.bitchord.lockscreen

import android.os.Build
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.colorControls
import com.music.bitchord.ui.components.backdrop.effects.lens
import com.music.bitchord.ui.components.backdrop.highlight.Highlight
import com.music.bitchord.ui.components.backdrop.shadow.Shadow

/** Kính thẻ và nút: ít mờ hơn để thấy rõ khúc xạ và tán sắc ở mép. */
internal fun Modifier.lockLiquid(backdrop: LayerBackdrop, shape: CornerBasedShape): Modifier {
    val level = LockGlassLevel.value
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = 1.5f)
            blur((1f + 10f * level).dp.toPx())
            if (Build.VERSION.SDK_INT >= 33) {
                lens(refractionHeight = 24.dp.toPx(), refractionAmount = 52.dp.toPx(),
                    depthEffect = true, chromaticAberration = true)
            }
        },
        highlight = { Highlight.Default },
        shadow = { Shadow.Default },
        onDrawSurface = { drawRect(Color.Black.copy(alpha = 0.04f + 0.32f * level)) },
    )
}
