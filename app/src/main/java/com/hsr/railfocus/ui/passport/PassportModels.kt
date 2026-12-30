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
    val CoverDeep = Color(0xFF214B43)
    val CoverMid = Color(0xFF37695C)
    val CoverDarkEdge = Color(0xFF16372F)
    val CoverInnerEndpaper = Color(0xFF224D43)
    val GoldFoil = Color(0xFFE4EFE9)
    val GoldFoilSoft = Color(0xFFB8D4C9)
    val GoldFoilHighlight = Color(0xFFF3F8F4)

    val PaperBase = Color(0xFFF7FAF7)
    val PaperEdge = Color(0xFFDCE5DE)
    val PaperGutterShadow = Color(0xFF53695E)
    val PaperWatermark = Color(0xFF90A99D)
    val InkPrimary = Color(0xFF192B23)
    val InkSecondary = Color(0xFF4C6258)
    val InkMuted = Color(0xFF708278)

    // 地图省份色板
    val MapUnlitFill = Color(0xFFE0E8E2)
    val MapUnlitBorder = Color(0xFFB1C4B8)
    val MapLitFill = Color(0xFF30775B)
    val MapLitFillHighlight = Color(0xFF4E9A76)
    val MapLitBorder = Color(0xFFF2F8F3)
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
 * - 每页印章个数在 3 ~ 5 枚之间有机变化，既不过少也不超过 5 枚；
 * - 每页容量与版式仅由该页自身的首枚印章与页序确定性派生，
 *   确保退出重进 App、重新翻开记录本，乃至后续继续新增城市时，已落定页面的章序与排版永久不变；
 * - 智能前瞻避免最后一页落单（例如 6 枚拆为 3+3，7 枚拆为 3+4 或 4+3）。
 */
fun partitionStampsIntoPages(
    stamps: List<VisitedCityStamp>,
): List<PassportStampPage> {
    if (stamps.isEmpty()) return emptyList()

    val pages = mutableListOf<PassportStampPage>()
    val usedArrangements = mutableMapOf<Int, MutableSet<StampArrangement>>()

    var cursor = 0
    var pageIdx = 0
    while (cursor < stamps.size) {
        val remaining = stamps.size - cursor
        val pageRng = Random(computePageCapacitySeed(pageIdx, stamps[cursor]))
        val desired = pageRng.nextInt(from = 3, until = 6) // 3, 4, or 5
        val take = when {
            remaining <= 5 -> remaining
            remaining == 6 -> 3
            remaining == 7 -> if (desired == 3) 3 else 4
            else -> minOf(desired, remaining - 3)
        }
        val slice = stamps.subList(cursor, cursor + take)
        val seed = computePageSeed(pageIdx, slice)
        val used = usedArrangements.getOrPut(take) { linkedSetOf() }
        pages.add(
            PassportStampPage(
                pageIndex = pageIdx,
                stamps = slice,
                layoutSeed = seed,
                arrangement = chooseStampArrangement(take, seed, used),
            ),
        )
        cursor += take
        pageIdx++
    }
    return pages
}

private fun computePageCapacitySeed(pageIndex: Int, firstStamp: VisitedCityStamp): Long {
    var h = 0x517cc1b727220a95L + pageIndex * 1000003L
    h = h * 31L + firstStamp.city.hashCode().toLong()
    h = h * 31L + firstStamp.firstArrivalTimeMillis
    return h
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
