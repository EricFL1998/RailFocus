"""Add only same-name, co-located OpenStreetMap translations from RailGlobe."""

from collections import defaultdict
import hashlib
import math

import pyarrow.parquet as parquet
import requests
import shapely

if __package__:
    from .check_edges import distance_km
    from .eurasia_extract import CACHE
    from .eurasia_graph import normalized
    from .eurasia_regions import RegionLookup, border_codes
else:
    from check_edges import distance_km
    from eurasia_extract import CACHE
    from eurasia_graph import normalized
    from eurasia_regions import RegionLookup, border_codes


URL = "https://cartobaldrica.github.io/RailGlobe/data/processing/rail_stops.parquet"
ALIAS_FILE = CACHE / "rail_stops.parquet"
SHA256 = "2628d65926d26cdcef9d11f763e31e338060d9dccd2a6a6bf4b570e4648800f3"


def assign_regions(stops, offline):
    borders = border_codes(stops, offline)
    lookup = RegionLookup(offline=offline)
    missing = []
    regions = lookup.regions([(s.lat, s.lon) for s in stops])
    scope = {c for s in stops for c in s.countries}
    for s, precise, (code, region) in zip(stops, borders, regions):
        # A neighbouring country's platform can be inside a buffered extract.
        # Never snap it back across a border when both polygon sources agree.
        if precise and precise == code and code not in scope:
            s.country = "ZZ"
            continue
        if precise not in s.countries:
            precise = None
        if {precise, code} == {"RU", "UA"} and code == "UA" and code in s.countries:
            # Preserve the ISO subdivision assignment used for Crimea.
            precise = code
        if precise and precise != code:
            s.country = precise
        elif code in s.countries:
            s.country, s.region = code, region
        if not s.region:
            missing.append((s, code))
    # Geofabrik combines Ireland and Northern Ireland. A coastal point may
    # fall outside both polygons. Check *each* candidate before assigning it.
    for km in (0.1, 0.5, 1, 5, 20):
        # The last pass is only for confirmed countries on small islands
        # omitted by the generalized Admin-1 map (e.g. Capri off Naples).
        pairs = [(s, c) for s, _ in missing if not s.region
                 if km <= 5 or s.country
                 for c in ([s.country] if s.country else sorted(s.countries))]
        regions = lookup.nearby([(s.lat, s.lon) for s, _ in pairs], [c for _, c in pairs], km)
        for (s, code), region in zip(pairs, regions):
            if region and not s.region:
                s.country, s.region = code, region
    for s, code in missing:
        if not s.country and not code and len(s.countries) == 1:
            s.country = next(iter(s.countries))
        if not s.country:
            # Some extracts have a buffer extending into an out-of-scope
            # country. Keep those records in the audit, never in the graph.
            s.country = "ZZ"


def aliases(stops, offline):
    if not ALIAS_FILE.is_file() and not offline:
        response = requests.get(URL, timeout=120)
        response.raise_for_status()
        if hashlib.sha256(response.content).hexdigest() != SHA256:
            raise ValueError("RailGlobe snapshot has changed. Use the pinned offline copy.")
        ALIAS_FILE.write_bytes(response.content)
    if hashlib.sha256(ALIAS_FILE.read_bytes()).hexdigest() != SHA256:
        raise ValueError("Unexpected RailGlobe station source checksum")
    table = parquet.read_table(ALIAS_FILE, columns=[
        "geometry", "name", "name:en", "name:zh", "abandoned", "railway"])
    points = shapely.from_wkb(table["geometry"].to_pylist())
    index = defaultdict(list)
    coords, ids = shapely.get_coordinates(points, return_index=True)
    rows = table.drop(["geometry"]).to_pylist()
    for (x, y), i in zip(coords, ids):
        row = rows[i]
        if (row["abandoned"] or row["railway"] != "station" or not row["name"]
                or not math.isfinite(x + y)):
            continue
        index[normalized(row["name"])].append(
            ((y, x), " ".join((row["name:zh"] or "").split()), " ".join((row["name:en"] or "").split())))
    for s in stops:
        if s.kind != "railway_station":
            continue
        matches = [(distance_km((s.lat, s.lon), coord), zh, en)
                   for coord, zh, en in index.get(normalized(s.name), ())]
        if matches and min(matches)[0] <= 0.05:
            km, s.zh, s.en = min(matches)
            # The RailGlobe inventory separates mainline stations from metro
            # stations. Only use this hint at virtually identical positions.
            s.rail_ref = km <= 0.005
