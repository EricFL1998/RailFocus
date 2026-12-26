package com.hsr.railfocus.domain.model

import com.hsr.railfocus.data.local.CloudFactRecord
import com.hsr.railfocus.data.preferences.withCloudFactKeys
import com.hsr.railfocus.util.appJson
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class StationFactsProviderTest {
    private val provider = StationFactsProvider
    private val bundled = """{"cities":{"南京":{"history":[
        {"content":"旧城墙"},{"content":" 旧城墙 "},{"content":"秦淮河"}
    ]}}}"""
    private val record = CloudFactRecord("wall", "南京", "history", "城墙", "旧城墙")

    @Before
    @After
    fun reset() = provider.clearCloudOverlayForTest()

    @Test
    fun cityMergesDistinctContentAndRestoresBundledAfterDeletion() = runTest {
        provider.loadSources({ bundled }) { emptyList() }
        val original = provider.getFactsForCity("南京")
        assertEquals(listOf("旧城墙", "秦淮河"), original.map { it.content })
        val update = record.copy(city = " 南京市 ", content = " 旧城墙 ", category = "landmark", revision = 2)
        provider.applyCloudOverlay(listOf(record, update))
        val merged = provider.getFactsForCity("南京")
        assertEquals(2, merged.size)
        assertEquals("地标", merged.first().category)
        assertEquals(merged, provider.getFactsForCity("南京市"))

        provider.applyCloudOverlay(listOf(record.copy(replacesBundled = true), update))
        repeat(4) { assertEquals("旧城墙", provider.randomFactForCity("南京").content) }
        provider.applyCloudOverlay(emptyList())
        assertEquals(original, provider.getFactsForCity("南京"))
    }

    @Test
    fun fallbackDeduplicatesCloudAndBundledForBlankAndUnknownCities() {
        val original = provider.getFactsForCity("")
        val global = record.copy(city = "", content = original.first().content)
        provider.applyCloudOverlay(listOf(global, global.copy(factKey = "other")))
        assertEquals(original.size, provider.getFactsForCity("").size)
        assertEquals(provider.getFactsForCity(""), provider.getFactsForCity("无名站"))
        provider.applyCloudOverlay(listOf(global.copy(replacesBundled = true), global))
        repeat(4) { assertEquals(global.content, provider.randomFactForCity("无名站").content) }
        provider.applyCloudOverlay(listOf(global.copy(replacesBundled = true, content = " ")))
        assertEquals(original, provider.getFactsForCity("无名站"))
    }

    @Test
    fun publishingDuringInitialReadWinsEvenWhenTheNewOverlayIsEmpty() = runTest {
        provider.applyCloudOverlay(listOf(record))
        assertEquals(1, provider.getFactsForCity("南京").size)
        provider.loadSources({ bundled }) { error("已经同步过，不应重复读取缓存") }
        assertEquals(2, provider.getFactsForCity("南京").size)

        provider.clearCloudOverlayForTest()
        provider.loadSources({ bundled }) {
            provider.applyCloudOverlay(emptyList())
            listOf(record.copy(replacesBundled = true, content = "过期内容"))
        }
        assertEquals(listOf("旧城墙", "秦淮河"), provider.getFactsForCity("南京").map { it.content })
    }

    @Test
    fun unreadableOverlayDoesNotHideBundledFacts() = runTest {
        provider.loadSources({ bundled }) { throw IOException("cache unavailable") }
        assertEquals(2, provider.getFactsForCity("南京").size)
    }

    @Test
    fun openDetailsReceiveRevisionsWhileArrivalKeepsTheSameFactUntilItIsWithdrawn() = runTest {
        val first = record.copy(replacesBundled = true)
        provider.loadSources({ bundled }) { listOf(first) }
        val arrivals = mutableListOf<String>()
        val details = mutableListOf<List<String>>()
        provider.observeArrivalFact("南京").onEach { arrivals.add(it.content) }.launchIn(backgroundScope)
        provider.observeFactsForCity("南京").onEach { facts ->
            details.add(facts.map { it.content })
        }.launchIn(backgroundScope)
        runCurrent()
        val extra = record.copy(factKey = "river", content = "江景")
        provider.applyCloudOverlay(listOf(first, extra))
        runCurrent()
        assertEquals(listOf("旧城墙"), arrivals)
        assertEquals(listOf("旧城墙", "江景"), details.last())
        provider.applyCloudOverlay(listOf(first.copy(content = "修订后的城墙"), extra))
        runCurrent()
        provider.applyCloudOverlay(listOf(extra.copy(replacesBundled = true)))
        runCurrent()
        assertEquals(listOf("旧城墙", "修订后的城墙", "江景"), arrivals)
        provider.applyCloudOverlay(emptyList())
        runCurrent()
        assertEquals(listOf("旧城墙", "秦淮河"), details.last())
        assertTrue(arrivals.last() in details.last())
    }

    @Test
    fun legacyUnlocksSurviveEditsAndBackupsWithoutUnlockingOtherCitiesOrOtherKeys() {
        val global = record.copy(city = "", factKey = "global", content = "铁路知识")
        val legacy = setOf("南京市|旧城墙", "泉州|铁路知识", "杭州|旧城墙")
        val migrated = legacy.withCloudFactKeys(listOf(record, global))
        assertEquals(migrated, migrated.withCloudFactKeys(listOf(record, global)))
        val snapshot = BackupPreferences(unlockedCityFacts = migrated.toList())
        val restored = appJson.decodeFromString<BackupPreferences>(
            appJson.encodeToString(BackupPreferences.serializer(), snapshot),
        ).unlockedCityFacts.toSet()
        assertTrue(restored.containsAll(legacy))
        val revised = StationFact("南京", "历史", "新正文", factKey = "wall")
        assertTrue(revised.isUnlockedFor("南京市", restored))
        assertFalse(revised.isUnlockedFor("杭州", restored))
        assertFalse(revised.copy(factKey = "different").isUnlockedFor("南京市", restored))
        val general = StationFact("", "铁路", "新铁路知识", factKey = "global")
        assertTrue(general.isUnlockedFor("泉州", restored))
        assertFalse(general.isUnlockedFor("南京市", restored))
        assertTrue(StationFact("南京", "历史", "旧城墙").isUnlockedFor("南京市", legacy))
    }
}
