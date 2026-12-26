#!/usr/bin/env python3
"""Validate the packaged rail network and scenery index, without OSM dependencies."""

import math
import re
import sqlite3
import sys
from itertools import pairwise
from pathlib import Path


ASSETS = Path(__file__).resolve().parents[1] / "app/src/main/assets"
SCENERY_RUN = re.compile(r"([CFWMSDT])([1-9][0-9]{0,4})")


def check(condition, message):
    if not condition:
        raise ValueError(message)


def check_keys(label, required, actual):
    missing, extra = required - actual, actual - required
    check(not missing and not extra,
          f"{label}: {len(missing)} missing {sorted(missing)[:5]}, "
          f"{len(extra)} unexpected {sorted(extra)[:5]}")


def distance_km(a, b):
    lat1, lon1 = map(math.radians, a)
    lat2, lon2 = map(math.radians, b)
    h = (math.sin((lat2 - lat1) / 2) ** 2
         + math.cos(lat1) * math.cos(lat2) * math.sin((lon2 - lon1) / 2) ** 2)
    return 12742.0176 * math.asin(math.sqrt(h))


def decode_polyline(encoded, key):
    # Decode Google Encoded Polyline at precision 5, rejecting incomplete pairs.
    check(isinstance(encoded, str), f"{key}: missing geometry")
    coords = [0, 0]
    points = []
    axis = value = shift = 0
    for char in encoded:
        chunk = ord(char) - 63
        if not 0 <= chunk < 64 or shift > 25:
            raise ValueError(f"{key}: invalid polyline chunk")
        value |= (chunk & 31) << shift
        if chunk >= 32:
            shift += 5
            continue
        coords[axis] += (value >> 1) ^ -(value & 1)
        if abs(coords[axis]) > (90, 180)[axis] * 100000:
            raise ValueError(f"{key}: invalid coordinate")
        if axis == 1:
            points.append((coords[0] / 1e5, coords[1] / 1e5))
        axis = 1 - axis
        value = shift = 0
    check(not shift and not axis and len(points) >= 2, f"{key}: incomplete polyline")
    return points


def read_index(name):
    rows = {}
    with (ASSETS / name).open(encoding="utf-8") as source:
        for line_no, line in enumerate(source, 1):
            fields = line.rstrip("\n").split("\t")
            check(len(fields) == 3 and all(fields), f"{name}:{line_no}: invalid row")
            key = tuple(fields[:-1])
            check(key not in rows, f"{name}:{line_no}: duplicate {key}")
            rows[key] = fields[-1]
    return rows


def validate(db):
    integrity = db.execute("PRAGMA integrity_check").fetchall()
    check(integrity == [("ok",)], f"SQLite integrity check failed: {integrity}")
    stations = {}
    for sid, name, lat, lon in db.execute("SELECT id, name, lat, lon FROM stations"):
        check(sid and name and lat is not None and lon is not None and -90 <= lat <= 90 and -180 <= lon <= 180,
              f"Invalid station {sid}")
        stations[sid] = (name, (lat, lon))

    for sid, name, display, province, city in db.execute(
        "SELECT id,name,display_name,province,city FROM stations"
    ):
        check(name == name.strip() and not name.endswith("站") and display == name + "站",
              f"{sid}: inconsistent public station name {name!r}/{display!r}")
        check(province and city and city.strip() == city, f"{sid}: missing administrative area")
    edges, active = set(), set()
    distances = {}
    neighbors = {}
    for a, b, origin, destination, line, km, speed in db.execute(
        "SELECT from_id, to_id, from_name, to_name, line, distance_km, max_speed_kmh FROM edges"
    ):
        key = (a, b)
        check(a != b and a in stations and b in stations, f"{key}: invalid edge endpoints")
        check(key not in edges and (b, a) not in edges, f"{key}: duplicate undirected edge")
        check((origin, destination) == (stations[a][0], stations[b][0]), f"{key}: stale station names")
        check(line and km and 0 < km < math.inf and speed > 0, f"{key}: invalid line, distance or speed")
        edges.add(key)
        distances[key] = km
        active.update(key)
        neighbors.setdefault(a, set()).add(b)
        neighbors.setdefault(b, set()).add(a)
    check(edges, "Empty network")
    check_keys("route endpoints", set(stations), active)
    # A shared name in different provinces (e.g. 南溪) is legitimate.
    places = db.execute("SELECT province,city,name,count(*) FROM stations "
                        "GROUP BY province,city,name HAVING count(*)>1").fetchall()
    check(not places, f"Duplicate stations in one city: {places}")
    check(len({stations[sid] for sid in active}) == len(active), "Duplicate departure at same site")

    # The island railway is separate. Catch accidental two-station islands
    # even when each endpoint individually has a valid edge.
    remaining = set(active)
    for hub in ("南京南", "海口"):
        stack = [hub]
        check(hub in remaining, f"Missing or unexpectedly linked network: {hub}")
        while stack:
            station = stack.pop()
            if station in remaining:
                remaining.remove(station)
                stack.extend(neighbors[station])
    check(not remaining, f"Unreachable station groups: {sorted(remaining)}")

    scenery = read_index("window_scenery.tsv")
    check_keys("window_scenery.tsv", edges, scenery.keys())
    geometries = set()
    for a, b, encoded in db.execute("SELECT from_id, to_id, polyline FROM edge_geometries"):
        key = (a, b)
        check(key in edges and key not in geometries, f"{key}: unexpected geometry")
        geometries.add(key)
        points = decode_polyline(encoded, key)
        # Allow up to one metre for the rounding of the encoded station pins.
        check(distance_km(points[0], stations[a][1]) < 0.001
              and distance_km(points[-1], stations[b][1]) < 0.001, f"{key}: misaligned geometry")
        km = sum(distance_km(p, q) for p, q in pairwise(points))
        check(km > 0, f"{key}: empty track")
        check(distances[key] + 0.01 >= km,
              f"{key}: distance {distances[key]} km shorter than mapped track {km:.3f} km")

        # Match build_window_scenery.py's quarter-kilometre sampling of the
        # simplified polyline, not the unsimplified operating distance.
        samples = offset = 0
        previous = None
        for run in SCENERY_RUN.finditer(scenery[key]):
            check(run.start() == offset and run[1] != previous, f"{key}: invalid scenery runs")
            samples += int(run[2])
            previous, offset = run[1], run.end()
        check(offset == len(scenery[key]) and samples <= 10000, f"{key}: invalid scenery encoding")
        expected = max(1, round(km / 0.25))
        check(samples == expected, f"{key}: expected {expected} scenery samples, found {samples}")
    check_keys("edge_geometries", edges, geometries)
    print(f"OK: {len(stations)} stations, {len(active)} connected, {len(stations) - len(active)} isolated, "
          f"{len(edges)} undirected edges, {len(geometries)} geometries, {len(scenery)} scenery profiles")


if __name__ == "__main__":
    try:
        path = ASSETS / "databases/rail_focus.db"
        with sqlite3.connect(path.as_uri() + "?mode=ro", uri=True) as database:
            validate(database)
    except (OSError, ValueError, sqlite3.Error) as error:
        sys.exit(f"Rail data check failed: {error}")
