package com.hsr.railfocus.ui.annual

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hsr.railfocus.domain.model.AnnualSummaryWindow
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.theme.pressScale
import java.time.ZoneId

@Composable
internal fun AnnualSummaryEntry(visible: Boolean, onClick: () -> Unit) {
    val calendar by remember { annualCalendar() }.collectAsStateWithLifecycle(
        initialValue = remember { AnnualCalendar(AnnualSummaryWindow.evaluate(), ZoneId.systemDefault()) },
    )
    val window = calendar.window
    AnimatedVisibility(
        visible = visible && window.isUnlocked,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        val source = remember { MutableInteractionSource() }
        val haptic = LocalHapticFeedback.current
        val colors = MaterialTheme.colorScheme
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            enabled = window.isUnlocked,
            modifier = Modifier.widthIn(max = 340.dp).pressScale(source),
            interactionSource = source,
            shape = RoundedCornerShape(18.dp),
            color = colors.primary,
            contentColor = colors.onPrimary,
            shadowElevation = 3.dp,
        ) {
            Row(
                modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BulletTrainIcon(tint = colors.onPrimary, size = 24.dp)
                Text(
                    "${window.targetYear} 年度总结",
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (window.daysRemaining <= 1) "今日截止" else "还剩 ${window.daysRemaining} 天",
                    style = MaterialTheme.typography.labelMedium,
                )
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
            }
        }
    }
}
