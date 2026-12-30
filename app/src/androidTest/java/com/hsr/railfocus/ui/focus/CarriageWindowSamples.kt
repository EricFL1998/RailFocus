package com.hsr.railfocus.ui.focus

import kotlin.math.abs

/** 车窗按每排座椅的间距排布。取前两扇窗的内部和窗柱，避开圆角的抗锯齿边缘。 */
internal class CarriageWindowSamples(cabin: CarriageLayout) {
    private val first = cabin.windowStarts.first()
    private val width = cabin.windowWidth(first)
    private val center = (first + width / 2f).toInt()

    val glass = cabin.windowStarts.take(2).map { x ->
        (x + 14f).toInt()..(x + cabin.windowWidth(x) - 14f).toInt()
    }
    val pillar = (first + width + 2f).toInt()..(cabin.windowStarts[1] - 2f).toInt()
    val sign = (center - 28)..(center + 28)
    val signSeed = (0..1000).first { abs(signCenter(width, 62f, it, 0) - width / 2f) <= 3f }
}
