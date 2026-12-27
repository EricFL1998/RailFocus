package com.hsr.railfocus.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import dagger.hilt.android.qualifiers.ApplicationContext
import com.hsr.railfocus.data.local.CloudFactRecord
import com.hsr.railfocus.domain.model.BackupPreferences
import com.hsr.railfocus.domain.model.BackupSavedLocation
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.domain.model.factCityKey
import com.hsr.railfocus.domain.model.stationFactUnlockKeys
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

// 固定为逐页记录上线前的文案版本，不能从当前欢迎页列表推导，否则跨版本升级会漏掉新内容。
internal fun legacyWelcomeFlags(onboardingCompleted: Boolean, companionsSeen: Boolean): Set<String> = buildSet {
    if (onboardingCompleted) {
        add("welcome.e5b7acd6")
        add("location.edea1ca2")
        add("journey.93730941")
        add("focus_guard.f4ce78f1")
        add("journal.36a97f3c")
    }
    if (companionsSeen) add("companions.789be7b3")
}

/** 在旧版正文被替换之前，用旧缓存补上已解锁条目的稳定键。 */
internal fun Set<String>.withCloudFactKeys(records: Collection<CloudFactRecord>): Set<String> {
    if (isEmpty() || records.isEmpty()) return this
    val byContent = records.asSequence()
        .filter { it.factKey.isNotBlank() && it.content.isNotBlank() }
        .groupBy { it.content.trim() }
    val result = toMutableSet()
    for (entry in this) {
        val separator = entry.indexOf('|')
        if (separator <= 0 || entry.startsWith("factKey:")) continue
        val city = entry.substring(0, separator)
        val content = entry.substring(separator + 1).trim()
        val matches = byContent[content] ?: continue
        val key = factCityKey(city)
        val record = matches.filter { factCityKey(it.city) == key }.maxByOrNull { it.revision }
            ?: matches.filter { it.city.isBlank() }.maxByOrNull { it.revision }
            ?: continue
        result.addAll(stationFactUnlockKeys(city, content, record.factKey))
    }
    return result
}

/**
 * 用户偏好存储
 *
 * 使用 DataStore 持久化：
 * - 上次旅行终点的经纬度和车站信息
 * - 是否首次使用标记
 * - 上次选择的城市
 */
@Singleton
class UserPreferencesRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private object Keys {
        val LAST_LATITUDE = doublePreferencesKey("last_latitude")
        val LAST_LONGITUDE = doublePreferencesKey("last_longitude")
        val LAST_STATION_ID = stringPreferencesKey("last_station_id")
        val LAST_STATION_NAME = stringPreferencesKey("last_station_name")
        val LAST_CITY = stringPreferencesKey("last_city")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PREFERRED_LOCATION_PROVIDER = stringPreferencesKey("preferred_location_provider")
        val DAILY_GOAL_MIN = intPreferencesKey("daily_goal_min")
        val TODAY_FOCUS_MIN = intPreferencesKey("today_focus_min")
        val TODAY_DATE = stringPreferencesKey("today_focus_date")
        val AMBIENT_SOUND_ENABLED = booleanPreferencesKey("ambient_sound_enabled")
        val AMBIENT_SOUND_VOLUME = intPreferencesKey("ambient_sound_volume")
        val STATION_ANNOUNCEMENT_ENABLED = booleanPreferencesKey("station_announcement_enabled")
        val KEEP_SCREEN_ON_ENABLED = booleanPreferencesKey("keep_screen_on_enabled")
        val MEMBERSHIP_TIER = stringPreferencesKey("membership_tier")
        val TOTAL_LIFETIME_FOCUS_MIN = intPreferencesKey("total_lifetime_focus_min")
        val LAST_FOCUS_TIMESTAMP = longPreferencesKey("last_focus_timestamp")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val COMPANIONS_INTRO_SEEN = booleanPreferencesKey("companions_intro_seen")
        val SEEN_WELCOME_PAGES = stringSetPreferencesKey("seen_welcome_pages")
        val AUTH_PRICING_NOTICE_SHOWN = booleanPreferencesKey("auth_pricing_notice_shown")
        val UNLOCKED_CITY_FACTS = stringSetPreferencesKey("unlocked_city_facts")
        val FOCUS_DENSITY = stringPreferencesKey("focus_density")
        val PASSENGER_SYNC_ENABLED = booleanPreferencesKey("passenger_sync_enabled")
        const val PAUSED_APPS_PREFIX = "paused_apps."
    }

    // 包名只对当前设备有意义，单独保存在本机，不随旅程导出。
    val pausedAppsByScene: Flow<Map<String, Set<String>>> = context.dataStore.data.map { prefs ->
        buildMap {
            for (key in prefs.asMap().keys) {
                if (!key.name.startsWith(Keys.PAUSED_APPS_PREFIX)) continue
                val packages = prefs[stringSetPreferencesKey(key.name)].orEmpty()
                put(key.name.removePrefix(Keys.PAUSED_APPS_PREFIX), packages)
            }
        }
    }.distinctUntilChanged()

    suspend fun setPausedApps(sceneId: String, packages: Set<String>) {
        val key = stringSetPreferencesKey(Keys.PAUSED_APPS_PREFIX + sceneId)
        context.dataStore.edit { prefs ->
            if (packages.isEmpty()) prefs.remove(key) else prefs[key] = packages
        }
    }

    suspend fun clearPausedApps() {
        context.dataStore.edit { prefs ->
            for (key in prefs.asMap().keys.filter { it.name.startsWith(Keys.PAUSED_APPS_PREFIX) }) {
                prefs.remove(key)
            }
        }
    }

    /**
     * 是否已完成新版功能引导
     */
    val onboardingCompleted: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[Keys.ONBOARDING_COMPLETED] ?: false
    }.distinctUntilChanged()

    private fun Preferences.seenWelcomePages(): Set<String> =
        this[Keys.SEEN_WELCOME_PAGES] ?: legacyWelcomeFlags(
            onboardingCompleted = this[Keys.ONBOARDING_COMPLETED] == true,
            companionsSeen = this[Keys.COMPANIONS_INTRO_SEEN] == true,
        )

    suspend fun setOnboardingCompleted() {
        context.dataStore.edit { preferences ->
            // 先固定逐页记录，完成引导或补权限本身不代表看过任何一页。
            preferences[Keys.SEEN_WELCOME_PAGES] = preferences.seenWelcomePages()
            preferences[Keys.ONBOARDING_COMPLETED] = true
        }
    }

    /** 只记在本机，不随账号、旅程备份迁移。 */
    suspend fun markWelcomePageSeen(flag: String) {
        context.dataStore.edit { preferences ->
            preferences[Keys.SEEN_WELCOME_PAGES] = preferences.seenWelcomePages() + flag
        }
    }

    /** 登录与注册共用本机首次进入标记，不随账号、旅程备份迁移。 */
    suspend fun consumeAuthPricingNotice(): Boolean {
        var firstVisit = false
        context.dataStore.edit { preferences ->
            if (preferences[Keys.AUTH_PRICING_NOTICE_SHOWN] != true) {
                preferences[Keys.AUTH_PRICING_NOTICE_SHOWN] = true
                firstVisit = true
            }
        }
        return firstVisit
    }

    /**
     * 已解锁的城市知识：完成旅程时展示的知识会记录为已解锁。
     * 保留「城市|内容」并为云端条目附加城市限定的稳定键，二者随同一份备份恢复。
     */
    val unlockedCityFacts: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        preferences[Keys.UNLOCKED_CITY_FACTS] ?: emptySet()
    }.distinctUntilChanged()

    /** 将某城市的一条知识标记为已解锁 */
    suspend fun unlockCityFact(city: String, content: String, factKey: String = "") {
        val keys = stationFactUnlockKeys(city, content, factKey)
        if (keys.isEmpty()) return
        context.dataStore.edit { preferences ->
            val current = preferences[Keys.UNLOCKED_CITY_FACTS] ?: emptySet()
            preferences[Keys.UNLOCKED_CITY_FACTS] = current + keys
        }
    }

    suspend fun backfillUnlockedFactKeys(records: Collection<CloudFactRecord>) {
        if (records.isEmpty()) return
        context.dataStore.edit { preferences ->
            val current = preferences[Keys.UNLOCKED_CITY_FACTS] ?: return@edit
            val updated = current.withCloudFactKeys(records)
            if (updated != current) preferences[Keys.UNLOCKED_CITY_FACTS] = updated
        }
    }

    /**
     * 从备份恢复累计统计（总里程、会员等级、上次活跃时间）
     */
    suspend fun restoreStatistics(
        lifetimeMin: Int,
        tierName: String,
        streakDays: Int = 0,
        lastFocusTimestamp: Long = 0L,
    ) {
        context.dataStore.edit { preferences ->
            preferences[Keys.TOTAL_LIFETIME_FOCUS_MIN] = lifetimeMin.coerceAtLeast(0)
            preferences[Keys.LAST_FOCUS_TIMESTAMP] =
                if (lastFocusTimestamp > 0L) lastFocusTimestamp else System.currentTimeMillis()
            val tier = try {
                MembershipTier.valueOf(tierName)
            } catch (_: Exception) {
                null
            }
            if (tier != null) {
                preferences[Keys.MEMBERSHIP_TIER] = tier.name
            }
        }
    }

    /**
     * 读取用于数据备份的全部用户偏好与常客统计快照
     */
    suspend fun readBackupSnapshot(): BackupPreferencesSnapshot {
        val preferences = context.dataStore.data.first()
        val pausedApps = buildMap<String, List<String>> {
            for (key in preferences.asMap().keys) {
                if (!key.name.startsWith(Keys.PAUSED_APPS_PREFIX)) continue
                val sceneId = key.name.removePrefix(Keys.PAUSED_APPS_PREFIX)
                val packages = preferences[stringSetPreferencesKey(key.name)].orEmpty().sorted()
                if (packages.isNotEmpty()) put(sceneId, packages)
            }
        }

        val lat = preferences[Keys.LAST_LATITUDE]
        val lng = preferences[Keys.LAST_LONGITUDE]
        val stationId = preferences[Keys.LAST_STATION_ID]
        val lastLocation = if (lat != null && lng != null && stationId != null) {
            BackupSavedLocation(
                latitude = lat,
                longitude = lng,
                stationId = stationId,
                stationName = preferences[Keys.LAST_STATION_NAME] ?: "",
                city = preferences[Keys.LAST_CITY] ?: "",
            )
        } else {
            null
        }

        val backupPrefs = BackupPreferences(
            themeMode = preferences[Keys.THEME_MODE] ?: "auto",
            preferredLocationProvider = preferences[Keys.PREFERRED_LOCATION_PROVIDER] ?: "auto",
            dailyGoalMin = preferences[Keys.DAILY_GOAL_MIN] ?: DEFAULT_DAILY_GOAL_MIN,
            todayFocusMin = preferences[Keys.TODAY_FOCUS_MIN] ?: 0,
            todayFocusDate = preferences[Keys.TODAY_DATE],
            ambientSoundEnabled = preferences[Keys.AMBIENT_SOUND_ENABLED] ?: true,
            ambientSoundVolume = preferences[Keys.AMBIENT_SOUND_VOLUME] ?: 30,
            stationAnnouncementEnabled = preferences[Keys.STATION_ANNOUNCEMENT_ENABLED] ?: true,
            keepScreenOnEnabled = preferences[Keys.KEEP_SCREEN_ON_ENABLED] ?: true,
            focusDensity = preferences[Keys.FOCUS_DENSITY] ?: "standard",
            unlockedCityFacts = (preferences[Keys.UNLOCKED_CITY_FACTS] ?: emptySet()).sorted(),
            pausedAppsByScene = pausedApps,
            lastLocation = lastLocation,
            passengerSyncEnabled = preferences[Keys.PASSENGER_SYNC_ENABLED] ?: true,
        )

        return BackupPreferencesSnapshot(
            preferences = backupPrefs,
            lifetimeFocusMin = preferences[Keys.TOTAL_LIFETIME_FOCUS_MIN] ?: 0,
            membershipTier = preferences[Keys.MEMBERSHIP_TIER] ?: MembershipTier.CLASSIC.name,
            lastFocusTimestamp = preferences[Keys.LAST_FOCUS_TIMESTAMP] ?: 0L,
        )
    }

    /**
     * 从备份一次性原子恢复全部用户偏好设置、城市图鉴知识与分场景暂停应用名单
     */
    suspend fun restoreBackupPreferences(
        backupPrefs: BackupPreferences,
        pausedAppsOverride: Map<String, Set<String>>? = null,
    ) {
        context.dataStore.edit { preferences ->
            preferences[Keys.THEME_MODE] = backupPrefs.themeMode
            preferences[Keys.PREFERRED_LOCATION_PROVIDER] = backupPrefs.preferredLocationProvider
            preferences[Keys.DAILY_GOAL_MIN] = backupPrefs.dailyGoalMin.coerceAtLeast(1)
            if (!backupPrefs.todayFocusDate.isNullOrBlank()) {
                preferences[Keys.TODAY_DATE] = backupPrefs.todayFocusDate
                preferences[Keys.TODAY_FOCUS_MIN] = backupPrefs.todayFocusMin.coerceAtLeast(0)
            } else {
                preferences.remove(Keys.TODAY_DATE)
                preferences.remove(Keys.TODAY_FOCUS_MIN)
            }
            preferences[Keys.AMBIENT_SOUND_ENABLED] = backupPrefs.ambientSoundEnabled
            preferences[Keys.AMBIENT_SOUND_VOLUME] = backupPrefs.ambientSoundVolume.coerceIn(0, 100)
            preferences[Keys.STATION_ANNOUNCEMENT_ENABLED] = backupPrefs.stationAnnouncementEnabled
            preferences[Keys.KEEP_SCREEN_ON_ENABLED] = backupPrefs.keepScreenOnEnabled
            preferences[Keys.FOCUS_DENSITY] = backupPrefs.focusDensity
            preferences[Keys.UNLOCKED_CITY_FACTS] = backupPrefs.unlockedCityFacts
                .filter { it.isNotBlank() }
                .toSet()

            // 先清理旧的分场景暂停应用键，再写入备份中的配置
            for (key in preferences.asMap().keys.filter { it.name.startsWith(Keys.PAUSED_APPS_PREFIX) }) {
                preferences.remove(key)
            }
            val effectivePausedApps = pausedAppsOverride
                ?: backupPrefs.pausedAppsByScene.mapValues { (_, pkgs) -> pkgs.toSet() }
            for ((sceneId, pkgs) in effectivePausedApps) {
                val cleaned = pkgs.filter { it.isNotBlank() }.toSet()
                if (cleaned.isNotEmpty()) {
                    preferences[stringSetPreferencesKey(Keys.PAUSED_APPS_PREFIX + sceneId)] = cleaned
                }
            }

            backupPrefs.lastLocation?.let { loc ->
                preferences[Keys.LAST_LATITUDE] = loc.latitude
                preferences[Keys.LAST_LONGITUDE] = loc.longitude
                preferences[Keys.LAST_STATION_ID] = loc.stationId
                preferences[Keys.LAST_STATION_NAME] = loc.stationName
                preferences[Keys.LAST_CITY] = loc.city
            }
            backupPrefs.passengerSyncEnabled?.let { enabled ->
                preferences[Keys.PASSENGER_SYNC_ENABLED] = enabled
            }
        }
    }

    /**
     * 专注旅程进行时是否保持屏幕常亮
     */
    val keepScreenOnEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[Keys.KEEP_SCREEN_ON_ENABLED] ?: true
    }.distinctUntilChanged()

    /**
     * 设置专注常亮开关
     */
    suspend fun setKeepScreenOnEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[Keys.KEEP_SCREEN_ON_ENABLED] = enabled
        }
    }

    /**
     * 列车进出站时是否播放站台播报
     */
    val stationAnnouncementEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[Keys.STATION_ANNOUNCEMENT_ENABLED] ?: true
    }.distinctUntilChanged()

    /**
     * 设置站台播报开关
     */
    suspend fun setStationAnnouncementEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[Keys.STATION_ANNOUNCEMENT_ENABLED] = enabled
        }
    }

    /**
     * 专注时是否播放车厢环境音（白噪音）
     */
    val ambientSoundEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[Keys.AMBIENT_SOUND_ENABLED] ?: true
    }.distinctUntilChanged()

    /**
     * 设置专注环境音开关
     */
    suspend fun setAmbientSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[Keys.AMBIENT_SOUND_ENABLED] = enabled
        }
    }

    /**
     * 白噪音环境音量 (0..100)
     */
    val ambientSoundVolume: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[Keys.AMBIENT_SOUND_VOLUME] ?: 30
    }.distinctUntilChanged()

    /**
     * 设置白噪音环境音量
     */
    suspend fun setAmbientSoundVolume(volume: Int) {
        val clamped = volume.coerceIn(0, 100)
        context.dataStore.edit { preferences ->
            preferences[Keys.AMBIENT_SOUND_VOLUME] = clamped
        }
    }

    /**
     * 检查并持久化超期降级状态
     */
    suspend fun checkAndPersistDowngrade() {
        context.dataStore.edit { preferences ->
            val lastTimestamp = preferences[Keys.LAST_FOCUS_TIMESTAMP] ?: 0L
            val rawTierName = preferences[Keys.MEMBERSHIP_TIER] ?: MembershipTier.CLASSIC.name
            val currentTier = try {
                MembershipTier.valueOf(rawTierName)
            } catch (_: Exception) {
                MembershipTier.CLASSIC
            }
            if (currentTier != MembershipTier.CLASSIC && lastTimestamp > 0L) {
                val elapsedDays = ((System.currentTimeMillis() - lastTimestamp) / (1000L * 3600 * 24)).toInt()
                if (elapsedDays > currentTier.validityDays) {
                    preferences[Keys.MEMBERSHIP_TIER] = currentTier.prevTier.name
                }
            }
        }
    }

    /**
     * 铁道常客俱乐部会员状态（支持航司级定级里程与掉级机制）
     */
    val frequentFlyerState: Flow<FrequentFlyerState> = context.dataStore.data.map { preferences ->
        val totalMinutes = preferences[Keys.TOTAL_LIFETIME_FOCUS_MIN] ?: 0
        val lastTimestamp = preferences[Keys.LAST_FOCUS_TIMESTAMP] ?: 0L
        val rawTierName = preferences[Keys.MEMBERSHIP_TIER] ?: MembershipTier.CLASSIC.name
        val currentTier = try {
            MembershipTier.valueOf(rawTierName)
        } catch (_: Exception) {
            MembershipTier.CLASSIC
        }

        // 计算掉级状态：如果距离上次出行超过保级天数，逐级衰减
        val now = System.currentTimeMillis()
        var evaluatedTier = currentTier
        var daysUntilDowngrade = Int.MAX_VALUE
        var isWarning = false

        if (currentTier != MembershipTier.CLASSIC && lastTimestamp > 0L) {
            val elapsedDays = ((now - lastTimestamp) / (1000L * 3600 * 24)).toInt()
            val validity = currentTier.validityDays
            val remainingDays = validity - elapsedDays

            if (remainingDays <= 0) {
                // 超期降级
                evaluatedTier = currentTier.prevTier
                daysUntilDowngrade = evaluatedTier.validityDays
            } else {
                daysUntilDowngrade = remainingDays
                if (remainingDays <= 7) {
                    isWarning = true
                }
            }
        }

        FrequentFlyerState(
            tier = evaluatedTier,
            totalFocusMinutes = totalMinutes,
            daysUntilDowngrade = daysUntilDowngrade,
            isDowngradeWarning = isWarning,
        )
    }.distinctUntilChanged()

    /**
     * 每日专注目标状态。
     * 跨天时当日的累计分钟会自动归零显示。
     */
    val dailyGoalState: Flow<DailyGoalState> = context.dataStore.data.map { preferences ->
        val today = LocalDate.now().toString()
        val todayMin = if (preferences[Keys.TODAY_DATE] == today) {
            preferences[Keys.TODAY_FOCUS_MIN] ?: 0
        } else {
            0
        }
        DailyGoalState(
            goalMin = preferences[Keys.DAILY_GOAL_MIN] ?: DEFAULT_DAILY_GOAL_MIN,
            todayFocusMin = todayMin,
        )
    }.distinctUntilChanged()

    /**
     * 设置每日专注目标（分钟）
     */
    suspend fun setDailyGoal(minutes: Int) {
        context.dataStore.edit { preferences ->
            preferences[Keys.DAILY_GOAL_MIN] = minutes
        }
    }

    /**
     * 记录一次已完成的专注时长（分钟）。
     */
    suspend fun recordFocusMinutes(minutes: Int) {
        if (minutes <= 0) return
        val today = LocalDate.now()
        val todayStr = today.toString()
        context.dataStore.edit { preferences ->
            val storedDate = preferences[Keys.TODAY_DATE]
            val base = if (storedDate == todayStr) preferences[Keys.TODAY_FOCUS_MIN] ?: 0 else 0
            val newTotal = base + minutes
            preferences[Keys.TODAY_FOCUS_MIN] = newTotal
            preferences[Keys.TODAY_DATE] = todayStr

            // 累计常客里程与保级刷新
            val currentLifetime = preferences[Keys.TOTAL_LIFETIME_FOCUS_MIN] ?: 0
            val newLifetime = currentLifetime + minutes
            preferences[Keys.TOTAL_LIFETIME_FOCUS_MIN] = newLifetime

            val lastTimestamp = preferences[Keys.LAST_FOCUS_TIMESTAMP] ?: 0L
            preferences[Keys.LAST_FOCUS_TIMESTAMP] = System.currentTimeMillis()

            // 根据超期情况计算当前有效等级基准
            val rawTierName = preferences[Keys.MEMBERSHIP_TIER] ?: MembershipTier.CLASSIC.name
            val storedTier = try {
                MembershipTier.valueOf(rawTierName)
            } catch (_: Exception) {
                MembershipTier.CLASSIC
            }
            val activeTier = if (storedTier != MembershipTier.CLASSIC && lastTimestamp > 0L) {
                val elapsedDays = ((System.currentTimeMillis() - lastTimestamp) / (1000L * 3600 * 24)).toInt()
                if (elapsedDays > storedTier.validityDays) storedTier.prevTier else storedTier
            } else {
                storedTier
            }

            // 根据累计有效里程判定是否晋升更高等级
            val possibleTiers = MembershipTier.entries.filter { newLifetime >= it.requiredMinutes }
            val highestEligible = possibleTiers.maxByOrNull { it.requiredMinutes } ?: MembershipTier.CLASSIC
            val finalTier = if (highestEligible.ordinal > activeTier.ordinal) highestEligible else activeTier
            preferences[Keys.MEMBERSHIP_TIER] = finalTier.name
        }
    }

    /**
     * 上次保存的位置信息
     */
    val lastLocation: Flow<SavedLocation?> = context.dataStore.data.map { preferences ->
        val lat = preferences[Keys.LAST_LATITUDE]
        val lng = preferences[Keys.LAST_LONGITUDE]
        val stationId = preferences[Keys.LAST_STATION_ID]
        val stationName = preferences[Keys.LAST_STATION_NAME]
        val city = preferences[Keys.LAST_CITY]

        if (((lat != null) && (lng != null) && (stationId != null))) {
            SavedLocation(
                latitude = lat,
                longitude = lng,
                stationId = stationId,
                stationName = stationName ?: "",
                city = city ?: "",
            )
        } else {
            null
        }
    }.distinctUntilChanged()

    /**
     * 保存当前位置
     */
    suspend fun saveLastLocation(location: SavedLocation) {
        context.dataStore.edit { preferences ->
            preferences[Keys.LAST_LATITUDE] = location.latitude
            preferences[Keys.LAST_LONGITUDE] = location.longitude
            preferences[Keys.LAST_STATION_ID] = location.stationId
            preferences[Keys.LAST_STATION_NAME] = location.stationName
            preferences[Keys.LAST_CITY] = location.city
        }
    }

    /**
     * 清除保存的位置信息（恢复为首次使用状态）
     */
    suspend fun clearLastLocation() {
        context.dataStore.edit { preferences ->
            preferences.remove(Keys.LAST_LATITUDE)
            preferences.remove(Keys.LAST_LONGITUDE)
            preferences.remove(Keys.LAST_STATION_ID)
            preferences.remove(Keys.LAST_STATION_NAME)
            preferences.remove(Keys.LAST_CITY)
        }
    }

    /**
     * 一次性读取冷启动所需的全部偏好快照，避免启动期多次串行订阅 DataStore。
     */
    suspend fun readStartupSnapshot(): StartupPreferencesSnapshot {
        val preferences = context.dataStore.data.first()
        val lat = preferences[Keys.LAST_LATITUDE]
        val lng = preferences[Keys.LAST_LONGITUDE]
        val stationId = preferences[Keys.LAST_STATION_ID]
        val lastLocation = if (lat != null && lng != null && stationId != null) {
            SavedLocation(
                latitude = lat,
                longitude = lng,
                stationId = stationId,
                stationName = preferences[Keys.LAST_STATION_NAME] ?: "",
                city = preferences[Keys.LAST_CITY] ?: "",
            )
        } else {
            null
        }
        return StartupPreferencesSnapshot(
            themeMode = preferences[Keys.THEME_MODE] ?: "auto",
            onboardingCompleted = preferences[Keys.ONBOARDING_COMPLETED] ?: false,
            lastLocation = lastLocation,
            seenWelcomePages = preferences.seenWelcomePages(),
        )
    }

    /**
     * 当前主题模式
     */
    val themeMode: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[Keys.THEME_MODE] ?: "auto"
    }.distinctUntilChanged()

    /**
     * 设置主题模式
     */
    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[Keys.THEME_MODE] = mode
        }
    }

    /**
     * 偏好的定位提供商 ("gms", "native", "auto")
     */
    val preferredLocationProvider: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[Keys.PREFERRED_LOCATION_PROVIDER] ?: "auto"
    }.distinctUntilChanged()

    /**
     * 设置偏好的定位提供商
     */
    suspend fun setPreferredLocationProvider(provider: String) {
        context.dataStore.edit { preferences ->
            preferences[Keys.PREFERRED_LOCATION_PROVIDER] = provider
        }
    }

    /** 专注页信息密度："pure" / "standard" / "full" */
    val focusDensity: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[Keys.FOCUS_DENSITY] ?: "standard"
    }.distinctUntilChanged()

    suspend fun setFocusDensity(density: String) {
        context.dataStore.edit { preferences ->
            preferences[Keys.FOCUS_DENSITY] = density
        }
    }

    /** 同车乘客异步同步开关（默认开启，仅登录后生效） */
    val passengerSyncEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[Keys.PASSENGER_SYNC_ENABLED] ?: true
    }.distinctUntilChanged()

    suspend fun setPassengerSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[Keys.PASSENGER_SYNC_ENABLED] = enabled
        }
    }
}

/** 每日专注目标默认 45 分钟 */
const val DEFAULT_DAILY_GOAL_MIN = 45

/**
 * 每日专注目标状态
 */
data class DailyGoalState(
    val goalMin: Int,
    val todayFocusMin: Int,
)

/**
 * 保存的位置信息
 */
data class SavedLocation(
    val latitude: Double,
    val longitude: Double,
    val stationId: String,
    val stationName: String,
    val city: String,
)

/**
 * 冷启动一次读取的偏好快照
 */
data class StartupPreferencesSnapshot(
    val themeMode: String,
    val onboardingCompleted: Boolean,
    val lastLocation: SavedLocation?,
    val seenWelcomePages: Set<String> = emptySet(),
)

/**
 * 供数据导出一次性读取的偏好与常客统计快照
 */
data class BackupPreferencesSnapshot(
    val preferences: BackupPreferences,
    val lifetimeFocusMin: Int,
    val membershipTier: String,
    val lastFocusTimestamp: Long,
)
