package com.hsr.railfocus.ui.settings

import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.repository.FactsSyncRepository
import com.hsr.railfocus.data.repository.FactsSyncResult
import com.hsr.railfocus.data.repository.FactsSyncStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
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
class SettingsViewModelTest {
    private lateinit var viewModel: SettingsViewModel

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
    fun `facts refresh skips automatic sync and duplicate taps then allows retries`() = runTest {
        val status = MutableStateFlow(FactsSyncStatus(syncing = true))
        val repository = mockk<FactsSyncRepository>()
        every { repository.status } returns status
        coEvery { repository.warmUpFromLocalCache() } returns Unit
        coEvery { repository.syncIfNeeded(force = true) } returnsMany listOf(
            FactsSyncResult.Failure("offline"),
            FactsSyncResult.UpToDate,
            FactsSyncResult.Synced(latestRevision = 2, appliedChanges = 1, activeCloudCount = 2),
        )
        viewModel = SettingsViewModel(
            context = mockk(),
            userPreferencesRepository = mockk(relaxed = true),
            focusTypeRepository = mockk(relaxed = true),
            journeyRepository = mockk(),
            destinationCalculator = mockk(),
            appUpdateRepository = mockk(),
            authRepository = mockk(relaxed = true),
            exportUserDataUseCase = mockk(),
            importUserDataUseCase = mockk(),
            permissionRepository = mockk(),
            factsSyncRepository = repository,
        )
        viewModel.syncFacts()
        runCurrent()
        coVerify(exactly = 1) { repository.warmUpFromLocalCache() }
        coVerify(exactly = 0) { repository.syncIfNeeded(any()) }

        status.value = status.value.copy(syncing = false)
        repeat(2) { viewModel.syncFacts() }
        assertEquals(FactsSyncFeedback.Syncing, viewModel.factsSyncFeedback.value)
        runCurrent()
        coVerify(exactly = 1) { repository.syncIfNeeded(force = true) }
        assertEquals(FactsSyncFeedback.Failed, viewModel.factsSyncFeedback.value)

        viewModel.syncFacts()
        runCurrent()
        assertEquals(FactsSyncFeedback.UpToDate, viewModel.factsSyncFeedback.value)
        viewModel.syncFacts()
        runCurrent()
        assertEquals(FactsSyncFeedback.Synced, viewModel.factsSyncFeedback.value)
    }
}
