"""Verify offline XYZ map archives, including every route vertex and label glyph."""

from collections import Counter
from contextlib import closing
import json
from pathlib import Path
import sqlite3
from zipfile import ZipFile

from mapbox_vector_tile.Mapbox import vector_tile_pb2 as pb
import numpy as np

if __package__:
    from .build_rail_tiles import ROOT, READY, world, decode_polyline, overlays, rail_features
else:
    from build_rail_tiles import ROOT, READY, world, decode_polyline, overlays, rail_features


def fields(raw):
    """Read the varint and bytes fields of the MapLibre glyph protobuf."""
    def varint():
        nonlocal i
        value = 0
        for shift in range(0, 70, 7):
            byte = raw[i]
            i += 1
            value |= (byte & 127) << shift
            if byte < 128:
                return value
        raise ValueError("Invalid protobuf varint")
    i = 0
    while i < len(raw):
        key = varint()
        n = varint()
        if key & 7 == 0:
            yield key >> 3, n
        elif key & 7 == 2 and i + n <= len(raw):
            yield key >> 3, raw[i:i+n]
            i += n
        else:
            raise ValueError("Invalid glyph message")


def inspect_glyphs(package):
    supported = set()
    for path in package.namelist():
        if not path.startswith("glyphs/NotoSansSC/"):
            continue
        for fn, font in fields(package.read(path)):
            if fn != 1:
                continue
            for num, glyph in fields(font):
                if num == 3:
                    data = dict(fields(glyph))
                    cp = data[1]
                    if not chr(cp).isspace() and not data.get(2):
                        raise ValueError(f"Empty glyph for {cp}")
                    if not path.endswith(f"/{cp//256*256}-{cp//256*256+255}.pbf"):
                        raise ValueError(f"Wrong glyph range for {cp}")
                    supported.add(chr(cp))
    return supported


def check_pack(code):
    present = [np.zeros((1 << z, 1 << z), dtype=bool) for z in range(11)]
    labels, counts = set(), Counter()
    with ZipFile(READY / f"RailFocus-{code.upper()}-map-20261225.zip") as package:
        info = json.loads(package.read("rail_map.json"))
        if info["region"] != code or info["scheme"] != "xyz":
            raise ValueError("Wrong basemap")
        supported = inspect_glyphs(package)
        expected = overlays(code, {path.split("/", 1)[1] for path in package.namelist()
                                   if path.startswith("tiles_vector/")})
        if not expected or len(expected) != info["rail_tiles"]:
            raise ValueError("Unexpected number of railway tiles")
        for path in package.namelist():
            if not path.startswith("tiles_vector/"):
                continue
            z, x, y = map(int, path[:-4].split("/")[1:])
            if min(x, y, z) < 0 or present[z][x, y]:
                raise ValueError(f"Invalid tile {path}")
            present[z][x, y] = True
            counts[str(z)] += 1
            tile = pb.tile.FromString(package.read(path))
            if not tile.layers or not tile.IsInitialized():
                raise ValueError(f"Empty vector tile {path}")
            tracks = [f for layer in tile.layers for f in rail_features(layer)]
            lines = expected.pop(path.split("/", 1)[1], [])
            if any(f.type != 2 for f in tracks) or [list(f.geometry) for f in tracks] != lines:
                raise ValueError(f"Rail geometry mismatch: {path}")
            for layer in tile.layers:
                if layer.name == "place":
                    for v in layer.values:
                        if v.string_value not in ("city", "town"):
                            labels.update(v.string_value)
        if expected or not labels or labels - supported or counts != info["tiles_by_zoom"]:
            raise ValueError(f"Incomplete map: {counts}, missing glyphs {labels - supported}")
    database = ROOT / "RailDataSet" / code / "rail_focus.db"
    with closing(sqlite3.connect(database.as_uri() + "?mode=ro", uri=True)) as db:
        points = [world(np.array(db.execute("SELECT lat,lon FROM stations").fetchall()))]
        count = 0
        for a, b, line in db.execute("SELECT from_id,to_id,polyline FROM edge_geometries"):
            points.append(world(np.array(decode_polyline(line, (a, b)))))
            count += 1
        coordinates = np.concatenate(points)
        for z, mask in enumerate(present):
            x, y = np.floor(coordinates * (1 << z)).astype(int).T
            if not mask[x, y].all():
                raise ValueError(f"Uncovered {code} geometry at z{z}")
    print(f"{code}: {sum(counts.values())} XYZ tiles, {len(labels)} glyphs, "
          f"{len(coordinates)} station/route vertices across {count} edges, z0-10 verified", flush=True)


if __name__ == "__main__":
    for area in ("jp", "eur"):
        check_pack(area)
