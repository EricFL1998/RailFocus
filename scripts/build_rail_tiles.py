"""Turn a regional Protomaps extract into Rail Focus offline XYZ asset packs."""

import argparse
from collections import Counter
from concurrent.futures import ProcessPoolExecutor
from contextlib import closing
import gzip
import hashlib
import json
from pathlib import Path
import sqlite3
import tempfile
import unicodedata
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

import numpy as np
from mapbox_vector_tile.Mapbox import vector_tile_pb2 as pb
import shapely as sh

if __package__:
    from .check_edges import decode_polyline
    from .download_rail_tiles import CACHE, ROOT, URL, ETAG
else:
    from check_edges import decode_polyline
    from download_rail_tiles import CACHE, ROOT, URL, ETAG


EXTENT = 4096
READY = CACHE.parent / "ready"
CHARSET = set()


def init_worker(characters):
    global CHARSET
    CHARSET = characters


def label(props):
    for key in ("name:zh", "name", "name:en"):
        name = unicodedata.normalize("NFC", " ".join(props.get(key, "").split()))
        if name and set(name) <= CHARSET:
            return name
    return ""


def feature(layer, feature_type, props):
    kind = props.get("kind")
    detail = props.get("kind_detail")
    if layer == "water":
        if feature_type == 3:
            return "water", ()
        if feature_type == 2 and kind in ("river", "canal"):
            return "waterway", (("class", kind),)
    if layer == "roads" and feature_type == 2 and kind in ("highway", "major_road", "minor_road", "path"):
        return "transportation", (("class", detail or kind),)
    if layer == "boundaries" and feature_type == 2 and isinstance(detail, int) and 2 <= detail <= 6:
        return "boundary", (("admin_level", detail),)
    if layer in ("landuse", "landcover") and feature_type == 3 and kind in ("park", "wood", "forest"):
        return "landuse", (("class", kind),)
    if layer == "places" and feature_type == 1 and kind == "locality" and detail in ("city", "town"):
        text = label(props)
        if text:
            return "place", (("class", detail), ("name", text))
    return None


def convert(raw):
    # Preserve MVT command streams verbatim, including polygon winding and buffers.
    original = pb.tile.FromString(raw)
    tile = pb.tile()
    outputs = {}
    for src in original.layers:
        if src.name not in ("water", "boundaries", "roads", "landuse", "landcover", "places"):
            continue
        if src.extent != EXTENT:
            raise ValueError("Unexpected source tile extent")
        keys = list(src.keys)
        vals = [value.ListFields()[0][1] for value in src.values]
        for f in src.features:
            tags = f.tags
            props = {keys[tags[i]]: vals[tags[i+1]] for i in range(0, len(tags), 2)}
            out = feature(src.name, f.type, props)
            if not out:
                continue
            name, attributes = out
            if name not in outputs:
                outputs[name] = tile.layers.add(name=name, extent=EXTENT, version=2), {}, {}
            layer, names, values = outputs[name]
            item = layer.features.add()
            item.CopyFrom(f)
            item.ClearField("tags")
            for key, val in attributes:
                if key not in names:
                    names[key] = len(layer.keys)
                    layer.keys.append(key)
                if val not in values:
                    values[val] = len(layer.values)
                    if isinstance(val, int):
                        layer.values.add(int_value=val)
                    else:
                        layer.values.add(string_value=val)
                item.tags.extend([names[key], values[val]])
    if not tile.layers:
        # A land tile without selected features is still a valid vector tile.
        # Keep its original land mask; the background supplies the land colour.
        for layer in original.layers:
            if layer.name == "earth":
                tile.layers.add().CopyFrom(layer)
                break
        else:
            tile.layers.add(name="water", extent=EXTENT, version=2)
    return tile.SerializeToString()


def shard(job):
    (start, stop, chunks), digest, work = job
    data = (CACHE / f"{start}-{stop-start}.bin").read_bytes()
    if hashlib.sha256(data).hexdigest() != digest:
        raise ValueError(f"Checksum error in range {start}")
    path = work / f"{start}.zip"
    with ZipFile(path, "w") as package:
        for offset, length, ids in chunks:
            raw = convert(gzip.decompress(data[offset-start:offset+length-start]))
            for z, x, y, region in ids:
                package.writestr(ZipInfo(f"{region}/{z}/{x}/{y}.pbf"), raw)
    return path


def world(points):
    lat, lon = points.T
    return np.column_stack(((lon + 180) / 360, (1 - np.arcsinh(np.tan(np.radians(lat))) / np.pi) / 2))


def commands(line):
    """Encode a single clipped linestring in MVT screen coordinates."""
    points = np.rint(line).astype(np.int32)
    diff = np.diff(points, axis=0)
    diff = diff[np.any(diff, axis=1)]
    if not len(diff):
        return []
    delta = np.vstack((points[0], diff)).ravel()
    zz = ((delta << 1) ^ (delta >> 31)).tolist()
    return [9, *zz[:2], (len(diff) << 3) | 2, *zz[2:]]


def overlays(code, covered):
    database = ROOT / "RailDataSet" / code / "rail_focus.db"
    with closing(sqlite3.connect(database.as_uri() + "?mode=ro", uri=True)) as db:
        geom = []
        for a, b, line in db.execute("SELECT from_id,to_id,polyline FROM edge_geometries ORDER BY from_id,to_id"):
            geom.append(world(np.array(decode_polyline(line, (a, b)))))
        points = world(np.array(db.execute("SELECT lat,lon FROM stations").fetchall()))
    tracks = sh.linestrings(np.concatenate(geom), indices=np.repeat(np.arange(len(geom)), list(map(len, geom))))
    del geom
    tiles = {}
    for z in range(11):
        n = 1 << z
        stations = {f"{z}/{x}/{y}.pbf" for x, y in np.unique(np.floor(points*n).astype(int), axis=0)}
        if stations - covered:
            raise ValueError(f"{code}: missing station tiles {sorted(stations - covered)[:10]}")
        if z < 8:
            continue
        # Just like the Chinese basemap, draw railways at z8 and above.
        # Include all intersecting tracks, even between widely spaced stations.
        simplified = sh.simplify(tracks, 0.55 / (512*n), preserve_topology=False)
        index = sh.STRtree(simplified)
        cells = np.array([list(map(int, path[:-4].split("/")[1:])) for path in sorted(covered)
                          if path.startswith(f"{z}/")])
        boxes = sh.box(*(np.concatenate((cells, cells+1), axis=1) / n).T)
        keys, ids = index.query(boxes, predicate="intersects")
        order = np.lexsort((ids, keys))
        cells_hit, indices = np.unique(keys[order], return_index=True)
        for k, idx in zip(cells_hit, np.split(ids[order], indices[1:])):
            x, y = cells[k]
            clipped = sh.clip_by_rect(simplified[idx], (x-.01)/n, (y-.01)/n, (x+1.01)/n, (y+1.01)/n)
            pieces = sh.get_parts(clipped)
            lines = []
            for part in pieces:
                stream = commands((sh.get_coordinates(part)*n - [x, y])*EXTENT)
                if stream:
                    lines.append(stream)
            if lines:
                tiles[f"{z}/{x}/{y}.pbf"] = lines
        print(f"{code} z{z}: {len(cells_hit)} intersected rail tiles", flush=True)
    return tiles


def add_tracks(tile, lines):
    layer = next((l for l in tile.layers if l.name == "transportation"), None)
    if layer is None:
        layer = tile.layers.add(name="transportation", extent=EXTENT, version=2)
        layer.keys.append("class")
    tags = [list(layer.keys).index("class"), len(layer.values)]
    layer.values.add(string_value="rail")
    for line in lines:
        layer.features.add(type=2, tags=tags, geometry=line)


def rail_features(layer):
    if layer.name != "transportation" or "class" not in layer.keys:
        return
    key = list(layer.keys).index("class")
    rail = {i for i, value in enumerate(layer.values) if value.string_value == "rail"}
    if rail:
        for item in layer.features:
            if any(item.tags[i] == key and item.tags[i+1] in rail for i in range(0, len(item.tags), 2)):
                yield item


def basemap(code, shards, target):
    if shards:
        for path in shards:
            with ZipFile(path) as source:
                for item in source.infolist():
                    region, key = item.filename.split("/", 1)
                    if region in (code, "both"):
                        yield key, pb.tile.FromString(source.read(item))
        return
    # Reuse the converted map after a railway geometry update. Only our own
    # dated format is accepted. add_tracks appends the rail features last.
    with ZipFile(target) as source:
        info = json.loads(source.read("rail_map.json"))
        if (info["region"], info["source"], info["etag"]) != (code, URL, ETAG):
            raise ValueError("Cannot reuse a different regional map or snapshot")
        for item in source.infolist():
            if not item.filename.startswith("tiles_vector/"):
                continue
            tile = pb.tile.FromString(source.read(item))
            for i, layer in enumerate(tile.layers):
                tracks = list(rail_features(layer))
                if not tracks:
                    continue
                if layer.values[-1].string_value != "rail" or tracks != layer.features[-len(tracks):]:
                    raise ValueError("Unexpected rail overlay format")
                if len(tracks) == len(layer.features):
                    del tile.layers[i]
                else:
                    del layer.features[-len(tracks):]
                    del layer.values[-1]
                break
            yield item.filename.split("/", 1)[1], tile


def stage(code, work, shards, plan, glyphs):
    covered = {f"{z}/{x}/{y}.pbf" for _, _, chunks in plan["ranges"] for _, _, ids in chunks
               for z, x, y, region in ids if region in (code, "both")}
    lines = overlays(code, covered)
    target = READY / f"RailFocus-{code.upper()}-map-20261225.zip"
    tmp = work / target.name
    chars, counts, layers = set(), Counter(), Counter()
    with ZipFile(tmp, "w") as package:
        for key, tile in basemap(code, shards, target):
            covered.remove(key)
            if key in lines:
                add_tracks(tile, lines[key])
            counts[int(key.split("/")[0])] += 1
            for layer in tile.layers:
                layers[layer.name] += len(layer.features)
                if layer.name == "place":
                    for v in layer.values:
                        if v.string_value not in ("city", "town"):
                            chars.update(v.string_value)
            package.writestr(ZipInfo("tiles_vector/" + key), tile.SerializeToString(), ZIP_DEFLATED, 2)
        if covered:
            raise ValueError(f"Missing {len(covered)} tiles")
        assets = work / code
        assets.mkdir()
        glyphs.write_glyphs(chars, assets)
        for file in sorted(assets.rglob("*")):
            if file.is_file():
                package.writestr(ZipInfo(file.relative_to(assets).as_posix()), file.read_bytes(), ZIP_DEFLATED)
        info = dict(region=code, date="2026-12-25", source=URL, etag=ETAG, scheme="xyz", minzoom=0, maxzoom=10,
                    tiles_by_zoom=dict(sorted(counts.items())), rail_tiles=len(lines), features=dict(layers),
                    glyph_characters=len(chars), attribution="© OpenStreetMap contributors, Protomaps",
                    license="https://www.openstreetmap.org/copyright")
        package.writestr(ZipInfo("rail_map.json"), json.dumps(info, ensure_ascii=False, indent=2).encode())
    with ZipFile(tmp) as package:
        if package.testzip():
            raise ValueError("Corrupt output")
    print(f"Staged {target}: {sum(counts.values())} tiles, {len(chars)} characters", flush=True)
    return tmp, target


def main():
    if __package__:
        from . import rail_tile_glyphs as glyphs
    else:
        import rail_tile_glyphs as glyphs
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--workers", type=int, default=6)
    parser.add_argument("--refresh-rail", choices=("jp", "eur"), help="Reuse a finished basemap, replacing its railway geometry")
    args = parser.parse_args()
    plan = json.loads((CACHE / "plan.json").read_bytes())
    checks = json.loads((CACHE / "checks.json").read_bytes())
    if plan["url"] != URL or plan["etag"] != ETAG or len(checks) != len(plan["ranges"]):
        raise ValueError("Finish downloading the dated tile ranges first")
    READY.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=CACHE) as temp:
        work = Path(temp)
        if args.refresh_rail:
            tmp, target = stage(args.refresh_rail, work, [], plan, glyphs)
            tmp.replace(target)
            return
        jobs = [(item, checks[str(item[0])], work) for item in plan["ranges"]]
        with ProcessPoolExecutor(args.workers, initializer=init_worker, initargs=(glyphs.supported_chars(),)) as pool:
            shards = []
            for i, path in enumerate(pool.map(shard, jobs), 1):
                shards.append(path)
                if i % 25 == 0:
                    print(f"Converted {i}/{len(jobs)} ranges", flush=True)
        outputs = [stage(code, work, shards, plan, glyphs) for code in ("jp", "eur")]
        for tmp, target in outputs:
            tmp.replace(target)


if __name__ == "__main__":
    main()
