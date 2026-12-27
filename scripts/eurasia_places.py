"""Estimate a nearby settlement for a railway stop, not an administrative boundary.

Place names, centres and population adapted from GeoNames cities500 (2026-12-19).
Source https://download.geonames.org/export/dump/readme.txt
© GeoNames https://www.geonames.org/ under CC BY 4.0 https://creativecommons.org/licenses/by/4.0/
Use the archived snapshot because the live ZIP is overwritten every day.
"""

import hashlib
import io
from pathlib import Path
import re
import tempfile
import unicodedata
import urllib.request
import zipfile

import numpy as np
import shapely


SOURCE = "https://download.geonames.org/export/dump/cities500.zip"
URL = "https://web.archive.org/web/20261220025839id_/" + SOURCE
SHA256 = "3f832b32e414194bee9e98e9c78a592f1397e8f3dc6cb4bfd703d7cd79588e7a"
PATH = Path(__file__).resolve().parent / "osm_data/eur/places/cities500-20261220.zip"
EARTH_KM = 6371.0088


def _source(offline):
    cached = PATH.is_file()
    if cached:
        data = PATH.read_bytes()
    else:
        if offline:
            raise FileNotFoundError(f"Missing GeoNames snapshot: {PATH}")
        with urllib.request.urlopen(URL, timeout=150) as response:
            data = response.read()
    if hashlib.sha256(data).hexdigest() != SHA256:
        raise ValueError(f"Unexpected GeoNames snapshot checksum: {PATH}")
    if not cached:
        PATH.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=PATH.parent) as temp:
            tmp = Path(temp) / PATH.name
            tmp.write_bytes(data)
            tmp.replace(PATH)
    return io.BytesIO(data)


def _places(countries, offline):
    # Omit neighbourhoods (PPLX), historical and abandoned settlements.
    keep = {b"PPL", b"PPLC", b"PPLA", b"PPLA2", b"PPLA3", b"PPLA4", b"PPLG"}
    wanted = {code.encode() for code in countries if code}
    with zipfile.ZipFile(_source(offline)) as archive, archive.open("cities500.txt") as rows:
        for row in rows:
            f = row.split(b"\t")
            if f[8] in wanted and f[7] in keep:
                # Many districts inside the Paris commune (including Gare)
                # are classified as PPL instead of PPLX.
                if f[8] == b"FR" and f[13] == b"75056" and f[7] != b"PPLC":
                    continue
                yield f[8].decode(), float(f[4]), float(f[5]), int(f[14]), f[1].decode(), f[3]


def _fold(text):
    # Fold accents and punctuation but retain non-Latin scripts.
    decomposed = unicodedata.normalize("NFKD", text.casefold())
    plain = "".join(c for c in decomposed if not unicodedata.combining(c))
    return " ".join(re.findall(r"[^\W_]+", plain))


def _aliases(name, alternatives):
    variants = {_fold(name)}
    for item in alternatives.decode().split(","):
        # GeoNames aliases also contain airport codes and short abbreviations.
        if len(item) >= 4 or (len(item) >= 2 and not item.isascii()):
            variants.add(_fold(item))
    variants.discard("")
    return variants


def _name_rank(names, variants):
    if names & variants:
        return 3
    found = 0
    for text in names:
        padded = " " + text + " "
        for word in variants:
            if ((len(word) >= 3 and " " + word + " " in padded) or
                    (len(word) >= 2 and "\u3400" <= word[0] <= "\u9fff" and word in text)):
                if text.startswith(word):
                    return 2
                found = 1
    return found


def place_names(stops, offline=False) -> list[str]:
    """Return GeoNames settlement estimates in input order, or '' when uncertain.

    Only the caller's country is eligible. A name match has priority within
    the population-dependent distance cap. Without a matching name, accept
    only a close, unambiguous centre. No station is mutated.
    """
    results = [""] * len(stops)
    countries = np.asarray([s.country for s in stops])
    if not any(countries):
        return results
    places = list(_places(set(countries), offline))
    if not places:
        return results

    code, lat, lon, population, names, alternatives = zip(*places)
    lat, lon = np.asarray(lat), np.asarray(lon)
    # Search windows for village, town, small city, city and metropolis.
    size = np.searchsorted([2_000, 20_000, 100_000, 500_000], population, side="right")
    named_km = np.asarray([2.0, 4.0, 5.0, 8.0, 14.0])[size]
    close_km = np.asarray([0.5, 0.8, 1.2, 2.0, 3.5])[size]
    dy = np.degrees(named_km / EARTH_KM)
    dx = dy / np.maximum(1e-6, np.cos(np.radians(np.abs(lat) + dy)))
    tree = shapely.STRtree(shapely.box(lon - dx, lat - dy, lon + dx, lat + dy))
    y, x = np.asarray([(s.lat, s.lon) for s in stops]).T
    rows, ids = tree.query(shapely.points(x, y))
    same_country = countries[rows] == np.asarray(code)[ids]
    rows, ids = rows[same_country], ids[same_country]
    a, b = np.radians(lat[ids]), np.radians(y[rows])
    delta = np.radians(lon[ids] - x[rows])
    h = np.sin((a - b) / 2) ** 2 + np.cos(a) * np.cos(b) * np.sin(delta / 2) ** 2
    km = 2 * EARTH_KM * np.arcsin(np.sqrt(np.clip(h, 0, 1)))

    # Prefer a full name, then a prefix (e.g. London King's Cross), then a
    # whole word. Distance breaks ties. Omit ambiguous proximity-only results.
    variants = {}
    station = {}
    best_rank = [0] * len(stops)
    closest = {}
    for k in np.lexsort((ids, km)):
        i, j, d = rows[k], ids[k], km[k]
        if d > named_km[j] or best_rank[i] == 3:
            continue
        if i not in station:
            s = stops[i]
            station[i] = {_fold(n) for n in (s.name, s.en, s.zh) if n}
        if j not in variants:
            variants[j] = _aliases(names[j], alternatives[j])
        rank = _name_rank(station[i], variants[j])
        if rank > best_rank[i]:
            results[i] = names[j]
            best_rank[i] = rank
        elif not best_rank[i] and d <= close_km[j]:
            if i not in closest:
                closest[i] = d
                results[i] = names[j]
            elif d < closest[i] * 1.4 + 0.15:
                results[i] = ""
    return results
