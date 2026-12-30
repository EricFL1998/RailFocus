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
    strength: Float = 0.20f,
) = drawWithCache {
    // A clear, uniform paper plane. A narrow tonal crease still expresses the
    // physical binding; no synthetic texture, paper sheen or yellowed edge.
    val gutter = Brush.horizontalGradient(
        0f to Color(0x224E351B), 1f to Color.Transparent,
        endX = minOf(15.dp.toPx(), size.width * 0.10f),
    )
    onDrawBehind {
        drawRect(base)
        drawRect(gutter)
    }
}
