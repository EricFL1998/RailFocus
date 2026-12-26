"""Trace confirmed projects on the OSM extract used by build_real_rail_network.

Run after repair_station_links.py and before regenerating the offline indexes.
By default the transaction runs on an in-memory backup. Pass --apply to write
the packaged database. Station IDs in old journeys remain unchanged.
"""

import argparse
from collections import defaultdict
from heapq import heappop, heappush
from itertools import pairwise
from math import cos, radians
from pathlib import Path
import sqlite3

import numpy as np
import osmium

import build_real_rail_network as rail
from check_edges import decode_polyline


# Station pins from railway route members, including construction:railway.
# Historical ID -> (current station name, province, city, OSM node).
PINS = {
    "雄安西": ("雄安城际", "河北", "雄安新区", 11297643243),
    "保定南": ("保定南", "河北", "保定", 11297643251),
    "苏州东": ("苏州东", "江苏", "苏州", 12548076967),
    "靖江": ("靖江", "江苏", "泰州", 13850158114),
    "上海宝山": ("上海宝山", "上海", "上海", 10983612982),
    "上海东": ("上海东", "上海", "上海", 10983613119),
    "金山": ("上海金山", "上海", "上海", 13124881862),
    "海宁观潮": ("海宁观潮", "浙江", "嘉兴", 8323727916),
    "深圳西丽": ("西丽", "广东", "深圳", 8308409784),
    "深圳机场东": ("深圳机场东", "广东", "深圳", 11569422914),
    "云浮": ("云浮", "广东", "云浮", 12644750366),
    "金利": ("金利", "广东", "肇庆", 12382150910),
    "郯城西": ("郯城西", "山东", "临沂", 12149493790),
    "新沂东": ("新沂东", "江苏", "徐州", 12149493793),
    "六安北": ("六安北", "安徽", "六安", 11710655083),
    "金寨东": ("金寨东", "安徽", "六安", 11710655086),
    "金寨南溪": ("南溪", "安徽", "六安", 11710655089),
}


# Whitelisted relations and a few specific station approaches. Only shared
# track nodes are routable, subject to the documented Lanling yard correction.
# Each entry uses historical IDs, e.g. 嘉兴北 (嘉善北), 横栏 (中山西).
ROUTES = (
    ("成渝高速线", 120, "沙坪坝 重庆", (3419497,), ()),
    ("渝厦高速线", 120, "重庆 重庆东", (15326434, 20189535), ()),
    ("包西高速线", 350, "延安 延安新区 延川 清涧北 绥德西 米脂北 榆林南", (19529971,), ()),
    ("雄忻高速线", 350, "雄安 雄安西 保定东 保定南 望都北 唐县 曲阳 阜平 五台山 五台县 定襄北 忻州西",
     (17086332, 10066765), (1529479334,)),
    ("宁淮城际铁路", 350, "淮安东 洪泽 金湖 天长 六合西", (10065737,), ()),
    ("通苏嘉甬高速铁路", 350, "张家港 常熟西 苏州北 苏州东 苏州南 嘉兴北 嘉兴南 海盐西 慈溪 庄桥",
     (17809009,), ()),
    ("盐宜高速线", 350, "盐城 兴化东 泰州南 泰兴东 靖江", (19821461,), (1099858582,)),
    ("盐宜高速线", 250, "靖江 江阴 惠山", (19821461,), ()),
    ("沪苏通铁路", 200, "太仓 上海宝山 上海东 四团", (8400678, 19575182), ()),
    ("杭台高速线", 350, "桐乡 海宁观潮 钱塘", (11930610,), (1546356434,)),
    ("杭台高速线", 250, "钱塘 萧山机场 绍兴北", (11930610,), ()),
    ("京滨城际线", 250, "北辰 天津机场 滨海西", (11898040,), ()),
    ("深湛线", 200, "深圳西丽 深圳机场东 东莞滨海湾 南沙", (8381929,), (1244598620,)),
    ("深湛线", 250, "南沙 中山北 横栏 江门", (8381929,), ()),
    ("南珠高速线", 350, "江门 鹤山西 高明 佛肇 云浮 罗定北 岑溪东", (16662342,), ()),
    ("珠肇高速线", 350, "高明 金利 肇庆东", (17172781,), ()),
    ("甬广高速线", 350, "漳浦 东山县 诏安南 饶平南 汕头", (19268800,), (1458050767, 1040590491)),
    ("潍宿高速线", 350, "临沂北 郯城西 新沂东 宿迁东", (17994788, 7047173), (1551194450,)),
    ("潍宿高速线", 250, "宿迁东 泗阳", (17994788, 7047173), (1551194450,)),
    ("穗深城际铁路", 140, "东莞西 望牛墩", (6956265,), ()),
    ("广深线", 160, "新塘南 东莞", (408151,), ()),
    ("沪渝蓉高速铁路", 350, "六安北 金寨东 金寨南溪 麻城北", (17327779,), ()),
)


def load_tracks(routes=ROUTES, pins=PINS):
    members = {}
    wanted = {rid for _, _, _, relations, _ in routes for rid in relations}
    stream = osmium.FileProcessor(rail.PBF_PATH, osmium.osm.RELATION)
    for rel in stream.with_filter(osmium.filter.IdFilter(sorted(wanted))):
        members[rel.id] = [member.ref for member in rel.members if member.type == "w"]
    if wanted != members.keys():
        raise ValueError(f"Missing OSM railway relations {wanted - members.keys()}")

    wanted = {wid for ids in members.values() for wid in ids}
    wanted.update(wid for _, _, _, _, extra in routes for wid in extra)
    ways = {}
    points = {node for _, _, _, node in pins.values()}
    stream = osmium.FileProcessor(rail.PBF_PATH, osmium.osm.WAY)
    for way in stream.with_filter(osmium.filter.IdFilter(sorted(wanted))):
        if way.tags.get("railway") not in {"rail", "construction"}:
            continue
        if way.tags.get("construction", "rail") != "rail":
            continue
        nodes = [node.ref for node in way.nodes]
        ways[way.id] = nodes
        points.update(nodes)

    coords = {}
    stream = osmium.FileProcessor(rail.PBF_PATH, osmium.osm.NODE)
    for node in stream.with_filter(osmium.filter.IdFilter(sorted(points))):
        if node.location.valid():
            coords[node.id] = node.location.lat, node.location.lon
    if points != coords.keys():
        raise ValueError(f"Missing {len(points - coords.keys())} OSM coordinates")
    # At Lanling the two directions overlap for 2 km but OSM uses separate
    # node IDs for the same end of the yard. Use one centreline vertex at the
    # surveyed cross-section, not a distance-based join of unrelated tracks.
    if 1451026313 in ways:
        if km(coords[13307832977], coords[12149493786]) > 0.008:
            raise ValueError("Recheck the Lanling station geometry")
        ways[1451026313] = [12149493786 if n == 13307832977 else n for n in ways[1451026313]]
    return members, ways, coords


def km(a, b):
    return rail.haversine_km(*a, *b)


def gap(left, right, guides=()):
    # A schematic curve through the published bends, tangent to the actual
    # OSM station approaches. Only interpolate gaps in the track data.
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


def track_graph(segments, coords):
    graph = defaultdict(dict)
    for nodes in segments:
        for a, b in pairwise(nodes):
            graph[a][b] = graph[b][a] = km(coords[a], coords[b])
    return graph


def station_approach(pin, graph, coords):
    # Project onto actual track segments. Long, straight stretches often have
    # very few intermediate vertices in OpenStreetMap.
    lat, lon = pin
    scale = cos(radians(lat))
    best = {}
    minimum = float("inf")
    for a, links in graph.items():
        y, x = coords[a]
        for b, length in links.items():
            if a > b or length <= 0:
                continue
            dy = coords[b][0] - y
            dx = (coords[b][1] - x) * scale
            t = ((lat - y) * dy + (lon - x) * scale * dx) / (dx * dx + dy * dy)
            t = min(1, max(0, t))
            foot = y + t * dy, x + t * dx / scale
            offset = km(pin, foot)
            minimum = min(minimum, offset)
            if offset <= minimum + 0.1:
                for node in (a, b):
                    item = (offset, km(foot, coords[node]), foot)
                    if node not in best or item < best[node]:
                        best[node] = item
    return minimum, {node: item for node, item in best.items() if item[0] <= minimum + 0.1}


def trace(graph, coords, origin, destination, starts, ends):
    costs, previous = {}, {}
    queue = []
    for node, (offset, partial, _) in starts.items():
        costs[node] = offset + partial
        heappush(queue, (costs[node], node))
    target, shortest = None, float("inf")
    while queue:
        distance, node = heappop(queue)
        if distance >= shortest:
            break
        if distance > costs[node]:
            continue
        if node in ends:
            offset, partial, _ = ends[node]
            if distance + partial + offset < shortest:
                shortest, target = distance + partial + offset, node
        for other, segment in graph[node].items():
            candidate = distance + segment
            if candidate < costs.get(other, float("inf")):
                costs[other] = candidate
                previous[other] = node
                heappush(queue, (candidate, other))
    if target is None:
        raise ValueError("No continuous railway between station pins")
    nodes = [target]
    while nodes[-1] in previous:
        nodes.append(previous[nodes[-1]])
    nodes.reverse()
    return [origin, starts[nodes[0]][2], *(coords[n] for n in nodes), ends[target][2], destination]


def station_pins(db, coords):
    for sid, (name, province, city, node) in PINS.items():
        lat, lon = (round(value, 6) for value in coords[node])
        db.execute(
            "INSERT INTO stations VALUES (?, ?, ?, ?, ?, ?, ?, 0, 4) "
            "ON CONFLICT(id) DO UPDATE SET name=excluded.name, display_name=excluded.display_name, "
            "province=excluded.province, city=excluded.city, lat=excluded.lat, lon=excluded.lon",
            (sid, name, name + "站", province, city, lat, lon),
        )
    return {sid: (lat, lon) for sid, lat, lon in db.execute("SELECT id,lat,lon FROM stations")}


def write_edge(db, names, a, b, line, speed, points):
    if b < a:
        a, b = b, a
        points = points[::-1]
    length = sum(km(x, y) for x, y in pairwise(points))
    if not 0 < length < 1.8 * km(points[0], points[-1]):
        raise ValueError(f"Check detour at {a} – {b}: {length} km")
    compact = rail.simplify_coords(points, tolerance_deg=0.0001)
    if len(compact) < 3:
        raise ValueError(f"No intermediate shape at {a} – {b}")
    source = "osm_hsr" if speed >= 200 else "osm_rail"
    record = (names[a], names[b], line, round(length, 2), source, speed, a, b)
    existing = db.execute(
        "SELECT line FROM edges WHERE (from_id=? AND to_id=?) OR (from_id=? AND to_id=?)",
        (a, b, b, a),
    ).fetchone()
    if existing is None:
        db.execute(
            "INSERT INTO edges (from_name,to_name,line,distance_km,source,max_speed_kmh,from_id,to_id) "
            "VALUES (?,?,?,?,?,?,?,?)", record,
        )
    elif existing == (line,):
        db.execute(
            "UPDATE edges SET from_name=?,to_name=?,line=?,distance_km=?,source=?,max_speed_kmh=? "
            "WHERE from_id=? AND to_id=?", record,
        )
    else:
        raise ValueError(f"Existing link {a} – {b} uses {existing[0]}")
    db.execute("INSERT OR REPLACE INTO edge_geometries VALUES (?, ?, ?)",
               (a, b, rail.encode_polyline(compact)))
    print(f"{line} {names[a]} – {names[b]} {length:.2f} km")


def remove_mismatches(db, names):
    # The previous Haining Guanchao and Jinshan pins split the original
    # Shanghai–Hangzhou line. Rejoin the three existing track geometries.
    def original_leg(a, b):
        key = tuple(sorted((a, b)))
        row = db.execute(
            "SELECT polyline FROM edge_geometries WHERE from_id=? AND to_id=?", key,
        ).fetchone()
        points = decode_polyline(row[0], key)
        return points if a < b else points[::-1]

    if db.execute("SELECT 1 FROM edges WHERE from_id='海宁观潮' AND to_id='金山'").fetchone():
        east = original_leg("海宁观潮", "金山") + original_leg("金山", "海宁")[1:]
        for start in ("杭州", "杭州东"):
            points = original_leg(start, "海宁观潮") + east[1:]
            write_edge(db, names, start, "海宁", "(原)沪杭线", 140, points)

    # Two Shenzhen placeholders split unrelated lines near Dongguan. Their
    # actual through paths are traced again above. Old Yunfu and the Guangshi
    # spur serve freight only.
    for sid, previous in {
        "海宁观潮": ("杭州", "杭州东", "金山"),
        "金山": ("海宁",),
        "深圳西丽": ("东莞", "新塘南", "广州白云"),
        "深圳机场东": ("望牛墩", "东莞西"),
        "云浮": ("肇庆",),
        "定襄北": ("军粮城北", "包头", "北京大兴", "塘沽", "天津北站", "天津西", "巴彦淖尔", "滨海北"),
    }.items():
        for other in previous:
            key = tuple(sorted((sid, other)))
            db.execute("DELETE FROM edge_geometries WHERE from_id=? AND to_id=?", key)
            db.execute("DELETE FROM edges WHERE from_id=? AND to_id=?", key)


def connect_nanyang(db, pins, names):
    # Approved station sequence and length as of November 2026. The western
    # three new stations are estimates registered to the published plans.
    # At Luoshan and Xixian use the actual Nanjing–Xi'an stations.
    if names.get("罗山南") != "罗山":
        raise ValueError("Run repair_station_links.py first")
    for sid, point in {"唐河北": (32.752, 112.858), "泌阳": (32.649, 113.260),
                       "桐柏北": (32.439, 113.503)}.items():
        pins[sid] = point
        db.execute("UPDATE stations SET lat=?,lon=? WHERE id=?", (*point, sid))
    # The old pin at Tanghe North was snapped to Tanghe on the conventional
    # railway. The Nanjing–Xi'an links have been retraced via Tanghe itself.
    old = db.execute("SELECT from_id,to_id FROM edges WHERE (from_id='唐河北' OR to_id='唐河北') "
                     "AND line IN ('宁西线','京广线','浩吉线')").fetchall()
    for table in ("edge_geometries", "edges"):
        db.executemany(f"DELETE FROM {table} WHERE from_id=? AND to_id=?", old)

    stops = "南阳东 唐河北 泌阳 桐柏北 信阳东 罗山南 息县 潢川南 商城 固始 金寨东".split()
    # No full surveyed alignment in this extract. Interpolate the corridor
    # using neighbouring station bearings and apportion 390 km by arc length.
    path = [np.array(pins[s]) for s in stops]
    path = [2 * path[0] - path[1], *path, 2 * path[-1] - path[-2]]
    lengths = {}
    for i, (a, b) in enumerate(pairwise(stops)):
        # One undirected edge per pair. For parallel lines the graph uses
        # the faster alignment, without adding a transfer or another stop.
        key = tuple(sorted((a, b)))
        if (a, b) in {("罗山南", "息县"), ("商城", "固始")}:
            db.execute("UPDATE edges SET line='南信合高速线' WHERE from_id=? AND to_id=? "
                       "AND line='宁西线'", key)
        points = [pins[a], *gap(path[i:i+2], path[i+2:i+4]), pins[b]]
        lengths[key] = sum(km(x, y) for x, y in pairwise(points))
        write_edge(db, names, a, b, "南信合高速线", 350, points)
    total = sum(lengths.values())
    if not 350 < total < 400:
        raise ValueError(f"Check Nanyang–Jinzhai alignment: {total}")
    for pair, length in lengths.items():
        db.execute("UPDATE edges SET distance_km=? WHERE from_id=? AND to_id=?",
                   (round(390 * length / total, 2), *pair))


def connect_hefei(db, pins, names, graph, coords, end):
    # The approved approach follows the existing line for 30.866 km out of
    # Hefei South. Join its tangent to the first mapped track past Guanting.
    key = ("六安", "合肥南")
    encoded, = db.execute("SELECT polyline FROM edge_geometries WHERE from_id=? AND to_id=?", key).fetchone()
    points = decode_polyline(encoded, key)[::-1]
    approach = [pins["合肥南"]]
    remaining = 30.866
    for a, b in pairwise(points):
        length = km(a, b)
        if length > remaining:
            approach.append(tuple(x + (y - x) * remaining / length for x, y in zip(a, b)))
            break
        remaining -= length
        approach.append(b)
    first = 12714996085
    new = trace(graph, coords, coords[first], pins["六安北"], {first: (0, 0, coords[first])}, end)[2:]
    if not 5 < km(approach[-1], new[0]) < 7:
        raise ValueError("Check the Hefei junction")
    write_edge(db, names, "合肥南", "六安北", "沪渝蓉高速铁路", 350, [*approach, *gap(approach, new), *new])


def connect(db, members, ways, coords):
    before = set(db.execute("SELECT from_id,to_id FROM edges"))
    pins = station_pins(db, coords)
    names = dict(db.execute("SELECT id,name FROM stations"))
    remove_mismatches(db, names)
    connect_nanyang(db, pins, names)
    for line, speed, route, relations, extra in ROUTES:
        ids = [w for rid in relations for w in members[rid]] + list(extra)
        graph = track_graph((ways[w] for w in ids if w in ways), coords)
        approaches = {}
        for sid in route.split():
            offset, approaches[sid] = station_approach(pins[sid], graph, coords)
            # The mapped approach to Zhuangqiao ends at the north throat.
            # Do not let this exception relax station snapping elsewhere.
            limit = 1.3 if sid == "庄桥" else 0.6
            if offset > limit:
                raise ValueError(f"{sid} is {offset:.3f} km off {line}")
        for a, b in pairwise(approaches):
            points = trace(graph, coords, pins[a], pins[b], approaches[a], approaches[b])
            write_edge(db, names, a, b, line, speed, points)
        if 17327779 in relations:
            connect_hefei(db, pins, names, graph, coords, approaches["六安北"])

    after = set(db.execute("SELECT from_id,to_id FROM edges"))
    if after != set(db.execute("SELECT from_id,to_id FROM edge_geometries")):
        raise ValueError("Edge and geometry keys differ")
    active = {sid for key in before for sid in key}
    reached = {sid for key in after for sid in key}
    # Shanghai Jinshan now has its correct pin but needs the separate
    # Shanghai–Hangzhou section. It cannot be used as a Haining stop.
    if not active - {"金山"} <= reached:
        raise ValueError(f"Newly isolated stations: {active - reached}")
    # Every new segment must reach a previously connected station through
    # other confirmed intervals, not just be a self-contained component.
    anchors = active & reached
    while True:
        new = {s for key in after if anchors.intersection(key) for s in key} - anchors
        if not new:
            break
        anchors.update(new)
    if not reached <= anchors:
        raise ValueError(f"Disconnected route: {reached - anchors}")
    for a, b, encoded in db.execute("SELECT from_id,to_id,polyline FROM edge_geometries"):
        if (a, b) not in before or a in PINS or b in PINS:
            points = decode_polyline(encoded, (a, b))
            if km(points[0], pins[a]) > 0.001 or km(points[-1], pins[b]) > 0.001:
                raise ValueError(f"Geometry mismatch: {a} – {b}")
    print(f"Added {len(after - before)}, removed {len(before - after)}, "
          f"{len(reached - active)} newly connected, {len(names) - len(reached)} isolated")
    print("Newly connected:", " ".join(sorted(reached - active)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="Update the packaged database")
    args = parser.parse_args()
    data = load_tracks()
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
