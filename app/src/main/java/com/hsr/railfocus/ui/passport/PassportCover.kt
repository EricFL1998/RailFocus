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
            .clip(shape)
            .background(PassportPalette.PaperBase)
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
        radius = width * 0.004f,
        color = Color(0x13000000),
        offset = DpOffset(width * 0.006f, width * 0.008f),
    )
    Box(
        modifier
            .dropShadow(BookShape, shadow)
            .drawWithCache {
                val step = Offset(size.width * 0.004f, size.width * 0.003f)
                val corner = CornerRadius(size.width * 0.053f)
                val leaves = listOf(
                    0.85f to PassportPalette.PaperEdge, 0.42f to Color(0xFFE6EAE4),
                    0.06f to PassportPalette.PaperBase,
                ).map { (fraction, color) -> step * (3f * fraction) to color }
                val bevel = Brush.verticalGradient(
                    0f to Color(0x665F3015), 0.13f to Color.Transparent,
                    0.56f to Color(0x5CFFF9CC), 0.93f to Color.Transparent, 1f to Color(0x40532F21),
                )
                val inset = size.width * 0.10f
                onDrawBehind {
                    // 封面和内页都遮住了中心，仅绘制书口和封底露出的部分。
                    clipRect(inset, inset, size.width - inset, size.height - inset, ClipOp.Difference) {
                        drawRoundRect(PassportPalette.CoverDarkEdge, step * 4f, size, corner)
                        drawRoundRect(PassportPalette.CoverMid, step * 3f, size, corner)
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
    BoxWithConstraints(modifier.clip(BookShape)
        .background(PassportPalette.CoverDeep)
        .drawWithCache {
            onDrawBehind {
                drawRect(PassportPalette.CoverMid, size = Size(size.width * 0.085f, size.height))
            }
        }) {
        val unit = minOf(maxWidth, maxHeight / 1.48f)
        val density = LocalDensity.current
        fun typeSize(fraction: Float) = with(density) { (unit * fraction).toSp() }
        Column(Modifier.fillMaxSize().padding(start = maxWidth * 0.14f, end = maxWidth * 0.08f,
            top = unit * 0.15f, bottom = unit * 0.13f),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
            if (unit >= 100.dp) {
                Text(stringResource(R.string.app_name),
                    fontSize = typeSize(0.057f), color = PassportPalette.GoldFoilSoft,
                    fontWeight = FontWeight.Medium)
                Text(stringResource(R.string.passport_cover_title),
                    fontSize = typeSize(0.135f), color = PassportPalette.GoldFoilHighlight,
                    fontWeight = FontWeight.Bold)
                BulletTrainIcon(size = unit * 0.20f, tint = PassportPalette.GoldFoilSoft)
                Text("RAILFOCUS", fontSize = typeSize(0.067f),
                    letterSpacing = typeSize(0.008f), color = PassportPalette.GoldFoilSoft,
                    fontWeight = FontWeight.Medium)
            } else {
                Spacer(Modifier.weight(1f))
                BulletTrainIcon(size = unit * 0.37f, tint = PassportPalette.GoldFoilHighlight)
                Spacer(Modifier.weight(1f))
            }
        }
    }
}
