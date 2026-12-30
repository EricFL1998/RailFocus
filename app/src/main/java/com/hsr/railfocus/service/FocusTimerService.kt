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
import android.os.SystemClock
import android.util.Log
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
import com.hsr.railfocus.domain.service.WeatherManager
import com.hsr.railfocus.data.repository.RouteSceneryRepository
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.domain.model.isNightNow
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
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.flow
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

        /** 渠道的锁屏覆盖值由系统管理。应用在每条旅程通知上声明可见性。 */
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
                setSound(null, null)
                enableVibration(false)
            }

            val completedChannel = NotificationChannel(
                CHANNEL_ID_COMPLETED,
                context.getString(R.string.notif_channel_completed_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_completed_desc)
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
    @Inject lateinit var weatherManager: WeatherManager
    @Inject lateinit var routeSceneryRepository: RouteSceneryRepository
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

    private var notificationClock: JourneyNotificationClock? = null
    private var useBasicNotification = false
    private var ownsTimer = false

    // 到站播报文案，优先于常规线路文本展示
    private var arrivalAnnouncement: String? = null
    private var announcementClearJob: Job? = null

    // The old static white-noise playback path is replaced by one weather-aware mix.
    private val ambience by lazy {
        RailAmbienceController(serviceScope, AndroidRailLoopVoiceFactory(applicationContext))
    }
    private var ambienceEnabled = false
    private var ambienceSelectionReady = false
    private var ambienceFocusBlocked = false

    // 站台播报播放器（进出站广播音）
    private var announcementPlayer: MediaPlayer? = null

    private var audioManager: android.media.AudioManager? = null
    private var audioFocusRequest: android.media.AudioFocusRequest? = null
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
                    android.media.AudioManager.AUDIOFOCUS_LOSS,
                    android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        ambienceFocusBlocked = true
                        pauseAmbience()
                    }
                    android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                        ambience.setDucked(true)
                    }
                    android.media.AudioManager.AUDIOFOCUS_GAIN -> {
                        ambienceFocusBlocked = false
                        ambience.setDucked(announcementPlayer != null)
                        resumeAmbience()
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
        ambienceFocusBlocked = false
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
                pauseAmbience()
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
            if (!startTimerForeground(elapsedSec)) return

            // Just Go 开放式旅程申请较长上限锁（6 小时），退出或暂停时立即释放
            acquireWakeLock(6 * 3600)

            if (timerService.state.value is JourneyTimerService.TimerState.Idle) {
                timerService.startOpenEnded(startStation, serviceScope)
            } else {
                timerService.bindScope(serviceScope)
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
        if (!startTimerForeground(initialRemainingSec)) return

        acquireWakeLock(totalSeconds)

        if (timerService.state.value is JourneyTimerService.TimerState.Idle) {
            timerService.startWithProgress(path, totalSeconds, serviceScope)
        } else {
            timerService.bindScope(serviceScope)
        }
        
        observeStationAnnouncementPreference()
        observeTimer()
        observePausedApps(selectedScene)
    }

    private fun handlePause() {
        timerService.pause()
    }

    private fun handleResume() {
        // 进程存活：直接恢复暂停中的计时
        if (timerService.state.value is JourneyTimerService.TimerState.Paused) {
            timerService.resume(serviceScope)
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
                if (!startTimerForeground(elapsed)) return@launch

                acquireWakeLock(6 * 3600)
                timerService.restoreOpenEnded(active.path, elapsed, serviceScope)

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
            if (!startTimerForeground(remaining)) return@launch

            acquireWakeLock(remaining)

            timerService.restoreProgress(active.path, total, remaining, serviceScope)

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
                    ambience.setVolume(vol / 100f)
                }
            }
            launch {
                preferencesRepository.ambientSoundEnabled.collect { enabled ->
                    ambienceEnabled = enabled
                    resumeAmbience()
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
                player.setOnErrorListener(null)
                runCatching { player.stop() }
                runCatching { player.release() }
            }
            announcementPlayer = null
            ambience.setDucked(true)
            val player = MediaPlayer.create(this, soundRes)
            if (player != null) {
                player.setOnCompletionListener {
                    if (announcementPlayer != it) return@setOnCompletionListener
                    announcementPlayer = null
                    runCatching { it.release() }
                    ambience.setDucked(false)
                    abandonAudioFocus()
                    resumeAmbience()
                    onComplete?.invoke()
                }
                player.setOnErrorListener { mp, _, _ ->
                    if (announcementPlayer != mp) return@setOnErrorListener true
                    announcementPlayer = null
                    runCatching { mp.release() }
                    ambience.setDucked(false)
                    abandonAudioFocus()
                    resumeAmbience()
                    true
                }
                announcementPlayer = player
                player.start()
            } else {
                ambience.setDucked(false)
                abandonAudioFocus()
                resumeAmbience()
            }
        }.onFailure {
            announcementPlayer?.let { runCatching { it.release() } }
            announcementPlayer = null
            ambience.setDucked(false)
            abandonAudioFocus()
            resumeAmbience()
        }
    }

    private fun pauseAmbience() {
        ambience.setPlaying(false)
    }

    private fun resumeAmbience() {
        ambience.setPlaying(
            ambienceEnabled && ambienceSelectionReady && !ambienceFocusBlocked &&
                timerService.state.value is JourneyTimerService.TimerState.Running,
        )
    }

    private data class AmbienceLeg(val fromId: String, val toId: String)
    private data class AmbienceSamples(val leg: AmbienceLeg, val samples: List<WindowLandscape>)
    private data class AmbienceContext(val dwelling: Boolean, val tunnel: Boolean)

    private fun ambienceLeg(progress: JourneyProgress?): AmbienceLeg? {
        if (progress == null || progress.isDwelling) return null
        val from = progress.currentSegmentStartStation ?: return null
        val to = progress.nextStation ?: progress.currentSegmentEndStation ?: return null
        return AmbienceLeg(from.id, to.id)
    }

    /** Reuse the actual weather and route scenery data, including in the foreground service. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeAmbienceSelection(): Job {
        ambienceSelectionReady = false
        resumeAmbience()
        val samples = timerService.progress
            .map(::ambienceLeg).distinctUntilChanged()
            .mapLatest { leg ->
                leg?.let { AmbienceSamples(it, routeSceneryRepository.leg(it.fromId, it.toId)) }
            }
            .onStart { emit(null) }
        val context = combine(timerService.progress, samples) { progress, terrain ->
            val dwelling = progress?.isDwelling == true
            // A previous leg's samples are never interpreted on the following leg.
            val tunnel = !dwelling && progress != null && terrain != null &&
                terrain.leg == ambienceLeg(progress) &&
                isTunnelAtRailFraction(terrain.samples, progress.progressInSegment)
            AmbienceContext(dwelling, tunnel)
        }.distinctUntilChanged()
        val minute = flow {
            while (true) {
                emit(Unit)
                delay(60_000L)
            }
        }
        return combine(weatherManager.activeCondition, weatherManager.activeCoordinates, context, minute) {
                weather, coordinates, location, _ ->
            selectRailAmbience(weather, isNightNow(coordinates.first, coordinates.second),
                dwelling = location.dwelling, tunnel = location.tunnel)
        }.distinctUntilChanged().onEach { clip ->
            ambience.select(clip)
            ambienceSelectionReady = true
            resumeAmbience()
        }.launchIn(serviceScope)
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

        var wasPaused = false
        var hadTitleClock = useTitleClock && powerManager.isInteractive
        val stateJob = timerService.state
            .onEach { state ->
                wearSync.session.update()
                when (state) {
                    is JourneyTimerService.TimerState.Running -> {
                        // 手机界面、手表和通知都能恢复计时，在这里统一接管并刷新锁屏时钟。
                        val resumed = wasPaused
                        wasPaused = false
                        if (resumed) {
                            timerService.bindScope(serviceScope)
                            acquireWakeLock(if (state.isOpenEnded) 6 * 3600 else state.remainingSeconds)
                        }
                        resumeAmbience()
                        // 熄屏后的第一次更新也立即发布，让原生时钟接替静态标题。
                        val titleClock = useTitleClock && !useBasicNotification && powerManager.isInteractive
                        if (resumed || lastNotifiedDwelling == null || titleClock || hadTitleClock) {
                            updateNotification(force = true)
                        }
                        hadTitleClock = titleClock
                    }
                    is JourneyTimerService.TimerState.Paused -> {
                        wasPaused = true
                        pauseAmbience()
                        releaseWakeLock()
                        flushCheckpointAndWidget(timerService.getRemainingSeconds())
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

        observationJobs = listOf(stateJob, progressJob, pathJob, upcomingJob, arrivalJob, departureJob,
            observeAmbienceSelection())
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
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastNotificationUpdateMs < 15_000L) return
        // 完成或停止后不再重新弹出常驻通知，避免完成卡片展示后通知残留
        when (timerService.state.value) {
            is JourneyTimerService.TimerState.Running,
            is JourneyTimerService.TimerState.Paused -> {
                val seconds = if (isJustGoSession || timerService.isOpenEnded) {
                    timerService.getElapsedSeconds()
                } else {
                    timerService.getRemainingSeconds()
                }
                if (postTimerNotification(seconds, starting = false)) lastNotificationUpdateMs = now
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

    private fun startTimerForeground(seconds: Int): Boolean {
        if (postTimerNotification(seconds, starting = true)) {
            ownsTimer = true
            return true
        }
        // 系统拒绝启动前台服务时不能留下一个没有通知的后台计时服务。
        stopSelf()
        return false
    }

    private fun postTimerNotification(seconds: Int, starting: Boolean): Boolean {
        val progress = timerService.getCurrentProgress()
        val clock = JourneyNotificationClock.from(
            seconds = seconds,
            countUp = isJustGoSession || timerService.isOpenEnded,
            paused = timerService.state.value is JourneyTimerService.TimerState.Paused,
            nowMillis = System.currentTimeMillis(),
            previous = if (starting) null else notificationClock,
        )
        notificationClock = clock

        fun post(notification: Notification) {
            if (!starting) {
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
            } else if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }

        if (Build.VERSION.SDK_INT >= 36 && !useBasicNotification) {
            try {
                post(buildProgressStyleNotification(clock, progress))
                return true
            } catch (e: RuntimeException) {
                Log.w("FocusTimerService", "实时通知不可用，改用普通计时通知", e)
                useBasicNotification = true
            }
        }
        return try {
            post(buildFallbackNotification(clock, progress))
            true
        } catch (e: RuntimeException) {
            Log.e("FocusTimerService", "无法发布计时通知", e)
            false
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

    private fun timerNotificationBuilder(clock: JourneyNotificationClock) =
        ongoingJourneyNotification(this, clock)
            .setContentIntent(createContentPendingIntent())
            .addAction(createNotificationAction(if (clock.paused) ACTION_RESUME else ACTION_PAUSE))
            .addAction(createNotificationAction(ACTION_STOP))

    @RequiresApi(36)
    private fun buildProgressStyleNotification(
        clock: JourneyNotificationClock,
        progress: JourneyProgress?,
    ): Notification {
        val currentSegmentIndex = progress?.currentSegmentIndex ?: 0
        val builder = timerNotificationBuilder(clock)
            .setStyle(liveRoute.toProgressStyle(this, currentSegmentIndex, progress?.progressInSegment ?: 0f))

        // 熄屏后更新频率较低，交给系统逐秒计时，避免亮屏时看到过期标题。
        val showTimeInTitle = clock.paused || (useTitleClock && powerManager.isInteractive)
        if (showTimeInTitle) {
            builder.setTitleClock(clock.seconds)
            builder.setSubText("$startStationName → $endStationName")
            builder.setContentText(
                liveJourneyDetails(
                    destination = endStationName,
                    next = progress?.nextStation?.name ?: currentStationLabel(currentSegmentIndex),
                    speed = progress?.currentSpeed?.toInt() ?: 0,
                    stoppedAt = progress?.takeIf { it.isDwelling }?.currentSegmentStartStation?.name,
                    announcement = arrivalAnnouncement,
                    paused = clock.paused,
                ),
            )
        } else {
            val (title, content) = buildNotificationContent(clock.paused, currentSegmentIndex)
            builder.setContentTitle(title).setContentText(content)
        }
        builder.extras.putBoolean("android.requestPromotedOngoing", true)
        return builder.build()
    }

    private fun currentStationLabel(currentSegmentIndex: Int): String {
        val pathStations = liveRoute.stations
        if (pathStations.isEmpty()) return ""
        val nextIndex = (currentSegmentIndex + 1).coerceAtMost(pathStations.size - 1)
        return pathStations[nextIndex].name
    }

    private fun buildFallbackNotification(clock: JourneyNotificationClock, progress: JourneyProgress?): Notification {
        val (titleText, contentText) = buildNotificationContent(clock.paused, progress?.currentSegmentIndex ?: 0)
        val progressFraction = if (clock.countUp) (progress?.progressInSegment ?: 0f) else (progress?.overallProgress ?: 0f)

        return timerNotificationBuilder(clock)
            .setContentTitle(titleText)
            .setContentText(contentText)
            .setProgress(100, (progressFraction * 100).toInt().coerceIn(0, 100), false)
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
            val notification = completedJourneyNotification(this, endStationName, pendingIntent)
            manager.notify(NOTIFICATION_ID_COMPLETED, notification)
        } catch (e: RuntimeException) {
            Log.w("FocusTimerService", "无法发布到站提醒", e)
        }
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
        ambience.close()
        runCatching { announcementPlayer?.stop() }
        announcementPlayer?.release()
        announcementPlayer = null
        preferenceJob?.cancel()
        announcementClearJob?.cancel()
        observationJobs.forEach { it.cancel() }
        // 启动前台失败时，计时仍由发车页面持有。
        if (ownsTimer) {
            wearSync.session.detach()
            timerService.stop()
        }
        serviceScope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
    }
}
