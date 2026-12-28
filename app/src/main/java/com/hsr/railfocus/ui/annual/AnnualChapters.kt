package com.hsr.railfocus.ui.annual

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.domain.model.AnnualHighlightJourney
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.RailTextButton
import java.util.Locale

@Composable
internal fun AnnualCover(summary: AnnualSummary) {
    val colors = MaterialTheme.colorScheme
    val palette = if (colors.surface.luminance() < .5f) TicketPalette.Night else TicketPalette.Day
    Surface(color = colors.surfaceContainerLow, shape = RoundedCornerShape(32.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().background(palette.sky).padding(start = 24.dp, top = 20.dp, end = 24.dp),
            ) {
                TicketBrand(palette.lettering, "专注之旅")
                BasicText(
                    summary.year.toString(),
                    style = MaterialTheme.typography.displayLarge.copy(
                        color = palette.lettering, letterSpacing = (-4).sp, lineHeight = 1.08.em,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 86.sp, stepSize = 2.sp),
                )
            }
            AnnualLandscape(palette, animateTrain = true)
            Column(
                Modifier.fillMaxWidth().background(colors.surfaceContainerHigh).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (summary.hasJourneys) {
                    Caption("这一年，你留给专注的时间")
                    Text(
                        annualDuration(summary.totalDurationMin),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Black, color = colors.primary,
                    )
                    Text(
                        "${summary.activeDaysCount} 天里，你完成了 ${summary.totalJourneys} 趟旅程。",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                } else {
                    Text("今年还没有完成的旅程", style = MaterialTheme.typography.titleLarge)
                    Caption("回到首页，选一座想去的车站。抵达后，第一张车票就会出现在这里。")
                    if (summary.journalCount > 0) Caption("今年已写下 ${summary.journalCount} 篇手账。")
                }
            }
            summary.firstJourney?.let { trip ->
                TicketPerforation(colors.surface, colors.outlineVariant)
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    JourneyRoute("今年的第一程", trip)
                }
            }
        }
    }
    Caption(if (summary.daysRemaining == 1) "今天是年度总结开放的最后一天" else "到 12 月 31 日晚，完成的旅程都会计入总结")
}

@Composable
internal fun TicketBrand(ink: Color, label: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BulletTrainIcon(tint = ink, size = 24.dp)
        Spacer(Modifier.width(8.dp))
        BasicText(
            stringResource(R.string.app_name),
            modifier = Modifier.weight(1f).padding(end = 6.dp),
            style = LocalTextStyle.current.copy(color = ink, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 13.sp),
        )
        Text(label, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

@Composable
internal fun TicketPerforation(background: Color, dash: Color) {
    Canvas(Modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            dash, Offset(16.dp.toPx(), center.y), Offset(size.width - 16.dp.toPx(), center.y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
        )
        drawCircle(background, 9.dp.toPx(), Offset(0f, center.y))
        drawCircle(background, 9.dp.toPx(), Offset(size.width, center.y))
    }
}

@Composable
private fun JourneyRoute(label: String, trip: AnnualHighlightJourney) {
    Caption("$label  ·  ${trip.dateLabel}")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(trip.startStationName, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward, null,
            Modifier.padding(horizontal = 10.dp), tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            trip.endStationName, Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.End,
        )
    }
    Caption("${annualDistance(trip.distanceKm)}   ·   ${annualDuration(trip.durationMin)}")
}

@Composable
internal fun FootprintChapter(summary: AnnualSummary) {
    ChapterHeading(
        "列车驶过", annualDistance(summary.totalDistanceKm),
        "沿途经过 ${summary.visitedCitiesCount} 座城市，累计停靠 ${summary.funFacts.totalStationsPassed} 站次。",
    )
    if (summary.visitedProvinces.isNotEmpty()) {
        StoryPanel {
            Text("途经 ${summary.visitedProvincesCount} 个省级行政区", style = MaterialTheme.typography.titleMedium)
            Box(Modifier.widthIn(max = 255.dp).align(Alignment.CenterHorizontally)) {
                AnnualFootprintMap(summary.visitedProvinces)
            }
            Caption(summary.visitedProvinces.joinToString("  ·  "))
        }
    }
    summary.longestJourney?.let { trip ->
        StoryPanel(MaterialTheme.colorScheme.secondaryContainer) {
            JourneyRoute("最远的一程", trip)
        }
    }
    summary.topDestinationStation?.takeIf { summary.topDestinationCount > 1 }?.let { station ->
        val city = summary.topDestinationCity?.takeUnless { station.startsWith(it) }
        val destination = if (city != null) "$city · $station" else station
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Place, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Text("最常抵达 $destination  ·  ${summary.topDestinationCount} 次", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
internal fun DetailsChapter(summary: AnnualSummary) {
    val facts = summary.funFacts
    ChapterHeading("你的年度称号", summary.travelerTitle, summary.travelerTagline)
    StoryPanel(MaterialTheme.colorScheme.tertiaryContainer) {
        LabelledFact(
            Icons.Default.EventSeat,
            facts.favoriteSeat?.let { "常坐的座位  ·  $it  ·  ${facts.favoriteSeatCount} 次" } ?: "座位偏好",
            facts.seatPersonality, facts.seatPersonalityDetail,
        )
    }
    StoryPanel {
        val sameDeparture = facts.earliestDepartureLabel == facts.latestDepartureLabel
        facts.earliestDepartureLabel?.let {
            LabelledFact(Icons.Default.Schedule, if (sameDeparture) "发车时刻" else "最早出发", it, facts.earliestRouteLabel)
        }
        if (!sameDeparture) {
            facts.latestDepartureLabel?.let {
                LabelledFact(Icons.Default.Nightlight, "最晚出发", it, facts.latestRouteLabel)
            }
            Caption("以凌晨 4 点为分界，零点后的夜车计入前一晚。")
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Caption("准点率 ${facts.onTimeRatePercent}%   ·   ${facts.weekRhythmLabel}")
    }
    if (summary.totalDistanceKm > 0 || facts.equivalentCoffees > 0) {
        var comparing by rememberSaveable { mutableStateOf(false) }
        RailTextButton(onClick = { comparing = true }) {
            Text("换个角度看时间和里程")
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.padding(start = 6.dp).size(18.dp))
        }
        if (comparing) {
            AlertDialog(
                onDismissRequest = { comparing = false },
                title = { Text("旅途换算") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (facts.equivalentMovies > 0) {
                            Text("这一年的专注时长，约等于看 ${facts.equivalentMovies} 部两小时的电影。")
                        }
                        if (facts.equivalentCoffees > 0) {
                            Text("如果每次喝咖啡花 25 分钟，这些时间够喝约 ${facts.equivalentCoffees} 杯。")
                        }
                        if (summary.totalDistanceKm > 0) {
                            val percent = String.format(Locale.ROOT, "%.3f", facts.moonProgressPercent)
                            Text("把这些铁轨接起来，约是地月距离的 $percent%。")
                        }
                        if (facts.co2SavedKg > 0) {
                            val trees = if (facts.equivalentTrees > 0) "，相当于约 ${facts.equivalentTrees} 棵树一年的吸收量" else ""
                            Text("假如同样的路程乘高铁代替自驾，估算可少排放 ${facts.co2SavedKg} kg 二氧化碳$trees。")
                            Caption("按每公里 0.13 kg、每棵树每年 18 kg 粗略换算，仅作比喻。")
                        }
                    }
                },
                confirmButton = { RailTextButton(onClick = { comparing = false }) { Text("收起") } },
            )
        }
    }
}

@Composable
internal fun ChapterHeading(label: String, title: String, description: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Caption(label)
        Text(
            title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(description, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun StoryPanel(
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(shape = RoundedCornerShape(28.dp), color = color, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
internal fun Caption(text: String) {
    Text(text, color = LocalContentColor.current.copy(alpha = .8f), style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun LabelledFact(icon: ImageVector, label: String, value: String, detail: String? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, Modifier.padding(top = 2.dp).size(24.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Caption(label)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (!detail.isNullOrBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
