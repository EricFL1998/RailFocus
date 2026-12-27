"""Speed units, orientation and complete correspondence to the Room edges."""

import csv
import gzip
from itertools import groupby
from pathlib import Path
import sqlite3
import unittest

from scripts.eurasia_limits import directional, kmh, read_evidence, SIMULATION


ROOT = Path(__file__).resolve().parents[1] / "RailDataSet/eur"


class EurasiaLimitsTest(unittest.TestCase):
    def test_units(self):
        self.assertEqual(201.168, kmh("125 mph"))
        self.assertEqual(80, kmh("80 KM/H"))
        self.assertEqual(7.5, kmh("7,5"))
        for value in ("", "0", "980", "40..60", "walk", "none", "unknown", "30;50", "DE:urban"):
            self.assertIsNone(kmh(value), value)

    def test_directionality(self):
        self.assertEqual((80, 45), directional(("80", "", "45"), False))
        self.assertEqual((45, 80), directional(("80", "", "45"), True))
        self.assertEqual((None, 30), directional(("", "30", ""), True))
        self.assertEqual((None, 90), directional(("90", "unknown", ""), False))

    def test_all_speed_profiles(self):
        extra, historical = read_evidence(ROOT)
        db = sqlite3.connect((ROOT / "rail_focus.db").as_uri() + "?mode=ro", uri=True)
        self.addCleanup(db.close)
        data = {(a, b): (cap, source, km) for a, b, cap, source, km in db.execute(
            "SELECT from_id,to_id,max_speed_kmh,source,distance_km FROM edges")}
        with (ROOT / "edge_speeds.tsv").open(encoding="utf-8", newline="") as table, \
                gzip.open(ROOT / "speed_sections.tsv.gz", "rt", encoding="utf-8", newline="") as raw:
            sections = csv.reader(raw, delimiter="\t")
            next(sections)
            groups = groupby(sections, lambda row: (row[0], row[1]))
            for summary, (key, rows) in zip(csv.DictReader(table, delimiter="\t"), groups, strict=True):
                self.assertEqual(key, (summary["from_id"], summary["to_id"]))
                cap, source, km = data.pop(key)
                peak_a = peak_b = 0
                last = None
                complete = True
                sources = set()
                for _, _, start, end, way, sign, general, a, b, first, second, evidence, past in rows:
                    if last is not None and last != start:
                        self.fail(f"Discontinuous speed profile: {key}")
                    last = end
                    if (sign not in ("+", "-") or int(way) <= 0 or float(start) > float(end)
                            or float(start) < 0 or float(end) > km * 1000 + 0.51):
                        self.fail(f"Invalid section of way {way} on {key}")
                    forward, backward = directional((general, a, b), sign == "-")
                    if evidence and evidence != "osm":
                        self.assertFalse(general or a or b)
                        forward, expected = extra[int(way)]
                        backward = forward
                        self.assertEqual(evidence, expected)
                    elif bool(forward or backward) != bool(evidence):
                        self.fail(f"Missing or unexpected speed source on {way}")
                    if past != historical.get(int(way), ""):
                        self.fail(f"Incorrect historical speed on {way}")
                    if evidence:
                        sources.add(evidence)
                    if (float(first or 0), float(second or 0)) != (forward or 0, backward or 0):
                        self.fail(f"Incorrect direction on {key}, way {way}")
                    peak_a = max(peak_a, forward or 0)
                    peak_b = max(peak_b, backward or 0)
                    if not forward or not backward:
                        complete = False
                peak = max(peak_a, peak_b)
                state = "complete" if complete else "partial" if peak else "unknown"
                self.assertEqual(state, summary["coverage"])
                self.assertEqual(summary["sources"], "+".join(sorted(sources)))
                suffix = "".join("+" + s for s in sorted(sources - {"osm"}))
                self.assertEqual(source, f"osm_{summary['mode']}{suffix}:{state}")
                self.assertEqual(peak_a, float(summary["from_to_peak_kmh"] or 0))
                self.assertEqual(peak_b, float(summary["to_from_peak_kmh"] or 0))
                self.assertEqual(peak, float(summary["known_peak_kmh"] or 0))
                self.assertEqual(cap, int(summary["simulation_kmh"]))
                self.assertEqual(cap, max(1, round(peak)) if peak else SIMULATION[summary["mode"]])
        self.assertFalse(data)

    def test_parallel_paths(self):
        with (ROOT / "parallel_tracks.tsv").open(encoding="utf8", newline="") as f:
            pairs = {}
            for row in csv.DictReader(f, delimiter="\t"):
                key = row["from_id"], row["to_id"]
                self.assertNotIn(key, pairs)
                self.assertLessEqual(float(row["gap_m"]), 40)
                before = float(row["old_km"])
                after = float(row["new_km"])
                self.assertLessEqual(after, min(before * 1.03, before + 0.125) + 0.00011)
                pairs[key] = row
        with (ROOT / "edge_speeds.tsv").open(encoding="utf8", newline="") as f:
            for row in csv.DictReader(f, delimiter="\t"):
                pair = pairs.pop((row["from_id"], row["to_id"]), None)
                if pair:
                    self.assertNotEqual(row["coverage"], "unknown")
                    self.assertGreaterEqual(float(row["covered_one_or_both_m"]) + 0.002,
                                            float(row["track_m"]) * 0.5)
        self.assertFalse(pairs)
