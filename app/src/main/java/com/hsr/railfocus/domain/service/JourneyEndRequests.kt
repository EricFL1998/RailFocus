package com.hsr.railfocus.domain.service

import androidx.annotation.MainThread
import javax.inject.Inject
import javax.inject.Singleton

/** A finish already saved by the service. The live screen only needs to show the ticket. */
data class SavedJourneyEnd(
    val journeyId: String,
    val elapsedSeconds: Int,
    val delayMinutes: Int,
    val alighting: JourneyTimerService.OpenEndedCompletionResult?,
)

@MainThread
@Singleton
class JourneyEndRequests @Inject constructor() {
    private var handler: ((SavedJourneyEnd) -> Boolean)? = null

    fun bind(onEnd: (SavedJourneyEnd) -> Boolean): AutoCloseable {
        handler = onEnd
        return AutoCloseable { if (handler === onEnd) handler = null }
    }

    fun dispatch(end: SavedJourneyEnd): Boolean = handler?.invoke(end) == true
}
