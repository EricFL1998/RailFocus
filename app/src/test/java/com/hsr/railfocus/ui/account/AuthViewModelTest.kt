package com.hsr.railfocus.ui.account

import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.repository.AuthRepository
import com.hsr.railfocus.domain.model.AccountResult
import com.hsr.railfocus.domain.model.AccountUser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val preferences = mockk<UserPreferencesRepository>()
    private val repository = mockk<AuthRepository>()
    private lateinit var viewModel: AuthViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private fun fillForm(mode: AuthMode) {
        viewModel.setMode(mode)
        viewModel.onEmailChanged("rail@example.com")
        viewModel.onPasswordChanged("Password123")
        viewModel.onOtpCodeChanged("123456")
        viewModel.onNicknameChanged("旅客")
    }

    @Test
    fun `valid forms cannot contact account service before consent or after unchecking`() = runTest {
        coEvery { preferences.consumeAuthPricingNotice() } returns true
        viewModel = AuthViewModel(repository, preferences)
        runCurrent()
        viewModel.dismissPricingNotice()
        for (mode in AuthMode.entries) {
            fillForm(mode)
            assertFalse(viewModel.uiState.value.hasAgreedToTerms)
            viewModel.sendOtp()
            viewModel.submit()
            runCurrent()

            viewModel.onConsentChanged(true)
            viewModel.onConsentChanged(false)
            viewModel.sendOtp()
            viewModel.submit()
            runCurrent()
        }
        coVerify(exactly = 0) {
            repository.sendEmailOtp(any(), any())
            repository.login(any(), any())
            repository.register(any(), any(), any(), any())
            repository.resetPassword(any(), any(), any())
        }
    }

    @Test
    fun `consent survives mode changes but is not remembered on a new visit`() = runTest {
        coEvery { preferences.consumeAuthPricingNotice() } returns false
        coEvery { repository.login("rail@example.com", "Password123") } returns AccountResult.Success(AccountUser())
        viewModel = AuthViewModel(repository, preferences)
        viewModel.onConsentChanged(true)
        viewModel.setMode(AuthMode.REGISTER)
        fillForm(AuthMode.LOGIN)
        viewModel.submit()
        runCurrent()
        assertTrue(viewModel.uiState.value.authCompleted)

        viewModel.viewModelScope.cancel()
        viewModel = AuthViewModel(repository, preferences)
        runCurrent()
        assertFalse(viewModel.uiState.value.hasAgreedToTerms)
    }

    @Test
    fun `consent enables registration code and submission`() = runTest {
        coEvery { preferences.consumeAuthPricingNotice() } returns false
        coEvery {
            repository.sendEmailOtp("rail@example.com", AuthRepository.PURPOSE_REGISTER)
        } returns AccountResult.Success(60)
        coEvery {
            repository.register("rail@example.com", "123456", "Password123", "旅客")
        } returns AccountResult.Success(AccountUser())
        viewModel = AuthViewModel(repository, preferences)
        fillForm(AuthMode.REGISTER)
        viewModel.onConsentChanged(true)
        viewModel.sendOtp()
        runCurrent()
        assertEquals(60, viewModel.uiState.value.otpCooldownSec)
        assertFalse(viewModel.uiState.value.canSendOtp)
        viewModel.submit()
        runCurrent()
        assertTrue(viewModel.uiState.value.authCompleted)
    }

    @Test
    fun `consent enables password reset code and submission`() = runTest {
        coEvery { preferences.consumeAuthPricingNotice() } returns false
        coEvery {
            repository.sendEmailOtp("rail@example.com", AuthRepository.PURPOSE_RESET_PASSWORD)
        } returns AccountResult.Success(60)
        coEvery {
            repository.resetPassword("rail@example.com", "123456", "Password123")
        } returns AccountResult.Success(Unit)
        viewModel = AuthViewModel(repository, preferences)
        fillForm(AuthMode.RESET_PASSWORD)
        viewModel.onConsentChanged(true)
        viewModel.sendOtp()
        runCurrent()
        assertEquals(60, viewModel.uiState.value.otpCooldownSec)
        viewModel.submit()
        runCurrent()
        assertEquals(AuthMode.LOGIN, viewModel.uiState.value.mode)
        assertFalse(viewModel.uiState.value.authCompleted)
    }

    @Test
    fun `first visit shows notice once and dismissal survives mode changes and reopening`() = runTest {
        coEvery { preferences.consumeAuthPricingNotice() } returnsMany listOf(true, false)
        viewModel = AuthViewModel(mockk(), preferences)
        runCurrent()
        assertTrue(viewModel.uiState.value.showPricingNotice)

        viewModel.dismissPricingNotice()
        assertFalse(viewModel.uiState.value.showPricingNotice)
        for (mode in listOf(AuthMode.REGISTER, AuthMode.LOGIN)) {
            viewModel.setMode(mode)
            runCurrent()
            assertEquals(mode, viewModel.uiState.value.mode)
            assertFalse(viewModel.uiState.value.showPricingNotice)
        }
        coVerify(exactly = 1) { preferences.consumeAuthPricingNotice() }

        viewModel.viewModelScope.cancel()
        viewModel = AuthViewModel(mockk(), preferences)
        runCurrent()
        assertFalse(viewModel.uiState.value.showPricingNotice)
        coVerify(exactly = 2) { preferences.consumeAuthPricingNotice() }
    }

    @Test
    fun `first notice still appears if registration opens before preferences return`() = runTest {
        coEvery { preferences.consumeAuthPricingNotice() } returns true
        viewModel = AuthViewModel(mockk(), preferences)
        viewModel.setMode(AuthMode.REGISTER)
        runCurrent()

        assertEquals(AuthMode.REGISTER, viewModel.uiState.value.mode)
        assertTrue(viewModel.uiState.value.showPricingNotice)
        coVerify(exactly = 1) { preferences.consumeAuthPricingNotice() }
    }

    @Test
    fun `returning users never see a previously consumed notice`() = runTest {
        coEvery { preferences.consumeAuthPricingNotice() } returns false
        viewModel = AuthViewModel(mockk(), preferences)
        assertFalse(viewModel.uiState.value.showPricingNotice)
        runCurrent()
        assertFalse(viewModel.uiState.value.showPricingNotice)

        viewModel.setMode(AuthMode.REGISTER)
        runCurrent()
        assertFalse(viewModel.uiState.value.showPricingNotice)
        coVerify(exactly = 1) { preferences.consumeAuthPricingNotice() }
    }
}
