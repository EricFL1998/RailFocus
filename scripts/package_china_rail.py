"""Publish or check the standalone China rail data from the packaged Android assets."""

import argparse
import csv
from io import StringIO
from pathlib import Path
import sqlite3
import sys

from check_edges import ASSETS, validate

OUTPUT = Path(__file__).resolve().parents[1] / "RailDataSet/cn"
DATABASE = ASSETS / "databases/rail_focus.db"


def station_table(db):
    rows = db.execute("""
        SELECT s.id,s.name,s.province,s.city,s.lat,s.lon,count(*) AS connections
        FROM stations s JOIN (
            SELECT from_id AS station FROM edges UNION ALL SELECT to_id FROM edges
        ) e ON e.station=s.id
        GROUP BY s.id ORDER BY s.province,s.city,s.name,s.id
    """)
    result = StringIO()
    writer = csv.writer(result, delimiter="\t", lineterminator="\n")
    writer.writerow([column[0] for column in rows.description])
    writer.writerows(rows)
    return result.getvalue().encode("utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Fail on any difference without writing")
    args = parser.parse_args()
    with sqlite3.connect(DATABASE.as_uri() + "?mode=ro", uri=True) as db:
        validate(db)
        files = {
            DATABASE.name: DATABASE.read_bytes(),
            "window_scenery.tsv": (ASSETS / "window_scenery.tsv").read_bytes(),
            "stations.tsv": station_table(db),
        }
    if not args.check:
        OUTPUT.mkdir(parents=True, exist_ok=True)
    for name, data in files.items():
        path = OUTPUT / name
        if args.check:
            if not path.is_file() or path.read_bytes() != data:
                sys.exit(f"Stale China dataset: {path}. Run python scripts/package_china_rail.py")
        else:
            path.write_bytes(data)
    print("China data matches Android assets.")


if __name__ == "__main__":
    main()
