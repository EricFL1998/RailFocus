package com.hsr.railfocus.domain.service

import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.journey.JourneyProgressTracker
import com.hsr.railfocus.domain.model.journey.StationArrivalDetector
import com.hsr.railfocus.domain.model.journey.TrainSpeedModel
import com.hsr.railfocus.domain.model.WeatherInfo
import com.hsr.railfocus.data.repository.WeatherRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JourneyTimerServiceTest {

    private lateinit var timerService: JourneyTimerService
    private var currentTime = 100_000L

    @Before
    fun setup() {
        currentTime = 100_000L
        val tracker = JourneyProgressTracker()
        val detector = StationArrivalDetector()
        timerService = JourneyTimerService(tracker, detector).apply {
            timeProvider = { currentTime }
        }
    }

    private fun createDummyPath(): PathResult {
        val s1 = Station(id = "1", name = "北京南", displayName = "北京南站", province = "北京", city = "北京", lat = 39.86, lng = 116.37)
        val s2 = Station(id = "2", name = "天津", displayName = "天津站", province = "天津", city = "天津", lat = 39.13, lng = 117.20)
        return PathResult(
            path = listOf(s1, s2),
            totalDurationMin = 10,
            totalDistanceKm = 120.0,
            edges = emptyList()
        )
    }

    @Test
    fun testStartWithProgress_initialState() = runTest {
        try {
            val path = createDummyPath()
            timerService.startWithProgress(path, durationSeconds = 600, scope = this)

            assertTrue(timerService.state.value is JourneyTimerService.TimerState.Running)
            val runningState = timerService.state.value as JourneyTimerService.TimerState.Running
            assertEquals(600, runningState.remainingSeconds)
            assertEquals(600, runningState.totalSeconds)
            assertEquals(path, timerService.getCurrentPath())
        } finally {
            timerService.stop()
        }
    }

    @Test
    fun testLockScreenWakeup_completesImmediatelyWhenElapsed() = runTest {
        try {
            val path = createDummyPath()
            timerService.startWithProgress(path, durationSeconds = 600, scope = this)

            // 模拟锁屏休眠：墙上时间/elapsedRealtime 过去了 601 秒，协程苏醒
            currentTime += 601_000L
            advanceTimeBy(1001)

            // 验证计时器立刻识别时间已满并进入 Completed 状态
            assertTrue(timerService.state.value is JourneyTimerService.TimerState.Completed)
            assertEquals(0, timerService.getRemainingSeconds())
        } finally {
            timerService.stop()
        }
    }

    @Test
    fun testPauseAndResume_accumulatesDelay() = runTest {
        try {
            val path = createDummyPath()
            timerService.startWithProgress(path, durationSeconds = 600, scope = this)

            // 暂停 60 秒
            timerService.pause()
            assertTrue(timerService.state.value is JourneyTimerService.TimerState.Paused)

            currentTime += 60_000L
            assertEquals(60, timerService.delaySeconds)
            assertEquals(1, timerService.delayMinutes)

            // 恢复运行
            timerService.resume(this)
            assertTrue(timerService.state.value is JourneyTimerService.TimerState.Running)

            // 经过 10 秒
            currentTime += 10_000L
            advanceTimeBy(1001)

            // 剩余时间应该是 600 - 10 = 590 秒（暂停时间不消耗旅程计时）
            val runningState = timerService.state.value as JourneyTimerService.TimerState.Running
            assertEquals(590, runningState.remainingSeconds)
        } finally {
            timerService.stop()
        }
    }

    @Test
    fun testBindScope_transfersExecutionToNewScope() = runTest {
        try {
            val path = createDummyPath()
            timerService.startWithProgress(path, durationSeconds = 300, scope = this)

            // 绑定到新的 scope（模拟前台服务的 serviceScope）
            timerService.bindScope(this)

            currentTime += 50_000L
            advanceTimeBy(1001)

            val running = timerService.state.value as JourneyTimerService.TimerState.Running
            assertEquals(250, running.remainingSeconds)
        } finally {
            timerService.stop()
        }
    }
    @Test
    fun journeyUsesNewObservationEvenWithoutCityMetadata() = runTest {
        val source = mockk<WeatherRepository>()
        val rain = WeatherInfo("", "", "", 7, 12.0, 1000L, source = "和风天气")
        coEvery { source.getWeather(any(), any()) } returns rain
        val manager = WeatherManager()
        manager.setHomeWeather(rain.copy(weatherCode = 0))
        val service = JourneyTimerService(
            progressTracker = JourneyProgressTracker(),
            arrivalDetector = StationArrivalDetector(),
            cityTransitionTracker = CityTransitionTracker(source),
            weatherManager = manager,
        ).apply { timeProvider = { currentTime } }
        try {
            service.startWithProgress(createDummyPath(), durationSeconds = 600, scope = backgroundScope)
            currentTime += 1000L
            advanceTimeBy(1001)
            assertEquals(rain, manager.activeWeather.value)
        } finally {
            service.stop()
        }
    }

    @Test
    fun testCityTransition_emittedDuringJourneyProgress() = runTest {
        val tracker = mockk<CityTransitionTracker>(relaxed = true)
        val s1 = Station(id = "1", name = "郑州东", province = "河南", city = "郑州", lat = 34.75, lng = 113.77)
        val s2 = Station(id = "2", name = "许昌东", province = "河南", city = "许昌", lat = 34.00, lng = 113.85)
        val path = PathResult(
            path = listOf(s1, s2),
            totalDurationMin = 20,
            totalDistanceKm = 80.0,
            edges = emptyList()
        )

        val weatherInfo = WeatherInfo("weathercn:101180406", "魏都", "许昌", 7, 22.0, 1000L)
        val transitionEvent = CityTransitionTracker.CityTransition("郑州", "许昌", weatherInfo, 34.1, 113.8)
        val weatherRepo = mockk<WeatherRepository>(relaxed = true)
        coEvery { weatherRepo.getWeather(any(), any(), any()) } returns weatherInfo

        // 模拟跨越边界瞬间触发一次切换，随后在同城市内不再重复触发
        coEvery { tracker.onLocationUpdate(any(), any()) } returns transitionEvent andThen null

        val serviceWithTracker = JourneyTimerService(
            progressTracker = JourneyProgressTracker(),
            arrivalDetector = StationArrivalDetector(),
            cityTransitionTracker = tracker,
            weatherRepository = weatherRepo,
        ).apply {
            timeProvider = { currentTime }
        }

        val receivedTransitions = mutableListOf<CityTransitionTracker.CityTransition>()
        val collectJob = launch {
            serviceWithTracker.cityTransition.collect {
                receivedTransitions.add(it)
            }
        }

        try {
            serviceWithTracker.startWithProgress(path, durationSeconds = 1200, scope = this)
            // 推进到接近终点前（最后 10km 减速入站阶段，触发 checkUpcomingArrival）
            currentTime += 1150_000L
            advanceTimeBy(1150_001)

            // 验证跨城事件成功被 SharedFlow 广播出来
            assertEquals(1, receivedTransitions.size)
            assertEquals("郑州", receivedTransitions[0].fromCity)
            assertEquals("许昌", receivedTransitions[0].toCity)
            assertEquals(7, receivedTransitions[0].weather.weatherCode)
        } finally {
            collectJob.cancel()
            serviceWithTracker.stop()
        }
    }

    @Test
    fun justGoRestorePublishesOneRouteAndSkipsPastEventsAtArrival() = runTest {
        val path = justGoPath()
        val arrival = 120 + TrainSpeedModel.dwellMinutesFor("B") * 60
        val dwell = TrainSpeedModel.dwellMinutesFor("C") * 60
        val routes = mutableListOf<PathResult>()
        val events = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            timerService.livePath.filterNotNull().collect { routes.add(it) }
        }
        backgroundScope.launch { timerService.stationArrival.collect { events.add("+${it.id}") } }
        backgroundScope.launch { timerService.stationDeparture.collect { events.add("-${it.id}") } }
        runCurrent()

        timerService.restoreOpenEnded(path, arrival, backgroundScope)
        assertEquals(listOf(path), routes)
        assertEquals(path.edges.size, timerService.liveSegmentGeometries.value.size)
        assertEquals(listOf("B", "C"), timerService.reachedStations.value.map { it.id })
        runCurrent()
        assertTrue(events.isEmpty())
        assertEquals(dwell, timerService.getRemainingSeconds())
        assertEquals(arrival + dwell, timerService.progress.value?.dwellUntilElapsedSec)

        currentTime += dwell * 1000L
        advanceTimeBy(1001)
        assertEquals(listOf("-C"), events)
        assertEquals(60, timerService.getRemainingSeconds())
        assertEquals(arrival + dwell, timerService.progress.value?.legStartElapsedSec)
        assertEquals("D", timerService.progress.value?.nextStation?.id)

        // 检查点恰在发车时，恢复后也不能重播该站发车广播。
        timerService.restoreOpenEnded(path, arrival + dwell, backgroundScope)
        runCurrent()
        assertEquals(listOf("-C"), events)
        assertEquals("D", timerService.progress.value?.nextStation?.id)
        timerService.stop()
    }

    @Test
    fun justGoWakeupProcessesMissedStopsOnceInOrderAndTruncatesTicket() = runTest {
        val path = justGoPath()
        val events = mutableListOf<String>()
        backgroundScope.launch { timerService.stationArrival.collect { events.add("+${it.id}") } }
        backgroundScope.launch { timerService.stationDeparture.collect { events.add("-${it.id}") } }
        timerService.restoreOpenEnded(path, 0, backgroundScope)
        runCurrent()

        val elapsed = 150 + (TrainSpeedModel.dwellMinutesFor("B") + TrainSpeedModel.dwellMinutesFor("C")) * 60
        currentTime += elapsed * 1000L
        advanceTimeBy(1001)
        assertEquals(listOf("+B", "-B", "+C", "-C"), events)
        assertEquals(30, timerService.getRemainingSeconds())
        val progress = requireNotNull(timerService.progress.value)
        assertEquals(30f, progress.distanceTraveled, 0.001f)
        assertEquals(36f, progress.totalDistance, 0.001f)
        assertEquals(path.path.take(3), progress.completedStations)

        timerService.bindScope(backgroundScope)
        runCurrent()
        assertEquals(listOf("+B", "-B", "+C", "-C"), events)
        val ticket = requireNotNull(timerService.completeOpenEnded())
        assertEquals(path.path.take(3), ticket.completedPath.path)
        assertEquals(path.edges.take(2), ticket.completedPath.edges)
        assertEquals(24.0, ticket.completedPath.totalDistanceKm, 0.001)
        assertEquals(elapsed, ticket.elapsedSeconds)
        timerService.stop()
    }

    @Test
    fun justGoRestoresPastLastDwellWithoutInventingAnotherLeg() = runTest {
        val edge = justGoPath().edges.first().copy(durationMin = 0, distanceKm = 0.0)
        val path = PathResult(listOf(edge.from, edge.to), 0, 0.0, listOf(edge))
        val elapsed = 60 + TrainSpeedModel.dwellMinutesFor(edge.to.id) * 60
        timerService.restoreOpenEnded(path, elapsed, backgroundScope)
        runCurrent()

        val progress = requireNotNull(timerService.progress.value)
        assertTrue(progress.isDwelling)
        assertNull(progress.nextStation)
        assertNull(progress.dwellUntilElapsedSec)
        assertEquals(1f, progress.distanceTraveled, 0f)
        assertEquals(0, timerService.getRemainingSeconds())
        val ticket = requireNotNull(timerService.completeOpenEnded())
        assertEquals(edge.to, ticket.endStation)
        assertEquals(0.0, ticket.completedPath.totalDistanceKm, 0.0)
        timerService.stop()
    }

    private fun justGoPath(): PathResult {
        val stations = listOf("A", "B", "C", "D").mapIndexed { index, id ->
            Station(id = id, lat = 31.0, lng = 118.0 + index * 0.1)
        }
        return PathResult(
            path = stations,
            totalDurationMin = 3,
            totalDistanceKm = 36.0,
            edges = stations.zipWithNext { from, to -> PathResult.PathEdge(from, to, 1, "测试线", 12.0) },
        )
    }

    @Test
    fun justGoDwellKeepsWeatherAtArrivalAndLooksAheadOnlyWhenNextLegIsKnown() = runTest {
        val start = Station(id = "A", lat = 31.0, lng = 118.9)
        val stop = Station(id = "B", lat = 31.0, lng = 119.0)
        // 下一站位于另一个天气网格，且在 10 km 前瞻距离内。
        val next = Station(id = "C", lat = 31.0, lng = 119.1)
        for (stations in listOf(listOf(start, stop), listOf(start, stop, next))) {
            val path = PathResult(
                path = stations,
                totalDurationMin = stations.lastIndex,
                totalDistanceKm = stations.lastIndex * 9.5,
                edges = stations.zipWithNext { from, to -> PathResult.PathEdge(from, to, 1, "测试线", 9.5) },
            )
            val repo = mockk<WeatherRepository>()
            coEvery { repo.getWeather(any(), any()) } returns null
            val weather = WeatherManager()
            val service = JourneyTimerService(
                progressTracker = JourneyProgressTracker(),
                arrivalDetector = StationArrivalDetector(),
                cityTransitionTracker = CityTransitionTracker(repo),
                weatherManager = weather,
            ).apply { timeProvider = { currentTime } }

            // 恢复后每段都有轨迹。B 站停靠时可能还在 A→B 段末，也可能已切到 B→C 段首。
            service.restoreOpenEnded(path, elapsedSeconds = 61, scope = backgroundScope)
            runCurrent()
            assertTrue(service.progress.value?.isDwelling == true)
            assertEquals(stop.lat to stop.lng, weather.activeCoordinates.value)
            coVerify(exactly = 0) { repo.getWeather(start.lat, start.lng) }
            coVerify { repo.getWeather(stop.lat, stop.lng) }
            coVerify(exactly = if (next in stations) 1 else 0) { repo.getWeather(next.lat, next.lng) }
            service.stop()
        }
    }

    @Test
    fun testOpenEndedJustGo_extendsOnlyOneLegAheadAndCompletesAtDwellingStation() = runTest {
        val s0 = Station(id = "S0", name = "南京南", displayName = "南京南站", province = "江苏", city = "南京", lat = 31.97, lng = 118.80)
        val s1 = Station(id = "S1", name = "镇江南", displayName = "镇江南站", province = "江苏", city = "镇江", lat = 32.16, lng = 119.43)
        val s2 = Station(id = "S2", name = "常州北", displayName = "常州北站", province = "江苏", city = "常州", lat = 31.86, lng = 119.95)

        val edge0 = PathResult.PathEdge(from = s0, to = s1, durationMin = 10, lineName = "京沪高铁", distanceKm = 65.0, maxSpeedKmh = 350)
        val edge1 = PathResult.PathEdge(from = s1, to = s2, durationMin = 12, lineName = "京沪高铁", distanceKm = 70.0, maxSpeedKmh = 350)
        val leg0 = JustGoRoutePlanner.PlannedLeg(edge = edge0, geometry = emptyList())
        val leg1 = JustGoRoutePlanner.PlannedLeg(edge = edge1, geometry = emptyList())

        val planner = mockk<JustGoRoutePlanner>()
        coEvery { planner.loadVisitedStationIds() } returns emptySet()
        coEvery { planner.pickNextLeg(currentStation = s0, any(), any(), any(), any()) } returns leg0
        coEvery { planner.pickNextLeg(currentStation = s1, any(), any(), any(), any()) } returns leg1

        val service = JourneyTimerService(
            progressTracker = JourneyProgressTracker(),
            arrivalDetector = StationArrivalDetector(),
            justGoRoutePlanner = planner,
        ).apply {
            timeProvider = { currentTime }
        }

        try {
            service.startOpenEnded(startStation = s0, scope = this, initialLeg = leg0, historicallyVisitedIds = emptySet())

            // 1. 刚出发：地图只包含走过的起点 + 下一站 S1，且尚未到达任何车站
            assertEquals(listOf("S0", "S1"), service.livePath.value?.path?.map { it.id })
            assertTrue(service.reachedStations.value.isEmpty())
            assertNull(service.completeOpenEnded())

            // 2. 推进 10 分钟（600s）：刚好抵达 S1 并进入停靠，仍不预先画 S2
            currentTime += 600_000L
            advanceTimeBy(1001)

            val runningAtS1 = service.state.value as JourneyTimerService.TimerState.Running
            assertTrue(runningAtS1.isOpenEnded)
            assertEquals(600, runningAtS1.elapsedSeconds)
            assertEquals(listOf("S1"), service.reachedStations.value.map { it.id })
            assertTrue(service.progress.value?.isDwelling == true)
            assertEquals(listOf("S0", "S1"), service.livePath.value?.path?.map { it.id })

            // 3. 停靠结束后发车：地图动态延伸出下一站 S2（只显示走过的 S0->S1 + 下一个地点 S2）
            val dwellSec = com.hsr.railfocus.domain.model.journey.TrainSpeedModel.dwellMinutesFor("S1") * 60
            currentTime += (dwellSec + 5) * 1000L
            advanceTimeBy(1001)

            assertEquals(listOf("S0", "S1", "S2"), service.livePath.value?.path?.map { it.id })
            assertTrue(service.progress.value?.isDwelling == false)
            assertEquals("S2", service.progress.value?.nextStation?.id)

            // 4. 在抵达 S2 后停靠下车：路径截断为 S0->S1->S2，终点为 S2
            currentTime += 720_000L
            advanceTimeBy(1001)
            assertTrue(service.progress.value?.isDwelling == true)
            assertEquals(listOf("S1", "S2"), service.reachedStations.value.map { it.id })

            val result = service.completeOpenEnded()
            assertNotNull(result)
            assertEquals("S2", result!!.endStation.id)
            assertEquals(listOf("S0", "S1", "S2"), result.completedPath.path.map { it.id })
            assertEquals(135.0, result.completedPath.totalDistanceKm, 1e-3)
            assertTrue(service.state.value is JourneyTimerService.TimerState.Completed)
        } finally {
            service.stop()
        }
    }
}
