#!/usr/bin/env python3
"""
Download official China administrative division GeoJSON (Aliyun DataV 100000_full.json)
and generate a compact, pre-projected, Douglas-Peucker simplified vector asset at:
    app/src/main/assets/china_provinces_map.json

Output format:
{
  "aspectRatio": 1.24,
  "provinces": [
    {
      "name": "北京市",
      "shortName": "北京",
      "center": [0.712, 0.345],
      "polygons": [
        [0.710, 0.340, 0.715, 0.342, ...]
      ]
    }, ...
  ],
  "nineDash": [
    [x1, y1, x2, y2, ...]
  ]
}
"""

import json
import math
import os
import urllib.request

SOURCE_URL = "https://geo.datav.aliyun.com/areas_v3/bound/100000_full.json"
OUT_PATH = os.path.join("app", "src", "main", "assets", "china_provinces_map.json")

SHORT_NAMES = {
    "北京市": "北京",
    "天津市": "天津",
    "河北省": "河北",
    "山西省": "山西",
    "内蒙古自治区": "内蒙古",
    "辽宁省": "辽宁",
    "吉林省": "吉林",
    "黑龙江省": "黑龙江",
    "上海市": "上海",
    "江苏省": "江苏",
    "浙江省": "浙江",
    "安徽省": "安徽",
    "福建省": "福建",
    "江西省": "江西",
    "山东省": "山东",
    "河南省": "河南",
    "湖北省": "湖北",
    "湖南省": "湖南",
    "广东省": "广东",
    "广西壮族自治区": "广西",
    "海南省": "海南",
    "重庆市": "重庆",
    "四川省": "四川",
    "贵州省": "贵州",
    "云南省": "云南",
    "西藏自治区": "西藏",
    "陕西省": "陕西",
    "甘肃省": "甘肃",
    "青海省": "青海",
    "宁夏回族自治区": "宁夏",
    "新疆维吾尔自治区": "新疆",
    "台湾省": "台湾",
    "香港特别行政区": "香港",
    "澳门特别行政区": "澳门",
}

# Cosine-latitude equirectangular projection centered at 35N so China has authentic proportions
COS_REF = math.cos(math.radians(35.0))


def project(lon: float, lat: float) -> tuple[float, float]:
    return (lon * COS_REF, -lat)


def perp_distance(pt, line_start, line_end) -> float:
    dx = line_end[0] - line_start[0]
    dy = line_end[1] - line_start[1]
    if dx == 0 and dy == 0:
        return math.hypot(pt[0] - line_start[0], pt[1] - line_start[1])
    t = ((pt[0] - line_start[0]) * dx + (pt[1] - line_start[1]) * dy) / (dx * dx + dy * dy)
    proj_x = line_start[0] + t * dx
    proj_y = line_start[1] + t * dy
    return math.hypot(pt[0] - proj_x, pt[1] - proj_y)


def douglas_peucker(pts: list[tuple[float, float]], eps: float) -> list[tuple[float, float]]:
    if len(pts) <= 2:
        return pts
    max_d = 0.0
    max_i = 0
    for i in range(1, len(pts) - 1):
        d = perp_distance(pts[i], pts[0], pts[-1])
        if d > max_d:
            max_d = d
            max_i = i
    if max_d > eps:
        left = douglas_peucker(pts[: max_i + 1], eps)
        right = douglas_peucker(pts[max_i:], eps)
        return left[:-1] + right
    return [pts[0], pts[-1]]


def polygon_area(pts: list[tuple[float, float]]) -> float:
    area = 0.0
    n = len(pts)
    for i in range(n):
        x1, y1 = pts[i]
        x2, y2 = pts[(i + 1) % n]
        area += x1 * y2 - x2 * y1
    return abs(area) * 0.5


def main():
    req = urllib.request.Request(SOURCE_URL, headers={"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(req, timeout=20) as resp:
        raw = json.loads(resp.read().decode("utf-8"))

    # Compute mainland + islands bounding box from all 34 provinces (exclude southern remote reefs in 100000_JD)
    min_x = float("inf")
    max_x = float("-inf")
    min_y = float("inf")
    max_y = float("-inf")

    province_feats = []
    dash_feat = None

    for feat in raw["features"]:
        props = feat["properties"]
        name = props.get("name", "")
        if not name or props.get("adcode") == "100000_JD":
            dash_feat = feat
            continue
        province_feats.append(feat)
        geom = feat["geometry"]
        polys = [geom["coordinates"]] if geom["type"] == "Polygon" else geom["coordinates"]
        for poly in polys:
            for lon, lat in poly[0]:
                # Keep main China view focused (lat >= 17.8 includes Hainan Island & Taiwan cleanly)
                if lat < 17.8:
                    continue
                x, y = project(lon, lat)
                min_x = min(min_x, x)
                max_x = max(max_x, x)
                min_y = min(min_y, y)
                max_y = max(max_y, y)

    span_x = max_x - min_x
    span_y = max_y - min_y
    aspect_ratio = round(span_x / span_y, 4)

    def norm(lon: float, lat: float) -> tuple[float, float]:
        x, y = project(lon, lat)
        return ((x - min_x) / span_x, (y - min_y) / span_y)

    out_provinces = []
    total_points = 0

    for feat in province_feats:
        props = feat["properties"]
        name = props["name"]
        geom = feat["geometry"]
        polys = [geom["coordinates"]] if geom["type"] == "Polygon" else geom["coordinates"]

        is_tiny = name in ("北京市", "天津市", "上海市", "香港特别行政区", "澳门特别行政区", "海南省", "台湾省", "宁夏回族自治区")
        eps = 0.0018 if is_tiny else 0.0042
        min_ring_area = 0.000004 if is_tiny else 0.000045

        simplified_polys = []
        largest_ring = None
        largest_area = -1.0

        for poly in polys:
            outer = poly[0]
            # Filter tiny distant South China Sea reefs from Hainan so mainland map stays framed
            avg_lat = sum(p[1] for p in outer) / len(outer)
            if avg_lat < 17.8:
                continue
            pts = [norm(lon, lat) for lon, lat in outer]
            area = polygon_area(pts)
            if area > largest_area:
                largest_area = area
                largest_ring = pts
            if area < min_ring_area:
                continue
            simp = douglas_peucker(pts, eps)
            if len(simp) >= 3:
                flat = []
                for px, py in simp:
                    flat.append(round(px, 4))
                    flat.append(round(py, 4))
                simplified_polys.append(flat)
                total_points += len(simp)

        # Ensure tiny SARs like Macao / Hong Kong always keep at least their main polygon
        if not simplified_polys and largest_ring is not None:
            simp = douglas_peucker(largest_ring, 0.0008)
            if len(simp) < 3:
                simp = largest_ring[: min(len(largest_ring), 8)]
            flat = []
            for px, py in simp:
                flat.append(round(px, 4))
                flat.append(round(py, 4))
            simplified_polys.append(flat)
            total_points += len(simp)

        # Center point from GeoJSON properties (centroid/center) normalized
        center_ll = props.get("centroid") or props.get("center")
        if center_ll and len(center_ll) == 2:
            cx, cy = norm(center_ll[0], center_ll[1])
        else:
            cx = sum(p[0] for p in largest_ring) / len(largest_ring)
            cy = sum(p[1] for p in largest_ring) / len(largest_ring)

        out_provinces.append(
            {
                "name": name,
                "shortName": SHORT_NAMES.get(name, name),
                "center": [round(cx, 4), round(cy, 4)],
                "polygons": simplified_polys,
            }
        )

    out_data = {
        "aspectRatio": aspect_ratio,
        "provinces": out_provinces,
    }

    os.makedirs(os.path.dirname(OUT_PATH), exist_ok=True)
    with open(OUT_PATH, "w", encoding="utf-8") as f:
        json.dump(out_data, f, ensure_ascii=False, separators=(",", ":"))

    size_kb = os.path.getsize(OUT_PATH) / 1024.0
    print(f"Generated {OUT_PATH}: {len(out_provinces)} provinces, {total_points} vertices, {size_kb:.1f} KB, aspect={aspect_ratio}")


if __name__ == "__main__":
    main()
