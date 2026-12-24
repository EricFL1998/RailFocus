package com.hsr.railfocus.ui.passport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PassportModelsTest {

    private fun fakeStamps(count: Int): List<VisitedCityStamp> = List(count) { i ->
        VisitedCityStamp(
            city = "测试城市$i",
            province = "江苏省",
            firstArrivalTimeMillis = 1_700_000_000_000L + i * 86_400_000L,
            visitCount = 1,
            firstStationName = "测试站$i",
        )
    }

    @Test
    fun `partitionStampsIntoPages returns empty for empty input`() {
        assertTrue(partitionStampsIntoPages(emptyList()).isEmpty())
    }

    @Test
    fun `partitionStampsIntoPages keeps single page for 1 to 5 stamps`() {
        for (n in 1..5) {
            val stamps = fakeStamps(n)
            val pages = partitionStampsIntoPages(stamps)
            assertEquals(1, pages.size)
            assertEquals(stamps, pages.first().stamps)
        }
    }

    @Test
    fun `partitionStampsIntoPages guarantees 3 to 5 stamps per page for every total count from 3 to 60`() {
        for (n in 3..60) {
            val stamps = fakeStamps(n)
            val pages = partitionStampsIntoPages(stamps)

            // 每一页数量严格落在 3..5 之间（不过少，也不超过 5 个）
            pages.forEach { page ->
                assertTrue(
                    "Total $n produced page ${page.pageIndex} with ${page.stamps.size} stamps",
                    page.stamps.size in 3..5,
                )
            }
            // 所有城市按原顺序无遗漏保留
            assertEquals(stamps, pages.flatMap { it.stamps })
            for ((current, next) in pages.zipWithNext()) {
                if (current.stamps.size == next.stamps.size) {
                    assertTrue(current.arrangement != next.arrangement)
                }
            }
            // 确定性：重复调用结果一致
            assertEquals(pages, partitionStampsIntoPages(stamps))
        }
    }

    @Test
    fun `partitionStampsIntoPages produces organic random page sizes across many cities`() {
        val pages = partitionStampsIntoPages(fakeStamps(40))
        val distinctSizes = pages.map { it.stamps.size }.toSet()
        assertTrue("Expected varied page sizes in 3..5, got $distinctSizes", distinctSizes.size >= 2)
    }

    @Test
    fun `partitionStampsIntoPages keeps completed earlier pages immutable when new cities are added`() {
        val initial = partitionStampsIntoPages(fakeStamps(12))
        val expanded = partitionStampsIntoPages(fakeStamps(15))
        // 前面已落定（非末尾 1~2 页）的分页和版式在新增城市后保持完全一致
        assertEquals(initial.first(), expanded.first())
    }

    @Test
    fun `CityStampCatalog resolves iconic cities and province fallbacks`() {
        assertEquals(StampEmblemType.TEMPLE_OF_HEAVEN, CityStampCatalog.resolve("北京", "北京市").emblem)
        assertEquals(StampEmblemType.TEMPLE_OF_HEAVEN, CityStampCatalog.resolve("北京市", "北京市").emblem)
        assertEquals(StampEmblemType.ORIENTAL_PEARL, CityStampCatalog.resolve("上海", "上海市").emblem)
        assertEquals(StampEmblemType.CANTON_TOWER, CityStampCatalog.resolve("广州", "广东省").emblem)
        assertEquals(StampEmblemType.PANDA, CityStampCatalog.resolve("成都", "四川省").emblem)
        assertEquals(StampEmblemType.TERRACOTTA_PAGODA, CityStampCatalog.resolve("西安", "陕西省").emblem)
        assertEquals(StampEmblemType.YELLOW_CRANE_TOWER, CityStampCatalog.resolve("武汉", "湖北省").emblem)
        assertEquals(StampEmblemType.HONGYA_STILT_HOUSE, CityStampCatalog.resolve("重庆", "重庆市").emblem)
        assertEquals(StampEmblemType.POTALA_PALACE, CityStampCatalog.resolve("拉萨", "西藏自治区").emblem)
        assertEquals(StampEmblemType.KARST_PEAKS, CityStampCatalog.resolve("桂林", "广西壮族自治区").emblem)
        assertEquals(StampEmblemType.ST_SOPHIA_DOME, CityStampCatalog.resolve("哈尔滨", "黑龙江省").emblem)

        // 未列出的小城自动回退至所属省份风物图腾
        assertEquals(StampEmblemType.PANDA, CityStampCatalog.resolve("青川县", "四川省").emblem)
        assertEquals(StampEmblemType.COCONUT_PALM, CityStampCatalog.resolve("陵水", "海南省").emblem)
    }

    @Test
    fun `formatStampDate formats valid timestamps and handles zero`() {
        assertEquals("----.--.--", formatStampDate(0L))
        val formatted = formatStampDate(1_735_689_600_000L) // 2025-01-01
        assertTrue(formatted.matches(Regex("\\d{4}\\.\\d{2}\\.\\d{2}")))
    }
}
