package com.hsr.railfocus.domain.model

import org.maplibre.android.geometry.LatLng

/**
 * 总旅程视图「轨道热度 / 里程荣耀」7 档阶梯配色体系。
 *
 * 按单个物理铁路区间的累计经过次数（双向合并计次）分级：
 * 次数越高，线路颜色越稀有、线宽越饱满，且在 100 次以上逐级解锁炽热内芯与星穹双色外辉光。
 */
enum class RouteHeatTier(
    val minCount: Int,
    val title: String,
    val badgeLabel: String,
    val lightLineHex: String,
    val darkLineHex: String,
    val lightGlowHex: String,
    val darkGlowHex: String,
    val coreHex: String,
    val lineWidth: Float,
    val glowWidth: Float,
    val coreWidth: Float,
    val coreOpacity: Float,
) {
    /** 1–2 次：清翠铁道绿（初踏青轨） */
    FIRST_TRACK(
        minCount = 1,
        title = "初踏青轨",
        badgeLabel = "1+",
        lightLineHex = "#43A047",
        darkLineHex = "#7CD986",
        lightGlowHex = "#43A047",
        darkGlowHex = "#7CD986",
        coreHex = "#FFFFFF",
        lineWidth = 3.2f,
        glowWidth = 8.2f,
        coreWidth = 0f,
        coreOpacity = 0f,
    ),

    /** 3–9 次：翡翠碧青（青碧常行） */
    FAMILIAR_JADE(
        minCount = 3,
        title = "青碧常行",
        badgeLabel = "3+",
        lightLineHex = "#00897B",
        darkLineHex = "#2DD4BF",
        lightGlowHex = "#00897B",
        darkGlowHex = "#2DD4BF",
        coreHex = "#FFFFFF",
        lineWidth = 3.6f,
        glowWidth = 9.4f,
        coreWidth = 0f,
        coreOpacity = 0f,
    ),

    /** 10–29 次：复兴晴空蓝（蔚蓝干线） */
    SKYLINE_BLUE(
        minCount = 10,
        title = "蔚蓝干线",
        badgeLabel = "10+",
        lightLineHex = "#1E88E5",
        darkLineHex = "#38BDF8",
        lightGlowHex = "#1E88E5",
        darkGlowHex = "#38BDF8",
        coreHex = "#FFFFFF",
        lineWidth = 4.0f,
        glowWidth = 10.8f,
        coreWidth = 0f,
        coreOpacity = 0f,
    ),

    /** 30–99 次：星云紫晶（紫晶专列） */
    AMETHYST_LINE(
        minCount = 30,
        title = "紫晶专列",
        badgeLabel = "30+",
        lightLineHex = "#7E57C2",
        darkLineHex = "#C084FC",
        lightGlowHex = "#7E57C2",
        darkGlowHex = "#C084FC",
        coreHex = "#FFFFFF",
        lineWidth = 4.4f,
        glowWidth = 12.2f,
        coreWidth = 0f,
        coreOpacity = 0f,
    ),

    /** 100–299 次：琥珀熔金 + 暖金辉芯（赤金荣耀） */
    GILDED_GOLD(
        minCount = 100,
        title = "赤金荣耀",
        badgeLabel = "100+",
        lightLineHex = "#EF6C00",
        darkLineHex = "#FBBF24",
        lightGlowHex = "#FFA726",
        darkGlowHex = "#F59E0B",
        coreHex = "#FFF8E1",
        lineWidth = 4.8f,
        glowWidth = 13.8f,
        coreWidth = 1.5f,
        coreOpacity = 0.55f,
    ),

    /** 300–999 次：鎏光绯红 + 樱白炽芯（绯红流火） */
    CRIMSON_BLAZE(
        minCount = 300,
        title = "绯红流火",
        badgeLabel = "300+",
        lightLineHex = "#D81B60",
        darkLineHex = "#FB7185",
        lightGlowHex = "#F06292",
        darkGlowHex = "#F43F5E",
        coreHex = "#FFF0F5",
        lineWidth = 5.2f,
        glowWidth = 15.6f,
        coreWidth = 1.9f,
        coreOpacity = 0.76f,
    ),

    /** 1000+ 次：极光青轨 + 虹紫星穹外晕 + 纯白星核（星穹幻彩） */
    COSMIC_AURORA(
        minCount = 1000,
        title = "星穹幻彩",
        badgeLabel = "1000+",
        lightLineHex = "#00ACC1",
        darkLineHex = "#38BDF8",
        lightGlowHex = "#AA00FF",
        darkGlowHex = "#E879F9",
        coreHex = "#FFFFFF",
        lineWidth = 5.6f,
        glowWidth = 18.0f,
        coreWidth = 2.4f,
        coreOpacity = 0.96f,
    );

    fun lineHex(isDark: Boolean): String = if (isDark) darkLineHex else lightLineHex
    fun glowHex(isDark: Boolean): String = if (isDark) darkGlowHex else lightGlowHex

    companion object {
        fun fromCount(count: Int): RouteHeatTier {
            val safe = count.coerceAtLeast(1)
            return entries.lastOrNull { safe >= it.minCount } ?: FIRST_TRACK
        }
    }
}

/**
 * 带累计经过次数与颜色档位的单段铁路折线，供总旅程视图按热度阶梯渲染。
 */
data class WeightedRouteSegment(
    val points: List<LatLng>,
    val passCount: Int,
    val tier: RouteHeatTier = RouteHeatTier.fromCount(passCount),
)
