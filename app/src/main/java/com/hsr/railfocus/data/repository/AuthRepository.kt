package com.hsr.railfocus.data.repository

import android.os.Build
import com.hsr.railfocus.data.local.AuthSessionStore
import com.hsr.railfocus.data.local.StoredAuthSession
import com.hsr.railfocus.data.remote.auth.AuthApi
import com.hsr.railfocus.data.remote.auth.AuthSessionPayload
import com.hsr.railfocus.domain.model.AccountErrorMapper
import com.hsr.railfocus.domain.model.AccountResult
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.domain.model.AuthState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 账号与会话仓储
 *
 * 负责：
 * 1. 从加密存储恢复登录状态，对外暴露响应式 [authState]
 * 2. 管理注册 / 登录 / 找回密码 / 退出 / 注销 / 资料编辑 / 权益码兑换
 * 3. 提供 [getValidAccessToken] 自动静默续期能力（供账号接口与后续同车同步服务共用）
 */
@Singleton
class AuthRepository internal constructor(
    private val authApi: AuthApi,
    private val sessionStore: AuthSessionStore,
    private val nowProvider: () -> Long,
    private val deviceNameProvider: () -> String,
    scope: CoroutineScope,
) {

    @Inject
    constructor(
        authApi: AuthApi,
        sessionStore: AuthSessionStore,
    ) : this(
        authApi = authApi,
        sessionStore = sessionStore,
        nowProvider = System::currentTimeMillis,
        deviceNameProvider = { "${Build.MANUFACTURER} ${Build.MODEL}".trim() },
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )

    private val sessionMutex = Mutex()
    private var cachedSession: StoredAuthSession? = null
    private var initialized: Boolean = false

    private val _authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    init {
        scope.launch {
            ensureLoaded()
        }
    }

    /** 确保本地加密会话已完成加载 */
    suspend fun ensureLoaded() {
        sessionMutex.withLock {
            if (initialized) return
            val restored = sessionStore.loadSession()
            cachedSession = restored
            _authState.value = restored?.let { AuthState.LoggedIn(it.user) } ?: AuthState.LoggedOut
            initialized = true
        }
    }

    suspend fun sendEmailOtp(email: String, purpose: String): AccountResult<Int> {
        return authApi.sendEmailOtp(email.trim(), purpose)
    }

    suspend fun register(
        email: String,
        code: String,
        password: String,
        nickname: String,
    ): AccountResult<AccountUser> {
        val deviceId = sessionStore.getOrCreateDeviceId()
        return when (
            val result = authApi.registerWithEmail(
                email = email.trim(),
                code = code.trim(),
                password = password,
                nickname = nickname.trim(),
                deviceId = deviceId,
                deviceName = deviceNameProvider(),
            )
        ) {
            is AccountResult.Success -> {
                persistSession(result.data)
                AccountResult.Success(result.data.user)
            }
            is AccountResult.Error -> result
        }
    }

    suspend fun login(email: String, password: String): AccountResult<AccountUser> {
        val deviceId = sessionStore.getOrCreateDeviceId()
        return when (
            val result = authApi.loginWithEmail(
                email = email.trim(),
                password = password,
                deviceId = deviceId,
                deviceName = deviceNameProvider(),
            )
        ) {
            is AccountResult.Success -> {
                persistSession(result.data)
                AccountResult.Success(result.data.user)
            }
            is AccountResult.Error -> result
        }
    }

    suspend fun resetPassword(
        email: String,
        code: String,
        newPassword: String,
    ): AccountResult<Unit> {
        return authApi.resetPasswordWithEmail(
            email = email.trim(),
            code = code.trim(),
            newPassword = newPassword,
        )
    }

    /**
     * 获取有效的 Access Token；若距离过期不足 5 分钟或指定 [forceRefresh] 则自动通过 Refresh Token 静默续期。
     * 网络故障时保留本地登录态返回 null（离线友好）；仅在服务端明确拒绝 Refresh Token 时清空登录态。
     */
    suspend fun getValidAccessToken(forceRefresh: Boolean = false): String? {
        ensureLoaded()
        return sessionMutex.withLock {
            val current = cachedSession ?: return@withLock null
            val now = nowProvider()
            if (!forceRefresh && current.accessToken.isNotBlank() &&
                current.accessExpiresAtMs - now > ACCESS_REFRESH_WINDOW_MS
            ) {
                return@withLock current.accessToken
            }

            val deviceId = sessionStore.getOrCreateDeviceId()
            when (
                val refreshed = authApi.refreshSession(
                    refreshToken = current.refreshToken,
                    deviceId = deviceId,
                    deviceName = deviceNameProvider(),
                )
            ) {
                is AccountResult.Success -> {
                    val updated = refreshed.data.toStored()
                    cachedSession = updated
                    sessionStore.saveSession(updated)
                    _authState.value = AuthState.LoggedIn(updated.user)
                    updated.accessToken
                }
                is AccountResult.Error -> {
                    if (refreshed.code == "invalid_refresh_token" ||
                        refreshed.code == "account_banned" ||
                        refreshed.code == "user_not_found"
                    ) {
                        clearLocalSessionLocked()
                    }
                    null
                }
            }
        }
    }

    /** 从云端同步最新资料与会员等级 */
    suspend fun refreshProfile(): AccountResult<AccountUser> =
        withAuthorizedRequest { token -> authApi.getMe(token) }.also { res ->
            if (res is AccountResult.Success) {
                updateCachedUser(res.data)
            }
        }

    /** 更新昵称与/或头像风格种子 */
    suspend fun updateProfile(
        nickname: String? = null,
        avatarSeed: Int? = null,
    ): AccountResult<AccountUser> =
        withAuthorizedRequest { token ->
            authApi.updateProfile(
                accessToken = token,
                nickname = nickname?.trim(),
                avatarSeed = avatarSeed,
            )
        }.also { res ->
            if (res is AccountResult.Success) {
                updateCachedUser(res.data)
            }
        }

    /** 兑换 Pro 权益码 */
    suspend fun redeemCode(code: String): AccountResult<AccountUser> =
        withAuthorizedRequest { token ->
            authApi.redeemCode(token, code.trim())
        }.also { res ->
            if (res is AccountResult.Success) {
                updateCachedUser(res.data)
            }
        }

    /** 退出登录：尽力通知服务端吊销当前 Refresh Token，同时立即清除本地会话 */
    suspend fun logout() {
        ensureLoaded()
        val refreshToRevoke = sessionMutex.withLock {
            val token = cachedSession?.refreshToken
            clearLocalSessionLocked()
            token
        }
        if (!refreshToRevoke.isNullOrBlank()) {
            runCatching { authApi.logout(refreshToRevoke) }
        }
    }

    /** 注销账号：验证密码后永久删除云端账号并清除本地会话 */
    suspend fun deleteAccount(password: String): AccountResult<Unit> {
        val result = withAuthorizedRequest { token ->
            authApi.deleteAccount(token, password)
        }
        if (result is AccountResult.Success) {
            sessionMutex.withLock {
                clearLocalSessionLocked()
            }
        }
        return result
    }

    private suspend fun <T> withAuthorizedRequest(
        block: suspend (accessToken: String) -> AccountResult<T>,
    ): AccountResult<T> {
        val token = getValidAccessToken(forceRefresh = false)
            ?: return AccountResult.Error(
                "unauthorized",
                AccountErrorMapper.toUserMessage("unauthorized"),
            )
        val first = block(token)
        if (first is AccountResult.Error && first.code == "unauthorized") {
            val refreshed = getValidAccessToken(forceRefresh = true)
                ?: return AccountResult.Error(
                    "unauthorized",
                    AccountErrorMapper.toUserMessage("unauthorized"),
                )
            return block(refreshed)
        }
        return first
    }

    private suspend fun persistSession(payload: AuthSessionPayload) {
        sessionMutex.withLock {
            val stored = payload.toStored()
            cachedSession = stored
            initialized = true
            sessionStore.saveSession(stored)
            _authState.value = AuthState.LoggedIn(stored.user)
        }
    }

    private suspend fun updateCachedUser(user: AccountUser) {
        sessionMutex.withLock {
            val current = cachedSession ?: return
            if (current.user == user) return
            val updated = current.copy(user = user)
            sessionStore.saveSession(updated)
            cachedSession = updated
            _authState.value = AuthState.LoggedIn(user)
        }
    }

    private suspend fun clearLocalSessionLocked() {
        cachedSession = null
        initialized = true
        sessionStore.clearSession()
        _authState.value = AuthState.LoggedOut
    }

    private fun AuthSessionPayload.toStored(): StoredAuthSession = StoredAuthSession(
        accessToken = accessToken,
        accessExpiresAtMs = accessExpiresAtMs,
        refreshToken = refreshToken,
        refreshExpiresAtMs = refreshExpiresAtMs,
        user = user,
    )

    companion object {
        const val PURPOSE_REGISTER = "register"
        const val PURPOSE_RESET_PASSWORD = "reset_password"
        private const val ACCESS_REFRESH_WINDOW_MS = 5 * 60 * 1000L
    }
}
