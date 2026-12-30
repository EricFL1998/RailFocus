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
            .dropShadow(shape, DropShadow(3.dp, Color(0x24000000), offset = DpOffset(1.dp, 2.dp)))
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
        radius = width * 0.012f,
        color = Color(0x28000000),
        offset = DpOffset(width * 0.006f, width * 0.008f),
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

                    }
                }
            },
    )
}

private fun Modifier.coverLeather(normal: ImageBitmap, press: State<Float>): Modifier = drawWithCache {
    val w = size.width
    onDrawBehind {
        drawRect(Color(0xFF784B52))
        drawRect(Color(0xFF684049), size = Size(w * 0.12f, size.height))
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
            listOf(Color(0xFFF3E3C6), Color(0xFFF3E3C6)),
        )
        val lettering = TextStyle(
            brush = gold,
            fontWeight = FontWeight.Bold,
            shadow = Shadow.None,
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
