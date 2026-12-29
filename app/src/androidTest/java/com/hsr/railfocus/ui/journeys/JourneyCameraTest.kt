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
import androidx.test.platform.app.InstrumentationRegistry
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.model.LatLng
import com.hsr.railfocus.BuildConfig
import com.hsr.railfocus.data.preferences.MapChoice
import com.hsr.railfocus.ui.components.MapViewport
import com.hsr.railfocus.ui.components.RailMap
import com.hsr.railfocus.ui.components.map.AmapCamera
import com.hsr.railfocus.ui.components.map.AmapCoordinates
import com.hsr.railfocus.ui.components.map.LocalMapChoice
import com.hsr.railfocus.ui.components.map.MapInsets
import com.hsr.railfocus.ui.components.map.RailMapSurface
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import com.hsr.railfocus.util.GeoPoint
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JourneyCameraTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun consentPromptAndDisabledMapDoNotBlockSplashOrOverviewReturn() {
        var choice by mutableStateOf(MapChoice.Ask)
        var viewport by mutableStateOf(MapViewport.Home)
        var settled = false
        var returned = 0
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalMapChoice provides choice) {
                    RailMap(
                        modifier = Modifier.fillMaxSize(),
                        viewport = viewport,
                        onMapSettled = { settled = true },
                        onOverviewReturned = {
                            returned++
                            viewport = MapViewport.Home
                        },
                    )
                }
            }
        }
        compose.runOnIdle { assertTrue(settled) }
        for (state in listOf(MapChoice.Disabled, MapChoice.Unavailable)) {
            compose.runOnIdle {
                choice = state
                viewport = MapViewport.Overview
            }
            compose.runOnIdle { viewport = MapViewport.LeavingOverview }
            compose.runOnIdle { assertEquals(MapViewport.Home, viewport) }
        }
        assertEquals(2, returned)
    }

    @Test
    fun shortFocusRouteFitsBetweenStatusAndJourneyPanel() {
        assumeTrue(BuildConfig.AMAP_CONFIGURED && InstrumentationRegistry.getArguments().getString("amap") == "true")
        val route = listOf(GeoPoint(32.2, 118.8), GeoPoint(31.9, 118.8))
        val insets = MapInsets(32, 112, 32, 230)
        var active: AMap? = null
        var settled by mutableStateOf(false)
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalMapChoice provides MapChoice.Amap) {
                    RailMapSurface(
                        Modifier.requiredSize(320.dp, 600.dp), false, .45f, insets.bottom,
                        onMapSettled = { settled = true },
                    ) { map, size ->
                        active = map
                        AmapCamera(
                            map, size, MapViewport.Route, route.first(), true, 4.0, 3.5, 12.0,
                            route, insets, null, {}, follow = route.first(), approaching = false,
                        )
                    }
                }
            }
        }
        compose.waitUntil(35_000) { settled }
        val density = compose.density.density
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.runOnIdle {
            val camera = checkNotNull(active)
            val converter = AmapCoordinates(context)
            val startY = camera.projection.toScreenLocation(converter.point(route.first())).y / density
            val endY = camera.projection.toScreenLocation(converter.point(route.last())).y / density
            assertTrue(startY >= insets.top)
            assertTrue(endY <= 600 - insets.bottom)
        }
    }

    @Test
    fun reversingDuringZoomReturnsTheSameMapToItsOriginalFraming() {
        assumeTrue(BuildConfig.AMAP_CONFIGURED && InstrumentationRegistry.getArguments().getString("amap") == "true")
        var viewport by mutableStateOf(MapViewport.Home)
        var drawerOpen by mutableStateOf(false)
        var active: AMap? = null
        var settled by mutableStateOf(false)
        var midway by mutableStateOf(false)
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalMapChoice provides MapChoice.Amap, LocalReduceMotion provides false) {
                    RailMapSurface(
                        Modifier.fillMaxSize(), !drawerOpen, 1f, 168,
                        onMapSettled = { settled = true },
                    ) { map, size ->
                        active = map
                        AmapCamera(
                            map, size, viewport, GeoPoint(32.04, 118.79), true, 4.0, 3.5, 12.0,
                            emptyList(), MapInsets(32, 100, 32, 168),
                            overview = if (viewport == MapViewport.Overview) {
                                JourneyOverviewCenter to JourneyOverviewZoom
                            } else null,
                            onReturned = { viewport = MapViewport.Home },
                            follow = null, approaching = false,
                        )
                    }
                }
            }
        }
        compose.waitUntil(35_000) { settled }
        val original = compose.runOnIdle { checkNotNull(active) }
        // 先手动改变首页取景，再打开数据抽屉。总旅程缩放中途返回应保留手动取景。
        val home = CameraPosition.fromLatLngZoom(LatLng(31.52, 119.25), 8.4f)
        compose.runOnIdle {
            original.moveCamera(CameraUpdateFactory.newCameraPosition(home))
            drawerOpen = true
        }
        // The GL thread applies moveCamera asynchronously. Let the manual framing land first.
        compose.waitUntil(5_000) {
            val camera = compose.runOnUiThread { original.cameraPosition }
            abs(camera.zoom - home.zoom) < 0.001f && abs(camera.target.latitude - home.target.latitude) < 0.00001
        }
        val listener = object : AMap.OnCameraChangeListener {
            override fun onCameraChange(position: CameraPosition) {
                if (viewport == MapViewport.Overview && position.zoom < home.zoom - 0.3f) {
                    midway = true
                    viewport = MapViewport.LeavingOverview
                }
            }
            override fun onCameraChangeFinish(position: CameraPosition) = Unit
        }
        compose.runOnIdle {
            original.addOnCameraChangeListener(listener)
            drawerOpen = false
            viewport = MapViewport.Overview
        }
        try {
            compose.waitUntil(8_000) { midway && viewport == MapViewport.Home }
            compose.runOnIdle {
                assertSame(original, active)
                val returned = original.cameraPosition
                assertEquals(home.zoom, returned.zoom, 0.001f)
                assertEquals(home.target.latitude, returned.target.latitude, 0.00001)
                assertEquals(home.target.longitude, returned.target.longitude, 0.00001)
            }
        } finally {
            compose.runOnIdle { original.removeOnCameraChangeListener(listener) }
        }
    }
}
