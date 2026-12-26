"""Apply the reviewed China 4.0 station and topology corrections.

Input is the repaired China network (see docs/RAIL_LINK_SOURCES.md).
Default is a dry run. With --apply the station, edge and geometry updates
share one transaction. Generate window_scenery.tsv after changes.
"""

import argparse
import sqlite3
from itertools import pairwise
from pathlib import Path

import numpy as np

from check_edges import decode_polyline
from connect_future_rail import gap, km, load_tracks, station_approach, trace, track_graph, write_edge
import build_real_rail_network as rail


# Historical IDs stay stable. Old names are not search aliases.
# ID: (current name, province, city, OSM station node)
PINS = {
    "蓟县": ("蓟州", "天津", "蓟州", 1799763620),
    "定远东": ("定远东", "安徽", "滁州", 11332232841),
    "太湖西": ("太湖西", "江苏", "无锡", 12844440925),
    "伯官": ("伯官", "辽宁", "沈阳", 11768457613),
    "长白山西": ("长白山西", "吉林", "白山", 2381431791),
    "柳河": ("柳河", "吉林", "通化", 2614607868),
    "三源浦": ("三源浦", "吉林", "通化", 2327447495),
    "通化": ("通化", "吉林", "通化", 10554222161),
    "梅河口": ("梅河口", "吉林", "通化", 2327447492),
    "抚顺": ("抚顺", "辽宁", "抚顺", 9174531414),
    "新宾": ("新宾", "辽宁", "抚顺", 10554222144),
    "白山东": ("白山东", "吉林", "白山", 10556364298),
    "江源东": ("江源东", "吉林", "白山", 10556364302),
    "普湾": ("金普", "辽宁", "大连", 2832751253),
    "乐都南": ("海东", "青海", "海东", 2987101482),
    "民和东": ("民和南", "青海", "海东", 2987084180),
    "阿房宫": ("西安西", "陕西", "西安", 5762027860),
    "桑植": ("桑植", "湖南", "张家界", 7213715508),
    "眉山东": ("眉山东", "四川", "眉山", 11808935056),
}

# Centre of the proposed station area, not a surveyed platform position.
NINGXUAN = {
    "禄口机场": ("江苏", "南京", 31.742, 118.850),
    "溧水西": ("江苏", "南京", 31.616, 118.905),
    "高淳": ("江苏", "南京", 31.350, 118.995),
    "宣州": ("安徽", "宣城", 31.220, 118.970),
}

CITIES = {
    "长春": "公主岭南 德惠西", "延边": "威虎岭北", "德阳": "广汉北",
    "六安": "舒城东", "黄山": "歙县北", "济宁": "泗水南", "运城": "闻喜西",
    "太原": "阳曲西", "武汉": "山坡东", "鄂州": "葛店南", "怀化": "麻阳西",
    "安顺": "关岭 平坝南", "哈尔滨": "兴隆镇西", "深圳": "沙井西 福海西",
    "惠州": "沥林北 陈江南", "中山": "南头", "清远": "清远", "潮州": "潮汕",
    "百色": "田东北", "宜春": "高安", "上饶": "弋阳 玉山南",
    "鹤壁": "滑浚", "常州": "瓦屋山站", "南宁": "五象 大塘 五合", "钦州": "小董西",
    "厦门": "前场", "漳州": "角美", "汕尾": "鲘门", "揭阳": "葵潭", "江门": "双水镇",
    "郑州": "南阳寨 黄河景区", "青岛": "夏格庄", "烟台": "牟平", "吉林": "双吉",
    "大庆": "杜尔伯特", "庆阳": "曲子 甜水堡", "吴忠": "惠安堡", "株洲": "醴陵东",
}


def drop_edges(db, pairs):
    keys = [tuple(sorted(key)) for key in pairs]
    for table in ("edge_geometries", "edges"):
        db.executemany(f"DELETE FROM {table} WHERE from_id=? AND to_id=?", keys)


def remove_stops(db, ids):
    pairs = [(a, b) for a, b in db.execute("SELECT from_id,to_id FROM edges") if a in ids or b in ids]
    drop_edges(db, pairs)
    db.executemany("DELETE FROM stations WHERE id=?", [(sid,) for sid in sorted(ids)])


def positions(db):
    return {sid: (lat, lon) for sid, lat, lon in db.execute("SELECT id,lat,lon FROM stations")}


def station(db, sid, name, province, city, lat, lon):
    db.execute(
        "INSERT INTO stations VALUES (?,?,?,?,?,?,?,0,4) ON CONFLICT(id) DO UPDATE SET "
        "name=excluded.name,display_name=excluded.display_name,province=excluded.province,"
        "city=excluded.city,lat=excluded.lat,lon=excluded.lon",
        (sid, name, name + "站", province, city, round(lat, 6), round(lon, 6)),
    )


def put(db, names, a, b, line, speed, points):
    # A reviewed line correction should not allocate a new Room edge ID.
    db.execute("UPDATE edges SET line=? WHERE from_id=? AND to_id=? AND line IS NOT ?",
               (line, *sorted((a, b)), line))
    write_edge(db, names, a, b, line, speed, points)


def split_hefei_nanjing(db, names, pins):
    # The built Pukounan passenger platforms are on the Hefei–Nanjing line.
    # Preserve the existing alignment, avoiding a bypass after inserting a stop.
    pair = ("全椒", "南京南")
    row = db.execute(
        "SELECT polyline,line,max_speed_kmh FROM edges JOIN edge_geometries USING(from_id,to_id) "
        "WHERE from_id=? AND to_id=?", pair,
    ).fetchone()
    if row is None:
        return
    points = decode_polyline(row[0], pair)
    pin = pins["江浦"]
    coords = dict(enumerate(points))
    graph = track_graph([list(coords)], coords)
    offset, approaches = station_approach(pin, graph, coords)
    if offset > 0.05 or row[1] != "沪蓉线":
        raise ValueError(f"Check Pukounan approach: {offset:.3f} km")
    i = min(node for node, item in approaches.items() if item[0] == offset)
    drop_edges(db, [pair])
    put(db, names, "全椒", "江浦", row[1], row[2], [pins["全椒"], *points[1:i+1], pin])
    put(db, names, "江浦", "南京南", row[1], row[2], [pin, *points[i+1:-1], pins["南京南"]])


def ningxuan(db, names, pins):
    # Follow the published survey corridor (see RailDataSet/cn/README.md).
    # Use intermediate bearings at each station so curves do not kink there.
    route = [
        "南京", (32.079, 118.855), (32.037, 118.901), (31.951, 118.927),
        (31.880, 118.963), (31.851, 118.956), (31.790, 118.888), "禄口机场",
        (31.691, 118.855), "溧水西", (31.571, 118.952), (31.471, 119.002),
        (31.388, 118.995), "高淳", (31.294, 118.984), "宣州",
        (31.144, 118.936), (31.103, 118.850), (30.972, 118.748), "宣城",
    ]
    points = [np.array(pins[p] if isinstance(p, str) else p) for p in route]
    points = [2 * points[0] - points[1], *points, 2 * points[-1] - points[-2]]
    start, section = route[0], [pins[route[0]]]
    lengths = {}
    for i, end in enumerate(route[1:]):
        section.extend(gap(points[i:i+2], points[i+2:i+4]))
        section.append(tuple(points[i+2]))
        if isinstance(end, str):
            put(db, names, start, end, "宁宣高速线", 350, section)
            lengths[tuple(sorted((start, end)))] = sum(km(a, b) for a, b in pairwise(section))
            start, section = end, [pins[end]]
    total = sum(lengths.values())
    if not 155 < total < 185:
        raise ValueError(f"Check Nanjing–Xuancheng corridor: {total:.1f} km")
    for key, length in lengths.items():
        db.execute("UPDATE edges SET distance_km=? WHERE from_id=? AND to_id=?",
                   (round(171.2 * length / total, 2), *key))

# Only mapped OSM railways. A station near another line does not imply a link.
LINES = (
    (198494, "京哈线", 160, "燕郊 蓟县 唐山北站"),
    (19142045, "合新高速线", 350, "合肥西 定远东 明光西"),
    (19821461, "盐宜高速线", 250, "惠山 太湖西"),
    (19821461, "盐宜高速线", 350, "太湖西 宜兴"),
    (15484624, "蓉昆高速铁路", 350, "三岔湖 天府机场"),
    (11543742, "邕北线", 200, "小董西 钦州东"),
    (11846938, "济郑高速线", 350, "郑州东 新乡南"),
    (3066901, "京哈高速线", 350, "德惠西 扶余北 双城北 哈尔滨西"),
    (11631593, "沈大高速线", 350, "大连北 普湾 瓦房店西"),
    (18295893, "沈佳高速线", 350, "沈阳北 伯官 抚顺 新宾 通化 白山东 江源东 长白山西 长白山"),
    (2971376, "四梅线", 100, "东丰 梅河口"),
    (1919089, "梅集线", 80, "梅河口 柳河 三源浦 通化"),
    (1043244, "兰新客专线", 250, "兰州西 民和东 乐都南 海东西"),
    (1925853, "西成客专线", 250, "西安北 阿房宫 鄠邑"),
    (2052885, "杭深铁路", 250, "乐清东 雁荡山"),
    (2052885, "杭深铁路", 250, "平阳 瑞安"),
    (11847121, "郑渝高速线", 350, "兴山 神农架"),
    (356778, "京沪高铁", 350, "定远 滁州"),
    (7754722, "成贵客运专线", 250, "青神 眉山东 彭山北"),
    (12098424, "郑太客专线", 250, "武乡 榆社西 太谷东"),
    (15326434, "渝厦高速线", 200, "龙山北 桑植 张家界西"),
    (8397433, "怀衡线", 200, "西渡 衡阳东"),
    (6651966, "徐兰高速线", 350, "郑州东 开封北"),
    (12265072, "京广高速线", 350, "郑州东 许昌东"),
)

# Explicit list, never a blanket DELETE of stations with no edges.
UNVERIFIED = set("深井 凤滩 梧州蒙山 都兰 香日德 夏日哈 镜泊湖 遵化西 宽城南 布曲 甘南 清徐南".split())
# No approved station site and alignment yet. Keep the proposals and their
# evidence in the project notes instead of shipping unrelated map pins.
PROPOSALS = {"红碱淖", "魏县", "成安", "涉县南", "辛泰"}
NO_BOARDING = set("江口 水沙坪 马皇 松木 阳原 化稍营 获鹿所 长风街所 邯郸南 港区北".split())
DUPLICATES = set("绅坊 鳌江 巴东北 潢川西 郑州南 万安 成都天府站 自贡东".split())


def rejoin(db, names, a, via, b, line, speed):
    # Remove a non-passenger point only along the documented through line.
    # Do not expand a junction to a clique of neighbouring stations.
    if via not in names:
        return
    points = []
    for x, y in ((a, via), (via, b)):
        pair = tuple(sorted((x, y)))
        row = db.execute("SELECT polyline,line FROM edge_geometries JOIN edges USING(from_id,to_id) "
                         "WHERE from_id=? AND to_id=?", pair).fetchone()
        if row is None or row[1] != line:
            raise ValueError(f"Missing {line} {x} – {y}")
        leg = decode_polyline(row[0], pair)
        if x > y:
            leg.reverse()
        points += leg[1:] if points else leg
    put(db, names, a, b, line, speed, points)


def rebuild(db, members, ways, coords):
    names = dict(db.execute("SELECT id,name FROM stations"))
    rejoin(db, names, "邯郸", "邯郸南", "磁县", "京广线", 160)
    remove_stops(db, UNVERIFIED | PROPOSALS | NO_BOARDING | DUPLICATES)
    # Unbind legacy automatic matches on the wrong railway before relocating
    # pins. Never drag a track endpoint across a city to reach a new site.
    misplaced = set(PINS) | {"双城北", "榆社西"}
    reviewed = {tuple(sorted(pair)) for _, _, _, path in LINES for pair in pairwise(path.split())}
    drop_edges(db, [(a, b) for a, b in db.execute("SELECT from_id,to_id FROM edges")
                    if (a in misplaced or b in misplaced) and (a, b) not in reviewed])
    drop_edges(db, [("沈阳北", "长白山"), ("西安北", "鄠邑"), ("兰州西", "乐都南"),
                    ("南曹", "郑州东"), ("合肥西", "明光西")])
    for sid, (name, province, city, node) in PINS.items():
        station(db, sid, name, province, city, *coords[node])
    # OSM platform footprints, ways 1488712226 and 1473442500.
    station(db, "双城北", "双城北", "黑龙江", "哈尔滨", 45.424220, 126.265084)
    station(db, "榆社西", "榆社西", "山西", "晋中", 37.114802, 112.788690)
    for sid, info in NINGXUAN.items():
        station(db, sid, sid, *info)
    db.execute("UPDATE stations SET name='保康县' WHERE id='保康'")
    db.execute("UPDATE stations SET province='河南',city='濮阳' WHERE id='台前东'")
    for city, ids in CITIES.items():
        db.executemany("UPDATE stations SET city=? WHERE id=?", [(city, sid) for sid in ids.split()])
    db.execute("UPDATE stations SET name=substr(name,1,length(name)-1) WHERE name LIKE '%站'")
    db.execute("UPDATE stations SET display_name=name||'站' WHERE display_name IS NOT name||'站'")
    db.execute("UPDATE edges SET from_name=(SELECT name FROM stations WHERE id=from_id),"
               "to_name=(SELECT name FROM stations WHERE id=to_id)")
    pins = positions(db)
    names = dict(db.execute("SELECT id,name FROM stations"))
    split_hefei_nanjing(db, names, pins)
    ningxuan(db, names, pins)
    for rid, line, speed, path in LINES:
        ids = members[rid] + ([1099858582] if rid == 19821461 else [])
        graph = track_graph((ways[w] for w in ids if w in ways), coords)
        stops = {}
        for sid in path.split():
            offset, stops[sid] = station_approach(pins[sid], graph, coords)
            # OSM line relations stop at the approach to these large yards.
            limit = {"合肥西": 0.68, "西安北": 1.45, "沈阳北": 0.70, "衡阳东": 0.75}.get(sid, 0.35)
            if offset > limit:
                raise ValueError(f"{sid} is {offset:.3f} km off {line}")
        for a, b in pairwise(stops):
            put(db, names, a, b, line, speed, trace(graph, coords, pins[a], pins[b], stops[a], stops[b]))
    # Track contraction excludes the approach inside each station. Never
    # charge less than the distance along the displayed centreline.
    for a, b, length, encoded in db.execute(
        "SELECT from_id,to_id,distance_km,polyline FROM edges JOIN edge_geometries USING(from_id,to_id)"
    ).fetchall():
        points = decode_polyline(encoded, (a, b))
        measured = round(sum(km(x, y) for x, y in pairwise(points)), 2)
        if length < measured:
            db.execute("UPDATE edges SET distance_km=? WHERE from_id=? AND to_id=?", (measured, a, b))
    active = {sid for edge in db.execute("SELECT from_id,to_id FROM edges") for sid in edge}
    if active != set(names):
        raise ValueError(f"Station/track mismatch: {sorted(active ^ set(names))}")
    print(f"{len(names)} stations, {db.execute('SELECT count(*) FROM edges').fetchone()[0]} edges")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="Save the verified network")
    args = parser.parse_args()
    routes = [(line, speed, path, (rid,), (1099858582,) if rid == 19821461 else ()) for rid, line, speed, path in LINES]
    tracks = load_tracks(routes, PINS)
    uri = Path(rail.DB_PATH).as_uri()
    if args.apply:
        db = sqlite3.connect(uri + "?mode=rw", uri=True)
    else:
        db = sqlite3.connect(":memory:")
        with sqlite3.connect(uri + "?mode=ro", uri=True) as src:
            src.backup(db)
    with db:
        rebuild(db, *tracks)


if __name__ == "__main__":
    main()
