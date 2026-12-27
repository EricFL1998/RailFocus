package com.hsr.railfocus.ui.navigation

import com.hsr.railfocus.data.preferences.SavedLocation
import com.hsr.railfocus.data.preferences.StartupPreferencesSnapshot
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.preferences.legacyWelcomeFlags
import com.hsr.railfocus.data.repository.StationRepository
import com.hsr.railfocus.data.repository.WeatherRepository
import com.hsr.railfocus.domain.model.PermissionsOverview
import com.hsr.railfocus.domain.usecase.CheckPermissionsUseCase
import dagger.Lazy
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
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
    private val welcomeFlags = linkedMapOf(
        "welcome" to "welcome.v1",
        "journal" to "journal.v1",
        "club" to "club.v1",
    )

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

    private val sampleLocation = SavedLocation(
        latitude = 39.8651,
        longitude = 116.3785,
        stationId = "北京南",
        stationName = "北京南站",
        city = "北京",
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        checkPermissions: CheckPermissionsUseCase,
        prefs: UserPreferencesRepository,
        weatherRepo: WeatherRepository = mockk(relaxed = true),
        stationRepo: StationRepository = mockk(relaxed = true),
        flags: Map<String, String> = welcomeFlags,
    ): StartDestinationViewModel = StartDestinationViewModel(
        checkPermissionsUseCase = checkPermissions,
        userPreferencesRepository = prefs,
        weatherRepository = Lazy { weatherRepo },
        stationRepository = Lazy { stationRepo },
        ioDispatcher = testDispatcher,
        welcomeFlags = flags,
    )

    @Test
    fun completedLegacyOnboardingDoesNotReplayTheSixOriginalPages() = runTest(testDispatcher) {
        val permissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        val seen = legacyWelcomeFlags(onboardingCompleted = true)
        val original = seen.associateBy { it.substringBefore('.') }
        assertEquals(setOf("welcome", "location", "journey", "focus_guard", "journal", "club"), original.keys)
        assertTrue(legacyWelcomeFlags(onboardingCompleted = false).isEmpty())
        coEvery { permissions() } returns allGrantedOverview
        every { prefs.themeMode } returns flowOf("auto")
        coEvery { prefs.readStartupSnapshot() } returns StartupPreferencesSnapshot(
            "auto", true, null, seenWelcomePages = seen,
        )

        val vm = createViewModel(permissions, prefs, flags = original)
        runCurrent()
        assertEquals(Screen.Home, vm.startDestination.value)
        assertTrue(vm.pendingWelcomePages.value.isEmpty())
        coVerify(exactly = 0) { prefs.markWelcomePageSeen(any()) }
    }

    @Test
    fun changedAndNewPagesFollowCurrentOrderAndOnlyViewedPagesPersist() = runTest(testDispatcher) {
        val permissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        val seen = mutableSetOf("welcome.v1", "journal.v1", "removed.v1", "club.v1")
        val flags = linkedMapOf(
            "journal" to "journal.v2",
            "routes" to "routes.v1",
            "welcome" to "welcome.v1",
            "club" to "club.v1",
        )
        coEvery { permissions() } returns allGrantedOverview
        every { prefs.themeMode } returns flowOf("auto")
        coEvery { prefs.readStartupSnapshot() } answers {
            StartupPreferencesSnapshot("auto", true, null, seenWelcomePages = seen.toSet())
        }
        coEvery { prefs.markWelcomePageSeen(any()) } answers { seen += firstArg<String>() }

        val vm = createViewModel(permissions, prefs, flags = flags)
        runCurrent()
        val pages = vm.pendingWelcomePages.value
        assertEquals(listOf("journal", "routes"), pages)
        coVerify(exactly = 0) { prefs.markWelcomePageSeen(any()) }

        vm.onWelcomePageShown("journal")
        vm.onWelcomePageShown("journal")
        runCurrent()
        assertEquals(listOf("journal", "routes"), pages)
        assertTrue(vm.pendingWelcomePages.value.isEmpty())
        coVerify(exactly = 1) { prefs.markWelcomePageSeen("journal.v2") }

        val restarted = createViewModel(permissions, prefs, flags = flags)
        runCurrent()
        assertEquals(listOf("routes"), restarted.pendingWelcomePages.value)
        restarted.onWelcomePageShown("routes")
        runCurrent()
        val reopened = createViewModel(permissions, prefs, flags = flags)
        runCurrent()
        assertTrue(reopened.pendingWelcomePages.value.isEmpty())
    }

    @Test
    fun interruptedOnboardingResumesAtFirstUnreadAndKeepsTheFinalStepUntilCompletion() = runTest(testDispatcher) {
        val permissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        coEvery { permissions() } returns allGrantedOverview
        every { prefs.themeMode } returns flowOf("auto")
        coEvery { prefs.readStartupSnapshot() } returns StartupPreferencesSnapshot(
            "auto", false, null, seenWelcomePages = setOf("welcome.v1", "club.v1"),
        )

        val vm = createViewModel(permissions, prefs)
        runCurrent()
        assertEquals(Screen.Onboarding(), vm.startDestination.value)
        assertEquals("journal", vm.initialWelcomePage)
        assertTrue(vm.pendingWelcomePages.value.isEmpty())

        coEvery { prefs.readStartupSnapshot() } returns StartupPreferencesSnapshot(
            "auto", false, null, seenWelcomePages = welcomeFlags.values.toSet(),
        )
        val restarted = createViewModel(permissions, prefs)
        runCurrent()
        assertEquals(Screen.Onboarding(), restarted.startDestination.value)
        assertEquals("club", restarted.initialWelcomePage)
        assertTrue(restarted.pendingWelcomePages.value.isEmpty())
    }

    @Test
    fun restoringPermissionsDoesNotConsumeUnreadWelcomePages() = runTest(testDispatcher) {
        val permissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        coEvery { permissions() } returns missingRequiredOverview
        every { prefs.themeMode } returns flowOf("auto")
        coEvery { prefs.readStartupSnapshot() } returns StartupPreferencesSnapshot(
            "auto", true, null, seenWelcomePages = setOf("welcome.v1", "journal.v1"),
        )

        val vm = createViewModel(permissions, prefs)
        runCurrent()
        assertEquals(Screen.Onboarding(startAtPermissions = true), vm.startDestination.value)
        assertEquals(listOf("club"), vm.pendingWelcomePages.value)
        coVerify(exactly = 0) { prefs.markWelcomePageSeen(any()) }
    }

    @Test
    fun homeDestination_holdsSplashUntilBothMapAndWeatherAreReady_andPrefetchesSavedStationAndWeather() = runTest(testDispatcher) {
        val checkPermissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        val weatherRepo = mockk<WeatherRepository>(relaxed = true)
        val stationRepo = mockk<StationRepository>(relaxed = true)

        coEvery { checkPermissions() } returns allGrantedOverview
        coEvery { prefs.readStartupSnapshot() } returns StartupPreferencesSnapshot(
            themeMode = "dark",
            onboardingCompleted = true,
            lastLocation = sampleLocation,
        )
        every { prefs.themeMode } returns flowOf("dark")

        val vm = createViewModel(checkPermissions, prefs, weatherRepo, stationRepo)
        runCurrent()

        assertTrue(vm.isBootstrapReady.value)
        assertEquals("dark", vm.themeMode.value)
        assertEquals(sampleLocation, vm.initialSavedLocation.value)
        assertEquals(Screen.Home, vm.startDestination.value)
        assertFalse(vm.isSplashReady.value)

        // 引导期拿到上次位置后立即并行预取天气与单站索引
        coVerify(exactly = 1) { weatherRepo.getWeather(sampleLocation.latitude, sampleLocation.longitude) }
        coVerify(exactly = 1) { stationRepo.getStationById(sampleLocation.stationId) }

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
        coEvery { prefs.readStartupSnapshot() } returns StartupPreferencesSnapshot(
            themeMode = "light",
            onboardingCompleted = true,
            lastLocation = null,
        )
        every { prefs.themeMode } returns flowOf("light")

        val vm = createViewModel(checkPermissions, prefs)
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
        coEvery { prefs.readStartupSnapshot() } returns StartupPreferencesSnapshot(
            themeMode = "auto",
            onboardingCompleted = false,
            lastLocation = null,
        )
        every { prefs.themeMode } returns flowOf("auto")

        val vm = createViewModel(checkPermissions, prefs)
        runCurrent()

        assertTrue(vm.isBootstrapReady.value)
        assertEquals(Screen.Onboarding(startAtPermissions = false), vm.startDestination.value)
        assertEquals("welcome", vm.initialWelcomePage)
        assertTrue(vm.pendingWelcomePages.value.isEmpty())
        assertTrue(vm.isSplashReady.value)
    }

    @Test
    fun homeDestination_releasesSplashOnSafetyTimeoutWhenWeatherStalls() = runTest(testDispatcher) {
        val checkPermissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        coEvery { checkPermissions() } returns allGrantedOverview
        coEvery { prefs.readStartupSnapshot() } returns StartupPreferencesSnapshot(
            themeMode = "auto",
            onboardingCompleted = true,
            lastLocation = null,
        )
        every { prefs.themeMode } returns flowOf("auto")

        val vm = createViewModel(checkPermissions, prefs)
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
    fun bootstrapTimeout_fallsBackToAutoThemeWhenSnapshotStalls() = runTest(testDispatcher) {
        val checkPermissions = mockk<CheckPermissionsUseCase>()
        val prefs = mockk<UserPreferencesRepository>()
        val neverComplete = CompletableDeferred<StartupPreferencesSnapshot>()
        val themeFlow = MutableSharedFlow<String>()
        coEvery { checkPermissions() } returns allGrantedOverview
        coEvery { prefs.readStartupSnapshot() } coAnswers { neverComplete.await() }
        every { prefs.themeMode } returns themeFlow

        val vm = createViewModel(checkPermissions, prefs)
        runCurrent()

        assertFalse(vm.isBootstrapReady.value)

        advanceTimeBy(StartDestinationViewModel.BOOTSTRAP_TIMEOUT_MS)
        runCurrent()

        assertTrue(vm.isBootstrapReady.value)
        assertEquals("auto", vm.themeMode.value)
    }
}
