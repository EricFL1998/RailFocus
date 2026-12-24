"""为离线矢量底图生成高精度 SDF 字形 PBF（app/src/main/assets/glyphs/NotoSansSC/{range}.pbf）。

原因：
- MapLibre Android 的 LocalGlyphRasterizer 只用 35×35 1x 非 SDF 位图（24px）光栅化汉字，
  在高分屏（3x~4x DPI）下放大绘制会出现明显锯齿与断笔，且无法享受 GPU SDF 平滑描边。
- 本脚本扫描 app/src/main/assets/tiles_vector 中实际出现的全部地名字符，使用开源字体
  Noto Sans SC Medium 以 4 倍超采样（96px）计算精确 2D 欧氏距离场（SDF），
  按 MapLibre/fontnik 标准 glyphs.proto 格式输出离线 PBF 字形。

用法：python scripts/generate_map_glyphs.py
"""

from __future__ import annotations

import gzip
import math
import shutil
import sys
import zipfile
from pathlib import Path

import numpy as np
from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFont

sys.stdout.reconfigure(encoding="utf-8", errors="replace")

ROOT = Path(__file__).resolve().parent.parent
TILES_DIR = ROOT / "app" / "src" / "main" / "assets" / "tiles_vector"
FONT_STACK_NAME = "NotoSansSC"
OUT_DIR = ROOT / "app" / "src" / "main" / "assets" / "glyphs" / FONT_STACK_NAME

# MapLibre / fontnik 标准 SDF 常量
# 使用 48px（标准 24px 的 2× 物理分辨率）生成 4× 密度 SDF，彻底消除复杂汉字（如“哈尔滨”“乌鲁木齐”）
# 在 24px 网格下笔画融合、转角圆钝发虚的问题；样式层按 0.5× text-size 渲染还原真实字号。
FONT_SIZE = 48
BUFFER = 3
RADIUS = 8.0
CUTOFF = 0.25
SUPERSAMPLE = 3  # 3× 超采样（144px）计算精确 2D 欧氏距离场，兼顾亚像素精度与生成速度

# 主字体优先使用 Noto Sans SC Medium（笔画粗细均衡，SDF 表现极佳），缺失生僻字时按顺序回退
FONT_CANDIDATES = [
    Path(r"C:\Windows\Fonts\Noto Sans SC Medium (TrueType).otf"),
    Path(r"C:\Windows\Fonts\Noto Sans SC (TrueType).otf"),
    Path(r"C:\Windows\Fonts\msyh.ttc"),
    Path(r"C:\Windows\Fonts\simhei.ttf"),
]

INF = 1e20


# ---------- 快速 MVT 地名字符串扫描（跳过几何解码） ----------

def _read_varint(buf: bytes, i: int) -> tuple[int, int]:
    shift = 0
    val = 0
    while True:
        b = buf[i]
        i += 1
        val |= (b & 0x7F) << shift
        if not (b & 0x80):
            return val, i
        shift += 7


def _extract_place_strings(buf: bytes) -> list[str]:
    i = 0
    n = len(buf)
    out: list[str] = []
    while i < n:
        tag, i = _read_varint(buf, i)
        fn, wt = tag >> 3, tag & 7
        if wt == 2:
            ln, i = _read_varint(buf, i)
            sub = buf[i : i + ln]
            i += ln
            if fn == 3:  # Layer
                j = 0
                m = len(sub)
                is_place = False
                vals: list[str] = []
                while j < m:
                    ltag, j = _read_varint(sub, j)
                    lfn, lwt = ltag >> 3, ltag & 7
                    if lwt == 2:
                        lln, j = _read_varint(sub, j)
                        lsub = sub[j : j + lln]
                        j += lln
                        if lfn == 1 and lsub == b"place":
                            is_place = True
                        elif lfn == 4:  # Value
                            k = 0
                            km = len(lsub)
                            while k < km:
                                vtag, k = _read_varint(lsub, k)
                                vfn, vwt = vtag >> 3, vtag & 7
                                if vwt == 2:
                                    vln, k = _read_varint(lsub, k)
                                    if vfn == 1:
                                        vals.append(lsub[k : k + vln].decode("utf-8", "ignore"))
                                    k += vln
                                elif vwt == 0:
                                    _, k = _read_varint(lsub, k)
                                elif vwt == 1:
                                    k += 8
                                elif vwt == 5:
                                    k += 4
                    elif lwt == 0:
                        _, j = _read_varint(sub, j)
                    elif lwt == 1:
                        j += 8
                    elif lwt == 5:
                        j += 4
                if is_place:
                    out.extend(vals)
        elif wt == 0:
            _, i = _read_varint(buf, i)
        elif wt == 1:
            i += 8
        elif wt == 5:
            i += 4
    return out


def collect_tile_codepoints() -> set[int]:
    cps: set[int] = set()
    # 基础 ASCII 可打印字符兜底（避免任何意外拉丁/数字字符缺字）
    for cp in range(0x20, 0x7F):
        cps.add(cp)
    tile_count = 0
    for pbf in TILES_DIR.rglob("*.pbf"):
        tile_count += 1
        raw = pbf.read_bytes()
        if raw[:2] == b"\x1f\x8b":
            raw = gzip.decompress(raw)
        for s in _extract_place_strings(raw):
            if s and s not in ("city", "town"):
                for ch in s:
                    cps.add(ord(ch))
    print(f"Scanned {tile_count} tiles -> {len(cps)} unique codepoints", flush=True)
    return cps


# ---------- 精确 2D 欧氏距离变换（NumPy 向量化滑动窗口，精确覆盖全部 SDF 半径） ----------

_MAX_DIST_HI = int(math.ceil(RADIUS * SUPERSAMPLE)) + 2  # 34px (8.5px @ 1x，超出 8px 均截断到 0/255)
_OFFSETS = np.arange(-_MAX_DIST_HI, _MAX_DIST_HI + 1, dtype=np.int32)
_OFFSETS_SQ = (_OFFSETS * _OFFSETS).astype(np.float32)


def _edt_1d_rows(f: np.ndarray) -> np.ndarray:
    """对二维数组 f (M, N) 沿列方向（每行）做精确窗口平方欧氏距离变换（纯 NumPy 向量化）。"""
    m, n = f.shape
    r = min(_MAX_DIST_HI, n - 1)
    padded = np.pad(f, ((0, 0), (r, r)), mode="constant", constant_values=INF)
    # sliding_window_view 零拷贝构造 (M, N, 2r+1) 视图
    windows = np.lib.stride_tricks.sliding_window_view(padded, 2 * r + 1, axis=1)
    sq = _OFFSETS_SQ[_MAX_DIST_HI - r : _MAX_DIST_HI + r + 1]
    return np.min(windows + sq, axis=2)


def edt_2d(grid: np.ndarray) -> np.ndarray:
    tmp = _edt_1d_rows(grid)
    return _edt_1d_rows(tmp.T).T


def compute_supersampled_sdf(alpha_hi: np.ndarray, out_w: int, out_h: int) -> bytes:
    """从 4× 超采样灰度 alpha (0..255) 计算高精度 MapLibre SDF 字节流。"""
    a = alpha_hi.astype(np.float32) / 255.0
    # 与 tiny-sdf 相同的亚像素边界初始化（在 4× 网格上精度提升 4 倍）
    grid_outer = np.full_like(a, INF, dtype=np.float32)
    grid_inner = np.full_like(a, INF, dtype=np.float32)

    full_in = a >= 1.0
    full_out = a <= 0.0
    edge = (~full_in) & (~full_out)

    grid_outer[full_in] = 0.0
    grid_inner[full_out] = 0.0

    # 半透明边缘像素根据覆盖率赋予亚像素初始距离平方
    d_out = np.maximum(0.0, 0.5 - a[edge])
    d_in = np.maximum(0.0, a[edge] - 0.5)
    grid_outer[edge] = d_out * d_out
    grid_inner[edge] = d_in * d_in

    dist_outer = np.sqrt(np.maximum(0.0, edt_2d(grid_outer)))
    dist_inner = np.sqrt(np.maximum(0.0, edt_2d(grid_inner)))

    # 折算回 1×（48px）像素单位的有符号距离（外正内负）
    signed_dist_hi = (dist_outer - dist_inner) / float(SUPERSAMPLE)

    # 在每个输出像素精确中心直接点采样（避免 2×2 盒式均值压平细笔画的距离场脊峰导致字形发虚）
    hi_h, hi_w = signed_dist_hi.shape
    assert hi_h == out_h * SUPERSAMPLE and hi_w == out_w * SUPERSAMPLE
    center = SUPERSAMPLE // 2  # SUPERSAMPLE=3 时索引 1 即为像素几何正中心
    dist_1x = signed_dist_hi[center::SUPERSAMPLE, center::SUPERSAMPLE]

    base = 255.0 * (1.0 - CUTOFF)  # 191.25（MapLibre SDF 边缘阈值 0.75）
    scale = 255.0 / RADIUS         # 31.875 / px
    sdf = np.clip(np.rint(base - scale * dist_1x), 0, 255).astype(np.uint8)
    return sdf.tobytes()


# ---------- Protobuf 手写编码（完全遵循 fontnik / MapLibre glyphs.proto） ----------

def _encode_varint(val: int) -> bytes:
    if val < 0:
        val &= 0xFFFFFFFFFFFFFFFF
    out = bytearray()
    while True:
        b = val & 0x7F
        val >>= 7
        if val:
            out.append(b | 0x80)
        else:
            out.append(b)
            break
    return bytes(out)


def _encode_zigzag(val: int) -> int:
    return (val << 1) ^ (val >> 31)


def _field_varint(field_num: int, val: int) -> bytes:
    return _encode_varint((field_num << 3) | 0) + _encode_varint(val)


def _field_sint32(field_num: int, val: int) -> bytes:
    return _encode_varint((field_num << 3) | 0) + _encode_varint(_encode_zigzag(val))


def _field_bytes(field_num: int, data: bytes) -> bytes:
    return _encode_varint((field_num << 3) | 2) + _encode_varint(len(data)) + data


def encode_glyph_msg(
    cp: int,
    bitmap: bytes | None,
    width: int,
    height: int,
    left: int,
    top: int,
    advance: int,
) -> bytes:
    parts = [_field_varint(1, cp)]
    if bitmap is not None and width > 0 and height > 0:
        parts.append(_field_bytes(2, bitmap))
    parts.append(_field_varint(3, width))
    parts.append(_field_varint(4, height))
    parts.append(_field_sint32(5, left))
    parts.append(_field_sint32(6, top))
    parts.append(_field_varint(7, advance))
    return b"".join(parts)


def encode_glyphs_pbf(stack_name: str, range_str: str, glyph_blobs: list[bytes]) -> bytes:
    stack_parts = [
        _field_bytes(1, stack_name.encode("utf-8")),
        _field_bytes(2, range_str.encode("utf-8")),
    ]
    for g in glyph_blobs:
        stack_parts.append(_field_bytes(3, g))
    stack_msg = b"".join(stack_parts)
    return _field_bytes(1, stack_msg)


# ---------- 字体加载与单字光栅化 ----------

class FontPack:
    def __init__(self, path: Path) -> None:
        self.path = path
        self.font_1x = ImageFont.truetype(str(path), FONT_SIZE)
        self.font_hi = ImageFont.truetype(str(path), FONT_SIZE * SUPERSAMPLE)
        # 使用标准排印 sTypoAscender 折算 24px 基线偏移（Noto Sans SC 的 hhea.ascent=1160 偏高，
        # sTypoAscender=880 -> 21px 与 MapLibre 24px em 框精确居中对齐）
        tt = TTFont(str(path), fontNumber=0)
        upm = tt["head"].unitsPerEm
        if "OS/2" in tt and getattr(tt["OS/2"], "sTypoAscender", 0) > 0:
            self.ascent_1x = int(round(tt["OS/2"].sTypoAscender * FONT_SIZE / upm))
        else:
            self.ascent_1x, _ = self.font_1x.getmetrics()
        self.cmap: set[int] = set(tt.getBestCmap().keys())
        tt.close()


def load_fonts() -> list[FontPack]:
    packs: list[FontPack] = []
    for p in FONT_CANDIDATES:
        if p.exists():
            packs.append(FontPack(p))
            print(f"Loaded font: {p.name} (ascent={packs[-1].ascent_1x}, glyphs={len(packs[-1].cmap)})")
    if not packs:
        raise FileNotFoundError("No CJK font found in C:\\Windows\\Fonts")
    return packs


def render_glyph(cp: int, fonts: list[FontPack]) -> bytes | None:
    ch = chr(cp)
    pack = next((f for f in fonts if cp in f.cmap), fonts[0])

    advance = max(0, int(round(pack.font_1x.getlength(ch))))
    bbox_hi = pack.font_hi.getbbox(ch, anchor="ls")
    if bbox_hi is None:
        # 空白字符（如空格）：宽/高为 0，仅保留 advance
        return encode_glyph_msg(cp, None, 0, 0, 0, 0, advance)

    x0_hi, y0_hi, x1_hi, y1_hi = bbox_hi
    if x1_hi <= x0_hi or y1_hi <= y0_hi:
        return encode_glyph_msg(cp, None, 0, 0, 0, 0, advance)

    # 映射到 1×（24px）整数外接框
    left = math.floor(x0_hi / SUPERSAMPLE)
    top_down = math.floor(y0_hi / SUPERSAMPLE)   # Y 向下（基线以上为负值）
    right = math.ceil(x1_hi / SUPERSAMPLE)
    bottom_down = math.ceil(y1_hi / SUPERSAMPLE)

    width = right - left
    height = bottom_down - top_down
    if width <= 0 or height <= 0:
        return encode_glyph_msg(cp, None, 0, 0, 0, 0, advance)

    # fontnik 规范：field 6 (top) = horiBearingY - ascender
    hori_bearing_y = -top_down
    pbf_top = hori_bearing_y - pack.ascent_1x

    out_w = width + 2 * BUFFER
    out_h = height + 2 * BUFFER
    hi_w = out_w * SUPERSAMPLE
    hi_h = out_h * SUPERSAMPLE

    img = Image.new("L", (hi_w, hi_h), 0)
    draw = ImageDraw.Draw(img)
    # 令 (left - BUFFER, top_down - BUFFER) 对齐超采样画布左上角 (0, 0)
    origin_x = (BUFFER - left) * SUPERSAMPLE
    origin_y = (BUFFER - top_down) * SUPERSAMPLE
    draw.text((origin_x, origin_y), ch, fill=255, font=pack.font_hi, anchor="ls")

    alpha_hi = np.asarray(img, dtype=np.uint8)
    sdf_bytes = compute_supersampled_sdf(alpha_hi, out_w, out_h)
    assert len(sdf_bytes) == out_w * out_h

    return encode_glyph_msg(
        cp=cp,
        bitmap=sdf_bytes,
        width=width,
        height=height,
        left=left,
        top=pbf_top,
        advance=advance,
    )


def main() -> int:
    fonts = load_fonts()
    codepoints = collect_tile_codepoints()

    # 按标准 256 码位分桶
    buckets: dict[int, list[int]] = {}
    for cp in sorted(codepoints):
        start = (cp // 256) * 256
        buckets.setdefault(start, []).append(cp)

    if OUT_DIR.exists():
        shutil.rmtree(OUT_DIR)
    OUT_DIR.mkdir(parents=True, exist_ok=True)

    total_glyphs = 0
    total_raw_bytes = 0
    fallback_count = 0

    for idx, (start, cps) in enumerate(sorted(buckets.items()), 1):
        end = start + 255
        range_str = f"{start}-{end}"
        glyph_msgs: list[bytes] = []
        for cp in cps:
            if cp not in fonts[0].cmap:
                fallback_count += 1
            msg = render_glyph(cp, fonts)
            if msg is not None:
                glyph_msgs.append(msg)
                total_glyphs += 1

        pbf_bytes = encode_glyphs_pbf(FONT_STACK_NAME, range_str, glyph_msgs)
        out_file = OUT_DIR / f"{range_str}.pbf"
        out_file.write_bytes(pbf_bytes)
        total_raw_bytes += len(pbf_bytes)
        if idx % 20 == 0 or idx == len(buckets):
            print(
                f"  [{idx}/{len(buckets)}] written {total_glyphs} glyphs, {total_raw_bytes / 1024:.1f} KB raw",
                flush=True,
            )

    # 估算 APK 内 ZIP 压缩后的实际增量体积
    import io
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for p in OUT_DIR.glob("*.pbf"):
            zf.write(p, p.name)
    zip_kb = len(buf.getvalue()) / 1024.0

    print(
        f"Done! {len(buckets)} PBF files, {total_glyphs} glyphs "
        f"(fallback font used for {fallback_count}), "
        f"raw={total_raw_bytes / 1024:.1f} KB, zip~={zip_kb:.1f} KB",
        flush=True,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
