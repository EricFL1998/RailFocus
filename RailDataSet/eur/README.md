# 欧洲及俄罗斯铁路预备数据

2026-12-25 铁路地理快照，供 Rail Focus 模拟旅程使用。合库保留跨国区间，三个子库各自移除范围外的边与孤站。四个库共享站点 ID，采用现有 `stations`、`edges`、`edge_geometries` 三表结构。另有独立的[日本与欧俄离线底图](../maps/README.md)。应用内中国库保持不变，尚未启用地区切换和当地车窗风景。

| 文件 | 站组 | 无向区间 | 用途 |
| --- | ---: | ---: | --- |
| [rail_focus.db](rail_focus.db) | 89,512 | 101,976 | 全部方式，含 498 条跨境区间 |
| rail_focus_ru.db | 18,245 | 20,670 | 两端都在俄罗斯，含亚洲部分和远东 |
| rail_focus_europe_plus.db | 71,265 | 81,237 | 两端都在俄罗斯以外，保留相邻国家间的跨境连接 |
| rail_focus_rail.db | 59,076 | 68,776 | 全域铁路、窄轨与齿轨，排除城市轨道、单轨和缆索铁路 |

子库在仓库根目录下的 `scripts/osm_data/eur/ready/`，也随数据 ZIP 提供。合库内有 55,245 个铁路站组、3,681 个窄轨站组、150 个齿轨站组，以及 23,535 个有轨电车站组、3,866 个地铁站组、2,546 个轻轨站组、431 个缆索铁路站组和 58 个单轨站组。

## 线路限速

可先查[按国家和地区统计的限速覆盖](speed_coverage.tsv)、[有名称的线路](line_speeds.tsv)或[每个站间区间](edge_speeds.tsv)。同一地区、方式和名称的线路汇总在一起，可能包含支线或同名线路。原轨道没有名字时，只记录交通方式及两端站名，仍可按区间 ID 查限速。

| edges.source 后缀 | 区间数量 | 含义 |
| --- | ---: | --- |
| complete | 36,140 | 区间内每段物理轨道都有双向可用的数值 |
| partial | 23,777 | 至少有一个方向、一个轨道段有数值，其他位置或方向仍有空缺 |
| unknown | 42,059 | 没有可用的数值限速，已知限速栏留空 |

俄罗斯境内 20,670 个区间中，1,801 个完整、957 个部分标注、17,912 个缺失。覆盖状态只说明来源里的标注情况。线路限速取自地图标注和下列补充资料，不保证现行调度规则、临时限速或特定车型的适用性。不能用于驾驶、调度或实际行程规划。

按更新前后都有的站对比较，449 个由空白变为有值，其中 367 个完整、82 个部分标注。另有 4 个从部分标注变为完整。448 个原先空白的站对改用了有标注的平行轨道，1 个由 SNCF 补入。俄罗斯境内新增 42 个（34 个完整、8 个部分标注），全部来自平行轨道，其中普通铁路 37 个、有轨电车 3 个、地铁 2 个。修正边境站归属时减少的站对不计为补全。

- [逐轨道段明细](speed_sections.tsv.gz)是 gzip 压缩的 UTF-8 TSV。每行对应一段实际经过的 OSM way，`start_m`、`end_m` 为从起点站沿区间量取的米数。站点代表位置至轨道的短接入段没有轨道标注，因此不计入限速覆盖。正负号表示站间正向与 OSM 节点顺序相同或相反。
- 原样保存 `maxspeed`、`maxspeed:forward` 和 `maxspeed:backward`。方向标注优先，缺该标签时使用通用值。按行驶方向翻转后生成 `from_to_kmh` 和 `to_from_kmh`。英里每小时乘 1.609344，非数字、复合条件、零及大于 500 的异常值保留原文，解析值留空。未套用货运、倾摆列车或设计速度。
- `known_peak_kmh` 为两个方向所有已知轨道段的最高值。它不能代表整段全程可按该速度行驶，部分标注区间也可能存在更高或更低的未标注值。应用现有无向边只支持一个整数 `max_speed_kmh`，取该峰值四舍五入。运行时尚未接入逐段、分方向变速。
- 无有效限速时，应用的非空字段和 `simulation_kmh` 采用模拟值。铁路为 120，窄轨和轻轨为 70，齿轨为 25，地铁为 80，有轨电车为 40，单轨为 60，缆索铁路为 20，单位均为 km/h。统计真实标注时应使用 `known_peak_kmh`，或排除 `source` 以 `:unknown` 结尾的记录。

### 补充来源与使用边界

- [补充限速表](additional_limits.tsv)与[来源和对照统计](additional_sources.json)按 OSM way 保存。仅当三个原始限速标签均为空才补入。轨迹需满足长度、距离、方向和唯一性检查，按最多 12 米间隔采样，距离阈值 5 米，避免把邻线或站内侧线的限速移过来。轨道段的 `limit_source` 及站间汇总的 `sources` 标注实际采用的来源。
- `sncf_nominal` 来自 [SNCF Réseau 公布的线路标称最高速度](https://ressources.data.sncf.com/explore/dataset/vitesse-maximale-nominale-sur-ligne/)（ODbL 1.0），补充 50 个轨道编号。`fintraffic` 来自 [Fintraffic / digitraffic.fi](https://rata.digitraffic.fi/infra-api/) 的 16684 版限速区段，时点为 2026-12-22 22:00 UTC，按 [CC BY 4.0](https://www.digitraffic.fi/en/terms-of-service/) 署名。仅采用无附加条件且动车组和机辆客车限速一致的记录，补充 3 个轨道编号。轨道可能被多个站间区间共用。
- 原轨迹完全缺速时，优先检查[同站对的平行轨道](parallel_tracks.tsv)。新路径须在原图中连通，已有线路名时须有同名轨道，按长度至少一半有标注，轨迹离散 Hausdorff 距离不超过 40 米，轨道长度增幅不超过 3% 且增加量不超过 125 米。按新路径的实际几何、长度与方向重新计算，原路段依然没有限速记录。站对仍是无向的，未验证两方向的运行许可。
- [俄罗斯历史资料](ru_limits.tsv)记录 Тесовка 站内三条轨道。当地政府[规划文件第 13 页](https://www.onegaland.ru/about/gorodskaya-sreda/%2B7976%2006-7976%2006-1%2018-129-028-%D0%9F%D0%971.pdf#page=13)引用 2017 年 СЕВ-251 号命令，正线 100 km/h、两条到发线各 40 km/h。仅写入 `historical_kmh`，未确认当前有效性。[俄罗斯路网上限](ru_network_ceilings.tsv)也未用于填补区间。
- [限速标牌](speed_signs.tsv)列出德、奥、荷、波的 OSM 固定标牌所在位置与方向，仅用于核对标牌点位，不能确定整段适用范围。[ERA 候选](era_candidates.tsv)来自 © European Union Agency for Railways [ERA Knowledge Graph v10.0](https://doi.org/10.5281/zenodo.22018826)，按 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) 提供。40 个候选未通过两端同线校验。两表均不进入区间峰值及覆盖统计。

## 覆盖与质量

[源清单](sources.json)覆盖 Geofabrik 欧洲分区、俄罗斯全境，以及哈萨克斯坦、土耳其和南高加索等跨洲与衔接区域。按 175 个分区取数，排除重复大区和部分海外领地。56 个国家及地区代码中，48 个有连通站组。AD、CY、FO、GI、IS、JE、MT、SM 在本次筛选后没有可入库的相邻站对。例如圣马力诺的[旅游复原线路](https://www.visitsanmarino.com/pub1/VisitSM/visitnews/20260630_CS_Treno_Bianco_Azzurro.html)未形成两座命名车站的连接。ZZ 只用于记录未分配的边界外数据。地区字段沿用来源代码，用于数据分组。

1. 按 OSM way 编号去除重叠分区的重复线段，保留 1,636,845 条轨道的 17,042,915 个顶点。按原始精度处理共同顶点，区分八类轨道，限制道岔折返。逐站沿轨道搜索各分支的下一站，默认保留较短轨迹，完全缺速时再检查平行轨道。没有共点的立交不相连，不额外添加跨方式换乘。站位投影、并行站台与道岔判断仍可能存在误差。
2. [站组表](stations.tsv)保留原名、国家及地区代码、行政区、近邻地名、方式、可核对的中英文别名和离轨偏移。EU-N 为点要素，EU-A 为面要素。站名与国家、方式一致时，按 250 米内归并站台，有轨电车用 130 米。最长匹配半径为车站 220 米、乘降所 95 米、有轨电车 40 米。站组等级按邻接站数估计，5 个及以上为一级，3 至 4 个为二级，其他为三级。
3. [未单独入库记录](excluded.tsv)列出归并、无名、明显货站名称、附近无匹配轨道、孤站和越界项。原始 115,620 个点面记录均可对账。货站名称过滤无法识别全部货运、旅游或临时停运设施。没有逐条确认轨距、通关政策、运营状态、时刻或客运资格。
4. [国家和地区统计](countries.tsv)中跨境边分别计入两个端点所属地区，[跨境表](cross_border.tsv)每一站对只列一次。不同轨距、独立地铁和岛屿网络可能互不连通。地图上有连续轨迹也可能没有跨境客车。
5. [15 条走廊](corridor_checks.tsv)全部通过连通性和里程范围校验。莫斯科至符拉迪沃斯托克的全网最短路径可以走贝阿铁路。另按[经典主线站序](trans_siberian.tsv)强制途经雅罗斯拉夫尔、丹尼洛夫、布伊等站，[16 段](trans_siberian_checks.tsv)合计 9,279.065 公里。参考[公里标](https://transsib.ru/large-st.htm)和[全程里程](https://transsib.ru/cat-geo.htm)为 9,288.2 公里。轨迹计算里程与运营公里标有差异。

## 来源与许可

轨道、站点、国界、线路限速及其派生数据库 © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)，按 [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/) 提供。分发时请保留来源与许可，在使用地图数据的产品中显示署名。

- 轨道与站点来自 Geofabrik 的[欧洲](https://download.geofabrik.de/europe.html)及[俄罗斯](https://download.geofabrik.de/russia.html)等归档，取铁路、交通点与交通面三个图层。清单 SHA-256 对应提取后重新打包的 ZIP。限速来自 [QLever OSM Planet](https://qlever.dev/osm-planet)，索引更新至 2026-12-25 23:00 UTC，[限速清单](speed_sources.json)保留查询、校验值和计数。
- [OSM Countries GeoJSON](https://github.com/Zaczero/osm-countries-geojson) 2026-12-24 快照辅助处理跨分区重叠。该边界和 Natural Earth 均指向采集范围以外的同一国家时，车站不入图，避免把同江北等境外站归入俄罗斯。[RailGlobe](https://cartobaldrica.github.io/RailGlobe/#download) 的 OSM 车站表用于同名近邻的中英文别名和叠层车站判断。中文别名仅覆盖 113 站，英文 2,266 站。
- 行政区由 [Natural Earth Admin-1](https://www.naturalearthdata.com/downloads/10m-cultural-vectors/10m-admin-1-states-provinces/) 5.1.1 与[梵蒂冈 geoBoundaries](https://www.geoboundaries.org/api/current/gbOpen/VAT/ADM0/) 公共领域边界估计。个别海岸和小岛采用同一地区的邻近行政区。
- 近邻地名由 [GeoNames cities500](https://download.geonames.org/export/dump/readme.txt) 2026-12-19 快照的名称、人口与距离推定，© [GeoNames](https://www.geonames.org/)，[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。共 42,152 项，无法可靠匹配的留空，不能当作官方站址。

## 校验与重建

数据 ZIP 解压后在根目录运行以下命令，仅需 Python 3.12 标准库。

```sh
python scripts/check_eurasia_corridors.py
python -m unittest scripts.test_eurasia_rail scripts.test_eurasia_corridors scripts.test_eurasia_limits
```

重建优先使用同日的 `-sources.zip`，内含原始图层缓存、限速、辅助数据和脚本，不含 Python 环境。采用 Python 3.12，在解压后的根目录运行。

```sh
python -m pip install -r scripts/requirements-eurasia.txt
python scripts/build_eurasia_rail.py --offline
python scripts/eurasia_signals.py
python -m unittest discover -s scripts -p "test_eurasia_*.py"
python scripts/package_eurasia_rail.py --offline-kit
```

离线重建直接读取随包提供的补充限速和历史记录。若要重新匹配法国、芬兰原料，先准备基准版 `speed_sections.tsv.gz`，再运行 `python scripts/build_speed_supplements.py --offline`，随后重建并核对覆盖变化。历史文件正文未随包转发，仅提供链接、校验值与已核实的轨道记录。独立地图 ZIP 不在铁路数据包内。

两个 ZIP 均在 `scripts/osm_data/eur/` 生成，根目录 `SHA256SUMS` 可逐文件核对。无缓存时可用 `python scripts/download_eurasia_rail.py` 与 `python scripts/download_eurasia_limits.py` 分别下载图层和限速，再运行不带 `--offline` 的构建。Geofabrik 会[清理旧快照](https://download.geofabrik.de/technical.html)，QLever 和辅助来源也会滚动更新。重建当前版本请保留离线原料包。新日期需要成套更新数据与校验值，避免混用。试建参数 `--partial` 只写入缓存下的 `preview/`。
