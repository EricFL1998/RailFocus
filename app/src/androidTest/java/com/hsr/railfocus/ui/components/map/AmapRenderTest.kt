package com.hsr.railfocus.ui.components.map

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amap.api.maps.AMap
import com.amap.api.maps.model.LatLng
import com.hsr.railfocus.BuildConfig
import com.hsr.railfocus.data.preferences.MapChoice
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.ui.components.MapViewport
import com.hsr.railfocus.ui.components.weather.LocalWeatherPaused
import com.hsr.railfocus.ui.components.weather.WeatherAnimationOverlay
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import com.hsr.railfocus.ui.timeselection.TimeSelectionUiState
import com.hsr.railfocus.ui.timeselection.components.JourneySelectionContent
import com.hsr.railfocus.util.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** Opt-in only. Uses public station coordinates and never persists a user's SDK choice. */
@RunWith(AndroidJUnit4::class)
class AmapRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun onlineDayNightAndRoute() {
        assumeTrue(BuildConfig.AMAP_CONFIGURED && InstrumentationRegistry.getArguments().getString("amap") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val start = GeoPoint(24.917, 118.55)
        val route = listOf(
            Station(id = "Q", name = "泉州", lat = start.lat, lng = start.lng),
            Station(id = "J", name = "晋江", lat = 24.77, lng = 118.45),
            Station(id = "X", name = "厦门北", lat = 24.64, lng = 118.07),
        )
        val bounds = route.map { GeoPoint(it.lat, it.lng) }
        val destination = DestinationOption(route.last(), 20, 55.0, 1.0, pathStations = route)
        val selection = TimeSelectionUiState(
            startStation = route.first(), selectedDuration = 15,
            destinations = listOf(destination), selectedDestination = destination,
        )
        var selecting by mutableStateOf(false)
        var returning by mutableStateOf(false)
        var bottom by mutableIntStateOf(168)
        var dark by mutableStateOf(false)
        var focus by mutableStateOf(false)
        var loaded by mutableStateOf(false)
        var unavailable by mutableStateOf(false)
        var active: AMap? = null
        compose.setContent {
            RailFocusTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalMapChoice provides MapChoice.Amap, LocalReduceMotion provides (!selecting && !returning)) {
                    Box(Modifier.fillMaxSize()) {
                        RailMapSurface(
                            Modifier.fillMaxSize(), false, if (focus) .45f else 1f, bottom,
                            onMapSettled = { loaded = true }, onUnavailable = { unavailable = true },
                        ) { map, size ->
                            active = map
                            val viewport = when {
                                selecting -> MapViewport.EnteringRoute
                                returning -> MapViewport.LeavingRoute
                                focus -> MapViewport.Route
                                else -> MapViewport.Home
                            }
                            AmapCamera(
                                map, size, viewport, start, true, 4.0, 3.5, 12.0,
                                if (focus || (selecting && bottom != 168)) bounds else emptyList(),
                                MapInsets(32, 100, 32, bottom), null, {}, null, false,
                            )
                            AmapRoute(
                                map, if (focus || selecting) route else emptyList(), emptyList(), emptyList(), null,
                                if (focus) bounds[1] to 235f else null, start, emptyList(), true, 4,
                            )
                        }
                        if (selecting) {
                            CompositionLocalProvider(LocalReduceMotion provides false, LocalWeatherPaused provides true) {
                                WeatherAnimationOverlay(WeatherCondition.HEAVY_FOG, isNight = true)
                                JourneySelectionContent(
                                    uiState = selection, searchQuery = "", searchResults = emptyList(),
                                    onBack = {}, onStartFocus = {}, onShowStationSearch = {},
                                    onSearchQueryChanged = {}, onStationSelected = {},
                                    onDurationSelected = {}, onDestinationSelected = {},
                                    showMap = false, showBackArrow = false,
                                    onBottomPanelHeightChanged = { bottom = it },
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.waitUntil(38_000) { unavailable || loaded && active != null }
        assertTrue("Expected a native AMap frame", loaded && !unavailable)
        fun capture(name: String) {
            compose.waitForIdle()
            // The GL thread can lag the Compose frame. Exclude bars, logo and the central marker.
            for (attempt in 1..10) {
                SystemClock.sleep(1800)
                val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                val colors = mutableSetOf<Int>()
                var darkSamples = 0
                for (x in 1..40) {
                    for (y in 4..16) {
                        val color = screenshot.getPixel(screenshot.width * x / 41, screenshot.height * y / 40)
                        colors += color
                        if (android.graphics.Color.red(color) < 128) darkSamples++
                    }
                }
                val isDark = darkSamples > 40 * 13 / 2
                val complete = colors.size > 16 && isDark == dark
                if (complete || attempt == 10) {
                    context.cacheDir.resolve("amap-$name.png").outputStream().use {
                        screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
                screenshot.recycle()
                if (complete) return
            }
            throw AssertionError("No detailed $name basemap rendered")
        }
        capture("day")
        val homeZoom = compose.runOnIdle { checkNotNull(active).cameraPosition.zoom }
        compose.runOnIdle {
            val map = checkNotNull(active)
            val converter = AmapCoordinates(context)
            val station = converter.point(start)
            assertTrue("GPS must be converted once", station != LatLng(start.lat, start.lng))
            val screen = map.projection.toScreenLocation(station)
            val metrics = context.resources.displayMetrics
            assertEquals(metrics.widthPixels / 2f, screen.x.toFloat(), 12f)
            assertEquals(metrics.heightPixels / 2f - 34 * metrics.density, screen.y.toFloat(), 45f)
            dark = true
        }
        capture("night")
        compose.runOnIdle {
            assertEquals(AMap.MAP_TYPE_NIGHT, checkNotNull(active).mapType)
            selecting = true
        }
        compose.waitUntil(5_000) { bottom != 168 }
        // Wait for the native camera, which can finish after the Compose panel is laid out.
        val metrics = context.resources.displayMetrics
        val converter = AmapCoordinates(context)
        val stations = bounds.map { converter.point(it) }
        val centerY = (metrics.heightPixels + (100 - bottom) * metrics.density) / 2
        compose.waitUntil(10_000) {
            compose.runOnUiThread {
                val projection = checkNotNull(active).projection
                val top = projection.toScreenLocation(stations.first()).y
                val base = projection.toScreenLocation(stations.last()).y
                abs((top + base) / 2f - centerY) < 4 * metrics.density
            }
        }
        capture("selection")
        compose.runOnIdle {
            assertTrue(loaded && !unavailable)
            val projection = checkNotNull(active).projection
            val points = stations.map { projection.toScreenLocation(it) }
            // The route should fill one axis, including the extra 24 dp clearance on each side.
            val availableWidth = metrics.widthPixels - (32 + 32 + 48) * metrics.density
            val availableHeight = metrics.heightPixels - (100 + bottom + 48) * metrics.density
            val filledWidth = (points.maxOf { it.x } - points.minOf { it.x }) / availableWidth
            val filledHeight = (points.maxOf { it.y } - points.minOf { it.y }) / availableHeight
            assertEquals(1f, maxOf(filledWidth, filledHeight), 0.03f)
        }
        // Exercise the animated way back as well, with the original home insets and zoom.
        compose.runOnIdle {
            returning = true
            selecting = false
            bottom = 168
        }
        compose.waitUntil(5_000) {
            compose.runOnUiThread {
                val map = checkNotNull(active)
                val home = map.projection.toScreenLocation(stations.first())
                abs(home.x - metrics.widthPixels / 2f) < 4 * metrics.density &&
                    abs(home.y - (metrics.heightPixels / 2f - 34 * metrics.density)) < 4 * metrics.density &&
                    abs(map.cameraPosition.zoom - homeZoom) < 0.03f
            }
        }
        compose.runOnIdle {
            returning = false
            focus = true
        }
        capture("route")
        compose.runOnIdle {
            val map = checkNotNull(active)
            stations.forEach {
                val point = map.projection.toScreenLocation(it)
                assertTrue(point.x in 0..metrics.widthPixels)
                assertTrue(point.y.toFloat() in 100 * metrics.density..metrics.heightPixels - 168 * metrics.density)
            }
        }
    }
}
