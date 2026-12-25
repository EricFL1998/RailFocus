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
    fun preventSavingMoreThanFourCharacters() {
        var name = ""
        compose.setContent {
            RailFocusTheme {
                AddFocusTypeDialog(onDismiss = {}, onConfirm = { text, _, _ -> name = text })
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
