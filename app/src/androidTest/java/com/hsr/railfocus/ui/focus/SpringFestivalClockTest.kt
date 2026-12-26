package com.hsr.railfocus.ui.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SpringFestivalClockTest {
    @get:Rule val compose = createComposeRule()

    // 只给本测试的接收器发送事件，不改设备时钟或时区。
    private class ClockContext(base: Context) : ContextWrapper(base), LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
        var observer: BroadcastReceiver? = null
        private lateinit var changes: IntentFilter

        override fun registerReceiver(
            receiver: BroadcastReceiver?, filter: IntentFilter, broadcastPermission: String?,
            scheduler: Handler?, flags: Int,
        ): Intent? {
            check(observer == null)
            observer = receiver
            changes = filter
            return null
        }

        override fun registerReceiver(
            receiver: BroadcastReceiver?, filter: IntentFilter, broadcastPermission: String?, scheduler: Handler?,
        ) = registerReceiver(receiver, filter, broadcastPermission, scheduler, 0)

        override fun unregisterReceiver(receiver: BroadcastReceiver) {
            check(observer === receiver)
            observer = null
        }

        fun signal(action: String) {
            assertTrue(changes.hasAction(action))
            checkNotNull(observer).onReceive(this, Intent(action))
        }
    }

    @Test
    fun synchronizesAtMidnightAfterClockChangesAndOnResume() {
        val context = compose.runOnUiThread {
            ClockContext(InstrumentationRegistry.getInstrumentation().targetContext).apply {
                lifecycle.currentState = Lifecycle.State.RESUMED
            }
        }
        var time = Instant.parse("2027-02-04T15:59:59Z")
        var active: SpringZodiac? = null
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context, LocalLifecycleOwner provides context) {
                val decorate = rememberSpringFestival { time }
                SideEffect { active = decorate }
            }
        }
        fun expect(value: Boolean) = compose.runOnIdle {
            assertEquals(time.toString(), if (value) SpringZodiac.GOAT else null, active)
        }
        fun change(to: String, action: String) = compose.runOnIdle {
            time = Instant.parse(to)
            context.signal(action)
        }
        expect(false)
        change("2027-02-04T16:00:00Z", Intent.ACTION_TIME_TICK)
        expect(true)
        change("2027-02-04T16:01:00Z", Intent.ACTION_TIMEZONE_CHANGED)
        expect(true)
        change("2027-02-04T15:00:00Z", Intent.ACTION_TIME_CHANGED)
        expect(false)
        change("2027-02-20T15:59:59Z", Intent.ACTION_DATE_CHANGED)
        expect(true)
        compose.runOnIdle { context.lifecycle.currentState = Lifecycle.State.STARTED }
        compose.runOnIdle {
            assertNull(context.observer)
            time = Instant.parse("2027-02-20T16:00:00Z")
            context.lifecycle.currentState = Lifecycle.State.RESUMED
        }
        expect(false)
    }
}
