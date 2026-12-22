package com.hsr.railfocus.ui.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.background
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.hsr.railfocus.MainActivity
import com.hsr.railfocus.R
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.service.JourneyTimerService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * 桌面小组件：展示进行中的专注旅程与剩余时间
 */
class FocusTimerWidget : androidx.glance.appwidget.GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val deps = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetDependencies::class.java,
        )
        val active = deps.journeyRepository().getActiveJourney()
        val timer = deps.journeyTimerService()
        val isPaused = timer.state.value is JourneyTimerService.TimerState.Paused
        val remaining = when (timer.state.value) {
            is JourneyTimerService.TimerState.Running,
            is JourneyTimerService.TimerState.Paused -> timer.getRemainingSeconds()
            else -> active?.remainingSec
        }

        provideContent {
            GlanceTheme {
                if (active != null) {
                    ActiveJourneyContent(active, remaining, isPaused)
                } else {
                    IdleContent()
                }
            }
        }
    }

    @Composable
    private fun ActiveJourneyContent(journey: JourneyRecord, currentRemaining: Int?, isPaused: Boolean) {
        val remainingSec = currentRemaining ?: journey.remainingSec ?: (journey.plannedDurationMin * 60)
        val totalSec = (journey.plannedDurationMin * 60).coerceAtLeast(1)
        val progress = (1f - remainingSec.toFloat() / totalSec).coerceIn(0f, 1f)
        val remainingLabel = formatRemaining(remainingSec, isPaused)

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(24.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_bullet_train),
                        contentDescription = null,
                        modifier = GlanceModifier.padding(end = 8.dp),
                    )
                    Text(
                        text = journey.startStation.name + " → " + journey.endStation.name,
                        style = TextStyle(
                            fontWeight = FontWeight.Bold,
                            color = GlanceTheme.colors.onSurface,
                        ),
                        maxLines = 1,
                    )
                }
                Text(
                    text = LocalContext.current.getString(R.string.widget_heading_to, journey.endStation.city),
                    style = TextStyle(
                        fontWeight = FontWeight.Medium,
                        color = GlanceTheme.colors.onSurfaceVariant,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = remainingLabel,
                    style = TextStyle(
                        fontWeight = FontWeight.Bold,
                        color = GlanceTheme.colors.primary,
                    ),
                    modifier = GlanceModifier.padding(top = 4.dp),
                    maxLines = 1,
                )
                LinearProgressIndicator(
                    progress = progress,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    color = GlanceTheme.colors.primary,
                    backgroundColor = GlanceTheme.colors.secondaryContainer,
                )
            }
        }
    }

    @Composable
    private fun IdleContent() {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(24.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = GlanceModifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = LocalContext.current.getString(R.string.widget_idle_title),
                    style = TextStyle(color = GlanceTheme.colors.onSurface),
                )
                Text(
                    text = LocalContext.current.getString(R.string.widget_idle_action),
                    style = TextStyle(
                        fontWeight = FontWeight.Bold,
                        color = GlanceTheme.colors.onPrimaryContainer,
                    ),
                    modifier = GlanceModifier
                        .padding(top = 8.dp)
                        .background(GlanceTheme.colors.primaryContainer)
                        .cornerRadius(16.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }

    @Composable
    private fun formatRemaining(totalSeconds: Int, isPaused: Boolean): String {
        val minutes = ((totalSeconds + 59) / 60).coerceAtLeast(1)
        val base = LocalContext.current.getString(R.string.focus_estimated_time, minutes)
        return if (isPaused) {
            "$base · ${LocalContext.current.getString(R.string.focus_paused_badge)}"
        } else {
            base
        }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetDependencies {
    fun journeyRepository(): JourneyRepository
    fun journeyTimerService(): JourneyTimerService
}
