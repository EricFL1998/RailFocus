"""Download regional XYZ vector tile ranges from the dated Protomaps planet build."""

import argparse
from concurrent.futures import ThreadPoolExecutor, as_completed
import gzip
import hashlib
import json
from pathlib import Path
import threading
import time
import zlib

import numpy as np
from pmtiles.tile import deserialize_header, deserialize_directory, zxy_to_tileid
import requests
import shapely as sh

if __package__:
    from .eurasia_regions import COUNTRIES_PATH, COUNTRIES_SHA256
else:
    from eurasia_regions import COUNTRIES_PATH, COUNTRIES_SHA256


ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / "scripts/osm_data/eur/maps"
URL = "https://build.protomaps.com/20261225.pmtiles"
ETAG = '"0fbab8c6e15461e192b647c6e85b067e-524"'
LENGTH = 140569829230
LOCAL = threading.local()
MAX_ZOOM = 10


def fetch(start, size, digest=None, *, blocks=()):
    def valid(data):
        if len(data) != size or digest and hashlib.sha256(data).hexdigest() != digest:
            return False
        # A previous run may have stopped after writing the range but before
        # checks.json was updated. Validate each tile, including its gzip CRC.
        try:
            for offset, length, _ in blocks:
                pos = offset - start
                if length <= 0 or pos < 0 or pos + length > size:
                    raise ValueError(f"Tile outside planned range at {offset}")
                gzip.decompress(data[pos:pos + length])
        except (gzip.BadGzipFile, EOFError, zlib.error):
            return False
        return True

    target = CACHE / f"{start}-{size}.bin"
    if target.is_file() and target.stat().st_size == size:
        data = target.read_bytes()
        if valid(data):
            return data
    if not hasattr(LOCAL, "client"):
        LOCAL.client = requests.Session()
    end = start + size - 1
    headers = {"User-Agent": "RailFocus/1.0 (regional PMTiles extract)",
               "Range": f"bytes={start}-{end}", "Accept-Encoding": "identity", "If-Match": ETAG}
    for attempt in range(5):
        try:
            with LOCAL.client.get(URL, headers=headers, stream=True, timeout=(15, 90)) as response:
                response.raise_for_status()
                if (response.status_code != 206 or response.headers.get("ETag") != ETAG
                        or response.headers.get("Content-Range") != f"bytes {start}-{end}/{LENGTH}"):
                    raise ValueError("Unexpected range or modified Protomaps build")
                data = response.content
                if not valid(data):
                    raise ValueError(f"Corrupt PMTiles range {start}-{end}")
                tmp = target.with_suffix(".part")
                tmp.write_bytes(data)
                tmp.replace(target)
                return data
        except (requests.RequestException, ValueError) as error:
            if attempt == 4:
                raise
            print(f"Retry {start} ({error})", flush=True)
            time.sleep(2 ** attempt)


def coverage():
    """Country polygons plus a margin, including Russia across the date line."""
    with (ROOT / "RailDataSet/eur/sources.json").open(encoding="utf8") as src:
        codes = {c for r in json.load(src)["regions"] for c in r["countries"]}
    raw = COUNTRIES_PATH.read_bytes()
    if hashlib.sha256(raw).hexdigest() != COUNTRIES_SHA256:
        raise ValueError("Wrong country polygons")
    features = json.loads(gzip.decompress(raw))["features"]
    selected = {}
    for f in features:
        code = f["properties"]["tags"].get("ISO3166-1:alpha2")
        if code not in codes and code != "JP":
            continue
        shape = sh.simplify(sh.geometry.shape(f["geometry"]), 0.025, preserve_topology=False)
        for part in sh.get_parts(shape):
            if part.is_empty:
                continue
            west, south, east, north = part.bounds
            if north < 23 or (east < -33 and code != "RU") or south > 84:
                continue
            # The map packs cover mainland Europe, Russia and nearby islands,
            # not distant overseas possessions of the same ISO country.
            if code not in ("RU", "JP") and (west > 100 or north < 27):
                continue
            region = "jp" if code == "JP" else "eur"
            sh.prepare(part)
            for z in range(MAX_ZOOM + 1):
                n = 1 << z
                ys = np.degrees(np.arctan(np.sinh(np.pi * (1 - 2 * np.arange(n + 1) / n))))
                x0 = max(0, int((west + 180) * n / 360))
                x1 = min(n, 1 + int((east + 180) * n / 360))
                a, b = np.searchsorted(-ys, [-north, -south])
                x, y = np.meshgrid(np.arange(x0, x1), np.arange(max(0, a-1), min(n, b)))
                boxes = sh.box(x * 360/n - 180, ys[y+1], (x+1) * 360/n - 180, ys[y])
                hit = sh.intersects(part, boxes)
                mask = selected.setdefault((region, z), np.zeros((n, n), dtype=bool))
                mask[y[hit], x[hit]] = True
    result = {}
    for (region, z), mask in selected.items():
        padded = np.pad(mask, 1, mode="wrap")
        n = len(mask)
        expanded = np.logical_or.reduce([padded[i:i+n, j:j+n] for i in range(3) for j in range(3)])
        for y, x in zip(*np.nonzero(expanded)):
            key = zxy_to_tileid(z, int(x), int(y))
            if key in result:
                result[key][3] = "both"
            else:
                result[key] = [z, int(x), int(y), region]
    return result


def plan():
    raw = fetch(0, 16384)
    h = deserialize_header(raw[:127])
    metadata = json.loads(gzip.decompress(fetch(h["metadata_offset"], h["metadata_length"])))
    roots = [r for r in deserialize_directory(raw[127:]) if r.tile_id < (4**(MAX_ZOOM+1)-1)//3]
    leaves = fetch(h["leaf_directory_offset"], roots[-1].offset + roots[-1].length)
    tiles = []
    for r in roots:
        tiles.extend(deserialize_directory(leaves[r.offset:r.offset+r.length]))
    mask = coverage()
    keys = np.asarray(sorted(mask))
    idx = np.searchsorted([t.tile_id for t in tiles], keys, side="right") - 1
    chunks = {}
    for key, j in zip(keys, idx):
        t = tiles[j]
        if j < 0 or key >= t.tile_id + t.run_length:
            raise ValueError(f"Missing tile {key}")
        chunks.setdefault((h["tile_data_offset"] + t.offset, t.length), []).append(mask[key])
    ranges = []
    for (offset, length), ids in sorted(chunks.items()):
        if not ranges or offset > ranges[-1][1] + 65536 or offset+length-ranges[-1][0] > 8 * 1024**2:
            ranges.append([offset, offset, []])
        ranges[-1][1] = offset+length
        ranges[-1][2].append((offset, length, ids))
    return {"url": URL, "etag": ETAG, "metadata": metadata, "tiles": len(mask), "ranges": ranges}


def download(item, checks):
    start, stop, blocks = item
    raw = fetch(start, stop-start, checks.get(str(start)), blocks=blocks)
    return str(start), hashlib.sha256(raw).hexdigest()


def load_plan():
    path = CACHE / "plan.json"
    try:
        data = json.loads(path.read_bytes())
    except (FileNotFoundError, json.JSONDecodeError, UnicodeDecodeError):
        # Older versions could leave a truncated plan if interrupted.
        data = plan()
        tmp = path.with_suffix(".part")
        tmp.write_text(json.dumps(data, separators=(",", ":")), encoding="utf8")
        tmp.replace(path)
    if data["url"] != URL or data["etag"] != ETAG:
        raise ValueError("Plan refers to a different snapshot")
    return data


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--workers", type=int, choices=range(1, 7), default=5)
    args = parser.parse_args()
    CACHE.mkdir(parents=True, exist_ok=True)
    data = load_plan()
    ranges = data["ranges"]
    total = sum(b-a for a, b, _ in ranges)
    print(f"{data['tiles']} requested tiles, {len(ranges)} ranges, {total:,} bytes", flush=True)
    verified = CACHE / "checks.json"
    checks = json.loads(verified.read_bytes()) if verified.is_file() else {}
    done = 0
    with ThreadPoolExecutor(args.workers) as pool:
        jobs = {pool.submit(download, item, checks): item[1]-item[0] for item in ranges}
        for i, job in enumerate(as_completed(jobs), 1):
            key, digest = job.result()
            checks[key] = digest
            done += jobs[job]
            tmp = verified.with_suffix(".part")
            tmp.write_text(json.dumps(checks, sort_keys=True), encoding="utf8")
            tmp.replace(verified)
            if i % 10 == 0 or i == len(jobs):
                print(f"{i}/{len(jobs)} ranges, {done:,}/{total:,} bytes", flush=True)


if __name__ == "__main__":
    main()
