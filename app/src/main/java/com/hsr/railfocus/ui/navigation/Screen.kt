package com.hsr.railfocus.ui.navigation

import kotlinx.serialization.Serializable

/**
 * Type-safe navigation screen definitions
 */
sealed interface Screen {
    @Serializable
    data class Onboarding(val startAtPermissions: Boolean = false) : Screen

    @Serializable
    data object Home : Screen

    @Serializable
    data object TimeSelection : Screen

    @Serializable
    data class FocusSession(val destinationJson: String) : Screen

    @Serializable
    data object Settings : Screen

    /** 总旅程视图：全屏地图展示全部已完成旅程线路 */
    @Serializable
    data object AllJourneys : Screen

    @Serializable
    data object FocusTypeSettings : Screen

    /** 年度旅程总结（每年 12 月 21 日至 12 月 31 日开放） */
    @Serializable
    data object AnnualSummary : Screen

    /** 登录 / 注册 / 找回密码页 */
    @Serializable
    data object Auth : Screen

    /** 账户设置页（头像配色、昵称、权益码、登出、注销） */
    @Serializable
    data object AccountSettings : Screen
}
