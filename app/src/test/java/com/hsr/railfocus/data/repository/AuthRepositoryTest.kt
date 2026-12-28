package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.AuthSessionStore
import com.hsr.railfocus.data.local.StoredAuthSession
import com.hsr.railfocus.data.remote.auth.AuthApi
import com.hsr.railfocus.data.remote.auth.AuthSessionPayload
import com.hsr.railfocus.domain.model.AccountResult
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.domain.model.AuthState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryTest {

    private class FakeSessionStore(
        var saved: StoredAuthSession? = null,
    ) : AuthSessionStore {
        var saves = 0
            private set

        override suspend fun loadSession(): StoredAuthSession? = saved
        override suspend fun saveSession(session: StoredAuthSession) {
            saves++
            saved = session
        }

        override suspend fun clearSession() {
            saved = null
        }

        override suspend fun getOrCreateDeviceId(): String = "dev-test-01"
    }

    private fun sampleUser(nickname: String = "复兴号旅客", tier: String = "free") = AccountUser(
        id = "user-1",
        uid = 10001L,
        email = "rail@example.com",
        nickname = nickname,
        avatarSeed = 3,
        tier = tier,
    )

    @Test
    fun loginPersistsSessionAndUpdatesAuthState() = runTest {
        val api = mockk<AuthApi>()
        val store = FakeSessionStore()
        var now = 1_000_000L
        coEvery {
            api.loginWithEmail("rail@example.com", "Password123", "dev-test-01", "Pixel")
        } returns AccountResult.Success(
            AuthSessionPayload(
                accessToken = "acc-1",
                accessExpiresAtMs = now + 7_200_000L,
                refreshToken = "ref-1",
                refreshExpiresAtMs = now + 90L * 86_400_000L,
                user = sampleUser(),
            ),
        )

        val repo = AuthRepository(
            authApi = api,
            sessionStore = store,
            nowProvider = { now },
            deviceNameProvider = { "Pixel" },
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
        )
        advanceUntilIdle()

        assertEquals(AuthState.LoggedOut, repo.authState.value)

        val result = repo.login("rail@example.com", "Password123")
        assertTrue(result is AccountResult.Success)
        assertEquals(AuthState.LoggedIn(sampleUser()), repo.authState.value)
        assertEquals("acc-1", store.saved?.accessToken)
    }

    @Test
    fun refreshingProfileOnlyWritesTheSessionWhenTheProfileChanges() = runTest {
        val api = mockk<AuthApi>()
        val session = StoredAuthSession("access", 7_200_000L, "refresh", 10_000_000L, sampleUser())
        val store = FakeSessionStore(session)
        val repo = AuthRepository(api, store, { 1_000L }, { "Pixel" }, backgroundScope)
        val updated = sampleUser(tier = "pro")
        coEvery { api.getMe("access") } returnsMany listOf(
            AccountResult.Success(sampleUser()),
            AccountResult.Success(updated),
        )

        repo.refreshProfile()
        assertEquals(0, store.saves)
        assertEquals(AuthState.LoggedIn(session.user), repo.authState.value)

        repo.refreshProfile()
        assertEquals(1, store.saves)
        assertEquals(session.copy(user = updated), store.saved)
        assertEquals(AuthState.LoggedIn(updated), repo.authState.value)
    }

    @Test
    fun getValidAccessToken_refreshesNearExpiryAndPreservesSessionOnNetworkError() = runTest {
        val api = mockk<AuthApi>()
        var now = 1_000_000L
        val store = FakeSessionStore(
            saved = StoredAuthSession(
                accessToken = "acc-old",
                accessExpiresAtMs = now + 60_000L, // within 5 min refresh window
                refreshToken = "ref-old",
                refreshExpiresAtMs = now + 10_000_000L,
                user = sampleUser(),
            ),
        )
        coEvery {
            api.refreshSession("ref-old", "dev-test-01", "Pixel")
        } returns AccountResult.Error("network_error", "网络失败")

        val repo = AuthRepository(
            authApi = api,
            sessionStore = store,
            nowProvider = { now },
            deviceNameProvider = { "Pixel" },
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
        )
        advanceUntilIdle()

        // Network failure must NOT log out the user locally
        assertNull(repo.getValidAccessToken())
        assertTrue(repo.authState.value is AuthState.LoggedIn)

        // When refresh succeeds, tokens rotate cleanly
        coEvery {
            api.refreshSession("ref-old", "dev-test-01", "Pixel")
        } returns AccountResult.Success(
            AuthSessionPayload(
                accessToken = "acc-new",
                accessExpiresAtMs = now + 7_200_000L,
                refreshToken = "ref-new",
                refreshExpiresAtMs = now + 90L * 86_400_000L,
                user = sampleUser(tier = "pro"),
            ),
        )

        assertEquals("acc-new", repo.getValidAccessToken())
        assertEquals("ref-new", store.saved?.refreshToken)
        assertEquals("pro", (repo.authState.value as AuthState.LoggedIn).user.tier)
    }

    @Test
    fun getValidAccessToken_clearsSessionWhenRefreshTokenRevoked() = runTest {
        val api = mockk<AuthApi>()
        val now = 1_000_000L
        val store = FakeSessionStore(
            saved = StoredAuthSession(
                accessToken = "acc-old",
                accessExpiresAtMs = now - 1_000L,
                refreshToken = "ref-revoked",
                refreshExpiresAtMs = now + 10_000_000L,
                user = sampleUser(),
            ),
        )
        coEvery {
            api.refreshSession("ref-revoked", "dev-test-01", "Pixel")
        } returns AccountResult.Error("invalid_refresh_token", "过期")

        val repo = AuthRepository(
            authApi = api,
            sessionStore = store,
            nowProvider = { now },
            deviceNameProvider = { "Pixel" },
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
        )
        advanceUntilIdle()

        assertNull(repo.getValidAccessToken())
        assertEquals(AuthState.LoggedOut, repo.authState.value)
        assertNull(store.saved)
    }

    @Test
    fun logoutClearsLocalSessionAndNotifiesServer() = runTest {
        val api = mockk<AuthApi>()
        val now = 1_000_000L
        val store = FakeSessionStore(
            saved = StoredAuthSession(
                accessToken = "acc-1",
                accessExpiresAtMs = now + 7_200_000L,
                refreshToken = "ref-1",
                refreshExpiresAtMs = now + 10_000_000L,
                user = sampleUser(),
            ),
        )
        coEvery { api.logout("ref-1") } returns AccountResult.Success(Unit)

        val repo = AuthRepository(
            authApi = api,
            sessionStore = store,
            nowProvider = { now },
            deviceNameProvider = { "Pixel" },
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
        )
        advanceUntilIdle()

        repo.logout()
        assertEquals(AuthState.LoggedOut, repo.authState.value)
        assertNull(store.saved)
        coVerify(exactly = 1) { api.logout("ref-1") }
    }
}
