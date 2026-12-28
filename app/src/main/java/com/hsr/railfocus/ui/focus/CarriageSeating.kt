package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.domain.model.PassengerSeatClass
import com.hsr.railfocus.ui.components.SpiritPose
import kotlin.random.Random

// 沿用选座页的车厢池、字母和过道分组。商务车票对应 1+2 的特等席。
internal val HsrCoachClass.seatClass: PassengerSeatClass
    get() = when (this) {
        HsrCoachClass.SECOND -> PassengerSeatClass.SECOND
        HsrCoachClass.FIRST -> PassengerSeatClass.FIRST
        HsrCoachClass.BUSINESS -> PassengerSeatClass.SPECIAL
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
    // 从走道边缘向两侧铺满。相邻座椅的边界重合，两侧共用一根扶手。
    fun center(index: Int) = AISLE_HALF + (index + 0.5f) * width
    return leftColumns.mapIndexed { i, letter -> SeatLane(letter, -center(leftColumns.lastIndex - i), width) } +
        rightColumns.mapIndexed { i, letter -> SeatLane(letter, center(i), width) }
}

internal fun seatCenter(column: Int) = SEATS_START + (column + 0.5f) * SEAT_PITCH - 6f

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
    private val ticket = seatNumber.orEmpty().trim().uppercase()
    private val letter = lanes.indexOfFirst { ticket.endsWith(it.letter) }.takeIf { it >= 0 } ?: lanes.lastIndex
    // 选座图顶端为车头。逻辑排号从 0 开始，始终与车票一致，不随行驶方向变化。
    val ownColumn = (ticket.dropLast(1).toIntOrNull() ?: 1).coerceIn(1, coach.rows) - 1
    val ownSeat = ownColumn * lanes.size + letter
    private var assignments = emptyMap<String, Int>()
    private var sessionId: String? = null

    fun assign(peers: List<PassengerPeer>): Map<String, Int> {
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
        assignments = seats
        return seats
    }
}
