package com.hsr.railfocus.ui.passport

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.RailIconButton
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.components.bookPaper
import com.hsr.railfocus.ui.components.rememberBookPaper
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.railNumberMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.hypot
import kotlin.math.roundToInt

data class ProvinceMapShape(
    val name: String,
    val shortName: String,
    val centerX: Float,
    val centerY: Float,
    val polygons: List<FloatArray>,
)

data class ChinaMapAsset(
    val aspectRatio: Float,
    val provinces: List<ProvinceMapShape>,
)

object ChinaProvinceMapLoader {
    @Volatile
    internal var cached: ChinaMapAsset? = null
        private set

    suspend fun load(context: Context): ChinaMapAsset {
        cached?.let { return it }
        return withContext(Dispatchers.IO) {
            cached?.let { return@withContext it }
            val text = context.assets.open("china_provinces_map.json").bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val aspect = root.optDouble("aspectRatio", 1.4245).toFloat()
            val arr = root.getJSONArray("provinces")
            val list = ArrayList<ProvinceMapShape>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val center = obj.getJSONArray("center")
                val polysJson = obj.getJSONArray("polygons")
                val polys = ArrayList<FloatArray>(polysJson.length())
                for (p in 0 until polysJson.length()) {
                    val flat = polysJson.getJSONArray(p)
                    val coords = FloatArray(flat.length())
                    for (k in 0 until flat.length()) {
                        coords[k] = flat.getDouble(k).toFloat()
                    }
                    polys.add(coords)
                }
                list.add(
                    ProvinceMapShape(
                        name = obj.getString("name"),
                        shortName = obj.getString("shortName"),
                        centerX = center.getDouble(0).toFloat(),
                        centerY = center.getDouble(1).toFloat(),
                        polygons = polys,
                    ),
                )
            }
            ChinaMapAsset(aspectRatio = aspect, provinces = list).also { cached = it }
        }
    }
}

/**
 * 护照第一页：中国地图省级行政区打卡图。
 */
@Composable
fun ChinaProvinceMapPage(
    pageNumber: Int,
    totalPages: Int,
    litProvinces: Set<String>,
    cityStamps: List<VisitedCityStamp>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var mapAsset by remember { mutableStateOf(ChinaProvinceMapLoader.cached) }
    var selectedProvince by remember { mutableStateOf<ProvinceMapShape?>(null) }

    LaunchedEffect(Unit) {
        mapAsset = ChinaProvinceMapLoader.load(context)
    }

    val totalProvinces = mapAsset?.provinces?.size ?: 34
    val litCount = remember(mapAsset, litProvinces) {
        val asset = mapAsset
        if (asset != null) asset.provinces.count { it.name in litProvinces } else litProvinces.size
    }
    val progress = if (totalProvinces > 0) (litCount.toFloat() / totalProvinces).coerceIn(0f, 1f) else 0f

    val reduced = LocalReduceMotion.current
    val litShapes = remember(mapAsset, litProvinces) {
        mapAsset?.provinces?.filter { it.name in litProvinces }.orEmpty()
    }
    val citiesByProvince = remember(cityStamps) {
        cityStamps.groupBy { it.province }.mapValues { (_, list) -> list.map { it.city } }
    }

    PassportPaperFrame(
        pageNumber = pageNumber,
        totalPages = totalPages,
        headerLabel = stringResource(R.string.passport_map_header),
        modifier = modifier,
    ) {
        // 矮页把摘要和操作分别排成一行。详情沿用操作区的高度，选中省份时地图不挪动。
        val compact = maxHeight < 300.dp && maxWidth >= 260.dp && LocalDensity.current.fontScale <= 1.25f
        val footerHeight = with(LocalDensity.current) {
            if (compact) maxOf(48.dp, 20.sp.toDp() + 16.sp.toDp() + 10.dp)
            else 20.sp.toDp() + 16.sp.toDp() * 2 + 20.dp
        }
        val minHeight = footerHeight * 2 + 76.dp
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .heightIn(min = minHeight),
        ) {
            // 1. 顶部打卡统计摘要
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Bottom,
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        maxItemsInEachRow = if (compact) 2 else 1,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.passport_map_title),
                            style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = PassportPalette.InkPrimary,
                            letterSpacing = 1.sp,
                        )
                        Text(
                            text = stringResource(R.string.passport_map_subtitle, litCount, totalProvinces),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum", lineBreak = LineBreak.Heading,
                            ),
                            color = PassportPalette.InkSecondary,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PassportPalette.MapLitFill.copy(alpha = 0.09f),
                        modifier = Modifier.railNumberMotion(progress, tapFeedback = true),
                    ) {
                        Text(
                            text = "${(progress * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Black,
                            color = PassportPalette.MapLitFill,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(Modifier.fillMaxWidth().height(9.dp).railProgress(progress))
            }

            // 2. 核心：中国矢量省份打卡地图（支持点击任意省份查看足迹）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = if (compact) 3.dp else 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                val asset = mapAsset
                if (asset != null) {
                    ChinaProvinceVectorMap(
                        asset = asset,
                        litProvinces = litProvinces,
                        selectedProvince = selectedProvince,
                        onSelectProvince = { clicked ->
                            selectedProvince = if (selectedProvince?.name == clicked?.name) null else clicked
                        },
                        // 保留宽高两个约束。横屏时用可用高度反算宽度，避免地图盖住页眉。
                        modifier = Modifier.aspectRatio(asset.aspectRatio.coerceIn(1.25f, 1.55f)),
                    )
                }
            }

            AnimatedContent(
                targetState = selectedProvince,
                modifier = Modifier.fillMaxWidth().height(footerHeight),
                contentAlignment = Alignment.CenterStart,
                transitionSpec = {
                    if (reduced) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (fadeIn(tween(Motion.Fast)) + slideInVertically(Motion.enter()) { it / 6 }) togetherWith
                            fadeOut(tween(Motion.Instant))
                    }
                },
                label = "passport_province",
            ) { sel ->
                if (sel != null) {
                    val isLit = sel.name in litProvinces
                    val visitedInProv = citiesByProvince[sel.name].orEmpty()
                    Row(
                        Modifier.fillMaxWidth().background(PassportPalette.PaperEdge.copy(alpha = 0.76f), RoundedCornerShape(18.dp)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState())
                                .padding(start = 14.dp).padding(vertical = if (compact) 4.dp else 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = sel.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = PassportPalette.InkPrimary,
                                    modifier = Modifier.weight(1f, fill = false).padding(end = 10.dp),
                                )
                                Text(
                                    text = stringResource(if (isLit) R.string.passport_province_lit else R.string.passport_province_unlit),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLit) PassportPalette.MapLitFill else PassportPalette.InkSecondary,
                                )
                            }
                            Text(
                                text = when {
                                    visitedInProv.isNotEmpty() -> stringResource(
                                        R.string.passport_province_cities,
                                        visitedInProv.joinToString(" · "),
                                    )
                                    isLit -> stringResource(R.string.passport_province_passed_through)
                                    else -> stringResource(R.string.passport_province_explore_hint)
                                },
                                style = MaterialTheme.typography.labelSmall.copy(lineBreak = LineBreak.Heading),
                                color = PassportPalette.InkSecondary,
                            )
                        }
                        RailIconButton(onClick = { selectedProvince = null }) {
                            Icon(Icons.Default.Close, stringResource(R.string.action_close), tint = PassportPalette.InkSecondary)
                        }
                    }
                } else if (litShapes.isNotEmpty()) {
                    val hint = @Composable {
                        Text(
                            stringResource(R.string.passport_map_tap_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = PassportPalette.InkSecondary,
                        )
                    }
                    Column {
                        if (!compact) hint()
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (compact) hint()
                            litShapes.forEach { prov ->
                                RailTextButton(
                                    onClick = { selectedProvince = prov },
                                    colors = ButtonDefaults.textButtonColors(
                                        containerColor = PassportPalette.MapLitFill.copy(alpha = 0.09f),
                                        contentColor = PassportPalette.CoverMid,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                ) {
                                    Text(prov.shortName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.passport_map_empty_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = PassportPalette.InkSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChinaProvinceVectorMap(
    asset: ChinaMapAsset,
    litProvinces: Set<String>,
    selectedProvince: ProvinceMapShape?,
    onSelectProvince: (ProvinceMapShape?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val paddingFrac = 0.03f
    val selection by rememberUpdatedState(selectedProvince)

    Box(
        modifier = modifier.testTag("passport-map").pointerInput(asset, selectedProvince) {
            detectTapGestures { offset ->
                val padX = size.width * paddingFrac
                val padY = size.height * paddingFrac
                val mapW = (size.width - padX * 2f).coerceAtLeast(1f)
                val mapH = (size.height - padY * 2f).coerceAtLeast(1f)
                val nx = (offset.x - padX) / mapW
                val ny = (offset.y - padY) / mapH
                onSelectProvince(hitTestProvince(asset.provinces, nx, ny))
            }
        },
    ) {
        Box(Modifier.matchParentSize().graphicsLayer().drawWithCache {
            val padX = size.width * paddingFrac
            val padY = size.height * paddingFrac
            val mapW = size.width - padX * 2f
            val mapH = size.height - padY * 2f

            // 先画未点亮省份，再画已点亮省份，最后画选中省份高亮边框
            val unlitBorder = Stroke(width = 0.85.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
            val litBorder = Stroke(width = 1.05.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
            val selectedBorder = Stroke(width = 2.0.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)

            fun buildProvincePaths(shape: ProvinceMapShape): List<Path> = shape.polygons.map { coords ->
                Path().apply {
                    if (coords.size >= 4) {
                        moveTo(padX + coords[0] * mapW, padY + coords[1] * mapH)
                        var idx = 2
                        while (idx + 1 < coords.size) {
                            lineTo(padX + coords[idx] * mapW, padY + coords[idx + 1] * mapH)
                            idx += 2
                        }
                        close()
                    }
                }
            }

            val polygons = asset.provinces.associate { it.name to buildProvincePaths(it) }
            val atlas = Brush.linearGradient(
                listOf(Color(0xFFF2EAD6), Color(0xFFE9DEC3), Color(0xFFE1D3B3)),
            )
            val ink = Brush.verticalGradient(
                colors = listOf(PassportPalette.MapLitFillHighlight, PassportPalette.MapLitFill),
                startY = padY,
                endY = padY + mapH,
            )
            val gridStroke = Stroke(
                width = 0.7.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)),
            )
            val gridColor = PassportPalette.PaperWatermark.copy(alpha = 0.18f)
            onDrawBehind {
                // 护照页背景经纬虚线网
                for (i in 1..3) {
                    val gx = padX + mapW * (i / 4f)
                    drawLine(gridColor, Offset(gx, padY), Offset(gx, padY + mapH), strokeWidth = gridStroke.width, pathEffect = gridStroke.pathEffect)
                    val gy = padY + mapH * (i / 4f)
                    drawLine(gridColor, Offset(padX, gy), Offset(padX + mapW, gy), strokeWidth = gridStroke.width, pathEffect = gridStroke.pathEffect)
                }

                // Layer 1: 未点亮省份
                asset.provinces.forEach { prov ->
                    if (prov.name !in litProvinces) {
                        polygons.getValue(prov.name).forEach { path ->
                            drawPath(path, atlas)
                            drawPath(path, Color(0xFFBFAC88), style = unlitBorder)
                        }
                    }
                }

                // Layer 2: 已点亮省份（朱砂红印泥填充 + 暖金边）
                asset.provinces.forEach { prov ->
                    if (prov.name in litProvinces) {
                        polygons.getValue(prov.name).forEach { path ->
                            drawPath(path, ink)
                            drawPath(path, PassportPalette.MapLitBorder, style = litBorder)
                        }
                        // 极小行政区（京/津/沪/港/澳）补一个清晰小印点，确保一眼可见
                        val cx = padX + prov.centerX * mapW
                        val cy = padY + prov.centerY * mapH
                        drawCircle(
                            color = PassportPalette.GoldFoilHighlight.copy(alpha = 0.92f),
                            radius = 2.4.dp.toPx(),
                            center = Offset(cx, cy),
                        )
                    }
                }

                // Layer 3: 选中省份描边与坐标圈
                selection?.let { sel ->
                    polygons.getValue(sel.name).forEach { path ->
                        drawPath(path, PassportPalette.MapSelectedStroke, style = selectedBorder)
                    }
                    val cx = padX + sel.centerX * mapW
                    val cy = padY + sel.centerY * mapH
                    drawCircle(
                        color = PassportPalette.MapSelectedStroke,
                        radius = 5.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.4.dp.toPx()),
                    )
                    drawCircle(
                        color = PassportPalette.PaperBase,
                        radius = 2.2.dp.toPx(),
                        center = Offset(cx, cy),
                    )
                }
            }
        })
    }
}

private fun hitTestProvince(
    provinces: List<ProvinceMapShape>,
    nx: Float,
    ny: Float,
): ProvinceMapShape? {
    // 优先检测面积较小的直辖市/特区（避免被外围大省如河北/广东抢走点击）
    val tinyPriority = listOf("澳门特别行政区", "香港特别行政区", "上海市", "天津市", "北京市")
    for (tinyName in tinyPriority) {
        val prov = provinces.firstOrNull { it.name == tinyName } ?: continue
        if (hypot(nx - prov.centerX, ny - prov.centerY) < 0.036f) {
            return prov
        }
    }

    // 射线法精确检测多边形包含
    for (prov in provinces) {
        for (poly in prov.polygons) {
            if (pointInPolygon(nx, ny, poly)) return prov
        }
    }

    // 兜底：若点击在边界微偏移处，取最近质心（阈值 0.065）
    return provinces
        .minByOrNull { hypot(nx - it.centerX, ny - it.centerY) }
        ?.takeIf { hypot(nx - it.centerX, ny - it.centerY) < 0.065f }
}

private fun pointInPolygon(x: Float, y: Float, flatCoords: FloatArray): Boolean {
    val n = flatCoords.size / 2
    if (n < 3) return false
    var inside = false
    var j = n - 1
    for (i in 0 until n) {
        val xi = flatCoords[i * 2]
        val yi = flatCoords[i * 2 + 1]
        val xj = flatCoords[j * 2]
        val yj = flatCoords[j * 2 + 1]
        val intersect = ((yi > y) != (yj > y)) &&
            (x < (xj - xi) * (y - yi) / ((yj - yi).takeIf { it != 0f } ?: 1e-6f) + xi)
        if (intersect) inside = !inside
        j = i
    }
    return inside
}

@Composable
fun PassportPaperFrame(
    pageNumber: Int,
    totalPages: Int,
    headerLabel: String,
    modifier: Modifier = Modifier,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val paper = rememberBookPaper()
    Box(
        modifier = modifier.fillMaxSize()
            .bookPaper(paper, PassportPalette.PaperBase, page = pageNumber, strength = 0.16f)
            .passportIntaglio(stamps = pageNumber > 1),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 26.dp, end = 24.dp, top = 20.dp, bottom = 18.dp),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold,
                    color = PassportPalette.InkSecondary,
                    fontFeatureSettings = "tnum",
                )
                val counterStyle = style.copy(color = PassportPalette.CoverMid, fontWeight = FontWeight.ExtraBold)
                val counter = String.format("P.%02d / %02d", pageNumber, totalPages)
                val fullWidth = rememberTextMeasurer().measure("$headerLabel  $counter", style).size.width
                val label = if (fullWidth <= constraints.maxWidth) headerLabel else headerLabel.substringAfter(" · ")
                val counterWidth = maxWidth * 0.46f
                val fit = TextAutoSize.StepBased(6.sp, style.fontSize, 0.5.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = label,
                        modifier = Modifier.weight(1f),
                        style = style,
                        maxLines = 1,
                        autoSize = fit,
                    )
                    BasicText(
                        text = counter,
                        modifier = Modifier.widthIn(max = counterWidth),
                        style = counterStyle,
                        maxLines = 1,
                        autoSize = fit,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.75.dp)
                    .background(PassportPalette.PaperWatermark.copy(alpha = 0.28f)),
            )
            Spacer(modifier = Modifier.height(10.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                content = content,
            )
        }
    }
}
