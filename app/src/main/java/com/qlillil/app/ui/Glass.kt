package com.qlillil.app.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight

/**
 * 液态玻璃统一封装（android-liquid-glass skill + Backdrop 1.0.6）。
 *
 * 三条铁律：
 * 1. source 与 surface 必须是兄弟节点，不能互为祖先；
 * 2. 玻璃背后必须有明暗/色相对比，否则看起来像塑料；
 * 3. 玻璃只做浮动层，不叠加玻璃；玻璃内部元素用渐变材质片。
 */
@Composable
fun rememberGlassBackdrop(): LayerBackdrop = rememberLayerBackdrop()

/** 标记玻璃的采样源：只用在内容层，且必须与玻璃 surface 互为兄弟。 */
fun Modifier.glassSource(backdrop: LayerBackdrop): Modifier = this.layerBackdrop(backdrop)

/** RuntimeShader 在 API 33 以下不可用，统一降级为半透明表面。 */
private val glassSupported: Boolean get() = Build.VERSION.SDK_INT >= 33

/**
 * 玻璃表面。bar=true 用于顶栏/底栏等大面积 chrome（blur 26 / lens 34），
 * bar=false 用于按钮/胶囊等小控件（blur 10 / lens 18）。
 */
fun Modifier.glassSurface(
    backdrop: LayerBackdrop,
    shape: Shape,
    bar: Boolean = false,
    tint: Color = Color.White
): Modifier {
    if (!glassSupported) return this.background(tint.copy(alpha = 0.72f), shape)
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            blur(if (bar) 26f else 10f)
            lens(
                refractionHeight = if (bar) 34f else 18f,
                refractionAmount = if (bar) 34f else 18f
            )
        },
        highlight = { Highlight(width = if (bar) 1.2.dp else 1.dp) }
    )
}

/** 玻璃内部的“材质片”：靠渐变与渐变描边表达光，不再采样一次玻璃。 */
fun Modifier.glassChip(
    enabled: Boolean = true,
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
): Modifier {
    if (!enabled) return this
    return this
        .background(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.10f))
            ),
            shape
        )
        .border(
            width = 0.8.dp,
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.65f), Color.White.copy(alpha = 0.05f))
            ),
            shape = shape
        )
}
