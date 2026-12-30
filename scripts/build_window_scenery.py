#!/usr/bin/env python3
"""Generate the offline carriage scenery from the same inputs as build_real_rail_network.py.

Run python scripts/build_window_scenery.py after replacing the railway network.
Requires numpy, osmium, shapely >= 2 and scripts/osm_data/china-latest.osm.pbf
(© OpenStreetMap contributors, ODbL, https://www.openstreetmap.org/copyright).
Reads app/src/main/assets/databases/rail_focus.db without changing it.

UTF-8 TSV: from_id, to_id, runs such as C12F100S7 in the stored polyline direction.
Each count measures equal fractions of the edge, sampled at roughly 250 m intervals.
C city, F fields, W waterways, M mountains, S sea, D desert, T long rail tunnel.
"""

import math
import sqlite3
import time
from collections import Counter
from itertools import pairwise
from pathlib import Path

import numpy as np
import osmium
import shapely


ROOT = Path(__file__).resolve().parents[1]
PBF = ROOT / "scripts/osm_data/china-latest.osm.pbf"
ASSETS = ROOT / "app/src/main/assets"
DB = ASSETS / "databases/rail_focus.db"
SAMPLE_KM = 0.25


def city_radius(tags):
    # The extract also uses place=city for small county seats. Limit their skyline.
    population = tags.get("population", "").replace(",", "").replace(" ", "")
    if population.isdecimal():
        return min(17, max(2, math.sqrt(int(population)) / 150))
    return {"yes": 15, "4": 12, "5": 7}.get(tags.get("capital"), 3)


def read_landmarks():
    # Two streaming passes avoid indexing the coordinates of every node in China.
    nodes = osmium.IdTracker()
    tunnels, coast, water, cities, radii = [], [], [], [], []
    features = osmium.FileProcessor(str(PBF), osmium.osm.NODE | osmium.osm.WAY).with_filter(
        osmium.filter.TagFilter(
            ("tunnel", "yes"), ("natural", "coastline"), ("place", "city"),
            ("waterway", "river"), ("waterway", "canal"), ("water", "lake"), ("water", "reservoir"),
        )
    )
    print("OSM snapshot:", features.header.get("timestamp"), flush=True)
    for obj in features:
        if obj.is_node():
            if obj.tags.get("place") == "city" and obj.location.valid():
                cities.append(shapely.Point(obj.location.lon, obj.location.lat))
                radii.append(city_radius(obj.tags))
            continue
        if obj.tags.get("natural") == "coastline":
            target = coast
        elif obj.tags.get("tunnel") == "yes" and (
            obj.tags.get("railway") == "rail" or obj.tags.get("construction") == "rail"
            or obj.tags.get("construction:railway") == "rail"
        ):
            target = tunnels
        elif obj.tags.get("name") and (
            obj.tags.get("waterway") in ("river", "canal") or obj.tags.get("water") in ("lake", "reservoir")
        ):
            target = water
        else:
            continue
        ids = [n.ref for n in obj.nodes]
        target.append(ids)
        for node_id in ids:
            nodes.add_node(node_id)

    locations = {
        n.id: (n.location.lon, n.location.lat)
        for n in osmium.FileProcessor(str(PBF), osmium.osm.NODE).with_filter(nodes.id_filter())
        if n.location.valid()
    }

    def lines(ways):
        return shapely.STRtree([
            shapely.LineString([locations[i] for i in way])
            for way in ways if len(way) >= 2 and all(i in locations for i in way)
        ])

    print(f"{len(tunnels)} rail tunnels, {len(coast)} coastlines, {len(water)} waterways, {len(cities)} cities", flush=True)
    if not tunnels or not coast or not water or not cities:
        raise ValueError("Missing required OSM features, use the full China extract")
    return lines(tunnels), lines(coast), lines(water), shapely.STRtree(cities), np.array(radii)


def decode_polyline(encoded):
    """Google Encoded Polyline (precision 5), as stored in edge_geometries."""
    value = shift = 0
    deltas = []
    for char in encoded:
        chunk = ord(char) - 63
        value |= (chunk & 31) << shift
        if chunk < 32:
            deltas.append((value >> 1) ^ -(value & 1))
            value = shift = 0
        else:
            shift += 5
    return np.cumsum(np.array(deltas).reshape(-1, 2), axis=0) / 1e5


def sample_edge(encoded):
    # Match TrackPolyline's cumulative haversine lengths, including tight bends.
    lat, lon = decode_polyline(encoded).T
    phi = np.radians(lat)
    h = (np.sin(np.diff(phi) / 2) ** 2
         + np.cos(phi[1:]) * np.cos(phi[:-1]) * np.sin(np.radians(np.diff(lon)) / 2) ** 2)
    km = np.concatenate(([0.0], np.cumsum(12742.0176 * np.arcsin(np.sqrt(h)))))
    count = max(1, round(km[-1] / SAMPLE_KM))
    midpoints = (np.arange(count) + 0.5) * (km[-1] / count)
    return np.interp(midpoints, km, lat), np.interp(midpoints, km, lon)


def nearby(points, index, radius_km):
    # Coarse search in degrees, then apply a local longitude scale to each match.
    samples, matches = index.query(points, predicate="dwithin", distance=np.max(radius_km) / 65)
    result = np.zeros(len(points), dtype=bool)
    if len(samples):
        links = shapely.shortest_line(points[samples], index.geometries[matches])
        coords = shapely.get_coordinates(links).reshape(-1, 2, 2)
        dx, dy = (coords[:, 1] - coords[:, 0]).T
        distances = 111.2 * np.hypot(dx * np.cos(np.radians(coords[:, 0, 1])), dy)
        limits = radius_km[matches] if isinstance(radius_km, np.ndarray) else radius_km
        result[samples[distances <= limits]] = True
    return result


def regions(lat, lon, tunnel):
    # Broad visual regions, not a land-cover or elevation survey. Tunnel clusters
    # add relief along mountain corridors outside the main upland regions.
    def box(south, north, west, east):
        return (lat >= south) & (lat <= north) & (lon >= west) & (lon <= east)

    scene = np.full(len(lat), "F")
    hills = (box(21, 35, 75, 111.5) | box(26, 29.5, 111.5, 120.5)
             | box(24, 30, 115.5, 122) | box(35, 40, 109, 113.5)
             | box(35, 37, 90, 103) | box(40.5, 44, 116, 121))
    scene[hills] = "M"
    scene[box(30.1, 31.6, 103.6, 105.1) | box(34, 34.9, 107, 110)] = "F"
    # Water-rich plains get a wider shoreline search below.
    scene[box(29.8, 33.2, 118.1, 122.5) | box(29.1, 31.4, 111.5, 118.1)
          | box(28.3, 29.8, 115.6, 116.9) | box(28.4, 29.8, 112, 113.4)] = "W"
    scene[box(37, 47, 75, 104) | box(36.5, 41, 104, 107)] = "D"
    # Keep lowland waterways around underground approaches to Shanghai, Hangzhou, etc.
    tunnel_count = np.convolve(np.pad(tunnel, 24), np.ones(49), mode="valid")
    scene[(tunnel_count >= 8) & (scene != "W")] = "M"
    return scene


def runs(values):
    changes = np.flatnonzero(values[1:] != values[:-1]) + 1
    return pairwise([0, *changes.tolist(), len(values)])


def refine_waterways(scene, points, water):
    # Only split open plains. Keep cities, uplands, coasts and tunnel limits intact.
    shore = np.zeros(len(scene), dtype=bool)
    for region, radius_km in (("F", 0.45), ("W", 1.0)):
        mask = scene == region
        if mask.any():
            shore[mask] = nearby(points[mask], water, radius_km)

    # Ignore a brief crossing, and avoid cutting back to fields for a tiny gap.
    scene[scene == "W"] = "F"
    for start, end in runs(shore):
        if shore[start] and end - start >= 8:
            scene[start:end] = "W"
    for start, end in runs(scene):
        if scene[start] != "F" or end - start >= 8:
            continue
        if (start > 0 and scene[start - 1] == "W") or (end < len(scene) and scene[end] == "W"):
            scene[start:end] = "W"


def encode_edge(encoded, tunnels, coast, water, cities, radii):
    lat, lon = sample_edge(encoded)
    points = shapely.points(lon, lat)
    # The database simplifies polylines with a tolerance of 0.001 degrees.
    tunnel = nearby(points, tunnels, 0.12)
    scene = regions(lat, lon, tunnel)
    scene[nearby(points, cities, radii)] = "C"
    scene[nearby(points, coast, 4)] = "S"
    # Require roughly 1.5 continuous kilometres along a mapped rail tunnel.
    for start, end in runs(tunnel):
        if tunnel[start] and end - start >= 6:
            scene[start:end] = "T"
    # Suppress brief boundary grazes without lengthening a portal. Only bridge
    # gaps of at most 500 m between two separately confirmed long tunnels.
    for start, end in runs(scene):
        if start == 0 or end == len(scene) or end - start >= 8 or scene[start] == "T":
            continue
        left, right = scene[start - 1], scene[end]
        if left == right == "T" and end - start > 2:
            continue
        scene[start:end] = right if left == "T" else left
    refine_waterways(scene, points, water)
    return "".join(f"{scene[a]}{b - a}" for a, b in runs(scene)), Counter(scene.tolist())


def main():
    start = time.monotonic()
    landmarks = read_landmarks()
    counts, rows = Counter(), []
    with sqlite3.connect(DB.as_uri() + "?mode=ro", uri=True) as db:
        edges = db.execute("SELECT from_id, to_id, polyline FROM edge_geometries ORDER BY from_id, to_id")
        for origin, destination, polyline in edges:
            scenery, samples = encode_edge(polyline, *landmarks)
            rows.append(f"{origin}\t{destination}\t{scenery}\n")
            counts.update(samples)
    output = ASSETS / "window_scenery.tsv"
    output.write_text("".join(rows), encoding="utf-8", newline="\n")
    print(f"{len(rows)} edges, {output.stat().st_size} bytes in {time.monotonic() - start:.1f}s")
    print("Samples:", dict(counts))


if __name__ == "__main__":
    main()
