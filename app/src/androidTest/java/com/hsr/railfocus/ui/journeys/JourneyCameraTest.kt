package com.hsr.railfocus.ui.journeys

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.ui.components.MapLibreView
import com.hsr.railfocus.ui.components.MapViewport
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap

@RunWith(AndroidJUnit4::class)
class JourneyCameraTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun shortFocusRouteFitsBetweenStatusAndJourneyPanel() {
        // 南北向短途由可用高度决定缩放，且不会触发长途跟随列车。
        val stations = listOf(
            Station(id = "N", name = "北站", lat = 32.2, lng = 118.8),
            Station(id = "S", name = "南站", lat = 31.9, lng = 118.8),
        )
        val route = stations.map { LatLng(it.lat, it.lng) }
        val height = 600
        val top = 112
        val bottom = 230
        var map by mutableStateOf<MapLibreMap?>(null)
        var rendered by mutableStateOf(false)
        compose.setContent {
            RailFocusTheme {
                MapLibreView(
                    modifier = Modifier.requiredSize(320.dp, height.dp),
                    viewport = MapViewport.Route,
                    enableGestures = false,
                    showTrainMarker = true,
                    showLocationMarker = false,
                    cameraTargetBounds = route,
                    routeStations = stations,
                    cameraInsetTopDp = top,
                    cameraInsetBottomDp = bottom,
                    onMapReady = { map = it },
                    onMapFullyRendered = { rendered = true },
                )
            }
        }
        compose.waitUntil(10_000) { rendered && map != null }
        val density = compose.density.density
        compose.runOnIdle {
            val camera = checkNotNull(map)
            val projection = camera.projection
            val startY = projection.toScreenLocation(route.first()).y / density
            val endY = projection.toScreenLocation(route.last()).y / density
            assertTrue("Expected a short route, zoom=${camera.zoom}", camera.zoom > 7.5)
            assertTrue("Start at ${startY}dp overlaps status", startY >= top)
            assertTrue("Destination at ${endY}dp overlaps panel", endY <= height - bottom)
        }
    }

    @Test
    fun reversingDuringZoomReturnsTheSameMapToItsOriginalFraming() {
        var viewport by mutableStateOf(MapViewport.Home)
        var drawerOpen by mutableStateOf(false)
        var map by mutableStateOf<MapLibreMap?>(null)
        var midway by mutableStateOf(false)
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    MapLibreView(
                        modifier = Modifier.fillMaxSize(),
                        viewport = viewport,
                        enableGestures = !drawerOpen,
                        initialPosition = LatLng(32.04, 118.79),
                        cameraInsetBottomDp = 168,
                        overviewCamera = if (viewport == MapViewport.Overview) {
                            JourneyOverviewCenter to JourneyOverviewZoom
                        } else null,
                        onMapReady = { map = it },
                        onOverviewReturned = { viewport = MapViewport.Home },
                    )
                }
            }
        }
        compose.waitUntil(10_000) { map != null }
        val original = compose.runOnIdle { checkNotNull(map) }
        // 先改变首页取景，再模拟数据抽屉接管手势，返回时应保留这次手动取景。
        val home = compose.runOnIdle {
            val position = CameraPosition.Builder(original.cameraPosition)
                .target(LatLng(31.52, 119.25))
                .zoom(7.4)
                .build()
            original.moveCamera(CameraUpdateFactory.newCameraPosition(position))
            drawerOpen = true
            original.cameraPosition
        }
        val listener = MapLibreMap.OnCameraMoveListener {
            if (viewport == MapViewport.Overview && original.zoom in 4.0..6.5) {
                midway = true
                viewport = MapViewport.LeavingOverview
            }
        }
        compose.runOnIdle {
            original.addOnCameraMoveListener(listener)
            drawerOpen = false
            viewport = MapViewport.Overview
        }
        try {
            compose.waitUntil(5_000) { midway && viewport == MapViewport.Home }
            compose.runOnIdle {
                assertSame(original, map)
                val returned = original.cameraPosition
                assertEquals(home.zoom, returned.zoom, 0.001)
                assertEquals(0.0, home.target!!.distanceTo(returned.target!!), 1.0)
                assertArrayEquals(home.padding, returned.padding, 0.1)
            }
        } finally {
            compose.runOnIdle { original.removeOnCameraMoveListener(listener) }
        }
    }
}
