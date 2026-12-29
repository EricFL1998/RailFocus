package com.hsr.railfocus.ui.components.weather

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import com.hsr.railfocus.R

internal const val QWEATHER_SOURCE_URL = "https://developer.qweather.com/attribution.html"

/** Only the known attribution URL has a short label. Keep other providers' statements intact. */
@Composable
internal fun WeatherAttribution(
    source: String,
    style: TextStyle,
    qWeatherLabel: String = stringResource(R.string.privacy_weather_source),
    onLinkClick: LinkInteractionListener? = null,
) {
    if (!source.startsWith("https://")) {
        Text(source, style = style)
        return
    }
    val linkStyle = TextLinkStyles(SpanStyle(
        color = MaterialTheme.colorScheme.primary,
        textDecoration = TextDecoration.Underline,
    ))
    Text(
        text = buildAnnotatedString {
            withLink(LinkAnnotation.Url(source, linkStyle, onLinkClick)) {
                append(if (source == QWEATHER_SOURCE_URL) qWeatherLabel else source)
            }
        },
        style = style,
    )
}
