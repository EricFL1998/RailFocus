"""Encode Rail Focus tracks without importing the OSM processing libraries."""


def encode_polyline(coords: list[tuple[float, float]], precision: int = 5) -> str:
    """Google Encoded Polyline (lat, lon) -> compact ASCII string."""
    factor = 10 ** precision
    out = []
    prev_lat = 0
    prev_lon = 0
    for lat, lon in coords:
        ilat = int(round(lat * factor))
        ilon = int(round(lon * factor))
        for diff in (ilat - prev_lat, ilon - prev_lon):
            v = ~(diff << 1) if diff < 0 else (diff << 1)
            while v >= 0x20:
                out.append(chr((0x20 | (v & 0x1F)) + 63))
                v >>= 5
            out.append(chr(v + 63))
        prev_lat = ilat
        prev_lon = ilon
    return "".join(out)
