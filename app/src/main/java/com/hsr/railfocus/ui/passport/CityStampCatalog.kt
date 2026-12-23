package com.hsr.railfocus.ui.passport

import kotlin.math.abs
import kotlin.random.Random

/**
 * 中国铁路城市特色印章图鉴目录：
 * - 为 160+ 座热门高铁/铁路城市提供专属地标图腾与四字风物铭文；
 * - 未单独列出的小城自动按所属省份匹配地域风物图腾，确保全国 550+ 站城均有考究的纪念章。
 */
object CityStampCatalog {

    private val CITY_EMBLEMS: Map<String, Pair<StampEmblemType, String>> = mapOf(
        // 直辖市 & 港澳台
        "北京" to (StampEmblemType.TEMPLE_OF_HEAVEN to "天坛祈年"),
        "上海" to (StampEmblemType.ORIENTAL_PEARL to "东方明珠"),
        "天津" to (StampEmblemType.TIANJIN_EYE to "津门之眼"),
        "重庆" to (StampEmblemType.HONGYA_STILT_HOUSE to "山城洪崖"),
        "香港" to (StampEmblemType.BRIDGE_HARBOR to "维港明珠"),
        "澳门" to (StampEmblemType.BRIDGE_HARBOR to "莲花濠江"),
        "台北" to (StampEmblemType.SHENZHEN_SKYLINE to "宝岛晴岚"),

        // 广东 & 珠三角
        "广州" to (StampEmblemType.CANTON_TOWER to "羊城蛮腰"),
        "深圳" to (StampEmblemType.SHENZHEN_SKYLINE to "鹏城春笋"),
        "珠海" to (StampEmblemType.BRIDGE_HARBOR to "伶仃长虹"),
        "佛山" to (StampEmblemType.PORCELAIN_VASE to "石湾陶韵"),
        "东莞" to (StampEmblemType.SHENZHEN_SKYLINE to "莞邑新姿"),
        "中山" to (StampEmblemType.ANCIENT_COURTYARD to "香山故里"),
        "惠州" to (StampEmblemType.WEST_LAKE_PAGODA to "岭南西湖"),
        "汕头" to (StampEmblemType.LIGHTHOUSE_SAIL to "鮀城归帆"),
        "潮州" to (StampEmblemType.PORCELAIN_VASE to "凤城瓷茶"),
        "湛江" to (StampEmblemType.COCONUT_PALM to "港城椰韵"),
        "韶关" to (StampEmblemType.PINE_MOUNTAIN to "丹霞赤壁"),
        "肇庆" to (StampEmblemType.KARST_PEAKS to "星湖七岩"),

        // 江苏
        "南京" to (StampEmblemType.ZHONGSHAN_GATE to "金陵城垣"),
        "苏州" to (StampEmblemType.SUZHOU_GARDEN to "姑苏园林"),
        "无锡" to (StampEmblemType.SUZHOU_GARDEN to "太湖鼋头"),
        "常州" to (StampEmblemType.WEST_LAKE_PAGODA to "龙城天宁"),
        "扬州" to (StampEmblemType.SUZHOU_GARDEN to "瘦西湖桥"),
        "镇江" to (StampEmblemType.WEST_LAKE_PAGODA to "金山江天"),
        "南通" to (StampEmblemType.LIGHTHOUSE_SAIL to "江海狼山"),
        "徐州" to (StampEmblemType.ANCIENT_COURTYARD to "彭城汉韵"),
        "连云港" to (StampEmblemType.LIGHTHOUSE_SAIL to "花果山海"),
        "淮安" to (StampEmblemType.SUZHOU_GARDEN to "运河之都"),
        "盐城" to (StampEmblemType.LIGHTHOUSE_SAIL to "黄海湿翼"),
        "泰州" to (StampEmblemType.SUZHOU_GARDEN to "凤城水韵"),
        "昆山" to (StampEmblemType.SUZHOU_GARDEN to "周庄水巷"),
        "宜兴" to (StampEmblemType.PORCELAIN_VASE to "紫砂陶都"),

        // 浙江
        "杭州" to (StampEmblemType.WEST_LAKE_PAGODA to "西湖雷峰"),
        "宁波" to (StampEmblemType.LIGHTHOUSE_SAIL to "甬港书香"),
        "温州" to (StampEmblemType.LIGHTHOUSE_SAIL to "瓯江孤屿"),
        "绍兴" to (StampEmblemType.SUZHOU_GARDEN to "乌篷兰亭"),
        "嘉兴" to (StampEmblemType.SUZHOU_GARDEN to "南湖烟雨"),
        "湖州" to (StampEmblemType.BAMBOO_TEA to "竹海太湖"),
        "金华" to (StampEmblemType.ANCIENT_COURTYARD to "婺州双龙"),
        "义乌" to (StampEmblemType.HIGH_SPEED_BRIDGE to "丝路商港"),
        "台州" to (StampEmblemType.PINE_MOUNTAIN to "天台云雾"),
        "舟山" to (StampEmblemType.LIGHTHOUSE_SAIL to "东海千岛"),
        "丽水" to (StampEmblemType.PINE_MOUNTAIN to "浙南梯田"),
        "衢州" to (StampEmblemType.ANCIENT_COURTYARD to "南孔圣地"),
        "安吉" to (StampEmblemType.BAMBOO_TEA to "白茶竹海"),

        // 四川
        "成都" to (StampEmblemType.PANDA to "锦官熊猫"),
        "绵阳" to (StampEmblemType.PANDA to "涪城诗韵"),
        "乐山" to (StampEmblemType.PINE_MOUNTAIN to "凌云大佛"),
        "峨眉山" to (StampEmblemType.PINE_MOUNTAIN to "金顶佛光"),
        "都江堰" to (StampEmblemType.RIVER_WATERFALL to "千秋古堰"),
        "宜宾" to (StampEmblemType.BAMBOO_TEA to "蜀南竹海"),
        "泸州" to (StampEmblemType.RIVER_WATERFALL to "酒城江韵"),
        "德阳" to (StampEmblemType.ANCIENT_COURTYARD to "三星古蜀"),
        "雅安" to (StampEmblemType.PANDA to "熊猫故里"),
        "广元" to (StampEmblemType.PINE_MOUNTAIN to "剑门雄关"),
        "西昌" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "邛海月城"),
        "攀枝花" to (StampEmblemType.PINE_MOUNTAIN to "阳光花城"),
        "南充" to (StampEmblemType.ANCIENT_COURTYARD to "阆中古城"),
        "自贡" to (StampEmblemType.ANCIENT_COURTYARD to "千年盐都"),

        // 陕西
        "西安" to (StampEmblemType.TERRACOTTA_PAGODA to "长安雁塔"),
        "咸阳" to (StampEmblemType.TERRACOTTA_PAGODA to "秦风渭水"),
        "宝鸡" to (StampEmblemType.ANCIENT_COURTYARD to "青铜陈仓"),
        "延安" to (StampEmblemType.TERRACOTTA_PAGODA to "宝塔圣地"),
        "汉中" to (StampEmblemType.PINE_MOUNTAIN to "汉水秦巴"),
        "华阴" to (StampEmblemType.PINE_MOUNTAIN to "西岳华山"),
        "渭南" to (StampEmblemType.PINE_MOUNTAIN to "华岳秦东"),
        "榆林" to (StampEmblemType.DESERT_CAMEL to "塞上驼城"),

        // 湖北 & 湖南 & 江西
        "武汉" to (StampEmblemType.YELLOW_CRANE_TOWER to "江城黄鹤"),
        "宜昌" to (StampEmblemType.RIVER_WATERFALL to "三峡平湖"),
        "襄阳" to (StampEmblemType.ZHONGSHAN_GATE to "铁打襄阳"),
        "荆州" to (StampEmblemType.ZHONGSHAN_GATE to "楚风古城"),
        "十堰" to (StampEmblemType.PINE_MOUNTAIN to "武当仙山"),
        "恩施" to (StampEmblemType.KARST_PEAKS to "清江峡谷"),
        "黄冈" to (StampEmblemType.TENGWANG_PAVILION to "东坡赤壁"),
        "长沙" to (StampEmblemType.TENGWANG_PAVILION to "星城岳麓"),
        "岳阳" to (StampEmblemType.TENGWANG_PAVILION to "洞庭名楼"),
        "张家界" to (StampEmblemType.PINE_MOUNTAIN to "武陵奇峰"),
        "衡阳" to (StampEmblemType.PINE_MOUNTAIN to "南岳衡山"),
        "株洲" to (StampEmblemType.INDUSTRIAL_STEAM_LOCO to "电力机车"),
        "湘潭" to (StampEmblemType.LOTUS_SPRING to "莲城湘韵"),
        "凤凰" to (StampEmblemType.HONGYA_STILT_HOUSE to "沱江吊脚"),
        "郴州" to (StampEmblemType.KARST_PEAKS to "东江雾漫"),
        "南昌" to (StampEmblemType.TENGWANG_PAVILION to "滕王高阁"),
        "景德镇" to (StampEmblemType.PORCELAIN_VASE to "千年瓷都"),
        "九江" to (StampEmblemType.PINE_MOUNTAIN to "匡庐云瀑"),
        "上饶" to (StampEmblemType.PINE_MOUNTAIN to "三清婺源"),
        "赣州" to (StampEmblemType.ZHONGSHAN_GATE to "宋城八境"),
        "吉安" to (StampEmblemType.PINE_MOUNTAIN to "井冈翠竹"),

        // 福建
        "福州" to (StampEmblemType.ANCIENT_COURTYARD to "三坊七巷"),
        "厦门" to (StampEmblemType.COCONUT_PALM to "鹭岛琴声"),
        "泉州" to (StampEmblemType.LIGHTHOUSE_SAIL to "刺桐古港"),
        "武夷山" to (StampEmblemType.BAMBOO_TEA to "岩茶九曲"),
        "漳州" to (StampEmblemType.ANCIENT_COURTYARD to "闽南土楼"),
        "莆田" to (StampEmblemType.LIGHTHOUSE_SAIL to "湄洲妈祖"),
        "平潭" to (StampEmblemType.BRIDGE_HARBOR to "海峡蓝眼"),

        // 山东
        "济南" to (StampEmblemType.LOTUS_SPRING to "泉城荷韵"),
        "青岛" to (StampEmblemType.LIGHTHOUSE_SAIL to "琴岛栈桥"),
        "泰安" to (StampEmblemType.PINE_MOUNTAIN to "东岳泰山"),
        "烟台" to (StampEmblemType.LIGHTHOUSE_SAIL to "蓬莱仙阁"),
        "威海" to (StampEmblemType.LIGHTHOUSE_SAIL to "山海灯塔"),
        "曲阜" to (StampEmblemType.ANCIENT_COURTYARD to "圣城杏坛"),
        "济宁" to (StampEmblemType.ANCIENT_COURTYARD to "运河孔孟"),
        "淄博" to (StampEmblemType.PORCELAIN_VASE to "齐风琉璃"),
        "潍坊" to (StampEmblemType.LIGHTHOUSE_SAIL to "鸢都晴空"),
        "日照" to (StampEmblemType.LIGHTHOUSE_SAIL to "日出初光"),
        "临沂" to (StampEmblemType.PINE_MOUNTAIN to "沂蒙山水"),

        // 安徽 & 河南
        "合肥" to (StampEmblemType.LOTUS_SPRING to "庐州巢湖"),
        "黄山" to (StampEmblemType.PINE_MOUNTAIN to "奇松云海"),
        "芜湖" to (StampEmblemType.RIVER_WATERFALL to "皖江半城"),
        "安庆" to (StampEmblemType.WEST_LAKE_PAGODA to "振风古塔"),
        "池州" to (StampEmblemType.PINE_MOUNTAIN to "九华佛山"),
        "宣城" to (StampEmblemType.BAMBOO_TEA to "宣纸诗山"),
        "蚌埠" to (StampEmblemType.HIGH_SPEED_BRIDGE to "淮畔铁枢"),
        "郑州" to (StampEmblemType.TERRACOTTA_PAGODA to "二七中原"),
        "洛阳" to (StampEmblemType.ANCIENT_COURTYARD to "神都龙门"),
        "开封" to (StampEmblemType.ANCIENT_COURTYARD to "汴京清明"),
        "安阳" to (StampEmblemType.ANCIENT_COURTYARD to "殷墟甲骨"),
        "信阳" to (StampEmblemType.BAMBOO_TEA to "毛尖茶韵"),
        "南阳" to (StampEmblemType.ANCIENT_COURTYARD to "卧龙古宛"),
        "商丘" to (StampEmblemType.ZHONGSHAN_GATE to "商祖古城"),

        // 河北 & 山西
        "石家庄" to (StampEmblemType.HIGH_SPEED_BRIDGE to "太行铁枢"),
        "秦皇岛" to (StampEmblemType.LIGHTHOUSE_SAIL to "山海雄关"),
        "唐山" to (StampEmblemType.INDUSTRIAL_STEAM_LOCO to "铁道摇篮"),
        "保定" to (StampEmblemType.ANCIENT_COURTYARD to "直隶古莲"),
        "承德" to (StampEmblemType.TEMPLE_OF_HEAVEN to "避暑山庄"),
        "张家口" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "雪国大境"),
        "邯郸" to (StampEmblemType.ANCIENT_COURTYARD to "赵都丛台"),
        "正定" to (StampEmblemType.TERRACOTTA_PAGODA to "古城四塔"),
        "太原" to (StampEmblemType.ANCIENT_COURTYARD to "晋阳古韵"),
        "大同" to (StampEmblemType.ANCIENT_COURTYARD to "云冈石窟"),
        "平遥" to (StampEmblemType.ZHONGSHAN_GATE to "日昇古城"),
        "晋中" to (StampEmblemType.ANCIENT_COURTYARD to "晋商大院"),
        "运城" to (StampEmblemType.TENGWANG_PAVILION to "鹳雀河东"),
        "临汾" to (StampEmblemType.RIVER_WATERFALL to "壶口飞瀑"),

        // 东北三省
        "沈阳" to (StampEmblemType.INDUSTRIAL_STEAM_LOCO to "盛京铁魂"),
        "大连" to (StampEmblemType.LIGHTHOUSE_SAIL to "星海灯塔"),
        "丹东" to (StampEmblemType.BRIDGE_HARBOR to "鸭绿断桥"),
        "鞍山" to (StampEmblemType.INDUSTRIAL_STEAM_LOCO to "钢都千山"),
        "锦州" to (StampEmblemType.LIGHTHOUSE_SAIL to "笔架辽西"),
        "长春" to (StampEmblemType.INDUSTRIAL_STEAM_LOCO to "北国车城"),
        "吉林" to (StampEmblemType.ST_SOPHIA_DOME to "松花雾凇"),
        "延吉" to (StampEmblemType.PINE_MOUNTAIN to "长白天池"),
        "白山" to (StampEmblemType.PINE_MOUNTAIN to "长白雪松"),
        "哈尔滨" to (StampEmblemType.ST_SOPHIA_DOME to "冰城穹顶"),
        "齐齐哈尔" to (StampEmblemType.ST_SOPHIA_DOME to "鹤城嫩江"),
        "牡丹江" to (StampEmblemType.ST_SOPHIA_DOME to "雪乡镜泊"),
        "大庆" to (StampEmblemType.INDUSTRIAL_STEAM_LOCO to "百湖油城"),
        "佳木斯" to (StampEmblemType.ST_SOPHIA_DOME to "华夏东极"),

        // 广西 & 海南 & 云南 & 贵州
        "桂林" to (StampEmblemType.KARST_PEAKS to "漓江象山"),
        "阳朔" to (StampEmblemType.KARST_PEAKS to "十里画廊"),
        "南宁" to (StampEmblemType.KARST_PEAKS to "绿城青秀"),
        "柳州" to (StampEmblemType.KARST_PEAKS to "百里柳江"),
        "北海" to (StampEmblemType.COCONUT_PALM to "银滩涠洲"),
        "三亚" to (StampEmblemType.COCONUT_PALM to "天涯椰韵"),
        "海口" to (StampEmblemType.COCONUT_PALM to "骑楼椰风"),
        "万宁" to (StampEmblemType.COCONUT_PALM to "环岛踏浪"),
        "琼海" to (StampEmblemType.COCONUT_PALM to "博鳌听涛"),
        "昆明" to (StampEmblemType.PINE_MOUNTAIN to "春城滇池"),
        "大理" to (StampEmblemType.WEST_LAKE_PAGODA to "苍山三塔"),
        "丽江" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "玉龙雪山"),
        "香格里拉" to (StampEmblemType.POTALA_PALACE to "松赞林韵"),
        "迪庆" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "梅里雪峰"),
        "西双版纳" to (StampEmblemType.COCONUT_PALM to "雨林孔雀"),
        "普洱" to (StampEmblemType.BAMBOO_TEA to "茶马古道"),
        "红河" to (StampEmblemType.PINE_MOUNTAIN to "元阳梯田"),
        "贵阳" to (StampEmblemType.TENGWANG_PAVILION to "甲秀筑城"),
        "安顺" to (StampEmblemType.RIVER_WATERFALL to "黄果飞瀑"),
        "遵义" to (StampEmblemType.BAMBOO_TEA to "黔北茶山"),
        "凯里" to (StampEmblemType.HONGYA_STILT_HOUSE to "千户苗寨"),

        // 西北 & 内蒙古 & 西藏
        "拉萨" to (StampEmblemType.POTALA_PALACE to "雪域布宫"),
        "林芝" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "南迦巴瓦"),
        "日喀则" to (StampEmblemType.POTALA_PALACE to "珠峰圣域"),
        "乌鲁木齐" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "天山雪峰"),
        "吐鲁番" to (StampEmblemType.DESERT_CAMEL to "火焰葡萄"),
        "喀什" to (StampEmblemType.DESERT_CAMEL to "丝路古城"),
        "伊宁" to (StampEmblemType.GRASSLAND_YURT to "塞外江南"),
        "哈密" to (StampEmblemType.DESERT_CAMEL to "东疆瓜乡"),
        "兰州" to (StampEmblemType.BRIDGE_HARBOR to "中山铁桥"),
        "敦煌" to (StampEmblemType.DESERT_CAMEL to "鸣沙飞天"),
        "嘉峪关" to (StampEmblemType.ZHONGSHAN_GATE to "天下雄关"),
        "张掖" to (StampEmblemType.DESERT_CAMEL to "七彩丹霞"),
        "天水" to (StampEmblemType.PINE_MOUNTAIN to "麦积烟雨"),
        "酒泉" to (StampEmblemType.DESERT_CAMEL to "丝路飞天"),
        "西宁" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "青海碧波"),
        "格尔木" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "昆仑天路"),
        "银川" to (StampEmblemType.DESERT_CAMEL to "塞上贺兰"),
        "中卫" to (StampEmblemType.DESERT_CAMEL to "沙坡黄河"),
        "呼和浩特" to (StampEmblemType.GRASSLAND_YURT to "青城穹庐"),
        "包头" to (StampEmblemType.GRASSLAND_YURT to "鹿城敕勒"),
        "呼伦贝尔" to (StampEmblemType.GRASSLAND_YURT to "北疆草海"),
        "鄂尔多斯" to (StampEmblemType.DESERT_CAMEL to "响沙暖城"),
        "赤峰" to (StampEmblemType.GRASSLAND_YURT to "红山玉龙"),
        "满洲里" to (StampEmblemType.ST_SOPHIA_DOME to "欧亚边城"),
    )

    private val PROVINCE_FALLBACK: Map<String, Pair<StampEmblemType, String>> = mapOf(
        "北京市" to (StampEmblemType.TEMPLE_OF_HEAVEN to "京华风韵"),
        "天津市" to (StampEmblemType.TIANJIN_EYE to "津门海河"),
        "上海市" to (StampEmblemType.ORIENTAL_PEARL to "申城浦江"),
        "重庆市" to (StampEmblemType.HONGYA_STILT_HOUSE to "巴渝山城"),
        "香港特别行政区" to (StampEmblemType.BRIDGE_HARBOR to "香江维港"),
        "澳门特别行政区" to (StampEmblemType.BRIDGE_HARBOR to "濠江风华"),
        "台湾省" to (StampEmblemType.LIGHTHOUSE_SAIL to "宝岛山海"),
        "广东省" to (StampEmblemType.CANTON_TOWER to "岭南风华"),
        "广西壮族自治区" to (StampEmblemType.KARST_PEAKS to "八桂山水"),
        "海南省" to (StampEmblemType.COCONUT_PALM to "琼岛椰韵"),
        "四川省" to (StampEmblemType.PANDA to "天府巴蜀"),
        "云南省" to (StampEmblemType.PINE_MOUNTAIN to "彩云之南"),
        "贵州省" to (StampEmblemType.RIVER_WATERFALL to "黔山秀水"),
        "西藏自治区" to (StampEmblemType.POTALA_PALACE to "雪域天路"),
        "新疆维吾尔自治区" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "天山丝路"),
        "青海省" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "三江昆仑"),
        "甘肃省" to (StampEmblemType.DESERT_CAMEL to "河西丝路"),
        "宁夏回族自治区" to (StampEmblemType.DESERT_CAMEL to "塞上江南"),
        "内蒙古自治区" to (StampEmblemType.GRASSLAND_YURT to "敕勒草原"),
        "陕西省" to (StampEmblemType.TERRACOTTA_PAGODA to "三秦古韵"),
        "山西省" to (StampEmblemType.ANCIENT_COURTYARD to "表里山河"),
        "河北省" to (StampEmblemType.HIGH_SPEED_BRIDGE to "燕赵铁道"),
        "河南省" to (StampEmblemType.ANCIENT_COURTYARD to "中原厚土"),
        "山东省" to (StampEmblemType.LIGHTHOUSE_SAIL to "齐鲁山海"),
        "江苏省" to (StampEmblemType.SUZHOU_GARDEN to "水韵江苏"),
        "浙江省" to (StampEmblemType.WEST_LAKE_PAGODA to "诗画江南"),
        "安徽省" to (StampEmblemType.PINE_MOUNTAIN to "徽风皖韵"),
        "福建省" to (StampEmblemType.BAMBOO_TEA to "山海闽韵"),
        "江西省" to (StampEmblemType.PORCELAIN_VASE to "赣鄱风雅"),
        "湖北省" to (StampEmblemType.YELLOW_CRANE_TOWER to "荆楚江汉"),
        "湖南省" to (StampEmblemType.TENGWANG_PAVILION to "潇湘云水"),
        "辽宁省" to (StampEmblemType.INDUSTRIAL_STEAM_LOCO to "辽海铁风"),
        "吉林省" to (StampEmblemType.PINE_MOUNTAIN to "松江林海"),
        "黑龙江省" to (StampEmblemType.ST_SOPHIA_DOME to "龙江雪原"),
    )

    private val PROVINCE_SHORT_CODE: Map<String, String> = mapOf(
        "北京市" to "京", "天津市" to "津", "河北省" to "冀", "山西省" to "晋",
        "内蒙古自治区" to "蒙", "辽宁省" to "辽", "吉林省" to "吉", "黑龙江省" to "黑",
        "上海市" to "沪", "江苏省" to "苏", "浙江省" to "浙", "安徽省" to "皖",
        "福建省" to "闽", "江西省" to "赣", "山东省" to "鲁", "河南省" to "豫",
        "湖北省" to "鄂", "湖南省" to "湘", "广东省" to "粤", "广西壮族自治区" to "桂",
        "海南省" to "琼", "重庆市" to "渝", "四川省" to "川", "贵州省" to "贵",
        "云南省" to "云", "西藏自治区" to "藏", "陕西省" to "陕", "甘肃省" to "甘",
        "青海省" to "青", "宁夏回族自治区" to "宁", "新疆维吾尔自治区" to "新",
        "台湾省" to "台", "香港特别行政区" to "港", "澳门特别行政区" to "澳",
    )

    fun resolve(city: String, province: String): CityStampSpec {
        val normalizedCity = city.trim().removeSuffix("市")
        val direct = CITY_EMBLEMS[normalizedCity]
            ?: CITY_EMBLEMS.entries.firstOrNull { (k, _) ->
                normalizedCity.startsWith(k) || k.startsWith(normalizedCity) && normalizedCity.length >= 2
            }?.value
        val (emblem, motif) = direct
            ?: PROVINCE_FALLBACK[province]
            ?: (StampEmblemType.HIGH_SPEED_BRIDGE to "铁道山河")

        val hash = abs(normalizedCity.hashCode()).coerceAtLeast(0)
        val ink = PassportPalette.StampInks[hash % PassportPalette.StampInks.size]
        // 让几条常见线路的相邻大站有各自的造型，其他城市按名称稳定选版。
        val shape = when (normalizedCity) {
            "上海" -> StampShapeStyle.TICKET_STUB
            "成都" -> StampShapeStyle.ROSETTE
            "西安" -> StampShapeStyle.STATION_ARCH
            "重庆" -> StampShapeStyle.SHIELD
            "乐清", "深圳" -> StampShapeStyle.STATION_PLATE
            else -> {
                // 单独抽取横章，保留其余城市原先的十款印版分配。
                val plates = StampShapeStyle.entries
                val index = hash / 7
                if (index / 10 % plates.size == 0) StampShapeStyle.STATION_PLATE else plates[index % 10]
            }
        }
        // 用城市名固定落章角度，翻页、重排和更换屏幕尺寸时不再重新掷点。
        val random = Random(normalizedCity.hashCode() xor 0x5241494C)
        val angle = 1.5f + random.nextFloat() * 14.5f
        val tilt = if (random.nextBoolean()) angle else -angle

        return CityStampSpec(
            emblem = emblem,
            motifLabel = motif,
            inkColor = ink,
            shapeStyle = shape,
            tiltDegrees = tilt,
        )
    }

    fun provinceCode(province: String): String = PROVINCE_SHORT_CODE[province] ?: "铁"
}
