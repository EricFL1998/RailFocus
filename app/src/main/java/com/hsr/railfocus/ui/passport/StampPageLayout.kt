package com.hsr.railfocus.ui.passport

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal data class StampPlacement(val x: Int, val y: Int, val width: Int, val height: Int)

/** 每种版式指定各行的枚数。镜像、旋转和落点变化都不算新版式。 */
enum class StampArrangement(val rows: List<Int>) {
    EMPTY(emptyList()),
    SINGLE(listOf(1)),
    TWO(listOf(1, 1)),

    TRIANGLE(listOf(1, 2)),
    INVERTED_TRIANGLE(listOf(2, 1)),
    ZIGZAG(listOf(1, 1, 1)),

    PAIRS(listOf(2, 2)),
    DIAMOND(listOf(1, 2, 1)),
    PAIR_THEN_TWO(listOf(2, 1, 1)),
    TWO_THEN_PAIR(listOf(1, 1, 2)),

    FEATURE_TOP(listOf(1, 2, 2)),
    FEATURE_BOTTOM(listOf(2, 2, 1)),
    THREE_ACROSS(listOf(1, 3, 1)),
    PAIR_THEN_THREE(listOf(2, 1, 1, 1)),
    THREE_THEN_PAIR(listOf(1, 1, 1, 2)),
    ;

    val count = rows.sum()
}

internal fun chooseStampArrangement(
    count: Int,
    seed: Long,
    used: MutableSet<StampArrangement>? = null,
    opening: Int = 0,
): StampArrangement {
    val options = StampArrangement.entries.filter { it.count == count }
    if (options.size == 1) return options.single()

    // 按枚数分别抽取版式，用完一轮再重新抽，跨轮也避免连续重复。
    val available = if (used == null) options else options.filterNot { it in used }.ifEmpty {
        val last = used.last()
        used.clear()
        options.filterNot { it == last }
    }
    val pick = available.random(Random(seed))
    used?.add(pick)
    // 对同一枚数的所有页使用相同的轮换量，重新抽出时换版，不影响页内的城市和顺序。
    return options[(options.indexOf(pick) + opening.mod(options.size)) % options.size]
}

private data class StampCell(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val lean: Float = 0f,
)

/** 在纸面短边上分列、长边上分行。横页只转置分区，印文始终朝上。 */
private fun Random.pageCells(short: Float, long: Float, arrangement: StampArrangement): List<StampCell> {
    val rows = arrangement.rows
    val direction = if (nextBoolean()) 1f else -1f
    val split = 0.5f + direction * (0.015f + nextFloat() * 0.035f)
    val singleFeature = rows.count { it == 1 } == 1
    val weights = rows.map { n ->
        when {
            n == 3 -> 0.68f
            n == 2 && rows.size == 4 -> 1.24f
            n == 1 && singleFeature -> 1.22f
            else -> 1f
        }
    }
    val unit = long / weights.sum()
    var top = 0f
    return buildList {
        for ((row, n) in rows.withIndex()) {
            val h = unit * weights[row]
            val sign = if (row % 2 == 0) direction else -direction
            when (n) {
                1 -> {
                    val before = rows.getOrNull(row - 1) == 1
                    val after = rows.getOrNull(row + 1) == 1
                    if (rows.size == 4) {
                        // 连续三枚分居两侧，可以借用相邻行同侧的空白放大章面。
                        val up = if (before) h * 0.21f else 0f
                        val down = if (after) h * 0.21f else 0f
                        val x = if (sign > 0f) short * 0.5f else 0f
                        add(StampCell(x, top - up, short * 0.5f, h + up + down))
                    } else {
                        val lean = when {
                            before || after -> sign * (0.30f + nextFloat() * 0.12f)
                            arrangement == StampArrangement.THREE_ACROSS -> if (row == 0) direction * 0.26f else -direction * 0.26f
                            else -> 0f
                        }
                        add(StampCell(0f, top, short, h, lean))
                    }
                }
                2 -> {
                    val left = short * if (row % 2 == 0) split else 1f - split
                    add(StampCell(0f, top, left, h))
                    add(StampCell(left, top, short - left, h))
                }
                3 -> repeat(3) { col -> add(StampCell(col * short / 3, top, short / 3, h)) }
            }
            top += h
        }
    }
}

/** 每枚章独立计算旋转后的包围盒，只在空白范围内随机缩放、移动。 */
internal fun stampPlacements(
    width: Int,
    height: Int,
    tilts: List<Float>,
    seed: Long,
    landscapeStamps: Set<Int> = emptySet(),
    arrangement: StampArrangement = chooseStampArrangement(tilts.size, seed),
): List<StampPlacement> {
    if (tilts.isEmpty() || width <= 0 || height <= 0) return emptyList()
    val random = Random(seed)
    val portrait = height >= width
    val cells = random.pageCells(minOf(width, height).toFloat(), maxOf(width, height).toFloat(), arrangement)
    return cells.mapIndexed { i, slot ->
        val cell = if (portrait) slot else StampCell(slot.y, slot.x, slot.height, slot.width)
        val angle = Math.toRadians(tilts[i].toDouble())
        val c = abs(cos(angle)).toFloat()
        val s = abs(sin(angle)).toFloat()
        val aspect = if (i in landscapeStamps) 0.56f else 1f
        val fit = minOf((cell.width - 2f) / (c + aspect * s), (cell.height - 2f) / (s + aspect * c))
        val fill = when {
            tilts.size == 1 -> 0.48f + random.nextFloat() * 0.12f
            tilts.size == 2 -> 0.65f + random.nextFloat() * 0.14f
            i in landscapeStamps -> 0.97f
            else -> 0.91f + random.nextFloat() * 0.075f
        }
        val limit = minOf(width, height) * if (aspect < 1f) 0.86f else 0.62f
        val w = minOf(fit * fill, limit).toInt().coerceAtLeast(0)
        val h = (w * aspect).toInt()
        val freeX = cell.width - w * c - h * s
        val freeY = cell.height - h * c - w * s
        fun offset(space: Float, lean: Float, alongPage: Boolean): Float {
            // 同一行的落差要小于不同行之间的距离，避免单排和双排在视觉上混在一起。
            val spread = when {
                lean != 0f -> 0.16f
                alongPage && tilts.size >= 3 -> 0.24f
                else -> 0.58f
            }
            val jitter = (random.nextFloat() - 0.5f) * spread
            return (lean + jitter).coerceIn(-0.44f, 0.44f) * (space - 2f).coerceAtLeast(0f)
        }
        val x = cell.x + (cell.width - w) / 2 + offset(freeX, if (portrait) slot.lean else 0f, !portrait)
        val y = cell.y + (cell.height - h) / 2 + offset(freeY, if (portrait) 0f else slot.lean, portrait)
        StampPlacement(x.roundToInt(), y.roundToInt(), w, h)
    }
}
