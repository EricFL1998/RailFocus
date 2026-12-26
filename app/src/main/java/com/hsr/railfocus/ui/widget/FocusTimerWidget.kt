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
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.hsr.railfocus.MainActivity
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.JourneyRecord
import kotlin.math.roundToInt

/**
 * 小组件 1：高铁实时行程票面（4×2 Material 3 Expressive 风格）
 * - 专注进行中：实时起终点、状态胶囊、醒目倒计时色块与圆角进度轨
 * - 空闲待发车：今日专注战绩 + 总里程徽标 + 饱满 M3E「开始旅程」大胶囊按钮
 */
class FocusTimerWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotLoader.load(context)

        provideContent {
            GlanceTheme {
                val active = snapshot.activeJourney
                if (active != null) {
                    ActiveJourneyCard(
                        journey = active,
                        currentRemaining = snapshot.remainingSec,
                        isPaused = snapshot.isPaused,
                    )
                } else {
                    IdleExpressiveCard(snapshot = snapshot)
                }
            }
        }
    }

    @Composable
    private fun ActiveJourneyCard(
        journey: JourneyRecord,
        currentRemaining: Int?,
        isPaused: Boolean,
    ) {
        val isJustGo = journey.plannedDurationMin == 0
        val remainingSec = currentRemaining ?: journey.remainingSec ?: (journey.plannedDurationMin * 60)
        val totalSec = (journey.plannedDurationMin * 60).coerceAtLeast(1)
        val progress = if (isJustGo) 0.5f else (1f - remainingSec.toFloat() / totalSec).coerceIn(0f, 1f)
        val displayMin = if (isJustGo) (remainingSec / 60).coerceAtLeast(0) else ((remainingSec + 59) / 60).coerceAtLeast(1)
        val percent = (progress * 100f).roundToInt()

        val statusBg = if (isPaused) GlanceTheme.colors.tertiaryContainer else GlanceTheme.colors.primaryContainer
        val statusFg = if (isPaused) GlanceTheme.colors.onTertiaryContainer else GlanceTheme.colors.onPrimaryContainer
        val statusText = if (isPaused) {
            LocalContext.current.getString(R.string.focus_paused_badge)
        } else {
            "行驶中"
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(28.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(16.dp),
        ) {
            // 顶行：状态胶囊 + 专注场景 / 座位胶囊
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = GlanceModifier
                        .background(statusBg)
                        .cornerRadius(16.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_bullet_train),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(statusFg),
                        modifier = GlanceModifier.size(14.dp),
                    )
                    Spacer(modifier = GlanceModifier.width(5.dp))
                    Text(
                        text = statusText,
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusFg,
                        ),
                        maxLines = 1,
                    )
                }

                Spacer(modifier = GlanceModifier.defaultWeight())

                val metaTag = journey.focusType?.takeIf { it.isNotBlank() }
                    ?: journey.seatNumber?.takeIf { it.isNotBlank() }
                    ?: "${journey.path.totalDistanceKm.roundToInt()} km"
                Text(
                    text = metaTag,
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = GlanceTheme.colors.onSecondaryContainer,
                    ),
                    modifier = GlanceModifier
                        .background(GlanceTheme.colors.secondaryContainer)
                        .cornerRadius(14.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    maxLines = 1,
                )
            }

            Spacer(modifier = GlanceModifier.defaultWeight())

            // 中段：左起终点站 + 右大号剩余时间色块
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = if (isJustGo) "${journey.startStation.name} → ???" else "${journey.startStation.name} → ${journey.endStation.name}",
                        style = TextStyle(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlanceTheme.colors.onSurface,
                        ),
                        maxLines = 1,
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = if (isJustGo) "说走就走 · 已专注 $displayMin 分钟" else "${LocalContext.current.getString(R.string.widget_heading_to, journey.endStation.city)} · $percent%",
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = GlanceTheme.colors.onSurfaceVariant,
                        ),
                        maxLines = 1,
                    )
                }

                Spacer(modifier = GlanceModifier.width(10.dp))

                // M3E 醒目时间胶囊块
                Column(
                    modifier = GlanceModifier
                        .background(GlanceTheme.colors.primaryContainer)
                        .cornerRadius(18.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "$displayMin",
                        style = TextStyle(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlanceTheme.colors.onPrimaryContainer,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = "分钟",
                        style = TextStyle(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = GlanceTheme.colors.onPrimaryContainer,
                        ),
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(10.dp))

            // 底部圆角高铁进度轨
            LinearProgressIndicator(
                progress = progress,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .cornerRadius(8.dp),
                color = GlanceTheme.colors.primary,
                backgroundColor = GlanceTheme.colors.secondaryContainer,
            )
        }
    }

    @Composable
    private fun IdleExpressiveCard(snapshot: RailWidgetSnapshot) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(28.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(16.dp),
        ) {
            // 顶行：品牌徽章 + 总里程胶囊
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = GlanceModifier
                        .background(GlanceTheme.colors.primaryContainer)
                        .cornerRadius(16.dp)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_bullet_train),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer),
                        modifier = GlanceModifier.size(14.dp),
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(
                        text = LocalContext.current.getString(R.string.app_name),
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlanceTheme.colors.onPrimaryContainer,
                        ),
                        maxLines = 1,
                    )
                }

                Spacer(modifier = GlanceModifier.defaultWeight())

                Text(
                    text = "${WidgetSnapshotLoader.formatKmCompact(snapshot.totalDistanceKm)} km",
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlanceTheme.colors.primary,
                    ),
                    maxLines = 1,
                )
            }

            Spacer(modifier = GlanceModifier.defaultWeight())

            // 底行：今日战绩大字 + 饱满 M3E 开始旅程胶囊按钮
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = if (snapshot.todayDurationMin > 0) {
                            WidgetSnapshotLoader.formatDurationCompact(snapshot.todayDurationMin)
                        } else {
                            "随时发车"
                        },
                        style = TextStyle(
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlanceTheme.colors.onSurface,
                        ),
                        maxLines = 1,
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = if (snapshot.todayTrips > 0) {
                            "今日 ${snapshot.todayTrips} 趟 · 连续 ${snapshot.streakDays.coerceAtLeast(1)} 天"
                        } else {
                            "选一座车站，开启专注旅程"
                        },
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = GlanceTheme.colors.onSurfaceVariant,
                        ),
                        maxLines = 1,
                    )
                }

                Spacer(modifier = GlanceModifier.width(10.dp))

                Box(
                    modifier = GlanceModifier
                        .background(GlanceTheme.colors.primary)
                        .cornerRadius(22.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "开始旅程",
                        style = TextStyle(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlanceTheme.colors.onPrimary,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
