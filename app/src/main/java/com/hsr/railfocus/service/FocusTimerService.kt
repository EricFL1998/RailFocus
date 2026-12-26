package com.hsr.railfocus.service

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.media.MediaPlayer
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon

import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.PowerManager
import com.hsr.railfocus.MainActivity
import com.hsr.railfocus.R
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.repository.FocusTypeRepository
import com.hsr.railfocus.domain.repository.PermissionRepository
import com.hsr.railfocus.domain.model.journey.JourneyProgress
import com.hsr.railfocus.ui.widget.RailWidgetsUpdater
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.domain.service.JourneyTimerService
import com.hsr.railfocus.domain.usecase.CompleteJourneyUseCase
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.data.repository.PassengerSyncCoordinator
import com.hsr.railfocus.service.wear.WearJourneySync
import com.hsr.railfocus.wearsync.Action
import androidx.annotation.RequiresApi
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 专注计时前台服务
 */
@AndroidEntryPoint
class FocusTimerService : Service() {

    companion object {
        internal const val LEGACY_CHANNEL_ID = "focus_timer"
        const val CHANNEL_ID = "focus_timer_ongoing"
        const val CHANNEL_ID_COMPLETED = "focus_timer_completed"
        const val NOTIFICATION_ID = 1001
        const val NOTIFICATION_ID_COMPLETED = 1002

        const val ACTION_START = "com.railfocus.focus.ACTION_START_FOCUS"
        const val ACTION_PAUSE = "com.railfocus.focus.ACTION_PAUSE_FOCUS"
        const val ACTION_RESUME = "com.railfocus.focus.ACTION_RESUME_FOCUS"
        const val ACTION_STOP = "com.railfocus.focus.ACTION_STOP_FOCUS"

        /** 应用是否在前台；前台完成旅程时不再弹"已到达"通知，由完成卡片直接呈现 */
        @Volatile
        var isAppInForeground = false

        const val EXTRA_DESTINATION_JSON = "destination_json"
        private const val EXTRA_SCENE_ID = "focus_scene_id"

        private const val AMBIENT_NORMAL_VOLUME = 0.3f
        private const val AMBIENT_DUCK_VOLUME = 0.1f

        internal fun isUserViewingApp(
            inForeground: Boolean,
            isInteractive: Boolean,
            isKeyguardLocked: Boolean,
        ): Boolean = inForeground && isInteractive && !isKeyguardLocked

        /** 应用位于前台且屏幕点亮并已解锁时返回 true；锁屏/熄屏/后台均返回 false */
        fun isUserViewingApp(context: Context): Boolean {
            if (!isAppInForeground) return false
            val power = context.getSystemService(PowerManager::class.java)
            val keyguard = context.getSystemService(KeyguardManager::class.java)
            return isUserViewingApp(
                inForeground = true,
                isInteractive = power?.isInteractive ?: true,
                isKeyguardLocked = keyguard?.isKeyguardLocked ?: false,
            )
        }

        /**
         * 初始化通知渠道并迁移旧的低重要性渠道。
         *
         * 旧渠道 `focus_timer` 使用 `IMPORTANCE_LOW` 且未声明锁屏可见性，Android 缓存渠道设置后无法原地升级，
         * 在 HyperOS/One UI 及隐藏静默锁屏通知的设备上会导致锁屏完全不显示。
         * 进行中渠道升级为 `IMPORTANCE_DEFAULT`（静音无震动）并设为 `VISIBILITY_PUBLIC`，
         * 完成提醒拆分至 `IMPORTANCE_HIGH` 独立渠道确保锁屏与后台可靠提醒。
         */
        fun ensureNotificationChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
                manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            }

            val ongoingChannel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            }

            val completedChannel = NotificationChannel(
                CHANNEL_ID_COMPLETED,
                context.getString(R.string.notif_channel_completed_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_completed_desc)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            manager.createNotificationChannels(listOf(ongoingChannel, completedChannel))
        }

        fun createStartIntent(context: Context, destinationJson: String, sceneId: String? = null): Intent {
            return Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DESTINATION_JSON, destinationJson)
                putExtra(EXTRA_SCENE_ID, sceneId)
            }
        }
    }

    @Inject
    lateinit var timerService: JourneyTimerService

    @Inject
    lateinit var completeJourneyUseCase: CompleteJourneyUseCase

    @Inject
    lateinit var journeyRepository: JourneyRepository

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    @Inject lateinit var focusTypeRepository: FocusTypeRepository
    @Inject lateinit var permissionRepository: PermissionRepository
    @Inject lateinit var wearSync: WearJourneySync
    @Inject lateinit var passengerSync: PassengerSyncCoordinator
    private var pauseAppsJob: Job? = null
    private var sceneId: String? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var observationJobs: List<kotlinx.coroutines.Job> = emptyList()
    private var wakeLock: PowerManager.WakeLock? = null

    private var destinationJson: String? = null
    private var startStationName: String = ""
    private var endStationName: String = ""
    private var isJustGoSession: Boolean = false
    private var liveRoute = LiveRoute()
    // 部分小米系统收起后直接显示通知标题，无法只依靠系统计时器。
    private val useTitleClock = Build.VERSION.SDK_INT >= 36 &&
        (Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) ||
            Build.BRAND.lowercase() in setOf("xiaomi", "redmi", "poco"))
    private val powerManager by lazy { getSystemService(PowerManager::class.java) }
    private var totalSeconds: Int = 0

    // 绝对结束时间戳，由系统 UI 托管倒计时
    private var absoluteEndTimeMillis: Long = 0

    // 到站播报文案，优先于常规线路文本展示
    private var arrivalAnnouncement: String? = null
    private var announcementClearJob: Job? = null

    // 车厢环境音播放器
    private var ambientPlayer: MediaPlayer? = null

    // 站台播报播放器（进出站广播音）
    private var announcementPlayer: MediaPlayer? = null

    private var audioManager: android.media.AudioManager? = null
    private var audioFocusRequest: android.media.AudioFocusRequest? = null
    @Volatile
    private var currentAmbientVolumeFraction: Float = AMBIENT_NORMAL_VOLUME
    private var cachedActiveJourneyId: String? = null
    private var lastNotificationUpdateMs: Long = 0L
    private var lastNotifiedStationId: String? = null
    private var lastNotifiedDwelling: Boolean? = null

    private fun requestAudioFocus(): Boolean {
        abandonAudioFocus()
        if (audioManager == null) {
            audioManager = getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
        }
        val am = audioManager ?: return false
        val playbackAttributes = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val focusRequest = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(playbackAttributes)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { focusChange ->
                when (focusChange) {
                    android.media.AudioManager.AUDIOFOCUS_LOSS -> pauseAmbience()
                    android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pauseAmbience()
                    android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                        ambientPlayer?.setVolume(AMBIENT_DUCK_VOLUME, AMBIENT_DUCK_VOLUME)
                    }
                    android.media.AudioManager.AUDIOFOCUS_GAIN -> {
                        if (announcementPlayer == null) {
                            ambientPlayer?.setVolume(currentAmbientVolumeFraction, currentAmbientVolumeFraction)
                            resumeAmbience()
                        }
                    }
                }
            }
            .build()
        audioFocusRequest = focusRequest
        return am.requestAudioFocus(focusRequest) == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        audioFocusRequest?.let { req ->
            audioManager?.abandonAudioFocusRequest(req)
            audioFocusRequest = null
        }
    }

    // 站台播报开关（由偏好流量持续同步，开关后无需重启旅程即生效）
    @Volatile
    private var stationAnnouncementEnabled = false

    private var preferenceJob: Job? = null

    private var lastWidgetUpdateMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_PAUSE -> handlePause()
            ACTION_RESUME -> handleResume()
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStart(intent: Intent) {
        val json = intent.getStringExtra(EXTRA_DESTINATION_JSON) ?: return
        val selectedScene = intent.getStringExtra(EXTRA_SCENE_ID)
        if (json == destinationJson) {
            if (selectedScene != null && sceneId == null) observePausedApps(selectedScene)
            // 同一个旅程重复启动（如页面与服务各自发起），无需重建通知与观察器
            return
        }
        destinationJson = json

        val destination = DestinationOption.fromJson(json) ?: return
        isJustGoSession = destination.isJustGo
        if (destination.isJustGo) {
            val startStation = destination.pathStations.firstOrNull() ?: destination.station
            totalSeconds = 0
            startStationName = startStation.name
            endStationName = getString(R.string.just_go_unknown_mark)
            liveRoute = LiveRoute(timerService.getCurrentPath())
            val elapsedSec = if (timerService.state.value is JourneyTimerService.TimerState.Idle) {
                0
            } else {
                timerService.getElapsedSeconds()
            }
            absoluteEndTimeMillis = System.currentTimeMillis() - (elapsedSec * 1000L)

            createNotificationChannel()
            val notification = buildNotification(elapsedSec)
            try {
                if (Build.VERSION.SDK_INT >= 34) {
                    startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            } catch (_: Exception) {}

            // Just Go 开放式旅程申请较长上限锁（6 小时），退出或暂停时立即释放
            acquireWakeLock(6 * 3600)

            if (timerService.state.value is JourneyTimerService.TimerState.Idle) {
                timerService.startOpenEnded(startStation, serviceScope)
            } else {
                timerService.bindScope(serviceScope)
            }

            serviceScope.launch {
                if (preferencesRepository.ambientSoundEnabled.first()) {
                    startAmbience()
                }
            }

            observeStationAnnouncementPreference()
            observeTimer()
            observePausedApps(selectedScene)
            return
        }

        val path = com.hsr.railfocus.domain.model.PathResult(
            path = destination.pathStations,
            totalDurationMin = destination.travelTimeMinutes,
            totalDistanceKm = destination.distance,
            edges = destination.pathEdges,
        )
        totalSeconds = destination.travelTimeMinutes * 60

        startStationName = destination.pathStations.firstOrNull()?.name ?: getString(R.string.notif_start_fallback)
        endStationName = destination.station.name
        liveRoute = LiveRoute(path)

        // 初始化结束时间（若计时器已先于服务启动，以剩余秒数为准避免倒计时偏移）
        val initialRemainingSec = if (timerService.state.value is JourneyTimerService.TimerState.Idle) {
            totalSeconds
        } else {
            timerService.getRemainingSeconds().coerceIn(0, totalSeconds)
        }
        absoluteEndTimeMillis = System.currentTimeMillis() + (initialRemainingSec * 1000L)

        createNotificationChannel()

        val notification = buildNotification(initialRemainingSec)
        
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {}

        acquireWakeLock(totalSeconds)

        if (timerService.state.value is JourneyTimerService.TimerState.Idle) {
            timerService.startWithProgress(path, totalSeconds, serviceScope)
        } else {
            timerService.bindScope(serviceScope)
        }
        
        serviceScope.launch {
            if (preferencesRepository.ambientSoundEnabled.first()) {
                startAmbience()
            }
        }

        observeStationAnnouncementPreference()
        observeTimer()
        observePausedApps(selectedScene)
    }

    private fun handlePause() {
        timerService.pause()
        pauseAmbience()
        releaseWakeLock()
        flushCheckpointAndWidget(timerService.getRemainingSeconds())
        updateNotification(force = true)
    }

    private fun handleResume() {
        // 进程存活：直接恢复暂停中的计时
        if (timerService.state.value is JourneyTimerService.TimerState.Paused) {
            if (isJustGoSession || timerService.isOpenEnded) {
                val elapsed = timerService.getElapsedSeconds()
                absoluteEndTimeMillis = System.currentTimeMillis() - (elapsed * 1000L)
                acquireWakeLock(6 * 3600)
                timerService.resume(serviceScope)
                resumeAmbience()
                updateNotification(force = true)
                return
            }
            val remaining = timerService.getRemainingSeconds()
            absoluteEndTimeMillis = System.currentTimeMillis() + (remaining * 1000L)
            acquireWakeLock(remaining)
            timerService.resume(serviceScope)
            resumeAmbience()
            updateNotification(force = true)
            return
        }
        // 进程被杀后从通知恢复：计时器单例已随进程重建为 Idle，resume() 是 no-op，
        // 必须从数据库检查点恢复旅程，否则 ACTIVE 旅程将永远无人完成
        if (timerService.state.value !is JourneyTimerService.TimerState.Idle) return
        serviceScope.launch {
            val active = journeyRepository.getActiveJourney() ?: run {
                stopSelf()
                return@launch
            }
            if (active.plannedDurationMin == 0) {
                val elapsed = (active.remainingSec ?: 0).coerceAtLeast(0)
                isJustGoSession = true
                destinationJson = DestinationOption.justGo(active.startStation).toJson()
                totalSeconds = 0
                startStationName = active.startStation.name
                endStationName = getString(R.string.just_go_unknown_mark)
                liveRoute = LiveRoute(active.path)
                absoluteEndTimeMillis = System.currentTimeMillis() - elapsed * 1000L

                createNotificationChannel()
                val notification = buildNotification(elapsed)
                try {
                    if (Build.VERSION.SDK_INT >= 34) {
                        startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (_: Exception) {}

                acquireWakeLock(6 * 3600)
                timerService.restoreOpenEnded(active.path, elapsed, serviceScope)

                if (preferencesRepository.ambientSoundEnabled.first()) {
                    startAmbience()
                }
                observeStationAnnouncementPreference()
                observeTimer()
                updateNotification(force = true)
                active.focusType?.let { name ->
                    val scenes = focusTypeRepository.getFocusTypesFlow().first()
                    observePausedApps(scenes.singleOrNull { it.displayName == name }?.id)
                }
                return@launch
            }
            isJustGoSession = false
            val total = active.plannedDurationMin * 60
            val remaining = (active.remainingSec ?: total).coerceIn(0, total)
            val destination = DestinationOption(
                station = active.endStation,
                travelTimeMinutes = active.plannedDurationMin,
                distance = active.path.totalDistanceKm,
                recommendationScore = 0.0,
                pathEdges = active.path.edges,
                pathStations = active.path.path,
                isVisited = false,
            )
            destinationJson = destination.toJson()
            totalSeconds = total
            startStationName = active.startStation.name
            endStationName = active.endStation.name
            liveRoute = LiveRoute(active.path)
            absoluteEndTimeMillis = System.currentTimeMillis() + remaining * 1000L

            createNotificationChannel()
            val notification = buildNotification(remaining)
            try {
                if (Build.VERSION.SDK_INT >= 34) {
                    startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            } catch (_: Exception) {}

            acquireWakeLock(remaining)

            timerService.restoreProgress(active.path, total, remaining, serviceScope)

            if (preferencesRepository.ambientSoundEnabled.first()) {
                startAmbience()
            }
            observeStationAnnouncementPreference()
            observeTimer()
            updateNotification(force = true)
            active.focusType?.let { name ->
                val scenes = focusTypeRepository.getFocusTypesFlow().first()
                observePausedApps(scenes.singleOrNull { it.displayName == name }?.id)
            }
        }
    }

    private fun observePausedApps(id: String?) {
        sceneId = id
        pauseAppsJob?.cancel()
        if (id == null) return
        pauseAppsJob = serviceScope.launch {
            timerService.state.map { it is JourneyTimerService.TimerState.Running }
                .distinctUntilChanged()
                .combine(preferencesRepository.pausedAppsByScene) { running, scenes ->
                    if (running) scenes[id].orEmpty() else emptySet()
                }
                .distinctUntilChanged()
                .collectLatest { packages ->
                    if (packages.isNotEmpty()) {
                        AppPauseMonitor(this@FocusTimerService, permissionRepository).watch(packages)
                    }
                }
        }
    }

   private fun observeStationAnnouncementPreference() {
       preferenceJob?.cancel()
       preferenceJob = serviceScope.launch {
           // 旅程开始即视为从始发站发车
           if (preferencesRepository.stationAnnouncementEnabled.first()) {
               stationAnnouncementEnabled = true
               playStationAnnouncement(R.raw.train_departure_announcement)
           }
           // 持续同步开关，旅程中途切换立即生效
            launch {
                preferencesRepository.stationAnnouncementEnabled.collect { enabled ->
                    stationAnnouncementEnabled = enabled
                }
            }
            launch {
                preferencesRepository.ambientSoundVolume.collect { vol ->
                    currentAmbientVolumeFraction = (vol / 100f).coerceIn(0f, 1f)
                    if (announcementPlayer == null) {
                        ambientPlayer?.setVolume(currentAmbientVolumeFraction, currentAmbientVolumeFraction)
                    }
                }
            }
            launch {
                preferencesRepository.ambientSoundEnabled.collect { enabled ->
                    if (!enabled) {
                        pauseAmbience()
                    } else if (timerService.state.value is JourneyTimerService.TimerState.Running) {
                        resumeAmbience()
                    }
                }
            }
       }
   }

    /**
     * 播放站台广播音。
     *
     * 播报期间压低车厢环境音避免互相掩盖，播放结束恢复音量。
     * [onComplete] 在广播音自然播放完成后回调（被打断时不回调）。
     */
    private fun playStationAnnouncement(soundRes: Int, onComplete: (() -> Unit)? = null) {
        if (!stationAnnouncementEnabled) return
        requestAudioFocus()
        runCatching {
            announcementPlayer?.let { player ->
                player.setOnCompletionListener(null)
                runCatching { player.stop() }
                runCatching { player.release() }
            }
            ambientPlayer?.setVolume(AMBIENT_DUCK_VOLUME, AMBIENT_DUCK_VOLUME)
            val player = MediaPlayer.create(this, soundRes)
            if (player != null) {
                player.setOnCompletionListener {
                    announcementPlayer = null
                    runCatching { it.release() }
                    ambientPlayer?.setVolume(currentAmbientVolumeFraction, currentAmbientVolumeFraction)
                    abandonAudioFocus()
                    onComplete?.invoke()
                }
                player.setOnErrorListener { mp, _, _ ->
                    announcementPlayer = null
                    runCatching { mp.release() }
                    ambientPlayer?.setVolume(currentAmbientVolumeFraction, currentAmbientVolumeFraction)
                    abandonAudioFocus()
                    true
                }
                player.start()
                announcementPlayer = player
            } else {
                ambientPlayer?.setVolume(currentAmbientVolumeFraction, currentAmbientVolumeFraction)
                abandonAudioFocus()
            }
        }
    }

   private fun startAmbience() {
       if (ambientPlayer != null) return
       runCatching {
           ambientPlayer = MediaPlayer.create(this, R.raw.hsr_whitenoise)?.apply {
               isLooping = true
                setVolume(currentAmbientVolumeFraction, currentAmbientVolumeFraction)
               start()
           }
       }
   }

    private fun pauseAmbience() {
        runCatching { ambientPlayer?.takeIf { it.isPlaying }?.pause() }
    }

    private fun resumeAmbience() {
        if (timerService.state.value !is JourneyTimerService.TimerState.Running) return
        serviceScope.launch {
            if (preferencesRepository.ambientSoundEnabled.first()) {
                if (ambientPlayer == null) {
                    startAmbience()
                } else {
                    runCatching { ambientPlayer?.takeIf { !it.isPlaying }?.start() }
                }
            }
        }
    }

    private fun observeTimer() {
        // 先取消旧的观察器，避免多次 ACTION_START 累积重复收集
        observationJobs.forEach { it.cancel() }
        wearSync.session.attach(timerService) { action ->
            when (action) {
                Action.PAUSE -> handlePause()
                Action.RESUME -> handleResume()
                else -> return@attach
            }
            val progress = timerService.getCurrentProgress()
            passengerSync.updateProgress(
                currentStationName = progress?.currentSegmentStartStation?.name,
                nextStationName = progress?.nextStation?.name,
                isPaused = timerService.state.value is JourneyTimerService.TimerState.Paused,
            )
        }

        val stateJob = timerService.state
            .onEach { state ->
                wearSync.session.update()
                when (state) {
                    is JourneyTimerService.TimerState.Running -> {
                        resumeAmbience()
                        // 停靠时里程不变，标题倒计时也要跟随秒数更新。熄屏后沿用低频刷新。
                        if (lastNotifiedDwelling == null || useTitleClock) {
                            updateNotification(force = lastNotifiedDwelling == null || powerManager.isInteractive)
                        }
                    }
                    is JourneyTimerService.TimerState.Paused -> {
                        pauseAmbience()
                        releaseWakeLock()
                        updateNotification(force = true)
                    }
                    is JourneyTimerService.TimerState.Completed -> {
                        pauseAmbience()
                        releaseWakeLock()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        if (isJustGoSession) {
                            stopSelf()
                        } else {
                            serviceScope.launch {
                                try {
                                    completeActiveJourneyInBackground()
                                    showCompletionNotification()
                                } finally {
                                    stopSelf()
                                }
                            }
                        }
                    }
                    JourneyTimerService.TimerState.Idle -> {
                        // A cancellation from the watch also stops a service restored without an Activity.
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
            .launchIn(serviceScope)

        val progressJob = timerService.progress
            .onEach { progress ->
                if (progress != null) {
                    val curStationId = progress.currentSegmentStartStation?.id
                    val stationOrDwellChanged =
                        curStationId != lastNotifiedStationId || progress.isDwelling != lastNotifiedDwelling
                    lastNotifiedStationId = curStationId
                    lastNotifiedDwelling = progress.isDwelling
                    if (stationOrDwellChanged) wearSync.session.update()
                    // 站次或停靠变化立即同步，其余进度更新由通知节流。
                    updateNotification(force = stationOrDwellChanged)
                    val remaining = timerService.getRemainingSeconds()
                    updateWidgetThrottled(remaining)
                }
            }
            .launchIn(serviceScope)

        val upcomingJob = timerService.upcomingArrival
            .onEach { station ->
                announce(getString(R.string.notif_upcoming_station, station.name), vibrate = false)
            }
            .launchIn(serviceScope)

       val arrivalJob = timerService.stationArrival
           .onEach { station ->
              announce(getString(R.string.notif_arrived_station, station.name), vibrate = true)
                // 进站停车广播；发车广播由停靠结束事件触发
                playStationAnnouncement(R.raw.train_arrival_announcement)
            }
            .launchIn(serviceScope)

        val pathJob = timerService.livePath
            .onEach { livePath ->
                if (isJustGoSession && livePath != null) {
                    liveRoute = LiveRoute(livePath)
                }
            }
            .launchIn(serviceScope)

        val departureJob = timerService.stationDeparture
            .onEach {
                playStationAnnouncement(R.raw.train_departure_announcement)
            }
            .launchIn(serviceScope)

        observationJobs = listOf(stateJob, progressJob, pathJob, upcomingJob, arrivalJob, departureJob)
    }

    private fun announce(text: String, vibrate: Boolean) {
        arrivalAnnouncement = text
        if (vibrate) vibrateOnce()
        updateNotification(force = true)

        announcementClearJob?.cancel()
        announcementClearJob = serviceScope.launch {
            delay(8_000)
            arrivalAnnouncement = null
            updateNotification(force = true)
        }
    }

    private fun vibrateOnce() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= 31) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator.vibrate(
                VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } catch (_: Exception) {}
    }

    private fun updateNotification(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotificationUpdateMs < 15_000L) return
        // 完成或停止后不再重新弹出常驻通知，避免完成卡片展示后通知残留
        when (timerService.state.value) {
            is JourneyTimerService.TimerState.Running,
            is JourneyTimerService.TimerState.Paused -> {
                lastNotificationUpdateMs = now
                val manager = getSystemService(NotificationManager::class.java)
                manager.notify(NOTIFICATION_ID, buildNotification())
            }
            else -> Unit
        }
    }

    /** 小组件与检查点刷新节流：每 30 秒最多一次，缓存活跃旅程 ID 且无桌面小组件时跳过 IPC */
    private fun updateWidgetThrottled(remainingSeconds: Int) {
        val now = System.currentTimeMillis()
        if (now - lastWidgetUpdateMs < 30_000L) return
        lastWidgetUpdateMs = now
        flushCheckpointAndWidget(remainingSeconds)
    }

    private fun flushCheckpointAndWidget(remainingSeconds: Int) {
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                val journeyId = cachedActiveJourneyId ?: journeyRepository.getActiveJourney()?.id?.also {
                    cachedActiveJourneyId = it
                }
                if (journeyId != null) {
                    if (isJustGoSession || timerService.isOpenEnded) {
                        val path = timerService.getCurrentPath()
                        val endId = path?.path?.lastOrNull()?.id
                        if (path != null && endId != null) {
                            journeyRepository.updateActiveOpenEndedRoute(
                                journeyId = journeyId,
                                endStationId = endId,
                                path = path,
                                elapsedSec = timerService.getElapsedSeconds(),
                            )
                        }
                    } else {
                        journeyRepository.updateRemaining(journeyId, remainingSeconds)
                    }
                }
            }
            runCatching {
                RailWidgetsUpdater.updateAll(this@FocusTimerService)
            }
        }
    }

    private fun createNotificationChannel() {
        ensureNotificationChannels(this)
    }

    private fun buildNotification(remaining: Int = timerService.getRemainingSeconds()): Notification {
        val progress = timerService.getCurrentProgress()
        val isPaused = timerService.state.value is JourneyTimerService.TimerState.Paused
        return if (Build.VERSION.SDK_INT >= 36) {
            buildProgressStyleNotification(isPaused, progress, remaining)
        } else {
            buildFallbackNotification(isPaused, progress?.currentSegmentIndex ?: 0)
        }
    }

    /**
     * 生成通知标题与正文。
     * 精确控制文案层次，确保终点站名与中间站名在标题和正文间互不重复。
     */
    private fun buildNotificationContent(
        isPaused: Boolean,
        currentSegmentIndex: Int
    ): Pair<String, String> {
        val progress = timerService.getCurrentProgress()
        val nextStationName = progress?.nextStation?.name ?: currentStationLabel(currentSegmentIndex)
        val isDwelling = progress?.isDwelling == true
        val speedInt = progress?.currentSpeed?.toInt() ?: 0

        val titleText: String
        val contentText: String

        when {
            isPaused -> {
                titleText = getString(R.string.notif_paused)
                contentText = "$startStationName → $endStationName"
            }
            isDwelling -> {
                val arrivedStation = progress.currentSegmentStartStation?.name ?: startStationName
                titleText = "已到站：$arrivedStation"
                contentText = if (nextStationName.isNotEmpty() && nextStationName != arrivedStation) {
                    "列车停靠中 · 下一站：$nextStationName"
                } else {
                    "列车停靠中 · $startStationName → $endStationName"
                }
            }
            nextStationName == endStationName -> {
                // 终点站前最后一区间（或单段直达）：终点站仅在标题出现，正文不再重复终点站名
                titleText = "前往 $endStationName"
                val fromStation = progress?.currentSegmentStartStation?.name ?: startStationName
                contentText = if (arrivalAnnouncement != null) {
                    arrivalAnnouncement!!
                } else if (speedInt > 0) {
                    "$fromStation 出发 · 时速 $speedInt km/h"
                } else {
                    "$fromStation 出发 · 准点行驶中"
                }
            }
            else -> {
                // 正在前往中途站：标题展示前方到站，正文展示全程线路与时速
                titleText = "前方到站：$nextStationName"
                contentText = if (arrivalAnnouncement != null) {
                    arrivalAnnouncement!!
                } else if (speedInt > 0) {
                    "$startStationName → $endStationName · $speedInt km/h"
                } else {
                    "$startStationName → $endStationName"
                }
            }
        }

        return titleText to contentText
    }

    @RequiresApi(36)
    private fun buildProgressStyleNotification(
        isPaused: Boolean,
        progress: JourneyProgress?,
        remaining: Int,
    ): Notification {
        val currentSegmentIndex = progress?.currentSegmentIndex ?: 0
        val countUp = isJustGoSession || timerService.isOpenEnded
        val displaySeconds = if (countUp) timerService.getElapsedSeconds() else remaining
        if (!isPaused) {
            if (countUp) {
                val expectedStart = System.currentTimeMillis() - displaySeconds * 1000L
                if (kotlin.math.abs(expectedStart - absoluteEndTimeMillis) > 2_000L) {
                    absoluteEndTimeMillis = expectedStart
                }
            } else if (remaining > 0) {
                val expectedEnd = System.currentTimeMillis() + remaining * 1000L
                if (kotlin.math.abs(expectedEnd - absoluteEndTimeMillis) > 2_000L) {
                    absoluteEndTimeMillis = expectedEnd
                }
            }
        }

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_bullet_train)
            .setColor(0xFF2E7D32.toInt())
            .setStyle(liveRoute.toProgressStyle(this, currentSegmentIndex, progress?.progressInSegment ?: 0f))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(createContentPendingIntent())
            .addAction(createNotificationAction(if (isPaused) ACTION_RESUME else ACTION_PAUSE))
            .addAction(createNotificationAction(ACTION_STOP))
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)

        val showTimeInTitle = useTitleClock || isPaused
        if (showTimeInTitle) {
            builder.setSubText("$startStationName → $endStationName")
            builder.setContentText(
                liveJourneyDetails(
                    destination = endStationName,
                    next = progress?.nextStation?.name ?: currentStationLabel(currentSegmentIndex),
                    speed = progress?.currentSpeed?.toInt() ?: 0,
                    stoppedAt = progress?.takeIf { it.isDwelling }?.currentSegmentStartStation?.name,
                    announcement = arrivalAnnouncement,
                    paused = isPaused,
                ),
            )
        } else {
            val (title, content) = buildNotificationContent(isPaused, currentSegmentIndex)
            builder.setContentTitle(title).setContentText(content)
        }
        builder.setLiveCountdown(displaySeconds, absoluteEndTimeMillis, showTimeInTitle, countUp = countUp)
        builder.extras.putBoolean("android.requestPromotedOngoing", true)
        return builder.build()
    }

    private fun currentStationLabel(currentSegmentIndex: Int): String {
        val pathStations = liveRoute.stations
        if (pathStations.isEmpty()) return ""
        val nextIndex = (currentSegmentIndex + 1).coerceAtMost(pathStations.size - 1)
        return pathStations[nextIndex].name
    }

    private fun buildFallbackNotification(isPaused: Boolean, currentSegmentIndex: Int): Notification {
        val progress = timerService.getCurrentProgress()
        val (titleText, contentText) = buildNotificationContent(isPaused, currentSegmentIndex)
        val countUp = isJustGoSession || timerService.isOpenEnded
        val progressFraction = if (countUp) (progress?.progressInSegment ?: 0f) else (progress?.overallProgress ?: 0f)

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(titleText)
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_notif_bullet_train)
            .setColor(0xFF2E7D32.toInt())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .setWhen(absoluteEndTimeMillis)
            .setUsesChronometer(!isPaused)
            .setChronometerCountDown(!countUp)
            .setShowWhen(!isPaused)
            .setProgress(100, (progressFraction * 100).toInt().coerceIn(0, 100), false)
            .setContentIntent(createContentPendingIntent())
            .addAction(createNotificationAction(if (isPaused) ACTION_RESUME else ACTION_PAUSE))
            .addAction(createNotificationAction(ACTION_STOP))
            .build()
    }

    private fun createNotificationAction(action: String): Notification.Action {
        val title = when (action) {
            ACTION_PAUSE -> getString(R.string.notif_action_pause)
            ACTION_RESUME -> getString(R.string.notif_action_resume)
            ACTION_STOP -> getString(R.string.notif_action_stop)
            else -> action
        }
        val intent = Intent(this, FocusTimerService::class.java).apply { this.action = action }
        return Notification.Action.Builder(
            null as Icon?,
            title,
            PendingIntent.getService(this, action.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        ).build()
    }

    private fun createContentPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP }
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private suspend fun completeActiveJourneyInBackground() {
        try {
            val active = journeyRepository.getActiveJourney() ?: return
            val durationMin = active.plannedDurationMin
            val delayMin = timerService.delayMinutes
            val tier = preferencesRepository.frequentFlyerState.first().tier.name
            val completed = completeJourneyUseCase(active.id, durationMin.coerceAtLeast(1), delayMin, tier)
            if (completed != null) {
                preferencesRepository.recordFocusMinutes(durationMin.coerceAtLeast(1))
                liveRoute.stations.lastOrNull()?.let { endStation ->
                    preferencesRepository.saveLastLocation(
                        com.hsr.railfocus.data.preferences.SavedLocation(
                            latitude = endStation.lat,
                            longitude = endStation.lng,
                            stationId = endStation.id,
                            stationName = endStation.name,
                            city = endStation.city
                        )
                    )
                }
            }
        } catch (_: Exception) {}
    }

    private fun showCompletionNotification() {
        // 应用在前台且已解锁时会直接展示完成卡片，无需再弹通知
        if (isUserViewingApp(this)) return
        try {
            createNotificationChannel()
            val manager = getSystemService(NotificationManager::class.java)
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                NOTIFICATION_ID_COMPLETED,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = Notification.Builder(this, CHANNEL_ID_COMPLETED)
                .setContentTitle(getString(R.string.notif_completed_title, endStationName))
                .setContentText(getString(R.string.notif_completed_content))
                .setSmallIcon(R.drawable.ic_notif_bullet_train)
                .setColor(0xFF2E7D32.toInt())
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            manager.notify(NOTIFICATION_ID_COMPLETED, notification)
        } catch (_: Exception) {}
    }

    private fun acquireWakeLock(timeoutSeconds: Int) {
        try {
            releaseWakeLock()
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RailFocus::FocusTimerWakeLock").apply {
                setReferenceCounted(false)
                acquire((timeoutSeconds * 1000L) + 60_000L)
            }
        } catch (_: Exception) {}
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.takeIf { it.isHeld }?.release()
            wakeLock = null
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        // 旅程结束/取消后异步刷新小组件，避免主线程 runBlocking 阻塞产生 ANR
        val appContext = applicationContext
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching {
                RailWidgetsUpdater.updateAll(appContext)
            }
        }
        abandonAudioFocus()
        runCatching { ambientPlayer?.stop() }
        ambientPlayer?.release()
        ambientPlayer = null
        runCatching { announcementPlayer?.stop() }
        announcementPlayer?.release()
        announcementPlayer = null
        preferenceJob?.cancel()
        announcementClearJob?.cancel()
        observationJobs.forEach { it.cancel() }
        wearSync.session.detach()
        timerService.stop()
        serviceScope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
    }
}
