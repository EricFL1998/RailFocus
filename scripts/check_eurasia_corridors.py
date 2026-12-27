#!/usr/bin/env python3
"""Check reference journeys against a read-only Rail Focus Europe/Russia DB."""

import argparse
import csv
import heapq
import math
import re
import sqlite3
import sys
import unicodedata
from contextlib import closing
from itertools import pairwise
from pathlib import Path

if __package__:
    from .check_edges import distance_km
else:
    from check_edges import distance_km


ROOT = Path(__file__).resolve().parents[1]
PACKAGE = ROOT / "RailDataSet/eur"
REPORT = ROOT / "scripts/osm_data/eur/corridor_checks.tsv"
TRANS_SIBERIAN = PACKAGE / "trans_siberian.tsv"
# Physical kilometre posts along the classic northern route via Yaroslavl-Glavny,
# Danilov and Buy. https://transsib.ru/large-st.htm (column 6, not fare distances)
# and https://transsib.ru/cat-geo.htm (exact end-to-end distance).
TRANS_SIBERIAN_KM = (
    0, 282, 356, 449, 956, 1434, 1814, 2139, 2711, 3336, 4098, 5185, 5641,
    6198, 7866, 8523, 9288.2,
)
METRO = re.compile(r"\b(?:metro|métro|метро|underground|subway|u-bahn)\b", re.IGNORECASE)


def read_network(db):
    stations = db.execute("SELECT id, name, lat, lon, is_major FROM stations").fetchall()
    graph = {row[0]: {} for row in stations}
    surface = set()
    for a, b, km, line, source in db.execute(
        "SELECT from_id, to_id, distance_km, line, source FROM edges"
    ):
        if a not in graph or b not in graph or a == b or not km or not 0 < km < math.inf:
            raise ValueError(f"Invalid edge {a} / {b}")
        graph[a].setdefault(b, km)
        graph[b].setdefault(a, km)
        if not METRO.search(f"{source} {line}".replace("_", " ")):
            surface.update((a, b))
    return stations, graph, surface


def normalized(name):
    return "".join(c for c in unicodedata.normalize("NFKD", name.casefold()) if c.isalnum())


def match(stations, surface, label, lat, lon):
    target = normalized(label)
    candidates = []
    for sid, name, y, x, major in stations:
        if abs(y - lat) > 0.003:
            continue
        km = distance_km((lat, lon), (y, x))
        if km > 0.3:
            continue
        same = normalized(name) == target
        # Moscow's Yaroslavsky and Leningradsky terminals are only ~200 m apart.
        # A missing terminal must not quietly turn into a different journey.
        if not same and km > 0.1:
            continue
        metro = sid not in surface or bool(METRO.search(name))
        candidates.append((metro, not same, not major, km, sid, name))
    if not candidates:
        return "", "", ""
    _, _, _, km, sid, name = min(candidates)
    return sid, name, round(km * 1000, 1)


def shortest(graph, start, end):
    best = {start: 0.0}
    queue = [(0.0, start, 0)]
    while queue:
        km, sid, hops = heapq.heappop(queue)
        if km > best[sid]:
            continue
        if sid == end:
            return km, hops
        for neighbor, length in graph[sid].items():
            new = km + length
            if new < best.get(neighbor, math.inf):
                best[neighbor] = new
                heapq.heappush(queue, (new, neighbor, hops + 1))
    return None, None


def load_network(database, output, references):
    if output.resolve() in (database.resolve(), references.resolve(),
                            (PACKAGE / "corridors.tsv").resolve(), TRANS_SIBERIAN.resolve()):
        raise ValueError("Report path must differ from input paths")
    with closing(sqlite3.connect(database.resolve().as_uri() + "?mode=ro", uri=True)) as db:
        return read_network(db)


def write_report(output, rows):
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]), delimiter="\t", lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)


def check_corridors(database, output, references=PACKAGE / "corridors.tsv"):
    stations, graph, surface = load_network(database, output, references)
    with references.open(encoding="utf-8", newline="") as stream:
        rows = list(csv.DictReader(stream, delimiter="\t"))
    if not rows:
        raise ValueError("No reference corridors")
    passed = 0
    for row in rows:
        for label, prefix in (("origin", "from"), ("destination", "to")):
            sid, name, offset = match(stations, surface, row[label], float(row[f"{prefix}_lat"]),
                                      float(row[f"{prefix}_lon"]))
            row[f"{prefix}_id"] = sid
            row[f"{prefix}_name"] = name
            row[f"{prefix}_offset_m"] = offset
        a, b = row["from_id"], row["to_id"]
        km, hops = shortest(graph, a, b) if a and b else (None, None)
        if not a or not b:
            status = "missing_both" if not (a or b) else "missing_origin" if not a else "missing_destination"
        elif km is None:
            status = "no_path"
        elif not float(row["min_km"]) <= km <= float(row["max_km"]):
            status = "out_of_range"
        else:
            status = "ok"
            passed += 1
        row.update(status=status, distance_km=None if km is None else round(km, 3), edges=hops)
        detail = "" if km is None else f"  {km:.1f} km"
        print(f"{status:19} {row['origin']} -> {row['destination']}{detail}")
    write_report(output, rows)
    print(f"{passed}/{len(rows)} corridors passed. Report: {output}")
    return passed == len(rows)


def check_trans_siberian(database, output) -> bool:
    """Check the classic main line, independently of faster routes to Vladivostok."""
    stations, graph, _ = load_network(database, output, TRANS_SIBERIAN)
    by_id = {sid: (name, (lat, lon)) for sid, name, lat, lon, _ in stations}
    with TRANS_SIBERIAN.open(encoding="utf-8", newline="") as stream:
        anchors = list(csv.DictReader(stream, delimiter="\t"))
    if (len(anchors) != len(TRANS_SIBERIAN_KM)
            or len({s["id"] for s in anchors}) != len(anchors)):
        raise ValueError("Missing or repeated Trans-Siberian reference station")
    for s in anchors:
        # The pinned extract supplies exact OSM IDs. A nearby substitute could
        # switch routes at either Moscow or Yaroslavl.
        actual = by_id.get(s["id"])
        point = float(s["lat"]), float(s["lon"])
        if actual is None:
            s["error"] = "missing"
        elif actual[0] != s["name"] or distance_km(actual[1], point) >= 0.001:
            s["error"] = "mismatched"

    rows = []
    cumulative = 0.0
    for (a, b), (start, end) in zip(pairwise(anchors), pairwise(TRANS_SIBERIAN_KM)):
        expected = end - start
        km = hops = None
        if "error" in a or "error" in b:
            status = ",".join(f"{s['error']}_{side}" for s, side in
                              ((a, "origin"), (b, "destination")) if "error" in s)
        else:
            km, hops = shortest(graph, a["id"], b["id"])
            if km is None:
                status = "no_path"
            elif not math.isclose(km, expected, abs_tol=expected * 0.05):
                status = "out_of_range"
            else:
                status = "ok"
        # Continue measuring independent legs beyond a gap, without presenting
        # the sum of disconnected sections as an end-to-end distance.
        cumulative = None if cumulative is None or km is None else cumulative + km
        if (end == TRANS_SIBERIAN_KM[-1] and status == "ok" and cumulative is not None
                and not math.isclose(cumulative, end, abs_tol=end * 0.02)):
            status = "total_out_of_range"
        rows.append(dict(
            from_id=a["id"], origin=a["name"], to_id=b["id"], destination=b["name"],
            status=status, edges=hops, distance_km=None if km is None else round(km, 3),
            expected_km=round(expected, 3),
            cumulative_km=None if cumulative is None else round(cumulative, 3),
            expected_cumulative_km=end,
        ))
        if status != "ok":
            detail = "" if km is None else f"  {km:.1f} km (expected {expected:.1f})"
            print(f"{status:19} {a['name']} -> {b['name']}{detail}")
    write_report(output, rows)
    passed = sum(row["status"] == "ok" for row in rows)
    total = "incomplete" if cumulative is None else f"{cumulative:.1f} km"
    print(f"Trans-Siberian: {passed}/{len(rows)} legs passed, {total}. Report: {output}")
    return passed == len(rows)


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description=__doc__)
    location = parser.add_mutually_exclusive_group()
    location.add_argument("database", nargs="?", type=Path, help="Optional test database")
    location.add_argument("--db", type=Path, help="Optional test database")
    parser.add_argument("--output", type=Path, default=REPORT)
    parser.add_argument("--trans-siberian-output", type=Path,
                        help="Defaults to trans_siberian_checks.tsv beside --output")
    args = parser.parse_args()
    try:
        database = args.database or args.db or PACKAGE / "rail_focus.db"
        classic = args.trans_siberian_output or args.output.with_name("trans_siberian_checks.tsv")
        if args.output.resolve() == classic.resolve():
            parser.error("Report paths must be different")
        passed = check_corridors(database, args.output)
        classic_passed = check_trans_siberian(database, classic)
    except (OSError, ValueError, sqlite3.Error) as error:
        parser.error(str(error))
    sys.exit(0 if passed and classic_passed else 1)
