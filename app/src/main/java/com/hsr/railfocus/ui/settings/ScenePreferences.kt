package com.hsr.railfocus.ui.settings

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NotificationImportant
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhoneDisabled
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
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

@Composable
internal fun ScenePreferenceSummary(type: FocusType) {
    val mode = dndChoices.firstOrNull { it.key == type.dndMode }
    val summary = listOfNotNull(
        stringResource(mode?.label ?: R.string.settings_dnd_off),
        if (type.pausedAppPackages.isNotEmpty()) {
            stringResource(R.string.scene_summary_pause, type.pausedAppPackages.size)
        } else null,
        if (type.keepScreenOn) stringResource(R.string.scene_summary_screen) else null,
    )

    // 卡片只展示主要设置。辅助阅读仍能逐项读出优先提醒下的放行规则。
    val descriptions = summary.toMutableList()
    if (type.dndMode == DND_PRIORITY) {
        val calls = callChoices.firstOrNull { it.key == type.callFilter } ?: callChoices.first()
        descriptions += stringResource(R.string.settings_call_summary, stringResource(calls.label))
        val count = type.allowedAppPackages.split(',').count { it.isNotBlank() }
        descriptions += when {
            !type.allowNotifications -> stringResource(R.string.settings_notifications_muted)
            count > 0 -> stringResource(R.string.settings_app_whitelist_selected_count, count)
            else -> stringResource(R.string.settings_app_whitelist_all_apps)
        }
        if (type.allowNotifications && type.muteNotificationPreview) {
            descriptions += stringResource(R.string.settings_mute_preview)
        }
        if (allowsRepeatOverride(type.callFilter) && type.allowRepeatedCalls) {
            descriptions += stringResource(R.string.settings_call_repeat)
        }
        if (type.callFilter != "EVERYONE" && type.autoReplySms) {
            descriptions += stringResource(R.string.settings_auto_reply_sms)
        }
    }
    Text(
        text = summary.joinToString(" · "),
        modifier = Modifier.clearAndSetSemantics { this[SemanticsProperties.ContentDescription] = descriptions },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
