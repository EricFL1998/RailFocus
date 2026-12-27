package com.hsr.railfocus.domain.usecase

import android.content.Context
import androidx.room.withTransaction
import com.hsr.railfocus.data.local.UserDatabase
import com.hsr.railfocus.data.local.dataaccess.FocusTypeDataAccess
import com.hsr.railfocus.data.local.dataaccess.JournalDataAccess
import com.hsr.railfocus.data.local.dataaccess.JourneyDataAccess
import com.hsr.railfocus.data.local.dataaccess.VisitedStationDataAccess
import com.hsr.railfocus.data.local.entity.FocusTypeEntity
import com.hsr.railfocus.data.local.entity.JourneyJournalEntity
import com.hsr.railfocus.data.local.entity.JourneyRecordEntity
import com.hsr.railfocus.data.local.entity.VisitedStationRecordEntity
import com.hsr.railfocus.data.preferences.BackupPreferencesSnapshot
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.domain.model.BackupPreferences
import com.hsr.railfocus.domain.model.BackupSavedLocation
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class BackupRestoreUseCaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var userDatabase: UserDatabase
    private lateinit var journeyDataAccess: JourneyDataAccess
    private lateinit var visitedStationDataAccess: VisitedStationDataAccess
    private lateinit var focusTypeDataAccess: FocusTypeDataAccess
    private lateinit var journalDataAccess: JournalDataAccess
    private lateinit var preferencesRepository: UserPreferencesRepository
    private lateinit var importUseCase: ImportUserDataUseCase

    @Before
    fun setup() {
        mockkStatic("androidx.room.RoomDatabaseKt")
        context = mockk(relaxed = true)
        every { context.cacheDir } returns tempFolder.newFolder("cache")
        every { context.filesDir } returns tempFolder.newFolder("files")

        userDatabase = mockk(relaxed = true)
        coEvery { userDatabase.withTransaction(any<suspend () -> Any>()) } coAnswers {
            val block = secondArg<suspend () -> Any>()
            block()
        }

        journeyDataAccess = mockk(relaxed = true)
        visitedStationDataAccess = mockk(relaxed = true)
        focusTypeDataAccess = mockk(relaxed = true)
        journalDataAccess = mockk(relaxed = true)
        preferencesRepository = mockk(relaxed = true)
        importUseCase = ImportUserDataUseCase(
            context = context,
            userDatabase = userDatabase,
            journeyDataAccess = journeyDataAccess,
            visitedStationDataAccess = visitedStationDataAccess,
            focusTypeDataAccess = focusTypeDataAccess,
            journalDataAccess = journalDataAccess,
            preferencesRepository = preferencesRepository,
        )
    }

    @After
    fun tearDown() {
        unmockkStatic("androidx.room.RoomDatabaseKt")
    }

    @Test
    fun `全量导出与导入完整保留专注模式策略与偏好数据`() = runTest {
        val customFocusType = FocusTypeEntity(
            id = "deep_study",
            displayName = "考研冲刺",
            iconName = "MenuBook",
            colorHex = 0xFF1B5E20.toInt(),
            containerColorHex = 0xFFC8E6C9.toInt(),
            isRemovable = true,
            order = 3,
            allowNotifications = false,
            allowedNotificationCategories = "WORK",
            muteNotificationPreview = true,
            dndMode = "TOTAL_SILENCE",
            callFilter = "NONE",
            allowRepeatedCalls = false,
            autoReplySms = true,
            keepScreenOn = false,
            allowedAppPackages = "com.example.dict,com.example.notes",
        )
        val visitedRecord = VisitedStationRecordEntity(
            id = 1L,
            stationId = "hangzhou_east",
            journeyId = "j-1",
            visitedAt = 1_700_000_000_000L,
        )
        val journeyEntity = JourneyRecordEntity(
            id = "j-1",
            startStationId = "nanjing_south",
            endStationId = "hangzhou_east",
            plannedDurationMin = 60,
            actualDurationMin = 60,
            pathJson = """{"path":[],"totalDurationMin":60,"totalDistanceKm":256.0,"edges":[]}""",
            createdAt = 1_699_996_400_000L,
            completedAt = 1_700_000_000_000L,
            status = "COMPLETED",
            focusType = "考研冲刺",
            seatNumber = "03A",
            carriageNumber = "5",
            delayMinutes = 0,
            earnedTier = "GOLD",
        )
        val prefs = BackupPreferences(
            themeMode = "dark",
            preferredLocationProvider = "native",
            ambientSoundEnabled = false,
            ambientSoundVolume = 55,
            stationAnnouncementEnabled = false,
            keepScreenOnEnabled = false,
            focusDensity = "pure",
            unlockedCityFacts = listOf("杭州|西湖十景之一断桥残雪"),
            pausedAppsByScene = mapOf("deep_study" to listOf("com.social.app", "com.video.app")),
            lastLocation = BackupSavedLocation(
                latitude = 30.2908,
                longitude = 120.2127,
                stationId = "hangzhou_east",
                stationName = "杭州东",
                city = "杭州",
            ),
            passengerSyncEnabled = false,
        )

        coEvery { journeyDataAccess.getAllRecords() } returns listOf(journeyEntity)
        coEvery { visitedStationDataAccess.getAllRecords() } returns listOf(visitedRecord)
        coEvery { focusTypeDataAccess.getAllList() } returns listOf(customFocusType)
        coEvery { journalDataAccess.getAllJournals() } returns emptyList<JourneyJournalEntity>()
        coEvery { preferencesRepository.readBackupSnapshot() } returns BackupPreferencesSnapshot(
            preferences = prefs,
            lifetimeFocusMin = 1280,
            membershipTier = "GOLD",
            lastFocusTimestamp = 1_700_000_000_000L,
        )

        val exportUseCase = ExportUserDataUseCase(
            journeyDataAccess = journeyDataAccess,
            visitedStationDataAccess = visitedStationDataAccess,
            focusTypeDataAccess = focusTypeDataAccess,
            journalDataAccess = journalDataAccess,
            preferencesRepository = preferencesRepository,
        )

        val zipBytes = ByteArrayOutputStream()
        val exportResult = exportUseCase.exportToStream(zipBytes, appVersion = "4.0")
        assertTrue(exportResult.isSuccess)
        assertEquals(1, exportResult.getOrNull())

        val insertedFocusTypes = mutableListOf<FocusTypeEntity>()
        val insertedVisited = mutableListOf<VisitedStationRecordEntity>()
        val restoredPrefsSlot = slot<BackupPreferences>()
        val restoredPausedSlot = slot<Map<String, Set<String>>>()

        coEvery { focusTypeDataAccess.insert(capture(insertedFocusTypes)) } returns Unit
        coEvery { visitedStationDataAccess.insertAll(any()) } answers {
            insertedVisited.addAll(firstArg<List<VisitedStationRecordEntity>>())
        }
        coEvery {
            preferencesRepository.restoreBackupPreferences(
                backupPrefs = capture(restoredPrefsSlot),
                pausedAppsOverride = capture(restoredPausedSlot),
            )
        } returns Unit

        val importResult = importUseCase.importFromStream(ByteArrayInputStream(zipBytes.toByteArray()))
        assertTrue(importResult.isSuccess)
        val summary = importResult.getOrThrow()
        assertEquals(1, summary.journeys)
        assertEquals(1, summary.focusTypes)
        assertEquals(1, summary.visitedStations)

        assertEquals(1, insertedFocusTypes.size)
        val restoredType = insertedFocusTypes.single()
        assertEquals("deep_study", restoredType.id)
        assertEquals("考研冲刺", restoredType.displayName)
        assertFalse(restoredType.allowNotifications)
        assertEquals("WORK", restoredType.allowedNotificationCategories)
        assertTrue(restoredType.muteNotificationPreview)
        assertEquals("TOTAL_SILENCE", restoredType.dndMode)
        assertEquals("NONE", restoredType.callFilter)
        assertFalse(restoredType.allowRepeatedCalls)
        assertTrue(restoredType.autoReplySms)
        assertFalse(restoredType.keepScreenOn)
        assertEquals("com.example.dict,com.example.notes", restoredType.allowedAppPackages)

        assertEquals(1, insertedVisited.size)
        assertEquals("hangzhou_east", insertedVisited.single().stationId)
        assertEquals("j-1", insertedVisited.single().journeyId)
        assertEquals(1_700_000_000_000L, insertedVisited.single().visitedAt)

        assertEquals(prefs, restoredPrefsSlot.captured)
        assertEquals(setOf("com.social.app", "com.video.app"), restoredPausedSlot.captured["deep_study"])
        coVerify {
            preferencesRepository.restoreStatistics(
                lifetimeMin = 1280,
                tierName = "GOLD",
                lastFocusTimestamp = 1_700_000_000_000L,
            )
        }
    }

    @Test
    fun `旧备份忽略每日目标与打卡字段并保留常客统计和其他偏好`() = runTest {
        val legacyJson = """
            {
              "exportVersion": 3,
              "preferences": {
                "themeMode": "dark",
                "dailyGoalMin": 90,
                "todayFocusMin": 60,
                "todayFocusDate": "2026-12-26"
              },
              "statistics": {
                "lifetimeFocusMin": 1280,
                "focusStreak": 3,
                "membershipTier": "GOLD",
                "lastFocusTimestamp": 1700000000000
              }
            }
        """.trimIndent()

        importUseCase.importFromStream(legacyJson.byteInputStream()).getOrThrow()
        coVerify {
            preferencesRepository.restoreBackupPreferences(BackupPreferences(themeMode = "dark"), emptyMap())
            preferencesRepository.restoreStatistics(
                lifetimeMin = 1280,
                tierName = "GOLD",
                lastFocusTimestamp = 1_700_000_000_000L,
            )
        }
    }

    @Test
    fun `兼容导入旧版v2无偏好与无场景策略字段的备份`() = runTest {
        val legacyJson = """
            {
              "exportVersion": 2,
              "exportedAt": 1700000000000,
              "appVersion": "2.0",
              "journeys": [],
              "visitedStationIds": ["nanjing_south", "shanghai_hongqiao"],
              "focusTypes": [
                {
                  "id": "work",
                  "displayName": "工作",
                  "iconName": "Work",
                  "colorHex": -16776961,
                  "containerColorHex": -1,
                  "isRemovable": false,
                  "order": 0
                }
              ],
              "journals": [],
              "statistics": {
                "lifetimeFocusMin": 300,
                "focusStreak": 3,
                "membershipTier": "SILVER"
              }
            }
        """.trimIndent()

        val insertedFocusTypes = mutableListOf<FocusTypeEntity>()
        coEvery { focusTypeDataAccess.insert(capture(insertedFocusTypes)) } returns Unit

        val result = importUseCase.importFromStream(ByteArrayInputStream(legacyJson.toByteArray(Charsets.UTF_8)))
        assertTrue(result.isSuccess)
        val summary = result.getOrThrow()
        assertEquals(1, summary.focusTypes)
        assertEquals(2, summary.visitedStations)
        assertEquals("PRIORITY", insertedFocusTypes.single().dndMode)
        assertTrue(insertedFocusTypes.single().allowNotifications)
        coVerify { preferencesRepository.clearPausedApps() }
    }
}
