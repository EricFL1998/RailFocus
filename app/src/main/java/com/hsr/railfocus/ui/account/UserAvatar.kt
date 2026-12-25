package com.hsr.railfocus.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.ui.components.HsrPixelSpiritHeadPortrait
import com.hsr.railfocus.ui.components.SpiritAppearance
import com.hsr.railfocus.ui.components.SpiritBody
import com.hsr.railfocus.ui.components.SpiritHeadwear
import com.hsr.railfocus.ui.components.SpiritHeadwearIcon
import com.hsr.railfocus.ui.theme.pressScale

/**
 * 统一的 Material 3 Expressive 圆形用户头像组件。
 * - 已登录：渲染复兴号像素小机宝特写（支持独立机身 + 头饰组合，Pro 旅客附带柔金色外环）
 * - 未登录：展示克制的 tonal 游客人像图标
 */
@Composable
fun UserAvatar(
    user: AccountUser?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val isPro = user?.isPro() == true
    val ringBorder = if (isPro) BorderStroke(2.dp, Color(0xFFD9A326)) else null

    if (user == null) {
        Surface(
            modifier = modifier.size(size),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.PersonOutline,
                    contentDescription = null,
                    modifier = Modifier.size(size * 0.52f),
                )
            }
        }
    } else {
        val appearance = remember(user.avatarSeed) { SpiritAppearance.fromSeed(user.avatarSeed) }
        Surface(
            modifier = modifier.size(size),
            shape = CircleShape,
            color = appearance.body.avatarBackdrop,
            border = ringBorder,
        ) {
            Box(contentAlignment = Alignment.Center) {
                HsrPixelSpiritHeadPortrait(
                    appearance = appearance,
                    size = size * 0.90f,
                )
            }
        }
    }
}

/**
 * 可点击的头像按钮（用于「我的」右上角，具备与设置按钮一致的压感缩放反馈）。
 */
@Composable
fun UserAvatarButton(
    authState: AuthState,
    contentDescriptionText: String,
    onClick: () -> Unit,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val user = (authState as? AuthState.LoggedIn)?.user
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .pressScale(interactionSource)
            .clip(CircleShape)
            .semantics { contentDescription = contentDescriptionText }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        UserAvatar(user = user, size = size)
    }
}

/**
 * 机身涂装选择器中的单个基础角色项（裸机特写，清晰区分机身与头饰）。
 */
@Composable
fun SpiritBodyOption(
    body: SpiritBody,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bareAppearance = remember(body) { SpiritAppearance(body = body, headwear = SpiritHeadwear.NONE) }
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent

    Column(
        modifier = modifier
            .width(68.dp)
            .pressScale(interactionSource)
            .clip(RoundedCornerShape(20.dp))
            .background(containerColor)
            .border(width = if (selected) 2.dp else 0.dp, color = borderColor, shape = RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(body.avatarBackdrop),
            contentAlignment = Alignment.Center,
        ) {
            HsrPixelSpiritHeadPortrait(
                appearance = bareAppearance,
                size = 38.dp,
            )
        }
        Text(
            text = body.displayName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 可替换头饰选择器中的单个头饰项。
 */
@Composable
fun SpiritHeadwearOption(
    headwear: SpiritHeadwear,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val borderColor = if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val iconSlotBg = if (isDark) {
        if (selected) Color(0xFF425247) else Color(0xFF38443C)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    Column(
        modifier = modifier
            .width(68.dp)
            .pressScale(interactionSource)
            .clip(RoundedCornerShape(20.dp))
            .background(containerColor)
            .border(width = if (selected) 2.dp else 0.dp, color = borderColor, shape = RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(iconSlotBg),
            contentAlignment = Alignment.Center,
        ) {
            SpiritHeadwearIcon(
                headwear = headwear,
                size = 34.dp,
            )
        }
        Text(
            text = headwear.displayName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
