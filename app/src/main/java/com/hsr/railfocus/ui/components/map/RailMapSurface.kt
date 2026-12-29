package com.hsr.railfocus.ui.components.map

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.amap.api.maps.AMap
import com.amap.api.maps.MapsInitializer
import com.amap.api.maps.TextureMapView
import com.amap.api.maps.model.CustomMapStyleOptions
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.PolygonOptions
import com.hsr.railfocus.BuildConfig
import com.hsr.railfocus.R
import com.hsr.railfocus.data.preferences.MapChoice
import kotlinx.coroutines.delay

@Composable
private fun isConnected(): Boolean {
    val manager = LocalContext.current.getSystemService(ConnectivityManager::class.java)
    fun online() = manager.getNetworkCapabilities(manager.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    val connected by produceState(remember(manager) { online() }, manager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { value = true }
            override fun onLost(network: Network) { value = online() }
        }
        manager.registerDefaultNetworkCallback(callback)
        awaitDispose { manager.unregisterNetworkCallback(callback) }
    }
    return connected
}

// Do not construct the map, a coordinate converter or even a bitmap descriptor before consent.
private fun createOnlineView(context: Context): TextureMapView? {
    val app = context.applicationContext
    return try {
        MapsInitializer.updatePrivacyShow(app, true, true)
        MapsInitializer.updatePrivacyAgree(app, true)
        MapsInitializer.setProtocol(MapsInitializer.HTTPS)
        TextureMapView(context).apply { onCreate(null) }
    } catch (_: LinkageError) {
        null
    } catch (_: Exception) {
        null
    }
}

@Composable
internal fun RailMapSurface(
    modifier: Modifier,
    enableGestures: Boolean,
    labelOpacity: Float,
    logoInsetDp: Int,
    positionReady: Boolean = true,
    onMapSettled: () -> Unit = {},
    onUnavailable: (() -> Unit)? = null,
    content: @Composable (AMap, IntSize) -> Unit,
) {
    val choice = LocalMapChoice.current
    // Without a native view there is no first frame or camera return animation to wait for.
    @Composable
    fun MapStatus(message: Int? = null, retry: (() -> Unit)? = null) {
        LaunchedEffect(choice, onUnavailable != null) {
            if (choice != MapChoice.Loading) onMapSettled()
            onUnavailable?.invoke()
        }
        Box(
            modifier.background(MaterialTheme.colorScheme.background).padding(bottom = logoInsetDp.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (retry != null) {
                TextButton(onClick = retry) { Text(stringResource(R.string.amap_retry)) }
            } else if (message != null) {
                Text(
                    stringResource(message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (choice != MapChoice.Amap) {
        MapStatus(when (choice) {
            MapChoice.Disabled -> R.string.amap_disabled
            MapChoice.Unavailable -> R.string.amap_unavailable
            else -> null
        })
        return
    }
    if (!isConnected()) {
        MapStatus(R.string.amap_no_network)
        return
    }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var attempt by remember { mutableIntStateOf(0) }
    var timedOut by remember(context, lifecycle, attempt) { mutableStateOf(false) }
    val view = if (timedOut) null else remember(context, lifecycle, attempt) { createOnlineView(context) }
    val map = remember(view) { view?.map }
    if (view == null || map == null) {
        MapStatus(retry = { attempt++ })
        return
    }
    key(view) {
        var size by remember { mutableStateOf(IntSize.Zero) }
        var loaded by remember { mutableStateOf(false) }
        var ready by remember { mutableStateOf(false) }
        val rendered by rememberUpdatedState(onMapSettled)
        val dark = isDarkMapTheme(MaterialTheme.colorScheme.background)
        val paper = if (dark) Color(0xFF0B0F0C) else Color(0xFFF3EEE4)
        val density = LocalDensity.current.density
        DisposableEffect(view) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> view.onResume()
                    Lifecycle.Event.ON_PAUSE -> view.onPause()
                    else -> Unit
                }
            }
            map.setOnMapLoadedListener { loaded = true }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                map.setOnMapLoadedListener(null)
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
                view.onDestroy()
            }
        }
        LaunchedEffect(loaded) {
            if (loaded) return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                delay(20_000)
                if (!loaded) timedOut = true
            }
        }
        LaunchedEffect(loaded, positionReady, size != IntSize.Zero) {
            if (!loaded || !positionReady || ready || size == IntSize.Zero) return@LaunchedEffect
            // The network can continue filling tiles after AMap has created the GL surface.
            // Wait for the camera update to reach the view, without forcing a full map readback.
            withFrameNanos { }
            ready = true
            rendered()
        }
        DisposableEffect(dark) {
            view.setBackgroundColor(paper.toArgb())
            val style = if (dark) BuildConfig.AMAP_NIGHT_STYLE_ID else BuildConfig.AMAP_DAY_STYLE_ID
            map.mapType = if (dark) AMap.MAP_TYPE_NIGHT else AMap.MAP_TYPE_NORMAL
            if (style.isNotEmpty()) {
                map.setCustomMapStyle(CustomMapStyleOptions().setEnable(true).setStyleId(style))
            }
            map.showBuildings(false)
            map.showIndoorMap(false)
            map.isTrafficEnabled = false
            map.setRoadArrowEnable(false)
            map.setTouchPoiEnable(false)
            map.setOnMarkerClickListener { true }
            onDispose {
                if (style.isNotEmpty()) map.setCustomMapStyle(CustomMapStyleOptions().setEnable(false))
            }
        }
        // Keep the original warm paper / dark green cast below route strokes and pins.
        DisposableEffect(dark, labelOpacity, loaded) {
            val styled = if (dark) BuildConfig.AMAP_NIGHT_STYLE_ID else BuildConfig.AMAP_DAY_STYLE_ID
            val focus = labelOpacity < 0.6f
            if (loaded) map.showMapText(!focus || styled.isNotEmpty())
            val tint = if (styled.isEmpty()) {
                val alpha = (if (dark) 108 else 60) + if (focus) 30 else 0
                map.addPolygon(
                    PolygonOptions().add(
                        LatLng(75.0, 25.0), LatLng(75.0, 179.0),
                        LatLng(-40.0, 179.0), LatLng(-40.0, 25.0),
                    ).strokeWidth(0f).fillColor(ColorUtils.setAlphaComponent(paper.toArgb(), alpha))
                        .zIndex(0f),
                )
            } else null
            onDispose { tint?.remove() }
        }
        LaunchedEffect(enableGestures, logoInsetDp, size, density) {
            map.uiSettings.apply {
                isZoomControlsEnabled = false
                isCompassEnabled = false
                isScaleControlsEnabled = false
                isIndoorSwitchEnabled = false
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
                isScrollGesturesEnabled = enableGestures
                isZoomGesturesEnabled = enableGestures
                if (size.height > 0) {
                    setLogoBottomMargin(((logoInsetDp + 4) * density).toInt().coerceIn(0, size.height / 2))
                }
            }
        }
        AndroidView(
            factory = { view },
            modifier = modifier.onSizeChanged { size = it }.drawWithContent {
                drawContent()
                if (!ready) drawRect(paper)
            },
        )
        if (size != IntSize.Zero) content(map, size)
    }
}
