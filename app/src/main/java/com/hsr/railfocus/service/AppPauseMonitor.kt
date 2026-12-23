package com.hsr.railfocus.service

import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.hsr.railfocus.domain.model.PermissionType
import com.hsr.railfocus.domain.repository.PermissionRepository
import com.hsr.railfocus.util.protectedFocusPackages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** 只在有暂停名单且正在计时的时候运行。离开场景、暂停或服务销毁都会取消整个观察。 */
internal class AppPauseMonitor(
    private val context: Context,
    private val permissions: PermissionRepository,
) {
    private val usage = context.getSystemService(UsageStatsManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)
    private val keyguard = context.getSystemService(KeyguardManager::class.java)

    suspend fun watch(packages: Set<String>) {
        val selected = withContext(Dispatchers.IO) { packages - context.protectedFocusPackages() }
        if (selected.isEmpty()) return
        val overlay = AppPauseOverlay(context)
        var cursor: Long? = null
        var foreground: String? = null
        try {
            while (currentCoroutineContext().isActive) {
                val now = System.currentTimeMillis()
                if (FocusTimerService.isAppInForeground || !power.isInteractive || keyguard.isKeyguardLocked) {
                    overlay.hide()
                    foreground = null
                    cursor = now
                    delay(500)
                    continue
                }
                val granted = withContext(Dispatchers.IO) {
                    permissions.checkSpecialPermission(PermissionType.USAGE_STATS) &&
                        permissions.checkSpecialPermission(PermissionType.SYSTEM_ALERT_WINDOW)
                }
                if (!granted) {
                    overlay.hide()
                    foreground = null
                    cursor = null
                    delay(2_000)
                    continue
                }

                // 开始、继续计时或重新授权时，前台应用可能没有重新发出 RESUMED。
                // 首次回看最近一次切换，之后只增量读取，略微重叠以接住延迟事件。
                val start = cursor?.let { (it - 500).coerceIn(now - 15_000, now - 1) }
                    ?: (now - 5 * 60_000L)
                foreground = withContext(Dispatchers.IO) {
                    try {
                        currentApp(start, now, foreground)
                    } catch (_: SecurityException) {
                        null
                    }
                }
                cursor = now
                val app = foreground
                if (app != null && app in selected && !FocusTimerService.isAppInForeground) {
                    overlay.show(app)
                } else {
                    overlay.hide()
                }
                delay(350)
            }
        } finally {
            overlay.hide()
        }
    }

    private fun currentApp(start: Long, end: Long, previous: String?): String? {
        val events = if (Build.VERSION.SDK_INT >= 35) {
            val query = UsageEventsQuery.Builder(start, end)
                .setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.ACTIVITY_PAUSED)
                .build()
            usage.queryEvents(query)
        } else {
            @Suppress("DEPRECATION")
            usage.queryEvents(start, end)
        } ?: return null
        val event = UsageEvents.Event()
        var current = previous
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> current = event.packageName
                UsageEvents.Event.ACTIVITY_PAUSED -> if (event.packageName == current) current = null
            }
        }
        return current
    }
}
