package com.hsr.railfocus.domain.service

import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.data.local.dataaccess.EdgeDataAccess
import com.hsr.railfocus.data.local.dataaccess.EdgeGeometryDataAccess
import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.dataaccess.VisitedStationDataAccess
import com.hsr.railfocus.data.local.entity.EdgeEntity
import com.hsr.railfocus.data.local.entity.StationEntity
import com.hsr.railfocus.domain.model.Station
import io.mockk.clearAllMocks
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

class JustGoRoutePlannerTest {

    private val stationDataAccess: StationDataAccess = mockk()
    private val edgeDataAccess: EdgeDataAccess = mockk()
    private val edgeGeometryDataAccess: EdgeGeometryDataAccess = mockk()
    private val visitedStationDataAccess: VisitedStationDataAccess = mockk()
    private lateinit var railGraph: RailGraph
    private lateinit var planner: JustGoRoutePlanner

    @Before
    fun setup() {
        clearAllMocks()
        coEvery { edgeGeometryDataAccess.getGeometriesForStations(any()) } returns emptyList()
        coEvery { visitedStationDataAccess.getAllVisitedStationIds() } returns emptyList()
        railGraph = RailGraph(stationDataAccess, edgeDataAccess, edgeGeometryDataAccess)
        planner = JustGoRoutePlanner(railGraph, visitedStationDataAccess)
    }

    private fun stationEntity(id: String) = StationEntity(
        id = id,
        name = id,
        displayName = "${id}站",
        province = "江苏",
        city = id,
        lat = 32.0,
        lon = 118.0,
        isMajor = false,
        tier = 3,
    )

    private fun station(id: String) = Station(
        id = id,
        name = id,
        displayName = "${id}站",
        province = "江苏",
        city = id,
        lat = 32.0,
        lng = 118.0,
    )

    @Test
    fun failedHistoryReadFallsBackButCancellationStopsPlanning() = runTest {
        coEvery { visitedStationDataAccess.getAllVisitedStationIds() } throws IllegalStateException()
        assertEquals(emptySet<String>(), planner.loadVisitedStationIds())
        coEvery { visitedStationDataAccess.getAllVisitedStationIds() } throws CancellationException()
        val failure = runCatching { planner.loadVisitedStationIds() }.exceptionOrNull()
        assertEquals(CancellationException::class.java, failure?.javaClass)
    }

    @Test
    fun `优先选择直接相邻的未访问车站`() = runTest {
        // A 连接 B(已访问) 和 C(未访问)
        coEvery { edgeDataAccess.getAllEdges() } returns listOf(
            EdgeEntity(fromStationId = "A", toStationId = "B", distanceKm = 50.0),
            EdgeEntity(fromStationId = "A", toStationId = "C", distanceKm = 60.0),
        )
        coEvery { stationDataAccess.getAll() } returns listOf("A", "B", "C").map(::stationEntity)

        val leg = planner.pickNextLeg(
            currentStation = station("A"),
            previousStationId = null,
            historicallyVisitedIds = setOf("B"),
            sessionVisitedIds = setOf("A"),
            random = Random(42),
        )

        assertNotNull(leg)
        assertEquals("C", leg!!.edge.to.id)
    }

    @Test
    fun `周围均已访问时通过BFS朝最近未访问区域前进`() = runTest {
        // A -> B1(已访问) -> B2(已访问)
        // A -> C1(已访问) -> C2(未访问)
        coEvery { edgeDataAccess.getAllEdges() } returns listOf(
            EdgeEntity(fromStationId = "A", toStationId = "B1", distanceKm = 50.0),
            EdgeEntity(fromStationId = "B1", toStationId = "B2", distanceKm = 50.0),
            EdgeEntity(fromStationId = "A", toStationId = "C1", distanceKm = 50.0),
            EdgeEntity(fromStationId = "C1", toStationId = "C2", distanceKm = 50.0),
        )
        coEvery { stationDataAccess.getAll() } returns listOf("A", "B1", "B2", "C1", "C2").map(::stationEntity)

        val leg = planner.pickNextLeg(
            currentStation = station("A"),
            previousStationId = null,
            historicallyVisitedIds = setOf("B1", "B2", "C1"),
            sessionVisitedIds = setOf("A"),
            random = Random(7),
        )

        assertNotNull(leg)
        assertEquals("C1", leg!!.edge.to.id)
    }

    @Test
    fun `非尽头站不原路折返且尽头站允许掉头`() = runTest {
        // A - B - C，在 B 处从 A 来，全部已访问时应继续前往 C；到 C 处为尽头站则掉头回 B
        coEvery { edgeDataAccess.getAllEdges() } returns listOf(
            EdgeEntity(fromStationId = "A", toStationId = "B", distanceKm = 50.0),
            EdgeEntity(fromStationId = "B", toStationId = "C", distanceKm = 50.0),
        )
        coEvery { stationDataAccess.getAll() } returns listOf("A", "B", "C").map(::stationEntity)

        val fromB = planner.pickNextLeg(
            currentStation = station("B"),
            previousStationId = "A",
            historicallyVisitedIds = setOf("A", "B", "C"),
            sessionVisitedIds = setOf("A", "B"),
            random = Random(1),
        )
        assertEquals("C", fromB?.edge?.to?.id)

        val fromC = planner.pickNextLeg(
            currentStation = station("C"),
            previousStationId = "B",
            historicallyVisitedIds = setOf("A", "B", "C"),
            sessionVisitedIds = setOf("A", "B", "C"),
            random = Random(1),
        )
        assertEquals("B", fromC?.edge?.to?.id)
    }
}
