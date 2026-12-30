package com.hsr.railfocus.ui.components

import androidx.compose.ui.graphics.Color

/** 头饰和机身分别编码，账户与车厢共用同一套搭配。 */
enum class SpiritHeadwear(
    val id: Int,
    val displayName: String,
    val hidesSideEarStuds: Boolean = false,
) {
    NONE(0, "无头饰"),
    FLOWER(1, "樱花发饰"),
    HEADSET(2, "降噪耳麦", hidesSideEarStuds = true),
    SCARF(3, "红格围巾"),
    RAIL_CAP(4, "铁路大檐帽"),
    BOW(5, "珊瑚蝴蝶结"),
    ANTENNA(6, "信号天线"),
    TOP_HAT(7, "红带礼帽"),
    CROWN(8, "宝石皇冠"),
    ;

    companion object {
        fun fromId(id: Int): SpiritHeadwear = entries.firstOrNull { it.id == id } ?: NONE
    }
}

/**
 * 风挡玻璃内的发光像素 LED 表情
 */
enum class SpiritMood {
    HAPPY_ARC,
    SPARKLE_DOT,
    CHILL_CAT,
    WINK_PROUD,
    CHEERFUL_OPEN,
    STAR_EYES,
    MONOCLE_CALM,
    WIDE_SPARKLE,
}

/**
 * 小机宝机身涂装和默认头饰。
 */
enum class SpiritBody(
    val id: Int,
    val displayName: String,
    val colorTag: String,
    val defaultHeadwear: SpiritHeadwear,
    val mood: SpiritMood,
    val extrude: Color,
    val headRamp: List<Color>,
    val bodyRamp: List<Color>,
    val stripe: Color,
    val led: Color,
    val blush: Color,
    val boot: Color,
    val bootHi: Color,
    val avatarBackdrop: Color,
) {
    GREEN(
        id = 0,
        displayName = "绿野号",
        colorTag = "铁道绿",
        defaultHeadwear = SpiritHeadwear.FLOWER,
        mood = SpiritMood.HAPPY_ARC,
        extrude = Color(0xFF104526),
        headRamp = listOf(Color(0xFF13532D), Color(0xFF186C3B), Color(0xFF1F8A4C), Color(0xFF3FAD6C), Color(0xFF5FCF8B)),
        bodyRamp = listOf(Color(0xFF145730), Color(0xFF1B7440), Color(0xFF299656), Color(0xFF4EC07D)),
        stripe = Color(0xFFF2C14E),
        led = Color(0xFF8EF7B4),
        blush = Color(0xFFFF8FA3),
        boot = Color(0xFF113D23),
        bootHi = Color(0xFF5FCF8B),
        avatarBackdrop = Color(0xFFD5EEDB),
    ),
    COBALT(
        id = 1,
        displayName = "钴蓝号",
        colorTag = "钴蓝",
        defaultHeadwear = SpiritHeadwear.HEADSET,
        mood = SpiritMood.SPARKLE_DOT,
        extrude = Color(0xFF003269),
        headRamp = listOf(Color(0xFF003B7D), Color(0xFF004DA3), Color(0xFF0063D1), Color(0xFF4693E8), Color(0xFF8CC3FF)),
        bodyRamp = listOf(Color(0xFF1E293B), Color(0xFF2A3952), Color(0xFF3B5073), Color(0xFF526D99)),
        stripe = Color(0xFF60A5FA),
        led = Color(0xFF7EE8FF),
        blush = Color(0xFFFF8FA3),
        boot = Color(0xFF0F172A),
        bootHi = Color(0xFF60A5FA),
        avatarBackdrop = Color(0xFFD6E7FF),
    ),
    CHARCOAL(
        id = 2,
        displayName = "晨雾号",
        colorTag = "炭灰",
        defaultHeadwear = SpiritHeadwear.SCARF,
        mood = SpiritMood.CHILL_CAT,
        extrude = Color(0xFF222220),
        headRamp = listOf(Color(0xFF2B2B29), Color(0xFF3A3A37), Color(0xFF4D4D49), Color(0xFF72726E), Color(0xFF9A9A95)),
        bodyRamp = listOf(Color(0xFF262624), Color(0xFF363633), Color(0xFF4A4A46), Color(0xFF666661)),
        stripe = Color(0xFFD0473C),
        led = Color(0xFFFFD166),
        blush = Color(0xFFFF758F),
        boot = Color(0xFF191918),
        bootHi = Color(0xFFD0473C),
        avatarBackdrop = Color(0xFFE5E6E1),
    ),
    AMBER(
        id = 3,
        displayName = "复兴金号",
        colorTag = "琥珀金",
        defaultHeadwear = SpiritHeadwear.RAIL_CAP,
        mood = SpiritMood.WINK_PROUD,
        extrude = Color(0xFF603F06),
        headRamp = listOf(Color(0xFF734B07), Color(0xFF966209), Color(0xFFC07D0B), Color(0xFFDAA034), Color(0xFFF3C25C)),
        bodyRamp = listOf(Color(0xFF18263A), Color(0xFF223552), Color(0xFF304A70), Color(0xFF456594)),
        stripe = Color(0xFFF2C14E),
        led = Color(0xFFFFF3B0),
        blush = Color(0xFFFF8566),
        boot = Color(0xFF131E2E),
        bootHi = Color(0xFFF3C25C),
        avatarBackdrop = Color(0xFFFBEDC6),
    ),
    TEAL(
        id = 4,
        displayName = "青碧号",
        colorTag = "青碧",
        defaultHeadwear = SpiritHeadwear.BOW,
        mood = SpiritMood.CHEERFUL_OPEN,
        extrude = Color(0xFF084843),
        headRamp = listOf(Color(0xFF095650), Color(0xFF0C7069), Color(0xFF0F8F86), Color(0xFF2EB0A3), Color(0xFF4CD0C0)),
        bodyRamp = listOf(Color(0xFF0B5953), Color(0xFF0E756D), Color(0xFF18968C), Color(0xFF3EC2B5)),
        stripe = Color(0xFFEC6F9A),
        led = Color(0xFF9EF7EB),
        blush = Color(0xFFFF8FB1),
        boot = Color(0xFF0F2E30),
        bootHi = Color(0xFFEC6F9A),
        avatarBackdrop = Color(0xFFCFF3EE),
    ),
    VIOLET(
        id = 5,
        displayName = "暮紫号",
        colorTag = "暮紫",
        defaultHeadwear = SpiritHeadwear.ANTENNA,
        mood = SpiritMood.STAR_EYES,
        extrude = Color(0xFF372369),
        headRamp = listOf(Color(0xFF422A7D), Color(0xFF5636A3), Color(0xFF6E45D1), Color(0xFF8E69E4), Color(0xFFAE8CF7)),
        bodyRamp = listOf(Color(0xFF2D1D54), Color(0xFF3F2975), Color(0xFF56389C), Color(0xFF7452C2)),
        stripe = Color(0xFFFF6B5E),
        led = Color(0xFFD8C4FF),
        blush = Color(0xFFFF7A8A),
        boot = Color(0xFF1E1438),
        bootHi = Color(0xFFFF6B5E),
        avatarBackdrop = Color(0xFFE7DEFD),
    ),
    SLATE(
        id = 6,
        displayName = "夜行号",
        colorTag = "曜石灰",
        defaultHeadwear = SpiritHeadwear.TOP_HAT,
        mood = SpiritMood.MONOCLE_CALM,
        extrude = Color(0xFF1C2430),
        headRamp = listOf(Color(0xFF263140), Color(0xFF354459), Color(0xFF495D78), Color(0xFF6B82A3), Color(0xFF94ABC9)),
        bodyRamp = listOf(Color(0xFF1A212E), Color(0xFF263042), Color(0xFF35435C), Color(0xFF4C5E80)),
        stripe = Color(0xFFD0473C),
        led = Color(0xFFFFE082),
        blush = Color(0xFFF48FB1),
        boot = Color(0xFF131720),
        bootHi = Color(0xFFD0473C),
        avatarBackdrop = Color(0xFFDFE5EE),
    ),
    INDIGO(
        id = 7,
        displayName = "靛蓝号",
        colorTag = "靛蓝",
        defaultHeadwear = SpiritHeadwear.CROWN,
        mood = SpiritMood.WIDE_SPARKLE,
        extrude = Color(0xFF20286B),
        headRamp = listOf(Color(0xFF263080), Color(0xFF313EA7), Color(0xFF3F4FD6), Color(0xFF5E6DEB), Color(0xFF7D8BFF)),
        bodyRamp = listOf(Color(0xFF1E2666), Color(0xFF2B378F), Color(0xFF3B4CC2), Color(0xFF5C6EE3)),
        stripe = Color(0xFFF2C14E),
        led = Color(0xFFB8D0FF),
        blush = Color(0xFFFF8FA3),
        boot = Color(0xFF171D4D),
        bootHi = Color(0xFFF2C14E),
        avatarBackdrop = Color(0xFFDBE0FF),
    ),
    ;

    companion object {
        fun fromId(id: Int): SpiritBody {
            val size = entries.size
            val idx = ((id % size) + size) % size
            return entries[idx]
        }
    }
}

/**
 * 角色完整外观组合 = 基础机身（[SpiritBody]）+ 独立可替换头饰（[SpiritHeadwear]）。
 *
 * 与服务端整型 `avatarSeed` 兼容打包规则（0..65535）：
 * - 旧版/默认预设 `0..15`：自动映射为对应基础机身 + 默认招牌头饰；
 * - 独立混搭编码 `0x1000 | (headwearId shl 4) | bodyId`：最多支持 16 款基础机身 × 256 款独立头饰。
 */
data class SpiritAppearance(
    val body: SpiritBody,
    val headwear: SpiritHeadwear,
) {
    fun encodeSeed(): Int =
        PACKED_FLAG or ((headwear.id and 0xFF) shl 4) or (body.id and 0x0F)

    companion object {
        const val PACKED_FLAG: Int = 0x1000

        fun fromSeed(seed: Int): SpiritAppearance {
            val safe = seed and 0xFFFF
            return if ((safe and PACKED_FLAG) != 0) {
                val body = SpiritBody.fromId(safe and 0x0F)
                val headwear = SpiritHeadwear.fromId((safe shr 4) and 0xFF)
                SpiritAppearance(body = body, headwear = headwear)
            } else {
                val body = SpiritBody.fromId(safe)
                SpiritAppearance(body = body, headwear = body.defaultHeadwear)
            }
        }
    }
}

/**
 * 小机宝姿态：站立（默认展示）、就座（车厢座位）、行走（进出车门/过道散步）。
 */
enum class SpiritPose {
    STANDING,
    SEATED,
    WALKING,
}
