"""Repair selected passenger routes, preserving identifiers of distinct sites.

Run after build_real_rail_network.py --export-db and before build_window_scenery.py.
Uses the same local OpenStreetMap extract and Python dependencies as the former.
See docs/RAIL_LINK_SOURCES.md for the online checks behind this allowlist.
"""

from collections import defaultdict
from itertools import pairwise
import sqlite3

import numpy as np
import osmium
from shapely.ops import substring

import build_real_rail_network as rail
from check_edges import decode_polyline


# Existing ID -> current operating name. Keep distinct stations distinct even
# when a newer station has inherited an older one's former name.
NAMES = {
    "临澧": "临澧西", "安江": "安江东", "书院": "杨桥", "上杭北": "上杭",
    "响水": "响水县", "肃宁东": "肃宁河间", "阜南东": "阜南",
    "罗山南": "罗山",
}
NEW_STATIONS = {
    "五台山北": ("山西", "忻州"), "冠豸山南": ("福建", "龙岩"),
    "棠下": ("广东", "江门"), "均安": ("广东", "佛山"),
    "东凤": ("广东", "中山"), "黄圃": ("广东", "中山"),
    "阜阳": ("安徽", "阜阳"), "淮滨": ("河南", "信阳"), "潢川": ("河南", "信阳"),
    "新县": ("河南", "信阳"), "麻城": ("湖北", "黄冈"), "黄州": ("湖北", "黄冈"),
    "唐河": ("河南", "南阳"), "桐柏": ("河南", "南阳"), "信阳": ("河南", "信阳"),
}
CITIES = {"吴堡": "榆林", "安江": "怀化", "书院": "邵阳", "冠豸山": "龙岩"}

# Same-station duplicates removed from the network. Keep currentStationId()
# in StationDataAccess.kt in sync so old journeys resolve by primary key.
DUPLICATES = {
    "松江南": "上海松江", "松山湖北": "松山湖", "泰康": "杜尔伯特",
    "西九龙": "香港西九龙", "珠三角枢纽机场": "佛肇",
}

# Station sites from the same OSM snapshot, including construction and
# proposed nodes excluded by the running-rail filter in extract_osm_rail().
# Old ID -> current name, latitude, longitude. No track inferred from a site.
SITES = {
    "南沙": ("南沙", 22.700258, 113.553164),  # Station plan, see RAIL_LINK_SOURCES.md
    "延安新区": ("延安新区", 36.651076, 109.579558),  # 12520717089
    "延川": ("延川", 36.886410, 110.083280),  # 12520763498
    "清涧北": ("清涧北", 37.143250, 110.127556),  # 12520800001
    "绥德西": ("绥德西", 37.532082, 110.208639),  # 12520800004
    "米脂北": ("米脂北", 37.793936, 110.127593),  # 12520800007
    "榆林南": ("榆林南", 38.218969, 109.734036),  # 12520800023
    "兴化东": ("兴化东", 32.915644, 119.890285),  # 13297115248
    "泰兴东": ("泰兴东", 32.181818, 120.063634),  # 13297115253
    "宿迁东": ("宿迁东", 33.961288, 118.371915),  # 12149493796
    "钱塘": ("钱塘", 30.293853, 120.516556),  # 11136998899
    "萧山机场": ("萧山机场", 30.234313, 120.428166),  # 12520206097
    "东莞滨海湾": ("东莞滨海湾", 22.768669, 113.697718),  # 11569540722
    "横栏": ("中山西", 22.512412, 113.247347),  # 11597434457
    "霍山": ("霍山", 31.421439, 116.400226),  # 13388609596
    "黄尾": ("黄尾", 31.138756, 116.319413),  # 13388609599
    "岳西": ("岳西", 30.886280, 116.365342),  # 13388616202
    "江浦": ("浦口南", 32.016750, 118.530609),  # 7197220320
    "麻元": ("咸塘", 26.962771, 112.738985),  # 4246064710
    "达琼果": ("达琼果", 30.306100, 90.798420),  # 7296234980
    "文庙": ("泊头东", 38.169357, 116.656104),  # 11297336768
    "渤海新区西": ("黄骅东", 38.294903, 117.495735),  # 11297405062
    "黄骅新": ("黄骅南", 38.322635, 117.333821),  # 11297399866
    "渤海新区": ("黄骅港", 38.276403, 117.726575),  # 11297405064, not the freight station
    "嘉兴北": ("嘉善北", 30.941891, 120.811134),  # 12609648091
    # Station sites estimated from the 2026 environmental report and yard
    # survey samples. See the page-by-page sources in RAIL_FUTURE_SOURCES.md.
    "淮滨东": ("淮滨南", 32.382, 115.381),
    "潢川南": ("潢川南", 32.084, 115.049),
    "新县北": ("新县北", 31.678, 114.860),
    "红安东": ("红安", 31.323, 114.675),
    "麻城西": ("麻城西", 31.152, 114.912),
    "新洲东": ("武汉新洲", 30.807, 114.838),
}

PROJECT_NAMES = {"海盐西": "海盐"}
DISTRICTS = {
    "延安": ("延安新区",), "榆林": ("红碱淖",), "杭州": ("钱塘",), "中山": ("横栏",),
    "安庆": ("黄尾",), "南京": ("江浦", "高淳"), "衡阳": ("麻元",), "拉萨": ("达琼果",),
    "沧州": ("文庙", "黄骅新", "交河", "渤海新区"), "保定": ("唐县", "曲阳", "阜平"), "忻州": ("五台山", "五台县"),
    "邯郸": ("魏县", "成安"), "海西": ("香日德", "夏日哈"), "呼伦贝尔": ("阿荣旗",),
    "牡丹江": ("镜泊湖",), "合肥": ("八斗",), "漳州": ("东山县",), "齐齐哈尔": ("甘南",),
    "佛山": ("佛肇",), "张家口": ("深井",), "衡水": ("武邑", "阜城南"),
    "宜宾": ("南溪",),
}

# Each new interval must exist on the named OSM line; the database stores
# undirected edges once, oriented by station ID. Do not infer a line from a
# nearby track, adjoining cities or legacy distance-only pairs.
ROUTES = [
    ("滨洲线", ["杜尔伯特", "牙克石", "海拉尔", "满洲里"]),
    ("太中线", ["吕梁", "柳林南", "吴堡"]),
    ("京原线", ["北京西", "五台山北"]),
    ("北同蒲线", ["五台山北", "太原东"]),
    ("包西高速线", ["西安北", "延安"]),
    ("呼鄂线", ["呼和浩特", "鄂尔多斯"]),
    ("赣瑞龙线", ["瑞金", "长汀南", "冠豸山南", "古田会址"]),
    ("清冠线", ["冠豸山", "冠豸山南"]),
    ("龙龙高速铁路", ["古田会址", "上杭北", "武平"]),
    ("怀衡线", ["怀化南", "安江", "洞口"]),
    ("怀衡线", ["邵东", "书院", "西渡"]),
    ("石长线", ["石门县北", "临澧", "常德"]),
    ("青盐线", ["连云港", "响水", "滨海港"]),
    ("京港高速线", ["任丘西", "肃宁东", "深州东"]),
    ("广湛高速线", ["佛山", "佛肇", "新兴南"]),
    ("南沙港线", ["棠下", "均安", "东凤", "黄圃", "南沙"]),
    ("衡港高速线", [
        "衡水北", "武邑", "阜城南", "交河", "泊头西", "文庙", "沧州西", "沧州东",
        "黄骅新", "渤海新区西", "渤海新区",
    ]),
    ("京沪高铁", ["天津南", "沧州西"]),
    ("京沪高铁", ["天津西", "沧州西"]),
    ("青藏线", ["雁石坪", "安多", "那曲"]),
    ("京九线", ["阜阳", "阜南东", "淮滨", "潢川", "新县", "麻城", "黄州", "九江"]),
    ("宁西线", ["南阳站", "唐河", "桐柏", "信阳", "罗山南", "息县", "潢川", "商城"]),
]
NO_BOARDING = {
    "八斗", "珏山所", "达琼果", "唐古拉山", "措那湖", "布玛德", "布强格", "阿荣旗", "麻元",
    "唐古拉北", "唐古拉", "唐古拉南", "扎加藏布", "托居",
}
CORRECTED = set(NAMES) | set(NEW_STATIONS) | {
    "满洲里", "海拉尔", "牙克石", "柳林南", "吴堡", "延安", "鄂尔多斯", "长汀南", "冠豸山",
}


def trace_routes(stations):
    data = rail.extract_osm_rail()
    by_name = defaultdict(list)
    for name, lat, lon in data["osm_stations"]:
        by_name[name].append((lat, lon))
    positions = {}
    for sid in sorted({sid for _, route in ROUTES for sid in route}):
        if sid in SITES:
            positions[sid] = SITES[sid][1:]
        elif sid in CORRECTED:
            matches = by_name[NAMES.get(sid, sid)]
            if len(matches) != 1:
                raise ValueError(f"Expected exactly one OSM station for {sid}: {matches}")
            positions[sid] = tuple(round(value, 6) for value in matches[0])
        else:
            positions[sid] = (stations[sid]["lat"], stations[sid]["lon"])

    coords = data["node_coords"]
    ids = list(coords)
    latitudes, longitudes = np.array(list(coords.values())).T
    station_nodes = defaultdict(set)
    node_to_station = {}
    # On straight high-speed approaches the OSM vertices can be kilometres
    # apart. Only use the named alignment at these sites (nearby freight
    # tracks are unrelated). The station itself remains at the mapped pin.
    alignments = {
        line: {n for w in data["ways"] if w[2] == line for n in w[1]}
        for line in ("广湛高速线", "衡港高速线", "南沙港线", "宁西线")
    }
    dedicated = {
        sid: line for line, route in ROUTES if line in alignments
        for sid in route if sid not in {"佛山", "新兴南", "沧州西", "衡水北", "南阳站", "潢川"}
    }
    wide_yards = {"响水", "任丘西", "肃宁东", "沧州西", "麻城", "黄州", "九江", "信阳", "南阳站"}
    for sid, (lat, lon) in positions.items():
        radius = 1.0 if sid in wide_yards or sid in dedicated else 0.5
        if sid == "佛肇":
            radius = 2.2
        nearby = (abs(latitudes - lat) < radius / 110) & (abs(longitudes - lon) < radius / 65)
        for i in np.flatnonzero(nearby):
            nid = ids[i]
            if sid in dedicated and nid not in alignments[dedicated[sid]]:
                continue
            if rail.haversine_km(lat, lon, *coords[nid]) <= radius:
                station_nodes[sid].add(nid)
                node_to_station[nid] = sid

    # Use real rail ways only. No cross-component stitching or missing-node
    # shortcuts. Reuse the network builder's turn restrictions and encoding.
    ways = [w for w in data["ways"] if all(n in coords for n in w[1])]
    segments, adjacency = rail.build_topological_segments(ways, coords, node_to_station)
    links = rail.contract_to_station_edges(
        stations, positions, station_nodes, node_to_station, segments, adjacency
    )
    verified = {}
    for line, route in ROUTES:
        for pair in pairwise(route):
            key = tuple(sorted(pair))
            edge = links.get(key)
            if not edge or edge["line"] != line or edge["points_simp"] < 3:
                raise ValueError(f"Unverified interval {pair} on {line}: {edge and edge['line']}")
            # Include both station throats, not just the vertex-to-vertex distance.
            edge["km"] = round(sum(rail.haversine_km(*a, *b) for a, b in pairwise(edge["coords"])), 2)
            verified[key] = edge
    return positions, verified


def add_surveyed_routes(stations, positions, verified):
    """Station order and engineering mileage are cited in RAIL_LINK_SOURCES.md."""
    # Station-to-station main tracks of OSM relation 17991379. The intervening
    # station-yard ways have just two nodes either side of each station pin.
    plz = [1312406968, 1312429696, 1312434371, 1312450080, 1312453525]
    # Relation 19979302 currently has station approaches but no intermediate
    # tracks. Use the published interstation distances and a schematic curve
    # between the actual approaches. 潜山—安庆西 already has a through track.
    lq = [1459807420, 1459807422, 1459807423, 1459807424, 1459807425]
    nodes = osmium.IdTracker()
    ways = {}
    for way in osmium.FileProcessor(rail.PBF_PATH, osmium.osm.WAY).with_filter(osmium.filter.IdFilter(plz + lq)):
        ways[way.id] = [n.ref for n in way.nodes]
        for ref in ways[way.id]:
            nodes.add_node(ref)
    coords = {
        n.id: (n.location.lat, n.location.lon)
        for n in osmium.FileProcessor(rail.PBF_PATH, osmium.osm.NODE).with_filter(nodes.id_filter())
    }

    def pin(sid):
        if sid in positions:
            return positions[sid]
        return SITES[sid][1:] if sid in SITES else (stations[sid]["lat"], stations[sid]["lon"])

    def segment(a, b, line, speed, points, km):
        if a > b:
            a, b, points = b, a, points[::-1]
        verified[a, b] = dict(line=line, speed=speed, is_hsr=True, km=round(km, 2),
                              polyline=rail.encode_polyline(points))

    stops = ["平顶山西", "平顶山南", "舞阳北", "漯河西", "周口西", "周口东"]
    for (a, b), way in zip(pairwise(stops), plz, strict=True):
        points = [pin(a), *(coords[n] for n in ways[way]), pin(b)]
        if max(rail.haversine_km(*p, *q) for p, q in (points[:2], points[-2:])) > 1.5:
            raise ValueError(f"Check station approach at {a} or {b}")
        km = sum(rail.haversine_km(*p, *q) for p, q in pairwise(points))
        segment(a, b, "平漯周高速铁路", 350, rail.simplify_coords(points), km)

    stops = ["六安", "霍山", "黄尾", "岳西", "潜山"]
    for (a, b), (u, v), km in zip(pairwise(stops), pairwise(lq), (38.84, 32.5, 28.68, 45.72), strict=True):
        p = np.array(pin(a))
        q = np.array(pin(b))
        # The first and last stations lie on intersecting east-west lines.
        start = np.array(coords[ways[u][-1]])
        end = np.array(coords[ways[v][0]])
        reach = np.linalg.norm(q - p) / 4
        c = p + (start - p) * reach / np.linalg.norm(start - p)
        d = q + (end - q) * reach / np.linalg.norm(end - q)
        points = [tuple((1-t)**3*p + 3*t*(1-t)**2*c + 3*t*t*(1-t)*d + t**3*q)
                  for t in np.linspace(0, 1, 33)]
        segment(a, b, "六庆高速线", 250, points, km)

    # Published station distances (table 2.1-4) and intermediate controls
    # from bridge, river and right-of-way surveys in the Fuyang–Huanggang
    # report. Avoid treating a settlement's coordinates as a station.
    stops = ["阜阳西", "阜南东", "淮滨东", "潢川南", "新县北", "红安东", "麻城西", "新洲东", "黄州"]
    controls = [
        (34.329, [(32.87400, 115.75006), (32.80283, 115.73509), (32.72037, 115.65753),
                  (32.67818, 115.60532), (32.64737, 115.56715)]),
        (33.13, [(32.61403, 115.50685), (32.52131, 115.47502), (32.43590, 115.43234),
                 (32.41193, 115.40616)]),
        (47.12, [(32.19982, 115.21451), (32.11154, 115.12732)]),
        (49.30, [(31.99805, 114.97170), (31.87042, 114.90140), (31.82431, 114.89176),
                 (31.78274, 114.88610), (31.73446, 114.87286), (31.68796, 114.86097)]),
        (45.21, [(31.61159, 114.84961), (31.55534, 114.82522), (31.51028, 114.80082),
                 (31.43315, 114.72182), (31.38493, 114.68191), (31.37174, 114.66992)]),
        (31.95, [(31.29095, 114.68111), (31.27525, 114.69627), (31.26442, 114.70894),
                 (31.24843, 114.75099), (31.24119, 114.80716), (31.24036, 114.83081),
                 (31.22816, 114.86538), (31.19420, 114.90215), (31.16095, 114.91103)]),
        (39.46, [(31.09000, 114.92134), (31.05034, 114.90830), (30.88710, 114.84796),
                 (30.85356, 114.84197)]),
        (29.95, [(30.75221, 114.85379)]),
    ]
    for (a, b), (km, guide) in zip(pairwise(stops), controls, strict=True):
        points = [pin(a), *guide, pin(b)]
        length = sum(rail.haversine_km(*x, *y) for x, y in pairwise(points))
        if not 0.90 < length / km < 1.10:
            raise ValueError(f"Check surveyed mileage for {a} – {b}: {length:.2f} vs {km}")
        segment(a, b, "阜黄高速线", 350, points, km)


def apply_repairs(db, stations, positions, verified):
    used = set(db.execute("SELECT from_id, to_id FROM edges"))
    for sid in sorted(CORRECTED):
        lat, lon = positions[sid]
        if sid in NEW_STATIONS and sid not in stations:
            province, city = NEW_STATIONS[sid]
            db.execute(
                "INSERT INTO stations VALUES (?, ?, ?, ?, ?, ?, ?, 0, 4)",
                (sid, sid, sid + "站", province, city, lat, lon),
            )
        else:
            name = NAMES.get(sid, sid)
            city = CITIES.get(sid, stations[sid]["city"])
            db.execute(
                "UPDATE stations SET name=?, display_name=?, city=?, lat=?, lon=? WHERE id=?",
                (name, name + "站", city, lat, lon, sid),
            )
    # This ID already owns both tracks. Its duplicate ID is still usable in
    # historical data; do not introduce a fake zero-length transfer.
    db.execute("UPDATE stations SET name='松山湖北', display_name='松山湖北站', city='东莞' WHERE id='松山湖'")
    db.execute("UPDATE edges SET from_name='松山湖北' WHERE from_id='松山湖'")
    db.execute("UPDATE edges SET to_name='松山湖北' WHERE to_id='松山湖'")
    for sid, (name, lat, lon) in SITES.items():
        db.execute(
            "UPDATE stations SET name=?, display_name=?, lat=?, lon=? WHERE id=?",
            (name, name + "站", lat, lon, sid),
        )
    for sid, name in PROJECT_NAMES.items():
        db.execute("UPDATE stations SET name=?, display_name=? WHERE id=?", (name, name + "站", sid))
    for city, ids in DISTRICTS.items():
        db.executemany("UPDATE stations SET city=? WHERE id=?", [(city, sid) for sid in ids])
    db.execute("UPDATE stations SET province='黑龙江' WHERE id='甘南'")
    db.execute("UPDATE stations SET province='陕西' WHERE id='红碱淖'")
    for duplicate, canonical in DUPLICATES.items():
        if canonical not in stations or any(duplicate in pair for pair in used):
            raise ValueError(f"Check duplicate station {duplicate}")
        db.execute("DELETE FROM stations WHERE id=?", (duplicate,))

    # At Bahe the new line feeds into the existing approach to Xishui South.
    # Project the EIA construction limit (p. 757) onto that track and share
    # its southern portion, without adding the junction as a passenger stop.
    key = ("浠水南", "黄冈东")
    encoded, = db.execute(
        "SELECT polyline FROM edge_geometries WHERE from_id=? AND to_id=?", key,
    ).fetchone()
    track = rail.LineString(decode_polyline(encoded, key))
    boundary = rail.Point(30.54465919, 115.06056821)
    cutoff = track.project(boundary)
    if track.distance(boundary) > 0.002 or not 0 < cutoff < track.length:
        raise ValueError("Check Bahe junction against the Fuyang–Huanggang plan")
    points = list(substring(track, 0, cutoff).coords)
    points[0] = (stations["浠水南"]["lat"], stations["浠水南"]["lon"])
    distance = sum(rail.haversine_km(*p, *q) for p, q in pairwise(points))
    points.append(positions["黄州"])
    verified["浠水南", "黄州"] = dict(line="阜黄高速线", speed=350, is_hsr=True,
                                     km=round(distance + 7.12, 2), polyline=rail.encode_polyline(points))

    # Retire only the specific erroneous Jingyuan connections of Wubu, and
    # contracted intervals now split at verified intermediate stations.
    replaced = {
        tuple(sorted(("吴堡", other))) for other in
        ("北京东站", "北京丰台", "北京城市副中心", "北京大兴", "北京朝阳", "承德", "清徐南")
    }
    replaced.update(tuple(sorted((r[0], r[-1]))) for _, r in ROUTES
                    if len(r) > 2 and r[0] not in CORRECTED and r[-1] not in CORRECTED)
    replaced.update(pair for pair in used if NO_BOARDING.intersection(pair))
    # Old false matches at the Beijing–Shanghai main line, the freight
    # Shuo-Huang line and the Nansha Port line, plus superseded shortcuts.
    replaced.update(pair for pair in used - verified.keys() if {"黄骅新", "沧州东", "阜城南"} & set(pair))
    # The new Huangchuan South / Xinxian North sites were formerly attached
    # to the existing Beijing–Kowloon and Nanjing–Xi'an stations.
    # Only remove legacy alignments. Huangchuan South also serves the
    # Nanyang line and must keep its edge IDs on subsequent rebuilds.
    for pair in db.execute("SELECT from_id, to_id FROM edges WHERE line IN ('京九线','宁西线','漯阜线')"):
        if pair not in verified and {"阜南东", "潢川南", "新县北"}.intersection(pair):
            replaced.add(pair)
    replaced.update(db.execute(
        "SELECT from_id, to_id FROM edges WHERE line='漯阜线' AND "
        "(from_id IN ('平顶山南','舞阳北') OR to_id IN ('平顶山南','舞阳北'))"
    ))
    replaced.update(tuple(sorted(pair)) for pair in (
        ("南沙", "鹤山西"), ("佛山", "新兴南"), ("交河", "武邑"), ("泊头西", "沧州西"),
    ))
    replaced.add(("深圳", "香港西九龙"))  # East Rail does not serve West Kowloon.
    for pair in sorted(replaced & used):
        db.execute("DELETE FROM edges WHERE from_id=? AND to_id=?", pair)
        db.execute("DELETE FROM edge_geometries WHERE from_id=? AND to_id=?", pair)

    db.executemany("DELETE FROM stations WHERE id=?", [(sid,) for sid in sorted(NO_BOARDING)])
    names = dict(db.execute("SELECT id, name FROM stations"))
    for (a, b), edge in sorted(verified.items()):
        line = edge["line"]
        source = "osm_hsr" if edge["is_hsr"] else "osm_rail"
        speed = min(edge["speed"], 160) if line == "呼鄂线" else edge["speed"]
        fields = (names[a], names[b], line, edge["km"], source, speed, a, b)
        if (a, b) in used:
            db.execute(
                "UPDATE edges SET from_name=?, to_name=?, line=?, distance_km=?, source=?, "
                "max_speed_kmh=? WHERE from_id=? AND to_id=?", fields,
            )
        else:
            db.execute(
                "INSERT INTO edges (from_name, to_name, line, distance_km, source, max_speed_kmh, "
                "from_id, to_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", fields,
            )
        db.execute(
            "INSERT OR REPLACE INTO edge_geometries VALUES (?, ?, ?)", (a, b, edge["polyline"])
        )
        print(f"{names[a]} — {names[b]}  {line}  {edge['km']} km")

    after = set(db.execute("SELECT from_id, to_id FROM edges"))
    if after != set(db.execute("SELECT from_id, to_id FROM edge_geometries")):
        raise ValueError("Invalid edge/geometry correspondence")
    active = {sid for pair in after for sid in pair}
    if not (CORRECTED | {s for pair in used for s in pair}) - NO_BOARDING - {"鹤山西"} <= active:
        raise ValueError("Station became isolated")
    print(f"{len(names)} stations, {len(after)} edges, {len(names.keys() - active)} isolated")


def main():
    stations = {s["id"]: s for s in rail.load_db_stations()[0]}
    positions, verified = trace_routes(stations)
    add_surveyed_routes(stations, positions, verified)
    with sqlite3.connect(rail.DB_PATH) as db:
        apply_repairs(db, stations, positions, verified)


if __name__ == "__main__":
    main()
