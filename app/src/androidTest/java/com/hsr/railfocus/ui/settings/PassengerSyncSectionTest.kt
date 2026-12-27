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
    fun guestCanOpenWelcomeWithoutChangingSync() {
        var opens = 0
        compose.setContent {
            RailFocusTheme {
                PassengerSyncSection(
                    isLoggedIn = false,
                    enabled = true,
                    onToggle = { error("Guest cannot change sync") },
                    onShowWelcome = { opens++ },
                )
            }
        }
        compose.onNode(isToggleable()).assertDoesNotExist()
        compose.onNodeWithText("显示欢迎页").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun openingWelcomeAndTogglingSyncAreIndependent() {
        var opens = 0
        val changes = mutableListOf<Boolean>()
        compose.setContent {
            RailFocusTheme {
                PassengerSyncSection(
                    isLoggedIn = true,
                    enabled = true,
                    onToggle = { changes.add(it) },
                    onShowWelcome = { opens++ },
                )
            }
        }
        compose.onNodeWithText("显示欢迎页").performClick()
        compose.runOnIdle { assertEquals(emptyList<Boolean>(), changes) }
        compose.onNode(isToggleable()).assertIsOn().performClick()
        compose.runOnIdle {
            assertEquals(1, opens)
            assertEquals(listOf(false), changes)
        }
    }
}
