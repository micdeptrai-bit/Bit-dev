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

/** Kính thẻ và nút: khúc xạ mép sâu hơn, độ mờ theo thanh Liquid Glass. */
internal fun Modifier.lockLiquid(backdrop: LayerBackdrop, shape: CornerBasedShape): Modifier {
    val level = LockGlassLevel.value
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = 1.5f)
            blur((2f + 14f * level).dp.toPx())
            if (Build.VERSION.SDK_INT >= 33) {
                lens(refractionHeight = 22.dp.toPx(), refractionAmount = 44.dp.toPx(),
                    depthEffect = true, chromaticAberration = true)
            }
        },
        highlight = { Highlight.Default },
        shadow = { Shadow.Default },
        onDrawSurface = { drawRect(Color.Black.copy(alpha = 0.04f + 0.36f * level)) },
    )
}
