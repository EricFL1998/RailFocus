"""Offline regression checks on the shipped China network. No OSM extract needed."""

from itertools import pairwise
import sqlite3
import unittest

if __package__:
    from .check_edges import ASSETS, SCENERY_RUN, read_index, validate
else:
    from check_edges import ASSETS, SCENERY_RUN, read_index, validate


class ChinaRailTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        url = (ASSETS / "databases/rail_focus.db").as_uri()
        cls.db = sqlite3.connect(url + "?mode=ro", uri=True)
        cls.stations = dict(cls.db.execute("SELECT id, name FROM stations"))
        cls.lines = {frozenset((a, b)): name for a, b, name in cls.db.execute(
            "SELECT from_id,to_id,line FROM edges"
        )}

    @classmethod
    def tearDownClass(cls):
        cls.db.close()

    def test_graph_and_scenery(self):
        validate(self.db)

    def test_riverside_sections_leave_room_for_fields_and_skip_brief_crossings(self):
        profiles = read_index("window_scenery.tsv")
        for leg in [("太仓", "常熟"), ("南京南", "镇江南"), ("武汉", "红安西")]:
            with self.subTest(leg=leg):
                self.assertIn("F", profiles[leg])
                self.assertIn("W", profiles[leg])
        for leg, profile in profiles.items():
            for scene, count in SCENERY_RUN.findall(profile):
                if scene == "W":
                    self.assertGreaterEqual(int(count), 8, leg)

    def test_named_corridors(self):
        paths = {
            "沪蓉线": "全椒 江浦 南京南",
            "宁宣高速线": "南京 禄口机场 溧水西 高淳 宣州 宣城",
            "沈佳高速线": "沈阳北 伯官 抚顺 新宾 通化 白山东 江源东 长白山西 长白山",
            "京哈高速线": "德惠西 扶余北 双城北 哈尔滨西",
            "兰新客专线": "兰州西 民和东 乐都南 海东西",
            "京沪高铁": "蚌埠南 定远 滁州",
            "合新高速线": "合肥西 定远东 明光西",
            "盐宜高速线": "惠山 太湖西 宜兴",
            "渝厦高速线": "龙山北 桑植 张家界西 牛车河 桃源",
            "梅集线": "梅河口 柳河 三源浦 通化",
            "西成客专线": "西安北 阿房宫 鄠邑",
        }
        for line, stations in paths.items():
            for key in pairwise(stations.split()):
                with self.subTest(pair=key):
                    self.assertEqual(line, self.lines.get(frozenset(key)))
        for invalid in ("全椒 南京南", "定远 定远东", "扶余北 梅河口", "通化 哈尔滨西",
                        "惠山 宜兴", "沈阳北 长白山", "合肥西 明光西", "肥西 太湖西"):
            self.assertNotIn(frozenset(invalid.split()), self.lines)

    def test_names_locations_and_duplicate_ids(self):
        for sid, current in {
            "江浦": "浦口南", "民和东": "民和南", "乐都南": "海东", "阿房宫": "西安西",
            "保康": "保康县", "普湾": "金普", "蓟县": "蓟州",
        }.items():
            self.assertEqual(current, self.stations[sid])
        for sid in "潢川西 巴东北 鳌江 绅坊 化稍营 长风街所 获鹿所 江口 凤滩 梧州蒙山 深井".split():
            self.assertNotIn(sid, self.stations)
        for sid, province, city, lat, lon in [
            ("通化", "吉林", "通化", 41.7756, 125.9158),
            ("梅河口", "吉林", "通化", 42.5328, 125.6778),
            ("台前东", "河南", "濮阳", 36.0067, 115.9239),
            ("太湖西", "江苏", "无锡", 31.5936, 120.0802),
        ]:
            with self.subTest(station=sid):
                row = self.db.execute("SELECT province,city,lat,lon FROM stations WHERE id=?", (sid,)).fetchone()
                self.assertEqual(row[:2], (province, city))
                self.assertAlmostEqual(row[2], lat, delta=0.001)
                self.assertAlmostEqual(row[3], lon, delta=0.001)


if __name__ == "__main__":
    unittest.main()
