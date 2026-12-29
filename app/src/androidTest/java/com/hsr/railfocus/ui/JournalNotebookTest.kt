package com.hsr.railfocus.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.domain.model.StationFact
import com.hsr.railfocus.domain.model.StationMemories
import com.hsr.railfocus.ui.components.CompletionOverlay
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JournalNotebookTest {
    @get:Rule
    val compose = createComposeRule()

    private var written: JourneyJournal? = null

    private fun show(
        initial: JourneyJournal? = null,
        completed: Boolean = true,
        reduceMotion: Boolean = false,
        failFirstSave: Boolean = false,
        hasJournalEntries: Boolean = false,
        previous: State<List<JourneyJournal>> = mutableStateOf(emptyList()),
    ) {
        compose.setContent {
            RailFocusTheme(darkTheme = true) {
                var journal by remember { mutableStateOf(initial) }
                var fail by remember { mutableStateOf(failFirstSave) }
                CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
                    CompletionOverlay(
                        startStation = "台州西",
                        endStation = "乐清东",
                        city = "温州",
                        duration = 30,
                        focusType = null,
                        stationFact = StationFact("温州", "地理", "雁荡山的峰峦间，藏着一条通往海边的铁路。", "山海之间"),
                        completed = completed,
                        journal = journal,
                        hasJournalEntries = hasJournalEntries,
                        stationMemories = StationMemories(previous.value, recall = null),
                        seatNumber = "13A",
                        carriageNumber = "11",
                        onSaveJournal = { text, images, audio, duration ->
                            if (fail) {
                                fail = false
                            } else {
                                written = JourneyJournal(
                                    id = "journal", journeyId = "trip", stationId = "station",
                                    stationName = "乐清东", content = text,
                                    imagePaths = images.mapNotNull { it.path },
                                    audioPath = audio, audioDurationSec = duration,
                                    createdAt = 1797955200000L,
                                    updatedAt = (journal?.updatedAt ?: 0L) + 1L,
                                )
                                journal = written
                            }
                        },
                        onBackHome = {},
                    )
                }
            }
        }
    }

    private fun tapOutside() {
        // 取纸页右边的留白，键盘弹出时这里也能点到。
        compose.onAllNodes(isRoot())[0].performTouchInput {
            click(Offset(width - 6.dp.toPx(), height * 0.25f))
        }
    }

    private fun oldPage(id: String, text: String, writtenAt: Long) = JourneyJournal(
        id, "trip-$id", "station", "乐清东", text, createdAt = writtenAt, updatedAt = writtenAt,
    )

    @Test
    fun swipeThroughPreviousVisitsAndReturnToTheUnsavedDraft() {
        val entries = listOf(
            oldPage("b", "海边的晚霞", 1797955200000L),
            oldPage("a", "第一次来", 1797019200000L),
        )
        show(previous = mutableStateOf(entries))
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        compose.onNodeWithText("左滑看旧页").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("今天看到了海")
        val book = compose.onNodeWithTag("journal-pages")
        book.performTouchInput { swipeLeft() }
        compose.onNodeWithText("海边的晚霞").assertIsDisplayed()
        compose.onNodeWithText("旧页 1 / 2").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("录音").assertDoesNotExist()
        book.performTouchInput { swipeLeft() }
        compose.onNodeWithText("第一次来").assertIsDisplayed()
        compose.onNodeWithContentDescription("更早一页").assertIsNotEnabled()
        book.performTouchInput { swipeRight() }
        compose.onNodeWithText("海边的晚霞").assertIsDisplayed()
        book.performTouchInput { swipeRight() }
        compose.onNode(hasSetTextAction()).assertTextContains("今天看到了海")
        assertNull(written)
        tapOutside()
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("今天看到了海")
        compose.onNodeWithText("左滑看旧页").performClick()
        compose.onNodeWithText("旧页 1 / 2").assertIsDisplayed()
        compose.onNodeWithContentDescription("更早一页").performClick()
        compose.onNodeWithText("第一次来").assertIsDisplayed()
        compose.onNodeWithText("回到本趟").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("今天看到了海")
        assertEquals("今天看到了海", written?.content)
    }

    @Test
    fun oldAttachmentsCanBeViewedButNeverReplaceTheCurrentOnes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val old = oldPage("old", "海风", 1797955200000L).copy(
            imagePaths = listOf("android.resource://${context.packageName}/${R.drawable.journal_paper}"),
            audioPath = "android.resource://${context.packageName}/${R.raw.hsr_whitenoise}", audioDurationSec = 12,
        )
        val current = oldPage("now", "夕阳", 20).copy(
            imagePaths = listOf("/today.jpg"), audioPath = "/today.m4a", audioDurationSec = 7,
        )
        show(initial = current, reduceMotion = true, previous = mutableStateOf(listOf(old)))
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("夕阳西下")
        compose.onNodeWithText("左滑看旧页").performClick()
        compose.onNodeWithContentDescription("移除第 1 张照片").assertDoesNotExist()
        compose.onNodeWithContentDescription("移除录音").assertDoesNotExist()
        compose.onNodeWithContentDescription("播放").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("00:12").assertIsDisplayed()
        compose.onNodeWithContentDescription("手账相片").performScrollTo().performClick()
        compose.onNode(isDialog()).assertIsDisplayed()
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.onNodeWithText("海风").assertIsDisplayed()
        compose.onNodeWithContentDescription("播放").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription("暂停").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("回到本趟").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("夕阳西下")
        compose.onNodeWithText("左滑看旧页").performClick()
        compose.onNodeWithContentDescription("播放").assertIsDisplayed()
        tapOutside()
        compose.onNodeWithTag("journal-pages").assertDoesNotExist()
        assertEquals("夕阳西下", written?.content)
        assertEquals(current.imagePaths, written?.imagePaths)
        assertEquals(current.audioPath, written?.audioPath)
        assertEquals(current.audioDurationSec, written?.audioDurationSec)
    }

    private fun assertLeftPageIsPaper() {
        val editor = compose.onNode(hasSetTextAction()).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        val paper = pixels[1, editor.center.y.toInt()]
        assertTrue("paper=$paper", paper.red > 0.75f && paper.green > 0.7f && paper.blue > 0.55f)
    }

    @Test
    fun openingBeforeHistoryLoadsAndPressingBackOnAnOldPageKeepsTheDraft() {
        val previous = mutableStateOf(emptyList<JourneyJournal>())
        show(previous = previous)
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        compose.onNodeWithText("左滑看旧页").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("沿途有海")
        compose.runOnIdle {
            previous.value = listOf(
                oldPage("yesterday", "黄昏时分，列车穿过雁荡山。出隧道的一刻，海面刚好亮了起来。", 1797955200000L),
            )
        }
        compose.onNodeWithText("左滑看旧页").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTouchInput { swipeLeft() }
        compose.onNodeWithText("旧页 1 / 1").assertIsDisplayed()
        Espresso.pressBack()
        compose.onNode(hasSetTextAction()).assertTextContains("沿途有海")
        assertNull(written)
    }

    @Test
    fun nextJourneyShowsPaperOnTheLeftWithoutMarkingItSaved() {
        show(hasJournalEntries = true)
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        compose.onNodeWithText("左滑看旧页").assertDoesNotExist()
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeLeft() }
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        assertLeftPageIsPaper()
        tapOutside()
        compose.onNodeWithContentDescription("记录旅行手账").assertIsDisplayed()
        assertNull(written)
    }

    @Test
    fun openCoverReachesTheLeftEdgeAndKeepsThePaperInset() {
        show()
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        val editor = compose.onNode(hasSetTextAction()).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        val y = editor.center.y.toInt()
        val left = pixels[1, y]
        assertTrue("cover=$left", left.green > left.red + 0.045f && left.green > left.blue)
        val paper = pixels[editor.left.toInt() - 2, y]
        assertTrue("paper=$paper", paper.red > 0.75f && paper.green > 0.7f && paper.blue > 0.6f)
        assertTrue(editor.left > 0f && editor.right < pixels.width)
        compose.onNodeWithText("完成").assertDoesNotExist()
    }

    @Test
    fun onlyBackgroundClosesAnEmptyBookAndDoesNotCreateAnEntry() {
        show()
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        compose.onNodeWithText("旅行手账").performTouchInput { click(center) }
        val y = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot.center.y
        compose.onRoot().performTouchInput { click(Offset(6.dp.toPx(), y)) }
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        tapOutside()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithContentDescription("记录旅行手账").assertIsDisplayed()
        assertNull(written)
    }

    @Test
    fun tappingOutsideSavesAndClosesBookInOneTap() {
        show()
        compose.onNodeWithText("◀").assertDoesNotExist()
        compose.onNodeWithText("▶").assertDoesNotExist()
        compose.onNodeWithContentDescription("记录旅行手账").performTouchInput { click(center) }
        compose.onNodeWithText("完成").assertDoesNotExist()
        compose.onNodeWithContentDescription("图片").assertIsDisplayed()
        compose.onNodeWithText("录音").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("一路顺风")
        tapOutside()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        assertEquals("一路顺风", written?.content)
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("一路顺风")
        assertLeftPageIsPaper()
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun failedSaveKeepsDraftAndCanRetryWithoutMotion() {
        show(reduceMotion = true, failFirstSave = true)
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("重试")
        tapOutside()
        compose.onNode(hasSetTextAction()).assertTextContains("重试")
        tapOutside()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        assertEquals("重试", written?.content)
    }

    @Test
    fun existingPhotosCanBeRemovedIndividually() {
        val original = JourneyJournal(
            "journal", "trip", "station", "乐清东", "",
            imagePaths = listOf("/a.jpg", "/b.jpg", "/c.jpg"), createdAt = 1L, updatedAt = 1L,
        )
        show(initial = original)
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onAllNodesWithContentDescription("已选图片").assertCountEquals(3)
        compose.onNodeWithContentDescription("移除第 2 张照片").performScrollTo().performClick()
        compose.onAllNodesWithContentDescription("已选图片").assertCountEquals(2)
        tapOutside()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        assertEquals(listOf("/a.jpg", "/c.jpg"), written?.imagePaths)
    }

    @Test
    fun untouchedBookIsNotRewrittenAndTextEditsKeepAttachments() {
        val original = JourneyJournal(
            "journal", "trip", "station", "乐清东", "沿途",
            imagePaths = listOf("/a.jpg"), audioPath = "/voice.m4a", audioDurationSec = 12,
            createdAt = 1L, updatedAt = 1L,
        )
        show(initial = original)
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        tapOutside()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        assertNull(written)
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextReplacement("沿途风景")
        compose.onNode(hasSetTextAction()).assertTextContains("沿途风景")
        tapOutside()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        assertEquals("沿途风景", written?.content)
        assertEquals(original.imagePaths, written?.imagePaths)
        assertEquals(original.audioPath, written?.audioPath)
        assertEquals(original.audioDurationSec, written?.audioDurationSec)
    }

    @Test
    fun outsideTapSavesAFullPageAndCancelPreservesTheSavedVersion() {
        show()
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        val note = "窗外是青山".repeat(20)
        compose.onNode(hasSetTextAction()).performTextInput(note)
        tapOutside()
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("临时修改")
        compose.onNodeWithContentDescription("关闭").performScrollTo().performClick()
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains(note)
    }

    @Test
    fun voiceStaysBetweenRulesAsThePhotosChange() {
        val original = JourneyJournal(
            "journal", "trip", "station", "乐清东", "一路顺风",
            imagePaths = listOf("/a.jpg", "/b.jpg", "/c.jpg"),
            audioPath = "/voice.m4a", audioDurationSec = 12, createdAt = 1L, updatedAt = 1L,
        )
        show(initial = original, reduceMotion = true)
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        val line = with(compose.density) { 16.sp.toPx() * (31f / 16f) }
        for (count in 3 downTo 0) {
            val play = compose.onNodeWithContentDescription("播放").performScrollTo()
            val center = play.fetchSemanticsNode().boundsInRoot.center.y
            val remove = compose.onNodeWithContentDescription("移除录音").fetchSemanticsNode().boundsInRoot
            val top = compose.onNode(hasSetTextAction()).fetchSemanticsNode().positionInRoot.y
            assertEquals("photos=$count", line / 2, (center - top) % line, 1.5f)
            assertEquals(center, remove.center.y, 1f)
            if (count > 0) {
                compose.onNodeWithContentDescription("移除第 1 张照片").performScrollTo().performClick()
            }
        }
    }

    @Test
    fun cancelledJourneyDoesNotOfferANotebook() {
        show(completed = false)
        compose.onNodeWithContentDescription("记录旅行手账").assertDoesNotExist()
    }
}
