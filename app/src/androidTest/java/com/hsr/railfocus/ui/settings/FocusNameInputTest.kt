package com.hsr.railfocus.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FocusNameInputTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun previewFollowsTheSameSceneNameAsThePassenger() {
        compose.setContent {
            RailFocusTheme {
                EditFocusTypeSheet(null, emptyList(), onGrant = {}, onDismiss = {}, onSave = {})
            }
        }
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("画漫画")
        compose.onNodeWithText("同车显示 · 画画").assertIsDisplayed()
        field.performTextReplacement("写作业")
        compose.onNodeWithText("同车显示 · 学习").assertIsDisplayed()
        field.performTextReplacement("午间小憩")
        compose.onNodeWithText("同车显示 · 小睡").assertIsDisplayed()
        field.performTextReplacement("睡前看书")
        compose.onNodeWithText("同车显示 · 阅读").assertIsDisplayed()
        field.performTextReplacement("个人计划")
        compose.onNodeWithText("同车显示 · 其他").assertIsDisplayed()
    }

    @Test
    fun preventSavingMoreThanFourCharacters() {
        var name = ""
        compose.setContent {
            RailFocusTheme {
                EditFocusTypeSheet(null, emptyList(), onGrant = {}, onDismiss = {}, onSave = { name = it.displayName })
            }
        }
        val field = compose.onNode(hasSetTextAction())
        val done = compose.onNodeWithText("完成")
        done.assertIsNotEnabled()
        field.performTextReplacement("一二三四五")
        compose.onNodeWithText("5/4").assertIsDisplayed()
        done.assertIsNotEnabled()
        field.performTextReplacement("复习英语")
        compose.onNodeWithText("4/4").assertIsDisplayed()
        done.assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals("复习英语", name) }
    }
}
