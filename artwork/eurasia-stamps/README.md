# 欧亚铁道纪念章

[打开本地图册](index.html) 可按地区、城市、站名或铭文查找。选中一枚可放大、用左右方向键翻看，或直接保存 SVG。移动图册时请把整个文件夹放在一起。

共 100 枚城市印章，俄罗斯 28 枚，欧洲其他地区 72 枚。按城市设计，同城车站共用一枚。站点示例覆盖欧亚预备数据中 15 条走廊的两端和西伯利亚铁路经典主线的 17 个站点。

## 图稿

每个 `stamps/*.svg` 都是独立的透明底矢量印章。沿用 Rail Focus 护照的 160 × 160 画布、11 种章框和 5 种印泥色。章首使用「铁道纪念」和国家代码，底栏用当地城市名展示字距，未填写到访日期。文字保留可编辑格式，字形取决于本机字体。

中心图案在 `id="emblem"` 的 48 × 48 子画布内，包含三个路径。轮廓 `outline` 用 2.2 线宽和 16% 淡墨填充，细节 `lines` 用 1.9 线宽，实墨 `solid` 按奇偶规则留出镂空。提取图案时可直接取三段路径的 `d` 属性。横长方形站名章在色块上使用纸色反白。

## 城市与车站

[对照表](catalog.tsv) 每行对应一枚印章。城市中文名、当地名、原始近邻地名分别为 `city`、`local`、`place`。站名及 ID 为 `station`、`station_id`，另一个代表站记在 `station_alt`、`station_alt_id`。莫斯科的两座始发站共用红场彩顶。伊斯坦布尔的 Sirkeci 铁路站在原表中缺少近邻地名，此处保留空值。

站名和 ID 仅为图稿索引，不代表实际运营状况。图稿与 App、数据库和到访记录完全分开。

数据参照 [RailDataSet/eur 的来源说明](../../RailDataSet/eur/README.md) 及其中的站表、走廊和主线站序。车站数据 © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)，按 [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/) 提供。近邻地名 © [GeoNames](https://www.geonames.org/)，按 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) 提供。
