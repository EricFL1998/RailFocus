"""Read the pinned Geofabrik rail extracts (© OpenStreetMap contributors, ODbL).

Keep the original OSM vertex precision through the topology pass. Rounding to
the app's polyline precision before that pass would join unrelated tracks.
"""

from dataclasses import dataclass, field
import hashlib
import json
from pathlib import Path
import struct
import zipfile

import numpy as np


CACHE = Path(__file__).resolve().parent / "osm_data/eur"
PACKAGE = Path(__file__).resolve().parents[1] / "RailDataSet/eur"
MODES = ("rail", "narrow_gauge", "rack", "light_rail", "subway", "tram", "monorail", "funicular")
STOP_TYPES = ("railway_station", "railway_halt", "tram_stop")


@dataclass
class Stop:
    sid: str
    name: str
    kind: str
    lat: float
    lon: float
    countries: set = field(default_factory=set)
    country: str = ""
    region: str = ""
    mode: str = ""
    offset: float = float("inf")
    merged: str = ""
    zh: str = ""
    en: str = ""
    rail_ref: bool = False


@dataclass
class Tracks:
    osm: np.ndarray
    mode: np.ndarray
    name: np.ndarray
    counts: np.ndarray
    xy: np.ndarray


def read_layer(archive, layer, expected_type):
    """Read fixed-width DBF records and SHX word offsets without loading bus features."""
    prefix = f"gis_osm_{layer}_free_1."
    dbf = archive.read(prefix + "dbf")
    count, start, size = struct.unpack_from("<IHH", dbf, 4)
    fields = [("_deleted", "S1")]
    for i in range(32, start - 1, 32):
        name = dbf[i:i + 11].split(b"\0")[0].decode("ascii")
        fields.append((name, f"S{dbf[i+16]}"))
    rows = np.frombuffer(dbf, dtype=fields, offset=start, count=count)
    shp = archive.read(prefix + "shp")
    offsets = np.frombuffer(archive.read(prefix + "shx"), dtype=">i4", offset=100)[::2].astype(np.int64) * 2
    if (rows.itemsize != size or len(offsets) != count or np.any(rows["_deleted"] == b"*")
            or struct.unpack_from("<i", shp, 32)[0] != expected_type):
        raise ValueError(f"Unexpected shapefile format: {archive.filename} / {layer}")
    return rows, offsets, shp


def station_features(archive, region, stops):
    for layer, code, prefix in (("transport", 1, "N"), ("transport_a", 5, "A")):
        rows, offsets, shp = read_layer(archive, layer, code)
        kinds = np.char.strip(rows["fclass"])
        indices = np.flatnonzero(np.isin(kinds, np.asarray(STOP_TYPES, dtype="S")))
        for i in indices:
            row = rows[i]
            sid = f"EU-{prefix}{int(row['osm_id'])}"
            if sid not in stops:
                if code == 1:
                    lon, lat = struct.unpack_from("<dd", shp, offsets[i] + 12)
                else:
                    # The representative point of an area is used only for track matching.
                    x0, y0, x1, y1 = struct.unpack_from("<dddd", shp, offsets[i] + 12)
                    lon, lat = (x0 + x1) / 2, (y0 + y1) / 2
                name = " ".join(row["name"].decode("utf-8", "replace").split())
                stops[sid] = Stop(sid, name, kinds[i].decode(), lat, lon)
            stops[sid].countries.update(region["countries"])


def way_features(archive):
    rows, offsets, shp = read_layer(archive, "railways", 3)
    kinds = np.char.strip(rows["fclass"])
    keep = np.isin(kinds, np.asarray(MODES, dtype="S"))
    rows, offsets = rows[keep], offsets[keep]
    if not len(rows):
        return None
    # ESRI PolyLine records start with an 8-byte header, type, bounds, number
    # of parts, number of points and one part offset for a single OSM way.
    words = np.frombuffer(shp, dtype="<i4")
    if np.any(offsets % 4) or np.any(words[offsets // 4 + 11] != 1):
        raise ValueError(f"Expected single-part OSM ways: {archive.filename}")
    counts = words[offsets // 4 + 12]
    if np.any(counts < 2) or np.any((offsets + 56) % 8 != 4):
        raise ValueError(f"Invalid rail geometry: {archive.filename}")
    starts = np.cumsum(counts, dtype=np.int64) - counts
    pos = np.repeat((offsets + 56) // 8 - 2 * starts, counts) + 2 * np.arange(counts.sum())
    values = np.frombuffer(shp, dtype="<f8", offset=4)
    xy = np.column_stack((values[pos], values[pos + 1]))
    return Tracks(rows["osm_id"].astype(np.int64), kinds[keep].astype("S16"),
                  np.char.rstrip(rows["name"]), counts, xy)


def extract(partial=False):
    directory = CACHE / "sources"
    manifest = json.loads((directory / "manifest.json").read_bytes())
    if not partial and (manifest["missing"] or manifest["errors"] or manifest["snapshot"] != "261225"
                        or len({r["id"] for r in manifest["regions"]}) != 175):
        raise ValueError(f"Expected 175 extracts for 261225. Missing: {manifest['missing']}")
    pieces, stops = [], {}
    for region in manifest["regions"]:
        path = directory / region["file"]
        if hashlib.sha256(path.read_bytes()).hexdigest() != region["sha256"]:
            raise ValueError(f"Checksum mismatch: {path}")
        with zipfile.ZipFile(path) as archive:
            station_features(archive, region, stops)
            part = way_features(archive)
        if part:
            pieces.append(part)
    # Regional extracts repeat the complete ways along administrative borders.
    # Keep one copy by OSM ID, not by proximity or line name.
    tracks = Tracks(*(np.concatenate([getattr(p, key) for p in pieces]) for key in Tracks.__annotations__))
    del pieces
    _, indices = np.unique(tracks.osm, return_index=True)
    use = np.zeros(len(tracks.osm), dtype=bool)
    use[indices] = True
    tracks = Tracks(tracks.osm[use], tracks.mode[use], tracks.name[use], tracks.counts[use],
                    tracks.xy[np.repeat(use, tracks.counts)])
    print(f"{len(manifest['regions'])} extracts, {len(stops)} station records, "
          f"{len(tracks.osm)} ways, {len(tracks.xy)} vertices", flush=True)
    return tracks, sorted(stops.values(), key=lambda s: s.sid), manifest
