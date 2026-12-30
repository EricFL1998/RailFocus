package com.hsr.railfocus.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.Density

/** 只对票证架的大面积软阴影按 dp 分辨率做模糊。卡面、皮纹和文字仍按原分辨率绘制。 */
@Composable
internal fun Modifier.shelfShadow(shape: Shape, shadow: Shadow): Modifier {
    val graphics = LocalGraphicsContext.current
    val painter = remember(graphics, shape, shadow) {
        graphics.shadowContext.createDropShadowPainter(shape, shadow)
    }
    return drawWithCache {
        val factor = density.coerceAtLeast(1f)
        val maskDensity = Density(density / factor, fontScale)
        val maskSize = size / factor
        onDrawBehind {
            scale(factor, pivot = Offset.Zero) {
                draw(maskDensity, layoutDirection, drawContext.canvas, maskSize) {
                    with(painter) { draw(size) }
                }
            }
        }
    }
}
