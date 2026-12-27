#!/usr/bin/env python3
"""Refresh RailDataSet/jp/municipalities.tsv using Shapely 2 and MLIT N03.

Run build_japan_rail.py to export station_groups.tsv first. Download the N03
archive below into scripts/osm_data/jp/ before running this optional refresh.
Source: 国土交通省 国土数値情報（行政区域データ）2026-01-01.
"""

import csv
import hashlib
import json
import zipfile
from collections import defaultdict
from pathlib import Path

import shapely


ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / "scripts/osm_data/jp"
PACKAGE = ROOT / "RailDataSet/jp"
URL = "https://nlftp.mlit.go.jp/ksj/gml/data/N03/N03-2026/N03-20260101_GML.zip"
SHA256 = "1f714fca019e22e6f84012dba420384fc7b49c6ad8bd0a867ab1cfb593a78477"


def read_tsv(path):
    with path.open(encoding="utf-8", newline="") as stream:
        return list(csv.DictReader(stream, delimiter="\t"))


def match_boundaries(stations, archive):
    # Index the much smaller set of stations. N03 has one GeoJSON Feature per
    # line, so the 580 MB nationwide layer never has to be held in memory.
    points = shapely.points([(float(s["lon"]), float(s["lat"])) for s in stations])
    tree = shapely.STRtree(points)
    matches = defaultdict(set)
    with archive.open("N03-20260101.geojson") as layer:
        for line in layer:
            if not line.startswith(b'{ "type": "Feature"'):
                continue
            feature = line.rstrip(b", \r\n")
            indices = tree.query(shapely.from_geojson(feature), predicate="covers")
            if not len(indices):
                continue
            p = json.loads(feature)["properties"]
            # N03_004 includes Tokyo's special wards. N03_005 would subdivide
            # designated cities such as Osaka into administrative wards.
            for idx in indices:
                matches[stations[idx]["id"]].add((p["N03_001"], p["N03_004"]))
    return matches


def resolve(stations, matches, reviewed):
    # The monorail platform midpoint lies outside the land polygons.
    # https://www.tokyo-monorail.co.jp/sc/guidance/ooikeiba/index.html
    addresses = {"JP-004251": ("大井競馬場前", "東京都", "品川区")}
    for row in reviewed:
        addresses["JP-" + row["group_code"]] = row["name_ja"], row["prefecture"], row["city"]

    areas = {}
    for row in stations:
        sid, name = row["id"], row["name"]
        if sid in areas:
            raise ValueError(f"Duplicate station group: {sid}")
        if sid in addresses:
            expected, prefecture, city = addresses.pop(sid)
            if name != expected:
                raise ValueError(f"Check station address: {sid} {name} != {expected}")
        else:
            candidates = matches.get(sid, set())
            if len(candidates) != 1:
                raise ValueError(f"Check N03 boundaries: {sid} {name} {candidates}")
            prefecture, city = next(iter(candidates))
        if not prefecture or not city:
            raise ValueError(f"Incomplete N03 municipality: {sid} {name}")
        areas[sid] = prefecture, city
    if addresses:
        raise ValueError(f"Missing station groups: {sorted(addresses)}")
    return areas


def build():
    path = CACHE / URL.rsplit("/", 1)[1]
    if not path.exists():
        raise FileNotFoundError(f"Download {URL} to {path}")
    checksum = hashlib.sha256()
    with path.open("rb") as archive:
        for block in iter(lambda: archive.read(1024 * 1024), b""):
            checksum.update(block)
    if checksum.hexdigest() != SHA256:
        raise ValueError(f"Unexpected N03 checksum: {path}")

    stations = read_tsv(CACHE / "station_groups.tsv")
    with zipfile.ZipFile(path) as archive:
        matches = match_boundaries(stations, archive)
    areas = resolve(stations, matches, read_tsv(PACKAGE / "stations.tsv"))
    with (PACKAGE / "municipalities.tsv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream, delimiter="\t", lineterminator="\n")
        writer.writerow(["id", "prefecture", "city"])
        writer.writerows((sid, *areas[sid]) for sid in sorted(areas))
    print(f"{len(areas)} stations, {len(matches)} matched by N03, "
          f"{len(set(areas.values()))} municipalities in "
          f"{len({p for p, _ in areas.values()})} prefectures")


if __name__ == "__main__":
    build()
