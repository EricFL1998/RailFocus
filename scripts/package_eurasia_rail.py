#!/usr/bin/env python3
"""Write a data ZIP and an optional offline rebuild kit. No network calls."""

import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED, ZIP_STORED


ROOT = Path(__file__).resolve().parents[1]
PACKAGE = ROOT / "RailDataSet/eur"
CACHE = ROOT / "scripts/osm_data/eur"


def pack(name, paths):
    target = CACHE / f"RailFocus-Europe-Russia-{name}.zip"
    tmp = target.with_suffix(".part")
    sums = []
    with ZipFile(tmp, "w") as archive:
        for path in sorted(paths):
            data = path.read_bytes()
            key = path.relative_to(ROOT).as_posix()
            sums.append(f"{hashlib.sha256(data).hexdigest()}  {key}\n")
            info = ZipInfo(key)
            archive.writestr(info, data, ZIP_STORED if path.suffix == ".zip" else ZIP_DEFLATED)
        archive.writestr(ZipInfo("SHA256SUMS"), "".join(sums).encode("utf-8"))
    with ZipFile(tmp) as archive:
        bad = archive.testzip()
        if bad:
            raise ValueError(f"Corrupt member: {bad}")
    tmp.replace(target)
    print(f"{target} ({target.stat().st_size:,} bytes), {len(sums)} checked files")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--offline-kit", action="store_true", help="Also bundle all pinned build inputs")
    args = parser.parse_args()
    manifest = json.loads((PACKAGE / "sources.json").read_bytes())
    if manifest["missing"] or manifest["errors"]:
        raise ValueError("Incomplete source material")
    name = "20" + manifest["snapshot"]
    common = [PACKAGE / path for path in (
        "README.md", "sources.json", "trans_siberian.tsv", "corridors.tsv",
        "additional_limits.tsv", "additional_sources.json", "ru_limits.tsv",
        "ru_network_ceilings.tsv", "era_candidates.tsv", "speed_signs.tsv")]
    common.append(ROOT / "RailDataSet/maps/README.md")
    checks = [ROOT / "scripts" / path for path in (
        "check_edges.py", "check_eurasia_corridors.py", "test_eurasia_rail.py", "test_eurasia_corridors.py",
        "test_eurasia_limits.py", "eurasia_limits.py")]
    data = [PACKAGE / path for path in ("rail_focus.db", "countries.tsv", "cross_border.tsv",
            "stations.tsv", "excluded.tsv", "corridor_checks.tsv", "trans_siberian_checks.tsv",
            "edge_speeds.tsv", "speed_sections.tsv.gz", "speed_sources.json",
            "speed_coverage.tsv", "line_speeds.tsv", "parallel_tracks.tsv")]
    subsets = [CACHE / "ready" / path for path in
               ("rail_focus_ru.db", "rail_focus_europe_plus.db", "rail_focus_rail.db")]
    pack(name, common + checks + data + subsets)
    if args.offline_kit:
        scripts = [ROOT / "scripts" / path for path in (
            "download_eurasia_rail.py", "requirements-eurasia.txt", "build_eurasia_rail.py",
            "download_eurasia_limits.py", "build_speed_supplements.py", "eurasia_ru_limits.py",
            "eurasia_south_limits.py", "eurasia_signals.py",
            "eurasia_extract.py", "eurasia_graph.py", "eurasia_names.py", "eurasia_places.py",
            "eurasia_regions.py", "test_eurasia_topology.py", "package_eurasia_rail.py",
            "rebuild_db.py", "rail_polyline.py")]
        inputs = [CACHE / path for path in ("sources/manifest.json", "geofabrik-index.json",
                  "rail_stops.parquet", "places/cities500-20261220.zip",
                  "limits/manifest.json", "limits/maxspeed.csv.gz", "limits/maxspeed_forward.csv.gz",
                  "limits/maxspeed_backward.csv.gz",
                  "north_limits/fi.geojson.gz", "south_limits/sncf.geojson.gz",
                  "south_limits/era-v10.tsv.gz", "ru_limits/ru_way_geom.csv",
                  "ru_limits/ru_way_tags.csv", "signals.csv.gz",
                  "regions/osm-countries-0-00001.geojson.gz",
                  "regions/ne_10m_admin_1_states_provinces.geojson",
                  "regions/geoBoundaries-VAT-ADM0.geojson")]
        if json.loads(inputs[0].read_bytes()) != manifest:
            raise ValueError("Input manifest does not match the finished dataset")
        for region in manifest["regions"]:
            path = CACHE / "sources" / region["file"]
            if hashlib.sha256(path.read_bytes()).hexdigest() != region["sha256"]:
                raise ValueError(f"Checksum mismatch: {path}")
            inputs.append(path)
        pack(name + "-sources", common + checks + scripts + inputs)


if __name__ == "__main__":
    main()
