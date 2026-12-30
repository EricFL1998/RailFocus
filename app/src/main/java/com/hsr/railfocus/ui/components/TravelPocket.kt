package com.hsr.railfocus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow as DropShadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.ui.theme.rememberRailPressure
import kotlin.math.roundToInt

internal enum class PocketStyle(
    val light: Color,
    val mid: Color,
    val dark: Color,
    val lining: Color,
    val thread: Color,
    val lipDepth: Dp,
) {
    Ticket(
        Color(0xFF4F7666), Color(0xFF3B6254), Color(0xFF304D42),
        Color(0xFF355246), Color(0xFFB2C0AE), 14.dp,
    ),
    Journal(
        Color(0xFF577969), Color(0xFF44695A), Color(0xFF345245),
        Color(0xFF355246), Color(0xFFC0C7B4), 26.dp,
    ),
}

// Tangent-space normal map: Leather Red 02 by Rob Tuytel (CC0), https://polyhaven.com/a/leather_red_02
// Project the normals onto light coming from the upper left. Flat (128,128,255)
// becomes neutral gray, so Overlay preserves the leather dye underneath.
private val leatherLight = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1.4f, 1.8f, 1f, 0f, -178f,
            -1.4f, 1.8f, 1f, 0f, -178f,
            -1.4f, 1.8f, 1f, 0f, -178f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

private object LeatherNormalCache {
    @Volatile
    private var cached: ImageBitmap? = null

    fun get(context: android.content.Context): ImageBitmap {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            return ImageBitmap.imageResource(context.resources, R.drawable.leather_normal).also {
                cached = it
            }
        }
    }
}

/** 在后台线程预解码皮革法线贴图，避免首次打开手账本或记录本时阻塞主线程。 */
internal fun preloadLeatherNormalBitmap(context: android.content.Context) {
    LeatherNormalCache.get(context.applicationContext).prepareToDraw()
}

/** 进程级复用 1024×1024 皮革法线贴图，避免每次打开记录本弹窗时在主线程重复解码 1MB JPEG。 */
@Composable
internal fun rememberLeatherNormalBitmap(): ImageBitmap {
    val context = LocalContext.current.applicationContext
    return remember(context) { LeatherNormalCache.get(context) }
}

internal fun DrawScope.drawLeather(normal: ImageBitmap, strength: Float, offset: Float = 0f) {
    val span = maxOf(size.width, size.height, 380.dp.toPx()).roundToInt()
    drawImage(
        image = normal,
        dstOffset = IntOffset(0, -((span - size.height) * offset).roundToInt()),
        dstSize = IntSize(span, span),
        colorFilter = leatherLight,
        blendMode = BlendMode.Overlay,
        alpha = strength,
    )
}

@Composable
internal fun rememberPocketPress(source: MutableInteractionSource): State<Float> = rememberRailPressure(source)

/** The overlay clips the moving book against the very same edge as the leather. */
internal fun Path.pocketLip(
    style: PocketStyle,
    left: Float,
    top: Float,
    width: Float,
    depth: Float,
) {
    val right = left + width
    moveTo(left, top)
    if (style == PocketStyle.Journal) {
        cubicTo(left + width * 0.38f, top, left + width * 0.53f, top + depth, right, top + depth)
    } else {
        val mid = left + width / 2
        val half = minOf(width * 0.21f, depth * 5.5f)
        lineTo(mid - half, top)
        cubicTo(mid - half * 0.54f, top, mid - half * 0.60f, top + depth, mid, top + depth)
        cubicTo(mid + half * 0.60f, top + depth, mid + half * 0.54f, top, mid + half, top)
        lineTo(right, top)
    }
}

@Composable
internal fun PocketLining(
    style: PocketStyle, modifier: Modifier = Modifier, detailed: Boolean = true,
    integrated: Boolean = false,
) {
    if (integrated) {
        // The one wallet backing is already behind this slot, so do not draw a
        // detached, rounded second backing or drop shadow.
        Box(modifier)
        return
    }
    val shape = RoundedCornerShape(28.dp)
    if (!detailed) {
        Box(modifier.background(style.lining, shape))
        return
    }
    val normal = rememberLeatherNormalBitmap()
    // 投影留在外层，皮纹主体缓存在 GPU 离屏纹理中，展开/收回平移时零重复光栅化
    Box(
        modifier
            .shelfShadow(shape, DropShadow(4.dp, Color(0x28000000), offset = DpOffset(0.dp, 2.dp)))
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(style.mid, style.lining, style.dark)))
            .drawWithCache {
                val shine = Brush.verticalGradient(
                    listOf(Color(0x24FFFFFF), Color.Transparent),
                    endY = 7.dp.toPx(),
                )
                val shade = Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0x34000000)),
                    endY = size.height * 0.64f,
                )
                onDrawBehind {
                    drawRect(shade)
                    drawRect(shine)
                    drawLeather(normal, 0.20f, 0.58f)
                }
            },
    )
}

private class PocketShape(val style: PocketStyle) : Shape {
    fun outline(size: Size, depth: Float, radius: Float, inset: Float = 0f): Path = Path().apply {
        val right = size.width - inset
        val bottom = size.height - inset
        val r = radius - inset
        pocketLip(style, inset, inset, right - inset, depth)
        lineTo(right, bottom - r)
        cubicTo(right, bottom - r * 0.45f, right - r * 0.45f, bottom, right - r, bottom)
        lineTo(inset + r, bottom)
        cubicTo(inset + r * 0.45f, bottom, inset, bottom - r * 0.45f, inset, bottom - r)
        close()
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        with(density) { Outline.Generic(outline(size, style.lipDepth.toPx(), 28.dp.toPx())) }
}

/** Slanted saddle stitches with a tiny recessed hole at each end. */
private fun Density.stitches(seam: Path): Path {
    val measure = PathMeasure().apply { setPath(seam, true) }
    val count = (measure.length / 5.7.dp.toPx()).roundToInt().coerceAtLeast(1)
    val step = measure.length / count
    return Path().apply {
        repeat(count) { i ->
            val start = measure.getPosition(i * step)
            val end = measure.getPosition((i + 0.76f) * step)
            val slant = Offset(start.y - end.y, end.x - start.x) * 0.055f
            moveTo(start.x - slant.x, start.y - slant.y)
            lineTo(end.x + slant.x, end.y + slant.y)
        }
    }
}

internal val LocalTicketLeather = staticCompositionLocalOf<ImageBitmap?> { null }

internal fun Density.prepareTicketLeather(context: android.content.Context, size: Size): DrawScope.() -> Unit =
    prepareLeather(PocketShape(PocketStyle.Ticket), size, LeatherNormalCache.get(context.applicationContext))

@Composable
private fun Modifier.leatherFront(shape: PocketShape, detailed: Boolean): Modifier {
    val surface = if (shape.style == PocketStyle.Ticket) LocalTicketLeather.current else null
    val normal = if (detailed) rememberLeatherNormalBitmap() else null
    return drawWithCache {
        when {
            surface != null && surface.width == size.width.toInt() && surface.height == size.height.toInt() ->
                onDrawBehind { drawImage(surface) }
            normal != null -> onDrawBehind(prepareLeather(shape, size, normal))
            else -> {
                val outline = shape.createOutline(size, layoutDirection, this)
                onDrawBehind { drawOutline(outline, shape.style.mid) }
            }
        }
    }
}

private fun Density.prepareLeather(shape: PocketShape, size: Size, normal: ImageBitmap): DrawScope.() -> Unit {
    val style = shape.style
    val w = size.width
    val h = size.height
    val depth = style.lipDepth.toPx()
    val radius = 28.dp.toPx()
    val body = shape.outline(size, depth, radius)
    val seam = shape.outline(size, depth, radius, 7.dp.toPx())
    val stitches = stitches(seam)
    val edge = Path().apply { pocketLip(style, 0f, 0f, w, depth) }
    val color = Brush.radialGradient(
        listOf(style.light, style.mid, style.dark),
        center = Offset(w * 0.22f, 0f), radius = w * 0.84f,
    )
    val curvedFace = Brush.verticalGradient(
        0f to Color(0x10000000), 0.34f to Color.Transparent,
        0.72f to Color(0x08000000), 1f to Color(0x24000000),
    )
    val rim = Brush.horizontalGradient(
        0f to Color(0x18FFE0BC), 0.18f to Color(0x48FFE9CE),
        0.67f to Color(0x34FFDDB7), 1f to Color(0x12FFEED3),
    )
    val slope = Brush.horizontalGradient(
        0f to Color(0x50000000), 0.014f to Color(0x30FFF1DB),
        0.065f to Color.Transparent, 0.88f to Color.Transparent,
        0.99f to Color(0x4D000000), 1f to Color(0x96000000),
    )
    val rollover = Brush.verticalGradient(
        0f to Color.Transparent, 0.67f to Color(0x48000000), 1f to Color(0x94000000),
        startY = h - 16.dp.toPx(),
    )
    val hole = Stroke(1.85.dp.toPx(), cap = StrokeCap.Round)
    val cord = Stroke(0.97.dp.toPx(), cap = StrokeCap.Round)
    return {
        drawPath(body, color)
        clipPath(body) {
            drawRect(curvedFace)
            // Follow the rounded cut all the way around, including the two bottom corners.
            drawRect(slope, alpha = 0.24f)
            drawRect(rollover, alpha = 0.25f)
            drawPath(body, Color(0x10000000), style = Stroke(3.dp.toPx()))
            drawPath(body, Color(0x26000000), style = Stroke(2.dp.toPx()))
            drawPath(body, rim, alpha = 0.4f, style = Stroke(1.1.dp.toPx()))
            // The rolled edge catches light above the stitch line.
            for (width in 1..2) {
                drawPath(edge, Color(0x0CFFF3DC), style = Stroke(width * 3.dp.toPx()))
            }
            drawPath(edge, Color(0x42170C06), style = Stroke(2.2.dp.toPx()))
            drawPath(edge, rim, style = Stroke(1.7.dp.toPx()))
            translate(top = 3.2.dp.toPx()) {
                drawPath(edge, rim, alpha = 0.72f, style = Stroke(1.1.dp.toPx()))
            }
            drawLeather(normal, 0.22f, if (style == PocketStyle.Ticket) 0.15f else 0.78f)
            drawPath(seam, Color(0x20000000), style = Stroke(2.6.dp.toPx()))
            drawPath(stitches, Color(0x47000000), style = hole)
            translate(top = -0.35.dp.toPx()) {
                drawPath(stitches, style.thread, alpha = 0.53f, style = cord)
            }
        }
    }
}

@Composable
private fun Modifier.pocketFrontShadow(shape: PocketShape): Modifier =
    shelfShadow(shape, DropShadow(5.dp, Color(0x30000000), offset = DpOffset(0.dp, -2.dp)))
        .shelfShadow(shape, DropShadow(2.dp, Color(0x24000000), offset = DpOffset(0.dp, -1.dp)))

@Composable
internal fun PocketLipShadow(style: PocketStyle, modifier: Modifier = Modifier) {
    val shape = remember(style) { PocketShape(style) }
    // During insertion the pocket lip really occludes the moving cover.
    // Keep the contact shadow, independent of the lighter static leather.
    Box(modifier
        .shelfShadow(shape, DropShadow(14.dp, Color(0x64000000), offset = DpOffset(0.dp, -5.dp)))
        .shelfShadow(shape, DropShadow(4.dp, Color(0x80000000), offset = DpOffset(0.dp, -1.dp))))
}

@Composable
internal fun PocketFront(
    style: PocketStyle,
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    secondarySummary: String? = null,
    detailed: Boolean = true,
    showTitle: Boolean = true,
) {
    val shape = remember(style) { PocketShape(style) }
    val imprint = Shadow(Color(0x29210F05), Offset(0f, -0.5f), 0.8f)
    val surface = if (detailed) {
        Modifier.pocketFrontShadow(shape)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    } else Modifier
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(surface)
            .leatherFront(shape, detailed)
            .padding(start = 22.dp, top = style.lipDepth + 9.dp, bottom = 17.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (showTitle) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(shadow = imprint),
                    color = Color(0xFFFFF5E0),
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val label = MaterialTheme.typography.labelMedium.copy(
                    fontFeatureSettings = "tnum",
                    shadow = imprint,
                    color = if (style == PocketStyle.Ticket) Color(0xFFD0EADB) else Color(0xFFFFE1BA),
                )
                Text(summary, modifier = Modifier.railNumberMotion(summary), style = label)
                if (secondarySummary != null) {
                    Text(secondarySummary, modifier = Modifier.railNumberMotion(secondarySummary), style = label)
                }
            }
        }
        if (style == PocketStyle.Journal) JournalTab(rememberLeatherNormalBitmap())
        else Spacer(Modifier.width(22.dp))
    }
}

@Composable
private fun JournalTab(normal: ImageBitmap) {
    val shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
    Box(
        Modifier
            .size(58.dp, 42.dp)
            .dropShadow(shape, DropShadow(5.dp, Color(0x8C100400), offset = DpOffset(-1.dp, 4.dp)))
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFF4C6653), 0.09f to Color(0xFF75917D), 0.8f to Color(0xFF526C59),
                    0.94f to Color(0xFF435B4B), 1f to Color(0xFF354D40),
                ),
            )
            .drawWithCache {
                val c = Offset(size.height / 2, size.height / 2)
                val r = 11.dp.toPx()
                val returnFold = Brush.horizontalGradient(
                    0f to Color.Transparent, 0.72f to Color(0x18FFEEE3), 1f to Color(0xB0180903),
                    startX = size.width * 0.6f,
                )
                val seam = Path().apply {
                    val margin = 4.dp.toPx()
                    val arc = c.y - margin
                    moveTo(size.width, size.height - margin)
                    lineTo(c.x, size.height - margin)
                    arcTo(Rect(c, arc), 90f, 180f, false)
                    lineTo(size.width, margin)
                }
                val stitch = Stroke(
                    0.8.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.6.dp.toPx(), 2.dp.toPx())),
                )
                val brass = Brush.radialGradient(
                    0f to Color(0xFFFFEDBC), 0.35f to Color(0xFFE3BA77),
                    0.63f to Color(0xFFB78045), 0.8f to Color(0xFF96612E), 1f to Color(0xFFCB9554),
                    center = c - Offset(r * 0.46f, r * 0.56f), radius = r * 1.68f,
                )
                val bevel = Brush.verticalGradient(
                    listOf(Color(0xFFFFEDC8), Color(0xFFBE9153), Color(0xFF82522C), Color(0xFFFBD198)),
                    startY = c.y - r, endY = c.y + r,
                )
                onDrawBehind {
                    drawRect(returnFold)
                    drawLeather(normal, 0.7f, 0.43f)
                    drawPath(seam, Color(0x55FFD69E), style = stitch)
                    drawCircle(Color(0x660F0400), r + 2.dp.toPx(), c + Offset(0f, 1.5.dp.toPx()))
                    drawCircle(Color(0xFF3C1B0E), r + 0.8.dp.toPx(), c)
                    drawCircle(bevel, r, c)
                    drawCircle(brass, r - 1.2.dp.toPx(), c)
                    drawCircle(bevel, r * 0.68f, c, style = Stroke(0.55.dp.toPx()))
                }
            },
    )
}
