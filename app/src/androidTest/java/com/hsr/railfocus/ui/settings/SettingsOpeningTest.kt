package com.hsr.railfocus.ui.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.PermissionState
import com.hsr.railfocus.domain.model.PermissionStatus
import com.hsr.railfocus.domain.model.PermissionType
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsOpeningTest {
    @get:Rule val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun accountWorksBeforeTheLastPermissionIsReady() {
        var clicks = 0
        showSettings(PermissionStatus.DENIED, reduced = false, onAccountClick = { clicks++ })
        val account = compose.onNodeWithText(context.getString(R.string.account_not_logged_in))
        advanceToFirstFrameWith(account)
        compose.onNodeWithText(context.getString(PermissionType.entries.last().titleRes)).assertDoesNotExist()
        account.performClick()
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText(context.getString(PermissionType.entries.first().titleRes)).assertIsDisplayed()
        assertEquals(1, clicks)
    }

    @Test
    fun grantedPermissionsKeepTheFirstOptionsAndPreferencesOnSeparateFrames() {
        showSettings(PermissionStatus.GRANTED, reduced = false)
        val first = compose.onNodeWithText("外观")
        advanceToFirstFrameWith(first)
        compose.onNodeWithText("偏好").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("偏好").assertIsDisplayed()
    }

    @Test
    fun reducedMotionShowsAllGrantedSettingsImmediately() {
        showSettings(PermissionStatus.GRANTED, reduced = true)
        compose.onNodeWithText("外观").assertIsDisplayed()
        compose.onNodeWithText("偏好").assertIsDisplayed()
    }

    private fun advanceToFirstFrameWith(node: SemanticsNodeInteraction) {
        repeat(30) {
            if (node.isDisplayed()) return
            compose.mainClock.advanceTimeByFrame()
        }
        node.assertIsDisplayed()
    }

    private fun showSettings(status: PermissionStatus, reduced: Boolean, onAccountClick: () -> Unit = {}) {
        val permissions = PermissionType.entries.map { PermissionState(it, status) }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduced) {
                    SettingsList(
                        authState = AuthState.LoggedOut,
                        onAccountClick = onAccountClick,
                        permissionStates = permissions,
                        onRequestPermission = {},
                        firstOptions = { item { Text("外观") } },
                    ) { item { Text("偏好") } }
                }
            }
        }
    }

    @Test
    fun firstPermissionIsUsableBeforeTheLastRowIsLaidOut() {
        val permissions = PermissionType.entries.map { PermissionState(it, PermissionStatus.DENIED) }
        val chosen = mutableListOf<PermissionType>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme {
                PermissionsReminderSection(rememberPermissionRows(permissions), onRequestPermission = { chosen.add(it) })
            }
        }
        val first = compose.onNodeWithText(context.getString(permissions.first().type.titleRes))
        val last = compose.onNodeWithText(context.getString(permissions.last().type.titleRes))
        first.assertIsDisplayed()
        last.assertDoesNotExist()
        first.performClick()
        compose.mainClock.autoAdvance = true
        last.assertExists()
        assertEquals(listOf(permissions.first().type), chosen)
    }
}
