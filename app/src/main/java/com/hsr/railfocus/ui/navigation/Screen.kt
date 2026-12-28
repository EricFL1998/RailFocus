package com.hsr.railfocus.ui.navigation

import com.hsr.railfocus.ui.legal.LegalDocument
import kotlinx.serialization.Serializable

/**
 * Type-safe navigation screen definitions
 */
sealed interface Screen {
    @Serializable
    data class Onboarding(
        val startAtPermissions: Boolean = false,
        val pageIds: List<String> = emptyList(),
    ) : Screen

    @Serializable
    data object Home : Screen

    @Serializable
    data object TimeSelection : Screen

    @Serializable
    data class FocusSession(val destinationJson: String) : Screen

    @Serializable
    data object Settings : Screen

    @Serializable
    data object FocusTypeSettings : Screen

    /** 从「我的」右上角进入。入口类型可恢复，按钮坐标仅在当前窗口使用。 */
    @Serializable
    data class MyPage(val entry: MyPageEntry) : Screen

    /** 从「我的」抽屉中的卡片原位展开，保留下面的面板。 */
    @Serializable
    data object MyFocusScenes : Screen

    /** 年度旅程总结（每年 12 月 21 日至 12 月 31 日开放） */
    @Serializable
    data object AnnualSummary : Screen

    /** 登录 / 注册 / 找回密码页 */
    @Serializable
    data object Auth : Screen

    @Serializable
    data class Legal(val document: LegalDocument) : Screen

    /** 账户设置页（头像配色、昵称、权益码、登出、注销） */
    @Serializable
    data object AccountSettings : Screen
}

@Serializable
enum class MyPageEntry { SETTINGS, ACCOUNT, AUTH }
