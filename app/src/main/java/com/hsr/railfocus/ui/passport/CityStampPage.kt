package com.hsr.railfocus.ui.passport

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.rememberBookPaper
import com.hsr.railfocus.ui.theme.rememberRailPressure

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
            val specs = remember(page.stamps) {
                page.stamps.map { CityStampCatalog.resolve(it.city, it.province) }
            }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                val positions = remember(constraints, specs, page.layoutSeed, page.arrangement) {
                    stampPlacements(
                        width = constraints.maxWidth,
                        height = constraints.maxHeight,
                        tilts = specs.map { it.tiltDegrees },
                        seed = page.layoutSeed,
                        arrangement = page.arrangement,
                        landscapeStamps = specs.indices.filterTo(mutableSetOf()) {
                            specs[it].shapeStyle == StampShapeStyle.STATION_PLATE
                        },
                    )
                }
                positions.forEachIndexed { index, position ->
                    val stamp = page.stamps[index]
                    CityPassportStampView(
                        stamp = stamp,
                        spec = specs[index],
                        position = position,
                        onClick = { onStampClick(stamp) },
                    )
                }
            }
        }
    }
}

/**
 * 单枚铁路城市纪念章：
 * - 章框、刻线与印文按各自的版式对齐
 * - 顶部：中国铁路 · 省份简称
 * - 中部：城市特色代表物矢量图腾 + 城市名称 + 四字风物铭文
 * - 底部：首次到达该城市的日期（YYYY.MM.DD）
 */
@Composable
private fun CityPassportStampView(
    stamp: VisitedCityStamp,
    spec: CityStampSpec,
    position: StampPlacement,
    onClick: () -> Unit,
) {
    if (position.width <= 0 || position.height <= 0) return
    val width = with(LocalDensity.current) { position.width.toDp() }
    val height = with(LocalDensity.current) { position.height.toDp() }
    val interactionSource = remember { MutableInteractionSource() }
    val pressure = rememberRailPressure(interactionSource)
    val ink = spec.inkColor.copy(alpha = 0.94f)
    val grain = rememberBookPaper()

    Box(
        modifier = Modifier
            .offset { IntOffset(position.x, position.y) }
            .size(width, height)
            .graphicsLayer { rotationZ = spec.tiltDegrees }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .graphicsLayer {
                // 章面按下时略压扁、摊宽，松开按原倾角回弹，外层命中区始终不动。
                val amount = pressure.value
                scaleX = 1f + 0.024f * amount
                scaleY = 1f - 0.078f * amount
                rotationZ = -spec.tiltDegrees * 0.16f * amount
            },
        contentAlignment = Alignment.Center,
    ) {
        // 横章仅用印版的中央条带，触控区域和旋转中心仍按真实章面计算。
        val printDensity = remember(position.width) { Density(position.width / StampSide, fontScale = 1f) }
        Box(Modifier.requiredSize(width)) {
            Canvas(Modifier.fillMaxSize().inkTransfer(grain, stamp.city.hashCode())) {
                drawStampFrame(spec.shapeStyle, ink)
            }
            CompositionLocalProvider(LocalDensity provides printDensity) {
                StampImprint(stamp, spec, ink)
            }
        }
    }
}

// 印版接触不到纸纤维的凹处。只从独立的章框层扣掉墨量，文字、反白日期和纸面不受蒙版影响。
private val dryInkMask = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f,
            6f, 0f, 0f, 0f, -888f,
        ),
    ),
)

private fun Modifier.inkTransfer(paper: ImageBitmap, seed: Int) = graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
}.drawWithCache {
    // 不同城市取样位置不同，同一枚印章在旋转、按压及翻页后保留原来的缺墨位置。
    val side = minOf(paper.width, paper.height) / 3
    val offset = IntOffset(seed.mod(paper.width - side), (seed * 31).mod(paper.height - side))
    val area = IntSize(side, side)
    val target = IntSize(size.width.toInt(), size.height.toInt())
    onDrawWithContent {
        drawContent()
        drawImage(
            paper, srcOffset = offset, srcSize = area, dstSize = target,
            alpha = 0.84f, colorFilter = dryInkMask, blendMode = BlendMode.DstOut,
        )
    }
}

// 详情页沿用所点章的实际印版，而非换成一枚通用图标。印文属于
// 装饰身份标记，标题与首次到达日期才由读屏读取。
@Composable
internal fun CityStampPreview(stamp: VisitedCityStamp, spec: CityStampSpec, modifier: Modifier = Modifier) {
    val ink = spec.inkColor.copy(alpha = 0.94f)
    val grain = rememberBookPaper()
    BoxWithConstraints(modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        val stampWidth = minOf(maxWidth, maxHeight)
        val density = LocalDensity.current
        val printDensity = remember(stampWidth, density) { Density(with(density) { stampWidth.toPx() } / StampSide, fontScale = 1f) }
        Box(Modifier.size(stampWidth)) {
            Canvas(Modifier.fillMaxSize().inkTransfer(grain, stamp.city.hashCode())) {
                drawStampFrame(spec.shapeStyle, ink)
            }
            CompositionLocalProvider(LocalDensity provides printDensity) {
                StampImprint(stamp, spec, ink)
            }
        }
    }
}

@Composable
private fun StampImprint(stamp: VisitedCityStamp, spec: CityStampSpec, ink: Color) {
    val layout = remember(spec.shapeStyle, stamp.city) {
        spec.shapeStyle.imprintLayout(longName = stamp.city.length > 5)
    }
    fun Modifier.at(x: Int, y: Int) = absoluteOffset((x - StampSide / 2).dp, (y - StampSide / 2).dp)
    val provinceCode = CityStampCatalog.provinceCode(stamp.province)
    val date = remember(stamp.firstArrivalTimeMillis) { stamp.formattedFirstDate }
    val imprint = TextStyle(color = ink, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)

    // 分别对齐章框的上下栏，长城市名只在自己的区域内缩排，不移动图案、铭文和日期。
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BasicText(
            text = if (spec.shapeStyle == StampShapeStyle.TICKET_RECT) {
                "★ 中国铁路 · $provinceCode ★"
            } else {
                "中国铁路 · $provinceCode"
            },
            modifier = Modifier.at(layout.headerX, layout.headerY),
            style = imprint.copy(
                color = if (layout.reverseHeader) PassportPalette.PaperBase else ink,
                fontSize = 9.sp,
                letterSpacing = 0.6.sp,
            ),
            maxLines = 1,
        )
        CityStampEmblem(
            emblem = spec.emblem,
            inkColor = if (layout.reverseEmblem) PassportPalette.PaperBase else ink,
            modifier = Modifier
                .at(layout.emblemX, layout.emblemY)
                .size(layout.emblemSize.dp),
        )
        BasicText(
            text = stamp.city,
            modifier = Modifier.width(layout.cityWidth.dp).at(layout.cityX, layout.cityY),
            style = imprint.copy(
                color = if (layout.reverseCity) PassportPalette.PaperBase else ink,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.5.sp,
            ),
            autoSize = TextAutoSize.StepBased(6.sp, 18.sp, 0.5.sp),
            maxLines = 1,
        )
        BasicText(
            text = spec.motifLabel,
            modifier = Modifier.at(layout.motifX, layout.motifY),
            style = imprint.copy(
                color = ink.copy(alpha = 0.78f),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
            ),
            maxLines = 1,
        )
        BasicText(
            text = date,
            modifier = Modifier.at(layout.dateX, layout.dateY),
            style = imprint.copy(
                color = if (layout.reverseDate) PassportPalette.PaperBase else ink,
                fontSize = 10.5.sp,
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun EmptyStampPlaceholder(modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val diameter = minOf(136.dp, maxWidth * 0.65f, maxHeight * 0.35f)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        ) {
            Box(
                modifier = Modifier.size(diameter),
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
                    modifier = Modifier.size(diameter * 0.41f),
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
