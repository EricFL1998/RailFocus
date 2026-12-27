package com.hsr.railfocus.ui.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.PermissionsOverview
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OnboardingTest {
    @get:Rule val compose = createComposeRule()

    private var logins = 0
    private var completions = 0

    private fun showWelcome(isLoggedIn: Boolean, companionsOnly: Boolean = false) {
        compose.setContent {
            RailFocusTheme {
                OnboardingPagerFlow(
                    overview = PermissionsOverview.from(emptyList()),
                    isLoggedIn = isLoggedIn,
                    onLogin = { logins++ },
                    onRequestPermission = { error("Unexpected permission request") },
                    onComplete = { completions++ },
                    companionsOnly = companionsOnly,
                )
            }
        }
    }

    private fun openLastPage(isLoggedIn: Boolean) {
        showWelcome(isLoggedIn)
        compose.onNodeWithText("开启旅程").performClick()
        repeat(4) { compose.onNodeWithText("继续").performClick() }
        compose.onNodeWithText("6 / 6").assertDoesNotExist()
        compose.onNodeWithText("这一程，有人同行").assertIsDisplayed()
    }

    @Test
    fun returningGuestSeesOnlyTheOriginalCompanionsPage() {
        showWelcome(isLoggedIn = false, companionsOnly = true)
        compose.onNodeWithText("这一程，有人同行").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeRight() }
        compose.onNodeWithText("账号 · 同车同步").assertIsDisplayed()
        compose.onNodeWithText("开启旅程").assertDoesNotExist()
        compose.onNodeWithText("登录").assertIsDisplayed().performClick()
        compose.onNodeWithText("跳过").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, logins)
            assertEquals(1, completions)
        }
    }

    @Test
    fun returningSignedInPassengerCanContinueFromSinglePage() {
        showWelcome(isLoggedIn = true, companionsOnly = true)
        compose.onNodeWithText("这一程，有人同行").assertIsDisplayed()
        compose.onNodeWithText("登录").assertDoesNotExist()
        compose.onNodeWithText("开始第一段旅程").performClick()
        compose.runOnIdle { assertEquals(1, completions) }
    }

    @Test
    fun swipeForwardAndBackWithoutPageNumbers() {
        showWelcome(isLoggedIn = false)
        compose.onNodeWithText("1 / 6").assertDoesNotExist()
        compose.onRoot().performTouchInput {
            swipeLeft(startX = width * 0.7f, endX = width * 0.3f, durationMillis = 800)
        }
        compose.onNodeWithText("从身边的车站出发").assertIsDisplayed()
        compose.onRoot().performTouchInput {
            swipeRight(startX = width * 0.3f, endX = width * 0.7f, durationMillis = 800)
        }
        val title = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.onboarding_welcome_title)
        compose.onNodeWithText(title).assertIsDisplayed()
    }

    @Test
    fun guestCanOpenLoginOrSkipWithoutAnExtraPage() {
        openLastPage(isLoggedIn = false)
        compose.onNodeWithText("登录").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, logins)
            assertEquals(0, completions)
        }
        compose.onNodeWithText("跳过").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, completions) }
    }

    @Test
    fun signedInPassengerCanStartDirectly() {
        openLastPage(isLoggedIn = true)
        compose.onNodeWithText("登录").assertDoesNotExist()
        compose.onNodeWithText("跳过").assertDoesNotExist()
        compose.onNodeWithText("开始第一段旅程").performClick()
        compose.runOnIdle { assertEquals(1, completions) }
    }
}
