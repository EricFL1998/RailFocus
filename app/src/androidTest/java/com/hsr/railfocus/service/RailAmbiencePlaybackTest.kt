package com.hsr.railfocus.service

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.domain.model.WeatherCondition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.security.MessageDigest
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class RailAmbiencePlaybackTest {
    @Test
    fun exactUserOggAssetsDecodeAndUseNativeSeamlessLooping() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val expected = listOf(
            "86953a6ae96d8192b0a7dfb648de598ac25686c096071294ecaf238f2b85d7f6" to 111,
            "8a6e69fdd2d2fa429eff07c10a60d574fb0de6f1be28e204f042ec7f5d811d94" to 83,
            "6250b135002acc1adadcf8f5a0187980e0caae55b9af592b6446c1455d7a8160" to 79,
            "b45ff03e49c46dbecb5be41355da83e24cebc89b3b2a426eec74311dfb68ca71" to 94,
            "d96e56fd5ee96da72782b91cc254b662cd39f407fb93a8b9aa5a0ba68b442aa3" to 71,
            "cb93d2205319f9a0fbad4c030012b1e726eb191283acdb8f18309520d0ddc420" to 61,
            "24f92440bd252e57e2839c089ea49ab4bfd28365e350b5bde7a74e199aab356e" to 101,
            "194e9ffba333bdd9b8c47ee813090fecc9e41cb3003514e35302af2b354f43bc" to 25,
        )
        val factory = AndroidRailLoopVoiceFactory(context)
        assertEquals(8, RailAmbienceClip.entries.size)
        RailAmbienceClip.entries.forEachIndexed { index, clip ->
            val digest = MessageDigest.getInstance("SHA-256")
            context.assets.open(clip.assetName).use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
            assertEquals(clip.assetName, expected[index].first, hash)
            withContext(Dispatchers.Main) {
                val voice = factory.create(clip) as? AndroidRailLoopVoice
                assertNotNull("native decoder: ${clip.assetName}", voice)
                voice!!
                try {
                    assertTrue("native loop enabled", voice.looping)
                    assertTrue("duration ${voice.durationMs}", abs(voice.durationMs / 1000.0 - expected[index].second) <= 1.5)
                    // Silent gain verifies decoder, loop and lifecycle without recording user audio.
                    voice.setGain(0f)
                    assertTrue(voice.play())
                    voice.pause()
                    assertFalse(voice.playing)
                } finally {
                    voice.release()
                }
            }
        }
    }

    @Test
    fun realNativeMixesCrossfadeAndStopOnControlledWeatherFixtures() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main) {
            coroutineScope {
                val nativeFactory = AndroidRailLoopVoiceFactory(context)
                val voices = mutableListOf<ObservedVoice>()
                val factory = RailLoopVoiceFactory { clip ->
                    (nativeFactory.create(clip) as? AndroidRailLoopVoice)?.let {
                        ObservedVoice(clip, it).also { voice -> voices.add(voice) }
                    }
                }
                val controller = RailAmbienceController(this, factory, crossfadeMs = 800)
                suspend fun eventually(predicate: () -> Boolean) {
                    withTimeout(5_000) { while (!predicate()) delay(20) }
                }
                try {
                    controller.select(selectRailAmbience(WeatherCondition.CLEAR, night = false))
                    controller.setVolume(0.3f)
                    controller.setPlaying(true)
                    eventually { voices.any { it.native.playing } }
                    assertEquals(RailAmbienceClip.DAY, voices.single().clip)
                    // Controlled weather fixture, not a fabricated real weather report.
                    controller.select(selectRailAmbience(WeatherCondition.THUNDER_SHOWER, night = true))
                    eventually { voices.count { !it.released && it.native.playing && it.observedGain > 0f } == 2 }
                    assertEquals(0.3f, voices.filterNot { it.released }.sumOf { it.observedGain.toDouble() }.toFloat(), 0.02f)
                    controller.setDucked(true)
                    assertEquals(0.1f, voices.filterNot { it.released }.sumOf { it.observedGain.toDouble() }.toFloat(), 0.02f)
                    controller.setPlaying(false)
                    assertFalse(voices.any { it.native.playing })
                    controller.select(selectRailAmbience(WeatherCondition.THUNDER_SHOWER, night = true, dwelling = true))
                    controller.setDucked(false)
                    controller.setPlaying(true)
                    eventually { voices.count { !it.released && it.native.playing } == 1 &&
                        voices.any { !it.released && it.native.playing && it.clip == RailAmbienceClip.STATION } }
                    assertEquals(RailAmbienceClip.STATION, voices.single { !it.released }.clip)
                } finally {
                    controller.close()
                }
                assertTrue(voices.all { it.released && !it.native.playing })
            }
        }
    }

    private class ObservedVoice(val clip: RailAmbienceClip, val native: AndroidRailLoopVoice) : RailLoopVoice {
        var observedGain = 0f
        var released = false
        override fun setGain(gain: Float) { this.observedGain = gain; native.setGain(gain) }
        override fun play() = native.play()
        override fun pause() = native.pause()
        override fun release() { released = true; observedGain = 0f; native.release() }
    }
}
