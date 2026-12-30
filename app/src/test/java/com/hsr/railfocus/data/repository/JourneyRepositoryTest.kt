package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.dataaccess.JourneyDataAccess
import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.entity.JourneyRecordEntity
import com.hsr.railfocus.data.local.entity.StationEntity
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.util.appJson
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JourneyRepositoryTest {
    private val journeys = mockk<JourneyDataAccess>()
    private val stations = mockk<StationDataAccess>()
    private val repository = JourneyRepository(mockk(), journeys, stations, mockk())
    private val start = Station("A", "始发", "始发站", lat = 30.1, lng = 115.3)
    private val end = Station("B", "旧名", "旧名站", lat = 30.5, lng = 115.6)
    private val currentEnd = StationEntity("B", "现名", "现名站", "", "", 30.6, 115.8, false, 3)
    private val path = PathResult(
        listOf(start, end), 15, 55.0, listOf(PathResult.PathEdge(start, end, 15, "铁路", 55.0)),
    )
    private val ticket = JourneyRecordEntity(
        id = "ticket", startStationId = start.id, endStationId = end.id,
        plannedDurationMin = 15, actualDurationMin = 15, pathJson = appJson.encodeToString(path),
    )

    @Test
    fun byIdUsesTheSavedStationOnlyWhenTheCurrentStationIsMissing() = runTest {
        coEvery { journeys.getById(ticket.id) } returns ticket
        coEvery { stations.getById(start.id) } returns null
        coEvery { stations.getById(end.id) } returns currentEnd

        val record = requireNotNull(repository.getJourneyById(ticket.id))
        assertEquals(start, record.startStation)
        assertEquals(currentEnd.name, record.endStation.name)
        assertEquals(30.6, record.endStation.lat, 0.0)
        assertEquals(path, record.path)
    }

    @Test
    fun sameIdWithReplacedOrCorruptPathNeverUsesThePreviousSnapshot() = runTest {
        val replacement = path.copy(totalDistanceKm = 80.0)
        coEvery { journeys.getById(ticket.id) } returnsMany listOf(
            ticket,
            ticket.copy(pathJson = appJson.encodeToString(replacement)),
            ticket.copy(pathJson = "{"),
        )
        coEvery { stations.getById(any()) } returns null

        assertEquals(path, repository.getJourneyById(ticket.id)?.path)
        assertEquals(replacement, repository.getJourneyById(ticket.id)?.path)
        assertNull(repository.getJourneyById(ticket.id))
    }

    @Test
    fun rejectedOpenEndedCheckpointCannotChangeTheSavedPath() = runTest {
        coEvery { journeys.getById(ticket.id) } returns ticket
        coEvery { journeys.updateActiveOpenEndedRoute(any(), any(), any(), any()) } returns Unit
        coEvery { stations.getById(any()) } returns null
        repository.updateActiveOpenEndedRoute(ticket.id, end.id, path.copy(totalDistanceKm = 150.0), 30)
        assertEquals(path, repository.getJourneyById(ticket.id)?.path)
    }

    @Test
    fun unchangedHistorySkipsStationLookupButNewSnapshotsAreRestored() = runTest {
        val replacement = path.copy(totalDistanceKm = 60.0)
        every { journeys.getCompletedHistoryFlow() } returns flowOf(
            listOf(ticket),
            listOf(ticket.copy()),
            listOf(ticket.copy(pathJson = appJson.encodeToString(replacement))),
        )
        coEvery { stations.getStationsByIds(any()) } returns emptyList()
        val snapshots = repository.getJourneyHistoryFlow().toList()
        assertEquals(listOf(path, replacement), snapshots.map { it.single().path })
        coVerify(exactly = 2) { stations.getStationsByIds(any()) }
    }

    @Test
    fun activeJourneyCanRecoverBothEndpointsIncludingOneOnlySavedOnAnEdge() = runTest {
        val active = ticket.copy(
            status = "ACTIVE", remainingSec = 240,
            pathJson = appJson.encodeToString(path.copy(path = listOf(start))),
        )
        coEvery { journeys.getActiveJourney() } returns active
        coEvery { stations.getById(any()) } returns null

        val record = requireNotNull(repository.getActiveJourney())
        assertEquals(start, record.startStation)
        assertEquals(end, record.endStation)
        assertEquals(JourneyStatus.ACTIVE, record.status)
        assertEquals(240, record.remainingSec)
    }

    @Test
    fun historyKeepsRemovedStationsWithoutGuessingFromOtherTicketsOrPathOrder() = runTest {
        val other = ticket.copy(id = "other", status = "CANCELLED")
        val mismatched = ticket.copy(id = "mismatch", endStationId = "C")
        val corrupt = ticket.copy(id = "corrupt", pathJson = "{")
        every { journeys.getCompletedHistoryFlow() } returns flowOf(listOf(ticket, mismatched, corrupt, other))
        coEvery { stations.getStationsByIds(any()) } returns emptyList()
        coEvery { journeys.getById(mismatched.id) } returns mismatched
        coEvery { stations.getById(any()) } returns null

        val history = repository.getJourneyHistoryFlow().first()
        assertEquals(listOf(ticket.id, other.id), history.map { it.id })
        assertEquals(start, history.first().startStation)
        assertEquals(end, history.first().endStation)
        coVerify(exactly = 1) { stations.getStationsByIds(any()) }
        coVerify(exactly = 0) { stations.getById(any()) }
        assertNull(repository.getJourneyById(mismatched.id))
    }
}
