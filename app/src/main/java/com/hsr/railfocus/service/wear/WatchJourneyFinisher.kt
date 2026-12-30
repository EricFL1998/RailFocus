package com.hsr.railfocus.service.wear

import androidx.annotation.MainThread
import com.hsr.railfocus.data.preferences.SavedLocation
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.data.repository.PassengerSyncCoordinator
import com.hsr.railfocus.domain.service.DestinationCalculator
import com.hsr.railfocus.domain.service.JourneyEndRequests
import com.hsr.railfocus.domain.service.JourneyTimerService
import com.hsr.railfocus.domain.service.SavedJourneyEnd
import com.hsr.railfocus.wearsync.Action
import com.hsr.railfocus.wearsync.JourneyRequest
import com.hsr.railfocus.wearsync.JourneySnapshot
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class WatchJourneyFinisher @Inject constructor(
    private val timer: JourneyTimerService,
    private val journeys: JourneyRepository,
    private val screen: JourneyEndRequests,
    private val passengers: PassengerSyncCoordinator,
    private val preferences: UserPreferencesRepository,
    private val destinations: DestinationCalculator,
) {
    private val endings = Mutex()

    @MainThread
    internal suspend fun finish(session: WatchSession, request: JourneyRequest): JourneySnapshot = endings.withLock {
        val initial = session.update()
        if (request.action != initial.endAction || !request.canControl(initial)) return initial
        val active = journeys.getActiveJourney() ?: return session.update()
        val alight = request.action == Action.ALIGHT
        val tier = if (alight) preferences.frequentFlyerState.first().tier.name else null
        // A station, pause or entire session could have changed during the database read.
        val current = session.update()
        val stations = timer.getCurrentPath()?.path.orEmpty()
        if (!request.canControl(current) || (active.plannedDurationMin == 0) != current.openEnded ||
            active.startStation.id != stations.firstOrNull()?.id ||
            (!current.openEnded && active.endStation.id != stations.lastOrNull()?.id)
        ) return current

        // The service may outlive the Activity. Save once in the application scope, then notify both
        // devices. Both transactions require ACTIVE, so a competing phone action can win safely.
        val attachment = session.attachment
        val result = if (alight) timer.prepareOpenEndedCompletion() ?: return current else null
        val end = SavedJourneyEnd(
            active.id, result?.elapsedSeconds ?: current.elapsedSec, result?.delayMinutes ?: timer.delayMinutes, result,
        )
        val minutes = (end.elapsedSeconds / 60).coerceAtLeast(if (alight) 1 else 0)
        val saved = if (result == null) {
            journeys.cancelJourney(active.id, minutes, end.delayMinutes)
        } else {
            journeys.completeJustGoJourney(
                active.id, result.endStation, result.completedPath, minutes, current.atMillis, end.delayMinutes, tier,
            )
        }
        if (!saved) return session.update()
        if (attachment == session.attachment && session.update().active) {
            if (result == null) timer.stop() else timer.applyOpenEndedCompletion(result)
            if (!screen.dispatch(end)) passengers.stopSession()
            session.update()
        }
        if (result != null) {
            destinations.clearCache()
            preferences.recordFocusMinutes(minutes)
            val station = result.endStation
            preferences.saveLastLocation(SavedLocation(station.lat, station.lng, station.id, station.name, station.city))
        }
        session.update()
    }
}
