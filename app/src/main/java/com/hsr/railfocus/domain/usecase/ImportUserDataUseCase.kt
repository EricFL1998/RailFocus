package com.hsr.railfocus.domain.usecase

import android.content.Context
import android.util.Base64
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import com.hsr.railfocus.data.local.UserDatabase
import com.hsr.railfocus.data.local.dataaccess.FocusTypeDataAccess
import com.hsr.railfocus.data.local.dataaccess.JournalDataAccess
import com.hsr.railfocus.data.local.dataaccess.JourneyDataAccess
import com.hsr.railfocus.data.local.dataaccess.VisitedStationDataAccess
import com.hsr.railfocus.data.local.entity.FocusTypeEntity
import com.hsr.railfocus.data.local.entity.JourneyJournalEntity
import com.hsr.railfocus.data.local.entity.JourneyRecordEntity
import com.hsr.railfocus.data.local.entity.VisitedStationRecordEntity
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.domain.model.AppBackupData
import com.hsr.railfocus.domain.model.BackupMediaFile
import com.hsr.railfocus.util.appJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.inject.Inject

/**
 * 导入全量用户数据 UseCase - 支持流式 ZIP 容器与旧版 JSON 格式自适应
 *
 * 完整恢复旅程、打卡车站明细、全部专注模式（含勿扰/通知/来电/常亮/放行应用/暂停应用策略）、
 * 旅行手账与图片/语音媒体、常客统计、已解锁城市知识以及应用偏好设置。
 */
class ImportUserDataUseCase @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val userDatabase: UserDatabase,
    private val journeyDataAccess: JourneyDataAccess,
    private val visitedStationDataAccess: VisitedStationDataAccess,
    private val focusTypeDataAccess: FocusTypeDataAccess,
    private val journalDataAccess: JournalDataAccess,
    private val preferencesRepository: UserPreferencesRepository,
) {
    data class ImportSummary(
        val journeys: Int,
        val visitedStations: Int,
        val focusTypes: Int,
        val journals: Int,
    )

    suspend fun importFromStream(inputStream: InputStream): Result<ImportSummary> = withContext(Dispatchers.IO) {
        try {
            val buffered = BufferedInputStream(inputStream)
            buffered.mark(4)
            val header = ByteArray(4)
            val readCount = buffered.read(header)
            buffered.reset()

            val isZip = readCount == 4 &&
                header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()

            if (isZip) {
                importFromZip(buffered)
            } else {
                importFromLegacyJson(buffered)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun importFromZip(inputStream: InputStream): Result<ImportSummary> {
        var backupData: AppBackupData? = null
        val restoredMediaMap = mutableMapOf<String, String>()
        // 媒体先解压到 cache 临时目录：等 data.json 解析成功、确认备份有效后，
        // 再删除旧媒体并移入正式目录，避免选错文件时误删已有手账媒体
        val tempRoot = File(context.cacheDir, "import_media_tmp")
        tempRoot.deleteRecursively()
        // use {} 保证解析中途异常时流一定关闭
        ZipInputStream(inputStream).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                val name = entry.name
                if (name == "data.json") {
                    val out = ByteArrayOutputStream()
                    zipIn.copyTo(out, bufferSize = 8192)
                    val jsonString = out.toString("UTF-8")
                    backupData = appJson.decodeFromString<AppBackupData>(jsonString)
                } else if (name.startsWith("media/journals/") && !entry.isDirectory) {
                    val parts = name.split('/')
                    if (parts.size >= 4) {
                        val safeJourneyId = File(parts[2]).name
                        val safeFileName = File(parts.last()).name
                        if (safeJourneyId.isNotBlank() && safeJourneyId != "." && safeJourneyId != ".." &&
                            safeFileName.isNotBlank() && safeFileName != "." && safeFileName != ".."
                        ) {
                            val dir = File(tempRoot, safeJourneyId).apply { mkdirs() }
                            val targetFile = File(dir, safeFileName)
                            FileOutputStream(targetFile).use { fileOut ->
                                zipIn.copyTo(fileOut, bufferSize = 8192)
                            }
                            restoredMediaMap["$safeJourneyId/$safeFileName"] = targetFile.absolutePath
                        }
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }

        val backup = backupData ?: run {
            tempRoot.deleteRecursively()
            return Result.failure(Exception("备份文件不包含有效的 data.json 数据"))
        }

        // 备份有效：删除旧媒体目录，把临时文件移入正式位置
        File(context.filesDir, "journals").deleteRecursively()
        val finalMediaMap = mutableMapOf<String, String>()
        for ((key, tempPath) in restoredMediaMap) {
            val tempFile = File(tempPath)
            val jId = tempFile.parentFile?.name ?: continue
            val targetDir = File(context.filesDir, "journals/$jId").apply { mkdirs() }
            val target = File(targetDir, tempFile.name)
            try {
                val ok = tempFile.renameTo(target) || run {
                    tempFile.copyTo(target, overwrite = true)
                    tempFile.delete()
                    true
                }
                if (ok) finalMediaMap[key] = target.absolutePath
            } catch (_: Exception) {}
        }
        tempRoot.deleteRecursively()
        return saveBackupData(backup, finalMediaMap)
    }

    private suspend fun importFromLegacyJson(inputStream: InputStream): Result<ImportSummary> {
        val jsonString = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val backup = appJson.decodeFromString<AppBackupData>(jsonString)
        // 备份解析成功后再删除旧媒体，避免选错文件时误删已有手账
        File(context.filesDir, "journals").deleteRecursively()
        val restoredMediaMap = mutableMapOf<String, String>()

        for (journal in backup.journals) {
            val safeJourneyId = File(journal.journeyId).name
            val dir = File(context.filesDir, "journals/$safeJourneyId").apply { mkdirs() }
            for (media in journal.imageFiles) {
                writeMediaFile(dir, media)?.let { path ->
                    restoredMediaMap["$safeJourneyId/${media.fileName}"] = path
                }
            }
            journal.audioFile?.let { media ->
                writeMediaFile(dir, media)?.let { path ->
                    restoredMediaMap["$safeJourneyId/${media.fileName}"] = path
                }
            }
        }
        return saveBackupData(backup, restoredMediaMap)
    }

    private suspend fun saveBackupData(
        backup: AppBackupData,
        restoredMediaMap: Map<String, String>,
    ): Result<ImportSummary> {
        var restoredVisitedCount = 0
        userDatabase.withTransaction {
            // 0. 清空旧数据：导入为还原语义，避免与已有数据合并产生重复记录
            journeyDataAccess.deleteAll()
            visitedStationDataAccess.deleteAll()
            focusTypeDataAccess.deleteAll()
            journalDataAccess.deleteAll()

            // 1. 旅程
            for (record in backup.journeys) {
                journeyDataAccess.insert(
                    JourneyRecordEntity(
                        id = record.id,
                        startStationId = record.startStationId,
                        endStationId = record.endStationId,
                        plannedDurationMin = record.plannedDurationMin,
                        actualDurationMin = record.actualDurationMin,
                        pathJson = record.pathJson,
                        createdAt = record.createdAt,
                        completedAt = record.completedAt,
                        status = record.status,
                        remainingSec = null,
                        focusType = record.focusType,
                        seatNumber = record.seatNumber,
                        carriageNumber = record.carriageNumber,
                        delayMinutes = record.delayMinutes,
                        earnedTier = record.earnedTier,
                    ),
                )
            }

            // 2. 打卡车站（优先恢复完整明细，旧版备份回退到 visitedStationIds）
            if (backup.visitedStationRecords.isNotEmpty()) {
                visitedStationDataAccess.insertAll(
                    backup.visitedStationRecords.map { rec ->
                        VisitedStationRecordEntity(
                            stationId = rec.stationId,
                            journeyId = rec.journeyId,
                            visitedAt = if (rec.visitedAt > 0L) rec.visitedAt else System.currentTimeMillis(),
                        )
                    },
                )
                restoredVisitedCount = backup.visitedStationRecords.map { it.stationId }.distinct().size
            } else {
                for (stationId in backup.visitedStationIds) {
                    visitedStationDataAccess.insert(
                        VisitedStationRecordEntity(
                            stationId = stationId,
                            journeyId = "",
                        ),
                    )
                }
                restoredVisitedCount = backup.visitedStationIds.distinct().size
            }

            // 3. 专注模式（完整恢复全部场景策略字段）
            for (focusType in backup.focusTypes) {
                focusTypeDataAccess.insert(
                    FocusTypeEntity(
                        id = focusType.id,
                        displayName = focusType.displayName,
                        iconName = focusType.iconName,
                        colorHex = focusType.colorHex,
                        containerColorHex = focusType.containerColorHex,
                        isRemovable = focusType.isRemovable,
                        order = focusType.order,
                        allowNotifications = focusType.allowNotifications,
                        allowedNotificationCategories = focusType.allowedNotificationCategories,
                        muteNotificationPreview = focusType.muteNotificationPreview,
                        dndMode = focusType.dndMode,
                        callFilter = focusType.callFilter,
                        allowRepeatedCalls = focusType.allowRepeatedCalls,
                        autoReplySms = focusType.autoReplySms,
                        keepScreenOn = focusType.keepScreenOn,
                        allowedAppPackages = focusType.allowedAppPackages,
                    ),
                )
            }

            // 4. 手账记录
            for (journal in backup.journals) {
                val jId = File(journal.journeyId).name
                val targetDir = File(context.filesDir, "journals/$jId").apply { mkdirs() }

                val originalPaths = try {
                    appJson.decodeFromString<List<String>>(journal.imagePathsJson)
                } catch (_: Exception) {
                    emptyList()
                }

                val finalImagePaths = originalPaths.map { orig ->
                    val fName = File(orig).name
                    restoredMediaMap["$jId/$fName"] ?: File(targetDir, fName).absolutePath
                }

                val finalAudioPath = journal.audioPath?.let { orig ->
                    val fName = File(orig).name
                    restoredMediaMap["$jId/$fName"] ?: File(targetDir, fName).absolutePath
                }

                journalDataAccess.insert(
                    JourneyJournalEntity(
                        id = journal.id,
                        journeyId = journal.journeyId,
                        stationId = journal.stationId,
                        stationName = journal.stationName,
                        content = journal.content,
                        imagePathsJson = appJson.encodeToString(finalImagePaths),
                        audioPath = finalAudioPath,
                        audioDurationSec = journal.audioDurationSec,
                        createdAt = journal.createdAt,
                        updatedAt = journal.updatedAt,
                    ),
                )
            }
        }

        // 5. 统计信息（常客里程、等级与活跃时间戳）
        backup.statistics?.let { stats ->
            preferencesRepository.restoreStatistics(
                lifetimeMin = stats.lifetimeFocusMin,
                tierName = stats.membershipTier,
                streakDays = stats.focusStreak,
                lastFocusTimestamp = stats.lastFocusTimestamp,
            )
        }

        // 6. 合并各专注模式附带的“暂停应用”配置 + 应用偏好设置（含城市图鉴知识、主题、声音、目标等）
        val mergedPausedApps = linkedMapOf<String, MutableSet<String>>()
        backup.preferences?.pausedAppsByScene?.forEach { (sceneId, pkgs) ->
            if (pkgs.isNotEmpty()) {
                mergedPausedApps.getOrPut(sceneId) { linkedSetOf() }.addAll(pkgs)
            }
        }
        for (ft in backup.focusTypes) {
            if (ft.pausedAppPackages.isNotEmpty()) {
                mergedPausedApps.getOrPut(ft.id) { linkedSetOf() }.addAll(ft.pausedAppPackages)
            }
        }

        val backupPrefs = backup.preferences
        if (backupPrefs != null) {
            preferencesRepository.restoreBackupPreferences(
                backupPrefs = backupPrefs,
                pausedAppsOverride = mergedPausedApps.mapValues { (_, pkgs) -> pkgs.toSet() },
            )
        } else {
            preferencesRepository.clearPausedApps()
            for ((sceneId, pkgs) in mergedPausedApps) {
                preferencesRepository.setPausedApps(sceneId, pkgs)
            }
        }

        // 7. 主页位置：若备份偏好中未包含 lastLocation（如旧版备份），则回退至最近一次旅程的终点
        if (backupPrefs?.lastLocation == null) {
            try {
                val lastJourney = backup.journeys.maxByOrNull { it.completedAt ?: it.createdAt }
                val path = lastJourney?.let {
                    appJson.decodeFromString<com.hsr.railfocus.domain.model.PathResult>(it.pathJson)
                }
                path?.path?.lastOrNull()?.let { endStation ->
                    preferencesRepository.saveLastLocation(
                        com.hsr.railfocus.data.preferences.SavedLocation(
                            latitude = endStation.lat,
                            longitude = endStation.lng,
                            stationId = endStation.id,
                            stationName = endStation.name,
                            city = endStation.city,
                        ),
                    )
                }
            } catch (_: Exception) {}
        }

        return Result.success(
            ImportSummary(
                journeys = backup.journeys.size,
                visitedStations = restoredVisitedCount,
                focusTypes = backup.focusTypes.size,
                journals = backup.journals.size,
            ),
        )
    }

    private fun writeMediaFile(dir: File, media: BackupMediaFile): String? {
        return try {
            val bytes = Base64.decode(media.base64, Base64.DEFAULT)
            if (bytes.isEmpty()) return null
            val safeName = File(media.fileName).name
            val target = File(dir, safeName)
            target.writeBytes(bytes)
            target.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}
