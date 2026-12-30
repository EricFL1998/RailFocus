package com.hsr.railfocus.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R

private object BookPaperCache {
    @Volatile
    private var cached: ImageBitmap? = null

    fun get(context: Context): ImageBitmap {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            return ImageBitmap.imageResource(context.resources, R.drawable.journal_paper).also {
                cached = it
            }
        }
    }
}

internal fun preloadBookPaper(context: Context) {
    BookPaperCache.get(context.applicationContext).prepareToDraw()
}

@Composable
internal fun rememberBookPaper(): ImageBitmap {
    val context = LocalContext.current.applicationContext
    return remember(context) { BookPaperCache.get(context) }
}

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

internal fun Modifier.bookPaper(
    grain: ImageBitmap,
    base: Color,
    page: Int = 0,
    strength: Float = 0.56f,
) = drawWithCache {
    // 纸纹按固定尺寸铺开，输入法改变可用高度时不会缩放。
    val side = 416.dp.roundToPx().coerceAtLeast(1)
    // 用页码错开纸纹原点。往返翻页或弹出输入法时，同一张纸的纤维位置不变。
    val x0 = -((page % 7) * side / 7)
    val y0 = -((page % 5) * side / 5)
    val tile = IntSize(side, side)
    val gutter = Brush.horizontalGradient(
        0f to Color(0xA14E351B), 0.08f to Color(0x534E351B), 0.28f to Color(0x244E351B),
        0.46f to Color(0x06000000), 0.64f to Color(0x87FFFCF1), 1f to Color.Transparent,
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
        drawRect(base)
        clipRect {
            for (y in y0 until size.height.toInt() step side) {
                for (x in x0 until size.width.toInt() step side) {
                    drawImage(
                        grain, dstOffset = IntOffset(x, y), dstSize = tile,
                        colorFilter = paperTint, alpha = strength,
                    )
                }
            }
        }
        drawRect(light)
        drawRect(gutter)
        drawRect(edge)
    }
}
