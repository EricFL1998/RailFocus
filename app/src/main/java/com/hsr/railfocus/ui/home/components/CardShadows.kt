package com.hsr.railfocus.ui.home.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.components.shelfShadow

internal data class CardShadowPose(
    val lift: Float,
    val tiltX: Float,
    val tiltY: Float,
    val roll: Float,
    val offsetX: Float,
    val offsetY: Float,
)

/** 模糊半径保持固定，拖动只改变两个阴影图层的投影和透明度。 */
@Composable
internal fun CardShadows(cameraDistancePx: Float, pose: () -> CardShadowPose) {
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val p = pose()
                cameraDistance = cameraDistancePx
                rotationX = p.tiltX * 0.72f
                rotationY = p.tiltY * 0.72f
                rotationZ = p.roll
                translationX = p.offsetX + 5.dp.toPx() * p.tiltY / MaxCardTiltYDeg
                translationY = p.offsetY + 5.dp.toPx() + 10.dp.toPx() * p.lift
                scaleX = 0.97f + 0.05f * p.lift
                scaleY = scaleX
                alpha = 0.025f + 0.12f * p.lift
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .shelfShadow(CardShape, Shadow(8.dp, Color(0xFF10111E))),
    )
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val p = pose()
                cameraDistance = cameraDistancePx
                rotationX = p.tiltX
                rotationY = p.tiltY
                rotationZ = p.roll
                translationX = p.offsetX
                translationY = p.offsetY + 2.dp.toPx()
                alpha = (1f - p.lift) * 0.04f
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .shelfShadow(CardShape, Shadow(2.dp, Color.Black)),
    )
}
