#!/usr/bin/env python3
"""Download railway speed tags from the public QLever OpenStreetMap planet index.

© OpenStreetMap contributors, ODbL 1.0, https://www.openstreetmap.org/copyright
The SPARQL service at https://qlever.dev/osm-planet follows live OSM updates.
Keep the three CSV archives and manifest together to reproduce a given build.
Run without arguments to populate or verify the cache, --refresh for a new index.
"""

import argparse
import csv
import gzip
import hashlib
import io
import json
from pathlib import Path
import tempfile

import requests


CACHE = Path(__file__).resolve().parent / "osm_data/eur/limits"
MANIFEST = CACHE / "manifest.json"
API = "https://qlever.dev/api/osm-planet"
WAY = "https://www.openstreetmap.org/way/"
TAGS = ("maxspeed", "maxspeed:forward", "maxspeed:backward")


def _query(tag, count=False):
    fields = "(COUNT(?way) AS ?n) (COUNT(DISTINCT ?way) AS ?distinctWays)" if count else "?way ?rail ?speed"
    return ("PREFIX osmkey: <https://www.openstreetmap.org/wiki/Key:> "
            f"SELECT {fields} WHERE {{ ?way osmkey:railway ?rail ; osmkey:{tag} ?speed . "
            f'FILTER (STRSTARTS(STR(?way), "{WAY}")) }}')


def _filename(tag):
    return tag.replace(":", "_") + ".csv.gz"


def _index(session):
    response = session.get(API, params={"cmd": "stats"}, timeout=60)
    response.raise_for_status()
    return response.json()["name-index"]


def _csv(session, query):
    response = session.get(API, params={"query": query}, headers={"Accept": "text/csv"}, timeout=180)
    response.raise_for_status()
    return response


def _merge(limits, data, column, expected):
    # Reuse the common speed triples across millions of ways.
    values = {}
    with gzip.open(io.BytesIO(data), "rt", encoding="utf-8", newline="") as stream:
        rows = csv.reader(stream, strict=True)
        if next(rows, None) != ["way", "rail", "speed"]:
            raise ValueError(f"Unexpected CSV header for {TAGS[column]}")
        count = 0
        for uri, rail, speed in rows:
            if not uri.startswith(WAY) or not rail or not speed:
                raise ValueError(f"Invalid speed record for {uri}")
            way = int(uri[len(WAY):])
            old = limits.get(way, ("", "", ""))
            if way <= 0 or old[column]:
                raise ValueError(f"Invalid or duplicate way {way} in {TAGS[column]}")
            item = old[:column] + (speed,) + old[column + 1:]
            limits[way] = values.setdefault(item, item)
            count += 1
    if not count or count != expected:
        raise ValueError(f"Incomplete {TAGS[column]} results: {count} of {expected} ways")


def read_limits() -> dict[int, tuple[str, str, str]]:
    """Verify the local cache and return raw (maxspeed, forward, backward) per way."""
    manifest = json.loads(MANIFEST.read_bytes())
    limits = {}
    for column, tag in enumerate(TAGS):
        meta = manifest["files"][tag]
        path = CACHE / _filename(tag)
        data = path.read_bytes()
        if len(data) != meta["bytes"] or hashlib.sha256(data).hexdigest() != meta["sha256"]:
            raise ValueError(f"Checksum mismatch: {path}")
        _merge(limits, data, column, meta["rows"])
    if len(limits) != manifest["ways"]:
        raise ValueError("Inconsistent railway speed snapshot")
    return limits


def _save(index, files):
    manifest = {
        "source": "OpenStreetMap via QLever OSM Planet",
        "attribution": "© OpenStreetMap contributors",
        "license": "ODbL 1.0",
        "license_url": "https://www.openstreetmap.org/copyright",
        "endpoint": API,
        "index": index,
        "files": {},
    }
    limits = {}
    CACHE.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=CACHE) as temp:
        for column, tag in enumerate(TAGS):
            data, count, date = files[tag]
            _merge(limits, data, column, count)
            name = _filename(tag)
            manifest["files"][tag] = dict(file=name, rows=count, bytes=len(data), fetched=date,
                                         sha256=hashlib.sha256(data).hexdigest(), query=_query(tag))
            (Path(temp) / name).write_bytes(data)
        manifest["ways"] = len(limits)
        path = Path(temp) / MANIFEST.name
        path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
        for tag in TAGS:
            name = _filename(tag)
            (Path(temp) / name).replace(CACHE / name)
        path.replace(MANIFEST)
    return limits


def download(refresh=False):
    if MANIFEST.exists() and not refresh:
        return read_limits()
    files = {}
    with requests.Session() as session:
        session.headers["User-Agent"] = "RailFocus railway speed extract"
        index = _index(session)
        for tag in TAGS:
            stats = _csv(session, _query(tag, count=True))
            row, = csv.DictReader(io.StringIO(stats.content.decode("utf-8")))
            count = int(row["n"])
            if count <= 0 or count != int(row["distinctWays"]):
                raise ValueError(f"Unexpected way count for {tag}")
            print(f"Downloading {tag} for {count:,} ways", flush=True)
            response = _csv(session, _query(tag))
            files[tag] = gzip.compress(response.content, compresslevel=5, mtime=0), count, response.headers["Date"]
        if index != _index(session):
            raise ValueError("QLever updated during download. Retry for a consistent snapshot.")
    return _save(index, files)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--refresh", action="store_true", help="Replace cached data with a new QLever snapshot")
    args = parser.parse_args()
    print(f"{len(download(args.refresh)):,} OSM railway ways with speed tags")
