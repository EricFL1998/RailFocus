package com.hsr.railfocus.ui.journal

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.material.icons.filled.BrokenImage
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.MinSpreadWidth
import com.hsr.railfocus.ui.components.PageProjection
import com.hsr.railfocus.ui.components.RailIconButton
import com.hsr.railfocus.ui.components.RailPrint
import com.hsr.railfocus.ui.components.bookPaper
import com.hsr.railfocus.ui.components.drawPageShadow
import com.hsr.railfocus.ui.components.drawLeather
import com.hsr.railfocus.ui.components.preloadBookPaper
import com.hsr.railfocus.ui.components.preloadLeatherNormalBitmap
import com.hsr.railfocus.ui.components.railEngraving
import com.hsr.railfocus.ui.components.rememberBookPaper
import com.hsr.railfocus.ui.components.rememberLeatherNormalBitmap
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.railPress
import com.hsr.railfocus.ui.theme.rememberRailPressure
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** 在后台线程预热手账本纸纹与皮革贴图，消除完成旅程后首次点击手账本的主线程解码卡顿。 */
internal fun preloadJournalTextures(context: android.content.Context) {
    val appContext = context.applicationContext
    preloadLeatherNormalBitmap(appContext)
    preloadBookPaper(appContext)
}

internal val JournalInk = Color(0xFF204F45)
internal val Paper = Color(0xFFF9F2E2)
private const val RestAngle = 7f
// 透视投影本身会在侧视时加速，给封面正面多留一点行程。
private val HingeEasing = CubicBezierEasing(0.25f, 0.15f, 0.74f, 0.68f)
private val CloseEasing = CubicBezierEasing(0.20f, 0.32f, 0.60f, 0.68f)
private val TravelEasing = CubicBezierEasing(0.26f, 0f, 0.21f, 1f)
private val UnfoldEasing = CubicBezierEasing(0.25f, 0f, 0.2f, 1.09f)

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
            .railPress(tabSource, RoundedCornerShape(5.dp), pressedScale = 0.945f)
            .clickable(interactionSource = tabSource, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label },
    ) {
        JournalBinding(saved) { }
    }
}

// 书芯、封底和书签始终留在桌面上。单独投影封面硬板，绕左侧装订线转动。
private class CoverPose(progress: Float) {
    val turn = HingeEasing.transform(((progress - 0.16f) / 0.84f).coerceIn(0f, 1f))
    private val angle = turn * PI
    val lift = sin(angle).toFloat()
    val perspective = 1f / (1f - 0.205f * lift)
    val edge = cos(angle).toFloat() * perspective
}

@Composable
private fun JournalBinding(
    saved: Boolean,
    progress: State<Float>? = null,
    grain: ImageBitmap? = null,
    ribbonDrop: Dp = 5.dp,
    spread: Boolean = false,
    showLeftPage: Boolean = false,
    openingJournals: List<JourneyJournal>? = null,
    composeContent: Boolean = false,
    flatness: Float = 0f,
    content: @Composable () -> Unit,
) {
    // 连续的投影数据只在绘制阶段读。只有穿过书脊时，才切换正反面和圆角。
    val pose = remember(progress) { derivedStateOf { CoverPose(progress?.value ?: 0f) } }
    val inside by remember(pose) { derivedStateOf { pose.value.edge <= 0f } }
    val leather = rememberLeatherNormalBitmap()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val unit = minOf(maxWidth, maxHeight * 0.76f)
        val radius = unit * (0.067f * (1f - flatness))
        val hinge = unit * (0.02f * (1f - flatness))
        val shape = RoundedCornerShape(hinge, radius, radius, hinge)
        val board = if (inside) RoundedCornerShape(0.dp, radius, radius, 0.dp) else shape
        // 书芯固定在装订线右边，左侧随封面一起翻开。
        // 书壳只服务于翻开的过程。落定后纸页直接铺开。
        if (flatness < 1f) {
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer { alpha = 1f - flatness }
                    .shadow(minOf(unit * 0.09f, 14.dp), board, clip = false)
                    .journalPageBlock(unit, board, leather, ribbonDrop, progress),
            )
        }
        val inset = unit * (1f - flatness)
        Box(
            Modifier.fillMaxSize()
                .padding(sheetInsets(inset))
                .clip(shape)
                .background(Paper),
        ) {
            // 提前完成内页编辑器挂载，避免翻盖过半时突击组合导致动画掉帧。
            if (composeContent) content()
            if (progress != null) {
                Box(Modifier.matchParentSize().drawBehind {
                    val p = pose.value
                    if (p.turn > 0f && p.turn < 0.7f) {
                        val edge = size.width * p.edge.coerceIn(0f, 1f)
                        val blur = size.width * (0.035f + p.lift * 0.27f)
                        drawPageShadow(edge - blur * 0.12f, blur, (0.7f - p.turn) * 5f)
                    }
                })
            }
        }
        val preview = if (openingJournals != null && progress != null) {
            rememberJournalPreview(progress, openingJournals)
        } else null
        if (preview != null && progress != null && grain != null) {
            // 封面越过书脊后，接下来的纸背要落在封面内衬上方。
            JournalOpening(
                progress, preview, grain, shape, spread,
                Modifier.matchParentSize().zIndex(if (inside) 1f else 0f).padding(sheetInsets(unit)),
            )
        }
        if (flatness < 1f) JournalCover(
            saved, pose, inside, leather, unit * 0.055f,
            Modifier.matchParentSize().graphicsLayer { alpha = 1f - flatness }
                .padding(end = unit * 0.042f),
        ) {
            if (showLeftPage && grain != null) {
                Box(
                    Modifier.fillMaxSize()
                        .padding(bottom = sheetInsets(unit).calculateBottomPadding())
                        .clip(shape)
                        .bookPaper(grain, Paper, page = 1),
                )
            }
            if (spread && preview == null) {
                // 翻动时只在最后一张纸背印图，落定后由左页接住，避免书脊旁重影。
                val inset = if (showLeftPage) sheetInsets(unit).calculateBottomPadding() else 0.dp
                Spacer(
                    Modifier.align(Alignment.Center).offset(y = -inset / 2)
                        .fillMaxWidth(0.78f).aspectRatio(2.76f)
                        .graphicsLayer { scaleX = -1f }
                        .railEngraving(if (showLeftPage) RailPrint.Frontispiece else RailPrint.Blind),
                )
            }
        }
    }
}

private fun Modifier.projectCover(
    pose: State<CoverPose>,
    shape: RoundedCornerShape,
    inset: Dp,
) = drawWithCache {
    val w = size.width
    val h = size.height
    val projection = PageProjection(size)
    val outline = shape.createOutline(size, layoutDirection, this)
    val edgeColors = listOf(Color(0xFF081F18), Color(0xFF336354), Color(0xFF8DA38A), Color(0xFF224C3D))
    val depthLimit = minOf(6.dp.toPx(), w * 0.027f)
    val edgeBrush = Brush.horizontalGradient(edgeColors, endX = depthLimit.coerceAtLeast(1f))
    onDrawWithContent {
        val p = pose.value
        val freeEdge = p.edge * w
        val extension = (p.perspective - 1f) * h * 0.5f
        val depth = depthLimit * p.lift
        // 封面下沿的余量也在同一个透视面上收起，不逐帧修改 padding 或重排封面。
        val bottomInset = inset.toPx() * p.edge.coerceIn(0f, 1f)
        val hasFace = abs(freeEdge) > 1f && projection.update(freeEdge, extension, bottomInset)
        val canvas = drawContext.canvas
        if (abs(freeEdge) < depth) {
            translate(freeEdge, -extension) {
                drawRoundRect(edgeBrush, size = Size(depth, h + 2f * extension), cornerRadius = CornerRadius(depth * 0.45f))
            }
        }
        if (!hasFace) return@onDrawWithContent
        // 在同一个透视面上叠出包边截面，最侧向时依然能看见板厚。
        if (depth > 0f) {
            edgeColors.forEachIndexed { index, color ->
                canvas.save()
                canvas.translate(depth * (1f - index * 0.25f), 0f)
                canvas.nativeCanvas.concat(projection.matrix)
                drawOutline(outline, color)
                canvas.restore()
            }
        }
        canvas.save()
        canvas.nativeCanvas.concat(projection.matrix)
        drawContent()
        canvas.restore()
    }
}

@Composable
private fun JournalCover(
    saved: Boolean,
    pose: State<CoverPose>,
    inside: Boolean,
    normal: ImageBitmap,
    inset: Dp,
    modifier: Modifier,
    insideCover: @Composable BoxScope.() -> Unit,
) {
    val gold = Color(0xFFFFE4A5)
    BoxWithConstraints(modifier.clearAndSetSemantics {}) {
        val unit = minOf(maxWidth, maxHeight * 0.76f)
        val hinge = if (!inside) unit * 0.035f else 0.dp
        val shape = RoundedCornerShape(hinge, unit * 0.085f, unit * 0.085f, hinge)
        Box(
            Modifier.fillMaxSize().projectCover(pose, shape, inset).clip(shape).drawWithCache {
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
                val reflection = Brush.radialGradient(
                    listOf(Color(0x32FFEDBD), Color.Transparent),
                    center = Offset(w * 0.36f, h * 0.2f), radius = w * 0.73f,
                )
                onDrawBehind {
                    if (inside) {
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
                    val p = pose.value
                    val shift = p.lift * 0.57f * w
                    translate(left = shift) {
                        drawRect(reflection, topLeft = Offset(-shift, 0f), alpha = 0.18f + 0.82f * p.lift)
                    }
                    // 先上色再压出皮纹，侧光下依然能看到细小的凹凸。
                    drawLeather(normal, 0.94f)
                    if (p.lift > 0f) drawLeather(normal, p.lift * 0.24f)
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
            if (!inside) {
                Spacer(
                    Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = unit * 0.16f)
                        .offset(x = unit * 0.054f)
                        .size(unit * 0.72f, unit * 0.27f)
                        .railEngraving(RailPrint.Blind),
                )
                Column(
                    Modifier.offset(x = unit * 0.06f, y = -unit * 0.043f)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithCache {
                            val glint = Brush.linearGradient(
                                0f to Color(0xFFBC8846), 0.25f to Color(0xFFE4BD78),
                                0.43f to Color(0xFFFFE6A9), 0.61f to Color(0xFFD0A257),
                                1f to Color(0xFFF6D999),
                            )
                            onDrawWithContent {
                                drawContent()
                                val shift = (pose.value.lift * 0.42f - 0.18f) * size.width
                                translate(left = shift) {
                                    drawRect(glint, topLeft = Offset(-shift, 0f), blendMode = BlendMode.SrcIn)
                                }
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BulletTrainIcon(tint = gold, size = unit * 0.24f)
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
    previousJournals: List<JourneyJournal>,
    showLeftPage: Boolean,
    closing: Boolean,
    onOutsideTap: () -> Unit,
    onClosed: () -> Unit,
    content: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val grain = rememberBookPaper()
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
            val motion = if (closing) tween<Float>(380, easing = CloseEasing) else tween(Motion.Scene, easing = LinearEasing)
            progress.animateTo(target, motion)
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
                        if (point.y in page.top..page.bottom && point.x in (page.left - page.width)..page.right) {
                            focus.clearFocus()
                        } else if (!page.isEmpty) {
                            outsideTap()
                        }
                    }
                },
        )
        // 保留原来的抽出、合盖和历史纸页掠过；尾段展开至可用窗口。
        // 右边 8dp 保留点纸外保存手势，键盘只缩写作区域。
        val flatness = if (progress.value >= 1f) 1f else ((progress.value - 0.82f) / 0.18f).coerceIn(0f, 1f)
        Box(Modifier.matchParentSize().safeDrawingPadding().graphicsLayer { alpha = flatness }.background(Paper))
        BoxWithConstraints(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val spread = maxWidth >= MinSpreadWidth
            val bookWidth = minOf(if (spread) maxWidth / 2 else maxWidth - 14.dp, 440.dp)
                .coerceAtLeast(1.dp)
            val bookHeight = minOf(maxHeight, maxOf(470.dp, bookWidth * 1.56f))
            val width = bookWidth + (maxWidth - bookWidth) * flatness
            val height = bookHeight + (maxHeight - bookHeight) * flatness
            val ribbonDrop = 8.dp + (maxHeight - bookHeight) / 2
            val travel = progress.asState()
            Box(
                Modifier.size(width, height)
                    .absoluteOffset(x = if (spread) bookWidth / 2 * (1f - flatness) else 0.dp)
                    .onGloballyPositioned { page = it.boundsInRoot() }
                    .graphicsLayer {
                        val t = travel.value
                        val rest = 1f - TravelEasing.transform(t)
                        // 书芯先就位，纸张沿横、纵方向先后舒展。首尾严格对齐封面和编辑区。
                        val widthRest = 1f - UnfoldEasing.transform((t / 0.9f).coerceAtMost(1f))
                        val heightRest = 1f - UnfoldEasing.transform(t)
                        // 从右上角抽出时，先向装订线收拢，给旋转中的书角留出屏幕边距。
                        translationX = (tabBounds.center.x - page.center.x) * rest * rest
                        translationY = (tabBounds.center.y - page.center.y) * rest
                        scaleX = 1f - (1f - tabBounds.width / size.width) * widthRest
                        scaleY = 1f - (1f - tabBounds.height / size.height) * heightRest
                        rotationZ = RestAngle * rest
                        alpha = if (progress.value == 0f) 0f else 1f
                    },
            ) {
                JournalBinding(
                    saved = saved,
                    progress = travel,
                    grain = grain,
                    ribbonDrop = ribbonDrop,
                    spread = spread,
                    showLeftPage = showLeftPage,
                    openingJournals = if (saved || reduceMotion || closing) null else previousJournals,
                    composeContent = true,
                    flatness = flatness,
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
                var missing by remember(uri) { mutableStateOf(false) }
                val tilt = when (index) { 0 -> -4f; 1 -> 4f; else -> -2f }
                val photoPress = remember { MutableInteractionSource() }
                val pressure = rememberRailPressure(photoPress)
                Box(Modifier.weight(1f, fill = false).widthIn(max = 168.dp).aspectRatio(1.15f)) {
                    Box(
                        Modifier.matchParentSize()
                            .clickable(interactionSource = photoPress, indication = null, role = Role.Button) { preview = uri }
                            .graphicsLayer {
                                val p = pressure.value.coerceIn(0f, 1f)
                                rotationZ = tilt * (1f - p)
                                scaleX = 1f + 0.025f * p
                                scaleY = scaleX
                                translationY = -2.dp.toPx() * p
                            }
                            .paperClip()
                            .shadow(4.dp, RoundedCornerShape(2.dp))
                            .background(Brush.linearGradient(listOf(Color.White, Color(0xFFFCF8F0), Color(0xFFEAE2D3))))
                            .padding(4.dp).padding(bottom = 6.dp),
                    ) {
                        AsyncImage(
                            model = uri,
                            contentDescription = description,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().background(Color(0x0F594939)),
                            onError = { missing = true },
                            onSuccess = { missing = false },
                        )
                        if (missing) {
                            Icon(
                                Icons.Default.BrokenImage, stringResource(R.string.journal_photo_missing),
                                tint = Pencil, modifier = Modifier.align(Alignment.Center).size(24.dp),
                            )
                        }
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
        val reduced = LocalReduceMotion.current
        val reveal = remember(uri) { Animatable(if (reduced) 1f else 0f) }
        LaunchedEffect(reveal, reduced) {
            if (reduced) reveal.snapTo(1f)
            else reveal.animateTo(1f, tween(Motion.Base, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
        }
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
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            val t = reveal.value
                            alpha = t
                            scaleX = 0.94f + 0.06f * t
                            scaleY = scaleX
                        }, contentScale = ContentScale.Fit,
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
