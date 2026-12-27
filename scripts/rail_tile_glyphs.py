"""Build offline MapLibre SDF glyphs for a regional tile pack.

Call supported_chars() before choosing tile labels and write_glyphs(chars, out)
after encoding them. The first call caches verified SIL OFL 1.1 fonts. No local
system fonts are used. The rasterizer and PBF encoding match the China map.
"""

from functools import cache
import hashlib
from itertools import groupby
from pathlib import Path
from tempfile import TemporaryDirectory

from fontTools.ttLib import TTFont
import requests

if __package__:
    from . import generate_map_glyphs as sdf
else:
    import generate_map_glyphs as sdf


CACHE = Path(__file__).resolve().parent / "osm_data/eur/map_fonts"
NOTO = "https://raw.githubusercontent.com/notofonts/noto-fonts/ffebf8c1ee449e544955a7e813c54f9b73848eac"
CJK = "https://raw.githubusercontent.com/notofonts/noto-cjk/f8d157532fbfaeda587e826d4cd5b21a49186f7c/Sans"

# The first font covering a character wins. The full CJK face also includes
# Japanese kana and kanji that are absent from the smaller Simplified Chinese subset.
FONTS = (
    (f"{NOTO}/hinted/ttf/NotoSans/NotoSans-Medium.ttf",
     "7bbe267354704c6ad18bde24b1dbc756c8e4380ca1c3f3c25c45ec5c4471510b"),
    (f"{NOTO}/hinted/ttf/NotoSansArmenian/NotoSansArmenian-Medium.ttf",
     "c3b75fc5610338ac8dd34cd044f3ab308edcd6c14c788c122273c27021fc2945"),
    (f"{NOTO}/hinted/ttf/NotoSansGeorgian/NotoSansGeorgian-Medium.ttf",
     "436cd7d70e949f2100d0b0fb907f82b994cf6809f085f389cca0644b3dd7625c"),
    (f"{CJK}/OTF/SimplifiedChinese/NotoSansCJKsc-Medium.otf",
     "ca094f6b0001fb048ca39ddd797a0cdb0179e1e55c6561e111c49c3e6a61d7b7"),
)
LICENSES = (
    ("Noto-OFL.txt", f"{NOTO}/LICENSE",
     "0dab92d0544f7b233403f14b84a663bdbfa746982eda629e7f4f9ffe1b036feb"),
    ("NotoCJK-OFL.txt", f"{CJK}/LICENSE",
     "6a73f9541c2de74158c0e7cf6b0a58ef774f5a780bf191f2d7ec9cc53efe2bf2"),
)


def _source(name: str, url: str, digest: str) -> Path:
    path = CACHE / name
    if path.is_file() and hashlib.sha256(path.read_bytes()).hexdigest() == digest:
        return path
    response = requests.get(url, headers={"User-Agent": "RailFocus offline glyph builder"},
                            timeout=(15, 120))
    response.raise_for_status()
    if hashlib.sha256(response.content).hexdigest() != digest:
        raise ValueError(f"Unexpected font source checksum for {url}")
    CACHE.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=CACHE) as temp:
        tmp = Path(temp) / name
        tmp.write_bytes(response.content)
        tmp.replace(path)
    return path


@cache
def _fonts() -> list[sdf.FontPack]:
    fonts = [sdf.FontPack(_source(url.rsplit("/", 1)[1], url, digest)) for url, digest in FONTS]
    # Latin and CJK OS/2 ascenders differ by nine pixels at 48 px. Sharing a
    # baseline keeps scripts aligned within mixed names and matches China glyphs.
    for font in fonts:
        font.ascent_1x = fonts[-1].ascent_1x
    return fonts


def supported_chars() -> set[str]:
    """Return printable characters with a mapped glyph in MapLibre's BMP ranges."""
    return {chr(cp) for font in _fonts() for cp in font.cmap if cp <= 0xffff and chr(cp).isprintable()}


def _notices(out: Path) -> None:
    folder = out / "licenses"
    folder.mkdir(parents=True, exist_ok=True)
    for name, url, digest in LICENSES:
        upstream = _source(name, url, digest).read_bytes()
        notices = ["RailFocus offline map glyphs (SIL OFL 1.1)"]
        for font, (font_url, _) in zip(_fonts(), FONTS):
            if font_url.startswith(url.rsplit("/", 1)[0] + "/"):
                with TTFont(font.path, lazy=True) as tt:
                    notices.extend([font.path.name, tt["name"].getDebugName(0), font_url])
        (folder / name).write_bytes(("\n".join(notices) + "\n\n").encode("utf-8") + upstream)


def write_glyphs(chars: set[str], out: Path) -> None:
    """Write one 256-codepoint PBF per used range plus the source license notices."""
    target = out / "glyphs" / sdf.FONT_STACK_NAME
    if target.resolve() == sdf.OUT_DIR.resolve():
        raise ValueError("Choose a regional output directory outside the China glyph assets")
    missing = chars - supported_chars()
    if missing:
        raise ValueError(f"Unsupported map label characters: {ascii(sorted(missing)[:20])}")
    _notices(out)
    fonts = _fonts()
    # Include basic ASCII as in the bundled China map, including the space
    # advance needed when laying out multi-word labels.
    points = sorted({ord(c) for c in chars} | set(range(32, 127)))
    target.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=target.parent) as temp:
        staging = Path(temp)
        for start, ids in groupby(points, lambda cp: cp // 256 * 256):
            block = f"{start}-{start+255}"
            messages = [sdf.render_glyph(cp, fonts) for cp in ids]
            data = sdf.encode_glyphs_pbf(sdf.FONT_STACK_NAME, block, messages)
            (staging / f"{block}.pbf").write_bytes(data)
        for old in target.glob("[0-9]*-[0-9]*.pbf"):
            if not (staging / old.name).exists():
                old.unlink()
        for path in staging.glob("*.pbf"):
            path.replace(target / path.name)
