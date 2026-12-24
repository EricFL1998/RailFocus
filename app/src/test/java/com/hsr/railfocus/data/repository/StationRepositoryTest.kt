package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.entity.StationEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class StationRepositoryTest {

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
        val dao = mockk<StationDataAccess>()
        coEvery { dao.getById("北京南") } returns beijingSouth
        val repo = StationRepository(dao)

        val first = repo.getStationById("北京南")
        val second = repo.getStationById("北京南")

        assertEquals("北京南", first?.id)
        assertEquals("北京南站", second?.name)
        // 启动单站查询绝不触发全表 getAll()，且二次读取命中单站内存缓存
        coVerify(exactly = 0) { dao.getAll() }
        coVerify(exactly = 1) { dao.getById("北京南") }
    }
}
