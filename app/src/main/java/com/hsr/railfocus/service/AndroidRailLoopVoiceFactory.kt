package com.hsr.railfocus.service

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Native streaming decoder of the exact, already crossfaded Ogg loop assets. */
internal class AndroidRailLoopVoiceFactory(context: Context) : RailLoopVoiceFactory {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    override suspend fun create(clip: RailAmbienceClip): RailLoopVoice? = suspendCancellableCoroutine { result ->
        val player = MediaPlayer()
        val voice = AndroidRailLoopVoice(player)
        result.invokeOnCancellation {
            // Native MediaPlayer callbacks and operations are confined to the service's main dispatcher.
            if (Looper.myLooper() == main.looper) voice.release() else main.post { voice.release() }
        }
        try {
            player.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build())
            appContext.assets.openFd(clip.assetName).use { asset ->
                player.setDataSource(asset.fileDescriptor, asset.startOffset, asset.length)
            }
            player.setOnPreparedListener {
                if (!result.isActive) {
                    voice.release()
                } else {
                    // Already seamless at the asset boundary; do not schedule per-cycle fades.
                    player.isLooping = true
                    player.setVolume(0f, 0f)
                    result.resume(voice)
                }
            }
            player.setOnErrorListener { _, what, extra ->
                Log.w("RailAmbience", "Unable to play ${clip.assetName}: $what/$extra")
                voice.release()
                if (result.isActive) result.resume(null)
                true
            }
            player.prepareAsync()
        } catch (error: Exception) {
            voice.release()
            Log.w("RailAmbience", "Unable to prepare ${clip.assetName}", error)
            if (result.isActive) result.resume(null)
        }
    }
}

internal class AndroidRailLoopVoice(private val player: MediaPlayer) : RailLoopVoice {
    private var released = false
    val looping get() = !released && runCatching { player.isLooping }.getOrDefault(false)
    val durationMs get() = if (released) 0 else runCatching { player.duration }.getOrDefault(0)
    val playing get() = !released && runCatching { player.isPlaying }.getOrDefault(false)

    override fun setGain(gain: Float) {
        if (!released) runCatching { player.setVolume(gain, gain) }
    }

    override fun play(): Boolean = !released && runCatching {
        if (!player.isPlaying) player.start()
        true
    }.getOrDefault(false)

    override fun pause() {
        if (playing) runCatching { player.pause() }
    }

    override fun release() {
        if (released) return
        released = true
        runCatching { player.setOnPreparedListener(null) }
        runCatching { player.setOnErrorListener(null) }
        runCatching { player.release() }
    }
}
