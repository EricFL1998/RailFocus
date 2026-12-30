package com.hsr.railfocus.ui.annual

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.usecase.GetAnnualSummaryUseCase
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class AnnualSummaryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun fullYearSupportsMonthlySelectionAndThreePosterPalettes() {
        val summary = sampleYear()
        compose.setContent { RailFocusTheme { AnnualStory(summary, onBack = {}) } }
        page("年度总结", "01_cover")
        next("十二个月", "02_months")
        val june = compose.onNodeWithContentDescription("6月，", substring = true)
        if (!june.isDisplayed()) june.performScrollTo()
        june.performClick().assertIsSelected()
        compose.onNodeWithContentDescription("12月，", substring = true)
            .performClick().assertIsSelected()
        june.assertIsNotSelected()

        next("沿途足迹", "03_stations")
        next("专注节奏", "04_rhythm")
        next("车票背面", "05_details")
        compose.onNodeWithText("换个角度看时间和里程").performClick()
        compose.onNodeWithText("旅途换算").assertIsDisplayed()
        compose.onNodeWithText("收起").performClick()
        next("年度纪念票", "06_poster")
        listOf("晴昼", "黄昏", "星夜").forEachIndexed { index, palette ->
            val button = compose.onNodeWithText(palette)
            if (!button.isDisplayed()) button.performScrollTo()
            button.performClick().assertIsSelected()
            capture("06_poster_$index")
        }
        assertExportActions()
        compose.onNodeWithContentDescription("上一站").performClick()
        compose.onNodeWithText("车票背面").assertIsDisplayed()
    }

    // Captures a real partially dragged chapter on the same fixture in both commits.
    @Test
    fun chapterRouteProgressFollowsAndCancelsThePagerGesture() {
        val summary = sampleYear()
        compose.setContent { RailFocusTheme { AnnualStory(summary, onBack = {}) } }
        compose.onNodeWithText("年度总结").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        val root = compose.onRoot()
        root.performTouchInput {
            down(center)
            moveTo(center - Offset(width * 0.31f, 0f), delayMillis = 180)
        }
        compose.mainClock.advanceTimeBy(144)
        capture("chapter_in_flight")
        root.performTouchInput { cancel() }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("年度总结").assertIsDisplayed()
        compose.onNodeWithContentDescription("第 1 页，共 6 页").assertIsDisplayed()
    }

    @Test
    fun narrowDarkScreenCanJumpStraightToPreview() {
        val summary = sampleYear()
        compose.setContent {
            RailFocusTheme(darkTheme = true) {
                Box(Modifier.width(320.dp)) { AnnualStory(summary, onBack = {}) }
            }
        }
        page("年度总结", "dark_cover")
        compose.onNodeWithContentDescription("预览纪念票").performClick()
        page("年度纪念票", "dark_poster")
        assertExportActions()
    }

    @Test
    fun emptyYearSkipsStatisticsAndReturnsDirectlyToCover() {
        val empty = GetAnnualSummaryUseCase.computeSummary(2026, 6, emptyList(), emptyList())
        compose.setContent { RailFocusTheme { AnnualStory(empty, onBack = {}) } }
        compose.onNodeWithText("还没有完成的旅程", substring = true).assertIsDisplayed()
        capture("empty_cover")
        next("年度纪念票", "empty_poster")
        compose.onNodeWithContentDescription("上一站").performClick()
        compose.onNodeWithText("年度总结").assertIsDisplayed()
    }

    @Test
    fun narrowPreviewExportsFullResolutionIncludingTheFooter() {
        val summary = sampleYear()
        val image = AtomicReference<ImageBitmap>()
        compose.setContent {
            val layer = rememberGraphicsLayer()
            var ready by remember { mutableStateOf(false) }
            Box(Modifier.width(210.dp)) {
                TicketPreview(summary, TicketPalette.Sunset, layer, onRecorded = { ready = true })
            }
            LaunchedEffect(ready) { if (ready) image.set(layer.toImageBitmap()) }
        }
        compose.waitUntil(timeoutMillis = 5_000) { image.get() != null }
        val bitmap = image.get()
        assertEquals(1080, bitmap.width)
        assertTrue(bitmap.height > bitmap.width)
        val pixels = bitmap.toPixelMap()
        assertEquals(TicketPalette.Sunset.sky, pixels[5, 5])
        assertEquals(TicketPalette.Sunset.ink, pixels[5, bitmap.height - 5])
        capture("ticket_full", bitmap)
    }

    private fun assertExportActions() {
        listOf("分享图片", "保存图片", "分享文字").forEach { label ->
            compose.onNodeWithText(label).assertHasClickAction().assertIsEnabled()
        }
    }

    private fun next(title: String, shot: String) {
        compose.onNodeWithContentDescription("下一站").performClick()
        page(title, shot)
    }

    private fun page(title: String, shot: String) {
        compose.waitForIdle()
        compose.onNodeWithText(title).assertIsDisplayed()
        capture(shot)
    }

    private fun capture(name: String, image: ImageBitmap? = null) {
        if (InstrumentationRegistry.getArguments().getString("captureShots") != "true") return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.externalCacheDir, "annual_shots").apply { mkdirs() }
        val bitmap = (image ?: compose.onRoot().captureToImage()).asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun sampleYear(): AnnualSummary {
        val zone = ZoneId.of("Asia/Shanghai")
        val start = Station(id = "sh", name = "上海虹桥", city = "上海", province = "上海市")
        val destinations = listOf(
            Station(id = "hz", name = "杭州东", city = "杭州", province = "浙江省"),
            Station(id = "nj", name = "南京南", city = "南京", province = "江苏省"),
            Station(id = "hf", name = "合肥南", city = "合肥", province = "安徽省"),
        )
        val trips = listOf(3, 5, 2, 6, 4, 8, 7, 10, 5, 12, 9, 6).flatMapIndexed { month, count ->
            List(count) { day ->
                val route = day % destinations.size
                val end = destinations[route]
                val minutes = listOf(45, 73, 119)[route]
                val km = listOf(159.4, 295.0, 457.6)[route]
                val hour = listOf(7, 10, 14, 18, 22)[day % 5]
                val time = LocalDateTime.of(2026, month + 1, day + 1, hour, 12 + day)
                JourneyRecord(
                    id = "$month-$day",
                    startStation = start,
                    endStation = end,
                    plannedDurationMin = minutes,
                    actualDurationMin = minutes,
                    path = PathResult(listOf(start, end), minutes, km, emptyList()),
                    createdAt = time.atZone(zone).toInstant().toEpochMilli(),
                    completedAt = time.plusMinutes(minutes.toLong()).atZone(zone).toInstant().toEpochMilli(),
                    focusType = listOf("阅读", "写作", "学习")[route],
                    seatNumber = if (day % 3 == 0) "08 C" else "06 A",
                    delayMinutes = if (day == 7) 3 else 0,
                )
            }
        }
        val journals = trips.take(8).map { trip ->
            JourneyJournal(
                id = "note-${trip.id}",
                journeyId = trip.id,
                stationId = trip.endStation.id,
                stationName = trip.endStation.name,
                content = "车窗外的风景",
                createdAt = trip.createdAt,
                updatedAt = trip.createdAt,
            )
        }
        return GetAnnualSummaryUseCase.computeSummary(2026, 6, trips, journals, zone)
    }
}
