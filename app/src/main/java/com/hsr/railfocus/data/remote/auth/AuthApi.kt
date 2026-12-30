package com.hsr.railfocus.data.remote.auth

import com.hsr.railfocus.data.remote.BackendHttpClient
import com.hsr.railfocus.domain.model.AccountErrorMapper
import com.hsr.railfocus.domain.model.AccountResult
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.util.appJson
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable

@Serializable
data class AuthSessionPayload(
    val accessToken: String = "",
    val accessExpiresAtMs: Long = 0L,
    val refreshToken: String = "",
    val refreshExpiresAtMs: Long = 0L,
    val user: AccountUser = AccountUser(),
)

interface AuthApi {
    suspend fun sendEmailOtp(email: String, purpose: String): AccountResult<Int>
    suspend fun registerWithEmail(
        email: String,
        code: String,
        password: String,
        nickname: String,
        deviceId: String,
        deviceName: String,
    ): AccountResult<AuthSessionPayload>

    suspend fun loginWithEmail(
        email: String,
        password: String,
        deviceId: String,
        deviceName: String,
    ): AccountResult<AuthSessionPayload>

    suspend fun resetPasswordWithEmail(
        email: String,
        code: String,
        newPassword: String,
    ): AccountResult<Unit>

    suspend fun refreshSession(
        refreshToken: String,
        deviceId: String,
        deviceName: String,
    ): AccountResult<AuthSessionPayload>

    suspend fun logout(refreshToken: String): AccountResult<Unit>
    suspend fun getMe(accessToken: String): AccountResult<AccountUser>
    suspend fun updateProfile(
        accessToken: String,
        nickname: String?,
        avatarSeed: Int?,
    ): AccountResult<AccountUser>

    suspend fun deleteAccount(accessToken: String, password: String): AccountResult<Unit>
    suspend fun redeemCode(accessToken: String, code: String): AccountResult<AccountUser>
}

@Singleton
class HttpAuthApi @Inject constructor(
    private val http: BackendHttpClient,
) : AuthApi {

    @Serializable
    private data class SendCodeRequest(val email: String, val purpose: String)

    @Serializable
    private data class SendCodeResponse(val ok: Boolean = false, val cooldownSec: Int = 60)

    @Serializable
    private data class RegisterRequest(
        val email: String,
        val code: String,
        val password: String,
        val nickname: String,
        val deviceId: String,
        val deviceName: String,
    )

    @Serializable
    private data class LoginRequest(
        val email: String,
        val password: String,
        val deviceId: String,
        val deviceName: String,
    )

    @Serializable
    private data class ResetPasswordRequest(
        val email: String,
        val code: String,
        val newPassword: String,
    )

    @Serializable
    private data class RefreshRequest(
        val refreshToken: String,
        val deviceId: String,
        val deviceName: String,
    )

    @Serializable
    private data class LogoutRequest(val refreshToken: String)

    @Serializable
    private data class UserEnvelope(val user: AccountUser = AccountUser())

    @Serializable
    private data class UpdateProfileRequest(
        val nickname: String? = null,
        val avatarSeed: Int? = null,
    )

    @Serializable
    private data class DeleteAccountRequest(val password: String)

    @Serializable
    private data class RedeemRequest(val code: String)

    override suspend fun sendEmailOtp(email: String, purpose: String): AccountResult<Int> =
        execute(
            method = "POST",
            path = "/v1/auth/email/send-code",
            body = appJson.encodeToString(SendCodeRequest.serializer(), SendCodeRequest(email, purpose)),
        ) { raw ->
            appJson.decodeFromString<SendCodeResponse>(raw).cooldownSec
        }

    override suspend fun registerWithEmail(
        email: String,
        code: String,
        password: String,
        nickname: String,
        deviceId: String,
        deviceName: String,
    ): AccountResult<AuthSessionPayload> = execute(
        method = "POST",
        path = "/v1/auth/email/register",
        body = appJson.encodeToString(
            RegisterRequest.serializer(),
            RegisterRequest(email, code, password, nickname, deviceId, deviceName),
        ),
    ) { raw ->
        appJson.decodeFromString<AuthSessionPayload>(raw)
    }

    override suspend fun loginWithEmail(
        email: String,
        password: String,
        deviceId: String,
        deviceName: String,
    ): AccountResult<AuthSessionPayload> = execute(
        method = "POST",
        path = "/v1/auth/email/login",
        body = appJson.encodeToString(
            LoginRequest.serializer(),
            LoginRequest(email, password, deviceId, deviceName),
        ),
    ) { raw ->
        appJson.decodeFromString<AuthSessionPayload>(raw)
    }

    override suspend fun resetPasswordWithEmail(
        email: String,
        code: String,
        newPassword: String,
    ): AccountResult<Unit> = execute(
        method = "POST",
        path = "/v1/auth/email/reset-password",
        body = appJson.encodeToString(
            ResetPasswordRequest.serializer(),
            ResetPasswordRequest(email, code, newPassword),
        ),
    ) {}

    override suspend fun refreshSession(
        refreshToken: String,
        deviceId: String,
        deviceName: String,
    ): AccountResult<AuthSessionPayload> = execute(
        method = "POST",
        path = "/v1/auth/refresh",
        body = appJson.encodeToString(
            RefreshRequest.serializer(),
            RefreshRequest(refreshToken, deviceId, deviceName),
        ),
    ) { raw ->
        appJson.decodeFromString<AuthSessionPayload>(raw)
    }

    override suspend fun logout(refreshToken: String): AccountResult<Unit> = execute(
        method = "POST",
        path = "/v1/auth/logout",
        body = appJson.encodeToString(LogoutRequest.serializer(), LogoutRequest(refreshToken)),
    ) {}

    override suspend fun getMe(accessToken: String): AccountResult<AccountUser> = execute(
        method = "GET",
        path = "/v1/account/me",
        bearerToken = accessToken,
    ) { raw ->
        appJson.decodeFromString<UserEnvelope>(raw).user
    }

    override suspend fun updateProfile(
        accessToken: String,
        nickname: String?,
        avatarSeed: Int?,
    ): AccountResult<AccountUser> = execute(
        method = "PATCH",
        path = "/v1/account/profile",
        body = appJson.encodeToString(
            UpdateProfileRequest.serializer(),
            UpdateProfileRequest(nickname = nickname, avatarSeed = avatarSeed),
        ),
        bearerToken = accessToken,
    ) { raw ->
        appJson.decodeFromString<UserEnvelope>(raw).user
    }

    override suspend fun deleteAccount(accessToken: String, password: String): AccountResult<Unit> =
        // 服务端同时支持 DELETE 与 POST，使用 POST 避免部分 Android ROM 的 HttpURLConnection 限制 DELETE body
        execute(
            method = "POST",
            path = "/v1/account/delete",
            body = appJson.encodeToString(DeleteAccountRequest.serializer(), DeleteAccountRequest(password)),
            bearerToken = accessToken,
        ) {}

    override suspend fun redeemCode(accessToken: String, code: String): AccountResult<AccountUser> =
        execute(
            method = "POST",
            path = "/v1/account/redeem",
            body = appJson.encodeToString(RedeemRequest.serializer(), RedeemRequest(code)),
            bearerToken = accessToken,
        ) { raw ->
            appJson.decodeFromString<UserEnvelope>(raw).user
        }

    private suspend inline fun <T> execute(
        method: String,
        path: String,
        body: String? = null,
        bearerToken: String? = null,
        crossinline parser: (String) -> T,
    ): AccountResult<T> {
        return try {
            val response = http.request(
                method = method,
                path = path,
                jsonBody = body,
                bearerToken = bearerToken,
            )
            if (response.statusCode in 200..299) {
                AccountResult.Success(parser(response.body))
            } else {
                val code = http.parseErrorCode(response.body, response.statusCode)
                AccountResult.Error(code, AccountErrorMapper.toUserMessage(code))
            }
        } catch (_: Exception) {
            AccountResult.Error("network_error", AccountErrorMapper.toUserMessage("network_error"))
        }
    }
}
