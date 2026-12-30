package com.hsr.railfocus.domain.model

/** 同车动画和公开气泡共用一个固定类别。 */
enum class PassengerActivity(
    val code: String,
    val label: String,
) {
    CODE("code", "编程"),
    VIDEO("video", "看视频"),
    GAME("game", "玩游戏"),
    LEARN("learn", "学习"),
    WORK("work", "工作"),
    READ("read", "阅读"),
    RESEARCH("research", "研究"),
    WRITE("write", "写作"),
    MUSIC("music", "听音乐"),
    DRAW("draw", "画画"),
    DRINK("drink", "喝饮料"),
    EAT("eat", "用餐"),
    PHONE("phone", "刷手机"),
    NAP("nap", "小睡"),
    OTHER("other", "其他"),
    ;

    companion object {
        fun fromCode(raw: String?): PassengerActivity {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.code == normalized } ?: OTHER
        }
    }
}

/**
 * 同车匹配层级（与服务端严格对齐，诚实展示匹配范围）。
 */
enum class MatchScope(val wire: String) {
    SEGMENT("segment"),
    LINE("line"),
    SOLO("solo"),
    NATIONWIDE("nationwide"),
    ;

    companion object {
        fun fromWire(raw: String?): MatchScope = when (raw?.trim()?.lowercase()) {
            "segment" -> SEGMENT
            "solo" -> SOLO
            "line" -> LINE
            else -> NATIONWIDE
        }
    }
}

enum class PassengerSeatClass(val code: String) {
    SECOND("second"),
    FIRST("first"),
    SPECIAL("special"),
}

/**
 * 同车厢在线旅客摘要（仅包含匿名形象、安全活动码与起终点，无隐私信息）。
 */
data class PassengerPeer(
    val sessionId: String,
    val activity: PassengerActivity,
    val avatarSeed: Int,
    val startStationId: String,
    val endStationId: String,
    val isSelf: Boolean,
    val seatClass: PassengerSeatClass = PassengerSeatClass.SECOND,
    // Only populated for authenticated, mutually confirmed room members.
    val groupNickname: String? = null,
    val assignedSeat: String? = null,
)

/** 上车到下车期间全车去重同行人数，不含本人。头像仅取自同席别旅客。 */
data class JourneyCompanions(
    val count: Int,
    val avatarSeeds: List<Int>,
)

/** 服务端返回的同车同步快照。 */
data class TrainRoomSnapshot(
    val serverTimeMs: Long,
    val nextPollSec: Int,
    val scope: MatchScope,
    val scopeLabel: String,
    val totalCount: Int,
    val peerCount: Int,
    val segmentCount: Int,
    val nationwideCount: Int,
    val activityCounts: Map<PassengerActivity, Int>,
    val peers: List<PassengerPeer>,
    val revision: Long = 0L,
    val journeyPeerCount: Int? = null,
)

/**
 * 本地比对两次快照得出的真实上/下车动态事件（携带具体角色用于车门进出动画）。
 */
sealed interface PassengerDeltaEvent {
    val atMs: Long

    data class Exchanged(
        val boarded: List<PassengerPeer>,
        val alighted: List<PassengerPeer>,
        override val atMs: Long,
    ) : PassengerDeltaEvent

    data class Boarded(
        val peers: List<PassengerPeer>,
        override val atMs: Long,
    ) : PassengerDeltaEvent {
        val count: Int get() = peers.size
    }

    data class Alighted(
        val peers: List<PassengerPeer>,
        override val atMs: Long,
    ) : PassengerDeltaEvent {
        val count: Int get() = peers.size
    }
}

/**
 * 专注页同车同步 UI 状态机。
 */
sealed interface PassengerSyncState {
    /** 用户在设置中关闭了同车同步 */
    data object Disabled : PassengerSyncState

    /** 未登录：需登录账号方可查看同车人数与车厢人群泡泡 */
    data object RequiresLogin : PassengerSyncState

    /** 已登录且已开启，正在发起首次上车同步 */
    data object Connecting : PassengerSyncState

    /** 已同步，持有真实同车快照 */
    data class Active(
        val snapshot: TrainRoomSnapshot,
        val latestDelta: PassengerDeltaEvent? = null,
        val isStale: Boolean = false,
    ) : PassengerSyncState

    /** 服务端暂不可达，不影响本地专注计时 */
    data class Offline(
        val lastSnapshot: TrainRoomSnapshot? = null,
    ) : PassengerSyncState
}
