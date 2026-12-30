"""Offline checks for the Europe/Russia Room snapshot, independent of corridor QA."""

from collections import Counter
import csv
from itertools import pairwise
import json
import math
from pathlib import Path
import sqlite3
import unittest

from scripts.check_edges import decode_polyline, distance_km


DATABASE = Path(__file__).resolve().parents[1] / "RailDataSet/eur/rail_focus.db"


class EurasiaRailTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.db = sqlite3.connect(DATABASE.as_uri() + "?mode=ro", uri=True)
        cls.addClassCleanup(cls.db.close)
        cls.stations = {
            sid: (name, (lat, lon))
            for sid, name, lat, lon in cls.db.execute("SELECT id, name, lat, lon FROM stations")
        }
        cls.graph = {sid: set() for sid in cls.stations}
        for a, b in cls.db.execute("SELECT from_id, to_id FROM edges"):
            cls.graph[a].add(b)
            cls.graph[b].add(a)

    def test_room_schema_and_integrity(self):
        self.assertEqual(self.db.execute("PRAGMA integrity_check").fetchall(), [("ok",)])
        tables = {
            "stations": ("id name display_name province city lat lon is_major tier", ["id"]),
            "edges": ("id from_id from_name to_id to_name line distance_km source max_speed_kmh", ["id"]),
            "edge_geometries": ("from_id to_id polyline", ["from_id", "to_id"]),
        }
        for table, (columns, key) in tables.items():
            info = self.db.execute(f"PRAGMA table_info({table})").fetchall()
            self.assertCountEqual([c[1] for c in info], columns.split(), table)
            self.assertEqual([c[1] for c in sorted(info, key=lambda c: c[5]) if c[5]], key, table)

    def test_station_ids_coordinates_and_connections(self):
        self.assertTrue(self.stations)
        for sid, (name, (lat, lon)) in self.stations.items():
            self.assertRegex(sid, r"^EU-[NA][0-9]+$")
            self.assertTrue(name.strip() and -90 <= lat <= 90 and -180 <= lon <= 180, sid)
            self.assertTrue(self.graph[sid], f"Isolated station {sid} {name}")
            self.assertNotIn(sid, self.graph[sid], f"Self-loop at {sid}")

    def test_snapshot_and_exclusion_ledger(self):
        root = DATABASE.parent
        manifest = json.loads((root / "sources.json").read_bytes())
        self.assertEqual("261225", manifest["snapshot"])
        self.assertEqual(175, len({r["id"] for r in manifest["regions"]}))
        self.assertFalse(manifest["missing"] or manifest["errors"])

        def rows(filename):
            with (root / filename).open(encoding="utf-8", newline="") as stream:
                yield from csv.DictReader(stream, delimiter="\t")

        codes = {}
        records = Counter()
        excluded = set()
        for row in rows("stations.tsv"):
            sid = row["id"]
            self.assertEqual(self.stations[sid][0], row["name"])
            self.assertNotIn(sid, codes)
            self.assertNotIn(row["country"], ("", "ZZ"))
            codes[sid] = row["country"]
            records[row["country"]] += 1
        self.assertEqual(codes.keys(), self.stations.keys())
        for row in rows("excluded.tsv"):
            self.assertNotIn(row["id"], codes)
            self.assertNotIn(row["id"], excluded)
            excluded.add(row["id"])
            records[row["country"]] += 1
        borders = {(a, b) for a in self.graph for b in self.graph[a] if a < b and codes[a] != codes[b]}
        table = list(rows("cross_border.tsv"))
        self.assertEqual(len(borders), len(table))
        self.assertEqual(borders, {(row["from_id"], row["to_id"]) for row in table})
        active = Counter(codes.values())
        report = list(rows("countries.tsv"))
        for row in report:
            code = row["country"]
            self.assertEqual(int(row["records"]), records[code], code)
            self.assertEqual(int(row["stations"]), active[code], code)
            self.assertEqual(records[code] - active[code], sum(int(row[k]) for k in (
                "merged", "unnamed", "freight_name", "no_nearby_track", "isolated", "unassigned")), code)
        self.assertEqual(sum(records.values()), sum(int(row["records"]) for row in report))
        self.assertEqual(sum(map(len, self.graph.values())), 2 * sum(int(row["domestic_edges"])
                         for row in report) + 2 * len(borders))

    def test_all_undirected_edges_and_geometries(self):
        # Stream the encoded geometry rather than keeping the entire network in memory.
        count = 0
        for a, b, first, last, line, km, speed, encoded in self.db.execute("""
            SELECT e.from_id, e.to_id, e.from_name, e.to_name, e.line, e.distance_km,
                   e.max_speed_kmh, g.polyline
            FROM edges e LEFT JOIN edge_geometries g USING (from_id, to_id)
        """):
            key = a, b
            self.assertEqual((first, last), (self.stations[a][0], self.stations[b][0]), key)
            self.assertTrue(line and 0 < km < math.inf and speed > 0, key)
            points = decode_polyline(encoded, key)
            self.assertLess(distance_km(points[0], self.stations[a][1]), 0.001, key)
            self.assertLess(distance_km(points[-1], self.stations[b][1]), 0.001, key)
            self.assertTrue(any(p != points[0] for p in points[1:]), key)
            # Both station pins and the complete track are rounded to 1e-5°.
            measured = sum(distance_km(p, q) for p, q in pairwise(points))
            self.assertAlmostEqual(km, measured, delta=max(0.005, km * 0.01), msg=key)
            count += 1
        self.assertGreater(count, 0)
        self.assertEqual(2 * count, sum(map(len, self.graph.values())), "Duplicate undirected edges")
        self.assertEqual(count, self.db.execute("SELECT count(*) FROM edge_geometries").fetchone()[0])

    def nearby(self, lat, lon, radius, fragment=""):
        return {
            sid for sid, (name, point) in self.stations.items()
            if abs(point[0] - lat) < radius / 110 and fragment in name.casefold()
            and distance_km((lat, lon), point) <= radius
        }

    def test_capitals_and_trans_siberian_stations(self):
        # WGS84 station locations from OpenStreetMap contributors (ODbL).
        for capital, lat, lon in (
            ("London", 51.5327, -0.1270), ("Paris", 48.8804, 2.3550),
            ("Berlin", 52.5249, 13.3697), ("Madrid", 40.4057, -3.6900),
            ("Rome", 41.9006, 12.5025), ("Warsaw", 52.2288, 21.0032),
            ("Kyiv", 50.4400, 30.4885), ("Helsinki", 60.1721, 24.9412),
            ("Vienna", 48.1850, 16.3779), ("Belgrade", 44.7936, 20.4531),
        ):
            self.assertTrue(self.nearby(lat, lon, 2), capital)
        for name, lat, lon in (
            ("москва", 55.7784, 37.6568), ("новосибирск", 55.0352, 82.8950),
            ("иркутск", 52.2826, 104.2605), ("хабаровск", 48.4971, 135.0731),
            ("владивосток", 43.1112, 131.8817),
        ):
            self.assertTrue(self.nearby(lat, lon, 1, name), name)

    def test_short_cross_border_connections(self):
        # A long detour via a different border crossing must not mask a missing local link.
        for label, start, end in (
            ("Chiasso CH to Como IT", (45.8322, 9.0314), (45.8091, 9.0727)),
            ("Salzburg AT to Freilassing DE", (47.8131, 13.0459), (47.8369, 12.9767)),
            ("Kastrup DK to Hyllie SE", (55.6296, 12.6494), (55.5627, 12.9759)),
            ("Vainikkala FI to Buslovskaya RU", (60.8634759, 28.3049253), (60.8405101, 28.3777779)),
            ("Terespol PL to Brest BY", (52.0743321, 23.601254), (52.1004334, 23.6804112)),
            ("Shukhawtsy BY to Krasnoe RU", (54.6863325, 30.8887824), (54.6826624, 31.0373439)),
        ):
            with self.subTest(crossing=label):
                frontier = self.nearby(*start, 0.8)
                target = self.nearby(*end, 0.8)
                self.assertTrue(frontier and target, label)
                reached = frontier.copy()
                for _ in range(8):
                    frontier = {n for sid in frontier for n in self.graph[sid]} - reached
                    reached.update(frontier)
                    if reached & target:
                        break
                self.assertTrue(reached & target, label)
