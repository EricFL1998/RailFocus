package com.hsr.railfocus.ui.journal

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.RailIconButton
import com.hsr.railfocus.ui.components.drawLeather
import com.hsr.railfocus.ui.components.preloadLeatherNormalBitmap
import com.hsr.railfocus.ui.components.rememberLeatherNormalBitmap
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.pressScale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private object JournalPaperCache {
    @Volatile
    private var cached: ImageBitmap? = null

    fun get(context: android.content.Context): ImageBitmap {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            return ImageBitmap.imageResource(context.resources, R.drawable.journal_paper).also {
                cached = it
            }
        }
    }
}

/** 在后台线程预热手账本纸纹与皮革贴图，消除完成旅程后首次点击手账本的主线程解码卡顿。 */
internal fun preloadJournalTextures(context: android.content.Context) {
    val appContext = context.applicationContext
    preloadLeatherNormalBitmap(appContext)
    JournalPaperCache.get(appContext)
}

@Composable
private fun rememberJournalPaperBitmap(): ImageBitmap {
    val context = LocalContext.current.applicationContext
    return remember(context) { JournalPaperCache.get(context) }
}

internal val JournalInk = Color(0xFF204F45)
private val Paper = Color(0xFFF9F2E2)
// Paper 006 (ambientCG, CC0) https://ambientcg.com/view?id=Paper006
// 用高度图调制纤维的深浅，保留暖白纸色。只处理纸面，不给文字或照片加滤镜。
private val paperTint = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -0.67f, 0f, 0f, 0f, 352f,
            -0.75f, 0f, 0f, 0f, 358f,
            -0.88f, 0f, 0f, 0f, 364f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)
private const val RestAngle = 7f
private val HingeEasing = CubicBezierEasing(0.28f, 0.10f, 0.58f, 0.98f)

@Composable
internal fun JournalTab(
    saved: Boolean,
    progress: State<Float>,
    onPositioned: (Rect) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabSource = remember { MutableInteractionSource() }
    val label = stringResource(if (saved) R.string.completion_journal_saved else R.string.completion_write_journal)
    Box(
        modifier.size(64.dp, 84.dp)
            .onGloballyPositioned { onPositioned(it.boundsInRoot()) }
            .graphicsLayer {
                rotationZ = RestAngle
                alpha = if (progress.value == 0f) 1f else 0f
            }
            .pressScale(tabSource)
            .clickable(interactionSource = tabSource, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label },
    ) {
        JournalBinding(saved, turn = 0f) { }
    }
}

// 书芯、封底和书签始终留在桌面上。单独投影封面硬板，绕左侧装订线转动。
private class CoverPose(turn: Float, val leftReach: Dp) {
    private val angle = turn * PI
    val lift = sin(angle).toFloat()
    val perspective = 1f / (1f - 0.205f * lift)
    val edge = cos(angle).toFloat() * perspective
}

private fun Modifier.journalPaper(grain: ImageBitmap) = drawWithCache {
    // 纸纹按固定尺寸铺开，输入法改变可用高度时不会缩放。
    val side = 460.dp.roundToPx()
    val tile = IntSize(side, side)
    val gutter = Brush.horizontalGradient(
        0f to Color(0x8C4E351B), 0.08f to Color(0x534E351B), 0.28f to Color(0x244E351B),
        0.46f to Color(0x06000000), 0.64f to Color(0x65FFFCF1), 1f to Color.Transparent,
        endX = minOf(27.dp.toPx(), size.width * 0.17f),
    )
    val light = Brush.linearGradient(
        0f to Color(0x35FFFFFC), 0.53f to Color.Transparent, 1f to Color(0x12A67437),
        start = Offset(size.width * 0.2f, 0f), end = Offset(size.width, side * 1.45f),
    )
    val edge = Brush.horizontalGradient(
        0f to Color.Transparent, 0.75f to Color(0x11945623),
        0.91f to Color(0x68FFFCED), 1f to Color(0x597C5223),
        startX = size.width - 8.dp.toPx(),
    )
    onDrawBehind {
        for (y in 0 until size.height.toInt() step side) {
            for (x in 0 until size.width.toInt() step side) {
                drawImage(grain, dstOffset = IntOffset(x, y), dstSize = tile, colorFilter = paperTint)
            }
        }
        drawRect(light)
        drawRect(gutter)
        drawRect(edge)
    }
}

private fun Modifier.journalMargin() = drawWithCache {
    val marginInk = Brush.verticalGradient(
        0f to Color.Transparent, 0.025f to Color(0x67B96951),
        0.975f to Color(0x67B96951), 1f to Color.Transparent,
    )
    onDrawBehind {
        val margin = 17.dp.toPx()
        drawLine(marginInk, Offset(margin, 0f), Offset(margin, size.height), 0.65.dp.toPx())
    }
}

@Composable
private fun JournalBinding(
    saved: Boolean,
    turn: Float,
    grain: ImageBitmap? = null,
    ribbonDrop: Dp = 5.dp,
    leftReach: Dp = 0.dp,
    showLeftPage: Boolean = false,
    composeContent: Boolean = false,
    content: @Composable () -> Unit,
) {
    val pose = remember(turn, leftReach) { CoverPose(turn, leftReach) }
    val leather = rememberLeatherNormalBitmap()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val unit = minOf(maxWidth, maxHeight * 0.76f)
        val radius = unit * 0.067f
        val hinge = unit * 0.02f
        val shape = RoundedCornerShape(hinge, radius, radius, hinge)
        val inside = pose.edge <= 0f
        val board = if (inside) RoundedCornerShape(0.dp, radius, radius, 0.dp) else shape
        // 书芯固定在装订线右边，左侧随封面一起翻开。
        Box(
            Modifier.fillMaxSize()
                .shadow(minOf(unit * 0.09f, 14.dp), board, clip = false)
                .journalPageBlock(unit, board, leather, ribbonDrop)
                .padding(sheetInsets(unit))
                .clip(shape)
                .then(if (grain != null) Modifier.journalPaper(grain) else Modifier.background(Paper))
                .then(if (grain != null) Modifier.journalMargin() else Modifier),
        ) {
            // 提前完成内页编辑器挂载，避免翻盖过半时突击组合导致动画掉帧。
            if (composeContent) content()
            if (turn > 0f && turn < 0.7f) {
                Box(Modifier.matchParentSize().drawBehind {
                    val edge = size.width * pose.edge.coerceIn(0f, 1f)
                    val blur = size.width * (0.035f + pose.lift * 0.27f)
                    drawRect(
                        Brush.horizontalGradient(
                            0f to Color(0xA53C260E), 0.4f to Color(0x503C260E), 1f to Color.Transparent,
                            startX = edge - blur * 0.12f, endX = edge + blur,
                        ),
                        alpha = ((0.7f - turn) * 5f).coerceIn(0f, 1f),
                    )
                })
            }
        }
        JournalCover(
            saved, pose, leather, Modifier.matchParentSize()
                .padding(end = unit * 0.042f, bottom = unit * 0.055f * pose.edge.coerceIn(0f, 1f)),
        ) {
            if (showLeftPage && grain != null) {
                Box(
                    Modifier.fillMaxSize()
                        .padding(bottom = sheetInsets(unit).calculateBottomPadding())
                        .clip(shape)
                        .journalPaper(grain),
                )
            }
        }
    }
}

private fun Modifier.projectCover(pose: CoverPose, shape: RoundedCornerShape) = drawWithCache {
    val w = size.width
    val h = size.height
    // 横屏和平板上书芯有最大宽度，封面内侧仍须铺满书脊到屏幕左边的距离。
    val freeEdge = pose.edge * if (pose.edge < 0f) maxOf(w, pose.leftReach.toPx()) else w
    val extension = (pose.perspective - 1f) * h * 0.5f
    val depth = minOf(6.dp.toPx(), w * 0.027f) * pose.lift
    val matrix = android.graphics.Matrix()
    val hasFace = abs(freeEdge) > 1f && matrix.setPolyToPoly(
        floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0,
        floatArrayOf(0f, 0f, freeEdge, -extension, freeEdge, h + extension, 0f, h), 0, 4,
    )
    val outline = shape.createOutline(size, layoutDirection, this)
    val edgeColors = listOf(Color(0xFF081F18), Color(0xFF336354), Color(0xFF8DA38A), Color(0xFF224C3D))
    onDrawWithContent {
        val canvas = drawContext.canvas
        if (abs(freeEdge) < depth) {
            drawRoundRect(
                Brush.horizontalGradient(edgeColors, startX = freeEdge, endX = freeEdge + depth),
                topLeft = Offset(freeEdge, -extension), size = Size(depth, h + 2f * extension),
                cornerRadius = CornerRadius(depth * 0.45f),
            )
        }
        if (!hasFace) return@onDrawWithContent
        // 在同一个透视面上叠出包边截面，最侧向时依然能看见板厚。
        if (depth > 0f) {
            edgeColors.forEachIndexed { index, color ->
                canvas.save()
                canvas.translate(depth * (1f - index * 0.25f), 0f)
                canvas.nativeCanvas.concat(matrix)
                drawOutline(outline, color)
                canvas.restore()
            }
        }
        canvas.save()
        canvas.nativeCanvas.concat(matrix)
        drawContent()
        canvas.restore()
    }
}

@Composable
private fun JournalCover(
    saved: Boolean,
    pose: CoverPose,
    normal: ImageBitmap,
    modifier: Modifier,
    insideCover: @Composable () -> Unit,
) {
    val gold = Color(0xFFFFE4A5)
    BoxWithConstraints(modifier.clearAndSetSemantics {}) {
        val unit = minOf(maxWidth, maxHeight * 0.76f)
        val hinge = if (pose.edge > 0f) unit * 0.035f else 0.dp
        val shape = RoundedCornerShape(hinge, unit * 0.085f, unit * 0.085f, hinge)
        val latestPose by rememberUpdatedState(pose)
        Box(
            Modifier.fillMaxSize().projectCover(pose, shape).clip(shape).drawWithCache {
                val w = size.width
                val h = size.height
                val backBase = Brush.linearGradient(listOf(Color(0xFF336453), Color(0xFF153E32), Color(0xFF0F2A21)))
                val backSpine = Brush.horizontalGradient(
                    0f to Color(0xFF0A201B), 0.12f to Color(0xEC0B2C21),
                    0.39f to Color(0x9742735E), 1f to Color.Transparent, endX = 18.dp.toPx(),
                )
                val backTrim = Brush.verticalGradient(
                    0f to Color(0x94F5E2BD), 0.004f to Color.Transparent,
                    0.984f to Color.Transparent, 0.996f to Color(0x7004160E),
                    0.998f to Color(0x38BDC9AA), 1f to Color(0xC004160E),
                )
                val frontBase = Brush.linearGradient(listOf(Color(0xFF366450), Color(0xFF163E32), Color(0xFF102B24)))
                val frontSpine = Brush.horizontalGradient(
                    0f to Color(0xFF0B2721), 0.16f to Color(0xFF307264), 0.32f to Color(0xFF5A9682),
                    0.53f to Color(0xFF2D6455), 0.68f to Color(0xFF0B312C), 0.74f to Color(0xFF508574),
                    1f to Color.Transparent, endX = w * 0.19f,
                )
                val frontVertical = Brush.verticalGradient(
                    0f to Color(0xAFFFEBC9), 0.008f to Color(0x23FFEBC9), 0.025f to Color.Transparent,
                    0.96f to Color.Transparent, 1f to Color(0xC000120C),
                )
                val frontEdge = Brush.horizontalGradient(
                    0f to Color.Transparent, 0.92f to Color.Transparent,
                    0.985f to Color(0x3902140F), 1f to Color(0xA8000E0B),
                )
                val seam = Path().apply {
                    moveTo(w * 0.16f, w * 0.036f)
                    lineTo(w * 0.908f, w * 0.036f)
                    quadraticTo(w * 0.964f, w * 0.036f, w * 0.964f, w * 0.092f)
                    lineTo(w * 0.964f, h - w * 0.092f)
                    quadraticTo(w * 0.964f, h - w * 0.036f, w * 0.908f, h - w * 0.036f)
                    lineTo(w * 0.16f, h - w * 0.036f)
                }
                val thread = PathEffect.dashPathEffect(floatArrayOf(w * 0.018f, w * 0.011f))
                val seamShadow = Stroke(w * 0.007f, cap = StrokeCap.Round, pathEffect = thread)
                val seamThread = Stroke(w * 0.0038f, cap = StrokeCap.Round, pathEffect = thread)
                val foil = Brush.horizontalGradient(
                    listOf(Color(0xFF946638), gold, Color(0xFFC29653)), endX = w * 0.11f,
                )
                val foilYs = listOf(h * 0.15f, h * 0.18f, h * 0.81f, h * 0.84f)
                val foilEndX = w * 0.105f
                val foilStroke = w * 0.014f
                onDrawBehind {
                    val p = latestPose
                    if (p.edge <= 0f) {
                        // 背面按书脊镜像展开。皮面在装订处受压，越靠近书芯越暗。
                        drawRect(backBase)
                        drawRect(backSpine)
                        drawRect(backTrim)
                        drawLeather(normal, 1f)
                        return@onDrawBehind
                    }
                    drawRect(frontBase)
                    drawRect(frontSpine)
                    drawRect(frontVertical)
                    drawRect(frontEdge)
                    val reflection = (0.36f + p.lift * 0.57f) * w
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color(0x32FFEDBD), Color.Transparent),
                            center = Offset(reflection, h * 0.2f), radius = w * 0.73f,
                        ),
                        alpha = 0.18f + 0.82f * p.lift,
                    )
                    // 先上色再压出皮纹，侧光下依然能看到细小的凹凸。
                    drawLeather(normal, 1f)
                    drawLeather(normal, 0.65f + p.lift * 0.3f)
                    drawPath(seam, Color(0x99061911), style = seamShadow)
                    translate(top = -w * 0.0014f) {
                        drawPath(seam, Color(0xB5B7AD7F), style = seamThread)
                    }
                    for (y in foilYs) {
                        drawLine(foil, Offset(0f, y), Offset(foilEndX, y), foilStroke)
                    }
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            if (pose.edge > 0f) {
                Column(
                    Modifier.offset(x = unit * 0.06f)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val glint = 0.25f + 0.42f * pose.lift
                            drawRect(Brush.linearGradient(
                                0f to Color(0xFFBC8846), glint - 0.18f to Color(0xFFE4BD78),
                                glint to Color(0xFFFFE6A9), glint + 0.18f to Color(0xFFD0A257),
                                1f to Color(0xFFF6D999),
                            ), blendMode = BlendMode.SrcIn)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BulletTrainIcon(tint = gold, size = unit * 0.26f)
                    val font = with(LocalDensity.current) { (unit * if (saved) 0.16f else 0.198f).toSp() }
                    Text(
                        stringResource(if (saved) R.string.journal_saved_label else R.string.journal_cover),
                        color = gold, fontSize = font, lineHeight = font * 1.45f, fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                insideCover()
            }
        }
    }
}

/** 小本与展开页共用根布局坐标。书脊转动和向屏幕中央移动使用同一段进度。 */
@Composable
internal fun NotebookSheet(
    tabBounds: Rect,
    progress: Animatable<Float, AnimationVector1D>,
    saved: Boolean,
    showLeftPage: Boolean,
    closing: Boolean,
    onOutsideTap: () -> Unit,
    onClosed: () -> Unit,
    content: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val grain = rememberJournalPaperBitmap()
    val focus = LocalFocusManager.current
    val outsideTap by rememberUpdatedState(onOutsideTap)
    val closeLabel = stringResource(R.string.journal_save_and_close)
    var origin by remember { mutableStateOf(Offset.Zero) }
    var page by remember { mutableStateOf(Rect.Zero) }
    val ready = !page.isEmpty && !tabBounds.isEmpty
    LaunchedEffect(ready, closing, reduceMotion) {
        if (!ready) return@LaunchedEffect
        val target = if (closing) 0f else 1f
        if (reduceMotion) {
            progress.snapTo(target)
        } else {
            // 首次打开时先等首帧布局与材质提交落定，再启动翻盖动画，避免首帧吃掉前半段插值。
            if (!closing) withFrameNanos { }
            progress.animateTo(target, tween(if (closing) 390 else 465, easing = LinearEasing))
        }
        if (closing) onClosed()
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.matchParentSize()
                .drawBehind { drawRect(Color.Black, alpha = 0.56f * progress.value) }
                .onGloballyPositioned { origin = it.positionInRoot() }
                .semantics {
                    onClick(label = closeLabel) {
                        outsideTap()
                        true
                    }
                }
                .pointerInput(focus) {
                    detectTapGestures { tap ->
                        // 左侧的内衬或纸背也属于本子内部。
                        val point = tap + origin
                        if (point.y in page.top..page.bottom && point.x <= page.right) {
                            focus.clearFocus()
                        } else if (!page.isEmpty) {
                            outsideTap()
                        }
                    }
                },
        )
        BoxWithConstraints(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 15.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            val width = minOf(maxWidth, 440.dp)
            val height = minOf(maxHeight, maxOf(470.dp, width * 1.56f))
            val ribbonDrop = 8.dp + (maxHeight - height) / 2
            val turn = HingeEasing.transform(((progress.value - 0.18f) / 0.82f).coerceIn(0f, 1f))
            Box(
                Modifier.size(width, height)
                    .onGloballyPositioned { page = it.boundsInRoot() }
                    .graphicsLayer {
                        val rest = 1f - FastOutSlowInEasing.transform((progress.value / 0.84f).coerceIn(0f, 1f))
                        translationX = (tabBounds.center.x - page.center.x) * rest
                        translationY = (tabBounds.center.y - page.center.y) * rest
                        scaleX = 1f - (1f - tabBounds.width / size.width) * rest
                        scaleY = 1f - (1f - tabBounds.height / size.height) * rest
                        rotationZ = RestAngle * rest
                        alpha = if (progress.value == 0f) 0f else 1f
                    },
            ) {
                // 给远端圆角留出屏幕外的余量。
                val leftReach = with(LocalDensity.current) { page.left.toDp() + width * 0.1f }
                JournalBinding(
                    saved = saved,
                    turn = turn,
                    grain = grain,
                    ribbonDrop = ribbonDrop,
                    leftReach = leftReach,
                    showLeftPage = showLeftPage,
                    composeContent = true,
                    content = content,
                )
            }
        }
    }
}

@Composable
internal fun PinnedPhotos(images: List<Uri>, onRemove: ((Uri) -> Unit)? = null) {
    var preview by remember { mutableStateOf<Uri?>(null) }
    val description = stringResource(
        if (onRemove == null) R.string.journal_photo_cd else R.string.journal_selected_image_cd,
    )
    Row(
        Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        images.forEachIndexed { index, uri ->
            key(uri) {
                val tilt = when (index) { 0 -> -4f; 1 -> 4f; else -> -2f }
                Box(Modifier.weight(1f, fill = false).widthIn(max = 168.dp).aspectRatio(1.15f)) {
                    Box(
                        Modifier.matchParentSize().graphicsLayer { rotationZ = tilt }
                            .clickable(role = Role.Button) { preview = uri }
                            .paperClip()
                            .shadow(5.dp, RoundedCornerShape(2.dp)).background(Color.White)
                            .padding(4.dp).padding(bottom = 6.dp),
                    ) {
                        AsyncImage(
                            model = uri,
                            contentDescription = description,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (onRemove != null) {
                        RailIconButton(
                            onClick = { onRemove(uri) },
                            modifier = Modifier.align(Alignment.TopEnd).offset(9.dp, (-9).dp).size(40.dp),
                        ) {
                            Icon(Icons.Default.Close, stringResource(R.string.journal_remove_photo, index + 1),
                                tint = Color.White, modifier = Modifier.size(21.dp)
                                    .background(Color(0xAC211D19), CircleShape).padding(3.dp))
                        }
                    }
                }
            }
        }
    }
    preview?.let { uri ->
        Dialog(
            onDismissRequest = { preview = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            var missing by remember(uri) { mutableStateOf(false) }
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f))
                    .clickable { preview = null }.safeDrawingPadding(),
                contentAlignment = Alignment.Center,
            ) {
                if (missing) {
                    Text(stringResource(R.string.journal_photo_missing), color = Color.White,
                        style = MaterialTheme.typography.bodyMedium)
                } else {
                    AsyncImage(
                        model = uri, contentDescription = description,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                        onError = { missing = true },
                    )
                }
                RailIconButton(
                    onClick = { preview = null },
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                        .background(Color.Black.copy(alpha = 0.52f), CircleShape),
                ) {
                    Icon(Icons.Default.Close, stringResource(R.string.action_close), tint = Color.White)
                }
            }
        }
    }
}

// 回形针坐标以相纸上沿为 y = 0。两圈和相纸共用旋转中心，缩略图缩小时一起缩放。
private fun Modifier.paperClip() = drawWithCache {
    val unit = minOf(1.dp.toPx(), size.width / 112f)
    val anchor = minOf(size.width * 0.24f, 21.dp.toPx())
    val front = Path().apply {
        moveTo(-5f, -4f)
        lineTo(-5f, 17.5f)
        cubicTo(-5f, 26.5f, 8.4f, 26.5f, 8.4f, 17.5f)
        lineTo(8.4f, 2f)
        quadraticTo(8.4f, -1f, 9f, -3.8f)
    }
    val wire = Path().apply {
        moveTo(-1.65f, 2.5f)
        lineTo(-1.65f, 15.5f)
        cubicTo(-1.65f, 20.1f, 5f, 20.1f, 5f, 15.5f)
        lineTo(5f, -4f)
        cubicTo(5f, -10.7f, -5f, -10.7f, -5f, -4f)
        addPath(front)
    }
    val brass = Brush.linearGradient(
        0f to Color(0xFFAD6B27), 0.18f to Color(0xFFFFE39C), 0.37f to Color(0xFFB57731),
        0.6f to Color(0xFFFFDA87), 0.85f to Color(0xFFAD6827), 1f to Color(0xFFFFDC93),
        start = Offset(-4f, -9f), end = Offset(4f, 24f),
    )
    fun line(width: Float) = Stroke(width, cap = StrokeCap.Round)
    fun DrawScope.drawWire(path: Path, lift: Float) = withTransform({
        translate(anchor, 0f)
        rotate(12f, Offset.Zero)
        scale(unit, unit, Offset.Zero)
    }) {
        translate(0.9f * lift, 1.2f * lift) { drawPath(path, Color(0x27261508), style = line(3f)) }
        translate(0.45f * lift, 0.6f * lift) { drawPath(path, Color(0x69241408), style = line(2.15f)) }
        drawPath(path, Color(0xFF77451D), style = line(2f))
        drawPath(path, brass, style = line(1.45f))
        translate(-0.26f, -0.25f) { drawPath(path, Color(0xFFFFF1BF), style = line(0.45f)) }
    }
    onDrawWithContent {
        drawWire(wire, lift = 1f)
        drawContent()
        // 相纸挡住内圈，只有压住照片的外圈和它的投影露在白边上。
        clipRect { drawWire(front, lift = 0.55f) }
    }
}
