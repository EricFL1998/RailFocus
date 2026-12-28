package com.hsr.railfocus.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.hsr.railfocus.ui.focus.PassengerAvatar

/** 账户和同行头像共用圆形底色、裁剪和人物比例。 */
@Composable
internal fun CircularPassengerAvatar(
    seed: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
) {
    val appearance = remember(seed) { SpiritAppearance.fromSeed(seed) }
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = appearance.body.avatarBackdrop,
        border = border,
    ) {
        Box(contentAlignment = Alignment.Center) {
            PassengerAvatar(appearance, size = size * 0.9f)
        }
    }
}

/** 专注胶囊和到站卡都只显示最多三位旅客。 */
@Composable
internal fun CompanionAvatars(seeds: List<Int>, size: Dp) {
    val count = minOf(seeds.size, 3)
    if (count == 0) return
    val step = size * 0.7f
    Box(Modifier.size(size + step * (count - 1), size)) {
        for (index in 0 until count) {
            CircularPassengerAvatar(seeds[index], size, Modifier.offset(x = step * index))
        }
    }
}
