package com.hsr.railfocus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.asAndroidBitmap
import android.graphics.Bitmap
import java.io.File
import androidx.compose.ui.platform.testTag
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
import com.hsr.railfocus.ui.journal.JourneyLetterhead
import com.hsr.railfocus.ui.journal.journalLeaf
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
        compose.onNodeWithText("左滑看旧页").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("今天看到了海")
        val book = compose.onNodeWithTag("journal-pages")
        book.performTouchInput { swipeLeft() }
        compose.onNodeWithText("海边的晚霞").assertIsDisplayed()
        compose.onNodeWithText("旧页 1 / 2").assertDoesNotExist()
        compose.onNodeWithText("回到本趟").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("录音").assertDoesNotExist()
        book.performTouchInput { swipeLeft() }
        compose.onNodeWithText("第一次来").assertIsDisplayed()
        compose.onNodeWithContentDescription("更早一页").assertDoesNotExist()
        compose.onNodeWithContentDescription("较新一页").assertDoesNotExist()
        book.performTouchInput { swipeRight() }
        compose.onNodeWithText("海边的晚霞").assertIsDisplayed()
        book.performTouchInput { swipeRight() }
        compose.onNode(hasSetTextAction()).assertTextContains("今天看到了海")
        assertNull(written)
        tapOutside()
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("今天看到了海")
        book.performTouchInput { swipeLeft() }
        compose.onNodeWithText("海边的晚霞").assertIsDisplayed()
        book.performTouchInput { swipeLeft() }
        compose.onNodeWithText("第一次来").assertIsDisplayed()
        book.performTouchInput { swipeRight() }
        compose.onNodeWithText("海边的晚霞").assertIsDisplayed()
        book.performTouchInput { swipeRight() }
        compose.onNode(hasSetTextAction()).assertTextContains("今天看到了海")
        assertEquals("今天看到了海", written?.content)
    }

    @Test
    fun opensThroughStationMemoriesOnceAndStopsOnAnEmptyPage() {
        val entries = (1..5).map { oldPage("$it", "旧手账$it", 1797955200000L - it * 86400000L) }
        show(previous = mutableStateOf(entries))
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithContentDescription("记录旅行手账").performClick()
            compose.mainClock.advanceTimeBy(550)
            compose.onNodeWithTag("journal-opening").assertIsDisplayed()
            // The pager can precompose its adjacent page while the book opens.
            // Inspect the animated preview itself, not hidden pager descendants
            // in the unmerged tree; neither should expose a duplicate to accessibility.
            fun previewText(text: String) = compose.onNode(
                hasText(text) and hasAnyAncestor(hasTestTag("journal-opening")),
                useUnmergedTree = true,
            )
            previewText("旧手账3").assertExists()
            previewText("旧手账4").assertDoesNotExist()
            compose.mainClock.advanceTimeBy(440)
            previewText("旧手账1").assertExists()
            compose.onAllNodesWithText("旧手账1").assertCountEquals(0)
            compose.mainClock.advanceTimeBy(650)
            compose.onNodeWithTag("journal-opening").assertDoesNotExist()
            compose.onNode(hasSetTextAction()).assertTextContains("")
        } finally {
            compose.mainClock.autoAdvance = true
        }
        assertNull(written)
        val book = compose.onNodeWithTag("journal-pages")
        entries.forEach { entry ->
            book.performTouchInput { swipeLeft() }
            compose.onNodeWithText(entry.content).assertIsDisplayed()
        }
        Espresso.pressBack()
        compose.onNode(hasSetTextAction()).assertTextContains("")
        assertNull(written)
    }

    @Test
    fun oneEntryArrivingUnderTheCoverCanBeSkippedWithoutOpeningItsPhoto() {
        val previous = mutableStateOf(emptyList<JourneyJournal>())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val photo = "android.resource://${context.packageName}/${R.drawable.journal_paper}"
        show(previous = previous)
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithContentDescription("记录旅行手账").performClick()
            compose.mainClock.advanceTimeBy(96)
            compose.runOnIdle {
                previous.value = listOf(oldPage("photo", "", 1797955200000L).copy(imagePaths = listOf(photo)))
            }
            compose.mainClock.advanceTimeBy(500)
            val previewPhoto = compose.onNode(
                hasContentDescription("手账相片") and hasAnyAncestor(hasTestTag("journal-opening")),
                useUnmergedTree = true,
            ).assertIsDisplayed()
            previewPhoto.performTouchInput { click(center) }
            compose.mainClock.advanceTimeBy(48)
            compose.onNodeWithTag("journal-opening").assertDoesNotExist()
            compose.onNode(isDialog()).assertDoesNotExist()
            compose.onNodeWithContentDescription("已选图片").assertDoesNotExist()
            compose.onNode(hasSetTextAction()).assertTextContains("")
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("手账相片").assertIsDisplayed()
        assertNull(written)
    }

    @Test
    fun openingASavedTripNeverFlashesOlderPages() {
        val today = oldPage("today", "今天的海是蓝色的", 1797955200000L)
        show(initial = today, previous = mutableStateOf(listOf(oldPage("older", "昨天", 1797019200000L))))
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithContentDescription("已封存旅行手账").performClick()
            repeat(4) {
                compose.mainClock.advanceTimeBy(180)
                compose.onNodeWithTag("journal-opening").assertDoesNotExist()
                compose.onNode(hasSetTextAction()).assertTextContains(today.content)
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeLeft() }
        compose.onNodeWithText("昨天").assertIsDisplayed()
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeRight() }
        compose.onNode(hasSetTextAction()).assertTextContains(today.content)
        assertNull(written)
    }

    @Test
    fun digitalLetterheadLeavesUnusedSpaceCleanAndNeverClipsLongRoute() {
        val wide = mutableStateOf(false)
        compose.setContent {
            Box(Modifier.size(264.dp, 60.dp).background(Color.White).testTag("letterhead")) {
                JourneyLetterhead {
                    Box(Modifier.size(if (wide.value) 264.dp else 105.dp, 60.dp).background(Color.Green))
                }
            }
        }
        val header = compose.onNodeWithTag("letterhead")
        val compact = header.captureToImage().toPixelMap()
        val x = compact.width * 2 / 3
        // The modern digital notebook has no fabricated postal seal or ink.
        assertTrue((x until compact.width).all { i ->
            (0 until compact.height).all { j ->
                val pixel = compact[i, j]
                pixel.red > 0.98f && pixel.green > 0.98f && pixel.blue > 0.98f
            }
        })
        compose.runOnIdle { wide.value = true }
        val full = header.captureToImage().toPixelMap()
        for (i in x until full.width - 1 step 2) {
            for (j in 1 until full.height - 1 step 2) {
                assertTrue(full[i, j].green > 0.99f)
            }
        }
    }

    @Test
    fun partialTurnKeepsTheSpineAndUnderlyingPageStationary() {
        compose.setContent {
            val pager = rememberPagerState(initialPageOffsetFraction = 0.375f) { 2 }
            HorizontalPager(pager, Modifier.size(240.dp, 180.dp).testTag("spread")) { page ->
                Box(
                    Modifier.fillMaxSize().journalLeaf(pager, page)
                        .background(if (page == 0) Color.Red else Color.Blue)
                        .drawBehind {
                            val x = if (page == 0) 0f else size.width * 0.8f
                            drawRect(Color.Green, Offset(x, 0f), Size(size.width * 0.12f, size.height))
                        },
                )
            }
        }
        val pixels = compose.onNodeWithTag("spread").captureToImage().toPixelMap()
        fun sample(x: Float) = pixels[(pixels.width * x).toInt(), pixels.height / 2]
        assertTrue(sample(0.03f).green > 0.7f)
        assertTrue(sample(0.57f).red > 0.7f)
        assertTrue(sample(0.72f).blue > 0.6f)
        assertTrue(sample(0.86f).green > 0.7f)
    }

    @Test
    fun reversingAPartialTurnKeepsTheDraftAndTheSameEditor() {
        val entry = oldPage("old", "上次来时", 1797955200000L)
        show(previous = mutableStateOf(listOf(entry)))
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        val editor = compose.onNode(hasSetTextAction())
        editor.performTextInput("今天的旅程")
        val original = editor.fetchSemanticsNode().id
        val book = compose.onNodeWithTag("journal-pages")
        book.performTouchInput {
            down(Offset(width * 0.85f, height * 0.35f))
            moveTo(Offset(width * 0.43f, height * 0.35f), 160)
        }
        compose.mainClock.advanceTimeBy(80)
        book.performTouchInput {
            moveTo(Offset(width * 0.79f, height * 0.35f), 180)
            up()
        }
        assertEquals(original, editor.assertTextContains("今天的旅程").fetchSemanticsNode().id)
        compose.onNodeWithText("上次来时").assertDoesNotExist()
        assertNull(written)
    }

    @Test
    fun reducedMotionSkipsThePreviewAndKeepsSwipingAvailable() {
        val entry = oldPage("old", "海边", 1797955200000L)
        show(reduceMotion = true, previous = mutableStateOf(listOf(entry)))
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        compose.onNodeWithTag("journal-opening").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertTextContains("")
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeLeft() }
        compose.onNodeWithText("海边").assertIsDisplayed()
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeRight() }
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        assertNull(written)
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
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("移除第 1 张照片").assertDoesNotExist()
        compose.onNodeWithContentDescription("移除录音").assertDoesNotExist()
        compose.onNodeWithContentDescription("播放").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("00:12").assertIsDisplayed()
        compose.onNodeWithContentDescription("手账相片").performScrollTo().performClick()
        compose.onNode(isDialog()).assertIsDisplayed()
        // The image preview has its own platform Dialog window. Espresso's default
        // activity-root selector may wait on the background window without focus.
        // Inject the actual system Back key into the currently focused window instead.
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(100, 3_000)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            automation.executeShellCommand("input keyevent KEYCODE_BACK")
        ).use { it.readBytes() }
        compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithText("海风").assertIsDisplayed()
        assertNull(written)
        compose.onNodeWithContentDescription("播放").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription("暂停").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeRight() }
        compose.onNode(hasSetTextAction()).assertTextContains("夕阳西下")
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeLeft() }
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
        compose.onNodeWithTag("journal-opening").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTouchInput { swipeLeft() }
        compose.onNodeWithText("黄昏时分", substring = true).assertIsDisplayed()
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
        assertTrue("neutral digital facing leaf reaches screen edge=$left", left.red > 0.75f && left.green > 0.75f && left.blue > 0.75f)
        val paper = pixels[editor.left.toInt() - 2, y]
        assertTrue("paper=$paper", paper.red > 0.75f && paper.green > 0.7f && paper.blue > 0.6f)
        assertTrue(editor.left > 0f && editor.right < pixels.width)
        compose.onNodeWithText("完成").assertDoesNotExist()
    }

    @Test
    fun originalPaperToolsPreserveDraftAndOldPagesAreReadOnly() {
        show(reduceMotion = true, previous = mutableStateOf(listOf(oldPage("old", "海边", 1797955200000L))))
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        val paper = compose.onNodeWithTag("journal-pages")
        // The original ink-toned media chips live on the paper, not in an extra shell.
        compose.onNode(hasContentDescription("图片") and hasAnyAncestor(hasTestTag("journal-pages"))).assertIsDisplayed()
        compose.onNode(hasText("录音") and hasAnyAncestor(hasTestTag("journal-pages"))).assertIsDisplayed()
        compose.onNodeWithContentDescription("关闭").assertIsDisplayed()
        compose.onNodeWithTag("journal-save").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("窗外有海")
        paper.performTouchInput { swipeLeft() }
        compose.onNodeWithText("海边").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithContentDescription("图片").assertDoesNotExist()
        compose.onNodeWithText("录音").assertDoesNotExist()
        paper.performTouchInput { swipeRight() }
        compose.onNode(hasSetTextAction()).assertTextContains("窗外有海")
        tapOutside()
        paper.assertDoesNotExist()
        assertEquals("窗外有海", written?.content)
    }

    @Test
    fun matchingJournalPaperAndOldPageCapture() {
        val fixture = oldPage("current", "车窗外是青山，抵达时天空刚好放晴。", 1797955200000L)
        val old = oldPage("old", "第一次来时，海边有晚霞。", 1797019200000L)
        show(initial = fixture, reduceMotion = true, previous = mutableStateOf(listOf(old)))
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains(fixture.content)
        captureJournal("paper_current")
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeLeft() }
        compose.onNodeWithText(old.content).assertIsDisplayed()
        captureJournal("paper_previous")
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeRight() }
        compose.onNode(hasSetTextAction()).assertTextContains(fixture.content)
    }

    private fun captureJournal(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureShots") != "true") return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.externalCacheDir, "journal_page_shots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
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
    fun outsideTapSavesAFullPageAndXPersistsFurtherEdits() {
        show()
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        val note = "窗外是青山".repeat(20)
        compose.onNode(hasSetTextAction()).performTextInput(note)
        tapOutside()
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("临时修改")
        compose.onNodeWithContentDescription("关闭").performScrollTo().performClick()
        compose.onNodeWithTag("journal-pages").assertDoesNotExist()
        assertEquals("临时修改", written?.content)
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("临时修改")
    }

    @Test
    fun trueBackDismissalSavesAfterReturningFromReadOnlyPage() {
        show(reduceMotion = true, previous = mutableStateOf(listOf(oldPage("old", "曾经来过", 1797955200000L))))
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("再次抵达")
        compose.onNodeWithTag("journal-pages").performTouchInput { swipeLeft() }
        compose.onNodeWithText("曾经来过").assertIsDisplayed()
        Espresso.pressBack()
        // Back from a previous page should return to the draft without persisting or closing.
        compose.onNode(hasSetTextAction()).assertTextContains("再次抵达")
        assertNull(written)
        Espresso.pressBack()
        compose.onNodeWithTag("journal-pages").assertDoesNotExist()
        assertEquals("再次抵达", written?.content)
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("再次抵达")
    }

    @Test
    fun failedXSaveKeepsDraftAndASecondDismissalCanRetry() {
        show(reduceMotion = true, failFirstSave = true)
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("再试一次")
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("再试一次")
        assertNull(written)
        // The existing outside-tap path can safely retry the failed X save.
        tapOutside()
        compose.onNodeWithTag("journal-pages").assertDoesNotExist()
        assertEquals("再试一次", written?.content)
    }

    @Test
    fun closingAnEmptyNewNotebookDoesNotCreateARecord() {
        show(reduceMotion = true)
        compose.onNodeWithContentDescription("记录旅行手账").performClick()
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.onNodeWithTag("journal-pages").assertDoesNotExist()
        compose.onNodeWithContentDescription("记录旅行手账").assertIsDisplayed()
        assertNull(written)
    }

    @Test
    fun clearingExistingNoteAndClosingDoesNotSilentlyDeleteIt() {
        val original = oldPage("existing", "保留已经保存的记录", 1797955200000L)
        show(initial = original, reduceMotion = true)
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("")
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.onNodeWithTag("journal-pages").assertDoesNotExist()
        assertNull(written)
        compose.onNodeWithContentDescription("已封存旅行手账").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains(original.content)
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
