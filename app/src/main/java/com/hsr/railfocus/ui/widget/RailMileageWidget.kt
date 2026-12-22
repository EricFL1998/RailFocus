package com.hsr.railfocus.ui.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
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

/**
 * 小组件 2：里程与连胜数据卡（Material 3 Expressive 2×2 方卡 / 4×2 宽卡自适应）
 * - 2×2 紧凑模式：饱满色调底卡 + 醒目大号里程 + 连续天数徽章 + 城市/趟数胶囊
 * - 4×2 宽卡模式：M3E 多色块拼图（左总里程卡 + 右今日专注 & 足迹版图双色块）
 */
class RailMileageWidget : GlanceAppWidget() {

    companion object {
        private val COMPACT_SQUARE = DpSize(130.dp, 130.dp)
        private val WIDE_DASHBOARD = DpSize(240.dp, 130.dp)
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_SQUARE, WIDE_DASHBOARD)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotLoader.load(context)

        provideContent {
            GlanceTheme {
                val size = LocalSize.current
                if (size.width >= 220.dp) {
                    WideMileageDashboard(snapshot)
                } else {
                    CompactSquareCard(snapshot)
                }
            }
        }
    }

    @Composable
    private fun CompactSquareCard(snapshot: RailWidgetSnapshot) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.primaryContainer)
                .cornerRadius(28.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(14.dp),
        ) {
            // 顶行：圆形主色列车徽标 + 连胜胶囊
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = GlanceModifier
                        .size(30.dp)
                        .background(GlanceTheme.colors.primary)
                        .cornerRadius(15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_bullet_train),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary),
                        modifier = GlanceModifier.size(16.dp),
                    )
                }

                Spacer(modifier = GlanceModifier.defaultWeight())

                Text(
                    text = if (snapshot.streakDays > 0) "连胜 ${snapshot.streakDays}天" else snapshot.memberRank,
                    style = TextStyle(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlanceTheme.colors.onTertiaryContainer,
                    ),
                    modifier = GlanceModifier
                        .background(GlanceTheme.colors.tertiaryContainer)
                        .cornerRadius(12.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    maxLines = 1,
                )
            }

            Spacer(modifier = GlanceModifier.defaultWeight())

            // 核心大数字总里程
            Text(
                text = WidgetSnapshotLoader.formatKmCompact(snapshot.totalDistanceKm),
                style = TextStyle(
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlanceTheme.colors.onPrimaryContainer,
                ),
                maxLines = 1,
            )
            Text(
                text = "累计里程 · km",
                style = TextStyle(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = GlanceTheme.colors.onPrimaryContainer,
                ),
                maxLines = 1,
            )

            Spacer(modifier = GlanceModifier.height(8.dp))

            // 底部胶囊摘要条
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(GlanceTheme.colors.widgetBackground)
                    .cornerRadius(14.dp)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "${snapshot.visitedCities} 城 · ${snapshot.totalTrips} 趟",
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlanceTheme.colors.onSurface,
                    ),
                    maxLines = 1,
                )
            }
        }
    }

    @Composable
    private fun WideMileageDashboard(snapshot: RailWidgetSnapshot) {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(28.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(12.dp),
        ) {
            // 左侧主色块：总里程 + 会员称号
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .background(GlanceTheme.colors.primaryContainer)
                    .cornerRadius(22.dp)
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_bullet_train),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                        modifier = GlanceModifier.size(16.dp),
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(
                        text = snapshot.memberRank,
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
                    text = WidgetSnapshotLoader.formatKmCompact(snapshot.totalDistanceKm),
                    style = TextStyle(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlanceTheme.colors.onPrimaryContainer,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = "总里程 km · ${snapshot.totalTrips} 趟",
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = GlanceTheme.colors.onPrimaryContainer,
                    ),
                    maxLines = 1,
                )
            }

            Spacer(modifier = GlanceModifier.width(8.dp))

            // 右侧双色块堆叠（M3E Expressive Bento Grid）
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight(),
            ) {
                // 上块：今日专注与连胜
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .background(GlanceTheme.colors.tertiaryContainer)
                        .cornerRadius(20.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (snapshot.todayDurationMin > 0) {
                            WidgetSnapshotLoader.formatDurationCompact(snapshot.todayDurationMin)
                        } else {
                            "今日待发"
                        },
                        style = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlanceTheme.colors.onTertiaryContainer,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = if (snapshot.streakDays > 0) "连续专注 ${snapshot.streakDays} 天" else "开启今日打卡",
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = GlanceTheme.colors.onTertiaryContainer,
                        ),
                        maxLines = 1,
                    )
                }

                Spacer(modifier = GlanceModifier.height(8.dp))

                // 下块：已点亮城市与省份
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .background(GlanceTheme.colors.secondaryContainer)
                        .cornerRadius(20.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${snapshot.visitedCities} 座城市",
                        style = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlanceTheme.colors.onSecondaryContainer,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = "已点亮 ${snapshot.visitedProvinces} 个省份",
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = GlanceTheme.colors.onSecondaryContainer,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

class RailMileageWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RailMileageWidget()
}
