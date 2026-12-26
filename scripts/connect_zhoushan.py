"""Trace 甬舟铁路 from 宁波东站 to 舟山 before regenerating the scenery index.

Dry run on an in-memory copy by default. Pass --apply to update the asset.
"""

import argparse
from itertools import pairwise
from pathlib import Path
import sqlite3

import osmium

import build_real_rail_network as rail
from connect_future_rail import km, station_approach, trace, track_graph, write_edge


# Two 宁波东 yard tracks, then the named 甬舟 railway to 邱隘. The mapped
# directions overlap in 邱隘 yard but do not share a node. Project both
# onto the station pin to change tracks there only.
YARD = (823350559, 823350558)
WEST = YARD + (1339844178, 1432312182, 1432312181, 1339844179, 1432458977)
EAST = (1444838729, 1003772610)
QIUAI = 7686917330
# Approximate station pin at the mapped terminus near 东湖, 白泉镇.
# 甬舟铁路环评 pp. 59, 71: 舟山 station centre DK69+327, plus 6.3 km existing.
ZHOUSHAN = 9262192343


def load_tracks():
    ways = {}
    stream = osmium.FileProcessor(rail.PBF_PATH, osmium.osm.WAY)
    for way in stream.with_filter(osmium.filter.IdFilter(sorted(WEST + EAST))):
        if way.tags.get("railway") not in {"rail", "construction"}:
            continue
        if way.id not in YARD and way.tags.get("name") != "甬舟铁路":
            raise ValueError(f"Recheck 甬舟铁路 way {way.id}")
        ways[way.id] = [node.ref for node in way.nodes]
    if set(WEST + EAST) != ways.keys() or ways[EAST[-1]][-1] != ZHOUSHAN:
        raise ValueError("Recheck 甬舟铁路 track and terminus in the OSM extract")

    wanted = {QIUAI} | {n for nodes in ways.values() for n in nodes}
    stream = osmium.FileProcessor(rail.PBF_PATH, osmium.osm.NODE)
    coords = {node.id: (node.location.lat, node.location.lon)
              for node in stream.with_filter(osmium.filter.IdFilter(sorted(wanted)))
              if node.location.valid()}
    if wanted != coords.keys():
        raise ValueError(f"Missing OSM coordinates: {wanted - coords.keys()}")
    return ways, coords


def apply(db):
    ways, coords = load_tracks()

    def section(ids, a, b):
        graph = track_graph((ways[w] for w in ids), coords)
        start, starts = station_approach(a, graph, coords)
        end, ends = station_approach(b, graph, coords)
        if max(start, end) > 0.15:
            raise ValueError(f"Recheck 甬舟铁路 station offsets: {start:.3f}, {end:.3f} km")
        return trace(graph, coords, a, b, starts, ends)

    origin = db.execute("SELECT lat,lon FROM stations WHERE id='宁波东站'").fetchone()
    destination = tuple(round(v, 6) for v in coords[ZHOUSHAN])
    points = section(WEST, origin, coords[QIUAI]) + section(EAST, coords[QIUAI], destination)[1:]
    length = sum(km(a, b) for a, b in pairwise(points))
    if not 74 < length < 77:
        raise ValueError(f"Check 甬舟铁路 length: {length:.2f} km")
    db.execute("UPDATE stations SET lat=?,lon=? WHERE id='舟山'", destination)
    names = dict(db.execute("SELECT id,name FROM stations WHERE id IN ('宁波东站','舟山')"))
    write_edge(db, names, "宁波东站", "舟山", "甬舟铁路", 250, points)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="Update the packaged database")
    path = Path(rail.DB_PATH).as_uri()
    if parser.parse_args().apply:
        db = sqlite3.connect(path + "?mode=rw", uri=True)
    else:
        db = sqlite3.connect(":memory:")
        with sqlite3.connect(path + "?mode=ro", uri=True) as source:
            source.backup(db)
    with db:
        apply(db)
