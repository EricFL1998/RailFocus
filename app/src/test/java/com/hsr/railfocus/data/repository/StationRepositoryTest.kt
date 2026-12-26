package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.entity.StationEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StationRepositoryTest {

    private val dao = mockk<StationDataAccess>()
    private val repo = StationRepository(dao)

    private val beijingSouth = StationEntity(
        id = "北京南",
        name = "北京南站",
        displayName = "北京南站",
        city = "北京",
        province = "北京市",
        lat = 39.8651,
        lon = 116.3785,
        tier = 1,
        isMajor = true,
    )

    @Test
    fun getStationById_queriesPrimaryKeyWithoutScanningAllStations_andCachesResult() = runTest {
        coEvery { dao.getById("北京南") } returns beijingSouth

        val first = repo.getStationById("北京南")
        val second = repo.getStationById("北京南")

        assertEquals("北京南", first?.id)
        assertEquals("北京南站", second?.name)
        // 启动单站查询绝不触发全表 getAll()，且二次读取命中单站内存缓存
        coVerify(exactly = 0) { dao.getAll() }
        coVerify(exactly = 1) { dao.getById("北京南") }
    }

    @Test
    fun gpsAndSearchOnlyUseConnectedStationsButSavedLocationsArePreserved() = runTest {
        val planned = beijingSouth.copy(id = "规划站", name = "规划站", lat = 40.0, lon = 116.7)
        val near = beijingSouth.copy(id = "近站", name = "近站", lat = 40.02, lon = 116.7)
        coEvery { dao.getAll() } returns listOf(planned, beijingSouth, near)
        coEvery { dao.getDepartures() } returns listOf(beijingSouth, near)

        val saved = repo.getAllStations().first { it.id == planned.id }
        assertSame(saved, repo.getStationById(planned.id))
        assertTrue(repo.searchDepartures("规划站").isEmpty())
        assertEquals(listOf(beijingSouth.id, near.id), repo.searchDepartures("北京").map { it.id })
        assertEquals(near.id, repo.nearestDeparture(40.0, 116.7)?.id)
        coVerify(exactly = 1) { dao.getDepartures() }
    }

    @Test
    fun duplicateIdsAreHiddenFromSearchAndOldLocationsResolveToTheSameStationSilently() = runTest {
        val current = beijingSouth.copy(
            id = "上海松江", name = "上海松江", displayName = "上海松江站", province = "上海市", city = "上海",
        )
        val duplicate = current.copy(id = "松江南")
        val renamed = current.copy(id = "旧名", name = "现名", displayName = "现名站")
        coEvery { dao.getAll() } returns listOf(current, renamed)
        coEvery { dao.getDepartures() } returns listOf(current, renamed)

        repo.getAllStations()
        assertTrue(repo.searchDepartures("松江南").isEmpty())
        assertTrue(repo.searchDepartures("旧名").isEmpty())
        assertEquals(renamed.id, repo.searchDepartures(" 现名站 ").single().id)
        assertEquals(current.id, repo.searchDepartures("松江").single().id)
        assertEquals(listOf(current.id, renamed.id), repo.searchDepartures("").map { it.id })
        val original = requireNotNull(repo.getStationById(duplicate.id))
        assertEquals(current.id, original.id)
        assertSame(original, repo.getStationById(duplicate.id))
    }
}
