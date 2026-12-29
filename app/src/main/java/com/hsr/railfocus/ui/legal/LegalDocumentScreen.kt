package com.hsr.railfocus.ui.legal

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.annotation.Keep
import androidx.annotation.StringRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import com.hsr.railfocus.ui.components.RailIconButton
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.components.map.AMAP_PRIVACY_URL
import com.hsr.railfocus.ui.components.weather.QWEATHER_SOURCE_URL
import com.hsr.railfocus.ui.components.weather.WeatherAttribution
import com.hsr.railfocus.ui.theme.pressScale

@Keep
@Serializable
enum class LegalDocument { TERMS, PRIVACY }

private data class Section(@param:StringRes val heading: Int, @param:StringRes val body: Int)

private data class Paragraph(val heading: String, val body: String, val sources: List<String> = emptyList())

private val terms = listOf(
    Section(R.string.terms_service_title, R.string.terms_service),
    Section(R.string.terms_account_title, R.string.terms_account),
    Section(R.string.terms_conduct_title, R.string.terms_conduct),
    Section(R.string.terms_pricing_title, R.string.terms_pricing),
    Section(R.string.terms_content_title, R.string.terms_content),
    Section(R.string.terms_exit_title, R.string.terms_exit),
    Section(R.string.terms_changes_title, R.string.terms_changes),
)

private val privacy = listOf(
    Section(R.string.privacy_account_title, R.string.privacy_account),
    Section(R.string.privacy_companions_title, R.string.privacy_companions),
    Section(R.string.privacy_location_title, R.string.privacy_location),
    Section(R.string.privacy_journal_title, R.string.privacy_journal),
    Section(R.string.privacy_permissions_title, R.string.privacy_permissions),
    Section(R.string.privacy_services_title, R.string.privacy_services),
    Section(R.string.privacy_backup_title, R.string.privacy_backup),
    Section(R.string.privacy_retention_title, R.string.privacy_retention),
    Section(R.string.privacy_rights_title, R.string.privacy_rights),
    Section(R.string.privacy_minors_title, R.string.privacy_minors),
)

@Composable
internal fun LegalLinks(
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.Center) {
        RailTextButton(onClick = onOpenTerms) { Text(stringResource(R.string.legal_terms)) }
        RailTextButton(onClick = onOpenPrivacy) { Text(stringResource(R.string.settings_privacy)) }
    }
}

/** 正文随包提供。隐私页也可在尚未获取天气时查看默认来源。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalDocumentScreen(
    document: LegalDocument,
    weatherAttributions: List<String> = emptyList(),
    onBack: () -> Unit,
) {
    val isPrivacy = document == LegalDocument.PRIVACY
    val title = stringResource(if (isPrivacy) R.string.settings_privacy else R.string.legal_terms)
    val intro = stringResource(if (isPrivacy) R.string.privacy_intro else R.string.terms_intro)
    val date = stringResource(R.string.legal_date)
    val email = stringResource(R.string.legal_contact_email)
    val sections = (if (isPrivacy) privacy else terms).map { section ->
        val sources = if (section.body == R.string.privacy_location) {
            (listOf(QWEATHER_SOURCE_URL) + weatherAttributions.filter { it.isNotBlank() }).distinct()
        } else emptyList()
        Paragraph(stringResource(section.heading), stringResource(section.body), sources)
    } + Paragraph(stringResource(R.string.legal_contact_title), stringResource(R.string.legal_contact, email))
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Black) },
                navigationIcon = {
                    val backSource = remember { MutableInteractionSource() }
                    FilledTonalIconButton(
                        onClick = onBack,
                        interactionSource = backSource,
                        modifier = Modifier.padding(start = 8.dp).pressScale(backSource),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.selection_back))
                    }
                },
                actions = {
                    RailIconButton(onClick = {
                        val text = buildString {
                            appendLine("Rail Focus $title")
                            appendLine(date)
                            appendLine(intro)
                            for ((heading, body, sources) in sections) {
                                appendLine()
                                appendLine(heading)
                                appendLine(body)
                                for (source in sources) appendLine(source)
                            }
                        }
                        scope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(title, text)))
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                Toast.makeText(context, R.string.legal_copied, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) {
                        Icon(Icons.Outlined.ContentCopy, stringResource(R.string.legal_copy))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 32.dp),
            ) {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(date, style = MaterialTheme.typography.labelLarge)
                                Text(intro, style = MaterialTheme.typography.bodyLarge, lineHeight = 26.sp)
                            }
                        }
                        for (section in sections) LegalParagraph(section)
                    }
                }
                RailTextButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", email, null)))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, R.string.legal_open_failed, Toast.LENGTH_LONG).show()
                    }
                }) {
                    Text(stringResource(R.string.legal_contact_action))
                }
            }
        }
    }
}

@Composable
private fun LegalParagraph(section: Paragraph) {
    val (heading, body, sources) = section
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = heading,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        val text = buildAnnotatedString {
            append(body)
            val index = body.indexOf(AMAP_PRIVACY_URL)
            if (index >= 0) {
                val link = LinkAnnotation.Url(
                    AMAP_PRIVACY_URL,
                    TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary)),
                )
                addLink(link, index, index + AMAP_PRIVACY_URL.length)
            }
        }
        Text(text, style = MaterialTheme.typography.bodyLarge, lineHeight = 26.sp)
        for (source in sources) {
            WeatherAttribution(source, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp))
        }
    }
}
