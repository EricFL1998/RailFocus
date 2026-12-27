package com.hsr.railfocus.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.MainActivity
import com.hsr.railfocus.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JourneyLockScreenTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun migratesLegacyChannelAndKeepsSeparateSilentTimerAndArrivalChannels() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(FocusTimerService.LEGACY_CHANNEL_ID, "legacy", NotificationManager.IMPORTANCE_LOW),
        )
        repeat(2) { FocusTimerService.ensureNotificationChannels(context) }

        assertNull(manager.getNotificationChannel(FocusTimerService.LEGACY_CHANNEL_ID))
        val ongoing = requireNotNull(manager.getNotificationChannel(FocusTimerService.CHANNEL_ID))
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, ongoing.importance)
        assertNull(ongoing.sound)
        assertFalse(ongoing.shouldVibrate())
        val completed = requireNotNull(manager.getNotificationChannel(FocusTimerService.CHANNEL_ID_COMPLETED))
        assertEquals(NotificationManager.IMPORTANCE_HIGH, completed.importance)
    }

    @Test
    fun timerAndRedactedVersionUseTheSameSystemClockInBothDirections() {
        // 渠道的 lockscreenVisibility 是系统覆盖值，应用控制的是实际通知的 visibility。
        for (countUp in listOf(false, true)) {
            val clock = JourneyNotificationClock.from(90, countUp, paused = false, nowMillis = 200_000L)
            val timer = ongoingJourneyNotification(context, clock).setContentTitle("前往 福鼎").build()
            assertEquals(FocusTimerService.CHANNEL_ID, timer.channelId)
            for (notification in listOf(timer, requireNotNull(timer.publicVersion))) {
                assertEquals(Notification.VISIBILITY_PUBLIC, notification.visibility)
                assertTrue(notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
                assertEquals(!countUp, notification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
                assertEquals(if (countUp) 110_000L else 290_000L, notification.`when`)
            }
            assertEquals(context.getString(R.string.notif_channel_name), timer.publicVersion.extras.getString(Notification.EXTRA_TITLE))
            assertNull(timer.publicVersion.actions)
        }
    }

    @Test
    fun pausedClockStaysStillAndRedactedVersionDoesNotExposeRoute() {
        val clock = JourneyNotificationClock.from(90, countUp = false, paused = true, nowMillis = 200_000L)
        val timer = ongoingJourneyNotification(context, clock).setContentText("乐清 → 福鼎").build()
        assertFalse(timer.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertFalse(timer.publicVersion.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals("01:30", timer.publicVersion.extras.getString(Notification.EXTRA_TEXT))
    }

    @Test
    fun arrivalUsesPublicReminderWithStationFreeRedactedText() {
        val intent = PendingIntent.getActivity(
            context, 42, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val reminder = completedJourneyNotification(context, "福鼎", intent)
        assertEquals(FocusTimerService.CHANNEL_ID_COMPLETED, reminder.channelId)
        assertEquals(Notification.VISIBILITY_PUBLIC, reminder.visibility)
        assertEquals(Notification.CATEGORY_REMINDER, reminder.category)
        assertEquals(intent, reminder.contentIntent)
        assertTrue(reminder.extras.getString(Notification.EXTRA_TITLE).orEmpty().contains("福鼎"))
        val redacted = requireNotNull(reminder.publicVersion)
        assertEquals(Notification.VISIBILITY_PUBLIC, redacted.visibility)
        assertEquals(context.getString(R.string.notif_channel_completed_name), redacted.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(context.getString(R.string.notif_completed_content), redacted.extras.getString(Notification.EXTRA_TEXT))
    }
}
