package com.hsr.railfocus.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.hsr.railfocus.domain.model.BackupPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserPreferencesRepositoryTest {
    private val store = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            return transform(data.value).also { data.value = it }
        }
    }

    @Test
    fun `passenger sharing defaults on and only the local choice survives a restore`() = runTest {
        val preferences = UserPreferencesRepository(store)

        assertTrue(preferences.passengerSyncEnabled.first())
        preferences.restoreBackupPreferences(BackupPreferences(passengerSyncEnabled = false))
        assertTrue(preferences.passengerSyncEnabled.first())

        preferences.setPassengerSyncEnabled(true)
        preferences.restoreBackupPreferences(BackupPreferences(passengerSyncEnabled = false))
        assertTrue(preferences.passengerSyncEnabled.first())
        assertNull(preferences.readBackupSnapshot().preferences.passengerSyncEnabled)

        preferences.setPassengerSyncEnabled(false)
        preferences.restoreBackupPreferences(BackupPreferences(passengerSyncEnabled = true))
        assertFalse(UserPreferencesRepository(store).passengerSyncEnabled.first())
    }
}
