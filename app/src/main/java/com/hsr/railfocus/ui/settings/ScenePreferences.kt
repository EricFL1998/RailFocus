package com.hsr.railfocus.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PhoneCallback
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NotificationImportant
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PhoneDisabled
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.FocusType

internal data class PreferenceChoice(val key: String, @StringRes val label: Int, val icon: ImageVector)

internal const val DND_OFF = "OFF"
internal const val DND_PRIORITY = "PRIORITY"
internal const val DND_ALARMS = "ALARMS_ONLY"
internal const val DND_SILENCE = "TOTAL_SILENCE"

internal val dndChoices = listOf(
    PreferenceChoice(DND_PRIORITY, R.string.settings_dnd_priority, Icons.Default.FilterAlt),
    PreferenceChoice(DND_ALARMS, R.string.settings_dnd_alarms, Icons.Default.Alarm),
    PreferenceChoice(DND_SILENCE, R.string.settings_dnd_total_silence, Icons.AutoMirrored.Filled.VolumeOff),
)

internal val callChoices = listOf(
    PreferenceChoice("STARRED", R.string.settings_call_starred, Icons.Default.Stars),
    PreferenceChoice("CONTACTS", R.string.settings_call_contacts, Icons.Default.Contacts),
    PreferenceChoice("EVERYONE", R.string.settings_call_everyone, Icons.Default.Groups),
    PreferenceChoice("NONE", R.string.settings_call_none, Icons.Default.PhoneDisabled),
)

internal fun allowsRepeatOverride(filter: String) = filter == "CONTACTS" || filter == "STARRED"

internal fun notificationIcon(allowed: Boolean, hasWhitelist: Boolean) = when {
    !allowed -> Icons.Default.NotificationsOff
    hasWhitelist -> Icons.Default.NotificationImportant
    else -> Icons.Default.Notifications
}

// 黑、白前景对比度相等时，背景相对亮度约为 0.179。
internal fun Color.sceneForeground(): Color = if (luminance() > 0.179f) Color.Black else Color.White

internal fun String.notificationPackages() = split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

internal data class RuleStatus(
    @StringRes val title: Int,
    val icon: ImageVector,
    val restricted: Boolean,
    val value: String,
    val description: String,
    val extras: List<Pair<ImageVector, String>>,
)

@Composable
internal fun FocusType.notificationStatus(count: Int) = RuleStatus(
    title = R.string.scene_notifications,
    icon = notificationIcon(allowNotifications, count > 0),
    restricted = !allowNotifications || count > 0,
    value = when {
        !allowNotifications -> stringResource(R.string.scene_short_muted)
        count > 0 -> stringResource(R.string.scene_summary_apps, count)
        else -> stringResource(R.string.settings_app_whitelist_all_apps)
    },
    description = when {
        !allowNotifications -> stringResource(R.string.settings_notifications_muted)
        count > 0 -> stringResource(R.string.settings_app_whitelist_selected_count, count)
        else -> stringResource(R.string.scene_all_notifications)
    },
    extras = listOfNotNull(
        if (allowNotifications && muteNotificationPreview) {
            Icons.Default.VisibilityOff to stringResource(R.string.settings_mute_preview)
        } else null,
    ),
)

@Composable
internal fun FocusType.callStatus(): RuleStatus {
    val choice = callChoices.firstOrNull { it.key == callFilter } ?: callChoices.first()
    val label = stringResource(choice.label)
    return RuleStatus(
        title = R.string.scene_calls,
        icon = if (callFilter == "NONE") Icons.Default.PhoneDisabled else Icons.Default.Call,
        restricted = callFilter != "EVERYONE",
        value = if (callFilter == "NONE") stringResource(R.string.scene_short_muted) else label,
        description = stringResource(R.string.settings_call_summary, label),
        extras = listOfNotNull(
            if (allowsRepeatOverride(callFilter) && allowRepeatedCalls) {
                Icons.AutoMirrored.Filled.PhoneCallback to stringResource(R.string.settings_call_repeat)
            } else null,
            if (callFilter != "EVERYONE" && autoReplySms) {
                Icons.Default.Sms to stringResource(R.string.settings_auto_reply_sms)
            } else null,
        ),
    )
}

/** 一项一个完整的图文组合，窄屏按项换行。附加规则在编辑行展示，读屏也能直接读到。 */
@Composable
internal fun ScenePreferenceSummary(type: FocusType) {
    val paused = type.pausedAppPackages.size
    val rules = if (type.dndMode == DND_PRIORITY) {
        val count = remember(type.allowedAppPackages) { type.allowedAppPackages.notificationPackages().size }
        listOf(type.notificationStatus(count), type.callStatus())
    } else emptyList()
    val descriptions = listOf(
        if (paused > 0) stringResource(R.string.scene_summary_pause, paused)
        else stringResource(R.string.scene_no_apps_paused),
        stringResource(if (type.keepScreenOn) R.string.scene_summary_screen else R.string.scene_screen_auto),
    ) + rules.flatMap { status ->
        listOf(status.description) + status.extras.map { it.second }
    }
    FlowRow(
        modifier = Modifier.clearAndSetSemantics { this[SemanticsProperties.ContentDescription] = descriptions },
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SceneStatus(
            Icons.Default.PauseCircle,
            if (paused > 0) stringResource(R.string.scene_short_pause, paused)
            else stringResource(R.string.scene_short_no_pause),
            active = paused > 0,
        )
        SceneStatus(
            Icons.Default.BrightnessHigh,
            stringResource(if (type.keepScreenOn) R.string.scene_short_screen else R.string.scene_short_auto),
            active = type.keepScreenOn,
        )
        for (rule in rules) {
            SceneStatus(rule.icon, rule.value, active = rule.restricted)
        }
    }
}

@Composable
private fun SceneStatus(icon: ImageVector, value: String, active: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, Modifier.size(16.dp), tint = if (active) colors.primary else colors.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
    }
}
