#!/usr/bin/env python3
"""Build standalone European and Russian rail data. Never touch Android assets."""

import argparse
from collections import Counter
from contextlib import closing
import csv
import json
import math
import sqlite3
import sys
import tempfile

if __package__:
    from . import check_eurasia_corridors as qa
    from .download_eurasia_limits import read_limits
    from .eurasia_extract import CACHE, PACKAGE, MODES, extract
    from .eurasia_graph import FREIGHT, contract_network
    from .eurasia_limits import directional, read_evidence, write_limits
    from .eurasia_names import aliases, assign_regions
    from .eurasia_places import place_names
    from .rebuild_db import create_new_db
else:
    import check_eurasia_corridors as qa
    from download_eurasia_limits import read_limits
    from eurasia_extract import CACHE, PACKAGE, MODES, extract
    from eurasia_graph import FREIGHT, contract_network
    from eurasia_limits import directional, read_evidence, write_limits
    from eurasia_names import aliases, assign_regions
    from eurasia_places import place_names
    from rebuild_db import create_new_db


LABEL = dict(rail="铁路", narrow_gauge="窄轨铁路", rack="齿轨铁路", light_rail="轻轨",
             subway="地铁", tram="有轨电车", monorail="单轨", funicular="缆索铁路")


def write_tsv(path, header, rows):
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream, delimiter="\t", lineterminator="\n")
        writer.writerow(header.split())
        writer.writerows(rows)


def save_db(path, stops, cities, edges, speeds):
    degree = Counter(i for e in edges for i in (e.a, e.b))
    if not degree:
        raise ValueError(f"No connected stations for {path}")

    def station_rows():
        for i in sorted(degree):
            s = stops[i]
            tier = 1 if degree[i] >= 5 else 2 if degree[i] >= 3 else 3
            yield (s.sid, s.name, s.zh or s.name, s.region or s.country, cities[i],
                   s.lat, s.lon, int(tier == 1), tier)

    def edge_rows():
        for e in edges:
            a, b = stops[e.a], stops[e.b]
            label = LABEL[e.mode] if e.line == e.mode else e.line
            state, limit, evidence = speeds[e.a, e.b]
            extra = "".join("+" + key for key in evidence.split("+") if key and key != "osm")
            yield a.sid, a.name, b.sid, b.name, label, e.km, f"osm_{e.mode}{extra}:{state}", limit

    create_new_db(path, "id name display_name province city lat lon is_major tier".split(),
                  station_rows(), "from_id from_name to_id to_name line distance_km source max_speed_kmh".split(),
                  edge_rows(), ((stops[e.a].sid, stops[e.b].sid, e.polyline) for e in edges))
    with closing(sqlite3.connect(path.as_uri() + "?mode=ro", uri=True)) as db:
        if db.execute("PRAGMA integrity_check").fetchall() != [("ok",)]:
            raise ValueError(f"Integrity check failed: {path}")
        for table, expected in (("stations", len(degree)), ("edges", len(edges)),
                                ("edge_geometries", len(edges))):
            if db.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0] != expected:
                raise ValueError(f"Incomplete table {table} in {path}")
    print(f"{path.name}: {len(degree)} stations, {len(edges)} edges", flush=True)


def excluded(s):
    if s.country == "ZZ":
        return "unassigned"
    if not s.name:
        return "unnamed"
    if FREIGHT.search(s.name):
        return "freight_name"
    if s.merged:
        return "merged"
    if not s.mode:
        return "no_nearby_track"
    return "isolated"


def reports(out, manifest, stops, edges, cities):
    (out / "sources.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n",
                                       encoding="utf-8", newline="\n")
    counts = Counter()
    for i, s in enumerate(stops):
        code = s.country
        counts[code, "records"] += 1
        if i in cities:
            counts[code, "stations"] += 1
            counts[code, s.mode] += 1
        else:
            counts[code, excluded(s)] += 1
    borders = []
    for e in edges:
        a, b = stops[e.a], stops[e.b]
        if a.country == b.country:
            counts[a.country, "domestic_edges"] += 1
        else:
            counts[a.country, "border_edges"] += 1
            counts[b.country, "border_edges"] += 1
            borders.append((a.country, b.country, a.sid, b.sid, a.name, b.name, e.mode, e.km))
    codes = sorted({c for r in manifest["regions"] for c in r["countries"]} | {s.country for s in stops})
    fields = ["records", "stations", "domestic_edges", "border_edges", *MODES, "merged",
              "unnamed", "freight_name", "no_nearby_track", "isolated", "unassigned"]
    write_tsv(out / "countries.tsv", "country " + " ".join(fields),
              ((code, *(counts[code, f] for f in fields)) for code in codes))
    write_tsv(out / "cross_border.tsv", "country_a country_b from_id to_id from_name to_name mode km",
              sorted(borders))
    write_tsv(out / "stations.tsv", "id country region nearby_place mode kind name zh en offset_m",
              ((s.sid, s.country, s.region, cities[i], s.mode, s.kind, s.name, s.zh, s.en, round(s.offset, 1))
               for i, s in enumerate(stops) if i in cities))
    write_tsv(out / "excluded.tsv", "id country name lat lon kind reason merged_into offset_m",
              ((s.sid, s.country, s.name, s.lat, s.lon, s.kind, excluded(s), s.merged,
                round(s.offset, 1) if math.isfinite(s.offset) else "")
               for i, s in enumerate(stops) if i not in cities))
    print(f"{len(borders)} cross-border pairs, {len(set(codes) - {'ZZ'})} codes in source, "
          f"{sum(bool(counts[c,'stations']) for c in codes)} with connected stations", flush=True)


def build(out, partial, offline):
    tracks, stops, manifest = extract(partial)
    assign_regions(stops, offline)
    aliases(stops, offline)
    limits = read_limits()
    extra, _ = read_evidence(PACKAGE)
    tagged = {wid for wid, raw in limits.items() if any(directional(raw, False))} | extra.keys()
    changes = []
    edges = contract_network(tracks, stops, tagged, changes)
    write_tsv(out / "parallel_tracks.tsv", "from_id to_id country_a country_b mode old_km new_km gap_m", changes)
    del tracks
    active = sorted({i for e in edges for i in (e.a, e.b)})
    members = [stops[i] for i in active]
    cities = dict(zip(active, place_names(members, offline), strict=True))
    print(f"{sum(bool(s.zh) for s in members)} zh, {sum(bool(s.en) for s in members)} en, "
          f"{sum(bool(s.region) for s in members)} regions, {sum(map(bool, cities.values()))} places", flush=True)
    reports(out, manifest, stops, edges, cities)
    speeds = write_limits(out, stops, edges, limits)
    (out / "speed_sources.json").write_bytes((CACHE / "limits/manifest.json").read_bytes())
    database = out / "rail_focus.db"
    save_db(database, stops, cities, edges, speeds)
    passed = qa.check_corridors(database, out / "corridor_checks.tsv")
    passed &= qa.check_trans_siberian(database, out / "trans_siberian_checks.tsv")
    if not partial:
        if not passed:
            raise ValueError("Route checks failed. Inspect the network with --partial.")
        save_db(out / "rail_focus_ru.db", stops, cities,
                [e for e in edges if stops[e.a].country == stops[e.b].country == "RU"], speeds)
        save_db(out / "rail_focus_europe_plus.db", stops, cities,
                [e for e in edges if "RU" not in (stops[e.a].country, stops[e.b].country)], speeds)
        save_db(out / "rail_focus_rail.db", stops, cities,
                [e for e in edges if e.mode in ("rail", "narrow_gauge", "rack")], speeds)


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--offline", action="store_true", help="Only use previously cached inputs")
    parser.add_argument("--partial", action="store_true", help="Preview available extracts in the cache only")
    args = parser.parse_args()
    target = CACHE / "preview" if args.partial else PACKAGE
    target.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=CACHE) as tmp:
        out = CACHE / tmp
        build(out, args.partial, args.offline)
        for path in out.iterdir():
            destination = CACHE / "ready" if path.name.startswith("rail_focus_") else target
            destination.mkdir(parents=True, exist_ok=True)
            path.replace(destination / path.name)


if __name__ == "__main__":
    main()
