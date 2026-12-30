package com.hsr.railfocus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.domain.model.JourneyCompanions
import com.hsr.railfocus.domain.model.StationFact
import com.hsr.railfocus.ui.account.AccountSettingsContent
import com.hsr.railfocus.ui.account.AccountSettingsUiState
import com.hsr.railfocus.ui.account.UserAvatar
import com.hsr.railfocus.ui.components.CompanionAvatars
import com.hsr.railfocus.ui.components.CompletionOverlay
import com.hsr.railfocus.ui.components.SpiritAppearance
import com.hsr.railfocus.ui.components.SpiritBody
import com.hsr.railfocus.ui.components.SpiritHeadwear
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class JourneyArrivalTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun finalCountAppearsOnceWithoutMovingTheFinishActionOffScreen() {
        val count = mutableStateOf<JourneyCompanions?>(null)
        var finished = false
        compose.setContent {
            RailFocusTheme {
                CompletionOverlay(
                    startStation = "南京南", endStation = "上海虹桥", city = "上海",
                    duration = 78, focusType = FocusType.DEFAULT_LIST.first().copy(displayName = "写代码", iconName = "Code"),
                    stationFact = StationFact("上海", "铁路", "虹桥站的站台上，能望见飞往远方的飞机。"),
                    companions = count.value, onSaveJournal = { _, _, _, _ -> }, onBackHome = { finished = true },
                )
            }
        }
        compose.onNodeWithText("这一程，辛苦了").assertIsDisplayed()
        compose.runOnIdle { count.value = JourneyCompanions(26, listOf(3, 4, 1)) }
        compose.onNodeWithText("26 人与你同行").assertIsDisplayed()
        compose.onNodeWithText("上海虹桥").assertIsDisplayed()
        compose.onNodeWithContentDescription("记录旅行手账").assertIsDisplayed()
        compose.onNodeWithText("上海小记").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("虹桥站的站台上", substring = true).assertIsDisplayed()
        compose.onNodeWithText("26 人与你同行").assertIsDisplayed()
        // A completed journey is a compact result, not another ticket browsing screen.
        // Historical ticket browsing is exercised by JourneyPocketTest.
        compose.onNodeWithText("查看车票", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("查看车票", substring = true).assertDoesNotExist()
        compose.onAllNodesWithText("完成旅程").assertCountEquals(1)
        if (InstrumentationRegistry.getArguments().getString("captureShots") == "true") {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val directory = File(context.externalCacheDir, "arrival_review_shots").apply { mkdirs() }
            File(directory, "arrival.png").outputStream().use { output ->
                compose.onRoot().captureToImage().asAndroidBitmap()
                    .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output)
            }
        }
        compose.onNodeWithText("完成旅程").assertIsDisplayed().performClick()
        assertEquals(true, finished)
    }

    @Test
    fun largeTypeAndLongStationsKeepActionsReachable() {
        compose.setContent {
            RailFocusTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, 1.35f),
                    LocalReduceMotion provides true,
                ) {
                    Box(Modifier.width(320.dp)) {
                        CompletionOverlay(
                            startStation = "呼和浩特东", endStation = "乌兰察布", city = "乌兰察布",
                            duration = 135, focusType = FocusType.DEFAULT_LIST.first(),
                            stationFact = StationFact("乌兰察布", "铁路", "城市与草原相依。"),
                            delayMinutes = 12, companions = JourneyCompanions(108, emptyList()), journeyStartMs = 1000L,
                            onSaveJournal = { _, _, _, _ -> }, onBackHome = {},
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("晚点 12 分钟", substring = true).assertIsDisplayed()
        compose.onNodeWithText("与 108 人共乘一程").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("城市与草原相依。").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("完成旅程").assertIsDisplayed()
    }

    @Test
    fun focusAndArrivalCompanionsUseTheSamePortraitAsTheAccount() {
        val sizes = listOf(20.dp, 28.dp)
        val account = mutableStateOf(true)
        val seed = SpiritAppearance(SpiritBody.AMBER, SpiritHeadwear.HEADSET).encodeSeed()
        val user = AccountUser(id = "test", uid = 10001, avatarSeed = seed)
        compose.setContent {
            RailFocusTheme {
                Row {
                    for (size in sizes) {
                        Box(Modifier.testTag("portrait-$size")) {
                            if (account.value) UserAvatar(user, size) else CompanionAvatars(listOf(seed), size)
                        }
                    }
                }
            }
        }
        // 固定在同一位置，避免着色器在不同屏幕坐标的舍入影响逐像素比较。
        fun portraits() = sizes.associateWith { size ->
            compose.onNodeWithTag("portrait-$size").captureToImage().asAndroidBitmap()
        }
        val expected = portraits()
        compose.runOnIdle { account.value = false }
        val actual = portraits()
        for (size in sizes) {
            assertTrue("$size", expected.getValue(size).sameAs(actual.getValue(size)))
        }
    }

    @Test
    fun avatarEditorOpensFromThePortraitAndSavesOneCombinedChoice() {
        val saves = mutableListOf<Int>()
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    AccountSettingsContent(
                        AuthState.LoggedIn(AccountUser(id = "test", uid = 10001, nickname = "窗边旅客", avatarSeed = 0)),
                        AccountSettingsUiState(), onBack = {}, onUpdateAvatarSeed = { saves += it },
                        onOpenTerms = {}, onOpenPrivacy = {},
                    )
                }
            }
        }
        compose.onNodeWithText("机身涂装").assertDoesNotExist()
        compose.onNodeWithContentDescription("更换头像").performClick()
        compose.onNodeWithText("钴蓝号").performClick()
        compose.onNodeWithText("取消").performClick()
        assertEquals(emptyList<Int>(), saves)
        compose.onNodeWithContentDescription("更换头像").performClick()
        compose.onNodeWithText("保存").assertIsNotEnabled()
        val headset = compose.onNodeWithText("降噪耳麦")
        val original = headset.captureToImage().asAndroidBitmap()
        compose.onNodeWithText("钴蓝号").performClick()
        // 头饰选项要用选中的机身试戴，切换涂装后尚未选中的耳麦缩略图也应更新。
        assertFalse(original.sameAs(headset.captureToImage().asAndroidBitmap()))
        headset.performClick()
        compose.onNodeWithText("钴蓝号 · 降噪耳麦").assertIsDisplayed()
        compose.onNodeWithText("保存").performClick()
        assertEquals(listOf(SpiritAppearance(SpiritBody.COBALT, SpiritHeadwear.HEADSET).encodeSeed()), saves)
        compose.onNodeWithText("机身涂装").assertDoesNotExist()
    }
}
