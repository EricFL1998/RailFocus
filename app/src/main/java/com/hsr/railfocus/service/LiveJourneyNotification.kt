package com.hsr.railfocus.service

import android.app.Notification
import android.content.Context
import android.graphics.drawable.Icon
import androidx.annotation.RequiresApi
import com.hsr.railfocus.R

@RequiresApi(36)
internal fun LiveRoute.toProgressStyle(context: Context, segment: Int, fraction: Float): Notification.ProgressStyle =
    Notification.ProgressStyle().apply {
        setStyledByProgress(true)
        addProgressSegment(Notification.ProgressStyle.Segment(LiveRoute.LENGTH).setColor(0xFF4CAF50.toInt()))
        // 0 和最大值处的普通 Point 会被系统过滤，首末站使用两端的独立位置。
        setProgressStartIcon(Icon.createWithResource(context, R.drawable.ic_notif_route_start))
        setProgressEndIcon(Icon.createWithResource(context, R.drawable.ic_notif_route_end))
        setProgress(position(segment, fraction))
        setProgressTrackerIcon(Icon.createWithResource(context, R.drawable.ic_notif_train_tracker))
        points.forEach { mark ->
            addProgressPoint(Notification.ProgressStyle.Point(mark).setColor(0xFFE8F5E9.toInt()))
        }
    }

@RequiresApi(36)
internal fun Notification.Builder.setLiveCountdown(
    remainingSeconds: Int,
    endTimeMillis: Long,
    showTimeInTitle: Boolean,
    countUp: Boolean = false,
) = apply {
    if (showTimeInTitle) {
        val clock = formatLiveCountdown(remainingSeconds)
        setShortCriticalText(clock)
        setContentTitle(clock)
        setUsesChronometer(false)
        setShowWhen(false)
    } else {
        // 原生胶囊优先读取短文本，不设置此字段才能由系统逐秒计时。
        setWhen(endTimeMillis)
        setUsesChronometer(true)
        setChronometerCountDown(!countUp)
        setShowWhen(true)
    }
}
