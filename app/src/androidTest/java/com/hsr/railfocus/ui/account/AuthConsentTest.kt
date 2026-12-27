package com.hsr.railfocus.ui.account

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AuthConsentTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun readingDocumentsDoesNotConsentAndUncheckingBlocksBothActions() {
        val state = mutableStateOf(AuthUiState())
        val opened = mutableListOf<String>()
        compose.setContent {
            RailFocusTheme {
                AuthScreenContent(
                    uiState = state.value,
                    onBack = {},
                    onModeChange = { state.value = state.value.copy(mode = it) },
                    onEmailChange = {},
                    onOtpCodeChange = {},
                    onPasswordChange = {},
                    onNicknameChange = {},
                    onConsentChange = { state.value = state.value.copy(hasAgreedToTerms = it) },
                    onOpenTerms = { opened.add("用户协议") },
                    onOpenPrivacy = { opened.add("隐私政策") },
                    onSendOtp = { error("勾选或阅读不应自动发码") },
                    onSubmit = { error("勾选或阅读不应自动提交") },
                    onDismissPricingNotice = {},
                )
            }
        }

        val checkbox = compose.onNode(isToggleable())
        val login = compose.onNode(hasText("登录") and !isSelectable())
        checkbox.assertIsOff()
        login.assertIsNotEnabled()
        val label = "我已阅读并同意用户协议和隐私政策"
        val links = compose.onNodeWithText(label).performScrollTo()
        for (title in listOf("用户协议", "隐私政策")) {
            links.performFirstLinkClick { label.substring(it.start, it.end) == title }
            checkbox.assertIsOff()
        }
        compose.runOnIdle { assertEquals(listOf("用户协议", "隐私政策"), opened) }
        checkbox.performClick()
        login.assertIsEnabled()
        compose.onNodeWithText("注册").performScrollTo().performClick()
        val otp = compose.onNodeWithText("获取验证码")
        val register = compose.onNodeWithText("注册并登录")
        checkbox.assertIsOn()
        otp.assertIsEnabled()
        register.assertIsEnabled()
        checkbox.performScrollTo().performClick()
        otp.assertIsNotEnabled()
        register.assertIsNotEnabled()
    }
}
