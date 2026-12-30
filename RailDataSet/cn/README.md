# Rail Focus 4.0 中国路网

[车站与区间数据库](rail_focus.db)和[车窗风景索引](window_scenery.tsv)与 Android 预置资源逐字节一致。[车站清单](stations.tsv)按地区排序，connections 表示相邻区间数。上一级目录的 rail_focus.db 是早期原始输入，保留作追溯旧站序之用。

本版收录 1,533 站、2,825 个双向区间，区间各有一条轨迹和一份风景索引。大陆路网与海南岛内路网独立。

这是模拟旅行路网。区间在表中只存一次，可双向行驶。应用把已有线路与站序、走向可核实的建设项目放在同一张图内。未核实的选址、线路所、无轨站和候选方案不作目的地。不用直线补通空缺，也不将同名异地站当成同一个车站。线路限速和模拟距离不等同于列车时刻表。

## 复核上次保留的 21 条记录

2026 年 12 月 27 日。逐一对照原始区间两端、工程资料与 [OpenStreetMap](https://www.openstreetmap.org/copyright) 2026 年 9 月 17 日快照。工程阶段与估算说明只用于追溯。

| 原记录 | 处理依据 |
| --- | --- |
| 江浦 | [现名浦口南](https://cbgc.scol.com.cn/news/7495247)，在全椒和南京南之间。[现场报道及交通部门答复](https://jsnews.jschina.com.cn/shms/201812/t20181228_2139553.shtml)证实建有客运设施但未启用。按已建站处理，沿沪蓉线原轨迹拆段。与林浦线浦口站分开。 |
| 禄口机场、溧水西、高淳 | [宁宣定测站序](https://www.ctdsb.net/c1666_202306/1787787.html)、[南京市交通运输局方案](https://www.nanjing.gov.cn/xxgkn/jytabljggk/2025njytabl/shirddbjy/202512/t20251205_5706213.html)、[机场接入进展](https://ccpit.nanjing.gov.cn/gzdt/202602/t20260202_5785415.html)、[安徽段走向](https://www.xuancheng.gov.cn/Content/show/1462529.html)。自南京站经这三站和宣州至宣城。按定测示意图估读 T3、石湫南、固城、狸桥附近站址，可能有公里级偏差。按沿线转弯点拟合曲线，参考 171.2 公里分摊里程。机场接入方案仍在深化，未将整个项目视为已获批开通。 |
| 潢川西 | 早期南信合的息县至商城之间设此点。对照[可研后站序](https://www.ahjinzhai.gov.cn/zwzx/jzyw/38904060.html)与[阜黄招标资料](https://ggzyfw.beijing.gov.cn/jyxxggjtbyqs/20261218/5831700.html)，两线在潢川南交会。保留一个节点，老票 ID 可解析。 |
| 江口、凤滩 | 原数据分别属于怀衡、黔张常。江口工程名已改为[月溪](https://www.longhuinews.cn/content/2018/11/08/6919341.html)，列为[货运站](https://hn.rednet.cn/c/2018/12/26/4800399.htm)，与贵州江口县无关。[黔张常客站清单](https://www.hunan.gov.cn/hnyw/zwdt/201911/t20191120_10522642.html)无凤滩、水沙坪，补回桑植。 |
| 深井、梧州蒙山 | 深井的原始两端是化稍营和张家口。[张大客专站序](https://m.cnr.cn/news/20191228/t20191228_524916929.html)不支持该点，不复用广东同名站。蒙山原始站序属日兰线，保留山东蒙山。[广西柳贺韶仍在前期](https://finance.sina.com.cn/roll/2026-09-15/doc-inirwmvy8775403.shtml)，找不到梧州同名客站的定线依据。 |
| 都兰、香日德、夏日哈、布曲 | 旧库标为青藏线。前三者无法与西格段铁路站序对应，[茶卡至都兰铁路仍见于建议](https://www.qhrd.gov.cn/yajy/202206/t20220606_203915.html)。[布曲河畔的雁石坪站](https://www.zgjtb.com/zhitong/2025-12/11/content_497768.html)已经在库，未查到另一座能上下车的布曲站。 |
| 甘南、镜泊湖、遵化西 | [甘南为公铁接驳无轨站](https://hlj.cnr.cn/shfz/20260216/t20260216_527528873.shtml)。[牡敦项目](https://www.mdj.gov.cn/mdjsrmzf/c100010/202612/c03_1070001.shtml)途经景区，[站序](https://cbgc.scol.com.cn/news/7420509)未列镜泊湖。[遵化交通部门](https://wenzheng.huanbohainews.com.cn/2025-01/13/content_50400845.html)披露津承尚未启动，旧库的遵化西、宽城南没有可核实的客站位置。 |

### 仍处于方案研究的五条线索

保留这些项目的来源供以后补录。尚未找到可同时核定站址和线路的资料，撤下旧坐标，不将它们当成已经确认的客运站。

- 魏县、成安、涉县南见[聊邯长早期贯通方案](https://www.sohu.com/a/574934482_121123773)、[魏县政府报告](https://www.wei.gov.cn/xxgk/show.php?cid=8&id=23735)、[成安初选站位](https://www.chengan.gov.cn/zfxxgk/view.jsp?id=20092&xxfl=0304)和[近期进度](https://railway.china.com.cn/2026-09/11/content_118691342.shtml)。涉县南旧点落在河南。勿用现有普铁站串成高铁线。
- 红碱淖是[包鄂榆拟设站](https://cbgc.scol.com.cn/news/7377726)。[项目仍在预可研阶段](https://nm.people.com.cn/n2/2026/0328/c192247-41536375.html)。旧点远在山西，不拿湖心或中鸡站代替。
- 辛泰旧点接钢城。[济莱](https://jtt.shandong.gov.cn/art/2023/1/3/art_12549_10307628.html)止于钢城，[南延莱临拟设新泰、蒙阴、孟良崮](https://gov.sdnews.com.cn/szyw/202609/t20260915_4738759.htm)。预可研尚未确定最终站址，辛泰线名和新泰站名不能混用。

## 全库抽查与更正

- [沈佳高铁沈白段](https://www.tonghuaxian.gov.cn/xw/yw/202509/t20250924_752395.html)按[开通公告](https://peoplerail.com/newszb/html/2025-09/29/content_2_56788.htm)补站，跳过越行站东韩家。[梅集铁路](https://jl.gov.cn/yaowen/202407/t20240709_3257344.html)接回通化、梅河口，向北接[四梅线东丰](https://mhk.gov.cn/xqxz/jcxxgk/zfgg/202603/W020260312314559097718.pdf#page=46)。两站原坐标均在远离本站的哈大线，恢复[德惠西、扶余北、双城北、哈尔滨西](https://www.openstreetmap.org/relation/3066901)的站序。普湾用现名[金普](https://www.sohu.com/a/469551793_162758)。
- [定远东属于合新](https://www.nra.gov.cn/xwzx/tpsp/tpxx/202512/t20251230_350326.shtml)，定远属于[京沪高铁](https://www.chinanews.com/cj/2011/05-24/3062869.shtml)。两站相距不足 500 米，不作同站换乘。[太湖西在江苏无锡](https://www.wuxi.gov.cn/doc/2025/03/27/4530269.shtml)，按[工程分段速度](https://jsggzy.jszwfw.gov.cn/jyxx/003002/003002001/20250731/e84b891955274721ba509c3d0466dab2.html)接惠山、宜兴。安徽太湖南保留原线路。
- 西成客专[阿房宫改西安西](https://www.xixianxinqu.gov.cn/xwzx/xcdt/63e5ffaff8fd1c4c213eeb57.html)。兰新高铁按[民和南、海东、海东西](https://www.rmzxw.com.cn/c/2020-10-11/2684441.shtml)接续，移除错误普铁连线。京哈线取[蓟州站](https://www.openstreetmap.org/node/1799763620)，不混用蓟州北。郑渝线[保康县](https://www.syiptv.com/article/show/184152)与内蒙古保康分开。
- 对照[巴东北与巴东](https://www.cnhubei.com/content/2022-02/28/content_14535642.html)、[绅坊与乐清东](https://news.66wz.com/system/2021/10/26/105413705.shtml)、[鳌江与平阳](https://zjnews.zjol.com.cn/zjnews/zjxw/202012/t20201229_21891494.shtml)、[原郑州南与郑州航空港](https://www.zhengzhou.gov.cn/news7/6440917.jhtml)、[万安县](https://www.thepaper.cn/newsDetail_forward_8786511)、[自贡](https://www.cq.gov.cn/zt/cyscjjq/zcwj/gjjzc/202112/W020211223851055502560.pdf#page=25)和[成宜高铁](https://wap.sasac.gov.cn/n2588025/n2588124/c29663009/content.html)，去除重复节点。旧 ID 只用于关联历史记录。
- 排除[大秦煤运线](https://www.nea.gov.cn/2012-01/31/c_131382453.htm)阳原、化稍营，[石太线获鹿线路所](https://www.jprailfan.com/toolst/stat/index.php?linename=石太客专线)、[大西线长风街线路所](https://www.china-emu.cn/RailRoads/Line/?LineName=大西高速铁路)、[马皇技术站](https://www.aiib.org/en/projects/details/2026/_download/China/CN-China-ASEAN-Sea-Rail-Multimodal-Logistics-Project-ESIA.pdf#page=108)、[邯郸南区段站](https://m.fx361.com/news/2013/0514/14714992.html)、松木货站。不把[港区北地铁站](https://www.zzmetro.com/lines/query/station/zid/10945)接上国铁，不把[太绥选线未列的清徐南](https://cbgc.scol.com.cn/news/7589440)接到其他普铁。
- 更正[台前东归属河南濮阳](https://www.puyang.gov.cn/content/2026/1365576.html)等行政区错误，按车站坐标与 OSM 行政边界核查。统一名称与显示名，站名字段不带“站”，显示名带一个“站”。主键不作搜索用。
- 区间里程不能短于显示轨迹。旧算法中漏计的站内连接段按轨迹补齐，保留已有的较长计价里程。快照没有铁路走向的地方不按坐标最近原则接站。全库做结构检查，未逐一核对所有车站的在售车次。

## 构建与检验

[补线顺序与依赖](../../docs/RAIL_LINK_SOURCES.md)记录了上游步骤。要复现本次更新，以 4.0 整理前的应用库为输入（online-sync 的 cd81d56a 或 main 的 ef7a53d7），运行以下命令。仅验证已提交版本时，运行最后两条即可。

```shell
python scripts/prepare_china_rail.py --apply
python scripts/build_window_scenery.py
python scripts/check_edges.py
python scripts/package_china_rail.py
python scripts/package_china_rail.py --check
python scripts/test_china_rail.py
```

建库脚本没有 --apply 时只在内存中试算。脚本按站点 ID 与线路关系读取 OSM，来源编号保存在 [prepare_china_rail.py](../../scripts/prepare_china_rail.py)。站址、站序和限速仍可能随工程调整，请勿用于购票或导航。© [OpenStreetMap 贡献者](https://www.openstreetmap.org/copyright)，ODbL。
