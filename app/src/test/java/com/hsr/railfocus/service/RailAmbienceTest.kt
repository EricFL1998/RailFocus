package com.hsr.railfocus.service

import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.domain.model.WindowLandscape
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RailAmbienceTest {
    @Test
    fun realWeatherAndContextChooseExactlyOneOfTheEightMixes() {
        val weather = WeatherCondition.entries.associateWith { condition ->
            when (condition) {
                WeatherCondition.THUNDER_SHOWER -> RailAmbienceClip.THUNDER
                WeatherCondition.HEAVY_RAIN, WeatherCondition.STORM_RAIN -> RailAmbienceClip.DOWNPOUR
                WeatherCondition.LIGHT_RAIN, WeatherCondition.MODERATE_RAIN -> RailAmbienceClip.WINDOW_RAIN
                WeatherCondition.SLEET, WeatherCondition.LIGHT_SNOW, WeatherCondition.MODERATE_SNOW,
                WeatherCondition.HEAVY_SNOW, WeatherCondition.STORM_SNOW,
                WeatherCondition.DUST, WeatherCondition.SAND -> RailAmbienceClip.SNOW_WIND
                else -> RailAmbienceClip.DAY
            }
        }
        weather.forEach { (condition, expected) ->
            assertEquals(expected, selectRailAmbience(condition, night = false))
            assertEquals(if (expected == RailAmbienceClip.DAY) RailAmbienceClip.NIGHT else expected,
                selectRailAmbience(condition, night = true))
        }
        assertEquals(RailAmbienceClip.DAY, selectRailAmbience(null, night = false))
        assertEquals(RailAmbienceClip.NIGHT, selectRailAmbience(null, night = true))
        assertEquals(RailAmbienceClip.TUNNEL, selectRailAmbience(WeatherCondition.THUNDER_SHOWER, true, tunnel = true))
        assertEquals(RailAmbienceClip.STATION,
            selectRailAmbience(WeatherCondition.THUNDER_SHOWER, true, dwelling = true, tunnel = true))
    }

    @Test
    fun tunnelUsesExistingSampleAndNeverInventsMissingTerrain() {
        val terrain = listOf(WindowLandscape.FIELDS, WindowLandscape.TUNNEL, WindowLandscape.CITY)
        assertFalse(isTunnelAtRailFraction(terrain, 0.1f))
        assertTrue(isTunnelAtRailFraction(terrain, 0.5f))
        assertFalse(isTunnelAtRailFraction(terrain, 1f))
        assertFalse(isTunnelAtRailFraction(emptyList(), 0.5f))
        assertFalse(isTunnelAtRailFraction(terrain, Float.NaN))
    }

    private class Voice(val clip: RailAmbienceClip) : RailLoopVoice {
        var volume = 0f
        var playing = false
        var released = false
        override fun setGain(gain: Float) { check(!released); volume = gain }
        override fun play(): Boolean { check(!released); playing = true; return true }
        override fun pause() { check(!released); playing = false }
        override fun release() { released = true; playing = false; volume = 0f }
    }

    private class Factory : RailLoopVoiceFactory {
        val voices = mutableListOf<Voice>()
        var prepareDelay = 0L
        var failure: RailAmbienceClip? = null
        override suspend fun create(clip: RailAmbienceClip): RailLoopVoice? {
            if (prepareDelay > 0) delay(prepareDelay)
            if (clip == failure) return null
            return Voice(clip).also { voices.add(it) }
        }
        val live get() = voices.filterNot { it.released }
        val audible get() = live.filter { it.playing }
    }

    @Test
    fun changesCrossfadeWithConservedVolumeAndNoDuplicateLoops() = runTest {
        val factory = Factory()
        val player = RailAmbienceController(this, factory, crossfadeMs = 800)
        player.select(RailAmbienceClip.DAY)
        runCurrent()
        assertTrue(factory.live.isEmpty())
        player.setVolume(0.4f)
        player.setPlaying(true)
        runCurrent()
        assertEquals(RailAmbienceClip.DAY, factory.audible.single().clip)
        player.select(RailAmbienceClip.WINDOW_RAIN)
        runCurrent()
        advanceTimeBy(400); runCurrent()
        assertEquals(2, factory.audible.size)
        assertTrue(factory.audible.all { it.volume > 0f })
        assertEquals(0.4f, factory.audible.sumOf { it.volume.toDouble() }.toFloat(), 0.02f)
        player.setDucked(true)
        assertEquals(0.1f, factory.audible.sumOf { it.volume.toDouble() }.toFloat(), 0.02f)
        player.setVolume(0.03f)
        assertEquals(0.03f, factory.audible.sumOf { it.volume.toDouble() }.toFloat(), 0.01f)
        advanceTimeBy(800); runCurrent()
        assertEquals(RailAmbienceClip.WINDOW_RAIN, factory.audible.single().clip)
        player.select(RailAmbienceClip.WINDOW_RAIN)
        runCurrent()
        assertEquals(2, factory.voices.size)
        player.close()
        assertTrue(factory.live.isEmpty())
    }

    @Test
    fun rapidReversalAndNewContextNeverCreateAThirdPlayingVoice() = runTest {
        val factory = Factory()
        val player = RailAmbienceController(this, factory, crossfadeMs = 800)
        player.setPlaying(true)
        runCurrent()
        player.select(RailAmbienceClip.DOWNPOUR)
        runCurrent()
        advanceTimeBy(320); runCurrent()
        player.select(RailAmbienceClip.DAY)
        advanceTimeBy(400); runCurrent()
        assertEquals(RailAmbienceClip.DAY, factory.audible.single().clip)
        player.select(RailAmbienceClip.THUNDER)
        runCurrent()
        advanceTimeBy(120); runCurrent()
        player.select(RailAmbienceClip.STATION)
        repeat(60) {
            advanceTimeBy(40); runCurrent()
            assertTrue("never overlap more than two full mixes", factory.live.size <= 2)
        }
        assertEquals(RailAmbienceClip.STATION, factory.audible.single().clip)
        player.close()
    }

    @Test
    fun pauseDisableStopAndPreparationCancellationLeaveNoAudibleVoice() = runTest {
        val factory = Factory()
        val player = RailAmbienceController(this, factory, crossfadeMs = 800)
        player.setPlaying(true)
        runCurrent()
        player.select(RailAmbienceClip.NIGHT)
        runCurrent()
        advanceTimeBy(160); runCurrent()
        player.setPlaying(false)
        assertTrue(factory.audible.isEmpty())
        assertTrue(factory.live.size <= 1)
        player.select(RailAmbienceClip.SNOW_WIND)
        player.setPlaying(true)
        runCurrent()
        assertEquals(RailAmbienceClip.SNOW_WIND, factory.audible.single().clip)
        factory.prepareDelay = 500
        player.select(RailAmbienceClip.TUNNEL)
        runCurrent()
        player.setPlaying(false)
        advanceTimeBy(1000); runCurrent()
        assertTrue(factory.audible.isEmpty())
        player.close()
        assertTrue(factory.live.isEmpty())
    }

    @Test
    fun unreadableNewAssetKeepsExistingMixWithoutRestartingOrLoopingRetries() = runTest {
        val factory = Factory()
        val player = RailAmbienceController(this, factory)
        player.setPlaying(true)
        runCurrent()
        factory.failure = RailAmbienceClip.TUNNEL
        player.select(RailAmbienceClip.TUNNEL)
        runCurrent()
        assertEquals(RailAmbienceClip.DAY, factory.audible.single().clip)
        player.select(RailAmbienceClip.STATION)
        runCurrent()
        advanceTimeBy(1400); runCurrent()
        assertEquals(RailAmbienceClip.STATION, factory.audible.single().clip)
        player.close()
    }
}
