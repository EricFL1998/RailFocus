package com.hsr.railfocus.ui.components.map

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.amap.api.maps.MapsInitializer
import com.hsr.railfocus.R
import com.hsr.railfocus.data.preferences.MapChoice
import com.hsr.railfocus.data.preferences.MapConsentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

internal const val AMAP_PRIVACY_URL = "https://lbs.amap.com/pages/privacy/"

@HiltViewModel
class MapConsentViewModel @Inject constructor(
    private val repository: MapConsentRepository,
) : ViewModel() {
    val choice = repository.choice

    fun select(online: Boolean) {
        viewModelScope.launch { repository.select(online) }
    }
}

internal val LocalMapChoice = compositionLocalOf { MapChoice.Unavailable }
internal val LocalSelectMap = compositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
internal fun MapPreferences(content: @Composable () -> Unit) {
    val model: MapConsentViewModel = hiltViewModel()
    val choice by model.choice.collectAsStateWithLifecycle(MapChoice.Loading)
    val app = LocalContext.current.applicationContext
    var previouslyEnabled by remember { mutableStateOf(false) }
    LaunchedEffect(choice) {
        if (previouslyEnabled && choice == MapChoice.Disabled) MapsInitializer.updatePrivacyAgree(app, false)
        previouslyEnabled = choice == MapChoice.Amap
    }
    CompositionLocalProvider(
        LocalMapChoice provides choice,
        LocalSelectMap provides model::select,
        content = content,
    )
}

@Composable
internal fun MapConsentDialog(onDismiss: () -> Unit = {}) {
    val select = LocalSelectMap.current
    val uriHandler = LocalUriHandler.current
    fun choose(online: Boolean) {
        select(online)
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = { choose(false) },
        title = { Text(stringResource(R.string.amap_consent_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.amap_consent_body))
                TextButton(onClick = { uriHandler.openUri(AMAP_PRIVACY_URL) }) {
                    Text(stringResource(R.string.amap_privacy))
                }
            }
        },
        confirmButton = {
            Button(onClick = { choose(true) }) { Text(stringResource(R.string.amap_consent_accept)) }
        },
        dismissButton = {
            TextButton(onClick = { choose(false) }) { Text(stringResource(R.string.amap_consent_decline)) }
        },
    )
}
