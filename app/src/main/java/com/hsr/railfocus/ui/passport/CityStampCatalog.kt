package com.hsr.railfocus.ui.passport

import kotlin.math.abs
import kotlin.random.Random

/** 优先使用城市地标和四字铭文，未收录的城市沿用对应省份的风物章。 */
object CityStampCatalog {

    private val CITY_EMBLEMS: Map<String, Pair<StampEmblemType, String>> = mapOf(
        // 直辖市 & 港澳台
        "北京" to (StampEmblemType.TEMPLE_OF_HEAVEN to "天坛祈年"),
        "上海" to (StampEmblemType.ORIENTAL_PEARL to "东方明珠"),
        "天津" to (StampEmblemType.TIANJIN_EYE to "天津之眼"),
        "重庆" to (StampEmblemType.HONGYA_STILT_HOUSE to "山城洪崖"),
        "香港" to (StampEmblemType.VICTORIA_JUNK to "维港帆影"),
        "澳门" to (StampEmblemType.MACAU_RUINS to "大三巴坊"),
        "台北" to (StampEmblemType.TAIPEI_101 to "台北云端"),

        // 广东 & 珠三角
        "广州" to (StampEmblemType.CANTON_TOWER to "羊城蛮腰"),
        "深圳" to (StampEmblemType.SHENZHEN_SKYLINE to "鹏城春笋"),
        "珠海" to (StampEmblemType.BRIDGE_HARBOR to "伶仃长虹"),
        "佛山" to (StampEmblemType.LION_DANCE to "岭南醒狮"),
        "东莞" to (StampEmblemType.HUMEN_BRIDGE to "虎门飞虹"),
        "中山" to (StampEmblemType.ANCIENT_COURTYARD to "香山故里"),
        "惠州" to (StampEmblemType.WEST_LAKE_PAGODA to "岭南西湖"),
        "汕头" to (StampEmblemType.LIGHTHOUSE_SAIL to "鮀城归帆"),
        "潮州" to (StampEmblemType.PORCELAIN_VASE to "凤城瓷茶"),
        "湛江" to (StampEmblemType.COCONUT_PALM to "港城椰韵"),
        "韶关" to (StampEmblemType.PINE_MOUNTAIN to "丹霞赤壁"),
        "肇庆" to (StampEmblemType.KARST_RIVER to "星湖七岩"),

        // 江苏
        "南京" to (StampEmblemType.ZHONGSHAN_GATE to "金陵城垣"),
        "苏州" to (StampEmblemType.SUZHOU_GARDEN to "姑苏园林"),
        "无锡" to (StampEmblemType.TAIHU_SAILS to "太湖帆影"),
        "常州" to (StampEmblemType.DINO_PARK to "龙城恐龙"),
        "扬州" to (StampEmblemType.FIVE_PAVILIONS to "五亭桥影"),
        "镇江" to (StampEmblemType.WEST_LAKE_PAGODA to "金山江天"),
        "南通" to (StampEmblemType.BLUE_CALICO to "蓝印花布"),
        "徐州" to (StampEmblemType.HAN_JADE to "彭城汉玉"),
        "连云港" to (StampEmblemType.LIGHTHOUSE_SAIL to "花果山海"),
        "淮安" to (StampEmblemType.SUZHOU_GARDEN to "运河之都"),
        "盐城" to (StampEmblemType.LIGHTHOUSE_SAIL to "黄海湿翼"),
        "泰州" to (StampEmblemType.SUZHOU_GARDEN to "凤城水韵"),
        "昆山" to (StampEmblemType.SUZHOU_GARDEN to "周庄水巷"),
        "宜兴" to (StampEmblemType.PORCELAIN_VASE to "紫砂陶都"),

        // 浙江
        "杭州" to (StampEmblemType.WEST_LAKE_PAGODA to "西湖雷峰"),
        "宁波" to (StampEmblemType.TIANYI_LIBRARY to "天一书香"),
        "温州" to (StampEmblemType.JIANGXIN_TOWERS to "瓯江孤屿"),
        "绍兴" to (StampEmblemType.WUPENG_BOAT to "水乡乌篷"),
        "嘉兴" to (StampEmblemType.SOUTH_LAKE_BOAT to "南湖红船"),
        "湖州" to (StampEmblemType.BAMBOO_TEA to "竹海太湖"),
        "金华" to (StampEmblemType.ANCIENT_COURTYARD to "婺州双龙"),
        "义乌" to (StampEmblemType.HIGH_SPEED_BRIDGE to "丝路商港"),
        "台州" to (StampEmblemType.TIANTAI_FALLS to "天台飞瀑"),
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
        "宜昌" to (StampEmblemType.THREE_GORGES_DAM to "三峡大坝"),
        "襄阳" to (StampEmblemType.ZHONGSHAN_GATE to "铁打襄阳"),
        "荆州" to (StampEmblemType.ZHONGSHAN_GATE to "楚风古城"),
        "十堰" to (StampEmblemType.PINE_MOUNTAIN to "武当仙山"),
        "恩施" to (StampEmblemType.KARST_RIVER to "清江峡谷"),
        "黄冈" to (StampEmblemType.TENGWANG_PAVILION to "东坡赤壁"),
        "长沙" to (StampEmblemType.AIWAN_PAVILION to "岳麓爱晚"),
        "岳阳" to (StampEmblemType.TENGWANG_PAVILION to "洞庭名楼"),
        "张家界" to (StampEmblemType.ZHANGJIAJIE_PILLARS to "武陵奇峰"),
        "衡阳" to (StampEmblemType.PINE_MOUNTAIN to "南岳衡山"),
        "株洲" to (StampEmblemType.INDUSTRIAL_STEAM_LOCO to "电力机车"),
        "湘潭" to (StampEmblemType.LOTUS_SPRING to "莲城湘韵"),
        "凤凰" to (StampEmblemType.HONGYA_STILT_HOUSE to "沱江吊脚"),
        "郴州" to (StampEmblemType.KARST_RIVER to "东江雾漫"),
        "南昌" to (StampEmblemType.TENGWANG_PAVILION to "滕王高阁"),
        "景德镇" to (StampEmblemType.PORCELAIN_VASE to "千年瓷都"),
        "九江" to (StampEmblemType.PINE_MOUNTAIN to "匡庐云瀑"),
        "上饶" to (StampEmblemType.PINE_MOUNTAIN to "三清婺源"),
        "赣州" to (StampEmblemType.ZHONGSHAN_GATE to "宋城八境"),
        "吉安" to (StampEmblemType.PINE_MOUNTAIN to "井冈翠竹"),

        // 福建
        "福州" to (StampEmblemType.FANGXIANG_WALLS to "三坊七巷"),
        "宁德" to (StampEmblemType.XIAPU_NETS to "霞浦渔歌"),
        "厦门" to (StampEmblemType.GULANGYU_PIANO to "鼓浪琴声"),
        "泉州" to (StampEmblemType.QUANZHOU_PAGODAS to "开元双塔"),
        "武夷山" to (StampEmblemType.BAMBOO_TEA to "岩茶九曲"),
        "漳州" to (StampEmblemType.ANCIENT_COURTYARD to "闽南土楼"),
        "莆田" to (StampEmblemType.LIGHTHOUSE_SAIL to "湄洲妈祖"),
        "平潭" to (StampEmblemType.BRIDGE_HARBOR to "海峡蓝眼"),

        // 山东
        "济南" to (StampEmblemType.LOTUS_SPRING to "泉城荷韵"),
        "青岛" to (StampEmblemType.MAY_WIND to "五月的风"),
        "泰安" to (StampEmblemType.PINE_MOUNTAIN to "东岳泰山"),
        "烟台" to (StampEmblemType.YANTAI_APPLE to "烟台苹果"),
        "威海" to (StampEmblemType.LIGHTHOUSE_SAIL to "山海灯塔"),
        "曲阜" to (StampEmblemType.ANCIENT_COURTYARD to "圣城杏坛"),
        "济宁" to (StampEmblemType.ANCIENT_COURTYARD to "运河孔孟"),
        "淄博" to (StampEmblemType.PORCELAIN_VASE to "齐风琉璃"),
        "潍坊" to (StampEmblemType.SWALLOW_KITE to "鸢都纸鸢"),
        "日照" to (StampEmblemType.LIGHTHOUSE_SAIL to "日出初光"),
        "临沂" to (StampEmblemType.PINE_MOUNTAIN to "沂蒙山水"),

        // 安徽 & 河南
        "合肥" to (StampEmblemType.BAO_GONG to "庐州包公"),
        "黄山" to (StampEmblemType.PINE_MOUNTAIN to "奇松云海"),
        "芜湖" to (StampEmblemType.RIVER_WATERFALL to "皖江半城"),
        "安庆" to (StampEmblemType.WEST_LAKE_PAGODA to "振风古塔"),
        "池州" to (StampEmblemType.PINE_MOUNTAIN to "九华佛山"),
        "宣城" to (StampEmblemType.BAMBOO_TEA to "宣纸诗山"),
        "蚌埠" to (StampEmblemType.HIGH_SPEED_BRIDGE to "淮畔铁枢"),
        "郑州" to (StampEmblemType.ERQI_TOWER to "二七双塔"),
        "郑州航空港" to (StampEmblemType.AIR_RAIL_HUB to "空铁联程"),
        "洛阳" to (StampEmblemType.PEONY to "洛城牡丹"),
        "开封" to (StampEmblemType.QINGMING_BRIDGE to "汴河虹桥"),
        "安阳" to (StampEmblemType.ANCIENT_COURTYARD to "殷墟甲骨"),
        "信阳" to (StampEmblemType.BAMBOO_TEA to "毛尖茶韵"),
        "南阳" to (StampEmblemType.ANCIENT_COURTYARD to "卧龙古宛"),
        "商丘" to (StampEmblemType.ZHONGSHAN_GATE to "商祖古城"),

        // 河北 & 山西
        "石家庄" to (StampEmblemType.ZHAOZHOU_BRIDGE to "赵州石桥"),
        "秦皇岛" to (StampEmblemType.LIGHTHOUSE_SAIL to "山海雄关"),
        "唐山" to (StampEmblemType.INDUSTRIAL_STEAM_LOCO to "铁道摇篮"),
        "保定" to (StampEmblemType.LOTUS_POND to "古莲池畔"),
        "沧州" to (StampEmblemType.IRON_LION to "沧州铁狮"),
        "承德" to (StampEmblemType.HAMMER_PEAK to "磬锤奇峰"),
        "张家口" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "雪国大境"),
        "邯郸" to (StampEmblemType.CONGTAI to "武灵丛台"),
        "正定" to (StampEmblemType.TERRACOTTA_PAGODA to "古城四塔"),
        "太原" to (StampEmblemType.TWIN_PAGODAS to "晋阳双塔"),
        "大同" to (StampEmblemType.YUNGANG_GROTTOES to "云冈石窟"),
        "平遥" to (StampEmblemType.ZHONGSHAN_GATE to "日昇古城"),
        "晋中" to (StampEmblemType.ANCIENT_COURTYARD to "晋商大院"),
        "运城" to (StampEmblemType.TENGWANG_PAVILION to "鹳雀河东"),
        "临汾" to (StampEmblemType.RIVER_WATERFALL to "壶口飞瀑"),

        // 东北三省
        "沈阳" to (StampEmblemType.MUKDEN_PALACE to "盛京大政"),
        "大连" to (StampEmblemType.XINGHAI_BRIDGE to "星海湾桥"),
        "丹东" to (StampEmblemType.BRIDGE_HARBOR to "鸭绿断桥"),
        "鞍山" to (StampEmblemType.INDUSTRIAL_STEAM_LOCO to "钢都千山"),
        "锦州" to (StampEmblemType.LIGHTHOUSE_SAIL to "笔架辽西"),
        "长春" to (StampEmblemType.FILM_REEL to "长影流光"),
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
        "阳朔" to (StampEmblemType.KARST_RIVER to "十里画廊"),
        "南宁" to (StampEmblemType.GREEN_CITY to "青秀龙象"),
        "柳州" to (StampEmblemType.KARST_RIVER to "百里柳江"),
        "北海" to (StampEmblemType.COCONUT_PALM to "银滩涠洲"),
        "三亚" to (StampEmblemType.COCONUT_PALM to "天涯椰韵"),
        "海口" to (StampEmblemType.QILOU_ARCADE to "骑楼老街"),
        "万宁" to (StampEmblemType.COCONUT_PALM to "环岛踏浪"),
        "琼海" to (StampEmblemType.COCONUT_PALM to "博鳌听涛"),
        "昆明" to (StampEmblemType.DIANCHI_GULL to "滇池鸥影"),
        "大理" to (StampEmblemType.DALI_PAGODAS to "苍山三塔"),
        "丽江" to (StampEmblemType.JADE_DRAGON to "玉龙雪山"),
        "香格里拉" to (StampEmblemType.POTALA_PALACE to "松赞林韵"),
        "迪庆" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "梅里雪峰"),
        "西双版纳" to (StampEmblemType.PEACOCK to "雨林孔雀"),
        "普洱" to (StampEmblemType.BAMBOO_TEA to "茶马古道"),
        "红河" to (StampEmblemType.PINE_MOUNTAIN to "元阳梯田"),
        "贵阳" to (StampEmblemType.JIAXIU_TOWER to "南明甲秀"),
        "安顺" to (StampEmblemType.RIVER_WATERFALL to "黄果飞瀑"),
        "遵义" to (StampEmblemType.BAMBOO_TEA to "黔北茶山"),
        "凯里" to (StampEmblemType.HONGYA_STILT_HOUSE to "千户苗寨"),

        // 西北 & 内蒙古 & 西藏
        "拉萨" to (StampEmblemType.POTALA_PALACE to "布达拉宫"),
        "那曲" to (StampEmblemType.CHANGTANG_YAK to "羌塘牦牛"),
        "羊八井" to (StampEmblemType.GEOTHERMAL_POOL to "雪域温泉"),
        "林芝" to (StampEmblemType.NAMCHA_BARWA to "南迦巴瓦"),
        "日喀则" to (StampEmblemType.EVEREST to "珠峰之巅"),
        "乌鲁木齐" to (StampEmblemType.GRAND_BAZAAR to "丝路巴扎"),
        "昌吉" to (StampEmblemType.HEAVENLY_LAKE to "天山天池"),
        "吐鲁番" to (StampEmblemType.GRAPE_VALLEY to "葡萄沟韵"),
        "吐哈" to (StampEmblemType.OIL_PUMP to "戈壁油田"),
        "巴音郭楞" to (StampEmblemType.BAYANBULAK_SWAN to "天鹅湖畔"),
        "喀什" to (StampEmblemType.KASHGAR_GATE to "喀什古城"),
        "伊宁" to (StampEmblemType.ILI_LAVENDER to "伊犁花海"),
        "伊犁" to (StampEmblemType.ILI_LAVENDER to "伊犁花海"),
        "库尔勒" to (StampEmblemType.BAYANBULAK_SWAN to "天鹅湖畔"),
        "哈密" to (StampEmblemType.HAMI_MELON to "东疆蜜瓜"),
        "和田" to (StampEmblemType.HOTAN_JADE to "和田美玉"),
        "兰州" to (StampEmblemType.ZHONGSHAN_BRIDGE to "中山铁桥"),
        "敦煌" to (StampEmblemType.CRESCENT_LAKE to "鸣沙月泉"),
        "嘉峪关" to (StampEmblemType.JIAYU_PASS to "天下雄关"),
        "张掖" to (StampEmblemType.DANXIA to "七彩丹霞"),
        "天水" to (StampEmblemType.MAIJISHAN to "麦积石窟"),
        "酒泉" to (StampEmblemType.DESERT_CAMEL to "丝路飞天"),
        "西宁" to (StampEmblemType.KUMBUM_STUPA to "塔尔白塔"),
        "海西" to (StampEmblemType.SALT_MIRROR to "盐湖天镜"),
        "格尔木" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "昆仑天路"),
        "可可西里" to (StampEmblemType.TIBETAN_ANTELOPE to "高原藏羚"),
        "银川" to (StampEmblemType.XIXIA_TOMBS to "西夏王陵"),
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
        "香港特别行政区" to (StampEmblemType.VICTORIA_JUNK to "香江维港"),
        "澳门特别行政区" to (StampEmblemType.MACAU_RUINS to "濠江风华"),
        "台湾省" to (StampEmblemType.LIGHTHOUSE_SAIL to "宝岛山海"),
        "广东省" to (StampEmblemType.CANTON_TOWER to "岭南风华"),
        "广西壮族自治区" to (StampEmblemType.KARST_RIVER to "八桂山水"),
        "海南省" to (StampEmblemType.COCONUT_PALM to "琼岛椰韵"),
        "四川省" to (StampEmblemType.PANDA to "天府巴蜀"),
        "云南省" to (StampEmblemType.PINE_MOUNTAIN to "彩云之南"),
        "贵州省" to (StampEmblemType.RIVER_WATERFALL to "黔山秀水"),
        "西藏自治区" to (StampEmblemType.POTALA_PALACE to "雪域天路"),
        "新疆维吾尔自治区" to (StampEmblemType.SNOW_LOTUS_TIANSHAN to "天山丝路"),
        "青海省" to (StampEmblemType.TIBETAN_ANTELOPE to "三江昆仑"),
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
