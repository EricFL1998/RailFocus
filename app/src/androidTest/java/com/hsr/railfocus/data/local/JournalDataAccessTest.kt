package com.hsr.railfocus.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.data.local.entity.JourneyJournalEntity
import com.hsr.railfocus.data.local.entity.JourneyRecordEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JournalDataAccessTest {
    @Test
    fun oldPagesUseExactStationIdAndNewestCreationFirst() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, UserDatabase::class.java).build()
        try {
            val journals = db.journalDataAccess()
            suspend fun visit(station: String, created: Long, edited: Long = created) {
                val trip = JourneyRecordEntity(
                    startStationId = "南京南", endStationId = station,
                    plannedDurationMin = 30, actualDurationMin = 30, pathJson = "[]",
                )
                db.journeyDataAccess().insert(trip)
                journals.insert(
                    JourneyJournalEntity(
                        journeyId = trip.id, stationId = station, stationName = station, content = "抵达",
                        createdAt = created, updatedAt = edited,
                    ),
                )
            }
            visit("杭州东", 10, edited = 40)
            visit("杭州", 30)
            visit("杭州东", 20)
            assertEquals(listOf(20L, 10L), journals.getByStationId("杭州东").map { it.createdAt })
            assertTrue(journals.getByStationId("杭州南").isEmpty())
        } finally {
            db.close()
        }
    }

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
