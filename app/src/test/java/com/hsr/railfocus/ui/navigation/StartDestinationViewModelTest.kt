package com.hsr.railfocus.ui.navigation

import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.domain.model.PermissionsOverview
import com.hsr.railfocus.domain.usecase.CheckPermissionsUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
class StartDestinationViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val allGrantedOverview = PermissionsOverview(
        permissions = emptyList(),
        allRequiredGranted = true,
        allImportantGranted = true,
    )

    private val missingRequiredOverview = PermissionsOverview(
        permissions = emptyList(),
        allRequiredGranted = false,
        allImportantGranted = false,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun homeDestination_holdsSplashUntilBothMapAndWeatherAreReady() = runTest(testDispatcher) {
        val checkPermissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        coEvery { checkPermissions() } returns allGrantedOverview
        every { prefs.onboardingCompleted } returns flowOf(true)
        every { prefs.themeMode } returns flowOf("dark")

        val vm = StartDestinationViewModel(checkPermissions, prefs)
        runCurrent()

        assertTrue(vm.isBootstrapReady.value)
        assertEquals("dark", vm.themeMode.value)
        assertEquals(Screen.Home, vm.startDestination.value)
        assertFalse(vm.isSplashReady.value)

        // 仅地图完成，天气尚未落定 -> 保持开屏
        vm.onHomeMapRendered()
        assertFalse(vm.isSplashReady.value)

        // 天气也落定 -> 释放开屏
        vm.onHomeWeatherSettled()
        assertTrue(vm.isSplashReady.value)
    }

    @Test
    fun homeDestination_releasesSplashWhenWeatherArrivesBeforeMap() = runTest(testDispatcher) {
        val checkPermissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        coEvery { checkPermissions() } returns allGrantedOverview
        every { prefs.onboardingCompleted } returns flowOf(true)
        every { prefs.themeMode } returns flowOf("light")

        val vm = StartDestinationViewModel(checkPermissions, prefs)
        runCurrent()

        vm.onHomeWeatherSettled()
        assertFalse(vm.isSplashReady.value)

        vm.onHomeMapRendered()
        assertTrue(vm.isSplashReady.value)
    }

    @Test
    fun onboardingDestination_releasesSplashImmediatelyWithoutWaitingForMapOrWeather() = runTest(testDispatcher) {
        val checkPermissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        coEvery { checkPermissions() } returns missingRequiredOverview
        every { prefs.onboardingCompleted } returns flowOf(false)
        every { prefs.themeMode } returns flowOf("auto")

        val vm = StartDestinationViewModel(checkPermissions, prefs)
        runCurrent()

        assertTrue(vm.isBootstrapReady.value)
        assertEquals(Screen.Onboarding(startAtPermissions = false), vm.startDestination.value)
        assertTrue(vm.isSplashReady.value)
    }

    @Test
    fun homeDestination_releasesSplashOnSafetyTimeoutWhenWeatherStalls() = runTest(testDispatcher) {
        val checkPermissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        coEvery { checkPermissions() } returns allGrantedOverview
        every { prefs.onboardingCompleted } returns flowOf(true)
        every { prefs.themeMode } returns flowOf("auto")

        val vm = StartDestinationViewModel(checkPermissions, prefs)
        runCurrent()

        vm.onHomeMapRendered()
        assertFalse(vm.isSplashReady.value)

        advanceTimeBy(StartDestinationViewModel.SPLASH_HOLD_TIMEOUT_MS - 1)
        runCurrent()
        assertFalse(vm.isSplashReady.value)

        advanceTimeBy(1)
        runCurrent()
        assertTrue(vm.isSplashReady.value)
    }

    @Test
    fun bootstrapTimeout_fallsBackToAutoThemeWhenPreferencesStall() = runTest(testDispatcher) {
        val checkPermissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        val stalledThemeFlow = MutableSharedFlow<String>()
        coEvery { checkPermissions() } returns allGrantedOverview
        every { prefs.onboardingCompleted } returns flowOf(true)
        every { prefs.themeMode } returns stalledThemeFlow

        val vm = StartDestinationViewModel(checkPermissions, prefs)
        runCurrent()

        assertFalse(vm.isBootstrapReady.value)

        advanceTimeBy(StartDestinationViewModel.BOOTSTRAP_TIMEOUT_MS)
        runCurrent()

        assertTrue(vm.isBootstrapReady.value)
        assertEquals("auto", vm.themeMode.value)
    }
}
