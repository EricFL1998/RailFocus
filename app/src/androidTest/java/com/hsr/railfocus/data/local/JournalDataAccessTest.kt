package com.hsr.railfocus.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.data.local.entity.JourneyJournalEntity
import com.hsr.railfocus.data.local.entity.JourneyRecordEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JournalDataAccessTest {
    @Test
    fun onlySavedEntriesCountTowardsTheNotebook() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, UserDatabase::class.java).build()
        try {
            val journals = db.journalDataAccess()
            val trip = JourneyRecordEntity(
                startStationId = "台州", endStationId = "温州",
                plannedDurationMin = 30, actualDurationMin = 30, pathJson = "[]",
            )
            db.journeyDataAccess().insert(trip)
            assertFalse(journals.observeHasEntries().first())
            journals.insert(
                JourneyJournalEntity(
                    journeyId = trip.id, stationId = trip.endStationId, stationName = "温州", content = "到了",
                ),
            )
            assertTrue(journals.observeHasEntries().first())
            journals.deleteByJourneyId(trip.id)
            assertFalse(journals.observeHasEntries().first())
        } finally {
            db.close()
        }
    }
}
