#!/usr/bin/env python3
"""
从本地 china-latest.osm.pbf 提取中国真实物理铁路路网，
带道岔转向角约束收缩为客运站间真实区间网络，并输出完整体检报告与可视化 GeoJSON。

用法:
    python scripts/build_real_rail_network.py
    python scripts/build_real_rail_network.py --rebuild-cache   # 强制重新解析 PBF
"""

import argparse
import heapq
import json
import math
import os
import pickle
import sqlite3
import sys
import time
from collections import Counter, defaultdict

import numpy as np
import osmium
from shapely import Point, LineString
from shapely.strtree import STRtree

ROOT_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PBF_PATH = os.path.join(ROOT_DIR, "scripts", "osm_data", "china-latest.osm.pbf")
CACHE_PATH = os.path.join(ROOT_DIR, "scripts", "osm_data", "china_rail_cache.pkl")
DB_PATH = os.path.join(ROOT_DIR, "app", "src", "main", "assets", "databases", "rail_focus.db")
OUT_REPORT_PATH = os.path.join(ROOT_DIR, "scripts", "osm_data", "real_rail_audit.txt")
OUT_PREVIEW_GEOJSON = os.path.join(ROOT_DIR, "scripts", "osm_data", "real_rail_preview.geojson")
OUT_PREVIEW_HTML = os.path.join(ROOT_DIR, "scripts", "osm_data", "real_rail_preview.html")
OUT_CONTRACTED_PKL = os.path.join(ROOT_DIR, "scripts", "osm_data", "real_rail_contracted.pkl")

EXCLUDED_SERVICES = {"yard", "siding", "spur"}
EXCLUDED_USAGES = {"industrial", "military", "tourism", "test", "scientific"}


def haversine_km(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    r = 6371.0088
    p1 = math.radians(lat1)
    p2 = math.radians(lat2)
    dp = math.radians(lat2 - lat1)
    dl = math.radians(lon2 - lon1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.atan2(math.sqrt(a), math.sqrt(max(0.0, 1.0 - a)))


def parse_maxspeed(tags) -> int:
    raw = tags.get("maxspeed")
    if raw:
        num = ""
        for ch in raw:
            if ch.isdigit():
                num += ch
            elif num:
                break
        if num:
            v = int(num)
            if 40 <= v <= 450:
                return v
    if tags.get("highspeed") == "yes":
        return 300
    usage = tags.get("usage", "")
    if usage == "main":
        return 160
    if usage == "branch":
        return 120
    return 140


def encode_polyline(coords: list[tuple[float, float]], precision: int = 5) -> str:
    """Google Encoded Polyline (lat, lon) -> compact ASCII string."""
    factor = 10 ** precision
    out = []
    prev_lat = 0
    prev_lon = 0
    for lat, lon in coords:
        ilat = int(round(lat * factor))
        ilon = int(round(lon * factor))
        for diff in (ilat - prev_lat, ilon - prev_lon):
            v = ~(diff << 1) if diff < 0 else (diff << 1)
            while v >= 0x20:
                out.append(chr((0x20 | (v & 0x1F)) + 63))
                v >>= 5
            out.append(chr(v + 63))
        prev_lat = ilat
        prev_lon = ilon
    return "".join(out)


def simplify_coords(coords: list[tuple[float, float]], tolerance_deg: float = 0.001) -> list[tuple[float, float]]:
    if len(coords) <= 2:
        return coords
    # shapely LineString uses (x=lon, y=lat)
    ls = LineString([(lon, lat) for lat, lon in coords])
    simp = ls.simplify(tolerance_deg, preserve_topology=False)
    return [(lat, lon) for lon, lat in simp.coords]


# ---------------- Stage 1: pyosmium C++ filtered PBF extraction ----------------

def extract_osm_rail(rebuild_cache: bool = False):
    if not rebuild_cache and os.path.exists(CACHE_PATH):
        t0 = time.time()
        with open(CACHE_PATH, "rb") as f:
            data = pickle.load(f)
        print(f"[Cache] Loaded {len(data['ways'])} rail ways, {len(data['node_coords'])} nodes in {time.time()-t0:.1f}s", flush=True)
        return data

    print(f"[Pass 1/2] C++-filtered scan of ways, relations & stations in {PBF_PATH} ...", flush=True)
    t0 = time.time()
    ways = []
    needed_nodes = osmium.IdTracker()
    way_to_rel_names = defaultdict(list)
    osm_stations = []

    # C++ TagFilter skips 99.9% of non-rail objects without entering Python!
    fp1 = (
        osmium.FileProcessor(PBF_PATH)
        .with_filter(
            osmium.filter.TagFilter(
                ("railway", "rail"),
                ("railway", "station"),
                ("railway", "halt"),
                ("route", "railway"),
                ("route", "tracks"),
            )
        )
    )
    for obj in fp1:
        if obj.is_node():
            if obj.location.valid():
                tags = obj.tags
                # 排除地铁/轻轨站，避免“广州南站/福州火车站”等枢纽误校准到地铁出入口
                if tags.get("station") in ("subway", "light_rail", "monorail", "tram"):
                    continue
                if tags.get("subway") == "yes" or tags.get("light_rail") == "yes":
                    continue
                name = tags.get("name:zh") or tags.get("name") or ""
                if name and "地铁" not in name:
                    osm_stations.append((name, obj.location.lat, obj.location.lon))
        elif obj.is_way():
            tags = obj.tags
            if tags.get("railway") != "rail":
                continue
            service = tags.get("service", "")
            if service in EXCLUDED_SERVICES:
                continue
            usage = tags.get("usage", "")
            if usage in EXCLUDED_USAGES:
                continue
            if tags.get("access") in ("private", "no"):
                continue
            if len(obj.nodes) < 2:
                continue
            name = tags.get("name:zh") or tags.get("name") or ""
            hs = tags.get("highspeed") == "yes"
            # 过滤在 OSM 中误标为 railway=rail 的城市地铁线（如广州地铁22号线）
            if not hs and ("地铁" in name):
                continue
            node_ids = [n.ref for n in obj.nodes]
            for nid in node_ids:
                needed_nodes.add_node(nid)
            speed = parse_maxspeed(tags)
            ways.append((obj.id, node_ids, name, speed, hs, usage, service == "crossover"))
        elif obj.is_relation():
            tags = obj.tags
            if tags.get("type") != "route" or tags.get("route") not in ("railway", "tracks"):
                continue
            name = tags.get("name:zh") or tags.get("name") or ""
            if not name:
                continue
            for m in obj.members:
                if m.type == "w":
                    way_to_rel_names[m.ref].append(name)

    node_cnt = len(needed_nodes.node_ids())
    print(
        f"[Pass 1/2] Done in {time.time()-t0:.1f}s: {len(ways)} rail ways, "
        f"{node_cnt} unique rail nodes, {len(way_to_rel_names)} way->rel names, {len(osm_stations)} OSM stations",
        flush=True,
    )

    print(f"[Pass 2/2] C++ IdFilter extracting coordinates for {node_cnt} rail nodes ...", flush=True)
    t1 = time.time()
    node_coords = {}
    fp2 = (
        osmium.FileProcessor(PBF_PATH)
        .with_filter(osmium.filter.EntityFilter(osmium.osm.NODE))
        .with_filter(needed_nodes.id_filter())
    )
    for n in fp2:
        if n.location.valid():
            node_coords[n.id] = (n.location.lat, n.location.lon)

    print(f"[Pass 2/2] Done in {time.time()-t1:.1f}s: {len(node_coords)} rail coords extracted", flush=True)

    # Resolve best line name for each way (prefer relation name > way name)
    ways_resolved = []
    for wid, nids, wname, speed, hs, usage, is_xover in ways:
        rel_names = way_to_rel_names.get(wid)
        best_name = wname
        if rel_names:
            ranked = sorted(
                rel_names,
                key=lambda s: (
                    0 if ("高铁" in s or "高速" in s) else (1 if "城际" in s else (2 if "铁路" in s else 3)),
                    len(s),
                ),
            )
            best_name = ranked[0]
        ways_resolved.append((wid, nids, best_name, speed, hs, usage, is_xover))

    data = {
        "ways": ways_resolved,
        "node_coords": node_coords,
        "osm_stations": osm_stations,
    }
    with open(CACHE_PATH, "wb") as f:
        pickle.dump(data, f, protocol=pickle.HIGHEST_PROTOCOL)
    print(f"[Cache] Saved to {CACHE_PATH} ({os.path.getsize(CACHE_PATH)/1024/1024:.1f} MB)", flush=True)
    return data


# ---------------- Stage 2: Build physical graph & snap stations ----------------

def unit_vec(lat1: float, lon1: float, lat2: float, lon2: float) -> tuple[float, float]:
    """Local planar unit vector (dx_east, dy_north) from p1 -> p2."""
    cos_lat = math.cos(math.radians((lat1 + lat2) * 0.5))
    dx = (lon2 - lon1) * cos_lat
    dy = lat2 - lat1
    norm = math.hypot(dx, dy)
    if norm < 1e-12:
        return (0.0, 0.0)
    return (dx / norm, dy / norm)


def build_compressed_track_graph(data):
    """
    将原始 OSM 节点压缩为“拓扑节点（度 != 2 的道岔/端点）+ 轨道段（Segment）”图。
    这样能将 ~100 万个纯形状中间点压缩成 ~4-8 万条带完整折线的物理轨道段，
    让全网收缩与转向角约束搜索快 20 倍以上，同时保留 100% 真实几何与道岔转向角！
    """
    t0 = time.time()
    node_coords = data["node_coords"]
    ways = data["ways"]

    # First pass: build raw adjacency to find node degree and connected components
    raw_adj = defaultdict(list)  # nid -> list of (neighbor_nid, way_idx)
    valid_ways = []
    for wid, nids, name, speed, hs, usage, is_xover in ways:
        pts = [nid for nid in nids if nid in node_coords]
        if len(pts) < 2:
            continue
        widx = len(valid_ways)
        valid_ways.append((wid, pts, name, speed, hs, usage, is_xover))
        for i in range(len(pts) - 1):
            u, v = pts[i], pts[i + 1]
            if u == v:
                continue
            raw_adj[u].append((v, widx))
            raw_adj[v].append((u, widx))

    # Connected components on raw rail graph
    comp_id = {}
    comp_sizes = Counter()
    cid = 0
    for nid in raw_adj:
        if nid in comp_id:
            continue
        stack = [nid]
        comp_id[nid] = cid
        cnt = 0
        while stack:
            cur = stack.pop()
            cnt += 1
            for nb, _ in raw_adj[cur]:
                if nb not in comp_id:
                    comp_id[nb] = cid
                    stack.append(nb)
        comp_sizes[cid] = cnt
        cid += 1

    # Stitch micro-gaps (< 150m) between non-main sizable components and the main national component
    # (repairs minor 1-node OSM mapping disconnects like 济莱高铁 / 金台线 without ever bridging seas)
    main_comp = comp_sizes.most_common(1)[0][0]
    main_nids = [nid for nid, c in comp_id.items() if c == main_comp]
    main_tree = STRtree([Point(node_coords[nid][1], node_coords[nid][0]) for nid in main_nids])

    stitched_links = 0
    for c_check, c_size in comp_sizes.items():
        if c_check == main_comp or c_size < 50:
            continue
        # Only check endpoints (deg == 1) or all nodes of smaller component for a <150m bridge to main_comp
        comp_nodes = [nid for nid, c in comp_id.items() if c == c_check]
        best_bridge = None  # (dist_m, u_comp, v_main)
        for u in comp_nodes:
            ulat, ulon = node_coords[u]
            pt = Point(ulon, ulat)
            idxs = main_tree.query(pt.buffer(0.0018))
            for idx in idxs:
                v = main_nids[idx]
                vlat, vlon = node_coords[v]
                dm = haversine_km(ulat, ulon, vlat, vlon) * 1000.0
                if dm <= 150.0 and (best_bridge is None or dm < best_bridge[0]):
                    best_bridge = (dm, u, v)
        if best_bridge is not None:
            dm, u, v = best_bridge
            widx = len(valid_ways)
            valid_ways.append((-1 - stitched_links, [u, v], "", 120, False, "main", False))
            raw_adj[u].append((v, widx))
            raw_adj[v].append((u, widx))
            for cn in comp_nodes:
                comp_id[cn] = main_comp
            comp_sizes[main_comp] += c_size
            comp_sizes[c_check] = 0
            stitched_links += 1

    top_comps = comp_sizes.most_common(10)
    print(f"[Graph] Raw rail nodes: {len(raw_adj)}, stitched micro-gaps: {stitched_links}, top 5 comp sizes: {top_comps[:5]}", flush=True)
    return valid_ways, raw_adj, comp_id, comp_sizes


def load_db_stations():
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    stations = [dict(r) for r in conn.execute("SELECT id, name, display_name, province, city, lat, lon, is_major, tier FROM stations").fetchall()]
    old_edges = conn.execute("SELECT from_id, to_id, line, distance_km FROM edges").fetchall()
    conn.close()
    return stations, old_edges


def audit_and_snap_stations(stations, valid_ways, raw_adj, node_coords, comp_id, comp_sizes, osm_stations):
    """
    1. 按站名 + 120km 邻域把 rail_focus.db 车站坐标校准到 OSM 真实 railway=station/halt WGS-84 坐标
       （修复旧库里大量站坐标偏离真实站址 5-80km 的历史数据问题）。
    2. 将每个校准后的车站吸附到其站场范围内（450m 内同连通分量正线轨道，或 3.5km 内最近主网轨道）。
    """
    t0 = time.time()
    # Build OSM station lookup by normalized name (also include common renames)
    RENAMES = {
        "松江南": "上海松江",
        "香港西九龙": "香港西九龍",
        "阿房宫": "阿房宫",
        "保康": "保康县",
        "扶沟": "扶沟南",
        "松山湖": "松山湖北",
        "泰康": "杜尔伯特",
    }
    osm_by_name = defaultdict(list)
    for name, lat, lon in osm_stations:
        for variant in {
            name,
            name.removesuffix("站"),
            name.removesuffix("火车站"),
            name.removesuffix("高铁站"),
            name.removesuffix("高铁"),
        }:
            if variant:
                osm_by_name[variant].append((lat, lon))

    offsets_km = []
    offset_vectors = []
    calibrated_count = 0
    calibrated_coords = {}  # sid -> (lat, lon)

    for st in stations:
        sid = st["id"]
        clean = st["name"].removesuffix("站")
        lookup_names = [clean]
        if clean in RENAMES:
            lookup_names.append(RENAMES[clean])
        cands = []
        for ln in lookup_names:
            cands.extend(osm_by_name.get(ln, ()))

        best_d = 1e9
        best_pt = None
        for olat, olon in cands:
            d = haversine_km(st["lat"], st["lon"], olat, olon)
            if d < best_d:
                best_d = d
                best_pt = (olat, olon)

        # 唯一同名站放宽至 260km（修复如嘉峪关南旧库坐标偏 225km 的严重错误），多同名站限 120km
        max_match_km = 260.0 if len(cands) == 1 else 120.0
        if best_d <= max_match_km and best_pt is not None:
            offsets_km.append(best_d)
            offset_vectors.append((best_pt[0] - st["lat"], best_pt[1] - st["lon"]))
            calibrated_coords[sid] = best_pt
            calibrated_count += 1
        else:
            calibrated_coords[sid] = (st["lat"], st["lon"])

    print(f"[Calibrate] Matched {calibrated_count}/{len(stations)} stations to real OSM station coordinates", flush=True)

    # Build STRtree of all rail nodes belonging to sizable components (>= 50 nodes)
    major_comps = {c for c, sz in comp_sizes.items() if sz >= 50}
    main_comp = comp_sizes.most_common(1)[0][0]
    rail_nids = [nid for nid in raw_adj if comp_id[nid] in major_comps]
    rail_points = [Point(node_coords[nid][1], node_coords[nid][0]) for nid in rail_nids]
    tree = STRtree(rail_points)

    # Also build a dedicated main-component STRtree so mainland hubs ALWAYS prefer the national rail network
    # over nearby metro/isolated stubs (fixes 广州南, 福州, 湛江西, 成都, 台州西!)
    main_rail_nids = [nid for nid in rail_nids if comp_id[nid] == main_comp]
    main_tree = STRtree([Point(node_coords[nid][1], node_coords[nid][0]) for nid in main_rail_nids])

    station_to_rail_nodes = {}  # station_id -> set[rail_nid]
    rail_node_to_station = {}   # rail_nid -> station_id
    snap_distances_m = []
    unsnapped = []
    non_main_comp = []

    station_primary_node = {}
    for st in stations:
        sid = st["id"]
        slat, slon = calibrated_coords[sid]
        pt = Point(slon, slat)
        is_island_province = ("海南" in st["province"]) or ("台湾" in st["province"])

        # Step A: For mainland stations, check main national network within 1.5km FIRST
        chosen_comp = None
        chosen_nodes = set()
        best_d_m = 1e9
        primary_nid = None

        if not is_island_province:
            m_idxs = main_tree.query(pt.buffer(0.015))
            main_nearby = []
            for idx in m_idxs:
                nid = main_rail_nids[idx]
                nlat, nlon = node_coords[nid]
                d_m = haversine_km(slat, slon, nlat, nlon) * 1000.0
                if d_m <= 1500.0:
                    main_nearby.append((d_m, nid))
            if main_nearby:
                main_nearby.sort()
                best_d_m, primary_nid = main_nearby[0]
                chosen_comp = main_comp
                # Bind all main-network tracks within max(500m, best_d_m + 250m) of station center (covers mega-hubs!)
                bind_radius_m = max(500.0, min(best_d_m + 280.0, 1200.0))
                chosen_nodes = {nid for dm, nid in main_nearby if dm <= bind_radius_m}

        # Step B: Fallback to any sizable component (for Hainan / Taiwan / stations >1.5km from main_comp)
        if not chosen_nodes:
            nearest_idx = tree.nearest(pt)
            nid = rail_nids[nearest_idx]
            nlat, nlon = node_coords[nid]
            d_m = haversine_km(slat, slon, nlat, nlon) * 1000.0
            if d_m <= 4500.0:
                best_d_m = d_m
                primary_nid = nid
                chosen_comp = comp_id[nid]
                npt = Point(nlon, nlat)
                local_idxs = tree.query(npt.buffer(0.0045))
                chosen_nodes = {nid}
                for lidx in local_idxs:
                    lnid = rail_nids[lidx]
                    if comp_id[lnid] == chosen_comp:
                        llat, llon = node_coords[lnid]
                        if haversine_km(nlat, nlon, llat, llon) * 1000.0 <= 400.0:
                            chosen_nodes.add(lnid)

        if chosen_nodes and primary_nid is not None:
            station_to_rail_nodes[sid] = chosen_nodes
            station_primary_node[sid] = (primary_nid, best_d_m, chosen_comp)
            snap_distances_m.append(best_d_m)
            if chosen_comp != main_comp:
                non_main_comp.append((st["name"], st["province"], best_d_m, comp_sizes[chosen_comp]))
        else:
            nearest_idx = tree.nearest(pt)
            nid = rail_nids[nearest_idx]
            d_m = haversine_km(slat, slon, node_coords[nid][0], node_coords[nid][1]) * 1000.0
            unsnapped.append((st["name"], st["province"], st["city"], d_m))

    # Resolve rail_node -> single closest station using calibrated coordinates
    node_claims = defaultdict(list)
    st_by_id = {s["id"]: s for s in stations}
    for sid, nids in station_to_rail_nodes.items():
        slat, slon = calibrated_coords[sid]
        for nid in nids:
            nlat, nlon = node_coords[nid]
            d = haversine_km(slat, slon, nlat, nlon)
            node_claims[nid].append((d, sid))

    station_final_nodes = defaultdict(set)
    for nid, claims in node_claims.items():
        claims.sort()
        winner_sid = claims[0][1]
        rail_node_to_station[nid] = winner_sid
        station_final_nodes[winner_sid].add(nid)

    for sid, (primary_nid, d_m, _) in station_primary_node.items():
        if not station_final_nodes[sid]:
            unsnapped.append((st_by_id[sid]["name"], st_by_id[sid]["province"], st_by_id[sid]["city"], -1.0))

    print(f"[Snap] Snapped {len(station_final_nodes)}/{len(stations)} stations in {time.time()-t0:.1f}s (unsnapped: {len(unsnapped)}, non-main-comp: {len(non_main_comp)})", flush=True)
    return {
        "offsets_km": offsets_km,
        "offset_vectors": offset_vectors,
        "calibrated_coords": calibrated_coords,
        "calibrated_count": calibrated_count,
        "snap_distances_m": snap_distances_m,
        "unsnapped": unsnapped,
        "non_main_comp": non_main_comp,
        "station_nodes": dict(station_final_nodes),
        "node_to_station": rail_node_to_station,
        "main_comp": main_comp,
        "comp_sizes": comp_sizes,
    }


# ---------------- Stage 3: Contract physical track graph into real station edges ----------------

def build_topological_segments(valid_ways, node_coords, node_to_station):
    """
    在保留全部道岔（度 != 2）与车站节点的前提下，合并纯度=2的连续形状节点为物理轨道段，
    每条段记录：(u, v, length_km, travel_sec, maxspeed, highspeed, line_name, coords_u_to_v, start_dir_u, end_dir_v)
    """
    t0 = time.time()
    # Count node occurrences across way-edges to identify junctions (deg != 2)
    edge_count = Counter()
    raw_edges = []  # (u, v, speed, hs, name)
    seen_undirected = set()

    for _, pts, name, speed, hs, usage, is_xover in valid_ways:
        for i in range(len(pts) - 1):
            u, v = pts[i], pts[i + 1]
            if u == v:
                continue
            key = (u, v) if u < v else (v, u)
            if key in seen_undirected:
                continue
            seen_undirected.add(key)
            raw_edges.append((u, v, speed, hs, name))
            edge_count[u] += 1
            edge_count[v] += 1

    # Nodes that MUST remain vertices: junctions (deg != 2) or station nodes
    keep_nodes = {nid for nid, deg in edge_count.items() if deg != 2}
    keep_nodes.update(node_to_station.keys())

    # Build adjacency over raw_edges
    adj = defaultdict(list)  # u -> list of (edge_idx, v)
    for idx, (u, v, speed, hs, name) in enumerate(raw_edges):
        adj[u].append((idx, v))
        adj[v].append((idx, u))

    visited_edge = [False] * len(raw_edges)
    segments = []  # list of dicts
    seg_adj = defaultdict(list)  # vertex_nid -> list of (seg_idx, forward_bool)

    def add_segment(chain_nodes, speeds, hs_flags, names):
        u = chain_nodes[0]
        v = chain_nodes[-1]
        if u == v and len(chain_nodes) <= 2:
            return
        coords = [node_coords[nid] for nid in chain_nodes]
        total_km = 0.0
        total_sec = 0.0
        speed_dist_sum = 0.0
        for i in range(len(coords) - 1):
            d = haversine_km(coords[i][0], coords[i][1], coords[i + 1][0], coords[i + 1][1])
            spd = speeds[i]
            total_km += d
            # Prefer highspeed slightly over parallel conventional lines at same speed
            eff_spd = spd * (1.08 if hs_flags[i] else 1.0)
            total_sec += (d / max(eff_spd, 30.0)) * 3600.0
            speed_dist_sum += spd * d
        avg_speed = int(round(speed_dist_sum / total_km)) if total_km > 1e-6 else speeds[0]
        # Pick dominant non-empty line name
        non_empty = [n for n in names if n]
        dom_name = Counter(non_empty).most_common(1)[0][0] if non_empty else ""

        # Direction vectors leaving u (u -> next) and arriving at v (prev -> v)
        # Look ~150m along segment for stable tangent direction at switches
        def tangent_from_start(c_list):
            lat0, lon0 = c_list[0]
            for lat1, lon1 in c_list[1:]:
                if haversine_km(lat0, lon0, lat1, lon1) >= 0.08:
                    return unit_vec(lat0, lon0, lat1, lon1)
            return unit_vec(c_list[0][0], c_list[0][1], c_list[-1][0], c_list[-1][1])

        out_dir_at_u = tangent_from_start(coords)
        out_dir_at_v = tangent_from_start(coords[::-1])
        # Incoming direction arriving at v (moving u->v) is -out_dir_at_v
        in_dir_at_v = (-out_dir_at_v[0], -out_dir_at_v[1])
        in_dir_at_u = (-out_dir_at_u[0], -out_dir_at_u[1])

        sidx = len(segments)
        segments.append({
            "u": u,
            "v": v,
            "km": total_km,
            "sec": total_sec,
            "speed": avg_speed,
            "hs": any(hs_flags),
            "name": dom_name,
            "coords": coords,
            "out_u": out_dir_at_u,
            "in_v": in_dir_at_v,
            "out_v": out_dir_at_v,
            "in_u": in_dir_at_u,
        })
        seg_adj[u].append((sidx, True))
        seg_adj[v].append((sidx, False))

    for start in keep_nodes:
        for eidx, nb in adj[start]:
            if visited_edge[eidx]:
                continue
            visited_edge[eidx] = True
            _, _, spd0, hs0, nm0 = raw_edges[eidx]
            chain = [start, nb]
            speeds = [spd0]
            hs_flags = [hs0]
            names = [nm0]
            cur = nb
            prev = start
            while cur not in keep_nodes:
                next_step = None
                for neidx, nnb in adj[cur]:
                    if not visited_edge[neidx]:
                        next_step = (neidx, nnb)
                        break
                if next_step is None:
                    break
                neidx, nnb = next_step
                visited_edge[neidx] = True
                _, _, spd, hs, nm = raw_edges[neidx]
                chain.append(nnb)
                speeds.append(spd)
                hs_flags.append(hs)
                names.append(nm)
                prev, cur = cur, nnb
            add_segment(chain, speeds, hs_flags, names)

    print(f"[Topo] Compressed {len(raw_edges)} raw track edges into {len(segments)} topological segments across {len(seg_adj)} vertices in {time.time()-t0:.1f}s")
    return segments, seg_adj


def contract_to_station_edges(stations, calibrated_coords, station_nodes, node_to_station, segments, seg_adj):
    """
    从每个客运站出发，在物理轨道段图上做带“禁止锐角折返（dot < -0.25）”约束的 Dijkstra：
    - 遇到道岔/联络线：只要转角合法就继续前进；
    - 首次抵达其他客运站 T 时记录真实区间边 (S, T) 并停止该分支扩展。
    """
    t0 = time.time()
    MAX_INTERVAL_KM = 750.0
    # cos(105 deg) ≈ -0.2588 -> allow deflection up to ~105 deg (smooth curves + switches), block sharp U-turns (130-180 deg)
    MIN_TURN_DOT = -0.20

    best_station_edges = {}  # (sid_a, sid_b) with sid_a < sid_b -> edge dict
    station_ids = sorted(station_nodes.keys())

    for idx_s, src_sid in enumerate(station_ids):
        src_nids = station_nodes[src_sid]
        if not src_nids:
            continue

        # State: (cost_sec, dist_km, vertex_nid, prev_seg_idx, prev_fwd)
        # prev_seg_idx = -1 means starting at station (can depart in any direction!)
        pq = []
        # best_cost[(vertex_nid, incoming_seg_idx)] = cost_sec
        best_state_cost = {}
        parent = {}  # (vertex_nid, incoming_seg_idx) -> (prev_vertex, prev_in_seg, seg_idx, fwd)
        reached_targets = {}  # target_sid -> (cost_sec, dist_km, state_key)

        for nid in src_nids:
            if nid not in seg_adj:
                continue
            for sidx, fwd in seg_adj[nid]:
                seg = segments[sidx]
                nxt = seg["v"] if fwd else seg["u"]
                # Skip internal movement inside the same station
                nxt_st = node_to_station.get(nxt)
                if nxt_st == src_sid:
                    continue
                c = seg["sec"]
                d = seg["km"]
                if d > MAX_INTERVAL_KM:
                    continue
                st_key = (nxt, sidx)
                if c < best_state_cost.get(st_key, 1e18):
                    best_state_cost[st_key] = c
                    parent[st_key] = (nid, -1, sidx, fwd)
                    heapq.heappush(pq, (c, d, nxt, sidx, fwd))

        while pq:
            cost, dist_km, cur_nid, in_sidx, in_fwd = heapq.heappop(pq)
            st_key = (cur_nid, in_sidx)
            if cost > best_state_cost.get(st_key, 1e18) + 1e-6:
                continue

            cur_st = node_to_station.get(cur_nid)
            if cur_st is not None and cur_st != src_sid:
                # Reached an adjacent passenger station -> record best path & do NOT pass through it
                prev_best = reached_targets.get(cur_st)
                if prev_best is None or cost < prev_best[0]:
                    reached_targets[cur_st] = (cost, dist_km, st_key)
                continue

            # Expand through switch / junction node with turn-angle constraint
            in_seg = segments[in_sidx]
            in_dir = in_seg["in_v"] if in_fwd else in_seg["in_u"]

            for next_sidx, next_fwd in seg_adj.get(cur_nid, ()):
                if next_sidx == in_sidx:
                    continue
                nseg = segments[next_sidx]
                out_dir = nseg["out_u"] if next_fwd else nseg["out_v"]
                dot = in_dir[0] * out_dir[0] + in_dir[1] * out_dir[1]
                if dot < MIN_TURN_DOT:
                    # Sharp switchback / U-turn disallowed outside a station!
                    continue

                nxt = nseg["v"] if next_fwd else nseg["u"]
                if node_to_station.get(nxt) == src_sid:
                    continue
                ndist = dist_km + nseg["km"]
                if ndist > MAX_INTERVAL_KM:
                    continue
                ncost = cost + nseg["sec"]
                nkey = (nxt, next_sidx)
                if ncost < best_state_cost.get(nkey, 1e18):
                    best_state_cost[nkey] = ncost
                    parent[nkey] = (cur_nid, in_sidx, next_sidx, next_fwd)
                    heapq.heappush(pq, (ncost, ndist, nxt, next_sidx, next_fwd))

        # Reconstruct polylines for reached adjacent stations
        for dst_sid, (cost, dist_km, end_key) in reached_targets.items():
            # Prune pathological long detour loops between close stations (e.g. dead-end parallel track or freight detour)
            slat, slon = calibrated_coords[src_sid]
            dlat, dlon = calibrated_coords[dst_sid]
            straight_km = haversine_km(slat, slon, dlat, dlon)
            if dist_km > max(straight_km * 2.2, straight_km + 25.0):
                continue
            if dist_km > 150.0 and dist_km > straight_km * 1.75:
                continue

            pair_key = (src_sid, dst_sid) if src_sid < dst_sid else (dst_sid, src_sid)
            existing = best_station_edges.get(pair_key)
            if existing is not None and existing["sec"] <= cost:
                continue

            # Backtrack segments
            seg_chain = []
            k = end_key
            while k in parent:
                prev_v, prev_in_s, sidx, fwd = parent[k]
                seg_chain.append((sidx, fwd))
                if prev_in_s == -1:
                    break
                k = (prev_v, prev_in_s)
            seg_chain.reverse()

            # Stitch coordinates & metadata
            full_coords = []
            speed_dist_sum = 0.0
            hs_dist_sum = 0.0
            name_weights = Counter()
            for sidx, fwd in seg_chain:
                seg = segments[sidx]
                c_list = seg["coords"] if fwd else seg["coords"][::-1]
                if not full_coords:
                    full_coords.extend(c_list)
                else:
                    full_coords.extend(c_list[1:])
                speed_dist_sum += seg["speed"] * seg["km"]
                if seg["hs"]:
                    hs_dist_sum += seg["km"]
                if seg["name"]:
                    name_weights[seg["name"]] += seg["km"]

            # Normalize orientation to match pair_key (sid_a -> sid_b)
            if src_sid > dst_sid:
                full_coords.reverse()

            # Anchor polyline exact endpoints to calibrated station coordinates so adjacent edges join seamlessly at station pins
            a_coord = calibrated_coords[pair_key[0]]
            b_coord = calibrated_coords[pair_key[1]]
            if haversine_km(a_coord[0], a_coord[1], full_coords[0][0], full_coords[0][1]) > 0.015:
                full_coords.insert(0, a_coord)
            else:
                full_coords[0] = a_coord
            if haversine_km(b_coord[0], b_coord[1], full_coords[-1][0], full_coords[-1][1]) > 0.015:
                full_coords.append(b_coord)
            else:
                full_coords[-1] = b_coord

            avg_speed = int(round(speed_dist_sum / dist_km)) if dist_km > 1e-6 else 160
            is_hsr = hs_dist_sum >= dist_km * 0.5
            # Normalize effective operating speed for RailFocus duration model
            if is_hsr:
                eff_max_speed = max(200, min(350, avg_speed))
            else:
                eff_max_speed = max(100, min(200, avg_speed))
            dom_name = name_weights.most_common(1)[0][0] if name_weights else ""
            simp = simplify_coords(full_coords, tolerance_deg=0.001)
            encoded = encode_polyline(simp, precision=5)

            best_station_edges[pair_key] = {
                "from_id": pair_key[0],
                "to_id": pair_key[1],
                "km": round(dist_km, 2),
                "sec": cost,
                "speed": eff_max_speed,
                "is_hsr": is_hsr,
                "line": dom_name,
                "points_raw": len(full_coords),
                "points_simp": len(simp),
                "polyline": encoded,
                "coords": simp,
            }

        if (idx_s + 1) % 300 == 0 or (idx_s + 1) == len(station_ids):
            print(f"[Contract] {idx_s+1}/{len(station_ids)} stations processed -> {len(best_station_edges)} unique real edges ({time.time()-t0:.1f}s)")

    return best_station_edges


def run_sample_route_check(st_by_id, edges_dict):
    """Test real shortest paths between famous Chinese cities on the contracted real rail graph."""
    name_to_id = {}
    for sid, s in st_by_id.items():
        name_to_id[s["name"]] = sid

    adj = defaultdict(list)
    for (u, v), e in edges_dict.items():
        adj[u].append((v, e))
        adj[v].append((u, e))

    def shortest(name_a, name_b):
        sa = name_to_id.get(name_a)
        sb = name_to_id.get(name_b)
        if not sa or not sb:
            return f"{name_a}->{name_b}: station not found"
        pq = [(0.0, sa)]
        dist = {sa: 0.0}
        prev = {}
        while pq:
            c, u = heapq.heappop(pq)
            if u == sb:
                break
            if c > dist.get(u, 1e18):
                continue
            for v, e in adj[u]:
                nc = c + e["sec"]
                if nc < dist.get(v, 1e18):
                    dist[v] = nc
                    prev[v] = (u, e)
                    heapq.heappush(pq, (nc, v))
        if sb not in dist:
            return f"{name_a} -> {name_b}: UNREACHABLE"
        path = []
        total_km = 0.0
        cur = sb
        while cur != sa:
            pu, pe = prev[cur]
            total_km += pe["km"]
            path.append(st_by_id[cur]["name"])
            cur = pu
        path.append(st_by_id[sa]["name"])
        path.reverse()
        mins = int(round(dist[sb] / 60.0))
        stops_str = " -> ".join(path[:6]) + (f" ... ({len(path)} stations) ... -> {path[-1]}" if len(path) > 6 else "")
        return f"{name_a} -> {name_b}: {total_km:.1f} km, ~{mins} min (raw track time), {len(path)} stops | {stops_str}"

    pairs = [
        ("北京南", "上海虹桥"),
        ("南京南", "上海虹桥"),
        ("南京南", "杭州东"),
        ("宁波", "上海虹桥"),
        ("广州南", "武汉"),
        ("西安北", "成都东"),
        ("沈阳北", "哈尔滨西"),
        ("长沙南", "昆明南"),
        ("海口东", "三亚"),
    ]
    return [shortest(a, b) for a, b in pairs]


def export_preview(st_by_id, edges_dict):
    features = []
    for (u, v), e in edges_dict.items():
        su, sv = st_by_id[u], st_by_id[v]
        features.append({
            "type": "Feature",
            "properties": {
                "from": su["name"],
                "to": sv["name"],
                "line": e["line"],
                "km": e["km"],
                "speed": e["speed"],
                "hsr": 1 if e["is_hsr"] else 0,
            },
            "geometry": {
                "type": "LineString",
                "coordinates": [[round(lon, 5), round(lat, 5)] for lat, lon in e["coords"]],
            },
        })
    geojson = {"type": "FeatureCollection", "features": features}
    with open(OUT_PREVIEW_GEOJSON, "w", encoding="utf-8") as f:
        json.dump(geojson, f, ensure_ascii=False)

    html = """<!doctype html>
<html>
<head>
  <meta charset="utf-8" />
  <title>RailFocus Real OSM Railway Network Preview</title>
  <link href="maplibre-gl.css" rel="stylesheet" />
  <script src="maplibre-gl.js"></script>
  <style>
    body { margin: 0; font-family: system-ui, sans-serif; }
    #map { position: absolute; inset: 0; }
    #info { position: fixed; top: 12px; left: 12px; background: rgba(255,255,255,0.92); padding: 10px 14px; border-radius: 12px; box-shadow: 0 2px 10px rgba(0,0,0,0.15); font-size: 13px; max-width: 340px; }
  </style>
</head>
<body>
  <div id="map"></div>
  <div id="info"><b>RailFocus 真实铁路网预览</b><br/>绿线=高铁/动车，灰褐线=普铁。点击任意轨道查看区间信息。</div>
  <script>
    const map = new maplibregl.Map({
      container: 'map',
      style: { version: 8, sources: {}, layers: [{ id: 'bg', type: 'background', paint: { 'background-color': '#F3EEE4' } }] },
      center: [114.3, 32.0],
      zoom: 4.5
    });
    map.on('load', async () => {
      const resp = await fetch('real_rail_preview.geojson');
      const data = await resp.json();
      map.addSource('rail', { type: 'geojson', data });
      map.addLayer({
        id: 'rail-conv', type: 'line', source: 'rail', filter: ['==', ['get', 'hsr'], 0],
        paint: { 'line-color': '#7C6F5F', 'line-width': ['interpolate', ['linear'], ['zoom'], 4, 1.0, 9, 2.5] }
      });
      map.addLayer({
        id: 'rail-hsr', type: 'line', source: 'rail', filter: ['==', ['get', 'hsr'], 1],
        paint: { 'line-color': '#2E7D32', 'line-width': ['interpolate', ['linear'], ['zoom'], 4, 1.6, 9, 3.6] }
      });
      ['rail-hsr', 'rail-conv'].forEach(layer => {
        map.on('click', layer, (e) => {
          const p = e.features[0].properties;
          document.getElementById('info').innerHTML =
            `<b>${p.from} ↔ ${p.to}</b><br/>线路: ${p.line || '(未标注)'}<br/>真实里程: ${p.km} km · 设计时速: ${p.speed} km/h`;
        });
      });
    });
  </script>
</body>
</html>"""
    with open(OUT_PREVIEW_HTML, "w", encoding="utf-8") as f:
        f.write(html)


def export_to_rail_db(stations, calibrated_coords, edges_dict):
    """
    将校准后的车站坐标、真实物理区间 edges（含 max_speed_kmh）与独立折线表 edge_geometries
    原子写入 app/src/main/assets/databases/rail_focus.db，严格匹配 Room Entity schema。
    """
    tmp_path = DB_PATH + ".new.tmp"
    if os.path.exists(tmp_path):
        os.remove(tmp_path)

    conn = sqlite3.connect(tmp_path)
    c = conn.cursor()

    # 1. stations 表：与 StationEntity 严格一致（保留全部 1552 站 ID，更新校准坐标）
    c.execute("""
        CREATE TABLE "stations" (
            id TEXT NOT NULL,
            name TEXT NOT NULL,
            display_name TEXT,
            province TEXT,
            city TEXT,
            lat REAL,
            lon REAL,
            is_major INTEGER DEFAULT 0,
            tier INTEGER DEFAULT 3,
            PRIMARY KEY(id)
        )
    """)
    c.execute("CREATE INDEX idx_stations_name ON stations (name)")
    c.execute("CREATE INDEX idx_stations_province ON stations (province)")

    # 2. edges 表：与 EdgeEntity 严格一致（新增 max_speed_kmh INTEGER NOT NULL DEFAULT 300）
    c.execute("""
        CREATE TABLE "edges" (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            from_id TEXT NOT NULL,
            from_name TEXT,
            to_id TEXT NOT NULL,
            to_name TEXT,
            line TEXT,
            distance_km REAL,
            source TEXT,
            max_speed_kmh INTEGER NOT NULL DEFAULT 300
        )
    """)
    c.execute("CREATE INDEX idx_edges_from_id ON edges (from_id)")
    c.execute("CREATE INDEX idx_edges_to_id ON edges (to_id)")
    c.execute("CREATE INDEX idx_edges_from_to ON edges (from_id, to_id)")

    # 3. edge_geometries 表：与 EdgeGeometryEntity 严格一致（独立存放真实铁路折线）
    c.execute("""
        CREATE TABLE "edge_geometries" (
            from_id TEXT NOT NULL,
            to_id TEXT NOT NULL,
            polyline TEXT NOT NULL,
            PRIMARY KEY(from_id, to_id)
        )
    """)

    st_by_id = {s["id"]: s for s in stations}
    station_rows = []
    for s in stations:
        lat, lon = calibrated_coords.get(s["id"], (s["lat"], s["lon"]))
        station_rows.append((
            s["id"],
            s["name"],
            s["display_name"],
            s["province"],
            s["city"],
            round(float(lat), 6),
            round(float(lon), 6),
            s["is_major"],
            s["tier"],
        ))
    c.executemany(
        "INSERT INTO stations (id, name, display_name, province, city, lat, lon, is_major, tier) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        station_rows,
    )

    edge_rows = []
    geom_rows = []
    for (u, v) in sorted(edges_dict.keys()):
        e = edges_dict[(u, v)]
        su, sv = st_by_id[u], st_by_id[v]
        src_tag = "osm_hsr" if e["is_hsr"] else "osm_rail"
        edge_rows.append((
            u,
            su["name"],
            v,
            sv["name"],
            e["line"],
            float(e["km"]),
            src_tag,
            int(e["speed"]),
        ))
        geom_rows.append((u, v, e["polyline"]))

    c.executemany(
        "INSERT INTO edges (from_id, from_name, to_id, to_name, line, distance_km, source, max_speed_kmh) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        edge_rows,
    )
    c.executemany(
        "INSERT INTO edge_geometries (from_id, to_id, polyline) VALUES (?, ?, ?)",
        geom_rows,
    )

    conn.commit()
    c.execute("VACUUM")
    c.execute("PRAGMA user_version = 0")
    conn.commit()

    # Schema & counts sanity check
    st_cnt = c.execute("SELECT COUNT(*) FROM stations").fetchone()[0]
    ed_cnt = c.execute("SELECT COUNT(*) FROM edges").fetchone()[0]
    gm_cnt = c.execute("SELECT COUNT(*) FROM edge_geometries").fetchone()[0]
    conn.close()

    assert st_cnt == len(stations), f"stations count mismatch: {st_cnt} != {len(stations)}"
    assert ed_cnt == len(edges_dict), f"edges count mismatch: {ed_cnt} != {len(edges_dict)}"
    assert gm_cnt == len(edges_dict), f"edge_geometries count mismatch: {gm_cnt} != {len(edges_dict)}"

    os.replace(tmp_path, DB_PATH)
    size_kb = os.path.getsize(DB_PATH) / 1024.0
    print(f"[ExportDB] Wrote {DB_PATH} ({size_kb:.1f} KB): {st_cnt} stations, {ed_cnt} real edges, {gm_cnt} polylines", flush=True)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--rebuild-cache", action="store_true")
    parser.add_argument("--export-db", action="store_true", help="Write real network into app/src/main/assets/databases/rail_focus.db")
    args = parser.parse_args()

    t_all = time.time()
    data = extract_osm_rail(rebuild_cache=args.rebuild_cache)
    stations, old_edges = load_db_stations()
    st_by_id = {s["id"]: s for s in stations}

    valid_ways, raw_adj, comp_id, comp_sizes = build_compressed_track_graph(data)
    snap_info = audit_and_snap_stations(
        stations, valid_ways, raw_adj, data["node_coords"], comp_id, comp_sizes, data["osm_stations"]
    )
    segments, seg_adj = build_topological_segments(valid_ways, data["node_coords"], snap_info["node_to_station"])
    edges_dict = contract_to_station_edges(
        stations, snap_info["calibrated_coords"], snap_info["station_nodes"], snap_info["node_to_station"], segments, seg_adj
    )

    # Connectivity on contracted station graph
    st_adj = defaultdict(set)
    for (u, v) in edges_dict:
        st_adj[u].add(v)
        st_adj[v].add(u)
    visited = set()
    st_comps = []
    for sid in st_by_id:
        if sid in visited:
            continue
        q = [sid]
        visited.add(sid)
        c = []
        while q:
            cur = q.pop()
            c.append(cur)
            for nb in st_adj[cur]:
                if nb not in visited:
                    visited.add(nb)
                    q.append(nb)
        st_comps.append(c)
    st_comps.sort(key=len, reverse=True)

    # Polyline size stats
    poly_bytes = sum(len(e["polyline"]) for e in edges_dict.values())
    hsr_count = sum(1 for e in edges_dict.values() if e["is_hsr"])
    named_count = sum(1 for e in edges_dict.values() if e["line"])
    avg_pts = sum(e["points_simp"] for e in edges_dict.values()) / max(len(edges_dict), 1)

    # Curvature check (track km / straight km)
    curvatures = []
    high_curv = []
    for (u, v), e in edges_dict.items():
        su, sv = st_by_id[u], st_by_id[v]
        ulat, ulon = snap_info["calibrated_coords"][u]
        vlat, vlon = snap_info["calibrated_coords"][v]
        straight = haversine_km(ulat, ulon, vlat, vlon)
        if straight >= 2.0:
            ratio = e["km"] / straight
            curvatures.append(ratio)
            if ratio > 1.8:
                high_curv.append((ratio, su["name"], sv["name"], e["km"], straight, e["line"]))
    high_curv.sort(reverse=True)

    # Offset summary
    offs = sorted(snap_info["offsets_km"])
    snap_ds = sorted(snap_info["snap_distances_m"])
    sample_routes = run_sample_route_check(st_by_id, edges_dict)

    lines = []
    lines.append("=== RailFocus 真实 OSM 铁路路网体检报告 ===")
    lines.append(f"总耗时: {time.time()-t_all:.1f}s")
    lines.append(f"旧库统计: {len(stations)} 站, {len(old_edges)} 条边 (含大量 city_transfer/regional_link)")
    lines.append(f"新真实路网: {len(edges_dict)} 条无向真实物理区间边 (高铁/动车边: {hsr_count}, 带线名: {named_count})")
    lines.append(f"抽稀后折线总大小: {poly_bytes/1024:.1f} KB (平均 {avg_pts:.1f} 点/边, 压缩进 APK 约 {poly_bytes/1024*0.45:.0f} KB)")
    lines.append("")
    lines.append("--- 1. 车站坐标与 OSM 轨道吸附体检 ---")
    if offs:
        med_off = offs[len(offs)//2] * 1000
        p90_off = offs[int(len(offs)*0.9)] * 1000
        mean_dlat = np.mean([v[0] for v in snap_info["offset_vectors"]])
        mean_dlon = np.mean([v[1] for v in snap_info["offset_vectors"]])
        lines.append(f"与 OSM 同名车站比对 ({len(offs)} 站): 中位偏差 {med_off:.0f}m, P90 {p90_off:.0f}m (平均 dLat={mean_dlat:+.5f}, dLon={mean_dlon:+.5f})")
    if snap_ds:
        lines.append(f"到最近铁轨距离 ({len(snap_ds)} 站): 中位 {snap_ds[len(snap_ds)//2]:.0f}m, P90 {snap_ds[int(len(snap_ds)*0.9)]:.0f}m, P99 {snap_ds[int(len(snap_ds)*0.99)]:.0f}m")
    lines.append(f"未吸附站数 (>3.5km 无铁轨或坐标冲突): {len(snap_info['unsnapped'])}")
    for item in snap_info["unsnapped"][:20]:
        lines.append(f"  - 未吸附: {item}")
    lines.append("")
    lines.append("--- 2. 真实客运网连通性 ---")
    lines.append(f"连通分量 Top 10 站数: {[len(c) for c in st_comps[:10]]}")
    isolated = [st_by_id[c[0]]["name"] + f"({st_by_id[c[0]]['province']})" for c in st_comps if len(c) == 1]
    small_islands = [
        ([st_by_id[x]["name"] for x in c[:5]], len(c))
        for c in st_comps[1:10] if len(c) > 1
    ]
    lines.append(f"次级连通岛 (如海南环岛等): {small_islands}")
    lines.append(f"孤立站总数 (度=0): {len(isolated)} | 前 25 个: {isolated[:25]}")
    lines.append("")
    lines.append("--- 3. 区间曲折系数检查 (track_km / straight_km) ---")
    if curvatures:
        curvatures.sort()
        lines.append(f"中位曲折系数: {curvatures[len(curvatures)//2]:.2f}, P90: {curvatures[int(len(curvatures)*0.9)]:.2f}, >1.8 偏绕边数: {len(high_curv)}")
        for r, a, b, km, st_km, ln in high_curv[:15]:
            lines.append(f"  - {a} <-> {b}: 轨距 {km:.1f}km / 直线 {st_km:.1f}km (x{r:.2f}) [{ln}]")
    lines.append("")
    lines.append("--- 4. 代表性干线实测寻路 ---")
    for r in sample_routes:
        lines.append(f"  * {r}")

    report = "\n".join(lines)
    print("\n" + report)
    with open(OUT_REPORT_PATH, "w", encoding="utf-8") as f:
        f.write(report)

    with open(OUT_CONTRACTED_PKL, "wb") as f:
        pickle.dump(edges_dict, f, protocol=pickle.HIGHEST_PROTOCOL)
    export_preview(st_by_id, edges_dict)
    if args.export_db:
        export_to_rail_db(stations, snap_info["calibrated_coords"], edges_dict)
    print(f"\n[Done] Report: {OUT_REPORT_PATH}")
    print(f"[Done] Preview GeoJSON: {OUT_PREVIEW_GEOJSON} ({os.path.getsize(OUT_PREVIEW_GEOJSON)/1024/1024:.2f} MB)")
    print(f"[Done] Preview HTML: {OUT_PREVIEW_HTML}")


if __name__ == "__main__":
    main()
