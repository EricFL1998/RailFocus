package com.hsr.railfocus.data.remote.nearby

import com.hsr.railfocus.domain.model.PathResult
import kotlinx.serialization.Serializable

/** Public, authorized room data only. Never add private ticket or journal fields here. */
@Serializable
data class NearbyRoomSnapshot(
    val journeyCode: String,
    val state: String,
    val isHost: Boolean,
    val memberCount: Int,
    val revision: Long,
    val serverTimeMs: Long,
    val expiresAtMs: Long,
    val route: PathResult? = null,
    val position: NearbyRoomPosition? = null,
    val positionAtMs: Long? = null,
    val startAtMs: Long? = null,
    val members: List<NearbyRoomMember> = emptyList(),
) {
    val isStarted: Boolean get() = state == "started"
    /** The wire's "ready" state means route selected, not that all members are ready. */
    val hasSelectedRoute: Boolean get() = route != null && state in setOf("ready", "started")
    val isGroup: Boolean get() = members.isNotEmpty()
    val allMembersReady: Boolean get() =
        members.size == memberCount && members.isNotEmpty() &&
            members.all { it.ready && it.hasSeat } &&
            members.map { it.carriageNumber to it.seatNumber }.distinct().size == members.size
    /** A reduced-to-one or legacy room may still depart solo, as the server permits. */
    val canStartGroup: Boolean get() =
        isHost && hasSelectedRoute && !isStarted && (memberCount == 1 || allMembersReady)
}

@Serializable
data class NearbyRoomPosition(
    val carriageNumber: String? = null,
    val seatNumber: String? = null,
    val currentSegmentIndex: Int? = null,
    val progressInSegment: Double? = null,
    val isDwelling: Boolean = false,
)

@Serializable
data class NearbyRoomMember(
    val uid: Long,
    val nickname: String,
    val avatarSeed: Int,
    val isHost: Boolean,
    val ready: Boolean,
    val carriageNumber: String? = null,
    val seatNumber: String? = null,
) {
    val hasSeat: Boolean get() = !carriageNumber.isNullOrBlank() && !seatNumber.isNullOrBlank()
}

/** Keep a challenge in memory only; redact token from accidental debug formatting. */
@Serializable
data class NearbyChallenge(
    val token: String,
    val expiresAtMs: Long,
    val uid: Long,
    val nickname: String,
    val avatarSeed: Int,
) {
    override fun toString(): String = "NearbyChallenge(expiresAtMs=$expiresAtMs, uid=$uid, token=<redacted>)"
}

@Serializable
data class NearbyPeer(
    val uid: Long,
    val nickname: String,
    val avatarSeed: Int,
    val role: String,
)

/** HTTPS-trusted identity to show before explicitly confirming a BLE exchange. */
@Serializable
data class NearbyPreview(
    val peer: NearbyPeer,
    val journeyCode: String,
    val route: PathResult? = null,
    val memberCount: Int,
    val capacity: Int,
)

@Serializable
data class NearbyConfirmation(
    val status: String,
    val room: NearbyRoomSnapshot? = null,
) {
    val isPending: Boolean get() = status == "pending"
    val isMatched: Boolean get() = status == "matched" && room != null
}

@Serializable
data class NearbyFriend(
    val uid: Long,
    val nickname: String,
    val avatarSeed: Int,
    val status: String,
    val nearbyVerified: Boolean = false,
    val activity: NearbyFriendActivity? = null,
) {
    val canInvite: Boolean get() = status == "friend" && nearbyVerified
}

@Serializable
data class NearbyFriendActivity(
    val activityCode: String,
    val expiresAtMs: Long,
)

@Serializable
data class NearbyInvitation(
    val inviteId: String,
    val uid: Long,
    val nickname: String,
    val avatarSeed: Int,
    val createdAtMs: Long,
    val expiresAtMs: Long,
)

@Serializable
data class NearbyOk(val ok: Boolean)

sealed interface NearbyApiResult<out T> {
    data class Success<T>(val data: T) : NearbyApiResult<T>
    /** HTTP 204 from state/waitRevision means keep the last authoritative snapshot. */
    data object Unchanged : NearbyApiResult<Nothing>
    data object Unauthorized : NearbyApiResult<Nothing>
    data class RateLimited(val retryAfterSec: Long) : NearbyApiResult<Nothing>
    data class Failure(val code: String, val statusCode: Int? = null) : NearbyApiResult<Nothing>
}
