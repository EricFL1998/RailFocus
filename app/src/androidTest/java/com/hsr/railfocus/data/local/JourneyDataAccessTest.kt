package com.hsr.railfocus.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JourneyDataAccessTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, UserDatabase::class.java).build()
    private val rail = Room.inMemoryDatabaseBuilder(context, RailDatabase::class.java).build()
    private val journeys = db.journeyDataAccess()
    private val visits = db.visitedStationDataAccess()
    private val repository = JourneyRepository(db, journeys, rail.stationDataAccess(), visits)
    private val start = Station(id = "A")
    private val stop = Station(id = "B")
    private val end = Station(id = "C")
    private val shortPath = PathResult(listOf(start, stop), 10, 20.0, emptyList())
    private val longPath = PathResult(listOf(start, stop, end), 20, 40.0, emptyList())
    private val id = "trip"

    @Before
    fun startJourney() = runBlocking {
        repository.saveJourney(
            JourneyRecord(
                id = id, startStation = start, endStation = stop, path = shortPath,
                plannedDurationMin = 10, actualDurationMin = 0, createdAt = 1L,
                status = JourneyStatus.ACTIVE, remainingSec = 600,
            ),
        )
    }

    @After
    fun closeDatabases() {
        db.close()
        rail.close()
    }

    @Test
    fun activeCheckpointsAdvanceUntilJustGoArrival() = runBlocking {
        repository.updateRemaining(id, 540)
        assertEquals(540, journeys.getActiveJourney()?.remainingSec)
        repository.updateActiveOpenEndedRoute(id, end.id, longPath, 300)
        val active = requireNotNull(repository.getActiveJourney())
        assertEquals(300, active.remainingSec)
        assertEquals(end.id, active.endStation.id)
        assertEquals(longPath, active.path)

        assertTrue(repository.completeJustGoJourney(id, stop, shortPath, 10, 600_001L))
        assertFalse(repository.completeJustGoJourney(id, end, longPath, 20, 1_200_001L))
        assertTerminalState(JourneyStatus.COMPLETED)
    }

    @Test
    fun cancellationRejectsLateCheckpointsAndCompletion() = runBlocking {
        assertTrue(repository.cancelJourney(id, 3))
        assertFalse(repository.completeJourney(id, 10))
        assertTerminalState(JourneyStatus.CANCELLED)
    }

    @Test
    fun cancellationPreservesImportedTicketWithAnExistingCompletionTime() = runBlocking {
        val imported = requireNotNull(journeys.getById(id)).copy(completedAt = 600_001L)
        journeys.insert(imported)
        assertFalse(repository.cancelJourney(id, 3))
        assertEquals(imported, journeys.getById(id))
    }

    @Test
    fun repeatedCompletionRecordsEachVisitOnlyOnce() = runBlocking {
        assertTrue(repository.completeJourney(id, 10))
        assertFalse(repository.completeJourney(id, 10))
        assertFalse(repository.cancelJourney(id, 3))
        assertTerminalState(JourneyStatus.COMPLETED)
    }

    @Test
    fun concurrentCompletionAndCancellationHaveOneWinner() = runBlocking {
        val completion = async(Dispatchers.Default) { repository.completeJourney(id, 10) }
        val cancellation = async(Dispatchers.Default) { repository.cancelJourney(id, 3) }
        val completed = completion.await()
        assertTrue(completed != cancellation.await())
        assertTerminalState(if (completed) JourneyStatus.COMPLETED else JourneyStatus.CANCELLED)
    }

    private suspend fun assertTerminalState(status: JourneyStatus) {
        val saved = requireNotNull(journeys.getById(id))
        assertEquals(status.name, saved.status)
        assertEquals(0, saved.remainingSec)
        assertEquals(stop.id, saved.endStationId)
        assertNull(journeys.getActiveJourney())

        // 模拟结束前已排队、结束后才执行的两种检查点。
        repository.updateRemaining(id, 90)
        assertEquals(saved, journeys.getById(id))
        repository.updateActiveOpenEndedRoute(id, end.id, longPath, 510)
        assertEquals(saved, journeys.getById(id))
        assertEquals(shortPath, repository.getJourneyById(id)?.path)
        val expected = if (status == JourneyStatus.COMPLETED) listOf(start.id, stop.id) else emptyList()
        assertEquals(expected, visits.getAllRecords().map { it.stationId })
    }
}
