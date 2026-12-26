package com.hsr.railfocus.domain.model

import android.content.Context
import com.hsr.railfocus.data.local.CloudFactRecord
import com.hsr.railfocus.data.local.FileCloudFactsStorage
import com.hsr.railfocus.util.appJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * 城市趣味知识数据类（含铁路、地标、趣闻、风物、漫游等新类别）
 */
data class StationFact(
    val city: String,
    val category: String, // 历史、地理、人文、美食、铁路、地标、趣闻、风物、漫游
    val content: String,
    val title: String = "",
    val factKey: String = "",
) {
    fun isUnlockedFor(visitedCity: String, unlocked: Set<String>): Boolean =
        stationFactUnlockKeys(visitedCity, content, factKey).any { it in unlocked }
}

/** 保留旧版「城市|正文」。通用条目也按实际到访的城市解锁，修订正文后仍可按键命中。 */
internal fun stationFactUnlockKeys(city: String, content: String, factKey: String = ""): Set<String> {
    val visited = city.trim()
    if (visited.isEmpty() || content.isBlank()) return emptySet()
    return buildSet {
        add("$visited|${content.trim()}")
        if (factKey.isNotBlank()) add("factKey:${visited.length}:$visited:${factKey.trim()}")
    }
}

internal fun factCityKey(city: String): String =
    city.trim().let { if (it.length > 2) it.removeSuffix("市") else it }

/**
 * 城市趣味知识提供者
 *
 * 双层数据源：
 * 1. 离线基线：从 assets/city_facts.json 按需惰性展开（保障 100% 离线可用）；
 * 2. 云端增量覆盖层：通过 [applyCloudOverlay] 热合并云端新增、修正或替换条目
 *   （当某城市存在 `replacesBundled = true` 的云端条目时，整城替换内置占位文案）。
 */
object StationFactsProvider {

    /** 每次发布都使用独立的惰性缓存，旧查询完成后不会写回新版知识库。 */
    private data class Sources(
        val cities: JsonObject? = null,
        // null 表示尚未加载，空表则表示已同步删除全部云端条目。
        val cloud: Map<String, List<CloudFactRecord>>? = null,
    ) {
        val cache = ConcurrentHashMap<String, List<StationFact>>()
    }

    private val sources = MutableStateFlow(Sources())

    /** 记录每个城市上一次展示的知识内容，用于避免连续重复 */
    private val lastFactByCity = ConcurrentHashMap<String, String>()

    private val loadMutex = Mutex()
    private val adminSuffixRegex = Regex("(市|县|区)$")
    private val stationQualifierRegex = Regex(
        "(机场|新区|开发区|高新区|经开区|工业园区|保税区|港区|港城|空港|海港|铁路|高铁|客运|货运|编组|枢纽|[东南西北中]|所|场|城|镇|乡|村|街道|区|县)+$"
    )

    private val bundledFallbackFacts = listOf(
        StationFact("", "铁路", "中国高铁总里程已超过 4.5 万公里，居世界第一。"),
        StationFact("", "铁路", "复兴号动车组最高运营时速可达 350 公里。"),
        StationFact("", "铁路", "高铁座位编号中没有字母 E，是为了和国际航空座位惯例一致。"),
        StationFact("", "铁路", "世界最长跨海高铁桥是杭州湾跨海铁路大桥，全长 29.2 公里。"),
        StationFact("", "铁路", "中国是世界上唯一实现时速 350 公里高铁商业运营的国家。"),
        StationFact("", "趣闻", "铁路钢轨并不是一整根铺到底，而是留有缝隙防止热胀冷缩。"),
        StationFact("", "趣闻", "京张铁路青龙桥段的人字形线路，是詹天佑为克服坡度难题设计的创举。"),
        StationFact("", "趣闻", "乘坐高铁时耳鸣，可以嚼口香糖或做吞咽动作来平衡耳压。"),
        StationFact("", "趣闻", "高铁受电弓与接触网持续摩擦，靠石墨滑板导电，需要定期更换。"),
        StationFact("", "趣闻", "西藏那曲火车站是世界上海拔最高的火车站之一，海拔超过 4500 米。"),
        StationFact("", "风物", "铁路餐车上的盒饭在不同铁路局有不同招牌菜，是流动的味蕾地图。"),
        StationFact("", "风物", "许多火车站的候车大厅都展示着当地代表性物产与非遗工艺。"),
        StationFact("", "漫游", "火车是欣赏中国地貌的绝佳方式，从平原到高原，一窗一景。"),
        StationFact("", "漫游", "夕发朝至的卧铺列车，能省下住宿费用，还能在清晨迎接目的地日出。"),
    )

    private val categoryMap = linkedMapOf(
        "history" to "历史",
        "geography" to "地理",
        "culture" to "人文",
        "food" to "美食",
        "railway" to "铁路",
        "landmark" to "地标",
        "trivia" to "趣闻",
        "specialty" to "风物",
        "travel" to "漫游"
    )

    /**
     * 加载内置城市趣味知识 JSON 以及已持久化在本地的云端增量覆盖层（在 IO 线程执行）。
     */
    suspend fun load(context: Context) = withContext(Dispatchers.IO) {
        loadSources(
            readCities = { context.assets.open("city_facts.json").bufferedReader().use { it.readText() } },
            readOverlay = { FileCloudFactsStorage.readOverlaySync(context).items.values },
        )
    }

    internal suspend fun loadSources(
        readCities: () -> String,
        readOverlay: () -> Collection<CloudFactRecord>,
    ) {
        loadMutex.withLock {
            val initial = sources.value
            if (initial.cities != null && initial.cloud != null) return@withLock
            val cities = initial.cities ?: try {
                val root = appJson.parseToJsonElement(readCities()) as? JsonObject
                root?.get("cities") as? JsonObject ?: JsonObject(emptyMap())
            } catch (_: IOException) {
                JsonObject(emptyMap())
            } catch (_: SerializationException) {
                JsonObject(emptyMap())
            }
            val disk = initial.cloud ?: try {
                groupByCity(readOverlay())
            } catch (_: IOException) {
                emptyMap()
            }
            // 读盘期间可能已经收到同步结果，包含「全部删除」时的空表。
            sources.update { Sources(cities, it.cloud ?: disk) }
        }
    }

    private fun groupByCity(records: Collection<CloudFactRecord>) = records.asSequence()
        .filter { it.content.isNotBlank() }
        .groupBy { factCityKey(it.city) }

    /** 一次性替换完整覆盖层，连同已删除的条目一起生效。 */
    fun applyCloudOverlay(records: Collection<CloudFactRecord>) {
        val grouped = groupByCity(records)
        sources.update { it.copy(cloud = grouped) }
    }

    internal fun clearCloudOverlayForTest() {
        sources.value = Sources()
        lastFactByCity.clear()
    }

    private fun resolveCategoryLabel(raw: String): String {
        val key = raw.trim().lowercase()
        return categoryMap[key] ?: raw.trim().ifEmpty { "趣闻" }
    }

    private fun Sources.bundledFacts(city: String): List<StationFact> {
        if (city.isEmpty()) return bundledFallbackFacts
        val obj = (cities?.get(city) ?: cities?.get("${city}市")) as? JsonObject ?: return emptyList()
        return categoryMap.flatMap { (jsonKey, label) ->
            val array = obj[jsonKey] as? JsonArray ?: return@flatMap emptyList()
            array.mapNotNull { element ->
                val item = element as? JsonObject ?: return@mapNotNull null
                val content = (item["content"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
                if (content.isEmpty()) return@mapNotNull null
                val title = (item["title"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
                StationFact(city, label, content, title)
            }
        }
    }

    private fun Sources.factsOf(city: String): List<StationFact> = cache.computeIfAbsent(city) {
        val records = cloud?.get(city).orEmpty()
        val cloudFacts = records.sortedByDescending { it.revision }.map { record ->
            StationFact(
                city = city,
                category = resolveCategoryLabel(record.category),
                content = record.content.trim(),
                title = record.title.trim(),
                factKey = record.factKey.trim(),
            )
        }
        val bundled = if (records.any { it.replacesBundled }) emptyList() else bundledFacts(city)
        (cloudFacts + bundled).distinctBy { it.content }
    }

    /**
     * 常见城市名别名/后缀映射：车站或站点命名与城市知识库不一致时优先转换
     */
    private val cityAliases = mapOf(
        "上饶" to "上饶市", "宜春" to "宜春市", "万安县" to "万安",
        "仙桃" to "仙桃西", "南溪" to "南溪北", "周口" to "周口西",
        "咸阳" to "咸阳北", "大同" to "大同南", "崇左" to "崇左南",
        "平顶山" to "平顶山南", "忻州" to "忻州西", "晋城" to "晋城东",
        "景德镇" to "景德镇北", "朔州" to "朔州东", "来宾" to "来宾北",
        "松山湖" to "松山湖北", "榆林" to "榆林南", "河池" to "河池西",
        "泰州" to "泰州南", "湖州南浔" to "湖州", "眉山" to "峨眉山",
        "郑州航空港" to "郑州", "酒泉" to "酒泉南", "马鞍山" to "马鞍山东"
    )

    /** 命中某城市的条目（非空才返回） */
    private fun Sources.hit(name: String): List<StationFact>? =
        factsOf(factCityKey(name)).takeIf { it.isNotEmpty() }

    /**
     * 根据城市名获取若干趣味知识（如果没有则返回通用铁路知识）
     */
    fun getFactsForCity(city: String): List<StationFact> = sources.value.resolve(city.trim())

    fun observeFactsForCity(city: String): Flow<List<StationFact>> =
        sources.map { it.resolve(city.trim()) }.distinctUntilChanged()

    private fun Sources.resolve(city: String): List<StationFact> {
        hit(city)?.let { return it }

        // 1) 别名映射（站点名 -> 知识库城市名）
        cityAliases[city]?.let { alias -> hit(alias)?.let { return it } }

        // 2) 去掉“市/县/区”等行政后缀再匹配
        val noSuffix = city.replace(adminSuffixRegex, "")
        if (noSuffix.isNotEmpty() && noSuffix != city) {
            hit(noSuffix)?.let { return it }
            cityAliases[noSuffix]?.let { alias -> hit(alias)?.let { return it } }
        }

        // 3) 仅去掉末尾的“东/西/南/北/中/机场/新区”等方位及功能后缀，避免误删“南京/北京/西安/中山”等城市名首字
        val trimmed = city.replace(stationQualifierRegex, "").trim()
        if (trimmed.isNotEmpty() && trimmed != city) {
            hit(trimmed)?.let { return it }
            cityAliases[trimmed]?.let { alias -> hit(alias)?.let { return it } }
        }

        // 4) 反向：去掉一个字的方位后缀
        if (city.length >= 3) {
            hit(city.dropLast(1))?.let { return it }
        }

        return factsOf("")
    }

    /**
     * 随机获取一条该城市的趣味知识，尽量避免与上一次展示重复
     */
    fun randomFactForCity(city: String): StationFact = pick(city, getFactsForCity(city))

    private fun pick(city: String, facts: List<StationFact>): StationFact {
        val key = factCityKey(city)
        val last = lastFactByCity[key]
        val picked = facts.filterNot { it.content == last }.randomOrNull() ?: facts.first()
        lastFactByCity[key] = picked.content
        return picked
    }

    /** 到站卡保留当前条目，修订时更新原文，撤回后才另选一条。 */
    fun observeArrivalFact(city: String): Flow<StationFact> = flow {
        var displayed: StationFact? = null
        observeFactsForCity(city).collect { facts ->
            val previous = displayed
            val key = previous?.factKey.orEmpty()
            val next = facts.firstOrNull { key.isNotEmpty() && it.factKey == key }
                ?: facts.firstOrNull { it.content == previous?.content }
                ?: pick(city, facts)
            if (next != previous) {
                displayed = next
                emit(next)
            }
        }
    }
}
