package com.hsr.railfocus.ui.passport

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.StationFact
import com.hsr.railfocus.domain.model.StationFactsProvider
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.pressScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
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

/**
 * 护照斜切真皮封套的袋口 S 形斜切曲线（封套绘制与抽出裁剪共用，保证 100% 像素级贴合）。
 */
private fun Path.addDiagonalFolioLip(
    startX: Float,
    endX: Float,
    leftY: Float,
    rightY: Float,
) {
    val span = endX - startX
    moveTo(startX, leftY)
    cubicTo(
        startX + span * 0.36f, leftY + (rightY - leftY) * 0.08f,
        startX + span * 0.58f, rightY - (rightY - leftY) * 0.10f,
        endX, rightY,
    )
}

/**
 * 嵌入「我的」面板中的「记录本」暖棕鞍革斜切护照封套：
 * - 与下方墨绿金属包边「车票夹」形成鲜明材质与造型区隔（暖栗鞍革斜切封套 + 立体黄铜按扣 + 3D 厚脊护照）；
 * - 采用多层环境光遮蔽、立体内凹卡槽阴影、皮革折边高光与书页厚度，呈现真实 3D 实体质感。
 */
@Composable
fun RailfanPassportPocketCard(
    litProvinceCount: Int,
    totalProvinceCount: Int = 34,
    cityStampCount: Int,
    isPulledOut: Boolean = false,
    onAnchorChanged: (PassportPocketAnchor) -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val view = LocalView.current
    val density = LocalDensity.current
    val winLoc = remember { IntArray(2) }

    // 与覆盖层完全一致的基准比例（width:height = 1:1.48），保证从封套抽出瞬间零跳变
    val embeddedBookW = 196.dp
    val embeddedBookH = 290.dp
    val referenceCoverW = 360.dp
    val referenceCoverH = 532.dp
    val embeddedCoverScale = 196f / 360f

    val cardHeightDp = 224.dp
    val lipLeftFromBottomDp = 112.dp
    val lipRightFromBottomDp = 82.dp

    Card(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, Color(0xFF8C5D3E).copy(alpha = 0.38f)),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF2B1A12),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeightDp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF3E261A),
                            Color(0xFF2B1A12),
                            Color(0xFF1F120C),
                        ),
                    ),
                )
                .onGloballyPositioned { coords ->
                    view.getLocationOnScreen(winLoc)
                    val pos = coords.positionInRoot()
                    val cardLeft = winLoc[0] + pos.x
                    val cardTop = winLoc[1] + pos.y
                    val cardW = coords.size.width.toFloat()
                    val cardH = coords.size.height.toFloat()
                    if (cardW > 0f && cardH > 0f) {
                        val bw = with(density) { embeddedBookW.toPx() }
                        val bh = with(density) { embeddedBookH.toPx() }
                        val topInset = with(density) { 16.dp.toPx() }
                        val leftFromBottom = with(density) { lipLeftFromBottomDp.toPx() }
                        val rightFromBottom = with(density) { lipRightFromBottomDp.toPx() }
                        onAnchorChanged(
                            PassportPocketAnchor(
                                bookLeftOnScreen = cardLeft + (cardW - bw) * 0.5f,
                                bookTopOnScreen = cardTop + topInset,
                                bookWidthPx = bw,
                                bookHeightPx = bh,
                                pocketLeftOnScreen = cardLeft,
                                pocketWidthPx = cardW,
                                pocketLipLeftYOnScreen = cardTop + cardH - leftFromBottom,
                                pocketLipRightYOnScreen = cardTop + cardH - rightFromBottom,
                            ),
                        )
                    }
                },
        ) {
            // 1. 立体深凹麂皮内腔 + 顶部倒角高光（营造厚实皮革封套的 3D 腔体纵深）
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padH = 14.dp.toPx()
                val padTop = 10.dp.toPx()
                val cavityW = size.width - padH * 2f
                val cavityH = 148.dp.toPx()
                val corner = 20.dp.toPx()

                // 外部皮革顶沿微高光
                drawLine(
                    color = Color(0xFFD6A47C).copy(alpha = 0.24f),
                    start = Offset(24.dp.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - 24.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx(),
                )

                // 深色内凹卡槽底色
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF140B07), Color(0xFF1E120C), Color(0xFF160D09)),
                        startY = padTop,
                        endY = padTop + cavityH,
                    ),
                    topLeft = Offset(padH, padTop),
                    size = Size(cavityW, cavityH),
                    cornerRadius = CornerRadius(corner),
                )
                // 内凹槽顶边强烈内阴影（3D 凹陷感关键）
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent),
                        startY = padTop,
                        endY = padTop + 18.dp.toPx(),
                    ),
                    topLeft = Offset(padH, padTop),
                    size = Size(cavityW, 20.dp.toPx()),
                    cornerRadius = CornerRadius(corner),
                )
                // 内凹槽微弱反光描边
                drawRoundRect(
                    color = Color(0xFF8A5E42).copy(alpha = 0.25f),
                    topLeft = Offset(padH, padTop),
                    size = Size(cavityW, cavityH),
                    cornerRadius = CornerRadius(corner),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            // 2. 嵌入其中的 3D 精装勃艮第记录本（带右侧象牙书页厚度块 + 立体书脊 + 深投影）
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .wrapContentSize(align = Alignment.TopCenter, unbounded = true)
                    .requiredSize(width = referenceCoverW, height = referenceCoverH)
                    .graphicsLayer {
                        scaleX = embeddedCoverScale
                        scaleY = embeddedCoverScale
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        alpha = if (isPulledOut) 0f else 1f
                    },
            ) {
                // 3D 书页厚边叠层（在封面右侧露出厚实纸页切口）
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(x = 9.dp, y = 5.dp)
                        .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFFCBBBA0), Color(0xFFF3E9D2), Color(0xFFD8C9AE)),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .shadow(
                            elevation = 18.dp,
                            shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp),
                            ambientColor = Color.Black.copy(alpha = 0.65f),
                            spotColor = Color.Black.copy(alpha = 0.72f),
                        ),
                ) {
                    RailfanPassportCover(modifier = Modifier.fillMaxSize())
                }
            }

            // 3. 前景暖栗色鞍革斜切皮套（不对称 S 形斜切袋口 + 3D 皮革倒角高光 + 双排缝线 + 立体黄铜按扣）
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val leftY = h - lipLeftFromBottomDp.toPx()
                val rightY = h - lipRightFromBottomDp.toPx()

                val lipLine = Path().apply {
                    addDiagonalFolioLip(0f, w, leftY, rightY)
                }
                val flapPath = Path().apply {
                    addDiagonalFolioLip(0f, w, leftY, rightY)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }

                // 封套边缘投射在护照封面上的深厚 3D 阴影（向上渐变柔和扩散）
                val castShadowPath = Path().apply {
                    val shiftUp = 16.dp.toPx()
                    addDiagonalFolioLip(0f, w, leftY - shiftUp, rightY - shiftUp)
                    lineTo(w, rightY + 4.dp.toPx())
                    lineTo(0f, leftY + 4.dp.toPx())
                    close()
                }
                drawPath(
                    path = castShadowPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.48f)),
                        startY = minOf(leftY, rightY) - 16.dp.toPx(),
                        endY = maxOf(leftY, rightY) + 4.dp.toPx(),
                    ),
                )

                // 暖栗色鞍革 3D 曲面渐变袋身（左上受光略亮、右下沉暗）
                drawPath(
                    path = flapPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF6B412A),
                            Color(0xFF512F1E),
                            Color(0xFF3A2013),
                            Color(0xFF2B160D),
                        ),
                        start = Offset(0f, leftY),
                        end = Offset(w, h),
                    ),
                )

                // 皮革折边 3D 立体倒角（亮色镜面顶沿 + 紧邻深色折边暗线）
                drawPath(
                    path = lipLine,
                    color = Color(0xFFE3B68B).copy(alpha = 0.58f),
                    style = Stroke(width = 1.6.dp.toPx()),
                )
                val bevelDarkLine = Path().apply {
                    addDiagonalFolioLip(0f, w, leftY + 2.dp.toPx(), rightY + 2.dp.toPx())
                }
                drawPath(
                    path = bevelDarkLine,
                    color = Color.Black.copy(alpha = 0.35f),
                    style = Stroke(width = 1.2.dp.toPx()),
                )

                // 沿斜切袋口的浅金色手工马鞍车缝线
                val stitchLine = Path().apply {
                    addDiagonalFolioLip(14.dp.toPx(), w - 14.dp.toPx(), leftY + 8.dp.toPx(), rightY + 8.dp.toPx())
                }
                drawPath(
                    path = stitchLine,
                    color = Color(0xFFE9C98E).copy(alpha = 0.52f),
                    style = Stroke(
                        width = 1.05.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f)),
                    ),
                )

                // 右侧立体黄铜暗扣（深压皮革底圈 + 3D 金属球面渐变 + 顶部镜面高光弧）
                val studCenter = Offset(w - 30.dp.toPx(), rightY + 28.dp.toPx())
                val studR = 10.5.dp.toPx()
                // 皮革压痕投影
                drawCircle(
                    color = Color.Black.copy(alpha = 0.52f),
                    radius = studR + 2.2.dp.toPx(),
                    center = Offset(studCenter.x + 1.dp.toPx(), studCenter.y + 2.dp.toPx()),
                )
                // 外圈压环
                drawCircle(
                    color = Color(0xFF2A150B),
                    radius = studR + 1.2.dp.toPx(),
                    center = studCenter,
                )
                // 黄铜球面渐变
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFF0C2),
                            Color(0xFFE0B45F),
                            Color(0xFF9E702A),
                            Color(0xFF5D3E13),
                        ),
                        center = Offset(studCenter.x - studR * 0.32f, studCenter.y - studR * 0.32f),
                        radius = studR * 1.45f,
                    ),
                    radius = studR,
                    center = studCenter,
                )
                // 中心微小蚀刻环
                drawCircle(
                    color = Color(0xFF6B4818).copy(alpha = 0.5f),
                    radius = studR * 0.52f,
                    center = studCenter,
                    style = Stroke(width = 0.9.dp.toPx()),
                )
            }

            // 4. 封套左下烫金压印文字
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 64.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(R.string.passport_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFF9EED8),
                    letterSpacing = 1.2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.passport_pocket_summary,
                        litProvinceCount,
                        totalProvinceCount,
                        cityStampCount,
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = Color(0xFFE7C596).copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 全屏护照交互覆盖层：
 * 1. 从卡袋口垂直抽出（PULLING_OUT）-> 悬浮屏幕正中（FLOATING）；
 * 2. 点击封面 3D 翻开并移向右半页放大铺开（OPENING -> OPEN）；
 * 3. 关闭时按原路先落回袋口上方，再笔直插回卡袋中，全程无缝衔接不闪现。
 */
@Composable
fun RailfanPassportOverlay(
    litProvinces: Set<String>,
    cityStamps: List<VisitedCityStamp>,
    unlockedFacts: Set<String>,
    pocketAnchor: PassportPocketAnchor?,
    onOverlayReady: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val stampPages = remember(cityStamps) { partitionStampsIntoPages(cityStamps) }
    // 第 1 页永远为中国地图省份打卡页；后面至少 1 页印章页（空态时展示待盖章页）
    val totalPages = 1 + maxOf(1, stampPages.size)
    var currentPage by remember { mutableIntStateOf(0) }
    var turningLeafPage by remember { mutableStateOf<Int?>(null) }
    val pageTurnAnim = remember { Animatable(0f) }

    var stage by remember { mutableStateOf(if (reduceMotion) PassportStage.FLOATING else PassportStage.PULLING_OUT) }
    var isClosing by remember { mutableStateOf(false) }
    var selectedStampForFacts by remember { mutableStateOf<VisitedCityStamp?>(null) }
    var overlayOriginOnScreen by remember { mutableStateOf<Offset?>(null) }

    // 核心四段物理动画值：
    // 1. pullOutAnim: 0(藏在卡袋里，下半截被袋口弧线遮挡) -> 1(沿垂直方向抽出卡袋口)
    val pullOutAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    // 2. centerFloatAnim: 0(卡袋口正上方) -> 1(悬浮至屏幕中央并放大至阅读封面尺寸)
    val centerFloatAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    // 3. coverFlipAnim: 0(合拢) -> 1(封面绕左侧书脊 3D 翻开 172°)
    val coverFlipAnim = remember { Animatable(0f) }
    // 4. focusRightAnim: 0(悬浮缩略态) -> 1(视角移向右半页并放大铺开)
    val focusRightAnim = remember { Animatable(0f) }

    // 仅在覆盖层首次完成窗口定位（false -> true 触发一次）后启动抽出动画，
    // 绝不以坐标值本身作为 key，避免窗口微调取消正在执行的抽出协程。
    val isOverlayPositioned = overlayOriginOnScreen != null
    LaunchedEffect(isOverlayPositioned) {
        if (!isOverlayPositioned) return@LaunchedEffect
        onOverlayReady()
        if (reduceMotion) {
            pullOutAnim.snapTo(1f)
            centerFloatAnim.snapTo(1f)
            stage = PassportStage.FLOATING
        } else {
            try {
                // Beat 1: 垂直向上从卡袋弧形口中抽出
                pullOutAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 280, easing = CubicBezierEasing(0.22f, 0f, 0.16f, 1f)),
                )
                // Beat 2: 抽离袋口后平滑悬浮至屏幕正中并适度放大
                centerFloatAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 340f),
                )
            } finally {
                if (!isClosing) {
                    stage = PassportStage.FLOATING
                }
            }
        }
    }

    fun dismissSmoothly() {
        if (isClosing) return
        isClosing = true
        scope.launch {
            if (!reduceMotion) {
                if (focusRightAnim.value > 0.01f || coverFlipAnim.value > 0.01f) {
                    launch { focusRightAnim.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
                    coverFlipAnim.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
                }
                // 先从屏幕中央回到卡袋口正上方
                centerFloatAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 260, easing = CubicBezierEasing(0.30f, 0f, 0.20f, 1f)),
                )
                // 再笔直滑回卡袋里（重新被袋口弧线遮盖）
                pullOutAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
            }
            onDismiss()
        }
    }

    fun closeBookToFloating() {
        if (stage != PassportStage.OPEN || isClosing || turningLeafPage != null) return
        stage = PassportStage.OPENING
        scope.launch {
            currentPage = 0
            if (reduceMotion) {
                focusRightAnim.snapTo(0f)
                coverFlipAnim.snapTo(0f)
            } else {
                // 先从右半页拉回双页视角，再合拢封面
                focusRightAnim.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
                coverFlipAnim.animateTo(0f, tween(420, easing = CubicBezierEasing(0.32f, 0f, 0.2f, 1f)))
            }
            stage = PassportStage.FLOATING
        }
    }

    fun turnToNextPage() {
        if (stage != PassportStage.OPEN || isClosing || turningLeafPage != null) return
        if (currentPage >= totalPages - 1) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (reduceMotion) {
            currentPage += 1
            return
        }
        scope.launch {
            val prev = currentPage
            turningLeafPage = prev
            currentPage = prev + 1
            pageTurnAnim.snapTo(0f)
            pageTurnAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 270, easing = CubicBezierEasing(0.28f, 0f, 0.22f, 1f)),
            )
            turningLeafPage = null
        }
    }

    fun turnToPrevPage() {
        if (stage != PassportStage.OPEN || isClosing || turningLeafPage != null) return
        if (currentPage <= 0) {
            closeBookToFloating()
            return
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (reduceMotion) {
            currentPage -= 1
            return
        }
        scope.launch {
            val target = currentPage - 1
            turningLeafPage = target
            pageTurnAnim.snapTo(1f)
            pageTurnAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 270, easing = CubicBezierEasing(0.22f, 0f, 0.18f, 1f)),
            )
            currentPage = target
            turningLeafPage = null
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

    fun openBookAndZoomRight() {
        if (stage != PassportStage.FLOATING || isClosing) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        stage = PassportStage.OPENING
        scope.launch {
            if (reduceMotion) {
                coverFlipAnim.snapTo(1f)
                focusRightAnim.snapTo(1f)
                stage = PassportStage.OPEN
            } else {
                // Beat 1: 封面绕左侧书脊 3D 翻开，露出双页展开态势
                val flipJob = launch {
                    coverFlipAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 640, easing = CubicBezierEasing(0.22f, 0.08f, 0.22f, 1f)),
                    )
                }
                // Beat 2: 封面翻过中段后，视角自然平移至右半页并平滑放大铺开
                delay(280L)
                val zoomJob = launch {
                    focusRightAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 540, easing = CubicBezierEasing(0.2f, 0f, 0.15f, 1f)),
                    )
                }
                flipJob.join()
                zoomJob.join()
                stage = PassportStage.OPEN
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (stage == PassportStage.OPEN) closeBookToFloating() else dismissSmoothly()
        },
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

        BackHandler {
            when {
                selectedStampForFacts != null -> selectedStampForFacts = null
                stage == PassportStage.OPEN -> closeBookToFloating()
                else -> dismissSmoothly()
            }
        }

        val overlayWinLoc = remember { IntArray(2) }
        val pull = pullOutAnim.value
        val centerProgress = centerFloatAnim.value
        val scrimAlpha = (pull * 0.22f + centerProgress * 0.46f).coerceIn(0f, 0.68f)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    dialogView.getLocationOnScreen(overlayWinLoc)
                    val pos = coords.positionInRoot()
                    val origin = Offset(overlayWinLoc[0] + pos.x, overlayWinLoc[1] + pos.y)
                    if (overlayOriginOnScreen != origin) {
                        overlayOriginOnScreen = origin
                    }
                }
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    enabled = !isClosing && (stage == PassportStage.FLOATING || stage == PassportStage.PULLING_OUT),
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismissSmoothly() },
                ),
            contentAlignment = Alignment.Center,
        ) {
            val screenW = maxWidth
            val screenH = maxHeight
            val screenWidthPx = with(density) { screenW.toPx() }
            val screenHeightPx = with(density) { screenH.toPx() }

            // 右半页放大铺开后的目标尺寸（1:1 原生分辨率渲染，缩放只从 pocketScale -> closedScale -> 1.0）
            val pageW = (screenW - 24.dp).coerceAtMost(420.dp)
            val pageH = minOf(screenH * 0.78f, pageW * 1.48f).coerceAtLeast(430.dp)
            val closedScale = 0.64f

            val flip = coverFlipAnim.value
            val zoom = focusRightAnim.value
            val pageWidthPx = with(density) { pageW.toPx() }
            val pageHeightPx = with(density) { pageH.toPx() }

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
                val scaledBookH = pageHeightPx * pocketScale
                (bookTopInOverlay + scaledBookH * 0.5f) - screenHeightPx * 0.5f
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
            // 刚好把护照底边完全抽出斜切封套最高沿所需的垂直位移
            val pullUpDistance = if (hasExactAnchor) {
                val bookTopInOverlay = anchor.bookTopOnScreen - origin.y
                val scaledBookH = pageHeightPx * pocketScale
                val buriedDepth = (bookTopInOverlay + scaledBookH) - minOf(pocketLipLeftY, pocketLipRightY)
                (buriedDepth + with(density) { 18.dp.toPx() }).coerceAtLeast(scaledBookH * 0.45f)
            } else {
                with(density) { 110.dp.toPx() }
            }

            val baseScale = lerpFloat(pocketScale, closedScale, centerProgress)
            val currentScale = lerpFloat(baseScale, 1f, zoom)
            // 翻开瞬间书脊略向右移让用户看清左侧封面打开，随后 zoom -> 1 时视角稳稳对准右半页居中铺开
            val spreadPeekX = pageWidthPx * 0.24f * sin(flip * PI).toFloat() * (1f - zoom)
            val bookTx = lerpFloat(startOffsetX, 0f, centerProgress) + spreadPeekX
            val bookTy = lerpFloat(startOffsetY - pullUpDistance * pull, 0f, centerProgress)
            val liftTiltZ = -2.2f * sin(centerProgress * PI).toFloat()

            val coverInteraction = remember { MutableInteractionSource() }
            val clipByPocketLip = hasExactAnchor && centerProgress < 0.02f

            // 全屏封套口裁剪容器：抽出/插回期间严格沿斜切真皮袋口 S 曲线精准裁剪护照下半截
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        if (clipByPocketLip) {
                            val lipPath = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(size.width, 0f)
                                lineTo(size.width, pocketLipRightY)
                                lineTo(pocketRightX, pocketLipRightY)
                                val span = pocketRightX - pocketLeftX
                                cubicTo(
                                    pocketLeftX + span * 0.58f, pocketLipRightY - (pocketLipRightY - pocketLipLeftY) * 0.10f,
                                    pocketLeftX + span * 0.36f, pocketLipLeftY + (pocketLipRightY - pocketLipLeftY) * 0.08f,
                                    pocketLeftX, pocketLipLeftY,
                                )
                                lineTo(0f, pocketLipLeftY)
                                close()
                            }
                            clipPath(lipPath) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            drawContent()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // 整本护照舞台（包含底层右页组 + 铰接在左侧书脊上的可翻转封面）
                Box(
                    modifier = Modifier
                        .size(width = pageW, height = pageH)
                        .graphicsLayer {
                            scaleX = currentScale
                            scaleY = currentScale
                            translationX = bookTx
                            translationY = bookTy
                            alpha = if (origin != null) 1f else 0f
                            rotationZ = liftTiltZ
                        },
                ) {
                // 底层纸页厚度边缘（营造实体精装本右侧层叠纸边）
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(x = (5.dp * (1f - zoom * 0.5f)), y = (4.dp * (1f - zoom * 0.5f)))
                        .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp))
                        .background(PassportPalette.PaperEdge),
                )

                // 右半页主体（第 1 页中国省份打卡图 + 后续城市印章页；支持点击左右边缘及左右滑动触发 3D 翻页）
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .shadow(
                            elevation = if (zoom > 0.5f) 18.dp else 14.dp,
                            shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp),
                        )
                        .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp))
                        .background(PassportPalette.PaperBase)
                        .pointerInput(stage, isClosing) {
                            if (stage != PassportStage.OPEN || isClosing) return@pointerInput
                            var totalDragX = 0f
                            var triggered = false
                            val swipeThresholdPx = 42.dp.toPx()
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    totalDragX = 0f
                                    triggered = false
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    totalDragX += dragAmount
                                    if (!triggered && abs(totalDragX) >= swipeThresholdPx) {
                                        triggered = true
                                        change.consume()
                                        if (totalDragX < 0f) {
                                            turnToNextPage()
                                        } else {
                                            turnToPrevPage()
                                        }
                                    }
                                },
                            )
                        },
                ) {
                    // 当前底层页面
                    Box(modifier = Modifier.fillMaxSize()) {
                        RenderPassportPage(currentPage)
                    }

                    // 书页绕左侧书脊 3D 翻动层（点击边缘翻页时的实体翻页动效，而非平滑左右横滑）
                    val leaf = turningLeafPage
                    if (leaf != null) {
                        val t = pageTurnAnim.value
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                    rotationY = -102f * t
                                    cameraDistance = 18f * density.density
                                    alpha = (1f - ((t - 0.72f) / 0.28f).coerceIn(0f, 1f))
                                },
                        ) {
                            RenderPassportPage(leaf)
                            // 翻起纸页的动态折痕阴影
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = 0.16f * sin(t * PI).toFloat()),
                                            ),
                                        ),
                                    ),
                            )
                        }
                    }

                    // 左侧极窄的装订书脊露边（放大铺开后仍清晰保有「本子右半页」的实体感）
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxHeight()
                            .width(7.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        PassportPalette.CoverDarkEdge,
                                        PassportPalette.CoverDeep,
                                        PassportPalette.PaperGutterShadow.copy(alpha = 0.55f),
                                    ),
                                ),
                            ),
                    )

                    // 展开态左右边缘翻页热区（左边缘 -> 上一页 / 合拢，右边缘 -> 下一页）
                    if (stage == PassportStage.OPEN && !isClosing) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .width(48.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { turnToPrevPage() },
                                ),
                        )
                        if (currentPage < totalPages - 1) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .fillMaxHeight()
                                    .width(52.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { turnToNextPage() },
                                    ),
                            ) {
                                // 右下角极轻折角暗影，低调示意右侧仍有下一页可点击翻阅
                                Canvas(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(26.dp),
                                ) {
                                    val curl = Path().apply {
                                        moveTo(size.width, 0f)
                                        lineTo(size.width, size.height)
                                        lineTo(0f, size.height)
                                        close()
                                    }
                                    drawPath(
                                        path = curl,
                                        brush = Brush.linearGradient(
                                            colors = listOf(
                                                PassportPalette.PaperEdge.copy(alpha = 0.85f),
                                                PassportPalette.PaperGutterShadow.copy(alpha = 0.22f),
                                            ),
                                            start = Offset(0f, size.height),
                                            end = Offset(size.width, 0f),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                // 3D 铰接封面层（绕左侧书脊 TransformOrigin(0f, 0.5f) 旋转 0° -> -172°）
                // 当视角完全放大铺开到右半页后隐去，避免遮挡左侧翻页热区
                if (zoom < 0.995f) {
                    val coverRotY = -172f * flip
                    val showInsideCover = coverRotY <= -90f
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0f, 0.5f)
                                rotationY = coverRotY
                                cameraDistance = 18f * density.density
                                alpha = (1f - ((zoom - 0.55f) / 0.45f).coerceIn(0f, 1f))
                            }
                            .then(
                                if (stage == PassportStage.FLOATING) {
                                    Modifier
                                        .pressScale(coverInteraction, pressedScale = 0.965f)
                                        .clickable(
                                            interactionSource = coverInteraction,
                                            indication = null,
                                            onClick = { openBookAndZoomRight() },
                                        )
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        if (!showInsideCover) {
                            RailfanPassportCover(
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            // 封面内衬（反向绘制使镜像后文字正向可读）
                            RailfanPassportInsideCover(
                                litProvinceCount = litProvinces.size,
                                cityStampCount = cityStamps.size,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { scaleX = -1f },
                            )
                        }
                    }
                }
                }
            }

            // 展开阅读态：仅保留右上角轻关闭按钮，去掉轻触提示与底部页数栏
            AnimatedVisibility(
                visible = stage == PassportStage.OPEN && !isClosing,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(140)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 12.dp, end = 16.dp),
            ) {
                Surface(
                    onClick = { dismissSmoothly() },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.passport_close),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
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

/**
 * 勃艮第烫金皮质护照封面（卡袋内与抽出态共用完全一致的比例与排版，抽出瞬间零跳变）。
 */
@Composable
fun RailfanPassportCover(
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(
        topStart = 6.dp,
        bottomStart = 6.dp,
        topEnd = 18.dp,
        bottomEnd = 18.dp,
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        PassportPalette.CoverMid,
                        PassportPalette.CoverDeep,
                        PassportPalette.CoverDarkEdge,
                    ),
                ),
            ),
    ) {
        // 封面 3D 圆柱书脊高光/暗槽、顶沿高光反光与烫金双线压框
        Canvas(modifier = Modifier.fillMaxSize()) {
            val spineW = 20.dp.toPx()
            // 左侧 3D 圆柱状皮革书脊明暗渐变（暗边 -> 柔亮脊峰 -> 深压折痕）
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF28080E),
                        Color(0xFF7B2838),
                        Color(0xFF96384A).copy(alpha = 0.72f),
                        Color(0xFF2D0A11),
                        Color.Transparent,
                    ),
                    startX = 0f,
                    endX = spineW + 8.dp.toPx(),
                ),
                size = Size(spineW + 8.dp.toPx(), size.height),
            )
            // 书脊压印深槽与受光亮边
            drawLine(
                color = Color.Black.copy(alpha = 0.58f),
                start = Offset(spineW, 0f),
                end = Offset(spineW, size.height),
                strokeWidth = 1.6.dp.toPx(),
            )
            drawLine(
                color = PassportPalette.GoldFoilHighlight.copy(alpha = 0.26f),
                start = Offset(spineW + 1.8.dp.toPx(), 0f),
                end = Offset(spineW + 1.8.dp.toPx(), size.height),
                strokeWidth = 0.9.dp.toPx(),
            )
            // 封面左上斜面受光微光层（提升 3D 皮革立体光泽）
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.11f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.22f),
                    ),
                    start = Offset(spineW, 0f),
                    end = Offset(size.width, size.height),
                ),
            )
            // 顶部受光边线
            drawLine(
                color = Color(0xFFFFD9B0).copy(alpha = 0.28f),
                start = Offset(4.dp.toPx(), 1.dp.toPx()),
                end = Offset(size.width - 14.dp.toPx(), 1.dp.toPx()),
                strokeWidth = 1.2.dp.toPx(),
            )

            // 烫金内框
            val insetL = spineW + 14.dp.toPx()
            val insetR = 16.dp.toPx()
            val insetV = 16.dp.toPx()
            drawRoundRect(
                color = PassportPalette.GoldFoil.copy(alpha = 0.62f),
                topLeft = Offset(insetL, insetV),
                size = Size((size.width - insetL - insetR).coerceAtLeast(1f), (size.height - insetV * 2).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(10.dp.toPx()),
                style = Stroke(width = 1.4.dp.toPx()),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 36.dp, end = 22.dp, top = 30.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "RAIL FOCUS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.5.sp,
                    color = PassportPalette.GoldFoilSoft,
                )
                Text(
                    text = stringResource(R.string.passport_cover_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.sp,
                    color = PassportPalette.GoldFoilHighlight,
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            // 中央烫金铁路徽章（在卡袋内恰好从弧形指槽上方探出大半，抽出后完整显现）
            Box(
                modifier = Modifier.size(104.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = size.minDimension * 0.46f
                    drawCircle(
                        color = PassportPalette.GoldFoil.copy(alpha = 0.78f),
                        radius = r,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    drawCircle(
                        color = PassportPalette.GoldFoil.copy(alpha = 0.45f),
                        radius = r * 0.80f,
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)),
                        ),
                    )
                }
                BulletTrainIcon(
                    size = 44.dp,
                    tint = PassportPalette.GoldFoilHighlight,
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "CHINA RAILFAN PASSPORT",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.2.sp,
                    color = PassportPalette.GoldFoil,
                )
                // 经典国际护照电子芯片标识符号（藏于卡袋下半截，抽出后显现）
                Canvas(modifier = Modifier.size(width = 28.dp, height = 16.dp)) {
                    val sw = 1.3.dp.toPx()
                    drawRoundRect(
                        color = PassportPalette.GoldFoil.copy(alpha = 0.8f),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                        style = Stroke(width = sw),
                    )
                    drawLine(
                        color = PassportPalette.GoldFoil.copy(alpha = 0.8f),
                        start = Offset(0f, size.height * 0.5f),
                        end = Offset(size.width * 0.34f, size.height * 0.5f),
                        strokeWidth = sw,
                    )
                    drawLine(
                        color = PassportPalette.GoldFoil.copy(alpha = 0.8f),
                        start = Offset(size.width * 0.66f, size.height * 0.5f),
                        end = Offset(size.width, size.height * 0.5f),
                        strokeWidth = sw,
                    )
                    drawCircle(
                        color = PassportPalette.GoldFoil.copy(alpha = 0.8f),
                        radius = size.height * 0.25f,
                        center = center,
                        style = Stroke(width = sw),
                    )
                }
            }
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
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp, topEnd = 6.dp, bottomEnd = 6.dp))
            .background(PassportPalette.CoverInnerEndpaper),
        contentAlignment = Alignment.Center,
    ) {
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
    var facts by remember(stamp.city) { mutableStateOf<List<StationFact>>(emptyList()) }
    val spec = remember(stamp.city, stamp.province) { CityStampCatalog.resolve(stamp.city, stamp.province) }

    LaunchedEffect(stamp.city, unlockedFacts) {
        StationFactsProvider.load(context)
        facts = StationFactsProvider.getFactsForCity(stamp.city)
            .filter { (stamp.city + "|" + it.content) in unlockedFacts }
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
            TextButton(onClick = onDismiss) {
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
