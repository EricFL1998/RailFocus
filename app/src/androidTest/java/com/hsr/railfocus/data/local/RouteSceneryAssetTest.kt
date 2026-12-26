package com.hsr.railfocus.data.local

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.data.repository.RouteSceneryRepository
import com.hsr.railfocus.domain.model.WindowLandscape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RouteSceneryAssetTest {
    @Test
    fun everyRailwayEdgeHasWindowSamplesInBothDirections() = runBlocking(Dispatchers.IO) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val scenery = RouteSceneryRepository(context)
        val edges = RailDatabase.getInstance(context).edgeDataAccess().getAllEdges()
        val seen = mutableSetOf<WindowLandscape>()
        for (edge in edges) {
            val from = edge.fromStationId
            val to = edge.toStationId
            val samples = scenery.leg(from, to)
            assertTrue("$from → $to 缺少窗景", samples.isNotEmpty())
            assertEquals("$to → $from", samples.asReversed(), scenery.leg(to, from))
            seen.addAll(samples)
        }
        assertEquals(WindowLandscape.entries.toSet(), seen)
    }
}
