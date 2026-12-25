package com.hsr.railfocus.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 36)
class LiveJourneyNotificationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val route = run {
        val stations = List(6) { Station(id = it.toString()) }
        val edges = listOf(12.0, 17.0, 34.0, 23.0, 14.0).mapIndexed { i, km ->
            PathResult.PathEdge(stations[i], stations[i + 1], 5, "", km)
        }
        LiveRoute(PathResult(stations, 25, 100.0, edges))
    }

    private fun notification(remaining: Int, useTitle: Boolean): Notification =
        Notification.Builder(context, FocusTimerService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_bullet_train)
            .setContentTitle("前方到站：乐清")
            .setSubText("乐清东 → 福鼎")
            .setContentText(liveJourneyDetails("福鼎", "乐清", 199, null, null, false))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setStyle(route.toProgressStyle(context, segment = 1, fraction = 0f))
            .setLiveCountdown(remaining, System.currentTimeMillis() + remaining * 1000L, useTitle)
            .build()

    @Test
    fun titleAndCriticalTextStayInSyncWithoutDuplicateChronometer() {
        for ((seconds, clock) in listOf(3798 to "1:03:18", 3797 to "1:03:17", 59 to "00:59")) {
            val notification = notification(seconds, true)
            assertEquals(clock, notification.shortCriticalText)
            assertEquals(clock, notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertEquals("乐清东 → 福鼎", notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString())
            assertEquals("下一站 乐清 · 199 km/h", notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            assertFalse(notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
            assertFalse(notification.extras.getBoolean(Notification.EXTRA_SHOW_WHEN))
        }
    }

    @Test
    fun nativeTimerCanCountDownWithoutRepeatedNotificationPosts() {
        val notification = notification(3798, false)
        assertNull(notification.shortCriticalText)
        assertTrue(notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(notification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
    }

    @Test
    fun systemKeepsBothTerminalIconsAlongsideFourMileageMarkers() {
        val builder = Notification.Builder.recoverBuilder(context, notification(3798, true))
        val style = builder.style as Notification.ProgressStyle
        assertEquals(LiveRoute.LENGTH, style.progressMax)
        assertEquals(R.drawable.ic_notif_route_start, style.progressStartIcon?.resId)
        assertEquals(R.drawable.ic_notif_route_end, style.progressEndIcon?.resId)
        assertEquals(listOf(12, 29, 63, 86), style.progressPoints.map { it.position * 100 / style.progressMax })
        assertEquals(style.progressPoints.first().position, style.progress)
    }

    @Test
    fun notificationChannelsExposePublicLockscreenVisibilityAndMigrateLegacyChannel() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                FocusTimerService.LEGACY_CHANNEL_ID,
                "legacy",
                NotificationManager.IMPORTANCE_LOW,
            ),
        )

        FocusTimerService.ensureNotificationChannels(context)

        assertNull(manager.getNotificationChannel(FocusTimerService.LEGACY_CHANNEL_ID))
        val ongoing = manager.getNotificationChannel(FocusTimerService.CHANNEL_ID)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, ongoing?.importance)
        assertEquals(Notification.VISIBILITY_PUBLIC, ongoing?.lockscreenVisibility)
        assertNull(ongoing?.sound)
        assertFalse(ongoing?.shouldVibrate() ?: true)

        val completed = manager.getNotificationChannel(FocusTimerService.CHANNEL_ID_COMPLETED)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, completed?.importance)
        assertEquals(Notification.VISIBILITY_PUBLIC, completed?.lockscreenVisibility)
        assertEquals(Notification.VISIBILITY_PUBLIC, notification(3798, false).visibility)
    }
}
