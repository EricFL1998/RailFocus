package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp

// 云团以 100 × 20 的轮廓绘制。云底收平，云顶偏向一侧，大小云可以反向组合。
private val cumulus = Path().apply {
    moveTo(0f, 18f)
    cubicTo(4f, 16f, 8f, 16f, 12f, 16f)
    cubicTo(14f, 10f, 21f, 8f, 28f, 9f)
    cubicTo(32f, -3f, 50f, -3f, 56f, 7f)
    cubicTo(63f, 5f, 69f, 7f, 72f, 12f)
    cubicTo(80f, 11f, 84f, 13f, 87f, 16f)
    quadraticTo(97f, 16f, 100f, 18f)
    cubicTo(86f, 20f, 17f, 21f, 0f, 18f)
    close()
}
private val cloudBank = Path().apply {
    moveTo(0f, 18f)
    cubicTo(7f, 14f, 13f, 16f, 19f, 12f)
    cubicTo(23f, 8f, 28f, 8f, 34f, 10f)
    cubicTo(43f, 3f, 47f, 7f, 54f, 6f)
    cubicTo(64f, -4f, 77f, 1f, 80f, 11f)
    quadraticTo(91f, 10f, 100f, 18f)
    cubicTo(86f, 20f, 17f, 21f, 0f, 18f)
    close()
}
private val streak = Path().apply {
    moveTo(0f, 18f)
    cubicTo(29f, 15f, 33f, -3f, 56f, 2f)
    cubicTo(70f, 6f, 74f, 13f, 100f, 18f)
    quadraticTo(58f, 21f, 0f, 18f)
    close()
}
private val cloudShade = Path().apply {
    moveTo(0f, 18f)
    quadraticTo(15f, 17f, 25f, 15f)
    cubicTo(38f, 11f, 43f, 15f, 56f, 15f)
    cubicTo(67f, 15f, 73f, 17f, 100f, 18f)
    cubicTo(86f, 20f, 17f, 21f, 0f, 18f)
    close()
}

private fun DrawScope.cloud(
    x: Float, base: Float, width: Float, height: Float, light: Color, shade: Color? = null,
    outline: Path = cumulus,
) {
    translate(if (width < 0f) x - width else x, base - height) {
        scale(width / 100f, height / 20f, Offset.Zero) {
            drawPath(outline, light)
            if (shade != null) drawPath(cloudShade, shade)
        }
    }
}

// 沿整段天空排布，屏幕宽度、窗柱位置和车厢节数不影响云量。两个云层均比远山移动得慢。
internal fun DrawScope.drawCloudBanks(width: Float, sky: WindowScenery, phase: Float) {
    // 与窗外卷轴一起复位，远云在八段内走一圈，近云走两圈。
    val cycle = phase.mod(8f) / 8f
    val thick = sky.lowClouds
    if (!sky.cloudy && !thick) {
        var x = -cycle * 490f
        while (x < width) {
            cloud(x + 38f, 52f, 64f, 8f, sky.light.copy(alpha = 0.86f))
            cloud(x + 313f, 59f, -46f, 5.5f, sky.light.copy(alpha = 0.73f), outline = streak)
            x += 490f
        }
        return
    }

    val light = when {
        thick -> lerp(sky.sky, sky.horizon, 0.76f)
        sky.night -> lerp(sky.sky, sky.light, 0.22f)
        else -> lerp(sky.sky, sky.light, 0.92f)
    }
    val underside = lerp(light, sky.sky, if (thick) 0.32f else 0.23f)
    val far = lerp(sky.horizon, light, 0.58f)
    var x = -cycle * 660f
    while (x < width) {
        cloud(x, 73f, -155f, 14f, far, outline = cloudBank)
        cloud(x + 142f, 68f, 94f, 10f, far, outline = streak)
        cloud(x + 253f, 75f, 205f, 23f, far, outline = cloudBank)
        cloud(x + 437f, 69f, -73f, 9f, far, outline = streak)
        cloud(x + 522f, 77f, -131f, 16f, far)
        x += 660f
    }

    // 多云时蓝天从高低两排积云之间露出。阴雨时云底更低、色差更小。
    val drop = if (thick) 6f else 0f
    var front = -(cycle * 2f).mod(1f) * 750f
    while (front < width) {
        translate(front, drop) {
            cloud(0f, 47f, 118f, 19f, light, underside)
            cloud(89f, 61f, -105f, 14f, light, underside, cloudBank)
            cloud(192f, 44f, 69f, 9f, light, outline = streak)
            cloud(237f, 57f, 176f, 30f, light, underside)
            cloud(386f, 62f, -76f, 10f, light, outline = streak)
            cloud(447f, 46f, -121f, 20f, light, underside, cloudBank)
            cloud(511f, 54f, 49f, 6f, light, outline = streak)
            cloud(556f, 63f, 152f, 24f, light, underside, cloudBank)
            cloud(665f, 42f, 80f, 12f, light, underside)
        }
        front += 750f
    }
}
