package com.hsr.railfocus.domain.model

import kotlinx.serialization.Serializable

/**
 * Rail Focus 云端账号领域模型
 */
@Serializable
data class AccountUser(
    val id: String = "",
    val uid: Long = 0L,
    val email: String = "",
    val nickname: String = "",
    val avatarSeed: Int = 0,
    val tier: String = "free",
    val proExpiresAt: Long? = null,
    val createdAt: Long = 0L,
) {
    val displayName: String
        get() = nickname.trim().ifEmpty {
            if (uid > 0L) "旅客 #$uid" else email.substringBefore('@').ifBlank { "铁道旅客" }
        }

    fun isPro(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!tier.equals("pro", ignoreCase = true)) return false
        val exp = proExpiresAt ?: return true
        return exp > nowMs
    }
}

/**
 * 本地登录态快照
 */
sealed interface AuthState {
    data object LoggedOut : AuthState
    data class LoggedIn(val user: AccountUser) : AuthState
}

/**
 * 账号相关操作结果
 */
sealed interface AccountResult<out T> {
    data class Success<T>(val data: T) : AccountResult<T>
    data class Error(val code: String, val message: String) : AccountResult<Nothing>
}

object AccountErrorMapper {
    fun toUserMessage(code: String, fallback: String? = null): String = when (code) {
        "invalid_email" -> "请输入有效的邮箱地址"
        "invalid_password" -> "密码长度需为 8 至 72 位"
        "invalid_nickname" -> "请输入有效昵称（1 至 24 字）"
        "nickname_immutable" -> "昵称注册后不可修改"
        "invalid_purpose" -> "验证码请求类型无效"
        "email_already_registered" -> "该邮箱已注册，请直接登录"
        "email_not_found" -> "该邮箱尚未注册"
        "otp_cooldown" -> "发送过于频繁，请 60 秒后再试"
        "otp_daily_limit" -> "今日验证码发送次数已达上限，请明天再试"
        "invalid_otp" -> "验证码不正确或已过期"
        "invalid_credentials" -> "邮箱或密码不正确"
        "account_banned" -> "该账号已被限制使用"
        "invalid_refresh_token", "unauthorized" -> "登录状态已过期，请重新登录"
        "user_not_found" -> "账号不存在"
        "invalid_redeem_code" -> "权益码无效，请核对后重试"
        "redeem_code_already_used" -> "该权益码已被使用"
        "rate_limited" -> "操作过于频繁，请稍后再试"
        "network_error" -> "网络连接失败，请检查网络后重试"
        else -> fallback?.takeIf { it.isNotBlank() } ?: "服务暂时不可用（$code）"
    }
}
