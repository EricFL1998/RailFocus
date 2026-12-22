package com.hsr.railfocus.ui.passport

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.pressScale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * 护照内页：城市纪念印章页（第 2 页及之后）。
 *
 * 每页包含 3~5 枚（或不足 3 枚时的全部）已到达城市的铁道纪念印章，
 * 错落盖印于泛黄安全底纹护照纸上；点击任意印章可查看该城已解锁的小知识。
 */
@Composable
fun CityStampPage(
    pageNumber: Int,
    totalPages: Int,
    page: PassportStampPage?,
    onStampClick: (VisitedCityStamp) -> Unit,
    modifier: Modifier = Modifier,
) {
    PassportPaperFrame(
        pageNumber = pageNumber,
        totalPages = totalPages,
        headerLabel = stringResource(R.string.passport_stamps_header),
        modifier = modifier,
    ) {
        if (page == null || page.stamps.isEmpty()) {
            EmptyStampPlaceholder(modifier = Modifier.fillMaxSize())
        } else {
            val stamps = page.stamps
            // 用确定性种子生成每枚章的轻微落位偏移，保证像真实手盖一样错落且永不重叠
            val jitters = remember(page.layoutSeed, stamps.size) {
                val rng = Random(page.layoutSeed)
                List(stamps.size) {
                    Pair((rng.nextFloat() - 0.5f) * 10f, (rng.nextFloat() - 0.5f) * 8f)
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                val availW = maxWidth
                val availH = maxHeight

                when (stamps.size) {
                    1 -> {
                        val stampSize = minOf(availW * 0.72f, availH * 0.52f, 210.dp)
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CityPassportStampView(
                                stamp = stamps[0],
                                size = stampSize,
                                onClick = { onStampClick(stamps[0]) },
                                modifier = Modifier.offset(x = jitters[0].first.dp, y = jitters[0].second.dp),
                            )
                        }
                    }

                    2 -> {
                        val stampSize = minOf(availW * 0.56f, availH * 0.42f, 168.dp)
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                            ) {
                                Spacer(modifier = Modifier.width(8.dp))
                                CityPassportStampView(
                                    stamp = stamps[0],
                                    size = stampSize,
                                    onClick = { onStampClick(stamps[0]) },
                                    modifier = Modifier.offset(x = jitters[0].first.dp, y = jitters[0].second.dp),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                CityPassportStampView(
                                    stamp = stamps[1],
                                    size = stampSize,
                                    onClick = { onStampClick(stamps[1]) },
                                    modifier = Modifier.offset(x = jitters[1].first.dp, y = jitters[1].second.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                        }
                    }

                    3 -> {
                        val stampSize = minOf(availW * 0.50f, availH * 0.34f, 152.dp)
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                            ) {
                                Spacer(modifier = Modifier.width(4.dp))
                                CityPassportStampView(
                                    stamp = stamps[0],
                                    size = stampSize,
                                    onClick = { onStampClick(stamps[0]) },
                                    modifier = Modifier.offset(x = jitters[0].first.dp, y = jitters[0].second.dp),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                CityPassportStampView(
                                    stamp = stamps[1],
                                    size = stampSize,
                                    onClick = { onStampClick(stamps[1]) },
                                    modifier = Modifier.offset(x = jitters[1].first.dp, y = jitters[1].second.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                            ) {
                                Spacer(modifier = Modifier.width(12.dp))
                                CityPassportStampView(
                                    stamp = stamps[2],
                                    size = stampSize,
                                    onClick = { onStampClick(stamps[2]) },
                                    modifier = Modifier.offset(x = jitters[2].first.dp, y = jitters[2].second.dp),
                                )
                            }
                        }
                    }

                    4 -> {
                        val stampSize = minOf((availW - 14.dp) * 0.5f, (availH - 20.dp) * 0.46f, 146.dp)
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            for (row in 0..1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    for (col in 0..1) {
                                        val idx = row * 2 + col
                                        CityPassportStampView(
                                            stamp = stamps[idx],
                                            size = stampSize,
                                            onClick = { onStampClick(stamps[idx]) },
                                            modifier = Modifier.offset(
                                                x = (jitters[idx].first * 0.6f).dp,
                                                y = (jitters[idx].second * 0.6f + if (col == 1) 8f else -4f).dp,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        // 5 枚：2 + 1 居中错落 + 2，保证 5 枚印章清晰饱满不互挡
                        val stampSize = minOf((availW - 14.dp) * 0.48f, (availH - 12.dp) * 0.34f, 134.dp)
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                CityPassportStampView(
                                    stamp = stamps[0],
                                    size = stampSize,
                                    onClick = { onStampClick(stamps[0]) },
                                    modifier = Modifier.offset(x = (jitters[0].first * 0.4f).dp, y = (jitters[0].second * 0.4f).dp),
                                )
                                CityPassportStampView(
                                    stamp = stamps[1],
                                    size = stampSize,
                                    onClick = { onStampClick(stamps[1]) },
                                    modifier = Modifier.offset(x = (jitters[1].first * 0.4f).dp, y = (jitters[1].second * 0.4f + 4f).dp),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CityPassportStampView(
                                    stamp = stamps[2],
                                    size = stampSize,
                                    onClick = { onStampClick(stamps[2]) },
                                    modifier = Modifier.offset(x = (jitters[2].first * 0.6f).dp, y = (jitters[2].second * 0.4f).dp),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                CityPassportStampView(
                                    stamp = stamps[3],
                                    size = stampSize,
                                    onClick = { onStampClick(stamps[3]) },
                                    modifier = Modifier.offset(x = (jitters[3].first * 0.4f).dp, y = (jitters[3].second * 0.4f - 4f).dp),
                                )
                                CityPassportStampView(
                                    stamp = stamps[4],
                                    size = stampSize,
                                    onClick = { onStampClick(stamps[4]) },
                                    modifier = Modifier.offset(x = (jitters[4].first * 0.4f).dp, y = (jitters[4].second * 0.4f).dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 单枚铁路城市纪念章：
 * - 真实印泥质感边框（圆形双圈 / 车票圆角方章 / 八角站章）
 * - 顶部：中国铁路 · 省份简称
 * - 中部：城市特色代表物矢量图腾 + 城市名称 + 四字风物铭文
 * - 底部：首次到达该城市的日期（YYYY.MM.DD）
 */
@Composable
fun CityPassportStampView(
    stamp: VisitedCityStamp,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = remember(stamp.city, stamp.province) {
        CityStampCatalog.resolve(stamp.city, stamp.province)
    }
    val provinceCode = remember(stamp.province) {
        CityStampCatalog.provinceCode(stamp.province)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val ink = spec.inkColor.copy(alpha = 0.88f)
    val inkSoft = spec.inkColor.copy(alpha = 0.20f)
    val compact = size < 142.dp

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                rotationZ = spec.tiltDegrees
            }
            .pressScale(interactionSource, pressedScale = 0.94f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 1. 印章外框与复古微噪印泥底纹
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outerStroke = (this.size.minDimension * 0.022f).coerceAtLeast(1.8f)
            val innerStroke = (outerStroke * 0.52f).coerceAtLeast(1f)
            val inset = outerStroke * 1.4f
            val innerInset = inset + this.size.minDimension * 0.048f

            when (spec.shapeStyle) {
                StampShapeStyle.ROUND -> {
                    val rOuter = min(this.size.width, this.size.height) * 0.5f - inset
                    val rInner = rOuter - this.size.minDimension * 0.048f
                    drawCircle(color = inkSoft.copy(alpha = 0.07f), radius = rOuter)
                    drawCircle(color = ink, radius = rOuter, style = Stroke(width = outerStroke))
                    drawCircle(
                        color = ink.copy(alpha = 0.72f),
                        radius = rInner,
                        style = Stroke(
                            width = innerStroke,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 3.5f)),
                        ),
                    )
                    // 底部日期栏分隔弧线
                    val sepY = center.y + rInner * 0.56f
                    val dx = kotlin.math.sqrt((rInner * rInner - (sepY - center.y) * (sepY - center.y)).coerceAtLeast(0f))
                    drawLine(ink.copy(alpha = 0.6f), Offset(center.x - dx * 0.88f, sepY), Offset(center.x + dx * 0.88f, sepY), innerStroke)
                }

                StampShapeStyle.TICKET_RECT -> {
                    val corner = this.size.minDimension * 0.14f
                    val outerSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
                    val innerSize = Size(this.size.width - innerInset * 2, this.size.height - innerInset * 2)
                    drawRoundRect(
                        color = inkSoft.copy(alpha = 0.07f),
                        topLeft = Offset(inset, inset),
                        size = outerSize,
                        cornerRadius = CornerRadius(corner),
                    )
                    drawRoundRect(
                        color = ink,
                        topLeft = Offset(inset, inset),
                        size = outerSize,
                        cornerRadius = CornerRadius(corner),
                        style = Stroke(width = outerStroke),
                    )
                    drawRoundRect(
                        color = ink.copy(alpha = 0.7f),
                        topLeft = Offset(innerInset, innerInset),
                        size = innerSize,
                        cornerRadius = CornerRadius(corner * 0.72f),
                        style = Stroke(width = innerStroke),
                    )
                    // 顶部与底部印章分隔横线
                    val topSep = this.size.height * 0.21f
                    val botSep = this.size.height * 0.79f
                    drawLine(ink.copy(alpha = 0.55f), Offset(innerInset + 6f, topSep), Offset(this.size.width - innerInset - 6f, topSep), innerStroke)
                    drawLine(ink.copy(alpha = 0.55f), Offset(innerInset + 6f, botSep), Offset(this.size.width - innerInset - 6f, botSep), innerStroke)
                }

                StampShapeStyle.OCTAGON -> {
                    val rOuter = min(this.size.width, this.size.height) * 0.49f - inset
                    val rInner = rOuter - this.size.minDimension * 0.048f
                    val outerPath = octagonPath(center, rOuter)
                    val innerPath = octagonPath(center, rInner)
                    drawPath(outerPath, inkSoft.copy(alpha = 0.07f))
                    drawPath(outerPath, ink, style = Stroke(width = outerStroke))
                    drawPath(innerPath, ink.copy(alpha = 0.72f), style = Stroke(width = innerStroke))
                    val botSep = center.y + rInner * 0.52f
                    drawLine(ink.copy(alpha = 0.58f), Offset(center.x - rInner * 0.66f, botSep), Offset(center.x + rInner * 0.66f, botSep), innerStroke)
                }
            }

            // 轻微斑驳印泥颗粒子，营造手工盖印触感
            val dotRng = Random(stamp.city.hashCode())
            repeat(12) {
                val angle = dotRng.nextDouble() * 2.0 * PI
                val dist = (0.36f + dotRng.nextFloat() * 0.12f) * this.size.minDimension
                drawCircle(
                    color = PassportPalette.PaperBase.copy(alpha = 0.45f),
                    radius = (0.8f + dotRng.nextFloat() * 1.1f),
                    center = Offset(
                        center.x + (cos(angle) * dist).toFloat(),
                        center.y + (sin(angle) * dist).toFloat(),
                    ),
                )
            }
        }

        // 2. 印章内部文字与地标图腾排布
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = if (compact) 12.dp else 14.dp,
                    vertical = if (compact) 10.dp else 12.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // 顶部：铁路印记与省简称
            Text(
                text = "★ 中国铁路 · $provinceCode ★",
                fontSize = if (compact) 7.5.sp else 8.5.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )

            // 中部：城市代表物图腾 + 城市名 + 风物小签
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                CityStampEmblem(
                    emblem = spec.emblem,
                    inkColor = ink,
                    modifier = Modifier.size(if (compact) 38.dp else 46.dp),
                )
                Text(
                    text = stamp.city,
                    fontSize = if (compact) 13.sp else 15.sp,
                    lineHeight = if (compact) 15.sp else 17.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = spec.motifLabel,
                    fontSize = if (compact) 8.sp else 9.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                    color = ink.copy(alpha = 0.78f),
                    maxLines = 1,
                )
            }

            // 底部：首次到达日期
            Text(
                text = stamp.formattedFirstDate,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) 8.5.sp else 9.5.sp,
                    lineHeight = 11.sp,
                    fontFeatureSettings = "tnum",
                    letterSpacing = 0.8.sp,
                ),
                fontWeight = FontWeight.ExtraBold,
                color = ink,
                maxLines = 1,
            )
        }
    }
}

private fun octagonPath(center: Offset, radius: Float): Path {
    val path = Path()
    for (i in 0 until 8) {
        val angle = (22.5 + i * 45.0) * PI / 180.0
        val x = center.x + (cos(angle) * radius).toFloat()
        val y = center.y + (sin(angle) * radius).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

@Composable
private fun EmptyStampPlaceholder(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Box(
                modifier = Modifier.size(136.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = PassportPalette.InkMuted.copy(alpha = 0.35f),
                        radius = size.minDimension * 0.46f,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
                        ),
                    )
                }
                CityStampEmblem(
                    emblem = StampEmblemType.HIGH_SPEED_BRIDGE,
                    inkColor = PassportPalette.InkMuted.copy(alpha = 0.42f),
                    modifier = Modifier.size(56.dp),
                )
            }
            Text(
                text = stringResource(R.string.passport_stamps_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PassportPalette.InkPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.passport_stamps_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = PassportPalette.InkSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
            )
        }
    }
}
