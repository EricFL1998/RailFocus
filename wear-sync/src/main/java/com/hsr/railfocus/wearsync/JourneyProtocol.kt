package com.hsr.railfocus.wearsync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object JourneyProtocol {
    const val PHONE_CAPABILITY = "rail_focus_phone_v1"
    const val DATA_PATH = "/railfocus/v1/journey"
    const val REQUEST_PATH = "/railfocus/v1/request"
    const val ARRIVAL_DISPLAY_MS = 5 * 60_000L

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(snapshot: JourneySnapshot) = json.encodeToString(snapshot).encodeToByteArray()
    fun encode(request: JourneyRequest) = json.encodeToString(request).encodeToByteArray()

    fun snapshot(bytes: ByteArray?): JourneySnapshot? = decode<JourneySnapshot>(bytes)
    fun request(bytes: ByteArray?): JourneyRequest? = decode<JourneyRequest>(bytes)

    private inline fun <reified T> decode(bytes: ByteArray?): T? {
        if (bytes == null || bytes.size !in 1..8192) return null
        return try {
            json.decodeFromString<T>(bytes.decodeToString())
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

@Serializable
enum class Phase { IDLE, RUNNING, PAUSED, ARRIVED }

/** Phone wall time anchors a watch-local timer. A zero duration denotes Just Go. */
@Serializable
data class JourneySnapshot(
    val atMillis: Long,
    val phase: Phase,
    val controlId: String = "",
    val elapsedSec: Int = 0,
    val durationSec: Int = 0,
    val origin: String = "",
    val destination: String = "",
    val nextStation: String = "",
    val stoppedAt: String = "",
    // Relative to elapsedSec, so a pause never shifts the start of a leg.
    val legStartElapsedSec: Int = 0,
    val legDurationSec: Int = 0,
    // Older phones cannot process terminal actions.
    val canEnd: Boolean = false,
) {
    init {
        require(atMillis > 0 && elapsedSec >= 0 && durationSec >= 0)
        require(durationSec == 0 || elapsedSec <= durationSec)
        require(legStartElapsedSec >= 0 && legDurationSec >= 0)
        require(!active || controlId.isNotBlank())
    }

    val active: Boolean get() = phase == Phase.RUNNING || phase == Phase.PAUSED
    val openEnded: Boolean get() = durationSec == 0
    val endAction: Action? get() = when {
        !active || !canEnd -> null
        openEnded && stoppedAt.isNotBlank() -> Action.ALIGHT
        else -> Action.CANCEL
    }

    fun elapsedAt(nowMillis: Long): Int {
        val delta = if (phase == Phase.RUNNING) (nowMillis - atMillis).coerceAtLeast(0) / 1000 else 0L
        return (elapsedSec + delta).coerceAtMost(if (openEnded) Int.MAX_VALUE.toLong() else durationSec.toLong()).toInt()
    }
}

@Serializable
enum class Action { REFRESH, PAUSE, RESUME, CANCEL, ALIGHT }

@Serializable
data class JourneyRequest(val action: Action, val controlId: String = "") {
    // The phone rotates the token on each transition, including pause → resume.
    fun canControl(snapshot: JourneySnapshot): Boolean =
        snapshot.active && controlId == snapshot.controlId && when (action) {
            Action.PAUSE -> snapshot.phase == Phase.RUNNING
            Action.RESUME -> snapshot.phase == Phase.PAUSED
            Action.CANCEL, Action.ALIGHT -> action == snapshot.endAction
            Action.REFRESH -> false
        }
}
