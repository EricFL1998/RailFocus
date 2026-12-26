package com.hsr.railfocus.ui.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.hsr.railfocus.MainActivity
import com.hsr.railfocus.R

/**
 * 小组件 3：高铁快捷发车胶囊条（4×1 极简 Material 3 Expressive 胶囊栏）
 * 仅占桌面一行空间：左列车徽标 + 中实时行程/今日摘要 + 右醒目「发车 / 查看」胶囊按钮。
 */
class QuickDepartWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotLoader.load(context)

        provideContent {
            GlanceTheme {
                QuickDepartPillContent(snapshot)
            }
        }
    }

    @Composable
    private fun QuickDepartPillContent(snapshot: RailWidgetSnapshot) {
        val active = snapshot.activeJourney
        val isActive = active != null

        val isJustGo = active?.plannedDurationMin == 0
        val primaryLine = if (active != null) {
            if (isJustGo) "${active.startStation.name} → ???" else "${active.startStation.name} → ${active.endStation.name}"
        } else if (snapshot.todayDurationMin > 0) {
            "今日已专注 ${WidgetSnapshotLoader.formatDurationCompact(snapshot.todayDurationMin)}"
        } else {
            "选一站，出发专注"
        }

        val secondaryLine = if (active != null) {
            val stateLabel = if (snapshot.isPaused) "已暂停" else "行驶中"
            if (isJustGo) {
                val elapsedSec = snapshot.remainingSec ?: active.remainingSec ?: 0
                val elapsedMin = (elapsedSec / 60).coerceAtLeast(0)
                "已专注 ${elapsedMin} 分钟 · $stateLabel"
            } else {
                val remSec = snapshot.remainingSec ?: active.remainingSec ?: (active.plannedDurationMin * 60)
                val remMin = ((remSec + 59) / 60).coerceAtLeast(1)
                "剩余 ${remMin} 分钟 · $stateLabel"
            }
        } else {
            "累计 ${WidgetSnapshotLoader.formatKmCompact(snapshot.totalDistanceKm)} km · ${snapshot.visitedCities} 座城市"
        }

        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(28.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧圆角列车徽标
            Box(
                modifier = GlanceModifier
                    .size(40.dp)
                    .background(
                        if (isActive) GlanceTheme.colors.primary else GlanceTheme.colors.primaryContainer
                    )
                    .cornerRadius(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_bullet_train),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(
                        if (isActive) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onPrimaryContainer
                    ),
                    modifier = GlanceModifier.size(20.dp),
                )
            }

            Spacer(modifier = GlanceModifier.width(12.dp))

            // 中间精炼双行状态
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = primaryLine,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlanceTheme.colors.onSurface,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = secondaryLine,
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = GlanceTheme.colors.onSurfaceVariant,
                    ),
                    maxLines = 1,
                )
            }

            Spacer(modifier = GlanceModifier.width(10.dp))

            // 右侧饱满 M3E 胶囊主按钮
            Box(
                modifier = GlanceModifier
                    .background(
                        if (isActive) GlanceTheme.colors.tertiaryContainer else GlanceTheme.colors.primary
                    )
                    .cornerRadius(20.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isActive) "查看" else "发车",
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isActive) GlanceTheme.colors.onTertiaryContainer else GlanceTheme.colors.onPrimary,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

class QuickDepartWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickDepartWidget()
}
