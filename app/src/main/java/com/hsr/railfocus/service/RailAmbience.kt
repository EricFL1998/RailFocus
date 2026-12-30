package com.hsr.railfocus.service

import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.domain.model.WindowLandscape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The eight complete user-provided mixes; no additional white-noise layer. */
internal enum class RailAmbienceClip(val assetName: String) {
    DAY("01_day_train.ogg"),
    WINDOW_RAIN("02_window_rain.ogg"),
    DOWNPOUR("03_downpour.ogg"),
    THUNDER("04_distant_thunder.ogg"),
    SNOW_WIND("05_snow_wind.ogg"),
    TUNNEL("06_mountain_tunnel.ogg"),
    NIGHT("07_night_sleeper.ogg"),
    STATION("08_station_cabin.ogg"),
}

internal fun selectRailAmbience(
    weather: WeatherCondition?,
    night: Boolean,
    dwelling: Boolean = false,
    tunnel: Boolean = false,
): RailAmbienceClip {
    if (dwelling) return RailAmbienceClip.STATION
    if (tunnel) return RailAmbienceClip.TUNNEL
    return when (weather) {
        WeatherCondition.THUNDER_SHOWER -> RailAmbienceClip.THUNDER
        WeatherCondition.HEAVY_RAIN, WeatherCondition.STORM_RAIN -> RailAmbienceClip.DOWNPOUR
        WeatherCondition.LIGHT_RAIN, WeatherCondition.MODERATE_RAIN -> RailAmbienceClip.WINDOW_RAIN
        WeatherCondition.SLEET, WeatherCondition.LIGHT_SNOW, WeatherCondition.MODERATE_SNOW,
        WeatherCondition.HEAVY_SNOW, WeatherCondition.STORM_SNOW, WeatherCondition.DUST, WeatherCondition.SAND ->
            RailAmbienceClip.SNOW_WIND
        else -> if (night) RailAmbienceClip.NIGHT else RailAmbienceClip.DAY
    }
}

/** Same real route sample/fraction as the existing cabin window; no guessed tunnels. */
internal fun isTunnelAtRailFraction(samples: List<WindowLandscape>, fraction: Float): Boolean {
    if (samples.isEmpty() || !fraction.isFinite()) return false
    val index = (fraction.coerceIn(0f, 1f) * samples.size).toInt().coerceAtMost(samples.lastIndex)
    return samples[index] == WindowLandscape.TUNNEL
}

internal interface RailLoopVoice {
    fun setGain(gain: Float)
    fun play(): Boolean
    fun pause()
    fun release()
}

internal fun interface RailLoopVoiceFactory {
    /** Prepares but does not start native playback. Cancellation must release pending resources. */
    suspend fun create(clip: RailAmbienceClip): RailLoopVoice?
}

/**
 * Main-dispatcher-owned ambience mixer. Each stable state has one native looping
 * voice. During a transition the two gains sum to one, and reversal reuses those
 * voices; a third request is coalesced until one voice can be released.
 */
internal class RailAmbienceController(
    private val scope: CoroutineScope,
    private val factory: RailLoopVoiceFactory,
    private val crossfadeMs: Long = 800,
) {
    private data class Slot(val clip: RailAmbienceClip, val voice: RailLoopVoice, var weight: Float)

    private var current: Slot? = null
    private var incoming: Slot? = null
    private var requested = RailAmbienceClip.DAY
    private var playbackAllowed = false
    private var volume = 0.3f
    private var ducked = false
    private var transition: Job? = null
    private var generation = 0L
    private var closed = false

    fun select(clip: RailAmbienceClip) {
        if (closed || requested == clip) return
        requested = clip
        reconcile()
    }

    fun setVolume(fraction: Float) {
        volume = fraction.coerceIn(0f, 1f)
        applyGains()
    }

    fun setDucked(value: Boolean) {
        ducked = value
        applyGains()
    }

    fun setPlaying(allowed: Boolean) {
        if (closed || playbackAllowed == allowed) return
        playbackAllowed = allowed
        if (!allowed) {
            cancelTransition()
            // Keep only the more audible voice paused; do not keep a hidden dual mix.
            val first = current
            val second = incoming
            val keep = if ((second?.weight ?: 0f) > (first?.weight ?: 0f)) second else first
            if (first != keep) first?.voice?.release()
            if (second != keep) second?.voice?.release()
            incoming = null
            current = keep?.also {
                it.voice.pause()
                it.weight = 1f
            }
            applyGains()
            return
        }
        // If context changed while muted, resume directly in the correct mix.
        current?.let {
            if (it.clip != requested || !it.voice.play()) {
                it.voice.release()
                current = null
            }
        }
        reconcile()
    }

    private fun reconcile() {
        if (closed || !playbackAllowed || transition?.isActive == true) return
        if (current?.clip == requested) return
        val target = requested
        val token = ++generation
        val job = scope.launch(start = CoroutineStart.LAZY) {
            var reconcileAgain = false
            try {
                val voice = factory.create(target) ?: return@launch
                if (token != generation || !playbackAllowed || closed || requested != target) {
                    voice.release()
                    reconcileAgain = true
                    return@launch
                }
                val from = current
                val to = Slot(target, voice, if (from == null) 1f else 0f)
                if (from == null) current = to else incoming = to
                applyGains()
                if (!voice.play()) {
                    voice.release()
                    if (from == null) current = null else incoming = null
                    return@launch
                }
                if (from != null) {
                    val stepMs = 40L
                    val increment = stepMs.toFloat() / crossfadeMs.coerceAtLeast(stepMs)
                    var blend = 0f
                    while (true) {
                        delay(stepMs)
                        // If weather reverts while fading, reverse from the existing mix.
                        val reversing = requested == from.clip
                        blend = (blend + if (reversing) -increment else increment).coerceIn(0f, 1f)
                        from.weight = 1f - blend
                        to.weight = blend
                        applyGains()
                        if (blend <= 0f && reversing) {
                            to.voice.release()
                            incoming = null
                            current = from
                            break
                        }
                        if (blend >= 1f) {
                            from.voice.release()
                            current = to
                            incoming = null
                            break
                        }
                    }
                }
                reconcileAgain = true
            } finally {
                if (token == generation) {
                    transition = null
                    if (reconcileAgain) reconcile()
                }
            }
        }
        transition = job
        job.start()
    }

    private fun applyGains() {
        // Never increase the user's intentionally low/muted volume while ducking.
        val total = if (ducked) minOf(volume, 0.1f) else volume
        current?.let { it.voice.setGain(total * it.weight) }
        incoming?.let { it.voice.setGain(total * it.weight) }
    }

    private fun cancelTransition() {
        generation++
        transition?.cancel()
        transition = null
    }

    fun close() {
        if (closed) return
        closed = true
        playbackAllowed = false
        cancelTransition()
        current?.voice?.release()
        incoming?.voice?.release()
        current = null
        incoming = null
    }
}
