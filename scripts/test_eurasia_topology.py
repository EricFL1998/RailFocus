"""Synthetic railway graphs. No downloads, databases or local extracts required."""

from importlib.util import find_spec
import struct
import unittest
from unittest.mock import patch


HAS_DEPS = all(find_spec(name) for name in ("numpy", "scipy", "shapely"))
if HAS_DEPS:
    import numpy as np
    import shapely

    HAS_DEPS = getattr(shapely, "geos_version", ()) >= (3, 10, 0)
if HAS_DEPS:
    from scripts import eurasia_extract as extract
    from scripts.check_edges import decode_polyline, distance_km
    from scripts.eurasia_graph import contract, deduplicate, match_stations


def tracks(*ways, modes=None):
    """Each way is a list of (longitude, latitude) vertices in OSM order."""
    n = len(ways)
    return extract.Tracks(
        np.arange(n), np.array(modes or [b"rail"] * n), np.array([f"Line {i}".encode() for i in range(n)]),
        np.array([len(way) for way in ways], dtype=np.int32), np.concatenate(ways).astype(float),
    )


def stop(i, xy, name=None, country="BE", kind="railway_station", **fields):
    return extract.Stop(f"EU-N{i}", name if name is not None else f"S{i}", kind,
                        xy[1], xy[0], country=country, **fields)


@unittest.skipUnless(HAS_DEPS, "Install scripts/requirements-eurasia.txt for topology tests")
class EurasiaTopologyTest(unittest.TestCase):
    def edges(self, network, stations):
        claims = match_stations(network, stations)
        edges = list(contract(network, stations, claims, "rail"))
        pairs = {(e.a, e.b): e for e in edges}
        self.assertEqual(len(pairs), len(edges), "Duplicate station pair")
        for pair, e in pairs.items():
            self.assertLess(e.a, e.b)
            points = decode_polyline(e.polyline, pair)
            for point, i in zip((points[0], points[-1]), pair):
                self.assertLess(distance_km(point, (stations[i].lat, stations[i].lon)), 0.001)
        return pairs

    def test_shared_switch_allows_forward_arms_but_not_reversal(self):
        a, junction, b, c = (0, 50), (0.1, 50), (0.175, 50.02), (0.175, 49.98)
        network = tracks([a, junction], [b, junction], [junction, c])
        pairs = self.edges(network, [stop(0, a), stop(1, b), stop(2, c)])
        self.assertEqual(set(pairs), {(0, 1), (0, 2)})
        # The second way was reversed. Its geometry must still follow A to B.
        points = decode_polyline(pairs[0, 1].polyline, (0, 1))
        self.assertIn(junction[::-1], points)
        length = distance_km(a[::-1], junction[::-1]) + distance_km(junction[::-1], b[::-1])
        self.assertAlmostEqual(pairs[0, 1].km, length, delta=0.002)
        self.assertEqual(pairs[0, 1].line, "Line 0")

    def test_crossing_without_shared_vertex_is_not_a_switch(self):
        a, b, c, d = (-0.1, 50), (0.1, 50), (-0.1, 49.98), (0.1, 50.02)
        stations = [stop(i, p) for i, p in enumerate((a, b, c, d))]
        # The shallow-angle crossing would admit through turns if connected.
        network = tracks([a, (0, 50), b], [c, d])
        self.assertEqual(set(self.edges(network, stations)), {(0, 1), (2, 3)})

    def test_shared_trunk_connects_each_incoming_arm_to_each_exit(self):
        a, b = (-0.16, 50.02), (-0.09, 49.975)
        c, d = (0.08, 50.01), (0.17, 49.97)
        left, right = (-0.05, 50), (0.05, 50)
        stations = [stop(i, p) for i, p in enumerate((a, b, c, d))]
        network = tracks([a, left], [left, b], [left, right], [c, right], [right, d])
        pairs = self.edges(network, stations)
        # A and D are both farther from the trunk than their neighbours.
        # Choosing only the nearest source on each segment loses A to D.
        self.assertEqual(set(pairs), {(0, 2), (0, 3), (1, 2), (1, 3)})
        points = decode_polyline(pairs[0, 3].polyline, (0, 3))
        self.assertLess(points.index(left[::-1]), points.index(right[::-1]))

    def test_separate_way_ends_do_not_join_at_display_precision(self):
        a, b = (-0.1, 50), (0.1, 50)
        network = tracks([a, (0, 50)], [(0.0000001, 50), b])
        self.assertFalse(self.edges(network, [stop(0, a), stop(1, b)]))

    def test_turnaround_loop_cannot_link_two_arms_of_the_same_switch(self):
        a, b = (-0.1, 50.02), (-0.1, 49.98)
        junction, tip = (0, 50), (0.1, 50)
        network = tracks([a, junction], [b, junction],
                         [junction, (0.07, 50.01), (0.1, 50.01), tip],
                         [tip, (0.1, 49.99), (0.07, 49.99), junction])
        self.assertFalse(self.edges(network, [stop(0, a), stop(1, b)]))
        # Both arms do legitimately reach a station on the loop itself.
        pairs = self.edges(network, [stop(0, a), stop(1, b), stop(2, tip)])
        self.assertEqual(set(pairs), {(0, 2), (1, 2)})

    def test_alternative_routes_keep_one_pair_with_the_shorter_geometry(self):
        a, b = (-0.1, 50), (0.1, 50)
        network = tracks([a, (0, 50.1), b], [a, (0, 50.02), b])
        pairs = self.edges(network, [stop(0, a), stop(1, b)])
        self.assertEqual(set(pairs), {(0, 1)})
        self.assertEqual(pairs[0, 1].line, "Line 1")
        self.assertIn((50.02, 0), decode_polyline(pairs[0, 1].polyline, (0, 1)))

    def test_projected_intermediate_station_blocks_a_direct_pair(self):
        a, b, c = (-0.1, 50), (0, 50.0003), (0.1, 50)
        pairs = self.edges(tracks([c, a]), [stop(0, a), stop(1, b), stop(2, c)])
        self.assertEqual(set(pairs), {(0, 1), (1, 2)})
        self.assertIn((50, 0), decode_polyline(pairs[0, 1].polyline, (0, 1)))

    def test_no_stations_produce_no_claims_or_edges(self):
        network = tracks([(-0.1, 50), (0.1, 50)])
        self.assertEqual(tuple(map(len, match_stations(network, []))), (0, 0, 0))
        self.assertFalse(self.edges(network, []))

    def test_duplicate_platforms_keep_connections_on_both_tracks(self):
        a, p, q, b = (-0.1, 50), (0, 50), (0, 50.001), (0.1, 50.001)
        stations = [stop(0, a), stop(1, p, "Central"), stop(2, q, "CENTRAL"), stop(3, b)]
        pairs = self.edges(tracks([a, p], [q, b]), stations)
        self.assertEqual(stations[2].merged, stations[1].sid)
        self.assertEqual(set(pairs), {(0, 1), (1, 3)})
        self.assertIn(q[::-1], decode_polyline(pairs[1, 3].polyline, (1, 3)))

    def test_grouping_respects_country_mode_distance_and_name(self):
        p = (0, 50)
        stations = [
            stop(0, p, "Central", mode="rail"),
            stop(1, p, "Central", mode="tram"),
            stop(2, p, "Central", country="FR", mode="rail"),
            stop(3, (0, 50.01), "Central", mode="rail"),
            stop(4, p, "Central East", mode="rail"),
        ]
        self.assertEqual(deduplicate(stations).tolist(), list(range(len(stations))))

    def test_referenced_station_owns_a_matching_french_platform(self):
        stations = [
            stop(0, (0, 50), "Gare de Laval", country="FR", mode="rail"),
            stop(1, (0.0002, 50), "Laval", country="FR", mode="rail", rail_ref=True),
        ]
        self.assertEqual(deduplicate(stations).tolist(), [1, 1])
        self.assertEqual(stations[0].merged, stations[1].sid)

    def test_northern_station_within_distance_is_not_lost_by_spatial_index(self):
        network = tracks([(0, 69.9), (0, 70.1)])
        stations = [stop(0, (0.0055, 70), country="NO"), stop(1, (0.0065, 70), country="NO")]
        rows, ways, _ = match_stations(network, stations)
        self.assertEqual((rows.tolist(), ways.tolist()), ([0], [0]))
        self.assertAlmostEqual(stations[0].offset, 209.17, delta=0.1)

    def test_mainline_reference_does_not_claim_a_closer_subway(self):
        network = tracks([(-0.1, 50), (0.1, 50)], [(-0.1, 50.0004), (0.1, 50.0004)],
                         modes=[b"subway", b"rail"])
        stations = [stop(0, (0, 50), rail_ref=True)]
        rows, ways, _ = match_stations(network, stations)
        self.assertEqual((rows.tolist(), ways.tolist()), ([0], [1]))
        self.assertEqual(stations[0].mode, "rail")

    def test_unrelated_pins_do_not_interrupt_a_line(self):
        a, b = (-0.1, 50), (0.1, 50)
        stations = [
            stop(0, a), stop(1, b), stop(2, (0, 50), "Freight Yard"),
            stop(3, (0.02, 50), kind="tram_stop"), stop(4, (0.04, 50), ""),
            stop(5, (0.06, 50.01)),
        ]
        self.assertEqual(set(self.edges(tracks([a, b]), stations)), {(0, 1)})

    def test_shapefile_offsets_survive_filtered_middle_way(self):
        rows = np.array([(12, b"rail", b"West"), (13, b"other", b"Skip"), (14, b"tram", b"East")],
                        dtype=[("osm_id", "i8"), ("fclass", "S16"), ("name", "S16")])
        ways = [[(-0.1, 50), (0, 50)], [(3, 52), (4, 53)],
                [(0.0000001, 50), (0.05, 50.01), (0.1, 50)]]
        shp, offsets = bytearray(100), []
        for way in ways:
            offsets.append(len(shp))
            # Single-part PolyLine records have 56 bytes before the first XY.
            shp.extend(struct.pack("<8xi4d3i", 3, 0, 0, 0, 0, 1, len(way), 0))
            shp.extend(np.array(way, dtype="<f8").tobytes())
        with patch.object(extract, "read_layer", return_value=(rows, np.array(offsets), shp)):
            network = extract.way_features(None)
        self.assertEqual(network.osm.tolist(), [12, 14])
        self.assertEqual(network.counts.tolist(), [2, 3])
        self.assertEqual(network.mode.tolist(), [b"rail", b"tram"])
        np.testing.assert_array_equal(network.xy, ways[0] + ways[2])
