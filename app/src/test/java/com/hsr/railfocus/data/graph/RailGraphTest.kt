package com.hsr.railfocus.data.graph

import com.hsr.railfocus.data.local.dataaccess.EdgeDataAccess
import com.hsr.railfocus.data.local.dataaccess.EdgeGeometryDataAccess
import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.entity.EdgeEntity
import com.hsr.railfocus.data.local.entity.EdgeGeometryEntity
import com.hsr.railfocus.data.local.entity.StationEntity
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.journey.TrainSpeedModel
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.PolylineCodec
import io.mockk.clearAllMocks
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * 验证 RailGraph 使用真实高铁速度模型和途经站停站时间计算路径。
 */
class RailGraphTest {

    private val stationDataAccess: StationDataAccess = mockk()
    private val edgeDataAccess: EdgeDataAccess = mockk()
    private val edgeGeometryDataAccess: EdgeGeometryDataAccess = mockk()
    private lateinit var railGraph: RailGraph

    @Before
    fun setup() {
        clearAllMocks()
        coEvery { edgeGeometryDataAccess.getGeometriesForStations(any()) } returns emptyList()
        railGraph = RailGraph(stationDataAccess, edgeDataAccess, edgeGeometryDataAccess)
    }

    @Test
    fun `最快路径 - 包含中间站停站时间`() = runTest {
        // A -> B -> C，A 是起点，B 是途经站，C 是终点
        val edges = listOf(
            EdgeEntity(fromStationId = "A", toStationId = "B", distanceKm = 100.0),
            EdgeEntity(fromStationId = "B", toStationId = "C", distanceKm = 50.0),
        )
        val stations = listOf(
            StationEntity(id = "A", name = "A", displayName = "A", province = "", city = "", lat = 0.0, lon = 0.0, isMajor = false, tier = 3),
            StationEntity(id = "B", name = "B", displayName = "B", province = "", city = "", lat = 0.0, lon = 0.0, isMajor = false, tier = 3),
            StationEntity(id = "C", name = "C", displayName = "C", province = "", city = "", lat = 0.0, lon = 0.0, isMajor = false, tier = 3),
        )

        coEvery { edgeDataAccess.getAllEdges() } returns edges
        coEvery { stationDataAccess.getAll() } returns stations
        coEvery { stationDataAccess.getStationsByIds(any()) } returns stations

        val result = railGraph.findFastestPath("A", "C")
        assertNotNull(result)

        val speedModel = TrainSpeedModel()
        val abTime = speedModel.computeTravelTimeMinutes(100f)
        val bcTime = speedModel.computeTravelTimeMinutes(50f)
        // 途经站 B 随机停靠 1-2 分钟（按车站 ID 确定）
        val expectedTotal = abTime + bcTime + RailGraph.dwellMinutesFor("B")

        assertEquals(expectedTotal, result!!.totalDurationMin)
        assertEquals(150.0, result.totalDistanceKm, 0.0)
    }

    @Test
    fun `直达路径 - 不包含停站时间`() = runTest {
        val edges = listOf(
            EdgeEntity(fromStationId = "A", toStationId = "B", distanceKm = 100.0),
        )
        val stations = listOf(
            StationEntity(id = "A", name = "A", displayName = "A", province = "", city = "", lat = 0.0, lon = 0.0, isMajor = false, tier = 3),
            StationEntity(id = "B", name = "B", displayName = "B", province = "", city = "", lat = 0.0, lon = 0.0, isMajor = false, tier = 3),
        )

        coEvery { edgeDataAccess.getAllEdges() } returns edges
        coEvery { stationDataAccess.getAll() } returns stations
        coEvery { stationDataAccess.getStationsByIds(any()) } returns stations

        val result = railGraph.findFastestPath("A", "B")
        assertNotNull(result)

        val speedModel = TrainSpeedModel()
        val expectedTime = speedModel.computeTravelTimeMinutes(100f)

        assertEquals(expectedTime, result!!.totalDurationMin)
    }

    @Test
    fun `可达站点 - 在合理时长内找到目的地`() = runTest {
        // A -> B 距离 100 km，真实运行时间约 22 分钟；给 30 分钟应可达。
        val edges = listOf(
            EdgeEntity(fromStationId = "A", toStationId = "B", distanceKm = 100.0),
        )
        val stations = listOf(
            StationEntity(id = "A", name = "A", displayName = "A", province = "", city = "", lat = 0.0, lon = 0.0, isMajor = false, tier = 3),
            StationEntity(id = "B", name = "B", displayName = "B", province = "", city = "", lat = 0.0, lon = 0.0, isMajor = false, tier = 3),
        )

        coEvery { edgeDataAccess.getAllEdges() } returns edges
        coEvery { stationDataAccess.getAll() } returns stations
        coEvery { stationDataAccess.getStationsByIds(any()) } returns stations

        val reachable = railGraph.findStationsByDuration("A", durationMin = 30, tolerance = 10)
        assertTrue("100km 在 30±10 分钟内应可达 B", reachable.any { it.id == "B" })
    }

    @Test
    fun `可达站点 - 时间不足时无目的地`() = runTest {
        // A -> B 距离 100 km，真实运行时间约 22 分钟；给 5 分钟应不可达。
        val edges = listOf(
            EdgeEntity(fromStationId = "A", toStationId = "B", distanceKm = 100.0),
        )
        val stations = listOf(
            StationEntity(id = "A", name = "A", displayName = "A", province = "", city = "", lat = 0.0, lon = 0.0, isMajor = false, tier = 3),
            StationEntity(id = "B", name = "B", displayName = "B", province = "", city = "", lat = 0.0, lon = 0.0, isMajor = false, tier = 3),
        )

        coEvery { edgeDataAccess.getAllEdges() } returns edges
        coEvery { stationDataAccess.getAll() } returns stations
        coEvery { stationDataAccess.getStationsByIds(any()) } returns stations

        val reachable = railGraph.findStationsByDuration("A", durationMin = 5, tolerance = 0)
        // 5 分钟时只有起点 A 自身在 [5,5] 范围内；B 需要约 22 分钟，不可达
        assertTrue("100km 在 5 分钟内不可达 B", reachable.none { it.id == "B" })
        assertTrue("起点 A 不应被作为目的地返回", reachable.none { it.id == "A" })
    }

    @Test
    fun `按限速寻路 - 优先选择更快的350高铁而非较短的120普铁`() = runTest {
        // A -> H -> C（高铁 350 km/h，总距 160km）vs A -> L -> C（普铁 120 km/h，总距 130km）
        val edges = listOf(
            EdgeEntity(fromStationId = "A", toStationId = "H", distanceKm = 80.0, lineName = "京沪高铁", maxSpeedKmh = 350),
            EdgeEntity(fromStationId = "H", toStationId = "C", distanceKm = 80.0, lineName = "京沪高铁", maxSpeedKmh = 350),
            EdgeEntity(fromStationId = "A", toStationId = "L", distanceKm = 65.0, lineName = "京沪铁路", maxSpeedKmh = 120),
            EdgeEntity(fromStationId = "L", toStationId = "C", distanceKm = 65.0, lineName = "京沪铁路", maxSpeedKmh = 120),
        )
        val stations = listOf("A", "H", "L", "C").map { id ->
            StationEntity(id = id, name = id, displayName = id, province = "", city = "", lat = 0.0, lon = 0.0, isMajor = false, tier = 3)
        }
        coEvery { edgeDataAccess.getAllEdges() } returns edges
        coEvery { stationDataAccess.getAll() } returns stations

        val result = railGraph.findFastestPath("A", "C")
        assertNotNull(result)
        assertEquals(listOf("A", "H", "C"), result!!.path.map { it.id })
        assertEquals("京沪高铁", result.edges.first().lineName)
        assertEquals(350, result.edges.first().maxSpeedKmh)
    }

    @Test
    fun `真实折线加载 - 支持反向自动翻转与缺失回退`() = runTest {
        val curve = listOf(
            GeoPoint(32.0, 118.8),
            GeoPoint(32.15, 119.1),
            GeoPoint(32.2, 119.4),
        )
        val encoded = PolylineCodec.encode(curve)
        coEvery { edgeGeometryDataAccess.getGeometriesForStations(any()) } returns listOf(
            EdgeGeometryEntity(fromStationId = "A", toStationId = "B", polyline = encoded)
        )

        val stA = Station(id = "A", name = "A", lat = 32.0, lng = 118.8)
        val stB = Station(id = "B", name = "B", lat = 32.2, lng = 119.4)
        val stC = Station(id = "C", name = "C", lat = 31.8, lng = 120.0)

        // 反向 B -> A 应自动翻转折线；缺失段 A -> C 回退两点直连
        val segments = railGraph.getRouteSegmentGeometries(listOf(stB, stA, stC))
        assertEquals(2, segments.size)
        assertEquals(3, segments[0].size)
        assertEquals(32.2, segments[0].first().lat, 1e-4)
        assertEquals(32.0, segments[0].last().lat, 1e-4)
        assertEquals(2, segments[1].size)
        assertEquals(31.8, segments[1].last().lat, 1e-4)
    }
}
