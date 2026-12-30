package com.hsr.railfocus.data.remote.nearby

import com.hsr.railfocus.data.remote.BackendHttpClient
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.util.appJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Existing private account API origin + Bearer authentication. Unlike anonymous
 * carriage presence this API only returns authorized room/public companion data.
 * No implicit retries: callers decide when to refresh CAS revisions, poll or
 * cancel challenges. No challenge/proof/authorization material is logged.
 */
@Singleton
class NearbyRoomApi @Inject constructor(private val http: BackendHttpClient) {

    suspend fun create(accessToken: String, journeyId: String): NearbyApiResult<NearbyRoomSnapshot> =
        post(accessToken, "rooms/create", buildJsonObject { put("journeyId", journeyId) })

    suspend fun select(
        accessToken: String,
        journeyCode: String,
        baseRevision: Long,
        route: PathResult,
        position: NearbyRoomPosition,
    ): NearbyApiResult<NearbyRoomSnapshot> = post(accessToken, "rooms/select", roomBody(journeyCode, baseRevision) {
        // PathResult has the exact existing allowlisted route schema. Station IDs,
        // ordered edges and actual railway snapshots are not reconstructed or guessed.
        put("route", appJson.encodeToJsonElement(PathResult.serializer(), route))
        put("position", positionBody(position))
    })

    suspend fun position(
        accessToken: String,
        journeyCode: String,
        baseRevision: Long,
        position: NearbyRoomPosition,
    ): NearbyApiResult<NearbyRoomSnapshot> = post(accessToken, "rooms/position", roomBody(journeyCode, baseRevision) {
        put("position", positionBody(position))
    })

    suspend fun challenge(
        accessToken: String,
        role: String,
        journeyCode: String? = null,
    ): NearbyApiResult<NearbyChallenge> {
        if (role !in setOf("host", "guest") ||
            (role == "host" && journeyCode.isNullOrBlank()) ||
            (role == "guest" && journeyCode != null)
        ) return NearbyApiResult.Failure("invalid_request", 400)
        return post(accessToken, "rooms/nearby/challenge", buildJsonObject {
            put("role", role)
            if (journeyCode != null) put("journeyCode", journeyCode)
        })
    }

    suspend fun preview(accessToken: String, token: String, peerToken: String): NearbyApiResult<NearbyPreview> =
        post(accessToken, "rooms/nearby/preview", buildJsonObject {
            put("token", token)
            put("peerToken", peerToken)
        })

    suspend fun confirm(
        accessToken: String,
        token: String,
        peerToken: String,
        proof: String,
    ): NearbyApiResult<NearbyConfirmation> = post(accessToken, "rooms/nearby/confirm", buildJsonObject {
        put("token", token)
        put("peerToken", peerToken)
        put("proof", proof)
    })

    suspend fun cancel(accessToken: String, token: String): NearbyApiResult<NearbyOk> =
        post(accessToken, "rooms/nearby/cancel", buildJsonObject { put("token", token) })

    suspend fun seat(
        accessToken: String,
        journeyCode: String,
        baseRevision: Long,
        uid: Long,
        carriageNumber: String,
        seatNumber: String,
    ): NearbyApiResult<NearbyRoomSnapshot> = post(accessToken, "rooms/seat", roomBody(journeyCode, baseRevision) {
        put("uid", uid)
        // Empty strings must be sent, not omitted, to clear both assigned fields.
        put("carriageNumber", carriageNumber)
        put("seatNumber", seatNumber)
    })

    suspend fun ready(accessToken: String, journeyCode: String, baseRevision: Long, ready: Boolean):
        NearbyApiResult<NearbyRoomSnapshot> = post(accessToken, "rooms/ready", roomBody(journeyCode, baseRevision) {
        put("ready", ready)
    })

    suspend fun start(accessToken: String, journeyCode: String, baseRevision: Long):
        NearbyApiResult<NearbyRoomSnapshot> = post(accessToken, "rooms/start", roomBody(journeyCode, baseRevision))

    suspend fun state(accessToken: String, journeyCode: String, waitRevision: Long = 0):
        NearbyApiResult<NearbyRoomSnapshot> = post(accessToken, "rooms/state", roomBody(journeyCode) {
        if (waitRevision != 0L) put("waitRevision", waitRevision)
    }, allowUnchanged = true, timeoutMs = if (waitRevision > 0) 12_000 else 10_000)

    /** Recovery only; the server never allows a new member to join via code. */
    suspend fun join(accessToken: String, journeyCode: String):
        NearbyApiResult<NearbyRoomSnapshot> = post(accessToken, "rooms/join", roomBody(journeyCode))

    suspend fun leave(accessToken: String, journeyCode: String): NearbyApiResult<NearbyOk> =
        post(accessToken, "rooms/leave", roomBody(journeyCode))

    suspend fun close(accessToken: String, journeyCode: String): NearbyApiResult<NearbyOk> =
        post(accessToken, "rooms/close", roomBody(journeyCode))

    suspend fun kick(accessToken: String, journeyCode: String, baseRevision: Long, uid: Long):
        NearbyApiResult<NearbyRoomSnapshot> = post(accessToken, "rooms/kick", roomBody(journeyCode, baseRevision) {
        put("uid", uid)
    })

    suspend fun friends(accessToken: String): NearbyApiResult<List<NearbyFriend>> =
        post<FriendList>(accessToken, "friends/list", emptyBody()).map { it.items }

    suspend fun remove(accessToken: String, uid: Long): NearbyApiResult<NearbyOk> =
        post(accessToken, "friends/remove", buildJsonObject { put("uid", uid) })

    suspend fun invite(accessToken: String, journeyCode: String, uid: Long): NearbyApiResult<NearbyOk> =
        post(accessToken, "rooms/invite", roomBody(journeyCode) { put("uid", uid) })

    suspend fun invitations(accessToken: String): NearbyApiResult<List<NearbyInvitation>> =
        post<InvitationList>(accessToken, "rooms/invitations", emptyBody()).map { it.items }

    suspend fun acceptInvitation(accessToken: String, inviteId: String): NearbyApiResult<NearbyRoomSnapshot> =
        post(accessToken, "rooms/respond", responseBody(inviteId, true))

    suspend fun declineInvitation(accessToken: String, inviteId: String): NearbyApiResult<NearbyOk> =
        post(accessToken, "rooms/respond", responseBody(inviteId, false))

    @Serializable private data class FriendList(val items: List<NearbyFriend>)
    @Serializable private data class InvitationList(val items: List<NearbyInvitation>)

    private suspend inline fun <reified T> post(
        accessToken: String,
        path: String,
        body: JsonObject,
        allowUnchanged: Boolean = false,
        timeoutMs: Int = BackendHttpClient.DEFAULT_TIMEOUT_MS,
    ): NearbyApiResult<T> {
        if (accessToken.isBlank()) return NearbyApiResult.Unauthorized
        return try {
            val response = http.request(
                method = "POST",
                path = "/v1/$path",
                jsonBody = appJson.encodeToString(body),
                bearerToken = accessToken,
                timeoutMs = timeoutMs,
            )
            when (response.statusCode) {
                204 -> if (allowUnchanged) NearbyApiResult.Unchanged else NearbyApiResult.Failure("empty_response", 204)
                401 -> NearbyApiResult.Unauthorized
                429 -> NearbyApiResult.RateLimited(response.retryAfterSeconds ?: 60L)
                in 200..299 -> {
                    val value = try {
                        appJson.decodeFromString<T>(response.body)
                    } catch (_: Exception) {
                        return NearbyApiResult.Failure("invalid_response", response.statusCode)
                    }
                    if (!validResponse(value)) NearbyApiResult.Failure("invalid_response", response.statusCode)
                    else NearbyApiResult.Success(value)
                }
                else -> NearbyApiResult.Failure(http.parseErrorCode(response.body, response.statusCode), response.statusCode)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            NearbyApiResult.Failure("network_error")
        }
    }

    private fun validResponse(value: Any?): Boolean = when (value) {
        is NearbyRoomSnapshot -> value.memberCount in 1..5 && value.journeyCode.isNotBlank() &&
            value.revision > 0 && value.state in setOf("waiting_host", "ready", "started") &&
            (value.members.isEmpty() || value.members.size == value.memberCount && value.members.map { it.uid }.distinct().size == value.members.size)
        is NearbyChallenge -> value.token.length == 64 && value.token.all { it in '0'..'9' || it in 'a'..'f' } &&
            value.uid > 0 && value.expiresAtMs > 0
        is NearbyPreview -> value.capacity == 5 && value.memberCount in 1..5 && value.peer.uid > 0 &&
            value.peer.role in setOf("host", "guest") && value.journeyCode.isNotBlank()
        is NearbyConfirmation -> (value.isPending && value.room == null) ||
            (value.isMatched && validResponse(value.room))
        is NearbyOk -> value.ok
        else -> true
    }

    private fun roomBody(
        journeyCode: String,
        baseRevision: Long? = null,
        extra: JsonObjectBuilder.() -> Unit = {},
    ): JsonObject = buildJsonObject {
        put("journeyCode", journeyCode)
        if (baseRevision != null) put("baseRevision", baseRevision)
        extra()
    }

    private fun positionBody(position: NearbyRoomPosition): JsonObject = buildJsonObject {
        position.carriageNumber?.let { put("carriageNumber", it) }
        position.seatNumber?.let { put("seatNumber", it) }
        position.currentSegmentIndex?.let { put("currentSegmentIndex", it) }
        position.progressInSegment?.let { put("progressInSegment", it) }
        if (position.isDwelling) put("isDwelling", true)
    }

    private fun responseBody(inviteId: String, accept: Boolean): JsonObject = buildJsonObject {
        put("inviteId", inviteId)
        put("accept", accept)
    }

    private fun emptyBody(): JsonObject = buildJsonObject {}

    private inline fun <T, R> NearbyApiResult<T>.map(transform: (T) -> R): NearbyApiResult<R> = when (this) {
        is NearbyApiResult.Success -> NearbyApiResult.Success(transform(data))
        NearbyApiResult.Unchanged -> NearbyApiResult.Unchanged
        NearbyApiResult.Unauthorized -> NearbyApiResult.Unauthorized
        is NearbyApiResult.RateLimited -> this
        is NearbyApiResult.Failure -> this
    }
}
