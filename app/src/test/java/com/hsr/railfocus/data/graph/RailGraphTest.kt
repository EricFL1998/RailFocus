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

    private fun network(vararg edges: EdgeEntity) {
        coEvery { edgeDataAccess.getAllEdges() } returns edges.toList()
        coEvery { stationDataAccess.getAll() } returns edges
            .flatMap { listOf(it.fromStationId, it.toStationId) }
            .distinct()
            .map { id -> StationEntity(id, id, id, "", "", 0.0, 0.0, false, 3) }
    }

    private fun edge(from: String, to: String, km: Double, speed: Int = 30) = EdgeEntity(
        fromStationId = from,
        toStationId = to,
        distanceKm = km,
        lineName = "$from-$to",
        maxSpeedKmh = speed,
    )

    @Test
    fun `更快的绕行可替换较早发现的直达路径但按里程仍选直达`() = runTest {
        network(edge("A", "C", 8.0, speed = 10), edge("A", "B", 5.0), edge("B", "C", 4.0))
        val fastest = requireNotNull(railGraph.findFastestPath("A", "C"))
        val shortest = requireNotNull(railGraph.findShortestPath("A", "C"))

        assertEquals(listOf("A", "B", "C"), fastest.path.map { it.id })
        assertEquals(listOf("A-B", "B-C"), fastest.edges.map { it.lineName })
        assertEquals(listOf(10, 8), fastest.edges.map { it.durationMin })
        assertEquals(18 + RailGraph.dwellMinutesFor("B"), fastest.totalDurationMin)
        assertEquals(9.0, fastest.totalDistanceKm, 0.0)
        assertEquals(listOf("A", "C"), shortest.path.map { it.id })
        assertEquals(48, shortest.totalDurationMin)
        assertEquals(8.0, shortest.totalDistanceKm, 0.0)
        assertEquals(10, shortest.edges.single().maxSpeedKmh)

        val paths = railGraph.findAllReachablePathsWithinDuration("A", 48, toleranceMin = 0)
        assertEquals(fastest, paths["C"])
        assertEquals(listOf("C", "B"), paths.keys.toList())
        val times = railGraph.findStationsWithinDurationWithTime("A", 48)
        assertEquals(listOf("B", "C"), times.keys.toList())
        assertEquals(paths.mapValues { it.value.totalDurationMin }, times)
    }

    @Test
    fun `时间窗包含两侧端点且允许通过时间窗之外的中间站`() = runTest {
        network(edge("A", "E", 10.0), edge("A", "F", 10.5), edge("A", "B", 4.5), edge("B", "C", 0.5))
        // A-B 9 分钟，中途停 1 分钟，B-C 1 分钟，A-E 20 分钟，A-F 21 分钟。
        val paths = railGraph.findAllReachablePathsWithinDuration("A", 15, toleranceMin = 5, minDurationMin = 11)
        assertEquals(mapOf("C" to 11, "E" to 20), paths.mapValues { it.value.totalDurationMin })
        assertEquals(railGraph.findFastestPath("A", "C"), paths["C"])
        assertEquals(listOf("C", "E"), railGraph.findStationsByDuration("A", 15, tolerance = 5).map { it.id })
        assertEquals(listOf("C"), railGraph.findStationsByDuration("A", 11, tolerance = 0).map { it.id })
        assertEquals(mapOf("B" to 9), railGraph.findStationsWithinDurationWithTime("A", 10))
    }

    @Test
    fun `等时等距的两条路线保留先发现的前驱`() = runTest {
        network(edge("A", "D", 3.0), edge("A", "B", 3.0), edge("D", "C", 3.0), edge("B", "C", 3.0))
        val path = requireNotNull(railGraph.findFastestPath("A", "C"))
        assertEquals(listOf("A", "D", "C"), path.path.map { it.id })
        assertEquals(path, railGraph.findShortestPath("A", "C"))
        assertEquals(path, railGraph.findAllReachablePathsWithinDuration("A", 13, toleranceMin = 0)["C"])
    }

    @Test
    fun `同站路径为零且不可达和未知站不会出现在结果中`() = runTest {
        network(edge("A", "B", 5.0), edge("C", "D", 5.0))
        val same = requireNotNull(railGraph.findFastestPath("A", "A"))
        assertEquals(listOf("A"), same.path.map { it.id })
        assertEquals(0, same.totalDurationMin)
        assertEquals(0.0, same.totalDistanceKm, 0.0)
        assertTrue(same.edges.isEmpty())
        assertEquals(same, railGraph.findShortestPath("A", "A"))
        assertNull(railGraph.findFastestPath("A", "C"))
        assertNull(railGraph.findShortestPath("A", "unknown"))
        assertTrue(railGraph.findStationsWithinDurationWithTime("A", 0).isEmpty())
        assertTrue(railGraph.findAllReachablePathsWithinDuration("unknown", 30).isEmpty())
        assertEquals(setOf("B"), railGraph.findAllReachablePathsWithinDuration("A", 30).keys)
    }

    @Test
    fun `说走就走 - 单向入库区间两端都能发车而孤立站不能`() = runTest {
        coEvery { edgeDataAccess.getAllEdges() } returns listOf(
            EdgeEntity(fromStationId = "A", toStationId = "B", distanceKm = 50.0),
        )
        assertTrue(railGraph.canDepart("A"))
        assertTrue(railGraph.canDepart("B"))
        assertFalse(railGraph.canDepart("C"))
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
    fun `低限速区间按原值计时并传递到双向路径`() = runTest {
        coEvery { edgeDataAccess.getAllEdges() } returns listOf(
            EdgeEntity(fromStationId = "A", toStationId = "B", distanceKm = 10.0, maxSpeedKmh = 30),
            EdgeEntity(fromStationId = "B", toStationId = "C", distanceKm = 10.0, maxSpeedKmh = 0),
        )
        coEvery { stationDataAccess.getAll() } returns listOf("A", "B", "C").map { id ->
            StationEntity(id = id, name = id, displayName = id, province = "", city = "",
                lat = 0.0, lon = 0.0, isMajor = false, tier = 3)
        }

        val forward = requireNotNull(railGraph.findFastestPath("A", "C"))
        assertEquals(listOf(30, 60), forward.edges.map { it.maxSpeedKmh })
        assertEquals(20, forward.edges.first().durationMin)
        val reverse = requireNotNull(railGraph.findFastestPath("C", "A"))
        assertEquals(listOf(60, 30), reverse.edges.map { it.maxSpeedKmh })
        assertEquals(forward.totalDurationMin, reverse.totalDurationMin)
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

    @Test
    fun `历史多站路线解析 - 自动补全缺失中间站并对齐最新坐标与后续行程无缝衔接`() = runTest {
        // 新版 v2 物理路网：A -> B -> C -> D -> E
        val edges = listOf(
            EdgeEntity(fromStationId = "A", toStationId = "B", distanceKm = 30.0),
            EdgeEntity(fromStationId = "B", toStationId = "C", distanceKm = 25.0),
            EdgeEntity(fromStationId = "C", toStationId = "D", distanceKm = 22.0),
            EdgeEntity(fromStationId = "D", toStationId = "E", distanceKm = 21.0),
        )
        val stations = listOf(
            StationEntity("A", "A", "A", "", "", 29.80, 121.50, false, 3),
            StationEntity("B", "B", "B", "", "", 29.30, 121.40, false, 3),
            StationEntity("C", "C", "C", "", "", 28.88, 121.24, false, 3),
            StationEntity("D", "台州西", "台州西", "", "", 28.68915, 121.28647, false, 3),
            StationEntity("E", "温岭", "温岭", "", "", 28.48220, 121.32083, false, 3),
        )
        coEvery { edgeDataAccess.getAllEdges() } returns edges
        coEvery { stationDataAccess.getAll() } returns stations

        val abPoly = PolylineCodec.encode(listOf(GeoPoint(29.80, 121.50), GeoPoint(29.55, 121.46), GeoPoint(29.30, 121.40)))
        val bcPoly = PolylineCodec.encode(listOf(GeoPoint(29.30, 121.40), GeoPoint(29.09, 121.31), GeoPoint(28.88, 121.24)))
        val cdPoly = PolylineCodec.encode(listOf(GeoPoint(28.88, 121.24), GeoPoint(28.78, 121.27), GeoPoint(28.68915, 121.28647)))
        val dePoly = PolylineCodec.encode(listOf(GeoPoint(28.68915, 121.28647), GeoPoint(28.58, 121.30), GeoPoint(28.48220, 121.32083)))
        coEvery { edgeGeometryDataAccess.getGeometriesForStations(any()) } returns listOf(
            EdgeGeometryEntity("A", "B", abPoly),
            EdgeGeometryEntity("B", "C", bcPoly),
            EdgeGeometryEntity("C", "D", cdPoly),
            EdgeGeometryEntity("D", "E", dePoly),
        )

        // 旧版 v1 历史记录：包含 3 站 [A, B, 台州西]，跳过了 C，且旧台州西坐标偏移在黄岩区 (28.65, 121.25)
        val legacyTrip = listOf(
            Station(id = "A", name = "A", lat = 29.80, lng = 121.50),
            Station(id = "B", name = "B", lat = 29.30, lng = 121.40),
            Station(id = "D", name = "台州西", lat = 28.65, lng = 121.25),
        )
        // 新版 v2 后续旅程：[台州西, 温岭]
        val nextTrip = listOf(
            Station(id = "D", name = "台州西", lat = 28.68915, lng = 121.28647),
            Station(id = "E", name = "温岭", lat = 28.48220, lng = 121.32083),
        )

        val route1 = railGraph.resolveFullRoutePolyline(legacyTrip)
        val route2 = railGraph.resolveFullRoutePolyline(nextTrip)

        // 旧旅程应自动展开为 A -> B -> C -> D 的完整弯曲折线（共 7 个去重顶点）
        assertEquals(7, route1.size)
        // 关键验证：两段旅程在台州西处首尾严格无缝衔接，误差 < 1e-4
        assertEquals(route2.first().lat, route1.last().lat, 1e-4)
        assertEquals(route2.first().lng, route1.last().lng, 1e-4)
    }
}
