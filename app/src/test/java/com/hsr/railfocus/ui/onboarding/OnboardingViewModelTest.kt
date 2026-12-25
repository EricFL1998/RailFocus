package com.hsr.railfocus.ui.onboarding

import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.repository.AuthRepository
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.PermissionState
import com.hsr.railfocus.domain.model.PermissionStatus
import com.hsr.railfocus.domain.model.PermissionType
import com.hsr.railfocus.domain.model.PermissionsOverview
import com.hsr.railfocus.domain.usecase.CheckPermissionsUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val permissions = mockk<CheckPermissionsUseCase>()
    private val preferences = mockk<UserPreferencesRepository>(relaxUnitFun = true)
    private val session = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    private val auth = mockk<AuthRepository> { every { authState } returns session }
    private val ready = PermissionsOverview.from(
        listOf(
            PermissionState(PermissionType.NOTIFICATIONS, PermissionStatus.GRANTED),
            PermissionState(PermissionType.SYSTEM_ALERT_WINDOW, PermissionStatus.GRANTED),
            PermissionState(PermissionType.RECORD_AUDIO, PermissionStatus.DENIED),
        ),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { permissions() } returns ready
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun cancellingLoginKeepsOnboardingOpenUntilGuestSkips() = runTest(dispatcher) {
        val vm = OnboardingViewModel(permissions, preferences, auth)
        vm.checkPermissions(returningFromLogin = true)
        runCurrent()
        assertEquals(OnboardingUiState.PermissionsRequired(ready), vm.uiState.value)
        coVerify(exactly = 0) { preferences.setOnboardingCompleted() }

        vm.completeOnboarding()
        runCurrent()
        assertEquals(OnboardingUiState.Completed, vm.uiState.value)
        coVerify(exactly = 1) { preferences.setOnboardingCompleted() }
    }

    @Test
    fun returningAfterLoginOrRegistrationFinishesOnce() = runTest(dispatcher) {
        val vm = OnboardingViewModel(permissions, preferences, auth)
        runCurrent()
        session.value = AuthState.LoggedIn(AccountUser())
        vm.checkPermissions(returningFromLogin = true)
        runCurrent()
        vm.checkPermissions()
        runCurrent()
        assertEquals(OnboardingUiState.Completed, vm.uiState.value)
        coVerify(exactly = 1) { preferences.setOnboardingCompleted() }
    }

    @Test
    fun restoringSessionAloneDoesNotSkipWelcome() = runTest(dispatcher) {
        session.value = AuthState.LoggedIn(AccountUser())
        val vm = OnboardingViewModel(permissions, preferences, auth)
        vm.checkPermissions()
        runCurrent()
        assertEquals(OnboardingUiState.PermissionsRequired(ready), vm.uiState.value)
        coVerify(exactly = 0) { preferences.setOnboardingCompleted() }
    }

    @Test
    fun neitherSkipNorLoginBypassesRevokedPermission() = runTest(dispatcher) {
        val vm = OnboardingViewModel(permissions, preferences, auth)
        runCurrent()
        val denied = PermissionsOverview.from(
            listOf(PermissionState(PermissionType.NOTIFICATIONS, PermissionStatus.DENIED)),
        )
        coEvery { permissions() } returns denied
        vm.completeOnboarding()
        runCurrent()
        assertEquals(OnboardingUiState.PermissionsRequired(denied), vm.uiState.value)

        session.value = AuthState.LoggedIn(AccountUser())
        vm.checkPermissions(returningFromLogin = true)
        runCurrent()
        assertEquals(OnboardingUiState.PermissionsRequired(denied), vm.uiState.value)
        coVerify(exactly = 0) { preferences.setOnboardingCompleted() }
    }
}
