# 日本、欧洲及俄罗斯离线底图

两个独立的 Android 资源包均在 `scripts/osm_data/eur/ready/`，日期为 2026-12-25。核对文件大小和 SHA-256 请看 [manifest.json](manifest.json)。每包可单独配合同地区的铁路库使用。

| 地区 | 文件 | XYZ 瓦片 | 地名字形 |
| --- | --- | ---: | ---: |
| 日本 | RailFocus-JP-map-20261225.zip | 2,451 | 1,295 |
| 欧洲及俄罗斯 | RailFocus-EUR-map-20261225.zip | 129,650 | 1,257 |

## 使用范围

和中国底图一样，使用 MapLibre 矢量 PBF 和离线 SDF 字形。ZIP 根目录直接对应独立地区的资源根目录，保留 `tiles_vector/{z}/{x}/{y}.pbf`、`glyphs/NotoSansSC/{range}.pbf`、`rail_map.json` 与 `licenses/`。瓦片按 XYZ 编号，解压后为裸 MVT，0 至 10 级。高于 10 级复用 10 级瓦片。地名依次选用中文、当地名称、英文，并要求能用包内字体显示。8 至 10 级的铁路由本地区 `edge_geometries` 生成，包含城市轨道。

按所选地区边界及周边缓冲下载，远洋和范围外区域不提供全球底图。两个包的低级别瓦片与字形区间相互重叠，也与中国资源重名。请为各地区使用独立目录，避免直接合并解压到中国资源目录。当前应用仍默认加载中国资源，首页视野有中国范围限制。本工具用于预制数据，尚未加入应用内地区切换、手机端分包下载或服务器发布。

## 下载与重建

从仓库根目录使用 Python 3.12。需要已准备好的 `RailDataSet/{jp,eur}/rail_focus.db`、`RailDataSet/eur/sources.json` 和欧俄离线原料包里的 `scripts/osm_data/eur/regions/osm-countries-0-00001.geojson.gz`。

```sh
python -m pip install -r scripts/requirements-rail-tiles.txt
python scripts/download_rail_tiles.py
python scripts/build_rail_tiles.py --workers 6
python scripts/check_rail_tiles.py
python -m unittest scripts.test_download_rail_tiles
```

按 [Protomaps 每日构建](https://docs.protomaps.com/basemaps/build) 的固定版本、ETag 和字节范围请求下载。首次需网络，两个地区共用 356 块、1,841,804,797 字节的瓦片数据。再次执行下载命令可续传，已下载的块按长度、SHA-256 和内部 gzip 校验复用，异常响应会重试。原料在 `scripts/osm_data/eur/maps/`，字体及许可在同级 `map_fonts/`。上游旧版本可能下线，保留两处缓存可离线复建。更换快照时需要同步更新版本、长度、ETag 及覆盖计划。

仅修改轨迹时，可运行 `python scripts/build_rail_tiles.py --refresh-rail eur` 或 `--refresh-rail jp` 复用同版底图，随后重跑检查。校验逐个解析 XYZ 瓦片和地名字形，核查各级所有车站与区间顶点，并将 8 至 10 级的铁路绘制指令与当前数据库逐格对照。

## 署名

地图数据 © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)，按 [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/) 提供。底图由 [Protomaps](https://protomaps.com/) 生成，经裁剪、图层转换并叠加项目铁路。使用和分发时保留地图署名与来源信息。字形由 Noto Sans、Noto Sans Armenian、Noto Sans Georgian 和 Noto Sans CJK SC 生成，保留包内 SIL OFL 1.1 许可与著作权信息。
