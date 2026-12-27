"""Offline regression checks for the Japanese passenger and Shinkansen networks."""

from collections import deque
from contextlib import closing
import csv
from importlib.util import find_spec
from itertools import pairwise
from pathlib import Path
import sqlite3
import unittest
from unittest.mock import patch

from scripts.check_edges import decode_polyline, distance_km


PACKAGE = Path(__file__).resolve().parents[1] / "RailDataSet/jp"
DATABASE = PACKAGE / "rail_focus_shinkansen.db"


class JapanRailTest(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(DATABASE.as_uri() + "?mode=ro", uri=True)
        self.addCleanup(self.db.close)
        self.stations = {
            sid: (name, (lat, lon))
            for sid, name, lat, lon in self.db.execute("SELECT id, name, lat, lon FROM stations")
        }
        self.graph = {name: set() for name, _ in self.stations.values()}
        for a, b in self.db.execute("SELECT from_id, to_id FROM edges"):
            first, second = self.stations[a][0], self.stations[b][0]
            self.graph[first].add(second)
            self.graph[second].add(first)

    def routes(self, start):
        paths = {start: [start]}
        queue = deque([start])
        while queue:
            station = queue.popleft()
            for neighbor in self.graph[station]:
                if neighbor not in paths:
                    paths[neighbor] = paths[station] + [neighbor]
                    queue.append(neighbor)
        return paths

    def test_tokaido_station_order(self):
        expected = ("東京 品川 新横浜 小田原 熱海 三島 新富士 静岡 掛川 浜松 豊橋 三河安城 "
                    "名古屋 岐阜羽島 米原 京都 新大阪").split()
        self.assertEqual(self.routes("東京")["新大阪"], expected)

    def test_northern_junctions(self):
        self.assertEqual(self.graph["大宮"], {"上野", "小山", "熊谷"})
        self.assertEqual(self.graph["高崎"], {"本庄早稲田", "上毛高原", "安中榛名"})
        self.assertEqual(self.routes("小山")["安中榛名"], "小山 大宮 熊谷 本庄早稲田 高崎 安中榛名".split())
        self.assertEqual(self.routes("新青森")["新函館北斗"], "新青森 奥津軽いまべつ 木古内 新函館北斗".split())

    def test_west_kyushu_has_no_conventional_link(self):
        west = self.routes("武雄温泉")
        self.assertEqual(west["長崎"], "武雄温泉 嬉野温泉 新大村 諫早 長崎".split())
        self.assertEqual(set(west), set(west["長崎"]))
        self.assertEqual(set(self.routes("博多")), self.graph.keys() - west.keys())

    def test_station_metadata_matches_the_packaged_snapshot(self):
        with DATABASE.with_name("stations.tsv").open(encoding="utf-8", newline="") as stream:
            expected = {
                ("JP-" + row["group_code"], row["name_ja"], row["name_zh"] + "站",
                 row["prefecture"], row["city"])
                for row in csv.DictReader(stream, delimiter="\t")
            }
        actual = self.db.execute("SELECT id, name, display_name, province, city FROM stations")
        self.assertEqual(set(actual), expected)

    def test_shinkansen_tracks(self):
        self.assertEqual(len(self.graph), 103)
        self.check_tracks(self.db, 103, 101)
        self.assertEqual(self.db.execute("SELECT count(DISTINCT line) FROM edges").fetchone(), (8,))

    def test_national_network(self):
        path = PACKAGE / "rail_focus.db"
        with closing(sqlite3.connect(path.as_uri() + "?mode=ro", uri=True)) as db:
            graph = self.check_tracks(db, 9046, 9529)
            self.assertEqual(db.execute("SELECT count(DISTINCT province) FROM stations").fetchone(), (47,))
            self.assertEqual(db.execute("SELECT count(*) FROM stations WHERE name='新富士'").fetchone(), (2,))
            for table in ("stations", "edges", "edge_geometries"):
                fields = "*" if table != "edges" else "from_id,to_id,line,distance_km,max_speed_kmh"
                query = f"SELECT {fields} FROM {table}"
                self.assertTrue(set(self.db.execute(query)) <= set(db.execute(query)))

        # MLIT maps the two northern approaches using interior vertices and
        # multiple sections. The JR East service calls at Oku on both sides.
        self.assertIn("JP-000088", graph["JP-000049"])  # 生田原 — 西留辺蘂
        self.assertEqual(graph["JP-003278"], {"JP-003505", "JP-003155"})  # 上野 — 尾久 — 赤羽
        self.assertIn("JP-008066", graph["JP-010190"])  # 松川町 — 稲荷町
        self.graph = graph
        mainland = self.routes("JP-003766")
        for sid in ("JP-000001", "JP-008163", "JP-009822", "JP-010047"):
            self.assertIn(sid, mainland)  # 稚内, 高松, 長崎, 鹿児島中央
        self.assertNotIn("JP-010138", mainland)  # 沖縄
        self.assertEqual(len(self.routes("JP-010138")), 19)

    def check_tracks(self, db, station_count, edge_count):
        self.assertEqual(db.execute("PRAGMA integrity_check").fetchall(), [("ok",)])
        stations = {}
        for sid, name, display, area, city, lat, lon in db.execute(
            "SELECT id, name, display_name, province, city, lat, lon FROM stations"
        ):
            self.assertRegex(sid, r"^JP-[0-9]{6}$")
            self.assertTrue(name and display and area and city and 24 < lat < 46 and 122 < lon < 146, sid)
            stations[sid] = (name, (lat, lon))
        self.assertEqual(len(stations), station_count)
        graph = {sid: set() for sid in stations}
        tracks = {(a, b): encoded for a, b, encoded in db.execute(
            "SELECT from_id, to_id, polyline FROM edge_geometries"
        )}
        self.assertEqual(len(tracks), edge_count)
        for a, b, first, second, line, km, speed in db.execute(
            "SELECT from_id, to_id, from_name, to_name, line, distance_km, max_speed_kmh FROM edges"
        ):
            with self.subTest(edge=(a, b)):
                self.assertLess(a, b)
                graph[a].add(b)
                graph[b].add(a)
                self.assertEqual((first, second), (stations[a][0], stations[b][0]))
                self.assertTrue(line and 0 < km and 60 <= speed <= 320)
                points = decode_polyline(tracks.pop((a, b)), (a, b))
                self.assertLess(distance_km(points[0], stations[a][1]), 0.001)
                self.assertLess(distance_km(points[-1], stations[b][1]), 0.001)
                length = sum(distance_km(p, q) for p, q in pairwise(points))
                self.assertAlmostEqual(length, km, delta=0.01)
        self.assertFalse(tracks)
        self.assertTrue(all(graph.values()))
        return graph


@unittest.skipUnless(find_spec("networkx"), "Install NetworkX to test the importer")
class JapanRailImportTest(unittest.TestCase):
    def test_only_reviewed_branch_paths_are_exported(self):
        from scripts import build_japan_rail as jp

        route = ("JR", "試験線")
        props = {"N02_001": "11", "N02_002": "2"}
        stations = []
        tracks = []
        for code, name, lon in [("000001", "東", 139.0), ("000002", "中央", 139.1),
                                ("000003", "東", 139.2), ("000004", "北", 139.3)]:
            platform = [(35, lon), (35, lon + 0.002)]
            stations.append((route, {**props, "N02_005": name, "N02_005c": code,
                                     "N02_005g": code}, platform))
            tracks.append((route, props, platform))
        # Reversed sections on the first link, then a three-way junction.
        bend, fork = (35.01, 139.05), (35.01, 139.16)
        for point, other in [(bend, stations[0][2][-1]), (stations[1][2][0], bend),
                             (stations[1][2][-1], fork), (stations[2][2][0], fork),
                             (stations[3][2][0], fork)]:
            tracks.append((route, props, [point, other]))
        with patch.object(jp, "features", side_effect=[stations, tracks] * 2):
            with self.assertRaisesRegex(ValueError, "Unreviewed branch"):
                jp.inventory(None, {})
            rules = {(route, "中央,東,北"): [("中央", "東"), ("中央", "北")]}
            names, pins, _, _, links, _ = jp.inventory(None, rules)
        self.assertEqual(len(names), 4)
        self.assertEqual([(e.a, e.b) for e in links], [
            ("JP-000001", "JP-000002"), ("JP-000002", "JP-000003"), ("JP-000002", "JP-000004")
        ])
        points = decode_polyline(links[0].polyline, "test")
        self.assertLess(distance_km(points[0], pins["JP-000001"]), 0.001)
        self.assertIn(bend, points)
        self.assertLess(distance_km(points[-1], pins["JP-000002"]), 0.001)
