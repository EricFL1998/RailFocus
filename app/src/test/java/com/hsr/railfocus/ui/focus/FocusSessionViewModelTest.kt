package com.hsr.railfocus.ui.focus

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.repository.FocusTypeRepository
import com.hsr.railfocus.data.repository.JournalRepository
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.data.repository.PassengerSyncCoordinator
import com.hsr.railfocus.domain.model.PassengerSyncState
import com.hsr.railfocus.domain.model.StationFactsProvider
import com.hsr.railfocus.domain.service.DestinationCalculator
import com.hsr.railfocus.domain.service.JourneyTimerService
import com.hsr.railfocus.domain.service.JourneyEndRequests
import com.hsr.railfocus.domain.usecase.CancelJourneyUseCase
import com.hsr.railfocus.domain.usecase.CompleteJourneyUseCase
import com.hsr.railfocus.domain.usecase.GetMemoryRecallUseCase
import com.hsr.railfocus.domain.usecase.StartJourneyUseCase
import com.hsr.railfocus.service.FocusTimerService
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FocusSessionViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        StationFactsProvider.clearCloudOverlayForTest()
        FocusTimerService.isAppInForeground = false
        Dispatchers.resetMain()
    }

    @Test
    fun completingWhileLockedKeepsCompletionNotificationAndServiceAlive() = runTest {
        // 预载到站卡所需的知识库，避免用模拟 Context 读 Android 资源和文件目录。
        StationFactsProvider.loadSources({ """{"cities":{}}""" }) { emptyList() }
        val timerState = MutableStateFlow<JourneyTimerService.TimerState>(JourneyTimerService.TimerState.Idle)
        val timerService = mockk<JourneyTimerService>(relaxed = true)
        every { timerService.state } returns timerState
        every { timerService.progress } returns MutableStateFlow(null)
        every { timerService.livePath } returns MutableStateFlow(null)
        every { timerService.liveSegmentGeometries } returns MutableStateFlow(emptyList())
        every { timerService.reachedStations } returns MutableStateFlow(emptyList())

        val notificationManager = mockk<NotificationManager>(relaxed = true)
        val powerManager = mockk<PowerManager>()
        val keyguardManager = mockk<KeyguardManager>()
        every { powerManager.isInteractive } returns true
        every { keyguardManager.isKeyguardLocked } returns true

        val context = mockk<Context>(relaxed = true)
        every { context.getSystemService(Context.NOTIFICATION_SERVICE) } returns notificationManager
        every { context.getSystemService(PowerManager::class.java) } returns powerManager
        every { context.getSystemService(KeyguardManager::class.java) } returns keyguardManager

        val journeyRepository = mockk<JourneyRepository>(relaxed = true)
        coEvery { journeyRepository.getActiveJourney() } returns null

        val journalRepository = mockk<JournalRepository>(relaxed = true)
        every { journalRepository.observeHasEntries() } returns flowOf(false)

        val preferencesRepository = mockk<UserPreferencesRepository>(relaxed = true)
        every { preferencesRepository.focusDensity } returns flowOf("standard")
        every { preferencesRepository.keepScreenOnEnabled } returns flowOf(true)
        every { preferencesRepository.ambientSoundEnabled } returns flowOf(false)

        val syncCoordinator = mockk<PassengerSyncCoordinator>(relaxed = true)
        every { syncCoordinator.syncState } returns MutableStateFlow(PassengerSyncState.Disabled)

        val viewModel = FocusSessionViewModel(
            savedStateHandle = SavedStateHandle(),
            context = context,
            timerService = timerService,
            startJourneyUseCase = mockk<StartJourneyUseCase>(relaxed = true),
            completeJourneyUseCase = mockk<CompleteJourneyUseCase>(relaxed = true),
            cancelJourneyUseCase = mockk<CancelJourneyUseCase>(relaxed = true),
            journeyRepository = journeyRepository,
            journalRepository = journalRepository,
            focusTypeRepository = mockk<FocusTypeRepository>(relaxed = true),
            getMemoryRecallUseCase = mockk<GetMemoryRecallUseCase>(relaxed = true),
            preferencesRepository = preferencesRepository,
            railGraph = mockk<RailGraph>(relaxed = true),
            passengerSyncCoordinator = syncCoordinator,
            destinationCalculator = mockk<DestinationCalculator>(relaxed = true),
            getWindowScenery = mockk(relaxed = true),
            endRequests = JourneyEndRequests(),
        )
        advanceUntilIdle()

        // 即使活动未触发 onPause，只要处于锁屏状态，也不得取消到站通知或提前停止服务。
        FocusTimerService.isAppInForeground = true
        timerState.value = JourneyTimerService.TimerState.Completed
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isCompleted)
        verify(exactly = 0) { notificationManager.cancel(FocusTimerService.NOTIFICATION_ID_COMPLETED) }
        verify(exactly = 0) { context.stopService(any()) }

        // 解锁回到完成卡片后主动清理到站通知。
        viewModel.dismissCompletionNotification()
        verify(exactly = 1) { notificationManager.cancel(FocusTimerService.NOTIFICATION_ID_COMPLETED) }

        // 等待 viewModelScope 内的异步任务彻底退出，避免在 resetMain 之后泄漏回调。
        viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
    }
}
