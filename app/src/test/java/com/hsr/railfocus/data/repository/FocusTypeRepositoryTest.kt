package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.dataaccess.FocusTypeDataAccess
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.domain.model.FocusType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusTypeRepositoryTest {
    private val dao = mockk<FocusTypeDataAccess>(relaxUnitFun = true)
    private val prefs = mockk<UserPreferencesRepository>(relaxUnitFun = true)
    private val repository = FocusTypeRepository(dao, prefs)

    @Test
    fun editedPresetNameIsNotResetAndLegacyNamesArePreserved() = runTest {
        val scene = FocusType.DEFAULT_LIST.first().copy(displayName = "练算法")
        every { dao.getAllFlow() } returns flowOf(listOf(scene.toEntity()))
        every { prefs.pausedAppsByScene } returns flowOf(emptyMap())
        assertEquals("练算法", repository.getFocusTypesFlow().first().single().displayName)
        val old = scene.copy(displayName = "这是旧版长名字")
        coEvery { dao.getById(scene.id) } returns old.toEntity()
        repository.saveFocusType(old)
        coVerify { dao.insert(old.toEntity()) }
        val invalid = runCatching { repository.saveFocusType(scene.copy(displayName = "新的长名字")) }
        assertTrue(invalid.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun pausedAppsUseSceneIdAndLeaveNotificationsAlone() = runTest {
        val scene = FocusType.DEFAULT_LIST.first().copy(allowedAppPackages = "app.chat")
        val other = scene.copy(id = "another")
        every { dao.getAllFlow() } returns flowOf(listOf(scene.toEntity(), other.toEntity()))
        val packages = MutableStateFlow(mapOf(scene.id to setOf("app.game", "app.music")))
        every { prefs.pausedAppsByScene } returns packages
        val scenes = repository.getFocusTypesFlow().first()
        assertEquals(setOf("app.game", "app.music"), scenes.first().pausedAppPackages)
        assertEquals("app.chat", scenes.first().allowedAppPackages)
        assertTrue(scenes.last().pausedAppPackages.isEmpty())
        packages.value = emptyMap()
        assertTrue(repository.getFocusTypesFlow().first().all { it.pausedAppPackages.isEmpty() })
    }

    @Test
    fun savingClearingAndDeletingUpdateTheLocalSelection() = runTest {
        val scene = FocusType.DEFAULT_LIST[1].copy(
            allowNotifications = false,
            pausedAppPackages = setOf("app.video"),
        )
        coEvery { dao.getById(scene.id) } returns scene.toEntity(order = 3)
        repository.saveFocusType(scene)
        coVerify { prefs.setPausedApps(scene.id, setOf("app.video")) }
        coVerify { dao.insert(scene.toEntity(3)) }
        repository.saveFocusType(scene.copy(pausedAppPackages = emptySet()))
        repository.deleteFocusType(scene.id)
        coVerify(exactly = 2) { prefs.setPausedApps(scene.id, emptySet()) }
        coEvery { dao.getCount() } returns 0
        repository.clearAll()
        coVerify { prefs.clearPausedApps() }
    }
}
