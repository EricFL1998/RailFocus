package com.hsr.railfocus.ui.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.service.JourneyTimerService
import com.hsr.railfocus.util.ProvinceFormatter
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * 桌面小组件共享状态快照（单次读取，支撑全部 3 款 M3E 桌面小组件）
 */
data class RailWidgetSnapshot(
    val activeJourney: JourneyRecord?,
    val remainingSec: Int?,
    val isPaused: Boolean,
    val todayDurationMin: Int,
    val todayTrips: Int,
    val totalDistanceKm: Double,
    val totalTrips: Int,
    val visitedCities: Int,
    val visitedProvinces: Int,
    val streakDays: Int,
    val memberRank: String,
)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetDependencies {
    fun journeyRepository(): JourneyRepository
    fun journeyTimerService(): JourneyTimerService
}

object WidgetSnapshotLoader {
    suspend fun load(context: Context): RailWidgetSnapshot {
        val deps = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetDependencies::class.java,
        )
        val repo = deps.journeyRepository()
        val timer = deps.journeyTimerService()

        val active = runCatching { repo.getActiveJourney() }.getOrNull()
        val isPaused = timer.state.value is JourneyTimerService.TimerState.Paused
        val remaining = when (timer.state.value) {
            is JourneyTimerService.TimerState.Running,
            is JourneyTimerService.TimerState.Paused -> {
                if (timer.isOpenEnded) timer.getElapsedSeconds() else timer.getRemainingSeconds()
            }
            else -> active?.remainingSec
        }

        val completed = runCatching {
            repo.getJourneyHistoryFlow().first().filter { it.status == JourneyStatus.COMPLETED }
        }.getOrDefault(emptyList())

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        var todayMin = 0
        var todayCount = 0
        var totalKm = 0.0
        val cities = LinkedHashSet<String>()
        val provinces = LinkedHashSet<String>()
        val activeDates = LinkedHashSet<LocalDate>()

        for (rec in completed) {
            val ts = rec.completedAt ?: rec.createdAt
            val date = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()
            activeDates.add(date)
            if (date == today) {
                todayMin += rec.actualDurationMin.coerceAtLeast(1)
                todayCount++
            }
            totalKm += rec.path.totalDistanceKm
            val stations = rec.path.path.ifEmpty { listOf(rec.startStation, rec.endStation) }
            for (st in stations) {
                val city = st.city.ifBlank { st.name }
                if (city.isNotBlank()) cities.add(city)
                val prov = ProvinceFormatter.format(st.province, st.city)
                if (prov.isNotBlank()) provinces.add(prov)
            }
        }

        val streak = computeCurrentStreak(activeDates, today)
        val rank = when {
            totalKm >= 10_000.0 -> "万里领航"
            totalKm >= 3_000.0 -> "白金常客"
            totalKm >= 1_000.0 -> "金卡旅人"
            totalKm >= 200.0 -> "银卡行者"
            else -> "新程旅人"
        }

        return RailWidgetSnapshot(
            activeJourney = active,
            remainingSec = remaining,
            isPaused = isPaused,
            todayDurationMin = todayMin,
            todayTrips = todayCount,
            totalDistanceKm = totalKm,
            totalTrips = completed.size,
            visitedCities = cities.size,
            visitedProvinces = provinces.size,
            streakDays = streak,
            memberRank = rank,
        )
    }

    private fun computeCurrentStreak(dates: Set<LocalDate>, today: LocalDate): Int {
        if (dates.isEmpty()) return 0
        var cursor = when {
            dates.contains(today) -> today
            dates.contains(today.minusDays(1)) -> today.minusDays(1)
            else -> return 0
        }
        var count = 0
        while (dates.contains(cursor)) {
            count++
            cursor = cursor.minusDays(1)
        }
        return count
    }

    fun formatKmCompact(km: Double): String {
        return when {
            km >= 1000.0 -> String.format("%,d", km.roundToInt())
            km >= 100.0 -> km.roundToInt().toString()
            km > 0.0 -> String.format("%.1f", km)
            else -> "0"
        }
    }

    fun formatDurationCompact(minutes: Int): String {
        if (minutes <= 0) return "0 分钟"
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h} 小时"
            else -> "${m} 分钟"
        }
    }
}

/**
 * 统一刷新全部 3 款桌面小组件（安全隔离异常，避免阻塞服务线程）
 */
object RailWidgetsUpdater {
    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        val manager = GlanceAppWidgetManager(appContext)
        runCatching {
            val timerWidget = FocusTimerWidget()
            manager.getGlanceIds(FocusTimerWidget::class.java).forEach { id ->
                timerWidget.update(appContext, id)
            }
        }
        runCatching {
            val mileageWidget = RailMileageWidget()
            manager.getGlanceIds(RailMileageWidget::class.java).forEach { id ->
                mileageWidget.update(appContext, id)
            }
        }
        runCatching {
            val quickWidget = QuickDepartWidget()
            manager.getGlanceIds(QuickDepartWidget::class.java).forEach { id ->
                quickWidget.update(appContext, id)
            }
        }
    }
}
