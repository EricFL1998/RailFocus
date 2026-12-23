package com.hsr.railfocus.ui.passport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CityStampCatalogTest {
    @Test
    fun majorDestinationsHaveDistinctEmblems() {
        // 站点库和城市知识库中的一级目的地，加上常见旅游城市和沿海线路。
        val cities = """
            上海 北京 天津 重庆 广州 深圳 香港 澳门 台北 东莞 佛山
            杭州 南京 苏州 无锡 徐州 宁波 温州 绍兴 嘉兴 台州 宁德 福州 厦门 泉州
            武汉 长沙 南昌 郑州 郑州航空港 开封 洛阳 合肥 济南 青岛 张家界
            石家庄 保定 邯郸 沧州 承德 太原 沈阳 大连 长春 哈尔滨
            成都 贵阳 昆明 大理 丽江 桂林 南宁 海口 三亚 西双版纳
            西安 兰州 天水 张掖 敦煌 嘉峪关 西宁 海西 银川 呼和浩特
            拉萨 那曲 羊八井 林芝 日喀则 乌鲁木齐 吐鲁番 哈密 和田 巴音郭楞 昌吉 吐哈 喀什 伊犁
            景德镇 黄山 珠海 唐山 安顺 常州 南通 扬州 烟台 潍坊 大同 宜昌
        """.trimIndent().split(Regex("\\s+"))
        val emblems = cities.groupBy { city ->
            val spec = CityStampCatalog.resolve(city, "")
            assertNotEquals(city, StampEmblemType.HIGH_SPEED_BRIDGE, spec.emblem)
            assertEquals(city, 4, spec.motifLabel.length)
            spec.emblem
        }
        assertEquals(emptyMap<StampEmblemType, List<String>>(), emblems.filterValues { it.size > 1 })
    }

    @Test
    fun regionalNamesResolveToLocalLandmarksBeforeProvinceDefaults() {
        assertEquals(StampEmblemType.ORIENTAL_PEARL, CityStampCatalog.resolve("上海市", "上海市").emblem)
        assertEquals(StampEmblemType.CHANGTANG_YAK, CityStampCatalog.resolve("那曲市", "西藏自治区").emblem)
        assertEquals(StampEmblemType.GEOTHERMAL_POOL, CityStampCatalog.resolve("羊八井", "西藏自治区").emblem)
        val xinjiang = "新疆维吾尔自治区"
        assertEquals(StampEmblemType.GRAND_BAZAAR, CityStampCatalog.resolve("乌鲁木齐市", xinjiang).emblem)
        assertEquals(StampEmblemType.GRAPE_VALLEY, CityStampCatalog.resolve("吐鲁番", xinjiang).emblem)
        assertEquals(StampEmblemType.HOTAN_JADE, CityStampCatalog.resolve("和田地区", xinjiang).emblem)
        assertEquals(
            StampEmblemType.BAYANBULAK_SWAN,
            CityStampCatalog.resolve("巴音郭楞蒙古自治州", xinjiang).emblem,
        )
    }
}
