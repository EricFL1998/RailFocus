package com.hsr.railfocus.ui.passport

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 城市特色代表物矢量印章绘制组件：
 * 以木刻/铁道纪念章线条风格绘制 30 种中国城市经典地标与风物。
 */
@Composable
fun CityStampEmblem(
    emblem: StampEmblemType,
    inkColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val sw = (size.minDimension * 0.048f).coerceAtLeast(1.4f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val softFill = inkColor.copy(alpha = 0.14f)

        when (emblem) {
            StampEmblemType.TEMPLE_OF_HEAVEN -> drawTempleOfHeaven(inkColor, softFill, stroke)
            StampEmblemType.ORIENTAL_PEARL -> drawOrientalPearl(inkColor, softFill, stroke)
            StampEmblemType.CANTON_TOWER -> drawCantonTower(inkColor, softFill, stroke)
            StampEmblemType.PANDA -> drawPanda(inkColor, softFill, stroke)
            StampEmblemType.WEST_LAKE_PAGODA -> drawWestLakePagoda(inkColor, softFill, stroke)
            StampEmblemType.TERRACOTTA_PAGODA -> drawWildGoosePagoda(inkColor, softFill, stroke)
            StampEmblemType.YELLOW_CRANE_TOWER -> drawYellowCraneTower(inkColor, softFill, stroke)
            StampEmblemType.HONGYA_STILT_HOUSE -> drawHongyaStiltHouse(inkColor, softFill, stroke)
            StampEmblemType.ZHONGSHAN_GATE -> drawCityGate(inkColor, softFill, stroke)
            StampEmblemType.SUZHOU_GARDEN -> drawSuzhouGarden(inkColor, softFill, stroke)
            StampEmblemType.TIANJIN_EYE -> drawTianjinEye(inkColor, softFill, stroke)
            StampEmblemType.SHENZHEN_SKYLINE -> drawShenzhenSkyline(inkColor, softFill, stroke)
            StampEmblemType.ST_SOPHIA_DOME -> drawStSophiaDome(inkColor, softFill, stroke)
            StampEmblemType.KARST_PEAKS -> drawKarstPeaks(inkColor, softFill, stroke)
            StampEmblemType.POTALA_PALACE -> drawPotalaPalace(inkColor, softFill, stroke)
            StampEmblemType.SNOW_LOTUS_TIANSHAN -> drawTianshanPeaks(inkColor, softFill, stroke)
            StampEmblemType.COCONUT_PALM -> drawCoconutPalm(inkColor, softFill, stroke)
            StampEmblemType.LIGHTHOUSE_SAIL -> drawLighthouseSail(inkColor, softFill, stroke)
            StampEmblemType.TENGWANG_PAVILION -> drawTengwangPavilion(inkColor, softFill, stroke)
            StampEmblemType.PORCELAIN_VASE -> drawPorcelainVase(inkColor, softFill, stroke)
            StampEmblemType.GRASSLAND_YURT -> drawGrasslandYurt(inkColor, softFill, stroke)
            StampEmblemType.DESERT_CAMEL -> drawDesertCamel(inkColor, softFill, stroke)
            StampEmblemType.PINE_MOUNTAIN -> drawPineMountain(inkColor, softFill, stroke)
            StampEmblemType.LOTUS_SPRING -> drawLotusSpring(inkColor, softFill, stroke)
            StampEmblemType.ANCIENT_COURTYARD -> drawAncientPailou(inkColor, softFill, stroke)
            StampEmblemType.BRIDGE_HARBOR -> drawBridgeHarbor(inkColor, softFill, stroke)
            StampEmblemType.INDUSTRIAL_STEAM_LOCO -> drawSteamLoco(inkColor, softFill, stroke)
            StampEmblemType.BAMBOO_TEA -> drawBambooTea(inkColor, softFill, stroke)
            StampEmblemType.RIVER_WATERFALL -> drawWaterfall(inkColor, softFill, stroke)
            StampEmblemType.HIGH_SPEED_BRIDGE -> drawHighSpeedBridge(inkColor, softFill, stroke)
        }
    }
}

private fun DrawScope.drawTempleOfHeaven(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 顶部宝顶
    drawLine(ink, Offset(cx, h * 0.08f), Offset(cx, h * 0.19f), stroke.width)
    drawCircle(ink, radius = w * 0.035f, center = Offset(cx, h * 0.14f))
    // 三重攒尖檐
    val tiers = listOf(
        Triple(0.19f, 0.34f, 0.22f),
        Triple(0.36f, 0.50f, 0.31f),
        Triple(0.52f, 0.66f, 0.40f),
    )
    tiers.forEach { (topY, botY, halfW) ->
        val p = Path().apply {
            moveTo(cx, h * topY)
            quadraticTo(cx + w * halfW * 0.55f, h * ((topY + botY) * 0.52f), cx + w * halfW, h * botY)
            lineTo(cx - w * halfW, h * botY)
            quadraticTo(cx - w * halfW * 0.55f, h * ((topY + botY) * 0.52f), cx, h * topY)
            close()
        }
        drawPath(p, fill)
        drawPath(p, ink, style = stroke)
    }
    // 殿柱
    val colTop = h * 0.66f
    val colBot = h * 0.78f
    listOf(-0.22f, -0.08f, 0.08f, 0.22f).forEach { dx ->
        drawLine(ink, Offset(cx + w * dx, colTop), Offset(cx + w * dx, colBot), stroke.width * 0.9f)
    }
    // 汉白玉三层圆坛基座
    drawLine(ink, Offset(w * 0.14f, h * 0.78f), Offset(w * 0.86f, h * 0.78f), stroke.width)
    drawLine(ink, Offset(w * 0.09f, h * 0.86f), Offset(w * 0.91f, h * 0.86f), stroke.width)
    drawLine(ink, Offset(w * 0.05f, h * 0.93f), Offset(w * 0.95f, h * 0.93f), stroke.width)
}

private fun DrawScope.drawOrientalPearl(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 天线针尖
    drawLine(ink, Offset(cx, h * 0.06f), Offset(cx, h * 0.28f), stroke.width)
    // 顶小球
    drawCircle(fill, radius = w * 0.055f, center = Offset(cx, h * 0.28f))
    drawCircle(ink, radius = w * 0.055f, center = Offset(cx, h * 0.28f), style = stroke)
    // 上球
    drawCircle(fill, radius = w * 0.11f, center = Offset(cx, h * 0.42f))
    drawCircle(ink, radius = w * 0.11f, center = Offset(cx, h * 0.42f), style = stroke)
    // 塔身双柱
    drawLine(ink, Offset(cx - w * 0.045f, h * 0.52f), Offset(cx - w * 0.045f, h * 0.64f), stroke.width)
    drawLine(ink, Offset(cx + w * 0.045f, h * 0.52f), Offset(cx + w * 0.045f, h * 0.64f), stroke.width)
    // 下大球
    drawCircle(fill, radius = w * 0.155f, center = Offset(cx, h * 0.72f))
    drawCircle(ink, radius = w * 0.155f, center = Offset(cx, h * 0.72f), style = stroke)
    // 三角斜撑基座
    drawLine(ink, Offset(cx - w * 0.12f, h * 0.80f), Offset(cx - w * 0.30f, h * 0.94f), stroke.width)
    drawLine(ink, Offset(cx + w * 0.12f, h * 0.80f), Offset(cx + w * 0.30f, h * 0.94f), stroke.width)
    drawLine(ink, Offset(cx, h * 0.87f), Offset(cx, h * 0.94f), stroke.width)
    drawLine(ink, Offset(w * 0.14f, h * 0.94f), Offset(w * 0.86f, h * 0.94f), stroke.width)
}

private fun DrawScope.drawCantonTower(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 发射天线
    drawLine(ink, Offset(cx, h * 0.05f), Offset(cx, h * 0.26f), stroke.width)
    // 双曲面小蛮腰外廓
    val body = Path().apply {
        moveTo(cx - w * 0.13f, h * 0.26f)
        quadraticTo(cx - w * 0.04f, h * 0.54f, cx - w * 0.22f, h * 0.92f)
        lineTo(cx + w * 0.22f, h * 0.92f)
        quadraticTo(cx + w * 0.04f, h * 0.54f, cx + w * 0.13f, h * 0.26f)
        close()
    }
    drawPath(body, fill)
    drawPath(body, ink, style = stroke)
    // 斜交钢网纹理
    drawLine(ink, Offset(cx - w * 0.10f, h * 0.34f), Offset(cx + w * 0.14f, h * 0.74f), stroke.width * 0.7f)
    drawLine(ink, Offset(cx + w * 0.10f, h * 0.34f), Offset(cx - w * 0.14f, h * 0.74f), stroke.width * 0.7f)
    drawLine(ink, Offset(cx - w * 0.09f, h * 0.56f), Offset(cx + w * 0.18f, h * 0.88f), stroke.width * 0.7f)
    drawLine(ink, Offset(cx + w * 0.09f, h * 0.56f), Offset(cx - w * 0.18f, h * 0.88f), stroke.width * 0.7f)
    drawLine(ink, Offset(w * 0.18f, h * 0.92f), Offset(w * 0.82f, h * 0.92f), stroke.width)
}

private fun DrawScope.drawPanda(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.54f
    // 圆耳朵
    drawCircle(ink, radius = w * 0.13f, center = Offset(cx - w * 0.24f, cy - h * 0.25f))
    drawCircle(ink, radius = w * 0.13f, center = Offset(cx + w * 0.24f, cy - h * 0.25f))
    // 头部轮廓
    drawOval(fill, topLeft = Offset(cx - w * 0.33f, cy - h * 0.28f), size = Size(w * 0.66f, h * 0.58f))
    drawOval(ink, topLeft = Offset(cx - w * 0.33f, cy - h * 0.28f), size = Size(w * 0.66f, h * 0.58f), style = stroke)
    // 黑眼圈
    drawOval(ink, topLeft = Offset(cx - w * 0.23f, cy - h * 0.09f), size = Size(w * 0.16f, h * 0.14f))
    drawOval(ink, topLeft = Offset(cx + w * 0.07f, cy - h * 0.09f), size = Size(w * 0.16f, h * 0.14f))
    // 高光小眼珠
    drawCircle(PassportPalette.PaperBase, radius = w * 0.028f, center = Offset(cx - w * 0.14f, cy - h * 0.02f))
    drawCircle(PassportPalette.PaperBase, radius = w * 0.028f, center = Offset(cx + w * 0.14f, cy - h * 0.02f))
    // 鼻尖与微笑
    drawOval(ink, topLeft = Offset(cx - w * 0.055f, cy + h * 0.07f), size = Size(w * 0.11f, h * 0.065f))
    val smile = Path().apply {
        moveTo(cx - w * 0.09f, cy + h * 0.17f)
        quadraticTo(cx, cy + h * 0.22f, cx + w * 0.09f, cy + h * 0.17f)
    }
    drawPath(smile, ink, style = stroke)
}

private fun DrawScope.drawWestLakePagoda(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    drawLine(ink, Offset(cx, h * 0.09f), Offset(cx, h * 0.18f), stroke.width)
    // 五层雷峰塔
    for (i in 0 until 5) {
        val y = h * (0.20f + i * 0.11f)
        val halfW = w * (0.11f + i * 0.045f)
        val eave = Path().apply {
            moveTo(cx - halfW, y + h * 0.06f)
            quadraticTo(cx, y - h * 0.02f, cx + halfW, y + h * 0.06f)
            close()
        }
        drawPath(eave, fill)
        drawPath(eave, ink, style = stroke)
    }
    // 西湖断桥拱影与水波
    val bridge = Path().apply {
        moveTo(w * 0.08f, h * 0.84f)
        quadraticTo(cx, h * 0.68f, w * 0.92f, h * 0.84f)
    }
    drawPath(bridge, ink, style = stroke)
    drawLine(ink, Offset(w * 0.16f, h * 0.91f), Offset(w * 0.84f, h * 0.91f), stroke.width * 0.85f)
}

private fun DrawScope.drawWildGoosePagoda(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 七层大雁塔方形逐层内收
    for (i in 0 until 6) {
        val topY = h * (0.14f + i * 0.115f)
        val layerH = h * 0.10f
        val halfW = w * (0.11f + i * 0.036f)
        drawRect(fill, topLeft = Offset(cx - halfW, topY), size = Size(halfW * 2f, layerH))
        drawRect(ink, topLeft = Offset(cx - halfW, topY), size = Size(halfW * 2f, layerH), style = stroke)
        // 挑檐短线
        drawLine(ink, Offset(cx - halfW - w * 0.03f, topY), Offset(cx + halfW + w * 0.03f, topY), stroke.width)
    }
    drawLine(ink, Offset(w * 0.12f, h * 0.86f), Offset(w * 0.88f, h * 0.86f), stroke.width)
    drawLine(ink, Offset(w * 0.08f, h * 0.93f), Offset(w * 0.92f, h * 0.93f), stroke.width)
}

private fun DrawScope.drawYellowCraneTower(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 顶部葫芦宝顶
    drawLine(ink, Offset(cx, h * 0.08f), Offset(cx, h * 0.18f), stroke.width)
    // 三层飞檐翘角
    val levels = listOf(
        Triple(0.20f, 0.34f, 0.22f),
        Triple(0.38f, 0.54f, 0.33f),
        Triple(0.58f, 0.74f, 0.43f),
    )
    levels.forEach { (topY, botY, hw) ->
        val p = Path().apply {
            moveTo(cx - w * hw, h * botY - h * 0.03f)
            quadraticTo(cx - w * hw * 0.5f, h * botY, cx, h * topY)
            quadraticTo(cx + w * hw * 0.5f, h * botY, cx + w * hw, h * botY - h * 0.03f)
            lineTo(cx + w * hw * 0.76f, h * botY + h * 0.03f)
            lineTo(cx - w * hw * 0.76f, h * botY + h * 0.03f)
            close()
        }
        drawPath(p, fill)
        drawPath(p, ink, style = stroke)
    }
    drawRect(fill, topLeft = Offset(cx - w * 0.26f, h * 0.77f), size = Size(w * 0.52f, h * 0.14f))
    drawRect(ink, topLeft = Offset(cx - w * 0.26f, h * 0.77f), size = Size(w * 0.52f, h * 0.14f), style = stroke)
    // 右上角飞鹤一笔
    val crane = Path().apply {
        moveTo(w * 0.70f, h * 0.20f)
        quadraticTo(w * 0.77f, h * 0.13f, w * 0.83f, h * 0.19f)
        quadraticTo(w * 0.88f, h * 0.14f, w * 0.94f, h * 0.18f)
    }
    drawPath(crane, ink, style = stroke)
}

private fun DrawScope.drawHongyaStiltHouse(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // 依山叠建的三层吊脚楼
    val rows = listOf(
        Triple(0.20f, 0.22f, 0.78f),
        Triple(0.42f, 0.14f, 0.86f),
        Triple(0.64f, 0.10f, 0.90f),
    )
    rows.forEach { (y, left, right) ->
        val roof = Path().apply {
            moveTo(w * (left - 0.04f), h * (y + 0.06f))
            quadraticTo(w * ((left + right) * 0.5f), h * (y - 0.04f), w * (right + 0.04f), h * (y + 0.06f))
        }
        drawPath(roof, ink, style = stroke)
        drawRect(fill, topLeft = Offset(w * left, h * (y + 0.06f)), size = Size(w * (right - left), h * 0.14f))
        drawRect(ink, topLeft = Offset(w * left, h * (y + 0.06f)), size = Size(w * (right - left), h * 0.14f), style = stroke)
    }
    // 底部悬空木桩与嘉陵江波
    for (i in 0..4) {
        val x = w * (0.18f + i * 0.16f)
        drawLine(ink, Offset(x, h * 0.84f), Offset(x, h * 0.93f), stroke.width)
    }
    drawLine(ink, Offset(w * 0.08f, h * 0.93f), Offset(w * 0.92f, h * 0.93f), stroke.width)
}

private fun DrawScope.drawCityGate(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 城楼屋顶
    val roof = Path().apply {
        moveTo(w * 0.18f, h * 0.36f)
        quadraticTo(cx, h * 0.14f, w * 0.82f, h * 0.36f)
        close()
    }
    drawPath(roof, fill)
    drawPath(roof, ink, style = stroke)
    // 城墙与垛口
    drawRect(fill, topLeft = Offset(w * 0.14f, h * 0.44f), size = Size(w * 0.72f, h * 0.48f))
    drawRect(ink, topLeft = Offset(w * 0.14f, h * 0.44f), size = Size(w * 0.72f, h * 0.48f), style = stroke)
    // 拱形城门洞
    val arch = Path().apply {
        moveTo(cx - w * 0.15f, h * 0.92f)
        lineTo(cx - w * 0.15f, h * 0.68f)
        arcTo(
            rect = Rect(cx - w * 0.15f, h * 0.56f, cx + w * 0.15f, h * 0.80f),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false,
        )
        lineTo(cx + w * 0.15f, h * 0.92f)
    }
    drawPath(arch, PassportPalette.PaperBase)
    drawPath(arch, ink, style = stroke)
}

private fun DrawScope.drawSuzhouGarden(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 粉墙黛瓦屋脊
    val eave = Path().apply {
        moveTo(w * 0.08f, h * 0.28f)
        quadraticTo(cx, h * 0.10f, w * 0.92f, h * 0.28f)
    }
    drawPath(eave, ink, style = stroke)
    // 月洞门大圆
    drawCircle(fill, radius = w * 0.30f, center = Offset(cx, h * 0.60f))
    drawCircle(ink, radius = w * 0.30f, center = Offset(cx, h * 0.60f), style = stroke)
    // 门内小拱桥与垂柳
    val bridge = Path().apply {
        moveTo(cx - w * 0.24f, h * 0.74f)
        quadraticTo(cx, h * 0.56f, cx + w * 0.24f, h * 0.74f)
    }
    drawPath(bridge, ink, style = stroke)
    drawLine(ink, Offset(cx - w * 0.14f, h * 0.34f), Offset(cx - w * 0.08f, h * 0.52f), stroke.width * 0.8f)
    drawLine(ink, Offset(cx - w * 0.04f, h * 0.32f), Offset(cx + w * 0.02f, h * 0.48f), stroke.width * 0.8f)
}

private fun DrawScope.drawTianjinEye(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.44f
    val r = w * 0.31f
    drawCircle(fill, radius = r, center = Offset(cx, cy))
    drawCircle(ink, radius = r, center = Offset(cx, cy), style = stroke)
    drawCircle(ink, radius = r * 0.22f, center = Offset(cx, cy), style = stroke)
    for (i in 0 until 8) {
        val rad = i * PI / 4.0
        drawLine(
            ink,
            Offset(cx + (cos(rad) * r * 0.22f).toFloat(), cy + (sin(rad) * r * 0.22f).toFloat()),
            Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat()),
            stroke.width * 0.75f,
        )
    }
    // 永乐桥双拱支柱
    drawLine(ink, Offset(cx - w * 0.14f, cy + r * 0.4f), Offset(cx - w * 0.24f, h * 0.88f), stroke.width)
    drawLine(ink, Offset(cx + w * 0.14f, cy + r * 0.4f), Offset(cx + w * 0.24f, h * 0.88f), stroke.width)
    drawLine(ink, Offset(w * 0.08f, h * 0.88f), Offset(w * 0.92f, h * 0.88f), stroke.width)
}

private fun DrawScope.drawShenzhenSkyline(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 春笋主塔
    val bamboo = Path().apply {
        moveTo(cx, h * 0.09f)
        quadraticTo(cx + w * 0.15f, h * 0.42f, cx + w * 0.12f, h * 0.92f)
        lineTo(cx - w * 0.12f, h * 0.92f)
        quadraticTo(cx - w * 0.15f, h * 0.42f, cx, h * 0.09f)
        close()
    }
    drawPath(bamboo, fill)
    drawPath(bamboo, ink, style = stroke)
    // 两侧现代高楼
    drawRect(fill, topLeft = Offset(w * 0.15f, h * 0.44f), size = Size(w * 0.16f, h * 0.48f))
    drawRect(ink, topLeft = Offset(w * 0.15f, h * 0.44f), size = Size(w * 0.16f, h * 0.48f), style = stroke)
    drawRect(fill, topLeft = Offset(w * 0.69f, h * 0.36f), size = Size(w * 0.16f, h * 0.56f))
    drawRect(ink, topLeft = Offset(w * 0.69f, h * 0.36f), size = Size(w * 0.16f, h * 0.56f), style = stroke)
    drawLine(ink, Offset(w * 0.08f, h * 0.92f), Offset(w * 0.92f, h * 0.92f), stroke.width)
}

private fun DrawScope.drawStSophiaDome(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 洋葱头主穹顶
    drawLine(ink, Offset(cx, h * 0.07f), Offset(cx, h * 0.18f), stroke.width)
    val dome = Path().apply {
        moveTo(cx, h * 0.16f)
        cubicTo(cx + w * 0.24f, h * 0.28f, cx + w * 0.22f, h * 0.44f, cx + w * 0.14f, h * 0.50f)
        lineTo(cx - w * 0.14f, h * 0.50f)
        cubicTo(cx - w * 0.22f, h * 0.44f, cx - w * 0.24f, h * 0.28f, cx, h * 0.16f)
        close()
    }
    drawPath(dome, fill)
    drawPath(dome, ink, style = stroke)
    // 教堂主体与拱门
    drawRect(fill, topLeft = Offset(w * 0.20f, h * 0.50f), size = Size(w * 0.60f, h * 0.42f))
    drawRect(ink, topLeft = Offset(w * 0.20f, h * 0.50f), size = Size(w * 0.60f, h * 0.42f), style = stroke)
    drawArc(
        ink,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(cx - w * 0.10f, h * 0.66f),
        size = Size(w * 0.20f, h * 0.26f),
        style = stroke,
    )
}

private fun DrawScope.drawKarstPeaks(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val peaks = Path().apply {
        moveTo(w * 0.06f, h * 0.78f)
        quadraticTo(w * 0.22f, h * 0.22f, w * 0.36f, h * 0.78f)
        quadraticTo(w * 0.52f, h * 0.12f, w * 0.68f, h * 0.78f)
        quadraticTo(w * 0.82f, h * 0.30f, w * 0.94f, h * 0.78f)
        close()
    }
    drawPath(peaks, fill)
    drawPath(peaks, ink, style = stroke)
    // 漓江扁舟与水波
    val boat = Path().apply {
        moveTo(w * 0.30f, h * 0.85f)
        quadraticTo(w * 0.50f, h * 0.93f, w * 0.70f, h * 0.85f)
    }
    drawPath(boat, ink, style = stroke)
    drawLine(ink, Offset(w * 0.14f, h * 0.92f), Offset(w * 0.86f, h * 0.92f), stroke.width * 0.8f)
}

private fun DrawScope.drawPotalaPalace(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // 玛布日山台地与层叠宫殿
    val hill = Path().apply {
        moveTo(w * 0.06f, h * 0.92f)
        lineTo(w * 0.22f, h * 0.58f)
        lineTo(w * 0.78f, h * 0.58f)
        lineTo(w * 0.94f, h * 0.92f)
        close()
    }
    drawPath(hill, fill)
    drawPath(hill, ink, style = stroke)
    // 红宫与白宫梯形建筑群
    val mainPalace = Path().apply {
        moveTo(w * 0.28f, h * 0.58f)
        lineTo(w * 0.33f, h * 0.24f)
        lineTo(w * 0.67f, h * 0.24f)
        lineTo(w * 0.72f, h * 0.58f)
        close()
    }
    drawPath(mainPalace, fill)
    drawPath(mainPalace, ink, style = stroke)
    // 金顶檐线
    drawLine(ink, Offset(w * 0.29f, h * 0.24f), Offset(w * 0.71f, h * 0.24f), stroke.width * 1.2f)
    drawLine(ink, Offset(w * 0.38f, h * 0.38f), Offset(w * 0.62f, h * 0.38f), stroke.width * 0.8f)
    drawLine(ink, Offset(w * 0.34f, h * 0.48f), Offset(w * 0.66f, h * 0.48f), stroke.width * 0.8f)
}

private fun DrawScope.drawTianshanPeaks(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val mtn = Path().apply {
        moveTo(w * 0.06f, h * 0.88f)
        lineTo(w * 0.32f, h * 0.32f)
        lineTo(w * 0.48f, h * 0.56f)
        lineTo(w * 0.66f, h * 0.20f)
        lineTo(w * 0.94f, h * 0.88f)
        close()
    }
    drawPath(mtn, fill)
    drawPath(mtn, ink, style = stroke)
    // 雪线折痕
    drawLine(ink, Offset(w * 0.56f, h * 0.40f), Offset(w * 0.64f, h * 0.46f), stroke.width * 0.85f)
    drawLine(ink, Offset(w * 0.64f, h * 0.46f), Offset(w * 0.75f, h * 0.42f), stroke.width * 0.85f)
    // 弯月
    drawArc(
        ink,
        startAngle = 35f,
        sweepAngle = 210f,
        useCenter = false,
        topLeft = Offset(w * 0.16f, h * 0.12f),
        size = Size(w * 0.18f, h * 0.18f),
        style = stroke,
    )
}

private fun DrawScope.drawCoconutPalm(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // 弯曲椰树干
    val trunk = Path().apply {
        moveTo(w * 0.38f, h * 0.84f)
        quadraticTo(w * 0.44f, h * 0.54f, w * 0.52f, h * 0.30f)
    }
    drawPath(trunk, ink, style = Stroke(width = stroke.width * 1.4f, cap = StrokeCap.Round))
    // 辐射椰叶
    val top = Offset(w * 0.52f, h * 0.30f)
    val leaves = listOf(
        Offset(w * 0.18f, h * 0.24f),
        Offset(w * 0.26f, h * 0.12f),
        Offset(w * 0.56f, h * 0.08f),
        Offset(w * 0.82f, h * 0.18f),
        Offset(w * 0.84f, h * 0.38f),
    )
    leaves.forEach { end ->
        val leaf = Path().apply {
            moveTo(top.x, top.y)
            quadraticTo((top.x + end.x) * 0.5f, minOf(top.y, end.y) - h * 0.08f, end.x, end.y)
        }
        drawPath(leaf, ink, style = stroke)
    }
    // 朝阳与海浪
    drawCircle(fill, radius = w * 0.10f, center = Offset(w * 0.76f, h * 0.62f))
    drawCircle(ink, radius = w * 0.10f, center = Offset(w * 0.76f, h * 0.62f), style = stroke)
    val wave = Path().apply {
        moveTo(w * 0.10f, h * 0.86f)
        quadraticTo(w * 0.30f, h * 0.78f, w * 0.50f, h * 0.86f)
        quadraticTo(w * 0.70f, h * 0.94f, w * 0.90f, h * 0.86f)
    }
    drawPath(wave, ink, style = stroke)
}

private fun DrawScope.drawLighthouseSail(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // 左侧灯塔
    val tower = Path().apply {
        moveTo(w * 0.24f, h * 0.84f)
        lineTo(w * 0.29f, h * 0.28f)
        lineTo(w * 0.41f, h * 0.28f)
        lineTo(w * 0.46f, h * 0.84f)
        close()
    }
    drawPath(tower, fill)
    drawPath(tower, ink, style = stroke)
    drawCircle(ink, radius = w * 0.055f, center = Offset(w * 0.35f, h * 0.22f), style = stroke)
    // 右侧风帆
    val sail = Path().apply {
        moveTo(w * 0.68f, h * 0.34f)
        lineTo(w * 0.86f, h * 0.76f)
        lineTo(w * 0.56f, h * 0.76f)
        close()
    }
    drawPath(sail, fill)
    drawPath(sail, ink, style = stroke)
    drawLine(ink, Offset(w * 0.10f, h * 0.86f), Offset(w * 0.90f, h * 0.86f), stroke.width)
}

private fun DrawScope.drawTengwangPavilion(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 双层歇山飞檐阁楼
    val topRoof = Path().apply {
        moveTo(w * 0.20f, h * 0.36f)
        quadraticTo(cx, h * 0.12f, w * 0.80f, h * 0.36f)
        close()
    }
    drawPath(topRoof, fill)
    drawPath(topRoof, ink, style = stroke)
    val midRoof = Path().apply {
        moveTo(w * 0.10f, h * 0.62f)
        quadraticTo(cx, h * 0.44f, w * 0.90f, h * 0.62f)
        close()
    }
    drawPath(midRoof, fill)
    drawPath(midRoof, ink, style = stroke)
    // 台基
    drawRect(fill, topLeft = Offset(w * 0.20f, h * 0.62f), size = Size(w * 0.60f, h * 0.26f))
    drawRect(ink, topLeft = Offset(w * 0.20f, h * 0.62f), size = Size(w * 0.60f, h * 0.26f), style = stroke)
    drawLine(ink, Offset(w * 0.12f, h * 0.90f), Offset(w * 0.88f, h * 0.90f), stroke.width)
}

private fun DrawScope.drawPorcelainVase(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val vase = Path().apply {
        moveTo(cx - w * 0.14f, h * 0.14f)
        lineTo(cx + w * 0.14f, h * 0.14f)
        cubicTo(cx + w * 0.08f, h * 0.28f, cx + w * 0.30f, h * 0.40f, cx + w * 0.26f, h * 0.64f)
        cubicTo(cx + w * 0.22f, h * 0.80f, cx + w * 0.14f, h * 0.88f, cx + w * 0.16f, h * 0.92f)
        lineTo(cx - w * 0.16f, h * 0.92f)
        cubicTo(cx - w * 0.14f, h * 0.88f, cx - w * 0.22f, h * 0.80f, cx - w * 0.26f, h * 0.64f)
        cubicTo(cx - w * 0.30f, h * 0.40f, cx - w * 0.08f, h * 0.28f, cx - w * 0.14f, h * 0.14f)
        close()
    }
    drawPath(vase, fill)
    drawPath(vase, ink, style = stroke)
    // 青花缠枝腰线
    drawLine(ink, Offset(cx - w * 0.22f, h * 0.50f), Offset(cx + w * 0.22f, h * 0.50f), stroke.width * 0.85f)
    drawLine(ink, Offset(cx - w * 0.22f, h * 0.66f), Offset(cx + w * 0.22f, h * 0.66f), stroke.width * 0.85f)
    drawCircle(ink, radius = w * 0.045f, center = Offset(cx, h * 0.58f), style = stroke)
}

private fun DrawScope.drawGrasslandYurt(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 蒙古包穹顶
    val dome = Path().apply {
        moveTo(w * 0.16f, h * 0.56f)
        quadraticTo(cx, h * 0.18f, w * 0.84f, h * 0.56f)
        close()
    }
    drawPath(dome, fill)
    drawPath(dome, ink, style = stroke)
    drawRect(fill, topLeft = Offset(w * 0.18f, h * 0.56f), size = Size(w * 0.64f, h * 0.30f))
    drawRect(ink, topLeft = Offset(w * 0.18f, h * 0.56f), size = Size(w * 0.64f, h * 0.30f), style = stroke)
    // 拱门
    drawRect(ink, topLeft = Offset(cx - w * 0.08f, h * 0.66f), size = Size(w * 0.16f, h * 0.20f), style = stroke)
    // 草原起伏线
    val hill = Path().apply {
        moveTo(w * 0.06f, h * 0.90f)
        quadraticTo(cx, h * 0.82f, w * 0.94f, h * 0.90f)
    }
    drawPath(hill, ink, style = stroke)
}

private fun DrawScope.drawDesertCamel(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // 落日
    drawCircle(fill, radius = w * 0.11f, center = Offset(w * 0.76f, h * 0.24f))
    drawCircle(ink, radius = w * 0.11f, center = Offset(w * 0.76f, h * 0.24f), style = stroke)
    // 双峰驼轮廓
    val camel = Path().apply {
        moveTo(w * 0.18f, h * 0.78f)
        lineTo(w * 0.24f, h * 0.54f)
        quadraticTo(w * 0.34f, h * 0.32f, w * 0.44f, h * 0.52f)
        quadraticTo(w * 0.54f, h * 0.32f, w * 0.64f, h * 0.52f)
        quadraticTo(w * 0.74f, h * 0.46f, w * 0.76f, h * 0.38f)
        lineTo(w * 0.84f, h * 0.40f)
        lineTo(w * 0.74f, h * 0.58f)
        lineTo(w * 0.68f, h * 0.80f)
    }
    drawPath(camel, ink, style = stroke)
    // 沙丘曲线
    val dune = Path().apply {
        moveTo(w * 0.06f, h * 0.88f)
        quadraticTo(w * 0.35f, h * 0.74f, w * 0.64f, h * 0.86f)
        quadraticTo(w * 0.80f, h * 0.92f, w * 0.94f, h * 0.84f)
    }
    drawPath(dune, ink, style = stroke)
}

private fun DrawScope.drawPineMountain(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // 奇峰
    val peak = Path().apply {
        moveTo(w * 0.08f, h * 0.88f)
        lineTo(w * 0.34f, h * 0.24f)
        lineTo(w * 0.54f, h * 0.58f)
        lineTo(w * 0.74f, h * 0.34f)
        lineTo(w * 0.92f, h * 0.88f)
        close()
    }
    drawPath(peak, fill)
    drawPath(peak, ink, style = stroke)
    // 迎客松枝干与冠层
    drawLine(ink, Offset(w * 0.54f, h * 0.56f), Offset(w * 0.64f, h * 0.28f), stroke.width)
    drawOval(ink, topLeft = Offset(w * 0.50f, h * 0.16f), size = Size(w * 0.34f, h * 0.13f), style = stroke)
    // 云海
    drawLine(ink, Offset(w * 0.14f, h * 0.78f), Offset(w * 0.46f, h * 0.78f), stroke.width * 0.85f)
    drawLine(ink, Offset(w * 0.56f, h * 0.82f), Offset(w * 0.86f, h * 0.82f), stroke.width * 0.85f)
}

private fun DrawScope.drawLotusSpring(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 中央花瓣
    val mid = Path().apply {
        moveTo(cx, h * 0.16f)
        quadraticTo(cx + w * 0.18f, h * 0.46f, cx, h * 0.74f)
        quadraticTo(cx - w * 0.18f, h * 0.46f, cx, h * 0.16f)
        close()
    }
    drawPath(mid, fill)
    drawPath(mid, ink, style = stroke)
    // 左右舒展花瓣
    val left = Path().apply {
        moveTo(cx, h * 0.74f)
        quadraticTo(w * 0.14f, h * 0.56f, w * 0.18f, h * 0.32f)
        quadraticTo(w * 0.38f, h * 0.42f, cx, h * 0.74f)
    }
    val right = Path().apply {
        moveTo(cx, h * 0.74f)
        quadraticTo(w * 0.86f, h * 0.56f, w * 0.82f, h * 0.32f)
        quadraticTo(w * 0.62f, h * 0.42f, cx, h * 0.74f)
    }
    drawPath(left, fill)
    drawPath(left, ink, style = stroke)
    drawPath(right, fill)
    drawPath(right, ink, style = stroke)
    // 泉水涟漪
    drawOval(ink, topLeft = Offset(w * 0.18f, h * 0.78f), size = Size(w * 0.64f, h * 0.13f), style = stroke)
}

private fun DrawScope.drawAncientPailou(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // 中央牌楼飞檐
    val top = Path().apply {
        moveTo(w * 0.22f, h * 0.28f)
        quadraticTo(cx, h * 0.12f, w * 0.78f, h * 0.28f)
        close()
    }
    drawPath(top, fill)
    drawPath(top, ink, style = stroke)
    // 横匾与双侧翼檐
    drawRect(fill, topLeft = Offset(w * 0.32f, h * 0.32f), size = Size(w * 0.36f, h * 0.12f))
    drawRect(ink, topLeft = Offset(w * 0.32f, h * 0.32f), size = Size(w * 0.36f, h * 0.12f), style = stroke)
    drawLine(ink, Offset(w * 0.10f, h * 0.44f), Offset(w * 0.90f, h * 0.44f), stroke.width)
    // 四柱立于基石
    listOf(0.18f, 0.36f, 0.64f, 0.82f).forEach { rx ->
        drawLine(ink, Offset(w * rx, h * 0.44f), Offset(w * rx, h * 0.90f), stroke.width)
    }
    drawLine(ink, Offset(w * 0.08f, h * 0.90f), Offset(w * 0.92f, h * 0.90f), stroke.width)
}

private fun DrawScope.drawBridgeHarbor(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // 斜拉桥双塔
    drawLine(ink, Offset(w * 0.30f, h * 0.20f), Offset(w * 0.30f, h * 0.86f), stroke.width * 1.2f)
    drawLine(ink, Offset(w * 0.70f, h * 0.20f), Offset(w * 0.70f, h * 0.86f), stroke.width * 1.2f)
    // 斜拉索
    listOf(0.10f, 0.20f, 0.42f, 0.50f).forEach { x ->
        drawLine(ink, Offset(w * 0.30f, h * 0.24f), Offset(w * x, h * 0.66f), stroke.width * 0.65f)
    }
    listOf(0.50f, 0.58f, 0.80f, 0.90f).forEach { x ->
        drawLine(ink, Offset(w * 0.70f, h * 0.24f), Offset(w * x, h * 0.66f), stroke.width * 0.65f)
    }
    // 桥面与海浪
    drawLine(ink, Offset(w * 0.06f, h * 0.66f), Offset(w * 0.94f, h * 0.66f), stroke.width * 1.2f)
    val wave = Path().apply {
        moveTo(w * 0.08f, h * 0.86f)
        quadraticTo(w * 0.30f, h * 0.78f, w * 0.50f, h * 0.86f)
        quadraticTo(w * 0.70f, h * 0.94f, w * 0.92f, h * 0.86f)
    }
    drawPath(wave, ink, style = stroke)
}

private fun DrawScope.drawSteamLoco(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // 烟囱与蒸汽云
    drawRect(ink, topLeft = Offset(w * 0.24f, h * 0.28f), size = Size(w * 0.09f, h * 0.18f), style = stroke)
    drawCircle(fill, radius = w * 0.08f, center = Offset(w * 0.36f, h * 0.18f))
    drawCircle(ink, radius = w * 0.08f, center = Offset(w * 0.36f, h * 0.18f), style = stroke)
    drawCircle(ink, radius = w * 0.055f, center = Offset(w * 0.50f, h * 0.14f), style = stroke)
    // 机车锅炉与驾驶室
    drawRoundRect(
        fill,
        topLeft = Offset(w * 0.18f, h * 0.46f),
        size = Size(w * 0.42f, h * 0.26f),
        cornerRadius = CornerRadius(w * 0.06f),
    )
    drawRoundRect(
        ink,
        topLeft = Offset(w * 0.18f, h * 0.46f),
        size = Size(w * 0.42f, h * 0.26f),
        cornerRadius = CornerRadius(w * 0.06f),
        style = stroke,
    )
    drawRect(fill, topLeft = Offset(w * 0.58f, h * 0.34f), size = Size(w * 0.24f, h * 0.38f))
    drawRect(ink, topLeft = Offset(w * 0.58f, h * 0.34f), size = Size(w * 0.24f, h * 0.38f), style = stroke)
    // 三组铁轮
    listOf(0.28f, 0.48f, 0.70f).forEach { cx ->
        drawCircle(ink, radius = w * 0.09f, center = Offset(w * cx, h * 0.80f), style = stroke)
    }
    drawLine(ink, Offset(w * 0.08f, h * 0.90f), Offset(w * 0.92f, h * 0.90f), stroke.width)
}

private fun DrawScope.drawBambooTea(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // 翠竹双竿与竹节
    drawLine(ink, Offset(w * 0.26f, h * 0.12f), Offset(w * 0.26f, h * 0.88f), stroke.width)
    drawLine(ink, Offset(w * 0.40f, h * 0.22f), Offset(w * 0.40f, h * 0.88f), stroke.width)
    // 竹叶
    drawLine(ink, Offset(w * 0.26f, h * 0.32f), Offset(w * 0.12f, h * 0.24f), stroke.width)
    drawLine(ink, Offset(w * 0.40f, h * 0.38f), Offset(w * 0.56f, h * 0.28f), stroke.width)
    // 茶盏与袅袅茶烟
    val cup = Path().apply {
        moveTo(w * 0.50f, h * 0.58f)
        lineTo(w * 0.86f, h * 0.58f)
        quadraticTo(w * 0.82f, h * 0.88f, w * 0.68f, h * 0.88f)
        quadraticTo(w * 0.54f, h * 0.88f, w * 0.50f, h * 0.58f)
        close()
    }
    drawPath(cup, fill)
    drawPath(cup, ink, style = stroke)
    val steam = Path().apply {
        moveTo(w * 0.68f, h * 0.50f)
        quadraticTo(w * 0.62f, h * 0.40f, w * 0.72f, h * 0.30f)
    }
    drawPath(steam, ink, style = stroke)
}

private fun DrawScope.drawWaterfall(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // 悬崖崖顶
    drawLine(ink, Offset(w * 0.10f, h * 0.22f), Offset(w * 0.90f, h * 0.22f), stroke.width * 1.2f)
    // 飞瀑水帘
    drawRect(fill, topLeft = Offset(w * 0.28f, h * 0.22f), size = Size(w * 0.44f, h * 0.58f))
    listOf(0.32f, 0.44f, 0.56f, 0.68f).forEach { rx ->
        drawLine(ink, Offset(w * rx, h * 0.24f), Offset(w * rx, h * 0.76f), stroke.width)
    }
    // 水雾飞溅弧线
    val splash = Path().apply {
        moveTo(w * 0.14f, h * 0.86f)
        quadraticTo(w * 0.34f, h * 0.74f, w * 0.50f, h * 0.84f)
        quadraticTo(w * 0.66f, h * 0.74f, w * 0.86f, h * 0.86f)
    }
    drawPath(splash, ink, style = stroke)
}

private fun DrawScope.drawHighSpeedBridge(ink: Color, fill: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // 流线型复兴号车头行驶在高铁桥面
    val train = Path().apply {
        moveTo(w * 0.16f, h * 0.48f)
        lineTo(w * 0.66f, h * 0.48f)
        quadraticTo(w * 0.84f, h * 0.48f, w * 0.88f, h * 0.58f)
        lineTo(w * 0.16f, h * 0.58f)
        close()
    }
    drawPath(train, fill)
    drawPath(train, ink, style = stroke)
    // 桥面
    drawLine(ink, Offset(w * 0.06f, h * 0.60f), Offset(w * 0.94f, h * 0.60f), stroke.width * 1.2f)
    // 双跨铁路石拱桥
    drawArc(
        ink,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(w * 0.12f, h * 0.62f),
        size = Size(w * 0.34f, h * 0.44f),
        style = stroke,
    )
    drawArc(
        ink,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(w * 0.54f, h * 0.62f),
        size = Size(w * 0.34f, h * 0.44f),
        style = stroke,
    )
    // 远山
    val mtn = Path().apply {
        moveTo(w * 0.12f, h * 0.44f)
        lineTo(w * 0.34f, h * 0.18f)
        lineTo(w * 0.56f, h * 0.44f)
    }
    drawPath(mtn, ink, style = stroke)
}
