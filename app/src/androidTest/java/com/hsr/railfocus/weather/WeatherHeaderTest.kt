package com.hsr.railfocus.weather

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.domain.model.WeatherInfo
import com.hsr.railfocus.ui.home.components.LocationHeader
import com.hsr.railfocus.ui.theme.RailFocusTheme
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WeatherHeaderTest {
    @get:Rule val compose = createComposeRule()

    private val providerUrl = "https://developer.qweather.com/attribution.html"
    private val weather = WeatherInfo(
        locationKey = "101190101", areaName = "雨花台", cityName = "南京",
        weatherCode = 14, temperatureC = -12.0, fetchedAt = 1L, stale = true,
        observedAt = LocalDateTime.of(2026, 12, 29, 8, 5).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        source = "和风天气", attributions = listOf(providerUrl),
    )
    private val opened = mutableListOf<String>()
    private val handler = object : UriHandler {
        override fun openUri(uri: String) { opened += uri }
    }

    private fun showHeader(info: WeatherInfo) {
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                RailFocusTheme(darkTheme = true) {
                    Column(Modifier.width(288.dp)) {
                        LocationHeader("晚上好", "南京", "南京南", info)
                    }
                }
            }
        }
    }

    private fun dialogText(text: String) = compose.onNode(
        hasText(text) and hasAnyAncestor(isDialog()),
        useUnmergedTree = true,
    )

    @Test
    fun narrowHeaderKeepsStationAndAttributionsAndOpensCachedDetails() {
        val extra = "https://example.org/provider"
        showHeader(weather.copy(attributions = listOf(providerUrl, "气象数据声明", extra)))
        for (text in listOf("-12°", "缓存", "南京南", "和风天气", "气象数据声明", extra)) {
            compose.onNodeWithText(text).assertIsDisplayed()
        }
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithContentDescription("小雪").assertHasClickAction().performClick()
        for (text in listOf("南京南 · 天气", "-12°C", "小雪", "缓存", "12月29日 08:05 观测", "气象数据声明")) {
            dialogText(text).assertIsDisplayed()
        }
        dialogText(extra).performScrollTo().performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf(extra), opened) }
        compose.onNodeWithText("关闭").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun providerNameShowsDialogBeforeOpeningExternalSource() {
        showHeader(weather.copy(stale = false))
        compose.onNodeWithText("和风天气", useUnmergedTree = true).performTouchInput { click() }
        dialogText("数据来源").assertIsDisplayed()
        compose.onNodeWithText("缓存").assertDoesNotExist()
        compose.runOnIdle { assertTrue(opened.isEmpty()) }
        dialogText("和风天气").performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf(providerUrl), opened) }
    }

    @Test
    fun legacyCacheDoesNotInventSourceOrObservationTime() {
        showHeader(weather.copy(source = "", attributions = emptyList(), observedAt = 0L))
        compose.onNodeWithContentDescription("小雪").performClick()
        dialogText("缓存").assertIsDisplayed()
        compose.onNodeWithText("和风天气", substring = true).assertDoesNotExist()
        compose.onNodeWithText("观测", substring = true).assertDoesNotExist()
    }
}
