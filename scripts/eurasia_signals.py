"""Match static OSM speed boards to the exact paths in the European rail pack.

Direction is relative to from_id -> to_id. Offset is always measured from
from_id, including the initial platform link. A board is a point observation,
never a speed for the way, the section, or the station pair.

Input: © OpenStreetMap contributors, ODbL via https://qlever.dev/osm-planet
and Geofabrik. Run after creating edge_speeds.tsv and speed_sections.tsv.gz.
"""

from collections import Counter, defaultdict
import csv
from dataclasses import dataclass
import gzip
import hashlib
from itertools import groupby
import json
import math
from pathlib import Path
import re
import zipfile

import numpy as np

if __package__:
    from .eurasia_extract import CACHE, PACKAGE, way_features
else:
    from eurasia_extract import CACHE, PACKAGE, way_features


SIGNALS = CACHE / "signals.csv.gz"
SIGNAL_SHA256 = "e70221d434b4a592c6e458783b8d6abfdad175e222d1b97a17652ab4a6a0ce02"
METRES = 111195.08  # same local metric as eurasia_graph.approaches
RAIL = {"rail", "narrow_gauge"}
URBAN = {"tram", "light_rail", "subway"}
BOSTRAB = "https://www.gesetze-im-internet.de/strabbo_1987/anlage_4.html"
# All of these are numeric boards. Exclude light aspects, advance warnings,
# temporary restrictions, releases, and boards conditional on rolling stock.
# OSM records the full km/h value even if the board only displays its tens.
RULES = {
    "DE-ESO:lf7": ("DE", RAIL, "https://www.dbinfrago.com/resource/blob/13699534/"
                   "f8aa2f00d7c281a066d7846bbeb1e41a/Ril-301-INB-2027-data.pdf#page=68"),
    "DE-BOStrab:g2a": ("DE", URBAN, BOSTRAB),
    "DE-BOStrab:g4": ("DE", URBAN, BOSTRAB),
    "AT-V2:geschwindigkeitstafel": ("AT", RAIL, "https://ris.bka.gv.at/NormDokument.wxe?"
                                    "Abfrage=Bundesnormen&Anlage=5&Artikel=&Gesetzesnummer=20006077&Paragraf=&Uebergangsrecht="),
    "NL:314": ("NL", RAIL, "https://zoek.officielebekendmakingen.nl/stcrt-2022-28278.html"),
    "PL-PKP:w27a": ("PL", RAIL, "https://www.plk-sa.pl/fileadmin/Menu/Nasze_otoczenie/"
                    "Akty_prawne/Instrukcje/Ie/Ie-1/Ie-1_obowiazuje_od_2026-01-17__uz_1041_25__WCAG.pdf#page=159"),
}
HEADER = ("from_id to_id direction offset_m country osm_node osm_way signal_type signal_direction "
          "lat lon speed_kmh way_direction_kmh comparison node_url way_url rule_url").split()


@dataclass(frozen=True)
class Vertex:
    way: int
    index: int
    last: int
    along: float
    length: float


def boards(path):
    if hashlib.sha256(path.read_bytes()).hexdigest() != SIGNAL_SHA256:
        raise ValueError("Unverified QLever signal snapshot")
    result, seen = {}, set()
    with gzip.open(path, "rt", encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            point = re.fullmatch(r"POINT\((-?[0-9]+\.[0-9]{1,7}) (-?[0-9]+\.[0-9]{1,7})\)", row["point"])
            if not point:
                continue
            xy = tuple(round(float(v) * 1e7) for v in point.groups())
            if xy in seen:
                result.pop(xy, None)  # several distinct signals at a single coordinate
                continue
            seen.add(xy)
            if row["kind"] not in RULES or row["direction"] not in ("forward", "backward"):
                continue
            if not re.fullmatch(r"[1-9][0-9]{0,2}", row["speed"]) or int(row["speed"]) > 250:
                continue
            if not re.fullmatch(r"https://www.openstreetmap.org/node/[0-9]+", row["id"]):
                raise ValueError(f"Unrecognized node: {row['id']}")
            result[xy] = row
    return result


def sign_vertices(signs, regions):
    """Join on both OSM coordinates at 1e-7 degrees, never via a nearby track."""
    countries = {country for country, _, _ in RULES.values()}
    found = defaultdict(set)
    for region in regions:
        if region["country"] not in countries:
            continue
        path = CACHE / "sources" / region["file"]
        if hashlib.sha256(path.read_bytes()).hexdigest() != region["sha256"]:
            raise ValueError(f"Rail source checksum mismatch: {path}")
        with zipfile.ZipFile(path) as archive:
            tracks = way_features(archive)
        if not tracks:
            continue
        coords = np.rint(tracks.xy * 1e7).astype(np.int64)
        starts = np.r_[0, np.cumsum(tracks.counts)]
        for i, xy in enumerate(zip(coords[:, 0], coords[:, 1])):
            if xy not in signs:
                continue
            j = np.searchsorted(starts, i, side="right") - 1
            path_xy = tracks.xy[starts[j]:starts[j + 1]]
            delta = np.diff(path_xy, axis=0)
            delta[:, 0] *= np.cos(np.radians((path_xy[:-1, 1] + path_xy[1:, 1]) / 2))
            lengths = np.r_[0, np.cumsum(np.hypot(delta[:, 0], delta[:, 1]))] * METRES
            index = int(i - starts[j])
            found[xy].add(Vertex(int(tracks.osm[j]), index, len(path_xy) - 1,
                                 float(lengths[index]), float(lengths[-1])))
    return found


def bindings(signs, found):
    """Only use unambiguous interior nodes and consistently oriented way splits."""
    result = defaultdict(list)
    for xy, vertices in found.items():
        sign = signs[xy]
        if len(vertices) == 1:
            v, = vertices
            if 0 < v.index < v.last:
                result[v.way].append((xy, sign, v, None))
        elif len(vertices) == 2:
            first, second = sorted(vertices, key=lambda v: v.index, reverse=True)
            if first.way == second.way or first.index != first.last or second.index != 0:
                continue
            # The applicable way lies immediately beyond the board in its
            # signed direction. Also require the edge to traverse the other way.
            incoming, outgoing = (first, second) if sign["direction"] == "forward" else (second, first)
            result[outgoing.way].append((xy, sign, outgoing, incoming.way))
    return result


def observations(edge, parts, by_way):
    for i, part in enumerate(parts):
        way = int(part["osm_way"])
        for xy, sign, vertex, incoming in by_way.get(way, ()):
            country, modes, rule = RULES[sign["kind"]]
            if not edge["country_a"] == country == edge["country_b"] or edge["mode"] not in modes:
                continue
            start, end = float(part["start_m"]), float(part["end_m"])
            if part["traversal"] not in ("+", "-") or not 0 <= start < end:
                raise ValueError(f"Invalid direction or offsets for way {way}")
            forward = (part["traversal"] == "+") == (sign["direction"] == "forward")
            if incoming is not None:
                prev = i - 1 if forward else i + 1
                if not 0 <= prev < len(parts):
                    continue
                other = parts[prev]
                if int(other["osm_way"]) != incoming or other["traversal"] != part["traversal"]:
                    continue
                offset = start if forward else end
                if float(other["end_m" if forward else "start_m"]) != offset:
                    raise ValueError(f"Discontinuous speed profile at {incoming}/{way}")
            else:
                # A way can be cut at platforms or turnouts. For interior
                # signs require the *entire* way, allowing 1 mm for rounding
                # the two reported offsets to 3 decimals.
                if not math.isclose(end - start, vertex.length, abs_tol=0.00101, rel_tol=0):
                    continue
                offset = start + vertex.along if part["traversal"] == "+" else end - vertex.along
                if not start < offset < end:
                    continue
            speed = int(sign["speed"])
            known = part["from_to_kmh" if forward else "to_from_kmh"]
            comparison = "missing" if not known else "same" if float(known) == speed else "different"
            yield (edge["from_id"], edge["to_id"], "from_to" if forward else "to_from",
                   round(offset, 3), country, int(sign["id"].rsplit("/", 1)[-1]), way, sign["kind"],
                   sign["direction"], f"{xy[1]/1e7:.7f}", f"{xy[0]/1e7:.7f}", speed, known,
                   comparison, sign["id"], f"https://www.openstreetmap.org/way/{way}", rule)


def build(out: Path = PACKAGE) -> None:
    signs = boards(SIGNALS)
    manifest = json.loads((out / "sources.json").read_bytes())
    if manifest["missing"] or manifest["errors"] or manifest["snapshot"] != "261225":
        raise ValueError("Expected complete 2026-12-25 rail sources")
    by_way = bindings(signs, sign_vertices(signs, manifest["regions"]))
    rows, unlabelled = [], set()
    with gzip.open(out / "speed_sections.tsv.gz", "rt", encoding="utf-8", newline="") as f, \
            (out / "edge_speeds.tsv").open(encoding="utf-8", newline="") as e:
        sections = csv.DictReader(f, delimiter="\t")
        edges = csv.DictReader(e, delimiter="\t")
        groups = groupby(sections, key=lambda s: (s["from_id"], s["to_id"]))
        for edge, (pair, group) in zip(edges, groups, strict=True):
            parts = list(group)
            if pair != (edge["from_id"], edge["to_id"]):
                raise ValueError(f"Mismatched rail profiles at {pair}")
            for row in observations(edge, parts, by_way):
                rows.append(row)
                if edge["coverage"] == "unknown":
                    unlabelled.add(pair)
    if not rows or len({(r[0], r[1], r[5]) for r in rows}) != len(rows):
        raise ValueError("Empty or ambiguous speed sign matches")
    target = out / "speed_signs.tsv"
    tmp = target.with_suffix(".part")
    with tmp.open("w", encoding="utf-8", newline="") as f:
        table = csv.writer(f, delimiter="\t", lineterminator="\n")
        table.writerow(HEADER)
        table.writerows(sorted(rows))
    tmp.replace(target)
    print(f"{len(rows)} references to {len({r[5] for r in rows})} distinct boards, "
          f"{len(unlabelled)} previously unlabelled edges. {dict(Counter(r[13] for r in rows))}")


if __name__ == "__main__":
    build()
