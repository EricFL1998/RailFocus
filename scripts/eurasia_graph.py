"""Contract actual OSM railway geometry into Rail Focus station pairs.

Each mode gets a separate physical graph. Nearest-point queries match stations
to platforms, never one track to another. Turns are restricted at switches.
"""

from collections import Counter
from dataclasses import dataclass
import heapq
import math
import re
import unicodedata

import numpy as np
from scipy.sparse import csr_matrix
from scipy.spatial import cKDTree
import shapely as sh

if __package__:
    from .check_edges import distance_km
    from .eurasia_extract import MODES
    from .rail_polyline import encode_polyline
else:
    from check_edges import distance_km
    from eurasia_extract import MODES
    from rail_polyline import encode_polyline


SCALE = np.array([0.62, 1.0])
METRES = 111195.08
FREIGHT = re.compile(
    r"грузов(?:ая|ой)|сортировочн|товарн(?:ая|ый)|güterbahnhof|rangierbahnhof|"
    r"freight (?:yard|terminal)|marshalling yard|gare de triage|stazione merci|towarow[ay]", re.I)


@dataclass
class Edge:
    a: int
    b: int
    line: str
    mode: str
    km: float
    polyline: str
    # Signed OSM way IDs follow the from_id -> to_id traversal. Negative
    # means the reverse of the original vertex order. Lengths are in metres.
    sections: tuple
    lead_m: float


def normalized(text):
    return "".join(c for c in unicodedata.normalize("NFKC", text).casefold() if c.isalnum())


def group_name(s):
    if s.country == "FR" and s.mode == "rail":
        return normalized(re.sub(r"^gare de ", "", s.name, flags=re.I))
    return normalized(s.name)


def deduplicate(stops):
    """Merge duplicate platform pins only for matching names, modes and countries."""
    owner = np.arange(len(stops), dtype=np.int32)
    xy = np.array([(s.lon, s.lat) for s in stops]) * SCALE
    tree = cKDTree(xy)
    names = [group_name(s) for s in stops]
    order = sorted(range(len(stops)), key=lambda i: (not stops[i].rail_ref, stops[i].kind != "railway_station",
                                                     stops[i].sid.startswith("EU-A"), stops[i].sid))
    for i in order:
        a = stops[i]
        if not a.mode or owner[i] != i or not names[i]:
            continue
        limit = 0.13 if a.mode == "tram" else 0.25
        stretch = max(1, SCALE[0] / max(0.01, math.cos(math.radians(abs(a.lat) + 0.003))))
        for j in tree.query_ball_point(xy[i], limit * stretch / 111):
            b = stops[j]
            if (i != j and owner[j] == j and a.mode == b.mode and a.country == b.country
                    and names[i] == names[j] and distance_km((a.lat, a.lon), (b.lat, b.lon)) <= limit):
                b.merged = a.sid
                owner[j] = i
    return owner


def match_stations(tracks, stops):
    """Return (station, way, offset along way) arrays for all matching platforms."""
    if not stops or not len(tracks.osm):
        return np.empty(0, int), np.empty(0, int), np.empty(0, float)
    lines = sh.linestrings(tracks.xy * SCALE,
                           indices=np.repeat(np.arange(len(tracks.osm), dtype=np.int32), tracks.counts))
    tree = sh.STRtree(lines)
    xy = np.array([(s.lon, s.lat) for s in stops])
    tram = np.array([s.kind == "tram_stop" for s in stops])
    station = np.array([s.kind == "railway_station" for s in stops])
    mainline = np.array([s.rail_ref for s in stops])
    eligible = np.array([bool(s.name and s.country and s.country != "ZZ" and not FREIGHT.search(s.name))
                         for s in stops])
    modes = np.unique(tracks.mode, return_inverse=True)[1]
    is_tram = tracks.mode == b"tram"
    light = tracks.mode == b"light_rail"
    subway = tracks.mode == b"subway"
    claims = []
    for first in range(0, len(stops), 2500):
        batch = xy[first:first+2500]
        queries = sh.points(batch * SCALE)
        # In the far north one degree of longitude spans much less than at
        # mid-latitudes. Do not prune a legitimate station before measuring it.
        cosine = np.maximum(0.01, np.cos(np.radians(batch[:, 1])))
        radius = np.maximum(0.003, SCALE[0] * 220 / (METRES * cosine))
        i, j = tree.query(queries, predicate="dwithin", distance=radius)
        idx = i + first
        keep = eligible[idx] & np.where(tram[idx], is_tram[j] | light[j], ~is_tram[j])
        # A metro tunnel may be closer than any of the mainline platforms
        # above it (Hannover Hbf). A missing mainline is not a metro stop.
        keep &= ~(mainline[idx] & subway[j])
        idx, j = idx[keep], j[keep]
        if not len(j):
            continue
        foot = sh.line_locate_point(lines[j], queries[idx-first])
        projected = sh.get_coordinates(sh.line_interpolate_point(lines[j], foot)) / SCALE
        delta = (xy[idx] - projected) * METRES
        metres = np.hypot(delta[:, 0] * np.cos(np.radians(xy[idx, 1])), delta[:, 1])
        score = metres + 12 * (mainline[idx] & light[j])
        order = np.lexsort((j, score, idx))
        best = order[np.r_[True, np.diff(idx[order]) != 0]]
        nearest = np.zeros(len(queries), dtype=np.int64)
        nearest[idx[best]-first] = best
        nearest = nearest[idx-first]
        within = metres <= np.where(tram[idx], 40, np.where(station[idx], 220, 95))
        band = np.where(tram[idx], 12, np.where(station[idx], 45, 20))
        valid = within & (modes[j] == modes[j[nearest]]) & (metres <= metres[nearest] + band)
        for k in best:
            stop = stops[idx[k]]
            stop.offset = float(metres[k])
            if valid[k]:
                stop.mode = tracks.mode[j[k]].decode()
        claims.append((idx[valid], j[valid], foot[valid]))
    owner = deduplicate(stops)
    if not claims:
        return np.empty(0, int), np.empty(0, int), np.empty(0, float)
    si, wi, along = (np.concatenate(col) for col in zip(*claims))
    return owner[si], wi, along


def projected_positions(xy, starts):
    delta = np.diff(xy, axis=0)
    values = np.hypot(delta[:, 0] * SCALE[0], delta[:, 1])
    # A separating step makes each way a disjoint interval for searchsorted.
    values[starts[1:] - 1] = 1.0
    return np.r_[0.0, np.cumsum(values)]


def segments(xy, counts, station, way, along, stops):
    """Insert projected pins; split only at existing shared vertices or station cuts."""
    starts = np.cumsum(counts, dtype=np.int64) - counts
    positions = projected_positions(xy, starts)
    cuts = np.minimum(positions[starts[way]] + along, positions[starts[way] + counts[way] - 1])
    order = np.lexsort((station, cuts))
    station, cuts = station[order], cuts[order]
    pos = np.searchsorted(positions, cuts)
    left = np.maximum(0, pos - 1)
    span = positions[pos] - positions[left]
    fraction = (cuts - positions[left]) / np.where(span > 0, span, 1)
    projected = xy[left] + (xy[pos] - xy[left]) * fraction[:, None]
    # Pin coincident cuts to a single owner, preferring the closer station.
    packed = np.round(projected * 1e7).astype(np.int64)
    keys = (packed[:, 0] << 32) | (packed[:, 1] & 0xffffffff)
    coords = np.asarray([(s.lon, s.lat) for s in stops])
    offset = np.linalg.norm((coords[station] - projected) * SCALE, axis=1)
    rank = np.lexsort((station, offset, keys))
    keep = rank[np.r_[True, np.diff(keys[rank]) != 0]]
    keep.sort()
    station, pos, projected = station[keep], pos[keep], projected[keep]
    # Insert including cuts exactly at the start of a way. Repeated coordinates
    # share the same vertex ID, so zero-length arcs will be omitted below.
    insert = pos + np.arange(len(pos))
    points = np.empty((len(xy) + len(pos), 2))
    original = np.ones(len(points), bool)
    original[insert] = False
    points[original] = xy
    points[insert] = projected
    starts += np.searchsorted(pos, starts, side="left")
    packed = np.rint(points * 1e7).astype(np.int64)
    key = (packed[:, 0] << 32) | (packed[:, 1] & 0xffffffff)
    del packed
    _, node, freq = np.unique(key, return_inverse=True, return_counts=True)
    node = node.astype(np.int32)
    split = freq[node] > 1
    split[insert] = True
    split[starts] = True
    split[starts - 1] = True
    # Reserve [0, len(stops)) for station IDs in every graph.
    renumber = np.arange(len(freq), dtype=np.int32) + len(stops)
    renumber[node[insert]] = station
    where = np.flatnonzero(split)
    which_way = np.searchsorted(starts, where, side="right") - 1
    nodes = renumber[node[where]]
    active = (np.diff(which_way) == 0) & (np.diff(nodes) != 0)
    return (points, where[:-1][active], where[1:][active], nodes[:-1][active],
            nodes[1:][active], which_way[:-1][active])


def approaches(points, first, last, u, v, size):
    """Build a directed line graph, treating a station as a source and a barrier.

    An arc is a traversal of one physical segment. Opposite directions differ
    by len(u). A switch permits forward continuations, not a reversal from one
    arm to the adjacent arm of a Y. No junction is inferred from a crossing.
    """
    n = len(u)
    tail = np.concatenate((u, v))
    begin = np.concatenate((first, last))
    step = np.repeat([1, -1], n)
    vec = points[begin + step] - points[begin]
    vec[:, 0] *= np.cos(np.radians(points[begin, 1]))
    unit = vec / np.maximum(1e-12, np.linalg.norm(vec, axis=1))[:, None]
    order = np.argsort(tail, kind="stable").astype(np.int32)
    degree = np.bincount(tail)
    roots = tail < size
    degree[:size] = 0
    count = degree[tail]
    # All pairs of incident arcs at a vertex, generated in contiguous arrays.
    base = np.cumsum(np.bincount(tail)) - np.bincount(tail)
    starts = np.cumsum(count) - count
    a = np.repeat(np.arange(2*n, dtype=np.int32), count)
    b = order[np.arange(len(a)) - starts[a] + base[tail[a]]]
    dot = (unit[a, 0] * unit[b, 0] + unit[a, 1] * unit[b, 1])
    valid = (a != b) & (dot <= np.where(count[a] == 2, 0.15, -0.48))
    # Each station is a virtual source. No transition crosses a station.
    src = np.r_[(a[valid] + n) % (2*n), 2*n + tail[roots]]
    dst = np.r_[b[valid], np.flatnonzero(roots)]
    delta = np.diff(points, axis=0)
    delta[:, 0] *= np.cos(np.radians((points[1:, 1] + points[:-1, 1]) * 0.5))
    lengths = np.r_[0.0, np.cumsum(np.hypot(delta[:, 0], delta[:, 1]))] * METRES
    km = (lengths[last] - lengths[first]) / 1000
    graph = csr_matrix((km[dst % n], (src, dst)), shape=(2*n+size, 2*n+size))
    return graph, km


def physical_pairs(graph, u, v, size):
    """Trace every reachable next station, stopping each branch at its first pin.

    Multiple approach tracks may merge before a second fork. Searching from
    each station independently preserves all four possible pairs in that case.
    A station is a barrier, so most searches visit only a few dozen arcs.
    """
    n = len(u)
    offsets = graph.indptr.tolist()
    destinations = graph.indices.tolist()
    weights = graph.data.tolist()
    end = np.concatenate((v, u)).tolist()
    for a in range(size):
        source = 2*n + a
        if offsets[source] == offsets[source+1]:
            continue
        best = {source: 0.0}
        previous = {}
        queue = [(0.0, source)]
        found = set()
        while queue:
            distance, arc = heapq.heappop(queue)
            if distance > best[arc]:
                continue
            if arc != source and end[arc] < size:
                b = end[arc]
                if b <= a or b in found:
                    continue
                path = []
                while arc != source:
                    path.append(arc)
                    arc = previous[arc]
                if len({end[k] for k in path}) != len(path):
                    continue  # discard turnarounds that revisit a switch
                found.add(b)
                yield (a, b), path[::-1]
                continue
            for i in range(offsets[arc], offsets[arc+1]):
                step = destinations[i]
                cost = distance + weights[i]
                if cost < best.get(step, math.inf):
                    best[step] = cost
                    previous[step] = arc
                    heapq.heappush(queue, (cost, step))


def prefer_mapped_tracks(graph, u, v, size, km, tagged, names, points, first, last, stations, changes):
    """Choose an actual connected parallel path for an otherwise unlabelled pair.

    The second search changes only its cost, never the length, geometry or
    tagged speed of any arc. Record each selection so it can be audited.
    """
    n = len(km)
    paths = dict(physical_pairs(graph, u, v, size))
    graph.data *= np.where(tagged[graph.indices % n], 1.0, 1.03)
    for pair, path in physical_pairs(graph, u, v, size):
        original = paths.get(pair)
        if original is None or path == original:
            continue
        i, j = np.array(original) % n, np.array(path) % n
        old, new = km[i].sum(), km[j].sum()
        if (tagged[i].any() or new <= 0 or km[j][tagged[j]].sum() < 0.5 * new
                or new > min(old * 1.03, old + 0.125)):
            continue
        # Do not switch to a differently named mainline running in parallel.
        old_labels, new_labels = set(names[i]) - {b""}, set(names[j]) - {b""}
        if old_labels and not old_labels.intersection(new_labels):
            continue
        a, b = (stations[k] for k in pair)
        scale = METRES * np.array([math.cos(math.radians((a.lat + b.lat) / 2)), 1])
        def path_shape(arcs):
            return sh.LineString(np.concatenate([
                points[first[k%n]:last[k%n]+1][::1 if k < n else -1] for k in arcs]) * scale)
        gap = sh.hausdorff_distance(path_shape(original), path_shape(path))
        if gap > 40:
            continue
        paths[pair] = path
        changes.append((a.sid, b.sid, a.country, b.country, a.mode, round(float(old), 4),
                        round(float(new), 4), round(float(gap), 1)))
    return paths.items()


def contract(tracks, stops, claims, mode, tagged_ways=None, changes=None):
    station, way, along = claims
    mask = tracks.mode == mode.encode()
    match = mask[way]
    if not match.any():
        return
    local_way = np.cumsum(mask, dtype=np.int32)[way[match]] - 1
    xy = tracks.xy[np.repeat(mask, tracks.counts)]
    points, first, last, u, v, which_way = segments(
        xy, tracks.counts[mask], station[match], local_way, along[match], stops)
    del xy
    n = len(u)
    if n == 0:
        return
    names = tracks.name[mask]
    ways = tracks.osm[mask]
    graph, km = approaches(points, first, last, u, v, len(stops))
    if tagged_ways is not None and changes is not None:
        tagged = np.fromiter((int(way) in tagged_ways for way in ways), dtype=bool)[which_way]
        routes = prefer_mapped_tracks(graph, u, v, len(stops), km, tagged, names[which_way],
                                      points, first, last, stops, changes)
    else:
        routes = physical_pairs(graph, u, v, len(stops))
    for (a, b), path in routes:
        labels = Counter()
        parts = []
        sections = []
        for k in path:
            j = k % n
            part = points[first[j]:last[j]+1]
            if k >= n:
                part = part[::-1]
            parts.append(part[1:] if parts else part)
            way_id = int(ways[which_way[j]]) * (-1 if k >= n else 1)
            length = float(km[j]) * 1000
            if sections and sections[-1][0] == way_id:
                length += sections.pop()[1]
            sections.append((way_id, length))
            label = names[which_way[j]]
            if label:
                labels[label] += km[j]
        geom = np.concatenate(parts)
        # Avoid rounding a densely sampled curve into a staircase of one-metre
        # steps. Simplify below encoding resolution only after routing. Length
        # remains that of the full-precision source plus the platform links.
        if len(geom) > 2:
            geom = sh.get_coordinates(sh.simplify(sh.LineString(geom), 0.3 / METRES,
                                                  preserve_topology=False))
        start, end = stops[a], stops[b]
        # Keep the physical platform cuts. Only the short in-station portion
        # connects a platform to the representative point used for all lines.
        coords = [(start.lat, start.lon), *geom[:, ::-1].tolist(), (end.lat, end.lon)]
        lead = distance_km(coords[0], coords[1])
        distance = sum(km[k % n] for k in path) + lead + distance_km(coords[-2], coords[-1])
        if distance < 0.005:
            continue
        label = max(labels, key=labels.get).decode("utf-8", "replace").strip() if labels else ""
        yield Edge(a, b, label or mode, mode, round(float(distance), 3), encode_polyline(coords),
                   tuple(sections), lead * 1000)


def contract_network(tracks, stops, tagged_ways=None, changes=None):
    claims = match_stations(tracks, stops)
    print(f"{len(claims[0])} platform matches", flush=True)
    edges = []
    for mode in MODES:
        start = len(edges)
        edges.extend(contract(tracks, stops, claims, mode, tagged_ways, changes))
        print(f"{mode}: {len(edges) - start} edges", flush=True)
    return edges
