"""Join public infrastructure limits without propagating a line-wide maximum."""

from collections import Counter
import csv
import gzip
import hashlib
import json
import tempfile

import numpy as np
import requests

if __package__:
    from .download_eurasia_limits import read_limits
    from .eurasia_extract import CACHE, PACKAGE, extract
    from .eurasia_limits import directional
    from .eurasia_south_limits import _match, _sncf, SNCF
else:
    from download_eurasia_limits import read_limits
    from eurasia_extract import CACHE, PACKAGE, extract
    from eurasia_limits import directional
    from eurasia_south_limits import _match, _sncf, SNCF


FINLAND = {
    "source": "Fintraffic / digitraffic.fi, Infra-API, revision 16684",
    "url": "https://rata.digitraffic.fi/infra-api/0.8/16684/nopeusrajoitusalueet.geojson"
           "?srsName=epsg%3A4326&time=2026-12-22T22%3A00%3A00Z/2026-12-22T22%3A00%3A00Z",
    "license": "https://creativecommons.org/licenses/by/4.0/",
    "sha256": "cd18f57ee0edfa98acc42014b59a4d27bbf2e836fefabb1c483b41bf02eb3fca",
}


def finland(offline):
    path = CACHE / "north_limits/fi.geojson.gz"
    if not path.exists() and not offline:
        response = requests.get(FINLAND["url"], timeout=180, headers={"Digitraffic-User": "RailFocus offline rails"})
        response.raise_for_status()
        if hashlib.sha256(response.content).hexdigest() != FINLAND["sha256"]:
            raise ValueError("Fintraffic revision has changed")
        path.parent.mkdir(exist_ok=True)
        path.write_bytes(gzip.compress(response.content, mtime=0))
    raw = gzip.decompress(path.read_bytes())
    if hashlib.sha256(raw).hexdigest() != FINLAND["sha256"]:
        raise ValueError("Invalid Fintraffic source")
    for item in json.loads(raw)["features"]:
        properties = item["properties"]
        limits = properties.get("nopeusrajoitukset", {})
        # The two passenger train categories must agree. Skip directional
        # exceptions, speed-class-specific rules and conditional notes.
        first, second = limits.get("moo", {}), limits.get("vet", {})
        if properties.get("suunnattu") or not first or first != second or set(first) != {"nopeus"}:
            continue
        if not 0 < first["nopeus"] <= 250:
            continue
        for polyline in item["geometry"]["coordinates"]:
            if len(polyline) >= 2:
                # The Infra-API explicitly uses EPSG:4326 axis order, lat first.
                points = np.asarray(polyline, float)[:, :2][:, ::-1]
                if not (18 <= points[0, 0] <= 33 and 59 <= points[0, 1] <= 71):
                    raise ValueError("Unexpected Finnish coordinates")
                yield points, first["nopeus"]


def generate(offline):
    tracks, _, _ = extract()
    limits = read_limits()
    relevant = set()
    with gzip.open(PACKAGE / "speed_sections.tsv.gz", "rt", encoding="utf8", newline="") as f:
        for r in csv.DictReader(f, delimiter="\t"):
            relevant.add(int(r["osm_way"]))
    matches = {}
    audits = {}
    for key, records in (("sncf_nominal", _sncf(offline)), ("fintraffic", finland(offline))):
        candidates = _match(tracks, relevant, list(records), key)
        comparison = Counter()
        for way, (value, _) in candidates.items():
            raw = limits.get(way)
            if raw:
                known = {v for v in directional(raw, False) if v}
                comparison["agree" if value in known else "disagree"] += 1
            elif way not in matches:
                matches[way] = (value, key)
                comparison["new"] += 1
        audits[key] = dict(comparison)
        print(key, comparison, flush=True)
    with tempfile.TemporaryDirectory(dir=CACHE) as tmp:
        from pathlib import Path
        output = Path(tmp) / "additional_limits.tsv"
        with output.open("w", encoding="utf8", newline="") as stream:
            writer = csv.writer(stream, delimiter="\t", lineterminator="\n")
            writer.writerow(("osm_way", "kmh", "source"))
            writer.writerows((way, speed, key) for way, (speed, key) in sorted(matches.items()))
        meta = Path(tmp) / "additional_sources.json"
        data = dict(sources={"sncf_nominal": SNCF, "fintraffic": FINLAND}, comparison=audits)
        meta.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf8", newline="\n")
        for path in (output, meta):
            path.replace(PACKAGE / path.name)


if __name__ == "__main__":
    import argparse

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--offline", action="store_true")
    generate(parser.parse_args().offline)
