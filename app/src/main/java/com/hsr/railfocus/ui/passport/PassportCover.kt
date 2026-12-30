package com.hsr.railfocus.ui.passport

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.RailPrint
import com.hsr.railfocus.ui.components.drawLeather
import com.hsr.railfocus.ui.components.railEngraving
import com.hsr.railfocus.ui.components.rememberLeatherNormalBitmap
import androidx.compose.ui.graphics.shadow.Shadow as DropShadow

internal val BookShape = RoundedCornerShape(2, 6, 6, 2)

@Composable
internal fun StampSlip(stamp: VisitedCityStamp, modifier: Modifier = Modifier) {
    val spec = remember(stamp.city, stamp.province) { CityStampCatalog.resolve(stamp.city, stamp.province) }
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .size(width = 122.dp, height = 138.dp)
            .dropShadow(shape, DropShadow(8.dp, Color(0x77000000), offset = DpOffset(2.dp, 4.dp)))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFF1D1), Color(0xFFC4A27D))))
            .drawWithCache {
                val ink = spec.inkColor.copy(alpha = 0.78f)
                val center = Offset(size.width - 35.dp.toPx(), 37.dp.toPx())
                val r = 24.dp.toPx()
                val wave = Path().apply {
                    moveTo(0f, center.y)
                    for (i in 0..3) {
                        val x = i * r * 0.7f
                        quadraticTo(x + r * 0.35f, center.y + (if (i % 2 == 0) 1 else -1) * r * 0.24f, x + r * 0.7f, center.y)
                    }
                }
                onDrawBehind {
                    drawCircle(ink, r, center, style = Stroke(1.3.dp.toPx()))
                    drawCircle(ink, r * 0.87f, center, style = Stroke(0.5.dp.toPx()))
                    for (i in -1..1) {
                        translate(top = i * 6.dp.toPx()) { drawPath(wave, ink, style = Stroke(1.dp.toPx())) }
                    }
                }
            },
    ) {
        CityStampEmblem(
            emblem = spec.emblem,
            inkColor = spec.inkColor,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 23.dp, end = 21.dp).size(28.dp),
        )
    }
}

/** Page edges and back board remain in place when the front cover swings open. */
@Composable
internal fun PassportPageBlock(width: Dp, modifier: Modifier = Modifier) {
    // 页叠和投影按同一书宽缩放，停在袋中时与动画末帧对齐。
    val shadow = DropShadow(
        radius = width * 0.037f,
        color = Color(0xA0000000),
        offset = DpOffset(width * 0.026f, width * 0.031f),
    )
    Box(
        modifier
            .dropShadow(BookShape, shadow)
            .drawWithCache {
                val step = Offset(size.width * 0.004f, size.width * 0.003f)
                val corner = CornerRadius(size.width * 0.053f)
                val leaves = listOf(
                    1f to Color(0xFFB29A77), 0.89f to Color(0xFFF3E3BD), 0.74f to Color(0xFFD9BE97),
                    0.64f to Color(0xFFFAEDCF), 0.51f to Color(0xFFCBB18C), 0.43f to Color(0xFFEEDDBB),
                    0.25f to Color(0xFFF8ECCF), 0.16f to Color(0xFFD9BE95), 0.06f to Color(0xFFB39972),
                ).map { (fraction, color) -> step * (9f * fraction) to color }
                val bevel = Brush.verticalGradient(
                    0f to Color(0x665F3015), 0.13f to Color.Transparent,
                    0.56f to Color(0x5CFFF9CC), 0.93f to Color.Transparent, 1f to Color(0x40532F21),
                )
                val inset = size.width * 0.10f
                onDrawBehind {
                    // 封面和内页都遮住了中心，仅绘制书口和封底露出的部分。
                    clipRect(inset, inset, size.width - inset, size.height - inset, ClipOp.Difference) {
                        drawRoundRect(PassportPalette.CoverDarkEdge, step * 11f, size, corner)
                        drawRoundRect(PassportPalette.CoverMid, step * 10f, size, corner)
                        for ((offset, color) in leaves) drawRoundRect(color, offset, size, corner)
                        drawRoundRect(bevel, leaves.first().first, size, corner)
                    }
                }
            },
    )
}

private fun Modifier.coverLeather(normal: ImageBitmap, press: State<Float>): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val claret = Brush.linearGradient(
        0f to Color(0xFF8F5A60), 0.31f to Color(0xFF7D4C53),
        0.66f to Color(0xFF674048), 1f to Color(0xFF54373C),
        start = Offset(w * 0.09f, 0f), end = Offset(w, h * 0.72f),
    )
    val spine = Brush.horizontalGradient(
        0f to Color(0xFF400E1D), 0.16f to Color(0xFF892438),
        0.34f to Color(0xFF973448), 0.59f to Color(0xFF7D1F34),
        0.69f to Color(0xFF450F21), 0.78f to Color(0xFFAB4658),
        1f to Color.Transparent,
        endX = w * 0.147f,
    )
    val bands = Brush.horizontalGradient(
        listOf(Color(0xFF976037), Color(0xFFFFE295), Color(0xFF915227)),
        endX = w * 0.09f,
    )
    val edges = Brush.verticalGradient(
        0f to Color(0xB8FFCCAF), 0.006f to Color(0x22FFF3D7), 0.016f to Color.Transparent,
        0.97f to Color.Transparent, 1f to Color(0x89000000),
    )
    val fold = Brush.horizontalGradient(
        0f to Color.Transparent, 0.88f to Color(0x26FFBF92), 1f to Color(0x82000000),
        startX = 0.92f * w,
    )
    val foil = Brush.linearGradient(
        listOf(Color(0xFFF3BB6F), Color(0xFFFFE9A8), Color(0xFFBD793F), Color(0xFFF6D28A)),
        end = Offset(w, h * 0.4f),
    )
    val light = Brush.horizontalGradient(
        listOf(Color.Transparent, Color(0x26FFE2B9), Color(0x18FFE2B9)),
        startX = w * 0.50f,
    )
    val tooling = Stroke(w * 0.0046f)
    val gilding = Stroke(w * 0.0034f)
    val border = Size(w * 0.80f, h - w * 0.10f)
    val corner = CornerRadius(w * 0.033f)
    val bandsAt = floatArrayOf(0.088f, 0.102f, 0.88f, 0.894f)
    val piping = Brush.horizontalGradient(
        0f to Color.Transparent, 0.28f to Color(0x730F0205),
        0.74f to Color(0x69FFAA8A), 1f to Color.Transparent,
        startX = w * 0.105f, endX = w * 0.12f,
    )
    onDrawBehind {
        drawRect(claret)
        drawRect(spine, size = Size(w * 0.147f, h), alpha = 0.48f)
        drawRect(piping, alpha = 0.45f)
        for (y in bandsAt) {
            drawRect(Color(0x700F0105), Offset(0f, h * y), Size(w * 0.086f, w * 0.011f))
            drawRect(bands, Offset(0f, h * y), Size(w * 0.085f, w * 0.007f))
        }
        drawRect(edges, alpha = 0.42f)
        drawRect(fold, alpha = 0.42f)
        drawLeather(normal, 0.20f, 0.37f)
        // 按下时仅改变皮面的反光，封板始终和书芯等大。
        val amount = press.value.coerceIn(0f, 1f)
        if (amount > 0f) drawRect(light, alpha = amount)
        drawRoundRect(Color(0x991C030C), Offset(w * 0.15f, w * 0.054f), border, corner, style = tooling)
        drawRoundRect(foil, Offset(w * 0.15f, w * 0.05f), border, corner, style = gilding)
    }
}

@Composable
internal fun RailfanPassportCover(press: State<Float>, modifier: Modifier = Modifier) {
    val normal = rememberLeatherNormalBitmap()
    // 将静态皮革法线贴图、多段渐变与烫金浮雕缓存在独立 GPU 纹理中，
    // 抽出/放回/翻盖变换期间只做单张纹理变换，不再逐帧重绘复杂着色器与文字。
    BoxWithConstraints(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .clip(BookShape)
            .coverLeather(normal, press),
    ) {
        // 非线性字体缩放下先求刻字在封板上的实际尺寸，再逐项转为 sp，避免整行烫金断开。
        val unit = minOf(maxWidth, maxHeight / 1.48f)
        val density = LocalDensity.current
        fun typeSize(fraction: Float) = with(density) { (unit * fraction).toSp() }
        val gold = Brush.linearGradient(
            listOf(Color(0xFFF1BE70), Color(0xFFFFEDB7), Color(0xFFDFA353), Color(0xFFFFDF93)),
        )
        val lettering = TextStyle(
            brush = gold,
            fontWeight = FontWeight.Bold,
            shadow = Shadow(Color(0xBF500B1E), Offset(0f, 2f), 2f),
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(
                start = maxWidth * 0.15f, end = maxWidth * 0.05f,
                top = unit * 0.12f, bottom = unit * 0.14f,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = lettering,
                fontSize = typeSize(0.041f),
                letterSpacing = typeSize(0.013f),
            )
            Spacer(Modifier.height(unit * 0.035f))
            Text(
                text = stringResource(R.string.passport_cover_title),
                style = lettering,
                fontWeight = FontWeight.Black,
                fontSize = typeSize(0.104f),
                letterSpacing = typeSize(0.022f),
            )
            Spacer(Modifier.height(unit * 0.045f))
            Box(
                modifier = Modifier
                    .size(width = unit * 0.52f, height = unit * 0.14f)
                    .drawWithCache {
                        val step = size.height * 0.15f
                        onDrawBehind {
                            for (i in 0..2) {
                                val y = center.y + (i - 1) * step
                                val start = i * step * 1.2f
                                val end = size.width * 0.31f
                                drawLine(gold, Offset(start, y), Offset(end, y), step * 0.38f)
                                drawLine(gold, Offset(size.width - start, y), Offset(size.width - end, y), step * 0.38f)
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                BulletTrainIcon(size = unit * 0.14f, tint = PassportPalette.GoldFoilHighlight)
            }
            Spacer(Modifier.weight(0.65f))
            Spacer(
                Modifier.fillMaxWidth().padding(horizontal = unit * 0.025f)
                    .height(unit * 0.30f).railEngraving(RailPrint.Foil),
            )
            Spacer(Modifier.weight(0.35f))
            Text(
                text = "CHINA RAILFAN PASSPORT",
                style = lettering,
                fontSize = typeSize(0.033f),
                letterSpacing = typeSize(0.005f),
            )
        }
    }
}
