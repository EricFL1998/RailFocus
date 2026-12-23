package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.ui.theme.LocalReduceMotion

/**
 * 金属质感铁路常客会员卡：展示当前会员等级、有效期与升级进度。
 */
@Composable
fun FrequentFlyerCard(
    flyerState: FrequentFlyerState,
    modifier: Modifier = Modifier,
    animateSheen: Boolean = true,
) {
    val tier = flyerState.tier
    val nextTier = tier.nextTier
    val progress = if (nextTier != null) {
        val tierSpan = (nextTier.requiredMinutes - tier.requiredMinutes).coerceAtLeast(1)
        val currentInTier = (flyerState.totalFocusMinutes - tier.requiredMinutes).coerceAtLeast(0)
        (currentInTier.toFloat() / tierSpan).coerceIn(0f, 1f)
    } else 1f

    val style = when (tier) {
        MembershipTier.CLASSIC -> MetalCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF333842), Color(0xFF1E222A), Color(0xFF14171E))),
            sheen = Brush.linearGradient(listOf(Color(0xFFE2E8F0).copy(alpha = 0.12f), Color.Transparent, Color(0xFF94A3B8).copy(alpha = 0.08f))),
            border = BorderStroke(1.dp, Color(0xFF64748B).copy(alpha = 0.5f)),
            text = Color(0xFFF1F5F9),
            accent = Color(0xFF94A3B8),
            isGoldChip = false,
        )
        MembershipTier.SILVER -> MetalCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF475569), Color(0xFF1E293B), Color(0xFF0F172A))),
            sheen = Brush.linearGradient(listOf(Color(0xFFFFFFFF).copy(alpha = 0.22f), Color.Transparent, Color(0xFFCBD5E1).copy(alpha = 0.15f))),
            border = BorderStroke(1.2.dp, Color(0xFFE2E8F0).copy(alpha = 0.8f)),
            text = Color(0xFFF8FAFC),
            accent = Color(0xFFCBD5E1),
            isGoldChip = false,
        )
        MembershipTier.GOLD -> MetalCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF452E07), Color(0xFF261903), Color(0xFF170F02))),
            sheen = Brush.linearGradient(listOf(Color(0xFFFDE68A).copy(alpha = 0.28f), Color.Transparent, Color(0xFFF59E0B).copy(alpha = 0.15f))),
            border = BorderStroke(1.5.dp, Color(0xFFF59E0B).copy(alpha = 0.85f)),
            text = Color(0xFFFFFBEB),
            accent = Color(0xFFFBBF24),
            isGoldChip = true,
        )
        MembershipTier.PLATINUM -> MetalCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF0C2B45), Color(0xFF061826), Color(0xFF020B12))),
            sheen = Brush.linearGradient(listOf(Color(0xFF7DD3FC).copy(alpha = 0.25f), Color.Transparent, Color(0xFF0284C7).copy(alpha = 0.16f))),
            border = BorderStroke(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.85f)),
            text = Color(0xFFF0F9FF),
            accent = Color(0xFF38BDF8),
            isGoldChip = false,
        )
        MembershipTier.DIAMOND -> MetalCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF1E1035), Color(0xFF0F071D), Color(0xFF05020A))),
            sheen = Brush.linearGradient(listOf(Color(0xFFC084FC).copy(alpha = 0.3f), Color.Transparent, Color(0xFF6366F1).copy(alpha = 0.2f))),
            border = BorderStroke(1.5.dp, Color(0xFFA855F7).copy(alpha = 0.9f)),
            text = Color(0xFFFAF5FF),
            accent = Color(0xFFC084FC),
            isGoldChip = true,
        )
    }

    val reduceMotion = LocalReduceMotion.current

    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(200.dp),
        shape = RoundedCornerShape(28.dp),
        border = style.border,
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(style.bg),
        ) {
            val sheenOffset = if (reduceMotion || !animateSheen) {
                null
            } else {
                val infiniteTransition = rememberInfiniteTransition(label = "metal_sheen")
                infiniteTransition.animateFloat(
                    initialValue = -0.5f,
                    targetValue = 1.5f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(4000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "sheen_offset",
                )
            }

            // 金属拉丝斜切全息反光层与动态扫光（尊重减弱动效/省电模式）
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(style.sheen)
                if (sheenOffset != null) {
                    val sheenX = size.width * sheenOffset.value
                    val sheenW = size.width * 0.35f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                style.accent.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                            start = Offset(sheenX, 0f),
                            end = Offset(sheenX + sheenW, size.height),
                        ),
                    )
                }
                // 实体物理卡顶部的微光高光边缘线
                drawLine(
                    color = Color.White.copy(alpha = 0.25f),
                    start = Offset(0f, 1f),
                    end = Offset(size.width, 1f),
                    strokeWidth = 1.5f,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_bullet_train),
                            contentDescription = null,
                            tint = style.accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.club_brand_name),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = style.text.copy(alpha = 0.8f),
                            letterSpacing = 1.sp,
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(tier.titleRes),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Black,
                        color = style.text,
                        letterSpacing = 1.2.sp,
                    )

                    val validityHint = when {
                        tier == MembershipTier.CLASSIC -> stringResource(R.string.club_validity_permanent)
                        flyerState.isDowngradeWarning -> stringResource(R.string.club_validity_warning, flyerState.daysUntilDowngrade)
                        else -> stringResource(R.string.club_validity_remaining, flyerState.daysUntilDowngrade)
                    }
                    Text(
                        text = validityHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (flyerState.isDowngradeWarning) Color(0xFFEF5350) else style.text.copy(alpha = 0.65f),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.club_total_focus_minutes, flyerState.totalFocusMinutes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = style.text.copy(alpha = 0.75f),
                            letterSpacing = 1.sp,
                        )
                        if (nextTier != null) {
                            val remaining = (nextTier.requiredMinutes - flyerState.totalFocusMinutes).coerceAtLeast(0)
                            Text(
                                text = stringResource(R.string.club_upgrade_required, stringResource(nextTier.titleRes), remaining),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = style.accent,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.club_max_tier_reached),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = style.accent,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(Color.Black.copy(alpha = 0.35f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.5.dp))
                                .background(style.accent),
                        )
                    }
                }
            }
        }
    }
}

private data class MetalCardStyle(
    val bg: Brush,
    val sheen: Brush,
    val border: BorderStroke,
    val text: Color,
    val accent: Color,
    val isGoldChip: Boolean,
)
