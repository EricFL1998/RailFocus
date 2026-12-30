"""Match nominal line limits to untagged OSM railways on the pinned snapshot.

© SNCF Réseau, Vitesse maximale nominale sur ligne (ODbL).
© European Union Agency for Railways, ERA Knowledge Graph 10.0 (CC BY 4.0).
Adapted by filtering the records and matching their geometry to OSM ways.
The values are nominal maxima, independent of trains or temporary restrictions.
"""

import gzip
import hashlib
import json
from pathlib import Path
import tempfile
import zipfile

import numpy as np
import requests
import shapely as shp


CACHE = Path(__file__).resolve().parent / "osm_data/eur/south_limits"
SNCF = {
    "source": "SNCF Réseau, Vitesse maximale nominale sur ligne",
    "license": "ODbL 1.0",
    "license_url": "https://opendatacommons.org/licenses/odbl/1-0/",
    "field": "v_max (km/h), nominal line-section maximum",
    "url": "https://ressources.data.sncf.com/explore/dataset/vitesse-maximale-nominale-sur-ligne/",
    "download": "https://ressources.data.sncf.com/api/explore/v2.1/catalog/datasets/"
                "vitesse-maximale-nominale-sur-ligne/exports/geojson",
    "sha256": "b16d339e1e39f801aadaeda68cb15d2ffecfba30f6b513a3f47e29b335936c0b",
}
ERA = {
    "source": "European Union Agency for Railways, ERA Knowledge Graph v10.0, 2026-08-19",
    "license": "CC BY 4.0",
    "license_url": "https://creativecommons.org/licenses/by/4.0/",
    "field": "era:maximumPermittedSpeed (km/h), directly georeferenced tracks",
    "url": "https://doi.org/10.5281/zenodo.22018826",
    "download": "https://zenodo.org/api/records/22018826/files/ERA-KG.zip/content",
    "md5": "b5aaff421e38d0b3b2860224f6ffb430",
    "subset_sha256": "b6b3ae117f4b8b189bca4926f3a29757098f9c3c7164d539ea6077428a264784",
}


def _extract_era(lines):
    """Project the pinned N-Quads export onto directly georeferenced tracks."""
    speeds, geometries, wkt = {}, {}, {}
    for line in lines:
        if not (b"maximumPermittedSpeed>" in line or b"hasGeometry>" in line or b"asWKT>" in line):
            continue
        subject, predicate, obj = line.split(b" ", 2)
        if predicate == b"<http://data.europa.eu/949/maximumPermittedSpeed>":
            speeds.setdefault(subject, set()).add(obj.split(b'"')[1])
        elif predicate == b"<http://www.opengis.net/ont/geosparql#hasGeometry>" and b"track" in subject.lower():
            geometries.setdefault(subject, set()).add(obj.split(b" ", 1)[0])
        elif predicate == b"<http://www.opengis.net/ont/geosparql#asWKT>":
            if obj.startswith((b'"LINESTRING', b'"MULTILINESTRING', b'"GEOMETRYCOLLECTION')) and obj.count(b",") >= 2:
                wkt[subject] = obj.split(b'"', 2)[1]
    result = []
    for track in sorted(speeds.keys() & geometries.keys()):
        if len(speeds[track]) != 1 or len(geometries[track]) != 1:
            continue
        speed = next(iter(speeds[track]))
        shape = wkt.get(next(iter(geometries[track])))
        # Exclude straight chords between station centroids.
        if shape and 0 < float(speed) <= 380:
            result.append(b"\t".join((track, speed, shape)) + b"\n")
    return b"".join(result)


def _era(offline):
    path = CACHE / "era-v10.tsv.gz"
    if path.exists():
        raw = gzip.decompress(path.read_bytes())
    elif offline:
        raise FileNotFoundError(path)
    else:
        CACHE.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryFile(dir=CACHE) as tmp:
            digest = hashlib.md5()
            with requests.get(ERA["download"], stream=True, timeout=120) as response:
                response.raise_for_status()
                for data in response.iter_content(1024 * 1024):
                    digest.update(data)
                    tmp.write(data)
            if digest.hexdigest() != ERA["md5"]:
                raise ValueError("Invalid ERA v10.0 archive")
            with zipfile.ZipFile(tmp) as archive, archive.open("rinf-kg-20260819.nq") as lines:
                raw = _extract_era(lines)
    if hashlib.sha256(raw).hexdigest() != ERA["subset_sha256"]:
        raise ValueError("Invalid ERA v10.0 track subset")
    if not path.exists():
        path.write_bytes(gzip.compress(raw, mtime=0))
    for row in raw.splitlines():
        track, speed, wkt = row.split(b"\t")
        for line in shp.get_parts(shp.from_wkt(wkt)):
            if line.geom_type == "LineString" and len(line.coords) >= 3:
                yield shp.get_coordinates(line), (float(speed), track[1:-1].decode("utf-8"))


def _sncf(offline):
    path = CACHE / "sncf.geojson.gz"
    if path.exists():
        raw = gzip.decompress(path.read_bytes())
    elif offline:
        raise FileNotFoundError(path)
    else:
        response = requests.get(SNCF["download"], timeout=120)
        response.raise_for_status()
        raw = response.content
    if hashlib.sha256(raw).hexdigest() != SNCF["sha256"]:
        raise ValueError("SNCF snapshot changed. Use the pinned sncf.geojson.gz.")
    if not path.exists():
        CACHE.mkdir(parents=True, exist_ok=True)
        path.write_bytes(gzip.compress(raw, mtime=0))
    for feature in json.loads(raw)["features"]:
        yield feature["geometry"]["coordinates"], float(feature["properties"]["v_max"])


def _match(tracks, needed_ids, records, key):
    """Require one parallel reference section and reciprocal track proximity."""
    points, speeds = zip(*records)
    coords = np.concatenate(points)
    offsets = np.r_[0, np.cumsum(tracks.counts)]
    west, south = coords.min(axis=0) - 0.001
    east, north = coords.max(axis=0) + 0.001
    # Keep neighbouring tracks in the index even when they already have limits.
    x, y = tracks.xy.T
    inside = (west <= x) & (x <= east) & (south <= y) & (y <= north)
    nearby = np.flatnonzero(np.logical_or.reduceat(inside, offsets[:-1]))
    select = [i for i in nearby if tracks.mode[i] == b"rail" and tracks.osm[i] in needed_ids
              and not tracks.name[i].lower().startswith((b"train ", b"chemin de fer touristique"))]
    if not select:
        return {}

    scale = np.array([111_320 * np.cos(np.radians((north + south) / 2)), 111_320])

    def lines(indices):
        return shp.linestrings(
            np.concatenate([tracks.xy[offsets[i]:offsets[i + 1]] for i in indices]) * scale,
            indices=np.repeat(np.arange(len(indices)), tracks.counts[indices]),
        )

    # Retain only reference sections near an untagged way before indexing the
    # individual line segments. The unfiltered collection has millions of points.
    select = np.asarray(select)
    candidates = shp.STRtree(lines(select))
    lengths = [len(line) for line in points]
    sections = shp.linestrings(coords * scale, indices=np.repeat(np.arange(len(points)), lengths))
    ids, targets = candidates.query(sections, predicate="dwithin", distance=8)
    if not len(ids):
        return {}
    selected = np.unique(ids)
    select = select[np.unique(targets)]
    coords, owner = shp.get_coordinates(sections[selected], return_index=True)
    first = np.flatnonzero(owner[1:] == owner[:-1])
    starts = coords[first]
    vectors = coords[first + 1] - starts
    owner = selected[owner[first]]
    del sections, candidates, coords, first
    squared = np.sum(vectors * vectors, axis=1)
    reference = shp.STRtree(shp.linestrings(np.stack((starts, starts + vectors), axis=1)))
    rail = shp.STRtree(lines(nearby))
    result = {}
    for batch in range(0, len(select), 2000):
        idx = select[batch:batch + 2000]
        ways = lines(idx)
        valid = shp.length(ways) >= 40
        if not valid.any():
            continue
        idx, ways = idx[valid], ways[valid]
        # Densify without dropping any original bends.
        sample, way = shp.get_coordinates(shp.segmentize(ways, 12), return_index=True)
        directions = np.gradient(sample, axis=0)
        head = np.r_[0, np.flatnonzero(np.diff(way)) + 1]
        tail = np.r_[head[1:] - 1, len(way) - 1]
        directions[head] = sample[head + 1] - sample[head]
        directions[tail] = sample[tail] - sample[tail - 1]

        # Compare unoriented tangents, allowing a reversed OSM way.
        j, k = reference.query(shp.points(sample), predicate="dwithin", distance=8)
        dot = np.sum(directions[j] * vectors[k], axis=1)
        size = np.sum(directions[j] ** 2, axis=1) * squared[k]
        parallel = dot * dot > np.cos(np.radians(10)) ** 2 * size
        j, k, dot = j[parallel], k[parallel], dot[parallel]
        if not len(j):
            continue
        along = np.sum((sample[j] - starts[k]) * vectors[k], axis=1) / squared[k]
        projected = starts[k] + vectors[k] * np.clip(along, 0, 1)[:, None]
        distance = np.linalg.norm(sample[j] - projected, axis=1)

        # No gaps, speed boundaries or competing line sections anywhere on the way.
        order = np.lexsort((k, distance, j))
        nearest = order[np.r_[True, np.diff(j[order]) != 0]]
        close = nearest[distance[nearest] <= 5]
        covered = np.bincount(j[close], minlength=len(sample)) > 0
        good = np.logical_and.reduceat(covered, head)
        # Every sample must agree on both source section and orientation, even
        # where the reference polyline loops back on itself.
        side = owner[k] * 2 + (dot < 0)
        candidate = np.full(len(idx), -1)
        candidate[way[j]] = side
        good[way[j][candidate[way[j]] != side]] = False
        if not good.any():
            continue

        # A station siding can be just metres from the main line and parallel
        # for its entire length. Reject ambiguous reverse matches on the interior.
        interior = good[way[j]] & (j > head[way[j]]) & (j < tail[way[j]])
        p = close[interior[close]]
        u, v = rail.query(shp.points(projected[p]), predicate="dwithin", distance=distance[p] + 2)
        w = way[j[p[u]]]
        good[w[idx[w] != nearby[v]]] = False
        for i in np.flatnonzero(good):
            result[int(tracks.osm[idx[i]])] = speeds[candidate[i] // 2], key
    return result


def south_limits(tracks, needed_ids: set[int], offline: bool) -> dict[int, tuple[float, str]]:
    """Return nominal km/h only for untagged ways with an unambiguous match."""
    if not needed_ids:
        return {}
    return _match(tracks, needed_ids, _sncf(offline), "sncf_nominal")


def era_candidates(tracks, way_ids, offline=True):
    """Audit only. RINF and way-level OSM limits frequently disagree."""
    result = {}
    # In v10 only LT and NO have usable track shapes in this direct join.
    # Keep them separate to limit projection error and memory use.
    records = list(_era(offline))
    for northern in (False, True):
        region = [r for r in records if (r[0][0, 1] >= 58) == northern]
        result.update(_match(tracks, way_ids, region, "era_rinf"))
    return {way: candidate for way, (candidate, _) in result.items()}
