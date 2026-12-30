"""Keep OSM railway speed limits and their direction alongside the Room graph."""

from collections import Counter, defaultdict
import csv
from functools import lru_cache
import gzip
import io
from pathlib import Path
import re


# Only for the pre-existing integer, non-null simulation field when no
# numeric limit is available. Never write these to the measured limit columns.
SIMULATION = dict(rail=120, narrow_gauge=70, rack=25, light_rail=70, subway=80,
                  tram=40, monorail=60, funicular=20)
EMPTY = ("", "", "")
NUMBER = re.compile(r"([0-9]+(?:[.,][0-9]+)?)\s*(mph|km/h|kmh|kph)?", re.I)


@lru_cache(None)
def kmh(raw):
    match = NUMBER.fullmatch(raw.strip())
    if not match:
        return None
    value = float(match[1].replace(",", "."))
    if (match[2] or "").lower() == "mph":
        value *= 1.609344
    return round(value, 6) if 0 < value <= 500 else None


def directional(raw, reverse):
    general, forward, backward = raw
    # A non-numeric directional override (e.g. "unknown") should stay
    # unknown even if the other direction has a usable number.
    a = kmh(forward or general)
    b = kmh(backward or general)
    return (b, a) if reverse else (a, b)


def read_evidence(root):
    with (root / "additional_limits.tsv").open(encoding="utf8", newline="") as f:
        values = {}
        for r in csv.DictReader(f, delimiter="\t"):
            way, cap, source = int(r["osm_way"]), kmh(r["kmh"]), r["source"]
            if not cap or source not in ("sncf_nominal", "fintraffic") or way in values:
                raise ValueError(f"Invalid additional limit: {r}")
            values[way] = cap, source
    with (root / "ru_limits.tsv").open(encoding="utf8", newline="") as f:
        historical = {int(r["osm_way"]): r["kmh"] for r in csv.DictReader(f, delimiter="\t")}
    return values, historical


def profile(edge, limits, writer, a, b, additional, historical):
    offset = edge.lead_m
    both = either = 0.0
    peak_a = peak_b = 0
    evidence = set()
    complete = True
    for way, metres in edge.sections:
        raw = limits.get(abs(way), EMPTY)
        forward, backward = directional(raw, way < 0)
        origin = ""
        if forward or backward:
            origin = "osm"
        elif raw == EMPTY and abs(way) in additional:
            forward, origin = additional[abs(way)]
            backward = forward
        if origin:
            evidence.add(origin)
        if forward and backward:
            both += metres
        else:
            complete = False
        if forward or backward:
            either += metres
        peak_a = max(peak_a, forward or 0)
        peak_b = max(peak_b, backward or 0)
        writer.writerow((a, b, round(offset, 3), round(offset + metres, 3), abs(way),
                         "-" if way < 0 else "+", *raw, forward, backward,
                         origin, historical.get(abs(way))))
        offset += metres
    total = offset - edge.lead_m
    peak = max(peak_a, peak_b)
    state = "complete" if complete else "partial" if peak else "unknown"
    simulation = max(1, round(peak)) if peak else SIMULATION[edge.mode]
    return (state, peak_a or None, peak_b or None, peak or None, simulation,
            round(total, 3), round(either, 3), round(both, 3), "+".join(sorted(evidence)))


def write_limits(out, stops, edges, limits):
    result, counts = {}, Counter()
    additional, historical = read_evidence(Path(__file__).resolve().parents[1] / "RailDataSet/eur")
    coverage, lines = defaultdict(Counter), defaultdict(Counter)
    with (out / "speed_sections.tsv.gz").open("wb") as dest, \
            gzip.GzipFile(filename="", fileobj=dest, mode="wb", compresslevel=5, mtime=0) as archive, \
            io.TextIOWrapper(archive, encoding="utf-8", newline="") as stream, \
            (out / "edge_speeds.tsv").open("w", encoding="utf-8", newline="") as summary:
        segments = csv.writer(stream, delimiter="\t", lineterminator="\n")
        segments.writerow(("from_id to_id start_m end_m osm_way traversal maxspeed "
                           "maxspeed:forward maxspeed:backward from_to_kmh to_from_kmh "
                           "limit_source historical_kmh").split())
        table = csv.writer(summary, delimiter="\t", lineterminator="\n")
        table.writerow(("from_id to_id country_a country_b from_name to_name line mode coverage from_to_peak_kmh to_from_peak_kmh "
                        "known_peak_kmh simulation_kmh track_m covered_one_or_both_m covered_both_m sources").split())
        for e in edges:
            a, b = stops[e.a], stops[e.b]
            details = profile(e, limits, segments, a.sid, b.sid, additional, historical)
            table.writerow((a.sid, b.sid, a.country, b.country, a.name, b.name,
                            "" if e.line == e.mode else e.line, e.mode, *details))
            result[e.a, e.b] = details[0], details[4], details[8]
            counts[details[0]] += 1
            scope = "-".join(sorted({a.country, b.country}))
            groups = [coverage[scope]]
            if e.line != e.mode:
                groups.append(lines[scope, e.mode, e.line])
            for group in groups:
                group[details[0]] += 1
                group["peak"] = max(group["peak"], details[3] or 0)
    for name, fields, groups in (("speed_coverage", ["countries"], coverage),
                                 ("line_speeds", ["countries", "mode", "line"], lines)):
        with (out / f"{name}.tsv").open("w", encoding="utf-8", newline="") as stream:
            table = csv.writer(stream, delimiter="\t", lineterminator="\n")
            table.writerow([*fields, "known_peak_kmh", "complete", "partial", "unknown"])
            for key, group in sorted(groups.items()):
                parts = (key,) if isinstance(key, str) else key
                table.writerow((*parts, group["peak"] or None, group["complete"],
                                group["partial"], group["unknown"]))
    print(f"Rail speed profiles: {dict(counts)}", flush=True)
    return result
