package com.hsr.railfocus.domain.model

import kotlinx.serialization.Serializable

/**
 * 应用全量数据备份结构
 *
 * v3 起完整涵盖：
 * - 全部旅程记录与打卡车站明细
 * - 全部专注模式（含通知/勿扰/来电/常亮/放行应用/暂停应用策略）
 * - 全部旅行手账与图片/语音媒体
 * - 常客统计、已解锁城市图鉴知识、每日目标、主题/声音/信息密度/定位等偏好设置
 *
 * 新增字段均提供默认值，向下兼容旧版 v1 / v2 JSON 与 ZIP 备份。
 */
@Serializable
data class AppBackupData(
    val exportVersion: Int = 3,
    val exportedAt: Long = System.currentTimeMillis(),
    val appVersion: String = "3.3",
    val journeys: List<BackupJourneyRecord> = emptyList(),
    val visitedStationIds: List<String> = emptyList(),
    val visitedStationRecords: List<BackupVisitedStationRecord> = emptyList(),
    val focusTypes: List<BackupFocusType> = emptyList(),
    val journals: List<BackupJournal> = emptyList(),
    val statistics: BackupStatistics? = null,
    val preferences: BackupPreferences? = null,
)

@Serializable
data class BackupJourneyRecord(
    val id: String,
    val startStationId: String,
    val endStationId: String,
    val plannedDurationMin: Int,
    val actualDurationMin: Int,
    val pathJson: String,
    val createdAt: Long,
    val completedAt: Long? = null,
    val status: String = "COMPLETED",
    val focusType: String? = null,
    val seatNumber: String? = null,
    val carriageNumber: String? = null,
    val delayMinutes: Int = 0,
    val earnedTier: String? = null,
)

@Serializable
data class BackupVisitedStationRecord(
    val stationId: String,
    val journeyId: String = "",
    val visitedAt: Long = 0L,
)

@Serializable
data class BackupFocusType(
    val id: String,
    val displayName: String,
    val iconName: String,
    val colorHex: Int,
    val containerColorHex: Int,
    val isRemovable: Boolean,
    val order: Int = 0,
    val allowNotifications: Boolean = true,
    val allowedNotificationCategories: String = "IM,WORK,SYSTEM",
    val muteNotificationPreview: Boolean = false,
    val dndMode: String = "PRIORITY",
    val callFilter: String = "STARRED",
    val allowRepeatedCalls: Boolean = true,
    val autoReplySms: Boolean = false,
    val keepScreenOn: Boolean = true,
    val allowedAppPackages: String = "",
    /** 该专注模式下勾选的“暂停应用”包名列表 */
    val pausedAppPackages: List<String> = emptyList(),
)

@Serializable
data class BackupJournal(
    val id: String,
    val journeyId: String,
    val stationId: String,
    val stationName: String,
    val content: String,
    val imagePathsJson: String = "[]",
    val audioPath: String? = null,
    val audioDurationSec: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
    /** 图片二进制内容（base64），保证卸载重装后可完整恢复 */
    val imageFiles: List<BackupMediaFile> = emptyList(),
    /** 语音二进制内容（base64） */
    val audioFile: BackupMediaFile? = null,
)

@Serializable
data class BackupMediaFile(
    val fileName: String,
    val base64: String,
)

@Serializable
data class BackupStatistics(
    val lifetimeFocusMin: Int = 0,
    val focusStreak: Int = 0,
    val membershipTier: String = "SILVER",
    val lastFocusTimestamp: Long = 0L,
)

@Serializable
data class BackupSavedLocation(
    val latitude: Double,
    val longitude: Double,
    val stationId: String,
    val stationName: String = "",
    val city: String = "",
)

@Serializable
data class BackupPreferences(
    val themeMode: String = "auto",
    val preferredLocationProvider: String = "auto",
    val dailyGoalMin: Int = 45,
    val todayFocusMin: Int = 0,
    val todayFocusDate: String? = null,
    val ambientSoundEnabled: Boolean = true,
    val ambientSoundVolume: Int = 30,
    val stationAnnouncementEnabled: Boolean = true,
    val keepScreenOnEnabled: Boolean = true,
    val focusDensity: String = "standard",
    val unlockedCityFacts: List<String> = emptyList(),
    val pausedAppsByScene: Map<String, List<String>> = emptyMap(),
    val lastLocation: BackupSavedLocation? = null,
    /** 4.0 同车同步开关（3.3 保持 null，向下兼容） */
    val passengerSyncEnabled: Boolean? = null,
)
