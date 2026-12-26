package com.hsr.railfocus.data.repository

import android.content.Context
import android.content.res.AssetManager
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.domain.usecase.GetWindowSceneryUseCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class RouteSceneryRepositoryTest {
    private val assets = mockk<AssetManager>()
    private val context = mockk<Context>().also { every { it.assets } returns assets }
    private val repository = RouteSceneryRepository(context)

    @Test
    fun aSingleRowServesBothDirectionsAndKeepsRunLengths() = runTest {
        every { assets.open("window_scenery.tsv") } returns "甲\t乙\tC2F12W1M1S1D1T1\n".byteInputStream()
        val expected = listOf(WindowLandscape.CITY, WindowLandscape.CITY) +
            List(12) { WindowLandscape.FIELDS } + listOf(
                WindowLandscape.WATERSIDE, WindowLandscape.MOUNTAINS, WindowLandscape.COAST,
                WindowLandscape.DESERT, WindowLandscape.TUNNEL,
            )
        assertEquals(expected, repository.leg("甲", "乙"))
        assertEquals(expected.reversed(), repository.leg("乙", "甲"))
        assertTrue(repository.leg("甲", "丙").isEmpty())
        verify(exactly = 1) { assets.open("window_scenery.tsv") }
    }

    @Test
    fun invalidOrOversizedRunsDiscardTheWholeLeg() {
        for (encoded in listOf("", "C3Z2", "F1T", "F1T0", "F1T99999999999", "F6000M5000")) {
            assertTrue(encoded, decodeScenery(encoded).isEmpty())
        }
    }

    @Test
    fun missingAssetOrUnplannedLegStillHasLocalScenery() = runTest {
        every { assets.open("window_scenery.tsv") } throws IOException()
        val scenery = GetWindowSceneryUseCase(repository)
        val oasis = Station(id = "甲", lat = 40.0, lng = 94.0)
        val stretch = scenery(oasis, oasis.copy(id = "乙", lat = 40.1))
        assertEquals(44, stretch.size)
        assertTrue(stretch.all { it == WindowLandscape.DESERT })
        assertEquals(listOf(WindowLandscape.CITY), scenery(Station.DEFAULT, null))
    }
}
