package com.hsr.railfocus.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.ui.theme.pressScale

/**
 * 16 套柔和的铁道风物色调头像配色（与服务端 avatarSeed 0..15 一一对应）
 */
data class AvatarPalette(
    val container: Color,
    val content: Color,
)

val AVATAR_PALETTES: List<AvatarPalette> = listOf(
    AvatarPalette(Color(0xFFD3E3FD), Color(0xFF0B57D0)), // 复兴蓝
    AvatarPalette(Color(0xFFC4EED0), Color(0xFF146C2E)), // 江南青
    AvatarPalette(Color(0xFFFAD2CF), Color(0xFFB3261E)), // 朱红站牌
    AvatarPalette(Color(0xFFFEEFC3), Color(0xFF8C5D00)), // 银杏金
    AvatarPalette(Color(0xFFE8DEF8), Color(0xFF5B3F9B)), // 暮紫
    AvatarPalette(Color(0xFFC2F0F7), Color(0xFF006473)), // 滨海碧
    AvatarPalette(Color(0xFFFFDCC2), Color(0xFF8F4C00)), // 晚霞橙
    AvatarPalette(Color(0xFFF8D8E8), Color(0xFF9E1F63)), // 樱花绯
    AvatarPalette(Color(0xFFD7E8CD), Color(0xFF34692B)), // 竹林绿
    AvatarPalette(Color(0xFFDCE1FF), Color(0xFF3B4D9B)), // 霁蓝
    AvatarPalette(Color(0xFFFFD8E4), Color(0xFF8B2252)), // 梅红
    AvatarPalette(Color(0xFFCBE8F6), Color(0xFF0F5C7E)), // 晴空蓝
    AvatarPalette(Color(0xFFE6E0D4), Color(0xFF574C3A)), // 枕木褐
    AvatarPalette(Color(0xFFD0F0E0), Color(0xFF0E6B4B)), // 翡翠绿
    AvatarPalette(Color(0xFFF4D9C6), Color(0xFF7D3C19)), // 丹霞陶
    AvatarPalette(Color(0xFFE0E3EC), Color(0xFF3E4759)), // 钢轨灰蓝
)

fun avatarPaletteFor(seed: Int): AvatarPalette {
    val idx = ((seed % AVATAR_PALETTES.size) + AVATAR_PALETTES.size) % AVATAR_PALETTES.size
    return AVATAR_PALETTES[idx]
}

/**
 * 统一的 Material 3 Expressive 圆形用户头像组件。
 * - 已登录：按 avatarSeed 展示柔和色调底与昵称/邮箱首字（Pro 旅客附带柔金色外环）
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
        val palette = remember(user.avatarSeed) { avatarPaletteFor(user.avatarSeed) }
        val monogram = remember(user.nickname, user.email, user.uid) {
            val source = user.nickname.trim().ifEmpty { user.email.trim() }
            source.firstOrNull()?.uppercaseChar()?.toString()
                ?: user.uid.toString().takeLast(1)
        }
        Surface(
            modifier = modifier.size(size),
            shape = CircleShape,
            color = palette.container,
            contentColor = palette.content,
            border = ringBorder,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = monogram,
                    fontSize = (size.value * 0.42f).sp,
                    fontWeight = FontWeight.Black,
                    color = palette.content,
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
 * 头像风格选择器中的单个色圈项
 */
@Composable
fun AvatarSeedOption(
    seed: Int,
    monogram: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = remember(seed) { avatarPaletteFor(seed) }
    val ringColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .border(width = if (selected) 2.5.dp else 0.dp, color = ringColor, shape = CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(if (selected) 38.dp else 42.dp)
                .clip(CircleShape)
                .background(palette.container),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = monogram,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = palette.content,
            )
        }
    }
}
