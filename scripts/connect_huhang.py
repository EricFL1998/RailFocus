"""Connect Shanghai Jinshan and Pinghu after connect_future_rail.py.

Run with --apply to commit, or without arguments for an in-memory rehearsal.
The network stores a single edge per pair. Keep the through Shanghai–Kunming
track between Jiaxing South and Tongxiang, and Shanghai East–Situan on Hutong.

Nov 2026 approval and station order (Fengxian is no longer a passenger stop):
https://www.shanghai.gov.cn/nw4411/20261127/62e0b618343543bd8a9c8e14b64e3114.html
Earlier name Pinghu South:
https://www.shanghai.gov.cn/nw4411/20250830/bf72a2a1297447429a6e2169f02faa82.html
Engineering study, station yards and general alignment:
https://hznews.hangzhou.com.cn/wghz/content/2025-06/11/content_9014493.htm
https://hznews.hangzhou.com.cn/wghz/images/2025-06/11/6470f1dc-94ff-4c2f-be1d-23ecc4ecbb8c.png
"""

import argparse
from itertools import pairwise
from math import cos, radians
from pathlib import Path
import sqlite3

import numpy as np
import osmium

from connect_future_rail import km, rail, station_approach, trace, track_graph, write_edge


def extract():
    # The Hukun and new Huhang relations include the two distinct
    # tracks at Jiaxing South and Tongxiang.
    wanted, hukun = set(), set()
    relations = osmium.FileProcessor(rail.PBF_PATH, osmium.osm.RELATION)
    for route in relations.with_filter(osmium.filter.IdFilter([14192552, 19575182])):
        ids = {member.ref for member in route.members if member.type == "w"}
        if route.id == 14192552:
            hukun = ids
        wanted.update(ids)
    if not hukun or not wanted - hukun:
        raise ValueError("Expected both Shanghai–Hangzhou railway relations")
    ways = {}
    pins = {13124881865, 9417119736}
    stream = osmium.FileProcessor(rail.PBF_PATH, osmium.osm.WAY)
    for way in stream.with_filter(osmium.filter.IdFilter(sorted(wanted))):
        nodes = [n.ref for n in way.nodes]
        ways[way.id] = nodes
        pins.update(nodes)
    nodes = osmium.FileProcessor(rail.PBF_PATH, osmium.osm.NODE)
    coords = {n.id: (n.location.lat, n.location.lon)
              for n in nodes.with_filter(osmium.filter.IdFilter(sorted(pins))) if n.location.valid()}
    if pins != coords.keys():
        raise ValueError("Incomplete Shanghai–Hangzhou extract")
    return ways, coords, hukun


def design_points(start, end, pixels):
    # Pixel coordinates on the 681 x 1042 engineering plan above. Register
    # each span separately to its two OSM yards to limit scan distortion.
    scale = cos(radians(start[0]))
    displacement = complex((end[1] - start[1]) * scale, end[0] - start[0])
    baseline = (pixels[-1] - pixels[0]).conjugate()
    for pixel in pixels[1:-1]:
        step = (pixel - pixels[0]).conjugate() / baseline * displacement
        yield start[0] + step.imag, start[1] + step.real / scale


def gap(left, right, guides=()):
    # A schematic curve through the published bends, tangent to the actual
    # OSM station approaches. Only interpolate missing parts of this project.
    points = np.array([left[-2], left[-1], *guides, right[0], right[1]])
    tangent = points[2:] - points[:-2]
    tangent[0] = points[1] - points[0]
    tangent[-1] = points[-1] - points[-2]
    tangent /= np.linalg.norm(tangent, axis=1, keepdims=True)
    curve = [points[1]]
    for i, (a, b) in enumerate(zip(points[1:-2], points[2:-1])):
        length = np.linalg.norm(b - a)
        for t in np.linspace(0, 1, 24)[1:]:
            point = a + (b - a) * (3 - 2 * t) * t**2
            point += length * t * (1 - t) * ((1 - t) * tangent[i] - t * tangent[i + 1])
            curve.append(tuple(point))
    return curve[1:-1]


def connect(db, ways, coords, hukun):
    # Reuse the pre-existing Pinghu South ID. Its old low-precision pin was
    # near Haining and split the wrong railway. Re-trace the through track.
    for sid in ("嘉兴南", "桐乡"):
        pair = tuple(sorted(("平湖南", sid)))
        if db.execute("SELECT 1 FROM edges WHERE from_id=? AND to_id=? AND line='沪昆高速线'",
                      pair).fetchone():
            db.execute("DELETE FROM edge_geometries WHERE from_id=? AND to_id=?", pair)
            db.execute("DELETE FROM edges WHERE from_id=? AND to_id=?", pair)
    for sid, name, city, node in (
        ("平湖南", "平湖市", "嘉兴", 13124881865),
        ("临平北", "临平北", "杭州", 9417119736),
    ):
        lat, lon = (round(value, 6) for value in coords[node])
        db.execute(
            "INSERT INTO stations VALUES (?, ?, ?, '浙江', ?, ?, ?, 0, 4) "
            "ON CONFLICT(id) DO UPDATE SET name=excluded.name, display_name=excluded.display_name, "
            "city=excluded.city, lat=excluded.lat, lon=excluded.lon",
            (sid, name, name + "站", city, lat, lon),
        )
    names = dict(db.execute("SELECT id,name FROM stations"))
    pins = {sid: (lat, lon) for sid, lat, lon in db.execute("SELECT id,lat,lon FROM stations")}
    if names.get("金山") != "上海金山":
        raise ValueError("Run connect_future_rail.py first")

    def way(wid):
        return [coords[n] for n in ways[wid]]

    def real_track(origin, destination, segments):
        graph = track_graph(segments, coords)
        offset_a, starts = station_approach(origin, graph, coords)
        offset_b, ends = station_approach(destination, graph, coords)
        if max(offset_a, offset_b) > 0.6:
            raise ValueError("Station is outside its expected railway yard")
        return trace(graph, coords, origin, destination, starts, ends)

    # Follow the approved layout west from Situan. The former Fengxian yard
    # survives here solely as an alignment control, without a station stop.
    situan = way(1427691218)
    fengxian = way(1427691219)
    jinshan = way(1427691220)
    pinghu = way(1427691221)
    jiaxing = way(1427719510)[::-1]
    a = design_points(pins["四团"], pins["奉贤"],
                      [371+179j, 363+205j, 355+225j, 347+240j, 344+252j, 342+268j])
    b = design_points(pins["奉贤"], pins["金山"],
                      [342+268j, 341+286j, 344+300j, 350+312j, 359+329j, 364+341j, 365+350j])
    c = design_points(pins["金山"], pins["平湖南"],
                      [365+350j, 369+376j, 374+410j, 376+439j, 376+478j])
    d = design_points(pins["平湖南"], pins["嘉兴南"],
                      [376+478j, 375+494j, 371+505j, 363+513j, 338+528j, 332+533j, 329+541j, 329+560j])

    length = 0.0

    def link(start, end, points, line="沪杭高速线"):
        nonlocal length
        length += sum(km(p, q) for p, q in pairwise(points))
        write_edge(db, names, start, end, line, 350, points)

    link("四团", "金山", [
        pins["四团"], situan[-1], *gap(situan, fengxian, a), *fengxian,
        *gap(fengxian, jinshan, b), jinshan[0], pins["金山"],
    ])
    link("金山", "平湖南", [
        pins["金山"], jinshan[-1], *gap(jinshan, pinghu, c), pinghu[0], pins["平湖南"],
    ])
    link("平湖南", "嘉兴南", [
        pins["平湖南"], pinghu[-1], *gap(pinghu, jiaxing, d), *jiaxing[:4], pins["嘉兴南"],
    ])
    link("嘉兴南", "桐乡",
         real_track(pins["嘉兴南"], pins["桐乡"], [ways[w] for w in sorted(hukun)]), "沪昆高速线")

    # A short gap west of Tongxiang is constrained by the mapped approaches
    # at both ends. From there through Linping North, use continuous ways.
    tongxiang = way(1427691222)[::-1]
    linping = way(612288010)
    link("桐乡", "临平北", [
        *real_track(pins["桐乡"], tongxiang[-1], [ways[1546356433], ways[1427691222]]),
        *gap(tongxiang, linping),
        *real_track(linping[0], pins["临平北"], [ways[612288010]]),
    ])
    link("临平北", "杭州西",
         real_track(pins["临平北"], pins["杭州西"], [ways[612288010], ways[667872960]]))
    # The EIA gives 197.447 km from Situan to Hangzhou West. The merged
    # passenger graph uses the adjacent Hukun tracks for one interval.
    if abs(length - 197.447) > 3:
        raise ValueError(f"Recheck the Shanghai–Hangzhou alignment ({length:.2f} km)")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    data = extract()
    path = Path(rail.DB_PATH)
    if args.apply:
        db = sqlite3.connect(path.as_uri() + "?mode=rw", uri=True)
    else:
        db = sqlite3.connect(":memory:")
        with sqlite3.connect(path.as_uri() + "?mode=ro", uri=True) as source:
            source.backup(db)
    with db:
        connect(db, *data)


if __name__ == "__main__":
    main()
