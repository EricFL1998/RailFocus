package com.hsr.railfocus.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.WeatherInfo
import com.hsr.railfocus.domain.model.weatherConditionIcon
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.components.weather.QWEATHER_SOURCE_URL
import com.hsr.railfocus.ui.components.weather.WeatherAttribution
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railNumberMotion
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val observationFormat = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA)

// The provider name doubles as the link to its statement. Never relabel a legacy cache entry.
private val WeatherInfo.providerAttribution: String
    get() = if ((source == "和风天气" || source == "QWeather") && QWEATHER_SOURCE_URL in attributions) {
        QWEATHER_SOURCE_URL
    } else source

internal val WeatherInfo.otherAttributions: List<String>
    get() = attributions.filter { it.isNotBlank() && it != providerAttribution }.distinct()

@Composable
internal fun StationWeatherBadge(
    weather: WeatherInfo,
    isNight: Boolean,
    shape: Shape,
    onShowDetails: () -> Unit,
) {
    val action = stringResource(R.string.weather_details)
    Surface(
        onClick = onShowDetails,
        modifier = Modifier.semantics {
            role = Role.Button
            onClick(label = action, action = null)
        },
        shape = shape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = weatherConditionIcon(weather.condition, isNight = isNight),
                    contentDescription = weather.detailedLabel,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                val degrees = weather.temperatureC.toInt()
                Text(
                    text = "$degrees°",
                    modifier = Modifier.railNumberMotion(degrees),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.ExtraBold,
                )
                if (weather.stale) {
                    Text(stringResource(R.string.weather_cached), style = MaterialTheme.typography.labelSmall)
                }
            }
            if (weather.source.isNotBlank()) {
                WeatherAttribution(
                    source = weather.providerAttribution,
                    style = MaterialTheme.typography.labelMedium,
                    qWeatherLabel = weather.source,
                    onLinkClick = { onShowDetails() },
                )
            }
        }
    }
}

@Composable
internal fun StationWeatherDialog(
    weather: WeatherInfo,
    stationName: String,
    isNight: Boolean,
    onDismiss: () -> Unit,
) {
    // A dialog has its own Android view. Keep the host's handling of external links.
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RailSmoothShape(28.dp),
        title = { Text(stringResource(R.string.weather_station_title, stationName)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = weatherConditionIcon(weather.condition, isNight = isNight),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp),
                    )
                    Text(
                        text = "${weather.temperatureC.toInt()}°C",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(weather.detailedLabel, style = MaterialTheme.typography.titleMedium)
                }
                if (weather.stale || weather.observedAt > 0) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (weather.stale) {
                            Surface(shape = RailSmoothShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text(
                                    stringResource(R.string.weather_cached),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                        if (weather.observedAt > 0) {
                            val observed = Instant.ofEpochMilli(weather.observedAt).atZone(ZoneId.systemDefault())
                            Text(stringResource(R.string.weather_observed_at, observationFormat.format(observed)))
                        }
                    }
                }
                CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                    if (weather.source.isNotBlank() || weather.otherAttributions.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.weather_source))
                            if (weather.source.isNotBlank()) {
                                WeatherAttribution(
                                    source = weather.providerAttribution,
                                    style = MaterialTheme.typography.titleSmall,
                                    qWeatherLabel = weather.source,
                                )
                            }
                        }
                        for (statement in weather.otherAttributions) {
                            WeatherAttribution(statement, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            RailTextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}
