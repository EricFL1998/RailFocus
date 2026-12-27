"""Assign station points to Natural Earth 1:10m Admin-1 regions using Shapely 2.

Natural Earth Admin-1 version 5.1.1, from the v5.1.2 repository release.
Source: https://www.naturalearthdata.com/downloads/10m-cultural-vectors/10m-admin-1-states-provinces/
Public domain: https://www.naturalearthdata.com/about/terms-of-use/
Vatican City: public-domain geoBoundaries gbOpen VAT-ADM0-52476719 (2017),
https://www.geoboundaries.org/api/current/gbOpen/VAT/ADM0/
The boundaries are generalized. Only nearby() can match offshore points.
"""

import gzip
import hashlib
import json
from pathlib import Path
import tempfile
import urllib.request

import numpy as np
import shapely


URL = ("https://raw.githubusercontent.com/nvkelso/natural-earth-vector/v5.1.2/"
       "geojson/ne_10m_admin_1_states_provinces.geojson")
SHA256 = "22d0e3ad85eb3e27f17cabf8ba2d50e554fbc27a87796ff891d958185da62fb5"
CACHE = Path(__file__).resolve().parent / "osm_data/eur/regions"
PATH = CACHE / URL.rsplit("/", 1)[1]
VAT_URL = ("https://www.geoboundaries.org/data/snapshots/"
           "1c423398df24ddf6e730b116567d2181c9782778d0459c3f3b76ca2f9f12b6bc/"
           "gbOpen/VAT/ADM0/geoBoundaries-VAT-ADM0.geojson")
VAT_SHA256 = "b97f90956a9622f4ad40037d4ae5a426ed1c114e3b71883bfa2ba7ca818864ba"
VAT_PATH = CACHE / VAT_URL.rsplit("/", 1)[1]
COUNTRIES_URL = "https://osm-countries-geojson.monicz.dev/osm-countries-0-00001.geojson.gz"
COUNTRIES_PATH = CACHE / COUNTRIES_URL.rsplit("/", 1)[1]
COUNTRIES_SHA256 = "642ccc0fff494a92dc46d68e03da59c6d024b90248a9f527fff8bf28b5413d10"


def _boundaries(path, url, digest, offline):
    cached = path.is_file()
    if cached:
        data = path.read_bytes()
    else:
        if offline:
            raise FileNotFoundError(f"Missing region boundaries: {path}")
        request = urllib.request.Request(url, headers={"User-Agent": "RailFocus geographical data builder"})
        with urllib.request.urlopen(request, timeout=150) as response:
            data = response.read()
    if hashlib.sha256(data).hexdigest() != digest:
        raise ValueError(f"Unexpected region boundary checksum: {path}")
    if not cached:
        CACHE.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=CACHE) as temp:
            tmp = Path(temp) / path.name
            tmp.write_bytes(data)
            tmp.replace(path)
    if path.suffix == ".gz":
        data = gzip.decompress(data)
    return json.loads(data)["features"]


def border_codes(stops, offline):
    """Resolve overlapping Geofabrik extracts against detailed OSM borders.

    The level-2 boundaries have a 0.00001 degree simplification tolerance.
    Snapshot 2026-12-24 via https://github.com/Zaczero/osm-countries-geojson
    © OpenStreetMap contributors (ODbL).
    """
    features = _boundaries(COUNTRIES_PATH, COUNTRIES_URL, COUNTRIES_SHA256, offline)
    codes, shapes = [], []
    for feature in features:
        code = feature["properties"]["tags"].get("ISO3166-1:alpha2")
        if code:
            codes.append(code)
            shapes.append(shapely.geometry.shape(feature["geometry"]))
    tree = shapely.STRtree(shapes)
    shapely.prepare(tree.geometries)
    points = shapely.points([(s.lon, s.lat) for s in stops])
    rows, polys = tree.query(points)
    covered = shapely.covers(tree.geometries[polys], points[rows])
    result = [None] * len(stops)
    for i, j in zip(rows[covered], polys[covered]):
        code = codes[j]
        result[i] = code if result[i] in (None, code) else ""
    return result


def _label(p):
    code = p["iso_a2"]
    if p["iso_3166_2"] in ("UA-43", "UA-40"):
        # Use the source's ISO subdivision codes for Crimea and Sevastopol.
        code = "UA"
    if code == "-1":
        # Northern Cyprus, Baikonur lease, and the UK sovereign bases in Cyprus.
        code = {"CYN": "CY", "KAB": "KZ", "ESB": "GB", "WSB": "GB"}.get(p["adm0_a3"], "")
    if not code:
        return "", ""
    # The source uses XK for Kosovo. Its English translations include mismatched
    # districts, so keep the actual district names. Also retain Astana and
    # Hovedstaden, for which the English field says only "Denmark".
    if code == "XK" or p["name"] == "Astana" or p["iso_3166_2"] == "DK-84":
        return code, p["name"]
    return code, p["name_en"] or p["name"] or p["admin"]


class RegionLookup:
    """Look up (latitude, longitude) pairs without changing their order."""

    def __init__(self, offline=False):
        features = _boundaries(PATH, URL, SHA256, offline)
        # Natural Earth represents the Vatican by a small central polygon that
        # excludes its railway station. Give the detailed enclave precedence.
        vatican, = _boundaries(VAT_PATH, VAT_URL, VAT_SHA256, offline)
        self._labels = [("VA", "Vatican City")] + [_label(f["properties"]) for f in features]
        # Index individual islands, including Russian territory across the date line.
        shapes = [shapely.geometry.shape(f["geometry"]) for f in [vatican, *features]]
        parts, self._owners = shapely.get_parts(shapes, return_index=True)
        self._codes = np.array([code for code, _ in self._labels])[self._owners]
        self._tree = shapely.STRtree(parts)
        shapely.prepare(self._tree.geometries)

    def regions(self, points):
        """Return one (ISO-2, Admin-1 name) per point, or ('', '') outside coverage."""
        if len(points) == 0:
            return []
        xy = shapely.points(np.asarray(points, dtype=float)[:, ::-1])
        rows, parts = self._tree.query(xy)
        inside = shapely.covers(self._tree.geometries[parts], xy[rows])
        results = [("", "")] * len(points)
        # Exact shared boundaries use the first covering feature in the pinned
        # source, independent of STRtree traversal order.
        rows, owners = rows[inside], self._owners[parts[inside]]
        for i in np.argsort(owners)[::-1]:
            results[rows[i]] = self._labels[owners[i]]
        return results

    def nearby(self, points, codes, max_km=5.0):
        """Find an approximate Admin-1 within the supplied country, never infer a country.

        Used for shorelines and borders where another source identifies the country
        but a generalized polygon misses the platform. Return '' for an unknown
        country or if no candidate is within the great-circle distance limit.
        """
        if len(points) != len(codes):
            raise ValueError("Expected one country code per point")
        if not len(points):
            return []
        results = [""] * len(points)
        lat, lon = np.asarray(points, dtype=float).T
        lat_radius = np.degrees(max_km / 6371.0088)
        lon_radius = lat_radius / np.maximum(1e-6, np.cos(np.radians(np.abs(lat) + lat_radius)))
        windows = shapely.box(lon - lon_radius, lat - lat_radius, lon + lon_radius, lat + lat_radius)
        rows, parts = self._tree.query(windows)
        match = (self._codes[parts] != "") & (self._codes[parts] == np.asarray(codes)[rows])
        rows, parts = rows[match], parts[match]
        if not len(rows):
            return results

        # GEOS finds the closest boundary point in map degrees. Measure the
        # resulting offset in kilometres before accepting any approximate match.
        xy = shapely.points(lon[rows], lat[rows])
        segments = shapely.shortest_line(self._tree.geometries[parts], xy)
        nearest = shapely.get_point(segments, 0)
        a, b = np.radians(lat[rows]), np.radians(shapely.get_y(nearest))
        delta = np.radians(lon[rows] - shapely.get_x(nearest))
        h = np.sin((a - b) / 2) ** 2 + np.cos(a) * np.cos(b) * np.sin(delta / 2) ** 2
        km = 12742.0176 * np.arcsin(np.sqrt(np.clip(h, 0, 1)))
        for i in np.lexsort((self._owners[parts], km)):
            if km[i] <= max_km and not results[rows[i]]:
                results[rows[i]] = self._labels[self._owners[parts[i]]][1]
        return results
