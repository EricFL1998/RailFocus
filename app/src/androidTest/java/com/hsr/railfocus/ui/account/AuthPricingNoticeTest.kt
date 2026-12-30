package com.hsr.railfocus.ui.account

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AuthPricingNoticeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun noticeExplainsOngoingFreeAccessAndCanBeDismissedWithoutSubmitting() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val state = mutableStateOf(AuthUiState(showPricingNotice = true))
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                AuthScreenContent(
                    uiState = state.value,
                    onDismissPricingNotice = { state.value = state.value.copy(showPricingNotice = false) },
                    onBack = { error("关闭说明不应退出账号页") },
                    onModeChange = { state.value = state.value.copy(mode = it) },
                    onEmailChange = {},
                    onOtpCodeChange = {},
                    onPasswordChange = {},
                    onNicknameChange = {},
                    onConsentChange = { error("关闭说明不应代表同意条款") },
                    onOpenTerms = { error("关闭说明不应打开协议") },
                    onOpenPrivacy = { error("关闭说明不应打开隐私政策") },
                    onSendOtp = { error("关闭说明不应发送验证码") },
                    onSubmit = { error("关闭说明不应提交表单") },
                )
            }
        }
        compose.onNodeWithText("现在和以后都会完全免费", substring = true).assertIsDisplayed()
        compose.onNodeWithText("可能会对联网功能收费", substring = true).assertIsDisplayed()
        val center = compose.onNode(isDialog()).fetchSemanticsNode().boundsInRoot.center.x
        val labels = listOf(
            R.string.account_pricing_notice_title,
            R.string.account_pricing_notice_offline,
            R.string.account_pricing_notice_online,
            R.string.account_pricing_notice_dismiss,
        )
        // 逐行核对中心，避免文本框居中但段落仍然靠左。
        for (id in labels) {
            val node = compose.onNodeWithText(context.getString(id), useUnmergedTree = true).fetchSemanticsNode()
            compose.runOnIdle {
                val results = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
                val layout = results.single()
                repeat(layout.lineCount) { line ->
                    val midpoint = (layout.getLineLeft(line) + layout.getLineRight(line)) / 2f
                    assertEquals(
                        "${context.resources.getResourceEntryName(id)} 第 ${line + 1} 行未居中",
                        center, node.boundsInRoot.left + midpoint, 2f,
                    )
                }
            }
        }
        val dismiss = compose.onNodeWithText(context.getString(R.string.account_pricing_notice_dismiss))
        assertEquals(center, dismiss.fetchSemanticsNode().boundsInRoot.center.x, 2f)
        dismiss.performClick()
        compose.onNode(isToggleable()).assertIsOff()
        compose.onNodeWithText(context.getString(R.string.account_tab_register)).performClick()
        compose.onNodeWithText(context.getString(R.string.account_auth_register_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.account_pricing_notice_title)).assertDoesNotExist()
    }
}
