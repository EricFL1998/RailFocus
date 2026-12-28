package com.hsr.railfocus.data.remote.presence

import com.hsr.railfocus.data.remote.BackendHttpClient
import com.hsr.railfocus.domain.model.FocusName
import com.hsr.railfocus.domain.model.MatchScope
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerActivityMapper
import com.hsr.railfocus.domain.model.PassengerBubble
import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.domain.model.TrainRoomSnapshot
import com.hsr.railfocus.util.appJson
import com.hsr.railfocus.domain.model.PassengerSeatClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class PresenceBubbleWire(
    val kind: String = "",
    val payload: String = "",
    val expiresAtMs: Long = 0L,
)

@Serializable
data class PresenceSyncRequest(
    val action: String,
    val sessionId: String,
    val clientHash: String = "",
    val segmentKey: String,
    val lineKey: String,
    val startStationId: String,
    val endStationId: String,
    val activityCode: String,
    val avatarSeed: Int,
    val seatClass: String = PassengerSeatClass.SECOND.code,
    val focusName: String = "",
    val peerCursor: String = "",
    val waitRevision: Long = 0,
    val includePeers: Boolean = true,
    val bubble: PresenceBubbleWire? = null,
)

@Serializable
private data class PresencePeerWire(
    val sessionId: String = "",
    val activityCode: String = "other",
    val avatarSeed: Int = 0,
    val startStationId: String = "",
    val endStationId: String = "",
    val isSelf: Boolean = false,
    val focusName: String = "",
    val seatClass: String = "",
    val bubble: PresenceBubbleWire? = null,
)

@Serializable
private data class PresenceSyncResponseWire(
    val serverTimeMs: Long = 0L,
    val nextPollSec: Int = 45,
    val scope: String = "nationwide",
    val scopeLabel: String = "",
    val totalCount: Int = 0,
    val seatClass: String = "",
    val coachCount: Int = 0,
    val revision: Long = 0,
    val nextPeerCursor: String = "",
    val peerCount: Int = 0,
    val journeyPeerCount: Int? = null,
    val segmentCount: Int = 0,
    val nationwideCount: Int = 0,
    val activityCounts: Map<String, Int> = emptyMap(),
    val peers: List<PresencePeerWire> = emptyList(),
)

@Serializable
private data class PresenceAlightRequest(
    val sessionId: String,
)

@Serializable
private data class PresenceAlightResponse(val ok: Boolean, val journeyPeerCount: Int? = null)

sealed interface PresenceApiResult<out T> {
    data class Success<T>(val data: T) : PresenceApiResult<T>
    data object Unchanged : PresenceApiResult<Nothing>
    data object Unauthorized : PresenceApiResult<Nothing>
    data class RateLimited(val retryAfterSec: Int = 60) : PresenceApiResult<Nothing>
    data class Failure(val code: String) : PresenceApiResult<Nothing>
}

interface PassengerSyncGateway {
    suspend fun sync(accessToken: String, request: PresenceSyncRequest): PresenceApiResult<TrainRoomSnapshot>
    /** 下车时由服务器确认的本次去重同行人数，旧服务或无有效回执时为空。 */
    suspend fun alight(accessToken: String, sessionId: String): Int?
}

/**
 * 异步同车乘客同步 HTTP 客户端（强制 Bearer JWT 鉴权，零重型依赖）。
 */
@Singleton
class PassengerSyncApi @Inject constructor(
    private val http: BackendHttpClient,
) : PassengerSyncGateway {

    override suspend fun sync(
        accessToken: String,
        request: PresenceSyncRequest,
    ): PresenceApiResult<TrainRoomSnapshot> {
        return try {
            var page = request
            var first: PresenceSyncResponseWire? = null
            val members = linkedMapOf<String, PresencePeerWire>()
            val cursors = mutableSetOf<String>()
            do {
                val resp = http.request(
                    method = "POST",
                    path = "/v1/presence/sync",
                    jsonBody = appJson.encodeToString(page),
                    bearerToken = accessToken,
                    timeoutMs = if (page.waitRevision > 0) 10_000 else 8_000,
                )
                when (resp.statusCode) {
                    204 -> return PresenceApiResult.Unchanged
                    401 -> return PresenceApiResult.Unauthorized
                    429 -> return PresenceApiResult.RateLimited()
                    200 -> Unit
                    else -> return PresenceApiResult.Failure(http.parseErrorCode(resp.body, resp.statusCode))
                }
                val wire = appJson.decodeFromString<PresenceSyncResponseWire>(resp.body)
                if (first == null) first = wire
                // 翻页期间有人上下车时，丢弃整批，防止把缺页误播为下车。
                if (wire.revision != first.revision || wire.seatClass != first.seatClass ||
                    (wire.seatClass.isNotEmpty() && wire.seatClass != request.seatClass)
                ) return PresenceApiResult.Failure("snapshot_changed")
                wire.peers.associateByTo(members) { it.sessionId }
                val next = wire.nextPeerCursor
                if (next.isEmpty()) break
                if (!cursors.add(next) || members.size >= wire.coachCount) {
                    return PresenceApiResult.Failure("invalid_cursor")
                }
                if (cursors.size > 1) delay(1_050L)
                page = request.copy(peerCursor = next, waitRevision = 0L)
            } while (true)
            val snapshot = checkNotNull(first)
            if (request.includePeers && snapshot.coachCount > 0 && snapshot.coachCount != members.size) {
                return PresenceApiResult.Failure("snapshot_changed")
            }
            val coach = PassengerSeatClass.entries.first { it.code == request.seatClass }
            val visible = members.values.filter {
                it.seatClass == coach.code || (it.seatClass.isEmpty() && (it.isSelf || coach == PassengerSeatClass.SECOND))
            }
            PresenceApiResult.Success(snapshot.copy(peers = visible).toDomain(coach, request.activityCode))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            PresenceApiResult.Failure("network_error")
        }
    }

    override suspend fun alight(accessToken: String, sessionId: String): Int? {
        return try {
            val resp = http.request(
                method = "POST",
                path = "/v1/presence/alight",
                jsonBody = appJson.encodeToString(PresenceAlightRequest(sessionId)),
                bearerToken = accessToken,
                timeoutMs = 5_000,
            )
            if (resp.statusCode !in 200..299) return null
            val receipt = appJson.decodeFromString<PresenceAlightResponse>(resp.body)
            receipt.journeyPeerCount?.takeIf { receipt.ok && it >= 0 }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun PresenceSyncResponseWire.toDomain(coach: PassengerSeatClass, ownCode: String): TrainRoomSnapshot {
        val mappedCounts = linkedMapOf<PassengerActivity, Int>()
        for ((k, v) in activityCounts) {
            if (v > 0) {
                val act = PassengerActivity.fromCode(k)
                mappedCounts[act] = (mappedCounts[act] ?: 0) + v
            }
        }
        return TrainRoomSnapshot(
            serverTimeMs = serverTimeMs,
            revision = revision,
            nextPollSec = nextPollSec.coerceIn(30, 120),
            scope = MatchScope.fromWire(scope),
            scopeLabel = scopeLabel,
            totalCount = totalCount.coerceAtLeast(0),
            peerCount = peerCount.coerceAtLeast(0),
            journeyPeerCount = journeyPeerCount?.takeIf { it >= 0 },
            segmentCount = segmentCount.coerceAtLeast(0),
            nationwideCount = nationwideCount.coerceAtLeast(0),
            activityCounts = mappedCounts,
            peers = peers.map { p ->
                val name = FocusName.forBubble(p.focusName)
                // 旧服务会把新动作回写成 other。本人的图标匹配结果保留，同行者只用已有短名补全。
                val reported = PassengerActivity.fromCode(p.activityCode)
                val activity = when {
                    reported != PassengerActivity.OTHER -> reported
                    p.isSelf -> PassengerActivity.fromCode(ownCode)
                    else -> PassengerActivityMapper.fromName(name) ?: PassengerActivity.OTHER
                }
                PassengerPeer(
                    sessionId = p.sessionId,
                    activity = activity,
                    avatarSeed = p.avatarSeed,
                    startStationId = p.startStationId,
                    endStationId = p.endStationId,
                    isSelf = p.isSelf,
                    seatClass = coach,
                    focusName = name,
                    bubble = p.bubble?.takeIf { it.payload.isNotBlank() }?.let { b ->
                        PassengerBubble(
                            kind = b.kind,
                            payload = b.payload,
                            expiresAtMs = b.expiresAtMs,
                        )
                    },
                )
            },
        )
    }
}
