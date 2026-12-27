package com.hsr.railfocus.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.PointF
import android.os.Bundle
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hsr.railfocus.R
import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WeightedRouteSegment
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.util.ChinaBounds
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.TrackPolyline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource

enum class MapViewport { Home, Overview, LeavingOverview, EnteringRoute, Route, LeavingRoute }

private fun baseMapColor(isDark: Boolean) = if (isDark) "#0B0F0C" else "#F3EEE4"

private fun isDarkMapTheme(background: Color): Boolean {
    val argb = background.toArgb()
    val r = (argb shr 16) and 0xff
    val g = (argb shr 8) and 0xff
    val b = argb and 0xff
    return (r * 0.299 + g * 0.587 + b * 0.114) < 128
}

/** MapLibre GL 地图组件 */
@Composable
fun MapLibreView(
    modifier: Modifier = Modifier,
    initialPosition: LatLng = LatLng(35.8617, 104.1954),
    // 非空时，“我的位置”标记临时画在该点（如路线选择中手动指定的起点），
    // 相机目标等逻辑仍以 initialPosition 为准；返回后调用方传回 null 即恢复。
    locationMarkerPosition: LatLng? = null,
    initialZoom: Double = 4.0,
    viewport: MapViewport = MapViewport.Route,
    routeOpacity: State<Float>? = null,
    minZoom: Double = 3.5,
    // 矢量底图只生成到 z10，靠 overzoom 保持高缩放下的清晰度，因此允许放得更深
    maxZoom: Double = 12.0,
    stations: List<Station> = emptyList(),
    showStationMarkers: Boolean = true,
    cameraTargetBounds: List<LatLng> = emptyList(),
    routeStations: List<Station> = emptyList(),
    // 逐段真实物理铁路折线（第 i 段对应 routeStations[i] -> routeStations[i+1]）；为空时自动回退到站间直连。
    routeSegments: List<List<GeoPoint>> = emptyList(),
    // 多条线路叠加（如总旅程视图的全部已完成区间）：按经过次数带热度色阶渲染，
    // 与 routeStations 的单条高亮路线互不影响。
    overlayRoutes: List<WeightedRouteSegment> = emptyList(),
    trainProgress: Float = 0f,
    showTrainMarker: Boolean = false,
    enableGestures: Boolean = true,
    cameraInsetLeftDp: Int = 80,
    cameraInsetTopDp: Int = 80,
    cameraInsetRightDp: Int = 80,
    cameraInsetBottomDp: Int = 80,
    // 概览只在首次拿到线路中心时取景，随后交给用户自由拖动。
    overviewCamera: Pair<LatLng, Double>? = null,
    onOverviewReturned: () -> Unit = {},
    // 专注页：隐藏当前位置点（你在车上，不在街上）
    showLocationMarker: Boolean = true,
    // 专注页：限制途经站标签数量，只保留关键站点
    maxStationLabels: Int = Int.MAX_VALUE,
    // 专注页：底图地名透明度（0~1），默认 1，专注页传 0.45 让地名退到背景
    basemapLabelOpacity: Float = 1.0f,
    // 首页初始定位是否已解析完成；false 时仍并行初始化 MapView 与样式，但暂不落位默认坐标，
    // 待真实站点就绪后一次性直达目标位置，避免冷启动时先加载南京默认瓦片再跳变。
    isInitialPositionReady: Boolean = true,
    onMapReady: (MapLibreMap) -> Unit = {},
    onMapLoaded: () -> Unit = {},
    // 样式加载完毕、相机落位真实坐标且矢量瓦片完成首帧完整渲染后触发（仅首次）
    onMapFullyRendered: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colorScheme = MaterialTheme.colorScheme

    val isDarkMode = isDarkMapTheme(colorScheme.background)
    val reduceMotion = LocalReduceMotion.current
    val onOverviewReturnedRef = rememberUpdatedState(onOverviewReturned)
    val overlayGeoJson by produceState<String?>(null, overlayRoutes, isDarkMode) {
        value = if (overlayRoutes.isEmpty()) null else withContext(Dispatchers.Default) {
            buildOverlayGeoJson(overlayRoutes, isDarkMode)
        }
    }

    val primaryContainerArgb = remember(colorScheme) { colorScheme.primaryContainer.toArgb() }
    val onPrimaryContainerArgb = remember(colorScheme) { colorScheme.onPrimaryContainer.toArgb() }
    val primaryArgb = remember(colorScheme) { colorScheme.primary.toArgb() }
    val onPrimaryArgb = remember(colorScheme) { colorScheme.onPrimary.toArgb() }
    val surfaceContainerLowestArgb = remember(colorScheme) { colorScheme.surfaceContainerLowest.toArgb() }
    val onSurfaceArgb = remember(colorScheme) { colorScheme.onSurface.toArgb() }
    val outlineVariantArgb = remember(colorScheme) { colorScheme.outlineVariant.toArgb() }

    // 跨页面复用 MapView：导航往返不再反复创建原生 GL 上下文。
    // 池中实例在离开组合时回收（不销毁），Activity 销毁时统一 onDestroy。
    // 注意：必须在构造 MapView 之前同步调用 MapLibre.getInstance(...)，
    // 不能放到 DisposableEffect 中（DisposableEffect 在组合提交后才执行）。
    val mapView = remember {
        MapLibre.getInstance(context.applicationContext)
        registerLowMemoryCallback(context.applicationContext)
        acquirePooledMapView() ?: MapView(
            context,
            org.maplibre.android.maps.MapLibreMapOptions.createFromAttributes(context)
                .textureMode(true)
                // 关闭本地 24px 非 SDF 汉字回退，直接使用 assets/glyphs/NotoSansSC 的 4× 超采样高精度 SDF PBF，
                // 彻底消除高分屏底图地名锯齿与硬边描边
                .localIdeographFontFamilyEnabled(false)
                .apply {
                    // 首页已知初始坐标时直接在建图阶段设定初始相机，跳过默认 (0,0) z0 空海面瓦片解码
                    if (overviewCamera != null) {
                        camera(CameraPosition.Builder().target(overviewCamera.first).zoom(overviewCamera.second).build())
                    } else if (viewport == MapViewport.Home && isInitialPositionReady) {
                        camera(
                            CameraPosition.Builder()
                                .target(initialPosition)
                                .zoom(8.0)
                                .build()
                        )
                    }
                }
        ).apply { onCreate(Bundle()) }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                // ON_DESTROY 与 onDispose 都可能触发，统一走幂等销毁
                Lifecycle.Event.ON_DESTROY -> destroyPooledMapViews()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
                // Activity 销毁：池中实例与当前实例一并销毁（幂等）
                destroyPooledMapViews()
                destroyMapView(mapView)
            } else {
                // 导航离开组合：回收到池中，供下一个地图页复用
                recycleMapView(mapView)
            }
        }
    }

    var styleLoaded by remember(mapView) { mutableStateOf(loadedMapThemes[mapView]) }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var lastAnimatedPosition by remember { mutableStateOf<LatLng?>(null) }
    var lastCenteredHomeTarget by remember { mutableStateOf<LatLng?>(null) }
    var hasExitedFromRoute by remember { mutableStateOf(false) }
    var lastAppliedGestures by remember { mutableStateOf<Boolean?>(null) }
    var minMaxZoomApplied by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    var latchedBounds by remember { mutableStateOf<List<LatLng>>(emptyList()) }
    var latchedStations by remember { mutableStateOf<List<Station>>(emptyList()) }
    var latchedSegments by remember { mutableStateOf<List<List<GeoPoint>>>(emptyList()) }
    val latchedSegmentTracks = remember(latchedSegments, enableGestures, showTrainMarker) {
        if (enableGestures && !showTrainMarker) emptyList() else latchedSegments.map { TrackPolyline(it) }
    }
    var contentReadyForCamera by remember { mutableStateOf(true) }
    var targetCameraState by remember { mutableStateOf<Pair<LatLng, Double>?>(null) }
    var lastFramedBounds by remember { mutableStateOf<List<LatLng>>(emptyList()) }
    var lastFramedInsets by remember { mutableStateOf<List<Int>?>(null) }

    // 框选计算决定缩放，专注时还要把中心投影到面板上方的可见区域。
    // 边距和目标位置合并进同一次相机更新，选线时仍沿用零边距。
    val cameraInsets = listOf(cameraInsetLeftDp, cameraInsetTopDp, cameraInsetRightDp, cameraInsetBottomDp)
    val routePadding = remember(cameraInsets, showTrainMarker) {
        val density = context.resources.displayMetrics.density.toDouble()
        if (showTrainMarker) DoubleArray(4) { cameraInsets[it] * density } else DoubleArray(4)
    }
    LaunchedEffect(mapInstance, latchedBounds, routePadding) {
        val map = mapInstance ?: return@LaunchedEffect
        if (lastAnimatedPosition == null && latchedBounds.isNotEmpty()) {
            val pos = computeFramedCameraPosition(
                map = map,
                context = context,
                cameraTargetBounds = latchedBounds,
                cameraInsetLeftDp = cameraInsetLeftDp,
                cameraInsetTopDp = cameraInsetTopDp,
                cameraInsetRightDp = cameraInsetRightDp,
                cameraInsetBottomDp = cameraInsetBottomDp,
                viewportPadding = routePadding,
            )
            pos?.let {
                map.moveCamera(CameraUpdateFactory.newCameraPosition(it))
                lastAnimatedPosition = it.target
            }
        }
    }

    LaunchedEffect(
        cameraTargetBounds,
        routeStations,
        routeSegments,
        mapInstance,
        enableGestures,
        cameraInsetLeftDp,
        cameraInsetTopDp,
        cameraInsetRightDp,
        cameraInsetBottomDp
    ) {
        if (cameraTargetBounds.isNotEmpty()) {
            val isInitialEntry = latchedBounds.isEmpty()
            val boundsChanged = latchedBounds != cameraTargetBounds
            latchedBounds = cameraTargetBounds
            latchedStations = routeStations
            latchedSegments = routeSegments

            // 仅列车跟随模式需要预判全程缩放级别，选线时由 frameCamera 一次计算并应用。
            targetCameraState = if (enableGestures) null else mapInstance?.let { map ->
                calculateTargetCameraState(
                    map = map,
                    context = context,
                    cameraTargetBounds = cameraTargetBounds,
                    cameraInsetLeftDp = cameraInsetLeftDp,
                    cameraInsetTopDp = cameraInsetTopDp,
                    cameraInsetRightDp = cameraInsetRightDp,
                    cameraInsetBottomDp = cameraInsetBottomDp
                )
            }

            if (!isInitialEntry && boundsChanged && viewport == MapViewport.Route) {
                contentReadyForCamera = false
                delay(150)
                contentReadyForCamera = true
            } else {
                contentReadyForCamera = true
            }
        }
    }

    var isMovingToRoute by remember { mutableStateOf(false) }
    var isMovingToHome by remember { mutableStateOf(false) }
    var wasRouteActive by remember { mutableStateOf(false) }
    var appliedHomeMinZoom by remember { mutableStateOf<Double?>(null) }

    // 相机监听器里按值捕获 Compose 参数会拿到注册时的旧值，全部经 rememberUpdatedState 读取
    val viewportRef = rememberUpdatedState(viewport)
    val locationMarkerRef = rememberUpdatedState(locationMarkerPosition)
    val initialPositionRef = rememberUpdatedState(initialPosition)
    val insetsRef = rememberUpdatedState(cameraInsets)

    // 首页边界约束 + 缩放支点。
    // 约束目标：任何缩放级别下，可视窗口（黑框）始终不越过 HOME_BOUNDS + MARGIN（红框），
    // 且拖到边界时直接拖不动（零过冲"撞墙"）。
    //
    // 机制（两层）：
    // 1. 主防线 = native 中心约束。原生拖动(moveBy)/惯性/锚点缩放(moveLatLng)路径每次
    //    应用相机时都会用 LatLngBounds 同步 constrain 相机中心（setLatLngZoom 内）——
    //    中心越不过去，视口自然拖不出红框。我们把边界设为"当前缩放下可取的中心范围"
    //    （allowedHomeCenterRange），zoom 变化时刷新。
    //    关键：必须用新鲜 zoom 刷新边界——双指缩放会连续改变 zoom，而 Kotlin 缓存的
    //    cameraPosition.zoom 手势期间不刷新（滞后会把中心卡离锚点轨迹、松手后回跳）。
    //    map.zoom（MapLibreMap.getZoom）直通 native，与投影矩阵无关，永远新鲜。
    //    （曾尝试用 projection 矩阵反推 zoom：启动/转场瞬态下矩阵与相机不一致，会
    //    推出垃圾值。已放弃。）
    // 2. 兜底 = idle 时（此时缓存已刷新）用同一套数学 jumpTo 修正残余越界。
    //
    // 事件语义（core Transform::startTransition）：拖动等即时手势每帧发 onCameraDidChange；
    // 动画过渡逐帧发 onCameraIsChanging、结束发 onCameraDidChange。
    // setLatLngBoundsForCameraTarget / moveCamera 会同步再触发相机事件，
    // 重入不加守卫会无限递归（实测 StackOverflow），全部经 cameraEventGuard 挡住。
    // native 边界状态：值为设置时的 zoom，null 表示未设置。用普通引用而非 Compose
    // state——相机回调里每帧读写，不能触发重组。
    val nativeCenterBoundsZoom = remember { DoubleRef() }
    val cameraEventGuard = remember { BooleanRef() }

    fun homeClampActive(): Boolean =
        viewportRef.value == MapViewport.Home && !isMovingToHome && !isMovingToRoute &&
            mapView.width > 0 && mapView.height > 0

    // 立即解除 native 中心约束（先更新标记再调 native：native 会同步触发相机事件重入）。
    // 时序要点：setLatLngBoundsForCameraTarget 会终止进行中的相机过渡，所以解除必须发生在
    // 转场相机动画启动之前。若交给"动画开始后的相机回调"去解除，刚启动的 easeCamera 会在
    // 同一毫秒被 native 掐掉，进入路线时表现为相机直接跳到位而不是平滑推移。
    fun releaseNativeCenterBounds(map: MapLibreMap) {
        if (nativeCenterBoundsZoom.value != null) {
            nativeCenterBoundsZoom.value = null
            map.setLatLngBoundsForCameraTarget(null)
        }
        map.uiSettings.setFocalPoint(null)
    }

    // 主防线：按当前缩放刷新 native 中心约束；离开首页或瞬态退化时清除。
    fun syncNativeCenterBounds(map: MapLibreMap, zoom: Double) {
        val w = mapView.width
        val h = mapView.height
        val density = context.resources.displayMetrics.density
        val usable = homeClampActive() && lastCenteredHomeTarget != null && viewportFitsInHomeRegion(zoom, w, h, density)
        if (!usable) {
            releaseNativeCenterBounds(map)
            return
        }
        val last = nativeCenterBoundsZoom.value
        if (last == null || kotlin.math.abs(zoom - last) > 0.01) {
            val insets = insetsRef.value
            val (latRange, lngRange) = allowedHomeCenterRange(
                zoom, w, h,
                insets[0] * density, insets[1] * density, insets[2] * density, insets[3] * density,
                density,
            )
            // 先更新标记再调 native：native 会同步触发相机事件重入
            nativeCenterBoundsZoom.value = zoom
            map.setLatLngBoundsForCameraTarget(
                LatLngBounds.from(latRange.second, lngRange.second, latRange.first, lngRange.first)
            )
        }
    }

    // 兜底：相机静止后（缓存新鲜）修正残余越界。退化瞬态交给 minZoom，不干预。
    fun clampViewportToHomeBounds(map: MapLibreMap) {
        if (!homeClampActive()) return
        val p = map.cameraPosition
        val t = p.target ?: return
        val density = context.resources.displayMetrics.density
        if (!viewportFitsInHomeRegion(p.zoom, mapView.width, mapView.height, density)) return
        val insets = insetsRef.value
        val (latRange, lngRange) = allowedHomeCenterRange(
            p.zoom, mapView.width, mapView.height,
            insets[0] * density, insets[1] * density, insets[2] * density, insets[3] * density,
            density,
        )
        val lat = t.latitude.coerceIn(latRange.first, latRange.second)
        val lng = t.longitude.coerceIn(lngRange.first, lngRange.second)
        android.util.Log.d("MapClampDebug", "clamp: t=$t, latRange=$latRange, lngRange=$lngRange, clamped=($lat, $lng)")
        if (kotlin.math.abs(lat - t.latitude) > 1e-9 || kotlin.math.abs(lng - t.longitude) > 1e-9) {
            android.util.Log.d("MapClampDebug", "CLAMPING CAMERA to ($lat, $lng)")
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lng), p.zoom))
        }
    }

    DisposableEffect(mapInstance) {
        val map = mapInstance
        if (map == null) {
            onDispose { }
        } else {
            var lastFocal: PointF? = null
            var focalCleared = true

            // 缩放支点持续跟踪"我的位置"标点的屏幕位置（双指/双击/按钮缩放都围绕它）；
            // 标点出屏时恢复默认锚点（双指中点）。
            fun updateZoomPivot() {
                var target: PointF? = null
                if (homeClampActive()) {
                    val userPos = locationMarkerRef.value ?: initialPositionRef.value
                    val dot = map.projection.toScreenLocation(userPos)
                    // 相机变化瞬态投影矩阵可能给出离谱读数：明显越界的保持现有支点不动
                    val plausible = dot.x >= -mapView.width * 2f && dot.x <= mapView.width * 3f &&
                        dot.y >= -mapView.height * 2f && dot.y <= mapView.height * 3f
                    if (!plausible) return
                    if (dot.x >= 0f && dot.x <= mapView.width && dot.y >= 0f && dot.y <= mapView.height) {
                        target = dot
                    }
                }
                if (target != null) {
                    val prev = lastFocal
                    if (prev == null || kotlin.math.abs(prev.x - target.x) > 0.5f ||
                        kotlin.math.abs(prev.y - target.y) > 0.5f
                    ) {
                        lastFocal = PointF(target.x, target.y)
                        focalCleared = false
                        map.uiSettings.setFocalPoint(lastFocal)
                    }
                } else if (!focalCleared) {
                    focalCleared = true
                    lastFocal = null
                    map.uiSettings.setFocalPoint(null)
                }
            }

            // 双指缩放/动画过渡逐帧（animated transition 发 isChanging）：刷新边界 + 支点
            val changingListener = MapView.OnCameraIsChangingListener {
                if (!cameraEventGuard.value) {
                    cameraEventGuard.value = true
                    try {
                        syncNativeCenterBounds(map, map.zoom)
                        updateZoomPivot()
                    } finally {
                        cameraEventGuard.value = false
                    }
                }
            }
            // 拖动逐帧（immediate transition 只发 didChange）：刷新边界 + 支点
            val didChangeListener = MapView.OnCameraDidChangeListener {
                if (!cameraEventGuard.value) {
                    cameraEventGuard.value = true
                    try {
                        syncNativeCenterBounds(map, map.zoom)
                        updateZoomPivot()
                    } finally {
                        cameraEventGuard.value = false
                    }
                }
            }
            // 相机静止（缓存已刷新）：先结束归位标志再布防原生边界，避免漏夹取
            val idleListener = MapLibreMap.OnCameraIdleListener {
                if (!cameraEventGuard.value) {
                    cameraEventGuard.value = true
                    try {
                        isMovingToHome = false
                        syncNativeCenterBounds(map, map.zoom)
                        updateZoomPivot()
                        // clampViewportToHomeBounds(map) -- disabled: was causing double-padding drift into the sea
                    } finally {
                        cameraEventGuard.value = false
                    }
                }
            }
            mapView.addOnCameraIsChangingListener(changingListener)
            mapView.addOnCameraDidChangeListener(didChangeListener)
            map.addOnCameraIdleListener(idleListener)
            onDispose {
                mapView.removeOnCameraIsChangingListener(changingListener)
                mapView.removeOnCameraDidChangeListener(didChangeListener)
                map.removeOnCameraIdleListener(idleListener)
            }
        }
    }

    // 原生中心约束的生命周期：离开首页时在路线相机动画开始前清除（本 effect 声明在
    // 主相机 effect 之前，同一帧重组里先执行），否则旧边界会把动画路径上的相机中心卡住；
    // 回到首页时立即按当前缩放布防，不等下一次手势。
    // 键里包含转场标志位：从路线返回时 isMovingToHome 复位会重新触发本 effect 立即布防，
    // 不留"动画结束到首次手势之间"的无约束窗口。
    LaunchedEffect(mapInstance, viewport, isMovingToHome, isMovingToRoute) {
        val map = mapInstance ?: return@LaunchedEffect
        syncNativeCenterBounds(map, map.zoom)
    }

    // 首页框选需要视图尺寸；通过 OnLayoutChangeListener 零延迟感知，避免轮询 delay(50) 拖慢首帧
    var mapSizeReady by remember { mutableStateOf(mapView.width > 0 && mapView.height > 0) }
    DisposableEffect(mapView) {
        if (mapView.width > 0 && mapView.height > 0) {
            mapSizeReady = true
            onDispose { }
        } else {
            val layoutListener = android.view.View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                if (v.width > 0 && v.height > 0) {
                    mapSizeReady = true
                }
            }
            mapView.addOnLayoutChangeListener(layoutListener)
            onDispose {
                mapView.removeOnLayoutChangeListener(layoutListener)
            }
        }
    }

    var hasPositionedInitialHomeCamera by remember { mutableStateOf(false) }
    var overviewOrigin by remember(mapView) { mutableStateOf<CameraPosition?>(null) }
    var returningFromOverview by remember(mapView) { mutableStateOf(false) }

    // 2. 核心相机指挥部：进入/退出路线或专注时各自只触发一次平滑动画
    LaunchedEffect(
        mapInstance,
        mapSizeReady,
        isInitialPositionReady,
        viewport,
        overviewCamera,
        cameraTargetBounds,
        latchedBounds,
        targetCameraState,
        contentReadyForCamera,
        cameraInsetLeftDp,
        cameraInsetTopDp,
        cameraInsetRightDp,
        cameraInsetBottomDp,
        showTrainMarker,
        // 首页抽屉只接管触摸，不要因为手势开关变化就把用户拖过的地图重新居中。
        viewport != MapViewport.Home && enableGestures,
        initialPosition
    ) {
        val map = mapInstance
        if (map == null || !mapSizeReady) {
            if (viewport == MapViewport.LeavingOverview) onOverviewReturnedRef.value()
            return@LaunchedEffect
        }
        if (viewport == MapViewport.Home && !isInitialPositionReady) return@LaunchedEffect

        // 首页相机：尽量居中"我的位置"标点；可视范围不许越过 HOME_BOUNDS + MARGIN，
        // 当前缩放放不下时定位点被夹到允许范围边缘（卡边界前提下尽量居中）。
        // 首页最小缩放 = 边界+边距刚好铺满屏幕的级别（取 maxOf：屏幕 ⊆ 边界，
        // 缩到最小时看不到边界外的空白；若取 minOf 则是整框可见，视口会露出界外）。
        // 注意 MapLibre 相机世界宽度是 512 * 2^z（512px 瓦片），且相机空间单位是 dp
        // （物理 px / density），所以换算到物理像素要乘 512 * density——不是 256。
        val density = context.resources.displayMetrics.density
        val homeBounds = homeCameraBoundsWithMargin()
        val boundsWidthPx = homeBounds.longitudeSpan / 360.0 * 512.0 * density
        val boundsHeightPx = (mercatorY(homeBounds.latitudeSouth) - mercatorY(homeBounds.latitudeNorth)) * 512.0 * density
        val frameZoom = maxOf(
            kotlin.math.log2(mapView.width / boundsWidthPx),
            kotlin.math.log2(mapView.height / boundsHeightPx),
        )
        val homeZoom = 8.0
        val (latRange, lngRange) = allowedHomeCenterRange(
            homeZoom, mapView.width, mapView.height,
            cameraInsetLeftDp * density, cameraInsetTopDp * density,
            cameraInsetRightDp * density, cameraInsetBottomDp * density,
            density,
        )
        val homeTarget = LatLng(
            initialPosition.latitude.coerceIn(latRange.first, latRange.second),
            initialPosition.longitude.coerceIn(lngRange.first, lngRange.second),
        )
        val homeCameraPosition = CameraPosition.Builder()
            .target(homeTarget)
            .zoom(homeZoom)
            .padding(
                (cameraInsetLeftDp * density).toDouble(),
                (cameraInsetTopDp * density).toDouble(),
                (cameraInsetRightDp * density).toDouble(),
                (cameraInsetBottomDp * density).toDouble(),
            )
            .build()


        // 首页时把最小缩放锁在"边界填满屏幕"的级别；进入路线/专注时恢复参数值，
        // 长路线可能需要比首页框选更小的缩放才能完整显示。
        // 同时不低于底图瓦片的最小级别（矢量瓦片 z4 起），否则缩到最小会看到空白。
        val desiredMinZoom = if (viewport == MapViewport.Home) maxOf(frameZoom, BASEMAP_MIN_ZOOM) else minZoom
        if (appliedHomeMinZoom != desiredMinZoom) {
            appliedHomeMinZoom = desiredMinZoom
            map.setMinZoomPreference(desiredMinZoom)
        }

        // 抽屉、概览和首页共用此 MapView。缩放、中心和边距由同一个原生相机动画插值。
        if (viewport == MapViewport.Overview) {
            val target = overviewCamera ?: return@LaunchedEffect
            if (overviewOrigin != null) return@LaunchedEffect
            overviewOrigin = if (hasPositionedInitialHomeCamera) map.cameraPosition else homeCameraPosition
            val position = CameraPosition.Builder()
                .target(target.first)
                .zoom(target.second)
                .padding(0.0, 0.0, 0.0, 0.0)
                .build()
            val update = CameraUpdateFactory.newCameraPosition(position)
            if (reduceMotion) map.moveCamera(update) else map.easeCamera(update, 850, true)
            return@LaunchedEffect
        }

        if (viewport == MapViewport.LeavingOverview) {
            if (returningFromOverview) return@LaunchedEffect
            val origin = overviewOrigin
            if (origin == null) {
                // 数据还未就绪就返回，地图尚未离开首页。
                onOverviewReturnedRef.value()
                return@LaunchedEffect
            }
            returningFromOverview = true
            fun finishReturn() {
                if (viewportRef.value == MapViewport.LeavingOverview) onOverviewReturnedRef.value()
            }
            val update = CameraUpdateFactory.newCameraPosition(origin)
            if (reduceMotion) {
                map.moveCamera(update)
                finishReturn()
            } else {
                map.easeCamera(update, 700, true, object : MapLibreMap.CancelableCallback {
                    override fun onFinish() = finishReturn()
                    override fun onCancel() = finishReturn()
                })
            }
            return@LaunchedEffect
        }

        // 等回程结束再恢复首页的最小缩放，保留出发前用户手动拖动过的取景。
        overviewOrigin = null
        if (returningFromOverview) {
            returningFromOverview = false
            if (viewport == MapViewport.Home && lastCenteredHomeTarget == homeTarget) {
                syncNativeCenterBounds(map, map.zoom)
                return@LaunchedEffect
            }
        }

        // 1. 初次进入主页（包括本地存储位置异步就绪）：直接居中"我的位置"，绝不播放任何移动动画
        var justCenteredDirectly = false
        if (viewport == MapViewport.Home && cameraTargetBounds.isEmpty()) {
            if (lastCenteredHomeTarget != homeTarget) {
                lastCenteredHomeTarget = homeTarget
                // 关键修复：落位前必须先清除 native 边界约束，否则 native C++ 引擎会用之前低 zoom 的旧边界将相机强行夹死在 (39.25, 125.12) 海面上
                releaseNativeCenterBounds(map)
                if (!hasExitedFromRoute) {
                    // 初次进入主页：直接 moveCamera 瞬时落位居中，0 移动动画
                    map.moveCamera(CameraUpdateFactory.newCameraPosition(homeCameraPosition))
                    justCenteredDirectly = true
                } else {
                    map.easeCamera(CameraUpdateFactory.newCameraPosition(homeCameraPosition), 500, true)
                }
            }
            hasPositionedInitialHomeCamera = true
        }

        // 2. 核心相机指挥部：从路线返回主页时保持原来的效果，平滑归位到"我的位置"居中
        if (viewport == MapViewport.Home) {
            val curPos = map.cameraPosition
            val curTarget = curPos.target
            val curZoom = curPos.zoom
            val isOffCenter = !justCenteredDirectly && (
                curTarget == null ||
                    curTarget.distanceTo(homeTarget) > 100.0 ||
                    kotlin.math.abs(curZoom - homeZoom) > 0.1
                )

            if (wasRouteActive || isOffCenter) {
                isMovingToHome = true
                hasExitedFromRoute = true
                releaseNativeCenterBounds(map)
                map.uiSettings.setFocalPoint(null)
                map.easeCamera(
                    CameraUpdateFactory.newCameraPosition(homeCameraPosition),
                    500,
                    true,
                    object : MapLibreMap.CancelableCallback {
                        override fun onFinish() {
                            isMovingToHome = false
                            syncNativeCenterBounds(map, map.zoom)
                        }

                        override fun onCancel() {
                            isMovingToHome = false
                            syncNativeCenterBounds(map, map.zoom)
                        }
                    }
                )
            } else {
                isMovingToHome = false
                syncNativeCenterBounds(map, homeZoom)
            }
            lastAnimatedPosition = homeTarget
            isMovingToRoute = false
            wasRouteActive = false
            lastFramedBounds = emptyList()
            lastFramedInsets = null
            if (cameraTargetBounds.isEmpty()) {
                latchedBounds = emptyList()
                latchedStations = emptyList()
                latchedSegments = emptyList()
                targetCameraState = null
            }
            return@LaunchedEffect
        }

        if (viewport == MapViewport.EnteringRoute && !isMovingToRoute &&
            latchedBounds.isNotEmpty() && latchedBounds == cameraTargetBounds
        ) {
            isMovingToRoute = true
            isMovingToHome = false
            wasRouteActive = true

            // 必须在动画启动前解除 native 中心约束
            releaseNativeCenterBounds(map)

            // 将平移、缩放与 padding 归零合并进单次 easeCamera 缓动（460ms），一次顺滑到位，
            // 并立即登记 lastFramedBounds / lastFramedInsets，避免转场结束时再触发二次补位动画。
            frameCamera(
                map = map,
                context = context,
                cameraTargetBounds = cameraTargetBounds,
                cameraInsetLeftDp = cameraInsetLeftDp,
                cameraInsetTopDp = cameraInsetTopDp,
                cameraInsetRightDp = cameraInsetRightDp,
                cameraInsetBottomDp = cameraInsetBottomDp,
                viewportPadding = routePadding,
                animate = true,
                duration = 460
            )
            lastFramedBounds = cameraTargetBounds
            lastFramedInsets = cameraInsets
            return@LaunchedEffect
        }

        if (viewport == MapViewport.LeavingRoute && !isMovingToHome) {
            isMovingToHome = true
            isMovingToRoute = false
            wasRouteActive = true
            hasExitedFromRoute = true
            lastFramedBounds = emptyList()
            lastFramedInsets = null

            // 与进入方向对称：解除约束要在 ease 之前，避免被随后的相机回调打断。
            releaseNativeCenterBounds(map)
            map.uiSettings.setFocalPoint(null)

            map.easeCamera(CameraUpdateFactory.newCameraPosition(homeCameraPosition), 520, true)
            return@LaunchedEffect
        }

        if (viewport == MapViewport.Route) {
            if (latchedBounds.size >= 2 && contentReadyForCamera) {
                val isFocusSession = !enableGestures
                val routeZoom = targetCameraState?.second ?: 7.0
                val isLongEnoughForFollow = routeZoom < 7.5

                // 只有在非跟随模式下才执行 frameCamera
                if (!isFocusSession || !isLongEnoughForFollow) {
                    val boundsChanged = latchedBounds != lastFramedBounds
                    val insetsSignificantlyChanged = lastFramedInsets != null &&
                        lastFramedInsets!!.zip(cameraInsets).any { (prev, curr) -> kotlin.math.abs(prev - curr) > 18 }
                    // 仅在切换路线（boundsChanged）或显著边距变化（如进入专注页）时平滑过渡；
                    // 避免刚完成入场动画就因微小浮点误差二次触发移动/缩放。
                    if (boundsChanged || insetsSignificantlyChanged) {
                        frameCamera(
                            map = map,
                            context = context,
                            cameraTargetBounds = latchedBounds,
                            cameraInsetLeftDp = cameraInsetLeftDp,
                            cameraInsetTopDp = cameraInsetTopDp,
                            cameraInsetRightDp = cameraInsetRightDp,
                            cameraInsetBottomDp = cameraInsetBottomDp,
                            viewportPadding = routePadding,
                            animate = true,
                            duration = 460
                        )
                        lastFramedBounds = latchedBounds
                        lastFramedInsets = cameraInsets
                    }
                }
                lastAnimatedPosition = map.cameraPosition.target
            }
        }
    }

    // 3. 专注阶段跟随列车，路线页淡入淡出不触发跟随。
    LaunchedEffect(
        mapInstance,
        trainProgress,
        viewport,
        enableGestures,
        latchedStations,
        latchedSegmentTracks,
        routePadding,
        targetCameraState
    ) {
        val map = mapInstance ?: return@LaunchedEffect
        if (viewport == MapViewport.Route && !enableGestures && latchedStations.size >= 2) {
            val routeZoom = targetCameraState?.second ?: 7.0
            val isLongEnoughForFollow = routeZoom < 7.5

            if (isLongEnoughForFollow) {
                val (trainPos, _) = interpolatePositionAndBearingAlongRoute(
                    routeStations = latchedStations,
                    segmentTracks = latchedSegmentTracks,
                    progress = trainProgress.coerceIn(0f, 1f),
                )
                val followZoom = 8.2

                try {
                    val followTarget = if (trainProgress >= 0.95f) {
                        latchedStations.last().let { LatLng(it.lat, it.lng) }
                    } else {
                        trainPos
                    }
                    val targetZoom = if (trainProgress >= 0.95f) 8.5 else followZoom
                    val followPos = CameraPosition.Builder()
                        .target(followTarget)
                        .zoom(targetZoom)
                        .padding(routePadding)
                        .build()
                    // 使用 easeCamera（平滑合并平移与缩放），避免 animateCamera(flyTo) 的抛物线拉远再拉近感
                    map.easeCamera(CameraUpdateFactory.newCameraPosition(followPos), 750, true)
                } catch (_: Exception) {}
            }
        }
    }

    var lastNotifiedMapReady by remember { mutableStateOf<MapLibreMap?>(null) }

    // 进度不参与 AndroidView 的依赖跟踪，图层创建时只采样一次当前透明度。
    fun currentOpacity() = Snapshot.withoutReadObservation { routeOpacity?.value ?: 1f }

    LaunchedEffect(mapInstance, styleLoaded, routeOpacity) {
        val map = mapInstance ?: return@LaunchedEffect
        if (routeOpacity == null) return@LaunchedEffect
        snapshotFlow { routeOpacity.value }.collect { opacity ->
            val style = map.style ?: return@collect
            val holder = styleStateHolders[style] ?: return@collect
            holder.updateRouteOpacity(style, opacity)
        }
    }

    val onMapFullyRenderedRef = rememberUpdatedState(onMapFullyRendered)
    var hasNotifiedFullyRendered by remember { mutableStateOf(false) }
    val readyToObserveFirstFrame = !hasNotifiedFullyRendered &&
        mapInstance != null &&
        mapSizeReady &&
        lastNotifiedMapReady === mapInstance &&
        (viewport != MapViewport.Overview || overviewOrigin != null) &&
        styleLoaded == isDarkMode &&
        isInitialPositionReady &&
        (viewport != MapViewport.Home || hasPositionedInitialHomeCamera)

    // 等样式、真实坐标和首帧相机全部到位后，再监听首帧完整渲染回调；
    // 主动 triggerRepaint() 确保即便瓦片此前已解码完毕，也必然收到一次 fully == true 回调。
    DisposableEffect(mapView, mapInstance, readyToObserveFirstFrame) {
        val map = mapInstance
        if (!readyToObserveFirstFrame || map == null) {
            onDispose { }
        } else {
            var notified = false
            lateinit var frameListener: MapView.OnDidFinishRenderingFrameListener
            lateinit var mapRenderListener: MapView.OnDidFinishRenderingMapListener

            fun notifyOnce() {
                if (notified || hasNotifiedFullyRendered) return
                notified = true
                hasNotifiedFullyRendered = true
                mapView.removeOnDidFinishRenderingFrameListener(frameListener)
                mapView.removeOnDidFinishRenderingMapListener(mapRenderListener)
                onMapFullyRenderedRef.value()
            }

            frameListener = MapView.OnDidFinishRenderingFrameListener { fully, _, _ ->
                if (fully) notifyOnce()
            }
            mapRenderListener = MapView.OnDidFinishRenderingMapListener { fully ->
                if (fully) notifyOnce()
            }

            mapView.addOnDidFinishRenderingFrameListener(frameListener)
            mapView.addOnDidFinishRenderingMapListener(mapRenderListener)
            map.triggerRepaint()

            onDispose {
                mapView.removeOnDidFinishRenderingFrameListener(frameListener)
                mapView.removeOnDidFinishRenderingMapListener(mapRenderListener)
            }
        }
    }

    Box(modifier = modifier) {
    AndroidView(
        modifier = Modifier.matchParentSize(),
        factory = { mapView },
        update = { view ->
            view.setBackgroundColor(baseMapColor(isDarkMode).toColorInt())
            view.getMapAsync { map ->
                mapInstance = map
                if (enableGestures != lastAppliedGestures) {
                    lastAppliedGestures = enableGestures
                    map.uiSettings.apply {
                        isRotateGesturesEnabled = false
                        isTiltGesturesEnabled = false
                        isScrollGesturesEnabled = enableGestures
                        isZoomGesturesEnabled = enableGestures
                        isCompassEnabled = false
                        isLogoEnabled = false
                        isAttributionEnabled = false
                    }
                }
                if (minMaxZoomApplied != (minZoom to maxZoom)) {
                    minMaxZoomApplied = minZoom to maxZoom
                    map.setMinZoomPreference(minZoom)
                    map.setMaxZoomPreference(maxZoom)
                }

                val currentStyle = map.style
                val needsStyleReload = currentStyle == null ||
                                     !currentStyle.isFullyLoaded ||
                                     styleLoaded != isDarkMode

                if (needsStyleReload) {
                    map.setStyle(Style.Builder().fromJson(createMinimalOSMStyle(isDarkMode, basemapLabelOpacity))) { style ->
                        styleLoaded = isDarkMode
                        loadedMapThemes[mapView] = isDarkMode
                        updateMapLayers(
                            style = style,
                            context = context,
                            initialPosition = if (showLocationMarker) (locationMarkerPosition ?: initialPosition) else LatLng(0.0, 0.0),
                            stations = stations,
                            showStationMarkers = showStationMarkers,
                            latchedStations = latchedStations,
                            latchedSegments = latchedSegments,
                            latchedSegmentTracks = latchedSegmentTracks,
                            overlayGeoJson = overlayGeoJson,
                            trainProgress = trainProgress,
                            showTrainMarker = showTrainMarker,
                            primaryContainerArgb = primaryContainerArgb,
                            onPrimaryContainerArgb = onPrimaryContainerArgb,
                            primaryArgb = primaryArgb,
                            onPrimaryArgb = onPrimaryArgb,
                            surfaceContainerLowestArgb = surfaceContainerLowestArgb,
                            onSurfaceArgb = onSurfaceArgb,
                            outlineVariantArgb = outlineVariantArgb,
                            isDarkMode = isDarkMode,
                            maxStationLabels = maxStationLabels,
                            basemapLabelOpacity = basemapLabelOpacity,
                            contentOpacity = currentOpacity(),
                        )
                        onMapLoaded()
                        lastNotifiedMapReady = map
                        onMapReady(map)
                    }
                } else {
                    updateMapLayers(
                        style = currentStyle,
                        context = context,
                        initialPosition = if (showLocationMarker) (locationMarkerPosition ?: initialPosition) else LatLng(0.0, 0.0),
                        stations = stations,
                        showStationMarkers = showStationMarkers,
                        latchedStations = latchedStations,
                        latchedSegments = latchedSegments,
                        latchedSegmentTracks = latchedSegmentTracks,
                        overlayGeoJson = overlayGeoJson,
                        trainProgress = trainProgress,
                        showTrainMarker = showTrainMarker,
                        primaryContainerArgb = primaryContainerArgb,
                        onPrimaryContainerArgb = onPrimaryContainerArgb,
                        primaryArgb = primaryArgb,
                        onPrimaryArgb = onPrimaryArgb,
                        surfaceContainerLowestArgb = surfaceContainerLowestArgb,
                        onSurfaceArgb = onSurfaceArgb,
                        outlineVariantArgb = outlineVariantArgb,
                        isDarkMode = isDarkMode,
                        maxStationLabels = maxStationLabels,
                        basemapLabelOpacity = basemapLabelOpacity,
                        contentOpacity = currentOpacity(),
                    )
                    if (lastNotifiedMapReady !== map) {
                        lastNotifiedMapReady = map
                        onMapLoaded()
                        onMapReady(map)
                    }
                }
            }
        }
    )
    }
}

/** 首页相机目标的可行范围（大致覆盖中国） */
// 车站网包围盒（18.2N–49.6N, 87.3E–131.2E）加少量边距。
// 必须包含用户所在位置（如双鸭山 46.6N），否则相机中心被夹在 41N，
// 放大后用户位置将永远无法进入视野。
private const val HOME_BOUNDS_NORTH = 50.5
private const val HOME_BOUNDS_EAST = 132.5
private const val HOME_BOUNDS_SOUTH = 18.0
private const val HOME_BOUNDS_WEST = 87.0

/** 边界外允许流出的一小条地图（拖到边缘时仍可见） */
private const val HOME_BOUNDS_MARGIN = 2.0

/** 主页相机的缩放下限。矢量底图 asset 实际覆盖 z0-10（见 createMinimalOSMStyle 的 source minzoom）。 */
private const val BASEMAP_MIN_ZOOM = 4.0

/** 可变的 Double? 引用：在相机回调里记录状态而不触发 Compose 重组 */
private class DoubleRef(var value: Double? = null)

/** 可变的 Boolean 引用：相机事件重入守卫，不触发 Compose 重组 */
private class BooleanRef(var value: Boolean = false)

/** 指定缩放下区域（HOME_BOUNDS + MARGIN）能否完整覆盖屏幕；不能则约束退化，不应设边界 */
private fun viewportFitsInHomeRegion(zoom: Double, viewWidthPx: Int, viewHeightPx: Int, density: Float): Boolean {
    if (viewWidthPx <= 0 || viewHeightPx <= 0) return false
    val worldPx = 512.0 * Math.pow(2.0, zoom) * density
    val regionWidthPx =
        (HOME_BOUNDS_EAST + HOME_BOUNDS_MARGIN - (HOME_BOUNDS_WEST - HOME_BOUNDS_MARGIN)) / 360.0 * worldPx
    val regionHeightPx =
        (mercatorY(HOME_BOUNDS_SOUTH - HOME_BOUNDS_MARGIN) - mercatorY(HOME_BOUNDS_NORTH + HOME_BOUNDS_MARGIN)) * worldPx
    return regionWidthPx >= viewWidthPx && regionHeightPx >= viewHeightPx
}

private fun homeCameraBoundsWithMargin(): LatLngBounds = LatLngBounds.from(
    HOME_BOUNDS_NORTH + HOME_BOUNDS_MARGIN, HOME_BOUNDS_EAST + HOME_BOUNDS_MARGIN,
    HOME_BOUNDS_SOUTH - HOME_BOUNDS_MARGIN, HOME_BOUNDS_WEST - HOME_BOUNDS_MARGIN,
)

/** Web Mercator Y 坐标（0-1，北小南大） */
private fun mercatorY(lat: Double): Double {
    val rad = Math.toRadians(lat.coerceIn(-85.0, 85.0))
    return (1.0 - Math.log(Math.tan(rad) + 1.0 / Math.cos(rad)) / Math.PI) / 2.0
}

/** Web Mercator Y 反解纬度 */
private fun invMercatorY(y: Double): Double {
    val t = Math.PI * (1.0 - 2.0 * y.coerceIn(0.0, 1.0))
    return Math.toDegrees(Math.atan(Math.sinh(t)))
}

/**
 * 指定缩放级别下相机中心的可取范围：约束可视窗口不越过 HOME_BOUNDS + MARGIN。
 * content padding 不对称时相机目标投影点偏离屏幕中心，视口四边到投影点的距离
 * 分开计算（如首页底部面板使投影点偏上，南侧可见范围更大）。
 * 某维度屏幕大于框（范围反转）时退化为框中心。
 * 世界宽度 = 512 * 2^zoom * density（MapLibre 相机空间是 512px 瓦片、dp 单位）。
 */
private fun allowedHomeCenterRange(
    zoom: Double,
    viewWidthPx: Int,
    viewHeightPx: Int,
    padLeftPx: Float,
    padTopPx: Float,
    padRightPx: Float,
    padBottomPx: Float,
    density: Float,
): Pair<Pair<Double, Double>, Pair<Double, Double>> {
    val worldPx = 512.0 * Math.pow(2.0, zoom) * density
    // 视口各边缘到相机目标投影点的距离（投影点位于 padding 后的中心）
    val westPx = (viewWidthPx + padLeftPx - padRightPx) / 2.0
    val eastPx = (viewWidthPx - padLeftPx + padRightPx) / 2.0
    val northPx = (viewHeightPx + padTopPx - padBottomPx) / 2.0
    val southPx = (viewHeightPx - padTopPx + padBottomPx) / 2.0
    var minLat = invMercatorY(mercatorY(HOME_BOUNDS_SOUTH - HOME_BOUNDS_MARGIN) - southPx / worldPx)
    var maxLat = invMercatorY(mercatorY(HOME_BOUNDS_NORTH + HOME_BOUNDS_MARGIN) + northPx / worldPx)
    if (minLat > maxLat) {
        val c = (HOME_BOUNDS_SOUTH + HOME_BOUNDS_NORTH) / 2.0
        minLat = c; maxLat = c
    }
    var minLng = HOME_BOUNDS_WEST - HOME_BOUNDS_MARGIN + westPx * 360.0 / worldPx
    var maxLng = HOME_BOUNDS_EAST + HOME_BOUNDS_MARGIN - eastPx * 360.0 / worldPx
    if (minLng > maxLng) {
        val c = (HOME_BOUNDS_WEST + HOME_BOUNDS_EAST) / 2.0
        minLng = c; maxLng = c
    }
    return (minLat to maxLat) to (minLng to maxLng)
}

private class StyleLayerStateHolder {
    var routeKey: String? = null
    var routeSegmentsRef: List<List<GeoPoint>>? = null
    var routeColor: Int = 0
    var routeOpacity: Float = -1f
    var destinationId: String? = null
    var destinationColor: Int = 0
    var destinationOpacity: Float = -1f
    var pillsKey: String? = null
    var pillsColor: Int = 0
    var pillsOpacity: Float = -1f
    val activePillImageIds: MutableSet<String> = mutableSetOf()
    var markersKey: String? = null
    var markersColor: Int = 0
    var markersOpacity: Float = -1f
    var currentLocation: LatLng? = null
    var currentLocationColor: Int = 0
    var overlayGeoJson: String? = null
    var overlayDarkMode: Boolean? = null
    var overlayOpacity: Float = -1f
    var hasTrainLayer: Boolean = false
    var lastTrainColor: Int = 0
    var lastTrainProgress: Float = Float.NaN
    var lastTrainOpacity: Float = -1f
    var lastTrainTracksRef: List<TrackPolyline>? = null
    var basemapLabelOpacity: Float = -1f
}

private val styleStateHolders = java.util.WeakHashMap<Style, StyleLayerStateHolder>()

/** 转场时只改已存在的路线图层，不重复整理站点、构造路线键或检查底图样式。 */
private fun StyleLayerStateHolder.updateRouteOpacity(style: Style, opacity: Float) {
    if (overlayGeoJson != null && overlayOpacity != opacity) {
        overlayOpacity = opacity
        style.getLayer("overlay-routes-layer")?.setProperties(PropertyFactory.lineOpacity(opacity * 0.90f))
        style.getLayer("overlay-routes-glow")?.setProperties(
            PropertyFactory.lineOpacity(opacity * if (overlayDarkMode == true) 0.34f else 0.24f)
        )
        style.getLayer("overlay-routes-core")?.setProperties(
            PropertyFactory.lineOpacity(
                Expression.product(Expression.get("coreOpacity"), Expression.literal(opacity))
            )
        )
    }
    if (routeKey != null && routeOpacity != opacity) {
        routeOpacity = opacity
        style.getLayer("route-layer")?.setProperties(PropertyFactory.lineOpacity(opacity))
        style.getLayer("route-casing")?.setProperties(PropertyFactory.lineOpacity(opacity * 0.92f))
        style.getLayer("route-glow-outer")?.setProperties(PropertyFactory.lineOpacity(opacity * 0.16f))
    }
    if (markersKey != null && markersOpacity != opacity) {
        markersOpacity = opacity
        style.getLayer("stations-layer")?.setProperties(
            PropertyFactory.circleOpacity(opacity),
            PropertyFactory.circleStrokeOpacity(opacity),
        )
    }
    if (destinationId != null && destinationOpacity != opacity) {
        destinationOpacity = opacity
        style.getLayer("destination-layer")?.setProperties(PropertyFactory.iconOpacity(opacity))
    }
    if (pillsKey != null && pillsOpacity != opacity) {
        pillsOpacity = opacity
        style.getLayer("highlighted-pill-layer")?.setProperties(PropertyFactory.iconOpacity(opacity))
    }
}

private fun updateMapLayers(
    style: Style,
    context: android.content.Context,
    initialPosition: LatLng,
    stations: List<Station>,
    showStationMarkers: Boolean,
    latchedStations: List<Station>,
    latchedSegments: List<List<GeoPoint>> = emptyList(),
    latchedSegmentTracks: List<TrackPolyline> = emptyList(),
    trainProgress: Float,
    showTrainMarker: Boolean,
    primaryContainerArgb: Int,
    onPrimaryContainerArgb: Int,
    primaryArgb: Int,
    onPrimaryArgb: Int,
    surfaceContainerLowestArgb: Int,
    onSurfaceArgb: Int,
    outlineVariantArgb: Int,
    isDarkMode: Boolean,
    maxStationLabels: Int = Int.MAX_VALUE,
    basemapLabelOpacity: Float = 1.0f,
    overlayGeoJson: String? = null,
    contentOpacity: Float = 1.0f,
) {
    val holder = styleStateHolders.getOrPut(style) { StyleLayerStateHolder() }

    // 0. 动态更新底图地名透明度（无需整包重载样式）
    if (holder.basemapLabelOpacity != basemapLabelOpacity) {
        holder.basemapLabelOpacity = basemapLabelOpacity
        style.getLayer("place-city")?.setProperties(PropertyFactory.textOpacity(basemapLabelOpacity))
        style.getLayer("place-town")?.setProperties(PropertyFactory.textOpacity(basemapLabelOpacity))
    }

    val currentRouteKey = if (latchedStations.size >= 2) {
        latchedStations.joinToString(separator = ",") { it.id }
    } else null

    // 1. 路线 Polyline：Material 3 Expressive 轨道外框 + 品牌主色核心 + 柔和辉光
    val casingColor = if (isDarkMode) "#0B0F0C".toColorInt() else "#FFFDF8".toColorInt()
    if (latchedStations.size >= 2) {
        if (holder.routeKey != currentRouteKey || holder.routeSegmentsRef !== latchedSegments || holder.routeColor != primaryArgb) {
            holder.routeKey = currentRouteKey
            holder.routeSegmentsRef = latchedSegments
            holder.routeColor = primaryArgb
            holder.routeOpacity = contentOpacity
            addRoutePolyline(style, latchedStations, latchedSegments, primaryArgb, casingColor, contentOpacity)
        }
    } else {
        if (holder.routeKey != null) {
            holder.routeKey = null
            holder.routeSegmentsRef = null
            removeSourceAndLayer(style, "route-source", "route-layer", "route-casing", "route-glow-outer")
        }
    }

    // 2. 多线路叠加层（总旅程视图）：按物理区间经过次数分级着色的三层轨道（外发光 + 彩轨主线 + 稀有炽芯）
    if (overlayGeoJson != null) {
        if (holder.overlayGeoJson !== overlayGeoJson || holder.overlayDarkMode != isDarkMode) {
            holder.overlayGeoJson = overlayGeoJson
            holder.overlayDarkMode = isDarkMode
            holder.overlayOpacity = contentOpacity
            addOverlayRoutes(style, overlayGeoJson, isDarkMode, contentOpacity)
        }
    } else if (holder.overlayGeoJson != null) {
        holder.overlayGeoJson = null
        holder.overlayDarkMode = null
        removeSourceAndLayer(
            style,
            "overlay-routes-source",
            "overlay-routes-core",
            "overlay-routes-layer",
            "overlay-routes-glow",
        )
    }

    // 3. 当前位置标点：Material 3 Expressive 三层同心色调信标
    if (holder.currentLocation != initialPosition || holder.currentLocationColor != primaryArgb) {
        holder.currentLocation = initialPosition
        holder.currentLocationColor = primaryArgb
        updateCurrentLocationMarker(style, initialPosition, primaryArgb, primaryContainerArgb, surfaceContainerLowestArgb)
    }

    // 4. 站点标记：矢量圆环途经站节点（清晰贴合弯曲铁路线）
    val startStationId = latchedStations.firstOrNull()?.id
    val endStationId = latchedStations.lastOrNull()?.id
    val intermediateStations = if (showStationMarkers && latchedStations.size > 2) {
        latchedStations.subList(1, latchedStations.size - 1)
    } else emptyList()

    val backgroundMarkers = if (showStationMarkers && stations.isNotEmpty()) {
        stations.filter { station ->
            station.id != startStationId &&
            station.id != endStationId &&
            (station.lat != initialPosition.latitude || station.lng != initialPosition.longitude)
        }
    } else emptyList()

    val allMarkersToShow = if (backgroundMarkers.isEmpty()) {
        intermediateStations
    } else {
        (intermediateStations + backgroundMarkers).distinctBy { it.id }
    }
    val currentMarkersKey = "${allMarkersToShow.size}-$startStationId-$endStationId-$showStationMarkers"
    if (holder.markersKey != currentMarkersKey || holder.markersColor != primaryArgb) {
        holder.markersKey = currentMarkersKey
        holder.markersColor = primaryArgb
        holder.markersOpacity = contentOpacity
        addStationMarkers(style, allMarkersToShow, true, primaryArgb, surfaceContainerLowestArgb, contentOpacity)
    }

    // 5. 终点图钉标记：Material 3 Expressive 定制主题色圆润信标
    val currentDestination = latchedStations.lastOrNull()
    if (latchedStations.size >= 2 && currentDestination != null) {
        if (holder.destinationId != currentDestination.id || holder.destinationColor != primaryArgb) {
            holder.destinationId = currentDestination.id
            holder.destinationColor = primaryArgb
            holder.destinationOpacity = contentOpacity
            addDestinationMarker(
                context = context,
                style = style,
                destination = currentDestination,
                primaryArgb = primaryArgb,
                onPrimaryArgb = onPrimaryArgb,
                haloSurfaceArgb = surfaceContainerLowestArgb,
                opacity = contentOpacity,
            )
        }
    } else {
        if (holder.destinationId != null) {
            holder.destinationId = null
            holder.destinationColor = 0
            removeSourceAndLayer(style, "destination-source", "destination-layer")
        }
    }

    // 6. 路线高亮车站药丸 (Pills)：终点站主色高亮 + 途经/起点站柔和表面胶囊 + 底部圆润指示小尖
    if (latchedStations.size >= 2) {
        val currentPillsKey = "$currentRouteKey|$showTrainMarker|$primaryContainerArgb|$surfaceContainerLowestArgb|$maxStationLabels"
        if (holder.pillsKey != currentPillsKey || holder.pillsColor != primaryArgb) {
            holder.pillsKey = currentPillsKey
            holder.pillsColor = primaryArgb
            holder.pillsOpacity = contentOpacity
            addRouteStationPills(
                context = context,
                style = style,
                stations = if (showTrainMarker) listOf(latchedStations.last()) else latchedStations,
                destinationId = latchedStations.last().id,
                surfaceBgColor = surfaceContainerLowestArgb,
                surfaceTextColor = onSurfaceArgb,
                primaryBgColor = primaryArgb,
                primaryTextColor = onPrimaryArgb,
                dotColor = primaryArgb,
                borderColor = outlineVariantArgb,
                opacity = contentOpacity,
                maxLabels = maxStationLabels,
                activeImageIds = holder.activePillImageIds,
            )
        }
    } else {
        if (holder.pillsKey != null) {
            holder.pillsKey = null
            removeSourceAndLayer(style, "highlighted-pill-source", "highlighted-pill-layer")
            holder.activePillImageIds.forEach { oldId -> style.removeImage(oldId) }
            holder.activePillImageIds.clear()
        }
    }

    holder.updateRouteOpacity(style, contentOpacity)

    // 7. 动态列车标点：Material 3 Expressive 悬浮导航圆盘 + 航向动车箭头
    if (showTrainMarker && latchedStations.size >= 2) {
        if (
            !holder.hasTrainLayer ||
            holder.lastTrainColor != primaryArgb ||
            holder.lastTrainProgress != trainProgress ||
            holder.lastTrainOpacity != contentOpacity ||
            holder.lastTrainTracksRef !== latchedSegmentTracks
        ) {
            updateTrainMarker(
                context = context,
                style = style,
                routeStations = latchedStations,
                segmentTracks = latchedSegmentTracks,
                progress = trainProgress,
                showTrainMarker = true,
                primaryArgb = primaryArgb,
                shieldSurfaceArgb = surfaceContainerLowestArgb,
                opacity = contentOpacity,
            )
            holder.hasTrainLayer = true
            holder.lastTrainColor = primaryArgb
            holder.lastTrainProgress = trainProgress
            holder.lastTrainOpacity = contentOpacity
            holder.lastTrainTracksRef = latchedSegmentTracks
        }
    } else if (holder.hasTrainLayer) {
        holder.hasTrainLayer = false
        holder.lastTrainColor = 0
        holder.lastTrainProgress = Float.NaN
        holder.lastTrainOpacity = -1f
        holder.lastTrainTracksRef = null
        removeSourceAndLayer(style, "train-source", "train-layer")
    }
}

private const val CAMERA_FRAME_MARGIN_DP = 24

private fun computeFramedCameraPosition(
    map: MapLibreMap,
    context: android.content.Context,
    cameraTargetBounds: List<LatLng>,
    cameraInsetLeftDp: Int,
    cameraInsetTopDp: Int,
    cameraInsetRightDp: Int,
    cameraInsetBottomDp: Int,
    viewportPadding: DoubleArray = DoubleArray(4),
    forcedZoom: Double? = null,
): CameraPosition? {
    if (cameraTargetBounds.isEmpty()) return null
    if (cameraTargetBounds.size == 1) {
        return CameraPosition.Builder()
            .target(cameraTargetBounds.first())
            .zoom(forcedZoom ?: 8.0)
            .padding(viewportPadding)
            .build()
    }

    val density = context.resources.displayMetrics.density
    val pLeft = ((cameraInsetLeftDp + CAMERA_FRAME_MARGIN_DP) * density).toInt()
    val pTop = ((cameraInsetTopDp + CAMERA_FRAME_MARGIN_DP) * density).toInt()
    val pRight = ((cameraInsetRightDp + CAMERA_FRAME_MARGIN_DP) * density).toInt()
    val pBottom = ((cameraInsetBottomDp + CAMERA_FRAME_MARGIN_DP) * density).toInt()

    val boundsBuilder = LatLngBounds.Builder()
    cameraTargetBounds.forEach { latLng -> boundsBuilder.include(latLng) }
    val latLngBounds = boundsBuilder.build()

    return try {
        val (target, zoom) = when {
            forcedZoom != null -> latLngBounds.center to forcedZoom
            cameraTargetBounds.size < 2 || latLngBounds.southWest == latLngBounds.northEast ->
                latLngBounds.center to 8.0
            else -> {
                val fitted = map.getCameraForLatLngBounds(
                    latLngBounds,
                    intArrayOf(pLeft, pTop, pRight, pBottom),
                )
                if (fitted?.target != null) {
                    fitted.target!! to fitted.zoom
                } else {
                    latLngBounds.center to 7.0
                }
            }
        }
        CameraPosition.Builder()
            .target(target)
            .zoom(zoom)
            .padding(viewportPadding)
            .build()
    } catch (e: Exception) {
        android.util.Log.e("MapCamera", "computeFramedCameraPosition error: ${e.message}")
        CameraPosition.Builder()
            .target(latLngBounds.center)
            .zoom(7.0)
            .padding(viewportPadding)
            .build()
    }
}

private fun frameCamera(
    map: MapLibreMap,
    context: android.content.Context,
    cameraTargetBounds: List<LatLng>,
    cameraInsetLeftDp: Int,
    cameraInsetTopDp: Int,
    cameraInsetRightDp: Int,
    cameraInsetBottomDp: Int,
    viewportPadding: DoubleArray,
    animate: Boolean = false,
    duration: Int = 460,
    forcedZoom: Double? = null
) {
    val targetPos = computeFramedCameraPosition(
        map = map,
        context = context,
        cameraTargetBounds = cameraTargetBounds,
        cameraInsetLeftDp = cameraInsetLeftDp,
        cameraInsetTopDp = cameraInsetTopDp,
        cameraInsetRightDp = cameraInsetRightDp,
        cameraInsetBottomDp = cameraInsetBottomDp,
        viewportPadding = viewportPadding,
        forcedZoom = forcedZoom,
    ) ?: return

    val update = CameraUpdateFactory.newCameraPosition(targetPos)
    if (animate) {
        map.easeCamera(update, duration, true)
    } else {
        map.moveCamera(update)
    }
}

private fun calculateTargetCameraState(
    map: MapLibreMap,
    context: android.content.Context,
    cameraTargetBounds: List<LatLng>,
    cameraInsetLeftDp: Int,
    cameraInsetTopDp: Int,
    cameraInsetRightDp: Int,
    cameraInsetBottomDp: Int
): Pair<LatLng, Double>? {
    val pos = computeFramedCameraPosition(
        map = map,
        context = context,
        cameraTargetBounds = cameraTargetBounds,
        cameraInsetLeftDp = cameraInsetLeftDp,
        cameraInsetTopDp = cameraInsetTopDp,
        cameraInsetRightDp = cameraInsetRightDp,
        cameraInsetBottomDp = cameraInsetBottomDp,
    ) ?: return null
    val target = pos.target ?: return null
    return target to pos.zoom
}

/**
 * 地图动态叠加图层的规范渲染层级（从底到顶）：
 * 线路（总旅程叠加轨 / 当前高亮路线）始终位于站点圆环、起点当前位置圆圈、终点图钉、站名药丸与列车图标之下，
 * 避免先渲染起点圆圈、进入选路后再创建路线图层时，路线反向压在起点圆圈之上。
 */
internal val MAP_OVERLAY_LAYER_ORDER = listOf(
    "overlay-routes-glow",
    "overlay-routes-layer",
    "overlay-routes-core",
    "route-glow-outer",
    "route-casing",
    "route-layer",
    "stations-layer",
    "current-location-outer",
    "current-location-ring",
    "current-location-inner",
    "destination-layer",
    "highlighted-pill-layer",
    "train-layer",
)

internal fun findInsertBelowLayerId(
    layerId: String,
    existingLayerIds: Set<String>,
): String? {
    val index = MAP_OVERLAY_LAYER_ORDER.indexOf(layerId)
    if (index < 0) return null
    for (i in (index + 1) until MAP_OVERLAY_LAYER_ORDER.size) {
        val candidate = MAP_OVERLAY_LAYER_ORDER[i]
        if (candidate in existingLayerIds) return candidate
    }
    return null
}

private fun addOrderedLayer(style: Style, layer: Layer) {
    val index = MAP_OVERLAY_LAYER_ORDER.indexOf(layer.id)
    val belowId = if (index >= 0) {
        ((index + 1) until MAP_OVERLAY_LAYER_ORDER.size)
            .map { MAP_OVERLAY_LAYER_ORDER[it] }
            .firstOrNull { style.getLayer(it) != null }
    } else null
    if (belowId != null) {
        style.addLayerBelow(layer, belowId)
    } else {
        style.addLayer(layer)
    }
}

private fun removeSourceAndLayer(style: Style, sourceId: String, vararg layerIds: String) {
    layerIds.forEach { layerId -> style.getLayer(layerId)?.let { style.removeLayer(it) } }
    style.getSource(sourceId)?.let { style.removeSource(it) }
}

private fun updateCurrentLocationMarker(
    style: Style,
    position: LatLng,
    primaryArgb: Int,
    primaryContainerArgb: Int,
    surfaceContainerLowestArgb: Int,
) {
    if (position.latitude == 0.0 && position.longitude == 0.0) {
        // 专注页通过 (0,0) 表示隐藏；必须移除复用地图上的旧标记
        removeSourceAndLayer(
            style,
            "current-location-source",
            "current-location-outer",
            "current-location-ring",
            "current-location-inner",
        )
        return
    }

    val geoJson = JSONObject().apply {
        put("type", "Point")
        put("coordinates", JSONArray().apply { put(position.longitude); put(position.latitude) })
    }
    val existingSource = style.getSourceAs<GeoJsonSource>("current-location-source")
    if (existingSource != null) {
        existingSource.setGeoJson(geoJson.toString())
        style.getLayer("current-location-outer")?.setProperties(PropertyFactory.circleColor(primaryArgb))
        style.getLayer("current-location-ring")?.setProperties(PropertyFactory.circleColor(primaryContainerArgb))
        style.getLayer("current-location-inner")?.setProperties(
            PropertyFactory.circleColor(primaryArgb),
            PropertyFactory.circleStrokeColor(surfaceContainerLowestArgb),
        )
    } else {
        val source = GeoJsonSource("current-location-source", geoJson.toString())
        style.addSource(source)
        val outerCircle = CircleLayer("current-location-outer", "current-location-source")
        outerCircle.withProperties(
            PropertyFactory.circleRadius(24f),
            PropertyFactory.circleColor(primaryArgb),
            PropertyFactory.circleOpacity(0.18f),
            PropertyFactory.circleBlur(0.85f)
        )
        addOrderedLayer(style, outerCircle)
        val midRing = CircleLayer("current-location-ring", "current-location-source")
        midRing.withProperties(
            PropertyFactory.circleRadius(13f),
            PropertyFactory.circleColor(primaryContainerArgb),
            PropertyFactory.circleOpacity(0.55f),
        )
        addOrderedLayer(style, midRing)
        val innerCircle = CircleLayer("current-location-inner", "current-location-source")
        innerCircle.withProperties(
            PropertyFactory.circleRadius(7.5f),
            PropertyFactory.circleColor(primaryArgb),
            PropertyFactory.circleOpacity(1f),
            PropertyFactory.circleStrokeColor(surfaceContainerLowestArgb),
            PropertyFactory.circleStrokeWidth(3.2f)
        )
        addOrderedLayer(style, innerCircle)
    }
}

private fun addStationMarkers(
    style: Style,
    stations: List<Station>,
    visible: Boolean,
    primaryArgb: Int,
    surfaceContainerLowestArgb: Int,
    opacity: Float = 1.0f
) {
    if (!visible || stations.isEmpty()) {
        removeSourceAndLayer(style, "stations-source", "stations-layer")
        return
    }
    val features = JSONArray().apply {
        stations.forEach { station ->
            put(JSONObject().apply {
                put("type", "Feature")
                put("geometry", JSONObject().apply {
                    put("type", "Point")
                    put("coordinates", JSONArray().apply { put(station.lng); put(station.lat) })
                })
            })
        }
    }
    val geoJson = JSONObject().apply {
        put("type", "FeatureCollection")
        put("features", features)
    }.toString()
    val existingSource = style.getSourceAs<GeoJsonSource>("stations-source")
    if (existingSource != null) {
        existingSource.setGeoJson(geoJson)
        style.getLayer("stations-layer")?.setProperties(
            PropertyFactory.circleColor(surfaceContainerLowestArgb),
            PropertyFactory.circleStrokeColor(primaryArgb),
            PropertyFactory.circleOpacity(opacity),
            PropertyFactory.circleStrokeOpacity(opacity),
        )
    } else {
        val source = GeoJsonSource("stations-source", geoJson)
        style.addSource(source)
        // 矢量交通站点圆环：在任意缩放级别下边缘都清晰锐利，贴合弯曲铁路线
        val layer = CircleLayer("stations-layer", "stations-source")
        layer.withProperties(
            PropertyFactory.circleRadius(5.2f),
            PropertyFactory.circleColor(surfaceContainerLowestArgb),
            PropertyFactory.circleStrokeColor(primaryArgb),
            PropertyFactory.circleStrokeWidth(2.6f),
            PropertyFactory.circleOpacity(opacity),
            PropertyFactory.circleStrokeOpacity(opacity),
        )
        addOrderedLayer(style, layer)
    }
}

private fun addDestinationMarker(
    context: android.content.Context,
    style: Style,
    destination: Station,
    primaryArgb: Int,
    onPrimaryArgb: Int,
    haloSurfaceArgb: Int,
    opacity: Float = 1.0f
) {
    val imageId = "dest-beacon-$primaryArgb-$haloSurfaceArgb"
    if (style.getImage(imageId) == null) {
        val pinBitmap = createExpressiveDestinationBitmap(context, primaryArgb, onPrimaryArgb, haloSurfaceArgb)
        style.addImage(imageId, pinBitmap)
        pinBitmap.recycle()
    }
    val geoJson = JSONObject().apply {
        put("type", "Feature")
        put("geometry", JSONObject().apply {
            put("type", "Point")
            put("coordinates", JSONArray().apply { put(destination.lng); put(destination.lat) })
        })
    }.toString()
    val existingSource = style.getSourceAs<GeoJsonSource>("destination-source")
    if (existingSource != null) {
        existingSource.setGeoJson(geoJson)
        style.getLayer("destination-layer")?.setProperties(
            PropertyFactory.iconImage(imageId),
            PropertyFactory.iconOpacity(opacity),
        )
    } else {
        val source = GeoJsonSource("destination-source", geoJson)
        style.addSource(source)
        val layer = SymbolLayer("destination-layer", "destination-source")
        layer.withProperties(
            PropertyFactory.iconImage(imageId),
            PropertyFactory.iconAnchor("bottom"),
            PropertyFactory.iconOffset(arrayOf(0f, 6f)),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconOpacity(opacity)
        )
        addOrderedLayer(style, layer)
    }
}

internal fun addRoutePolyline(
    style: Style,
    stations: List<Station>,
    routeSegments: List<List<GeoPoint>>,
    lineColor: Int,
    casingColor: Int,
    opacity: Float = 1.0f
): List<Station> {
    val stitched = if (routeSegments.size == stations.size - 1) {
        RailGraph.stitchSegments(routeSegments)
    } else {
        emptyList()
    }
    val coordinates = JSONArray().apply {
        if (stitched.size >= 2) {
            stitched.forEach { pt ->
                put(JSONArray().apply { put(pt.lng); put(pt.lat) })
            }
        } else {
            stations.forEach { station ->
                put(JSONArray().apply { put(station.lng); put(station.lat) })
            }
        }
    }
    val geoJson = JSONObject().apply {
        put("type", "Feature")
        put("geometry", JSONObject().apply { put("type", "LineString"); put("coordinates", coordinates) })
    }.toString()
    val existingSource = style.getSourceAs<GeoJsonSource>("route-source")
    if (existingSource != null) {
        existingSource.setGeoJson(geoJson)
        style.getLayer("route-glow-outer")?.setProperties(
            PropertyFactory.lineColor(lineColor),
            PropertyFactory.lineOpacity(opacity * 0.16f),
        )
        style.getLayer("route-casing")?.setProperties(
            PropertyFactory.lineColor(casingColor),
            PropertyFactory.lineOpacity(opacity * 0.92f),
        )
        style.getLayer("route-layer")?.setProperties(
            PropertyFactory.lineColor(lineColor),
            PropertyFactory.lineOpacity(opacity),
        )
    } else {
        val source = GeoJsonSource("route-source", geoJson)
        style.addSource(source)
        // 三层 Material 3 Expressive 轨道：柔和光晕 + 高对比描边外框 + 品牌主色高铁芯线（始终插入在起点与站点图层之下）
        addOrderedLayer(
            style,
            LineLayer("route-glow-outer", "route-source").withProperties(
                PropertyFactory.lineColor(lineColor),
                PropertyFactory.lineWidth(16f),
                PropertyFactory.lineOpacity(opacity * 0.16f),
                PropertyFactory.lineBlur(6f),
                PropertyFactory.lineCap("round"),
                PropertyFactory.lineJoin("round"),
            ),
        )
        addOrderedLayer(
            style,
            LineLayer("route-casing", "route-source").withProperties(
                PropertyFactory.lineColor(casingColor),
                PropertyFactory.lineWidth(7.2f),
                PropertyFactory.lineOpacity(opacity * 0.92f),
                PropertyFactory.lineCap("round"),
                PropertyFactory.lineJoin("round"),
            ),
        )
        addOrderedLayer(
            style,
            LineLayer("route-layer", "route-source").withProperties(
                PropertyFactory.lineColor(lineColor),
                PropertyFactory.lineWidth(4.2f),
                PropertyFactory.lineOpacity(opacity),
                PropertyFactory.lineCap("round"),
                PropertyFactory.lineJoin("round"),
            ),
        )
    }
    return stations
}

/**
 * 多线路叠加层：按各物理铁路区间的累计经过次数（7 档热度阶梯）赋予不同颜色、线宽与外辉光，
 * 100 次以上的赤金 / 绯红 / 星穹幻彩线路自动激活高光炽芯与双色霓虹光晕。
 */
private fun buildOverlayGeoJson(
    routes: List<WeightedRouteSegment>,
    isDarkMode: Boolean,
): String? {
    val validRoutes = routes.filter { it.points.size >= 2 }
    if (validRoutes.isEmpty()) return null
    val features = JSONArray().apply {
        validRoutes.forEach { segment ->
            val tier = segment.tier
            put(JSONObject().apply {
                put("type", "Feature")
                put("properties", JSONObject().apply {
                    put("color", tier.lineHex(isDarkMode))
                    put("glowColor", tier.glowHex(isDarkMode))
                    put("coreColor", tier.coreHex)
                    put("width", tier.lineWidth.toDouble())
                    put("glowWidth", tier.glowWidth.toDouble())
                    put("coreWidth", tier.coreWidth.toDouble())
                    put("coreOpacity", tier.coreOpacity.toDouble())
                    put("passCount", segment.passCount)
                })
                put("geometry", JSONObject().apply {
                    put("type", "LineString")
                    put("coordinates", JSONArray().apply {
                        segment.points.forEach { point ->
                            put(JSONArray().apply { put(point.longitude); put(point.latitude) })
                        }
                    })
                })
            })
        }
    }
    return JSONObject().apply {
        put("type", "FeatureCollection")
        put("features", features)
    }.toString()
}

private fun addOverlayRoutes(style: Style, geoJson: String, isDarkMode: Boolean, opacity: Float) {
    val glowAlpha = if (isDarkMode) opacity * 0.34f else opacity * 0.24f
    val lineAlpha = opacity * 0.90f
    val coreOpacityExpr = Expression.product(Expression.get("coreOpacity"), Expression.literal(opacity))

    val existingSource = style.getSourceAs<GeoJsonSource>("overlay-routes-source")
    if (existingSource != null) {
        existingSource.setGeoJson(geoJson)
    } else {
        style.addSource(GeoJsonSource("overlay-routes-source", geoJson))
        addOrderedLayer(
            style,
            LineLayer("overlay-routes-glow", "overlay-routes-source").withProperties(
                PropertyFactory.lineColor(Expression.toColor(Expression.get("glowColor"))),
                PropertyFactory.lineWidth(Expression.get("glowWidth")),
                PropertyFactory.lineOpacity(glowAlpha),
                PropertyFactory.lineBlur(4.2f),
                PropertyFactory.lineCap("round"),
                PropertyFactory.lineJoin("round"),
            ),
        )
        addOrderedLayer(
            style,
            LineLayer("overlay-routes-layer", "overlay-routes-source").withProperties(
                PropertyFactory.lineColor(Expression.toColor(Expression.get("color"))),
                PropertyFactory.lineWidth(Expression.get("width")),
                PropertyFactory.lineOpacity(lineAlpha),
                PropertyFactory.lineCap("round"),
                PropertyFactory.lineJoin("round"),
            ),
        )
        addOrderedLayer(
            style,
            LineLayer("overlay-routes-core", "overlay-routes-source").withProperties(
                PropertyFactory.lineColor(Expression.toColor(Expression.get("coreColor"))),
                PropertyFactory.lineWidth(Expression.get("coreWidth")),
                PropertyFactory.lineOpacity(coreOpacityExpr),
                PropertyFactory.lineCap("round"),
                PropertyFactory.lineJoin("round"),
            ),
        )
    }
    style.getLayer("overlay-routes-glow")?.setProperties(
        PropertyFactory.lineOpacity(glowAlpha),
    )
    style.getLayer("overlay-routes-layer")?.setProperties(
        PropertyFactory.lineOpacity(lineAlpha),
    )
    style.getLayer("overlay-routes-core")?.setProperties(
        PropertyFactory.lineOpacity(coreOpacityExpr),
    )
}

private fun updateTrainMarker(
    context: android.content.Context,
    style: Style,
    routeStations: List<Station>,
    segmentTracks: List<TrackPolyline>,
    progress: Float,
    showTrainMarker: Boolean,
    primaryArgb: Int,
    shieldSurfaceArgb: Int,
    opacity: Float = 1.0f
) {
    if (!showTrainMarker || routeStations.size < 2) {
        removeSourceAndLayer(style, "train-source", "train-layer")
        return
    }
    val (position, bearing) = interpolatePositionAndBearingAlongRoute(
        routeStations = routeStations,
        segmentTracks = segmentTracks,
        progress = progress.coerceIn(0f, 1f),
    )
    val imageId = "train-puck-$primaryArgb-$shieldSurfaceArgb"
    if (style.getImage(imageId) == null) {
        val trainBitmap = createExpressiveTrainPuckBitmap(context, primaryArgb, shieldSurfaceArgb)
        style.addImage(imageId, trainBitmap)
        trainBitmap.recycle()
    }
    val point = org.maplibre.geojson.Point.fromLngLat(position.longitude, position.latitude)
    val existingSource = style.getSourceAs<GeoJsonSource>("train-source")
    if (existingSource != null) {
        existingSource.setGeoJson(point)
    } else {
        val source = GeoJsonSource("train-source", point)
        style.addSource(source)
        val layer = SymbolLayer("train-layer", "train-source")
        layer.withProperties(
            PropertyFactory.iconImage(imageId),
            PropertyFactory.iconAnchor("center"),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconRotationAlignment("map"),
            PropertyFactory.iconRotate(bearing),
            PropertyFactory.iconOpacity(opacity)
        )
        addOrderedLayer(style, layer)
    }
    style.getLayer("train-layer")?.setProperties(
        PropertyFactory.iconImage(imageId),
        PropertyFactory.iconOpacity(opacity),
        PropertyFactory.iconRotate(bearing),
    )
}

private fun calculateBearing(start: LatLng, end: LatLng): Float {
    val lat1 = Math.toRadians(start.latitude); val lon1 = Math.toRadians(start.longitude)
    val lat2 = Math.toRadians(end.latitude); val lon2 = Math.toRadians(end.longitude)
    val dLon = lon2 - lon1
    val y = Math.sin(dLon) * Math.cos(lat2)
    val x = Math.cos(lat1) * Math.sin(lat2) - Math.sin(lat1) * Math.cos(lat2) * Math.cos(dLon)
    var brng = Math.atan2(y, x)
    brng = Math.toDegrees(brng)
    return ((brng + 360) % 360).toFloat()
}

private fun interpolatePositionAndBearingAlongRoute(
    routeStations: List<Station>,
    segmentTracks: List<TrackPolyline> = emptyList(),
    progress: Float,
): Pair<LatLng, Float> {
    if (routeStations.size < 2) {
        val station = routeStations.firstOrNull()
        return LatLng(station?.lat ?: 0.0, station?.lng ?: 0.0) to 0f
    }
    val segmentCount = routeStations.size - 1
    val clampedProgress = progress.coerceIn(0f, 1f)
    val rawSegmentIndex = clampedProgress * segmentCount
    // 增加微小容差，防止浮点计算精度损失导致到站停留时 segmentIndex 回退
    val segmentIndex = if (clampedProgress >= 1f) {
        segmentCount - 1
    } else {
        (rawSegmentIndex + 1e-4f).toInt().coerceIn(0, segmentCount - 1)
    }
    val segmentProgress = if (clampedProgress >= 1f) {
        1f
    } else {
        (rawSegmentIndex - segmentIndex).coerceIn(0f, 1f)
    }
    val track = segmentTracks.getOrNull(segmentIndex)
    if (track != null && track.points.size >= 2 && track.totalKm > 1e-6) {
        val (pt, bearing) = track.positionAndBearingAtFraction(segmentProgress.toDouble())
        return LatLng(pt.lat, pt.lng) to bearing
    }
    val start = routeStations[segmentIndex]
    val end = routeStations[segmentIndex + 1]
    val startLatLng = LatLng(start.lat, start.lng)
    val endLatLng = LatLng(end.lat, end.lng)
    val lat = start.lat + (end.lat - start.lat) * segmentProgress
    val lng = start.lng + (end.lng - start.lng) * segmentProgress
    val bearing = calculateBearing(startLatLng, endLatLng)
    return LatLng(lat, lng) to bearing
}

private fun createVectorIconBitmap(
    context: android.content.Context,
    drawableRes: Int,
    tintColor: androidx.compose.ui.graphics.Color,
    sizeDp: Int,
): Bitmap {
    val density = context.resources.displayMetrics.density
    val sizePx = (sizeDp * density).toInt()
    val drawable = androidx.core.content.ContextCompat.getDrawable(context, drawableRes)
        ?: return createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val tinted = if (tintColor != androidx.compose.ui.graphics.Color.Unspecified) {
        drawable.mutate().apply { setTint(tintColor.toArgb()) }
    } else drawable
    tinted.setBounds(0, 0, sizePx, sizePx)
    val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap); tinted.draw(canvas)
    return bitmap
}

/**
 * 绘制 Material 3 Expressive 终点信标：柔和外圈光晕 + 双描边圆润水滴 + 中心亮白高光点
 */
private fun createExpressiveDestinationBitmap(
    context: android.content.Context,
    primaryArgb: Int,
    onPrimaryArgb: Int,
    haloSurfaceArgb: Int,
): Bitmap {
    val d = context.resources.displayMetrics.density
    val w = (40f * d).toInt()
    val h = (46f * d).toInt()
    val bitmap = createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        density = context.resources.displayMetrics.densityDpi
    }
    val canvas = Canvas(bitmap)
    val cx = w / 2f
    val tipY = h - 7f * d
    val headCy = 16f * d
    val headR = 11.5f * d

    // 底部柔和落地光晕
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.RadialGradient(
            cx, tipY, 13f * d,
            intArrayOf((primaryArgb and 0x00FFFFFF) or 0x55000000, primaryArgb and 0x00FFFFFF),
            floatArrayOf(0f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
    }
    canvas.drawCircle(cx, tipY, 13f * d, haloPaint)

    // 圆润水滴轮廓 Path
    val pinPath = android.graphics.Path().apply {
        moveTo(cx, tipY)
        cubicTo(cx - headR * 0.65f, headCy + headR * 0.95f, cx - headR, headCy + headR * 0.4f, cx - headR, headCy)
        arcTo(RectF(cx - headR, headCy - headR, cx + headR, headCy + headR), 180f, 180f, false)
        cubicTo(cx + headR, headCy + headR * 0.4f, cx + headR * 0.65f, headCy + headR * 0.95f, cx, tipY)
        close()
    }

    // 投影
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x42000000
        maskFilter = android.graphics.BlurMaskFilter(3f * d, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    canvas.save()
    canvas.translate(0f, 1.5f * d)
    canvas.drawPath(pinPath, shadowPaint)
    canvas.restore()

    // 外层对比描边
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = haloSurfaceArgb
        style = Paint.Style.STROKE
        strokeWidth = 3f * d
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(pinPath, borderPaint)

    // 主体填充
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryArgb }
    canvas.drawPath(pinPath, fillPaint)

    // 内部圆心高光点
    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = onPrimaryArgb }
    canvas.drawCircle(cx, headCy, 4.5f * d, corePaint)
    return bitmap
}

/**
 * 绘制 Material 3 Expressive 动态列车导航圆盘：外层微光 + 悬浮白底盾牌 + 品牌主色流线动车箭头
 */
private fun createExpressiveTrainPuckBitmap(
    context: android.content.Context,
    primaryArgb: Int,
    shieldSurfaceArgb: Int,
): Bitmap {
    val d = context.resources.displayMetrics.density
    val sizePx = (40f * d).toInt()
    val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
        density = context.resources.displayMetrics.densityDpi
    }
    val canvas = Canvas(bitmap)
    val c = sizePx / 2f

    // 1. 柔和外围脉冲感辉光
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.RadialGradient(
            c, c, c,
            intArrayOf((primaryArgb and 0x00FFFFFF) or 0x48000000, primaryArgb and 0x00FFFFFF),
            floatArrayOf(0.45f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
    }
    canvas.drawCircle(c, c, c, glowPaint)

    val puckR = 13f * d
    // 2. 弥散阴影
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x3D000000
        maskFilter = android.graphics.BlurMaskFilter(2.5f * d, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    canvas.drawCircle(c, c + 1.2f * d, puckR, shadowPaint)

    // 3. 悬浮圆盘底盾 + 主题色细环
    val shieldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shieldSurfaceArgb }
    canvas.drawCircle(c, c, puckR, shieldPaint)
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryArgb
        style = Paint.Style.STROKE
        strokeWidth = 2f * d
    }
    canvas.drawCircle(c, c, puckR - 1f * d, ringPaint)

    // 4. 朝北（0°）的流线高铁导航箭头，由 MapLibre iconRotate 按真实铁路切线实时旋转
    val arrowPath = android.graphics.Path().apply {
        moveTo(c, c - 7.5f * d)
        lineTo(c + 6f * d, c + 5.8f * d)
        lineTo(c, c + 2.6f * d)
        lineTo(c - 6f * d, c + 5.8f * d)
        close()
    }
    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryArgb
        style = Paint.Style.FILL
    }
    canvas.drawPath(arrowPath, arrowPaint)
    return bitmap
}

private fun addRouteStationPills(
    context: android.content.Context,
    style: Style,
    stations: List<Station>,
    destinationId: String,
    surfaceBgColor: Int,
    surfaceTextColor: Int,
    primaryBgColor: Int,
    primaryTextColor: Int,
    dotColor: Int,
    borderColor: Int,
    opacity: Float = 1.0f,
    maxLabels: Int = Int.MAX_VALUE,
    activeImageIds: MutableSet<String> = mutableSetOf(),
) {
    if (stations.isEmpty()) {
        removeSourceAndLayer(style, "highlighted-pill-source", "highlighted-pill-layer")
        activeImageIds.forEach { style.removeImage(it) }
        activeImageIds.clear()
        return
    }
    val keyStations = if (maxLabels < stations.size) {
        val indices = mutableSetOf(0, stations.lastIndex)
        if (stations.size > 2) indices.add(1)
        if (stations.size > 3) indices.add(2)
        stations.filterIndexed { i, _ -> i in indices }
    } else stations

    val nextImageIds = mutableSetOf<String>()
    keyStations.forEach { station ->
        val isDest = station.id == destinationId
        val bg = if (isDest) primaryBgColor else surfaceBgColor
        val fg = if (isDest) primaryTextColor else surfaceTextColor
        val dot = if (isDest) primaryTextColor else dotColor
        val border = if (isDest) null else borderColor
        val imageId = "pill2-${station.id}-$isDest-$bg-$fg"
        nextImageIds.add(imageId)
        if (style.getImage(imageId) == null) {
            val bitmap = createPillBitmap(context, station.name, bg, fg, dot, border)
            style.addImage(imageId, bitmap)
            bitmap.recycle()
        }
    }
    // 清理不再显示的旧站名药丸纹理，防止 MapLibre GPU 图集无限累积
    activeImageIds.forEach { oldId ->
        if (oldId !in nextImageIds) {
            style.removeImage(oldId)
        }
    }
    activeImageIds.clear()
    activeImageIds.addAll(nextImageIds)
    val features = JSONArray().apply {
        keyStations.forEach { station ->
            val isDest = station.id == destinationId
            val bg = if (isDest) primaryBgColor else surfaceBgColor
            val fg = if (isDest) primaryTextColor else surfaceTextColor
            val imageId = "pill2-${station.id}-$isDest-$bg-$fg"
            put(JSONObject().apply {
                put("type", "Feature")
                put("properties", JSONObject().apply { put("image-id", imageId) })
                put("geometry", JSONObject().apply {
                    put("type", "Point")
                    put("coordinates", JSONArray().apply { put(station.lng); put(station.lat) })
                })
            })
        }
    }
    val geoJson = JSONObject().apply {
        put("type", "FeatureCollection")
        put("features", features)
    }.toString()
    val existingSource = style.getSourceAs<GeoJsonSource>("highlighted-pill-source")
    if (existingSource != null) {
        existingSource.setGeoJson(geoJson)
    } else {
        val source = GeoJsonSource("highlighted-pill-source", geoJson)
        style.addSource(source)
        val symbolLayer = SymbolLayer("highlighted-pill-layer", "highlighted-pill-source")
        symbolLayer.withProperties(
            PropertyFactory.iconImage("{image-id}"),
            PropertyFactory.iconAnchor("bottom"),
            PropertyFactory.iconOffset(arrayOf(0f, -24f)),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconOpacity(opacity)
        )
        addOrderedLayer(style, symbolLayer)
    }
    style.getLayer("highlighted-pill-layer")?.setProperties(PropertyFactory.iconOpacity(opacity))
}

private fun createPillBitmap(
    context: android.content.Context,
    text: String,
    backgroundColor: Int,
    textColor: Int,
    dotColor: Int,
    borderColor: Int?,
): Bitmap {
    val density = context.resources.displayMetrics.density
    val textPaint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
    ).apply {
        textSize = 12.5f * density
        color = textColor
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    val dotSize = (6.5f * density).toInt()
    val dotGap = (6.5f * density).toInt()
    val paddingX = (12.5f * density).toInt()
    val paddingY = (7f * density).toInt()
    val textBounds = Rect()
    textPaint.getTextBounds(text, 0, text.length, textBounds)
    val pillWidth = textBounds.width() + paddingX * 2 + dotSize + dotGap
    val pillHeight = maxOf(textBounds.height(), dotSize) + paddingY * 2
    val pointerHeight = (5f * density).toInt()
    val shadowPad = kotlin.math.ceil(4f * density).toInt()
    val width = pillWidth + shadowPad * 2
    val height = pillHeight + pointerHeight + shadowPad * 2
    val cornerRadius = pillHeight / 2f
    val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        // 显式对齐当前 DisplayMetrics DPI，避免自定义显示缩放设备上 MapLibre 二次拉伸导致站名模糊/锯齿
        this.density = context.resources.displayMetrics.densityDpi
    }
    val canvas = Canvas(bitmap)

    val left = shadowPad.toFloat()
    val top = shadowPad.toFloat() * 0.6f
    val rect = RectF(left, top, left + pillWidth, top + pillHeight)
    val cx = rect.centerX()

    // 底部圆润指示小尖
    val pointerPath = android.graphics.Path().apply {
        moveTo(cx - 5.5f * density, rect.bottom - 1f * density)
        quadTo(cx, rect.bottom + pointerHeight + 1f * density, cx + 5.5f * density, rect.bottom - 1f * density)
        close()
    }

    // 柔和弥散阴影
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x36000000
        maskFilter = android.graphics.BlurMaskFilter(3f * density, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    val shadowRect = RectF(rect.left, rect.top + 1.8f * density, rect.right, rect.bottom + 1.8f * density)
    canvas.drawRoundRect(shadowRect, cornerRadius, cornerRadius, shadowPaint)

    // 胶囊主体 + 底部指示尖
    val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = backgroundColor }
    canvas.drawPath(pointerPath, backgroundPaint)
    canvas.drawRoundRect(rect, cornerRadius, cornerRadius, backgroundPaint)

    borderColor?.let { color ->
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.style = Paint.Style.STROKE
            this.strokeWidth = 1.2f * density
        }
        val inset = borderPaint.strokeWidth / 2f
        val strokeRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
        canvas.drawRoundRect(strokeRect, cornerRadius, cornerRadius, borderPaint)
    }

    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = dotColor }
    val dotCx = rect.left + paddingX + dotSize / 2f
    val dotCy = rect.centerY()
    canvas.drawCircle(dotCx, dotCy, dotSize / 2f, dotPaint)

    val textX = rect.left + paddingX + dotSize + dotGap
    val textY = rect.centerY() - textBounds.exactCenterY()
    canvas.drawText(text, textX, textY, textPaint)
    return bitmap
}

internal fun createMinimalOSMStyle(isDarkMode: Boolean, labelOpacity: Float = 1.0f): String {
    // 矢量底图 v2：浅色为纸感（暖底 + 提亮铁路 + 植被），暗色为夜行地图。
    // 铁路是产品语义核心，与公路拉开色阶；地名可降透明度退到背景。
    val bgColor = baseMapColor(isDarkMode)
    val waterColor = if (isDarkMode) "#0F2A30" else "#B8D4E0"
    val waterwayColor = if (isDarkMode) "#1A3A44" else "#9FC4D4"
    val roadColor = if (isDarkMode) "#2A2E28" else "#D9D1C5"
    val railColor = if (isDarkMode) "#C9A227" else "#7C6F5F"
    val parkColor = if (isDarkMode) "#0D1A12" else "#E4EDDF"
    val boundaryCountryColor = if (isDarkMode) "#6A7A6E" else "#7A7268"
    val boundaryProvinceColor = if (isDarkMode) "#3A4A3E" else "#A8A098"
    val boundaryCityColor = if (isDarkMode) "#2A3A2E" else "#C0B8AE"
    val cityLabelColor = if (isDarkMode) "#E6EEE2" else "#262421"
    val townLabelColor = if (isDarkMode) "#B8C5B4" else "#4A4640"
    val labelHaloColor = if (isDarkMode) "#0B0F0C" else "#FAF7F1"
    return JSONObject().apply {
        put("version", 8)
        // 离线 2×（48px）高精度 SDF 字形（由 scripts/generate_map_glyphs.py 基于 Noto Sans SC Medium 3× 超采样点采样生成）
        put("glyphs", "asset://glyphs/{fontstack}/{range}.pbf")
        put("sources", JSONObject().apply {
            put("base", JSONObject().apply {
                put("type", "vector")
                put("tiles", JSONArray().apply { put("asset://tiles_vector/{z}/{x}/{y}.pbf") })
                put("minzoom", 0); put("maxzoom", 10)
            })
        })
        put("layers", JSONArray().apply {
            put(JSONObject().apply { put("id", "background"); put("type", "background"); put("paint", JSONObject().apply { put("background-color", bgColor) }) })
            // 植被与城市肌理（v2 新增）
            put(JSONObject().apply {
                put("id", "landuse-park"); put("type", "fill"); put("source", "base"); put("source-layer", "landuse")
                put("filter", JSONArray().apply {
                    put("any")
                    put(JSONArray().apply { put("=="); put("class"); put("park") })
                    put(JSONArray().apply { put("=="); put("class"); put("forest") })
                    put(JSONArray().apply { put("=="); put("class"); put("wood") })
                })
                put("paint", JSONObject().apply { put("fill-color", parkColor); put("fill-opacity", 0.6) })
            })
            put(JSONObject().apply {
                put("id", "water"); put("type", "fill"); put("source", "base"); put("source-layer", "water")
                put("paint", JSONObject().apply { put("fill-color", waterColor) })
            })
            put(JSONObject().apply {
                put("id", "waterway"); put("type", "line"); put("source", "base"); put("source-layer", "waterway")
                put("filter", JSONArray().apply {
                    put("any")
                    put(JSONArray().apply { put("=="); put("class"); put("river") })
                    put(JSONArray().apply { put("=="); put("class"); put("canal") })
                })
                put("paint", JSONObject().apply {
                    put("line-color", waterwayColor)
                    put("line-width", if (isDarkMode) 1.2 else 1.0)
                })
            })
            put(JSONObject().apply {
                put("id", "road"); put("type", "line"); put("source", "base"); put("source-layer", "transportation")
                put("filter", JSONArray().apply {
                    put("all")
                    put(JSONArray().apply { put("!="); put("class"); put("rail") })
                    put(JSONArray().apply { put("!="); put("class"); put("transit") })
                })
                put("paint", JSONObject().apply {
                    put("line-color", roadColor)
                    put("line-width", JSONObject().apply {
                        put("base", 1.4)
                        put("stops", JSONArray().apply {
                            put(JSONArray().apply { put(4); put(0.4) })
                            put(JSONArray().apply { put(8); put(0.8) })
                            put(JSONArray().apply { put(12); put(2.0) })
                        })
                    })
                })
            })
            put(JSONObject().apply {
                put("id", "rail"); put("type", "line"); put("source", "base"); put("source-layer", "transportation")
                put("filter", JSONArray().apply { put("=="); put("class"); put("rail") })
                put("paint", JSONObject().apply {
                    put("line-color", railColor)
                    put("line-width", JSONObject().apply {
                        put("base", 1.2)
                        put("stops", JSONArray().apply {
                            put(JSONArray().apply { put(4); put(0.5) })
                            put(JSONArray().apply { put(8); put(1.0) })
                            put(JSONArray().apply { put(12); put(1.6) })
                        })
                    })
                })
            })
            // 行政边界：国界最粗最深，省界次之，市界细一些、z6 起可见
            put(JSONObject().apply {
                put("id", "boundary-country"); put("type", "line"); put("source", "base"); put("source-layer", "boundary")
                put("filter", JSONArray().apply { put("<="); put("admin_level"); put(2) })
                put("paint", JSONObject().apply {
                    put("line-color", boundaryCountryColor)
                    put("line-width", JSONObject().apply {
                        put("base", 1.4)
                        put("stops", JSONArray().apply {
                            put(JSONArray().apply { put(4); put(1.6) })
                            put(JSONArray().apply { put(8); put(2.4) })
                            put(JSONArray().apply { put(12); put(3.2) })
                        })
                    })
                })
            })
            put(JSONObject().apply {
                put("id", "boundary-province"); put("type", "line"); put("source", "base"); put("source-layer", "boundary")
                put("filter", JSONArray().apply {
                    put("all")
                    put(JSONArray().apply { put(">"); put("admin_level"); put(2) })
                    put(JSONArray().apply { put("<="); put("admin_level"); put(4) })
                })
                put("paint", JSONObject().apply {
                    put("line-color", boundaryProvinceColor)
                    put("line-width", JSONObject().apply {
                        put("base", 1.0)
                        put("stops", JSONArray().apply {
                            put(JSONArray().apply { put(4); put(0.8) })
                            put(JSONArray().apply { put(10); put(1.6) })
                        })
                    })
                    put("line-dasharray", JSONArray().apply { put(3); put(2) })
                })
            })
            put(JSONObject().apply {
                put("id", "boundary-city"); put("type", "line"); put("source", "base"); put("source-layer", "boundary")
                put("minzoom", 6)
                put("filter", JSONArray().apply {
                    put("all")
                    put(JSONArray().apply { put(">="); put("admin_level"); put(5) })
                    put(JSONArray().apply { put("<="); put("admin_level"); put(6) })
                })
                put("paint", JSONObject().apply {
                    put("line-color", boundaryCityColor)
                    put("line-width", JSONObject().apply {
                        put("base", 1.0)
                        put("stops", JSONArray().apply {
                            put(JSONArray().apply { put(6); put(0.5) })
                            put(JSONArray().apply { put(10); put(1.0) })
                        })
                    })
                    put("line-dasharray", JSONArray().apply { put(2); put(2) })
                })
            })
            // 地名标注：离线 2×（48px）高精度 SDF 字形 + 零模糊清晰描边 + 高对比墨色；
            // 字形尺寸为标准 24px 的 2 倍，故样式 text-size 折半以还原 12~15.5dp 视觉字号，
            // 同时获得 4 倍 SDF 采样密度，消除 24px 网格下复杂汉字转角圆钝发虚的问题。
            put(JSONObject().apply {
                put("id", "place-city"); put("type", "symbol"); put("source", "base"); put("source-layer", "place")
                put("filter", JSONArray().apply { put("=="); put("class"); put("city") })
                put("layout", JSONObject().apply {
                    put("text-field", "{name}")
                    put("text-font", JSONArray().apply { put("NotoSansSC") })
                    put("text-size", JSONObject().apply {
                        put("base", 1.0)
                        put("stops", JSONArray().apply {
                            put(JSONArray().apply { put(4); put(6.0) })
                            put(JSONArray().apply { put(8); put(7.0) })
                            put(JSONArray().apply { put(11); put(7.75) })
                        })
                    })
                    put("text-max-width", 20)
                    put("text-letter-spacing", 0.08)
                    put("text-allow-overlap", false)
                })
                put("paint", JSONObject().apply {
                    put("text-color", cityLabelColor)
                    put("text-opacity", labelOpacity.toDouble())
                    put("text-halo-color", labelHaloColor)
                    put("text-halo-width", JSONObject().apply {
                        put("base", 1.0)
                        put("stops", JSONArray().apply {
                            put(JSONArray().apply { put(4); put(0.70) })
                            put(JSONArray().apply { put(8); put(0.82) })
                            put(JSONArray().apply { put(11); put(0.90) })
                        })
                    })
                    put("text-halo-blur", 0.0)
                })
            })
            put(JSONObject().apply {
                put("id", "place-town"); put("type", "symbol"); put("source", "base"); put("source-layer", "place")
                put("minzoom", 7)
                put("filter", JSONArray().apply { put("=="); put("class"); put("town") })
                put("layout", JSONObject().apply {
                    put("text-field", "{name}")
                    put("text-font", JSONArray().apply { put("NotoSansSC") })
                    put("text-size", JSONObject().apply {
                        put("base", 1.0)
                        put("stops", JSONArray().apply {
                            put(JSONArray().apply { put(7); put(5.5) })
                            put(JSONArray().apply { put(10); put(6.25) })
                        })
                    })
                    put("text-max-width", 20)
                    put("text-letter-spacing", 0.06)
                    put("text-allow-overlap", false)
                })
                put("paint", JSONObject().apply {
                    put("text-color", townLabelColor)
                    put("text-opacity", labelOpacity.toDouble())
                    put("text-halo-color", labelHaloColor)
                    put("text-halo-width", JSONObject().apply {
                        put("base", 1.0)
                        put("stops", JSONArray().apply {
                            put(JSONArray().apply { put(7); put(0.62) })
                            put(JSONArray().apply { put(10); put(0.72) })
                        })
                    })
                    put("text-halo-blur", 0.0)
                })
            })
        })
    }.toString()
}
// ---------- MapView 跨页面复用池 ----------
//
// 四个页面（首页/专注/全部旅程/路线选择）共用本组件，导航往返时旧实现会对每个
// 新组合新建 MapView 且从不在离开组合时 onDestroy，原生 GL 上下文随导航次数无界
// 累积。这里改为：离开组合时回收到池，进入组合时优先复用；Activity 销毁时统一
// 销毁池内与在用的全部实例。共享元素转场期间可能同时存在两个组合，池容量天然
// 有界（最大并发地图数），不会无限增长。

private val mapViewPool = java.util.ArrayList<MapView>()

/** 导航交叠期间存在多个地图实例，不能借用另一张地图的样式就绪状态。 */
private val loadedMapThemes = java.util.WeakHashMap<MapView, Boolean>()

/** 已销毁实例集合（弱引用，避免永久持有已销毁 MapView 及其 Activity Context 造成内存泄漏） */
private val destroyedMapViews: MutableSet<MapView> = java.util.Collections.synchronizedSet(
    java.util.Collections.newSetFromMap(java.util.WeakHashMap<MapView, Boolean>())
)

@Volatile
private var lowMemoryCallbackRegistered = false

private fun registerLowMemoryCallback(appContext: android.content.Context) {
    if (lowMemoryCallbackRegistered) return
    synchronized(mapViewPool) {
        if (lowMemoryCallbackRegistered) return
        lowMemoryCallbackRegistered = true
        appContext.registerComponentCallbacks(object : android.content.ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    notifyPooledLowMemory()
                }
            }
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {}
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {
                notifyPooledLowMemory()
            }
        })
    }
}

private fun notifyPooledLowMemory() {
    val views = synchronized(mapViewPool) { mapViewPool.toList() }
    views.forEach { view ->
        if (!destroyedMapViews.contains(view)) {
            runCatching { view.onLowMemory() }
        }
    }
}

private fun acquirePooledMapView(): MapView? {
    synchronized(mapViewPool) {
        while (mapViewPool.isNotEmpty()) {
            val candidate = mapViewPool.removeAt(mapViewPool.size - 1)
            if (!destroyedMapViews.contains(candidate)) return candidate
        }
    }
    return null
}

private fun recycleMapView(view: MapView) {
    if (destroyedMapViews.contains(view)) return
    // 入池前暂停与停止 GL 渲染循环，避免后台/切页后持续空转耗电
    runCatching {
        view.onPause()
        view.onStop()
    }
    synchronized(mapViewPool) {
        if (!mapViewPool.contains(view)) mapViewPool.add(view)
    }
}

private fun destroyMapView(view: MapView) {
    if (destroyedMapViews.add(view)) {
        loadedMapThemes.remove(view)
        runCatching {
            view.onPause()
            view.onStop()
            view.onDestroy()
        }
    }
}

private fun destroyPooledMapViews() {
    val views: List<MapView>
    synchronized(mapViewPool) {
        views = mapViewPool.toList()
        mapViewPool.clear()
    }
    views.forEach(::destroyMapView)
}
