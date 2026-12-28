package com.hsr.railfocus.ui.account

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.ui.components.SpiritAppearance
import com.hsr.railfocus.ui.components.SpiritBody
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountSettingsTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun cancelledAvatarSelectionIsDiscardedAndSavingAppliesOnlyTheNewChoice() {
        val user = AccountUser(id = "test", nickname = "旅客", avatarSeed = 0)
        val updates = mutableListOf<Int>()
        compose.setContent {
            RailFocusTheme {
                AccountSettingsContent(
                    authState = AuthState.LoggedIn(user),
                    uiState = AccountSettingsUiState(),
                    onBack = {},
                    onOpenTerms = {},
                    onOpenPrivacy = {},
                    onUpdateAvatarSeed = { updates.add(it) },
                )
            }
        }
        val edit = compose.onNodeWithContentDescription(context.getString(R.string.account_edit_avatar))
        val save = compose.onNodeWithText(context.getString(R.string.account_save))
        val blue = compose.onNodeWithText(SpiritBody.COBALT.displayName)
        edit.performTouchInput { click() }
        save.assertIsNotEnabled()
        blue.performTouchInput { click() }
        save.assertIsEnabled()
        compose.onNodeWithText(context.getString(R.string.account_cancel)).performTouchInput { click() }
        compose.runOnIdle { assertTrue(updates.isEmpty()) }

        edit.performTouchInput { click() }
        save.assertIsNotEnabled()
        blue.performTouchInput { click() }
        save.performTouchInput { click() }
        val expected = SpiritAppearance.fromSeed(user.avatarSeed).copy(body = SpiritBody.COBALT)
        compose.runOnIdle { assertEquals(listOf(expected.encodeSeed()), updates) }
    }
}
