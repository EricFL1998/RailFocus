package com.hsr.railfocus.service

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusTimerNotificationTest {

    @After
    fun tearDown() {
        FocusTimerService.isAppInForeground = false
    }

    @Test
    fun channelIdsMigrateAwayFromLegacyLowImportanceChannel() {
        assertNotEquals(FocusTimerService.LEGACY_CHANNEL_ID, FocusTimerService.CHANNEL_ID)
        assertNotEquals(FocusTimerService.LEGACY_CHANNEL_ID, FocusTimerService.CHANNEL_ID_COMPLETED)
        assertNotEquals(FocusTimerService.CHANNEL_ID, FocusTimerService.CHANNEL_ID_COMPLETED)
    }

    @Test
    fun isUserViewingAppIsFalseOnLockScreenOrScreenOffOrBackground() {
        assertTrue(FocusTimerService.isUserViewingApp(inForeground = true, isInteractive = true, isKeyguardLocked = false))
        assertFalse(FocusTimerService.isUserViewingApp(inForeground = true, isInteractive = true, isKeyguardLocked = true))
        assertFalse(FocusTimerService.isUserViewingApp(inForeground = true, isInteractive = false, isKeyguardLocked = false))
        assertFalse(FocusTimerService.isUserViewingApp(inForeground = false, isInteractive = true, isKeyguardLocked = false))
    }

    @Test
    fun contextViewingCheckTreatsLockedScreenAsNotViewingApp() {
        val power = mockk<PowerManager>()
        val keyguard = mockk<KeyguardManager>()
        val context = mockk<Context>()
        every { context.getSystemService(PowerManager::class.java) } returns power
        every { context.getSystemService(KeyguardManager::class.java) } returns keyguard

        FocusTimerService.isAppInForeground = true
        every { power.isInteractive } returns true
        every { keyguard.isKeyguardLocked } returns true
        assertFalse(FocusTimerService.isUserViewingApp(context))

        every { keyguard.isKeyguardLocked } returns false
        assertTrue(FocusTimerService.isUserViewingApp(context))

        FocusTimerService.isAppInForeground = false
        assertFalse(FocusTimerService.isUserViewingApp(context))
    }
}
