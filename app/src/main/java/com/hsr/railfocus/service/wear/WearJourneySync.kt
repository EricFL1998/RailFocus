package com.hsr.railfocus.service.wear

import android.content.Context
import androidx.annotation.MainThread
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.hsr.railfocus.domain.service.JourneyTimerService
import com.hsr.railfocus.wearsync.Action
import com.hsr.railfocus.wearsync.JourneyProtocol
import com.hsr.railfocus.wearsync.JourneyRequest
import com.hsr.railfocus.wearsync.JourneySnapshot
import com.hsr.railfocus.wearsync.Phase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** A single writer outlives the foreground service so its final update can still reach the watch. */
@Singleton
class WearJourneySync @Inject constructor(
    @ApplicationContext context: Context,
    private val finisher: WatchJourneyFinisher,
) {
    private val pending = Channel<JourneySnapshot>(Channel.CONFLATED)
    internal val session = WatchSession { pending.trySend(it) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    internal fun handle(request: JourneyRequest) = scope.async(Dispatchers.Main.immediate) {
        val snapshot = when (request.action) {
            Action.CANCEL, Action.ALIGHT -> finisher.finish(session, request)
            else -> session.handle(request)
        }
        JourneyProtocol.encode(snapshot)
    }

    init {
        scope.launch {
            for (snapshot in pending) {
                try {
                    val availability = GoogleApiAvailability.getInstance()
                    if (availability.isGooglePlayServicesAvailable(context) != ConnectionResult.SUCCESS) continue
                    val item = PutDataRequest.create(JourneyProtocol.DATA_PATH)
                        .setData(JourneyProtocol.encode(snapshot))
                        .setUrgent()
                    withTimeoutOrNull(10_000) { Wearable.getDataClient(context).putDataItem(item).await() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Wear is optional. The next change or foreground request refreshes the watch.
                }
            }
        }
    }
}

/** All timer reads and controls run on the same main thread as FocusTimerService. */
@MainThread
internal class WatchSession(
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val publish: (JourneySnapshot) -> Unit,
) {
    private var timer: JourneyTimerService? = null
    private var control: ((Action) -> Unit)? = null
    private var last: JourneySnapshot? = null
    private var token = ""
    var attachment = 0L
        private set

    fun attach(timer: JourneyTimerService, control: (Action) -> Unit) {
        attachment++
        this.timer = timer
        this.control = control
        last = null
        token = UUID.randomUUID().toString()
        update()
    }

    fun update(): JourneySnapshot {
        val previous = last
        val now = nowMillis()
        val snapshot = timer?.toWatchSnapshot(now, token)
        // stop() resets the phone timer as soon as completion has been recorded.
        if (previous?.phase == Phase.ARRIVED && snapshot?.active != true) {
            return if (now - previous.atMillis < JourneyProtocol.ARRIVAL_DISPLAY_MS) previous
            else JourneySnapshot(now, Phase.IDLE)
        }
        if (snapshot == null) return JourneySnapshot(now, Phase.IDLE)
        if (previous != null) {
            // A delayed cancellation or alight must not apply at a later stop.
            val changedStop = snapshot.openEnded &&
                (previous.stoppedAt != snapshot.stoppedAt || previous.legStartElapsedSec != snapshot.legStartElapsedSec)
            if (snapshot.active && (previous.phase != snapshot.phase || changedStop)) {
                token = UUID.randomUUID().toString()
            }
            // Ignore regular seconds, but correct an unexpected clock jump or timer drift.
            if (previous.copy(atMillis = now, elapsedSec = snapshot.elapsedSec) == snapshot &&
                abs(previous.elapsedAt(now) - snapshot.elapsedSec) <= 2
            ) return snapshot
        }
        val next = if (snapshot.active) snapshot.copy(controlId = token) else snapshot
        last = next
        publish(next)
        return next
    }

    fun handle(request: JourneyRequest): JourneySnapshot {
        val current = update()
        if (request.action != Action.PAUSE && request.action != Action.RESUME) return current
        if (!request.canControl(current)) return current
        control?.invoke(request.action)
        return update()
    }

    fun detach() {
        if (timer == null) return
        update()
        attachment++
        timer = null
        control = null
        if (last?.active == true) {
            last = JourneySnapshot(nowMillis(), Phase.IDLE).also(publish)
        }
    }
}
