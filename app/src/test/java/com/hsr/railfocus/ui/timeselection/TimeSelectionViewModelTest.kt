package com.hsr.railfocus.ui.timeselection

import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.data.repository.StationRepository
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationCalculator
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.util.GeoPoint
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TimeSelectionViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var destinationCalculator: DestinationCalculator
    private lateinit var stationRepository: StationRepository
    private lateinit var railGraph: RailGraph

    private val origin = Station(
        id = "nanjing_south",
        name = "南京南",
        displayName = "南京南站",
        province = "江苏",
        city = "南京",
        lat = 31.9689,
        lng = 118.7979,
    )

    private val zhenjiang = Station(
        id = "zhenjiang",
        name = "镇江",
        displayName = "镇江站",
        province = "江苏",
        city = "镇江",
        lat = 32.2010,
        lng = 119.4310,
    )

    private val changzhou = Station(
        id = "changzhou",
        name = "常州",
        displayName = "常州站",
        province = "江苏",
        city = "常州",
        lat = 31.7875,
        lng = 119.9740,
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        destinationCalculator = mockk()
        stationRepository = mockk()
        railGraph = mockk()
        coEvery { railGraph.canDepart(any()) } returns true
        every { destinationCalculator.hasCache(any(), any()) } returns true
        coEvery { railGraph.getRouteSegmentGeometries(any()) } returns listOf(
            listOf(GeoPoint(31.9689, 118.7979), GeoPoint(32.2010, 119.4310))
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `没有符合时长的目的地时只有接入路网的站能说走就走`() = runTest(testDispatcher) {
        coEvery { destinationCalculator.calculateDestinations(any(), 15) } returns emptyList()
        coEvery { railGraph.canDepart(changzhou.id) } returns false
        val vm = TimeSelectionViewModel(destinationCalculator, stationRepository, railGraph)
        vm.setStartStation(origin)
        waitUntil { vm.uiState.value.selectedDestination != null }
        assertTrue(vm.uiState.value.destinations.single().isJustGo)

        vm.setStartStation(changzhou)
        waitUntil { !vm.uiState.value.isCalculating }
        assertTrue(vm.uiState.value.destinations.isEmpty())
        assertEquals(null, vm.uiState.value.selectedDestination)
    }

    @Test
    fun `15分钟档位在最前面插入说走就走且默认选中最近常规站`() = runTest(testDispatcher) {
        val regular15 = DestinationOption(
            station = zhenjiang,
            travelTimeMinutes = 15,
            distance = 62.0,
            recommendationScore = 0.0,
            pathStations = listOf(origin, zhenjiang),
        )
        coEvery { destinationCalculator.calculateDestinations(origin, 15) } returns listOf(regular15)

        val vm = TimeSelectionViewModel(destinationCalculator, stationRepository, railGraph)
        vm.setStartStation(origin)
        advanceUntilIdle()
        // onDurationSelected 在 Dispatchers.Default 执行，等待状态收敛
        waitUntil { vm.uiState.value.destinations.size == 2 }

        val state = vm.uiState.value
        assertEquals(2, state.destinations.size)
        assertTrue(state.destinations[0].isJustGo)
        assertEquals(zhenjiang.id, state.destinations[1].station.id)
        assertEquals(1, state.selectedDestinationIndex)
        assertFalse(state.selectedDestination!!.isJustGo)
        assertEquals(zhenjiang.id, state.selectedDestination.station.id)
    }

    @Test
    fun `非15分钟档位不插入说走就走保持常规目的地列表`() = runTest(testDispatcher) {
        val regular15 = DestinationOption(
            station = zhenjiang,
            travelTimeMinutes = 15,
            distance = 62.0,
            recommendationScore = 0.0,
            pathStations = listOf(origin, zhenjiang),
        )
        val regular30 = DestinationOption(
            station = changzhou,
            travelTimeMinutes = 30,
            distance = 130.0,
            recommendationScore = 0.0,
            pathStations = listOf(origin, zhenjiang, changzhou),
        )
        coEvery { destinationCalculator.calculateDestinations(origin, 15) } returns listOf(regular15)
        coEvery { destinationCalculator.calculateDestinations(origin, 30) } returns listOf(regular30)

        val vm = TimeSelectionViewModel(destinationCalculator, stationRepository, railGraph)
        vm.setStartStation(origin)
        waitUntil { vm.uiState.value.destinations.size == 2 }

        vm.onDurationSelected(30)
        waitUntil { vm.uiState.value.destinations.size == 1 && vm.uiState.value.selectedDuration == 30 }

        val state = vm.uiState.value
        assertEquals(1, state.destinations.size)
        assertFalse(state.destinations[0].isJustGo)
        assertEquals(changzhou.id, state.selectedDestination!!.station.id)
    }

    @Test
    fun `选中最前面的说走就走卡片时清空路线预览`() = runTest(testDispatcher) {
        val regular15 = DestinationOption(
            station = zhenjiang,
            travelTimeMinutes = 15,
            distance = 62.0,
            recommendationScore = 0.0,
            pathStations = listOf(origin, zhenjiang),
        )
        coEvery { destinationCalculator.calculateDestinations(origin, 15) } returns listOf(regular15)

        val vm = TimeSelectionViewModel(destinationCalculator, stationRepository, railGraph)
        vm.setStartStation(origin)
        waitUntil { vm.uiState.value.destinations.size == 2 }

        vm.onDestinationSelected(0)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(0, state.selectedDestinationIndex)
        assertTrue(state.selectedDestination!!.isJustGo)
        assertTrue(state.selectedRouteSegments.isEmpty())
    }

    private fun waitUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
    }
}
