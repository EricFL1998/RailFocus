package com.hsr.railfocus.ui.account

import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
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
