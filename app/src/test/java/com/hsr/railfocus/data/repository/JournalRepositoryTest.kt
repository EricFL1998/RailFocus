package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.dataaccess.JournalDataAccess
import com.hsr.railfocus.data.local.entity.JourneyJournalEntity
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JournalRepositoryTest {
    private val data = mockk<JournalDataAccess>()
    private val repository = JournalRepository(mockk(), data)

    @Test
    fun removingVoiceWhileEditingDoesNotRestoreTheOldAudio() = runTest {
        var row = JourneyJournalEntity(
            id = "journal", journeyId = "trip", stationId = "station", stationName = "乐清东",
            content = "抵达", audioPath = "audio.m4a", audioDurationSec = 15, createdAt = 1L,
        )
        coEvery { data.getByJourneyId("trip") } answers { row }
        coEvery { data.update(any()) } answers { row = firstArg() }

        repository.saveJournal(
            journeyId = "trip", stationId = "station", stationName = "乐清东",
            content = "山海之间", imagePaths = listOf("photo.jpg"), audioPath = null, audioDurationSec = 0,
        )

        val saved = requireNotNull(repository.getByJourneyId("trip"))
        assertEquals("journal", saved.id)
        assertEquals(1L, saved.createdAt)
        assertEquals("山海之间", saved.content)
        assertEquals(listOf("photo.jpg"), saved.imagePaths)
        assertNull(saved.audioPath)
        assertEquals(0, saved.audioDurationSec)
    }
}
