package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.railNumberMotion

/** 数字第一次可见时逐位升起。使用真实排版的字形边界，单位、千分位和读屏值不随帧变化。 */
@Composable
internal fun DataNumber(
    text: String,
    modifier: Modifier,
    style: TextStyle,
    autoSize: TextAutoSize,
    delayMillis: Int = 0,
) {
    val reduced = LocalReduceMotion.current
    var visible by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(visible, reduced) {
        if (reduced) reveal.snapTo(1f)
        else if (visible) reveal.animateTo(1f, tween(420, delayMillis, LinearEasing))
    }
    BasicText(
        text = text,
        style = style,
        maxLines = 1,
        autoSize = autoSize,
        onTextLayout = { layout = it },
        modifier = modifier
            .railNumberMotion(text, tapFeedback = true)
            .onVisibilityChanged(minFractionVisible = 0.35f) { if (it) visible = true }
            .drawWithContent {
                val result = layout
                val progress = reveal.value
                if (reduced || progress >= 1f || result == null || result.layoutInput.text.text != text) {
                    drawContent()
                    return@drawWithContent
                }
                for (index in text.indices) {
                    val bounds = result.getBoundingBox(index)
                    val start = 0.38f * index / text.lastIndex.coerceAtLeast(1)
                    if (progress <= start) break
                    val t = ((progress - start) / 0.62f).coerceIn(0f, 1f)
                    // 先快速进入，再轻轻越过基线回落。
                    val u = 1f - t
                    val y = u * u * (2.15f * u - 1.15f) * size.height
                    clipRect(left = bounds.left, right = bounds.right) {
                        translate(top = y) { this@drawWithContent.drawContent() }
                    }
                }
            }
            .graphicsLayer(),
    )
}
