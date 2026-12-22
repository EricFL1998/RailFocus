package com.hsr.railfocus.util

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * 基于 NOAA 天文日照算法计算的当地真实日出/日落时间与昼夜阶段。
 * 完全离线纯数学计算，误差约 ±2 分钟，自动贴合全国不同经纬度与四季变化
 * （如冬至台州约 17:03 日落、哈尔滨约 15:52 日落、夏至乌鲁木齐约 21:55 日落）。
 */
data class SolarTimes(
    /** 当日日出时间（距当天 00:00 的分钟数，0..1439） */
    val sunriseMinuteOfDay: Int,
    /** 当日日落时间（距当天 00:00 的分钟数，0..1439） */
    val sunsetMinuteOfDay: Int,
)

enum class SolarPhase {
    DAWN,
    DAY,
    DUSK,
    NIGHT,
}

object SolarTimeCalculator {

    /** 默认中心坐标（南京南站，当尚无站点坐标时兜底） */
    const val DEFAULT_LAT = 31.9728
    const val DEFAULT_LNG = 118.8047

    /** 官方日出日落太阳天顶角 90.833°（含大气折射与太阳视半径） */
    private const val OFFICIAL_ZENITH_RAD = 90.833 * PI / 180.0

    /**
     * 计算指定经纬度与日期在对应时区的真实日出、日落时间（分钟数）。
     */
    fun calculate(
        lat: Double = DEFAULT_LAT,
        lng: Double = DEFAULT_LNG,
        date: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): SolarTimes {
        val dayOfYear = date.dayOfYear
        val daysInYear = if (date.isLeapYear) 366.0 else 365.0
        val tzOffsetMinutes = zoneId.rules.getOffset(date.atTime(12, 0)).totalSeconds / 60.0

        // 分数年（以正午 12:00 估算）
        val gamma = 2.0 * PI / daysInYear * (dayOfYear - 1)

        // 均时差（分钟）
        val eqTime = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2.0 * gamma) -
                0.040849 * sin(2.0 * gamma)
            )

        // 太阳赤纬（弧度）
        val decl = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) +
            0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) +
            0.00148 * sin(3.0 * gamma)

        val latRad = Math.toRadians(lat.coerceIn(-66.0, 66.0))
        val cosHa = (cos(OFFICIAL_ZENITH_RAD) / (cos(latRad) * cos(decl))) - (tan(latRad) * tan(decl))

        // 极端极昼/极夜安全兜底
        val clampedCosHa = cosHa.coerceIn(-1.0, 1.0)
        val haDeg = Math.toDegrees(acos(clampedCosHa))

        // 太阳正午（当地时区分钟数）
        val solarNoonMin = 720.0 - 4.0 * lng - eqTime + tzOffsetMinutes
        val halfDayMin = 4.0 * haDeg

        val sunrise = (solarNoonMin - halfDayMin).roundToInt().coerceIn(0, 1439)
        val sunset = (solarNoonMin + halfDayMin).roundToInt().coerceIn(0, 1439)

        return SolarTimes(
            sunriseMinuteOfDay = sunrise,
            sunsetMinuteOfDay = sunset,
        )
    }

    /**
     * 判断当前时刻在指定坐标是否处于夜间（太阳已落山或尚未升起）。
     */
    fun isNight(
        lat: Double = DEFAULT_LAT,
        lng: Double = DEFAULT_LNG,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): Boolean {
        val times = calculate(lat, lng, now.toLocalDate(), now.zone)
        val nowMin = now.hour * 60 + now.minute
        return nowMin >= times.sunsetMinuteOfDay || nowMin < times.sunriseMinuteOfDay
    }

    /**
     * 判断当前时刻的天光阶段（清晨 / 白昼 / 黄昏 / 夜晚），供地图色温层使用。
     */
    fun solarPhase(
        lat: Double = DEFAULT_LAT,
        lng: Double = DEFAULT_LNG,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): SolarPhase {
        val times = calculate(lat, lng, now.toLocalDate(), now.zone)
        val nowMin = now.hour * 60 + now.minute
        return when {
            nowMin in (times.sunriseMinuteOfDay - 25)..(times.sunriseMinuteOfDay + 40) -> SolarPhase.DAWN
            nowMin in (times.sunsetMinuteOfDay - 35) until times.sunsetMinuteOfDay -> SolarPhase.DUSK
            nowMin in (times.sunriseMinuteOfDay + 41) until (times.sunsetMinuteOfDay - 35) -> SolarPhase.DAY
            else -> SolarPhase.NIGHT
        }
    }

    /**
     * 根据真实日落时刻生成贴近体感天色的问候语 key：
     * - 日落之后或凌晨 05:00 前：晚上好
     * - 05:00 ~ 11:59：早上好
     * - 12:00 ~ 日落前：下午好
     */
    fun greetingKey(
        lat: Double = DEFAULT_LAT,
        lng: Double = DEFAULT_LNG,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): String {
        val times = calculate(lat, lng, now.toLocalDate(), now.zone)
        val nowMin = now.hour * 60 + now.minute
        return when {
            nowMin >= times.sunsetMinuteOfDay || nowMin < 5 * 60 -> "home_greeting_evening"
            nowMin < 12 * 60 -> "home_greeting_morning"
            else -> "home_greeting_afternoon"
        }
    }
}
