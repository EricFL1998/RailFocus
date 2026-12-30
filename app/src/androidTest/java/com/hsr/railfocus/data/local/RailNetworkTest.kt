package com.hsr.railfocus.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.data.repository.StationRepository
import com.hsr.railfocus.domain.service.DestinationCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RailNetworkTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = RailDatabase.getInstance(context)
    private val stations = StationRepository(db.stationDataAccess())
    private val graph = RailGraph(db.stationDataAccess(), db.edgeDataAccess(), db.edgeGeometryDataAccess())

    @Test
    fun repairedStationsOfferRoutesOnTheirActualRailwayLines() = runBlocking(Dispatchers.IO) {
        // 读取随 APK 安装的路网，只在内存里模拟空的到访记录。
        val userDb = Room.inMemoryDatabaseBuilder(context, UserDatabase::class.java).build()
        try {
            val calculator = DestinationCalculator(graph, userDb.visitedStationDataAccess())
            val routes = listOf(
                Triple("满洲里", "海拉尔", "滨洲线"),
                Triple("延安", "西安北", "包西高速线"),
                Triple("鄂尔多斯", "呼和浩特", "呼鄂线"),
                Triple("五台山北", "太原东", "北同蒲线"),
                Triple("吴堡", "柳林南", "太中线"),
                Triple("安江", "洞口", "怀衡线"),
                Triple("长汀南", "冠豸山南", "赣瑞龙线"),
                Triple("雁石坪", "安多", "青藏线"),
                Triple("榆林南", "米脂北", "包西高速线"),
                Triple("舟山", "宁波东站", "甬舟铁路"),
                Triple("周口西", "漯河西", "平漯周高速铁路"),
                Triple("黄尾", "霍山", "六庆高速线"),
                Triple("桐柏北", "信阳东", "南信合高速线"),
                Triple("信阳", "罗山南", "宁西线"),
            )
            for ((from, to, line) in routes) {
                val label = "$from → $to"
                val start = requireNotNull(stations.getStationById(from))
                assertTrue(label, graph.canDepart(from))
                val path = requireNotNull(graph.findFastestPath(from, to)) { label }
                assertEquals(label, line, path.edges.single().lineName)
                assertTrue(label, graph.getRouteSegmentGeometries(path.path).single().size > 2)
                val minutes = path.totalDurationMin.coerceIn(15, 300)
                val options = calculator.calculateDestinations(start, minutes)
                assertTrue("$label 未出现在 $minutes 分钟推荐中", options.any {
                    it.station.id == to && it.pathStations.map { station -> station.id } == listOf(from, to)
                })
            }
        } finally {
            userDb.close()
        }
    }

    @Test
    fun throughServicesFollowPublishedStationOrder() = runBlocking(Dispatchers.IO) {
        val routes = listOf(
            "德惠西" to listOf("德惠西", "扶余北", "双城北", "哈尔滨西"),
            "沈阳北" to listOf("沈阳北", "伯官", "抚顺", "新宾", "通化", "白山东", "江源东", "长白山西", "长白山"),
            "东丰" to listOf("东丰", "梅河口", "柳河", "三源浦", "通化"),
            "合肥西" to listOf("合肥西", "定远东", "明光西"),
            "蚌埠南" to listOf("蚌埠南", "定远", "滁州"),
            "惠山" to listOf("惠山", "太湖西", "宜兴"),
            "南京" to listOf("南京", "禄口机场", "溧水西", "高淳", "宣州", "宣城"),
            "全椒" to listOf("全椒", "浦口南", "南京南"),
            "兰州西" to listOf("兰州西", "民和南", "海东", "海东西"),
            "龙山北" to listOf("龙山北", "桑植", "张家界西"),
            "重庆" to listOf("重庆", "重庆东"),
            "延安" to listOf("延安", "延安新区", "延川", "清涧北", "绥德西", "米脂北", "榆林南"),
            "黄骅新" to listOf("黄骅南", "黄骅东", "黄骅港"),
            "海拉尔" to listOf("海拉尔", "牙克石", "杜尔伯特"),
            "四团" to listOf("四团", "上海金山", "平湖市", "嘉兴南"),
            "红安东" to listOf("红安", "麻城西", "武汉新洲", "黄州"),
            "金湖" to listOf("金湖", "天长", "六合西"),
            "南阳东" to listOf(
                "南阳东", "唐河北", "泌阳", "桐柏北", "信阳东", "罗山", "息县",
                "潢川南", "商城", "固始", "金寨东", "六安北", "合肥南",
            ),
            "唐河" to listOf("唐河", "桐柏", "信阳", "罗山"),
            "金寨东" to listOf("金寨东", "南溪", "麻城北"),
        )
        val departures = stations.searchDepartures("").associateBy { it.name }
        val nanxi = stations.searchDepartures("南溪").filter { it.name == "南溪" }
        assertEquals(setOf("安徽省", "四川省"), nanxi.map { it.province }.toSet())
        for ((from, expected) in routes) {
            val destination = departures.getValue(expected.last())
            val path = requireNotNull(graph.findFastestPath(from, destination.id))
            assertEquals(expected, path.path.map { it.name })
        }
        for (id in listOf("珏山所", "八斗", "达琼果", "唐古拉", "麻元", "阿荣旗")) {
            assertTrue(id, stations.getStationById(id) == null)
        }
    }

    @Test
    fun searchOnlyOffersActualDepartureStations() = runBlocking(Dispatchers.IO) {
        val results = stations.searchDepartures("").associateBy { it.id }
        for (station in stations.getAllStations()) {
            assertTrue(station.name, graph.canDepart(station.id))
            assertTrue(station.id, station.id in results)
            assertEquals(station, stations.getStationById(station.id))
        }
    }

    @Test
    fun onlyCurrentNamesAreSearchableWhileSavedIdsStillResolve() = runBlocking(Dispatchers.IO) {
        for (old in listOf("书院", "上杭北", "肃宁东", "松江南", "泰康", "麻元", "江浦", "黄骅新", "珠三角枢纽机场")) {
            assertTrue("搜索仍出现旧名 $old", stations.searchDepartures(old).isEmpty())
        }
        for (old in listOf("潢川西", "巴东北", "鳌江", "绅坊", "阿房宫", "乐都南", "民和东")) {
            assertTrue(old, stations.searchDepartures(old).isEmpty())
        }
        val names = mapOf(
            "潢川西" to "潢川南", "巴东北" to "巴东", "鳌江" to "平阳", "绅坊" to "乐清东",
            "阿房宫" to "西安西", "乐都南" to "海东", "民和东" to "民和南", "江浦" to "浦口南",
            "书院" to "杨桥", "上杭北" to "上杭", "肃宁东" to "肃宁河间",
            "文庙" to "泊头东", "黄骅新" to "黄骅南", "珠三角枢纽机场" to "佛肇",
            "松江南" to "上海松江", "泰康" to "杜尔伯特", "松山湖北" to "松山湖北", "西九龙" to "香港西九龙",
            "罗山南" to "罗山",
        )
        for ((id, current) in names) {
            val station = requireNotNull(stations.getStationById(id))
            assertEquals(current, station.name)
            val match = stations.searchDepartures(current).single { it.name == current }
            assertEquals(current, station, match)
        }
    }
}
