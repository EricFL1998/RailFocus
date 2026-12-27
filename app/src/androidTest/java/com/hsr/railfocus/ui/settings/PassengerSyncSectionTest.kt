package com.hsr.railfocus.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PassengerSyncSectionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun guestSeesLoginHintWithoutSyncOrWelcomeControls() {
        compose.setContent {
            RailFocusTheme {
                PassengerSyncSection(
                    isLoggedIn = false,
                    enabled = true,
                    onToggle = { error("Guest cannot change sync") },
                )
            }
        }
        compose.onNode(isToggleable()).assertDoesNotExist()
        compose.onNodeWithText("需登录账号后开启同车同步").assertIsDisplayed()
        compose.onNodeWithText("显示欢迎页").assertDoesNotExist()
    }

    @Test
    fun signedInPassengerCanStillToggleSync() {
        val changes = mutableListOf<Boolean>()
        compose.setContent {
            RailFocusTheme {
                PassengerSyncSection(
                    isLoggedIn = true,
                    enabled = true,
                    onToggle = { changes.add(it) },
                )
            }
        }
        compose.onNodeWithText("显示欢迎页").assertDoesNotExist()
        compose.onNode(isToggleable()).assertIsOn().performClick()
        compose.runOnIdle {
            assertEquals(listOf(false), changes)
        }
    }
}
