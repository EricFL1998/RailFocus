package com.hsr.railfocus.ui.focus

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.domain.model.PassengerSeatClass
import com.hsr.railfocus.ui.components.SpiritPose
import java.util.PriorityQueue
import kotlin.random.Random

// 沿用选座页的车厢池、字母和过道分组。商务车票对应 1+2 的特等席。
internal val HsrCoachClass.seatClass: PassengerSeatClass
    get() = when (this) {
        HsrCoachClass.SECOND -> PassengerSeatClass.SECOND
        HsrCoachClass.FIRST -> PassengerSeatClass.FIRST
        HsrCoachClass.BUSINESS -> PassengerSeatClass.SPECIAL
    }

// 以道具区分动作，同一种道具切换用途时不用重新收放。
internal enum class PassengerItem(val onTable: Boolean, val packMs: Long) {
    LAPTOP(true, 560),
    NOTEBOOK(true, 820),
    DOCUMENTS(true, 820),
    BOOK(false, 560),
    PLAYER(false, 520),
    HANDHELD(false, 520),
    SKETCHPAD(true, 820),
    CUP(true, 840),
    BENTO(true, 880),
    PHONE(false, 520),
    NONE(false, 420),
    HEADPHONES(false, 360);

    fun visibleAt(tray: Float, packed: Float) =
        if (onTable) tray >= TRAY_UNFOLDED || packed > 0f else tray == 0f
}

internal val PassengerActivity.item: PassengerItem
    get() = when (this) {
        PassengerActivity.CODE, PassengerActivity.WORK -> PassengerItem.LAPTOP
        PassengerActivity.LEARN, PassengerActivity.WRITE, PassengerActivity.OTHER -> PassengerItem.NOTEBOOK
        PassengerActivity.RESEARCH -> PassengerItem.DOCUMENTS
        PassengerActivity.READ -> PassengerItem.BOOK
        PassengerActivity.VIDEO -> PassengerItem.PLAYER
        PassengerActivity.GAME -> PassengerItem.HANDHELD
        PassengerActivity.DRAW -> PassengerItem.SKETCHPAD
        PassengerActivity.DRINK -> PassengerItem.CUP
        PassengerActivity.EAT -> PassengerItem.BENTO
        PassengerActivity.PHONE -> PassengerItem.PHONE
        PassengerActivity.NAP -> PassengerItem.NONE
        PassengerActivity.MUSIC -> PassengerItem.HEADPHONES
    }

internal val PassengerActivity.usesLaptop: Boolean
    get() = item == PassengerItem.LAPTOP

internal val PassengerActivity.requiresUprightSeat: Boolean
    get() = item.onTable

/** 按乘客活动选择初始姿势，和画布上的座位下标、行驶方向及名单顺序无关。 */
internal fun HsrCoachClass.recliningPassengers(peers: List<PassengerPeer>): Set<String> {
    if (this != HsrCoachClass.BUSINESS || peers.isEmpty()) return emptySet()
    val reclining = mutableSetOf<String>()
    for (peer in peers) {
        if (peer.activity.requiresUprightSeat) continue
        if (peer.activity != PassengerActivity.GAME || peer.sessionId.hashCode() and 1 == 0) {
            reclining.add(peer.sessionId)
        }
    }
    // 同车旅客偏好相同时，给一位同行者换个姿势，保留本人的偏好。
    if (peers.size > 1 && (reclining.isEmpty() || reclining.size == peers.size)) {
        val other = peers.asSequence().filterNot { it.isSelf || it.activity.requiresUprightSeat }
            .minOfOrNull { it.sessionId } ?: return reclining
        if (reclining.isEmpty()) reclining.add(other) else reclining.remove(other)
    }
    return reclining
}

/** 只累计正常行车中的就座时间。每帧只看最早到期的一位，调节时才通知界面更新。 */
internal class BusinessSeatMotion(private val random: Random = Random.Default) {
    private data class Change(val id: String, val atMs: Long)

    private val pending = PriorityQueue<Change>(compareBy { it.atMs })
    private var nowMs = 0L
    private var availableAtMs = 0L
    var reclining by mutableStateOf(emptySet<String>())
        private set

    fun sync(peers: List<PassengerPeer>) {
        // 同一位乘客改为办公时，立即取消之前的调节计划，换回休闲活动再重新计时。
        val current = peers.asSequence().filterNot { it.activity.requiresUprightSeat }
            .mapTo(mutableSetOf()) { it.sessionId }
        val previous = pending.mapTo(mutableSetOf()) { it.id }
        if (current == previous) return
        // 刷新名单、补位或旋转屏幕时，留在车上的旅客保留当前姿势和下一次调节时间。
        pending.removeAll { it.id !in current }
        val initial = HsrCoachClass.BUSINESS.recliningPassengers(peers)
        reclining = current.filterTo(mutableSetOf()) { id ->
            if (id in previous) id in reclining else id in initial
        }
        for (id in current - previous) {
            pending.add(Change(id, nowMs + random.nextLong(20_000L, 45_001L)))
        }
    }

    fun advance(elapsedMs: Long) {
        val next = pending.peek() ?: return
        nowMs += elapsedMs
        if (nowMs < next.atMs || nowMs < availableAtMs) return
        pending.remove()
        reclining = if (next.id in reclining) reclining - next.id else reclining + next.id
        pending.add(Change(next.id, nowMs + random.nextLong(60_000L, 120_001L)))
        // 满座时即使几个人同时到期，也让前一把椅子先停稳。
        availableAtMs = nowMs + 5_000L
    }
}

internal data class SeatLane(val letter: String, val z: Float, val width: Float) {
    val depthScale = width / 40f
    val rear = z < AISLE_Z
    val scale = if (rear) 0.91f else 1f
}

internal fun HsrCoachClass.seatLanes(): List<SeatLane> {
    val width = when (this) {
        HsrCoachClass.SECOND -> 44f
        HsrCoachClass.FIRST -> 50f
        HsrCoachClass.BUSINESS -> 56f
    }
    // 从走道边缘向两侧铺满。普通连座共用扶手，商务座的侧台各自收在座宽以内。
    fun center(index: Int) = AISLE_HALF + (index + 0.5f) * width
    return leftColumns.mapIndexed { i, letter -> SeatLane(letter, -center(leftColumns.lastIndex - i), width) } +
        rightColumns.mapIndexed { i, letter -> SeatLane(letter, center(i), width) }
}

internal data class CarriageSeatSlot(
    val index: Int,
    val lanes: List<SeatLane>,
    val x: Float,
) {
    val column = index / lanes.size
    val row = lanes[index % lanes.size]
    val seated = CarriagePosition(x, row.z, row.scale, SpiritPose.SEATED)
}

/** 本人按票入座。同行者只在本地分配座位，有人离开时只移动补空位所需的旅客。 */
internal class CarriageSeating(val coach: HsrCoachClass, seatNumber: String?) {
    val lanes = coach.seatLanes()
    val businessMotion = if (coach == HsrCoachClass.BUSINESS) BusinessSeatMotion() else null
    private val ticket = seatNumber.orEmpty().trim().uppercase()
    private val letter = lanes.indexOfFirst { ticket.endsWith(it.letter) }.takeIf { it >= 0 } ?: lanes.lastIndex
    // 选座图顶端为车头。逻辑排号从 0 开始，始终与车票一致，不随行驶方向变化。
    val ownColumn = (ticket.dropLast(1).toIntOrNull() ?: 1).coerceIn(1, coach.rows) - 1
    val ownSeat = ownColumn * lanes.size + letter
    private var assignments = emptyMap<String, Int>()
    private var sessionId: String? = null

    fun assign(peers: List<PassengerPeer>): Map<String, Int> {
        // An authorized group uses the server-assigned physical seat exactly.
        // Anonymous legacy presence keeps the existing local allocation.
        if (peers.isNotEmpty() && peers.all { it.assignedSeat != null }) {
            val fixed = peers.mapNotNull { peer ->
                val code = peer.assignedSeat.orEmpty()
                val row = code.dropLast(1).toIntOrNull()?.minus(1) ?: return@mapNotNull null
                val col = lanes.indexOfFirst { code.endsWith(it.letter) }
                if (row !in 0 until coach.rows || col < 0) null else peer.sessionId to (row * lanes.size + col)
            }.toMap()
            if (fixed.size == peers.size && fixed.values.toSet().size == fixed.size) {
                businessMotion?.sync(peers)
                return fixed
            }
        }
        val self = peers.firstOrNull { it.isSelf }
        if (self?.sessionId != sessionId) {
            assignments = emptyMap()
            sessionId = self?.sessionId
        }
        val width = lanes.size
        val random = Random(sessionId.hashCode() xor ownSeat)
        val rows = maxOf(coach.rows, (peers.size + width - 1) / width)
        // 座位优先级只依赖本次旅程，不依赖返回的名单顺序。先坐满本人附近四排，
        // 再逐排扩展。人数减少时从末排向前补位，不重排其他旅客。
        val priority = buildList {
            if (self != null) add(ownSeat)
            val start = (ownColumn - 3).coerceAtLeast(0)
            val window = start until start + 4
            val depths = listOf(width - 1, 0) + (1 until width - 1).shuffled(random)
            for (depth in depths) {
                for (row in window.shuffled(random)) {
                    val index = row * width + depth
                    if (self == null || index != ownSeat) add(index)
                }
            }
            for (row in 0 until rows) {
                if (row !in window) depths.forEach { add(row * width + it) }
            }
        }
        val vacant = priority.take(peers.size).toMutableSet()
        val seats = mutableMapOf<String, Int>()
        if (self != null) {
            seats[self.sessionId] = ownSeat
            vacant.remove(ownSeat)
        }
        val waiting = mutableListOf<String>()
        for (peer in peers) {
            if (peer.isSelf) continue
            val old = assignments[peer.sessionId]
            if (old != null && vacant.remove(old)) seats[peer.sessionId] = old
            else waiting.add(peer.sessionId)
        }
        // 同批上下车优先让新上车的旅客接替离开者，尽量不动原有座位。
        val free = vacant.toList().shuffled(random)
        waiting.sorted().forEachIndexed { i, id -> seats[id] = free[i] }
        businessMotion?.sync(peers)
        assignments = seats
        return seats
    }
}
