package com.hsr.railfocus.ui.passport

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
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

    val citiesByProvince = remember(cityStamps) {
        cityStamps.groupBy { it.province }.mapValues { (_, list) -> list.map { it.city } }
    }

    PassportPaperFrame(
        pageNumber = pageNumber,
        totalPages = totalPages,
        headerLabel = stringResource(R.string.passport_map_header),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // 1. 顶部打卡统计摘要
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.passport_map_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = PassportPalette.InkPrimary,
                            letterSpacing = 1.sp,
                        )
                        Text(
                            text = stringResource(R.string.passport_map_subtitle, litCount, totalProvinces),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = PassportPalette.InkSecondary,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PassportPalette.MapLitFill.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, PassportPalette.MapLitFill.copy(alpha = 0.42f)),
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

                // 复古铁道风进度条
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(PassportPalette.MapUnlitFill),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(PassportPalette.MapLitFill),
                    )
                }
            }

            // 2. 核心：中国矢量省份打卡地图（支持点击任意省份查看足迹）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 8.dp),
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(asset.aspectRatio.coerceIn(1.25f, 1.55f)),
                    )
                }
            }

            // 3. 底部：选中省份详情卡 OR 已点亮省份足迹条 + 翻页引导
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val sel = selectedProvince
                if (sel != null) {
                    val isLit = sel.name in litProvinces
                    val visitedInProv = citiesByProvince[sel.name].orEmpty()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PassportPalette.PaperEdge.copy(alpha = 0.72f),
                        border = BorderStroke(
                            1.dp,
                            if (isLit) PassportPalette.MapLitFill.copy(alpha = 0.45f)
                            else PassportPalette.MapUnlitBorder,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = sel.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = PassportPalette.InkPrimary,
                                )
                                Text(
                                    text = if (isLit) stringResource(R.string.passport_province_lit)
                                    else stringResource(R.string.passport_province_unlit),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLit) PassportPalette.MapLitFill else PassportPalette.InkMuted,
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
                                style = MaterialTheme.typography.labelSmall,
                                color = PassportPalette.InkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    val litShapes = remember(mapAsset, litProvinces) {
                        mapAsset?.provinces?.filter { it.name in litProvinces }.orEmpty()
                    }
                    if (litShapes.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            litShapes.forEach { prov ->
                                Surface(
                                    onClick = { selectedProvince = prov },
                                    shape = RoundedCornerShape(8.dp),
                                    color = PassportPalette.MapLitFill.copy(alpha = 0.12f),
                                    border = BorderStroke(0.8.dp, PassportPalette.MapLitFill.copy(alpha = 0.35f)),
                                ) {
                                    Text(
                                        text = prov.shortName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PassportPalette.MapLitFill,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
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

    Canvas(
        modifier = modifier.pointerInput(asset, selectedProvince) {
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
        val padX = size.width * paddingFrac
        val padY = size.height * paddingFrac
        val mapW = size.width - padX * 2f
        val mapH = size.height - padY * 2f

        // 护照页背景经纬虚线网
        val gridStroke = Stroke(
            width = 0.7.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)),
        )
        val gridColor = PassportPalette.PaperWatermark.copy(alpha = 0.18f)
        for (i in 1..3) {
            val gx = padX + mapW * (i / 4f)
            drawLine(gridColor, Offset(gx, padY), Offset(gx, padY + mapH), strokeWidth = gridStroke.width, pathEffect = gridStroke.pathEffect)
            val gy = padY + mapH * (i / 4f)
            drawLine(gridColor, Offset(padX, gy), Offset(padX + mapW, gy), strokeWidth = gridStroke.width, pathEffect = gridStroke.pathEffect)
        }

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

        // Layer 1: 未点亮省份
        asset.provinces.forEach { prov ->
            if (prov.name !in litProvinces) {
                val paths = buildProvincePaths(prov)
                paths.forEach { path ->
                    drawPath(path, PassportPalette.MapUnlitFill)
                    drawPath(path, PassportPalette.MapUnlitBorder, style = unlitBorder)
                }
            }
        }

        // Layer 2: 已点亮省份（朱砂红印泥填充 + 暖金边）
        asset.provinces.forEach { prov ->
            if (prov.name in litProvinces) {
                val paths = buildProvincePaths(prov)
                paths.forEach { path ->
                    drawPath(
                        path = path,
                        brush = Brush.verticalGradient(
                            colors = listOf(PassportPalette.MapLitFillHighlight, PassportPalette.MapLitFill),
                            startY = padY,
                            endY = padY + mapH,
                        ),
                    )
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
        selectedProvince?.let { sel ->
            val paths = buildProvincePaths(sel)
            paths.forEach { path ->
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

/**
 * 统一的护照右页纸张容器：
 * - 泛黄象牙安全纸色 + 左侧装订中缝弧形阴影（明确体现「右半页铺开」的空间感）
 * - 双层复古安全花边框 + 微淡铁道暗纹
 * - 顶部页眉与页码
 */
@Composable
fun PassportPaperFrame(
    pageNumber: Int,
    totalPages: Int,
    headerLabel: String,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PassportPalette.PaperBase),
    ) {
        // 1. 纸面底纹、中缝阴影与安全花边
        Canvas(modifier = Modifier.fillMaxSize()) {
            // 左侧装订中缝阴影（向右渐变淡出）
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        PassportPalette.PaperGutterShadow.copy(alpha = 0.28f),
                        PassportPalette.PaperGutterShadow.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                    startX = 0f,
                    endX = 28.dp.toPx(),
                ),
                size = Size(28.dp.toPx(), size.height),
            )
            // 纸张右侧微暖边阴影
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        PassportPalette.PaperEdge.copy(alpha = 0.55f),
                    ),
                    startX = size.width - 14.dp.toPx(),
                    endX = size.width,
                ),
                topLeft = Offset(size.width - 14.dp.toPx(), 0f),
                size = Size(14.dp.toPx(), size.height),
            )

            // 复古安全内框
            val padL = 16.dp.toPx()
            val padR = 12.dp.toPx()
            val padV = 12.dp.toPx()
            val frameW = (size.width - padL - padR).coerceAtLeast(1f)
            val frameH = (size.height - padV * 2f).coerceAtLeast(1f)
            drawRect(
                color = PassportPalette.PaperWatermark.copy(alpha = 0.28f),
                topLeft = Offset(padL, padV),
                size = Size(frameW, frameH),
                style = Stroke(width = 0.9.dp.toPx()),
            )
            drawRect(
                color = PassportPalette.PaperWatermark.copy(alpha = 0.16f),
                topLeft = Offset(padL + 3.dp.toPx(), padV + 3.dp.toPx()),
                size = Size((frameW - 6.dp.toPx()).coerceAtLeast(1f), (frameH - 6.dp.toPx()).coerceAtLeast(1f)),
                style = Stroke(
                    width = 0.6.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)),
                ),
            )

            // 中央淡水印圆环（像真护照防伪底纹）
            val wmR = size.minDimension * 0.28f
            drawCircle(
                color = PassportPalette.PaperWatermark.copy(alpha = 0.06f),
                radius = wmR,
                center = center,
                style = Stroke(width = 1.2.dp.toPx()),
            )
            drawCircle(
                color = PassportPalette.PaperWatermark.copy(alpha = 0.045f),
                radius = wmR * 0.82f,
                center = center,
                style = Stroke(
                    width = 0.9.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                ),
            )
        }

        // 2. 页眉 + 内容区（左右留出边缘翻页热区余量，避免印章/地图与翻页误触冲突）
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 26.dp, end = 24.dp, top = 20.dp, bottom = 18.dp),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold,
                    color = PassportPalette.InkMuted,
                    fontFeatureSettings = "tnum",
                )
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
                        style = style,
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                content = content,
            )
        }
    }
}
