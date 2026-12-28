package com.hsr.railfocus.ui.settings

import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.repository.FocusTypeRepository
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.domain.model.PermissionType
import com.hsr.railfocus.domain.repository.PermissionRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FocusTypeSettingsViewModelTest {
    private lateinit var viewModel: FocusTypeSettingsViewModel
    private val permissions = mockk<PermissionRepository>()
    private val scenes = mockk<FocusTypeRepository>(relaxed = true)
    private val saved = MutableStateFlow(FocusType.DEFAULT_LIST)

    @Before
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { scenes.getFocusTypesFlow() } returns saved
        viewModel = FocusTypeSettingsViewModel(mockk(), scenes, permissions)
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun existingScenesKeepTheirRulesWhenRenamed() = runTest {
        val scene = saved.value.last().copy(pausedAppPackages = setOf("example.app"), allowRepeatedCalls = true)
        saved.value = listOf(scene)
        val loaded = viewModel.focusTypes.filterNotNull().first { it.size == 1 }.single()
        viewModel.saveFocusType(loaded.copy(displayName = "夜读"))
        testScheduler.runCurrent()
        coVerify(exactly = 1) { scenes.saveFocusType(scene.copy(displayName = "夜读")) }
    }

    @Test
    fun returningFromPermissionSettingsRefreshesOnlyAppPausePermissions() = runTest {
        coEvery { permissions.checkSpecialPermission(PermissionType.SYSTEM_ALERT_WINDOW) } returns true
        coEvery { permissions.checkSpecialPermission(PermissionType.USAGE_STATS) } returnsMany listOf(false, true)
        viewModel.refreshPermissions()
        assertEquals(listOf(PermissionType.USAGE_STATS), viewModel.missingPermissions.first { it.isNotEmpty() })
        viewModel.refreshPermissions()
        viewModel.missingPermissions.first { it.isEmpty() }
        coVerify(exactly = 0) { permissions.checkAllPermissions() }
    }
}
