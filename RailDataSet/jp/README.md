# 日本铁路数据

日本客运铁路的独立数据包，沿用 Rail Focus 的 `stations`、`edges`、`edge_geometries` 三表结构。两个库均可单独使用，站组 ID 一致。应用切换地区、离线底图和车窗风景尚未接入，构建数据不会改动中国库或 APK。

| 数据库 | 站组 | 无向站间区间 | 适用范围 |
| --- | ---: | ---: | --- |
| [rail_focus.db](rail_focus.db) | 9,046 | 9,529 | 全日本 47 个都道府县，涵盖新干线、在来线、私铁、地铁、市电、单轨和缆车等 |
| [rail_focus_shinkansen.db](rail_focus_shinkansen.db) | 103 | 101 | 只模拟全规格新干线，避免最短距离寻路转入普速线 |

两个库均用于模拟铁路行程。数据反映 2025 年底的线路地理关系，未叠加实时运营状态、单向行车、班次或换乘时刻。原数据中的灾害停运区段也保留了轨迹，例如[肥萨线](https://www.jrkyushu.co.jp/trains/info/inc/info_mid.html)和[米坂线](https://traininfo.jreast.co.jp/train_info/line.aspx?gid=5&lineid=yonesakaline)。请勿用于实际乘车规划。

## 怎么重建

在仓库根目录运行，使用 Python 3.10 及以上版本。

```sh
python -m pip install "networkx>=3,<4"
python scripts/build_japan_rail.py
python -m unittest scripts.test_japan_rail
```

首次运行下载约 14.2 MiB 的全国铁路数据，校验 SHA-256。之后可以用 `python scripts/build_japan_rail.py --offline --bundle` 离线重建并生成 `scripts/osm_data/jp/RailFocus-JP-2025.zip`。压缩包保留相同的目录结构，解压后可在根目录运行相同命令。根目录的 `SHA256SUMS` 含包内文件的校验值。仅验证现有数据库可用 Python 标准库，缺少 NetworkX 时会跳过导入器测试。

## 数据来源与处理

出典　国土交通省「[国土数値情報（鉄道データ）2025 年度版](https://nlftp.mlit.go.jp/ksj/gml/datalist/KsjTmplt-N02-2025.html)」を加工して作成。数据截至 2025-12-31，采用 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。[原始文件](https://nlftp.mlit.go.jp/ksj/gml/data/N02/N02-25/N02-25_GML.zip)的校验值固定在[构建脚本](../../scripts/build_japan_rail.py)中。分发衍生数据时请保留来源、许可及加工说明。

全国数据包含 10,234 条车站线段和 21,933 条铁路区段。按官方站组代码 `N02_005g` 归并，保留前导零。例如新大阪多条站台共用 `JP-006911`，两地同名的新富士站仍各有自己的 ID。站组代码以本版资料为准，换版时应复核已有 ID 与站名、坐标的对应关系。

行政区来自国土交通省「[国土数値情報（行政区域データ）2026 年 1 月 1 日](https://nlftp.mlit.go.jp/ksj/gml/datalist/KsjTmplt-N03-2026.html)」加工，CC BY 4.0，原典标记「測量法に基づく国土地理院長承認（複製）R 7JHf 351」。代表站点与多边形匹配得到 9,045 个唯一结果。唯一落在面外的[大井競馬場前](https://www.tokyo-monorail.co.jp/sc/guidance/ooikeiba/index.html)采用官方站址。共 1,256 个都道府县与市区町村组合。

日常构建直接使用 [municipalities.tsv](municipalities.tsv)。如需重新从边界多边形计算，先生成站组表，把 [N03 原始包](https://nlftp.mlit.go.jp/ksj/gml/data/N03/N03-2026/N03-20260101_GML.zip) 放在 `scripts/osm_data/jp/`，安装 Shapely 2，运行 `python scripts/build_japan_municipalities.py` 再重建铁路库。约 766 MiB 的边界原包未放入离线压缩包。

## 全国线路处理

1. 先按运营商和线路拆分，扣除站台线段，连接坐标相同的轨道端点。从恰好接触两个站组的轨道中提取了 9,380 个站间路径。站内统一到代表站台中点，优先采用新干线站台。原数据中一段「えちぜん鉄道」与「三国芦原線」字段对调，解析时已纠正。
2. 对照线路图和站序处理 88 个多站分岔，补入 177 条连接。判断依据逐行保存在 [JR 东日本](branches-east.tsv)、[其他 JR](branches-jr.tsv)和[其他运营商](branches-other.tsv)三份核对表里。
3. 对跨线路、折线中段接续及通过站问题，按[接续表](connections.tsv)沿源数据顶点追踪 18 条连接。袋井至御厨统一了相差不到 30 厘米的轨道端点，仙石东北线在主线折线中插入分岔点。余下不连接第二个客站的短轨及[海峡线共轨段](https://www.jrhokkaido.co.jp/press/2015/151218-1.pdf)未另造客运边。
4. 同一站对在 RailGraph 中只使用一条边，优先新干线，再取较短轨迹。9,575 条记录归并为 9,529 个唯一站对，每对都有可反向读取的折线。全部站组均有连接。49 个独立网络中，主网含 8,368 站，冲绳单轨、部分有轨电车和缆车等独立保留，不凭空间距离虚构步行或跨海连线。

全国库保留日文站名和地名，新干线另有中文显示名。非新干线按线路类别设置 60、90 或 110 km/h 的模拟速度上限。轨迹来自原始数据，区间用时是估算值。全国库按里程寻路时可能转入距离更短的地方线。希望沿新干线一路乘坐时，请选用新干线库。

全国明细位于 `scripts/osm_data/jp/`。

| 文件 | 内容 |
| --- | --- |
| `station_groups.tsv` | 9,046 个站组的名称与代表坐标 |
| `station_lines.tsv` | 10,154 条车站代码记录，保留 176 个运营商、596 个运营商与线路组合及原始分类代码 |
| `links.tsv` | 9,575 条轨迹，含线路、运营商、里程及处理方式。`selected=1` 表示已写入全国库 |
| `review.tsv` | 68 组原本接触不足两个站组的轨道，18 组用于接续、2 组为海峡线共轨、48 组无独立客站对 |

## 新干线库

按 `N02_002=1` 提取[全规格新干线](https://www.westjr.co.jp/company/info/issue/data/pdf/data2025_10.pdf#page=1)，共 103 站、101 个无向区间。主网 98 站，[西九州新干线](https://www.jrkyushu.co.jp/company/info/business/project01.html)的 5 站单独连通。博多往武雄温泉的在来线接驳、山形和秋田的在来线直通段均未纳入。

| 线路 | 本库计入的区间 | 含两端站数 | 轨迹约长（公里） |
| --- | --- | ---: | ---: |
| 东海道 | 东京 — 新大阪 | 17 | 515.1 |
| 山阳 | 新大阪 — 博多 | 19 | 553.1 |
| 九州 | 博多 — 鹿儿岛中央 | 12 | 257.2 |
| 西九州 | 武雄温泉 — 长崎 | 5 | 66.1 |
| 东北 | 东京 — 新青森 | 23 | 675.4 |
| 北海道 | 新青森 — 新函馆北斗 | 4 | 148.8 |
| 上越 | 大宫 — 新潟 | 10 | 269.8 |
| 北陆 | 高崎 — 敦贺 | 19 | 470.6 |

- [stations.tsv](stations.tsv) 补充简体中文显示名和日文行政区，保留日文原名供搜索。中文译名由人工整理，部分站名与站址参考 JR 的[北海道站名](https://www.jrhokkaido.co.jp/global/cn/shinkansen/station.html)、[福井站名](https://www.westjr.co.jp/global/sc/with-expo2025/fukui/)和[燕三条站资料](https://www.jreast.co.jp/estation/station/info.aspx?StationCD=1018)。端点及多线交会站暂列为主要站。
- 沿原始 JGD2011 轨迹按球面距离累加里程，写入纬度在前的 Google Polyline 5。里程用于模拟，可能与计费里程不同。各线共用站只保存一次。跨线可达不代表有直达车次。
- 速度是每个区间的模拟上限。参考 [JR 东海](https://company.jr-central.co.jp/sustainability/materiality/service/)、[山阳](https://www.westjr.co.jp/company/info/issue/bsignal/25_vol_206/rail/)、[北陆](https://www.westjr.co.jp/global/tc/train/shinkansen/hokuriku-shinkansen/)、[九州](https://www.jrkyushu.co.jp/company/ir/library/fact_sheet/pdf/factsheets2017.pdf#page=3)、[西九州](https://www.jrkyushu.co.jp/common/inc/news/newtopics/__icsFiles/afieldfile/2022/06/10/0610daiyakaisei_hp_1.pdf#page=6)、[上越](https://www.jreast.co.jp/press/2022/20221216_ho02.pdf#page=2)和[东北](https://www.jreast.co.jp/morioka/e510/)的公开资料。东京附近按[早期资料](https://www.bousai.go.jp/jishin/syuto/syousai/pdf/15/shiryou2.pdf#page=15)及[局部提速公告](https://www.jreast.co.jp/press/2020/omiya/20201218_o01.pdf#page=2)估算。[青函隧道及共轨段](https://www.jrhokkaido.co.jp/corporate/shinkansen/specificity.html)简化为站间上限，未按信号区间细分。
