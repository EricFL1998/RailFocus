#!/usr/bin/env python3
"""Fetch just the rail and transport layers of Geofabrik's regional shape files.

Data copyright OpenStreetMap contributors, ODbL 1.0, via https://download.geofabrik.de/.
Python 3.10+ and requests. Re-run to resume verified files. Keep the cache:
Geofabrik retires old snapshots, and mixing dates would corrupt border joins.
"""

import argparse
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor, as_completed
import hashlib
import io
import json
from pathlib import Path
import re
import struct
import threading
import time
import zipfile
import zlib

import requests


BASE = Path(__file__).resolve().parent / "osm_data/eur"
OUT = BASE / "sources"
INDEX = BASE / "geofabrik-index.json"
MANIFEST = OUT / "manifest.json"
SNAPSHOT = "261225"
INDEX_URL = "https://download.geofabrik.de/index-v1.json"
USER_AGENT = "RailFocus/1.0 (offline railway data builder)"
LAYERS = ("railways", "transport", "transport_a")
SUFFIXES = ("cpg", "dbf", "prj", "shp", "shx")
MEMBERS = {f"gis_osm_{layer}_free_1.{ext}" for layer in LAYERS for ext in SUFFIXES}
SESSION = threading.local()


def regions():
    if not INDEX.exists():
        response = requests.get(INDEX_URL, headers={"User-Agent": USER_AGENT}, timeout=120)
        response.raise_for_status()
        response.json()
        tmp = INDEX.with_suffix(".part")
        tmp.write_bytes(response.content)
        tmp.replace(INDEX)
    properties = {}
    children = defaultdict(list)
    for feature in json.loads(INDEX.read_bytes())["features"]:
        p = feature["properties"]
        properties[p["id"]] = p
        children[p.get("parent")].append(p["id"])
    overrides = {
        "azores": ["PT"], "guernsey-jersey": ["GG", "JE"], "isle-of-man": ["IM"],
        "ireland-and-northern-ireland": ["IE", "GB"], "kosovo": ["XK"],
        "centro": ["IT", "VA"], "nord-est": ["IT", "SM"], "andalucia": ["ES", "GI"],
        "crimean-fed-district": ["UA"],
    }
    # Avoid nested extracts where a single archive already covers the area.
    exclude = {"alps", "britain-and-ireland", "dach", "great-britain", "bermuda",
               "falklands", "guadeloupe", "guyane", "martinique", "mayotte", "reunion",
               "ceuta", "melilla"}

    def visit(area, countries):
        if area in exclude:
            return
        p = properties[area]
        countries = overrides.get(area, countries or p.get("iso3166-1:alpha2"))
        url = p["urls"].get("shp")
        if url:
            if not countries or not re.fullmatch(r"[a-z0-9-]+", area):
                raise ValueError(f"Unexpected region code: {area}")
            if not url.startswith("https://download.geofabrik.de/") or "-latest-" not in url:
                raise ValueError(f"Unexpected source URL: {url}")
            yield dict(id=area, country=countries[0], countries=countries,
                       url=url.replace("-latest-", f"-{SNAPSHOT}-"), file=f"{area}.zip")
        else:
            if not children[area]:
                raise ValueError(f"No shapes or subregions for {area}")
            for child in children[area]:
                yield from visit(child, countries)

    for area in ["russia", "kazakhstan", "armenia", "azerbaijan", *children["europe"]]:
        yield from visit(area, None)


def fetch(url, span):
    if not hasattr(SESSION, "http"):
        SESSION.http = requests.Session()
        SESSION.http.headers.update({"User-Agent": USER_AGENT, "Accept-Encoding": "identity"})
    for attempt in range(4):
        try:
            with SESSION.http.get(url, headers={"Range": "bytes=" + span},
                                  timeout=(15, 75), stream=True) as response:
                response.raise_for_status()
                match = re.fullmatch(r"bytes (\d+)-(\d+)/(\d+)", response.headers.get("Content-Range", ""))
                if response.status_code != 206 or not match:
                    raise ValueError(f"Expected partial content, got {response.status_code}")
                start, end, total = map(int, match.groups())
                if span.startswith("-"):
                    expected = max(0, total - int(span[1:])), total - 1
                else:
                    expected = tuple(map(int, span.split("-")))
                if (start, end) != expected:
                    raise ValueError(f"Range mismatch {match.group()} for {span}")
                data = response.content
                if len(data) != end - start + 1:
                    raise ValueError("Truncated range")
                return start, data
        except (ValueError, requests.RequestException) as err:
            if attempt == 3:
                raise
            delay = 2 ** attempt
            if isinstance(err, requests.HTTPError):
                status = err.response.status_code
                if status < 500 and status not in (408, 429):
                    raise
                retry_after = err.response.headers.get("Retry-After")
                if retry_after:
                    # Leave long or date-based deferrals for a later run.
                    if not retry_after.isdecimal() or int(retry_after) > 120:
                        raise
                    delay = max(delay, int(retry_after))
                elif status == 429:
                    delay *= 30
            print(f"Retry {attempt+1} {url.split('/')[-1]} {span}: {err}", flush=True)
            time.sleep(delay)


def extract(url):
    # Central directory offsets in ZipFile(tail) are relative to the tail.
    start, tail = fetch(url, "-65536")
    with zipfile.ZipFile(io.BytesIO(tail)) as archive:
        entries = sorted(archive.infolist(), key=lambda info: info.header_offset)
        directory = start + archive.start_dir
    spans = []
    for index, item in enumerate(entries):
        if item.filename not in MEMBERS:
            continue
        first = start + item.header_offset
        stop = start + entries[index + 1].header_offset if index + 1 < len(entries) else directory
        if spans and first - spans[-1][1] < 65536:
            spans[-1][1] = stop
            spans[-1][2].append(item)
        else:
            spans.append([first, stop, [item]])
    result = {}
    for first, stop, items in spans:
        if first >= start:
            buf = tail[first - start:stop - start]
        else:
            _, buf = fetch(url, f"{first}-{stop - 1}")
        for item in items:
            pos = start + item.header_offset - first
            if buf[pos:pos+4] != b"PK\x03\x04":
                raise ValueError(f"Invalid local header for {item.filename}")
            n, e = struct.unpack_from("<HH", buf, pos + 26)
            offset = pos + 30 + n + e
            data = buf[offset:offset + item.compress_size]
            if item.compress_type == zipfile.ZIP_DEFLATED:
                data = zlib.decompress(data, -15)
            if len(data) != item.file_size or zlib.crc32(data) != item.CRC:
                raise ValueError(f"Invalid length or CRC for {item.filename}")
            result[item.filename] = data
    if not MEMBERS.issubset(result):
        raise ValueError(f"Missing members: {sorted(MEMBERS - result.keys())}")
    return result


def download(region, cached):
    target = OUT / region["file"]
    if (cached and cached["url"] == region["url"] and target.exists()
            and hashlib.sha256(target.read_bytes()).hexdigest() == cached["sha256"]):
        return {**cached, **region}
    result = extract(region["url"])
    tmp = target.with_suffix(".part")
    with zipfile.ZipFile(tmp, "w") as archive:
        for name, data in sorted(result.items()):
            archive.writestr(zipfile.ZipInfo(name), data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=3)
    tmp.replace(target)
    counts = {name: struct.unpack_from("<I", result[f"gis_osm_{name}_free_1.dbf"], 4)[0]
              for name in LAYERS}
    return {**region, "sha256": hashlib.sha256(target.read_bytes()).hexdigest(),
            "bytes": target.stat().st_size, "counts": counts}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--workers", type=int, default=5, choices=range(1, 7))
    parser.add_argument("--regions", nargs="+", help="Only fetch these Geofabrik IDs")
    args = parser.parse_args()
    OUT.mkdir(parents=True, exist_ok=True)
    jobs = {r["id"]: r for r in regions()}
    keys = sorted(set(args.regions)) if args.regions else list(jobs)
    unknown = set(keys) - jobs.keys()
    if unknown:
        parser.error(f"Unknown Geofabrik IDs: {sorted(unknown)}")
    previous = json.loads(MANIFEST.read_bytes())["regions"] if MANIFEST.exists() else []
    done = {r["id"]: {**r, **jobs[r["id"]]} for r in previous
            if r["id"] in jobs and r["url"] == jobs[r["id"]]["url"]}
    errors = {}
    with ThreadPoolExecutor(args.workers) as pool:
        futures = {pool.submit(download, jobs[k], done.get(k)): k for k in keys}
        for future in as_completed(futures):
            k = futures[future]
            try:
                result = future.result()
                done[k] = result
                print(f"{len(done)}/{len(jobs)} {k}: {result['counts']}", flush=True)
            except Exception as exc:
                errors[k] = str(exc)
                done.pop(k, None)
                print(f"Failed {k}: {exc}", flush=True)
            manifest = {"snapshot": SNAPSHOT, "attribution": "© OpenStreetMap contributors, Geofabrik",
                        "license": "https://www.openstreetmap.org/copyright",
                        "regions": [done[key] for key in sorted(done)],
                        "missing": sorted(jobs.keys() - done.keys()), "errors": errors}
            tmp = MANIFEST.with_suffix(".part")
            tmp.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf8")
            tmp.replace(MANIFEST)
    if errors:
        raise SystemExit(f"Failed regions: {sorted(errors)}")


if __name__ == "__main__":
    main()
