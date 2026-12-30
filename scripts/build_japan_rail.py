#!/usr/bin/env python3
"""Build standalone Japanese passenger rail and Shinkansen databases.

Source: 国土交通省 国土数値情報（鉄道データ）2025, CC BY 4.0.
See RailDataSet/jp/README.md for attribution, scope and simulation assumptions.
"""

import argparse
import csv
import hashlib
import json
import sqlite3
import tempfile
import urllib.request
import zipfile
from collections import defaultdict
from contextlib import closing
from dataclasses import dataclass
from itertools import pairwise, product
from pathlib import Path

import networkx as nx

if __package__:
    from .check_edges import check, check_keys, decode_polyline, distance_km
    from .rail_polyline import encode_polyline
    from .rebuild_db import create_new_db
else:
    from check_edges import check, check_keys, decode_polyline, distance_km
    from rail_polyline import encode_polyline
    from rebuild_db import create_new_db


ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / "scripts/osm_data/jp"
PACKAGE = ROOT / "RailDataSet/jp"
URL = "https://nlftp.mlit.go.jp/ksj/gml/data/N02/N02-25/N02-25_GML.zip"
SHA256 = "aaf76af133b2e771e538fabc4646d2e443dc1d5a67b221382a28d744e706cc9f"

# Start, end, number of stops, simulation speed cap from each change point (km/h).
# The order of intermediate stops is determined by the physical track.
LINES = {
    "東海道新幹線": ("東京", "新大阪", 17, {"東京": 115, "品川": 250, "新横浜": 285}),
    "山陽新幹線": ("新大阪", "博多", 19, {"新大阪": 300}),
    "九州新幹線": ("博多", "鹿児島中央", 12, {"博多": 260}),
    "西九州新幹線": ("武雄温泉", "長崎", 5, {"武雄温泉": 260}),
    "東北新幹線": ("東京", "新青森", 23, {
        "東京": 110, "上野": 130, "大宮": 275, "宇都宮": 320, "盛岡": 260,
    }),
    "上越新幹線": ("大宮", "新潟", 10, {"大宮": 275}),
    "北陸新幹線": ("高崎", "敦賀", 19, {"高崎": 260}),
    "北海道新幹線": ("新青森", "新函館北斗", 4, {
        "新青森": 260, "奥津軽いまべつ": 160, "木古内": 260,
    }),
}


def get_archive(cache, offline):
    cache.mkdir(parents=True, exist_ok=True)
    path = cache / "N02-25_GML.zip"
    if path.exists():
        data = path.read_bytes()
    else:
        check(not offline, f"Missing cached download: {path}")
        with urllib.request.urlopen(URL, timeout=90) as response:
            data = response.read()
    check(hashlib.sha256(data).hexdigest() == SHA256, f"Unexpected N02-25 checksum: {path}")
    if not path.exists():
        with tempfile.TemporaryDirectory(dir=cache) as temp:
            tmp = Path(temp) / path.name
            tmp.write_bytes(data)
            tmp.replace(path)
    return path


def features(archive, layer):
    raw = archive.read(f"N02-25_GML/UTF-8/N02-25_{layer}.geojson")
    for feature in json.loads(raw)["features"]:
        props, geom = feature["properties"], feature["geometry"]
        check(geom["type"] == "LineString", f"Unexpected geometry: {props}")
        points = [(lat, lon) for lon, lat in geom["coordinates"]]
        check(len(points) >= 2 and all(24 < lat < 46 and 122 < lon < 146 for lat, lon in points),
              f"Invalid Japanese track: {props}")
        operator, line = props["N02_004"], props["N02_003"]
        # One N02-25 section near Fukui has the two fields transposed.
        if (operator, line) == ("三国芦原線", "えちぜん鉄道"):
            operator, line = line, operator
        yield (operator, line), props, points


def length(points):
    return sum(distance_km(p, q) for p, q in pairwise(points))


def split_platform(points):
    """Both halves run outwards from the half-distance point of a station line."""
    remaining = length(points) / 2
    for i, (a, b) in enumerate(pairwise(points)):
        km = distance_km(a, b)
        if 0 < remaining <= km:
            mid = tuple(x + (y - x) * remaining / km for x, y in zip(a, b))
            return [mid, *points[i::-1]], [mid, *points[i + 1:]]
        remaining -= km
    raise ValueError(f"Invalid platform: {points}")


@dataclass
class Link:
    operator: str
    line: str
    a: str
    b: str
    km: float
    polyline: str
    method: str


def branch_rules():
    rules = {}
    for region in ("east", "jr", "other"):
        with (PACKAGE / f"branches-{region}.tsv").open(encoding="utf-8", newline="") as stream:
            for row in csv.DictReader(stream, delimiter="\t"):
                route = (row["operator"], row["line"])
                key = (route, row["stations"])
                check(key not in rules and row["source"].startswith("http"), f"Check source for {key}")
                rules[key] = [pair.split(">") for pair in row["pairs"].split(",")]
    return rules


def trace(graph, start, end, platforms, pins):
    """Join existing section endpoints only. Never snap rail crossings by proximity."""
    a, left = platforms[start]
    b, right = platforms[end]
    points = [pins[a], *left[1:]]
    path = nx.shortest_path(graph, start, end, weight="km")
    for u, v in pairwise(path):
        track = graph[u][v]["points"]
        points.extend(track[1:] if track[0] == u else track[-2::-1])
    points.extend(right[-2:0:-1])
    points.append(pins[b])
    return points


def inventory(archive, rules):
    names, candidates = {}, defaultdict(list)
    platforms = defaultdict(dict)
    station_sections = set()
    shinkansen, memberships = set(), set()
    for route, props, points in features(archive, "Station"):
        code, group = props["N02_005c"], props["N02_005g"]
        sid, name = "JP-" + group, props["N02_005"]
        check(names.setdefault(sid, name) == name, f"Conflicting names for {sid}")
        fast = props["N02_002"] == "1"
        memberships.add((sid, *route, code, props["N02_001"], props["N02_002"]))
        if fast:
            shinkansen.add(sid)
        halves = split_platform(points)
        # Prefer a Shinkansen platform, then the MLIT representative station.
        candidates[sid].append((not fast, code != group, code, halves[0][0]))
        for half in halves:
            endpoint = half[-1]
            previous = platforms[route].setdefault(endpoint, (sid, half))
            check(previous[0] == sid, f"Ambiguous platform: {route} {endpoint}")
        station_sections.add((route, frozenset((points[0], points[-1]))))
    pins = {sid: min(options)[-1] for sid, options in candidates.items()}

    # Removing the station sections cuts each operator's line into possible links.
    graphs = defaultdict(nx.Graph)
    for route, props, points in features(archive, "RailroadSection"):
        check(route in platforms, f"Unknown line: {route}")
        check((props["N02_002"] == "1") == (route[1] in LINES), f"Check line class: {route}")
        u, v = points[0], points[-1]
        if (route, frozenset((u, v))) in station_sections:
            continue
        graph, km = graphs[route], length(points)
        if not graph.has_edge(u, v) or graph[u][v]["km"] > km:
            graph.add_edge(u, v, points=points, km=km)

    links, fragments = [], []
    rules = rules.copy()
    for route, graph in sorted(graphs.items()):
        stops = platforms[route]
        for nodes in nx.connected_components(graph):
            terminals = defaultdict(list)
            for node in sorted(nodes & stops.keys()):
                terminals[stops[node][0]].append(node)
            if len(terminals) < 2:
                check(route[1] not in LINES, f"Unresolved Shinkansen segment: {route}")
                fragments.append((*route, *min(nodes), next(iter(terminals), "")))
                continue
            if len(terminals) == 2:
                pairs = [sorted(terminals)]
                method = "track"
            else:
                # Physical Y junctions alone cannot establish passenger adjacency.
                ids = {names[sid]: sid for sid in sorted(terminals)}
                key = route, ",".join(ids)
                check(key in rules and len(ids) == len(terminals), f"Unreviewed branch: {key}")
                pairs = [sorted((ids[a], ids[b])) for a, b in rules.pop(key)]
                method = "branch"
            for a, b in pairs:
                paths = (trace(graph, u, v, stops, pins)
                         for u, v in product(terminals[a], terminals[b]))
                points = min(paths, key=length)
                links.append(Link(*route, a, b, round(length(points), 3), encode_polyline(points), method))
    check(not rules, f"Stale branch decisions: {list(rules)}")
    return names, pins, shinkansen, memberships, links, fragments


def connecting_links(archive, names, pins):
    """Follow through tracks across section boundaries and shared rights of way."""
    with (PACKAGE / "connections.tsv").open(encoding="utf-8", newline="") as stream:
        rows = list(csv.DictReader(stream, delimiter="\t"))
    routes = {(row["operator"], line) for row in rows for line in row["lines"].split("+")}
    tracks, stops = defaultdict(list), defaultdict(list)
    for route, _, points in features(archive, "RailroadSection"):
        if route in routes:
            tracks[route].append(points)
    for route, props, points in features(archive, "Station"):
        if route in routes:
            stops[route].append(("JP-" + props["N02_005g"], points))

    # Insert the actual junction of the Sendai connector into the longer main-line
    # segment it joins. At Mikuriya the two datasets differ by less than 30 cm.
    join = (38.37491376, 141.05874363)
    for points in tracks["東日本旅客鉄道", "東北線"]:
        if (38.37436, 141.05823) in points and (38.37505, 141.05887) in points:
            points.insert(points.index((38.37505, 141.05887)), join)
    for points in tracks["東海旅客鉄道", "東海道線"]:
        if points[-1] == (34.71924, 137.88653):
            points[-1] = (34.7192385, 137.88652779)

    for row in rows:
        operator = row["operator"]
        lines = row["lines"].split("+")
        graph = nx.Graph()
        a, b = sorted((row["from_id"], row["to_id"]))
        check({names[a], names[b]} == set(row["pair"].split(">")), f"Stale connection: {row}")
        for line in lines:
            for points in tracks[operator, line]:
                graph.add_weighted_edges_from((u, v, distance_km(u, v)) for u, v in pairwise(points))
            for sid, platform in stops[operator, line]:
                if sid in (a, b):
                    for pt in platform:
                        graph.add_edge(sid, pt, weight=distance_km(pins[sid], pt))
        path = nx.shortest_path(graph, a, b, weight="weight")
        points = [pins[a], *path[1:-1], pins[b]]
        yield Link(operator, lines[0], a, b, round(length(points), 3), encode_polyline(points), "connection")


def export_inventory(folder, names, pins, memberships, links, fragments, selected):
    def write(filename, columns, rows):
        with (folder / filename).open("w", newline="", encoding="utf-8") as stream:
            writer = csv.writer(stream, delimiter="\t", lineterminator="\n")
            writer.writerow(columns.split())
            writer.writerows(rows)

    write("station_groups.tsv", "id name lat lon",
          ((sid, names[sid], *pins[sid]) for sid in sorted(names)))
    write("station_lines.tsv", "id operator line station_code railway_type operator_type", sorted(memberships))
    write("links.tsv", "operator line from_id to_id km polyline method selected",
          ((e.operator, e.line, e.a, e.b, e.km, e.polyline, e.method, int(selected[e.a, e.b] is e))
           for e in links))
    # Record the disposition of all sections with fewer than two station groups.
    audit = []
    connections = {sid for e in links if e.method == "connection" for sid in (e.a, e.b)}
    for operator, line, lat, lon, sid in fragments:
        if line == "海峡線":
            decision = "shared_shinkansen_track"
        elif sid in connections or line == "石北線" or (line, sid) == ("武蔵野線", "JP-002947"):
            decision = "traced_connection"
        else:
            decision = "no_station_pair"
        audit.append((operator, line, lat, lon, sid, decision))
    write("review.tsv", "operator line sample_lat sample_lon station_id decision", audit)
    print(f"Japan: {len(names)} station groups, {len(links)} links, {len(selected)} unique pairs")


def validate_track(link, pins):
    key = link.a, link.b
    points = decode_polyline(link.polyline, key)
    check(link.a < link.b and link.km > 0 and abs(length(points) - link.km) < 0.01
          and distance_km(points[0], pins[link.a]) < 0.001
          and distance_km(points[-1], pins[link.b]) < 0.001, f"Invalid track: {key}")


def shinkansen_rows(names, pins, shinkansen, links):
    labels = {}
    with (PACKAGE / "stations.tsv").open(encoding="utf-8", newline="") as stream:
        for row in csv.DictReader(stream, delimiter="\t"):
            sid = "JP-" + row["group_code"]
            check(sid not in labels and all(row.values()) and names.get(sid) == row["name_ja"],
                  f"Invalid station metadata: {row}")
            labels[sid] = row
    check_keys("Shinkansen station metadata", shinkansen, labels.keys())

    by_line = defaultdict(nx.Graph)
    network = nx.Graph()
    for e in links:
        if e.line not in LINES:
            continue
        check(e.a in labels and e.b in labels and not network.has_edge(e.a, e.b),
              f"Unexpected edge: {e.a} - {e.b}")
        network.add_edge(e.a, e.b)
        by_line[e.line].add_edge(e.a, e.b, link=e)
    check_keys("Shinkansen track coverage", shinkansen, network.nodes)
    check(sorted(map(len, nx.connected_components(network))) == [5, 98],
          "Expected separate West Kyushu and main Shinkansen networks")

    stations, edges, geometries = [], [], []
    for sid, row in sorted(labels.items()):
        major = network.degree[sid] != 2 or sum(sid in g for g in by_line.values()) > 1
        stations.append((sid, names[sid], row["name_zh"] + "站", row["prefecture"], row["city"],
                         *pins[sid], int(major), 2 if major else 3))
    for line, (start, end, count, caps) in LINES.items():
        graph = by_line[line]
        ids = {names[sid]: sid for sid in graph}
        path = nx.shortest_path(graph, ids[start], ids[end])
        check(len(ids) == len(path) == len(graph) == count and graph.number_of_edges() == count - 1,
              f"Unexpected station order or branch on {line}")
        check(caps.keys() <= {names[sid] for sid in path[:-1]}, f"Unknown speed change on {line}")
        speed = caps[start]
        for u, v in pairwise(path):
            speed = caps.get(names[u], speed)
            e = graph[u][v]["link"]
            edges.append((e.a, names[e.a], e.b, names[e.b], line, e.km, "MLIT N02-25", speed))
            geometries.append((e.a, e.b, e.polyline))
    return stations, edges, geometries


def national_rows(names, pins, memberships, links, fast_rows):
    with (PACKAGE / "municipalities.tsv").open(encoding="utf-8", newline="") as stream:
        areas = {}
        for row in csv.DictReader(stream, delimiter="\t"):
            check(row["id"] not in areas and all(row.values()), f"Invalid municipality: {row}")
            areas[row["id"]] = row["prefecture"], row["city"]
    check_keys("N03 municipalities", names.keys(), areas.keys())
    fast_stations = {row[0]: row for row in fast_rows[0]}
    fast_speeds = {(row[0], row[2]): row[-1] for row in fast_rows[1]}

    # RailGraph consumes only one edge per undirected station pair. Keep the
    # Shinkansen track when it parallels a local line, then prefer shorter tracks.
    selected, speeds = {}, {}
    for sid, op, line, _, kind, company in memberships:
        speed = (110 if company == "2" else 90) if kind in ("11", "12") else 60
        speeds[op, line] = min(speeds.get((op, line), speed), speed)
    for e in sorted(links, key=lambda e: (e.line not in LINES, e.km, e.operator, e.line)):
        validate_track(e, pins)
        selected.setdefault((e.a, e.b), e)
    graph = nx.Graph()
    graph.add_edges_from(selected.keys())
    check_keys("National track coverage", names.keys(), graph.nodes)
    check(set(speeds) - {(e.operator, e.line) for e in links} == {("北海道旅客鉄道", "海峡線")},
          "Unexpected route without passenger links")
    stations, edges, geometries = [], [], []
    for sid, name in sorted(names.items()):
        if sid in fast_stations:
            check(fast_stations[sid][3:5] == areas[sid], f"Check Shinkansen address: {sid}")
            stations.append(fast_stations[sid])
        else:
            major = graph.degree[sid] >= 3
            display = name if name.endswith("駅") else name + "站"
            stations.append((sid, name, display, *areas[sid], *pins[sid], int(major), 2 if major else 3))
    for (a, b), e in sorted(selected.items()):
        speed = fast_speeds[a, b] if e.line in LINES else speeds[e.operator, e.line]
        edges.append((a, names[a], b, names[b], e.line, e.km, "MLIT N02-25", speed))
        geometries.append((a, b, e.polyline))
    return (stations, edges, geometries), selected


def write_database(path, stations, edges, geometries):
    create_new_db(path, "id name display_name province city lat lon is_major tier".split(), stations,
                  "from_id from_name to_id to_name line distance_km source max_speed_kmh".split(),
                  edges, geometries)
    with closing(sqlite3.connect(path)) as db:
        check(db.execute("PRAGMA integrity_check").fetchall() == [("ok",)], "Invalid SQLite DB")
    print(f"{path.name}: {len(stations)} stations, {len(edges)} edges, "
          f"{sum(row[5] for row in edges):.1f} km")


def bundle():
    """Include pinned N02 inputs and the N03 lookup, so a rebuild can run offline."""
    files = [
        PACKAGE / name for name in (
            "README.md", "rail_focus.db", "rail_focus_shinkansen.db", "stations.tsv",
            "municipalities.tsv", "connections.tsv", "branches-east.tsv", "branches-jr.tsv",
            "branches-other.tsv",
        )
    ]
    files += [CACHE / name for name in (
        "station_groups.tsv", "station_lines.tsv", "links.tsv", "review.tsv", "N02-25_GML.zip",
    )]
    files += [ROOT / "scripts" / name for name in (
        "build_japan_rail.py", "build_japan_municipalities.py", "test_japan_rail.py",
        "check_edges.py", "rail_polyline.py", "rebuild_db.py",
    )]
    target = CACHE / "RailFocus-JP-2025.zip"
    with tempfile.TemporaryDirectory(dir=CACHE) as temp:
        path = Path(temp) / target.name
        hashes = []
        with zipfile.ZipFile(path, "w") as archive:
            for file in files:
                key = file.relative_to(ROOT).as_posix()
                data = file.read_bytes()
                hashes.append(f"{hashlib.sha256(data).hexdigest()}  {key}\n")
                method = zipfile.ZIP_STORED if file.suffix == ".zip" else zipfile.ZIP_DEFLATED
                archive.writestr(zipfile.ZipInfo(key), data, compress_type=method)
            archive.writestr(zipfile.ZipInfo("SHA256SUMS"), "".join(hashes))
        path.replace(target)
    print(f"Offline bundle: {target}")


def build(offline=False):
    with zipfile.ZipFile(get_archive(CACHE, offline)) as archive:
        names, pins, shinkansen, memberships, links, fragments = inventory(archive, branch_rules())
        links.extend(connecting_links(archive, names, pins))
    fast = shinkansen_rows(names, pins, shinkansen, links)
    national, selected = national_rows(names, pins, memberships, links, fast)
    # Never open the packaged Chinese database. Validate both files before publishing.
    with tempfile.TemporaryDirectory(dir=PACKAGE) as temp:
        folder = Path(temp)
        write_database(folder / "rail_focus_shinkansen.db", *fast)
        write_database(folder / "rail_focus.db", *national)
        export_inventory(folder, names, pins, memberships, links, fragments, selected)
        for path in folder.iterdir():
            path.replace((PACKAGE if path.suffix == ".db" else CACHE) / path.name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--offline", action="store_true", help="Require a previously downloaded archive")
    parser.add_argument("--bundle", action="store_true", help="Package both databases and offline rebuild inputs")
    args = parser.parse_args()
    build(args.offline)
    if args.bundle:
        bundle()
