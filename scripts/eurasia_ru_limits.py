"""Verify the historical station-track limits in RailDataSet/eur/ru_limits.tsv.

The municipal planning report (PDF p. 13, printed p. 12) quotes Northern
Railway order СЕВ-251 of 25 September 2017. It identifies the passenger
limits on one through track and both receiving tracks at Тесовка. It does
not establish the current limits or the maxima on the adjoining open line.
Track geometry and tags © OpenStreetMap contributors, ODbL, via QLever.
"""

import argparse
import csv
import gzip
import hashlib
from pathlib import Path

import requests


CACHE = Path(__file__).resolve().parent / "osm_data/eur/ru_limits"
PACKAGE = Path(__file__).resolve().parents[1] / "RailDataSet/eur"
PDF = "https://www.onegaland.ru/about/gorodskaya-sreda/%2B7976%2006-7976%2006-1%2018-129-028-%D0%9F%D0%971.pdf"
PDF_SHA = "4b6a90c258948c0d3b29010191221601b335b1b286d679b317d3cba234b35fa5"
TRACKS = {"1242977991": "100", "260274229": "40", "260274230": "40"}
STATION = "EU-N2657489512"


def source(name, url, offline, params=None):
    path = CACHE / name
    if not path.exists():
        if offline:
            raise FileNotFoundError(path)
        response = requests.get(url, params=params, headers={"Accept": "text/csv" if params else "application/pdf"},
                                timeout=120)
        response.raise_for_status()
        if not params and hashlib.sha256(response.content).hexdigest() != PDF_SHA:
            raise ValueError("Unexpected planning report checksum")
        CACHE.mkdir(parents=True, exist_ok=True)
        path.write_bytes(response.content)
    return path.read_bytes()


def query(name, select, where, offline):
    ways = " ".join("osmway:" + way for way in TRACKS)
    sparql = ("PREFIX geo: <http://www.opengis.net/ont/geosparql#> "
              "PREFIX osmway: <https://www.openstreetmap.org/way/> "
              f"SELECT ?way {select} WHERE {{ VALUES ?way {{ {ways} }} {where} }}")
    data = source(name, "https://qlever.dev/api/osm-planet", offline, {"query": sparql})
    for row in csv.DictReader(data.decode("utf-8").splitlines()):
        way = row["way"].rsplit("/", 1)[1]
        if way in TRACKS:
            yield way, row


def validate(offline=False):
    if hashlib.sha256(source("onega.pdf", PDF, offline)).hexdigest() != PDF_SHA:
        raise ValueError("Unexpected planning report checksum")
    with (PACKAGE / "ru_limits.tsv").open(encoding="utf-8", newline="") as data:
        records = list(csv.DictReader(data, delimiter="\t"))
    if len(records) != len(TRACKS) or {r["osm_way"]: r["kmh"] for r in records} != TRACKS:
        raise ValueError("Historical limits do not match the transcribed order")
    for r in records:
        if (r["station_id"] != STATION or r["order_date"] != "2017-09-25" or
                r["source"] != PDF + "#page=13" or r["applicability"] != "historical_station_track_current_status_unverified"):
            raise ValueError(f"Check provenance for way {r['osm_way']}")

    tags = {way: {} for way in TRACKS}
    for way, item in query("ru_way_tags.csv", "?key ?value",
                           '?way ?key ?value . FILTER(STRSTARTS(STR(?key),"https://www.openstreetmap.org/wiki/Key:"))',
                           offline):
        tags[way][item["key"].split("Key:")[-1]] = item["value"]
    for way, values in tags.items():
        main = values.get("usage") == "main" and values.get("railway:track_ref") == "1"
        if values.get("railway") != "rail" or not (main if TRACKS[way] == "100" else values.get("service") == "siding"):
            raise ValueError(f"Check track role for way {way}")

    # Check every vertex against the outer station switches. The two long
    # approaches (544630035 and 1242977992) extend outside this area.
    checked = set()
    for way, item in query("ru_way_geom.csv", "?geom", "?way geo:hasGeometry/geo:asWKT ?geom .", offline):
        coords = item["geom"].removeprefix("LINESTRING(").removesuffix(")").split(",")
        for point in coords:
            lon, lat = map(float, point.split())
            if not (38.7594 <= lon <= 38.7764 and 63.8086 <= lat <= 63.8153):
                raise ValueError(f"Way {way} leaves the station")
        checked.add(way)
    if checked != set(TRACKS):
        raise ValueError("Missing station geometry")
    with gzip.open(PACKAGE / "speed_sections.tsv.gz", "rt", encoding="utf-8", newline="") as data:
        seen = {r["osm_way"] for r in csv.DictReader(data, delimiter="\t")
                if STATION in (r["from_id"], r["to_id"])}
    if not seen.issuperset(TRACKS):
        raise ValueError(f"Missing station ways in network: {set(TRACKS) - seen}")
    print(f"Verified {len(TRACKS)} historical station tracks at {STATION}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--offline", action="store_true", help="Use only cached evidence")
    validate(parser.parse_args().offline)
