# 出发站与历史站点核查

2026 年 12 月 26 日。从旧库的 97 条孤立记录出发，先查各站所在线路的站序，再用工程资料和 [OpenStreetMap 贡献者的铁路数据](https://www.openstreetmap.org/copyright)检查站址与轨迹。应用为模拟旅程统一收录已有线路和走向明确的建设项目。文中工程进度只供复查来源，数据库沿用原有线路类型，界面不区分开通状态。

- [客运补线与建库顺序](RAIL_LINK_SOURCES.md)记录原有路网修复。
- [各地工程站序和走向](RAIL_FUTURE_SOURCES.md)记录跨区域项目。
- [华东、华南及两湖站点](RAIL_STATION_CHECKS_SOUTH.md)记录同名、工程名和不确定站点。

本节记录首轮调查。后续逐站复核及最终数字见 [4.0 中国路网](../RailDataSet/cn/README.md)。

原有 97 条孤立记录中，65 条接入路网，5 条与同站重复记录合并，6 条因无客运功能删除，21 条保留且暂不连线。另补入 25 座车站，移除青藏线 8 座无人会让站并保留轨迹。首轮更新后共 1,558 座车站、2,910 个双向区间。海南岛内路网独立。

## 搜索与旧记录

- [上海松江](https://www.shanghai.gov.cn/nw4411/20241217/f322c0d1b5bc48ac9f07e84660c40723.html)、[杜尔伯特](https://www.12306.cn/mormhweb/zxdtzz/201803/t20180319_380329.html)、[香港西九龙](https://www.hyd.gov.hk/sc/our_projects/railway_projects/xrl/index.html)、松山湖北、佛肇分别统一到同站址的有线记录。松江南、泰康、西九龙、松山湖北、珠三角枢纽机场等重复主键只供历史数据关联。西九龙的高铁由福田进入，[港铁车站资料](https://www.highspeed.mtr.com.hk/sc/guide/wek.html)不支持将东铁线接到该站。
- 搜索只匹配现名和地区。定位和选站以区间端点为准。未接入的站不自动跳转到邻站。车票与手账优先使用现库记录，删除的站从当次行程保存的路线中按 ID 读取。

## 无客运功能的站点

- [湖南省政府列出的全部客运站](https://www.hunan.gov.cn/hnszf/szf/zfld/cxq/hd_97829/201812/t20181226_5247676.html)与[核定站名](https://www.longhuinews.cn/content/2018/11/08/6919341.html)相互对照，麻元即咸塘，属于怀衡铁路非客运站。阿荣旗旧站对应[扎阿货运线](https://m.thepaper.cn/newsDetail_forward_12818071)，见[当地开通报道](https://inews.nmgnews.com.cn/system/2016/04/03/011938613.shtml)。
- [河南省公共资源交易中心](https://hnsggzyjy.henan.gov.cn/jyxx/002001/002001001/20250912/93f17516-3949-4f1d-b5ed-450222453410.html)所列珏山是线路所。安徽八斗为合新铁路越行站，见[工程资料](https://m.thepaper.cn/baijiahao_9653136)及[国家铁路局开通公告](https://www.nra.gov.cn/xwzx/tpsp/tpxx/202512/t20251230_350326.shtml)。
- 对照[青藏线格拉段电气化报告](https://drc.xizang.gov.cn/zwgk_1941/tz/201904/P020200909427483801183.pdf#page=159)、[西藏日报对无人站的介绍](https://www.xzxw.com/2026zt/content_6930619.html)和[旅客乘降站序](https://wlt.xizang.gov.cn/xccx/lytg/202512/t20251211_513705.html)，保留雁石坪、安多、那曲之间的线路走向。不将沿途无人会让站布玛德、布强格、唐古拉北、唐古拉、唐古拉南、扎加藏布、托居、措那湖以及重复的唐古拉山作为目的地。[达琼果](https://www.openstreetmap.org/node/7296234980)亦属无人车站。

## 首轮待核查记录（已复核）

| 区域 | 依据及限制 |
| --- | --- |
| 冀豫 | [邯长等铁路研究](https://railway.china.com.cn/2026-09/11/content_118691342.shtml)涉及涉县南、魏县、成安一带。[津承铁路答复](https://wenzheng.huanbohainews.com.cn/2024-03/05/content_50309835.html)涉及遵化西。缺少可落图的站址与定线。深井尚未找到与原始坐标相符的客运站。 |
| 豫南 | [南信合可研获批后的站序](https://www.ahjinzhai.gov.cn/zwzx/jzyw/38904060.html)采用罗山、息县、潢川南。没有资料能确认旧库的潢川西与潢川南为同一站址，暂不合并。 |
| 东北 | [甘南无轨站](https://hlj.cnr.cn/shfz/20260216/t20260216_527528873.shtml)位于黑龙江齐齐哈尔，修正原省份。甘南的公铁接驳与[扎阿铁路货运](https://inews.nmgnews.com.cn/system/2016/04/03/011938613.shtml)不足以证明两地已有铁路客运衔接。镜泊湖见[牡敦铁路规划进展](https://www.mdj.gov.cn/mdjsrmzf/c100010/202612/c03_1070001.shtml)。 |
| 西部 | 红碱淖见[包鄂榆前期研究](https://cbgc.scol.com.cn/news/7377726)和[榆林规划](https://www.yl.gov.cn/zwgk/fdzdgknr/ghjh/fzgh/202105/P020231116518927933222.pdf#page=11)，修正为陕西榆林。江口见[铜仁铁路规划](https://www.tongren.gov.cn/2025/0309/332586.shtml)。尚未核实都兰、香日德、夏日哈、布曲的客运站址。 |
| 山东 | [济莱高铁站序](https://jtt.shandong.gov.cn/art/2023/1/3/art_12549_10307628.html)中未见辛泰，不能把线路简称直接认作车站。 |
