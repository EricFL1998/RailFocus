package com.hsr.railfocus.ui.annual

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

internal fun annualDuration(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0 -> "$rest 分钟"
        rest == 0 -> "$hours 小时"
        else -> "$hours 小时 $rest 分钟"
    }
}

internal fun annualKilometres(km: Double): String =
    DecimalFormat("#,##0.#", DecimalFormatSymbols.getInstance(Locale.ROOT)).format(km)

internal fun annualDistance(km: Double) = "${annualKilometres(km)} km"
