package com.hsr.railfocus.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import androidx.annotation.RequiresApi
import com.hsr.railfocus.R

private fun journeyNotification(context: Context, channel: String) =
    Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notif_bullet_train)
        .setColor(0xFF2E7D32.toInt())
        .setVisibility(Notification.VISIBILITY_PUBLIC)

/** 普通通知和实时通知共用锁屏策略。系统要求隐藏详情时，仍可显示不含站名和操作按钮的计时。 */
internal fun ongoingJourneyNotification(
    context: Context,
    clock: JourneyNotificationClock,
): Notification.Builder {
    val redacted = journeyNotification(context, FocusTimerService.CHANNEL_ID)
        .setContentTitle(context.getString(if (clock.paused) R.string.notif_paused else R.string.notif_channel_name))
        .apply {
            if (clock.paused) setContentText(formatLiveCountdown(clock.seconds))
        }
        .setJourneyChronometer(clock)
        .build()
    return journeyNotification(context, FocusTimerService.CHANNEL_ID)
        .setPublicVersion(redacted)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(Notification.CATEGORY_PROGRESS)
        .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        .setJourneyChronometer(clock)
}

private fun Notification.Builder.setJourneyChronometer(clock: JourneyNotificationClock) =
    setWhen(clock.anchorMillis)
        .setUsesChronometer(!clock.paused)
        .setChronometerCountDown(!clock.countUp)
        .setShowWhen(!clock.paused)

internal fun completedJourneyNotification(
    context: Context,
    endStationName: String,
    contentIntent: PendingIntent,
): Notification {
    val redacted = journeyNotification(context, FocusTimerService.CHANNEL_ID_COMPLETED)
        .setContentTitle(context.getString(R.string.notif_channel_completed_name))
        .setContentText(context.getString(R.string.notif_completed_content))
        .build()
    return journeyNotification(context, FocusTimerService.CHANNEL_ID_COMPLETED)
        .setContentTitle(context.getString(R.string.notif_completed_title, endStationName))
        .setContentText(context.getString(R.string.notif_completed_content))
        .setCategory(Notification.CATEGORY_REMINDER)
        .setPublicVersion(redacted)
        .setAutoCancel(true)
        .setContentIntent(contentIntent)
        .build()
}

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
internal fun Notification.Builder.setTitleClock(seconds: Int) = apply {
    val title = formatLiveCountdown(seconds)
    setShortCriticalText(title)
    setContentTitle(title)
    setUsesChronometer(false)
    setShowWhen(false)
}
