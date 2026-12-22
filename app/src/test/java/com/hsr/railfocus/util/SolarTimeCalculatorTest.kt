package com.hsr.railfocus.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class SolarTimeCalculatorTest {

    private val cnZone = ZoneId.of("Asia/Shanghai")

    @Test
    fun `Taizhou on Dec 22 at 17_30 is already night with evening greeting`() {
        // 台州西站附近坐标
        val lat = 28.66
        val lng = 121.37
        val dec22 = LocalDate.of(2026, 12, 22)
        val times = SolarTimeCalculator.calculate(lat, lng, dec22, cnZone)

        // 冬至台州真实日落约 17:03（1023 分钟），日出约 06:45（405 分钟）
        assertTrue("Sunrise expected near 06:45, got ${times.sunriseMinuteOfDay}", times.sunriseMinuteOfDay in 395..420)
        assertTrue("Sunset expected near 17:03, got ${times.sunsetMinuteOfDay}", times.sunsetMinuteOfDay in 1015..1035)

        val at1630 = ZonedDateTime.of(2026, 12, 22, 16, 30, 0, 0, cnZone)
        assertFalse(SolarTimeCalculator.isNight(lat, lng, at1630))
        assertEquals("home_greeting_afternoon", SolarTimeCalculator.greetingKey(lat, lng, at1630))

        val at1730 = ZonedDateTime.of(2026, 12, 22, 17, 30, 0, 0, cnZone)
        assertTrue(SolarTimeCalculator.isNight(lat, lng, at1730))
        assertEquals("home_greeting_evening", SolarTimeCalculator.greetingKey(lat, lng, at1730))
        assertEquals(SolarPhase.NIGHT, SolarTimeCalculator.solarPhase(lat, lng, at1730))
    }

    @Test
    fun `Harbin in winter gets dark before 16_15 while Urumqi in summer is daylight at 21_00`() {
        // 哈尔滨冬至：约 15:52 日落
        val harbin1615 = ZonedDateTime.of(2026, 12, 22, 16, 15, 0, 0, cnZone)
        assertTrue(SolarTimeCalculator.isNight(45.75, 126.63, harbin1615))
        assertEquals("home_greeting_evening", SolarTimeCalculator.greetingKey(45.75, 126.63, harbin1615))

        // 乌鲁木齐夏至：约 21:55 日落（北京时间）
        val urumqi2100 = ZonedDateTime.of(2026, 6, 21, 21, 0, 0, 0, cnZone)
        assertFalse(SolarTimeCalculator.isNight(43.82, 87.62, urumqi2100))
        assertEquals("home_greeting_afternoon", SolarTimeCalculator.greetingKey(43.82, 87.62, urumqi2100))
    }
}
