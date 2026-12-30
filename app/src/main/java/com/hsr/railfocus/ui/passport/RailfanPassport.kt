package com.hsr.railfocus.ui.passport

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalMall
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.StationFact
import com.hsr.railfocus.domain.model.StationFactsProvider
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.MinSpreadWidth
import com.hsr.railfocus.ui.components.PocketFront
import com.hsr.railfocus.ui.components.PocketLining
import com.hsr.railfocus.ui.components.PocketLipShadow
import com.hsr.railfocus.ui.components.PocketStyle
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.components.drawLeather
import com.hsr.railfocus.ui.components.drawPageShadow
import com.hsr.railfocus.ui.components.pocketLip
import com.hsr.railfocus.ui.components.preloadBookPaper
import com.hsr.railfocus.ui.components.rememberPocketPress
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class PassportStage {
    PULLING_OUT,
    FLOATING,
    OPENING,
    OPEN,
}

/**
 * 卡袋中嵌入护照的屏幕绝对几何锚点，供覆盖层实现「从斜切真皮封套真实抽出 -> 悬浮居中 -> 放回封套」的连续物理动画。
 */
data class PassportPocketAnchor(
    val bookLeftOnScreen: Float,
    val bookTopOnScreen: Float,
    val bookWidthPx: Float,
    val bookHeightPx: Float,
    val pocketLeftOnScreen: Float,
    val pocketWidthPx: Float,
    val pocketLipLeftYOnScreen: Float,
    val pocketLipRightYOnScreen: Float,
)

private fun lerpFloat(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

private const val PocketBookRotation = -2f
private const val PocketBookTilt = -2.5f
private const val ClosedScale = 0.64f
// 最后一点行程让袋中的封面先在底层窗口绘好，再移走上层窗口。
private const val PocketHandoff = 0.014f
private const val PocketRelease = 0.82f
private val PullEasing = CubicBezierEasing(0.34f, 0.02f, 0.32f, 1f)
private val ReturnEasing = CubicBezierEasing(0.4f, 0f, 0.31f, 1f)
private val CoverEasing = CubicBezierEasing(0.32f, 0f, 0.29f, 1f)
private val ReleaseEasing = CubicBezierEasing(0.22f, 0.48f, 0.24f, 1f)
private val FocusEasing = CubicBezierEasing(0.38f, 0f, 0.52f, 1f)

// 沿袋口先向上发力，书底离开时重心才移到手里。进出共用同一条轨迹。
private fun rise(t: Float) = t + 0.48f * t * (1f - t)
private fun lift(t: Float) = t * t * t * t * (1f - t)
private fun approach(t: Float) = t * t * (2.5f - 1.5f * t)

@Composable
fun RailfanPassportPocketCard(
    litProvinceCount: Int,
    totalProvinceCount: Int = 34,
    cityStampCount: Int,
    isPulledOut: () -> Boolean = { false },
    onClick: (PassportPocketAnchor?) -> Unit,
    modifier: Modifier = Modifier,
    latestStamp: VisitedCityStamp? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPocketPress(interaction)
    val density = LocalDensity.current
    val style = PocketStyle.Journal
    val lipTop = 120.dp
    val bookTop = 13.dp
    var pocket by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var book by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // 只在抽出时读取屏幕坐标。上滑、回弹和滚动书架时，不逐帧更新覆盖层的起点。
    fun currentAnchor(): PassportPocketAnchor? {
        val slot = pocket?.takeIf { it.isAttached } ?: return null
        val cover = book?.takeIf { it.isAttached } ?: return null
        val lip = slot.positionOnScreen()
        val top = cover.positionOnScreen()
        val lipY = lip.y + with(density) { lipTop.toPx() }
        return PassportPocketAnchor(
            bookLeftOnScreen = top.x,
            bookTopOnScreen = top.y,
            bookWidthPx = cover.size.width.toFloat(),
            bookHeightPx = cover.size.height.toFloat(),
            pocketLeftOnScreen = lip.x,
            pocketWidthPx = slot.size.width.toFloat(),
            pocketLipLeftYOnScreen = lipY,
            pocketLipRightYOnScreen = lipY + with(density) { style.lipDepth.toPx() },
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = { onClick(currentAnchor()) },
            ),
    ) {
        val bookWidth = (maxWidth * 0.58f).coerceAtMost(218.dp)
        val bookHeight = bookWidth * 1.48f
        val bookLeft = (maxWidth - bookWidth) * if (latestStamp == null) 0.42f else 0.23f

        PocketLining(style, Modifier.matchParentSize().padding(top = 32.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(lipTop + style.lipDepth + 1.dp)
                .onPlaced { pocket = it }
                .drawWithContent {
                    clipRect(top = -bookTop.toPx(), bottom = size.height) { this@drawWithContent.drawContent() }
                }
                .clearAndSetSemantics {},
        ) {
            if (latestStamp != null) {
                StampSlip(
                    stamp = latestStamp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 36.dp, end = 25.dp)
                        .graphicsLayer {
                            rotationZ = 12f
                            translationY = -3.dp.toPx() * press.value
                        },
                )
            }
            Box(
                modifier = Modifier
                    .offset(x = bookLeft, y = bookTop)
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .requiredSize(bookWidth, bookHeight)
                    .onPlaced { book = it }
                    .graphicsLayer {
                        alpha = if (isPulledOut()) 0f else 1f
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        rotationZ = PocketBookRotation
                        rotationY = PocketBookTilt
                        cameraDistance = 14f * density.density
                    },
            ) {
                PassportPageBlock(bookWidth, Modifier.matchParentSize())
                RailfanPassportCover(press, Modifier.matchParentSize())
            }
        }
        PocketFront(
            style = style,
            title = stringResource(R.string.passport_title),
            summary = stringResource(R.string.passport_pocket_provinces, litProvinceCount, totalProvinceCount),
            secondarySummary = stringResource(R.string.passport_pocket_stamps, cityStampCount),
            modifier = Modifier.padding(top = lipTop),
        )
    }
}

/** 记录本沿同一条曲线进出皮夹，悬浮后点击封面绕书脊翻开。 */
@Composable
fun RailfanPassportOverlay(
    litProvinces: Set<String>,
    cityStamps: List<VisitedCityStamp>,
    unlockedFacts: Set<String>,
    pocketAnchor: PassportPocketAnchor?,
    onPulledOutChange: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 抽出期间在 IO 线程预加载中国地图数据，待悬浮就位后内页可瞬时呈现且不阻塞首帧动画
    LaunchedEffect(Unit) {
        launch(Dispatchers.IO) { preloadBookPaper(context) }
        runCatching { ChinaProvinceMapLoader.load(context) }
    }

    val stampPages = remember(cityStamps) {
        partitionStampsIntoPages(cityStamps)
    }
    // 第 1 页永远为中国地图省份打卡页；后面至少 1 页印章页（空态时展示待盖章页）
    val totalPages = 1 + maxOf(1, stampPages.size)
    var currentPage by remember { mutableIntStateOf(0) }
    var pageTurn by remember { mutableStateOf<PassportPageTurn?>(null) }

    var stage by remember { mutableStateOf(if (reduceMotion) PassportStage.FLOATING else PassportStage.PULLING_OUT) }
    var isClosing by remember { mutableStateOf(false) }
    var selectedStampForFacts by remember { mutableStateOf<VisitedCityStamp?>(null) }
    var overlayOriginOnScreen by remember { mutableStateOf<Offset?>(null) }

    val travel = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val opening = remember { Animatable(0f) }
    var coverDrag by remember { mutableStateOf<Float?>(null) }
    // 手指和动画交接的是同一个投影进度。拖动不再重复套用点击动效的时间曲线。
    val position by remember { derivedStateOf { coverDrag ?: opening.value } }
    val flip by remember { derivedStateOf { (acos(1f - 2f * position) / PI).toFloat() } }
    val zoom by remember { derivedStateOf { FocusEasing.transform(((position - 0.22f) / 0.78f).coerceIn(0f, 1f)) } }
    val inside by remember { derivedStateOf { position >= 0.5f } }
    val showEdges by remember { derivedStateOf { position >= 0.88f && pageTurn == null } }

    // 仅在覆盖层首次完成窗口定位（false -> true 触发一次）后启动抽出动画，
    // 绝不以坐标值本身作为 key，避免窗口微调取消正在执行的抽出协程。
    val isOverlayPositioned = overlayOriginOnScreen != null
    LaunchedEffect(isOverlayPositioned) {
        if (!isOverlayPositioned || isClosing) return@LaunchedEffect
        if (!reduceMotion) {
            travel.animateTo(1f, tween(590, easing = PullEasing))
        }
        if (!isClosing) stage = PassportStage.FLOATING
    }

    LaunchedEffect(isOverlayPositioned) {
        if (isOverlayPositioned) {
            snapshotFlow { travel.value > PocketHandoff }.collect { onPulledOutChange(it) }
        }
    }

    fun returnToPocket() {
        if (isClosing) return
        isClosing = true
        scope.launch {
            if (!reduceMotion) {
                travel.animateTo(0f, tween(180 + (310 * travel.value).toInt(), easing = ReturnEasing))
            }
            onPulledOutChange(false)
            // 动画结束后等袋口绘制完再移走浮层。直接切换时两处封面同时交接。
            if (!reduceMotion) withFrameNanos { }
            onDismiss()
        }
    }

    fun settleCover(open: Boolean) {
        if ((stage != PassportStage.FLOATING && stage != PassportStage.OPEN) || isClosing || pageTurn != null) return
        val dragged = coverDrag
        val target = if (open) 1f else 0f
        if (open != (stage == PassportStage.OPEN)) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        stage = PassportStage.OPENING
        scope.launch {
            if (dragged != null) opening.snapTo(dragged)
            coverDrag = null
            if (reduceMotion) {
                opening.snapTo(target)
            } else {
                val duration = when {
                    dragged != null -> 110 + (300 * kotlin.math.abs(target - dragged)).toInt()
                    open -> 540
                    else -> 460
                }
                val easing = if (dragged == null) CoverEasing else ReleaseEasing
                opening.animateTo(target, tween(duration, easing = easing))
            }
            // 封面完全遮住内页后才复位，避免合盖时闪回地图。
            if (!open) currentPage = 0
            stage = if (open) PassportStage.OPEN else PassportStage.FLOATING
        }
    }

    fun beginTurn(direction: Int): PassportPageTurn? {
        if (stage != PassportStage.OPEN || isClosing || pageTurn != null) return null
        val target = currentPage + direction
        if (target !in 0 until totalPages) return null
        return PassportPageTurn(currentPage, target).also { pageTurn = it }
    }

    fun finishTurn(turn: PassportPageTurn, commit: Boolean) {
        if (commit) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            if (!reduceMotion) turn.settle(commit)
            if (commit) currentPage = turn.to
            pageTurn = null
        }
    }

    fun turnByTap(direction: Int) {
        if (direction < 0 && currentPage == 0) {
            settleCover(open = false)
        } else {
            beginTurn(direction)?.let { finishTurn(it, commit = true) }
        }
    }

    @Composable
    fun RenderPassportPage(pageIdx: Int) {
        if (pageIdx == 0) {
            ChinaProvinceMapPage(
                pageNumber = 1,
                totalPages = totalPages,
                litProvinces = litProvinces,
                cityStamps = cityStamps,
            )
        } else {
            CityStampPage(
                pageNumber = pageIdx + 1,
                totalPages = totalPages,
                page = stampPages.getOrNull(pageIdx - 1),
                onStampClick = { stamp -> selectedStampForFacts = stamp },
            )
        }
    }

    // 手势留在静止的书本容器上，翻过 90° 的封面不会带走手指的触摸坐标。
    val swipeBook = Modifier.pointerInput(stage, isClosing, totalPages, reduceMotion) {
        if (isClosing || stage == PassportStage.OPENING || stage == PassportStage.PULLING_OUT) return@pointerInput
        val onCover = stage == PassportStage.FLOATING
        val velocity = VelocityTracker()
        var distance = 0f
        var leaf: PassportPageTurn? = null
        var turningCover = false
        val width = size.width * (if (onCover) ClosedScale else 1f)
        fun finish(cancelled: Boolean) {
            val sign = leaf?.let { it.from - it.to } ?: if (onCover) -1 else 1
            val forward = distance * sign
            val speed = velocity.calculateVelocity().x * sign
            val threshold = 650.dp.toPx()
            val flick = speed > threshold && forward > 16.dp.toPx()
            val commit = !cancelled && speed > -threshold && (forward >= width * 0.24f || flick)
            if (turningCover) settleCover(open = onCover == commit)
            leaf?.let { finishTurn(it, commit) }
        }
        detectHorizontalDragGestures(
            onDragStart = {
                velocity.resetTracking()
                distance = 0f
                leaf = null
                turningCover = false
            },
            onHorizontalDrag = { change, dx ->
                change.consume()
                velocity.addPosition(change.uptimeMillis, change.position)
                distance += dx
                if (leaf == null && !turningCover && pageTurn == null && distance != 0f) {
                    turningCover = if (onCover) distance < 0f else currentPage == 0 && distance > 0f
                    if (!turningCover && !onCover) leaf = beginTurn(if (distance < 0f) 1 else -1)
                }
                if (!reduceMotion) {
                    if (turningCover) {
                        val from = if (onCover) 0f else 1f
                        coverDrag = (from - distance / width).coerceIn(0f, 1f)
                    }
                    leaf?.let { it.progress = (distance * (it.from - it.to) / width).coerceIn(0f, 1f) }
                }
            },
            onDragEnd = { finish(cancelled = false) },
            onDragCancel = { finish(cancelled = true) },
        )
    }

    // 点书外和系统返回都只退一层。合盖动画期间不接受第二次收起。
    fun closeOneStep() {
        if (selectedStampForFacts != null) {
            selectedStampForFacts = null
            return
        }
        when (stage) {
            PassportStage.OPEN -> settleCover(open = false)
            PassportStage.FLOATING, PassportStage.PULLING_OUT -> returnToPocket()
            PassportStage.OPENING -> Unit
        }
    }

    Dialog(
        onDismissRequest = ::closeOneStep,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        // 仅在窗口首次挂载时关闭系统 Dialog 默认瞬时黑底与窗口淡入动画（切勿在 SideEffect 中逐帧修改 Window）
        val dialogView = LocalView.current
        val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            dialogWindow?.setDimAmount(0f)
            dialogWindow?.setWindowAnimations(0)
            onDispose {}
        }

        BackHandler(onBack = ::closeOneStep)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val origin = coords.positionOnScreen()
                    if (overlayOriginOnScreen != origin) {
                        overlayOriginOnScreen = origin
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // 独立背景遮罩层：仅修改 GPU 图层 alpha，避免逐帧触发外层容器 drawWithContent 重绘
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.68f * travel.value }
                    .background(Color.Black),
            )
            val screenW = maxWidth
            val screenH = maxHeight
            val screenWidthPx = with(density) { screenW.toPx() }
            val screenHeightPx = with(density) { screenH.toPx() }

            // 右半页放大铺开后的目标尺寸（1:1 原生分辨率渲染，缩放只从 pocketScale -> closedScale -> 1.0）
            val safe = WindowInsets.safeDrawing.asPaddingValues()
            val direction = LocalLayoutDirection.current
            val side = maxOf(safe.calculateLeftPadding(direction), safe.calculateRightPadding(direction))
            val availableW = (screenW - (side + 16.dp) * 2).coerceAtLeast(1.dp)
            val spread = availableW >= MinSpreadWidth
            val pageW = if (spread) minOf(availableW / 2, 420.dp) else (screenW - 24.dp).coerceIn(1.dp, 420.dp)
            // 窄屏侧边几乎没有留白，在上下两端都留出点按空间。
            val clearanceY = if (screenW - pageW < 120.dp) 28.dp else 4.dp
            val topSpace = safe.calculateTopPadding() + clearanceY
            val bottomSpace = safe.calculateBottomPadding() + clearanceY
            val availableH = (screenH - topSpace - bottomSpace).coerceAtLeast(1.dp)
            val pageH = minOf(screenH * 0.78f, pageW * 1.48f).coerceAtLeast(430.dp).coerceAtMost(availableH)
            // 矮屏仅在展开时让页面避开系统栏，出袋时仍对齐原书脊。
            val margin = (screenH - pageH) * 0.5f
            val openOffsetY = with(density) {
                ((topSpace - margin).coerceAtLeast(0.dp) - (bottomSpace - margin).coerceAtLeast(0.dp)).toPx()
            }
            val closedScale = ClosedScale

            val pageWidthPx = with(density) { pageW.toPx() }
            val pageHeightPx = with(density) { pageH.toPx() }
            val spreadShift = if (spread) pageWidthPx * 0.5f else 0f

            val closeLabel = stringResource(
                if (stage == PassportStage.OPEN) R.string.passport_close_cover else R.string.passport_close,
            )
            val closeOnBlank = if (isClosing || stage == PassportStage.OPENING) Modifier else Modifier
                .semantics {
                    onClick(label = closeLabel) {
                        closeOneStep()
                        true
                    }
                }
                .pointerInput(stage, pageWidthPx, pageHeightPx, openOffsetY, spreadShift) {
                    // 内衬和右页都属于书本，宽屏摊开后两侧的桌面可点按合盖。
                    val top = (size.height - pageHeightPx) / 2f + openOffsetY
                    val spine = (size.width - pageWidthPx) / 2f + spreadShift
                    detectTapGestures { tap ->
                        val onBook = stage == PassportStage.OPEN &&
                            tap.y in top..(top + pageHeightPx) && tap.x in (spine - pageWidthPx)..(spine + pageWidthPx)
                        if (!onBook) closeOneStep()
                    }
                }

            // 基于卡袋锚点计算精确的起始坐标、缩放比例与袋口裁剪线
            val origin = overlayOriginOnScreen
            val anchor = pocketAnchor
            val hasExactAnchor = origin != null && anchor != null && anchor.bookWidthPx > 0f

            val pocketScale = if (hasExactAnchor) {
                (anchor.bookWidthPx / pageWidthPx).coerceIn(0.35f, 0.85f)
            } else {
                0.54f
            }
            val startOffsetX = if (hasExactAnchor) {
                (anchor.bookLeftOnScreen - origin.x + anchor.bookWidthPx * 0.5f) - screenWidthPx * 0.5f
            } else {
                0f
            }
            val startOffsetY = if (hasExactAnchor) {
                val bookTopInOverlay = anchor.bookTopOnScreen - origin.y
                bookTopInOverlay - (screenHeightPx - pageHeightPx) * 0.5f
            } else {
                with(density) { 120.dp.toPx() }
            }
            val pocketLipLeftY = if (hasExactAnchor) {
                anchor.pocketLipLeftYOnScreen - origin.y
            } else {
                screenHeightPx
            }
            val pocketLipRightY = if (hasExactAnchor) {
                anchor.pocketLipRightYOnScreen - origin.y
            } else {
                screenHeightPx
            }
            val pocketLeftX = if (hasExactAnchor) {
                anchor.pocketLeftOnScreen - origin.x
            } else {
                0f
            }
            val pocketRightX = if (hasExactAnchor) {
                pocketLeftX + anchor.pocketWidthPx
            } else {
                screenWidthPx
            }
            val scaleYAtPocket = if (hasExactAnchor) anchor.bookHeightPx / pageHeightPx else pocketScale
            // 窄屏上袋口可能比悬浮的书底更高。按书底实际位置补足净空，
            // 额外的抬升集中在出袋处，避免刚起步就大幅上窜。
            val topAtPocket = (screenHeightPx - pageHeightPx) * 0.5f + startOffsetY
            val topAtCenter = (screenHeightPx - pageHeightPx * closedScale) * 0.5f
            val releaseTop = lerpFloat(topAtPocket, topAtCenter, rise(PocketRelease))
            val releaseHeight = pageHeightPx * lerpFloat(scaleYAtPocket, closedScale, approach(PocketRelease))
            val clearance = with(density) { 26.dp.toPx() }
            val extraLift = (releaseTop + releaseHeight + clearance - pocketLipLeftY).coerceAtLeast(0f)

            val coverInteraction = remember { MutableInteractionSource() }
            val coverPress = rememberPocketPress(coverInteraction)
            // 仅在越过袋口临界点时翻转一次，避免抽出/放回期间每帧都使裁剪容器的绘制记录失效
            val isBelowPocketLip by remember { derivedStateOf { travel.value < PocketRelease } }

            // 全屏封套口裁剪容器：抽出/插回期间严格沿斜切真皮袋口 S 曲线精准裁剪护照下半截
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(closeOnBlank)
                    .drawWithCache {
                        val lipPath = Path().apply {
                            pocketLip(
                                PocketStyle.Journal, pocketLeftX, pocketLipLeftY,
                                pocketRightX - pocketLeftX, pocketLipRightY - pocketLipLeftY,
                            )
                            lineTo(size.width, pocketLipRightY)
                            lineTo(size.width, 0f)
                            lineTo(0f, 0f)
                            lineTo(0f, pocketLipLeftY)
                            close()
                        }
                        onDrawWithContent {
                            if (hasExactAnchor && isBelowPocketLip) {
                                clipPath(lipPath) { this@onDrawWithContent.drawContent() }
                            } else {
                                drawContent()
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // 整本护照舞台（包含底层右页组 + 铰接在左侧书脊上的可翻转封面）
                Box(
                    modifier = Modifier
                        .size(width = pageW, height = pageH)
                        .then(
                            if (spread) Modifier.graphicsLayer { translationX = spreadShift * zoom }
                            else Modifier,
                        )
                        .then(swipeBook)
                        .graphicsLayer {
                            val t = travel.value
                            val arc = extraLift * lift(t) / lift(PocketRelease)
                            val towardHand = approach(t)
                            // 抽出时只消去袋中的倾角，悬停时封面正对视线。
                            val inPocket = (1f - rise(t)) * (1f - flip)
                            val spreadPeekX = pageWidthPx * 0.08f * sin(flip * PI).toFloat() * (1f - zoom)
                            val centeredY = pageHeightPx * (1f - closedScale) * (1f - zoom) * 0.5f
                            transformOrigin = TransformOrigin(0.5f, 0f)
                            scaleX = lerpFloat(lerpFloat(pocketScale, closedScale, towardHand), 1f, zoom)
                            scaleY = lerpFloat(lerpFloat(scaleYAtPocket, closedScale, towardHand), 1f, zoom)
                            rotationY = PocketBookTilt * inPocket
                            rotationZ = PocketBookRotation * inPocket
                            cameraDistance = 14f * density.density
                            translationX = lerpFloat(startOffsetX, 0f, towardHand) + spreadPeekX
                            translationY = lerpFloat(startOffsetY, centeredY, rise(t)) - arc + openOffsetY * zoom
                            alpha = when {
                                origin == null && !reduceMotion -> 0f
                                hasExactAnchor && !reduceMotion -> (t / (PocketHandoff * 0.5f)).coerceIn(0f, 1f)
                                else -> 1f
                            }
                        },
                ) {
                    PassportPageBlock(
                        pageW,
                        Modifier.matchParentSize().graphicsLayer {
                            scaleX = 1f - zoom * 0.03f
                            scaleY = 1f - zoom * 0.02f
                            transformOrigin = TransformOrigin(0f, 0f)
                        },
                    )

                // 翻动时，纸背会从左侧封面内衬上方经过书脊。
                // 抽出与放回期间封面完全闭合（flip == 0f），跳过底层地图/印章内页的组合与绘制，
                // 等悬浮就位后再挂载内页，消除首帧卡顿与动画期冗余 GPU 渲染。
                val mountInnerPages = stage != PassportStage.PULLING_OUT && !isClosing
                if (mountInnerPages) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .zIndex(if (pageTurn != null) 1f else 0f)
                            .then(if (stage == PassportStage.FLOATING) Modifier.clearAndSetSemantics {} else Modifier)
                            .graphicsLayer {
                                shape = BookShape
                                // 闭合状态由 PassportPageBlock 承担静态投影；仅翻开时启用内页投影，避免逐帧重建 3D 阴影网格
                                shadowElevation = if (flip > 0f) (14f + 4f * zoom).dp.toPx() else 0f
                            }
                            .background(PassportPalette.PaperBase, BookShape)
                            .drawWithCache {
                                val outline = BookShape.createOutline(size, layoutDirection, this)
                                val paper = Path().apply { addOutline(outline) }
                                onDrawWithContent {
                                    drawContent()
                                    val turn = flip
                                    if (turn > 0f && turn < 0.72f) {
                                        val edge = size.width * (1f - 2f * position).coerceAtLeast(0f)
                                        val blur = size.width * (0.055f + 0.32f * sin(turn * PI).toFloat())
                                        clipPath(paper) {
                                            drawPageShadow(edge - blur * 0.16f, blur, (0.72f - turn) * 3.5f)
                                        }
                                    }
                                }
                            },
                    ) {
                        // 页面身份与翻动方向无关，落页时继续复用原来的地图或印章。
                        val turn = pageTurn
                        for (page in (turn?.base ?: currentPage) downTo (turn?.leaf ?: currentPage)) {
                            key(page) {
                                val leaf = turn?.takeIf { it.leaf == page }
                                Box(modifier = Modifier.fillMaxSize().passportSheet(leaf, firstPage = page == 0)) {
                                    RenderPassportPage(page)
                                }
                            }
                        }

                        // 印章页只占用装订留白。提示跟随按压形变，实际命中区不移动。
                        if (stage == PassportStage.OPEN || stage == PassportStage.OPENING) {
                            PassportPageEdge(
                                forward = false,
                                onMap = currentPage == 0,
                                visible = showEdges,
                                enabled = stage == PassportStage.OPEN && pageTurn == null,
                                onClick = { turnByTap(-1) },
                                modifier = Modifier.align(Alignment.CenterStart),
                            )
                            if (currentPage < totalPages - 1) {
                                PassportPageEdge(
                                    forward = true,
                                    onMap = currentPage == 0,
                                    visible = showEdges,
                                    enabled = stage == PassportStage.OPEN && pageTurn == null,
                                    onClick = { turnByTap(1) },
                                    modifier = Modifier.align(Alignment.CenterEnd),
                                )
                            }
                        }
                    }
                }

                // 封板绕书脊翻满半圈，内衬留在左侧，装订处不遮挡右页的手势区。
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            rotationY = -180f * flip
                            cameraDistance = 18f * density.density
                        }
                        .drawWithCache {
                            val outline = BookShape.createOutline(size, layoutDirection, this)
                            val board = Path().apply { addOutline(outline) }
                            val gleam = Brush.linearGradient(
                                0f to Color.Transparent, 0.35f to Color(0x0CFFDA93),
                                0.52f to Color(0x48FFF0C2), 0.68f to Color(0x19FFDC9F), 1f to Color.Transparent,
                                end = Offset(size.width, size.height * 0.24f),
                            )
                            onDrawWithContent {
                                drawContent()
                                val arc = sin(flip * PI).toFloat()
                                val pull = travel.value
                                val lift = 4f * pull * (1f - pull)
                                val strength = arc + 0.58f * lift
                                if (strength > 0f) {
                                    val shift = size.width * if (lift > 0f) pull - 0.35f else 0.85f - 1.4f * position
                                    clipPath(board) {
                                        translate(left = shift) {
                                            drawRect(gleam, Offset(-shift, 0f), alpha = strength.coerceAtMost(1f))
                                        }
                                    }
                                }
                            }
                        }
                        .then(
                            if (stage == PassportStage.FLOATING && !inside) {
                                Modifier.clickable(
                                    interactionSource = coverInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = { settleCover(open = true) },
                                )
                            } else Modifier,
                        ),
                ) {
                    if (inside) {
                        RailfanPassportInsideCover(
                            litProvinceCount = litProvinces.size,
                            cityStampCount = cityStamps.size,
                            showSummary = spread,
                            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = -1f },
                        )
                        // 最上面一张由翻页动画接手，下方有已翻过的纸时才遮住红色内衬。
                        if ((pageTurn?.leaf ?: currentPage) > 0) {
                            Box(
                                Modifier.size(pageW, pageH).passportPageBack(),
                            )
                        }
                    } else {
                        RailfanPassportCover(coverPress, Modifier.fillMaxSize())
                    }
                }
                }

                // 移动的书在独立窗口内。仅在袋口裁剪阶段挂载袋口投影，离开袋口后立即卸载以消除多余离屏合成。
                if (hasExactAnchor && isBelowPocketLip) {
                    val headroom = 24.dp
                    PocketLipShadow(
                        style = PocketStyle.Journal,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset(pocketLeftX.roundToInt(), (pocketLipLeftY - headroom.toPx()).roundToInt())
                            }
                            .width(with(density) { (pocketRightX - pocketLeftX).toDp() })
                            .height(headroom + PocketStyle.Journal.lipDepth + 48.dp)
                            .graphicsLayer {
                                blendMode = BlendMode.SrcAtop
                                alpha = ((PocketRelease - travel.value) / 0.025f).coerceIn(0f, 1f)
                            }
                            .padding(top = headroom),
                    )
                }
            }
        }

        // 点击任意城市印章时展示该城的小知识弹框（完整保留并延续原城市图鉴体验）
        selectedStampForFacts?.let { stamp ->
            CityStampFactsDialog(
                stamp = stamp,
                unlockedFacts = unlockedFacts,
                onDismiss = { selectedStampForFacts = null },
            )
        }
    }
}

@Composable
private fun PassportPageEdge(
    forward: Boolean,
    onMap: Boolean,
    visible: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val pressure = rememberPocketPress(source)
    val reduced = LocalReduceMotion.current
    val label = stringResource(when {
        forward -> R.string.passport_next_page
        onMap -> R.string.passport_close_cover
        else -> R.string.passport_prev_page
    })
    val width = when {
        onMap -> if (forward) 52.dp else 48.dp
        forward -> 26.dp
        else -> 28.dp
    }
    val tab = if (forward) RoundedCornerShape(12.dp, 0.dp, 0.dp, 12.dp)
        else RoundedCornerShape(0.dp, 12.dp, 12.dp, 0.dp)
    val reveal by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduced) snap() else Motion.expressiveSpatial,
        label = "passport_page_edge",
    )
    Box(
        // 地图页底部的省份和详情按钮延伸到两侧；翻页热区仅包围中线上的页签。
        modifier.then(if (onMap) Modifier.height(92.dp) else Modifier.fillMaxHeight()).width(width)
            .then(if (enabled) Modifier.semantics { contentDescription = label } else Modifier.clearAndSetSemantics {})
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = if (forward) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier.size(18.dp, 40.dp)
                .graphicsLayer {
                    val press = pressure.value
                    transformOrigin = TransformOrigin(if (forward) 1f else 0f, 0.5f)
                    alpha = reveal.coerceIn(0f, 1f)
                    scaleX = reveal.coerceAtLeast(0f) * (1f + press * 0.25f)
                    scaleY = 1f - 0.13f * press
                }
                .background(PassportPalette.CoverMid.copy(alpha = 0.105f), tab),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (forward) Icons.Default.ChevronRight else Icons.Default.ChevronLeft,
                contentDescription = null,
                tint = PassportPalette.CoverMid,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 封面翻开后的内衬页（勃艮第安全底纹 + 持证人铁道档案摘要）。
 */
@Composable
private fun RailfanPassportInsideCover(
    litProvinceCount: Int,
    cityStampCount: Int,
    showSummary: Boolean,
    modifier: Modifier = Modifier,
) {
    val leather = com.hsr.railfocus.ui.components.rememberLeatherNormalBitmap()
    Box(
        modifier = modifier
            .clearAndSetSemantics {}
            .clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
            .drawWithCache {
                val surface = Brush.linearGradient(
                    listOf(Color(0xFF97384A), PassportPalette.CoverMid, PassportPalette.CoverInnerEndpaper),
                )
                val gutter = Brush.horizontalGradient(
                    0f to Color.Transparent, 0.46f to Color(0x72C45768),
                    0.83f to Color(0xB3430911), 1f to PassportPalette.CoverDarkEdge,
                    startX = size.width - 16.dp.toPx(),
                )
                val edge = Brush.verticalGradient(
                    0f to Color(0x88FFDBB2), 0.006f to Color.Transparent,
                    0.985f to Color.Transparent, 1f to Color(0xAA210508),
                )
                onDrawBehind {
                    drawRect(surface)
                    drawRect(gutter)
                    drawLeather(leather, 1f, 0.37f)
                    drawRect(edge)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (!showSummary) return@Box
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 20.dp.toPx()
            var y = step
            while (y < size.height) {
                drawLine(
                    color = PassportPalette.GoldFoil.copy(alpha = 0.08f),
                    start = Offset(16.dp.toPx(), y),
                    end = Offset(size.width - 16.dp.toPx(), y),
                    strokeWidth = 0.8.dp.toPx(),
                )
                y += step
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            BulletTrainIcon(size = 32.dp, tint = PassportPalette.GoldFoil.copy(alpha = 0.65f))
            Text(
                text = stringResource(R.string.passport_cover_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PassportPalette.GoldFoil.copy(alpha = 0.85f),
            )
            Text(
                text = stringResource(R.string.passport_pocket_summary, litProvinceCount, 34, cityStampCount),
                style = MaterialTheme.typography.labelSmall,
                color = PassportPalette.GoldFoilSoft.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun CityStampFactsDialog(
    stamp: VisitedCityStamp,
    unlockedFacts: Set<String>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var available by remember(stamp.city) { mutableStateOf<List<StationFact>>(emptyList()) }
    val facts = remember(stamp.city, available, unlockedFacts) {
        available.filter { it.isUnlockedFor(stamp.city, unlockedFacts) }
    }
    val spec = remember(stamp.city, stamp.province) { CityStampCatalog.resolve(stamp.city, stamp.province) }

    LaunchedEffect(context, stamp.city) {
        StationFactsProvider.load(context)
        StationFactsProvider.observeFactsForCity(stamp.city).collect { available = it }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = PassportPalette.PaperBase,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = spec.inkColor.copy(alpha = 0.12f),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CityStampEmblem(
                            emblem = spec.emblem,
                            inkColor = spec.inkColor,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Column {
                    Text(
                        text = "${stamp.city} · ${spec.motifLabel}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = PassportPalette.InkPrimary,
                    )
                    Text(
                        text = stringResource(
                            R.string.passport_stamp_dialog_meta,
                            stamp.formattedFirstDate,
                            stamp.visitCount,
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = PassportPalette.InkSecondary,
                    )
                }
            }
        },
        text = {
            if (facts.isEmpty()) {
                Text(
                    text = stringResource(R.string.album_no_unlocked),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PassportPalette.InkSecondary,
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    facts.forEach { f ->
                        Surface(
                            color = PassportPalette.PaperEdge.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = passportFactIcon(f.category),
                                    contentDescription = null,
                                    tint = spec.inkColor,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = f.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = spec.inkColor,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = f.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PassportPalette.InkPrimary,
                                        lineHeight = 20.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            RailTextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.album_dialog_close),
                    fontWeight = FontWeight.Bold,
                    color = spec.inkColor,
                )
            }
        },
    )
}

private fun passportFactIcon(category: String): ImageVector = when (category) {
    "美食" -> Icons.Default.Restaurant
    "历史" -> Icons.Default.HistoryEdu
    "地理" -> Icons.Default.Public
    "人文" -> Icons.Default.Palette
    "铁路" -> Icons.Default.Train
    "地标" -> Icons.Default.Place
    "趣闻" -> Icons.Default.AutoAwesome
    "风物" -> Icons.Default.LocalMall
    "漫游" -> Icons.Default.TravelExplore
    else -> Icons.Default.Lightbulb
}
