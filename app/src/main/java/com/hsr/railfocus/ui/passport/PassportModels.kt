package com.hsr.railfocus.ui.passport

import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/**
 * 城市盖章数据模型：记录某座城市的首次到达时间、累计到访次数与所属省份。
 */
data class VisitedCityStamp(
    val city: String,
    val province: String,
    val firstArrivalTimeMillis: Long,
    val visitCount: Int,
    val firstStationName: String,
) {
    val formattedFirstDate: String
        get() = formatStampDate(firstArrivalTimeMillis)
}

/**
 * 护照内页的一页城市盖章数据。
 */
data class PassportStampPage(
    val pageIndex: Int,
    val stamps: List<VisitedCityStamp>,
    val layoutSeed: Long,
    val arrangement: StampArrangement = chooseStampArrangement(stamps.size, layoutSeed),
)

/**
 * 城市特色代表物矢量图章枚举。
 */
enum class StampEmblemType {
    TEMPLE_OF_HEAVEN,      // 北京 · 天坛祈年殿
    ORIENTAL_PEARL,        // 上海 · 东方明珠
    CANTON_TOWER,          // 广州 · 小蛮腰
    PANDA,                 // 成都/四川 · 大熊猫
    WEST_LAKE_PAGODA,      // 杭州 · 雷峰塔与西湖断桥
    TERRACOTTA_PAGODA,     // 西安 · 大雁塔
    YELLOW_CRANE_TOWER,    // 武汉 · 黄鹤楼
    HONGYA_STILT_HOUSE,    // 重庆 · 吊脚楼山城
    ZHONGSHAN_GATE,        // 南京 · 明城墙城门
    SUZHOU_GARDEN,         // 苏州/江南 · 园林月洞门
    TIANJIN_EYE,           // 天津 · 摩天轮之眼
    SHENZHEN_SKYLINE,      // 深圳 · 现代摩天群
    ST_SOPHIA_DOME,        // 哈尔滨/东北 · 洋葱头穹顶
    KARST_PEAKS,           // 桂林/广西 · 喀斯特山水扁舟
    POTALA_PALACE,         // 拉萨/西藏 · 布达拉宫
    SNOW_LOTUS_TIANSHAN,   // 乌鲁木齐/新疆 · 天山雪峰弯月
    COCONUT_PALM,          // 三亚/海南/厦门 · 椰林海浪
    LIGHTHOUSE_SAIL,       // 青岛/大连/宁波/沿海 · 灯塔风帆
    TENGWANG_PAVILION,     // 南昌/长沙/湖湘赣 · 飞檐古阁
    PORCELAIN_VASE,        // 景德镇/陶瓷名城 · 青花瓷瓶
    GRASSLAND_YURT,        // 呼和浩特/内蒙古 · 草原蒙古包
    DESERT_CAMEL,          // 敦煌/兰州/大西北 · 丝路驼铃
    PINE_MOUNTAIN,         // 黄山/泰安/云南/贵州 · 奇松云海
    LOTUS_SPRING,          // 济南/郑州/中原 · 泉城荷韵
    ANCIENT_COURTYARD,     // 太原/洛阳/晋冀豫 · 古城牌楼
    BRIDGE_HARBOR,         // 香港/澳门/珠海 · 跨海大桥维港
    INDUSTRIAL_STEAM_LOCO, // 沈阳/长春/工业重镇 · 经典机车
    BAMBOO_TEA,            // 茶乡竹韵
    RIVER_WATERFALL,       // 宜昌/安顺/三峡瀑布
    HIGH_SPEED_BRIDGE,     // 通用铁路山河拱桥
}

/**
 * 铁路纪念章的版式，按城市名称稳定分配。
 */
enum class StampShapeStyle {
    ROUND,
    TICKET_RECT,
    OCTAGON,
    POSTAGE,        // 齿孔邮票
    STATION_ARCH,   // 拱形站房
    SHIELD,         // 路徽盾牌
    ROSETTE,        // 花边纪念章
    RAIL_SIGN,      // 六角站名牌
    OVAL,           // 椭圆邮戳
    TICKET_STUB,    // 两侧打孔的票根
    STATION_PLATE,  // 横长方形站名章
}

data class CityStampSpec(
    val emblem: StampEmblemType,
    val motifLabel: String,
    val inkColor: Color,
    val shapeStyle: StampShapeStyle,
    val tiltDegrees: Float,
)

/**
 * 铁路迷护照视觉色板（纸感象牙页 + 勃艮第封面 + 烫金 + 复古印泥色系）。
 */
object PassportPalette {
    val CoverDeep = Color(0xFF5D1924)
    val CoverMid = Color(0xFF74212F)
    val CoverDarkEdge = Color(0xFF3D0E16)
    val CoverInnerEndpaper = Color(0xFF4A141D)
    val GoldFoil = Color(0xFFE9C97D)
    val GoldFoilSoft = Color(0xFFCBA658)
    val GoldFoilHighlight = Color(0xFFF9E6B3)

    val PaperBase = Color(0xFFFAF4E6)
    val PaperEdge = Color(0xFFEEE4CE)
    val PaperGutterShadow = Color(0xFF6B533B)
    val PaperWatermark = Color(0xFF9C8A6D)
    val InkPrimary = Color(0xFF2B241C)
    val InkSecondary = Color(0xFF6E6150)
    val InkMuted = Color(0xFF9A8D7B)

    // 地图省份色板
    val MapUnlitFill = Color(0xFFEBE2CE)
    val MapUnlitBorder = Color(0xFFCBBCA0)
    val MapLitFill = Color(0xFFB73832)
    val MapLitFillHighlight = Color(0xFFD24D43)
    val MapLitBorder = Color(0xFFF7E7C4)
    val MapSelectedStroke = Color(0xFF2B5B47)

    // 复古印泥 5 色（高对比度、在暖纸面上极具真实油墨感）
    val StampInks = listOf(
        Color(0xFFB5332E), // 铁路朱砂红
        Color(0xFF244F7A), // 普鲁士铁道蓝
        Color(0xFF265C45), // 松烟绿
        Color(0xFF7B3E4F), // 绛梅紫红
        Color(0xFF6D4C2F), // 复古赭棕
    )
}

/**
 * 将已到访城市印章划分为若干护照内页：
 * - 每页印章个数随机（3 ~ 5 枚），既不过少也不超过 5 枚；
 * - 使用确定性种子，确保翻页/重组时版面稳定不跳动；
 * - 智能前瞻避免最后一页落单（例如 6 枚拆为 3+3，7 枚拆为 3+4 或 4+3）。
 */
fun partitionStampsIntoPages(
    stamps: List<VisitedCityStamp>,
    opening: Int = 0,
): List<PassportStampPage> {
    if (stamps.isEmpty()) return emptyList()

    val pages = mutableListOf<PassportStampPage>()
    val usedArrangements = mutableMapOf<Int, MutableSet<StampArrangement>>()
    val globalSeed = stamps.fold(0x517cc1b727220a95L) { acc, item ->
        acc * 31L + item.city.hashCode().toLong() + item.firstArrivalTimeMillis
    }
    val rng = Random(globalSeed)

    var cursor = 0
    var pageIdx = 0
    while (cursor < stamps.size) {
        val remaining = stamps.size - cursor
        val take = when {
            remaining <= 5 -> remaining
            remaining == 6 -> 3
            remaining == 7 -> if (rng.nextBoolean()) 3 else 4
            else -> {
                val maxAllowed = minOf(5, remaining - 3)
                rng.nextInt(from = 3, until = maxAllowed + 1)
            }
        }
        val slice = stamps.subList(cursor, cursor + take)
        val seed = computePageSeed(pageIdx, slice)
        val used = usedArrangements.getOrPut(take) { linkedSetOf() }
        pages.add(
            PassportStampPage(
                pageIndex = pageIdx,
                stamps = slice,
                layoutSeed = seed,
                arrangement = chooseStampArrangement(take, seed, used, opening),
            ),
        )
        cursor += take
        pageIdx++
    }
    return pages
}

private fun computePageSeed(pageIndex: Int, stamps: List<VisitedCityStamp>): Long {
    var h = 1125899906842597L + pageIndex * 9973L
    for (s in stamps) {
        h = h * 31L + s.city.hashCode().toLong()
    }
    return h
}

private val STAMP_DATE_FMT = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy.MM.dd", Locale.CHINA)
}

fun formatStampDate(epochMillis: Long): String {
    if (epochMillis <= 0L) return "----.--.--"
    return STAMP_DATE_FMT.get()?.format(Date(epochMillis)) ?: "----.--.--"
}
