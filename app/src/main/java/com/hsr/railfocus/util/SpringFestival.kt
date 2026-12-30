package com.hsr.railfocus.util

import com.nlf.calendar.Lunar
import java.time.LocalDate

/** 按农历正月初一推算除夕至元宵，腊月大小月和闰月由农历库处理。 */
internal fun springFestivalDays(year: Int): ClosedRange<LocalDate> {
    val solar = Lunar.fromYmd(year, 1, 1).solar
    val first = LocalDate.of(solar.year, solar.month, solar.day)
    return first.minusDays(1)..first.plusDays(14)
}
