"""Regression checks for the classic Trans-Siberian itinerary."""

import csv
import io
import sqlite3
import tempfile
import unittest
from contextlib import redirect_stdout
from itertools import pairwise
from pathlib import Path

from scripts.check_eurasia_corridors import (
    PACKAGE, TRANS_SIBERIAN, TRANS_SIBERIAN_KM, check_trans_siberian,
)


class TransSiberianTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.database = Path(directory.name) / "rail.db"
        self.report = Path(directory.name) / "checks.tsv"
        with TRANS_SIBERIAN.open(encoding="utf-8", newline="") as stream:
            stations = list(csv.DictReader(stream, delimiter="\t"))
        self.ids = [s["id"] for s in stations]
        self.db = sqlite3.connect(self.database)
        self.addCleanup(self.db.close)
        self.db.executescript("""
            CREATE TABLE stations(id TEXT PRIMARY KEY, name TEXT, lat REAL, lon REAL, is_major INT);
            CREATE TABLE edges(from_id TEXT, to_id TEXT, distance_km REAL, line TEXT, source TEXT);
        """)
        self.db.executemany("INSERT INTO stations VALUES (:id, :name, :lat, :lon, 1)", stations)
        # Store in reverse direction and include a shorter end-to-end bypass.
        for (a, b), (start, end) in zip(pairwise(self.ids), pairwise(TRANS_SIBERIAN_KM)):
            self.db.execute("INSERT INTO edges VALUES (?, ?, ?, 'rail', 'osm')", (b, a, end - start))
        self.db.execute("INSERT INTO edges VALUES (?, ?, 8900, 'rail', 'osm')",
                        (self.ids[0], self.ids[-1]))

    def check(self, expected):
        self.db.commit()
        with redirect_stdout(io.StringIO()):
            self.assertEqual(expected, check_trans_siberian(self.database, self.report))
        with self.report.open(encoding="utf-8", newline="") as stream:
            return list(csv.DictReader(stream, delimiter="\t"))

    def test_follows_classic_anchors_in_order(self):
        # Make the shortest path to Yaroslavl use two edges.
        self.db.execute("UPDATE edges SET distance_km = 400 WHERE from_id = ?", (self.ids[1],))
        self.db.execute("INSERT INTO stations VALUES ('EU-N1', 'Intermediate', 56.4, 38.7, 0)")
        self.db.executemany("INSERT INTO edges VALUES (?, 'EU-N1', ?, 'rail', 'osm')",
                            [(self.ids[0], 100), (self.ids[1], 182)])
        rows = self.check(True)
        self.assertEqual(16, len(rows))
        self.assertEqual("Ярославль-Главный", rows[0]["destination"])
        self.assertEqual("2", rows[0]["edges"])
        self.assertEqual(74, float(rows[1]["distance_km"]))
        self.assertEqual(449, float(rows[2]["cumulative_km"]))
        self.assertEqual(9288.2, float(rows[-1]["cumulative_km"]))

    def test_missing_anchor_does_not_accept_a_colocated_station(self):
        self.db.execute("UPDATE stations SET id = 'EU-N1' WHERE id = ?", (self.ids[2],))
        self.db.execute("UPDATE edges SET from_id = 'EU-N1' WHERE from_id = ?", (self.ids[2],))
        self.db.execute("UPDATE edges SET to_id = 'EU-N1' WHERE to_id = ?", (self.ids[2],))
        rows = self.check(False)
        self.assertEqual("missing_destination", rows[1]["status"])
        self.assertEqual("missing_origin", rows[2]["status"])
        self.assertEqual("ok", rows[-1]["status"])
        self.assertEqual("", rows[-1]["cumulative_km"])

    def test_misplaced_anchor_is_rejected(self):
        self.db.execute("UPDATE stations SET lat = lat + 0.00002 WHERE id = ?", (self.ids[-1],))
        self.assertEqual("mismatched_destination", self.check(False)[-1]["status"])

    def test_disconnected_leg_does_not_produce_a_total(self):
        self.db.execute("DELETE FROM edges WHERE from_id = ?", (self.ids[1],))
        self.db.execute("DELETE FROM edges WHERE distance_km = 8900")
        rows = self.check(False)
        self.assertEqual("no_path", rows[0]["status"])
        self.assertEqual("", rows[0]["distance_km"])
        self.assertEqual("ok", rows[1]["status"])
        self.assertEqual("", rows[-1]["cumulative_km"])

    def test_local_detour_and_systematic_drift(self):
        self.db.execute("UPDATE edges SET distance_km = 85 WHERE from_id = ?", (self.ids[2],))
        self.assertEqual("out_of_range", self.check(False)[1]["status"])
        self.db.execute("UPDATE edges SET distance_km = 74 WHERE from_id = ?", (self.ids[2],))
        self.db.execute("UPDATE edges SET distance_km = distance_km * 1.03")
        self.assertEqual("total_out_of_range", self.check(False)[-1]["status"])


class TransSiberianSnapshotTest(unittest.TestCase):
    def test_packaged_main_line(self):
        with tempfile.TemporaryDirectory() as directory:
            self.assertTrue(check_trans_siberian(
                PACKAGE / "rail_focus.db", Path(directory) / "trans_siberian_checks.tsv"))
