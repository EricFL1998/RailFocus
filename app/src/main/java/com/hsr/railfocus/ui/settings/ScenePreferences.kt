package com.hsr.railfocus.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PhoneCallback
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DoNotDisturbOff
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NotificationImportant
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhoneDisabled
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.FocusType

internal data class PreferenceChoice(val key: String, @StringRes val label: Int, val icon: ImageVector)

internal val dndChoices = listOf(
    PreferenceChoice("OFF", R.string.settings_dnd_off, Icons.Default.DoNotDisturbOff),
    PreferenceChoice("PRIORITY", R.string.settings_dnd_priority, Icons.Default.FilterAlt),
    PreferenceChoice("ALARMS_ONLY", R.string.settings_dnd_alarms, Icons.Default.Alarm),
    PreferenceChoice("TOTAL_SILENCE", R.string.settings_dnd_total_silence, Icons.AutoMirrored.Filled.VolumeOff),
)

internal val callChoices = listOf(
    PreferenceChoice("STARRED", R.string.settings_call_starred, Icons.Default.Stars),
    PreferenceChoice("CONTACTS", R.string.settings_call_contacts, Icons.Default.Contacts),
    PreferenceChoice("EVERYONE", R.string.settings_call_everyone, Icons.Default.Groups),
    PreferenceChoice("NONE", R.string.settings_call_none, Icons.Default.PhoneDisabled),
)

internal fun notificationIcon(allowed: Boolean, hasWhitelist: Boolean) = when {
    !allowed -> Icons.Default.NotificationsOff
    hasWhitelist -> Icons.Default.NotificationImportant
    else -> Icons.Default.Notifications
}

@Composable
internal fun ScenePreferenceIcons(type: FocusType) {
    val dnd = dndChoices.firstOrNull { it.key == type.dndMode } ?: dndChoices.first { it.key == "PRIORITY" }
    val calls = callChoices.firstOrNull { it.key == type.callFilter } ?: callChoices.first()
    val count = type.allowedAppPackages.split(',').count { it.isNotBlank() }
    val notifications = when {
        !type.allowNotifications -> stringResource(R.string.settings_notifications_muted)
        count > 0 -> stringResource(R.string.settings_app_whitelist_selected_count, count)
        else -> stringResource(R.string.settings_app_whitelist_all_apps)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        PreferenceIcon(dnd.icon, stringResource(dnd.label))
        PreferenceIcon(calls.icon, stringResource(R.string.settings_call_summary, stringResource(calls.label)))
        PreferenceIcon(notificationIcon(type.allowNotifications, count > 0), notifications)
        if (type.allowNotifications && type.muteNotificationPreview) {
            PreferenceIcon(Icons.Default.VisibilityOff, stringResource(R.string.settings_mute_preview))
        }
        if (type.allowRepeatedCalls) {
            PreferenceIcon(Icons.AutoMirrored.Filled.PhoneCallback, stringResource(R.string.settings_call_repeat))
        }
        if (type.autoReplySms) {
            PreferenceIcon(Icons.Default.Sms, stringResource(R.string.settings_auto_reply_sms))
        }
        if (type.keepScreenOn) {
            PreferenceIcon(Icons.Default.BrightnessHigh, stringResource(R.string.settings_keep_screen_on_label))
        }
    }
}

@Composable
private fun RowScope.PreferenceIcon(icon: ImageVector, description: String) {
    Icon(
        imageVector = icon,
        contentDescription = description,
        modifier = Modifier.weight(1f, fill = false).size(17.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
