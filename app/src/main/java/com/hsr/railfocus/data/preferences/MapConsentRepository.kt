package com.hsr.railfocus.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.hsr.railfocus.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class MapChoice { Loading, Unavailable, Ask, Disabled, Amap }

@Singleton
class MapConsentRepository @Inject constructor(@ApplicationContext context: Context) {
    // SDK consent belongs to this installation. Never restore it from a journey or system backup.
    private val store = PreferenceDataStoreFactory.create {
        context.noBackupFilesDir.resolve("map_consent.preferences_pb")
    }
    private val agreed = booleanPreferencesKey("amap_display_agreed")

    val choice: Flow<MapChoice> = if (!BuildConfig.AMAP_CONFIGURED ||
        context.applicationInfo.nativeLibraryDir.endsWith("/x86_64")
    ) {
        flowOf(MapChoice.Unavailable)
    } else {
        store.data.map {
            when (it[agreed]) {
                true -> MapChoice.Amap
                false -> MapChoice.Disabled
                null -> MapChoice.Ask
            }
        }.catch {
            if (it !is IOException) throw it
            emit(MapChoice.Unavailable)
        }
    }

    suspend fun select(online: Boolean) {
        store.edit { it[agreed] = online }
    }
}
