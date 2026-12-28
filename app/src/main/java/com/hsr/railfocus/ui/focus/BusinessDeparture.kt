package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.PassengerActivity

/**
 * 离座时冻结真实椅背和桌板角度，即使上车动作尚未播放完也只沿原路收回。
 * 收拾物品、复位座椅和走向车门共用车厢时钟，停帧后不会跳过其中一步。
 */
internal class BusinessDeparture(
    val startMs: Long,
    activity: PassengerActivity,
    private val initialRecline: Float,
    private val initialTray: Float,
    private val initialPacked: Float = 0f,
    private val initialLower: Float = 0f,
) {
    // 桌板还没展开时，刚上车的物品已经夹在左臂。此时离座，直接收板即可。
    val carriedActivity = activity.takeIf { it.item.visibleAt(initialTray, initialPacked) }
    private val closeMs = if (carriedActivity?.usesLaptop == true && initialTray > TRAY_UNFOLDED) 340L else 0L
    private val alreadyHeld = initialPacked == 1f && initialLower == 0f
    private val packMs = if (alreadyHeld) 0L else carriedActivity?.item?.packMs ?: 0L
    private val itemsAwayMs = startMs + closeMs + packMs
    private val foldedFrom = minOf(initialTray, TRAY_UNFOLDED)
    private val tableMs = (1_600L * foldedFrom).toLong()
    private val backMs = (1_200L * initialRecline).toLong()

    // 等扶手盖、靠背和脚托停稳后再迈步。
    val readyAtMs = itemsAwayMs + maxOf(tableMs, backMs) + 160L

    private fun pickup(now: Long) = smooth(progress(now - startMs - closeMs, packMs))

    fun packedAt(now: Long) = initialPacked + (1f - initialPacked) * pickup(now)

    fun lowerAt(now: Long) = initialLower * (1f - pickup(now))

    fun reclineAt(now: Long) = initialRecline * (1f - smooth(progress(now - itemsAwayMs, backMs)))

    fun trayAt(now: Long): Float {
        // 最后一段只控制电脑开合。合盖并拿走物品时，桌面始终平放。
        if (now < itemsAwayMs) {
            val close = progress(now - startMs, closeMs)
            return initialTray + (foldedFrom - initialTray) * close
        }
        return foldedFrom * (1f - progress(now - itemsAwayMs, tableMs))
    }

    private fun progress(elapsed: Long, duration: Long) =
        if (duration == 0L) 1f else (elapsed.toFloat() / duration).coerceIn(0f, 1f)

    private fun smooth(t: Float) = t * t * (3f - 2f * t)
}
